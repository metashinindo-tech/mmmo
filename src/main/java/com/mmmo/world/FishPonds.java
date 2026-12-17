package com.mmmo.world;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/**
 * 主の池(依頼者の決定 2026-12-13: 各地域に主の池を 1 つ。主の魚は主の池で主の餌を付けた時だけ掛かる)。純関数。
 * 置き場所は町・狩場・道・名所・ダンジョンから離れた所(tools/preview/pond_map_&lt;地域&gt;.png の見取り図で選び、GameTest で確かめる)。
 * 形: 楕円の池(縁は雑音で出入り)。水面は土台の 1 つ下、真ん中ほど深い(Hands-On は体長 3 ブロックを超える巨大な魚に浮きの下の水 5、
 * 6 ブロックを超える魚に 8 を求める。深さはそれより深い)。岸の帯は土台の高さにならし、その外はなだらかに元の地形へつなぐ。
 * 地域ごとの飾り: リーフェ = 小島の月の祠、エルダ = 沈んだ倒木と根、カルム = 砂岩の柱の輪、グラシエ = 凍った縁と星の結晶の柱、ノクト = 枯れ木と浮き草。
 * 南の岸に釣りの桟橋。
 */
public final class FishPonds {

    /** 池(中心・横と縦の半径・一番深い所の深さ)。 */
    public record Pond(String id, Continent.Region region, int x, int z, int rx, int rz, int depth) {
        /** 描く範囲(池 + 岸 + つなぎ)。 */
        public int reach() {
            return Math.max(rx, rz) + SHORE + BLEND + 2;
        }

        public boolean covers(int px, int pz) {
            return Math.abs(px - x) <= reach() && Math.abs(pz - z) <= reach();
        }

        /** 池と岸の中(主の餌が効く所。釣り場の足場を含む)。 */
        public boolean nearWater(double px, double pz) {
            return shape(this, (int) Math.floor(px) - x, (int) Math.floor(pz) - z) < SHORE_F;
        }

        /** 入った時の題名・地図の印に使う。半径は岸まで。 */
        public WorldLayout.Site site() {
            return new WorldLayout.Site(id, x, z, Math.max(rx, rz) + SHORE, 0, 0);
        }
    }

    public static final List<Pond> ALL = List.of(
            new Pond("moonview_pond", Continent.Region.RIEFE, -280, -340, 12, 12, 6),
            new Pond("sunken_wood_pool", Continent.Region.ELDA, -920, -1740, 18, 14, 7),
            new Pond("dry_valley_spring", Continent.Region.CALM, -1630, -2730, 15, 12, 7),
            new Pond("starfall_lake", Continent.Region.GLACIE, 830, -3070, 20, 20, 8),
            new Pond("silt_marsh", Continent.Region.NOCTE, 2295, -2185, 30, 24, 10));

    /** 岸の帯の幅と、元の地形へつなぐ幅(ブロック)。岸の帯の外側の形の値。 */
    public static final int SHORE = 5, BLEND = 14;
    public static final double SHORE_F = 1.45;
    /** 桟橋の幅の半分。 */
    public static final int PIER_HALF = 1;

