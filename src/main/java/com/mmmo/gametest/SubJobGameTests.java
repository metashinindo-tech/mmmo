package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.CraftLog;
import com.mmmo.craft.Crafting;
import com.mmmo.economy.Money;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** サブジョブ(選んだ系統だけ伸びる・他は Lv10 まで・変えても熟練は残る・変えるのは費用)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SubJobGameTests {

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void subJobCapsAndKeeps(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "subjob_a");
        p.setData(ModAttachments.CRAFT, CraftLog.NEW);
        // 選ぶ前は全部 Lv10 まで
        Crafting.addExp(p, CraftLine.SMITH, 100000);
        T.check(Crafting.levelOf(p, CraftLine.SMITH) == CraftLog.OTHER_CAP, "選ぶ前の上限: " + Crafting.levelOf(p, CraftLine.SMITH));
        // 初めて選ぶのは無料、選んだ系統は伸びる
        Money.set(p, 0);
        T.check(Crafting.subCost(p, CraftLine.SMITH) == 0 && Crafting.setSub(p, CraftLine.SMITH), "初めてのサブジョブが無料でない");
        Crafting.addExp(p, CraftLine.SMITH, 100000);
        int smith = Crafting.levelOf(p, CraftLine.SMITH);
        T.check(smith > CraftLog.OTHER_CAP, "サブジョブの系統が伸びない: " + smith);
        // 他の系統は Lv10 で止まる
        Crafting.addExp(p, CraftLine.COOKING, 100000);
        T.check(Crafting.levelOf(p, CraftLine.COOKING) == CraftLog.OTHER_CAP, "他の系統が伸びた");
        // 変えるのは費用。お金が無ければ変わらない
        long cost = Crafting.subCost(p, CraftLine.COOKING);
        T.check(cost > 0 && !Crafting.setSub(p, CraftLine.COOKING) && Crafting.log(p).sub().equals(CraftLine.SMITH.id()), "費用なしで変えられた");
        Money.set(p, cost);
        T.check(Crafting.setSub(p, CraftLine.COOKING) && Money.get(p) == 0, "費用を払っても変えられない");
        T.check(Crafting.levelOf(p, CraftLine.SMITH) == CraftLog.OTHER_CAP && Crafting.levelOf(p, CraftLine.COOKING) == CraftLog.OTHER_CAP, "変えた後のレベル");
        // 戻すと元のレベル
        Money.set(p, Crafting.subCost(p, CraftLine.SMITH));
        T.check(Crafting.setSub(p, CraftLine.SMITH) && Crafting.levelOf(p, CraftLine.SMITH) == smith, "戻しても元のレベルにならない");
        p.setData(ModAttachments.CRAFT, CraftLog.NEW);
        helper.succeed();
    }
}
