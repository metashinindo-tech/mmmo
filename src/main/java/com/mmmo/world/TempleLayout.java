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

/**
 * エルダ大森林のダンジョン 2 つ目「森に呑まれた神殿」(P4。Lv15。純関数。配置 A: 依頼者の決定 2026-11-13)。
 * 石の基壇(周りの地面より 3 高い)に建つ古い神殿が、森と丘に呑まれた姿。東の石段 → 前庭 → 列柱の回廊(屋根の落ちた回廊)→
 * 中庭(神殿を割って育った大樹)→ 丘の中の水路の間(光る苔と浅い水、飛び石)→ 影の間(灯りの無い影絵の舞台。中ボス「影絵」。2026-11-19 に足した)→
 * 祭壇の間 = 主の間(丸天井の穴から光)→ 宝の間。
 * 床は全部同じ高さ(FLOOR)。丘(水路の間・主の間・宝の間を覆う)と中庭の壁の上には見えない壁を置いて、外から中へ飛び降りられないようにする。
 * u = x − CX(東が +)、v = z − CZ(南が +)。進行は DungeonRun、定義は rpg/dungeons/overgrown_temple.json。
 */
public final class TempleLayout {

    public static final String ID = "overgrown_temple";
    public static final int CX = -1900, CZ = -1630;
    /** 通路の空き、基壇の高さ(周りの地面から)、丘の高さ(床から)。 */
    public static final int CORRIDOR_AIR = 4, PLINTH = 3, MOUND = 20;
    /** 混ぜる幅(元の地面へ)。 */
    public static final int BLEND = 24;
    /** 中庭の壁の高さ(床から)と、その上の見えない壁のてっぺん(床から)。 */
    public static final int COURT_WALL = 9, CAP_TOP = 40;
    /** 中庭の大樹: 幹の中心(u, v)・半径・高さ、樹冠の中心の高さと半径。 */
    public static final int TREE_U = -2, TREE_V = 0, TRUNK_H = 18, CROWN_Y = 22;
    public static final double TRUNK_R = 2.6, CROWN_R = 11;
    /** 主の間の天井の穴の半径。 */
    public static final double HOLE_R = 4;
    /** 水路の間の水路(|v| の範囲)と飛び石の u。 */
    public static final int CHANNEL_IN = 4, CHANNEL_OUT = 5;
    public static final int[] STONES = {-40, -34, -28};
    /** 奥の部屋の u と、影の間・主の間・宝の間の中心の v(影の間を足した時に主の間と宝の間を北へ 24 ずらした。アスレを足した時に、さらに北へ 10: 2026-11-27。北の洞窟 moss_lake に掛からない所まで)。 */
    public static final int DEEP_U = -34, SHADOW_V = -38, BOSS_V = -74, REWARD_V = -102;
    /**
     * アスレ(依頼者の指示 2026-11-27。エルダの神殿は明滅する古い足場): 水路の間と影の間の間。真ん中の v・半分の幅・半分の長さ・穴の深さ・床から天井までの空き。
     * 進むのは北。足場(南の縁からの距離 a0〜a1、横 l、床からの高さ dy、種類 0 = 石の柱・1 = 明滅の 1 組目・2 = 2 組目)。入口の段(a ≤ 1)と出口の段(a ≥ 21、+1)は部屋の幅。
     */
    public static final int PK_V = -20, PK_HW = 7, PK_HD = 8, PK_PIT = 6, PK_AIR = 9;
    public static final int[][] PK_STEPS = {{3, 4, 0, 0, 1}, {6, 6, 1, 1, 0}, {8, 9, -1, 1, 2}, {11, 11, 0, 2, 0}, {13, 13, 1, 2, 1}};
    public static final int PK_ENTRY_A = 1, PK_EXIT_A = 15, PK_EXIT_DY = 1;
    /** 影の間の大きさ(半分の幅・奥行き)と天井までの空き。 */
    public static final int SHADOW_HW = 9, SHADOW_HD = 7, SHADOW_AIR = 7;

    private static final int SEED = WorldShape.SEED + 3100;

