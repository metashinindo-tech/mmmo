package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * グラシエ山脈の都グラシオン(P4。純関数。配置 A「段々の城塞」: 依頼者の決定 2026-11-14。参考 ブリアンソンの城塞の上の町)。
 * 谷を塞ぐ鍵守りの本営。北へ石垣の 4 段で登る(段ごとに STEP 上がる): 1 段 = 広場(転移)・ギルド・店・宿・鍛冶屋・取引所・貸し馬屋(街道が東西に通る)、
 * 2 段 = 鑑定士・銀行・不動産屋・家並み、3 段 = 教会と墓地・兵舎・売り家、4 段 = 鍵守りの城(本丸と鐘楼・門楼)。
 * 南の門から城へ、真ん中を大通りの石段が登り、その真ん中を凍った雪解け水の溝が流れる。城壁は段ごとに折れて円く町を囲む(東・西・南に門)。
 * 家は石の 1 階に黒い木の上の階・石造り・黒い丸太の 3 型。屋根は軒の反った急な切妻で、雪(白い階段)と氷柱(軒の下の色ガラスの板)。
 * 座標は都の中心(転移地点)からの (u, v)。北 = −v。1 段目の地面の高さは G。
 */
public final class GlacionLayout {

    public static final WorldLayout.City CITY = WorldLayout.city("glacion");
    public static final int CX = CITY.x(), CZ = CITY.z(), G = CITY.y();
    /** 城壁の円の中心の v、内と外の半径、描く範囲、周りの地形へつなぐ幅。 */
    public static final int OV = -10, WALL_IN = 90, WALL_OUT = 93, R = 97, BLEND = 30;
    /** 段の高さと、段の境(段 k の南の縁の v。真ん中から離れるほど少し南へ反る)。 */
    public static final int STEP = 12;
    public static final int[] EDGE = {0, -24, -46, -68};
    /** 大通り(南北)の半幅、東西の街道の v と半幅、脇の石段の u、広場、凍った泉、南の小路と縦の小路。 */
    public static final int MAIN = 3, HW_V = 6, HW = 3, SIDE = 62, SQ_U = 22, SQ_N = -20, SQ_S = 14, FOUNTAIN_V = -14, LANE_V = 45, LANE_U = 46;
    /** 小路の半幅(作り直し 2026-11-19: 1 → 2、5 幅)。 */
    public static final int LANE_HALF = 2;
    /** 城壁の高さ、門の半幅と高さ。 */
    public static final int WALL_H = 9, GATE_HALF = 2, GATE_H = 6;
    /** 城(本丸)の範囲、高さ、鐘楼。 */
    public static final int KEEP_U = 20, KEEP_N = -97, KEEP_S = -84, KEEP_H = 14, BELL_HALF = 4, BELL_N = -95, BELL_S = -87, BELL_TOP = 30, GATEHOUSE_V = -80;
    /** 宿の階、教会の高さと塔、ギルドの塔。 */
    public static final int INN_F2 = 5, INN_F3 = 10, INN_TOP = 14, CHURCH_H = 10, CHURCH_TOWER = 24, GUILD_H = 11, GUILD_TOWER = 34;
    /** 銀行の金庫の床(地面からの高さ)。 */
    public static final int VAULT_FLOOR = -5;

    private static final int SEED = WorldShape.SEED + 2200;

    public enum Kind { HOUSE, FACILITY }

    /**
     * 家の型(依頼者の決定 2026-11-14: 見た目の作り直しは案 C「混ぜる」): TOWNHOUSE = 1 段目の色とりどりの細い町家(煉瓦・色の素焼き・白い蛇腹・店先・ドーマー窓)、
     * VILLA = 2 段目の白亜の館(石英の柱・平らな屋根の手すり・黒いドーム)、STONE = 3 段目の暗い石の家(深層岩・縦長の窓・雪の急な屋根)、
     * CHALET・LOG = 鍛冶屋・貸し馬屋・取引所の木の建物。
     */
    public enum Style { TOWNHOUSE, VILLA, STONE, CHALET, LOG }

    /** 建物。段 level、足元 (u0, v0)〜(u1, v1)、壁の高さ h、扉の向き door(0 北・1 東・2 南・3 西)、棟の向き、材の乱数。 */
    public record Building(String id, Kind kind, Style style, int level, int u0, int v0, int u1, int v1, int h, int door, boolean ridgeU, int variant) {
        public int w() { return u1 - u0 + 1; }
        public int d() { return v1 - v0 + 1; }

        public int eave() {
            return style == Style.CHALET ? 2 : 1;
        }

        public boolean foot(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }

        public boolean roofCell(int u, int v) {
            int e = id.equals("citadel") ? 5 : eave();
            return u >= u0 - e && u <= u1 + e && v >= v0 - e && v <= v1 + e;
        }

        public int[] center() {
            return new int[] {(u0 + u1) / 2, (v0 + v1) / 2};
        }

        /** 扉の列(扉の向きの壁の真ん中)。 */
        public int[] doorCell() {
            int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
            return switch (door) {
                case 0 -> new int[] {mu, v0};
                case 1 -> new int[] {u1, mv};
                case 2 -> new int[] {mu, v1};
                default -> new int[] {u0, mv};
            };
        }

        /** 戸の外の 1 マス。 */
        public int[] outsideDoor() {
            int[] c = doorCell();
            return switch (door) {
                case 0 -> new int[] {c[0], c[1] - 1};
                case 1 -> new int[] {c[0] + 1, c[1]};
                case 2 -> new int[] {c[0], c[1] + 1};
                default -> new int[] {c[0] - 1, c[1]};
            };
        }

        /** 扉の前 2 マス。 */
        public int[] doorstep() {
            int[] c = doorCell();
            return switch (door) {
                case 0 -> new int[] {c[0], c[1] - 2};
                case 1 -> new int[] {c[0] + 2, c[1]};
                case 2 -> new int[] {c[0], c[1] + 2};
                default -> new int[] {c[0] - 2, c[1]};
            };
        }

        public int ground() {
            return G + STEP * level;
        }
    }

    /** 囲いだけの場所(貸し馬屋の放牧場)。 */
    public static final int[] PADDOCK = {58, 23, 76, 32};

    private GlacionLayout() {}

    // ---- 段と高さ

    /** 段 k の境の v(列 u)。 */
    public static int edge(int k, int u) {
        return EDGE[k] + (int) Math.round(6.0 * u * u / 8100.0);
    }

    /** 段(0 = 南の 1 段目 〜 3 = 城の段)。 */
    public static int level(int u, int v) {
        for (int k = 3; k >= 1; k--) if (v < edge(k, u)) return k;
        return 0;
    }

    private static boolean stairCol(int u, int k) {
        return Math.abs(u) <= MAIN || (k <= 2 && Math.abs(Math.abs(u) - SIDE) <= 1);
    }

    /** 石段の段か(段の境の北の STEP − 1 列)。 */
    public static boolean stairStep(int u, int v) {
        int k = level(u, v);
        if (k == 0 || !stairCol(u, k)) return false;
        int d = edge(k, u) - v;
        return d >= 1 && d < STEP;
    }

    /** 地面の一番上の高さ(石段を含む)。 */
    public static int top(int u, int v) {
        int k = level(u, v);
        if (k > 0 && stairCol(u, k)) {
            int d = edge(k, u) - v;
            if (d >= 1 && d < STEP) return G + STEP * (k - 1) + d;
        }
        return G + STEP * k;
    }

    /** 石垣(隣より 2 以上高い列)。 */
    public static boolean retaining(int u, int v) {
        int t = top(u, v);
        return top(u + 1, v) < t - 1 || top(u - 1, v) < t - 1 || top(u, v + 1) < t - 1 || top(u, v - 1) < t - 1;
    }

    /** 城壁の円の中心からの距離。 */
    private static double ring(int u, int v) {
        return Math.sqrt((double) u * u + (double) (v - OV) * (v - OV));
    }

    public static boolean covers(int x, int z) {
        return ring(x - CX, z - CZ) <= R;
    }

    /** 整地(WorldLayout.flatten が先に聞く): 範囲の中は段をなだらかにした高さ、外は BLEND で周りへつなぐ。範囲の外は null。 */
    @Nullable
    public static double[] flatten(double x, double z) {
        double u = x - CX, v = z - CZ, d = Math.sqrt(u * u + (v - OV) * (v - OV));
        if (d > R + BLEND) return null;
        double y = G;
        for (int k = 1; k <= 3; k++) {
            double e = EDGE[k] + 6.0 * u * u / 8100.0;
            double t = Math.max(0, Math.min(1, (e - v + 3) / 8.0));
            y += STEP * t * t * (3 - 2 * t);
        }
        if (d <= R) return new double[] {1, y, 0};
        double t = 1 - (d - R) / BLEND;
        return new double[] {t * t * (3 - 2 * t), y, 0};
    }

    // ---- 通り

    static boolean plaza(int u, int v) {
        return Math.abs(u) <= SQ_U && v >= SQ_N && v <= SQ_S;
    }

    static boolean highway(int u, int v) {
        return Math.abs(v - HW_V) <= HW && level(u, v) == 0;
    }

    static boolean mainStreet(int u, int v) {
        return Math.abs(u) <= MAIN && v >= GATEHOUSE_V - 3;
    }

    static boolean lane(int u, int v) {
        if (level(u, v) != 0 || v <= HW_V + HW) return false;
        return (Math.abs(v - LANE_V) <= LANE_HALF && Math.abs(u) <= 84) || Math.abs(Math.abs(u) - LANE_U) <= LANE_HALF;
    }

    /** 段の縁の遊歩道(2・3 段目の石垣の上の 4 列)と、1 段目の石垣の下の 3 列。 */
    static boolean promenade(int u, int v) {
        int k = level(u, v);
        if (k == 0) return v < edge(1, u) + 4 && v >= edge(1, u);
        if (k > 2) return false;
        int d = edge(k, u) - v;
        return d >= 1 && d <= 4;
    }

    /** 城の前庭(4 段目、門楼から本丸の前まで)。 */
    static boolean forecourt(int u, int v) {
        return level(u, v) == 3 && v > KEEP_S && Math.abs(u) <= 34;
    }

    static boolean street(int u, int v) {
        return plaza(u, v) || highway(u, v) || mainStreet(u, v) || lane(u, v) || promenade(u, v) || forecourt(u, v) || stairStep(u, v);
    }

    // ---- 城壁の塔と門

    /** 門(0 = 無い、1 = 西、2 = 東、3 = 南)。城壁の帯の中だけ意味がある。 */
    static int gate(int u, int v) {
        if (Math.abs(v - HW_V) <= GATE_HALF) return u < 0 ? 1 : 2;
        if (Math.abs(u) <= GATE_HALF && v > 0) return 3;
        return 0;
    }

    private static final double MID = (WALL_IN + WALL_OUT) / 2.0;
    /** 丸い塔(城壁の上。角度は度、v は南が正)。 */
    private static final double[] ROUND_ANGLES = {45, 135, 215, 250, 290, 325};
    private static final double ROUND_R = 4.5;
    /** 門の両脇の四角い塔の中心。 */
    private static final int[][] GATE_TOWERS = gateTowers();
    private static final int GATE_TOWER_HALF = 2;

    /** 建物(施設・家並み)。塔の表の後に作る。 */
    public static final List<Building> BUILDINGS = buildings();

    private static int[][] gateTowers() {
        int wu = (int) Math.round(Math.sqrt(MID * MID - (HW_V - OV) * (HW_V - OV)));
        int sv = OV + (int) Math.round(Math.sqrt(MID * MID - 49));
        return new int[][] {{-wu, HW_V - 7}, {-wu, HW_V + 7}, {wu, HW_V - 7}, {wu, HW_V + 7}, {-7, sv}, {7, sv}};
    }

    private static int[] roundTower(int i) {
        double a = Math.toRadians(ROUND_ANGLES[i]);
        return new int[] {(int) Math.round(Math.cos(a) * MID), OV + (int) Math.round(Math.sin(a) * MID)};
    }

    /** 塔(城壁の丸い塔・門の塔)の近く(建物を置かない)か。 */
    static boolean nearTower(int u, int v) {
        for (int i = 0; i < ROUND_ANGLES.length; i++) {
            int[] c = roundTower(i);
            double du = u - c[0], dv = v - c[1];
            if (du * du + dv * dv < (ROUND_R + 3) * (ROUND_R + 3)) return true;
        }
        for (int[] c : GATE_TOWERS) if (Math.abs(u - c[0]) <= GATE_TOWER_HALF + 2 && Math.abs(v - c[1]) <= GATE_TOWER_HALF + 2) return true;
        return false;
    }

    // ---- 配置

    private static Building rect(String id, Kind kind, Style style, int level, int u0, int v0, int u1, int v1, int h, int door, int salt) {
        return new Building(id, kind, style, level, u0, v0, u1, v1, h, door, u1 - u0 >= v1 - v0, Noise.hash(salt, 0, SEED));
    }

