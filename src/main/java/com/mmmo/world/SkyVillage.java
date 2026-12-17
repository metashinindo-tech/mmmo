package com.mmmo.world;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 天巣の隠れ里スヴァルティンド(依頼者の指示 2026-11-22: ワイバーンの飛行でしか行けない隠れ里。場所 = グラシエ山脈の高い峰の上、依頼者の選択)。純関数。
 * 東の山並みの南の外れ(タルンの南の平地の東)に、切り立った岩の峰を一本立てる。頂は平らで(TOP_Y)、縁は外へ 1 ブロック出るごとに STEEP ずつ落ちる崖
 * (歩いては登れない。世界の設置は禁止なので積んでも登れない)。頂に里: 広場(ワイバーンの降り場)、里長の家・里の店・竜乗りの厩・家、縁に柵と灯り。
 * 置き方は私の判断(場所・高さ・建物の数)。中身(店・依頼・NPC)は data/mmmo/rpg の sky_village と NPC svanhild・tora・einar。転移地点は置かない(依頼者の選択)。
 */
public final class SkyVillage {

    private SkyVillage() {}

    public static final String ID = "svartind";
    /** 峰の真ん中(世界の座標)と頂の高さ。 */
    public static final int X = 1650, Z = -3170, TOP_Y = 218;   // 周りの峰の麓 130〜160 から 60 ほど抜ける(ProbeSky で選んだ。拠点・狩場・道から離れた所)
    /** 頂の半径(縁は NOISE だけ揺れる)、崖の裾の幅と 1 ブロックごとの落ち方。 */
    public static final double R = 25, NOISE = 3, SKIRT = 14, STEEP = 6;
    /** 町の題名・地図の範囲(TownEntry)。整地には使わない(崖の高さは raise が決める)。 */
    public static final WorldLayout.Site SITE = new WorldLayout.Site(ID, X, Z, (int) R, 0, TOP_Y);

