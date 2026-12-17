package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestRunner;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Lv30 から必要経験値が 1 レベルごとに 8% ずつ積み重なって重くなる(依頼者の指示 2026-12-18「30 レベルからかなり重くして」→「毎レベル +8%」)。
 * 依頼・発見・襲撃・灰都の主の経験値は重さを掛けない(依頼者の決定「全部増やさない」)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExpCurveGameTests {

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void expHeavyFromThirty(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        for (int lv = 1; lv < Baseline.HEAVY_FROM; lv++) T.check(Baseline.expToNext(d, lv) == Math.round(Baseline.expBase(d, lv)), "Lv" + lv + " が重くなった");
        T.check(Math.abs(Baseline.expToNext(d, 30) - Baseline.expBase(d, 30) * 1.08) <= 1, "Lv30 の重さ: " + Baseline.expToNext(d, 30));
        T.check(Math.abs(Baseline.expToNext(d, 59) - Baseline.expBase(d, 59) * Math.pow(1.08, 30)) <= 1, "Lv59 の重さ: " + Baseline.expToNext(d, 59));
        // 同じレベルの雑魚を倒す数: Lv59 は Lv30 の 2 倍より多い(前は約 1.8 倍)、Lv40 は Lv30 の 2 倍以上
        double k30 = Baseline.expToNext(d, 30) / Baseline.mobExp(d, com.mmmo.core.balance.MobRole.MINION, 30);
        double k40 = Baseline.expToNext(d, 40) / Baseline.mobExp(d, com.mmmo.core.balance.MobRole.MINION, 40);
        double k59 = Baseline.expToNext(d, 59) / Baseline.mobExp(d, com.mmmo.core.balance.MobRole.MINION, 59);
        T.check(k40 > k30 * 2 && k59 > k40 * 4, "倒す数: " + k30 + " " + k40 + " " + k59);
        T.check(Baseline.expToNext(d, d.levelCap()) == 0 && Baseline.expBase(d, d.levelCap()) == 0, "上限");
        // 依頼の経験値は重さを掛けない
        int checked = 0;
        for (QuestDef q : QuestDefs.LOADER.all().values()) {
            if (q.level() < Baseline.HEAVY_FROM || q.expRatio() <= 0) continue;
            long want = Math.round(Baseline.expBase(Math.min(q.level(), d.levelCap() - 1)) * q.expRatio());
            T.check(QuestRunner.rewardExp(q) == want, "依頼の経験値に重さが掛かった: " + q.level());
            checked++;
        }
        T.check(checked > 0, "Lv30 以上の依頼が無い");
        T.check(com.mmmo.mob.AshvelBossExp.exp(55) == Baseline.expBase(55) * com.mmmo.mob.AshvelBossExp.SHARE, "灰都の主の経験値に重さが掛かった");
        helper.succeed();
    }
}
