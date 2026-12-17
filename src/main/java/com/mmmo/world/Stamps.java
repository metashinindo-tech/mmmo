package com.mmmo.world;

import com.mmmo.Mmmo;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 建物の型(P4 リーフェ。依頼者の参考画像を写すため)。型は `tools/gen_builds.py` が書く `mmmo_stamps/<名前>.stamp`(jar の中。データパックでは変えない:
 * 地形は純関数のまま)。形式は `tools/voxel_lib.py` の頭の説明。型は正面が北で組み、置く時に時計回りに 90 度 × rot 回す。
 * 読めない型は空(何も置かない)にしてログに出す。
 */
public final class Stamps {

    private Stamps() {}

    /** 1 つの型。data の番号 0 = 触らない、1 から = palette[番号 − 1]。並びは y・z・x。(ox, oy, oz) = 箱の角の、原点からのずれ。 */
    public record Stamp(String id, int w, int h, int d, int ox, int oy, int oz, BlockState[] palette, short[] data) {
        @org.jetbrains.annotations.Nullable
        public BlockState at(int x, int y, int z) {
            int lx = x - ox, ly = y - oy, lz = z - oz;
            if (lx < 0 || ly < 0 || lz < 0 || lx >= w || ly >= h || lz >= d) return null;
            int i = data[(ly * d + lz) * w + lx];
            return i == 0 ? null : palette[i - 1];
        }
    }

    private static final Map<String, Stamp> CACHE = new ConcurrentHashMap<>();
    private static final Stamp EMPTY = new Stamp("", 0, 0, 0, 0, 0, 0, new BlockState[0], new short[0]);

    public static Stamp get(String id) {
        return CACHE.computeIfAbsent(id, Stamps::load);
    }

    private static Stamp load(String id) {
        try (InputStream in = Stamps.class.getResourceAsStream("/mmmo_stamps/" + id + ".stamp")) {
            if (in == null) {
                Mmmo.LOGGER.error("建物の型 {} が無い", id);
                return EMPTY;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String[] head = r.readLine().trim().split(" ");
            int w = Integer.parseInt(head[0]), h = Integer.parseInt(head[1]), d = Integer.parseInt(head[2]);
            int ox = Integer.parseInt(head[3]), oy = Integer.parseInt(head[4]), oz = Integer.parseInt(head[5]);
            int n = Integer.parseInt(r.readLine().trim());
            BlockState[] pal = new BlockState[n];
            for (int i = 0; i < n; i++) pal[i] = parse(r.readLine().trim());
            short[] data = new short[w * h * d];
            int at = 0;
            String line;
            while ((line = r.readLine()) != null) {
                for (String tok : line.trim().split(" ")) {
                    if (tok.isEmpty()) continue;
                    int x = tok.indexOf('x');
                    short v = Short.parseShort(x < 0 ? tok : tok.substring(0, x));
                    int c = x < 0 ? 1 : Integer.parseInt(tok.substring(x + 1));
                    for (int k = 0; k < c && at < data.length; k++) data[at++] = v;
                }
            }
            return new Stamp(id, w, h, d, ox, oy, oz, pal, data);
        } catch (Exception e) {
            Mmmo.LOGGER.error("建物の型 {} を読めない", id, e);
            return EMPTY;
        }
    }

    private static BlockState parse(String s) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), s, false).blockState();
        } catch (Exception e) {
            Mmmo.LOGGER.error("建物の型のブロック {} を読めない", s);
            return Blocks.AIR.defaultBlockState();
        }
    }

    /** 型に使うブロックの全部(地形の作り直しの一覧へ)。 */
    public static Set<Block> blocks(Iterable<String> ids) {
        Set<Block> out = new HashSet<>();
        for (String id : ids) for (BlockState s : get(id).palette()) out.add(s.getBlock());
        return out;
    }

    /** 置いた型。(x, y, z) = 原点の世界の座標、rot = 時計回りの 90 度の回数。 */
    public record Placed(String id, int x, int y, int z, int rot) {
        public Stamp stamp() {
            return get(id);
        }

        /** 型の足元の箱(世界の x0, z0, x1, z1)。 */
        public int[] box() {
            Stamp s = stamp();
            int[] a = world(s.ox(), s.oz()), b = world(s.ox() + s.w() - 1, s.oz() + s.d() - 1);
            return new int[] {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1])};
        }

        public boolean covers(int wx, int wz) {
            int[] b = box();
            return wx >= b[0] && wx <= b[2] && wz >= b[1] && wz <= b[3];
        }

        /** 型の中の (lx, lz) の世界の座標。 */
        public int[] world(int lx, int lz) {
            int a = lx, b = lz;
            for (int i = 0; i < (rot & 3); i++) {
                int t = a;
                a = -b;
                b = t;
            }
            return new int[] {x + a, z + b};
        }

        /** 世界の (wx, wz) の型の中の座標。 */
        public int[] local(int wx, int wz) {
            int a = wx - x, b = wz - z;
            for (int i = 0; i < (rot & 3); i++) {
                int t = a;
                a = b;
                b = -t;
            }
            return new int[] {a, b};
        }

        /** 列へ書く(0 = 触らない所はそのまま)。書いた時は true。 */
        public boolean apply(int wx, int wz, BlockState[] col) {
            Stamp s = stamp();
            int[] l = local(wx, wz);
            if (l[0] < s.ox() || l[1] < s.oz() || l[0] >= s.ox() + s.w() || l[1] >= s.oz() + s.d()) return false;
            Rotation r = switch (rot & 3) {
                case 1 -> Rotation.CLOCKWISE_90;
                case 2 -> Rotation.CLOCKWISE_180;
                case 3 -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.NONE;
            };
            boolean any = false;
            for (int ly = s.oy(); ly < s.oy() + s.h(); ly++) {
                BlockState b = s.at(l[0], ly, l[1]);
                if (b == null) continue;
                int i = y + ly - WorldShape.MIN_Y;
                if (i < 0 || i >= col.length) continue;
                col[i] = r == Rotation.NONE ? b : b.rotate(r);
                any = true;
            }
            return any;
        }
    }
}
