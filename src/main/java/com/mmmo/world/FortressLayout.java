package com.mmmo.world;

import com.mmmo.world.DungeonLayout.Corridor;
import com.mmmo.world.DungeonLayout.Kind;
import com.mmmo.world.DungeonLayout.Plan;
import com.mmmo.world.DungeonLayout.Room;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * 氷の砦(グラシエ山脈のダンジョン 1 つ目・鍵の在りか。依頼者の決定 2026-11-14: 案 A「頂の城塞と地下の封印」、登攀路は「崖のつづら折りと吊り橋」)。純関数。
 * <ul>
 *   <li>北西の山塊の頂を台地(地面 G = 215。世界の上限 255 の下に塔と尖塔を収めるため、頂の 240 から下げた)にならし、城壁(石レンガと固めた氷・胸壁)・四隅の丸い塔(青い氷の円錐)・南の門楼・天守(四隅の小塔と青い氷の尖塔)・
 *       封印の塔を建てる。城壁と門楼の上は見えない壁(外から中へ入れない)。</li>
 *   <li>門の中の前庭(入口。壁で囲う)から、石段のトンネルで床 F = G − 14 へ下りる。地下(全部 F の高さ): 中庭(空へ抜けた竪穴。縁に見えない壁)→ 西の氷の回廊 →
 *       氷の大広間 → 主の間(青い氷の丸天井)→ 封印の間(報酬の金の床と鍵の台)。</li>
 *   <li>登攀路: 崖の僧院の一番上の棚の東から、崖を削ったつづら折りの石段(5 本・折り返しの踊り場)→ 吊り橋 1(裂け目)→ 氷河の道 → 吊り橋 2(門の前の裂け目)→ 門。</li>
 * </ul>
 * 座標は砦の中心からの (u, v)、北 = −v。登攀路は世界の座標。
 */
public final class FortressLayout {

    public static final String ID = "ice_fortress";
    public static final int CX = 705, CZ = -3730;
    /** 台地の地面、地下の床、通路の空き。 */
    public static final int G = 215, F = G - 14, CORRIDOR_AIR = 4, STAIR_AIR = 5;
    /** 台地の範囲(u, v)と裾。 */
    public static final int PU0 = -56, PU1 = 42, PV0 = -90, PV1 = 44, BLEND = 30;
    /** 城壁(外の縁の u, v)・厚さ・高さ、見えない壁のてっぺん(地面から)。 */
    public static final int WU0 = -48, WU1 = 30, WV0 = -80, WV1 = 36, WALL_T = 3, WALL_H = 12, CAP = 38;
    /** 門の通り(半幅・高さ)と門楼(u の範囲・v の範囲・高さ)。 */
    public static final int GATE_HALF = 2, GATE_H = 7, GH_U = 8, GH_V0 = 30, GH_V1 = 38, GH_H = 20;
    /** 前庭(半幅・v の範囲)と壁。石段は v 1〜13(床 = F + v)。 */
    public static final int YARD_HALF = 10, YARD_V0 = 14, YARD_V1 = 33, STAIR_V1 = 13;
    /** 天守と尖塔、封印の塔、四隅の塔。 */
    public static final int KU0 = -36, KU1 = -4, KV0 = -62, KV1 = -32, KEEP_H = 20, SPIRE_U = -20, SPIRE_V = -47, SPIRE_H = 26, SEAL_U = 6, SEAL_V = -70,
            SEAL_H = 20, TOWER_H = 24;
    /** 主の間の半径と丸天井。 */
    public static final int BOSS_R = 17, DOME_H = 12;
    /**
     * アスレ(依頼者の指示 2026-11-28。グラシエの氷の砦は滑る氷): 回廊と大広間の間の、凍った貯水槽。真ん中の v、半分の幅・長さ、穴の深さ、天井までの空き。進むのは北。
     * 足場は青い氷(よく滑る。南の縁からの距離 a の始まり・終わり、横 l、床からの高さ dy)。入口の段(a ≤ 1)と出口の段(a ≥ 13)は石の床。
     * 大広間を北へ 10 ずらした(2026-11-28。前は v −42。主の間への通路も v −42 → −46)。
     */
    public static final int PK_V = -30, PK_HW = 5, PK_HD = 7, PK_PIT = 6, PK_AIR = 8, HALL_V = -52;
    public static final int[][] PK_STEPS = {{3, 4, 0, 0}, {7, 7, 1, 0}, {10, 11, 0, 1}};
    public static final int PK_ENTRY_A = 1, PK_EXIT_A = 13;

    private static final int SEED = WorldShape.SEED + 3400;

    public static final Plan PLAN = new Plan(List.of(
            new Room("entry", Kind.ENTRY, CX, CZ + 23, YARD_HALF, 9, 12),
            new Room("court", Kind.HALL, CX, CZ - 14, 11, 11, 30),
            new Room("cloister", Kind.HALL, CX - 30, CZ - 14, 13, 7, 8),
            new Room("parkour", Kind.PARKOUR, CX - 30, CZ + PK_V, PK_HW, PK_HD, PK_AIR),
            new Room("great_hall", Kind.HALL, CX - 30, CZ + HALL_V, 13, 13, 13),
            new Room("boss", Kind.BOSS, CX + 6, CZ - 44, BOSS_R, BOSS_R, DOME_H),
            new Room("reward", Kind.REWARD, CX + 6, CZ - 70, 4, 4, 6)),
            List.of(
            new Corridor("to_court", CX, CZ, CX, CZ - 2),
            new Corridor("to_cloister", CX - 12, CZ - 14, CX - 16, CZ - 14),
            new Corridor("to_hall", CX - 30, CZ - 22, CX - 30, CZ + PK_V + PK_HD + 1),
            new Corridor("to_hall_b", CX - 30, CZ + PK_V - PK_HD - 1, CX - 30, CZ + HALL_V + 13 + 1),
            new Corridor("to_boss", CX - 16, CZ - 46, CX - 9, CZ - 46),
            new Corridor("to_reward", CX + 6, CZ - 62, CX + 6, CZ - 65)));

