package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import org.jetbrains.annotations.Nullable;

/**
 * エルダ大森林の洞窟 10 とカルム荒野・グラシエ山脈・ノクト湿地の洞窟各 10(P4。純関数。依頼者の決定 2026-11-13: 主題別の 10 種、宝は 20 分に 1 回、中に雑魚・奥に精鋭 1)。
 * 形はどれも「入口 → 曲がる通路 → 大部屋 → 脇の小部屋と、奥の宝の部屋」。主題ごとに壁・床・飾り・灯りが違い、根の立坑は
 * 地表から開いた縦穴を螺旋の段で下り、滝裏の洞は名所「大滝と虹の淵」の岩山から入って滝の裏の窓を通る。
 * 部屋と通路は形の距離(負 = 中)で彫り、壁から 3 ブロックまでを主題の石で包む。地表から 2 ブロックより上は彫らない(深い所だけ)。
 * 進行(敵・宝)は Explore、出現表は rpg/caves/&lt;洞窟&gt;.json。
 */
public final class EldaCaves {

    /** SHROOM〜SPIRIT = エルダ、WIND〜QUARRY = リーフェ(LEAFE)、ICICLE〜CREVASSE = グラシエ(GLACIE)、SALT〜EMBER = カルム(CALM。calm() が序数で見る)、CATACOMB〜FIREFLY = ノクト(NOCT)。 */
    public enum Theme {
        SHROOM, LAKE, GEODE, ROOTS, DEN, WEB, MINE, FALLS, DRIP, SPIRIT, WIND, QUARTZ, WARREN, CELLAR, SPRING, HIVE, SUN, FOSSIL, SEA, QUARRY,
        // グラシエ山脈(P4。主題は氷と封印・買い手の傭兵)
        ICICLE, FROZEN_LAKE, MERC_HIDEOUT, HOT_SPRING, FROST_GEODE, LEOPARD_DEN, ICE_TOMB, FROZEN_MINE, SEAL_SHRINE, CREVASSE,
        // カルム荒野(P4。依頼者の決定 2026-11-14: 案 A。化石の洞はリーフェと名前がぶつかったので獣骨の洞 BONES・bone_cave)
        SALT, GLASS, GOLD_MINE, HIDEOUT, QANAT, NEST, TOMB, BONES, MAGMA, EMBER,
        // ノクト湿地(P4。依頼者の決定 2026-11-14: 主題は案 A「弔いと澱」)
        CATACOMB, SUNKEN_CHAPEL, COFFIN_VAULT, OSSUARY, COIN_POOL, SLUDGE, PEAT_PIT, FLOODED_MINE, MUD_ROOTS, FIREFLY;

        /** 灯りを魂の灯りにする主題。 */
        boolean soul() {
            return this == SPIRIT || this == ROOTS || this == WEB || this == CATACOMB || this == COFFIN_VAULT || this == OSSUARY || this == SLUDGE || this == ICE_TOMB || this == SEAL_SHRINE;
        }

        /** カルムの主題か(入口の岩山の上に苔を載せない)。 */
        public boolean calm() {
            return ordinal() >= SALT.ordinal() && ordinal() <= EMBER.ordinal();
        }
    }

    public enum Kind { TUBE, HALL, SIDE, BACK, SHAFT }

    /**
     * 洞窟の節。x・z は世界の座標、drop は入口の床からの深さ、r は半径(通路は太さ)、h は天井までの高さ、parent はつながる節。
     */
    public record Node(double x, double z, int drop, double r, int h, Kind kind, int parent) {}

    /**
     * @param x 入口(外の地面の上の通路の端)の座標
     */
    public record Cave(String id, Theme theme, int x, int z, List<Node> nodes, boolean mound, int x0, int z0, int x1, int z1) {
        public Node node(Kind k) {
            for (Node n : nodes) if (n.kind() == k) return n;
            return null;
        }

        public boolean covers(int px, int pz) {
            return px >= x0 && px <= x1 && pz >= z0 && pz <= z1;
        }
    }

    /** 通路の太さ・入口の岩山の中心(入口から前へ)と半径。 */
    public static final double TUBE_R = 2.2;
    public static final double MOUND_F = 6, MOUND_R = 8.5;
    /** 根の立坑: 1 周で下る高さ・段の内側の半径・縦穴の半径・底の深さ。 */
    public static final int SHAFT_TURN = 16, SHAFT_DEPTH = 24;
    public static final double SHAFT_IN = 4.6, SHAFT_R = 8;

    private static final int SEED = WorldShape.SEED + 3300;

    /**
     * リーフェ平原の洞窟 10(P4。依頼者の決定 2026-11-14: 名所 8・洞窟 10 を空いた所へ。作りはエルダと同じ)。主題は土地柄から:
     * 西の岩の原 = 風の抜け穴、岬 = 潮騒の洞、南の麦の野 = 陽石の洞、牧場の町の東 = 麦蔵の古い地下室、ゴブリンの尾根 = ゴブリンの巣穴、
     * 湖畔 = 湧き水の洞、花畑の村の北 = 大蜂の巣穴、石切り場の荒れ野 = 古い石切りの坑、東の林の北 = 石英の脈の洞、ミルフェンの西 = 化石の洞。
     * 場所は GameTest で拠点・道・祭壇・地下砦・海と湖から離れた所を探して決めた。
     */
    public static final List<Cave> LEAFE = List.of(
            template("wind_burrow", Theme.WIND, -560, 200, 270, 1),
            template("tide_grotto", Theme.SEA, -560, 470, 270, 1),
            template("sunstone_cave", Theme.SUN, 150, 560, 270, 1),
            template("old_cellar", Theme.CELLAR, -330, -120, 90, 1),
            template("goblin_warren", Theme.WARREN, -540, -640, 270, 1),
            template("spring_hollow", Theme.SPRING, -380, -890, 180, 1),
            template("bee_hollow", Theme.HIVE, 300, -660, 0, 1),
            template("old_quarry_pit", Theme.QUARRY, 590, -720, 90, 1),
            template("quartz_vein", Theme.QUARTZ, 660, -380, 270, 1),
            template("fossil_cave", Theme.FOSSIL, 200, 140, 270, 1));

    /** エルダの洞窟 10。 */
    public static final List<Cave> ELDA = List.of(
            template("glow_grotto", Theme.SHROOM, -1410, -1330, 0, 1),
            template("moss_lake", Theme.LAKE, -1820, -1780, 0, -1),
            template("amethyst_geode", Theme.GEODE, -960, -2380, 0, 1),
            shaft("root_shaft", -1880, -1980, 0, 1),
            template("wolf_den", Theme.DEN, -2180, -1080, 0, -1),
            template("web_hollow", Theme.WEB, -1400, -2230, 0, 1),
            template("old_mine", Theme.MINE, -1310, -1930, 270, -1),
            falls(),
            template("drip_cavern", Theme.DRIP, -1100, -1100, 270, 1),
            template("spirit_grotto", Theme.SPIRIT, -1880, -1300, 180, -1));

    /** ノクト湿地の洞窟 10(P4。依頼者の決定 2026-11-14: 主題は案 A「弔いと澱」。仕組みはエルダと同じ。装飾品は洞窟の敵だけが落とす)。 */
    public static final List<Cave> NOCT = List.of(
            template("catacomb", Theme.CATACOMB, 1990, -1870, 0, -1),
            template("sunken_chapel", Theme.SUNKEN_CHAPEL, 1210, -2440, 90, -1),
            template("coffin_vault", Theme.COFFIN_VAULT, 880, -1810, 270, 1),
            template("ossuary_cave", Theme.OSSUARY, 1600, -2290, 90, -1),
            template("coin_pool", Theme.COIN_POOL, 1330, -1810, 0, -1),
            template("sludge_pool", Theme.SLUDGE, 1300, -1390, 0, 1),
            template("peat_pit", Theme.PEAT_PIT, 1240, -970, 0, 1),
            template("flooded_mine", Theme.FLOODED_MINE, 1900, -1360, 90, 1),
            template("mud_roots", Theme.MUD_ROOTS, 2050, -940, 90, -1),
            template("firefly_cave", Theme.FIREFLY, 880, -2260, 270, 1));

    /** 全部の洞窟(エルダ + リーフェ。他の地域は CALM・GLACIE・NOCT、全部は EVERY)。 */
    public static final List<Cave> ALL = java.util.stream.Stream.concat(ELDA.stream(), LEAFE.stream()).toList();

    /** カルム荒野の洞窟 10(P4。依頼者の決定 2026-11-14: 主題は案 A。仕組みはエルダと同じ)。 */
    public static final List<Cave> CALM = List.of(
            template("salt_grotto", Theme.SALT, -2000, -3820, 270, 1),
            template("glass_cave", Theme.GLASS, -600, -3500, 90, -1),
            template("gold_mine", Theme.GOLD_MINE, -950, -2870, 0, 1),
            template("bandit_hideout", Theme.HIDEOUT, -2150, -3330, 270, -1),
            template("qanat", Theme.QANAT, -1480, -3480, 0, 1),
            template("scorpion_nest", Theme.NEST, -1800, -2900, 270, 1),
            template("sand_tomb", Theme.TOMB, -1780, -3930, 90, -1),
            template("bone_cave", Theme.BONES, -1200, -3870, 90, 1),
            template("magma_rift", Theme.MAGMA, -550, -3700, 90, -1),
            template("ember_cave", Theme.EMBER, -1250, -2960, 0, -1));

    /** グラシエ山脈の洞窟 10(P4。仕組みはエルダと同じ。置き場所は地形を調べて、拠点・道・狩場・ダンジョンから離した。装飾品は洞窟の敵だけが落とす)。 */
    public static final List<Cave> GLACIE = List.of(
            template("icicle_grotto", Theme.ICICLE, 210, -3320, 180, -1),
            template("frozen_lake", Theme.FROZEN_LAKE, 600, -3170, 0, -1),
            template("hunter_hideout", Theme.MERC_HIDEOUT, 1020, -3050, 0, -1),
            template("hot_spring_cave", Theme.HOT_SPRING, 1230, -2600, 90, -1),
            template("frost_geode", Theme.FROST_GEODE, 1440, -2510, 270, -1),
            template("leopard_den", Theme.LEOPARD_DEN, 1740, -3380, 270, -1),
            template("ice_tomb", Theme.ICE_TOMB, 1650, -3590, 270, -1),
            template("frozen_mine", Theme.FROZEN_MINE, 1140, -3980, 0, -1),
            template("seal_shrine", Theme.SEAL_SHRINE, 870, -3740, 180, -1),
            template("crevasse", Theme.CREVASSE, 360, -3950, 0, -1));

    /** 全部の地域の洞窟(地形・進行・発見はこれを回す)。 */
    public static final List<Cave> EVERY = java.util.stream.Stream.of(ALL, CALM, NOCT, GLACIE).flatMap(List::stream).toList();

    private EldaCaves() {}

    public static Cave byId(String id) {
        for (Cave c : EVERY) if (c.id().equals(id)) return c;
        return null;
    }

    // ---- 形

