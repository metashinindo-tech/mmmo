package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * ダンジョン(古の風穴)の間取りの純データ(KNOWHOW §9.4)。間取りは (seed) から決まる(P1 は SEED の1つ)。
 * 入口は WorldLayout.DUNGEON の地上。北へ下る階段 → 前室 → 波の広間 1 → 波の広間 2 → 主の間(円) → 宝の間。
 * 封印・波・報酬は手順8(Room の役割と中心・扉の位置を使う)。
 * 波の広間 2 と主の間の間にアスレの部屋(依頼者の指示 2026-11-24「ダンジョンにパルクール・アスレパートを設置したい」「アスレは道中であって報酬はいらない」):
 * 深い穴の上に足場が並び、南の足場(入口)から北の高い足場(出口)へ跳んで渡らないと主の間へ行けない。落ちたら入口へ戻る(DungeonParkour)。
 * 主の間から戻る時は、穴へ降りれば入口へ戻される。
 */
public final class DungeonLayout {

    public enum Kind { STAIRS, ENTRY, HALL, BOSS, REWARD, CORRIDOR, PARKOUR }

    /** 部屋: 中心・半分の幅(x)・半分の奥行き(z)(主の間は半径 = hw)・天井までの空き・役割。 */
    public record Room(String id, Kind kind, int x, int z, int hw, int hd, int air) {
        public boolean contains(int px, int pz) {
            if (kind == Kind.BOSS) {
                int dx = px - x, dz = pz - z;
                return dx * dx + dz * dz <= hw * hw;
            }
            return Math.abs(px - x) <= hw && Math.abs(pz - z) <= hd;
        }
    }

    /** 通路(x か z の向きの直線、幅 3)。扉(封印)は通路の真ん中。 */
    public record Corridor(String id, int x0, int z0, int x1, int z1) {
        public boolean contains(int px, int pz) {
            return px >= Math.min(x0, x1) - 1 && px <= Math.max(x0, x1) + 1 && pz >= Math.min(z0, z1) - 1 && pz <= Math.max(z0, z1) + 1;
        }

        public int[] middle() {
            return new int[] {(x0 + x1) / 2, (z0 + z1) / 2};
        }
    }

    public record Plan(List<Room> rooms, List<Corridor> corridors) {
        @Nullable
        public Room room(String id) {
            for (Room r : rooms) if (r.id().equals(id)) return r;
            return null;
        }

        @Nullable
        public Corridor corridor(String id) {
            for (Corridor c : corridors) if (c.id().equals(id)) return c;
            return null;
        }
    }

    public static final long SEED = 0x5EED_0001L;
    public static final int FLOOR_Y = 40, CORRIDOR_AIR = 4, STAIR_AIR = 4;
    /** 階段: 入口の地上から北へ、1 マスにつき 1 段下る。 */
    public static final int STAIR_TOP_Z = WorldLayout.DUNGEON.z() - 4;
    public static final int STAIR_BOTTOM_Z = STAIR_TOP_Z - (WorldLayout.DUNGEON.y() - FLOOR_Y);
    /** 灯りの間隔。 */
    private static final int LIGHT_STEP = 6;
    /** アスレの部屋(南北に長い): 半分の幅(x)・半分の長さ(z)、波の広間 2 の真ん中からの北へのずれ、穴の底(床からの深さ)と天井までの空き、出口の高さ(床から)。 */
    public static final int PARKOUR_HW = 6, PARKOUR_HD = 13, PARKOUR_DZ = 30, PARKOUR_PIT = 7, PARKOUR_AIR = 18, PARKOUR_GOAL_DY = 4;
    /** アスレの足場(部屋の真ん中から進む向き(北)へ a・横へ l、床からの高さ dy、半分の大きさ r。r = 0 は 1×1)。入口 → 出口の順。 */
    public static final int[][] PARKOUR_STEPS = {
            {-8, 0, 0, 1}, {-5, 2, 1, 0}, {-3, 4, 1, 0}, {0, 3, 2, 1}, {3, 0, 2, 0}, {5, -2, 3, 0}, {7, -4, 3, 0}, {8, -2, 4, 0}};

