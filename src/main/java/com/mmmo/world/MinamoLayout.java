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
 * ノクト湿地の湖上の高床の漁村ミナモ(P4。純関数。村割り A「湖の真ん中の村」: 依頼者の決定 2026-11-14)。
 * 村の円の全部が浅い湖。街道は村を斜めに貫く板張りの通り道(柱の上、両脇に灯り)。真ん中に水上の市(板の台・屋台・舟、転移地点)。
 * 高床の家は通り道から離して水の上に建て(家と家の間は水の通り)、通り道を向いたテラスから板の渡しで通り道へ。家の裏に水面へ下りる段と舟。
 * 壁は色を塗った板(青緑・橙・黄・赤茶)と古い板、屋根は錆びた銅の板と藁。湖には竹の魚の罠、網の干し場の台、岸の葦。
 * 参考: ベナンの湖上の村ガンヴィエ(建物を離して広い水の通りを作り、テラスを通りへ向ける。家から湖へ下りる段)。エルダのアシベ(池と十字の通り)とは別の形。
 * 座標は村の中心からの (u, v)。北 = −v。通り道と床の高さは G(水面の 3 つ上)。
 */
public final class MinamoLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("minamo");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    public static final int R = 42;
    private static final double HOUSE_R = 35;
    /** 街道の線(ノクトの街道 (1480, −1300) → (1100, −1000))の向きと、村の中心での位置。 */
    private static final double DX = -380 / 484.0, DZ = 300 / 484.0, P0U = 1480 - 1321.0, P0V = -1300 + 1174.0;
    /** 通り道の半幅、市の台の半幅、転移地点。 */
    public static final double WALK = 2.5;
    public static final int MARKET = 8, LODE_U = 5, LODE_V = 5;

    private static final int SEED = WorldShape.SEED + 3700;

    public enum Kind { HOUSE, FACILITY }

    /** 家: 範囲・壁の高さ・扉の向き(通り道の側)・材の乱数。渡しは扉の前から通り道まで。 */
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

    /** 板の渡し(扉の前から通り道まで、幅 3)。 */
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

    private MinamoLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    /** 街道の線からの符号つきの距離。 */
    public static double side(int u, int v) {
        return DX * (v - P0V) - DZ * (u - P0U);
    }

    static boolean walkway(int u, int v) {
        return Math.abs(side(u, v)) <= WALK;
    }

    static boolean market(int u, int v) {
        return Math.abs(u) <= MARKET && Math.abs(v) <= MARKET;
    }

    // ---- 間取り

    private static void layout() {
        BUILDINGS.add(new Building("shop", Kind.FACILITY, 11, -6, 17, 0, 5, 3, Noise.hash(1, 2, SEED)));
        BUILDINGS.add(new Building("netmaster", Kind.FACILITY, -17, 1, -10, 8, 5, 1, Noise.hash(3, 4, SEED)));
        int n = 0;
        for (int gv = -34; gv <= 34; gv += 3) for (int gu = -34; gu <= 34; gu += 3) {
            int h = Noise.hash(gu, gv, SEED + 5);
            int w = 5 + Math.floorMod(h, 2), d = 5 + Math.floorMod(h >> 2, 2);
            int u0 = gu - w / 2, v0 = gv - d / 2;
            double s = side(gu, gv);
            // 通り道へ向かう向き(s が減る向き: 南へ行くと s は減る)
            int door = s > 0 ? 2 : 0;
            Building b = new Building("house_" + n, Kind.HOUSE, u0, v0, u0 + w - 1, v0 + d - 1, 4 + Math.floorMod(h >> 4, 2), door, h);
            if (fits(b)) {
                Pier p = pierFor(b);
                if (p != null) {
                    BUILDINGS.add(b);
                    PIERS.add(p);
                    n++;
                }
            }
        }
        // 施設の渡し
        for (Building b : BUILDINGS) if (b.kind() == Kind.FACILITY) PIERS.add(pierFor(b));
    }

    private static boolean fits(Building b) {
        for (int u = b.u0() - 2; u <= b.u1() + 2; u++) for (int v = b.v0() - 2; v <= b.v1() + 2; v++) {
            if (Math.hypot(u, v) > HOUSE_R || Math.abs(side(u, v)) < WALK + 3 || (Math.abs(u) <= MARKET + 2 && Math.abs(v) <= MARKET + 2)) return false;
            for (Pier p : PIERS) if (p.in(u, v)) return false;
        }
        // 家と家の間は 4 以上(水の通り)
        for (Building o : BUILDINGS) {
            if (b.u0() - 4 <= o.u1() && b.u1() + 4 >= o.u0() && b.v0() - 4 <= o.v1() && b.v1() + 4 >= o.v0()) return false;
        }
        return true;
    }

    /** 扉の前から扉の向きにまっすぐ、通り道か市の台に着くまでの渡し。途中でほかの家に当たれば null。 */
    private static Pier pierFor(Building b) {
        int[] c = b.doorCell();
        int du = b.door() == 1 ? 1 : b.door() == 3 ? -1 : 0, dv = b.door() == 2 ? 1 : b.door() == 0 ? -1 : 0;
        int u = c[0] + du, v = c[1] + dv, steps = 0;
        while (!walkway(u, v) && !market(u, v)) {
            if (Math.hypot(u, v) > R - 2 || steps > 40) return null;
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

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), MUD = of(Blocks.MUD), SPRUCE_PLANKS = of(Blocks.SPRUCE_PLANKS),
            DARK_PLANKS = of(Blocks.DARK_OAK_PLANKS), OAK_PLANKS = of(Blocks.OAK_PLANKS), SPRUCE_LOG = of(Blocks.SPRUCE_LOG), DARK_LOG = of(Blocks.DARK_OAK_LOG),
            FENCE = of(Blocks.SPRUCE_FENCE), BAMBOO_FENCE = of(Blocks.BAMBOO_FENCE), LANTERN = of(Blocks.LANTERN),
            HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), LODESTONE = of(Blocks.LODESTONE), GLASS = of(Blocks.GLASS),
            HAY = of(Blocks.HAY_BLOCK), REED = of(Blocks.SUGAR_CANE), LILY = of(Blocks.LILY_PAD), MELON = of(Blocks.MELON), PUMPKIN = of(Blocks.PUMPKIN),
            BARREL_LIKE = of(Blocks.COMPOSTER), WHITE_WOOL = of(Blocks.WHITE_WOOL), CYAN_TERRA = of(Blocks.CYAN_TERRACOTTA), ORANGE_TERRA = of(Blocks.ORANGE_TERRACOTTA),
            YELLOW_TERRA = of(Blocks.YELLOW_TERRACOTTA), BROWN_TERRA = of(Blocks.BROWN_TERRACOTTA), COPPER = of(Blocks.WEATHERED_CUT_COPPER),
            EXPOSED = of(Blocks.EXPOSED_CUT_COPPER),
            DARK_SLAB = Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            SPRUCE_SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

    /** 家ごとの塗った板(壁)と、屋根(錆びた銅か藁)。 */
    private static final BlockState[] PAINT = {CYAN_TERRA, ORANGE_TERRA, YELLOW_TERRA, BROWN_TERRA, SPRUCE_PLANKS, DARK_PLANKS, OAK_PLANKS};

    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.MUD, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.OAK_PLANKS, Blocks.SPRUCE_LOG,
            Blocks.DARK_OAK_LOG, Blocks.SPRUCE_FENCE, Blocks.BAMBOO_FENCE, Blocks.LANTERN, Blocks.LODESTONE, Blocks.GLASS, Blocks.HAY_BLOCK, Blocks.SUGAR_CANE,
            Blocks.LILY_PAD, Blocks.MELON, Blocks.PUMPKIN, Blocks.COMPOSTER, Blocks.WHITE_WOOL, Blocks.CYAN_TERRACOTTA, Blocks.ORANGE_TERRACOTTA,
            Blocks.YELLOW_TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.WEATHERED_CUT_COPPER, Blocks.WEATHERED_CUT_COPPER_STAIRS, Blocks.EXPOSED_CUT_COPPER,
            Blocks.EXPOSED_CUT_COPPER_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.SPRUCE_DOOR);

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
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y, sea = WorldShape.SEA - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 24); i++) col[i] = AIR;
        // 湖(底は泥、水面は海の高さ)
        col[sea - 3] = MUD;
        for (int i = sea - 2; i <= sea; i++) col[i] = WATER;
        for (int i = sea + 1; i <= g; i++) col[i] = AIR;
        double r = Math.hypot(u, v);
        if (walkway(u, v)) {
            boardwalk(u, v, col, g, sea);
            return;
        }
        if (market(u, v)) {
            market(x, z, u, v, col, g, sea);
            return;
        }
        for (Building b : BUILDINGS) if (b.ring(u, v)) {
            house(b, u, v, col, g, sea);
            signFor(b, u, v, col, g);
            if (b.foot(u, v) && !(u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1())) {
                TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), b.id().equals("shop") ? TownDetail.Role.SHOP : TownDetail.Role.HOUSE, SEED + 50, u, v, col, g);
                TownDetail.furnishSmall(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), null, u, v, col, g);   // 作り直し 2026-11-19: 足しと灯り
                TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g);
            }
            return;
        }
        for (Pier p : PIERS) if (p.in(u, v)) {
            pier(p, u, v, col, g, sea);
            return;
        }
        // 岸の葦(円の縁)、竹の魚の罠、網の干し場の台、睡蓮
        if (r > R - 5) {
            if (Noise.rand01(x, z, SEED + 10) < 0.55) {
                col[sea] = MUD;
                for (int i = 1; i <= 2 + (int) (Noise.rand01(z, x, SEED + 11) * 2); i++) col[sea + i] = REED;
            }
            return;
        }
        if (trap(u, v, col, sea)) return;
        if (Noise.rand01(x, z, SEED + 12) < 0.03) col[sea + 1] = LILY;
    }

    /** 通り道: 板の床(柱の上)、縁の柵、8 列ごとに灯りの柱。 */
    private static void boardwalk(int u, int v, BlockState[] col, int g, int sea) {
        double s = Math.abs(side(u, v));
        double a = -DX * u + DZ * v;
        col[g] = s > WALK - 0.8 ? DARK_PLANKS : SPRUCE_PLANKS;
        int ai = (int) Math.floor(a);
        if (s > WALK - 0.8 && Math.floorMod(ai, 4) == 0) for (int i = sea - 2; i < g; i++) col[i] = SPRUCE_LOG;
        boolean nearPier = false;
        for (Pier p : PIERS) for (int du = -2; du <= 2; du++) for (int dv = -2; dv <= 2; dv++) nearPier |= p.in(u + du, v + dv);
        if (s > WALK - 0.8 && Math.floorMod(ai, 8) == 0 && !market(u, v) && !nearPier) {
            col[g + 1] = FENCE;
            col[g + 2] = FENCE;
            col[g + 3] = LANTERN;
        }
    }

    /** 水上の市: 板の台、縁に舟、屋台、真ん中に転移地点と灯り。 */
    private static void market(int x, int z, int u, int v, BlockState[] col, int g, int sea) {
        boolean edge = Math.abs(u) == MARKET || Math.abs(v) == MARKET;
        col[g] = edge ? DARK_PLANKS : (Math.floorMod(u + v, 2) == 0 ? SPRUCE_PLANKS : OAK_PLANKS);
        if (edge && Math.floorMod(u + v, 4) == 0) for (int i = sea - 2; i < g; i++) col[i] = SPRUCE_LOG;
        if (u == LODE_U && v == LODE_V) {
            col[g + 1] = LODESTONE;
            return;
        }
        // 屋台(布の屋根、売り物)
        int[][] stalls = {{-5, -5}, {5, -5}, {-5, 5}, {-6, 0}};
        for (int[] st : stalls) {
            int du = Math.abs(u - st[0]), dv = Math.abs(v - st[1]);
            if (du > 1 || dv > 1) continue;
            if (du == 1 && dv == 1) for (int i = g + 1; i <= g + 2; i++) col[i] = FENCE;
            col[g + 3] = Math.floorMod(u + v, 2) == 0 ? WHITE_WOOL : ORANGE_TERRA;
            if (du + dv == 1 && v == st[1]) col[g + 1] = Noise.rand01(x, z, SEED + 20) < 0.5 ? MELON : PUMPKIN;
            return;
        }
        if (edge && Math.floorMod(u - v, 8) == 0) {
            col[g + 1] = FENCE;
            col[g + 2] = LANTERN;
        }
    }

    /** 板の渡し: 板の床、両脇の柵(真ん中の列は空ける)、柱。 */
    private static void pier(Pier p, int u, int v, BlockState[] col, int g, int sea) {
        boolean ns = p.u1() - p.u0() == 2;
        int off = ns ? u - (p.u0() + 1) : v - (p.v0() + 1);
        col[g] = off == 0 ? SPRUCE_PLANKS : DARK_PLANKS;
        int a = ns ? v : u;
        if (off != 0 && Math.floorMod(a, 3) == 0) for (int i = sea - 2; i < g; i++) col[i] = SPRUCE_LOG;
        if (off != 0) col[g + 1] = Math.floorMod(a, 2) == 0 ? FENCE : AIR;
    }

    /** 竹の魚の罠(水の中に丸く立てた竹の柵)。 */
    private static boolean trap(int u, int v, BlockState[] col, int sea) {
        int[][] traps = {{-24, -14}, {22, 20}, {-8, 28}, {26, -10}};
        for (int[] t : traps) {
            double d = Math.hypot(u - t[0], v - t[1]);
            if (d > 2.6 && d < 3.4 && Math.floorMod(u + v, 2) == 0) {
                col[sea + 1] = BAMBOO_FENCE;
                col[sea + 2] = BAMBOO_FENCE;
                return true;
            }
        }
        return false;
    }

    // ---- 家

    private static int pick(Building b, int shift, int n) {
        return Math.floorMod(b.variant() >> shift, n);
    }

    private static boolean doorAt(Building b, int u, int v) {
        int[] c = b.doorCell();
        return u == c[0] && v == c[1];
    }

    /** 高床の家: 四隅の柱、板の床、塗った板の壁と古い板の角、窓、錆びた銅か藁の切妻。裏に水面へ下りる段と舟。 */
    private static void house(Building b, int u, int v, BlockState[] col, int g, int sea) {
        boolean foot = b.foot(u, v);
        boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        BlockState paint = PAINT[pick(b, 3, PAINT.length)];
        boolean copper = pick(b, 7, 3) != 0;
        int top = g + b.h();
        if (foot) {
            col[g] = SPRUCE_PLANKS;
            if (corner) for (int i = sea - 2; i < g; i++) col[i] = DARK_LOG;
            if (edge) for (int y = 1; y <= b.h(); y++) {
                BlockState s;
                if (doorAt(b, u, v) && y <= 2) s = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, dir(b.door()))
                        .setValue(DoorBlock.HALF, y == 2 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
                else if (corner) s = DARK_LOG;
                else if (y == 2 && Math.floorMod(along, 2) == 1) s = GLASS;
                else if (y == b.h()) s = axis(SPRUCE_LOG, (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z);
                else s = paint;
                col[g + y] = s;
            }
        } else {
            // 扉の側のテラス(床と柵)、裏の段と舟
            int[] c = b.doorCell();
            boolean front = switch (b.door()) {
                case 0 -> v == b.v0() - 1;
                case 1 -> u == b.u1() + 1;
                case 2 -> v == b.v1() + 1;
                default -> u == b.u0() - 1;
            };
            boolean back = switch (b.door()) {
                case 0 -> v == b.v1() + 1;
                case 1 -> u == b.u0() - 1;
                case 2 -> v == b.v0() - 1;
                default -> u == b.u1() + 1;
            };
            boolean inSpan = b.door() % 2 == 0 ? u >= b.u0() && u <= b.u1() : v >= b.v0() && v <= b.v1();
            if (front && inSpan) {
                col[g] = DARK_PLANKS;
                boolean mid = b.door() % 2 == 0 ? u == c[0] : v == c[1];
                if (!mid && (b.door() % 2 == 0 ? Math.abs(u - c[0]) >= 2 : Math.abs(v - c[1]) >= 2)) col[g + 1] = FENCE;
                if (b.door() % 2 == 0 ? u == c[0] + 1 : v == c[1] + 1) col[top] = HANG;
            }
            int mb = b.door() % 2 == 0 ? (b.u0() + b.u1()) / 2 : (b.v0() + b.v1()) / 2;
            if (back && (b.door() % 2 == 0 ? u == mb : v == mb)) {
                // 水面の 1 つ上の小さな踊り場(段で下りる)
                Direction toHouse = dir(b.door());
                col[sea + 1] = SPRUCE_SLAB;
                col[sea + 2] = stair(Blocks.SPRUCE_STAIRS, toHouse, false);
            }
            if (back && (b.door() % 2 == 0 ? u == mb + 2 : v == mb + 2)) col[sea + 1] = DARK_SLAB;
        }
        // 切妻(棟は扉の面に平行 = 軒がテラスへ)
        boolean ru = b.door() % 2 == 0;
        int cc = ru ? v : u, c0 = (ru ? b.v0() : b.u0()) - 1, c1 = (ru ? b.v1() : b.u1()) + 1, a = ru ? u : v, a0 = ru ? b.u0() : b.v0(), a1 = ru ? b.u1() : b.v1();
        if (cc < c0 || cc > c1 || a < a0 - 1 || a > a1 + 1) return;
        int e = Math.min(cc - c0, c1 - cc), w = c1 - c0 + 1, y = top + e;
        Block stairs = copper ? (pick(b, 9, 2) == 0 ? Blocks.WEATHERED_CUT_COPPER_STAIRS : Blocks.EXPOSED_CUT_COPPER_STAIRS) : null;
        if (w % 2 == 1 && e == w / 2) col[y] = copper ? (pick(b, 9, 2) == 0 ? COPPER : EXPOSED) : HAY;
        else if (copper) col[y] = stair(stairs, ru ? (cc - c0 < c1 - cc ? Direction.SOUTH : Direction.NORTH) : (cc - c0 < c1 - cc ? Direction.EAST : Direction.WEST), false);
        else {
            col[y] = HAY;
            if (e == 0) col[y] = SPRUCE_SLAB;
        }
        if (foot && (a == a0 || a == a1)) for (int i = top + 1; i < y; i++) col[i] = paint;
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
