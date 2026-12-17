package com.mmmo.casino;

import com.mmmo.mount.StableDecorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * スロット台(カジノ。壊せない。町の地形が置く。形と絵は tools/gen_casino.py)。画面は開かない(依頼者の指示 2026-11-21)。
 * 押すと自分の台になり、もう一度押すたびに賭けが切り替わる(casino/Casino.useMachine)。回すのは横のレバー(SlotLeverBlock)。
 * リールは台の画面の上に描く(client/fx/SlotReels)。当たりは形の範囲の箱(北向きの値。StableDecorBlock と同じく向きに合わせて回す)。
 */
public class SlotMachineBlock extends StableDecorBlock {

    public SlotMachineBlock(Properties props) {
        super(props, 1, 0, 2, 15, 24, 15);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) Casino.useMachine(sp, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
