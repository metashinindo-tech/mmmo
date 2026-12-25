package com.mmmo.world;

import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.JobDefs;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * ゲームの目録(依頼者の指示 2026-11-22「目録をゲーム内で作成して、各ジョブの情報や各地域の施設、施設の解説など」)。
 * メニューの「目録」のボタンで開く(合図 CatalogRequestPayload → 頁は記録の画面と同じ RecordPayload / RecordScreen)。
 * 中身は全部、今の定義から作る(クラス・上級職・スキル = rpg/classes・rpg/jobs、地域 = rpg/regions、町 = TravelPoints.PLAZAS、施設 = 役目のある NPC)。
 * 文は言語の catalog.mmmo.*(施設の解説は catalog.mmmo.facility.<役目>、機能の解説は catalog.mmmo.feature.<id>)。
 */
public final class Catalog {

    /** 基本職の並び(目録の頁の順)。 */
    public static final List<String> CLASSES = List.of(ClassDefs.WARRIOR, ClassDefs.KNIGHT, ClassDefs.MAGE, ClassDefs.ARCHER, ClassDefs.ASSASSIN, ClassDefs.SUMMONER);
    /** 施設の並び(役目。travel = 転移地点で、NPC ではなく TravelPoints.ALL)。 */
    public static final List<String> FACILITIES = List.of("travel", "guild", "quest", "merchant", "smith", "identifier", "bank", "market", "inn", "exchange", "casino", "estate");
    /** 機能の解説(依頼者の指示 2026-11-22「機能の解説も載せて、プレイヤー間のトレード機能とか」)。文は catalog.mmmo.feature.<id>(題)と .1〜.lines(行)。 */
    public record Feature(String id, int lines) {}

    public static final List<Feature> FEATURES = List.of(new Feature("controls", 3), new Feature("board", 4), new Feature("raid", 4), new Feature("memory", 4), new Feature("trade", 4), new Feature("party", 4),
            new Feature("clan", 3), new Feature("siege", 4),
            new Feature("death", 2), new Feature("gear", 9), new Feature("cave", 3), new Feature("level", 3), new Feature("skills", 3), new Feature("stats", 2), new Feature("desaria", 2), new Feature("craft", 3),
            new Feature("fishing", 4), new Feature("tackle", 10), new Feature("tackle_parts", 6), new Feature("tackle_shop", 6), new Feature("charm_float", 7), new Feature("fish_pond", 6), new Feature("mount", 2), new Feature("house", 5), new Feature("pouch", 1), new Feature("dungeon", 5), new Feature("travel", 2), new Feature("events", 2),
            new Feature("tavern", 2), new Feature("casino", 2), new Feature("peddler", 2), new Feature("affinity", 2), new Feature("map", 2),
            new Feature("title", 1), new Feature("job", 5), new Feature("altar", 3)).stream().filter(f -> com.mmmo.desaria.Desarias.ON || !f.id().equals("desaria")).toList();   // デザリアを止めている間は載せない(2026-12-08)。上級職のなり方と祭壇(依頼者の指示 2026-11-27)。スキルボード・レイド・称号・ポーチ(2026-12-08)

    /**
     * 町の特殊施設(その町でしかできないこと。依頼者の指示 2026-11-27「街の特殊施設も目録に」)。NPC と、文 catalog.mmmo.special.<what>(名)・.desc(説明)。
     * 町は NPC に一番近い広場の町(闘技場のように町の少し外でも、近い町に数える)。
     */
    public record Special(String npc, String what) {}
    public static final List<Special> SPECIALS = List.of(new Special("liora", "bless"), new Special("kaede", "reidentify"), new Special("dalia", "brew"),
            new Special("badr", "arena"), new Special("brand", "smelt"), new Special("haldis", "spa"), new Special("orm", "ruins"),
            new Special("hollis", "bestiary"), new Special("miko", "bestiary"), new Special("farid", "bestiary"), new Special("fumi", "bestiary"), new Special("vera", "bestiary"));

    /** 町の施設と数える距離(広場から。これより遠い役目の NPC は「町の外」)。 */
    public static final int TOWN_RANGE = 150;

    private Catalog() {}

