package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * グラシエ山脈の村 4 つ(P4。純関数。依頼者の決定 2026-11-14)。どれも世界の座標で組む。
 * <ul>
 *   <li>崖の僧院セラク(案 A「崖に張りつく僧坊」。参考 タクツァン): 北西の山塊の西の崖に棚 5 つ(下から門の堂・僧房・本堂・僧房と旗・瞑想の塔)。
 *       棚の間は石段、崖の溝に吊り橋と祈りの東屋。下の廃村から石段で上がる。一番上の棚の奥が氷の砦への登攀路の入口(登攀路は砦と一緒に作る)。</li>
 *   <li>雪の廃村フィンデル(案 A「雪に呑まれた村」): 北西の谷。吹きだまりに半分埋まった家 9 軒(焦げた梁・崩れた屋根・壊れた柵)、倒れた見張り塔、凍った井戸。
 *       東の入口に鍵守りの野営(白い天幕・青い旗・灯り・机と木箱。転移地点)。</li>
 *   <li>氷穴の村イスホル(案 A「氷河の洞に住む」): 北の海沿いの段の南の崖に大きな洞(壁と天井は青い氷と固めた氷、天井から氷柱、氷の柱)。
 *       洞の中に広場(転移地点)と家 6 軒、段の上に漁師の小屋 3 軒と魚の干し場。崖は岩の塊を足して作る(整地の flatten)。</li>
 *   <li>天幕の野営タルン(案 A「毛皮の天幕の輪」): 東の高原の窪地。丸い天幕 7 つの輪、真ん中に火の場(溶岩の大釜・石の縁・灯り)、山羊の囲い 2 つ、干し場。</li>
 *   <li>狼煙の村カルドラ(案 A「尾根の狼煙台」): 南の縁の尾根。西の斜面に段 3 つ(石積みの土留め)、尾根の上に狼煙台(石の塔・頂に火)と見張り小屋。
 *       段の真ん中を石段の道が登る。狼煙の煙は粒子(client/fx/BeaconSmoke)。</li>
 * </ul>
 */
public final class GlacierVillages {

    private GlacierVillages() {}

    private static final int SEED = WorldShape.SEED + 3000;

    // ==== 共通

    /** 四角い建物(世界の座標)。地面 y、壁の高さ h、扉の向き door(0 北・1 東・2 南・3 西)、棟の向き、型。 */
    public record Hut(String id, int x0, int z0, int x1, int z1, int y, int h, int door, boolean ridgeX, Look look) {
        public boolean foot(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }

        public boolean roofCell(int x, int z) {
            return x >= x0 - 1 && x <= x1 + 1 && z >= z0 - 1 && z <= z1 + 1;
        }

        public int[] center() {
            return new int[] {(x0 + x1) / 2, (z0 + z1) / 2};
        }

        public int[] doorCell() {
            int mx = (x0 + x1) / 2, mz = (z0 + z1) / 2;
            return switch (door) {
                case 0 -> new int[] {mx, z0};
                case 1 -> new int[] {x1, mz};
                case 2 -> new int[] {mx, z1};
                default -> new int[] {x0, mz};
            };
        }

        public int[] outsideDoor() {
            int[] c = doorCell();
            return switch (door) {
                case 0 -> new int[] {c[0], c[1] - 1};
                case 1 -> new int[] {c[0] + 1, c[1]};
                case 2 -> new int[] {c[0], c[1] + 1};
                default -> new int[] {c[0] - 1, c[1]};
            };
        }
    }

