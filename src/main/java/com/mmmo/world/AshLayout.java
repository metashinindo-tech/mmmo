package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * 灰都アシュヴェルの「浮き島の連なり」(上へ登るダンジョンの 5 つ目。docs/notes/p4-climb.md)を地形に置く(純関数)。
 * 形は AshShape(格子・部屋・口・外の回廊)。ここは格子の材をブロックに変えて列へ書く。場所は火山の島の北の灰の海の上(南の端が島の北の浜)。
 * 海の所は元の水のまま(格子の水は書かない)、浜の所は地面を G(海面の 1 段上)へならす。
 */
public final class AshLayout {

    public static final String ID = "sky_isles";
    /** 島の輪の真ん中(格子の原点)。 */
    public static final int CX = -40, CZ = -2090;
    /** 地面(広間 0 の床)の高さ: 海面の 1 段上。 */
    public static int G() {
        return WorldShape.SEA + 1;
    }
    /** 格子の外へ混ぜる幅。 */
    public static final int BLEND = 10;

    private AshLayout() {}

    public static boolean covers(int x, int z) {
        return Math.abs(x - CX) <= AshShape.NX + BLEND && Math.abs(z - CZ) <= AshShape.NZ + BLEND;
    }

    // ---- 材 → ブロック

    private static volatile BlockState[][] states;

