package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.buff.BuffFx;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModEffects;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * プレイヤーの強化の演出(2026-11-25。combat/buff/BuffFx)。
 * 強化 → 見た目の割り当て・弱体は出さない・スキルの能力値でオーラが付く・状態効果の残りがオーラの長さになる・長すぎる物はオーラを出さない・続けて光らせない。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BuffFxGameTests {

    private BuffFxGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void buffLooksAndAura(GameTestHelper helper) {
        T.check(BuffFx.lookOf(ModEffects.FERVOR) == BuffFx.Look.POWER && BuffFx.lookOf(ModEffects.BULWARK) == BuffFx.Look.GUARD && BuffFx.lookOf(ModEffects.MEDITATION) == BuffFx.Look.SPIRIT
                && BuffFx.lookOf(MobEffects.MOVEMENT_SPEED) == BuffFx.Look.HASTE && BuffFx.lookOf(ModEffects.POISON) == null && BuffFx.lookOf(ModEffects.BLESSING) == null, "状態効果の見た目");
        T.check(BuffFx.lookOf(Attributes.ATTACK_DAMAGE, 0.2) == BuffFx.Look.POWER && BuffFx.lookOf(ModAttributes.CRIT_CHANCE, 0.1) == BuffFx.Look.POWER
                && BuffFx.lookOf(ModAttributes.DAMAGE_REDUCTION, 0.1) == BuffFx.Look.GUARD && BuffFx.lookOf(Attributes.MOVEMENT_SPEED, 0.2) == BuffFx.Look.HASTE
                && BuffFx.lookOf(ModAttributes.ATTACK_SPEED_TIER, 1) == BuffFx.Look.HASTE && BuffFx.lookOf(Attributes.ATTACK_DAMAGE, -0.2) == null && BuffFx.lookOf(Attributes.LUCK, 1) == null, "能力値の見た目");
        ServerPlayer p = T.fakePlayer(helper, "buff_fx");
        BuffFx.reset(p.getUUID());
        p.removeAllEffects();
        for (BuffFx.Look l : BuffFx.Look.values()) T.check(BuffFx.left(p, l) == 0, "初めからオーラがある: " + l);
        // スキルの能力値: 時間つきでオーラが付く。長すぎる物は付かない。プレイヤーでない物・弱体は付かない
        BuffFx.onAttribute(p, Attributes.ATTACK_DAMAGE, 0.2, 200);
        T.check(BuffFx.left(p, BuffFx.Look.POWER) == 200 && BuffFx.left(p, BuffFx.Look.GUARD) == 0, "能力値でオーラが付かない: " + BuffFx.left(p, BuffFx.Look.POWER));
        BuffFx.onAttribute(p, Attributes.MOVEMENT_SPEED, -0.2, 200);
        BuffFx.onAttribute(p, ModAttributes.DAMAGE_REDUCTION, 0.1, BuffFx.MAX_AURA + 1);
        T.check(BuffFx.left(p, BuffFx.Look.HASTE) == 0 && BuffFx.left(p, BuffFx.Look.GUARD) == 0, "弱体・長すぎる強化でオーラが付いた");
        // 続けて光らせない
        BuffFx.reset(p.getUUID());
        T.check(BuffFx.burst(p, BuffFx.Look.GUARD, 0) && !BuffFx.burst(p, BuffFx.Look.GUARD, 0) && BuffFx.burst(p, BuffFx.Look.HASTE, 0), "続けて光った");
        // 状態効果: 残りの長さがオーラの長さ。長すぎる物は数えない
        p.addEffect(new MobEffectInstance(ModEffects.BULWARK, 120, 0));
        T.check(BuffFx.left(p, BuffFx.Look.GUARD) == 120, "状態効果のオーラの長さ: " + BuffFx.left(p, BuffFx.Look.GUARD));
        p.removeAllEffects();
        p.addEffect(new MobEffectInstance(ModEffects.FERVOR, BuffFx.MAX_AURA + 100, 0));
        T.check(BuffFx.left(p, BuffFx.Look.POWER) == 0 && BuffFx.left(p, BuffFx.Look.GUARD) == 0, "長すぎる状態効果でオーラが付いた");
        p.removeAllEffects();
        BuffFx.reset(p.getUUID());
        // デザリアの武具型の一撃の大きさ: 段階が上がるほど大きく、相手の幅に合わせる(上限あり)
        float light = com.mmmo.combat.hit.HitFeel.wishHitSize(com.mmmo.combat.hit.HitGrade.LIGHT, 0.6F), heavy = com.mmmo.combat.hit.HitFeel.wishHitSize(com.mmmo.combat.hit.HitGrade.HEAVY, 0.6F);
        float ult = com.mmmo.combat.hit.HitFeel.wishHitSize(com.mmmo.combat.hit.HitGrade.ULTIMATE, 0.6F), huge = com.mmmo.combat.hit.HitFeel.wishHitSize(com.mmmo.combat.hit.HitGrade.LIGHT, 20F);
        T.check(light < heavy && heavy < ult && huge > light && huge <= 3F, "願いの一撃の大きさ: " + light + " " + heavy + " " + ult + " " + huge);
        helper.succeed();
    }
}
