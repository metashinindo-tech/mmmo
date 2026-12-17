package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.npc.Dialogue;
import com.mmmo.npc.Dialogues;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 町の施設の入口(依頼者の指示 2026-11-25「施設の入口が狭いのと、それぞれの施設が施設として分かりづらい」。純関数に近い。最初の 1回だけ決める)。
 * 役目のある NPC(施設の人。NPC は建物の中に居る)から、その建物の中(屋根のある床)を辿り、外へ出る戸口を見つけて:
 * - 戸口を幅 3・高さ 3 に広げる(扉は外して開いた口にする。両脇の壁が続いている時だけ。中と外の脇の家具は退ける)。
 * - 戸口の上の外に大きな吊り看板(横木の下に、役目の色の羊毛・役目の印・役目の色の羊毛)。
 * - 戸口の両脇の外に役目の置物と、その上に役目の色の旗(羊毛 2 段)。
 * 町 = 一番近い広場が Catalog.TOWN_RANGE の中。役目の色は全部の町で同じ(形と材は町のまま)。
 * 生産台(CraftSites)も、ここで辿った建物の中へ置く。入口の上の名前の浮き文字はクライアント(client/fx/FacilityLabels。場所は FacilityFrontsPayload)。
 * 地形の列(WorldShape.baseColumn)から決めるので、NPC の定義(rpg/npcs)と会話(店の種類)が読み込まれた後に初めて呼ぶこと。数値は私の判断の初期値。
 */
public final class FacilityFronts {

    /** 戸口を見る役目(依頼人は外に立つ人が多いので外す)。並び = 同じ戸口を 2 つの施設が使う時に勝つ順。 */
    public static final List<String> ROLES = List.of("smith", "inn", "bank", "identifier", "guild", "exchange", "market", "casino", "estate", "merchant");
    /** 中を辿る広さ(NPC から縦横)・辿る床の数の上限・屋根を探す高さ・外を探す歩数・1 つの施設で広げる戸口の数の上限。 */
    public static final int REACH = 14, MAX_CELLS = 500, ROOF = 14, OUT_STEPS = 4, MAX_DOORS = 2;

    /** 施設の戸口: 戸口の床の列 (x, z)・足の高さ y・外への向き(水平)・役目・NPC。 */
    public record Front(String role, String npc, int x, int y, int z, Direction out) {}

    /** 施設: NPC・役目・町(広場の ID)・NPC の床の高さ・中の床(列のキー)・戸口。 */
    public record Facility(String npc, String role, String town, int x, int y, int z, Set<Long> inside, List<Front> fronts, List<String> shops) {}

    private FacilityFronts() {}

    private static final class Holder {
        static final Map<Long, BlockState[]> COLS = new HashMap<>();
        static final List<Facility> ALL;
        static final List<Front> FRONTS;
        static final Map<Long, Map<Integer, BlockState>> EDITS = new HashMap<>();

        static {
            ALL = compute();
            List<Front> f = new ArrayList<>();
            for (Facility fac : ALL) f.addAll(fac.fronts());
            FRONTS = List.copyOf(f);
            for (Front fr : FRONTS) carve(fr);
            COLS.clear();
        }
    }

    /** 全部の施設(役目のある NPC ごと)。 */
    public static List<Facility> all() {
        return Holder.ALL;
    }

    /** 全部の戸口。 */
    public static List<Front> fronts() {
        return Holder.FRONTS;
    }

    /** 場所を決め終える(地形の列を作る前に呼ぶ。列の途中で別の列の計算を走らせない)。 */
    static void ensure() {
        Holder.EDITS.size();
    }

    /** 列 (x, z) に戸口の作り替えがあれば書く。 */
    static void stamp(int x, int z, BlockState[] col) {
        Map<Integer, BlockState> e = Holder.EDITS.get(key(x, z));
        if (e != null) for (Map.Entry<Integer, BlockState> en : e.entrySet()) col[en.getKey()] = en.getValue();
    }

    /** 地形の作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static List<Block> blocks() {
        List<Block> out = new ArrayList<>(List.of(Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_FENCE));
        for (Look l : LOOKS.values()) {
            out.add(l.wool);
            out.add(l.symbol.getBlock());
            out.add(l.propA.getBlock());
            out.add(l.propB.getBlock());
        }
        return out;
    }

    static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    // ------------------------------------------------------------------ 役目の見た目(全部の町で同じ)

    /** 役目の見た目: 色(羊毛)・看板の印・両脇の置物。 */
    record Look(Block wool, BlockState symbol, BlockState propA, BlockState propB) {}

