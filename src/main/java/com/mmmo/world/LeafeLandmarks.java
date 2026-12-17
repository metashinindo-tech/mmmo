package com.mmmo.world;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * リーフェ平原の名所 8(P4。発見地点。純関数。依頼者の決定 2026-11-14: 名所 8 を空いた所へ。作りはエルダの名所に揃える)。
 * 崩れた大風車・風の門岩・古戦場の剣の丘・丘の一本木・巨石の卓・沈んだ鐘楼・星見の台・鷲の岩。主題は「風と麦の平原」と、昔の戦と人の暮らしの跡。
 * 形は自作(特定の作品の写しではない)。場所は GameTest で拠点・道・狩場の中心・祭壇・地下砦・洞窟から離れた平らな所を探した。
 * 土台の高さは中心の地面(WorldShape.height)で、初めて描く時に1回だけ測る。
 */
public final class LeafeLandmarks {

    public enum Kind { WINDMILL, ARCH, BATTLEFIELD, LONE_TREE, DOLMEN, BELL, STARGAZER, EAGLE }

    /** @param r 描く範囲の半径(木を避ける範囲 = r + 4) */
    public record Landmark(String id, Kind kind, int x, int z, int r) {
        public boolean covers(int px, int pz) {
            return Math.abs(px - x) <= r && Math.abs(pz - z) <= r;
        }
    }

    public static final List<Landmark> ALL = List.of(
            new Landmark("broken_windmill", Kind.WINDMILL, -200, 250, 16),
            new Landmark("wind_arch", Kind.ARCH, -604, -250, 16),
            new Landmark("sword_hill", Kind.BATTLEFIELD, 116, -166, 18),
            new Landmark("lone_oak", Kind.LONE_TREE, -102, 612, 16),
            new Landmark("stone_table", Kind.DOLMEN, 400, -100, 12),
            new Landmark("sunken_belfry", Kind.BELL, -100, -450, 16),
            new Landmark("star_terrace", Kind.STARGAZER, 700, -142, 14),
            new Landmark("eagle_rock", Kind.EAGLE, -300, -372, 12));

    /** 風車の塔の半径と高さ、門岩の脚の u と頂の高さ、鐘楼の池の半径、星見の台の半径と高さ、鷲の岩の高さ。 */
    public static final double MILL_R = 4.2, POND_R = 9.5, TERRACE_R = 7.5;
    public static final int MILL_H = 14, ARCH_LEG = 8, ARCH_TOP = 12, TERRACE_H = 3, EAGLE_H = 18, TREE_H = 12;

