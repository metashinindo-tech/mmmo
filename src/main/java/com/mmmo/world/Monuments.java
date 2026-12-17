package com.mmmo.world;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 各地の巨大な建造物(P4。依頼者の指示 2026-12-07「各地のどこかに武器をモチーフにした巨大なモニュメントや巨大な石像など神秘的な建造物を結構な数置いて」。純関数)。
 * 地図に書かない(MysticPlaces と同じ扱い: 発見地点・地図の印・題名は無い)。ボスの祭壇 18 もこの形(altar)。形は 9 種(突き立つ大剣・槍の輪・岩に食い込む大斧・立つ大槌・宙に浮く砕けた大剣・光る弦の大弓・
 * 半ば埋もれた大盾・浮かぶ結晶の大杖・宝珠を捧げる石の両手)、材は地域ごと(リーフェ = 苔の石と金、エルダ = 苔の煉瓦と緑青、カルム = 砂岩と金、
 * グラシエ = 氷と方解石、ノクト = 深層岩と泥の煉瓦、灰都 = 黒石と金の黒石)。光る所はどれも 3 番の材(海のランタン・フロッグライトなど)。
 * 場所は GameTest(monumentSearch)で、拠点・道・名所・洞窟・祭壇・ダンジョン・神秘の場所から離れた平らな所を探した。土台の高さは中心の地面で、初めて描く時に 1 回だけ測る。
 */
public final class Monuments {

    public enum Kind { SWORD, SPEARS, AXE, HAMMER, SHARDS, BOW, SHIELD, STAFF, HANDS }

    /** 形の拡大(依頼者の指示 2026-12-07「もっと大きくていいからクオリティ上げてくれ」)。形の関数は 1 = 0.5 ブロックの細かさで書く。 */
    public static final double S = 2.0;
    /** 足元を平らに保つ所の外で、元の地面へ戻す幅。 */
    private static final int BLEND = 12;

    /**
     * yaw = 正面の向き(度。0 = 南 +z、90 = 西 −x)。r = 描く範囲の半径(上の張り出しを含む)。altar = 祭壇の脇に立つ物ならその祭壇(床の高さは祭壇の床。祭壇の円の中は祭壇の overlay が描く)。
     */
    public record Monument(String id, Kind kind, Continent.Region region, int x, int z, int r, int yaw, @org.jetbrains.annotations.Nullable EldaAltars.Altar altar) {
        public boolean covers(int px, int pz) {
            return Math.abs(px - x) <= r && Math.abs(pz - z) <= r;
        }

        public boolean inside(double px, double pz) {
            return Math.hypot(px - x, pz - z) < r;
        }
    }

    /** 足元を平らに保つ半径(拡大後)。 */
    public static int keep(Kind k) {
        return (int) Math.round(S * switch (k) {
            case SWORD -> 12;
            case SPEARS -> 17;
            case AXE -> 15;
            case HAMMER -> 17;
            case SHARDS -> 14;
            case BOW -> 6;
            case SHIELD -> 16;
            case STAFF -> 9;
            case HANDS -> 11;
        });
    }

    /** 描く範囲の半径(拡大後。大弓の矢・大斧の柄・槍の穂先のように足元の外へ張り出す物を含む)。 */
    public static int radius(Kind k) {
        int ext = (int) Math.round(S * switch (k) {
            case BOW -> 26;
            case AXE -> 19;
            case SPEARS -> 21;
            default -> 0;
        }) + 2;
        return Math.max(keep(k) + BLEND, ext);
    }

    /** 正面は地域の真ん中(地図の名前の所)へ向ける。 */
    private static Monument m(String id, Kind k, Continent.Region r, int x, int z) {
        int yaw = (int) Math.round(Math.toDegrees(Math.atan2(r.labelX - x, r.labelZ - z)));
        return new Monument(id, k, r, x, z, radius(k), yaw, null);
    }

    private static final Continent.Region RI = Continent.Region.RIEFE, EL = Continent.Region.ELDA, CA = Continent.Region.CALM,
            GL = Continent.Region.GLACIE, NO = Continent.Region.NOCTE, AS = Continent.Region.ASHVEL;

    /** 祭壇の外に立つ物(9。場所は monumentSearch の結果)。祭壇の 18 は ALTARS。合わせて 27(依頼者の指示 2026-12-07「27 のうち 18 を流用して残りは適当に配置」)。 */
    public static final List<Monument> ALL = List.of(
            m("riefe_shards", Kind.SHARDS, RI, -610, 340),
            m("riefe_hands", Kind.HANDS, RI, 230, 580),
            m("elda_spears", Kind.SPEARS, EL, -1500, -1250),
            m("elda_hands", Kind.HANDS, EL, -2020, -1610),
            m("calm_bow", Kind.BOW, CA, -2030, -3260),
            m("glacie_shield", Kind.SHIELD, GL, 1270, -3370),
            m("nocte_spears", Kind.SPEARS, NO, 1980, -1230),
            m("nocte_sword", Kind.SWORD, NO, 1380, -750),
            m("ashvel_hammer", Kind.HAMMER, AS, -240, -1770));

    // ---- ボスの祭壇(依頼者の指示 2026-12-07「ボスの祭壇をそれらと置き換えて」)。祭壇の場所・主・昼夜はそのまま、形を「平らな広場 + 脇に立つ建造物」に

    /** 祭壇ごとの形(主に合わせて選んだ)。 */
    public static Kind altarKind(String altarId) {
        return switch (altarId) {
            case "wind_hill_altar", "snow_crag_altar", "procession_altar" -> Kind.SWORD;
            case "quartz_grove_altar", "lion_gate_altar" -> Kind.SHIELD;
            case "sun_pond_altar", "coin_altar" -> Kind.HANDS;
            case "wolf_den_altar", "whale_bones_altar" -> Kind.AXE;
            case "stump_altar", "mirror_basin_altar", "archive_altar" -> Kind.STAFF;
            case "duel_altar", "throne_pit_altar" -> Kind.SHARDS;
            case "dry_well_altar", "sunken_bell_altar" -> Kind.BOW;
            default -> Kind.HAMMER;      // tax_court_altar, glacier_altar
        };
    }