    /** 前 f・横 s(右手)を世界の座標へ。facing = 0 で北(−z)、90 で東。 */
    private static double[] at(int x, int z, double facing, double f, double s) {
        double a = Math.toRadians(facing);
        double fx = Math.sin(a), fz = -Math.cos(a), sx = Math.cos(a), sz = Math.sin(a);
        return new double[] {x + fx * f + sx * s, z + fz * f + sz * s};
    }

    private static Node node(int x, int z, double facing, double f, double s, int drop, double r, int h, Kind k, int parent) {
        double[] p = at(x, z, facing, f, s);
        return new Node(p[0], p[1], drop, r, h, k, parent);
    }

    private static Cave make(String id, Theme theme, int x, int z, List<Node> nodes, boolean mound) {
        double x0 = x, z0 = z, x1 = x, z1 = z;
        for (Node n : nodes) {
            double m = Math.max(n.r(), TUBE_R) + 5;
            x0 = Math.min(x0, n.x() - m);
            z0 = Math.min(z0, n.z() - m);
            x1 = Math.max(x1, n.x() + m);
            z1 = Math.max(z1, n.z() + m);
        }
        return new Cave(id, theme, x, z, List.copyOf(nodes), mound, (int) Math.floor(x0), (int) Math.floor(z0), (int) Math.ceil(x1), (int) Math.ceil(z1));
    }

    /** ふつうの形: 入口 → 口 → 曲がり 2 つ → 大部屋 → 脇の小部屋・奥の宝の部屋。m = 曲がりの左右。 */
    /** 形の候補(試験で置き場所を探す時に使う)。 */
    public static Cave candidate(String id, Theme theme, int x, int z, double facing, int m) {
        return theme == Theme.ROOTS ? shaft(id, x, z, facing, m) : template(id, theme, x, z, facing, m);
    }

    private static Cave template(String id, Theme theme, int x, int z, double facing, int m) {
        List<Node> n = new ArrayList<>();
        n.add(node(x, z, facing, 0, 0, 0, TUBE_R, 4, Kind.TUBE, -1));
        n.add(node(x, z, facing, 12, 0, 1, 2.4, 4, Kind.TUBE, 0));
        n.add(node(x, z, facing, 24, 4 * m, 4, 2.6, 5, Kind.TUBE, 1));
        n.add(node(x, z, facing, 36, -2 * m, 7, 2.6, 5, Kind.TUBE, 2));
        n.add(node(x, z, facing, 61, 0, 12, 11, 10, Kind.HALL, 3));
        n.add(node(x, z, facing, 62, -25 * m, 12, 6.5, 6, Kind.SIDE, 4));
        n.add(node(x, z, facing, 86, 6 * m, 15, 7, 7, Kind.BACK, 4));
        return make(id, theme, x, z, n, true);
    }

    /** 根の立坑: 入口 → 縦穴(螺旋の段で底へ)→ 大部屋 → 脇・奥。 */
    private static Cave shaft(String id, int x, int z, double facing, int m) {
        List<Node> n = new ArrayList<>();
        n.add(node(x, z, facing, 0, 0, 0, TUBE_R, 4, Kind.TUBE, -1));
        n.add(node(x, z, facing, 12, 0, SHAFT_DEPTH, SHAFT_R, 0, Kind.SHAFT, 0));
        n.add(node(x, z, facing, 38, 0, SHAFT_DEPTH, 10, 9, Kind.HALL, 1));
        n.add(node(x, z, facing, 40, -22 * m, SHAFT_DEPTH, 6.5, 6, Kind.SIDE, 2));
        n.add(node(x, z, facing, 62, 5 * m, SHAFT_DEPTH + 2, 7, 7, Kind.BACK, 2));
        return make(id, Theme.ROOTS, x, z, n, false);
    }

    /** 滝裏の洞: 名所の岩山の南の面の東から入り、滝の裏を通って北の大部屋へ。床の基準は名所の土台。 */
    private static Cave falls() {
        EldaLandmarks.Landmark l = EldaLandmarks.GREAT_FALLS;
        int cx = l.x(), cz = l.z(), f = EldaLandmarks.FACE;
        List<Node> n = new ArrayList<>();
        n.add(new Node(cx + 8, cz + f + 9, 0, TUBE_R, 4, Kind.TUBE, -1));
        n.add(new Node(cx + 8, cz + f - 1, 0, 2.4, 4, Kind.TUBE, 0));
        n.add(new Node(cx - 2, cz + f - 3, 1, 2.4, 4, Kind.TUBE, 1));
        n.add(new Node(cx - 6, cz - 6, 4, 2.6, 5, Kind.TUBE, 2));
        n.add(new Node(cx - 4, cz - 32, 9, 11, 10, Kind.HALL, 3));
        n.add(new Node(cx + 20, cz - 36, 9, 6.5, 6, Kind.SIDE, 4));
        n.add(new Node(cx - 12, cz - 57, 11, 7, 7, Kind.BACK, 4));
        return make("falls_cave", Theme.FALLS, cx + 8, cz + f + 9, n, false);
    }

    // ---- 地面の高さ(初めて使う時に測る)

    private static final class Ground {
        static final int[] Y = new int[EVERY.size()];

        static {
            for (int i = 0; i < EVERY.size(); i++) {
                Cave c = EVERY.get(i);
                Y[i] = c.theme() == Theme.FALLS ? EldaLandmarks.baseY(EldaLandmarks.GREAT_FALLS) : WorldShape.height(c.x(), c.z());
            }
        }
    }

    /** 入口の床の高さ。 */
    public static int ground(Cave c) {
        return Ground.Y[EVERY.indexOf(c)];
    }

    /** 節の床(ブロックの y)。 */
    public static int floorY(Cave c, Node n) {
        return ground(c) - n.drop();
    }

    /** 木を生やさない所(入口の岩山と縦穴の周り)。高さを測らない。 */
    public static boolean clearOfTrees(double x, double z) {
        for (Cave c : EVERY) {
            Node a = c.nodes().get(0), b = c.nodes().get(1);
            double r = (b.kind() == Kind.SHAFT ? SHAFT_R : MOUND_R) + 6;
            if (Math.hypot(x - b.x(), z - b.z()) <= r || Math.hypot(x - a.x(), z - a.z()) <= 6) return true;
        }
        return false;
    }

