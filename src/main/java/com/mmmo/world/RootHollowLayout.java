package com.mmmo.world;

import com.mmmo.world.DungeonLayout.Corridor;
import com.mmmo.world.DungeonLayout.Kind;
import com.mmmo.world.DungeonLayout.Plan;
import com.mmmo.world.DungeonLayout.Room;
import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.jetbrains.annotations.Nullable;

/**
 * エルダ大森林のダンジョン「泉の底の根の洞」(P4。第 1 章の終わり。純関数。配置 A: 依頼者の決定 2026-11-13)。
 * 廃村シズクの北の崖の裂け目から入り、太い主根の周りの螺旋の坂で地下へ下りる。
 * 前室(白い茸の糸の洞)→ 広間 1(根の柱の林)→ 根の橋(下は暗い淵)→ 広間 2(光る茸の地底湖)→ 主の間(願いの溜まる大空洞)→
 * 宝の間(泉の真下の水盤)。部屋と通路の形は DungeonLayout の Room・Corridor を使う(進行は DungeonRun、定義は rpg/dungeons/root_hollow.json)。
 * 村(ShizukuLayout)の地面には触らない: 主の間と宝の間は村の真下の深い所にある。
 */
public final class RootHollowLayout {

    public static final String ID = "root_hollow";
    /** 床の高さ(床のブロックの y)、通路の空き。 */
    public static final int FLOOR_Y = 36, CORRIDOR_AIR = 4;
    /** この高さより下が「中」(螺旋の坂の途中から。進行と帰還の判定)。 */
    public static final int INSIDE_Y = 62;
    /** 縦穴(螺旋の坂)の中心と半径、主根の半径、1 周で下る高さ。 */
    public static final int SHAFT_X = -1300, SHAFT_Z = -2550, SHAFT_R = 8, PITCH = 16;
    public static final double TAPROOT_R = 2.2, RAMP_IN = 4.6, RAIL_OUT = 5.5;
    /** 入口の踊り場の広さ(坂の始まりの手前の角度、ラジアン)。 */
    public static final double LANDING = 0.45;
    /** 入口: 崖の面の z、裂け目の通路の床の高さ(ブロックの y)、通路の空き、空まで開いた裂け目の奥行き。 */
    public static final int FACE_Z = -2523, MOUTH_Y = 76, MOUTH_AIR = 5, OPEN_DEPTH = 7;
    /** 裂け目の前の斜面: 南の端の z(ここで元の地面につながる)。 */
    public static final int APPROACH_Z = -2512;
    /** 崖(岩の塊)の中心・半分の幅・半分の奥行き・高さの目安。 */
    public static final int CRAG_Z = -2543, CRAG_RX = 14, CRAG_RZ = 21, CRAG_TOP = 88;
    /** 根の橋の下の淵: 範囲の z、底の高さ、天井までの空き。 */
    public static final int ABYSS_Z0 = -2527, ABYSS_Z1 = -2499, ABYSS_BOTTOM = 10, ABYSS_AIR = 10;
    /** 地底湖: 島の半径、水の外の半径。 */
    public static final double ISLAND_R = 8.5, LAKE_R = 12.2;
    /** 宝の間の上の縦の穴(泉の方へ)の半径と、てっぺんの高さ。 */
    public static final double CHIMNEY_R = 2.5;
    public static final int CHIMNEY_TOP = 62;

    private static final int SEED = WorldShape.SEED + 2000;

    public static final Plan PLAN = new Plan(List.of(
            new Room("entry", Kind.ENTRY, -1322, -2550, 6, 5, 6),
            new Room("hall1", Kind.HALL, -1352, -2545, 13, 13, 9),
            new Room("hall2", Kind.HALL, -1352, -2478, 16, 16, 10),
            new Room("parkour", Kind.PARKOUR, -1352, -2513, 10, 14, 10),
            new Room("boss", Kind.BOSS, -1300, -2473, 20, 20, 17),
            new Room("reward", Kind.REWARD, -1300, -2440, 6, 6, 7)),
            List.of(
            new Corridor("shaft_link", -1309, -2550, -1315, -2550),
            new Corridor("to_hall1", -1329, -2550, -1338, -2550),
            new Corridor("to_hall2", -1352, -2531, -1352, -2528),
            new Corridor("to_hall2b", -1352, -2498, -1352, -2495),
            new Corridor("to_boss", -1335, -2473, -1321, -2473),
            new Corridor("to_reward", -1300, -2452, -1300, -2447)));