    private static final int SEED = WorldShape.SEED + 5300;

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), GRASS = of(Blocks.GRASS_BLOCK), DIRT = of(Blocks.DIRT), SAND = of(Blocks.SAND),
            GRAVEL = of(Blocks.GRAVEL), CLAY = of(Blocks.CLAY), MUD = of(Blocks.MUD), PODZOL = of(Blocks.PODZOL), MOSS = of(Blocks.MOSS_BLOCK), STONE = of(Blocks.STONE),
            SANDSTONE = of(Blocks.SANDSTONE), CUT_SANDSTONE = of(Blocks.CUT_SANDSTONE), CHISELED_SANDSTONE = of(Blocks.CHISELED_SANDSTONE), SNOW = of(Blocks.SNOW_BLOCK),
            ICE = of(Blocks.ICE), PACKED_ICE = of(Blocks.PACKED_ICE), BLUE_ICE = of(Blocks.BLUE_ICE), CALCITE = of(Blocks.CALCITE), SEA_LANTERN = of(Blocks.SEA_LANTERN),
            LILY = of(Blocks.LILY_PAD), REEDS = of(Blocks.SUGAR_CANE), PLANKS = of(Blocks.SPRUCE_PLANKS), FENCE = of(Blocks.SPRUCE_FENCE), LANTERN = of(Blocks.LANTERN),
            BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), CHISELED = of(Blocks.CHISELED_STONE_BRICKS), SLAB = of(Blocks.STONE_BRICK_SLAB),
            DARK_LOG = of(Blocks.DARK_OAK_LOG), DARK_LOG_X = of(Blocks.DARK_OAK_LOG).setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            MANGROVE_ROOTS = of(Blocks.MANGROVE_ROOTS), MOSS_CARPET = of(Blocks.MOSS_CARPET), DEAD_BUSH = of(Blocks.DEAD_BUSH), SHORT_GRASS = of(Blocks.SHORT_GRASS),
            FERN = of(Blocks.FERN), AZALEA_LEAVES = of(Blocks.AZALEA_LEAVES).setValue(LeavesBlock.PERSISTENT, true), SNOW_LAYER = of(Blocks.SNOW),
            SEAGRASS = of(Blocks.SEAGRASS), SOUL_LANTERN = of(Blocks.SOUL_LANTERN), WHITE_TULIP = of(Blocks.WHITE_TULIP), LILY_VALLEY = of(Blocks.LILY_OF_THE_VALLEY);

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.SAND, Blocks.GRAVEL, Blocks.CLAY, Blocks.MUD, Blocks.PODZOL,
            Blocks.MOSS_BLOCK, Blocks.STONE, Blocks.SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.SNOW_BLOCK, Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE,
            Blocks.CALCITE, Blocks.SEA_LANTERN, Blocks.LILY_PAD, Blocks.SUGAR_CANE, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE, Blocks.LANTERN, Blocks.STONE_BRICKS,
            Blocks.MOSSY_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.STONE_BRICK_SLAB, Blocks.DARK_OAK_LOG, Blocks.MANGROVE_ROOTS, Blocks.MOSS_CARPET, Blocks.DEAD_BUSH,
            Blocks.SHORT_GRASS, Blocks.FERN, Blocks.AZALEA_LEAVES, Blocks.SNOW, Blocks.SEAGRASS, Blocks.SOUL_LANTERN, Blocks.WHITE_TULIP, Blocks.LILY_OF_THE_VALLEY);

    private FishPonds() {}

    /** 池の土台(岸の地面)の高さ: 中心と 4 方の高さの平均。 */
    private static final class Ground {
        static final int[] Y = new int[ALL.size()];

        static {
            for (int i = 0; i < ALL.size(); i++) {
                Pond p = ALL.get(i);
                int sum = 0;
                int[][] at = {{0, 0}, {p.rx(), 0}, {-p.rx(), 0}, {0, p.rz()}, {0, -p.rz()}};
                for (int[] a : at) sum += WorldShape.height(p.x() + a[0], p.z() + a[1]);
                Y[i] = Math.max(WorldShape.SEA + 3, Math.round(sum / (float) at.length));
            }
        }
    }

    public static int baseY(Pond p) {
        return Ground.Y[ALL.indexOf(p)];
    }

    /** 水面の高さ(土台の 1 つ下)。 */
    public static int waterY(Pond p) {
        return baseY(p) - 1;
    }

    @Nullable
    public static Pond at(double x, double z) {
        for (Pond p : ALL) if (p.nearWater(x, z)) return p;
        return null;
    }

    @Nullable
    public static Pond inRegion(Continent.Region r) {
        for (Pond p : ALL) if (p.region() == r) return p;
        return null;
    }

    @Nullable
    public static Pond byId(String id) {
        for (Pond p : ALL) if (p.id().equals(id)) return p;
        return null;
    }

    public static boolean covers(int x, int z) {
        for (Pond p : ALL) if (p.covers(x, z)) return true;
        return false;
    }

    public static boolean clearOfTrees(double x, double z) {
        for (Pond p : ALL) if (Math.abs(x - p.x()) <= p.reach() + 2 && Math.abs(z - p.z()) <= p.reach() + 2) return true;
        return false;
    }

    /** 形の値(1 未満が水、SHORE_F 未満が岸の帯)。縁は雑音で出入りする。 */
    static double shape(Pond p, int u, int v) {
        double du = u / (double) p.rx(), dv = v / (double) p.rz();
        return du * du + dv * dv + 0.12 * (Noise.fbm(u / 7.0, v / 7.0, 2, SEED + p.x()) - 0.5);
    }

    /** 底の深さ(水面からの差)。真ん中ほど深い。 */
    static int floorDepth(Pond p, double f) {
        double t = Math.max(0, 1 - f);
        return Math.max(2, (int) Math.round(p.depth() * Math.pow(t, 0.45)));
    }

    /** 南の岸からの釣りの桟橋(真ん中の手前まで)。 */
    public static boolean isPier(Pond p, int u, int v) {
        return pier(p, u, v);
    }

    static boolean pier(Pond p, int u, int v) {
        return Math.abs(u) <= PIER_HALF && v > 0 && v <= p.rz() + SHORE - 1 && shape(p, u, v) > 0.35;
    }

    // ---- 描く

    /** 列 (x, z) に池を描く。地面の一番上 h。描いたら true(道・木・草花を足さない)。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        for (int i = 0; i < ALL.size(); i++) {
            Pond p = ALL.get(i);
            if (!p.covers(x, z)) continue;
            int u = x - p.x(), v = z - p.z(), b = Ground.Y[i];
            double f = shape(p, u, v);
            double q = Noise.rand01(x, z, SEED + 7);
            if (f < SHORE_F) {
                pondColumn(p, u, v, f, q, col, b);
                return true;
            }
            // 岸の外: 元の地形へなだらかに(岸の帯の外の距離 ≒ (√f − √SHORE_F) × 短い半径)
            double d = (Math.sqrt(f) - Math.sqrt(SHORE_F)) * Math.min(p.rx(), p.rz());
            if (d >= BLEND) return false;
            double t = d / BLEND;
            t = t * t * (3 - 2 * t);
            int top = (int) Math.round(b + (h - b) * t);
            setTop(p, col, h, top, q);
            return true;
        }
        return false;
    }

    /** 地面の一番上を top にする(削るか盛るか)。表は地域の地面。 */
    private static void setTop(Pond p, BlockState[] col, int h, int top, double q) {
        int lo = Math.min(h, top) - 3;
        for (int y = Math.max(1, lo); y <= Math.max(h, top) + 12 && y - WorldShape.MIN_Y < col.length; y++) {
            int i = y - WorldShape.MIN_Y;
            if (y > top) col[i] = AIR;
            else if (y == top) col[i] = surface(p, q);
            else if (y > top - 3) col[i] = sub(p);
        }
        if (top + 1 - WorldShape.MIN_Y < col.length && q < 0.10) col[top + 1 - WorldShape.MIN_Y] = plant(p, q);
    }

    private static BlockState surface(Pond p, double q) {
        return switch (p.region()) {
            case ELDA -> q < 0.5 ? PODZOL : q < 0.8 ? MOSS : GRASS;
            case CALM -> q < 0.7 ? SAND : SANDSTONE;
            case GLACIE -> SNOW;
            case NOCTE -> q < 0.6 ? MUD : q < 0.8 ? MOSS : GRASS;
            default -> GRASS;
        };
    }

    private static BlockState sub(Pond p) {
        return switch (p.region()) {
            case CALM -> SANDSTONE;
            case GLACIE -> STONE;
            case NOCTE -> MUD;
            default -> DIRT;
        };
    }

    private static BlockState plant(Pond p, double q) {
        return switch (p.region()) {
            case ELDA -> q < 0.05 ? FERN : SHORT_GRASS;
            case CALM -> DEAD_BUSH;
            case GLACIE -> SNOW_LAYER;
            case NOCTE -> q < 0.05 ? MOSS_CARPET : SHORT_GRASS;
            default -> q < 0.03 ? WHITE_TULIP : q < 0.05 ? LILY_VALLEY : SHORT_GRASS;
        };
    }

    private static void pondColumn(Pond p, int u, int v, double f, double q, BlockState[] col, int b) {
        int g = b - WorldShape.MIN_Y, w = g - 1;
        for (int i = g + 1; i < Math.min(col.length, g + 24); i++) col[i] = AIR;
        if (f < 1) {
            int fd = floorDepth(p, f);
            int floor = w - fd;
            for (int i = floor - 3; i <= floor; i++) col[i] = bottom(p, q);
            for (int i = floor + 1; i <= w; i++) col[i] = WATER;
            col[g] = AIR;
            surfaceDetail(p, u, v, f, q, col, w, floor);
        } else {
            // 岸の帯(地面は土台の高さ)
            for (int i = g - 4; i < g; i++) col[i] = sub(p);
            col[g] = shore(p, f, q);
            shoreDetail(p, u, v, f, q, col, g);
        }
        if (pier(p, u, v)) pierColumn(p, u, v, f, col, g, w);
    }

    private static BlockState bottom(Pond p, double q) {
        return switch (p.region()) {
            case ELDA, NOCTE -> q < 0.7 ? MUD : CLAY;
            case CALM -> q < 0.8 ? SAND : SANDSTONE;
            case GLACIE -> q < 0.6 ? GRAVEL : STONE;
            default -> q < 0.5 ? CLAY : GRAVEL;
        };
    }

    private static BlockState shore(Pond p, double f, double q) {
        boolean edge = f < 1.15;
        return switch (p.region()) {
            case ELDA -> edge ? (q < 0.5 ? MUD : MOSS) : (q < 0.6 ? PODZOL : MOSS);
            case CALM -> edge ? SAND : (q < 0.8 ? SAND : CUT_SANDSTONE);
            case GLACIE -> edge ? (q < 0.5 ? PACKED_ICE : SNOW) : SNOW;
            case NOCTE -> q < 0.7 ? MUD : MOSS;
            default -> edge ? (q < 0.5 ? SAND : GRAVEL) : GRASS;
        };
    }

    /** 水の中と水面の飾り。 */
    private static void surfaceDetail(Pond p, int u, int v, double f, double q, BlockState[] col, int w, int floor) {
        double r = Noise.rand01(u * 5 + 3, v * 3 + 1, SEED + 11);
        switch (p.region()) {
            case RIEFE -> {
                // 北東の小島に月の祠(石の台・欠けた柱・灯り)
                int iu = u - p.rx() / 2, iv = v + p.rz() / 2;
                double id = Math.hypot(iu, iv);
                if (id <= 2.6) {
                    for (int i = floor; i <= w + 1; i++) col[i] = id <= 1.6 ? BRICKS : MOSSY_BRICKS;
                    if (iu == 0 && iv == 0) {
                        col[w + 2] = CHISELED;
                        col[w + 3] = CHISELED;
                        col[w + 4] = LANTERN;
                    } else if (Math.abs(iu) == 2 && Math.abs(iv) == 2) col[w + 2] = SLAB;
                } else if (f > 0.75 && r < 0.10) col[w + 1] = LILY;
            }
            case ELDA -> {
                // 沈んだ倒木(底を横に這う丸太)と、水面の睡蓮
                if (Math.abs(v - (u / 3)) <= 0 && Math.abs(u) < p.rx() - 3) col[floor + 1] = DARK_LOG_X;
                if (Math.abs(v + 5) <= 0 && Math.abs(u + 4) < 6) col[floor + 1] = DARK_LOG_X;
                if (f < 0.9 && r < 0.05) col[floor + 1] = SEAGRASS;
                if (f > 0.6 && r > 0.93) col[w + 1] = LILY;
            }
            case CALM -> {
                if (f < 0.9 && r < 0.06) col[floor + 1] = SEAGRASS;
            }
            case GLACIE -> {
                // 縁は凍り、真ん中だけ開く(氷の上から釣る)
                if (f > 0.55) col[w] = r < 0.15 ? BLUE_ICE : ICE;
            }
            case NOCTE -> {
                // 浮き草(睡蓮)と、水から立つ枯れ木
                if (r < 0.14) col[w + 1] = LILY;
                if (f > 0.45 && Noise.rand01(u, v, SEED + 13) < 0.006) for (int i = floor + 1; i <= w + 5; i++) col[i] = DARK_LOG;
            }
        }
    }

    /** 岸の帯の飾り。 */
    private static void shoreDetail(Pond p, int u, int v, double f, double q, BlockState[] col, int g) {
        double r = Noise.rand01(u * 3 + 7, v * 5 + 2, SEED + 17);
        switch (p.region()) {
            case RIEFE -> {
                if (f < 1.12 && r < 0.25 && !pier(p, u, v)) for (int i = g + 1; i <= g + 2; i++) col[i] = REEDS;
                else if (r > 0.92) col[g + 1] = r > 0.97 ? WHITE_TULIP : SHORT_GRASS;
            }
            case ELDA -> {
                if (f < 1.12 && r < 0.18) col[g + 1] = MANGROVE_ROOTS;
                else if (r > 0.9) col[g + 1] = FERN;
                else if (r > 0.86 && f > 1.25) for (int i = g + 1; i <= g + 2; i++) col[i] = AZALEA_LEAVES;
            }
            case CALM -> {
                // 岸を囲む砂岩の柱(8 本。高さ 5〜8、上に刻み)
                double ang = Math.atan2(v / (double) p.rz(), u / (double) p.rx());
                int k = (int) Math.floor((ang + Math.PI) / (Math.PI / 4));
                double mid = -Math.PI + (k + 0.5) * (Math.PI / 4);
                int pu = (int) Math.round(Math.cos(mid) * p.rx() * 1.25), pv = (int) Math.round(Math.sin(mid) * p.rz() * 1.25);
                if (Math.abs(u - pu) <= 1 && Math.abs(v - pv) <= 1 && !pier(p, u, v)) {
                    int hgt = 5 + Math.floorMod(k * 7, 4);
                    for (int i = g + 1; i <= g + hgt; i++) col[i] = i == g + hgt ? CHISELED_SANDSTONE : CUT_SANDSTONE;
                } else if (r > 0.95) col[g + 1] = DEAD_BUSH;
            }
            case GLACIE -> {
                // 星の結晶の柱(方解石と青い氷、頭に灯り)
                double ang = Math.atan2(v / (double) p.rz(), u / (double) p.rx());
                int k = (int) Math.floor((ang + Math.PI) / (Math.PI / 3));
                double mid = -Math.PI + (k + 0.5) * (Math.PI / 3);
                int pu = (int) Math.round(Math.cos(mid) * p.rx() * 1.22), pv = (int) Math.round(Math.sin(mid) * p.rz() * 1.22);
                if (Math.abs(u - pu) + Math.abs(v - pv) <= 1 && !pier(p, u, v)) {
                    int hgt = 6 + Math.floorMod(k * 5, 4);
                    for (int i = g + 1; i <= g + hgt; i++) col[i] = i == g + hgt ? SEA_LANTERN : (i % 2 == 0 ? CALCITE : PACKED_ICE);
                } else if (r > 0.8) col[g + 1] = SNOW_LAYER;
            }
            case NOCTE -> {
                if (Noise.rand01(u, v, SEED + 19) < 0.012 && !pier(p, u, v)) for (int i = g + 1; i <= g + 6; i++) col[i] = DARK_LOG;
                else if (r < 0.2) col[g + 1] = MOSS_CARPET;
                else if (r > 0.94) col[g + 1] = SHORT_GRASS;
            }
        }
    }

    /** 桟橋: 板の床(水面の 1 つ上 = 岸の高さ)、柱、先の両脇に灯り。 */
    private static void pierColumn(Pond p, int u, int v, double f, BlockState[] col, int g, int w) {
        col[g] = PLANKS;
        for (int i = g + 1; i < g + 4; i++) col[i] = AIR;
        boolean water = f < 1;
        if (water && Math.abs(u) == PIER_HALF && Math.floorMod(v, 3) == 0) for (int i = w - 2; i < g; i++) col[i] = FENCE;
        boolean tip = !pier(p, u, v - 1);
        if (tip && Math.abs(u) == PIER_HALF) {
            col[g + 1] = FENCE;
            col[g + 2] = p.region() == Continent.Region.NOCTE ? SOUL_LANTERN : LANTERN;
        }
    }
}
