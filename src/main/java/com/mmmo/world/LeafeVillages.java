package com.mmmo.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * リーフェの村 5(P4 リーフェ。依頼者の参考画像を写す。純関数)。半径 40。座標は村の中心からの (u, v)、北 = −v。
 * <ul>
 * <li>V1 岬の漁村 `fishing`(0737): 北は陸の広場と干し場、南は砂浜から海へ桟橋 3 本。岩の小山の上の漁師の家(滑車の腕・下りる階段)と杭の上の小屋。</li>
 * <li>V2 灯台の村 `lighthouse`(0797): 岩の柱の上の灯台と岩の台の上の家を屋根付きの渡りがつなぎ、下を道がくぐる。若草色の屋根の家。</li>
 * <li>V3 渡し場の村 `ferry`(0789・0791・0761): リーフェ川が南北に通る。白い石の橋、鎖で渡す筏の渡し、両岸の船着き場。西岸に橙の屋根の家と
 * 赤い屋根の水車小屋(水車は川の中)、東岸に生け簀の池(八角の板の歩み板)と幌の荷馬車。</li>
 * <li>V4 湖の入り江の葦の村 `reeds`(0737 の小屋): 東の入り江の水の上に杭の小屋と板の歩み板、岸に葦(さとうきび)と睡蓮。</li>
 * <li>V5 花畑と養蜂の村 `apiary`(0759・0769・0768): 温室の塔の家、花柄の瓦の家、色ごとの花畑の帯、杭の上の巣箱、井戸。</li>
 * </ul>
 */
public final class LeafeVillages {

    public static final int R = 40;
    /** 村の id(WorldLayout.SETTLEMENTS と同じ)。 */
    public static final List<String> IDS = List.of("fishing", "lighthouse", "ferry", "reeds", "apiary");

    private static final int SEED = WorldShape.SEED + 4700;

    /** 村ごとの中心と高さ(site から)。 */
    public record Village(String id, int cx, int cz, int g) {
        public boolean covers(int x, int z) {
            int u = x - cx, v = z - cz;
            return u * u + v * v <= R * R;
        }
    }

    public static final Map<String, Village> V = villages();

    private static Map<String, Village> villages() {
        Map<String, Village> m = new HashMap<>();
        for (String id : IDS) {
            WorldLayout.Site s = WorldLayout.settlement(id);
            m.put(id, new Village(id, s.x(), s.z(), s.y()));
        }
        return Map.copyOf(m);
    }

    private LeafeVillages() {}

    @org.jetbrains.annotations.Nullable
    public static Village at(int x, int z) {
        for (Village v : V.values()) if (v.covers(x, z)) return v;
        return null;
    }

    public static boolean covers(int x, int z) {
        return at(x, z) != null;
    }

    // ---- 置く型(扉の前へ歩いて行ける物 = BUILDS、飾り = DECOR)

    /** 転移地点(ロードストーンの (u, v))。 */
    public static final Map<String, int[]> LODE = Map.of("fishing", new int[] {0, -16}, "lighthouse", new int[] {0, 16},
            "ferry", new int[] {(int) Math.round(Ferry.cu(4)) - 18, 4},
            "reeds", new int[] {-14, 0}, "apiary", new int[] {0, 8});

    public static final Map<String, List<Stamps.Placed>> BUILDS = new HashMap<>(), DECOR = new HashMap<>();
    private static final Map<String, int[][]> BOX_B = new HashMap<>(), BOX_D = new HashMap<>();

