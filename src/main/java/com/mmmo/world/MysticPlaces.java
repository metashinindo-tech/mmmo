package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * 地図に書かない神秘の場所(P4。依頼者の指示 2026-11-15: 添付の建築の絵 6 枚を写して、地域ごとに地図に書いていない場所として足す。純関数)。
 * リーフェ = 花の丘の傾いた苔の巨像と池、エルダ = 段になった沈んだ大穴と模様の池・苔の石柱の谷と岩の橋、
 * カルム = 砂丘の立ち石の原・剣を持つ巨人の峡谷、ノクト = 洞窟の口から見る浮き岩と岩の門の入り江、グラシエ = 雪をかぶった苔の石柱の谷と岩の橋(エルダから移した)。
 * 発見地点・地図の印・題名は無い(入ると動作の欄に名前だけ出す)。宝箱は HiddenChests が SPOTS から選んで置く。
 * 場所は GameTest で拠点・道・名所・洞窟・祭壇・ダンジョンから離れた平らな所を探した。土台の高さは中心の地面で、初めて描く時に 1 回だけ測る。
 */
public final class MysticPlaces {

    public enum Kind { STATUE, PIT, SPIRES, STONES, GORGE, COVE }

    public record Place(String id, Kind kind, Continent.Region region, int x, int z, int r) {
        public boolean covers(int px, int pz) {
            return Math.abs(px - x) <= r && Math.abs(pz - z) <= r;
        }

        public boolean inside(double px, double pz) {
            return Math.hypot(px - x, pz - z) < r;
        }
    }

    public static final List<Place> ALL = List.of(
            new Place("mossy_colossus", Kind.STATUE, Continent.Region.RIEFE, -384, -488, 36),
            new Place("sunken_well", Kind.PIT, Continent.Region.ELDA, -2280, -1784, 38),
            new Place("spire_valley", Kind.SPIRES, Continent.Region.GLACIE, 2280, -3440, 38),   // 2026-11-15: グラシエの合流でエルダから移した(山の霧の谷)
            new Place("standing_stones", Kind.STONES, Continent.Region.CALM, -2100, -3488, 42),
            new Place("sword_gorge", Kind.GORGE, Continent.Region.CALM, -1020, -3800, 42),
            new Place("floating_cove", Kind.COVE, Continent.Region.NOCTE, 1176, -1592, 38));

    /**
     * 宝箱を置ける所。from = 床を探し始める高さ(土台からの差。上から下へ最初の床の上に置く)。
     */
    public record Spot(String id, Place place, int x, int z, int from) {}

    public static final List<Spot> SPOTS = spots();

    /** 巨像の丘の高さと半径。大穴の段の半径と 1 段の深さ。峡谷の深さ。入り江の水面(土台からの差)。 */
    public static final int HILL_H = 7, HILL_R = 22, PIT_RIM = 30, PIT_STEP = 7, PIT_POOL = 8, GORGE_DEPTH = 18, COVE_WATER = -3;

