package com.mmmo.house;

import com.mmmo.craft.Crafting;
import com.mmmo.craft.GatherDef;
import com.mmmo.craft.Gathering;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 家の植木鉢の畑(依頼者の決定 2026-11-16)。草の種(SeedItem)を植えると、その採集ポイントの戻る時間 × GROW_SCALE で育ち、
 * 右クリックで採集ポイントと同じ取れ高(主の素材の★も同じ抽選)を採る。採ると同じ種のまままた育つ。手が空でしゃがんで右クリック = 種を抜く。
 * 見た目の段 STAGE: 0 = 空、1 = 育っている、2 = 採れる。
 */
public class HerbPlanterBlock extends BaseEntityBlock {

    public static final MapCodec<HerbPlanterBlock> CODEC = simpleCodec(HerbPlanterBlock::new);
    public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 2);
    /** 野の採集ポイントより育ちが遅い(倍)。 */
    public static final int GROW_SCALE = 2;
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 8, 15);

    public HerbPlanterBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(STAGE, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(STAGE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HerbPlanterEntity(pos, state);
    }

    /** 種の育つ時間(tick)。 */
    public static int growTicks(String node) {
        GatherDef def = Gathering.LOADER.get(com.mmmo.Mmmo.id(node));
        return (def == null ? 1200 : def.respawn()) * GROW_SCALE;
    }

    /** 植える。 */
    public static boolean plant(Level level, BlockPos pos, String node) {
        if (!(level.getBlockEntity(pos) instanceof HerbPlanterEntity be) || !be.seed().isEmpty()) return false;
        int t = growTicks(node);
        be.set(node, level.getGameTime() + t);
        level.setBlock(pos, level.getBlockState(pos).setValue(STAGE, 1), Block.UPDATE_ALL);
        level.scheduleTick(pos, level.getBlockState(pos).getBlock(), t);
        return true;
    }

    /** 採る(育っていれば取れ高を返し、また育て始める。育っていなければ空)。 */
    public static List<ItemStack> harvest(ServerLevel level, BlockPos pos, RandomSource rnd) {
        if (!(level.getBlockEntity(pos) instanceof HerbPlanterEntity be) || be.seed().isEmpty() || level.getGameTime() < be.readyAt()) return List.of();
        GatherDef def = Gathering.LOADER.get(ResourceLocation.fromNamespaceAndPath(com.mmmo.Mmmo.MOD_ID, be.seed()));
        List<ItemStack> got = def == null ? List.of() : Gathering.roll(def, rnd);
        int tier = Crafting.rollTier(rnd);
        for (ItemStack s : got) if (Crafting.isMain(s)) Crafting.withTier(s, tier);
        int t = growTicks(be.seed());
        be.set(be.seed(), level.getGameTime() + t);
        level.setBlock(pos, level.getBlockState(pos).setValue(STAGE, 1), Block.UPDATE_ALL);
        level.scheduleTick(pos, level.getBlockState(pos).getBlock(), t);
        return got;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource rnd) {
        if (level.getBlockEntity(pos) instanceof HerbPlanterEntity be && !be.seed().isEmpty()) {
            if (level.getGameTime() >= be.readyAt()) level.setBlock(pos, state.setValue(STAGE, 2), Block.UPDATE_ALL);
            else level.scheduleTick(pos, this, (int) Math.max(1, be.readyAt() - level.getGameTime()));
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof SeedItem seed)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!HouseRules.canTouch(player, pos)) return ItemInteractionResult.FAIL;
        if (!plant(level, pos, seed.node)) {
            player.displayClientMessage(Component.translatable("mmmo.planter.taken"), true);
            return ItemInteractionResult.FAIL;
        }
        if (!player.getAbilities().instabuild) stack.shrink(1);
        player.displayClientMessage(Component.translatable("mmmo.planter.planted", Component.translatable("block.mmmo." + seed.node), Math.max(1, growTicks(seed.node) / 1200)), true);
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!HouseRules.canTouch(player, pos) || !(level.getBlockEntity(pos) instanceof HerbPlanterEntity be)) return InteractionResult.FAIL;
        ServerPlayer p = (ServerPlayer) player;
        if (be.seed().isEmpty()) {
            p.displayClientMessage(Component.translatable("mmmo.planter.empty"), true);
            return InteractionResult.SUCCESS;
        }
        if (p.isShiftKeyDown()) {   // 抜く(種が戻る)
            ItemStack seed = Seeds.stack(be.seed());
            be.set("", 0L);
            level.setBlock(pos, state.setValue(STAGE, 0), Block.UPDATE_ALL);
            if (!seed.isEmpty() && !p.getInventory().add(seed)) p.drop(seed, false);
            return InteractionResult.SUCCESS;
        }
        List<ItemStack> got = harvest((ServerLevel) level, pos, p.getRandom());
        if (got.isEmpty()) {
            long left = Math.max(0, be.readyAt() - level.getGameTime());
            p.displayClientMessage(Component.translatable("mmmo.planter.growing", Math.max(1, (left + 1199) / 1200)), true);
            return InteractionResult.SUCCESS;
        }
        for (ItemStack s : got) {
            p.displayClientMessage(Component.translatable("mmmo.gather.got", Component.translatable("mmmo.gather.item", s.getHoverName(), s.getCount())), true);
            Mail.give(p, s);
        }
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, net.minecraft.sounds.SoundSource.BLOCKS, 1F, 1F);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof HerbPlanterEntity be && !be.seed().isEmpty())
            Block.popResource(level, pos, Seeds.stack(be.seed()));
        super.onRemove(state, level, pos, next, moved);
    }
}
