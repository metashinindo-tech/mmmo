package com.mmmo.world;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * 灰湖の渡し(終章。依頼者の決定 2026-11-30: 渡し守の舟で灰都へ渡る・依頼人は湖の外の渡し場・一度渡ると本島に転移地点)。純関数。
 * 湖の真ん中(Continent.AX, AZ)から真東の線 z = Z の上に 2 か所:
 * <ul>
 * <li>外の渡し場(ノクト側の岸): 桟橋・平らな広場・渡し守の小屋・灯籠の棚。桟橋の先は灰呑みの襲う所(AshvelLake.inLake)の手前で止める。</li>
 * <li>本島の浜: 焦げた桟橋と、灰の広場(崩れた門・魂の灯籠・記録守の台)。転移は本島の大都市アシュヴェルの広場の転移地点(元からある。浜から西へ約 300)。</li>
 * </ul>
 * 線は、湖を渡る堤(灰都への街道。z = Continent.AZ。渡ると灰呑みに呑まれる)から南へ OFFSET 離す(舟の道に堤が掛からないように)。
 * 岸と桟橋の端は、湖と島の形の式(Continent・WorldShape.ashvelShore・AshvelLake.inLake)から出す(地形の高さは使わない)。
 */
public final class AshFerryLayout {

    /** 渡しの線(堤から南へ OFFSET)。桟橋の半幅、広場の半幅・奥行き、広場のまわりを混ぜる幅。 */
    public static final int OFFSET = 90, Z = Continent.AZ + OFFSET, DECK_HW = 2, PLAZA_HW = 12, PLAZA_D = 26, BLEND = 8;
    /** 桟橋と広場の床の高さ(海面の 1 つ上)。 */
    public static final int D = WorldShape.SEA + 1;

    /** 外の岸(線の上で湖の外の縁)と本島の岸の x。 */
    public static final int OUTER_SHORE = outerShore(), ISLE_SHORE = isleShore();
    /** 外の桟橋の西の端(灰呑みの襲う所の手前)と、本島の桟橋の東の端。 */
    public static final int OUTER_END = deckEnd(OUTER_SHORE, -1), ISLE_END = deckEnd(ISLE_SHORE, 1);
    /** 舟の出る所と着く所(桟橋の先の水の上)。 */
    public static final double START_X = OUTER_END - 2.5, ARRIVE_X = ISLE_END + 2.5;
    /** 本島の浜の真ん中の台(記録守の立つ所の前)の x。 */
    public static final int DAIS_X = ISLE_SHORE - 14;

    private AshFerryLayout() {}

    private static double radius(double x, double z, double[] uw) {
        Continent.warp(x, z, uw);
        return Math.hypot(uw[0] - Continent.AX, uw[1] - Continent.AZ);
    }

    private static int outerShore() {
        double[] uw = new double[2];
        for (int x = 600; x < 900; x++) {
            double r = radius(x, Z, uw);
            if (r >= Continent.lakeR(uw[0], uw[1])) return x;
        }
        return 738;
    }

    private static int isleShore() {
        double[] uw = new double[2];
        int last = 354;
        for (int x = 200; x < 500; x++) {
            double r = radius(x, Z, uw);
            if (r < WorldShape.ashvelShore(uw[0], uw[1])) last = x;
        }
        return last;
    }

    /** 岸 shore から向き dir(−1 西・+1 東)へ、桟橋の幅のどの列も灰呑みに襲われない所の端。 */
    private static int deckEnd(int shore, int dir) {
        int x = shore;
        for (int i = 0; i < 80; i++) {
            int nx = x + dir;
            boolean safe = true;
            for (int dz = -DECK_HW - 1; dz <= DECK_HW + 1 && safe; dz++) if (AshvelLake.inLake(nx + 0.5 + dir * 2.0, Z + dz + 0.5)) safe = false;
            if (!safe) break;
            x = nx;
        }
        return x;
    }

