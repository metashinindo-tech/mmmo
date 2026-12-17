package com.mmmo.casino.pachinko;

import com.mmmo.mount.StableDecorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * ピンボール台(2026-11-26 にパチンコから置き換え。名前はパチンコのまま。横 2 × 縦 2 の 4 ブロックで 1 台。壊せない。町の地形が置く。形と絵は tools/gen_casino.py)。
 * part = 客から見て 0 左下・1 右下・2 左上・3 右上。向き(FACING)= 正面(客の側)。台の場所は左下のブロック(origin)。
 * 盤面を右クリックすると 1 回を始める(casino/pachinko/Pachinko.use)。遊んでいる間の左右クリックはフリッパー(client/casino/PachinkoRender が横取りする)。
 * 盤面・玉・フリッパーは client/casino/PachinkoRender が描く。
 */
public class PachinkoBlock extends StableDecorBlock {

    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 3);
    public PachinkoBlock(Properties props) {
        super(props, 0, 0, 3, 16, 16, 16);
        registerDefaultState(defaultBlockState().setValue(PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, PART);
    }

    /** この部分の台の場所(左下のブロック)。客から見た右 = 向きの反時計回り。 */
    public static BlockPos origin(BlockState state, BlockPos pos) {
        int part = state.getValue(PART);
        return pos.relative(state.getValue(FACING).getClockWise(), part & 1).below(part >> 1);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) Pachinko.use(sp, origin(state, pos));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
