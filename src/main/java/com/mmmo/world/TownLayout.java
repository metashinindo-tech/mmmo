package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import org.jetbrains.annotations.Nullable;

/**
 * 最初の町(リーフェ平原)。中心は WorldLayout.TOWN、地面の高さは TOWN.y。座標は町の中心からの (u, v)。北 = −v。
 * 城壁(半径 70〜72。東西南北に門、門の両脇と四隅に塔)と、城壁の外(麦畑・生け垣・風車)はここで描く。
 * 城壁の内側は作り直した(依頼者の指示 2026-11-18: ファンタジーライフを参考に区画整理し、建物を中まで作り込む): 形は tools/gen_town1.py の型で、
 * 置くのは Town1。ここの BUILDINGS は Town1 の一覧を前の形(中心・幅・奥行き・戸の向き)に直した物(地図の輪郭と試験が使う)。
 */
public final class TownLayout {

    public static final int CX = WorldLayout.TOWN.x(), CZ = WorldLayout.TOWN.z(), G = WorldLayout.TOWN.y();
    /** 城壁の外の面(東西南北の門の位置は前の柵と同じ)。 */
    public static final int FENCE_R = 72;
    /** 城壁の帯(半径 WALL_IN 以上 FENCE_R 未満)、高さ、門の半幅と高さ。 */
    public static final int WALL_IN = 70, WALL_H = 8, GATE_HALF = 2, GATE_H = 5;
    /** 描く範囲(畑と風車まで)。外の道はここから街道へ。 */
    public static final int EDGE = 90;
    /** 城壁の外の道の半幅。 */
    public static final int ROAD_HALF = 2;
    /** 風車の中心。 */
    public static final int WM_U = -30, WM_V = 74, WM_HUB = 10, WM_SAIL = -4;
    /** 塔: 門の両脇(門の真ん中から横へ)、四隅の丸い塔の中心と半径。 */
    private static final int GATE_TOWER_OFF = 5, GATE_TOWER_HALF = 2, GATE_TOWER_H = 10;
    public static final int CORNER = 50;
    private static final double CORNER_R = 4.5;

    private static final int SEED = WorldShape.SEED + 1700;

    public enum Kind { HOUSE, FACILITY, TOWER }

    /** 家の型: 木組みと漆喰、石の 1 階に木組みの上の階。 */
    public enum Style { TIMBER, STONE }

    /**
     * 建物: 中心 (u, v)・幅 w(u)・奥行き d(v)・壁の高さ h・扉の向き door(0 北・1 東・2 南・3 西)・棟の向き(true = u に沿う)・材の乱数。
     */
    public record Building(String id, Kind kind, Style style, int u, int v, int w, int d, int h, int door, boolean ridgeU, int variant) {
        public int x0() { return u - w / 2; }
        public int z0() { return v - d / 2; }
        public int x1() { return x0() + w - 1; }
        public int z1() { return z0() + d - 1; }

        public boolean inside(int lu, int lv) {
            return lu >= x0() && lu <= x1() && lv >= z0() && lv <= z1();
        }

        boolean roofCell(int lu, int lv) {
            return lu >= x0() - 1 && lu <= x1() + 1 && lv >= z0() - 1 && lv <= z1() + 1;
        }

        /** 中の床の真ん中(到達性テストの行き先)。 */
        public int[] center() {
            return new int[] {u, v};
        }

        /** 扉の列(扉の向きの壁の真ん中。家具の「空ける列」と同じ割り算)。 */
        public int[] doorCell() {
            int mu = (x0() + x1()) / 2, mv = (z0() + z1()) / 2;
            return switch (door) {
                case 0 -> new int[] {mu, z0()};
                case 1 -> new int[] {x1(), mv};
                case 2 -> new int[] {mu, z1()};
                default -> new int[] {x0(), mv};
            };
        }

        /** 扉の前 2 マス(通りの上)。 */
        public int[] doorstep() {
            int[] c = doorCell();
            return switch (door) {
                case 0 -> new int[] {c[0], c[1] - 2};
                case 1 -> new int[] {c[0] + 2, c[1]};
                case 2 -> new int[] {c[0], c[1] + 2};
                default -> new int[] {c[0] - 2, c[1]};
            };
        }
    }

