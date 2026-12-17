package com.mmmo.world;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * 廃都ヴェル(灰都アシュヴェルの大都市の跡。依頼者の指示 2026-12-01「廃都」。人の居ない静かな王都の跡。純関数)。
 * 王の願いが都を灰にした後の姿: 住む人も店も無く、焼け落ちた家並みと崩れた城壁、灰に埋もれた通りだけが残る。真ん中の広場の転移地点(元から)だけは生きている。
 * 第 4 章の死者の都(DeadCityLayout)は、この街並みを墓で写した物なので、通り・広場・家の間取りの考え方を揃える(格子の通り・四角い家・真ん中の広場と列柱)。
 * <ul>
 * <li>城壁: 半径 R_WALL の輪(黒石の煉瓦。上は狭間)。ところどころ崩れて穴が開き、8 つの塔のうち幾つかは折れている。街道(堤から来る道)と王の道の所は門。</li>
 * <li>広場(半径 FORUM_R): 灰を被った石畳と、輪になった列柱(玄武岩の柱。折れた柱・倒れた柱)、四隅に灰で埋まった水盤。</li>
 * <li>通り: 20 ごとの格子(大通りは真ん中の十字で広い)。辻には魂の灯籠の柱(灯っているのは少し。王都は「灯の消えない都」だった)。</li>
 * <li>家: 格子の 1 区画を 4 つの家に分ける。凝灰岩・深層岩の煉瓦の壁は上が崩れてぎざぎざ、屋根は焼け落ち、床は焦げ、灰が積もり、梁が落ちている。扉は通りへ。</li>
 * <li>王の道: 広場から南西の門を抜けて、沈んだ玉座の窪地の東の口(侍従長オルヴェンの立つ所)まで。両側に顔の欠けた像と灯籠の柱。</li>
 * </ul>
 * u = x − CX(東が +)、v = z − CZ(南が +)。地面の高さは大都市の整地の高さ G(WorldLayout の ashvel)。
 */
public final class AshCapitalLayout {

    /** 真ん中(大都市 ashvel の広場)と地面の高さ。 */
    public static final int CX = 60, CZ = -1560, G = 72;
    /** 城壁の輪の半径・厚みの半分・高さ、塔の半径と高さ、広場の半径、格子の幅、大通りと通りの半幅、外の灰の野の幅。 */
    public static final int R_WALL = 62, WALL_HT = 9, TOWER_R = 4, TOWER_H = 13, FORUM_R = 18, CELL = 20, MAIN_HW = 3, OUTSIDE = 8;
    public static final double WALL_HALF = 1.5;
    /** 王の道の終わり(沈んだ玉座の窪地の東の口の外)と半幅、像と灯籠の間隔。 */
    public static final int AVE_X = -34, AVE_Z = -1405, AVE_HW = 3, STATUE_GAP = 16;
    private static final int SEED = WorldShape.SEED + 7300;

    private AshCapitalLayout() {}

    // ---- 形

    public static boolean covers(int x, int z) {
        if (EldaAltars.THRONE_PIT.covers(x, z)) return false;
        int u = x - CX, v = z - CZ;
        if (u * u + v * v <= (R_WALL + OUTSIDE) * (R_WALL + OUTSIDE)) return true;
        return avenue(x, z) <= AVE_HW + 4;
    }

    /** 王の道の中心線からの距離(道の両端の外は大きい値)。 */
    public static double avenue(double x, double z) {
        double ax = CX, az = CZ, dx = AVE_X - ax, dz = AVE_Z - az, len2 = dx * dx + dz * dz;
        double t = ((x - ax) * dx + (z - az) * dz) / len2;
        if (t < 0 || t > 1) return 1e9;
        return Math.abs((x - ax) * dz - (z - az) * dx) / Math.sqrt(len2);
    }

    /** 王の道に沿った位置(広場の真ん中から)。 */
    private static double along(double x, double z) {
        double dx = AVE_X - CX, dz = AVE_Z - CZ, len = Math.hypot(dx, dz);
        return ((x - CX) * dx + (z - CZ) * dz) / len;
    }

    /** 王の道のどちら側か(+1 / −1)。 */
    private static int sideOf(double x, double z) {
        return (x - CX) * (AVE_Z - CZ) - (z - CZ) * (AVE_X - CX) > 0 ? 1 : -1;
    }

