package com.mmmo.world;

import com.mmmo.world.DungeonLayout.Corridor;
import com.mmmo.world.DungeonLayout.Kind;
import com.mmmo.world.DungeonLayout.Plan;
import com.mmmo.world.DungeonLayout.Room;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * ノクト湿地のダンジョン 1 つ目「死者の都」(P4。Lv50。純関数。配置 A「生者の街を写した墳丘の街」: 依頼者の決定 2026-11-14)。
 * 死者たちの願いが、王都ヴェルの街並みを墓で作り直した街。凝灰岩の墓が通り・広場・区画に並び、墓の中は家の間取りを写す。
 * 南の門の前(墓守の村ナモリからの道の終わり)→ 墓の通り(両側に四角い墓の家並み、扉は通りへ)→ 墳丘の広場(小さな墳丘 4 つ)→
 * 大墳丘の羨道 → 王宮を写した前室(柱と石の寝台)→ 主の間(持ち送りの丸天井 = 同心の輪を少しずつ狭めて積む)→ 宝の間。
 * 床は全部同じ高さ(floorY)。通りと広場は空が見え、前室から奥は大墳丘の中。
 * 参考: チェルヴェテリのバンディタッチャ墓地(街のような配置、家を写した墓、墳丘の円い基部と同心の輪の擬似ドーム、糸杉と笠松)。
 * u = x − CX(東が +)、v = z − CZ(南が +)。進行は DungeonRun、定義は rpg/dungeons/dead_city.json。
 */
public final class DeadCityLayout {

    public static final String ID = "dead_city";
    public static final int CX = 1720, CZ = -2120;
    /** 通路の空き、基壇の高さ(周りの地面から)、混ぜる幅。 */
    public static final int CORRIDOR_AIR = 4, PLINTH = 1, BLEND = 18;
    /** 墓の家の壁の高さ、広場の塀の高さ、街の塀の高さ(床から)。 */
    public static final int TOMB_H = 4, FORUM_WALL = 6, WALL_H = 5;
    /** 大墳丘: 中心の v・半径・円い基部の高さ・ドームの高さ(基部の上から)。 */
    public static final int TU_V = -66, TU_R = 40, DRUM = 6, DOME = 20;
    /** 街の塀の v(2 列)と、基壇の範囲。 */
    public static final int WALL_V = 56, P_U = 52, P_V0 = -110, P_V1 = 74;

    private static final int SEED = WorldShape.SEED + 4500;

    /**
     * アスレ(依頼者の指示 2026-11-28。ノクトの死者の都は見えない足場): 広場と前室の間の羨道に掘った竪穴。真ん中の v・半分の幅・半分の長さ・穴の深さ・天井までの空き。進むのは北。
     * 足場(南の縁からの距離 a、横 l、床からの高さ dy、見えない足場なら 1)。見えない足場は透明な壁で、時々魂の火が上に灯る。入口の段(a ≤ 1)と出口の段(a ≥ 11)は床の高さ。
     */
    public static final int PK_V = -24, PK_HW = 6, PK_HD = 6, PK_PIT = 6, PK_AIR = 7;
    public static final int[][] PK_STEPS = {{3, 0, 0, 1}, {5, -1, 1, 1}, {7, 1, 1, 0}, {9, 0, 1, 1}};
    public static final int PK_ENTRY_A = 1, PK_EXIT_A = 11;

    public static final Plan PLAN = new Plan(List.of(
            new Room("entry", Kind.ENTRY, CX, CZ + 64, 7, 5, 6),
            new Room("street", Kind.HALL, CX, CZ + 38, 5, 16, 8),
            new Room("forum", Kind.HALL, CX, CZ, 15, 15, 12),
            new Room("parkour", Kind.PARKOUR, CX, CZ + PK_V, PK_HW, PK_HD, PK_AIR),
            new Room("atrium", Kind.HALL, CX, CZ - 42, 9, 9, 6),
            new Room("boss", Kind.BOSS, CX, CZ - 74, 15, 15, 16),
            new Room("reward", Kind.REWARD, CX, CZ - 99, 4, 4, 6)),
            List.of(
            new Corridor("to_street", CX, CZ + 58, CX, CZ + 55),
            new Corridor("to_forum", CX, CZ + 21, CX, CZ + 16),
            new Corridor("to_atrium", CX, CZ - 16, CX, CZ + PK_V + PK_HD + 1),
            new Corridor("to_atrium_b", CX, CZ + PK_V - PK_HD - 1, CX, CZ - 32),
            new Corridor("to_boss", CX, CZ - 52, CX, CZ - 58),
            new Corridor("to_reward", CX, CZ - 90, CX, CZ - 94)));

