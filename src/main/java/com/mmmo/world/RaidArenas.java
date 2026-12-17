package com.mmmo.world;

import com.mmmo.Mmmo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/**
 * レイドの専用の場(依頼者の決定 2026-11-25: 別の次元 mmmo:raid・ボスごとに地域の主題・今の鐘から飛ぶ・巨像と飛竜もダンジョンの主の間から移す)。
 * 何も無い空(ModDimensions.RAID)に、ボスごとの丸い浮島を 1 つずつ、x 方向へ SPACING ずつ離して建てる。床の上が FLOOR_Y。
 * 床(半径 radius)の外を高さ WALL_H の壁が囲み、その上を見えない壁(BARRIER_H まで)が塞ぐ。壁の外は地域の景色(参加者は出られない)。
 * 初めて使う時に建てて、建てた版を覚える(Built)。形を変えたら VERSION を上げる(上げると上から建て直す。前の版の物は消さない)。
 * 主題・大きさ・景色は私の判断の初期値。
 */
public final class RaidArenas {

    public static final int FLOOR_Y = 64, SPACING = 1024, WALL_H = 3, BARRIER_H = 16, SCENERY = 11;
    public static final int VERSION = 3;   // 3: 灰の場を灰に沈む王の専用の玉座の間に(2026-12-10)

    /** 場の主題(地域)。 */
    public enum Theme { CRATER, PASTURE, FOREST, SHRINE, ICE, BONES, ASH }

    /** 灰の場(灰に沈む王。2026-12-08): 王の居る所(場の真ん中から北へ。壁の外の灰の中)と、その周りの平らな所の半径。 */
    public static final int ASH_KING_OUT = 35, ASH_KING_FLAT = 8;

    /** 場: 並びの番号(x の位置)・床の半径・主題。 */
    public record Arena(int slot, int radius, Theme theme) {
        public int x() {
            return (slot + 1) * SPACING;
        }

        public int z() {
            return 0;
        }

        public Vec3 center() {
            return new Vec3(x() + 0.5, FLOOR_Y, z() + 0.5);
        }

        public boolean contains(double px, double pz) {
            return Math.hypot(px - (x() + 0.5), pz - (z() + 0.5)) <= radius + 1;
        }

        /** 参加者の降り立つ所(南の側。n 人を輪に並べる)。北を向く。 */
        public Vec3 playerSpot(int i, int n) {
            double a = Math.PI * 2 * i / Math.max(1, n), r = n <= 1 ? 0 : 2.5;
            return new Vec3(x() + 0.5 + Math.cos(a) * r, FLOOR_Y, z() + 0.5 + radius * 0.5 + Math.sin(a) * r);
        }

        /** ボスの出る所(北の側)。 */
        public Vec3 bossSpot() {
            return new Vec3(x() + 0.5, FLOOR_Y, z() + 0.5 - radius * 0.4);
        }
    }

    private RaidArenas() {}

    // ---- 建てた版を覚える

    private static final class Built extends SavedData {
        static final String NAME = "mmmo_raid_arenas";
        final CompoundTag versions;

        Built(CompoundTag t) {
            this.versions = t;
        }

        static Built load(CompoundTag tag, HolderLookup.Provider reg) {
            return new Built(tag.getCompound("Versions"));
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
            tag.put("Versions", versions.copy());
            return tag;
        }
    }

