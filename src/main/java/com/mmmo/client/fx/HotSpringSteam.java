package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.ValmeLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 峠の湯ヴァルメの湯けむり(依頼者の決定 2026-11-14: 粒子を足す。通信なし)。本作の世界で湯の近く(町の中心から 90 以内)に居る時だけ、
 * 2 tick ごとに、立っている所の周り 24 ブロックの湯の上(ValmeLayout.hotWater)へ白い煙の粒をいくつか出す。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class HotSpringSteam {

    /** 粒を出す町の中心からの距離、プレイヤーの周りの広さ、1 回の試し数。 */
    public static final int NEAR = 90, SPREAD = 24, TRIES = 24;

    private HotSpringSteam() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null || mc.isPaused() || !level.dimension().equals(ModDimensions.WORLD)) return;
        if ((level.getGameTime() & 1) != 0) return;
        double dx = p.getX() - ValmeLayout.CX, dz = p.getZ() - ValmeLayout.CZ;
        if (dx * dx + dz * dz > NEAR * NEAR) return;
        RandomSource r = level.random;
        for (int i = 0; i < TRIES; i++) {
            int x = p.getBlockX() + r.nextInt(SPREAD * 2 + 1) - SPREAD, z = p.getBlockZ() + r.nextInt(SPREAD * 2 + 1) - SPREAD;
            int y = ValmeLayout.hotWater(x, z);
            if (y < 0) continue;
            level.addParticle(ParticleTypes.WHITE_SMOKE, x + r.nextDouble(), y + 1.0, z + r.nextDouble(), (r.nextDouble() - 0.5) * 0.01, 0.03 + r.nextDouble() * 0.03,
                    (r.nextDouble() - 0.5) * 0.01);
        }
    }
}
