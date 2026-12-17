package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.AshvelBossExp;
import com.mmmo.mob.kinds.SunkenAshKing;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestRunner;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 総点検の直し(依頼者の決定 2026-12-01): 灰に沈む王はレベル差の報酬の減りを掛けない。上限以上のレベルの依頼の経験値は 0 でない。
 * 灰都は狩場が無いので、Lv50 → 60 の約 4.5 割を終章の依頼、残りの大半を灰都の主(10 回ほど)で賄う。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AshvelExpGameTests {

    @GameTest(template = "empty", timeoutTicks = 60, batch = "ashvel_exp")
    public static void ashvelExpBudget(GameTestHelper helper) {
        int cap = Baseline.data().levelCap();
        long need = 0;
        // 後半の重さ(Lv30 から毎レベル +8%。2026-12-18)は依頼と主の経験値に掛けない(依頼者の決定「全部増やさない」)。ここは重さを掛ける前の必要経験値で見る
        for (int lv = 50; lv < 60; lv++) need += Math.round(Baseline.expBase(lv));
        long quests = 0;
        for (var e : QuestDefs.LOADER.all().entrySet()) {
            QuestDef d = e.getValue();
            if (d.chapter() != 5) continue;
            long x = QuestRunner.rewardExp(d);
            T.check(x > 0, "終章の依頼の経験値が 0: " + e.getKey());
            quests += x;
        }
        T.check(quests > need * 0.4 && quests < need * 0.8, "終章の依頼の経験値 " + quests + " / " + need);
        double boss = 0;
        for (int lv : new int[] {52, 57, 58}) boss += AshvelBossExp.exp(lv);
        boss /= 3;
        T.check(quests + boss * 10 > need * 0.85, "依頼と主 10 回で 50 → 60 の大半に届かない " + (quests + boss * 10) + " / " + need);
        T.check(AshvelBossExp.exp(70) == AshvelBossExp.exp(cap - 1) && AshvelBossExp.exp(70) > 0, "上限より上のレベルの主の経験値");
        T.check(AshvelBossExp.BOSSES.size() == 4, "灰都の主の数");
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 4.5F, 2F, 4.5F);
        var guard = helper.spawn(ModEntityTypes.ASH_BONE_GUARD.get(), 10.5F, 2F, 10.5F);
        helper.runAfterDelay(2, () -> {
            T.check(k.levelFactor(cap) == 1.0 && k.levelFactor(40) == 1.0, "王にレベル差の減りが掛かる");
            T.check(guard.levelFactor(guard.mobLevel() - 15) < 1.0, "ほかの敵にレベル差の減りが掛からない");
            k.discard();
            guard.discard();
            helper.succeed();
        });
    }
}
