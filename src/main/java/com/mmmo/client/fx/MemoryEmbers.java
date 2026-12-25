package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.world.ModDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;

/** 「燃える前の都」の空: 舞い上がる火の粉と、降る灰。屋根の下には出さない。粒の量はバニラの設定「パーティクル」に従う。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class MemoryEmbers {

    private static final int SPREAD = 18, ASH = 26, EMBER = 9;
    private static final DustColorTransitionOptions SPARK = new DustColorTransitionOptions(new Vector3f(1F, 0.62F, 0.18F), new Vector3f(0.55F, 0.12F, 0.05F), 0.7F);

    private MemoryEmbers() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (mc.player == null || level == null || mc.isPaused() || !ModDimensions.isMemory(level)) return;
        Vec3 c = mc.gameRenderer.getMainCamera().getPosition();
        RandomSource r = level.random;
        for (int i = 0; i < ASH + EMBER; i++) {
            double x = c.x + (r.nextDouble() * 2 - 1) * SPREAD, z = c.z + (r.nextDouble() * 2 - 1) * SPREAD, y = c.y - 5 + r.nextDouble() * 18;
            if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z)) > y) continue;
            if (i < ASH) level.addParticle(i % 3 == 0 ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH, x, y, z, 0, 0, 0);
            else if (i % 4 == 0) level.addParticle(ParticleTypes.FLAME, x, y, z, 0.03, 0.02 + r.nextDouble() * 0.03, 0.01);
            else level.addParticle(SPARK, x, y, z, 0.05, 0.08, 0.02);
        }
    }
}