    static {
        for (String id : IDS) {
            Village vl = V.get(id);
            List<Stamps.Placed> b = new ArrayList<>(), d = new ArrayList<>();
            int cx = vl.cx(), cz = vl.cz(), g = vl.g();
            switch (id) {
                case "fishing" -> {
                    // 建物は作り直した型(PLANS の shiosaki)
                    d.add(new Stamps.Placed("tree_round_b", cx - 34, g, cz - 10, 1));
                    d.add(new Stamps.Placed("tree_round_a", cx + 30, g, cz - 18, 2));
                }
                case "lighthouse" -> {
                    // 建物は作り直した型(PLANS の luxe)
                    d.add(new Stamps.Placed("tree_round_a", cx - 24, g, cz - 24, 0));
                    d.add(new Stamps.Placed("tree_spruce", cx + 28, g, cz - 20, 0));
                    d.add(new Stamps.Placed("tree_round_b", cx - 28, g, cz + 24, 1));
                }
                case "ferry" -> {
                    int w = (int) Math.round(Ferry.cu(0));
                    // 建物は作り直した型(PLANS の wataribe。置き場所は前と同じ: 川の中心 w = 12、cu(−20) = 2)
                    d.add(new Stamps.Placed("ranch_wheel", cx + (int) Math.round(Ferry.cu(-23)) - 3, WorldShape.SEA + 1, cz - 23, 1));
                    d.add(new Stamps.Placed("wagon", cx + w + 28, g, cz - 14, 0));
                    d.add(new Stamps.Placed("tree_round_a", cx + w - 30, g, cz - 2, 0));
                    d.add(new Stamps.Placed("tree_round_b", cx + w + 30, g, cz - 30, 2));
                }
                case "reeds" -> {
                    // 建物は作り直した型(PLANS の ashihara。置き場所は Reeds.HUTS のまま)
                    d.add(new Stamps.Placed("tree_round_b", cx - 28, g, cz - 18, 0));
                    d.add(new Stamps.Placed("tree_round_a", cx - 26, g, cz + 22, 1));
                }
                case "apiary" -> {
                    // 建物は作り直した型(PLANS の miel)
                    d.add(new Stamps.Placed("tree_round_a", cx - 28, g, cz - 20, 0));
                    d.add(new Stamps.Placed("tree_round_b", cx + 24, g, cz + 26, 3));
                }
                default -> { }
            }
            BUILDS.put(id, List.copyOf(b));
            DECOR.put(id, List.copyOf(d));
            BOX_B.put(id, boxes(b));
            BOX_D.put(id, boxes(d));
        }
    }

    /**
     * 建物を作り直した村(tools/gen_villages.py。依頼者の指示 2026-11-18「最初の町と同じ作り方: 全部の建物の内装・照明・NPC は建物の中。施設はそれと分かるように」)。
     * 型の外形は前の型のまま、中を作った物。
     */
    public static final Map<String, TownPlan> PLANS = plans();
    /** 作り直した村の前の型(地形のブロックの一覧へ入れて、作り直しで前の建物を消す)。 */
    private static final List<String> LEGACY_STAMPS = List.of("fisher_house", "fisher_hut", "lighthouse", "ranch_cottage_small", "orange_house",
            "orange_house_tall", "red_mill", "reed_hut", "greenhouse_house", "bee_house", "bee_house_stone");

    private static Map<String, TownPlan> plans() {
        Map<String, TownPlan> m = new HashMap<>();
        Village f = V.get("fishing");
        m.put("fishing", new TownPlan("shiosaki", f.cx(), f.cz(), f.g()));
        Village l = V.get("lighthouse");
        m.put("lighthouse", new TownPlan("luxe", l.cx(), l.cz(), l.g()));
        Village r = V.get("ferry");
        m.put("ferry", new TownPlan("wataribe", r.cx(), r.cz(), r.g()));
        Village d = V.get("reeds");
        m.put("reeds", new TownPlan("ashihara", d.cx(), d.cz(), d.g()));
        Village a = V.get("apiary");
        m.put("apiary", new TownPlan("miel", a.cx(), a.cz(), a.g()));
        return Map.copyOf(m);
    }

