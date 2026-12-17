package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearGen;
import com.mmmo.ui.RevealTimeline;
import java.util.List;
import java.util.Random;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 依頼者の指示 2026-11-24(UI 理論書): 鑑定の演出の作り直し(時間割・昇格)、持ち物の枠のレア度の色。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TweakGameTests1124c {

    /** 昇格: 段は下から順に上がり本当の段で止まる(下がらない・越えない)。レアは昇格しない。上の段ほど抽選で下から始まることがある。時間割は順に進み、飛ばすと破裂へ・破裂の後は閉じる。 */
    @GameTest(template = "empty")
    public static void identifyRevealTimeline(GameTestHelper helper) {
        Random rnd = new Random(42);
        for (GearRarity r : List.of(GearRarity.RARE, GearRarity.EPIC, GearRarity.LEGEND, GearRarity.MYTHIC)) {
            boolean promoted = false;
            for (int i = 0; i < 200; i++) {
                List<GearRarity> s = RevealTimeline.steps(r, rnd);
                T.check(!s.isEmpty() && s.get(s.size() - 1) == r, r + " の最後が本当の段でない: " + s);
                T.check(s.get(0).ordinal() >= GearRarity.RARE.ordinal(), r + " がレアより下から始まる: " + s);
                for (int k = 1; k < s.size(); k++) T.check(s.get(k).ordinal() == s.get(k - 1).ordinal() + 1, "段が 1 つずつ上がらない: " + s);
                if (s.size() > 1) promoted = true;
            }
            T.check(promoted == (r != GearRarity.RARE), r + " の昇格の有無");
        }
        for (int grade = 1; grade <= 3; grade++) {
            float burst = RevealTimeline.burstAt(grade);
            T.check(RevealTimeline.FLY < burst && burst < RevealTimeline.end(grade), "時間割の順");
            T.check(RevealTimeline.cracks(grade, RevealTimeline.FLY) == 0 && RevealTimeline.cracks(grade, burst - 0.01F) == RevealTimeline.CRACKS, "ひびの数");
            int n = 3;
            T.check(RevealTimeline.step(grade, n, 0.1F) == -1, "飛んでくる間は無色");
            T.check(RevealTimeline.step(grade, n, RevealTimeline.FLY + RevealTimeline.charge(grade) - 0.01F) == n - 1, "溜めの終わりまでに本当の段へ届かない");
            int last = -1;
            for (float t = 0F; t < burst; t += 0.05F) {
                int k = RevealTimeline.step(grade, n, t);
                T.check(k >= last, "段が下がった");
                last = k;
            }
            T.check(RevealTimeline.skip(grade, 0.3F) < burst && RevealTimeline.skip(grade, 0.3F) > burst - 0.1F, "飛ばすと破裂の直前へ");
            T.check(RevealTimeline.skip(grade, burst + 0.5F) >= RevealTimeline.end(grade) - RevealTimeline.FADE, "破裂の後に飛ばすと閉じる");
        }
        T.check(RevealTimeline.charge(3) > RevealTimeline.charge(2) && RevealTimeline.charge(2) > RevealTimeline.charge(1), "強いほど長く溜める");
        helper.succeed();
    }

    /** 持ち物の枠の背景: 鑑定済みの装備だけレア度の色(半透明)。未鑑定・装備でない物は塗らない。 */
    @GameTest(template = "empty")
    public static void slotTintByRarity(GameTestHelper helper) {
        net.minecraft.util.RandomSource rnd = net.minecraft.util.RandomSource.create(7);
        for (GearRarity r : GearRarity.values()) {
            ItemStack s = r == GearRarity.NORMAL ? GearGen.plain(ModItems.SWORD.get(), 10) : GearGen.create(Baseline.data(), ModItems.SWORD.get(), 10, r, rnd);
            int c = Gear.slotTint(s);
            if (r == GearRarity.NORMAL) {
                T.check(c == 0, "ノーマルが塗られた");   // 2026-11-24 その 2
                continue;
            }
            T.check(c == (Gear.SLOT_TINT_ALPHA << 24 | Gear.color(r) & 0xFFFFFF), r + " の色: " + Integer.toHexString(c));
            T.check((c >>> 24) < 0xFF, "半透明でない");
            if (r != GearRarity.NORMAL) T.check(Gear.slotTint(Gear.markUnidentified(s.copy())) == 0, r + " の未鑑定が塗られた");   // ノーマルは未鑑定にならない
        }
        T.check(Gear.slotTint(new ItemStack(Items.BREAD)) == 0 && Gear.slotTint(ItemStack.EMPTY) == 0, "装備でない物が塗られた");
        helper.succeed();
    }

    /** 確認用のコマンド: 場所に関係なく未鑑定の装備を n 個、持ち物へ(ノーマルは出ない。レベルは自分)。 */
    @GameTest(template = "empty")
    public static void randomGearCommand(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "randomgear");
        p.getInventory().clearContent();
        try {
            T.check(com.mmmo.core.ModCommands.randomGear(p.createCommandSourceStack(), 20) == 20, "数が違う");
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new net.minecraft.gametest.framework.GameTestAssertException(e.getMessage());
        }
        int n = 0;
        int level = com.mmmo.playerclass.Progression.get(p).level();
        for (ItemStack s : p.getInventory().items) {
            if (s.isEmpty()) continue;
            n++;
            T.check(Gear.isGear(s) && Gear.unidentified(s) && Gear.data(s).rarity() != GearRarity.NORMAL, "未鑑定の装備でない: " + s);
            T.check(Gear.data(s).level() == level, "レベルが自分と違う: " + Gear.data(s).level());
        }
        T.check(n == 20, "持ち物に入った数: " + n);
        helper.succeed();
    }

    /** 転職の巻物: 基本クラスが変わり上級職が外れる、レベル -5(Lv1 まで)、振った点は戻る、覚えたスキルは残る、巻物が 1 枚減る。巻物が無い・同じクラスは変わらない。 */
    @GameTest(template = "empty")
    public static void classScrollChangesClass(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "classscroll");
        p.getInventory().clearContent();
        com.mmmo.playerclass.Progression.set(p, com.mmmo.playerclass.PlayerRpg.NEW);
        com.mmmo.playerclass.Progression.assignClass(p, com.mmmo.playerclass.ClassDefs.KNIGHT);
        com.mmmo.playerclass.Progression.setLevel(p, 32);
        p.setData(com.mmmo.core.registry.ModAttachments.PLAYER_RPG, com.mmmo.playerclass.Progression.get(p).withJob("dual_blade").withLearned("heal"));
        com.mmmo.playerclass.Progression.allocate(p, com.mmmo.playerclass.Stat.STRENGTH, 3);
        T.check(com.mmmo.playerclass.Progression.get(p).spent() == 3, "振れない");
        T.check(com.mmmo.playerclass.ClassScroll.change(p, com.mmmo.playerclass.ClassDefs.MAGE) == com.mmmo.playerclass.ClassScroll.Result.NO_SCROLL, "巻物なしで変わった");
        p.getInventory().add(new ItemStack(ModItems.CLASS_SCROLL.get(), 2));
        T.check(com.mmmo.playerclass.ClassScroll.change(p, com.mmmo.playerclass.ClassDefs.KNIGHT) == com.mmmo.playerclass.ClassScroll.Result.SAME, "同じクラスへ変わった");
        T.check(com.mmmo.playerclass.ClassScroll.change(p, com.mmmo.playerclass.ClassDefs.MAGE) == com.mmmo.playerclass.ClassScroll.Result.OK, "変わらない");
        com.mmmo.playerclass.PlayerRpg r = com.mmmo.playerclass.Progression.get(p);
        T.check(r.classId().equals(com.mmmo.playerclass.ClassDefs.MAGE) && r.job().isEmpty(), "クラス・上級職: " + r.classId() + " " + r.job());
        T.check(r.level() == 32 - com.mmmo.playerclass.ClassScroll.LEVEL_DOWN, "レベル: " + r.level());
        T.check(r.spent() == 0, "振った点が戻らない");
        var board = com.mmmo.skillboard.SkillBoard.log(p);   // スキルボードは新しいクラスの出発点だけ(2026-12-08)
        T.check(board.taken().equals(java.util.List.of(com.mmmo.skillboard.SkillBoard.board().start(com.mmmo.playerclass.ClassDefs.MAGE).id())) && board.points() == 0, "転職の後の盤: " + board.taken());
        T.check(r.learned().contains("heal"), "覚えたスキルが消えた");
        int left = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(ModItems.CLASS_SCROLL.get())) left += s.getCount();
        T.check(left == 1, "巻物の数: " + left);
        T.check(com.mmmo.playerclass.ClassScroll.levelAfter(3) == 1 && com.mmmo.playerclass.ClassScroll.DROP_CHANCE == 0.01, "下限と確率");
        // 召喚士だけのスキルは、ほかのクラスへ変わると枠から外れる(覚えた記録は残る。2026-11-25)
        com.mmmo.playerclass.Progression.assignClass(p, "summoner");
        p.setData(com.mmmo.core.registry.ModAttachments.PLAYER_RPG, com.mmmo.playerclass.Progression.get(p).withLearned("summon_blade"));
        T.check(com.mmmo.playerclass.Progression.get(p).equipped().contains("summon_blade"), "召喚の剣が枠に入らない");
        T.check(com.mmmo.playerclass.ClassScroll.change(p, com.mmmo.playerclass.ClassDefs.KNIGHT) == com.mmmo.playerclass.ClassScroll.Result.OK, "召喚士から変わらない");
        r = com.mmmo.playerclass.Progression.get(p);
        T.check(!r.equipped().contains("summon_blade") && r.learned().contains("summon_blade"), "召喚の剣: " + r.equipped() + " / " + r.learned());
        helper.succeed();
    }

    /** 持ち物の並べ替え: 27 枚だけ(ホットバーはそのまま)、種類 → レア度 → レベルの順、重ねられる物はまとめる。 */
    @GameTest(template = "empty")
    public static void inventorySortOrder(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "invsort");
        p.getInventory().clearContent();
        net.minecraft.util.RandomSource rnd = net.minecraft.util.RandomSource.create(3);
        ItemStack hot = new ItemStack(Items.TORCH, 5);
        p.getInventory().items.set(0, hot);
        ItemStack ring = GearGen.create(Baseline.data(), ModItems.RING.get(), 20, GearRarity.EPIC, rnd);
        ItemStack swordLow = GearGen.create(Baseline.data(), ModItems.SWORD.get(), 10, GearRarity.RARE, rnd);
        ItemStack swordHigh = GearGen.create(Baseline.data(), ModItems.SWORD.get(), 30, GearRarity.RARE, rnd);
        ItemStack swordLegend = GearGen.create(Baseline.data(), ModItems.SWORD.get(), 5, GearRarity.LEGEND, rnd);
        ItemStack helm = GearGen.create(Baseline.data(), ModItems.HELM.get(), 20, GearRarity.UNCOMMON, rnd);
        ItemStack unknown = Gear.markUnidentified(GearGen.create(Baseline.data(), ModItems.SWORD.get(), 20, GearRarity.MYTHIC, rnd));
        ItemStack[] put = {new ItemStack(Items.BREAD, 10), ring, swordLow, unknown, new ItemStack(Items.BREAD, 20), helm, swordHigh, swordLegend};
        for (int i = 0; i < put.length; i++) p.getInventory().items.set(com.mmmo.loot.InventorySort.FIRST + 2 * i, put[i].copy());
        com.mmmo.loot.InventorySort.sort(p);
        var inv = p.getInventory().items;
        T.check(inv.get(0).is(Items.TORCH) && inv.get(0).getCount() == 5, "ホットバーが動いた");
        int f = com.mmmo.loot.InventorySort.FIRST;
        T.check(ItemStack.isSameItemSameComponents(inv.get(f), swordLegend), "1 番目は一番レア度の高い武器");
        T.check(ItemStack.isSameItemSameComponents(inv.get(f + 1), swordHigh) && ItemStack.isSameItemSameComponents(inv.get(f + 2), swordLow), "同じレア度はレベルの高い順");
        T.check(ItemStack.isSameItemSameComponents(inv.get(f + 3), helm), "武器の次は防具");
        T.check(ItemStack.isSameItemSameComponents(inv.get(f + 4), ring), "防具の次は装飾品");
        T.check(Gear.unidentified(inv.get(f + 5)), "装飾品の次は未鑑定");
        T.check(inv.get(f + 6).is(Items.BREAD) && inv.get(f + 6).getCount() == 30, "まとめられていない: " + inv.get(f + 6));
        for (int i = f + 7; i < com.mmmo.loot.InventorySort.END; i++) T.check(inv.get(i).isEmpty(), "後ろが空でない: " + i);
        helper.succeed();
    }

    /** 攻城戦の人数差の是正: 少ない側の残機・攻守・旗の速さ(多い側と同じ人数なら変わらない。上限あり)。 */
    @GameTest(template = "empty")
    public static void siegeHeadcountBalance(GameTestHelper helper) {
        T.check(com.mmmo.world.Sieges.livesFor(3, 3) == com.mmmo.world.Sieges.LIVES && com.mmmo.world.Sieges.livesFor(3, 1) == com.mmmo.world.Sieges.LIVES, "多い側・同数の残機");
        T.check(com.mmmo.world.Sieges.livesFor(2, 3) == 3 && com.mmmo.world.Sieges.livesFor(1, 3) == 6 && com.mmmo.world.Sieges.livesFor(1, 10) == 6, "少ない側の残機: " + com.mmmo.world.Sieges.livesFor(2, 3));
        T.near(com.mmmo.world.Sieges.powerFor(2, 2), 1.0, 1e-9, "同数の攻守");
        T.near(com.mmmo.world.Sieges.powerFor(2, 3), 1.125, 1e-9, "1.5 倍の人数差の攻守");
        T.near(com.mmmo.world.Sieges.powerFor(1, 9), com.mmmo.world.Sieges.DMG_CAP, 1e-9, "攻守の上限");
        T.near(com.mmmo.world.Sieges.powerFor(3, 1), 1.0, 1e-9, "多い側は強くならない");
        T.near(com.mmmo.world.Sieges.holdSpeed(1, 3), com.mmmo.world.Sieges.HOLD_CAP, 1e-9, "攻める側が少ないと速い");
        T.near(com.mmmo.world.Sieges.holdSpeed(3, 1), 1 / com.mmmo.world.Sieges.HOLD_CAP, 1e-9, "守る側が少ないと遅い");
        T.near(com.mmmo.world.Sieges.holdSpeed(2, 2), 1.0, 1e-9, "同数の旗");
        T.check(com.mmmo.world.Sieges.nextHold(0, true, false, 40, 20) == 40 && com.mmmo.world.Sieges.nextHold(40, false, false, 40, 20) == 20, "旗の進む量と戻る量");
        helper.succeed();
    }

    /** パーティ募集の掲示板: 掲げる(リーダーか組んでいない人)・押すとすぐ組に入る・リーダーでない人は掲げられない・取り下げ。 */
    @GameTest(template = "empty")
    public static void recruitBoardJoin(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer a = T.fakePlayer(helper, "rc_owner"), b = T.fakePlayer(helper, "rc_joiner"), c = T.fakePlayer(helper, "rc_third");
        for (var p : List.of(a, b, c)) {
            com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);
            com.mmmo.party.Parties.BOOK.leave(p.getUUID());
        }
        com.mmmo.party.Recruits.clear();
        long now = helper.getLevel().getGameTime();
        try {
            T.check(com.mmmo.party.Recruits.post(a, "raid", "nope", now) == com.mmmo.party.Recruits.Result.BAD_PLACE, "無い場所で掲げられた");
            String raid = com.mmmo.world.Raids.SITES.get(0).id;
            T.check(com.mmmo.party.Recruits.post(a, "raid", raid, now) == com.mmmo.party.Recruits.Result.OK, "掲げられない");
            T.check(com.mmmo.party.Recruits.list(helper.getLevel().getServer(), now).size() == 1, "一覧に無い");
            T.check(com.mmmo.party.Recruits.join(a, a.getUUID(), now) == com.mmmo.party.Recruits.Result.SELF, "自分の募集に入れた");
            T.check(com.mmmo.party.Recruits.join(b, a.getUUID(), now) == com.mmmo.party.Recruits.Result.OK, "入れない");
            T.check(com.mmmo.party.Parties.BOOK.same(a.getUUID(), b.getUUID()), "組になっていない");
            T.check(com.mmmo.party.Recruits.post(b, "free", "", now) == com.mmmo.party.Recruits.Result.NOT_LEADER, "リーダーでない人が掲げられた");
            T.check(com.mmmo.party.Recruits.list(helper.getLevel().getServer(), now).get(0).size() == 2, "人数が増えない");
            T.check(com.mmmo.party.Recruits.cancel(a) == com.mmmo.party.Recruits.Result.OK && com.mmmo.party.Recruits.join(c, a.getUUID(), now) == com.mmmo.party.Recruits.Result.GONE, "取り下げた後に入れた");
        } finally {
            for (var p : List.of(a, b, c)) {
                com.mmmo.party.Parties.BOOK.leave(p.getUUID());
                com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
            }
            com.mmmo.party.Recruits.clear();
        }
        helper.succeed();
    }
}
