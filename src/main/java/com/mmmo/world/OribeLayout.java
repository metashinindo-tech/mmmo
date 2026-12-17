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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * ノクト湿地の半ば沈んだ村オリベ(P4。純関数。村割り A「屋根の上の村」: 依頼者の決定 2026-11-14)。
 * 歪んだ願いの澱が湧いて、村が泥水に沈んだ。元の地面は水面の 5 つ下(沈んだ石畳と荷車、底に澱 = スカルクと光る海の玉)。
 * 家の 1 階は水の中(窓から水の満ちた部屋が見える)、人は 2 階で暮らし、2 階の床の高さ(水面の 1 つ上)の板の道でつなぐ:
 * 礼拝堂の鐘楼を囲む真ん中の台、環の板の道、東西南北の板の道、家ごとの渡し。屋根の棟だけが水から出た家も混じる。
 * 真ん中の沈んだ礼拝堂は、身廊の屋根の棟だけが水面に出て、鐘楼が高く突き出る(目印と見張り)。
 * 参考: イタリアのクロン村(ダム湖に沈み、14 世紀の鐘楼だけが水から出ている。鐘の音が今も聞こえるという言い伝え)。
 * 座標は村の中心からの (u, v)。北 = −v。板の道と 2 階の床の高さは G(水面の 1 つ上)。
 */
