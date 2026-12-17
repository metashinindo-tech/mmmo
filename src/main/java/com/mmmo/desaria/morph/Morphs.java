package com.mmmo.desaria.morph;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.Scheduler;
import com.mmmo.core.balance.Baseline;
import com.mmmo.desaria.DesariaData;
import com.mmmo.desaria.Desarias;
import com.mmmo.desaria.Form;
import com.mmmo.desaria.Wish;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.skill.SkillRunner;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 変身型デザリア(依頼者の決定 2026-11-14)。キー B で変身する/解く。変身の間は:
 * 左クリック = 獣の攻撃(Morphs.attack)、スキルの枠 1〜4 = 獣の技(Morphs.move。SkillRunner.use から呼ぶ)、
 * 速さと体力が獣の分だけ上がる、マナを毎秒 最大マナの DRAIN 割減らす(足りなくなると解ける)。
 * 見た目は持ち主の姿の代わりにバニラの獣を描く(client/fx/MorphRender。MorphPayload で本人と見ている人へ送る)。
 * 状態はメモリだけ。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Morphs {

    public static final int TICK = 10;
    /** 毎秒減るマナ(最大マナに対する割合)と、変身を始めるのに要るマナ(同じく割合)。 */
    public static final double DRAIN = 0.03, START = 0.15;
    /** 通常攻撃が当たる前の角度(cos)と、1 回で当たる数。 */
    public static final double CONE_COS = 0.5;
    public static final int MAX_TARGETS = 3;
    public static final int LUNGE_HIT_DELAY = 6, BUFF_TICKS = 200, POISON_TICKS = 100, SLOW_TICKS = 100;
    /** 大猿の掴み投げの水平の速さ、胸叩きで狙いを向けさせる半径(2026-11-24。私の判断)。 */
    static final double GRAB_THROW = 1.3, TAUNT_RANGE = 10;
    public static final ResourceLocation SPEED_ID = Mmmo.id("desaria_morph_speed"), HEALTH_ID = Mmmo.id("desaria_morph_health");

    private static final class State {
        final MorphKind kind;
        long nextAttack;
        final long[] ready = new long[4];
        long lastDrain;
        boolean giantSent;
        /** 確かめ用の変身(/mmmo morph)。デザリアが無くても解けず、マナも減らない。 */
        boolean debug;
        /** スキル「獣化」の変身(スキルボードの獣の血。2026-12-08)。デザリアを見ず、マナが尽きるか同じ枠で解ける。 */
        boolean skill;

        State(MorphKind kind) {
            this.kind = kind;
        }
    }

    private static final Map<UUID, State> ACTIVE = new HashMap<>();

    private Morphs() {}

    @Nullable
    public static MorphKind kind(Player p) {
        DesariaData data = Desarias.get(p);
        if (!data.hatched() || Desarias.form(p) != Form.MORPH) return null;
        return MorphKind.parse(data.arms().variant());
    }

    public static double power(Player p) {
        return 1 + Desarias.get(p).power() * Baseline.data().desaria().powerStep();
    }

    /** 今変身しているか。 */
    public static boolean active(Player p) {
        return ACTIVE.containsKey(p.getUUID());
    }

    @Nullable
    public static MorphKind current(Player p) {
        State s = ACTIVE.get(p.getUUID());
        return s == null ? null : s.kind;
    }

    private static int color(Player p) {
        Wish w = Wish.of(Desarias.get(p).wish());
        return w == null ? 0xFFFFFF : w.color();
    }

    private static float maxMana(ServerPlayer p) {
        return (float) p.getAttributeValue(AttributeRegistry.MAX_MANA);
    }

    // ---- 変身する・解く

    /** 変身する(マナが足りなければ false)。 */
    /** 確かめ用(/mmmo morph): マナを満たして変身する。 */
    public static boolean debugStart(ServerPlayer p, MorphKind kind) {
        clear(p);
        MagicData.getPlayerMagicData(p).setMana(maxMana(p));
        if (!start(p, kind)) return false;
        ACTIVE.get(p.getUUID()).debug = true;
        return true;
    }

    /** スキル「獣化」で変身する(skillboard/Keystones.BEAST。マナが足りなければ false)。 */
    public static boolean startSkill(ServerPlayer p, MorphKind kind) {
        if (active(p)) return true;
        if (!start(p, kind)) return false;
        ACTIVE.get(p.getUUID()).skill = true;
        return true;
    }

    /** スキル「獣化」の変身か。 */
    public static boolean skillActive(Player p) {
        State s = ACTIVE.get(p.getUUID());
        return s != null && s.skill;
    }

    static boolean start(ServerPlayer p, MorphKind kind) {
        MagicData magic = MagicData.getPlayerMagicData(p);
        if (magic.getMana() < maxMana(p) * START) {
            p.displayClientMessage(Component.translatable("mmmo.desaria.morph.no_mana"), true);
            return false;
        }
        State s = new State(kind);
        s.lastDrain = p.serverLevel().getGameTime();
        ACTIVE.put(p.getUUID(), s);
        modify(p.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID, kind.speed + com.mmmo.desaria.FormPassives.morphSpeed(p));
        float hpBefore = p.getHealth() / Math.max(1F, p.getMaxHealth());
        modify(p.getAttribute(Attributes.MAX_HEALTH), HEALTH_ID, kind.health);
        p.setHealth(Math.max(1F, p.getMaxHealth() * hpBefore));
        int color = color(p);
        p.serverLevel().sendParticles(new DustParticleOptions(Vec3.fromRGB24(color).toVector3f(), 1.6F), p.getX(), p.getY() + 0.8, p.getZ(), 40, 0.6, 0.8, 0.6, 0);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.9F, 0.8F);
        broadcast(p, look(p, kind), color);
        com.mmmo.desaria.FormPassives.onMorph(p);
        return true;
    }

    /** 解く(変身していなければ何もしない)。 */
    public static void clear(ServerPlayer p) {
        if (ACTIVE.remove(p.getUUID()) == null) return;
        remove(p.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID);
        float hpBefore = p.getHealth() / Math.max(1F, p.getMaxHealth());
        remove(p.getAttribute(Attributes.MAX_HEALTH), HEALTH_ID);
        if (p.isAlive()) p.setHealth(Math.max(1F, Math.min(p.getMaxHealth(), p.getMaxHealth() * hpBefore)));
        if (p.isAlive()) p.serverLevel().sendParticles(new DustParticleOptions(Vec3.fromRGB24(color(p)).toVector3f(), 1.2F), p.getX(), p.getY() + 0.8, p.getZ(), 20, 0.5, 0.7, 0.5, 0);
        broadcast(p, -1, 0);
    }

    private static void modify(@Nullable AttributeInstance a, ResourceLocation id, double amount) {
        if (a == null) return;
        a.removeModifier(id);
        if (amount != 0) a.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    private static void remove(@Nullable AttributeInstance a, ResourceLocation id) {
        if (a != null) a.removeModifier(id);
    }

    /** 送る見た目の番号(最終スキル「神獣化」の間は GIANT を足す)。 */
    private static int look(ServerPlayer p, MorphKind kind) {
        return kind.ordinal() + (giant(p) ? MorphPayload.GIANT : 0);
    }

    private static boolean giant(Player p) {
        return com.mmmo.desaria.FinalSkill.active(p, Form.MORPH);
    }

    /** 見た目を送り直す(神獣化の始まり)。 */
    public static void refresh(ServerPlayer p) {
        State s = ACTIVE.get(p.getUUID());
        if (s != null) broadcast(p, look(p, s.kind), color(p));
    }

    private static void broadcast(ServerPlayer p, int kind, int color) {
        if (p.connection == null) return;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new MorphPayload(p.getId(), kind, color));
    }

    // ---- 見直し(TICK ごと)

    public static void tick(ServerPlayer p) {
        State dbg = ACTIVE.get(p.getUUID());
        if (dbg != null && dbg.debug) return;
        if (dbg != null && dbg.skill) {   // 獣化: デザリアを見ず、マナだけ減らす
            if (!p.isAlive() || p.isSpectator()) {
                clear(p);
                return;
            }
            if (drain(p, dbg)) p.serverLevel().sendParticles(new DustParticleOptions(Vec3.fromRGB24(color(p)).toVector3f(), 1.0F), p.getX(), p.getY() + 0.6, p.getZ(), 3, 0.4, 0.4, 0.4, 0);
            return;
        }
        MorphKind kind = kind(p);
        boolean want = kind != null && Desarias.manifested(p) && p.isAlive() && !p.isSpectator();
        State s = ACTIVE.get(p.getUUID());
        if (!want) {
            if (s != null) clear(p);
            return;
        }
        if (s == null) {
            // 出せない(マナ不足)なら出し入れの状態を戻す
            if (!start(p, kind) && Desarias.get(p).arms().on()) Desarias.toggleOn(p);
            return;
        }
        // マナを減らし続ける(足りなくなると解ける)
        long now = p.serverLevel().getGameTime();
        // 神獣化の間はマナが減らない。終わったら見た目を戻す
        if (s.giantSent != giant(p)) {
            s.giantSent = giant(p);
            refresh(p);
        }
        if (giant(p)) s.lastDrain = now;
        if (!drain(p, s)) return;
        // 願いの色の粒(誰の変身か分かるように)
        p.serverLevel().sendParticles(new DustParticleOptions(Vec3.fromRGB24(color(p)).toVector3f(), 1.0F), p.getX(), p.getY() + 0.6, p.getZ(), 3, 0.4, 0.4, 0.4, 0);
    }

    /** 1 秒ごとにマナを減らす。足りなければ解いて false。 */
    private static boolean drain(ServerPlayer p, State s) {
        long now = p.serverLevel().getGameTime();
        if (now - s.lastDrain < 20) return true;
        s.lastDrain = now;
        MagicData magic = MagicData.getPlayerMagicData(p);
        float cost = (float) (maxMana(p) * DRAIN * com.mmmo.desaria.FormPassives.morphMana(p) * com.mmmo.playerclass.Mastery.morphMana(p));   // 変身中は極め度 100% 扱いの代わりに 1.5 倍(2026-11-16)
        if (magic.getMana() < cost) {
            p.displayClientMessage(Component.translatable("mmmo.desaria.morph.out_of_mana"), true);
            if (!s.skill && Desarias.get(p).arms().on()) Desarias.toggleOn(p);
            clear(p);
            return false;
        }
        magic.setMana(magic.getMana() - cost);
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new SyncManaPacket(magic));
        return true;
    }

    // ---- 獣の攻撃(左クリック)

    public enum Result { OK, NOT_MORPHED, COOLDOWN }

    public static Result attack(ServerPlayer p) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null) return Result.NOT_MORPHED;
        long now = p.serverLevel().getGameTime();
        if (now < s.nextAttack) return Result.COOLDOWN;
        s.nextAttack = now + s.kind.interval;
        double dmg = p.getAttributeValue(Attributes.ATTACK_DAMAGE) * s.kind.attack * power(p) * (giant(p) ? com.mmmo.desaria.FinalSkill.MORPH_DAMAGE : 1) * com.mmmo.desaria.FormPassives.morphDamage(p);
        List<LivingEntity> hit = front(p, s.kind.reach, MAX_TARGETS);
        if (hit.isEmpty()) hit = com.mmmo.desaria.Breaks.morphMiss(p, s.kind.reach);   // 権能の逆因果(変身): 外れても当たる
        hit = com.mmmo.desaria.BreakWishes.morphTargets(p, hit);   // 権能の縮地・背後(変身)
        Vec3 look = p.getLookAngle();
        MobFx.play(p.serverLevel(), MobFx.Kind.SWEEP, p.position().add(look.x * 1.5, 1.0, look.z * 1.5), p.getYRot(), s.kind.reach * 0.6, color(p));
        anim(p, "attack");
        p.serverLevel().playSound(null, p.blockPosition(), sound(s.kind), SoundSource.PLAYERS, 0.8F, 1.0F);
        for (LivingEntity e : hit) strike(p, e, (float) dmg, s.kind.onHit, HitGrade.LIGHT);
        return Result.OK;
    }

    private static net.minecraft.sounds.SoundEvent sound(MorphKind k) {
        return switch (k) {
            case WOLF -> SoundEvents.WOLF_GROWL;
            case APE -> SoundEvents.IRON_GOLEM_ATTACK;
            case SPIDER -> SoundEvents.SPIDER_AMBIENT;
            case RAVAGER -> SoundEvents.RAVAGER_ATTACK;
        };
    }

    // ---- 獣の技(スキルの枠 1〜4)

    /** 獣の技を使う(SkillRunner.use から。枠 0〜3)。 */
    public static SkillRunner.Result move(ServerPlayer p, int slot) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null || slot < 0 || slot >= s.kind.moves.size()) return SkillRunner.Result.NO_SKILL;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        if (now < s.ready[slot]) {
            p.displayClientMessage(Component.translatable("mmmo.desaria.morph.cooldown", Component.translatable(moveKey(s.kind, slot)), (s.ready[slot] - now + 19) / 20), true);
            return SkillRunner.Result.BUSY;
        }
        MorphKind.Move m = s.kind.moves.get(slot);
        s.ready[slot] = now + Math.round(m.cooldown() * com.mmmo.desaria.FormPassives.morphWait(p));
        float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * m.scale() * power(p) * (giant(p) ? com.mmmo.desaria.FinalSkill.MORPH_DAMAGE : 1) * com.mmmo.desaria.FormPassives.morphDamage(p));
        int color = color(p);
        anim(p, m.id());   // 獣の技の動き(2026-11-23)
        switch (m.type()) {
            case LUNGE -> {
                Vec3 look = p.getLookAngle();
                Vec3 dir = new Vec3(look.x, 0, look.z).normalize();
                double v = Math.min(2.4, 0.5 + m.range() * 0.18);
                p.setDeltaMovement(dir.x * v, 0.35, dir.z * v);
                p.hurtMarked = true;
                level.playSound(null, p.blockPosition(), sound(s.kind), SoundSource.PLAYERS, 1F, 1.1F);
                Scheduler.later(level, LUNGE_HIT_DELAY, () -> {
                    if (!p.isAlive() || !active(p)) return;
                    MobFx.play(level, MobFx.Kind.SHOCKWAVE, p.position(), 2.5, color);
                    for (LivingEntity e : around(p, 2.8, 6)) strike(p, e, dmg, m.effect(), HitGrade.HEAVY);
                });
            }
            case CONE -> {
                Vec3 look = p.getLookAngle();
                MobFx.play(level, m.effect() == MorphKind.Effect.SLOW ? MobFx.Kind.WEB : MobFx.Kind.SWEEP, p.position().add(look.x * m.range() * 0.5, 1.0, look.z * m.range() * 0.5), p.getYRot(), m.range() * 0.7, color);
                level.playSound(null, p.blockPosition(), sound(s.kind), SoundSource.PLAYERS, 1F, 0.9F);
                for (LivingEntity e : front(p, m.range(), 8)) strike(p, e, dmg, m.effect(), HitGrade.HEAVY);
            }
            case AOE -> {
                MobFx.play(level, m.effect() == MorphKind.Effect.POISON ? MobFx.Kind.SPORES : MobFx.Kind.SHOCKWAVE, p.position(), m.range(), color);
                level.playSound(null, p.blockPosition(), sound(s.kind), SoundSource.PLAYERS, 1.1F, 0.7F);
                for (LivingEntity e : around(p, m.range(), 10)) strike(p, e, dmg, m.effect(), HitGrade.HEAVY);
            }
            case GRAB -> {
                // 前の 1 体を掴み、前へ放り投げる(当てた後に跳ね上げる)
                LivingEntity t = null;
                for (LivingEntity e : front(p, m.range(), 1)) t = e;
                level.playSound(null, p.blockPosition(), sound(s.kind), SoundSource.PLAYERS, 1F, 0.8F);
                if (t != null) {
                    strike(p, t, dmg, m.effect(), HitGrade.HEAVY);
                    Vec3 look = p.getLookAngle();
                    Vec3 dir = new Vec3(look.x, 0, look.z).normalize();
                    double k = 1.0 - Math.min(0.8, t.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE));
                    t.setDeltaMovement(dir.x * GRAB_THROW * k, 0.75 * k, dir.z * GRAB_THROW * k);
                    t.hurtMarked = true;
                    MobFx.play(level, MobFx.Kind.SHOCKWAVE, t.position(), 1.5, color);
                }
            }
            case SHOT -> {
                // 見ている先へ岩を投げる: 目の高さから m.range() まで、線から 1 ブロック以内の最初の敵
                Vec3 eye = p.getEyePosition(), dir = p.getLookAngle();
                LivingEntity hit = null;
                double best = Double.MAX_VALUE;
                for (LivingEntity e : around(p, m.range(), 24)) {
                    Vec3 c = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
                    double along = c.dot(dir);
                    if (along <= 0 || along > m.range()) continue;
                    double off = c.subtract(dir.scale(along)).length();
                    if (off <= 1.0 + e.getBbWidth() * 0.5 && along < best) {
                        best = along;
                        hit = e;
                    }
                }
                double len = hit == null ? m.range() : best;
                for (double d = 1; d < len; d += 0.6)
                    level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()),
                            eye.x + dir.x * d, eye.y + dir.y * d, eye.z + dir.z * d, 2, 0.1, 0.1, 0.1, 0);
                level.playSound(null, p.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 1.2F, 0.6F);
                if (hit != null) {
                    strike(p, hit, dmg, m.effect(), HitGrade.HEAVY);
                    MobFx.play(level, MobFx.Kind.SHOCKWAVE, hit.position(), 1.6, color);
                }
            }
            case BUFF -> {
                MobFx.play(level, MobFx.Kind.ROAR, p.position().add(0, 1, 0), 3.0, color);
                level.playSound(null, p.blockPosition(), s.kind == MorphKind.WOLF ? SoundEvents.WOLF_HOWL : SoundEvents.POLAR_BEAR_WARNING, SoundSource.PLAYERS, 1.2F, 1.0F);
                if (m.effect() == MorphKind.Effect.HASTE) {
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, BUFF_TICKS, 1));
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, BUFF_TICKS, 1));
                } else {
                    p.addEffect(new MobEffectInstance(com.mmmo.core.registry.ModEffects.BULWARK, BUFF_TICKS, 1));   // 守り 20%(耐性 II の別の掛け算 −40% から。受ける傷の軽減の枠へ。2026-12-08)
                    // 胸叩き(大猿): 周りの敵の狙いを自分へ向ける
                    if (m.effect() == MorphKind.Effect.TAUNT)
                        for (LivingEntity e : around(p, TAUNT_RANGE, 16)) if (e instanceof net.minecraft.world.entity.Mob mob) mob.setTarget(p);
                }
            }
        }
        return SkillRunner.Result.OK;
    }

    /** 獣の技の動きを、本人と見ている人へ知らせる(作り直した獣だけが動く。client/fx/MorphRender)。 */
    public static void anim(ServerPlayer p, String move) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null || MorphBeast.anim(s.kind, move) == null) return;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new MorphAnimPayload(p.getId(), move));
    }

    public static String moveKey(MorphKind k, int slot) {
        return "desaria.mmmo.morph." + k.id + ".move." + k.moves.get(slot).id();
    }

    /** 次に使えるまでの tick(枠 0〜3。変身していなければ 0)。 */
    public static long moveLeft(ServerPlayer p, int slot) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null || slot < 0 || slot >= 4) return 0;
        return Math.max(0, s.ready[slot] - p.serverLevel().getGameTime());
    }

    // ---- 当てる

    private static void strike(ServerPlayer p, LivingEntity e, float dmg, MorphKind.Effect effect, HitGrade grade) {
        ServerLevel level = p.serverLevel();
        HitFeel.play(level, p, e, HitFeel.hitPos(p, e), grade, color(p));
        e.invulnerableTime = 0;
        if (!e.hurt(p.damageSources().playerAttack(p), dmg)) return;
        switch (effect) {
            case POISON -> e.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_TICKS, 1), p);
            case SLOW -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 2), p);
            case KNOCK -> {
                Vec3 away = e.position().subtract(p.position());
                e.knockback(1.0, -away.x, -away.z);
            }
            default -> { }
        }
    }

    private static boolean foe(LivingEntity e) {
        return e.isAlive() && e instanceof Enemy && !(e instanceof Player);
    }

    /** 前(向いている方の扇)に居る敵、近い順。 */
    static List<LivingEntity> front(ServerPlayer p, double range, int max) {
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), Morphs::foe)) {
            Vec3 to = e.position().subtract(p.position());
            Vec3 toFlat = new Vec3(to.x, 0, to.z);
            double d = toFlat.length();
            if (d > range + e.getBbWidth() * 0.5) continue;
            if (d > 0.8 && toFlat.normalize().dot(flat) < CONE_COS) continue;
            out.add(e);
        }
        out.sort((a, b) -> Double.compare(a.distanceToSqr(p), b.distanceToSqr(p)));
        return out.size() > max ? out.subList(0, max) : out;
    }

    static List<LivingEntity> around(ServerPlayer p, double r, int max) {
        List<LivingEntity> out = new ArrayList<>(p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r, 2, r), e -> foe(e) && e.distanceToSqr(p) <= (r + 0.5) * (r + 0.5)));
        out.sort((a, b) -> Double.compare(a.distanceToSqr(p), b.distanceToSqr(p)));
        return out.size() > max ? out.subList(0, max) : out;
    }

    // ---- 出来事

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % TICK == 0) tick(p);
    }

    /** 見始めた人へ、その人の変身を送る。 */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer viewer) {
            State s = ACTIVE.get(target.getUUID());
            if (s != null) PacketDistributor.sendToPlayer(viewer, new MorphPayload(target.getId(), look(target, s.kind), color(target)));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) clear(p);
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) clear(p);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
    }
}