    // ---- 彫る

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(),
            BARRIER = Blocks.BARRIER.defaultBlockState(), GLASS = Blocks.GLASS.defaultBlockState(),
            LANTERN_HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), LANTERN = Blocks.LANTERN.defaultBlockState(),
            SOUL_HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), SOUL = Blocks.SOUL_LANTERN.defaultBlockState(),
            ALTAR = Blocks.POLISHED_DEEPSLATE.defaultBlockState(), PLATE = Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState(),
            ROOTS = Blocks.MANGROVE_ROOTS.defaultBlockState(), TORCH = Blocks.TORCH.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.WATER, Blocks.BARRIER, Blocks.GLASS, Blocks.LANTERN, Blocks.SOUL_LANTERN,
            Blocks.POLISHED_DEEPSLATE, Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE, Blocks.MANGROVE_ROOTS, Blocks.TORCH, Blocks.TUFF, Blocks.MOSS_BLOCK,
            Blocks.MYCELIUM, Blocks.MUSHROOM_STEM, Blocks.RED_MUSHROOM_BLOCK, Blocks.BROWN_MUSHROOM_BLOCK, Blocks.SHROOMLIGHT, Blocks.RED_MUSHROOM,
            Blocks.BROWN_MUSHROOM, Blocks.CLAY, Blocks.MOSS_CARPET, Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT,
            Blocks.SPORE_BLOSSOM, Blocks.AMETHYST_BLOCK, Blocks.CALCITE, Blocks.SMOOTH_BASALT, Blocks.AMETHYST_CLUSTER, Blocks.LARGE_AMETHYST_BUD,
            Blocks.MEDIUM_AMETHYST_BUD, Blocks.ROOTED_DIRT, Blocks.PACKED_MUD, Blocks.MUDDY_MANGROVE_ROOTS, Blocks.HANGING_ROOTS, Blocks.COARSE_DIRT,
            Blocks.PODZOL, Blocks.BONE_BLOCK, Blocks.DEAD_BUSH, Blocks.ANDESITE, Blocks.COBBLESTONE, Blocks.GRAVEL, Blocks.COBWEB, Blocks.WHITE_WOOL,
            Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.COAL_BLOCK, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_FENCE,
            Blocks.MOSSY_COBBLESTONE, Blocks.SEA_LANTERN, Blocks.DRIPSTONE_BLOCK, Blocks.POINTED_DRIPSTONE, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.PEARLESCENT_FROGLIGHT, Blocks.CANDLE,
            Blocks.GLOW_LICHEN, Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.FERN,
            // ノクト湿地
            Blocks.TUFF_BRICKS, Blocks.CHISELED_TUFF, Blocks.POLISHED_TUFF, Blocks.POLISHED_DIORITE, Blocks.STONE_BRICK_WALL, Blocks.DEEPSLATE_BRICKS,
            Blocks.DEEPSLATE_TILES, Blocks.CHISELED_DEEPSLATE, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE, Blocks.GOLD_ORE, Blocks.RAW_GOLD_BLOCK,
            Blocks.GOLD_BLOCK, Blocks.MUD, Blocks.SOUL_SOIL, Blocks.MUD_BRICKS, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.OCHRE_FROGLIGHT,
            Blocks.VERDANT_FROGLIGHT, Blocks.DARK_OAK_TRAPDOOR, Blocks.WHITE_CANDLE, Blocks.SMOOTH_STONE,
            // リーフェ(P4)
            Blocks.SMOOTH_STONE, Blocks.WHITE_CARPET, Blocks.QUARTZ_BLOCK, Blocks.SMOOTH_QUARTZ, Blocks.QUARTZ_PILLAR, Blocks.SMALL_AMETHYST_BUD, Blocks.BARREL,
            Blocks.HAY_BLOCK, Blocks.BRICKS, Blocks.MUD_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.SAND, Blocks.SMALL_DRIPLEAF, Blocks.HONEYCOMB_BLOCK, Blocks.HONEY_BLOCK,
            Blocks.TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.OCHRE_FROGLIGHT, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE,
            Blocks.CUT_SANDSTONE, Blocks.YELLOW_STAINED_GLASS, Blocks.GLOWSTONE, Blocks.DIORITE, Blocks.SKELETON_SKULL, Blocks.PRISMARINE, Blocks.PRISMARINE_BRICKS,
            Blocks.POLISHED_GRANITE, Blocks.COBBLESTONE_SLAB, Blocks.CHAIN,
            // カルム荒野
            Blocks.DIORITE, Blocks.SMOOTH_QUARTZ, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.QUARTZ_PILLAR, Blocks.WHITE_CARPET, Blocks.SAND,
            Blocks.CUT_SANDSTONE, Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.WHITE_STAINED_GLASS, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.RED_SANDSTONE,
            Blocks.RAW_GOLD_BLOCK, Blocks.SPRUCE_PLANKS, Blocks.TERRACOTTA, Blocks.RED_SAND, Blocks.SMOOTH_RED_SANDSTONE, Blocks.GOLD_BLOCK, Blocks.HAY_BLOCK,
            Blocks.RED_CARPET, Blocks.ORANGE_CARPET, Blocks.RED_WOOL, Blocks.MUD_BRICKS, Blocks.FLOWER_POT, Blocks.ORANGE_TERRACOTTA, Blocks.CHISELED_SANDSTONE,
            Blocks.BLACKSTONE, Blocks.BASALT, Blocks.SMOOTH_BASALT, Blocks.MAGMA_BLOCK, Blocks.GILDED_BLACKSTONE,
            // グラシエ山脈
            Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.ICE, Blocks.SNOW_BLOCK, Blocks.SNOW, Blocks.POLISHED_DIORITE, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE,
            Blocks.DEEPSLATE_IRON_ORE, Blocks.BARREL, Blocks.WHITE_CANDLE, Blocks.RED_WOOL, Blocks.CAMPFIRE, Blocks.CHISELED_QUARTZ_BLOCK, Blocks.GOLD_BLOCK);

    private static double r01(int x, int z, int k) {
        return Noise.rand01(x, z, SEED + k);
    }

    private static int idx(int y) {
        return y - WorldShape.MIN_Y;
    }

    private static boolean in(int y) {
        return y >= WorldShape.MIN_Y + 1 && y < WorldShape.MIN_Y + WorldShape.HEIGHT;
    }

    /** 列 (x, z) に洞窟を彫る。地面の一番上 h。入口の岩山・縦穴の口(木と草花を足さない)なら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        boolean surface = false;
        for (int i = 0; i < EVERY.size(); i++) {
            Cave c = EVERY.get(i);
            if (!c.covers(x, z)) continue;
            surface |= carve(c, Ground.Y[i], x, z, col, h);
        }
        return surface;
    }

    /** 部屋の縁のゆらぎ(0.85〜1.15)。 */
    private static double wobble(double x, double z, int k) {
        return 0.85 + 0.3 * Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 100 + k);
    }

    /** 通路の床の高さ(親の縁から子の縁まで、なめらかに)。t = 線分の上の割合。 */
    private static double tubeFloor(int g, Node p, Node c, double t, double len) {
        double rp = p.kind() == Kind.TUBE ? 0 : p.r(), rc = c.kind() == Kind.TUBE ? 0 : c.r();
        double span = Math.max(1, len - rp - rc), q = Math.max(0, Math.min(1, (t * len - rp) / span));
        int cd = c.kind() == Kind.SHAFT ? 1 : c.drop();     // 縦穴へは、段の始まり(深さ 1)へつなぐ
        return g - p.drop() + (p.drop() - cd) * q;
    }

    /** 点 (x, y, z) の形の距離(負 = 洞窟の中)。床は y = 床、空気は床 + 1 から。 */
    private static double dist(Cave c, int g, double x, double y, double z) {
        double best = 99;
        List<Node> ns = c.nodes();
        for (int i = 0; i < ns.size(); i++) {
            Node n = ns.get(i);
            // 部屋
            if (n.kind() == Kind.HALL || n.kind() == Kind.SIDE || n.kind() == Kind.BACK) {
                double d = Math.hypot(x - n.x(), z - n.z());
                if (d <= n.r() * 1.2 + 4) {
                    double rr = n.r() * wobble(x, z, i), fl = g - n.drop();
                    double hd = 3 + (n.h() - 3) * Math.sqrt(Math.max(0, 1 - (Math.min(d, rr) / rr) * (Math.min(d, rr) / rr)));
                    best = Math.min(best, box(d - rr, Math.max(fl + 0.5 - y, y - (fl + hd + 0.5))));
                }
            }
            // 通路(親から)
            if (n.parent() >= 0) {
                Node p = ns.get(n.parent());
                double dx = n.x() - p.x(), dz = n.z() - p.z(), len = Math.hypot(dx, dz);
                double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - p.x()) * dx + (z - p.z()) * dz) / (len * len)));
                double d = Math.hypot(x - (p.x() + dx * t), z - (p.z() + dz * t));
                if (d > TUBE_R + 4) continue;
                double fl = Math.round(tubeFloor(g, p, n, t, len)), hd = d < 1.3 ? 4 : 3;
                best = Math.min(best, box(d - TUBE_R, Math.max(fl + 0.5 - y, y - (fl + hd + 0.5))));
            }
        }
        return best;
    }

    private static double box(double ho, double vo) {
        if (ho <= 0 && vo <= 0) return Math.max(ho, vo);
        return Math.hypot(Math.max(ho, 0), Math.max(vo, 0));
    }

    /** 線分 (a → b) の中心線までの距離。 */
    private static double segDist(double x, double z, Node a, Node b) {
        double dx = b.x() - a.x(), dz = b.z() - a.z(), len2 = dx * dx + dz * dz;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - a.x()) * dx + (z - a.z()) * dz) / len2));
        return Math.hypot(x - (a.x() + dx * t), z - (a.z() + dz * t));
    }

    /** 通り道(節どうしを結ぶ線)からの距離。飾りの障害物はここから離す。 */
    public static double routeDist(Cave c, double x, double z) {
        double best = 99;
        for (Node n : c.nodes()) if (n.parent() >= 0) best = Math.min(best, segDist(x, z, c.nodes().get(n.parent()), n));
        return best;
    }

    /** 宝の台の真ん中。 */
    public static int[] altar(Cave c) {
        Node b = c.node(Kind.BACK);
        return new int[] {(int) Math.floor(b.x()), floorY(c, b), (int) Math.floor(b.z())};
    }

    /** 彫る。入口の岩山・縦穴の口なら true。 */
    private static boolean carve(Cave c, int g, int x, int z, BlockState[] col, int h) {
        double px = x + 0.5, pz = z + 0.5;
        Node mouth = c.nodes().get(1);
        boolean surface = false;
        int surf = h;
        // 入口の岩山
        if (c.mound()) {
            // 入口から 2 つ目の曲がりまでを覆う岩の尾根(通路が浅いうちは天井になる)
            Node a = c.nodes().get(0), b = c.nodes().get(2);
            double fx = mouth.x() - a.x(), fz = mouth.z() - a.z(), fl = Math.hypot(fx, fz);
            Node a3 = new Node(a.x() + fx / fl * MOUND_F, a.z() + fz / fl * MOUND_F, 0, 0, 0, Kind.TUBE, -1);
            double d = segDist(px, pz, a3, b), rr = MOUND_R * wobble(px, pz, 50);
            if (d < rr) {
                int mh = (int) Math.round((5 + 4 * Noise.fbm(px / 4.0, pz / 4.0, 2, SEED + 51)) * Math.sqrt(1 - (d / rr) * (d / rr)));
                Mat m = mat(c.theme());
                for (int y = h + 1; y <= h + mh; y++) col[idx(y)] = r01(x * 3 + y, z, 52) < 0.35 ? m.mound2 : m.mound;
                if (mh > 0 && r01(x, z, 53) < 0.5) col[idx(h + mh)] = c.theme().calm() ? m.mound : Blocks.MOSS_BLOCK.defaultBlockState();
                surface = mh > 0;
            }
        }
        surf = top(col, h);
        if (Math.hypot(px - c.nodes().get(0).x(), pz - c.nodes().get(0).z()) < 5) surface = true;
        // 縦穴(根の立坑)
        Node shaft = mouth.kind() == Kind.SHAFT ? mouth : null;
        double sd = shaft == null ? 99 : Math.hypot(px - shaft.x(), pz - shaft.z());
        if (shaft != null && sd < SHAFT_R + 6) surface = true;
        int lo = Math.max(WorldShape.MIN_Y + 2, g - 32), hi = Math.min(Math.max(surf, g + 6) + 1, WorldShape.MIN_Y + WorldShape.HEIGHT - 2);
        boolean[] air = new boolean[col.length];
        double[] dd = new double[col.length];
        boolean any = false, open = openTube(c, px, pz);
        int topAir = Integer.MIN_VALUE;
        Mat m = mat(c.theme());
        for (int y = lo; y <= hi; y++) {
            double d = dist(c, g, px, y, pz);
            if (shaft != null && sd < SHAFT_R) d = Math.min(d, y > g - SHAFT_DEPTH ? -1 : 1);
            dd[idx(y)] = d;
            if (d < 0) topAir = Math.max(topAir, y);
        }
        // 地面が低い所(谷)の上を通る時は、天井が抜けないよう岩を盛る(入口の通路と縦穴は開いたまま)
        boolean wet = false;
        for (int y = surf + 1; y <= surf + 3; y++) wet |= col[idx(y)].is(Blocks.WATER);
        if (topAir != Integer.MIN_VALUE && !open && (shaft == null || sd >= SHAFT_R) && topAir + 2 > surf && !wet) {
            int raise = topAir + 2;
            for (int y = surf + 1; y <= raise; y++) col[idx(y)] = r01(x * 3 + y, z, 52) < 0.35 ? m.mound2 : m.mound;
            col[idx(raise)] = c.theme().calm() ? m.mound : Blocks.MOSS_BLOCK.defaultBlockState();
            for (int y = raise + 1; y <= raise + 3; y++) if (!col[idx(y)].isAir()) col[idx(y)] = AIR;
            surf = raise;
            surface = true;
        }
        for (int y = lo; y <= hi; y++) {
            double d = dd[idx(y)];
            BlockState cur = col[idx(y)];
            if (d < 0) {
                if (y > surf - 2 && !open && (shaft == null || sd >= SHAFT_R)) continue;
                col[idx(y)] = AIR;
                air[idx(y)] = true;
                any = true;
            } else if (d < 3 && y <= surf && !cur.isAir() && !cur.is(Blocks.WATER) && !(c.theme().calm() && y > surf - 2)) {   // カルムは地表の砂に石の輪を出さない
                col[idx(y)] = d < 1 ? m.wall1(x, y, z) : d < 2 ? m.wall2(x, y, z) : m.wall3(x, y, z);
            }
        }
        if (shaft != null && sd < SHAFT_R + 3) shaftLedges(c, g, shaft, x, z, px, pz, sd, col, air, surf);
        // 滝裏の窓(滝の水の幕の裏はガラス)
        if (c.theme() == Theme.FALLS) {
            EldaLandmarks.Landmark l = EldaLandmarks.GREAT_FALLS;
            int u = x - l.x(), v = z - l.z();
            if (u >= EldaLandmarks.FALL_X0 && u <= EldaLandmarks.FALL_X1 && v == EldaLandmarks.FACE)
                for (int y = g; y <= g + 2; y++) col[idx(y)] = GLASS;
        }
        if (!any) return surface;
        decorate(c, g, x, z, px, pz, col, air);
        return surface;
    }

    /** 列の一番上の空気でないブロックの高さ。 */
    private static int top(BlockState[] col, int h) {
        for (int y = Math.min(h + 48, WorldShape.MIN_Y + WorldShape.HEIGHT - 1); y > h; y--) if (!col[idx(y)].isAir()) return y;
        return h;
    }

    /** 入口の外の通路(地表へ抜けてよい)。 */
    private static boolean openTube(Cave c, double px, double pz) {
        List<Node> n = c.nodes();
        if (segDist(px, pz, n.get(0), n.get(1)) <= TUBE_R + 1) return true;
        return n.get(1).kind() == Kind.TUBE && n.get(2).kind() == Kind.TUBE && segDist(px, pz, n.get(1), n.get(2)) <= TUBE_R + 1;
    }

    // ---- 根の立坑の段

    /** 段の角度(入口の側から時計回り、0〜)。 */
    private static double shaftAngle(Cave c, Node s, double px, double pz) {
        Node a = c.nodes().get(0);
        double a0 = Math.atan2(a.z() - s.z(), a.x() - s.x()), ap = Math.atan2(pz - s.z(), px - s.x());
        double phi = ap - a0;
        while (phi < 0) phi += Math.PI * 2;
        return phi;
    }

    /** 角度 phi の k 周目の段の深さ(入口の床から)。 */
    public static double shaftDrop(double phi, int k) {
        return 1 + SHAFT_TURN * (phi / (Math.PI * 2) + k);
    }

    private static void shaftLedges(Cave c, int g, Node s, int x, int z, double px, double pz, double sd, BlockState[] col, boolean[] air, int h) {
        Mat m = mat(Theme.ROOTS);
        if (sd >= SHAFT_R) {
            // 壁(縦穴の外の 3 ブロック): 地表まで根の土
            for (int y = g - SHAFT_DEPTH; y <= h; y++) if (!air[idx(y)] && !col[idx(y)].isAir()) col[idx(y)] = sd < SHAFT_R + 1.5 ? m.wall1(x, y, z) : m.wall2(x, y, z);
            return;
        }
        int bottom = g - SHAFT_DEPTH;
        col[idx(bottom)] = m.floor(x, z);
        if (sd < SHAFT_IN) {
            if (r01(x, z, 61) < 0.15) col[idx(bottom + 1)] = Blocks.MOSS_CARPET.defaultBlockState();
            return;
        }
        double phi = shaftAngle(c, s, px, pz);
        // 入口の通路の幅の分は、始まりより手前も段にする。その手前に根の柵
        if (phi > Math.PI * 2 - 0.35) phi -= Math.PI * 2;
        else if (phi > Math.PI * 2 - 0.6) {
            col[idx(g + 1)] = ROOTS;
            col[idx(g + 2)] = BARRIER;
        }
        for (int k = 0; k < 3; k++) {
            double d = Math.max(0, shaftDrop(phi, k));
            if (d >= SHAFT_DEPTH) break;
            int y = g - (int) Math.round(d);
            col[idx(y)] = r01(x * 5 + k, z, 62) < 0.5 ? Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState() : Blocks.ROOTED_DIRT.defaultBlockState();
            air[idx(y)] = false;
            // 内側の手すり(根)と見えない壁
            if (sd < SHAFT_IN + 0.8) {
                col[idx(y + 1)] = ROOTS;
                col[idx(y + 2)] = BARRIER;
            } else if (sd > SHAFT_R - 1.2 && r01(x, z * 3 + k, 63) < 0.1) col[idx(y + 1)] = SOUL;
        }
        // 吊り根
        if (r01(x, z, 64) < 0.08) {
            for (int y = h; y > bottom + 3; y--) {
                if (col[idx(y)].isAir() && !col[idx(y + 1)].isAir() && !col[idx(y + 1)].is(Blocks.BARRIER)) {
                    col[idx(y)] = Blocks.HANGING_ROOTS.defaultBlockState();
                    break;
                }
            }
        }
    }

    // ---- 材と飾り

    /** 主題の石。wall1 = 中に面する所、wall2・wall3 = その外。 */
    private record Mat(BlockState a, BlockState b, BlockState c, BlockState floor1, BlockState floor2, BlockState mound, BlockState mound2) {
        BlockState wall1(int x, int y, int z) {
            return r01(x * 7 + y, z, 71) < 0.6 ? a : b;
        }

        BlockState wall2(int x, int y, int z) {
            return r01(x * 7 + y, z, 72) < 0.5 ? b : c;
        }

        BlockState wall3(int x, int y, int z) {
            return c;
        }

        BlockState floor(int x, int z) {
            return r01(x, z, 73) < 0.65 ? floor1 : floor2;
        }
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static Mat mat(Theme t) {
        return switch (t) {
            case SHROOM -> new Mat(s(Blocks.TUFF), s(Blocks.MOSS_BLOCK), STONE, s(Blocks.MYCELIUM), s(Blocks.MOSS_BLOCK), s(Blocks.TUFF), s(Blocks.MOSSY_COBBLESTONE));
            case LAKE -> new Mat(s(Blocks.MOSS_BLOCK), STONE, STONE, s(Blocks.MOSS_BLOCK), s(Blocks.CLAY), s(Blocks.MOSSY_COBBLESTONE), STONE);
            case GEODE -> new Mat(s(Blocks.AMETHYST_BLOCK), s(Blocks.CALCITE), s(Blocks.SMOOTH_BASALT), s(Blocks.AMETHYST_BLOCK), s(Blocks.CALCITE), s(Blocks.SMOOTH_BASALT), s(Blocks.CALCITE));
            case ROOTS -> new Mat(s(Blocks.ROOTED_DIRT), s(Blocks.PACKED_MUD), s(Blocks.MUDDY_MANGROVE_ROOTS), s(Blocks.ROOTED_DIRT), s(Blocks.MOSS_BLOCK), s(Blocks.ROOTED_DIRT), s(Blocks.PACKED_MUD));
            case DEN -> new Mat(s(Blocks.COARSE_DIRT), s(Blocks.PACKED_MUD), STONE, s(Blocks.COARSE_DIRT), s(Blocks.PODZOL), s(Blocks.ANDESITE), s(Blocks.MOSSY_COBBLESTONE));
            case WEB -> new Mat(s(Blocks.ANDESITE), STONE, s(Blocks.COBBLESTONE), s(Blocks.GRAVEL), s(Blocks.COBBLESTONE), s(Blocks.ANDESITE), s(Blocks.COBBLESTONE));
            case MINE -> new Mat(STONE, s(Blocks.COAL_ORE), s(Blocks.DEEPSLATE_COAL_ORE), s(Blocks.GRAVEL), s(Blocks.COBBLED_DEEPSLATE), STONE, s(Blocks.COBBLESTONE));
            case FALLS -> new Mat(s(Blocks.MOSSY_COBBLESTONE), STONE, s(Blocks.ANDESITE), s(Blocks.GRAVEL), s(Blocks.MOSSY_COBBLESTONE), STONE, s(Blocks.ANDESITE));
            case DRIP -> new Mat(s(Blocks.DRIPSTONE_BLOCK), STONE, STONE, s(Blocks.DRIPSTONE_BLOCK), s(Blocks.GRAVEL), s(Blocks.DRIPSTONE_BLOCK), STONE);
            case SPIRIT -> new Mat(s(Blocks.STONE_BRICKS), s(Blocks.MOSSY_STONE_BRICKS), STONE, s(Blocks.POLISHED_ANDESITE), s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.STONE_BRICKS));
            // ノクト湿地
            case CATACOMB -> new Mat(s(Blocks.TUFF_BRICKS), s(Blocks.CHISELED_TUFF), s(Blocks.TUFF), s(Blocks.POLISHED_TUFF), s(Blocks.TUFF_BRICKS), s(Blocks.TUFF), s(Blocks.MOSSY_COBBLESTONE));
            case SUNKEN_CHAPEL -> new Mat(s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.CRACKED_STONE_BRICKS), STONE, s(Blocks.POLISHED_DIORITE), s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.MOSSY_COBBLESTONE), s(Blocks.MOSSY_STONE_BRICKS));
            case COFFIN_VAULT -> new Mat(s(Blocks.DEEPSLATE_BRICKS), s(Blocks.POLISHED_DEEPSLATE), s(Blocks.DEEPSLATE), s(Blocks.DEEPSLATE_TILES), s(Blocks.POLISHED_DEEPSLATE), s(Blocks.COBBLED_DEEPSLATE), s(Blocks.DEEPSLATE_BRICKS));
            case OSSUARY -> new Mat(s(Blocks.BONE_BLOCK), s(Blocks.CALCITE), s(Blocks.TUFF), s(Blocks.CALCITE), s(Blocks.POLISHED_TUFF), s(Blocks.TUFF), s(Blocks.CALCITE));
            case COIN_POOL -> new Mat(STONE, s(Blocks.GOLD_ORE), s(Blocks.ANDESITE), s(Blocks.SMOOTH_STONE), s(Blocks.GRAVEL), s(Blocks.MOSSY_COBBLESTONE), STONE);
            case SLUDGE -> new Mat(s(Blocks.MUD), s(Blocks.PACKED_MUD), STONE, s(Blocks.PACKED_MUD), s(Blocks.SOUL_SOIL), s(Blocks.PACKED_MUD), s(Blocks.MUD));
            case PEAT_PIT -> new Mat(s(Blocks.PACKED_MUD), s(Blocks.COARSE_DIRT), STONE, s(Blocks.COARSE_DIRT), s(Blocks.PODZOL), s(Blocks.PACKED_MUD), s(Blocks.MUD_BRICKS));
            case FLOODED_MINE -> new Mat(STONE, s(Blocks.COPPER_ORE), s(Blocks.DEEPSLATE_COPPER_ORE), s(Blocks.GRAVEL), s(Blocks.CLAY), STONE, s(Blocks.MOSSY_COBBLESTONE));
            case MUD_ROOTS -> new Mat(s(Blocks.MUDDY_MANGROVE_ROOTS), s(Blocks.MUD), s(Blocks.PACKED_MUD), s(Blocks.PACKED_MUD), s(Blocks.MOSS_BLOCK), s(Blocks.PACKED_MUD), s(Blocks.MUDDY_MANGROVE_ROOTS));
            case FIREFLY -> new Mat(s(Blocks.MOSS_BLOCK), STONE, s(Blocks.TUFF), s(Blocks.MOSS_BLOCK), s(Blocks.CLAY), s(Blocks.MOSSY_COBBLESTONE), s(Blocks.TUFF));
            // リーフェ(P4)
            case WIND -> new Mat(s(Blocks.SMOOTH_STONE), s(Blocks.TUFF), s(Blocks.CALCITE), s(Blocks.GRAVEL), s(Blocks.SMOOTH_STONE), s(Blocks.TUFF), s(Blocks.ANDESITE));
            case QUARTZ -> new Mat(s(Blocks.QUARTZ_BLOCK), s(Blocks.CALCITE), STONE, s(Blocks.SMOOTH_QUARTZ), s(Blocks.CALCITE), s(Blocks.CALCITE), STONE);
            case WARREN -> new Mat(s(Blocks.COARSE_DIRT), s(Blocks.PACKED_MUD), STONE, s(Blocks.COARSE_DIRT), s(Blocks.PACKED_MUD), s(Blocks.ANDESITE), s(Blocks.COBBLESTONE));
            case CELLAR -> new Mat(s(Blocks.BRICKS), s(Blocks.MUD_BRICKS), STONE, s(Blocks.PACKED_MUD), s(Blocks.SPRUCE_PLANKS), s(Blocks.COBBLESTONE), s(Blocks.MOSSY_COBBLESTONE));
            case SPRING -> new Mat(s(Blocks.MOSSY_COBBLESTONE), s(Blocks.CLAY), STONE, s(Blocks.SAND), s(Blocks.MOSS_BLOCK), s(Blocks.MOSSY_COBBLESTONE), STONE);
            case HIVE -> new Mat(s(Blocks.HONEYCOMB_BLOCK), s(Blocks.TERRACOTTA), STONE, s(Blocks.YELLOW_TERRACOTTA), s(Blocks.HONEYCOMB_BLOCK), s(Blocks.TERRACOTTA), s(Blocks.GRASS_BLOCK));
            case SUN -> new Mat(s(Blocks.SMOOTH_SANDSTONE), s(Blocks.SANDSTONE), STONE, s(Blocks.SAND), s(Blocks.SMOOTH_SANDSTONE), s(Blocks.SANDSTONE), s(Blocks.CUT_SANDSTONE));
            case FOSSIL -> new Mat(s(Blocks.DIORITE), s(Blocks.CALCITE), STONE, s(Blocks.GRAVEL), s(Blocks.DIORITE), s(Blocks.DIORITE), s(Blocks.ANDESITE));
            case SEA -> new Mat(s(Blocks.PRISMARINE), s(Blocks.SANDSTONE), STONE, s(Blocks.SAND), s(Blocks.GRAVEL), s(Blocks.SANDSTONE), s(Blocks.STONE));
            case QUARRY -> new Mat(s(Blocks.STONE_BRICKS), s(Blocks.POLISHED_GRANITE), STONE, s(Blocks.GRAVEL), s(Blocks.STONE_BRICKS), STONE, s(Blocks.COBBLESTONE));
            // カルム荒野
            case SALT -> new Mat(s(Blocks.CALCITE), s(Blocks.DIORITE), STONE, s(Blocks.CALCITE), s(Blocks.SMOOTH_QUARTZ), s(Blocks.SANDSTONE), s(Blocks.SMOOTH_SANDSTONE));
            case GLASS -> new Mat(s(Blocks.SMOOTH_SANDSTONE), s(Blocks.SANDSTONE), STONE, s(Blocks.SAND), s(Blocks.SANDSTONE), s(Blocks.SANDSTONE), s(Blocks.CUT_SANDSTONE));
            case GOLD_MINE -> new Mat(STONE, s(Blocks.GOLD_ORE), s(Blocks.DEEPSLATE_GOLD_ORE), s(Blocks.GRAVEL), s(Blocks.COARSE_DIRT), s(Blocks.RED_SANDSTONE), s(Blocks.SANDSTONE));
            case HIDEOUT -> new Mat(s(Blocks.RED_SANDSTONE), s(Blocks.TERRACOTTA), STONE, s(Blocks.PACKED_MUD), s(Blocks.RED_SAND), s(Blocks.RED_SANDSTONE), s(Blocks.SMOOTH_RED_SANDSTONE));
            case QANAT -> new Mat(s(Blocks.MUD_BRICKS), s(Blocks.PACKED_MUD), STONE, s(Blocks.MUD_BRICKS), s(Blocks.PACKED_MUD), s(Blocks.SANDSTONE), s(Blocks.SMOOTH_SANDSTONE));
            case NEST -> new Mat(s(Blocks.SMOOTH_RED_SANDSTONE), s(Blocks.ORANGE_TERRACOTTA), s(Blocks.RED_SANDSTONE), s(Blocks.RED_SAND), s(Blocks.COARSE_DIRT), s(Blocks.RED_SANDSTONE), s(Blocks.ORANGE_TERRACOTTA));
            case TOMB -> new Mat(s(Blocks.CUT_SANDSTONE), s(Blocks.CHISELED_SANDSTONE), s(Blocks.SANDSTONE), s(Blocks.SMOOTH_SANDSTONE), s(Blocks.CUT_SANDSTONE), s(Blocks.SANDSTONE), s(Blocks.CUT_SANDSTONE));
            case BONES -> new Mat(s(Blocks.DIORITE), STONE, s(Blocks.ANDESITE), s(Blocks.GRAVEL), s(Blocks.COARSE_DIRT), s(Blocks.SANDSTONE), s(Blocks.SMOOTH_SANDSTONE));
            case MAGMA -> new Mat(s(Blocks.BLACKSTONE), s(Blocks.BASALT), s(Blocks.SMOOTH_BASALT), s(Blocks.BLACKSTONE), s(Blocks.SMOOTH_BASALT), s(Blocks.RED_SANDSTONE), s(Blocks.SMOOTH_RED_SANDSTONE));
            case EMBER -> new Mat(s(Blocks.SMOOTH_SANDSTONE), s(Blocks.GILDED_BLACKSTONE), s(Blocks.SANDSTONE), s(Blocks.CUT_SANDSTONE), s(Blocks.SMOOTH_SANDSTONE), s(Blocks.SANDSTONE), s(Blocks.CHISELED_SANDSTONE));
            // グラシエ山脈
            case ICICLE -> new Mat(s(Blocks.PACKED_ICE), s(Blocks.BLUE_ICE), STONE, s(Blocks.PACKED_ICE), s(Blocks.SNOW_BLOCK), STONE, s(Blocks.PACKED_ICE));
            case FROZEN_LAKE -> new Mat(STONE, s(Blocks.PACKED_ICE), s(Blocks.ANDESITE), s(Blocks.GRAVEL), s(Blocks.SNOW_BLOCK), STONE, s(Blocks.PACKED_ICE));
            case MERC_HIDEOUT -> new Mat(STONE, s(Blocks.ANDESITE), s(Blocks.COBBLESTONE), s(Blocks.COARSE_DIRT), s(Blocks.SPRUCE_PLANKS), STONE, s(Blocks.COBBLESTONE));
            case HOT_SPRING -> new Mat(s(Blocks.CALCITE), STONE, s(Blocks.TUFF), s(Blocks.CALCITE), s(Blocks.SMOOTH_BASALT), STONE, s(Blocks.CALCITE));
            case FROST_GEODE -> new Mat(s(Blocks.BLUE_ICE), s(Blocks.CALCITE), s(Blocks.SMOOTH_BASALT), s(Blocks.CALCITE), s(Blocks.PACKED_ICE), s(Blocks.SMOOTH_BASALT), s(Blocks.BLUE_ICE));
            case LEOPARD_DEN -> new Mat(STONE, s(Blocks.PACKED_ICE), s(Blocks.ANDESITE), s(Blocks.SNOW_BLOCK), s(Blocks.GRAVEL), STONE, s(Blocks.SNOW_BLOCK));
            case ICE_TOMB -> new Mat(s(Blocks.STONE_BRICKS), s(Blocks.PACKED_ICE), s(Blocks.CRACKED_STONE_BRICKS), s(Blocks.POLISHED_ANDESITE), s(Blocks.PACKED_ICE), s(Blocks.STONE_BRICKS), s(Blocks.PACKED_ICE));
            case FROZEN_MINE -> new Mat(STONE, s(Blocks.DEEPSLATE_IRON_ORE), s(Blocks.PACKED_ICE), s(Blocks.GRAVEL), s(Blocks.SPRUCE_PLANKS), STONE, s(Blocks.COBBLESTONE));
            case SEAL_SHRINE -> new Mat(s(Blocks.CALCITE), s(Blocks.STONE_BRICKS), s(Blocks.PACKED_ICE), s(Blocks.POLISHED_DIORITE), s(Blocks.CALCITE), s(Blocks.STONE_BRICKS), s(Blocks.CALCITE));
            case CREVASSE -> new Mat(s(Blocks.BLUE_ICE), s(Blocks.PACKED_ICE), STONE, s(Blocks.PACKED_ICE), s(Blocks.SNOW_BLOCK), s(Blocks.PACKED_ICE), s(Blocks.BLUE_ICE));
        };
    }

    /** 部屋の中の列か(部屋の番号、無ければ -1)。 */
    private static int roomAt(Cave c, double px, double pz) {
        for (int i = 0; i < c.nodes().size(); i++) {
            Node n = c.nodes().get(i);
            if ((n.kind() == Kind.HALL || n.kind() == Kind.SIDE || n.kind() == Kind.BACK) && Math.hypot(px - n.x(), pz - n.z()) < n.r() * 0.82) return i;
        }
        return -1;
    }

    /** 池(湖)の中心と半径(無ければ null)。大部屋の、通り道の無い側。 */
    @Nullable
    public static double[] pool(Cave c) {
        double r = switch (c.theme()) {
            case LAKE, SPRING, FROZEN_LAKE -> 5.0;
            case FALLS, DRIP, SEA, SUNKEN_CHAPEL, FLOODED_MINE -> 3.0;
            case QANAT -> 3.5;
            case HOT_SPRING, COIN_POOL, SLUDGE -> 4.0;
            default -> 0;
        };
        if (r == 0) return null;
        Node hall = c.node(Kind.HALL);
        // 大部屋から出る線の向きの一番広い隙間の真ん中
        List<Double> angs = new ArrayList<>();
        for (Node n : c.nodes()) {
            if (n.parent() >= 0 && c.nodes().get(n.parent()) == hall) angs.add(Math.atan2(n.z() - hall.z(), n.x() - hall.x()));
            if (n == hall) angs.add(Math.atan2(c.nodes().get(n.parent()).z() - hall.z(), c.nodes().get(n.parent()).x() - hall.x()));
        }
        angs.sort(Double::compare);
        double bestGap = -1, mid = 0;
        for (int i = 0; i < angs.size(); i++) {
            double a = angs.get(i), b = i + 1 < angs.size() ? angs.get(i + 1) : angs.get(0) + Math.PI * 2;
            if (b - a > bestGap) {
                bestGap = b - a;
                mid = (a + b) / 2;
            }
        }
        double off = hall.r() * 0.55;
        return new double[] {hall.x() + Math.cos(mid) * off, hall.z() + Math.sin(mid) * off, r};
    }

    private static void decorate(Cave c, int g, int x, int z, double px, double pz, BlockState[] col, boolean[] air) {
        Mat m = mat(c.theme());
        int room = roomAt(c, px, pz);
        double route = routeDist(c, px, pz);
        int[] alt = altar(c);
        int adx = x - alt[0], adz = z - alt[2];
        boolean nearAltar = Math.abs(adx) <= 3 && Math.abs(adz) <= 3;
        double[] pool = pool(c);
        boolean inPool = pool != null && Math.hypot(px - pool[0], pz - pool[1]) < pool[2] * wobble(px, pz, 80);
        for (int y = WorldShape.MIN_Y + 2; y < WorldShape.MIN_Y + WorldShape.HEIGHT - 2; y++) {
            int i = idx(y);
            if (!air[i] || !col[i].isAir()) continue;
            // 床
            if (!air[i - 1] && !col[i - 1].isAir()) {
                int fy = y - 1;
                col[idx(fy)] = m.floor(x, z);
                if (inPool && room >= 0) {
                    for (int k = 0; k < 3; k++) col[idx(fy - k)] = WATER;
                    col[idx(fy - 3)] = c.theme() == Theme.COIN_POOL ? s(Blocks.RAW_GOLD_BLOCK) : Blocks.CLAY.defaultBlockState();   // 硬貨の溜め池の底は金
                    if (c.theme() == Theme.FROZEN_LAKE) col[idx(fy)] = s(Blocks.ICE);       // 凍った地底湖: 水面は氷(歩ける)
                    continue;
                }
                floorDecor(c, x, y, z, col, room, route, nearAltar);
            }
            // 天井
            if (i + 1 < col.length && !air[i + 1] && !col[i + 1].isAir() && !col[i + 1].is(Blocks.BARRIER) && col[i].isAir()) ceilingDecor(c, x, y, z, col, room, route);
        }
        // 奥の台(3×3 の台、四隅に灯り。洞窟の宝は廃止したので金の感圧板は置かない。依頼者の指示 2026-11-15)
        if (Math.abs(adx) <= 2 && Math.abs(adz) <= 2) {
            int fy = alt[1];
            for (int y = fy + 1; y <= fy + 4; y++) col[idx(y)] = AIR;
            if (Math.abs(adx) <= 1 && Math.abs(adz) <= 1) {
                col[idx(fy + 1)] = c.theme() == Theme.SPIRIT ? s(Blocks.CHISELED_STONE_BRICKS) : ALTAR;
            } else if (Math.abs(adx) == 2 && Math.abs(adz) == 2) {
                col[idx(fy + 1)] = c.theme().soul() ? SOUL : LANTERN;
            }
        }
    }

    private static void floorDecor(Cave c, int x, int y, int z, BlockState[] col, int room, double route, boolean nearAltar) {
        double r = r01(x, z * 31 + y, 81);
        boolean free = route > 3.2 && !nearAltar && room >= 0;
        int i = idx(y);
        switch (c.theme()) {
            case SHROOM -> {
                if (free && r < 0.035) bigShroom(col, y, x, z);
                else if (r < 0.12) col[i] = r < 0.08 ? s(Blocks.RED_MUSHROOM) : s(Blocks.BROWN_MUSHROOM);
            }
            case LAKE -> {
                if (free && r < 0.05) col[i] = r < 0.025 ? s(Blocks.AZALEA) : s(Blocks.FLOWERING_AZALEA);
                else if (r < 0.35) col[i] = s(Blocks.MOSS_CARPET);
            }
            case GEODE -> {
                if (free && r < 0.12) col[i] = cluster(r < 0.06 ? Blocks.AMETHYST_CLUSTER : Blocks.LARGE_AMETHYST_BUD, Direction.UP);
            }
            case ROOTS -> {
                if (r < 0.2) col[i] = s(Blocks.MOSS_CARPET);
                else if (free && r < 0.23) col[i] = SOUL;
            }
            case DEN -> {
                if (free && r < 0.04) {
                    col[i] = s(Blocks.BONE_BLOCK);
                    if (r < 0.015) col[i + 1] = s(Blocks.BONE_BLOCK);
                } else if (free && r < 0.06) col[i] = s(Blocks.DEAD_BUSH);
                else if (route > 2.2 && r < 0.075 && Math.floorMod(x + z, 5) == 0) col[i] = TORCH;
            }
            case WEB -> {
                if (free && r < 0.06) col[i] = s(Blocks.WHITE_WOOL);
                else if (free && r < 0.16) col[i] = s(Blocks.COBWEB);
                else if (r < 0.2) col[i] = lichen(Direction.DOWN);
            }
            case MINE -> {
                if (free && r < 0.05) col[i] = s(Blocks.COAL_BLOCK);
            }
            case FALLS -> {
                if (r < 0.15) col[i] = lichen(Direction.DOWN);
                else if (free && r < 0.18) col[i] = s(Blocks.MOSSY_COBBLESTONE);
            }
            case DRIP -> {
                if (free && r < 0.07) stalagmite(col, y, 1 + (int) (r01(x, z, 82) * 3));
                else if (r < 0.14) col[i] = lichen(Direction.DOWN);
            }
            case SPIRIT -> {
                if (free && r < 0.05) col[i] = s(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 1 + (int) (r01(x, z, 83) * 4)).setValue(CandleBlock.LIT, true);
                else if (r < 0.15) col[i] = s(Blocks.MOSS_CARPET);
            }
            // ノクト湿地
            case CATACOMB -> {
                // 石の棺(彫りの凝灰岩の上に灯した白い蝋燭)と骨
                if (free && r < 0.035 && col[i + 1].isAir()) {
                    col[i] = s(Blocks.CHISELED_TUFF);
                    col[i + 1] = candle(Blocks.WHITE_CANDLE, x, z);
                } else if (free && r < 0.06) col[i] = s(Blocks.BONE_BLOCK);
                else if (free && r < 0.09) col[i] = candle(Blocks.CANDLE, x, z);
            }
            case SUNKEN_CHAPEL -> {
                // 崩れた柱(石レンガの塀)と、灯した蝋燭
                if (free && r < 0.04) for (int k = 0; k < 2 + (int) (r01(x, z, 84) * 3) && col[i + k].isAir(); k++) col[i + k] = s(Blocks.STONE_BRICK_WALL);
                else if (free && r < 0.07) col[i] = candle(Blocks.WHITE_CANDLE, x, z);
                else if (r < 0.2) col[i] = s(Blocks.MOSS_CARPET);
            }
            case COFFIN_VAULT -> {
                // 棺(黒い板の上に閉じた落とし戸)と蝋燭
                if (free && r < 0.05 && col[i + 1].isAir()) {
                    col[i] = s(Blocks.DARK_OAK_PLANKS);
                    col[i + 1] = s(Blocks.DARK_OAK_TRAPDOOR);
                } else if (free && r < 0.08) col[i] = candle(Blocks.CANDLE, x, z);
            }
            case OSSUARY -> {
                // 骨を積んだ柱と、名を描く白い蝋燭
                if (free && r < 0.06) for (int k = 0; k < 1 + (int) (r01(x, z, 84) * 3) && col[i + k].isAir(); k++) col[i + k] = s(Blocks.BONE_BLOCK);
                else if (free && r < 0.1) col[i] = candle(Blocks.WHITE_CANDLE, x, z);
            }
            case COIN_POOL -> {
                // 沈んだ渡し賃(金の塊)と蝋燭
                if (free && r < 0.04) col[i] = s(Blocks.RAW_GOLD_BLOCK);
                else if (free && r < 0.06) col[i] = s(Blocks.GOLD_BLOCK);
                else if (free && r < 0.09) col[i] = candle(Blocks.CANDLE, x, z);
            }
            case SLUDGE -> {
                // 黒い澱(魂の砂)と枯れ草
                if (free && r < 0.1) col[i - 1] = s(Blocks.SOUL_SOIL);
                else if (free && r < 0.13) col[i] = s(Blocks.DEAD_BUSH);
                else if (r < 0.16) col[i] = s(Blocks.BROWN_MUSHROOM);
            }
            case PEAT_PIT -> {
                // 切り出した泥炭の積み(泥のレンガ)
                if (free && r < 0.06) for (int k = 0; k < 1 + (int) (r01(x, z, 84) * 2) && col[i + k].isAir(); k++) col[i + k] = s(Blocks.MUD_BRICKS);
                else if (free && r < 0.08) col[i] = s(Blocks.PACKED_MUD);
            }
            case FLOODED_MINE -> {
                if (r < 0.2) col[i] = s(Blocks.MOSS_CARPET);
                else if (free && r < 0.23) col[i] = s(Blocks.GRAVEL);
            }
            case MUD_ROOTS -> {
                // 床から生える根の柱
                if (free && r < 0.06) for (int k = 0; k < 2 + (int) (r01(x, z, 84) * 3) && col[i + k].isAir(); k++) col[i + k] = ROOTS;
                else if (r < 0.3) col[i] = s(Blocks.MOSS_CARPET);
            }
            case FIREFLY -> {
                // 蛍(光る蛙の灯の石)
                if (free && r < 0.03) col[i] = s(r01(x, z, 85) < 0.5 ? Blocks.OCHRE_FROGLIGHT : Blocks.VERDANT_FROGLIGHT);
                else if (r < 0.35) col[i] = s(Blocks.MOSS_CARPET);
            }
            // リーフェ(P4)
            case WIND -> {
                // 風に削られた低い岩の稜線と、風穴から漏れた風の結晶(淡い光)
                if (free && r < 0.05) stalagmite(col, y, 1 + (int) (r01(x, z, 84) * 2));
                else if (free && r < 0.07) col[i] = s(Blocks.CALCITE);
                else if (r < 0.1) col[i] = s(Blocks.WHITE_CARPET);
            }
            case QUARTZ -> {
                if (free && r < 0.06) {
                    for (int k = 0; k < 1 + (int) (r01(x, z, 85) * 3) && col[i + k].isAir(); k++) col[i + k] = s(Blocks.QUARTZ_PILLAR);
                } else if (free && r < 0.12) col[i] = cluster(r < 0.09 ? Blocks.SMALL_AMETHYST_BUD : Blocks.MEDIUM_AMETHYST_BUD, Direction.UP);
            }
            case WARREN -> {
                if (free && r < 0.04) col[i] = s(Blocks.BARREL);
                else if (free && r < 0.06) col[i] = s(Blocks.HAY_BLOCK);
                else if (free && r < 0.075) col[i] = s(Blocks.BONE_BLOCK);
                else if (route > 2.2 && r < 0.09 && Math.floorMod(x + z, 5) == 0) col[i] = LANTERN;
            }
            case CELLAR -> {
                if (free && r < 0.08) {
                    col[i] = s(Blocks.BARREL);
                    if (r < 0.03 && col[i + 1].isAir()) col[i + 1] = s(Blocks.BARREL);
                } else if (free && r < 0.12) col[i] = s(Blocks.HAY_BLOCK);
                else if (free && r < 0.13) col[i] = s(Blocks.COBWEB);
            }
            case SPRING -> {
                if (r < 0.25) col[i] = s(Blocks.MOSS_CARPET);
                else if (free && r < 0.28) col[i] = s(Blocks.SMALL_DRIPLEAF);
            }
            case HIVE -> {
                if (free && r < 0.05) col[i] = s(Blocks.HONEY_BLOCK);
                else if (free && r < 0.09) col[i] = s(Blocks.HONEYCOMB_BLOCK);
                else if (r < 0.15) col[i] = r < 0.13 ? s(Blocks.DANDELION) : s(Blocks.CORNFLOWER);
            }
            case SUN -> {
                if (free && r < 0.05) {
                    col[i] = s(Blocks.YELLOW_STAINED_GLASS);
                    if (r < 0.025 && col[i + 1].isAir()) col[i + 1] = s(Blocks.YELLOW_STAINED_GLASS);
                } else if (free && r < 0.065) col[i] = s(Blocks.GLOWSTONE);
                else if (r < 0.1) col[i] = s(Blocks.DEAD_BUSH);
            }
            case FOSSIL -> {
                // 化石の肋骨(骨のブロックが弧に並ぶ)と頭骨
                if (free && Math.floorMod(x * 3 + z, 11) == 0 && r < 0.5) {
                    for (int k = 0; k < 3 && col[i + k].isAir(); k++) col[i + k] = s(Blocks.BONE_BLOCK);
                } else if (free && r < 0.02) col[i] = s(Blocks.SKELETON_SKULL);
            }
            case SEA -> {
                if (free && r < 0.04) col[i] = s(Blocks.PRISMARINE_BRICKS);
                else if (r < 0.1) col[i] = s(Blocks.SEA_PICKLE).setValue(net.minecraft.world.level.block.SeaPickleBlock.WATERLOGGED, false).setValue(net.minecraft.world.level.block.SeaPickleBlock.PICKLES, 1 + (int) (r * 30) % 4);
            }
            case QUARRY -> {
                if (free && r < 0.05) col[i] = s(Blocks.STONE_BRICKS);
                else if (free && r < 0.07) col[i] = s(Blocks.CHISELED_STONE_BRICKS);
                else if (r < 0.1) col[i] = s(Blocks.COBBLESTONE_SLAB);
            }
            // カルム荒野
            case SALT -> {
                // 塩の結晶の柱(白い石英の柱が床から生える)
                if (free && r < 0.07) for (int k = 0; k < 1 + (int) (r01(x, z, 84) * 3) && col[i + k].isAir(); k++) col[i + k] = s(Blocks.QUARTZ_PILLAR);
                else if (r < 0.2) col[i] = s(Blocks.WHITE_CARPET);
            }
            case GLASS -> {
                // 雷で溶けた砂のガラス(水色と白のガラスの欠片)
                if (free && r < 0.08) for (int k = 0; k < 1 + (int) (r01(x, z, 84) * 2) && col[i + k].isAir(); k++)
                    col[i + k] = s(r01(x + k, z, 85) < 0.5 ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.WHITE_STAINED_GLASS);
                else if (free && r < 0.1) col[i] = s(Blocks.DEAD_BUSH);
            }
            case GOLD_MINE -> {
                if (free && r < 0.04) col[i] = s(Blocks.RAW_GOLD_BLOCK);
                else if (free && r < 0.06) col[i] = s(Blocks.GRAVEL);
            }
            case HIDEOUT -> {
                // 盗賊の隠し荷: 敷物・干し草・盗んだ金
                if (free && r < 0.03) col[i] = s(Blocks.GOLD_BLOCK);
                else if (free && r < 0.08) col[i] = s(Blocks.HAY_BLOCK);
                else if (r < 0.35 && room >= 0) col[i] = s(r01(x, z, 86) < 0.5 ? Blocks.RED_CARPET : Blocks.ORANGE_CARPET);
                else if (route > 2.2 && r < 0.37 && Math.floorMod(x + z, 5) == 0) col[i] = LANTERN;
            }
            case QANAT -> {
                if (free && r < 0.04) col[i] = s(Blocks.FLOWER_POT);
                else if (r < 0.1) col[i] = lichen(Direction.DOWN);
            }
            case NEST -> {
                // 蠍の巣: 白い卵(方解石)、骨、枯れ草
                if (free && r < 0.05) col[i] = s(Blocks.CALCITE);
                else if (free && r < 0.08) col[i] = s(Blocks.BONE_BLOCK);
                else if (free && r < 0.11) col[i] = s(Blocks.DEAD_BUSH);
                else if (route > 2.2 && r < 0.125 && Math.floorMod(x + z, 5) == 0) col[i] = TORCH;
            }
            case TOMB -> {
                // 棺(切り石の上に彫りの石)と、灯した蝋燭
                if (free && r < 0.03 && col[i + 1].isAir()) {
                    col[i] = s(Blocks.SMOOTH_SANDSTONE);
                    col[i + 1] = s(Blocks.CHISELED_SANDSTONE);
                } else if (free && r < 0.08) col[i] = s(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 1 + (int) (r01(x, z, 83) * 4)).setValue(CandleBlock.LIT, true);
                else if (free && r < 0.1) col[i] = s(Blocks.TERRACOTTA);
            }
            case BONES -> {
                // 大きな獣の骨(肋骨の柱)
                if (free && r < 0.06) for (int k = 0; k < 2 + (int) (r01(x, z, 84) * 3) && col[i + k].isAir(); k++) col[i + k] = s(Blocks.BONE_BLOCK);
                else if (r < 0.12) col[i] = lichen(Direction.DOWN);
            }
            case MAGMA -> {
                // 熱い裂け目(通り道から離れた所だけ溶岩の石)
                if (free && r < 0.1) col[i - 1] = s(Blocks.MAGMA_BLOCK);
            }
            case EMBER -> {
                // 願いの残り火: 金の塊と灯した蝋燭
                if (free && r < 0.04) col[i] = s(Blocks.GOLD_BLOCK);
                else if (free && r < 0.1) col[i] = s(Blocks.CANDLE).setValue(CandleBlock.CANDLES, 1 + (int) (r01(x, z, 83) * 4)).setValue(CandleBlock.LIT, true);
            }
            // グラシエ山脈
            case ICICLE, CREVASSE -> {
                // 床から伸びる氷の筍と、積もった雪
                if (free && r < 0.06) for (int k = 0; k < 1 + (int) (r01(x, z, 84) * 3) && col[i + k].isAir(); k++) col[i + k] = s(Blocks.BLUE_ICE);
                else if (r < 0.25) col[i] = s(Blocks.SNOW);
            }
            case FROZEN_LAKE -> {
                if (free && r < 0.04) col[i] = s(Blocks.PACKED_ICE);
                else if (r < 0.3) col[i] = s(Blocks.SNOW);
            }
            case MERC_HIDEOUT -> {
                // 傭兵の隠れ家: 樽・寝藁の毛布(赤い羊毛)・焚き火の跡
                if (free && r < 0.04) col[i] = s(Blocks.BARREL);
                else if (free && r < 0.06) col[i] = s(Blocks.RED_WOOL);
                else if (free && r < 0.065) col[i] = s(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false);
                else if (route > 2.2 && r < 0.08 && Math.floorMod(x + z, 5) == 0) col[i] = TORCH;
            }
            case HOT_SPRING -> {
                // 湯の花(方解石の盛り上がり)と苔
                if (free && r < 0.05) col[i] = s(Blocks.CALCITE);
                else if (r < 0.2) col[i] = s(Blocks.MOSS_CARPET);
            }
            case FROST_GEODE -> {
                if (free && r < 0.12) col[i] = r < 0.06 ? s(Blocks.BLUE_ICE) : s(Blocks.PACKED_ICE);
            }
            case LEOPARD_DEN -> {
                if (free && r < 0.04) col[i] = s(Blocks.BONE_BLOCK);
                else if (r < 0.3) col[i] = s(Blocks.SNOW);
            }
            case ICE_TOMB -> {
                // 鍵守りの棺(石の上に灯した白い蝋燭)
                if (free && r < 0.035 && col[i + 1].isAir()) {
                    col[i] = s(Blocks.CHISELED_STONE_BRICKS);
                    col[i + 1] = s(Blocks.WHITE_CANDLE).setValue(CandleBlock.CANDLES, 1 + (int) (r01(x, z, 83) * 3)).setValue(CandleBlock.LIT, true);
                } else if (r < 0.18) col[i] = s(Blocks.SNOW);
            }
            case FROZEN_MINE -> {
                if (free && r < 0.05) col[i] = s(Blocks.PACKED_ICE);
                else if (free && r < 0.07) col[i] = s(Blocks.BARREL);
            }
            case SEAL_SHRINE -> {
                // 封印の刻印の床(光る石英)と蝋燭
                if (free && r < 0.03) col[i - 1] = s(Blocks.SEA_LANTERN);
                else if (free && r < 0.06) col[i] = s(Blocks.WHITE_CANDLE).setValue(CandleBlock.CANDLES, 1 + (int) (r01(x, z, 83) * 4)).setValue(CandleBlock.LIT, true);
                else if (free && r < 0.08) col[i] = s(Blocks.CHISELED_QUARTZ_BLOCK);
            }
        }
        // 炭の坑道・石切りの古い坑・金の坑・泥炭の坑・凍った坑道: 通路の柱と梁(4 ブロックごと)
        if ((c.theme() == Theme.MINE || c.theme() == Theme.QUARRY || c.theme() == Theme.GOLD_MINE || c.theme() == Theme.PEAT_PIT || c.theme() == Theme.FLOODED_MINE || c.theme() == Theme.FROZEN_MINE) && room < 0 && Math.floorMod(x + z, 4) == 0) {
            double rt = routeDist(c, x + 0.5, z + 0.5);
            if (rt > 1.6 && rt < 2.6) {
                for (int k = 0; k < 3 && col[i + k].isAir(); k++) col[i + k] = s(c.theme() == Theme.MINE ? Blocks.DARK_OAK_FENCE : Blocks.SPRUCE_FENCE);
            }
        }
    }

    private static void ceilingDecor(Cave c, int x, int y, int z, BlockState[] col, int room, double route) {
        double r = r01(x * 13 + y, z, 91);
        int i = idx(y);
        boolean grid = Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0;
        switch (c.theme()) {
            case SHROOM -> {
                if (r < 0.06) col[i + 1] = s(Blocks.SHROOMLIGHT);
            }
            case LAKE -> {
                if (r < 0.07) vines(col, y, 1 + (int) (r01(x, z, 92) * 4));
                else if (r < 0.075 && room >= 0) col[i] = s(Blocks.SPORE_BLOSSOM);
            }
            case GEODE -> {
                if (r < 0.15) col[i] = cluster(r < 0.05 ? Blocks.AMETHYST_CLUSTER : Blocks.MEDIUM_AMETHYST_BUD, Direction.DOWN);
            }
            case ROOTS -> {
                if (r < 0.25) col[i] = s(Blocks.HANGING_ROOTS);
                else if (grid && room >= 0) col[i] = SOUL_HANG;
            }
            case DEN -> {
                if (r < 0.15) col[i] = s(Blocks.HANGING_ROOTS);
            }
            case WEB -> {
                if (r < 0.3) col[i] = s(Blocks.COBWEB);
                else if (grid) col[i] = SOUL_HANG;
            }
            case MINE -> {
                if (room < 0 && Math.floorMod(x + z, 4) == 0) {
                    col[i + 1] = s(Blocks.DARK_OAK_PLANKS);
                    if (route < 0.8) col[i] = LANTERN_HANG;
                } else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case FALLS -> {
                if (r < 0.04) col[i + 1] = s(Blocks.SEA_LANTERN);
                else if (r < 0.12) col[i] = lichen(Direction.UP);
            }
            case DRIP -> {
                if (r < 0.12) stalactite(col, y, 1 + (int) (r01(x, z, 93) * 3));
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case SPIRIT -> {
                if (grid) col[i] = SOUL_HANG;
                else if (r < 0.05) col[i + 1] = s(Blocks.PEARLESCENT_FROGLIGHT);
            }
            // ノクト湿地
            case CATACOMB -> {
                if (grid) col[i] = SOUL_HANG;
                else if (r < 0.08) col[i] = s(Blocks.COBWEB);
            }
            case SUNKEN_CHAPEL -> {
                if (r < 0.04) col[i + 1] = s(Blocks.SEA_LANTERN);
                else if (r < 0.14) col[i] = lichen(Direction.UP);
            }
            case COFFIN_VAULT -> {
                if (grid) col[i] = SOUL_HANG;
                else if (r < 0.04) col[i + 1] = s(Blocks.CHISELED_DEEPSLATE);
            }
            case OSSUARY -> {
                if (r < 0.07) col[i] = s(Blocks.BONE_BLOCK);
                else if (grid) col[i] = SOUL_HANG;
            }
            case COIN_POOL -> {
                if (r < 0.05) col[i + 1] = s(Blocks.GOLD_ORE);
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case SLUDGE -> {
                if (r < 0.15) col[i] = s(Blocks.HANGING_ROOTS);
                else if (grid && room >= 0) col[i] = SOUL_HANG;
            }
            case PEAT_PIT, FLOODED_MINE -> {
                if (room < 0 && Math.floorMod(x + z, 4) == 0) {
                    col[i + 1] = s(Blocks.SPRUCE_PLANKS);
                    if (route < 0.8) col[i] = LANTERN_HANG;
                } else if (grid && room >= 0) col[i] = LANTERN_HANG;
                else if (c.theme() == Theme.FLOODED_MINE && r < 0.06) col[i] = lichen(Direction.UP);
            }
            case MUD_ROOTS -> {
                if (r < 0.25) col[i] = s(Blocks.HANGING_ROOTS);
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case FIREFLY -> {
                if (r < 0.05) col[i + 1] = s(Blocks.PEARLESCENT_FROGLIGHT);
                else if (r < 0.1) vines(col, y, 1 + (int) (r01(x, z, 92) * 3));
                else if (r < 0.2) col[i] = lichen(Direction.UP);
            }
            // リーフェ(P4)
            case WIND -> {
                if (r < 0.04) col[i + 1] = s(Blocks.SEA_LANTERN);
                else if (r < 0.1) stalactite(col, y, 1 + (int) (r01(x, z, 96) * 2));
            }
            case QUARTZ -> {
                if (r < 0.04) col[i + 1] = s(Blocks.PEARLESCENT_FROGLIGHT);
                else if (r < 0.14) col[i] = cluster(r < 0.08 ? Blocks.AMETHYST_CLUSTER : Blocks.MEDIUM_AMETHYST_BUD, Direction.DOWN);
            }
            case WARREN -> {
                if (r < 0.12) col[i] = s(Blocks.HANGING_ROOTS);
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case CELLAR -> {
                if (r < 0.15) col[i] = s(Blocks.COBWEB);
                else if (grid) col[i] = LANTERN_HANG;
            }
            case SPRING -> {
                if (r < 0.06) vines(col, y, 1 + (int) (r01(x, z, 97) * 3));
                else if (r < 0.1) col[i] = lichen(Direction.UP);
            }
            case HIVE -> {
                if (r < 0.05) col[i + 1] = s(Blocks.OCHRE_FROGLIGHT);
                else if (r < 0.1) col[i] = s(Blocks.HANGING_ROOTS);
            }
            case SUN -> {
                if (r < 0.06) col[i + 1] = s(Blocks.GLOWSTONE);
            }
            case FOSSIL -> {
                if (r < 0.08) col[i] = lichen(Direction.UP);
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case SEA -> {
                if (r < 0.05) col[i + 1] = s(Blocks.SEA_LANTERN);
                else if (r < 0.1) col[i] = lichen(Direction.UP);
            }
            case QUARRY -> {
                if (room < 0 && Math.floorMod(x + z, 4) == 0) {
                    col[i + 1] = s(Blocks.SPRUCE_PLANKS);
                    if (route < 0.8) col[i] = LANTERN_HANG;
                } else if (grid && room >= 0) {
                    col[i] = s(Blocks.CHAIN);
                    if (col[i - 1].isAir()) col[i - 1] = LANTERN_HANG;
                }
            }
            // カルム荒野
            case SALT -> {
                if (r < 0.08) col[i] = s(Blocks.QUARTZ_PILLAR);
                else if (r < 0.11) col[i + 1] = s(Blocks.SEA_LANTERN);
            }
            case GLASS -> {
                if (r < 0.08) col[i] = s(Blocks.LIGHT_BLUE_STAINED_GLASS);
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case GOLD_MINE -> {
                if (room < 0 && Math.floorMod(x + z, 4) == 0) {
                    col[i + 1] = s(Blocks.SPRUCE_PLANKS);
                    if (route < 0.8) col[i] = LANTERN_HANG;
                } else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case HIDEOUT -> {
                if (grid) col[i] = LANTERN_HANG;
                else if (r < 0.05 && room >= 0) col[i] = s(Blocks.RED_WOOL);
            }
            case QANAT -> {
                if (r < 0.1) col[i] = s(Blocks.HANGING_ROOTS);
                else if (grid) col[i] = LANTERN_HANG;
            }
            case NEST -> {
                if (r < 0.06) col[i] = s(Blocks.HANGING_ROOTS);
            }
            case TOMB -> {
                if (grid) col[i] = SOUL_HANG;
                else if (r < 0.04) col[i + 1] = s(Blocks.CHISELED_SANDSTONE);
            }
            case BONES -> {
                if (r < 0.06) col[i] = s(Blocks.BONE_BLOCK);
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case MAGMA -> {
                if (r < 0.06) col[i + 1] = s(Blocks.MAGMA_BLOCK);
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case EMBER -> {
                if (r < 0.06) col[i + 1] = s(Blocks.SHROOMLIGHT);
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            // グラシエ山脈
            case ICICLE, CREVASSE, FROZEN_LAKE, LEOPARD_DEN -> {
                // 天井の氷柱(青い氷)
                if (r < 0.12) for (int k = 0; k < 1 + (int) (r01(x, z, 93) * 3) && col[i - k].isAir(); k++) col[i - k] = s(Blocks.BLUE_ICE);
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case MERC_HIDEOUT -> {
                if (grid && room >= 0) col[i] = LANTERN_HANG;
                else if (r < 0.05) col[i] = s(Blocks.COBWEB);
            }
            case HOT_SPRING -> {
                if (r < 0.1) stalactite(col, y, 1 + (int) (r01(x, z, 93) * 3));
                else if (grid && room >= 0) col[i] = LANTERN_HANG;
            }
            case FROST_GEODE -> {
                if (r < 0.15) col[i] = s(r < 0.05 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
                else if (r < 0.18) col[i + 1] = s(Blocks.SEA_LANTERN);
            }
            case ICE_TOMB, SEAL_SHRINE -> {
                if (grid) col[i] = SOUL_HANG;
                else if (r < 0.06) col[i] = s(Blocks.BLUE_ICE);
            }
            case FROZEN_MINE -> {
                if (room < 0 && Math.floorMod(x + z, 4) == 0) {
                    col[i + 1] = s(Blocks.SPRUCE_PLANKS);
                    if (route < 0.8) col[i] = LANTERN_HANG;
                } else if (grid && room >= 0) col[i] = LANTERN_HANG;
                else if (r < 0.08) col[i] = s(Blocks.BLUE_ICE);
            }
        }
        // 入口から大部屋までの通路にも灯り(暗くて歩けない所を作らない)
        if (room < 0 && Math.floorMod(x * 3 + z * 7, 9) == 0 && route < 0.9 && col[i].isAir() && c.theme() != Theme.MINE && c.theme() != Theme.QUARRY && c.theme() != Theme.GOLD_MINE && c.theme() != Theme.PEAT_PIT && c.theme() != Theme.FLOODED_MINE && c.theme() != Theme.FROZEN_MINE)
            col[i] = c.theme().soul() ? SOUL_HANG : LANTERN_HANG;
    }

    /** 灯した蝋燭(1〜4 本)。 */
    private static BlockState candle(Block b, int x, int z) {
        return b.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + (int) (r01(x, z, 83) * 4)).setValue(CandleBlock.LIT, true);
    }

    private static BlockState cluster(Block b, Direction up) {
        return b.defaultBlockState().setValue(AmethystClusterBlock.FACING, up);
    }

    private static BlockState lichen(Direction face) {
        return Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(face), true);
    }

    private static void vines(BlockState[] col, int y, int len) {
        for (int k = 0; k < len; k++) {
            int i = idx(y - k);
            if (!col[i].isAir() || !col[i - 1].isAir()) return;
            boolean tip = k == len - 1 || !col[i - 2].isAir();
            col[i] = (tip ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState().setValue(CaveVines.BERRIES, true);
            if (tip) return;
        }
    }

    private static void stalactite(BlockState[] col, int y, int len) {
        for (int k = 0; k < len; k++) if (!col[idx(y - k)].isAir() || !col[idx(y - k - 2)].isAir()) return;
        for (int k = 0; k < len; k++) col[idx(y - k)] = drip(Direction.DOWN, len, k);
    }

    private static void stalagmite(BlockState[] col, int y, int len) {
        for (int k = 0; k < len; k++) if (!col[idx(y + k)].isAir() || !col[idx(y + k + 2)].isAir()) return;
        for (int k = 0; k < len; k++) col[idx(y + k)] = drip(Direction.UP, len, k);
    }

    private static BlockState drip(Direction dir, int len, int k) {
        DripstoneThickness t = k == len - 1 ? DripstoneThickness.TIP : k == len - 2 ? DripstoneThickness.FRUSTUM : k == 0 ? DripstoneThickness.BASE : DripstoneThickness.MIDDLE;
        return Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, dir).setValue(PointedDripstoneBlock.THICKNESS, t);
    }

    /** 大きな茸(柄 3〜5 と、傘の真ん中だけ。この列の中で済む形)。 */
    private static void bigShroom(BlockState[] col, int y, int x, int z) {
        int hgt = 3 + (int) (r01(x, z, 94) * 3);
        for (int k = 0; k < hgt + 2; k++) if (!col[idx(y + k)].isAir()) return;
        for (int k = 0; k < hgt; k++) col[idx(y + k)] = s(Blocks.MUSHROOM_STEM);
        col[idx(y + hgt)] = r01(x, z, 95) < 0.5 ? s(Blocks.RED_MUSHROOM_BLOCK) : s(Blocks.BROWN_MUSHROOM_BLOCK);
        col[idx(y + hgt - 1)] = s(Blocks.SHROOMLIGHT);
    }

    // ---- 出現と宝の場所(進行は Explore)

    /** 敵を出してよい点(大部屋・脇の部屋の中の、通り道から少し離れた所)。y は足の高さ。 */
    public static int[] spawnSpot(Cave c, Node room, double angle, double frac) {
        double rr = room.r() * 0.6 * frac;
        int x = (int) Math.floor(room.x() + Math.cos(angle) * rr), z = (int) Math.floor(room.z() + Math.sin(angle) * rr);
        return new int[] {x, floorY(c, room) + 1, z};
    }

    /** 精鋭を出す点(宝の台の手前)。 */
    public static int[] eliteSpot(Cave c) {
        Node back = c.node(Kind.BACK), hall = c.node(Kind.HALL);
        double dx = hall.x() - back.x(), dz = hall.z() - back.z(), len = Math.hypot(dx, dz);
        int[] a = altar(c);
        return new int[] {(int) Math.floor(back.x() + dx / len * 4), a[1] + 1, (int) Math.floor(back.z() + dz / len * 4)};
    }

    /** 入口の外の通路の端の、立てる高さ(発見の場所と到達性の始まり)。 */
    public static int[] entrance(Cave c) {
        return new int[] {c.x(), ground(c) + 1, c.z()};
    }

    /** 範囲の中の点か(洞窟の中に居る判定: 範囲 + 入口の床より下)。 */
    public static boolean inside(Cave c, double x, double y, double z) {
        return c.covers((int) Math.floor(x), (int) Math.floor(z)) && y < ground(c) - 1;
    }
}
