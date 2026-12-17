package com.mmmo.world;

import java.util.List;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * P1 の世界(リーフェ平原、1,500×1,500)の配置の純データ。南に最初の町、北にダンジョン、その間に狩場(南ほど弱い)。
 * 町とダンジョンの中の間取りは手順6。出現表(data/mmmo/rpg/spawns/)は、ここの狩場の名前を引く。
 */
public final class WorldLayout {

    /** 平らにならす場所: 中心・半径(この内は平ら)・なだらかに戻る幅・高さ。 */
    public record Site(String id, int x, int z, int radius, int blend, int y) {
        public double dist(double px, double pz) {
            double dx = px - x, dz = pz - z;
            return Math.sqrt(dx * dx + dz * dz);
        }
    }

    /** 狩場: 中心・半径・木の多さ(0〜1)。 */
    public record Zone(String id, int x, int z, int radius, double trees) {
        public boolean contains(double px, double pz) {
            double dx = px - x, dz = pz - z;
            return dx * dx + dz * dz <= (double) radius * radius;
        }
    }

    /** 最初の町(リーフェの村)。 */
    public static final Site TOWN = new Site("town", 0, 420, 92, 24, 70);
    /** ダンジョンの入口(古の風穴)。 */
    public static final Site DUNGEON = new Site("dungeon", 0, -480, 18, 20, 74);

    // ---- P3: 大都市と砦(骨格だけ。建物は建てない)

    /** 大都市の整地の半径と、なだらかにつなぐ幅。 */
    public static final int CITY_R = 90, CITY_BLEND = 30;
    /** 砦の整地の半径と、なだらかにつなぐ幅。 */
    public static final int FORT_R = 44, FORT_BLEND = 10;   // 44・10: 砦を二回り大きく(FortLayout.HALF 20 → 32。2026-11-24)。周りへ届く幅(54)は前と同じ。塔の外の角(46.7)はつなぎの始め

    /** 大都市。整地と転移地点だけ(建築と区画は依頼者が作り込む)。blend = 周りの地形へつなぐ幅。 */
    public record City(String id, int x, int z, int y, int blend) {
        public Site site() {
            return new Site(id, x, z, id.equals("milfen") ? MILFEN_R : CITY_R, blend, y);
        }
    }

    /** ミルフェンの整地の半径(依頼者の決定 2026-11-14: 参考画像の城と円い城壁を写すため 90 → 140)。 */
    public static final int MILFEN_R = 140;

    /** 砦(クランハウス)。城壁・城門・中庭の外形だけ。(fromX, fromZ) = 枝道が出る街道の点(城門はその側に開く)。 */
    public record Fort(String id, int x, int z, int y, int fromX, int fromZ) {
        public Site site() {
            return new Site(id, x, z, FORT_R, FORT_BLEND, y);
        }

        /** 城門の向き(0 = 北(-z)、1 = 東(+x)、2 = 南(+z)、3 = 西(-x))。 */
        public int side() {
            int dx = fromX - x, dz = fromZ - z;
            if (Math.abs(dx) >= Math.abs(dz)) return dx > 0 ? 1 : 3;
            return dz > 0 ? 2 : 0;
        }

        /** 城門の外の、枝道が曲がる点(門の正面 45 ブロック)。 */
        public int[] approach() {
            return switch (side()) {
                case 0 -> new int[] {x, z - 45};
                case 1 -> new int[] {x + 45, z};
                case 2 -> new int[] {x, z + 45};
                default -> new int[] {x - 45, z};
            };
        }
    }

    public static final List<City> CITIES = List.of(
            new City("milfen", 460, 250, 70, CITY_BLEND),
            new City("silvara", -1450, -1000, 73, CITY_BLEND),
            new City("calmard", -1300, -3300, 71, CITY_BLEND),
            new City("glacion", 750, -3350, 88, CITY_BLEND),
            new City("noctia", 1600, -1300, 66, CITY_BLEND),
            new City("ashvel", 60, -1560, 72, CITY_BLEND),
            // 寒冷の都市: 山の肩の上(広い裾でなだらかに登る)
            new City("frosvale", 1250, -3550, 150, 300));

