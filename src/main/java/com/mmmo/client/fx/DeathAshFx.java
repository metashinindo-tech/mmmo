package com.mmmo.client.fx;

import com.mmmo.core.registry.ModParticles;
import com.mmmo.mob.DeathAsh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 死に際の灰を出す(Modular Staves の Vfx.ashTick の移植。元はサーバーが粒を送るが、本作は倒れた敵を見ている側で出す)。
 * 当たり判定の箱の中に、頭から順に下がる範囲で煙と粒を出し、最後に足元へ灰の跡を残す。色は足元のブロックの地図の色。
 */
public final class DeathAshFx {

    /** 煙と粒の大きさ(ブロック)・寿命(tick)。元の演出の値。 */
    public static final float SMOKE_SIZE = 0.18F, SMOKE_SIZE_JITTER = 0.12F, MOTE_SIZE = 0.06F, STAIN_SIZE = 0.5F;
    public static final int SMOKE_LIFE = 24, SMOKE_LIFE_JITTER = 14, MOTE_LIFE = 18, MOTE_LIFE_JITTER = 10, STAIN_LIFE = 40;
    /** 漂う速さ(ブロック/tick)。 */
    public static final double SMOKE_DRIFT = 0.02, SMOKE_RISE = 0.01, MOTE_DRIFT = 0.04, MOTE_RISE = 0.02;
    /** 煙を暗くする割合の上限と、跡の暗さ。 */
    public static final float SMOKE_SOOT = 0.4F, STAIN_DARK = 0.3F;

    private DeathAshFx() {}

    public static void tick(LivingEntity e, int deathTime) {
        if (!DeathAsh.active(deathTime)) return;
        Level level = e.level();
        BlockPos below = e.blockPosition().below();
        BlockState st = level.getBlockState(below);
        int stone = st.isAir() ? DeathAsh.GREY : st.getMapColor(level, below).col;
        AABB b = e.getBoundingBox();
        RandomSource r = e.getRandom();
        double top = DeathAsh.top(b.minY, b.maxY, deathTime);
        for (int i = 0; i < DeathAsh.PER_TICK; i++) {
            double x = Mth.lerp(r.nextDouble(), b.minX, b.maxX), y = Mth.lerp(r.nextDouble(), b.minY, top), z = Mth.lerp(r.nextDouble(), b.minZ, b.maxZ);
            spawn(ModParticles.ASH_SMOKE.get(), x, y, z, r.nextGaussian() * SMOKE_DRIFT, SMOKE_RISE, r.nextGaussian() * SMOKE_DRIFT,
                    DeathAsh.mix(stone, DeathAsh.SOOT, r.nextFloat() * SMOKE_SOOT), SMOKE_SIZE + r.nextFloat() * SMOKE_SIZE_JITTER, SMOKE_LIFE + r.nextInt(SMOKE_LIFE_JITTER));
            spawn(ModParticles.ASH_MOTE.get(), x, y, z, r.nextGaussian() * MOTE_DRIFT, MOTE_RISE, r.nextGaussian() * MOTE_DRIFT,
                    stone, MOTE_SIZE, MOTE_LIFE + r.nextInt(MOTE_LIFE_JITTER));
        }
        if (deathTime == DeathAsh.STAIN_AT) {
            spawn(ModParticles.ASH_STAIN.get(), e.getX(), b.minY + 0.05, e.getZ(), 0, 0, 0, DeathAsh.mix(stone, DeathAsh.STAIN_SOOT, STAIN_DARK), STAIN_SIZE, STAIN_LIFE);
        }
    }

    private static void spawn(ParticleOptions type, double x, double y, double z, double dx, double dy, double dz, int rgb, float size, int life) {
        Particle p = Minecraft.getInstance().particleEngine.createParticle(type, x, y, z, dx, dy, dz);
        if (p instanceof AshParticle ash) {
            ash.shape(size, life);
            ash.setColor((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F);
        }
    }
}