    // ---- 登攀路(世界の座標)

    /** 僧院の棚 4 からの出口(平ら、高さ 164)。 */
    public static final int[] EXIT = {700, -3636, 702, -3634, 164};
    /** つづら折りの段: x の範囲、本数、帯の真ん中の z(k 本目 = Z0 − 5k)、帯の半幅。 */
    public static final int RUN_X0 = 703, RUN_X1 = 716, RUNS = 4, RUN_Z0 = -3635, RUN_STEP = 5;
    /** 踊り場(x0, z0, x1, z1, 高さ)。東 = 偶数本の終わり、西 = 奇数本の終わり。 */
    public static final int[][] LANDINGS = {{717, -3641, 719, -3634, 179}, {700, -3646, 702, -3639, 194}, {717, -3651, 719, -3644, 209},
            {700, -3656, 702, -3649, G}};
    /** 踊り場 3 から北への道、吊り橋 1 と裂け目 1、氷河(道は西の 3 列と南の帯)、門の前の裂け目と吊り橋 2。 */
    public static final int[] NORTH = {700, -3666, 702, -3657}, BRIDGE1 = {699, -3679, 703, -3667}, GULLY1 = {692, -3678, 710, -3668, 180},
            GLACIER = {690, -3685, 725, -3680}, MOAT = {690, -3690, 722, -3686, 185}, BRIDGE2 = {703, -3691, 707, -3686};