public final class OribeLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("oribe");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    public static final int R = 42;
    private static final double HOUSE_R = 35;
    /** 沈んだ元の地面(水面からの深さ)。 */
    public static final int SUNK = 5;
    /** 真ん中の台(半径)、環の板の道(半径)、鐘楼(7×7)、転移地点。 */
    public static final double PLAT = 7.5, RING = 19;
    public static final int TOWER = 3, LODE_U = 5, LODE_V = 4;
    /** 沈んだ身廊(北、棟だけが出る)。 */
    public static final int NAVE_U = 3, NAVE_V0 = -19, NAVE_V1 = -5;

    private static final int SEED = WorldShape.SEED + 4300;

    public enum Kind { HOUSE, FACILITY, SUNKEN }

    /** 家: 範囲・2 階の壁の高さ・扉の向き・材の乱数。SUNKEN は屋根だけが出た家(入れない)。 */
    public record Building(String id, Kind kind, int u0, int v0, int u1, int v1, int h, int door, int variant) {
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
    }

    public record Pier(int u0, int v0, int u1, int v1) {
        boolean in(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }
    }

    public static final List<Building> BUILDINGS = new ArrayList<>();
    public static final List<Pier> PIERS = new ArrayList<>();

    static {
        layout();
    }

    private OribeLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    static boolean platform(int u, int v) {
        return Math.hypot(u, v) <= PLAT;
    }

    /** 板の道(環と、東西南北)。 */
    static boolean walk(int u, int v) {
        double r = Math.hypot(u, v);
        if (Math.abs(r - RING) <= 1.2) return true;
        return r > PLAT && r <= R && (Math.abs(u) <= 1 || Math.abs(v) <= 1) && !nave(u, v);
    }

    static boolean nave(int u, int v) {
        return Math.abs(u) <= NAVE_U && v >= NAVE_V0 && v <= NAVE_V1;
    }

    // ---- 間取り

    private static void layout() {
        BUILDINGS.add(new Building("shop", Kind.FACILITY, 6, 8, 11, 13, 4, 0, Noise.hash(1, 2, SEED)));
        BUILDINGS.add(new Building("elder", Kind.FACILITY, -12, 6, -6, 12, 5, 0, Noise.hash(3, 4, SEED)));
        for (Building b : List.copyOf(BUILDINGS)) {
            Pier p = pierFor(b);
            if (p != null) PIERS.add(p);
        }
        // 1 回目は人の住む家(渡しの板が道まで届く所)、2 回目は残った隙間に屋根だけの家
        int n = 0, s = 0;
        for (int pass = 0; pass < 2; pass++) for (int gv = -34; gv <= 34; gv += 2) for (int gu = -34; gu <= 34; gu += 2) {
            int h = Noise.hash(gu, gv, SEED + 5 + pass);
            boolean sunken = pass == 1;
            int w = (sunken ? 4 : 5) + Math.floorMod(h, 3), d = (sunken ? 4 : 5) + Math.floorMod(h >> 2, 2);
            int u0 = gu - w / 2, v0 = gv - d / 2;
            if (sunken && s >= 6) break;
            int door = towardWalk(gu, gv);
            Building b = new Building(sunken ? "sunken_" + s : "house_" + n, sunken ? Kind.SUNKEN : Kind.HOUSE, u0, v0, u0 + w - 1, v0 + d - 1,
                    4 + Math.floorMod(h >> 4, 2), door, h);
            if (!fits(b)) continue;
            if (sunken) {
                BUILDINGS.add(b);
                s++;
                continue;
            }
            if (Math.floorMod(h >> 7, 4) == 0) continue;
            Pier p = pierFor(b);
            if (p != null) {
                BUILDINGS.add(b);
                PIERS.add(p);
                n++;
            }
        }
    }

    /** 一番近い板の道への向き(東西南北の道か、環への向き)。 */
    private static int towardWalk(int u, int v) {
        double r = Math.hypot(u, v);
        // 環より内なら外へ、外なら内へ(大きい方の軸)
        boolean in = r < RING;
        if (Math.abs(u) > Math.abs(v)) {
            // 東西の道(|v| ≤ 1)が近ければそちらへ
            if (Math.abs(v) < Math.abs(Math.abs(u) - RING)) return v > 0 ? 0 : 2;
            return (u > 0) == in ? 1 : 3;
        }
        if (Math.abs(u) < Math.abs(Math.abs(v) - RING)) return u > 0 ? 3 : 1;
        return (v > 0) == in ? 2 : 0;
    }

    /** 屋根だけの家は隙間に詰める(道からの余白 1、家どうし 2)。 */
    private static boolean fits(Building b) {
        boolean sunk = b.kind() == Kind.SUNKEN;
        int pad = sunk ? 1 : 2, gap = sunk ? 2 : 3;
        for (int u = b.u0() - pad; u <= b.u1() + pad; u++) for (int v = b.v0() - pad; v <= b.v1() + pad; v++) {
            if (Math.hypot(u, v) > HOUSE_R || walk(u, v) || platform(u, v) || nave(u, v)) return false;
            for (Pier p : PIERS) if (p.in(u, v)) return false;
        }
        for (Building o : BUILDINGS) {
            if (b.u0() - gap <= o.u1() && b.u1() + gap >= o.u0() && b.v0() - gap <= o.v1() && b.v1() + gap >= o.v0()) return false;
        }
        return true;
    }

    private static Pier pierFor(Building b) {
        int[] c = b.doorCell();
        int du = b.door() == 1 ? 1 : b.door() == 3 ? -1 : 0, dv = b.door() == 2 ? 1 : b.door() == 0 ? -1 : 0;
        int u = c[0] + du, v = c[1] + dv, steps = 0;
        while (!walk(u, v) && !platform(u, v)) {
            if (Math.hypot(u, v) > R - 2 || steps > 30 || nave(u, v)) return null;
            for (Building o : BUILDINGS) if (o != b && o.ring(u, v)) return null;
            u += du;
            v += dv;
            steps++;
        }
        int su = c[0] + du, sv = c[1] + dv;
        int u0 = Math.min(su, u), u1 = Math.max(su, u), v0 = Math.min(sv, v), v1 = Math.max(sv, v);
        if (du == 0) {
            u0 -= 1;
            u1 += 1;
        } else {
            v0 -= 1;
            v1 += 1;
        }
        return new Pier(u0, v0, u1, v1);
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), MUD = of(Blocks.MUD), SCULK = of(Blocks.SCULK),
            COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS),
            CRACKED = of(Blocks.CRACKED_STONE_BRICKS), DEEP_BRICKS = of(Blocks.DEEPSLATE_BRICKS), DEEP_TILES = of(Blocks.DEEPSLATE_TILES), CALCITE = of(Blocks.CALCITE),
            WHITE_TERRA = of(Blocks.WHITE_TERRACOTTA), GRAY_TERRA = of(Blocks.LIGHT_GRAY_TERRACOTTA), PACKED_MUD = of(Blocks.PACKED_MUD),
            SPRUCE_PLANKS = of(Blocks.SPRUCE_PLANKS), DARK_PLANKS = of(Blocks.DARK_OAK_PLANKS), DARK_LOG = of(Blocks.DARK_OAK_LOG), SPRUCE_LOG = of(Blocks.SPRUCE_LOG),
            FENCE = of(Blocks.SPRUCE_FENCE), GLASS = of(Blocks.GLASS), LANTERN = of(Blocks.LANTERN), SOUL_LANTERN = of(Blocks.SOUL_LANTERN),
            SOUL_HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), LODESTONE = of(Blocks.LODESTONE), REED = of(Blocks.SUGAR_CANE),
            LILY = of(Blocks.LILY_PAD), KELP = of(Blocks.KELP_PLANT), SEAGRASS = of(Blocks.SEAGRASS), VINE_LIKE = of(Blocks.MOSS_CARPET),
            PICKLE = Blocks.SEA_PICKLE.defaultBlockState().setValue(BlockStateProperties.PICKLES, 3).setValue(BlockStateProperties.WATERLOGGED, true),
            SOUL_UNDER = Blocks.SOUL_LANTERN.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true),
            SPRUCE_SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            DEEP_SLAB = Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

    private static final BlockState[] PLASTER = {WHITE_TERRA, GRAY_TERRA, CALCITE, PACKED_MUD};
    private static final BlockState[] STONE = {COBBLE, MOSSY_COBBLE, BRICKS, MOSSY_BRICKS};

    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.MUD, Blocks.SCULK, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS,
            Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.CALCITE, Blocks.WHITE_TERRACOTTA,
            Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.PACKED_MUD, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_LOG,
            Blocks.SPRUCE_FENCE, Blocks.GLASS, Blocks.LANTERN, Blocks.SOUL_LANTERN, Blocks.LODESTONE, Blocks.SUGAR_CANE, Blocks.LILY_PAD, Blocks.KELP_PLANT,
            Blocks.SEAGRASS, Blocks.MOSS_CARPET, Blocks.SEA_PICKLE, Blocks.SPRUCE_SLAB, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DEEPSLATE_TILE_STAIRS,
            Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_DOOR, Blocks.OAK_PLANKS);

    private static BlockState stair(Block b, Direction facing, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState axis(BlockState s, Direction.Axis a) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, a) : s;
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
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y, sea = WorldShape.SEA - WorldShape.MIN_Y, old = sea - SUNK;
        for (int i = g + 1; i < Math.min(col.length, g + 36); i++) col[i] = AIR;
        // 水と、沈んだ元の地面(石畳のまだら、底に澱)
        col[old - 1] = MUD;
        double q = Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 10);
        col[old] = q < 0.25 ? SCULK : q < 0.55 ? MUD : Noise.rand01(x, z, SEED + 11) < 0.6 ? COBBLE : MOSSY_COBBLE;
        for (int i = old + 1; i <= sea; i++) col[i] = WATER;
        for (int i = sea + 1; i <= g; i++) col[i] = AIR;
        double r = Math.hypot(u, v);
        if (platform(u, v) || Math.max(Math.abs(u), Math.abs(v)) <= TOWER) {
            center(x, z, u, v, col, g, sea, old);
            return;
        }
        if (nave(u, v) || Math.abs(u) == NAVE_U + 1 && v >= NAVE_V0 - 1 && v <= NAVE_V1) {
            nave(x, z, u, v, col, sea, old);
            if (!walk(u, v)) return;
        }
        if (walk(u, v)) {
            walkway(u, v, col, g, old);
            return;
        }
        for (Building b : BUILDINGS) if (b.ring(u, v)) {
            if (!b.foot(u, v)) for (Pier p : PIERS) if (p.in(u, v)) pier(p, u, v, col, g, old);
            house(b, x, z, u, v, col, g, sea, old);
            signFor(b, u, v, col, g);
            if (b.kind() != Kind.SUNKEN && b.foot(u, v) && !(u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1())) {
                TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), b.id().equals("shop") ? TownDetail.Role.SHOP : TownDetail.Role.HOUSE, SEED + 50, u, v, col, g);
                TownDetail.furnishSmall(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), null, u, v, col, g);   // 作り直し 2026-11-19: 足しと灯り
                TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g);
            }
            return;
        }
        for (Pier p : PIERS) if (p.in(u, v)) {
            pier(p, u, v, col, g, old);
            return;
        }
        // 水の中の物: 光る海の玉(澱の灯)、昆布、海草、沈んだ灯り。水面の睡蓮、縁の葦
        double p = Noise.rand01(x, z, SEED + 12);
        if (r > R - 5) {
            if (p < 0.5) {
                for (int i = old; i <= sea; i++) col[i] = MUD;
                for (int i = 1; i <= 2; i++) col[sea + i] = REED;
            }
            return;
        }
        if (col[old] == SCULK && p < 0.08) col[old + 1] = PICKLE;
        else if (p < 0.1) for (int i = old + 1; i <= old + 1 + (int) (Noise.rand01(z, x, SEED + 13) * 3); i++) col[i] = KELP;
        else if (p < 0.16) col[old + 1] = SEAGRASS;
        else if (p < 0.17) col[old + 1] = SOUL_UNDER;
        if (p > 0.96) col[sea + 1] = LILY;
    }

    /** 真ん中: 鐘楼(7×7。水の底から立ち、上に鐘の間と尖り屋根)と、まわりの板の台(転移地点)。 */
    private static void center(int x, int z, int u, int v, BlockState[] col, int g, int sea, int old) {
        int du = Math.abs(u), dv = Math.abs(v);
        if (du <= TOWER && dv <= TOWER) {
            boolean wall = du == TOWER || dv == TOWER, corner = du == TOWER && dv == TOWER;
            int body = g + 16, bel = body + 5;
            for (int i = old; i <= body; i++) {
                int k = i - old;
                if (!wall) col[i] = i <= sea ? WATER : i == g ? SPRUCE_PLANKS : AIR;
                else if (u == 0 && v == TOWER && (i == g + 1 || i == g + 2)) col[i] = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)
                        .setValue(DoorBlock.HALF, i == g + 2 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
                else if (corner) col[i] = k % 4 == 0 ? DEEP_BRICKS : MOSSY_BRICKS;
                else if ((du == 0 || dv == 0) && (i == g + 8 || i == g + 9)) col[i] = GLASS;
                else col[i] = i <= sea + 1 ? (Noise.rand01(x, i, z) < 0.5 ? MOSSY_BRICKS : MOSSY_COBBLE) : Noise.rand01(x * 3 + i, z, SEED + 20) < 0.15 ? CRACKED : BRICKS;
            }
            for (int i = body + 1; i <= bel; i++) col[i] = corner ? MOSSY_BRICKS : wall && i == bel ? BRICKS : AIR;
            if (du == 0 && dv == 0) col[bel - 1] = SOUL_HANG;
            int e = TOWER + 1 - Math.max(du, dv), ry = bel + 1 + e * 2;
            for (int i = bel + 1; i < ry; i++) col[i] = DEEP_TILES;
            col[ry] = du == 0 && dv == 0 ? DEEP_TILES : stair(Blocks.DEEPSLATE_TILE_STAIRS, du >= dv ? (u < 0 ? Direction.EAST : Direction.WEST) : (v < 0 ? Direction.SOUTH : Direction.NORTH), false);
            if (du == 0 && dv == 0) {
                col[ry + 1] = FENCE;
                col[ry + 2] = SOUL_LANTERN;
            }
            return;
        }
        // 板の台: 縁に柵と灯り、柱は水の底まで
        boolean edge = Math.hypot(u, v) > PLAT - 1;
        col[g] = edge ? DARK_PLANKS : SPRUCE_PLANKS;
        if (edge && Math.floorMod(u + v, 3) == 0) for (int i = old; i < g; i++) col[i] = SPRUCE_LOG;
        if (u == LODE_U && v == LODE_V) col[g + 1] = LODESTONE;
        else if (edge && !(Math.abs(u) <= 1 || Math.abs(v) <= 1) && Math.abs(u - LODE_U) + Math.abs(v - LODE_V) > 3 && Math.floorMod(u * 3 + v, 5) == 0) {
            col[g + 1] = FENCE;
            col[g + 2] = SOUL_LANTERN;
        }
    }

    /** 沈んだ身廊: 壁は水の中、屋根の棟だけが水面の上に出る(瓦が欠けた所もある)。 */
    private static void nave(int x, int z, int u, int v, BlockState[] col, int sea, int old) {
        int au = Math.abs(u), wallTop = sea - 3;
        if (au == NAVE_U + 1 || v == NAVE_V0 - 1) {
            // 軒(水の中)
            col[wallTop] = stair(Blocks.DEEPSLATE_TILE_STAIRS, u < 0 ? Direction.EAST : Direction.WEST, false);
            return;
        }
        boolean wall = au == NAVE_U || v == NAVE_V0 || v == NAVE_V1;
        if (wall) for (int i = old + 1; i <= wallTop; i++) col[i] = (Math.floorMod(v, 3) == 0 && au == NAVE_U && i == old + 3) ? GLASS : MOSSY_BRICKS;
        int y = wallTop + 1 + (NAVE_U - au);
        if (Noise.rand01(x, z, SEED + 30) < 0.12 && au < NAVE_U) return;
        col[y] = au == 0 ? DEEP_TILES : stair(Blocks.DEEPSLATE_TILE_STAIRS, u < 0 ? Direction.EAST : Direction.WEST, false);
        if (au == 0 && Noise.rand01(x, z, SEED + 31) < 0.3) col[y + 1] = VINE_LIKE;
    }

    /** 板の道(柱は水の底まで、縁に柵と灯り)。 */
    private static void walkway(int u, int v, BlockState[] col, int g, int old) {
        double r = Math.hypot(u, v);
        boolean ring = Math.abs(r - RING) <= 1.2;
        boolean edge = ring ? Math.abs(r - RING) > 0.6 : (Math.abs(u) <= 1 ? Math.abs(u) == 1 : Math.abs(v) == 1);
        col[g] = edge ? DARK_PLANKS : SPRUCE_PLANKS;
        if (edge && Math.floorMod(u + v, 4) == 0) for (int i = old; i < g; i++) col[i] = SPRUCE_LOG;
        boolean pierHere = false;
        for (Pier p : PIERS) for (int d1 = -1; d1 <= 1; d1++) for (int d2 = -1; d2 <= 1; d2++) pierHere |= p.in(u + d1, v + d2);
        if (edge && !pierHere && Math.floorMod(u * 7 + v * 3, 9) == 0 && !(ring && (Math.abs(u) <= 2 || Math.abs(v) <= 2))) {
            col[g + 1] = FENCE;
            col[g + 2] = LANTERN;
        }
    }

    private static void pier(Pier p, int u, int v, BlockState[] col, int g, int old) {
        boolean ns = p.u1() - p.u0() == 2;
        int off = ns ? u - (p.u0() + 1) : v - (p.v0() + 1);
        col[g] = off == 0 ? SPRUCE_PLANKS : DARK_PLANKS;
        int a = ns ? v : u;
        if (off != 0 && Math.floorMod(a, 3) == 0) for (int i = old; i < g; i++) col[i] = SPRUCE_LOG;
        if (off != 0) col[g + 1] = Math.floorMod(a, 2) == 0 ? FENCE : AIR;
    }

    // ---- 家

    private static int pick(Building b, int shift, int n) {
        return Math.floorMod(b.variant() >> shift, n);
    }

    /** 沈んだ家: 1 階は水の中(石の壁、水の満ちた部屋、窓)、2 階は水面の 1 つ上の床と漆喰と木組み、切妻。屋根だけの家は棟が水から出る。 */
    private static void house(Building b, int x, int z, int u, int v, BlockState[] col, int g, int sea, int old) {
        boolean foot = b.foot(u, v);
        boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        BlockState stone = STONE[pick(b, 3, STONE.length)], plaster = PLASTER[pick(b, 6, PLASTER.length)];
        boolean sunken = b.kind() == Kind.SUNKEN;
        int floor = sunken ? sea - 2 : g, top = floor + b.h();
        if (foot) {
            // 1 階(水の中)
            for (int i = old + 1; i < floor; i++) {
                if (edge) col[i] = corner ? DARK_LOG : (i == old + 2 && Math.floorMod(along, 2) == 1) ? GLASS : stone;
            }
            if (!sunken) {
                col[floor] = edge ? stone : SPRUCE_PLANKS;
                if (edge) for (int y = 1; y <= b.h(); y++) {
                    BlockState s;
                    int[] dc = b.doorCell();
                    if (u == dc[0] && v == dc[1] && y <= 2) s = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, dir(b.door()))
                            .setValue(DoorBlock.HALF, y == 2 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
                    else if (corner) s = DARK_LOG;
                    else if (y == b.h()) s = axis(DARK_LOG, (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z);
                    else if (y == 2 && Math.floorMod(along, 2) == 1) s = GLASS;
                    else s = plaster;
                    col[floor + y] = s;
                }
            } else {
                // 屋根だけの家: 壁の上の端まで水
                if (edge) for (int i = old + 1; i <= floor + 1 && i <= sea; i++) col[i] = corner ? DARK_LOG : stone;
            }
        } else if (!sunken) {
            int[] dc = b.doorCell();
            int fu = dc[0] + (b.door() == 1 ? 1 : b.door() == 3 ? -1 : 0), fv = dc[1] + (b.door() == 2 ? 1 : b.door() == 0 ? -1 : 0);
            int su = fu + (b.door() % 2 == 0 ? 2 : 0), sv = fv + (b.door() % 2 == 1 ? 2 : 0);
            if (u == su && v == sv) col[floor + 3] = SOUL_HANG;
        }
        // 切妻(棟は扉の面に平行)。屋根だけの家は、棟の近くだけが水面の上
        boolean ru = b.door() % 2 == 0;
        int c = ru ? v : u, c0 = (ru ? b.v0() : b.u0()) - 1, c1 = (ru ? b.v1() : b.u1()) + 1, a = ru ? u : v, a0 = ru ? b.u0() : b.v0(), a1 = ru ? b.u1() : b.v1();
        if (c < c0 || c > c1 || a < a0 - 1 || a > a1 + 1) return;
        int e = Math.min(c - c0, c1 - c), w = c1 - c0 + 1, y = top + e;
        if (sunken && Noise.rand01(x, z, SEED + 40) < 0.15) return;
        if (w % 2 == 1 && e == w / 2) col[y] = DEEP_TILES;
        else col[y] = stair(Blocks.DEEPSLATE_TILE_STAIRS, ru ? (c - c0 < c1 - c ? Direction.SOUTH : Direction.NORTH) : (c - c0 < c1 - c ? Direction.EAST : Direction.WEST), false);
        if (y <= sea) col[y] = col[y].hasProperty(BlockStateProperties.WATERLOGGED) ? col[y].setValue(BlockStateProperties.WATERLOGGED, true) : col[y];
        if (foot && (a == a0 || a == a1)) for (int i = top + 1; i < y; i++) col[i] = sunken && i <= sea ? stone : plaster;
        if (sunken && y > sea && Noise.rand01(x, z, SEED + 41) < 0.2) col[y + 1] = VINE_LIKE;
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