    static final Map<String, Look> LOOKS = looks();

    private static Map<String, Look> looks() {
        Map<String, Look> m = new LinkedHashMap<>();
        m.put("smith", new Look(Blocks.ORANGE_WOOL, Blocks.ANVIL.defaultBlockState(), Blocks.BLAST_FURNACE.defaultBlockState(), Blocks.SMITHING_TABLE.defaultBlockState()));
        m.put("merchant", new Look(Blocks.LIME_WOOL, Blocks.BARREL.defaultBlockState(), Blocks.BARREL.defaultBlockState(), Blocks.COMPOSTER.defaultBlockState()));
        m.put("inn", new Look(Blocks.PINK_WOOL, Blocks.BEEHIVE.defaultBlockState(), Blocks.BARREL.defaultBlockState(), Blocks.LANTERN.defaultBlockState()));
        m.put("bank", new Look(Blocks.LIGHT_BLUE_WOOL, Blocks.GOLD_BLOCK.defaultBlockState(), Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), Blocks.LANTERN.defaultBlockState()));
        m.put("identifier", new Look(Blocks.PURPLE_WOOL, Blocks.AMETHYST_BLOCK.defaultBlockState(), Blocks.LECTERN.defaultBlockState(), Blocks.BOOKSHELF.defaultBlockState()));
        m.put("guild", new Look(Blocks.WHITE_WOOL, Blocks.TARGET.defaultBlockState(), Blocks.TARGET.defaultBlockState(), Blocks.HAY_BLOCK.defaultBlockState()));
        m.put("exchange", new Look(Blocks.YELLOW_WOOL, Blocks.RAW_GOLD_BLOCK.defaultBlockState(), Blocks.BARREL.defaultBlockState(), Blocks.HAY_BLOCK.defaultBlockState()));
        m.put("market", new Look(Blocks.CYAN_WOOL, Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), Blocks.BARREL.defaultBlockState(), Blocks.BARREL.defaultBlockState()));
        m.put("casino", new Look(Blocks.RED_WOOL, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(BlockStateProperties.LIT, true), Blocks.GOLD_BLOCK.defaultBlockState(),
                Blocks.REDSTONE_LAMP.defaultBlockState().setValue(BlockStateProperties.LIT, true)));
        m.put("estate", new Look(Blocks.BROWN_WOOL, Blocks.BRICKS.defaultBlockState(), Blocks.BRICKS.defaultBlockState(), Blocks.OAK_LOG.defaultBlockState()));
        return m;
    }

    /** 役目の色(羊毛。テスト・画面用)。 */
    @Nullable
    public static Block wool(String role) {
        Look l = LOOKS.get(role);
        return l == null ? null : l.wool;
    }

    // ------------------------------------------------------------------ 列を読む

    private static BlockState[] col(int x, int z) {
        return Holder.COLS.computeIfAbsent(key(x, z), k -> WorldShape.baseColumn(x, z));
    }

    private static BlockState at(int x, int y, int z) {
        BlockState[] c = col(x, z);
        int i = y - WorldShape.MIN_Y;
        return i < 0 || i >= c.length ? Blocks.AIR.defaultBlockState() : c[i];
    }

    private static boolean passable(BlockState s) {
        return s.isAir() || !s.blocksMotion() || s.getBlock() instanceof DoorBlock;
    }

    /** 立てる: 足と頭が通れて、下が床。 */
    static boolean walkable(int x, int y, int z) {
        return WorldShape.solid(at(x, y - 1, z)) && passable(at(x, y, z)) && passable(at(x, y + 1, z));
    }

    /** 屋根の下か(頭の上 ROOF 段までに葉でない物がある)。 */
    static boolean covered(int x, int y, int z) {
        for (int k = 2; k <= ROOF; k++) {
            BlockState s = at(x, y + k, z);
            if (!s.isAir() && !(s.getBlock() instanceof LeavesBlock)) return true;
        }
        return false;
    }

    /** 壁(扉は壁でない)。 */
    private static boolean wall(int x, int y, int z) {
        BlockState s = at(x, y + 1, z);
        return WorldShape.solid(s) && !(s.getBlock() instanceof DoorBlock);
    }

    /** 口の列: 足と頭が通れて、前と裏も通れる(扉の列・開いた口)。 */
    private static boolean gap(int x, int y, int z, Direction d) {
        if (!passable(at(x, y, z)) || !passable(at(x, y + 1, z))) return false;
        int fx = x + d.getStepX(), fz = z + d.getStepZ(), bx = x - d.getStepX(), bz = z - d.getStepZ();
        return passable(at(fx, y, fz)) && passable(at(fx, y + 1, fz)) && passable(at(bx, y, bz)) && passable(at(bx, y + 1, bz));
    }

    // ------------------------------------------------------------------ 施設を決める

    /** 町と見る高さの差(広場から。天巣の隠れ里のように、上にある別の里を下の町に数えない)。 */
    public static final int TOWN_HEIGHT = 24;

    /** 町(一番近い広場が TOWN_RANGE の中で、高さの差が TOWN_HEIGHT の中なら、その ID)。 */
    @Nullable
    static String townOf(int x, int y, int z) {
        TravelPoints.Point best = null;
        double bd = Double.MAX_VALUE;
        for (TravelPoints.Point p : TravelPoints.PLAZAS) {
            if (Math.abs(p.y() - y) > TOWN_HEIGHT) continue;
            double d = Math.hypot(p.x() - x, p.z() - z);
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        return best != null && bd <= Catalog.TOWN_RANGE ? best.id() : null;
    }

    /** NPC の会話にある店(shop:<id> の id)。 */
    static List<String> shops(String npc) {
        List<String> out = new ArrayList<>();
        Dialogue d = Dialogues.LOADER.get(Mmmo.id(npc));
        if (d == null) return out;
        for (Dialogue.Node n : d.nodes().values()) {
            for (String a : n.actions()) if (a.startsWith("shop:")) out.add(a.substring(5));
            for (Dialogue.Choice c : n.choices())
                for (String a : c.actions()) if (a.startsWith("shop:")) out.add(a.substring(5));
        }
        return out;
    }

    private static List<Facility> compute() {
        List<Facility> out = new ArrayList<>();
        Set<Long> taken = new HashSet<>();
        List<Map.Entry<ResourceLocation, NpcDef>> npcs = new ArrayList<>(new TreeMap<ResourceLocation, NpcDef>(NpcDefs.LOADER.all()).entrySet());
        npcs.sort((a, b) -> Integer.compare(rank(a.getValue().role()), rank(b.getValue().role())));
        for (Map.Entry<ResourceLocation, NpcDef> en : npcs) {
            NpcDef npc = en.getValue();
            if (!ROLES.contains(npc.role())) continue;
            String town = townOf(npc.x(), npc.y(), npc.z());
            if (town == null) continue;
            int y = floorNear(npc.x(), npc.y(), npc.z());
            if (y == Integer.MIN_VALUE || !covered(npc.x(), y, npc.z())) continue;      // 外に立つ人
            Set<Long> inside = region(npc.x(), y, npc.z());
            List<Front> fronts = new ArrayList<>();
            // 戸口: NPC の階に無ければ、同じ列の下の階を探す
            for (int dy = 0; dy <= 12 && fronts.isEmpty(); dy++) {
                int yy = y - dy;
                if (dy > 0 && (!walkable(npc.x(), yy, npc.z()) || !covered(npc.x(), yy, npc.z()))) continue;
                Set<Long> reg = dy == 0 ? inside : region(npc.x(), yy, npc.z());
                // 広場に近い口から(表の入口を先に。裏庭・作業場への口は後)
                TravelPoints.Point plaza = TravelPoints.plaza(town);
                List<Long> order = new ArrayList<>(reg);
                if (plaza != null) order.sort((a, b) -> Double.compare(Math.hypot((int) (a >> 32) - plaza.x(), (int) a.longValue() - plaza.z()),
                        Math.hypot((int) (b >> 32) - plaza.x(), (int) b.longValue() - plaza.z())));
                for (long k : order) {
                    if (fronts.size() >= MAX_DOORS) break;
                    int cx = (int) (k >> 32), cz = (int) k;
                    Direction d = doorway(cx, yy, cz);
                    if (d == null || taken.contains(k)) continue;
                    // 同じ口の隣の列(幅 2 の扉など)は 1 つに数える
                    for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) taken.add(key(cx + a, cz + b));
                    fronts.add(new Front(npc.role(), en.getKey().getPath(), cx, yy, cz, d));
                }
            }
            out.add(new Facility(en.getKey().getPath(), npc.role(), town, npc.x(), y, npc.z(), inside, List.copyOf(fronts), shops(en.getKey().getPath())));
        }
        return List.copyOf(out);
    }

    private static int rank(String role) {
        int i = ROLES.indexOf(role);
        return i < 0 ? ROLES.size() : i;
    }

    /** NPC の足の高さ(定義の y の近くで立てる所)。 */
    private static int floorNear(int x, int y, int z) {
        for (int dy : new int[] {0, 1, -1, 2, -2}) if (walkable(x, y + dy, z)) return y + dy;
        return Integer.MIN_VALUE;
    }

    /** 建物の中(屋根の下で立てる床)を、(x, y, z) から辿る。 */
    static Set<Long> region(int x, int y, int z) {
        Set<Long> seen = new java.util.LinkedHashSet<>();
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[] {x, z});
        seen.add(key(x, z));
        while (!q.isEmpty() && seen.size() < MAX_CELLS) {
            int[] c = q.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int nx = c[0] + d.getStepX(), nz = c[1] + d.getStepZ();
                if (Math.abs(nx - x) > REACH || Math.abs(nz - z) > REACH) continue;
                long k = key(nx, nz);
                if (seen.contains(k) || !walkable(nx, y, nz) || !covered(nx, y, nz)) continue;
                seen.add(k);
                q.add(new int[] {nx, nz});
            }
        }
        return seen;
    }

    /** 口の脇が閉じている(壁、または幅 2 の口の隣の列で、その先が壁)。 */
    private static boolean side(int x, int y, int z, Direction d, Direction p, int s) {
        int sx = x + p.getStepX() * s, sz = z + p.getStepZ() * s;
        if (wall(sx, y, sz)) return true;
        return gap(sx, y, sz, d) && wall(sx + p.getStepX() * s, y, sz + p.getStepZ() * s);
    }

    /** 外への戸口か: 両脇が壁(幅 2 の口も)、前が通れて、その先 OUT_STEPS 歩までに屋根の無い地面がある。外への向き(無ければ null)。 */
    @Nullable
    static Direction doorway(int x, int y, int z) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            Direction p = d.getClockWise();
            if (!side(x, y, z, d, p, 1) || !side(x, y, z, d, p, -1)) continue;
            if (!wall(x + p.getStepX(), y, z + p.getStepZ()) && !wall(x - p.getStepX(), y, z - p.getStepZ())) continue;
            int fx = x + d.getStepX(), fz = z + d.getStepZ();
            if (!passable(at(fx, y, fz)) || !passable(at(fx, y + 1, fz))) continue;
            // 外: OUT_STEPS 歩までに屋根の無い所があり、そこが地面の高さ(2 階の露台や渡り廊下は外さない)
            boolean open = false;
            for (int k = 1; k <= OUT_STEPS && !open; k++) {
                int ux = x + d.getStepX() * k, uz = z + d.getStepZ() * k;
                if (covered(ux, y, uz)) continue;
                open = Math.abs(WorldShape.height(ux, uz) + 1 - y) <= 1;
                break;
            }
            if (!open) continue;
            // 裏も通れる(中から入れる戸口)
            int bx = x - d.getStepX(), bz = z - d.getStepZ();
            if (!passable(at(bx, y, bz)) || !passable(at(bx, y + 1, bz))) continue;
            return d;
        }
        return null;
    }

    // ------------------------------------------------------------------ 作り替え

    private static void put(int x, int y, int z, BlockState s) {
        Holder.EDITS.computeIfAbsent(key(x, z), k -> new HashMap<>()).put(y - WorldShape.MIN_Y, s);
    }

    private static void clear(int x, int y, int z) {
        put(x, y, z, Blocks.AIR.defaultBlockState());
    }

    /** 戸口を広げ、看板・置物・旗を足す。 */
    private static void carve(Front f) {
        Direction d = f.out(), p = d.getClockWise();
        int x = f.x(), y = f.y(), z = f.z();
        BlockState floor = at(x, y - 1, z);
        // 口: 真ん中と、幅 2 の口ならその隣も、扉を外して高さ 3 に
        for (int k = 0; k < 3; k++) clear(x, y + k, z);
        int width = 1, lo = 0, hi = 0;
        for (int s = -1; s <= 1; s += 2) {
            int sx = x + p.getStepX() * s, sz = z + p.getStepZ() * s;
            if (!wall(sx, y, sz) && gap(sx, y, sz, d)) {
                for (int k = 0; k < 3; k++) clear(sx, y + k, sz);
                width++;
                if (s < 0) lo = -1;
                else hi = 1;
            }
        }
        // 幅 3 まで広げる: 壁が続いていて、中と外の脇が通れる側(角の柱・家具は残す)。片側が駄目なら、もう片側をもう 1 つ
        for (int pass = 0; pass < 2 && width < 3; pass++) {
            for (int s = -1; s <= 1 && width < 3; s += 2) {
                int n = s < 0 ? -lo + 1 : hi + 1;
                if (!widenable(x, y, z, d, p, s, n)) continue;
                widen(x, y, z, d, p, s, n, floor);
                width++;
                if (s < 0) lo--;
                else hi++;
            }
        }
        Look look = LOOKS.get(f.role());
        if (look == null) return;
        // 吊り看板: 戸口の外の 3 列、4 段目に横木・3 段目に看板(空いていれば外。軒があれば壁の面に)
        int ox = x + d.getStepX(), oz = z + d.getStepZ();
        boolean outside = true;
        for (int s = -1; s <= 1; s++) {
            int ax = ox + p.getStepX() * s, az = oz + p.getStepZ() * s;
            if (!at(ax, y + 3, az).isAir()) outside = false;
        }
        Direction.Axis axis = p.getAxis();
        if (outside) {
            for (int s = -1; s <= 1; s++) {
                int ax = ox + p.getStepX() * s, az = oz + p.getStepZ() * s;
                if (at(ax, y + 4, az).isAir()) put(ax, y + 4, az, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis));      // 軒の下なら横木は省く
                put(ax, y + 3, az, s == 0 ? facing(look.symbol, d) : look.wool.defaultBlockState());
            }
        } else {
            // 外の 3 段目が空いていない: 戸口の上の壁の面(3 段目だけ。壁の詰まった列だけ。上の階の床と部屋には触らない)
            for (int s = -1; s <= 1; s++) {
                int ax = x + p.getStepX() * s, az = z + p.getStepZ() * s;
                if (WorldShape.solid(at(ax, y + 3, az)) && WorldShape.solid(at(ax - d.getStepX(), y + 3, az - d.getStepZ()))) put(ax, y + 3, az, s == 0 ? facing(look.symbol, d) : look.wool.defaultBlockState());
            }
        }
        // 両脇の外: 置物と、その上に旗(羊毛 2 段)。壁に沿って立つ所で、前に 1 歩の道が残る時だけ
        for (int s = -1; s <= 1; s += 2) {
            int wx = x + p.getStepX() * 2 * s, wz = z + p.getStepZ() * 2 * s;
            int px = wx + d.getStepX(), pz = wz + d.getStepZ();
            if (!wall(wx, y, wz) || !walkable(px, y, pz) || !at(px, y + 2, pz).isAir() || !at(px, y + 3, pz).isAir()) continue;
            if (!walkable(px + d.getStepX(), y, pz + d.getStepZ())) continue;
            put(px, y, pz, facing(s < 0 ? look.propA : look.propB, d));
            put(px, y + 1, pz, look.wool.defaultBlockState());
            put(px, y + 2, pz, look.wool.defaultBlockState());
            put(px, y + 3, pz, Blocks.DARK_OAK_FENCE.defaultBlockState());
        }
    }

    /** 戸口から横へ n 番目の列を開けられるか: その列が壁で、中と外の脇が通れる(角の柱は、中か外の脇が壁なので残る。柱 1 本の向こうが口なら、つながって広い口になる)。 */
    private static boolean widenable(int x, int y, int z, Direction d, Direction p, int s, int n) {
        int sx = x + p.getStepX() * s * n, sz = z + p.getStepZ() * s * n;
        if (!wall(sx, y, sz)) return false;
        int ix = sx - d.getStepX(), iz = sz - d.getStepZ(), ox = sx + d.getStepX(), oz = sz + d.getStepZ();
        return walkable(ix, y, iz) && walkable(ox, y, oz);
    }

    private static void widen(int x, int y, int z, Direction d, Direction p, int s, int n, BlockState floor) {
        int sx = x + p.getStepX() * s * n, sz = z + p.getStepZ() * s * n;
        for (int k = 0; k < 3; k++) clear(sx, y + k, sz);
        if (!WorldShape.solid(at(sx, y - 1, sz))) put(sx, y - 1, sz, floor);
    }

    /** 向きのあるブロックは外へ向ける。 */
    private static BlockState facing(BlockState s, Direction out) {
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return s.setValue(BlockStateProperties.HORIZONTAL_FACING, out);
        if (s.hasProperty(BlockStateProperties.FACING)) return s.setValue(BlockStateProperties.FACING, out);
        return s;
    }
}
