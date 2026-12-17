package com.mmmo.world;

import com.mmmo.world.DungeonLayout.Corridor;
import com.mmmo.world.DungeonLayout.Kind;
import com.mmmo.world.DungeonLayout.Plan;
import com.mmmo.world.DungeonLayout.Room;
import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * ノクト湿地のダンジョン 2 つ目「人形師の館」(P4。Lv45。純関数。配置 A「劇場になった館」: 依頼者の決定 2026-11-14)。
 * 人形の枯れ林の奥の、糸に吹かれた貴族の館。館の奥方の「家族をずっと手元に置きたい」願いが裏返り(支配 → 操る)、館は人形劇場になった。
 * 西の門の前(街道からの小径の終わり)→ 糸の張った枯れ木の前庭(空が見える。波 2)→ 人形の並ぶ大広間(天井から鎖の糸で吊られた人形。波 2)→
 * 楽屋の回廊(吊られた人形の列と蝋燭。波 2)→ 主の間 = 館の中の人形劇場(円い客席・東の舞台と幕・天井の簀の子から垂れる糸。主は糸繰りの女王)→ 宝の間。
 * 床は全部同じ高さ(floorY)。前庭だけ空が見え、大広間から奥は館の中。
 * 参考: 文楽(1 体の人形を 3 人で操る。人形遣いは黒衣で見えない者として扱う)、ネルスキュラ(天井の糸から振り子で飛びかかる)。形・名前は写さない。
 * u = x − CX(東が +)、v = z − CZ(南が +)。進行は DungeonRun、定義は rpg/dungeons/puppet_manor.json。
 */
public final class PuppetManorLayout {

    public static final String ID = "puppet_manor";
    public static final int CX = 1760, CZ = -2490;
    /** 通路の空き、基壇の高さ(周りの地面から)、混ぜる幅。 */
    public static final int CORRIDOR_AIR = 4, PLINTH = 1, BLEND = 16;
    /** 基壇の範囲(u, v)。館の外壁の範囲(u, v)。軒の高さ(床から: 前の棟・劇場の棟)と、劇場の棟が始まる u。前庭の塀の高さ。 */
    public static final int P_U0 = -70, P_U1 = 96, P_V = 30, SH_U0 = -24, SH_U1 = 90, SH_V = 18, EAVE_FRONT = 10, EAVE_THEATER = 18, THEATER_U = 24, GARDEN_WALL = 3;
    /** 主の間(劇場)の中心の u。舞台の縁(主の間の中心からの u)と、舞台の口の半分の幅。 */
    public static final int BOSS_U = 62, STAGE_U = 7, STAGE_HALF = 6;
    /**
     * 宝の間の真ん中(u)。アスレを足した時に、劇場(主の間)と宝の間を東へ 20 ずらした(2026-11-28。前は主の間 42・宝の間 64)。
     * アスレ(依頼者の指示 2026-11-28。ノクトの操り人形の館は奈落の床): 回廊と劇場の間の楽屋の奈落。真ん中の u・半分の長さ・半分の幅・奈落の深さ・天井までの空き。進むのは東。
     * 床の板は列(西の縁からの距離 a = 2〜14)ごとに、波のように順に落ちて開き、また閉じる(開く前の列は赤い板)。入口の段(a ≤ 1)と出口の段(a ≥ 15)は開かない。
     */
    public static final int REWARD_U = 84, PK_U = 35, PK_HW = 8, PK_HD = 4, PK_PIT = 6, PK_AIR = 7;
    public static final int PK_ENTRY_A = 1, PK_EXIT_A = 15;

    private static final int SEED = WorldShape.SEED + 4700;

