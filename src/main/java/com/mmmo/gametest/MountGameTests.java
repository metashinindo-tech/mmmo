package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.Crafting;
import com.mmmo.craft.MaterialDef;
import com.mmmo.economy.Money;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import com.mmmo.mount.MountData;
import com.mmmo.mount.MountEntity;
import com.mmmo.mount.MountRecord;
import com.mmmo.mount.MountRules;
import com.mmmo.mount.Mounts;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 自分の馬(笛 1 本 = 馬 1 頭・貸し馬屋・呼ぶと帰す・距離と世話と餌で育つ・★と最大レベル・合成・崖登りと滑空とダッシュの決まり・傷を受けない・離れたら帰る)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MountGameTests {

    private static ItemStack whistle(MountRecord r) {
        ItemStack s = new ItemStack(ModItems.MOUNT_WHISTLE.get());
        if (r != null) s.set(ModDataComponents.MOUNT.get(), r);
        return s;
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mountWhistleFromStable(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "mount_shop");
        p.setData(ModAttachments.MOUNT, MountData.NEW);
        p.getInventory().clearContent();
        ShopDef shop = Shops.LOADER.get(Mmmo.id("town_stable"));
        T.check(shop != null && shop.items().size() == 1 && ShopDef.Entry.WHISTLE.equals(shop.items().get(0).item()), "貸し馬屋の品");
        long price = Shops.price(Baseline.data(), shop.items().get(0));
        T.check(price == Baseline.mountPrice(Baseline.data(), 5) && price > 0, "笛の値段: " + price);
        Money.set(p, price);
        T.check(Shops.buy(p, shop, 0) && p.getInventory().countItem(ModItems.MOUNT_WHISTLE.get()) == 1, "笛を買えない");
        // 初めて吹くと馬が決まる(テストの世界は本作の世界でないので呼べない)
        ItemStack s = p.getInventory().items.stream().filter(x -> x.is(ModItems.MOUNT_WHISTLE.get())).findFirst().orElseThrow();
        Mounts.whistle(p, s);
        MountRecord r = Mounts.record(s);
        T.check(r != null && MountRules.COATS.contains(r.coat()) && r.star() == 1 && r.level() == 1 && Mounts.active(p) == null, "笛で馬が決まらない");
        // 前の版の記録(プレイヤーの mmmo:mount)の馬は、記録の無い笛へ移る
        p.setData(ModAttachments.MOUNT, new MountData(MountData.VERSION, true, "roan", 120, 3, -1, -1));
        ItemStack old = whistle(null);
        MountRecord moved = Mounts.ensure(p, old);
        T.check("roan".equals(moved.coat()) && moved.points() == 120 && !p.getData(ModAttachments.MOUNT).owned(), "前の版の馬が移らない");
        p.getInventory().clearContent();
        helper.succeed();
    }

    /** 呼ぶと前に出る(壁なら後ろ)。段差は 2 段まで上がる(依頼者の指示 2026-11-23)。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void mountCalledInFront(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "mount_front");
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 2, 4.5));
        p.moveTo(at.x, at.y, at.z, 0F, 0F);   // 南(+z)を見る
        net.minecraft.core.BlockPos front = Mounts.callSpot(p);
        T.check(front.getZ() == net.minecraft.core.BlockPos.containing(at).getZ() + (int) Mounts.CALL_GAP && front.getX() == net.minecraft.core.BlockPos.containing(at).getX(), "前に出ない: " + front);
        for (int dy = 0; dy < 3; dy++) for (int dx = -2; dx <= 2; dx++) helper.setBlock(new net.minecraft.core.BlockPos(4 + dx, 2 + dy, 6), net.minecraft.world.level.block.Blocks.STONE);
        net.minecraft.core.BlockPos back = Mounts.callSpot(p);
        T.check(back.getZ() < net.minecraft.core.BlockPos.containing(at).getZ(), "壁の時に後ろへ出ない: " + back);
        MountEntity m = com.mmmo.core.registry.ModEntityTypes.MOUNT_HORSE.get().create(helper.getLevel());
        T.check(m != null && m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT) >= 2.0, "段差を 2 段上がれない");
        // サーバーの確かめで段差の所を戻さない(2026-11-27): 幅を広げる差し込みが入っている
        boolean mixed = false;
        for (java.lang.reflect.Method mt : net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredMethods()) if (mt.getName().endsWith("mmmo$mountTolerance")) mixed = true;
        T.check(mixed && com.mmmo.mount.MountRules.MOVE_TOLERANCE_SQR >= 1.2 * 1.2, "騎獣の動きの確かめの幅が広がっていない");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mountSummonGrowRecall(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "mount_owner");
        ServerPlayer other = T.fakePlayer(helper, "mount_other");
        p.getInventory().clearContent();
        ItemStack s = whistle(MountRecord.fresh("palomino"));
        p.getInventory().items.set(0, s);
        Mounts.TEST_OWNERS.put(p.getUUID(), p);
        BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        p.setPos(at.getX(), at.getY(), at.getZ());
        MountEntity m = Mounts.summon(p, Mounts.record(s), at);
        T.check(m != null && m.isAlive() && Mounts.active(p) == m && "palomino".equals(m.coat()) && m.mountLevel() == 1 && m.star() == 1, "馬を呼べない");
        T.near(m.getAttributeValue(Attributes.MOVEMENT_SPEED), MountRules.speed(1), 1e-6, "Lv1 の速さ");
        // 傷を受けない(移動専用)。持ち主でなければ乗れない
        T.check(!m.hurt(helper.getLevel().damageSources().generic(), 5F) && m.getHealth() == m.getMaxHealth(), "馬が傷を受けた");
        T.check(Mounts.interact(other, m, ItemStack.EMPTY) && !m.hasPassenger(other), "他の人が乗れた");
        // 育つと、居る馬の速さと跳ぶ力が上がる。★1 は Lv10 まで、★2 で Lv20 まで
        Mounts.edit(p, m.mountId(), r -> r.withPoints(MountRules.need(5), 0));
        T.check(m.mountLevel() == 5, "レベル: " + m.mountLevel());
        T.near(m.getAttributeValue(Attributes.MOVEMENT_SPEED), MountRules.speed(5), 1e-6, "Lv5 の速さ");
        T.near(m.getAttributeValue(Attributes.JUMP_STRENGTH), MountRules.jump(5), 1e-6, "Lv5 の跳ぶ力");
        Mounts.edit(p, m.mountId(), r -> r.withPoints(99999, 0));
        T.check(m.mountLevel() == 10, "★1 の上限: " + m.mountLevel());
        Mounts.edit(p, m.mountId(), r -> r.withStar(2));
        T.check(m.mountLevel() == 20 && m.star() == 2, "★2 の上限: " + m.mountLevel());
        // もう一度吹くと帰る
        Mounts.whistle(p, s);
        T.check(Mounts.active(p) == null && !m.isAlive(), "笛で帰らない");
        // 持ち主から離れすぎると帰る
        MountEntity m2 = Mounts.summon(p, Mounts.record(s), at);
        p.setPos(at.getX() + Mounts.LEAVE_RANGE + 20, at.getY(), at.getZ());
        helper.runAfterDelay(3, () -> {
            T.check(!m2.isAlive() && Mounts.active(p) == null, "離れても帰らない");
            // 笛を手放すと帰る
            p.setPos(at.getX(), at.getY(), at.getZ());
            MountEntity m3 = Mounts.summon(p, Mounts.record(s), at);
            p.getInventory().clearContent();
            helper.runAfterDelay(25, () -> {
                T.check(!m3.isAlive() && Mounts.active(p) == null, "笛を手放しても帰らない");
                Mounts.TEST_OWNERS.remove(p.getUUID());
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mountGrowsByRideBrushFeed(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "mount_care");
        p.getInventory().clearContent();
        ItemStack s = whistle(MountRecord.fresh("bay"));
        p.getInventory().items.set(0, s);
        Mounts.TEST_OWNERS.put(p.getUUID(), p);
        BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        p.setPos(at.getX(), at.getY(), at.getZ());
        MountEntity m = Mounts.summon(p, Mounts.record(s), at);
        // 乗った距離 METERS_PER_POINT で 1 点(端数は持ち越す)
        Mounts.ridden(p, m.mountId(), 26);
        Mounts.ridden(p, m.mountId(), 14);
        T.check(Mounts.record(s).points() == 1 && Math.abs(Mounts.record(s).distance() - (40 - MountRules.METERS_PER_POINT)) < 1e-6, "距離の点: " + Mounts.record(s).points());
        // 毛並みは 1 日 1 回
        Mounts.brush(p, m);
        Mounts.brush(p, m);
        T.check(Mounts.record(s).points() == 1 + MountRules.BRUSH_POINTS, "ブラシの点: " + Mounts.record(s).points());
        // 餌: 前から 1 つずつ、馬のレベルの時間で食べ終えて点が入る(現実の時間)
        MaterialDef low = Crafting.MATERIALS.all().values().stream().filter(d -> d.levelMin() == 1 && !d.isTag()).findFirst().orElseThrow();
        ItemStack mat = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(low.item())));
        T.check(Mounts.materialLevel(mat) == 1 && Mounts.materialLevel(new ItemStack(Items.DIRT)) < 0, "素材のレベル");
        MountRecord r0 = Mounts.record(s).withFeed(List.of(mat.copy(), mat.copy(), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), 1000);
        MountRecord r1 = r0.fedUntil(1000 + MountRules.FEED_FAST - 1, Mounts::materialLevel);
        MountRecord r2 = r0.fedUntil(1000 + MountRules.FEED_FAST, Mounts::materialLevel);
        MountRecord r3 = r0.fedUntil(1000 + 2 * MountRules.FEED_FAST, Mounts::materialLevel);
        T.check(r1.points() == r0.points() && r2.points() == r0.points() + MountRules.feedPoints(1) && r3.points() == r0.points() + 2 * MountRules.feedPoints(1)
                && r3.feedStart() == 0 && r3.feedItems().stream().allMatch(ItemStack::isEmpty), "餌の食べ方");
        T.check(MountRules.feedMillis(9) == MountRules.FEED_FAST && MountRules.feedMillis(10) == MountRules.FEED_MID && MountRules.feedMillis(20) == MountRules.FEED_SLOW, "餌の時間");
        T.check(MountRules.canEat(1, 1) && !MountRules.canEat(5, 4), "高い素材を食べた");
        Mounts.TEST_OWNERS.remove(p.getUUID());
        Mounts.recall(p);
        p.getInventory().clearContent();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void mountFuseWhistles(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "mount_fuse");
        p.getInventory().clearContent();
        // どちらも Lv7 未満なら合わせられない
        p.setItemInHand(InteractionHand.MAIN_HAND, whistle(MountRecord.fresh("bay").withPoints(MountRules.need(6), 0)));
        p.setItemInHand(InteractionHand.OFF_HAND, whistle(MountRecord.fresh("white").withPoints(MountRules.need(3), 0)));
        T.check(Mounts.fuse(p) == Mounts.FuseResult.LOW_LEVEL, "Lv7 未満で合わせた");
        // 鞍袋が空でなければ合わせられない
        MountRecord a = MountRecord.fresh("bay").withPoints(MountRules.need(8), 0).withName("アオ");
        p.setItemInHand(InteractionHand.MAIN_HAND, whistle(a.withBag(List.of(new ItemStack(Items.APPLE)))));
        T.check(Mounts.fuse(p) == Mounts.FuseResult.NOT_EMPTY, "鞍袋が空でないのに合わせた");
        // 片方が Lv7 以上: ★が 1 つ上がり、低い方の親のレベル、名前は利き手の馬、親の笛は 1 本になる
        // 失敗(2026-11-15): 2 頭とも残り、どちらもレベルが 1 下がる
        p.setItemInHand(InteractionHand.MAIN_HAND, whistle(a));
        T.check(Mounts.fuse(p, 0.0) == Mounts.FuseResult.FAILED, "失敗しない");
        MountRecord fa = Mounts.record(p.getMainHandItem()), fb = Mounts.record(p.getOffhandItem());
        T.check(fa != null && fb != null && a.id().equals(fa.id()) && fa.level() == 7 && fb.level() == 2 && fa.star() == 1, "失敗の扱い: " + fa + " / " + fb);
        p.setItemInHand(InteractionHand.MAIN_HAND, whistle(a));
        p.setItemInHand(InteractionHand.OFF_HAND, whistle(MountRecord.fresh("white").withPoints(MountRules.need(3), 0)));
        T.check(Mounts.fuse(p, 0.99) == Mounts.FuseResult.OK, "合わせられない");
        MountRecord c = Mounts.record(p.getMainHandItem());
        T.check(c != null && c.star() == 2 && c.level() == 3 && "アオ".equals(c.name()) && !c.id().equals(a.id()) && p.getOffhandItem().isEmpty()
                && (c.coat().equals("bay") || c.coat().equals("white") || MountRules.SPECIAL_COATS.contains(c.coat())), "合わせた子: " + c);
        // まだ吹いていない笛も 1 頭として合わせられる(依頼者の指摘 2026-11-17。前は「両手に 1 本ずつ」と断っていた)
        p.setItemInHand(InteractionHand.MAIN_HAND, whistle(MountRecord.fresh("bay").withPoints(MountRules.need(8), 0)));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(com.mmmo.core.registry.ModItems.MOUNT_WHISTLE.get()));
        T.check(Mounts.fuse(p, 0.99) == Mounts.FuseResult.OK && Mounts.record(p.getMainHandItem()).star() == 2 && Mounts.record(p.getMainHandItem()).level() == 1, "吹いていない笛と合わせられない");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        T.check(Mounts.fuse(p) == Mounts.FuseResult.NEED_TWO, "笛 1 本で合わせた");
        // ★3 より上にはできない
        p.setItemInHand(InteractionHand.MAIN_HAND, whistle(MountRecord.fresh("bay").withStar(3).withPoints(MountRules.need(9), 0)));
        p.setItemInHand(InteractionHand.OFF_HAND, whistle(MountRecord.fresh("bay")));
        T.check(Mounts.fuse(p) == Mounts.FuseResult.MAX_STAR, "★3 を超えた");
        p.getInventory().clearContent();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void mountCoats(GameTestHelper helper) {
        // 珍しい毛色: 合成で出る。名前の重なりが無い
        T.check(MountRules.SPECIAL_COATS.size() > 90 && MountRules.SPECIAL_COATS.stream().distinct().count() == MountRules.SPECIAL_COATS.size()
                && MountRules.SPECIAL_COATS.stream().noneMatch(MountRules.COATS::contains) && MountRules.knownCoat("galaxy"), "珍しい毛色");
        ServerPlayer p = T.fakePlayer(helper, "mount_coat");
        p.getInventory().clearContent();
        // 合成の子の毛色は親のどちらか。珍しい毛色は合成では出ない(カジノの景品だけ: 依頼者の決定 2026-11-21)。親が珍しい毛色なら受け継ぐことはある
        boolean inherited = false;
        for (int k = 0; k < 150; k++) {
            p.setItemInHand(InteractionHand.MAIN_HAND, whistle(MountRecord.fresh("bay").withPoints(MountRules.need(8), 0)));
            p.setItemInHand(InteractionHand.OFF_HAND, whistle(MountRecord.fresh(k % 2 == 0 ? "white" : "galaxy")));
            Mounts.fuse(p, 0.99);
            String c = Mounts.record(p.getMainHandItem()).coat();
            T.check(c.equals("bay") || c.equals(k % 2 == 0 ? "white" : "galaxy"), "合成の毛色が親と違う: " + c);
            inherited |= c.equals("galaxy");
        }
        T.check(inherited, "親の珍しい毛色を受け継がない");
        p.getInventory().clearContent();
        // 跳ぶ動きの段
        T.check(MountRules.jumpStage(1) == 1 && MountRules.jumpStage(7) == 2 && MountRules.jumpStage(30) == 5, "跳ぶ動きの段");
        helper.succeed();
    }

    /** トビンの頼み「逃げた馬」: 受けて北の草原へ行くと馬が居てついてくる。貸し馬屋まで連れ帰ると依頼が終わる(メインでないのでその場で)。終えるまで笛は会話から買えない。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mountRunawayQuest(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "runaway");
        com.mmmo.playerclass.Progression.setLevel(p, 99);   // 依頼の最低レベルを外す(話の流れを見るテスト。2026-11-17)
        p.setData(ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW);
        T.check(!com.mmmo.world.WorldShape.blockAt(com.mmmo.mount.RunawayHorse.SPOT_X, com.mmmo.world.WorldShape.height(com.mmmo.mount.RunawayHorse.SPOT_X, com.mmmo.mount.RunawayHorse.SPOT_Z),
                com.mmmo.mount.RunawayHorse.SPOT_Z).liquid(), "逃げた馬の居る所が水");
        com.mmmo.npc.Dialogue dlg = com.mmmo.npc.Dialogues.LOADER.get(Mmmo.id("tobin"));
        T.check(dlg != null && dlg.entries().get(0).node().equals("stable") && dlg.entries().get(0).when().contains("quest_done:" + com.mmmo.mount.RunawayHorse.QUEST), "笛の店は依頼の後");
        T.check(com.mmmo.quest.QuestRunner.accept(p, com.mmmo.mount.RunawayHorse.QUEST), "依頼を受けられない");
        p.setPos(com.mmmo.mount.RunawayHorse.SPOT_X + 60, 80, com.mmmo.mount.RunawayHorse.SPOT_Z);
        com.mmmo.mount.RunawayHorse.step(p);
        T.check(com.mmmo.mount.RunawayHorse.follower(p) == null, "遠くで馬が出た");
        p.setPos(com.mmmo.mount.RunawayHorse.SPOT_X + 5, 80, com.mmmo.mount.RunawayHorse.SPOT_Z);
        com.mmmo.mount.RunawayHorse.step(p);
        MountEntity m = com.mmmo.mount.RunawayHorse.follower(p);
        T.check(m != null && p.getUUID().equals(m.leader()) && m.getOwnerUUID() == null, "逃げた馬が出ない");
        T.check(Mounts.interact(p, m, ItemStack.EMPTY) && !m.hasPassenger(p), "逃げた馬に乗れた");
        T.check(!m.isImmobile() && !m.shouldBeSaved(), "逃げた馬が立ち止まる・保存される");
        // 離れすぎたら人のそばへ移る(引っかかっても置いていかない)
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1));
        m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5 + com.mmmo.mount.RunawayHorse.CATCH_UP + 3);
        // 人の周りに床を敷く(テストの置き場所の外は地形が違い、移せる所が無いことがある)。後で戻す
        var lv = helper.getLevel();
        var feet = p.blockPosition();
        java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> undo = new java.util.HashMap<>();
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -1; dy <= 3; dy++) {
            BlockPos q = feet.offset(dx, dy, dz);
            undo.put(q, lv.getBlockState(q));
            lv.setBlock(q, dy == -1 ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        com.mmmo.mount.RunawayHorse.step(p);
        double dist = p.distanceTo(m);
        undo.forEach((q, st) -> lv.setBlock(q, st, 2));
        T.check(com.mmmo.mount.RunawayHorse.follower(p) == m && dist <= 6, "離れた馬がそばへ来ない: " + dist);
        m.setPos(com.mmmo.mount.RunawayHorse.HOME_X, 80, com.mmmo.mount.RunawayHorse.HOME_Z);
        p.setPos(com.mmmo.mount.RunawayHorse.HOME_X + 2, 80, com.mmmo.mount.RunawayHorse.HOME_Z);
        com.mmmo.mount.RunawayHorse.step(p);
        var e = com.mmmo.quest.QuestRunner.log(p).quests().get(com.mmmo.mount.RunawayHorse.QUEST);
        T.check(e != null && e.state() == com.mmmo.quest.QuestLog.DONE && !m.isAlive(), "連れ帰っても依頼が終わらない: " + e);
        p.setData(ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void mountMoveRules(GameTestHelper helper) {
        // レベルの区切りと★の上限
        T.check(MountRules.levelOf(0, 1) == 1 && MountRules.levelOf(MountRules.need(2) - 1, 1) == 1 && MountRules.levelOf(MountRules.need(2), 1) == 2
                && MountRules.levelOf(999999, 1) == 10 && MountRules.levelOf(999999, 2) == 20 && MountRules.levelOf(999999, 3) == MountRules.MAX_LEVEL, "レベルの区切り");
        T.check(MountRules.speed(1) < MountRules.speed(30) && MountRules.accel(1) < MountRules.accel(30) && MountRules.staminaMax(1) < MountRules.staminaMax(30), "レベルで伸びない");
        T.check(MountRules.fusedStar(1, 1) == 2 && MountRules.fusedStar(2, 1) == 3 && MountRules.fusedStar(3, 3) == 3 && MountRules.canFuse(7, 1) && !MountRules.canFuse(6, 6), "合成の決まり");
        // 加速: 前へ進むと 1 へ近づき、放すと下がる。レベルが高いほど速く
        T.check(MountRules.ramp(0, 30, true) > MountRules.ramp(0, 1, true) && MountRules.ramp(1, 1, true) == 1 && MountRules.ramp(0.1, 1, false) == 0, "加速");
        T.check(MountRules.rampFactor(0) == MountRules.START_SPEED && MountRules.rampFactor(1) == 1, "加速の倍率");
        // ダッシュ: 攻撃ボタンを押して前へ進み、疲れておらず、スタミナが残っている時だけ
        T.check(MountRules.dashes(true, 1, false, 1) && !MountRules.dashes(false, 1, false, 99) && !MountRules.dashes(true, 0, false, 99)
                && !MountRules.dashes(true, 1, true, 99) && !MountRules.dashes(true, 1, false, 0), "ダッシュの決まり");
        // スタミナ: 普通に走っても減らず(戻る)、ダッシュで 1.5 減り、0 で止まる
        T.check(MountRules.staminaStep(10, 100, false) == 10 + MountRules.REGEN && MountRules.staminaStep(10, 100, true) == 10 - MountRules.DASH_DRAIN
                && MountRules.staminaStep(0, 100, true) == 0, "スタミナの増減");
        // 叩かれたら落ちる(相手の居ない傷・自分の傷では落ちない)
        ServerPlayer p = T.fakePlayer(helper, "mount_hit");
        var foe = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
        T.check(Mounts.shouldThrow(p, foe, 2F) && !Mounts.shouldThrow(p, null, 5F) && !Mounts.shouldThrow(p, p, 5F) && !Mounts.shouldThrow(p, foe, 0F), "落ちる傷の判じ");
        foe.discard();
        T.check(ModEntityTypes.MOUNT_HORSE.get().getHeight() > 1.5F, "馬の大きさ");
        helper.succeed();
    }
}
