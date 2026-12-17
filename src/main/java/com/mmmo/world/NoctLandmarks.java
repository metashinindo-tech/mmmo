package com.mmmo.world;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * ノクト湿地の名所 8(P4。純関数。依頼者の決定 2026-11-15: 案 A)。発見地点(Discoveries)。置き場所は地形を調べて、拠点・道・狩場・洞窟・祭壇から離した。
 * 硬貨の木(枯れた大木の幹に渡し賃の硬貨が打ち込まれ、倒れた丸太にも。参考: イギリスの硬貨の木)・送り灯の淵(流れ着いた灯籠の筏が浮かぶ淵)・
 * 沈んだ大聖堂の尖塔(水から傾いて突き出る尖塔の先と鐘の窓)・沼から出る巨人の手(泥炭の塚から骨の手が出て、硬貨を摘まむ)・
 * 渡し守の灯台(泥の小島の廃れた灯台と桟橋)・鷺の巣の枯れ林(枯れ木に大きな巣)・霧の石の土手道(水を渡る石の道、真ん中が崩れる)・
 * 墓守のイチイ(石垣の墓地の大樹、根が墓石を抱く)。
 */
public final class NoctLandmarks {

    public enum Kind { COIN_TREE, LANTERN_POOL, SPIRE, HAND, LIGHTHOUSE, ROOKERY, CAUSEWAY, YEW }

    /** @param r 描く範囲の半径(木を避ける範囲 = r + 4)。wet = 水の上に建てる(土台は海の高さ)。 */
    public record Landmark(String id, Kind kind, int x, int z, int r, boolean wet) {
        public boolean covers(int px, int pz) {
            return Math.abs(px - x) <= r && Math.abs(pz - z) <= r;
        }
    }

    public static final List<Landmark> ALL = List.of(
            new Landmark("coin_tree", Kind.COIN_TREE, 1380, -1540, 16, false),
            new Landmark("lantern_pool", Kind.LANTERN_POOL, 1680, -1680, 20, true),
            new Landmark("drowned_spire", Kind.SPIRE, 1780, -1420, 18, true),
            new Landmark("giant_hand", Kind.HAND, 1520, -1120, 16, false),
            new Landmark("ferry_lighthouse", Kind.LIGHTHOUSE, 2140, -1940, 16, true),
            new Landmark("heron_rookery", Kind.ROOKERY, 900, -2100, 20, false),
            new Landmark("misty_causeway", Kind.CAUSEWAY, 1260, -1320, 26, true),
            new Landmark("graveyard_yew", Kind.YEW, 940, -1980, 18, false));

    /** 硬貨の木の幹の半径と高さ。淵の半径と深さ。尖塔の高さ・傾き(1 段で東へ)・下の四角の半分の幅。手の高さの目安。灯台の半径と高さ。土手道の長さの半分と崩れた所の半分。イチイの幹の半径と樹冠の半径。 */
    public static final double TRUNK_R = 1.8, POOL_R = 15, YEW_TRUNK = 2.2, YEW_CROWN = 9;
    public static final int TRUNK_H = 13, POOL_DEPTH = 4, SPIRE_H = 26, SPIRE_HALF = 4, LIGHT_R = 3, LIGHT_H = 16, ISLE_R = 9, CAUSE_HALF = 24, CAUSE_GAP = 3;
    public static final double SPIRE_TILT = 0.35;