    /** 通り(格子と大通り)の上か。 */
    public static boolean street(int u, int v) {
        if (Math.abs(u) <= MAIN_HW || Math.abs(v) <= MAIN_HW) return true;
        int a = Math.floorMod(u, CELL), b = Math.floorMod(v, CELL);
        return a <= 1 || a >= CELL - 1 || b <= 1 || b >= CELL - 1;
    }

    /** 門(城壁を開ける所): 街道の上と、王の道の上。 */
    private static boolean gate(int x, int z) {
        return WorldLayout.onRoad(x, z) || WorldLayout.onRoad(x + 2, z) || WorldLayout.onRoad(x - 2, z) || WorldLayout.onRoad(x, z + 2) || WorldLayout.onRoad(x, z - 2)
                || avenue(x, z) <= AVE_HW + 1.5;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), STONE = of(Blocks.STONE),
            W_BRICK = of(Blocks.POLISHED_BLACKSTONE_BRICKS), W_CRACK = of(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS), W_RAW = of(Blocks.BLACKSTONE),
            W_GILD = of(Blocks.GILDED_BLACKSTONE), W_TOP = of(Blocks.POLISHED_BLACKSTONE_BRICK_WALL),
            TUFF_BRICK = of(Blocks.TUFF_BRICKS), TUFF = of(Blocks.TUFF), TUFF_CHISEL = of(Blocks.CHISELED_TUFF_BRICKS), TUFF_POL = of(Blocks.POLISHED_TUFF),
            DS_BRICK = of(Blocks.DEEPSLATE_BRICKS), DS_CRACK = of(Blocks.CRACKED_DEEPSLATE_BRICKS), DS_TILE = of(Blocks.DEEPSLATE_TILES),
            DS_TILE_CRACK = of(Blocks.CRACKED_DEEPSLATE_TILES), DS_POL = of(Blocks.POLISHED_DEEPSLATE), DS_CHISEL = of(Blocks.CHISELED_DEEPSLATE),
            PLANK = of(Blocks.DARK_OAK_PLANKS), CHAR = of(Blocks.BLACKSTONE), BEAM = of(Blocks.STRIPPED_DARK_OAK_LOG),
            ASH = of(Blocks.LIGHT_GRAY_CONCRETE_POWDER), ASH2 = of(Blocks.CALCITE), PAVE = of(Blocks.POLISHED_BLACKSTONE), PAVE_CHISEL = of(Blocks.CHISELED_POLISHED_BLACKSTONE),
            PILLAR = of(Blocks.POLISHED_BASALT), BASALT = of(Blocks.BASALT), POST = of(Blocks.BLACKSTONE_WALL), SOUL = of(Blocks.SOUL_LANTERN),
            ROOF = of(Blocks.DARK_OAK_SLAB);
    private static final BlockState PILLAR_X = PILLAR.setValue(BlockStateProperties.AXIS, Direction.Axis.X), PILLAR_Z = PILLAR.setValue(BlockStateProperties.AXIS, Direction.Axis.Z),
            BEAM_X = BEAM.setValue(BlockStateProperties.AXIS, Direction.Axis.X), BEAM_Z = BEAM.setValue(BlockStateProperties.AXIS, Direction.Axis.Z),
            ROOF_LOW = ROOF.setValue(SlabBlock.TYPE, SlabType.BOTTOM), PAVE_SLAB = of(Blocks.POLISHED_BLACKSTONE_SLAB).setValue(SlabBlock.TYPE, SlabType.BOTTOM);

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.GILDED_BLACKSTONE,
            Blocks.POLISHED_BLACKSTONE_BRICK_WALL, Blocks.TUFF_BRICKS, Blocks.TUFF, Blocks.CHISELED_TUFF_BRICKS, Blocks.POLISHED_TUFF, Blocks.DEEPSLATE_BRICKS,
            Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.CHISELED_DEEPSLATE,
            Blocks.DARK_OAK_PLANKS, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.LIGHT_GRAY_CONCRETE_POWDER, Blocks.CALCITE, Blocks.POLISHED_BLACKSTONE,
            Blocks.CHISELED_POLISHED_BLACKSTONE, Blocks.POLISHED_BASALT, Blocks.BASALT, Blocks.BLACKSTONE_WALL, Blocks.SOUL_LANTERN, Blocks.DARK_OAK_SLAB,
            Blocks.POLISHED_BLACKSTONE_SLAB);

    private static void set(BlockState[] col, int y, BlockState s) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = s;
    }

    private static double rnd(int a, int b, int salt) {
        return Noise.rand01(a * 31 + salt * 7, b * 17 - salt * 3, SEED + salt);
    }

    // ---- 描く

    /** 列 (x, z) を書く。h はもとの地面の高さ。 */
    public static void overlay(int x, int z, BlockState[] col, int h) {
        int u = x - CX, v = z - CZ;
        double r = Math.hypot(u, v);
        double ad = avenue(x, z);
        if (r > R_WALL + OUTSIDE) {          // 城壁の外の王の道(地面に沿って)
            avenueOutside(x, z, col, h, ad);
            return;
        }
        // 城壁の内と外の灰の野は大都市の整地の高さ G
        int top = Math.max(h, G);
        for (int y = G + 1; y <= top + 24; y++) set(col, y, AIR);
        for (int y = Math.min(h, G) - 4; y < G; y++) set(col, y, STONE);
        if (r > R_WALL + WALL_HALF) {        // 城壁の外の灰の野(灰の吹き溜まりと瓦礫)
            ground(col, x, z, 0.35);
            if (ad <= AVE_HW) set(col, G, paveAt(x, z));
            else if (rnd(x, z, 21) < 0.025) set(col, G + 1, rnd(x, z, 22) < 0.5 ? W_CRACK : W_RAW);
            return;
        }
        if (Math.abs(r - R_WALL) <= WALL_HALF || tower(u, v) >= 0) {
            ground(col, x, z, 0.1);
            if (!gate(x, z)) wall(x, z, u, v, r, col);
            else set(col, G, paveAt(x, z));
            return;
        }
        if (ad <= AVE_HW && r > FORUM_R) {   // 城壁の中の王の道
            set(col, G, paveAt(x, z));
            avenueProps(x, z, col, G, ad);
            return;
        }
        if (r <= FORUM_R) {
            forum(x, z, u, v, r, col);
            return;
        }
        if (street(u, v) || WorldLayout.onRoad(x, z)) {
            double n = Noise.value(x / 6.0, z / 6.0, SEED + 3);   // 灰の吹き溜まりはまとまって(1 マスずつの斑にしない)
            set(col, G, n < 0.2 ? ASH : n < 0.32 ? TUFF : rnd(x, z, 4) < 0.3 ? DS_TILE_CRACK : DS_TILE);
            crossing(u, v, col);
            return;
        }
        house(x, z, u, v, col);
    }

    /** 灰の積もった地面(ash = 灰の割合)。 */
    private static void ground(BlockState[] col, int x, int z, double ash) {
        double n = Noise.value(x / 5.0, z / 5.0, SEED + 1);
        set(col, G, n < ash ? ASH : n < ash + 0.15 ? ASH2 : rnd(x, z, 2) < 0.5 ? TUFF : DS_TILE_CRACK);
    }

    private static BlockState paveAt(int x, int z) {
        if (Noise.value(x / 5.0, z / 5.0, SEED + 5) < 0.16) return ASH;
        double n = rnd(x, z, 6);
        return n < 0.18 ? W_CRACK : n < 0.24 ? PAVE_CHISEL : PAVE;
    }

    // ---- 城壁と塔

    /** 塔の番号(8 つ。門の所は無い)。塔の中でなければ −1。 */
    private static int tower(int u, int v) {
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(22.5 + i * 45);
            double tx = Math.cos(a) * R_WALL, tz = Math.sin(a) * R_WALL;
            if (gate((int) Math.round(tx) + CX, (int) Math.round(tz) + CZ)) continue;
            if (Math.hypot(u - tx, v - tz) <= TOWER_R + 0.3) return i;
        }
        return -1;
    }

    private static void wall(int x, int z, int u, int v, double r, BlockState[] col) {
        int t = tower(u, v);
        double ang = Math.atan2(v, u);
        int height;
        if (t >= 0) {
            boolean broken = t % 3 == 1;                              // 3 つに 1 つの塔は折れている
            height = broken ? 4 + (int) (rnd(x, z, 11) * 4) : TOWER_H;
        } else {
            // 崩れた所(角度のノイズが高い所は穴。縁はぎざぎざ)
            double breach = Noise.value(ang * 9, 0.5, SEED + 12);
            height = breach > 0.72 ? (int) (rnd(x, z, 13) * 2) : breach > 0.62 ? 2 + (int) (rnd(x, z, 14) * 4) : WALL_HT - (int) (rnd(x, z, 15) * 1.6);
        }
        for (int y = G + 1; y <= G + height; y++) {
            double n = rnd(x * 3 + y, z, 16);
            set(col, y, n < 0.18 ? W_CRACK : n < 0.24 ? W_RAW : n < 0.245 ? W_GILD : W_BRICK);
        }
        // 狭間(崩れていない所の上)
        boolean full = t >= 0 ? height == TOWER_H : height >= WALL_HT - 1;
        if (full && Math.floorMod(t >= 0 ? u + v : (int) Math.round(ang * R_WALL), 2) == 0) set(col, G + height + 1, W_TOP);
        // 塔の窓(弓狭間)
        if (t >= 0 && height == TOWER_H && Math.floorMod(u * 3 + v, 5) == 0) set(col, G + 7, AIR);
        // 崩れた所の足元の瓦礫
        if (height <= 2 && rnd(x, z, 17) < 0.4) set(col, G + height + 1, W_RAW);
    }

    // ---- 広場

    private static void forum(int x, int z, int u, int v, double r, BlockState[] col) {
        // 石畳(同心の帯と、灰の吹き溜まり)
        int ring = (int) r;
        BlockState floor = ring % 4 == 0 ? PAVE_CHISEL : ring % 4 == 2 ? DS_POL : PAVE;
        if (Noise.value(x / 5.0, z / 5.0, SEED + 30) < 0.2) floor = ASH;
        set(col, G, floor);
        // 列柱(半径 FORUM_R − 2 の輪に 20 本。折れた柱、倒れた柱)
        double ang = Math.atan2(v, u);
        int n = 20;
        int k = (int) Math.round(ang / (2 * Math.PI) * n);
        double pa = k * 2 * Math.PI / n;
        int pu = (int) Math.round(Math.cos(pa) * (FORUM_R - 2)), pv = (int) Math.round(Math.sin(pa) * (FORUM_R - 2));
        if (avenue(x, z) <= AVE_HW || WorldLayout.onRoad(x, z) || Math.abs(u) <= MAIN_HW || Math.abs(v) <= MAIN_HW) return;   // 通りの所は空ける
        if (u == pu && v == pv) {
            double s = rnd(k, 1, 31);
            int ht = s < 0.25 ? 1 + (int) (rnd(k, 2, 32) * 2) : s < 0.4 ? 3 : 7;   // 折れた柱 / 中ほどで折れた柱 / 立つ柱
            set(col, G + 1, TUFF_CHISEL);
            for (int y = G + 2; y <= G + 1 + ht; y++) set(col, y, PILLAR);
            if (ht == 7) set(col, G + 2 + ht, TUFF_POL);                        // 柱頭
            return;
        }
        // 倒れた柱(輪の外へ向けて横たわる。柱が 1 本ごとに 1 つ)
        if (rnd(k, 3, 33) < 0.25) {
            double fx = Math.cos(pa), fz = Math.sin(pa);
            for (int i = 2; i <= 6; i++) {
                if (u == (int) Math.round(Math.cos(pa) * (FORUM_R - 2) + fx * i) && v == (int) Math.round(Math.sin(pa) * (FORUM_R - 2) + fz * i)) {
                    set(col, G + 1, Math.abs(fx) > Math.abs(fz) ? PILLAR_X : PILLAR_Z);
                    return;
                }
            }
        }
        // 灰で埋まった水盤(四隅。縁は凝灰岩、中は灰)
        for (int q = 0; q < 4; q++) {
            double qa = Math.toRadians(45 + q * 90);
            double d = Math.hypot(u - Math.cos(qa) * 11, v - Math.sin(qa) * 11);
            if (d <= 3.4) {
                set(col, G + 1, d > 2.5 ? TUFF_POL : ASH);
                return;
            }
        }
    }

    // ---- 通りの辻

    /** 通りの辻の角(区画の北西の角の外)に魂の灯籠の柱(3 本に 1 本だけ灯る。残りは折れている)。大通りの上には立てない。 */
    private static void crossing(int u, int v, BlockState[] col) {
        int a = Math.floorMod(u, CELL), b = Math.floorMod(v, CELL);
        if (!(a == 1 && b == 1) || Math.abs(u) <= MAIN_HW || Math.abs(v) <= MAIN_HW) return;
        int cu = Math.floorDiv(u, CELL), cv = Math.floorDiv(v, CELL);
        double s = rnd(cu, cv, 41);
        if (s < 0.34) {
            for (int y = G + 1; y <= G + 3; y++) set(col, y, POST);
            set(col, G + 4, SOUL);
        } else if (s < 0.8) {
            for (int y = G + 1; y <= G + 1 + (int) (s * 3); y++) set(col, y, POST);
        }
    }

    // ---- 家

    /** 家の材料の組(壁・割れた壁・角)。 */
    private static BlockState[] mat(int kind) {
        return switch (kind) {
            case 0 -> new BlockState[] {TUFF_BRICK, TUFF, TUFF_CHISEL};
            case 1 -> new BlockState[] {DS_BRICK, DS_CRACK, DS_CHISEL};
            default -> new BlockState[] {W_BRICK, W_CRACK, W_RAW};
        };
    }

    private static void house(int x, int z, int u, int v, BlockState[] col) {
        int cu = Math.floorDiv(u, CELL), cv = Math.floorDiv(v, CELL);
        int a = Math.floorMod(u, CELL), b = Math.floorMod(v, CELL);
        int mid = CELL / 2;
        // 区画を 4 つの家に分け、間に細い路地
        if (a == mid || b == mid) {
            set(col, G, rnd(x, z, 50) < 0.5 ? ASH : TUFF);
            return;
        }
        int la = a < mid ? 0 : 1, lb = b < mid ? 0 : 1;
        int a0 = la == 0 ? 2 : mid + 1, a1 = la == 0 ? mid - 1 : CELL - 2, b0 = lb == 0 ? 2 : mid + 1, b1 = lb == 0 ? mid - 1 : CELL - 2;
        int id = (cu * 7 + cv * 13) * 4 + la * 2 + lb;
        double s = rnd(id, cu - cv, 51);
        // 1 割は焼け跡だけの空き地(灰と黒い瓦礫)
        if (s < 0.1) {
            set(col, G, rnd(x, z, 52) < 0.6 ? ASH : CHAR);
            if (rnd(x, z, 53) < 0.08) set(col, G + 1, CHAR);
            return;
        }
        boolean collapsed = s < 0.32;
        int hgt = collapsed ? 1 + (int) (rnd(id, 2, 54) * 3) : 3 + (int) (rnd(id, 3, 55) * 6);   // 壁の高さ(床から)
        BlockState[] m = mat((int) (rnd(id, 4, 56) * 3));
        boolean edgeA = a == a0 || a == a1, edgeB = b == b0 || b == b1;
        boolean wallCol = edgeA || edgeB, corner = edgeA && edgeB;
        // 床(焦げた板と黒石、灰)
        double fl = rnd(x, z, 57);
        set(col, G, wallCol ? m[0] : fl < 0.4 ? PLANK : fl < 0.7 ? CHAR : fl < 0.8 ? ASH : TUFF);
        if (wallCol) {
            // 扉は通りの側の真ん中(区画の外側の辺)
            int da = la == 0 ? a0 : a1, db = lb == 0 ? b0 : b1;
            boolean doorSideA = rnd(id, 5, 58) < 0.5;
            int dpos = doorSideA ? (b0 + b1) / 2 : (a0 + a1) / 2;
            boolean door = doorSideA ? a == da && b == dpos && !corner : b == db && a == dpos && !corner;
            // ぎざぎざの崩れ(角は高く残る)
            int top = corner ? hgt : hgt - (int) Math.floor(Noise.value(u / 2.3, v / 2.3, SEED + 59) * (collapsed ? 2 : 4));
            for (int y = G + 1; y <= G + Math.max(1, top); y++) {
                if (door && y <= G + 2) continue;
                boolean window = !corner && !door && hgt >= 4 && (y == G + 2 || y == G + 3) && Math.floorMod(a + b, 3) == 0;
                if (window) continue;
                double n = rnd(x * 5 + y, z, 60);
                set(col, y, corner ? m[2] : n < 0.22 ? m[1] : n < 0.28 ? CHAR : m[0]);
            }
            return;
        }
        // 中: 灰の山・落ちた梁・残った二階の床・屋根の欠片
        if (rnd(x, z, 61) < 0.12) set(col, G + 1, ASH);
        if (!collapsed && rnd(id, 6, 62) < 0.5 && b == (b0 + b1) / 2 && a > a0 + 1 && a < a1 - (int) (rnd(id, 7, 63) * 3)) set(col, G + 1, BEAM_X);
        if (!collapsed && rnd(id, 8, 64) < 0.35 && a == (a0 + a1) / 2 && b > b0 + 1 && b < b1 - 1) set(col, G + 1, BEAM_Z);
        if (!collapsed && hgt >= 6 && rnd(id, 9, 65) < 0.6 && (lb == 0 ? b <= b0 + 3 : b >= b1 - 3) && Noise.value(u / 1.7, v / 1.7, SEED + 66) < 0.7) set(col, G + 4, PLANK);
        if (!collapsed && hgt >= 7 && rnd(id, 10, 67) < 0.4 && (la == 0 ? a <= a0 + 2 : a >= a1 - 2) && Noise.value(u / 1.5, v / 1.5, SEED + 68) < 0.55)
            set(col, G + hgt, ROOF_LOW);
    }

    // ---- 王の道

    /** 城壁の外の王の道: 地面の高さに沿って石畳を敷き、上を空ける。両脇に像と灯籠の柱。 */
    private static void avenueOutside(int x, int z, BlockState[] col, int h, double ad) {
        if (ad > AVE_HW + 4) return;
        int y = h;
        for (int k = y + 1; k <= y + 10; k++) set(col, k, AIR);
        if (ad <= AVE_HW) {
            set(col, y, paveAt(x, z));
            for (int k = y - 3; k < y; k++) set(col, k, STONE);
            return;
        }
        set(col, y, rnd(x, z, 70) < 0.4 ? ASH : TUFF);
        avenueProps(x, z, col, y, ad);
    }

    /** 王の道の脇: 像(台座・体・顔の欠けた頭。倒れた像も)と灯籠の柱。 */
    private static void avenueProps(int x, int z, BlockState[] col, int y, double ad) {
        double al = along(x, z);
        if (al < FORUM_R + 4) return;
        int idx = (int) Math.round(al / STATUE_GAP);
        double off = al - idx * STATUE_GAP;
        int side = sideOf(x, z);
        // 像: 道の縁から 2 外、STATUE_GAP ごと
        if (Math.abs(off) < 0.75 && Math.abs(ad - (AVE_HW + 2)) < 0.75) {
            double s = rnd(idx, side, 71);
            set(col, y + 1, DS_POL);
            set(col, y + 2, DS_POL);
            if (s < 0.2) return;                                   // 台座だけ(像は倒れて砕けた)
            int body = s < 0.45 ? 1 : 3;                           // 腰で折れた像 / 立つ像
            for (int k = 1; k <= body; k++) set(col, y + 2 + k, BASALT);
            if (body == 3) set(col, y + 6, rnd(idx, side, 72) < 0.5 ? DS_CHISEL : W_CRACK);   // 顔の欠けた頭
            return;
        }
        // 倒れた像の体(台座の脇に横たわる)
        if (Math.abs(ad - (AVE_HW + 2)) < 0.75 && off > 1 && off < 4.5 && rnd(idx, side, 71) < 0.2) {
            set(col, y + 1, BASALT.setValue(BlockStateProperties.AXIS, Math.abs(AVE_X - CX) > Math.abs(AVE_Z - CZ) ? Direction.Axis.X : Direction.Axis.Z));
            return;
        }
        // 灯籠の柱: 像と像の間
        if (Math.abs(Math.abs(off) - STATUE_GAP / 2.0) < 0.75 && Math.abs(ad - (AVE_HW + 1)) < 0.75) {
            boolean lit = rnd(idx, side, 73) < 0.4;
            int ht = lit ? 3 : 1 + (int) (rnd(idx, side, 74) * 2);
            for (int k = 1; k <= ht; k++) set(col, y + k, POST);
            if (lit) set(col, y + 4, SOUL);
            return;
        }
        if (ad > AVE_HW && rnd(x, z, 75) < 0.04) set(col, y + 1, PAVE_SLAB);   // 剥がれた敷石
    }
}
