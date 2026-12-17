package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.casino.Casino;
import com.mmmo.casino.SlotShow;
import com.mmmo.casino.Slots;
import com.mmmo.casino.WinTier;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** カジノの演出(依頼者の指示 2026-11-26「射幸心を煽るように」): リーチの長さ・当たりの段。払い戻しは変わらない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CasinoFxGameTests {

    private CasinoFxGameTests() {}

    /** スロットのリーチは 3 つ目がゆっくり止まるので、次に回せるまでが長い(強いリーチはもっと長い)。払い戻しはリーチでも同じ。 */
    @GameTest(template = "empty", timeoutTicks = 260)
    public static void slotReachTakesLonger(GameTestHelper helper) {
        T.check(Slots.reach(1, 2) == 0 && Slots.reach(2, 2) == 1 && Slots.reach(Slots.STRONG_REACH_FROM, Slots.STRONG_REACH_FROM) == 2, "リーチの段");
        T.check(Slots.spinTicks(1, 2) == Slots.SPIN_TICKS && Slots.SPIN_TICKS < Slots.REACH_TICKS && Slots.REACH_TICKS < Slots.STRONG_REACH_TICKS, "リーチの長さ");
        ServerPlayer p = T.fakePlayer(helper, "casino_reach");
        BlockPos a = helper.absolutePos(new BlockPos(1, 2, 1));
        p.setPos(a.getX() + 1.5, a.getY(), a.getZ() + 1.5);
        Casino.setCoins(p, 100);
        int top = Slots.SYMBOLS.length - 1;
        Casino.FORCED.put(p.getUUID(), new int[] {top, top, 0});
        int[] got = Casino.useLever(p, a);
        T.check(got != null && got[0] == top && got[1] == top && got[2] == 0 && Casino.coins(p) == 100 - Slots.BETS[0] + (long) Slots.BETS[0] * Slots.PAY2[top],
                "強いリーチの払い戻し: " + Casino.coins(p));
        // 結果が出るまでの長さは演出の脚本(SlotShow)で決まる。リーチなので少なくともリーチの長さ(2026-11-27)
        int show = Casino.slotShow(a), len = SlotShow.ticks(show);
        T.check(SlotShow.develop(show) >= SlotShow.REACH && len >= Slots.REACH_TICKS, "リーチの演出にならない: " + show);
        helper.runAfterDelay(len - 1, () -> T.check(Casino.useLever(p, a) == null, "リーチの間に回せた"));
        helper.runAfterDelay(len + 1, () -> {
            T.check(Casino.useLever(p, a) != null, "リーチの後に回せない");
            Casino.setCoins(p, 0);
            helper.succeed();
        });
    }

    /** 当たりの段(2026-11-26 にパチンコはピンボールへ置き換え。パチンコのリーチの確かめは消した)。 */
    @GameTest(template = "empty")
    public static void winTiers(GameTestHelper helper) {
        int boss = Slots.SYMBOLS.length - 1;
        T.check(WinTier.of(0, 5) == WinTier.NONE && WinTier.of(5, 5) == WinTier.SMALL && WinTier.of(5L * WinTier.BIG_TIMES, 5) == WinTier.BIG
                && WinTier.of(5L * WinTier.JACKPOT_TIMES, 5) == WinTier.JACKPOT, "当たりの段");
        int bet = Slots.BETS[0];
        T.check(WinTier.slot(0, 0, 0, (long) bet * Slots.PAY3[0], bet) == WinTier.BIG
                && WinTier.slot(boss - 1, boss - 1, boss - 1, (long) bet * Slots.PAY3[boss - 1], bet) == WinTier.JACKPOT
                && WinTier.slot(boss - 1, boss - 1, 0, (long) bet * Slots.PAY2[boss - 1], bet) == WinTier.SMALL
                && WinTier.slot(boss, boss, 0, (long) bet * Slots.PAY2[boss], bet) == WinTier.BIG, "スロットの段");
        // 演出の脚本(2026-11-27): 色・発展が上がるほど当たりの見込みが上がる。虹は当たりだけ。リーチは左の 2 つが揃った時だけ。長さは発展とフリーズで決まる
        StringBuilder log = new StringBuilder();
        for (int[][] table : new int[][][] {SlotShow.NOTICE, SlotShow.DEVELOP, SlotShow.CUTIN}) {
            double prev = -1;
            for (int v = 1; v < table[0].length; v++) {
                double r = SlotShow.reliability(table, v);
                log.append(String.format(" %.3f", r));
                T.check(r > prev, "信頼度が上がらない: " + v + " " + r + " / " + prev);
                prev = r;
            }
            log.append(" |");
        }
        T.check(SlotShow.reliability(SlotShow.NOTICE, SlotShow.RAINBOW) == 1.0 && SlotShow.reliability(SlotShow.CUTIN, SlotShow.RAINBOW) == 1.0 && SlotShow.reliability(SlotShow.FREEZE) == 1.0, "虹とフリーズが確定でない");
        T.check(SlotShow.reliability(SlotShow.SWARM) > SlotShow.reliability(SlotShow.DEVELOP, SlotShow.REACH), "群予告で見込みが上がらない");
        log.append(String.format(" swarm %.3f", SlotShow.reliability(SlotShow.SWARM)));
        com.mmmo.Mmmo.LOGGER.info("SLOTSHOW reliability{}", log);
        net.minecraft.util.RandomSource rnd = net.minecraft.util.RandomSource.create(5L);
        for (int i = 0; i < 2000; i++) {
            int a = rnd.nextInt(Slots.SYMBOLS.length), b = rnd.nextInt(Slots.SYMBOLS.length), c = rnd.nextInt(Slots.SYMBOLS.length);
            int show = SlotShow.plan(a, b, c, rnd);
            T.check((SlotShow.develop(show) > 0) == (a == b), "リーチの有無が出目と合わない");
            T.check(SlotShow.develop(show) > 0 || (!SlotShow.swarm(show) && SlotShow.cutin(show) == 0), "リーチ無しで群・カットイン");
            T.check(a == b && b == c || (SlotShow.notice(show) < SlotShow.RAINBOW && SlotShow.cutin(show) < SlotShow.RAINBOW && !SlotShow.freeze(show)), "外れで虹・フリーズ");
            T.check(SlotShow.ticks(show) == SlotShow.pre(show) + SlotShow.DEVELOP_TICKS[SlotShow.develop(show)], "長さ");
        }
        helper.succeed();
    }
}