    public static final List<Building> BUILDINGS = buildings();

    private TownLayout() {}

    /** Town1 の一覧 → 前の形(中心・幅・奥行き・戸の向き。戸の向き 0 北・1 東・2 南・3 西)。 */
    private static List<Building> buildings() {
        List<Building> out = new ArrayList<>();
        for (Town1.B b : Town1.BUILDINGS) {
            int w = b.u1() - b.u0() + 1, d = b.v1() - b.v0() + 1;
            int door = switch (b.facing()) {
                case EAST -> 1;
                case SOUTH -> 2;
                case WEST -> 3;
                default -> 0;
            };
            out.add(new Building(b.id(), b.kind().equals("house") ? Kind.HOUSE : Kind.FACILITY, Style.TIMBER, b.u0() + w / 2, b.v0() + d / 2, w, d,
                    b.top(), door, door % 2 == 1, 0));
        }
        return List.copyOf(out);
    }

    /** 町の範囲(畑と風車まで)の列か。 */
    public static boolean covers(int x, int z) {
        int lu = x - CX, lv = z - CZ;
        if (lu * lu + lv * lv > EDGE * EDGE) return false;
        // 北の草原スライムの狩場には畑を広げない(狩場の縁から 4)
        WorldLayout.Zone m = WorldLayout.RIEFE_ZONES.get(0);
        double dz = Math.hypot(x - m.x(), z - m.z());
        return lu * lu + lv * lv <= FENCE_R * FENCE_R || dz > m.radius() + 4;
    }

    @Nullable
    public static Building buildingAt(int lu, int lv) {
        for (Building b : BUILDINGS) if (b.inside(lu, lv)) return b;
        return null;
    }

