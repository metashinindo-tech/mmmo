package com.mmmo.world;

import com.mmmo.world.EldaAltars.Altar;
import com.mmmo.world.EldaAltars.Kind;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * リーフェ平原のボス祭壇 3(P4。純関数。配置: 依頼者の承認 2026-11-14。道と重ならないよう少し動かした)。作りはエルダの祭壇(EldaAltars)に揃える。
 * 平原狼の主 = 風の岩丘(平原から盛り上がった丘の上の平ら、風に穿たれた立石の輪、北に風の門)、
 * 角猪の主 = 石英の根こそぎ林(林を倒して開けた所。根の付いたまま倒れた木、地面を割って生える石英の群れ、東に泥の浴び場)、
 * 草原スライムの主 = 陽の池(丸い花の野を池の輪が囲み、四方に飛び石の橋。北に陽の結晶を咲かせた大きな花)。
 * 祭壇(捧げ物を使う所)は altar()、ボスが出る所は bossSpot()。土台の高さは中心の地面を初めて使う時に測る。
 */
public final class LeafeAltars {

    public static final Altar WIND_HILL = new Altar("wind_hill_altar", Kind.HILL, "plains_wolf_lord", -650, 70, 34);
    public static final Altar QUARTZ_GROVE = new Altar("quartz_grove_altar", Kind.GROVE, "horned_boar_lord", 520, -250, 34);
    public static final Altar SUN_POND = new Altar("sun_pond_altar", Kind.POND, "meadow_slime_lord", -300, 380, 34);
    public static final List<Altar> ALL = List.of(WIND_HILL, QUARTZ_GROVE, SUN_POND);

    /** 丘の高さ(周りの地面から)、立石の輪の半径、池の輪の内と外の半径。 */
    public static final int HILL_RISE = 5;
    public static final double STONES_R = 18.5, POND_IN = 21.5, POND_OUT = 26;

