package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.guild.Guild;
import com.mmmo.guild.GuildBoardDef;
import com.mmmo.quest.QuestDefs;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 緊急の依頼(地域のボスの討伐)とボス討伐のサブ依頼(依頼者の指示 2026-12-08)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GuildUrgentGameTests {

    private static final String[] BOARDS = {"riefe", "elda", "calm", "glacie", "noct"};
    private static final java.util.Map<String, String> CLERK = java.util.Map.of("riefe", "rina", "elda", "yunis", "calm", "laila", "glacie", "astrid", "noct", "kanae");

    /** どの掲示板も頭に緊急の依頼が 1 件(全員に同じ)。受けて、ボスを倒して、報告すると、ボスの報酬の倍とお礼の品(カードパック・強化石)。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void urgentBossRequest(GameTestHelper helper) {
        ServerPlayer a = T.fakePlayer(helper, "urgent_a"), b = T.fakePlayer(helper, "urgent_b");
        for (String bd : BOARDS) {
            List<Guild.Request> la = Guild.board(a, bd), lb = Guild.board(b, bd);
            T.check(!la.isEmpty() && GuildBoardDef.URGENT.equals(la.get(0).type()), bd + " の頭が緊急の依頼でない: " + la);
            T.check(la.stream().filter(r -> GuildBoardDef.URGENT.equals(r.type())).count() == 1, bd + " の緊急の依頼が 1 件でない");
            T.check(la.get(0).target().equals(lb.get(0).target()), bd + " の緊急の依頼が人で違う");
            Guild.Request u = la.get(0);
            T.check(u.count() == 1 && u.exp() > 0 && u.vel() > 0 && u.points() > Guild.URGENT_POINTS, bd + " の緊急の報酬");
        }
        Guild.Request u = Guild.board(a, "riefe").get(0);
        T.check(Guild.accept(a, "riefe", 0), "緊急の依頼を受けられない");
        T.check(!Guild.report(a, 0), "倒す前に報告できる");
        Guild.onKill(a, u.target());
        int stones = a.getInventory().countItem(com.mmmo.core.registry.ModItems.ENHANCE_STONE.get());
        T.check(Guild.report(a, 0), "倒しても報告できない");
        T.check(a.getInventory().countItem(com.mmmo.core.registry.ModItems.ENHANCE_STONE.get()) == stones + Guild.URGENT_STONES, "お礼の強化石が無い");
        T.check(a.getInventory().countItem(com.mmmo.core.registry.ModItems.CARD_PACK.get()) >= Guild.URGENT_PACKS, "お礼のカードパックが無い");
        T.check(!Guild.accept(a, "riefe", 0), "終えた緊急の依頼をもう一度受けられる");
        helper.succeed();
    }

    /** どの掲示板の地域にもボス討伐のサブ依頼があり、受付の「ボス討伐の依頼を見る」から受けられる。報酬は普通のサブ依頼より多く、品も付く。 */
    @GameTest(template = "empty")
    public static void bossSubQuests(GameTestHelper helper) {
        for (String bd : BOARDS) {
            GuildBoardDef def = Guild.LOADER.get(Mmmo.id(bd));
            List<GuildBoardDef.Template> bosses = def.requests().stream().filter(t -> GuildBoardDef.URGENT.equals(t.type())).toList();
            T.check(bosses.size() >= 3, bd + " のボスが少ない: " + bosses.size());
            var d = com.mmmo.npc.Dialogues.of(CLERK.get(bd));
            T.check(d != null && d.nodes().containsKey("boss_list") && d.nodes().get("idle").choices().stream().anyMatch(c -> c.next().filter("boss_list"::equals).isPresent()), bd + " の受付からボス討伐を開けない");
            for (GuildBoardDef.Template t : bosses) {
                String q = "boss_" + t.target().getPath();
                var qd = QuestDefs.of(q);
                T.check(qd != null && qd.chapter() < 0 && qd.objectives().size() == 1 && qd.objectives().get(0).target().equals(t.target().toString()), q + " が無い");
                T.check(qd.expRatio() >= 0.3F && qd.items().size() >= 2, q + " の報酬が少ない");
                T.check(d.nodes().containsKey(q + "_brief"), q + " を受付で受けられない");
            }
        }
        helper.succeed();
    }
}