    /** 戸の外の 1 マス(到達性テスト用)。 */
    public static int[] outsideDoor(Building b) {
        int[] d = b.doorCell();
        return switch (b.door()) {
            case 0 -> new int[] {d[0], d[1] - 1};
            case 1 -> new int[] {d[0] + 1, d[1]};
            case 2 -> new int[] {d[0], d[1] + 1};
            default -> new int[] {d[0] - 1, d[1]};
        };
    }

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), STONE_BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS),
            CRACKED = of(Blocks.CRACKED_STONE_BRICKS), CHISELED = of(Blocks.CHISELED_STONE_BRICKS), ANDESITE = of(Blocks.ANDESITE), POLISHED_ANDESITE = of(Blocks.POLISHED_ANDESITE),
            COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), BRICK_WALL = of(Blocks.STONE_BRICK_WALL), SLAB = of(Blocks.STONE_BRICK_SLAB),
            LANTERN = of(Blocks.LANTERN), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), LODESTONE = of(Blocks.LODESTONE),
            SPRUCE = of(Blocks.SPRUCE_PLANKS), OAK = of(Blocks.OAK_PLANKS), DARK = of(Blocks.DARK_OAK_PLANKS), CALCITE = of(Blocks.CALCITE),
            WHITE_TERRACOTTA = of(Blocks.WHITE_TERRACOTTA), SMOOTH_SANDSTONE = of(Blocks.SMOOTH_SANDSTONE), GLASS = of(Blocks.GLASS),
            DARK_LOG = of(Blocks.DARK_OAK_LOG), SPRUCE_LOG = of(Blocks.SPRUCE_LOG), STRIPPED_DARK = of(Blocks.STRIPPED_DARK_OAK_LOG), OAK_LOG = of(Blocks.OAK_LOG),
            STRIPPED_SPRUCE = of(Blocks.STRIPPED_SPRUCE_LOG), BRICKS = of(Blocks.BRICKS), MUD_BRICKS = of(Blocks.MUD_BRICKS), GRANITE = of(Blocks.POLISHED_GRANITE),
            TILES = of(Blocks.DEEPSLATE_TILES), BLACK = of(Blocks.BLACK_TERRACOTTA), GOLD = of(Blocks.GOLD_BLOCK), ROD = of(Blocks.LIGHTNING_ROD),
            WOOL = of(Blocks.WHITE_WOOL), COARSE = of(Blocks.COARSE_DIRT), HAY = of(Blocks.HAY_BLOCK),
            FARMLAND = Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7),
            HEDGE = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

    private static BlockState crop(Block b) {
        return b.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7);
    }

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS,
            Blocks.ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICK_WALL, Blocks.STONE_BRICK_SLAB, Blocks.LANTERN,
            Blocks.LODESTONE, Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.CALCITE, Blocks.WHITE_TERRACOTTA, Blocks.SMOOTH_SANDSTONE,
            Blocks.GLASS, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_LOG, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.OAK_LOG, Blocks.STRIPPED_SPRUCE_LOG, Blocks.BRICKS,
            Blocks.MUD_BRICKS, Blocks.POLISHED_GRANITE, Blocks.DEEPSLATE_TILES, Blocks.BLACK_TERRACOTTA, Blocks.GOLD_BLOCK, Blocks.LIGHTNING_ROD, Blocks.WHITE_WOOL,
            Blocks.COARSE_DIRT, Blocks.HAY_BLOCK, Blocks.FARMLAND, Blocks.OAK_LEAVES, Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BRICK_STAIRS,
            Blocks.MUD_BRICK_STAIRS, Blocks.POLISHED_GRANITE_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.SPRUCE_DOOR,
            Blocks.OAK_DOOR, Blocks.DARK_OAK_DOOR, Blocks.DIRT_PATH, Blocks.GRASS_BLOCK, Blocks.SPRUCE_FENCE);

    private static BlockState stair(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    private static BlockState log(BlockState s, Direction.Axis axis) {
        return s.setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static Direction facing(int door) {
        return switch (door) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    private static BlockState wallStone(int u, int v, int y) {
        double n = Noise.rand01(u * 13 + y * 7, v * 5 - y, SEED + 12);
        if (y <= 1) return n < 0.3 ? MOSSY_COBBLE : COBBLE;
        return n < 0.14 ? MOSSY_BRICKS : n < 0.24 ? CRACKED : n < 0.29 ? ANDESITE : STONE_BRICKS;
    }

    // ---- 描く

    /** 列 (x, z) に町を描く(地形の上書き)。col の添字 = y - MIN_Y。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        double r = Math.sqrt(u * u + v * v);
        int top = Math.min(col.length, g + 40);
        for (int i = g + 1; i < top; i++) col[i] = AIR;
        col[g] = TownDetail.grass(x, z, SEED + 1);
        if (towers(u, v, col, g)) return;
        if (r >= WALL_IN && r < FENCE_R) {
            wall(x, z, u, v, col, g);
            return;
        }
        if (r >= FENCE_R) {
            outside(x, z, u, v, r, col, g);
            return;
        }
        // 城壁の内側: 地面と建物の型(Town1)、宿の札遊びの卓、転移の地点
        Town1.apply(x, z, col);
        Town1.B inn = Town1.byId("inn");
        if (inn != null && inn.card() != null) {
            Direction f = cardFacing(inn);
            BlockState t = com.mmmo.tavern.CardTables.layout(u, v, inn.card()[0], inn.card()[1], f);
            if (t != null) col[g + 1] = t;
        }
        if (u == TravelPoints.TOWN_U && v == TravelPoints.TOWN_V) col[g + 1] = LODESTONE;
    }

    /** 宿の札遊びの卓の向き(型の中では南向き、宿の向きに合わせて回す)。 */
    public static Direction cardFacing(Town1.B inn) {
        Direction f = Direction.SOUTH;
        int turns = switch (inn.facing()) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
        for (int i = 0; i < turns; i++) f = f.getClockWise();
        return f;
    }

    /** 城壁: 下は丸石、上は石レンガ(苔・ひび)。上に一つおきの狭間。門は高さ GATE_H の口で、上はつながる。 */
    private static void wall(int x, int z, int u, int v, BlockState[] col, int g) {
        boolean gate = Math.abs(u) <= GATE_HALF || Math.abs(v) <= GATE_HALF;
        if (gate) col[g] = TownDetail.cobble(x, z, SEED + 3);
        for (int y = 1; y <= WALL_H; y++) {
            if (gate && y <= GATE_H) continue;
            col[g + y] = wallStone(u, v, y);
        }
        if (gate) {
            // 門の口の天井に吊り灯
            if ((Math.abs(u) == 0 || Math.abs(v) == 0)) col[g + GATE_H] = HANGING;
            col[g + GATE_H + 1] = CHISELED;
        }
        double ang = Math.atan2(v, u);
        if (Math.floorMod((int) Math.round(ang * 48), 2) == 0) col[g + WALL_H + 1] = wallStone(u, v, WALL_H + 1);
    }

    /** 門の両脇の四角い塔と、四隅の丸い塔(円錐の屋根)。描いたら true。 */
    private static boolean towers(int u, int v, BlockState[] col, int g) {
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        int mid = (WALL_IN + FENCE_R) / 2;
        for (int[] d : dirs) {
            for (int side = -1; side <= 1; side += 2) {
                int cu = d[0] * mid + d[1] * GATE_TOWER_OFF * side, cv = d[1] * mid + d[0] * GATE_TOWER_OFF * side;
                int du = u - cu, dv = v - cv;
                if (Math.abs(du) > GATE_TOWER_HALF || Math.abs(dv) > GATE_TOWER_HALF) continue;
                boolean rim = Math.abs(du) == GATE_TOWER_HALF || Math.abs(dv) == GATE_TOWER_HALF;
                for (int y = 1; y <= GATE_TOWER_H; y++) col[g + y] = y == GATE_TOWER_H - 2 && rim && (du == 0 || dv == 0) ? BLACK : wallStone(u, v, y);
                if (rim && Math.floorMod(du + dv, 2) == 0) col[g + GATE_TOWER_H + 1] = wallStone(u, v, GATE_TOWER_H + 1);
                if (du == 0 && dv == 0) col[g + GATE_TOWER_H + 1] = LANTERN;
                return true;
            }
        }
        for (int su = -1; su <= 1; su += 2) {
            for (int sv = -1; sv <= 1; sv += 2) {
                double du = u - su * CORNER, dv = v - sv * CORNER, d = Math.sqrt(du * du + dv * dv);
                if (d >= CORNER_R + 1) continue;
                int body = GATE_TOWER_H - 1;
                if (d < CORNER_R) for (int y = 1; y <= body; y++) col[g + y] = wallStone(u, v, y);
                // 円錐の屋根(軒は 1 張り出す)
                for (int k = 0; k <= 5; k++) {
                    double rk = CORNER_R + 1 - k * 0.9;
                    if (d < rk && (d >= rk - 0.9 || k == 5)) {
                        col[g + body + 1 + k] = TILES;
                        if (k == 5 && d < 0.8) {
                            col[g + body + 7] = ROD;
                        }
                    }
                }
                return true;
            }
        }
        return false;
    }

    // ---- 城壁の外: 道・風車・畑・生け垣

    private static void outside(int x, int z, int u, int v, double r, BlockState[] col, int g) {
        if (Math.abs(v) <= ROAD_HALF || Math.abs(u) <= ROAD_HALF) {
            col[g] = TownDetail.path(x, z, SEED + 6);
            return;
        }
        if (Detail.PROPS.has(u, v)) {
            Detail.PROPS.draw(u, v, col, g);
            return;
        }
        if (windmill(u, v, col, g)) return;
        // 生け垣(畑の外の縁)
        if (r >= EDGE - 1.4 && r < EDGE - 0.4) {
            col[g + 1] = HEDGE;
            if (Noise.rand01(u, v, SEED + 7) < 0.5) col[g + 2] = HEDGE;
            return;
        }
        if (r < FENCE_R + 2.5 || r > EDGE - 2.5 || Math.abs(v) <= ROAD_HALF + 2 || Math.abs(u) <= ROAD_HALF + 2) return;
        // 畑: 扇の区画ごとに作物。区画の境は水路と畦道を交互に
        double step = Math.PI / 16, ang = Math.atan2(v, u) + Math.PI;
        int sec = (int) Math.floor(ang / step);
        double edge = (ang - sec * step) * r;
        if (edge < 1.0) {
            col[g] = Math.floorMod(sec, 2) == 0 ? WATER : COARSE;
            return;
        }
        int kind = Math.floorMod(Noise.hash(sec, 0, SEED + 8), 10);
        col[g] = FARMLAND;
        col[g + 1] = crop(kind < 6 ? Blocks.WHEAT : kind < 8 ? Blocks.CARROTS : Blocks.POTATOES);
    }

    /** 風車: 丸い塔(丸石の土台・漆喰と柱・円錐の屋根)と、北の面の 4 枚の羽根(十字の腕と白い帆)。描いたら true。 */
    private static boolean windmill(int u, int v, BlockState[] col, int g) {
        int du = u - WM_U, dv = v - WM_V;
        double d = Math.sqrt(du * du + dv * dv);
        boolean sails = dv == WM_SAIL && Math.abs(du) <= 6;
        if (d >= 7.5 && !sails) return false;
        if (d < 3.3) {
            boolean shell = d >= 2.3;
            col[g] = shell ? COBBLE : SPRUCE;
            boolean doorHere = du == 3 && dv == 0;
            for (int y = 1; y <= WM_HUB; y++) {
                if (!shell) continue;
                if (doorHere && y <= 2) col[g + y] = door(Blocks.SPRUCE_DOOR, Direction.EAST, y == 2);
                else if (y <= 3) col[g + y] = Noise.rand01(u * 3 + y, v, SEED + 9) < 0.3 ? MOSSY_COBBLE : COBBLE;
                else if (du == 0 || dv == 0) col[g + y] = log(DARK_LOG, Direction.Axis.Y);
                else if (y == 6 && Math.abs(du) == Math.abs(dv)) col[g + y] = GLASS;
                else col[g + y] = CALCITE;
            }
            if (!shell && du == 0 && dv == 0) col[g + WM_HUB - 1] = HANGING;
        }
        // 円錐の屋根
        for (int k = 0; k <= 4; k++) {
            double rk = 4.0 - k * 0.85;
            if (d < rk && (d >= rk - 0.85 || k == 4)) col[g + WM_HUB + 1 + k] = DARK;
        }
        // 羽根: 軸と、十字の腕、腕の横の帆(風車の回る向きにそろえる)
        if (sails) {
            for (int dy = -6; dy <= 6; dy++) {
                BlockState s = null;
                if (du == 0 && dy == 0) s = log(DARK_LOG, Direction.Axis.Z);
                else if (dy == 0) s = log(STRIPPED_SPRUCE, Direction.Axis.X);
                else if (du == 0) s = log(STRIPPED_SPRUCE, Direction.Axis.Y);
                else if (dy > 0 && du >= 2 && dy <= 2) s = WOOL;
                else if (du < 0 && dy >= 2 && du >= -2) s = WOOL;
                else if (dy < 0 && du <= -2 && dy >= -2) s = WOOL;
                else if (du > 0 && dy <= -2 && du <= 2) s = WOOL;
                if (s != null) col[g + WM_HUB + dy] = s;
            }
        }
        if (dv == WM_SAIL + 1 && du == 0) col[g + WM_HUB] = log(DARK_LOG, Direction.Axis.Z);
        return true;
    }

    // ---- 建物

    /** 描く時に初めて作る(城壁の外の物)。 */
    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        // 城壁の外: 道ぞいの街灯、風車の脇の干し草と荷車、畑の案山子
        for (int[] d : new int[][] {{1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
            for (int rr : new int[] {76, 84}) {
                int pu = d[0] * rr + d[1] * 4, pv = d[1] * rr + d[0] * 4;
                p.add(new TownDetail.Prop(TownDetail.Type.LAMP, pu, pv, 0, 40 + rr));
            }
        }
        p.add(new TownDetail.Prop(TownDetail.Type.HAYSTACK, WM_U + 6, WM_V + 2, 0, 50));
        p.add(new TownDetail.Prop(TownDetail.Type.CART, WM_U + 5, WM_V + 5, 0, 51));
        p.add(new TownDetail.Prop(TownDetail.Type.HAYSTACK, WM_U - 6, WM_V + 1, 1, 52));
        for (double a = 0.3; a < Math.PI * 2; a += Math.PI / 4) {
            int su = (int) Math.round(Math.cos(a) * 81), sv = (int) Math.round(Math.sin(a) * 81);
            if ((su - WM_U) * (su - WM_U) + (sv - WM_V) * (sv - WM_V) < 100) continue;
            p.add(new TownDetail.Prop(TownDetail.Type.SCARECROW, su, sv, Math.floorMod((int) Math.round(a * 2 / Math.PI) + 1, 4), 60));
        }
        return p;
    }
}