    public static final List<Fort> FORTS = List.of(
            new Fort("fort_windmill", -480, -300, 71, -600, -150),
            new Fort("fort_oldwatch", 430, -600, 71, 600, -300),
            new Fort("fort_mossgate", -1200, -750, 74, -1000, -700),
            new Fort("fort_deeproot", -1800, -1500, 74, -1500, -1700),
            new Fort("fort_owlperch", -1350, -2050, 74, -1500, -2050),
            new Fort("fort_sunscar", -1700, -3000, 72, -1400, -3000),
            new Fort("fort_redcliff", -900, -3700, 72, -700, -3400),
            new Fort("fort_drywell", -500, -3250, 72, -700, -3400),
            new Fort("fort_icefang", 450, -3700, 92, 656, -3344),
            new Fort("fort_whitepass", 1700, -3050, 92, 1300, -3050),
            new Fort("fort_stonehorn", 1000, -2950, 92, 1300, -3050),
            new Fort("fort_mistlamp", 1150, -1350, 66, 1450, -1700),
            new Fort("fort_reedwall", 1250, -700, 66, 1100, -1000),
            new Fort("fort_blackmire", 1800, -2300, 66, 1500, -2100));

    /** P4 の町と村(整地の半径・なだらかにつなぐ幅・高さ)。建物は町ごとの Layout が描く。 */
    public static final List<Site> SETTLEMENTS = List.of(
            // エルダ: 川港の町トルヴァ(川が真ん中を流れる。地面は水面の 3 つ上)
            new Site("torva", -1062, -1582, 60, 24, 65),
            // エルダ: 桜の社の町ハナミヤ(石垣の段 4 つ。1 段目の高さ)
            new Site("hanamiya", -1660, -1290, 60, 24, 78),
            // エルダ: 茸の町マイセラ(町を覆う大茸)
            new Site("mycela", -1290, -1440, 60, 24, 72),
            // エルダ: 樹上の村カノピア(大木の輪)
            new Site("canopia", -1730, -2060, 40, 20, 70),
            // エルダ: 丘の穴の村ノル(丘に囲まれた池の広場)
            new Site("noll", -1840, -1060, 40, 20, 80),
            // エルダ: 池の高床の村アシベ(池に浮かぶ村)
            new Site("ashibe", -1560, -1700, 40, 20, 66),
            // エルダ: 炭焼きの野営地スミカ(森の空き地の窯)
            new Site("sumika", -1180, -1760, 40, 20, 70),
            // エルダ: 願いを奪われた廃村シズク(第 1 章の舞台。川の源の干上がった泉)
            new Site("shizuku", -1300, -2440, 40, 20, 72),
            // グラシエ: 坑の町ベルグホルム(街道沿いの広場から南の斜面を段で登り、上に坑口)
            new Site("bergholm", 340, -3330, 60, 24, 87),
            // グラシエ: 氷湖の町ゼーリンデ(氷河の湖の北東の岸から崖へ段々。地面は段 2 の高さ)
            new Site("seelinde", 600, -3060, 60, 20, 73),
            // グラシエ: 峠の湯ヴァルメ(峠の谷。街道が南北に通り、西に湯の川)
            new Site("valme", 1440, -2770, 55, 24, 86),
            // グラシエの村: 崖の僧院セラク(一番下の棚)、雪の廃村フィンデル、氷穴の村イスホル(段の上)、天幕の野営タルン
            new Site("serak", 608, -3598, 8, 6, 116),
            new Site("findel", 570, -3570, 38, 20, 85),
            new Site("isholt", 1300, -3960, 35, 20, 89),
            new Site("tarun", 1540, -3240, 34, 24, 121),
            // 狼煙の村カルドラ(尾根の上の段。段々は GlacierVillages の整地)
            new Site("kaldra", 1125, -2712, 8, 4, 229),
            // ノクト: 葬送の渡し場の町ミオクリ(川が東を流れる。地面は水面の 6 つ上。配置案 (1540, −1880) から川がまっすぐな所へずらした)
            new Site("miokuri", 1506, -1905, 60, 24, 68),
            // ノクト: 葦の町ヨシカ(西の陸に町、東の湖に葦の浮き島。地面は水面の 3 つ上)
            new Site("yoshika", 1050, -1900, 60, 24, 65),
            // ノクト: 薬師と泥炭の町ニガヨモ(北に町と薬草園、南に泥炭の掘り場)
            new Site("nigayomo", 1450, -950, 60, 24, 66),
            // ノクト: 湖上の高床の漁村ミナモ(円の全部が湖。街道が板の通り道で貫く。配置案 (1340, −1150) から街道の上へずらした)
            new Site("minamo", 1321, -1174, 40, 20, 65),
            // ノクト: 霧の鐘の村ナリカネ(真ん中の小山に鐘の塔。配置案 (1380, −2400) から、北の縁がグラシエにかからない所へずらした)
            new Site("narikane", 1380, -2360, 40, 20, 67),
            // ノクト: 隠者の庵ヒソカ(枯れ木の沼の真ん中の乾いた台に石の小屋)
            new Site("hisoka", 1050, -2250, 35, 20, 65),
            // ノクト: 半ば沈んだ村オリベ(元の地面は水面の 5 つ下。板の道と 2 階の床は水面の 1 つ上)
            new Site("oribe", 1880, -1120, 40, 20, 63),
            // ノクト: 墓守の村ナモリ(死者の都の南の門前。台地の斜面に 3 段。いちばん上は地面の 9 つ上)
            new Site("namori", 1740, -1960, 40, 20, 66),
            // カルム: 隊商の町ザハラ(湧き水の池と隊商宿。カルマードの北)
            new Site("zahra", -1380, -3620, 60, 24, 70),
            // カルム: 塩の町ミルハ(塩の平原の縁。段の丘の古い塩の城と塩田)
            new Site("milha", -1660, -3760, 60, 24, 68),
            // カルム: 崖の町ワディア(縞の台地の崖の岩陰と段々の家)
            new Site("wadia", -1980, -3120, 60, 24, 72),
            // カルム: 村 5 つ(world/CalmVillages)。竪穴の村ハフラ・穀倉の村ガルファ・遊牧の野営アザル・風の塔の村ハワ・発掘の野営セルカ(第 2 章の舞台)
            new Site("hufra", -1000, -3150, 40, 20, 70),
            new Site("garfa", -1700, -3400, 40, 20, 70),
            new Site("azal", -1950, -3550, 40, 20, 68),
            new Site("hawa", -850, -3540, 40, 20, 69),
            new Site("selka", -1500, -3900, 40, 20, 68),
            // リーフェ: 西の牧場の町(T1。名前は仮。docs/notes/p4-leafe.md)
            new Site("ranch", -450, -60, 60, 24, 71),
            // リーフェ: 北東の石切り場の町(T2。名前は仮)
            new Site("quarry", 420, -800, 60, 24, 71),
            // リーフェの村(半径 40。LeafeVillages): 岬の漁村・灯台の村・渡し場の村(川をまたぐ)・湖の入り江の葦の村・花畑と養蜂の村
            new Site("fishing", -480, 520, 40, 20, 66),
            new Site("lighthouse", 650, 120, 40, 20, 74),
            new Site("ferry", -130, -200, 40, 20, 65),
            new Site("reeds", -250, -820, 40, 20, 69),
            new Site("apiary", 220, -580, 40, 20, 85));