    private FortressLayout() {}

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), BARRIER = of(Blocks.BARRIER), STONE = of(Blocks.STONE), SNOW = of(Blocks.SNOW_BLOCK),
            PACKED_ICE = of(Blocks.PACKED_ICE), BLUE_ICE = of(Blocks.BLUE_ICE), ICE = of(Blocks.ICE), BRICKS = of(Blocks.STONE_BRICKS),
            CRACKED = of(Blocks.CRACKED_STONE_BRICKS), CHISELED = of(Blocks.CHISELED_STONE_BRICKS), WALL = of(Blocks.STONE_BRICK_WALL),
            COBBLE = of(Blocks.COBBLESTONE), COBBLE_WALL = of(Blocks.COBBLESTONE_WALL), ANDESITE = of(Blocks.ANDESITE), P_ANDESITE = of(Blocks.POLISHED_ANDESITE),
            GRAVEL = of(Blocks.GRAVEL), TUFF = of(Blocks.TUFF), C_DEEP = of(Blocks.COBBLED_DEEPSLATE), DEEP_BRICKS = of(Blocks.DEEPSLATE_BRICKS),
            DEEP_TILES = of(Blocks.DEEPSLATE_TILES), CALCITE = of(Blocks.CALCITE), P_DIORITE = of(Blocks.POLISHED_DIORITE), SEA_LANTERN = of(Blocks.SEA_LANTERN),
            GOLD = of(Blocks.GOLD_BLOCK), ROD = of(Blocks.LIGHTNING_ROD), LANTERN = of(Blocks.LANTERN), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            CHAIN = of(Blocks.CHAIN), CHAIN_X = Blocks.CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            CHAIN_Z = Blocks.CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE),
            SPRUCE_SLAB_TOP = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP), IRON_BARS = of(Blocks.IRON_BARS),
            GLASS_LB = of(Blocks.LIGHT_BLUE_STAINED_GLASS), PANE_LB = of(Blocks.LIGHT_BLUE_STAINED_GLASS_PANE), BLUE_WOOL = of(Blocks.BLUE_WOOL),
            WHITE_WOOL = of(Blocks.WHITE_WOOL), LODESTONE = of(Blocks.LODESTONE);

    public static final List<Block> BLOCKS = List.of(Blocks.BARRIER, Blocks.STONE, Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.ICE,
            Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.COBBLESTONE, Blocks.COBBLESTONE_WALL,
            Blocks.ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.GRAVEL, Blocks.TUFF, Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES,
            Blocks.CALCITE, Blocks.POLISHED_DIORITE, Blocks.SEA_LANTERN, Blocks.GOLD_BLOCK, Blocks.LIGHTNING_ROD, Blocks.LANTERN, Blocks.CHAIN, Blocks.SPRUCE_FENCE,
            Blocks.SPRUCE_SLAB, Blocks.IRON_BARS, Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, Blocks.BLUE_WOOL, Blocks.WHITE_WOOL,
            Blocks.LODESTONE, Blocks.STONE_BRICK_STAIRS, Blocks.COBBLESTONE_STAIRS);

    private static BlockState stair(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    private static double rnd(int x, int z, int salt) {
        return Noise.rand01(x, z, SEED + salt);
    }

    private static BlockState rock(int x, int y, int z) {
        double q = Noise.rand01(x * 13 + y * 7, z * 5 - y, SEED + 9);
        return q < 0.5 ? STONE : q < 0.7 ? ANDESITE : q < 0.85 ? TUFF : q < 0.95 ? C_DEEP : COBBLE;
    }

    /** 砦の石(石レンガ・割れ・固めた氷)。 */
    private static BlockState masonry(int x, int y, int z) {
        double q = Noise.rand01(x * 7 + y * 3, z * 11 + y, SEED + 10);
        return q < 0.62 ? BRICKS : q < 0.8 ? CRACKED : q < 0.93 ? PACKED_ICE : DEEP_BRICKS;
    }

    private static void set(BlockState[] col, int y, BlockState s) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = s;
    }

    private static BlockState get(BlockState[] col, int y) {
        int i = y - WorldShape.MIN_Y;
        return i >= 0 && i < col.length ? col[i] : AIR;
    }

    private static int topOf(BlockState[] col) {
        for (int i = col.length - 1; i > 0; i--) if (!col[i].isAir() && !col[i].is(Blocks.WATER)) return i + WorldShape.MIN_Y;
        return WorldShape.MIN_Y;
    }

    // ---- 範囲

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u >= WU0 - 6 && u <= WU1 + 6 && v >= WV0 - 6 && v <= GH_V1 + 1 || routeCovers(x, z);
    }

    /** 木を生やさない所。 */
    public static boolean clearOfTrees(double x, double z) {
        double u = x - CX, v = z - CZ;
        return u >= PU0 - 4 && u <= PU1 + 4 && v >= PV0 - 4 && v <= PV1 + 4 || x >= 688 && x <= 732 && z >= -3692 && z <= -3630;
    }

    /** 整地: 頂の台地(G)。裾はなめらかに元の地面へ。 */
    @Nullable
    public static double[] flatten(double x, double z) {
        double u = x - CX, v = z - CZ;
        double ou = Math.max(0, Math.max(PU0 - u, u - PU1)), ov = Math.max(0, Math.max(PV0 - v, v - PV1));
        double d = Math.hypot(ou, ov);
        if (d > BLEND) return null;
        if (d <= 0) return new double[] {1, G, 0};
        double t = 1 - d / BLEND;
        return new double[] {t * t * (3 - 2 * t), G, 0};
    }

    /** 進行の「中」(前庭・石段・入口の通路を除く部屋と通路。地面の少し上まで)。 */
    public static boolean inside(int x, double y, int z) {
        if (y > G + 2) return false;
        for (Room r : PLAN.rooms()) if (r.kind() != Kind.ENTRY && r.contains(x, z)) return true;
        for (Corridor c : PLAN.corridors()) if (!c.id().equals("to_court") && c.contains(x, z)) return true;
        return false;
    }

    /** 入口の外(前庭の真ん中)。報酬の後もここへ帰る。 */
    public static int[] entrance() {
        return new int[] {CX, G + 1, CZ + 24};
    }

    /** 登攀路の始まり(僧院の棚 4 の上)。 */
    public static int[] climbStart() {
        return new int[] {697, 165, -3635};
    }

    // ---- 地下の間取り

    static boolean stair(int u, int v) {
        return Math.abs(u) <= GATE_HALF && v >= 1 && v <= STAIR_V1;
    }

    /** 列 (x, z) が入る部屋・通路(前庭は除く。石段は "stair")。 */
    @Nullable
    static String interior(int x, int z) {
        for (Room r : PLAN.rooms()) if (r.kind() != Kind.ENTRY && r.contains(x, z)) return r.id();
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return c.id();
        if (stair(x - CX, z - CZ)) return "stair";
        return null;
    }

    /** 床の高さ。 */
    static int floorAt(String id, int u, int v) {
        return id.equals("stair") ? F + v : F;
    }

    /** 床から天井の下までの空き(中庭は空まで)。 */
    static int airAt(String id, int u, int v) {
        return switch (id) {
            case "court" -> G + CAP - F;
            case "stair" -> STAIR_AIR;
            case "cloister" -> 8;
            case "great_hall" -> 13;
            case "parkour" -> PK_AIR;
            case "reward" -> 6;
            case "boss" -> {
                double r = Math.hypot(u - 6, v + 44) / BOSS_R;
                yield (int) Math.round(4 + (DOME_H - 4) * Math.sqrt(Math.max(0, 1 - r * r)));
            }
            default -> CORRIDOR_AIR;
        };
    }

    // ---- 描く

    /** 列を描く(描いた時 true)。 */
    public static boolean overlay(int x, int z, BlockState[] col) {
        if (route(x, z, col)) return true;
        int u = x - CX, v = z - CZ;
        if (!(u >= WU0 - 6 && u <= WU1 + 6 && v >= WV0 - 6 && v <= GH_V1 + 1)) return false;
        // 地面(台地 G)
        for (int y = F - 10; y <= G; y++) if (get(col, y).isAir() || get(col, y).is(Blocks.WATER) || get(col, y).is(Blocks.SNOW_BLOCK)) set(col, y, rock(x, y, z));
        for (int y = G + 1; y <= G + 70; y++) set(col, y, AIR);
        set(col, G, rnd(x, z, 1) < 0.7 ? SNOW : rnd(x, z, 2) < 0.5 ? GRAVEL : STONE);
        surface(x, z, u, v, col);
        underground(x, z, u, v, col);
        return true;
    }

    // ---- 地上

    private static final double[][] CORNERS = {{WU0 + 1, WV0 + 1}, {WU1 - 1, WV0 + 1}, {WU0 + 1, WV1 - 1}, {WU1 - 1, WV1 - 1}};

    private static void surface(int x, int z, int u, int v, BlockState[] col) {
        // 四隅の丸い塔
        for (double[] c : CORNERS) {
            double d = Math.hypot(u - c[0], v - c[1]);
            if (d > 5.5) continue;
            for (int y = G + 1; y <= G + TOWER_H; y++) set(col, y, y == G + TOWER_H - 3 ? PACKED_ICE : masonry(x, y, z));
            if (d > 4.5 && Math.floorMod(u + v, 2) == 0) set(col, G + TOWER_H + 1, BRICKS);
            if (d <= 4.5) {
                int top = G + TOWER_H + 1 + (int) Math.round((4.5 - d) * 2.2);
                for (int y = G + TOWER_H + 1; y <= top; y++) set(col, y, Math.floorMod(y, 3) == 0 ? PACKED_ICE : BLUE_ICE);
                if (d < 0.8) {
                    set(col, top + 1, GOLD);
                    set(col, top + 2, ROD);
                }
            }
            if (d > 4.5 && Math.floorMod(u * 3 + v, 5) == 0) set(col, G + 14, PANE_LB);
            return;
        }
        boolean inWalls = u >= WU0 && u <= WU1 && v >= WV0 && v <= WV1;
        // 門楼(門の両脇の塔と、門の上)
        if (Math.abs(u) <= GH_U && v >= GH_V0 && v <= GH_V1) {
            if (Math.abs(u) <= GATE_HALF) {
                set(col, G, rnd(x, z, 3) < 0.5 ? COBBLE : P_ANDESITE);
                for (int y = G + GATE_H + 1; y <= G + GH_H - 4; y++) set(col, y, masonry(x, y, z));
                if (v == GH_V1) set(col, G + GATE_H, IRON_BARS);
                if (v == GH_V1 && Math.abs(u) <= 1) set(col, G + GATE_H + 2, GOLD);
                for (int y = G + GH_H - 3; y <= G + CAP; y++) set(col, y, BARRIER);
                return;
            }
            boolean edge = Math.abs(u) == GATE_HALF + 1 || Math.abs(u) == GH_U || v == GH_V0 || v == GH_V1;
            for (int y = G + 1; y <= G + GH_H; y++) set(col, y, edge ? (y == G + GH_H - 2 ? CALCITE : masonry(x, y, z)) : COBBLE);
            if (edge && Math.floorMod(u + v, 2) == 0) set(col, G + GH_H + 1, BRICKS);
            if (v == GH_V1 && (Math.abs(u) == 5 || Math.abs(u) == 6)) for (int y = G + 9; y <= G + 15; y++) set(col, y, Math.abs(u) == 5 ? BLUE_WOOL : WHITE_WOOL);
            if (v == GH_V1 && Math.abs(u) == 4) set(col, G + 5, LANTERN);
            for (int y = G + GH_H + 2; y <= G + CAP; y++) set(col, y, BARRIER);
            return;
        }
        if (!inWalls) return;
        // 城壁
        boolean wall = u - WU0 < WALL_T || WU1 - u < WALL_T || v - WV0 < WALL_T || WV1 - v < WALL_T;
        if (wall) {
            for (int y = G + 1; y <= G + WALL_H; y++) set(col, y, y == G + WALL_H - 1 ? CALCITE : masonry(x, y, z));
            boolean outer = u == WU0 || u == WU1 || v == WV0 || v == WV1;
            if (outer && Math.floorMod(u + v, 2) == 0) set(col, G + WALL_H + 1, PACKED_ICE);
            if (!outer && (u - WU0 == WALL_T - 1 || WU1 - u == WALL_T - 1 || v - WV0 == WALL_T - 1 || WV1 - v == WALL_T - 1) && Math.floorMod(u + v, 9) == 0)
                set(col, G + 7, HANGING);
            for (int y = G + WALL_H + 2; y <= G + CAP; y++) set(col, y, BARRIER);
            return;
        }
        // 前庭(壁で囲う。北の壁の真ん中が石段の口)
        if (Math.abs(u) <= YARD_HALF + 2 && v >= STAIR_V1 && v <= YARD_V1) {
            boolean yardWall = Math.abs(u) > YARD_HALF || v == STAIR_V1;
            if (yardWall) {
                boolean mouth = v == STAIR_V1 && Math.abs(u) <= GATE_HALF;
                for (int y = G + (mouth ? STAIR_AIR : 1); y <= G + WALL_H; y++) set(col, y, mouth && y == G + STAIR_AIR ? CHISELED : masonry(x, y, z));
                if (Math.abs(u) == YARD_HALF + 1 && Math.floorMod(v, 5) == 0 && v > STAIR_V1) set(col, G + 4, HANGING);
                for (int y = G + WALL_H + 1; y <= G + CAP; y++) set(col, y, BARRIER);
                if (mouth) for (int y = G + 1; y < G + STAIR_AIR; y++) set(col, y, AIR);
                return;
            }
            set(col, G, Math.abs(u) <= GATE_HALF ? (rnd(x, z, 4) < 0.5 ? COBBLE : P_ANDESITE) : rnd(x, z, 5) < 0.6 ? SNOW : GRAVEL);
            // 前庭の両脇の、雪をかぶった荷と灯り
            if (Math.abs(u) == YARD_HALF - 1 && Math.floorMod(v, 6) == 2) {
                set(col, G + 1, SPRUCE_FENCE);
                set(col, G + 2, SPRUCE_FENCE);
                set(col, G + 3, LANTERN);
            }
            return;
        }
        // 天守
        if (u >= KU0 && u <= KU1 && v >= KV0 && v <= KV1) {
            keep(x, z, u, v, col);
            return;
        }
        // 封印の塔
        double ds = Math.hypot(u - SEAL_U, v - SEAL_V);
        if (ds <= 4.5) {
            for (int y = G + 1; y <= G + SEAL_H; y++) set(col, y, ds > 3.5 ? (y == G + SEAL_H - 2 ? SEA_LANTERN : y % 6 == 0 ? BLUE_ICE : masonry(x, y, z)) : AIR);
            int top = G + SEAL_H + 1 + (int) Math.round((4.5 - ds) * 2);
            for (int y = G + SEAL_H + 1; y <= top; y++) set(col, y, BLUE_ICE);
            if (ds < 0.8) set(col, top + 1, ROD);
            return;
        }
        // 中庭の竪穴の縁(低い壁と見えない壁)
        if (Math.abs(u) <= 12 && v >= -26 && v <= -2) {
            set(col, G + 1, WALL);
            for (int y = G + 2; y <= G + CAP; y++) set(col, y, BARRIER);
            return;
        }
        // 城の中の地面の氷の結晶
        if (rnd(x, z, 6) < 0.008) {
            int hgt = 2 + (int) (rnd(x, z, 7) * 4);
            for (int y = G + 1; y <= G + hgt; y++) set(col, y, y == G + hgt ? BLUE_ICE : PACKED_ICE);
        }
    }

    private static void keep(int x, int z, int u, int v, BlockState[] col) {
        boolean edge = u == KU0 || u == KU1 || v == KV0 || v == KV1;
        // 四隅の小塔
        int[][] turrets = {{KU0, KV0}, {KU1, KV0}, {KU0, KV1}, {KU1, KV1}};
        for (int[] t : turrets) {
            double d = Math.hypot(u - t[0], v - t[1]);
            if (d > 3.2) continue;
            for (int y = G + 1; y <= G + KEEP_H + 6; y++) set(col, y, masonry(x, y, z));
            int top = G + KEEP_H + 7 + (int) Math.round((3.2 - d) * 2.5);
            for (int y = G + KEEP_H + 7; y <= top; y++) set(col, y, BLUE_ICE);
            if (d < 0.8) set(col, top + 1, ROD);
            return;
        }
        // 尖塔(天守の真ん中から高く)
        int ms = Math.max(Math.abs(u - SPIRE_U), Math.abs(v - SPIRE_V));
        if (ms <= 3) {
            for (int y = G + 1; y <= G + SPIRE_H; y++) set(col, y, ms == 3 ? (Math.floorMod(y, 8) == 0 ? BLUE_ICE : masonry(x, y, z)) : AIR);
            if (ms == 3 && (Math.abs(u - SPIRE_U) <= 1 || Math.abs(v - SPIRE_V) <= 1)) for (int y = G + SPIRE_H - 8; y <= G + SPIRE_H - 4; y++) set(col, y, GLASS_LB);
            int top = G + SPIRE_H + 1 + (3 - ms) * 3;
            for (int y = G + SPIRE_H + 1; y <= top; y++) set(col, y, Math.floorMod(y, 3) == 0 ? PACKED_ICE : BLUE_ICE);
            if (ms == 0) {
                set(col, top + 1, GOLD);
                set(col, top + 2, ROD);
            }
            return;
        }
        if (edge) {
            int along = (v == KV0 || v == KV1) ? u : v;
            for (int y = G + 1; y <= G + KEEP_H; y++) {
                BlockState s = masonry(x, y, z);
                if (Math.floorMod(along, 4) == 2 && (y - G >= 8 && y - G <= 10 || y - G >= 17 && y - G <= 19)) s = PANE_LB;
                if (y == G + KEEP_H - 1) s = CALCITE;
                set(col, y, s);
            }
            if (Math.floorMod(u + v, 2) == 0) set(col, G + KEEP_H + 1, PACKED_ICE);
            if (v == KV1 && Math.floorMod(u, 8) == 0) for (int y = G + 12; y <= G + 20; y++) set(col, y, BLUE_WOOL);
        } else {
            // 屋上(雪)
            set(col, G + KEEP_H, DEEP_TILES);
            set(col, G + KEEP_H + 1, rnd(x, z, 8) < 0.7 ? SNOW : AIR);
        }
    }

    // ---- 地下

    private static void underground(int x, int z, int u, int v, BlockState[] col) {
        String in = interior(x, z);
        if (in != null) {
            room(in, x, z, u, v, col);
            return;
        }
        // 前庭は石段の口の前なので、壁の帯を置かない
        if (Math.abs(u) <= YARD_HALF && v >= YARD_V0 && v <= YARD_V1) return;
        // 壁の帯(部屋・通路の 1 外): 床から天井の上まで砦の石
        int top = Integer.MIN_VALUE, bottom = Integer.MAX_VALUE;
        String owner = null;
        for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++) {
            String o = interior(x + du, z + dv);
            if (o == null) continue;
            int f = floorAt(o, u + du, v + dv);
            int t = o.equals("court") ? G : f + airAt(o, u + du, v + dv) + 1;
            if (t > top) {
                top = t;
                owner = o;
            }
            bottom = Math.min(bottom, f);
        }
        if (owner == null) return;
        for (int y = bottom - 1; y <= top; y++) {
            BlockState s = lining(owner, x, y, z);
            set(col, y, s);
        }
        // 中庭の壁の灯り、大広間・回廊の壁の灯り
        if ((owner.equals("court") || owner.equals("great_hall") || owner.equals("cloister")) && Math.floorMod(x + z, 7) == 0) set(col, F + 5, SEA_LANTERN);
        // 中庭の壁の縁の見えない壁は surface が置く
    }

    private static BlockState lining(String owner, int x, int y, int z) {
        double q = rnd(x * 3 + y, z, 20);
        return switch (owner) {
            case "great_hall", "boss" -> q < 0.5 ? PACKED_ICE : q < 0.8 ? BLUE_ICE : BRICKS;
            case "reward" -> q < 0.5 ? DEEP_BRICKS : DEEP_TILES;
            case "cloister" -> y % 4 == 0 ? PACKED_ICE : masonry(x, y, z);
            default -> masonry(x, y, z);
        };
    }

    private static void room(String id, int x, int z, int u, int v, BlockState[] col) {
        int f = floorAt(id, u, v), air = airAt(id, u, v);
        set(col, f - 1, BRICKS);
        for (int y = f + 1; y <= f + air; y++) set(col, y, AIR);
        double q = rnd(x, z, 30);
        if (!id.equals("court")) set(col, f + air + 1, id.equals("boss") || id.equals("great_hall") ? (q < 0.5 ? BLUE_ICE : PACKED_ICE) : masonry(x, f + air + 1, z));
        switch (id) {
            case "parkour" -> parkour(x, z, u, v, col, f, air);
            case "stair" -> {
                set(col, f, stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH));
                if (Math.abs(u) == GATE_HALF && v % 4 == 1) set(col, f + STAIR_AIR, HANGING);
            }
            case "court" -> {
                set(col, f, q < 0.5 ? SNOW : q < 0.75 ? P_ANDESITE : q < 0.9 ? GRAVEL : PACKED_ICE);
                // 凍った泉(真ん中)と、氷の結晶
                double dc = Math.hypot(u, v + 14);
                if (dc < 2.5) {
                    set(col, f, BRICKS);
                    set(col, f + 1, dc < 1.5 ? ICE : WALL);
                    if (dc < 0.8) {
                        set(col, f + 2, PACKED_ICE);
                        set(col, f + 3, BLUE_ICE);
                    }
                }
            }
            case "cloister" -> {
                set(col, f, Math.floorMod(u + v, 2) == 0 ? CALCITE : P_DIORITE);
                Room r = PLAN.room("cloister");
                int lu = x - r.x(), lv = z - r.z();
                // 氷の柱の 2 列と、天井の灯り
                if (Math.abs(lv) == 4 && Math.floorMod(lu, 4) == 0) for (int y = f + 1; y <= f + air; y++) set(col, y, Math.floorMod(y, 3) == 0 ? PACKED_ICE : BLUE_ICE);
                if (lv == 0 && Math.floorMod(lu, 6) == 3) set(col, f + air + 1, SEA_LANTERN);
            }
            case "great_hall" -> {
                set(col, f, Math.floorMod(u / 2 + v / 2, 2) == 0 ? PACKED_ICE : P_ANDESITE);
                Room r = PLAN.room("great_hall");
                int lu = x - r.x(), lv = z - r.z();
                // 太い青い氷の柱 4 本、天井から氷柱、壁際の青い旗
                if (Math.abs(Math.abs(lu) - 7) <= 1 && Math.abs(Math.abs(lv) - 7) <= 1) {
                    for (int y = f + 1; y <= f + air; y++) set(col, y, Math.abs(lu) == 7 && Math.abs(lv) == 7 ? SEA_LANTERN : BLUE_ICE);
                    return;
                }
                if (rnd(x, z, 31) < 0.08) {
                    int len = 1 + (int) (rnd(x, z, 32) * 4);
                    for (int y = f + air; y > f + air - len; y--) set(col, y, y == f + air - len + 1 ? PANE_LB : PACKED_ICE);
                }
                if (lu == 0 && Math.floorMod(lv, 6) == 0) {
                    for (int y = f + air - 2; y <= f + air; y++) set(col, y, CHAIN);
                    set(col, f + air - 3, HANGING);
                }
            }
            case "boss" -> {
                double r = Math.hypot(u - 6, v + 44);
                // 床の封印の輪(方解石と青い氷)、外周の柱 8 本
                set(col, f, Math.abs(r - 10) < 0.6 || Math.abs(r - 5) < 0.6 ? BLUE_ICE : r < 2 ? CALCITE : q < 0.6 ? PACKED_ICE : P_ANDESITE);
                double a = Math.atan2(v + 44, u - 6);
                double k = a / (Math.PI / 4);
                if (Math.abs(r - 14.5) < 1.2 && Math.abs(k - Math.round(k)) < 0.09) for (int y = f + 1; y <= f + air; y++) set(col, y, y == f + 3 ? SEA_LANTERN : BLUE_ICE);
            }
            case "reward" -> {
                Room r = PLAN.room("reward");
                int lu = x - r.x(), lv = z - r.z();
                set(col, f, Math.abs(lu) <= 1 && Math.abs(lv) <= 1 ? GOLD : DEEP_TILES);
                // 奥の鍵の台(青い氷の台に金と鎖)
                if (lu == 0 && lv == -3) {
                    set(col, f + 1, BLUE_ICE);
                    set(col, f + 2, GOLD);
                    set(col, f + 3, CHAIN);
                    set(col, f + 4, CHAIN);
                    set(col, f + 5, CHAIN);
                }
                if (Math.abs(lu) == 3 && Math.abs(lv) == 3) set(col, f + 1, LANTERN);
            }
            default -> {
                set(col, f, q < 0.5 ? BRICKS : P_ANDESITE);
                if (Math.floorMod(x + z, 6) == 0) set(col, f + air, HANGING);
            }
        }
    }

    // ---- アスレ

    /** アスレの南の縁からの距離。 */
    private static int pkA(int v) {
        return PK_V + PK_HD - v;
    }

    /** アスレの足場の高さ(床から)。青い氷の足場なら {dy, 1}、入口と出口の段なら {0, 0}。足場でなければ null。 */
    @Nullable
    public static int[] parkourStep(int x, int z) {
        int l = x - (CX - 30), a = pkA(z - CZ);
        if (Math.abs(l) > PK_HW || a < 0 || a > 2 * PK_HD) return null;
        if (a <= PK_ENTRY_A || a >= PK_EXIT_A) return new int[] {0, 0};
        for (int[] st : PK_STEPS) if (a >= st[0] && a <= st[1] && l == st[2]) return new int[] {st[3], 1};
        return null;
    }

    /** アスレの入口(南の段の真ん中)。 */
    public static net.minecraft.core.BlockPos parkourStart() {
        return new net.minecraft.core.BlockPos(CX - 30, F + 1, CZ + PK_V + PK_HD);
    }

    /** 青い氷の足場(全部)。 */
    public static List<net.minecraft.core.BlockPos> iceSteps() {
        List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>();
        for (int[] st : PK_STEPS) for (int a = st[0]; a <= st[1]; a++) out.add(new net.minecraft.core.BlockPos(CX - 30 + st[2], F + st[3], CZ + PK_V + PK_HD - a));
        return out;
    }

    /** アスレの列: 凍った貯水槽(底は氷の張った水の代わりに固めた氷と雪)、足場は固めた氷の柱の上の青い氷、入口と出口は石の床。天井から氷柱。 */
    private static void parkour(int x, int z, int u, int v, BlockState[] col, int f, int air) {
        int bottom = f - PK_PIT;
        double q = rnd(x, z, 50);
        for (int y = bottom - 2; y < bottom; y++) set(col, y, BRICKS);
        set(col, bottom, q < 0.6 ? PACKED_ICE : SNOW);
        for (int y = bottom + 1; y <= f; y++) set(col, y, AIR);
        if (q > 0.9) set(col, bottom + 1, BLUE_ICE);
        int[] st = parkourStep(x, z);
        int a = pkA(v);
        if (st != null) {
            int t = f + st[0];
            for (int y = bottom + 1; y < t; y++) set(col, y, st[1] == 1 ? PACKED_ICE : masonry(x, y, z));
            set(col, t, st[1] == 1 ? BLUE_ICE : q < 0.5 ? BRICKS : P_ANDESITE);
            if (st[1] == 0 && (a == 0 || a == 2 * PK_HD) && Math.abs(x - (CX - 30)) == PK_HW - 1) set(col, t + 1, LANTERN);
        }
        if (rnd(x, z, 51) < 0.1) {
            int len = 1 + (int) (rnd(x, z, 52) * 3);
            for (int y = f + air; y > f + air - len; y--) set(col, y, y == f + air - len + 1 ? PANE_LB : PACKED_ICE);
        } else if (Math.floorMod(a, 5) == 2 && x == CX - 30) set(col, f + air, HANGING);
    }

    // ---- 登攀路

    private static boolean in(int[] r, int x, int z) {
        return x >= r[0] && x <= r[2] && z >= r[1] && z <= r[3];
    }

    /** つづら折りの区画(踊り場・段・段の間)。 */
    static boolean switchZone(int x, int z) {
        return x >= 700 && x <= 719 && z >= -3657 && z <= -3634;
    }

    static boolean routeCovers(int x, int z) {
        return switchZone(x, z) || in(NORTH, x, z) || in(BRIDGE1, x, z) || in(GULLY1, x, z) || in(GLACIER, x, z) || in(MOAT, x, z) || in(BRIDGE2, x, z);
    }

    /** k 本目の段の、x での床の高さ(段の帯の外は −1)。 */
    static int runFloor(int k, int x) {
        if (x < RUN_X0 || x > RUN_X1) return -1;
        int base = k == 0 ? 164 : LANDINGS[k - 1][4];
        return Math.min(G - 1, k % 2 == 0 ? base + (x - (RUN_X0 - 1)) : base + (RUN_X1 + 1 - x));
    }

    /** 道の床の高さ(道でなければ −1)。 */
    public static int routeFloor(int x, int z) {
        if (in(EXIT, x, z)) return EXIT[4];
        for (int[] l : LANDINGS) if (in(l, x, z)) return l[4];
        for (int k = 0; k < RUNS; k++) {
            int zc = RUN_Z0 - RUN_STEP * k;
            if (Math.abs(z - zc) <= 1 && x >= RUN_X0 && x <= RUN_X1) return runFloor(k, x);
        }
        if (in(NORTH, x, z)) return G;
        if (x >= BRIDGE1[0] + 1 && x <= BRIDGE1[2] - 1 && in(BRIDGE1, x, z)) return G;
        if (in(GLACIER, x, z) && (x >= 700 && x <= 702 || z <= -3683 && x >= 700 && x <= 706)) return G;
        if (x >= BRIDGE2[0] + 1 && x <= BRIDGE2[2] - 1 && in(BRIDGE2, x, z)) return G;
        return -1;
    }

    private static boolean route(int x, int z, BlockState[] col) {
        if (!routeCovers(x, z)) return false;
        int nat = topOf(col);
        double q = rnd(x, z, 40);
        // 吊り橋(手すりの列を含む)
        int[] br = in(BRIDGE1, x, z) ? BRIDGE1 : in(BRIDGE2, x, z) ? BRIDGE2 : null;
        if (br != null) {
            int[] gully = br == BRIDGE1 ? GULLY1 : MOAT;
            for (int y = gully[4] + 1; y <= G + 30; y++) set(col, y, AIR);
            if (in(gully, x, z) || !(x == br[0] || x == br[2])) set(col, gully[4], rnd(x, z, 41) < 0.5 ? SNOW : rock(x, gully[4], z));
            boolean rail = x == br[0] || x == br[2];
            boolean onGully = in(gully, x, z);
            if (!onGully) for (int y = gully[4]; y < G; y++) set(col, y, rock(x, y, z));
            set(col, G, rail ? SPRUCE_FENCE : SPRUCE_SLAB_TOP);
            if (rail) {
                boolean post = Math.floorMod(z, 4) == 0;
                set(col, G + 1, post ? SPRUCE_FENCE : CHAIN_Z);
                if (post && Math.floorMod(z, 8) == 0) set(col, G + 2, LANTERN);
            }
            return true;
        }
        // 裂け目(橋の外)
        if (in(GULLY1, x, z) || in(MOAT, x, z)) {
            int[] gully = in(GULLY1, x, z) ? GULLY1 : MOAT;
            for (int y = gully[4] + 1; y <= Math.max(nat, G) + 30; y++) set(col, y, AIR);
            for (int y = gully[4] - 6; y <= gully[4]; y++) if (get(col, y).isAir() || get(col, y).is(Blocks.WATER)) set(col, y, rock(x, y, z));
            set(col, gully[4], q < 0.5 ? SNOW : PACKED_ICE);
            // 裂け目の壁の氷(縁の 1 列)
            boolean rim = !in(gully, x - 1, z) || !in(gully, x + 1, z) || !in(gully, x, z - 1) || !in(gully, x, z + 1);
            if (rim) for (int y = gully[4] + 1; y <= G; y++) set(col, y, rnd(x + y, z, 42) < 0.6 ? PACKED_ICE : BLUE_ICE);
            return true;
        }
        int f = routeFloor(x, z);
        if (in(GLACIER, x, z)) {
            // 氷河(道は踏み固めた雪、外は青い氷と固めた氷、裂け目の筋)
            for (int y = G - 6; y < G; y++) set(col, y, y >= G - 3 ? PACKED_ICE : rock(x, y, z));
            for (int y = G + 1; y <= Math.max(nat, G) + 30; y++) set(col, y, AIR);
            boolean crack = (z == -3681 && x >= 708 && x <= 722) || (x == 694 && z >= -3685 && z <= -3680);
            if (f < 0 && crack) {
                for (int y = G - 5; y <= G; y++) set(col, y, AIR);
                set(col, G - 6, BLUE_ICE);
                return true;
            }
            set(col, G, f >= 0 ? (q < 0.7 ? SNOW : PACKED_ICE) : q < 0.5 ? BLUE_ICE : q < 0.85 ? PACKED_ICE : SNOW);
            if (f < 0 && rnd(x, z, 43) < 0.05) {
                set(col, G + 1, PACKED_ICE);
                set(col, G + 2, BLUE_ICE);
            }
            if (f < 0 && (x == 699 || x == 703) && z >= -3682 && Math.floorMod(z, 2) == 0) {
                set(col, G + 1, SPRUCE_FENCE);
                set(col, G + 2, LANTERN);
            }
            return true;
        }
        if (in(NORTH, x, z)) {
            for (int y = f - 8; y < f; y++) set(col, y, rock(x, y, z));
            for (int y = f + 1; y <= Math.max(nat, f) + 40; y++) set(col, y, AIR);
            set(col, f, q < 0.5 ? GRAVEL : q < 0.8 ? SNOW : COBBLE);
            return true;
        }
        // つづら折りの区画
        if (f < 0) {
            // 段と段の間(上の段の高さの岩の帯。下の段の側に石垣)
            int hi = -1, lo = Integer.MAX_VALUE;
            for (int k = 0; k < RUNS; k++) {
                int zc = RUN_Z0 - RUN_STEP * k;
                if (Math.abs(z - zc) <= 3) {
                    int rf = runFloor(k, x);
                    if (rf < 0) continue;
                    hi = Math.max(hi, rf);
                    lo = Math.min(lo, rf);
                }
            }
            if (hi < 0) return false;
            for (int y = lo - 4; y <= hi; y++) set(col, y, rock(x, y, z));
            for (int y = hi + 1; y <= Math.max(nat, hi) + 40; y++) set(col, y, AIR);
            set(col, hi, q < 0.6 ? SNOW : STONE);
            boolean southRow = false;
            for (int k = 0; k < RUNS; k++) if (z == RUN_Z0 - RUN_STEP * k - 2) southRow = true;
            if (southRow && hi > lo + 1) {
                set(col, hi + 1, COBBLE_WALL);
                if (Math.floorMod(x, 5) == 0) set(col, hi + 2, LANTERN);
            }
            return true;
        }
        for (int y = f - 6; y < f; y++) set(col, y, rock(x, y, z));
        for (int y = f + 1; y <= Math.max(nat, f) + 40; y++) set(col, y, AIR);
        boolean run = false;
        for (int k = 0; k < RUNS; k++) {
            int zc = RUN_Z0 - RUN_STEP * k;
            if (Math.abs(z - zc) <= 1 && x >= RUN_X0 && x <= RUN_X1) {
                set(col, f, stair(Blocks.STONE_BRICK_STAIRS, k % 2 == 0 ? Direction.EAST : Direction.WEST));
                run = true;
            }
        }
        if (!run) {
            set(col, f, q < 0.5 ? BRICKS : q < 0.8 ? COBBLE : SNOW);
            // 踊り場の角の灯り
            for (int[] l : LANDINGS) if (in(l, x, z) && (x == l[0] || x == l[2]) && (z == l[1] || z == l[3]) && (x == 700 || x == 719)) {
                set(col, f + 1, SPRUCE_FENCE);
                set(col, f + 2, LANTERN);
            }
        }
        return true;
    }
}
