package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import com.mmmo.quest.Secrets;
import com.mmmo.skill.SkillBookItem;
import com.mmmo.skill.SkillDefs;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 遊びごとの隠し依頼(依頼者の指示 2026-11-15): 条件で確率に始まり、地図に出ず、満たすとその場で終わり、レアスキルの書か限定の店。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SecretQuestGameTests {

    @GameTest(template = "empty")
    public static void secretQuestsStartAndReward(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "secret");
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        p.setData(ModAttachments.SECRETS, Secrets.Data.NEW);
        p.getInventory().clearContent();
        for (String q : new String[] {Secrets.CARD, Secrets.WIND, Secrets.INN, Secrets.TREASURE, Secrets.ELITE}) {
            T.check(QuestDefs.of(q) != null && QuestDefs.of(q).chapter() == -1, q + " がサブの依頼でない");
            if (!q.equals(Secrets.WIND)) for (var o : QuestDefs.of(q).objectives()) T.check(o.x() == 0 && o.z() == 0, q + " の目標が地図に出る");
        }
        for (String s : Secrets.SKILL_REWARD.values()) T.check(SkillDefs.of(s) != null, "レアスキル " + s + " が無い");
        T.check(SkillDefs.of("ace_card") != null, "切り札の書のスキルが無い");
        // カード: 3 連勝までは始まらない。負けると連勝が途切れる
        Secrets.onCardResult(p, true);
        Secrets.onCardResult(p, true);
        T.check(Secrets.get(p).cardStreak() == 2 && QuestRunner.log(p).state(Secrets.CARD) == 0, "連勝の数え");
        Secrets.onCardResult(p, false);
        T.check(Secrets.get(p).cardStreak() == 0, "負けても連勝が残る");
        // 確率: 1.0 で必ず始まり、2 回目は始まらない(受けている)
        T.check(Secrets.roll(p, Secrets.CARD, 1.0, RandomSource.create(1)) && QuestRunner.log(p).state(Secrets.CARD) == QuestLog.ACTIVE, "始まらない");
        T.check(!Secrets.roll(p, Secrets.CARD, 1.0, RandomSource.create(1)), "2 回始まった");
        for (int i = 0; i < 5; i++) Secrets.onCardResult(p, true);
        T.check(QuestRunner.log(p).state(Secrets.CARD) == QuestLog.DONE, "5 勝で終わらない");
        // 宝探し: 終えるとレアスキルの書
        T.check(Secrets.roll(p, Secrets.TREASURE, 1.0, RandomSource.create(2)), "宝探しが始まらない");
        Secrets.onChest(p);
        Secrets.onChest(p);
        T.check(QuestRunner.log(p).state(Secrets.TREASURE) == QuestLog.DONE, "宝箱 2 つで終わらない");
        boolean book = false;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) book |= "golden_storm".equals(SkillBookItem.skillOf(p.getInventory().getItem(i)));
        T.check(book, "黄金の嵐の書をもらえない");
        // 宿の常連: 5 回泊まるまでは始まらない
        Secrets.Data d = Secrets.get(p);
        T.check(d.chests() == 2, "宝箱の数え: " + d.chests());
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        p.getInventory().clearContent();
        helper.succeed();
    }
}
