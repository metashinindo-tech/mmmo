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
 * ノクト湿地の薬師と泥炭の町ニガヨモ(P4。純関数。町割り A「薬草園と泥炭の段」: 依頼者の決定 2026-11-14)。
 * 北(緑の沼地の側)が町の本体: 広場(転移地点)、北にギルド(石と芝土の屋根に灯りを吊るした小屋根)、東に薬師の館(石の 1 階、乾し草を吊るす格子の 2 階)と
 * 石垣で囲んだ薬草園(盛り土の畝を 2 列に並べ、畝ごとに 1 種類の草。真ん中に水盤)、西に宿と鍛冶屋。家は芝土の屋根の低い小屋と、背の高い乾し小屋。
 * 南(枯れ木の沼の側)は泥炭の掘り場: 段々に切り込んだ掘り跡と底の水たまり、乾かす小さな塔の列、道の脇の大きな泥炭の山、屋根だけの乾し場、南の縁の泥炭の池。
 * 参考: アイルランドの泥炭の切り出し(切った塊を小さな塔に立てて乾かし、乾いたら道の脇に大きな山に積む)、修道院の薬草園(壁の中に盛り土の畝、畝ごとに 1 種類)。
 * 座標は町の中心からの (u, v)。北 = −v。地面の高さは G。
 */
