package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.core.registry.ModItems;
import com.mmmo.house.HerbPlanterBlock;
import com.mmmo.house.HerbPlanterEntity;
import com.mmmo.house.HouseKeyItem;
import com.mmmo.house.LoadoutStandEntity;
import com.mmmo.house.Loadouts;
import com.mmmo.house.Mail;
import com.mmmo.house.Seeds;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 家の設備(依頼者の決定 2026-11-16): 郵便(持ちきれない報酬)、植木鉢の畑、組み替え台、家の鍵、家の生産台。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class HouseGearGameTests {

    @GameTest(template = "empty")
    public static void mailKeepsOverflow(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "mail");
        p.setData(ModAttachments.MAIL, Mail.Data.NEW);
        p.getInventory().clearContent();
        for (int k = 0; k < p.getInventory().items.size(); k++) p.getInventory().items.set(k, new ItemStack(Items.STONE, 64));
        Mail.give(p, new ItemStack(Items.DIAMOND, 3));
        T.check(Mail.items(p).size() == 1 && Mail.items(p).get(0).is(Items.DIAMOND), "持ちきれない物が郵便に入らない");
        T.check(Mail.collect(p) == 0 && Mail.items(p).size() == 1, "いっぱいなのに受け取れた");
        p.getInventory().items.set(0, ItemStack.EMPTY);
        T.check(Mail.collect(p) == 3 && Mail.items(p).isEmpty() && p.getInventory().countItem(Items.DIAMOND) == 3, "受け取れない");
        p.getInventory().clearContent();
        Mail.give(p, new ItemStack(Items.EMERALD));
        T.check(Mail.items(p).isEmpty() && p.getInventory().countItem(Items.EMERALD) == 1, "入るのに郵便へ行った");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void planterGrowsAndHarvests(GameTestHelper helper) {
        BlockPos at = new BlockPos(1, 2, 1), abs = helper.absolutePos(at);
        helper.setBlock(at, ModBlocks.HERB_PLANTER.get());
        var level = helper.getLevel();
        T.check(Seeds.NODES.stream().allMatch(n -> !Seeds.stack(n).isEmpty()), "種のアイテムが無い");
        T.check(HerbPlanterBlock.growTicks("meadow_herbs") == com.mmmo.craft.Gathering.LOADER.get(Mmmo.id("meadow_herbs")).respawn() * HerbPlanterBlock.GROW_SCALE, "育つ時間");
        T.check(HerbPlanterBlock.plant(level, abs, "meadow_herbs") && !HerbPlanterBlock.plant(level, abs, "forest_herbs"), "植えられない・2 つ植えられた");
        T.check(level.getBlockState(abs).getValue(HerbPlanterBlock.STAGE) == 1, "芽の段にならない");
        T.check(HerbPlanterBlock.harvest(level, abs, level.getRandom()).isEmpty(), "育つ前に採れた");
        HerbPlanterEntity be = helper.getBlockEntity(at);
        be.set("meadow_herbs", level.getGameTime());
        int got = 0;
        for (int k = 0; k < 20 && got == 0; k++) {
            be.set("meadow_herbs", level.getGameTime());
            got = HerbPlanterBlock.harvest(level, abs, level.getRandom()).size();
        }
        T.check(got > 0, "育って採れない");
        T.check(be.seed().equals("meadow_herbs") && be.readyAt() > level.getGameTime(), "採った後にまた育たない");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void loadoutSwapsGear(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "loadout");
        p.getInventory().clearContent();
        BlockPos at = new BlockPos(1, 2, 1);
        helper.setBlock(at, ModBlocks.LOADOUT_STAND.get());
        LoadoutStandEntity be = helper.getBlockEntity(at);
        ItemStack sword = com.mmmo.loot.GearGen.plain(ModItems.SWORD.get(), 5), helm = com.mmmo.loot.GearGen.plain(ModItems.HELM.get(), 5);
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, sword.copy());
        p.setItemSlot(EquipmentSlot.HEAD, helm.copy());
        T.check(Loadouts.swap(p, be, 1), "着替えられない");
        T.check(p.getInventory().getItem(0).isEmpty() && p.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "着替えで脱げない");
        T.check(be.set(1).get(0).is(ModItems.SWORD.get()) && be.set(1).get(1).is(ModItems.HELM.get()), "台にしまわれない");
        T.check(Loadouts.swap(p, be, 1), "戻せない");
        T.check(p.getInventory().getItem(0).is(ModItems.SWORD.get()) && p.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.HELM.get()) && be.set(1).stream().allMatch(ItemStack::isEmpty), "元に戻らない");
        T.check(!Loadouts.swap(p, be, Loadouts.SETS), "無い組と着替えた");
        // 壊すと中身が落ちる
        Loadouts.swap(p, be, 0);
        helper.destroyBlock(at);
        T.check(helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(at)).inflate(2),
                e -> e.getItem().is(ModItems.SWORD.get())).size() == 1, "壊して中身が落ちない");
        p.getInventory().clearContent();
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void houseKeyAndStations(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "key" + helper.getLevel().getRandom().nextInt(100000));
        com.mmmo.economy.Estate.owners(helper.getLevel().getServer()).owner().values().remove(p.getUUID());
        T.check(HouseKeyItem.check(p) == HouseKeyItem.Result.NO_HOUSE, "家が無いのに使えた");
        T.check(!com.mmmo.economy.Estate.giveKey(p), "家が無いのに鍵をもらえた");
        // 家の生産台は町の生産台と同じ系統で、壊すと自分が落ちる
        BlockPos at = new BlockPos(1, 2, 1);
        helper.setBlock(at, ModBlocks.HOME_SMITH_STATION.get());
        T.check(ModBlocks.HOME_SMITH_STATION.get().line() == ModBlocks.SMITH_STATION.get().line(), "生産台の系統");
        helper.getLevel().destroyBlock(helper.absolutePos(at), true);   // helper.destroyBlock は落とさない
        T.check(!helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(at)).inflate(2),
                e -> e.getItem().is(ModItems.HOME_SMITH_STATION.get())).isEmpty(), "家の生産台が落ちない");
        helper.succeed();
    }
}
