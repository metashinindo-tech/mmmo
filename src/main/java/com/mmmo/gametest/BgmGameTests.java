package com.mmmo.gametest;

import com.google.gson.JsonObject;
import com.mmmo.Mmmo;
import com.mmmo.ui.BgmRules;
import com.mmmo.world.Continent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** BGM(依頼者の指示 2026-11-17): 地域・町・ダンジョン・ボス戦の曲の決まりと優先、曲の登録・sounds.json・ファイルが揃っていること、音量の上げ下げ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BgmGameTests {

    @GameTest(template = "empty")
    public static void bgmRules(GameTestHelper helper) {
        String riefe = Continent.Region.RIEFE.id, elda = Continent.Region.ELDA.id;
        T.check("music.riefe_plains".equals(BgmRules.track(true, riefe, null, false, false)), "リーフェ平原の曲");
        T.check(BgmRules.track(false, riefe, "town", true, true).isEmpty(), "ほかの次元で鳴る");
        T.check("music.elda_forest".equals(BgmRules.track(true, elda, null, false, false)), "エルダ大森林の曲");
        for (String r : new String[] {"calm_wastes", "glacie_mountains", "nocte_marsh"})
            T.check(("music." + r).equals(BgmRules.track(true, r, null, false, false)), r + " の曲");
        T.check(BgmRules.track(true, "ashvel", null, false, false).isEmpty(), "曲の無い地域で鳴る");
        T.check(BgmRules.BOSS.equals(BgmRules.track(true, riefe, "town", true, true, true)), "レイドの曲が一番先(主が分からない時はボス戦の曲)");
        T.check(BgmRules.BOSS.equals(BgmRules.track(false, riefe, null, false, true, true)), "レイドの場(別の次元)で鳴らない");
        // レイドの主ごとの曲・灰に沈む王の曲(2026-12-07)
        T.check("music.raid_crater_dragon".equals(BgmRules.track(false, riefe, null, false, true, true, "crater_dragon")), "火口の竜の曲");
        T.check("music.raid_vessel_colossus".equals(BgmRules.track(false, riefe, null, false, true, true, "vessel_colossus")), "願いの大器の巨像の曲");
        T.check(BgmRules.BOSS.equals(BgmRules.track(false, riefe, null, false, true, true, "bandit_lord")), "曲の無いレイドの主はボス戦の曲");
        T.check(!net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(com.mmmo.Mmmo.id("music.raid")), "予備のレイドの曲が残っている");
        T.check("music.ash_king".equals(BgmRules.track(true, "ashvel", null, false, true, false, "sunken_ash_king")), "灰に沈む王の曲");
        T.check(BgmRules.BOSS.equals(BgmRules.track(true, riefe, null, false, true, false, "moss_wolf_king")), "ほかのボスは共通の曲");
        for (String k : java.util.List.of("raid_crater_dragon", "raid_star_ram", "raid_mask_owl", "raid_frost_wyvern", "raid_grudge_whale", "ash_king", "raid_vessel_colossus")) {
            T.check(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(com.mmmo.Mmmo.id("music." + k)), k + " の曲が登録されていない");
            T.check(BgmGameTests.class.getResource("/assets/mmmo/sounds/music/" + k + ".ogg") != null, k + ".ogg が無い");
        }
        // 町: 最初の町と町 = 町の曲、大都市 = 都市の曲、村・野営地 = 村の曲(全地域で共通)
        T.check(BgmRules.TOWN.equals(BgmRules.track(true, riefe, "town", false, false)) && BgmRules.TOWN.equals(BgmRules.place("ranch")) && BgmRules.TOWN.equals(BgmRules.place("torva")), "町の曲");
        T.check(BgmRules.CITY.equals(BgmRules.place("milfen")) && BgmRules.CITY.equals(BgmRules.track(true, elda, "silvara", false, false)), "都市の曲");
        T.check(BgmRules.VILLAGE.equals(BgmRules.place("fishing")) && BgmRules.VILLAGE.equals(BgmRules.place("canopia")) && BgmRules.VILLAGE.equals(BgmRules.place("sumika")), "村の曲");
        // 優先: ボス戦 → ダンジョン → 町 → 地域
        T.check(BgmRules.DUNGEON.equals(BgmRules.track(true, riefe, "town", true, false)) && BgmRules.BOSS.equals(BgmRules.track(true, riefe, "town", true, true)), "優先の順");
        T.check(BgmRules.BOSS.equals(BgmRules.track(true, elda, null, false, true)), "曲の無い地域のボス戦");
        // ボスの体力の帯は音楽の印つき(クライアントがこれでボス戦と分かる)
        com.mmmo.mob.kinds.GaleWarden warden = com.mmmo.core.registry.ModEntityTypes.GALE_WARDEN.get().create(helper.getLevel());
        T.check(warden != null && warden.bossBar().shouldPlayBossMusic(), "ボスの帯に音楽の印が無い");
        JsonObject sounds = T.resourceJson("/assets/mmmo/sounds.json").getAsJsonObject();
        java.util.Map<String, String> all = new java.util.LinkedHashMap<>(BgmRules.REGION_TRACKS);
        for (String k : new String[] {BgmRules.CITY, BgmRules.TOWN, BgmRules.VILLAGE, BgmRules.DUNGEON, BgmRules.BOSS}) all.put(k, k);
        for (var e : all.entrySet()) {
            boolean region = e.getKey().equals(e.getValue());
            for (Continent.Region r : Continent.Region.values()) region |= r.id.equals(e.getKey());
            T.check(region, e.getKey() + " という地域が無い");
            T.check(BuiltInRegistries.SOUND_EVENT.containsKey(Mmmo.id(e.getValue())), e.getValue() + " が登録されていない");
            T.check(sounds.has(e.getValue()), e.getValue() + " が sounds.json に無い");
            JsonObject s = sounds.getAsJsonObject(e.getValue()).getAsJsonArray("sounds").get(0).getAsJsonObject();
            T.check(s.get("stream").getAsBoolean(), e.getValue() + " は流しながら読む(stream)");
            String path = s.get("name").getAsString().replace("mmmo:", "/assets/mmmo/sounds/") + ".ogg";
            T.check(T.class.getResourceAsStream(path) != null, path + " が無い");
        }
        // 音量: FADE_TICKS で 0 → 1、1 → 0
        float v = 0F;
        for (int i = 0; i < BgmRules.FADE_TICKS; i++) v = BgmRules.fade(v, true);
        T.near(v, 1.0, 1e-4, "入り");
        T.near(BgmRules.fade(v, true), 1.0, 1e-6, "1 を超えない");
        for (int i = 0; i < BgmRules.FADE_TICKS; i++) v = BgmRules.fade(v, false);
        T.near(v, 0.0, 1e-4, "消え");
        helper.succeed();
    }
}
