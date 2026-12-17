package com.mmmo.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import com.mmmo.world.Catalog;
import com.mmmo.world.RecordPayload;
import com.mmmo.world.WorldLayout;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 目録(依頼者の指示 2026-11-22): 基本職 6・地域 6・施設・機能の頁があり、文の鍵が全部 ja_jp.json にある。最初の町にはギルド・宿・銀行・鍛冶屋と転移地点がある。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CatalogGameTests {

    /** 上級職のなり方・祭壇の説明と、祭壇の一覧(依頼者の指示 2026-11-27): 全部の祭壇が 1 行ずつ載る。 */
    @GameTest(template = "empty")
    public static void catalogListsAltars(GameTestHelper helper) {
        RecordPayload r = Catalog.build();
        RecordPayload.Page altars = null;
        boolean job = false, altar = false;
        for (RecordPayload.Page p : r.pages()) {
            if (p.title().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc) {
                if (tc.getKey().equals("catalog.mmmo.page.altars")) altars = p;
                if (tc.getKey().equals("catalog.mmmo.feature.job")) job = true;
                if (tc.getKey().equals("catalog.mmmo.feature.altar")) altar = true;
            }
        }
        T.check(job && altar, "上級職か祭壇の説明の頁が無い");
        T.check(altars != null, "祭壇の一覧の頁が無い");
        long rows = altars.lines().stream().filter(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals("catalog.mmmo.altars.row")).count();
        T.check(rows == Catalog.altarCount(), "祭壇の行の数: " + rows + " / " + Catalog.altarCount());
        helper.succeed();
    }

    /** 町の特殊施設(依頼者の指示 2026-11-27): 頁に全部の行、NPC が居て町が決まる。武器の作り変え(オスウィン)は外した。 */
    @GameTest(template = "empty")
    public static void catalogListsSpecials(GameTestHelper helper) {
        RecordPayload.Page sp = null;
        long townLines = 0;
        for (RecordPayload.Page p : Catalog.build().pages()) {
            if (p.title().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals("catalog.mmmo.page.specials")) sp = p;
            townLines += p.lines().stream().filter(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals("catalog.mmmo.town.special")).count();
        }
        T.check(sp != null, "特殊施設の頁が無い");
        for (Catalog.Special s : Catalog.SPECIALS) T.check(Catalog.specialTown(s) != null, "特殊施設の NPC が居ない: " + s.npc());
        long rows = sp.lines().stream().filter(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals("catalog.mmmo.specials.row")).count();
        T.check(rows == Catalog.SPECIALS.size() && townLines == Catalog.SPECIALS.size(), "特殊施設の行の数: " + rows + " / " + townLines);
        T.check(com.mmmo.npc.NpcDefs.LOADER.all().get(com.mmmo.Mmmo.id("oswin")) == null, "オスウィンが残っている");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void catalogCoversJobsRegionsFacilities(GameTestHelper helper) throws Exception {
        RecordPayload r = Catalog.build();
        T.check(r.pages().size() >= 1 + 1 + Catalog.CLASSES.size() + 1 + 6 + 1 + Catalog.FACILITIES.size() + 1 + Catalog.FEATURES.size(), "目録の頁が足りない: " + r.pages().size());
        JsonObject lang;
        try (var in = CatalogGameTests.class.getResourceAsStream("/assets/mmmo/lang/ja_jp.json")) {
            lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        List<String> missing = new ArrayList<>();
        for (RecordPayload.Page p : r.pages()) {
            keys(p.title(), lang, missing);
            for (Component c : p.lines()) keys(c, lang, missing);
        }
        T.check(missing.isEmpty(), "言語に無い鍵: " + missing.stream().distinct().limit(10).toList());
        Map<String, Map<String, List<String>>> towns = Catalog.facilitiesByTown();
        Map<String, List<String>> first = towns.getOrDefault(WorldLayout.TOWN.id(), Map.of());
        for (String role : List.of("travel", "guild", "inn", "bank", "smith", "merchant"))
            T.check(first.containsKey(role), "最初の町に " + role + " が無い: " + first.keySet());
        for (String c : Catalog.CLASSES) T.check(!Catalog.advanced(c).isEmpty(), c + " の上級職が無い");
        helper.succeed();
    }

    /** 文の鍵(翻訳の引数の中も)を集め、言語に無い物を missing へ。 */
    private static void keys(Component c, JsonObject lang, List<String> missing) {
        if (c.getContents() instanceof TranslatableContents t) {
            if (!lang.has(t.getKey())) missing.add(t.getKey());
            for (Object a : t.getArgs()) if (a instanceof Component ac) keys(ac, lang, missing);
        }
        for (Component s : c.getSiblings()) keys(s, lang, missing);
    }
}
