package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.guild.Guild;
import com.mmmo.guild.GuildStatePayload;
import com.mmmo.quest.QuestLog;
import com.mmmo.world.Continent;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ギルドの掲示板の「地域の依頼」(依頼者の指示 2026-11-23): 地域ごとにサブの依頼が並び、メイン・試練・隠し依頼は出ない。状態は記録に合わせる。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GuildBoardSubsGameTests {

    @GameTest(template = "empty")
    public static void boardListsRegionSubQuests(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "guildsubs");
        try {
            p.setData(ModAttachments.QUESTS, QuestLog.NEW);
            T.check(Guild.regionOf("riefe") == Continent.Region.RIEFE && Guild.regionOf("noct") != null, "掲示板の地域");
            for (String board : List.of("riefe", "elda", "calm", "glacie", "noct")) {
                List<GuildStatePayload.Sub> subs = Guild.regionQuests(p, board);
                T.check(!subs.isEmpty(), board + " の地域の依頼が空");
                for (GuildStatePayload.Sub s : subs) {
                    T.check(!s.id().startsWith("trial_") && !s.id().startsWith("secret_"), "出してはいけない依頼: " + s.id());
                    T.check(com.mmmo.quest.QuestDefs.of(s.id()).chapter() < 0, "メインの依頼が出た: " + s.id());
                }
            }
            List<GuildStatePayload.Sub> riefe = Guild.regionQuests(p, "riefe");
            // 前の依頼が要る依頼(ミラの枠の依頼は 2026-12-07 に廃止したので、どこかの地域の盤から前後の組を探す)
            GuildStatePayload.Sub locked = null;
            String board = null;
            for (String bd : List.of("riefe", "elda", "calm", "glacie", "noct")) {
                final List<GuildStatePayload.Sub> before = Guild.regionQuests(p, bd);
                locked = before.stream().filter(s -> s.state() == Guild.SUB_LOCKED && com.mmmo.quest.QuestDefs.of(s.id()).requires().size() == 1
                        && before.stream().anyMatch(o -> o.id().equals(com.mmmo.quest.QuestDefs.of(s.id()).requires().get(0)) && o.state() == Guild.SUB_OPEN)).findFirst().orElse(null);
                if (locked != null) {
                    board = bd;
                    break;
                }
            }
            T.check(locked != null, "前の依頼が要る依頼が「まだ」で出ない");
            final GuildStatePayload.Sub lockedSub = locked;
            String first = com.mmmo.quest.QuestDefs.of(locked.id()).requires().get(0);
            p.setData(ModAttachments.QUESTS, QuestLog.NEW.with(first, new QuestLog.Entry(QuestLog.DONE, List.of())));
            riefe = Guild.regionQuests(p, board);
            T.check(riefe.stream().anyMatch(s -> s.id().equals(first) && s.state() == Guild.SUB_DONE)
                    && riefe.stream().anyMatch(s -> s.id().equals(lockedSub.id()) && s.state() == Guild.SUB_OPEN), "終えた後の状態");
            for (int k = 1; k < riefe.size(); k++) T.check(riefe.get(k - 1).state() <= riefe.get(k).state(), "並びが状態の順でない");
        } finally {
            p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        }
        helper.succeed();
    }
}
