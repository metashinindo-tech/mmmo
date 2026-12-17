package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.passive.PassiveLog;
import com.mmmo.passive.Passives;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.playerclass.Stat;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 確認用のコマンドは条件を見ない(依頼者の指示 2026-11-16): 上級職・依頼・パッシブの枠・能力値の点。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ForceCommandGameTests {

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void commandsIgnoreConditions(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "force_cmd");
        Progression.set(p, PlayerRpg.NEW);
        // 上級職: 基本職が違い・レベル 1・試練なしでも就ける(基本職はその上級職の物に変わる)
        T.check(Progression.assignClass(p, "mage"), "クラスに就けない");
        T.check(Progression.setJob(p, "hunter") != JobDef.Problem.NONE, "条件なしで上級職に就けた");
        T.check(Progression.setJob(p, "hunter", true) == JobDef.Problem.NONE, "コマンドで上級職に就けない");
        T.check("archer".equals(Progression.get(p).classId()) && "hunter".equals(Progression.get(p).job()), "基本職が変わらない: " + Progression.get(p).classId());
        // 能力値: 残りの点が無くても振れる
        int before = Progression.get(p).stat(Stat.STRENGTH);
        T.check(Progression.allocate(p, Stat.STRENGTH, 500, true) && Progression.get(p).stat(Stat.STRENGTH) == before + 500, "点が無いと振れない");
        // 依頼: 前の依頼が済んでいなくても受けられ、満たしていなくても終えられる
        String id = null;
        for (Map.Entry<ResourceLocation, QuestDef> e : QuestDefs.LOADER.all().entrySet())
            if (!e.getValue().requires().isEmpty() && e.getValue().chapter() >= 0) {
                id = e.getKey().getPath();
                break;
            }
        T.check(id != null, "前の依頼がある依頼が無い");
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        T.check(!QuestRunner.accept(p, id), "前の依頼なしで受けられた");
        T.check(QuestRunner.accept(p, id, true), "コマンドで受けられない");
        T.check(QuestRunner.complete(p, id, true) && QuestRunner.log(p).state(id) == QuestLog.DONE, "コマンドで終えられない");
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        // パッシブ: 枠を超えて付けられる
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        int n = Passives.SLOTS.get(com.mmmo.passive.PassiveDef.NORMAL);
        // 街で売る(盤へ移していない)通常パッシブで(2026-12-06)
        java.util.List<String> shop = new java.util.ArrayList<>();
        for (net.minecraft.resources.ResourceLocation pid : Passives.DEFS.all().keySet())
            if (com.mmmo.passive.PassiveDef.NORMAL.equals(Passives.def(pid.getPath()).tier()) && !com.mmmo.skillboard.SkillBoard.isBoardPassive(pid.getPath())) shop.add(pid.getPath());
        java.util.Collections.sort(shop);
        for (int i = 0; i <= n; i++) Passives.learn(p, shop.get(i));
        for (int i = 0; i < n; i++) Passives.toggle(p, shop.get(i));
        String over = shop.get(n);
        T.check(Passives.toggle(p, over) == Passives.Result.FULL && Passives.toggle(p, over, true) == Passives.Result.OK, "枠を超えて付けられない");
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        Progression.set(p, PlayerRpg.NEW);
        helper.succeed();
    }
}