    public static final Plan PLAN = new Plan(List.of(
            new Room("entry", Kind.ENTRY, CX + 58, CZ, 6, 7, 8),
            new Room("colonnade", Kind.HALL, CX + 32, CZ, 15, 8, 10),
            new Room("court", Kind.HALL, CX - 2, CZ, 13, 13, 30),
            new Room("vault", Kind.HALL, CX - 34, CZ, 11, 9, 7),
            new Room("parkour", Kind.PARKOUR, CX + DEEP_U, CZ + PK_V, PK_HW, PK_HD, PK_AIR),
            new Room("shadow", Kind.HALL, CX + DEEP_U, CZ + SHADOW_V, SHADOW_HW, SHADOW_HD, SHADOW_AIR),
            new Room("boss", Kind.BOSS, CX + DEEP_U, CZ + BOSS_V, 18, 18, 16),
            new Room("reward", Kind.REWARD, CX + DEEP_U, CZ + REWARD_V, 4, 4, 6)),
            List.of(
            new Corridor("to_colonnade", CX + 51, CZ, CX + 48, CZ),
            new Corridor("to_court", CX + 16, CZ, CX + 12, CZ),
            new Corridor("to_vault", CX - 16, CZ, CX - 22, CZ),
            new Corridor("to_shadow", CX + DEEP_U, CZ - 10, CX + DEEP_U, CZ + PK_V + PK_HD + 1),
            new Corridor("to_shadow_b", CX + DEEP_U, CZ + PK_V - PK_HD - 1, CX + DEEP_U, CZ + SHADOW_V - SHADOW_HD - 1),
            new Corridor("to_boss", CX + DEEP_U, CZ + SHADOW_V + SHADOW_HD + 1, CX + DEEP_U, CZ + BOSS_V + 18 + 1),
            new Corridor("to_reward", CX + DEEP_U, CZ + BOSS_V - 18 - 1, CX + DEEP_U, CZ + REWARD_V + 4 + 1)));

