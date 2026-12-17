package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.casino.Casino;
import com.mmmo.casino.table.Blackjack;
import com.mmmo.casino.table.BlackjackTable;
import com.mmmo.casino.table.CasinoTables;
import com.mmmo.casino.table.MimicChests;
import com.mmmo.casino.table.MimicTable;
import com.mmmo.casino.table.Deck52;
import com.mmmo.casino.table.PokerHands;
import com.mmmo.casino.table.ArenaTable;
import com.mmmo.casino.table.PokerTable;
import com.mmmo.casino.table.PoolTable;
import com.mmmo.casino.table.PoolZones;
import com.mmmo.casino.table.RaceTable;
import com.mmmo.casino.table.Roulette;
import com.mmmo.casino.table.RouletteTable;
import com.mmmo.casino.table.SeatTable;
import com.mmmo.casino.table.SeatZones;
import com.mmmo.casino.table.TableGame;
import com.mmmo.casino.table.TableSpot;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.world.MilfenLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * カジノの遊びの机(② 依頼者の決定 2026-11-21: 画面なしで机の上で遊ぶ。ルーレットは基本の賭けだけ・最初の賭けから 15 秒、ブラックジャックは引く・止める・倍、
 * ポーカーは配り手と 5 枚で 1 回だけ替える): 枠の場所、払い戻し、1 回の流れ(賭ける → 締め切り → 結果 → 次の回)、机と配り手の場所。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CasinoTableGameTests {

    private static TableSpot spot(GameTestHelper helper, TableSpot.Kind kind, int cols) {
        return new TableSpot(90, kind, helper.absolutePos(new BlockPos(1, 2, 1)), Direction.NORTH, cols, 2);
    }

    private static ServerPlayer player(GameTestHelper helper, TableSpot spot, String name, long coins) {
        ServerPlayer p = T.fakePlayer(helper, name);
        var c = spot.center();
        p.setPos(c.x, c.y, c.z + 2);
        Casino.setCoins(p, coins);
        while (CasinoTables.chip(p) != 1) CasinoTables.nextChip(p);
        return p;
    }

    /** 枠の真ん中を押す。 */
    private static void press(TableGame game, ServerPlayer p, double[] rect) {
        game.click(p, (rect[0] + rect[2]) / 2, (rect[1] + rect[3]) / 2);
    }

    private static void chip(ServerPlayer p, int value) {
        while (CasinoTables.chip(p) != value) CasinoTables.nextChip(p);
    }

    private static void run(TableGame game, ServerLevel level, int ticks) {
        for (int i = 0; i < ticks; i++) game.tick(level);
    }

    @GameTest(template = "empty")
    public static void rouletteRules(GameTestHelper helper) {
        // 枠: 真ん中を押すとその枠、机(横 6 × 奥 2)の中、盤と重ならない
        for (int z = 0; z < Roulette.ZONES; z++) {
            double[] r = Roulette.rect(z);
            T.check(Roulette.zoneAt((r[0] + r[2]) / 2, (r[1] + r[3]) / 2) == z, "枠 " + z + " の真ん中が別の枠");
            T.check(r[0] > Roulette.WHEEL_U + Roulette.WHEEL_R && r[2] <= Roulette.COLS && r[1] >= 0 && r[3] <= Roulette.ROWS && r[2] - r[0] >= 0.24 && r[3] - r[1] >= 0.24, "枠 " + z + " の場所");
        }
        T.check(Roulette.zoneAt(Roulette.WHEEL_U, Roulette.WHEEL_V) < 0, "盤の上に枠がある");
        // 盤の並びは 0〜36 が 1 つずつ、赤は 18
        boolean[] seen = new boolean[37];
        int reds = 0;
        for (int n : Roulette.WHEEL) seen[n] = true;
        for (int n = 0; n <= 36; n++) {
            T.check(seen[n] && Roulette.WHEEL[Roulette.pocket(n)] == n, "盤に " + n + " が無い");
            if (n > 0 && Roulette.red(n)) reds++;
        }
        T.check(reds == 18 && !Roulette.red(0), "赤の数: " + reds);
        // どの賭けも、37 通りの払い戻しの合計は 36(割合 36/37)。0 は数字の 0 だけの当たり
        for (int z = 0; z <= Roulette.HIGH; z++) {
            int sum = 0;
            for (int r = 0; r <= 36; r++) sum += Roulette.pays(z, r);
            T.check(sum == 36, "枠 " + z + " の払い戻しの合計: " + sum);
            T.check(Roulette.pays(z, 0) == (z == 0 ? 36 : 0), "0 の時の枠 " + z);
        }
        T.check(Roulette.back(Roulette.RED, 0, 10) == 5 && Roulette.back(Roulette.HIGH, 0, 10) == 5 && Roulette.back(5, 0, 10) == 0 && Roulette.back(0, 0, 10) == 360 && Roulette.back(Roulette.RED, 1, 10) == 20, "0 の時の外の枠は半分戻る");
        T.check(Roulette.BET_TICKS == 140 && SeatTable.BET_TICKS == 140 && PoolTable.BET_TICKS == 140, "受付は 7 秒");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rouletteRound(GameTestHelper helper) {
        TableSpot spot = spot(helper, TableSpot.Kind.ROULETTE, Roulette.COLS);
        RouletteTable game = new RouletteTable(spot);
        ServerLevel level = helper.getLevel();
        ServerPlayer p = player(helper, spot, "roulette_a", 1000), q = player(helper, spot, "roulette_b", 1000);
        // 賭ける: チップの枚数だけ払う。同じ枠は足される。最初の賭けで受付が始まる
        press(game, p, Roulette.rect(17));
        T.check(game.phase() == RouletteTable.BETTING && game.timer() == Roulette.BET_TICKS && Casino.coins(p) == 999 && game.on(p, 17) == 1, "数字に賭けられない");
        press(game, p, Roulette.rect(Roulette.CHIP));
        T.check(CasinoTables.chip(p) == 5, "チップの切替: " + CasinoTables.chip(p));
        press(game, p, Roulette.rect(Roulette.RED));
        press(game, p, Roulette.rect(Roulette.RED));
        T.check(game.on(p, Roulette.RED) == 10 && Casino.coins(p) == 989 && game.total(p) == 11, "外側の賭け");
        // 上限: 1 つの枠 100 枚・合計 500 枚
        chip(q, 50);
        for (int i = 0; i < 3; i++) press(game, q, Roulette.rect(Roulette.BLACK));
        T.check(game.on(q, Roulette.BLACK) == Roulette.ZONE_MAX && Casino.coins(q) == 900, "枠の上限: " + game.on(q, Roulette.BLACK));
        // 取り消し: 受付の間は自分の賭けが全部戻る(ほかの人の賭けはそのまま)
        press(game, q, Roulette.rect(Roulette.CLEAR));
        T.check(game.total(q) == 0 && Casino.coins(q) == 1000 && game.total(p) == 11 && game.phase() == RouletteTable.BETTING, "取り消し");
        // 全部の数字に 1 枚ずつ(必ず 36 枚戻る)と、偶数に 10 枚
        chip(q, 1);
        for (int n = 0; n <= 36; n++) press(game, q, Roulette.rect(n));
        chip(q, 10);
        press(game, q, Roulette.rect(Roulette.EVEN));
        T.check(Casino.coins(q) == 1000 - 47, "賭けた後のコイン: " + Casino.coins(q));
        // 締め切り(最初の賭けから 15 秒): 数字が決まり、払い戻しが足される。回っている間は賭けられない
        run(game, level, Roulette.BET_TICKS - 1);
        T.check(game.phase() == RouletteTable.BETTING, "早く締め切った");
        run(game, level, 1);
        int r = game.result();
        T.check(game.phase() == RouletteTable.SPINNING && r >= 0 && r <= 36, "締め切り: " + game.phase());
        long pWant = 989 + (r == 17 ? 36 : 0) + Roulette.back(Roulette.RED, r, 10), qWant = 953 + 36 + Roulette.back(Roulette.EVEN, r, 10);
        T.check(Casino.coins(p) == pWant && Casino.coins(q) == qWant, "払い戻し(出た数字 " + r + "): " + Casino.coins(p) + ", " + Casino.coins(q));
        press(game, p, Roulette.rect(3));
        T.check(Casino.coins(p) == pWant, "回っている間に賭けられた");
        // 結果を見せて、次の回へ
        run(game, level, Roulette.SPIN_TICKS);
        T.check(game.phase() == RouletteTable.RESULT, "結果の段にならない");
        run(game, level, Roulette.RESULT_TICKS);
        T.check(game.phase() == RouletteTable.IDLE && game.total(p) == 0, "次の回にならない");
        // 抜ける人の賭けは、受付の間なら戻る
        chip(p, 10);
        press(game, p, Roulette.rect(Roulette.LOW));
        game.logout(p);
        T.check(Casino.coins(p) == pWant && game.phase() == RouletteTable.IDLE, "抜けた人の賭けが戻らない");
        Casino.setCoins(p, 0);
        Casino.setCoins(q, 0);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void blackjackRound(GameTestHelper helper) {
        // 決まり: 絵札 10・A は 11 か 1、払い戻し
        int s = 0;
        List<Integer> bj = List.of(Deck52.card(14, s), Deck52.card(13, s)), twenty = List.of(Deck52.card(10, s), Deck52.card(12, s)), soft = List.of(Deck52.card(14, s), Deck52.card(6, s), Deck52.card(9, s)),
                bust = List.of(Deck52.card(10, s), Deck52.card(9, s), Deck52.card(5, s)), three21 = List.of(Deck52.card(7, s), Deck52.card(7, 1), Deck52.card(7, 2));
        T.check(Blackjack.total(bj) == 21 && Blackjack.natural(bj) && Blackjack.total(soft) == 16 && Blackjack.total(bust) == 24 && !Blackjack.natural(three21), "数え方");
        T.check(Blackjack.payout(10, bj, twenty) == 30 && Blackjack.payout(1, bj, twenty) == 3 && Blackjack.payout(10, bj, bj) == 10 && Blackjack.payout(10, three21, bj) == 0
                && Blackjack.payout(10, twenty, soft) == 20 && Blackjack.payout(10, twenty, twenty) == 10 && Blackjack.payout(10, bust, bust) == 0 && Blackjack.payout(10, soft, bust) == 20, "払い戻し");
        TableSpot spot = spot(helper, TableSpot.Kind.BLACKJACK, SeatZones.COLS);
        BlackjackTable game = new BlackjackTable(spot);
        ServerLevel level = helper.getLevel();
        ServerPlayer p = player(helper, spot, "bj_a", 1000), q = player(helper, spot, "bj_b", 1000);
        TableSpot.Kind k = TableSpot.Kind.BLACKJACK;
        // 1 回目: p(席 0)は 16 から引いて 21、q(席 2)は最初の 2 枚で 21。配り手は 16 から引いて 26
        chip(p, 10);
        chip(q, 5);
        press(game, p, SeatZones.rect(k, SeatZones.BET));
        press(game, q, SeatZones.rect(k, SeatZones.BET));   // 人の席には座れない
        press(game, q, SeatZones.rect(k, 2 * 8 + SeatZones.BET));
        press(game, p, SeatZones.rect(k, 8 + SeatZones.BET));   // 1 人 1 席
        T.check(game.sitter(0) == p && game.sitter(2) == q && game.sitter(1) == null && game.bet(0) == 10 && game.bet(2) == 5 && Casino.coins(p) == 990 && Casino.coins(q) == 995, "席に座れない");
        game.stack(Deck52.card(10, 0), Deck52.card(14, 1), Deck52.card(9, 2), Deck52.card(6, 0), Deck52.card(13, 1), Deck52.card(7, 2), Deck52.card(5, 3), Deck52.card(10, 3));
        run(game, level, SeatTable.BET_TICKS);
        T.check(game.phase() == SeatTable.PLAYING && game.turn() == 0 && game.state(2) == SeatTable.NATURAL && game.cards(0).size() == 2 && game.dealerCards().size() == 2, "配った後: " + game.phase());
        press(game, q, SeatZones.rect(k, SeatZones.HIT));   // 人の番は押せない
        T.check(game.cards(0).size() == 2, "人の番を押せた");
        press(game, p, SeatZones.rect(k, SeatZones.HIT));
        T.check(game.cards(0).size() == 3 && game.state(0) == SeatTable.STOOD && game.phase() == SeatTable.DEALER, "21 で止まらない");
        run(game, level, BlackjackTable.DEALER_STEP * 3);
        T.check(game.phase() == SeatTable.RESULT && Blackjack.total(game.dealerCards()) == 26 && game.outcome(0) == SeatTable.WIN && game.win(0) == 20 && game.win(2) == 15, "1 回目の結果: " + game.win(0) + ", " + game.win(2));
        T.check(Casino.coins(p) == 1010 && Casino.coins(q) == 1010, "1 回目のコイン: " + Casino.coins(p) + ", " + Casino.coins(q));
        run(game, level, SeatTable.RESULT_TICKS);
        T.check(game.phase() == SeatTable.IDLE && game.sitter(0) == null, "次の回にならない");
        // 2 回目: 倍(11 から 1 枚引いて 20、配り手 18)。賭けが倍になり、勝てば 4 倍ぶん戻る
        press(game, p, SeatZones.rect(k, SeatZones.BET));
        game.stack(Deck52.card(5, 0), Deck52.card(10, 1), Deck52.card(6, 0), Deck52.card(8, 1), Deck52.card(9, 2));
        run(game, level, SeatTable.BET_TICKS);
        press(game, p, SeatZones.rect(k, SeatZones.DOUBLE));
        T.check(game.bet(0) == 20 && game.cards(0).size() == 3 && Casino.coins(p) == 990 && game.phase() == SeatTable.DEALER, "倍にならない");
        run(game, level, BlackjackTable.DEALER_STEP * 2);
        T.check(game.phase() == SeatTable.RESULT && game.win(0) == 40 && Casino.coins(p) == 1030, "2 回目の結果: " + game.win(0));
        run(game, level, SeatTable.RESULT_TICKS);
        // 3 回目: 押さないと持ち時間で止まり、配り手が進めて終わる。受付の間の取り消しは賭けが戻る
        press(game, p, SeatZones.rect(k, SeatZones.BET));
        press(game, p, SeatZones.rect(k, SeatZones.CLEAR));
        T.check(Casino.coins(p) == 1030 && game.phase() == SeatTable.IDLE, "取り消し");
        press(game, p, SeatZones.rect(k, SeatZones.BET));
        game.stack(Deck52.card(10, 0), Deck52.card(10, 1), Deck52.card(8, 0), Deck52.card(9, 1));
        run(game, level, SeatTable.BET_TICKS + BlackjackTable.TURN_TICKS);
        T.check(game.phase() == SeatTable.DEALER && game.state(0) == SeatTable.STOOD, "持ち時間で止まらない: " + game.phase());
        run(game, level, BlackjackTable.DEALER_STEP * 2);
        T.check(game.phase() == SeatTable.RESULT && game.outcome(0) == SeatTable.LOSE && Casino.coins(p) == 1020, "3 回目の結果");
        run(game, level, SeatTable.RESULT_TICKS);
        // 4 回目: 12 から引いて 15、もう 1 枚で 25(バスト)。超えたらもう押せず、負け。配り手は引かずに開けるだけ
        press(game, p, SeatZones.rect(k, SeatZones.BET));
        game.stack(Deck52.card(10, 0), Deck52.card(10, 1), Deck52.card(2, 0), Deck52.card(6, 1), Deck52.card(3, 2), Deck52.card(10, 2), Deck52.card(4, 3));
        run(game, level, SeatTable.BET_TICKS);
        T.check(game.state(0) == SeatTable.ACTING && game.turn() == 0, "番にならない");
        press(game, p, SeatZones.rect(k, SeatZones.HIT));
        T.check(game.state(0) == SeatTable.ACTING && game.cards(0).size() == 3 && game.phase() == SeatTable.PLAYING && game.timer() == BlackjackTable.TURN_TICKS, "引いた後も番のまま");
        press(game, p, SeatZones.rect(k, SeatZones.HIT));
        T.check(game.state(0) == SeatTable.BUST && game.phase() == SeatTable.DEALER, "バストにならない: " + game.state(0));
        press(game, p, SeatZones.rect(k, SeatZones.HIT));
        T.check(game.cards(0).size() == 4, "バストの後に引けた");
        run(game, level, BlackjackTable.DEALER_STEP * 2);
        T.check(game.phase() == SeatTable.RESULT && game.dealerCards().size() == 2 && game.outcome(0) == SeatTable.LOSE && Casino.coins(p) == 1010, "4 回目の結果: " + Casino.coins(p));
        Casino.setCoins(p, 0);
        Casino.setCoins(q, 0);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pokerRules(GameTestHelper helper) {
        // 役の強さの順(弱い → 強い)
        int[][] hands = {
                {Deck52.card(14, 0), Deck52.card(12, 1), Deck52.card(9, 2), Deck52.card(5, 3), Deck52.card(3, 0)},
                {Deck52.card(4, 0), Deck52.card(4, 1), Deck52.card(9, 2), Deck52.card(5, 3), Deck52.card(3, 0)},
                {Deck52.card(4, 0), Deck52.card(4, 1), Deck52.card(9, 2), Deck52.card(9, 3), Deck52.card(3, 0)},
                {Deck52.card(4, 0), Deck52.card(4, 1), Deck52.card(4, 2), Deck52.card(9, 3), Deck52.card(3, 0)},
                {Deck52.card(14, 0), Deck52.card(2, 1), Deck52.card(3, 2), Deck52.card(4, 3), Deck52.card(5, 0)},
                {Deck52.card(14, 0), Deck52.card(2, 0), Deck52.card(9, 0), Deck52.card(4, 0), Deck52.card(5, 0)},
                {Deck52.card(4, 0), Deck52.card(4, 1), Deck52.card(4, 2), Deck52.card(9, 3), Deck52.card(9, 0)},
                {Deck52.card(4, 0), Deck52.card(4, 1), Deck52.card(4, 2), Deck52.card(4, 3), Deck52.card(9, 0)},
                {Deck52.card(10, 1), Deck52.card(11, 1), Deck52.card(12, 1), Deck52.card(13, 1), Deck52.card(14, 1)}};
        for (int i = 0; i < hands.length; i++) {
            T.check(PokerHands.category(PokerHands.score(hands[i])) == i, "役 " + i + " の判定: " + PokerHands.category(PokerHands.score(hands[i])));
            if (i > 0) T.check(PokerHands.score(hands[i]) > PokerHands.score(hands[i - 1]), "役 " + i + " が下の役より弱い");
        }
        // A-2-3-4-5 は 6 までの続きより弱い。同じ役は札で比べる
        int[] six = {Deck52.card(2, 0), Deck52.card(3, 1), Deck52.card(4, 2), Deck52.card(5, 3), Deck52.card(6, 0)};
        int[] pairK = {Deck52.card(13, 0), Deck52.card(13, 1), Deck52.card(9, 2), Deck52.card(5, 3), Deck52.card(3, 0)};
        T.check(PokerHands.score(six) > PokerHands.score(hands[4]) && PokerHands.score(pairK) > PokerHands.score(hands[1]), "同じ役の比べ方");
        // 払い戻し: 上の役で勝ち・同じ役で札が強い = 役の倍率(2026-11-27)、全く同じ = 賭けが戻る、それ以外は 0。役なしでは勝てない(役なしどうしで強い = 戻るだけ)
        int[] highA = {Deck52.card(14, 1), Deck52.card(13, 2), Deck52.card(9, 3), Deck52.card(5, 1), Deck52.card(3, 2)};
        T.check(PokerHands.payout(10, highA, hands[0]) == 10 && PokerHands.payout(10, hands[0], highA) == 0, "役なしどうし");
        T.check(PokerHands.payout(10, hands[3], hands[2]) == 30 && PokerHands.payout(10, pairK, hands[1]) == 20 && PokerHands.payout(10, hands[1], pairK) == 0
                && PokerHands.payout(10, hands[1], hands[1]) == 10 && PokerHands.payout(10, hands[0], hands[1]) == 0 && PokerHands.payout(10, hands[8], hands[7]) == 500
                && PokerHands.PAY[PokerHands.HIGH] == 0, "払い戻し");
        // 配り手の替え方: 組は残す、同じ印 4 枚は残す、何も無ければ J 以上
        boolean[] keep = PokerHands.hold(hands[1]);
        T.check(keep[0] && keep[1] && !keep[2] && !keep[3] && !keep[4], "組を残さない");
        keep = PokerHands.hold(new int[] {Deck52.card(2, 0), Deck52.card(7, 0), Deck52.card(9, 0), Deck52.card(13, 0), Deck52.card(4, 1)});
        T.check(keep[0] && keep[1] && keep[2] && keep[3] && !keep[4], "同じ印 4 枚を残さない");
        keep = PokerHands.hold(hands[0]);
        T.check(keep[0] && keep[1] && !keep[2] && !keep[3] && !keep[4], "J 以上を残さない");
        // 払い戻しの割合(客も配り手の替え方で 20 万回): 95〜99 %
        T.between(PokerHands.rtp(RandomSource.create(11L), 200000), 1.05, 1.15, "ポーカーの払い戻しの割合");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pokerRound(GameTestHelper helper) {
        TableSpot spot = spot(helper, TableSpot.Kind.POKER, SeatZones.COLS);
        PokerTable game = new PokerTable(spot);
        ServerLevel level = helper.getLevel();
        ServerPlayer p = player(helper, spot, "poker_a", 1000);
        TableSpot.Kind k = TableSpot.Kind.POKER;
        chip(p, 10);
        press(game, p, SeatZones.rect(k, 8 + SeatZones.BET));
        T.check(game.sitter(1) == p && Casino.coins(p) == 990 && game.phase() == SeatTable.BETTING, "席に座れない");
        // 配る順は 席 → 配り手 を 5 回。p = K K 3 7 9、配り手 = 2 5 8 J Q。替え札: p へ K 4 6(スリーカード)、配り手へ 2 3 9(役なし)
        game.stack(Deck52.card(13, 0), Deck52.card(2, 0), Deck52.card(13, 1), Deck52.card(5, 1), Deck52.card(3, 2), Deck52.card(8, 2), Deck52.card(7, 3), Deck52.card(11, 3), Deck52.card(9, 0), Deck52.card(12, 0),
                Deck52.card(13, 2), Deck52.card(4, 0), Deck52.card(6, 1), Deck52.card(2, 1), Deck52.card(3, 3), Deck52.card(9, 2));
        run(game, level, SeatTable.BET_TICKS);
        T.check(game.phase() == SeatTable.PLAYING && game.cards(1).size() == 5 && game.dealerCards().size() == 5 && game.timer() == PokerTable.DRAW_TICKS, "配った後: " + game.phase());
        // 捨てる札に印(もう一度押すと戻る)、決定で替える。1 人なのですぐ配り手の番
        for (int i : new int[] {2, 3, 4, 0, 0}) press(game, p, SeatZones.rect(k, 8 + SeatZones.CARD + i));
        press(game, p, SeatZones.rect(k, 8 + SeatZones.CONFIRM));
        T.check(game.phase() == SeatTable.DEALER && game.state(1) == SeatTable.STOOD && game.cards(1).get(0) == Deck52.card(13, 0) && game.cards(1).get(2) == Deck52.card(13, 2), "替えた後");
        run(game, level, PokerTable.SHOW_TICKS);
        int[] mine = game.cards(1).stream().mapToInt(Integer::intValue).toArray(), theirs = game.dealerCards().stream().mapToInt(Integer::intValue).toArray();
        T.check(PokerHands.category(PokerHands.score(mine)) == PokerHands.TRIPS && PokerHands.category(PokerHands.score(theirs)) == PokerHands.HIGH, "役: " + PokerHands.category(PokerHands.score(theirs)));
        T.check(game.phase() == SeatTable.RESULT && game.outcome(1) == SeatTable.WIN && game.win(1) == 30 && Casino.coins(p) == 1020, "結果: " + game.win(1));
        run(game, level, SeatTable.RESULT_TICKS);
        T.check(game.phase() == SeatTable.IDLE && game.sitter(1) == null, "次の回にならない");
        // 押さないと持ち時間で、印のまま替えて進む
        press(game, p, SeatZones.rect(k, SeatZones.BET));
        run(game, level, SeatTable.BET_TICKS + PokerTable.DRAW_TICKS + PokerTable.SHOW_TICKS);
        T.check(game.phase() == SeatTable.RESULT && game.outcome(0) != SeatTable.NONE, "持ち時間で進まない: " + game.phase());
        Casino.setCoins(p, 0);
        helper.succeed();
    }

    /** ③ 魔物レース・魔物の闘技: 枠、顔ぶれと倍率、1 回の流れ(賭ける → 締め切りで勝ちが決まり払い戻し → 見せる → 次の顔ぶれ)、進み方の筋。 */
    @GameTest(template = "empty")
    public static void poolTables(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (TableSpot.Kind kind : new TableSpot.Kind[] {TableSpot.Kind.RACE, TableSpot.Kind.ARENA}) {
            boolean race = kind == TableSpot.Kind.RACE;
            int n = PoolZones.options(kind), cols = race ? PoolZones.RACE_COLS : PoolZones.ARENA_COLS;
            T.check(n == (race ? 6 : 2), "賭ける相手の数");
            for (int z : new int[] {0, n - 1, PoolZones.CHIP, PoolZones.CLEAR}) {
                double[] r = PoolZones.rect(kind, z);
                T.check(PoolZones.zoneAt(kind, (r[0] + r[2]) / 2, (r[1] + r[3]) / 2) == z && r[0] >= 0 && r[2] <= cols && r[3] <= PoolZones.ROWS, kind + " の枠 " + z);
            }
            TableSpot spot = new TableSpot(91, kind, helper.absolutePos(new BlockPos(1, 2, 1)), Direction.NORTH, cols, PoolZones.ROWS);
            ServerPlayer p = player(helper, spot, race ? "race_a" : "arena_a", 1000);
            // 何回か回して、顔ぶれ・倍率・進み方・払い戻しを確かめる
            double back = 0;
            int turns = 0, late = 0, comebacks = 0;
            for (int round = 0; round < 40; round++) {
                PoolTable game = race ? new RaceTable(spot, RandomSource.create(100 + round)) : new ArenaTable(spot, RandomSource.create(200 + round));
                T.check(game.phase() == PoolTable.OPEN && game.entrants().length == n && game.winner() == -1, "顔ぶれが出ていない");
                double sum = 0;
                for (int i = 0; i < n; i++) {
                    sum += game.chance()[i];
                    for (int j = 0; j < i; j++) T.check(game.entrants()[i] != game.entrants()[j], "同じ魔物が 2 回出る");
                    // 倍率 = RETURN(0.98。2026-11-27)÷ 見込み(小数 1 桁で切り捨て。下限と上限の中)。見込みどおりなら払い戻しの割合は RETURN 以下
                    int want = (int) Math.floor(PoolTable.RETURN * 10 / game.chance()[i]);
                    T.check(game.odds10()[i] == Math.max(race ? 13 : 11, Math.min(race ? 150 : 80, want)), "倍率: " + game.odds10()[i] + " / " + want);
                    back += game.chance()[i] * game.odds10()[i] / 10.0 / n;
                }
                T.near(sum, 1.0, 1e-9, "見込みの合計");
                // 全部の相手に 10 枚ずつ賭ける: 勝った相手のぶんだけ、賭け × 倍率(切り捨て)が戻る
                Casino.setCoins(p, 1000);
                chip(p, 10);
                for (int i = 0; i < n; i++) press(game, p, PoolZones.rect(kind, i));
                T.check(game.phase() == PoolTable.BETTING && game.timer() == PoolTable.BET_TICKS && Casino.coins(p) == 1000 - 10L * n && game.total(p) == 10 * n, "賭けられない");
                if (round == 0) {
                    press(game, p, PoolZones.rect(kind, PoolZones.CLEAR));
                    T.check(Casino.coins(p) == 1000 && game.phase() == PoolTable.OPEN, "取り消し");
                    for (int i = 0; i < n; i++) press(game, p, PoolZones.rect(kind, i));
                }
                run(game, level, PoolTable.BET_TICKS);
                int w = game.winner();
                T.check(game.phase() == PoolTable.RUNNING && w >= 0 && w < n && Casino.coins(p) == 1000 - 10L * n + 10L * game.odds10()[w] / 10, "締め切りの払い戻し: " + Casino.coins(p));
                long after = Casino.coins(p);
                press(game, p, PoolZones.rect(kind, 0));
                T.check(Casino.coins(p) == after, "始まった後に賭けられた");
                int[] s = game.script();
                if (race) {
                    // 着順: 1 着が勝ち、全員が 1 回ずつ
                    boolean[] seen = new boolean[n];
                    for (int k = 0; k < n; k++) seen[s[k]] = true;
                    for (boolean b : seen) T.check(b, "着順に抜けがある");
                    T.check(s.length == n + 1 && s[0] == w, "1 着が勝ちでない");
                    // 逆転の多い走り(2026-11-27): 着順の時刻にちょうど着き、後ろへ戻らない。先頭が何度も替わり、1 着は半ばで先頭に居ない事が多い
                    for (int k = 0; k < n; k++) {
                        int lane = s[k], end = RaceTable.WIN_TICKS + k * RaceTable.GAP_TICKS;
                        T.near(com.mmmo.casino.table.RaceShow.progress(s, lane, end), 1.0, 1e-9, "着く時刻");
                        T.check(com.mmmo.casino.table.RaceShow.progress(s, lane, end - 1) < 1.0, "早く着いた");
                        double prev = 0;
                        for (int tt = 0; tt <= end; tt += 4) {
                            double pr = com.mmmo.casino.table.RaceShow.progress(s, lane, tt);
                            T.check(pr >= prev - 1e-12, "後ろへ戻った");
                            prev = pr;
                        }
                    }
                    int lead = -1;
                    for (int tt = 10; tt < RaceTable.WIN_TICKS; tt += 2) {
                        int now = com.mmmo.casino.table.RaceShow.leader(s, tt);
                        if (lead >= 0 && now != lead) turns++;
                        lead = now;
                    }
                    if (com.mmmo.casino.table.RaceShow.leader(s, RaceTable.WIN_TICKS / 2.0) != w) late++;
                } else {
                    // 殴り合い: 負ける側の体力が丁度 0 になり、勝つ側は残る。最後に殴るのは勝つ側
                    int[] hp = {ArenaTable.HP, ArenaTable.HP};
                    for (int hit : s) hp[1 - hit / 1000] -= hit % 1000;
                    T.check(hp[1 - w] == 0 && hp[w] >= 5 && s[s.length - 1] / 1000 == w && s.length >= 4 && s.length <= 25, "殴り合いの筋: " + hp[0] + ", " + hp[1] + " / " + s.length);
                    // 逆転の筋(2026-11-27): 勝つ側が体力 25 以下まで追い込まれてから勝つ
                    int[] h2 = {ArenaTable.HP, ArenaTable.HP};
                    int lowest = ArenaTable.HP;
                    for (int hit : s) {
                        h2[1 - hit / 1000] -= hit % 1000;
                        lowest = Math.min(lowest, h2[w]);
                    }
                    if (lowest <= ArenaTable.PINCH_HIGH) comebacks++;
                }
                int runTicks = game.timer();
                T.check(runTicks >= 100 && runTicks <= 600, "見せる長さ: " + runTicks);
                run(game, level, runTicks);
                T.check(game.phase() == PoolTable.RESULT, "結果の段にならない");
                run(game, level, PoolTable.RESULT_TICKS);
                T.check(game.phase() == PoolTable.OPEN && game.total(p) == 0 && game.winner() == -1 && game.script().length == 0, "次の顔ぶれにならない");
            }
            T.between(back / 40, 0.85, 0.981, kind + " の払い戻しの割合");
            if (race) T.check(turns >= 40 * 5 / 2 && late >= 40 / 2, "逆転が少ない: 先頭の替わり " + turns + " / 半ばで 1 着が先頭でない " + late);
            else T.check(comebacks >= 40 / 3, "闘技の逆転が少ない: " + comebacks);
            Casino.setCoins(p, 0);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void casinoTablesStand(GameTestHelper helper) {
        int y = MilfenLayout.CASINO_Y;
        BlockPos plaza = new BlockPos(MilfenLayout.CX, MilfenLayout.G + 1, MilfenLayout.CZ + 1);
        T.check(CasinoTables.ALL.size() == 10 && CasinoTables.ALL.get(8).kind() == TableSpot.Kind.MIMIC && CasinoTables.ALL.get(9).kind() == TableSpot.Kind.MIMIC
                && CasinoTables.ALL.get(8).cols() == com.mmmo.casino.table.MimicChests.COLS && CasinoTables.ALL.get(8).rows() == com.mmmo.casino.table.MimicChests.ROWS && CasinoTables.ALL.get(3).kind() == TableSpot.Kind.RACE && CasinoTables.ALL.get(3).cols() == PoolZones.RACE_COLS && CasinoTables.ALL.get(3).rows() == PoolZones.ROWS
                && CasinoTables.ALL.get(4).kind() == TableSpot.Kind.ARENA && CasinoTables.ALL.get(4).cols() == PoolZones.ARENA_COLS && CasinoTables.ALL.get(0).kind() == TableSpot.Kind.ROULETTE && CasinoTables.ALL.get(0).cols() == Roulette.COLS
                && CasinoTables.ALL.get(1).kind() == TableSpot.Kind.BLACKJACK && CasinoTables.ALL.get(2).kind() == TableSpot.Kind.POKER && CasinoTables.ALL.get(2).cols() == SeatZones.COLS, "机の並び");
        // 武器を持って右クリックしても、スキルでなく台・レバー・机が動く(「使う」を優先するブロックの印)
        var useFirst = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, Mmmo.id("use_before_heavy"));
        T.check(ModBlocks.CASINO_TABLE.get().defaultBlockState().is(useFirst) && ModBlocks.SLOT_MACHINE.get().defaultBlockState().is(useFirst)
                && ModBlocks.SLOT_LEVER.get().defaultBlockState().is(useFirst), "台・レバー・机が「使う」を優先するブロックに入っていない");
        // 2 階(依頼者の指示 2026-11-22): ルーレット・ブラックジャック・ポーカーは 2 階に 2 つずつ。魔物レース・闘技は 1 階の翼
        int upper = 0;
        for (TableSpot spot : CasinoTables.ALL) {
            boolean pool = spot.kind() == TableSpot.Kind.RACE || spot.kind() == TableSpot.Kind.ARENA;
            T.check(spot.origin().getY() == (pool ? y : MilfenLayout.CASINO_UPPER_Y), spot.kind() + " の階");
            if (!pool) upper++;
        }
        T.check(upper == 8, "2 階の机の数: " + upper);
        String[] dealers = {"gaston", "odette", "basil", "renard", "marco", "", "", ""};
        for (TableSpot spot : CasinoTables.ALL) {
            int ty = spot.origin().getY();
            // 机のブロックが全部あり、どのブロックからもその机が引ける。客の側(手前)に立てて、広場から歩ける
            for (int i = 0; i < spot.cols(); i++) {
                for (int j = 0; j < spot.rows(); j++) {
                    BlockPos cell = spot.origin().relative(spot.right(), i).relative(spot.facing(), j);
                    T.check(WorldShape.blockAt(cell.getX(), cell.getY(), cell.getZ()).is(ModBlocks.CASINO_TABLE.get()) && CasinoTables.at(cell) == spot, "机のブロックが無い: " + spot.kind() + " " + i + ", " + j);
                }
                BlockPos front = spot.origin().relative(spot.right(), i).relative(spot.facing(), -1);
                T.check(WorldShape.open(front.getX(), ty, front.getZ()) && Paths.walk(plaza, front.getX(), ty, front.getZ(), 0) >= 0, "机の前に立てない: " + spot.kind() + " " + i);
            }
            // 配り手は机の向こう(奥の隣)に立つ
            int[] d = MilfenLayout.CASINO_DEALERS[spot.index()];
            if (d == null) continue;   // 2 つ目の机には配り手を置かない
            int x = MilfenLayout.castleX(d[0]), z = MilfenLayout.castleZ(d[1]);
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + dealers[spot.index()] + ".json").getAsJsonObject();
            T.check(o.get("x").getAsInt() == x && o.get("y").getAsInt() == ty && o.get("z").getAsInt() == z, dealers[spot.index()] + " の場所が型と違う");
            T.check(WorldShape.open(x, ty, z), dealers[spot.index()] + " の立つ所が空いていない");
            double[] uv = spot.local(new net.minecraft.world.phys.Vec3(x + 0.5, ty, z + 0.5));
            T.check(uv[1] > spot.rows() && uv[1] < spot.rows() + 1 && uv[0] > 0 && uv[0] < spot.cols(), dealers[spot.index()] + " が机の向こうに居ない: " + uv[0] + ", " + uv[1]);
        }
        mimicRound(helper);
        helper.succeed();
    }

    /** 宝箱とミミック(依頼者の選択 2026-11-27): 決まり(倍率・揺れの見込み・枠)と、1 人ずつの進行(開ける・降りる・噛まれる・席を離れる)。 */
    private static void mimicRound(GameTestHelper helper) {
        for (int z = 0; z < MimicChests.ZONES; z++) {
            double[] r = MimicChests.rect(z);
            T.check(MimicChests.zoneAt((r[0] + r[2]) / 2, (r[1] + r[3]) / 2) == z && r[0] >= 0 && r[2] <= MimicChests.COLS && r[1] >= 0 && r[3] <= MimicChests.ROWS, "宝箱の枠 " + z);
        }
        // どこで降りても払い戻しの割合は RETURN(倍率 × 全部宝箱の見込み)。ミミックが多いほど倍率が高い
        for (int m : MimicChests.MIMICS) {
            double odds = 1;
            for (int k = 1; k <= MimicChests.COUNT - m; k++) {
                odds *= (MimicChests.COUNT - m - k + 1) / (double) (MimicChests.COUNT - k + 1);
                T.check(Math.abs(MimicChests.multiplier(k, m) * odds - MimicChests.RETURN) < 1e-9, "宝箱の倍率 " + m + " 匹 " + k + " 個");
            }
        }
        int[] mm = MimicChests.MIMICS;
        T.check(MimicChests.multiplier(1, mm[2]) > MimicChests.multiplier(1, mm[1]) && MimicChests.multiplier(1, mm[1]) > MimicChests.multiplier(1, mm[0]), "ミミックの数と倍率");
        T.check(MimicChests.reliability(2, 0.25) > MimicChests.reliability(1, 0.25) && MimicChests.reliability(1, 0.25) > MimicChests.reliability(0, 0.25), "揺れの強さとミミックの見込み");
        // 進行
        TableSpot ms = new TableSpot(91, TableSpot.Kind.MIMIC, helper.absolutePos(new BlockPos(1, 2, 1)), Direction.NORTH, MimicChests.COLS, MimicChests.ROWS);
        MimicTable g = new MimicTable(ms);
        ServerLevel level = helper.getLevel();
        ServerPlayer a = player(helper, ms, "mimic_a", 100), b = player(helper, ms, "mimic_b", 100);
        chip(a, 10);
        press(g, a, MimicChests.rect(0));
        g.rig(0xE0);   // ミミックは 5・6・7(最初は 3 匹。2026-12-17)
        T.check(g.phase() == MimicTable.OPENING && g.owner() == a && g.bet() == 10 && Casino.coins(a) == 90 && g.mimics() == 3, "宝箱を押して始まらない");
        press(g, b, MimicChests.rect(1));
        T.check(Casino.coins(b) == 100 && g.owner() == a, "遊んでいる机にほかの人が入れた");
        run(g, level, MimicChests.SUSPENSE_TICKS);
        T.check(g.phase() == MimicTable.PICK && g.opened() == 1, "宝箱が開かない: " + g.phase());
        press(g, a, MimicChests.rect(1));
        run(g, level, MimicChests.SUSPENSE_TICKS);
        T.check(g.opened() == 3, "2 つ目が開かない");
        press(g, a, MimicChests.rect(MimicChests.CASH));
        T.check(g.phase() == MimicTable.RESULT && g.win() == MimicChests.payout(10, 2, 3) && Casino.coins(a) == 90 + MimicChests.payout(10, 2, 3), "降りた時の払い戻し: " + Casino.coins(a));
        run(g, level, MimicChests.RESULT_TICKS);
        T.check(g.phase() == MimicTable.IDLE, "次の回にならない");
        // ミミックの数を変えてから始め、ミミックを開けると賭けを失う
        long had = Casino.coins(a);
        press(g, a, MimicChests.rect(MimicChests.MIMIC_BTN));
        T.check(g.mimics() == 4, "ミミックの数の切替");
        press(g, a, MimicChests.rect(7));
        g.rig(0x80);
        run(g, level, MimicChests.SUSPENSE_TICKS);
        T.check(g.phase() == MimicTable.RESULT && g.win() == 0 && Casino.coins(a) == had - 10, "ミミックで賭けを失わない");
        run(g, level, MimicChests.RESULT_TICKS);
        // 席を離れたら、開けた分で降りる
        had = Casino.coins(a);
        press(g, a, MimicChests.rect(0));
        g.rig(0x80);
        run(g, level, MimicChests.SUSPENSE_TICKS);
        var c = ms.center();
        a.setPos(c.x, c.y, c.z + 30);
        g.tick(level);
        T.check(g.phase() == MimicTable.RESULT && Casino.coins(a) == had - 10 + MimicChests.payout(10, 1, 4), "席を離れても降りない: " + Casino.coins(a));
        Casino.setCoins(a, 0);
        Casino.setCoins(b, 0);
    }
}
