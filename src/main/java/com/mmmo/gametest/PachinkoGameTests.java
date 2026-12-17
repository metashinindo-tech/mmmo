package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.casino.Casino;
import com.mmmo.casino.pachinko.Pachinko;
import com.mmmo.casino.pachinko.PachinkoBlock;
import com.mmmo.casino.pachinko.PinballBoard;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.world.MilfenLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * ピンボール(依頼者の指示 2026-11-26「パチンコはピンボールに変えて」。名前はパチンコのまま): 盤面の決まり(同じ種と入力なら同じ動き・発射・フリッパー・玉を失う)、
 * 自動の打ち手で測る払い戻しの割合、台で遊ぶ流れ(コインを払う → 入力 → サーバーが同じ計算で進める → 点数をコインに)、台の場所。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class PachinkoGameTests {

    /** 人に近い自動の打ち手(反応の遅れ REACT 刻み・見逃し MISS)。st は打ち手の覚え(長さ 5)。 */
    static int bot(PinballBoard.Game g, int[] st, java.util.Random r, int react, double miss) {
        int in = 0;
        if (PinballBoard.ready(g)) {
            if (st[0] == 0) st[0] = (int) ((0.55 + 0.45 * r.nextDouble()) * 20 * PinballBoard.SUB);
            if (g.charge < st[0]) in |= 2;
            else st[0] = 0;
            return in;
        }
        for (int side = 0; side < 2; side++) {
            double px = side == 0 ? PinballBoard.FLIP_PX : 2 * PinballBoard.CX - PinballBoard.FLIP_PX;
            boolean near = false;
            for (PinballBoard.Ball b : g.balls) {
                if (!b.live) continue;
                double dx = (b.x - px) * (side == 0 ? 1 : -1);
                near |= dx > -0.5 && dx < PinballBoard.FLIP_LEN + 1.0 && b.y < PinballBoard.FLIP_PY + 3.5 && b.y > -0.5 && b.vy < 2;
            }
            int k = 1 + side * 2;
            if (st[k + 1] > 0) {
                st[k + 1]--;
                in |= 1 << side;
                continue;
            }
            if (near && st[k] == 0) st[k] = r.nextDouble() < miss ? -1 : g.t + react;
            if (!near && st[k] != 0 && g.t > Math.abs(st[k]) + 200) st[k] = 0;
            if (st[k] > 0 && g.t >= st[k]) {
                st[k + 1] = 90;
                st[k] = -g.t;
                in |= 1 << side;
            }
        }
        return in;
    }

    /** n 回遊んだ払い戻しの割合(bot = false なら何もしない: 発射は自動で出るのを待つ)。 */
    static double rtp(int n, boolean bot, long seed) {
        java.util.Random r = new java.util.Random(seed);
        long paid = 0;
        for (int k = 0; k < n; k++) {
            PinballBoard.Game g = PinballBoard.start(r.nextLong());
            int[] st = new int[5];
            for (int i = 0; i < 20 * PinballBoard.SUB * 60 * 10 && !g.over; i++) PinballBoard.step(g, bot ? bot(g, st, r, 48, 0.1) : 0);
            T.check(g.over, "10 分で終わらない");
            paid += PinballBoard.payout(g.score);
        }
        return paid / (double) (n * PinballBoard.GAME_COINS);
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void pinballBoard(GameTestHelper helper) {
        // 物は盤面の中
        for (double[] w : PinballBoard.WALLS) T.check(w[0] >= 0 && w[2] >= 0 && w[0] <= PinballBoard.W && w[2] <= PinballBoard.W && w[1] <= PinballBoard.H && w[3] <= PinballBoard.H, "壁が盤面の外");
        for (double[] b : PinballBoard.BUMPERS) T.check(b[0] - b[2] > 0 && b[0] + b[2] < PinballBoard.LANE_IN && b[1] + b[2] < PinballBoard.H, "バンパーが盤面の外");
        // フリッパーの先どうしの隙間は玉が通る(休み)、上げると塞がる側へ動く
        PinballBoard.Game g0 = PinballBoard.start(1);
        double[] l = PinballBoard.tip(g0, 0), rt = PinballBoard.tip(g0, 1);
        T.check(rt[0] - l[0] - 2 * PinballBoard.FLIP_R > 2 * PinballBoard.BALL, "フリッパーの間を玉が通らない: " + (rt[0] - l[0]));
        // 発射: 溜め切って離すと遊ぶ所へ出る。溜めずに待つと自動で出る
        PinballBoard.Game g = PinballBoard.start(7);
        T.check(PinballBoard.ready(g), "最初の玉が通路に無い");
        for (int i = 0; i < PinballBoard.CHARGE_SUB; i++) PinballBoard.step(g, 2);
        PinballBoard.step(g, 0);
        T.check(g.launches == 1 && g.balls[0].vy > PinballBoard.LAUNCH_MAX - 1, "離しても飛ばない: " + g.balls[0].vy);
        boolean out = false;
        for (int i = 0; i < 3 * 20 * PinballBoard.SUB && !out; i++) {
            PinballBoard.step(g, 0);
            out = g.balls[0].inPlay && g.balls[0].x < PinballBoard.LANE_IN - 1;
        }
        T.check(out, "溜め切った玉が遊ぶ所へ出ない");
        PinballBoard.Game idle = PinballBoard.start(8);
        for (int i = 0; i <= PinballBoard.LAUNCH_WAIT_SUB + 1; i++) PinballBoard.step(idle, 0);
        T.check(idle.launches == 1, "待っても自動で出ない");
        // フリッパー: 上げた左のフリッパーの上に落ちた玉は上へ跳ぶ
        PinballBoard.Game f = PinballBoard.start(9);
        PinballBoard.Ball fb = place(f, PinballBoard.FLIP_PX + 2.5, PinballBoard.FLIP_PY + 1.2, 0, -5);
        double best = -99;
        for (int i = 0; i < 40; i++) {
            PinballBoard.step(f, PinballBoard.LEFT);
            best = Math.max(best, fb.vy);
        }
        T.check(best > 20, "フリッパーで打ち返せない: " + best);
        // 同じ種と入力なら同じ動き(サーバーの計算とクライアントの計算が一致する)
        PinballBoard.Game a = PinballBoard.start(123), b = PinballBoard.start(123);
        java.util.Random ra = new java.util.Random(5), rb = new java.util.Random(5);
        int[] sa = new int[5], sb = new int[5];
        for (int i = 0; i < 20 * PinballBoard.SUB * 120 && !a.over; i++) {
            PinballBoard.step(a, bot(a, sa, ra, 48, 0.1));
            PinballBoard.step(b, bot(b, sb, rb, 48, 0.1));
        }
        T.check(a.score == b.score && a.t == b.t && a.balls[0].x == b.balls[0].x && a.balls[0].y == b.balls[0].y, "同じ種と入力で動きが違う");
        // 1 回の払い戻しには上限がある(2026-11-26 の総点検)
        T.check(PinballBoard.payout(1_000_000_000L) == PinballBoard.MAX_PAYOUT && PinballBoard.payout(PinballBoard.SCORE_PER_COIN * 3L) == 3, "払い戻しの上限");
        // 払い戻しの割合: 人に近い打ち手 50〜110 %、何もしなければ打ち手の半分より低い
        double played = rtp(400, true, 11), none = rtp(200, false, 12);
        T.between(played, 0.5, 1.1, "打ち手の払い戻しの割合");
        T.check(none < played * 0.5, "何もしなくても払い戻しが多い: " + none + " / " + played);
        helper.succeed();
    }

    /** 1 つ目の玉を遊ぶ所の (x, y) に置く。 */
    static PinballBoard.Ball place(PinballBoard.Game g, double x, double y, double vx, double vy) {
        PinballBoard.Ball b = g.balls[0];
        b.inPlay = true;
        b.x = b.px = x;
        b.y = b.py = y;
        b.vx = vx;
        b.vy = vy;
        return b;
    }

    static boolean saw(PinballBoard.Game g, int kind) {
        for (int i = 0; i < Math.min(g.evSeq, PinballBoard.EV_MAX); i++) if (g.evKind[i] == kind) return true;
        return false;
    }

    /** 作り込み(依頼者の指示 2026-11-26「もっと凝って操作気持ちよくして」): ボールセーブ・マルチボール・キックバック・揺らしと TILT・レーン・魔物とボス。 */
    @GameTest(template = "empty")
    public static void pinballFeatures(GameTestHelper helper) {
        // ボールセーブ: 発射の直後に落ちた玉は通路へ戻り、玉は減らない
        PinballBoard.Game s = PinballBoard.start(21);
        for (int i = 0; i < 100; i++) PinballBoard.step(s, PinballBoard.RIGHT);
        PinballBoard.step(s, 0);
        place(s, PinballBoard.CX, 0.0, 0, -20);
        for (int i = 0; i < 20; i++) PinballBoard.step(s, 0);
        T.check(saw(s, PinballBoard.EV_SAVE) && s.ballsLeft == PinballBoard.BALLS && PinballBoard.ready(s), "ボールセーブで戻らない");
        // セーブが切れた後に落ちると玉を 1 つ失う
        s.saveUntil = 0;
        place(s, PinballBoard.CX, 0.0, 0, -20);
        for (int i = 0; i < 20; i++) PinballBoard.step(s, 0);
        T.check(s.ballsLeft == PinballBoard.BALLS - 1 && s.ball == 2, "落ちても玉が減らない");
        // マルチボール: 光った穴に入るとジャックポット、吐き出す時にもう 1 つ玉が出る。魔物は生き返る
        PinballBoard.Game m = PinballBoard.start(22);
        m.bossLit = true;
        m.hp[0] = 0;
        place(m, PinballBoard.SAUCER_X, PinballBoard.SAUCER_Y, 0, 0);
        PinballBoard.step(m, 0);
        T.check(m.jackpots == 1 && m.score >= PinballBoard.JACKPOT && m.hp[0] == PinballBoard.MONSTER_HP && saw(m, PinballBoard.EV_MULTIBALL), "ジャックポットにならない");
        for (int i = 0; i < PinballBoard.SAUCER_HOLD_SUB + 2; i++) PinballBoard.step(m, 0);
        T.check(m.multiball && m.liveBalls() == 2, "マルチボールにならない: " + m.liveBalls());
        // マルチボール中は 1 つ落ちても玉は減らない
        place(m, PinballBoard.CX, 0.0, 0, -20);
        for (int i = 0; i < 20; i++) PinballBoard.step(m, 0);
        T.check(!m.multiball && m.liveBalls() == 1 && m.ballsLeft == PinballBoard.BALLS && m.balls[0].live, "マルチボールの終わりで玉が減った");
        // キックバック: 左の外の通り道に落ちた玉を打ち返す(1 回だけ)
        PinballBoard.Game k = PinballBoard.start(23);
        k.kickback = true;
        PinballBoard.Ball kb = place(k, 1.0, 6.0, 0, -15);
        PinballBoard.step(k, 0);
        T.check(kb.vy > PinballBoard.KICKBACK - 5 && !k.kickback && saw(k, PinballBoard.EV_KICKBACK), "キックバックしない");
        // 揺らす: 玉が跳ねる。続けて揺らすと TILT で、フリッパーが上がらない
        PinballBoard.Game n = PinballBoard.start(24);
        PinballBoard.Ball nb = place(n, PinballBoard.CX, 9.0, 0, 0);
        PinballBoard.step(n, PinballBoard.NUDGE);
        T.check(nb.vy > 5, "揺らしても跳ねない: " + nb.vy);
        PinballBoard.step(n, 0);
        PinballBoard.step(n, PinballBoard.NUDGE);
        PinballBoard.step(n, 0);
        PinballBoard.step(n, PinballBoard.NUDGE);
        T.check(n.tilted && saw(n, PinballBoard.EV_TILT), "揺らしすぎても TILT にならない");
        for (int i = 0; i < 40; i++) PinballBoard.step(n, PinballBoard.LEFT);
        T.check(n.angL == PinballBoard.FLIP_REST, "TILT でもフリッパーが上がる");
        // レーン: 上から通ると灯る。フリッパーを押すと灯りがずれる。3 本でキックバック
        PinballBoard.Game l = PinballBoard.start(25);
        place(l, PinballBoard.LANE_XS[0], PinballBoard.LANE_LINE_Y + 0.05, 0, -20);
        PinballBoard.step(l, 0);
        T.check(l.lanes == 1, "レーンが灯らない: " + l.lanes);
        PinballBoard.step(l, PinballBoard.RIGHT);
        T.check(l.lanes == 2, "右のフリッパーで灯りが右へずれない: " + l.lanes);
        PinballBoard.step(l, 0);
        PinballBoard.step(l, PinballBoard.LEFT);
        T.check(l.lanes == 1, "左のフリッパーで灯りが左へずれない: " + l.lanes);
        l.lanes = 3;
        place(l, PinballBoard.LANE_XS[2], PinballBoard.LANE_LINE_Y + 0.05, 0, -20);
        PinballBoard.step(l, PinballBoard.LEFT);
        T.check(l.kickback && l.lanes == 0 && l.saveUntil > l.t, "3 本揃ってもキックバックが点かない");
        // 魔物: 当てると体力が減り、3 体とも倒すと穴が光る
        PinballBoard.Game b = PinballBoard.start(26);
        b.hp[0] = 1;
        b.hp[1] = 0;
        b.hp[2] = 0;
        double[] c = PinballBoard.BUMPERS[0];
        place(b, c[0] - c[2] - PinballBoard.BALL - 0.1, c[1], 30, 0);
        for (int i = 0; i < 10 && b.hp[0] > 0; i++) PinballBoard.step(b, 0);
        T.check(b.hp[0] == 0 && b.bossLit && saw(b, PinballBoard.EV_MONSTER) && saw(b, PinballBoard.EV_BOSS), "魔物を倒してもボスが出ない");
        helper.succeed();
    }

    /** 台で遊ぶ: コインを払って始める・1 台に 1 人・入力はサーバーの計算に入る・終わると点数をコインに・離れるとその時の点数で終わる。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void pinballPlay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = Pachinko.SPOTS.get(0).origin();
        ServerPlayer p = T.fakePlayer(helper, "pinball_a"), q = T.fakePlayer(helper, "pinball_b");
        for (ServerPlayer x : new ServerPlayer[] {p, q}) {
            x.setPos(origin.getX() + 1.5, origin.getY(), origin.getZ() + 0.5);
            Casino.setCoins(x, 0);
        }
        long now = level.getGameTime();
        // コインが足りなければ始まらない
        T.check(!Pachinko.use(p, origin, now) && Pachinko.game(origin) == null, "コインなしで始まった");
        Casino.setCoins(p, 25);
        T.check(Pachinko.use(p, origin, now) && Pachinko.game(origin) != null && Casino.coins(p) == 25 - PinballBoard.GAME_COINS, "始まらない: " + Casino.coins(p));
        T.check(Pachinko.use(p, origin, now) && Casino.coins(p) == 25 - PinballBoard.GAME_COINS, "遊んでいる間に押してコインが減った");
        // 1 台に 1 人
        Casino.setCoins(q, 25);
        T.check(!Pachinko.use(q, origin, now) && Pachinko.user(origin) == p && Casino.coins(q) == 25, "人の台で始まった");
        // 入力: 右を 1 秒溜めて離す(刻み 0〜320 押す)。サーバーは届いた所まで進め、同じ入力の純関数の計算と一致する
        long seed = Pachinko.seed(origin);
        int full = PinballBoard.CHARGE_SUB;
        Pachinko.input(p, origin, new int[] {0, 2, full, 0}, full + PinballBoard.SUB, now + 21);
        Pachinko.tick(level, origin, now + 21);
        PinballBoard.Game want = PinballBoard.start(seed);
        for (int i = 0; i < full + PinballBoard.SUB; i++) PinballBoard.step(want, i < full ? 2 : 0);
        PinballBoard.Game got = Pachinko.game(origin);
        T.check(got != null && got.t == want.t && got.launches == 1 && got.balls[0].x == want.balls[0].x && got.balls[0].y == want.balls[0].y, "サーバーの計算が入力と合わない");
        // 過ぎた刻みの入力は受け付けない
        Pachinko.input(p, origin, new int[] {5, 1}, full + PinballBoard.SUB, now + 22);
        Pachinko.tick(level, origin, now + 22);
        T.check(Pachinko.game(origin).angL == PinballBoard.FLIP_REST, "過ぎた刻みの入力が入った");
        // 入力が来なくなっても、遅れの上限を過ぎた所からは押していないものとして進み、玉を全部失うと終わってコインになる
        long t = now + 22;
        while (Pachinko.game(origin) != null && t < now + 20 * 60 * 10) Pachinko.tick(level, origin, t += 20);
        long[] last = Pachinko.last(origin);
        T.check(Pachinko.game(origin) == null && last[0] >= 0 && last[1] == PinballBoard.payout(last[0]) && Casino.coins(p) == 25 - PinballBoard.GAME_COINS + last[1],
                "終わった時のコイン: " + Casino.coins(p) + " / " + last[0] + " 点");
        // もう 1 回始めて、離れるとその時の点数で終わる(台が空く)
        long before = Casino.coins(p);
        T.check(Pachinko.use(p, origin, t), "2 回目が始まらない");
        p.setPos(origin.getX() + 0.5 + Casino.SLOT_REACH + 3, origin.getY(), origin.getZ() + 0.5);
        Pachinko.tick(level, origin, t + 1);
        T.check(Pachinko.game(origin) == null && Pachinko.user(origin) == null && Casino.coins(p) == before - PinballBoard.GAME_COINS + Pachinko.last(origin)[1], "離れても終わらない");
        T.check(Pachinko.use(q, origin, t + 2) && Pachinko.user(origin) == q, "空いた台が使えない");
        Pachinko.tick(level, origin, t + 3);
        q.setPos(origin.getX() + 0.5 + Casino.SLOT_REACH + 3, origin.getY(), origin.getZ() + 0.5);
        Pachinko.tick(level, origin, t + 4);
        for (ServerPlayer x : new ServerPlayer[] {p, q}) Casino.setCoins(x, 0);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void pachinkoStands(GameTestHelper helper) {
        int y = MilfenLayout.CASINO_Y;
        BlockPos plaza = new BlockPos(MilfenLayout.CX, MilfenLayout.G + 1, MilfenLayout.CZ + 1);
        T.check(Pachinko.SPOTS.size() == 6, "パチンコ台の数: " + Pachinko.SPOTS.size());
        var useFirst = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, Mmmo.id("use_before_heavy"));
        T.check(ModBlocks.PACHINKO.get().defaultBlockState().is(useFirst), "パチンコ台が「使う」を優先するブロックに入っていない");
        for (Pachinko.Spot spot : Pachinko.SPOTS) {
            BlockPos o = spot.origin();
            T.check(o.getY() == y, "台の高さ");
            var right = spot.facing().getCounterClockWise();
            for (int part = 0; part < 4; part++) {
                // 4 つの部分が揃い、どれからも左下のブロックが引ける
                BlockPos at = o.relative(right, part & 1).above(part >> 1);
                var state = WorldShape.blockAt(at.getX(), at.getY(), at.getZ());
                T.check(state.is(ModBlocks.PACHINKO.get()) && state.getValue(PachinkoBlock.PART) == part && state.getValue(HorizontalDirectionalBlock.FACING) == spot.facing(), "パチンコ台の部分が無い: " + at + " " + part);
                T.check(PachinkoBlock.origin(state, at).equals(o), "台の場所が引けない: " + at);
            }
            // 正面(2 ブロック分)に立てて、広場から歩ける
            for (int i = 0; i < 2; i++) {
                BlockPos front = o.relative(right, i).relative(spot.facing());
                T.check(WorldShape.open(front.getX(), y, front.getZ()) && Paths.walk(plaza, front.getX(), front.getZ(), 0) >= 0, "パチンコ台の前に立てない: " + front);
            }
        }
        helper.succeed();
    }
}