    /** メニューの「目録」から(サーバー)。 */
    public static void open(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, build());
    }

    /** 分類のタブ(依頼者の指示 2026-11-25「目録をもっと見やすく」→ 分類のタブ)。文は catalog.mmmo.tab.<id>。 */
    public static final List<String> TABS = List.of("jobs", "regions", "facilities", "features", "guide");

    public static RecordPayload build() {
        List<RecordPayload.Page> pages = new ArrayList<>();
        int at = pages.size();
        jobs(pages);
        tag(pages, at, 0);
        at = pages.size();
        Map<String, Map<String, List<String>>> towns = facilitiesByTown();
        regions(pages, towns);
        tag(pages, at, 1);
        at = pages.size();
        facilities(pages, towns);
        tag(pages, at, 2);
        at = pages.size();
        features(pages);
        tag(pages, at, 3);
        at = pages.size();
        pages.add(page("catalog.mmmo.page.about", List.of(t("catalog.mmmo.about.1"), t("catalog.mmmo.about.2"), t("catalog.mmmo.about.3"))));
        guide(pages);
        tag(pages, at, 4);
        List<Component> tabs = new ArrayList<>();
        for (String id : TABS) tabs.add(t("catalog.mmmo.tab." + id));
        return new RecordPayload(t("catalog.mmmo.title"), pages, tabs);
    }

    /** from から後の頁を tab のタブに入れる。 */
    private static void tag(List<RecordPayload.Page> pages, int from, int tab) {
        for (int i = from; i < pages.size(); i++) pages.set(i, new RecordPayload.Page(pages.get(i).title(), pages.get(i).lines(), tab));
    }

    // ------------------------------------------------------------------ ジョブ

    private static void jobs(List<RecordPayload.Page> pages) {
        List<Component> head = new ArrayList<>();
        head.add(t("catalog.mmmo.jobs.intro"));
        for (String c : CLASSES) {
            List<String> adv = advanced(c);
            MutableComponent line = t("catalog.mmmo.jobs.tree", t("class.mmmo." + c), names("job.mmmo.", adv));
            head.add(line);
        }
        pages.add(page("catalog.mmmo.page.jobs", head));
        for (String c : CLASSES) {
            ClassDef def = ClassDefs.of(c);
            List<Component> lines = new ArrayList<>();
            lines.add(t("catalog.mmmo.trait", t("class.mmmo." + c + ".trait"), t("class.mmmo." + c + ".trait.desc")));
            for (String s : def.skills()) lines.add(t("catalog.mmmo.skill", t("skill.mmmo." + s), t("skill.mmmo." + s + ".desc")));
            if (!def.ultimate().isEmpty()) lines.add(t("catalog.mmmo.ultimate", t("skill.mmmo." + def.ultimate()), t("skill.mmmo." + def.ultimate() + ".desc")));
            for (String j : advanced(c)) {
                JobDef job = JobDefs.of(j);
                lines.add(Component.empty());
                lines.add(t("catalog.mmmo.job.head", t("job.mmmo." + j), job.advanceLevel()));
                lines.add(t("job.mmmo." + j + ".desc"));
                lines.add(t("catalog.mmmo.trait", t("job.mmmo." + j + ".trait"), t("job.mmmo." + j + ".trait.desc")));
                for (String s : job.skills()) lines.add(t("catalog.mmmo.skill", t("skill.mmmo." + s), t("skill.mmmo." + s + ".desc")));
                if (!job.ultimate().isEmpty()) lines.add(t("catalog.mmmo.ultimate", t("skill.mmmo." + job.ultimate()), t("skill.mmmo." + job.ultimate() + ".desc")));
            }
            pages.add(new RecordPayload.Page(t("catalog.mmmo.page.class", t("class.mmmo." + c)), lines));
        }
    }

    /** そのクラスの上級職(ID の順)。 */
    public static List<String> advanced(String classId) {
        List<String> out = new ArrayList<>();
        new TreeMap<ResourceLocation, JobDef>(JobDefs.LOADER.all()).forEach((id, j) -> {
            if (j.base().equals(classId)) out.add(id.getPath());
        });
        return out;
    }

    // ------------------------------------------------------------------ 地域と町

    private static void regions(List<RecordPayload.Page> pages, Map<String, Map<String, List<String>>> towns) {
        List<Component> head = new ArrayList<>();
        head.add(t("catalog.mmmo.regions.intro"));
        List<Continent.Region> order = new ArrayList<>(List.of(Continent.Region.values()));
        order.sort((a, b) -> Integer.compare(a.chapter(), b.chapter()));
        for (Continent.Region r : order) {
            RegionDef def = Regions.of(r.id);
            head.add(t("catalog.mmmo.regions.row", chapter(r.chapter()), t("region.mmmo." + r.id), def.levelMin(), def.levelMax()));
        }
        pages.add(page("catalog.mmmo.page.regions", head));
        for (Continent.Region r : order) {
            RegionDef def = Regions.of(r.id);
            List<Component> lines = new ArrayList<>();
            lines.add(t("catalog.mmmo.region.level", chapter(r.chapter()), def.levelMin(), def.levelMax()));
            int n = 0;
            for (TravelPoints.Point town : TravelPoints.PLAZAS) {
                if (Continent.regionAt(town.x(), town.z()) != r) continue;
                n++;
                lines.add(Component.empty());
                boolean travel = TravelPoints.ALL.contains(town);
                lines.add(t(travel ? "catalog.mmmo.town.head.travel" : "catalog.mmmo.town.head", t("site.mmmo." + town.id())));
                Map<String, List<String>> f = towns.getOrDefault(town.id(), Map.of());
                if (f.keySet().stream().allMatch("travel"::equals)) lines.add(t("catalog.mmmo.town.none"));
                for (String role : FACILITIES) {
                    if (!f.containsKey(role) || role.equals("travel")) continue;   // 転移地点は町の見出しに書く
                    lines.add(t("catalog.mmmo.town.facility", roleName(role), names("npc.mmmo.", f.get(role))));
                }
                for (Special sp : SPECIALS) if (town.id().equals(specialTown(sp))) lines.add(t("catalog.mmmo.town.special", t("catalog.mmmo.special." + sp.what()), t("npc.mmmo." + sp.npc())));
            }
            if (n == 0) lines.add(t("catalog.mmmo.region.no_town"));
            Map<String, List<String>> outside = towns.getOrDefault(outsideKey(r), Map.of());
            if (!outside.isEmpty()) {
                lines.add(Component.empty());
                lines.add(t("catalog.mmmo.town.outside"));
                for (String role : FACILITIES) {
                    if (!outside.containsKey(role)) continue;
                    lines.add(t("catalog.mmmo.town.facility", roleName(role), names("npc.mmmo.", outside.get(role))));
                }
            }
            pages.add(new RecordPayload.Page(t("catalog.mmmo.page.region", t("region.mmmo." + r.id)), lines));
        }
    }

    /**
     * 町 → 役目 → NPC(純関数に近い。定義から作る)。役目のある NPC を一番近い広場の町へ数える(TOWN_RANGE より遠ければ、その地域の「町の外」)。
     * 転移地点(travel)は TravelPoints.ALL の町に付ける。
     */
    public static Map<String, Map<String, List<String>>> facilitiesByTown() {
        Map<String, Map<String, List<String>>> out = new LinkedHashMap<>();
        for (TravelPoints.Point p : TravelPoints.ALL) out.computeIfAbsent(p.id(), k -> new LinkedHashMap<>()).put("travel", new ArrayList<>());
        new TreeMap<ResourceLocation, NpcDef>(NpcDefs.LOADER.all()).forEach((id, npc) -> {
            if (npc.role().isEmpty() || !FACILITIES.contains(npc.role())) return;
            TravelPoints.Point best = null;
            double bestD = Double.MAX_VALUE;
            for (TravelPoints.Point p : TravelPoints.PLAZAS) {
                double d = Math.hypot(p.x() - npc.x(), p.z() - npc.z());
                if (d < bestD) {
                    bestD = d;
                    best = p;
                }
            }
            String town = best != null && bestD <= TOWN_RANGE ? best.id() : outsideKey(Continent.regionAt(npc.x(), npc.z()));
            out.computeIfAbsent(town, k -> new LinkedHashMap<>()).computeIfAbsent(npc.role(), k -> new ArrayList<>()).add(id.getPath());
        });
        return out;
    }

    /** 特殊施設の町(NPC に一番近い広場)。NPC の定義が無ければ null。 */
    public static String specialTown(Special sp) {
        NpcDef npc = NpcDefs.LOADER.all().get(com.mmmo.Mmmo.id(sp.npc()));
        if (npc == null) return null;
        TravelPoints.Point best = null;
        double bestD = Double.MAX_VALUE;
        for (TravelPoints.Point p : TravelPoints.PLAZAS) {
            double d = Math.hypot(p.x() - npc.x(), p.z() - npc.z());
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best == null ? null : best.id();
    }

    private static String outsideKey(Continent.Region r) {
        return "#outside:" + r.id;
    }

    // ------------------------------------------------------------------ 施設の解説

    private static void facilities(List<RecordPayload.Page> pages, Map<String, Map<String, List<String>>> towns) {
        pages.add(page("catalog.mmmo.page.facilities", List.of(t("catalog.mmmo.facilities.intro"))));
        for (String role : FACILITIES) {
            List<Component> lines = new ArrayList<>();
            lines.add(t("catalog.mmmo.facility." + role));
            List<String> where = new ArrayList<>();
            for (TravelPoints.Point town : TravelPoints.PLAZAS) if (towns.getOrDefault(town.id(), Map.of()).containsKey(role)) where.add(town.id());
            lines.add(Component.empty());
            lines.add(where.isEmpty() ? t("catalog.mmmo.facility.where.none") : t("catalog.mmmo.facility.where", names("site.mmmo.", where)));
            pages.add(new RecordPayload.Page(roleName(role), lines));
        }
        // 町の特殊施設(その町でしかできないこと)
        List<Component> lines = new ArrayList<>();
        lines.add(t("catalog.mmmo.specials.intro"));
        for (Special sp : SPECIALS) {
            String town = specialTown(sp);
            if (town == null) continue;
            lines.add(Component.empty());
            lines.add(t("catalog.mmmo.specials.row", t("catalog.mmmo.special." + sp.what()), t("site.mmmo." + town)));
            lines.add(t("catalog.mmmo.specials.who", t("npc.mmmo." + sp.npc())));
            lines.add(t("catalog.mmmo.special." + sp.what() + ".desc"));
        }
        pages.add(page("catalog.mmmo.page.specials", lines));
    }

    // ------------------------------------------------------------------ 機能の解説

    private static void features(List<RecordPayload.Page> pages) {
        pages.add(page("catalog.mmmo.page.features", List.of(t("catalog.mmmo.features.intro"))));
        Map<String, Object[]> args_ = featureArgs();
        for (Feature f : FEATURES) {
            List<Component> lines = new ArrayList<>();
            for (int i = 1; i <= f.lines(); i++) {
                String key = "catalog.mmmo.feature." + f.id() + "." + i;
                Object[] args = args_.get(key);
                lines.add(args == null ? t(key) : t(key, args));
            }
            pages.add(page("catalog.mmmo.feature." + f.id(), lines));
        }
        altars(pages);
    }

    /** 祭壇の一覧(依頼者の指示 2026-11-27「祭壇の説明を追加して」)。地域の順に、場所・主とレベル・現れる時間(捧げ物は 2026-11-28 に廃止)。 */
    private static void altars(List<RecordPayload.Page> pages) {
        List<Component> lines = new ArrayList<>();
        lines.add(t("catalog.mmmo.altars.intro"));
        List<EldaAltars.Altar> all = new ArrayList<>(LeafeAltars.ALL);
        all.addAll(EldaAltars.EVERY);
        List<Continent.Region> order = new ArrayList<>(List.of(Continent.Region.values()));
        order.sort((a, b) -> Integer.compare(a.chapter(), b.chapter()));
        for (Continent.Region r : order) {
            boolean head = false;
            for (EldaAltars.Altar a : all) {
                if (Continent.regionAt(a.x(), a.z()) != r) continue;
                if (!head) { lines.add(t("catalog.mmmo.town.head", t("region.mmmo." + r.id))); head = true; }
                lines.add(t("catalog.mmmo.altars.row", t("altar.mmmo." + a.id()), a.x(), a.z(), t("entity.mmmo." + a.boss()), com.mmmo.mob.MobDefs.of(a.boss()).level(),
                        t(Altars.night(a) ? "catalog.mmmo.altars.night" : "catalog.mmmo.altars.day")));
            }
        }
        pages.add(page("catalog.mmmo.page.altars", lines));
    }

    /** 確認用: 祭壇の一覧の祭壇の数(GameTest)。 */
    public static int altarCount() {
        return LeafeAltars.ALL.size() + EldaAltars.EVERY.size();
    }

    // ------------------------------------------------------------------ 早見(依頼者の指示 2026-11-23「付与効果の説明なども載せて、分からないことがあっても見れば全て分かる」)

    /** 早見の頁(題の鍵 catalog.mmmo.page.<id>)。 */
    public static final List<String> GUIDES = List.of("affixes", "stats", "status", "rarity", "terms");
    /** 用語の数(catalog.mmmo.term.<n>)。 */
    public static final int TERMS = 17;

    private static void guide(List<RecordPayload.Page> pages) {
        // 追加効果: 名前(± を入れた形)と働き
        List<Component> affixes = new ArrayList<>();
        affixes.add(t("catalog.mmmo.affixes.intro"));
        for (com.mmmo.loot.AffixType a : com.mmmo.loot.AffixType.values())
            if (!a.element() && !a.removed()) affixes.add(t("catalog.mmmo.line", t("affix.mmmo." + a.getSerializedName(), "±"), t("catalog.mmmo.affix." + a.getSerializedName())));
        pages.add(page("catalog.mmmo.page.affixes", affixes));
        // 能力値: 1 点の効き(基準表から)と逓減
        com.mmmo.core.balance.BaselineData.Stats st = com.mmmo.core.balance.Baseline.data().growth().stats();
        List<Component> stats = new ArrayList<>();
        stats.add(t("catalog.mmmo.stats.intro", st.pointsPerLevel(), st.fullUntil(), st.halfUntil()));
        stats.add(t("catalog.mmmo.stats.str", pct(st.strAttack())));
        stats.add(t("catalog.mmmo.stats.int", pct(st.intSpell()), pct(st.intMana())));
        stats.add(t("catalog.mmmo.stats.dex", pct(st.dexCrit())));
        stats.add(t("catalog.mmmo.stats.def", pct(st.defReduce())));
        stats.add(t("catalog.mmmo.stats.agi", pct(st.agiEvade())));
        stats.add(t("catalog.mmmo.stats.element"));
        pages.add(page("catalog.mmmo.page.stats", stats));
        // 状態異常: 継続の傷(最大体力の割合)と動けない物
        List<Component> status = new ArrayList<>();
        status.add(t("catalog.mmmo.status.intro"));
        status.add(t("catalog.mmmo.status.poison", pct(com.mmmo.mob.status.StatusEffect.POISON_RATIO), com.mmmo.mob.status.StatusEffect.POISON_INTERVAL / 20.0));
        status.add(t("catalog.mmmo.status.burn", pct(com.mmmo.mob.status.StatusEffect.BURN_RATIO), com.mmmo.mob.status.StatusEffect.BURN_INTERVAL / 20.0));
        status.add(t("catalog.mmmo.status.bleed", pct(com.mmmo.mob.status.StatusEffect.BLEED_RATIO), com.mmmo.mob.status.StatusEffect.BLEED_INTERVAL / 20.0));
        status.add(t("catalog.mmmo.status.freeze"));
        status.add(t("catalog.mmmo.status.stun"));
        status.add(t("catalog.mmmo.status.shock", pct(com.mmmo.mob.status.Statuses.SHOCK_DAMAGE_MULT - 1)));
        status.add(t("catalog.mmmo.status.strong", pct(com.mmmo.mob.status.StatusEffect.ELITE_DOT), pct(com.mmmo.mob.status.StatusEffect.BOSS_DOT)));
        status.add(t("catalog.mmmo.status.ward"));
        pages.add(page("catalog.mmmo.page.status", status));
        // レア度: 追加効果の行の数・主の数値の上がり幅(ジェムの枠は 2026-11-28 に無くした)
        var g = com.mmmo.core.balance.Baseline.data().growth();
        List<Component> rarity = new ArrayList<>();
        rarity.add(t("catalog.mmmo.rarity.intro"));
        for (com.mmmo.core.balance.GearRarity r : com.mmmo.core.balance.GearRarity.values()) {
            rarity.add(t("catalog.mmmo.rarity.line", t("rarity.mmmo." + r.getSerializedName()), g.affix().lines().getOrDefault(r, 0),
                    pct(g.rarityMain().getOrDefault(r, 0.0))));
        }
        rarity.add(t("catalog.mmmo.rarity.unid"));
        rarity.add(t("catalog.mmmo.rarity.cards"));
        rarity.add(t("catalog.mmmo.rarity.enhance"));
        pages.add(page("catalog.mmmo.page.rarity", rarity));
        // 用語
        List<Component> terms = new ArrayList<>();
        for (int i = 1; i <= TERMS; i++) terms.add(t("catalog.mmmo.term." + i));
        pages.add(page("catalog.mmmo.page.terms", terms));
    }

    /** 割合の文字(0.005 → 0.5)。 */
    /**
     * 機能の頁の行に差す数(鍵 → 値。文に数を直に書かず、今の定義から出す: 依頼者の指示 2026-12-09「目録にはこの MOD の全てを載せて」で足した落とし物・レベルの行)。
     */
    public static Map<String, Object[]> featureArgs() {
        var d = com.mmmo.core.balance.Baseline.data();
        var drops = d.growth().drops();
        Map<String, Object[]> m = new LinkedHashMap<>();
        int kinds = 0;
        for (com.mmmo.loot.AffixType a : com.mmmo.loot.AffixType.values()) if (!a.element() && !a.removed()) kinds++;
        m.put("catalog.mmmo.feature.gear.1", new Object[] {kinds});
        m.put("catalog.mmmo.feature.gear.5", new Object[] {pct(drops.chanceOf(com.mmmo.core.balance.MobRole.MINION)), pct(drops.chanceOf(com.mmmo.core.balance.MobRole.ELITE)),
                pct(drops.chanceOf(com.mmmo.core.balance.MobRole.BOSS))});
        m.put("catalog.mmmo.feature.gear.6", new Object[] {com.mmmo.loot.AshvelGear.FROM_LEVEL, pct(com.mmmo.loot.AshvelGear.MINION_SCALE), pct(com.mmmo.loot.AshvelGear.ELITE_SCALE),
                com.mmmo.loot.AshvelGear.BOSS_PIECES});
        m.put("catalog.mmmo.feature.gear.8", new Object[] {pct(com.mmmo.loot.GearGen.ACCESSORY_SHARE)});
        m.put("catalog.mmmo.feature.gear.9", new Object[] {pct(1 - com.mmmo.loot.GearGen.OWN_WEAPON_CHANCE)});
        m.put("catalog.mmmo.feature.level.1", new Object[] {d.levelCap()});
        m.put("catalog.mmmo.feature.level.2", new Object[] {pct(com.mmmo.loot.TrainingGear.XP), pct(com.mmmo.loot.TrainingGear.XP * 3)});
        m.put("catalog.mmmo.feature.level.3", new Object[] {com.mmmo.casino.Casino.TONIC_TICKS / 1200, pct(com.mmmo.casino.Casino.FEST_SCALE)});
        m.put("catalog.mmmo.feature.peddler.1", new Object[] {com.mmmo.economy.Peddlers.PERIOD_DAYS});
        m.put("catalog.mmmo.feature.job.5", new Object[] {com.mmmo.playerclass.ClassScroll.LEVEL_DOWN});
        m.put("catalog.mmmo.feature.dungeon.5", new Object[] {Dungeons.DEAD_CITY.def().levelCap()});
        return m;
    }

    private static String pct(double v) {
        double x = Math.round(v * 10000) / 100.0;
        return x == Math.rint(x) ? String.valueOf((long) x) : String.valueOf(x);
    }

    // ------------------------------------------------------------------ 部品

    private static RecordPayload.Page page(String titleKey, List<Component> lines) {
        return new RecordPayload.Page(t(titleKey), lines);
    }

    private static MutableComponent t(String key, Object... args) {
        return Component.translatable(key, args);
    }

    /** 施設の名前(全体地図の印と同じ。転移地点は印の役目に無いので目録の文)。 */
    private static Component roleName(String role) {
        return role.equals("travel") ? t("catalog.mmmo.facility.name.travel") : t("mmmo.map.role." + role);
    }

    /** 章の名前(序章 0・第 N 章・終章 5)。 */
    private static Component chapter(int c) {
        return c == 0 ? t("catalog.mmmo.chapter.prologue") : c >= 5 ? t("catalog.mmmo.chapter.final") : t("catalog.mmmo.chapter.n", c);
    }

    /** 言語の鍵の名前を「・」でつなぐ(無ければ「なし」)。 */
    private static Component names(String prefix, List<String> ids) {
        if (ids.isEmpty()) return t("catalog.mmmo.none");
        MutableComponent out = Component.empty();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) out.append(t("catalog.mmmo.sep"));
            out.append(t(prefix + ids.get(i)));
        }
        return out;
    }

    /** 確認用: 目録の頁の数(GameTest)。 */
    static int expectedMinPages() {
        return 1 + 1 + CLASSES.size() + 1 + Continent.Region.values().length + 1 + FACILITIES.size() + 1 + 1 + FEATURES.size() + 1 + GUIDES.size();
    }
}