    private static List<Building> buildings() {
        List<Building> b = new ArrayList<>();
        // 1 段目: 広場の西 = ギルド(塔つき)、東 = 武器・防具の店、街道の南 = 雑貨屋、広場の南 = 取引所(大通りが中を通る)、
        // 西門の内 = 鍛冶屋、東門の内 = 宿と貸し馬屋
        b.add(rect("guild", Kind.FACILITY, Style.VILLA, 0, -48, -21, -28, -3, GUILD_H, 1, 1));
        b.add(rect("weapon", Kind.FACILITY, Style.TOWNHOUSE, 0, 28, -21, 38, -12, 9, 3, 2));
        b.add(rect("armor", Kind.FACILITY, Style.TOWNHOUSE, 0, 28, -9, 38, -1, 9, 3, 3));
        b.add(rect("general", Kind.FACILITY, Style.TOWNHOUSE, 0, 28, 12, 38, 22, 10, 3, 4));
        b.add(rect("market", Kind.FACILITY, Style.LOG, 0, -15, 18, 15, 30, 6, 0, 5));
        b.add(rect("smith", Kind.FACILITY, Style.STONE, 0, -78, 12, -63, 25, 7, 0, 6));
        b.add(rect("inn", Kind.FACILITY, Style.TOWNHOUSE, 0, 54, -18, 70, -3, INN_TOP, 2, 7));
        b.add(rect("stable", Kind.FACILITY, Style.LOG, 0, 56, 12, 78, 20, 6, 0, 8));
        // 2 段目: 鑑定士(丸い塔)・銀行・不動産屋(遊歩道に面する)
        b.add(rect("appraiser", Kind.FACILITY, Style.VILLA, 1, -22, -43, -12, -33, 13, 2, 9));
        b.add(rect("bank", Kind.FACILITY, Style.VILLA, 1, 8, -43, 22, -32, 9, 2, 10));
        b.add(rect("estate", Kind.FACILITY, Style.VILLA, 1, 28, -43, 38, -33, 9, 2, 11));
        // 3 段目: 教会(正面と鐘楼は東の大通りの側)と墓地、兵舎
        b.add(rect("church", Kind.FACILITY, Style.STONE, 2, -42, -64, -14, -53, CHURCH_H, 1, 12));
        b.add(rect("cemetery", Kind.FACILITY, Style.STONE, 2, -66, -62, -46, -53, 1, 1, 13));
        b.add(rect("barracks", Kind.FACILITY, Style.STONE, 2, 10, -64, 42, -53, 8, 3, 14));
        // 4 段目: 鍵守りの城(本丸。鐘楼と鍵の紋)
        b.add(rect("citadel", Kind.FACILITY, Style.STONE, 3, -KEEP_U, KEEP_N, KEEP_U, KEEP_S, KEEP_H, 2, 15));
        // 売り家(不動産屋の物件。段ごと・地区ごとに 1 軒)
        b.add(rect("house_lower_w", Kind.FACILITY, Style.TOWNHOUSE, 0, -40, 52, -29, 62, 13, 0, 16));
        b.add(rect("house_lower_e", Kind.FACILITY, Style.TOWNHOUSE, 0, 50, 52, 60, 62, 13, 0, 17));
        b.add(rect("house_mid", Kind.FACILITY, Style.VILLA, 1, -46, -43, -34, -32, 11, 2, 18));
        b.add(rect("house_upper", Kind.FACILITY, Style.STONE, 2, 46, -62, 58, -53, 10, 2, 19));
        int[] n = {0};
        // 1 段目: 街道の両側、大通りの両側、南の小路の両側、縦の小路の両側
        row(b, n, false, -86, 86, HW_V - HW - 2, -1, 2, 0);
        row(b, n, false, -86, 86, HW_V + HW + 2, 1, 0, 0);
        row(b, n, true, 32, 84, -MAIN - 2, -1, 1, 0);
        row(b, n, true, 32, 84, MAIN + 2, 1, 3, 0);
        row(b, n, false, -84, 84, LANE_V - LANE_HALF - 2, -1, 2, 0);
        row(b, n, false, -84, 84, LANE_V + LANE_HALF + 2, 1, 0, 0);
        for (int s = -1; s <= 1; s += 2) {
            row(b, n, true, 10, 84, s * LANE_U - LANE_HALF - 2, -1, 1, 0);
            row(b, n, true, 10, 84, s * LANE_U + LANE_HALF + 2, 1, 3, 0);
        }
        // 2・3 段目: 遊歩道の北に、南向きの家並み
        for (int k = 1; k <= 2; k++) row(b, n, false, -86, 86, Integer.MIN_VALUE + k, -1, 2, k);
        return List.copyOf(b);
    }

    /**
     * 通りに面した家並み: alongV = 通りが v に沿う(家は u の側へ奥行き)。s0〜s1 を前から詰める。a = 通りの側の縁、sign = 奥へ向かう向き、door = 扉の向き。
     * a が Integer.MIN_VALUE + k の時は、段 k の遊歩道の北の縁(列ごとに反りに合わせる)。間口 5〜8、奥行き 6〜9、隣と 1 空ける。
     */
    private static void row(List<Building> out, int[] n, boolean alongV, int s0, int s1, int a0, int sign, int door, int level) {
        for (int p = s0; p <= s1; ) {
            int a = a0;
            if (a0 < Integer.MIN_VALUE + 10) a = edge(a0 - Integer.MIN_VALUE, p) - 6;
            int hh = Noise.hash(p * 7 + a0 % 1000, alongV ? 11 : 13 + level, SEED + 2);
            int roll = Math.floorMod(hh >> 6, 10);
            Style st = level == 0 ? Style.TOWNHOUSE : level == 1 ? Style.VILLA : Style.STONE;
            int h = st == Style.TOWNHOUSE ? (roll < 4 ? 13 : 10) : Math.floorMod(hh >> 10, 3) == 0 ? 7 : 10;
            Building placed = null;
            for (int dep = 9; dep >= 6 && placed == null; dep--) {
                for (int k = 0; k < 4 && placed == null; k++) {
                    int width = 5 + Math.floorMod(hh + k, 4);
                    int q0 = sign > 0 ? a : a - dep + 1, q1 = sign > 0 ? a + dep - 1 : a;
                    int lv = level;
                    Building c = alongV
                            ? new Building("row_" + n[0], Kind.HOUSE, st, lv, q0, p, q1, p + width - 1, h, door, false, Noise.hash(p, a, SEED + 3))
                            : new Building("row_" + n[0], Kind.HOUSE, st, lv, p, q0, p + width - 1, q1, h, door, true, Noise.hash(p, a, SEED + 3));
                    if (fits(c, out)) placed = c;
                }
            }
            if (placed != null) {
                out.add(placed);
                n[0]++;
                p += (alongV ? placed.d() : placed.w()) + 1;
            } else p++;
        }
    }

    /** 置けるか: 周り 1 マスまで同じ段・城壁の内(塔から離す)・通りや石段や放牧場に掛からない。施設から 2(軒を足す)、家から 1 空ける。 */
    private static boolean fits(Building c, List<Building> placed) {
        int e = c.eave();
        for (int u = c.u0() - 1; u <= c.u1() + 1; u++) {
            for (int v = c.v0() - 1; v <= c.v1() + 1; v++) {
                if (ring(u, v) > WALL_IN - 2 - e || nearTower(u, v)) return false;
                if (level(u, v) != c.level() || retaining(u, v) || street(u, v) || paddock(u, v)) return false;
            }
        }
        for (Building p : placed) {
            int gp = p.kind() == Kind.HOUSE ? e + p.eave() - 1 : e + p.eave() + 1;
            if (c.u0() - gp <= p.u1() && c.u1() + gp >= p.u0() && c.v0() - gp <= p.v1() && c.v1() + gp >= p.v0()) return false;
        }
        return true;
    }

    static boolean paddock(int u, int v) {
        return u >= PADDOCK[0] && u <= PADDOCK[2] && v >= PADDOCK[1] && v <= PADDOCK[3];
    }