    public static final Plan PLAN = new Plan(List.of(
            new Room("entry", Kind.ENTRY, CX - 60, CZ, 4, 5, 6),
            new Room("garden", Kind.HALL, CX - 38, CZ, 11, 12, 10),
            new Room("hall", Kind.HALL, CX - 12, CZ, 8, 9, 7),
            new Room("gallery", Kind.HALL, CX + 12, CZ, 10, 4, 5),
            new Room("parkour", Kind.PARKOUR, CX + PK_U, CZ, PK_HW, PK_HD, PK_AIR),
            new Room("boss", Kind.BOSS, CX + BOSS_U, CZ, 15, 15, 14),
            new Room("reward", Kind.REWARD, CX + REWARD_U, CZ, 3, 3, 5)),
            List.of(
            new Corridor("to_garden", CX - 55, CZ, CX - 50, CZ),
            new Corridor("to_hall", CX - 26, CZ, CX - 21, CZ),
            new Corridor("to_gallery", CX - 3, CZ, CX + 1, CZ),
            new Corridor("to_boss", CX + 23, CZ, CX + PK_U - PK_HW - 1, CZ),
            new Corridor("to_arena", CX + PK_U + PK_HW + 1, CZ, CX + BOSS_U - 16, CZ),
            new Corridor("to_reward", CX + BOSS_U + 16, CZ, CX + REWARD_U - 4, CZ)));

    /** 描く範囲。 */
    public static final int X0 = CX + P_U0 - BLEND - 2, X1 = CX + P_U1 + BLEND + 2, Z0 = CZ - P_V - BLEND - 2, Z1 = CZ + P_V + BLEND + 2;