    /** [材の番号][向き(0 北 1 東 2 南 3 西) + 4 × 上半分]。 */
    static BlockState[][] states() {
        BlockState[][] s = states;
        if (s != null) return s;
        synchronized (AshLayout.class) {
            if (states != null) return states;
            String[] names = AshShape.M_NAMES;
            BlockState[][] out = new BlockState[names.length][8];
            for (int m = 0; m < names.length; m++) {
                String n = names[m];
                boolean topSlab = n.endsWith("_slab_top"), floor = n.endsWith("_floor");   // _floor: 床に置く灯り(吊らない)
                String id = topSlab ? n.substring(0, n.length() - 4) : floor ? n.substring(0, n.length() - 6) : n;
                Block b = m == 0 ? Blocks.AIR : BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(id));
                for (int f = 0; f < 4; f++) for (int h = 0; h < 2; h++) {
                    BlockState st = b.defaultBlockState();
                    Direction d = switch (f) {
                        case 0 -> Direction.NORTH;
                        case 1 -> Direction.EAST;
                        case 2 -> Direction.SOUTH;
                        default -> Direction.WEST;
                    };
                    if (st.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) st = st.setValue(BlockStateProperties.HORIZONTAL_FACING, d);
                    if (st.hasProperty(BlockStateProperties.HALF)) st = st.setValue(BlockStateProperties.HALF, h == 1 ? Half.TOP : Half.BOTTOM);
                    if (st.hasProperty(BlockStateProperties.SLAB_TYPE)) st = st.setValue(BlockStateProperties.SLAB_TYPE, topSlab ? SlabType.TOP : SlabType.BOTTOM);
                    if (st.hasProperty(BlockStateProperties.HANGING)) st = st.setValue(BlockStateProperties.HANGING, !floor);
                    if (st.hasProperty(BlockStateProperties.UP) && b == Blocks.POLISHED_BLACKSTONE_BRICK_WALL) st = st.setValue(BlockStateProperties.UP, true);
                    out[m][f + 4 * h] = st;
                }
            }
            states = out;
            return out;
        }
    }

    public static BlockState state(short cell) {
        int m = cell & 0xFF, f = (cell >> 8) & 3, h = (cell & AshShape.TOP) != 0 ? 1 : 0;
        BlockState[][] s = states();
        return m < s.length ? s[m][f + 4 * h] : Blocks.AIR.defaultBlockState();
    }

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static List<Block> blocks() {
        List<Block> out = new ArrayList<>();
        for (int m = 1; m < AshShape.M_NAMES.length; m++) out.add(states()[m][0].getBlock());
        return out;
    }

    // ---- 列

    private static void set(BlockState[] col, int y, BlockState st) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = st;
    }

    /** 列 (x, z) を書く。h はもとの地面の高さ。書いたら true(道・木・草花を足さない)。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        if (!covers(x, z)) return false;
        final int G = G();
        int u = x - CX, v = z - CZ;
        BlockState ground = Blocks.TUFF.defaultBlockState(), stone = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        boolean land = h >= G - 1;
        int in = Math.min(AshShape.NX - Math.abs(u), AshShape.NZ - Math.abs(v));
        if (in < 0) {
            if (!land) return true;                                // 海: 元のまま
            double t = Math.min(1, -in / (double) BLEND);
            t = t * t * (3 - 2 * t);
            int ny = (int) Math.round(G + (h - G) * t);
            for (int y = Math.min(h, ny) - 3; y < ny; y++) set(col, y, stone);
            set(col, ny, ground);
            for (int y = ny + 1; y <= Math.max(h, ny) + 20; y++) set(col, y, air);
            return true;
        }
        if (land) {                                                // 浜: 地面を G へ
            for (int y = Math.min(h, G) - 4; y < G; y++) set(col, y, stone);
            set(col, G, ground);
            for (int y = G + 1; y <= Math.max(h, G) + 20; y++) set(col, y, air);
        }
        short[] g = AshShape.grid();
        int i = u + AshShape.NX, k = v + AshShape.NZ;
        for (int j = 1; j < AshShape.NY; j++) {
            short c = g[AshShape.idx(i, j, k)];
            if (c == 0 || (c & 0xFF) == AshShape.WATER) continue;      // 水は元の海のまま
            set(col, G - AshShape.BELOW + j, state(c));
        }
        return true;
    }

    // ---- ダンジョン(DungeonRun へ渡す間取り。部屋と口は AshShape の物を世界の座標へ)

    public static final int CORRIDOR_AIR = 4;

    private static volatile DungeonLayout.Plan plan;

    public static DungeonLayout.Plan plan() {
        DungeonLayout.Plan p = plan;
        if (p != null) return p;
        AshShape.grid();
        List<DungeonLayout.Room> rooms = new ArrayList<>();
        for (AshShape.Room r : AshShape.ROOMS)
            rooms.add(new DungeonLayout.Room(r.id(), r.kind(), CX + r.u(), CZ + r.v(), r.hw(), r.hd(), r.air()));
        List<DungeonLayout.Corridor> cs = new ArrayList<>();
        for (AshShape.Door d : AshShape.DOORS) cs.add(new DungeonLayout.Corridor(d.id(), CX + d.u0(), CZ + d.v0(), CX + d.u1(), CZ + d.v1()));
        p = new DungeonLayout.Plan(List.copyOf(rooms), List.copyOf(cs));
        plan = p;
        return p;
    }

    public static int roomFloor(String id) {
        AshShape.grid();
        for (AshShape.Room r : AshShape.ROOMS) if (r.id().equals(id)) return G() + r.y();
        return G();
    }

    public static int doorFloor(String id) {
        AshShape.grid();
        for (AshShape.Door d : AshShape.DOORS) if (d.id().equals(id)) return G() + d.y();
        return G();
    }

    /** ダンジョンの中: 広間 0(一番下の島)、または広間 0 の天井より高い所(島のまわり)。 */
    public static boolean inside(int x, double y, int z) {
        int u = x - CX, v = z - CZ;
        if (Math.abs(u) > AshShape.NX || Math.abs(v) > AshShape.NZ) return false;
        AshShape.Room h0 = AshShape.ROOMS.isEmpty() ? null : AshShape.ROOMS.get(0);
        if (h0 != null && Math.abs(u - h0.u()) <= h0.hw() + 1 && Math.abs(v - h0.v()) <= h0.hd() + 1 && y >= G() && y < G() + h0.air() + 2) return true;
        return y >= G() + AshShape.HALL_AIR + 4;
    }

    /** 入口の外(南の浜から渡る土手道の岸の端)。 */
    public static net.minecraft.core.BlockPos entrance() {
        AshShape.grid();
        for (AshShape.Checkpoint c : AshShape.CHECKPOINTS) if (c.id().equals("ground")) return pos(c.u(), c.y(), c.v());
        return pos(0, 1, 62);
    }

    /** 格子の (u, y, v)(地面からの段)を世界の座標へ。 */
    public static net.minecraft.core.BlockPos pos(int u, int y, int v) {
        return new net.minecraft.core.BlockPos(CX + u, G() + y, CZ + v);
    }
}