    private static final int SEED = WorldShape.SEED + 3900;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(),
            DIRT = Blocks.DIRT.defaultBlockState(), MUD = Blocks.MUD.defaultBlockState(), PACKED_MUD = Blocks.PACKED_MUD.defaultBlockState(),
            PODZOL = Blocks.PODZOL.defaultBlockState(), COARSE = Blocks.COARSE_DIRT.defaultBlockState(), GRASS = Blocks.GRASS_BLOCK.defaultBlockState(),
            GRAVEL = Blocks.GRAVEL.defaultBlockState(), ROOTED = Blocks.ROOTED_DIRT.defaultBlockState(), CALCITE = Blocks.CALCITE.defaultBlockState(),
            DARK_WOOD = Blocks.DARK_OAK_WOOD.defaultBlockState(), STRIPPED = Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState(),
            GILDED = Blocks.GILDED_BLACKSTONE.defaultBlockState(), GOLD = Blocks.RAW_GOLD_BLOCK.defaultBlockState(),
            LOG_X = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            SPRUCE_WOOD = Blocks.SPRUCE_WOOD.defaultBlockState(), SPRUCE_LEAVES = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState(), FENCE = Blocks.SPRUCE_FENCE.defaultBlockState(), LANTERN = Blocks.LANTERN.defaultBlockState(),
            SOUL = Blocks.SOUL_LANTERN.defaultBlockState(), HANG_SOUL = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            LILY = Blocks.LILY_PAD.defaultBlockState(), PICKLE = Blocks.SEA_PICKLE.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.SeaPickleBlock.PICKLES, 3).setValue(net.minecraft.world.level.block.SeaPickleBlock.WATERLOGGED, true),
            BRICKS = Blocks.STONE_BRICKS.defaultBlockState(), MOSSY_BRICKS = Blocks.MOSSY_STONE_BRICKS.defaultBlockState(),
            CRACKED = Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), CHISELED = Blocks.CHISELED_STONE_BRICKS.defaultBlockState(),
            TILES = Blocks.DEEPSLATE_TILES.defaultBlockState(), TILES_CRACKED = Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState(),
            GLASS = Blocks.PURPLE_STAINED_GLASS_PANE.defaultBlockState(), BLACK_WALL = Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState(),
            WALL = Blocks.MOSSY_STONE_BRICK_WALL.defaultBlockState(), COBBLE = Blocks.COBBLESTONE.defaultBlockState(), MOSSY_COBBLE = Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
            BONE = Blocks.BONE_BLOCK.defaultBlockState(), POLISHED = Blocks.POLISHED_ANDESITE.defaultBlockState(), GLASS_BLOCK = Blocks.GLASS.defaultBlockState(),
            ROOTS = Blocks.MANGROVE_ROOTS.defaultBlockState(), CANDLE = Blocks.WHITE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true),
            SHORT_GRASS = Blocks.SHORT_GRASS.defaultBlockState(), DEAD_BUSH = Blocks.DEAD_BUSH.defaultBlockState(), SUGAR_CANE = Blocks.SUGAR_CANE.defaultBlockState(),
            SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState(), MOSS_CARPET = Blocks.MOSS_CARPET.defaultBlockState(), WHITE_WOOL = Blocks.WHITE_WOOL.defaultBlockState(),
            RED_WOOL = Blocks.RED_WOOL.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.STONE, Blocks.DIRT, Blocks.MUD, Blocks.PACKED_MUD, Blocks.PODZOL, Blocks.COARSE_DIRT,
            Blocks.GRASS_BLOCK, Blocks.GRAVEL, Blocks.ROOTED_DIRT, Blocks.CALCITE, Blocks.DARK_OAK_WOOD, Blocks.STRIPPED_DARK_OAK_WOOD, Blocks.GILDED_BLACKSTONE,
            Blocks.RAW_GOLD_BLOCK, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_WOOD, Blocks.SPRUCE_LEAVES, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE, Blocks.LANTERN,
            Blocks.SOUL_LANTERN, Blocks.LILY_PAD, Blocks.SEA_PICKLE, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS,
            Blocks.CHISELED_STONE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.PURPLE_STAINED_GLASS_PANE, Blocks.POLISHED_BLACKSTONE_WALL,
            Blocks.MOSSY_STONE_BRICK_WALL, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.BONE_BLOCK, Blocks.POLISHED_ANDESITE, Blocks.GLASS,
            Blocks.MANGROVE_ROOTS, Blocks.WHITE_CANDLE, Blocks.SHORT_GRASS, Blocks.DEAD_BUSH, Blocks.SUGAR_CANE, Blocks.STONE_BRICK_SLAB, Blocks.MOSS_CARPET,
            Blocks.WHITE_WOOL, Blocks.RED_WOOL);

    private NoctLandmarks() {}

    /** 水の上の名所へ岸から渡す板の道: 探す向きの数と、探す一番遠い所。 */
    public static final int WALK_DIRS = 32, WALK_MAX = 140;

    private static final class Ground {
        static final int[] Y = new int[ALL.size()];
        /** 水の上の名所の板の道の岸の端(x, z。無ければ中心)。 */
        static final int[][] WALK = new int[ALL.size()][];

        static {
            for (int i = 0; i < ALL.size(); i++) {
                Landmark l = ALL.get(i);
                Y[i] = l.wet() ? WorldShape.SEA : WorldShape.height(l.x(), l.z());
                WALK[i] = new int[] {l.x(), l.z()};
                if (!l.wet()) continue;
                // 中心から一番近い陸(海の高さより上、名所の範囲の外)
                int best = Integer.MAX_VALUE;
                for (int k = 0; k < WALK_DIRS; k++) {
                    double a = k * Math.PI * 2 / WALK_DIRS;
                    for (int dd = l.r() + 2; dd <= WALK_MAX; dd++) {
                        int x = l.x() + (int) Math.round(Math.cos(a) * dd), z = l.z() + (int) Math.round(Math.sin(a) * dd);
                        if (WorldShape.height(x, z) <= WorldShape.SEA) continue;
                        if (dd < best) {
                            best = dd;
                            WALK[i] = new int[] {x, z};
                        }
                        break;
                    }
                }
            }
        }
    }

    /** 板の道の岸の端(水の上の名所だけ。ほかは中心)。 */
    public static int[] walkEnd(Landmark l) {
        return Ground.WALK[ALL.indexOf(l)];
    }

    /** 板の道の上か(中心から岸の端まで、幅 3)。高さを測らない(名所の箱の外だけ判定に使う)。 */
    static boolean onWalk(int i, double x, double z) {
        Landmark l = ALL.get(i);
        if (!l.wet()) return false;
        int[] e = Ground.WALK[i];
        return segDist(x, 0, z, new double[] {l.x(), 0, l.z()}, new double[] {e[0], 0, e[1]}) <= 1.2;
    }

    /** 土台の高さ(水の上の名所は海の高さ)。 */
    public static int baseY(Landmark l) {
        return Ground.Y[ALL.indexOf(l)];
    }

    public static int[] center(Landmark l) {
        return new int[] {l.x(), l.z()};
    }

    /** 木を生やさない所。高さを測らない。 */
    public static boolean clearOfTrees(double x, double z) {
        for (Landmark l : ALL) if (Math.abs(x - l.x()) <= l.r() + 4 && Math.abs(z - l.z()) <= l.r() + 4) return true;
        return false;
    }

    /** 道を引かない所(名所と板の道)。WorldShape の初期化の中では呼ばない(岸を測る)。 */
    public static boolean onBoardwalk(double x, double z) {
        for (int i = 0; i < ALL.size(); i++) if (onWalk(i, x, z)) return true;
        return false;
    }

    /** 列 (x, z) に名所を描く。地面の一番上 h。描いたら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        boolean drew = false;
        for (int i = 0; i < ALL.size(); i++) {
            Landmark l = ALL.get(i);
            if (!l.wet() || Math.abs(x - l.x()) > WALK_MAX + 4 || Math.abs(z - l.z()) > WALK_MAX + 4 || !onWalk(i, x, z)) continue;
            // 板の道: 水の上だけ板(海の高さの 1 つ上)、8 ごとに杭と灯り
            if (!l.covers(x, z)) {
                if (h > WorldShape.SEA) return false;
                for (int y = WorldShape.SEA + 1; y <= WorldShape.SEA + 30; y++) if (!get(col, y).isAir()) set(col, y, AIR);
                set(col, WorldShape.SEA + 1, PLANKS);
                if (Math.floorMod(x * 3 + z * 7, 11) == 0) {
                    set(col, WorldShape.SEA, FENCE);
                    set(col, WorldShape.SEA + 2, FENCE);
                    set(col, WorldShape.SEA + 3, SOUL);
                }
                return true;
            }
            drew = true;
        }
        for (int i = 0; i < ALL.size(); i++) {
            Landmark l = ALL.get(i);
            if (!l.covers(x, z)) continue;
            int u = x - l.x(), v = z - l.z(), b = Ground.Y[i];
            double d = Math.hypot(u, v);
            switch (l.kind()) {
                case COIN_TREE -> coinTree(u, v, d, x, z, col, h, b);
                case LANTERN_POOL -> lanternPool(u, v, d, x, z, col, h, b);
                case SPIRE -> spire(u, v, d, x, z, col, h, b);
                case HAND -> hand(u, v, d, x, z, col, h, b);
                case LIGHTHOUSE -> lighthouse(u, v, d, x, z, col, h, b);
                case ROOKERY -> rookery(u, v, d, x, z, col, h, b);
                case CAUSEWAY -> causeway(u, v, d, x, z, col, h, b);
                case YEW -> yew(u, v, d, x, z, col, h, b);
            }
            // 名所の中の板の道(水の上だけ)
            if (drew && get(col, WorldShape.SEA).is(Blocks.WATER) && get(col, WorldShape.SEA + 1).isAir() && d > 3) set(col, WorldShape.SEA + 1, PLANKS);
            return true;
        }
        return false;
    }

    // ---- 道具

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
        for (int y = ny + 1; y <= Math.max(h, ny) + 40 && y < WorldShape.MIN_Y + WorldShape.HEIGHT; y++) if (!get(col, y).isAir()) set(col, y, AIR);
    }

    /** 半径 flat までは高さ b、r までなめらかに元の地面へ。新しい地面の高さ。 */
    private static int flatten(BlockState[] col, int h, int b, double d, double flat, double r, BlockState top) {
        double t = d <= flat ? 0 : Math.min(1, (d - flat) / Math.max(1, r - flat));
        t = t * t * (3 - 2 * t);
        int ny = (int) Math.round(b + (h - b) * t);
        level(col, h, ny, top);
        return ny;
    }

    /** 水面の高さまで水を張る(底は bottom)。 */
    private static void water(BlockState[] col, int bottom, BlockState floor) {
        set(col, bottom, floor);
        for (int y = bottom + 1; y <= WorldShape.SEA; y++) set(col, y, WATER);
        for (int y = WorldShape.SEA + 1; y <= WorldShape.SEA + 40; y++) if (!get(col, y).isAir()) set(col, y, AIR);
    }

    /** 点 (px, py, pz) から線分 a-b までの距離。 */
    static double segDist(double px, double py, double pz, double[] a, double[] b) {
        double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        double t = ((px - a[0]) * dx + (py - a[1]) * dy + (pz - a[2]) * dz) / Math.max(1e-6, dx * dx + dy * dy + dz * dz);
        t = Math.max(0, Math.min(1, t));
        double qx = a[0] + dx * t - px, qy = a[1] + dy * t - py, qz = a[2] + dz * t - pz;
        return Math.sqrt(qx * qx + qy * qy + qz * qz);
    }

    // ---- 硬貨の木

    /** 枝(幹の上の方から斜め上へ、枯れて葉が無い): 始まり・終わり(u, 高さ, v)。 */
    private static final double[][][] COIN_BRANCHES = {
            {{0, 8, 0}, {-6, 13, -2}}, {{0, 10, 0}, {5, 15, 3}}, {{0, 12, 0}, {2, 17, -5}}, {{0, 9, 0}, {3, 12, 6}}, {{-4, 11, -1}, {-7, 15, 2}}};

    private static void coinTree(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        double rr = r01(x, z, 1);
        int g = flatten(col, h, b, d, 8, 16, d < 8 ? (rr < 0.4 ? PODZOL : rr < 0.7 ? COARSE : MUD) : GRASS);
        // 幹: 下は太く根張り、樹皮に硬貨(金の粒の黒石)がびっしり打ち込まれる。上は枯れて白く剥けた木肌
        double tr = TRUNK_R + (d < 4 ? Math.max(0, 1.2 - (g - b) * 0.2) : 0);
        for (int y = 0; y <= TRUNK_H; y++) {
            double rr_ = tr + (y <= 1 ? 1.0 : 0) - y * 0.05;
            if (d <= rr_) {
                boolean coin = y <= 7 && d > rr_ - 1.0 && r01(x * 7 + y, z, 2) < 0.62 - y * 0.05;
                set(col, g + 1 + y, coin ? GILDED : y > 9 ? STRIPPED : DARK_WOOD);
            }
        }
        for (double[][] br : COIN_BRANCHES)
            for (int y = 6; y <= 18; y++) if (segDist(u, y, v, br[0], br[1]) < 0.8) set(col, g + 1 + y, y > 13 ? STRIPPED : DARK_WOOD);
        // 倒れた丸太(南東)にも硬貨
        if (v >= 4 && v <= 6 && u >= 4 && u <= 13) {
            set(col, g + 1, r01(x, z, 3) < 0.45 ? GILDED : LOG_X);
            if (v == 5 && r01(x, z, 4) < 0.35) set(col, g + 2, GILDED);
            return;
        }
        // 根元の供え物: 蝋燭と生の金の欠片
        if (d > tr + 0.5 && d < tr + 2.5 && r01(x, z, 5) < 0.18) {
            set(col, g + 1, r01(x, z, 6) < 0.5 ? CANDLE : GOLD);
            return;
        }
        if (d >= 8 && get(col, g).is(Blocks.GRASS_BLOCK) && r01(x, z, 7) < 0.25) set(col, g + 1, SHORT_GRASS);
    }

    // ---- 送り灯の淵

    private static void lanternPool(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        double edge = POOL_R + (Noise.fbm(u / 5.0, v / 5.0, 2, SEED + 11) - 0.5) * 4;
        if (d < edge) {
            int bottom = WorldShape.SEA - POOL_DEPTH + (int) Math.round(Math.min(2, d / edge * 2.5));
            water(col, bottom, MUD);
            for (int y = bottom - 3; y < bottom; y++) set(col, y, DIRT);
            double q = r01(x, z, 12);
            // 流れ着いた灯籠の筏(板の上に灯籠か蝋燭)と、底で光る海の灯(魂の灯りの色)
            if (q < 0.07 && d < edge - 1.5) {
                set(col, WorldShape.SEA, PLANKS);
                set(col, WorldShape.SEA + 1, r01(x, z, 13) < 0.65 ? LANTERN : CANDLE);
            } else if (q < 0.13) set(col, WorldShape.SEA + 1, LILY);
            else if (q < 0.17) set(col, bottom + 1, PICKLE);
            return;
        }
        // 淵の外: 水はそのまま、浅い所に睡蓮、陸なら葦と蝋燭
        if (h <= WorldShape.SEA) {
            if (r01(x, z, 15) < 0.08) set(col, WorldShape.SEA + 1, LILY);
            return;
        }
        if (r01(x, z, 16) < 0.25 && get(col, h).is(Blocks.GRASS_BLOCK)) set(col, h + 1, SHORT_GRASS);
        else if (r01(x, z, 17) < 0.03) set(col, h + 1, CANDLE);
    }

    // ---- 沈んだ大聖堂の尖塔

    /** 尖塔の高さ y(水面から)の中心の東へのずれと、半分の幅。 */
    public static double spireShift(int y) {
        return y * SPIRE_TILT;
    }

    static double spireHalf(int y) {
        return y < 9 ? SPIRE_HALF : SPIRE_HALF * (1 - (y - 9) / (double) (SPIRE_H - 9)) + 0.4;
    }

    private static void spire(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        // 周りは深い水(元が水でなくても。尖塔の近くだけ)
        if (d < 13 || h <= WorldShape.SEA) water(col, Math.min(h, WorldShape.SEA - (d < 13 ? 5 : 1)), MUD);
        int base = WorldShape.SEA - 3;
        for (int y = 0; y <= SPIRE_H; y++) {
            double cu = spireShift(y), half = spireHalf(y);
            double du = Math.abs(u - cu), dv = Math.abs(v);
            if (du > half + 0.5 || dv > half + 0.5) continue;
            int wy = base + y;
            boolean shell = du > half - 0.5 || dv > half - 0.5;
            if (y < 9) {
                // 鐘の窓の段(中は空ろ、四方に尖った窓と紫の硝子)
                if (!shell) {
                    if (wy <= WorldShape.SEA) set(col, wy, WATER);
                    else set(col, wy, AIR);
                    continue;
                }
                boolean window = y >= 4 && y <= 7 && (Math.abs(v) <= 1 && du > half - 0.5 || Math.abs(u - (int) Math.round(cu)) <= 1 && dv > half - 0.5);
                if (window) {
                    set(col, wy, y == 7 ? CHISELED : GLASS);
                    continue;
                }
                double q = r01(x * 3 + y, z, 21);
                set(col, wy, y == 8 ? CHISELED : q < 0.3 ? MOSSY_BRICKS : q < 0.45 ? CRACKED : BRICKS);
                continue;
            }
            // 屋根(深い色の瓦)
            if (shell || y >= SPIRE_H - 2) set(col, wy, r01(x * 3 + y, z, 22) < 0.2 ? TILES_CRACKED : TILES);
        }
        // 頂の十字
        int top = base + SPIRE_H;
        int cu = (int) Math.round(spireShift(SPIRE_H));
        if (u == cu && v == 0) for (int y = 1; y <= 4; y++) set(col, top + y, BLACK_WALL);
        if (Math.abs(u - (int) Math.round(spireShift(SPIRE_H + 3))) == 1 && v == 0) set(col, top + 3, BLACK_WALL);
        // 水に浮く瓦礫と睡蓮
        if (d > SPIRE_HALF + 2 && r01(x, z, 23) < 0.05) set(col, WorldShape.SEA + 1, LILY);
        else if (d > SPIRE_HALF + 3 && d < 12 && r01(x, z, 24) < 0.04) {
            set(col, WorldShape.SEA, r01(x, z, 25) < 0.5 ? MOSSY_BRICKS : CRACKED);
        }
    }

    // ---- 沼から出る巨人の手

    /** 骨の手: 指の節(u, 高さ, v の線分)と太さ。掌は塚の上で上を向き、指が曲がって、親指と人差し指で硬貨を摘まむ。 */
    private static final double[][][] HAND_BONES = {
            {{0, -2, 3}, {0, 4, 1}}, {{-2, -2, 3}, {-2, 4, 1}}, {{2, -2, 3}, {2, 4, 1}},                      // 手首の骨
            {{-3, 4, 0}, {-4, 9, -1}}, {{-4, 9, -1}, {-4.5, 12, -3}}, {{-4.5, 12, -3}, {-3.5, 13, -5}},       // 小指の側
            {{-1, 5, 0}, {-1.5, 11, -1}}, {{-1.5, 11, -1}, {-1.5, 14, -3.5}}, {{-1.5, 14, -3.5}, {-0.5, 14.5, -6}},
            {{1.5, 5, 0}, {2, 11, -1}}, {{2, 11, -1}, {2.5, 13.5, -3}}, {{2.5, 13.5, -3}, {3.5, 13, -5}},     // 人差し指(硬貨へ)
            {{3, 3, 1}, {6, 7, 0}}, {{6, 7, 0}, {6.5, 10, -2}}, {{6.5, 10, -2}, {5, 12, -4}}};               // 親指
    private static final double[] HAND_R = {1.3, 1.3, 1.3, 0.9, 0.8, 0.7, 0.9, 0.8, 0.7, 0.9, 0.8, 0.7, 1.0, 0.9, 0.8};
    /** 摘まんだ硬貨(縦の円板。中心 u, 高さ, v と半径)。 */
    public static final double[] HAND_COIN = {4.5, 13.5, -4.5, 2.6};

    private static void hand(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        // 泥炭の塚(真ん中が高い)
        double mound = Math.max(0, 1 - d / 12.0);
        int ny = b + (int) Math.round(mound * mound * 3);
        double rr = r01(x, z, 31);
        int g = flatten(col, h, ny, Math.max(0, d - 10), 0, 6, d < 11 ? (rr < 0.4 ? PACKED_MUD : rr < 0.75 ? MUD : PODZOL) : (rr < 0.5 ? MUD : GRASS));
        int base = b + 3;
        for (int y = 0; y <= 18; y++) {
            int wy = base + y - 2;
            if (wy <= g) continue;
            boolean bone = false;
            for (int i = 0; i < HAND_BONES.length && !bone; i++) bone = segDist(u, y - 2, v, HAND_BONES[i][0], HAND_BONES[i][1]) <= HAND_R[i];
            // 掌の板
            if (!bone && y - 2 >= 2 && y - 2 <= 5 && Math.abs(u) <= 3 && v >= -1 && v <= 2) bone = true;
            if (bone) set(col, wy, BONE);
            // 硬貨(東西に立つ円板)
            if (Math.abs(u - HAND_COIN[0]) <= 0.5 && Math.hypot(y - 2 - HAND_COIN[1], v - HAND_COIN[2]) <= HAND_COIN[3]) set(col, wy, GOLD);
        }
        if (d < 11 && d > 6 && r01(x, z, 32) < 0.04) set(col, g + 1, CANDLE);
        else if (d >= 11 && get(col, g).is(Blocks.GRASS_BLOCK) && r01(x, z, 33) < 0.2) set(col, g + 1, SHORT_GRASS);
    }

    // ---- 渡し守の灯台

    private static void lighthouse(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        double isle = ISLE_R + (Noise.fbm(u / 4.0, v / 4.0, 2, SEED + 41) - 0.5) * 3;
        // 桟橋(西へ、水の上の板と杭)
        if (u < 0 && u > -ISLE_R - 7 && Math.abs(v) <= 1 && d >= isle - 1) {
            water(col, Math.min(h, WorldShape.SEA - 3), MUD);
            set(col, WorldShape.SEA + 1, PLANKS);
            if (Math.abs(v) == 1 && Math.floorMod(u, 3) == 0) {
                set(col, WorldShape.SEA, FENCE);
                set(col, WorldShape.SEA - 1, FENCE);
                set(col, WorldShape.SEA + 2, FENCE);
            }
            if (u == -ISLE_R - 6 && v == 1) set(col, WorldShape.SEA + 3, SOUL);
            return;
        }
        if (d >= isle) {
            water(col, Math.min(h, WorldShape.SEA - 3), MUD);
            if (r01(x, z, 42) < 0.04) set(col, WorldShape.SEA + 1, LILY);
            return;
        }
        // 泥の小島
        int g = WorldShape.SEA + 1 + (d < isle - 3 ? 1 : 0);
        level(col, h, g, r01(x, z, 43) < 0.5 ? MUD : GRAVEL);
        // 灯台: 丸い塔(黒い石と白い帯)、入口は西、上は灯室(硝子と魂の灯り。片側の硝子は割れている)
        if (d <= LIGHT_R + 0.5) {
            boolean wall = d > LIGHT_R - 0.6;
            for (int y = 1; y <= LIGHT_H; y++) {
                if (!wall) {
                    set(col, g + y, AIR);
                    continue;
                }
                if (u < 0 && Math.abs(v) == 0 && y <= 2) continue;               // 入口
                if (y % 5 == 3 && Math.abs(u) <= 0 && v > 0) continue;            // 小窓
                set(col, g + y, y % 6 == 0 ? CALCITE : (r01(x * 3 + y, z, 44) < 0.25 ? MOSSY_COBBLE : COBBLE));
            }
            if (!wall && d < 1.5) set(col, g + 1, CANDLE);
            set(col, g + LIGHT_H + 1, POLISHED);
            // 灯室
            if (wall) {
                for (int y = LIGHT_H + 2; y <= LIGHT_H + 4; y++) set(col, g + y, u > 1 && r01(x, z, 45) < 0.6 ? AIR : GLASS_BLOCK);
            } else if (u == 0 && v == 0) set(col, g + LIGHT_H + 2, SOUL);
            set(col, g + LIGHT_H + 5, SLAB);
            if (u == 0 && v == 0) set(col, g + LIGHT_H + 6, BLACK_WALL);
            return;
        }
        // 島の舟の残骸と網干しの杭
        if (u > 3 && u < 7 && v > 2 && v < 5) {
            set(col, g + 1, r01(x, z, 46) < 0.6 ? PLANKS : AIR);
            return;
        }
        if (Math.floorMod(u * 5 + v * 3, 13) == 0 && d > LIGHT_R + 2 && r01(x, z, 47) < 0.5) {
            set(col, g + 1, FENCE);
            set(col, g + 2, FENCE);
        }
    }

    // ---- 鷺の巣の枯れ林

    /** 枯れ木(u, v, 高さ)。 */
    public static final int[][] ROOK_TREES = {{-9, -6, 13}, {-2, -12, 15}, {7, -8, 12}, {-11, 5, 11}, {1, 2, 16}, {9, 6, 13}, {-4, 12, 12}, {12, -1, 10}};

    private static void rookery(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        double rr = r01(x, z, 51);
        int g = flatten(col, h, b, d, 14, 20, d < 15 ? (rr < 0.45 ? MUD : rr < 0.7 ? PODZOL : COARSE) : (rr < 0.5 ? MUD : GRASS));
        if (d < 15 && r01(x, z, 52) < 0.08) set(col, g, CALCITE);                // 白い糞の跡
        for (int[] t : ROOK_TREES) {
            int tu = u - t[0], tv = v - t[1];
            // 幹(1 本、上ほど剥けて白い)
            if (tu == 0 && tv == 0) for (int y = 1; y <= t[2]; y++) set(col, g + y, y > t[2] - 4 ? STRIPPED : DARK_WOOD);
            // 枝(上の方で四方へ 2〜3)
            for (int k = 0; k < 4; k++) {
                int du = k == 0 ? 1 : k == 1 ? -1 : 0, dv = k == 2 ? 1 : k == 3 ? -1 : 0;
                int len = 2 + (int) (r01(t[0], t[1] + k, 53) * 2);
                for (int s = 1; s <= len; s++) if (tu == du * s && tv == dv * s) set(col, g + t[2] - 3 + s / 2 + k % 2, DARK_WOOD);
            }
            // 巣(幹の上の 3×3 の枝の籠、真ん中は窪み)と、縁に白い羽
            if (Math.abs(tu) <= 1 && Math.abs(tv) <= 1) {
                set(col, g + t[2] + 1, (tu == 0 && tv == 0) ? COARSE : ROOTS);
                if (Math.abs(tu) + Math.abs(tv) == 2 && r01(x, z, 54) < 0.3) set(col, g + t[2] + 2, WHITE_WOOL);
            }
        }
        if (d >= 15 && get(col, g).is(Blocks.GRASS_BLOCK) && r01(x, z, 55) < 0.2) set(col, g + 1, SHORT_GRASS);
        else if (d < 15 && get(col, g).is(Blocks.MUD) && r01(x, z, 56) < 0.03) set(col, g + 1, DEAD_BUSH);
    }

    // ---- 霧の石の土手道

    private static void causeway(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        // 道の下と周りは浅い水(東西の端は岸へ上がる)
        boolean road = Math.abs(v) <= 1 && Math.abs(u) <= CAUSE_HALF;
        int bottom = Math.min(h, WorldShape.SEA - 2);
        if (Math.abs(u) > CAUSE_HALF - 2 && h > WorldShape.SEA) bottom = h;
        if (bottom < WorldShape.SEA) water(col, bottom, MUD);
        if (!road) {
            // 道の脇の崩れた石と睡蓮
            if (Math.abs(v) == 2 && Math.abs(u) <= CAUSE_HALF && Math.abs(u) > CAUSE_GAP + 1 && r01(x, z, 61) < 0.3) set(col, WorldShape.SEA, MOSSY_COBBLE);
            else if (bottom < WorldShape.SEA && r01(x, z, 62) < 0.05) set(col, WorldShape.SEA + 1, LILY);
            return;
        }
        int top = WorldShape.SEA + 1;
        // 真ん中が崩れて水へ沈む(飛び石が残る)
        if (Math.abs(u) <= CAUSE_GAP) {
            if (Math.floorMod(u, 2) == 0 && v == 0) set(col, WorldShape.SEA, MOSSY_COBBLE);
            return;
        }
        for (int y = bottom + 1; y < top; y++) set(col, y, r01(x * 3 + y, z, 63) < 0.4 ? MOSSY_COBBLE : COBBLE);
        double q = r01(x, z, 64);
        set(col, top, v == 0 ? (q < 0.3 ? MOSSY_BRICKS : q < 0.45 ? CRACKED : BRICKS) : (q < 0.4 ? MOSSY_COBBLE : COBBLE));
        // 道しるべ: 8 ごとに北の縁の石灯籠
        if (v == -1 && Math.floorMod(u, 8) == 0) {
            set(col, top + 1, WALL);
            set(col, top + 2, SOUL);
        }
    }

    // ---- 墓守のイチイ

    private static void yew(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        double rr = r01(x, z, 71);
        int g = flatten(col, h, b, d, 14, 18, d < 14 ? (rr < 0.6 ? GRASS : rr < 0.85 ? PODZOL : ROOTED) : GRASS);
        // 石垣(半径 14、南に門)
        if (d > 13.5 && d < 14.6) {
            if (!(Math.abs(u) <= 1 && v > 0)) {
                set(col, g + 1, r01(x, z, 72) < 0.4 ? MOSSY_COBBLE : COBBLE);
                if (r01(x, z, 73) < 0.5) set(col, g + 2, WALL);
            } else if (Math.abs(u) == 1) {
                set(col, g + 1, WALL);
                set(col, g + 2, WALL);
                set(col, g + 3, SOUL);
            }
            return;
        }
        // 幹: 太く、ねじれて縦の溝(空ろの割れ目)
        if (d <= YEW_TRUNK + 0.5) {
            for (int y = 1; y <= 9; y++) {
                boolean crack = d > YEW_TRUNK - 0.5 && Math.floorMod((int) Math.round(Math.atan2(v, u) * 3 + y * 0.3), 5) == 0 && y < 6;
                set(col, g + y, crack ? AIR : SPRUCE_WOOD);
            }
        }
        // 根: 幹から墓石へ四方に這い、墓石を抱く
        double ang = Math.atan2(v, u);
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + 0.4;
            double t = u * Math.cos(a) + v * Math.sin(a), off = Math.abs(-u * Math.sin(a) + v * Math.cos(a));
            if (t > YEW_TRUNK && t < 9 && off < 0.9) {
                int hh = t < 5 ? 2 : t < 7.5 ? 1 : 2;
                for (int y = 1; y <= hh; y++) set(col, g + y, y == hh && t >= 7.5 ? ROOTS : SPRUCE_WOOD);
            }
            // 根の先の墓石(根に巻かれる)
            double gu = Math.cos(a) * 8.5, gv = Math.sin(a) * 8.5;
            if (Math.abs(u - Math.round(gu)) <= 0 && Math.abs(v - Math.round(gv)) <= 0) {
                set(col, g + 1, CHISELED);
                set(col, g + 2, MOSSY_BRICKS);
                set(col, g + 3, ROOTS);
            }
        }
        // 樹冠(濃い緑の針葉の塊。下は低く垂れ、地面近くまで)
        double crown = YEW_CROWN * (0.85 + 0.3 * Noise.fbm(u / 4.0, v / 4.0, 2, SEED + 74));
        if (d < crown) {
            int lo = 6 + (int) Math.round(d / crown * 2), hi = 15 - (int) Math.round(Math.pow(d / crown, 2) * 6);
            for (int y = lo; y <= hi; y++) if (get(col, g + y).isAir() && r01(x * 3 + y, z, 75) < 0.9) set(col, g + y, SPRUCE_LEAVES);
        }
        // 墓石の列(樹冠の外)と蝋燭
        if (d > 10 && d < 13 && Math.floorMod(u, 3) == 0 && Math.floorMod(v, 3) == 0) {
            set(col, g + 1, r01(x, z, 76) < 0.5 ? WALL : CHISELED);
            return;
        }
        if (d > 3 && d < 10 && get(col, g + 1).isAir() && r01(x, z, 77) < 0.02) set(col, g + 1, CANDLE);
    }
}
