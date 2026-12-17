package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * デザリアの権能「無重」の動き(依頼者の決定 2026-11-19: 壁歩きは簡易版。視点は回らない)。プレイヤーの動きはクライアントが決めるので、ここで動かす。
 * 壁に向かって進むと登る(しゃがむと止まって張り付く)。効果の強さ 1 = 空中に立てる(落ちない。しゃがむと降りる)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class WallWalk {

    public static final double CLIMB = 0.22;

    private WallWalk() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isSpectator() || p.getAbilities().flying) return;
        MobEffectInstance e = p.getEffect(ModEffects.WEIGHTLESS);
        if (e == null) return;
        Vec3 v = p.getDeltaMovement();
        if (p.horizontalCollision) {
            p.setDeltaMovement(v.x, p.isShiftKeyDown() ? 0 : CLIMB, v.z);
            p.resetFallDistance();
        } else if (e.getAmplifier() >= 1 && !p.onGround() && !p.isShiftKeyDown() && v.y < 0) {
            p.setDeltaMovement(v.x, 0, v.z);
            p.resetFallDistance();
        }
    }
}