    /** 川が中を流れる拠点(川は避けずに通し、整地は川の所を埋めない)。 */
    public static final java.util.Set<String> RIVER_SITES = java.util.Set.of("torva", "miokuri", "ferry");

    /** 湖に面した拠点(整地の縁で、自然の湖の所を埋めない)。 */
    public static final java.util.Set<String> LAKE_SITES = java.util.Set.of("yoshika", "minamo", "oribe");
    /** 海や湖に面する拠点(周りを陸にしない。漁村の南は海、葦の村の東は湖)。 */
    public static final java.util.Set<String> SEA_SITES = java.util.Set.of("fishing", "reeds");

    /** 湖の岸から崖へ段々に登る拠点(中心の通りは平らでなく、湖の側は水)。整地は拠点の Layout が決める。 */
    public static final java.util.Set<String> SHORE_SITES = java.util.Set.of("seelinde");
    /** 周りの山を低くしない拠点(崖・尾根に建つ村と、崖の麓の村。山を残す)。 */
    public static final java.util.Set<String> PEAK_SITES = java.util.Set.of("serak", "findel", "kaldra");

    @Nullable
    public static Site settlement(String id) {
        for (Site s : SETTLEMENTS) if (s.id().equals(id)) return s;
        return null;
    }

    /** 平らにならす場所の全部(小さい物を先に。重なった時は先の物が勝つ)。 */
    public static final List<Site> SITES = sites();

    private static List<Site> sites() {
        List<Site> out = new java.util.ArrayList<>(List.of(TOWN, DUNGEON));
        for (Fort f : FORTS) out.add(f.site());
        out.addAll(SETTLEMENTS);
        for (City c : CITIES) out.add(c.site());
        return List.copyOf(out);
    }

    @Nullable
    public static City city(String id) {
        for (City c : CITIES) if (c.id().equals(id)) return c;
        return null;
    }

    /** リーフェ平原の狩場(P1)。 */
    public static final List<Zone> RIEFE_ZONES = List.of(
            new Zone("slime_meadow", 0, 280, 60, 0.02),
            new Zone("wolf_hills", -260, 60, 70, 0.05),
            new Zone("boar_woods", 250, -60, 70, 0.35),
            new Zone("goblin_camp", 90, -330, 55, 0.08),
            // P4 リーフェの狩場 8(Z1〜Z8。docs/notes/p4-leafe.md)
            new Zone("riefe_cape_meadow", -420, 380, 55, 0.04),
            new Zone("riefe_south_fields", 220, 480, 55, 0.03),
            new Zone("riefe_west_rocks", -600, 120, 55, 0.05),
            new Zone("riefe_east_pasture", 520, -120, 55, 0.08),
            new Zone("riefe_flower_slope", 330, -380, 55, 0.1),
            new Zone("riefe_goblin_ridge", -430, -560, 55, 0.1),
            new Zone("riefe_quarry_wilds", 600, -560, 55, 0.15),
            new Zone("riefe_lakeshore", -470, -860, 55, 0.2));