    /** 描く範囲。 */
    public static final int X0 = CX - P_U - BLEND - 2, X1 = CX + P_U + BLEND + 2, Z0 = CZ + P_V0 - BLEND - 2, Z1 = CZ + P_V1 + BLEND + 2;

    /** 外の小さな墳丘(u, v, 半径)と、笠松(u, v)。 */
    private static final int[][] MOUNDS = {{-30, -6, 7}, {31, -2, 8}, {-34, -40, 6}, {35, -46, 7}, {-27, 37, 5}, {28, 33, 6}};
    private static final int[][] FORUM_MOUNDS = {{-9, -9}, {9, -9}, {-9, 9}, {9, 9}};
    private static final int[][] PINES = {{-47, 12}, {47, 20}, {-46, -22}, {46, -14}, {-22, 68}, {24, 67}, {-47, 48}, {47, 50}, {-46, -70}, {47, -80}};

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), STONE = of(Blocks.STONE), DIRT = of(Blocks.DIRT), GRASS = of(Blocks.GRASS_BLOCK),
            TUFF = of(Blocks.TUFF), TUFF_BRICKS = of(Blocks.TUFF_BRICKS), POLISHED_TUFF = of(Blocks.POLISHED_TUFF), CHISELED_TUFF = of(Blocks.CHISELED_TUFF),
            CHISELED_BRICKS = of(Blocks.CHISELED_TUFF_BRICKS), MOSSY = of(Blocks.MOSSY_COBBLESTONE), MOSS = of(Blocks.MOSS_BLOCK), COARSE = of(Blocks.COARSE_DIRT),
            PACKED_MUD = of(Blocks.PACKED_MUD), GRAVEL = of(Blocks.GRAVEL), BLACKSTONE = of(Blocks.POLISHED_BLACKSTONE), SOUL_LANTERN = of(Blocks.SOUL_LANTERN),
            SOUL_HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), GOLD = of(Blocks.GOLD_BLOCK),
            SPRUCE_LOG = of(Blocks.SPRUCE_LOG), SPRUCE_LEAVES = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true),
            PINE_LEAVES = Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true),
            SHORT_GRASS = of(Blocks.SHORT_GRASS), DEAD_BUSH = of(Blocks.DEAD_BUSH), TUFF_WALL = of(Blocks.TUFF_BRICK_WALL),
            BED = Blocks.TUFF_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            CANDLE = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true);

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.TUFF, Blocks.TUFF_BRICKS, Blocks.POLISHED_TUFF,
            Blocks.CHISELED_TUFF, Blocks.CHISELED_TUFF_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.MOSS_BLOCK, Blocks.COARSE_DIRT, Blocks.PACKED_MUD, Blocks.GRAVEL,
            Blocks.POLISHED_BLACKSTONE, Blocks.SOUL_LANTERN, Blocks.GOLD_BLOCK, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.SHORT_GRASS,
            Blocks.DEAD_BUSH, Blocks.TUFF_BRICK_WALL, Blocks.TUFF_BRICK_SLAB, Blocks.TUFF_BRICK_STAIRS, Blocks.CANDLE, Blocks.BARRIER, Blocks.SOUL_SAND, Blocks.BONE_BLOCK);

    private DeadCityLayout() {}

    private static final class Ground {
        /** 周りの地面(街の真ん中の元の地面)。 */
        static final int G = WorldShape.height(CX, CZ);
    }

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

    /** 進行の「中」(門の前と門の通路を除く部屋と通路、床から 32 まで)。 */
    public static boolean inside(int x, double y, int z) {
        if (!covers(x, z) || y > floorY() + 32) return false;
        for (Room r : PLAN.rooms()) if (r.kind() != Kind.ENTRY && r.contains(x, z)) return true;
        for (Corridor c : PLAN.corridors()) if (!c.id().equals("to_street") && c.contains(x, z)) return true;
        return false;
    }

    /** 門の前(入口の外)。 */
    public static int[] entrance() {
        return new int[] {CX, floorY() + 1, CZ + 64};
    }

    /** 道の終わり(基壇の南の外)。 */
    public static int[] approach() {
        return new int[] {CX, WorldShape.standY(CX, CZ + P_V1 + 8), CZ + P_V1 + 8};
    }

    public static boolean clearOfTrees(double x, double z) {
        return x >= X0 - 4 && x <= X1 + 4 && z >= Z0 - 4 && z <= Z1 + 4;
    }

    // ---- 形

    private static double rectDist(double u, double v, double u0, double u1, double v0, double v1) {
        double du = Math.max(u0 - u, u - u1), dv = Math.max(v0 - v, v - v1);
        return Math.hypot(Math.max(du, 0), Math.max(dv, 0)) + Math.min(Math.max(du, dv), 0);
    }

    /** 基壇の距離(負 = 中。角を丸める)。 */
    static double sdPlinth(int u, int v) {
        double r = 12;
        return rectDist(u, v, -P_U + r, P_U - r, P_V0 + r, P_V1 - r) - r;
    }

    /** 大墳丘の中心からの距離。 */
    static double tumulus(int u, int v) {
        return Math.hypot(u, v - TU_V);
    }

    /** 大墳丘の上の地面の高さ(基部の縁で DRUM、真ん中で DRUM + DOME)。 */
    static int dome(double d) {
        double s = Math.max(0, 1 - Math.pow(d / (TU_R - 2), 2));
        return floorY() + DRUM + (int) Math.round(DOME * Math.sqrt(s));
    }

    @org.jetbrains.annotations.Nullable
    static String interior(int x, int z) {
        for (Room r : PLAN.rooms()) if (r.contains(x, z)) return r.id();
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return c.id();
        return null;
    }

    /** 空の見える部屋と通路の壁の持ち主(2 マス以内で一番近い物)。大墳丘の中の部屋は墳丘の塊が壁になる。 */
    @org.jetbrains.annotations.Nullable
    static String ringOwner(int x, int z) {
        String best = null;
        double bd = 2.5;
        for (Room r : PLAN.rooms()) {
            if (r.kind() == Kind.ENTRY || covered(r.id())) continue;
            double d = rectDist(x, z, r.x() - r.hw(), r.x() + r.hw(), r.z() - r.hd(), r.z() + r.hd());
            if (d > 0 && d < bd) {
                bd = d;
                best = r.id();
            }
        }
        for (Corridor c : PLAN.corridors()) {
            if (covered(c.id())) continue;
            double d = rectDist(x, z, Math.min(c.x0(), c.x1()) - 1, Math.max(c.x0(), c.x1()) + 1, Math.min(c.z0(), c.z1()) - 1, Math.max(c.z0(), c.z1()) + 1);
            if (d > 0 && d < bd) {
                bd = d;
                best = c.id();
            }
        }
        return best;
    }

    /** 大墳丘の中の部屋か通路か(羨道は墳丘の中の所だけ)。 */
    static boolean covered(String id) {
        return switch (id) {
            case "atrium", "boss", "reward", "to_boss", "to_reward" -> true;
            default -> false;
        };
    }

    /** 部屋の天井までの空き。主の間は持ち送りの丸天井(外から 1.4 ごとに 1 段高くなる同心の輪)。 */
    static int air(String id, int u, int v) {
        return switch (id) {
            case "atrium" -> 6;
            case "parkour" -> PK_AIR;
            case "boss" -> 4 + Math.max(0, (int) ((15.5 - Math.hypot(u, v + 74)) / 1.4));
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

    /** 古びた凝灰岩(凝灰岩・凝灰岩のレンガ・苔)。 */
    private static BlockState oldTuff(int x, int y, int z) {
        double r = Noise.rand01(x * 7 + y, z * 3 - y, SEED + 5);
        return r < 0.45 ? TUFF_BRICKS : r < 0.75 ? TUFF : r < 0.85 ? POLISHED_TUFF : MOSSY;
    }

    /** 地面を ny まで(上は空気、一番上は top)。 */
    private static void earth(BlockState[] col, int h, int ny, BlockState top) {
        for (int y = Math.min(h, ny) - 4; y < ny; y++) set(col, y, y < ny - 3 ? STONE : DIRT);
        set(col, ny, top);
        for (int y = ny + 1; y <= Math.max(h, ny) + 40; y++) set(col, y, AIR);
    }

    /** 列 (x, z) に死者の都を描く。地面の一番上 h。描いたら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        boolean drawn = overlay0(x, z, col, h);
        // アスレの穴の周り 2 マスは穴の底まで石(地下水を入れない)
        if (drawn && Math.abs(x - CX) <= PK_HW + 2 && Math.abs(z - CZ - PK_V) <= PK_HD + 2 && !(Math.abs(x - CX) <= PK_HW && Math.abs(z - CZ - PK_V) <= PK_HD)) {
            int f = floorY();
            for (int y = f - PK_PIT - 2; y < f; y++) {
                BlockState b = get(col, y);
                if (b.isAir() || b.is(Blocks.WATER)) set(col, y, oldTuff(x, y, z));
            }
        }
        return drawn;
    }

    private static boolean overlay0(int x, int z, BlockState[] col, int h) {
        if (!covers(x, z)) return false;
        int u = x - CX, v = z - CZ, f = floorY();
        double sd = sdPlinth(u, v);
        if (sd > BLEND) return false;
        String in = interior(x, z);
        if (in != null) {
            room(in, x, z, u, v, col, h, f);
            return true;
        }
        double d = tumulus(u, v);
        if (d <= TU_R) {
            mound(x, z, u, v, col, h, f, d);
            return true;
        }
        String ring = ringOwner(x, z);
        if (ring != null) {
            wall(ring, x, z, u, v, col, h, f);
            return true;
        }
        if (sd <= 0) {
            earth(col, h, f, street(x, z));
            scenery(x, z, u, v, col, f, sd);
            return true;
        }
        // 周りの地面へ混ぜる
        double t = Math.max(0, Math.min(1, sd / BLEND));
        t = t * t * (3 - 2 * t);
        int base = (int) Math.round(f + (h - f) * t);
        earth(col, h, base, r01(x, z, 21) < 0.2 ? COARSE : GRASS);
        if (r01(x, z, 22) < 0.08) set(col, base + 1, r01(x, z, 23) < 0.3 ? DEAD_BUSH : SHORT_GRASS);
        return true;
    }

    /** 通りの土(踏み固めた土・粗い土・砂利・凝灰岩)。 */
    private static BlockState street(int x, int z) {
        double r = r01(x, z, 31);
        return r < 0.35 ? PACKED_MUD : r < 0.55 ? COARSE : r < 0.65 ? GRAVEL : r < 0.85 ? TUFF : MOSS;
    }

    // ---- 部屋

    private static void room(String id, int x, int z, int u, int v, BlockState[] col, int h, int f) {
        for (int y = Math.min(h, f) - 4; y < f; y++) set(col, y, y < f - 3 ? STONE : TUFF);
        set(col, f, floorBlock(id, x, z, u, v));
        boolean cov = covered(id) || (id.equals("to_atrium") || id.equals("to_atrium_b") || id.equals("parkour")) && tumulus(u, v) <= TU_R;
        int airTop = cov ? f + air(id, u, v) : Math.max(h, f) + 40;
        for (int y = f + 1; y <= airTop; y++) set(col, y, AIR);
        if (cov) {
            // 天井(持ち送りの段)と、その上は墳丘の塊
            double d = tumulus(u, v);
            int top = Math.max(dome(d), airTop + 3);
            set(col, airTop + 1, id.equals("boss") ? TUFF_BRICKS : oldTuff(x, airTop + 1, z));
            for (int y = airTop + 2; y < top; y++) set(col, y, y < f + DRUM ? TUFF : DIRT);
            set(col, top, GRASS);
            for (int y = top + 1; y <= top + 40; y++) set(col, y, AIR);
        } else if (id.startsWith("to_")) {
            // 空の見える通路: 塀を抜ける門(上に梁)。南の門は高い門の塔の間
            int lintel = f + CORRIDOR_AIR + 1, top = id.equals("to_street") ? f + WALL_H + 3 : id.equals("to_forum") ? f + FORUM_WALL : f + WALL_H;
            if (id.equals("to_atrium") && v > -18) top = f + FORUM_WALL;
            if (id.equals("parkour")) top = f + WALL_H;
            for (int y = lintel; y <= top; y++) set(col, y, y == lintel ? CHISELED_BRICKS : oldTuff(x, y, z));
            if (id.equals("to_street") && u == 0) set(col, lintel - 1, SOUL_HANG);
        }
        switch (id) {
            case "street" -> street(x, z, u, v, col, f);
            case "forum" -> forum(x, z, u, v, col, f);
            case "atrium" -> atrium(x, z, u, v, col, f);
            case "boss" -> boss(x, z, u, v, col, f);
            case "parkour" -> parkour(x, z, u, v, col, f);
            case "reward" -> {
                if (Math.abs(u) == 3 && Math.abs(v + 99) == 3) set(col, f + 1, SOUL_LANTERN);
                if (u == 0 && v + 99 == 0) set(col, f + 6, SOUL_HANG);
            }
            default -> { }
        }
    }

    // ---- アスレ

    /** アスレの南の縁からの距離。 */
    private static int pkA(int v) {
        return PK_V + PK_HD - v;
    }

    /** アスレの足場({床からの高さ, 見えない足場なら 1})。足場でなければ null。 */
    @org.jetbrains.annotations.Nullable
    public static int[] parkourStep(int x, int z) {
        int u = x - CX, v = z - CZ, a = pkA(v);
        if (Math.abs(u) > PK_HW || a < 0 || a > 2 * PK_HD) return null;
        if (a <= PK_ENTRY_A || a >= PK_EXIT_A) return new int[] {0, 0};
        for (int[] st : PK_STEPS) if (a == st[0] && u == st[1]) return new int[] {st[2], st[3]};
        return null;
    }

    /** アスレの入口(南の段の真ん中)。 */
    public static net.minecraft.core.BlockPos parkourStart() {
        return new net.minecraft.core.BlockPos(CX, floorY() + 1, CZ + PK_V + PK_HD);
    }

    /** 見えない足場の場所。 */
    public static List<net.minecraft.core.BlockPos> ghosts() {
        List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>();
        for (int[] st : PK_STEPS) if (st[3] == 1) out.add(new net.minecraft.core.BlockPos(CX + st[1], floorY() + st[2], CZ + PK_V + PK_HD - st[0]));
        return out;
    }

    /** アスレの列: 竪穴(底は魂の砂と骨)、見えない足場、崩れた柱の足場、入口と出口の段。 */
    private static void parkour(int x, int z, int u, int v, BlockState[] col, int f) {
        int bottom = f - PK_PIT;
        for (int y = bottom - 2; y < bottom; y++) set(col, y, STONE);
        set(col, bottom, r01(x, z, 91) < 0.7 ? of(Blocks.SOUL_SAND) : of(Blocks.BONE_BLOCK));
        for (int y = bottom + 1; y <= f; y++) set(col, y, AIR);
        int[] st = parkourStep(x, z);
        if (st == null) return;
        int t = f + st[0];
        if (st[1] == 1) {
            set(col, t, of(Blocks.BARRIER));
            return;
        }
        for (int y = bottom + 1; y < t; y++) set(col, y, oldTuff(x, y, z));
        int a = pkA(v);
        set(col, t, a <= PK_ENTRY_A || a >= PK_EXIT_A ? TUFF_BRICKS : CHISELED_TUFF);
        if ((a == 0 || a == 2 * PK_HD) && Math.abs(u) == PK_HW - 1) set(col, t + 1, SOUL_LANTERN);
    }

    private static BlockState floorBlock(String id, int x, int z, int u, int v) {
        double r = r01(x, z, 71);
        return switch (id) {
            case "street", "to_street", "to_forum" -> r < 0.4 ? PACKED_MUD : r < 0.6 ? COARSE : r < 0.8 ? TUFF : TUFF_BRICKS;
            case "forum" -> {
                double dd = Math.hypot(u, v);
                if (dd < 2.5) yield CHISELED_TUFF;
                if (dd > 5 && dd < 6.2) yield POLISHED_TUFF;
                yield r < 0.15 ? MOSS : TUFF_BRICKS;
            }
            case "boss" -> {
                double dd = Math.hypot(u, v + 74);
                if (dd < 2.5) yield CHISELED_BRICKS;
                if (Math.floorMod((int) dd, 4) == 0) yield POLISHED_TUFF;
                yield TUFF_BRICKS;
            }
            case "reward" -> Math.abs(u) <= 1 && Math.abs(v + 99) <= 1 ? GOLD : CHISELED_BRICKS;
            case "atrium" -> Math.floorMod(u + v, 2) == 0 ? POLISHED_TUFF : TUFF_BRICKS;
            default -> r < 0.1 ? MOSS : oldTuff(x, 3, z);
        };
    }

    /** 墓の通り: 両脇に魂の灯りの石柱(8 ごと)。 */
    private static void street(int x, int z, int u, int v, BlockState[] col, int f) {
        if (Math.abs(u) == 4 && Math.floorMod(v - 26, 8) == 0) {
            set(col, f + 1, CHISELED_TUFF);
            set(col, f + 2, TUFF_WALL);
            set(col, f + 3, SOUL_LANTERN);
        }
    }

    /** 墳丘の広場: 四隅の小さな墳丘(低い基部と草の丸屋根、扉は真ん中へ)と、真ん中の石の台の灯り。 */
    private static void forum(int x, int z, int u, int v, BlockState[] col, int f) {
        for (int[] m : FORUM_MOUNDS) {
            double d = Math.hypot(u - m[0], v - m[1]);
            if (d > 3.4) continue;
            int top = f + 2 + (int) Math.round(2 * Math.sqrt(Math.max(0, 1 - d * d / 11.6)));
            for (int y = f + 1; y <= top; y++) set(col, y, d > 2.4 && y <= f + 2 ? TUFF_BRICKS : y == top ? GRASS : DIRT);
            // 扉(真ん中へ向く面の暗い戸口)
            int du = Integer.signum(-m[0]), dv = Integer.signum(-m[1]);
            if ((u - m[0]) * du + (v - m[1]) * dv >= 2.4 && Math.abs((u - m[0]) * dv - (v - m[1]) * du) <= 0.5) set(col, f + 1, BLACKSTONE);
            return;
        }
        if (u == 0 && v == 0) {
            set(col, f + 1, CHISELED_BRICKS);
            set(col, f + 2, SOUL_LANTERN);
        } else if (Math.abs(u) + Math.abs(v) == 1) set(col, f + 1, CANDLE);
    }

    /** 王宮を写した前室: 2 列の柱(天井まで)、両の壁際に石の寝台(頭の側に枕の石)、天井から魂の灯り。 */
    private static void atrium(int x, int z, int u, int v, BlockState[] col, int f) {
        int lv = v + 42;
        if (Math.abs(u) == 4 && Math.floorMod(lv, 4) == 2) {
            for (int y = f + 1; y <= f + 6; y++) set(col, y, y == f + 1 || y == f + 6 ? CHISELED_BRICKS : POLISHED_TUFF);
            return;
        }
        if (Math.abs(u) >= 8 && Math.floorMod(lv, 3) != 0 && Math.abs(lv) <= 7) {
            set(col, f + 1, Math.abs(u) == 9 ? POLISHED_TUFF : BED);
            if (Math.abs(u) == 9 && Math.floorMod(lv, 3) == 1) set(col, f + 2, CANDLE);
            return;
        }
        if (u == 0 && Math.floorMod(lv, 6) == 0) set(col, f + 6, SOUL_HANG);
    }

    /** 主の間: 持ち送りの丸天井、壁際の石棺(8 方)、北の玉座、真上から魂の灯り。 */
    private static void boss(int x, int z, int u, int v, BlockState[] col, int f) {
        int bv = v + 74;
        double d = Math.hypot(u, bv);
        if (u == 0 && bv == 0) set(col, f + air("boss", u, v), SOUL_HANG);
        // 北の玉座(背もたれ・肘掛け)
        if (bv <= -12 && bv >= -13 && Math.abs(u) <= 1) {
            if (bv == -13) for (int y = f + 1; y <= f + 3; y++) set(col, y, y == f + 3 && u == 0 ? CHISELED_BRICKS : POLISHED_TUFF);
            else set(col, f + 1, u == 0 ? stair(Blocks.TUFF_BRICK_STAIRS, Direction.SOUTH) : TUFF_WALL);
            return;
        }
        if (d > 13 && d < 14.6) {
            double a = Math.toDegrees(Math.atan2(bv, u));
            int k = (int) Math.round(a / 45.0);
            if (Math.abs(a - k * 45) < 6 && k != -2 && k != 2) {
                set(col, f + 1, POLISHED_TUFF);
                set(col, f + 2, BED);
                if (r01(x, z, 81) < 0.5) set(col, f + 3, CANDLE);
            }
        }
    }

    private static BlockState stair(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    // ---- 壁

    /** 空の見える部屋と通路の壁。通り = 四角い墓の家の正面(扉は通りへ)、広場 = 高い塀、通路 = 塀。 */
    private static void wall(String owner, int x, int z, int u, int v, BlockState[] col, int h, int f) {
        for (int y = Math.min(h, f) - 4; y <= f; y++) set(col, y, oldTuff(x, y, z));
        int top = switch (owner) {
            case "street" -> v >= 55 || v <= 21 ? f + WALL_H : f + TOMB_H;
            case "forum" -> f + FORUM_WALL;
            default -> f + WALL_H;
        };
        for (int y = f + 1; y <= top; y++) set(col, y, oldTuff(x, y, z));
        for (int y = top + 1; y <= Math.max(h, top) + 40; y++) set(col, y, AIR);
        if (owner.equals("street") && top == f + TOMB_H) {
            // 墓の家の正面: 草の屋根、6 ごとに暗い戸口(彫りの石の梁)
            set(col, top, CHISELED_TUFF);
            set(col, top + 1, GRASS);
            boolean door = Math.floorMod(v - 22, 6) == 3;
            if (door && Math.abs(u) == 6) {
                set(col, f + 1, AIR);
                set(col, f + 2, AIR);
                set(col, f + 3, CHISELED_BRICKS);
            }
            if (door && Math.abs(u) == 7) {
                set(col, f + 1, BLACKSTONE);
                set(col, f + 2, BLACKSTONE);
            }
            return;
        }
        if (owner.equals("forum")) {
            set(col, f + 4, CHISELED_TUFF);
            if (Math.floorMod(u + v, 2) == 0) set(col, top + 1, TUFF_BRICKS);
            if (Math.floorMod(u + v, 8) == 0) set(col, top + 2, SOUL_LANTERN);
        }
    }

    // ---- 大墳丘

    /** 大墳丘: 凝灰岩の円い基部(上に彫りの石の帯)と、草の丸屋根。中は詰まった塊(部屋は room が掘る)。 */
    private static void mound(int x, int z, int u, int v, BlockState[] col, int h, int f, double d) {
        for (int y = Math.min(h, f) - 4; y <= f; y++) set(col, y, TUFF);
        if (d > TU_R - 2) {
            for (int y = f + 1; y <= f + DRUM; y++) set(col, y, y == f + DRUM ? CHISELED_TUFF : oldTuff(x, y, z));
            for (int y = f + DRUM + 1; y <= Math.max(h, f) + 50; y++) set(col, y, AIR);
            return;
        }
        int top = dome(d);
        for (int y = f + 1; y < top; y++) set(col, y, y <= f + DRUM ? TUFF : DIRT);
        set(col, top, r01(x, z, 91) < 0.15 ? MOSS : GRASS);
        for (int y = top + 1; y <= top + 40; y++) set(col, y, AIR);
        if (r01(x, z, 92) < 0.1) set(col, top + 1, SHORT_GRASS);
        // 羨道の口(彫りの石の枠)
        if (d > TU_R - 3.5 && Math.abs(u) == 2 && v > TU_V) for (int y = f + 1; y <= f + CORRIDOR_AIR + 1; y++) set(col, y, CHISELED_BRICKS);
    }

    // ---- 外の街並み

    /** 街の塀、墓の家並み(区画ごと)、外の小さな墳丘、糸杉と笠松。 */
    private static void scenery(int x, int z, int u, int v, BlockState[] col, int f, double sd) {
        int au = Math.abs(u);
        // 笠松(幹と平たい樹冠)
        for (int[] p : PINES) {
            double dp = Math.hypot(u - p[0], v - p[1]);
            if (dp < 0.5) {
                for (int y = f + 1; y <= f + 7; y++) set(col, y, SPRUCE_LOG);
                set(col, f + 8, PINE_LEAVES);
                return;
            }
            if (dp <= 3.2) {
                set(col, f + 7, PINE_LEAVES);
                if (dp <= 2.2) set(col, f + 8, PINE_LEAVES);
                return;
            }
        }
        // 街の塀(南の門の両脇に塔)
        if ((v == WALL_V || v == WALL_V + 1) && au <= 46) {
            boolean tower = au >= 2 && au <= 4;
            int top = f + (tower ? WALL_H + 3 : WALL_H);
            for (int y = f + 1; y <= top; y++) set(col, y, oldTuff(x, y, z));
            if (!tower && Math.floorMod(u, 2) == 0) set(col, top + 1, TUFF_BRICKS);
            if (tower && au == 3) set(col, top + 1, SOUL_LANTERN);
            return;
        }
        if (sd > -3 || v > WALL_V + 1) {
            if (au > 9) cypress(x, z, col, f, 0.02);
            return;
        }
        // 外の小さな墳丘
        for (int[] m : MOUNDS) {
            double dm = Math.hypot(u - m[0], v - m[1]);
            if (dm > m[2]) continue;
            int top = f + 2 + (int) Math.round(m[2] * 0.6 * Math.sqrt(Math.max(0, 1 - dm * dm / (m[2] * m[2]))));
            for (int y = f + 1; y <= top; y++) set(col, y, dm > m[2] - 1 && y <= f + 2 ? TUFF_BRICKS : y == top ? GRASS : DIRT);
            if (dm > m[2] - 1 && Math.abs(v - m[1]) <= 0.5 && Math.abs(u - m[0]) > 0) set(col, f + 1, BLACKSTONE);
            return;
        }
        // 通りの墓の家並みの裏(通りの壁の外、8〜13)
        if (au >= 8 && au <= 13 && v >= 20 && v <= 55) {
            tomb(x, z, u, v, col, f, Math.floorMod(v - 22, 12) < 6 ? 0 : 1, au == 13 && Math.floorMod(v - 22, 6) == 3);
            return;
        }
        // 区画(通りは 11 ごとと 9 ごと)。広場・通り・大墳丘・羨道の周りは空ける
        boolean keep = au <= 19 && Math.abs(v) <= 19 || au <= 14 && v >= 18 || tumulus(u, v) <= TU_R + 3 || au <= 4 && v >= -30 && v <= -14 || au > 42;
        if (keep) {
            cypress(x, z, col, f, 0.01);
            return;
        }
        int a = Math.floorMod(au - 16, 11), b = Math.floorMod(v + 30, 9);
        if (a <= 2 || b <= 1) {
            cypress(x, z, col, f, 0.008);
            return;
        }
        boolean door = (a == 3 || a == 10) && b == 5;
        tomb(x, z, u, v, col, f, Noise.hash((au - 16) / 11, (v + 30) / 9, SEED + 7) & 1, door);
    }

    /** 四角い墓の家: 凝灰岩の壁(高さ 4〜5)、彫りの石の帯、草の屋根、通りに面した暗い戸口。 */
    private static void tomb(int x, int z, int u, int v, BlockState[] col, int f, int tall, boolean door) {
        int top = f + TOMB_H + tall;
        for (int y = f + 1; y < top; y++) set(col, y, oldTuff(x, y, z));
        set(col, top, CHISELED_TUFF);
        set(col, top + 1, r01(x, z, 101) < 0.2 ? MOSS : GRASS);
        if (r01(x, z, 102) < 0.08) set(col, top + 2, SHORT_GRASS);
        if (door) {
            set(col, f + 1, BLACKSTONE);
            set(col, f + 2, BLACKSTONE);
        }
    }

    /** 糸杉(細く高い針葉の柱)。 */
    private static void cypress(int x, int z, BlockState[] col, int f, double p) {
        if (r01(x, z, 111) >= p || !get(col, f + 1).isAir()) return;
        int hh = 6 + (int) (r01(z, x, 112) * 4);
        set(col, f + 1, SPRUCE_LOG);
        set(col, f + 2, SPRUCE_LOG);
        for (int y = f + 3; y <= f + hh; y++) set(col, y, SPRUCE_LEAVES);
    }
}
