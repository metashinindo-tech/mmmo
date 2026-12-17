package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.npc.DialogueRunner;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 依頼をやめる・断った依頼をメニューから受ける(依頼者の指示 2026-11-17)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class QuestOfferGameTests {

    @GameTest(template = "empty")
    public static void declinedQuestCanBeAcceptedFromMenuAndAbandoned(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "questoffer");
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        String q = "river_silk";
        T.check(!QuestRunner.acceptOffered(p, q), "勧められていない依頼をメニューから受けられる");
        // 話しかけると受けるの選択肢が出る → 勧められた依頼として覚える(断って会話を閉じる)
        DialogueRunner.start(p, "kael", null);
        DialogueRunner.end(p);
        T.check("kael".equals(QuestRunner.log(p).offered().get(q)), "話した人の依頼を覚えていない: " + QuestRunner.log(p).offered());
        T.check(QuestRunner.log(p).state(q) == 0, "断ったのに受けている");
        // レベルが足りないと受けられない(勧められた依頼として残る)
        com.mmmo.playerclass.Progression.setLevel(p, QuestRunner.minLevel(com.mmmo.quest.QuestDefs.of(q)) - 1);
        T.check(!QuestRunner.levelOk(p, q) && !QuestRunner.acceptOffered(p, q) && QuestRunner.log(p).state(q) == 0, "レベルが足りないのに受けられる");
        T.check(QuestRunner.log(p).offered().containsKey(q), "レベル不足で勧められた依頼から消えた");
        com.mmmo.playerclass.Progression.setLevel(p, QuestRunner.minLevel(com.mmmo.quest.QuestDefs.of(q)));
        // メニューから受ける
        T.check(QuestRunner.acceptOffered(p, q) && QuestRunner.log(p).state(q) == QuestLog.ACTIVE, "メニューから受けられない");
        T.check(!QuestRunner.acceptOffered(p, q), "受けている依頼をもう一度受けられる");
        // 途中でやめる → 受ける前に戻り、数えた分は消え、また受けられる
        QuestRunner.count(p, "kill", "x", 1);
        T.check(QuestRunner.abandon(p, q), "やめられない");
        T.check(QuestRunner.log(p).state(q) == 0 && !QuestRunner.log(p).quests().containsKey(q), "やめても記録が残る");
        T.check(QuestRunner.log(p).offered().containsKey(q), "やめた依頼が勧められた依頼に残らない");
        T.check(!QuestRunner.abandon(p, q), "受けていない依頼をやめられる");
        T.check(QuestRunner.acceptOffered(p, q), "やめた依頼を受け直せない");
        QuestLog.Entry e = QuestRunner.log(p).quests().get(q);
        T.check(e.counts().stream().allMatch(c -> c == 0), "受け直した依頼の数が 0 から始まらない");
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        helper.succeed();
    }
}
