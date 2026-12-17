package com.mmmo.world;

import com.mmmo.world.DungeonLayout.Corridor;
import com.mmmo.world.DungeonLayout.Kind;
import com.mmmo.world.DungeonLayout.Plan;
import com.mmmo.world.DungeonLayout.Room;
import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * リーフェのダンジョン 2 つ目「ゴブリンの地下砦」(P4。Lv7。純関数。配置 D2 (−330, −700): 依頼者の承認 2026-11-14)。
 * 平原に盛り上がった岩山(ゴブリンの岩山)の東の崖に、丸太の柵と見張りの櫓で固めた門が開く。門から西へ石段を下り、地下の砦へ:
 * 前室(見張りの間)→ 広間 1(鉄くずの工房: 金床・炉・鎖・鉄くずの山)→ 広間 2(略奪品の倉と牢: 牧場の町から奪った干し草・樽・荷車、鉄格子の牢)→
 * アスレ(崩れる板の足場。2026-11-27)→ 主の間(首領の玉座の間: 円い洞、鉄くずの玉座、天井から吊るした風穴の結晶の欠片)→ 宝の間(奪った宝の山)。
 * 床は全部同じ高さ(floorY = 門の前の地面 − DEPTH)。岩山が全部の部屋を覆う(上から入れない)。
 * u = x − CX(東が +)、v = z − CZ(南が +)。進行は DungeonRun、定義は rpg/dungeons/goblin_fort.json。
 */
public final class GoblinFortLayout {

    public static final String ID = "goblin_fort";
    public static final int CX = -330, CZ = -700;
    /** 床の深さ(門の前の地面から)、通路の空き、岩山の高さ(門の前の地面から)、混ぜる幅。 */
    public static final int DEPTH = 16, CORRIDOR_AIR = 4, MOUND = 15, BLEND = 22;
    /** 崖の面の u(門)、石段の上の端と下の端の u、門の前の広場(u の範囲と |v|)。 */
    public static final int FACE_U = 38, STAIR_TOP_U = 36, STAIR_BOTTOM_U = STAIR_TOP_U - DEPTH, YARD_U0 = 39, YARD_U1 = 58, YARD_V = 11;
    /** 前室の東の縁の u(石段の下の平らな所はここから)。 */
    public static final int ENTRY_EDGE_U = 17;
    /** 岩山の範囲(u, v)。 */
    public static final int R_U0 = -118, R_U1 = FACE_U, R_V0 = -24, R_V1 = 80;
    /** 主の間と宝の間の真ん中(u, v)。アスレを入れた時に西へ 26 ずらした(2026-11-27。前は u −62)。 */
    public static final int BOSS_U = -88, BOSS_V = 36, REWARD_V = 66;
    /**
     * アスレ(依頼者の指示 2026-11-27「ダンジョンにアスレチックを入れて」。地域ごとに仕掛けを変える: リーフェのゴブリンは崩れる板)。広間 2 と主の間の間。
     * 真ん中(u, v)・半分の長さ(u)・半分の幅(v)・穴の深さ(床から)・床から天井までの空き。進むのは西(u が減る向き)。
     */
    public static final int PK_U = -50, PK_V = 36, PK_HW = 10, PK_HD = 7, PK_PIT = 6, PK_AIR = 9;
    /** 足場(東の縁からの距離 a0〜a1、真ん中からの横 l、床からの高さ dy、崩れる板なら 1)。入口の段(a ≤ 2)と出口の段(a ≥ 18、+1)は別。 */
    public static final int[][] PK_STEPS = {{4, 6, 0, 0, 1}, {8, 8, 1, 1, 0}, {10, 12, 2, 1, 1}, {14, 14, 0, 2, 0}, {16, 16, -2, 2, 1}};
    public static final int PK_ENTRY_A = 2, PK_EXIT_A = 18, PK_EXIT_DY = 1;
    /** 描く範囲(この外は何も描かない)。 */
    public static final int X0 = CX + R_U0 - BLEND - 2, X1 = CX + YARD_U1 + BLEND + 2, Z0 = CZ + R_V0 - BLEND - 2, Z1 = CZ + R_V1 + BLEND + 2;

    private static final int SEED = WorldShape.SEED + 4100;