    /** 祭壇から見た建造物の向き(度。0 = 北、90 = 東。monumentSearch で、道・拠点・狩場・洞窟・名所から離れた向きを選んだ)。 */
    static int altarDir(String altarId) {
        return switch (altarId) {
            case "quartz_grove_altar", "stump_altar" -> 270;
            case "sun_pond_altar" -> 135;
            case "duel_altar", "lion_gate_altar", "whale_bones_altar" -> 315;
            case "tax_court_altar" -> 45;
            case "sunken_bell_altar", "throne_pit_altar" -> 225;
            case "coin_altar" -> 90;
            default -> 0;     // wind_hill・wolf_den・dry_well・mirror_basin・procession・snow_crag・glacier・archive
        };
    }

    /** 祭壇の床の高さ(中心の地面。水の上なら水面の 1 つ上)。 */
    public static int altarFloor(int ground) {
        return Math.max(ground, WorldShape.SEA + 1);
    }

    /** 祭壇の中心から建造物の中心まで(足元の手前の縁が、戦う床の少し外に来る)。 */
    static int altarDist(EldaAltars.Altar a, Kind k) {
        return a.r() - 10 + keep(k);
    }

    static Monument altarMonument(EldaAltars.Altar a, int dirDeg) {
        Kind k = altarKind(a.id());
        double t = Math.toRadians(dirDeg);
        int dist = altarDist(a, k), x = a.x() + (int) Math.round(Math.sin(t) * dist), z = a.z() - (int) Math.round(Math.cos(t) * dist);
        int yaw = (int) Math.round(Math.toDegrees(Math.atan2(a.x() - x, a.z() - z)));
        if (k == Kind.BOW) yaw += 90;   // 矢を広場の上へ渡さない(横を向く)
        return new Monument(a.id() + "_monument", k, Continent.regionAt(a.x(), a.z()), x, z, radius(k), yaw, a);
    }

    private static final class Alt {
        static final List<Monument> L;

        static {
            List<Monument> out = new ArrayList<>();
            for (EldaAltars.Altar a : LeafeAltars.ALL) out.add(altarMonument(a, altarDir(a.id())));
            for (EldaAltars.Altar a : EldaAltars.EVERY) if (a != EldaAltars.THRONE_PIT) out.add(altarMonument(a, altarDir(a.id())));   // 灰に沈む玉座は専用の玉座の間(2026-12-10)
            L = List.copyOf(out);
        }
    }

    /** 版 127 まで灰に沈む玉座の祭壇の脇に立っていた物(版 128 で外した。その区画を描き直す)。 */
    static Monument oldThrone() {
        return altarMonument(EldaAltars.THRONE_PIT, altarDir(EldaAltars.THRONE_PIT.id()));
    }

    /** 祭壇の脇に立つ物(17。灰に沈む玉座を除く)。 */
    public static List<Monument> altars() {
        return Alt.L;
    }

    /** 全部(単独 + 祭壇)。 */
    public static List<Monument> every() {
        return Every.L;
    }

    private static final class Every {
        static final List<Monument> L;

        static {
            List<Monument> out = new ArrayList<>(ALL);
            out.addAll(Alt.L);
            L = List.copyOf(out);
        }
    }

    @org.jetbrains.annotations.Nullable
    static Monument forAltar(String altarId) {
        for (Monument m : Alt.L) if (m.altar().id().equals(altarId)) return m;
        return null;
    }

    /** 祭壇の列を描く(EldaAltars・LeafeAltars の overlay から。祭壇の円の中)。 */
    public static void altar(String altarId, int ax, int az, int r, int u, int v, double d, int x, int z, BlockState[] col, int h, int ground) {
        Monument m = forAltar(altarId);
        if (m != null) column(m, x, z, col, h);
    }

    private static final int SEED = WorldShape.SEED + 5300;

    // ---- 材

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    /** 地域ごとの材。[0] = 本体、[1] = 本体の混ぜ物(苔・ひび)、[2] = 金物、[3] = 光る所、[4] = 縁・握り。 */
    private static Block[] palette(Continent.Region r) {
        return switch (r) {
            case RIEFE -> new Block[] {Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.GOLD_BLOCK, Blocks.SEA_LANTERN, Blocks.POLISHED_ANDESITE};
            case ELDA -> new Block[] {Blocks.MOSSY_STONE_BRICKS, Blocks.MOSS_BLOCK, Blocks.WAXED_OXIDIZED_COPPER, Blocks.VERDANT_FROGLIGHT, Blocks.DEEPSLATE_BRICKS};
            case CALM -> new Block[] {Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.GOLD_BLOCK, Blocks.OCHRE_FROGLIGHT, Blocks.RED_SANDSTONE};
            case GLACIE -> new Block[] {Blocks.PACKED_ICE, Blocks.CALCITE, Blocks.BLUE_ICE, Blocks.SEA_LANTERN, Blocks.POLISHED_DIORITE};
            case NOCTE -> new Block[] {Blocks.DEEPSLATE_BRICKS, Blocks.MUD_BRICKS, Blocks.WAXED_WEATHERED_COPPER, Blocks.VERDANT_FROGLIGHT, Blocks.TUFF_BRICKS};
            case ASHVEL -> new Block[] {Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE, Blocks.SHROOMLIGHT, Blocks.BASALT};
        };
    }

    /** 使う材の全部(WorldShape が区画の材の表に入れる)。 */
    public static final List<Block> BLOCKS = blocks();

    private static List<Block> blocks() {
        LinkedHashSet<Block> out = new LinkedHashSet<>();
        for (Continent.Region r : Continent.Region.values()) for (Block b : palette(r)) out.add(b);
        out.add(Blocks.STONE);
        out.add(Blocks.COBBLESTONE);
        out.add(Blocks.MOSSY_COBBLESTONE);
        for (Block b : new Block[] {Blocks.POLISHED_DEEPSLATE, Blocks.BLACK_TERRACOTTA, Blocks.POLISHED_ANDESITE, Blocks.STRIPPED_DARK_OAK_WOOD, Blocks.BROWN_TERRACOTTA, Blocks.CHAIN, Blocks.WHITE_WOOL, Blocks.SNOW_BLOCK, Blocks.MOSS_BLOCK, Blocks.DEEPSLATE_TILES, Blocks.GRAY_TERRACOTTA, Blocks.SAND, Blocks.TUFF, Blocks.GRASS_BLOCK, Blocks.DIRT}) out.add(b);
        return List.copyOf(out);
    }

