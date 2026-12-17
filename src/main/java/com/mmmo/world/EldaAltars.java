package com.mmmo.world;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * エルダ大森林のボス祭壇 3(P4。純関数。依頼者の決定 2026-11-13)。
 * 苔狼の王 = 岩の巣の窪地(岩山に囲まれた窪地、北に巣穴の口と遠吠えの岩、骨の山)、
 * 歩く古樹 = 大切り株の広場(森を伐り開いた丸い広場、北の端に巨大な切り株)、
 * 虚ろの騎士 = 崩れた決闘場(低い壁と柱の残る丸い石の闘技場、真ん中に剣を突き立てた台)。
 * 祭壇(捧げ物を使う所)は altar()、ボスが出る所は bossSpot()。土台の高さは中心の地面を初めて使う時に測る。
 * ノクト湿地の 3(依頼者の決定 2026-11-15)は一覧 NOCT、形は NoctAltarShapes。全部の一覧は EVERY(地形・呼び出しはこれを回す)。
 */
public final class EldaAltars {

    /** DEN・STUMP・ARENA = エルダ、HILL・GROVE・POND = リーフェ(LeafeAltars)、WELL・LION・BASIN・COURT = カルム、PROCESSION・BELL・WHALE = ノクト(NOCT)、CRAG・GLACIER・SHRINE = グラシエ(P4)。 */
    public enum Kind { DEN, STUMP, ARENA, HILL, GROVE, POND, WELL, LION, BASIN, PROCESSION, BELL, WHALE, CRAG, GLACIER, SHRINE, COURT, ARCHIVE, THRONE }

    /**
     * @param boss ボスの名前(rpg/altars/&lt;祭壇&gt;.json と同じ)
     * @param r    描く範囲の半径(木を避ける範囲 = r + 4)
     */
    public record Altar(String id, Kind kind, String boss, int x, int z, int r) {
        public boolean covers(int px, int pz) {
            return Math.abs(px - x) <= r && Math.abs(pz - z) <= r;
        }
    }

    public static final Altar WOLF_DEN = new Altar("wolf_den_altar", Kind.DEN, "moss_wolf_king", -2240, -1220, 34);
    public static final Altar STUMP = new Altar("stump_altar", Kind.STUMP, "walking_ancient", -1380, -1830, 34);
    public static final Altar ARENA = new Altar("duel_altar", Kind.ARENA, "hollow_knight", -1700, -2440, 32);
    public static final List<Altar> ALL = List.of(WOLF_DEN, STUMP, ARENA);
    // ノクト湿地: 葬列の参道 → 終わらない葬列、沈み鐘の池 → 沈み鐘の大宿借り、鯨の骨の浜 → 恨みの鯨
    public static final Altar PROCESSION = new Altar("procession_altar", Kind.PROCESSION, "endless_procession", 1150, -1750, 34);
    public static final Altar SUNKEN_BELL = new Altar("sunken_bell_altar", Kind.BELL, "bell_hermit", 1390, -2246, 34);
    public static final Altar WHALE_BONES = new Altar("whale_bones_altar", Kind.WHALE, "grudge_whale", 1900, -2096, 34);
    public static final List<Altar> NOCT = List.of(PROCESSION, SUNKEN_BELL, WHALE_BONES);

    /**
     * カルム荒野のボス祭壇 3(依頼者の決定 2026-11-14)。
     * 砂の大蛇 = 干上がった井戸の窪地(沈んだ干潟の床、北に古い井戸の口 = 祭壇)、
     * 金の獅子 = 獅子の門の台座(石畳の広場、北に崩れた門と空の台座 = 祭壇、南に残った片方の獅子の台)、
     * 蜃気楼の女王狐 = 鏡の水盤(石英の床と、輪の浅い水の鏡、北の鏡の台 = 祭壇)。
     */
    public static final Altar DRY_WELL = new Altar("dry_well_altar", Kind.WELL, "sand_serpent", -2260, -3030, 34);
    public static final Altar LION_GATE = new Altar("lion_gate_altar", Kind.LION, "gold_lion", -925, -3440, 34);
    public static final Altar MIRROR_BASIN = new Altar("mirror_basin_altar", Kind.BASIN, "mirage_queen", -1380, -4060, 34);
    /** 沈んだ徴税の中庭(天秤の徴税人。依頼者の指示 2026-11-19「カルムの沈んだ中庭の主」)。狩場の沈んだ中庭の東南東、狩場に重ならない所。 */
    public static final Altar TAX_COURT = new Altar("tax_court_altar", Kind.COURT, "tax_collector", -840, -3880, 34);
    public static final List<Altar> CALM = List.of(DRY_WELL, LION_GATE, MIRROR_BASIN, TAX_COURT);

    /** グラシエ山脈の祭壇 3(P4。依頼者の決定 2026-11-15: 主は案 A「獣・獣・人」)。置き場所は地形を調べて、平らで拠点・道・狩場・洞窟・ダンジョンから離れた所。 */
    public static final Altar SNOW_CRAG = new Altar("snow_crag_altar", Kind.CRAG, "snow_leopard_queen", 1220, -2690, 34);
    public static final Altar GLACIER_HILL = new Altar("glacier_altar", Kind.GLACIER, "ice_ape_king", 1503, -2876, 34);
    public static final Altar COIN_SHRINE = new Altar("coin_altar", Kind.SHRINE, "coin_agent", 1100, -2930, 34);
    public static final List<Altar> GLACIE = List.of(SNOW_CRAG, GLACIER_HILL, COIN_SHRINE);

    /** 灰都アシュヴェルの本島の祭壇(灰の不死鳥。依頼者の指示 2026-11-20「本島」)。本島の東、都の台地と火山から離れた平らな所(地形を調べて決めた)。 */
    public static final Altar ARCHIVE = new Altar("archive_altar", Kind.ARCHIVE, "ash_phoenix", 200, -1675, 34);
    /**
     * 灰に沈む玉座(灰都の裏ボス「灰に沈む王」。2026-11-29)。本島の南、都と記録庫と火山と夜の槍騎士の狩場から離れた平らな所(地形を調べて決めた。私の判断)。
     * 焼けた宮殿の床が沈んだ窪地に、崩れた壁と北の割れた玉座。王の体と灰の山は模型(動かない王)。
     */
    public static final Altar THRONE_PIT = new Altar("throne_pit_altar", Kind.THRONE, "sunken_ash_king", -60, -1405, 34);
    public static final List<Altar> ASHVEL = List.of(ARCHIVE, THRONE_PIT);

    /** 全部の地域の祭壇(地形・呼び出しはこれを回す)。 */
    public static final List<Altar> EVERY = java.util.stream.Stream.of(ALL, CALM, NOCT, GLACIE, ASHVEL).flatMap(List::stream).toList();

    /** 戦う所の半径(平らな床)、整地の外の縁。 */
    public static final int FLOOR_R = 20, BLEND_R = 30;
    /** 窪地: 床の深さ、岩の縁の高さ。決闘場: 壁の内と外の半径。 */
    public static final int DEN_SINK = 3, DEN_RIM = 7;
    /** 井戸の窪地の床の深さ。水盤: 水の輪の内と外の半径。獅子の門: 柱の東西と高さ。 */
    public static final int WELL_SINK = 4, GATE_U = 6, GATE_H = 11;
    /** 徴税の中庭の床の深さ、天秤の像の柱の高さ・竿の半分の長さ。 */
    public static final int COURT_SINK = 3, SCALE_H = 9, SCALE_U = 6;
    public static final double POOL_IN = 12, POOL_OUT = 17.5;
    public static final double ARENA_IN = 18, ARENA_OUT = 19.6;
    /** 祭壇(捧げ物)の場所(中心からの南北。窪地 = 巣穴の前、広場 = 切り株の前、決闘場 = 南の入口の内側)。 */
    public static int altarV(Kind k) {
        return switch (k) {
            case DEN -> -15;
            case STUMP -> -12;
            case ARENA -> 15;
            case PROCESSION, WHALE -> -12;
            case BELL -> -11;
            case CRAG, GLACIER -> -12;
            case SHRINE -> 15;
            case HILL -> 15;
            case GROVE -> -13;
            case POND -> 15;
            case WELL -> -15;
            case LION -> -15;
            case BASIN -> -15;
            case COURT -> -14;
            case ARCHIVE -> -14;
            case THRONE -> -16;
        };
    }
    /** 武器の建造物の祭壇(2026-12-07): 祭壇の印の所(広場の南。北の奥は建造物)と、主が出る所(広場の真ん中の少し南)。 */
    public static final int ALTAR_SOUTH = 15, BOSS_V = 2;
    /** 祭壇から捧げ物を使える距離。 */
    public static final double USE_RANGE = 7;