    private static final int SEED = WorldShape.SEED + 4700;

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), STONE = of(Blocks.STONE), ANDESITE = of(Blocks.ANDESITE), TUFF = of(Blocks.TUFF), COBBLE = of(Blocks.COBBLESTONE),
            MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), CRACKED = of(Blocks.CRACKED_STONE_BRICKS),
            CHISELED = of(Blocks.CHISELED_STONE_BRICKS), SMOOTH = of(Blocks.SMOOTH_STONE), GRASS = of(Blocks.GRASS_BLOCK), DIRT = of(Blocks.DIRT), MOSS = of(Blocks.MOSS_BLOCK),
            COARSE = of(Blocks.COARSE_DIRT), GRAVEL = of(Blocks.GRAVEL), CLAY = of(Blocks.CLAY), SAND = of(Blocks.SAND), SANDSTONE = of(Blocks.SANDSTONE),
            RED_SAND = of(Blocks.RED_SAND), WATER = of(Blocks.WATER), LILY = of(Blocks.LILY_PAD), SHORT_GRASS = of(Blocks.SHORT_GRASS), FERN = of(Blocks.FERN),
            DEAD_BUSH = of(Blocks.DEAD_BUSH), COBBLE_WALL = of(Blocks.MOSSY_COBBLESTONE_WALL), OAK_LOG = of(Blocks.OAK_LOG), DARK_LOG = of(Blocks.DARK_OAK_LOG),
            OAK_LEAVES = of(Blocks.OAK_LEAVES).setValue(LeavesBlock.PERSISTENT, true), SNOW = of(Blocks.SNOW_BLOCK), SNOW_LAYER = of(Blocks.SNOW),
            SPRUCE_LEAVES = of(Blocks.SPRUCE_LEAVES).setValue(LeavesBlock.PERSISTENT, true), AZALEA_LEAVES = of(Blocks.AZALEA_LEAVES).setValue(LeavesBlock.PERSISTENT, true),
            BLOOM_LEAVES = of(Blocks.FLOWERING_AZALEA_LEAVES).setValue(LeavesBlock.PERSISTENT, true), AZALEA = of(Blocks.AZALEA), BLOOM_AZALEA = of(Blocks.FLOWERING_AZALEA),
            LAPIS = of(Blocks.LAPIS_BLOCK), PURPLE = of(Blocks.PURPLE_TERRACOTTA), DARK_PRISMARINE = of(Blocks.DARK_PRISMARINE), PRISMARINE = of(Blocks.PRISMARINE),
            SEA_LANTERN = of(Blocks.SEA_LANTERN), SHROOMLIGHT = of(Blocks.SHROOMLIGHT), CALCITE = of(Blocks.CALCITE), CHISELED_TUFF = of(Blocks.CHISELED_TUFF),
            TUFF_BRICKS = of(Blocks.TUFF_BRICKS), POLISHED_ANDESITE = of(Blocks.POLISHED_ANDESITE), GOLD = of(Blocks.GOLD_BLOCK), PLANKS = of(Blocks.SPRUCE_PLANKS),
            FENCE = of(Blocks.SPRUCE_FENCE), ROOTS = of(Blocks.HANGING_ROOTS), LICHEN = of(Blocks.GLOW_LICHEN).setValue(MultifaceBlock.getFaceProperty(Direction.UP), true),
            TERRA_ORANGE = of(Blocks.ORANGE_TERRACOTTA), TERRA_RED = of(Blocks.RED_TERRACOTTA), TERRA_BROWN = of(Blocks.BROWN_TERRACOTTA), TERRA = of(Blocks.TERRACOTTA),
            TERRA_YELLOW = of(Blocks.YELLOW_TERRACOTTA), TERRA_WHITE = of(Blocks.WHITE_TERRACOTTA), RED_SANDSTONE = of(Blocks.RED_SANDSTONE);

    private static final BlockState[] FLOWERS = {of(Blocks.CORNFLOWER), of(Blocks.ALLIUM), of(Blocks.OXEYE_DAISY), of(Blocks.AZURE_BLUET), of(Blocks.PINK_TULIP),
            of(Blocks.WHITE_TULIP), of(Blocks.DANDELION), of(Blocks.POPPY), of(Blocks.LILY_OF_THE_VALLEY)};

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.ANDESITE, Blocks.TUFF, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS,
            Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.MOSS_BLOCK,
            Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.CLAY, Blocks.SAND, Blocks.SANDSTONE, Blocks.RED_SAND, Blocks.WATER, Blocks.LILY_PAD, Blocks.SHORT_GRASS, Blocks.FERN,
            Blocks.DEAD_BUSH, Blocks.MOSSY_COBBLESTONE_WALL, Blocks.OAK_LOG, Blocks.DARK_OAK_LOG, Blocks.OAK_LEAVES, Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES,
            Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.LAPIS_BLOCK, Blocks.PURPLE_TERRACOTTA, Blocks.DARK_PRISMARINE, Blocks.PRISMARINE, Blocks.SEA_LANTERN,
            Blocks.SHROOMLIGHT, Blocks.CALCITE, Blocks.CHISELED_TUFF, Blocks.TUFF_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.GOLD_BLOCK, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE,
            Blocks.HANGING_ROOTS, Blocks.GLOW_LICHEN, Blocks.ORANGE_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.TERRACOTTA, Blocks.YELLOW_TERRACOTTA,
            Blocks.WHITE_TERRACOTTA, Blocks.RED_SANDSTONE, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.PINK_TULIP, Blocks.WHITE_TULIP,
            Blocks.DANDELION, Blocks.POPPY, Blocks.LILY_OF_THE_VALLEY, Blocks.PEONY, Blocks.LILAC, Blocks.CHEST, Blocks.SNOW_BLOCK, Blocks.SNOW, Blocks.SPRUCE_LEAVES);

    private MysticPlaces() {}

    private static List<Spot> spots() {
        List<Spot> out = new ArrayList<>();
        for (Place p : ALL) {
            int[][] s = switch (p.kind()) {
                // {u, v, 床を探し始める高さ}
                case STATUE -> new int[][] {{8, 6, 12}, {-24, 8, 10}, {12, 15, 10}, {-4, -18, 12}, {18, 2, 12}, {-10, 26, 8}};
                case PIT -> new int[][] {{0, 10, -20}, {-10, 1, -20}, {20, 18, -2}, {-21, -14, -4}, {-15, 9, -12}, {6, -27, 0}};
                case SPIRES -> new int[][] {{0, 9, 4}, {-14, 4, 4}, {16, 26, 4}, {-30, -6, 4}, {28, 6, 4}, {-2, -14, 4}};
                case STONES -> new int[][] {{4, 9, 8}, {-14, -12, 8}, {16, -22, 8}, {-22, 12, 8}, {24, 6, 8}, {0, -30, 8}};
                case GORGE -> new int[][] {{6, 5, -12}, {-5, 14, -12}, {-8, -9, -6}, {16, -6, -15}, {0, 20, 2}, {20, 9, 4}};
                case COVE -> new int[][] {{-13, -10, 20}, {10, -13, 24}, {0, 24, 2}, {6, 21, 2}, {-22, 10, 4}, {-24, 1, 4}};
            };
            for (int i = 0; i < s.length; i++) out.add(new Spot(p.id() + "_" + i, p, p.x() + s[i][0], p.z() + s[i][1], s[i][2]));
        }
        return List.copyOf(out);
    }

    private static final class Ground {
        static final int[] Y = new int[ALL.size()];

        static {
            for (int i = 0; i < ALL.size(); i++) Y[i] = WorldShape.height(ALL.get(i).x(), ALL.get(i).z());
        }
    }

    /** 場所の土台(地面の一番上)の高さ。 */
    public static int baseY(Place p) {
        return Ground.Y[ALL.indexOf(p)];
    }

    @org.jetbrains.annotations.Nullable
    public static Place at(double x, double z) {
        for (Place p : ALL) if (p.inside(x, z)) return p;
        return null;
    }

    @org.jetbrains.annotations.Nullable
    public static Place byId(String id) {
        for (Place p : ALL) if (p.id().equals(id)) return p;
        return null;
    }

    public static List<Spot> spotsIn(Continent.Region region) {
        return SPOTS.stream().filter(s -> s.place().region() == region).toList();
    }

    /** 宝箱を置く高さ(床の 1 つ上)。上から下へ探して最初の、上が空いた床。見つからなければ土台の 1 つ上。 */
    public static int chestY(Spot s) {
        int b = baseY(s.place());
        BlockState[] col = WorldShape.column(s.x(), s.z());
        for (int y = b + s.from(); y > b - 40; y--) {
            BlockState here = col[y - WorldShape.MIN_Y], up = col[y + 1 - WorldShape.MIN_Y];
            if (WorldShape.solid(here) && !(here.getBlock() instanceof LeavesBlock) && !WorldShape.solid(up) && up.getFluidState().isEmpty()) return y + 1;
        }
        return b + 1;
    }

    public static boolean clearOfTrees(double x, double z) {
        for (Place p : ALL) if (Math.abs(x - p.x()) <= p.r() + 4 && Math.abs(z - p.z()) <= p.r() + 4) return true;
        return false;
    }

    // ---- 描く

    /** 列 (x, z) に場所を描く。地面の一番上 h。描いたら true(道・木・草花を足さない)。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        for (int i = 0; i < ALL.size(); i++) {
            Place p = ALL.get(i);
            if (!p.covers(x, z)) continue;
            int u = x - p.x(), v = z - p.z(), b = Ground.Y[i];
            double d = Math.hypot(u, v);
            if (d >= p.r()) return false;
            int g = flatten(col, h, b, d, p.r(), p.kind() == Kind.STONES ? SAND : GRASS, p.kind() == Kind.STONES ? SANDSTONE : DIRT);
            double t = blend(d, p.r());
            switch (p.kind()) {
                case STATUE -> statue(u, v, x, z, col, g, b, t);
                case PIT -> pit(u, v, d, x, z, col, g, b);
                case SPIRES -> spires(u, v, x, z, col, g, b, t);
                case STONES -> stones(u, v, x, z, col, g, b, t);
                case GORGE -> gorge(u, v, x, z, col, g, b, t);
                case COVE -> cove(u, v, x, z, col, g, b, t);
            }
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

    private static double r3(int x, int y, int z, int k) {
        return Noise.rand01(x * 31 + y * 7, z * 17 - y * 13, SEED + k);
    }

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** 1 = 場所の中(縁から 8 マスより内)、0 = 縁。 */
    private static double blend(double d, int r) {
        return 1 - smooth((d - (r - 8)) / 8.0);
    }

    /** 半径 r − 8 までは高さ b、縁までなめらかに元の地面へ。新しい地面の高さ。 */
    private static int flatten(BlockState[] col, int h, int b, double d, int r, BlockState top, BlockState under) {
        double t = smooth((d - (r - 8)) / 8.0);
        int ny = (int) Math.round(b + (h - b) * t);
        for (int y = Math.min(h, ny) - 4; y < ny; y++) set(col, y, y < ny - 3 ? STONE : under);
        set(col, ny, top);
        for (int y = ny + 1; y <= Math.max(h, ny) + 60; y++) if (!get(col, y).isAir()) set(col, y, AIR);
        return ny;
    }

    /** 地面を top まで上げる(上 = 草、中 = 土)。 */
    private static void raise(BlockState[] col, int g, int top, BlockState surface, BlockState under) {
        for (int y = g; y < top; y++) set(col, y, under);
        set(col, top, surface);
    }

    private static void flower(BlockState[] col, int g, int x, int z, double p) {
        if (!get(col, g + 1).isAir() || !(get(col, g).is(Blocks.GRASS_BLOCK) || get(col, g).is(Blocks.MOSS_BLOCK))) return;
        double r = r01(x, z, 9);
        if (r < p * 0.08) {
            BlockState tall = (r01(x, z, 11) < 0.5 ? Blocks.PEONY : Blocks.LILAC).defaultBlockState();
            set(col, g + 1, tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
            set(col, g + 2, tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        } else if (r < p * 0.6) set(col, g + 1, FLOWERS[(int) (r01(x, z, 10) * FLOWERS.length)]);
        else if (r < p) set(col, g + 1, SHORT_GRASS);
    }

    private static BlockState rock(int x, int y, int z) {
        double r = r3(x, y, z, 2);
        return r < 0.3 ? ANDESITE : r < 0.42 ? TUFF : r < 0.52 ? COBBLE : STONE;
    }

    /** 苔むした岩。上が空いていれば苔、横は苔の斑。 */
    private static BlockState mossRock(int x, int y, int z, boolean topOpen) {
        double r = r3(x, y, z, 3);
        if (topOpen && r < 0.8) return MOSS;
        if (Noise.value(x / 3.0 + y / 5.0, z / 3.0 - y / 7.0, SEED + 4) > 0.62) return r < 0.5 ? MOSS : MOSSY_COBBLE;
        return rock(x, y, z);
    }

    /** 点 p から線分 a-b までの距離。 */
    private static double seg(double px, double py, double pz, double ax, double ay, double az, double bx, double by, double bz) {
        double dx = bx - ax, dy = by - ay, dz = bz - az, l = dx * dx + dy * dy + dz * dz;
        double s = l == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy + (pz - az) * dz) / l));
        return Math.sqrt(Math.pow(px - ax - dx * s, 2) + Math.pow(py - ay - dy * s, 2) + Math.pow(pz - az - dz * s, 2));
    }

    /** 小さな木(幹 h、葉の玉 r)。 */
    private static void tree(BlockState[] col, int u, int v, int tu, int tv, int ground, int h, double r, BlockState log, BlockState leaves) {
        double e = Math.hypot(u - tu, v - tv);
        if (e > r + 0.5) return;
        if (u == tu && v == tv) for (int y = ground + 1; y <= ground + h; y++) set(col, y, log);
        int cy = ground + h;
        for (int y = cy - 2; y <= cy + 3; y++) {
            double dy = (y - cy) / (y < cy ? 1.3 : 1.0);
            if (e * e + dy * dy * 1.6 <= r * r && get(col, y).isAir()) set(col, y, leaves);
        }
    }

    // ---- リーフェ: 苔の巨像(花の丘の上で傾いて祈る衣の像、丘の麓の池、樫の木 3 本、落ちた石)

    private static final int SU = 6, SV = -6;
    private static final double LEAN = Math.toRadians(14), STATUE_SCALE = 1.4;

    private static int hill(int u, int v) {
        double dh = Math.hypot(u - 4, v + 4);
        return (int) Math.round(HILL_H * smooth(1 - dh / HILL_R));
    }

    /** 像の中か。0 = 外、1 = 石、2 = 顔(なめらかな石)。 */
    private static int statueAt(double lx, double ly, double lz) {
        lx /= STATUE_SCALE;
        ly /= STATUE_SCALE;
        lz /= STATUE_SCALE;
        double up = ly * Math.cos(LEAN) + lx * Math.sin(LEAN), side = lx * Math.cos(LEAN) - ly * Math.sin(LEAN), fb = lz;
        if (up < -1 || up > 27.5) return 0;
        // 衣: 裾が広がり肩へ細くなる楕円。縦の襞
        if (up <= 19) {
            double a = 5.8 - 1.6 * (up / 19) + (up < 3 ? (3 - up) * 0.45 : 0);
            a *= 1 + 0.06 * Math.sin(Math.atan2(fb, side) * 8);
            double bb = a * 0.75;
            if ((side / a) * (side / a) + (fb / bb) * (fb / bb) <= 1) return 1;
        }
        // 肩
        double sx = side / 5.2, sy = (up - 18.5) / 2.5, sz = fb / 3.2;
        if (sx * sx + sy * sy + sz * sz <= 1) return 1;
        // 腕と組んだ手
        for (int k = -1; k <= 1; k += 2) if (seg(side, up, fb, k * 4.4, 17.5, 0.5, k * 1.6, 14, 3.2) <= 1.4) return 1;
        double hx = side / 2.6, hy = (up - 14) / 1.6, hz = (fb - 3.6) / 1.6;
        if (hx * hx + hy * hy + hz * hz <= 1) return 1;
        // 頭と頭巾(前は顔が見える)
        double head = Math.sqrt(side * side + (up - 23.5) * (up - 23.5) + (fb - 0.3) * (fb - 0.3));
        double hood = Math.sqrt(side * side + (up - 23.3) * (up - 23.3) + (fb + 0.3) * (fb + 0.3));
        if (hood <= 3.4 && fb < 2.0) return 1;
        if (head <= 2.6) return 2;
        return 0;
    }

    private static void statue(int u, int v, int x, int z, BlockState[] col, int g, int b, double t) {
        // 池(丘の麓の南西)
        double pd = Math.hypot(u + 15, v - 13) + (Noise.value(x / 4.0, z / 4.0, SEED + 5) - 0.5) * 2.4;
        if (pd < 8) {
            set(col, g - 3, CLAY);
            for (int y = g - 2; y <= g; y++) set(col, y, WATER);
            if (pd < 6.5 && r01(x, z, 6) < 0.12) set(col, g + 1, LILY);
            return;
        }
        int top = g + (int) Math.round(hill(u, v) * t), ground = top;
        raise(col, g, top, GRASS, DIRT);
        // 落ちた石(苔むした丸い岩)
        int[][] boulders = {{-6, 4, 2}, {14, 6, 2}, {-2, -16, 1}, {-20, -10, 1}};
        for (int[] bo : boulders) {
            double e = Math.hypot(u - bo[0], v - bo[1]);
            double rr = bo[2] + 0.6;
            if (e <= rr) {
                int gy = g + hill(bo[0], bo[1]);
                int hgt = (int) Math.round(Math.sqrt(rr * rr - e * e) * 1.2);
                for (int y = gy; y <= gy + hgt; y++) set(col, y, mossRock(x, y, z, y == gy + hgt));
                top = Math.max(top, gy + hgt);
            }
        }
        // 樫の木
        int[][] trees = {{-26, 4, 6}, {-8, 25, 5}, {22, 18, 6}};
        for (int[] tr : trees) tree(col, u, v, tr[0], tr[1], g + hill(tr[0], tr[1]), tr[2], 3.2, OAK_LOG, OAK_LEAVES);
        // 像(丘の上で東へ傾く。半ば土に埋まる)
        if (Math.abs(u - SU) <= 20 && Math.abs(v - SV) <= 12) {
            int sb = b + hill(SU, SV) - 3;
            for (int y = sb; y <= sb + 40; y++) {
                int k = statueAt(u - SU, y - sb, v - SV);
                if (k == 0) continue;
                boolean open = statueAt(u - SU, y + 1 - sb, v - SV) == 0;
                set(col, y, k == 2 ? (r3(x, y, z, 7) < 0.2 ? MOSSY_COBBLE : SMOOTH) : mossRock(x, y, z, open));
                top = Math.max(top, y);
            }
        }
        if (top == ground && get(col, top + 1).isAir()) flower(col, top, x, z, 0.85);
    }

    // ---- エルダ: 沈んだ大穴(段になった苔の壁、段ごとの石段、段の上の木、底の模様の池)

    /** 段の番号(0 = 縁の外、1〜3 = 段、4 = 底)。 */
    private static int ring(double rr) {
        if (rr >= PIT_RIM) return 0;
        if (rr >= PIT_RIM - 6) return 1;
        if (rr >= PIT_RIM - 12) return 2;
        if (rr >= PIT_RIM - 18) return 3;
        return 4;
    }

    private static double inner(int k) {
        return PIT_RIM - 6 * k;
    }

    private static void pit(int u, int v, double d, int x, int z, BlockState[] col, int g, int b) {
        double ang = Math.atan2(v, u);
        double rr = d + (Noise.value(Math.cos(ang) * 3 + 10, Math.sin(ang) * 3, SEED + 12) - 0.5) * 2.4;
        int k = ring(rr);
        if (k == 0) {
            // 縁の低い石垣(ところどころ崩れる)
            if (rr < PIT_RIM + 1.4 && r01(x, z, 13) < 0.7) set(col, g + 1, COBBLE_WALL);
            else flower(col, g, x, z, 0.35);
            return;
        }
        int top = b - PIT_STEP * k;
        // 石段: 段 k の上の壁に沿って、1 つ上の段から 1 マスずつ下りる(段ごとに 90 度ずらす)
        double band = inner(k - 1) - 1.5;
        if (Math.abs(rr - band) <= 1.4) {
            double a0 = (k - 1) * Math.PI / 2 + 0.3;
            double s = ((ang - a0) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI) * band;
            if (s < PIT_STEP) top = b - PIT_STEP * (k - 1) - (int) Math.floor(s) - 1;
        }
        for (int y = top + 1; y <= g; y++) set(col, y, AIR);
        // 壁の面(段の内側の縁): 苔の石積みと彫りの帯。中は石
        double toWall = inner(k - 1) - rr;
        for (int y = top - 5; y <= top; y++) {
            BlockState s;
            if (y == top) s = k == 4 ? MOSS : (r01(x, z, 14) < 0.5 ? MOSS : GRASS);
            else if (toWall < 1.6 || inner(k) - rr > -1.6) {
                int band2 = (b - y) % PIT_STEP;
                double r = r3(x, y, z, 15);
                s = band2 == 3 ? CHISELED : r < 0.4 ? MOSSY_BRICKS : r < 0.55 ? CRACKED : r < 0.7 ? MOSS : BRICKS;
            } else s = STONE;
            set(col, y, s);
        }
        if (k == 4) {
            // 底: 模様の池(輪と扇の模様、光る石)、縁は彫った石と灯りの茸
            double pr = d;
            if (pr < PIT_POOL) {
                int ri = (int) (pr * 1.1), sec = (int) Math.floor((ang + Math.PI) / (Math.PI / 4));
                BlockState pat = pr < 1.2 ? SEA_LANTERN : (ri + sec) % 3 == 0 ? LAPIS : (ri + sec) % 3 == 1 ? PURPLE : DARK_PRISMARINE;
                if (Math.abs(pr - 5) < 0.5 && sec % 2 == 0) pat = SEA_LANTERN;
                set(col, top - 3, pat);
                for (int y = top - 2; y <= top; y++) set(col, y, WATER);
                return;
            }
            if (pr < PIT_POOL + 1) {
                int sec = (int) Math.floor((ang + Math.PI) / (Math.PI / 2) + 0.5);
                set(col, top, Math.abs(ang - (sec * Math.PI / 2 - Math.PI)) < 0.06 ? SHROOMLIGHT : CHISELED);
                return;
            }
        }
        // 段の縁(内側)へ垂れるつつじの葉
        if (inner(k) - rr > -1.2 && k < 4 && r01(x, z, 16) < 0.45) {
            set(col, top, r01(x, z, 17) < 0.5 ? BLOOM_LEAVES : AZALEA_LEAVES);
            if (r01(x, z, 18) < 0.5) set(col, top - 1, AZALEA_LEAVES);
            return;
        }
        // 段の上の木(段ごとに 2 本)と茂み
        for (int i = 0; i < 2; i++) {
            double ta = k * 1.7 + i * Math.PI + 0.9;
            double tr = k == 4 ? PIT_POOL + 3.5 : inner(k) + 3;
            int tu = (int) Math.round(Math.cos(ta) * tr), tv = (int) Math.round(Math.sin(ta) * tr);
            if (Math.hypot(u - tu, v - tv) <= 3.2) {
                tree(col, u, v, tu, tv, top, 4 + (k + i) % 2, 2.8, DARK_LOG, (i + k) % 2 == 0 ? BLOOM_LEAVES : AZALEA_LEAVES);
                return;
            }
        }
        if (!get(col, top + 1).isAir()) return;
        double r = r01(x, z, 19);
        if (r < 0.06) set(col, top + 1, r < 0.03 ? BLOOM_AZALEA : AZALEA);
        else if (r < 0.3) set(col, top + 1, FERN);
        else if (r < 0.45) set(col, top + 1, SHORT_GRASS);
    }

    // ---- エルダ: 苔の石柱の谷(高い石柱、柱の間の岩の橋、柱の頂の茂み、白い石の小さな門の跡)

    /** {u, v, 太さ, 高さ}。 */
    private static final double[][] SPIRES = {{-22, -14, 5.0, 44}, {-8, -24, 4.0, 36}, {8, -20, 5.5, 48}, {24, -8, 4.5, 40}, {20, 14, 4.0, 34}, {-24, 10, 4.5, 38},
            {-12, 22, 3.5, 30}, {6, 24, 3.0, 26}, {14, -2, 3.2, 28}, {-14, -2, 3.0, 24}};
    /** 岩の橋 {柱 A, 柱 B, A の高さ, B の高さ, 持ち上がり}。 */
    private static final int[][] SPANS = {{2, 3, 28, 26, 4}, {0, 1, 30, 26, 3}, {5, 6, 24, 20, 3}};

    private static double spireR(double[] s, int ly, double ang, int x, int z) {
        double t = ly / s[3];
        if (t > 1) return -1;
        double r = s[2] * (1.15 - 0.55 * t) * (1 + 0.13 * Math.sin(ang * 5 + s[0]));
        r += (Noise.value(ly / 4.0 + s[0], ang * 2, SEED + 21) - 0.5) * 1.4;
        if (t > 0.9) r *= Math.sqrt(Math.max(0, (1 - t) / 0.1));
        return r;
    }

    private static boolean inSpire(int u, int ly, int v, int x, int z) {
        for (double[] s : SPIRES) {
            double e = Math.hypot(u - s[0], v - s[1]);
            if (e > s[2] * 1.4 + 1) continue;
            if (ly >= 0 && e <= spireR(s, ly, Math.atan2(v - s[1], u - s[0]), x, z)) return true;
        }
        return false;
    }

    /** 岩の橋の中か(高さ ly は土台から)。 */
    private static boolean inSpan(int u, int ly, int v) {
        for (int[] sp : SPANS) {
            double[] a = SPIRES[sp[0]], c = SPIRES[sp[1]];
            double dx = c[0] - a[0], dz = c[1] - a[1], l = dx * dx + dz * dz;
            double s = ((u - a[0]) * dx + (v - a[1]) * dz) / l;
            if (s < 0 || s > 1) continue;
            double w = Math.hypot(u - a[0] - dx * s, v - a[1] - dz * s);
            if (w > 2.8) continue;
            double yc = sp[2] + (sp[3] - sp[2]) * s + sp[4] * Math.sin(Math.PI * s);
            double half = 2.2 * Math.sqrt(1 - (w / 2.8) * (w / 2.8));
            if (ly >= yc - half && ly <= yc + half) return true;
        }
        return false;
    }

    private static void spires(int u, int v, int x, int z, BlockState[] col, int g, int b, double t) {
        // グラシエ(山の谷): 地面と柱の上と橋の上は雪、頂の冠は唐檜の葉、草花は少ない
        boolean snowy = Continent.regionAt(x, z) == Continent.Region.GLACIE;
        set(col, g, snowy ? (r01(x, z, 20) < 0.5 ? SNOW : GRASS) : r01(x, z, 20) < 0.3 ? MOSS : GRASS);
        int top = g;
        for (int ly = 0; ly <= 50; ly++) {
            boolean in = inSpire(u, ly, v, x, z) || inSpan(u, ly, v);
            if (!in) continue;
            int y = b + ly;
            if (y < g) continue;
            boolean open = !inSpire(u, ly + 1, v, x, z) && !inSpan(u, ly + 1, v);
            set(col, y, snowy && open ? SNOW : mossRock(x, y, z, open));
            if (open) {
                // 頂と橋の上の茂み、下へ垂れる葉(雪の谷は雪の薄い層)
                double r = r3(x, y, z, 22);
                if (snowy) set(col, y + 1, SNOW_LAYER);
                else if (r < 0.35) set(col, y + 1, r < 0.12 ? (r < 0.05 ? BLOOM_AZALEA : AZALEA) : FERN);
            }
            top = Math.max(top, y);
        }
        // 橋の下に垂れる根
        for (int ly = 8; ly <= 40; ly++) {
            int y = b + ly;
            if (get(col, y).isAir() && (inSpan(u, ly + 1, v)) && r01(x + ly, z, 23) < 0.35) set(col, y, ROOTS);
        }
        // 柱の頂の葉の冠
        for (double[] s : SPIRES) {
            double e = Math.hypot(u - s[0], v - s[1]);
            double cr = s[2] * 0.95;
            if (e > cr) continue;
            int cy = b + (int) s[3] - 1;
            for (int y = cy; y <= cy + 3; y++) {
                double dy = y - cy - 1;
                if (e * e + dy * dy * 2 <= cr * cr && get(col, y).isAir()) set(col, y, snowy ? SPRUCE_LEAVES : r3(x, y, z, 24) < 0.3 ? BLOOM_LEAVES : AZALEA_LEAVES);
            }
        }
        // 白い石の門の跡(霧の中の白い町の名残)
        if (v >= 11 && v <= 13) {
            if ((u >= -5 && u <= -4) || (u >= 3 && u <= 4)) {
                int hgt = u > 0 ? 5 : 7;
                for (int y = g + 1; y <= g + hgt; y++) set(col, y, CALCITE);
                return;
            }
            if (u > -5 && u < 2 && v <= 12) set(col, g + 7, CALCITE);
        }
        if ((u == 7 || u == 8) && v >= 14 && v <= 18) {   // 倒れた白い柱
            set(col, g + 1, CALCITE);
            return;
        }
        if (top == g && get(col, g + 1).isAir() && snowy) {
            if (get(col, g).is(Blocks.SNOW_BLOCK) || r01(x, z, 26) < 0.5) set(col, g + 1, SNOW_LAYER);
            else if (r01(x, z, 25) < 0.2) set(col, g + 1, FERN);
        } else if (top == g && get(col, g + 1).isAir()) {
            double r = r01(x, z, 25);
            if (r < 0.3) set(col, g + 1, FERN);
            else if (r < 0.5) set(col, g + 1, SHORT_GRASS);
            else if (r < 0.54) set(col, g + 1, FLOWERS[8]);
        }
    }

    // ---- カルム: 立ち石の原(砂丘、荒い立ち石 9、倒れた柱 3、真ん中の碑の刻印)

    /** {u, v, 幅の半分, 厚みの半分, 高さ, 向き}。 */
    private static final double[][] MONOLITHS = {{-18, -16, 2.0, 1.4, 22, 0.3}, {-6, -24, 1.6, 1.2, 16, -0.4}, {8, -18, 2.4, 1.6, 26, 0.1}, {22, -10, 1.8, 1.3, 18, 0.7},
            {-24, 4, 2.2, 1.5, 20, -0.2}, {-10, 10, 1.5, 1.2, 14, 0.9}, {6, 2, 2.6, 1.8, 28, 0.2}, {20, 16, 2.0, 1.4, 19, -0.6}, {-4, 26, 1.7, 1.3, 15, 0.4}};
    /** 倒れた柱 {u0, v0, u1, v1, 太さ}。 */
    private static final double[][] FALLEN = {{-14, -4, -2, 0, 1.6}, {12, 24, 26, 27, 1.4}, {14, -2, 18, -13, 1.8}};

    private static int dune(int u, int v, int x, int z) {
        return (int) Math.round(2.4 * Math.sin((u * 0.6 + v * 0.8) / 6 + Noise.value(x / 20.0, z / 20.0, SEED + 30) * 3) + (Noise.value(x / 9.0, z / 9.0, SEED + 31) - 0.5) * 2);
    }

    private static int monolith(int u, int ly, int v, int x, int z) {
        for (int i = 0; i < MONOLITHS.length; i++) {
            double[] m = MONOLITHS[i];
            double du = u - m[0], dv = v - m[1];
            if (Math.abs(du) > 4 || Math.abs(dv) > 4) continue;
            double a = du * Math.cos(m[5]) + dv * Math.sin(m[5]), c = -du * Math.sin(m[5]) + dv * Math.cos(m[5]);
            double hc = m[4] - 3 * r01(x, z, 32) - Math.abs(a) / m[2] * 2;
            if (ly < -3 || ly > hc) continue;
            double tt = Math.max(0, ly) / m[4];
            double w = m[2] * (1 - 0.25 * tt) + 0.3 - r3(x, ly, z, 33) * 0.6, th = m[3] * (1 - 0.2 * tt) + 0.3 - r3(x, ly, z, 34) * 0.5;
            if (Math.abs(a) <= w && Math.abs(c) <= th) return i + 1;
        }
        return 0;
    }

    private static void stones(int u, int v, int x, int z, BlockState[] col, int g, int b, double t) {
        int top = g + (int) Math.round(dune(u, v, x, z) * t);
        // 立ち石の根元の砂の吹き溜まり
        for (double[] m : MONOLITHS) if (Math.hypot(u - m[0], v - m[1]) < m[2] + 2.2) top = Math.max(top, g + 1);
        raise(col, g, top, SAND, SANDSTONE);
        int high = top;
        for (int ly = -3; ly <= 30; ly++) {
            int k = monolith(u, ly, v, x, z);
            if (k == 0) continue;
            int y = b + ly;
            double r = r3(x, y, z, 35);
            BlockState s = r < 0.35 ? TUFF : r < 0.6 ? STONE : r < 0.8 ? ANDESITE : COBBLE;
            if (k == 7 && (ly == 9 || ly == 10 || ly == 17)) s = ly == 17 ? TUFF_BRICKS : CHISELED_TUFF;   // 真ん中の碑の刻印の帯
            set(col, y, s);
            high = Math.max(high, y);
        }
        // 倒れた柱(半ば砂に埋まり、ところどころ割れている)
        for (double[] f : FALLEN) {
            double dx = f[2] - f[0], dz = f[3] - f[1], l = Math.hypot(dx, dz);
            double s = ((u - f[0]) * dx + (v - f[1]) * dz) / (l * l);
            if (s < 0 || s > 1) continue;
            double w = Math.hypot(u - f[0] - dx * s, v - f[1] - dz * s);
            if (w > f[4] || (s * l) % 5 < 0.6) continue;
            double half = Math.sqrt(f[4] * f[4] - w * w);
            double yc = top + f[4] - 1.2;
            for (int y = (int) Math.round(yc - half); y <= (int) Math.round(yc + half); y++) {
                set(col, y, r3(x, y, z, 36) < 0.5 ? STONE : r3(x, y, z, 37) < 0.5 ? TUFF : CRACKED);
                high = Math.max(high, y);
            }
        }
        if (high == top && get(col, top + 1).isAir() && r01(x, z, 38) < 0.025) set(col, top + 1, DEAD_BUSH);
    }

    // ---- カルム: 剣の巨人の峡谷(縞の崖の割れ目、底の川、西の壁の下り坂、東の壁から現れる剣を立てた巨人、吊り橋)

    private static int gorgeW(int v, int x, int z) {
        double w = 10 + (Noise.value(z / 8.0, 3, SEED + 40) - 0.5) * 4;
        return (int) Math.round(w * smooth((42 - 6 - Math.abs(v)) / 8.0));
    }

    private static BlockState strata(int y) {
        return switch (Math.floorMod(y, 11)) {
            case 0, 1 -> TERRA_RED;
            case 2 -> TERRA_ORANGE;
            case 3, 4 -> TERRA;
            case 5 -> TERRA_YELLOW;
            case 6 -> RED_SANDSTONE;
            case 7, 8 -> TERRA_ORANGE;
            case 9 -> TERRA_WHITE;
            default -> TERRA_BROWN;
        };
    }

    /** 巨人の中か(x = 前へ −、y = 峡谷の底から、z = 横)。0 = 外、1 = 石、2 = 剣の刃、3 = 鍔と柄頭(金)。 */
    private static int giant(double x, double y, double z) {
        // 剣(切っ先を床へ立て、両手で柄を握る)
        if (x >= -4.5 && x < -3.5) {
            if (y >= 0 && y < 11 && Math.abs(z) <= (y < 1.5 ? 0.4 : 1.2)) return 2;
            if (y >= 11 && y < 12 && Math.abs(z) <= 3.4) return 3;
            if (y >= 12 && y < 15 && Math.abs(z) <= 0.5) return 1;
            if (y >= 15 && y < 16 && Math.abs(z) <= 1.2) return 3;
        }
        for (int k = -1; k <= 1; k += 2) {
            if (Math.hypot(x, z - k * 2.2) <= 1.7 && y >= 0 && y < 9) return 1;   // 脚
            if (seg(x, y, z, 0, 18.5, k * 4.6, -3.6, 13.5, k * 1.4) <= 1.3) return 1;   // 腕
            if (Math.sqrt(Math.pow(x + 3.8, 2) + Math.pow(y - 13.5, 2) + Math.pow(z - k * 1.0, 2)) <= 1.4) return 1;   // 手
            if (Math.sqrt(x * x + Math.pow(y - 19, 2) + Math.pow(z - k * 5.2, 2)) <= 2.3) return 1;   // 肩当て
        }
        if (y >= 8 && y < 12 && (z / 4.2) * (z / 4.2) + (x / 2.6) * (x / 2.6) <= 1) return 1;   // 腰の垂れ
        if (y >= 11 && y < 19.5) {
            double hz = 4.0 + (y - 11) * 0.1;
            if ((z / hz) * (z / hz) + (x / 2.6) * (x / 2.6) <= 1) return 1;   // 胴
        }
        if (Math.sqrt(Math.pow(x + 0.2, 2) + Math.pow(y - 22.5, 2) + z * z) <= 2.0) return 1;   // 頭(兜)
        if (y >= 24 && y < 25.6 && x >= -2 && x <= 1.5 && Math.abs(z) <= 0.5) return 1;   // 兜の鶏冠
        if (y >= 19.5 && y < 21 && Math.abs(z) <= 1.3 && Math.abs(x) <= 1.3) return 1;   // 首
        return 0;
    }

    private static void gorge(int u, int v, int x, int z, BlockState[] col, int g, int b, double t) {
        int floor = b - GORGE_DEPTH;
        int w = gorgeW(v, x, z);
        boolean niche = u >= 6 && u <= 16 && Math.abs(v) <= 7, ramp = u >= -10 && u <= -7 && v >= -30 && v <= -12;
        boolean cut = Math.abs(u) < w || niche || ramp;
        // 崖の面は縞(崖の上の数マスまで)
        for (int y = floor - 3; y < g; y++) set(col, y, strata(y));
        set(col, g, r01(x, z, 41) < 0.6 ? RED_SAND : COARSE);
        int top = g;
        if (cut) {
            top = floor;
            // 西の壁の下り坂(北から南へ 1 マスずつ)
            if (ramp) top = Math.max(floor, b - (v + 30) - 1);
            for (int y = top + 1; y <= g; y++) set(col, y, AIR);
            double river = u - 1.5 * Math.sin(v / 7.0);
            if (Math.abs(river) < 3 && !niche && top == floor) {
                set(col, floor - 3, GRAVEL);
                for (int y = floor - 2; y <= floor; y++) set(col, y, WATER);
                if (Math.abs(river) < 2 && r01(x, z, 42) < 0.04) set(col, floor, mossRock(x, floor, z, true));   // 川の中の岩
            } else {
                set(col, top, top == floor ? (r01(x, z, 43) < 0.5 ? GRAVEL : COARSE) : r01(x, z, 44) < 0.5 ? COARSE : RED_SAND);
                if (top == floor && Math.abs(river) < 4.5) set(col, top, SAND);
                if (get(col, top + 1).isAir() && r01(x, z, 45) < 0.03) set(col, top + 1, DEAD_BUSH);
            }
        }
        // 巨人(東の壁の窪みに立ち、西を向く)
        if (u >= 4 && u <= 18 && Math.abs(v) <= 8) {
            for (int y = floor + 1; y <= floor + 26; y++) {
                int k = giant(u - 12.5, y - floor - 1, v);
                if (k == 0) continue;
                set(col, y, k == 2 ? POLISHED_ANDESITE : k == 3 ? GOLD : r3(x, y, z, 46) < 0.25 ? COBBLE : r3(x, y, z, 47) < 0.35 ? ANDESITE : STONE);
            }
        }
        // 吊り橋(崖の上の高さ。真ん中が 2 マス下がる)
        if (v >= 19 && v <= 21 && Math.abs(u) <= w) {
            double s = u / (double) Math.max(1, w);
            int by = b - (int) Math.round(2 * (1 - s * s));
            if (v == 20) set(col, by, PLANKS);
            else {
                set(col, by, PLANKS);
                set(col, by + 1, FENCE);
            }
        }
    }

    // ---- ノクト: 浮き岩の入り江(南の洞窟の口、青い入り江、浮かぶ岩の島 4、岩の門 2、海の岩柱、島へ上る浮き石の段、島の間の吊り橋)

    /** 浮き島 {u, v, 半径, 上の高さ(水面から), 厚み}。 */
    private static final double[][] ISLES = {{-10, -12, 5.5, 12, 8}, {8, -16, 4.5, 16, 7}, {12, -2, 3.5, 9, 5}, {-14, 2, 3.0, 7, 4}};
    /** 岩の門 {u0, v0, u1, v1, 高さ}。 */
    private static final double[][] GATES = {{-18, -8, -6, -24, 18}, {10, -24, 17, -4, 14}};
    private static final int LAGOON = 20;

    private static int water(int b) {
        return b + COVE_WATER;
    }

    private static void cove(int u, int v, int x, int z, BlockState[] col, int g, int b, double t) {
        int wl = water(b);
        double lr = Math.hypot(u, v + 8) + (Noise.value(x / 5.0, z / 5.0, SEED + 50) - 0.5) * 3;
        int ground = g;
        // 入り江と浜
        if (lr < LAGOON) {
            int bottom = wl - 2 - (int) Math.round(4 * (1 - lr / LAGOON));
            for (int y = bottom - 2; y <= bottom; y++) set(col, y, r01(x, z, 51) < 0.15 ? PRISMARINE : SAND);
            for (int y = bottom + 1; y <= wl; y++) set(col, y, WATER);
            for (int y = wl + 1; y <= g; y++) set(col, y, AIR);
        } else if (lr < LAGOON + 4) {
            int top = Math.min(g, wl + (int) Math.round((lr - LAGOON) * 0.9));
            ground = top;
            for (int y = top + 1; y <= g; y++) set(col, y, AIR);
            set(col, top, SAND);
            set(col, top - 1, SAND);
        } else flower(col, g, x, z, 0.3);
        // 浮き島(上は草と木、下は尖った岩、根が垂れる)
        for (int i = 0; i < ISLES.length; i++) {
            double[] s = ISLES[i];
            double e = Math.hypot(u - s[0], v - s[1]);
            double rr = s[2] * (1 + 0.12 * (Noise.value(x / 2.5, z / 2.5, SEED + 52 + i) - 0.5));
            if (e > rr) continue;
            int topY = wl + (int) s[3] + (int) Math.round(1 - (e / rr) * (e / rr));
            int botY = wl + (int) s[3] - (int) Math.round(s[4] * (1 - Math.pow(e / rr, 1.5))) - (r01(x, z, 53) < 0.3 ? 1 : 0);
            for (int y = botY; y <= topY; y++) set(col, y, y == topY ? GRASS : y >= topY - 1 ? DIRT : mossRock(x, y, z, false));
            if (r01(x, z, 54) < 0.3) set(col, botY - 1, ROOTS);
            if (s[2] >= 4.5) tree(col, u, v, (int) s[0], (int) s[1], wl + (int) s[3] + 1, 5, 3.0, OAK_LOG, OAK_LEAVES);
            else if (get(col, topY + 1).isAir()) flower(col, topY, x, z, 0.5);
        }
        // 岩の門(足は水の中)
        for (double[] gt : GATES) {
            double dx = gt[2] - gt[0], dz = gt[3] - gt[1], l = dx * dx + dz * dz;
            double s = ((u - gt[0]) * dx + (v - gt[1]) * dz) / l;
            if (s < -0.05 || s > 1.05) continue;
            double w = Math.hypot(u - gt[0] - dx * Math.max(0, Math.min(1, s)), v - gt[1] - dz * Math.max(0, Math.min(1, s)));
            if (w > 2.6) continue;
            double sc = Math.max(0, Math.min(1, s));
            double yc = wl - 3 + gt[4] * Math.sin(Math.PI * sc);
            double half = 2.0 * Math.sqrt(1 - (w / 2.6) * (w / 2.6)) + (sc < 0.12 || sc > 0.88 ? 2.5 : 0);
            for (int y = (int) Math.round(yc - half - (sc < 0.12 || sc > 0.88 ? 4 : 0)); y <= (int) Math.round(yc + half); y++)
                set(col, y, mossRock(x, y, z, y == (int) Math.round(yc + half)));
        }
        // 海の岩柱
        double pe = Math.hypot(u - 14, v + 12);
        if (pe <= 2.4) for (int y = wl - 4; y <= wl + 10 - (int) Math.round(pe); y++) set(col, y, mossRock(x, y, z, y == wl + 10 - (int) Math.round(pe)));
        // 浜から島 1 へ上る浮き石の段(1 マスずつ上がる)
        for (int k = 0; k <= 10; k++) {
            double su = -24 + (-15 + 24) * k / 10.0, sv = 2 + (-8 - 2) * k / 10.0;
            if (Math.abs(u - su) < 1.0 && Math.abs(v - sv) < 1.0) {
                int y = wl + 2 + k;
                if (get(col, y).isAir()) set(col, y, r01(x, z, 55 + k) < 0.5 ? MOSSY_COBBLE : MOSS);
            }
        }
        // 島 1 と島 2 の間の吊り橋
        {
            double ax = -10 + 5, az = -12 - 1, bx = 8 - 4, bz = -16 + 0.5;
            double dx = bx - ax, dz = bz - az, l = dx * dx + dz * dz;
            double s = ((u - ax) * dx + (v - az) * dz) / l;
            if (s >= 0 && s <= 1) {
                double w = Math.abs((u - ax) * dz - (v - az) * dx) / Math.sqrt(l);
                int by = wl + 12 + (int) Math.round(4 * s - 2 * Math.sin(Math.PI * s));
                if (w <= 0.8) set(col, by, PLANKS);
                else if (w <= 1.6) {
                    set(col, by, PLANKS);
                    set(col, by + 1, FENCE);
                }
            }
        }
        // 南の洞窟の口(岩の殻、北を向いた口、天井の光る苔と根)
        double ce = Math.hypot(u, v - 22);
        double cr = 12 + (Noise.value(x / 3.0, z / 3.0, SEED + 56) - 0.5) * 2.5;
        if (ce <= cr && lr >= LAGOON) {
            for (int y = ground + 1; y <= ground + 14; y++) {
                double dy = y - ground;
                double outer = Math.sqrt(ce * ce + dy * dy * 1.2);
                boolean shell = outer <= cr;
                boolean hollow = outer <= cr - 3;
                boolean mouth = v < 18 && dy < 9 * Math.sqrt(Math.max(0, 1 - (u / 9.0) * (u / 9.0)));
                if (shell && !hollow && !mouth) set(col, y, mossRock(x, y, z, outer > cr - 1 && dy > 0 && ce < cr - 2));
            }
            // 天井(殻の内側の一番上の空き)
            for (int y = ground + 13; y > ground + 1; y--) {
                if (get(col, y).isAir() && !get(col, y + 1).isAir() && !get(col, y + 1).is(Blocks.WATER)) {
                    double r = r01(x, z, 57);
                    if (r < 0.25) set(col, y, LICHEN);
                    else if (r < 0.4) set(col, y, ROOTS);
                    break;
                }
            }
        }
    }
}