    // ---- 土台の高さ

    private static final class Ground {
        static final java.util.Map<String, Integer> Y = new java.util.HashMap<>();

        static {
            for (Monument m : every()) {
                EldaAltars.Altar a = m.altar();
                Y.put(m.id(), a == null ? WorldShape.height(m.x(), m.z()) : altarFloor(LeafeAltars.has(a) ? WorldShape.height(a.x(), a.z()) : WorldShape.height(a.x(), a.z())));
            }
        }
    }

    public static int baseY(Monument m) {
        return Ground.Y.get(m.id());
    }

    @org.jetbrains.annotations.Nullable
    public static Monument at(double x, double z) {
        for (Monument m : every()) if (m.inside(x, z)) return m;
        return null;
    }

    @org.jetbrains.annotations.Nullable
    public static Monument byId(String id) {
        for (Monument m : every()) if (m.id().equals(id)) return m;
        return null;
    }

    /** 描き直す区画(木を除く縁まで含める)。 */
    public static boolean near(int x, int z) {
        for (Monument m : every()) if (Math.abs(x - m.x()) <= m.r() + 16 && Math.abs(z - m.z()) <= m.r() + 16) return true;
        for (EldaAltars.Altar a : EldaAltars.EVERY) if (a.covers(x, z)) return true;
        for (EldaAltars.Altar a : LeafeAltars.ALL) if (a.covers(x, z)) return true;
        return false;
    }

    /** 版 123 までの単独の置き場所(版 124 で動かした。そこの区画も描き直して元の地面へ戻す)。 */
    private static final int[][] OLD = {{-90, 260}, {310, 500}, {-1500, -1250}, {-2020, -1530}, {-2070, -3260}, {1420, -3600}, {1740, -1030}, {1380, -750}, {-240, -1810}};

    public static boolean nearOld(int x, int z) {
        for (int[] o : OLD) if (Math.abs(x - o[0]) <= 26 + 16 && Math.abs(z - o[1]) <= 26 + 16) return true;
        return false;
    }

    public static boolean clearOfTrees(double x, double z) {
        for (Monument m : every()) if (Math.abs(x - m.x()) <= m.r() + 4 && Math.abs(z - m.z()) <= m.r() + 4) return true;
        return false;
    }

    // ---- 描く

    /** 形の高さの上限(土台から)。 */
    public static final int TOP = (int) Math.ceil(53 * S) + 2;

    /** 列 (x, z) に建造物を描く。地面の一番上 h。描いたら true(道・木・草花を足さない)。祭壇の円の中は祭壇の overlay に任せる。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        for (Monument m : every()) {
            if (!m.covers(x, z)) continue;
            EldaAltars.Altar a = m.altar();
            if (a != null && Math.hypot(x - a.x(), z - a.z()) < a.r()) return false;
            if (Math.hypot(x - m.x(), z - m.z()) >= m.r()) continue;
            column(m, x, z, col, h);
            return true;
        }
        return false;
    }

    /** 拡大の倍率(高い所では世界の天井に収まるよう小さくする)。 */
    static double scale(int b) {
        return Math.min(S, (WorldShape.MIN_Y + WorldShape.HEIGHT - 6 - b) / 53.0);
    }

    /** 1 列: 足元(と祭壇の戦う床)を平らにし、元の地面へなめらかに戻し、形を描く。 */
    static void column(Monument m, int x, int z, BlockState[] col, int h) {
        int b = baseY(m);
        EldaAltars.Altar a = m.altar();
        double dm = Math.hypot(x - m.x(), z - m.z()), da = a == null ? 1e9 : Math.hypot(x - a.x(), z - a.z());
        // 祭壇の円の中は前と同じ幅(半径 r − 4 で元の地面)で戻す
        double t = smooth(Math.min((dm - keep(m.kind())) / BLEND, a == null ? 9 : (da - EldaAltars.FLOOR_R) / (a.r() - 4.0 - EldaAltars.FLOOR_R)));
        if (t < 1) {
            BlockState top = get(col, h), under = get(col, h - 1);
            if (top.isAir() || !top.getFluidState().isEmpty() || !top.isSolid())
                top = of(m.region() == Continent.Region.CALM ? Blocks.SAND : m.region() == Continent.Region.ASHVEL ? Blocks.TUFF : Blocks.GRASS_BLOCK);
            if (under.isAir() || !under.getFluidState().isEmpty()) under = of(Blocks.DIRT);
            int ny = (int) Math.round(b + (h - b) * t);
            for (int y = Math.min(h, ny) - 4; y < ny; y++) set(col, y, y < ny - 3 ? of(Blocks.STONE) : under);
            set(col, ny, top);
            for (int y = ny + 1; y <= Math.max(h, ny) + TOP + 4; y++) if (!get(col, y).isAir()) set(col, y, of(Blocks.AIR));
        }
        if (dm >= m.r()) return;
        double ang = Math.toRadians(m.yaw()), u = x - m.x(), v = z - m.z();
        double sc = scale(b);
        double side = (u * Math.cos(ang) - v * Math.sin(ang)) / sc, fwd = (u * Math.sin(ang) + v * Math.cos(ang)) / sc;
        Block[] pal = palette(m.region());
        int y0 = b - (int) (6 * sc), n = TOP + (b - y0) + 2;
        int[] k = new int[n];
        for (int i = 0; i < n; i++) k[i] = shape(m.kind(), side, (y0 + i - b) / sc, fwd);
        for (int i = 0; i < n - 1; i++) {
            if (k[i] == 0 || k[i] == 5 && da <= EldaAltars.FLOOR_R) continue;   // 戦う床に崩れた石を置かない
            set(col, y0 + i, material(pal, k[i], x, y0 + i, z, k[i + 1] == 0, m.region()));
        }
    }

