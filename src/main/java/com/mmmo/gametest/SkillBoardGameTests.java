package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import com.mmmo.passive.Passives;
import com.mmmo.playerclass.Progression;
import com.mmmo.skillboard.BoardDef;
import com.mmmo.skillboard.BoardLog;
import com.mmmo.skillboard.Keystones;
import com.mmmo.skillboard.SkillBoard;
import com.mmmo.world.ThroneSeal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** スキルボード(2026-12-06。skillboard/SkillBoard)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkillBoardGameTests {

    /** 盤の形: 817 マス(半径 16。2026-12-07)・出発点 6・ゲームチェンジャー 12(中 6・外 6)・盤のパッシブは全部ある。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "skill_board")
    public static void boardShape(GameTestHelper helper) {
        BoardDef b = SkillBoard.board();
        T.check(b.nodes().size() == 817, "マスの数 " + b.nodes().size());
        int starts = 0, mid = 0, outer = 0;
        for (BoardDef.Node n : b.nodes()) {
            if (BoardDef.START.equals(n.kind())) starts++;
            if (BoardDef.KEYSTONE.equals(n.kind()) && n.ring() == 2) mid++;
            if (BoardDef.KEYSTONE.equals(n.kind()) && n.ring() == 3) outer++;
            if (BoardDef.PASSIVE.equals(n.kind())) T.check(Passives.def(n.value()) != null, "無いパッシブ " + n.value());
        }
        T.check(starts == 6 && mid == 6 && outer == 7, "出発点・ゲームチェンジャーの数(外は獣の血を足して 7。2026-12-08) " + starts + "/" + mid + "/" + outer);
        helper.succeed();
    }

    private static ServerPlayer knight(GameTestHelper helper, String name, int level) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.setData(ModAttachments.SKILL_BOARD, BoardLog.NEW);
        Progression.assignClass(p, "knight");
        Progression.setLevel(p, level);
        Progression.resetStats(p, false);
        SkillBoard.ensure(p);
        return p;
    }

    /** 取ったマスから target までの一番短い道(取ったマスは含めない)。 */
    private static List<String> path(ServerPlayer p, String target) {
        BoardDef b = SkillBoard.board();
        Map<String, String> from = new HashMap<>();
        ArrayDeque<String> q = new ArrayDeque<>(SkillBoard.log(p).taken());
        for (String t : q) from.put(t, "");
        while (!q.isEmpty()) {
            String c = q.poll();
            if (c.equals(target)) break;
            for (BoardDef.Node m : b.neighbors(b.node(c))) {
                if (from.containsKey(m.id())) continue;
                from.put(m.id(), c);
                q.add(m.id());
            }
        }
        List<String> out = new ArrayList<>();
        for (String c = target; c != null && !c.isEmpty() && !SkillBoard.log(p).has(c); c = from.get(c)) out.add(c);
        Collections.reverse(out);
        return out;
    }

    /** 出発点の隣のステータスを点で取る。隣でないマスは取れない。パッシブは強化石で取れて、常に効く。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "skill_board")
    public static void boardTakesStatsAndPassive(GameTestHelper helper) {
        ServerPlayer p = knight(helper, "board_take", 30);
        BoardDef b = SkillBoard.board();
        BoardDef.Node start = b.start("knight");
        T.check(start != null && SkillBoard.log(p).has(start.id()), "出発点が無い");
        BoardDef.Node stat = null;
        for (BoardDef.Node m : b.neighbors(start)) if (BoardDef.STAT.equals(m.kind())) stat = m;
        T.check(stat != null, "出発点の隣にステータスが無い");
        int before = Progression.get(p).spent();
        T.check(SkillBoard.take(p, stat.id()) == SkillBoard.Result.OK, "ステータスが取れない");
        T.check(Progression.get(p).spent() == before + 1, "点が振られない");
        T.check(SkillBoard.take(p, stat.id()) == SkillBoard.Result.TAKEN, "同じマスがまた取れた");
        BoardDef.Node far = b.node(BoardDef.idOf(0, 5));
        T.check(SkillBoard.check(p, far.id()) == SkillBoard.Result.NOT_NEXT, "隣でないマスが取れる");
        // 内の輪の一番近いパッシブまで点で進み、強化石で取る
        BoardDef.Node passive = null;
        int bestLen = Integer.MAX_VALUE;
        for (BoardDef.Node n : b.nodes()) {
            if (!BoardDef.PASSIVE.equals(n.kind()) || n.ring() != 1) continue;
            int len = path(p, n.id()).size();
            if (len < bestLen) {
                bestLen = len;
                passive = n;
            }
        }
        List<String> way = path(p, passive.id());
        for (String id : way.subList(0, way.size() - 1)) {
            if (BoardDef.PASSIVE.equals(b.node(id).kind())) pay(p, b.node(id));
            T.check(SkillBoard.take(p, id) == SkillBoard.Result.OK, "道のマスが取れない " + id + " " + SkillBoard.check(p, id));
        }
        T.check(SkillBoard.check(p, passive.id()) == SkillBoard.Result.NO_STONES, "魂石なしでパッシブが取れる");
        p.getInventory().add(new ItemStack(ModItems.ENHANCE_STONE.get(), 99));   // 強化石では取れない(2026-12-07)
        T.check(SkillBoard.check(p, passive.id()) == SkillBoard.Result.NO_STONES, "強化石でパッシブが取れる");
        pay(p, passive);
        int left = SkillBoard.unspent(p);
        T.check(SkillBoard.take(p, passive.id()) == SkillBoard.Result.OK, "パッシブが取れない");
        T.check(SkillBoard.unspent(p) == left - BoardDef.points(passive) && SkillBoard.log(p).points() == BoardDef.points(passive), "パッシブに点を払わない");
        T.check(com.mmmo.skillboard.LordStones.count(p, passive.stone()) == 0 && SkillBoard.stones(p) == 99, "魂石が減らない・強化石が減った");
        T.check(SkillBoard.passives(p).contains(passive.value()), "取ったパッシブが効かない");
        Passives.learn(p, passive.value());
        T.check(Passives.toggle(p, passive.value()) == Passives.Result.NOT_LEARNED, "盤のパッシブが枠に付く");
        helper.succeed();
    }

    /** 中の輪は、リーフェとエルダの主を倒すまで閉じている。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "skill_board")
    public static void boardRingOpensByLords(GameTestHelper helper) {
        ServerPlayer p = knight(helper, "board_ring", 60);
        T.check(!SkillBoard.ringOpen(p, 2) || com.mmmo.title.Titles.log(p).count(ThroneSeal.counter("star_ram")) > 0, "主を倒す前に中の輪が開いている");
        BoardDef b = SkillBoard.board();
        BoardDef.Node ring2 = null;
        for (BoardDef.Node n : b.nodes()) if (n.ring() == 2 && BoardDef.STAT.equals(n.kind()) && (ring2 == null || path(p, n.id()).size() < path(p, ring2.id()).size())) ring2 = n;
        List<String> way = path(p, ring2.id());
        for (String id : way) {
            BoardDef.Node n = b.node(id);
            if (n.ring() >= 2) break;
            if (n.cost() > 0 && !BoardDef.STAT.equals(n.kind())) pay(p, n);
            T.check(SkillBoard.take(p, id) == SkillBoard.Result.OK, "内の輪の道が取れない " + id);
        }
        String first2 = way.stream().filter(id -> b.node(id).ring() == 2).findFirst().orElseThrow();
        if (!SkillBoard.ringOpen(p, 2)) T.check(SkillBoard.check(p, first2) == SkillBoard.Result.LOCKED, "閉じた輪のマスが取れる");
        for (String lord : SkillBoard.RING2_LORDS) ThroneSeal.credit(p, lord);
        T.check(SkillBoard.ringOpen(p, 2), "主を倒しても中の輪が開かない");
        T.check(SkillBoard.check(p, first2) != SkillBoard.Result.LOCKED, "開いた輪のマスが閉じたまま");
        helper.succeed();
    }

    /** 振り直すと盤が空になり、払った強化石が戻る。盤へ移す前のセーブは振った点を返す。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "skill_board")
    public static void boardRespecRefunds(GameTestHelper helper) {
        ServerPlayer p = knight(helper, "board_respec", 30);
        BoardDef b = SkillBoard.board();
        BoardDef.Node start = b.start("knight");
        for (BoardDef.Node m : b.neighbors(start)) {
            if (m.cost() > 0 && !BoardDef.STAT.equals(m.kind())) pay(p, m);
            SkillBoard.take(p, m.id());
        }
        int paid = SkillBoard.log(p).stones();
        int have = SkillBoard.stones(p);
        java.util.Map<String, Integer> paidL = SkillBoard.log(p).paid();
        List<Integer> haveL = com.mmmo.skillboard.LordStones.counts(p);
        Progression.resetStats(p, true);
        T.check(SkillBoard.log(p).taken().size() == 1 && SkillBoard.log(p).points() == 0, "振り直しで盤が空にならない・点が戻らない " + SkillBoard.log(p).taken());
        T.check(SkillBoard.stones(p) == have + paid, "強化石が戻らない");
        List<Integer> nowL = com.mmmo.skillboard.LordStones.counts(p);
        for (int k = 0; k < nowL.size(); k++)
            T.check(nowL.get(k) == haveL.get(k) + paidL.getOrDefault(com.mmmo.skillboard.LordStones.LORDS.get(k), 0), "魂石が戻らない " + com.mmmo.skillboard.LordStones.LORDS.get(k));
        // 盤へ移す前のセーブ: 振った点は返す
        p.setData(ModAttachments.SKILL_BOARD, BoardLog.NEW);
        Progression.allocate(p, com.mmmo.playerclass.Stat.STRENGTH, 5, true);
        SkillBoard.ensure(p);
        T.check(Progression.get(p).spent() == 0, "前の振り分けの点が戻らない");
        T.check(SkillBoard.log(p).version() == BoardLog.VERSION, "盤へ移った印が無い");
        p.getInventory().clearContent();
        helper.succeed();
    }

    /** 店は盤へ移したパッシブの書を売らない。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "skill_board")
    public static void boardBooksNotSold(GameTestHelper helper) {
        int checked = 0;
        for (ResourceLocation id : Shops.LOADER.all().keySet()) {
            ShopDef d = Shops.def(id);
            if (d == null) continue;
            for (ShopDef.Entry e : d.items()) {
                if (!ModItems.PASSIVE_BOOK.getId().equals(e.item())) continue;
                checked++;
                T.check(!SkillBoard.isBoardPassive(e.skill()), id + " が盤のパッシブ " + e.skill() + " を売っている");
            }
        }
        T.check(checked > 0, "パッシブの書を売る店が無い(街で売る分が残っていない)");
        helper.succeed();
    }

    /** ゲームチェンジャーを取った形にする(試験用: 盤の記録へ直に足す)。 */
    private static void grant(ServerPlayer p, String... keystones) {
        BoardLog l = SkillBoard.log(p);
        for (String k : keystones)
            for (BoardDef.Node n : SkillBoard.board().nodes()) if (BoardDef.KEYSTONE.equals(n.kind()) && n.value().equals(k)) l = l.with(n.id(), 0);
        p.setData(ModAttachments.SKILL_BOARD, l);
    }

    /** ゲームチェンジャーの効き目(数の形の物と、与える・受ける傷の補正)。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "skill_board")
    public static void keystonesApply(GameTestHelper helper) {
        ServerPlayer p = knight(helper, "board_keystones", 40);
        var zombie = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2.5F, 2F, 2.5F);
        T.check(Keystones.outgoing(p, zombie, true, true, true, false) == 0 && Keystones.effects(p).isEmpty(), "取る前から効く");
        grant(p, Keystones.SURE, Keystones.LONE, Keystones.HORDE, Keystones.TORRENT, Keystones.SHADOW, Keystones.GAMBLE, Keystones.BLOOD, Keystones.IRON);
        double k = Keystones.outgoing(p, zombie, true, true, true, false);
        // 魔力の奔流はスキルだけの補正(スキルの倍率に比例。Keystones.skillPower。2026-12-09)
        T.check(Keystones.skillPower(p, true) == Keystones.TORRENT_POWER && Keystones.skillPower(p, false) == 0, "魔力の奔流がスキルだけに効かない");
        double want = Keystones.SURE_DAMAGE + Keystones.LONE_DAMAGE - Keystones.HORDE_SELF - Keystones.SHADOW_FRONT
                - Keystones.SHADOW_POWER - Keystones.GAMBLE_POWER;   // 会心率の代償(2026-12-08)
        T.check(Math.abs(k - want) < 1e-9, "与える傷の補正 " + k + " / " + want);
        T.check(Math.abs(Keystones.outgoing(p, zombie, false, false, true, true) - (Keystones.SURE_DAMAGE - Keystones.HORDE_SELF - Keystones.SHADOW_POWER - Keystones.GAMBLE_POWER)) < 1e-9, "仲間が居る時・スキルでない時の補正");
        T.check(Keystones.noCrit(p) && Keystones.nonCrit(p) == -Keystones.GAMBLE_NON_CRIT, "会心の決まり");
        // 弓手と騎士の与える傷 ×0.8(2026-12-08): 同じ傷を魔導士・弓手・騎士で与え比べる
        var z1 = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 0.5F, 2F, 0.5F);
        var z2 = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 4.5F, 2F, 4.5F);
        var z3 = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2.5F, 2F, 4.5F);
        ServerPlayer mg = knight(helper, "board_power_mage", 40), ar = knight(helper, "board_power_archer", 40), kn = knight(helper, "board_power_knight", 40);
        Progression.assignClass(mg, "mage");
        Progression.assignClass(ar, "archer");
        z1.hurt(mg.damageSources().playerAttack(mg), 10F);
        z2.hurt(ar.damageSources().playerAttack(ar), 10F);
        z3.hurt(kn.damageSources().playerAttack(kn), 10F);
        float l1 = z1.getMaxHealth() - z1.getHealth(), l2 = z2.getMaxHealth() - z2.getHealth(), l3 = z3.getMaxHealth() - z3.getHealth();
        T.check(l1 > 0 && Math.abs(l2 / l1 - com.mmmo.playerclass.ClassTraits.ARCHER_POWER) < 0.02, "弓手の与える傷 " + l2 + " / 魔導士 " + l1);
        T.check(Math.abs(l3 / l1 - com.mmmo.playerclass.ClassTraits.KNIGHT_POWER) < 0.02, "騎士の与える傷 " + l3 + " / 魔導士 " + l1);
        T.check(Math.abs(Keystones.critDamage(p) + Keystones.SURE_CRIT_DAMAGE + Keystones.LONE_CRIT_DAMAGE + Keystones.TORRENT_CRIT_DAMAGE) < 1e-9, "会心倍率の代償 " + Keystones.critDamage(p));   // 2026-12-08
        T.check(Keystones.effects(p).stream().anyMatch(e -> e.key().equals("crit_chance")) && Keystones.effects(p).stream().anyMatch(e -> e.key().equals("hp")), "会心率・最大体力が無い");
        T.check(Math.abs(Keystones.incomingCut(p, false) - (Keystones.IRON_CUT + Keystones.LONE_CUT)) < 1e-9, "受ける傷の軽減");
        T.check(Keystones.extraSummons(p) == 1, "召喚の数が増えない");
        // 血の契約: マナの代わりに体力
        p.setHealth(p.getMaxHealth());
        float hp = Keystones.bloodCost(p, 20, 100);
        T.check(Math.abs(hp - p.getMaxHealth() * 0.2F) < 1e-3, "血の契約の体力 " + hp);
        p.setHealth(hp * 0.5F);
        T.check(Keystones.bloodCost(p, 20, 100) < 0, "体力が足りないのに払える");
        // 鉄の誓い: 回避の代わりの短いガード
        T.check(Keystones.replaceDodge(p) && Keystones.ironGuard(p) < 1F, "短いガードにならない");
        // 不動: ガードで受けると 5% 回復(1 秒に 1 回)
        grant(p, Keystones.BULWARK, Keystones.DEADEYE, Keystones.BERSERK);
        p.setHealth(p.getMaxHealth() * 0.5F);
        float h0 = p.getHealth();
        Keystones.onGuardHit(p);
        float h1 = p.getHealth();
        Keystones.onGuardHit(p);
        T.check(h1 > h0 && Math.abs(p.getHealth() - h1) < 1e-4, "不動の回復が 1 秒に 1 回でない " + h0 + " " + h1 + " " + p.getHealth());
        T.check(Keystones.arrowScale(p, true) == Keystones.DEADEYE_FULL && Keystones.arrowScale(p, false) == Keystones.DEADEYE_LOOSE, "一射入魂の倍率");
        p.setHealth(p.getMaxHealth() * 0.5F);
        double bz = Keystones.outgoing(p, zombie, false, false, false, true) - (Keystones.SURE_DAMAGE - Keystones.SHADOW_POWER - Keystones.GAMBLE_POWER);
        T.check(Math.abs(bz - Keystones.BERSERK_MAX * 0.5) < 1e-3, "狂戦の血の補正 " + bz);
        Keystones.forget(p);
        p.setData(ModAttachments.SKILL_BOARD, BoardLog.NEW);
        helper.succeed();
    }

    /** 星図の線(2026-12-23): 取ったマス全部が枝の形で根へ繋がる・枝は隣どうし・新しく取っても前の枝は組み変わらない。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "skill_board")
    public static void boardLinesFormTree(GameTestHelper helper) {
        com.mmmo.skillboard.BoardDef b = SkillBoard.board();
        String root = b.start("mage").id();
        java.util.Set<String> taken = new java.util.LinkedHashSet<>(java.util.List.of(root));
        java.util.Random rnd = new java.util.Random(7);
        java.util.Map<String, String> tree = com.mmmo.ui.BoardView.tree(b, taken, root, java.util.Map.of());
        for (int k = 0; k < 60; k++) {
            java.util.List<String> next = new java.util.ArrayList<>();
            for (String id : taken) for (com.mmmo.skillboard.BoardDef.Node n : b.neighbors(b.node(id))) if (!taken.contains(n.id())) next.add(n.id());
            taken.add(next.get(rnd.nextInt(next.size())));
            java.util.Map<String, String> before = tree;
            tree = com.mmmo.ui.BoardView.tree(b, taken, root, before);
            T.check(tree.keySet().equals(taken), "線に入っていないマスがある: " + tree.size() + " / " + taken.size());
            for (java.util.Map.Entry<String, String> e : before.entrySet()) T.check(e.getValue().equals(tree.get(e.getKey())), "前の枝が組み変わった " + e);
            for (java.util.Map.Entry<String, String> e : tree.entrySet()) {
                if (e.getKey().equals(root)) T.check(e.getValue().isEmpty(), "根に親がある");
                else T.check(b.neighbors(b.node(e.getKey())).contains(b.node(e.getValue())), "隣でないマスを結んだ " + e);
            }
        }
        // 振り直し: 前の線が残らない
        tree = com.mmmo.ui.BoardView.tree(b, java.util.Set.of(root), root, tree);
        T.check(tree.size() == 1 && com.mmmo.ui.BoardView.depths(tree).get(root) == 0, "振り直した後に線が残った " + tree);
        helper.succeed();
    }

    /** 画面の計算(見た目の作り直し 2026-12-07): 霧の歩数・一番近い道と値段・区画の番号・合計。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "skill_board")
    public static void boardViewRouteAndFog(GameTestHelper helper) {
        com.mmmo.skillboard.BoardDef b = SkillBoard.board();
        com.mmmo.skillboard.BoardDef.Node start = b.start("knight");
        T.check(start != null && com.mmmo.ui.BoardView.sector(start.q(), start.r()) == 0, "騎士の出発点が上の区画でない");
        java.util.Set<String> taken = java.util.Set.of(start.id());
        java.util.Map<String, Integer> steps = com.mmmo.ui.BoardView.steps(b, taken, 1);
        T.check(steps.get(start.id()) == 0, "出発点の歩数");
        for (com.mmmo.skillboard.BoardDef.Node n : b.neighbors(start)) T.check(steps.get(n.id()) == 1, "隣が 1 歩でない " + n.id());
        for (com.mmmo.skillboard.BoardDef.Node n : b.nodes()) if (n.ring() > 1) T.check(!steps.containsKey(n.id()), "閉じた輪へ届いた " + n.id());
        // 一番遠い内の輪のマスまでの道: 歩数と同じ長さで、隣どうしが繋がり、取ったマスを含まない
        com.mmmo.skillboard.BoardDef.Node far = null;
        for (com.mmmo.skillboard.BoardDef.Node n : b.nodes()) if (n.ring() <= 1 && (far == null || steps.get(n.id()) > steps.get(far.id()))) far = n;
        java.util.List<com.mmmo.skillboard.BoardDef.Node> route = com.mmmo.ui.BoardView.route(b, taken, 1, far.id());
        T.check(route.size() == steps.get(far.id()) && route.get(route.size() - 1) == far && !route.contains(start), "道の長さ " + route.size() + " / " + steps.get(far.id()));
        for (int k = 1; k < route.size(); k++) T.check(b.neighbors(route.get(k - 1)).contains(route.get(k)), "道が途切れる");
        int[] cost = com.mmmo.ui.BoardView.cost(route);
        int pts = 0, st = 0;
        for (com.mmmo.skillboard.BoardDef.Node n : route) {   // 魂石のマスにも点(2026-12-08)
            pts += com.mmmo.skillboard.BoardDef.points(n);
            if (!com.mmmo.skillboard.BoardDef.STAT.equals(n.kind())) st += n.cost();
        }
        T.check(cost[0] == pts && cost[1] == st, "道の値段");
        // 閉じた輪のマスへの道は無い
        com.mmmo.skillboard.BoardDef.Node outer = null;
        for (com.mmmo.skillboard.BoardDef.Node n : b.nodes()) if (n.ring() == 3) outer = n;
        T.check(com.mmmo.ui.BoardView.route(b, taken, 1, outer.id()).isEmpty(), "閉じた輪へ道がある");
        T.check(com.mmmo.ui.BoardView.statTotals(b, java.util.List.of(start.id())).isEmpty(), "出発点をステータスに数えた");
        helper.succeed();
    }

    /** マスを取る石を渡す(魂石のマスは魂石、それ以外は強化石)。 */
    private static void pay(ServerPlayer p, BoardDef.Node n) {
        if (!n.stone().isEmpty()) p.getInventory().add(new ItemStack(com.mmmo.skillboard.LordStones.item(n.stone()), n.cost()));
        else p.getInventory().add(new ItemStack(ModItems.ENHANCE_STONE.get(), n.cost()));
    }

    /** レイドボスの魂石と区画の褒美(依頼者 2026-12-07)。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "skill_board")
    public static void lordStonesAndSectorBonus(GameTestHelper helper) {   // 区画の褒美は無くした(依頼者 2026-12-08)。名前は試験の場所を変えないために残す
        BoardDef b = SkillBoard.board();
        java.util.Map<Integer, List<String>> lords = java.util.Map.of(1, List.of("star_ram", "mask_owl"), 2, List.of("vessel_colossus", "frost_wyvern"), 3, List.of("grudge_whale", "crater_dragon"));
        int[] pc = {0, 3, 5, 7}, kc = {0, 0, 15, 25}, uc = {0, 10, 15, 25};
        for (BoardDef.Node n : b.nodes()) {
            boolean p = BoardDef.PASSIVE.equals(n.kind()), k = BoardDef.KEYSTONE.equals(n.kind()), u = BoardDef.UNIQUE.equals(n.kind());
            if (u) {
                T.check(lords.get(n.ring()).contains(n.stone()) && n.cost() == uc[n.ring()], "固有の筋のマス " + n.id());
                continue;
            }
            if (!p && !k) {
                T.check(n.stone().isEmpty(), "魂石の要らないマスに魂石 " + n.id());
                continue;
            }
            T.check(lords.get(n.ring()).contains(n.stone()), "輪のボスの魂石でない " + n.id() + " " + n.stone());
            T.check(n.cost() == (p ? pc[n.ring()] : kc[n.ring()]), "値段 " + n.id() + " " + n.cost());
        }
        // 強い方のボスの石が使われている(輪ごとに両方)
        for (var e : lords.entrySet())
            for (String l : e.getValue()) T.check(b.nodes().stream().anyMatch(n -> l.equals(n.stone())), "使われない魂石 " + l);
        // 落ち方: レイドの報酬で 5 個
        ServerPlayer p = knight(helper, "board_lord", 30);
        com.mmmo.skillboard.LordStones.raidReward(p, "mask_owl");
        T.check(com.mmmo.skillboard.LordStones.count(p, "mask_owl") == com.mmmo.skillboard.LordStones.RAID, "レイドの魂石");
        // 魂石のマスにも要るレベルの点(2026-12-08): パッシブ 内 1・中 2・外 3、ゲームチェンジャー 中 5・外 10、専用強化 内 3・中 5・外 10
        int[] pp = {0, 1, 2, 3}, kp = {0, 0, 5, 10}, up = {0, 3, 5, 10};
        for (BoardDef.Node n : b.nodes()) {
            int want = BoardDef.STAT.equals(n.kind()) ? n.cost() : BoardDef.PASSIVE.equals(n.kind()) ? pp[n.ring()] : BoardDef.KEYSTONE.equals(n.kind()) ? kp[n.ring()]
                    : BoardDef.UNIQUE.equals(n.kind()) ? up[n.ring()] : 0;
            T.check(BoardDef.points(n) == want, "点の値段 " + n.id() + " " + BoardDef.points(n));
        }
        uniqueLinesApply(helper);
        helper.succeed();
    }

    /** 固有の筋(2026-12-07): 取ると自分の職のスキルだけが強くなる。各区画・各輪のパッシブの数が揃っている(lordStonesAndSectorBonus から呼ぶ。試験の数を増やすと、試験の場所がずれて地形の建造物に重なる試験が出たため)。 */
    private static void uniqueLinesApply(GameTestHelper helper) {
        BoardDef b = SkillBoard.board();
        // パッシブは各区画・各輪にほぼ同じ数(差 1 まで)
        for (int ring = 1; ring <= 3; ring++) {
            int lo = Integer.MAX_VALUE, hi = 0;
            for (int s = 0; s < 6; s++) {
                final int rg = ring, sec = s;
                int n = (int) b.nodes().stream().filter(x -> BoardDef.PASSIVE.equals(x.kind()) && x.ring() == rg && com.mmmo.ui.BoardView.sector(x.q(), x.r()) == sec).count();
                lo = Math.min(lo, n);
                hi = Math.max(hi, n);
            }
            T.check(hi - lo <= 1, "パッシブの偏り 輪 " + ring + ": " + lo + "〜" + hi);
        }
        // 騎士の盾打ちの威力の部品
        BoardDef.Node part = b.nodes().stream().filter(x -> BoardDef.UNIQUE.equals(x.kind()) && x.value().equals("knight|shield_bash|scale")).findFirst().orElse(null);
        T.check(part != null, "盾打ちの威力の部品が無い");
        ServerPlayer p = knight(helper, "board_unique", 30);
        com.mmmo.skill.SkillDef base = com.mmmo.skill.SkillDefs.of("shield_bash");
        T.check(com.mmmo.skillboard.UniqueLines.apply(p, "shield_bash", base) == base, "取る前に変わった");
        p.setData(ModAttachments.SKILL_BOARD, new BoardLog(BoardLog.VERSION, List.of(b.start("knight").id(), part.id()), 0));
        com.mmmo.skill.SkillDef up = com.mmmo.skillboard.UniqueLines.apply(p, "shield_bash", base);
        T.near(up.scale(), base.scale() * (1 + com.mmmo.skillboard.UniqueLines.SCALE), 1e-4, "盾打ちの威力");
        T.check(up.cooldown() == base.cooldown() && up.mana() == base.mana(), "ほかの部品まで変わった");
        // 他の職のスキル・他の職の人には効かない
        T.check(com.mmmo.skillboard.UniqueLines.apply(p, "knight_taunt", com.mmmo.skill.SkillDefs.of("knight_taunt")) == com.mmmo.skill.SkillDefs.of("knight_taunt"), "別のスキルが変わった");
        Progression.assignClass(p, "warrior");
        p.setData(ModAttachments.SKILL_BOARD, new BoardLog(BoardLog.VERSION, List.of(b.start("warrior").id(), part.id()), 0));
        T.check(com.mmmo.skillboard.UniqueLines.apply(p, "shield_bash", base) == base, "他の職に効いた");
        // 同じ技に同じ部品が重ならない(切り替えだけの技の、職の固有パッシブの部品を除く。2026-12-08)と、足した部品(効き目・払う体力)
        java.util.Map<String, java.util.List<String>> parts = new java.util.HashMap<>();
        for (BoardDef.Node n : b.nodes()) {
            if (!BoardDef.UNIQUE.equals(n.kind())) continue;
            String[] v = com.mmmo.skillboard.UniqueLines.parse(n.value());
            parts.computeIfAbsent(v[1], k -> new java.util.ArrayList<>()).add(v[2]);
        }
        java.util.Set<String> stack = java.util.Set.of("weak", "puppet_hp", "blade_time", "guard_after");
        for (var e : parts.entrySet())
            T.check(e.getValue().stream().filter(x -> !stack.contains(x)).distinct().count() == e.getValue().stream().filter(x -> !stack.contains(x)).count(), "部品が重なる " + e.getKey() + " " + e.getValue());
        ServerPlayer ber = knight(helper, "board_unique_ber", 30);
        Progression.assignClass(ber, "warrior");
        ber.setData(ModAttachments.PLAYER_RPG, Progression.get(ber).withJob("berserker"));
        BoardDef.Node hc = b.nodes().stream().filter(x -> BoardDef.UNIQUE.equals(x.kind()) && x.value().equals("berserker|berserk_roar|hp_cost")).findFirst().orElse(null);
        T.check(hc != null, "血の咆哮の払う体力の部品が無い");
        ber.setData(ModAttachments.SKILL_BOARD, new BoardLog(BoardLog.VERSION, List.of(b.start("warrior").id(), hc.id()), 0));
        com.mmmo.skill.SkillDef roar = com.mmmo.skill.SkillDefs.of("berserk_roar");
        T.near(com.mmmo.skillboard.UniqueLines.apply(ber, "berserk_roar", roar).extra().hpCost(), roar.extra().hpCost() * (1 - com.mmmo.skillboard.UniqueLines.HP_COST), 1e-4, "血の咆哮の払う体力");
        BoardDef.Node ef = b.nodes().stream().filter(x -> BoardDef.UNIQUE.equals(x.kind()) && x.value().equals("berserker|bone_roar|effect")).findFirst().orElse(null);
        ber.setData(ModAttachments.SKILL_BOARD, new BoardLog(BoardLog.VERSION, List.of(b.start("warrior").id(), ef.id()), 0));
        com.mmmo.skill.SkillDef bone = com.mmmo.skill.SkillDefs.of("bone_roar");
        T.near(com.mmmo.skillboard.UniqueLines.apply(ber, "bone_roar", bone).scale(), bone.scale() * (1 + com.mmmo.skillboard.UniqueLines.EFFECT), 1e-4, "骨の咆哮の効き目");
        T.check(com.mmmo.skill.summon.Necromancy.max(ber) == com.mmmo.skill.summon.Necromancy.MAX, "亡骸起こしの数が職でないのに増えた");
        // 盤を作り直した(2026-12-08): 前の版(2)の盤は空になり、払った石・魂石・レベルの点が戻る
        ber.getInventory().clearContent();
        String startId = b.start("warrior").id();
        ber.setData(ModAttachments.SKILL_BOARD, new BoardLog(2, List.of(startId, ef.id()), 3, java.util.Map.of("star_ram", 5), 4));
        com.mmmo.skillboard.SkillBoard.ensure(ber);
        BoardLog after = com.mmmo.skillboard.SkillBoard.log(ber);
        T.check(after.version() == BoardLog.VERSION && after.taken().equals(List.of(startId)) && after.points() == 0 && after.stones() == 0, "前の版の盤が空にならない " + after);
        T.check(com.mmmo.skillboard.LordStones.count(ber, "star_ram") == 5 && com.mmmo.skillboard.SkillBoard.stones(ber) == 3, "前の版の盤の石が戻らない");
    }
}
