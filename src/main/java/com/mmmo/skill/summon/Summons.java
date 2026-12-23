package com.mmmo.skill.summon;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillRunner;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 召喚士(依頼者の決定 2026-11-22: 6 つ目の基本職・5 種の武器を全部召喚士の武器として扱う・左クリックは号令(武器の通常攻撃は出ない)・呼ぶ物は前のデザリアの召喚を流用)。
 * 呼んだ物の強さは持っている武器の攻撃力(依頼者の指示「召喚物の性能は持っている武器依存」)。
 * スキルで種類ごとに呼び(LIFE で消える。もう一度使うと数を満たし時間を延ばす)、左クリックの号令(order)で狙いを決める。
 * 号令が無ければ、持ち主が最近叩いた敵、それも無ければ SEEK の内の一番近い敵を狙う。呼んだ物が居ない時の号令は弱い光の弾(BOLT)。
 * 必殺技「一斉突撃」(charge): 居る物が全部、狙いへ飛び込み、1 体につき周り CHARGE_RADIUS の敵へ攻撃力 × 倍率。
 * 1 回の傷 = 持ち主の攻撃力 × 種類の倍率 × 特性 TRAIT。傷は持ち主の物として数える(経験値・落とし物)。マナは呼ぶ時だけ(スキルの mana)。
 * 状態はメモリだけ(呼んだ物は保存しない)。数値は私の判断。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Summons {

    public static final String EFFECT = "familiar", CHARGE = "charge", SHIFT = "shift", STORM = "storm";
    /**
     * 精霊使い(召喚士の第 3 の上級職。依頼者の指示 2026-11-22): 精霊の属性は 火 → 水 → 風 → 土 の順に切り替える(SHIFT)。
     * 当たると属性の傷(敵の属性の守り・弱点が効く)と、火 = 火傷・水 = 凍え・土 = 確率で気絶・風 = 押し返し。特性「精霊の加護」: 弱点を突くと SPIRIT_WEAK 倍。
     * 必殺技「四大の嵐」(STORM): 狙いの周り STORM_RADIUS に 4 つの属性を 1 回ずつ(各 攻撃力 × 倍率)。数値は私の判断。
     */
    public static final java.util.List<com.mmmo.combat.element.Element> SPIRITS = java.util.List.of(com.mmmo.combat.element.Element.FIRE,
            com.mmmo.combat.element.Element.WATER, com.mmmo.combat.element.Element.AIR, com.mmmo.combat.element.Element.EARTH);
    public static final double SPIRIT_WEAK = 1.3, STORM_RADIUS = 4.0, EARTH_STUN = 0.25;
    public static final int BURN_TICKS = 60, FREEZE_TICKS = 30, STUN_TICKS = 15;
    public static final String ELEMENTALIST = "elementalist";
    private static final Map<UUID, com.mmmo.combat.element.Element> ELEMENT = new HashMap<>();
    public static final int TICK = 10, RECENT = 100, LIFE = 40 * 20, ORDER_TIME = 200;
    public static final double SEEK = 12.0, LEASH = 24.0, SHIELD_RANGE = 4.0, ORDER_RANGE = 24.0, CHARGE_RADIUS = 3.0;
    /** 召喚士の特性「使い魔の絆」: 呼んだ物の傷 ×1.2(上級職でも残る)。 */
    public static final double TRAIT = 1.2;
    /** 呼んだ物が居ない時の号令の光の弾(攻撃力 × BOLT)。 */
    public static final float BOLT = 0.6F;
    /** 号令の間隔(tick)。 */
    public static final int ORDER_COOLDOWN = 10;
    /** 呼んだ物の色(召喚士の紫)。 */
    public static final int COLOR = 0xB48CFF;
    /** マナが足りずに攻撃しなかった時の待ち(tick)。 */
    public static final int NO_MANA_WAIT = 20;
    /** 呼んだ物の攻撃 1 回のマナの基準(attackMana。私の判断 2026-11-23)。 */
    public static final double MANA_RATE = 0.006;
    /** 召喚士のパッシブ(依頼者の指示 2026-11-23): 最大体力 × 0.8(ClassDef.hpScale)・最大マナ × 0.9・与える傷 × 0.85。 */
    public static final float PASSIVE_HP = 0.9F, PASSIVE_MANA = 0.9F, PASSIVE_DAMAGE = 0.7F;   // 体力 0.8 → 0.9・与える傷 0.85 → 0.7(依頼者 2026-12-08)

    private static final class Member {
        final UUID id;
        final SummonKind kind;
        long until;

        Member(UUID id, SummonKind kind, long until) {
            this.id = id;
            this.kind = kind;
            this.until = until;
        }
    }

    private static final class Squad {
        final List<Member> members = new ArrayList<>();
        @Nullable
        LivingEntity order;
        long orderUntil, nextOrder;
        @Nullable
        LivingEntity target;
        @Nullable
        ServerPlayer owner;
    }

    private static final Map<UUID, Squad> SQUADS = new HashMap<>();

    private Summons() {}

    private static Squad squad(ServerPlayer p) {
        Squad s = SQUADS.computeIfAbsent(p.getUUID(), k -> new Squad());
        s.owner = p;
        return s;
    }

    /** 召喚士か(上級職でも基本職は召喚士のまま)。 */
    public static boolean summoner(Player p) {
        return p instanceof ServerPlayer sp && ClassDefs.SUMMONER.equals(Progression.get(sp).classId());
    }

    /** 1 回の傷。 */
    public static float damage(ServerPlayer owner, SummonKind kind) {
        return (float) (owner.getAttributeValue(Attributes.ATTACK_DAMAGE) * kind.damage * TRAIT);
    }

    /** 体力。 */
    public static float health(ServerPlayer owner, SummonKind kind) {
        return (float) Math.max(4, owner.getMaxHealth() * kind.health);
    }

    /** 今出ている物。 */
    public static List<Entity> present(ServerPlayer p) {
        List<Entity> out = new ArrayList<>();
        Squad s = SQUADS.get(p.getUUID());
        if (s == null) return out;
        for (Member m : s.members) {
            Entity e = p.serverLevel().getEntity(m.id);
            if (e != null && e.isAlive()) out.add(e);
        }
        return out;
    }

    /** 精霊の盾(精霊使い。依頼者の指示 2026-11-27): 出ている精霊を 1 つ砕き、持ち主の体力を全部戻す。 */
    public static final String SPIRIT_SHIELD = "spirit_shield";
    public static final net.minecraft.resources.ResourceLocation GUARD_AFTER_ID = com.mmmo.Mmmo.id("spirit_shield_after");

    public static int spiritShield(ServerPlayer p) {
        Squad s = SQUADS.get(p.getUUID());
        if (s == null) return 0;
        for (Member m : new ArrayList<>(s.members)) {
            if (m.kind != SummonKind.SPIRIT || !(p.serverLevel().getEntity(m.id) instanceof Entity e) || !e.isAlive()) continue;
            p.serverLevel().sendParticles(ParticleTypes.GLOW, e.getX(), e.getY() + 0.4, e.getZ(), 16, 0.3, 0.3, 0.3, 0.05);
            e.discard();
            s.members.remove(m);
            p.setHealth(p.getMaxHealth());
            int after = com.mmmo.skillboard.UniqueLines.count(p, SPIRIT_SHIELD, "guard_after");   // 専用強化: 砕いた後 受ける傷 −15%(2026-12-08)
            if (after > 0) com.mmmo.skill.JobSkills.tempAttribute(p.serverLevel(), p, com.mmmo.core.registry.ModAttributes.DAMAGE_REDUCTION, GUARD_AFTER_ID,
                    com.mmmo.skillboard.UniqueLines.GUARD_AFTER * after, com.mmmo.skillboard.UniqueLines.GUARD_TICKS);
            p.serverLevel().playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1F, 1.2F);
            return 1;
        }
        return 0;
    }

    /** 種類 kind の今出ている数。 */
    public static int count(ServerPlayer p, SummonKind kind) {
        int n = 0;
        Squad s = SQUADS.get(p.getUUID());
        if (s == null) return 0;
        for (Member m : s.members) if (m.kind == kind && p.serverLevel().getEntity(m.id) instanceof Entity e && e.isAlive()) n++;
        return n;
    }

    /** 今の号令の狙い(無ければ null)。 */
    @Nullable
    public static LivingEntity orderTarget(ServerPlayer p) {
        Squad s = SQUADS.get(p.getUUID());
        return s == null || s.order == null || !s.order.isAlive() || p.serverLevel().getGameTime() > s.orderUntil ? null : s.order;
    }

    /** 全部しまう。 */
    public static void clear(ServerPlayer p) {
        Squad s = SQUADS.remove(p.getUUID());
        if (s == null) return;
        for (ServerLevel level : p.server.getAllLevels()) {
            for (Member m : s.members) {
                Entity e = level.getEntity(m.id);
                if (e != null) e.discard();
            }
        }
    }

    /** 倒れた(エンティティの die から)。見直しで一覧から外すので、ここでは何もしない。 */
    static void lost(ServerPlayer p, int slot) {}

    // ---- スキル

    /** スキルが使えるか(使えない時はマナもクールタイムも使わない)。一斉突撃は呼んだ物が居る時だけ。 */
    @Nullable
    public static SkillRunner.Result check(ServerPlayer p, SkillDef def) {
        if (CHARGE.equals(def.spell())) return present(p).isEmpty() ? SkillRunner.Result.NO_TARGET : null;
        if (SHIFT.equals(def.spell()) || GiantFists.SPELL.equals(def.spell())) return null;
        if (STORM.equals(def.spell())) return stormTarget(p) == null ? SkillRunner.Result.NO_TARGET : null;
        if (SPIRIT_SHIELD.equals(def.spell())) return count(p, SummonKind.SPIRIT) == 0 ? SkillRunner.Result.NO_TARGET : null;
        return SummonKind.of(def.spell()) == null ? SkillRunner.Result.CONDITION : null;
    }

    public static int cast(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        if (!(caster instanceof ServerPlayer p)) return 0;
        if (CHARGE.equals(def.spell())) return charge(p, def);
        if (SHIFT.equals(def.spell())) {
            shift(p);
            return 1;
        }
        if (STORM.equals(def.spell())) return storm(p, def);
        if (GiantFists.SPELL.equals(def.spell())) return GiantFists.summon(p);   // 巨き拳(2026-11-26)
        if (SPIRIT_SHIELD.equals(def.spell())) return spiritShield(p);
        SummonKind kind = SummonKind.of(def.spell());
        return kind == null ? 0 : call(p, kind);
    }

    /** 種類 kind を呼ぶ: 出ている物の時間を延ばし、足りない数を出す。出した数を返す。 */
    public static int call(ServerPlayer p, SummonKind kind) {
        Squad s = squad(p);
        String skill = switch (kind) {   // 呼び出しの持続の専用強化(2026-12-08)
            case BEAST -> "summon_beast";
            case CRYSTAL -> "summon_crystal";
            case SPIRIT -> "spirit_call";
            default -> "";
        };
        long until = p.serverLevel().getGameTime() + Math.round(LIFE * com.mmmo.skillboard.UniqueLines.step(p, skill, "duration", com.mmmo.skillboard.UniqueLines.DURATION));
        int have = 0;
        for (Member m : s.members) {
            if (m.kind != kind || !(p.serverLevel().getEntity(m.id) instanceof Entity e) || !e.isAlive()) continue;
            m.until = until;
            have++;
        }
        int made = 0;
        for (int slot = have; slot < kind.count + com.mmmo.skillboard.Keystones.extraSummons(p); slot++) {   // 群れの主: +1
            Entity e = spawn(p, kind, slot);
            if (e == null) continue;
            s.members.add(new Member(e.getUUID(), kind, until));
            made++;
        }
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.PLAYERS, 0.6F, 1.3F);
        return Math.max(1, made);
    }

    @Nullable
    private static Entity spawn(ServerPlayer p, SummonKind kind, int slot) {
        ServerLevel level = p.serverLevel();
        LivingEntity e;
        if (kind == SummonKind.BEAST) {
            SummonWolf wolf = ModEntityTypes.SUMMON_WOLF.get().create(level);
            if (wolf == null) return null;
            wolf.setup(p, slot, COLOR);
            e = wolf;
        } else {
            FloatingSummon f = ModEntityTypes.FLOATING_SUMMON.get().create(level);
            if (f == null) return null;
            if (kind == SummonKind.SPIRIT) f.setup(p.getUUID(), slot, kind, element(p).color, spiritItem(element(p)));
            else f.setup(p.getUUID(), slot, kind, COLOR, item(kind));
            e = f;
        }
        var hp = e.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(health(p, kind));
        var atk = e.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) atk.setBaseValue(damage(p, kind));
        e.setHealth(e.getMaxHealth());
        double a = (slot + kind.ordinal() * 0.7) * Math.PI * 2 / 3;
        e.moveTo(p.getX() + Math.cos(a) * 1.5, p.getY() + (e instanceof FloatingSummon ? 1.5 : 0), p.getZ() + Math.sin(a) * 1.5, p.getYRot(), 0);
        level.addFreshEntity(e);
        level.sendParticles(new DustParticleOptions(Vec3.fromRGB24(COLOR).toVector3f(), 1.2F), e.getX(), e.getY() + 0.5, e.getZ(), 16, 0.3, 0.4, 0.3, 0);
        return e;
    }

    // ---- 精霊使い

    /** 今の精霊の属性(既定は火)。 */
    public static com.mmmo.combat.element.Element element(ServerPlayer p) {
        return ELEMENT.getOrDefault(p.getUUID(), SPIRITS.get(0));
    }

    /** 精霊の属性を次へ(火 → 水 → 風 → 土 → 火)。出ている精霊も変わる。 */
    public static com.mmmo.combat.element.Element shift(ServerPlayer p) {
        com.mmmo.combat.element.Element next = SPIRITS.get((SPIRITS.indexOf(element(p)) + 1) % SPIRITS.size());
        ELEMENT.put(p.getUUID(), next);
        for (Entity e : present(p))
            if (e instanceof FloatingSummon f && f.kind() == SummonKind.SPIRIT) {
                f.setup(p.getUUID(), f.slot(), SummonKind.SPIRIT, next.color, spiritItem(next));
                p.serverLevel().sendParticles(new DustParticleOptions(Vec3.fromRGB24(next.color).toVector3f(), 1.4F), f.getX(), f.getY() + 0.4, f.getZ(), 12, 0.3, 0.3, 0.3, 0);
            }
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.spirit.element", net.minecraft.network.chat.Component.translatable(next.nameKey()).withColor(next.color)), true);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.2F);
        return next;
    }

    /** 精霊の見た目の芯のアイテム。 */
    public static ItemStack spiritItem(com.mmmo.combat.element.Element e) {
        return new ItemStack(switch (e) {
            case FIRE -> Items.FIRE_CHARGE;
            case WATER -> Items.HEART_OF_THE_SEA;
            case AIR -> Items.WIND_CHARGE;
            default -> Items.MOSS_BLOCK;
        });
    }

    /** 属性の傷(敵の属性の守り・弱点が効く。精霊の加護: 弱点なら SPIRIT_WEAK 倍)。 */
    public static float elemental(LivingEntity victim, float damage, com.mmmo.combat.element.Element e) {
        return elemental(null, victim, damage, e);
    }

    /** owner = 持ち主(精霊の巡りの専用強化: 弱点 +WEAK ずつ。2026-12-08)。 */
    public static float elemental(@javax.annotation.Nullable ServerPlayer owner, LivingEntity victim, float damage, com.mmmo.combat.element.Element e) {
        if (!(victim instanceof com.mmmo.mob.MmmoMob m)) return damage;
        double out = com.mmmo.combat.element.Elements.outgoing(damage, Map.of(e, 1F), Map.of(), Map.of(e, com.mmmo.combat.element.Elements.mobDefense(m, e)));
        if (com.mmmo.combat.element.Elements.mobDefenseRatio(m, e) < 0)
            out *= SPIRIT_WEAK + (owner == null ? 0 : com.mmmo.skillboard.UniqueLines.WEAK * com.mmmo.skillboard.UniqueLines.count(owner, "spirit_shift", "weak"));
        return (float) Math.max(0, out);
    }

    /** 属性の当たり 1 回(傷と、属性ごとの状態)。持ち主の手柄。 */
    public static boolean elementHit(ServerLevel level, LivingEntity from, ServerPlayer owner, LivingEntity victim, float damage, com.mmmo.combat.element.Element e) {
        if (!foe(victim)) return false;
        HitFeel.play(level, from, victim, HitFeel.hitPos(from, victim), HitGrade.LIGHT, e.color);
        victim.invulnerableTime = 0;
        boolean hit = victim.hurt(from.damageSources().source(DamageTypes.MOB_ATTACK, from, owner), elemental(owner, victim, damage, e));
        if (!hit || !victim.isAlive()) return hit;
        switch (e) {
            case FIRE -> com.mmmo.mob.status.Statuses.apply(victim, com.mmmo.core.registry.ModEffects.BURN, BURN_TICKS, 0, owner);
            case WATER -> com.mmmo.mob.status.Statuses.apply(victim, com.mmmo.core.registry.ModEffects.FREEZE, FREEZE_TICKS);
            case EARTH -> {
                if (level.random.nextDouble() < EARTH_STUN) com.mmmo.mob.status.Statuses.apply(victim, com.mmmo.core.registry.ModEffects.STUN, STUN_TICKS);
            }
            default -> {
                Vec3 push = victim.position().subtract(from.position()).multiply(1, 0, 1);
                if (push.lengthSqr() > 1.0E-4) victim.push(push.normalize().x * 0.5, 0.15, push.normalize().z * 0.5);
            }
        }
        return true;
    }

    /** 精霊の一撃: 精霊から狙いへ光の筋を引いて当てる。 */
    private static void spiritHit(FloatingSummon f, ServerPlayer owner, LivingEntity target) {
        if (!payAttack(f)) {
            f.cooldown = NO_MANA_WAIT;
            return;
        }
        f.cooldown = SummonKind.SPIRIT.interval;
        ServerLevel level = owner.serverLevel();
        com.mmmo.combat.element.Element e = element(owner);
        Vec3 a = f.position().add(0, 0.4, 0), b = target.position().add(0, target.getBbHeight() * 0.5, 0);
        DustParticleOptions dust = new DustParticleOptions(Vec3.fromRGB24(e.color).toVector3f(), 1.0F);
        for (int i = 0; i <= 8; i++) {
            Vec3 at = a.lerp(b, i / 8.0);
            level.sendParticles(dust, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0);
        }
        elementHit(level, f, owner, target, (float) f.getAttributeValue(Attributes.ATTACK_DAMAGE), e);
    }

    @Nullable
    private static LivingEntity stormTarget(ServerPlayer p) {
        LivingEntity t = orderTarget(p);
        if (t == null) t = looked(p, ORDER_RANGE);
        return t != null ? t : nearest(p, SEEK);
    }

    /** 四大の嵐: 狙いの周りに 4 つの属性を 1 回ずつ。当てた敵の数を返す。 */
    public static int storm(ServerPlayer p, SkillDef def) {
        LivingEntity t = stormTarget(p);
        if (t == null) return 0;
        ServerLevel level = p.serverLevel();
        Vec3 at = t.position();
        float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * def.scale() * TRAIT * com.mmmo.loot.Cards.ultimateScale(p));
        java.util.Set<LivingEntity> hit = new java.util.HashSet<>();
        int ordinal = 0;
        for (com.mmmo.combat.element.Element e : SPIRITS) {
            // 属性ごとの柱を、相手の周りの 4 か所に(2026-12-23)
            double an = Math.PI / 2 * ordinal++ + 0.6;
            com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.MIX, at.add(Math.cos(an) * STORM_RADIUS * 0.4, 0, Math.sin(an) * STORM_RADIUS * 0.4), 0F, 1.2F, com.mmmo.skill.fx.BookFx.angle(def, 360), e.color, false, p);
            for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(STORM_RADIUS), Summons::foe))
                if (v.distanceToSqr(at) <= STORM_RADIUS * STORM_RADIUS && elementHit(level, p, p, v, dmg, e)) hit.add(v);
        }
        level.playSound(null, t.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.7F, 1.4F);
        return Math.max(1, hit.size());
    }

    /** 浮かぶ物の見た目のアイテム(刃 = 鉄の剣、盾 = 盾、結晶 = 紫水晶の塊)。 */
    public static ItemStack item(SummonKind kind) {
        return switch (kind) {
            case BLADE -> new ItemStack(Items.IRON_SWORD);
            case SHIELD -> new ItemStack(Items.SHIELD);
            case CRYSTAL -> new ItemStack(Items.AMETHYST_CLUSTER);
            default -> ItemStack.EMPTY;
        };
    }

    /**
     * 号令(召喚士の左クリック): 見ている先の敵を狙わせる。呼んだ物が居なければ、弱い光の弾を撃つ。
     * 何かしたら true。
     */
    public static boolean order(ServerPlayer p) {
        if (!summoner(p) || p.isSpectator() || !p.isAlive()) return false;
        Squad s = squad(p);
        long now = p.serverLevel().getGameTime();
        if (now < s.nextOrder) return false;
        s.nextOrder = now + ORDER_COOLDOWN;
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        if (present(p).isEmpty()) {
            MagicBolt bolt = MagicBolt.shoot(p, HitGrade.LIGHT, BOLT);
            if (bolt != null) bolt.setColor(COLOR);
            return bolt != null;
        }
        LivingEntity t = looked(p, ORDER_RANGE);
        if (t == null) return false;
        s.order = t;
        s.orderUntil = now + ORDER_TIME;
        s.target = t;
        p.serverLevel().sendParticles(new DustParticleOptions(Vec3.fromRGB24(COLOR).toVector3f(), 1.4F), t.getX(), t.getY() + t.getBbHeight() + 0.3, t.getZ(), 10, 0.2, 0.2, 0.2, 0);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.5F, 1.5F);
        return true;
    }

    /** 見ている向きに一番近い敵(range の内。向きから 15 度の内を優先し、無ければ 40 度の内)。 */
    @Nullable
    public static LivingEntity looked(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), Summons::foe)) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            double d = to.length();
            if (d > range || d < 1.0E-3) continue;
            double cos = to.scale(1 / d).dot(look);
            if (cos < Math.cos(Math.toRadians(40))) continue;
            double score = (1 - cos) * 40 + d * 0.05;
            if (score < bestScore) {
                best = e;
                bestScore = score;
            }
        }
        return best;
    }

    /** 一斉突撃: 居る物が全部、狙いへ飛び込む。1 体につき周り CHARGE_RADIUS の敵へ攻撃力 × def.scale。 */
    public static int charge(ServerPlayer p, SkillDef def) {
        List<Entity> all = present(p);
        if (all.isEmpty()) return 0;
        LivingEntity t = orderTarget(p);
        if (t == null) t = looked(p, ORDER_RANGE);
        if (t == null) t = nearest(p, SEEK);
        if (t == null) return 0;
        ServerLevel level = p.serverLevel();
        float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * def.scale() * TRAIT * com.mmmo.loot.Cards.ultimateScale(p));
        int n = 0;
        for (Entity e : all) {
            if (!(e instanceof LivingEntity le)) continue;
            Vec3 at = t.position();
            e.teleportTo(at.x + (level.random.nextDouble() - 0.5), at.y + (e instanceof FloatingSummon ? 1.2 : 0), at.z + (level.random.nextDouble() - 0.5));
            com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.MIX, at, level.random.nextFloat() * 360F, com.mmmo.skill.fx.BookFx.scaleOf(t), com.mmmo.skill.fx.BookFx.angle(def, 360), COLOR, true, p);   // 1 体ごとに衝撃くさび(2026-12-23)
            for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(CHARGE_RADIUS), Summons::foe)) {
                if (v.distanceToSqr(at) > CHARGE_RADIUS * CHARGE_RADIUS) continue;
                HitFeel.play(level, le, v, HitFeel.hitPos(le, v), HitGrade.HEAVY, COLOR);
                v.invulnerableTime = 0;
                v.hurt(le.damageSources().source(DamageTypes.MOB_ATTACK, le, p), dmg);
            }
            n++;
        }
        level.playSound(null, t.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.8F, 1.2F);
        return n;
    }

    // ---- 見直し

    /** 見直し(TICK ごと): 時間切れ・離れすぎを片づけ、狙いを決め、攻撃力を合わせ直す。 */
    public static void tick(ServerPlayer p) {
        Squad s = SQUADS.get(p.getUUID());
        if (s == null) return;
        if (!summoner(p) || p.isSpectator() || !p.isAlive()) {
            clear(p);
            return;
        }
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        List<Entity> alive = new ArrayList<>();
        for (Member m : new ArrayList<>(s.members)) {
            Entity e = level.getEntity(m.id);
            if (e == null || !e.isAlive() || now > m.until) {
                if (e != null && e.isAlive()) {
                    level.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 0.4, e.getZ(), 6, 0.2, 0.2, 0.2, 0.02);
                    e.discard();
                }
                s.members.remove(m);
                continue;
            }
            if (e.distanceToSqr(p) > LEASH * LEASH) e.teleportTo(p.getX(), p.getY() + 1, p.getZ());
            alive.add(e);
            if (e instanceof LivingEntity le) {
                var atk = le.getAttribute(Attributes.ATTACK_DAMAGE);
                float dmg = damage(p, m.kind);
                if (atk != null && atk.getBaseValue() != dmg) atk.setBaseValue(dmg);
            }
        }
        if (s.members.isEmpty()) {
            SQUADS.remove(p.getUUID());
            return;
        }
        s.target = pickTarget(p, s);
        for (Entity e : alive) if (e instanceof Mob m) m.setTarget(s.target);
    }

    @Nullable
    private static LivingEntity pickTarget(ServerPlayer p, Squad s) {
        LivingEntity o = orderTarget(p);
        if (o != null) return o;
        LivingEntity hit = p.getLastHurtMob();
        if (foe(hit) && p.tickCount - p.getLastHurtMobTimestamp() <= RECENT && hit.distanceToSqr(p) <= SEEK * SEEK * 1.5) return hit;
        LivingEntity by = p.getLastHurtByMob();
        if (foe(by) && by.distanceToSqr(p) <= SEEK * SEEK) return by;
        return nearest(p, SEEK);
    }

    static boolean foe(@Nullable LivingEntity e) {
        // 攻城戦のユニットは自分から狙わない(味方かどうかを持ち主なしでは決められない。傷の可否は world/SiegeUnits.onIncoming。2026-12-09)
        return e != null && e.isAlive() && e instanceof Enemy && !(e instanceof Player) && !(e instanceof Summoned) && !com.mmmo.skill.summon.Necromancy.raised(e)
                && !com.mmmo.world.SiegeUnits.isUnit(e);
    }

    @Nullable
    private static LivingEntity nearest(ServerPlayer p, double range) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), Summons::foe)) {
            double d = e.distanceToSqr(p);
            if (d <= range * range && d < bestD) {
                best = e;
                bestD = d;
            }
        }
        return best;
    }

    // ---- 浮かぶ物の毎 tick

    private static void drive(ServerPlayer p) {
        Squad s = SQUADS.get(p.getUUID());
        if (s == null) return;
        ServerLevel level = p.serverLevel();
        double t = level.getGameTime();
        LivingEntity target = s.target != null && s.target.isAlive() ? s.target : null;
        int n = Math.max(1, s.members.size());
        for (Member m : s.members) {
            if (m.kind == SummonKind.BEAST || !(level.getEntity(m.id) instanceof FloatingSummon f) || !f.isAlive()) continue;
            double a = t * 0.06 + f.slot() * Math.PI * 2 / n + m.kind.ordinal();
            Vec3 home = switch (m.kind) {
                case SHIELD -> p.position().add(facing(p, target).scale(1.4)).add(0, 1.0, 0);
                case CRYSTAL -> p.position().add(Math.cos(a) * 1.3, 2.3 + 0.2 * Math.sin(t * 0.1 + f.slot()), Math.sin(a) * 1.3);
                default -> p.position().add(Math.cos(a) * 1.6, 1.4, Math.sin(a) * 1.6);
            };
            f.setTarget(target);
            if (target == null) {
                f.goal(home);
                continue;
            }
            Vec3 at = target.position().add(0, target.getBbHeight() * 0.5, 0);
            double reach = m.kind.range;
            switch (m.kind) {
                case BLADE -> {
                    if (f.cooldown > m.kind.interval / 2) f.goal(home);
                    else {
                        f.goal(at.add(Math.cos(a) * 0.6, 0, Math.sin(a) * 0.6));
                        if (f.cooldown <= 0 && f.position().distanceTo(at) <= reach) hit(f, target, m.kind);
                    }
                }
                case SHIELD -> {
                    f.goal(home);
                    if (f.cooldown <= 0 && target.distanceTo(f) <= reach) hit(f, target, m.kind);
                }
                case CRYSTAL -> {
                    f.goal(home);
                    if (f.cooldown <= 0 && target.distanceTo(f) <= reach) shoot(f, p, m.kind);
                }
                case SPIRIT -> {
                    f.goal(p.position().add(Math.cos(a) * 1.6, 1.8 + 0.25 * Math.sin(t * 0.12 + f.slot()), Math.sin(a) * 1.6));
                    if (f.cooldown <= 0 && target.distanceTo(f) <= reach) spiritHit(f, p, target);
                }
                default -> f.goal(home);
            }
        }
    }

    private static Vec3 facing(ServerPlayer p, @Nullable LivingEntity target) {
        Vec3 d = target != null ? target.position().subtract(p.position()) : p.getLookAngle();
        d = new Vec3(d.x, 0, d.z);
        return d.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : d.normalize();
    }

    private static void hit(FloatingSummon f, LivingEntity target, SummonKind kind) {
        if (!payAttack(f)) {
            f.cooldown = NO_MANA_WAIT;
            return;
        }
        f.cooldown = kind.interval;
        strike(f, target);
    }

    private static void shoot(FloatingSummon f, ServerPlayer owner, SummonKind kind) {
        if (!payAttack(f)) {
            f.cooldown = NO_MANA_WAIT;
            return;
        }
        f.cooldown = kind.interval;
        MagicBolt bolt = MagicBolt.shoot(f, HitGrade.LIGHT, 1F);
        if (bolt != null) {
            bolt.setOwner(owner);
            bolt.setColor(f.color());
        }
    }

    /**
     * 呼んだ物の攻撃 1 回のマナ(依頼者の指示 2026-11-23「攻撃する度にマナ。傷に合わせると強くなった時に足りないので基準を作る」)。
     * 持ち主の最大マナ × MANA_RATE × 種類の傷の倍 × 攻撃の間(秒)。最大マナに比べた割合なので、強くなっても重さが変わらない。
     * 速く打つ物ほど 1 回は安く、1 秒あたりは種類の傷の倍に比例する(獣 1 体で最大マナの 0.48% / 秒)。
     */
    public static float attackMana(ServerPlayer owner, SummonKind kind) {
        return (float) (owner.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA) * MANA_RATE * kind.damage * kind.interval / 20.0);
    }

    /** 呼んだ物の攻撃 1 回のマナを払う。足りない・持ち主が居ないなら false(攻撃しない)。 */
    public static boolean payAttack(LivingEntity summon) {
        if (!(summon instanceof Summoned s) || s.summonOwner() == null || !(summon.level() instanceof ServerLevel level)) return false;
        ServerPlayer owner = Parties.find(level.getServer(), s.summonOwner());
        if (owner == null) return false;
        if (owner.getAbilities().instabuild) return true;
        SummonKind kind = summon instanceof FloatingSummon f ? f.kind() : SummonKind.BEAST;
        float cost = attackMana(owner, kind);
        io.redspace.ironsspellbooks.api.magic.MagicData magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(owner);
        if (magic.getMana() < cost) return false;
        magic.setMana(magic.getMana() - cost);
        if (owner.connection != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(owner, new io.redspace.ironsspellbooks.network.SyncManaPacket(magic));
        return true;
    }

    /**
     * 呼んだ物が出ている時に同じ呼ぶスキルを使うと、見ている先の敵へ狙いを変える(依頼者の指示 2026-11-23)。
     * 変えたら true(マナもクールタイムも使わない: 私の判断)。見ている先に敵が居なければ false(ふつうに呼ぶ = 時間を延ばし足りない数を出す)。
     */
    public static boolean retarget(ServerPlayer p, SkillDef def) {
        SummonKind kind = SummonKind.of(def.spell());
        if (kind == null || count(p, kind) == 0) return false;
        LivingEntity t = looked(p, ORDER_RANGE);
        if (t == null) return false;
        Squad s = squad(p);
        long now = p.serverLevel().getGameTime();
        s.order = t;
        s.orderUntil = now + ORDER_TIME;
        s.target = t;
        p.serverLevel().sendParticles(new DustParticleOptions(Vec3.fromRGB24(COLOR).toVector3f(), 1.4F), t.getX(), t.getY() + t.getBbHeight() + 0.3, t.getZ(), 10, 0.2, 0.2, 0.2, 0);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.5F, 1.5F);
        return true;
    }

    /** 1 回の傷(呼んだ物の攻撃力。持ち主の物として数える)。 */
    public static boolean strike(LivingEntity summon, Entity target) {
        if (!(summon.level() instanceof ServerLevel level) || !(target instanceof LivingEntity victim) || !foe(victim)) return false;
        UUID ownerId = summon instanceof Summoned ds ? ds.summonOwner() : null;
        ServerPlayer owner = ownerId == null ? null : Parties.find(level.getServer(), ownerId);
        float dmg = (float) summon.getAttributeValue(Attributes.ATTACK_DAMAGE);
        int color = summon instanceof FloatingSummon f ? f.color() : HitFeel.NEUTRAL_COLOR;
        HitFeel.play(level, summon, victim, HitFeel.hitPos(summon, victim), HitGrade.LIGHT, color);
        victim.invulnerableTime = 0;
        return victim.hurt(summon.damageSources().source(DamageTypes.MOB_ATTACK, summon, owner != null ? owner : summon), dmg);
    }

    // ---- 出来事

    /** 召喚士のパッシブ: 召喚士(と上級職)が与える傷 × PASSIVE_DAMAGE(呼んだ物の傷も持ち主の物なので入る)。 */
    @SubscribeEvent
    public static void onOutgoing(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p && p != event.getEntity() && summoner(p)) com.mmmo.combat.DamageSum.outMult(event.getEntity(), event.getSource(), PASSIVE_DAMAGE);   // 足し算(2026-11-25)
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (p.tickCount % TICK == 0) tick(p);
        drive(p);
    }

    /** 持ち主と仲間は呼んだ物を傷つけない。呼んだ物どうしも。 */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Summoned)) return;
        Entity src = event.getSource().getEntity();
        if (src instanceof Player || src instanceof Summoned || event.getSource().getDirectEntity() instanceof Summoned) event.setCanceled(true);
    }

    /** 盾: 近くの盾が持ち主の傷を肩代わりする(盾が倒れたら残りは持ち主へ)。 */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getNewDamage() <= 0F || !SQUADS.containsKey(p.getUUID())) return;
        event.setNewDamage(cover(p, event.getNewDamage()));
    }

    /** 近くの盾が傷 damage を受ける。持ち主に残る傷を返す。 */
    public static float cover(ServerPlayer p, float damage) {
        for (Entity e : present(p)) {
            if (damage <= 0F) break;
            if (!(e instanceof FloatingSummon shield) || shield.kind() != SummonKind.SHIELD || !shield.isAlive() || e.distanceToSqr(p) > SHIELD_RANGE * SHIELD_RANGE) continue;
            float took = Math.min(damage, shield.getHealth());
            shield.cover(took);
            damage -= took;
        }
        return damage;
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) clear(p);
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
        SQUADS.clear();
        ELEMENT.clear();
    }
}
