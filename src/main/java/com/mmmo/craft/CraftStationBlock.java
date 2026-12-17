package com.mmmo.craft;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 生産台(P4)。「使う」と、その系統の生産盤の画面が開く(Crafting.open)。転移地点の周りに置かれる(CraftSites)。壊せない。 */
public class CraftStationBlock extends Block {

    private static final VoxelShape LOW = Block.box(1, 0, 1, 15, 14, 15);

    private final CraftLine line;

    public CraftStationBlock(BlockBehaviour.Properties props, CraftLine line) {
        super(props);
        this.line = line;
    }

    public CraftLine line() {
        return line;
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(p -> new CraftStationBlock(p, CraftLine.SMITH));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return line == CraftLine.ALCHEMY ? LOW : Shapes.block();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) Crafting.open(sp, line, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