    /**
     * エルダ大森林の狩場 12(P4)。リーフェに近い南東が Lv10、分水嶺の麓の北が Lv20(レベルは出現表)。土地柄ごとに置く:
     * 深い森 = 苔狼・棘蜘蛛・女王蜘蛛・虚ろ人、桜の高台 = 角鹿・苔狼、茸の森 = 胞子の茸人・迷い火、池の多い森 = 迷い火。
     * trees = 木の多さの上限(森の中でも戦える広さを残す)。拠点・川から離し、全部がエルダの陸(GameTest eldaZonesFitTheLand)。
     */
    public static final List<Zone> ELDA_ZONES = List.of(
            new Zone("elda_mossy_trail", -1225, -900, 60, 0.30),
            new Zone("elda_blossom_bank", -870, -1300, 60, 0.25),
            new Zone("elda_spore_hollow", -1300, -1220, 55, 0.28),
            new Zone("elda_west_glade", -1650, -1080, 55, 0.25),
            new Zone("elda_rootdeep", -2100, -1280, 55, 0.32),
            new Zone("elda_cap_wilds", -2000, -1430, 60, 0.28),
            new Zone("elda_fen_lights", -1430, -1740, 55, 0.25),
            new Zone("elda_webwood", -1650, -1930, 55, 0.35),
            new Zone("elda_east_heights", -950, -2050, 60, 0.25),
            new Zone("elda_wild_caps", -1750, -2350, 60, 0.28),
            new Zone("elda_hollow_wood", -1200, -2360, 55, 0.32),
            new Zone("elda_divide_foot", -1560, -2440, 55, 0.25));

    /** ノクト湿地の狩場 8(P4)。出現表は data/mmmo/rpg/spawns/。全部がノクトの陸(GameTest noctZonesFitTheLand)。 */
    public static final List<Zone> NOCT_ZONES = List.of(
            new Zone("noct_coffin_marsh", 1550, -1500, 55, 0.1),
            new Zone("noct_reed_flats", 1300, -1650, 55, 0.08),
            new Zone("noct_toad_pond", 1150, -1250, 55, 0.1),
            new Zone("noct_peat_moor", 1600, -1050, 55, 0.05),
            new Zone("noct_weed_shallows", 1900, -2000, 55, 0.08),
            new Zone("noct_boat_graves", 1100, -2400, 55, 0.08),
            new Zone("noct_puppet_wood", 1600, -2400, 50, 0.2),
            new Zone("noct_grave_flats", 1000, -1750, 55, 0.08));

    /**
     * グラシエ山脈の狩場 12(P4。地形の版 49)。カルムから入る西(坑の町・氷湖)が Lv30、グラシオン・峠・ヴァルメ・タルンを通って、
     * フロスヴェイルの周りの台地、北(イスホル・氷の砦の西の鞍部)が Lv40(レベルは出現表)。なだらかな所(傾きの平均が小さい・陸 10 割)を選び、
     * 拠点・街から離した(GameTest glacieZonesFitTheLand)。木はまばら。
     */
    public static final List<Zone> GLACIE_ZONES = List.of(
            new Zone("glacie_bergholm_slopes", 500, -3350, 55, 0.15),
            new Zone("glacie_west_ridge", 300, -3100, 55, 0.18),
            new Zone("glacie_lake_hills", 700, -2850, 55, 0.15),
            new Zone("glacie_glacion_east", 1000, -3250, 55, 0.12),
            new Zone("glacie_pass_fields", 1250, -3050, 55, 0.12),
            new Zone("glacie_valme_moor", 1400, -2900, 55, 0.12),
            new Zone("glacie_south_ridge", 1500, -2650, 55, 0.15),
            new Zone("glacie_tarun_flats", 1550, -3100, 55, 0.10),
            new Zone("glacie_frost_plateau", 1150, -3400, 55, 0.12),
            new Zone("glacie_north_plateau", 1400, -3650, 55, 0.12),
            new Zone("glacie_isholt_fields", 1300, -3800, 55, 0.12),
            new Zone("glacie_north_cols", 350, -3850, 55, 0.15));

