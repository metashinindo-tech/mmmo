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
 * グラシエ山脈の「凍った大滝」(上へ登るダンジョンの 2 つ目。docs/notes/p4-climb.md)を地形に置く(純関数)。
 * 形は WaterfallShape(格子・部屋・口・外の道)。ここは格子の材をブロックに変えて列へ書き、周りの地面を G へならす。
 * 場所はグラシエの東の海辺の低い雪原(山は高すぎて頂が世界の天井を越えるので、低い所を GameTest で探した)。滝は南を向く。
 */
public final class WaterfallLayout {

    public static final String ID = "frozen_falls";
    /** 岩の塔の真ん中(格子の原点)。 */
    public static final int CX = 2300, CZ = -3530;
    /** 地面(広間 0 の床)の高さ: 場所のもとの地面(高すぎる時は抑える。頂の祠が世界の天井に収まるように)。 */
    public static final int G_MAX = 118;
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

    private WaterfallLayout() {}

    public static boolean covers(int x, int z) {
        return Math.abs(x - CX) <= WaterfallShape.NX + BLEND && Math.abs(z - CZ) <= WaterfallShape.NZ + BLEND;
    }

    // ---- 材 → ブロック

    private static volatile BlockState[][] states;

    /** [材の番号][向き(0 北 1 東 2 南 3 西) + 4 × 上半分]。 */
    static BlockState[][] states() {
        BlockState[][] s = states;
        if (s != null) return s;
        synchronized (WaterfallLayout.class) {
            if (states != null) return states;
            String[] names = WaterfallShape.M_NAMES;
            BlockState[][] out = new BlockState[names.length][8];
            for (int m = 0; m < names.length; m++) {
                String n = names[m];
                boolean topSlab = n.endsWith("_slab_top");
                String id = topSlab ? n.substring(0, n.length() - 4) : n;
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
                    if (st.hasProperty(BlockStateProperties.HANGING)) st = st.setValue(BlockStateProperties.HANGING, true);
                    if (st.hasProperty(BlockStateProperties.UP) && b == Blocks.SANDSTONE_WALL) st = st.setValue(BlockStateProperties.UP, true);
                    out[m][f + 4 * h] = st;
                }
            }
            states = out;
            return out;
        }
    }

    public static BlockState state(short cell) {
        int m = cell & 0xFF, f = (cell >> 8) & 3, h = (cell & WaterfallShape.TOP) != 0 ? 1 : 0;
        BlockState[][] s = states();
        return m < s.length ? s[m][f + 4 * h] : Blocks.AIR.defaultBlockState();
    }

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static List<Block> blocks() {
        List<Block> out = new ArrayList<>();
        for (int m = 1; m < WaterfallShape.M_NAMES.length; m++) out.add(states()[m][0].getBlock());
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
        BlockState sand = Blocks.SNOW_BLOCK.defaultBlockState(), stone = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        // 格子の縁からの距離(内が正)
        int in = Math.min(WaterfallShape.NX - Math.abs(u), WaterfallShape.NZ - Math.abs(v));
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
        short[] g = WaterfallShape.grid();
        int i = u + WaterfallShape.NX, k = v + WaterfallShape.NZ;
        for (int j = 0; j < WaterfallShape.NY; j++) {
            short c = g[WaterfallShape.idx(i, j, k)];
            if (c == 0) continue;
            set(col, G - WaterfallShape.BELOW + j, state(c));
        }
        return true;
    }

    // ---- ダンジョン(DungeonRun へ渡す間取り。部屋と口は WaterfallShape の物を世界の座標へ)

    public static final int CORRIDOR_AIR = 4;

    private static volatile DungeonLayout.Plan plan;

    public static DungeonLayout.Plan plan() {
        DungeonLayout.Plan p = plan;
        if (p != null) return p;
        WaterfallShape.grid();
        List<DungeonLayout.Room> rooms = new ArrayList<>();
        for (WaterfallShape.Room r : WaterfallShape.ROOMS)
            rooms.add(new DungeonLayout.Room(r.id(), r.kind(), CX + r.u(), CZ + r.v(), r.hw(), r.hd(), r.air()));
        List<DungeonLayout.Corridor> cs = new ArrayList<>();
        for (WaterfallShape.Door d : WaterfallShape.DOORS) cs.add(new DungeonLayout.Corridor(d.id(), CX + d.u0(), CZ + d.v0(), CX + d.u1(), CZ + d.v1()));
        p = new DungeonLayout.Plan(List.copyOf(rooms), List.copyOf(cs));
        plan = p;
        return p;
    }

    public static int roomFloor(String id) {
        WaterfallShape.grid();
        for (WaterfallShape.Room r : WaterfallShape.ROOMS) if (r.id().equals(id)) return G() + r.y();
        return G();
    }

    public static int doorFloor(String id) {
        WaterfallShape.grid();
        for (WaterfallShape.Door d : WaterfallShape.DOORS) if (d.id().equals(id)) return G() + d.y();
        return G();
    }

    /** ダンジョンの中: 広間 0、または広間 0 の天井より高い所(岩の塔のまわり)。 */
    public static boolean inside(int x, double y, int z) {
        int u = x - CX, v = z - CZ;
        if (Math.abs(u) > WaterfallShape.NX || Math.abs(v) > WaterfallShape.NZ) return false;
        WaterfallShape.Room h0 = WaterfallShape.ROOMS.isEmpty() ? null : WaterfallShape.ROOMS.get(0);
        if (h0 != null && Math.abs(u - h0.u()) <= h0.hw() + 1 && Math.abs(v - h0.v()) <= h0.hd() + 1 && y >= G() && y < G() + h0.air() + 2) return true;
        return y >= G() + WaterfallShape.HALL_AIR + 3;
    }

    /** 入口の外(凍った滝壺の東の敷石)。 */
    public static net.minecraft.core.BlockPos entrance() {
        return pos(8, 1, WaterfallShape.F[0] + 8);
    }

    /** 格子の (u, y, v)(地面からの段)を世界の座標へ。 */
    public static net.minecraft.core.BlockPos pos(int u, int y, int v) {
        return new net.minecraft.core.BlockPos(CX + u, G() + y, CZ + v);
    }
}