    /** 前庭の枯れ木(u, v)と、外の枯れ木(u, v)。 */
    private static final int[][] GARDEN_TREES = {{-45, -8}, {-31, 8}, {-44, 7}, {-32, -7}};
    private static final int[][] OUT_TREES = {{-62, -20}, {-60, 22}, {-30, -24}, {-28, 25}, {0, -25}, {10, 25}, {60, -26}, {64, 26}, {94, -20}, {92, 21}};

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), STONE = of(Blocks.STONE), DIRT = of(Blocks.DIRT), GRASS = of(Blocks.GRASS_BLOCK),
            COARSE = of(Blocks.COARSE_DIRT), PODZOL = of(Blocks.PODZOL), MOSS = of(Blocks.MOSS_BLOCK), MUD = of(Blocks.PACKED_MUD),
            PLANKS = of(Blocks.DARK_OAK_PLANKS), LOG = of(Blocks.DARK_OAK_LOG), STRIPPED = of(Blocks.STRIPPED_DARK_OAK_LOG), FENCE = of(Blocks.DARK_OAK_FENCE),
            SPRUCE = of(Blocks.SPRUCE_PLANKS), DS_BRICKS = of(Blocks.DEEPSLATE_BRICKS), DS_TILES = of(Blocks.DEEPSLATE_TILES), POL_DS = of(Blocks.POLISHED_DEEPSLATE),
            CHIS_DS = of(Blocks.CHISELED_DEEPSLATE), BLACKSTONE = of(Blocks.POLISHED_BLACKSTONE), GLASS = of(Blocks.TINTED_GLASS),
            MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), BRICKS = of(Blocks.STONE_BRICKS), CRACKED = of(Blocks.CRACKED_STONE_BRICKS),
            RED = of(Blocks.RED_WOOL), RED_CARPET = of(Blocks.RED_CARPET), WHITE = of(Blocks.WHITE_WOOL), GOLD = of(Blocks.GOLD_BLOCK), CHAIN = of(Blocks.CHAIN),
            COBWEB = of(Blocks.COBWEB), DEAD_BUSH = of(Blocks.DEAD_BUSH), SHORT_GRASS = of(Blocks.SHORT_GRASS), BONE = of(Blocks.BONE_BLOCK),
            LANTERN = of(Blocks.LANTERN), HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            SOUL_HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            STAGE = Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            SEAT = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            CANDLE = Blocks.WHITE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true);

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.MOSS_BLOCK,
            Blocks.PACKED_MUD, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.SPRUCE_PLANKS,
            Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.CHISELED_DEEPSLATE, Blocks.POLISHED_BLACKSTONE, Blocks.TINTED_GLASS,
            Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.RED_WOOL, Blocks.RED_CARPET, Blocks.WHITE_WOOL, Blocks.GOLD_BLOCK,
            Blocks.CHAIN, Blocks.COBWEB, Blocks.DEAD_BUSH, Blocks.SHORT_GRASS, Blocks.BONE_BLOCK, Blocks.LANTERN, Blocks.SOUL_LANTERN, Blocks.DARK_OAK_SLAB,
            Blocks.SPRUCE_SLAB, Blocks.WHITE_CANDLE, Blocks.CRIMSON_PLANKS);

    private PuppetManorLayout() {}

    private static final class Ground {
        /** 周りの地面(館の真ん中の元の地面。海の高さより下なら海の高さ)。 */
        static final int G = Math.max(WorldShape.height(CX, CZ), WorldShape.SEA);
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
        for (Corridor c : PLAN.corridors()) if (!c.id().equals("to_garden") && c.contains(x, z)) return true;
        return false;
    }

    /** 門の前(入口の外)。 */
    public static int[] entrance() {
        return new int[] {CX - 60, floorY() + 1, CZ};
    }

    /** 道の終わり(基壇の西の外)。 */
    public static int[] approach() {
        return new int[] {CX + P_U0 - 8, WorldShape.standY(CX + P_U0 - 8, CZ), CZ};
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
        double r = 10;
        return rectDist(u, v, P_U0 + r, P_U1 - r, -P_V + r, P_V - r) - r;
    }

    /** 館の外壁の中か。 */
    static boolean inShell(int u, int v) {
        return u >= SH_U0 && u <= SH_U1 && Math.abs(v) <= SH_V;
    }

    /** 軒の高さ(床から)。 */
    static int eave(int u) {
        return u >= THEATER_U ? EAVE_THEATER : EAVE_FRONT;
    }

    /** 屋根の一番上のブロックの高さ(切妻。棟は v = 0、1:2 の勾配)。 */
    static int roofY(int u, int v) {
        return floorY() + eave(u) + (SH_V - Math.abs(v)) / 2;
    }

    @org.jetbrains.annotations.Nullable
    static String interior(int x, int z) {
        for (Room r : PLAN.rooms()) if (r.contains(x, z)) return r.id();
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return c.id();
        return null;
    }

    /** 館の中の部屋か通路か(大広間への通路は外壁の内側だけ)。 */
    static boolean covered(String id, int u, int v) {
        return switch (id) {
            case "hall", "gallery", "boss", "reward", "to_gallery", "to_boss", "to_reward", "parkour", "to_arena" -> true;
            case "to_hall" -> inShell(u, v);
            default -> false;
        };
    }

    /** 空の見える部屋と通路(前庭と門の通路)の塀の持ち主(2 マス以内で一番近い物)。 */
    @org.jetbrains.annotations.Nullable
    static String ringOwner(int x, int z) {
        String best = null;
        double bd = 2.5;
        for (Room r : PLAN.rooms()) {
            if (!r.id().equals("garden")) continue;
            double d = rectDist(x, z, r.x() - r.hw(), r.x() + r.hw(), r.z() - r.hd(), r.z() + r.hd());
            if (d > 0 && d < bd) {
                bd = d;
                best = r.id();
            }
        }
        for (Corridor c : PLAN.corridors()) {
            if (!c.id().equals("to_garden") && !c.id().equals("to_hall")) continue;
            double d = rectDist(x, z, Math.min(c.x0(), c.x1()) - 1, Math.max(c.x0(), c.x1()) + 1, Math.min(c.z0(), c.z1()) - 1, Math.max(c.z0(), c.z1()) + 1);
            if (d > 0 && d < bd) {
                bd = d;
                best = c.id();
            }
        }
        return best;
    }

    /** 部屋の天井までの空き。劇場は真ん中ほど高い(簀の子の下の吹き抜け)。 */
    static int air(String id, int u, int v) {
        return switch (id) {
            case "hall" -> 7;
            case "gallery" -> 5;
            case "parkour" -> PK_AIR;
            case "boss" -> 14;
            case "reward" -> 5;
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

    /** 古びた石の塀(石レンガ・苔・ひび)。 */
    private static BlockState oldStone(int x, int y, int z) {
        double r = Noise.rand01(x * 7 + y, z * 3 - y, SEED + 5);
        return r < 0.5 ? BRICKS : r < 0.8 ? MOSSY_BRICKS : CRACKED;
    }

    /** 地面を ny まで(上は空気、一番上は top)。 */
    private static void earth(BlockState[] col, int h, int ny, BlockState top) {
        for (int y = Math.min(h, ny) - 4; y < ny; y++) set(col, y, y < ny - 3 ? STONE : DIRT);
        set(col, ny, top);
        for (int y = ny + 1; y <= Math.max(h, ny) + 40; y++) set(col, y, AIR);
    }

    /** 列 (x, z) に人形師の館を描く。地面の一番上 h。描いたら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        boolean drawn = overlay0(x, z, col, h);
        // アスレの奈落の周り 2 マスは奈落の底まで石(地下水を入れない)
        if (drawn && Math.abs(x - CX - PK_U) <= PK_HW + 2 && Math.abs(z - CZ) <= PK_HD + 2 && !(Math.abs(x - CX - PK_U) <= PK_HW && Math.abs(z - CZ) <= PK_HD)) {
            int f = floorY();
            for (int y = f - PK_PIT - 2; y < f; y++) {
                BlockState b = get(col, y);
                if (b.isAir() || b.is(Blocks.WATER)) set(col, y, DS_BRICKS);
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
        if (inShell(u, v)) {
            shell(x, z, u, v, col, h, f);
            return true;
        }
        String ring = ringOwner(x, z);
        if (ring != null) {
            wall(ring, x, z, u, v, col, h, f);
            return true;
        }
        if (sd <= 0) {
            earth(col, h, f, ground(x, z));
            scenery(x, z, u, v, col, f);
            return true;
        }
        // 周りの地面へ混ぜる
        double t = Math.max(0, Math.min(1, sd / BLEND));
        t = t * t * (3 - 2 * t);
        int base = (int) Math.round(f + (h - f) * t);
        earth(col, h, base, r01(x, z, 21) < 0.3 ? COARSE : GRASS);
        if (r01(x, z, 22) < 0.06) set(col, base + 1, r01(x, z, 23) < 0.5 ? DEAD_BUSH : SHORT_GRASS);
        return true;
    }

    /** 枯れた庭の土。 */
    private static BlockState ground(int x, int z) {
        double r = r01(x, z, 31);
        return r < 0.35 ? COARSE : r < 0.55 ? PODZOL : r < 0.7 ? MUD : r < 0.8 ? MOSS : GRASS;
    }

    // ---- 館の外壁と屋根

    /** 館の詰まった所: 外の面は柱と板と窓、上は切妻の屋根(深層岩のタイル、棟は黒い石)。 */
    private static void shell(int x, int z, int u, int v, BlockState[] col, int h, int f) {
        for (int y = Math.min(h, f) - 4; y <= f; y++) set(col, y, y < f - 3 ? STONE : DS_BRICKS);
        int top = roofY(u, v), eave = f + eave(u);
        boolean face = Math.abs(v) == SH_V || u == SH_U0 || u == SH_U1 || u == THEATER_U - 1 && Math.abs(v) > 0;
        for (int y = f + 1; y < top; y++) {
            BlockState s = PLANKS;
            if (face && y <= eave) {
                int along = Math.abs(v) == SH_V ? u : v;
                boolean pillar = Math.floorMod(along, 6) == 0;
                if (pillar) s = STRIPPED;
                else if (y <= f + 2) s = DS_BRICKS;
                else if (y >= f + 4 && y <= f + 6 && Math.floorMod(along, 6) == 3) s = GLASS;
                else if (y == eave) s = POL_DS;
            }
            set(col, y, s);
        }
        set(col, top, Math.abs(v) <= 1 ? BLACKSTONE : DS_TILES);
        for (int y = top + 1; y <= Math.max(h, top) + 40; y++) set(col, y, AIR);
        // 劇場の棟の妻の上の飾り(棟の端に灯り)
        if (Math.abs(v) == 0 && (u == SH_U1 || u == SH_U0 || u == THEATER_U)) set(col, top + 1, LANTERN);
    }

    // ---- 部屋

    private static void room(String id, int x, int z, int u, int v, BlockState[] col, int h, int f) {
        for (int y = Math.min(h, f) - 4; y < f; y++) set(col, y, y < f - 3 ? STONE : DS_BRICKS);
        set(col, f, floorBlock(id, x, z, u, v));
        boolean cov = covered(id, u, v);
        int airTop = cov ? f + air(id, u, v) : Math.max(h, f) + 40;
        for (int y = f + 1; y <= airTop; y++) set(col, y, AIR);
        if (cov) {
            // 天井と、その上は館の詰まった所(屋根まで)
            int top = inShell(u, v) ? roofY(u, v) : airTop + 2;
            set(col, airTop + 1, id.equals("boss") ? DS_TILES : PLANKS);
            for (int y = airTop + 2; y < top; y++) set(col, y, PLANKS);
            set(col, top, Math.abs(v) <= 1 ? BLACKSTONE : DS_TILES);
            for (int y = top + 1; y <= top + 40; y++) set(col, y, AIR);
        } else if (id.startsWith("to_")) {
            // 空の見える通路: 塀を抜ける門(上に梁)。門の通路は高い門柱の間
            int lintel = f + CORRIDOR_AIR + 1, top = id.equals("to_garden") ? f + GARDEN_WALL + 4 : f + GARDEN_WALL + 2;
            if (id.equals("to_garden") || u <= SH_U0 - 1 && u >= SH_U0 - 2)
                for (int y = lintel; y <= top; y++) set(col, y, y == lintel ? CHIS_DS : oldStone(x, y, z));
            if (id.equals("to_garden") && Math.abs(v) == 0 && u == -53) set(col, lintel - 1, HANG);
        }
        switch (id) {
            case "garden" -> garden(x, z, u, v, col, f);
            case "hall" -> hall(x, z, u, v, col, f);
            case "gallery" -> gallery(x, z, u, v, col, f);
            case "boss" -> theater(x, z, u, v, col, f);
            case "parkour" -> parkour(x, z, u, v, col, f);
            case "reward" -> {
                if (Math.abs(u - REWARD_U) == 2 && Math.abs(v) == 2) set(col, f + 1, CANDLE);
                if (u == REWARD_U && v == 0) set(col, f + 5, HANG);
            }
            default -> { }
        }
    }

    // ---- アスレ

    /** アスレの西の縁からの距離。 */
    public static int pkA(int x) {
        return x - CX - (PK_U - PK_HW);
    }

    /** アスレの入口(西の段の真ん中)。 */
    public static net.minecraft.core.BlockPos parkourStart() {
        return new net.minecraft.core.BlockPos(CX + PK_U - PK_HW, floorY() + 1, CZ);
    }

    /** 奈落の床の板(全部)。 */
    public static List<net.minecraft.core.BlockPos> trapTiles() {
        List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>();
        for (int a = PK_ENTRY_A + 1; a < PK_EXIT_A; a++)
            for (int v = -PK_HD; v <= PK_HD; v++) out.add(new net.minecraft.core.BlockPos(CX + PK_U - PK_HW + a, floorY(), CZ + v));
        return out;
    }

    /** アスレの列: 奈落(底は骨と蜘蛛の巣)、入口と出口の段は石、間は板の床、天井から糸と吊り灯り。 */
    private static void parkour(int x, int z, int u, int v, BlockState[] col, int f) {
        int bottom = f - PK_PIT, a = pkA(x);
        for (int y = bottom - 2; y < bottom; y++) set(col, y, STONE);
        set(col, bottom, r01(x, z, 61) < 0.25 ? of(Blocks.BONE_BLOCK) : DS_BRICKS);
        for (int y = bottom + 1; y < f; y++) set(col, y, AIR);
        if (r01(x, z, 62) < 0.08) set(col, bottom + 1, of(Blocks.COBWEB));
        if (a <= PK_ENTRY_A || a >= PK_EXIT_A) {
            for (int y = bottom + 1; y < f; y++) set(col, y, DS_BRICKS);
            set(col, f, POL_DS);
        } else set(col, f, SPRUCE);
        if (Math.floorMod(a, 4) == 2 && Math.abs(v) == 3) set(col, f + PK_AIR, HANG);
        else if (Math.floorMod(a + v, 3) == 0 && Math.abs(v) <= 2) for (int y = f + 4; y <= f + PK_AIR; y++) set(col, y, of(Blocks.CHAIN));
    }

    private static BlockState floorBlock(String id, int x, int z, int u, int v) {
        double r = r01(x, z, 71);
        return switch (id) {
            case "entry", "to_garden", "garden", "to_hall" -> Math.abs(v) <= 1 ? (r < 0.6 ? BRICKS : MOSSY_BRICKS) : ground(x, z);
            case "hall" -> Math.abs(v) <= 1 ? POL_DS : Math.floorMod(u + v, 2) == 0 ? PLANKS : SPRUCE;
            case "gallery", "to_gallery", "to_boss" -> SPRUCE;
            case "boss" -> {
                int bu = u - BOSS_U;
                yield bu >= STAGE_U ? PLANKS : Math.floorMod((int) Math.hypot(bu, v), 4) == 0 ? POL_DS : SPRUCE;
            }
            case "reward", "to_reward" -> Math.abs(u - REWARD_U) <= 1 && Math.abs(v) <= 1 ? GOLD : CHIS_DS;
            case "to_arena" -> SPRUCE;
            default -> PLANKS;
        };
    }

    /** 前庭: 枯れ木(幹と枝、枝の先に蜘蛛の糸)と、真ん中の石畳の道。 */
    private static void garden(int x, int z, int u, int v, BlockState[] col, int f) {
        for (int[] p : GARDEN_TREES) {
            int du = u - p[0], dv = v - p[1];
            if (du == 0 && dv == 0) {
                for (int y = f + 1; y <= f + 6; y++) set(col, y, LOG);
                return;
            }
            // 枝(十字に 2、高さ 5)と、枝の先の糸
            if ((Math.abs(du) <= 2 && dv == 0 || Math.abs(dv) <= 2 && du == 0) && Math.abs(du) + Math.abs(dv) <= 2) {
                set(col, f + 5, FENCE);
                if (Math.abs(du) + Math.abs(dv) == 2) set(col, f + 4, COBWEB);
                return;
            }
        }
        if (Math.abs(v) >= 2 && r01(x, z, 41) < 0.05) set(col, f + 1, r01(x, z, 42) < 0.5 ? DEAD_BUSH : SHORT_GRASS);
    }

    /** 大広間: 赤い敷物、壁際に鎖の糸で天井から吊られた人形(台・白い衣)、真ん中に吊り灯り。 */
    private static void hall(int x, int z, int u, int v, BlockState[] col, int f) {
        int hu = u + 12;
        if (Math.abs(v) <= 1) set(col, f + 1, RED_CARPET);
        if (Math.abs(v) == 8 && Math.floorMod(hu, 3) == 0 && Math.abs(hu) <= 6) {
            set(col, f + 1, FENCE);
            set(col, f + 2, WHITE);
            for (int y = f + 3; y <= f + 7; y++) set(col, y, CHAIN);
            return;
        }
        if (v == 0 && Math.floorMod(hu, 6) == 0) set(col, f + 7, HANG);
    }

    /** 楽屋の回廊: 両側に吊られた人形の列(鎖の糸の先に白い衣)、床に蝋燭。 */
    private static void gallery(int x, int z, int u, int v, BlockState[] col, int f) {
        int gu = u - 12;
        if (Math.abs(v) == 4 && Math.floorMod(gu, 2) == 0) {
            set(col, f + 3, WHITE);
            for (int y = f + 4; y <= f + 5; y++) set(col, y, CHAIN);
            return;
        }
        if (Math.abs(v) == 3 && Math.floorMod(gu, 4) == 1) set(col, f + 1, CANDLE);
        if (v == 0 && Math.floorMod(gu, 5) == 0) set(col, f + 5, SOUL_HANG);
    }

    /** 主の間(人形劇場): 東の舞台(1 段上がる板の床)・舞台の口の赤い幕の柱・縁の蝋燭(脚光)、西の円い客席、天井の簀の子から垂れる鎖の糸、真ん中の吊り灯り。 */
    private static void theater(int x, int z, int u, int v, BlockState[] col, int f) {
        int bu = u - BOSS_U;
        double d = Math.hypot(bu, v);
        // 舞台の口の両脇の幕(天井まで)
        if (bu == STAGE_U && Math.abs(v) > STAGE_HALF) {
            for (int y = f + 1; y <= f + 14; y++) set(col, y, y == f + 14 ? CHIS_DS : RED);
            return;
        }
        if (bu >= STAGE_U) {
            set(col, f + 1, STAGE);
            if (bu == STAGE_U && Math.abs(v) <= STAGE_HALF && Math.floorMod(v, 3) == 0) set(col, f + 2, CANDLE);
            // 舞台の上の糸(簀の子から下がる鎖)
            if (Math.floorMod(v, 3) == 0 && Math.floorMod(bu, 3) == 1) for (int y = f + 8; y <= f + 14; y++) set(col, y, CHAIN);
            return;
        }
        // 西の客席(外の輪の 2 列)
        if (bu < -3 && d >= 11.5 && d < 14.0 && Math.abs(v) > 1) {
            set(col, f + 1, SEAT);
            return;
        }
        // 簀の子から下がる糸(4 ごと。頭より上だけ)
        if (Math.floorMod(bu, 4) == 0 && Math.floorMod(v, 4) == 0 && d > 3) for (int y = f + 9; y <= f + 14; y++) set(col, y, CHAIN);
        if (bu == 0 && v == 0) set(col, f + 14, HANG);
    }

    // ---- 塀

    /** 前庭の塀(古い石、上に柵)と、門の通路の両脇の高い門柱(上に灯り)。 */
    private static void wall(String owner, int x, int z, int u, int v, BlockState[] col, int h, int f) {
        for (int y = Math.min(h, f) - 4; y <= f; y++) set(col, y, oldStone(x, y, z));
        boolean gate = owner.equals("to_garden");
        int top = f + (gate ? GARDEN_WALL + 4 : GARDEN_WALL);
        for (int y = f + 1; y <= top; y++) set(col, y, oldStone(x, y, z));
        for (int y = top + 1; y <= Math.max(h, top) + 40; y++) set(col, y, AIR);
        if (gate) {
            if (Math.floorMod(u, 2) == 0) set(col, top + 1, LANTERN);
            return;
        }
        set(col, top + 1, FENCE);
        if (Math.floorMod(u + v, 6) == 0) set(col, top + 2, COBWEB);
    }

    // ---- 外

    /** 外の枯れ木と枯れ草、骨。 */
    private static void scenery(int x, int z, int u, int v, BlockState[] col, int f) {
        for (int[] p : OUT_TREES) {
            int du = u - p[0], dv = v - p[1];
            if (du == 0 && dv == 0) {
                for (int y = f + 1; y <= f + 7; y++) set(col, y, LOG);
                return;
            }
            if ((Math.abs(du) <= 2 && dv == 0 || Math.abs(dv) <= 2 && du == 0) && Math.abs(du) + Math.abs(dv) <= 2) {
                set(col, f + 6, FENCE);
                if (Math.abs(du) + Math.abs(dv) == 2 && r01(x, z, 51) < 0.5) set(col, f + 5, COBWEB);
                return;
            }
        }
        double r = r01(x, z, 52);
        if (r < 0.05) set(col, f + 1, DEAD_BUSH);
        else if (r < 0.08) set(col, f + 1, SHORT_GRASS);
        else if (r < 0.085 && get(col, f + 1).isAir()) set(col, f + 1, BONE);
    }
}