    /**
     * カルム荒野の狩場 12(P4)。南(エルダの側)が Lv20、北(遺跡の側)が Lv30。拠点と重ねない。
     * 地形は変えない(カルムの木は狩場を見ない)。
     */
    public static final List<Zone> CALM_ZONES = List.of(
            new Zone("calm_border_dunes", -1450, -2875, 55, 0.0),
            new Zone("calm_east_sands", -700, -2875, 55, 0.0),
            new Zone("calm_red_mesa", -2050, -2950, 55, 0.0),
            new Zone("calm_caravan_track", -1600, -3100, 55, 0.0),
            new Zone("calm_hufra_pans", -850, -3325, 55, 0.0),
            new Zone("calm_wadi_bed", -2125, -3100, 55, 0.0),
            new Zone("calm_grain_road", -1525, -3325, 55, 0.0),
            new Zone("calm_windward", -775, -3625, 55, 0.0),
            new Zone("calm_nomad_dunes", -2125, -3550, 55, 0.0),
            new Zone("calm_salt_flats", -1825, -3700, 55, 0.0),
            new Zone("calm_dig_outskirts", -1450, -3775, 55, 0.0),
            new Zone("calm_sunken_court", -925, -3850, 55, 0.0));

    /** 全部の狩場(出現・地図)。 */
    public static final List<Zone> ZONES = java.util.stream.Stream.of(RIEFE_ZONES, ELDA_ZONES, CALM_ZONES, NOCT_ZONES, GLACIE_ZONES).flatMap(List::stream).toList();

    /** 道(直線のつながり)。町の北門から北へダンジョンまでの本道と、狩場への枝道。 */
    public record Road(int x0, int z0, int x1, int z1, double half) {
        public Road(int x0, int z0, int x1, int z1) {
            this(x0, z0, x1, z1, ROAD_HALF);
        }