    public static final Plan PLAN = new Plan(List.of(
            new Room("entry", Kind.ENTRY, CX + 12, CZ, 5, 4, 5),
            new Room("hall1", Kind.HALL, CX - 16, CZ, 13, 10, 8),
            new Room("hall2", Kind.HALL, CX - 16, CZ + 36, 14, 13, 8),
            new Room("parkour", Kind.PARKOUR, CX + PK_U, CZ + PK_V, PK_HW, PK_HD, PK_AIR),
            new Room("boss", Kind.BOSS, CX + BOSS_U, CZ + BOSS_V, 18, 18, 14),
            new Room("reward", Kind.REWARD, CX + BOSS_U, CZ + REWARD_V, 5, 5, 6)),
            List.of(
            new Corridor("to_hall1", CX + 6, CZ, CX - 2, CZ),
            new Corridor("to_hall2", CX - 16, CZ + 11, CX - 16, CZ + 22),
            new Corridor("to_boss", CX - 31, CZ + 36, CX + PK_U + PK_HW + 1, CZ + 36),
            new Corridor("to_arena", CX + PK_U - PK_HW - 1, CZ + 36, CX + BOSS_U + 19, CZ + 36),
            new Corridor("to_reward", CX + BOSS_U, CZ + 55, CX + BOSS_U, CZ + 60)));

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(),
            GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), COBBLE = Blocks.COBBLESTONE.defaultBlockState(), MOSSY_COBBLE = Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
            ANDESITE = Blocks.ANDESITE.defaultBlockState(), TUFF = Blocks.TUFF.defaultBlockState(), GRAVEL = Blocks.GRAVEL.defaultBlockState(),
            COARSE = Blocks.COARSE_DIRT.defaultBlockState(), PATH = Blocks.DIRT_PATH.defaultBlockState(), PACKED = Blocks.PACKED_MUD.defaultBlockState(),
            LOG = Blocks.SPRUCE_LOG.defaultBlockState(), PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState(), FENCE = Blocks.SPRUCE_FENCE.defaultBlockState(),
            SLAB = Blocks.SPRUCE_SLAB.defaultBlockState(), STRIPPED = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(),
            BARS = Blocks.IRON_BARS.defaultBlockState(), CHAIN = Blocks.CHAIN.defaultBlockState(), ANVIL = Blocks.ANVIL.defaultBlockState(),
            CHIPPED = Blocks.CHIPPED_ANVIL.defaultBlockState(), FURNACE = Blocks.BLAST_FURNACE.defaultBlockState(), IRON = Blocks.IRON_BLOCK.defaultBlockState(),
            RAW_IRON = Blocks.RAW_IRON_BLOCK.defaultBlockState(), LAVA = Blocks.LAVA.defaultBlockState(), MAGMA = Blocks.MAGMA_BLOCK.defaultBlockState(),
            HAY = Blocks.HAY_BLOCK.defaultBlockState(), BARREL = Blocks.BARREL.defaultBlockState(), RED_WOOL = Blocks.RED_WOOL.defaultBlockState(),
            YELLOW_WOOL = Blocks.YELLOW_WOOL.defaultBlockState(), LIME_WOOL = Blocks.LIME_WOOL.defaultBlockState(), SKULL = Blocks.SKELETON_SKULL.defaultBlockState(),
            BONE = Blocks.BONE_BLOCK.defaultBlockState(), GOLD = Blocks.GOLD_BLOCK.defaultBlockState(), RAW_GOLD = Blocks.RAW_GOLD_BLOCK.defaultBlockState(),
            CHEST = Blocks.CHEST.defaultBlockState(), CRYSTAL = Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), SEA = Blocks.SEA_LANTERN.defaultBlockState(),
            CALCITE = Blocks.CALCITE.defaultBlockState(), LANTERN = Blocks.LANTERN.defaultBlockState(),
            LANTERN_HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), TORCHLIGHT = Blocks.SHROOMLIGHT.defaultBlockState(),
            BARRIER = Blocks.BARRIER.defaultBlockState(), SHORT_GRASS = Blocks.SHORT_GRASS.defaultBlockState(), COBWEB = Blocks.COBWEB.defaultBlockState(),
            DEEP = Blocks.COBBLED_DEEPSLATE.defaultBlockState(), DEEP_BRICKS = Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
            POLISHED = Blocks.POLISHED_ANDESITE.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE,
            Blocks.ANDESITE, Blocks.TUFF, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.DIRT_PATH, Blocks.PACKED_MUD, Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS,
            Blocks.SPRUCE_FENCE, Blocks.SPRUCE_SLAB, Blocks.STRIPPED_SPRUCE_LOG, Blocks.IRON_BARS, Blocks.CHAIN, Blocks.ANVIL, Blocks.CHIPPED_ANVIL,
            Blocks.BLAST_FURNACE, Blocks.IRON_BLOCK, Blocks.RAW_IRON_BLOCK, Blocks.LAVA, Blocks.MAGMA_BLOCK, Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.RED_WOOL,
            Blocks.YELLOW_WOOL, Blocks.LIME_WOOL, Blocks.SKELETON_SKULL, Blocks.BONE_BLOCK, Blocks.GOLD_BLOCK, Blocks.RAW_GOLD_BLOCK, Blocks.CHEST,
            Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.SEA_LANTERN, Blocks.CALCITE, Blocks.LANTERN, Blocks.SHROOMLIGHT, Blocks.BARRIER, Blocks.SHORT_GRASS,
            Blocks.COBWEB, Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.DARK_OAK_FENCE);

    private GoblinFortLayout() {}

    private static final class Ground {
        /** 門の前の地面(元の地形)。 */
        static final int G = WorldShape.height(CX + 48, CZ);
    }

    /** 門の前の地面の高さ。 */
    public static int ground() {
        return Ground.G;
    }

    /** 床のブロックの高さ。 */
    public static int floorY() {
        return Ground.G - DEPTH;
    }

    public static boolean covers(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1;
    }

    /** 木を生やさない所。 */
    public static boolean clearOfTrees(double x, double z) {
        return x >= X0 - 4 && x <= X1 + 4 && z >= Z0 - 4 && z <= Z1 + 4;
    }

    /** 進行の「中」(部屋・通路と石段の下の半分。門の前より 3 下から)。 */
    public static boolean inside(int x, double y, int z) {
        if (!covers(x, z) || y > ground() - 3 || y < floorY() - 2) return false;
        if (interior(x, z) != null) return true;
        int u = x - CX, v = z - CZ;
        return Math.abs(v) <= 1 && u >= STAIR_BOTTOM_U && u <= STAIR_TOP_U;
    }

    /** 入口の外(門の前の広場)。 */
    public static int[] entrance() {
        return new int[] {CX + 44, ground() + 1, CZ};
    }

    /** 枝道の終わり(広場の東の端)。 */
    public static int[] approach() {
        return new int[] {CX + YARD_U1, ground() + 1, CZ};
    }

    // ---- 形

    private static double rectDist(double u, double v, double u0, double u1, double v0, double v1) {
        double du = Math.max(u0 - u, u - u1), dv = Math.max(v0 - v, v - v1);
        return Math.hypot(Math.max(du, 0), Math.max(dv, 0)) + Math.min(Math.max(du, dv), 0);
    }

    /** 岩山の距離(負 = 中。角を丸め、縁は雑音で出入り)。東の面だけは崖(雑音なし)。 */
    static double sdRock(int u, int v) {
        double r = 26;
        double d = rectDist(u, v, R_U0 + r, R_U1 - r, R_V0 + r, R_V1 - r) - r;
        return u > R_U1 - 14 && Math.abs(v) < 20 ? d : d + 7 * Noise.fbm((CX + u) / 18.0, (CZ + v) / 18.0, 2, SEED + 1);
    }

    /** 岩山の上の高さ。東の門の面(|v| ≤ 14)は切り立った崖、ほかは 16 の幅で裾へ下る。真ん中(主の間の上)ほど高い丸い背と、雑音の起伏。 */
    static int rockTop(int u, int v) {
        double d = sdRock(u, v);
        boolean cliff = u > R_U1 - 8 && Math.abs(v) <= 14;
        double s = cliff ? (d <= 0 ? 1 : 0) : Math.max(0, Math.min(1, -d / 16.0 + 0.1));
        s = s * s * (3 - 2 * s);
        double cu = (u + 30) / 70.0, cv = (v - 30) / 56.0;
        double dome = Math.max(0, 1 - cu * cu - cv * cv) * 8;
        double bump = 4 * Noise.fbm((CX + u) / 13.0, (CZ + v) / 13.0, 2, SEED + 2) + 1.5 * Noise.fbm((CX + u) / 4.0, (CZ + v) / 4.0, 1, SEED + 3);
        return (int) Math.round(ground() + (MOUND - 3 + dome + bump) * s);
    }

    /** 岩山の上の面: 起伏の低い所と緩い所は草、高い所と急な所は岩(苔の混じる)。 */
    private static BlockState rockSurface(int x, int z, int u, int v, int top) {
        int slope = Math.max(Math.abs(rockTop(u + 1, v) - rockTop(u - 1, v)), Math.abs(rockTop(u, v + 1) - rockTop(u, v - 1)));
        double n = Noise.fbm(x / 7.0, z / 7.0, 2, SEED + 13);
        if (slope >= 4) return n > 0.25 ? MOSSY_COBBLE : rock(x, top, z);
        if (slope >= 2) return n > -0.1 ? GRASS : rock(x, top, z);
        return n > -0.45 ? GRASS : (n > -0.6 ? COARSE : rock(x, top, z));
    }

    /** 部屋か通路の中か。 */
    @Nullable
    static String interior(int x, int z) {
        for (Room r : PLAN.rooms()) if (r.contains(x, z)) return r.id();
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return c.id();
        return null;
    }

    /** 部屋の天井までの空き。 */
    static int air(String id, int u, int v) {
        return switch (id) {
            case "boss" -> {
                double d = Math.hypot(u - BOSS_U, v - BOSS_V);
                yield (int) Math.round(14 - d * d / 40.0);
            }
            case "hall1", "hall2" -> 8;
            case "parkour" -> PK_AIR;
            case "entry" -> 5;
            case "reward" -> 6;
            default -> CORRIDOR_AIR;
        };
    }

    // ---- 描く

    private static void set(BlockState[] col, int y, BlockState s) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = s;
    }

    private static double r01(int x, int z, int k) {
        return Noise.rand01(x, z, SEED + k);
    }

    /** 岩肌(石・安山岩・凝灰岩・丸石)。 */
    private static BlockState rock(int x, int y, int z) {
        double r = Noise.rand01(x * 7 + y, z * 3 - y, SEED + 5);
        return r < 0.3 ? ANDESITE : r < 0.42 ? TUFF : r < 0.52 ? COBBLE : r < 0.56 ? MOSSY_COBBLE : STONE;
    }

    /** 掘った壁(丸石と深層岩の荒い積み)。 */
    private static BlockState wallStone(int x, int y, int z) {
        double r = Noise.rand01(x * 5 - y, z * 7 + y, SEED + 6);
        return r < 0.35 ? COBBLE : r < 0.5 ? DEEP : r < 0.6 ? MOSSY_COBBLE : r < 0.7 ? ANDESITE : STONE;
    }

    /** 列 (x, z) に地下砦を描く。地面の一番上 h。描いたら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        if (!covers(x, z)) return false;
        int u = x - CX, v = z - CZ, g = ground(), f = floorY();
        double dRock = sdRock(u, v), dYard = rectDist(u, v, YARD_U0, YARD_U1, -YARD_V, YARD_V);
        double dAll = Math.min(dRock, dYard);
        if (dAll > BLEND) return false;
        // 地面: 岩山の上か、周りの地面(門の前の高さ g へ混ぜる)
        double t = Math.max(0, Math.min(1, (dAll - 1) / BLEND));
        t = t * t * (3 - 2 * t);
        int base = (int) Math.round(g + (h - g) * t);
        int top = dYard <= 0 && u > FACE_U ? g : Math.max(base, dRock < 14 ? rockTop(u, v) : Integer.MIN_VALUE);
        boolean rocky = top > base + 2;
        for (int y = Math.min(h, top) - 6; y < top; y++) set(col, y, rocky ? rock(x, y, z) : (y < top - 3 ? STONE : DIRT));
        set(col, top, rocky ? rockSurface(x, z, u, v, top) : yardTop(x, z, u, v, dYard));
        for (int y = top + 1; y <= Math.max(h, top) + 40; y++) set(col, y, AIR);
        if (rocky && col[top - WorldShape.MIN_Y].is(Blocks.GRASS_BLOCK) && r01(x, z, 12) < 0.1) set(col, top + 1, SHORT_GRASS);
        // 岩山の上の、ゴブリンの見張りの杭(頭骨)と、点々と立つ岩
        if (rocky && col[top - WorldShape.MIN_Y].is(Blocks.GRASS_BLOCK) && r01(x, z, 14) < 0.004) {
            set(col, top + 1, LOG);
            set(col, top + 2, LOG);
            set(col, top + 3, SKULL);
        } else if (rocky && r01(x, z, 15) < 0.012) for (int y = top + 1; y <= top + 1 + (int) (r01(x, z, 16) * 3); y++) set(col, y, rock(x, y, z));
        // 地下
        String in = interior(x, z);
        if (in != null) room(in, x, z, u, v, col, f);
        else ring(x, z, u, v, col, f);
        stairs(x, z, u, v, col, g, f);
        if (dYard <= 1.5 && u > FACE_U) yard(x, z, u, v, col, g);
        // 広場から外への枝道(混ぜる幅の中も道を描く)
        if (!rocky && dYard > 0 && WorldLayout.onRoad(x, z)) set(col, top, PATH);
        return true;
    }

    private static BlockState yardTop(int x, int z, int u, int v, double dYard) {
        if (dYard <= 0 && u > FACE_U && Math.abs(v) <= 1) return PATH;
        double r = r01(x, z, 21);
        return dYard <= 0 ? (r < 0.3 ? COARSE : r < 0.4 ? GRAVEL : r < 0.5 ? PACKED : GRASS) : (r < 0.2 ? COARSE : GRASS);
    }

    /** 部屋か通路の列: 床と空き、天井。 */
    private static void room(String id, int x, int z, int u, int v, BlockState[] col, int f) {
        if (id.equals("parkour")) {
            parkour(x, z, u, v, col, f);
            return;
        }
        int a = air(id, u, v);
        for (int y = f - 3; y < f; y++) set(col, y, STONE);
        set(col, f, floorBlock(id, x, z, u, v));
        for (int y = f + 1; y <= f + a; y++) set(col, y, AIR);
        set(col, f + a + 1, wallStone(x, f + a + 1, z));
        switch (id) {
            case "entry" -> entry(x, z, u, v, col, f);
            case "hall1" -> forge(x, z, u, v, col, f);
            case "hall2" -> store(x, z, u, v, col, f);
            case "boss" -> throne(x, z, u, v, col, f);
            case "reward" -> hoard(x, z, u, v, col, f);
            default -> corridor(id, x, z, u, v, col, f);
        }
    }

    private static BlockState floorBlock(String id, int x, int z, int u, int v) {
        double r = r01(x, z, 31);
        return switch (id) {
            case "boss" -> {
                double d = Math.hypot(u - BOSS_U, v - BOSS_V);
                yield d > 15.5 && d < 16.5 ? POLISHED : r < 0.4 ? PACKED : r < 0.6 ? COARSE : r < 0.75 ? GRAVEL : DEEP;
            }
            case "reward" -> Math.abs(u - BOSS_U) <= 1 && Math.abs(v - REWARD_V) <= 1 ? GOLD : r < 0.5 ? DEEP_BRICKS : POLISHED;
            case "hall1" -> r < 0.35 ? DEEP : r < 0.55 ? GRAVEL : r < 0.7 ? COARSE : PACKED;
            default -> r < 0.4 ? PACKED : r < 0.6 ? COARSE : r < 0.75 ? PLANKS : DEEP;
        };
    }

    /** 部屋のまわりの壁(2 マス以内に部屋か通路がある所)。床から天井まで荒い石。 */
    private static void ring(int x, int z, int u, int v, BlockState[] col, int f) {
        int hi = Integer.MIN_VALUE, lo = f - 2;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                String n = interior(x + dx, z + dz);
                if (n != null) hi = Math.max(hi, f + air(n, x + dx - CX, z + dz - CZ) + 1);
                if ("parkour".equals(n)) lo = f - PK_PIT - 2;
            }
        }
        if (hi == Integer.MIN_VALUE) return;
        for (int y = lo; y <= hi; y++) set(col, y, wallStone(x, y, z));
    }

    /** 石段: 門(崖の面)から西へ 1 マスで 1 段下る。幅 3、空き 4。両脇は丸太の枠。 */
    private static void stairs(int x, int z, int u, int v, BlockState[] col, int g, int f) {
        if (u < ENTRY_EDGE_U || u > FACE_U + 1 || Math.abs(v) > 3) return;
        int floor = u >= STAIR_TOP_U ? g : Math.max(f, g - (STAIR_TOP_U - u));
        if (Math.abs(v) <= 1) {
            for (int y = floor - 3; y < floor; y++) set(col, y, STONE);
            set(col, floor, u >= STAIR_TOP_U ? PATH : COBBLE);
            for (int y = floor + 1; y <= floor + CORRIDOR_AIR; y++) set(col, y, AIR);
            set(col, floor + CORRIDOR_AIR + 1, u % 4 == 0 ? STRIPPED : wallStone(x, floor + 5, z));
            if (u % 4 == 0 && v == 0 && u < STAIR_TOP_U) set(col, floor + CORRIDOR_AIR, LANTERN_HANG);
        } else if (u > ENTRY_EDGE_U) {
            int top = floor + CORRIDOR_AIR + 1;
            for (int y = floor - 2; y <= top; y++) set(col, y, Math.abs(v) == 2 && u % 4 == 0 ? LOG : wallStone(x, y, z));
        }
        // 崖の面の門(丸太の柱と横木、上に赤い布と頭骨)
        if (u == FACE_U || u == FACE_U + 1) {
            if (Math.abs(v) == 2) for (int y = g + 1; y <= g + 6; y++) set(col, y, LOG);
            if (Math.abs(v) <= 2) set(col, g + 6, LOG);
            if (u == FACE_U + 1 && Math.abs(v) <= 1) set(col, g + 5, v == 0 ? RED_WOOL : AIR);
            if (u == FACE_U + 1 && v == 0) set(col, g + 7, SKULL);
        }
    }

    /** 門の前の広場: 丸太の柵(尖った杭)、見張りの櫓 2、篝火の代わりの灯り、頭骨の杭。 */
    private static void yard(int x, int z, int u, int v, BlockState[] col, int g) {
        int av = Math.abs(v);
        // 柵: 広場の縁(東の真ん中は道の口)
        boolean edgeV = av == YARD_V && u >= YARD_U0 && u <= YARD_U1, edgeU = u == YARD_U1 && av <= YARD_V && av >= 3;
        if (edgeV || edgeU) {
            int hgt = 3 + (int) Math.floorMod(x * 3 + z * 7, 2);
            for (int y = g + 1; y <= g + hgt; y++) set(col, y, LOG);
            set(col, g + hgt + 1, FENCE);
        }
        // 道の口の門柱と頭骨
        if (u == YARD_U1 && av == 3) {
            set(col, g + 6, LOG);
            set(col, g + 7, SKULL);
        }
        // 見張りの櫓(門の両脇の前): 4 本の柱、上に床と柵、灯り
        for (int sv : new int[] {-7, 7}) {
            int du = u - (FACE_U + 5), dv = v - sv;
            if (Math.abs(du) <= 2 && Math.abs(dv) <= 2) {
                boolean post = Math.abs(du) == 2 && Math.abs(dv) == 2;
                if (post) for (int y = g + 1; y <= g + 9; y++) set(col, y, LOG);
                set(col, g + 6, PLANKS);
                if (!post && (Math.abs(du) == 2 || Math.abs(dv) == 2)) set(col, g + 7, FENCE);
                if (du == 0 && dv == 0) set(col, g + 7, LANTERN);
                if (Math.abs(du) <= 2 && Math.abs(dv) <= 2 && !post) set(col, g + 9, SLAB);
                if (post) set(col, g + 10, SLAB);
            }
        }
        // 広場の灯り(杭の上)と、干し草と樽
        if ((u == FACE_U + 10 && av == 5)) {
            set(col, g + 1, FENCE);
            set(col, g + 2, FENCE);
            set(col, g + 3, LANTERN);
        }
        if (u == FACE_U + 13 && v == -8 || u == FACE_U + 14 && v == -8) set(col, g + 1, HAY);
        if (u == FACE_U + 14 && v == 8) set(col, g + 1, BARREL);
        if (u == FACE_U + 3 && av == 9) set(col, g + 1, SKULL);
    }

    // ---- 部屋の中

    /** 前室: 見張りの間。壁際の樽と武器の立て掛け(柵)、天井の灯り。 */
    private static void entry(int x, int z, int u, int v, BlockState[] col, int f) {
        int du = u - 12;
        if (Math.abs(v) == 4 && Math.abs(du) >= 2 && Math.abs(du) <= 4) set(col, f + 1, du % 2 == 0 ? BARREL : FENCE);
        if (du == 0 && v == 0) set(col, f + 5, LANTERN_HANG);
    }

    /** 通路: 丸太の枠と吊り灯り。 */
    private static void corridor(String id, int x, int z, int u, int v, BlockState[] col, int f) {
        boolean alongZ = id.equals("to_hall2") || id.equals("to_reward");
        int along = alongZ ? v : u;
        if (Math.floorMod(along, 5) == 0) {
            set(col, f + CORRIDOR_AIR + 1, STRIPPED);
            if ((alongZ ? u == -16 || u == BOSS_U : v == 0 || v == 36)) set(col, f + CORRIDOR_AIR, LANTERN_HANG);
        }
    }

    /** 広間 1: 鉄くずの工房。北の壁に溶岩の炉(鉄格子の奥)、金床と高炉、鉄くずの山、天井の鎖。 */
    private static void forge(int x, int z, int u, int v, BlockState[] col, int f) {
        int du = u + 16;
        // 北の壁の炉: 鉄格子の奥の溶岩(歩く所へは出ない)
        if (v == -10 && Math.abs(du) >= 2 && Math.abs(du) <= 6) {
            set(col, f + 1, du % 2 == 0 ? FURNACE : BARS);
            set(col, f + 2, BARS);
            set(col, f, MAGMA);
        }
        if (v == -11 && Math.abs(du) >= 2 && Math.abs(du) <= 6) {
            set(col, f + 1, LAVA);
            set(col, f + 2, LAVA);
            set(col, f, DEEP_BRICKS);
        }
        // 金床の台 3
        if (v == -4 && (du == -8 || du == 0 || du == 8)) set(col, f + 1, du == 0 ? ANVIL : CHIPPED);
        // 鉄くずの山(東と西の壁際)
        // 東の壁は前室からの通路の口(v = 0)なので、口の前の幅 5 は空ける(依頼者の報告 2026-11-27「最初が通れない」: 口が鉄くずの山で塞がっていた)
        if (Math.abs(du) >= 10 && Math.abs(v) <= 7 && !(du > 0 && Math.abs(v) <= 2)) {
            double r = r01(x, z, 41);
            int pile = (int) Math.round((Math.abs(du) - 9) * 0.8 + r);
            for (int y = f + 1; y <= f + Math.min(3, pile); y++) set(col, y, r < 0.3 ? RAW_IRON : r < 0.5 ? IRON : r < 0.8 ? COBBLE : CHAIN);
        }
        // 天井から垂れる鎖と灯り
        if (Math.floorMod(du, 6) == 3 && Math.floorMod(v, 6) == 3) {
            for (int y = f + 5; y <= f + 8; y++) set(col, y, CHAIN);
            set(col, f + 4, LANTERN_HANG);
        }
    }

    /** 広間 2: 略奪品の倉と牢。西の壁に鉄格子の牢 3、真ん中に干し草と樽と荷の山、麦色と若草色の布(牧場の町の旗)。 */
    private static void store(int x, int z, int u, int v, BlockState[] col, int f) {
        int du = u + 16, dv = v - 36;
        // 西の牢: 壁から 3 の奥行き、格子の正面
        if (du <= -11) {
            if (du == -11 && Math.floorMod(dv + 13, 6) != 0) for (int y = f + 1; y <= f + 4; y++) set(col, y, BARS);
            if (Math.floorMod(dv + 13, 6) == 0 && du < -11) for (int y = f + 1; y <= f + 4; y++) set(col, y, wallStone(x, y, z));
            if (du == -13 && Math.floorMod(dv + 13, 6) == 3) set(col, f + 1, BONE);
            if (du < -11 && r01(x, z, 51) < 0.1) set(col, f + 4, COBWEB);
            return;
        }
        // 略奪品の山(干し草・樽・羊毛の旗)
        double r = r01(x, z, 52);
        if (Math.abs(du - 2) <= 3 && Math.abs(dv) <= 4 && !(Math.abs(dv) <= 1)) {
            int hgt = 1 + (int) (r * 2.2);
            for (int y = f + 1; y <= f + hgt; y++) set(col, y, r < 0.55 ? HAY : r < 0.8 ? BARREL : (Math.floorMod(x + y, 2) == 0 ? YELLOW_WOOL : LIME_WOOL));
        }
        // 東の壁際の箱の列
        if (du >= 12 && Math.abs(dv) <= 10 && Math.floorMod(dv, 3) != 0) set(col, f + 1, r < 0.5 ? BARREL : HAY);
        // 柱(丸太)と灯り
        if (Math.abs(du) == 6 && Math.abs(dv) == 7) {
            for (int y = f + 1; y <= f + 8; y++) set(col, y, LOG);
            set(col, f + 4, LANTERN);
        }
        if (dv == 0 && Math.floorMod(du, 7) == 0) set(col, f + 8, LANTERN_HANG);
    }

    /** 主の間: 円い洞。北の壇に鉄くずの玉座、天井から吊るした風穴の結晶の欠片(光る)、縁の岩の柱、頭骨と骨。 */
    private static void throne(int x, int z, int u, int v, BlockState[] col, int f) {
        double du = u - BOSS_U, dv = v - BOSS_V, d = Math.hypot(du, dv);
        int top = f + air("boss", u, v);
        double ang = Math.toDegrees(Math.atan2(dv, du));
        // 縁の岩の柱(東の入口と北の宝の間への口は空ける)
        if (d > 15.8 && d < 17.6 && Math.abs(Math.floorMod((int) Math.round(ang), 40) - 20) >= 16 && !(du > 12 && Math.abs(dv) < 5) && !(dv > 12 && Math.abs(du) < 5)) {
            for (int y = f + 1; y <= top; y++) set(col, y, wallStone(x, y, z));
            return;
        }
        // 北の壇: 玉座は壇の上の真ん中(主は玉座の前に出る)
        if (dv <= -9 && dv >= -13 && Math.abs(du) <= 5) {
            set(col, f + 1, Math.abs(du) <= 1 && dv <= -11 ? IRON : POLISHED);
            if (Math.abs(du) == 2 && dv == -12) for (int y = f + 2; y <= f + 4; y++) set(col, y, CHAIN);
            if (du == 0 && dv == -12) {
                set(col, f + 2, IRON);
                set(col, f + 3, SKULL);
            }
            if (Math.abs(du) == 5 && dv == -9) set(col, f + 2, LANTERN);
        }
        // 天井から吊るした結晶の欠片(真ん中の上)
        if (d < 2.6) {
            int hang = top - 4;
            if (d < 1.2) {
                for (int y = hang + 2; y <= top; y++) set(col, y, CHAIN);
                set(col, hang + 1, CRYSTAL);
                set(col, hang, SEA);
                set(col, hang - 1, CRYSTAL);
            } else if (d < 2.1) set(col, hang, CRYSTAL);
        }
        // 骨と頭骨(縁の近く)
        if (d > 12 && d < 15 && r01(x, z, 61) < 0.04) set(col, f + 1, r01(x, z, 62) < 0.5 ? SKULL : BONE);
        if (d > 13 && d < 15.5 && Math.floorMod((int) Math.round(ang), 45) == 22) set(col, top, LANTERN_HANG);
    }

    // ---- アスレ

    /** アスレの東の縁からの距離 a と、真ん中からの横 l。 */
    private static int pkA(int u) {
        return PK_U + PK_HW - u;
    }

    /** アスレの足場(床からの高さ・崩れる板か)。足場でなければ null。 */
    @Nullable
    public static int[] parkourStep(int x, int z) {
        int u = x - CX, v = z - CZ, a = pkA(u), l = v - PK_V;
        if (Math.abs(l) > PK_HD || a < 0 || a > 2 * PK_HW) return null;
        if (a <= PK_ENTRY_A) return new int[] {0, 0};
        if (a >= PK_EXIT_A) return new int[] {PK_EXIT_DY, 0};
        for (int[] st : PK_STEPS) if (a >= st[0] && a <= st[1] && l == st[2]) return new int[] {st[3], st[4]};
        return null;
    }

    /** アスレの入口(立つ所。東の段の真ん中)。 */
    public static net.minecraft.core.BlockPos parkourStart() {
        return new net.minecraft.core.BlockPos(CX + PK_U + PK_HW - 1, floorY() + 1, CZ + PK_V);
    }

    /** 崩れる板の場所(全部)。 */
    public static List<net.minecraft.core.BlockPos> crumbleBlocks() {
        List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>();
        for (int[] st : PK_STEPS)
            if (st[4] == 1) for (int a = st[0]; a <= st[1]; a++) out.add(new net.minecraft.core.BlockPos(CX + PK_U + PK_HW - a, floorY() + st[3], CZ + PK_V + st[2]));
        return out;
    }

    /** アスレの列: 穴の底(砂利と骨)、石の柱の足場、崩れる板(下は空)、天井の吊り灯り。 */
    private static void parkour(int x, int z, int u, int v, BlockState[] col, int f) {
        int bottom = f - PK_PIT;
        for (int y = bottom - 3; y < bottom; y++) set(col, y, STONE);
        double r = r01(x, z, 81);
        set(col, bottom, r < 0.5 ? GRAVEL : r < 0.8 ? COARSE : BONE);
        for (int y = bottom + 1; y <= f + PK_AIR; y++) set(col, y, AIR);
        if (r < 0.06) set(col, bottom + 1, r < 0.03 ? SKULL : COBWEB);
        set(col, f + PK_AIR + 1, wallStone(x, f + PK_AIR + 1, z));
        int[] st = parkourStep(x, z);
        if (st != null) {
            int top = f + st[0];
            if (st[1] == 1) set(col, top, PLANKS);
            else {
                for (int y = bottom + 1; y < top; y++) set(col, y, wallStone(x, y, z));
                set(col, top, pkA(u) <= PK_ENTRY_A || pkA(u) >= PK_EXIT_A ? PACKED : POLISHED);
            }
        }
        int a = pkA(u), l = v - PK_V;
        if (Math.floorMod(a, 5) == 2 && Math.abs(l) == 4) set(col, f + PK_AIR, LANTERN_HANG);
    }

    /** 宝の間: 奪った宝の山(金・粗金・箱)と、金の床の四隅に灯り。 */
    private static void hoard(int x, int z, int u, int v, BlockState[] col, int f) {
        int du = u - BOSS_U, dv = v - REWARD_V;
        if (Math.abs(du) == 4 && Math.abs(dv) == 4) set(col, f + 1, LANTERN);
        else if ((Math.abs(du) == 4 || Math.abs(dv) == 4) && dv > -4 && r01(x, z, 71) < 0.6) set(col, f + 1, r01(x, z, 72) < 0.4 ? RAW_GOLD : r01(x, z, 73) < 0.5 ? CHEST : BARREL);
        if (du == 0 && dv == 0) set(col, f + 6, LANTERN_HANG);
    }
}
