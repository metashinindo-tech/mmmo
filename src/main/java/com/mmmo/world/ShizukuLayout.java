package com.mmmo.world;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * エルダ大森林の、願いを奪われた廃村シズク(P4。第 1 章の舞台。純関数。配置 A「枯れた願いの泉」: 依頼者の決定 2026-11-13)。
 * 真ん中に干上がった願いの泉(石の縁、底は白い析出と砂利、枯れ草)。泉から色の抜けた地面が輪に広がる(灰・砂利・凝灰岩・枯れ木)。
 * 泉から南東へ干上がった川床(エルダの川の源へ)。北に崩れた祈り場、西に墓所。周りに崩れた家 7 軒(扉が無い・壁と屋根が欠ける・
 * 蜘蛛の巣・苔)。南の入口の道は倒れた木で塞がれている。入口の内側に調査の野営(天幕 2 つ・焚き火・机・転移地点)。
 * 作り直し(依頼者の指示 2026-11-18): 野営の天幕は tools/gen_elda_villages.py が書く型({@link #PLAN}。幅 7・奥行き 6 に広げ、中に寝床・机・荷)。崩れた家は廃村のまま。
 * 座標は村の中心からの (u, v)。北 = −v。地面の高さは G。
 */
public final class ShizukuLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("shizuku");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲、泉の半径(縁の内側)、色の抜けた輪の半径(雑音で出入り)、転移地点(野営の西)。 */
    public static final int R = 44, SPRING_R = 5, DRAINED_R = 24, LODE_U = -3, LODE_V = 37;
    /** 干上がった川床の向き(泉からエルダの川の源へ)。 */
    private static final double BED_DU = 50, BED_DV = 40;

    private static final int SEED = WorldShape.SEED + 1800;

    /** 崩れた家(扉の向き = 泉の方。0 北・1 東・2 南・3 西)。 */
    public record Ruin(String id, int u0, int v0, int u1, int v1, int h, int door) {
        public boolean foot(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }

        public boolean edge(int u, int v) {
            return foot(u, v) && (u == u0 || u == u1 || v == v0 || v == v1);
        }

        public int[] center() {
            return new int[] {(u0 + u1) / 2, (v0 + v1) / 2};
        }

        public boolean doorway(int u, int v) {
            int[] c = center();
            return switch (door) {
                case 0 -> v == v0 && u == c[0];
                case 1 -> u == u1 && v == c[1];
                case 2 -> v == v1 && u == c[0];
                default -> u == u0 && v == c[1];
            };
        }
    }

    public static final List<Ruin> RUINS = List.of(
            new Ruin("house_0", -26, -27, -19, -21, 5, 1),
            new Ruin("house_1", 15, -28, 22, -22, 5, 3),
            new Ruin("house_2", 26, -12, 33, -6, 4, 3),
            new Ruin("store", 25, 2, 33, 10, 6, 3),
            new Ruin("house_3", -35, 2, -28, 8, 5, 1),
            new Ruin("house_4", -26, 18, -19, 24, 4, 0),
            new Ruin("house_5", -14, 16, -8, 21, 4, 1));

    /** 野営の天幕(西の端 u0、北の端 v0。幅 7・奥行き 6。口は北。描くのは型: tools/gen_elda_villages.py の SHIZUKU_TENTS と同じ)。 */
    public static final int[][] TENTS = {{-14, 30}, {6, 30}};
    /** 天幕の型(作り直し 2026-11-18: tools/gen_elda_villages.py が書く shizuku_*.stamp と shizuku.json)。 */
    public static final TownPlan PLAN = new TownPlan("shizuku", CX, CZ, G);

    private ShizukuLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 形

    /** 色の抜けた輪の縁(雑音で出入り)。 */
    private static double drainedEdge(int u, int v) {
        return DRAINED_R + 7 * (Noise.fbm(u / 9.0, v / 9.0, 2, SEED + 1) - 0.5);
    }

    /** 干上がった川床(泉の縁から南東へ、村の外まで)。半幅 1.5。 */
    private static boolean bed(int u, int v) {
        double len = Math.hypot(BED_DU, BED_DV), t = (u * BED_DU + v * BED_DV) / len;
        if (t < SPRING_R || t > R + 2) return false;
        double perp = Math.abs(u * BED_DV - v * BED_DU) / len + 0.8 * Math.sin(t / 5.0);
        return Math.abs(perp) <= 1.5;
    }

    /** 南の入口の道(野営から泉の縁まで)。 */
    private static boolean road(int u, int v) {
        return Math.abs(u) <= 1 && v > SPRING_R + 1 && v <= R;
    }

    private static boolean shrine(int u, int v) {
        return u >= -7 && u <= 7 && v >= -37 && v <= -27;
    }

    private static boolean graveyard(int u, int v) {
        return u >= -38 && u <= -26 && v >= -16 && v <= -3;
    }

    private static boolean camp(int u, int v) {
        return v >= 29 && v <= 41 && Math.abs(u) <= 14;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState log(Block b, Direction.Axis axis) {
        return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static final BlockState AIR = of(Blocks.AIR), DIRT = of(Blocks.DIRT), COARSE = of(Blocks.COARSE_DIRT), GRAVEL = of(Blocks.GRAVEL),
            TUFF = of(Blocks.TUFF), CALCITE = of(Blocks.CALCITE), SAND = of(Blocks.SAND), CLAY = of(Blocks.CLAY), DEAD_BUSH = of(Blocks.DEAD_BUSH),
            BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), CRACKED = of(Blocks.CRACKED_STONE_BRICKS),
            CHISELED = of(Blocks.CHISELED_STONE_BRICKS), BRICK_WALL = of(Blocks.STONE_BRICK_WALL), MOSSY_WALL = of(Blocks.MOSSY_STONE_BRICK_WALL),
            COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), CRYING = of(Blocks.CRYING_OBSIDIAN),
            CAULDRON = of(Blocks.CAULDRON), COBWEB = of(Blocks.COBWEB), MOSS_CARPET = of(Blocks.MOSS_CARPET), SPRUCE = of(Blocks.SPRUCE_PLANKS),
            OAK = of(Blocks.OAK_PLANKS), STRIPPED = of(Blocks.STRIPPED_OAK_LOG), PODZOL = of(Blocks.PODZOL), FERN = of(Blocks.FERN),
            TALL = of(Blocks.SHORT_GRASS), BERRIES = of(Blocks.SWEET_BERRY_BUSH), WHITE_WOOL = of(Blocks.WHITE_WOOL), BROWN_WOOL = of(Blocks.BROWN_WOOL),
            HAY = of(Blocks.HAY_BLOCK), COMPOSTER = of(Blocks.COMPOSTER), LODESTONE = of(Blocks.LODESTONE), LANTERN = of(Blocks.LANTERN),
            FENCE = of(Blocks.SPRUCE_FENCE), FIRE = Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true),
            HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            OAK_LEAVES = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            SLAB = Blocks.COBBLESTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            BRICK_SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            PLANK_SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.TUFF, Blocks.CALCITE, Blocks.SAND,
            Blocks.CLAY, Blocks.DEAD_BUSH, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS,
            Blocks.STONE_BRICK_WALL, Blocks.MOSSY_STONE_BRICK_WALL, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.CRYING_OBSIDIAN,
            Blocks.CAULDRON, Blocks.COBWEB, Blocks.MOSS_CARPET, Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.STRIPPED_OAK_LOG,
            Blocks.STRIPPED_SPRUCE_LOG, Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.PODZOL, Blocks.FERN, Blocks.SHORT_GRASS, Blocks.SWEET_BERRY_BUSH,
            Blocks.WHITE_WOOL, Blocks.BROWN_WOOL, Blocks.HAY_BLOCK, Blocks.COMPOSTER, Blocks.LODESTONE, Blocks.LANTERN, Blocks.SPRUCE_FENCE,
            Blocks.CAMPFIRE, Blocks.OAK_LEAVES, Blocks.COBBLESTONE_SLAB, Blocks.STONE_BRICK_SLAB, Blocks.SPRUCE_SLAB, Blocks.STONE_BRICK_STAIRS,
            Blocks.SPRUCE_STAIRS, Blocks.MOSS_BLOCK, Blocks.GRASS_BLOCK, Blocks.DIRT_PATH, Blocks.ROOTED_DIRT);

    private static BlockState stair(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        double d = Math.hypot(u, v), q = Noise.rand01(x, z, SEED + 3);
        for (int i = g + 1; i < Math.min(col.length, g + 16); i++) col[i] = AIR;
        for (int i = g - 3; i < g; i++) if (col[i].isAir()) col[i] = DIRT;
        boolean drained = d <= drainedEdge(u, v);
        ground(x, z, u, v, d, q, drained, col, g);
        if (d <= SPRING_R + 1.5) spring(u, v, d, col, g);
        else if (bed(u, v)) riverbed(u, v, q, col, g);
        if (shrine(u, v)) shrine(u, v, col, g);
        if (graveyard(u, v)) graves(u, v, col, g);
        for (Ruin r : RUINS) if (u >= r.u0() - 1 && u <= r.u1() + 1 && v >= r.v0() - 1 && v <= r.v1() + 1) ruin(r, u, v, col, g);
        trees(u, v, drained, col, g);
        if (road(u, v)) fallen(u, v, col, g);
        fallenSide(u, v, col, g);
        if (camp(u, v)) camp(u, v, col, g);
        PLAN.apply(x, z, col);
    }

    /** 地面: 輪の中は色が抜け(粗い土・砂利・凝灰岩・白い析出・枯れ草)、外は伸び放題の草地。道は苔と砂利が混ざる。 */
    private static void ground(int x, int z, int u, int v, double d, double q, boolean drained, BlockState[] col, int g) {
        if (road(u, v) && !camp(u, v)) {
            col[g] = drained ? (q < 0.5 ? GRAVEL : COARSE) : TownDetail.path(x, z, SEED + 4);
            if (!drained && q > 0.85) col[g] = of(Blocks.MOSS_BLOCK);
            return;
        }
        if (drained) {
            // 縁へ行くほど色が戻る
            double fade = Math.max(0, Math.min(1, (d - (drainedEdge(u, v) - 5)) / 5));
            if (Noise.rand01(x, z, SEED + 5) < fade) {
                col[g] = TownDetail.grass(x, z, SEED + 6);
                return;
            }
            col[g] = q < 0.30 ? COARSE : q < 0.50 ? GRAVEL : q < 0.68 ? TUFF : q < 0.78 ? DIRT : q < 0.86 ? CALCITE : q < 0.93 ? of(Blocks.ROOTED_DIRT) : GRAVEL;
            if (Noise.rand01(x * 3, z, SEED + 7) < 0.06) col[g + 1] = DEAD_BUSH;
            return;
        }
        col[g] = TownDetail.grass(x, z, SEED + 6);
        double f = Noise.rand01(x * 7, z * 3, SEED + 8);
        if (f < 0.22) col[g + 1] = TALL;
        else if (f < 0.30) col[g + 1] = FERN;
        else if (f < 0.32) col[g + 1] = BERRIES;
        else if (f < 0.36) col[g + 1] = MOSS_CARPET;
    }

    /** 干上がった願いの泉: 崩れかけた石の縁、2 段下の底は白い析出と砂利と枯れ草、真ん中に折れた柱と泣く黒曜石。南に下りる石段。 */
    private static void spring(int u, int v, double d, BlockState[] col, int g) {
        double q = Noise.rand01(u * 5, v * 3, SEED + 9);
        if (d > SPRING_R - 0.5) {
            col[g] = BRICKS;
            boolean gap = q < 0.18;
            if (!gap) col[g + 1] = q < 0.45 ? MOSSY_BRICKS : q < 0.7 ? CRACKED : BRICKS;
            if (u == 0 && v > 0) col[g + 1] = AIR;
            return;
        }
        col[g] = AIR;
        col[g - 1] = AIR;
        col[g - 2] = q < 0.35 ? CALCITE : q < 0.65 ? GRAVEL : q < 0.85 ? TUFF : SAND;
        if (q > 0.9) col[g - 1] = DEAD_BUSH;
        // 南の石段(縁の切れ目から底へ)
        if (u == 0 && v >= 3) {
            col[g - 1] = v == SPRING_R - 1 ? stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH) : AIR;
            if (v == SPRING_R - 1) col[g - 2] = BRICKS;
        }
        if (u == 0 && v == 2) col[g - 2] = stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH);
        // 折れた柱と、泉の芯だった泣く黒曜石
        if (u == 0 && v == 0) {
            col[g - 2] = CRYING;
            col[g - 1] = CHISELED;
            col[g] = CRACKED;
            col[g + 1] = BRICK_WALL;
        }
        if (u == 1 && v == -1) col[g - 1] = BRICK_SLAB;
    }

    /** 干上がった川床(1 段下。砂利・砂・粘土・枯れ草)。 */
    private static void riverbed(int u, int v, double q, BlockState[] col, int g) {
        if (road(u, v)) return;
        for (int i = g; i < g + 3; i++) col[i] = AIR;
        col[g - 1] = q < 0.4 ? GRAVEL : q < 0.7 ? SAND : q < 0.85 ? CLAY : COARSE;
        if (q > 0.93) col[g] = DEAD_BUSH;
    }

    /** 崩れた祈り場: 石の床、崩れた柱 2 列、奥に祭壇(空の水盤)、落ちた石の板。 */
    private static void shrine(int u, int v, BlockState[] col, int g) {
        double q = Noise.rand01(u * 11, v * 7, SEED + 10);
        col[g] = q < 0.3 ? CRACKED : q < 0.5 ? MOSSY_BRICKS : BRICKS;
        for (int i = g + 1; i < g + 8; i++) col[i] = AIR;
        boolean pillar = Math.abs(u) == 5 && Math.floorMod(v + 27, 3) == 0;
        if (pillar) {
            int h = 1 + Math.floorMod(Noise.hash(u, v, SEED + 11), 5);
            for (int i = 1; i <= h; i++) col[g + i] = i == h ? (h >= 4 ? CHISELED : MOSSY_WALL) : i % 2 == 0 ? CRACKED : BRICKS;
            return;
        }
        if (u == 0 && v == -35) {
            col[g + 1] = CHISELED;
            col[g + 2] = CAULDRON;
            return;
        }
        if (Math.abs(u) <= 1 && v == -35) col[g + 1] = stair(Blocks.STONE_BRICK_STAIRS, u < 0 ? Direction.EAST : Direction.WEST);
        if (q > 0.88 && Math.abs(u) < 5) col[g + 1] = BRICK_SLAB;
        if (q > 0.97) col[g + 1] = COBWEB;
    }

    /** 墓所: 崩れた低い石垣で囲み、墓石(苔むした石の壁)と盛り土を並べる。 */
    private static void graves(int u, int v, BlockState[] col, int g) {
        double q = Noise.rand01(u * 13, v * 5, SEED + 12);
        boolean rim = u == -38 || u == -26 || v == -16 || v == -3;
        if (rim) {
            boolean gate = u == -26 && v >= -10 && v <= -9;
            if (!gate && q > 0.2) col[g + 1] = q < 0.5 ? MOSSY_WALL : BRICK_WALL;
            return;
        }
        int gu = u + 35, gv = v + 14;
        if (gu >= 0 && gu <= 7 && gv >= 0 && gv <= 9 && Math.floorMod(gu, 3) == 0 && Math.floorMod(gv, 3) == 0) {
            col[g + 1] = q < 0.6 ? MOSSY_WALL : BRICK_WALL;
            if (q < 0.15) col[g + 1] = SLAB;
        } else if (gu >= 0 && gu <= 7 && gv >= 0 && gv <= 9 && Math.floorMod(gu, 3) == 0 && Math.floorMod(gv, 3) == 1) {
            col[g] = q < 0.5 ? PODZOL : COARSE;
            if (q > 0.8) col[g + 1] = DEAD_BUSH;
        }
    }

    /** 崩れた家: 扉は無く、壁は列ごとに高さが欠け、所々に穴。屋根は一部だけ残り、落ちた板が床に散らばる。中に蜘蛛の巣と苔。 */
    private static void ruin(Ruin r, int u, int v, BlockState[] col, int g) {
        boolean foot = r.foot(u, v), edge = r.edge(u, v);
        int h = r.h();
        if (foot) for (int i = g + 1; i <= g + h + 4; i++) col[i] = AIR;
        double n = Noise.fbm((u + r.u0() * 3) / 3.0, (v + r.v0() * 5) / 3.0, 2, SEED + 13), q = Noise.rand01(u * 3 + r.u0(), v * 5 + r.v0(), SEED + 14);
        boolean corner = (u == r.u0() || u == r.u1()) && (v == r.v0() || v == r.v1());
        if (foot) col[g] = q < 0.4 ? SPRUCE : q < 0.6 ? MOSSY_COBBLE : q < 0.8 ? COARSE : COBBLE;
        if (edge) {
            // 残った壁の高さ(角の柱は残りやすい)
            int top = corner ? h - (q < 0.3 ? 2 : 0) : Math.max(1, (int) Math.round(h * (0.25 + 0.85 * n)));
            for (int i = 1; i <= Math.min(top, h); i++) {
                BlockState s;
                if (corner) s = log(i % 3 == 0 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_LOG, Direction.Axis.Y);
                else if (i == 1) s = Noise.rand01(u, v * 7 + i, SEED + 15) < 0.35 ? MOSSY_COBBLE : COBBLE;
                else s = Noise.rand01(u * 7 + i, v, SEED + 16) < 0.22 ? AIR : Noise.rand01(u, v + i * 3, SEED + 17) < 0.3 ? OAK : SPRUCE;
                col[g + i] = s;
            }
            if (r.doorway(u, v)) {
                col[g + 1] = AIR;
                col[g + 2] = AIR;
            }
            return;
        }
        if (!foot) {
            // 崩れた石と板(壁の外の 1 マス)
            if (q > 0.85) col[g + 1] = q > 0.93 ? SLAB : PLANK_SLAB;
            return;
        }
        // 残った屋根(棟は長い辺に沿う。雑音で抜ける)
        boolean ridgeU = r.u1() - r.u0() >= r.v1() - r.v0();
        int c = ridgeU ? v : u, e0 = ridgeU ? r.v0() : r.u0(), e1 = ridgeU ? r.v1() : r.u1();
        int k = Math.min(c - e0, e1 - c);
        if (n > 0.55) col[g + h + k] = Noise.rand01(u, v, SEED + 18) < 0.2 ? of(Blocks.MOSS_BLOCK) : SPRUCE;
        // 中: 落ちた屋根の板、苔、蜘蛛の巣、家具の残り
        int[] cc = r.center();
        boolean keep = u == cc[0] && v == cc[1];
        if (keep) return;
        if (q < 0.10) col[g + 1] = PLANK_SLAB;
        else if (q < 0.22) col[g + 1] = MOSS_CARPET;
        boolean nearCorner = (u == r.u0() + 1 || u == r.u1() - 1) && (v == r.v0() + 1 || v == r.v1() - 1);
        if (nearCorner) col[g + Math.max(2, h - 1)] = COBWEB;
        if (q > 0.6) TownDetail.furnish(r.u0(), r.v0(), r.u1(), r.v1(), r.door(), r.id().equals("store") ? TownDetail.Role.SHOP : TownDetail.Role.HOUSE,
                SEED + 19, u, v, col, g);
    }

    /** 木: 輪の中は葉の無い枯れ木、外は伸び放題の樫。泉・道・建物・墓所・祈り場・野営は避ける。 */
    private static void trees(int u, int v, boolean drained, BlockState[] col, int g) {
        int cell = 9, cu = Math.floorDiv(u, cell), cv = Math.floorDiv(v, cell);
        for (int a = cu - 1; a <= cu + 1; a++) for (int b = cv - 1; b <= cv + 1; b++) {
            int h = Noise.hash(a, b, SEED + 20);
            if (Math.floorMod(h >> 12, 3) == 0) continue;
            int tu = a * cell + Math.floorMod(h, cell - 2) + 1, tv = b * cell + Math.floorMod(h >> 4, cell - 2) + 1;
            double td = Math.hypot(tu, tv);
            if (td > R - 3 || td < SPRING_R + 4 || blocked(tu, tv)) continue;
            boolean dead = td <= drainedEdge(tu, tv);
            int du = u - tu, dv = v - tv, top = g + (dead ? 4 : 6) + Math.floorMod(h >> 8, 3);
            if (du == 0 && dv == 0) {
                for (int i = g + 1; i <= top; i++) col[i] = dead ? STRIPPED : log(Blocks.OAK_LOG, Direction.Axis.Y);
                continue;
            }
            if (dead) {
                // 枯れ枝(2 本)
                int bu = Math.floorMod(h >> 14, 2) == 0 ? 1 : -1;
                if (du == bu && dv == 0) col[top - 1] = log(Blocks.STRIPPED_OAK_LOG, Direction.Axis.X);
                if (du == 0 && dv == -bu) col[top - 2] = log(Blocks.STRIPPED_OAK_LOG, Direction.Axis.Z);
                continue;
            }
            for (int i = top - 2; i <= top + 1; i++) {
                double rr = i == top + 1 ? 1.5 : 2.7;
                if (du * du + dv * dv <= rr * rr && col[i].isAir() && Noise.rand01(u * 5 + i, v, SEED + 21) < 0.88) col[i] = OAK_LEAVES;
            }
        }
    }

    private static boolean blocked(int u, int v) {
        for (int du = -2; du <= 2; du++) for (int dv = -2; dv <= 2; dv++) {
            int a = u + du, b = v + dv;
            if (road(a, b) || bed(a, b) || shrine(a, b) || graveyard(a, b) || camp(a, b)) return true;
            for (Ruin r : RUINS) if (a >= r.u0() - 1 && a <= r.u1() + 1 && b >= r.v0() - 1 && b <= r.v1() + 1) return true;
        }
        return false;
    }

    /** 道を塞ぐ倒れた木(横倒しの幹と、根元の枯れた葉の残り)。1 段なので越えられる。 */
    private static void fallen(int u, int v, BlockState[] col, int g) {
        if (v == 22 && Math.abs(u) <= 1) col[g + 1] = log(Blocks.OAK_LOG, Direction.Axis.X);
        if (v == 12 && Math.abs(u) <= 1) col[g + 1] = log(Blocks.SPRUCE_LOG, Direction.Axis.X);
    }

    private static void fallenSide(int u, int v, BlockState[] col, int g) {
        if (v == 22 && u >= 2 && u <= 6) col[g + 1] = log(Blocks.OAK_LOG, Direction.Axis.X);
        if (v == 22 && u == 7) col[g + 1] = OAK_LEAVES;
        if (v == 12 && u <= -2 && u >= -5) col[g + 1] = log(Blocks.SPRUCE_LOG, Direction.Axis.X);
    }

    /** 調査の野営: 天幕 2 つ(白と茶の布)、焚き火、机と椅子と本、木箱、灯り、転移地点。 */
    private static void camp(int u, int v, BlockState[] col, int g) {
        if (v >= 29 && Math.abs(u) > 1) col[g] = Noise.rand01(u, v, SEED + 22) < 0.5 ? COARSE : of(Blocks.DIRT_PATH);
        if (u == LODE_U && v == LODE_V) col[g + 1] = LODESTONE;
        if (u == 4 && v == 38) col[g + 1] = FIRE;
        if (u == 4 && v == 35) {
            col[g + 1] = TownDetail.hc("spruce_table", "shape", "single");
            col[g + 2] = TownDetail.hc("stackable_book", "books", "3");
        }
        if (u == 5 && v == 35) col[g + 1] = TownDetail.hc("spruce_chair", "facing", "west");
        if ((u == -6 || u == 13) && v == 30) {
            col[g + 1] = FENCE;
            col[g + 2] = FENCE;
            col[g + 3] = LANTERN;
        }
        if (u == -13 && v >= 36 && v <= 37) col[g + 1] = COMPOSTER;
        if (u == -13 && v == 36) col[g + 2] = COMPOSTER;
    }

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }
}
