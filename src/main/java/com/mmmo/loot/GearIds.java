package com.mmmo.loot;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.Crit;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.Scheduler;
import com.mmmo.skill.SkillEffects;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 装備の補正値(Wynncraft 式。依頼者の決定 2026-11-13)のうち、能力値でない物の効き目。合計は Progression.applyStats が refresh で渡す(メモリだけ)。
 * 通常攻撃 = 本作の攻撃(Crit.isOurAttack)でスキルでない物。スキル = スキルの最中の傷(SkillEffects.applying)とスキルの弾。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class GearIds {
    /** 回復(体力・マナ)の間隔。 */
    public static final int REGEN_INTERVAL = 100;
    /** 盗み(体力・マナ・ヴェル)の間隔(多段の攻撃で重ならないように)。 */
    public static final int STEAL_COOLDOWN = 10;
    /** 吸収(ライフスティール・マナスティール)の合計の上限: 毎秒 最大HP・最大マナのこの割合まで(依頼者の決定 2026-12-09)。 */
    public static final double STEAL_CAP = 0.02;

    /** 1 撃で戻る量(純関数): 行の合計 amount を、毎秒 max × STEAL_CAP(前の戻りからの秒 span。1 秒まで)で止める。 */
    public static double stealCapped(double amount, double max, double span) {
        return Math.max(0, Math.min(amount, max * STEAL_CAP * Math.max(0, Math.min(1, span))));
    }
    /** 毒の長さと回数(合計の量を回数で割って、この間に与える)。同じ相手には長さの間 1 回だけ。 */
    public static final int POISON_TICKS = 60, POISON_PULSES = 3;
    /** 爆発の半径と、倒れた敵の最大体力に対する傷の割合。 */
    public static final double EXPLODE_RADIUS = 3.0, EXPLODE_SHARE = 0.5;
    /** 割合の補正値の下限(マイナスの行でこれより下げない)。 */
    public static final double PCT_FLOOR = -0.9;

    private static final Map<UUID, double[]> VALUES = new HashMap<>();
    private static final Map<UUID, Long> LAST_STEAL = new HashMap<>();
    private static final Map<UUID, Long> POISONED = new HashMap<>();
    private static boolean exploding;

    private GearIds() {}

    /** 着けている装備の合計を覚える(Progression.applyStats から)。 */
    public static void refresh(ServerPlayer p, Gear.Totals totals) {
        VALUES.put(p.getUUID(), totals.ids.clone());
    }

    /** 補正値の合計(覚えていなければ 0)。 */
    public static double value(Player p, AffixType type) {
        double[] v = VALUES.get(p.getUUID());
        return v == null ? 0.0 : v[type.ordinal()];
    }

    /** スキルのマナの消費を減らす量の合計の上限(装備・パッシブ・デザリアを足した物。依頼者の決定 2026-11-25)。 */
    public static final double SPELL_COST_CUT_MAX = 0.75;

    /** 枠(0〜3)のスキルのマナの消費。必殺の枠と範囲外はそのまま。extraCut = 装備の行の外で減らす量(パッシブ・デザリア。足し合わせる)。 */
    public static float spellCost(Player p, int slot, float mana, double extraCut) {
        if (slot < 0 || slot > 3 || mana <= 0) return mana;
        double cut = value(p, AffixType.SPELL_COST_1) + value(p, AffixType.SPELL_COST_2) + value(p, AffixType.SPELL_COST_3) + value(p, AffixType.SPELL_COST_4);   // 枠を区別しない(2026-11-15)
        return (float) (mana * (1.0 - costCut(cut + extraCut)));
    }

    /** 減らす量の合計を、増える側は PCT_FLOOR、減る側は SPELL_COST_CUT_MAX で止める(純関数)。 */
    public static double costCut(double cut) {
        return Math.max(PCT_FLOOR, Math.min(SPELL_COST_CUT_MAX, cut));
    }

    /** 敵を倒した経験値に掛ける倍率。 */
    public static double xpScale(Player p) {
        return Math.max(0.0, 1.0 + value(p, AffixType.XP_BONUS));
    }

    /** 装備の落とし物の確率に掛ける倍率。 */
    public static double lootScale(Player p) {
        return Math.max(0.0, 1.0 + value(p, AffixType.LOOT_BONUS));
    }

    /** スキルの傷か。 */
    public static boolean isSkill(DamageSource source) {
        return SkillEffects.applying() || source.getDirectEntity() instanceof MagicBolt b && b.skill() != null;
    }

    /** 通常攻撃の傷か(本作の攻撃でスキルでない物)。 */
    public static boolean isNormal(DamageSource source) {
        return Crit.isOurAttack(source) && !isSkill(source);
    }

    /**
     * 通常攻撃 1 撃の重さ(秒): 武器のコンボの段の「次の段が出せる時刻」の平均。固定の傷(melee_raw)の値は秒あたりの量で、1 撃にはこの秒を掛けて割り振る
     * (速い武器ほど 1 撃が小さく、秒あたりはどの武器も同じ。依頼者の決定 2026-11-15)。
     */
    public static double hitSeconds(net.minecraft.world.item.ItemStack hand) {
        com.mmmo.combat.weapon.WeaponItem.Kind kind = com.mmmo.combat.weapon.WeaponItem.kindOf(hand);   // 製作の地域の武器も種類で引く
        String[] combo = kind == null ? com.mmmo.combat.weapon.WeaponTypes.SWORD_COMBO : switch (kind) {
            case SPEAR -> com.mmmo.combat.weapon.WeaponTypes.SPEAR_COMBO;
            case DAGGER -> com.mmmo.combat.weapon.WeaponTypes.DAGGER_COMBO;
            case BOW -> com.mmmo.combat.weapon.WeaponTypes.BOW_COMBO;
            case STAFF -> com.mmmo.combat.weapon.WeaponTypes.STAFF_COMBO;
            case SWORD -> com.mmmo.combat.weapon.WeaponTypes.SWORD_COMBO;
        };
        double sum = 0;
        int n = 0;
        for (String c : combo) {
            com.mmmo.combat.motion.MotionTiming t = com.mmmo.combat.motion.MotionTiming.get(c);
            if (t == null) continue;
            sum += t.realRecovery();
            n++;
        }
        return n > 0 ? sum / n : HIT_SECONDS;
    }

    /** 動きの表が無い時の 1 撃の重さ(秒)。 */
    public static final double HIT_SECONDS = 0.45;

    /** 傷の量へ補正値を掛ける(純関数): (傷 + 固定) × (1 + 割合)。 */
    public static double scaled(double damage, double raw, double pct) {
        return Math.max(0.0, damage + raw) * (1.0 + Math.max(PCT_FLOOR, pct));
    }

    // ---- 与える傷・受ける傷

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getNewDamage() <= 0F) return;
        if (event.getSource().getEntity() instanceof ServerPlayer p && victim != p) {
            DamageSource src = event.getSource();
            // スキルの傷 %: 魔法使いの系統のスキル(魔法スキル)は 2 倍(依頼者の決定 2026-11-21。skill/MagicSkills)。
            // 魔導士(上級職を含む)は固有パッシブで、どのスキルでも 2 倍(依頼者の決定 2026-11-22。ClassTraits)。
            // Iron's Spells の呪文の弾は唱えた後に当たるので、枠のスキルの呪文なら同じ扱いにする(前は付かなかった)
            String skill = isSkill(src) ? com.mmmo.skill.MagicSkills.skillOf(p, src) : com.mmmo.skill.MagicSkills.spellSkill(p, src);
            // 固定の傷は先に足し、割合は補正として足す(依頼者の決定 2026-11-25。DamageSum)
            if (isSkill(src) || skill != null) {
                event.setNewDamage((float) Math.max(0.0, event.getNewDamage() + value(p, AffixType.SPELL_RAW)));
                com.mmmo.combat.DamageSum.out(victim, src, com.mmmo.skill.MagicSkills.spellPct(value(p, AffixType.SPELL_PCT),
                        com.mmmo.skill.MagicSkills.isMagic(skill)));   // 魔導士のどのスキルでも 2 倍は外した(依頼者の指示 2026-11-27)
            }
            // 作った武器の速さ(遅い・速い)は 1 撃の重さで秒間の火力を揃える(combat/weapon/AttackSpeed.craftHitScale。2026-11-16)
            else if (isNormal(src)) {
                event.setNewDamage((float) (Math.max(0.0, event.getNewDamage() + value(p, AffixType.MELEE_RAW) * hitSeconds(p.getMainHandItem()))
                        * com.mmmo.combat.weapon.AttackSpeed.craftHitScale(p.getMainHandItem())));   // 作った武器の速さは決まり(掛け算)
                com.mmmo.combat.DamageSum.out(victim, src, value(p, AffixType.MELEE_PCT));
            }
        }
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getNewDamage() <= 0F) return;
        DamageSource src = event.getSource();
        // 通常攻撃が当たった: 盗み・毒
        if (src.getEntity() instanceof ServerPlayer p && victim != p && isNormal(src)) onNormalHit(p, victim);
        // 受けた: 反撃(近接)・反射(弾と魔法)
        if (victim instanceof ServerPlayer hurt && src.getEntity() instanceof LivingEntity from && from != hurt && !(from instanceof Player)
                && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !src.is(net.minecraft.world.damagesource.DamageTypes.THORNS)) {
            double share = value(hurt, AffixType.THORNS) + value(hurt, AffixType.REFLECTION);   // 反撃と反射は 1 つ(近接も弾も。2026-11-15)
            if (share > 0) from.hurt(hurt.damageSources().thorns(hurt), (float) (event.getNewDamage() * share));
        }
    }

    private static void onNormalHit(ServerPlayer p, LivingEntity victim) {
        long now = p.serverLevel().getGameTime();
        Long last = LAST_STEAL.get(p.getUUID());
        if (last == null || now - last >= STEAL_COOLDOWN) {
            LAST_STEAL.put(p.getUUID(), now);
            // 合計の上限(依頼者の決定 2026-12-09「量を半分 + 合計に上限」): 前に戻ってからの時間(1 秒まで)× 毎秒 最大の STEAL_CAP まで
            double span = Math.min(20, last == null ? 20 : now - last) / 20.0;
            double life = stealCapped(value(p, AffixType.LIFE_STEAL), p.getMaxHealth(), span);
            if (life > 0) p.heal((float) life);
            double mana = stealCapped(value(p, AffixType.MANA_STEAL), p.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA), span);
            if (mana > 0) addMana(p, mana);
            // 盗み(STEALING)は消した(依頼者の指示 2026-12-09)
        }
        double poison = value(p, AffixType.POISON);
        Long until = POISONED.get(victim.getUUID());
        if (poison > 0 && (until == null || now >= until)) {
            POISONED.values().removeIf(t -> now >= t);   // 切れた記録を片付ける(倒した敵の分が溜まり続けないように。2026-11-26 の点検で直した)
            POISONED.put(victim.getUUID(), now + POISON_TICKS);
            float pulse = (float) (poison / POISON_PULSES);
            for (int k = 1; k <= POISON_PULSES; k++) {
                Scheduler.later(p.serverLevel(), POISON_TICKS * k / POISON_PULSES, () -> {
                    if (!victim.isAlive() || !p.isAlive()) return;
                    victim.invulnerableTime = 0;
                    victim.hurt(p.damageSources().indirectMagic(p, p), pulse);
                });
            }
        }
    }

    // ---- 倒した時: 爆発

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (exploding || dead.level().isClientSide || dead instanceof Player) return;
        ServerPlayer p = event.getSource().getEntity() instanceof ServerPlayer sp ? sp : dead.getKillCredit() instanceof ServerPlayer kc ? kc : null;
        if (p == null || p.getRandom().nextDouble() >= value(p, AffixType.EXPLODING)) return;
        explode(p, dead);
    }

    /** 倒れた敵を爆発させ、周りの敵へ傷を与える(連鎖はしない)。 */
    public static void explode(ServerPlayer p, LivingEntity dead) {
        if (!(dead.level() instanceof ServerLevel level)) return;
        float damage = (float) (dead.getMaxHealth() * EXPLODE_SHARE);
        level.sendParticles(ParticleTypes.EXPLOSION, dead.getX(), dead.getY() + 0.5, dead.getZ(), 2, 0.4, 0.3, 0.4, 0.0);
        level.playSound(null, dead.getX(), dead.getY(), dead.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.6F, 1.3F);
        exploding = true;
        try {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, dead.getBoundingBox().inflate(EXPLODE_RADIUS),
                    e -> e != dead && e.isAlive() && e instanceof Enemy && !(e instanceof Player))) {
                e.invulnerableTime = 0;
                e.hurt(p.damageSources().explosion(p, p), damage);
            }
        } finally {
            exploding = false;
        }
    }

    // ---- 回復

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % REGEN_INTERVAL != 0 || !p.isAlive()) return;
        regen(p);
    }

    /** 5 秒ごとの回復(体力のマイナスは回復しないだけで、減らさない: 依頼者の指示 2026-11-16)。 */
    public static void regen(ServerPlayer p) {
        double hp = value(p, AffixType.HP_REGEN);
        if (hp > 0) p.heal((float) hp);
        double mana = value(p, AffixType.MANA_REGEN);
        if (mana != 0) addMana(p, mana);
    }

    /** マナを足す(負なら減らす。0〜最大)。 */
    public static void addMana(ServerPlayer p, double amount) {
        MagicData m = MagicData.getPlayerMagicData(p);
        float max = (float) p.getAttributeValue(AttributeRegistry.MAX_MANA);
        m.setMana((float) Math.max(0.0, Math.min(max, m.getMana() + amount)));
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new SyncManaPacket(m));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        VALUES.remove(event.getEntity().getUUID());
        LAST_STEAL.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        VALUES.clear();
        LAST_STEAL.clear();
        POISONED.clear();
    }
}
