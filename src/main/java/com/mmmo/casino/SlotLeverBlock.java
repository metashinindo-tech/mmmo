package com.mmmo.casino;

import com.mmmo.core.Scheduler;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.mount.StableDecorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * スロット台のレバー(依頼者の決定 2026-11-21: レバーを台とは別に置く)。台の右隣(客から見て)に立つ台座と棒。押すと隣の台が回る(casino/Casino.useLever)。
 * 向きは台と同じ(正面 = 客の側)。台は、正面から見て左隣 = 向きを時計回りに回した側(machineOf)。押すと棒が手前へ倒れ、Casino.LEVER_TICKS で戻る(pulled)。
 */
public class SlotLeverBlock extends StableDecorBlock {

    public static final BooleanProperty PULLED = BooleanProperty.create("pulled");

    public SlotLeverBlock(Properties props) {
        super(props, 3, 0, 3, 13, 23, 13);
        registerDefaultState(defaultBlockState().setValue(PULLED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, PULLED);
    }

    /** このレバーの台の場所。 */
    public static BlockPos machineOf(BlockState lever, BlockPos pos) {
        return pos.relative(lever.getValue(FACING).getClockWise());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide || !(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) return InteractionResult.sidedSuccess(level.isClientSide);
        BlockPos machine = machineOf(state, pos);
        if (!level.getBlockState(machine).is(ModBlocks.SLOT_MACHINE.get())) return InteractionResult.CONSUME;
        if (Casino.useLever(sp, machine) == null) return InteractionResult.CONSUME;
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.6F, 0.7F);
        level.setBlock(pos, state.setValue(PULLED, true), Block.UPDATE_CLIENTS);
        BlockPos at = pos.immutable();
        Scheduler.later(sl, Casino.LEVER_TICKS, () -> {
            BlockState now = sl.getBlockState(at);
            if (now.is(this) && now.getValue(PULLED)) sl.setBlock(at, now.setValue(PULLED, false), Block.UPDATE_CLIENTS);
        });
        return InteractionResult.CONSUME;
    }
}