public final class NigayomoLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("nigayomo");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    public static final int R = 62;
    private static final double HOUSE_R = 57;
    /** 広場と転移地点、南北の通り(|u − ST_U| ≤ 2)、東西の通り(|v − ST_V| ≤ 2)。 */
    public static final int SQ_U0 = -20, SQ_U1 = 0, SQ_V0 = -24, SQ_V1 = -8, LODE_U = -10, LODE_V = -16, ST_U = -10, ST_V = -16;
    /** 薬草園(石垣の範囲)。 */
    public static final int GARDEN_U0 = 18, GARDEN_V0 = -36, GARDEN_U1 = 46, GARDEN_V1 = -12;
    /** 町と掘り場の境(これより南が掘り場)。 */
    public static final int PEAT_V = 6;
    /** 掘り場の横道(v)。 */
    private static final int[] PEAT_LANES = {12, 30};

    private static final int SEED = WorldShape.SEED + 3500;

    public enum Kind { HOUSE, FACILITY, SHED }

    /** 型: 芝土の屋根の小屋、背の高い乾し小屋(格子の 2 階)、石の館(ギルド・鍛冶屋)、屋根だけの乾し場。 */
    public enum Style { SOD, DRY, STONE, OPEN }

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

        /** 棟の向き(扉が北か南なら棟は u に沿う = 軒が通りを向く)。 */
        boolean ridgeU() {
            return door % 2 == 0;
        }
    }

    /** 泥炭の掘り跡: 範囲と、段の向き(切り込む面は北、南へ深くなる)。 */
    public record Cut(int u0, int v0, int u1, int v1) {
        boolean in(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }
    }

    public static final List<Building> BUILDINGS = new ArrayList<>();
    public static final List<Cut> CUTS = new ArrayList<>();

    static {
        buildings();
        cuts();
        cottages();
    }

    private NigayomoLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 間取り

    private static Building rect(String id, Kind kind, Style style, int u0, int v0, int u1, int v1, int h, int door, int salt) {
        return new Building(id, kind, style, u0, v0, u1, v1, h, door, Noise.hash(salt, u0 * 31 + v0, SEED));
    }

    private static void buildings() {
        List<Building> b = BUILDINGS;
        b.add(rect("guild", Kind.FACILITY, Style.STONE, -30, -42, -16, -29, 6, 2, 1));
        b.add(rect("apothecary", Kind.FACILITY, Style.DRY, 3, -32, 14, -19, 8, 3, 2));
        b.add(rect("inn", Kind.FACILITY, Style.SOD, -44, -11, -28, 0, 6, 0, 3));
        b.add(rect("smith", Kind.FACILITY, Style.STONE, -44, -36, -33, -24, 5, 2, 4));
        // 掘り場の乾し場(屋根だけ。中に泥炭の山)
        b.add(rect("shed_0", Kind.SHED, Style.OPEN, 4, 16, 14, 22, 4, 3, 5));
        b.add(rect("shed_1", Kind.SHED, Style.OPEN, -34, 34, -24, 40, 4, 1, 6));
        int n = 0;
        for (int gv = -56; gv <= 50; gv += 3) for (int gu = -56; gu <= 56; gu += 3) {
            int h = Noise.hash(gu, gv, SEED + 11);
            if (gv > PEAT_V) continue;
            boolean dry = Math.floorMod(h >> 9, 5) == 0;
            int w = dry ? 5 : 6 + Math.floorMod(h, 3), d = dry ? 5 : 6 + Math.floorMod(h >> 3, 3);
            int u0 = gu - w / 2, v0 = gv - d / 2;
            int door = nearestStreet(u0, v0, u0 + w - 1, v0 + d - 1);
            Building fb = new Building("house_" + n, Kind.HOUSE, dry ? Style.DRY : Style.SOD, u0, v0, u0 + w - 1, v0 + d - 1, dry ? 8 : 4, door, h);
            if (fits(fb)) {
                b.add(fb);
                n++;
            }
        }
    }

    /** 掘り場の掘り手の芝土の小屋(掘り跡の後に、空いた所へ)。 */
    private static void cottages() {
        int n = 0;
        for (int gv = PEAT_V + 4; gv <= 50; gv += 3) for (int gu = -56; gu <= 56; gu += 3) {
            int h = Noise.hash(gu, gv, SEED + 13);
            int w = 5 + Math.floorMod(h, 2), d = 5 + Math.floorMod(h >> 3, 2);
            int u0 = gu - w / 2, v0 = gv - d / 2;
            int door = nearestStreet(u0, v0, u0 + w - 1, v0 + d - 1);
            Building cb = new Building("cottage_" + n, Kind.HOUSE, Style.SOD, u0, v0, u0 + w - 1, v0 + d - 1, 4, door, h);
            boolean clear = true;
            for (Cut c : CUTS) if (u0 - 2 <= c.u1() && u0 + w + 1 >= c.u0() && v0 - 2 <= c.v1() && v0 + d + 1 >= c.v0()) clear = false;
            if (clear && fits(cb)) {
                BUILDINGS.add(cb);
                n++;
            }
        }
    }

    /** 掘り跡: 横道の間の帯に、幅 7〜11 の掘り跡を 3 空けて並べる。 */
    private static void cuts() {
        int[][] bands = {{PEAT_LANES[0] + 3, PEAT_LANES[1] - 3}, {PEAT_LANES[1] + 3, 52}};
        for (int[] band : bands) {
            int u = -56;
            while (u < 56) {
                int h = Noise.hash(u, band[0], SEED + 21);
                int w = 7 + Math.floorMod(h, 5);
                Cut c = new Cut(u, band[0], u + w - 1, Math.min(band[1], band[0] + 6 + Math.floorMod(h >> 3, 3)));
                if (cutFits(c)) {
                    CUTS.add(c);
                    u += w + 3;
                } else u += 3;
            }
        }
    }

    private static boolean cutFits(Cut c) {
        for (int u = c.u0() - 1; u <= c.u1() + 1; u++) for (int v = c.v0() - 1; v <= c.v1() + 1; v++) {
            if (Math.hypot(u, v) > HOUSE_R || street(u, v) || pool(u, v)) return false;
            for (Building b : BUILDINGS) if (b.ring(u, v)) return false;
        }
        return true;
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
            if (street(u, v) || garden(u, v, 2) || pool(u, v)) return false;
        }
        for (Building o : BUILDINGS) {
            if (b.u0() - 2 <= o.u1() && b.u1() + 2 >= o.u0() && b.v0() - 2 <= o.v1() && b.v1() + 2 >= o.v0()) return false;
        }
        return true;
    }

    /** 通り(広場・南北・東西・北の横道・掘り場の横道)。 */
    static boolean street(int u, int v) {
        if (u >= SQ_U0 && u <= SQ_U1 && v >= SQ_V0 && v <= SQ_V1) return true;
        if (Math.abs(u - ST_U) <= 2 || Math.abs(v - ST_V) <= 2) return true;
        if (Math.abs(v + 48) <= 1 && Math.abs(u) <= 40) return true;
        if (Math.abs(v - PEAT_V) <= 1) return true;
        for (int pl : PEAT_LANES) if (Math.abs(v - pl) <= 1) return true;
        return false;
    }

    /** 薬草園の石垣の中(margin だけ外も含む)。 */
    static boolean garden(int u, int v, int margin) {
        return u >= GARDEN_U0 - margin && u <= GARDEN_U1 + margin && v >= GARDEN_V0 - margin && v <= GARDEN_V1 + margin;
    }

    /** 南の縁の泥炭の池。 */
    static boolean pool(int u, int v) {
        double d = Math.hypot((u - 6) / 1.4, v - 50) + 3 * Math.sin(u / 5.0) * Math.cos(v / 4.0);
        return d < 9;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), MUD = of(Blocks.MUD), PACKED_MUD = of(Blocks.PACKED_MUD),
            MUD_BRICKS = of(Blocks.MUD_BRICKS), COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), STONE_BRICKS = of(Blocks.STONE_BRICKS),
            MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), GRAVEL = of(Blocks.GRAVEL), COARSE = of(Blocks.COARSE_DIRT), PODZOL = of(Blocks.PODZOL),
            ROOTED = of(Blocks.ROOTED_DIRT), GRASS = of(Blocks.GRASS_BLOCK), MOSS = of(Blocks.MOSS_BLOCK), MYCELIUM = of(Blocks.MYCELIUM),
            DARK_PLANKS = of(Blocks.DARK_OAK_PLANKS), SPRUCE_PLANKS = of(Blocks.SPRUCE_PLANKS), DARK_LOG = of(Blocks.DARK_OAK_LOG), SPRUCE_LOG = of(Blocks.SPRUCE_LOG),
            FENCE = of(Blocks.DARK_OAK_FENCE), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE), GLASS = of(Blocks.GLASS), LANTERN = of(Blocks.LANTERN),
            HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), LODESTONE = of(Blocks.LODESTONE), KELP = of(Blocks.DRIED_KELP_BLOCK),
            ANVIL = of(Blocks.ANVIL), CAULDRON = of(Blocks.CAULDRON), MAGMA = of(Blocks.MAGMA_BLOCK), IRON_BARS = of(Blocks.IRON_BARS), BELL_POST = of(Blocks.CHAIN),
            DEEP_TILES = of(Blocks.DEEPSLATE_TILES), COBBLE_WALL = of(Blocks.MOSSY_COBBLESTONE_WALL), SHORT_GRASS = of(Blocks.SHORT_GRASS), FERN = of(Blocks.FERN),
            DEAD_BUSH = of(Blocks.DEAD_BUSH), POT_FERN = of(Blocks.POTTED_FERN), POT_AZALEA = of(Blocks.POTTED_FLOWERING_AZALEA), LILY = of(Blocks.LILY_PAD),
            MOSS_SLAB_LIKE = Blocks.MOSSY_COBBLESTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            SPRUCE_SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

    /** 薬草園の畝ごとの草(1 畝に 1 種類)。 */
    private static final BlockState[] HERBS = {of(Blocks.ALLIUM), of(Blocks.AZURE_BLUET), of(Blocks.OXEYE_DAISY), of(Blocks.CORNFLOWER), of(Blocks.LILY_OF_THE_VALLEY),
            of(Blocks.BLUE_ORCHID), of(Blocks.FERN), of(Blocks.POPPY), of(Blocks.DANDELION), of(Blocks.WITHER_ROSE), of(Blocks.RED_TULIP), of(Blocks.WHITE_TULIP),
            of(Blocks.BROWN_MUSHROOM), of(Blocks.RED_MUSHROOM), of(Blocks.TORCHFLOWER), of(Blocks.SWEET_BERRY_BUSH)};

    /** 家ごとの壁(石と土)と屋根(芝土・苔)。 */
    private static final BlockState[] WALLS = {COBBLE, MOSSY_COBBLE, PACKED_MUD, MUD_BRICKS, STONE_BRICKS};

    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.MUD, Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE,
            Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.ROOTED_DIRT, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK,
            Blocks.MYCELIUM, Blocks.DARK_OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_LOG, Blocks.DARK_OAK_FENCE, Blocks.SPRUCE_FENCE,
            Blocks.GLASS, Blocks.LANTERN, Blocks.LODESTONE, Blocks.DRIED_KELP_BLOCK, Blocks.ANVIL, Blocks.CAULDRON, Blocks.MAGMA_BLOCK, Blocks.IRON_BARS, Blocks.CHAIN,
            Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.MOSSY_COBBLESTONE_WALL, Blocks.SHORT_GRASS, Blocks.FERN, Blocks.DEAD_BUSH, Blocks.POTTED_FERN,
            Blocks.POTTED_FLOWERING_AZALEA, Blocks.LILY_PAD, Blocks.MOSSY_COBBLESTONE_SLAB, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_STAIRS, Blocks.MUD_BRICK_STAIRS,
            Blocks.STONE_BRICK_STAIRS, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR, Blocks.ALLIUM, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER,
            Blocks.LILY_OF_THE_VALLEY, Blocks.BLUE_ORCHID, Blocks.POPPY, Blocks.DANDELION, Blocks.WITHER_ROSE, Blocks.RED_TULIP, Blocks.WHITE_TULIP,
            Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM, Blocks.TORCHFLOWER, Blocks.SWEET_BERRY_BUSH);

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
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 30); i++) col[i] = AIR;
        ground(x, z, u, v, col, g);
        if (u == LODE_U && v == LODE_V) {
            col[g + 1] = LODESTONE;
            return;
        }
        if (pool(u, v)) {
            col[g - 3] = MUD;
            for (int i = g - 2; i <= g - 1; i++) col[i] = WATER;
            col[g] = AIR;
            if (Noise.rand01(x, z, SEED + 30) < 0.06) col[g] = LILY;
            return;
        }
        if (garden(u, v, 0)) {
            garden(x, z, u, v, col, g);
            return;
        }
        boolean inside = false;
        for (Building b : BUILDINGS) if (b.ring(u, v)) building(b, u, v, col, g);
        for (Building b : BUILDINGS) if (b.ring(u, v)) signFor(b, u, v, col, g);
        for (Building b : BUILDINGS) {
            if (!b.foot(u, v)) continue;
            inside = true;
            if (b.kind() == Kind.SHED || u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1()) continue;
            TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), role(b), SEED + 50, u, v, col, g);
            TownDetail.furnishSmall(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), null, u, v, col, g);   // 作り直し 2026-11-19: 足しと灯り
            TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g);
        }
        if (inside) return;
        for (Building b : BUILDINGS) if (b.ring(u, v)) return;
        for (Cut c : CUTS) if (c.in(u, v)) {
            cut(c, x, z, u, v, col, g);
            return;
        }
        if (lamp(u, v)) {
            col[g + 1] = SPRUCE_LOG;
            col[g + 2] = SPRUCE_FENCE;
            col[g + 3] = SPRUCE_FENCE;
            col[g + 4] = LANTERN;
            return;
        }
        if (v > PEAT_V + 1 && !street(u, v)) {
            peatField(x, z, u, v, col, g);
            return;
        }
        Detail.PROPS.draw(u, v, col, g);
    }

    private static TownDetail.Role role(Building b) {
        return switch (b.id()) {
            case "guild" -> TownDetail.Role.GUILD;
            case "inn" -> TownDetail.Role.INN;
            case "apothecary" -> TownDetail.Role.SHOP;
            case "smith" -> TownDetail.Role.SMITH;
            default -> Math.floorMod(b.variant() >> 9, 4) == 0 ? TownDetail.Role.SHOP : TownDetail.Role.HOUSE;
        };
    }

    private static boolean lamp(int u, int v) {
        if (Math.abs(u - ST_U) == 3 && Math.floorMod(v, 10) == 4 && v < PEAT_V) return true;
        if (Math.abs(v - ST_V) == 3 && Math.floorMod(u, 10) == 4) return true;
        if ((v == PEAT_V + 2 || v == PEAT_LANES[0] + 2) && Math.floorMod(u, 12) == 0) return true;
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
        TownDetail.Type[] kinds = {TownDetail.Type.WOODPILE, TownDetail.Type.LAUNDRY, TownDetail.Type.GARDEN, TownDetail.Type.CART, TownDetail.Type.SHED,
                TownDetail.Type.FLOWERS, TownDetail.Type.CRATES, TownDetail.Type.GARDEN};
        TownDetail.fill(p, (int) HOUSE_R, 6, SEED + 63, NigayomoLayout::free, kinds);
        return p;
    }

    private static boolean free(int u, int v) {
        if (Math.hypot(u, v) > HOUSE_R || v > PEAT_V - 2 || street(u, v) || lamp(u, v) || garden(u, v, 2)) return false;
        for (Building b : BUILDINGS) if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
        return true;
    }

    private static void ground(int x, int z, int u, int v, BlockState[] col, int g) {
        col[g - 1] = MUD;
        if (u >= SQ_U0 && u <= SQ_U1 && v >= SQ_V0 && v <= SQ_V1) {
            boolean edge = u == SQ_U0 || u == SQ_U1 || v == SQ_V0 || v == SQ_V1;
            col[g] = edge ? MOSSY_BRICKS : Noise.rand01(x, z, SEED + 19) < 0.25 ? MOSSY_COBBLE : COBBLE;
            return;
        }
        if (street(u, v)) {
            double q = Noise.rand01(x, z, SEED + 20);
            col[g] = v > PEAT_V - 2 ? (q < 0.5 ? SPRUCE_PLANKS : COARSE) : q < 0.5 ? GRAVEL : q < 0.8 ? TownDetail.path(x, z, SEED + 21) : COBBLE;
            return;
        }
        double q = Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 22);
        if (v > PEAT_V) col[g] = q < 0.35 ? MUD : q < 0.6 ? COARSE : q < 0.8 ? PODZOL : MYCELIUM;
        else col[g] = q < 0.25 ? MUD : q < 0.45 ? ROOTED : q < 0.8 ? TownDetail.grass(x, z, SEED + 23) : MOSS;
    }

    /** 薬草園: 苔むした石垣、砂利の道、盛り土の畝(1 畝 1 種類、縁は唐檜の板)、真ん中に水盤。門は西(薬師の館の向き)と南。 */
    private static void garden(int x, int z, int u, int v, BlockState[] col, int g) {
        boolean wall = u == GARDEN_U0 || u == GARDEN_U1 || v == GARDEN_V0 || v == GARDEN_V1;
        int mv = (GARDEN_V0 + GARDEN_V1) / 2, mu = (GARDEN_U0 + GARDEN_U1) / 2;
        if (wall) {
            boolean gate = (u == GARDEN_U0 && Math.abs(v - mv) <= 1) || (v == GARDEN_V1 && Math.abs(u - mu) <= 1);
            col[g] = GRAVEL;
            if (gate) {
                if ((u == GARDEN_U0 && Math.abs(v - mv) == 1) || (v == GARDEN_V1 && Math.abs(u - mu) == 1)) {
                    for (int i = g + 1; i <= g + 3; i++) col[i] = MOSSY_BRICKS;
                    col[g + 4] = LANTERN;
                }
                return;
            }
            for (int i = g + 1; i <= g + 2; i++) col[i] = Noise.rand01(x, z * 3 + i, SEED + 40) < 0.4 ? MOSSY_COBBLE : COBBLE;
            col[g + 3] = COBBLE_WALL;
            return;
        }
        col[g] = GRAVEL;
        // 真ん中の水盤
        if (Math.abs(u - mu) <= 1 && Math.abs(v - mv) <= 1) {
            if (u == mu && v == mv) col[g] = WATER;
            else col[g + 1] = MOSS_SLAB_LIKE;
            if (u != mu || v != mv) col[g] = MOSSY_BRICKS;
            return;
        }
        // 畝: 東西の通路(真ん中の行)と外周の通路を除き、幅 2・長さ 5 の畝を 2 列ずつ
        int du = u - GARDEN_U0 - 2, dv = v - GARDEN_V0 - 2;
        if (du < 0 || dv < 0 || u > GARDEN_U1 - 2 || v > GARDEN_V1 - 2 || Math.abs(v - mv) <= 1 || Math.abs(u - mu) <= 1) return;
        int bu = Math.floorDiv(du, 3), bv = Math.floorDiv(dv, 6);
        boolean bed = Math.floorMod(du, 3) < 2 && Math.floorMod(dv, 6) < 5;
        if (!bed) return;
        col[g] = SPRUCE_PLANKS;
        col[g + 1] = ROOTED;
        BlockState herb = HERBS[Math.floorMod(bu * 7 + bv * 3, HERBS.length)];
        col[g + 2] = herb;
    }

    /** 泥炭の掘り跡: 北の面から南へ 1 段ずつ深く(地面の 1・2・3 つ下)、一番深い所は水たまり。縁に切った塊を並べる。 */
    private static void cut(Cut c, int x, int z, int u, int v, BlockState[] col, int g) {
        int k = v - c.v0(), depth = Math.min(3, 1 + k / 2);
        for (int i = g - depth + 1; i <= g; i++) col[i] = AIR;
        int floor = g - depth;
        col[floor] = depth == 3 ? MUD : PACKED_MUD;
        if (depth == 3 && Noise.rand01(x, z, SEED + 50) < 0.5) col[floor + 1] = WATER;
        // 掘った面(北の縁)は泥の層が見える
        if (k == 0) col[g] = AIR;
        // 掘り跡の縁の、切ったばかりの塊
        if ((u == c.u0() || u == c.u1()) && depth == 1 && Noise.rand01(x, z, SEED + 51) < 0.5) col[floor + 1] = MUD_BRICKS;
    }

    /** 掘り場の乾いた所: 乾かす小さな塔の列(2×2 に立てて上に 1 つ)、道の脇の大きな泥炭の山、枯れ草。 */
    private static void peatField(int x, int z, int u, int v, BlockState[] col, int g) {
        // 大きな山(道の脇、12 列ごと)
        for (int pl : PEAT_LANES) {
            int dv = v - (pl + 3), du = Math.floorMod(u + 6, 24) - 6;
            if (dv >= 0 && dv <= 2 && du >= 0 && du <= 5) {
                int h = 2 + (du > 0 && du < 5 && dv == 1 ? 1 : 0);
                for (int i = g + 1; i <= g + h; i++) col[i] = i == g + h ? (Noise.rand01(x, z, SEED + 52) < 0.5 ? GRASS : MOSS) : PACKED_MUD;
                return;
            }
        }
        // 乾かす小さな塔の列(3 列ごと・4 行ごと)
        int pu = Math.floorMod(u, 4), pv = Math.floorMod(v, 5);
        if (pu <= 1 && pv <= 1 && Noise.rand01(Math.floorDiv(u, 4), Math.floorDiv(v, 5), SEED + 53) < 0.7) {
            col[g + 1] = Noise.rand01(x, z, SEED + 54) < 0.5 ? MUD_BRICKS : PACKED_MUD;
            if (pu == 0 && pv == 0) col[g + 2] = MUD_BRICKS;
            return;
        }
        double q = Noise.rand01(x, z, SEED + 55);
        if (q < 0.06) col[g + 1] = DEAD_BUSH;
        else if (q < 0.12) col[g + 1] = SHORT_GRASS;
    }

    // ---- 建物

    private static boolean doorAt(Building b, int u, int v) {
        int[] c = b.doorCell();
        return u == c[0] && v == c[1];
    }

    private static int pick(Building b, int shift, int n) {
        return Math.floorMod(b.variant() >> shift, n);
    }

    private static void building(Building b, int u, int v, BlockState[] col, int g) {
        boolean foot = b.foot(u, v);
        boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        int top = g + b.h();
        if (b.style() == Style.OPEN) {
            // 屋根だけの乾し場: 角と 3 列ごとの柱、中に泥炭の山
            if (foot) {
                col[g] = PACKED_MUD;
                if (edge && (corner || Math.floorMod(along, 3) == 0)) for (int i = g + 1; i < top; i++) col[i] = SPRUCE_LOG;
                else if (!edge && Noise.rand01(u, v, SEED + 60) < 0.7) {
                    int h = 1 + (int) (Noise.rand01(v, u, SEED + 61) * 2);
                    for (int i = g + 1; i <= g + h; i++) col[i] = MUD_BRICKS;
                }
            }
            roof(b, u, v, col, top - 1, Blocks.SPRUCE_STAIRS, SPRUCE_PLANKS, false);
            return;
        }
        BlockState wall = b.style() == Style.STONE ? STONE_BRICKS : WALLS[pick(b, 3, WALLS.length)];
        if (foot) {
            col[g] = edge ? COBBLE : SPRUCE_PLANKS;
            if (edge) for (int y = 1; y <= b.h(); y++) {
                BlockState s;
                if (doorAt(b, u, v) && y <= 2) s = door(b.style() == Style.STONE ? Blocks.DARK_OAK_DOOR : Blocks.SPRUCE_DOOR, dir(b.door()), y == 2);
                else if (b.style() == Style.DRY && y >= 4) {
                    // 乾し小屋の 2 階: 黒い木の柱と格子(乾し草の束が見える)
                    if (corner) s = DARK_LOG;
                    else if (y == 4 || y == b.h()) s = axis(DARK_LOG, (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z);
                    else s = Math.floorMod(along, 2) == 0 ? DARK_PLANKS : FENCE;
                } else if (corner) s = b.style() == Style.STONE ? MOSSY_BRICKS : COBBLE;
                else if (y == 2 && Math.floorMod(along, 3) == 1) s = GLASS;
                else s = Noise.rand01(u * 3 + y, v, SEED + 62) < 0.15 ? MOSSY_COBBLE : wall;
                col[g + y] = s;
            }
            interior(b, u, v, edge, col, g);
        } else {
            outside(b, u, v, col, g);
        }
        // 屋根: 小屋と宿は芝土(段々の土と苔の屋根)、乾し小屋は深層岩の瓦の急な屋根、石の館は芝土
        if (b.style() == Style.DRY) roof(b, u, v, col, top, Blocks.DEEPSLATE_TILE_STAIRS, DEEP_TILES, true);
        else sod(b, u, v, col, top);
        // ギルドの鐘の小屋根(棟の真ん中)
        if (b.id().equals("guild")) bellCote(b, u, v, col, top);
        if (b.id().equals("smith") && u == b.u0() + 1 && v == b.v0() + 1) {
            for (int i = g + 1; i <= top + 6; i++) col[i] = COBBLE;
        }
    }

    /** 切妻(stairs と body)。steep = 1 列で 2 段。base = 壁の上。 */
    private static void roof(Building b, int u, int v, BlockState[] col, int base, Block stairs, BlockState body, boolean steep) {
        boolean ru = b.ridgeU();
        int c = ru ? v : u, a = ru ? u : v;
        int c0 = (ru ? b.v0() : b.u0()) - 1, c1 = (ru ? b.v1() : b.u1()) + 1, a0 = ru ? b.u0() : b.v0(), a1 = ru ? b.u1() : b.v1();
        if (c < c0 || c > c1 || a < a0 - 1 || a > a1 + 1) return;
        int e = Math.min(c - c0, c1 - c), w = c1 - c0 + 1, p = steep ? 2 : 1, y = base + e * p;
        if (w % 2 == 1 && e == w / 2) {
            for (int k = 0; k < p; k++) col[y - k] = body;
        } else {
            Direction up = ru ? (c - c0 < c1 - c ? Direction.SOUTH : Direction.NORTH) : (c - c0 < c1 - c ? Direction.EAST : Direction.WEST);
            col[y] = stair(stairs, up, false);
            for (int k = 1; k < p; k++) col[y - k] = body;
        }
        if ((a == a0 || a == a1) && c > c0 && c < c1 && b.foot(u, v)) for (int i = base + 1; i <= y - p; i++) col[i] = DARK_PLANKS;
    }

    /** 芝土の屋根: 段々に土を積み、上は草と苔(棟は苔)、縁は唐檜の板。妻は板。 */
    private static void sod(Building b, int u, int v, BlockState[] col, int base) {
        boolean ru = b.ridgeU();
        int c = ru ? v : u, a = ru ? u : v;
        int c0 = (ru ? b.v0() : b.u0()) - 1, c1 = (ru ? b.v1() : b.u1()) + 1, a0 = ru ? b.u0() : b.v0(), a1 = ru ? b.u1() : b.v1();
        if (c < c0 || c > c1 || a < a0 - 1 || a > a1 + 1) return;
        int e = Math.min(c - c0, c1 - c), w = c1 - c0 + 1, y = base + e;
        boolean ridge = w % 2 == 1 ? e == w / 2 : e == w / 2 - 1;
        if (e == 0) col[y] = SPRUCE_SLAB;
        else {
            col[y] = ridge ? MOSS : Noise.rand01(u * 7 + a, v, SEED + 70) < 0.3 ? MOSS : GRASS;
            col[y - 1] = ROOTED;
            if (!ridge && Noise.rand01(u, v * 3, SEED + 71) < 0.15) col[y + 1] = Noise.rand01(v, u, SEED + 72) < 0.5 ? FERN : SHORT_GRASS;
        }
        if ((a == a0 || a == a1) && c > c0 && c < c1 && b.foot(u, v)) for (int i = base + 1; i < y - 1; i++) col[i] = SPRUCE_PLANKS;
    }

    private static void bellCote(Building b, int u, int v, BlockState[] col, int top) {
        int[] cc = b.center();
        if (Math.abs(u - cc[0]) > 1 || Math.abs(v - cc[1]) > 1) return;
        int ridge = top + (b.v1() - b.v0() + 2) / 2;
        int du = Math.abs(u - cc[0]), dv = Math.abs(v - cc[1]);
        for (int i = ridge + 1; i <= ridge + 3; i++) col[i] = du == 1 && dv == 1 ? STONE_BRICKS : AIR;
        col[ridge + 4] = du + dv == 0 ? DEEP_TILES : stair(Blocks.DEEPSLATE_TILE_STAIRS, du == 1 ? (u < cc[0] ? Direction.EAST : Direction.WEST) : (v < cc[1] ? Direction.SOUTH : Direction.NORTH), false);
        if (du + dv == 0) {
            col[ridge + 3] = HANG;
            col[ridge + 5] = BELL_POST;
        }
    }

    private static void interior(Building b, int u, int v, boolean edge, BlockState[] col, int g) {
        if (edge) return;
        int[] c = b.center();
        if (b.id().equals("smith") && u == c[0] - 2 && v == b.v0() + 2) {
            col[g] = MAGMA;
            col[g + 1] = IRON_BARS;
        }
        // 乾し小屋と薬師の館: 2 階の梁から乾し草の束(乾いた昆布の塊)を吊るす
        if (b.style() == Style.DRY && Math.floorMod(u + v, 3) == 0 && u != c[0] && v != c[1]) {
            col[g + b.h() - 1] = KELP;
            col[g + b.h()] = DARK_PLANKS;
        }
    }

    /** 壁の外: 扉の脇の灯り、薬師の館の鉢植えと大釜、鍛冶屋の金床。 */
    private static void outside(Building b, int u, int v, BlockState[] col, int g) {
        int[] dc = b.doorCell();
        int fu = dc[0] + (b.door() == 1 ? 1 : b.door() == 3 ? -1 : 0), fv = dc[1] + (b.door() == 2 ? 1 : b.door() == 0 ? -1 : 0);
        int su = fu + (b.door() % 2 == 0 ? 2 : 0), sv = fv + (b.door() % 2 == 1 ? 2 : 0);
        int ou = fu - (b.door() % 2 == 0 ? 2 : 0), ov = fv - (b.door() % 2 == 1 ? 2 : 0);
        if (u == su && v == sv) {
            col[g + 1] = SPRUCE_FENCE;
            col[g + 2] = LANTERN;
            return;
        }
        if (u == ou && v == ov) {
            switch (b.id()) {
                case "smith" -> col[g + 1] = ANVIL;
                case "apothecary" -> col[g + 1] = CAULDRON;
                default -> {
                }
            }
            return;
        }
        if (b.id().equals("apothecary") && (u == b.u0() - 1) && Math.floorMod(v, 2) == 0 && v != dc[1]) col[g + 1] = Math.floorMod(v, 4) == 0 ? POT_FERN : POT_AZALEA;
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
