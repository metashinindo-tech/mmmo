package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillOwners;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 依頼者の指示 2026-11-25「1-3と4567に取り掛かって」。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TweakGameTests1125 {

    /** 双剣士だけが読める本(払い返し・旋昇): 双剣士でない騎士は覚えられず、双剣士は覚えられる。グラシエの町の雑貨の全部で売る。 */
    @GameTest(template = "empty")
    public static void dualBladeBooks(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "dualbook");
        for (String id : new String[]{"dual_rise"}) {   // 払い返しは 3 つ目の固有スキルに戻した(2026-11-27)
            Progression.set(p, com.mmmo.playerclass.PlayerRpg.NEW);
            Progression.assignClass(p, ClassDefs.KNIGHT);
            Progression.setLevel(p, 34);
            T.check(Progression.learn(p, id) == Progression.Learn.JOB_ONLY, "騎士が覚えた: " + id);
            p.setData(com.mmmo.core.registry.ModAttachments.PLAYER_RPG, Progression.get(p).withJob("dual_blade"));
            T.check(Progression.learn(p, id) == Progression.Learn.OK, "双剣士が覚えられない: " + id);
            T.check(SkillOwners.allowedJob("dual_blade", id) && !SkillOwners.allowedJob("", id), "使える人: " + id);
        }
        int towns = 0;
        for (var e : com.mmmo.economy.Shops.LOADER.all().entrySet()) {
            if (!e.getKey().getPath().startsWith("glacie_general__")) continue;
            towns++;
            java.util.Set<String> books = new java.util.HashSet<>();
            for (var it : e.getValue().items()) if (!it.skill().isEmpty()) books.add(it.skill());
            T.check(!books.contains("dual_parry") && books.contains("dual_rise"), "書の並び: " + e.getKey());
        }
        T.check(towns > 0, "グラシエの町の雑貨が無い");
        helper.succeed();
    }

    /** Lv10 の段差を段階的に: 敵の体力は Lv11 1.1 → Lv15 1.5、必要経験値は Lv10 1.2 → Lv14 2.0。最終の値は前と同じ。 */
    @GameTest(template = "empty")
    public static void outsideRampsGradually(GameTestHelper helper) {
        double[] hp = {1.0, 1.1, 1.2, 1.3, 1.4, 1.5, 1.5};   // Lv10〜16
        for (int i = 0; i < hp.length; i++) T.near(com.mmmo.core.balance.Baseline.outsideHp(10 + i), hp[i], 1e-9, "体力 Lv" + (10 + i));
        double[] exp = {1.0, 1.2, 1.4, 1.6, 1.8, 2.0, 2.0};   // Lv9〜15
        for (int i = 0; i < exp.length; i++) T.near(com.mmmo.core.balance.Baseline.outsideExp(9 + i), exp[i], 1e-9, "経験値 Lv" + (9 + i));
        T.near(com.mmmo.core.balance.Baseline.outsideHp(60), com.mmmo.core.balance.Baseline.OUTSIDE_HP, 1e-9, "体力の最終");
        T.near(com.mmmo.core.balance.Baseline.outsideExp(60), com.mmmo.core.balance.Baseline.OUTSIDE_EXP, 1e-9, "経験値の最終");
        helper.succeed();
    }

    /** 依頼の検索・絞り込み・並べ替え: 群の並びは変えず群の中だけ並べ替える。検索は依頼と人の名前(空白で区切った言葉が全部)。 */
    @GameTest(template = "empty")
    public static void questFilterSortsWithinGroups(GameTestHelper helper) {
        java.util.List<com.mmmo.ui.QuestFilter.Entry> in = java.util.List.of(
                new com.mmmo.ui.QuestFilter.Entry(com.mmmo.ui.QuestFilter.Group.DONE, "d1", "牙の群れ", 0, ""),
                new com.mmmo.ui.QuestFilter.Entry(com.mmmo.ui.QuestFilter.Group.OFFER, "o1", "森の異変", 12, "ガロウ"),
                new com.mmmo.ui.QuestFilter.Entry(com.mmmo.ui.QuestFilter.Group.ACTIVE, "a1", "草原の異変", 0, "ミラ"),
                new com.mmmo.ui.QuestFilter.Entry(com.mmmo.ui.QuestFilter.Group.OFFER, "o2", "荒野の異変", 5, "ガロウ"),
                new com.mmmo.ui.QuestFilter.Entry(com.mmmo.ui.QuestFilter.Group.LOCKED, "l1", "山の異変", 30, "リナ"));
        var all = com.mmmo.ui.QuestFilter.apply(in, "", com.mmmo.ui.QuestFilter.Show.ALL, com.mmmo.ui.QuestFilter.Sort.DEFAULT);
        T.check(all.stream().map(com.mmmo.ui.QuestFilter.Entry::id).toList().equals(java.util.List.of("a1", "o1", "o2", "l1", "d1")), "既定の並び: " + all);
        var lv = com.mmmo.ui.QuestFilter.apply(in, "", com.mmmo.ui.QuestFilter.Show.ALL, com.mmmo.ui.QuestFilter.Sort.LEVEL);
        T.check(lv.stream().map(com.mmmo.ui.QuestFilter.Entry::id).toList().equals(java.util.List.of("a1", "o2", "o1", "l1", "d1")), "レベル順: " + lv);
        var found = com.mmmo.ui.QuestFilter.apply(in, "ガロウ 森", com.mmmo.ui.QuestFilter.Show.ALL, com.mmmo.ui.QuestFilter.Sort.DEFAULT);
        T.check(found.size() == 1 && found.get(0).id().equals("o1"), "人と名前で探す: " + found);
        var offers = com.mmmo.ui.QuestFilter.apply(in, "異変", com.mmmo.ui.QuestFilter.Show.OFFER, com.mmmo.ui.QuestFilter.Sort.NAME);
        T.check(offers.size() == 2 && offers.stream().allMatch(e -> e.group() == com.mmmo.ui.QuestFilter.Group.OFFER), "受けられるだけ: " + offers);
        T.check(com.mmmo.ui.QuestFilter.Show.DONE.next() == com.mmmo.ui.QuestFilter.Show.ALL && com.mmmo.ui.QuestFilter.Sort.NAME.next() == com.mmmo.ui.QuestFilter.Sort.DEFAULT, "切替の一巡");
        helper.succeed();
    }

    /** メニュー「破いた頁」の寸法: どの画面と文字の倍率でも 480×270 単位より狭くならず、札・しおり・紙が重ならず、画面からはみ出さない(2026-12-24)。 */
    @GameTest(template = "empty")
    public static void menuBookFits(GameTestHelper helper) {
        T.near(com.mmmo.ui.MenuBookLayout.pixels(1920, 1080, 1.0), 3, 1e-9, "1080p");
        T.near(com.mmmo.ui.MenuBookLayout.pixels(1920, 1080, 1.25), 3.5, 1e-9, "1080p・1.25");
        T.near(com.mmmo.ui.MenuBookLayout.pixels(1920, 1080, 1.5), 4, 1e-9, "1080p・1.5");
        T.near(com.mmmo.ui.MenuBookLayout.pixels(3840, 2160, 1.0), 6, 1e-9, "4K");
        int[][] screens = {{854, 480}, {1024, 768}, {1280, 720}, {1366, 705}, {1920, 1009}, {1920, 1080}, {2560, 1440}, {3440, 1440}, {3840, 2160}, {700, 900}};
        for (int[] sc : screens) for (double want : new double[] {1.0, 1.25, 1.5}) {
            double px = com.mmmo.ui.MenuBookLayout.pixels(sc[0], sc[1], want);
            int w = (int) Math.ceil(sc[0] / px), h = (int) Math.ceil(sc[1] / px);
            String at = sc[0] + "x" + sc[1] + " ×" + want + " → " + w + "x" + h;
            T.check(w >= com.mmmo.ui.MenuBookLayout.MIN_W && h >= com.mmmo.ui.MenuBookLayout.MIN_H, at + " 狭い");
            var skills = com.mmmo.ui.MenuBookLayout.skills(w, h);
            var values = com.mmmo.ui.MenuBookLayout.values(w, h);
            var slip = com.mmmo.ui.MenuBookLayout.slip(w, h, 9999);
            T.check(!skills.intersects(values), at + " スキルの札と能力値の札");
            for (var r : java.util.List.of(skills, values, slip)) {
                T.check(r.inside(w, h) && r.x() >= com.mmmo.ui.MenuBookLayout.SHEET_RIGHT, at + " 札が紙か画面の外に掛かる: " + r);
                for (int k = 0; k < 5; k++) T.check(!r.intersects(com.mmmo.ui.MenuBookLayout.ribbon(k, w, true)), at + " しおりに掛かる: " + r);
            }
            T.check(com.mmmo.ui.MenuBookLayout.ribbon(4, w, true).x() >= com.mmmo.ui.MenuBookLayout.SHEET_RIGHT, at + " しおりが紙に掛かる");
        }
        helper.succeed();
    }

    /** 依頼の追跡は 1 件だけ: 追っている物を選び、残りはギルドの依頼も入れて数える(2026-12-24)。 */
    @GameTest(template = "empty")
    public static void trackerShowsOne(GameTestHelper helper) {
        var three = java.util.List.of("a", "b", "c");
        T.check(com.mmmo.ui.TrackerPick.of(three, "b", 2).equals(new com.mmmo.ui.TrackerPick(1, false, 4)), "追っている物");
        T.check(com.mmmo.ui.TrackerPick.of(three, "", 0).equals(new com.mmmo.ui.TrackerPick(0, false, 2)), "追う物が無ければ先頭");
        T.check(com.mmmo.ui.TrackerPick.of(java.util.List.of("a"), "a", 0).others() == 0, "1 件だけなら札は無し");
        T.check(com.mmmo.ui.TrackerPick.of(java.util.List.of(), "", 3).equals(new com.mmmo.ui.TrackerPick(-1, true, 2)), "ギルドだけ");
        T.check(com.mmmo.ui.TrackerPick.of(java.util.List.of(), "", 0).equals(new com.mmmo.ui.TrackerPick(-1, false, 0)), "何も無い");
        helper.succeed();
    }

    /** 持ち物の画面: 枠が重ならず、紙の中に収まり、一番小さい画面(320×240)に入る(2026-12-24)。 */
    @GameTest(template = "empty")
    public static void inventoryBookFits(GameTestHelper helper) {
        T.check(com.mmmo.ui.InventoryLayout.W <= 320 && com.mmmo.ui.InventoryLayout.H <= 240 - 8, "画面より大きい");
        var cells = com.mmmo.ui.InventoryLayout.cells(4);
        T.check(cells.size() == 45, "枠の数 " + cells.size());
        var papers = java.util.List.of(com.mmmo.ui.InventoryLayout.LEFT, com.mmmo.ui.InventoryLayout.RIGHT);
        for (int i = 0; i < cells.size(); i++) {
            var c = cells.get(i);
            T.check(papers.stream().anyMatch(p -> c.x() >= p.x() + 4 && c.right() <= p.right() - 5 && c.y() >= p.y() + 4 && c.bottom() <= p.bottom() - 5), "紙の外 " + c);
            T.check(!c.intersects(com.mmmo.ui.InventoryLayout.PRINT), "人の姿に掛かる " + c);
            for (int j = i + 1; j < cells.size(); j++) T.check(!c.intersects(cells.get(j)), "枠が重なる " + c + " " + cells.get(j));
        }
        helper.succeed();
    }

    /** 持ち物の画面の装飾品の枠: 手に持った指輪を着ける・外して持つ・Shift で外す・持ち物から空いた枠へ。合わない物は着けられない(2026-12-24)。 */
    @GameTest(template = "empty")
    public static void accessorySlotClicks(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "accessory");
        var ring = new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.RING.get());
        var places = com.mmmo.loot.AccessorySlots.places(p);
        T.check(places.size() == 4, "装飾品の枠の数 " + places.size());
        var first = places.getFirst();
        p.inventoryMenu.setCarried(ring.copy());
        com.mmmo.loot.AccessorySlots.click(p, new com.mmmo.loot.AccessoryClickPayload("ring", 0, false, -1));
        T.check(com.mmmo.loot.AccessorySlots.get(p, first).is(ring.getItem()) && p.inventoryMenu.getCarried().isEmpty(), "着ける");
        com.mmmo.loot.AccessorySlots.click(p, new com.mmmo.loot.AccessoryClickPayload("ring", 0, false, -1));
        T.check(com.mmmo.loot.AccessorySlots.get(p, first).isEmpty() && p.inventoryMenu.getCarried().is(ring.getItem()), "外して持つ");
        com.mmmo.loot.AccessorySlots.click(p, new com.mmmo.loot.AccessoryClickPayload("necklace", 0, false, -1));
        T.check(p.inventoryMenu.getCarried().is(ring.getItem()), "指輪が首飾りの枠に入った");
        com.mmmo.loot.AccessorySlots.click(p, new com.mmmo.loot.AccessoryClickPayload("ring", 7, false, -1));
        T.check(p.inventoryMenu.getCarried().is(ring.getItem()), "無い枠");
        com.mmmo.loot.AccessorySlots.click(p, new com.mmmo.loot.AccessoryClickPayload("ring", 1, false, -1));
        com.mmmo.loot.AccessorySlots.click(p, new com.mmmo.loot.AccessoryClickPayload("ring", 1, true, -1));
        T.check(p.getInventory().countItem(ring.getItem()) == 1 && com.mmmo.loot.AccessorySlots.get(p, places.get(1)).isEmpty(), "Shift で外す");
        int at = -1;
        for (int i = 9; i <= 44; i++) if (p.inventoryMenu.getSlot(i).getItem().is(ring.getItem())) at = i;
        com.mmmo.loot.AccessorySlots.click(p, new com.mmmo.loot.AccessoryClickPayload("", 0, true, at));
        T.check(p.getInventory().countItem(ring.getItem()) == 0 && com.mmmo.loot.AccessorySlots.get(p, first).is(ring.getItem()), "持ち物から着ける");
        com.mmmo.loot.AccessorySlots.click(p, new com.mmmo.loot.AccessoryClickPayload("", 0, true, 6));
        com.mmmo.loot.AccessorySlots.click(p, new com.mmmo.loot.AccessoryClickPayload("", 0, true, 999));
        helper.succeed();
    }

    /** タイトル画面: どの大きさの画面でも、旗どうし・題の札・下の帯が重ならず、画面の中に収まり、地図が画面を覆う(2026-12-24)。 */
    @GameTest(template = "empty")
    public static void titleFlagsFit(GameTestHelper helper) {
        int[][] screens = {{320, 240}, {341, 256}, {427, 240}, {455, 256}, {480, 270}, {640, 360}, {640, 270}, {860, 360}, {960, 540}, {400, 500}, {1920, 1080}};
        for (int[] sc : screens) {
            String at = sc[0] + "x" + sc[1];
            double[] m = com.mmmo.ui.TitleLayout.map(sc[0], sc[1]);
            T.check(m[0] <= 0.01 && m[1] <= 0.01 && m[0] + m[2] >= sc[0] - 0.01 && m[1] + m[3] >= sc[1] - 0.01, at + " 地図が画面を覆わない");
            var flags = com.mmmo.ui.TitleLayout.Flag.values();
            for (int i = 0; i < flags.length; i++) {
                var r = com.mmmo.ui.TitleLayout.flag(flags[i], sc[0], sc[1]);
                T.check(r.x() >= com.mmmo.ui.TitleLayout.FRAME && r.right() <= sc[0] - com.mmmo.ui.TitleLayout.FRAME && r.bottom() <= sc[1] - com.mmmo.ui.TitleLayout.FOOT, at + " 画面の外 " + flags[i] + r);
                T.check(!r.intersects(com.mmmo.ui.TitleLayout.LOGO), at + " 題の札に掛かる " + flags[i] + r);
                for (int j = i + 1; j < flags.length; j++) {
                    var o = com.mmmo.ui.TitleLayout.flag(flags[j], sc[0], sc[1]);
                    T.check(!r.intersects(o), at + " 旗が重なる " + flags[i] + r + " " + flags[j] + o);
                }
            }
        }
        helper.succeed();
    }

    /** 箱の画面: どの段の数でも、枠が重ならず紙の中に収まり、一番低い画面(240)に入る(2026-12-24)。 */
    @GameTest(template = "empty")
    public static void boxBookFits(GameTestHelper helper) {
        for (int rows = 1; rows <= 6; rows++) {
            var l = new com.mmmo.ui.BoxLayout(rows);
            T.check(l.height() <= 232, rows + " 段で画面より高い " + l.height());
            java.util.List<com.mmmo.ui.UiLayout.Rect> cells = new java.util.ArrayList<>();
            for (int i = 0; i < rows * 9 + 36; i++) {
                int[] at = l.slot(i);
                var c = new com.mmmo.ui.UiLayout.Rect(at[0] - 1, at[1] - 1, 18, 18);
                var p = i < rows * 9 ? l.box() : l.bag();
                T.check(c.x() >= p.x() + 4 && c.right() <= p.right() - 5 && c.y() >= p.y() + 8 && c.bottom() <= p.bottom() - 5, rows + " 段の枠 " + i + " が紙の外 " + c);
                for (var o : cells) T.check(!c.intersects(o), rows + " 段の枠 " + i + " が重なる");
                cells.add(c);
            }
            T.check(!l.note().intersects(l.bag()) && !l.box().intersects(l.bag()), "紙が重なる");
        }
        helper.succeed();
    }

    /** 箱の「まとめて入れる」: 中に同じ物がある持ち物だけが移り、手元の 9 枚と中に無い物は動かない。箱でない画面では何もしない(2026-12-24)。 */
    @GameTest(template = "empty")
    public static void boxStackMovesSame(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "box");
        var apple = net.minecraft.world.item.Items.APPLE;
        var bone = net.minecraft.world.item.Items.BONE;
        var box = new net.minecraft.world.SimpleContainer(27);
        box.setItem(0, new net.minecraft.world.item.ItemStack(apple, 60));
        p.getInventory().items.set(10, new net.minecraft.world.item.ItemStack(apple, 10));
        p.getInventory().items.set(11, new net.minecraft.world.item.ItemStack(bone, 5));
        p.getInventory().items.set(2, new net.minecraft.world.item.ItemStack(apple, 3));
        T.check(com.mmmo.loot.BoxStack.stack(p) == 0, "箱を開いていないのに動いた");
        p.containerMenu = net.minecraft.world.inventory.ChestMenu.threeRows(1, p.getInventory(), box);
        T.check(com.mmmo.loot.BoxStack.isBox(p.containerMenu) && !com.mmmo.loot.BoxStack.isBox(p.inventoryMenu), "箱の見分け");
        T.check(com.mmmo.loot.BoxStack.stack(p) == 1, "動いた枠の数");
        T.check(box.countItem(apple) == 70 && box.countItem(bone) == 0, "箱の中 " + box.countItem(apple));
        T.check(p.getInventory().items.get(10).isEmpty() && p.getInventory().items.get(11).getCount() == 5 && p.getInventory().items.get(2).getCount() == 3, "持ち物");
        p.containerMenu = p.inventoryMenu;
        helper.succeed();
    }

    /** 死んだ時の知らせ: 復活の場所の種類と、場所の名前の鍵(2026-12-24)。 */
    @GameTest(template = "empty")
    public static void deathInfoPlace(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "deathinfo");
        var none = com.mmmo.playerclass.DeathInfoPayload.of(p, 5, 1);
        T.check(none.where() == com.mmmo.playerclass.DeathInfoPayload.UNKNOWN && none.place().isEmpty() && none.vel() == 5 && none.dropped() == 1, "場所の無い時");
        var town = com.mmmo.playerclass.DeathPenalty.respawnPoint(0, 0, id -> false);
        p.setRespawnPosition(com.mmmo.world.ModDimensions.WORLD, com.mmmo.playerclass.DeathPenalty.standPos(town), 0F, true, false);
        var at = com.mmmo.playerclass.DeathInfoPayload.of(p, 0, 0);
        T.check(at.where() == com.mmmo.playerclass.DeathInfoPayload.TOWN && at.place().equals("site.mmmo." + com.mmmo.world.WorldLayout.TOWN.id()), "最初の町 " + at);
        helper.succeed();
    }

    /** 読み込み中の手引き: 番号が 0 から続き、キーを書く手引き(1・2)だけに %s がある(2026-12-24)。 */
    @GameTest(template = "empty")
    public static void loadingTipsAreWhole(GameTestHelper helper) {
        try (var in = com.mmmo.Mmmo.class.getResourceAsStream("/assets/mmmo/lang/ja_jp.json")) {
            var lang = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            long all = lang.keySet().stream().filter(x -> x.startsWith("mmmo.tip.")).count();
            T.check(all >= 10, "手引きが少ない " + all);
            for (int i = 0; i < all; i++) {
                T.check(lang.has("mmmo.tip." + i), "手引きの番号が抜けている " + i);
                T.check(lang.get("mmmo.tip." + i).getAsString().contains("%s") == (i == 1 || i == 2), "手引き " + i + " のキー");
            }
        } catch (java.io.IOException ex) {
            throw new IllegalStateException(ex);
        }
        helper.succeed();
    }

    /** 店の画面: どの大きさでも、札・説明・店の名前が重ならず、画面からはみ出さない(2026-12-24)。 */
    @GameTest(template = "empty")
    public static void shopGridFits(GameTestHelper helper) {
        for (int[] sc : new int[][] {{320, 240}, {427, 240}, {480, 270}, {640, 360}, {853, 480}, {960, 540}, {1720, 720}}) {
            var g = com.mmmo.ui.UiLayout.shop(sc[0], sc[1]);
            String at = sc[0] + "x" + sc[1] + " " + g;
            T.check(g.body().inside(sc[0], sc[1]) && g.info().inside(sc[0], sc[1]), at + " はみ出し");
            T.check(!g.body().intersects(g.info()), at + " 札と説明が重なる");
            T.check(g.body().x() >= com.mmmo.ui.UiLayout.SHOP_EDGE + com.mmmo.ui.UiLayout.SHOP_NAME_W, at + " 店の名前に掛かる");
            var last = g.card(g.cols() * g.rows() - 1);
            T.check(last.right() == g.body().right() && last.bottom() == g.body().bottom(), at + " 札の並び");
        }
        T.check(com.mmmo.ui.UiLayout.shop(427, 240).cols() == 3 && com.mmmo.ui.UiLayout.shop(427, 240).rows() == 2, "720p で 3 列 2 段");
        helper.succeed();
    }

    /** 称号: 数えが届くと手に入る・状態で取る物は見る時に手に入る・手に入れた物だけ頭上に選べる・全部に名前と取り方の文がある。 */
    @GameTest(template = "empty")
    public static void titlesEarnAndSelect(GameTestHelper helper) throws Exception {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "titles");
        p.setData(com.mmmo.core.registry.ModAttachments.TITLES, com.mmmo.title.TitleLog.NEW);
        com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.KILL, 99);
        T.check(!com.mmmo.title.Titles.log(p).has("novice_hunter"), "99 体で手に入った");
        com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.KILL, 1);
        T.check(com.mmmo.title.Titles.log(p).has("novice_hunter") && !com.mmmo.title.Titles.log(p).has("thousand_cuts"), "100 体: " + com.mmmo.title.Titles.log(p).earned());
        T.check(!com.mmmo.title.Titles.select(p, "summit"), "持っていない称号を選べた");
        T.check(com.mmmo.title.Titles.select(p, "novice_hunter") && com.mmmo.title.Titles.log(p).selected().equals("novice_hunter"), "選べない");
        T.check(com.mmmo.title.Titles.select(p, "") && com.mmmo.title.Titles.log(p).selected().isEmpty(), "外せない");
        Progression.set(p, com.mmmo.playerclass.PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Progression.setLevel(p, 30);
        com.mmmo.title.Titles.checkStates(p);
        T.check(com.mmmo.title.Titles.log(p).has("full_fledged") && !com.mmmo.title.Titles.log(p).has("summit"), "レベル 30: " + com.mmmo.title.Titles.log(p).earned());
        // 記録の形(保存して読み戻す)
        var enc = com.mmmo.title.TitleLog.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, com.mmmo.title.Titles.log(p)).getOrThrow();
        var back = com.mmmo.title.TitleLog.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, enc).getOrThrow();
        T.check(back.equals(com.mmmo.title.Titles.log(p)), "保存の読み戻しが違う");
        java.util.Map<String, String> lang;
        try (java.io.InputStream in = Mmmo.class.getResourceAsStream("/assets/mmmo/lang/ja_jp.json")) {
            lang = new com.google.gson.Gson().fromJson(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8),
                    new com.google.gson.reflect.TypeToken<java.util.Map<String, String>>() {}.getType());
        }
        for (String id : com.mmmo.title.Titles.ALL.keySet())
            T.check(lang.containsKey(com.mmmo.title.Titles.nameKey(id)) && lang.containsKey(com.mmmo.title.Titles.nameKey(id) + ".desc"), "文が無い: " + id);
        T.check(com.mmmo.title.Titles.ALL.size() >= 30, "称号の数: " + com.mmmo.title.Titles.ALL.size());
        helper.succeed();
    }

    /** 砦の防衛戦: 波の大きさと報酬の式、道しるべ(門の外から地下の旗へ)、始められる条件(クラン・持ち主・砦のそば・最中は不可)。 */
    @GameTest(template = "empty")
    public static void fortDefenseRules(GameTestHelper helper) {
        T.check(com.mmmo.world.FortDefense.waveSize(1, 1) == 6 && com.mmmo.world.FortDefense.waveSize(10, 1) == 24, "1 人の波の数");
        T.check(com.mmmo.world.FortDefense.waveSize(1, 3) == 12 && com.mmmo.world.FortDefense.waveSize(1, 99) == com.mmmo.world.FortDefense.waveSize(1, com.mmmo.world.FortDefense.PARTY_CAP), "人数の倍率");
        T.check(com.mmmo.world.FortDefense.clanExp(10, true) == 150 && com.mmmo.world.FortDefense.clanExp(3, false) == 30, "クランの経験値");
        com.mmmo.world.WorldLayout.Fort f = com.mmmo.world.WorldLayout.FORTS.get(1);
        var path = com.mmmo.world.FortDefense.path(f);
        var flag = com.mmmo.world.Forts.flagPos(f);
        var last = path.get(path.size() - 1);
        T.check(Math.abs(last.x - (flag.getX() + 0.5)) < 1e-6 && Math.abs(last.z - (flag.getZ() + 0.5)) < 1e-6 && (int) last.y == flag.getY(), "最後の道しるべが旗でない: " + last + " / " + flag);
        var first = path.get(0);
        T.check(Math.max(Math.abs(first.x - f.x()), Math.abs(first.z - f.z())) > com.mmmo.world.FortLayout.HALF, "最初の道しるべが門の外でない");
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "defender");
        var server = helper.getLevel().getServer();
        com.mmmo.party.Clans clans = com.mmmo.party.Clans.get(server);
        com.mmmo.world.Forts forts = com.mmmo.world.Forts.get(server);
        try {
            T.check(com.mmmo.world.FortDefense.check(p, f.id(), 0) == com.mmmo.world.FortDefense.Result.NO_CLAN, "クランなしで始められた");
            T.check(clans.create(p.getUUID(), "defender", "試験の防衛", 0) == com.mmmo.party.Clans.Result.OK, "クランを作れない");
            T.check(com.mmmo.world.FortDefense.check(p, f.id(), 0) == com.mmmo.world.FortDefense.Result.NOT_OWNER, "持ち主でないのに始められた");
            forts.setOwner(f.id(), clans.of(p.getUUID()).id(), 0);
            p.setPos(f.x() + 200, f.y() + 2, f.z());
            T.check(com.mmmo.world.FortDefense.check(p, f.id(), 0) == com.mmmo.world.FortDefense.Result.NOT_HERE, "遠くから始められた");
            p.setPos(f.x() + 0.5, f.y() + 2, f.z() + com.mmmo.world.FortLayout.HALF + 10);
            var r = com.mmmo.world.FortDefense.check(p, f.id(), 0);
            T.check(r == com.mmmo.world.FortDefense.Result.OK || r == com.mmmo.world.FortDefense.Result.NO_TABLE, "砦のそばで始められない: " + r);
            if (r == com.mmmo.world.FortDefense.Result.OK) {
                T.check(com.mmmo.world.FortDefense.start(p, f.id()) == com.mmmo.world.FortDefense.Result.OK && com.mmmo.world.FortDefense.active(f.id()), "始まらない");
                T.check(com.mmmo.world.FortDefense.check(p, f.id(), 0) == com.mmmo.world.FortDefense.Result.BUSY, "最中にもう一度始められた");
                // 傭兵(2026-12-09): 守る側として置け、波の敵と打ち合い、終わると札で戻る
                var d = com.mmmo.world.FortDefense.at(f.id());
                var lv = d.level;
                com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);
                java.util.List<net.minecraft.core.BlockPos> spots = new java.util.ArrayList<>();
                for (int lz = -com.mmmo.world.FortLayout.HALF - 24; lz <= 0; lz += 12) {
                    int[] w = com.mmmo.world.FortLayout.world(f, 0, lz);
                    spots.add(new net.minecraft.core.BlockPos(w[0], f.y() + 1, w[1]));
                }
                for (var at : spots) {
                    lv.setChunkForced(at.getX() >> 4, at.getZ() >> 4, true);
                    lv.getChunk(at.getX() >> 4, at.getZ() >> 4);
                }
                try {
                    for (var at : spots)
                        for (int i = 0; i < 4000 && !lv.isPositionEntityTicking(at); i++)
                            if (!lv.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
                    T.check(com.mmmo.world.SiegeUnits.battles().contains(d.units()) && d.units().defense(), "防衛戦の傭兵の入れ物が無い");
                    long now = lv.getGameTime() + com.mmmo.world.FortDefense.FIRST_DELAY;
                    com.mmmo.world.FortDefense.step(server, d, now);
                    com.mmmo.world.FortDefense.step(server, d, now + com.mmmo.world.FortDefense.TICK);
                    T.check(d.wave() == 1 && !d.mobs().isEmpty(), "波の敵が出ない: " + d.wave() + " / " + d.mobs().size());
                    var foe = lv.getEntity(d.mobs().iterator().next());
                    int[] post = com.mmmo.world.FortLayout.world(f, 0, -8);
                    var unit = com.mmmo.world.SiegeUnits.spawn(d.units(), com.mmmo.world.SiegeUnits.Side.DEFEND, p.getUUID(), "試験の防衛", "goblin",
                            new net.minecraft.world.phys.Vec3(post[0] + 0.5, f.y() + 1, post[1] + 0.5), 0F);
                    T.check(unit != null && foe instanceof com.mmmo.mob.MmmoMob, "傭兵か波の敵が居ない");
                    var wave = (com.mmmo.mob.MmmoMob) foe;
                    T.check(com.mmmo.world.SiegeUnits.sideOf(d.units(), unit) == com.mmmo.world.SiegeUnits.Side.DEFEND
                            && com.mmmo.world.SiegeUnits.sideOf(d.units(), wave) == com.mmmo.world.SiegeUnits.Side.ATTACK
                            && com.mmmo.world.SiegeUnits.sideOf(d.units(), p) == com.mmmo.world.SiegeUnits.Side.DEFEND, "防衛戦の側");
                    T.check(com.mmmo.mob.ai.Moves.foe(unit, wave) && com.mmmo.mob.ai.Moves.foe(wave, unit) && !com.mmmo.mob.ai.Moves.foe(unit, p), "防衛戦の傭兵の技が当たる相手");
                    float wh = wave.getHealth();
                    wave.hurt(lv.damageSources().mobAttack(unit), 4F);
                    T.check(wave.getHealth() < wh, "傭兵の傷が波の敵に通らない");
                    float uh = unit.getHealth();
                    unit.hurt(p.damageSources().playerAttack(p), 4F);
                    T.check(unit.getHealth() == uh, "味方が傭兵を傷つけた");
                    p.getInventory().clearContent();
                    com.mmmo.world.FortDefense.end(server, d, false);
                    T.check(lv.getEntity(unit.getUUID()) == null && !com.mmmo.world.SiegeUnits.isUnit(unit) && !com.mmmo.world.SiegeUnits.battles().contains(d.units()), "終わっても傭兵が残る");
                    T.check(p.getInventory().countItem(com.mmmo.core.registry.ModItems.UNIT_SEAL.get()) == 1, "生き残った傭兵が札で戻らない");
                    p.getInventory().clearContent();
                } finally {
                    for (var at : spots) lv.setChunkForced(at.getX() >> 4, at.getZ() >> 4, false);
                    com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
                }
            }
        } finally {
            com.mmmo.world.FortDefense.clearForTest(f.id());
            forts.release(f.id());
            clans.disband(p.getUUID());
        }
        helper.succeed();
    }

    /** 防衛戦の敵の行進: 狙う相手が居なければ道しるべを順にたどる(詰まれば次の道しるべへ移る)。 */
    @GameTest(template = "empty", timeoutTicks = 700)
    public static void fortMarchFollowsPath(GameTestHelper helper) {
        com.mmmo.mob.MmmoMob wolf = helper.spawn(com.mmmo.core.registry.ModEntityTypes.PLAINS_WOLF.get(), 2.5F, 2F, 2.5F);
        wolf.clearTargetGoals();
        net.minecraft.world.phys.Vec3 a = helper.absoluteVec(new net.minecraft.world.phys.Vec3(8.5, 2, 2.5)), b = helper.absoluteVec(new net.minecraft.world.phys.Vec3(8.5, 2, 8.5));
        com.mmmo.world.FortMarchGoal goal = new com.mmmo.world.FortMarchGoal(wolf, java.util.List.of(a, b));
        wolf.addExtraGoal(com.mmmo.world.FortDefense.MARCH_PRIORITY, goal);
        helper.succeedWhen(() -> {
            T.check(goal.at() == 2, "道しるべ " + goal.at() + " / 2");
            T.check(Math.hypot(wolf.getX() - b.x, wolf.getZ() - b.z) <= com.mmmo.world.FortMarchGoal.REACH + 0.5, "終わりの道しるべのそばに居ない");
        });
    }
    /** 今日足した 4 職と狩人のスキルは、それぞれ専用の動きを持つ(依頼者の指示 2026-11-25「スキルも流用しないで」)。 */
    @GameTest(template = "empty")
    public static void jobSkillsOwnMotions(GameTestHelper helper) {
        java.util.List<String> ids = java.util.List.of("berserk_roar", "berserk_frenzy", "berserk_rage", "blade_swap", "blade_burst", "knife_rain", "mana_release", "bastion_cover", "dragoon_wing", "lancer_stake", "shadow_veil", "spell_pact", "blade_walk",
                "bard_valor", "bard_calm", "bard_finale", "blade_element", "blade_wave", "blade_release", "hunter_trap", "hunter_blast", "hunter_ultimate");
        java.util.Map<String, String> owner = new java.util.HashMap<>();
        for (var e : com.mmmo.skill.SkillDefs.LOADER.all().entrySet()) owner.merge(e.getValue().motion(), e.getKey().getPath(), (a, b) -> a + "," + b);
        for (String id : ids) {
            String m = com.mmmo.skill.SkillDefs.of(id).motion();
            T.check(m.equals("biped/skill/" + id), id + " の動きが " + m);
            com.mmmo.combat.motion.MotionTiming t = com.mmmo.combat.motion.MotionTiming.get(m);
            T.check(t != null && t.kind() == com.mmmo.combat.motion.MotionTiming.Kind.SKILL, id + " の動きが表に無い");
            T.check(owner.get(m).equals(id), m + " を他のスキルも使う: " + owner.get(m));
        }
        // 弓の溜めの保ち: 繋ぎ 0 だと再生し直す度に体が消える(2026-11-25)
        T.check(com.mmmo.combat.motion.MotionTiming.get(com.mmmo.combat.weapon.BowCharge.HOLD).transition() > 0, "弓の溜めの保ちの繋ぎが 0");
        // 杖の呪文の強さ: 土台 1.0 で Lv30 のノーマルの杖は約 +980%(他の職の攻撃力と同じ伸び。2026-11-25)
        double sp = com.mmmo.core.balance.Baseline.weaponSpellPower(com.mmmo.core.balance.Baseline.data(), 30, com.mmmo.core.balance.GearRarity.NORMAL, 0, 0);
        T.check(sp > 8 && sp < 12.0, "Lv30 の杖の呪文の強さ +" + sp);
        helper.succeed();
    }
    /** 杖の魔力の表記と、プレイヤーがかけた継続の傷(攻撃力 × 割合 × 段)(依頼者の決定 2026-11-25)。 */
    @GameTest(template = "empty")
    public static void staffMagicAndStatusByAttack(GameTestHelper helper) {
        var d = com.mmmo.core.balance.Baseline.data();
        T.check(com.mmmo.loot.Gear.magic(d, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.STAFF.get(), 1)) == 10, "Lv1 の杖の魔力");
        T.check(com.mmmo.loot.Gear.magic(d, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.STAFF.get(), 30)) > 90, "Lv30 の杖の魔力");
        T.check(com.mmmo.loot.Gear.magic(d, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.SWORD.get(), 30)) == 0, "剣に魔力");
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "dot_by_attack");
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE).setBaseValue(40);
        double atk = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        net.minecraft.world.entity.monster.Zombie z = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new net.minecraft.core.BlockPos(1, 2, 1));
        z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100000);
        z.setHealth(100000);
        T.check(com.mmmo.mob.status.Statuses.apply(z, com.mmmo.core.registry.ModEffects.POISON, 100, 2, p), "毒が付かない");
        float h0 = z.getHealth();
        z.invulnerableTime = 0;
        ((com.mmmo.mob.status.StatusEffect) com.mmmo.core.registry.ModEffects.POISON.get()).applyEffectTick(z, 2);
        T.near(h0 - z.getHealth(), atk * com.mmmo.mob.status.StatusEffect.POISON_ATTACK * 3, 0.05, "毒 3 段の 1 秒の傷");
        // かけた人の無い毒は前のまま(最大体力の割合)
        com.mmmo.mob.status.Statuses.markSource(z, com.mmmo.core.registry.ModEffects.POISON, null);
        float h1 = z.getHealth();
        z.invulnerableTime = 0;
        ((com.mmmo.mob.status.StatusEffect) com.mmmo.core.registry.ModEffects.POISON.get()).applyEffectTick(z, 0);
        T.near(h1 - z.getHealth(), z.getMaxHealth() * com.mmmo.mob.status.StatusEffect.POISON_RATIO, 1, "かけた人の無い毒");
        z.discard();
        helper.succeed();
    }
    /** 補正の足し算(依頼者の決定 2026-11-25「全部足す」): 式・多段の合計・下限と上限・実際の傷。 */
    @GameTest(template = "empty")
    public static void damageSumAdds(GameTestHelper helper) {
        // Lv30 の戦士の例: 補正 +52%・会心 +50%・背中 +20% とスキル 217% を全部足す = 1 + 0.52 + 1.17 + 0.5 + 0.2
        T.near(com.mmmo.combat.DamageSum.factor(2.17, 0.52 + 0.5 + 0.2, 0) * 2.17, 1 + 0.52 + 1.17 + 0.5 + 0.2, 1e-9, "全部足す");
        T.near(com.mmmo.combat.DamageSum.factor(1, 0.2 + 0.5, 0), 1.7, 1e-9, "1.2 倍と +50% で +70%");
        T.near(com.mmmo.combat.DamageSum.factor(0.3, -0.5, 0) * 0.3, com.mmmo.combat.DamageSum.FLOOR, 1e-9, "下限 1 割");
        T.near(com.mmmo.combat.DamageSum.factor(1, 0, 0.95), 1 - com.mmmo.combat.DamageSum.CUT_MAX, 1e-9, "軽減の上限 70%");
        T.near(com.mmmo.combat.DamageSum.factor(1, 0, -0.2), 1.2, 1e-9, "受ける傷が増える");
        T.near(com.mmmo.combat.DamageSum.sum(1.2, 1.5), 1.7, 1e-9, "倍率の足し算");
        // 必殺技は S を 2 倍にして足す(2026-11-26): 元の傷 6 → 6 ÷ 6 × (12 + 0.5)
        T.near(com.mmmo.combat.DamageSum.factor(6, 0.5, 0, true) * 6, 6 * com.mmmo.combat.DamageSum.ULTIMATE_POWER + 0.5, 1e-9, "必殺技の威力");
        T.near(com.mmmo.combat.DamageSum.factor(6, 0, 0, true), com.mmmo.combat.DamageSum.ULTIMATE_POWER, 1e-9, "必殺技は補正なしでも 2 倍");
        T.near(com.mmmo.combat.DamageSum.factor(6, 0.5, 0, false), com.mmmo.combat.DamageSum.factor(6, 0.5, 0), 1e-9, "必殺技でなければ前と同じ");
        // 多段は合計で足して割る: 1 発ごとの弾は scale × 数、連撃は scale が合計
        T.near(com.mmmo.combat.DamageSum.scaleOf(com.mmmo.skill.SkillDefs.of("hunter_volley")), 1.2 * 3, 1e-4, "連射の合計");   // 扇投げ(knife_fan)は 2026-11-27 に無くした
        T.near(com.mmmo.combat.DamageSum.scaleOf(com.mmmo.skill.SkillDefs.of("triple_shot")), 0.78 * 3, 1e-4, "三連射の合計");
        T.near(com.mmmo.combat.DamageSum.scaleOf(com.mmmo.skill.SkillDefs.of("berserk_frenzy")), 5.2, 1e-4, "連撃は scale が合計");
        // 実際の傷: 足した補正が 1 回だけ掛かる
        net.minecraft.world.entity.monster.Zombie z = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new net.minecraft.core.BlockPos(1, 2, 1));
        z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(10000);
        z.setHealth(10000);
        var src = z.damageSources().magic();
        com.mmmo.combat.DamageSum.out(z, src, 0.2);
        com.mmmo.combat.DamageSum.out(z, src, 0.5);
        com.mmmo.combat.DamageSum.cut(z, src, 0.3);
        float h0 = z.getHealth();
        z.invulnerableTime = 0;
        z.hurt(src, 10F);
        T.near(h0 - z.getHealth(), 10 * 1.7 * 0.7, 1e-3, "実際の傷(攻め +70%・守り 30%)");
        // 次の傷には残らない
        float h1 = z.getHealth();
        z.invulnerableTime = 0;
        z.hurt(src, 10F);
        T.near(h1 - z.getHealth(), 10, 1e-3, "前の補正が残った");
        z.discard();
        helper.succeed();
    }
    /** 暗殺者の身軽: 短剣を持つ間 移動速度 +15%・回避のマナ −30%。持ち替えると外れる(依頼者の決定 2026-11-25)。 */
    @GameTest(template = "empty")
    public static void assassinLight(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer a = JobTraitGameTests.player(helper, "light_assassin", ClassDefs.ASSASSIN, "");
        var speed = a.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.DAGGER.get()));
        com.mmmo.playerclass.ClassTraits.applyLight(a);
        T.check(speed.hasModifier(com.mmmo.playerclass.ClassTraits.LIGHT_SPEED_ID), "短剣で速くならない");
        T.near(com.mmmo.playerclass.ClassTraits.dodgeScale(a, false), 1 - com.mmmo.playerclass.ClassTraits.LIGHT_DODGE, 1e-6, "回避のマナ");
        T.near(com.mmmo.playerclass.ClassTraits.dodgeScale(a, true), 1, 1e-6, "ガードに効いた");
        a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.SWORD.get()));
        com.mmmo.playerclass.ClassTraits.applyLight(a);
        T.check(!speed.hasModifier(com.mmmo.playerclass.ClassTraits.LIGHT_SPEED_ID) && com.mmmo.playerclass.ClassTraits.dodgeScale(a, false) == 1F, "持ち替えても残る");
        net.minecraft.server.level.ServerPlayer k = JobTraitGameTests.player(helper, "light_knight", ClassDefs.KNIGHT, "");
        k.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.DAGGER.get()));
        com.mmmo.playerclass.ClassTraits.applyLight(k);
        T.check(!k.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).hasModifier(com.mmmo.playerclass.ClassTraits.LIGHT_SPEED_ID), "暗殺者でないのに効く");
        helper.succeed();
    }
    /** 狩人の罠の溜め: 最大 3、溜まっていれば続けて使え、待ちごとに 1 つ戻る(依頼者の決定 2026-11-25)。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void trapCharges(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer h = T.fakePlayer(helper, "trap_charges");
        String id = "hunter_blast";
        T.check(com.mmmo.skill.SkillRunner.charges(h, id) == 3, "初めは 3 つ: " + com.mmmo.skill.SkillRunner.charges(h, id));
        T.check(com.mmmo.skill.SkillRunner.charges(h, "hunter_ultimate") == -1, "溜めの無いスキルに数");
        T.check(com.mmmo.skill.SkillRunner.useCharge(h, id, 5) == com.mmmo.skill.SkillRunner.CHARGE_GAP, "残りがあるのに待つ");
        com.mmmo.skill.SkillRunner.useCharge(h, id, 5);
        int wait = com.mmmo.skill.SkillRunner.useCharge(h, id, 5);
        T.check(com.mmmo.skill.SkillRunner.charges(h, id) == 0 && wait >= com.mmmo.skill.SkillRunner.CHARGE_GAP, "使い切った: " + com.mmmo.skill.SkillRunner.charges(h, id) + " 待ち " + wait);
        helper.runAfterDelay(12, () -> {
            T.check(com.mmmo.skill.SkillRunner.charges(h, id) == 2, "待ちごとに戻らない: " + com.mmmo.skill.SkillRunner.charges(h, id));
            helper.runAfterDelay(10, () -> {
                T.check(com.mmmo.skill.SkillRunner.charges(h, id) == 3, "3 を超えたか戻らない: " + com.mmmo.skill.SkillRunner.charges(h, id));
                helper.succeed();
            });
        });
    }
}
