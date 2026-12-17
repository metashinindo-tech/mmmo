package com.mmmo.trophy;

import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 記念品の飾り台(依頼者の決定 2026-11-16)。記念品(TrophyItem)を 3 つまで上に飾る。記念品を持って右クリック = 飾る、手が空で右クリック = 一番右の物を取る。
 * 本作の世界では、自分の家の部屋の中でだけ触れる(economy/Estate.canEdit)。壊すと飾った物も落ちる。クララの家具屋(小物)で売る。
 */
public class TrophyShelfBlock extends BaseEntityBlock {

    public static final MapCodec<TrophyShelfBlock> CODEC = simpleCodec(TrophyShelfBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 台の高さ(上に飾る。描画も同じ高さを使う)。 */
    public static final float TOP = 10F / 16F;
    private static final VoxelShape SHAPE_NS = Block.box(0, 0, 3, 16, 10, 13), SHAPE_EW = Block.box(3, 0, 0, 13, 10, 16);

    public TrophyShelfBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? SHAPE_NS : SHAPE_EW;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TrophyShelfEntity(pos, state);
    }

    /** 触れるか(本作の世界では自分の家の部屋だけ。創造モードは触れる)。 */
    static boolean canTouch(Player player, BlockPos pos) {
        if (!(player instanceof ServerPlayer p) || p.isCreative()) return true;
        if (!com.mmmo.world.ModDimensions.isWorld(p.level())) return true;
        return com.mmmo.economy.Estate.canEdit(p, pos);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof TrophyItem)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!canTouch(player, pos) || !(level.getBlockEntity(pos) instanceof TrophyShelfEntity be)) return ItemInteractionResult.FAIL;
        if (!be.put(stack.copyWithCount(1))) {
            player.displayClientMessage(Component.translatable("mmmo.trophy.shelf_full"), true);
            return ItemInteractionResult.FAIL;
        }
        stack.shrink(1);
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!canTouch(player, pos) || !(level.getBlockEntity(pos) instanceof TrophyShelfEntity be)) return InteractionResult.FAIL;
        ItemStack out = be.take();
        if (out.isEmpty()) return InteractionResult.PASS;
        if (!player.getInventory().add(out)) player.drop(out, false);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof TrophyShelfEntity be) {
            for (ItemStack s : be.items()) if (!s.isEmpty()) Block.popResource(level, pos, s.copy());
        }
        super.onRemove(state, level, pos, next, moved);
    }
}
