package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.trophy.Trophies;
import com.mmmo.trophy.TrophyShelfEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 記念品と飾り台(依頼者の決定 2026-11-16): 達成は 1 回だけ記念品を渡す、カードの卓は全部、闘技場は連勝(負けで 0)、騎獣の最大、ダンジョン全部、飾り台に 3 つ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TrophyGameTests {

    private static int count(ServerPlayer p, String id) {
        return p.getInventory().countItem(com.mmmo.core.registry.ModItems.TROPHIES.get(id).get());
    }

    @GameTest(template = "empty")
    public static void trophiesAwardOnce(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "trophy" + helper.getLevel().getRandom().nextInt(100000));   // ダンジョンの記録はサーバーに残るので毎回別の人
        p.setData(ModAttachments.TROPHIES, Trophies.Data.NEW);
        p.getInventory().clearContent();
        // カード: 全部の卓に勝つまでは無い
        var tables = com.mmmo.tavern.CardTables.LOADER.all().keySet().stream().map(net.minecraft.resources.ResourceLocation::getPath).toList();
        T.check(tables.size() >= 2, "カードの卓: " + tables);
        for (int i = 0; i < tables.size(); i++) {
            T.check(count(p, Trophies.CARD_MASTER) == 0, "全部に勝つ前に記念品");
            Trophies.onCardWin(p, tables.get(i));
            Trophies.onCardWin(p, tables.get(0));
        }
        T.check(count(p, Trophies.CARD_MASTER) == 1, "全部の卓に勝って記念品が無い");
        ItemStack card = p.getInventory().items.stream().filter(s -> s.is(com.mmmo.core.registry.ModItems.TROPHIES.get(Trophies.CARD_MASTER).get())).findFirst().orElse(ItemStack.EMPTY);
        T.check(p.getGameProfile().getName().equals(card.get(ModDataComponents.TROPHY_OWNER.get())), "持ち主の名前: " + card.get(ModDataComponents.TROPHY_OWNER.get()));
        // 闘技場: 9 勝 → 負け → 10 連勝で記念品
        for (int k = 0; k < Trophies.ARENA_STREAK - 1; k++) Trophies.onArena(p, 1);
        Trophies.onArena(p, -1);
        T.check(Trophies.get(p).streak() == 0 && count(p, Trophies.ARENA_TEN) == 0, "負けで連勝が戻らない");
        for (int k = 0; k < Trophies.ARENA_STREAK; k++) Trophies.onArena(p, 1);
        T.check(count(p, Trophies.ARENA_TEN) == 1, "10 連勝で記念品が無い");
        for (int k = 0; k < Trophies.ARENA_STREAK; k++) Trophies.onArena(p, 1);
        T.check(count(p, Trophies.ARENA_TEN) == 1, "記念品が 2 つ");
        // 騎獣
        Trophies.onMountLevel(p, com.mmmo.mount.MountRules.MAX_LEVEL - 1);
        T.check(count(p, Trophies.MOUNT_MAX) == 0, "最大の前に記念品");
        Trophies.onMountLevel(p, com.mmmo.mount.MountRules.MAX_LEVEL);
        T.check(count(p, Trophies.MOUNT_MAX) == 1, "騎獣の記念品");
        // ダンジョン: 全部を制覇した時だけ
        var rec = com.mmmo.world.DungeonRecords.get(helper.getLevel().getServer());
        var all = com.mmmo.world.Dungeons.ALL;
        for (int k = 0; k < all.size() - 1; k++) rec.markRewarded(all.get(k).id(), p.getUUID());
        Trophies.onDungeon(p);
        T.check(count(p, Trophies.DUNGEON_ALL) == 0, "全部の前に記念品");
        rec.markRewarded(all.get(all.size() - 1).id(), p.getUUID());
        Trophies.onDungeon(p);
        T.check(count(p, Trophies.DUNGEON_ALL) == 1, "全部の制覇で記念品が無い");
        p.setData(ModAttachments.TROPHIES, Trophies.Data.NEW);
        helper.succeed();
    }

    /** 節目の記録(2026-11-23): 釣った数の節目で記念品とヴェル。魚の地域のコンプリートとカードの全勝もヴェル。 */
    @GameTest(template = "empty")
    public static void fishMilestonesPayVel(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "fishmile");
        p.setData(ModAttachments.TROPHIES, Trophies.Data.NEW);
        p.getInventory().clearContent();
        long vel = Trophies.milestoneVel(p);
        T.check(vel > 0 && Trophies.milestone("fish_elda") && Trophies.milestone(Trophies.CARD_MASTER) && !Trophies.milestone(Trophies.ARENA_TEN), "節目の判定");
        for (int i = 0; i < Trophies.FISH_STEPS[0] - 1; i++) Trophies.onFish(p);
        T.check(count(p, "fish_count_" + Trophies.FISH_STEPS[0]) == 0, "節目の前に記念品");
        long before = com.mmmo.economy.Money.get(p);
        Trophies.onFish(p);
        T.check(count(p, "fish_count_" + Trophies.FISH_STEPS[0]) == 1, "節目で記念品が無い");
        T.check(com.mmmo.economy.Money.get(p) - before == vel, "節目のヴェル: " + (com.mmmo.economy.Money.get(p) - before));
        before = com.mmmo.economy.Money.get(p);
        Trophies.award(p, "fish_elda");
        T.check(com.mmmo.economy.Money.get(p) - before == vel, "地域のコンプリートのヴェル");
        before = com.mmmo.economy.Money.get(p);
        Trophies.award(p, Trophies.ARENA_TEN);
        T.check(com.mmmo.economy.Money.get(p) == before, "節目でない記念品でヴェル");
        p.setData(ModAttachments.TROPHIES, Trophies.Data.NEW);
        p.getInventory().clearContent();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void trophyShelfHoldsThree(GameTestHelper helper) {
        BlockPos at = new BlockPos(1, 2, 1);
        helper.setBlock(at, ModBlocks.TROPHY_SHELF.get());
        T.check(helper.getBlockEntity(at) instanceof TrophyShelfEntity, "飾り台の中身が無い");
        TrophyShelfEntity be = helper.getBlockEntity(at);
        for (String id : java.util.List.of(Trophies.CARD_MASTER, Trophies.ARENA_TEN, Trophies.MOUNT_MAX)) T.check(be.put(Trophies.stack(id, "a")), "飾れない: " + id);
        T.check(!be.put(Trophies.stack(Trophies.DUNGEON_ALL, "a")), "4 つ目を飾れた");
        T.check(be.take().is(com.mmmo.core.registry.ModItems.TROPHIES.get(Trophies.MOUNT_MAX).get()), "右から取れない");
        // 保存して読むと同じ
        var reg = helper.getLevel().registryAccess();
        var tag = be.saveWithoutMetadata(reg);
        TrophyShelfEntity copy = new TrophyShelfEntity(be.getBlockPos(), be.getBlockState());
        copy.loadWithComponents(tag, reg);
        T.check(copy.items().get(0).is(com.mmmo.core.registry.ModItems.TROPHIES.get(Trophies.CARD_MASTER).get()) && copy.items().get(2).isEmpty(), "保存");
        // 壊すと飾った物も落ちる
        helper.destroyBlock(at);
        T.check(!helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(at)).inflate(2),
                e -> e.getItem().getItem() instanceof com.mmmo.trophy.TrophyItem).isEmpty(), "壊して記念品が落ちない");
        helper.succeed();
    }
}
