package com.mmmo.mob;

import com.mmmo.Mmmo;
import com.mmmo.combat.DamageSum;
import com.mmmo.loot.GearIds;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 敵の耐性のうち、状態異常でない物(依頼者の指示 2026-12-09「クリティカルとかの耐性」→ 敵の耐性を増やす: クリティカル・スキル・背後・通常攻撃・奥義)。
 * 値は MobDef.resist(効果の名前 → 0〜1)に、状態異常の耐性(スタンなど)と同じ形で書く。図録の「効きにくい」に並ぶ。
 * <ul>
 *   <li>crit: クリティカルで増える傷が (1 − 耐性) 倍(1 でクリティカルが普通の傷になる。combat/hit/Crit)</li>
 *   <li>back: 背後から当てた時に増える傷が (1 − 耐性) 倍(スキルの背後の倍率・背後のパッシブ・雪豹の女王のカード)</li>
 *   <li>slow: 移動速度低下(バニラの MOVEMENT_SLOWDOWN。スキルや札がじかに付ける物)の持続が (1 − 耐性) 倍(1 で付かない)。2026-12-09: 前から 4 体のボスに値が
 *       あったのに読む所が無く効いていなかった</li>
 *   <li>normal・skill・ultimate: その種類の傷を耐性の分だけ軽減する(受ける側の軽減の枠 DamageSum.cut に足す。合計の上限は DamageSum.CUT_MAX)。
 *       種類の分け方は装備の追加効果と同じ(GearIds.isNormal・isSkill)。奥義は DamageSum.ultimateOf</li>
 * </ul>
 * どの敵に付けるかは主題から(ボスだけ。docs/notes/p4-balance.md の 2026-12-09)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class MobResist {

    public static final String CRIT = "crit", SKILL = "skill", BACK = "back", NORMAL = "normal", ULTIMATE = "ultimate", SLOW = "slow";

    private MobResist() {}

    /** 確かめ用の上書き(敵ごと。GameTest が同じ敵で耐性のある時と無い時の傷を比べる)。 */
    private static final java.util.Map<java.util.UUID, java.util.Map<String, Float>> TEST = new java.util.HashMap<>();

    public static void testSet(LivingEntity e, String kind, float value) {
        TEST.computeIfAbsent(e.getUUID(), k -> new java.util.HashMap<>()).put(kind, value);
    }

    public static void testClear(LivingEntity e) {
        TEST.remove(e.getUUID());
    }

    /** その敵の耐性(0〜1。MmmoMob でなければ 0)。 */
    public static float of(LivingEntity e, String kind) {
        if (!(e instanceof MmmoMob m)) return 0F;
        java.util.Map<String, Float> t = TEST.isEmpty() ? null : TEST.get(e.getUUID());
        float v = t != null && t.containsKey(kind) ? t.get(kind) : m.def().resistOf(kind);
        return Math.max(0F, Math.min(1F, v));
    }

    /** 上乗せに掛ける割合(1 − 耐性)。 */
    public static double keep(LivingEntity e, String kind) {
        return 1.0 - of(e, kind);
    }

    /** その傷の種類の耐性の名前(プレイヤーの傷でなければ null。純粋な分け方: 奥義 → スキル → 通常攻撃)。 */
    public static String kindOf(DamageSource src) {
        if (!(src.getEntity() instanceof Player)) return null;
        if (DamageSum.ultimateOf(src)) return ULTIMATE;
        if (GearIds.isSkill(src)) return SKILL;
        return GearIds.isNormal(src) ? NORMAL : null;
    }

    /** 縮めた移動速度低下を付け直している最中(付け直しの分は縮めない)。 */
    private static boolean reapplying;

    /** 移動速度低下の耐性: 付く時に、持続を (1 − 耐性) 倍にして付け直す(1 で付かない。終わりの無い物はそのまま)。 */
    @SubscribeEvent
    public static void onEffect(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable event) {
        if (reapplying || !(event.getEntity() instanceof MmmoMob m) || m.level().isClientSide) return;
        net.minecraft.world.effect.MobEffectInstance inst = event.getEffectInstance();
        if (inst == null || !inst.is(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN) || inst.isInfiniteDuration()) return;
        float r = of(m, SLOW);
        if (r <= 0F) return;
        event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        int t = Math.round(inst.getDuration() * (1F - r));
        if (t <= 0) return;
        reapplying = true;
        try {
            m.addEffect(new net.minecraft.world.effect.MobEffectInstance(inst.getEffect(), t, inst.getAmplifier(), inst.isAmbient(), inst.isVisible(), inst.showIcon()),
                    event.getEffectSource());
        } finally {
            reapplying = false;
        }
    }

    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof MmmoMob m) || event.getAmount() <= 0F) return;
        String kind = kindOf(event.getSource());
        if (kind == null) return;
        float r = of(m, kind);
        if (r > 0F) DamageSum.cut(m, event.getSource(), r);
    }
}
