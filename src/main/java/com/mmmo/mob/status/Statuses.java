package com.mmmo.mob.status;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 状態異常を付ける入口。敵は種ごとの耐性(MobDef.resist)で持続が縮み、1 で無効。
 * 感電は受ける傷を増やす。凍結・スタンの間、敵は技を出せない(MmmoMob.canAct)。プレイヤーはスキルを使えない(SkillRunner)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Statuses {

    /** 感電の間に受ける傷の倍率。 */
    public static final float SHOCK_DAMAGE_MULT = 1.15F;

    private Statuses() {}

    /** 状態異常の名前(ID のパス)。 */
    public static String nameOf(Holder<MobEffect> effect) {
        return effect.unwrapKey().map(k -> k.location().getPath()).orElse("");
    }

    /** 付ける。耐性で持続が縮む。付いたら true。 */
    public static boolean apply(LivingEntity target, Holder<MobEffect> effect, int ticks) {
        return apply(target, effect, ticks, 0);
    }

    /** 段つき(毒術師の重なる毒。2026-11-17)。 */
    public static boolean apply(LivingEntity target, Holder<MobEffect> effect, int ticks, int amp) {
        return apply(target, effect, ticks, amp, null);
    }

    /** かけた人つき(プレイヤーがかけた継続の傷は、その人の攻撃力で決まる: StatusEffect.applyEffectTick。2026-11-25)。 */
    public static boolean apply(LivingEntity target, Holder<MobEffect> effect, int ticks, int amp, @javax.annotation.Nullable LivingEntity source) {
        if (warded(target, effect)) return false;
        float resist = target instanceof MmmoMob m ? m.def().resistOf(nameOf(effect)) : 0F;
        int t = Math.round(ticks * (1F - resist));
        if (t <= 0 || !target.isAlive()) return false;
        boolean added = target.addEffect(new MobEffectInstance(effect, t, amp, false, true, true));
        if (added) markSource(target, effect, source);
        return added;
    }

    /** バニラの毒が効く間(tick)。残りの長さがこの倍数の刻みにだけ傷が入る。 */
    private static final int VANILLA_POISON = 25;

    /**
     * 毒の場の中に居る間の毒(2026-12-23)。10 刻みごとに同じ長さで掛け直すと、傷の入る刻み(残り 25 の倍数)に届く前に戻って 1 度も効かない。
     * 残りが 25 を割ってから掛け直す。
     */
    public static void keepPoison(LivingEntity e, int ticks) {
        MobEffectInstance now = e.getEffect(net.minecraft.world.effect.MobEffects.POISON);
        if (now == null || now.getDuration() < VANILLA_POISON) e.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, ticks, 0));
    }

    // ---- かけた人(メモリだけ。継続の傷の量を決める)

    private static final java.util.Map<java.util.UUID, java.util.Map<String, java.lang.ref.WeakReference<net.minecraft.world.entity.player.Player>>> SOURCES = new java.util.HashMap<>();

    /** かけた人を覚える(プレイヤーだけ。プレイヤー以外か null なら忘れる = 前の最大体力の割合に戻る)。 */
    public static void markSource(LivingEntity target, Holder<MobEffect> effect, @javax.annotation.Nullable LivingEntity source) {
        if (target.level().isClientSide) return;
        String key = nameOf(effect);
        if (source instanceof net.minecraft.world.entity.player.Player p && !(target instanceof net.minecraft.world.entity.player.Player))
            SOURCES.computeIfAbsent(target.getUUID(), k -> new java.util.HashMap<>()).put(key, new java.lang.ref.WeakReference<>(p));
        else {
            var m = SOURCES.get(target.getUUID());
            if (m != null) m.remove(key);
        }
    }

    /** その状態異常をかけたプレイヤー(居なければ null)。 */
    @javax.annotation.Nullable
    public static net.minecraft.world.entity.player.Player sourceOf(LivingEntity target, Holder<MobEffect> effect) {
        var m = SOURCES.get(target.getUUID());
        var ref = m == null ? null : m.get(nameOf(effect));
        net.minecraft.world.entity.player.Player p = ref == null ? null : ref.get();
        return p == null || p.isRemoved() ? null : p;
    }

    @SubscribeEvent
    public static void onDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        SOURCES.remove(event.getEntity().getUUID());
    }

    /** 澱の守り(ニガヨモの澱薬)で防いでいるか。 */
    public static boolean warded(LivingEntity target, Holder<MobEffect> effect) {
        if (effect.is(ModEffects.POISON.getKey())) return target.hasEffect(ModEffects.WARD_POISON);
        if (effect.is(ModEffects.BLEED.getKey())) return target.hasEffect(ModEffects.WARD_BLEED);
        if (effect.is(ModEffects.STUN.getKey())) return target.hasEffect(ModEffects.WARD_STUN);
        return false;
    }

    /** 状態異常(毒・火傷・凍結・感電・出血・スタン)のどれかが付いているか。 */
    public static boolean afflicted(LivingEntity e) {
        return e.hasEffect(ModEffects.POISON) || e.hasEffect(ModEffects.BURN) || e.hasEffect(ModEffects.FREEZE)
                || e.hasEffect(ModEffects.SHOCK) || e.hasEffect(ModEffects.BLEED) || e.hasEffect(ModEffects.STUN);
    }

    /** 動けない状態異常(凍結・スタン)か。 */
    public static boolean immobilized(LivingEntity e) {
        return e.hasEffect(ModEffects.FREEZE) || e.hasEffect(ModEffects.STUN);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().hasEffect(ModEffects.SHOCK)) com.mmmo.combat.DamageSum.cut(event.getEntity(), event.getSource(), 1 - SHOCK_DAMAGE_MULT);   // 受ける側の補正(足し算。2026-11-25)
    }
}
