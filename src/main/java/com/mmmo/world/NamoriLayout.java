package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * ノクト湿地の墓守の村ナモリ(P4。純関数。村割り A「名を描く骨堂の段」: 依頼者の決定 2026-11-14)。第4章の舞台、死者の都の南の門前。
 * 台地の斜面に 3 つ高さの違う段を重ねた村。南の入口に広場(転移地点・店・宿)、段ごとに石の土留めと段の通り、真ん中を石段が貫く。
 * いちばん上の段に礼拝堂(西。正面は石段へ向き、正面の上に鐘の小塔)と骨堂(東。名と花を描いた頭骨を骨の棚に並べる)、
 * そのまわりに墓。北の端に死者の都への門。墓守は死者の名を描いて残す(名を失った死者の願いが歪む: p4-noct.md の筋)。
 * 参考: ハルシュタットの骨堂(墓地が狭く、10〜15 年で掘り返した頭骨に名と花を描いて並べる)。
 * 座標は村の中心からの (u, v)。北 = −v、上り。段の高さは G + 3 × 段。縁へ行くほど低くなる(段の高さ ≦ EDGE − 中心からの距離)。
 */
public final class NamoriLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("namori");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    public static final int R = 42;
    private static final double EDGE = 39;
    /** 段の南の端の行(この行から北が上の段)。 */
    private static final int[] TIER_V = {13, 1, -11};
    /** 段の通り(段の南の端から何行)。 */
    private static final int STREET = 4;
    /** 南の広場、転移地点。 */
    public static final int SQ_U = 10, SQ_V0 = 17, SQ_V1 = 28, LODE_U = 4, LODE_V = 22;
    /** 礼拝堂(身廊は東西。正面 = 東)・骨堂・死者の都への門。 */
    public static final int CH_U0 = -15, CH_U1 = -5, CH_V0 = -24, CH_V1 = -18, CH_H = 7;
    public static final int OS_U0 = 5, OS_U1 = 11, OS_V0 = -23, OS_V1 = -19, OS_H = 5;
    public static final int GATE_V = -27;

    private static final int SEED = WorldShape.SEED + 4400;

    public enum Kind { HOUSE, FACILITY }

    public record Building(String id, Kind kind, int u0, int v0, int u1, int v1, int h, int door, int tier, int variant) {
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

        public int floor() {
            return G + 3 * tier;
        }
    }

    public static final List<Building> BUILDINGS = new ArrayList<>();

    static {
        layout();
    }

    private NamoriLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 段

    public static int tier(int v) {
        int t = 0;
        for (int vb : TIER_V) if (v <= vb) t++;
        return t;
    }

    static boolean lane(int u) {
        return Math.abs(u) <= 1;
    }

    /** 床の高さ(G からの差)。石段は段の南の 3 行で 1 つずつ下りる。縁は低くなる。 */
    public static int rise(int u, int v) {
        int h = 3 * tier(v);
        if (lane(u)) for (int i = 0; i < TIER_V.length; i++) {
            int vb = TIER_V[i], d = v - vb;
            if (d >= 1 && d <= 3) h = Math.max(h, 3 * (i + 1) - d);
        }
        return Math.max(0, Math.min(h, (int) Math.floor(EDGE - Math.hypot(u, v))));
    }

    /** 段の通り(段の南の端から STREET 行)。 */
    static boolean street(int v) {
        int t = tier(v);
        return t > 0 && v > TIER_V[t - 1] - STREET;
    }

    static boolean square(int u, int v) {
        return Math.abs(u) <= SQ_U && v >= SQ_V0 && v <= SQ_V1;
    }

    static boolean church(int u, int v) {
        return u >= CH_U0 && u <= CH_U1 && v >= CH_V0 && v <= CH_V1;
    }

    static boolean ossuary(int u, int v) {
        return u >= OS_U0 && u <= OS_U1 && v >= OS_V0 && v <= OS_V1;
    }

    // ---- 間取り

    private static void layout() {
        BUILDINGS.add(new Building("shop", Kind.FACILITY, -19, 18, -13, 24, 5, 1, 0, Noise.hash(1, 2, SEED)));
        BUILDINGS.add(new Building("inn", Kind.FACILITY, 13, 18, 20, 25, 6, 3, 0, Noise.hash(3, 4, SEED)));
        BUILDINGS.add(new Building("keeper", Kind.FACILITY, 5, 3, 11, 8, 5, 2, 1, Noise.hash(5, 6, SEED)));
        int n = 0;
        for (int gv = -9; gv <= 38; gv += 2) for (int gu = -34; gu <= 34; gu += 2) {
            int h = Noise.hash(gu, gv, SEED + 5);
            int t = tier(gv);
            if (t == 3) continue;
            int w = 5 + Math.floorMod(h, 3), d = 5 + Math.floorMod(h >> 2, 2);
            int u0 = gu - w / 2, v0 = gv - d / 2;
            int door = t > 0 ? 2 : gu < 0 ? 1 : 3;
            Building b = new Building("house_" + n, Kind.HOUSE, u0, v0, u0 + w - 1, v0 + d - 1, 4 + Math.floorMod(h >> 4, 2), door, t, h);
            if (fits(b)) {
                BUILDINGS.add(b);
                n++;
            }
        }
    }

    private static boolean fits(Building b) {
        for (int u = b.u0() - 1; u <= b.u1() + 1; u++) for (int v = b.v0() - 1; v <= b.v1() + 1; v++) {
            if (Math.hypot(u, v) > EDGE - 3 || tier(v) != b.tier() || rise(u, v) != 3 * b.tier() || Math.abs(u) <= 3 || square(u, v)) return false;
            if (b.foot(u, v) && street(v)) return false;
        }
        // 南の家は入口の道(主の通り)の両側だけ
        if (b.tier() == 0 && b.v0() < SQ_V1 + 2) return false;
        for (Building o : BUILDINGS) {
            if (b.u0() - 2 <= o.u1() && b.u1() + 2 >= o.u0() && b.v0() - 2 <= o.v1() && b.v1() + 2 >= o.v0()) return false;
        }
        return true;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), DIRT = of(Blocks.DIRT), BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS),
            CRACKED = of(Blocks.CRACKED_STONE_BRICKS), CHISELED = of(Blocks.CHISELED_STONE_BRICKS), COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE),
            ANDESITE = of(Blocks.POLISHED_ANDESITE), DEEP_BRICKS = of(Blocks.DEEPSLATE_BRICKS), DEEP_TILES = of(Blocks.DEEPSLATE_TILES), CALCITE = of(Blocks.CALCITE),
            WHITE_TERRA = of(Blocks.WHITE_TERRACOTTA), SPRUCE_PLANKS = of(Blocks.SPRUCE_PLANKS), DARK_PLANKS = of(Blocks.DARK_OAK_PLANKS), DARK_LOG = of(Blocks.DARK_OAK_LOG),
            FENCE = of(Blocks.DARK_OAK_FENCE), GLASS = of(Blocks.GLASS), BLUE_GLASS = of(Blocks.LIGHT_BLUE_STAINED_GLASS), LANTERN = of(Blocks.LANTERN),
            SOUL_LANTERN = of(Blocks.SOUL_LANTERN), SOUL_HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), LODESTONE = of(Blocks.LODESTONE), BONE = of(Blocks.BONE_BLOCK),
            BLACKSTONE = of(Blocks.POLISHED_BLACKSTONE), IRON_BARS = of(Blocks.IRON_BARS), BRICK_WALL = of(Blocks.STONE_BRICK_WALL),
            CANDLE = Blocks.WHITE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true),
            CANDLE1 = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1).setValue(CandleBlock.LIT, true), CYPRESS = of(Blocks.SPRUCE_LEAVES),
            CYPRESS_LOG = of(Blocks.SPRUCE_LOG);

    /** 名と花を描いた頭骨(骨の棚の上の鉢植え)。女は花、男は蔦と樫の葉(ハルシュタットの描き分け)。 */
    private static final BlockState[] SKULLS = {of(Blocks.POTTED_POPPY), of(Blocks.POTTED_CORNFLOWER), of(Blocks.POTTED_OXEYE_DAISY), of(Blocks.POTTED_ALLIUM),
            of(Blocks.POTTED_FERN), of(Blocks.POTTED_OAK_SAPLING), of(Blocks.POTTED_AZURE_BLUET)};
    private static final BlockState[] WALLS = {COBBLE, BRICKS, MOSSY_COBBLE, ANDESITE};
    private static final BlockState[] UPPER = {WHITE_TERRA, CALCITE, SPRUCE_PLANKS, DARK_PLANKS};

    public static final List<Block> BLOCKS = List.of(Blocks.DIRT, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS,
            Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.POLISHED_ANDESITE, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.CALCITE, Blocks.WHITE_TERRACOTTA,
            Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.GLASS, Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.LANTERN,
            Blocks.SOUL_LANTERN, Blocks.LODESTONE, Blocks.BONE_BLOCK, Blocks.POLISHED_BLACKSTONE, Blocks.IRON_BARS, Blocks.STONE_BRICK_WALL, Blocks.WHITE_CANDLE,
            Blocks.CANDLE, Blocks.SPRUCE_LEAVES, Blocks.SPRUCE_LOG, Blocks.POTTED_POPPY, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_OXEYE_DAISY, Blocks.POTTED_ALLIUM,
            Blocks.POTTED_FERN, Blocks.POTTED_OAK_SAPLING, Blocks.POTTED_AZURE_BLUET, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.SPRUCE_STAIRS,
            Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR, Blocks.STONE_BRICK_STAIRS);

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

    private static BlockState door(Block b, int d, boolean upper) {
        return b.defaultBlockState().setValue(DoorBlock.FACING, dir(d)).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y, f = g + rise(u, v);
        for (int i = f + 1; i < Math.min(col.length, g + 50); i++) col[i] = AIR;
        // 土と、段の土留め(隣より 2 つ以上高い所の側面は石)
        int low = Math.min(Math.min(rise(u + 1, v), rise(u - 1, v)), Math.min(rise(u, v + 1), rise(u, v - 1)));
        boolean wall = f - g - low >= 2;
        for (int i = g; i < f; i++) col[i] = i > g + low ? (Noise.rand01(x, i, z) < 0.35 ? MOSSY_BRICKS : Noise.rand01(z, i, x) < 0.1 ? CRACKED : BRICKS) : DIRT;
        boolean st = lane(u) && rise(u, v) != 3 * tier(v);
        if (square(u, v)) col[f] = Math.abs(u) == SQ_U || v == SQ_V0 || v == SQ_V1 ? MOSSY_BRICKS : Math.floorMod(u + v, 2) == 0 ? BRICKS : ANDESITE;
        else if (st) col[f] = BRICKS;
        else if (lane(u)) col[f] = TownDetail.cobble(x, z, SEED + 1);
        else if (street(v) && rise(u, v) == 3 * tier(v)) col[f] = TownDetail.path(x, z, SEED + 2);
        else col[f] = TownDetail.grass(x, z, SEED + 3);
        if (church(u, v) || u >= CH_U0 - 1 && u <= CH_U1 + 1 && v >= CH_V0 - 1 && v <= CH_V1 + 1) {
            church(x, z, u, v, col, f);
            return;
        }
        if (u >= OS_U0 - 1 && u <= OS_U1 + 1 && v >= OS_V0 - 1 && v <= OS_V1 + 1) {
            ossuary(x, z, u, v, col, f);
            return;
        }
        boolean inside = false;
        for (Building b : BUILDINGS) if (b.ring(u, v)) {
            house(b, x, z, u, v, col, b.floor() - WorldShape.MIN_Y);
            signFor(b, u, v, col, b.floor() - WorldShape.MIN_Y);
            if (b.foot(u, v)) {
                inside = true;
                if (!(u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1())) {
                    TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), role(b), SEED + 50, u, v, col, b.floor() - WorldShape.MIN_Y);
                    TownDetail.furnishSmall(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), null, u, v, col, b.floor() - WorldShape.MIN_Y);   // 作り直し 2026-11-19: 足しと灯り
                    TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, b.floor() - WorldShape.MIN_Y);
                }
            }
        }
        if (inside) return;
        for (Building b : BUILDINGS) if (b.ring(u, v)) return;
        if (u == LODE_U && v == LODE_V) {
            col[f + 1] = LODESTONE;
            return;
        }
        if (gate(u, v, col, f)) return;
        // 段の縁の胸壁(石段の所は空ける)と、石段の脇の灯り
        if (wall && !lane(u)) {
            col[f + 1] = Noise.rand01(x, z, SEED + 4) < 0.3 ? MOSSY_BRICKS : BRICKS;
            if (Math.floorMod(u, 6) == 0) col[f + 2] = CANDLE;
            return;
        }
        if (Math.abs(u) == 2 && Math.floorMod(v, 6) == 0 && v < SQ_V0 - 1 && v > GATE_V + 1) {
            col[f + 1] = FENCE;
            col[f + 2] = Math.floorMod(v, 12) == 0 ? SOUL_LANTERN : LANTERN;
            return;
        }
        if (tier(v) == 3 && grave(x, z, u, v, col, f)) return;
        if (!lane(u) && !street(v)) Detail.PROPS.draw(u, v, col, f);
    }

    private static TownDetail.Role role(Building b) {
        return switch (b.id()) {
            case "shop" -> TownDetail.Role.SHOP;
            case "inn" -> TownDetail.Role.INN;
            default -> TownDetail.Role.HOUSE;
        };
    }

    /** 上の段の墓: 碑(石と彫りの石)、ところどころに蝋燭と魂の灯り、縁に糸杉。 */
    private static boolean grave(int x, int z, int u, int v, BlockState[] col, int f) {
        double r = Math.hypot(u, v);
        if (Math.abs(u) <= 3 || street(v) || v <= GATE_V || rise(u, v) != 9) return false;
        if (u >= CH_U0 - 3 && u <= CH_U1 + 3 && v >= CH_V0 - 3 && v <= CH_V1 + 3) return false;
        if (u >= OS_U0 - 3 && u <= OS_U1 + 3 && v >= OS_V0 - 3 && v <= OS_V1 + 3) return false;
        if (r > 27.5 && Math.floorMod(u * 5 + v * 3, 7) == 0) {
            // 糸杉(細く高い針葉の柱)
            int hh = 5 + Math.floorMod(u + v, 3);
            col[f + 1] = CYPRESS_LOG;
            for (int i = 2; i <= hh; i++) col[f + i] = CYPRESS;
            return true;
        }
        if (Math.floorMod(u, 3) != 0 || Math.floorMod(v, 3) != 0) return false;
        double q = Noise.rand01(x, z, SEED + 30);
        col[f + 1] = q < 0.2 ? CHISELED : q < 0.5 ? BRICK_WALL : q < 0.75 ? MOSSY_BRICKS : ANDESITE;
        if (q > 0.85) col[f + 2] = CANDLE1;
        else if (q < 0.06) {
            col[f + 1] = BRICK_WALL;
            col[f + 2] = SOUL_LANTERN;
        }
        return true;
    }

    /** 死者の都への門: 深層岩の 2 本の柱と梁、下に魂の灯り。脇に低い塀。 */
    private static boolean gate(int u, int v, BlockState[] col, int f) {
        if (v != GATE_V || rise(u, v) < 7) return false;
        int au = Math.abs(u);
        if (au <= 1) {
            col[f + 5] = DEEP_BRICKS;
            col[f + 6] = au == 0 ? DEEP_TILES : AIR;
            if (au == 0) col[f + 4] = SOUL_HANG;
            return true;
        }
        if (au == 2) {
            for (int i = 1; i <= 5; i++) col[f + i] = i == 5 ? DEEP_TILES : DEEP_BRICKS;
            col[f + 6] = SOUL_LANTERN;
            return true;
        }
        for (int i = 1; i <= 2; i++) col[f + i] = DEEP_BRICKS;
        if (au % 4 == 0) col[f + 3] = CANDLE;
        return true;
    }

    // ---- 家

    private static int pick(Building b, int shift, int n) {
        return Math.floorMod(b.variant() >> shift, n);
    }

    /** 山あいの家: 下は石、上は漆喰か板、角と梁は黒い木、急な切妻(棟は扉の面に平行)、扉の脇に吊り灯り。 */
    private static void house(Building b, int x, int z, int u, int v, BlockState[] col, int f) {
        boolean foot = b.foot(u, v);
        boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        BlockState stone = WALLS[pick(b, 3, WALLS.length)], upper = UPPER[pick(b, 6, UPPER.length)];
        Block doorBlock = pick(b, 9, 2) == 0 ? Blocks.SPRUCE_DOOR : Blocks.DARK_OAK_DOOR;
        int[] dc = b.doorCell();
        if (foot) {
            col[f] = edge ? stone : SPRUCE_PLANKS;
            if (edge) for (int y = 1; y <= b.h(); y++) {
                BlockState s;
                if (u == dc[0] && v == dc[1] && y <= 2) s = door(doorBlock, b.door(), y == 2);
                else if (corner) s = DARK_LOG;
                else if (y == b.h()) s = axis(DARK_LOG, (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z);
                else if ((y == 2 || y == 4 && y < b.h()) && Math.floorMod(along, 2) == 1) s = GLASS;
                else s = y <= 2 ? stone : upper;
                col[f + y] = s;
            }
        } else {
            int fu = dc[0] + (b.door() == 1 ? 1 : b.door() == 3 ? -1 : 0), fv = dc[1] + (b.door() == 2 ? 1 : b.door() == 0 ? -1 : 0);
            int su = fu + (b.door() % 2 == 0 ? 2 : 0), sv = fv + (b.door() % 2 == 1 ? 2 : 0);
            if (u == su && v == sv) col[f + 3] = HANG;
        }
        boolean ru = b.door() % 2 == 0;
        int c = ru ? v : u, c0 = (ru ? b.v0() : b.u0()) - 1, c1 = (ru ? b.v1() : b.u1()) + 1, a = ru ? u : v, a0 = ru ? b.u0() : b.v0(), a1 = ru ? b.u1() : b.v1();
        if (c < c0 || c > c1 || a < a0 - 1 || a > a1 + 1) return;
        int e = Math.min(c - c0, c1 - c), w = c1 - c0 + 1, top = f + b.h(), y = top + e;
        Block roof = pick(b, 11, 2) == 0 ? Blocks.DEEPSLATE_TILE_STAIRS : Blocks.DARK_OAK_STAIRS;
        BlockState ridge = roof == Blocks.DEEPSLATE_TILE_STAIRS ? DEEP_TILES : DARK_PLANKS;
        if (w % 2 == 1 && e == w / 2) col[y] = ridge;
        else col[y] = stair(roof, ru ? (c - c0 < c1 - c ? Direction.SOUTH : Direction.NORTH) : (c - c0 < c1 - c ? Direction.EAST : Direction.WEST), false);
        if (e > 0 && !(w % 2 == 1 && e == w / 2)) col[y - 1] = ridge;
        if (foot && (a == a0 || a == a1)) for (int i = top + 1; i < y; i++) col[i] = upper;
        // 煙突(棟の端の近く)
        if (foot && a == a0 + 1 && e == w / 2 - 1 && pick(b, 13, 2) == 0) {
            col[y + 1] = COBBLE;
            col[y + 2] = COBBLE;
        }
    }

    // ---- 礼拝堂

    /**
     * 礼拝堂: 石の身廊(東西 11、南北 7)、高い窓(水色)、正面(東)に扉と丸窓、正面の上に鐘の小塔(尖り屋根と魂の灯り)、
     * 中は長椅子と、西の端に黒い石の祭壇と蝋燭。
     */
    private static void church(int x, int z, int u, int v, BlockState[] col, int f) {
        boolean foot = church(u, v);
        boolean edge = foot && (u == CH_U0 || u == CH_U1 || v == CH_V0 || v == CH_V1);
        boolean corner = (u == CH_U0 || u == CH_U1) && (v == CH_V0 || v == CH_V1);
        int mv = (CH_V0 + CH_V1) / 2;
        if (foot) {
            col[f] = edge ? BRICKS : Math.floorMod(u + v, 2) == 0 ? ANDESITE : CALCITE;
            if (edge) for (int y = 1; y <= CH_H; y++) {
                BlockState s;
                if (u == CH_U1 && Math.abs(v - mv) <= 0 && y <= 3) s = y == 3 ? CHISELED : AIR;
                else if (u == CH_U1 && v == mv && y == 5) s = BLUE_GLASS;
                else if (corner || (v == CH_V0 || v == CH_V1) && Math.floorMod(u - CH_U0, 3) == 0) s = y == CH_H ? CHISELED : MOSSY_BRICKS;
                else if ((v == CH_V0 || v == CH_V1) && y >= 2 && y <= 5) s = BLUE_GLASS;
                else s = Noise.rand01(x, y, z) < 0.15 ? CRACKED : BRICKS;
                col[f + y] = s;
            }
            if (u == CH_U1 && v == mv) {
                col[f + 1] = door(Blocks.DARK_OAK_DOOR, 1, false);
                col[f + 2] = door(Blocks.DARK_OAK_DOOR, 1, true);
            }
            if (!edge) {
                // 祭壇と蝋燭、長椅子(扉からの通り道を空ける)
                if (u == CH_U0 + 1 && Math.abs(v - mv) <= 1) {
                    col[f + 1] = BLACKSTONE;
                    col[f + 2] = v == mv ? SOUL_LANTERN : CANDLE;
                } else if (u >= CH_U0 + 3 && u <= CH_U1 - 2 && Math.floorMod(u - CH_U0, 2) == 1 && Math.abs(v - mv) >= 1)
                    col[f + 1] = stair(Blocks.SPRUCE_STAIRS, Direction.EAST, false);
                if (Math.abs(v - mv) == 0 && Math.floorMod(u, 4) == 0) col[f + CH_H - 1] = SOUL_HANG;
            }
        }
        // 切妻(棟は東西)
        int e = Math.min(v - (CH_V0 - 1), (CH_V1 + 1) - v), y = f + CH_H + e;
        if (u >= CH_U0 - 1 && u <= CH_U1 + 1) {
            if (v == mv) col[y] = DEEP_TILES;
            else col[y] = stair(Blocks.DEEPSLATE_TILE_STAIRS, v < mv ? Direction.SOUTH : Direction.NORTH, false);
            if (e > 0 && v != mv) col[y - 1] = DEEP_TILES;
            if (foot && (u == CH_U0 || u == CH_U1)) for (int i = f + CH_H + 1; i < y; i++) col[i] = u == CH_U1 && v == mv && i == f + CH_H + 2 ? BLUE_GLASS : BRICKS;
        }
        // 鐘の小塔(正面の上、3×3)
        if (u >= CH_U1 - 2 && u <= CH_U1 && Math.abs(v - mv) <= 1) {
            int base = f + CH_H + 4, top = base + 5;
            boolean tc = u != CH_U1 - 1 && v != mv;
            for (int i = base; i <= top; i++) col[i] = tc || i == base || i == top ? BRICKS : AIR;
            if (u == CH_U1 - 1 && v == mv) col[top - 1] = SOUL_HANG;
            int ee = (u == CH_U1 - 1 && v == mv) ? 2 : (u == CH_U1 - 1 || v == mv) ? 1 : 0;
            for (int i = 1; i <= ee * 2 + 1; i++) col[top + i] = DEEP_TILES;
            if (ee == 2) {
                col[top + 6] = FENCE;
                col[top + 7] = SOUL_LANTERN;
            }
        }
    }

    // ---- 骨堂

    /**
     * 骨堂: 石の小さな堂(扉は西、石段の方)。中の三方の壁に骨の棚(骨のブロック 2 段)、棚の上に名と花を描いた頭骨(鉢植え)を並べ、
     * 真ん中に十字の石と蝋燭。正面の扉の両脇は鉄の格子で、通りから中が見える。
     */
    private static void ossuary(int x, int z, int u, int v, BlockState[] col, int f) {
        boolean foot = ossuary(u, v);
        boolean edge = foot && (u == OS_U0 || u == OS_U1 || v == OS_V0 || v == OS_V1);
        boolean corner = (u == OS_U0 || u == OS_U1) && (v == OS_V0 || v == OS_V1);
        int mv = (OS_V0 + OS_V1) / 2;
        if (foot) {
            col[f] = edge ? DEEP_BRICKS : BRICKS;
            if (edge) for (int y = 1; y <= OS_H; y++) {
                BlockState s;
                if (u == OS_U0 && v == mv && y <= 2) s = door(Blocks.SPRUCE_DOOR, 3, y == 2);
                else if (corner) s = DEEP_BRICKS;
                else if (u == OS_U0 && y <= 3 && y >= 2) s = IRON_BARS;
                else s = y == OS_H ? DEEP_BRICKS : Noise.rand01(x, y, z) < 0.3 ? MOSSY_BRICKS : BRICKS;
                col[f + y] = s;
            }
            if (!edge) {
                boolean shelf = u == OS_U1 - 1 || v == OS_V0 + 1 || v == OS_V1 - 1;
                if (shelf && !(u == OS_U0 + 1)) {
                    col[f + 1] = axis(BONE, Direction.Axis.X);
                    col[f + 2] = axis(BONE, Direction.Axis.Z);
                    col[f + 3] = SKULLS[Math.floorMod(Noise.hash(x, z, SEED + 40), SKULLS.length)];
                } else if (u == OS_U0 + 3 && v == mv) {
                    col[f + 1] = CHISELED;
                    col[f + 2] = CANDLE;
                }
                if (u == OS_U0 + 2 && v == mv) col[f + OS_H - 1] = SOUL_HANG;
            }
        }
        // 低い切妻(棟は東西)と、正面の上の十字
        int e = Math.min(v - (OS_V0 - 1), (OS_V1 + 1) - v), y = f + OS_H + e;
        if (u >= OS_U0 - 1 && u <= OS_U1 + 1) {
            col[y] = v == mv ? DEEP_TILES : stair(Blocks.DEEPSLATE_TILE_STAIRS, v < mv ? Direction.SOUTH : Direction.NORTH, false);
            if (foot && (u == OS_U0 || u == OS_U1)) for (int i = f + OS_H + 1; i < y; i++) col[i] = BRICKS;
            if (u == OS_U0 && v == mv) {
                col[y + 1] = BRICK_WALL;
                col[y + 2] = BRICK_WALL;
            }
        }
    }

    // ---- 物

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, -4, SQ_V0 + 1, 2, 1));
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, -5, SQ_V1 - 3, 0, 2));
        p.add(new TownDetail.Prop(TownDetail.Type.BENCH, 7, SQ_V1 - 1, 0, 3));
        TownDetail.Type[] kinds = {TownDetail.Type.WOODPILE, TownDetail.Type.GARDEN, TownDetail.Type.SHED, TownDetail.Type.STONE_LANTERN, TownDetail.Type.FLOWERS,
                TownDetail.Type.LAUNDRY};
        TownDetail.fill(p, R - 8, 6, SEED + 63, NamoriLayout::free, kinds);
        return p;
    }

    private static boolean free(int u, int v) {
        if (Math.hypot(u, v) > EDGE - 4 || Math.abs(u) <= 4 || square(u, v) || street(v) || tier(v) == 3) return false;
        for (int du = -2; du <= 2; du++) for (int dv = -2; dv <= 2; dv++) if (rise(u + du, v + dv) != 3 * tier(v)) return false;
        for (Building b : BUILDINGS) if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
        return true;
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