    public static boolean covers(int x, int z) {
        if (Math.abs(z - Z) > PLAZA_HW + BLEND) return false;
        return x >= OUTER_END - 1 && x <= OUTER_SHORE + PLAZA_D + BLEND || x >= ISLE_SHORE - PLAZA_D - BLEND && x <= ISLE_END + 1;
    }

    /** 外の渡し場の中か(桟橋と広場)。 */
    public static boolean outerSite(double x, double z) {
        return Math.abs(z - Z) <= PLAZA_HW && x >= OUTER_END - 1 && x <= OUTER_SHORE + PLAZA_D;
    }

    /** 本島の浜の中か(桟橋と広場)。 */
    public static boolean isleSite(double x, double z) {
        return Math.abs(z - Z) <= PLAZA_HW && x >= ISLE_SHORE - PLAZA_D && x <= ISLE_END + 1;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), STONE = of(Blocks.STONE),
            PLANK = of(Blocks.SPRUCE_PLANKS), POST = of(Blocks.STRIPPED_DARK_OAK_LOG), FENCE = of(Blocks.SPRUCE_FENCE), LANTERN = of(Blocks.LANTERN),
            MUD = of(Blocks.PACKED_MUD), MUD_BRICK = of(Blocks.MUD_BRICKS), PATH = of(Blocks.COARSE_DIRT), DIRT = of(Blocks.DIRT),
            WALL = of(Blocks.SPRUCE_PLANKS), CORNER = of(Blocks.STRIPPED_SPRUCE_LOG), ROOF = of(Blocks.DARK_OAK_PLANKS),
            ROOF_SLAB = of(Blocks.DARK_OAK_SLAB), CHAIN = of(Blocks.CHAIN), BARREL = of(Blocks.BARREL),
            // 本島(灰と焦げ)
            CHAR = of(Blocks.DARK_OAK_PLANKS), BASALT = of(Blocks.POLISHED_BASALT), BRICK = of(Blocks.POLISHED_BLACKSTONE_BRICKS),
            CRACKED = of(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS), ASH = of(Blocks.TUFF), ASH2 = of(Blocks.CALCITE), BLACK_WALL = of(Blocks.POLISHED_BLACKSTONE_BRICK_WALL),
            SOUL = of(Blocks.SOUL_LANTERN), DAIS = of(Blocks.CHISELED_POLISHED_BLACKSTONE);
    private static final BlockState HANG = LANTERN.setValue(BlockStateProperties.HANGING, true), SOUL_HANG = SOUL.setValue(BlockStateProperties.HANGING, true),
            ROOF_TOP = ROOF_SLAB.setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM);

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.SPRUCE_FENCE, Blocks.LANTERN, Blocks.PACKED_MUD,
            Blocks.MUD_BRICKS, Blocks.COARSE_DIRT, Blocks.STRIPPED_SPRUCE_LOG, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_SLAB, Blocks.CHAIN, Blocks.BARREL,
            Blocks.POLISHED_BASALT, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.TUFF, Blocks.CALCITE,
            Blocks.POLISHED_BLACKSTONE_BRICK_WALL, Blocks.SOUL_LANTERN, Blocks.CHISELED_POLISHED_BLACKSTONE);

    private static void set(BlockState[] col, int y, BlockState s) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = s;
    }

    private static double rand(int x, int z, int salt) {
        return Noise.rand01(x * 7 + salt, z * 13 - salt, WorldShape.SEED + 911);
    }

    /** 列 (x, z) を書く。h はもとの地面の高さ(水の所は水の底)。書いたら true(道・木・草花を足さない)。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        if (!covers(x, z)) return false;
        boolean isle = x < 550;
        int v = z - Z;
        int shore = isle ? ISLE_SHORE : OUTER_SHORE;
        // 陸の側への距離(外は東、本島は西が陸)
        int in = isle ? shore - x : x - shore;
        boolean deck = Math.abs(v) <= DECK_HW && (isle ? x >= shore - 4 && x <= ISLE_END : x <= shore + 4 && x >= OUTER_END);
        if (deck) {
            deck(x, v, isle, col, h);
            return true;
        }
        if (in < 4) return h < D;                                     // 桟橋の脇の水: 元のまま(水の所は書いたことにして草を生やさない)
        int out = Math.max(Math.abs(v) - PLAZA_HW, in - PLAZA_D);    // 広場の外へのはみ出し
        if (out > 0) {
            if (h < D - 1) return false;
            double t = Math.min(1, out / (double) BLEND);
            t = t * t * (3 - 2 * t);
            int ny = (int) Math.round(D + (h - D) * t);
            ground(col, Math.min(h, ny) - 3, ny, isle ? ASH : DIRT, isle ? ASH : PATH);
            for (int y = ny + 1; y <= Math.max(h, ny) + 16; y++) set(col, y, AIR);
            return true;
        }
        // 広場
        ground(col, Math.min(h, D) - 4, D, isle ? BASALT : DIRT, isle ? isleFloor(x, z, v, in) : outerFloor(x, z, v, in));
        for (int y = D + 1; y <= Math.max(h, D) + 16; y++) set(col, y, AIR);
        if (isle) isleProps(x, v, in, col);
        else outerProps(x, v, in, col);
        return true;
    }

    private static void ground(BlockState[] col, int from, int top, BlockState fill, BlockState surface) {
        for (int y = from; y < top; y++) set(col, y, y < top - 2 ? STONE : fill);
        set(col, top, surface);
    }

    // ---- 桟橋

    private static void deck(int x, int v, boolean isle, BlockState[] col, int h) {
        for (int y = Math.max(h + 1, D - 6); y < D; y++) if (h >= D) set(col, y, AIR);
        if (h >= D) {                                            // 岸の上: 地面を桟橋の高さへ
            for (int y = h - 3; y < D; y++) set(col, y, STONE);
            for (int y = D + 1; y <= h + 12; y++) set(col, y, AIR);
        }
        set(col, D, isle ? (rand(x, v, 1) < 0.18 ? BASALT : CHAR) : PLANK);
        boolean edge = Math.abs(v) == DECK_HW, post = edge && Math.floorMod(x, 6) == 0;
        if (post) for (int y = Math.min(h, D) - 1; y < D; y++) set(col, y, isle ? BASALT : POST);   // 杭(水の底から)
        if (edge) {
            set(col, D + 1, isle ? (post ? BLACK_WALL : AIR) : FENCE);                        // 本島の手すりは焼け落ちて杭だけ
            if (post) set(col, D + 2, isle ? SOUL : LANTERN);
        }
    }

    // ---- 外の渡し場(ノクトの岸。泥と唐檜)

    private static BlockState outerFloor(int x, int z, int v, int in) {
        if (Math.abs(v) <= DECK_HW) return rand(x, z, 2) < 0.2 ? MUD : PLANK;   // 桟橋から続く板の道
        return rand(x, z, 3) < 0.55 ? MUD : rand(x, z, 4) < 0.5 ? PATH : MUD_BRICK;
    }

    /** 小屋(広場の南、in 14〜22・v 5〜11)・灯籠の棚(北、in 8〜16・v −9)・灯籠の柱(四隅)。 */
    private static void outerProps(int x, int v, int in, BlockState[] col) {
        // 灯籠の柱
        if ((in == 6 || in == 22) && Math.abs(v) == 9) {
            for (int y = D + 1; y <= D + 3; y++) set(col, y, POST);
            set(col, D + 4, LANTERN);
            return;
        }
        // 灯籠の棚(鎖で吊った灯籠の並び = 灰呑みの嫌う灯を干す所)
        if (v == -8 && in >= 9 && in <= 17) {
            boolean end = in == 9 || in == 17;
            if (end) for (int y = D + 1; y <= D + 4; y++) set(col, y, POST);
            else {
                set(col, D + 4, ROOF_TOP);
                if (in % 2 == 1) {
                    set(col, D + 3, CHAIN);
                    set(col, D + 2, HANG);
                }
            }
            return;
        }
        if (v == -10 && in >= 11 && in <= 15 && in % 2 == 1) set(col, D + 1, BARREL);
        // 小屋
        int a = in - 14, b = v - 5;   // a 0..8, b 0..6
        if (a < 0 || a > 8 || b < 0 || b > 6) return;
        boolean wall = a == 0 || a == 8 || b == 0 || b == 6, corner = (a == 0 || a == 8) && (b == 0 || b == 6);
        set(col, D, MUD_BRICK);
        if (wall) {
            boolean door = b == 0 && a == 4;
            boolean window = !corner && (a == 2 || a == 6 || b == 3) && !door;
            for (int y = D + 1; y <= D + 4; y++) {
                if (door && y <= D + 2) continue;
                if (window && y == D + 2) continue;
                set(col, y, corner ? CORNER : y == D + 1 ? MUD_BRICK : WALL);
            }
        } else if (a == 4 && b == 3) set(col, D + 4, HANG);   // 小屋の中の灯り
        // 屋根(真ん中を高く。棟の上に板)
        int ridge = Math.min(b, 6 - b);
        for (int k = 0; k <= Math.min(ridge, 2); k++) set(col, D + 5 + k, ROOF);
        if (ridge == 3) set(col, D + 8, ROOF_TOP);
    }

    // ---- 本島の浜(灰と焦げ)

    private static BlockState isleFloor(int x, int z, int v, int in) {
        double r = rand(x, z, 5);
        if (Math.abs(v) <= 2 || Math.abs(in - 14) + Math.abs(v) <= 4) return r < 0.35 ? CRACKED : BRICK;   // 桟橋から転移地点への石の道
        return r < 0.5 ? ASH : r < 0.7 ? ASH2 : r < 0.9 ? BASALT : CRACKED;
    }

    /** 記録守の台(in 14。真ん中に魂の灯)・崩れた門(in 6)・倒れた灯籠の柱。 */
    private static void isleProps(int x, int v, int in, BlockState[] col) {
        if (in == 14 && v == 0) {
            set(col, D, DAIS);
            set(col, D + 1, BLACK_WALL);
            set(col, D + 2, SOUL);
            return;
        }
        if (Math.abs(in - 14) <= 1 && Math.abs(v) <= 1) {
            set(col, D, DAIS);
            return;
        }
        // 崩れた門(桟橋から上がった所。左の柱は高く、右の柱は折れている)
        if (in == 6 && (v == -4 || v == 4)) {
            int top = v < 0 ? D + 7 : D + 3;
            for (int y = D + 1; y <= top; y++) set(col, y, y == top && v > 0 ? CRACKED : BRICK);
            return;
        }
        if (in == 6 && v >= -3 && v <= -1) set(col, D + 7, CRACKED);    // 梁の残り
        if (in == 6 && v == -1) set(col, D + 6, SOUL_HANG);
        // 魂の灯籠の柱(四隅。1 本は倒れて地面に転がる)
        if ((in == 20) && Math.abs(v) == 8) {
            if (v < 0) {
                for (int y = D + 1; y <= D + 3; y++) set(col, y, BLACK_WALL);
                set(col, D + 4, SOUL);
            } else set(col, D + 1, SOUL);
            return;
        }
        if (in == 20 && v > 4 && v < 8) set(col, D + 1, BASALT.setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
    }

    /** 外の渡し場の、渡し守の立つ所(桟橋の付け根の脇)。 */
    public static double[] ferrymanSpot() {
        return new double[] {OUTER_SHORE + 5.5, D + 1, Z - 3.5};
    }

    /** 本島の浜の、記録守の亡霊の立つ所(転移地点の北)。 */
    public static double[] keeperSpot() {
        return new double[] {DAIS_X + 0.5, D + 1, Z - 5.5};
    }
}
