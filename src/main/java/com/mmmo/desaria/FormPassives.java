package com.mmmo.desaria;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.Scheduler;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 型を強めるパッシブ(依頼者の指示 2026-11-14: 進化で得るパッシブはデザリアを強める物。武具と鎧装は数値でなく動きが変わる物)。
 * 部品の JSON は tools/gen_desaria.py の PASSIVES(願いを問わず、その型の人だけに候補として出る)。中身はここと、各型の処理の倍率(召喚・領域・変身)。
 * 武具・鎧装の物は顕現している間だけ効く。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class FormPassives {

    // 武具
    public static final String ARMS_WAVE = "arms_wave", ARMS_ECHO = "arms_echo", ARMS_DRAIN = "arms_drain", ARMS_CHAIN = "arms_chain", ARMS_RESONATE = "arms_resonate";
    public static final int WAVE_EVERY = 3, ECHO_DELAY = 8, RESONATE_HITS = 3;
    public static final double WAVE_RANGE = 8, WAVE_SCALE = 0.6, ECHO_SCALE = 0.3, DRAIN = 0.05, CHAIN_RANGE = 6, CHAIN_SCALE = 1.0, RESONATE_BONUS = 0.4;
    // 鎧装
    public static final String ARMOR_THORNS = "armor_thorns", ARMOR_BURST = "armor_burst", ARMOR_AEGIS = "armor_aegis", ARMOR_ANCHOR = "armor_anchor", ARMOR_MEND = "armor_mend";
    public static final double THORNS = 0.3, THORNS_RANGE = 4, BURST_LINE = 0.15, BURST_RADIUS = 4, BURST_SCALE = 1.5, AEGIS_LINE = 0.4, AEGIS = 0.2, MEND = 0.02;
    public static final int BURST_WAIT = 160, AEGIS_WAIT = 1200, MEND_AFTER = 100;
    // 召喚
    public static final String SUMMON_FANG = "summon_fang", SUMMON_HOST = "summon_host", SUMMON_THRIFT = "summon_thrift", SUMMON_RALLY = "summon_rally", SUMMON_SHELTER = "summon_shelter";
    public static final double SUMMON_DAMAGE = 1.25, SUMMON_MANA = 0.6, SHELTER = 0.15;
    public static final int SUMMON_EXTRA = 1, RALLY_RESPAWN = 120;
    // 領域
    public static final String FIELD_WIDE = "field_wide", FIELD_LONG = "field_long", FIELD_SWIFT = "field_swift", FIELD_SHOCK = "field_shock", FIELD_MEND = "field_mend";
    public static final double FIELD_RADIUS = 1.25, FIELD_TIME = 1.5, FIELD_WAIT = 0.65, SHOCK_SCALE = 2.0, FIELD_HEAL = 0.015;
    // 変身
    public static final String MORPH_FANG = "morph_fang", MORPH_STRIDE = "morph_stride", MORPH_THRIFT = "morph_thrift", MORPH_ROAR = "morph_roar", MORPH_QUICK = "morph_quick";
    public static final double MORPH_DAMAGE = 1.25, MORPH_SPEED = 0.2, MORPH_MANA = 0.6, ROAR_RADIUS = 5, MORPH_WAIT = 0.7;
    public static final int ROAR_STUN = 40;

    private static final class State {
        int hits, empowered;
        long burstReady, aegisReady, lastHurt;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    /** このクラスが出す傷の最中(自分の追い打ちで、また追い打ちが出ないように)。 */
    private static boolean striking;

    private FormPassives() {}

    /** そのパッシブを持っているか。 */
    public static boolean has(Player p, String id) {
        DesariaData d = Desarias.get(p);
        return d.hatched() && d.parts().contains(id);
    }

    private static State state(Player p) {
        return STATES.computeIfAbsent(p.getUUID(), k -> new State());
    }

    private static int color(Player p) {
        Wish w = Wish.of(Desarias.get(p).wish());
        return w == null ? 0xFFFFFF : w.color();
    }

    private static boolean foe(LivingEntity e) {
        return e.isAlive() && e instanceof Enemy && !(e instanceof Player);
    }

    /** 追い打ちの傷(持ち主の物として数える。HitFeel を通す)。 */
    private static void strike(ServerPlayer p, LivingEntity e, float dmg, HitGrade grade) {
        if (!foe(e) || dmg <= 0) return;
        striking = true;
        try {
            HitFeel.play(p.serverLevel(), p, e, HitFeel.hitPos(p, e), grade, color(p));
            e.invulnerableTime = 0;
            e.hurt(p.damageSources().playerAttack(p), dmg);
        } finally {
            striking = false;
        }
    }

    private static boolean armsOn(ServerPlayer p) {
        return Desarias.form(p) == Form.ARMS && Desarias.manifested(p);
    }

    private static boolean armorOn(ServerPlayer p) {
        return Desarias.form(p) == Form.ARMOR && Desarias.manifested(p);
    }

    // ---- 武具

    /** 通常攻撃が当たった(傷を受けた後)。 */
    private static void onArmsHit(ServerPlayer p, LivingEntity victim, float dealt) {
        State s = state(p);
        float atk = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (has(p, ARMS_DRAIN) && dealt > 0) p.heal((float) (dealt * DRAIN));
        if (has(p, ARMS_ECHO)) {
            Scheduler.later(p.serverLevel(), ECHO_DELAY, () -> {
                if (p.isAlive() && victim.isAlive() && armsOn(p)) strike(p, victim, (float) (atk * ECHO_SCALE), HitGrade.LIGHT);
            });
        }
        if (has(p, ARMS_WAVE) && ++s.hits >= WAVE_EVERY) {
            s.hits = 0;
            wave(p, (float) (atk * WAVE_SCALE));
        }
    }

    /** 前へ飛ぶ斬撃の波(貫く)。 */
    private static void wave(ServerPlayer p, float dmg) {
        ServerLevel level = p.serverLevel();
        Vec3 look = p.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0, look.z).normalize();
        Vec3 from = p.position().add(0, 1.0, 0);
        int color = color(p);
        for (int i = 1; i <= (int) WAVE_RANGE; i += 2) {
            Vec3 at = from.add(dir.scale(i));
            int delay = i / 2;
            Scheduler.later(level, Math.max(1, delay), () -> MobFx.play(level, MobFx.Kind.SWEEP, at, p.getYRot(), 1.6, color));
        }
        level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1F, 1.3F);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(WAVE_RANGE), FormPassives::foe)) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(from);
            double along = to.dot(dir);
            if (along < 0 || along > WAVE_RANGE) continue;
            if (to.subtract(dir.scale(along)).length() > 1.4 + e.getBbWidth() * 0.5) continue;
            strike(p, e, dmg, HitGrade.LIGHT);
        }
    }

    /** スキルを使った(Desarias.onSkill から)。 */
    static void onSkill(ServerPlayer p) {
        if (has(p, ARMS_RESONATE) && armsOn(p)) state(p).empowered = RESONATE_HITS;
    }

    // ---- 鎧装

    private static void onArmorHurt(ServerPlayer p, DamageSource src, float dmg) {
        State s = state(p);
        long now = p.serverLevel().getGameTime();
        s.lastHurt = now;
        Entity by = src.getEntity();
        if (has(p, ARMOR_THORNS) && by instanceof LivingEntity att && att != p && att.distanceTo(p) <= THORNS_RANGE) strike(p, att, (float) (dmg * THORNS), HitGrade.LIGHT);
        if (has(p, ARMOR_BURST) && dmg >= p.getMaxHealth() * BURST_LINE && now >= s.burstReady) {
            s.burstReady = now + BURST_WAIT;
            ServerLevel level = p.serverLevel();
            MobFx.play(level, MobFx.Kind.SHOCKWAVE, p.position(), BURST_RADIUS, color(p));
            level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6F, 1.4F);
            float hit = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * BURST_SCALE);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(BURST_RADIUS), FormPassives::foe)) {
                if (e.distanceTo(p) > BURST_RADIUS) continue;
                strike(p, e, hit, HitGrade.HEAVY);
                Vec3 away = e.position().subtract(p.position());
                e.knockback(1.0, -away.x, -away.z);
            }
        }
        if (has(p, ARMOR_AEGIS) && now >= s.aegisReady && p.getHealth() - dmg < p.getMaxHealth() * AEGIS_LINE) {
            s.aegisReady = now + AEGIS_WAIT;
            p.setAbsorptionAmount(Math.max(p.getAbsorptionAmount(), (float) (p.getMaxHealth() * AEGIS)));
            MobFx.play(p.serverLevel(), MobFx.Kind.APPEAR, p.position().add(0, 1, 0), 1.6, color(p));
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1F, 1.2F);
        }
    }

    // ---- 型の処理から引く倍率

    /** 召喚: 傷の倍率・足す数・マナの倍率・戻るまでの tick。 */
    public static double summonDamage(Player p) {
        return has(p, SUMMON_FANG) ? SUMMON_DAMAGE : 1;
    }

    public static int summonExtra(Player p) {
        return has(p, SUMMON_HOST) ? SUMMON_EXTRA : 0;
    }

    public static double summonMana(Player p) {
        return has(p, SUMMON_THRIFT) ? SUMMON_MANA : 1;
    }

    public static int summonRespawn(Player p, int base) {
        return has(p, SUMMON_RALLY) ? RALLY_RESPAWN : base;
    }

    /** 領域: 半径・時間・待ちの倍率。 */
    public static double fieldRadius(Player p) {
        return has(p, FIELD_WIDE) ? FIELD_RADIUS : 1;
    }

    public static double fieldTime(Player p) {
        return has(p, FIELD_LONG) ? FIELD_TIME : 1;
    }

    public static double fieldWait(Player p) {
        return has(p, FIELD_SWIFT) ? FIELD_WAIT : 1;
    }

    /** 陣を張った瞬間(開闢)。 */
    public static void onPlant(ServerPlayer p, Vec3 center, double radius) {
        if (!has(p, FIELD_SHOCK)) return;
        ServerLevel level = p.serverLevel();
        float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * SHOCK_SCALE);
        MobFx.play(level, MobFx.Kind.SHOCKWAVE, center, radius, color(p));
        List<LivingEntity> in = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(center, center).inflate(radius), FormPassives::foe)) {
            if (e.position().distanceTo(center) <= radius) in.add(e);
        }
        for (LivingEntity e : in) strike(p, e, dmg, HitGrade.HEAVY);
    }

    /** 癒しの陣: 中の人の回復量(1 秒あたり、最大体力に対する割合)。 */
    public static double fieldHeal(Player owner) {
        return has(owner, FIELD_MEND) ? FIELD_HEAL : 0;
    }

    /** 変身: 傷の倍率・速さの足し・マナの倍率・技の待ちの倍率。 */
    public static double morphDamage(Player p) {
        return has(p, MORPH_FANG) ? MORPH_DAMAGE : 1;
    }

    public static double morphSpeed(Player p) {
        return has(p, MORPH_STRIDE) ? MORPH_SPEED : 0;
    }

    public static double morphMana(Player p) {
        return has(p, MORPH_THRIFT) ? MORPH_MANA : 1;
    }

    public static double morphWait(Player p) {
        return has(p, MORPH_QUICK) ? MORPH_WAIT : 1;
    }

    /** 変身した瞬間(目覚めの咆哮)。 */
    public static void onMorph(ServerPlayer p) {
        if (!has(p, MORPH_ROAR)) return;
        ServerLevel level = p.serverLevel();
        MobFx.play(level, MobFx.Kind.ROAR, p.position().add(0, 1, 0), ROAR_RADIUS, color(p));
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(ROAR_RADIUS), FormPassives::foe)) {
            if (e.distanceTo(p) <= ROAR_RADIUS) e.addEffect(new MobEffectInstance(ModEffects.STUN, ROAR_STUN, 0, false, true, true));
        }
    }

    // ---- 出来事

    /** 武具: 通常攻撃の傷を強める(共鳴)。 */
    @SubscribeEvent
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        if (striking) return;
        DamageSource src = event.getSource();
        if (src.getEntity() instanceof ServerPlayer p && src.getDirectEntity() == p && src.is(DamageTypes.PLAYER_ATTACK) && armsOn(p)) {
            State s = state(p);
            if (s.empowered > 0) {
                s.empowered--;
                com.mmmo.combat.DamageSum.out(event.getEntity(), src, RESONATE_BONUS);   // 足し算(2026-11-25)
            }
        }
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (striking) return;
        DamageSource src = event.getSource();
        // 武具: 通常攻撃が当たった
        if (src.getEntity() instanceof ServerPlayer p && src.getDirectEntity() == p && src.is(DamageTypes.PLAYER_ATTACK) && armsOn(p) && event.getEntity() != p) {
            onArmsHit(p, event.getEntity(), event.getNewDamage());
        }
        // 鎧装: 傷を受けた
        if (event.getEntity() instanceof ServerPlayer p && event.getNewDamage() > 0 && armorOn(p)) onArmorHurt(p, src, event.getNewDamage());
    }

    /** 武具: 敵を倒すと刃が跳ぶ。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (striking || !(event.getSource().getEntity() instanceof ServerPlayer p) || !has(p, ARMS_CHAIN) || !armsOn(p)) return;
        LivingEntity dead = event.getEntity();
        LivingEntity next = null;
        double best = CHAIN_RANGE * CHAIN_RANGE;
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, dead.getBoundingBox().inflate(CHAIN_RANGE), FormPassives::foe)) {
            double d = e.distanceToSqr(dead);
            if (e != dead && d < best) {
                best = d;
                next = e;
            }
        }
        if (next == null) return;
        LivingEntity target = next;
        float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * CHAIN_SCALE);
        MobFx.play(p.serverLevel(), MobFx.Kind.SWEEP, target.position().add(0, 1, 0), 0F, 1.4, color(p));
        Scheduler.later(p.serverLevel(), 4, () -> {
            if (p.isAlive() && target.isAlive()) strike(p, target, dmg, HitGrade.LIGHT);
        });
    }

    /** 鎧装: 押し返されない。 */
    @SubscribeEvent
    public static void onKnockBack(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && has(p, ARMOR_ANCHOR) && armorOn(p)) event.setCanceled(true);
    }

    /** 鎧装: 再生の鎧(毎秒)。 */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !p.isAlive()) return;
        if (has(p, ARMOR_MEND) && armorOn(p) && p.getHealth() < p.getMaxHealth()) {
            State s = state(p);
            if (p.serverLevel().getGameTime() - s.lastHurt >= MEND_AFTER) p.heal((float) (p.getMaxHealth() * MEND));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
    }
}