    private static final int SEED = WorldShape.SEED + 3500;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), ANDESITE = Blocks.ANDESITE.defaultBlockState(),
            MOSSY_COBBLE = Blocks.MOSSY_COBBLESTONE.defaultBlockState(), COBBLE = Blocks.COBBLESTONE.defaultBlockState(), TUFF = Blocks.TUFF.defaultBlockState(),
            GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(), COARSE = Blocks.COARSE_DIRT.defaultBlockState(),
            PODZOL = Blocks.PODZOL.defaultBlockState(), MOSS = Blocks.MOSS_BLOCK.defaultBlockState(), MOSS_CARPET = Blocks.MOSS_CARPET.defaultBlockState(),
            GRAVEL = Blocks.GRAVEL.defaultBlockState(), BONE = Blocks.BONE_BLOCK.defaultBlockState(), DEAD_BUSH = Blocks.DEAD_BUSH.defaultBlockState(),
            FERN = Blocks.FERN.defaultBlockState(), SHORT_GRASS = Blocks.SHORT_GRASS.defaultBlockState(), ROOTED = Blocks.ROOTED_DIRT.defaultBlockState(),
            BRICKS = Blocks.STONE_BRICKS.defaultBlockState(), MOSSY_BRICKS = Blocks.MOSSY_STONE_BRICKS.defaultBlockState(),
            CRACKED = Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), CHISELED = Blocks.CHISELED_STONE_BRICKS.defaultBlockState(),
            POLISHED = Blocks.POLISHED_ANDESITE.defaultBlockState(), SMOOTH = Blocks.SMOOTH_STONE.defaultBlockState(),
            WALL = Blocks.STONE_BRICK_WALL.defaultBlockState(), MOSSY_WALL = Blocks.MOSSY_STONE_BRICK_WALL.defaultBlockState(),
            BARS = Blocks.IRON_BARS.defaultBlockState(), LANTERN = Blocks.LANTERN.defaultBlockState(), SOUL = Blocks.SOUL_LANTERN.defaultBlockState(),
            STRIPPED = Blocks.STRIPPED_OAK_LOG.defaultBlockState(), OAK_LOG = Blocks.OAK_LOG.defaultBlockState(),
            DARK_LOG = Blocks.DARK_OAK_LOG.defaultBlockState(), DARK_WOOD = Blocks.DARK_OAK_WOOD.defaultBlockState(),
            LOG_X = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            LOG_Z = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z),
            RED_SHROOM = Blocks.RED_MUSHROOM.defaultBlockState(), BROWN_SHROOM = Blocks.BROWN_MUSHROOM.defaultBlockState(),
            SHROOMLIGHT = Blocks.SHROOMLIGHT.defaultBlockState(), CANDLE = Blocks.CANDLE.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 3).setValue(net.minecraft.world.level.block.CandleBlock.LIT, true),
            BARRIER = Blocks.BARRIER.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.TUFF, Blocks.GRASS_BLOCK,
            Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.MOSS_BLOCK, Blocks.MOSS_CARPET, Blocks.GRAVEL, Blocks.BONE_BLOCK, Blocks.DEAD_BUSH, Blocks.FERN,
            Blocks.SHORT_GRASS, Blocks.ROOTED_DIRT, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS,
            Blocks.POLISHED_ANDESITE, Blocks.SMOOTH_STONE, Blocks.STONE_BRICK_WALL, Blocks.MOSSY_STONE_BRICK_WALL, Blocks.IRON_BARS, Blocks.LANTERN,
            Blocks.SOUL_LANTERN, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_LOG, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_WOOD, Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM,
            Blocks.SHROOMLIGHT, Blocks.CANDLE, Blocks.VINE, Blocks.BARRIER,
            // カルム荒野
            Blocks.SAND, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.SANDSTONE_WALL,
            Blocks.RED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.MUD_BRICK_WALL, Blocks.TERRACOTTA,
            Blocks.GOLD_BLOCK, Blocks.RAW_GOLD_BLOCK, Blocks.SMOOTH_QUARTZ, Blocks.QUARTZ_BRICKS, Blocks.QUARTZ_PILLAR, Blocks.CHISELED_QUARTZ_BLOCK,
            Blocks.CALCITE, Blocks.WATER, Blocks.GLASS, Blocks.SPRUCE_FENCE, Blocks.CHAIN, Blocks.DECORATED_POT,
            // グラシエ山脈
            Blocks.SNOW_BLOCK, Blocks.SNOW, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SEA_LANTERN,
            // 灰に沈む玉座(2026-12-10)
            Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.CHISELED_POLISHED_BLACKSTONE,
            Blocks.POLISHED_BLACKSTONE_BRICK_WALL, Blocks.GILDED_BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.POLISHED_BASALT, Blocks.COAL_BLOCK, Blocks.GRAY_CARPET,
            Blocks.LIGHT_GRAY_CONCRETE_POWDER, Blocks.GRAY_CONCRETE_POWDER);

    private EldaAltars() {}

    private static final class Ground {
        static final int[] Y = new int[EVERY.size()];

        static {
            for (int i = 0; i < EVERY.size(); i++) Y[i] = WorldShape.height(EVERY.get(i).x(), EVERY.get(i).z());
        }
    }

    /** 土台(広場の床の一番上のブロック)の高さ。窪地は沈めた床。 */
    public static int floorY(Altar a) {
        return Monuments.altarFloor(Ground.Y[EVERY.indexOf(a)]);   // 武器の建造物の祭壇(2026-12-07): 窪地は無い
    }

    /** 祭壇の場所(捧げ物を使う所。x, 立つ高さ, z)。 */
    public static int[] altar(Altar a) {
        return new int[] {a.x(), floorY(a) + 1, a.z() + ALTAR_SOUTH};
    }

    /** ボスが出る所(広場の真ん中の少し北)。 */
    public static int[] bossSpot(Altar a) {
        return new int[] {a.x(), floorY(a) + 1, a.z() + BOSS_V};
    }

    @org.jetbrains.annotations.Nullable
    public static Altar byId(String id) {
        for (Altar a : EVERY) if (a.id().equals(id)) return a;
        return null;
    }

    /** 木を生やさない所。高さを測らない。 */
    public static boolean clearOfTrees(double x, double z) {
        for (Altar a : EVERY) if (Math.abs(x - a.x()) <= a.r() + 4 && Math.abs(z - a.z()) <= a.r() + 4) return true;
        return false;
    }

    // ---- 描く

    /** 列 (x, z) に祭壇を描く。地面の一番上 h。描いたら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        for (int i = 0; i < EVERY.size(); i++) {
            Altar a = EVERY.get(i);
            if (!a.covers(x, z)) continue;
            int u = x - a.x(), v = z - a.z(), b = Ground.Y[i];
            double d = Math.hypot(u, v);
            if (d >= a.r()) return false;
            if (a == THRONE_PIT) throne(u, v, d, x, z, col, h, Monuments.altarFloor(b));   // 灰に沈む玉座は専用の玉座の間(2026-12-10)
            else Monuments.altar(a.id(), a.x(), a.z(), a.r(), u, v, d, x, z, col, h, b);   // 武器の建造物の祭壇(2026-12-07)。前の形(den など)は使わない
            return true;
        }
        return false;
    }

    private static void set(BlockState[] col, int y, BlockState s) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = s;
    }

    private static BlockState get(BlockState[] col, int y) {
        int i = y - WorldShape.MIN_Y;
        return i >= 0 && i < col.length ? col[i] : AIR;
    }

    private static double r01(int x, int z, int k) {
        return Noise.rand01(x, z, SEED + k);
    }

    /** 地面を高さ ny へならす(上は空気、一番上は top、間は土か石)。 */
    private static void level(BlockState[] col, int h, int ny, BlockState top) {
        for (int y = Math.min(h, ny) - 3; y < ny; y++) set(col, y, y < ny - 3 ? STONE : DIRT);
        set(col, ny, top);
        for (int y = ny + 1; y <= Math.max(h, ny) + 48 && y < WorldShape.MIN_Y + WorldShape.HEIGHT; y++) if (!get(col, y).isAir()) set(col, y, AIR);
    }

    /** 半径 FLOOR_R までは高さ b、BLEND_R まではなめらかに元の地面へ。新しい地面の高さ。 */
    private static int flatten(BlockState[] col, int h, int b, double d, BlockState top) {
        double t = d <= FLOOR_R ? 0 : Math.min(1, (d - FLOOR_R) / (BLEND_R - FLOOR_R));
        t = t * t * (3 - 2 * t);
        int ny = (int) Math.round(b + (h - b) * t);
        level(col, h, ny, top);
        return ny;
    }

    private static void flora(BlockState[] col, int g, int x, int z, double p) {
        if (!get(col, g + 1).isAir() || !get(col, g).is(Blocks.GRASS_BLOCK)) return;
        double r = r01(x, z, 9);
        if (r < p * 0.6) set(col, g + 1, SHORT_GRASS);
        else if (r < p) set(col, g + 1, FERN);
    }

    // ---- 岩の巣の窪地(苔狼の王)

    /** 巣穴の口(北の岩の中)の中か。u, v は中心から、y は床から。 */
    static boolean denMouth(int u, int v, int y) {
        return Math.abs(u) <= 2 && v <= -21 && v >= -27 && y >= 1 && y <= 3 + (Math.abs(u) <= 1 ? 1 : 0);
    }

    private static void den(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int floor = b - DEN_SINK;
        double edge = FLOOR_R + (Noise.fbm(u / 6.0, v / 6.0, 2, SEED + 11) - 0.5) * 3;
        // 入口の切れ目(東と南西): 縁の岩の無い坂道
        double ang = Math.atan2(v, u);
        boolean gap = Math.abs(ang) < 0.18 || Math.abs(ang - 2.4) < 0.18;
        if (d < edge) {
            int g = floor;
            level(col, h, g, r01(x, z, 12) < 0.45 ? COARSE : r01(x, z, 13) < 0.5 ? PODZOL : GRAVEL);
            if (r01(x, z, 14) < 0.2) set(col, g, MOSS);
            // 骨の山(巣穴の前)と枯れ草
            if (v < -10 && Math.abs(u) > 3 && Math.abs(u) < 9 && r01(x, z, 15) < 0.18) set(col, g + 1, BONE);
            else if (r01(x, z, 16) < 0.05 && d > 6) set(col, g + 1, DEAD_BUSH);
            // 遠吠えの岩(北東、上が平らな岩)
            double hr = Math.hypot(u - 8, v + 12);
            if (hr < 3.2) for (int y = 1; y <= (hr < 2.2 ? 6 : 4); y++) set(col, g + y, r01(x * 3 + y, z, 17) < 0.4 ? MOSSY_COBBLE : ANDESITE);
            // 祭壇: 狼の彫刻の石(石の台に模様のある石レンガ)
            if (Math.abs(u) <= 1 && Math.abs(v - altarV(Kind.DEN)) <= 1) {
                set(col, g + 1, POLISHED);
                if (u == 0 && v == altarV(Kind.DEN)) set(col, g + 2, CHISELED);
            }
            if (Math.abs(u) == 2 && v == altarV(Kind.DEN)) set(col, g + 1, SOUL);
            return;
        }
        // 縁の岩(窪地を囲む岩山。北は高く巣穴の口)
        int g = flatten(col, h, b, d, GRASS);
        double rim = Math.max(0, 1 - Math.abs(d - (edge + 3.5)) / 4.5);
        int hgt = gap ? 0 : (int) Math.round((DEN_RIM + (v < -14 ? 5 : 0) + Noise.fbm(u / 4.0, v / 4.0, 2, SEED + 19) * 5) * rim);
        // 縁の内側の斜面: 床から縁の高さへ
        int base = Math.min(g, floor + (int) Math.round((d - edge) * 1.2));
        if (d < edge + 3) level(col, h, Math.max(floor, base), GRAVEL);
        int top = Math.max(floor, base);
        for (int y = top + 1; y <= top + hgt; y++) set(col, y, r01(x * 3 + y, z, 20) < 0.3 ? MOSSY_COBBLE : r01(x * 3 + y, z, 21) < 0.5 ? ANDESITE : STONE);
        if (hgt > 0 && r01(x, z, 22) < 0.5) set(col, top + hgt, MOSS);
        // 巣穴の口
        for (int y = 1; y <= 5; y++) if (denMouth(u, v, y)) set(col, floor + y, AIR);
        if (Math.abs(u) <= 2 && v <= -21 && v >= -27) set(col, floor, COARSE);
        if (hgt == 0) flora(col, top, x, z, 0.2);
    }

    // ---- 大切り株の広場(歩く古樹)

    /** 切り株(北の端)の中心(中心から)と半径・高さ。 */
    public static final int STUMP_V = -21;
    public static final double STUMP_R = 6.5;
    public static final int STUMP_H = 5;

    private static void stump(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int g = flatten(col, h, b, d, GRASS);
        if (d < FLOOR_R + 2) {
            double r = r01(x, z, 31);
            set(col, g, r < 0.3 ? PODZOL : r < 0.45 ? COARSE : r < 0.55 ? MOSS : GRASS);
        }
        double sd = Math.hypot(u, v - STUMP_V);
        // 切り株: 年輪の天面(剥いた丸太)、樹皮の縁、四方へ張る根
        if (sd < STUMP_R) {
            int top = b + STUMP_H;
            for (int y = b + 1; y <= top; y++) set(col, y, sd > STUMP_R - 1.2 ? DARK_WOOD : OAK_LOG);
            set(col, top, sd > STUMP_R - 1.2 ? DARK_WOOD : ((int) Math.floor(sd) % 2 == 0 ? STRIPPED : OAK_LOG));
            if (sd > STUMP_R - 1.2 && r01(x, z, 32) < 0.5) set(col, top + 1, MOSS_CARPET);
            // 縁の折れた木口(ぎざぎざ)
            if (sd > STUMP_R - 1.6 && r01(x, z, 33) < 0.35) set(col, top + 1, DARK_WOOD);
            return;
        }
        for (int k = 0; k < 7; k++) {
            double a = k * Math.PI * 2 / 7 + 0.3, len = 6 + r01(k, 1, 34) * 5;
            double ru = Math.cos(a), rv = Math.sin(a);
            double t = (u * ru + (v - STUMP_V) * rv) - STUMP_R + 0.5, off = Math.abs(-u * rv + (v - STUMP_V) * ru);
            if (t >= 0 && t <= len && off <= 1.1 - t / len * 0.6) {
                int hgt = (int) Math.round(2 * (1 - t / len));
                for (int y = b + 1; y <= b + Math.max(1, hgt); y++) set(col, y, Math.abs(ru) > Math.abs(rv) ? LOG_X : LOG_Z);
                return;
            }
        }
        // 祭壇: 切り株の前の根の台(根の張った土と苔)と灯り
        if (Math.abs(u) <= 1 && Math.abs(v - altarV(Kind.STUMP)) <= 1) {
            set(col, g + 1, ROOTED);
            if (u == 0 && v == altarV(Kind.STUMP)) set(col, g + 2, MOSS_CARPET);
            return;
        }
        // 縁の倒木と茸
        if (d > FLOOR_R - 1 && d < FLOOR_R + 3) {
            double a = Math.atan2(v, u);
            if (Math.floorMod((int) Math.round(a * 4), 5) == 1 && r01((int) Math.round(a * 4), 0, 35) < 0.7) {
                set(col, g + 1, Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? LOG_Z : LOG_X);
                if (r01(x, z, 36) < 0.3) set(col, g + 2, r01(x, z, 37) < 0.5 ? RED_SHROOM : BROWN_SHROOM);
                return;
            }
        }
        if (d < FLOOR_R && r01(x, z, 38) < 0.04) set(col, g + 1, r01(x, z, 39) < 0.5 ? BROWN_SHROOM : RED_SHROOM);
        else if (d >= FLOOR_R) flora(col, g, x, z, 0.3);
    }

    // ---- 崩れた決闘場(虚ろの騎士)

    private static void arena(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int g = flatten(col, h, b, d, GRASS);
        double a = Math.atan2(v, u);
        if (d < ARENA_IN) {
            // 床: 石レンガの同心円(苔とひび)、真ん中は磨いた安山岩の輪
            double r = r01(x, z, 41);
            BlockState f = ((int) Math.floor(d) % 5 == 0) ? POLISHED : r < 0.2 ? MOSSY_BRICKS : r < 0.32 ? CRACKED : BRICKS;
            if (d < 3) f = SMOOTH;
            set(col, g, f);
            if (r01(x, z, 42) < 0.03 && d > 5) set(col, g + 1, MOSS_CARPET);
            // 真ん中の台と剣(鉄格子の刃・石の鍔)
            if (Math.abs(u) <= 1 && Math.abs(v) <= 1) set(col, g + 1, CHISELED);
            if (u == 0 && v == 0) {
                set(col, g + 2, BARS);
                set(col, g + 3, BARS);
                set(col, g + 4, MOSSY_WALL);
                set(col, g + 5, BARS);
            }
            // 祭壇: 南寄りの、蝋燭の灯る誓いの石
            if (Math.abs(u) <= 1 && v == altarV(Kind.ARENA)) set(col, g + 1, POLISHED);
            if (u == 0 && v == altarV(Kind.ARENA)) set(col, g + 2, CANDLE);
            return;
        }
        if (d < ARENA_OUT + 1) {
            // 低い壁(崩れて高さが欠ける)。東西南北に入口
            boolean gate = Math.abs(u) <= 2 || Math.abs(v) <= 2;
            set(col, g, BRICKS);
            if (!gate) {
                int hgt = 1 + (int) Math.round(Noise.fbm(a * 3 + 7, 0.3, 2, SEED + 43) * 4);
                for (int y = 1; y <= hgt; y++) set(col, g + y, r01(x * 3 + y, z, 44) < 0.35 ? MOSSY_BRICKS : r01(x * 3 + y, z, 45) < 0.4 ? CRACKED : BRICKS);
                if (r01(x, z, 46) < 0.25) set(col, g + hgt + 1, MOSSY_WALL);
                // 柱(壁に沿って 12 本、半分は折れている)
                int pk = (int) Math.round((a + Math.PI) / (Math.PI * 2) * 12) % 12;
                double pa = pk * Math.PI * 2 / 12 - Math.PI;
                if (Math.abs(a - pa) * d < 0.8) {
                    int ph = pk % 2 == 0 ? 8 : 3 + pk % 3;
                    for (int y = 1; y <= ph; y++) set(col, g + y, y == ph && ph >= 8 ? CHISELED : BRICKS);
                    if (ph >= 8) set(col, g + ph + 1, LANTERN);
                }
            }
            return;
        }
        // 外: 崩れた石のかけらと草
        if (r01(x, z, 47) < 0.05) set(col, g + 1, r01(x, z, 48) < 0.5 ? MOSSY_COBBLE : COBBLE);
        else flora(col, g, x, z, 0.3);
    }

    // ---- カルム荒野の祭壇(地面は砂。下は砂岩)

    private static final BlockState SAND = Blocks.SAND.defaultBlockState(), SANDSTONE = Blocks.SANDSTONE.defaultBlockState(),
            SMOOTH_SS = Blocks.SMOOTH_SANDSTONE.defaultBlockState(), CUT_SS = Blocks.CUT_SANDSTONE.defaultBlockState(),
            CHISELED_SS = Blocks.CHISELED_SANDSTONE.defaultBlockState(), SS_WALL = Blocks.SANDSTONE_WALL.defaultBlockState(),
            RED_SS = Blocks.RED_SANDSTONE.defaultBlockState(), SMOOTH_RED = Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
            PACKED_MUD = Blocks.PACKED_MUD.defaultBlockState(), MUD_BRICKS = Blocks.MUD_BRICKS.defaultBlockState(),
            MUD_WALL = Blocks.MUD_BRICK_WALL.defaultBlockState(), TERRA = Blocks.TERRACOTTA.defaultBlockState(), GOLD = Blocks.GOLD_BLOCK.defaultBlockState(),
            RAW_GOLD = Blocks.RAW_GOLD_BLOCK.defaultBlockState(), QUARTZ = Blocks.SMOOTH_QUARTZ.defaultBlockState(), QUARTZ_BRICKS = Blocks.QUARTZ_BRICKS.defaultBlockState(),
            QUARTZ_PILLAR = Blocks.QUARTZ_PILLAR.defaultBlockState(), CHISELED_Q = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState(),
            CALCITE = Blocks.CALCITE.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(), GLASS = Blocks.GLASS.defaultBlockState(),
            FENCE = Blocks.SPRUCE_FENCE.defaultBlockState(), CHAIN = Blocks.CHAIN.defaultBlockState(), POT = Blocks.DECORATED_POT.defaultBlockState();

    private static void levelSand(BlockState[] col, int h, int ny, BlockState top) {
        for (int y = Math.min(h, ny) - 3; y < ny; y++) set(col, y, y < ny - 2 ? SANDSTONE : SAND);
        set(col, ny, top);
        for (int y = ny + 1; y <= Math.max(h, ny) + 48 && y < WorldShape.MIN_Y + WorldShape.HEIGHT; y++) if (!get(col, y).isAir()) set(col, y, AIR);
    }

    private static int flattenSand(BlockState[] col, int h, int b, double d, BlockState top) {
        double t = d <= FLOOR_R ? 0 : Math.min(1, (d - FLOOR_R) / (BLEND_R - FLOOR_R));
        t = t * t * (3 - 2 * t);
        int ny = (int) Math.round(b + (h - b) * t);
        levelSand(col, h, ny, top);
        return ny;
    }

    // ---- 干上がった井戸の窪地(砂の大蛇)

    /** 窪地の床は干潟のひび(固めた泥と日干し煉瓦の筋)。北の端に古い井戸の口(祭壇)、縁は砂の斜面と砂岩の岩。 */
    private static void well(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int floor = b - WELL_SINK;
        double edge = FLOOR_R + (Noise.fbm(u / 6.0, v / 6.0, 2, SEED + 61) - 0.5) * 3;
        if (d < edge) {
            // ひび割れた泥の床(網目の筋は日干し煉瓦)
            boolean crack = Math.abs(Noise.fbm(x / 4.0, z / 4.0, 2, SEED + 62) - 0.5) < 0.04;
            levelSand(col, h, floor, crack ? MUD_BRICKS : r01(x, z, 63) < 0.25 ? SAND : PACKED_MUD);
            // 井戸の口(祭壇): 日干し煉瓦の丸い縁、真ん中に彫りの砂岩の蓋、上に木の柵と鎖の釣瓶
            int wv = altarV(Kind.WELL);
            double wd = Math.hypot(u, v - wv);
            if (wd < 2.6) {
                set(col, floor + 1, wd < 1.2 ? CHISELED_SS : MUD_BRICKS);
                if (wd >= 1.2) set(col, floor + 2, MUD_WALL);
            }
            if (Math.abs(u) == 2 && v == wv) for (int y = 2; y <= 4; y++) set(col, floor + y, FENCE);
            if (Math.abs(u) <= 2 && v == wv) set(col, floor + 5, Math.abs(u) == 2 ? FENCE : SANDSTONE);
            if (u == 0 && v == wv) {
                set(col, floor + 4, CHAIN);
                set(col, floor + 3, CHAIN);
            }
            // 割れた壺と骨
            if (d > 6 && wd > 4 && r01(x, z, 64) < 0.012) set(col, floor + 1, POT);
            else if (d > 6 && wd > 4 && r01(x, z, 65) < 0.02) set(col, floor + 1, BONE);
            else if (d > 8 && r01(x, z, 66) < 0.02) set(col, floor + 1, DEAD_BUSH);
            return;
        }
        // 縁: 床から外の地面へ砂の斜面、ところどころに砂岩の岩
        int g = flattenSand(col, h, b, d, SAND);
        int base = Math.min(g, floor + (int) Math.round((d - edge) * 1.0));
        if (d < edge + WELL_SINK + 1) levelSand(col, h, Math.max(floor, base), SAND);
        int top = Math.max(floor, Math.min(g, base));
        double rock = Math.max(0, 1 - Math.abs(d - (edge + 6)) / 3);
        if (rock > 0 && Noise.fbm(u / 3.0, v / 3.0, 2, SEED + 67) > 0.58) {
            int hgt = (int) Math.round(2 + 4 * rock * Noise.fbm(u / 2.0, v / 2.0, 2, SEED + 68));
            for (int y = top + 1; y <= top + hgt; y++) set(col, y, r01(x * 3 + y, z, 69) < 0.5 ? SANDSTONE : SMOOTH_SS);
        } else if (r01(x, z, 70) < 0.02) set(col, top + 1, DEAD_BUSH);
    }

    // ---- 沈んだ徴税の中庭(天秤の徴税人。2026-11-19)

    /**
     * 3 段沈めた石畳の中庭(切り石と滑らかな砂岩の市松、金の筋の格子)。縁に崩れた日干し煉瓦の低い壁(東西南北は口を開ける)と、
     * 床に散らばった硬貨の山(生の金・金のブロック)。北に石の天秤の像(柱・竿・鎖で吊った金の皿)、その前の彫りの台が祭壇。縁から外へは砂の斜面。
     */
    private static void court(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int floor = b - COURT_SINK;
        double edge = FLOOR_R + (Noise.fbm(u / 6.0, v / 6.0, 2, SEED + 151) - 0.5) * 2;
        int av = altarV(Kind.COURT);
        if (d < edge) {
            BlockState f = Math.floorMod(u, 6) == 0 || Math.floorMod(v, 6) == 0 ? (r01(x, z, 152) < 0.8 ? GOLD : RAW_GOLD)
                    : Math.floorMod(u + v, 2) == 0 ? CUT_SS : SMOOTH_SS;
            if (r01(x, z, 153) < 0.06) f = SAND;
            levelSand(col, h, floor, f);
            // 崩れた低い壁(縁の内側。東西南北の口は開ける)
            if (d > edge - 1.6 && Math.min(Math.abs(u), Math.abs(v)) > 3) {
                int hgt = r01(x, z, 154) < 0.35 ? 0 : r01(x, z, 155) < 0.5 ? 1 : 2;
                for (int y = 1; y <= hgt; y++) set(col, floor + y, y == hgt && hgt == 2 ? MUD_WALL : MUD_BRICKS);
                return;
            }
            // 天秤の像: 柱(北、祭壇の後ろ)・竿・竿の端から鎖で吊った金の皿
            int pv = av - 3;
            if (u == 0 && v == pv) {
                for (int y = 1; y <= SCALE_H; y++) set(col, floor + y, y == SCALE_H ? CHISELED_SS : y % 3 == 0 ? CHISELED_SS : CUT_SS);
                return;
            }
            if (v == pv && Math.abs(u) <= SCALE_U) {
                set(col, floor + SCALE_H, Math.abs(u) == SCALE_U ? CHISELED_SS : CUT_SS);
                if (Math.abs(u) == SCALE_U) for (int y = 5; y < SCALE_H; y++) set(col, floor + y, CHAIN);
            }
            if (Math.abs(Math.abs(u) - SCALE_U) <= 1 && Math.abs(v - pv) <= 1) set(col, floor + 4, Math.abs(u) == SCALE_U && v == pv ? GOLD : RAW_GOLD);
            // 祭壇(彫りの台に金の縁)
            if (Math.abs(u) <= 1 && Math.abs(v - av) <= 1) {
                set(col, floor + 1, u == 0 && v == av ? CHISELED_SS : GOLD);
                return;
            }
            // 硬貨の山
            double pile = Noise.fbm(x / 3.0, z / 3.0, 2, SEED + 156);
            if (d > 7 && Math.abs(u) > 3 && pile > 0.7) set(col, floor + 1, pile > 0.78 ? GOLD : RAW_GOLD);
            else if (d > 6 && r01(x, z, 157) < 0.01) set(col, floor + 1, POT);
            return;
        }
        // 縁: 床から外の地面へ砂の斜面
        int g = flattenSand(col, h, b, d, SAND);
        int base = Math.min(g, floor + (int) Math.round((d - edge) * 1.0));
        if (d < edge + COURT_SINK + 1) levelSand(col, h, Math.max(floor, base), SAND);
        int top = Math.max(floor, Math.min(g, base));
        if (r01(x, z, 158) < 0.015) set(col, top + 1, DEAD_BUSH);
    }

    // ---- 獅子の門の台座(金の獅子)

    /** 石畳の広場。北に崩れた門(柱 2 本と折れた梁)と、その前の空の台座(祭壇)。南に、片方だけ残った石の獅子の台。 */
    private static void lionGate(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int g = flattenSand(col, h, b, d, SAND);
        if (d < FLOOR_R + 1) {
            // 石畳(切り石と滑らかな砂岩の市松、真ん中は金の筋の輪)
            double r = r01(x, z, 81);
            BlockState f = Math.floorMod(u + v, 2) == 0 ? CUT_SS : SMOOTH_SS;
            if (Math.abs(d - 6) < 0.5) f = r < 0.7 ? GOLD : RAW_GOLD;
            else if (r < 0.06) f = SAND;
            set(col, g, f);
        }
        int av = altarV(Kind.LION);
        // 門の柱(北、台座の後ろ)と折れた梁
        if (Math.abs(Math.abs(u) - GATE_U) <= 1 && Math.abs(v - (av - 4)) <= 1) {
            int top = u < 0 ? GATE_H : GATE_H - 4;   // 東の柱は折れている
            for (int y = 1; y <= top; y++) set(col, g + y, y == top ? CHISELED_SS : y % 4 == 0 ? CHISELED_SS : CUT_SS);
            return;
        }
        if (u <= 0 && u >= -GATE_U && v == av - 4) {
            set(col, g + GATE_H, CUT_SS);
            set(col, g + GATE_H + 1, u % 2 == 0 ? SS_WALL : CUT_SS);
            return;
        }
        // 梁の落ちた欠片
        if (u > 0 && u < GATE_U + 3 && Math.abs(v - (av - 2)) <= 2 && r01(x, z, 82) < 0.3) set(col, g + 1, r01(x, z, 83) < 0.5 ? CUT_SS : SANDSTONE);
        // 祭壇: 空の台座(3×3 の段、真ん中は金の縁取り、四隅に彫りの砂岩)
        if (Math.abs(u) <= 1 && Math.abs(v - av) <= 1) {
            set(col, g + 1, Math.abs(u) == 1 && Math.abs(v - av) == 1 ? CHISELED_SS : CUT_SS);
            if (u == 0 && v == av) set(col, g + 2, GOLD);
            return;
        }
        // 南の残った獅子の台(石の獅子は砂岩の塊で、たてがみは金)
        if (Math.abs(u) <= 2 && Math.abs(v - 16) <= 2) {
            set(col, g + 1, CUT_SS);
            if (Math.abs(u) <= 1 && Math.abs(v - 16) <= 1) {
                set(col, g + 2, SMOOTH_SS);
                set(col, g + 3, v - 16 == -1 ? GOLD : SMOOTH_SS);
                if (v - 16 == -1 && u == 0) set(col, g + 4, GOLD);
            }
            return;
        }
        // 縁の低い壁(崩れて欠ける)と灯り
        if (d >= FLOOR_R + 1 && d < FLOOR_R + 2.2) {
            boolean gap = Math.abs(u) <= 2 || Math.abs(v) <= 2;
            if (!gap) {
                int hgt = (int) Math.round(Noise.fbm(Math.atan2(v, u) * 3 + 5, 0.7, 2, SEED + 84) * 3);
                for (int y = 1; y <= hgt; y++) set(col, g + y, r01(x * 3 + y, z, 85) < 0.4 ? SANDSTONE : CUT_SS);
                if (hgt >= 2 && Math.floorMod((int) Math.round(Math.atan2(v, u) * 6), 4) == 0) set(col, g + hgt + 1, LANTERN);
            }
            return;
        }
        if (d >= FLOOR_R + 2.2 && r01(x, z, 86) < 0.02) set(col, g + 1, DEAD_BUSH);
    }

    // ---- 鏡の水盤(蜃気楼の女王狐)

    /** 石英の床。中は乾いた円、外に浅い水の輪(東西南北に橋)。北の橋の上に鏡の台(祭壇)、縁に石英の柱。 */
    private static void basin(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int g = flattenSand(col, h, b, d, d < POOL_OUT + 2 ? CALCITE : SAND);
        if (d < POOL_IN) {
            set(col, g, ((int) Math.floor(d) % 4 == 0) ? QUARTZ_BRICKS : QUARTZ);
            if (d < 1.5) set(col, g, CHISELED_Q);
            return;
        }
        boolean bridge = Math.abs(u) <= 1 || Math.abs(v) <= 1;
        if (d < POOL_OUT) {
            if (bridge) {
                set(col, g, QUARTZ_BRICKS);
            } else {
                set(col, g, WATER);
                set(col, g - 1, CALCITE);
            }
            int av = altarV(Kind.BASIN);
            // 祭壇: 北の橋の上の鏡の台(石英の段に、ガラスの鏡)
            if (Math.abs(u) <= 1 && Math.abs(v - av) <= 1) {
                set(col, g + 1, CHISELED_Q);
                if (u == 0 && v == av) set(col, g + 2, GLASS);
            }
            return;
        }
        if (d < POOL_OUT + 1.5) {
            set(col, g, QUARTZ_BRICKS);
            // 縁の柱 12 本(半分は折れている)、上に灯り
            double a = Math.atan2(v, u);
            int pk = (int) Math.round((a + Math.PI) / (Math.PI * 2) * 12) % 12;
            double pa = pk * Math.PI * 2 / 12 - Math.PI;
            if (!bridge && Math.abs(a - pa) * d < 0.8) {
                int ph = pk % 2 == 0 ? 7 : 3;
                for (int y = 1; y <= ph; y++) set(col, g + y, QUARTZ_PILLAR);
                if (ph == 7) set(col, g + 8, LANTERN);
            }
            return;
        }
        if (r01(x, z, 91) < 0.02) set(col, g + 1, DEAD_BUSH);
    }

    // ---- グラシエ山脈

    private static final BlockState SNOW_BLOCK = Blocks.SNOW_BLOCK.defaultBlockState(), SNOW = Blocks.SNOW.defaultBlockState(),
            PACKED = Blocks.PACKED_ICE.defaultBlockState(), BLUE = Blocks.BLUE_ICE.defaultBlockState(),
            SEA = Blocks.SEA_LANTERN.defaultBlockState();

    /** 雪豹の岩場(雪豹の女王): 雪の広場を氷の尖塔の輪が囲み、北に女王の寝床の岩(口が開く)。祭壇は爪痕の石と骨。 */
    private static void crag(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int g = flatten(col, h, b, d, SNOW_BLOCK);
        double r = r01(x, z, 51);
        if (d < FLOOR_R) set(col, g, r < 0.2 ? PACKED : r < 0.3 ? GRAVEL : SNOW_BLOCK);
        // 北の寝床の岩(口は南向き)
        double rd = Math.hypot(u, (v + 25) * 1.3);
        if (rd < 8) {
            int hgt = (int) Math.round(9 * Math.sqrt(1 - rd / 8) + Noise.fbm(u / 3.0, v / 3.0, 2, SEED + 52) * 2);
            for (int y = 1; y <= hgt; y++) set(col, g + y, r01(x * 3 + y, z, 53) < 0.3 ? PACKED : r01(x * 3 + y, z, 54) < 0.5 ? ANDESITE : STONE);
            if (hgt > 0) set(col, g + hgt + 1, SNOW);
            if (Math.abs(u) <= 2 && v >= -27 && v <= -19) for (int y = 1; y <= 4; y++) set(col, g + y, AIR);
            return;
        }
        // 氷の尖塔の輪(東西南北は開ける)
        double ang = Math.atan2(v, u);
        if (d > FLOOR_R && d < FLOOR_R + 4) {
            int k = (int) Math.round((ang + Math.PI) / (Math.PI * 2) * 14) % 14;
            double pa = k * Math.PI * 2 / 14 - Math.PI;
            if (Math.abs(ang - pa) * d < 1.4 && Math.abs(u) > 3 && Math.abs(v) > 3) {
                int hgt = 4 + (k * 7) % 7;
                for (int y = 1; y <= hgt; y++) set(col, g + y, y > hgt - 2 ? PACKED : BLUE);
                return;
            }
        }
        // 祭壇: 爪痕の石(彫った石レンガ)と骨
        if (Math.abs(u) <= 1 && Math.abs(v - altarV(Kind.CRAG)) <= 1) {
            set(col, g + 1, POLISHED);
            if (u == 0 && v == altarV(Kind.CRAG)) set(col, g + 2, CHISELED);
            return;
        }
        if (Math.abs(u) == 2 && v == altarV(Kind.CRAG)) set(col, g + 1, LANTERN);
        else if (d < FLOOR_R && v < -12 && r01(x, z, 55) < 0.04) set(col, g + 1, BONE);
        else if (d >= FLOOR_R && r01(x, z, 56) < 0.3) set(col, g + 1, SNOW);
    }

    /** 氷河の丘(氷背の大猿の王): 固めた氷と雪の広場、北に氷の大岩の山、縁に氷の岩。祭壇は青い氷と光る石。 */
    private static void glacier(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int g = flatten(col, h, b, d, SNOW_BLOCK);
        double r = r01(x, z, 61);
        if (d < FLOOR_R) set(col, g, Noise.fbm(u / 5.0, v / 5.0, 2, SEED + 62) < 0.45 ? PACKED : SNOW_BLOCK);
        double md = Math.hypot(u * 0.9, v + 24);
        if (md < 9) {
            int hgt = (int) Math.round(11 * (1 - md / 9) + Noise.fbm(u / 2.5, v / 2.5, 2, SEED + 63) * 3);
            for (int y = 1; y <= hgt; y++) set(col, g + y, r01(x * 3 + y, z, 64) < 0.45 ? BLUE : PACKED);
            if (hgt > 0 && r < 0.5) set(col, g + hgt + 1, SNOW);
            return;
        }
        if (d > FLOOR_R && d < FLOOR_R + 5) {
            double bump = Noise.fbm(u / 3.0, v / 3.0, 2, SEED + 65);
            int hgt = bump > 0.6 ? (int) Math.round((bump - 0.6) * 12) : 0;
            for (int y = 1; y <= hgt; y++) set(col, g + y, PACKED);
            if (hgt > 0) return;
        }
        if (Math.abs(u) <= 1 && Math.abs(v - altarV(Kind.GLACIER)) <= 1) {
            set(col, g + 1, BLUE);
            if (u == 0 && v == altarV(Kind.GLACIER)) set(col, g + 1, SEA);
            return;
        }
        if (Math.abs(u) == 2 && v == altarV(Kind.GLACIER)) set(col, g + 1, LANTERN);
        else if (d >= FLOOR_R && r < 0.3) set(col, g + 1, SNOW);
    }

    /** 硬貨の祠(買い手の代理人): 石レンガの床に金の輪の象眼、8 本の柱(頭に金)、崩れた低い壁、真ん中に硬貨の壇。祭壇は南の入口の内側。 */
    private static void shrine(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int g = flatten(col, h, b, d, SNOW_BLOCK);
        double a = Math.atan2(v, u);
        if (d < ARENA_IN) {
            double r = r01(x, z, 71);
            BlockState f = Math.abs(d - 10) < 0.6 ? (Math.floorMod((int) Math.round(a * 8), 3) == 0 ? GOLD : POLISHED) : r < 0.15 ? CRACKED : r < 0.25 ? CALCITE : BRICKS;
            set(col, g, f);
            if (r01(x, z, 72) < 0.05 && d > 5) set(col, g + 1, SNOW);
            // 真ん中の硬貨の壇
            if (Math.abs(u) <= 1 && Math.abs(v) <= 1) set(col, g + 1, CHISELED);
            if (u == 0 && v == 0) set(col, g + 2, GOLD);
            // 8 本の柱(頭に金)
            int pk = (int) Math.round((a + Math.PI) / (Math.PI * 2) * 8) % 8;
            double pa = pk * Math.PI * 2 / 8 - Math.PI;
            if (Math.abs(d - 15) < 1.0 && Math.abs(a - pa) * d < 1.0) {
                int ph = pk % 2 == 0 ? 7 : 4;
                for (int y = 1; y <= ph; y++) set(col, g + y, BRICKS);
                set(col, g + ph + 1, pk % 2 == 0 ? GOLD : CRACKED);
                if (pk % 2 == 0) set(col, g + ph + 2, LANTERN);
            }
            if (Math.abs(u) <= 1 && v == altarV(Kind.SHRINE)) set(col, g + 1, POLISHED);
            if (u == 0 && v == altarV(Kind.SHRINE)) set(col, g + 2, CANDLE);
            return;
        }
        if (d < ARENA_OUT + 1) {
            boolean gate = Math.abs(u) <= 2 || Math.abs(v) <= 2;
            set(col, g, BRICKS);
            if (!gate) {
                int hgt = 1 + (int) Math.round(Noise.fbm(a * 3 + 9, 0.7, 2, SEED + 73) * 3);
                for (int y = 1; y <= hgt; y++) set(col, g + y, r01(x * 3 + y, z, 74) < 0.35 ? CRACKED : BRICKS);
                if (r01(x, z, 75) < 0.4) set(col, g + hgt + 1, SNOW);
            }
            return;
        }
        if (r01(x, z, 76) < 0.3) set(col, g + 1, SNOW);
    }

    // ---- 焼けた記録庫(灰の不死鳥。2026-11-20)

    private static final BlockState BLACKSTONE = Blocks.BLACKSTONE.defaultBlockState(), PB_BRICKS = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
            CRACKED_PB = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), CHISELED_PB = Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState(),
            SMOOTH_BASALT = Blocks.SMOOTH_BASALT.defaultBlockState(), P_BASALT = Blocks.POLISHED_BASALT.defaultBlockState(), BOOKSHELF = Blocks.BOOKSHELF.defaultBlockState(),
            COAL = Blocks.COAL_BLOCK.defaultBlockState(), GRAY_CARPET = Blocks.GRAY_CARPET.defaultBlockState(), LECTERN = Blocks.LECTERN.defaultBlockState(),
            SOUL_LANTERN = Blocks.SOUL_LANTERN.defaultBlockState(), PB_WALL = Blocks.POLISHED_BLACKSTONE_BRICK_WALL.defaultBlockState();
    /** 記録庫の柱の高さ・柱の東西と南北の位置。 */
    public static final int ARCHIVE_PILLAR_H = 7, ARCHIVE_PILLAR_U = 12;

    /**
     * 焼け落ちた記録庫: 黒い石の床(磨いた黒石の煉瓦の格子に玄武岩)と、縁の崩れた壁(壁に焼けた本棚が埋まる。東西南北は口を開ける)、
     * 中に焼けた本棚の列の残り(炭のかけら)、床に散る灰(灰色の絨毯)。北の祭壇は彫りの黒石の台の上の書見台。台の左右に玄武岩の柱と魂の灯。
     */
    private static void archive(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int floor = b;
        double edge = FLOOR_R + (Noise.fbm(u / 6.0, v / 6.0, 2, SEED + 171) - 0.5) * 2;
        int av = altarV(Kind.ARCHIVE);
        if (d < edge) {
            BlockState f = Math.floorMod(u, 6) == 0 || Math.floorMod(v, 6) == 0 ? (r01(x, z, 172) < 0.85 ? PB_BRICKS : CRACKED_PB)
                    : r01(x, z, 173) < 0.5 ? SMOOTH_BASALT : BLACKSTONE;
            level(col, h, floor, f);
            // 縁の崩れた壁(焼けた本棚が埋まる。東西南北の口は開ける)
            if (d > edge - 1.6 && Math.min(Math.abs(u), Math.abs(v)) > 3) {
                int hgt = r01(x, z, 174) < 0.3 ? 0 : 1 + (int) (r01(x, z, 175) * 4);
                for (int y = 1; y <= hgt; y++) set(col, floor + y, y == hgt ? (r01(x, z, 176) < 0.5 ? PB_WALL : CRACKED_PB) : y == 2 ? (r01(x, z, 177) < 0.6 ? BOOKSHELF : COAL) : PB_BRICKS);
                return;
            }
            // 柱と魂の灯(祭壇の左右と南)
            if (Math.abs(u) == ARCHIVE_PILLAR_U && (v == av + 2 || v == 6)) {
                for (int y = 1; y <= ARCHIVE_PILLAR_H; y++) set(col, floor + y, P_BASALT);
                set(col, floor + ARCHIVE_PILLAR_H + 1, SOUL_LANTERN);
                return;
            }
            // 祭壇: 彫りの黒石の台(3 × 3)の上の書見台
            if (Math.abs(u) <= 1 && Math.abs(v - av) <= 1) {
                set(col, floor + 1, u == 0 && v == av ? CHISELED_PB : PB_BRICKS);
                if (u == 0 && v == av) set(col, floor + 2, LECTERN);
                return;
            }
            // 焼けた本棚の列の残り(東西に 2 列ずつ。真ん中の通り道は空ける)
            if ((Math.abs(u) == 6 || Math.abs(u) == 9) && v > av + 3 && v < 12 && Math.floorMod(v, 5) != 0) {
                int hgt = r01(x, z, 178) < 0.25 ? 0 : 1 + (int) (r01(x, z, 179) * 2.2);
                for (int y = 1; y <= hgt; y++) set(col, floor + y, r01(x, z, 180 + y) < 0.35 ? COAL : BOOKSHELF);
                return;
            }
            // 床に散る灰
            if (d > 3 && r01(x, z, 184) < 0.12) set(col, floor + 1, GRAY_CARPET);
            return;
        }
        // 縁: 床から外の地面へ
        flatten(col, h, b, d, r01(x, z, 185) < 0.5 ? BLACKSTONE : Blocks.TUFF.defaultBlockState());
    }

    /**
     * 灰に沈む玉座の祭壇(灰に沈む王の専用。依頼者の指示 2026-12-10「灰王の祭壇は専用のものを作成して」。武器の建造物の祭壇をやめた)。
     * 焼けた宮殿の玉座の間: 黒石の煉瓦の床(真ん中に金の環)・南から玉座へ金の縁の参道・参道の両脇に玄武岩の柱の列(折れた物・倒れた物、無事な物の上に魂の灯)・
     * 北の段の上の大きな割れた玉座(肘掛け・高い背・金の冠の歯・灰の積もった座)・玉座の左右の高い柱と上の梁から鎖で吊る魂の灯・
     * 縁へ積もる灰の砂丘と崩れた外壁(東西と南は口)。参道の玉座の前に呼ぶ物(灰の王冠。Raids.ASH_THRONE が置く)の台。
     */
    /** 玉座の段の南の端(中心から北へ)・段の幅の半分・玉座の背の高さ・梁の柱の東西の位置と高さ・参道の柱の東西の位置。 */
    public static final int THRONE_FRONT = -10, THRONE_HALF = 6, THRONE_BACK_H = 11, THRONE_GATE_U = 9, THRONE_GATE_H = 15, THRONE_ROW_U = 6;
    /** 参道の柱の南北の位置(中心から)。 */
    public static final int[] THRONE_ROW_V = {-4, 2, 8, 14};
    /** 灰の王冠の台(呼ぶ物)の南北の位置(中心から)。 */
    public static final int THRONE_CROWN_V = THRONE_FRONT + 3;
    private static final BlockState GILDED = Blocks.GILDED_BLACKSTONE.defaultBlockState(), PB = Blocks.POLISHED_BLACKSTONE.defaultBlockState(),
            ASH_POWDER = Blocks.LIGHT_GRAY_CONCRETE_POWDER.defaultBlockState(), ASH_DARK = Blocks.GRAY_CONCRETE_POWDER.defaultBlockState(),
            P_BASALT_X = Blocks.POLISHED_BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            LANTERN_HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true);

    private static void throne(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int au = Math.abs(u);
        if (d >= FLOOR_R) {
            // 縁: 灰の砂丘(外へ元の地面へ)と、崩れた外壁(東西と南の口は開ける)
            int ny = flatten(col, h, b, d, r01(x, z, 185) < 0.6 ? ASH_POWDER : r01(x, z, 186) < 0.5 ? ASH_DARK : Blocks.TUFF.defaultBlockState());
            boolean gap = Math.abs(v) <= 3 || (au <= 3 && v > 0);   // 東西と南の口(東の口に侍従長オルヴェンが立つ)は砂丘も壁も置かない
            int dune = gap ? 0 : (int) Math.round(Math.max(0, 1 - Math.abs(d - FLOOR_R - 2.5) / 3.0) * (1 + Noise.fbm(u / 5.0, v / 5.0, 2, SEED + 187) * 3));
            for (int y = 1; y <= dune; y++) set(col, ny + y, y == dune && r01(x, z, 188) < 0.4 ? ASH_DARK : ASH_POWDER);
            if (!gap && d < FLOOR_R + 1.2 && r01(x, z, 189) < 0.7) {
                int hgt = 1 + (int) (r01(x, z, 190) * 4);
                for (int y = 1; y <= hgt; y++) set(col, ny + dune + y, y == hgt ? (r01(x, z, 191) < 0.5 ? PB_WALL : CRACKED_PB) : PB_BRICKS);
            }
            return;
        }
        // 床: 黒石の煉瓦(ひび・灰の斑)。真ん中に金の環
        double ring = Math.abs(d - 7);
        boolean path = au <= 2 && v > THRONE_FRONT + 1;
        BlockState f = path ? (au == 2 ? GILDED : Math.floorMod(v, 4) == 0 ? CHISELED_PB : PB)
                : ring < 0.6 ? GILDED : ring < 1.4 ? CHISELED_PB
                : r01(x, z, 192) < 0.08 ? CRACKED_PB : r01(x, z, 193) < 0.10 ? SMOOTH_BASALT : PB_BRICKS;
        level(col, h, b, f);
        // 呼ぶ物の台の周り(金の環)
        if (Math.hypot(u, v - THRONE_CROWN_V) < 2.6 && Math.hypot(u, v - THRONE_CROWN_V) > 1.4) set(col, b, GILDED);
        // 玉座の段(北。3 段)と玉座
        int front = THRONE_FRONT;
        if (au <= THRONE_HALF && v <= front && v >= front - 9) {
            int step = Math.min(3, front - v + 1);
            for (int y = 1; y <= step; y++) set(col, b + y, au == THRONE_HALF || y == step && (v == front - step + 1) ? GILDED : PB_BRICKS);
            int top = b + 3;
            int seatV = front - 5;
            if (au <= 2 && v >= seatV - 1 && v <= seatV + 1) {
                set(col, top + 1, CHISELED_PB);   // 座
                if (r01(x, z, 194) < 0.6) set(col, top + 2, GRAY_CARPET);   // 座に積もった灰
            } else if (au == 3 && v >= seatV - 1 && v <= seatV + 1) {
                set(col, top + 1, PB_BRICKS);   // 肘掛け
                set(col, top + 2, v == seatV + 1 ? CHISELED_PB : PB_WALL);
            } else if (au <= 4 && v == seatV - 2) {
                // 背: 真ん中が高く、上に金の冠の歯。真ん中の割れ目(上を欠く)
                int hb = THRONE_BACK_H - au;
                for (int y = 1; y <= hb; y++) {
                    if (au == 0 && y > hb - 4) break;
                    set(col, top + y, y == hb ? GILDED : r01(x, top + y, 195) < 0.15 ? CRACKED_PB : y % 4 == 0 ? CHISELED_PB : PB_BRICKS);
                }
                if (au % 2 == 0 && au != 0) set(col, top + hb + 1, GILDED);
            } else if (au <= THRONE_HALF - 1 && v <= front - 7 && r01(x, z, 196) < 0.5) {
                set(col, top + 1, ASH_POWDER);   // 玉座の後ろに積もる灰
            }
            return;
        }
        // 玉座の左右の高い柱と、上の梁から鎖で吊る魂の灯
        int gv = front - 5;
        if (au == THRONE_GATE_U && v == gv) {
            for (int y = 1; y <= THRONE_GATE_H; y++) set(col, b + y, y == 1 || y == THRONE_GATE_H ? CHISELED_PB : P_BASALT);
            return;
        }
        if (v == gv && au < THRONE_GATE_U) {
            set(col, b + THRONE_GATE_H, au % 3 == 0 ? CHISELED_PB : PB_BRICKS);   // 梁
            if (au == THRONE_GATE_U - 2) {
                for (int y = THRONE_GATE_H - 1; y >= THRONE_GATE_H - 4; y--) set(col, b + y, CHAIN);
                set(col, b + THRONE_GATE_H - 5, LANTERN_HANG);
            }
            return;
        }
        // 参道の柱の列(折れた物・倒れた物。無事な物の上に魂の灯)
        for (int i = 0; i < THRONE_ROW_V.length; i++) {
            int pv = THRONE_ROW_V[i];
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                int pu = sgn * THRONE_ROW_U, k = i * 2 + (sgn > 0 ? 1 : 0);
                boolean broken = r01(pu, pv, 200 + k) < 0.4;
                if (u == pu && v == pv) {
                    int hgt = broken ? 2 + (int) (r01(pu, pv, 210 + k) * 3) : 8 + (int) (r01(pu, pv, 220 + k) * 3);
                    for (int y = 1; y <= hgt; y++) set(col, b + y, y == 1 ? CHISELED_PB : r01(x, b + y, 198) < 0.2 ? CRACKED_PB : P_BASALT);
                    if (!broken) {
                        set(col, b + hgt + 1, CHISELED_PB);
                        set(col, b + hgt + 2, SOUL_LANTERN);
                    }
                    return;
                }
                // 倒れた胴(外へ寝かせる)
                if (broken && k % 2 == 0 && v == pv && sgn * (u - pu) >= 2 && sgn * (u - pu) <= 5) {
                    set(col, b + 1, P_BASALT_X);
                    return;
                }
            }
        }
        // 散る灰・炭・骨(参道と玉座の前は空ける)
        if (!path && d > 4 && Math.hypot(u, v - THRONE_CROWN_V) > 3) {
            double r = r01(x, z, 199);
            if (r < 0.10) set(col, b + 1, GRAY_CARPET);
            else if (r < 0.12) set(col, b + 1, COAL);
            else if (r < 0.135) set(col, b + 1, BONE);
            else if (r < 0.15) set(col, b + 1, ASH_POWDER);
        }
    }
}
