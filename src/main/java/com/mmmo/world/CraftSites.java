package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.craft.CraftLine;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 生産台の置き場所(依頼者の指示 2026-11-25「生産台はそれぞれふさわしい場所に」→ 施設の中へ): 町に合う施設があれば、その建物の中(FacilityFronts が辿った床)に置く。
 * 鍛冶 = 鍛冶屋、錬金 = 薬屋(薬の店を持つ商人。無ければ鑑定所)、料理 = 宿、装飾 = 店(商人)。中の置き場所は、壁に沿った所・NPC から 2 以上・戸口から 3 以上・
 * 通り道を塞がない所(置いた後も NPC から戸口まで歩ける)。合う施設が無い町は、前のまま広場に置く。地図に台ごとの印(MapInfo)。
 * 前の決まり(広場): 全部の転移地点のロードストーンの斜めの周り(縦横とも 2〜RANGE ブロック)に、鍛冶・錬金・料理・装飾の 4 台。
 * 自分と周りの 8 マス(足りない時は縦横の 4 マス)が同じ高さの床で上が 3 段空いている所(広場の中。通路をふさがない)を、近い順に選ぶ(台どうしは 1 つ以上空ける。
 * ロードストーンの縦横の線は、四方から寄る道と南隣の着く所のために空ける)。
 * 場所は地形の列(生産台を置く前)から最初の 1回だけ決める。
 */
public final class CraftSites {

    public record Station(String point, CraftLine line, int x, int y, int z) {}

    /** ロードストーンから探す範囲(縦横)。 */
    public static final int RANGE = 8;

    private CraftSites() {}

    /** 置くブロック(登録の後に名前で引く)。 */
    private static final class Blocks {
        static final Block[] BY_LINE = {get("smith_station"), get("alchemy_station"), get("cooking_station"), get("jewel_station")};

        private static Block get(String name) {
            return BuiltInRegistries.BLOCK.get(Mmmo.id(name));
        }
    }

    private static final class Holder {
        static final List<Station> ALL = compute();
        static final Map<Long, Station> AT = index();

        private static Map<Long, Station> index() {
            Map<Long, Station> m = new HashMap<>();
            for (Station s : ALL) m.put(key(s.x(), s.z()), s);
            return m;
        }
    }

    /** 地形の作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static List<Block> blocks() {
        return List.of(Blocks.BY_LINE);
    }

    /** 全部の生産台。 */
    public static List<Station> all() {
        return Holder.ALL;
    }

    /** 場所を決め終える(地形の列を作る前に呼ぶ。列の途中で別の列の計算を走らせない)。 */
    static void ensure() {
        Holder.AT.size();
    }