    public static final Plan PLAN = of(SEED);

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), FLOOR = Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
            TILE = Blocks.DEEPSLATE_TILES.defaultBlockState(), WALL = Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
            WALL2 = Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState(), CEIL = Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
            LIGHT = Blocks.GLOWSTONE.defaultBlockState(), STAIR = Blocks.STONE_BRICKS.defaultBlockState(), ARCH = Blocks.CHISELED_STONE_BRICKS.defaultBlockState(),
            MOSSY = Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), GOLD = Blocks.GOLD_BLOCK.defaultBlockState();

    private DungeonLayout() {}

    /** 間取りを決める。広間の左右のずれだけ seed で変わる。 */
    public static Plan of(long seed) {
        int ox1 = (int) Math.floorMod(Noise.hash((int) seed, 1, 77), 17) - 8;
        int ox2 = (int) Math.floorMod(Noise.hash((int) seed, 2, 77), 17) - 8;
        int ex = WorldLayout.DUNGEON.x();
        int zEntry = STAIR_BOTTOM_Z - 5, zHall1 = zEntry - 27, zHall2 = zHall1 - 40, zPark = zHall2 - PARKOUR_DZ, zBoss = zPark - PARKOUR_HD - 27, zReward = zBoss - 22;
        List<Room> rooms = new ArrayList<>();
        rooms.add(new Room("entry", Kind.ENTRY, ex, zEntry, 4, 4, 5));
        rooms.add(new Room("hall1", Kind.HALL, ex + ox1, zHall1, 10, 10, 7));
        rooms.add(new Room("hall2", Kind.HALL, ex + ox2, zHall2, 10, 10, 7));
        rooms.add(new Room("boss", Kind.BOSS, ex, zBoss, 14, 14, 12));
        rooms.add(new Room("reward", Kind.REWARD, ex, zReward, 5, 4, 5));
        List<Corridor> cs = new ArrayList<>();
        cs.add(new Corridor("to_hall1", ex, zEntry - 4, ex, zHall1 + 10));
        if (ox1 != 0) cs.add(new Corridor("to_hall1_side", ex, zHall1 + 10, ex + ox1, zHall1 + 10));
        cs.add(new Corridor("to_hall2", ex + ox1, zHall1 - 10, ex + ox1, zHall2 + 10));
        if (ox1 != ox2) cs.add(new Corridor("to_hall2_side", ex + ox1, zHall2 + 10, ex + ox2, zHall2 + 10));
        // 波の広間 2 → アスレ(to_boss: 封印は波の広間 2 の出口)→ 主の間
        rooms.add(new Room("parkour", Kind.PARKOUR, ex + ox2, zPark, PARKOUR_HW, PARKOUR_HD, PARKOUR_AIR));
        cs.add(new Corridor("to_boss", ex + ox2, zHall2 - 10, ex + ox2, zPark + PARKOUR_HD + 1));
        cs.add(new Corridor("to_arena", ex + ox2, zPark - PARKOUR_HD - 1, ex + ox2, zBoss + 14));
        if (ox2 != 0) cs.add(new Corridor("to_boss_side", ex + ox2, zBoss + 14, ex, zBoss + 14));
        cs.add(new Corridor("to_reward", ex, zBoss - 14, ex, zReward + 4));
        return new Plan(List.copyOf(rooms), List.copyOf(cs));
    }

    /** 列の中身(床の高さと空きの高さ)。間取りの外なら null。 */
    @Nullable
    static int[] cell(int x, int z) {
        int ex = WorldLayout.DUNGEON.x();
        if (Math.abs(x - ex) <= 1 && z <= STAIR_TOP_Z + 3 && z >= STAIR_BOTTOM_Z) {
            int floor = z > STAIR_TOP_Z ? WorldLayout.DUNGEON.y() : FLOOR_Y + (z - STAIR_BOTTOM_Z);
            return new int[] {floor, STAIR_AIR, Kind.STAIRS.ordinal()};
        }
        for (Room r : PLAN.rooms()) {
            if (!r.contains(x, z)) continue;
            if (r.kind() == Kind.PARKOUR) return new int[] {FLOOR_Y - PARKOUR_PIT, r.air(), r.kind().ordinal()};
            return new int[] {FLOOR_Y, r.air(), r.kind().ordinal()};
        }
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return new int[] {FLOOR_Y, CORRIDOR_AIR, Kind.CORRIDOR.ordinal()};
        return null;
    }

    /** ダンジョンの下にある列か(地形をこの上で深く掘らない)。 */
    public static boolean under(int x, int z) {
        int ex = WorldLayout.DUNGEON.x();
        Room reward = PLAN.room("reward");
        return x >= ex - 30 && x <= ex + 30 && z <= STAIR_TOP_Z + 6 && z >= reward.z() - reward.hd() - 4;
    }

    /** アスレの部屋の足場の上面の高さ(足場の無い所は Integer.MIN_VALUE)。入口の足場は南の端 3 列、出口の足場は北の端 3 列(主の間への通路へ上る段つき)。 */
    public static int parkourTop(int x, int z) {
        Room pk = PLAN.room("parkour");
        if (pk == null || !pk.contains(x, z)) return Integer.MIN_VALUE;
        int a = pk.z() - z, l = x - pk.x();
        if (a <= -pk.hd() + 2) return FLOOR_Y;
        if (a >= pk.hd() - 3) {
            // 出口の足場(+4)から北の通路(床の高さ)へ: 通路の幅の所は 1 ずつ下りる(戻る時も上れる)
            return Math.abs(l) <= 1 ? FLOOR_Y + Math.min(PARKOUR_GOAL_DY, pk.hd() + 1 - a) : FLOOR_Y + PARKOUR_GOAL_DY;
        }
        for (int[] st : PARKOUR_STEPS) if (Math.abs(a - st[0]) <= st[3] && Math.abs(l - st[1]) <= st[3]) return FLOOR_Y + st[2];
        return Integer.MIN_VALUE;
    }

    /** アスレの入口(足場の上に立つ所)と出口の足場(ブロックの所)。 */
    public static net.minecraft.core.BlockPos parkourStart() {
        Room pk = PLAN.room("parkour");
        return new net.minecraft.core.BlockPos(pk.x(), FLOOR_Y + 1, pk.z() + pk.hd() - 1);
    }

    public static net.minecraft.core.BlockPos parkourGoal() {
        Room pk = PLAN.room("parkour");
        return new net.minecraft.core.BlockPos(pk.x(), FLOOR_Y + PARKOUR_GOAL_DY, pk.z() - pk.hd() + 3);
    }

    /** 主の間の柱(半径 9 の所に 6 本)。 */
    static boolean pillar(Room boss, int x, int z) {
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6;
            double px = boss.x() + Math.cos(a) * 9, pz = boss.z() + Math.sin(a) * 9;
            if ((x - px) * (x - px) + (z - pz) * (z - pz) <= 1.6) return true;
        }
        return false;
    }

    /** 列 (x, z) にダンジョンを描く(地形の上書き)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        if (!under(x, z)) return;
        int[] c = cell(x, z);
        if (c != null) {
            int f = c[0] - WorldShape.MIN_Y, air = c[1];
            Kind kind = Kind.values()[c[2]];
            Room boss = PLAN.room("boss");
            if (kind == Kind.PARKOUR) {
                parkour(x, z, f, air, col);
                return;
            }
            if (kind == Kind.BOSS && pillar(boss, x, z)) {
                for (int y = f; y <= f + air + 1; y++) col[y] = WALL;
                return;
            }
            col[f] = kind == Kind.STAIRS ? STAIR : (kind == Kind.BOSS || kind == Kind.HALL) && Math.floorMod(x + z, 2) == 0 ? TILE : FLOOR;
            if (kind == Kind.REWARD && Math.abs(x - PLAN.room("reward").x()) <= 1 && Math.abs(z - PLAN.room("reward").z()) <= 1) col[f] = GOLD;
            for (int y = f + 1; y <= f + air; y++) col[y] = AIR;
            boolean light = kind == Kind.STAIRS ? Math.floorMod(z, 5) == 0 && x == WorldLayout.DUNGEON.x()
                    : Math.floorMod(x, LIGHT_STEP) == 0 && Math.floorMod(z, LIGHT_STEP) == 0;
            // 地上へ抜ける階段の上は空のまま(入口)
            if (f + air + 1 < col.length && !(kind == Kind.STAIRS && c[0] + air + 1 > WorldShape.height(x, z))) col[f + air + 1] = light ? LIGHT : CEIL;
            entrance(x, z, col);
            return;
        }
        // 間取りに接する列は壁(周りの一番高い天井まで)
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int[] n = cell(x + dx, z + dz);
                if (n == null) continue;
                lo = Math.min(lo, n[0]);
                hi = Math.max(hi, n[0] + n[1] + 1);
            }
        }
        if (lo != Integer.MAX_VALUE) {
            int ground = WorldShape.height(x, z);
            for (int y = lo; y <= Math.min(hi, ground); y++) col[y - WorldShape.MIN_Y] = Noise.rand01(x, y * 31 + z, 5) < 0.15 ? WALL2 : WALL;
        }
        entrance(x, z, col);
    }

    /** アスレの部屋の列: 穴の底(苔の床)・足場の柱(上は苔の石、ゴールの印はエメラルド)・天井の灯り。 */
    private static void parkour(int x, int z, int f, int air, BlockState[] col) {
        col[f] = Noise.rand01(x, z, 9) < 0.4 ? MOSSY : FLOOR;
        for (int y = f + 1; y <= f + air; y++) col[y] = AIR;
        int top = parkourTop(x, z);
        if (top != Integer.MIN_VALUE) {
            int t = top - WorldShape.MIN_Y;
            for (int y = f + 1; y < t; y++) col[y] = Noise.rand01(x, y * 17 + z, 4) < 0.2 ? WALL2 : WALL;
            col[t] = MOSSY;
        }
        boolean light = Math.floorMod(x, 4) == 0 && Math.floorMod(z, 4) == 0;
        if (f + air + 1 < col.length) col[f + air + 1] = light ? LIGHT : CEIL;
    }

    /** 地上の入口の門(階段の口の両脇の柱と、上の横木)。 */
    private static void entrance(int x, int z, BlockState[] col) {
        int ex = WorldLayout.DUNGEON.x(), g = WorldLayout.DUNGEON.y() - WorldShape.MIN_Y;
        if (z < STAIR_TOP_Z - 1 || z > STAIR_TOP_Z + 3) return;
        int dx = Math.abs(x - ex);
        if (dx == 2) for (int y = g + 1; y <= g + 5; y++) col[y] = z == STAIR_TOP_Z + 3 ? ARCH : MOSSY;
        if (dx <= 2 && (z == STAIR_TOP_Z + 3 || z == STAIR_TOP_Z - 1)) col[g + 5] = ARCH;
    }
}