    /** 基壇(開けた所)と丘の範囲(u, v)。 */
    public static final int R1_U0 = -18, R1_U1 = 64, R1_V = 17;
    public static final int R2_U0 = -68, R2_U1 = -6, R2_V0 = -114, R2_V1 = 16;
    /** 描く範囲(この外は何も描かない)。 */
    public static final int X0 = CX + R2_U0 - BLEND - 2, X1 = CX + R1_U1 + BLEND + 2, Z0 = CZ + R2_V0 - BLEND - 2, Z1 = CZ + R1_V + BLEND + 2;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(),
            GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), BRICKS = Blocks.STONE_BRICKS.defaultBlockState(), MOSSY = Blocks.MOSSY_STONE_BRICKS.defaultBlockState(),
            CRACKED = Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), CHISELED = Blocks.CHISELED_STONE_BRICKS.defaultBlockState(),
            MOSSY_COBBLE = Blocks.MOSSY_COBBLESTONE.defaultBlockState(), MOSS = Blocks.MOSS_BLOCK.defaultBlockState(), CARPET = Blocks.MOSS_CARPET.defaultBlockState(),
            ANDESITE = Blocks.POLISHED_ANDESITE.defaultBlockState(), LOG = Blocks.DARK_OAK_LOG.defaultBlockState(), WOOD = Blocks.DARK_OAK_WOOD.defaultBlockState(),
            LEAVES = Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true),
            AZALEA = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true),
            ROOTED = Blocks.ROOTED_DIRT.defaultBlockState(), ROOTS = Blocks.MANGROVE_ROOTS.defaultBlockState(), HANGING_ROOTS = Blocks.HANGING_ROOTS.defaultBlockState(),
            SHROOMLIGHT = Blocks.SHROOMLIGHT.defaultBlockState(), FROGLIGHT = Blocks.VERDANT_FROGLIGHT.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(),
            LANTERN = Blocks.LANTERN.defaultBlockState(), LANTERN_HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            GOLD = Blocks.GOLD_BLOCK.defaultBlockState(), BARRIER = Blocks.BARRIER.defaultBlockState(), FERN = Blocks.FERN.defaultBlockState(),
            SHORT_GRASS = Blocks.SHORT_GRASS.defaultBlockState(), STRIPPED = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(),
            PODZOL = Blocks.PODZOL.defaultBlockState(), COARSE = Blocks.COARSE_DIRT.defaultBlockState(), CALCITE = Blocks.CALCITE.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.MOSS_BLOCK, Blocks.MOSS_CARPET, Blocks.POLISHED_ANDESITE,
            Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_WOOD, Blocks.DARK_OAK_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES, Blocks.ROOTED_DIRT, Blocks.MANGROVE_ROOTS,
            Blocks.HANGING_ROOTS, Blocks.SHROOMLIGHT, Blocks.VERDANT_FROGLIGHT, Blocks.WATER, Blocks.LANTERN, Blocks.GOLD_BLOCK, Blocks.BARRIER, Blocks.FERN,
            Blocks.SHORT_GRASS, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.PODZOL, Blocks.COARSE_DIRT, Blocks.CALCITE);

    private TempleLayout() {}

    private static final class Ground {
        /** 周りの地面(神殿の真ん中の元の地面)。 */
        static final int G = WorldShape.height(CX + 20, CZ);
    }

    /** 周りの地面の高さ(基壇の下)。 */
    public static int ground() {
        return Ground.G;
    }

    /** 床のブロックの高さ。 */
    public static int floorY() {
        return Ground.G + PLINTH;
    }

    public static boolean covers(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1;
    }

    /** 進行の「中」(前庭を除く部屋と通路、床から 32 まで)。 */
    public static boolean inside(int x, double y, int z) {
        if (!covers(x, z) || y > floorY() + 32) return false;
        for (Room r : PLAN.rooms()) if (r.kind() != Kind.ENTRY && r.contains(x, z)) return true;
        for (Corridor c : PLAN.corridors()) if (!c.id().equals("to_colonnade") && c.contains(x, z)) return true;
        return false;
    }

    /** 入口の外(前庭の東の石段の上)。 */
    public static int[] entrance() {
        return new int[] {CX + 56, floorY() + 1, CZ};
    }

    /** 石段の下の地面(道の終わり)。 */
    public static int[] approach() {
        return new int[] {CX + 68, ground() + 1, CZ};
    }

    /** 木を生やさない所。 */
    public static boolean clearOfTrees(double x, double z) {
        return x >= X0 - 4 && x <= X1 + 4 && z >= Z0 - 4 && z <= Z1 + 4;
    }

    // ---- 形

    private static double rectDist(double u, double v, double u0, double u1, double v0, double v1) {
        double du = Math.max(u0 - u, u - u1), dv = Math.max(v0 - v, v - v1);
        return Math.hypot(Math.max(du, 0), Math.max(dv, 0)) + Math.min(Math.max(du, dv), 0);
    }

    /** 基壇の距離(負 = 中)。 */
    static double sdPlinth(int u, int v) {
        return rectDist(u, v, R1_U0, R1_U1, -R1_V, R1_V);
    }

    /** 丘の範囲の距離(負 = 中。角を丸める)。 */
    static double sdMound(int u, int v) {
        double r = 10;
        return rectDist(u, v, R2_U0 + r, R2_U1 - r, R2_V0 + r, R2_V1 - r) - r;
    }

    /** 丘の上の地面の高さ。 */
    static int moundTop(int u, int v) {
        double s = Math.max(0, Math.min(1, (10 - sdMound(u, v)) / 24.0));
        s = s * s * (3 - 2 * s);
        double bump = 1.5 * Noise.fbm((CX + u) / 9.0, (CZ + v) / 9.0, 2, SEED + 1);
        return (int) Math.round(ground() + (floorY() + MOUND - ground()) * s + bump * s);
    }

    /** 部屋か通路の中か(前庭を含む)。 */
    @org.jetbrains.annotations.Nullable
    static String interior(int x, int z) {
        for (Room r : PLAN.rooms()) if (r.contains(x, z)) return r.id();
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return c.id();
        return null;
    }

    /** 壁の持ち主(2 マス以内で一番近い部屋か通路)。無ければ null。 */
    @org.jetbrains.annotations.Nullable
    static String ringOwner(int x, int z) {
        String best = null;
        double bd = 2.5;
        for (Room r : PLAN.rooms()) {
            double d = r.kind() == Kind.BOSS ? Math.hypot(x - r.x(), z - r.z()) - r.hw() : rectDist(x, z, r.x() - r.hw(), r.x() + r.hw(), r.z() - r.hd(), r.z() + r.hd());
            if (d > 0 && d < bd) {
                bd = d;
                best = r.id();
            }
        }
        for (Corridor c : PLAN.corridors()) {
            double d = rectDist(x, z, Math.min(c.x0(), c.x1()) - 1, Math.max(c.x0(), c.x1()) + 1, Math.min(c.z0(), c.z1()) - 1, Math.max(c.z0(), c.z1()) + 1);
            if (d > 0 && d < bd) {
                bd = d;
                best = c.id();
            }
        }
        return best;
    }

    /** 丘の中の部屋か通路か。 */
    static boolean underMound(String id) {
        return switch (id) {
            case "vault", "shadow", "boss", "reward", "to_vault", "to_shadow", "to_boss", "to_reward", "parkour", "to_shadow_b" -> true;
            default -> false;
        };
    }

    /** 部屋の天井までの空き(床の上の空気の数)。 */
    static int air(String id, int u, int v) {
        return switch (id) {
            case "vault" -> (int) Math.round(7 - v * v / 27.0);
            case "shadow" -> SHADOW_AIR;
            case "parkour" -> PK_AIR;
            case "boss" -> {
                double d = Math.hypot(u - DEEP_U, v - BOSS_V);
                yield (int) Math.round(16 - d * d / 36.0);
            }
            case "reward" -> 6;
            default -> CORRIDOR_AIR;
        };
    }

    // ---- 描く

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

    /** 古びた石(石レンガ・苔むした・ひびの入った)。 */
    private static BlockState oldStone(int x, int y, int z) {
        double r = Noise.rand01(x * 7 + y, z * 3 - y, SEED + 5);
        return r < 0.3 ? MOSSY : r < 0.45 ? CRACKED : r < 0.5 ? MOSSY_COBBLE : BRICKS;
    }

    /** 地面を ny まで(上は空気、一番上は top)。 */
    private static void earth(BlockState[] col, int h, int ny, BlockState top) {
        for (int y = Math.min(h, ny) - 4; y < ny; y++) set(col, y, y < ny - 3 ? STONE : DIRT);
        set(col, ny, top);
        for (int y = ny + 1; y <= Math.max(h, ny) + 40; y++) set(col, y, AIR);
    }

    /** 列 (x, z) に神殿を描く。地面の一番上 h。描いたら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        if (!covers(x, z)) return false;
        int u = x - CX, v = z - CZ, f = floorY(), g = ground();
        double d1 = sdPlinth(u, v), d2 = sdMound(u, v);
        double dAll = Math.min(d1, d2);
        if (dAll > BLEND) return false;
        String in = interior(x, z);
        if (in != null) {
            room(in, x, z, u, v, col, h, f);
            return true;
        }
        String ring = ringOwner(x, z);
        // 前庭の東の端は石段の下(壁を置かない)
        if ("entry".equals(ring) && u > 64 && Math.abs(v) <= 7) ring = null;
        if (ring != null && (d1 <= 0 || d2 <= 0 || ring.equals("entry"))) {
            wall(ring, x, z, u, v, col, h, f);
            return true;
        }
        if (d1 <= 0) {
            plinth(x, z, u, v, col, h, f, d1);
            if (d2 < 14) moundOver(x, z, u, v, col, f);
            return true;
        }
        // 丘と、周りの地面(基壇の下の高さ g へ混ぜる)
        double t = Math.max(0, Math.min(1, (dAll - 1) / BLEND));
        t = t * t * (3 - 2 * t);
        int base = (int) Math.round(g + (h - g) * t);
        int top = Math.max(base, d2 < 14 ? moundTop(u, v) : Integer.MIN_VALUE);
        earth(col, h, top, top > base + 1 ? GRASS : groundTop(x, z));
        if (get(col, top + 1).isAir() && r01(x, z, 31) < 0.12) set(col, top + 1, r01(x, z, 32) < 0.5 ? FERN : SHORT_GRASS);
        return true;
    }

    private static BlockState groundTop(int x, int z) {
        double r = r01(x, z, 21);
        return r < 0.15 ? PODZOL : r < 0.22 ? COARSE : r < 0.3 ? MOSS : GRASS;
    }

    /** 基壇の上(壁の外の開けた所)。縁は苔むした石の土留め。 */
    private static void plinth(int x, int z, int u, int v, BlockState[] col, int h, int f, double d1) {
        boolean edge = d1 > -1.5;
        for (int y = ground() - 4; y < f; y++) set(col, y, edge ? oldStone(x, y, z) : (y < f - 2 ? STONE : DIRT));
        set(col, f, edge ? oldStone(x, f, z) : (r01(x, z, 41) < 0.3 ? MOSS : GRASS));
        for (int y = f + 1; y <= Math.max(h, f) + 40; y++) set(col, y, AIR);
        if (!edge && r01(x, z, 42) < 0.15) set(col, f + 1, r01(x, z, 43) < 0.4 ? FERN : SHORT_GRASS);
    }

    /** 丘が基壇の上に掛かる所(中庭の西の壁の外)。 */
    private static void moundOver(int x, int z, int u, int v, BlockState[] col, int f) {
        int top = moundTop(u, v);
        if (top <= f) return;
        for (int y = f + 1; y < top; y++) set(col, y, DIRT);
        set(col, top, GRASS);
    }

    /** 壁。持ち主で高さが変わる。 */
    private static void wall(String owner, int x, int z, int u, int v, BlockState[] col, int h, int f) {
        int g = ground();
        boolean entry = owner.equals("entry");
        int floorHere = entry ? entryFloor(u) : f;
        for (int y = g - 4; y <= floorHere; y++) set(col, y, oldStone(x, y, z));
        int top;
        if (underMound(owner)) {
            top = f + air(owner, u, v) + 1;
            if (owner.startsWith("to_")) top = f + CORRIDOR_AIR + 1;
        } else if (owner.equals("court") || owner.equals("to_vault")) {
            top = f + COURT_WALL;
        } else if (owner.equals("colonnade") || owner.equals("to_court") || owner.equals("to_colonnade")) {
            top = f + 3 + (int) Math.round(3 * Noise.fbm(x / 4.0, z / 4.0, 2, SEED + 7) + 1.5);
            top = Math.max(f + 3, Math.min(f + 7, top));
        } else {
            top = floorHere + 2;            // 前庭の欄干
        }
        // 前庭の門の柱(通路の両脇)
        if (entry && u <= 53 && Math.abs(v) >= 2 && Math.abs(v) <= 4) top = f + (v > 0 ? 8 : 6);
        for (int y = floorHere + 1; y <= top; y++) set(col, y, oldStone(x, y, z));
        if (entry && u <= 53 && Math.abs(v) >= 2 && Math.abs(v) <= 4) set(col, top, CHISELED);
        for (int y = top + 1; y <= Math.max(h, top) + 40; y++) set(col, y, AIR);
        // 丘の下の壁の上は土で埋め、丘の上の地面へ
        int mt = moundTop(u, v);
        if (sdMound(u, v) < 14 && mt > top) {
            for (int y = top + 1; y < mt; y++) set(col, y, DIRT);
            set(col, mt, GRASS);
            top = mt;
        }
        // 中庭の壁(と中庭の西の通路の口)の上は見えない壁: 丘や外から中庭へ飛び降りられないように
        if (owner.equals("court") || owner.equals("to_vault") && u > -18) for (int y = top + 1; y <= f + CAP_TOP; y++) set(col, y, BARRIER);
        // 中庭の壁の内側の窓(高い所)と灯り
        if (owner.equals("court") && top >= f + COURT_WALL && Math.floorMod(u + v, 6) == 0) {
            set(col, f + 6, AIR);
            set(col, f + 7, AIR);
        }
        if (owner.equals("colonnade") && Math.floorMod(u, 4) == 1 && r01(x, z, 51) < 0.5) set(col, Math.min(top, f + 4), MOSSY);
    }

    /** 前庭の床(西は FLOOR、東の端は石段で地面へ下りる)。 */
    static int entryFloor(int u) {
        if (u <= 58) return floorY();
        return floorY() - Math.min(PLINTH, (u - 57) / 2);
    }

    /** 部屋か通路の列。 */
    private static void room(String id, int x, int z, int u, int v, BlockState[] col, int h, int f) {
        int g = ground();
        if (id.equals("parkour")) {
            parkour(x, z, u, v, col, f);
            return;
        }
        int floorHere = id.equals("entry") ? entryFloor(u) : f;
        for (int y = g - 4; y < floorHere; y++) set(col, y, y < floorHere - 3 ? STONE : BRICKS);
        set(col, floorHere, floorBlock(id, x, z, u, v));
        boolean mound = underMound(id);
        int airTop = mound ? f + air(id, u, v) : Math.max(h, f) + 40;
        // 主の間の天井の穴: 空まで抜ける(丘の上の高さに見えない蓋)
        boolean hole = id.equals("boss") && Math.hypot(u - DEEP_U, v - BOSS_V) <= HOLE_R;
        if (hole) airTop = moundTop(u, v) - 1;
        for (int y = floorHere + 1; y <= airTop; y++) set(col, y, AIR);
        if (mound) {
            int mt = Math.max(moundTop(u, v), airTop + 3);
            if (hole) {
                set(col, airTop + 1, BARRIER);
                for (int y = airTop + 2; y <= mt + 40; y++) set(col, y, AIR);
            } else {
                set(col, airTop + 1, id.startsWith("to_") ? oldStone(x, airTop + 1, z) : BRICKS);
                for (int y = airTop + 2; y < mt; y++) set(col, y, DIRT);
                set(col, mt, GRASS);
                for (int y = mt + 1; y <= mt + 40; y++) set(col, y, AIR);
                if (r01(x, z, 61) < 0.12) set(col, mt + 1, r01(x, z, 62) < 0.5 ? FERN : SHORT_GRASS);
            }
        } else if (id.startsWith("to_")) {
            // 開けた所の通路: 壁を抜ける門(上に梁)
            int lintel = f + CORRIDOR_AIR + 1, top = id.equals("to_court") || id.equals("to_colonnade") ? f + 6 : f + COURT_WALL;
            for (int y = lintel; y <= top; y++) set(col, y, y == lintel ? CHISELED : oldStone(x, y, z));
        }
        switch (id) {
            case "colonnade" -> colonnade(x, z, u, v, col, f);
            case "court" -> court(x, z, u, v, col, f);
            case "vault" -> vault(x, z, u, v, col, f);
            case "shadow" -> shadow(x, z, u, v, col, f);
            case "boss" -> boss(x, z, u, v, col, f, hole);
            case "reward" -> reward(x, z, u, v, col, f);
            default -> { }
        }
    }

    private static BlockState floorBlock(String id, int x, int z, int u, int v) {
        double r = r01(x, z, 71);
        return switch (id) {
            case "court" -> r < 0.25 ? GRASS : r < 0.35 ? MOSS : r < 0.45 ? ROOTED : oldStone(x, 0, z);
            case "shadow" -> Math.abs(u - DEEP_U) <= 1 || Math.abs(v - SHADOW_V) <= 1 ? ANDESITE : r < 0.3 ? CRACKED : BRICKS;
            case "boss" -> {
                double d = Math.hypot(u - DEEP_U, v - BOSS_V);
                if (d < 3) yield CHISELED;
                if (d > 8 && d < 9.2 || d > 13 && d < 14) yield ANDESITE;
                yield oldStone(x, 1, z);
            }
            case "reward" -> Math.abs(u - DEEP_U) <= 1 && Math.abs(v - REWARD_V) <= 1 ? GOLD : CHISELED;
            case "entry" -> u > 58 ? BRICKS : oldStone(x, 2, z);
            default -> r < 0.12 ? MOSS : oldStone(x, 3, z);
        };
    }

    /** 列柱の回廊: 2 列の柱(折れた物もある)、倒れた柱、床の苔。 */
    private static void colonnade(int x, int z, int u, int v, BlockState[] col, int f) {
        if (Math.abs(v) == 5 && Math.floorMod(u - 19, 4) == 0) {
            double r = r01(u, v, 81);
            int hc = r < 0.25 ? 2 : 5 + (int) (r * 4);
            for (int y = f + 1; y <= f + hc; y++) set(col, y, y == f + hc && hc > 2 ? CHISELED : oldStone(x, y, z));
            return;
        }
        // 倒れた柱(床に横たわる 1 段)
        if ((v == 2 && u >= 27 && u <= 30) || (v == -3 && u >= 37 && u <= 39)) {
            set(col, f + 1, oldStone(x, f + 1, z));
            return;
        }
        if (r01(x, z, 82) < 0.25 && Math.abs(v) <= 7) set(col, f + 1, CARPET);
        else if (r01(x, z, 83) < 0.05) set(col, f + 1, FERN);
    }

    /** 中庭: 真ん中の大樹(床を割った根)、壊れた祭壇の台、隅の灯り。 */
    private static void court(int x, int z, int u, int v, BlockState[] col, int f) {
        double du = u - TREE_U, dv = v - TREE_V, d = Math.hypot(du, dv);
        // 根: 幹から 6 本、床を割って這う(床の高さ)
        double ang = Math.atan2(dv, du);
        double lobe = Math.abs(Math.sin(ang * 3 + 0.4));
        if (d > TRUNK_R && d < TRUNK_R + 6 + 3 * lobe && lobe > 0.82) set(col, f, r01(x, z, 95) < 0.5 ? ROOTS : ROOTED);
        // 幹(根元は太い)
        if (d <= TRUNK_R + 1.0) {
            for (int k = 1; k <= TRUNK_H; k++) {
                double r = TRUNK_R + (k <= 2 ? 1.0 - 0.4 * (k - 1) : 0) - k * 0.03;
                if (d <= r) set(col, f + k, k <= 3 && d > r - 1 ? WOOD : LOG);
            }
        }
        // 樹冠
        int cy = f + CROWN_Y;
        for (int y = cy - 8; y <= cy + 8; y++) {
            double dy = (y - cy) / 0.75;
            double rr = CROWN_R * (1 + 0.15 * Noise.fbm((x + y) / 4.0, (z - y) / 4.0, 2, SEED + 91));
            if (Math.hypot(d, dy) <= rr && get(col, y).isAir()) {
                double q = Noise.rand01(x * 5 + y, z, SEED + 92);
                set(col, y, q < 0.06 ? SHROOMLIGHT : q < 0.25 ? AZALEA : LEAVES);
            }
        }
        // 枝(幹から樹冠へ斜めに 4 本)
        for (int b = 0; b < 4; b++) {
            double ba = b * Math.PI / 2 + 0.5;
            double along = du * Math.cos(ba) + dv * Math.sin(ba), side = Math.abs(-du * Math.sin(ba) + dv * Math.cos(ba));
            if (along > 1 && along < 8 && side < 0.8) {
                int y = f + TRUNK_H - 4 + (int) Math.round(along * 0.7);
                set(col, y, LOG);
            }
        }
        // 壊れた祭壇の台(大樹の南)
        if (u >= TREE_U - 1 && u <= TREE_U + 1 && v >= 7 && v <= 8) set(col, f + 1, v == 7 ? CHISELED : CRACKED);
        // 四隅の灯り
        if ((Math.abs(u - TREE_U) == 11) && Math.abs(v) == 11) {
            set(col, f + 1, MOSSY);
            set(col, f + 2, MOSSY);
            set(col, f + 3, LANTERN);
        }
        if (d > TRUNK_R + 2 && get(col, f + 1).isAir() && get(col, f).is(Blocks.GRASS_BLOCK) && r01(x, z, 93) < 0.3) set(col, f + 1, r01(x, z, 94) < 0.5 ? FERN : SHORT_GRASS);
    }

    /** 水路の間: 両脇の浅い水路(飛び石で渡る)、柱、天井の光る茸、垂れた根。 */
    private static void vault(int x, int z, int u, int v, BlockState[] col, int f) {
        int top = f + air("vault", u, v);
        int av = Math.abs(v);
        if (av >= CHANNEL_IN && av <= CHANNEL_OUT) {
            boolean stone = false;
            for (int s : STONES) if (Math.abs(u - s) <= 1) stone = true;
            if (!stone) {
                set(col, f, WATER);
                set(col, f - 1, MOSSY);
            } else set(col, f, MOSSY);
        }
        if (av == 8 && Math.floorMod(u + 43, 6) == 0) {
            for (int y = f + 1; y <= top; y++) set(col, y, oldStone(x, y, z));
            set(col, f + 3, FROGLIGHT);
            return;
        }
        if (v == 0 && Math.floorMod(u + 1, 6) == 0) set(col, top + 1, SHROOMLIGHT);
        else if (r01(x, z, 101) < 0.18 && av < CHANNEL_IN) set(col, top, HANGING_ROOTS);
        if (av < CHANNEL_IN && av > 0 && r01(x, z, 102) < 0.2) set(col, f + 1, CARPET);
    }

    /** 主の間: 床の輪の模様、縁の柱(折れた物もある)、北の台、天井の穴の縁の根、灯り。 */
    private static void boss(int x, int z, int u, int v, BlockState[] col, int f, boolean hole) {
        double du = u - DEEP_U, dv = v - BOSS_V, d = Math.hypot(du, dv);
        int top = f + air("boss", u, v);
        double ang = Math.toDegrees(Math.atan2(dv, du));
        // 縁の柱(南の入口の前は空ける)
        if (d > 14.6 && d < 16.2 && Math.abs(Math.floorMod((int) Math.round(ang), 30) - 15) >= 12 && !(Math.abs(dv) > 10 && Math.abs(du) < 5)) {
            boolean broken = r01((int) Math.round(ang / 30), 0, 111) < 0.3;
            int hc = broken ? 3 : top - f;
            for (int y = f + 1; y <= f + hc; y++) set(col, y, oldStone(x, y, z));
            if (!broken) set(col, f + 4, FROGLIGHT);
            return;
        }
        // 北の台(宝の間への通路の両脇)
        if (dv <= -14 && dv >= -16 && Math.abs(du) >= 3 && Math.abs(du) <= 5) {
            set(col, f + 1, CHISELED);
            if (Math.abs(du) == 4 && dv == -15) set(col, f + 2, LANTERN);
            return;
        }
        // 朽ちた丸太(縁の近く)
        if (d > 11 && d < 13.5 && Math.abs(Math.floorMod((int) Math.round(ang) + 60, 120) - 60) < 4 && dv < 8) set(col, f + 1, STRIPPED);
        if (hole) {
            if (d > HOLE_R - 1.2 && r01(x, z, 112) < 0.5) set(col, top - 1, HANGING_ROOTS);
            if (get(col, f).is(Blocks.CHISELED_STONE_BRICKS)) set(col, f + 1, CARPET);
        } else if (r01(x, z, 113) < 0.1) set(col, top, HANGING_ROOTS);
    }

    /** 宝の間: 金の床の四隅に灯り。 */
    private static void reward(int x, int z, int u, int v, BlockState[] col, int f) {
        if (Math.abs(u - DEEP_U) == 3 && Math.abs(v - REWARD_V) == 3) set(col, f + 1, LANTERN);
        if (u - DEEP_U == 0 && v - REWARD_V == -4) set(col, f + 6, LANTERN_HANG);
    }

    // ---- アスレ

    /** アスレの南の縁からの距離。 */
    private static int pkA(int v) {
        return PK_V + PK_HD - v;
    }

    /** アスレの足場({床からの高さ, 種類})。足場でなければ null。 */
    @org.jetbrains.annotations.Nullable
    public static int[] parkourStep(int x, int z) {
        int u = x - CX, v = z - CZ, a = pkA(v), l = u - DEEP_U;
        if (Math.abs(l) > PK_HW || a < 0 || a > 2 * PK_HD) return null;
        if (a <= PK_ENTRY_A) return new int[] {0, 0};
        if (a >= PK_EXIT_A) return new int[] {PK_EXIT_DY, 0};
        for (int[] st : PK_STEPS) if (a >= st[0] && a <= st[1] && l == st[2]) return new int[] {st[3], st[4]};
        return null;
    }

    /** アスレの入口(南の段の真ん中)。 */
    public static net.minecraft.core.BlockPos parkourStart() {
        return new net.minecraft.core.BlockPos(CX + DEEP_U, floorY() + 1, CZ + PK_V + PK_HD - 1);
    }

    /** 明滅の足場の場所(組 g = 0・1)。 */
    public static List<net.minecraft.core.BlockPos> blinkBlocks(int g) {
        List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>();
        for (int[] st : PK_STEPS)
            if (st[4] == g + 1) for (int a = st[0]; a <= st[1]; a++) out.add(new net.minecraft.core.BlockPos(CX + DEEP_U + st[2], floorY() + st[3], CZ + PK_V + PK_HD - a));
        return out;
    }

    /** アスレの列: 苔の穴の底、石の柱(上に光る苔石)、明滅の足場(彫った石。下は空)、吊り灯り。上は丘の土。 */
    private static void parkour(int x, int z, int u, int v, BlockState[] col, int f) {
        int bottom = f - PK_PIT, top = f + PK_AIR;
        for (int y = ground() - 4; y < bottom; y++) set(col, y, oldStone(x, y, z));
        set(col, bottom, r01(x, z, 131) < 0.5 ? MOSS : MOSSY);
        for (int y = bottom + 1; y <= top; y++) set(col, y, AIR);
        if (r01(x, z, 132) < 0.15) set(col, bottom + 1, FERN);
        set(col, top + 1, BRICKS);
        int mt = Math.max(moundTop(u, v), top + 3);
        for (int y = top + 2; y < mt; y++) set(col, y, DIRT);
        set(col, mt, GRASS);
        for (int y = mt + 1; y <= mt + 40; y++) set(col, y, AIR);
        int[] st = parkourStep(x, z);
        if (st != null) {
            int t = f + st[0], a = pkA(v);
            if (st[1] != 0) set(col, t, CHISELED);
            else if (a <= PK_ENTRY_A || a >= PK_EXIT_A) {
                for (int y = bottom + 1; y <= t; y++) set(col, y, y == t ? BRICKS : oldStone(x, y, z));
            } else {
                for (int y = bottom + 1; y < t; y++) set(col, y, oldStone(x, y, z));
                set(col, t, MOSSY);
                set(col, t - 1, FROGLIGHT);
            }
        }
        int a = pkA(v), l = u - DEEP_U;
        if (Math.floorMod(a, 5) == 3 && Math.abs(l) == 4) set(col, top, LANTERN_HANG);
        else if (r01(x, z, 133) < 0.1) set(col, top, HANGING_ROOTS);
    }

    /** 影の間の燭台の台の位置(u, v。部屋の中心から)。燭台(world/Candlestand)はこの上に立つ。 */
    public static final int[][] CANDLE_SPOTS = {{-6, -4}, {6, -4}, {-6, 4}, {6, 4}, {0, -5}, {0, 5}};

    /**
     * 影の間: 灯りの無い影絵の舞台。東西の壁に影を映す白い漆喰の幕(方解石)、天井から垂れた根、燭台の台(彫った石)。
     * 灯りのブロックは置かない(燭台は物で、灯すと見えない灯りのブロックを置く: world/Candlestand)。
     */
    private static void shadow(int x, int z, int u, int v, BlockState[] col, int f) {
        int du = u - DEEP_U, dv = v - SHADOW_V;
        for (int[] c : CANDLE_SPOTS) if (du == c[0] && dv == c[1]) set(col, f, CHISELED);
        // 東西の壁の際の幕(床から 1 段上〜天井の 1 段下)。南北の通路の前は空ける
        if (Math.abs(du) == SHADOW_HW && Math.abs(dv) <= SHADOW_HD - 1) {
            for (int y = f + 2; y <= f + SHADOW_AIR - 1; y++) set(col, y, CALCITE);
            return;
        }
        // 隅の柱
        if (Math.abs(du) >= SHADOW_HW - 1 && Math.abs(dv) >= SHADOW_HD - 1) {
            for (int y = f + 1; y <= f + SHADOW_AIR; y++) set(col, y, oldStone(x, y, z));
            return;
        }
        if (r01(x, z, 121) < 0.12) set(col, f + SHADOW_AIR, HANGING_ROOTS);
    }
}
