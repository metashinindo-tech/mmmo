package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * ノクト湿地の葬送の渡し場の町ミオクリ(P4。純関数。町割り A「弔いの段」: 依頼者の決定 2026-11-14)。
 * ノクトの川が町の東を流れる(川の線は自然の川の中心を測って決める)。西岸は水際から町の高さまで 6 段の石の段(ガート)で、
 * 段には葬送の台・日傘・灯籠、上は川沿いの遊歩道と、川を向いた背の高い段の館(屋上の小さな東屋)。
 * 内側は街道が南北に抜け、その脇に広場(転移地点)と施設(ギルド = 円屋根の館・宿・鍛冶屋・雑貨屋)、葬送の段の上に渡し守の館(細く尖った塔)。
 * 東岸へは舟を並べた浮き橋。東岸は段と舟着きと、墓守の村への道だけ。家は平らな屋根に胸壁、壁は淡い漆喰と泥のレンガ。
 * 参考: ヴァラナシのガート(川へ下りる石段。うち 2 つは火葬の場)。座標は町の中心からの (u, v)。北 = −v。地面の高さは G(水面の 6 つ上)。
 */
public final class MiokuriLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("miokuri");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲(中心からの距離)と、家を置いてよい半径。 */
    public static final int R = 62;
    private static final double HOUSE_R = 57;
    /** 川の中心からの(川に直角の)距離の帯: 水、段(2 列ごとに 1 段上る。6 段)、遊歩道、段の館。 */
    public static final double WET = 10, GHAT = 22, PROM = 27, BAND = 38;
    /** 浮き橋の真ん中の v(幅 3)と、葬送の段(大きな段)の v の範囲。 */
    public static final int BRIDGE_V = -3, MAIN_GHAT_N = -14, MAIN_GHAT_S = 8;
    /** 広場(u0〜u1・v0〜v1)と転移地点(広場の真ん中)。 */
    public static final int SQ_U0 = -27, SQ_U1 = -9, SQ_V0 = -12, SQ_V1 = 6, LODE_U = -18, LODE_V = -3;
    /** 広場から段へ下りる通り(|v − BRIDGE_V| ≤ 2)。 */
    private static final int GHAT_ST = 2;
    /** 北と南の横道(v = ±LANE_V ± 1)。 */
    private static final int LANE_N = -32, LANE_S = 26;
    /** 東岸の道の v。 */
    public static final int EAST_ROAD_V = BRIDGE_V;

    private static final int SEED = WorldShape.SEED + 3100;
    private static final int OFF = R + 10;
    /** 川の中心の u(v ごと。自然の川の中心を測って、なだらかにした物)。 */
    private static final double[] RIVER = river();

    public enum Kind { HOUSE, FACILITY }

    /** 型: 段の館(川沿い。背が高く、屋上の東屋と張り出し窓)、平屋根の家、円屋根の館(ギルド)、渡し守の館(尖った塔)。 */
    public enum Style { GHAT, FLAT, DOME, FERRY }

    /** 建物: 壁の範囲・壁の高さ h・扉の向き door(0 北・1 東・2 南・3 西)・材の乱数。 */
    public record Building(String id, Kind kind, Style style, int u0, int v0, int u1, int v1, int h, int door, int variant) {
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

        public int[] front() {
            int[] c = doorCell();
            return new int[] {c[0] + (door == 1 ? 1 : door == 3 ? -1 : 0), c[1] + (door == 2 ? 1 : door == 0 ? -1 : 0)};
        }
    }

    public static final List<Building> BUILDINGS = new ArrayList<>();

    static {
        buildings();
    }

    private MiokuriLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 川

    private static double[] river() {
        double[] raw = new double[OFF * 2 + 1];
        for (int v = -OFF; v <= OFF; v++) {
            double best = Double.MAX_VALUE;
            int at = 0;
            for (int u = -40; u <= 100; u++) {
                double d = Continent.riverDist(CX + u, CZ + v, 200);
                if (d < best) {
                    best = d;
                    at = u;
                }
            }
            raw[v + OFF] = at;
        }
        double[] out = new double[raw.length];
        for (int i = 0; i < raw.length; i++) {
            double sum = 0;
            int n = 0;
            for (int j = Math.max(0, i - 8); j <= Math.min(raw.length - 1, i + 8); j++) {
                sum += raw[j];
                n++;
            }
            out[i] = sum / n;
        }
        return out;
    }

    /** 川の中心の u。 */
    public static double cu(int v) {
        return RIVER[Math.max(0, Math.min(RIVER.length - 1, v + OFF))];
    }

    /** 川に直角の、符号つきの距離(東岸が正)。 */
    public static double side(int u, int v) {
        double k = (cu(v + 4) - cu(v - 4)) / 8.0;
        return (u - cu(v)) / Math.sqrt(1 + k * k);
    }

    // ---- 街道(町の西寄りを南北に抜ける。WorldLayout.ROADS の線のまま)

    /** 街道の真ん中の u。 */
    static double mainU(int v) {
        // 街道の線 (1500, −2100) → (1450, −1700)
        double z = CZ + v;
        return 1500 - (z + 2100) * 50.0 / 400.0 - CX;
    }

    // ---- 間取り

    private static Building rect(String id, Kind kind, Style style, int u0, int v0, int u1, int v1, int h, int door, int salt) {
        return new Building(id, kind, style, u0, v0, u1, v1, h, door, Noise.hash(salt, u0 * 31 + v0, SEED));
    }

    private static void buildings() {
        List<Building> b = BUILDINGS;
        // 施設: 広場の北 = ギルド(円屋根の館)、南 = 宿、街道の西 = 鍛冶屋と雑貨屋、葬送の段の上 = 渡し守の館
        b.add(rect("guild", Kind.FACILITY, Style.DOME, -27, -27, -12, -16, 7, 2, 1));
        b.add(rect("inn", Kind.FACILITY, Style.FLAT, -27, 10, -13, 20, 9, 0, 2));
        b.add(rect("smith", Kind.FACILITY, Style.FLAT, -46, -15, -37, -5, 6, 1, 3));
        b.add(rect("general", Kind.FACILITY, Style.FLAT, -46, 0, -37, 9, 6, 1, 4));
        int fu1 = ghatEdge(-22, -10);
        b.add(rect("ferry_hall", Kind.FACILITY, Style.FERRY, fu1 - 9, -22, fu1, -10, 9, 1, 5));
        // 段の館: 川を向いて並ぶ(扉は遊歩道へ)
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            int v = sgn < 0 ? BRIDGE_V - GHAT_ST - 2 : BRIDGE_V + GHAT_ST + 2, n = 0;
            while (Math.abs(v) <= 58) {
                int h = Noise.hash(v, sgn, SEED + 7);
                int w = 5 + Math.floorMod(h, 3), d = 7 + Math.floorMod(h >> 3, 3);
                int v0 = sgn < 0 ? v - w + 1 : v, v1 = sgn < 0 ? v : v + w - 1;
                int u1 = ghatEdge(v0, v1);
                Building gb = new Building("ghat_" + (sgn < 0 ? "n" : "s") + n, Kind.HOUSE, Style.GHAT, u1 - d + 1, v0, u1, v1, 8 + Math.floorMod(h >> 6, 4), 1, h);
                if (fits(gb)) {
                    b.add(gb);
                    n++;
                    v += sgn * (w + 2);
                } else v += sgn;
            }
        }
        // 街道の西の家並み(扉は街道へ)
        int n = 0;
        for (int v = -56; v <= 56; ) {
            int h = Noise.hash(v, 3, SEED + 9);
            int w = 5 + Math.floorMod(h, 3), d = 6 + Math.floorMod(h >> 3, 3);
            int u1 = (int) Math.floor(Math.min(mainU(v), mainU(v + w - 1))) - 5;
            Building wb = new Building("row_w" + n, Kind.HOUSE, Style.FLAT, u1 - d + 1, v, u1, v + w - 1, 5 + Math.floorMod(h >> 6, 3), 1, h);
            if (fits(wb)) {
                b.add(wb);
                n++;
                v += w + 2;
            } else v++;
        }
        // 残りの空き地(扉は一番近い通りの向き)
        n = 0;
        for (int gv = -56; gv <= 56; gv += 3) for (int gu = -56; gu <= 30; gu += 3) {
            int h = Noise.hash(gu, gv, SEED + 11);
            int w = 5 + Math.floorMod(h, 3), d = 6 + Math.floorMod(h >> 3, 3);
            int u0 = gu - w / 2, v0 = gv - d / 2;
            int door = nearestStreet(u0, v0, u0 + w - 1, v0 + d - 1);
            Building fb = new Building("fill_" + n, Kind.HOUSE, Style.FLAT, u0, v0, u0 + w - 1, v0 + d - 1, 5 + Math.floorMod(h >> 6, 3), door, h);
            if (fits(fb)) {
                b.add(fb);
                n++;
            }
        }
    }

    /** 段の館の川側の壁の u(その範囲の全部の列で、遊歩道の外 = 川から PROM 以上)。 */
    private static int ghatEdge(int v0, int v1) {
        int best = Integer.MAX_VALUE;
        for (int v = v0 - 1; v <= v1 + 1; v++) {
            int u = (int) Math.floor(cu(v));
            while (-side(u, v) < PROM + 1) u--;
            best = Math.min(best, u);
        }
        return best;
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

    /** 置けるか: 半径の中・西岸の陸(段の館の帯より内)・通りに掛からない・ほかの建物から 2 空ける・扉の前が空いている。 */
    private static boolean fits(Building b) {
        for (int u = b.u0() - 1; u <= b.u1() + 1; u++) for (int v = b.v0() - 1; v <= b.v1() + 1; v++) {
            if (Math.hypot(u, v) > HOUSE_R) return false;
            if (-side(u, v) < PROM) return false;
            if (street(u, v)) return false;
        }
        if (b.style() != Style.GHAT) for (int u = b.u0(); u <= b.u1(); u++) for (int v = b.v0(); v <= b.v1(); v++) if (-side(u, v) < BAND) return false;
        for (Building o : BUILDINGS) {
            if (b.u0() - 2 <= o.u1() && b.u1() + 2 >= o.u0() && b.v0() - 2 <= o.v1() && b.v1() + 2 >= o.v0()) return false;
        }
        return true;
    }

    /** 西岸の通り(街道・広場・段へ下りる通り・北と南の横道)。遊歩道と段は別。 */
    static boolean street(int u, int v) {
        if (u >= SQ_U0 && u <= SQ_U1 && v >= SQ_V0 && v <= SQ_V1) return true;
        if (Math.abs(u - mainU(v)) <= 2.5) return true;
        double t = -side(u, v);
        if (t < PROM) return false;
        if (Math.abs(v - BRIDGE_V) <= GHAT_ST && u > SQ_U1) return true;
        return (Math.abs(v - LANE_N) <= 1 || Math.abs(v - LANE_S) <= 1) && u > mainU(v);
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), MUD = of(Blocks.MUD), GRAVEL = of(Blocks.GRAVEL),
            STONE_BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), CRACKED = of(Blocks.CRACKED_STONE_BRICKS),
            TUFF_BRICKS = of(Blocks.TUFF_BRICKS), TUFF = of(Blocks.TUFF), POLISHED_TUFF = of(Blocks.POLISHED_TUFF), CHISELED_TUFF = of(Blocks.CHISELED_TUFF_BRICKS),
            ANDESITE = of(Blocks.POLISHED_ANDESITE), MUD_BRICKS = of(Blocks.MUD_BRICKS), PACKED_MUD = of(Blocks.PACKED_MUD),
            WHITE_TERRA = of(Blocks.WHITE_TERRACOTTA), GRAY_TERRA = of(Blocks.LIGHT_GRAY_TERRACOTTA), PINK_TERRA = of(Blocks.PINK_TERRACOTTA),
            YELLOW_TERRA = of(Blocks.YELLOW_TERRACOTTA), CYAN_TERRA = of(Blocks.CYAN_TERRACOTTA), ORANGE_TERRA = of(Blocks.ORANGE_TERRACOTTA),
            CALCITE = of(Blocks.CALCITE), SAND = of(Blocks.SMOOTH_SANDSTONE), BLACKSTONE = of(Blocks.POLISHED_BLACKSTONE_BRICKS),
            DEEP_TILES = of(Blocks.DEEPSLATE_TILES), SPRUCE_PLANKS = of(Blocks.SPRUCE_PLANKS), DARK_PLANKS = of(Blocks.DARK_OAK_PLANKS),
            DARK_LOG = of(Blocks.DARK_OAK_LOG), FENCE = of(Blocks.DARK_OAK_FENCE), GLASS = of(Blocks.GLASS), IRON_BARS = of(Blocks.IRON_BARS),
            LANTERN = of(Blocks.LANTERN), SOUL_LANTERN = of(Blocks.SOUL_LANTERN), HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            SOUL_HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), TUFF_WALL = of(Blocks.TUFF_BRICK_WALL),
            WHITE_WOOL = of(Blocks.WHITE_WOOL), ORANGE_WOOL = of(Blocks.ORANGE_WOOL), ANVIL = of(Blocks.ANVIL), CAULDRON = of(Blocks.CAULDRON),
            LODESTONE = of(Blocks.LODESTONE), OXI = of(Blocks.OXIDIZED_CUT_COPPER), MOSS_CARPET = of(Blocks.MOSS_CARPET), AZALEA = of(Blocks.FLOWERING_AZALEA),
            CANDLES = Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 3).setValue(net.minecraft.world.level.block.CandleBlock.LIT, true),
            TUFF_SLAB = Blocks.TUFF_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            TUFF_TOP = Blocks.TUFF_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
            SPRUCE_SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            DARK_SLAB = Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            DEEP_SLAB = Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            MUD_SLAB = Blocks.MUD_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            WILLOW = Blocks.MANGROVE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), MANGROVE_LOG = of(Blocks.MANGROVE_LOG);

    /** 家ごとの漆喰の色と、腰の石。 */
    private static final BlockState[] PLASTERS = {WHITE_TERRA, GRAY_TERRA, PINK_TERRA, YELLOW_TERRA, CALCITE, WHITE_TERRA, PACKED_MUD, SAND};
    private static final BlockState[] BASES = {TUFF_BRICKS, MUD_BRICKS, STONE_BRICKS, TUFF_BRICKS, PACKED_MUD};
    private static final BlockState[] DOOR_COLORS = {CYAN_TERRA, ORANGE_TERRA, CYAN_TERRA, DARK_PLANKS};

    /** このファイルが使うブロック(WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.MUD, Blocks.GRAVEL, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS, Blocks.TUFF_BRICKS, Blocks.TUFF, Blocks.POLISHED_TUFF, Blocks.CHISELED_TUFF_BRICKS, Blocks.POLISHED_ANDESITE,
            Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.WHITE_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.YELLOW_TERRACOTTA,
            Blocks.CYAN_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.CALCITE, Blocks.SMOOTH_SANDSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.DEEPSLATE_TILES,
            Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.GLASS, Blocks.IRON_BARS, Blocks.LANTERN,
            Blocks.SOUL_LANTERN, Blocks.TUFF_BRICK_WALL, Blocks.WHITE_WOOL, Blocks.ORANGE_WOOL, Blocks.ANVIL, Blocks.CAULDRON, Blocks.LODESTONE,
            Blocks.OXIDIZED_CUT_COPPER, Blocks.OXIDIZED_CUT_COPPER_STAIRS, Blocks.MOSS_CARPET, Blocks.FLOWERING_AZALEA, Blocks.CANDLE, Blocks.TUFF_BRICK_SLAB,
            Blocks.TUFF_BRICK_STAIRS, Blocks.SPRUCE_SLAB, Blocks.DARK_OAK_SLAB, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.MUD_BRICK_SLAB,
            Blocks.STONE_BRICK_STAIRS, Blocks.CALCITE, Blocks.DARK_OAK_DOOR, Blocks.SPRUCE_DOOR, Blocks.MANGROVE_DOOR, Blocks.MANGROVE_LEAVES, Blocks.MANGROVE_LOG,
            Blocks.DARK_OAK_STAIRS);

    private static BlockState stair(Block b, Direction facing, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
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

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 40); i++) col[i] = AIR;
        double s = side(u, v), t = Math.abs(s);
        int sea = WorldShape.SEA - WorldShape.MIN_Y;
        if (t < WET) {
            water(x, z, u, v, col, g, sea);
            return;
        }
        if (t < GHAT) {
            ghat(x, z, u, v, s, t, col, g, sea);
            return;
        }
        ground(x, z, u, v, s, t, col, g);
        if (s > 0) {
            // 東岸: 遊歩道の灯りと、墓守の村への道
            if (Math.abs(v - EAST_ROAD_V) <= 1) col[g] = TownDetail.path(x, z, SEED + 20);
            else if (t < PROM && Math.floorMod(v, 8) == 0) post(col, g, true);
            return;
        }
        if (u == LODE_U && v == LODE_V) {
            col[g + 1] = LODESTONE;
            return;
        }
        boolean inside = false;
        for (Building b : BUILDINGS) if (b.ring(u, v)) building(b, u, v, col, g);
        for (Building b : BUILDINGS) if (b.ring(u, v)) signFor(b, u, v, col, g);
        for (Building b : BUILDINGS) {
            if (!b.foot(u, v)) continue;
            inside = true;
            if (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1()) continue;
            TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), role(b), SEED + 50, u, v, col, g);
            TownDetail.furnishSmall(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), null, u, v, col, g);   // 作り直し 2026-11-19: 足しと灯り
            TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g);
        }
        if (inside) return;
        for (Building b : BUILDINGS) if (b.ring(u, v)) return;
        if (t < PROM) {
            // 遊歩道: 段の縁の灯りの柱と石の灯籠
            if (t < GHAT + 1 && Math.floorMod(v, 7) == 0 && Math.abs(v - BRIDGE_V) > 3) post(col, g, false);
            return;
        }
        if (lamp(u, v)) {
            post(col, g, false);
            return;
        }
        if (willow(u, v, col, g)) return;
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

    /** 灯りの柱(黒い木の柱に吊るした灯り。soul = 魂の灯り)。 */
    private static void post(BlockState[] col, int g, boolean soul) {
        col[g + 1] = TUFF_BRICKS;
        col[g + 2] = FENCE;
        col[g + 3] = FENCE;
        col[g + 4] = soul ? SOUL_LANTERN : LANTERN;
    }

    private static boolean lamp(int u, int v) {
        if (Math.abs(u - mainU(v)) <= 3.5 && Math.abs(u - mainU(v)) > 2.5 && Math.floorMod(v, 9) == 0) return true;
        return (u == SQ_U0 - 1 || u == SQ_U1 + 1) && (v == SQ_V0 || v == SQ_V1);
    }

    private static final int[][] WILLOWS = {{-52, -30}, {-50, 34}, {-30, 44}, {-36, -46}};

    private static boolean willow(int u, int v, BlockState[] col, int g) {
        for (int[] w : WILLOWS) {
            int du = u - w[0], dv = v - w[1];
            if (Math.abs(du) > 3 || Math.abs(dv) > 3) continue;
            if (du == 0 && dv == 0) {
                for (int i = 1; i <= 6; i++) col[g + i] = MANGROVE_LOG;
                for (int i = 7; i <= 8; i++) col[g + i] = WILLOW;
                return true;
            }
            int d = Math.abs(du) + Math.abs(dv);
            if (d <= 4) {
                col[g + 7] = WILLOW;
                if (d <= 2) col[g + 8] = WILLOW;
                if (d >= 3 && Noise.rand01(u * 7 + w[0], v * 5 + w[1], SEED + 81) < 0.6) {
                    int len = 1 + (int) (Noise.rand01(u, v, SEED + 82) * 3);
                    for (int i = 0; i < len; i++) col[g + 6 - i] = WILLOW;
                }
            }
            return false;
        }
        return false;
    }

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        // 広場: 掲示板・井戸・腰掛け・石の灯籠
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, SQ_U0 + 3, SQ_V0 + 2, 2, 1));
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, SQ_U1 - 3, SQ_V1 - 3, 0, 2));
        p.add(new TownDetail.Prop(TownDetail.Type.BENCH, SQ_U0 + 2, SQ_V1 - 2, 1, 3));
        p.add(new TownDetail.Prop(TownDetail.Type.STONE_LANTERN, SQ_U1 - 2, SQ_V0 + 2, 0, 4));
        TownDetail.Type[] kinds = {TownDetail.Type.NET_RACK, TownDetail.Type.FISH_RACK, TownDetail.Type.WOODPILE, TownDetail.Type.LAUNDRY,
                TownDetail.Type.SHED, TownDetail.Type.FLOWERS, TownDetail.Type.GARDEN, TownDetail.Type.CRATES, TownDetail.Type.STONE_LANTERN};
        TownDetail.fill(p, (int) HOUSE_R, 6, SEED + 63, MiokuriLayout::free, kinds);
        return p;
    }

    private static boolean free(int u, int v) {
        if (Math.hypot(u, v) > HOUSE_R || -side(u, v) < PROM + 1 || street(u, v) || lamp(u, v)) return false;
        if (Math.abs(u - LODE_U) <= 9 && Math.abs(v - LODE_V) <= 9) return false;
        for (Building b : BUILDINGS) if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
        for (int[] w : WILLOWS) if (Math.abs(u - w[0]) <= 4 && Math.abs(v - w[1]) <= 4) return false;
        return true;
    }

    // ---- 地面

    private static void ground(int x, int z, int u, int v, double s, double t, BlockState[] col, int g) {
        col[g - 1] = PACKED_MUD;
        if (t < PROM) {
            // 段の上の遊歩道(段の縁は磨いた凝灰岩)
            col[g] = t < GHAT + 1 ? POLISHED_TUFF : Noise.rand01(x, z, SEED + 21) < 0.7 ? TUFF_BRICKS : STONE_BRICKS;
            return;
        }
        if (s > 0) {
            col[g] = TownDetail.grass(x, z, SEED + 22);
            return;
        }
        if (u >= SQ_U0 && u <= SQ_U1 && v >= SQ_V0 && v <= SQ_V1) {
            // 広場: 転移地点を真ん中にした同心の輪
            int r = Math.max(Math.abs(u - LODE_U), Math.abs(v - LODE_V));
            col[g] = r % 3 == 0 ? CHISELED_TUFF : r % 3 == 1 ? POLISHED_TUFF : TUFF_BRICKS;
            return;
        }
        if (street(u, v)) {
            col[g] = Math.abs(u - mainU(v)) <= 2.5 ? TownDetail.cobble(x, z, SEED + 23) : TownDetail.path(x, z, SEED + 24);
            return;
        }
        double q = Noise.fbm(x / 7.0, z / 7.0, 2, SEED + 25);
        col[g] = q < 0.35 ? PACKED_MUD : q < 0.55 ? TownDetail.grass(x, z, SEED + 26) : q < 0.7 ? GRAVEL : TownDetail.path(x, z, SEED + 27);
    }

    // ---- 川と浮き橋と舟

    private static void water(int x, int z, int u, int v, BlockState[] col, int g, int sea) {
        col[sea - 4] = MUD;
        for (int i = sea - 3; i <= sea; i++) col[i] = WATER;
        for (int i = sea + 1; i <= g; i++) col[i] = AIR;
        int dv = v - BRIDGE_V;
        if (Math.abs(dv) <= 1) {
            // 浮き橋: 板の床(水面の 1 つ上)、両脇に綱(柵)、4 列ごとに舟(下に濃い木の舟底)、6 列ごとに魂の灯り
            int a = (int) Math.floor(side(u, v) + 100);
            col[sea + 1] = Math.abs(dv) == 1 ? DARK_PLANKS : SPRUCE_PLANKS;
            if (Math.floorMod(a, 5) != 4) col[sea] = DARK_PLANKS;
            if (Math.abs(dv) == 1) {
                col[sea + 2] = FENCE;
                if (Math.floorMod(a, 6) == 0) {
                    col[sea + 3] = FENCE;
                    col[sea + 4] = SOUL_LANTERN;
                }
            }
            return;
        }
        // 繋いだ弔いの舟(段の下の水際)
        int[] boats = {-26, -16, 12, 22, 34};
        double sd = side(u, v);
        for (int bv : boats) {
            if (v >= bv && v <= bv + 4 && sd > -WET + 1 && sd < -WET + 3.5) {
                col[sea + 1] = (v == bv || v == bv + 4) ? stair(Blocks.DARK_OAK_STAIRS, v == bv ? Direction.SOUTH : Direction.NORTH, false) : DARK_SLAB;
                if (v == bv + 2 && sd < -WET + 2.5) {
                    col[sea + 2] = FENCE;
                    col[sea + 3] = SOUL_LANTERN;
                }
                return;
            }
        }
        // 流した灯籠(水面の睡蓮の上の魂の灯り)
        if (Noise.rand01(x, z, SEED + 30) < 0.004) {
            col[sea + 1] = of(Blocks.LILY_PAD);
            col[sea + 2] = SOUL_LANTERN;
        }
    }

    /** 段(ガート): 川から 2 列ごとに 1 段上る石段。葬送の段には台と棺台と灯り、ほかは日傘と灯籠。 */
    private static void ghat(int x, int z, int u, int v, double s, double t, BlockState[] col, int g, int sea) {
        int level = Math.min(5, (int) ((t - WET) / 2));
        int top = sea + 1 + level;
        for (int i = sea - 4; i <= top; i++) col[i] = i < top - 1 ? STONE_BRICKS : Noise.rand01(x, z * 3 + i, SEED + 40) < 0.15 ? MOSSY_BRICKS : TUFF_BRICKS;
        for (int i = top + 1; i <= g + 1; i++) col[i] = AIR;
        // 段の鼻は階段(上る向き)
        boolean edge = (int) ((t + 1 - WET) / 2) != level || t + 1 >= GHAT;
        if (edge && level < 5) {
            Direction up = s < 0 ? Direction.WEST : Direction.EAST;
            col[top] = stair(Blocks.TUFF_BRICK_STAIRS, up, false);
        }
        if (s > 0) return;
        boolean main = v >= MAIN_GHAT_N && v <= MAIN_GHAT_S;
        if (Math.abs(v - BRIDGE_V) <= 1) {
            col[top] = POLISHED_TUFF;
            return;
        }
        if (main) {
            // 葬送の台(浮き橋の両脇): 3 段目の高さの広い台、真ん中に棺台、四隅に魂の灯り
            int pv = v < BRIDGE_V ? (MAIN_GHAT_N + BRIDGE_V - 2) / 2 : (MAIN_GHAT_S + BRIDGE_V + 2) / 2;
            int dv = Math.abs(v - pv);
            if (dv <= 3 && t >= WET + 2 && t < WET + 9) {
                int py = sea + 4;
                for (int i = sea - 4; i <= py; i++) col[i] = i == py ? BLACKSTONE : STONE_BRICKS;
                for (int i = py + 1; i <= g + 1; i++) col[i] = AIR;
                boolean corner = dv == 3 && (t < WET + 3 || t >= WET + 8);
                if (corner) {
                    col[py + 1] = FENCE;
                    col[py + 2] = SOUL_LANTERN;
                }
                if (dv <= 1 && t >= WET + 4.5 && t < WET + 6.5) {
                    col[py + 1] = DARK_LOG;
                    col[py + 2] = dv == 0 ? WHITE_WOOL : DARK_SLAB;
                }
                return;
            }
            if (level == 0 && Math.floorMod(v, 2) == 0) col[top + 1] = CANDLES;
            return;
        }
        // 日傘(段の中ほど、9 列ごと): 柱と 3×3 の布の笠
        int pv = Math.floorMod(v + 4, 9) - 4;
        double pt = WET + 7;
        if (Math.abs(pv) <= 1 && Math.abs(t - pt) <= 1.5) {
            int canopy = sea + 1 + 3 + 3;
            col[canopy] = (Math.abs(pv) + (int) Math.abs(t - pt)) % 2 == 0 ? ORANGE_WOOL : WHITE_WOOL;
            if (pv == 0 && Math.abs(t - pt) < 0.5) for (int i = top + 1; i < canopy; i++) col[i] = FENCE;
            return;
        }
        // 一番下の段の灯籠、ところどころの石の灯籠
        if (level == 0 && Math.floorMod(v, 5) == 0) col[top + 1] = SOUL_LANTERN;
        else if (level == 3 && Math.floorMod(v, 9) == 0) {
            col[top + 1] = TUFF_WALL;
            col[top + 2] = LANTERN;
        }
    }

    // ---- 建物

    private static boolean bit(Building b, int n) {
        return ((b.variant() >> n) & 1) == 1;
    }

    private static int pick(Building b, int shift, int n) {
        return Math.floorMod(b.variant() >> shift, n);
    }

    private static boolean doorAt(Building b, int u, int v) {
        int[] c = b.doorCell();
        return u == c[0] && v == c[1];
    }

    private static void building(Building b, int u, int v, BlockState[] col, int g) {
        int top = g + b.h();
        boolean foot = b.foot(u, v);
        boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        BlockState plaster = PLASTERS[pick(b, 3, PLASTERS.length)], base = BASES[pick(b, 6, BASES.length)];
        if (b.id().equals("guild") || b.id().equals("ferry_hall")) {
            plaster = CALCITE;
            base = TUFF_BRICKS;
        }
        if (foot) {
            col[g] = edge ? base : SPRUCE_PLANKS;
            if (edge) {
                for (int y = 1; y <= b.h(); y++) {
                    BlockState s;
                    if (doorAt(b, u, v) && y <= 2) s = door(b.style() == Style.FLAT ? Blocks.SPRUCE_DOOR : Blocks.DARK_OAK_DOOR, dir(b.door()), y == 2);
                    else if (doorAt(b, u, v) && y == 3) s = DOOR_COLORS[pick(b, 12, DOOR_COLORS.length)];
                    else if (y <= 2 || (b.style() == Style.GHAT && y == 3)) s = corner ? TUFF_BRICKS : base;
                    else if (corner) s = b.style() == Style.FLAT ? plaster : TUFF_BRICKS;
                    else if (y == b.h()) s = TUFF_BRICKS;
                    else if (window(b, along, y)) s = GLASS;
                    else if (archHead(b, along, y)) s = stair(Blocks.TUFF_BRICK_STAIRS, outward(b, u, v), true);
                    else s = plaster;
                    col[g + y] = s;
                }
            } else {
                // 平らな屋根
                col[top] = b.style() == Style.DOME ? TUFF_BRICKS : PACKED_MUD;
                if (b.style() == Style.FLAT && bit(b, 2) && Noise.rand01(u, v, SEED + 60) < 0.5) col[top + 1] = MOSS_CARPET;
            }
            // 胸壁(一つおき)
            if (edge) {
                col[top + 1] = Math.floorMod(along, 2) == 0 || corner ? TUFF_BRICKS : TUFF_SLAB;
            }
            interior(b, u, v, edge, col, g);
        } else {
            outside(b, u, v, col, g);
        }
        switch (b.style()) {
            case DOME -> dome(b, u, v, col, top);
            case FERRY -> spire(b, u, v, col, g, top);
            case GHAT -> pavilions(b, u, v, col, top);
            case FLAT -> {
                if (bit(b, 4)) pavilions(b, u, v, col, top);
            }
        }
    }

    private static Direction outward(Building b, int u, int v) {
        return u == b.u0() ? Direction.WEST : u == b.u1() ? Direction.EAST : v == b.v0() ? Direction.NORTH : Direction.SOUTH;
    }

    /** 窓: 2 列ごと、段の館は 3 階分、平屋根の家は 1〜2 階。 */
    private static boolean window(Building b, int along, int y) {
        if (Math.floorMod(along, 2) != 1) return false;
        if (b.style() == Style.GHAT || b.style() == Style.FERRY) return y == 4 || y == 5 || y == 7 || (y == 8 && b.h() >= 10);
        return y == 3 || (y == 5 && b.h() >= 7);
    }

    /** 窓の上の拱(逆さの階段)。 */
    private static boolean archHead(Building b, int along, int y) {
        if (Math.floorMod(along, 2) != 1) return false;
        if (b.style() == Style.GHAT || b.style() == Style.FERRY) return y == 6 || (y == 9 && b.h() >= 11);
        return y == 4 || (y == 6 && b.h() >= 8);
    }

    private static void interior(Building b, int u, int v, boolean edge, BlockState[] col, int g) {
        if (edge) return;
        int[] c = b.center();
        if (b.id().equals("smith") && u == c[0] - 2 && v == b.v0() + 2) {
            col[g] = of(Blocks.MAGMA_BLOCK);
            col[g + 1] = IRON_BARS;
        }
    }

    /** 壁の外: 扉の脇の灯り、川側の張り出し窓(段の館)、雑貨屋の日よけ、鍛冶屋の金床と水槽。 */
    private static void outside(Building b, int u, int v, BlockState[] col, int g) {
        int[] fr = b.front();
        int su = fr[0] + (b.door() % 2 == 0 ? 2 : 0), sv = fr[1] + (b.door() % 2 == 1 ? 2 : 0);
        int ou = fr[0] - (b.door() % 2 == 0 ? 2 : 0), ov = fr[1] - (b.door() % 2 == 1 ? 2 : 0);
        if (u == su && v == sv) {
            col[g + 3] = HANG;
            return;
        }
        if (u == ou && v == ov) {
            if (b.id().equals("smith")) col[g + 1] = ANVIL;
            else if (b.id().equals("general")) col[g + 1] = AZALEA;
            return;
        }
        // 段の館の川側の張り出し窓(2 階、扉の上を外す)
        if (b.style() == Style.GHAT && u == b.u1() + 1 && v > b.v0() && v < b.v1() && Math.abs(v - fr[1]) >= 1) {
            col[g + 4] = TUFF_TOP;
            col[g + 5] = Math.floorMod(v, 2) == 0 ? FENCE : GLASS;
            col[g + 6] = DEEP_SLAB;
        }
        if (b.id().equals("general") && u == b.u1() + 1 && v >= b.v0() && v <= b.v1()) col[g + 4] = Math.floorMod(v, 2) == 0 ? ORANGE_WOOL : WHITE_WOOL;
    }

    /** 屋上の東屋(川側の角に 3×3 の柱と小さな円屋根)。 */
    private static void pavilions(Building b, int u, int v, BlockState[] col, int top) {
        int[][] at = b.style() == Style.GHAT ? new int[][] {{b.u1() - 1, b.v0() + 1}, {b.u1() - 1, b.v1() - 1}} : new int[][] {{b.u1() - 1, b.v0() + 1}};
        for (int[] p : at) {
            int du = Math.abs(u - p[0]), dv = Math.abs(v - p[1]);
            if (du > 1 || dv > 1) continue;
            if (du == 1 && dv == 1) for (int i = top + 1; i <= top + 3; i++) col[i] = TUFF_WALL;
            else if (du + dv == 1) col[top + 1] = AIR;
            col[top + 4] = du + dv == 0 ? CALCITE : du == 1 && dv == 1 ? TUFF_SLAB
                    : stair(Blocks.DEEPSLATE_TILE_STAIRS, du == 1 ? (u < p[0] ? Direction.EAST : Direction.WEST) : (v < p[1] ? Direction.SOUTH : Direction.NORTH), false);
            if (du + dv == 0) {
                col[top + 5] = DEEP_TILES;
                col[top + 6] = FENCE;
                col[top + 7] = SOUL_LANTERN;
                col[top + 3] = SOUL_HANG;
            }
        }
    }

    /** ギルドの円屋根(白い太鼓の上に緑青の半球、上に灯り)。 */
    private static void dome(Building b, int u, int v, BlockState[] col, int top) {
        int[] c = b.center();
        double d = Math.hypot(u - c[0], v - c[1]);
        if (d > 5.5) return;
        for (int i = top + 1; i <= top + 3; i++) col[i] = d > 4.5 ? ((i == top + 2 && ((u + v) & 1) == 0) ? GLASS : CALCITE) : AIR;
        int y = top + 4 + (int) Math.round(Math.sqrt(Math.max(0, 30.25 - d * d)) * 0.9);
        for (int i = top + 4; i <= y; i++) col[i] = i == y || d > 4.5 ? OXI : AIR;
        if (d < 0.8) {
            col[y + 1] = CALCITE;
            col[y + 2] = FENCE;
            col[y + 3] = LANTERN;
            col[top + 4] = HANG;
        }
    }

    /** 渡し守の館の尖った塔(奥の角に 5×5、段ごとに細る石の塔。上に魂の灯り)。 */
    private static void spire(Building b, int u, int v, BlockState[] col, int g, int top) {
        int tu = b.u0() + 2, tv = b.v0() + 2, du = Math.abs(u - tu), dv = Math.abs(v - tv);
        if (du > 2 || dv > 2) return;
        int m = Math.max(du, dv);
        for (int i = top + 1; i <= top + 6; i++) col[i] = m == 2 ? (i == top + 4 && (du == 0 || dv == 0) ? GLASS : TUFF_BRICKS) : AIR;
        int[] rise = {14, 11, 8};
        int ry = top + 6 + rise[m], from = m == 2 ? top + 7 : top + 7 + rise[m + 1];
        for (int i = top + 7; i <= ry; i++) col[i] = i < from ? AIR : m == 2 && i % 3 == 0 ? CHISELED_TUFF : TUFF_BRICKS;
        if (m == 1 && (du == 0 || dv == 0)) col[ry - 1] = AIR;
        if (m == 0) {
            col[ry + 1] = TUFF_WALL;
            col[ry + 2] = SOUL_LANTERN;
        }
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
