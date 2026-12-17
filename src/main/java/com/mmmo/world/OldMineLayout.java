package com.mmmo.world;

import com.mmmo.world.DungeonLayout.Corridor;
import com.mmmo.world.DungeonLayout.Kind;
import com.mmmo.world.DungeonLayout.Plan;
import com.mmmo.world.DungeonLayout.Room;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.jetbrains.annotations.Nullable;

/**
 * グラシエ山脈のダンジョン「坑の町の奥の廃坑」(P4。グラシエの 2 つ目。純関数。依頼者の決定 2026-11-14: 場所 = 坑の町の奥の廃坑、主 = 掘り起こされた古い獣)。
 * 硬貨の買い手が封印を割る道具を探して、坑の町ベルグホルムの真ん中の坑口の奥を掘り進めさせた古い坑道。
 * 真ん中の坑口(4 段目)の奥の鉱石の壁が抜けて、竪坑(螺旋の木の階段・真ん中に落ちた昇降籠と鎖)で深い所へ下りる。
 * 坑夫の詰所 → 分岐の間(木の支柱の林・トロッコの線路・鉱石の山)→ 凍った鉱脈の大空洞(青い氷の筋・氷柱・買い手の足場)→
 * 主の間(氷河の腹: 古い氷の丸天井、獣が閉じ込められていた割れた氷の殻)→ 宝の間(買い手の金庫)。
 * 部屋と通路の形は DungeonLayout の Room・Corridor(進行は DungeonRun、定義は rpg/dungeons/bergholm_mine.json)。町(BergholmLayout)の地面には触らない。
 */
public final class OldMineLayout {

    public static final String ID = "bergholm_mine";
    /** 床の高さ(床のブロックの y)、通路の空き。 */
    public static final int FLOOR_Y = 64, CORRIDOR_AIR = 4;
    /** この高さより下が「中」(竪坑を下り始めた所から。進行と帰還の判定)。 */
    public static final int INSIDE_Y = 114;
    /** 竪坑の中心と半径、坑口の床(ブロックの y。町の 4 段目の坑口と同じ)、1 周で下る高さ。 */
    public static final int SHAFT_X = BergholmLayout.CX, SHAFT_Z = -3256, MOUTH_Y = BergholmLayout.G + 3 * BergholmLayout.STEP, PITCH = 12;
    public static final double SHAFT_R = 6, RAMP_IN = 3.2, RAIL_OUT = 3.9;
    /** 入口の踊り場の広さ(坂の始まりの手前の角度、ラジアン)。 */
    public static final double LANDING = 0.45;
    /** 主の間の割れた氷の殻の半径。 */
    public static final double SHELL_R = 4.5;

    private static final int SEED = WorldShape.SEED + 2600;

    /**
     * アスレ(依頼者の指示 2026-11-28。グラシエの廃坑は落石): 凍った鉱脈の大空洞と主の間の間の、崩れた坑道の奈落。真ん中の x・z、半分の幅・長さ、奈落の深さ、天井までの空き。進むのは南。
     * 足場は木の支保の上の板(北の縁からの距離 a、横 l、床からの高さ dy、幅 w)。入口の段(a ≤ 1)と出口の段(a ≥ 13)は床の高さ。天井の割れ目から時々岩が落ちる(DungeonParkour.Gimmick.ROCKS)。
     */
    public static final int PK_X = 428, PK_Z = -3208, PK_HW = 5, PK_HD = 7, PK_PIT = 7, PK_AIR = 9;
    public static final int[][] PK_STEPS = {{3, 0, 0, 2}, {5, -2, 1, 1}, {7, -1, 1, 2}, {9, 1, 2, 1}, {11, 0, 1, 2}};
    public static final int PK_ENTRY_A = 1, PK_EXIT_A = 13;

    public static final Plan PLAN = new Plan(List.of(
            new Room("entry", Kind.ENTRY, 340, -3232, 7, 5, 6),
            new Room("hall1", Kind.HALL, 386, -3232, 12, 10, 9),
            new Room("hall2", Kind.HALL, 440, -3232, 15, 13, 12),
            new Room("parkour", Kind.PARKOUR, PK_X, PK_Z, PK_HW, PK_HD, PK_AIR),
            new Room("boss", Kind.BOSS, 415, -3180, 20, 20, 18),
            new Room("reward", Kind.REWARD, 452, -3180, 4, 4, 6)),
            List.of(
            new Corridor("shaft_link", 340, -3249, 340, -3238),
            new Corridor("to_hall1", 348, -3232, 373, -3232),
            new Corridor("to_hall2", 399, -3232, 424, -3232),
            new Corridor("to_boss", 428, -3218, 428, PK_Z - PK_HD - 1),
            new Corridor("to_arena", 428, PK_Z + PK_HD + 1, 428, -3196),
            new Corridor("to_reward", 436, -3180, 447, -3180)));

