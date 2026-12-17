package com.mmmo.casino.table;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * カジノの遊びの机の 1 ブロック(緑の羅紗の天板。壊せない。町の地形が置く。形と絵は tools/gen_casino.py)。
 * 押した場所を、その机の遊びへ渡す(CasinoTables.click。どの机かは場所で決まる)。
 */
public class CasinoTableBlock extends Block {

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);

    public CasinoTableBlock(Properties props) {
        super(props);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) CasinoTables.click(sp, pos, hit.getLocation());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
