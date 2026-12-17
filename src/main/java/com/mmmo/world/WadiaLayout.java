package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * カルム荒野の崖の町ワディア(P4。純関数。依頼者の決定 2026-11-14: 町 3「崖の町」(参考 メサ・ヴェルデの断崖の家)、配置は任された。
 * 依頼者の資料の段々の日干し煉瓦の家も使う)。
 * 北は縞の台地の崖(高さ 32)。崖の真ん中に大きな岩陰(半楕円、奥ほど天井が低い)。岩陰の中に石積みの部屋・丸い塔・四角い塔とギルドの館、前に屋根のある丸い儀式の部屋(キヴァ)2 つ。
 * 南は広場(転移地点)を挟んで、東西に段々の日干し煉瓦の家の群れ(6 マスの部屋の格子、崖の側ほど高い 1〜4 段、梯子・梁の端・煙突)。
 * 座標は町の中心からの (u, v)。北 = −v。
 * 作り直し(依頼者の指示 2026-11-18): 建物(段々の家の部屋・店・宿・鍛冶屋・岩陰のギルドの館と塔と部屋)と通りの灯りは tools/gen_calm_towns.py が書く型({@link #PLAN})。
 */
public final class WadiaLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("wadia");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    public static final int R = 62;
    /** 崖の前の線(v)、崖の高さ、岩陰の半幅・奥行き・前の天井の高さ・奥の天井の高さ。 */
    public static final int CLIFF_V = -24, CLIFF_TOP = 32, ALC_W = 24, ALC_D = 14, ALC_H = 13, ALC_H_BACK = 5;
    /** 転移地点と、東西の通りの v、広場の半幅。 */
    public static final int LODE_U = 0, LODE_V = 26, EW_V = 26, STREET_HALF = 2, PLAZA_HALF = 14;
    /** 東西の大通りの半幅(作り直し 2026-11-18: 2 → 3、7 幅)。 */
    public static final int MAIN_HALF = 3;
    /** 段々の家の部屋の間隔と、群れの範囲(西の群れの u と、両方の v)。 */
    public static final int PITCH = 6, BLOCK_U0 = -58, BLOCK_U1 = -16, BLOCK_V0 = -14, BLOCK_V1 = 22;

    private static final int SEED = WorldShape.SEED + 2500;

    /** 建物と通りの灯り(作り直し 2026-11-18: tools/gen_calm_towns.py が書く wadia_*.stamp と wadia.json)。 */
    public static final TownPlan PLAN = new TownPlan("wadia", CX, CZ, G);

    /** 型の建物の足元(縁 m を含む)か。 */
    public static boolean nearPlan(int u, int v, int m) {
        for (Town1.B b : PLAN.buildings) if (u >= b.u0() - m && u <= b.u1() + m && v >= b.v0() - m && v <= b.v1() + m) return true;
        return false;
    }

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 崖と岩陰

    /** 岩陰の中か(半楕円)。 */
    public static boolean alcove(int u, int v) {
        if (v > CLIFF_V) return false;
        double e = (u / (double) ALC_W) * (u / (double) ALC_W) + ((v - CLIFF_V) / (double) ALC_D) * ((v - CLIFF_V) / (double) ALC_D);
        return e < 1;
    }

    /** 岩陰の天井の高さ(前が高く、奥が低い)。 */
    public static int ceiling(int u, int v) {
        double f = Math.min(1, (CLIFF_V - v) / (double) ALC_D);
        return (int) Math.round(ALC_H - (ALC_H - ALC_H_BACK) * f);
    }

    /** 崖の高さ(G から。崖でない所は 0)。町の縁に向けて下げる。 */
    public static int cliff(int u, int v) {
        if (v > CLIFF_V + (int) Math.round(Noise.value(u / 6.0, 0, SEED + 21) * 2)) return 0;
        double d = Math.hypot(u, v);
        double fade = Math.max(0, Math.min(1, (R - d) / 8));
        return (int) Math.round(CLIFF_TOP * fade);
    }

    /** 通り(石を敷く所)と広場。 */
    public static boolean street(int u, int v) {
        if (Math.abs(v - EW_V) <= MAIN_HALF) return true;
        return Math.abs(u) <= PLAZA_HALF && v > CLIFF_V && v <= EW_V + STREET_HALF + 6;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), SAND = of(Blocks.SAND), RED_SAND = of(Blocks.RED_SAND), SANDSTONE = of(Blocks.SANDSTONE),
            SMOOTH = of(Blocks.SMOOTH_SANDSTONE), CUT = of(Blocks.CUT_SANDSTONE), CHISELED = of(Blocks.CHISELED_SANDSTONE), RED_SANDSTONE = of(Blocks.RED_SANDSTONE),
            SMOOTH_RED = of(Blocks.SMOOTH_RED_SANDSTONE), TERRACOTTA = of(Blocks.TERRACOTTA), ORANGE_TC = of(Blocks.ORANGE_TERRACOTTA),
            YELLOW_TC = of(Blocks.YELLOW_TERRACOTTA), WHITE_TC = of(Blocks.WHITE_TERRACOTTA), RED_TC = of(Blocks.RED_TERRACOTTA), BROWN_TC = of(Blocks.BROWN_TERRACOTTA),
            LIGHT_GRAY_TC = of(Blocks.LIGHT_GRAY_TERRACOTTA), MUD_BRICKS = of(Blocks.MUD_BRICKS), PACKED_MUD = of(Blocks.PACKED_MUD), COARSE = of(Blocks.COARSE_DIRT),
            POLISHED_ANDESITE = of(Blocks.POLISHED_ANDESITE), SMOOTH_STONE = of(Blocks.SMOOTH_STONE), SPRUCE = of(Blocks.SPRUCE_PLANKS), WINDOW = of(Blocks.BROWN_STAINED_GLASS),
            LANTERN = of(Blocks.LANTERN), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), LODESTONE = of(Blocks.LODESTONE),
            ANVIL = of(Blocks.ANVIL), CAULDRON = of(Blocks.CAULDRON), CACTUS = of(Blocks.CACTUS), DEAD_BUSH = of(Blocks.DEAD_BUSH), FENCE = of(Blocks.SPRUCE_FENCE),
            BLUE_TILE = of(Blocks.BLUE_GLAZED_TERRACOTTA), LIGHT_TILE = of(Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA), CYAN = of(Blocks.CYAN_WOOL), RED = of(Blocks.RED_WOOL);
    /** 縞の台地の層(下から)。 */
    private static final BlockState[] STRATA = {TERRACOTTA, ORANGE_TC, ORANGE_TC, YELLOW_TC, WHITE_TC, RED_TC, TERRACOTTA, BROWN_TC, ORANGE_TC, LIGHT_GRAY_TC,
            RED_TC, ORANGE_TC};

    /** このファイルが使うブロック(WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE,
            Blocks.YELLOW_TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.COARSE_DIRT,
            Blocks.POLISHED_ANDESITE, Blocks.SMOOTH_STONE, Blocks.SPRUCE_PLANKS, Blocks.BROWN_STAINED_GLASS, Blocks.LANTERN, Blocks.ANVIL, Blocks.CAULDRON,
            Blocks.CACTUS, Blocks.DEAD_BUSH, Blocks.SPRUCE_FENCE, Blocks.BLUE_GLAZED_TERRACOTTA, Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA, Blocks.CYAN_WOOL,
            Blocks.RED_WOOL, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_DOOR, Blocks.LADDER, Blocks.RED_SAND, Blocks.SAND);

    private static Direction dir(int d) {
        return switch (d) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    private static BlockState door(Direction facing, boolean upper) {
        return Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static int rnd(int u, int v, int salt, int n) {
        return Math.floorMod(Noise.hash(u, v, SEED + salt), n);
    }

    /** 日干し煉瓦の壁(段々の家): 砂岩の 3 種に、所々橙のテラコッタの継ぎ。 */
    private static BlockState adobe(int u, int v, int y) {
        int k = rnd(u * 13 + y, v * 7 - y, 31, 20);
        return k < 10 ? SMOOTH : k < 15 ? SANDSTONE : k < 18 ? CUT : ORANGE_TC;
    }

    /** 石積み(岩陰の部屋): 赤い砂岩と砂岩の切り石。 */
    private static BlockState masonry(int u, int v, int y) {
        int k = rnd(u * 11 + y, v * 5 + y, 33, 20);
        return k < 7 ? CUT : k < 12 ? SANDSTONE : k < 16 ? SMOOTH_RED : k < 19 ? RED_SANDSTONE : TERRACOTTA;
    }

    private static BlockState strata(int u, int v, int y) {
        int off = (int) Math.round(Noise.value(u / 17.0, v / 17.0, SEED + 23) * 2);
        return STRATA[Math.floorMod(y / 3 + off, STRATA.length)];
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 44); i++) col[i] = AIR;
        for (int i = g - 4; i < g; i++) col[i] = SANDSTONE;
        int k = Math.floorMod(Noise.hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), SEED + 3), 20);
        col[g] = k < 10 ? RED_SAND : k < 15 ? SAND : k < 18 ? COARSE : TERRACOTTA;
        if (street(u, v)) {
            int s = rnd(u, v, 1, 20);
            col[g] = s < 10 ? SMOOTH : s < 15 ? CUT : SANDSTONE;
        }
        // 崖(岩陰の中は天井から上だけ)
        int top = cliff(u, v);
        if (top > 0) {
            int from = alcove(u, v) ? ceiling(u, v) : 1;
            for (int y = from; y <= top; y++) col[g + y] = strata(u, v, y);
            if (!alcove(u, v)) return;
            col[g] = rnd(u, v, 41, 4) == 0 ? COARSE : SANDSTONE;
        }
        if (u == LODE_U && v == LODE_V) {
            col[g + 1] = LODESTONE;
            return;
        }
        PLAN.apply(x, z, col);
        if (!nearPlan(u, v, 0)) {
            kiva(u, v, col, g);
            Detail.PROPS.draw(u, v, col, g);
            if (cactus(u, v) && !street(u, v) && free(u, v) && col[g + 1].isAir()) {
                col[g] = SAND;
                col[g + 1] = rnd(u, v, 92, 3) == 0 ? DEAD_BUSH : CACTUS;
                if (col[g + 1] == CACTUS && rnd(u, v, 93, 2) == 0) col[g + 2] = CACTUS;
            }
        }
        // 岩陰の天井は建物の上にかぶせる(天井より上の壁は岩)
        if (alcove(u, v)) for (int y = ceiling(u, v); y <= top; y++) col[g + y] = strata(u, v, y);
    }

    /** 屋根のある丸い儀式の部屋(キヴァ): 床と同じ高さの石の円、真ん中に梯子の口(梯子が 2 段突き出る)。 */
    private static final int[][] KIVAS = {{-8, -21}, {8, -21}};

    private static void kiva(int u, int v, BlockState[] col, int g) {
        for (int[] kv : KIVAS) {
            double d = Math.hypot(u - kv[0], v - kv[1]);
            if (d > 3.5) continue;
            col[g] = d > 2.5 ? CUT : d > 0.5 ? SMOOTH_STONE : POLISHED_ANDESITE;
            if (d <= 0.5) {
                col[g + 1] = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH);
                col[g + 2] = FENCE;
            }
        }
    }

    // ---- 物

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static boolean free(int u, int v) {
        if (Math.hypot(u, v) > R - 6 || cliff(u, v) > 0 && !alcove(u, v) || Math.abs(v - EW_V) <= MAIN_HALF) return false;
        if (Math.abs(u - LODE_U) <= 4 && Math.abs(v - LODE_V) <= 4) return false;
        if (nearPlan(u, v, 2)) return false;
        for (int[] k : KIVAS) if (Math.hypot(u - k[0], v - k[1]) < 5) return false;
        return true;
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, LODE_U + 4, LODE_V - 5, 2, SEED + 81));
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, LODE_U, LODE_V - 12, 2, SEED + 82));
        TownDetail.Type[] kinds = {TownDetail.Type.STALL, TownDetail.Type.CRATES, TownDetail.Type.CART, TownDetail.Type.BENCH, TownDetail.Type.POST_LAMP,
                TownDetail.Type.STALL, TownDetail.Type.CRATES};
        TownDetail.fill(p, R - 6, 7, SEED + 83, WadiaLayout::free, kinds);
        return p;
    }

    /** 広場の縁のサボテンと枯れ草(物の後に、空いた砂の所へ)。 */
    static boolean cactus(int u, int v) {
        return rnd(u, v, 91, 37) == 0;
    }

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }
}
