package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * ノクト湿地の隠者の庵ヒソカ(P4。純関数。村割り B「石の小屋の庵」: 依頼者の決定 2026-11-14)。
 * 枯れ木の沼の真ん中の乾いた台(2 段高い。乾いた石の土留め)を、石垣で囲む(門は南)。台の上に乾いた石積みの丸い小屋(尖った丸屋根。
 * 漆喰を使わず、輪に積む石を少しずつ内へ張り出させる)を 6 つ、舟を伏せた形の小さな礼拝所、立石と塚の墓地。いちばん大きな小屋が隠者の住まい。
 * 台の外は泥と水たまりと枯れ木の沼で、南の門から板の道が南の縁へ(葦の町ヨシカへの道)。道の脇に石の目印、門の外に巡礼の小屋(商人)。
 * 参考: アイルランドのクロハーン(乾いた石の小屋。修道士の住まい、隠者の庵)、スケリッグ・マイケル(平らな台に小屋 6・礼拝所 2・墓地)。
 * 座標は庵の中心からの (u, v)。北 = −v。沼の地面の高さは G、台の上は G + 2。
 */
public final class HisokaLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("hisoka");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    public static final int R = 37;
    /** 台(半径)、石垣(PLAT_R − 1 〜 PLAT_R)、門(南、|u| ≤ 1)、転移地点(門の内)。 */
    public static final double PLAT_R = 15;
    public static final int LODE_U = 3, LODE_V = 10;

    private static final int SEED = WorldShape.SEED + 4100;

    public enum Kind { HUT, ORATORY }

    /** 小屋: 中心 (cu, cv)・半径 r・扉の向き(0 北・1 東・2 南・3 西)・台の上か。礼拝所は長方形(半幅 r、半長 len)。 */
    public record Hut(String id, Kind kind, int cu, int cv, int r, int len, int door, boolean onPlatform, int variant) {
        public boolean near(int u, int v) {
            return Math.abs(u - cu) <= r + 1 + (kind == Kind.ORATORY ? len - r : 0) && Math.abs(v - cv) <= r + 1;
        }

        /** 床の高さ(沼の地面からの段数)。 */
        public int floor() {
            return onPlatform ? 2 : 0;
        }

        public int[] doorCell() {
            int ext = kind == Kind.ORATORY ? len : r;
            return switch (door) {
                case 0 -> new int[] {cu, cv - r};
                case 1 -> new int[] {cu + ext, cv};
                case 2 -> new int[] {cu, cv + r};
                default -> new int[] {cu - ext, cv};
            };
        }
    }

    public static final List<Hut> HUTS = List.of(
            new Hut("hermit", Kind.HUT, 0, -6, 4, 4, 2, true, 1),
            new Hut("hut_0", Kind.HUT, -8, -1, 3, 3, 1, true, 2),
            new Hut("hut_1", Kind.HUT, 8, -1, 3, 3, 3, true, 3),
            new Hut("hut_2", Kind.HUT, -6, 7, 2, 2, 1, true, 4),
            new Hut("hut_3", Kind.HUT, 6, 6, 2, 2, 3, true, 5),
            new Hut("hut_4", Kind.HUT, -2, -12, 2, 2, 2, true, 6),
            new Hut("oratory", Kind.ORATORY, 7, -9, 2, 3, 2, true, 7),
            new Hut("pilgrim", Kind.HUT, -7, 24, 3, 3, 1, false, 8));

    /** 板の道(南の門から南の縁へ、途中で巡礼の小屋へ)。 */
    static boolean boardwalk(int u, int v) {
        if (Math.abs(u) <= 1 && v >= PLAT_R + 1 && Math.hypot(u, v) <= R) return true;
        return v >= 23 && v <= 25 && u >= -3 && u <= 0;
    }

    /** 墓地(台の南東)。 */
    static boolean graveyard(int u, int v) {
        return u >= 4 && u <= 11 && v >= 9 && v <= 13;
    }

    private HisokaLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), MUD = of(Blocks.MUD), COBBLE = of(Blocks.COBBLESTONE),
            MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), STONE = of(Blocks.STONE), ANDESITE = of(Blocks.ANDESITE), TUFF = of(Blocks.TUFF),
            STONE_BRICKS = of(Blocks.STONE_BRICKS), SMOOTH = of(Blocks.SMOOTH_STONE), GRASS = of(Blocks.GRASS_BLOCK), MOSS = of(Blocks.MOSS_BLOCK),
            COARSE = of(Blocks.COARSE_DIRT), PODZOL = of(Blocks.PODZOL), MYCELIUM = of(Blocks.MYCELIUM), ROOTED = of(Blocks.ROOTED_DIRT),
            SPRUCE_PLANKS = of(Blocks.SPRUCE_PLANKS), DARK_LOG = of(Blocks.DARK_OAK_LOG), FENCE = of(Blocks.SPRUCE_FENCE), LODESTONE = of(Blocks.LODESTONE),
            LANTERN = of(Blocks.LANTERN), SOUL_LANTERN = of(Blocks.SOUL_LANTERN), CANDLES = Blocks.CANDLE.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 2).setValue(net.minecraft.world.level.block.CandleBlock.LIT, true),
            HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), LILY = of(Blocks.LILY_PAD), BROWN_MUSH = of(Blocks.BROWN_MUSHROOM),
            RED_MUSH = of(Blocks.RED_MUSHROOM), DEAD_BUSH = of(Blocks.DEAD_BUSH), FERN = of(Blocks.FERN), MOSS_CARPET = of(Blocks.MOSS_CARPET),
            COBBLE_WALL = of(Blocks.MOSSY_COBBLESTONE_WALL), CALCITE = of(Blocks.CALCITE),
            SMOOTH_SLAB = Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.MUD, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE, Blocks.ANDESITE,
            Blocks.TUFF, Blocks.STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.MYCELIUM,
            Blocks.ROOTED_DIRT, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_FENCE, Blocks.LODESTONE, Blocks.LANTERN, Blocks.SOUL_LANTERN,
            Blocks.CANDLE, Blocks.LILY_PAD, Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM, Blocks.DEAD_BUSH, Blocks.FERN, Blocks.MOSS_CARPET,
            Blocks.MOSSY_COBBLESTONE_WALL, Blocks.CALCITE, Blocks.SMOOTH_STONE_SLAB, Blocks.COBBLESTONE_STAIRS, Blocks.MOSSY_COBBLESTONE_STAIRS);

    private static BlockState stair(Block b, Direction facing, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    /** 乾いた石積みのまだら(列と高さで変わる)。 */
    private static BlockState dryStone(int x, int y, int z) {
        double q = Noise.rand01(x * 7 + y * 13, z * 3 - y, SEED + 1);
        return q < 0.35 ? COBBLE : q < 0.6 ? MOSSY_COBBLE : q < 0.75 ? STONE : q < 0.88 ? ANDESITE : TUFF;
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 20); i++) col[i] = AIR;
        double r = Math.hypot(u, v);
        if (r <= PLAT_R + 1.5) {
            platform(x, z, u, v, r, col, g);
            return;
        }
        bog(x, z, u, v, col, g);
        for (Hut h : HUTS) if (!h.onPlatform() && h.near(u, v)) hut(h, x, z, u, v, col, g);
    }

    /** 台: 乾いた石の土留め(外の 1 段)、石垣(門は南)、上は草と苔、小屋・礼拝所・墓地・転移地点。 */
    private static void platform(int x, int z, int u, int v, double r, BlockState[] col, int g) {
        int top = r > PLAT_R ? g + 1 : g + 2;
        for (int i = g - 1; i < top; i++) col[i] = dryStone(x, i, z);
        double q = Noise.fbm(x / 5.0, z / 5.0, 2, SEED + 10);
        col[top] = r > PLAT_R ? (Noise.rand01(x, z, SEED + 11) < 0.5 ? MOSSY_COBBLE : COARSE) : q < 0.35 ? MOSS : q < 0.75 ? GRASS : COARSE;
        boolean gate = Math.abs(u) <= 1 && v > 0;
        if (r > PLAT_R) {
            // 土留めの段(門の前は段)
            if (gate) col[top] = stair(Blocks.MOSSY_COBBLESTONE_STAIRS, Direction.NORTH, false);
            return;
        }
        if (r > PLAT_R - 1) {
            // 石垣(高さ 2、上に笠石と苔)
            if (gate) {
                col[top] = stair(Blocks.COBBLESTONE_STAIRS, Direction.NORTH, false);
                col[top - 1] = COBBLE;
                return;
            }
            for (int i = top + 1; i <= top + 2; i++) col[i] = dryStone(x, i, z);
            col[top + 3] = Noise.rand01(x, z, SEED + 12) < 0.4 ? MOSS_CARPET : SMOOTH_SLAB;
            // 門の両脇の立石と灯り
            if (Math.abs(u) == 2 && v > 0) {
                col[top + 3] = COBBLE;
                col[top + 4] = SOUL_LANTERN;
            }
            return;
        }
        if (u == LODE_U && v == LODE_V) {
            col[top + 1] = LODESTONE;
            return;
        }
        // 巡礼の商人ナギの小屋の看板(作り直し 2026-11-19: 樽)
        for (Hut h : HUTS) if (h.id().equals("hut_1") && h.near(u, v)) TownDetail.sign(h.doorCell(), h.door(), u, v,
                net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, net.minecraft.core.Direction.UP),
                col, g + h.floor());
        for (Hut h : HUTS) if (h.onPlatform() && h.near(u, v)) {
            if (hut(h, x, z, u, v, col, g)) return;
        }
        if (graveyard(u, v)) {
            // 墓地: 立石と、苔の塚と、蝋燭
            int gu = u - 4, gv = v - 9;
            if (Math.floorMod(gu, 2) == 0 && gv == 0) {
                col[top + 1] = COBBLE_WALL;
                col[top + 2] = Math.floorMod(gu, 4) == 0 ? CALCITE : COBBLE_WALL;
            } else if (Math.floorMod(gu, 2) == 0 && (gv == 1 || gv == 2)) col[top] = MOSS;
            else if (gv == 4 && Math.floorMod(gu, 3) == 1) col[top + 1] = CANDLES;
            return;
        }
        // 台の上の物: 薪の山、乾し棚(柵)、羊歯
        double p = Noise.rand01(x, z, SEED + 13);
        if (p < 0.04) col[top + 1] = FERN;
        else if (p < 0.06) col[top + 1] = BROWN_MUSH;
    }

    /** 沼: 泥と水たまり、枯れ木、茸、板の道と石の目印。 */
    private static void bog(int x, int z, int u, int v, BlockState[] col, int g) {
        double q = Noise.fbm(x / 7.0, z / 7.0, 2, SEED + 20);
        if (boardwalk(u, v)) {
            col[g] = MUD;
            col[g + 1] = SPRUCE_PLANKS;
            // 板の道の脇の石の目印(6 列ごと)と灯り
            return;
        }
        // 板の道の脇の石の目印(道の東、6 列ごと)
        if (u == 2 && v > PLAT_R + 2 && Math.floorMod(v, 6) == 0) {
            col[g] = MUD;
            for (int i = g + 1; i <= g + 3; i++) col[i] = dryStone(x, i, z);
            col[g + 4] = SOUL_LANTERN;
            return;
        }
        if (q < 0.33 && Math.hypot(u, v) > PLAT_R + 3) {
            col[g] = WATER;
            col[g - 1] = MUD;
            if (Noise.rand01(x, z, SEED + 21) < 0.06) col[g + 1] = LILY;
            return;
        }
        col[g] = q < 0.5 ? MUD : q < 0.7 ? MYCELIUM : q < 0.85 ? ROOTED : PODZOL;
        // 枯れ木(幹と、短い枝)
        int cell = 7, gu = Math.floorDiv(u, cell), gv = Math.floorDiv(v, cell);
        int h = Noise.hash(gu, gv, SEED + 22);
        int tu = gu * cell + 1 + Math.floorMod(h, cell - 2), tv = gv * cell + 1 + Math.floorMod(h >> 3, cell - 2);
        if (Math.floorMod(h >> 6, 3) == 0 && Math.abs(tu) > 2 && !boardwalk(tu, tv) && Math.hypot(tu, tv) > PLAT_R + 3) {
            int th = 5 + Math.floorMod(h >> 9, 4);
            if (u == tu && v == tv) {
                for (int i = g + 1; i <= g + th; i++) col[i] = DARK_LOG;
                return;
            }
            int du = u - tu, dv = v - tv;
            if (Math.abs(du) + Math.abs(dv) == 1) {
                int by = g + th - 1 - Math.floorMod(h >> (12 + Math.abs(du) * 2 + (dv > 0 ? 1 : 0)), 3);
                if (Math.floorMod(h >> (14 + du + dv * 2), 2) == 0) col[by] = DARK_LOG.setValue(RotatedPillarBlock.AXIS, du != 0 ? Direction.Axis.X : Direction.Axis.Z);
            }
        }
        double p = Noise.rand01(x, z, SEED + 23);
        if (p < 0.05) col[g + 1] = DEAD_BUSH;
        else if (p < 0.08) col[g + 1] = p < 0.065 ? BROWN_MUSH : RED_MUSH;
    }

    // ---- 小屋

    /** 乾いた石の小屋(尖った丸屋根)と、舟を伏せた形の礼拝所。描いたら true。 */
    private static boolean hut(Hut h, int x, int z, int u, int v, BlockState[] col, int g) {
        int base = g + h.floor();
        int du = u - h.cu(), dv = v - h.cv();
        double d;
        double span;
        if (h.kind() == Kind.ORATORY) {
            // 礼拝所: 長い方(u)の端は垂直の妻、短い方は内へ寄せて棟へ
            if (Math.abs(du) > h.len() || Math.abs(dv) > h.r()) return false;
            d = Math.abs(dv);
            span = h.r() + 0.5;
        } else {
            d = Math.hypot(du, dv);
            span = h.r() + 0.5;
            if (d > span) return false;
        }
        int hgt = h.r() * 2 + 1;
        int out = (int) Math.round(hgt * (1 - Math.pow(Math.min(1, d / span), 1.7)));
        double dIn = d + 1;
        int in = dIn > span ? 0 : (int) Math.round(hgt * (1 - Math.pow(dIn / span, 1.7)));
        if (h.kind() == Kind.ORATORY && Math.abs(du) == h.len()) in = 0;
        col[base] = h.onPlatform() ? SMOOTH : MUD;
        if (!h.onPlatform()) col[base] = SPRUCE_PLANKS;
        for (int i = base + 1; i <= base + Math.max(1, out); i++) col[i] = dryStone(x, i, z);
        for (int i = base + 1; i < base + in; i++) col[i] = AIR;
        // 扉: 厚い横石の下の四角い口(扉の軸の上の、外周 2 列)
        boolean axisCell = h.door() % 2 == 0 ? du == 0 : dv == 0;
        boolean doorSide = switch (h.door()) {
            case 0 -> dv < 0;
            case 1 -> du > 0;
            case 2 -> dv > 0;
            default -> du < 0;
        };
        double edge = h.kind() == Kind.ORATORY ? (h.door() % 2 == 1 ? Math.abs(du) - (h.len() - 1) : d - (h.r() - 1.2)) : d - (h.r() - 1.2);
        if (axisCell && doorSide && edge >= 0) {
            col[base + 1] = AIR;
            col[base + 2] = AIR;
            col[base + 3] = SMOOTH;
        }
        // 中: 隠者の小屋に蝋燭と吊るした灯り、礼拝所に石の祭壇
        if (du == 0 && dv == 0 && in > 3) col[base + in - 1] = HANG;
        if (h.id().equals("oratory") && du == h.len() - 1 && dv == 0 && in > 2) {
            col[base + 1] = SMOOTH_SLAB;
            col[base + 2] = CANDLES;
        }
        if (h.id().equals("hermit") && Math.abs(du) == 2 && dv == -1) col[base + 1] = CANDLES;
        if (h.kind() == Kind.HUT && h.r() >= 3 && d <= h.r() - 1) TownDetail.furnishRound(h.cu(), h.cv(), h.r(), h.door(), SEED + 50, u, v, col, base);
        return true;
    }
}
