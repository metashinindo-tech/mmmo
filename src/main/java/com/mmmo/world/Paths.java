package com.mmmo.world;

import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 歩いて辿り着けるかの探索(KNOWHOW §9.5)。地形の純関数(WorldShape.open)だけで調べる(ワールドを生成しない)。
 * 1 歩: 東西南北へ、1 段上る(頭の上が空いていれば)か、同じ高さか、3 段まで下る。水は歩けない(橋を渡る)。
 */
public final class Paths {

    /** 調べる点の上限(探索が終わらない時の打ち切り)。 */
    public static final int MAX_NODES = 600_000;
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private Paths() {}

    /** 列の「通れる・床」の印の写し(探索の中だけで使う)。 */
    private static final class Columns {
        private final Map<Long, byte[]> cache = new HashMap<>();

        byte[] get(int x, int z) {
            long k = ((long) x << 32) ^ (z & 0xFFFFFFFFL);
            byte[] c = cache.get(k);
            if (c != null) return c;
            c = new byte[WorldShape.HEIGHT];
            if (WorldShape.inside(x, z)) {
                BlockState[] col = WorldShape.column(x, z);
                for (int i = 0; i < c.length; i++) c[i] = (byte) ((WorldShape.passable(col[i]) ? 1 : 0) | (WorldShape.solid(col[i]) ? 2 : 0));
            }
            cache.put(k, c);
            return c;
        }

        boolean open(int x, int y, int z) {
            int i = y - WorldShape.MIN_Y;
            if (i < 1 || i + 1 >= WorldShape.HEIGHT) return false;
            byte[] c = get(x, z);
            return (c[i] & 1) != 0 && (c[i + 1] & 1) != 0 && (c[i - 1] & 2) != 0;
        }

        boolean passable(int x, int y, int z) {
            int i = y - WorldShape.MIN_Y;
            return i >= 0 && i < WorldShape.HEIGHT && (get(x, z)[i] & 1) != 0;
        }
    }

    private record Node(int x, int y, int z, int g, int f) {}

    /** from から to(同じ列の、立てる所ならどの高さでも)へ歩いて行けるか。歩数を返す(行けなければ -1)。 */
    public static int walk(BlockPos from, int toX, int toZ, int toleranceXZ) {
        return walk(from, toX, Integer.MIN_VALUE, toZ, toleranceXZ);
    }

    /** from から (toX, toY, toZ)(立つ高さ toY。Integer.MIN_VALUE なら高さを問わない)へ歩いて行けるか。2 階のある建物の確かめ(2026-11-22)。 */
    public static int walk(BlockPos from, int toX, int toY, int toZ, int toleranceXZ) {
        Columns cols = new Columns();
        if (!cols.open(from.getX(), from.getY(), from.getZ())) return -1;
        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Integer.compare(a.f, b.f));
        Map<Long, Integer> best = new HashMap<>();
        open.add(new Node(from.getX(), from.getY(), from.getZ(), 0, h(from.getX(), from.getZ(), toX, toZ)));
        best.put(BlockPos.asLong(from.getX(), from.getY(), from.getZ()), 0);
        int seen = 0;
        while (!open.isEmpty() && seen++ < MAX_NODES) {
            Node n = open.poll();
            if (Math.abs(n.x - toX) <= toleranceXZ && Math.abs(n.z - toZ) <= toleranceXZ && (toY == Integer.MIN_VALUE || n.y == toY)) return n.g;
            for (int[] d : DIRS) {
                int nx = n.x + d[0], nz = n.z + d[1];
                for (int dy = 1; dy >= -3; dy--) {
                    int ny = n.y + dy;
                    if (dy == 1 && !cols.passable(n.x, n.y + 2, n.z)) continue;
                    if (dy < 0 && !cols.passable(nx, n.y, nz)) break;
                    if (!cols.open(nx, ny, nz)) continue;
                    long key = BlockPos.asLong(nx, ny, nz);
                    int g = n.g + 1;
                    Integer old = best.get(key);
                    if (old == null || g < old) {
                        best.put(key, g);
                        open.add(new Node(nx, ny, nz, g, g + h(nx, nz, toX, toZ)));
                    }
                    break;
                }
            }
        }
        return -1;
    }

    /** walk と同じ探し方で、通る点の並びを返す(from から着いた所まで。行けなければ空)。依頼の場面の道筋を焼く道具(gametest/SceneBakeGameTests)が使う。 */
    public static java.util.List<BlockPos> route(BlockPos from, int toX, int toZ, int toleranceXZ) {
        Columns cols = new Columns();
        if (!cols.open(from.getX(), from.getY(), from.getZ())) return java.util.List.of();
        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Integer.compare(a.f, b.f));
        Map<Long, Integer> best = new HashMap<>();
        Map<Long, Long> back = new HashMap<>();
        open.add(new Node(from.getX(), from.getY(), from.getZ(), 0, h(from.getX(), from.getZ(), toX, toZ)));
        best.put(from.asLong(), 0);
        int seen = 0;
        while (!open.isEmpty() && seen++ < MAX_NODES) {
            Node n = open.poll();
            if (Math.abs(n.x - toX) <= toleranceXZ && Math.abs(n.z - toZ) <= toleranceXZ) {
                java.util.LinkedList<BlockPos> out = new java.util.LinkedList<>();
                for (Long k = BlockPos.asLong(n.x, n.y, n.z); k != null; k = back.get(k)) out.addFirst(BlockPos.of(k));
                return java.util.List.copyOf(out);
            }
            for (int[] d : DIRS) {
                int nx = n.x + d[0], nz = n.z + d[1];
                for (int dy = 1; dy >= -3; dy--) {
                    int ny = n.y + dy;
                    if (dy == 1 && !cols.passable(n.x, n.y + 2, n.z)) continue;
                    if (dy < 0 && !cols.passable(nx, n.y, nz)) break;
                    if (!cols.open(nx, ny, nz)) continue;
                    long key = BlockPos.asLong(nx, ny, nz);
                    int g = n.g + 1 + Math.abs(dy) * 2;   // 坂と段差は避ける
                    Integer old = best.get(key);
                    if (old == null || g < old) {
                        best.put(key, g);
                        back.put(key, BlockPos.asLong(n.x, n.y, n.z));
                        open.add(new Node(nx, ny, nz, g, g + h(nx, nz, toX, toZ)));
                    }
                    break;
                }
            }
        }
        return java.util.List.of();
    }

    private static int h(int x, int z, int tx, int tz) {
        return Math.abs(x - tx) + Math.abs(z - tz);
    }
}
