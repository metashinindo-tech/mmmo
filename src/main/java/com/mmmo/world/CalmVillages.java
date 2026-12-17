package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * カルム荒野の村 5 つ(P4。純関数。依頼者の決定 2026-11-14: 村は組 A、配置は任された。様式は依頼者の資料の砂岩の街並み)。
 * <ul>
 *   <li>竪穴の村ハフラ(参考 マトマタ): 赤い砂の地面に掘った丸い中庭 4 つ(深さ 6)。南から坂で下り、周りの岩に横穴の部屋 3 つ。地上に丸屋根の商人の小屋。</li>
 *   <li>穀倉の村ガルファ(参考 クサール・ウレド・ソルターン): 丘(+4、南の坂)の上に、中庭を囲むアーチの倉の輪(3 層、外に突き出た段)。丘の麓に家。</li>
 *   <li>遊牧の野営アザル(参考 ベドウィンとトゥアレグの天幕): 井戸の周りに黒い天幕の輪(床に色の織物)、駱駝の囲い、見張りの焚き火、周りに砂丘。</li>
 *   <li>風の塔の村ハワ(参考 イランのバードギールとカナート): 真ん中に丸屋根の貯水槽(中に池)と四方の風の塔、家ごとに風の塔、北から地下水路の井戸穴の列。</li>
 *   <li>発掘の野営セルカ(第 2 章の舞台。エルダのシズクと同じ役): 北に掘り下げた古代遺跡の門(深さ 6、大階段で下りる、門の上に硬貨の紋)、崩れた柱、足場。南に白い天幕の調査隊の野営。</li>
 * </ul>
 * 座標は村の中心からの (u, v)。北 = −v。
 * 作り直し(依頼者の指示 2026-11-19): 家・店・天幕と道の灯りは tools/gen_calm_villages.py が書く型({@link #PLANS})。倉の輪の中に樽・飼い葉・灯り。
 */
public final class CalmVillages {

    /** 村: 拠点と、転移地点の場所(中心から)。 */
    public record Village(String id, WorldLayout.Site site, int lodeU, int lodeV) {
        public int cx() {
            return site.x();
        }

        public int cz() {
            return site.z();
        }

        public int g() {
            return site.y();
        }
    }

    public static final Village HUFRA = new Village("hufra", WorldLayout.settlement("hufra"), 0, 0);
    public static final Village GARFA = new Village("garfa", WorldLayout.settlement("garfa"), 0, 26);
    public static final Village AZAL = new Village("azal", WorldLayout.settlement("azal"), 0, 6);
    public static final Village HAWA = new Village("hawa", WorldLayout.settlement("hawa"), 0, 14);
    public static final Village SELKA = new Village("selka", WorldLayout.settlement("selka"), 0, 18);
    public static final List<Village> ALL = List.of(HUFRA, GARFA, AZAL, HAWA, SELKA);

    /** 描く範囲(村の中心から)。 */
    public static final int R = 42;

    private static final int SEED = WorldShape.SEED + 2700;

    private CalmVillages() {}

    public static Village at(int x, int z) {
        for (Village v : ALL) {
            int du = x - v.cx(), dv = z - v.cz();
            if (du * du + dv * dv <= R * R) return v;
        }
        return null;
    }

    public static boolean covers(int x, int z) {
        return at(x, z) != null;
    }

    // ---- 建物(作り直し 2026-11-19: tools/gen_calm_villages.py が書く型。<村>_*.stamp と <村>.json)

    /** 村ごとの型(家・店・天幕と道の灯り)。 */
    public static final java.util.Map<String, TownPlan> PLANS = plans();

    private static java.util.Map<String, TownPlan> plans() {
        java.util.Map<String, TownPlan> m = new java.util.LinkedHashMap<>();
        for (Village vg : ALL) m.put(vg.id(), new TownPlan(vg.id(), vg.cx(), vg.cz(), vg.g()));
        return java.util.Map.copyOf(m);
    }

    public static TownPlan plan(Village vg) {
        return PLANS.get(vg.id());
    }

    /** 型の建物の足元(縁 m を含む)か。 */
    public static boolean nearPlan(Village vg, int u, int v, int m) {
        for (Town1.B b : plan(vg).buildings) if (u >= b.u0() - m && u <= b.u1() + m && v >= b.v0() - m && v <= b.v1() + m) return true;
        return false;
    }

    /** 村の中で GameTest が歩いて着くことを確かめる所(u, v, 床の高さ)。 */
    public static List<int[]> targets(Village vg) {
        List<int[]> t = new ArrayList<>();
        switch (vg.id()) {
            case "hufra" -> {
                for (int[] p : PITS) {
                    t.add(new int[] {p[0], p[1] + 2, -PIT_D});
                    t.add(new int[] {p[0] + PIT_R + 3, p[1], -PIT_D});
                    t.add(new int[] {p[0] - PIT_R - 3, p[1], -PIT_D});
                    t.add(new int[] {p[0], p[1] - PIT_R - 3, -PIT_D});
                }
            }
            case "garfa" -> {
                t.add(new int[] {0, GHORFA_V + 3, MOUND_H});
                t.add(new int[] {0, GHORFA_V - GHORFA_HALF + 2, MOUND_H});     // 北の倉の 1 層目
            }
            case "azal" -> t.add(new int[] {0, 4, 0});
            case "hawa" -> {
                t.add(new int[] {CISTERN_U, CISTERN_V + CISTERN_R - 2, 0});
            }
            default -> {
                t.add(new int[] {0, DIG_GATE_V + 2, -DIG_D});
            }
        }
        return t;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), SAND = of(Blocks.SAND), RED_SAND = of(Blocks.RED_SAND), SANDSTONE = of(Blocks.SANDSTONE),
            SMOOTH = of(Blocks.SMOOTH_SANDSTONE), CUT = of(Blocks.CUT_SANDSTONE), CHISELED = of(Blocks.CHISELED_SANDSTONE), RED_SANDSTONE = of(Blocks.RED_SANDSTONE),
            SMOOTH_RED = of(Blocks.SMOOTH_RED_SANDSTONE), CUT_RED = of(Blocks.CUT_RED_SANDSTONE), TERRACOTTA = of(Blocks.TERRACOTTA), ORANGE_TC = of(Blocks.ORANGE_TERRACOTTA),
            WHITE_TC = of(Blocks.WHITE_TERRACOTTA), BROWN_TC = of(Blocks.BROWN_TERRACOTTA), CALCITE = of(Blocks.CALCITE), PACKED_MUD = of(Blocks.PACKED_MUD),
            MUD_BRICKS = of(Blocks.MUD_BRICKS), MUD_WALL = of(Blocks.MUD_BRICK_WALL), COARSE = of(Blocks.COARSE_DIRT), SPRUCE = of(Blocks.SPRUCE_PLANKS),
            JUNGLE = of(Blocks.JUNGLE_PLANKS), FENCE = of(Blocks.SPRUCE_FENCE), JUNGLE_FENCE = of(Blocks.JUNGLE_FENCE), SPRUCE_SLAB = of(Blocks.SPRUCE_SLAB),
            WINDOW = of(Blocks.BROWN_STAINED_GLASS), LANTERN = of(Blocks.LANTERN), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            LODESTONE = of(Blocks.LODESTONE), WATER = of(Blocks.WATER), HAY = of(Blocks.HAY_BLOCK), CAULDRON = of(Blocks.CAULDRON), CACTUS = of(Blocks.CACTUS),
            DEAD_BUSH = of(Blocks.DEAD_BUSH), GOLD = of(Blocks.GOLD_BLOCK), RAW_GOLD = of(Blocks.RAW_GOLD_BLOCK), BLACK_WOOL = of(Blocks.BLACK_WOOL),
            BROWN_WOOL = of(Blocks.BROWN_WOOL), GRAY_WOOL = of(Blocks.GRAY_WOOL), WHITE_WOOL = of(Blocks.WHITE_WOOL), RED_WOOL = of(Blocks.RED_WOOL),
            ORANGE_WOOL = of(Blocks.ORANGE_WOOL), YELLOW_WOOL = of(Blocks.YELLOW_WOOL), CYAN_WOOL = of(Blocks.CYAN_WOOL), BLUE_TILE = of(Blocks.BLUE_GLAZED_TERRACOTTA),
            LIGHT_TILE = of(Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA), COPPER = of(Blocks.WAXED_OXIDIZED_CUT_COPPER), POLISHED = of(Blocks.POLISHED_GRANITE),
            QUARTZ_PILLAR = of(Blocks.QUARTZ_PILLAR), BLACKSTONE_BRICKS = of(Blocks.POLISHED_BLACKSTONE_BRICKS), GRAVEL = of(Blocks.GRAVEL),
            PALM_LEAVES = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            BARREL = Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP);

    /** このファイルが使うブロック(WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE,
            Blocks.CUT_RED_SANDSTONE, Blocks.BROWN_TERRACOTTA, Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.MUD_BRICK_WALL, Blocks.COARSE_DIRT, Blocks.SPRUCE_PLANKS,
            Blocks.JUNGLE_PLANKS, Blocks.SPRUCE_FENCE, Blocks.JUNGLE_FENCE, Blocks.SPRUCE_SLAB, Blocks.BROWN_STAINED_GLASS, Blocks.LANTERN, Blocks.HAY_BLOCK,
            Blocks.CAULDRON, Blocks.CACTUS, Blocks.DEAD_BUSH, Blocks.GOLD_BLOCK, Blocks.RAW_GOLD_BLOCK, Blocks.BLACK_WOOL, Blocks.BROWN_WOOL, Blocks.GRAY_WOOL,
            Blocks.WHITE_WOOL, Blocks.RED_WOOL, Blocks.ORANGE_WOOL, Blocks.YELLOW_WOOL, Blocks.CYAN_WOOL, Blocks.BLUE_GLAZED_TERRACOTTA,
            Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA, Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.POLISHED_GRANITE, Blocks.QUARTZ_PILLAR,
            Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.JUNGLE_LEAVES, Blocks.JUNGLE_LOG, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_DOOR, Blocks.JUNGLE_DOOR,
            Blocks.LADDER, Blocks.SANDSTONE_STAIRS, Blocks.RED_SAND, Blocks.SAND, Blocks.WATER, Blocks.BARREL);

    private static Direction dir(int d) {
        return switch (d) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static BlockState stair(Direction facing) {
        return Blocks.SANDSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    private static int rnd(int u, int v, int salt, int n) {
        return Math.floorMod(Noise.hash(u, v, SEED + salt), n);
    }

    private static BlockState adobe(int u, int v, int y) {
        int k = rnd(u * 13 + y, v * 7 - y, 1, 20);
        return k < 10 ? SMOOTH : k < 15 ? SANDSTONE : k < 18 ? CUT : ORANGE_TC;
    }

    private static BlockState tile(int u, int v) {
        return Math.floorMod(u + v, 2) == 0 ? BLUE_TILE : LIGHT_TILE;
    }

    /** 半球の殻(中心 (cu, cv)、半径 r、底の高さ base)。 */
    private static void dome(int u, int v, int cu, int cv, double r, BlockState[] col, int base, BlockState shell, BlockState top) {
        double d = Math.hypot(u - cu, v - cv);
        for (int y = 0; y <= (int) r; y++) {
            double rr = Math.sqrt(Math.max(0, r * r - y * y));
            if (d <= rr && (d > rr - 1.3 || y == (int) r)) col[base + y] = y == (int) r && d < 0.6 ? top : shell;
        }
    }

    private static void palm(int u, int v, int pu, int pv, int h, BlockState[] col, int g) {
        int du = u - pu, dv = v - pv;
        if (Math.abs(du) > 3 || Math.abs(dv) > 3) return;
        if (du == 0 && dv == 0) {
            for (int y = 1; y <= h; y++) col[g + y] = Blocks.JUNGLE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
            col[g + h + 1] = PALM_LEAVES;
        } else if (du == 0 || dv == 0 || Math.abs(du) == Math.abs(dv) && Math.abs(du) <= 2) {
            int d = Math.max(Math.abs(du), Math.abs(dv));
            col[g + h + (d == 3 ? -1 : 0)] = PALM_LEAVES;
        }
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        Village vg = at(x, z);
        if (vg == null) return;
        int u = x - vg.cx(), v = z - vg.cz(), g = vg.g() - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 30); i++) col[i] = AIR;
        switch (vg.id()) {
            case "hufra" -> hufra(u, v, col, g);
            case "garfa" -> garfa(u, v, col, g);
            case "azal" -> azal(u, v, col, g);
            case "hawa" -> hawa(u, v, col, g);
            default -> selka(u, v, col, g);
        }
        plan(vg).apply(x, z, col);
        if (u == vg.lodeU() && v == vg.lodeV()) col[g + 1 + (vg == GARFA ? 0 : 0)] = LODESTONE;
    }

    /** 村の道(東西と南北の 5 幅。外の道へつなぐ)。 */
    private static boolean road(int u, int v) {
        return Math.abs(u) <= 2 || Math.abs(v) <= 2;
    }

    private static void paved(int u, int v, BlockState[] col, int g) {
        int k = rnd(u, v, 3, 20);
        col[g] = k < 10 ? SMOOTH : k < 15 ? CUT : SANDSTONE;
    }

    // ---- 竪穴の村ハフラ

    public static final int[][] PITS = {{-18, -12}, {16, -14}, {-16, 16}, {18, 14}};
    public static final int PIT_R = 5, PIT_D = 6;

    private static void hufra(int u, int v, BlockState[] col, int g) {
        // 地面の下は赤い砂岩とテラコッタの層
        for (int y = -PIT_D - 3; y < 0; y++) col[g + y] = (y + 20) % 3 == 0 ? TERRACOTTA : RED_SANDSTONE;
        int k = Math.floorMod(Noise.hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), SEED + 5), 20);
        col[g] = k < 13 ? RED_SAND : k < 17 ? COARSE : SAND;
        if (Math.abs(u) <= 4 && Math.abs(v) <= 4) paved(u, v, col, g);
        if (Math.abs(u) <= 1 && Math.abs(v) > 4 || Math.abs(v) <= 1 && Math.abs(u) > 4) col[g] = COARSE;
        for (int[] p : PITS) {
            int du = u - p[0], dv = v - p[1];
            double d = Math.hypot(du, dv);
            int floor = g - PIT_D;
            // 丸い中庭
            if (d < PIT_R) {
                for (int y = floor + 1; y <= g; y++) col[y] = AIR;
                col[floor] = rnd(u, v, 7, 4) == 0 ? SAND : PACKED_MUD;
                if (du == 0 && dv == 0) col[floor + 1] = CAULDRON;
                return;
            }
            // 南の坂(1 マスに 1 段)
            if (Math.abs(du) <= 1 && dv >= PIT_R && dv <= PIT_R + PIT_D - 1) {
                int f = floor + (dv - PIT_R + 1);
                for (int y = f + 1; y <= g; y++) col[y] = AIR;
                col[f] = SANDSTONE;
                return;
            }
            // 横穴の部屋(東・西・北): 戸口(縁の 1 マス)と、3×3×3 の部屋
            int[][] rooms = {{1, 0}, {-1, 0}, {0, -1}};
            for (int[] rm : rooms) {
                int a = rm[0] != 0 ? du * rm[0] : -dv, b = rm[0] != 0 ? dv : du;     // a = 外への距離、b = 横
                if (a == PIT_R && b == 0 || a == PIT_R - 0 && Math.abs(b) == 0) {
                    col[floor + 1] = AIR;
                    col[floor + 2] = AIR;
                    col[floor + 3] = CALCITE;
                    col[floor] = PACKED_MUD;
                }
                if (a >= PIT_R + 1 && a <= PIT_R + 4 && Math.abs(b) <= 1) {
                    for (int y = floor + 1; y <= floor + 3; y++) col[y] = AIR;
                    col[floor] = PACKED_MUD;
                    int u0 = rm[0] == 1 ? p[0] + PIT_R : rm[0] == -1 ? p[0] - PIT_R - 5 : p[0] - 2;
                    int u1 = rm[0] == 1 ? p[0] + PIT_R + 5 : rm[0] == -1 ? p[0] - PIT_R : p[0] + 2;
                    int v0 = rm[0] != 0 ? p[1] - 2 : p[1] - PIT_R - 5, v1 = rm[0] != 0 ? p[1] + 2 : p[1] - PIT_R;
                    int doorDir = rm[0] == 1 ? 3 : rm[0] == -1 ? 1 : 2;
                    if (a == PIT_R + 3 && b == 0) col[floor + 3] = HANGING;
                    TownDetail.furnish(u0, v0, u1, v1, doorDir, TownDetail.Role.HOUSE, SEED + 71, u, v, col, floor);
                }
            }
            // 縁の低い壁(坂の所は空ける)
            if (d >= PIT_R && d < PIT_R + 1.3 && !(Math.abs(du) <= 1 && dv > 0)) col[g + 1] = MUD_WALL;
        }
        palm(u, v, -6, -22, 6, col, g);
        palm(u, v, 8, 26, 7, col, g);
        palm(u, v, -26, 26, 5, col, g);
    }

    // ---- 穀倉の村ガルファ

    public static final int MOUND_V = -6, MOUND_R = 20, MOUND_H = 4, GHORFA_V = -6, GHORFA_HALF = 11, RING = 4, TIER = 4, TIERS = 3;

    private static int garfaLevel(int u, int v) {
        double d = Math.hypot(u, v - MOUND_V);
        if (Math.abs(u) <= 2 && v > MOUND_V) {
            if (d >= MOUND_R) return 0;
            if (d >= MOUND_R - MOUND_H) return (int) Math.min(MOUND_H, Math.floor(MOUND_R - d) + 1);
            return MOUND_H;
        }
        return d < MOUND_R ? MOUND_H : 0;
    }

    private static void garfa(int u, int v, BlockState[] col, int g) {
        int lv = garfaLevel(u, v);
        for (int y = 1; y <= lv; y++) col[g + y] = y == lv ? PACKED_MUD : (Math.floorMod(u + v, 5) == 0 ? CALCITE : SANDSTONE);
        int top = g + lv;
        int k = Math.floorMod(Noise.hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), SEED + 9), 20);
        col[top] = road(u, v) && lv == 0 || Math.abs(u) <= 2 && v > MOUND_V ? (k < 12 ? SMOOTH : CUT) : k < 10 ? SAND : k < 15 ? RED_SAND : COARSE;
        // 丘の縁の低い壁(坂は空ける)
        double d = Math.hypot(u, v - MOUND_V);
        if (lv == MOUND_H && d >= MOUND_R - 1 && !(Math.abs(u) <= 2 && v > MOUND_V)) col[top + 1] = MUD_WALL;
        // 倉の輪
        int du = u, dv = v - GHORFA_V;
        int m = Math.max(Math.abs(du), Math.abs(dv));
        if (m <= GHORFA_HALF) {
            ghorfa(u, v, du, dv, m, col, top);
            return;
        }
        if (!nearPlan(GARFA, u, v, 1) && lv == 0) GarfaProps.PROPS.draw(u, v, col, g);
        palm(u, v, -30, 24, 6, col, g);
        palm(u, v, 32, 22, 7, col, g);
    }

    /**
     * 倉の輪(ghorfa): 外の半幅 GHORFA_HALF、奥行き RING、3 層(1 層 4)。中庭の側の面に、層ごとの拱の口(1 層目は扉)と、
     * 上の層へ上がる突き出た段(階段)。南の真ん中に門(3 幅)。中庭に飼い葉と大釜と屋台。
     */
    private static void ghorfa(int u, int v, int du, int dv, int m, BlockState[] col, int top) {
        int inner = GHORFA_HALF - RING;
        int h = TIER * TIERS;
        if (m < inner) {
            // 中庭
            col[top] = rnd(u, v, 11, 5) == 0 ? COARSE : SAND;
            if (du == inner - 1 && Math.abs(dv) <= 1) col[top + 1] = HAY;
            if (du == -(inner - 1) && dv == 0) col[top + 1] = CAULDRON;
            return;
        }
        boolean gate = Math.abs(du) <= 1 && dv > 0;
        boolean outer = m == GHORFA_HALF, face = m == inner;
        // 輪の中の位置: 面に沿った位置 a(倉の 3 マスごとの区切り)
        int a = Math.abs(dv) >= Math.abs(du) ? du : dv;
        boolean divider = Math.floorMod(a + 1, 3) == 0 && !face && !outer;
        if (gate) {
            for (int y = 1; y <= h; y++) col[top + y] = y <= 4 ? AIR : adobe(u, v, y);
            if (outer || face) col[top + 5] = CHISELED;
            col[top] = SMOOTH;
            return;
        }
        for (int y = 1; y <= h; y++) {
            int t = (y - 1) / TIER, yy = (y - 1) % TIER + 1;       // 層と、層の中の高さ(1〜4)
            BlockState s;
            if (outer) s = yy == 4 ? CUT : (yy == 2 && Math.floorMod(a, 3) == 1 && t > 0 ? WINDOW : adobe(u, v, y));
            else if (face) {
                boolean mouth = Math.floorMod(a, 3) == 1;
                s = yy == 4 ? CUT : adobe(u, v, y);
                if (mouth && yy <= 2) s = t == 0 ? door(Blocks.JUNGLE_DOOR, faceDir(du, dv), yy == 2) : AIR;
                if (mouth && yy == 3) s = stairUpsideDown(faceDir(du, dv));
            } else if (divider) s = yy == 4 ? CUT : adobe(u, v, y);
            else s = yy == 4 ? JUNGLE : AIR;          // 倉の中と、層の床(椰子の板)
            col[top + y] = s;
        }
        col[top + h + 1] = outer || face ? CUT : SMOOTH;
        if ((outer || face) && Math.floorMod(a, 2) == 0) col[top + h + 2] = SMOOTH;
        if (!outer && !face && !divider) {
            col[top] = PACKED_MUD;
            if (Math.floorMod(a, 3) == 1 && (m == inner + 2)) {
                col[top + 1] = rnd(u, v, 13, 2) == 0 ? HAY : AIR;
            }
            // 倉の中の物と灯り(作り直し 2026-11-19): 層ごとに奥へ樽と飼い葉、真ん中に吊るした灯り
            for (int t = 0; t < TIERS; t++) {
                int y0 = top + t * TIER + 1;
                if (m == inner + 3) col[y0] = Math.floorMod(a, 3) == 0 ? BARREL : HAY;
                if (m == inner + 3 && Math.floorMod(a, 3) == 0 && rnd(u, v + t, 14, 2) == 0) col[y0 + 1] = BARREL;
                if (m == inner + 2 && Math.floorMod(a, 3) == 0) col[y0 + 2] = HANGING;
            }
        }
    }

    /** 倉の面の外への向き(中庭の方)。 */
    private static Direction faceDir(int du, int dv) {
        if (Math.abs(dv) >= Math.abs(du)) return dv < 0 ? Direction.SOUTH : Direction.NORTH;
        return du < 0 ? Direction.EAST : Direction.WEST;
    }

    private static BlockState stairUpsideDown(Direction toward) {
        return Blocks.SANDSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, toward.getOpposite())
                .setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP);
    }

    private static final class GarfaProps {
        static final TownDetail.Props PROPS = new TownDetail.Props(garfaProps());
    }

    private static List<TownDetail.Prop> garfaProps() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, 6, 20, 2, SEED + 21));
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, -6, 22, 2, SEED + 22));
        p.add(new TownDetail.Prop(TownDetail.Type.CART, 10, 28, 1, SEED + 23));
        return p;
    }

    // ---- 遊牧の野営アザル

    public static final int[][] PENS = {{-16, -25}, {19, 24}};

    private static void azal(int u, int v, BlockState[] col, int g) {
        int k = Math.floorMod(Noise.hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), SEED + 15), 20);
        col[g] = k < 16 ? SAND : COARSE;
        double d = Math.hypot(u, v);
        if (road(u, v) && d > 10) col[g] = COARSE;
        // 井戸の周りの石
        if (d <= 4) paved(u, v, col, g);
        if (nearPlan(AZAL, u, v, 0)) return;
        // 駱駝の囲い(北西と南東)
        for (int[] pen : PENS) {
            int pu = u - pen[0], pv = v - pen[1];
            if (Math.abs(pu) > 5 || Math.abs(pv) > 4) continue;
            boolean rim = Math.abs(pu) == 5 || Math.abs(pv) == 4;
            if (rim && !(pu == 0 && pv == 4)) col[g + 1] = FENCE;
            if (!rim && pu == -4 && pv <= -2) col[g + 1] = HAY;
            if (!rim && pu == 4 && pv == 3) col[g + 1] = CAULDRON;
            return;
        }
        // 周りの砂丘(道の所は平ら)
        if (d > 31 && !road(u, v)) {
            int dune = (int) Math.round((Noise.fbm(u / 9.0, v / 9.0, 2, SEED + 17) * 0.5 + 0.5) * 4 * Math.min(1, (d - 31) / 5));
            for (int y = 1; y <= dune; y++) col[g + y] = SAND;
            return;
        }
        if (!nearPlan(AZAL, u, v, 1)) AzalProps.PROPS.draw(u, v, col, g);
        palm(u, v, -8, -12, 6, col, g);
        palm(u, v, 9, 11, 7, col, g);
    }

    private static final class AzalProps {
        static final TownDetail.Props PROPS = new TownDetail.Props(azalProps());
    }

    private static List<TownDetail.Prop> azalProps() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, 0, 0, 2, SEED + 31));
        p.add(new TownDetail.Prop(TownDetail.Type.WATCH_FIRE, 10, -6, 0, SEED + 32));
        p.add(new TownDetail.Prop(TownDetail.Type.WATCH_FIRE, -11, 6, 0, SEED + 33));
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, -6, -8, 2, SEED + 34));
        p.add(new TownDetail.Prop(TownDetail.Type.CRATES, 7, 7, 0, SEED + 35));
        return p;
    }

    // ---- 風の塔の村ハワ

    public static final int CISTERN_U = 0, CISTERN_V = -8, CISTERN_R = 7;

    private static void hawa(int u, int v, BlockState[] col, int g) {
        int k = Math.floorMod(Noise.hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), SEED + 41), 20);
        col[g] = k < 10 ? SAND : k < 14 ? SANDSTONE : k < 17 ? COARSE : PACKED_MUD;
        if (road(u, v) || Math.abs(u) <= 6 && Math.abs(v - 14) <= 5) paved(u, v, col, g);
        // 貯水槽(丸屋根、中に池、南に戸口と灯り)
        double d = Math.hypot(u - CISTERN_U, v - CISTERN_V);
        if (d <= CISTERN_R + 0.5) {
            col[g] = d < CISTERN_R - 2.5 ? WATER : SMOOTH;
            if (d < CISTERN_R - 2.5) col[g - 1] = SANDSTONE;
            for (int y = 1; y <= 3; y++) if (d > CISTERN_R - 0.7) col[g + y] = adobe(u, v, y);
            dome(u, v, CISTERN_U, CISTERN_V, CISTERN_R + 0.4, col, g + 3, SMOOTH, LANTERN);
            if (Math.abs(u - CISTERN_U) <= 0 && v > CISTERN_V && d > CISTERN_R - 1.5) {
                col[g + 1] = AIR;
                col[g + 2] = AIR;
                col[g + 3] = CHISELED;
            }
            if (u == CISTERN_U + 3 && v == CISTERN_V) col[g + 4] = HANGING;
            return;
        }
        // 貯水槽の四方の風の塔
        for (int[] w : new int[][] {{-9, -16}, {9, -16}, {-9, 0}, {9, 0}}) if (windTower(u, v, w[0], w[1], 0, 16, col, g)) return;
        // 地下水路の井戸穴の列(北の外から)
        for (int i = 0; i < 4; i++) {
            int wu = -5 - i * 2, wv = -20 - i * 6;
            double dw = Math.hypot(u - wu, v - wv);
            if (dw <= 2.3) {
                if (dw < 0.7) {
                    for (int y = -5; y <= 0; y++) col[g + y] = y == -5 ? WATER : AIR;
                    col[g - 6] = SANDSTONE;
                } else col[g + 1] = dw < 1.6 ? PACKED_MUD : AIR;
                if (dw >= 1.6) col[g] = COARSE;
                return;
            }
        }
        if (nearPlan(HAWA, u, v, 0)) return;
        if (!nearPlan(HAWA, u, v, 1)) HawaProps.PROPS.draw(u, v, col, g);
        palm(u, v, -20, 14, 6, col, g);
        palm(u, v, 22, 16, 6, col, g);
    }

    /** 風の塔(3×3、base から top まで。上の 4 段に縦の切り込み、上に平らな笠)。描いたら true。 */
    private static boolean windTower(int u, int v, int wu, int wv, int base, int top, BlockState[] col, int g) {
        int du = u - wu, dv = v - wv;
        if (Math.abs(du) > 1 || Math.abs(dv) > 1) return false;
        boolean mid = du == 0 && dv == 0;
        for (int y = base + 1; y <= top; y++) {
            BlockState s = adobe(u, v, y);
            if (mid) s = y > top - 5 ? AIR : (base == 0 ? AIR : s);
            else if (y > top - 5 && y < top && (du == 0 || dv == 0)) s = JUNGLE_FENCE;
            if (y == top - 6 && !mid) s = tile(u, v);
            col[g + y] = s;
        }
        col[g + top + 1] = CUT;
        if (!mid && Math.floorMod(du + dv, 2) == 0) col[g + top + 2] = SMOOTH;
        if (base == 0 && !mid) for (int y = 1; y <= 2; y++) if (du == 0 || dv == 0) col[g + y] = adobe(u, v, y);
        if (base == 0 && mid) col[g + 1] = AIR;
        return true;
    }

    private static final class HawaProps {
        static final TownDetail.Props PROPS = new TownDetail.Props(hawaProps());
    }

    private static List<TownDetail.Prop> hawaProps() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, -5, 19, 0, SEED + 51));
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, 5, 10, 2, SEED + 52));
        p.add(new TownDetail.Prop(TownDetail.Type.CRATES, 7, 18, 1, SEED + 53));
        p.add(new TownDetail.Prop(TownDetail.Type.CART, -26, 18, 0, SEED + 54));
        return p;
    }

    // ---- 発掘の野営セルカ

    /** 掘り下げた所(u −10〜10、v DIG_V1(北の門)〜DIG_V0)、深さ、大階段の幅、門の v。 */
    public static final int DIG_V0 = -14, DIG_V1 = -34, DIG_D = 6, DIG_GATE_V = -35, DIG_HALF = 10;

    private static void selka(int u, int v, BlockState[] col, int g) {
        for (int y = -DIG_D - 3; y < 0; y++) col[g + y] = (y + 20) % 2 == 0 ? SANDSTONE : (y % 3 == 0 ? TERRACOTTA : RED_SANDSTONE);
        int k = Math.floorMod(Noise.hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), SEED + 61), 20);
        col[g] = k < 14 ? SAND : k < 17 ? GRAVEL : COARSE;
        if (road(u, v) && v > DIG_V0) col[g] = COARSE;
        int floor = g - DIG_D;
        // 掘り下げた所(北へ大階段で下りる)
        if (Math.abs(u) <= DIG_HALF && v <= DIG_V0 && v >= DIG_V1) {
            int depth = Math.min(DIG_D, DIG_V0 - v + 1);
            boolean stairs = Math.abs(u) <= 3;
            int f = stairs ? g - depth : floor;
            for (int y = f + 1; y <= g; y++) col[y] = AIR;
            col[f] = stairs && depth < DIG_D ? stair(Direction.SOUTH) : (rnd(u, v, 63, 4) == 0 ? GRAVEL : SANDSTONE);
            if (stairs && depth < DIG_D) col[f - 1] = SANDSTONE;
            // 崩れた柱(底の東西に 2 列)
            if (Math.abs(u) == 7 && Math.floorMod(v, 5) == 0 && v < DIG_V0 - 6) {
                int hgt = 2 + rnd(u, v, 65, 5);
                for (int y = 1; y <= hgt; y++) col[f + y] = QUARTZ_PILLAR;
                col[f + hgt + 1] = rnd(u, v, 66, 2) == 0 ? CHISELED : AIR;
            }
            // 倒れた柱(横たわる)
            if (u >= -6 && u <= -4 && v == DIG_V1 + 4) col[f + 1] = Blocks.QUARTZ_PILLAR.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
            if (u == 5 && v == DIG_V1 + 6) col[f + 1] = CHISELED;
            return;
        }
        // 掘った所の縁の足場(柵と板)と、下りる梯子
        if (Math.abs(u) <= DIG_HALF + 1 && v <= DIG_V0 + 1 && v >= DIG_V1 - 1 && (Math.abs(u) == DIG_HALF + 1 || v == DIG_V0 + 1 && Math.abs(u) > 3)) {
            if (Math.floorMod(u + v, 4) == 0) for (int y = 1; y <= 2; y++) col[g + y] = FENCE;
            if (Math.floorMod(u + v, 4) == 0) col[g + 3] = LANTERN;
            return;
        }
        // 古代の門の面(北の壁、高さは地上まで + 4): 5 幅の封じた門(黒い石)、上に硬貨の紋、両脇に柱
        if (Math.abs(u) <= DIG_HALF + 1 && v == DIG_GATE_V) {
            for (int y = floor + 1; y <= g + 4; y++) col[y] = (y - floor) % 4 == 0 ? CUT_RED : SMOOTH_RED;
            // 門は開いた(遺跡の扉。依頼者の決定 2026-11-14: 奥は願いの大祭殿 WishShrineLayout)。上は黒い石の楣
            if (Math.abs(u) <= 2) for (int y = floor + 1; y <= floor + 6; y++) col[y] = y <= floor + 4 ? AIR : BLACKSTONE_BRICKS;
            if (Math.abs(u) == 4) for (int y = floor + 1; y <= g + 5; y++) col[y] = QUARTZ_PILLAR;
            // 紋(金の輪と器。門の上の真ん中)
            int cy = floor + 9;
            for (int y = cy - 4; y <= cy + 4; y++) {
                double dd = Math.hypot(u, y - cy);
                if (dd >= 2.5 && dd <= 3.5) col[y] = GOLD;
                else if (dd < 2.5) col[y] = BROWN_TC;
            }
            if (u == 0) col[cy - 2] = RAW_GOLD;
            if (Math.abs(u) <= 1) col[cy - 1] = RAW_GOLD;
            if (Math.abs(u) == 1) col[cy] = RAW_GOLD;
            return;
        }
        if (nearPlan(SELKA, u, v, 0)) return;
        if (!nearPlan(SELKA, u, v, 1)) SelkaProps.PROPS.draw(u, v, col, g);
        palm(u, v, 30, -6, 6, col, g);
    }

    private static final class SelkaProps {
        static final TownDetail.Props PROPS = new TownDetail.Props(selkaProps());
    }

    private static List<TownDetail.Prop> selkaProps() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.CRATES, -8, 10, 0, SEED + 71));
        p.add(new TownDetail.Prop(TownDetail.Type.CRATES, 8, 12, 2, SEED + 72));
        p.add(new TownDetail.Prop(TownDetail.Type.CART, -12, -8, 1, SEED + 73));
        p.add(new TownDetail.Prop(TownDetail.Type.WATCH_FIRE, 6, 26, 0, SEED + 74));
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, 5, 14, 2, SEED + 75));
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, -6, 28, 2, SEED + 76));
        return p;
    }

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        for (TownPlan p : PLANS.values()) out.addAll(p.blocks());
        return out;
    }
}
