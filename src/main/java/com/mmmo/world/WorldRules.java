package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * 世界の決まり(指示書「基本ルール」)。本作の世界では、ブロックの破壊と設置を禁止(創造モードは除く。マイホームは P3 以降)。爆発でも壊れない。
 * クラフト・エンチャントはバニラの機能を無効化(生産盤と装備強化は P2): 作業台などを開けず、作るレシピをサーバーから外す。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class WorldRules {

    /** 開けなくするバニラの作業台など(全部の次元)。 */
    public static final TagKey<Block> VANILLA_CRAFTING = TagKey.create(Registries.BLOCK, Mmmo.id("vanilla_crafting"));
    /** 外すレシピの種類。 */
    public static final Set<RecipeType<?>> REMOVED = Set.of(RecipeType.CRAFTING, RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING,
            RecipeType.CAMPFIRE_COOKING, RecipeType.STONECUTTING, RecipeType.SMITHING);

    private WorldRules() {}

    private static boolean protectedFor(Level level, Entity e) {
        return isProtected(level.dimension(), e);
    }

    /** その次元で、その者がブロックを変えられないか(本作の世界とレイドの場で、創造モードでない)。 */
    public static boolean isProtected(ResourceKey<Level> dim, Entity e) {
        return (dim == ModDimensions.WORLD || dim == ModDimensions.RAID || dim == ModDimensions.MEMORY || dim == ModDimensions.RUINS) && !(e instanceof Player p && p.isCreative());
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof Level level && protectedFor(level, event.getPlayer())
                && (ModDimensions.isSealed(level) || !(event.getPlayer() instanceof net.minecraft.server.level.ServerPlayer p && com.mmmo.economy.Estate.canBreak(p, event.getPos()))
                && !Sieges.mayBreak(level, event.getPlayer(), event.getPos()))) event.setCanceled(true);   // レイドの場では家も砦も無い   // 砦: 持ち主の飾りと攻城戦の壁(2026-11-23)
    }

    /** 自分の家の部屋の中か(置く・壊すを許す。依頼者の決定 2026-11-16: economy/Estate)。 */
    private static boolean ownRoom(@javax.annotation.Nullable Entity e, net.minecraft.core.BlockPos pos) {
        return (e instanceof net.minecraft.server.level.ServerPlayer p && com.mmmo.economy.Estate.canEdit(p, pos)) || Sieges.mayPlace(e, pos);   // 砦の中庭(持ち主のクラン。2026-11-23)
    }

    /**
     * 地形の落とし物(作り直しで支えを失った草花・種)を、保存から読み込まれた時に消す(依頼者の報告 2026-11-26「捨てた物がたまって重い」:
     * 保存を見ると 1 つの区域に 2454 個、全部が花と種で、ふつうの落とし物は読み込まれていない間は時間が進まず消えない)。持ち主の居る物は残す。
     */
    @SubscribeEvent
    public static void onItemLoad(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity item && terrainDebris(item)
                && (event.getLevel().dimension() == ModDimensions.WORLD || event.getLevel().dimension() == ModDimensions.RAID)) event.setCanceled(true);
    }

    /** 地形の落とし物か(地形のブロックか、草の種。持ち主が無く、捨てた印も無い)。 */
    public static boolean terrainDebris(net.minecraft.world.entity.item.ItemEntity item) {
        if (item.getOwner() != null || item.getTags().contains(com.mmmo.economy.trade.Trade.TOSSED)) return false;
        net.minecraft.world.item.ItemStack st = item.getItem();
        return st.is(net.minecraft.world.item.Items.WHEAT_SEEDS)
                || st.getItem() instanceof net.minecraft.world.item.BlockItem bi && WorldShape.PALETTE.contains(bi.getBlock());
    }

    /** 畑を踏み荒らさない(作物が落とし物になる。依頼者の指示 2026-11-26「花とか作物がドロップするのやめて」)。 */
    @SubscribeEvent
    public static void onTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (event.getLevel() instanceof Level level && (ModDimensions.isWorld(level) || ModDimensions.isSealed(level))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof Level level) || !isProtected(level.dimension(), event.getEntity())) return;
        // 自分の家の部屋の中なら置ける(ベッドなど 2 つ以上のブロックの物は全部が部屋の中の時だけ)
        boolean ok = !ModDimensions.isSealed(level) && ownRoom(event.getEntity(), event.getPos());
        if (ok && event instanceof BlockEvent.EntityMultiPlaceEvent multi)
            for (var snap : multi.getReplacedBlockSnapshots()) ok = ok && ownRoom(event.getEntity(), snap.getPos());
        if (!ok) event.setCanceled(true);
    }

    /** バケツ(水・溶岩を置く・汲む)も使えない。 */
    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getItemStack().getItem() instanceof BucketItem && protectedFor(event.getLevel(), event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (ModDimensions.isWorld(event.getLevel()) || ModDimensions.isSealed(event.getLevel())) event.getAffectedBlocks().clear();
    }

    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getItemStack().getItem() instanceof BucketItem && protectedFor(event.getLevel(), event.getEntity())) {
            event.setCanceled(true);
            return;
        }
        // 箱(物を入れておける物)は開けない: 物の受け渡しは取引だけ(依頼者の指示 2026-11-15。economy/trade/Trade)。
        // 取り消さずに「使わない」にするので、神秘の宝箱(world/HiddenChests)は今まで通り開く
        if (protectedFor(event.getLevel(), event.getEntity()) && event.getLevel().getBlockEntity(event.getPos()) instanceof net.minecraft.world.Container && !ownRoom(event.getEntity(), event.getPos())) {
            event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);
            if (!event.getLevel().isClientSide && com.mmmo.world.HiddenChests.spotAt(event.getPos()) == null)
                event.getEntity().displayClientMessage(Component.translatable("mmmo.rules.no_container"), true);
            return;
        }
        if (event.getEntity().isCreative() || !event.getLevel().getBlockState(event.getPos()).is(VANILLA_CRAFTING)) return;
        event.setCanceled(true);
        if (!event.getLevel().isClientSide) event.getEntity().displayClientMessage(Component.translatable("mmmo.rules.no_crafting"), true);
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        stripRecipes(event.getServer());
    }

    /** /reload の後(全員へ送る前)にも外す。 */
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) stripRecipes(event.getPlayerList().getServer());
    }

    /** 作るレシピを外す。外した数を返す。 */
    public static int stripRecipes(MinecraftServer server) {
        List<RecipeHolder<?>> keep = new ArrayList<>();
        int removed = 0;
        for (RecipeHolder<?> r : server.getRecipeManager().getRecipes()) {
            if (REMOVED.contains(r.value().getType())) removed++;
            else keep.add(r);
        }
        if (removed > 0) {
            server.getRecipeManager().replaceRecipes(keep);
            Mmmo.LOGGER.info("バニラの作るレシピを {} 件外した(生産盤へ一本化)", removed);
        }
        return removed;
    }
}
