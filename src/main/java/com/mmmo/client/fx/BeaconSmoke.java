package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.world.GlacierVillages;
import com.mmmo.world.ModDimensions;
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
 * 狼煙の村カルドラの狼煙(依頼者の決定 2026-11-14: 案 A「尾根の狼煙台」、煙は粒子。通信なし)。本作の世界で狼煙台から NEAR 以内に居る時だけ、
 * 4 tick ごとに、塔の頂の火(GlacierVillages.FIRE_*)から高く昇る煙(焚き火の狼煙の粒)を出す。遠くからも見える。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class BeaconSmoke {

    /** 煙を出す狼煙台からの距離、1 回の粒の数。 */
    public static final int NEAR = 256, PUFFS = 2;

    private BeaconSmoke() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null || mc.isPaused() || !level.dimension().equals(ModDimensions.WORLD)) return;
        if ((level.getGameTime() & 3) != 0) return;
        double dx = p.getX() - GlacierVillages.FIRE_X, dz = p.getZ() - GlacierVillages.FIRE_Z;
        if (dx * dx + dz * dz > (double) NEAR * NEAR) return;
        RandomSource r = level.random;
        for (int i = 0; i < PUFFS; i++) {
            level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, GlacierVillages.FIRE_X + 0.3 + r.nextDouble() * 0.4,
                    GlacierVillages.FIRE_Y + 1.0, GlacierVillages.FIRE_Z + 0.3 + r.nextDouble() * 0.4, 0, 0.07, 0);
        }
    }
}