    /** 範囲(この外は何も描かない)。 */
    public static final int X0 = -1372, X1 = -1272, Z0 = -2566, Z1 = -2428;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), TUFF = Blocks.TUFF.defaultBlockState(),
            DEEP = Blocks.COBBLED_DEEPSLATE.defaultBlockState(), ROOTED = Blocks.ROOTED_DIRT.defaultBlockState(), MOSS = Blocks.MOSS_BLOCK.defaultBlockState(),
            PACKED = Blocks.PACKED_MUD.defaultBlockState(), MUDDY = Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState(), ROOTS = Blocks.MANGROVE_ROOTS.defaultBlockState(),
            WOOD = Blocks.DARK_OAK_WOOD.defaultBlockState(), SLAB = Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            RED_CAP = Blocks.RED_MUSHROOM_BLOCK.defaultBlockState(), SHROOMLIGHT = Blocks.SHROOMLIGHT.defaultBlockState(),
            HANGING_ROOTS = Blocks.HANGING_ROOTS.defaultBlockState(), STEM = Blocks.MUSHROOM_STEM.defaultBlockState(), CALCITE = Blocks.CALCITE.defaultBlockState(),
            COBWEB = Blocks.COBWEB.defaultBlockState(), SEA_LANTERN = Blocks.SEA_LANTERN.defaultBlockState(),
            LANTERN = Blocks.SOUL_LANTERN.defaultBlockState(), LANTERN_HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            WISH = Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(), CAP = Blocks.WARPED_WART_BLOCK.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(),
            BARRIER = Blocks.BARRIER.defaultBlockState(), CLAY = Blocks.CLAY.defaultBlockState(), ANDESITE = Blocks.ANDESITE.defaultBlockState(),
            MOSSY_COBBLE = Blocks.MOSSY_COBBLESTONE.defaultBlockState(), COARSE = Blocks.COARSE_DIRT.defaultBlockState(), CARPET = Blocks.MOSS_CARPET.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.TUFF, Blocks.COBBLED_DEEPSLATE, Blocks.ROOTED_DIRT, Blocks.MOSS_BLOCK, Blocks.PACKED_MUD,
            Blocks.MUDDY_MANGROVE_ROOTS, Blocks.MANGROVE_ROOTS, Blocks.DARK_OAK_WOOD, Blocks.DARK_OAK_SLAB, Blocks.HANGING_ROOTS, Blocks.MUSHROOM_STEM, Blocks.CALCITE,
            Blocks.COBWEB, Blocks.SEA_LANTERN, Blocks.SOUL_LANTERN, Blocks.PEARLESCENT_FROGLIGHT, Blocks.WARPED_WART_BLOCK, Blocks.WATER, Blocks.BARRIER, Blocks.CLAY,
            Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE, Blocks.COARSE_DIRT, Blocks.MOSS_CARPET, Blocks.RED_MUSHROOM_BLOCK, Blocks.SHROOMLIGHT);

    /** 列の部分。 */
    public enum Part { ENTRY, HALL1, PILLAR, BRIDGE, RAIL, VOID, LAND, CAUSEWAY, WATER, BOSS, REWARD, CORRIDOR, PK_LEDGE, PK_PAD }

    /**
     * アスレ(依頼者の指示 2026-11-27。エルダの根の洞は跳ねる茸): 広間 1 と広間 2 の間の淵の橋を、根の段と跳ねる茸の足場に置き換えた。進むのは南。
     * 足場(北の端からの距離 a0〜a1、広間 1 の真ん中からの横 l0〜l1、床からの高さ dy、跳ねる茸なら 1)。入口の段(a ≤ 1)と出口の段(a ≥ 26)は橋の幅。
     */
    public static final int[][] PK_STEPS = {{4, 4, 0, 0, 0, 1}, {7, 9, -1, 0, 3, 0}, {12, 12, 1, 1, 2, 0}, {15, 15, 0, 0, 0, 1}, {18, 20, -1, 0, 4, 0},
            {23, 23, 1, 1, 2, 0}, {25, 25, -1, -1, 1, 0}};
    public static final int PK_ENTRY_A = 1, PK_EXIT_A = 26;

    /** 掘る列: 部分・空き(床の上の空気の数)。 */
    public record Cell(Part part, int air) {}

    private RootHollowLayout() {}

    public static boolean under(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1;
    }

    // ---- 形

    private static double shaftDist(int x, int z) {
        return Math.hypot(x - SHAFT_X, z - SHAFT_Z);
    }

    /** 角の丸い四角の中か(縁は雑音で出入り)。返す値 = 壁からの深さ(負 = 外)。 */
    private static double roomDepth(Room r, int x, int z) {
        double corner = 4, qx = Math.abs(x - r.x()) - (r.hw() - corner), qz = Math.abs(z - r.z()) - (r.hd() - corner);
        double sd = Math.hypot(Math.max(qx, 0), Math.max(qz, 0)) + Math.min(Math.max(qx, qz), 0) - corner;
        return -sd - 1.6 * Noise.fbm(x / 5.0, z / 5.0, 2, SEED + 1);
    }

    /** 通路の中か(幅 3。両端は部屋の中へ 3 伸ばして、雑音の縁で塞がらないようにする)。 */
    private static boolean inCorridor(Corridor c, int x, int z) {
        boolean alongZ = c.x0() == c.x1();
        int lo = alongZ ? Math.min(c.z0(), c.z1()) : Math.min(c.x0(), c.x1()), hi = alongZ ? Math.max(c.z0(), c.z1()) : Math.max(c.x0(), c.x1());
        return alongZ ? Math.abs(x - c.x0()) <= 1 && z >= lo - 3 && z <= hi + 3 : Math.abs(z - c.z0()) <= 1 && x >= lo - 3 && x <= hi + 3;
    }

    /** 根の柱(広間 1)。格子ごとに 1 本、扉から扉への筋は空ける。 */
    static boolean pillar(int x, int z) {
        Room h = PLAN.room("hall1");
        if (Math.abs(z + 2550) <= 2 && x >= h.x() - 2) return false;
        if (Math.abs(x - h.x()) <= 2 && z >= -2552) return false;
        int g = 7, gx = Math.floorDiv(x, g), gz = Math.floorDiv(z, g);
        double px = gx * g + 3 + (Noise.rand01(gx, gz, SEED + 11) - 0.5) * 3, pz = gz * g + 3 + (Noise.rand01(gx, gz, SEED + 12) - 0.5) * 3;
        double rad = 1.2 + Noise.rand01(gx, gz, SEED + 13) * 0.7;
        return Noise.rand01(gx, gz, SEED + 14) < 0.8 && Math.hypot(x - px, z - pz) <= rad;
    }

    private static double segDist(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, t = Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / (dx * dx + dz * dz)));
        return Math.hypot(ax + t * dx - px, az + t * dz - pz);
    }

    /** 淵の半分の幅(両端はすぼまる)。 */
    private static double abyssHalf(int z) {
        double edge = Math.min(z - ABYSS_Z0, ABYSS_Z1 - z);
        return edge < 0 ? -1 : Math.min(1 + edge * 2.2, 8 + 2.5 * Noise.fbm(z / 6.0, 3.3, 2, SEED + 21));
    }

    /** アスレの足場({床からの高さ, 跳ねる茸なら 1})。足場でなければ null。 */
    @Nullable
    public static int[] parkourStep(int x, int z) {
        int a = z - ABYSS_Z0, l = x - PLAN.room("hall1").x();
        if (a < 0 || z > ABYSS_Z1) return null;
        if ((a <= PK_ENTRY_A || a >= PK_EXIT_A) && Math.abs(l) <= 1) return new int[] {0, 0};
        for (int[] st : PK_STEPS) if (a >= st[0] && a <= st[1] && l >= st[2] && l <= st[3]) return new int[] {st[4], st[5]};
        return null;
    }

    /** アスレの入口(北の端の橋の上)。 */
    public static net.minecraft.core.BlockPos parkourStart() {
        return new net.minecraft.core.BlockPos(PLAN.room("hall1").x(), FLOOR_Y + 1, ABYSS_Z0);
    }

    /** 跳ねる茸の傘の場所。 */
    public static List<net.minecraft.core.BlockPos> pads() {
        List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>();
        int hx = PLAN.room("hall1").x();
        for (int[] st : PK_STEPS)
            if (st[5] == 1) for (int a = st[0]; a <= st[1]; a++) for (int l = st[2]; l <= st[3]; l++) out.add(new net.minecraft.core.BlockPos(hx + l, FLOOR_Y + st[4], ABYSS_Z0 + a));
        return out;
    }

    /** 主の間の天井までの空き(丸天井)。 */
    private static int bossAir(double d) {
        Room b = PLAN.room("boss");
        return 9 + (int) Math.round((b.air() - 9) * Math.sqrt(Math.max(0, 1 - (d / b.hw()) * (d / b.hw()))));
    }

    /** 掘る列か(縦穴は別: shaft)。 */
    @Nullable
    public static Cell cell(int x, int z) {
        if (!under(x, z)) return null;
        Room hall1 = PLAN.room("hall1"), hall2 = PLAN.room("hall2"), boss = PLAN.room("boss"), reward = PLAN.room("reward"), entry = PLAN.room("entry");
        // 淵と根の橋
        int dxb = Math.abs(x - hall1.x());
        if (z >= ABYSS_Z0 && z <= ABYSS_Z1) {
            double half = abyssHalf(z);
            int[] st = parkourStep(x, z);
            if (st != null) return new Cell(st[1] == 1 ? Part.PK_PAD : Part.PK_LEDGE, ABYSS_AIR);
            if (dxb <= Math.max(half, 1)) return new Cell(Part.VOID, ABYSS_AIR);
        }
        for (Corridor c : PLAN.corridors()) if (inCorridor(c, x, z)) {
            // 通路が部屋へ伸びた分は、部屋の列として扱う(下で判定)
            if (c.contains(x, z)) return new Cell(Part.CORRIDOR, CORRIDOR_AIR);
        }
        double dBoss = Math.hypot(x - boss.x(), z - boss.z());
        if (dBoss <= boss.hw() + 0.9 * (Noise.fbm(x / 4.0, z / 4.0, 2, SEED + 2) - 0.5)) return new Cell(Part.BOSS, bossAir(dBoss));
        boolean forced = false;
        for (Corridor c : PLAN.corridors()) if (inCorridor(c, x, z)) forced = true;
        double d1 = roomDepth(hall1, x, z);
        if (d1 > 0 || forced && hall1.contains(x, z)) return pillar(x, z) && !forced ? new Cell(Part.PILLAR, hall1.air()) : new Cell(Part.HALL1, roomAir(hall1, x, z, d1));
        double d2 = roomDepth(hall2, x, z);
        if (d2 > 0 || forced && hall2.contains(x, z)) {
            double d = Math.hypot(x - hall2.x(), z - hall2.z());
            int air = roomAir(hall2, x, z, d2);
            if (d <= ISLAND_R) return new Cell(Part.LAND, air);
            if (causeway(x, z, hall2)) return new Cell(Part.CAUSEWAY, air);
            return new Cell(d <= LAKE_R ? Part.WATER : Part.LAND, air);
        }
        double de = roomDepth(entry, x, z);
        if (de > 0 || forced && entry.contains(x, z)) return new Cell(Part.ENTRY, roomAir(entry, x, z, de));
        double dr = roomDepth(reward, x, z);
        if (dr > 0 || forced && reward.contains(x, z)) return new Cell(Part.REWARD, roomAir(reward, x, z, dr));
        if (forced) return new Cell(Part.CORRIDOR, CORRIDOR_AIR);
        return null;
    }

    private static boolean causeway(int x, int z, Room hall2) {
        Corridor e = PLAN.corridor("to_boss");
        return segDist(x, z, hall2.x(), hall2.z(), hall2.x(), hall2.z() - hall2.hd()) <= 1.6
                || segDist(x, z, hall2.x(), hall2.z(), hall2.x() + hall2.hw(), e.z0()) <= 1.6;
    }

    /** 部屋の天井までの空き(壁の近くは低い。雑音で波打つ)。 */
    private static int roomAir(Room r, int x, int z, double depth) {
        double k = Math.max(0, Math.min(1, depth / 4.0));
        return Math.max(4, (int) Math.round(r.air() - 3 * (1 - k) - 2 * (Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 3) - 0.5)));
    }

    // ---- 材

    private static BlockState rock(int x, int y, int z) {
        double v = Noise.fbm((x + y * 0.7) / 8.0, (z - y * 0.5) / 8.0, 2, SEED + 31);
        double vein = Math.abs(Noise.fbm(x / 5.0 + y / 4.0, z / 5.0, 2, SEED + 32) - 0.5);
        // 白い茸の糸: 前室の近くほど太い
        double near = Math.max(0, 1 - Math.hypot(x + 1322, z + 2550) / 22.0);
        if (vein < 0.012 + 0.07 * near) return vein < 0.01 * near ? CALCITE : STEM;
        if (v < 0.30) return TUFF;
        if (v < 0.40) return DEEP;
        if (v < 0.47) return ROOTED;
        if (v > 0.74) return MOSS;
        return STONE;
    }

    private static BlockState floor(int x, int z) {
        double v = Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 41), q = Noise.rand01(x, z, SEED + 42);
        if (v < 0.36) return MOSS;
        if (v < 0.48) return q < 0.5 ? ROOTED : PACKED;
        if (v > 0.70) return q < 0.5 ? TUFF : DEEP;
        return q < 0.2 ? ROOTED : PACKED;
    }

    // ---- 描く

    /** 列 (x, z) に洞を描く(地形・村の上書き)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        if (!under(x, z)) return;
        surface(x, z, col);
        if (shaft(x, z, col)) return;
        Cell c = cell(x, z);
        if (c != null) {
            carve(c, x, z, col);
            return;
        }
        wall(x, z, col);
    }

    /** 光る茸(地底湖の岸): 格子ごとに 1 本。返す値 = 0 なし / 1 柄の列 / 2 傘の縁の列。高さは h[0]。 */
    private static int shroom(int x, int z, int[] h) {
        Room hall2 = PLAN.room("hall2");
        int g = 6;
        for (int gx = Math.floorDiv(x - 1, g); gx <= Math.floorDiv(x + 1, g); gx++) {
            for (int gz = Math.floorDiv(z - 1, g); gz <= Math.floorDiv(z + 1, g); gz++) {
                if (Noise.rand01(gx, gz, SEED + 51) > 0.7) continue;
                int sx = gx * g + 1 + (int) (Noise.rand01(gx, gz, SEED + 52) * 4), sz = gz * g + 1 + (int) (Noise.rand01(gx, gz, SEED + 53) * 4);
                if (Math.abs(x - sx) > 1 || Math.abs(z - sz) > 1) continue;
                double d = Math.hypot(sx - hall2.x(), sz - hall2.z());
                if (d < LAKE_R + 1.0 || roomDepth(hall2, sx, sz) < 1.6) continue;
                // 扉の前は空ける
                if (Math.hypot(sx - hall2.x(), sz - (hall2.z() - hall2.hd())) < 5 || Math.hypot(sx - (hall2.x() + hall2.hw()), sz + 2473) < 5) continue;
                h[0] = 2 + (int) (Noise.rand01(gx, gz, SEED + 54) * 3);
                return x == sx && z == sz ? 1 : 2;
            }
        }
        return 0;
    }

    private static void carve(Cell c, int x, int z, BlockState[] col) {
        int f = FLOOR_Y - WorldShape.MIN_Y, top = f + c.air();
        double q = Noise.rand01(x, z, SEED + 61);
        Room hall1 = PLAN.room("hall1"), hall2 = PLAN.room("hall2"), boss = PLAN.room("boss"), reward = PLAN.room("reward");
        col[f - 1] = rock(x, FLOOR_Y - 1, z);
        col[f] = floor(x, z);
        for (int y = f + 1; y <= top; y++) col[y] = AIR;
        col[top + 1] = rock(x, top + 1 + WorldShape.MIN_Y, z);
        col[top + 2] = rock(x, top + 2 + WorldShape.MIN_Y, z);
        switch (c.part()) {
            case PILLAR -> {
                for (int y = f; y <= top + 1; y++) col[y] = WOOD;
                return;
            }
            case BRIDGE, RAIL, VOID, PK_LEDGE, PK_PAD -> {
                int bottom = ABYSS_BOTTOM - WorldShape.MIN_Y;
                for (int y = bottom + 1; y <= top; y++) col[y] = AIR;
                // 淵の底: 暗い岩に、遠い願いの光がまばらに灯る
                col[bottom] = q < 0.035 ? WISH : DEEP;
                col[bottom - 1] = DEEP;
                if (c.part() == Part.PK_PAD) {
                    // 跳ねる茸: 淵の底から伸びる柄と、赤い傘(下に光る芯)
                    int t = f + parkourStep(x, z)[0];
                    for (int y = bottom + 1; y < t - 1; y++) col[y] = STEM;
                    col[t - 1] = SHROOMLIGHT;
                    col[t] = RED_CAP;
                    return;
                }
                if (c.part() == Part.PK_LEDGE) {
                    // 根の段(入口と出口は木の橋の幅)。段の下に垂れる根
                    int dy = parkourStep(x, z)[0], t = f + dy;
                    int a = z - ABYSS_Z0;
                    if (a <= PK_ENTRY_A || a >= PK_EXIT_A) {
                        col[t] = WOOD;
                        col[t - 1] = WOOD;
                    } else {
                        col[t] = q < 0.4 ? MUDDY : ROOTED;
                        col[t - 1] = ROOTS;
                        col[t - 2] = HANGING_ROOTS;
                    }
                    return;
                }
                if (c.part() == Part.BRIDGE) {
                    col[f] = Math.abs(x - hall1.x()) == 0 ? WOOD : q < 0.3 ? MUDDY : WOOD;
                    col[f - 1] = WOOD;
                    if (Math.floorMod(z, 6) == 0 && x == hall1.x() && !sealColumn(x, z)) col[top] = LANTERN_HANG;
                } else if (c.part() == Part.RAIL) {
                    // 橋の縁: 根の手すり(見える)と、その上の見えない壁(落ちない)
                    col[f] = ROOTS;
                    if (q < 0.5) col[f + 1] = ROOTS;
                    for (int y = f + 1; y <= f + CORRIDOR_AIR + 1; y++) if (col[y].isAir()) col[y] = BARRIER;
                } else if (q < 0.10) {
                    // 淵の天井から垂れる根
                    int len = 1 + (int) (Noise.rand01(x, z, SEED + 62) * 5);
                    for (int y = top; y > top - len; y--) col[y] = y == top - len + 1 ? HANGING_ROOTS : ROOTS;
                }
                return;
            }
            case CORRIDOR -> {
                if (sealColumn(x, z)) return;                       // 封印の所は何も置かない
                if (Math.floorMod(x + z, 5) == 0 && onAxis(x, z)) col[top] = LANTERN_HANG;
                else if (q < 0.12) col[top] = HANGING_ROOTS;
                return;
            }
            case WATER -> {
                col[f] = WATER;
                col[f - 1] = WATER;
                col[f - 2] = q < 0.10 ? SEA_LANTERN : q < 0.5 ? CLAY : TUFF;
                col[f - 3] = DEEP;
            }
            case CAUSEWAY -> col[f] = q < 0.4 ? WOOD : MUDDY;
            case LAND -> {
                int[] h = new int[1];
                int s = shroom(x, z, h);
                if (s == 1) {
                    for (int y = f + 1; y <= f + h[0]; y++) col[y] = STEM;
                    col[f + h[0]] = SEA_LANTERN;                    // 傘の裏の光
                    col[f + h[0] + 1] = CAP;
                    col[f + h[0] + 2] = CAP;
                } else if (s == 2 && f + h[0] + 1 < top) {
                    col[f + h[0] + 1] = CAP;
                } else if (q < 0.05 && Math.hypot(x - hall2.x(), z - hall2.z()) > ISLAND_R) {
                    col[f + 1] = CARPET;
                }
            }
            case ENTRY -> {
                if (q < 0.18) col[f] = q < 0.06 ? CALCITE : STEM;
                if (q > 0.80) col[top] = COBWEB;                    // 天井の白い糸(頭の届かない高さ)
            }
            case HALL1 -> {
                if (q < 0.06) col[top] = HANGING_ROOTS;
            }
            case BOSS -> {
                double d = Math.hypot(x - boss.x(), z - boss.z()), ang = Math.toDegrees(Math.atan2(z - boss.z(), x - boss.x()));
                double spoke = Math.abs(Math.floorMod((int) Math.round(ang * 100), 4500) - 2250) / 100.0;      // 45 度ごとの筋からの角度(22.5 で筋の上)
                boolean onSpoke = d >= 5 && d <= 19 && (22.5 - spoke) * Math.PI / 180 * d < 0.75;
                if (onSpoke || Math.abs(d - 12.5) < 0.6) col[f] = MUDDY;
                if (d < 2.6) col[f] = MOSS;
                if (x == boss.x() && z == boss.z()) col[f] = WISH;
                // 床の願いの灯(筋と筋の間に 8 つ)
                for (int i = 0; i < 8; i++) {
                    double a = Math.toRadians(22.5 + 45 * i);
                    if (x == boss.x() + (int) Math.round(Math.cos(a) * 12.5) && z == boss.z() + (int) Math.round(Math.sin(a) * 12.5)) col[f] = WISH;
                }
                // 天井の真ん中から垂れる根の塊と、先の願いの光
                if (d <= 3.4) {
                    int len = (int) Math.round(6 - d * 1.5);
                    for (int y = top; y > top - len; y--) col[y] = WOOD;
                    if (d < 1.2) col[top - len] = WISH;
                    else if (q < 0.5) col[top - len] = HANGING_ROOTS;
                } else if (q < 0.04) {
                    col[top] = HANGING_ROOTS;
                }
                return;
            }
            case REWARD -> {
                int dx = x - reward.x(), dz = z - reward.z();
                double d = Math.hypot(dx, dz);
                if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) col[f] = WISH;                       // 報酬の床(3×3)
                else if (d > 2.2 && d <= 3.6 && dx != 0 && dz != 0) {
                    col[f] = WATER;                                                             // 水盤の水(十字の渡りは残す)
                    col[f - 1] = CALCITE;
                } else if (d <= 4.6) col[f] = CALCITE;
                if (d <= CHIMNEY_R) {
                    // 泉の方へ伸びる縦の穴
                    int ct = CHIMNEY_TOP - WorldShape.MIN_Y;
                    for (int y = f + 1; y <= ct; y++) col[y] = AIR;
                    col[ct + 1] = d < 1 ? WISH : rock(x, CHIMNEY_TOP + 1, z);
                    if (d >= 1) col[ct] = HANGING_ROOTS;
                } else if (q < 0.08) col[top] = HANGING_ROOTS;
                return;
            }
            default -> { }
        }
        // 部屋の天井の灯り(まばら)
        if (c.part() != Part.WATER && Noise.rand01(Math.floorDiv(x, 5), Math.floorDiv(z, 5), SEED + 63) < 0.45
                && Math.floorMod(x, 5) == 2 && Math.floorMod(z, 5) == 2 && col[top].isAir()) col[top] = LANTERN_HANG;
    }

    /** 封印の列か(通路の真ん中の、幅 3 の 1 列。DungeonRun.sealBlocks と同じ所)。 */
    private static boolean sealColumn(int x, int z) {
        for (Corridor c : PLAN.corridors()) {
            int[] m = c.middle();
            if (c.x0() == c.x1() ? z == m[1] && Math.abs(x - m[0]) <= 1 : x == m[0] && Math.abs(z - m[1]) <= 1) return true;
        }
        return false;
    }

    /** 通路の中心線の上か(灯りを吊るす列)。 */
    private static boolean onAxis(int x, int z) {
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z) && (c.x0() == c.x1() ? x == c.x0() : z == c.z0())) return true;
        return false;
    }

    /** 洞に接する列は、岩の壁に替える(掘った所から見える面)。主の間の壁には願いの灯を埋める。 */
    private static void wall(int x, int z, BlockState[] col) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Cell n = cell(x + dx, z + dz);
                if (n == null) continue;
                boolean deep = n.part() == Part.BRIDGE || n.part() == Part.RAIL || n.part() == Part.VOID;
                lo = Math.min(lo, deep ? ABYSS_BOTTOM - 1 : FLOOR_Y - 3);
                int t = FLOOR_Y + n.air() + 2;
                if (n.part() == Part.REWARD && Math.hypot(x + dx - PLAN.room("reward").x(), z + dz - PLAN.room("reward").z()) <= CHIMNEY_R) t = CHIMNEY_TOP + 2;
                hi = Math.max(hi, t);
            }
        }
        double ds = shaftDist(x, z);
        if (ds <= SHAFT_R + 2.5) {
            lo = Math.min(lo, FLOOR_Y - 2);
            hi = Math.max(hi, shaftTop(ds) + 2);
        }
        if (lo == Integer.MAX_VALUE) return;
        int ground = WorldShape.height(x, z);
        for (int y = lo; y <= Math.min(hi, ground - 3); y++) col[y - WorldShape.MIN_Y] = rock(x, y, z);
        Room boss = PLAN.room("boss");
        double d = Math.hypot(x - boss.x(), z - boss.z());
        if (d > boss.hw() && d < boss.hw() + 2.5) {
            double ang = Math.toDegrees(Math.atan2(z - boss.z(), x - boss.x()));
            if (Math.abs(Math.floorMod((int) Math.round(ang), 30) - 15) >= 14) col[FLOOR_Y + 3 - WorldShape.MIN_Y] = WISH;
        }
    }

    // ---- 縦穴(螺旋の坂)

    /** 縦穴の天井の高さ(最後の空気の y)。 */
    private static int shaftTop(double d) {
        return (int) Math.round(83 - d * d / 32.0);
    }

    /** 坂の足の高さ: 入口(南)から回った角度 psi(0〜2π)と周 k。 */
    public static double rampFeet(double psi, int k) {
        return MOUTH_Y + 1 - (psi / (2 * Math.PI) + k) * PITCH;
    }

    /** 列の、入口(南)から東回りの角度(0〜2π)。 */
    public static double psi(int x, int z) {
        double a = Math.atan2(x - SHAFT_X, z - SHAFT_Z);
        return a < 0 ? a + 2 * Math.PI : a;
    }

    private static boolean shaft(int x, int z, BlockState[] col) {
        double d = shaftDist(x, z);
        if (d > SHAFT_R + 0.4) return false;
        int f = FLOOR_Y - WorldShape.MIN_Y, top = shaftTop(d) - WorldShape.MIN_Y;
        double q = Noise.rand01(x, z, SEED + 71);
        col[f - 1] = rock(x, FLOOR_Y - 1, z);
        col[f] = floor(x, z);
        for (int y = f + 1; y <= top; y++) col[y] = AIR;
        col[top + 1] = rock(x, top + 1 + WorldShape.MIN_Y, z);
        if (d <= TAPROOT_R) {
            // 主根: 床から天井の上まで
            for (int y = f; y <= top + 3; y++) col[y] = WOOD;
            return true;
        }
        if (d <= TAPROOT_R + 1.2 && q < 0.5) {
            // 主根の裾
            col[f + 1] = ROOTS;
            return true;
        }
        if (d <= RAMP_IN) {
            if (q < 0.06) col[top] = HANGING_ROOTS;
            return true;
        }
        double psi = psi(x, z);
        boolean rail = d <= RAIL_OUT;
        // 入口の踊り場: 坂の始まりの手前(西隣)も入口の高さの床にする
        for (int k = psi > 2 * Math.PI - LANDING ? -1 : 0; k < 4; k++) {
            double feet = k < 0 ? MOUTH_Y + 1 : rampFeet(psi, k);
            if (feet < FLOOR_Y + 1.25) break;
            int half = (int) Math.round(feet * 2);                    // 足の高さ × 2
            int full = Math.floorDiv(half, 2) - 1 - WorldShape.MIN_Y;  // 上の面が足の高さ(半端は切り捨て)になる満ブロック
            if (full + 2 > top) continue;
            if (rail) {
                // 内側の縁: 満ブロックにして、根の手すりを載せる
                int y = half % 2 == 0 ? full : full + 1;
                col[y] = WOOD;
                col[y - 1] = MUDDY;
                col[y + 1] = ROOTS;
                if (Noise.rand01(x * 3 + k, z, SEED + 72) < 0.10) col[y + 2] = LANTERN;
            } else {
                col[full] = q < 0.35 ? MUDDY : q < 0.6 ? PACKED : WOOD;
                col[full - 1] = MUDDY;
                if (half % 2 != 0) col[full + 1] = SLAB;
            }
        }
        return true;
    }

    // ---- 地上(崖と裂け目)

    /** 入口の前の斜面の床の高さ(ブロックの y)。裂け目の床から、南の端で元の地面へつなぐ。 */
    private static int approachY(int z) {
        int south = WorldShape.height(SHAFT_X, APPROACH_Z);
        double t = (double) (z - FACE_Z) / (APPROACH_Z - FACE_Z);
        return (int) Math.round(MOUTH_Y + (south - MOUTH_Y) * t);
    }

    private static void surface(int x, int z, BlockState[] col) {
        int dx = x - SHAFT_X;
        if (Math.abs(dx) > CRAG_RX + 2 || z > APPROACH_Z || z < CRAG_Z - CRAG_RZ - 2) return;
        int h = WorldShape.height(x, z), hi = h - WorldShape.MIN_Y;
        double q = Noise.rand01(x, z, SEED + 81);
        // 崖: 岩の塊を盛る(南の面は切り立つ)
        double e = (double) dx * dx / (CRAG_RX * CRAG_RX) + (double) (z - CRAG_Z) * (z - CRAG_Z) / (CRAG_RZ * CRAG_RZ);
        if (z <= FACE_Z && e < 1) {
            int target = (int) Math.round(CRAG_TOP + 5 * (Noise.fbm(x / 7.0, z / 7.0, 2, SEED + 82) - 0.5) - 5 * e * e * e);
            if (target > h) {
                col[hi] = STONE;
                for (int y = h + 1; y <= target; y++) {
                    double v = Noise.rand01(x * 7 + y, z, SEED + 83);
                    col[y - WorldShape.MIN_Y] = v < 0.5 ? STONE : v < 0.7 ? ANDESITE : v < 0.85 ? TUFF : MOSSY_COBBLE;
                }
                col[target - WorldShape.MIN_Y] = q < 0.55 ? MOSS : q < 0.8 ? STONE : MOSSY_COBBLE;
                if (q < 0.2 && target + 1 - WorldShape.MIN_Y < col.length) col[target + 1 - WorldShape.MIN_Y] = CARPET;
                h = target;
            }
        }
        // 崖の面を這う太い根(裂け目の両脇)と、口の上の根の梁
        if (z == FACE_Z + 1) {
            for (int y = WorldShape.height(x, z) + 1; y <= CRAG_TOP - 2; y++) {
                int left = -3 - (int) Math.round(Math.sin(y * 0.55)), right = 3 + (int) Math.round(Math.sin(y * 0.45 + 1.0));
                if (dx == left || dx == right) col[y - WorldShape.MIN_Y] = WOOD;
            }
            if (Math.abs(dx) <= 2) col[MOUTH_Y + MOUTH_AIR + 1 - WorldShape.MIN_Y] = WOOD;
            if (dx == 0) col[MOUTH_Y + MOUTH_AIR - WorldShape.MIN_Y] = LANTERN_HANG;
        }
        if (Math.abs(dx) > 1) return;
        int m = MOUTH_Y - WorldShape.MIN_Y;
        if (z <= FACE_Z && z >= SHAFT_Z + SHAFT_R) {
            // 裂け目の通路: 入口の近くは空まで開く(真ん中の 1 列だけ細く裂ける)
            col[m - 1] = STONE;
            col[m] = q < 0.4 ? ROOTED : PACKED;
            boolean open = z > FACE_Z - OPEN_DEPTH;
            int upTo = open && dx == 0 ? col.length - 1 : m + MOUTH_AIR;
            for (int y = m + 1; y <= upTo; y++) col[y] = AIR;
            if (!open && dx == 0 && Math.floorMod(z, 5) == 0) col[m + MOUTH_AIR] = LANTERN_HANG;
        } else if (z > FACE_Z) {
            // 口の前の斜面: 元の地面へなだらかにつなぐ
            int fy = approachY(z) - WorldShape.MIN_Y;
            for (int y = Math.min(hi, fy); y <= fy; y++) col[y] = y == fy ? (q < 0.5 ? COARSE : PACKED) : STONE;
            for (int y = fy + 1; y <= Math.max(hi, fy) + 4 && y < col.length; y++) col[y] = AIR;
            if (hi == fy) col[hi] = q < 0.5 ? COARSE : PACKED;
        }
    }
}
