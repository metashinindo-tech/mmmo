package com.mmmo.passive;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 地味にありがたいパッシブ(依頼者の指示 2026-11-17。定義は tools/gen_passives.py、Passives.special の名前)。
 * 受け身(fall)・一息など(rest・rest_hp・rest_mana・rest_still)・拾い上手(pickup)・泳ぎ上手(swim・breath)・夜目(night_eye)・
 * しぶとさ(status_resist)。料理上手(meal_time)は craft/Brews、物持ち(wear)は loot/GearWear、採集の手際(gather_star)は craft/Gathering、
 * 身軽(dodge_mana)・盾の手入れ(guard_mana)は combat/mana/ManaBridgeEvents が見る。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Comforts {

    /** 戦っていない(与えた・受けた傷が無い)とみなすまでの tick。 */
    public static final int CALM_TICKS = 100;
    /** 止まっているとみなす速さ(横の速さの 2 乗)。 */
    public static final double STILL = 0.0025;
    /** 暗いとみなす明るさ(ブロックの光と空の光の大きい方)と、暗視の長さ・付け直し。 */
    public static final int DARK = 7, NIGHT_TICKS = 300, NIGHT_REFRESH = 220;
    public static final ResourceLocation SWIM_ID = Mmmo.id("passive_swim");
    /** しぶとさが短くする状態異常。 */
    private static final Set<Holder<MobEffect>> STATUSES = Set.of(ModEffects.POISON, ModEffects.BURN, ModEffects.FREEZE, ModEffects.SHOCK, ModEffects.BLEED, ModEffects.STUN);

    /** 不死鳥(隠れ): 体力がこの割合を切ると回復が始まり、RISE_TO に戻ると止まる。 */
    public static final double PHOENIX_FROM = 0.10, PHOENIX_TO = 0.30;

    private static final Map<UUID, Long> LAST_FIGHT = new HashMap<>();
    private static final Set<UUID> RISING = new java.util.HashSet<>();
    private static boolean shortening;

    private Comforts() {}

    /** 最後に戦った時刻を今に(テストからも呼ぶ)。 */
    public static void fought(ServerPlayer p) {
        LAST_FIGHT.put(p.getUUID(), p.serverLevel().getGameTime());
    }

    /** 戦っていない間か。 */
    public static boolean calm(ServerPlayer p) {
        Long t = LAST_FIGHT.get(p.getUUID());
        return t == null || p.serverLevel().getGameTime() - t >= CALM_TICKS;
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0) return;
        if (event.getEntity() instanceof ServerPlayer p && !event.getSource().is(DamageTypeTags.IS_FALL)) fought(p);
        if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() != p) fought(p);
    }

    /** 受け身: 落ちた時の傷。 */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !event.getSource().is(DamageTypeTags.IS_FALL)) return;
        double cut = Math.min(1, Passives.special(p, "fall"));
        if (cut > 0) com.mmmo.combat.DamageSum.cut(p, event.getSource(), cut);   // 足し算(2026-11-25)
    }

    /** 泳ぎ上手: 息は 2 tick に 1 回だけ減る。 */
    @SubscribeEvent
    public static void onBreathe(LivingBreatheEvent event) {
        if (event.canBreathe() || !(event.getEntity() instanceof ServerPlayer p) || Passives.special(p, "breath") <= 0) return;
        if (p.tickCount % 2 == 0) event.setConsumeAirAmount(0);
    }

    /** しぶとさ: 悪い状態の長さを縮めて付け直す。 */
    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        if (shortening || !(event.getEntity() instanceof ServerPlayer p)) return;
        MobEffectInstance in = event.getEffectInstance();
        if (in == null || !STATUSES.contains(in.getEffect())) return;
        double r = Math.min(0.9, Passives.special(p, "status_resist"));
        if (r <= 0) return;
        event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        int t = Math.max(1, (int) Math.round(in.getDuration() * (1 - r)));
        shortening = true;
        try {
            p.addEffect(new MobEffectInstance(in.getEffect(), t, in.getAmplifier(), in.isAmbient(), in.isVisible(), in.showIcon()));
        } finally {
            shortening = false;
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.isAlive()) return;
        // 拾い上手: 近くの落とし物を引き寄せる(4 tick ごと)
        double reach = Passives.special(p, "pickup");
        if (reach > 0 && p.tickCount % 4 == 0) pull(p, reach);
        if (p.tickCount % 20 != 0) return;
        rest(p);
        phoenix(p);
        swim(p);
        nightEye(p);
    }

    /** 拾い上手: 範囲(1 + reach マス)の拾える落とし物を引き寄せる。 */
    public static int pull(ServerPlayer p, double reach) {
        int n = 0;
        for (ItemEntity e : p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(1 + reach, 1.5, 1 + reach))) {
            if (e.hasPickUpDelay() || e.isRemoved()) continue;
            Vec3 to = p.position().add(0, 0.5, 0).subtract(e.position());
            if (to.lengthSqr() < 1.0) continue;
            e.setDeltaMovement(to.normalize().scale(0.35));
            e.hurtMarked = true;
            n++;
        }
        return n;
    }

    /** 一息など: 戦っていない間の回復(1 秒ごと)。 */
    public static void rest(ServerPlayer p) {
        if (!calm(p)) return;
        double both = Passives.special(p, "rest"), hp = Passives.special(p, "rest_hp"), mana = Passives.special(p, "rest_mana");
        if (p.getDeltaMovement().horizontalDistanceSqr() < STILL) both += Passives.special(p, "rest_still");
        hp += both;
        mana += both;
        if (hp > 0 && p.getHealth() < p.getMaxHealth()) p.heal((float) (p.getMaxHealth() * hp));
        if (mana > 0) com.mmmo.loot.GearIds.addMana(p, p.getAttributeValue(AttributeRegistry.MAX_MANA) * mana);
    }

    /** 不死鳥: 1 割を切ったら入り、3 割に戻るか外したら解く(1 秒ごと)。 */
    public static void phoenix(ServerPlayer p) {
        double v = Passives.special(p, "phoenix");
        double r = p.getHealth() / p.getMaxHealth();
        if (v <= 0 || r >= PHOENIX_TO) {
            RISING.remove(p.getUUID());
            return;
        }
        if (r < PHOENIX_FROM) RISING.add(p.getUUID());
        if (RISING.contains(p.getUUID())) p.heal((float) (p.getMaxHealth() * v));
    }

    public static boolean rising(ServerPlayer p) {
        return RISING.contains(p.getUUID());
    }

    /** 泳ぎ上手: 水の中の速さ。 */
    static void swim(ServerPlayer p) {
        AttributeInstance a = p.getAttribute(NeoForgeMod.SWIM_SPEED);
        if (a == null) return;
        double want = Passives.special(p, "swim");
        AttributeModifier old = a.getModifier(SWIM_ID);
        if (want <= 0) {
            if (old != null) a.removeModifier(SWIM_ID);
        } else if (old == null || old.amount() != want) {
            a.addOrUpdateTransientModifier(new AttributeModifier(SWIM_ID, want, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    /** 夜目: 暗い所では暗視。 */
    static void nightEye(ServerPlayer p) {
        if (Passives.special(p, "night_eye") <= 0) return;
        var pos = net.minecraft.core.BlockPos.containing(p.getEyePosition());
        int light = Math.max(p.level().getBrightness(LightLayer.BLOCK, pos), p.level().getBrightness(LightLayer.SKY, pos) - p.level().getSkyDarken());
        if (light >= DARK) return;
        MobEffectInstance now = p.getEffect(MobEffects.NIGHT_VISION);
        if (now == null || now.getDuration() < NIGHT_REFRESH) p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, NIGHT_TICKS, 0, true, false, false));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_FIGHT.remove(event.getEntity().getUUID());
        RISING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LAST_FIGHT.clear();
        RISING.clear();
    }
}