    private static int[][] boxes(List<Stamps.Placed> l) {
        int[][] b = new int[l.size()][];
        for (int i = 0; i < b.length; i++) b[i] = l.get(i).box();
        return b;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    static final BlockState AIR = of(Blocks.AIR), GRASS = of(Blocks.GRASS_BLOCK), DIRT = of(Blocks.DIRT), PATH = of(Blocks.DIRT_PATH),
            SAND = of(Blocks.SAND), GRAVEL = of(Blocks.GRAVEL), COARSE = of(Blocks.COARSE_DIRT), WATER = of(Blocks.WATER), STONE = of(Blocks.STONE),
            COBBLE = of(Blocks.COBBLESTONE), MOSSY = of(Blocks.MOSSY_COBBLESTONE), BRICKS = of(Blocks.STONE_BRICKS), CLAY = of(Blocks.CLAY),
            SPRUCE = of(Blocks.SPRUCE_PLANKS), FENCE = of(Blocks.SPRUCE_FENCE), LANTERN = of(Blocks.LANTERN), LODESTONE = of(Blocks.LODESTONE),
            SHORT = of(Blocks.SHORT_GRASS), BARREL = of(Blocks.BARREL), CANE = of(Blocks.SUGAR_CANE), LILY = of(Blocks.LILY_PAD),
            CHAIN = of(Blocks.CHAIN), QUARTZ = of(Blocks.SMOOTH_QUARTZ), CALCITE = of(Blocks.CALCITE), QUARTZ_SLAB = of(Blocks.SMOOTH_QUARTZ_SLAB),
            HAY = of(Blocks.HAY_BLOCK), CARPET = of(Blocks.WHITE_CARPET), SEAGRASS = of(Blocks.SEAGRASS), TALL_GRASS = of(Blocks.TALL_GRASS),
            POPPY = of(Blocks.POPPY), DANDELION = of(Blocks.DANDELION), CORNFLOWER = of(Blocks.CORNFLOWER), ALLIUM = of(Blocks.ALLIUM),
            TULIP_O = of(Blocks.ORANGE_TULIP), TULIP_P = of(Blocks.PINK_TULIP), DAISY = of(Blocks.OXEYE_DAISY), LILAC = of(Blocks.LILY_OF_THE_VALLEY),
            BEEHIVE = Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5), HONEY = of(Blocks.HONEYCOMB_BLOCK),
            LOG = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y),
            POST = Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y), OAK_FENCE = of(Blocks.OAK_FENCE),
            SLAB_TOP = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP), CAULDRON = of(Blocks.WATER_CAULDRON);

    public static final List<Block> BLOCKS = List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.DIRT_PATH, Blocks.SAND, Blocks.GRAVEL, Blocks.COARSE_DIRT,
            Blocks.WATER, Blocks.STONE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS, Blocks.CLAY, Blocks.SPRUCE_PLANKS,
            Blocks.SPRUCE_FENCE, Blocks.LANTERN, Blocks.LODESTONE, Blocks.SHORT_GRASS, Blocks.BARREL, Blocks.SUGAR_CANE, Blocks.LILY_PAD, Blocks.CHAIN,
            Blocks.SMOOTH_QUARTZ, Blocks.CALCITE, Blocks.SMOOTH_QUARTZ_SLAB, Blocks.HAY_BLOCK, Blocks.WHITE_CARPET, Blocks.SEAGRASS, Blocks.TALL_GRASS,
            Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.ORANGE_TULIP, Blocks.PINK_TULIP, Blocks.OXEYE_DAISY,
            Blocks.LILY_OF_THE_VALLEY, Blocks.BEEHIVE, Blocks.HONEYCOMB_BLOCK, Blocks.SPRUCE_LOG, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_FENCE,
            Blocks.SPRUCE_SLAB, Blocks.WATER_CAULDRON);

    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        List<String> ids = new ArrayList<>(LEGACY_STAMPS);
        for (TownPlan pl : PLANS.values()) out.addAll(pl.blocks());
        for (List<Stamps.Placed> l : BUILDS.values()) for (Stamps.Placed p : l) ids.add(p.id());
        for (List<Stamps.Placed> l : DECOR.values()) for (Stamps.Placed p : l) ids.add(p.id());
        out.addAll(Stamps.blocks(ids));
        return out;
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        Village vl = at(x, z);
        if (vl == null) return;
        int u = x - vl.cx(), v = z - vl.cz(), g = vl.g() - WorldShape.MIN_Y;
        double q = Noise.rand01(x, z, SEED + 3);
        for (int i = g + 1; i < Math.min(col.length, g + 60); i++) col[i] = AIR;
        for (int i = g - 5; i < g; i++) col[i] = DIRT;
        col[g] = GRASS;
        switch (vl.id()) {
            case "fishing" -> Fishing.draw(x, z, u, v, col, g, q);
            case "lighthouse" -> Lighthouse.draw(x, z, u, v, col, g, q);
            case "ferry" -> Ferry.draw(x, z, u, v, col, g, q);
            case "reeds" -> Reeds.draw(x, z, u, v, col, g, q);
            case "apiary" -> Apiary.draw(x, z, u, v, col, g, q);
            default -> { }
        }
        int[] lode = LODE.get(vl.id());
        if (u == lode[0] && v == lode[1]) {
            int top = g;
            while (top < col.length - 1 && !col[top + 1].isAir()) top++;
            col[top + 1] = LODESTONE;
        }
        apply(x, z, DECOR.get(vl.id()), BOX_D.get(vl.id()), col);
        apply(x, z, BUILDS.get(vl.id()), BOX_B.get(vl.id()), col);
        TownPlan pl = PLANS.get(vl.id());
        if (pl != null) pl.apply(x, z, col);
    }

    private static void apply(int x, int z, List<Stamps.Placed> l, int[][] bx, BlockState[] col) {
        for (int i = 0; i < bx.length; i++) {
            int[] b = bx[i];
            if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) l.get(i).apply(x, z, col);
        }
    }

    /** 土の道(踏み固めた土と砂利、砂)。 */
    static BlockState path(int x, int z, double q) {
        double n = Noise.fbm(x * 0.2, z * 0.2, 2, SEED + 7);
        return n > 0.66 ? COARSE : (q < 0.2 ? GRAVEL : PATH);
    }

    /** 広場(ロードストーンの周り、半径 5 の石畳と灯りの柱)。 */
    static void plaza(String id, int u, int v, BlockState[] col, int g, double q) {
        int[] l = LODE.get(id);
        double d = Math.hypot(u - l[0], v - l[1]);
        if (d > 5.5) return;
        col[g] = (u + v & 1) == 0 ? COBBLE : (q < 0.3 ? MOSSY : BRICKS);
        if (d > 4.5 && Math.floorMod(u * 3 + v * 5, 7) == 0) {
            col[g + 1] = POST;
            col[g + 2] = LANTERN;
        }
    }

    /** 草地の飾り。 */
    static void meadow(BlockState[] col, int g, double q) {
        if (q < 0.12) col[g + 1] = SHORT;
        else if (q < 0.14) col[g + 1] = q < 0.13 ? POPPY : DANDELION;
    }

    // ---- V1 岬の漁村

    static final class Fishing {
        /** 岸の線(この v より南は砂浜から海)。 */
        static double shore(int u) {
            return 6 + 5 * Math.sin(u / 9.0);
        }

        static final int[] PIERS = {-20, -2};

        static void draw(int x, int z, int u, int v, BlockState[] col, int g, double q) {
            int sea = WorldShape.SEA - WorldShape.MIN_Y;
            double s = shore(u);
            if (v > s) {
                // 砂浜から海へ下る
                int h = (int) Math.round(g - (v - s) * 1.6);
                h = Math.max(h, sea - 10);
                for (int i = g - 5; i <= g; i++) col[i] = AIR;
                for (int i = h - 5; i <= h; i++) col[i] = i == h ? (h < sea ? (q < 0.3 ? GRAVEL : SAND) : SAND) : SAND;
                for (int i = h + 1; i <= sea; i++) col[i] = WATER;
                if (h < sea - 1 && q < 0.08) col[h + 1] = SEAGRASS;
                // 桟橋(岸から海へ、床は水面の 1 つ上。4 ごとに杭)
                for (int p : PIERS) {
                    if (Math.abs(u - p) <= 1 && v > s - 2) {
                        col[sea + 1] = SPRUCE;
                        if (Math.abs(u - p) == 1 && Math.floorMod(v, 4) == 0) {
                            for (int i = h + 1; i <= sea; i++) col[i] = LOG;
                            col[sea + 2] = FENCE;
                            if (Math.floorMod(v, 8) == 0) col[sea + 3] = LANTERN;
                        }
                    }
                    // 桟橋から水の上の小屋の前へ渡す板(小屋 (−34, 12) と (−14, 20) の正面の列)
                    if (v == 10 && u >= -25 && u <= -22 || v == 18 && u >= -18 && u <= -16) col[sea + 1] = SPRUCE;
                    // 舟(桟橋の脇の水の上、板の半ブロック)
                    if (u == p + 3 && v >= (int) s + 8 && v <= (int) s + 12) col[sea + 1] = SLAB_TOP.setValue(SlabBlock.TYPE, SlabType.BOTTOM);
                }
                return;
            }
            // 陸: 広場・道・干し場・樽
            if (Math.abs(u - 0) <= 2 && v < s || Math.abs(v + 16) <= 2) col[g] = path(x, z, q);   // 道は幅 5(作り直し 2026-11-18)
            for (int p : PIERS) if (Math.abs(u - p) <= 1 && v > s - 6) col[g] = path(x, z, q);
            plaza("fishing", u, v, col, g, q);
            // 魚の干し場(杭と柵に白い布)
            if (v == -4 && u >= -30 && u <= -12 && Math.floorMod(u, 2) == 0) {
                col[g + 1] = Math.floorMod(u, 6) == 0 ? POST : OAK_FENCE;
                col[g + 2] = Math.floorMod(u, 6) == 0 ? POST : CARPET;
            }
            if (col[g].is(Blocks.GRASS_BLOCK)) meadow(col, g, q);
            if (u == 6 && v == -8 || u == 7 && v == -8) col[g + 1] = BARREL;
        }
    }

    // ---- V2 灯台の村

    static final class Lighthouse {
        static void draw(int x, int z, int u, int v, BlockState[] col, int g, double q) {
            // 道: 西の入口から広場、広場から北へ灯台の渡りの下をくぐる
            if (Math.abs(v - 16) <= 1 && u <= 0 || Math.abs(u) <= 1 && v <= 16) col[g] = path(x, z, q);
            plaza("lighthouse", u, v, col, g, q);
            // 岩(灯台の周りに散らばる岩)
            double rk = Noise.fbm(x / 7.0, z / 7.0, 2, SEED + 21);
            if (rk > 0.68 && Math.hypot(u, v - 16) > 8 && Math.abs(u) > 3) {
                int h = (int) ((rk - 0.68) * 18);
                for (int i = g; i <= g + h; i++) col[i] = Noise.rand01(x, i, SEED + 23) < 0.5 ? STONE : COBBLE;
                return;
            }
            if (col[g].is(Blocks.GRASS_BLOCK)) meadow(col, g, q);
        }
    }

    // ---- V3 渡し場の村

    static final class Ferry {
        static final int OFF = 48, RIVER_HALF = 5, BRIDGE_V = -6, RAFT_V = 22;
        private static final double[] CU = river();

        private static double[] river() {
            Village vl = new Village("ferry", WorldLayout.settlement("ferry").x(), WorldLayout.settlement("ferry").z(), 0);
            double[] raw = new double[OFF * 2 + 1];
            for (int v = -OFF; v <= OFF; v++) {
                double best = Double.MAX_VALUE;
                int at = 0;
                for (int u = -60; u <= 60; u++) {
                    double d = Continent.riverDist(vl.cx() + u, vl.cz() + v, 200);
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
            return CU[Math.max(0, Math.min(CU.length - 1, v + OFF))];
        }

        /** 生け簀の池(東岸)。 */
        static boolean pond(int u, int v) {
            double c = cu(v);
            return u > c + RIVER_HALF + 8 && u < c + RIVER_HALF + 26 && v > 4 && v < 24;
        }

        static void draw(int x, int z, int u, int v, BlockState[] col, int g, double q) {
            int sea = WorldShape.SEA - WorldShape.MIN_Y;
            double d = Math.abs(u - cu(v));
            boolean bridge = Math.abs(v - BRIDGE_V) <= 2 && d <= RIVER_HALF + 4;
            if (d <= RIVER_HALF) {
                // 川(底は砂利と粘土、水面は海の高さ)
                for (int i = sea - 4; i <= g; i++) col[i] = AIR;
                col[sea - 4] = q < 0.5 ? GRAVEL : CLAY;
                for (int i = sea - 3; i <= sea; i++) col[i] = WATER;
                if (q < 0.06) col[sea - 2] = SEAGRASS;
                // 筏の渡し(川の真ん中の筏と、両岸の杭を結ぶ鎖)
                if (Math.abs(v - RAFT_V) <= 2 && Math.abs(u - cu(v)) <= 2) col[sea + 1] = SPRUCE;
                if (v == RAFT_V && Math.abs(u - cu(v)) > 2) col[g + 2] = CHAIN.setValue(net.minecraft.world.level.block.ChainBlock.AXIS, Direction.Axis.X);
            } else if (d <= RIVER_HALF + 1) {
                // 岸(石の縁)
                for (int i = sea - 4; i <= g; i++) col[i] = i == g ? BRICKS : (Noise.rand01(x, i, SEED + 31) < 0.5 ? COBBLE : MOSSY);
            } else {
                if (pond(u, v)) pondAt(x, z, u, v, col, g, sea, q);
                else {
                    // 道: 東の入口 → 橋 → 西岸の広場。渡しの船着き場へも
                    if (Math.abs(v - BRIDGE_V) <= 1 || Math.abs(v - 4) <= 1 && u < cu(v) || Math.abs(v - RAFT_V) <= 1 && d <= RIVER_HALF + 8)
                        col[g] = path(x, z, q);
                    plaza("ferry", u, v, col, g, q);
                    if (col[g].is(Blocks.GRASS_BLOCK)) meadow(col, g, q);
                    // 渡しの杭(両岸)
                    if (v == RAFT_V && Math.abs(d - (RIVER_HALF + 2)) < 0.6) {
                        col[g + 1] = LOG;
                        col[g + 2] = LOG;
                        col[g + 3] = LANTERN;
                    }
                    // 木箱と樽(東岸の荷馬車のそば)
                    if (u > cu(v) + 26 && u < cu(v) + 30 && v >= -4 && v <= -2) col[g + 1] = (u + v & 1) == 0 ? BARREL : HAY;
                }
            }
            // 白い石の橋(参考 0789: 白い石の段々の橋。真ん中が高いアーチ)
            if (bridge) {
                int deck = g + 1 + (int) Math.round(Math.max(0, 3 - d * 0.35));
                for (int i = deck + 1; i <= deck + 4; i++) col[i] = AIR;
                col[deck] = Math.abs(v - BRIDGE_V) == 2 ? QUARTZ : CALCITE;
                for (int i = Math.max(sea + 2, deck - 2); i < deck; i++) col[i] = QUARTZ;
                if (Math.abs(v - BRIDGE_V) == 2) col[deck + 1] = QUARTZ_SLAB;
                if (d > RIVER_HALF) for (int i = g; i < deck; i++) col[i] = QUARTZ;
            }
            // 船着き場(両岸、水面の 1 つ上の板)
            if (Math.abs(v - RAFT_V) <= 2 && d > 2 && d <= RIVER_HALF) col[sea + 1] = SPRUCE;
        }

        /** 生け簀(参考 0789: 浅い池に八角の板の歩み板が輪になって並ぶ)。 */
        static void pondAt(int x, int z, int u, int v, BlockState[] col, int g, int sea, double q) {
            for (int i = g - 2; i <= g; i++) col[i] = WATER;
            col[g - 3] = q < 0.5 ? SAND : CLAY;
            double c = cu(v);
            int lu = (int) Math.round(u - (c + RIVER_HALF + 8)), lv = v - 4;
            // 輪 2 つ(中心 (5, 10)・(13, 10)、半径 4 の八角)
            for (int[] ring : new int[][] {{5, 9}, {13, 9}}) {
                int du = Math.abs(lu - ring[0]), dv = Math.abs(lv - ring[1]);
                int m = Math.max(du, dv) + Math.min(du, dv) / 2;
                if (m == 4) col[g] = SPRUCE;
                if (m == 4 && (du == 0 || dv == 0)) col[g + 1] = LANTERN;
                if (m < 3 && q < 0.15) col[g + 1] = LILY;
            }
            if (lv == 9 && (lu <= 1 || (lu >= 9 && lu <= 9))) col[g] = SPRUCE;   // 歩み板(岸から輪へ、輪と輪の間)
            if (lu == 9 && Math.abs(lv - 9) <= 0) col[g] = SPRUCE;
        }
    }

    // ---- V4 湖の入り江の葦の村

    static final class Reeds {
        /** 小屋(u, v, 向き)。水の上。 */
        static final int[][] HUTS = {{6, -20, 3}, {18, -6, 3}, {8, 8, 3}, {20, 20, 3}};

        /** 入り江の西の岸(これより東は水)。 */
        static double shore(int v) {
            return -4 + 4 * Math.sin(v / 8.0) + Math.max(0, Math.abs(v) - 26) * 1.5;
        }

        static void draw(int x, int z, int u, int v, BlockState[] col, int g, double q) {
            double s = shore(v);
            if (u > s) {
                // 水(水面は地面の 1 つ下、沖ほど深い)と睡蓮
                int depth = (int) Math.min(4, 1 + (u - s) / 5);
                col[g] = AIR;
                for (int i = g - depth; i < g; i++) col[i] = WATER;
                col[g - depth - 1] = q < 0.5 ? CLAY : SAND;
                if (q < 0.1 && u - s > 4) col[g] = LILY;
                // 歩み板(岸から小屋の正面へ。小屋の扉は西向き)
                for (int[] h : HUTS) if (Math.abs(v - (h[1] - 3)) <= 1 && u <= h[0] - 3) col[g] = SPRUCE;
                return;
            }
            // 岸の葦(水に隣る所に、さとうきびの 2〜3 段)
            if (u > s - 2) {
                col[g] = SAND;
                if (q < 0.55 && !(nearWalk(v))) {
                    int hgt = 2 + (int) (q * 4) % 2;
                    for (int i = 1; i <= hgt; i++) col[g + i] = CANE;
                }
                return;
            }
            if (Math.abs(v) <= 1 && u < s - 2 || nearWalk(v) && u >= -14) col[g] = path(x, z, q);
            plaza("reeds", u, v, col, g, q);
            if (col[g].is(Blocks.GRASS_BLOCK)) {
                if (q < 0.2) col[g + 1] = TALL_GRASS.setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER);
                if (q < 0.2 && col.length > g + 2) col[g + 2] = TALL_GRASS.setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
                else meadow(col, g, q);
            }
        }

        static boolean nearWalk(int v) {
            for (int[] h : HUTS) if (Math.abs(v - (h[1] - 3)) <= 1) return true;
            return false;
        }
    }

    // ---- V5 花畑と養蜂の村

    static final class Apiary {
        static final BlockState[] FLOWERS = {POPPY, DANDELION, CORNFLOWER, ALLIUM, TULIP_O, TULIP_P, DAISY, LILAC};

        static boolean field(int u, int v) {
            return (u >= 14 && u <= 34 && v >= -30 && v <= -6 || u >= -34 && u <= -10 && v >= 16 && v <= 30) && Math.hypot(u, v) < R - 3;
        }

        static void draw(int x, int z, int u, int v, BlockState[] col, int g, double q) {
            if (Math.abs(u) <= 1 && v >= -12 || Math.abs(v - 8) <= 1) col[g] = path(x, z, q);
            plaza("apiary", u, v, col, g, q);
            if (field(u, v) && !col[g].is(Blocks.DIRT_PATH)) {
                // 色ごとの帯(3 列ずつ)、帯の間は土の畝
                int band = Math.floorMod(u + 100, 4);
                if (band == 3) col[g] = COARSE;
                else col[g + 1] = FLOWERS[Math.floorMod((u + 100) / 4 + (v > 0 ? 3 : 0), FLOWERS.length)];
                // 杭の上の巣箱(畑の中に 6 ごと)
                if (Math.floorMod(u, 6) == 0 && Math.floorMod(v, 6) == 0 && band != 3) {
                    col[g + 1] = POST;
                    col[g + 2] = BEEHIVE;
                }
                return;
            }
            // 井戸(広場の東)
            if (Math.abs(u - 8) <= 1 && Math.abs(v - 8) <= 1) {
                boolean rim = !(u == 8 && v == 8);
                col[g] = rim ? COBBLE : WATER;
                if (rim) col[g + 1] = COBBLE;
                if (Math.abs(u - 8) == 1 && Math.abs(v - 8) == 1) {
                    col[g + 2] = OAK_FENCE;
                    col[g + 3] = OAK_FENCE;
                    col[g + 4] = SLAB_TOP.setValue(SlabBlock.TYPE, SlabType.BOTTOM);
                }
                if (u == 8 && v == 8) col[g + 3] = CHAIN;
                return;
            }
            if (col[g].is(Blocks.GRASS_BLOCK)) {
                if (q < 0.18) col[g + 1] = q < 0.06 ? FLOWERS[(int) (q * 100) % FLOWERS.length] : SHORT;
            }
        }
    }
}
