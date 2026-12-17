package com.mmmo.world;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;

/**
 * ノクト湿地のボス祭壇 3 の形(P4。純関数。依頼者の決定 2026-11-15)。置き場所と一覧は EldaAltars.NOCT。
 * 葬列の参道(終わらない葬列): 南北に通る石の参道と白い布、縁に墓標と魂の灯り、北の端に掘りかけの墓穴と墓石。祭壇は参道の上の弔いの石と蝋燭。
 * 沈み鐘の池(沈み鐘の大宿借り): 泥の床を水の輪が囲み、東西南北に板の橋。北の水の中に、上が折れて鐘の無い鐘楼の根元。祭壇は手鐘を載せた石。
 * 鯨の骨の浜(恨みの鯨): 砂利と泥の浜。東西の縁から鯨の肋骨が内へ反って立ち(背骨は無い = 鯨が抜け出した)、北に大きな頭骨、浜に折れた銛と舟の残骸。
 * 祭壇は肋骨の間の、銛の刺さった石と蝋燭。
 */
public final class NoctAltarShapes {

    private static final int SEED = WorldShape.SEED + 3700;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(),
            MUD = Blocks.MUD.defaultBlockState(), PACKED_MUD = Blocks.PACKED_MUD.defaultBlockState(), MUD_BRICKS = Blocks.MUD_BRICKS.defaultBlockState(),
            COARSE = Blocks.COARSE_DIRT.defaultBlockState(), PODZOL = Blocks.PODZOL.defaultBlockState(), GRAVEL = Blocks.GRAVEL.defaultBlockState(),
            GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), ROOTED = Blocks.ROOTED_DIRT.defaultBlockState(), CLAY = Blocks.CLAY.defaultBlockState(),
            BRICKS = Blocks.STONE_BRICKS.defaultBlockState(), MOSSY_BRICKS = Blocks.MOSSY_STONE_BRICKS.defaultBlockState(),
            CRACKED = Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), CHISELED = Blocks.CHISELED_STONE_BRICKS.defaultBlockState(),
            POLISHED = Blocks.POLISHED_ANDESITE.defaultBlockState(), COBBLE = Blocks.COBBLESTONE.defaultBlockState(), MOSSY_COBBLE = Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
            WALL = Blocks.MOSSY_STONE_BRICK_WALL.defaultBlockState(), COBBLE_WALL = Blocks.COBBLESTONE_WALL.defaultBlockState(),
            SOUL = Blocks.SOUL_LANTERN.defaultBlockState(), HANG_SOUL = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            FENCE = Blocks.DARK_OAK_FENCE.defaultBlockState(), SPRUCE_FENCE = Blocks.SPRUCE_FENCE.defaultBlockState(),
            PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState(), SLAB = Blocks.SPRUCE_SLAB.defaultBlockState(),
            WHITE_CARPET = Blocks.WHITE_CARPET.defaultBlockState(), GRAY_CARPET = Blocks.LIGHT_GRAY_CARPET.defaultBlockState(),
            WATER = Blocks.WATER.defaultBlockState(), LILY = Blocks.LILY_PAD.defaultBlockState(), BONE = Blocks.BONE_BLOCK.defaultBlockState(),
            BARS = Blocks.IRON_BARS.defaultBlockState(), CHAIN = Blocks.CHAIN.defaultBlockState(), DEAD_BUSH = Blocks.DEAD_BUSH.defaultBlockState(),
            SHORT_GRASS = Blocks.SHORT_GRASS.defaultBlockState(), CANDLE = Blocks.WHITE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true),
            CANDLE1 = Blocks.WHITE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1).setValue(CandleBlock.LIT, true),
            HAND_BELL = Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR).setValue(BellBlock.FACING, Direction.SOUTH);

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.MUD, Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.GRAVEL, Blocks.GRASS_BLOCK,
            Blocks.ROOTED_DIRT, Blocks.CLAY, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS,
            Blocks.POLISHED_ANDESITE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.MOSSY_STONE_BRICK_WALL, Blocks.COBBLESTONE_WALL, Blocks.SOUL_LANTERN,
            Blocks.DARK_OAK_FENCE, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.WHITE_CARPET, Blocks.LIGHT_GRAY_CARPET, Blocks.WATER,
            Blocks.LILY_PAD, Blocks.BONE_BLOCK, Blocks.IRON_BARS, Blocks.CHAIN, Blocks.DEAD_BUSH, Blocks.SHORT_GRASS, Blocks.WHITE_CANDLE, Blocks.BELL, Blocks.DIRT,
            Blocks.STONE);

    /** 墓穴(参道の北の端。中心からの南北)と墓石の位置。 */
    public static final int GRAVE_V0 = -25, GRAVE_V1 = -22, HEADSTONE_V = -27;
    /** 水の輪(床の外側の半径の幅)。 */
    public static final double MOAT_IN = EldaAltars.FLOOR_R + 0.5, MOAT_OUT = EldaAltars.FLOOR_R + 4.5;
    /** 鐘楼の根元(中心からの南北)と半分の幅・高さ。 */
    public static final int TOWER_V = -28, TOWER_HALF = 3, TOWER_H = 9;
    /** 肋骨の並ぶ南北の位置と、根元・先の中心からの距離・高さ。頭骨の中心(南北)。 */
    public static final int[] RIBS = {-15, -9, -3, 3, 9, 15};
    public static final double RIB_BASE = 25, RIB_TIP = 16, RIB_H = 11;
    public static final int SKULL_V = -27;

    private NoctAltarShapes() {}

    static void draw(EldaAltars.Kind kind, int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        switch (kind) {
            case PROCESSION -> procession(u, v, d, x, z, col, h, b);
            case BELL -> bell(u, v, d, x, z, col, h, b);
            case WHALE -> whale(u, v, d, x, z, col, h, b);
            default -> {
            }
        }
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

    /** 半径 FLOOR_R までは高さ b、BLEND_R まではなめらかに元の地面へ。新しい地面の高さ。 */
    private static int flatten(BlockState[] col, int h, int b, double d, BlockState top) {
        double t = d <= EldaAltars.FLOOR_R ? 0 : Math.min(1, (d - EldaAltars.FLOOR_R) / (EldaAltars.BLEND_R - EldaAltars.FLOOR_R));
        t = t * t * (3 - 2 * t);
        int ny = (int) Math.round(b + (h - b) * t);
        level(col, h, ny, top);
        return ny;
    }

    private static void grass(BlockState[] col, int g, int x, int z, double p) {
        if (!get(col, g + 1).isAir() || !get(col, g).is(Blocks.GRASS_BLOCK)) return;
        if (r01(x, z, 9) < p) set(col, g + 1, SHORT_GRASS);
    }

    // ---- 葬列の参道(終わらない葬列)

    private static void procession(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        double r = r01(x, z, 11);
        BlockState top = d < EldaAltars.FLOOR_R + 2 ? (r < 0.35 ? MUD : r < 0.6 ? PACKED_MUD : r < 0.8 ? COARSE : PODZOL) : (r < 0.4 ? MUD : GRASS);
        boolean path = Math.abs(u) <= 1;
        if (path) top = r < 0.25 ? MOSSY_COBBLE : r < 0.5 ? COBBLE : BRICKS;
        int g = flatten(col, h, b, d, top);
        if (path) {
            // 参道の白い布(弔いの列が引きずった布。祭壇から南へ)
            if (u == 0 && v > EldaAltars.altarV(EldaAltars.Kind.PROCESSION) + 1 && v < 14 && r01(x, z, 12) < 0.8) set(col, g + 1, r01(x, z, 13) < 0.2 ? GRAY_CARPET : WHITE_CARPET);
            // 北の端: 掘りかけの墓穴と墓石
            if (v >= GRAVE_V0 && v <= GRAVE_V1) {
                set(col, g, AIR);
                set(col, g - 1, AIR);
                set(col, g - 2, PODZOL);
            }
            if (v == HEADSTONE_V) {
                set(col, g + 1, CHISELED);
                set(col, g + 2, u == 0 ? CHISELED : MOSSY_BRICKS);
                if (u == 0) set(col, g + 3, CANDLE);
            }
            return;
        }
        // 墓穴の脇の掘った土の山
        if (Math.abs(u) <= 4 && v >= GRAVE_V0 - 1 && v <= GRAVE_V1 + 1) {
            set(col, g + 1, r < 0.5 ? COARSE : ROOTED);
            if (Math.abs(u) == 2 && v == GRAVE_V1) set(col, g + 2, SPRUCE_FENCE);  // 立てかけた鋤
            return;
        }
        // 祭壇: 参道の両脇の弔いの石と蝋燭
        if (Math.abs(u) == 2 && Math.abs(v - EldaAltars.altarV(EldaAltars.Kind.PROCESSION)) <= 1) {
            set(col, g + 1, POLISHED);
            if (v == EldaAltars.altarV(EldaAltars.Kind.PROCESSION)) set(col, g + 2, CANDLE);
            return;
        }
        // 床の縁: 魂の灯りの柱(8 本)
        double a = Math.atan2(v, u);
        if (d > EldaAltars.FLOOR_R && d < EldaAltars.FLOOR_R + 2) {
            int k = (int) Math.round((a + Math.PI) / (Math.PI * 2) * 8) % 8;
            double pa = k * Math.PI * 2 / 8 - Math.PI;
            if (Math.abs(a - pa) * d < 0.7 && Math.abs(Math.sin(pa)) < 0.98) {
                set(col, g + 1, FENCE);
                set(col, g + 2, FENCE);
                set(col, g + 3, SOUL);
                return;
            }
        }
        // 床の外: 広場を囲む墓標の列(石・十字の壁)
        if (d >= EldaAltars.FLOOR_R + 2 && d < 33 && Math.abs(u) >= 3 && Math.floorMod(u, 3) == 0 && Math.floorMod(v, 3) == 0 && r01(x, z, 17) < 0.8) {
            double q = r01(x, z, 14);
            set(col, g + 1, q < 0.4 ? WALL : q < 0.7 ? COBBLE_WALL : MOSSY_BRICKS);
            if (q < 0.25) set(col, g + 2, COBBLE_WALL);
            if (q > 0.9) set(col, g + 2, CANDLE1);
            return;
        }
        if (d < EldaAltars.FLOOR_R && r01(x, z, 15) < 0.015) set(col, g + 1, CANDLE1);
        else if (d < EldaAltars.FLOOR_R && r01(x, z, 16) < 0.02) set(col, g + 1, WHITE_CARPET);
        else grass(col, g, x, z, 0.25);
    }

    // ---- 沈み鐘の池(沈み鐘の大宿借り)

    /** 鐘楼の根元の中か(u, v は中心から)。 */
    static boolean inTower(int u, int v) {
        return Math.abs(u) <= TOWER_HALF && Math.abs(v - TOWER_V) <= TOWER_HALF;
    }

    private static void bell(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        double r = r01(x, z, 21);
        boolean bridge = Math.abs(u) <= 1 || Math.abs(v) <= 1;
        if (d < MOAT_IN) {
            int g = flatten(col, h, b, d, r < 0.4 ? MUD : r < 0.7 ? PACKED_MUD : r < 0.85 ? CLAY : COARSE);
            // 祭壇: 手鐘を載せた石(北寄り)と蝋燭
            int av = EldaAltars.altarV(EldaAltars.Kind.BELL);
            if (Math.abs(u) <= 1 && Math.abs(v - av) <= 1) {
                set(col, g + 1, u == 0 && v == av ? CHISELED : POLISHED);
                if (u == 0 && v == av) set(col, g + 2, HAND_BELL);
                else if (Math.abs(u) == 1 && v == av) set(col, g + 2, CANDLE);
                return;
            }
            // 澱の水溜まり(床の所々。浅い)
            if (d > 6 && Noise.fbm(u / 5.0, v / 5.0, 2, SEED + 22) > 0.68) set(col, g, WATER);
            return;
        }
        if (d < MOAT_OUT) {
            int g = flatten(col, h, b, Math.min(d, EldaAltars.FLOOR_R), MUD);
            if (bridge && !inTower(u, v)) {
                // 板の橋(東西南北)と欄干の杭
                set(col, g, PLANKS);
                set(col, g - 1, WATER);
                set(col, g - 2, MUD);
                boolean rail = Math.abs(u) == 1 && Math.abs(v) > 1 || Math.abs(v) == 1 && Math.abs(u) > 1;
                if (rail && Math.floorMod(u + v, 3) == 0) set(col, g + 1, SPRUCE_FENCE);
                return;
            }
            set(col, g, WATER);
            set(col, g - 1, WATER);
            set(col, g - 2, MUD);
            if (r01(x, z, 23) < 0.12) set(col, g + 1, LILY);
            return;
        }
        int g = flatten(col, h, b, d, r < 0.5 ? MUD : GRASS);
        // 北: 上が折れた鐘楼の根元(石レンガの四角、四方に口、中は水。上の縁は欠ける)
        if (inTower(u, v)) {
            int w = v - TOWER_V;
            boolean wall = Math.abs(u) == TOWER_HALF || Math.abs(w) == TOWER_HALF;
            int top = TOWER_H - (int) Math.round(Noise.fbm(u / 2.0 + 3, w / 2.0, 2, SEED + 24) * 5) - (u > 0 ? 2 : 0);
            set(col, g, MUD);
            if (!wall) {
                set(col, g, WATER);
                if (u == 0 && w == 0) for (int y = 1; y <= 3; y++) set(col, g + top - y, CHAIN);   // 鐘の無い鎖
                return;
            }
            for (int y = 1; y <= top; y++) {
                boolean arch = (u == 0 || w == 0) && y >= 1 && y <= 3;
                if (arch) continue;
                double q = r01(x * 3 + y, z, 25);
                set(col, g + y, q < 0.3 ? MOSSY_BRICKS : q < 0.45 ? CRACKED : BRICKS);
            }
            if ((u == 0 || w == 0) && Math.abs(u) + Math.abs(w) == TOWER_HALF) set(col, g + 4, CHISELED);
            return;
        }
        // 鐘楼の周りに崩れた石
        if (Math.abs(u) <= 7 && Math.abs(v - TOWER_V) <= 7 && r01(x, z, 26) < 0.15) {
            set(col, g + 1, r01(x, z, 27) < 0.5 ? MOSSY_COBBLE : CRACKED);
            return;
        }
        if (bridge && d < MOAT_OUT + 2) return;
        grass(col, g, x, z, 0.3);
    }

    // ---- 鯨の骨の浜(恨みの鯨)

    /** 肋骨の高さ(中心からの東西の距離 au で。肋骨の無い所は −1)。根元 RIB_BASE から内へ反り、先は RIB_TIP。 */
    static int ribY(double au, int k) {
        double tip = RIB_TIP + (k % 3 == 1 ? 3 : 0);          // 折れた肋骨は先が短い
        if (au < tip - 0.5 || au > RIB_BASE + 0.5) return -1;
        double c = Math.max(-1, Math.min(1, (au - RIB_TIP) / (RIB_BASE - RIB_TIP)));
        return (int) Math.round(RIB_H * Math.sin(Math.acos(c)) * (1 - Math.abs(RIBS[k]) / 60.0));
    }

    private static void whale(int u, int v, double d, int x, int z, BlockState[] col, int h, int b) {
        double r = r01(x, z, 31);
        int g = flatten(col, h, b, d, d < EldaAltars.FLOOR_R + 3 ? (r < 0.4 ? GRAVEL : r < 0.7 ? MUD : r < 0.85 ? COARSE : CLAY) : (r < 0.4 ? MUD : GRASS));
        // 肋骨(東西の縁から内へ反る。背骨は無い)
        for (int k = 0; k < RIBS.length; k++) {
            if (v != RIBS[k] && !(v == RIBS[k] + 1 && Math.abs(RIBS[k]) <= 3)) continue;
            int y0 = ribY(Math.abs(u) + 0.5, k), y1 = ribY(Math.abs(u) - 0.5, k);
            if (y0 < 0 && y1 < 0) continue;
            int lo = Math.max(0, Math.min(y0 < 0 ? y1 : y0, y1 < 0 ? y0 : y1)), hi = Math.max(y0, y1);
            if (Math.abs(u) > RIB_BASE - 1) lo = 0;
            for (int y = lo; y <= hi; y++) set(col, g + 1 + y, BONE);
            return;
        }
        // 北: 鯨の頭骨(低い楕円の山、眼窩の穴)
        double sk = Math.pow(u / 7.0, 2) + Math.pow((v - SKULL_V) / 5.5, 2);
        if (sk < 1) {
            int top = (int) Math.round(5 * Math.sqrt(1 - sk));
            boolean eye = Math.abs(Math.abs(u) - 4) <= 1 && Math.abs(v - (SKULL_V + 2)) <= 1;
            for (int y = 1; y <= top; y++) if (!(eye && y >= 2)) set(col, g + y, BONE);
            return;
        }
        // 下顎の骨(頭骨から南へ、低く 2 本)
        if (Math.abs(u) == 6 && v > SKULL_V + 4 && v <= -16) {
            set(col, g + 1, BONE);
            return;
        }
        // 祭壇: 銛の刺さった石と蝋燭
        int av = EldaAltars.altarV(EldaAltars.Kind.WHALE);
        if (Math.abs(u) <= 1 && Math.abs(v - av) <= 1) {
            set(col, g + 1, POLISHED);
            if (u == 0 && v == av) {
                set(col, g + 2, SPRUCE_FENCE);
                set(col, g + 3, SPRUCE_FENCE);
                set(col, g + 4, BARS);
            } else if (Math.abs(u) + Math.abs(v - av) == 1) set(col, g + 2, CANDLE);
            return;
        }
        // 浜の外: 折れた銛(杭と鉄の先)と舟の残骸
        if (d > EldaAltars.FLOOR_R + 2 && d < EldaAltars.BLEND_R + 2) {
            double q = r01(x, z, 32);
            if (q < 0.025) {
                set(col, g + 1, SPRUCE_FENCE);
                set(col, g + 2, q < 0.012 ? BARS : SPRUCE_FENCE);
                return;
            }
            if (Noise.fbm(u / 3.0, v / 3.0, 2, SEED + 33) > 0.74) {
                set(col, g + 1, r01(x, z, 34) < 0.5 ? SLAB : PLANKS);
                return;
            }
        }
        if (d < EldaAltars.FLOOR_R && r01(x, z, 35) < 0.01 && get(col, g).is(Blocks.MUD)) set(col, g + 1, DEAD_BUSH);
        else grass(col, g, x, z, 0.2);
    }
}
