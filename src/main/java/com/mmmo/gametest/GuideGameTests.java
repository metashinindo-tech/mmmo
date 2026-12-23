package com.mmmo.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.npc.GuidePages;
import com.mmmo.quest.QuestRunner;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 冒険者の心得の並びと目次、馬の依頼の報酬(依頼者の指示 2026-12-23)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GuideGameTests {

    /** 頁は 1 度ずつ出て、文と章の題が全部 ja_jp.json にある。書いた頁は並びから漏れない。 */
    @GameTest(template = "empty")
    public static void guidePagesComplete(GameTestHelper helper) throws Exception {
        JsonObject lang;
        try (var in = new InputStreamReader(GuidePages.class.getResourceAsStream("/assets/mmmo/lang/ja_jp.json"), StandardCharsets.UTF_8)) {
            lang = JsonParser.parseReader(in).getAsJsonObject();
        }
        List<Integer> order = GuidePages.order();
        T.check(new HashSet<>(order).size() == order.size(), "同じ頁が 2 度出る: " + order);
        T.check(order.get(0) == GuidePages.WELCOME && order.get(1) == GuidePages.TOC, "ようこそ → 目次で始まらない: " + order);
        for (int n : order) {
            T.check(lang.has(GuidePages.titleKey(n)), "題が無い: " + n);
            T.check(n == GuidePages.TOC || lang.has(GuidePages.bodyKey(n)), "本文が無い: " + n);
        }
        for (GuidePages.Section s : GuidePages.sections()) T.check(lang.has(GuidePages.sectionKey(s)), "章の題が無い: " + s.id());
        int written = 0;
        while (lang.has(GuidePages.bodyKey(written + 1))) written++;
        int hidden = com.mmmo.desaria.Desarias.ON ? 0 : 5;   // デザリアの頁(止めている間は出ない)
        T.check(order.size() - 1 == written - hidden, "並びに無い頁がある: " + order.size() + " / " + written);
        helper.succeed();
    }

    /** 依頼「逃げた馬」を終えると、馬の笛が 1 本もらえる。 */
    @GameTest(template = "empty")
    public static void horseQuestGivesWhistle(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "horse_reward");
        p.getInventory().clearContent();
        T.check(QuestRunner.complete(p, "runaway_horse", true), "依頼を終えられない");
        T.check(p.getInventory().countItem(ModItems.MOUNT_WHISTLE.get()) == 1, "馬の笛をもらえない");
        p.getInventory().clearContent();
        helper.succeed();
    }
}
