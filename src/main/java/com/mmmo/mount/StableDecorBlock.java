package com.mmmo.mount;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 向きのある壊せない飾りの台(カジノの台が継ぐ)。もとは厩舎の家具の物で、厩舎の家具は消した(依頼者の指示 2026-12-08)。
 * 当たりは形の範囲の箱(北向きの値。向きに合わせて回す)。
 */
public class StableDecorBlock extends HorizontalDirectionalBlock {

    private final VoxelShape north, east, south, west;

    /** 当たりの箱(16 分の 1 の単位。北向き)。 */
    public StableDecorBlock(Properties props, double x0, double y0, double z0, double x1, double y1, double z1) {
        super(props);
        north = box(x0, y0, z0, x1, y1, z1);
        east = box(16 - z1, y0, x0, 16 - z0, y1, x1);
        south = box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
        west = box(z0, y0, 16 - x1, z1, y1, 16 - x0);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        throw new UnsupportedOperationException("厩舎の家具はデータから作らない");
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (s.getValue(FACING)) {
            case EAST -> east;
            case SOUTH -> south;
            case WEST -> west;
            default -> north;
        };
    }

    /** 向きを付けた状態。 */
    public BlockState facing(Direction d) {
        return defaultBlockState().setValue(FACING, d);
    }
}
