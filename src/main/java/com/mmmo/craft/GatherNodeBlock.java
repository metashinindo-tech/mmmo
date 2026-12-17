package com.mmmo.craft;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 採集ポイント(P4)。叩く(左クリック)か「使う」(右クリック)と素材が取れ、採り尽くした姿(DEPLETED)になり、時間で戻る(取れ高と戻る時間は rpg/gathering)。
 * 壊せない。植物の形の物は通り抜けられる。
 */
public class GatherNodeBlock extends Block {

    public static final BooleanProperty DEPLETED = BooleanProperty.create("depleted");
    private static final VoxelShape PLANT = Block.box(2, 0, 2, 14, 13, 14);

    private final boolean plant;

    public GatherNodeBlock(BlockBehaviour.Properties props, boolean plant) {
        super(props);
        this.plant = plant;
        registerDefaultState(stateDefinition.any().setValue(DEPLETED, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(p -> new GatherNodeBlock(p, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DEPLETED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return plant ? PLANT : Shapes.block();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return plant ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) Gathering.gather(sp, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && player instanceof ServerPlayer sp && !sp.isCreative()) Gathering.gather(sp, pos);
    }

    /** 採れる間は光の粒が昇る(依頼者の指示 2026-11-23「採集場所をもう少し分かりやすく」。クライアントの近くのブロックの抽選で呼ばれる)。粒の数は私の判断。 */
    static final int SPARKLES = 3;

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(DEPLETED)) return;
        double top = plant ? 0.8 : 1.05;
        for (int i = 0; i < SPARKLES; i++)
            level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + top + random.nextDouble() * 0.3,
                    pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0.015 + random.nextDouble() * 0.02, 0);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(DEPLETED)) level.setBlock(pos, state.setValue(DEPLETED, false), Block.UPDATE_ALL);
    }
}