    private static final int SEED = WorldShape.SEED + 4500;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), ANDESITE = Blocks.ANDESITE.defaultBlockState(),
            TUFF = Blocks.TUFF.defaultBlockState(), COBBLE = Blocks.COBBLESTONE.defaultBlockState(), MOSSY_COBBLE = Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
            BRICKS = Blocks.STONE_BRICKS.defaultBlockState(), MOSSY_BRICKS = Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), CRACKED = Blocks.CRACKED_STONE_BRICKS.defaultBlockState(),
            CHISELED = Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), SMOOTH = Blocks.SMOOTH_STONE.defaultBlockState(), WALL = Blocks.COBBLESTONE_WALL.defaultBlockState(),
            GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(), COARSE = Blocks.COARSE_DIRT.defaultBlockState(),
            GRAVEL = Blocks.GRAVEL.defaultBlockState(), MOSS = Blocks.MOSS_BLOCK.defaultBlockState(), SHORT_GRASS = Blocks.SHORT_GRASS.defaultBlockState(),
            PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState(), FENCE = Blocks.SPRUCE_FENCE.defaultBlockState(), DARK_PLANKS = Blocks.DARK_OAK_PLANKS.defaultBlockState(),
            LOG = Blocks.SPRUCE_LOG.defaultBlockState(), LOG_X = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            LOG_Z = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z), WOOL = Blocks.WHITE_WOOL.defaultBlockState(),
            RED_WOOL = Blocks.RED_WOOL.defaultBlockState(), BARS = Blocks.IRON_BARS.defaultBlockState(), IRON = Blocks.IRON_BLOCK.defaultBlockState(),
            GOLD = Blocks.GOLD_BLOCK.defaultBlockState(), SKULL = Blocks.SKELETON_SKULL.defaultBlockState(), OAK_LOG = Blocks.OAK_LOG.defaultBlockState(),
            OAK_WOOD = Blocks.OAK_WOOD.defaultBlockState(), LEAVES = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            DANDELION = Blocks.DANDELION.defaultBlockState(), POPPY = Blocks.POPPY.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(),
            CLAY = Blocks.CLAY.defaultBlockState(), SAND = Blocks.SAND.defaultBlockState(), LILY = Blocks.LILY_PAD.defaultBlockState(), BELL = Blocks.BELL.defaultBlockState(),
            QUARTZ_PILLAR = Blocks.QUARTZ_PILLAR.defaultBlockState(), LODESTONE = Blocks.LODESTONE.defaultBlockState(), CLUSTER = Blocks.AMETHYST_CLUSTER.defaultBlockState(),
            HAY = Blocks.HAY_BLOCK.defaultBlockState(), LANTERN = Blocks.LANTERN.defaultBlockState(), BONE = Blocks.BONE_BLOCK.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.ANDESITE, Blocks.TUFF, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS,
            Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.COBBLESTONE_WALL, Blocks.GRASS_BLOCK,
            Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.MOSS_BLOCK, Blocks.SHORT_GRASS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE, Blocks.DARK_OAK_PLANKS,
            Blocks.SPRUCE_LOG, Blocks.WHITE_WOOL, Blocks.RED_WOOL, Blocks.IRON_BARS, Blocks.IRON_BLOCK, Blocks.GOLD_BLOCK, Blocks.SKELETON_SKULL, Blocks.OAK_LOG,
            Blocks.OAK_WOOD, Blocks.OAK_LEAVES, Blocks.DANDELION, Blocks.POPPY, Blocks.WATER, Blocks.CLAY, Blocks.SAND, Blocks.LILY_PAD, Blocks.BELL,
            Blocks.QUARTZ_PILLAR, Blocks.LODESTONE, Blocks.AMETHYST_CLUSTER, Blocks.HAY_BLOCK, Blocks.LANTERN, Blocks.BONE_BLOCK);

    private LeafeLandmarks() {}

    private static final class Ground {
        static final int[] Y = new int[ALL.size()];

        static {
            for (int i = 0; i < ALL.size(); i++) Y[i] = WorldShape.height(ALL.get(i).x(), ALL.get(i).z());
        }
    }

    /** 名所の土台(地面の一番上のブロック)の高さ。 */
    public static int baseY(Landmark l) {
        return Ground.Y[ALL.indexOf(l)];
    }

    /** 発見の場所(真ん中)。 */
    public static int[] center(Landmark l) {
        return new int[] {l.x(), l.z()};
    }

    @org.jetbrains.annotations.Nullable
    public static Landmark byId(String id) {
        for (Landmark l : ALL) if (l.id().equals(id)) return l;
        return null;
    }

    public static boolean clearOfTrees(double x, double z) {
        for (Landmark l : ALL) if (Math.abs(x - l.x()) <= l.r() + 4 && Math.abs(z - l.z()) <= l.r() + 4) return true;
        return false;
    }

    // ---- 描く

    /** 列 (x, z) に名所を描く。地面の一番上 h。描いたら true(道・木・草花を足さない)。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        for (int i = 0; i < ALL.size(); i++) {
            Landmark l = ALL.get(i);
            if (!l.covers(x, z)) continue;
            int u = x - l.x(), v = z - l.z(), b = Ground.Y[i];
            double d = Math.hypot(u, v);
            if (d >= l.r()) return false;
            int g = flatten(col, h, b, d, l.r());
            switch (l.kind()) {
                case WINDMILL -> windmill(u, v, d, x, z, col, g);
                case ARCH -> arch(u, v, d, x, z, col, g);
                case BATTLEFIELD -> battlefield(u, v, d, x, z, col, g);
                case LONE_TREE -> loneTree(u, v, d, x, z, col, g);
                case DOLMEN -> dolmen(u, v, d, x, z, col, g);
                case BELL -> belfry(u, v, d, x, z, col, g);
                case STARGAZER -> terrace(u, v, d, x, z, col, g);
                case EAGLE -> eagle(u, v, d, x, z, col, g);
            }
            return true;
        }
        return false;
    }

    private static void set(BlockState[] col, int y, BlockState s) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = s;
    }

    private static BlockState get(BlockState[] col, int y) {
        int i = y - WorldShape.MIN_Y;
        return i >= 0 && i < col.length ? col[i] : AIR;
    }

    private static double r01(int x, int z, int k) {
        return Noise.rand01(x, z, SEED + k);
    }

    /** 半径 r − 5 までは高さ b、縁までなめらかに元の地面へ。新しい地面の高さ。 */
    private static int flatten(BlockState[] col, int h, int b, double d, int r) {
        double t = Math.max(0, Math.min(1, (d - (r - 5)) / 5.0));
        t = t * t * (3 - 2 * t);
        int ny = (int) Math.round(b + (h - b) * t);
        for (int y = Math.min(h, ny) - 3; y < ny; y++) set(col, y, y < ny - 3 ? STONE : DIRT);
        set(col, ny, GRASS);
        for (int y = ny + 1; y <= Math.max(h, ny) + 40; y++) if (!get(col, y).isAir()) set(col, y, AIR);
        return ny;
    }

    private static BlockState rock(int x, int y, int z) {
        double r = Noise.rand01(x * 3 + y, z, SEED + 2);
        return r < 0.3 ? ANDESITE : r < 0.45 ? TUFF : r < 0.55 ? MOSSY_COBBLE : STONE;
    }

    private static BlockState oldStone(int x, int y, int z) {
        double r = Noise.rand01(x * 7 + y, z * 3 - y, SEED + 3);
        return r < 0.25 ? MOSSY_BRICKS : r < 0.4 ? CRACKED : r < 0.5 ? COBBLE : BRICKS;
    }

    private static void flora(BlockState[] col, int g, int x, int z, double p) {
        if (!get(col, g + 1).isAir() || !get(col, g).is(Blocks.GRASS_BLOCK)) return;
        double r = r01(x, z, 9);
        if (r < p * 0.75) set(col, g + 1, SHORT_GRASS);
        else if (r < p) set(col, g + 1, r01(x, z, 10) < 0.5 ? DANDELION : POPPY);
    }

    // ---- 崩れた大風車: 石の円い塔(南に戸口)、崩れた屋根、北の面に残った羽根 1 枚、地面に落ちた羽根 2 枚と石臼

    private static void windmill(int u, int v, double d, int x, int z, BlockState[] col, int g) {
        if (d < MILL_R + 0.5) {
            boolean wall = d > MILL_R - 1.0;
            set(col, g, wall ? COBBLE : PLANKS);
            if (wall) {
                int top = g + MILL_H - (int) Math.round(3 * Math.max(0, Noise.fbm(u / 2.0, v / 2.0, 1, SEED + 11)) + (u > 0 && v < 0 ? 4 : 0));
                for (int y = g + 1; y <= top; y++) set(col, y, oldStone(x, y, z));
                if (Math.abs(u) <= 0 && v > 0) for (int y = g + 1; y <= g + 3; y++) set(col, y, AIR);              // 戸口(南)
                if ((Math.abs(u) <= 0 || Math.abs(v) <= 0) && Math.floorMod(top, 1) == 0) set(col, g + 8, AIR);    // 窓
            } else if (d < 1.2) set(col, g + 1, SMOOTH);                                                          // 中の石臼
            // 崩れた屋根(西の半分だけ残る円錐)
            if (u <= 0) for (int k = 0; k < 4; k++) if (d < MILL_R + 0.5 - k) set(col, g + MILL_H + 1 + k, k == 3 ? DARK_PLANKS : PLANKS);
            return;
        }
        // 北の面に残った羽根(縦の格子と白い帆)。軸は塔の北の高さ 10
        int ay = g + 10;
        if (v == -5 && Math.abs(u) <= 0) set(col, ay, LOG_Z);
        if (v == -6 && Math.abs(u) <= 1) {
            for (int k = 1; k <= 9; k++) {
                int y = ay + k;
                if (u == 0) set(col, y, FENCE);
                else if (k > 2) set(col, y, u > 0 ? WOOL : FENCE);
            }
            for (int k = 1; k <= 4; k++) if (u == 0) set(col, ay - k, FENCE);
        }
        // 地面に落ちた羽根 2 枚(東と南西)
        if (v >= 2 && v <= 3 && u >= 6 && u <= 13) set(col, g + 1, u % 3 == 0 ? LOG_X : (v == 3 ? WOOL : FENCE));
        if (u >= -11 && u <= -5 && v >= 6 && v <= 7) set(col, g + 1, u % 3 == 0 ? LOG_X : (v == 7 && u > -9 ? WOOL : FENCE));
        // 外の石臼(円い平石)と麦わらの山
        if (Math.hypot(u + 7, v + 3) < 1.6) set(col, g + 1, SMOOTH);
        if (Math.hypot(u - 6, v + 6) < 1.5) set(col, g + 1, HAY);
        flora(col, g, x, z, 0.25);
    }

    // ---- 風の門岩: 東西の 2 本の脚と、風に削られた弧の天井(下を歩いてくぐれる)

    private static void arch(int u, int v, double d, int x, int z, BlockState[] col, int g) {
        double depth = 3.2 + 0.8 * Noise.fbm(u / 3.0, 0.5, 1, SEED + 21);
        if (Math.abs(v) <= depth) {
            double au = Math.abs(u);
            if (au <= ARCH_LEG + 2.5) {
                // 弧: 脚の外は地面から、内は下の縁(半円)から上へ
                double inner = ARCH_LEG - 2.5;
                int bottom = au >= inner ? g + 1 : g + 1 + (int) Math.round((ARCH_TOP - 3) * Math.sqrt(Math.max(0, 1 - (au / inner) * (au / inner))));
                int top = g + ARCH_TOP + (int) Math.round(1.5 * Noise.fbm(u / 2.5, v / 2.5, 1, SEED + 22)) - (int) Math.round(Math.max(0, au - ARCH_LEG) * 2);
                for (int y = bottom; y <= top; y++) set(col, y, rock(x, y, z));
                if (top > bottom && r01(x, z, 23) < 0.6) set(col, top, r01(x, z, 24) < 0.5 ? GRASS : MOSS);
                return;
            }
        }
        // 足元の落石と、風になびく草
        if (r01(x, z, 25) < 0.02) set(col, g + 1, rock(x, g + 1, z));
        else flora(col, g, x, z, 0.3);
    }

    // ---- 古戦場の剣の丘: 低い丘に突き立つ錆びた剣、折れた旗竿、頭骨。頂に大きな剣の碑

    private static void battlefield(int u, int v, double d, int x, int z, BlockState[] col, int g) {
        int rise = (int) Math.round(3 * Math.max(0, 1 - (d / 13) * (d / 13)));
        for (int y = g + 1; y <= g + rise; y++) set(col, y, y == g + rise ? GRASS : DIRT);
        int top = g + rise;
        if (r01(x, z, 31) < 0.25) set(col, top, COARSE);
        // 頂の碑(鉄の刃・金の鍔)
        if (u == 0 && v == 0) {
            for (int y = top + 1; y <= top + 2; y++) set(col, y, COBBLE);
            for (int y = top + 3; y <= top + 7; y++) set(col, y, IRON);
            set(col, top + 8, GOLD);
            set(col, top + 9, IRON);
            return;
        }
        if (Math.abs(u) + Math.abs(v) == 1) {
            set(col, top + 1, COBBLE);
            set(col, top + 7, u != 0 ? GOLD : AIR);
            return;
        }
        // 錆びた剣(鉄格子の刃と石の柄)
        if (d > 3 && d < 15 && r01(x, z, 32) < 0.05) {
            set(col, top + 1, BARS);
            set(col, top + 2, BARS);
            set(col, top + 3, WALL);
            return;
        }
        // 折れた旗竿(柵と赤い布)
        if (d > 5 && d < 14 && r01(x, z, 33) < 0.012) {
            for (int y = top + 1; y <= top + 4; y++) set(col, y, FENCE);
            set(col, top + 3, RED_WOOL);
            return;
        }
        if (d > 4 && r01(x, z, 34) < 0.01) set(col, top + 1, SKULL);
        else flora(col, top, x, z, 0.2);
    }

    // ---- 丘の一本木: 小さな丘の上の大きな樫(太い幹・張り出す枝・大きな丸い樹冠)と、根元の花

    private static void loneTree(int u, int v, double d, int x, int z, BlockState[] col, int g) {
        int rise = (int) Math.round(3 * Math.max(0, 1 - (d / 12) * (d / 12)));
        for (int y = g + 1; y <= g + rise; y++) set(col, y, y == g + rise ? GRASS : DIRT);
        int top = g + rise;
        if (d < 2.3) {
            for (int y = top + 1; y <= top + TREE_H; y++) set(col, y, d > 1.4 ? OAK_WOOD : OAK_LOG);
        }
        // 枝 4 本(斜めに上へ)
        for (int k = 0; k < 4; k++) {
            double a = k * Math.PI / 2 + 0.4, along = u * Math.cos(a) + v * Math.sin(a), side = Math.abs(-u * Math.sin(a) + v * Math.cos(a));
            if (along > 1.5 && along < 6.5 && side < 0.8) set(col, top + TREE_H - 4 + (int) Math.round(along * 0.6), OAK_WOOD);
        }
        // 樹冠(上の丸い塊。下が平らに近い)
        int cy = top + TREE_H + 1;
        for (int y = cy - 3; y <= cy + 5; y++) {
            double dy = (y - cy) / (y < cy ? 0.6 : 1.0);
            double rr = 8 * (1 + 0.12 * Noise.fbm((x + y) / 3.0, (z - y) / 3.0, 2, SEED + 41));
            if (Math.hypot(d, dy) <= rr && get(col, y).isAir()) set(col, y, LEAVES);
        }
        if (d > 2.5 && d < 7 && r01(x, z, 42) < 0.3 && get(col, top + 1).isAir()) set(col, top + 1, r01(x, z, 43) < 0.5 ? DANDELION : POPPY);
        else if (d >= 7) flora(col, top, x, z, 0.3);
    }

    // ---- 巨石の卓: 2 本の立石に乗る大きな平石、周りの小さな石の輪

    private static void dolmen(int u, int v, double d, int x, int z, BlockState[] col, int g) {
        if ((Math.abs(u + 3) <= 1 || Math.abs(u - 3) <= 1) && Math.abs(v) <= 1) {
            for (int y = g + 1; y <= g + 4; y++) set(col, y, rock(x, y, z));
        }
        if (Math.abs(u) <= 5 && Math.abs(v) <= 2 && !(Math.abs(u) == 5 && Math.abs(v) == 2)) {
            set(col, g + 5, rock(x, g + 5, z));
            if (Math.abs(u) <= 4 && Math.abs(v) <= 1) set(col, g + 6, r01(x, z, 51) < 0.4 ? MOSS : rock(x, g + 6, z));
            return;
        }
        double ang = Math.atan2(v, u);
        int k = (int) Math.round((ang + Math.PI) / (Math.PI * 2) * 9) % 9;
        double pa = k * Math.PI * 2 / 9 - Math.PI;
        if (Math.abs(d - 9) < 0.8 && Math.abs(ang - pa) * d < 0.8) {
            for (int y = g + 1; y <= g + 1 + (k % 2); y++) set(col, y, rock(x, y, z));
            return;
        }
        if (d < 3 && r01(x, z, 52) < 0.3) set(col, g, GRAVEL);
        else flora(col, g, x, z, 0.25);
    }

    // ---- 沈んだ鐘楼: 丸い池の真ん中に、石の塔の上半分が水から出ている。上の吹き抜けに鐘

    private static void belfry(int u, int v, double d, int x, int z, BlockState[] col, int g) {
        if (d < POND_R) {
            int bottom = g - 3;
            set(col, bottom - 1, CLAY);
            for (int y = bottom; y <= g; y++) set(col, y, WATER);
            int au = Math.abs(u), av = Math.abs(v);
            if (au <= 2 && av <= 2) {
                boolean wall = au == 2 || av == 2;
                int top = g + 9;
                for (int y = bottom; y <= top; y++) if (wall) set(col, y, oldStone(x, y, z));
                if (!wall) set(col, g + 1, BRICKS);                               // 中の床(水の上)
                if (wall && (au <= 0 || av <= 0) && au + av == 2) for (int y = g + 6; y <= g + 8; y++) set(col, y, AIR);     // 鐘の窓
                if (au == 2 && av == 2) for (int y = top + 1; y <= top + 3; y++) set(col, y, oldStone(x, y, z));          // 四隅の柱
                if (au <= 2 && av <= 2) set(col, top + 4, au == 2 || av == 2 ? oldStone(x, top + 4, z) : CHISELED);
                if (u == 0 && v == 0) {
                    set(col, top + 3, BELL.setValue(net.minecraft.world.level.block.BellBlock.ATTACHMENT, net.minecraft.world.level.block.state.properties.BellAttachType.CEILING));
                    set(col, top, AIR);
                }
                if (!wall) for (int y = g + 2; y < top; y++) set(col, y, AIR);
                return;
            }
            if (r01(x, z, 61) < 0.1) set(col, g + 1, LILY);
            // 水から出た崩れ石
            if (r01(x, z, 62) < 0.03) set(col, g + 1, oldStone(x, g + 1, z));
            return;
        }
        if (d < POND_R + 1.2) set(col, g, SAND);
        else flora(col, g, x, z, 0.3);
    }

    // ---- 星見の台: 石の円い台(南に段)、縁の石英の柱 8(上に金)、真ん中に星を指す石と結晶

    private static void terrace(int u, int v, double d, int x, int z, BlockState[] col, int g) {
        if (d < TERRACE_R) {
            for (int y = g + 1; y <= g + TERRACE_H; y++) set(col, y, d > TERRACE_R - 1.2 ? oldStone(x, y, z) : BRICKS);
            int top = g + TERRACE_H;
            set(col, top, d < 2 ? SMOOTH : ((int) Math.floor(d) % 2 == 0 ? BRICKS : CHISELED));
            double ang = Math.atan2(v, u);
            int k = (int) Math.round((ang + Math.PI) / (Math.PI * 2) * 8) % 8;
            double pa = k * Math.PI * 2 / 8 - Math.PI;
            if (Math.abs(d - (TERRACE_R - 1.5)) < 0.7 && Math.abs(ang - pa) * d < 0.7 && !(v > 0 && Math.abs(u) <= 1)) {
                int ph = k % 3 == 0 ? 3 : 5;
                for (int y = top + 1; y <= top + ph; y++) set(col, y, QUARTZ_PILLAR);
                if (ph == 5) set(col, top + ph + 1, GOLD);
            }
            if (u == 0 && v == 0) {
                set(col, top + 1, LODESTONE);
                set(col, top + 2, CLUSTER);
            }
            if (Math.abs(u) == 2 && Math.abs(v) == 2) set(col, top + 1, LANTERN);
            return;
        }
        // 南の段(台の縁から地面へ)
        if (v > 0 && Math.abs(u) <= 1 && d < TERRACE_R + TERRACE_H) {
            int step = TERRACE_H - (int) Math.floor(d - TERRACE_R + 1);
            for (int y = g + 1; y <= g + Math.max(0, step); y++) set(col, y, BRICKS);
            return;
        }
        flora(col, g, x, z, 0.25);
    }

    // ---- 鷲の岩: 細く高い岩の柱(上ほど細い)と、てっぺんの大きな巣(枝・干し草・白い羽根と骨)

    private static void eagle(int u, int v, double d, int x, int z, BlockState[] col, int g) {
        for (int k = 0; k <= EAGLE_H; k++) {
            double rr = 3.6 - 1.6 * k / EAGLE_H + 0.5 * Noise.fbm((x + k) / 2.5, (z - k) / 2.5, 1, SEED + 71);
            if (d < rr) set(col, g + k, rock(x, g + k, z));
        }
        int top = g + EAGLE_H;
        if (d < 3.2) {
            set(col, top + 1, d > 2.2 ? LOG : HAY);
            if (d > 2.2 && r01(x, z, 72) < 0.6) set(col, top + 2, FENCE);
            if (d < 1.2 && r01(x, z, 73) < 0.5) set(col, top + 2, r01(x, z, 74) < 0.5 ? WOOL : BONE);
            return;
        }
        // 足元の落石
        if (d < 7 && r01(x, z, 75) < 0.06) set(col, g + 1, rock(x, g + 1, z));
        else flora(col, g, x, z, 0.25);
    }
}
