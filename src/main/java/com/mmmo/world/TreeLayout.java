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
 * エルダ大森林の「千年樹の洞」(上へ登るダンジョンの 4 つ目。docs/notes/p4-climb.md)を地形に置く(純関数)。
 * 形は TreeShape(格子・部屋・口・外の足場)。ここは格子の材をブロックに変えて列へ書き、周りの地面を G へならす。
 * 場所はエルダの西の森(町・狩場・道・洞窟・祭壇・名所から 400 離れた所を GameTest で探した)。入口は南を向く。
 */
public final class TreeLayout {

    public static final String ID = "elder_hollow";
    /** 幹の真ん中(格子の原点)。 */
    public static final int CX = -2400, CZ = -2225;
    /** 地面(広間 0 の床)の高さ: 場所のもとの地面(高すぎる時は抑える。樹冠の上が世界の天井に収まるように)。 */
    public static final int G_MAX = 150;
    private static volatile int g = Integer.MIN_VALUE;

    public static int G() {
        int v = g;
        if (v == Integer.MIN_VALUE) {
            v = Math.min(G_MAX, WorldShape.height(CX, CZ));
            g = v;
        }
        return v;
    }
    /** 格子の外へ混ぜる幅。 */
    public static final int BLEND = 10;

    private TreeLayout() {}

    public static boolean covers(int x, int z) {
        return Math.abs(x - CX) <= TreeShape.NX + BLEND && Math.abs(z - CZ) <= TreeShape.NZ + BLEND;
    }

    // ---- 材 → ブロック

    private static volatile BlockState[][] states;

    /** [材の番号][向き(0 北 1 東 2 南 3 西) + 4 × 上半分]。 */
    static BlockState[][] states() {
        BlockState[][] s = states;
        if (s != null) return s;
        synchronized (TreeLayout.class) {
            if (states != null) return states;
            String[] names = TreeShape.M_NAMES;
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
                    if (st.hasProperty(BlockStateProperties.PERSISTENT)) st = st.setValue(BlockStateProperties.PERSISTENT, true);   // 葉は散らない
                    out[m][f + 4 * h] = st;
                }
            }
            states = out;
            return out;
        }
    }

    public static BlockState state(short cell) {
        int m = cell & 0xFF, f = (cell >> 8) & 3, h = (cell & TreeShape.TOP) != 0 ? 1 : 0;
        BlockState[][] s = states();
        return m < s.length ? s[m][f + 4 * h] : Blocks.AIR.defaultBlockState();
    }

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static List<Block> blocks() {
        List<Block> out = new ArrayList<>();
        for (int m = 1; m < TreeShape.M_NAMES.length; m++) out.add(states()[m][0].getBlock());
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
        BlockState sand = Blocks.GRASS_BLOCK.defaultBlockState(), stone = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        // 格子の縁からの距離(内が正)
        int in = Math.min(TreeShape.NX - Math.abs(u), TreeShape.NZ - Math.abs(v));
        if (in < 0) {
            // 格子の外: 地面を G から元の高さへ混ぜる
            double t = Math.min(1, -in / (double) BLEND);
            t = t * t * (3 - 2 * t);
            int ny = (int) Math.round(G + (h - G) * t);
            for (int y = Math.min(h, ny) - 3; y < ny; y++) set(col, y, stone);
            set(col, ny, sand);
            for (int y = ny + 1; y <= Math.max(h, ny) + 20; y++) set(col, y, air);
            return true;
        }
        // 格子の中: 地面を G にして、上を空ける
        for (int y = Math.min(h, G) - 4; y < G; y++) set(col, y, stone);
        set(col, G, sand);
        for (int y = G + 1; y <= Math.max(h, G) + 20; y++) set(col, y, air);
        short[] g = TreeShape.grid();
        int i = u + TreeShape.NX, k = v + TreeShape.NZ;
        for (int j = 0; j < TreeShape.NY; j++) {
            short c = g[TreeShape.idx(i, j, k)];
            if (c == 0) continue;
            set(col, G - TreeShape.BELOW + j, state(c));
        }
        return true;
    }

    // ---- ダンジョン(DungeonRun へ渡す間取り。部屋と口は TreeShape の物を世界の座標へ)

    public static final int CORRIDOR_AIR = 4;

    private static volatile DungeonLayout.Plan plan;

    public static DungeonLayout.Plan plan() {
        DungeonLayout.Plan p = plan;
        if (p != null) return p;
        TreeShape.grid();
        List<DungeonLayout.Room> rooms = new ArrayList<>();
        for (TreeShape.Room r : TreeShape.ROOMS)
            rooms.add(new DungeonLayout.Room(r.id(), r.kind(), CX + r.u(), CZ + r.v(), r.hw(), r.hd(), r.air()));
        List<DungeonLayout.Corridor> cs = new ArrayList<>();
        for (TreeShape.Door d : TreeShape.DOORS) cs.add(new DungeonLayout.Corridor(d.id(), CX + d.u0(), CZ + d.v0(), CX + d.u1(), CZ + d.v1()));
        p = new DungeonLayout.Plan(List.copyOf(rooms), List.copyOf(cs));
        plan = p;
        return p;
    }

    public static int roomFloor(String id) {
        TreeShape.grid();
        for (TreeShape.Room r : TreeShape.ROOMS) if (r.id().equals(id)) return G() + r.y();
        return G();
    }

    public static int doorFloor(String id) {
        TreeShape.grid();
        for (TreeShape.Door d : TreeShape.DOORS) if (d.id().equals(id)) return G() + d.y();
        return G();
    }

    /** ダンジョンの中: 洞の間 0(根元の中)、または洞の間 0 の天井より高い所(幹のまわり)。 */
    public static boolean inside(int x, double y, int z) {
        int u = x - CX, v = z - CZ;
        if (Math.abs(u) > TreeShape.NX || Math.abs(v) > TreeShape.NZ) return false;
        TreeShape.Room h0 = TreeShape.ROOMS.isEmpty() ? null : TreeShape.ROOMS.get(0);
        if (h0 != null && Math.abs(u - h0.u()) <= h0.hw() + 1 && Math.abs(v - h0.v()) <= h0.hd() + 1 && y >= G() && y < G() + h0.air() + 2) return true;
        return y >= G() + TreeShape.HALL_AIR + 4;
    }

    /** 入口の外(根の門をくぐった先の苔の飛び石)。 */
    public static net.minecraft.core.BlockPos entrance() {
        TreeShape.grid();
        for (TreeShape.Checkpoint c : TreeShape.CHECKPOINTS) if (c.id().equals("ground")) return pos(c.u(), c.y(), c.v());
        return pos(8, 1, 34);
    }

    /** 格子の (u, y, v)(地面からの段)を世界の座標へ。 */
    public static net.minecraft.core.BlockPos pos(int u, int y, int v) {
        return new net.minecraft.core.BlockPos(CX + u, G() + y, CZ + v);
    }
}