    private static Built built(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(() -> new Built(new CompoundTag()), Built::load, null), Built.NAME);
    }

    /** まだ建てていない(か版が古い)時だけ建てる(途中まで建てていれば続きから。全部を今すぐ)。 */
    public static void ensure(ServerLevel level, Arena a) {
        if (isBuilt(level, a)) return;
        long t0 = System.nanoTime();
        step(level, a, Long.MAX_VALUE);
        Mmmo.LOGGER.info("レイドの場を建てた: {} {} ({} ms)", a.theme(), a.slot(), (System.nanoTime() - t0) / 1_000_000);
    }

    /** 1 tick に建てる時間(ナノ秒)。サーバーが動いている間、まだ建てていない場を少しずつ建てる(鐘を鳴らした時の引っかかりを無くす)。 */
    public static final long STEP_NANOS = 6_000_000L;
    /** 場の並びの番号 → 次に建てる列の番号(途中の物だけ)。 */
    private static final java.util.Map<Integer, Integer> PROGRESS = new java.util.HashMap<>();

    /** 毎 tick(レイドの場の次元から): 建てていない場を 1 つずつ、STEP_NANOS だけ建てる。 */
    public static void tick(ServerLevel level, java.util.List<Arena> all) {
        for (Arena a : all) {
            if (isBuilt(level, a)) continue;
            step(level, a, STEP_NANOS);
            return;
        }
    }

    /** 列ごとに建てる(budget ナノ秒まで)。建て終えたら景色を置き、版を覚える。区画は建てている間だけ読み込んだままにする。 */
    private static void step(ServerLevel l, Arena a, long budget) {
        int out = a.radius() + SCENERY + 3, rows = out * 2 + 1;
        Integer at = PROGRESS.get(a.slot());
        if (at == null) {
            at = 0;
            force(l, a, true);
        }
        long t0 = System.nanoTime();
        while (at < rows && System.nanoTime() - t0 < budget) buildRow(l, a, at++ - out);
        if (at < rows) {
            PROGRESS.put(a.slot(), at);
            return;
        }
        scenery(l, a);
        force(l, a, false);
        PROGRESS.remove(a.slot());
        Built b = built(l);
        b.versions.putInt("slot" + a.slot(), VERSION);
        b.setDirty();
    }

    private static void force(ServerLevel l, Arena a, boolean on) {
        int out = a.radius() + SCENERY + 4;
        for (int x = (a.x() - out) >> 4; x <= (a.x() + out) >> 4; x++)
            for (int z = (a.z() - out) >> 4; z <= (a.z() + out) >> 4; z++) l.setChunkForced(x, z, on);
    }

    /** テスト用・止めた時: 途中の物を忘れる(次は初めから)。 */
    public static void reset() {
        PROGRESS.clear();
    }

    /** 建てたか(テスト用)。 */
    public static boolean isBuilt(ServerLevel level, Arena a) {
        return built(level).versions.getInt("slot" + a.slot()) == VERSION;
    }

    // ---- 乱数(場所で決まる)

    static double h(int x, int z, int s) {
        long v = x * 341873128712L + z * 132897987541L + s * 0x9E3779B97F4A7C15L;
        v ^= v >>> 33;
        v *= 0xff51afd7ed558ccdL;
        v ^= v >>> 33;
        v *= 0xc4ceb9fe1a85ec53L;
        v ^= v >>> 33;
        return (v >>> 11) * 0x1.0p-53;
    }

    /** 斑(4 マスの塊と 1 マスの混ぜ)。 */
    static double patch(int x, int z, int s) {
        return 0.65 * h(x >> 2, z >> 2, s) + 0.35 * h(x, z, s + 1);
    }

    private static BlockState pick(double r, Block... bs) {
        return bs[Math.min(bs.length - 1, (int) (r * bs.length))].defaultBlockState();
    }

    // ---- 建てる

    private static void set(ServerLevel l, int x, int y, int z, BlockState s) {
        l.setBlock(new BlockPos(x, y, z), s, Block.UPDATE_CLIENTS);
    }

    private static void buildRow(ServerLevel l, Arena a, int dx) {
        int cx = a.x(), cz = a.z(), r = a.radius(), out = r + SCENERY + 3;
        Theme t = a.theme();
        {
            for (int dz = -out; dz <= out; dz++) {
                double d = Math.hypot(dx, dz);
                int x = cx + dx, z = cz + dz;
                double edge = r + SCENERY + h(x, z, 91) * 3;
                if (d > edge) continue;
                if (d <= r + 0.5) {
                    // 床と、下へ垂れる浮島の底
                    set(l, x, FLOOR_Y - 1, z, floor(t, x, z, d, r));
                    int depth = 3 + (int) Math.min(16, (r - d) * 0.4 + h(x, z, 7) * 3);
                    for (int y = FLOOR_Y - 2; y >= FLOOR_Y - 1 - depth; y--) set(l, x, y, z, base(t, x, y, z, FLOOR_Y - 2 - y));
                    BlockState c = cover(t, x, z, d, r);
                    if (c != null) set(l, x, FLOOR_Y, z, c);
                    if (t == Theme.ASH) ashHall(l, x, z, dx, dz, d, r);
                } else if (d <= r + 2.5) {
                    // 壁(内に灯り)と、その上の見えない壁
                    double ang = Math.atan2(dz, dx);
                    for (int y = FLOOR_Y - 1; y < FLOOR_Y - 1 + WALL_H; y++) set(l, x, y, z, wall(t, x, y, z, ang, d <= r + 1.5));
                    for (int y = FLOOR_Y - 2; y >= FLOOR_Y - 6; y--) set(l, x, y, z, base(t, x, y, z, FLOOR_Y - 2 - y));
                    for (int y = FLOOR_Y - 1 + WALL_H; y <= FLOOR_Y + BARRIER_H; y++) set(l, x, y, z, Blocks.BARRIER.defaultBlockState());
                    BlockState cap = wallCap(t, x, z, ang);
                    if (cap != null) set(l, x, FLOOR_Y - 1 + WALL_H, z, cap);
                } else {
                    outside(l, t, x, z, d, r, edge, cx, cz);
                }
            }
        }
    }

    /** 床の上の面(主題ごとの斑・真ん中の円・半径の半ばの輪)。 */
    private static BlockState floor(Theme t, int x, int z, double d, int r) {
        boolean ring = Math.abs(d - r * 0.55) < 0.6, mid = d < 2.6;
        double p = patch(x, z, 11);
        return switch (t) {
            case CRATER -> ring || mid ? Blocks.SHROOMLIGHT.defaultBlockState()
                    : h(x, z, 13) < 0.04 ? Blocks.SHROOMLIGHT.defaultBlockState()   // 溶岩の滲み
                    : pick(p, Blocks.BLACKSTONE, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.POLISHED_BLACKSTONE, Blocks.SMOOTH_BASALT);
            case PASTURE -> ring ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : mid ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
                    : p < 0.12 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
            case FOREST -> ring ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : mid ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
                    : pick(p, Blocks.MOSS_BLOCK, Blocks.MOSS_BLOCK, Blocks.PODZOL, Blocks.GRASS_BLOCK, Blocks.ROOTED_DIRT);
            case SHRINE -> ring ? Blocks.CHISELED_SANDSTONE.defaultBlockState() : mid ? Blocks.GOLD_BLOCK.defaultBlockState()
                    : ((x + z) & 7) == 0 ? Blocks.CUT_SANDSTONE.defaultBlockState()   // 斜めの目地
                    : pick(p, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.CUT_SANDSTONE);
            case ICE -> ring || mid ? Blocks.SEA_LANTERN.defaultBlockState()
                    : pick(p, Blocks.SNOW_BLOCK, Blocks.SNOW_BLOCK, Blocks.CALCITE, Blocks.POLISHED_DIORITE);
            case BONES -> ring ? Blocks.BONE_BLOCK.defaultBlockState() : mid ? Blocks.MUD_BRICKS.defaultBlockState()
                    : pick(p, Blocks.PACKED_MUD, Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.COARSE_DIRT, Blocks.MOSS_BLOCK);
            // 灰の場: 焼けた宮殿の床(黒石の煉瓦・ひび・金の縁の輪・真ん中の紋)。壁の外(d = 999)は灰の砂丘
            case ASH -> d > r + 3 ? pick(p, Blocks.SMOOTH_BASALT, Blocks.TUFF, Blocks.TUFF, Blocks.BASALT, Blocks.SOUL_SOIL)
                    : ring ? Blocks.GILDED_BLACKSTONE.defaultBlockState() : mid ? Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState()
                    : h(x, z, 13) < 0.05 ? Blocks.SMOOTH_BASALT.defaultBlockState()
                    : pick(p, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.BLACKSTONE);
        };
    }

    /** 床の下(浮島の底。depth = 床の下からの深さ)。 */
    private static BlockState base(Theme t, int x, int y, int z, int depth) {
        double p = h(x, y * 7 + z, 17);
        return switch (t) {
            case CRATER -> p < 0.3 ? Blocks.BASALT.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
            case PASTURE -> depth < 2 ? Blocks.DIRT.defaultBlockState() : p < 0.2 ? Blocks.ANDESITE.defaultBlockState() : Blocks.STONE.defaultBlockState();
            case FOREST -> depth < 2 ? Blocks.DIRT.defaultBlockState() : p < 0.3 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.STONE.defaultBlockState();
            case SHRINE -> p < 0.3 ? Blocks.SMOOTH_SANDSTONE.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
            case ICE -> p < 0.25 ? Blocks.PACKED_ICE.defaultBlockState() : Blocks.STONE.defaultBlockState();
            case BONES -> depth < 2 ? Blocks.PACKED_MUD.defaultBlockState() : p < 0.3 ? Blocks.TUFF.defaultBlockState() : Blocks.DIRT.defaultBlockState();
            case ASH -> p < 0.3 ? Blocks.BASALT.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
        };
    }

    /** 床の上に置く飾り(草・苔の敷物。通れる物だけ)。 */
    private static BlockState cover(Theme t, int x, int z, double d, int r) {
        if (d < 3 || Math.abs(d - r * 0.55) < 1.2) return null;
        double p = h(x, z, 23);
        return switch (t) {
            case PASTURE -> p < 0.07 ? Blocks.SHORT_GRASS.defaultBlockState() : p < 0.085 ? Blocks.DANDELION.defaultBlockState()
                    : p < 0.095 ? Blocks.CORNFLOWER.defaultBlockState() : null;
            case FOREST -> p < 0.05 ? Blocks.FERN.defaultBlockState() : p < 0.12 ? Blocks.MOSS_CARPET.defaultBlockState() : null;
            default -> null;
        };
    }

    /** 壁(inner = 内側の列。内側に一定の間で灯りを埋める)。 */
    private static BlockState wall(Theme t, int x, int y, int z, double ang, boolean inner) {
        int seg = (int) Math.floor((ang + Math.PI) / (Math.PI * 2) * 32);
        boolean lamp = inner && y == FLOOR_Y && seg % 2 == 0 && h(seg, 0, 29) < 2;
        double p = h(x, y * 13 + z, 31);
        return switch (t) {
            case CRATER -> lamp ? Blocks.SHROOMLIGHT.defaultBlockState() : p < 0.4 ? Blocks.POLISHED_BASALT.defaultBlockState() : Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
            case PASTURE -> lamp ? Blocks.OCHRE_FROGLIGHT.defaultBlockState() : p < 0.4 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
            case FOREST -> lamp ? Blocks.SHROOMLIGHT.defaultBlockState() : p < 0.35 ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            case SHRINE -> lamp ? Blocks.OCHRE_FROGLIGHT.defaultBlockState() : seg % 4 == 1 ? Blocks.CHISELED_SANDSTONE.defaultBlockState() : Blocks.CUT_SANDSTONE.defaultBlockState();
            case ICE -> lamp ? Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState() : p < 0.3 ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
            case BONES -> lamp ? Blocks.VERDANT_FROGLIGHT.defaultBlockState() : seg % 4 == 1 ? Blocks.BONE_BLOCK.defaultBlockState() : Blocks.MUD_BRICKS.defaultBlockState();
            case ASH -> lamp ? Blocks.SHROOMLIGHT.defaultBlockState() : seg % 4 == 1 ? Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState()
                    : p < 0.4 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        };
    }

    /** 壁の上の飾り(見えない壁の一番下に置く。無ければ null)。 */
    private static BlockState wallCap(Theme t, int x, int z, double ang) {
        int seg = (int) Math.floor((ang + Math.PI) / (Math.PI * 2) * 48);
        if (h(x, z, 37) > 0.25) return null;
        return switch (t) {
            case PASTURE -> seg % 3 == 0 ? Blocks.LANTERN.defaultBlockState() : null;
            case SHRINE -> seg % 4 == 0 ? Blocks.DECORATED_POT.defaultBlockState() : null;
            case ICE -> Blocks.SNOW.defaultBlockState();
            case ASH -> seg % 4 == 0 ? Blocks.SOUL_LANTERN.defaultBlockState() : null;
            default -> null;
        };
    }

    /** 壁の外の地面(火口は溶岩の堀)。 */
    private static void outside(ServerLevel l, Theme t, int x, int z, double d, int r, double edge, int cx, int cz) {
        int top = FLOOR_Y - 1;
        if (t == Theme.CRATER) {
            // 溶岩の堀: 壁のすぐ外から縁の手前まで、床より 2 段低い。縁は玄武岩
            boolean lip = d > edge - 2.5;
            int y0 = lip ? FLOOR_Y - 1 + (int) (h(x, z, 41) * 3) : FLOOR_Y - 3;
            for (int y = y0; y >= FLOOR_Y - 7; y--) set(l, x, y, z, base(t, x, y, z, y0 - y));
            if (!lip) set(l, x, FLOOR_Y - 2, z, Blocks.LAVA.defaultBlockState());
            return;
        }
        if (t == Theme.ASH) {
            // 灰の砂丘(王の周り ASH_KING_FLAT は平ら。王は北の灰の中)。砂丘の筋に燃える灰(人は入れない所)
            int kz = -ASH_KING_OUT;
            double dk = Math.hypot(x - cx, z - (cz + kz));
            int dune = dk < ASH_KING_FLAT ? 0 : (int) Math.round(Math.min(1.0, (dk - ASH_KING_FLAT) / 4.0) * (1 + patch(x, z, 61) * 2.4));
            int y0 = top + dune;
            set(l, x, y0, z, h(x, z, 63) < 0.04 && dk > ASH_KING_FLAT ? Blocks.MAGMA_BLOCK.defaultBlockState() : floor(t, x, z, 999, r));
            for (int y = y0 - 1; y >= top - 4; y--) set(l, x, y, z, base(t, x, y, z, y0 - 1 - y));
            return;
        }
        set(l, x, top, z, floor(t, x, z, 999, r));
        for (int y = top - 1; y >= top - 4; y--) set(l, x, y, z, base(t, x, y, z, top - 1 - y));
        BlockState c = cover(t, x, z, 999, r);
        if (c != null) set(l, x, FLOOR_Y, z, c);
    }

    /**
     * 灰の場の床(灰に沈む王の専用の玉座の間。依頼者の指示 2026-12-10「灰王の祭壇は専用のものを作成して」):
     * 南から北の玉座へ金の縁の参道・参道を横切る金の帯(4 本)・積もった灰の斑(通れる敷物)。
     */
    private static void ashHall(ServerLevel l, int x, int z, int dx, int dz, double d, int r) {
        int adx = Math.abs(dx);
        if (adx <= 2 && d > 2.6) {
            set(l, x, FLOOR_Y - 1, z, adx == 2 ? Blocks.GILDED_BLACKSTONE.defaultBlockState()
                    : Math.floorMod(dz, 4) == 0 ? Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState() : Blocks.POLISHED_BLACKSTONE.defaultBlockState());
            return;
        }
        if (Math.floorMod(dz, 10) == 5 && adx <= r * 0.8 && Math.abs(d - r * 0.55) > 1.2) {
            set(l, x, FLOOR_Y - 1, z, h(x, z, 81) < 0.15 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Blocks.GILDED_BLACKSTONE.defaultBlockState());
            return;
        }
        if (d > 4 && h(x, z, 83) < 0.06) set(l, x, FLOOR_Y, z, Blocks.GRAY_CARPET.defaultBlockState());
    }

    /**
     * 灰の場の北の大きな玉座(王の後ろ。王は場の外の灰の中で OUT_SCALE 倍で立つので、背は高く)。
     * 3 段の段・座(灰の積もった)・肘掛け・高い背(真ん中が割れ、上に金の冠の歯)・左右の門の柱と梁・梁から鎖で吊る魂の灯。
     */
    private static void ashThrone(ServerLevel l, int cx, int cz) {
        int front = cz - ASH_KING_OUT - 4, y0 = FLOOR_Y - 1;
        BlockState pb = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), ch = Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState(),
                gild = Blocks.GILDED_BLACKSTONE.defaultBlockState(), cr = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
                bas = Blocks.POLISHED_BASALT.defaultBlockState();
        // 段(3 段。前から奥へ上がる)
        for (int dx = -12; dx <= 12; dx++)
            for (int k = 0; k <= 8; k++) {
                int step = Math.min(3, k / 2 + 1);
                for (int y = y0 - 4; y <= y0 + step; y++) set(l, cx + dx, y, front - k, y == y0 + step && (Math.abs(dx) == 12 || k == (step - 1) * 2) ? gild : pb);
            }
        int top = y0 + 3, seatF = front - 3, back = front - 8;
        // 座と肘掛け
        for (int dx = -9; dx <= 9; dx++)
            for (int z = back + 1; z <= seatF; z++) {
                int adx = Math.abs(dx);
                if (adx <= 6) {
                    for (int y = top + 1; y <= top + 3; y++) set(l, cx + dx, y, z, y == top + 3 ? ch : pb);
                    if (h(dx, z, 85) < 0.5) set(l, cx + dx, top + 4, z, Blocks.GRAY_CARPET.defaultBlockState());
                } else {
                    for (int y = top + 1; y <= top + 7; y++) set(l, cx + dx, y, z, y == top + 7 ? (z == seatF ? gild : ch) : pb);
                }
            }
        // 背(真ん中が高い。真ん中の割れ目。上に金の冠の歯)
        for (int dx = -9; dx <= 9; dx++) {
            int adx = Math.abs(dx), hb = 24 - adx;
            for (int z = back - 1; z <= back; z++)
                for (int y = top + 1; y <= top + hb; y++) {
                    if (adx <= 1 && y > top + hb - 7) break;
                    set(l, cx + dx, y, z, y == top + hb ? gild : h(dx, y * 7 + z, 87) < 0.15 ? cr : y % 5 == 0 ? ch : pb);
                }
            if (adx % 3 == 0 && adx > 1)
                for (int y = 1; y <= 3; y++) set(l, cx + dx, top + hb + y, back, gild);
        }
        // 門の柱(左右)と梁、梁から吊る鎖と魂の灯
        int gz = front + 2, gh = 30;
        for (int sgn = -1; sgn <= 1; sgn += 2)
            for (int ox = 0; ox <= 1; ox++)
                for (int oz = 0; oz <= 1; oz++)
                    for (int y = y0 - 4; y <= y0 + gh; y++)
                        set(l, cx + sgn * 15 + ox * sgn, y, gz - oz, y == y0 || y == y0 + gh ? ch : h(ox, y * 3 + oz, 89 + sgn) < 0.2 ? cr : bas);
        for (int dx = -16; dx <= 16; dx++)
            for (int oz = 0; oz <= 1; oz++) {
                if (Math.abs(dx) < 4 && h(dx, oz, 91) < 0.6) continue;   // 梁の真ん中が崩れている
                set(l, cx + dx, y0 + gh, gz - oz, Math.abs(dx) % 4 == 0 ? gild : pb);
            }
        for (int dx : new int[] {-11, -7, 7, 11}) {
            int len = 6 + (int) (h(dx, 1, 93) * 6);
            for (int y = 1; y <= len; y++) set(l, cx + dx, y0 + gh - y, gz, Blocks.CHAIN.defaultBlockState());
            set(l, cx + dx, y0 + gh - len - 1, gz, Blocks.SOUL_LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        }
    }

    /** 壁の外の景色(主題ごと)。 */
    private static void scenery(ServerLevel l, Arena a) {
        int cx = a.x(), cz = a.z(), r = a.radius();
        switch (a.theme()) {
            case CRATER -> {
                // 業火から隠れる岩(火口の足場と同じ所・大きさ。竜の業火と滅尽の炎海の岩陰)
                for (int[] k : WorldShape.ARENA_ROCKS)
                    for (int ox = -WorldShape.ROCK_HALF; ox <= WorldShape.ROCK_HALF; ox++)
                        for (int oz = -WorldShape.ROCK_HALF; oz <= WorldShape.ROCK_HALF; oz++)
                            for (int y = FLOOR_Y; y < FLOOR_Y + WorldShape.ROCK_H; y++)
                                set(l, cx + k[0] + ox, y, cz + k[1] + oz, h(ox, y * 3 + oz, 44) < 0.4 ? Blocks.BASALT.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState());
                // 堀の外の玄武岩の柱
                for (int i = 0; i < 28; i++) {
                    double ang = Math.PI * 2 * i / 28 + h(i, 1, 43) * 0.15, rr = r + SCENERY - 1 + h(i, 2, 43) * 2;
                    int x = cx + (int) Math.round(Math.cos(ang) * rr), z = cz + (int) Math.round(Math.sin(ang) * rr), hh = 4 + (int) (h(i, 3, 43) * 9);
                    for (int y = FLOOR_Y - 1; y < FLOOR_Y - 1 + hh; y++) set(l, x, y, z, Blocks.BASALT.defaultBlockState());
                    if (h(i, 4, 43) < 0.5) set(l, x, FLOOR_Y - 1 + hh, z, Blocks.MAGMA_BLOCK.defaultBlockState());
                }
            }
            case PASTURE -> {
                // 星を見る立石の輪と干し草
                for (int i = 0; i < 15; i++) {
                    double ang = Math.PI * 2 * i / 15;
                    int x = cx + (int) Math.round(Math.cos(ang) * (r + 6)), z = cz + (int) Math.round(Math.sin(ang) * (r + 6)), hh = 4 + (int) (h(i, 5, 47) * 4);
                    for (int y = FLOOR_Y; y < FLOOR_Y + hh; y++) for (int[] o : new int[][] {{0, 0}, {1, 0}, {0, 1}, {1, 1}})
                        set(l, x + o[0], y, z + o[1], h(x + o[0], y, 49) < 0.3 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.STONE.defaultBlockState());
                    if (i % 3 == 0) set(l, x, FLOOR_Y + hh, z + 1, Blocks.AMETHYST_CLUSTER.defaultBlockState());   // 星の欠片
                }
                for (int i = 0; i < 10; i++) {
                    double ang = Math.PI * 2 * (i + 0.5) / 10;
                    int x = cx + (int) Math.round(Math.cos(ang) * (r + 9)), z = cz + (int) Math.round(Math.sin(ang) * (r + 9));
                    set(l, x, FLOOR_Y, z, Blocks.HAY_BLOCK.defaultBlockState());
                    if (i % 2 == 0) set(l, x, FLOOR_Y + 1, z, Blocks.HAY_BLOCK.defaultBlockState());
                }
            }
            case FOREST -> {
                // 虚ろの森の大木(幹は濃い樫とトウヒ、梢に茸の灯り)
                for (int i = 0; i < 40; i++) {
                    double ang = Math.PI * 2 * i / 40 + h(i, 1, 53) * 0.12, rr = r + 4 + h(i, 2, 53) * (SCENERY - 5);
                    int x = cx + (int) Math.round(Math.cos(ang) * rr), z = cz + (int) Math.round(Math.sin(ang) * rr);
                    int hh = 10 + (int) (h(i, 3, 53) * 8);
                    Block log = i % 3 == 0 ? Blocks.SPRUCE_LOG : Blocks.DARK_OAK_LOG;
                    for (int y = FLOOR_Y; y < FLOOR_Y + hh; y++) set(l, x, y, z, log.defaultBlockState());
                    BlockState leaf = Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
                    int top = FLOOR_Y + hh;
                    for (int ox = -3; ox <= 3; ox++) for (int oy = -2; oy <= 2; oy++) for (int oz = -3; oz <= 3; oz++) {
                        if (ox * ox + oy * oy * 2 + oz * oz > 10 || h(x + ox, top + oy, z + oz) < 0.15) continue;
                        if (ox == 0 && oz == 0 && oy < 0) continue;
                        set(l, x + ox, top + oy, z + oz, leaf);
                    }
                    if (i % 2 == 0) set(l, x, top - 2, z, Blocks.SHROOMLIGHT.defaultBlockState());
                }
            }
            case SHRINE -> {
                // 祭殿の柱(上に灯り)
                for (int i = 0; i < 18; i++) {
                    double ang = Math.PI * 2 * i / 18;
                    int x = cx + (int) Math.round(Math.cos(ang) * (r + 6)), z = cz + (int) Math.round(Math.sin(ang) * (r + 6)), hh = 9;
                    for (int y = FLOOR_Y; y < FLOOR_Y + hh; y++)
                        set(l, x, y, z, y == FLOOR_Y || y == FLOOR_Y + hh - 1 ? Blocks.CHISELED_SANDSTONE.defaultBlockState() : Blocks.CUT_SANDSTONE.defaultBlockState());
                    for (int[] o : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) set(l, x + o[0], FLOOR_Y + hh, z + o[1], Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState());
                    set(l, x, FLOOR_Y + hh, z, Blocks.OCHRE_FROGLIGHT.defaultBlockState());
                    if (i % 3 == 0) set(l, x, FLOOR_Y + hh + 1, z, Blocks.GOLD_BLOCK.defaultBlockState());
                }
            }
            case ICE -> {
                // 氷の棘
                for (int i = 0; i < 26; i++) {
                    double ang = Math.PI * 2 * i / 26 + h(i, 1, 59) * 0.2, rr = r + 5 + h(i, 2, 59) * (SCENERY - 6);
                    int x = cx + (int) Math.round(Math.cos(ang) * rr), z = cz + (int) Math.round(Math.sin(ang) * rr), hh = 6 + (int) (h(i, 3, 59) * 12);
                    for (int y = 0; y < hh; y++) {
                        double w = 1.8 * (1 - (double) y / hh);
                        for (int ox = -2; ox <= 2; ox++) for (int oz = -2; oz <= 2; oz++)
                            if (ox * ox + oz * oz <= w * w + 0.3) set(l, x + ox, FLOOR_Y + y, z + oz, y > hh * 0.6 ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState());
                    }
                }
            }
            case BONES -> {
                // 鯨の肋骨のアーチ(東西の両側から、場の上へ反る)
                for (int k = -3; k <= 3; k++) {
                    int z = cz + (int) Math.round(k * r * 0.22);
                    for (int s : new int[] {-1, 1}) {
                        double x0 = r + 6 - Math.abs(k) * 0.8;
                        for (int i = 0; i <= 40; i++) {
                            double u = i / 40.0;
                            double xr = x0 - r * 0.28 * Math.sin(u * Math.PI / 2) * u, y = 22 * Math.sin(u * Math.PI / 2) - 2 * u;
                            set(l, cx + (int) Math.round(s * xr), FLOOR_Y + (int) Math.round(y), z, Blocks.BONE_BLOCK.defaultBlockState());
                            set(l, cx + (int) Math.round(s * xr), FLOOR_Y + (int) Math.round(y), z + 1, Blocks.BONE_BLOCK.defaultBlockState());
                        }
                    }
                }
                for (int i = 0; i < 16; i++) {
                    double ang = Math.PI * 2 * i / 16;
                    int x = cx + (int) Math.round(Math.cos(ang) * (r + 4)), z = cz + (int) Math.round(Math.sin(ang) * (r + 4));
                    set(l, x, FLOOR_Y, z, Blocks.MUD_BRICK_WALL.defaultBlockState());
                    set(l, x, FLOOR_Y + 1, z, Blocks.VERDANT_FROGLIGHT.defaultBlockState());
                }
            }
            case ASH -> {
                // 焼けた宮殿の柱(折れた物・倒れた物)と、上で燃える篝火。北の王の居る所(左右 45 度)は空ける
                for (int i = 0; i < 22; i++) {
                    double ang = Math.PI * 2 * i / 22 + h(i, 1, 67) * 0.1, rr = r + 4 + h(i, 2, 67) * 3;
                    if (Math.abs(Math.sin(ang) + 1) < 0.3) continue;        // 北(-z)の側
                    int x = cx + (int) Math.round(Math.cos(ang) * rr), z = cz + (int) Math.round(Math.sin(ang) * rr);
                    boolean broken = h(i, 3, 67) < 0.4;
                    int hh = broken ? 3 + (int) (h(i, 4, 67) * 4) : 9 + (int) (h(i, 4, 67) * 5);
                    for (int y = FLOOR_Y - 1; y < FLOOR_Y - 1 + hh; y++)
                        for (int[] o : new int[][] {{0, 0}, {1, 0}, {0, 1}, {1, 1}})
                            set(l, x + o[0], y, z + o[1], y == FLOOR_Y - 1 ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                                    : h(x + o[0], y, 69) < 0.25 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Blocks.POLISHED_BASALT.defaultBlockState());
                    if (!broken) {
                        for (int[] o : new int[][] {{0, 0}, {1, 0}, {0, 1}, {1, 1}}) set(l, x + o[0], FLOOR_Y - 1 + hh, z + o[1], Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
                        set(l, x, FLOOR_Y + hh, z, Blocks.CAMPFIRE.defaultBlockState());
                    } else if (i % 2 == 0) {
                        // 倒れた柱の胴(外へ向けて寝かせる)
                        int dx = (int) Math.signum(Math.round(Math.cos(ang) * 2)), dz = (int) Math.signum(Math.round(Math.sin(ang) * 2));
                        for (int k = 2; k < 7; k++) set(l, x + dx * k, FLOOR_Y, z + dz * k, Blocks.POLISHED_BASALT.defaultBlockState());
                    }
                }
                // 王の後ろの大きな玉座(王の背景。2026-12-10 に崩れた壁から替えた)
                ashThrone(l, cx, cz);
                // 南の入口の左右の魂の篝火(参道の先)
                for (int sgn = -1; sgn <= 1; sgn += 2) {
                    int x = cx + sgn * 4, z = cz + r + 4;
                    for (int y = FLOOR_Y - 1; y <= FLOOR_Y + 1; y++) set(l, x, y, z, Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
                    set(l, x, FLOOR_Y + 2, z, Blocks.SOUL_CAMPFIRE.defaultBlockState());
                }
            }
        }
    }
}