    private static BlockState material(Block[] pal, int k, int x, int y, int z, boolean open, Continent.Region r) {
        double n = Noise.rand01(x * 31 + y * 7, z * 17 - y * 13, SEED + 1);
        return switch (k) {
            case 1 -> {
                if (r == Continent.Region.GLACIE && open) yield of(Blocks.SNOW_BLOCK);
                if (r == Continent.Region.ELDA && open && n < 0.7) yield of(Blocks.MOSS_BLOCK);
                yield n < 0.22 ? of(pal[1]) : of(pal[0]);
            }
            case 2 -> of(pal[2]);
            case 3 -> of(pal[3]);
            case 4 -> of(pal[4]);
            case 6 -> rust(x, y, z) ? of(Blocks.BROWN_TERRACOTTA) : of(Blocks.POLISHED_DEEPSLATE);   // 鉄(錆の斑と、上から垂れた錆の筋)
            case 7 -> of(Blocks.POLISHED_ANDESITE);
            case 8 -> of(Blocks.STRIPPED_DARK_OAK_WOOD);
            case 9 -> of(Blocks.BLACK_TERRACOTTA);
            case 11 -> of(Blocks.CHAIN);
            case 12 -> of(Blocks.WHITE_WOOL);
            case 13 -> rust(x, y, z) ? of(Blocks.BROWN_TERRACOTTA) : of(Blocks.DEEPSLATE_TILES);    // 刃の面から刃先へ落ちる面
            case 15 -> of(Blocks.GRAY_TERRACOTTA);    // 革の巻きの重なり
            default -> n < 0.5 ? of(Blocks.MOSSY_COBBLESTONE) : of(Blocks.COBBLESTONE);   // 5 = 崩れた石
        };
    }

    private static boolean rust(int x, int y, int z) {
        if (Noise.rand01(Math.floorDiv(x, 3) + Math.floorDiv(y, 4) * 7, Math.floorDiv(z, 3) - Math.floorDiv(y, 4) * 5, SEED + 3) < 0.06) return true;
        return Noise.rand01(x, z, SEED + 4) < 0.05 && Noise.rand01(x + Math.floorDiv(y, 7) * 13, z, SEED + 5) < 0.6;
    }