    /** 範囲(この外は何も描かない)。 */
    public static final int X0 = 330, X1 = 461, Z0 = -3264, Z1 = -3157;

    private static BlockState log(Block b, Direction.Axis a) {
        return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, a);
    }

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), TUFF = Blocks.TUFF.defaultBlockState(),
            DEEP = Blocks.COBBLED_DEEPSLATE.defaultBlockState(), DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState(), ANDESITE = Blocks.ANDESITE.defaultBlockState(),
            GRAVEL = Blocks.GRAVEL.defaultBlockState(), PACKED = Blocks.PACKED_ICE.defaultBlockState(), BLUE = Blocks.BLUE_ICE.defaultBlockState(),
            SNOW = Blocks.SNOW_BLOCK.defaultBlockState(), PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState(),
            SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), FENCE = Blocks.SPRUCE_FENCE.defaultBlockState(),
            POST = log(Blocks.DARK_OAK_LOG, Direction.Axis.Y), BEAM_X = log(Blocks.DARK_OAK_LOG, Direction.Axis.X), BEAM_Z = log(Blocks.DARK_OAK_LOG, Direction.Axis.Z),
            RAIL_NS = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.NORTH_SOUTH),
            RAIL_EW = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST),
            LANTERN = Blocks.LANTERN.defaultBlockState(), LANTERN_HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            CHAIN = Blocks.CHAIN.defaultBlockState(), BARS = Blocks.IRON_BARS.defaultBlockState(), BARREL = Blocks.BARREL.defaultBlockState(),
            COAL = Blocks.COAL_ORE.defaultBlockState(), IRON = Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), RAW_IRON = Blocks.RAW_IRON_BLOCK.defaultBlockState(),
            SCAFFOLD = Blocks.SCAFFOLDING.defaultBlockState(), GOLD = Blocks.GOLD_BLOCK.defaultBlockState(), IRON_BLOCK = Blocks.IRON_BLOCK.defaultBlockState(),
            CHEST_WOOD = Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState(), TABLE = Blocks.CRAFTING_TABLE.defaultBlockState(),
            COBWEB = Blocks.COBWEB.defaultBlockState(), SEA_LANTERN = Blocks.SEA_LANTERN.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.TUFF, Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE, Blocks.ANDESITE, Blocks.GRAVEL,
            Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SNOW_BLOCK, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_FENCE, Blocks.DARK_OAK_LOG, Blocks.RAIL,
            Blocks.LANTERN, Blocks.CHAIN, Blocks.IRON_BARS, Blocks.BARREL, Blocks.COAL_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.RAW_IRON_BLOCK, Blocks.SCAFFOLDING,
            Blocks.GOLD_BLOCK, Blocks.IRON_BLOCK, Blocks.STRIPPED_SPRUCE_WOOD, Blocks.CRAFTING_TABLE, Blocks.COBWEB, Blocks.SEA_LANTERN);

    /** 列の部分。 */
    public enum Part { ENTRY, HALL1, PILLAR, HALL2, BOSS, REWARD, CORRIDOR, PARKOUR }

    /** 掘る列: 部分・空き(床の上の空気の数)。 */
    public record Cell(Part part, int air) {}

    private OldMineLayout() {}

    public static boolean under(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1;
    }

    // ---- 形

    private static double shaftDist(int x, int z) {
        return Math.hypot(x - SHAFT_X, z - SHAFT_Z);
    }

    /** 角の丸い四角の中か(縁は雑音で出入り)。返す値 = 壁からの深さ(負 = 外)。 */
    private static double roomDepth(Room r, int x, int z) {
        double corner = 3, qx = Math.abs(x - r.x()) - (r.hw() - corner), qz = Math.abs(z - r.z()) - (r.hd() - corner);
        double sd = Math.hypot(Math.max(qx, 0), Math.max(qz, 0)) + Math.min(Math.max(qx, qz), 0) - corner;
        return -sd - 1.2 * Noise.fbm(x / 5.0, z / 5.0, 2, SEED + 1);
    }

    /** 通路の中か(幅 3。両端は部屋の中へ 3 伸ばして、雑音の縁で塞がらないようにする)。 */
    private static boolean inCorridor(Corridor c, int x, int z) {
        boolean alongZ = c.x0() == c.x1();
        int lo = alongZ ? Math.min(c.z0(), c.z1()) : Math.min(c.x0(), c.x1()), hi = alongZ ? Math.max(c.z0(), c.z1()) : Math.max(c.x0(), c.x1());
        return alongZ ? Math.abs(x - c.x0()) <= 1 && z >= lo - 3 && z <= hi + 3 : Math.abs(z - c.z0()) <= 1 && x >= lo - 3 && x <= hi + 3;
    }

    /** 分岐の間の支柱(4 ごとの格子。線路の十字と扉の筋は空ける)。 */
    static boolean pillar(int x, int z) {
        Room h = PLAN.room("hall1");
        if (Math.abs(z - h.z()) <= 2 || Math.abs(x - h.x()) <= 2) return false;
        return Math.floorMod(x - h.x(), 5) == 0 && Math.floorMod(z - h.z(), 5) == 0;
    }

    /** 主の間の天井までの空き(丸天井)。 */
    private static int bossAir(double d) {
        Room b = PLAN.room("boss");
        return 9 + (int) Math.round((b.air() - 9) * Math.sqrt(Math.max(0, 1 - (d / b.hw()) * (d / b.hw()))));
    }

    /** 掘る列か(竪坑は別: shaft)。 */
    @Nullable
    public static Cell cell(int x, int z) {
        if (!under(x, z)) return null;
        Room hall1 = PLAN.room("hall1"), hall2 = PLAN.room("hall2"), boss = PLAN.room("boss"), reward = PLAN.room("reward"), entry = PLAN.room("entry");
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return new Cell(Part.CORRIDOR, CORRIDOR_AIR);
        if (Math.abs(x - PK_X) <= PK_HW && Math.abs(z - PK_Z) <= PK_HD) return new Cell(Part.PARKOUR, PK_AIR);
        double dBoss = Math.hypot(x - boss.x(), z - boss.z());
        if (dBoss <= boss.hw() + 0.9 * (Noise.fbm(x / 4.0, z / 4.0, 2, SEED + 2) - 0.5)) return new Cell(Part.BOSS, bossAir(dBoss));
        boolean forced = false;
        for (Corridor c : PLAN.corridors()) if (inCorridor(c, x, z)) forced = true;
        double d1 = roomDepth(hall1, x, z);
        if (d1 > 0 || forced && hall1.contains(x, z)) return pillar(x, z) && !forced ? new Cell(Part.PILLAR, hall1.air()) : new Cell(Part.HALL1, roomAir(hall1, x, z, d1));
        double d2 = roomDepth(hall2, x, z);
        if (d2 > 0 || forced && hall2.contains(x, z)) return new Cell(Part.HALL2, roomAir(hall2, x, z, d2));
        double de = roomDepth(entry, x, z);
        if (de > 0 || forced && entry.contains(x, z)) return new Cell(Part.ENTRY, roomAir(entry, x, z, de));
        double dr = roomDepth(reward, x, z);
        if (dr > 0 || forced && reward.contains(x, z)) return new Cell(Part.REWARD, roomAir(reward, x, z, dr));
        if (forced) return new Cell(Part.CORRIDOR, CORRIDOR_AIR);
        return null;
    }

    /** 部屋の天井までの空き(壁の近くは低い。雑音で波打つ)。 */
    private static int roomAir(Room r, int x, int z, double depth) {
        double k = Math.max(0, Math.min(1, depth / 4.0));
        return Math.max(4, (int) Math.round(r.air() - 3 * (1 - k) - 2 * (Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 3) - 0.5)));
    }

    // ---- 材

    /** 岩。大空洞と主の間に近いほど古い氷(固めた氷・青い氷の筋)が混ざる。 */
    private static BlockState rock(int x, int y, int z) {
        double v = Noise.fbm((x + y * 0.7) / 8.0, (z - y * 0.5) / 8.0, 2, SEED + 31);
        double vein = Math.abs(Noise.fbm(x / 6.0 + y / 4.0, z / 6.0, 2, SEED + 32) - 0.5);
        Room hall2 = PLAN.room("hall2"), boss = PLAN.room("boss");
        double ice = Math.max(Math.max(0, 1 - Math.hypot(x - hall2.x(), z - hall2.z()) / 26.0), Math.max(0, 1 - Math.hypot(x - boss.x(), z - boss.z()) / 30.0));
        if (vein < 0.015 + 0.06 * ice) return vein < 0.012 * ice ? BLUE : PACKED;
        if (ice > 0.25 && v > 0.62) return PACKED;
        if (vein > 0.47 && Noise.rand01(x * 3 + y, z, SEED + 33) < 0.25) return Noise.rand01(x, y * 7 + z, SEED + 34) < 0.5 ? COAL : IRON;
        if (v < 0.30) return TUFF;
        if (v < 0.42) return DEEPSLATE;
        if (v > 0.72) return ANDESITE;
        return STONE;
    }

    private static BlockState floor(int x, int z) {
        double v = Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 41), q = Noise.rand01(x, z, SEED + 42);
        if (v < 0.36) return GRAVEL;
        if (v > 0.70) return q < 0.5 ? TUFF : DEEP;
        return q < 0.3 ? DEEP : STONE;
    }

    // ---- 描く

    /** 列 (x, z) に坑道を描く(地形・町の上書き)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        if (!under(x, z)) return;
        if (shaft(x, z, col)) return;
        Cell c = cell(x, z);
        if (c != null) {
            carve(c, x, z, col);
            return;
        }
        wall(x, z, col);
    }

    private static void carve(Cell c, int x, int z, BlockState[] col) {
        int f = FLOOR_Y - WorldShape.MIN_Y, top = f + c.air();
        double q = Noise.rand01(x, z, SEED + 61);
        Room hall1 = PLAN.room("hall1"), hall2 = PLAN.room("hall2"), boss = PLAN.room("boss"), reward = PLAN.room("reward"), entry = PLAN.room("entry");
        col[f - 1] = rock(x, FLOOR_Y - 1, z);
        col[f] = floor(x, z);
        for (int y = f + 1; y <= top; y++) col[y] = AIR;
        col[top + 1] = rock(x, top + 1 + WorldShape.MIN_Y, z);
        col[top + 2] = rock(x, top + 2 + WorldShape.MIN_Y, z);
        switch (c.part()) {
            case PARKOUR -> {
                parkour(x, z, col, f, top);
                return;
            }
            case PILLAR -> {
                // 木の支柱(上に板の梁)
                for (int y = f + 1; y <= top; y++) col[y] = POST;
                col[top] = PLANKS;
                return;
            }
            case CORRIDOR -> {
                if (sealColumn(x, z)) return;                       // 封印の所は何も置かない
                Corridor k = corridorAt(x, z);
                if (k == null) return;
                boolean alongZ = k.x0() == k.x1();
                int off = alongZ ? x - k.x0() : z - k.z0(), along = alongZ ? z : x;
                // 坑道の支保: 3 つごとに天井の梁、中心に線路
                if (Math.floorMod(along, 3) == 0) col[top] = alongZ ? BEAM_X : BEAM_Z;
                else if (off == 0 && Math.floorMod(along, 6) == 1) col[top] = LANTERN_HANG;
                if (off == 0 && !k.id().equals("shaft_link")) col[f + 1] = alongZ ? RAIL_NS : RAIL_EW;
                if (q < 0.03 && off != 0) col[top] = COBWEB;
                return;
            }
            case ENTRY -> {
                // 坑夫の詰所: 板の床、壁際に樽と作業台
                col[f] = q < 0.7 ? PLANKS : DEEP;
                double depth = roomDepth(entry, x, z);
                if (depth < 1.6 && Math.abs(x - entry.x()) > 2 && Math.abs(z - entry.z()) > 2) col[f + 1] = q < 0.25 ? BARREL : q < 0.32 ? TABLE : q < 0.4 ? CHEST_WOOD : AIR;
            }
            case HALL1 -> {
                // 分岐の間: 線路の十字、隅に鉱石の山
                if (z == hall1.z()) col[f + 1] = RAIL_EW;
                else if (x == hall1.x()) col[f + 1] = RAIL_NS;
                double depth = roomDepth(hall1, x, z);
                if (depth < 2.2 && Math.abs(z - hall1.z()) > 3 && Math.abs(x - hall1.x()) > 3 && q < 0.25) {
                    col[f + 1] = q < 0.1 ? RAW_IRON : COAL;
                    if (q < 0.05) col[f + 2] = COAL;
                }
            }
            case HALL2 -> {
                // 凍った鉱脈の大空洞: 床に固めた氷、天井から氷柱、北の壁沿いに買い手の足場
                double v = Noise.fbm(x / 5.0, z / 5.0, 2, SEED + 71);
                col[f] = v < 0.4 ? PACKED : v < 0.5 ? SNOW : floor(x, z);
                double depth = roomDepth(hall2, x, z);
                boolean door = Math.abs(z - hall2.z()) <= 2 || Math.abs(x - PLAN.corridor("to_boss").x0()) <= 2;
                if (!door && z < hall2.z() - hall2.hd() + 4 && depth > 0.5 && depth < 3.5 && Math.floorMod(x, 4) != 0) {
                    for (int y = f + 1; y <= Math.min(top - 1, f + 6); y++) col[y] = SCAFFOLD;
                    return;
                }
                if (!door && q < 0.07) {
                    int len = 1 + (int) (Noise.rand01(x, z, SEED + 72) * 4);
                    for (int y = top; y > top - len; y--) col[y] = y == top ? BLUE : PACKED;
                } else if (!door && depth > 3 && q > 0.985) {
                    for (int y = f + 1; y <= f + 2; y++) col[y] = BLUE;                  // 氷の筍
                }
            }
            case BOSS -> {
                double d = Math.hypot(x - boss.x(), z - boss.z()), ang = Math.atan2(z - boss.z(), x - boss.x());
                col[f] = d < 13 ? (Noise.fbm(x / 4.0, z / 4.0, 2, SEED + 81) < 0.55 ? PACKED : BLUE) : (q < 0.5 ? SNOW : PACKED);
                // 割れた氷の殻: 半分より少し大きく残り、裂け目は北(入ってくる側)へ開く。高さは不揃い
                double deg = Math.toDegrees(ang);
                boolean open = deg > -150 && deg < -30;
                if (Math.abs(d - SHELL_R) < 0.8 && !open) {
                    int h = 1 + (int) Math.round(3 * Noise.rand01(x, z, SEED + 82));
                    for (int y = f + 1; y <= f + h; y++) col[y] = y == f + h ? PACKED : BLUE;
                }
                // 丸天井から垂れる古い氷の牙
                if (d > 7 && q < 0.05) {
                    int len = 2 + (int) (Noise.rand01(x, z, SEED + 83) * 4);
                    for (int y = top; y > top - len; y--) col[y] = BLUE;
                }
                // 床の古い氷の灯(殻の外の輪に 6 つ)
                for (int i = 0; i < 6; i++) {
                    double a = Math.toRadians(30 + 60 * i);
                    if (x == boss.x() + (int) Math.round(Math.cos(a) * 11) && z == boss.z() + (int) Math.round(Math.sin(a) * 11)) col[f] = SEA_LANTERN;
                }
                return;
            }
            case REWARD -> {
                // 買い手の金庫: 真ん中の 3×3 が金の床、周りは鉄の板と樽
                int dx = x - reward.x(), dz = z - reward.z();
                if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) col[f] = GOLD;
                else {
                    col[f] = IRON_BLOCK;
                    if ((Math.abs(dx) >= 3 || Math.abs(dz) >= 3) && Math.abs(dz) != 0 && q < 0.4) col[f + 1] = BARREL;
                }
                if (dx == 0 && dz == 0) col[top] = LANTERN_HANG;
                return;
            }
            default -> { }
        }
        // 部屋の天井の灯り(まばら)
        if (Noise.rand01(Math.floorDiv(x, 5), Math.floorDiv(z, 5), SEED + 63) < 0.5 && Math.floorMod(x, 5) == 2 && Math.floorMod(z, 5) == 2 && col[top].isAir())
            col[top] = LANTERN_HANG;
    }

    // ---- アスレ

    /** アスレの北の縁からの距離。 */
    private static int pkA(int z) {
        return z - (PK_Z - PK_HD);
    }

    /** アスレの足場({床からの高さ, 足場の番号(入口と出口は -1)})。足場でなければ null。 */
    @Nullable
    public static int[] parkourStep(int x, int z) {
        int l = x - PK_X, a = pkA(z);
        if (Math.abs(l) > PK_HW || a < 0 || a > 2 * PK_HD) return null;
        if (a <= PK_ENTRY_A || a >= PK_EXIT_A) return new int[] {0, -1};
        for (int i = 0; i < PK_STEPS.length; i++) {
            int[] st = PK_STEPS[i];
            if (a == st[0] && l >= st[1] && l < st[1] + st[3]) return new int[] {st[2], i};
        }
        return null;
    }

    /** アスレの入口(北の段の真ん中)。 */
    public static net.minecraft.core.BlockPos parkourStart() {
        return new net.minecraft.core.BlockPos(PK_X, FLOOR_Y + 1, PK_Z - PK_HD);
    }

    /** 落石の的(足場ごとに 1 つ。足場の上面の西の端)。 */
    public static List<net.minecraft.core.BlockPos> rockTargets() {
        List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>();
        for (int[] st : PK_STEPS) out.add(new net.minecraft.core.BlockPos(PK_X + st[1], FLOOR_Y + st[2], PK_Z - PK_HD + st[0]));
        return out;
    }

    /** アスレの列: 奈落(底は砕けた岩と線路の残骸)、足場は支保の柱の上の板、入口と出口は線路の続く床。天井は割れ目。 */
    private static void parkour(int x, int z, BlockState[] col, int f, int top) {
        int bottom = f - PK_PIT;
        double q = Noise.rand01(x, z, SEED + 95);
        for (int y = bottom - 2; y < bottom; y++) col[y] = rock(x, y + WorldShape.MIN_Y, z);
        col[bottom] = q < 0.6 ? GRAVEL : q < 0.85 ? DEEP : PLANKS;
        for (int y = bottom + 1; y <= top; y++) col[y] = AIR;
        col[top + 1] = rock(x, top + 1 + WorldShape.MIN_Y, z);
        col[top + 2] = rock(x, top + 2 + WorldShape.MIN_Y, z);
        if (q > 0.93) col[bottom + 1] = q > 0.97 ? RAIL_NS : COBWEB;
        int[] st = parkourStep(x, z);
        int a = pkA(z);
        if (st != null) {
            int t = f + st[0];
            for (int y = bottom + 1; y < t; y++) col[y] = st[1] < 0 ? rock(x, y + WorldShape.MIN_Y, z) : POST;
            col[t] = st[1] < 0 ? floor(x, z) : PLANKS;
            if (st[1] < 0 && x == PK_X) col[t + 1] = RAIL_NS;
            if (st[1] < 0 && (a == 0 || a == 2 * PK_HD) && Math.abs(x - PK_X) == PK_HW - 1) col[t + 1] = LANTERN;
        }
        // 天井: 折れた梁と割れ目から垂れる鎖
        if (Math.floorMod(a, 4) == 2 && Math.abs(x - PK_X) <= 2) col[top] = BEAM_X;
        else if (Math.floorMod(a + x, 5) == 0 && Math.abs(x - PK_X) == 3) for (int y = top - 2; y <= top; y++) col[y] = CHAIN;
    }

    @Nullable
    private static Corridor corridorAt(int x, int z) {
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return c;
        return null;
    }

    /** 封印の列か(通路の真ん中の、幅 3 の 1 列。DungeonRun.sealBlocks と同じ所)。 */
    private static boolean sealColumn(int x, int z) {
        for (Corridor c : PLAN.corridors()) {
            int[] m = c.middle();
            if (c.x0() == c.x1() ? z == m[1] && Math.abs(x - m[0]) <= 1 : x == m[0] && Math.abs(z - m[1]) <= 1) return true;
        }
        return false;
    }

    /** 坑道に接する列は、岩の壁に替える(掘った所から見える面)。通路の壁には 3 つごとに支保の柱。 */
    private static void wall(int x, int z, BlockState[] col) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        boolean post = false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Cell n = cell(x + dx, z + dz);
                if (n == null) continue;
                lo = Math.min(lo, n.part() == Part.PARKOUR ? FLOOR_Y - PK_PIT - 2 : FLOOR_Y - 3);
                hi = Math.max(hi, FLOOR_Y + n.air() + 2);
                if (n.part() == Part.CORRIDOR && (dx == 0 || dz == 0)) {
                    Corridor k = corridorAt(x + dx, z + dz);
                    if (k != null && Math.floorMod(k.x0() == k.x1() ? z : x, 3) == 0 && (k.x0() == k.x1() ? dz == 0 : dx == 0)) post = true;
                }
            }
        }
        double ds = shaftDist(x, z);
        if (ds <= SHAFT_R + 2.5) {
            lo = Math.min(lo, FLOOR_Y - 2);
            hi = Math.max(hi, shaftTop(Math.min(ds, SHAFT_R)) + 2);
        }
        if (lo == Integer.MAX_VALUE) return;
        int ground = WorldShape.height(x, z);
        // 町の崖の列は坑口の床より下だけ(上は町の崖の岩。真ん中の坑口の空きを塞がない)
        if (BergholmLayout.covers(x, z)) hi = Math.min(hi, MOUTH_Y - 1);
        for (int y = lo; y <= Math.min(hi, ground - 3); y++) {
            BlockState r = rock(x, y, z);
            // 竪坑の壁: 6 段ごとに木の輪
            if (ds <= SHAFT_R + 1.6 && Math.floorMod(y - FLOOR_Y, 6) == 0) r = PLANKS;
            col[y - WorldShape.MIN_Y] = r;
        }
        if (post) for (int y = FLOOR_Y + 1; y <= FLOOR_Y + CORRIDOR_AIR; y++) col[y - WorldShape.MIN_Y] = POST;
    }

    // ---- 竪坑(螺旋の木の階段)

    /** 竪坑の天井の高さ(最後の空気の y)。 */
    private static int shaftTop(double d) {
        return (int) Math.round(MOUTH_Y + 8 - d * d / 14.0);
    }

    /** 階段の足の高さ: 坑口(北)から東回りの角度 psi(0〜2π)と周 k。 */
    public static double rampFeet(double psi, int k) {
        return MOUTH_Y + 1 - (psi / (2 * Math.PI) + k) * PITCH;
    }

    /** 列の、坑口(北)から東回りの角度(0〜2π)。 */
    public static double psi(int x, int z) {
        double a = Math.atan2(x - SHAFT_X, -(z - SHAFT_Z));
        return a < 0 ? a + 2 * Math.PI : a;
    }

    private static boolean shaft(int x, int z, BlockState[] col) {
        double d = shaftDist(x, z);
        if (d > SHAFT_R + 0.4) return false;
        int f = FLOOR_Y - WorldShape.MIN_Y, top = shaftTop(d) - WorldShape.MIN_Y;
        double q = Noise.rand01(x, z, SEED + 91);
        col[f - 1] = rock(x, FLOOR_Y - 1, z);
        col[f] = floor(x, z);
        for (int y = f + 1; y <= top; y++) col[y] = AIR;
        col[top + 1] = PLANKS;
        if (d <= RAMP_IN) {
            // 真ん中: 落ちた昇降籠(底で潰れた鉄の格子)と、天井の滑車から垂れる鎖
            if (d < 0.5) {
                for (int y = top; y >= f + 9; y--) col[y] = CHAIN;
                col[top + 1] = POST;
            } else if (d <= 1.6) {
                col[f] = PLANKS;
                boolean edge = d > 0.9;
                if (edge && q < 0.8) col[f + 1] = BARS;
                if (edge && q < 0.45) col[f + 2] = BARS;
            }
            return true;
        }
        double psi = psi(x, z);
        boolean rail = d <= RAIL_OUT;
        // 坑口の踊り場: 坂の始まりの手前(西隣)も坑口の高さの床にする
        for (int k = psi > 2 * Math.PI - LANDING ? -1 : 0; k < 6; k++) {
            double feet = k < 0 ? MOUTH_Y + 1 : rampFeet(psi, k);
            if (feet < FLOOR_Y + 1.25) break;
            int half = (int) Math.round(feet * 2);                    // 足の高さ × 2
            int full = Math.floorDiv(half, 2) - 1 - WorldShape.MIN_Y;  // 上の面が足の高さ(半端は切り捨て)になる満ブロック
            if (full + 2 > top) continue;
            if (rail) {
                // 内側の縁: 満ブロックに柵を載せる(真ん中の穴へ落ちない)
                int y = half % 2 == 0 ? full : full + 1;
                col[y] = PLANKS;
                col[y - 1] = POST;
                col[y + 1] = FENCE;
                if (Noise.rand01(x * 3 + k, z, SEED + 92) < 0.08) col[y + 2] = LANTERN;
            } else {
                col[full] = q < 0.7 ? PLANKS : DEEP;
                col[full - 1] = POST;
                if (half % 2 != 0) col[full + 1] = SLAB;
            }
        }
        return true;
    }
}