    /** 建物の見た目: 白い僧坊、崩れた家、氷の洞の小屋、漁師の小屋。 */
    public enum Look { MONK, RUIN, CAVE, FISHER, WATCH }

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), SNOW = of(Blocks.SNOW_BLOCK), PACKED_ICE = of(Blocks.PACKED_ICE),
            BLUE_ICE = of(Blocks.BLUE_ICE), ICE = of(Blocks.ICE), STONE = of(Blocks.STONE), COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE),
            ANDESITE = of(Blocks.ANDESITE), P_ANDESITE = of(Blocks.POLISHED_ANDESITE), BRICKS = of(Blocks.STONE_BRICKS), CRACKED = of(Blocks.CRACKED_STONE_BRICKS),
            WALL = of(Blocks.STONE_BRICK_WALL), COBBLE_WALL = of(Blocks.COBBLESTONE_WALL), GRAVEL = of(Blocks.GRAVEL), COARSE = of(Blocks.COARSE_DIRT),
            DIRT = of(Blocks.DIRT), C_DEEP = of(Blocks.COBBLED_DEEPSLATE), DEEP_TILES = of(Blocks.DEEPSLATE_TILES), TUFF = of(Blocks.TUFF),
            SPRUCE = of(Blocks.SPRUCE_PLANKS), DARK = of(Blocks.DARK_OAK_PLANKS), DARK_LOG = of(Blocks.DARK_OAK_LOG), SPRUCE_LOG = of(Blocks.SPRUCE_LOG),
            STRIPPED_DARK = of(Blocks.STRIPPED_DARK_OAK_LOG), MANGROVE = of(Blocks.MANGROVE_PLANKS), CALCITE = of(Blocks.CALCITE), SMOOTH_QUARTZ = of(Blocks.SMOOTH_QUARTZ),
            RED_T = of(Blocks.RED_TERRACOTTA), COAL = of(Blocks.COAL_BLOCK), BLACKSTONE = of(Blocks.BLACKSTONE), PANE = of(Blocks.GLASS_PANE),
            ICICLE = of(Blocks.LIGHT_BLUE_STAINED_GLASS_PANE), ICICLE_W = of(Blocks.WHITE_STAINED_GLASS_PANE), LANTERN = of(Blocks.LANTERN),
            HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), CHAIN = of(Blocks.CHAIN),
            CHAIN_X = Blocks.CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            CHAIN_Z = Blocks.CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE),
            DARK_FENCE = of(Blocks.DARK_OAK_FENCE), SPRUCE_SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            SPRUCE_SLAB_TOP = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
            STONE_SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), GOLD = of(Blocks.GOLD_BLOCK), ROD = of(Blocks.LIGHTNING_ROD),
            WHITE_WOOL = of(Blocks.WHITE_WOOL), BLUE_WOOL = of(Blocks.BLUE_WOOL), RED_WOOL = of(Blocks.RED_WOOL), YELLOW_WOOL = of(Blocks.YELLOW_WOOL),
            GREEN_WOOL = of(Blocks.GREEN_WOOL), BROWN_WOOL = of(Blocks.BROWN_WOOL), LIGHT_GRAY_WOOL = of(Blocks.LIGHT_GRAY_WOOL), RED_CARPET = of(Blocks.RED_CARPET),
            WHITE_CARPET = of(Blocks.WHITE_CARPET), LAVA_CAULDRON = of(Blocks.LAVA_CAULDRON), CAULDRON = of(Blocks.CAULDRON),
            WATER_CAULDRON = Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), HAY = of(Blocks.HAY_BLOCK), LODESTONE = of(Blocks.LODESTONE),
            BLUE_GLASS = of(Blocks.LIGHT_BLUE_STAINED_GLASS), BOOKSHELF = of(Blocks.BOOKSHELF),
            BARREL = Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP),
            BED_HEAD = Blocks.WHITE_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.NORTH)
                    .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD),
            BED_FOOT = Blocks.WHITE_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.NORTH)
                    .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT);

    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.ICE, Blocks.STONE, Blocks.COBBLESTONE,
            Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.STONE_BRICK_WALL,
            Blocks.COBBLESTONE_WALL, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.DIRT, Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.TUFF, Blocks.SPRUCE_PLANKS,
            Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_LOG, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.MANGROVE_PLANKS, Blocks.CALCITE, Blocks.SMOOTH_QUARTZ,
            Blocks.RED_TERRACOTTA, Blocks.COAL_BLOCK, Blocks.BLACKSTONE, Blocks.GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, Blocks.WHITE_STAINED_GLASS_PANE,
            Blocks.LANTERN, Blocks.CHAIN, Blocks.SPRUCE_FENCE, Blocks.DARK_OAK_FENCE, Blocks.SPRUCE_SLAB, Blocks.STONE_BRICK_SLAB, Blocks.GOLD_BLOCK,
            Blocks.LIGHTNING_ROD, Blocks.WHITE_WOOL, Blocks.BLUE_WOOL, Blocks.RED_WOOL, Blocks.YELLOW_WOOL, Blocks.GREEN_WOOL, Blocks.BROWN_WOOL, Blocks.LIGHT_GRAY_WOOL,
            Blocks.RED_CARPET, Blocks.WHITE_CARPET, Blocks.LAVA_CAULDRON, Blocks.CAULDRON, Blocks.WATER_CAULDRON, Blocks.HAY_BLOCK, Blocks.LODESTONE,
            Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.BOOKSHELF, Blocks.MAGMA_BLOCK, Blocks.MOSSY_STONE_BRICKS, Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS,
            Blocks.STONE_BRICK_STAIRS, Blocks.COBBLESTONE_STAIRS, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR, Blocks.SPRUCE_FENCE_GATE, Blocks.WHITE_WOOL, Blocks.BARREL, Blocks.WHITE_BED, Blocks.LOOM);

    private static BlockState stair(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    private static BlockState log(BlockState s, Direction.Axis a) {
        return s.setValue(RotatedPillarBlock.AXIS, a);
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static Direction facing(int door) {
        return switch (door) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    private static double rnd(int x, int z, int salt) {
        return Noise.rand01(x, z, SEED + salt);
    }

    static BlockState rock(int x, int y, int z) {
        double q = Noise.rand01(x * 13 + y * 7, z * 5 - y, SEED + 9);
        return q < 0.45 ? STONE : q < 0.65 ? ANDESITE : q < 0.8 ? COBBLE : q < 0.92 ? TUFF : C_DEEP;
    }

    /** 列の一番上の固い所(空気と水を除く)。 */
    private static int topOf(BlockState[] col) {
        for (int i = col.length - 1; i > 0; i--) if (!col[i].isAir() && !col[i].is(Blocks.WATER)) return i;
        return 0;
    }

    // ---- 建物の描き方(型ごと)

    static void hut(Hut b, int x, int z, BlockState[] col) {   // 天巣の隠れ里(SkyVillage)からも使う
        int g = b.y() - WorldShape.MIN_Y;
        boolean foot = b.foot(x, z);
        boolean edge = foot && (x == b.x0() || x == b.x1() || z == b.z0() || z == b.z1());
        boolean corner = (x == b.x0() || x == b.x1()) && (z == b.z0() || z == b.z1());
        boolean ruin = b.look() == Look.RUIN;
        if (foot) {
            for (int i = g + 1; i <= g + b.h(); i++) col[i] = AIR;
            col[g] = edge ? COBBLE : ruin && rnd(x, z, 1) < 0.4 ? SNOW : SPRUCE;
            if (edge) hutWall(b, x, z, corner, col, g);
            if (!edge) for (int f : floors(b)) if (f > 0) col[g + f] = SPRUCE;
        }
        hutRoof(b, x, z, foot, col, g);
        // 店の看板(作り直し 2026-11-19: 樽)
        if (SHOPS.contains(b.id())) TownDetail.sign(b.doorCell(), b.door(), x, z, BARREL, col, g);
    }

    /** 店の小屋(作り直し 2026-11-19: 外に立っていた商人を中へ)。 */
    private static final java.util.Set<String> SHOPS = java.util.Set.of("serak_gate", "isholt_3", "kaldra_watch");

    /** 床の高さ(地面から)。壁の高さ 10 以上(僧院の瞑想の塔)は 2 階。 */
    public static int[] floors(Hut b) {
        return b.h() >= 10 ? new int[] {0, 5} : new int[] {0};
    }

    public static int[] ladderCell(Hut b) {
        return TownDetail.backCorner(b.x0(), b.z0(), b.x1(), b.z1(), b.door(), Integer.MIN_VALUE, 0);
    }

    private static void hutWall(Hut b, int x, int z, boolean corner, BlockState[] col, int g) {
        Direction.Axis run = (z == b.z0() || z == b.z1()) ? Direction.Axis.X : Direction.Axis.Z;
        int along = (z == b.z0() || z == b.z1()) ? x - b.x0() : z - b.z0();
        int[] dc = b.doorCell();
        boolean doorHere = x == dc[0] && z == dc[1];
        for (int y = 1; y <= b.h(); y++) {
            BlockState s;
            if (doorHere && y <= 2) s = b.look() == Look.RUIN ? (y == 1 && rnd(x, z, 2) < 0.5 ? AIR : AIR) : door(Blocks.SPRUCE_DOOR, facing(b.door()), y == 2);
            else if (doorHere && y == 3) s = log(DARK_LOG, run);
            else switch (b.look()) {
                case MONK -> s = corner ? SMOOTH_QUARTZ : y == b.h() || y == b.h() - 1 ? (y == b.h() ? MANGROVE : RED_T)
                        : Math.floorMod(along, 3) == 1 && (y == 3 || y == 6) ? PANE : y == 1 ? P_ANDESITE : CALCITE;
                case RUIN -> {
                    double q = rnd(x * 3 + y, z, 3);
                    // 崩れ: 上ほど欠ける。焦げた梁(石炭・黒石)
                    if (y > 2 && q < 0.12 + 0.07 * y) s = AIR;
                    else if (corner) s = q < 0.3 ? COAL : log(DARK_LOG, Direction.Axis.Y);
                    else if (y == 1) s = rock(x, y, z);
                    else if (Math.floorMod(along, 3) == 1 && y == 2) s = AIR;
                    else s = q < 0.25 ? BLACKSTONE : log(q < 0.6 ? DARK_LOG : STRIPPED_DARK, run);
                }
                case WATCH -> s = corner ? log(SPRUCE_LOG, Direction.Axis.Y) : y <= 2 ? (y == 2 && Math.floorMod(along, 3) == 1 ? PANE : C_DEEP)
                        : y == b.h() ? log(SPRUCE_LOG, run) : Math.floorMod(along, 3) == 1 && y == 4 ? PANE : SPRUCE;
                case CAVE -> s = corner ? log(SPRUCE_LOG, Direction.Axis.Y) : y == 1 ? COBBLE : Math.floorMod(along, 3) == 1 && y == 2 ? PANE
                        : y <= 2 ? rock(x, y, z) : SPRUCE;
                default -> s = corner ? log(SPRUCE_LOG, Direction.Axis.Y) : y == 1 ? COBBLE : Math.floorMod(along, 3) == 1 && y == 2 ? PANE : log(SPRUCE_LOG, run);
            }
            col[g + y] = s;
        }
    }

    /** 急な切妻に雪(崩れた家は所々抜け、僧坊は棟の両端に金の飾り)。 */
    private static void hutRoof(Hut b, int x, int z, boolean foot, BlockState[] col, int g) {
        int c = b.ridgeX() ? z : x, e0 = (b.ridgeX() ? b.z0() : b.x0()) - 1, e1 = (b.ridgeX() ? b.z1() : b.x1()) + 1;
        int a = c - e0, zz = e1 - c, k = Math.min(a, zz);
        int y = k < 1 ? g + b.h() : g + b.h() + 1 + 2 * Math.min(k - 1, 3) + Math.max(0, k - 4);
        if (y + 3 >= col.length) return;
        double q = rnd(x * 11 + k, z * 7, 4);
        if (b.look() == Look.RUIN && q < 0.35 && k >= 1) return;
        boolean slate = b.look() == Look.MONK || b.look() == Look.WATCH;
        Block stairB = slate ? Blocks.DEEPSLATE_TILE_STAIRS : b.look() == Look.RUIN ? Blocks.DARK_OAK_STAIRS : Blocks.SPRUCE_STAIRS;
        BlockState body = slate ? DEEP_TILES : b.look() == Look.RUIN ? DARK : SPRUCE;
        if (a == zz) {
            col[y] = body;
            col[y + 1] = SNOW;
        } else {
            Direction up = b.ridgeX() ? (a < zz ? Direction.SOUTH : Direction.NORTH) : (a < zz ? Direction.EAST : Direction.WEST);
            col[y] = stair((k < 1 ? q < 0.35 : q < 0.7) ? Blocks.SMOOTH_QUARTZ_STAIRS : stairB, up);
            if (k >= 1 && k <= 4) col[y - 1] = body;
            if (Math.abs(a - zz) == 1) col[y + 1] = SNOW;
        }
        boolean gableSide = b.ridgeX() ? (x < b.x0() || x > b.x1()) : (z < b.z0() || z > b.z1());
        if (k == 0 && !gableSide && Math.floorMod(b.ridgeX() ? x : z, 2) == 0 && rnd(x, z, 5) < 0.6 && col[y - 1].isAir()) col[y - 1] = q < 0.5 ? ICICLE : ICICLE_W;
        boolean gable = foot && (b.ridgeX() ? (x == b.x0() || x == b.x1()) : (z == b.z0() || z == b.z1()));
        if (gable) {
            BlockState fill = b.look() == Look.MONK ? CALCITE : b.look() == Look.RUIN ? DARK : SPRUCE;
            for (int i = g + b.h() + 1; i < y; i++) col[i] = b.look() == Look.RUIN && rnd(x + i, z, 6) < 0.3 ? AIR : fill;
            int mid = b.ridgeX() ? (b.z0() + b.z1()) / 2 : (b.x0() + b.x1()) / 2;
            if ((b.ridgeX() ? z : x) == mid) {
                if (b.look() == Look.MONK) {
                    col[y + 1] = GOLD;
                    col[y + 2] = ROD;
                } else if (y - 3 > g + b.h()) col[y - 3] = b.look() == Look.RUIN ? AIR : PANE;
            }
        }
    }

    static void furnish(Hut b, int x, int z, BlockState[] col, TownDetail.Role role, int cx, int cz) {
        int g = b.y() - WorldShape.MIN_Y;
        int[] fl = floors(b), ld = ladderCell(b);
        if (SHOPS.contains(b.id())) role = TownDetail.Role.SHOP;
        // 作り直し 2026-11-19: 全部の階に家具、上の階へ梯子、灯り
        if (role != null) {
            if (TownDetail.ladder(fl, ld, b.door(), x, z, col, g)) return;
            if (!TownDetail.besideLadder(fl, ld, x, z)) for (int i = 0; i < fl.length; i++) {
                TownDetail.furnish(b.x0() - cx, b.z0() - cz, b.x1() - cx, b.z1() - cz, b.door(), i == 0 ? role : TownDetail.Role.BEDROOM, SEED + 50 + i,
                        x - cx, z - cz, col, g + fl[i]);
                TownDetail.furnishSmall(b.x0(), b.z0(), b.x1(), b.z1(), b.door(), fl.length > 1 ? ld : null, x, z, col, g + fl[i]);
            }
        }
        TownDetail.hangLights(b.x0(), b.z0(), b.x1(), b.z1(), fl, fl.length > 1 ? ld : null, x, z, col, g);
    }

    // ==== 崖の僧院セラク

    /** 棚(x0, z0, x1, z1, 地面の高さ)。下から門の堂・僧房・本堂・僧房・瞑想の塔。 */
    public static final int[][] LEDGES = {
            {600, -3604, 616, -3592, 116}, {629, -3610, 643, -3596, 128}, {656, -3616, 670, -3602, 140}, {654, -3642, 672, -3629, 152}, {685, -3650, 699, -3632, 164}};
    /** 石段(x0, z0, x1, z1, 下の高さ, 上がる向き 0 北・1 東・2 南・3 西)。廃村から → 棚 0 → … → 棚 4。 */
    public static final int[][] STAIR_RUNS = {
            {605, -3591, 607, -3561, 86, 0}, {617, -3600, 628, -3598, 116, 1}, {644, -3606, 655, -3604, 128, 1},
            {661, -3628, 663, -3617, 140, 0}, {673, -3638, 684, -3636, 152, 1}};
    /** 吊り橋(棚 3 の西から祈りの東屋へ)、東屋、溝(橋の下を深く削る)。 */
    public static final int[] BRIDGE = {641, -3637, 653, -3635, 152}, PAVILION = {632, -3641, 640, -3632, 152}, GULLY = {641, -3646, 653, -3627, 118};
    public static final int[] SERAK_LODE = {604, 117, -3596};
    public static final List<Hut> SERAK = List.of(
            new Hut("serak_gate", 608, -3602, 615, -3596, 116, 6, 3, false, Look.MONK),
            new Hut("serak_cells", 630, -3609, 641, -3603, 128, 7, 2, true, Look.MONK),
            new Hut("serak_hall", 658, -3615, 669, -3605, 140, 9, 3, true, Look.MONK),
            new Hut("serak_cells2", 656, -3641, 665, -3634, 152, 6, 1, true, Look.MONK),
            new Hut("serak_tower", 690, -3646, 696, -3640, 164, 12, 3, false, Look.MONK));

    private static boolean inRect(int[] r, int x, int z, int m) {
        return x >= r[0] - m && x <= r[2] + m && z >= r[1] - m && z <= r[3] + m;
    }

    @Nullable
    private static int[] ledgeAt(int x, int z) {
        for (int[] l : LEDGES) if (inRect(l, x, z, 0)) return l;
        if (inRect(PAVILION, x, z, 0)) return new int[] {PAVILION[0], PAVILION[1], PAVILION[2], PAVILION[3], PAVILION[4]};
        return null;
    }

    /** 石段の上の高さ(段の外は −1)。 */
    static int stairTop(int x, int z) {
        for (int[] s : STAIR_RUNS) {
            if (!inRect(s, x, z, 0)) continue;
            int d = switch (s[5]) {
                case 0 -> s[3] - z;
                case 1 -> x - s[0];
                case 2 -> z - s[1];
                default -> s[2] - x;
            };
            return s[4] + d;
        }
        return -1;
    }

    private static boolean serakCovers(int x, int z) {
        if (ledgeAt(x, z) != null || stairTop(x, z) >= 0 || inRect(GULLY, x, z, 0)) return true;
        for (int[] l : LEDGES) if (inRect(l, x, z, 1)) return true;
        return false;
    }

    private static void serak(int x, int z, BlockState[] col) {
        int nat = topOf(col);
        int st = stairTop(x, z);
        int[] l = ledgeAt(x, z);
        if (inRect(GULLY, x, z, 0) && !inRect(BRIDGE, x, z, 0) && l == null) {
            // 溝: 下まで削り、底は石と雪
            int b = GULLY[4] - WorldShape.MIN_Y;
            for (int i = b + 1; i < col.length; i++) col[i] = AIR;
            col[b] = rnd(x, z, 10) < 0.5 ? SNOW : rock(x, b, z);
            return;
        }
        if (inRect(BRIDGE, x, z, 0)) {
            // 吊り橋: 唐檜の板、両側に鎖の手すり、溝の上
            int f = BRIDGE[4] - WorldShape.MIN_Y;
            for (int i = Math.min(f, GULLY[4] - WorldShape.MIN_Y) + 1; i < col.length; i++) col[i] = AIR;
            boolean side = z == BRIDGE[1] || z == BRIDGE[3];
            col[f] = side ? SPRUCE_FENCE : SPRUCE_SLAB_TOP;
            if (side) {
                col[f + 1] = Math.floorMod(x, 4) == 1 ? SPRUCE_FENCE : CHAIN_X;
                if (Math.floorMod(x, 4) == 1) col[f + 2] = Math.floorMod(x, 8) == 1 ? LANTERN : AIR;
            }
            return;
        }
        int g;
        if (st >= 0) g = st - WorldShape.MIN_Y;
        else if (l != null) g = l[4] - WorldShape.MIN_Y;
        else {
            // 棚の縁(1 外): 岩を棚の高さまで削った肩
            int[] near = null;
            for (int[] e : LEDGES) if (inRect(e, x, z, 1)) near = e;
            g = near[4] - WorldShape.MIN_Y;
            for (int i = g + 1; i < col.length; i++) if (i > nat) col[i] = AIR;
            if (nat > g) {
                // 崖の側は岩の壁のまま、谷の側は手すり
                return;
            }
            for (int i = Math.min(nat, g); i <= g; i++) col[i] = rock(x, i, z);
            col[g + 1] = rnd(x, z, 11) < 0.5 ? WALL : COBBLE_WALL;
            return;
        }
        for (int i = g + 1; i < col.length; i++) col[i] = AIR;
        for (int i = Math.min(nat, g - 1); i < g; i++) col[i] = i < g - 1 ? rock(x, i, z) : BRICKS;
        double q = rnd(x, z, 12);
        if (st >= 0) {
            int[] run = null;
            for (int[] s : STAIR_RUNS) if (inRect(s, x, z, 0)) run = s;
            boolean edgeCol = run[5] % 2 == 1 ? (z == run[1] || z == run[3]) : (x == run[0] || x == run[2]);
            col[g] = stair(Blocks.STONE_BRICK_STAIRS, facing(run[5]));
            // 段の両脇: 谷の側の手すり(岩の側は岩)
            if (edgeCol && nat <= g + 1 && Math.floorMod(x + z, 2) == 0) col[g + 1] = COBBLE_WALL;
            return;
        }
        col[g] = q < 0.5 ? P_ANDESITE : q < 0.8 ? BRICKS : SNOW;
        // 棚の縁の祈りの旗(鎖と色の布)
        boolean rim = x == l[0] || x == l[2] || z == l[1] || z == l[3];
        if (rim && nat <= g + 1 && stairTop(x + 1, z) < 0 && stairTop(x - 1, z) < 0 && stairTop(x, z + 1) < 0 && stairTop(x, z - 1) < 0) {
            col[g + 1] = COBBLE_WALL;
            if (Math.floorMod(x + z, 5) == 0) {
                col[g + 2] = SPRUCE_FENCE;
                col[g + 3] = SPRUCE_FENCE;
                col[g + 4] = LANTERN;
            }
        }
        if (rim && Math.floorMod(x * 3 + z, 2) == 0 && col[g + 4].isAir()) {
            BlockState[] flags = {BLUE_WOOL, WHITE_WOOL, RED_WOOL, GREEN_WOOL, YELLOW_WOOL};
            col[g + 5] = (x == l[0] || x == l[2]) ? CHAIN_Z : CHAIN_X;
            col[g + 4] = flags[Math.floorMod(x + z * 3, 5)];
        }
        boolean inside = false;
        for (Hut b : SERAK) {
            if (!b.roofCell(x, z)) continue;
            hut(b, x, z, col);
            if (b.foot(x, z)) {
                inside = true;
                furnish(b, x, z, col, b.id().equals("serak_hall") ? null : TownDetail.Role.HOUSE, b.x0(), b.z0());
                if (b.id().equals("serak_hall")) hall(b, x, z, col);
            }
        }
        if (!inside && x == SERAK_LODE[0] && z == SERAK_LODE[2]) col[g + 1] = LODESTONE;
    }

    /** 本堂の中: 奥に金の像(金と石英の台)と灯り、両脇に本棚と赤い敷物。 */
    private static void hall(Hut b, int x, int z, BlockState[] col) {
        int g = b.y() - WorldShape.MIN_Y;
        int cz = (b.z0() + b.z1()) / 2;
        if (x == b.x0() + 1 && Math.abs(z - cz) <= 1) {
            col[g + 1] = SMOOTH_QUARTZ;
            if (z == cz) {
                col[g + 2] = GOLD;
                col[g + 3] = GOLD;
                col[g + 4] = LANTERN;
            }
        }
        if (x > b.x0() + 2 && x < b.x1() && z > b.z0() && z < b.z1() && col[g + 1].isAir()) {
            if (z == b.z0() + 1 || z == b.z1() - 1) col[g + 1] = Math.floorMod(x, 3) == 0 ? BOOKSHELF : RED_CARPET;
            else if (Math.abs(z - cz) <= 1) col[g + 1] = RED_CARPET;
        }
    }

    // ==== 雪の廃村フィンデル

    public static final int FX = 570, FZ = -3570, FY = 85, FR = 38;
    public static final int[] CAMP = {590, -3566, 604, -3554};
    public static final int[] FINDEL_LODE = {597, FY + 1, -3560};
    public static final List<Hut> FINDEL = List.of(
            new Hut("findel_0", 548, -3590, 556, -3583, FY, 6, 2, true, Look.RUIN),
            new Hut("findel_1", 560, -3594, 567, -3586, FY, 7, 2, true, Look.RUIN),
            new Hut("findel_2", 572, -3596, 580, -3589, FY, 6, 2, true, Look.RUIN),
            new Hut("findel_3", 543, -3575, 550, -3566, FY, 6, 1, false, Look.RUIN),
            new Hut("findel_4", 548, -3558, 556, -3550, FY, 7, 0, true, Look.RUIN),
            new Hut("findel_5", 561, -3552, 569, -3545, FY, 6, 0, true, Look.RUIN),
            new Hut("findel_6", 574, -3553, 581, -3546, FY, 6, 0, true, Look.RUIN),
            new Hut("findel_7", 583, -3586, 590, -3579, FY, 6, 3, false, Look.RUIN),
            new Hut("findel_8", 538, -3586, 543, -3580, FY, 5, 1, false, Look.RUIN));

    private static boolean findelCovers(int x, int z) {
        return (x - FX) * (x - FX) + (z - FZ) * (z - FZ) <= FR * FR;
    }

    private static void findel(int x, int z, BlockState[] col) {
        int g = FY - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 30); i++) col[i] = AIR;
        double q = rnd(x, z, 20);
        double d = Math.hypot(x - FX, z - FZ);
        col[g] = q < 0.7 ? SNOW : q < 0.82 ? GRAVEL : q < 0.92 ? COARSE : COBBLE;
        // 吹きだまり(北西から吹く。家の北西の縁と、村の北西の外れに雪が積もる)
        int drift = (int) Math.round(3.2 * Math.max(0, Noise.fbm(x / 11.0, z / 11.0, 2, SEED + 21) - 0.45) * 4);
        for (Hut b : FINDEL) {
            int dx = b.x0() - x, dz = b.z0() - z;
            if (dx >= 0 && dx <= 3 && z >= b.z0() - 3 && z <= b.z1() || dz >= 0 && dz <= 3 && x >= b.x0() - 3 && x <= b.x1()) drift = Math.max(drift, 4 - Math.max(dx, dz));
        }
        boolean inside = false;
        for (Hut b : FINDEL) {
            if (!b.roofCell(x, z)) continue;
            hut(b, x, z, col);
            if (b.foot(x, z)) {
                inside = true;
                // 中も雪が吹き込む
                if (rnd(x, z, 22) < 0.35 && col[g + 1].isAir()) col[g + 1] = SNOW;
            }
        }
        // 村の真ん中の凍った井戸と、倒れた見張り塔(石の根元と、横たわった丸太)
        double dw = Math.hypot(x - FX, z - FZ);
        if (dw < 2.3) {
            col[g] = dw < 1.2 ? PACKED_ICE : COBBLE;
            if (dw >= 1.2) col[g + 1] = COBBLE_WALL;
            if (Math.abs(x - FX) == 1 && Math.abs(z - FZ) == 1) {
                col[g + 2] = DARK_FENCE;
                col[g + 3] = DARK;
            }
            return;
        }
        if (x >= 587 && x <= 589 && z >= -3546 && z <= -3544) {
            for (int y = 1; y <= 4; y++) col[g + y] = rnd(x + y, z, 23) < 0.3 ? AIR : rock(x, g + y, z);
            return;
        }
        if (z == -3541 && x >= 576 && x <= 590 || z == -3540 && x >= 579 && x <= 586) {
            col[g + 1] = rnd(x, z, 24) < 0.3 ? COAL : log(DARK_LOG, Direction.Axis.X);
            return;
        }
        // 壊れた柵(村の南の縁)
        if (d > FR - 2 && d <= FR - 1 && z > FZ + 10 && rnd(x, z, 25) < 0.55) col[g + 1] = rnd(x, z, 26) < 0.5 ? DARK_FENCE : log(DARK_LOG, Direction.Axis.Y);
        // 鍵守りの野営(白い天幕・青い旗・机と木箱・灯り・転移地点)
        if (inRect(CAMP, x, z, 0)) {
            col[g] = q < 0.5 ? GRAVEL : COARSE;
            camp(x, z, col, g);
            return;
        }
        if (!inside && drift > 0) for (int y = 1; y <= Math.min(drift, 4); y++) col[g + y] = SNOW;
    }

    /** 天幕 3 つ(白い布の三角、棟は北南)、旗竿 2 本、机と木箱、灯り、転移地点。 */
    /** 野営の天幕(中心、5×7、口は南)。0 = 団長の机の天幕、1 = 物資の天幕(アルネ)、2 = 寝床の天幕。 */
    public static final int[][] CAMP_TENTS = {{592, -3564}, {598, -3564}, {601, -3556}};

    /** 手作りの家具(登録物なので、使う時に読む)。 */
    private static final class Hc {
        static final BlockState TABLE = TownDetail.hc("spruce_table", "shape", "single"), CHAIR = TownDetail.hc("spruce_chair", "facing", "north");
    }

    private static void camp(int x, int z, BlockState[] col, int g) {
        for (int k = 0; k < CAMP_TENTS.length; k++) {
            int[] t = CAMP_TENTS[k];
            int dx = x - t[0], dz = z - t[1];
            if (Math.abs(dx) <= 2 && Math.abs(dz) <= 3) {
                // 作り直し 2026-11-19: 中が空いた三角の天幕(前は布の塊で入れなかった)。棟は北南、高さ 4、口は南の真ん中
                int roof = 4 - Math.abs(dx);
                boolean end = Math.abs(dz) == 3, door = dz == 3 && dx == 0;
                col[g] = SPRUCE;
                for (int y = 1; y < roof; y++) col[g + y] = (end && !(door && y <= 2)) || Math.abs(dx) == 2 ? WHITE_WOOL : AIR;
                col[g + roof] = WHITE_WOOL;
                if (dx == 0 && dz == 0) col[g + roof - 1] = HANGING;
                if (end || Math.abs(dx) == 2) return;
                // 中の物(口の列 dz = 2 と真ん中の列は空ける)
                BlockState item = null;
                if (k == 0) item = dx == -1 && dz == -2 ? Hc.TABLE : dx == -1 && dz == -1 ? Hc.CHAIR : dx == 1 && dz == -2 ? BOOKSHELF : dx == 1 && dz == -1 ? BARREL : null;
                else if (k == 1) item = dx == -1 && dz <= 0 ? BARREL : dx == 1 && dz == -2 ? HAY : dx == 1 && dz == -1 ? BARREL : null;
                else item = dx == -1 && dz == -2 ? BED_HEAD : dx == -1 && dz == -1 ? BED_FOOT : dx == 1 && dz == -2 ? BARREL : dx == 1 && dz == -1 ? Hc.TABLE : null;
                if (item != null && dz <= 1) col[g + 1] = item;
                if (k == 1 && dx == -1 && dz == -2) col[g + 2] = BARREL;
                return;
            }
        }
        // 物資の天幕の看板(口の脇の柱の上の樽)
        if (x == CAMP_TENTS[1][0] + 2 && z == CAMP_TENTS[1][1] + 4) {
            col[g + 1] = SPRUCE_FENCE;
            col[g + 2] = SPRUCE_FENCE;
            col[g + 3] = BARREL;
            return;
        }
        if ((x == 595 || x == 603) && z == -3559) {
            col[g + 1] = SPRUCE_FENCE;
            col[g + 2] = SPRUCE_FENCE;
            col[g + 3] = SPRUCE_FENCE;
            col[g + 4] = BLUE_WOOL;
            col[g + 5] = LANTERN;
            return;
        }
        if (x == 593 && z == -3557) {
            col[g + 1] = SPRUCE_SLAB_TOP;
            col[g + 2] = LANTERN;
        }
        if ((x == 592 || x == 594) && z == -3556) col[g + 1] = HAY;
        if (x == FINDEL_LODE[0] && z == FINDEL_LODE[2]) col[g + 1] = LODESTONE;
    }

    // ==== 氷穴の村イスホル

    public static final int IX = 1300, IZ = -3960, IY = 89, IR = 35;
    /** 崖の岩の塊(x0, z0, x1, z1, 高さ)と、洞(中心 x, z、半径 x, z、床、天井の高さ)。 */
    public static final int[] CLIFF = {1262, -3948, 1338, -3866, 128};
    public static final int CAVE_X = 1300, CAVE_Z = -3906, CAVE_RX = 30, CAVE_RZ = 34, CAVE_H = 22;
    public static final int[] ISHOLT_LODE = {1300, IY + 1, -3906};
    public static final List<Hut> ISHOLT = List.of(
            new Hut("isholt_0", 1281, -3920, 1287, -3914, IY, 6, 1, false, Look.CAVE),
            new Hut("isholt_1", 1313, -3920, 1319, -3914, IY, 6, 3, false, Look.CAVE),
            new Hut("isholt_2", 1280, -3902, 1286, -3896, IY, 7, 1, false, Look.CAVE),
            new Hut("isholt_3", 1314, -3902, 1320, -3896, IY, 7, 3, false, Look.CAVE),
            new Hut("isholt_4", 1287, -3889, 1294, -3883, IY, 6, 2, true, Look.CAVE),
            new Hut("isholt_5", 1306, -3889, 1313, -3883, IY, 6, 2, true, Look.CAVE),
            new Hut("isholt_f0", 1276, -3985, 1283, -3979, IY, 5, 2, true, Look.FISHER),
            new Hut("isholt_f1", 1296, -3990, 1303, -3984, IY, 5, 2, true, Look.FISHER),
            new Hut("isholt_f2", 1316, -3985, 1323, -3979, IY, 5, 2, true, Look.FISHER));

    /** 洞の中か(楕円の正規化した距離 < 1)。 */
    static double caveE(int x, int z) {
        double ex = (x - CAVE_X) / (double) CAVE_RX, ez = (z - CAVE_Z) / (double) CAVE_RZ;
        return Math.sqrt(ex * ex + ez * ez);
    }

    /** 洞の天井の高さ(床からの高さ。口は北の縁の |x − 中心| ≤ 8)。 */
    static int caveCeil(int x, int z) {
        double e = caveE(x, z);
        if (e >= 1) return z < CAVE_Z && Math.abs(x - CAVE_X) <= 8 ? 9 - Math.abs(x - CAVE_X) / 3 : -1;
        return (int) Math.round(4 + (CAVE_H - 4) * Math.sqrt(1 - e * e));
    }

    private static boolean isholtCovers(int x, int z) {
        return (x - IX) * (x - IX) + (z - IZ) * (z - IZ) <= IR * IR || inRect(CLIFF, x, z, 0);
    }

    private static void isholt(int x, int z, BlockState[] col) {
        int g = IY - WorldShape.MIN_Y;
        double q = rnd(x, z, 30);
        if (inRect(CLIFF, x, z, 0)) {
            int nat = topOf(col);
            int top = Math.max(nat, CLIFF[4] - WorldShape.MIN_Y + (int) Math.round(6 * (Noise.fbm(x / 8.0, z / 8.0, 2, SEED + 31) - 0.5)));
            for (int i = 1; i <= top && i < col.length; i++) if (i >= g - 6 || col[i].isAir() || col[i].is(Blocks.WATER)) col[i] = rock(x, i, z);
            for (int i = top + 1; i < col.length; i++) col[i] = AIR;
            col[Math.min(col.length - 1, top + 1)] = q < 0.7 ? SNOW : AIR;
            int ceil = caveCeil(x, z);
            if (ceil < 0) return;
            // 洞: 床・空洞・天井と壁の氷・氷柱・氷の柱
            col[g] = q < 0.45 ? SNOW : q < 0.7 ? PACKED_ICE : q < 0.88 ? GRAVEL : BLUE_ICE;
            for (int y = 1; y <= ceil; y++) col[g + y] = AIR;
            col[g + ceil + 1] = q < 0.4 ? BLUE_ICE : q < 0.8 ? PACKED_ICE : ICE;
            col[g + ceil + 2] = PACKED_ICE;
            double e = caveE(x, z);
            if (e > 0.9 && e < 1 && !(z < CAVE_Z && Math.abs(x - CAVE_X) <= 9)) for (int y = 1; y <= ceil; y++) if (rnd(x + y, z, 32) < 0.5) col[g + y] = rnd(x, z + y, 33) < 0.5 ? BLUE_ICE : PACKED_ICE;
            if (rnd(x, z, 34) < 0.09 && e < 0.92) {
                int len = 2 + (int) (rnd(x, z, 35) * 5);
                for (int y = ceil; y > ceil - len && y > 3; y--) col[g + y] = y == ceil - len + 1 ? ICICLE : rnd(x, y, 36) < 0.5 ? PACKED_ICE : ICE;
            }
            int[][] pillars = {{1292, -3918}, {1308, -3918}, {1300, -3880}};
            for (int[] pl : pillars) if (Math.hypot(x - pl[0], z - pl[1]) < 1.6) for (int y = 1; y <= ceil; y++) col[g + y] = y % 5 == 0 ? PACKED_ICE : BLUE_ICE;
            // 灯り(洞の中に吊り灯)
            if (Math.floorMod(x, 9) == 4 && Math.floorMod(z, 9) == 4 && e < 0.85 && ceil > 8) {
                col[g + ceil] = CHAIN;
                col[g + ceil - 1] = HANGING;
            }
            boolean inside = false;
            for (Hut b : ISHOLT) {
                if (!b.roofCell(x, z)) continue;
                hut(b, x, z, col);
                if (b.foot(x, z)) {
                    inside = true;
                    furnish(b, x, z, col, TownDetail.Role.HOUSE, b.x0(), b.z0());
                }
            }
            if (Math.hypot(x - CAVE_X, z - CAVE_Z) < 4.5) col[g] = Math.floorMod(x + z, 2) == 0 ? P_ANDESITE : PACKED_ICE;
            if (x == ISHOLT_LODE[0] && z == ISHOLT_LODE[2]) col[g + 1] = LODESTONE;
            return;
        }
        // 段の上(漁師の小屋と魚の干し場)
        for (int i = g + 1; i < Math.min(col.length, g + 30); i++) col[i] = AIR;
        col[g] = q < 0.65 ? SNOW : q < 0.8 ? GRAVEL : q < 0.92 ? STONE : PACKED_ICE;
        for (Hut b : ISHOLT) {
            if (!b.roofCell(x, z)) continue;
            hut(b, x, z, col);
            if (b.foot(x, z)) furnish(b, x, z, col, TownDetail.Role.HOUSE, b.x0(), b.z0());
        }
        if (z == -3972 && x >= 1285 && x <= 1315 && Math.floorMod(x, 5) != 0) {
            col[g + 1] = Math.floorMod(x, 5) == 1 || Math.floorMod(x, 5) == 4 ? SPRUCE_FENCE : AIR;
            col[g + 2] = SPRUCE_FENCE;
            col[g + 3] = CHAIN_X;
        }
        if (z == -3972 && Math.floorMod(x, 5) == 0 && x >= 1285 && x <= 1315) {
            col[g + 1] = SPRUCE_FENCE;
            col[g + 2] = SPRUCE_FENCE;
            col[g + 3] = SPRUCE_FENCE;
        }
    }

    // ==== 天幕の野営タルン

    public static final int TX = 1540, TZ = -3240, TY = 121, TR = 34;
    /** 天幕(中心 x, z、半径)。輪に 7 つ、扉は真ん中の火の場へ。 */
    public static final int[][] YURTS = yurts();
    public static final int[] TARUN_LODE = {1540, TY + 1, -3252};
    /** 山羊の囲い(x0, z0, x1, z1)。 */
    public static final int[][] PENS = {{1551, -3220, 1560, -3213}, {1530, -3216, 1538, -3209}};

    private static int[][] yurts() {
        int[][] out = new int[7][];
        for (int i = 0; i < 7; i++) {
            double a = Math.PI * 2 * i / 7 - Math.PI / 2 + 0.25;
            out[i] = new int[] {TX + (int) Math.round(Math.cos(a) * 18), TZ + (int) Math.round(Math.sin(a) * 18), i % 3 == 0 ? 5 : 4};
        }
        return out;
    }

    private static boolean tarunCovers(int x, int z) {
        return (x - TX) * (x - TX) + (z - TZ) * (z - TZ) <= TR * TR;
    }

    /** 天幕の扉の列(真ん中を向く壁の 1 マス)。 */
    public static int[] yurtDoor(int[] y) {
        double a = Math.atan2(TZ - y[1], TX - y[0]);
        for (double t = y[2] - 0.6; t < y[2] + 1.5; t += 0.1) {
            int dx = (int) Math.round(Math.cos(a) * t), dz = (int) Math.round(Math.sin(a) * t);
            double d = Math.hypot(dx, dz);
            if (d >= y[2] - 0.6 && d < y[2] + 0.6) return new int[] {y[0] + dx, y[1] + dz};
        }
        return new int[] {y[0] + (int) Math.round(Math.cos(a) * y[2]), y[1] + (int) Math.round(Math.sin(a) * y[2])};
    }

    private static void tarun(int x, int z, BlockState[] col) {
        int g = TY - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 25); i++) col[i] = AIR;
        double q = rnd(x, z, 40);
        double dc = Math.hypot(x - TX, z - TZ);
        col[g] = dc < 8 ? (q < 0.5 ? COARSE : GRAVEL) : q < 0.72 ? SNOW : q < 0.85 ? COARSE : q < 0.93 ? GRAVEL : STONE;
        // 火の場: 溶岩の大釜、石の縁と腰掛けの丸太、4 本の灯り
        if (dc < 1.2) {
            col[g + 1] = LAVA_CAULDRON;
            return;
        }
        if (dc < 2.4) {
            col[g + 1] = COBBLE_WALL;
            return;
        }
        if (dc >= 4.5 && dc < 5.5 && Math.floorMod(x + z, 3) == 0) col[g + 1] = log(SPRUCE_LOG, Math.abs(x - TX) > Math.abs(z - TZ) ? Direction.Axis.Z : Direction.Axis.X);
        if (Math.abs(x - TX) == 6 && Math.abs(z - TZ) == 6) {
            col[g + 1] = SPRUCE_FENCE;
            col[g + 2] = SPRUCE_FENCE;
            col[g + 3] = LANTERN;
        }
        for (int[] y : YURTS) {
            double d = Math.hypot(x - y[0], z - y[1]);
            double r = y[2];
            if (d >= r + 0.6) continue;
            int[] door = yurtDoor(y);
            boolean wallRing = d >= r - 0.6;
            if (d < r - 0.6) {
                col[g] = SPRUCE;
                col[g + 1] = Math.floorMod(x + z, 3) == 0 ? RED_CARPET : WHITE_CARPET;
                if (d < 0.8) col[g + 1] = CAULDRON;
                // 作り直し 2026-11-19: 壁沿いに樽・飼い葉・機織り(戸口の脇は空ける)
                if (d >= r - 1.7 && Math.hypot(x - door[0], z - door[1]) > 2.5 && Math.floorMod(x * 7 + z * 3, 3) == 0)
                    col[g + 1] = switch (Math.floorMod(x + z, 3)) {
                        case 0 -> BARREL;
                        case 1 -> HAY;
                        default -> of(Blocks.LOOM);
                    };
            }
            if (wallRing) {
                boolean doorHere = x == door[0] && z == door[1];
                for (int yy = 1; yy <= 3; yy++) {
                    if (doorHere && yy <= 2) {
                        Direction f = Math.abs(TX - y[0]) > Math.abs(TZ - y[1]) ? (TX > y[0] ? Direction.EAST : Direction.WEST) : (TZ > y[1] ? Direction.SOUTH : Direction.NORTH);
                        col[g + yy] = door(Blocks.SPRUCE_DOOR, f, yy == 2);
                    } else col[g + yy] = yy == 2 && Math.floorMod(x * 3 + z, 4) == 0 ? SPRUCE_FENCE : rnd(x, z + yy, 41) < 0.5 ? WHITE_WOOL : LIGHT_GRAY_WOOL;
                }
            }
            // 丸い屋根(毛皮の茶と白)、真ん中に煙の穴の輪
            int ry = 4 + (int) Math.round((r + 0.6 - d) * 0.6);
            col[g + ry] = d < 0.8 ? SPRUCE_SLAB : rnd(x, z, 42) < 0.5 ? BROWN_WOOL : WHITE_WOOL;
            if (d >= 0.8 && d < r - 0.6 && rnd(x, z, 43) < 0.5) col[g + ry + 1] = SNOW;
            if (d < 0.8) col[g + ry - 1] = HANGING;
            return;
        }
        for (int[] p : PENS) {
            if (!inRect(p, x, z, 0)) continue;
            boolean rim = x == p[0] || x == p[2] || z == p[1] || z == p[3];
            col[g] = q < 0.5 ? COARSE : HAY;
            if (rim) col[g + 1] = z == p[1] && x == (p[0] + p[2]) / 2
                    ? Blocks.SPRUCE_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH) : SPRUCE_FENCE;
            else if (x == p[0] + 2 && z == p[3] - 2) col[g + 1] = WATER_CAULDRON;
            else if (x == p[2] - 2 && z == p[3] - 2) col[g + 1] = HAY;
            return;
        }
        // 商人アルタンの天幕の看板(戸口の脇の柱の上の樽)
        if (x == YURTS[0][0] + 3 && z == YURTS[0][1] + 5) {
            col[g + 1] = SPRUCE_FENCE;
            col[g + 2] = SPRUCE_FENCE;
            col[g + 3] = BARREL;
            return;
        }
        // 干し場(毛皮の干し竿)
        if ((z == -3268 || z == -3266) && x >= 1532 && x <= 1548) {
            if (Math.floorMod(x, 4) == 0) {
                col[g + 1] = SPRUCE_FENCE;
                col[g + 2] = SPRUCE_FENCE;
                col[g + 3] = SPRUCE_FENCE;
            } else {
                col[g + 3] = SPRUCE_FENCE;
                col[g + 2] = rnd(x, z, 44) < 0.5 ? BROWN_WOOL : LIGHT_GRAY_WOOL;
            }
        }
        if (x == TARUN_LODE[0] && z == TARUN_LODE[2]) col[g + 1] = LODESTONE;
    }

    // ==== 狼煙の村カルドラ

    /** 段(西の端の x、地面の高さ)。下から段 3・段 2・段 1・尾根の上。東の端は KX1。南北は KZ0〜KZ1。 */
    public static final int[][] TERR = {{1042, 208}, {1066, 215}, {1090, 222}, {1114, 229}};
    public static final int KX1 = 1136, KZ0 = -2742, KZ1 = -2698, PATH_Z0 = -2721, PATH_Z1 = -2719, STAIR_LEN = 7;
    /** 狼煙台(x0, z0, x1, z1)、高さ(頂の床)、頂の火の位置。 */
    public static final int[] TOWER = {1125, -2723, 1131, -2717};
    public static final int TOWER_H = 12, FIRE_X = 1128, FIRE_Z = -2720, FIRE_Y = 229 + TOWER_H + 1;
    public static final int[] KALDRA_LODE = {1119, 230, -2713};
    public static final List<Hut> KALDRA = List.of(
            new Hut("kaldra_0", 1043, -2739, 1050, -2732, 208, 6, 2, true, Look.WATCH),
            new Hut("kaldra_1", 1052, -2739, 1058, -2732, 208, 6, 2, true, Look.WATCH),
            new Hut("kaldra_2", 1043, -2708, 1050, -2701, 208, 6, 0, true, Look.WATCH),
            new Hut("kaldra_3", 1052, -2708, 1058, -2701, 208, 6, 0, true, Look.WATCH),
            new Hut("kaldra_4", 1067, -2739, 1074, -2732, 215, 6, 2, true, Look.WATCH),
            new Hut("kaldra_5", 1076, -2739, 1082, -2732, 215, 6, 2, true, Look.WATCH),
            new Hut("kaldra_6", 1067, -2708, 1074, -2701, 215, 6, 0, true, Look.WATCH),
            new Hut("kaldra_7", 1076, -2708, 1082, -2701, 215, 6, 0, true, Look.WATCH),
            new Hut("kaldra_barracks", 1092, -2740, 1105, -2731, 222, 7, 2, true, Look.WATCH),
            new Hut("kaldra_8", 1092, -2708, 1099, -2701, 222, 6, 0, true, Look.WATCH),
            new Hut("kaldra_9", 1101, -2708, 1106, -2701, 222, 6, 0, true, Look.WATCH),
            new Hut("kaldra_watch", 1116, -2735, 1123, -2729, 229, 6, 2, true, Look.WATCH));

    private static int terr(int x) {
        for (int i = TERR.length - 1; i > 0; i--) if (x >= TERR[i][0]) return i;
        return 0;
    }

    /** 段と石段の地面の高さ。 */
    public static int kaldraY(int x, int z) {
        int i = terr(x);
        if (z >= PATH_Z0 && z <= PATH_Z1 && i + 1 < TERR.length && x >= TERR[i + 1][0] - STAIR_LEN) return TERR[i][1] + (x - (TERR[i + 1][0] - STAIR_LEN));
        return TERR[i][1];
    }

    private static boolean kaldraCovers(int x, int z) {
        return x >= TERR[0][0] && x <= KX1 && z >= KZ0 && z <= KZ1;
    }

    private static void kaldra(int x, int z, BlockState[] col) {
        int i = terr(x);
        int y = kaldraY(x, z);
        int g = y - WorldShape.MIN_Y;
        for (int k = g + 1; k < Math.min(col.length, g + 40); k++) col[k] = AIR;
        for (int k = g - 12; k < g; k++) if (col[k].isAir() || col[k].is(Blocks.WATER) || col[k].is(Blocks.SNOW_BLOCK)) col[k] = rock(x, k, z);
        double q = rnd(x, z, 50);
        boolean path = z >= PATH_Z0 && z <= PATH_Z1;
        boolean stair = path && y != TERR[i][1];
        if (stair) {
            col[g] = stair(Blocks.STONE_BRICK_STAIRS, Direction.EAST);
            col[g - 1] = BRICKS;
            return;
        }
        col[g] = path || Math.abs(z - (PATH_Z0 + PATH_Z1) / 2) <= 2 && q < 0.5 ? (q < 0.5 ? GRAVEL : COBBLE) : q < 0.7 ? SNOW : q < 0.85 ? COARSE : STONE;
        // 土留め: 段の西の端(一つ下の段との間)は石積みの壁、上に低い石垣と灯り
        if (i > 0 && x == TERR[i][0] && !path) {
            int drop = TERR[i][1] - TERR[i - 1][1];
            for (int k = g - drop + 1; k <= g; k++) col[k] = rnd(x, z + k, 51) < 0.2 ? CRACKED : rnd(x, z + k, 52) < 0.15 ? of(Blocks.MOSSY_STONE_BRICKS) : BRICKS;
            col[g + 1] = COBBLE_WALL;
            if (Math.floorMod(z, 6) == 0) col[g + 2] = LANTERN;
            return;
        }
        // 段の北と南の縁の低い石垣
        if ((z == KZ0 || z == KZ1) && Math.floorMod(x, 9) != 4) col[g + 1] = COBBLE_WALL;
        if (inRect(TOWER, x, z, 0)) {
            tower(x, z, col, g);
            return;
        }
        boolean inside = false;
        for (Hut b : KALDRA) {
            if (!b.roofCell(x, z)) continue;
            hut(b, x, z, col);
            if (b.foot(x, z)) {
                inside = true;
                furnish(b, x, z, col, TownDetail.Role.HOUSE, b.x0(), b.z0());
            }
        }
        if (inside) return;
        // 道の両脇の灯り
        if ((z == PATH_Z0 - 2 || z == PATH_Z1 + 2) && Math.floorMod(x, 8) == 3 && col[g + 1].isAir()) {
            col[g + 1] = SPRUCE_FENCE;
            col[g + 2] = SPRUCE_FENCE;
            col[g + 3] = LANTERN;
        }
        if (x == KALDRA_LODE[0] && z == KALDRA_LODE[2]) col[g + 1] = LODESTONE;
    }

    /** 狼煙台: 石の塔(下に部屋、西に戸口)、頂に胸壁と火(溶岩の大釜とまわりの溶岩の塊)。 */
    private static void tower(int x, int z, BlockState[] col, int g) {
        boolean edge = x == TOWER[0] || x == TOWER[2] || z == TOWER[1] || z == TOWER[3];
        boolean corner = (x == TOWER[0] || x == TOWER[2]) && (z == TOWER[1] || z == TOWER[3]);
        boolean door = x == TOWER[0] && z == FIRE_Z;
        for (int y = 1; y <= TOWER_H; y++) {
            BlockState s;
            if (door && y <= 2) s = AIR;
            else if (door && y == 3) s = stair(Blocks.STONE_BRICK_STAIRS, Direction.WEST).setValue(StairBlock.HALF, Half.TOP);
            else if (!edge && y <= 4) s = AIR;
            else if (!edge && y == 5) s = SPRUCE;
            else if (corner || y == 5 || y == 9) s = y == 5 || y == 9 ? DEEP_TILES : BRICKS;
            else s = rnd(x + y, z, 53) < 0.2 ? CRACKED : BRICKS;
            col[g + y] = s;
        }
        col[g] = edge ? BRICKS : SPRUCE;
        if (!edge && x == TOWER[2] - 1 && z == TOWER[1] + 1) col[g + 1] = HAY;
        if (!edge && x == TOWER[0] + 1 && z == TOWER[1] + 1) col[g + 4] = HANGING;
        // 頂
        int t = g + TOWER_H + 1;
        int dx = x - FIRE_X, dz = z - FIRE_Z;
        if (edge) {
            col[t] = Math.floorMod(x + z, 2) == 0 ? BRICKS : WALL;
            if (corner) col[t + 1] = LANTERN;
        } else if (dx == 0 && dz == 0) col[t] = LAVA_CAULDRON;
        else if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) col[t - 1] = of(Blocks.MAGMA_BLOCK);
        // 壁に吊り灯
        if (z == FIRE_Z && (x == TOWER[0] || x == TOWER[2]) && !door) col[g + 7] = PANE;
    }

    /** 木を生やさない所(カルドラの段と、僧院の棚の周り)。 */
    public static boolean clearOfTrees(double x, double z) {
        if (x >= TERR[0][0] - 6 && x <= KX1 + 6 && z >= KZ0 - 6 && z <= KZ1 + 6) return true;
        return x >= 594 && x <= 705 && z >= -3656 && z <= -3555;
    }

    // ==== 入口(WorldShape.fill と WorldLayout.flatten が呼ぶ)

    public static boolean covers(int x, int z) {
        return serakCovers(x, z) || findelCovers(x, z) || isholtCovers(x, z) || tarunCovers(x, z) || kaldraCovers(x, z);
    }

    public static void overlay(int x, int z, BlockState[] col) {
        if (serakCovers(x, z)) serak(x, z, col);
        else if (findelCovers(x, z)) findel(x, z, col);
        else if (isholtCovers(x, z)) isholt(x, z, col);
        else if (kaldraCovers(x, z)) kaldra(x, z, col);
        else tarun(x, z, col);
    }

    /** 整地: 氷穴の村の崖の岩の塊(洞の上の崖)。拠点の円は WorldLayout の普通の整地。 */
    @Nullable
    public static double[] flatten(double x, double z) {
        double[] k = kaldraFlatten(x, z);
        if (k != null) return k;
        double ox = Math.max(0, Math.max(CLIFF[0] - x, x - CLIFF[2])), oz = Math.max(0, Math.max(CLIFF[1] - z, z - CLIFF[3]));
        double d = Math.hypot(ox, oz);
        if (d > 16) return null;
        if (z < CLIFF[1] && Math.hypot(x - IX, z - IZ) <= IR + 20) return null;
        double t = 1 - d / 16;
        return new double[] {d <= 0 ? 1 : t * t * (3 - 2 * t), CLIFF[4], 0};
    }

    /** カルドラの段へならす(段の外 12 ブロックはなだらかに)。 */
    @Nullable
    private static double[] kaldraFlatten(double x, double z) {
        int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
        double ox = Math.max(0, Math.max(TERR[0][0] - x, x - KX1)), oz = Math.max(0, Math.max(KZ0 - z, z - KZ1));
        double d = Math.hypot(ox, oz);
        if (d > 12) return null;
        int cx = Math.max(TERR[0][0], Math.min(KX1, xi)), cz = Math.max(KZ0, Math.min(KZ1, zi));
        if (d <= 0) return new double[] {1, kaldraY(xi, zi), 0};
        double t = 1 - d / 12;
        return new double[] {t * t * (3 - 2 * t), kaldraY(cx, cz), 0};
    }

    /** 建物の全部(GameTest 用)。 */
    public static List<Hut> all() {
        List<Hut> out = new ArrayList<>(SERAK);
        out.addAll(FINDEL);
        out.addAll(ISHOLT);
        out.addAll(KALDRA);
        return out;
    }
}