    private static void set(BlockState[] col, int y, BlockState s) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = s;
    }

    private static BlockState get(BlockState[] col, int y) {
        int i = y - WorldShape.MIN_Y;
        return i >= 0 && i < col.length ? col[i] : of(Blocks.AIR);
    }

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    // ---- 形(横 s・高さ y・前 f。土台の地面 = 0。返す値: 0 = 無い、1 = 本体、2 = 金物、3 = 光る所、4 = 縁・握り、5 = 崩れた石)

    static int shape(Kind k, double s, double y, double f) {
        return switch (k) {
            case SWORD -> sword(s, y, f);
            case SPEARS -> spears(s, y, f);
            case AXE -> axe(s, y, f);
            case HAMMER -> hammer(s, y, f);
            case SHARDS -> shards(s, y, f);
            case BOW -> bow(s, y, f);
            case SHIELD -> shield(s, y, f);
            case STAFF -> staff(s, y, f);
            case HANDS -> hands(s, y, f);
        };
    }

    /** 点から線分までの距離。 */
    static double seg(double px, double py, double pz, double ax, double ay, double az, double bx, double by, double bz) {
        double dx = bx - ax, dy = by - ay, dz = bz - az, l = dx * dx + dy * dy + dz * dz;
        double t = l == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy + (pz - az) * dz) / l));
        return Math.sqrt(Math.pow(px - ax - dx * t, 2) + Math.pow(py - ay - dy * t, 2) + Math.pow(pz - az - dz * t, 2));
    }

    static boolean ell(double s, double y, double f, double cs, double cy, double cf, double rs, double ry, double rf) {
        double a = (s - cs) / rs, b = (y - cy) / ry, c = (f - cf) / rf;
        return a * a + b * b + c * c <= 1;
    }

    /** 前へ lean 度だけ傾けた座標(足元を軸に)。 */
    private static double[] lean(double y, double f, double deg) {
        double a = Math.toRadians(deg);
        return new double[] {y * Math.cos(a) + f * Math.sin(a), f * Math.cos(a) - y * Math.sin(a)};
    }

    /** 足元の崩れた石の輪(半径 rr、高さ 0〜2)。 */
    private static boolean rubble(double s, double y, double f, double rr) {
        double d = Math.hypot(s, f);
        if (d > rr || y < 0 || y > 2) return false;
        double n = Noise.rand01((int) Math.floor(s * 0.7) + 91, (int) Math.floor(f * 0.7) - 37, SEED + 2);
        return y < (1 - d / rr) * 3.2 * n;
    }

    // 武器は写実寄り(依頼者の指示 2026-12-07「武器の形もっとかっこよく、剣はベルセルクの大剣とかそういうリアル寄りのやつで」)。
    // 考え方だけを借りる: 飾りの無い鉄の塊のような厚く幅広い刃・刃こぼれ・錆・革を巻いた握り・木の柄と鉄の帯。光る所は杖と両手の宝珠と浮く大剣の割れ目だけ。
    // 返す値: 6 = 鉄、7 = 研いだ刃先、8 = 木、9 = 革、11 = 弦(鎖)、12 = 矢羽根

    // 突き立つ大剣(鉄の塊のような厚く幅広い刃: 平らな面から刃先へ落ちる面・研いだ刃先・深さの違う刃こぼれ。真ん中が厚い棒の鍔と先の瘤と鋲、
    // 斜めに巻いた革の握り、丸い柄頭と頭金。鍔の片方の先から地面へ垂れる切れた鎖。切っ先は地中。前と横へ少し傾く)
    static int sword(double s, double y, double f) {
        if (Math.hypot(s - 11.3, f - 5.6) <= 0.3 && y >= 9 && y <= 35) return 11;   // 垂れた鎖(鍔の右の先から)
        if (y >= 0 && y < 0.6 && seg(s, y, f, 11.3, 0.3, 7, 14.5, 0.3, 9.5) <= 0.3) return 11;   // 地面に落ちた切れ端
        double[] l = lean(y, f, 9);
        double up = l[0], fb = l[1];
        double ra = Math.toRadians(5), ss = s * Math.cos(ra) - up * Math.sin(ra);
        up = s * Math.sin(ra) + up * Math.cos(ra);
        s = ss;
        double as = Math.abs(s), afb = Math.abs(fb);
        if (up >= -10 && up < 36) {
            double w = 4.0 + 0.6 * (up + 10) / 46;
            if (up < -4) w *= Math.max(0, (up + 10) / 6.0);
            double core = Math.max(0, w - 2.0);
            double th = as <= core ? 1.9 : 1.9 - 1.5 * (as - core) / Math.max(0.1, w - core);
            if (as <= w && afb <= th) {
                double nick = Noise.rand01((int) Math.floor(up * 1.3), s > 0 ? 7 : -7, SEED + 11);
                if (nick < 0.24 && as > w - (0.5 + nick * 5)) return 0;   // 刃こぼれ
                if (as > w - 0.7) return 7;
                return as > core ? 13 : 6;
            }
        }
        if (up >= 35 && up < 39.4 && as <= 2.4 && afb <= 2.3) return 6;   // 鍔の真ん中の塊
        if (up >= 36 && up < 38.8) {
            double droop = Math.max(0, as - 4.5) * 0.2, g = up - 36 + droop, tg = 1.7 - Math.max(0, as - 6) * 0.2;
            if (as <= 8.0 && afb <= tg && g >= -0.1 && g <= 2.7) return afb > tg - 0.45 && ((int) Math.floor(as)) % 2 == 1 && Math.abs(g - 1.3) < 0.45 ? 7 : 6;   // 腕と鋲
        }
        if (ell(as, up, fb, 8.2, 37.4 - 3.7 * 0.2, 0, 1.25, 1.35, 1.25)) return 6;   // 腕の先の瘤
        if (up >= 39.4 && up < 48.6 && Math.hypot(s, fb) <= 1.35) {   // 斜めに巻いた革
            double a = Math.atan2(fb, s) / (Math.PI / 2);
            return Math.floorMod((int) Math.floor(up * 1.6 + a * 1.5), 3) == 0 ? 15 : 9;
        }
        if (ell(s, up, fb, 0, 50.0, 0, 2.3, 1.7, 2.3)) return 6;   // 柄頭
        if (up >= 51.5 && up < 52.3 && Math.hypot(s, fb) <= 1.0) return 7;   // 頭金
        // 刃の入った所の盛り上がった割れた地面
        double d = Math.hypot(s, f);
        if (d >= 3 && d <= 10 && y >= 0 && y < 2.6) {
            double n = Noise.rand01((int) Math.floor(Math.atan2(f, s) * 4) + 31, (int) Math.floor(d / 2.5), SEED + 12);
            double hgt = (1 - Math.abs(d - 5.5) / 4.5) * 2.6 * n;
            if (y < hgt) return 5;
        }
        return rubble(s, y, f, 13) ? 5 : 0;
    }

    // 槍の輪(翼のついた槍 6 本が外へ傾いて輪に立つ。木の柄・鉄の口金と翼・木の葉の形の穂先に鎬)
    static int spears(double s, double y, double f) {
        if (Math.hypot(s, f) <= 3.2 && y >= 0 && y <= 2) return y >= 2 ? 1 : 4;
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + 0.3, cs = Math.cos(a), cf = Math.sin(a);
            double bx = cs * 9, bz = cf * 9, tx = bx + cs * 6, tz = bz + cf * 6, ty = 28 - i % 2 * 4;
            double dx = tx - bx, dy = ty + 3, dz = tz - bz, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double ux = dx / len, uy = dy / len, uz = dz / len;
            double ps = s - bx, py = y + 3, pf = f - bz, along = ps * ux + py * uy + pf * uz;
            double qx = ps - ux * along, qy = py - uy * along, qz = pf - uz * along;
            // 刃の面は輪の接線の向き
            double tnx = -cf, tnz = cs, qt = qx * tnx + qz * tnz, qn = Math.sqrt(Math.max(0, qx * qx + qy * qy + qz * qz - qt * qt));
            double r = Math.sqrt(qx * qx + qy * qy + qz * qz);
            if (along < 0 || along > len + 11) continue;
            if (along <= len - 2 && r <= 0.75) return 8;
            if (along > len - 2 && along <= len + 0.5 && r <= 1.05) return 6;   // 口金
            if (along > len - 0.5 && along <= len + 0.6 && Math.abs(qt) <= 2.4 && qn <= 0.6) return 6;   // 翼
            double t = (along - len - 0.5) / 10.5;
            if (t >= 0 && t <= 1) {
                double w = 2.0 * Math.sin(Math.PI * Math.min(1, t * 0.8 + 0.18)) * (t > 0.75 ? (1 - t) / 0.25 * 0.8 + 0.2 : 1);
                if (Math.abs(qt) <= Math.max(0.45, w) && qn <= 0.7 - 0.3 * Math.abs(qt) / Math.max(w, 0.5)) return Math.abs(qt) > w - 0.7 ? 7 : 6;
            }
        }
        return rubble(s, y, f, 13) && Math.hypot(s, f) > 5 ? 5 : 0;
    }

    // 割れた大岩に食い込む髭の大斧(刃は岩の割れ目に沈み、木の柄が斜めに突き出す。鉄の口金・柄の帯・後ろの小さな槌頭)
    static int axe(double s, double y, double f) {
        double ang = Math.toRadians(58), uy = Math.sin(ang), uz = -Math.cos(ang), ny = -uz, nz = uy;
        double py = y - 10, pz = f, a = py * uy + pz * uz, p = py * ny + pz * nz, as = Math.abs(s);
        double rh = Math.hypot(p, s);
        if (a >= 2.5 && a <= 30 && rh <= 1.1) return a <= 9 && rh > 0.6 ? 6 : a >= 24 ? 9 : 8;
        if (a > 30 && a <= 31.6 && rh <= 1.5) return 6;
        if (Math.abs(a) <= 2.5 && Math.abs(p) <= 2.2 && as <= 1.6) return 6;   // 口金
        if (p >= 2.2 && p <= 4.2 && Math.abs(a) <= 1.8 && as <= 1.4) return 6;   // 槌頭
        if (p < -2.2 && p >= -14) {
            double t = (-p - 2.2) / 11.8, amax = 2.5 + 1.2 * t, amin = -2.5 - 6.0 * t * t;
            if (a >= amin && a <= amax && as <= 1.25 - 0.65 * t) {
                double mid = (amax + amin) / 2, half = (amax - amin) / 2, pe = -14 + 1.8 * Math.pow((a - mid) / half, 2);
                if (p >= pe) return p < pe + 1.4 ? 7 : 6;
            }
        }
        if (ell(s, y, f, 0, 2, 0, 9.5, 7.5, 8.5) && !(as < 1.9 && y > 3.5)) return y > 6 ? 1 : 5;   // 岩と、刃の沈む割れ目
        return 0;
    }

    // 頭を地につけて立つ戦鎚(角を落とした鉄の塊の頭・張り出した打面・反対側の嘴・柄を包む鉄の帯・革の握り・柄頭)
    static int hammer(double s, double y, double f) {
        double cy = y - 4.5;
        if (y >= 0 && y <= 9) {
            if (Math.abs(s) <= 7 && Math.abs(f) <= 4.5 && Math.abs(cy) <= 4.5 && Math.abs(f) + Math.abs(cy) <= 7.2) {
                if (s >= 6.2) return 7;
                return Math.abs(s) >= 2.8 && Math.abs(s) <= 3.8 ? 9 : 6;   // 頭を締める帯の溝
            }
            if (s > 7 && s <= 8.4 && Math.abs(f) <= 4 && Math.abs(cy) <= 4 && Math.abs(f) + Math.abs(cy) <= 6.4) return 7;
            if (s < -7 && s >= -16) {
                double t = (-s - 7) / 9, r = 3.4 * (1 - t) + 0.4;
                if (Math.abs(f) <= r && Math.abs(cy + t * 2.2) <= r) return t > 0.7 ? 7 : 6;
            }
        }
        if (y > 9 && y <= 42) {
            double rr = Math.hypot(s, f);
            if (y <= 17 && rr <= 1.75 && (Math.abs(s) <= 0.5 || Math.abs(f) <= 0.5)) return 6;
            if (rr <= 1.3) return y >= 31 && y <= 40 ? ((int) y % 3 == 0 ? 6 : 9) : 8;
        }
        if (ell(s, y, f, 0, 43.2, 0, 1.9, 1.5, 1.9)) return 6;
        return rubble(s, y, f, 11) && (Math.abs(s) > 9 || Math.abs(f) > 6) ? 5 : 0;
    }

    // 宙に浮く砕けた大剣(跪く騎士の像の代わり。依頼者 2026-12-07「戦士の像ダサすぎるな 改良できないなら別の神秘的なもの置いて」)。
    // 二段の円い台座と光る輪の刻み、四隅の光る帯の石柱。その上に、切っ先を下にした大剣が 5 つに割れたまま、少しずつずれて回った形で浮く。
    // 割れた面が光り、まわりを光る粒が螺旋に回る
    private static final double[][] PIECES = {   // 下の端・上の端・回り(ラジアン)・横のずれ・前のずれ
        {8, 13.2, 0.25, 0.7, -0.4}, {14.6, 20.6, -0.18, -0.6, 0.35}, {22.0, 28.2, 0.12, 0.45, 0.55}, {29.6, 35.6, -0.22, -0.35, -0.3}, {37.0, 53, 0.05, 0, 0}};

    static int shards(double s, double y, double f) {
        double rr = Math.hypot(s, f);
        // 台座
        if (y >= 0 && y < 1.2 && rr <= 10) return rr > 9.3 ? 4 : 1;
        if (y >= 1.2 && y < 2.4 && rr <= 7.5) {
            if (y >= 1.9 && (Math.abs(rr - 6.2) < 0.35 || rr < 5.8 && Math.abs(Math.sin(Math.atan2(f, s) * 4)) < 0.06 * 6 / Math.max(rr, 1) && rr > 2)) return 3;
            return rr > 7 ? 4 : 1;
        }
        // 四隅の石柱
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2, ps = s - Math.cos(a) * 12.5, pf = f - Math.sin(a) * 12.5;
            double half = 1.1 - 0.035 * Math.max(0, y);
            if (y >= 0 && y < 14 && Math.abs(ps) <= half && Math.abs(pf) <= half) return Math.abs(y - 11) < 0.5 ? 3 : y < 1.2 ? 4 : 1;
            if (y >= 14 && y < 15.6 && Math.abs(ps) + Math.abs(pf) <= (15.6 - y) * 0.6) return 4;
        }
        // 光る粒
        for (int i = 0; i < 7; i++) {
            double a = i * 2.4, h = 11 + i * 4.3;
            if (ell(s, y, f, Math.cos(a) * 6.5, h, Math.sin(a) * 6.5, 0.45, 0.45, 0.45)) return 3;
        }
        // 割れた大剣
        for (int i = 0; i < PIECES.length; i++) {
            double[] p = PIECES[i];
            if (y < p[0] || y >= p[1]) continue;
            double c = Math.cos(p[2]), sn = Math.sin(p[2]), ls = (s - p[3]) * c - (f - p[4]) * sn, lf = (s - p[3]) * sn + (f - p[4]) * c;
            double as = Math.abs(ls), afb = Math.abs(lf);
            boolean seam = (i > 0 && y < p[0] + 0.5) || (i < PIECES.length - 1 && y >= p[1] - 0.5);
            if (y < 40) {
                double w = 3.2 * Math.min(1, (y - 7.6) / 4.5);
                double core = Math.max(0, w - 1.6), th = as <= core ? 1.5 : 1.5 - 1.1 * (as - core) / Math.max(0.1, w - core);
                if (as <= w && afb <= th) return seam ? 3 : as > w - 0.6 ? 7 : as > core ? 13 : 6;
                continue;
            }
            if (y < 42.4) {
                if (as <= 2 && afb <= 1.9) return 6;
                double g = y - 40.4 + Math.max(0, as - 4) * 0.18;
                if (as <= 7 && afb <= 1.4 && g >= -0.1 && g <= 2.1) return 6;
                if (ell(as, y, lf, 7.1, 41.0, 0, 1.0, 1.1, 1.0)) return 3;   // 鍔の先の光る玉
                continue;
            }
            if (y < 49 && Math.hypot(ls, lf) <= 1.15) return Math.floorMod((int) Math.floor(y * 1.6 + Math.atan2(lf, ls) * 1.0), 3) == 0 ? 15 : 9;
            if (ell(ls, y, lf, 0, 50.2, 0, 1.9, 1.4, 1.9)) return 6;
            if (y >= 51.4 && y < 52.6 && Math.hypot(ls, lf) <= 0.8) return 3;
        }
        return 0;
    }

    // 地に立てた反りの大弓(木の弓幹・反り返った先・角の弭・革の握り・鎖の弦・番えた矢と広い鏃と矢羽根)
    static int bow(double s, double y, double f) {
        final double tipF = 2.5;
        if (y >= 1 && y <= 45 && Math.abs(s) <= 1.4) {
            double t = (y - 1) / 44.0;
            double c = 10 * Math.sin(Math.PI * t) + 3.5 * (Math.exp(-Math.pow(t / 0.07, 2)) + Math.exp(-Math.pow((1 - t) / 0.07, 2)));
            double th = 0.8 + 0.9 * Math.sin(Math.PI * t);
            if (Math.abs(f - c) <= th) return t < 0.03 || t > 0.97 ? 6 : Math.abs(t - 0.5) < 0.07 ? 9 : 8;
        }
        if (y >= 2 && y <= 44 && Math.abs(s) <= 0.5 && f >= tipF - 0.5 && f < tipF + 0.5) return 11;
        double ay = 23, as = 1.6;
        if (Math.hypot(s - as, y - ay) <= 0.55 && f >= tipF - 0.5 && f <= 20) return 8;
        if (f > 20 && f <= 24.5 && Math.abs(y - ay) <= 0.5 && Math.abs(s - as) <= (24.5 - f) * 0.5) return f > 23 ? 7 : 6;
        if (f >= tipF && f <= tipF + 3.5 && Math.abs(s - as) < 0.5 && Math.abs(y - ay) <= 1.7) return 12;
        if (f >= tipF && f <= tipF + 3.5 && Math.abs(y - ay) < 0.5 && Math.abs(s - as) <= 1.7) return 12;
        if (y >= 0 && y < 3 && Math.hypot(s, f - 2) <= 3.6) return 4;
        return rubble(s, y, f, 9) ? 5 : 0;
    }

    // 半ば埋もれた騎士の盾(上が平らで下が尖る形・木の板・鉄の縁と帯・真ん中の鉄の突起・地域の色の斜めの帯。後ろへ傾く。折れた槍 2 本)
    static int shield(double s, double y, double f) {
        double[] l = lean(y - 4, f, -22);
        double up = l[0], fb = l[1], as = Math.abs(s);
        double half = up >= -2 ? 11 : 11 * (1 - Math.pow((-2 - up) / 15, 1.5));
        if (up <= 13 && up >= -17 && as <= half) {
            double bulge = 0.7 * (1 - Math.pow(as / 11, 2)), d = fb - bulge;
            if (Math.abs(d) <= 0.9) {
                double edge = Math.min(13 - up, half - as);
                if (edge < 1.3) return 6;
                if (Math.abs(up - 8) < 0.6 || Math.abs(up + 5) < 0.6) return 6;
                if (Math.abs(s + up * 0.7 - 1) < 2.3) return 2;
                return ((int) Math.floor(s + 11)) % 4 == 0 ? 9 : 8;
            }
        }
        if (ell(s, up, fb, 0, 3, 1.4, 3.1, 3.1, 1.9)) return Math.hypot(s, up - 3) > 2.3 ? 7 : 6;
        if (seg(s, y, f, 12, -2, 5, 15, 14, 9) <= 0.7 || seg(s, y, f, -13, -2, 6, -15, 11, 2) <= 0.7) return 8;
        if (seg(s, y, f, 15, 14, 9, 15.6, 17, 9.8) <= 0.8 || seg(s, y, f, -15, 11, 2, -15.4, 14, 1.4) <= 0.8) return 6;
        return rubble(s, y, f, 15) && Math.hypot(s, f) > 9 ? 5 : 0;
    }

    // 浮かぶ結晶の大杖(木の柄に光る螺旋の刻み・鉄の口金・結晶を抱える 4 本の爪・まわりに浮き石)
    static int staff(double s, double y, double f) {
        double rr = Math.hypot(s, f);
        if (y >= 0 && y < 33 && rr <= 1.15) {
            if ((int) Math.floor(y) % 8 == 0) return 6;
            double a = Math.atan2(f, s), ph = (y * 0.45) % (2 * Math.PI);
            return Math.abs(Math.sin(a - ph)) < 0.3 ? 3 : 8;
        }
        if (y >= 33 && y < 35.5 && rr <= 1.8) return 6;
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 + Math.PI / 4, c = Math.cos(a), d = Math.sin(a);
            if (seg(s, y, f, c * 1.4, 35, d * 1.4, c * 4.6, 39.5, d * 4.6) <= 0.7 || seg(s, y, f, c * 4.6, 39.5, d * 4.6, c * 2.2, 45, d * 2.2) <= 0.6) return 6;
        }
        if (Math.abs(s) + Math.abs(f) + Math.abs(y - 40.5) / 2.0 <= 2.6) return 3;
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 + 0.6;
            if (ell(s, y, f, Math.cos(a) * 7, 18 + i * 3.5, Math.sin(a) * 7, 1.6, 1.2, 1.6)) return 1;
        }
        if (y >= 0 && y < 2 && rr <= 3) return 4;
        return rubble(s, y, f, 8) ? 5 : 0;
    }

    // 宝珠を捧げる石の両手(地面から突き出た前腕、上を向いた掌、指、光る宝珠)
    static int hands(double s, double y, double f) {
        if (ell(s, y, f, 0, 16.5, 0.5, 2.8, 2.8, 2.8)) return 3;
        for (int i = -1; i <= 1; i += 2) {
            if (seg(s, y, f, i * 7, -3, -0.5, i * 4.2, 11, 0) <= 2.7) return 1;
            if (ell(s, y, f, i * 2.6, 12.6, 0.6, 2.8, 1.5, 3.3)) return 1;
            for (int j = 0; j < 4; j++) {
                double fz = -2.2 + j * 1.45;
                if (seg(s, y, f, i * 0.6, 13.2, fz, -i * 0.4, 16.5 + (j == 1 || j == 2 ? 1 : 0), fz * 1.15) <= 0.75) return 1;
            }
            if (seg(s, y, f, i * 4.6, 13, 2.8, i * 3.0, 16.8, 3.9) <= 0.85) return 1;   // 親指
            if (Math.abs(y - 6) < 0.5 && seg(s, y, f, i * 7, -3, -0.5, i * 4.2, 11, 0) <= 2.9) return 2;   // 腕輪
        }
        return rubble(s, y, f, 10) ? 5 : 0;
    }

    // ---- 置き場所を探す(GameTest monumentSearch から。結果を ALL と altarDir に書き写す)

    /** 足元と張り出しが、道・拠点・狩場・洞窟・名所・ダンジョン・人・ほかの大きな配置と重ならないか(skipX, skipZ の祭壇は除く)。 */
    static boolean clear(Continent.Region region, int x, int z, int keep, int reach, int tol, @org.jetbrains.annotations.Nullable EldaAltars.Altar own) {
        if (Continent.regionAt(x, z) != region) return false;
        int c = WorldShape.height(x, z), lo = c, hi = c;
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            for (int rr : new int[] {keep / 2, keep, keep + BLEND}) {
                int px = x + (int) Math.round(Math.cos(a) * rr), pz = z + (int) Math.round(Math.sin(a) * rr);
                if (Continent.regionAt(px, pz) != region) return false;
                if (own != null && Math.hypot(px - own.x(), pz - own.z()) < own.r()) continue;
                int h = WorldShape.height(px, pz);
                if (rr <= keep) {
                    lo = Math.min(lo, h);
                    hi = Math.max(hi, h);
                }
                if (h <= WorldShape.SEA + 1) return false;
                if (WorldShape.keepClearExcept(px, pz, own == null ? Double.NaN : own.x(), own == null ? Double.NaN : own.z()) < 4) return false;
            }
        }
        if (hi - lo > tol) return false;
        if (WorldLayout.siteDist(x, z, 400) < reach + 40) return false;
        for (WorldLayout.Road rd : WorldLayout.ROADS) if (rd.dist(x, z) < reach + 8) return false;
        for (WorldLayout.Zone zn : WorldLayout.ZONES) if (Math.hypot(x - zn.x(), z - zn.z()) < zn.radius() + reach + 4) return false;
        for (int dx = -reach - 8; dx <= reach + 8; dx += 6)
            for (int dz = -reach - 8; dz <= reach + 8; dz += 6) {
                int px = x + dx, pz = z + dz;
                if (ColossusLayout.covers(px, pz) || TreeLayout.covers(px, pz) || BonesLayout.covers(px, pz) || WaterfallLayout.covers(px, pz) || AshLayout.covers(px, pz)
                        || AshCapitalLayout.covers(px, pz) || AshFerryLayout.covers(px, pz) || FortressLayout.covers(px, pz) || SkyVillage.covers(px, pz) || GoblinFortLayout.covers(px, pz)) return false;
            }
        return true;
    }

    /** 祭壇ごとに、建造物を置ける向き(45 度ごと。高さの差の小さい順)。 */
    public static List<int[]> altarDirs(EldaAltars.Altar a, int tol) {
        Kind k = altarKind(a.id());
        Continent.Region region = Continent.regionAt(a.x(), a.z());
        List<int[]> out = new ArrayList<>();
        for (int dir = 0; dir < 360; dir += 45) {
            Monument m = altarMonument(a, dir);
            if (clear(region, m.x(), m.z(), keep(k), m.r(), tol, a)) out.add(new int[] {dir, m.x(), m.z()});
        }
        return out;
    }

    /** 地域の中の単独の候補(格子 step で探し、互いと祭壇の建造物から apart 以上離す)。 */
    public static List<int[]> search(Continent.Region region, Kind k, int step, int apart, int max, int tol, List<int[]> taken) {
        List<int[]> out = new ArrayList<>();
        int cx = region.labelX, cz = region.labelZ;
        for (int ring = 0; ring <= 1400 && out.size() < max; ring += step)
            for (int dx = -ring; dx <= ring && out.size() < max; dx += step)
                for (int dz = -ring; dz <= ring && out.size() < max; dz += step) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = cx + dx, z = cz + dz;
                    boolean far = true;
                    for (int[] o : out) if (Math.hypot(o[0] - x, o[1] - z) < apart) far = false;
                    for (int[] o : taken) if (Math.hypot(o[0] - x, o[1] - z) < apart) far = false;
                    for (EldaAltars.Altar a : EldaAltars.EVERY) if (Math.hypot(a.x() - x, a.z() - z) < a.r() + 130 + radius(k)) far = false;
                    for (EldaAltars.Altar a : LeafeAltars.ALL) if (Math.hypot(a.x() - x, a.z() - z) < a.r() + 130 + radius(k)) far = false;
                    if (far && clear(region, x, z, keep(k), radius(k), tol, null)) out.add(new int[] {x, z});
                }
        return out;
    }
}
