package com.mmmo.skill.puppet;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.fx.SkillFx;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * 傀儡子(レアジョブ。依頼者の指示 2026-11-17)のスキル。effect = "puppet"、spell = "call"(傀儡を出す)/ "mode"(モードの切替)。JSON は tools/gen_jobs.py。
 * 出す: 今あるマナを全部使い、盾の傀儡と術の傀儡を 1 体ずつ出す。体力は使ったマナの量で決まる(下の式)。Puppet.LIFE(1 分)で消える。出ている間は出し直せない。
 * 切替: 攻撃モード(初期)⇄ 補助モード。出し直すと攻撃モードへ戻る。
 * 必殺技(spell = "self"。依頼者の指示 2026-12-12「自分を傀儡にする」。前は自爆): 傀儡化。def.duration の間、
 *   通常攻撃(杖の弾: combat/motion/MmmoShotAnimation)が傀儡の技になる: 前の def.radius 以内の敵へ盾の傀儡の斬撃、居なければ術の傀儡の呪文(Puppet.spells を順に。
 *   唱えられなければ弾)。どれも 1 回で持ち主の攻撃力 × def.scale。この間は体力が 1 より下がらない(party/Downed.onLethal から selfLethal)。傀儡の有無は問わない。
 *   傀儡子の間、必殺のゲージの増える量は GAUGE_SCALE 倍。
 * 記録はメモリだけ(持ち主 → 傀儡とモード)。持ち主が抜けた・次元を変えた時は消す。
 *
 * 体力の式(全体の釣り合いから決めた。依頼者の指示「体力は全体のバランス見て調整」):
 *   割合 = 使ったマナ ÷ 職の基準のマナ(ClassDef.mana + manaPerLevel ×(Lv − 1))。0〜MAX_SHARE。装備や能力値でマナを伸ばすと 1 を超える。
 *   盾 = 持ち主のレベルの基準の体力(Baseline.playerHp)× GUARD_HP × 割合、術 = 同じ × MAGE_HP × 割合。
 *   (依頼者の決定 2026-12-10「レベルの基準で伸ばす」: 前は持ち主の最大体力。傀儡子は体力が落ちる職なので、レベルが上がっても伸びが小さかった。込めたマナは倍率だけ)
 *   雑魚の 1 撃は基準表で体力の 1 割前後なので、基準のマナ満タンで盾は 15 発前後、術は 6 発前後で壊れる(1 分で消える物として)。
 * 攻撃力: 盾 = 持ち主の攻撃力 × GUARD_ATTACK(1.5 秒ごと)、術 = × MAGE_ATTACK(2 秒ごと)。2 体で持ち主の通常攻撃の 4 割ほど。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Puppets {

    public static final String EFFECT = "puppet", CALL = "call", MODE = "mode", SELF = "self", REPAIR = "repair";
    /** 即席修理(依頼者の指示 2026-11-27): 攻撃力 +REPAIR_ATTACK(傀儡が消えるまで。重ならない)。戻す体力は SkillDef.scale。 */
    public static final double REPAIR_ATTACK = 0.10;
    public static final net.minecraft.resources.ResourceLocation REPAIR_ID = com.mmmo.Mmmo.id("puppet_repair");
    /** 傀儡子の特性の名前(= ジョブの名前)と、必殺のゲージの増える量の倍率。 */
    public static final String JOB = "puppeteer";
    public static final float GAUGE_SCALE = 2F;   // 依頼者の指示 2026-12-12: 300% → 200%
    public static final double GUARD_HP = 1.8, MAGE_HP = 0.75,   // 2026-11-23「2 人とも少し上げて」: 1.5・0.6 から 2 割増し(私の判断)
            MAX_SHARE = 2.0, GUARD_ATTACK = 0.6, MAGE_ATTACK = 0.8;
    /** 出すのに要るマナ(最大マナに対する割合)。これより少ないと出せない。 */
    public static final double MIN_MANA = 0.2;
    /** 狙いの見直しの間隔(tick)、敵を探す距離、持ち主が最後に当てた・受けた敵を優先する tick。 */
    public static final int TICK = 10, RECENT = 100;
    public static final double SEEK = 12.0;

    public enum Mode { ATTACK, SUPPORT }

    private static final class Squad {
        final List<Puppet> list = new ArrayList<>();
        Mode mode = Mode.ATTACK;
        @Nullable
        ServerPlayer owner;
        /** 狙いの指示(出す スキルを傀儡が居る時に使った。2026-11-23)と、その終わりの時刻。 */
        @Nullable
        LivingEntity order;
        long orderUntil;
    }

    private static final Map<UUID, Squad> SQUADS = new HashMap<>();

    /** 傀儡化の間の記録: 終わりの時刻・威力の倍率・斬撃の届く距離・次に唱える呪文の番。 */
    private static final class Self {
        long until;
        double mult, near;
        int spellTurn;
    }

    private static final Map<UUID, Self> SELVES = new HashMap<>();
    /** 傀儡化が終わった後も、唱えた呪文の傷を傀儡化の威力で数える tick(呪文は遅れて当たる)。 */
    public static final int SELF_SPELL_GRACE = 100;
    /** 糸と光の粒を出す間隔(tick)、糸の長さ、斬撃の扇の角度(前の半分の角度。度)。 */
    public static final int SELF_FX_EVERY = 3;
    public static final double SELF_STRING_H = 3.0, SELF_FRONT_HALF = 60.0;
    public static final int SELF_STRING_COLOR = 0xEDE4FF;

    private Puppets() {}

    /** 即席修理: 出ている傀儡の体力を最大体力 × scale 戻し、攻撃力 +REPAIR_ATTACK(重ならない)。 */
    public static int repair(ServerLevel level, ServerPlayer p, SkillDef def) {
        int n = 0;
        for (Puppet pu : present(p)) {
            pu.heal((float) (pu.getMaxHealth() * def.scale()));
            var atk = pu.getAttribute(Attributes.ATTACK_DAMAGE);
            if (atk != null) {
                atk.removeModifier(REPAIR_ID);
                atk.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(REPAIR_ID, REPAIR_ATTACK, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, pu.getX(), pu.getY() + 1, pu.getZ(), 10, 0.4, 0.5, 0.4, 0.02);
            n++;
        }
        if (n > 0) level.playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.ANVIL_USE, net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.6F);
        return n;
    }

    /** 今出ている傀儡。 */
    public static List<Puppet> present(Player p) {
        Squad s = SQUADS.get(p.getUUID());
        if (s == null) return List.of();
        s.list.removeIf(e -> e.isRemoved() || !e.isAlive());
        return List.copyOf(s.list);
    }

    public static Mode mode(Player p) {
        Squad s = SQUADS.get(p.getUUID());
        return s == null ? Mode.ATTACK : s.mode;
    }

    /**
     * 傀儡が出ている時に「出す」スキルを使うと、見ている先の敵へ狙いを変える(依頼者の指示 2026-11-23。召喚士と同じ)。
     * 変えたら true(マナもクールタイムも使わない)。
     */
    public static boolean retarget(ServerPlayer p, SkillDef def) {
        if (!CALL.equals(def.spell()) || present(p).isEmpty()) return false;
        LivingEntity t = com.mmmo.skill.summon.Summons.looked(p, com.mmmo.skill.summon.Summons.ORDER_RANGE);
        if (!foe(t)) return false;
        Squad sq = SQUADS.get(p.getUUID());
        if (sq == null) return false;
        sq.order = t;
        sq.orderUntil = p.serverLevel().getGameTime() + com.mmmo.skill.summon.Summons.ORDER_TIME;
        for (Puppet e : present(p)) e.setTarget(t);
        p.serverLevel().sendParticles(new net.minecraft.core.particles.DustParticleOptions(net.minecraft.world.phys.Vec3.fromRGB24(Puppet.MAGE_COLOR).toVector3f(), 1.4F),
                t.getX(), t.getY() + t.getBbHeight() + 0.3, t.getZ(), 10, 0.2, 0.2, 0.2, 0);
        p.serverLevel().playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.5F);
        return true;
    }

    /** 使えるか(SkillRunner から。使えるなら null)。出す = 傀儡が残っていない・マナが MIN_MANA 以上。切替 = 傀儡が出ている。 */
    @Nullable
    public static SkillRunner.Result check(ServerPlayer p, SkillDef def) {
        boolean out = !present(p).isEmpty();
        if (SELF.equals(def.spell())) return null;
        if (MODE.equals(def.spell()) || REPAIR.equals(def.spell())) return out ? null : SkillRunner.Result.NO_TARGET;
        if (out) return SkillRunner.Result.BUSY;
        return MagicData.getPlayerMagicData(p).getMana() < p.getAttributeValue(AttributeRegistry.MAX_MANA) * MIN_MANA ? SkillRunner.Result.NO_MANA : null;
    }

    public static int cast(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        if (!(caster instanceof ServerPlayer p)) return 0;
        if (MODE.equals(def.spell())) return toggle(level, p, def) == null ? 0 : 1;
        if (SELF.equals(def.spell())) return becomeSelf(level, p, def);
        if (REPAIR.equals(def.spell())) return repair(level, p, def);
        if (!present(p).isEmpty()) return 0;
        MagicData magic = MagicData.getPlayerMagicData(p);
        float spent = magic.getMana();
        magic.setMana(0);
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new SyncManaPacket(magic));
        return call(level, p, spent, def.color()).size();
    }

    /** 使ったマナの割合(0〜MAX_SHARE)。 */
    public static double share(ServerPlayer p, float spent) {
        PlayerRpg r = Progression.get(p);
        ClassDef c = ClassDefs.of(r.classId());
        double standard = c == null ? p.getAttributeValue(AttributeRegistry.MAX_MANA) : c.mana() + c.manaPerLevel() * (r.level() - 1);
        return Math.max(0, Math.min(MAX_SHARE, spent / Math.max(1.0, standard)));
    }

    /** 傀儡の体力(持ち主のレベルの基準の体力 × 盾・術の倍 × 込めたマナの割合)。 */
    public static float health(ServerPlayer p, boolean mage, float spent) {
        return (float) Math.max(1, baseHp(p) * (mage ? MAGE_HP : GUARD_HP) * share(p, spent));
    }

    /** 傀儡の体力のもと: 持ち主のレベルの基準の体力(core/balance/Baseline)。 */
    public static double baseHp(ServerPlayer p) {
        return com.mmmo.core.balance.Baseline.playerHp(Progression.get(p).level());
    }

    /** 傀儡を出す(マナは払った後)。攻撃モードから始まる。 */
    public static List<Puppet> call(ServerLevel level, ServerPlayer p, float spent, int color) {
        Squad s = SQUADS.computeIfAbsent(p.getUUID(), k -> new Squad());
        for (Puppet old : s.list) if (!old.isRemoved()) old.discard();
        s.list.clear();
        s.mode = Mode.ATTACK;
        s.owner = p;
        Vec3 side = Vec3.directionFromRotation(0, p.getYRot() + 90);
        Vec3 front = Vec3.directionFromRotation(0, p.getYRot());
        for (boolean mage : new boolean[] {false, true}) {
            Puppet e = (mage ? ModEntityTypes.PUPPET_MAGE : ModEntityTypes.PUPPET_GUARD).get().create(level);
            if (e == null) continue;
            e.setup(p);
            var hp = e.getAttribute(Attributes.MAX_HEALTH);
            // 専用強化(2026-12-08): 体力 +PUPPET_HP(傀儡召喚と傀儡指令の部品)、傷 +PUPPET_POWER(傀儡召喚の部品)
            double hpUp = 1 + com.mmmo.skillboard.UniqueLines.PUPPET_HP * (com.mmmo.skillboard.UniqueLines.count(p, "puppet_call", "puppet_hp") + com.mmmo.skillboard.UniqueLines.count(p, "puppet_mode", "puppet_hp"));
            double powerUp = com.mmmo.skillboard.UniqueLines.step(p, "puppet_call", "puppet_power", com.mmmo.skillboard.UniqueLines.PUPPET_POWER);
            if (hp != null) hp.setBaseValue(health(p, mage, spent) * hpUp);
            var atk = e.getAttribute(Attributes.ATTACK_DAMAGE);
            if (atk != null) atk.setBaseValue(p.getAttributeValue(Attributes.ATTACK_DAMAGE) * (mage ? MAGE_ATTACK : GUARD_ATTACK) * powerUp);
            e.setHealth(e.getMaxHealth());
            // 盾は前の左、術は後ろの右
            Vec3 at = p.position().add(front.scale(mage ? -1.2 : 1.2)).add(side.scale(mage ? 1.0 : -1.0));
            e.moveTo(at.x, p.getY(), at.z, p.getYRot(), 0);
            level.addFreshEntity(e);
            level.sendParticles(new DustParticleOptions(Vec3.fromRGB24(e.color()).toVector3f(), 1.2F), e.getX(), e.getY() + 0.8, e.getZ(), 20, 0.3, 0.6, 0.3, 0);
            SkillFx.send(level, SkillFx.Kind.AURA, e.position(), e.getYRot(), 1.2F, 0, e.color(), false);
            s.list.add(e);
        }
        return List.copyOf(s.list);
    }

    /** モードの切替(傀儡が居なければ null)。 */
    @Nullable
    public static Mode toggle(ServerLevel level, ServerPlayer p, @Nullable SkillDef def) {
        List<Puppet> list = present(p);
        if (list.isEmpty()) return null;
        Squad s = SQUADS.get(p.getUUID());
        s.mode = s.mode == Mode.ATTACK ? Mode.SUPPORT : Mode.ATTACK;
        p.displayClientMessage(Component.translatable(s.mode == Mode.ATTACK ? "mmmo.puppet.mode.attack" : "mmmo.puppet.mode.support"), true);
        for (Puppet e : list) SkillFx.send(level, SkillFx.Kind.AURA, e.position(), e.getYRot(), 1.0F, 0, e.color(), false);
        return s.mode;
    }

    /** 必殺のゲージの増える量の倍率(傀儡子なら GAUGE_SCALE)。 */
    public static float gaugeScale(ServerPlayer p) {
        return JOB.equals(Progression.get(p).job()) ? GAUGE_SCALE : 1F;
    }

    /** 傀儡化(必殺技): def.duration の間、通常攻撃が傀儡の技になり、倒れない。使い直すと時間を足さずに頭から。 */
    public static int becomeSelf(ServerLevel level, ServerPlayer p, SkillDef def) {
        Self st = SELVES.computeIfAbsent(p.getUUID(), k -> new Self());
        st.until = level.getGameTime() + Math.max(1, def.extra().duration());
        st.mult = def.scale();
        st.near = def.radius();
        level.playSound(null, p.getX(), p.getY(), p.getZ(), net.minecraft.sounds.SoundEvents.CHAIN_PLACE, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 0.7F);
        level.sendParticles(new DustParticleOptions(Vec3.fromRGB24(def.color()).toVector3f(), 1.4F), p.getX(), p.getY() + 1.0, p.getZ(), 30, 0.4, 0.8, 0.4, 0);
        return 1;
    }

    /** 傀儡化の最中か。 */
    public static boolean isSelf(Player p) {
        Self st = SELVES.get(p.getUUID());
        return st != null && p.level().getGameTime() <= st.until;
    }

    /** 傀儡化の残りの tick(最中でなければ 0)。 */
    public static int selfLeft(Player p) {
        Self st = SELVES.get(p.getUUID());
        return st == null ? 0 : (int) Math.max(0, st.until - p.level().getGameTime() + 1);
    }

    /**
     * 傀儡化の通常攻撃(杖の弾の代わり。MmmoShotAnimation から)。最中でなければ false(いつもの弾)。
     * 前の near 以内に敵が居れば盾の傀儡の斬撃、居なければ術の傀儡の呪文(唱えられなければ弾)。
     */
    public static boolean selfStrike(ServerPlayer p, HitGrade grade) {
        if (!isSelf(p)) return false;
        Self st = SELVES.get(p.getUUID());
        ServerLevel level = p.serverLevel();
        float damage = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * st.mult);
        LivingEntity near = nearFront(p, st.near);
        if (near != null) {
            SkillFx.send(level, SkillFx.Kind.SLASH, p.position(), p.getYRot(), (float) st.near, (float) (SELF_FRONT_HALF * 2), Puppet.GUARD_COLOR, grade == HitGrade.HEAVY, p);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, net.minecraft.sounds.SoundSource.PLAYERS, 0.9F, 1.1F);
            near.setLastHurtByPlayer(p);
            com.mmmo.combat.hit.HitFeel.play(level, p, near, com.mmmo.combat.hit.HitFeel.hitPos(p, near), grade, Puppet.GUARD_COLOR);
            near.invulnerableTime = 0;
            near.hurt(p.damageSources().playerAttack(p), damage);
            return true;
        }
        List<String> spells = Puppet.spells();
        if (!spells.isEmpty()) {
            String id = spells.get(Math.floorMod(st.spellTurn++, spells.size()));
            var spell = io.redspace.ironsspellbooks.api.registry.SpellRegistry.getSpell(net.minecraft.resources.ResourceLocation.parse(id));
            if (spell != null && spell != io.redspace.ironsspellbooks.api.registry.SpellRegistry.none()) {
                MagicData magic = MagicData.getPlayerMagicData(p);
                try {
                    // マナとクールタイムは使わない(COMMAND)。狙いの要る呪文は唱える前の確かめで狙いを決める(SkillEffects.spell と同じ)
                    if (spell.checkPreCastConditions(level, Puppet.SPELL_LEVEL, p, magic)) {
                        com.mmmo.skill.SpellFlat.cast(level, spell, Puppet.SPELL_LEVEL, p, () -> spell.castSpell(level, Puppet.SPELL_LEVEL, p, io.redspace.ironsspellbooks.api.spells.CastSource.COMMAND, false));   // 呪文の強さは傷にだけ(2026-12-14)
                        magic.resetAdditionalCastData();
                        return true;
                    }
                } catch (RuntimeException e) {
                    Mmmo.LOGGER.warn("傀儡化の呪文 {} を唱えられない: {}", id, e.toString());
                }
            }
        }
        com.mmmo.combat.shot.MagicBolt b = com.mmmo.combat.shot.MagicBolt.shoot(p, grade, (float) st.mult);
        if (b != null) b.setColor(Puppet.MAGE_COLOR);
        return true;
    }

    /** 前(左右 SELF_FRONT_HALF 度)の range 以内で一番近い敵。 */
    @Nullable
    static LivingEntity nearFront(ServerPlayer p, double range) {
        Vec3 look = Vec3.directionFromRotation(0F, p.getYRot());
        double cos = Math.cos(Math.toRadians(SELF_FRONT_HALF));
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range + 2, 2, range + 2),
                t -> foe(t) && com.mmmo.skill.SkillEffects.canHit(p, t))) {
            Vec3 to = new Vec3(e.getX() - p.getX(), 0, e.getZ() - p.getZ());
            double d = to.length() - e.getBbWidth() / 2;
            if (d > range || d >= bestD) continue;
            if (to.lengthSqr() > 1.0E-4 && look.dot(to.normalize()) < cos) continue;
            best = e;
            bestD = d;
        }
        return best;
    }

    /**
     * 傀儡化の間、体力に入る傷が体力を尽きさせる時の「体力 1 で止まる傷の量」。止めない時は -1。
     * 出来事の受け口(party/Downed.onLethal)の中身(テスト用のプレイヤーは傷を受けないので、テストはここを直接呼ぶ)。
     */
    public static float selfLethal(ServerPlayer p, net.minecraft.world.damagesource.DamageSource source, float damage) {
        if (!isSelf(p) || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) || damage < p.getHealth()) return -1F;
        return Math.max(0F, p.getHealth() - 1F);
    }

    /** 傀儡化の呪文の傷(遅れて当たる物も SELF_SPELL_GRACE まで): 1 回ごとに 持ち主の攻撃力 × 倍率。枠のスキルの呪文は除く。 */
    static boolean selfSpellDamage(ServerPlayer p, io.redspace.ironsspellbooks.damage.SpellDamageSource sds, LivingIncomingDamageEvent event) {
        Self st = SELVES.get(p.getUUID());
        if (st == null || sds.spell() == null || p.level().getGameTime() > st.until + SELF_SPELL_GRACE) return false;
        if (com.mmmo.skill.MagicSkills.spellSkill(p, sds) != null || !Puppet.spells().contains(sds.spell().getSpellResource().toString())) return false;
        event.setAmount((float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * st.mult));
        return true;
    }

    /** 傀儡化の間の糸と光(体の上へ伸びる操り糸 4 本と、傀儡の色の光)。終わったら記録を消す。 */
    static void selfTick(ServerPlayer p) {
        Self st = SELVES.get(p.getUUID());
        if (st == null) return;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        if (now > st.until + SELF_SPELL_GRACE) {
            SELVES.remove(p.getUUID());
            return;
        }
        if (now == st.until + 1) {
            level.playSound(null, p.getX(), p.getY(), p.getZ(), net.minecraft.sounds.SoundEvents.CHAIN_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 0.8F);
            level.sendParticles(new DustParticleOptions(Vec3.fromRGB24(SELF_STRING_COLOR).toVector3f(), 1.0F), p.getX(), p.getY() + 1.0, p.getZ(), 20, 0.4, 0.8, 0.4, 0);
        }
        if (now > st.until || now % SELF_FX_EVERY != 0) return;
        double yaw = Math.toRadians(p.yBodyRot);
        double rx = Math.cos(yaw), rz = Math.sin(yaw);   // 体の右(左右の向き)
        DustParticleOptions thread = new DustParticleOptions(Vec3.fromRGB24(SELF_STRING_COLOR).toVector3f(), 0.45F);
        // 肩と手首あたりの 4 点から、頭の上の 1 点(繰り手)へ向かう糸
        double[][] from = {{0.38, 1.40}, {-0.38, 1.40}, {0.45, 0.85}, {-0.45, 0.85}};
        double topY = p.getY() + p.getBbHeight() + SELF_STRING_H;
        for (double[] f : from) {
            double sx = p.getX() + rx * f[0], sz = p.getZ() + rz * f[0], sy = p.getY() + f[1];
            double tx = p.getX() + rx * f[0] * 0.4, tz = p.getZ() + rz * f[0] * 0.4;
            for (int k = 0; k < 6; k++) {
                double t = (k + level.random.nextDouble()) / 6.0;
                level.sendParticles(thread, sx + (tx - sx) * t, sy + (topY - sy) * t, sz + (tz - sz) * t, 1, 0, 0, 0, 0);
            }
        }
        level.sendParticles(new DustParticleOptions(Vec3.fromRGB24(Puppet.MAGE_COLOR).toVector3f(), 0.9F), p.getX(), p.getY() + 1.0, p.getZ(), 2, 0.35, 0.6, 0.35, 0);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, p.getX(), p.getY() + 1.0, p.getZ(), 1, 0.3, 0.6, 0.3, 0.005);
    }

    /** 傀儡を消す(時間切れ・持ち主が居ない)。 */
    static void vanish(Puppet e) {
        if (e.level() instanceof ServerLevel level)
            level.sendParticles(new DustParticleOptions(Vec3.fromRGB24(e.color()).toVector3f(), 1.0F), e.getX(), e.getY() + 0.8, e.getZ(), 16, 0.3, 0.6, 0.3, 0);
        e.discard();
    }

    /** 全部消す。 */
    public static void clear(Player p) {
        Squad s = SQUADS.remove(p.getUUID());
        if (s == null) return;
        for (Puppet e : s.list) if (!e.isRemoved()) e.discard();
    }

    @Nullable
    static ServerPlayer ownerOf(Puppet e) {
        if (e.owner() == null || !(e.level() instanceof ServerLevel level)) return null;
        Squad s = SQUADS.get(e.owner());
        if (s == null || !s.list.contains(e)) return null;   // 出し直された・片付けられた
        if (s.owner != null && !s.owner.isRemoved()) return s.owner;
        return Parties.find(level.getServer(), e.owner());
    }

    // ---- 狙いと味方

    public static boolean foe(@Nullable LivingEntity e) {
        return e != null && e.isAlive() && e instanceof Enemy && !(e instanceof Player) && !(e instanceof Puppet);
    }

    /** 狙い: 持ち主が最後に当てた敵 → 持ち主を最後に打った敵 → 傀儡に一番近い敵(持ち主から SEEK 以内)。 */
    @Nullable
    static LivingEntity pickTarget(ServerPlayer p, Puppet e) {
        Squad sq = SQUADS.get(p.getUUID());
        if (sq != null && foe(sq.order) && p.serverLevel().getGameTime() < sq.orderUntil && sq.order.distanceToSqr(p) <= com.mmmo.skill.summon.Summons.LEASH * com.mmmo.skill.summon.Summons.LEASH) return sq.order;
        LivingEntity hit = p.getLastHurtMob();
        if (foe(hit) && p.tickCount - p.getLastHurtMobTimestamp() <= RECENT && hit.distanceToSqr(p) <= SEEK * SEEK * 1.5) return hit;
        LivingEntity by = p.getLastHurtByMob();
        if (foe(by) && by.distanceToSqr(p) <= SEEK * SEEK * 1.5) return by;
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity f : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(SEEK), Puppets::foe)) {
            if (f.distanceToSqr(p) > SEEK * SEEK) continue;
            double d = f.distanceToSqr(e);
            if (d < bestD) {
                best = f;
                bestD = d;
            }
        }
        return best;
    }

    static boolean foeNear(LivingEntity around, double range) {
        return !around.level().getEntitiesOfClass(LivingEntity.class, around.getBoundingBox().inflate(range), f -> foe(f) && f.distanceToSqr(around) <= range * range).isEmpty();
    }

    /** 持ち主・近くの仲間・傀儡(self の range 以内)。 */
    static List<LivingEntity> allies(ServerPlayer p, Puppet self, double range) {
        List<LivingEntity> out = new ArrayList<>();
        for (ServerPlayer m : Parties.near(p, range * 2)) if (m.isAlive() && m.distanceToSqr(self) <= range * range) out.add(m);
        for (Puppet e : present(p)) if (e.distanceToSqr(self) <= range * range) out.add(e);
        return out;
    }

    /** 体力の割合が一番低い味方(below を切っている物だけ。居なければ null)。 */
    @Nullable
    static LivingEntity mostHurt(ServerPlayer p, Puppet self, double range, double below) {
        LivingEntity best = null;
        double bestR = below;
        for (LivingEntity a : allies(p, self, range)) {
            double r = a.getHealth() / a.getMaxHealth();
            if (r < bestR) {
                best = a;
                bestR = r;
            }
        }
        return best;
    }

    /** 弾が素通りする組み合わせ(MagicBolt から): 傀儡の弾は敵以外に当たらない。プレイヤー・傀儡の弾は傀儡に当たらない。 */
    public static boolean passes(@Nullable Entity shooter, Entity target) {
        if (shooter instanceof Puppet) return !(target instanceof LivingEntity l && foe(l));
        return target instanceof Puppet && shooter instanceof Player;
    }

    // ---- 出来事

    /** 術の傀儡の呪文: 敵にだけ当たり、傷は 1 回ごとに傀儡の攻撃力(2026-11-23)。 */
    @SubscribeEvent
    public static void onSpellHit(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer owner && event.getSource() instanceof io.redspace.ironsspellbooks.damage.SpellDamageSource sds) {
            selfSpellDamage(owner, sds, event);
            return;
        }
        if (!(event.getSource().getEntity() instanceof Puppet pu) || !(event.getSource() instanceof io.redspace.ironsspellbooks.damage.SpellDamageSource)) return;
        if (!foe(event.getEntity())) {
            event.setCanceled(true);
            return;
        }
        event.setAmount((float) pu.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE));
    }

    /** プレイヤーと傀儡は傀儡を傷つけない。 */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Puppet)) return;
        Entity src = event.getSource().getEntity();
        if (src instanceof Player || src instanceof Puppet || event.getSource().getDirectEntity() instanceof Puppet) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clear(event.getEntity());
        SELVES.remove(event.getEntity().getUUID());
    }

    /** 傀儡化の糸と光・終わり。 */
    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && !SELVES.isEmpty()) selfTick(p);
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        clear(event.getEntity());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SQUADS.clear();
        SELVES.clear();
    }
}