    private static final int SEED = WorldShape.SEED + 4100;

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), SNOW = of(Blocks.SNOW_BLOCK), STONE = of(Blocks.STONE), P_ANDESITE = of(Blocks.POLISHED_ANDESITE),
            BRICKS = of(Blocks.STONE_BRICKS), COBBLE = of(Blocks.COBBLESTONE), GRAVEL = of(Blocks.GRAVEL), CALCITE = of(Blocks.CALCITE),
            SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE), LANTERN = of(Blocks.LANTERN), CAMPFIRE = of(Blocks.CAMPFIRE), HAY = of(Blocks.HAY_BLOCK),
            BLUE_ICE = of(Blocks.BLUE_ICE), WALL = of(Blocks.COBBLESTONE_WALL), BANNER_WOOL = of(Blocks.BLUE_WOOL);

    /** 頂の縁の半径(向きで揺れる)。 */
    public static double rim(double x, double z) {
        double a = Math.atan2(z - Z, x - X);
        return R + NOISE * (Noise.fbm(Math.cos(a) * 3 + 11, Math.sin(a) * 3 - 7, 2, SEED) - 0.5) * 2;
    }

    /** 地形の高さを峰で持ち上げる(WorldShape.sample。素の高さより下げない)。 */
    public static double raise(int x, int z, double h) {
        double dx = x - X, dz = z - Z;
        if (Math.abs(dx) > R + NOISE + SKIRT + 1 || Math.abs(dz) > R + NOISE + SKIRT + 1) return h;
        double d = Math.hypot(dx, dz), r = rim(x, z);
        if (d <= r) return Math.max(h, TOP_Y);
        if (d > r + SKIRT) return h;
        double jag = 3 * (Noise.rand01(x, z, SEED + 3) - 0.5);
        return Math.max(h, TOP_Y - (d - r) * STEEP + jag);
    }

    /** 頂の上か(建物と道を描く所)。 */
    public static boolean covers(int x, int z) {
        double dx = x - X, dz = z - Z;
        return dx * dx + dz * dz <= (R + NOISE + 1) * (R + NOISE + 1) && Math.hypot(dx, dz) <= rim(x, z);
    }

    /** 木を生やさない所(峰と裾)。 */
    public static boolean clearOfTrees(double x, double z) {
        return Math.hypot(x - X, z - Z) <= R + NOISE + SKIRT + 2;
    }

    // ---- 建物(世界の座標。地面 = TOP_Y)

    /** 里長の家・里の店・竜乗りの厩・家 2 軒。 */
    public static final List<GlacierVillages.Hut> HUTS = List.of(
            new GlacierVillages.Hut("sky_elder", X - 15, Z - 13, X - 8, Z - 7, TOP_Y, 5, 1, true, GlacierVillages.Look.MONK),
            new GlacierVillages.Hut("sky_shop", X + 7, Z - 13, X + 13, Z - 8, TOP_Y, 4, 3, true, GlacierVillages.Look.FISHER),
            new GlacierVillages.Hut("sky_rider", X + 6, Z + 6, X + 14, Z + 12, TOP_Y, 5, 0, false, GlacierVillages.Look.WATCH),
            new GlacierVillages.Hut("sky_house_1", X - 14, Z + 6, X - 9, Z + 11, TOP_Y, 4, 0, true, GlacierVillages.Look.CAVE),
            new GlacierVillages.Hut("sky_house_2", X - 3, Z + 13, X + 2, Z + 17, TOP_Y, 4, 0, false, GlacierVillages.Look.CAVE));

    /** 広場(ワイバーンの降り場)の半径。 */
    public static final int PLAZA = 6;

    public static GlacierVillages.Hut hut(String id) {
        for (GlacierVillages.Hut h : HUTS) if (h.id().equals(id)) return h;
        throw new IllegalArgumentException(id);
    }

    /** 頂の列を描く(WorldShape の重ね描き。列の土台は raise で頂まで積んである)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int g = TOP_Y - WorldShape.MIN_Y;
        for (int k = g + 1; k < Math.min(col.length, g + 24); k++) col[k] = AIR;
        for (int k = g - 3; k < g; k++) col[k] = GlacierVillages.rock(x, k, z);
        double d = Math.hypot(x - X, z - Z), r = rim(x, z);
        double q = Noise.rand01(x, z, SEED + 7);
        // 地面: 雪、広場は磨いた安山岩の輪(真ん中は青い氷の印)、家への道は砂利と丸石
        col[g] = q < 0.8 ? SNOW : q < 0.9 ? GRAVEL : STONE;
        if (d <= PLAZA) col[g] = d <= 1.5 ? BLUE_ICE : d >= PLAZA - 1 ? BRICKS : P_ANDESITE;
        if (onPath(x, z)) col[g] = q < 0.5 ? GRAVEL : COBBLE;
        // 縁の柵(落ちないように)と、柵の柱の灯り
        if (d > r - 1.2) {
            col[g + 1] = Math.floorMod(x * 7 + z * 3, 11) == 0 ? WALL : SPRUCE_FENCE;
            if (Math.floorMod(x * 7 + z * 3, 11) == 0) col[g + 2] = LANTERN;
            return;
        }
        // 広場の縁の灯り 4 つと、焚き火
        if (Math.abs(d - (PLAZA + 1.5)) < 0.5 && Math.floorMod(Math.round(Math.toDegrees(Math.atan2(z - Z, x - X))), 90) < 6) {
            col[g + 1] = SPRUCE_FENCE;
            col[g + 2] = SPRUCE_FENCE;
            col[g + 3] = LANTERN;
        }
        if (x == X - 4 && z == Z + 9) col[g + 1] = CAMPFIRE;
        // 厩の前の干し草と、里の旗(青い毛織)
        if (x >= X + 15 && x <= X + 16 && z >= Z + 7 && z <= Z + 8) col[g + 1] = HAY;
        if (x == X && z == Z - 16) {
            for (int k = 1; k <= 6; k++) col[g + k] = k <= 5 ? SPRUCE_FENCE : CALCITE;
            col[g + 5] = BANNER_WOOL;
            col[g + 4] = BANNER_WOOL;
        }
        for (GlacierVillages.Hut b : HUTS) {
            if (!b.roofCell(x, z)) continue;
            GlacierVillages.hut(b, x, z, col);
            if (b.foot(x, z)) GlacierVillages.furnish(b, x, z, col, b.id().equals("sky_shop") ? TownDetail.Role.SHOP : TownDetail.Role.HOUSE, b.x0(), b.z0());
        }
    }

    /** 広場から家の戸口へ伸びる道(幅 3)。 */
    private static boolean onPath(int x, int z) {
        for (GlacierVillages.Hut b : HUTS) {
            int[] o = b.outsideDoor();
            double vx = o[0] - X, vz = o[1] - Z, len = Math.hypot(vx, vz);
            double t = ((x - X) * vx + (z - Z) * vz) / (len * len);
            if (t < 0 || t > 1) continue;
            double px = X + vx * t - x, pz = Z + vz * t - z;
            if (Math.hypot(px, pz) <= 1.2 && Math.hypot(x - X, z - Z) > PLAZA - 1) return true;
        }
        return false;
    }

    /** NPC の立つ所(戸口の 1 つ内側。家具を避ける。世界の座標)。 */
    public static int[] npcSpot(String hutId) {
        GlacierVillages.Hut b = hut(hutId);
        int[] c = b.doorCell(), o = b.outsideDoor();
        return new int[] {2 * c[0] - o[0], TOP_Y + 1, 2 * c[1] - o[1]};
    }
}