    @Nullable
    public static Building building(String id) {
        for (Building b : BUILDINGS) if (b.id().equals(id)) return b;
        return null;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), SNOW = of(Blocks.SNOW_BLOCK), PACKED_ICE = of(Blocks.PACKED_ICE), BLUE_ICE = of(Blocks.BLUE_ICE),
            STONE = of(Blocks.STONE), COBBLE = of(Blocks.COBBLESTONE), ANDESITE = of(Blocks.ANDESITE), P_ANDESITE = of(Blocks.POLISHED_ANDESITE),
            BRICKS = of(Blocks.STONE_BRICKS), CRACKED = of(Blocks.CRACKED_STONE_BRICKS), CHISELED = of(Blocks.CHISELED_STONE_BRICKS), WALL = of(Blocks.STONE_BRICK_WALL),
            COBBLE_WALL = of(Blocks.COBBLESTONE_WALL), SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            DEEP_BRICKS = of(Blocks.DEEPSLATE_BRICKS), DEEP_TILES = of(Blocks.DEEPSLATE_TILES), P_DEEP = of(Blocks.POLISHED_DEEPSLATE), C_DEEP = of(Blocks.COBBLED_DEEPSLATE),
            TUFF_BRICKS = of(Blocks.TUFF_BRICKS), GRAVEL = of(Blocks.GRAVEL), COARSE = of(Blocks.COARSE_DIRT), DIRT = of(Blocks.DIRT),
            SPRUCE = of(Blocks.SPRUCE_PLANKS), DARK = of(Blocks.DARK_OAK_PLANKS), SPRUCE_LOG = of(Blocks.SPRUCE_LOG), DARK_LOG = of(Blocks.DARK_OAK_LOG),
            STRIPPED_SPRUCE = of(Blocks.STRIPPED_SPRUCE_LOG), STRIPPED_DARK = of(Blocks.STRIPPED_DARK_OAK_LOG), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE),
            SPRUCE_SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            SPRUCE_SLAB_TOP = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
            SPRUCE_LEAVES = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            GLASS = of(Blocks.GLASS), PANE = of(Blocks.GLASS_PANE), ICICLE = of(Blocks.LIGHT_BLUE_STAINED_GLASS_PANE), ICICLE_W = of(Blocks.WHITE_STAINED_GLASS_PANE),
            BLUE_GLASS = of(Blocks.LIGHT_BLUE_STAINED_GLASS), WHITE_GLASS = of(Blocks.WHITE_STAINED_GLASS),
            LANTERN = of(Blocks.LANTERN), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), CHAIN = of(Blocks.CHAIN),
            IRON_BARS = of(Blocks.IRON_BARS), IRON = of(Blocks.IRON_BLOCK), GOLD = of(Blocks.GOLD_BLOCK), AMETHYST = of(Blocks.AMETHYST_CLUSTER),
            AMETHYST_BLOCK = of(Blocks.AMETHYST_BLOCK), LAVA_CAULDRON = of(Blocks.LAVA_CAULDRON),
            WATER_CAULDRON = Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), ANVIL = of(Blocks.ANVIL),
            BARREL = Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP),
            GRINDSTONE = Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.FLOOR), SMITHING = of(Blocks.SMITHING_TABLE),
            HAY = of(Blocks.HAY_BLOCK), BLUE_WOOL = of(Blocks.BLUE_WOOL), WHITE_WOOL = of(Blocks.WHITE_WOOL), LIME_WOOL = of(Blocks.LIME_WOOL),
            LIGHT_BLUE_WOOL = of(Blocks.LIGHT_BLUE_WOOL), PUMPKIN = of(Blocks.CARVED_PUMPKIN), BOOKSHELF = of(Blocks.BOOKSHELF), ROD = of(Blocks.LIGHTNING_ROD),
            QUARTZ_PILLAR = of(Blocks.QUARTZ_PILLAR), COMPOSTER = of(Blocks.COMPOSTER), MOSSY_WALL = of(Blocks.MOSSY_COBBLESTONE_WALL), LODESTONE = of(Blocks.LODESTONE),
            CALCITE = of(Blocks.CALCITE),
            RED_BRICKS = of(Blocks.BRICKS), WHITE_T = of(Blocks.WHITE_TERRACOTTA), YELLOW_T = of(Blocks.YELLOW_TERRACOTTA), ORANGE_T = of(Blocks.ORANGE_TERRACOTTA),
            CYAN_T = of(Blocks.CYAN_TERRACOTTA), LIGHT_BLUE_T = of(Blocks.LIGHT_BLUE_TERRACOTTA), TERRACOTTA = of(Blocks.TERRACOTTA), PINK_T = of(Blocks.PINK_TERRACOTTA),
            LIGHT_GRAY_T = of(Blocks.LIGHT_GRAY_TERRACOTTA), GREEN_T = of(Blocks.GREEN_TERRACOTTA), RED_T = of(Blocks.RED_TERRACOTTA), BLUE_T = of(Blocks.BLUE_TERRACOTTA),
            SMOOTH_QUARTZ = of(Blocks.SMOOTH_QUARTZ), QUARTZ_BRICKS = of(Blocks.QUARTZ_BRICKS), CHISELED_QUARTZ = of(Blocks.CHISELED_QUARTZ_BLOCK),
            P_DIORITE = of(Blocks.POLISHED_DIORITE), SMOOTH_SANDSTONE = of(Blocks.SMOOTH_SANDSTONE), SMOOTH_STONE = of(Blocks.SMOOTH_STONE),
            BLACKSTONE_BRICKS = of(Blocks.POLISHED_BLACKSTONE_BRICKS), P_BLACKSTONE = of(Blocks.POLISHED_BLACKSTONE), BLACKSTONE_WALL = of(Blocks.POLISHED_BLACKSTONE_WALL),
            CHISELED_BLACKSTONE = of(Blocks.CHISELED_POLISHED_BLACKSTONE), DIORITE_WALL = of(Blocks.DIORITE_WALL), FLOWER_POT = of(Blocks.FLOWER_POT),
            BLACKSTONE_SLAB_TOP = Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
            QUARTZ_SLAB_TOP = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
            RED_WOOL = of(Blocks.RED_WOOL), GREEN_WOOL = of(Blocks.GREEN_WOOL);

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.STONE, Blocks.COBBLESTONE, Blocks.ANDESITE,
            Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.COBBLESTONE_WALL,
            Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE,
            Blocks.TUFF_BRICKS, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.DIRT, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.SPRUCE_LOG, Blocks.DARK_OAK_LOG,
            Blocks.STRIPPED_SPRUCE_LOG, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_LEAVES, Blocks.GLASS, Blocks.GLASS_PANE,
            Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, Blocks.WHITE_STAINED_GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.WHITE_STAINED_GLASS, Blocks.LANTERN,
            Blocks.CHAIN, Blocks.IRON_BARS, Blocks.IRON_BLOCK, Blocks.GOLD_BLOCK, Blocks.AMETHYST_CLUSTER, Blocks.AMETHYST_BLOCK, Blocks.LAVA_CAULDRON,
            Blocks.WATER_CAULDRON, Blocks.ANVIL, Blocks.GRINDSTONE, Blocks.SMITHING_TABLE, Blocks.HAY_BLOCK, Blocks.BLUE_WOOL, Blocks.WHITE_WOOL, Blocks.LIME_WOOL,
            Blocks.LIGHT_BLUE_WOOL, Blocks.CARVED_PUMPKIN, Blocks.BOOKSHELF, Blocks.LIGHTNING_ROD, Blocks.QUARTZ_PILLAR, Blocks.COMPOSTER, Blocks.BARREL, Blocks.MOSSY_COBBLESTONE_WALL,
            Blocks.LODESTONE, Blocks.CALCITE, Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.SPRUCE_STAIRS,
            Blocks.DARK_OAK_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR, Blocks.SPRUCE_FENCE_GATE, Blocks.LADDER,
            Blocks.COBBLESTONE_STAIRS, Blocks.QUARTZ_BLOCK, Blocks.BRICKS, Blocks.WHITE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.ORANGE_TERRACOTTA,
            Blocks.CYAN_TERRACOTTA, Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.GREEN_TERRACOTTA,
            Blocks.RED_TERRACOTTA, Blocks.BLUE_TERRACOTTA, Blocks.SMOOTH_QUARTZ, Blocks.QUARTZ_BRICKS, Blocks.CHISELED_QUARTZ_BLOCK, Blocks.POLISHED_DIORITE,
            Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_STONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_WALL,
            Blocks.CHISELED_POLISHED_BLACKSTONE, Blocks.DIORITE_WALL, Blocks.FLOWER_POT, Blocks.POLISHED_BLACKSTONE_SLAB, Blocks.SMOOTH_QUARTZ_SLAB, Blocks.RED_WOOL,
            Blocks.GREEN_WOOL, Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.POLISHED_DIORITE_STAIRS);

    private static BlockState stair(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    private static BlockState stairTop(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.TOP);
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

    /** 石垣と城壁の石(野面積みのまだら)。 */
    private static BlockState wallStone(int u, int v, int y) {
        double q = Noise.rand01(u * 13 + y * 7, v * 5 - y, SEED + 9);
        return q < 0.3 ? STONE : q < 0.48 ? ANDESITE : q < 0.68 ? COBBLE : q < 0.86 ? BRICKS : q < 0.94 ? CRACKED : C_DEEP;
    }

    // ---- 家ごとの材

    /**
     * 家ごとの材: 石、木の壁、柱、屋根(階段と本体)、扉、煙突、煙突の有無、
     * 壁の色(町家の煉瓦・色の素焼き、館の白)、蛇腹と窓枠の色、店先の色、蛇腹の階段、ドームの有無、露台の有無、日よけの布。
     */
    private record Mat(BlockState stone, BlockState wood, BlockState frame, Block roofStair, BlockState roofBody, Block door, BlockState chimney, boolean chimneyOn,
            BlockState body, BlockState accent, BlockState shop, Block cornice, boolean dome, boolean balcony, BlockState awning) {}

    private static int pick(Building b, int salt, int n) {
        return Math.floorMod(Noise.hash(b.variant(), salt, SEED + 20), n);
    }

    private static final java.util.Map<String, Mat> MATS = new java.util.concurrent.ConcurrentHashMap<>();

    private static Mat m(Building b) {
        return MATS.computeIfAbsent(b.id(), k -> {
            BlockState stone = new BlockState[] {COBBLE, BRICKS, ANDESITE, TUFF_BRICKS, C_DEEP, STONE}[pick(b, 1, 6)];
            BlockState wood = new BlockState[] {SPRUCE, DARK, STRIPPED_SPRUCE, SPRUCE}[pick(b, 2, 4)];
            BlockState frame = new BlockState[] {DARK_LOG, SPRUCE_LOG, STRIPPED_DARK}[pick(b, 3, 3)];
            int r = pick(b, 4, 4);
            Block roofStair = new Block[] {Blocks.DEEPSLATE_TILE_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.DEEPSLATE_BRICK_STAIRS}[r];
            BlockState roofBody = new BlockState[] {DEEP_TILES, SPRUCE, DARK, DEEP_BRICKS}[r];
            Block door = pick(b, 5, 2) == 0 ? Blocks.SPRUCE_DOOR : Blocks.DARK_OAK_DOOR;
            BlockState chimney = new BlockState[] {COBBLE, BRICKS, C_DEEP}[pick(b, 6, 3)];
            if (b.style() == Style.STONE && b.kind() == Kind.FACILITY) {
                stone = b.id().equals("smith") ? BRICKS : DEEP_BRICKS;
                roofStair = Blocks.DEEPSLATE_TILE_STAIRS;
                roofBody = DEEP_TILES;
            }
            BlockState body = stone, accent = CALCITE, shop = DARK;
            Block cornice = Blocks.SMOOTH_QUARTZ_STAIRS;
            switch (b.style()) {
                case TOWNHOUSE -> {
                    body = new BlockState[] {RED_BRICKS, WHITE_T, YELLOW_T, ORANGE_T, CYAN_T, LIGHT_BLUE_T, TERRACOTTA, RED_BRICKS, PINK_T, CALCITE, LIGHT_GRAY_T}[pick(b, 8, 11)];
                    int ac = pick(b, 9, 3);
                    accent = new BlockState[] {CALCITE, SMOOTH_SANDSTONE, P_DIORITE}[ac];
                    cornice = new Block[] {Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.POLISHED_DIORITE_STAIRS}[ac];
                    shop = new BlockState[] {DARK, GREEN_T, RED_T, BLUE_T, P_DEEP, SPRUCE}[pick(b, 10, 6)];
                    int rr = pick(b, 11, 3);
                    roofStair = new Block[] {Blocks.DEEPSLATE_TILE_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICK_STAIRS}[rr];
                    roofBody = new BlockState[] {DEEP_TILES, BLACKSTONE_BRICKS, DEEP_BRICKS}[rr];
                    chimney = pick(b, 12, 2) == 0 ? RED_BRICKS : BRICKS;
                }
                case VILLA -> {
                    body = new BlockState[] {CALCITE, SMOOTH_QUARTZ, QUARTZ_BRICKS, P_DIORITE}[pick(b, 8, 4)];
                    accent = SMOOTH_QUARTZ;
                }
                case STONE -> {
                    if (b.kind() == Kind.HOUSE) body = stone = new BlockState[] {DEEP_BRICKS, TUFF_BRICKS, C_DEEP, BLACKSTONE_BRICKS, DEEP_BRICKS}[pick(b, 8, 5)];
                    roofStair = Blocks.DEEPSLATE_TILE_STAIRS;
                    roofBody = DEEP_TILES;
                }
                default -> { }
            }
            boolean dome = b.style() == Style.VILLA && (b.id().equals("guild") || b.id().equals("bank") || b.id().equals("house_mid")
                    || b.kind() == Kind.HOUSE && pick(b, 13, 3) == 0);
            BlockState awning = new BlockState[] {RED_WOOL, GREEN_WOOL, BLUE_WOOL, WHITE_WOOL}[pick(b, 14, 4)];
            return new Mat(stone, wood, frame, roofStair, roofBody, door, chimney, pick(b, 7, 3) != 0, body, accent, shop, cornice, dome, pick(b, 15, 3) == 0, awning);
        });
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ;
        int t = top(u, v) - WorldShape.MIN_Y;
        int lo = Math.min(t, G - WorldShape.MIN_Y) - 6;
        for (int i = Math.max(1, lo); i < Math.min(col.length, t + 70); i++) col[i] = AIR;
        boolean wall = retaining(u, v);
        for (int i = Math.max(1, lo); i < t; i++) col[i] = wall && i > t - STEP - 1 ? wallStone(u, v, i) : i < t - 3 ? STONE : DIRT;
        double r = ring(u, v);
        double q = Noise.rand01(x, z, SEED + 3);
        // 地面
        col[t] = ground(x, z, u, v, q, wall);
        if (stairStep(u, v)) {
            col[t] = u == 0 && Math.abs(u) <= MAIN ? PACKED_ICE : stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH);
            col[t - 1] = BRICKS;
        }
        if (towers(u, v, col, t)) return;
        if (r >= WALL_OUT) {
            outside(x, z, u, v, col, t);
            return;
        }
        if (r >= WALL_IN) {
            cityWall(x, z, u, v, col, t);
            return;
        }
        // 石垣の上の手すり(石段の脇と段の縁)
        if (wall && !stairStep(u, v)) col[t + 1] = WALL;
        boolean inside = false;
        for (Building b : BUILDINGS) {
            if (!b.roofCell(u, v)) continue;
            building(b, u, v, col);
            if (b.foot(u, v)) {
                inside = true;
                furnishing(b, u, v, col);
            }
        }
        if (paddock(u, v)) {
            paddock(u, v, col, t);
            inside = true;
        }
        fountain(u, v, col, t);
        lamps(u, v, col, t);
        if (!inside) {
            trees(u, v, col, t);
            Detail.PROPS.draw(u, v, col, t);
        }
        gatehouse(u, v, col);
    }

    /** 地面の一番上のブロック。 */
    private static BlockState ground(int x, int z, int u, int v, double q, boolean wall) {
        if (wall) return q < 0.5 ? BRICKS : SNOW;
        if (Math.abs(u) <= MAIN && mainStreet(u, v) && !plaza(u, v)) {
            if (u == 0 && !(v > 17 && v < 31)) return v > SQ_S || v < SQ_N - 4 ? PACKED_ICE : BLUE_ICE;
            if (Math.abs(u) == 1) return P_ANDESITE;
            return pave(x, z, q);
        }
        if (plaza(u, v)) {
            // 市松の敷石: 4 マスごとの石の目地、目地の中は白と灰を交互に
            if (Math.abs(u) == SQ_U || v == SQ_N || v == SQ_S) return BRICKS;
            if (Math.floorMod(u, 4) == 0 || Math.floorMod(v, 4) == 0) return SMOOTH_STONE;
            if (q < 0.05) return SNOW;
            return Math.floorMod(Math.floorDiv(u, 4) + Math.floorDiv(v, 4), 2) == 0 ? P_DIORITE : P_ANDESITE;
        }
        if (highway(u, v) || lane(u, v) || forecourt(u, v)) return pave(x, z, q);
        if (promenade(u, v)) return q < 0.6 ? BRICKS : q < 0.85 ? P_ANDESITE : SNOW;
        if (level(u, v) == 3) return q < 0.5 ? SNOW : q < 0.8 ? GRAVEL : C_DEEP;
        return q < 0.66 ? SNOW : q < 0.78 ? GRAVEL : q < 0.88 ? COARSE : q < 0.95 ? STONE : PACKED_ICE;
    }

    private static BlockState pave(int x, int z, double q) {
        double p = Noise.rand01(x * 3, z * 5, SEED + 4);
        if (p < 0.05) return PACKED_ICE;
        return p < 0.35 ? COBBLE : p < 0.6 ? BRICKS : p < 0.8 ? ANDESITE : p < 0.92 ? P_ANDESITE : GRAVEL;
    }

    /** 城壁の外の帯(道・雪)。 */
    private static void outside(int x, int z, int u, int v, BlockState[] col, int t) {
        double q = Noise.rand01(x, z, SEED + 5);
        boolean road = Math.abs(v - HW_V) <= HW || (Math.abs(u) <= MAIN && v > 0);
        col[t] = road ? pave(x, z, q) : q < 0.7 ? SNOW : q < 0.85 ? GRAVEL : STONE;
    }

    // ---- 城壁

    /** 城壁: 下は丸石と深層岩、上は石レンガ。上に一つおきの狭間。門は高さ GATE_H の口で、上はつながる(吊り灯)。 */
    private static void cityWall(int x, int z, int u, int v, BlockState[] col, int t) {
        int gt = gate(u, v);
        if (gt != 0) col[t] = pave(x, z, 0.5);
        for (int y = 1; y <= WALL_H; y++) {
            if (gt != 0 && y <= GATE_H) continue;
            col[t + y] = y <= 2 ? (Noise.rand01(u * 3 + y, v, SEED + 6) < 0.5 ? COBBLE : C_DEEP) : wallStone(u, v, y);
        }
        if (gt != 0) {
            boolean mid = gt == 3 ? u == 0 : v == HW_V;
            if (mid) col[t + GATE_H] = HANGING;
            col[t + GATE_H + 1] = CHISELED;
        }
        double ang = Math.atan2(v - OV, u);
        if (Math.floorMod((int) Math.round(ang * 48), 2) == 0) col[t + WALL_H + 1] = wallStone(u, v, WALL_H + 1);
        else if (Noise.rand01(u, v, SEED + 7) < 0.6) col[t + WALL_H + 1] = SNOW;
    }

    /** 丸い塔(円錐の雪の屋根)と、門の両脇の四角い塔。描いたら true。 */
    private static boolean towers(int u, int v, BlockState[] col, int t) {
        for (int[] c : GATE_TOWERS) {
            int du = u - c[0], dv = v - c[1];
            if (Math.abs(du) > GATE_TOWER_HALF || Math.abs(dv) > GATE_TOWER_HALF) continue;
            int base = top(c[0], c[1]) - WorldShape.MIN_Y, h = WALL_H + 4;
            boolean rim = Math.abs(du) == GATE_TOWER_HALF || Math.abs(dv) == GATE_TOWER_HALF;
            for (int i = t + 1; i <= base + h; i++) {
                int y = i - base;
                col[i] = y == h - 3 && rim && (du == 0 || dv == 0) ? DEEP_TILES : wallStone(u, v, y);
            }
            if (rim && Math.floorMod(du + dv, 2) == 0) col[base + h + 1] = wallStone(u, v, h + 1);
            else if (rim) col[base + h + 1] = SNOW;
            if (du == 0 && dv == 0) col[base + h + 1] = LANTERN;
            return true;
        }
        for (int k = 0; k < ROUND_ANGLES.length; k++) {
            int[] c = roundTower(k);
            double du = u - c[0], dv = v - c[1], d = Math.sqrt(du * du + dv * dv);
            if (d >= ROUND_R + 1) continue;
            int base = top(c[0], c[1]) - WorldShape.MIN_Y, body = WALL_H + 5;
            if (d < ROUND_R) {
                for (int i = t + 1; i <= base + body; i++) {
                    int y = i - base;
                    boolean slit = (y == 5 || y == 10) && d >= ROUND_R - 1 && (Math.abs(du) < 0.6 || Math.abs(dv) < 0.6);
                    col[i] = slit ? IRON_BARS : wallStone(u, v, y);
                }
            }
            // 円錐の屋根(軒は 1 張り出す。急)
            for (int s = 0; s <= 7; s++) {
                double rk = ROUND_R + 1 - s * 0.75;
                if (d < rk && (d >= rk - 0.75 || s == 7)) {
                    int i = base + body + 1 + s;
                    col[i] = Noise.rand01(u * 7 + s, v, SEED + 8) < 0.65 ? SNOW : DEEP_TILES;
                    if (s == 7 && d < 0.8) col[i + 1] = ROD;
                }
            }
            if (d >= ROUND_R && d < ROUND_R + 1 && Math.floorMod((int) Math.round(Math.atan2(dv, du) * 4), 2) == 0) col[base + body] = ICICLE;
            return true;
        }
        return false;
    }

    // ---- 広場の凍った泉と灯り

    /** 凍った泉(広場の北。石の縁、氷の水面、真ん中に青い氷の柱)。 */
    private static void fountain(int u, int v, BlockState[] col, int t) {
        double d = Math.sqrt(u * u + (v - FOUNTAIN_V) * (double) (v - FOUNTAIN_V));
        if (d >= 4.3) return;
        if (d < 0.8) {
            col[t] = BLUE_ICE;
            for (int y = 1; y <= 4; y++) col[t + y] = y == 4 ? PACKED_ICE : BLUE_ICE;
            col[t + 5] = LANTERN;
        } else if (d < 1.8 && Math.abs(u) + Math.abs(v - FOUNTAIN_V) == 1) {
            col[t] = PACKED_ICE;
            col[t + 1] = PACKED_ICE;
            col[t + 2] = PACKED_ICE;
        } else if (d < 3.3) {
            col[t] = PACKED_ICE;
        } else {
            col[t] = BRICKS;
            col[t + 1] = SLAB;
        }
    }

    /** 街灯: 広場の四隅、大通りと街道の脇、遊歩道の手すりの柱。 */
    private static boolean lampAt(int u, int v) {
        return (Math.abs(u) == SQ_U - 1 && (v == SQ_N + 1 || v == SQ_S - 1))
                || (Math.abs(u) == MAIN + 1 && level(u, v) == 0 && v > SQ_S + 2 && Math.floorMod(v, 10) == 0)
                || (Math.abs(v - HW_V) == HW + 1 && Math.abs(u) > SQ_U + 2 && Math.floorMod(u, 12) == 0)
                || (promenade(u, v) && level(u, v) > 0 && edge(level(u, v), u) - v == 1 && Math.floorMod(u, 10) == 5);
    }

    /** 街灯: 黒い石の台と柱、彫った頭の上に灯り、左右の腕(半ブロック)から吊り灯。 */
    private static void lamps(int u, int v, BlockState[] col, int t) {
        if (lampAt(u, v)) {
            if (!col[t + 1].isAir() && !col[t + 1].is(Blocks.STONE_BRICK_WALL)) return;
            col[t + 1] = P_BLACKSTONE;
            col[t + 2] = BLACKSTONE_WALL;
            col[t + 3] = BLACKSTONE_WALL;
            col[t + 4] = BLACKSTONE_WALL;
            col[t + 5] = CHISELED_BLACKSTONE;
            col[t + 6] = LANTERN;
            return;
        }
        boolean arm = lampAt(u - 1, v) && top(u - 1, v) == top(u, v) || lampAt(u + 1, v) && top(u + 1, v) == top(u, v);
        if (arm && col[t + 4].isAir() && col[t + 5].isAir()) {
            col[t + 5] = BLACKSTONE_SLAB_TOP;
            col[t + 4] = HANGING;
        }
    }

    // ---- 門楼(城の前、大通りの石段の上)

    /**
     * 門楼: 白い四角い塔 2 本(黒い四角錐の尖塔と金の先)と、その間に大通りを跨ぐアーチの渡り廊下(下は弧、上は手すりの歩廊、南の面に金の鍵)。
     */
    private static void gatehouse(int u, int v, BlockState[] col) {
        int base = G + STEP * 3 - WorldShape.MIN_Y;
        if (v < GATEHOUSE_V - 3 || v > GATEHOUSE_V + 3 || Math.abs(u) > 10) return;
        int au = Math.abs(u), dv = v - GATEHOUSE_V;
        boolean tower = au >= 5 && au <= 9 && Math.abs(dv) <= 2;
        if (tower) {
            int du = au - 7;
            boolean rim = Math.abs(du) == 2 || Math.abs(dv) == 2;
            for (int y = 1; y <= 15; y++) {
                BlockState st = y <= 2 ? P_DEEP : y == 15 || y % 7 == 0 ? SMOOTH_QUARTZ
                        : (y == 9 || y == 10) && (du == 0 || dv == 0) && rim ? PANE : Math.abs(du) == 2 && Math.abs(dv) == 2 ? QUARTZ_PILLAR : CALCITE;
                col[base + y] = rim ? st : (y == 15 ? SMOOTH_QUARTZ : AIR);
            }
            int r = Math.max(Math.abs(du), Math.abs(dv));
            for (int s = 0; s <= 2; s++) if (r == 2 - s) for (int y = 16 + s * 3; y <= 18 + s * 3; y++) col[base + y] = DEEP_TILES;
            if (r == 0) {
                col[base + 25] = BLACKSTONE_WALL;
                col[base + 26] = BLACKSTONE_WALL;
                col[base + 27] = ROD;
            }
            return;
        }
        boolean outer = (au == 10 || Math.abs(dv) == 3) && au <= 10 && Math.abs(dv) <= 3;
        if (outer) {
            // 塔の蛇腹(外の 1 列)
            if (au >= 4 && Math.abs(dv) <= 3 && !(au == 10 && Math.abs(dv) == 3)) {
                Direction in = au == 10 ? (u < 0 ? Direction.EAST : Direction.WEST) : (dv < 0 ? Direction.SOUTH : Direction.NORTH);
                if (au >= 5 && col[base + 15].isAir()) col[base + 15] = stairTop(Blocks.SMOOTH_QUARTZ_STAIRS, in);
            }
            return;
        }
        if (au > 4 || Math.abs(dv) > 2) return;
        // 渡り廊下: 下は弧(真ん中ほど高い)、上は歩廊と手すり
        int under = 7 + (au <= 1 ? 2 : au <= 3 ? 1 : 0);
        for (int y = under; y <= 11; y++) col[base + y] = y == under ? stairTop(Blocks.SMOOTH_QUARTZ_STAIRS, u < 0 ? Direction.EAST : Direction.WEST) : y == 11 ? SMOOTH_QUARTZ : QUARTZ_BRICKS;
        if (au == 0) col[base + under] = CHISELED_QUARTZ;
        col[base + 12] = Math.abs(dv) == 2 ? (au % 2 == 0 ? QUARTZ_PILLAR : DIORITE_WALL) : Noise.rand01(u, v, SEED + 45) < 0.5 ? SNOW : AIR;
        if (u == 0 && v == GATEHOUSE_V) col[base + under - 1] = HANGING;
        if (v == GATEHOUSE_V + 2 && u == 0) {
            col[base + 9] = GOLD;
            col[base + 10] = GOLD;
        }
    }

    // ---- 建物

    /** 施設の (a, b)(正面が北の向き。a = 幅の向き 0〜W−1、b = 奥行き 0〜D−1)。 */
    static int facW(Building b) {
        return b.door() % 2 == 0 ? b.w() : b.d();
    }

    static int facD(Building b) {
        return b.door() % 2 == 0 ? b.d() : b.w();
    }

    static int[] canonical(Building b, int u, int v) {
        return switch (b.door()) {
            case 0 -> new int[] {u - b.u0(), v - b.v0()};
            case 1 -> new int[] {v - b.v0(), b.u1() - u};
            case 2 -> new int[] {b.u1() - u, b.v1() - v};
            default -> new int[] {b.v1() - v, u - b.u0()};
        };
    }

    static int[] world(Building b, int a, int c) {
        return switch (b.door()) {
            case 0 -> new int[] {b.u0() + a, b.v0() + c};
            case 1 -> new int[] {b.u1() - c, b.v0() + a};
            case 2 -> new int[] {b.u1() - a, b.v1() - c};
            default -> new int[] {b.u0() + c, b.v1() - a};
        };
    }

    private static Rotation rotation(int door) {
        return switch (door) {
            case 0 -> Rotation.NONE;
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            default -> Rotation.COUNTERCLOCKWISE_90;
        };
    }

    /** 書き込み先(正面が北の向きのブロックを、扉の向きへ回して置く)。y は地面からの高さ。 */
    @FunctionalInterface
    private interface Put {
        void put(int y, BlockState s);
    }

    private static void building(Building b, int u, int v, BlockState[] col) {
        int g = b.ground() - WorldShape.MIN_Y;
        Rotation rot = rotation(b.door());
        boolean doorCell = doorAt(b, u, v);
        Put p = (y, s) -> {
            int i = g + y;
            // 扉の 2 段は飾り(窓など)で上書きしない(扉の上半分が窓になって通れなかった)
            if (doorCell && y >= 1 && y <= 2) return;
            if (i >= 1 && i < col.length) col[i] = s.rotate(rot);
        };
        int[] ab = canonical(b, u, v);
        int W = facW(b), D = facD(b), a = ab[0], c = ab[1];
        switch (b.id()) {
            case "citadel" -> citadel(b, u, v, col, g);
            case "appraiser" -> appraiser(W, D, a, c, p);
            case "cemetery" -> cemetery(W, D, a, c, p);
            case "market" -> market(b, W, D, a, c, p, u, v, col, g);
            default -> {
                shell(b, u, v, col, g);
                features(b, W, D, a, c, p, u, v, col, g);
            }
        }
    }

    /** 家と施設の外形: 壁(型ごと)、床、急な切妻の屋根(雪と氷柱)、煙突、扉と灯り。 */
    private static void shell(Building b, int u, int v, BlockState[] col, int g) {
        boolean foot = b.foot(u, v);
        boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        Mat t = m(b);
        if (foot) {
            for (int i = g + 1; i <= g + b.h(); i++) col[i] = AIR;
            col[g] = edge ? t.stone() : SPRUCE;
            if (edge) wall(b, u, v, corner, col, g);
            // 上の階の床(作り直し 2026-11-19: 家と店は壁の高さに合わせて 2〜3 階)
            if (!edge) for (int f : floors(b)) if (f > 0) col[g + f] = SPRUCE;
        }
        if (b.style() == Style.VILLA) villaRoof(b, u, v, foot, col, g);
        else roof(b, u, v, foot, col, g);
        facade(b, u, v, col, g);
        // 煙突(奥の角の 1 つ内側)。町家は煙突の先に素焼きの鉢
        if (t.chimneyOn() && b.kind() == Kind.HOUSE && b.style() != Style.VILLA && u == b.u0() + 1 && v == b.v0() + 1) {
            int span = b.ridgeU() ? b.d() : b.w();
            int top = Math.min(col.length - 3, g + b.h() + Math.min(span, 9) + 3);
            for (int i = g + 1; i <= top; i++) col[i] = t.chimney();
            col[top + 1] = b.style() == Style.TOWNHOUSE ? FLOWER_POT : COBBLE_WALL;
        }
        // 扉の横の灯り
        int[] s = b.doorstep();
        int lu = s[0] + (b.door() % 2 == 0 ? 2 : 0) + (b.door() == 1 ? -1 : b.door() == 3 ? 1 : 0);
        int lv = s[1] + (b.door() % 2 == 1 ? 2 : 0) + (b.door() == 2 ? -1 : b.door() == 0 ? 1 : 0);
        if (u == lu && v == lv && col[g + 1].isAir()) col[g + 1] = LANTERN;
    }

    private static boolean doorAt(Building b, int u, int v) {
        int[] c = b.doorCell();
        return u == c[0] && v == c[1];
    }

    /**
     * 壁: CHALET = 1〜3 段は石、上は黒い木と柱(4 段目に梁)、STONE = 全部石(角は磨いた石)、LOG = 1 段目は石、上は横に寝かせた丸太。
     * 窓は 1 階が 4 つおき、上の階は 3 つおき。
     */
    private static void wall(Building b, int u, int v, boolean corner, BlockState[] col, int g) {
        Mat t = m(b);
        Direction.Axis run = (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z;
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        boolean doorHere = doorAt(b, u, v);
        int h = b.h();
        for (int i = g + 1; i <= g + h; i++) {
            int y = i - g;
            BlockState s;
            if (doorHere && y <= 2) s = door(t.door(), facing(b.door()), y == 2);
            else if (doorHere && y == 3) s = b.style() == Style.STONE ? CHISELED : b.style() == Style.TOWNHOUSE || b.style() == Style.VILLA ? t.accent() : log(t.frame(), run);
            else if (corner) s = switch (b.style()) {
                case STONE -> y % 2 == 0 ? (b.kind() == Kind.HOUSE ? BLACKSTONE_BRICKS : P_ANDESITE) : t.stone();
                case LOG -> log(t.frame(), Math.floorMod(y, 2) == 0 ? Direction.Axis.X : Direction.Axis.Z);
                case TOWNHOUSE -> y <= 3 ? t.shop() : Math.floorMod(y, 2) == 0 ? t.accent() : t.body();
                case VILLA -> y == 1 ? P_DEEP : QUARTZ_PILLAR;
                default -> y <= 3 ? t.stone() : log(t.frame(), Direction.Axis.Y);
            };
            else switch (b.style()) {
                case TOWNHOUSE -> s = townWall(t, along, y, h, front(b, u, v));
                case VILLA -> s = villaWall(t, along, y, h);
                case STONE -> {
                    // 縦長の尖った窓(2〜4 段と 6〜8 段、上の 1 段は彫った石)
                    int m4 = Math.floorMod(along, 4);
                    if (m4 == 2 && (y >= 2 && y <= 4 || y >= 6 && y <= 8)) s = PANE;
                    else if (m4 == 2 && (y == 5 || y == 9)) s = CHISELED;
                    else s = Noise.rand01(u * 5 + y, v * 3, SEED + 11) < 0.12 ? (b.kind() == Kind.HOUSE ? C_DEEP : CRACKED) : t.stone();
                }
                case LOG -> s = y == 1 ? t.stone() : (y == 2 || y == 3) && Math.floorMod(along, 4) == 2 ? PANE : log(Math.floorMod(y, 2) == 0 ? STRIPPED_DARK : DARK_LOG, run);
                default -> {
                    if (y <= 3) s = y == 2 && Math.floorMod(along, 4) == 2 ? PANE : t.stone();
                    else if (y == 4 || y == h) s = log(t.frame(), run);
                    else if (Math.floorMod(along, 3) == 0) s = log(t.frame(), Direction.Axis.Y);
                    else if ((y == 5 || y == 6 || y == 8 || y == 9 || y == 12) && Math.floorMod(along, 3) == 1) s = PANE;
                    else s = t.wood();
                }
            }
            col[i] = s;
        }
    }

    /** 扉の側の壁か。 */
    private static boolean front(Building b, int u, int v) {
        return switch (b.door()) {
            case 0 -> v == b.v0();
            case 1 -> u == b.u1();
            case 2 -> v == b.v1();
            default -> u == b.u0();
        };
    }

    /** 扉の側の壁の 1 つ外の列なら、壁に沿った位置(0〜)。違えば −1。 */
    private static int frontOut(Building b, int u, int v) {
        return switch (b.door()) {
            case 0 -> v == b.v0() - 1 && u >= b.u0() && u <= b.u1() ? u - b.u0() : -1;
            case 1 -> u == b.u1() + 1 && v >= b.v0() && v <= b.v1() ? v - b.v0() : -1;
            case 2 -> v == b.v1() + 1 && u >= b.u0() && u <= b.u1() ? u - b.u0() : -1;
            default -> u == b.u0() - 1 && v >= b.v0() && v <= b.v1() ? v - b.v0() : -1;
        };
    }

    /** 町家の壁: 1〜3 段の正面は店先(色の板と大きな窓)、4・7・10・13 段と一番上は白い蛇腹、上の階は 3 つおきに 2 段の窓。 */
    private static BlockState townWall(Mat t, int along, int y, int h, boolean front) {
        if (y <= 3 && front) return y == 3 ? t.shop() : Math.floorMod(along, 2) == 1 ? PANE : t.shop();
        if (y == 4 || y == 7 || y == 10 || y == 13 || y == h) return t.accent();
        boolean col = Math.floorMod(along, 3) == 1;
        if (y <= 3) return y == 2 && col ? PANE : t.body();
        if (col && Math.floorMod(y, 3) != 1) return PANE;
        return t.body();
    }

    /** 館の壁: 下は磨いた深層岩、4 つおきに石英の柱、柱の間に 2 段の窓(上に彫った石英)、一番上は滑らかな石英。 */
    private static BlockState villaWall(Mat t, int along, int y, int h) {
        if (y == 1) return P_DEEP;
        if (y == h) return SMOOTH_QUARTZ;
        int m4 = Math.floorMod(along, 4);
        if (m4 == 0) return QUARTZ_PILLAR;
        if (m4 == 2 && (y == 2 || y == 3 || y == 5 || y == 6 || y == 8 || y == 9)) return PANE;
        if (m4 == 2 && (y == 4 || y == 7)) return CHISELED_QUARTZ;
        return t.body();
    }

    /**
     * 正面の奥行き: 町家 = 階ごとの蛇腹(壁へ向けた逆さの階段)、2 階の露台(鉄の手すり)か店の日よけ。館 = 一番上の蛇腹と、扉の両脇の柱と庇。
     */
    private static void facade(Building b, int u, int v, BlockState[] col, int g) {
        int along = frontOut(b, u, v);
        if (along < 0) return;
        Mat t = m(b);
        Direction in = facing(b.door()).getOpposite();
        int len = b.door() % 2 == 0 ? b.w() : b.d();
        int[] dc = b.doorCell();
        int dAlong = b.door() % 2 == 0 ? dc[0] - b.u0() : dc[1] - b.v0();
        switch (b.style()) {
            case TOWNHOUSE -> {
                for (int y = 7; y <= b.h(); y += 3) if (col[g + y].isAir()) col[g + y] = stairTop(t.cornice(), in);
                if (col[g + b.h()].isAir()) col[g + b.h()] = stairTop(t.cornice(), in);
                if (t.balcony()) {
                    col[g + 4] = QUARTZ_SLAB_TOP;
                    if (col[g + 5].isAir()) col[g + 5] = along == 0 || along == len - 1 ? BLACKSTONE_WALL : IRON_BARS;
                } else {
                    col[g + 4] = stairTop(t.cornice(), in);
                    if (role(b) == TownDetail.Role.SHOP && along != dAlong) col[g + 3] = Math.floorMod(along, 2) == 0 ? t.awning() : WHITE_WOOL;
                }
            }
            case VILLA -> {
                if (Math.abs(along - dAlong) == 1) {
                    for (int y = 1; y <= 3; y++) col[g + y] = QUARTZ_PILLAR;
                    col[g + 4] = QUARTZ_SLAB_TOP;
                } else if (along == dAlong) col[g + 4] = QUARTZ_SLAB_TOP;
            }
            default -> { }
        }
    }

    /**
     * 館の屋根: 平らな屋根(滑らかな石英と雪)、縁に閃緑岩の手すりと石英の柱、外の 1 列に逆さの階段の蛇腹。ドームのある館は真ん中に
     * 窓の並ぶ胴と黒いドーム(深層岩の瓦)と、先に黒い細い尖塔。
     */
    private static void villaRoof(Building b, int u, int v, boolean foot, BlockState[] col, int g) {
        Mat t = m(b);
        int top = g + b.h();
        if (top + 16 >= col.length) return;
        if (foot) {
            boolean rim = u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1();
            col[top] = rim ? SMOOTH_QUARTZ : SMOOTH_QUARTZ;
            if (rim) {
                boolean post = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1()) || Math.floorMod(u + v, 4) == 0;
                col[top + 1] = post ? QUARTZ_PILLAR : DIORITE_WALL;
                if (post) col[top + 2] = Noise.rand01(u, v, SEED + 40) < 0.5 ? SNOW : QUARTZ_SLAB_TOP;
            } else if (Noise.rand01(u, v, SEED + 41) < 0.55) col[top + 1] = SNOW;
        } else {
            Direction in = u < b.u0() ? Direction.EAST : u > b.u1() ? Direction.WEST : v < b.v0() ? Direction.SOUTH : Direction.NORTH;
            if (col[top].isAir()) col[top] = stairTop(Blocks.SMOOTH_QUARTZ_STAIRS, in);
            if (Math.floorMod(u + v, 2) == 0 && Noise.rand01(u, v, SEED + 42) < 0.5 && col[top - 1].isAir()) col[top - 1] = ICICLE_W;
        }
        if (!t.dome() || !foot) return;
        double cu = (b.u0() + b.u1()) / 2.0, cv = (b.v0() + b.v1()) / 2.0, dd = Math.sqrt((u - cu) * (u - cu) + (v - cv) * (v - cv));
        double rd = Math.min(b.w(), b.d()) / 2.0 - 1.6;
        if (rd < 2 || dd >= rd + 0.5) return;
        // 胴(2 段。窓が並ぶ)
        if (dd >= rd - 0.5) {
            col[top + 1] = CALCITE;
            col[top + 2] = Math.floorMod(u + v, 2) == 0 ? PANE : CALCITE;
            col[top + 3] = SMOOTH_QUARTZ;
        } else {
            col[top + 1] = AIR;
            col[top + 2] = AIR;
        }
        // ドーム(半球)と頂の尖塔
        double hy = Math.sqrt(Math.max(0, rd * rd - dd * dd));
        int yy = top + 4 + (int) Math.round(hy);
        for (int i = top + 4; i <= yy; i++) col[i] = DEEP_TILES;
        if (dd < rd * 0.45 && Noise.rand01(u, v, SEED + 43) < 0.5) col[yy + 1] = SNOW;
        if (dd < 0.75) {
            col[yy + 1] = BLACKSTONE_WALL;
            col[yy + 2] = BLACKSTONE_WALL;
            col[yy + 3] = BLACKSTONE_WALL;
            col[yy + 4] = ROD;
        }
    }

    /**
     * 急な切妻: 軒(壁の外)は 1 上がるごとに 1 内へ、壁から上は 2 上がるごとに 1 内へ(反った軒)。棟は雪のかたまり。
     * 屋根の面は 7 割が雪(白い階段)、軒の外の列は黒い材が多い。軒の下に氷柱(1 つおき、長さ 1〜2)。妻壁は屋根まで木か石で埋め、上に小窓。
     */
    private static void roof(Building b, int u, int v, boolean foot, BlockState[] col, int g) {
        Mat t = m(b);
        int e = b.eave();
        int c = b.ridgeU() ? v : u, e0 = (b.ridgeU() ? b.v0() : b.u0()) - e, e1 = (b.ridgeU() ? b.v1() : b.u1()) + e;
        int a = c - e0, z = e1 - c, k = Math.min(a, z);
        int y = k < e ? g + b.h() + 1 - (e - k) : g + b.h() + 1 + 2 * Math.min(k - e, 3) + Math.max(0, k - e - 3);
        if (y + 2 >= col.length) return;
        double q = Noise.rand01(u * 11 + k, v * 7, SEED + 12);
        boolean snowy = k < e ? q < 0.35 : q < 0.72;
        if (a == z) {
            col[y] = t.roofBody();
            col[y + 1] = SNOW;
        } else {
            Direction up = b.ridgeU() ? (a < z ? Direction.SOUTH : Direction.NORTH) : (a < z ? Direction.EAST : Direction.WEST);
            col[y] = stair(snowy ? Blocks.SMOOTH_QUARTZ_STAIRS : t.roofStair(), up);
            if (k >= e && k - e <= 3) col[y - 1] = t.roofBody();
            if (Math.abs(a - z) == 1) col[y + 1] = SNOW;
            // 町家のドーマー窓(扉の側の面、壁から 1 内、4 つおき)
            boolean doorSlope = b.ridgeU() ? (a < z) == (b.door() == 0) : (a < z) == (b.door() == 3);
            int along = b.ridgeU() ? u - b.u0() : v - b.v0();
            if (b.style() == Style.TOWNHOUSE && doorSlope && k == e + 1 && Math.floorMod(along, 4) == 2 && foot) {
                col[y] = PANE;
                col[y + 1] = t.roofBody();
                col[y + 2] = SNOW;
            }
        }
        // 氷柱: 軒の一番外の列の下(妻の側は除く)
        boolean gableSide = b.ridgeU() ? (u < b.u0() || u > b.u1()) : (v < b.v0() || v > b.v1());
        if (k == 0 && !gableSide && Math.floorMod(b.ridgeU() ? u : v, 2) == 0 && Noise.rand01(u, v, SEED + 13) < 0.6) {
            if (col[y - 1].isAir()) col[y - 1] = q < 0.5 ? ICICLE : ICICLE_W;
            if (q < 0.3 && col[y - 2].isAir()) col[y - 2] = ICICLE;
        }
        boolean gable = foot && (b.ridgeU() ? (u == b.u0() || u == b.u1()) : (v == b.v0() || v == b.v1()));
        if (gable) {
            for (int i = g + b.h() + 1; i < y; i++) col[i] = b.style() == Style.STONE ? t.stone() : b.style() == Style.TOWNHOUSE ? t.body()
                    : b.style() == Style.LOG ? log(DARK_LOG, b.ridgeU() ? Direction.Axis.Z : Direction.Axis.X) : t.wood();
            int mid = b.ridgeU() ? (b.v0() + b.v1()) / 2 : (b.u0() + b.u1()) / 2;
            if ((b.ridgeU() ? v : u) == mid && y - 3 > g + b.h()) col[y - 3] = PANE;
        }
    }

    // ---- 施設ごとの決め手(正面が北の向きで組む。a = 0〜W−1、b = 0〜D−1。壁の外は −1 と W・D)

    private static void features(Building bd, int W, int D, int a, int b, Put p, int u, int v, BlockState[] col, int g) {
        int mid = W / 2;
        switch (bd.id()) {
            case "guild" -> {
                // 正面の左の角に見張りの塔(5×5、てっぺんは四角錐の雪の屋根と灯り)
                if (a >= 0 && a <= 4 && b >= 0 && b <= 4) {
                    boolean rim = a == 0 || a == 4 || b == 0 || b == 4;
                    for (int y = 1; y <= GUILD_TOWER; y++) {
                        if (!rim) p.put(y, y % 6 == 0 ? SPRUCE : AIR);
                        else p.put(y, (a == 0 || a == 4) && (b == 0 || b == 4) ? QUARTZ_PILLAR
                                : (Math.floorMod(y, 6) == 3 || Math.floorMod(y, 6) == 4) && (a == 2 || b == 2) ? PANE : y % 6 == 0 ? SMOOTH_QUARTZ : CALCITE);
                    }
                }
                // 塔の上: 蛇腹、黒いドーム、細い黒い尖塔
                if (a >= -1 && a <= 5 && b >= -1 && b <= 5) {
                    int r = Math.max(Math.abs(a - 2), Math.abs(b - 2));
                    if (r == 3) p.put(GUILD_TOWER, stairTop(Blocks.SMOOTH_QUARTZ_STAIRS, a < 0 ? Direction.EAST : a > 4 ? Direction.WEST : b < 0 ? Direction.SOUTH : Direction.NORTH));
                    if (r <= 2) {
                        int y = GUILD_TOWER + 1 + (r == 2 ? 0 : r == 1 ? 2 : 3);
                        for (int i = GUILD_TOWER + 1; i <= y; i++) p.put(i, DEEP_TILES);
                        if (r == 0) { p.put(y + 1, BLACKSTONE_WALL); p.put(y + 2, BLACKSTONE_WALL); p.put(y + 3, ROD); }
                    }
                }
                // 正面の大窓と、扉の上の鍵守りの紋(青い布と金)
                if (b == 0 && a >= mid - 1 && a <= mid + 1) {
                    p.put(4, BLUE_WOOL);
                    p.put(5, a == mid ? GOLD : BLUE_WOOL);
                    p.put(6, BLUE_WOOL);
                    p.put(7, BLUE_WOOL);
                }
            }
            case "weapon" -> {
                // 妻の剣の印(鉄の刃・金の鍔)と、正面の飾り窓
                if (b == -1 && a == mid) {
                    for (int y = 5; y <= 8; y++) p.put(y, IRON_BARS);
                    p.put(4, IRON);
                }
                if (b == -1 && (a == mid - 1 || a == mid + 1)) p.put(5, IRON);
                if (b == -1 && a == mid) p.put(5, IRON);
                if (b == 0 && a >= 1 && a <= W - 2 && a != mid && Math.abs(a - mid) <= 3) p.put(2, PANE);
            }
            case "armor" -> {
                // 兜の印(鉄のかたまりと鉄格子の面頬)と、扉の両脇の飾り窓
                if (b == -1 && a >= mid - 1 && a <= mid + 1) {
                    p.put(7, IRON);
                    p.put(6, a == mid ? IRON_BARS : IRON);
                }
                if (b == 0 && a != mid && Math.abs(a - mid) <= 3 && a >= 1 && a <= W - 2) {
                    p.put(1, PANE);
                    p.put(2, PANE);
                    p.put(3, PANE);
                }
            }
            case "general" -> {
                // 正面の青と白の布の日よけ(柱 2 本)と、品(干し草・堆肥箱)
                if (b == -1 || b == -2) {
                    if (a >= 0 && a <= W - 1) p.put(4, Math.floorMod(a, 2) == 0 ? BLUE_WOOL : WHITE_WOOL);
                    if (b == -2 && (a == 0 || a == W - 1)) for (int y = 1; y <= 3; y++) p.put(y, SPRUCE_FENCE);
                    if (b == -2 && a == 1) p.put(1, HAY);
                    if (b == -2 && a == W - 2) p.put(1, COMPOSTER);
                }
            }
            case "smith" -> smith(W, D, a, b, p);
            case "inn" -> inn(W, D, a, b, p);
            case "stable" -> stable(W, D, a, b, p);
            case "bank" -> bank(W, D, a, b, p);
            case "estate" -> {
                // 飾り窓の家の模型(机の上の小さな家)と、扉の脇の札
                if (b == 2 && a == 2) { p.put(1, SPRUCE_SLAB_TOP); p.put(2, SPRUCE); p.put(3, stair(Blocks.SPRUCE_STAIRS, Direction.NORTH)); }
                if (b == 0 && (a == 2 || a == W - 3)) { p.put(2, PANE); p.put(3, PANE); }
                if (b == -1 && a == mid + 2) { p.put(1, SPRUCE_FENCE); p.put(2, BLUE_WOOL); }
            }
            case "church" -> church(W, D, a, b, p);
            case "barracks" -> {
                // 青い旗(布の垂れ)と、正面の脇の稽古場の人形(干し草と柵とかぼちゃ)
                if (b == 0 && (a == 3 || a == W - 4)) for (int y = 3; y <= 6; y++) p.put(y, BLUE_WOOL);
                if (b == 0 && (a == 3 || a == W - 4)) p.put(7, WHITE_WOOL);
                if (b == -2 && Math.floorMod(a, 6) == 2 && a < W - 1) { p.put(1, SPRUCE_FENCE); p.put(2, HAY); p.put(3, PUMPKIN); }
            }
            default -> { }
        }
        if (bd.id().startsWith("house_")) forSale(bd, W, D, a, b, p);
        // 看板(作り直し 2026-11-19): 鍛冶屋 = 金床、銀行 = 金、貸し馬屋 = 飼い葉(扉の脇の壁から腕木と鎖)
        BlockState mark = switch (bd.id()) {
            case "smith" -> ANVIL;
            case "bank" -> GOLD;
            case "stable" -> HAY;
            default -> null;
        };
        int at = bd.id().equals("bank") ? 2 : 1;
        if (mark != null && b == -1 && a == at) {
            p.put(4, SPRUCE_FENCE);
            p.put(3, CHAIN);
            p.put(2, mark);
        }
    }

    /** 鍛冶屋: 奥半分が壁の無い作業場(柱と屋根)。大煙突・炉(溶岩の大釜)・金床・焼き入れの水・砥石・鍛冶台。 */
    private static void smith(int W, int D, int a, int b, Put p) {
        int split = W / 2;
        if (a > split && a < W && b >= 0 && b < D) {
            boolean post = (a == W - 1 || a == split + 1) && (b == 0 || b == D - 1 || b == D / 2);
            for (int y = 1; y <= 6; y++) p.put(y, post ? log(DARK_LOG, Direction.Axis.Y) : AIR);
            if (!post) p.put(0, Noise.rand01(a, b, SEED + 15) < 0.5 ? COBBLE : GRAVEL);
        }
        int cx = W - 3, cb = D - 3;
        if (Math.abs(a - cx) <= 1 && Math.abs(b - cb) <= 1) {
            boolean in = a == cx && b == cb;
            for (int y = 1; y <= 20; y++) p.put(y, in ? AIR : BRICKS);
            if (in) p.put(1, LAVA_CAULDRON);
            p.put(21, in ? AIR : COBBLE_WALL);
        }
        if (a == cx - 2 && b == cb) p.put(1, ANVIL);
        if (a == cx - 2 && b == cb - 2) p.put(1, WATER_CAULDRON);
        if (a == cx && b == cb - 3) p.put(1, GRINDSTONE);
        if (a == split + 2 && b == 1) p.put(1, SMITHING);
    }

    /** 宿: 2・3 階の床、正面の 2 つの露台(柵)、吊り看板。 */
    private static void inn(int W, int D, int a, int b, Put p) {
        if (a > 0 && a < W - 1 && b > 0 && b < D - 1) {
            p.put(INN_F2, SPRUCE);
            p.put(INN_F3, SPRUCE);
            if (a == 1 && b == 2) {
                for (int y = 1; y < INN_F3 + 1; y++) p.put(y, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
                p.put(INN_F2, AIR);
                p.put(INN_F3, AIR);
            }
        }
        if (b == -1 && a >= 1 && a <= W - 2) {
            p.put(INN_F2 - 1, SPRUCE_SLAB_TOP);
            p.put(INN_F3 - 1, SPRUCE_SLAB_TOP);
            p.put(INN_F2, SPRUCE_FENCE);
            p.put(INN_F3, SPRUCE_FENCE);
        }
        if (b == 0 && a >= 2 && a <= W - 3 && Math.floorMod(a, 3) == 1) {
            p.put(INN_F2 + 1, door(Blocks.SPRUCE_DOOR, Direction.NORTH, false));
            p.put(INN_F2 + 2, door(Blocks.SPRUCE_DOOR, Direction.NORTH, true));
        }
        if (b == -2 && a == W / 2 + 3) {
            p.put(1, SPRUCE_FENCE);
            p.put(2, SPRUCE_FENCE);
            p.put(3, BLUE_WOOL);
        }
    }

    /** 貸し馬屋: 長い丸太の馬房。中は通路と、両側の馬房の戸(柵の戸)と干し草。 */
    private static void stable(int W, int D, int a, int b, Put p) {
        if (a <= 0 || a >= W - 1 || b <= 0 || b >= D - 1) return;
        int aisle = D / 2;
        if (b == aisle) return;
        boolean gateRow = b == aisle - 1 || b == aisle + 1;
        if (gateRow && Math.floorMod(a, 4) == 2) p.put(1, Blocks.SPRUCE_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, b < aisle ? Direction.SOUTH : Direction.NORTH));
        else if (gateRow) p.put(1, SPRUCE_FENCE);
        else if (Math.floorMod(a, 4) == 0) p.put(1, SPRUCE_FENCE);
        else if ((b == 1 || b == D - 2) && Math.floorMod(a, 4) == 1) p.put(1, HAY);
        else p.put(0, Noise.rand01(a, b, SEED + 16) < 0.5 ? COARSE : HAY);
    }

    /** 銀行: 正面の柱廊(石英の柱 4 本)、奥の地下の金庫(梯子で下り、金の扉)。 */
    private static void bank(int W, int D, int a, int b, Put p) {
        if (b == -1 && (a == 1 || a == 4 || a == W - 5 || a == W - 2)) {
            for (int y = 1; y <= 6; y++) p.put(y, QUARTZ_PILLAR);
            p.put(7, CHISELED);
        }
        int va = W - 4, vb = D - 4;
        if (a >= va - 2 && a <= va + 2 && b >= vb - 2 && b <= vb + 2) {
            boolean rim = Math.abs(a - va) == 2 || Math.abs(b - vb) == 2;
            for (int y = VAULT_FLOOR; y <= -1; y++) p.put(y, rim || y == VAULT_FLOOR ? DEEP_BRICKS : AIR);
            if (a == va && b == vb - 2) {
                p.put(VAULT_FLOOR + 1, GOLD);
                p.put(VAULT_FLOOR + 2, GOLD);
            }
            if (a == va + 1 && b == vb + 1) {
                p.put(0, AIR);
                for (int y = VAULT_FLOOR + 1; y <= 0; y++) p.put(y, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
            }
        }
    }

    /** 教会: 正面に四角い鐘楼と尖り屋根(雪)・十字、身廊の両脇に縦長の色ガラスの窓、長椅子の列と祭壇。 */
    private static void church(int W, int D, int a, int b, Put p) {
        int mid = W / 2;
        // 鐘楼(正面の真ん中、5×5)
        if (Math.abs(a - mid) <= 2 && b >= 0 && b <= 4) {
            boolean rim = Math.abs(a - mid) == 2 || b == 0 || b == 4;
            for (int y = 1; y <= CHURCH_TOWER; y++) {
                if (!rim) p.put(y, AIR);
                else if (y >= CHURCH_TOWER - 4 && y <= CHURCH_TOWER - 2 && (a == mid || b == 2)) p.put(y, AIR);
                else if (b == 0 && a == mid && y <= 3) p.put(y, y == 3 ? CHISELED : door(Blocks.DARK_OAK_DOOR, Direction.NORTH, y == 2));
                else if (b == 0 && a == mid && y >= 7 && y <= 9) p.put(y, BLUE_GLASS);
                else p.put(y, y % 5 == 0 ? P_ANDESITE : BRICKS);
            }
            if (a == mid && b == 2) p.put(CHURCH_TOWER - 3, GOLD);
            if (a == mid && b == 2) p.put(CHURCH_TOWER - 2, CHAIN);
            // 尖り屋根(四角錐、急)
            int r = Math.max(Math.abs(a - mid), Math.abs(b - 2));
            for (int s = 0; s <= 2; s++) {
                if (r != 2 - s && !(s == 2 && r == 0)) continue;
                for (int y = CHURCH_TOWER + 1 + s * 3; y <= CHURCH_TOWER + 3 + s * 3; y++) p.put(y, Noise.rand01(a * 3 + y, b, SEED + 17) < 0.6 ? SNOW : DEEP_TILES);
            }
            if (a == mid && b == 2) {
                int y0 = CHURCH_TOWER + 10;
                p.put(y0, COBBLE_WALL);
                p.put(y0 + 1, COBBLE_WALL);
                p.put(y0 + 2, COBBLE_WALL);
            }
            if (b == 2 && Math.abs(a - mid) == 1) p.put(CHURCH_TOWER + 11, COBBLE_WALL);
        }
        // 控え壁(両脇の外、窓の間)。上は斜めに落とし、先に小さな尖塔
        if ((a == -1 || a == W) && b > 5 && b < D - 1 && Math.floorMod(b, 3) == 2) {
            Direction in = a < 0 ? Direction.EAST : Direction.WEST;
            for (int y = 1; y <= CHURCH_H - 3; y++) p.put(y, y == 1 ? P_DEEP : DEEP_BRICKS);
            p.put(CHURCH_H - 2, stair(Blocks.DEEPSLATE_BRICK_STAIRS, in));
        }
        // 身廊の縦長の窓(両脇の壁、3 つおき)
        if ((a == 0 || a == W - 1) && b > 5 && b < D - 2 && Math.floorMod(b, 3) == 0) {
            for (int y = 3; y <= 8; y++) p.put(y, y == 8 ? WHITE_GLASS : BLUE_GLASS);
        }
        // 長椅子(扉の列を空けて両側)と祭壇
        if (b >= 6 && b <= D - 5 && a > 0 && a < W - 1 && Math.abs(a - mid) >= 2 && Math.floorMod(b, 2) == 0) p.put(1, stair(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
        if (b == D - 3 && Math.abs(a - mid) <= 1) {
            p.put(1, a == mid ? CHISELED : QUARTZ_PILLAR);
            if (a == mid) p.put(2, LANTERN);
        }
        if (b == D - 2 && Math.abs(a - mid) <= 1) for (int y = 3; y <= 7; y++) p.put(y, a == mid ? (y == 5 ? GOLD : BLUE_GLASS) : y == 5 ? GOLD : BRICKS);
    }

    /** 墓地: 丸石の低い塀(正面の真ん中が入口)、砂利の道、墓石と十字の列、奥の両隅に唐檜。 */
    private static void cemetery(int W, int D, int a, int b, Put p) {
        if (a < 0 || a >= W || b < 0 || b >= D) return;
        boolean rim = a == 0 || a == W - 1 || b == 0 || b == D - 1;
        int mid = W / 2;
        if (rim) {
            if (b == 0 && a == mid) {
                p.put(0, GRAVEL);
                return;
            }
            p.put(1, Noise.rand01(a, b, SEED + 18) < 0.4 ? MOSSY_WALL : COBBLE_WALL);
            p.put(0, COBBLE);
            return;
        }
        p.put(0, a == mid ? GRAVEL : Noise.rand01(a, b, SEED + 19) < 0.7 ? SNOW : COARSE);
        if (a != mid && Math.floorMod(a, 2) == 1 && Math.floorMod(b, 3) == 1 && b >= 2 && b <= D - 4) {
            boolean cross = Noise.rand01(a, b, SEED + 20) < 0.35;
            p.put(1, cross ? COBBLE_WALL : stairTop(Blocks.COBBLESTONE_STAIRS, Direction.NORTH));
            if (cross) p.put(2, COBBLE_WALL);
        }
        if ((a == 2 || a == W - 3) && b == D - 3) {
            for (int y = 1; y <= 5; y++) p.put(y, log(SPRUCE_LOG, Direction.Axis.Y));
            p.put(6, SNOW);
        }
        if (Math.abs(a - (a < mid ? 2 : W - 3)) <= 1 && Math.abs(b - (D - 3)) <= 1 && !(a == 2 || a == W - 3) || (a == 2 || a == W - 3) && Math.abs(b - (D - 3)) == 1) {
            if (b != D - 3 || (a != 2 && a != W - 3)) for (int y = 3; y <= 5; y++) p.put(y, SPRUCE_LEAVES);
        }
    }

    /** 鑑定士: 丸い石の塔(半径 5)。1 階が窓口、上に紫水晶の灯り、急な円錐の雪の屋根の先に紫水晶。 */
    private static void appraiser(int W, int D, int a, int b, Put p) {
        double ca = (W - 1) / 2.0, cb = (D - 1) / 2.0, d = Math.sqrt((a - ca) * (a - ca) + (b - cb) * (b - cb));
        double rad = Math.min(W, D) / 2.0 - 0.2;
        if (d < rad) {
            boolean shell = d >= rad - 1;
            p.put(0, shell ? BRICKS : SPRUCE);
            for (int y = 1; y <= 13; y++) {
                if (!shell) p.put(y, y == 7 ? SPRUCE : AIR);
                else if (Math.abs(a - ca) < 0.6 && b < cb && y <= 2) p.put(y, door(Blocks.SPRUCE_DOOR, Direction.NORTH, y == 2));
                else if ((y == 3 || y == 9 || y == 10) && (Math.abs(a - ca) < 0.6 || Math.abs(b - cb) < 0.6)) p.put(y, y == 3 ? PANE : BLUE_GLASS);
                else p.put(y, y == 1 ? P_DEEP : y == 13 ? SMOOTH_QUARTZ : Math.floorMod(Math.round(Math.atan2(b - cb, a - ca) * 8 / Math.PI), 2) == 0 ? QUARTZ_PILLAR : CALCITE);
            }
            if (!shell && Math.abs(a - ca) < 0.6 && b > cb + 1) for (int y = 1; y <= 7; y++) p.put(y, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
            if (!shell && d > rad - 2.2 && Math.floorMod(a + b, 2) == 0) p.put(8, AMETHYST);
            if (!shell && d > rad - 2.2 && Math.floorMod(a + b, 2) == 1) p.put(12, Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(
                    net.minecraft.world.level.block.AmethystClusterBlock.FACING, Direction.DOWN));
        }
        // 黒いドーム(半球。軒は壁の 1 外)と、先の細い黒い尖塔と紫水晶
        double dr = rad + 0.6;
        if (d < dr) {
            int yy = 14 + (int) Math.round(Math.sqrt(dr * dr - d * d) * 1.1);
            for (int y = 14; y <= yy; y++) p.put(y, DEEP_TILES);
            if (d < dr * 0.5 && Noise.rand01(a * 5, b, SEED + 21) < 0.5) p.put(yy + 1, SNOW);
            if (d < 0.8) {
                p.put(yy + 1, BLACKSTONE_WALL);
                p.put(yy + 2, BLACKSTONE_WALL);
                p.put(yy + 3, AMETHYST_BLOCK);
            }
        } else if (d < dr + 1 && d >= rad) p.put(13, stairTop(Blocks.SMOOTH_QUARTZ_STAIRS, Math.abs(a - ca) > Math.abs(b - cb)
                ? (a < ca ? Direction.EAST : Direction.WEST) : (b < cb ? Direction.SOUTH : Direction.NORTH)));
    }

    /** 取引所: 柱だけの大屋根(急な切妻)の下に売り場の台(唐檜の半ブロック)の列、受付と掲示板。大通りは中を通る。 */
    private static void market(Building bd, int W, int D, int a, int b, Put p, int u, int v, BlockState[] col, int g) {
        roof(bd, u, v, bd.foot(u, v), col, g);
        if (!bd.foot(u, v)) return;
        for (int y = 1; y <= bd.h(); y++) col[g + y] = AIR;
        boolean edge = a == 0 || a == W - 1 || b == 0 || b == D - 1;
        if (Math.abs(u) <= MAIN && !(a == 0 || a == W - 1)) {
            if (edge) col[g + bd.h()] = log(DARK_LOG, Direction.Axis.X);
            return;
        }
        if (edge && Math.floorMod(a, 5) == 0 && Math.floorMod(b, D - 1) == 0 || edge && (a == 0 || a == W - 1) && Math.floorMod(b, 4) == 0) {
            for (int y = 1; y <= bd.h(); y++) col[g + y] = y == bd.h() ? log(DARK_LOG, Direction.Axis.X) : log(DARK_LOG, Direction.Axis.Y);
            return;
        }
        if (edge) {
            col[g + bd.h()] = log(DARK_LOG, a == 0 || a == W - 1 ? Direction.Axis.Z : Direction.Axis.X);
            return;
        }
        if (Math.abs(u) <= MAIN + 1) return;
        if (Math.floorMod(b, 4) == 2 && a >= 2 && a <= W - 3) {
            col[g + 1] = SPRUCE_SLAB_TOP;
            if (Math.floorMod(a, 5) == 2) col[g + 2] = Noise.rand01(a, b, SEED + 22) < 0.5 ? HAY : LANTERN;
        }
        if (b == 1 && Math.abs(a - W / 2 - 6) <= 1) col[g + 1] = SPRUCE;
    }

    /** 売り家の印: 扉の脇の柱の上の灯りと緑の札。 */
    private static void forSale(Building bd, int W, int D, int a, int b, Put p) {
        int mid = W / 2;
        if (b == -1 && a == mid + 2) {
            p.put(1, SPRUCE_FENCE);
            p.put(2, LIME_WOOL);
            p.put(3, LANTERN);
        }
        // 露台(正面の 2 階)
        if (bd.style() == Style.TOWNHOUSE && b == -1 && a >= 1 && a <= W - 2 && a != mid + 2) {
            p.put(4, SPRUCE_SLAB_TOP);
            p.put(5, SPRUCE_FENCE);
        }
    }

    /** 城の塔(中心 u・v、半径、胴の高さ = 本丸の地面から、ドームの半径)。真ん中の大塔は鐘楼を兼ねる。 */
    private static final double[][] KEEP_TOWERS = {
            {0, (BELL_N + BELL_S) / 2.0, 5.5, BELL_TOP, 6},
            {-KEEP_U, KEEP_N, 3.5, KEEP_H + 7, 4}, {KEEP_U, KEEP_N, 3.5, KEEP_H + 7, 4},
            {-KEEP_U, KEEP_S, 3.5, KEEP_H + 5, 4}, {KEEP_U, KEEP_S, 3.5, KEEP_H + 5, 4},
            {-14, KEEP_S, 2.5, KEEP_H + 3, 3}, {14, KEEP_S, 2.5, KEEP_H + 3, 3}};

    /**
     * 鍵守りの城(本丸。依頼者の決定 2026-11-14: 白亜の城): 白い石(方解石・石英)の 14 段の壁、柱の間の縦長の窓、一番上の蛇腹と手すり。
     * 塔は 7 本(真ん中の大塔 = 鐘楼、四隅、正面の左右)で、どれも白い胴に黒いドームと黒い細い尖塔。大塔の上の方は吹き抜けで金の鐘が見える。
     * 南の面に金の鍵の紋と青い旗、真ん中に扉。中は大広間と 2 階の回廊。
     */
    private static void citadel(Building b, int u, int v, BlockState[] col, int g) {
        for (double[] tw : KEEP_TOWERS) {
            double du = u - tw[0], dv = v - tw[1], d = Math.sqrt(du * du + dv * dv), r = tw[2], dr = tw[4];
            int top = (int) tw[3];
            if (d >= Math.max(r, dr) + 0.6) continue;
            boolean great = tw[2] > 5;
            if (d < r) {
                boolean shell = d >= r - 1;
                for (int y = 1; y <= top; y++) {
                    BlockState st;
                    if (!shell) st = y == KEEP_H ? SMOOTH_QUARTZ : AIR;
                    else if (great && y >= top - 5 && y <= top - 1 && (Math.abs(du) < 1.5 || Math.abs(dv) < 1.5)) st = AIR;     // 鐘の見える吹き抜け
                    else if (y == 1) st = P_DEEP;
                    else if (y % 7 == 0 || y == top) st = SMOOTH_QUARTZ;
                    else if ((Math.floorMod(y, 7) == 3 || Math.floorMod(y, 7) == 4) && (Math.abs(du) < 0.6 || Math.abs(dv) < 0.6)) st = PANE;
                    else st = Math.floorMod(Math.round(Math.atan2(dv, du) * 8 / Math.PI), 2) == 0 ? QUARTZ_PILLAR : CALCITE;
                    col[g + y] = st;
                }
                if (great && d < 0.8) {
                    col[g + top - 1] = CHAIN;
                    col[g + top - 2] = GOLD;
                    col[g + top - 3] = GOLD;
                    col[g + top - 6] = SMOOTH_QUARTZ;
                }
            } else if (d < r + 1) {
                Direction in = Math.abs(du) > Math.abs(dv) ? (du < 0 ? Direction.EAST : Direction.WEST) : (dv < 0 ? Direction.SOUTH : Direction.NORTH);
                if (col[g + top].isAir()) col[g + top] = stairTop(Blocks.SMOOTH_QUARTZ_STAIRS, in);
            }
            // 黒いドームと尖塔
            if (d < dr) {
                int yy = g + top + 1 + (int) Math.round(Math.sqrt(dr * dr - d * d) * 1.15);
                for (int i = g + top + 1; i <= yy; i++) col[i] = DEEP_TILES;
                if (d < dr * 0.5 && Noise.rand01(u, v, SEED + 44) < 0.45) col[yy + 1] = SNOW;
                if (d < 0.8) {
                    int sp = great ? 6 : 3;
                    for (int i = 1; i <= sp; i++) col[yy + i] = i <= sp / 2 ? DEEP_TILES : BLACKSTONE_WALL;
                    col[yy + sp + 1] = ROD;
                }
            }
            return;
        }
        if (!b.foot(u, v)) return;
        boolean edge = u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1();
        int h = KEEP_H;
        for (int i = g + 1; i <= g + h + 2; i++) col[i] = AIR;
        col[g] = edge ? P_DEEP : SMOOTH_QUARTZ;
        if (edge) {
            boolean south = v == b.v1();
            int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
            int bu = Math.abs(u);
            for (int y = 1; y <= h; y++) {
                BlockState st;
                int m4 = Math.floorMod(along, 4);
                if (y <= 2) st = P_DEEP;
                else if (y == 7 || y == h) st = SMOOTH_QUARTZ;
                else if (m4 == 0) st = QUARTZ_PILLAR;
                else if (m4 == 2 && (y >= 3 && y <= 5 || y >= 9 && y <= 11)) st = PANE;
                else if (m4 == 2 && (y == 6 || y == 12)) st = CHISELED_QUARTZ;
                else st = Noise.rand01(u * 3 + y, v, SEED + 24) < 0.3 ? QUARTZ_BRICKS : CALCITE;
                if (south) {
                    if (bu <= 2 && y <= 12) st = bu == 2 ? QUARTZ_PILLAR : CALCITE;
                    if (u == 0 && y <= 2) st = door(Blocks.DARK_OAK_DOOR, Direction.SOUTH, y == 2);
                    if (u == 0 && y == 3) st = CHISELED_QUARTZ;
                    if (keyEmblem(u, y)) st = GOLD;
                    if ((bu == 5 || bu == 9) && y >= 6 && y <= 12) st = y == 12 ? CHISELED_QUARTZ : y == 6 ? LIGHT_BLUE_WOOL : BLUE_WOOL;
                }
                col[g + y] = st;
            }
            col[g + h + 1] = Math.floorMod(u + v, 3) == 0 ? QUARTZ_PILLAR : DIORITE_WALL;
        } else {
            col[g + h] = SMOOTH_QUARTZ;
            col[g + h + 1] = Noise.rand01(u, v, SEED + 25) < 0.6 ? SNOW : AIR;
            boolean gallery = Math.abs(u - b.u0()) <= 2 || Math.abs(u - b.u1()) <= 2;
            if (gallery) col[g + 7] = SMOOTH_QUARTZ;
            if (Math.floorMod(u, 6) == 0 && Math.floorMod(v, 6) == 0) col[g + h - 1] = HANGING;
        }
    }

    /** 鍵の紋(本丸の南の面。u と地面からの高さ y)。上が輪、下へ軸、下の端に歯。 */
    public static boolean keyEmblem(int u, int y) {
        int au = Math.abs(u);
        return switch (y) {
            case 13 -> au == 1 || au == 0;
            case 12, 11 -> au == 2;
            case 10 -> au <= 1;
            case 9, 8, 7 -> u == 0;
            case 6 -> u == 0 || u == 1;
            case 5 -> u == 0 || u == 1;
            default -> false;
        };
    }

    /** 家具(部屋ごと)。 */
    private static void furnishing(Building b, int u, int v, BlockState[] col) {
        int g = b.ground() - WorldShape.MIN_Y;
        switch (b.id()) {
            case "cemetery", "market", "church", "appraiser" -> {
                if (b.id().equals("appraiser")) {
                    int[] c = b.center();
                    TownDetail.furnishRound(c[0], c[1], Math.min(b.w(), b.d()) / 2 - 1, b.door(), SEED + 51, u, v, col, g);
                }
            }
            case "inn" -> {
                TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), TownDetail.Role.INN, SEED + 50, u, v, col, g);
                TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), TownDetail.Role.HOUSE, SEED + 52, u, v, col, g + INN_F2);
                TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), TownDetail.Role.HOUSE, SEED + 53, u, v, col, g + INN_F3);
            }
            case "stable" -> { }
            case "smith" -> {
                int[] ab = canonical(b, u, v);
                if (ab[0] <= facW(b) / 2) TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), TownDetail.Role.SMITH, SEED + 50, u, v, col, g);
            }
            case "citadel" -> {
                TownDetail.furnish(b.u0() + 3, b.v0(), b.u1() - 3, b.v1(), b.door(), TownDetail.Role.GUILD, SEED + 54, u, v, col, g);
                gallery(b, u, v, col, g);
            }
            default -> {
                int[] fl = floors(b), ld = ladderCell(b);
                if (fl.length > 1 && u == ld[0] && v == ld[1]) {
                    for (int y = 1; y <= fl[fl.length - 1]; y++) col[g + y] = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, ladderFacing(b));
                    return;
                }
                boolean nearLadder = fl.length > 1 && Math.abs(u - ld[0]) + Math.abs(v - ld[1]) == 1;
                for (int i = 0; i < fl.length; i++) {
                    if (nearLadder) continue;
                    TownDetail.Role r = i == 0 ? role(b) : i == fl.length - 1 || b.kind() == Kind.FACILITY ? TownDetail.Role.BEDROOM : TownDetail.Role.HOUSE;
                    TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), r, SEED + 50 + i * 7, u, v, col, g + fl[i]);
                }
            }
        }
        lights(b, u, v, col, g);
    }

    /** 階の床の高さ(地面から。作り直し 2026-11-19: 全部の階に部屋と家具と灯り)。家と店と売り家は壁の高さで 2〜3 階、ほかは 1 階(宿と鑑定士は別に作る)。 */
    public static int[] floors(Building b) {
        boolean storeyed = b.kind() == Kind.HOUSE || b.id().startsWith("house_") || switch (b.id()) {
            case "weapon", "armor", "general", "estate" -> true;
            default -> false;
        };
        if (!storeyed) return switch (b.id()) {
            case "inn" -> new int[] {0, INN_F2, INN_F3};
            case "appraiser" -> new int[] {0, 7};
            default -> new int[] {0};
        };
        return b.h() >= 13 ? new int[] {0, 5, 9} : b.h() >= 9 ? new int[] {0, 5} : new int[] {0};
    }

    /** 上の階への梯子の列(扉の反対の奥の角のうち、煙突の角(u0 + 1, v0 + 1)でなく、城壁から遠い方)。 */
    public static int[] ladderCell(Building b) {
        int[][] c = switch (b.door()) {
            case 0 -> new int[][] {{b.u0() + 1, b.v1() - 1}, {b.u1() - 1, b.v1() - 1}};
            case 1 -> new int[][] {{b.u0() + 1, b.v0() + 1}, {b.u0() + 1, b.v1() - 1}};
            case 2 -> new int[][] {{b.u0() + 1, b.v0() + 1}, {b.u1() - 1, b.v0() + 1}};
            default -> new int[][] {{b.u1() - 1, b.v0() + 1}, {b.u1() - 1, b.v1() - 1}};
        };
        boolean chim0 = c[0][0] == b.u0() + 1 && c[0][1] == b.v0() + 1, chim1 = c[1][0] == b.u0() + 1 && c[1][1] == b.v0() + 1;
        if (chim0) return c[1];
        if (chim1) return c[0];
        return ring(c[0][0], c[0][1]) <= ring(c[1][0], c[1][1]) ? c[0] : c[1];
    }

    private static Direction ladderFacing(Building b) {
        return switch (b.door()) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    /** 階ごとの吊るした灯り(部屋の広さに合わせて 5 マスおき。天井から鎖で下ろす)。 */
    private static void lights(Building b, int u, int v, BlockState[] col, int g) {
        if (b.id().equals("cemetery") || u <= b.u0() || u >= b.u1() || v <= b.v0() || v >= b.v1()) return;
        if (!lightAt(b.u0(), b.u1(), u) || !lightAt(b.v0(), b.v1(), v)) return;
        int[] fl = floors(b), ld = ladderCell(b);
        if (fl.length > 1 && u == ld[0] && v == ld[1]) return;
        for (int f : fl) {
            int y0 = g + f + 3;
            if (y0 + 1 >= col.length || !col[y0].isAir()) continue;
            int ceil = -1;
            for (int y = y0 + 1; y <= Math.min(col.length - 1, g + f + 16); y++) if (!col[y].isAir()) { ceil = y; break; }
            if (ceil < 0) continue;
            int lamp = Math.min(ceil - 1, g + f + 4);
            if (lamp < y0) continue;
            for (int y = lamp + 1; y < ceil; y++) col[y] = CHAIN;
            col[lamp] = HANGING;
        }
    }

    /** 灯りの列か(内の幅を 5 マスごとに分けた真ん中)。 */
    private static boolean lightAt(int a0, int a1, int a) {
        int in = a1 - a0 - 1, n = Math.max(1, (in + 4) / 5);
        for (int i = 0; i < n; i++) if (a == a0 + 1 + (int) (in / (double) n * (i + 0.5))) return true;
        return false;
    }

    /** 城の 2 階の回廊(東西の壁沿い): 真ん中に梯子、壁沿いに本棚と樽(隅の塔の所は除く)。 */
    private static void gallery(Building b, int u, int v, BlockState[] col, int g) {
        int side = u == b.u0() + 1 ? 1 : u == b.u1() - 1 ? -1 : 0;
        if (side == 0 || v < b.v0() + 4 || v > b.v1() - 4) return;
        int mv = (b.v0() + b.v1()) / 2;
        if (v == mv) {
            for (int y = 1; y <= 7; y++) col[g + y] = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, side > 0 ? Direction.EAST : Direction.WEST);
            return;
        }
        if (Math.abs(v - mv) >= 2 && Math.floorMod(v - b.v0(), 3) == 0 && col[g + 8].isAir()) {
            col[g + 8] = Math.floorMod(v, 2) == 0 ? BOOKSHELF : BARREL;
            if (col[g + 9].isAir()) col[g + 9] = BOOKSHELF;
        }
    }

    /** 部屋の役目(施設は名前で、家並みは 3 軒に 1 軒が店)。 */
    private static TownDetail.Role role(Building b) {
        return switch (b.id()) {
            case "guild" -> TownDetail.Role.GUILD;
            case "weapon", "armor", "general", "estate" -> TownDetail.Role.SHOP;
            case "bank" -> TownDetail.Role.BANK;
            case "barracks" -> TownDetail.Role.HOUSE;
            default -> b.kind() == Kind.HOUSE && b.level() == 0 && Math.floorMod(b.variant() >> 3, 3) == 0 ? TownDetail.Role.SHOP : TownDetail.Role.HOUSE;
        };
    }

    /** 放牧場: 唐檜の柵(北の真ん中に戸)、中は雪と踏まれた土、水飼いの大釜。 */
    private static void paddock(int u, int v, BlockState[] col, int t) {
        boolean rim = u == PADDOCK[0] || u == PADDOCK[2] || v == PADDOCK[1] || v == PADDOCK[3];
        col[t] = Noise.rand01(u, v, SEED + 28) < 0.5 ? COARSE : SNOW;
        if (rim) col[t + 1] = v == PADDOCK[1] && u == (PADDOCK[0] + PADDOCK[2]) / 2
                ? Blocks.SPRUCE_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH) : SPRUCE_FENCE;
        if (u == PADDOCK[2] - 2 && v == PADDOCK[3] - 2) col[t + 1] = WATER_CAULDRON;
        if (u == PADDOCK[0] + 2 && v == PADDOCK[3] - 2) col[t + 1] = HAY;
    }

    // ---- 木(唐檜。1 段目と 2 段目の空き地に少し)

    private static final int TREE_CELL = 11;

    @Nullable
    private static int[] tree(int cu, int cv) {
        int hh = Noise.hash(cu, cv, SEED + 30);
        if (Math.floorMod(hh, 3) != 0) return null;
        int tu = cu * TREE_CELL + Math.floorMod(hh >> 3, TREE_CELL - 4) + 2, tv = cv * TREE_CELL + Math.floorMod(hh >> 7, TREE_CELL - 4) + 2;
        int k = level(tu, tv);
        if (k == 3 || ring(tu, tv) > WALL_IN - 6) return null;
        for (int du = -3; du <= 3; du++) for (int dv = -3; dv <= 3; dv++) {
            int uu = tu + du, vv = tv + dv;
            if (level(uu, vv) != k || street(uu, vv) || retaining(uu, vv) || paddock(uu, vv) || nearTower(uu, vv)) return null;
            for (Building b : BUILDINGS) if (b.roofCell(uu, vv) || b.foot(uu, vv)) return null;
        }
        return new int[] {tu, tv, 6 + Math.floorMod(hh >> 11, 4)};
    }

    private static void trees(int u, int v, BlockState[] col, int t) {
        int cu = Math.floorDiv(u, TREE_CELL), cv = Math.floorDiv(v, TREE_CELL);
        int[] tr = TREES.computeIfAbsent(((long) cu << 32) ^ (cv & 0xffffffffL), key -> {
            int[] r = tree(cu, cv);
            return r == null ? new int[0] : r;
        });
        if (tr.length == 0) return;
        int du = u - tr[0], dv = v - tr[1], h = tr[2];
        int far = Math.max(Math.abs(du), Math.abs(dv));
        if (far > 2) return;
        if (du == 0 && dv == 0) for (int y = 1; y <= h; y++) col[t + y] = log(SPRUCE_LOG, Direction.Axis.Y);
        for (int y = 3; y <= h + 1; y++) {
            int ly = h + 1 - y;
            int rad = ly == 0 ? 0 : ly <= 2 ? 1 : Math.floorMod(ly, 2) == 1 ? 2 : 1;
            if (far <= rad && !(far == 2 && Math.abs(du) == 2 && Math.abs(dv) == 2) && col[t + y].isAir()) col[t + y] = ly == 0 || Noise.rand01(u * 3 + y, v, SEED + 31) < 0.2 ? SNOW : SPRUCE_LEAVES;
        }
    }

    private static final java.util.Map<Long, int[]> TREES = new java.util.concurrent.ConcurrentHashMap<>();

    // ---- 通りと空き地の物

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        // 広場の屋台、施設の外の物
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, -12, SQ_S - 4, 0, 1));
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, 12, SQ_S - 4, 0, 2));
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, -14, SQ_N + 6, 2, 3));
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, 14, SQ_N + 6, 2, 4));
        for (Building b : BUILDINGS) {
            int[] st = b.doorstep();
            switch (b.id()) {
                case "guild" -> p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, st[0], st[1] - 6, b.door(), 6));
                case "inn" -> p.add(new TownDetail.Prop(TownDetail.Type.TERRACE, st[0] - 5, st[1] + 1, b.door(), 7));
                case "smith" -> p.add(new TownDetail.Prop(TownDetail.Type.WOODPILE, st[0] + 5, st[1] + 1, b.door(), 8));
                default -> { }
            }
        }
        java.util.function.BiPredicate<Integer, Integer> free = (u, v) -> {
            if (ring(u, v) > WALL_IN - 3 || nearTower(u, v) || street(u, v) || retaining(u, v) || paddock(u, v) || level(u, v) == 3) return false;
            for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++) if (retaining(u + du, v + dv) || level(u + du, v + dv) != level(u, v)) return false;
            for (Building b : BUILDINGS) {
                int e = b.eave() + 1;
                if (u >= b.u0() - e && u <= b.u1() + e && v >= b.v0() - e && v <= b.v1() + e) return false;
                int[] st = b.doorstep();
                if (Math.abs(u - st[0]) <= 2 && Math.abs(v - st[1]) <= 2) return false;
            }
            if (Math.sqrt(u * u + (v - FOUNTAIN_V) * (double) (v - FOUNTAIN_V)) < 6) return false;
            return true;
        };
        TownDetail.fill(p, 96, 7, SEED + 60, free, new TownDetail.Type[] {TownDetail.Type.WOODPILE, TownDetail.Type.CRATES, TownDetail.Type.WELL,
                TownDetail.Type.SHED, TownDetail.Type.CART, TownDetail.Type.BENCH, TownDetail.Type.WOODPILE, TownDetail.Type.HAYSTACK, TownDetail.Type.CHOP_BLOCK,
                TownDetail.Type.AXE_RACK});
        // 通りの脇(通りと家の間の細い所): 木箱・腰掛け・薪
        java.util.function.BiPredicate<Integer, Integer> roadside = (u, v) -> {
            if (ring(u, v) > WALL_IN - 3 || nearTower(u, v) || street(u, v) || retaining(u, v) || paddock(u, v) || level(u, v) == 3) return false;
            boolean near = street(u + 1, v) || street(u - 1, v) || street(u, v + 1) || street(u, v - 1);
            if (!near) return false;
            for (Building b : BUILDINGS) {
                if (u >= b.u0() && u <= b.u1() && v >= b.v0() && v <= b.v1()) return false;
                int[] st = b.doorstep();
                if (Math.abs(u - st[0]) <= 1 && Math.abs(v - st[1]) <= 2) return false;
            }
            return true;
        };
        TownDetail.fill(p, 96, 4, SEED + 61, roadside, new TownDetail.Type[] {TownDetail.Type.CRATES, TownDetail.Type.BENCH, TownDetail.Type.WOODPILE}, 0);
        return p;
    }
}
