package com.mmmo.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 灰の王冠(灰に沈む王のレイドを呼ぶ物。依頼者の指示 2026-12-10「灰王の祭壇は専用のものを作成して」の「呼ぶ鐘」の代わり)。
 * 黒い布の上に載った、歯の 1 つが折れた金の冠(炎の宝石)。右クリックで Raids.ASH_THRONE を始める(Raids.onBell)。形と絵は tools/gen_ash_crown.py(バニラの絵を使う)。
 * 壊せない・落とさない。魂の火の粒と灰の煙がのぼる。
 */
public class AshCrownBlock extends Block {

    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 10, 15);

    public AshCrownBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource rand) {
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        if (rand.nextInt(2) == 0) level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x + (rand.nextDouble() - 0.5) * 0.5, y + 0.2, z + (rand.nextDouble() - 0.5) * 0.5, 0, 0.02, 0);
        if (rand.nextInt(3) == 0) level.addParticle(ParticleTypes.SMOKE, x + (rand.nextDouble() - 0.5) * 0.4, y + 0.5, z + (rand.nextDouble() - 0.5) * 0.4, 0, 0.03, 0);
        if (rand.nextInt(6) == 0) level.addParticle(ParticleTypes.WHITE_ASH, x + (rand.nextDouble() - 0.5) * 2, y + 1 + rand.nextDouble(), z + (rand.nextDouble() - 0.5) * 2, 0, -0.01, 0);
    }
}