    private static final int SEED = WorldShape.SEED + 4300;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), ANDESITE = Blocks.ANDESITE.defaultBlockState(),
            POLISHED = Blocks.POLISHED_ANDESITE.defaultBlockState(), COBBLE = Blocks.COBBLESTONE.defaultBlockState(), MOSSY_COBBLE = Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
            TUFF = Blocks.TUFF.defaultBlockState(), CALCITE = Blocks.CALCITE.defaultBlockState(), CHISELED = Blocks.CHISELED_STONE_BRICKS.defaultBlockState(),
            GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(), COARSE = Blocks.COARSE_DIRT.defaultBlockState(),
            GRAVEL = Blocks.GRAVEL.defaultBlockState(), PODZOL = Blocks.PODZOL.defaultBlockState(), MUD = Blocks.MUD.defaultBlockState(),
            ROOTED = Blocks.ROOTED_DIRT.defaultBlockState(), ROOTS = Blocks.MANGROVE_ROOTS.defaultBlockState(), MOSS = Blocks.MOSS_BLOCK.defaultBlockState(),
            MOSS_CARPET = Blocks.MOSS_CARPET.defaultBlockState(), SHORT_GRASS = Blocks.SHORT_GRASS.defaultBlockState(), FERN = Blocks.FERN.defaultBlockState(),
            OAK_LOG = Blocks.OAK_LOG.defaultBlockState(), LOG_X = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            LOG_Z = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z),
            QUARTZ = Blocks.QUARTZ_BLOCK.defaultBlockState(), PILLAR = Blocks.QUARTZ_PILLAR.defaultBlockState(), CLUSTER = Blocks.AMETHYST_CLUSTER.defaultBlockState(),
            WATER = Blocks.WATER.defaultBlockState(), LILY = Blocks.LILY_PAD.defaultBlockState(), SAND = Blocks.SAND.defaultBlockState(), CLAY = Blocks.CLAY.defaultBlockState(),
            PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState(), SLIME = Blocks.SLIME_BLOCK.defaultBlockState(), SHROOMLIGHT = Blocks.SHROOMLIGHT.defaultBlockState(),
            YELLOW = Blocks.YELLOW_WOOL.defaultBlockState(), WHITE = Blocks.WHITE_WOOL.defaultBlockState(), STEM = Blocks.GREEN_WOOL.defaultBlockState(),
            DANDELION = Blocks.DANDELION.defaultBlockState(), OXEYE = Blocks.OXEYE_DAISY.defaultBlockState(), CORNFLOWER = Blocks.CORNFLOWER.defaultBlockState(),
            LANTERN = Blocks.LANTERN.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE,
            Blocks.TUFF, Blocks.CALCITE, Blocks.CHISELED_STONE_BRICKS, Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.PODZOL, Blocks.MUD,
            Blocks.ROOTED_DIRT, Blocks.MANGROVE_ROOTS, Blocks.MOSS_BLOCK, Blocks.MOSS_CARPET, Blocks.SHORT_GRASS, Blocks.FERN, Blocks.OAK_LOG, Blocks.QUARTZ_BLOCK,
            Blocks.QUARTZ_PILLAR, Blocks.AMETHYST_CLUSTER, Blocks.WATER, Blocks.LILY_PAD, Blocks.SAND, Blocks.CLAY, Blocks.SPRUCE_PLANKS, Blocks.SLIME_BLOCK,
            Blocks.SHROOMLIGHT, Blocks.YELLOW_WOOL, Blocks.WHITE_WOOL, Blocks.GREEN_WOOL, Blocks.DANDELION, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.LANTERN);

    private LeafeAltars() {}

    private static final class Ground {
        static final int[] Y = new int[ALL.size()];

        static {
            for (int i = 0; i < ALL.size(); i++) Y[i] = WorldShape.height(ALL.get(i).x(), ALL.get(i).z());
        }
    }

    public static boolean has(Altar a) {
        return ALL.contains(a);
    }

    /** 土台(広場の床の一番上のブロック)の高さ。丘は持ち上げた床。 */
    public static int floorY(Altar a) {
        return Monuments.altarFloor(Ground.Y[ALL.indexOf(a)]);   // 武器の建造物の祭壇(2026-12-07): 丘は無い
    }

    /** 祭壇の場所(捧げ物を使う所。x, 立つ高さ, z)。 */
    public static int[] altar(Altar a) {
        return new int[] {a.x(), floorY(a) + 1, a.z() + EldaAltars.ALTAR_SOUTH};
    }

    /** ボスが出る所(広場の真ん中の少し北か南。祭壇の反対側)。 */
    public static int[] bossSpot(Altar a) {
        return new int[] {a.x(), floorY(a) + 1, a.z() + EldaAltars.BOSS_V};
    }

    @org.jetbrains.annotations.Nullable
    public static Altar byId(String id) {
        for (Altar a : ALL) if (a.id().equals(id)) return a;
        return null;
    }

    /** 木を生やさない所。高さを測らない。 */
    public static boolean clearOfTrees(double x, double z) {
        for (Altar a : ALL) if (Math.abs(x - a.x()) <= a.r() + 4 && Math.abs(z - a.z()) <= a.r() + 4) return true;
        return false;
    }

    // ---- 描く

    /** 列 (x, z) に祭壇を描く。地面の一番上 h。描いたら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        for (int i = 0; i < ALL.size(); i++) {
            Altar a = ALL.get(i);
            if (!a.covers(x, z)) continue;
            int u = x - a.x(), v = z - a.z(), b = Ground.Y[i];
            double d = Math.hypot(u, v);
            if (d >= a.r()) return false;
            Monuments.altar(a.id(), a.x(), a.z(), a.r(), u, v, d, x, z, col, h, b);   // 武器の建造物の祭壇(2026-12-07)。前の形(hill など)は使わない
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

    /** 地面を高さ ny へならす(上は空気、一番上は top、間は土か石)。 */
    private static void level(BlockState[] col, int h, int ny, BlockState top) {
        for (int y = Math.min(h, ny) - 3; y < ny; y++) set(col, y, y < ny - 3 ? STONE : DIRT);
        set(col, ny, top);
        for (int y = ny + 1; y <= Math.max(h, ny) + 48 && y < WorldShape.MIN_Y + WorldShape.HEIGHT; y++) if (!get(col, y).isAir()) set(col, y, AIR);
    }

    /** 半径 FLOOR_R までは高さ f、BLEND_R まではなめらかに元の地面へ。新しい地面の高さ。 */
    private static int flatten(BlockState[] col, int h, int f, double d, BlockState top) {
        double t = d <= EldaAltars.FLOOR_R ? 0 : Math.min(1, (d - EldaAltars.FLOOR_R) / (EldaAltars.BLEND_R - EldaAltars.FLOOR_R));
        t = t * t * (3 - 2 * t);
        int ny = (int) Math.round(f + (h - f) * t);
        level(col, h, ny, top);
        return ny;
    }

    private static BlockState rock(int x, int y, int z) {
        double r = Noise.rand01(x * 3 + y, z, SEED + 2);
        return r < 0.3 ? ANDESITE : r < 0.45 ? TUFF : r < 0.55 ? MOSSY_COBBLE : STONE;
    }

    private static void flora(BlockState[] col, int g, int x, int z, double p) {
        if (!get(col, g + 1).isAir() || !get(col, g).is(Blocks.GRASS_BLOCK)) return;
        double r = r01(x, z, 9);
        if (r < p * 0.7) set(col, g + 1, SHORT_GRASS);
        else if (r < p) set(col, g + 1, r01(x, z, 10) < 0.5 ? DANDELION : OXEYE);
    }

    // ---- 風の岩丘(平原狼の主)

    private static void hill(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int f = b + HILL_RISE;
        // 丘の裾は岩肌の混じる急な斜面(雑音で出入り)
        double edge = EldaAltars.FLOOR_R + 1.5 + 2 * Noise.fbm(u / 6.0, v / 6.0, 2, SEED + 11);
        if (d > edge) {
            double t = Math.min(1, (d - edge) / (EldaAltars.BLEND_R + 2 - edge));
            t = t * t * (3 - 2 * t);
            int ny = (int) Math.round(f + (h - f) * t);
            boolean steep = t < 0.45;
            level(col, h, ny, steep && r01(x, z, 12) < 0.55 ? rock(x, ny, z) : GRASS);
            if (steep) for (int y = ny - 3; y < ny; y++) set(col, y, rock(x, y, z));
            flora(col, ny, x, z, 0.15);
            return;
        }
        double r = r01(x, z, 13);
        level(col, h, f, r < 0.12 ? COARSE : r < 0.18 ? GRAVEL : GRASS);
        for (int y = f - 4; y < f; y++) set(col, y, y < f - 1 ? STONE : DIRT);
        // 立石の輪(風に穿たれた穴。北の風の門の所と南の祭壇の前は空ける)
        double ang = Math.atan2(v, u);
        int k = (int) Math.round((ang + Math.PI) / (Math.PI * 2) * 11) % 11;
        double pa = k * Math.PI * 2 / 11 - Math.PI;
        if (Math.abs(d - STONES_R) < 1.3 && Math.abs(ang - pa) * d < 1.2 && Math.abs(u) > 3) {
            int hs = 5 + (int) (r01(k, 0, 14) * 4);
            for (int y = f + 1; y <= f + hs; y++) set(col, y, rock(x, y, z));
            set(col, f + hs / 2 + 1, AIR);                             // 風の穴
            return;
        }
        // 風の門(北): 2 本の立石と横石
        if (v >= -19 && v <= -17 && (Math.abs(u) == 3 || Math.abs(u) == 2)) {
            for (int y = f + 1; y <= f + 7; y++) set(col, y, rock(x, y, z));
            return;
        }
        if (v >= -19 && v <= -17 && Math.abs(u) <= 3) set(col, f + 7, rock(x, f + 7, z));
        if (v == -18 && u == 0) set(col, f + 6, LANTERN.setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        // 祭壇(南): 風に削られた岩の台に、狼の顔を彫った石
        int av = EldaAltars.altarV(Kind.HILL);
        if (Math.abs(u) <= 1 && Math.abs(v - av) <= 1) {
            set(col, f + 1, POLISHED);
            if (u == 0 && v == av) set(col, f + 2, CHISELED);
            return;
        }
        if (Math.abs(u) == 2 && v == av) set(col, f + 1, LANTERN);
        // 風になびく草(輪の内は少なめ)
        if (d > 6) flora(col, f, x, z, d > STONES_R ? 0.25 : 0.08);
    }

    // ---- 石英の根こそぎ林(角猪の主)

    private static void grove(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        int g = flatten(col, h, b, d, GRASS);
        double r = r01(x, z, 21);
        if (d < EldaAltars.FLOOR_R + 2) set(col, g, r < 0.25 ? PODZOL : r < 0.4 ? COARSE : r < 0.5 ? ROOTED : GRASS);
        // 泥の浴び場(東の縁の内側。床と同じ高さの泥)
        if (Math.hypot(u - 13, v - 4) < 4.2 + Noise.fbm(u / 3.0, v / 3.0, 1, SEED + 22)) {
            set(col, g, MUD);
            return;
        }
        // 祭壇(北): 根の張った土の塚に、石英の柱(牙の形)
        int av = EldaAltars.altarV(Kind.GROVE);
        if (Math.abs(u) <= 1 && Math.abs(v - av) <= 1) {
            set(col, g + 1, ROOTED);
            if (u == 0 && v == av) {
                set(col, g + 2, PILLAR);
                set(col, g + 3, PILLAR);
                set(col, g + 4, CLUSTER);
            }
            return;
        }
        if (Math.abs(u) == 2 && v == av) set(col, g + 1, LANTERN);
        // 根の付いたまま倒れた木(縁に沿って 6 本。根の側は根の塊)
        for (int t = 0; t < 6; t++) {
            double a = t * Math.PI * 2 / 6 + 0.5, ru = Math.cos(a), rv = Math.sin(a);
            double along = u * -rv + v * ru, base = u * ru + v * rv;
            if (Math.abs(base - 21) < 0.7 && along > -6 && along < 5) {
                set(col, g + 1, Math.abs(rv) > Math.abs(ru) ? LOG_X : LOG_Z);
                return;
            }
            if (Math.abs(base - 21) < 2.2 && along >= 5 && along < 7) {
                for (int y = g + 1; y <= g + 3; y++) set(col, y, r01(x * 3 + y, z, 23) < 0.5 ? ROOTED : ROOTS);
                return;
            }
        }
        // 地面を割って生える石英の群れ(縁の近くに多い)
        double cell = 5;
        int cu = (int) Math.floor(u / cell), cv = (int) Math.floor(v / cell);
        double px = (cu + 0.5) * cell + (r01(cu, cv, 24) - 0.5) * 3, pz = (cv + 0.5) * cell + (r01(cu, cv, 25) - 0.5) * 3;
        double pd = Math.hypot(px, pz);
        if (pd > 9 && pd < EldaAltars.FLOOR_R + 4 && r01(cu, cv, 26) < 0.45 && Math.abs(px) > 3) {
            double q = Math.hypot(u - px, v - pz);
            int hq = 2 + (int) (r01(cu, cv, 27) * 4);
            if (q < 0.8) {
                for (int y = g + 1; y <= g + hq; y++) set(col, y, PILLAR);
                set(col, g + hq + 1, CLUSTER);
                return;
            }
            if (q < 1.8) {
                set(col, g, CALCITE);
                if (r01(x, z, 28) < 0.5) set(col, g + 1, r01(x, z, 29) < 0.5 ? QUARTZ : CLUSTER);
                return;
            }
        }
        if (d >= EldaAltars.FLOOR_R) flora(col, g, x, z, 0.35);
        else if (r01(x, z, 30) < 0.03) set(col, g + 1, FERN);
    }

    // ---- 陽の池(草原スライムの主)

    private static void pond(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        // 池の外の縁まで平ら(水面を揃える)、そこから描く範囲の縁までで元の地面へ
        double t = d <= POND_OUT + 1 ? 0 : Math.min(1, (d - POND_OUT - 1) / (33.5 - POND_OUT - 1));
        t = t * t * (3 - 2 * t);
        int g = (int) Math.round(b + (h - b) * t);
        level(col, h, g, GRASS);
        boolean bridge = Math.abs(u) <= 1 || Math.abs(v) <= 1;
        // 池の輪(四方に飛び石の橋)
        if (d > POND_IN && d < POND_OUT) {
            if (bridge) {
                for (int y = g - 2; y < g; y++) set(col, y, CLAY);
                set(col, g, d > POND_IN + 0.8 && d < POND_OUT - 0.8 ? PLANKS : SAND);
                return;
            }
            set(col, g - 2, CLAY);
            set(col, g - 1, WATER);
            set(col, g, WATER);
            if (r01(x, z, 41) < 0.12) set(col, g + 1, LILY);
            return;
        }
        if (d >= POND_IN - 1 && d <= POND_IN || d >= POND_OUT && d < POND_OUT + 1) {
            set(col, g, SAND);
            return;
        }
        if (d < POND_IN) {
            // 花の野
            double r = r01(x, z, 42);
            set(col, g, r < 0.08 ? MOSS : GRASS);
            // 祭壇(南): 粘液の台と、周りの花
            int av = EldaAltars.altarV(Kind.POND);
            if (Math.abs(u) <= 1 && Math.abs(v - av) <= 1) {
                set(col, g + 1, SLIME);
                return;
            }
            if (Math.abs(u) == 2 && Math.abs(v - av) <= 2 || Math.abs(v - av) == 2 && Math.abs(u) <= 2) {
                set(col, g + 1, (u + v) % 2 == 0 ? DANDELION : OXEYE);
                return;
            }
            // 北の大きな花(茎・葉・白と黄の花びら・陽の結晶の花芯)
            double fd = Math.hypot(u, v + 17);
            if (fd < 1.2) {
                for (int y = g + 1; y <= g + 7; y++) set(col, y, STEM);
                set(col, g + 8, SHROOMLIGHT);
                return;
            }
            if (fd < 4.2 && fd >= 1.2) {
                set(col, g + 8, fd < 2.3 ? YELLOW : (Math.floorMod(x + z, 2) == 0 ? WHITE : YELLOW));
                if (fd < 2.3) set(col, g + 9, SHROOMLIGHT);
            }
            if (v == -17 && Math.abs(u) == 2) set(col, g + 3, STEM);
            if (d > 5 && fd > 4.5) flora(col, g, x, z, d > 12 ? 0.3 : 0.12);
            return;
        }
        flora(col, g, x, z, 0.3);
        if (r01(x, z, 43) < 0.02 && get(col, g + 1).isAir()) set(col, g + 1, CORNFLOWER);
    }
}