        /** 点から道の中心線までの距離。 */
        public double dist(double px, double pz) {
            double dx = x1 - x0, dz = z1 - z0, len2 = dx * dx + dz * dz;
            double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - x0) * dx + (pz - z0) * dz) / len2));
            double qx = x0 + t * dx - px, qz = z0 + t * dz - pz;
            return Math.sqrt(qx * qx + qz * qz);
        }
    }

    /** 道の半分の幅。 */
    public static final double ROAD_HALF = 1.5;

    /** 街道(P3)の半分の幅。 */
    public static final double HIGHWAY_HALF = 2.5;

    public static final List<Road> ROADS = roads();

    private static void line(List<Road> out, double half, int... p) {
        for (int i = 0; i + 3 < p.length; i += 2) out.add(new Road(p[i], p[i + 1], p[i + 2], p[i + 3], half));
    }

    private static List<Road> roads() {
        List<Road> r = new java.util.ArrayList<>();
        // P1: 町の北門 → ダンジョンの本道と、狩場への枝道
        r.add(new Road(TOWN.x(), TOWN.z() - TownLayout.EDGE - 1, DUNGEON.x(), DUNGEON.z() + DUNGEON.radius()));
        r.add(new Road(0, 150, -260, 60));
        r.add(new Road(0, -20, 250, -60));
        r.add(new Road(0, -300, 90, -330));
        int e = TownLayout.EDGE + 1;
        // 街道(大陸を一周する): 町の西門 → エルダ → 分水嶺の峠 → カルム → グラシエ → ノクト → 大河の橋 → ミルフェン → 町の東門
        line(r, HIGHWAY_HALF, TOWN.x() - e, TOWN.z(), -420, 230, -600, -150, -700, -520, -1000, -700, -1360, -1000, -1540, -1000, -1570, -1150, -1500, -1700, -1500, -2050,
                -1500, -2600, -1400, -3000, -1300, -3300, -700, -3400, 0, -3400, 656, -3344, 844, -3344, 1300, -3050, 1440, -2840, 1440, -2700, 1500, -2650, 1500, -2100,
                1450, -1700, 1600, -1480, 1600, -1300, 1480, -1300, 1100, -1000, 700, -700, 600, -300, 460, 250, 300, 330, TOWN.x() + e, TOWN.z());
        // 灰都への堤: ノクトの街道 → 湖の東岸 → 湖を渡って本島へ
        line(r, HIGHWAY_HALF, 1450, -1700, 1000, -1675, 330, -1675, 60, -1560);
        // グラシオンの南門 → 氷湖の町ゼーリンデへのトンネルの口(高原の側)
        line(r, ROAD_HALF, 750, -3266, 738, -3245, SeelindeLayout.P0_X, SeelindeLayout.P0_Z);
        // 砦 icefang への道 → 雪の廃村フィンデルの西の入口、白峠の砦への道 → 天幕の野営タルンの南
        line(r, ROAD_HALF, 545, -3528, 560, -3545);
        line(r, ROAD_HALF, 1540, -3050, 1540, -3206);
        // グラシオンの東門 → フロスヴェイルの西門(登り)、フロスヴェイルの東門 → 尾根の鞍部 → 氷穴の村イスホルの段
        line(r, HIGHWAY_HALF, 844, -3344, 1000, -3470, 1120, -3550, 1162, -3550);
        line(r, ROAD_HALF, 1338, -3550, 1345, -3700, 1250, -3830, 1250, -3950, 1270, -3965);
        // 墓守の村ナモリの北の門の先 → 死者の都の門の前の道の終わり(DeadCityLayout.approach)
        line(r, ROAD_HALF, 1740, -2000, 1740, -2010, 1720, -2030, 1720, -2040);
        // 葬送の渡し場の町ミオクリの東岸の道 → 墓守の村ナモリの南の入口
        line(r, ROAD_HALF, 1560, -1908, 1740, -1908, 1740, -1918);
        // 都ノクティアの東の門 → 半ば沈んだ村オリベの西の板の道
        line(r, ROAD_HALF, 1690, -1300, 1842, -1120);
        // 葦の町ヨシカの北の縁(南北の通り) → 隠者の庵ヒソカの南の板の道
        line(r, ROAD_HALF, 1036, -1962, 1050, -2214);
        // ノクトの街道 → 人形師の館の門の前の道の終わり(PuppetManorLayout.approach。人形の枯れ林の南を通る)
        line(r, ROAD_HALF, 1500, -2490, 1682, -2490);
        // ノクトの街道 → 霧の鐘の村ナリカネの東の小径
        line(r, HIGHWAY_HALF, 1500, -2360, 1422, -2360);
        // ノクトの街道 → 薬師と泥炭の町ニガヨモの北の入口(南北の通り)
        line(r, HIGHWAY_HALF, 1440, -1268, 1440, -1012);
        // 灰都への堤 → 葦の町ヨシカの南の入口(南北の通り)
        line(r, HIGHWAY_HALF, 1036, -1677, 1036, -1838);
        // エルダの街道 → 川港の町トルヴァの西の入口(大通り)
        line(r, HIGHWAY_HALF, -1515, -1582, -1124, -1582);
        // エルダの街道 → 桜の社の町ハナミヤの南の入口(大鳥居)
        line(r, HIGHWAY_HALF, -1560, -1230, -1660, -1230);
        // トルヴァへの道 → 茸の町マイセラの南の入口
        line(r, HIGHWAY_HALF, -1290, -1582, -1290, -1380);
        // エルダの街道 → 樹上の村カノピアの南の入口
        line(r, HIGHWAY_HALF, -1500, -2016, -1730, -2016);
        // エルダの街道 → 丘の穴の村ノルの東の入口
        line(r, HIGHWAY_HALF, -1552, -1058, -1796, -1058);
        // エルダの街道 → 池の高床の村アシベの東の入口
        line(r, HIGHWAY_HALF, -1500, -1700, -1516, -1700);
        // トルヴァへの道 → 炭焼きの野営地スミカの南の入口
        line(r, HIGHWAY_HALF, -1180, -1582, -1180, -1716);
        // エルダの街道 → 廃村シズクの南の入口(調査の野営)
        line(r, HIGHWAY_HALF, -1500, -2380, -1300, -2380, -1300, -2397);
        // 廃村シズクの北の縁 → 泉の底の根の洞の入口(崖の裂け目の前)
        line(r, ROAD_HALF, -1300, -2484, -1300, -2512);   // 北の端 = RootHollowLayout.APPROACH_Z
        // エルダの街道 → 森に呑まれた神殿の東の石段の下(TempleLayout.approach)
        line(r, ROAD_HALF, -1509, -1630, -1832, -1630);
        // カルム: カルマードの北の門 → ザハラの南の門
        line(r, HIGHWAY_HALF, -1300, -3392, -1300, -3460, -1380, -3530, -1380, -3558);
        // カルム: ザハラの西の門 → ミルハの東の通り
        line(r, HIGHWAY_HALF, -1442, -3602, -1520, -3640, -1570, -3724, -1600, -3724);
        // カルム: 街道 → ワディアの東の通り
        line(r, HIGHWAY_HALF, -1400, -3000, -1560, -3060, -1850, -3094, -1920, -3094);
        // カルム: 街道 → 盗賊の砦の坂の下(BanditFortLayout.approach)
        line(r, ROAD_HALF, -1830, -3094, -1816, -3150, -1816, -3194);
        // カルム: 街道 → 砂の闘技場の東の入口(CalmArenaLayout)
        line(r, ROAD_HALF, -1353, -3140, -1401, -3140);
        // カルム: 村への道(ハフラ = 街道から、ガルファ = ミルハの南から、アザル = ミルハの西から、ハワ = 街道から、セルカ = ザハラの北から)
        line(r, HIGHWAY_HALF, -1000, -3350, -1000, -3190);
        line(r, HIGHWAY_HALF, -1660, -3698, -1640, -3500, -1660, -3400);
        line(r, HIGHWAY_HALF, -1722, -3724, -1850, -3640, -1910, -3550);
        line(r, HIGHWAY_HALF, -700, -3400, -810, -3540);
        line(r, HIGHWAY_HALF, -1380, -3682, -1440, -3800, -1500, -3860);
        // リーフェの街道 → 牧場の町の西の門
        line(r, HIGHWAY_HALF, -557, -60, -510, -60);
        // リーフェの街道 → 石切り場の町の東の門
        line(r, HIGHWAY_HALF, 700, -700, 482, -796);
        // リーフェの村への道
        line(r, ROAD_HALF, -299, 300, -454, 488);       // 町の西の街道 → 岬の漁村
        line(r, ROAD_HALF, 503, 82, 610, 136);          // 東の街道 → 灯台の村の西の入口
        line(r, ROAD_HALF, 0, -200, -90, -200);         // 北の本道 → 渡し場の村の東の入口
        line(r, ROAD_HALF, -15, -490, -226, -787);      // 風穴の前 → 葦の村
        line(r, ROAD_HALF, -164, -700, -272, -700);     // 葦の村への道 → ゴブリンの地下砦の門の前の広場(GoblinFortLayout.approach)
        line(r, ROAD_HALF, 90, -330, 220, -545);        // 北東の枝道の先 → 花畑と養蜂の村の南の入口
        // 砦への枝道(門の正面で曲がって、まっすぐ門へ入る)
        for (Fort f : FORTS) {
            int[] a = f.approach();
            line(r, ROAD_HALF, f.fromX(), f.fromZ(), a[0], a[1], f.x(), f.z());
        }
        return List.copyOf(r);
    }

    /** 点の上の道(中心線からの距離・道の半幅・道に沿った位置)。道の上でなければ null。橋の柱と手すりの並びに使う。 */
    @javax.annotation.Nullable
    public static double[] roadAt(double x, double z) {
        for (Road r : ROADS) {
            if (x < Math.min(r.x0(), r.x1()) - 3 || x > Math.max(r.x0(), r.x1()) + 3 || z < Math.min(r.z0(), r.z1()) - 3 || z > Math.max(r.z0(), r.z1()) + 3) continue;
            double d = r.dist(x, z);
            if (d > r.half()) continue;
            double dx = r.x1() - r.x0(), dz = r.z1() - r.z0(), len = Math.sqrt(dx * dx + dz * dz);
            double along = len == 0 ? 0 : ((x - r.x0()) * dx + (z - r.z0()) * dz) / len;
            return new double[] {d, r.half(), along};
        }
        return null;
    }

    public static boolean onRoad(double x, double z) {
        for (Road r : ROADS) {
            if (x < Math.min(r.x0(), r.x1()) - 3 || x > Math.max(r.x0(), r.x1()) + 3 || z < Math.min(r.z0(), r.z1()) - 3 || z > Math.max(r.z0(), r.z1()) + 3) continue;
            if (r.dist(x, z) <= r.half()) return true;
        }
        return false;
    }

    /**
     * 道と拠点からの離れ具合(ブロック。道の縁・拠点の縁から。limit より遠い時は limit)。
     * 山・台地・火山は、この値が小さい所では低く抑える(道と拠点の周りを歩けるようにする)。
     */
    public static double clearance(double x, double z, double limit) {
        double best = limit;
        for (Road r : ROADS) {
            double m = best + r.half();
            if (x < Math.min(r.x0(), r.x1()) - m || x > Math.max(r.x0(), r.x1()) + m || z < Math.min(r.z0(), r.z1()) - m || z > Math.max(r.z0(), r.z1()) + m) continue;
            best = Math.min(best, Math.max(0, r.dist(x, z) - r.half()));
        }
        for (Site s : SITES) {
            if (RIVER_SITES.contains(s.id()) || PEAK_SITES.contains(s.id())) continue;
            double m = best + s.radius();
            if (Math.abs(x - s.x()) > m || Math.abs(z - s.z()) > m) continue;
            best = Math.min(best, Math.max(0, s.dist(x, z) - s.radius()));
        }
        return best;
    }

    /** 初めて来た時と、復活の場所(町の広場の、噴水の南)。 */
    public static BlockPos spawn() {
        return new BlockPos(TOWN.x(), TOWN.y() + 1, TOWN.z() + 6);
    }

    private WorldLayout() {}

    @Nullable
    public static Zone zone(String id) {
        for (Zone z : ZONES) if (z.id().equals(id)) return z;
        return null;
    }

    @Nullable
    public static Zone zoneAt(double x, double z) {
        for (Zone zn : ZONES) if (zn.contains(x, z)) return zn;
        return null;
    }

    /** その場所を平らにならす重み(1 = 完全に平ら)と高さ。ならさない所は null。 */
    @Nullable
    public static double[] flatten(double x, double z) {
        // 都グラシオン: 段々の高さ(城の段ほど高い)へならす
        double[] glacion = GlacionLayout.flatten(x, z);
        if (glacion != null) return glacion;
        double[] fortress = FortressLayout.flatten(x, z);
        if (fortress != null) return fortress;
        double[] villages = GlacierVillages.flatten(x, z);
        if (villages != null) return villages;
        double[] seelinde = SeelindeLayout.flatten(x, z);
        if (seelinde != null) return seelinde;
        double[] bergholm = BergholmLayout.flatten(x, z);
        if (bergholm != null) return bergholm;
        for (Site s : SITES) {
            if (Math.abs(x - s.x()) > s.radius() + s.blend() || Math.abs(z - s.z()) > s.radius() + s.blend()) continue;
            double d = s.dist(x, z);
            double river = RIVER_SITES.contains(s.id()) ? 1 : LAKE_SITES.contains(s.id()) ? 2 : 0;
            if (d <= s.radius()) return new double[] {1, s.y(), river == 2 ? 0 : river};
            if (d <= s.radius() + s.blend()) {
                double t = 1 - (d - s.radius()) / s.blend();
                return new double[] {t * t * (3 - 2 * t), s.y(), river};
            }
        }
        return null;
    }

    /** P1 の物(町・ダンジョン・狩場・道)と拠点からの離れ具合。リーフェの丘は、この値が小さい所では P1 の平原のままにする。 */
    public static double riefeClear(double x, double z, double clear) {
        double best = clear;
        for (Zone zn : RIEFE_ZONES) {
            double dx = x - zn.x(), dz = z - zn.z();
            best = Math.min(best, Math.max(0, Math.sqrt(dx * dx + dz * dz) - zn.radius()));
        }
        return best;
    }

    /** 拠点の縁からの距離(limit より遠い時は limit。中は 0)。川は拠点を避ける。 */
    public static double siteDist(double x, double z, double limit) {
        double best = limit;
        for (Site s : SITES) {
            if (RIVER_SITES.contains(s.id())) continue;
            double m = best + s.radius();
            if (Math.abs(x - s.x()) > m || Math.abs(z - s.z()) > m) continue;
            best = Math.min(best, Math.max(0, s.dist(x, z) - s.radius()));
        }
        return best;
    }

    /** 木を生やさない所(町・ダンジョンの周りと、道の近く)。 */
    public static boolean clearOfTrees(double x, double z) {
        if (SkyVillage.clearOfTrees(x, z) || FortressLayout.clearOfTrees(x, z) || GlacierVillages.clearOfTrees(x, z) || EldaLandmarks.clearOfTrees(x, z) || CalmLandmarks.clearOfTrees(x, z) || EldaCaves.clearOfTrees(x, z) || EldaAltars.clearOfTrees(x, z) || TempleLayout.clearOfTrees(x, z) || GoblinFortLayout.clearOfTrees(x, z) || LeafeAltars.clearOfTrees(x, z) || LeafeLandmarks.clearOfTrees(x, z)
                || DeadCityLayout.clearOfTrees(x, z) || PuppetManorLayout.clearOfTrees(x, z) || NoctLandmarks.clearOfTrees(x, z)
                || MysticPlaces.clearOfTrees(x, z) || Monuments.clearOfTrees(x, z) || FishPonds.clearOfTrees(x, z)) return true;
        for (Site s : SITES) if (s.dist(x, z) <= s.radius() + Math.min(s.blend(), CITY_BLEND) + 4) return true;
        for (Road r : ROADS) {
            double m = r.half() + 3;
            if (x < Math.min(r.x0(), r.x1()) - m || x > Math.max(r.x0(), r.x1()) + m || z < Math.min(r.z0(), r.z1()) - m || z > Math.max(r.z0(), r.z1()) + m) continue;
            if (r.dist(x, z) <= m) return true;
        }
        return false;
    }

    /** 木の多さ(0〜1)。狩場ごと、それ以外は少し。 */
    public static double treeDensity(double x, double z) {
        Zone zn = zoneAt(x, z);
        return zn != null ? zn.trees() : 0.03;
    }
}