    /** 列 (x, z) が生産台の所なら置く。 */
    static void stamp(int x, int z, BlockState[] col) {
        Station s = Holder.AT.get(key(x, z));
        if (s != null) col[s.y() - WorldShape.MIN_Y] = Blocks.BY_LINE[s.line().ordinal()].defaultBlockState();
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    /** 候補(ロードストーンから)。近い順。 */
    static List<int[]> offsets() {
        List<int[]> out = new ArrayList<>();
        for (int dx = -RANGE; dx <= RANGE; dx++) {
            for (int dz = -RANGE; dz <= RANGE; dz++) {
                if (Math.abs(dx) < 2 || Math.abs(dz) < 2) continue;      // 縦横の線(四方からロードストーンへ寄る道と、南隣の着く所)は空ける
                out.add(new int[] {dx, dz});
            }
        }
        out.sort((a, b) -> a[0] * a[0] + a[1] * a[1] != b[0] * b[0] + b[1] * b[1] ? Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1])
                : a[1] != b[1] ? Integer.compare(a[1], b[1]) : Integer.compare(a[0], b[0]));
        return out;
    }

    private static List<Station> compute() {
        List<Station> out = new ArrayList<>();
        List<int[]> offs = offsets();
        for (TravelPoints.Point pt : TravelPoints.PLAZAS) {
            int y = pt.y() - WorldShape.MIN_Y;
            List<int[]> chosen = new ArrayList<>();
            List<CraftLine> rest = new ArrayList<>();
            // 施設の中
            FacilityFronts.Facility alchemy = alchemyOf(pt.id());
            for (CraftLine line : CraftLine.values()) {
                FacilityFronts.Facility f = switch (line) {
                    case SMITH -> first(pt.id(), "smith", null);
                    case ALCHEMY -> alchemy;
                    case COOKING -> first(pt.id(), "inn", null);
                    case JEWEL -> first(pt.id(), "merchant", alchemy);
                };
                int[] at = f == null ? null : inside(f, chosen);
                if (at == null) {
                    rest.add(line);
                    continue;
                }
                chosen.add(new int[] {at[0], at[1]});
                out.add(new Station(pt.id(), line, at[0], f.y(), at[1]));
            }
            // 合う施設の無い台は広場(1 回目は周りの 8 マス、足りなければ 2 回目は縦横の 4 マスが開いた床の所。野営地など狭い広場)
            Map<Long, BlockState[]> cols = new HashMap<>();
            List<int[]> plaza = new ArrayList<>();
            for (int pass = 0; pass < 2 && plaza.size() < rest.size(); pass++) {
                for (int[] o : offs) {
                    if (plaza.size() >= rest.size()) break;
                    int x = pt.x() + o[0], z = pt.z() + o[1];
                    boolean near = false;
                    for (int[] c : plaza) near |= Math.max(Math.abs(c[0] - x), Math.abs(c[1] - z)) < 2;
                    if (near || !open(cols, x, z, y, pass == 0)) continue;
                    plaza.add(new int[] {x, z});
                    out.add(new Station(pt.id(), rest.get(plaza.size() - 1), x, pt.y(), z));
                }
            }
        }
        return List.copyOf(out);
    }

    /** 町の、その役目の施設(広場に一番近い物。skip は除く)。 */
    @javax.annotation.Nullable
    private static FacilityFronts.Facility first(String town, String role, @javax.annotation.Nullable FacilityFronts.Facility skip) {
        FacilityFronts.Facility best = null;
        double bd = Double.MAX_VALUE;
        TravelPoints.Point pt = plaza(town);
        for (FacilityFronts.Facility f : FacilityFronts.all()) {
            if (!f.town().equals(town) || !f.role().equals(role) || f == skip || f.inside().size() < 6 || !doorAtFloor(f)) continue;
            double d = pt == null ? 0 : Math.hypot(f.x() - pt.x(), f.z() - pt.z());
            if (d < bd) {
                bd = d;
                best = f;
            }
        }
        return best;
    }

    /** 錬金の台の施設: 薬の店だけを持つ商人 → 薬の店も持つ商人 → 鑑定所。 */
    @javax.annotation.Nullable
    private static FacilityFronts.Facility alchemyOf(String town) {
        FacilityFronts.Facility only = null, any = null;
        for (FacilityFronts.Facility f : FacilityFronts.all()) {
            if (!f.town().equals(town) || !f.role().equals("merchant") || f.inside().size() < 6 || !doorAtFloor(f)) continue;
            boolean potion = f.shops().stream().anyMatch(s -> s.endsWith("_potion"));
            if (!potion) continue;
            if (only == null && f.shops().stream().allMatch(s -> s.endsWith("_potion"))) only = f;
            if (any == null) any = f;
        }
        return only != null ? only : any != null ? any : first(town, "identifier", null);
    }

    /** 施設の人の居る階に外への戸口がある(その階の床から外へ歩いて出られる。2 階の人の所には置かない)。 */
    private static boolean doorAtFloor(FacilityFronts.Facility f) {
        for (FacilityFronts.Front fr : f.fronts()) if (fr.y() == f.y() && f.inside().contains(FacilityFronts.key(fr.x(), fr.z()))) return true;
        return false;
    }

    @javax.annotation.Nullable
    private static TravelPoints.Point plaza(String town) {
        for (TravelPoints.Point p : TravelPoints.PLAZAS) if (p.id().equals(town)) return p;
        return null;
    }

    /** 施設の中の置き場所(列の x, z。無ければ null)。taken = 同じ町で先に決めた台(1 つ以上空ける)。 */
    @javax.annotation.Nullable
    static int[] inside(FacilityFronts.Facility f, List<int[]> taken) {
        int y = f.y();
        int[] best = null;
        int bestScore = Integer.MAX_VALUE;
        for (long k : f.inside()) {
            int x = (int) (k >> 32), z = (int) k;
            int dn = Math.max(Math.abs(x - f.x()), Math.abs(z - f.z()));
            if (dn < 2) continue;
            boolean bad = false;
            for (FacilityFronts.Front fr : FacilityFronts.fronts()) bad |= Math.abs(fr.y() - y) < 3 && Math.max(Math.abs(fr.x() - x), Math.abs(fr.z() - z)) < 3;
            for (int[] c : taken) bad |= Math.max(Math.abs(c[0] - x), Math.abs(c[1] - z)) < 2;
            if (bad) continue;
            // 通り道でない: 中の床の隣が 2 つ以上、向かい合う 2 つだけ(廊下)ではない。壁に沿う所を先に
            boolean n = f.inside().contains(FacilityFronts.key(x, z - 1)), s = f.inside().contains(FacilityFronts.key(x, z + 1));
            boolean e = f.inside().contains(FacilityFronts.key(x + 1, z)), w = f.inside().contains(FacilityFronts.key(x - 1, z));
            int open = (n ? 1 : 0) + (s ? 1 : 0) + (e ? 1 : 0) + (w ? 1 : 0);
            if (open < 2 || (open == 2 && ((n && s) || (e && w)))) continue;
            int score = (open == 4 ? 100 : 0) + dn;
            if (score >= bestScore || !reachable(f, k)) continue;
            bestScore = score;
            best = new int[] {x, z};
        }
        return best;
    }

    /** blocked を塞いでも、NPC から中の床の全部(戸口の辺りも)へ歩けるか。 */
    private static boolean reachable(FacilityFronts.Facility f, long blocked) {
        java.util.Set<Long> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<Long> q = new java.util.ArrayDeque<>();
        long start = FacilityFronts.key(f.x(), f.z());
        q.add(start);
        seen.add(start);
        while (!q.isEmpty()) {
            long c = q.poll();
            int x = (int) (c >> 32), z = (int) c;
            for (long nk : new long[] {FacilityFronts.key(x + 1, z), FacilityFronts.key(x - 1, z), FacilityFronts.key(x, z + 1), FacilityFronts.key(x, z - 1)}) {
                if (nk == blocked || !f.inside().contains(nk) || !seen.add(nk)) continue;
                q.add(nk);
            }
        }
        return seen.size() == f.inside().size() - 1;
    }

    /** (x, z) とその周り(all = 8 マス、違えば縦横の 4 マス)が、高さ y の床で上が 3 段空いているか。 */
    private static boolean open(Map<Long, BlockState[]> cols, int x, int z, int y, boolean all) {
        for (int ax = -1; ax <= 1; ax++) {
            for (int az = -1; az <= 1; az++) {
                if (!all && ax != 0 && az != 0) continue;
                BlockState[] col = cols.computeIfAbsent(key(x + ax, z + az), k -> WorldShape.baseColumn((int) (k >> 32), (int) k.longValue()));
                if (y + 2 >= col.length || !WorldShape.solid(col[y - 1]) || !col[y].isAir() || !col[y + 1].isAir() || !col[y + 2].isAir()) return false;
            }
        }
        return true;
    }
}
