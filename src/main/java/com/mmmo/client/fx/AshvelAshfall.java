package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.ModDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 灰都アシュヴェルに降る灰(依頼者の指示 2026-11-30「ネザーのような灰を降らせて」。通信なし)。
 * 本作の世界でカメラの居る所が地域アシュヴェルの時だけ、毎 tick カメラの周りの空の見える所へ、白い灰(玄武岩の三角州の粒)と黒い灰(ソウルサンドの谷の粒)を出す。
 * 屋根の下には降らせない(高さの図で空の見える所だけ)。粒の量はバニラの設定「パーティクル」に従う。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class AshvelAshfall {

    /** カメラの周りの横の広さ・下と上の広さ、1 tick の白い灰の数、黒い灰を出す割合(1/n)。 */
    public static final int SPREAD = 16, BELOW = 6, ABOVE = 16, WHITE = 70, DARK_EVERY = 5;

    private AshvelAshfall() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (mc.player == null || level == null || mc.isPaused() || !level.dimension().equals(ModDimensions.WORLD)) return;
        Vec3 c = mc.gameRenderer.getMainCamera().getPosition();
        if (Continent.regionAt((int) Math.floor(c.x), (int) Math.floor(c.z)) != Continent.Region.ASHVEL) return;
        RandomSource r = level.random;
        for (int i = 0; i < WHITE; i++) {
            double x = c.x + (r.nextDouble() * 2 - 1) * SPREAD, z = c.z + (r.nextDouble() * 2 - 1) * SPREAD;
            double y = c.y - BELOW + r.nextDouble() * (BELOW + ABOVE);
            if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z)) > y) continue;
            if (i % DARK_EVERY == 0) level.addParticle(ParticleTypes.ASH, x, y, z, 0, 0, 0);
            else level.addParticle(ParticleTypes.WHITE_ASH, x, y, z, 0, 0, 0);
        }
    }
}
