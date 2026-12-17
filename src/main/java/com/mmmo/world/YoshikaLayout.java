package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * ノクト湿地の葦の町ヨシカ(P4。純関数。町割り A「岸と浮き島」: 依頼者の決定 2026-11-14)。
 * 西の陸が町の本体: 広場(転移地点)の北に葦のアーチの大集会所(ギルド)、南に宿(同じ型の小さい物)、西に泥レンガの鍛冶屋と雑貨屋、
 * 家は葦の弓形の小屋と泥レンガに葦の屋根の家。東は湖で、葦の浮き島 4 つを葦の土手道で結ぶ(真ん中の島に物見の塔は東の端の島)。
 * 参考: イラクの湿地の民の葦の集会所ムディーフ(葦の束の柱とアーチに筵、入口は低く扉は無い)、ウロスの浮き島(葦の根の塊の上に葦を重ねる。島に物見の塔)。
 * 座標は町の中心からの (u, v)。北 = −v。地面の高さは G(水面の 3 つ上)。浮き島の上は水面の 1 つ上。
 */
public final class YoshikaLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("yoshika");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    public static final int R = 62;
    private static final double HOUSE_R = 57;
    /** 広場と転移地点、南北の通り(|u − ST_U| ≤ 2)、東西の通り(|v − ST_V| ≤ 2)。 */
    public static final int SQ_U0 = -22, SQ_U1 = -6, SQ_V0 = -6, SQ_V1 = 10, LODE_U = -14, LODE_V = 2, ST_U = -14, ST_V = 2;
    /** 横道(v)と縦道(u)。 */
    private static final int[] LANES_V = {-36, 36};
    private static final int LANE_U = -46;
    /** 浮き島(中心と半径)と土手道(東西は v = ST_V ± 1、南北は u = CAUSE_U ± 1)。 */
    public static final int[][] ISLANDS = {{34, 2, 8}, {32, -26, 6}, {32, 28, 6}, {51, 2, 5}};
    public static final int CAUSE_U = 32;

    private static final int SEED = WorldShape.SEED + 3300;

    public enum Kind { HOUSE, FACILITY }

    /** 型: 葦のアーチの集会所(ムディーフ)、葦の弓形の小屋、泥レンガに葦の屋根。 */
    public enum Style { VAULT, HUT, MUD }

    /** 建物: 範囲・高さ h(アーチは天井の高さ、泥レンガは壁の高さ)・扉の向き・床の高さ(地面から。浮き島は −2)・材の乱数。 */
    public record Building(String id, Kind kind, Style style, int u0, int v0, int u1, int v1, int h, int door, int floor, int variant) {
        public boolean foot(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }

        boolean ring(int u, int v) {
            return u >= u0 - 1 && u <= u1 + 1 && v >= v0 - 1 && v <= v1 + 1;
        }

        public int[] center() {
            return new int[] {(u0 + u1) / 2, (v0 + v1) / 2};
        }

        public int[] doorCell() {
            int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
            return switch (door) {
                case 0 -> new int[] {mu, v0};
                case 1 -> new int[] {u1, mv};
                case 2 -> new int[] {mu, v1};
                default -> new int[] {u0, mv};
            };
        }

        /** アーチの棟の向き(扉が北か南なら v に沿う)。 */
        boolean alongV() {
            return door % 2 == 0;
        }
    }

    public static final List<Building> BUILDINGS = new ArrayList<>();

    static {
        buildings();
    }

    private YoshikaLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 湖と島

    /** 湖の岸の u(これより東が湖)。 */
    public static double shore(int v) {
        return 15 + 4 * Math.sin(v / 11.0) + 2 * Math.sin(v / 4.3 + 1);
    }

    public static boolean lake(int u, int v) {
        return u > shore(v);
    }

    /** 浮き島の番号(無ければ −1)。 */
    static int island(int u, int v) {
        for (int i = 0; i < ISLANDS.length; i++) {
            int[] s = ISLANDS[i];
            double r = s[2] + 1.2 * Math.sin(Math.atan2(v - s[1], u - s[0]) * 3 + i);
            if (Math.hypot(u - s[0], v - s[1]) <= r) return i;
        }
        return -1;
    }

    static boolean causeway(int u, int v) {
        if (!lake(u, v)) return false;
        if (Math.abs(v - ST_V) <= 1 && u <= ISLANDS[3][0]) return true;
        return Math.abs(u - CAUSE_U) <= 1 && v >= ISLANDS[1][1] && v <= ISLANDS[2][1];
    }

    // ---- 間取り

    private static Building rect(String id, Kind kind, Style style, int u0, int v0, int u1, int v1, int h, int door, int salt) {
        return new Building(id, kind, style, u0, v0, u1, v1, h, door, 0, Noise.hash(salt, u0 * 31 + v0, SEED));
    }

    private static void buildings() {
        List<Building> b = BUILDINGS;
        // 施設: 北 = ギルド(大集会所。入口は南の広場へ)、南 = 宿、西 = 鍛冶屋と雑貨屋
        b.add(rect("guild", Kind.FACILITY, Style.VAULT, -21, -32, -7, -9, 11, 2, 1));
        b.add(rect("inn", Kind.FACILITY, Style.VAULT, -21, 13, -7, 30, 9, 0, 2));
        b.add(rect("smith", Kind.FACILITY, Style.MUD, -40, -8, -30, 0, 5, 1, 3));
        b.add(rect("general", Kind.FACILITY, Style.MUD, -40, 4, -30, 12, 5, 1, 4));
        // 浮き島の小屋(床は島の上 = 地面の 2 つ下)
        int n = 0;
        int[][] huts = {{37, -4, 41, 0, 2}, {37, 4, 41, 8, 0}, {28, -30, 31, -26, 1}, {33, -30, 36, -26, 3}, {28, 26, 31, 30, 1}, {33, 26, 36, 30, 3}};
        for (int[] h : huts) {
            int hv = Noise.hash(h[0], h[1], SEED + 5);
            b.add(new Building("isle_" + n++, Kind.HOUSE, Style.HUT, h[0], h[1], h[2], h[3], 4, h[4], -2, hv));
        }
        // 陸の家(葦の小屋と泥レンガの家。扉は一番近い通り)
        n = 0;
        for (int gv = -56; gv <= 56; gv += 3) for (int gu = -56; gu <= 12; gu += 3) {
            int h = Noise.hash(gu, gv, SEED + 11);
            boolean hut = Math.floorMod(h >> 9, 5) < 3;
            int w = hut ? 5 + 2 * Math.floorMod(h, 2) : 6 + Math.floorMod(h, 3), d = 6 + Math.floorMod(h >> 3, 4);
            int u0 = gu - w / 2, v0 = gv - d / 2;
            int door = nearestStreet(u0, v0, u0 + w - 1, v0 + d - 1);
            // 小屋はアーチを扉の向きに通すので、幅を奇数に
            Building fb = new Building("house_" + n, Kind.HOUSE, hut ? Style.HUT : Style.MUD, u0, v0, u0 + w - 1, v0 + d - 1, hut ? 5 : 4 + Math.floorMod(h >> 6, 2), door, 0, h);
            if (fits(fb)) {
                b.add(fb);
                n++;
            }
        }
    }

    private static int nearestStreet(int u0, int v0, int u1, int v1) {
        int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2, best = 0, bestD = Integer.MAX_VALUE;
        int[][] from = {{mu, v0 - 1, 0, -1}, {u1 + 1, mv, 1, 0}, {mu, v1 + 1, 0, 1}, {u0 - 1, mv, -1, 0}};
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k <= 14; k++) {
                if (street(from[i][0] + from[i][2] * k, from[i][1] + from[i][3] * k)) {
                    if (k < bestD) {
                        bestD = k;
                        best = i;
                    }
                    break;
                }
            }
        }
        return best;
    }

    private static boolean fits(Building b) {
        for (int u = b.u0() - 1; u <= b.u1() + 1; u++) for (int v = b.v0() - 1; v <= b.v1() + 1; v++) {
            if (Math.hypot(u, v) > HOUSE_R) return false;
            if (u > shore(v) - 4) return false;
            if (street(u, v)) return false;
        }
        for (Building o : BUILDINGS) {
            if (b.u0() - 2 <= o.u1() && b.u1() + 2 >= o.u0() && b.v0() - 2 <= o.v1() && b.v1() + 2 >= o.v0()) return false;
        }
        return true;
    }

    /** 陸の通り(広場・南北の通り・東西の通り・横道・縦道・岸の道)。 */
    static boolean street(int u, int v) {
        if (lake(u, v)) return false;
        if (u >= SQ_U0 && u <= SQ_U1 && v >= SQ_V0 && v <= SQ_V1) return true;
        if (Math.abs(u - ST_U) <= 2 || Math.abs(v - ST_V) <= 2) return true;
        for (int lv : LANES_V) if (Math.abs(v - lv) <= 1) return true;
        if (Math.abs(u - LANE_U) <= 1) return true;
        return u > shore(v) - 3;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), MUD = of(Blocks.MUD), PACKED_MUD = of(Blocks.PACKED_MUD),
            MUD_BRICKS = of(Blocks.MUD_BRICKS), HAY = of(Blocks.HAY_BLOCK), BAMBOO = of(Blocks.BAMBOO_BLOCK), STRIPPED_BAMBOO = of(Blocks.STRIPPED_BAMBOO_BLOCK),
            BAMBOO_PLANKS = of(Blocks.BAMBOO_PLANKS), MOSAIC = of(Blocks.BAMBOO_MOSAIC), BAMBOO_FENCE = of(Blocks.BAMBOO_FENCE), REED = of(Blocks.SUGAR_CANE),
            LANTERN = of(Blocks.LANTERN), SOUL_LANTERN = of(Blocks.SOUL_LANTERN), HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            LODESTONE = of(Blocks.LODESTONE), GLASS = of(Blocks.GLASS), ANVIL = of(Blocks.ANVIL), CAULDRON = of(Blocks.CAULDRON), MAGMA = of(Blocks.MAGMA_BLOCK),
            IRON_BARS = of(Blocks.IRON_BARS), MOSS = of(Blocks.MOSS_BLOCK), MOSS_CARPET = of(Blocks.MOSS_CARPET), LILY = of(Blocks.LILY_PAD),
            SHORT_GRASS = of(Blocks.SHORT_GRASS), BLUE_ORCHID = of(Blocks.BLUE_ORCHID), COARSE = of(Blocks.COARSE_DIRT), ROOTED = of(Blocks.ROOTED_DIRT),
            MUDDY_ROOTS = of(Blocks.MUDDY_MANGROVE_ROOTS), WHITE_WOOL = of(Blocks.WHITE_WOOL), YELLOW_WOOL = of(Blocks.YELLOW_WOOL),
            MOSAIC_SLAB = Blocks.BAMBOO_MOSAIC_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            HAY_SLAB_LIKE = Blocks.BAMBOO_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.MUD, Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.HAY_BLOCK, Blocks.BAMBOO_BLOCK,
            Blocks.STRIPPED_BAMBOO_BLOCK, Blocks.BAMBOO_PLANKS, Blocks.BAMBOO_MOSAIC, Blocks.BAMBOO_FENCE, Blocks.SUGAR_CANE, Blocks.LANTERN, Blocks.SOUL_LANTERN,
            Blocks.LODESTONE, Blocks.GLASS, Blocks.ANVIL, Blocks.CAULDRON, Blocks.MAGMA_BLOCK, Blocks.IRON_BARS, Blocks.MOSS_BLOCK, Blocks.MOSS_CARPET,
            Blocks.LILY_PAD, Blocks.SHORT_GRASS, Blocks.BLUE_ORCHID, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.MUDDY_MANGROVE_ROOTS, Blocks.WHITE_WOOL,
            Blocks.YELLOW_WOOL, Blocks.BAMBOO_MOSAIC_SLAB, Blocks.BAMBOO_SLAB, Blocks.BAMBOO_MOSAIC_STAIRS, Blocks.BAMBOO_STAIRS, Blocks.MUD_BRICK_STAIRS,
            Blocks.MUD_BRICK_SLAB, Blocks.BAMBOO_DOOR);

    private static BlockState stair(Block b, Direction facing, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState axis(BlockState s, Direction.Axis a) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, a) : s;
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static Direction dir(int door) {
        return switch (door) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y, sea = WorldShape.SEA - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 30); i++) col[i] = AIR;
        if (lake(u, v)) {
            lakeColumn(x, z, u, v, col, g, sea);
            for (Building b : BUILDINGS) if (b.floor() < 0 && b.ring(u, v)) building(b, u, v, col, g + b.floor());
            for (Building b : BUILDINGS) {
                if (b.floor() >= 0 || !b.foot(u, v) || u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1()) continue;
                TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), TownDetail.Role.HOUSE, SEED + 50, u, v, col, g + b.floor());
                TownDetail.furnishSmall(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), null, u, v, col, g + b.floor());   // 作り直し 2026-11-19: 足しと灯り
                TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g + b.floor());
            }
            return;
        }
        ground(x, z, u, v, col, g);
        if (u == LODE_U && v == LODE_V) {
            col[g + 1] = LODESTONE;
            return;
        }
        // 岸から土手道へ下りる段
        if (Math.abs(v - ST_V) <= 1 && u > shore(v) - 2) {
            col[g] = AIR;
            col[g - 1] = stair(Blocks.BAMBOO_MOSAIC_STAIRS, Direction.WEST, false);
            col[g - 2] = MOSAIC;
            return;
        }
        boolean inside = false;
        for (Building b : BUILDINGS) if (b.floor() >= 0 && b.ring(u, v)) building(b, u, v, col, g);
        for (Building b : BUILDINGS) if (b.floor() >= 0 && b.ring(u, v)) signFor(b, u, v, col, g);
        for (Building b : BUILDINGS) {
            if (b.floor() < 0 || !b.foot(u, v)) continue;
            inside = true;
            if (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1()) continue;
            TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), role(b), SEED + 50, u, v, col, g);
            TownDetail.furnishSmall(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), null, u, v, col, g);   // 作り直し 2026-11-19: 足しと灯り
            TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g);
        }
        if (inside) return;
        for (Building b : BUILDINGS) if (b.ring(u, v)) return;
        if (lamp(u, v)) {
            col[g + 1] = BAMBOO;
            col[g + 2] = BAMBOO_FENCE;
            col[g + 3] = BAMBOO_FENCE;
            col[g + 4] = LANTERN;
            return;
        }
        // 岸の葦
        if (u > shore(v) - 3 && !street(u, v) && Noise.rand01(x, z, SEED + 15) < 0.5) {
            for (int i = 1; i <= 2 + (int) (Noise.rand01(z, x, SEED + 16) * 2); i++) col[g + i] = REED;
            col[g] = MUD;
            return;
        }
        Detail.PROPS.draw(u, v, col, g);
    }

    private static TownDetail.Role role(Building b) {
        return switch (b.id()) {
            case "guild" -> TownDetail.Role.GUILD;
            case "inn" -> TownDetail.Role.INN;
            case "general" -> TownDetail.Role.SHOP;
            case "smith" -> TownDetail.Role.SMITH;
            default -> Math.floorMod(b.variant() >> 9, 4) == 0 ? TownDetail.Role.SHOP : TownDetail.Role.HOUSE;
        };
    }

    private static boolean lamp(int u, int v) {
        if (Math.abs(u - ST_U) == 3 && Math.floorMod(v, 10) == 5) return true;
        if (Math.abs(v - ST_V) == 3 && Math.floorMod(u, 10) == 5) return true;
        return (u == SQ_U0 - 1 || u == SQ_U1 + 1) && (v == SQ_V0 || v == SQ_V1);
    }

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, SQ_U0 + 3, SQ_V0 + 2, 2, 1));
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, SQ_U1 - 3, SQ_V1 - 3, 0, 2));
        p.add(new TownDetail.Prop(TownDetail.Type.BENCH, SQ_U0 + 2, SQ_V1 - 2, 1, 3));
        TownDetail.Type[] kinds = {TownDetail.Type.NET_RACK, TownDetail.Type.FISH_RACK, TownDetail.Type.HAYSTACK, TownDetail.Type.LAUNDRY,
                TownDetail.Type.GARDEN, TownDetail.Type.CRATES, TownDetail.Type.HAYSTACK, TownDetail.Type.NET_RACK};
        TownDetail.fill(p, (int) HOUSE_R, 6, SEED + 63, YoshikaLayout::free, kinds);
        return p;
    }

    private static boolean free(int u, int v) {
        if (Math.hypot(u, v) > HOUSE_R || u > shore(v) - 4 || street(u, v) || lamp(u, v)) return false;
        for (Building b : BUILDINGS) if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
        return true;
    }

    private static void ground(int x, int z, int u, int v, BlockState[] col, int g) {
        col[g - 1] = PACKED_MUD;
        if (u >= SQ_U0 && u <= SQ_U1 && v >= SQ_V0 && v <= SQ_V1) {
            // 広場: 葦の筵を敷いたような竹の板と、縁は泥レンガ
            boolean edge = u == SQ_U0 || u == SQ_U1 || v == SQ_V0 || v == SQ_V1;
            col[g] = edge ? MUD_BRICKS : Math.floorMod(u + v, 4) < 2 ? MOSAIC : PACKED_MUD;
            return;
        }
        if (street(u, v)) {
            double q = Noise.rand01(x, z, SEED + 20);
            col[g] = q < 0.45 ? PACKED_MUD : q < 0.75 ? TownDetail.path(x, z, SEED + 21) : q < 0.9 ? MUD_BRICKS : COARSE;
            return;
        }
        double q = Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 22);
        col[g] = q < 0.3 ? MUD : q < 0.45 ? ROOTED : q < 0.7 ? TownDetail.grass(x, z, SEED + 23) : q < 0.85 ? MOSS : COARSE;
        if (col[g] == MOSS && Noise.rand01(x, z, SEED + 24) < 0.1) col[g + 1] = BLUE_ORCHID;
    }

    /** 湖の列: 浅い水、浮き島(葦の根の塊の上に葦を重ねた床)、土手道(竹の板)、葦の茂み、舟。 */
    private static void lakeColumn(int x, int z, int u, int v, BlockState[] col, int g, int sea) {
        col[sea - 3] = MUD;
        for (int i = sea - 2; i <= sea; i++) col[i] = WATER;
        for (int i = sea + 1; i <= g; i++) col[i] = AIR;
        int isl = island(u, v);
        if (isl >= 0) {
            col[sea - 1] = MUDDY_ROOTS;
            col[sea] = HAY;
            col[sea + 1] = Noise.rand01(x, z, SEED + 30) < 0.15 ? MOSS : HAY;
            if (Noise.rand01(x, z, SEED + 31) < 0.08) col[sea + 2] = MOSS_CARPET;
            watchtower(u, v, col, sea + 1);
            return;
        }
        if (causeway(u, v)) {
            // 葦の束の土手道(竹の寄木、縁に竹の柵、ところどころ灯り)
            boolean ew = Math.abs(v - ST_V) <= 1 && !(Math.abs(u - CAUSE_U) <= 1);
            int off = ew ? v - ST_V : u - CAUSE_U;
            col[sea] = MUDDY_ROOTS;
            col[sea + 1] = Math.abs(off) == 1 ? STRIPPED_BAMBOO : MOSAIC;
            if (Math.abs(off) == 1) {
                int a = ew ? u : v;
                if (Math.floorMod(a, 6) == 0) {
                    col[sea + 2] = BAMBOO_FENCE;
                    col[sea + 3] = BAMBOO_FENCE;
                    col[sea + 4] = LANTERN;
                } else col[sea + 2] = Math.floorMod(a, 2) == 0 ? BAMBOO_FENCE : AIR;
            }
            return;
        }
        // 葦の舟(浮き島の脇。舳先が反る)
        int[][] boats = {{43, -3}, {43, 8}, {24, -24}, {24, 31}};
        for (int[] b : boats) {
            int du = u - b[0], dv = v - b[1];
            if (Math.abs(du) <= 0 && dv >= 0 && dv <= 4) {
                col[sea + 1] = dv == 0 || dv == 4 ? stair(Blocks.BAMBOO_STAIRS, dv == 0 ? Direction.SOUTH : Direction.NORTH, false) : HAY;
                if (dv == 0 || dv == 4) col[sea + 2] = HAY_SLAB_LIKE;
                return;
            }
        }
        // 岸と島の縁の葦(泥の小さな塚に生える)、睡蓮
        double near = Math.min(u - shore(v), distToIsland(u, v));
        if (near < 3 && Noise.rand01(x, z, SEED + 32) < 0.45) {
            col[sea] = MUD;
            int n = 2 + (int) (Noise.rand01(z, x, SEED + 33) * 2);
            for (int i = 1; i <= n; i++) col[sea + i] = REED;
            return;
        }
        if (Noise.rand01(x, z, SEED + 34) < 0.03) col[sea + 1] = LILY;
        watchtower(u, v, col, sea + 1);
    }

    private static double distToIsland(int u, int v) {
        double best = 99;
        for (int[] s : ISLANDS) best = Math.min(best, Math.hypot(u - s[0], v - s[1]) - s[2]);
        return best;
    }

    /** 物見の塔の中心(東の端の島。4 本柱は水に立つ)。 */
    public static final int TOWER_U = 52, TOWER_V = -2;

    /** 東の端の島の物見の塔(竹の 4 本柱と葦の床、上に葦の屋根と灯り)。 */
    private static void watchtower(int u, int v, BlockState[] col, int base) {
        int tu = TOWER_U, tv = TOWER_V, du = Math.abs(u - tu), dv = Math.abs(v - tv);
        if (du > 2 || dv > 2) return;
        int deck = base + 9;
        if (du == 2 && dv == 2) for (int i = base; i <= deck + 3; i++) col[i] = axis(BAMBOO, Direction.Axis.Y);
        if (du <= 2 && dv <= 2) col[deck] = du == 2 || dv == 2 ? STRIPPED_BAMBOO : MOSAIC_SLAB;
        if ((du == 2) != (dv == 2) && Math.floorMod(u + v, 2) == 0) col[deck + 1] = BAMBOO_FENCE;
        int e = 2 - Math.max(du, dv);
        col[deck + 4 + e] = e == 2 ? HAY : stair(Blocks.BAMBOO_STAIRS, du >= dv ? (u < tu ? Direction.EAST : Direction.WEST) : (v < tv ? Direction.SOUTH : Direction.NORTH), false);
        if (e == 2) {
            col[deck + 7] = BAMBOO_FENCE;
            col[deck + 2] = HANG;
        }
        // 梯子の代わりの竹の柱を斜めに(飾り)
        if (du == 0 && dv == 2 && v > tv) for (int i = base + 1; i < deck; i += 2) col[i] = BAMBOO_FENCE;
    }

    // ---- 建物

    private static boolean doorAt(Building b, int u, int v) {
        int[] c = b.doorCell();
        return u == c[0] && v == c[1];
    }

    private static int pick(Building b, int shift, int n) {
        return Math.floorMod(b.variant() >> shift, n);
    }

    /** アーチの断面の高さ(真ん中からの距離 c、半幅 half、高さ h)。 */
    private static int arch(int c, int half, int h) {
        double t = Math.min(1, Math.abs(c) / (half + 0.5));
        return Math.max(1, (int) Math.round(h * Math.sqrt(1 - t * t)));
    }

    private static void building(Building b, int u, int v, BlockState[] col, int g) {
        boolean foot = b.foot(u, v);
        if (!foot) {
            outside(b, u, v, col, g);
            return;
        }
        switch (b.style()) {
            case VAULT, HUT -> vault(b, u, v, col, g);
            case MUD -> mud(b, u, v, col, g);
        }
    }

    /**
     * 葦のアーチ(ムディーフと小屋): 断面は半円に近い弓形。肋(葦の束)は 2 列ごと、間は筵。脇の裾に格子、両端の妻は葦の束を立てて埋め、
     * 入口は扉の無い低い口。集会所は入口の両脇に高い葦の束の柱(先が丸まる)。
     */
    private static void vault(Building b, int u, int v, BlockState[] col, int g) {
        boolean av = b.alongV();
        int c = av ? u - (b.u0() + b.u1()) / 2 : v - (b.v0() + b.v1()) / 2;
        int half = av ? (b.u1() - b.u0()) / 2 : (b.v1() - b.v0()) / 2;
        int a = av ? v - b.v0() : u - b.u0(), len = av ? b.v1() - b.v0() : b.u1() - b.u0();
        boolean end = a == 0 || a == len;
        int y = arch(c, half, b.h()), yo = Math.abs(c) >= half ? 0 : arch(Math.abs(c) + 1, half, b.h());
        boolean rib = Math.floorMod(a, 2) == 0;
        col[g] = BAMBOO_PLANKS;
        for (int i = g + 1; i < g + yo + 1 && i <= g + y; i++) col[i] = AIR;
        // 殻(外の列の高さから自分の高さまで)
        for (int i = g + Math.max(1, yo); i <= g + y; i++) {
            BlockState s = rib ? axis(BAMBOO, av ? Direction.Axis.X : Direction.Axis.Z) : (Noise.rand01(u * 7 + i, v, SEED + 70) < 0.3 ? STRIPPED_BAMBOO : HAY);
            int k = i - g;
            if (Math.abs(c) == half && !end && (k == 2 || k == 3) && Math.floorMod(a, 4) >= 1 && Math.floorMod(a, 4) <= 2) s = BAMBOO_FENCE;
            col[i] = s;
        }
        if (end) {
            // 妻: 葦の束を立てて埋める、入口(扉の側)は幅 3・高さ 3 の口
            boolean doorEnd = (a == 0) == (b.door() == 0 || b.door() == 3);
            for (int i = g + 1; i < g + y; i++) {
                int k = i - g;
                if (doorEnd && Math.abs(c) <= 1 && k <= 3) col[i] = AIR;
                else col[i] = Math.floorMod(c, 2) == 0 ? axis(BAMBOO, Direction.Axis.Y) : HAY;
            }
            if (doorEnd && c == 0) col[g + 4] = HANG;
            // 集会所と宿: 入口の両脇の高い柱(先が丸まる)
            if (b.style() == Style.VAULT && Math.abs(c) == half - 1) {
                int top = g + b.h() + 3;
                for (int i = g + 1; i <= top; i++) col[i] = axis(BAMBOO, Direction.Axis.Y);
                col[top + 1] = stair(Blocks.BAMBOO_STAIRS, c < 0 ? (av ? Direction.EAST : Direction.SOUTH) : (av ? Direction.WEST : Direction.NORTH), false);
            }
        }
        // 棟の上の筋(集会所は棟に沿って竹の寄木)
        if (c == 0 && b.style() == Style.VAULT) col[g + y + 1] = MOSAIC_SLAB;
        if (b.id().equals("guild") && c == 0 && a == len / 2) col[g + y - 1] = HANG;
    }

    /** 泥レンガの家: 低い壁に小窓、上に葦の弓形の屋根。鍛冶屋は炉と煙突。 */
    private static void mud(Building b, int u, int v, BlockState[] col, int g) {
        boolean edge = u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1();
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        col[g] = edge ? MUD_BRICKS : PACKED_MUD;
        if (edge) for (int y = 1; y <= b.h(); y++) {
            BlockState s;
            if (doorAt(b, u, v) && y <= 2) s = door(Blocks.BAMBOO_DOOR, dir(b.door()), y == 2);
            else if (corner) s = PACKED_MUD;
            else if (y == 2 && Math.floorMod(along, 3) == 1) s = GLASS;
            else if (y == b.h()) s = stair(Blocks.MUD_BRICK_STAIRS, outward(b, u, v), true);
            else s = MUD_BRICKS;
            col[g + y] = s;
        }
        // 葦の弓形の屋根(短い方の向きに架ける)
        boolean av = (b.u1() - b.u0()) <= (b.v1() - b.v0());
        int c = av ? u - (b.u0() + b.u1()) / 2 : v - (b.v0() + b.v1()) / 2, half = av ? (b.u1() - b.u0()) / 2 + 1 : (b.v1() - b.v0()) / 2 + 1;
        int y = b.h() + arch(c, half, 3);
        col[g + y] = Math.floorMod(av ? v : u, 2) == 0 ? axis(BAMBOO, av ? Direction.Axis.X : Direction.Axis.Z) : HAY;
        if (edge) for (int i = g + b.h() + 1; i < g + y; i++) col[i] = HAY;
        if (b.id().equals("smith")) {
            int[] cc = b.center();
            if (u == cc[0] - 2 && v == b.v0() + 2) {
                col[g] = MAGMA;
                col[g + 1] = IRON_BARS;
            }
            if (u == b.u0() + 1 && v == b.v1() - 1) {
                for (int i = g + 1; i <= g + b.h() + 6; i++) col[i] = MUD_BRICKS;
                col[g + b.h() + 7] = Blocks.MUD_BRICK_SLAB.defaultBlockState();
            }
        }
    }

    private static Direction outward(Building b, int u, int v) {
        return u == b.u0() ? Direction.WEST : u == b.u1() ? Direction.EAST : v == b.v0() ? Direction.NORTH : Direction.SOUTH;
    }

    /** 壁の外: 泥レンガの家の軒(屋根の張り出し)、扉の脇の灯り、鍛冶屋の金床と水槽、雑貨屋の日よけ。 */
    private static void outside(Building b, int u, int v, BlockState[] col, int g) {
        int[] dc = b.doorCell();
        int fu = dc[0] + (b.door() == 1 ? 1 : b.door() == 3 ? -1 : 0), fv = dc[1] + (b.door() == 2 ? 1 : b.door() == 0 ? -1 : 0);
        int su = fu + (b.door() % 2 == 0 ? 2 : 0), sv = fv + (b.door() % 2 == 1 ? 2 : 0);
        int ou = fu - (b.door() % 2 == 0 ? 2 : 0), ov = fv - (b.door() % 2 == 1 ? 2 : 0);
        if (b.style() == Style.MUD) {
            boolean av = (b.u1() - b.u0()) <= (b.v1() - b.v0());
            boolean eave = av ? (u == b.u0() - 1 || u == b.u1() + 1) && v >= b.v0() && v <= b.v1() : (v == b.v0() - 1 || v == b.v1() + 1) && u >= b.u0() && u <= b.u1();
            if (eave) col[g + b.h()] = stair(Blocks.BAMBOO_STAIRS, av ? (u < b.u0() ? Direction.EAST : Direction.WEST) : (v < b.v0() ? Direction.SOUTH : Direction.NORTH), false);
        }
        if (u == su && v == sv && b.style() == Style.MUD) {
            col[g + 1] = BAMBOO_FENCE;
            col[g + 2] = LANTERN;
            return;
        }
        if (u == ou && v == ov) {
            if (b.id().equals("smith")) col[g + 1] = ANVIL;
            else if (b.id().equals("general")) col[g + 1] = CAULDRON;
        }
        if (b.id().equals("general") && u == b.u1() + 1 && v >= b.v0() && v <= b.v1()) col[g + 3] = Math.floorMod(v, 2) == 0 ? YELLOW_WOOL : WHITE_WOOL;
    }

    /** 施設の吊り看板(作り直し 2026-11-19): 店 = 樽、鍛冶屋 = 金床、宿 = 飼い葉。 */
    private static void signFor(Building b, int u, int v, BlockState[] col, int g) {
        BlockState s = switch (b.id()) {
            case "shop", "general", "apothecary" -> net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.BarrelBlock.FACING, net.minecraft.core.Direction.UP);
            case "smith" -> net.minecraft.world.level.block.Blocks.ANVIL.defaultBlockState();
            case "inn" -> net.minecraft.world.level.block.Blocks.HAY_BLOCK.defaultBlockState();
            default -> null;
        };
        if (s != null) TownDetail.sign(TownDetail.doorCell(b.u0(), b.v0(), b.u1(), b.v1(), b.door()), b.door(), u, v, s, col, g);
    }
}
