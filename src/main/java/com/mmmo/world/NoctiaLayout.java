package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * ノクト湿地の都ノクティア(P4。純関数。町割り A「双子の岸」: 依頼者の決定 2026-11-14)。
 * 東西の大運河が街を二分する。北岸 = 生者の街(真ん中の広場と転移地点、広場の四辺の施設、高床の漆喰の家と運河へ妻を向けた家並み、舟着き)。
 * 南岸 = 死者の街(白い霊廟が碁盤の通りに並ぶ。白い塀の内側は壁の納骨棚、奥に葬送の礼拝堂、灯籠の並木は青い魂の灯り)。
 * 運河に橋 3 つ。真ん中は屋根付きの「送りの橋」。外周は深層岩の塀で、北と西と東に門(街道は北の門から入り西の門から出る。東の門は半ば沈んだ村オリベへの道)。
 * 座標は都の中心からの (u, v)。北 = −v。地面の高さは都の整地の高さ(WorldLayout.City.y)。水面は WorldShape.SEA。
 */
public final class NoctiaLayout {

    public static final WorldLayout.City CITY = WorldLayout.city("noctia");
    public static final int CX = CITY.x(), CZ = CITY.z(), G = CITY.y();
    /** 描く範囲。 */
    public static final int R = 92;
    /** 外周の塀(半径 WALL_IN 以上 WALL_OUT 未満)と高さ、門の半幅と高さ。 */
    public static final int WALL_IN = 84, WALL_OUT = 87, WALL_H = 5, GATE_HALF = 2, GATE_H = 4;
    /** 家を置いてよい半径。 */
    private static final double HOUSE_R = 80;
    /** 運河の真ん中の v と、水の半幅(水は CANAL_V ± CANAL_HALF、岸壁はその外の 1 列)。 */
    public static final int CANAL_V = 28, CANAL_HALF = 4, QUAY_N = CANAL_V - CANAL_HALF - 1, QUAY_S = CANAL_V + CANAL_HALF + 1;
    /** 運河の底(地面からの深さ)。 */
    private static final int BED = 8;
    /** 橋の中心の u(真ん中 = 送りの橋、半幅 MID_HALF。東西は石の橋、半幅 SIDE_HALF)。 */
    public static final int SIDE_BRIDGE = 46, MID_HALF = 3, SIDE_HALF = 2;
    /** 北岸の舟着き(岸壁を切って水面の 1 つ上へ下りる段)の u の範囲。 */
    private static final int[][] LANDINGS = {{-38, -34}, {34, 38}, {57, 59}};
    /** 広場(|u| ≤ SQ_U、SQ_N ≤ v ≤ SQ_S)。 */
    public static final int SQ_U = 17, SQ_N = -14, SQ_S = 11;
    /** 北岸の川沿いの遊歩道(PROM_N ≤ v < QUAY_N)。 */
    public static final int PROM_N = 17;
    /** 環の小路(|u| = LANE ± 1 と v = −LANE ± 1)。 */
    public static final int LANE = 46;
    /** 北の大通りが広場の脇道へ分かれる横道(v = CROSS ± 1)。 */
    private static final int CROSS = -42;
    /** 死者の街: 南岸の遊歩道(QUAY_S < v < NECRO_WALL)、白い塀(v = NECRO_WALL と |u| = NECRO_SIDE)、塀の門(真ん中と東西の橋の正面)。 */
    public static final int NECRO_WALL = 39, NECRO_SIDE = 56, NECRO_WALL_H = 4;
    /** 霊廟の通り: u に沿う通り(|u − a| ≤ 1。真ん中は |u| ≤ 2)と v に沿う通り。 */
    private static final int[] TOMB_AISLES_U = {-46, -24, 24, 46};
    private static final int[] TOMB_AISLES_V = {52, 66};

    private static final int SEED = WorldShape.SEED + 2900;

    public enum Kind { HOUSE, FACILITY, HALL, SOLD }

    /**
     * 家の型(依頼者の指示 2026-11-14: 参考画像の手法を借りて作り変え): 高床の木組み(石の 1 階・張り出した木組みの上の階)、運河の家(段々の破風と色の店先)、
     * 柱だけの大屋根、礼拝堂(バロックの正面と鐘楼)、ギルド(灯の塔の館)、赤い館(魔女の帽子の屋根)、宮殿の棟(腰折れの屋根)、石柱の館。
     */
    public enum Style { STILT, CANAL, HALL, CHAPEL, GUILD, GOTHIC, PALACE, BLOCKHOUSE }

    /** 建物: 壁の範囲 (u0, v0)〜(u1, v1)・壁の高さ h・扉の向き door(0 北・1 東・2 南・3 西)・棟の向き(true = u に沿う)・材の乱数。 */
    public record Building(String id, Kind kind, Style style, int u0, int v0, int u1, int v1, int h, int door, boolean ridgeU, int variant) {
        public boolean foot(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }

        boolean roof(int u, int v) {
            return u >= u0 - 2 && u <= u1 + 2 && v >= v0 - 2 && v <= v1 + 2;
        }

        /** 床の高さ(地面からの段数)。 */
        public int floor() {
            return style == Style.STILT ? 1 : 0;
        }

        public int[] center() {
            return new int[] {(u0 + u1) / 2, (v0 + v1) / 2};
        }

        public int[] doorCell() {
            int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
            return switch (door) {
                case 0 -> new int[] {mu, v0};
                case 1 -> new int[] {u1, mv};
                case 2 -> new int[] {mu, v1};
                default -> new int[] {u0, mv};
            };
        }

        /** 扉の前の列(高床の家はここに段)。 */
        public int[] front() {
            int[] c = doorCell();
            return new int[] {c[0] + (door == 1 ? 1 : door == 3 ? -1 : 0), c[1] + (door == 2 ? 1 : door == 0 ? -1 : 0)};
        }
    }

    /** 霊廟の型: 家族の霊廟(切妻)、組合の霊廟(幅 5・柱と碑)、縁石の墓(低い縁に土と花)、方尖塔。 */
    public enum TombType { FAMILY, SOCIETY, COPING, OBELISK }

    /** 霊廟: 範囲 (u0, v0)〜(u1, v1)・正面の向き(0 北・2 南)・材の乱数。中には入れない。 */
    public record Tomb(TombType type, int u0, int v0, int u1, int v1, int door, int variant) {
        boolean cell(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }
    }

    public static final List<Building> BUILDINGS = new ArrayList<>();
    public static final List<Tomb> TOMBS = new ArrayList<>();

    static {
        buildings();
        tombs();
    }

    private NoctiaLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 間取り

    private static Building rect(String id, Kind kind, Style style, int u0, int v0, int u1, int v1, int h, int door, int salt) {
        boolean ridgeU = door % 2 == 1;
        return new Building(id, kind, style, u0, v0, u1, v1, h, door, ridgeU, Noise.hash(salt, u0 * 31 + v0, SEED));
    }

    private static void buildings() {
        List<Building> b = BUILDINGS;
        // 施設(最初の町と同じ一式。区画は広場の四辺で役割分け): 北 = ギルド(灯の塔)、西 = 武器・防具・雑貨とその奥の鍛冶屋、
        // 東 = 鑑定・銀行・不動産、南 = 運河へ下りる取引所と舟の待合(柱だけの大屋根)、西の門の内 = 宿と貸し馬屋
        b.add(rect("guild", Kind.FACILITY, Style.GUILD, -12, -38, 12, -16, 7, 2, 1));
        b.add(rect("weapon", Kind.FACILITY, Style.CANAL, -31, -26, -20, -15, 9, 1, 2));
        b.add(rect("armor", Kind.FACILITY, Style.CANAL, -31, -12, -20, -4, 9, 1, 3));
        b.add(rect("general", Kind.FACILITY, Style.STILT, -31, 4, -21, 14, 7, 1, 4));
        b.add(rect("smith", Kind.FACILITY, Style.BLOCKHOUSE, -42, -26, -34, -12, 8, 3, 5));
        b.add(rect("identify", Kind.FACILITY, Style.GOTHIC, 20, -26, 31, -15, 8, 3, 6));
        b.add(rect("bank", Kind.FACILITY, Style.PALACE, 21, -12, 31, -4, 8, 3, 7));
        b.add(rect("realty", Kind.FACILITY, Style.STILT, 21, 4, 31, 14, 7, 3, 8));
        b.add(new Building("exchange", Kind.HALL, Style.HALL, -15, 12, -5, 20, 5, 2, true, 9));
        b.add(new Building("ferry_hall", Kind.HALL, Style.HALL, 5, 12, 15, 20, 5, 2, true, 10));
        b.add(rect("inn", Kind.FACILITY, Style.STILT, -72, 4, -56, 14, 9, 0, 11));
        b.add(rect("stable", Kind.FACILITY, Style.STILT, -72, -17, -58, -7, 6, 2, 12));
        // 死者の街: 葬送の礼拝堂(塀の奥。扉は北の真ん中の通りへ)、墓守の家
        b.add(new Building("chapel", Kind.FACILITY, Style.CHAPEL, -9, 60, 9, 80, 11, 0, false, 13));
        b.add(rect("keeper", Kind.FACILITY, Style.STILT, 8, 41, 16, 49, 6, 3, 14));
        // 売り家(地区ごとに 1 軒。印 = 扉の脇の柱と灯りと緑の札)
        b.add(rect("house_north", Kind.SOLD, Style.STILT, 6, -76, 17, -64, 9, 3, 15));
        b.add(rect("house_east", Kind.SOLD, Style.GOTHIC, 52, -16, 63, -5, 8, 2, 16));
        b.add(rect("house_canal", Kind.SOLD, Style.CANAL, 49, 7, 58, 15, 10, 2, 17));
        b.add(rect("house_west", Kind.SOLD, Style.STILT, -56, -40, -49, -31, 7, 1, 18));
        // 家並み: 先に川沿い(運河へ妻を向ける)、次に大通り、最後に環の小路
        row("row_q", true, -82, 82, 15, false, 2, 1.0);
        row("row_wn", true, -82, -48, -4, false, 2, 0.4);
        row("row_ws", true, -82, -48, 4, true, 0, 0.4);
        row("row_en", true, 34, 80, -4, false, 2, 0.4);
        row("row_es", true, 34, 80, 4, true, 0, 0.4);
        row("row_nw", false, -84, -48, -4, false, 1, 0.4);
        row("row_ne", false, -84, -48, 4, true, 3, 0.4);
        row("row_ln", true, -44, 44, -LANE - 3, false, 2, 0.3);
        row("row_ls", true, -44, 44, -LANE + 3, true, 0, 0.3);
        row("row_lwo", false, -44, 14, -LANE - 3, false, 1, 0.3);
        row("row_lwi", false, -44, 14, -LANE + 3, true, 3, 0.3);
        row("row_leo", false, -44, 14, LANE + 3, true, 3, 0.3);
        row("row_lei", false, -44, 14, LANE - 3, false, 1, 0.3);
        // 外れの埋め草: 残りの空き地に高床の家(扉は一番近い通りの向き)
        int n = 0;
        for (int gv = -80; gv <= 12; gv += 3) for (int gu = -80; gu <= 80; gu += 3) {
            int h = Noise.hash(gu, gv, SEED + 9);
            int w = 5 + Math.floorMod(h, 3), d = 6 + Math.floorMod(h >> 3, 3);
            int u0 = gu - w / 2 + Math.floorMod(h >> 5, 3) - 1, v0 = gv - d / 2 + Math.floorMod(h >> 7, 3) - 1;
            int door = nearestStreet(u0, v0, u0 + w - 1, v0 + d - 1);
            boolean canal = Noise.rand01(gu, gv, SEED + 10) < 0.25;
            Building fb = new Building("fill_" + n, Kind.HOUSE, canal ? Style.CANAL : Style.STILT, u0, v0, u0 + w - 1, v0 + d - 1,
                    canal ? 7 + Math.floorMod(h >> 9, 3) : 6 + Math.floorMod(h >> 9, 2), door, canal == (door % 2 == 1), h);
            if (fits(fb)) {
                BUILDINGS.add(fb);
                n++;
            }
        }
    }

    /** 扉の向き: 壁の真ん中から外へ見て、一番近い通りの向き(12 まで)。 */
    private static int nearestStreet(int u0, int v0, int u1, int v1) {
        int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2, best = 0, bestD = Integer.MAX_VALUE;
        int[][] from = {{mu, v0 - 1, 0, -1}, {u1 + 1, mv, 1, 0}, {mu, v1 + 1, 0, 1}, {u0 - 1, mv, -1, 0}};
        for (int dIdx = 0; dIdx < 4; dIdx++) {
            for (int k = 0; k <= 12; k++) {
                if (street(from[dIdx][0] + from[dIdx][2] * k, from[dIdx][1] + from[dIdx][3] * k)) {
                    if (k < bestD) {
                        bestD = k;
                        best = dIdx;
                    }
                    break;
                }
            }
        }
        return best;
    }

    /**
     * 通りに面した家並み: 通りの縁の線 line(alongU なら v、そうでなければ u)に正面を合わせ、from〜to に間口 5〜7 の家を 1 空けて並べる。
     * far = true なら線から +側へ奥行きを取る。canal = 運河の家の割合(残りは高床)。置けない所は飛ばす。
     */
    private static void row(String prefix, boolean alongU, int from, int to, int line, boolean far, int door, double canal) {
        int p = from, n = 0;
        while (p <= to) {
            int h = Noise.hash(p, line * 13 + prefix.hashCode(), SEED + 3);
            int w = 5 + Math.floorMod(h, 3), d = 7 + Math.floorMod(h >> 3, 3);
            boolean isCanal = Noise.rand01(p, line, SEED + 5 + prefix.length()) < canal;
            Style style = isCanal ? Style.CANAL : Style.STILT;
            int ht = isCanal ? 7 + Math.floorMod(h >> 6, 4) : 6 + Math.floorMod(h >> 6, 2);
            int a0 = p, a1 = p + w - 1, c0 = far ? line : line - d + 1, c1 = far ? line + d - 1 : line;
            int u0 = alongU ? a0 : c0, u1 = alongU ? a1 : c1, v0 = alongU ? c0 : a0, v1 = alongU ? c1 : a1;
            // 運河の家は妻を通りへ向ける(棟は通りに直角)、高床は棟を通りに沿わせる
            boolean ridgeU = isCanal ? !alongU : alongU;
            Building b = new Building(prefix + "_" + n, Kind.HOUSE, style, u0, v0, u1, v1, ht, door, ridgeU, h);
            if (fits(b)) {
                BUILDINGS.add(b);
                n++;
                p += w + 1;
            } else {
                p++;
            }
        }
    }

    /** 家を置けるか: 半径の中・通りや広場や運河に掛からない・ほかの建物から 2 空ける・扉の前が通れる。 */
    private static boolean fits(Building b) {
        for (int u = b.u0() - 1; u <= b.u1() + 1; u++) for (int v = b.v0() - 1; v <= b.v1() + 1; v++) {
            if (Math.hypot(u, v) > HOUSE_R) return false;
            if (v >= PROM_N) return false;
            if (reserved(u, v)) return false;
        }
        for (Building o : BUILDINGS) {
            if (b.u0() - 2 <= o.u1() && b.u1() + 2 >= o.u0() && b.v0() - 2 <= o.v1() && b.v1() + 2 >= o.v0()) return false;
        }
        int[] f = b.front();
        return !reserved(f[0], f[1]) || street(f[0], f[1]);
    }

    /** 建物を置けない列(通り・広場・運河・岸・貸し馬屋の放牧場)。 */
    private static boolean reserved(int u, int v) {
        return street(u, v) || paddock(u, v) || windmillZone(u, v) || v >= PROM_N;
    }

    /** 北岸の通り(広場・大通り・脇道・横道・環の小路・川沿いの遊歩道)。 */
    static boolean street(int u, int v) {
        if (v >= PROM_N && v < QUAY_N) return true;                                   // 川沿いの遊歩道
        if (v > PROM_N) return false;
        if (Math.abs(u) <= SQ_U && v >= SQ_N && v <= SQ_S) return true;               // 広場
        if (Math.abs(u) <= 2 && (v <= CROSS + 1 || v > SQ_S)) return true;            // 北の大通り(門から横道まで)・南の通り(広場から遊歩道)
        if (Math.abs(v - CROSS) <= 1 && Math.abs(u) <= SQ_U) return true;             // 横道
        if (Math.abs(u) >= SQ_U - 2 && Math.abs(u) <= SQ_U && v >= CROSS && v <= SQ_N) return true;   // 広場の脇道
        if (Math.abs(v) <= 2 && Math.abs(u) > SQ_U) return true;                     // 西の大通り・東の通り(どちらも門まで。東の門は半ば沈んだ村オリベへ)
        if (Math.abs(Math.abs(u) - LANE) <= 1 && v >= -LANE - 1 && v < PROM_N) return true;  // 環の小路(東西)
        return Math.abs(v + LANE) <= 1 && Math.abs(u) <= LANE + 1;                     // 環の小路(北)
    }

    /** 貸し馬屋の放牧場(柵で囲う)。 */
    private static boolean paddock(int u, int v) {
        return u >= -72 && u <= -58 && v >= -31 && v <= -21;
    }

    private static void tombs() {
        // 塀の内の区画: v の帯(北の列は北向き、南の列は南向き。背中合わせの間は 2 以上空ける)
        int[][] bands = {{NECRO_WALL + 2, TOMB_AISLES_V[0] - 2}, {TOMB_AISLES_V[0] + 2, TOMB_AISLES_V[1] - 2}, {TOMB_AISLES_V[1] + 2, 82}};
        int[][] segs = {{-NECRO_SIDE + 2, TOMB_AISLES_U[0] - 2}, {TOMB_AISLES_U[0] + 2, TOMB_AISLES_U[1] - 2}, {TOMB_AISLES_U[1] + 2, -4},
                {4, TOMB_AISLES_U[2] - 2}, {TOMB_AISLES_U[2] + 2, TOMB_AISLES_U[3] - 2}, {TOMB_AISLES_U[3] + 2, NECRO_SIDE - 2}};
        for (int[] band : bands) {
            int[][] rows = {{band[0], band[0] + 3, 0}, {band[1] - 3, band[1], 2}};
            for (int[] r : rows) {
                if (r[1] - r[0] != 3) continue;
                for (int[] s : segs) {
                    int u = s[0];
                    while (u <= s[1]) {
                        int h = Noise.hash(u, r[0], SEED + 41);
                        TombType t = switch (Math.floorMod(h, 9)) {
                            case 0, 1 -> TombType.SOCIETY;
                            case 2 -> TombType.COPING;
                            case 3 -> TombType.OBELISK;
                            default -> TombType.FAMILY;
                        };
                        int w = t == TombType.SOCIETY ? 5 : 3;
                        if (u + w - 1 > s[1]) {
                            t = TombType.FAMILY;
                            w = 3;
                        }
                        Tomb tomb = new Tomb(t, u, r[0], u + w - 1, r[1], r[2], h);
                        if (u + w - 1 <= s[1] && tombFits(tomb)) {
                            TOMBS.add(tomb);
                            u += w + 1;
                        } else {
                            u++;
                        }
                    }
                }
            }
        }
    }

    private static boolean tombFits(Tomb t) {
        for (int u = t.u0(); u <= t.u1(); u++) for (int v = t.v0(); v <= t.v1(); v++) {
            if (Math.hypot(u, v) > HOUSE_R) return false;
            if (cypress(u, v)) return false;
        }
        for (Building b : BUILDINGS) {
            if (!b.id().equals("chapel") && !b.id().equals("keeper")) continue;
            if (t.u0() - 2 <= b.u1() + 1 && t.u1() + 2 >= b.u0() - 1 && t.v0() - 2 <= b.v1() + 1 && t.v1() + 2 >= b.v0() - 1) return false;
        }
        // 正面の通りの列が円の中に収まる(行き止まりの霊廟を作らない)
        int fv = t.door() == 0 ? t.v0() - 1 : t.v1() + 1;
        return Math.hypot((t.u0() + t.u1()) / 2.0, fv) <= WALL_IN - 2;
    }

    /** 糸杉の場所(背中合わせの霊廟の間・礼拝堂の脇・南岸の遊歩道の縁)。 */
    private static boolean cypress(int u, int v) {
        int au = Math.abs(u);
        if ((v == 46 || v == 59) && (au == 12 || au == 35)) return true;
        if (v == 58 && au == 12) return true;
        return v == NECRO_WALL - 1 && au > 6 && au < 40 && au % 9 == 0;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState leaves(Block b) {
        return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), MUD = of(Blocks.MUD), GRAVEL = of(Blocks.GRAVEL),
            COARSE = of(Blocks.COARSE_DIRT), MOSS = of(Blocks.MOSS_BLOCK), GRASS = of(Blocks.GRASS_BLOCK),
            BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), CRACKED_BRICKS = of(Blocks.CRACKED_STONE_BRICKS),
            DEEP_BRICKS = of(Blocks.DEEPSLATE_BRICKS), DEEP_CRACKED = of(Blocks.CRACKED_DEEPSLATE_BRICKS), DEEP_TILES = of(Blocks.DEEPSLATE_TILES),
            DEEP_POLISHED = of(Blocks.POLISHED_DEEPSLATE), DEEP_COBBLE = of(Blocks.COBBLED_DEEPSLATE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE),
            CALCITE = of(Blocks.CALCITE), DIORITE = of(Blocks.POLISHED_DIORITE), ANDESITE = of(Blocks.POLISHED_ANDESITE),
            QUARTZ_PILLAR = of(Blocks.QUARTZ_PILLAR), CHISELED_QUARTZ = of(Blocks.CHISELED_QUARTZ_BLOCK), SMOOTH_QUARTZ = of(Blocks.SMOOTH_QUARTZ),
            WHITE_TERRA = of(Blocks.WHITE_TERRACOTTA), PINK_TERRA = of(Blocks.PINK_TERRACOTTA), GRAY_TERRA = of(Blocks.LIGHT_GRAY_TERRACOTTA),
            PACKED_MUD = of(Blocks.PACKED_MUD), MUD_BRICKS = of(Blocks.MUD_BRICKS), TUFF_BRICKS = of(Blocks.TUFF_BRICKS),
            DARK_PLANKS = of(Blocks.DARK_OAK_PLANKS), MANGROVE_PLANKS = of(Blocks.MANGROVE_PLANKS), SPRUCE_PLANKS = of(Blocks.SPRUCE_PLANKS),
            DARK_LOG = of(Blocks.DARK_OAK_LOG), STRIPPED_DARK = of(Blocks.STRIPPED_DARK_OAK_LOG), MANGROVE_LOG = of(Blocks.MANGROVE_LOG),
            SPRUCE_LOG = of(Blocks.SPRUCE_LOG), GLASS = of(Blocks.GLASS), BLUE_GLASS = of(Blocks.LIGHT_BLUE_STAINED_GLASS),
            IRON_BARS = of(Blocks.IRON_BARS), FENCE = of(Blocks.DARK_OAK_FENCE), WALL = of(Blocks.STONE_BRICK_WALL), WHITE_WALL = of(Blocks.DIORITE_WALL),
            LANTERN = of(Blocks.LANTERN), SOUL_LANTERN = of(Blocks.SOUL_LANTERN),
            HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            SOUL_HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            CYPRESS = leaves(Blocks.SPRUCE_LEAVES), WILLOW = leaves(Blocks.MANGROVE_LEAVES),
            ANVIL = of(Blocks.ANVIL), GRINDSTONE = of(Blocks.GRINDSTONE), CAULDRON = of(Blocks.CAULDRON), MAGMA = of(Blocks.MAGMA_BLOCK),
            AMETHYST = of(Blocks.AMETHYST_BLOCK), HAY = of(Blocks.HAY_BLOCK), PURPLE_WOOL = of(Blocks.PURPLE_WOOL), WHITE_WOOL = of(Blocks.WHITE_WOOL),
            GREEN_WOOL = of(Blocks.GREEN_WOOL), LILY = of(Blocks.LILY_PAD), ALLIUM = of(Blocks.ALLIUM), LILY_FLOWER = of(Blocks.LILY_OF_THE_VALLEY),
            BLACKSTONE = of(Blocks.POLISHED_BLACKSTONE_BRICKS), CHISELED_BLACK = of(Blocks.CHISELED_POLISHED_BLACKSTONE),
            DARK_SLAB = Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            DEEP_SLAB = Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            QUARTZ_SLAB = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            QUARTZ_TOP = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
            SPRUCE_TOP_SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
            BRICK_SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            COBBLE = of(Blocks.COBBLESTONE), RED_BRICKS = of(Blocks.BRICKS), GRANITE = of(Blocks.POLISHED_GRANITE), CORNICE = of(Blocks.POLISHED_ANDESITE),
            RED_TERRA = of(Blocks.RED_TERRACOTTA), RED_DARK = of(Blocks.RED_NETHER_BRICKS), GREEN_TERRA = of(Blocks.GREEN_TERRACOTTA), CYAN_TERRA = of(Blocks.CYAN_TERRACOTTA),
            SAND = of(Blocks.SMOOTH_SANDSTONE), CUT_SAND = of(Blocks.CUT_SANDSTONE), CHISELED_SAND = of(Blocks.CHISELED_SANDSTONE), GOLD = of(Blocks.GOLD_BLOCK),
            FROGLIGHT = of(Blocks.OCHRE_FROGLIGHT), LIGHTNING_ROD = of(Blocks.LIGHTNING_ROD), AZALEA_BUSH = of(Blocks.AZALEA), FLOWER_BUSH = of(Blocks.FLOWERING_AZALEA),
            STRIPPED_SPRUCE = of(Blocks.STRIPPED_SPRUCE_LOG), BLACK_WALL = of(Blocks.POLISHED_BLACKSTONE_BRICK_WALL), TUFF = of(Blocks.TUFF),
            BIRCH_PLANKS = of(Blocks.BIRCH_PLANKS), STONE = of(Blocks.STONE), OXI = of(Blocks.OXIDIZED_CUT_COPPER),
            OXI_SLAB = Blocks.OXIDIZED_CUT_COPPER_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            CANDLES = Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 3).setValue(net.minecraft.world.level.block.CandleBlock.LIT, true);

    /** 家ごとに選ぶ材: 柱、漆喰、石の 1 階、運河の家の正面の色・店先の色・脇の壁。 */
    private static final BlockState[] TIMBER_POSTS = {DARK_LOG, STRIPPED_DARK, SPRUCE_LOG, STRIPPED_SPRUCE};
    private static final BlockState[] PLASTERS = {CALCITE, WHITE_TERRA, BIRCH_PLANKS, CALCITE, PACKED_MUD, SAND};
    private static final BlockState[] STONES = {BRICKS, COBBLE, MOSSY_BRICKS, STONE, DEEP_COBBLE, TUFF_BRICKS};
    private static final BlockState[] FACADES = {CALCITE, WHITE_TERRA, SAND, PINK_TERRA, CYAN_TERRA, RED_BRICKS, CALCITE, WHITE_TERRA};
    private static final BlockState[] SHOPFRONTS = {RED_TERRA, GREEN_TERRA, CYAN_TERRA, DARK_PLANKS, RED_TERRA, GREEN_TERRA};
    private static final BlockState[] SIDES = {RED_BRICKS, MUD_BRICKS, TUFF_BRICKS, BRICKS};

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.MUD, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.MOSS_BLOCK, Blocks.GRASS_BLOCK,
            Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS,
            Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.MOSSY_COBBLESTONE, Blocks.CALCITE, Blocks.POLISHED_DIORITE,
            Blocks.POLISHED_ANDESITE, Blocks.QUARTZ_PILLAR, Blocks.CHISELED_QUARTZ_BLOCK, Blocks.SMOOTH_QUARTZ, Blocks.WHITE_TERRACOTTA, Blocks.PINK_TERRACOTTA,
            Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.TUFF_BRICKS, Blocks.DARK_OAK_PLANKS, Blocks.MANGROVE_PLANKS,
            Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.MANGROVE_LOG, Blocks.SPRUCE_LOG, Blocks.GLASS,
            Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.IRON_BARS, Blocks.DARK_OAK_FENCE, Blocks.STONE_BRICK_WALL, Blocks.DIORITE_WALL, Blocks.LANTERN,
            Blocks.SOUL_LANTERN, Blocks.SPRUCE_LEAVES, Blocks.MANGROVE_LEAVES, Blocks.ANVIL, Blocks.GRINDSTONE, Blocks.CAULDRON, Blocks.MAGMA_BLOCK,
            Blocks.AMETHYST_BLOCK, Blocks.HAY_BLOCK, Blocks.PURPLE_WOOL, Blocks.WHITE_WOOL, Blocks.GREEN_WOOL, Blocks.LILY_PAD, Blocks.ALLIUM,
            Blocks.LILY_OF_THE_VALLEY, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CHISELED_POLISHED_BLACKSTONE, Blocks.DARK_OAK_SLAB, Blocks.DEEPSLATE_TILE_SLAB,
            Blocks.SMOOTH_QUARTZ_SLAB, Blocks.DARK_OAK_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.MANGROVE_STAIRS, Blocks.MUD_BRICK_STAIRS,
            Blocks.SPRUCE_STAIRS, Blocks.STONE_BRICK_STAIRS, Blocks.POLISHED_DIORITE_STAIRS, Blocks.DARK_OAK_DOOR, Blocks.MANGROVE_DOOR, Blocks.SPRUCE_DOOR,
            Blocks.SPRUCE_SLAB, Blocks.STONE_BRICK_SLAB, Blocks.COBBLESTONE, Blocks.BRICKS, Blocks.POLISHED_GRANITE, Blocks.POLISHED_GRANITE_STAIRS,
            Blocks.RED_TERRACOTTA, Blocks.RED_NETHER_BRICKS, Blocks.GREEN_TERRACOTTA, Blocks.CYAN_TERRACOTTA, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE,
            Blocks.CHISELED_SANDSTONE, Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.GOLD_BLOCK, Blocks.OCHRE_FROGLIGHT, Blocks.LIGHTNING_ROD, Blocks.AZALEA,
            Blocks.FLOWERING_AZALEA, Blocks.STRIPPED_SPRUCE_LOG, Blocks.POLISHED_BLACKSTONE_BRICK_WALL, Blocks.TUFF, Blocks.BIRCH_PLANKS, Blocks.STONE,
            Blocks.CANDLE, Blocks.OXIDIZED_CUT_COPPER, Blocks.OXIDIZED_CUT_COPPER_STAIRS, Blocks.OXIDIZED_CUT_COPPER_SLAB, Blocks.DEEPSLATE_BRICK_STAIRS);

    private static BlockState stair(Block b, Direction facing, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState log(BlockState s, Direction.Axis axis) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, axis) : s;
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static Direction dir(int door) {
        return switch (door) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ。真ん中の広場と転移地点は、この後に WorldShape が描く)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 52); i++) col[i] = AIR;
        double r = Math.hypot(u, v);
        if (r >= WALL_OUT) {
            outside(x, z, u, v, col, g);
            return;
        }
        if (r >= WALL_IN) {
            wall(x, z, u, v, col, g);
            return;
        }
        if (Math.abs(v - CANAL_V) <= CANAL_HALF + 1) {
            canal(x, z, u, v, col, g);
            return;
        }
        ground(x, z, u, v, col, g);
        if (landingStep(u, v, col, g)) return;
        if (v > QUAY_S) {
            necropolis(x, z, u, v, col, g);
            return;
        }
        boolean inside = false;
        for (Building b : BUILDINGS) if (b.roof(u, v)) building(b, u, v, col, g);
        for (Building b : BUILDINGS) {
            if (!b.foot(u, v)) continue;
            inside = true;
            if (b.kind() == Kind.HALL) TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g + b.floor());   // 作り直し 2026-11-19
            if (b.kind() == Kind.HALL || u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1()) continue;
            TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), role(b), SEED + 50, u, v, col, g + b.floor());
            TownDetail.furnishSmall(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), null, u, v, col, g + b.floor());   // 作り直し 2026-11-19: 足しと灯り
            TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g + b.floor());
        }
        if (inside) return;
        for (Building b : BUILDINGS) if (b.roof(u, v)) return;
        if (windmill(u, v, col, g)) return;
        if (paddock(u, v)) {
            boolean edge = u == -72 || u == -58 || v == -31 || v == -21;
            if (edge && !(v == -21 && Math.abs(u + 65) <= 1)) col[g + 1] = FENCE;
            else if (!edge && Noise.rand01(u, v, SEED + 61) < 0.05) col[g + 1] = HAY;
            return;
        }
        if (lamp(u, v)) {
            // 背の高い黒石の柱、上に蛙の灯りと笠
            col[g + 1] = BLACKSTONE;
            for (int i = g + 2; i <= g + 4; i++) col[i] = BLACK_WALL;
            col[g + 5] = FROGLIGHT;
            col[g + 6] = DEEP_SLAB;
            return;
        }
        if (willow(u, v, col, g)) return;
        Detail.PROPS.draw(u, v, col, g);
    }

    /** 部屋の役目(施設は名前で。通りの家は 4 軒に 1 軒が店)。 */
    private static TownDetail.Role role(Building b) {
        return switch (b.id()) {
            case "guild" -> TownDetail.Role.GUILD;
            case "inn" -> TownDetail.Role.INN;
            case "weapon", "armor", "general", "identify", "realty" -> TownDetail.Role.SHOP;
            case "bank" -> TownDetail.Role.BANK;
            case "smith" -> TownDetail.Role.SMITH;
            default -> b.id().startsWith("row") && Math.floorMod(b.variant() >> 9, 4) == 0 ? TownDetail.Role.SHOP : TownDetail.Role.HOUSE;
        };
    }

    // ---- 地面・通り・灯り

    private static void ground(int x, int z, int u, int v, BlockState[] col, int g) {
        if (v > QUAY_S) {
            // 南岸: 遊歩道は深層岩の石畳、塀の内は砂利と粗い土と苔のまだら、通りは白い石
            if (v < NECRO_WALL) {
                double q = Noise.rand01(x, z, SEED + 71);
                col[g] = q < 0.35 ? DEEP_COBBLE : q < 0.7 ? DEEP_BRICKS : q < 0.85 ? DEEP_CRACKED : MOSSY_COBBLE;
                return;
            }
            if (Math.abs(u) <= 2) {
                col[g] = Math.abs(u) == 2 ? CALCITE : Noise.rand01(x, z, SEED + 72) < 0.8 ? DIORITE : CALCITE;
                return;
            }
            if (aisle(u, v)) {
                double q = Noise.rand01(x, z, SEED + 73);
                col[g] = q < 0.6 ? GRAVEL : q < 0.85 ? PACKED_MUD : COARSE;
                return;
            }
            double q = Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 74);
            col[g] = q < 0.4 ? COARSE : q < 0.62 ? GRAVEL : q < 0.75 ? MOSS : GRASS;
            return;
        }
        if (Math.abs(u) <= SQ_U && v >= SQ_N && v <= SQ_S) {
            boolean border = Math.abs(u) == SQ_U || v == SQ_N || v == SQ_S;
            col[g] = border ? DEEP_POLISHED : checker(u, v);
            return;
        }
        if (v >= PROM_N) {
            col[g] = v == PROM_N ? DEEP_POLISHED : nightStones(x, z);
            if (v > PROM_N && Noise.rand01(x, z, SEED + 77) < 0.012) col[g + 1] = CANDLES;
            return;
        }
        if (street(u, v)) {
            boolean lane = Math.abs(Math.abs(u) - LANE) <= 1 || Math.abs(v + LANE) <= 1;
            col[g] = lane ? TownDetail.path(x, z, SEED + 77) : TownDetail.cobble(x, z, SEED + 78);
            return;
        }
        col[g] = TownDetail.grass(x, z, SEED + 79);
    }

    /** 広場の市松: 白い石の目地(4 つおき)の中を灰色の石のまだらで埋める。 */
    private static BlockState checker(int u, int v) {
        if (Math.floorMod(u, 4) == 0 || Math.floorMod(v, 4) == 0) return Math.floorMod(u, 4) == 0 && Math.floorMod(v, 4) == 0 ? CALCITE : DIORITE;
        double q = Noise.rand01(u / 4 * 7 + 1, v / 4 * 13 + 3, SEED + 75);
        return q < 0.4 ? ANDESITE : q < 0.7 ? STONE : q < 0.9 ? TUFF : CORNICE;
    }

    /** 川沿いの夜の石畳: 暗い石の大小の継ぎ接ぎ、ところどころ木の板と色の石。 */
    private static BlockState nightStones(int x, int z) {
        double cell = Noise.rand01(x >> 1, z >> 1, SEED + 78), q = Noise.rand01(x, z, SEED + 79);
        if (q < 0.03) return CYAN_TERRA;
        if (q < 0.05) return PINK_TERRA;
        if (cell < 0.25) return DEEP_TILES;
        if (cell < 0.45) return BLACKSTONE;
        if (cell < 0.6) return TUFF_BRICKS;
        if (cell < 0.72) return DEEP_BRICKS;
        if (cell < 0.82) return SPRUCE_PLANKS;
        return q < 0.5 ? DEEP_COBBLE : ANDESITE;
    }

    /** 死者の街の通り(u・v に沿う通りと、塀と遊歩道の際の 1 列)。 */
    private static boolean aisle(int u, int v) {
        if (v == NECRO_WALL + 1 || Math.abs(u) == NECRO_SIDE - 1) return true;
        for (int a : TOMB_AISLES_U) if (Math.abs(u - a) <= 1) return true;
        for (int a : TOMB_AISLES_V) if (Math.abs(v - a) <= 1) return true;
        return false;
    }

    /** 生者の側の街灯(大通りと遊歩道の脇)。 */
    private static boolean lamp(int u, int v) {
        if (v == PROM_N && Math.floorMod(u, 10) == 5 && !bridgeEnd(u)) return true;
        if (Math.abs(u) == 3 && v < CROSS - 1 && Math.floorMod(v, 10) == 0) return true;
        if (Math.abs(v) == 3 && u < -SQ_U - 2 && Math.floorMod(u, 10) == 0) return true;
        return Math.abs(u) == SQ_U + 1 && (v == SQ_N || v == SQ_S - 1);
    }

    private static boolean bridgeEnd(int u) {
        return Math.abs(u) <= MID_HALF + 1 || Math.abs(Math.abs(u) - SIDE_BRIDGE) <= SIDE_HALF + 1;
    }

    /** 柳の幹の場所(遊歩道の上)。 */
    private static final int[][] WILLOWS = {{-26, PROM_N + 2}, {26, PROM_N + 2}, {-64, PROM_N + 2}, {70, PROM_N + 2}};

    /** 柳(遊歩道に数本。垂れた葉)。 */
    private static boolean willow(int u, int v, BlockState[] col, int g) {
        for (int[] w : WILLOWS) {
            int du = u - w[0], dv = v - w[1];
            if (Math.abs(du) > 3 || Math.abs(dv) > 3) continue;
            if (du == 0 && dv == 0) {
                for (int i = 1; i <= 6; i++) col[g + i] = MANGROVE_LOG;
                for (int i = 7; i <= 8; i++) col[g + i] = WILLOW;
                return true;
            }
            int d = Math.abs(du) + Math.abs(dv);
            if (d <= 4) {
                col[g + 7] = WILLOW;
                if (d <= 2) col[g + 8] = WILLOW;
                if (d >= 3 && Noise.rand01(u * 7 + w[0], v * 5 + w[1], SEED + 81) < 0.6) {
                    int len = 1 + (int) (Noise.rand01(u, v, SEED + 82) * 3);
                    for (int i = 0; i < len; i++) col[g + 6 - i] = WILLOW;
                }
            }
            return false;
        }
        return false;
    }

    /** 通りと裏庭の物。Handcrafted のブロックを引くので、描く時に初めて作る。 */
    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        // 遊歩道の脇: 腰掛けと木箱(舟荷)と鉢
        TownDetail.Type[] side = {TownDetail.Type.BENCH, TownDetail.Type.CRATES, TownDetail.Type.PLANTER, TownDetail.Type.BENCH};
        for (int u = -78; u <= 78; u += 9) {
            if (bridgeEnd(u) || Math.abs(u) <= SQ_U) continue;
            int h = Noise.hash(u, 7, SEED + 60);
            p.add(new TownDetail.Prop(side[Math.floorMod(h, side.length)], u, PROM_N + 1, 2, h >> 3));
        }
        // 広場: 掲示板と井戸と腰掛け
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, -10, -9, 2, 1));
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, 11, -8, 0, 2));
        p.add(new TownDetail.Prop(TownDetail.Type.BENCH, -11, 6, 1, 3));
        p.add(new TownDetail.Prop(TownDetail.Type.BENCH, 11, 6, 3, 4));
        p.add(new TownDetail.Prop(TownDetail.Type.STONE_LANTERN, -9, 9, 0, 5));
        p.add(new TownDetail.Prop(TownDetail.Type.STONE_LANTERN, 9, 9, 0, 6));
        // 空き地(家の裏と脇): 網の干し場・魚の干し棚・薪・物干し・小屋・花
        TownDetail.Type[] kinds = {TownDetail.Type.NET_RACK, TownDetail.Type.FISH_RACK, TownDetail.Type.WOODPILE, TownDetail.Type.LAUNDRY,
                TownDetail.Type.SHED, TownDetail.Type.FLOWERS, TownDetail.Type.GARDEN, TownDetail.Type.CRATES};
        TownDetail.fill(p, (int) HOUSE_R, 6, SEED + 63, NoctiaLayout::free, kinds);
        return p;
    }

    /** 物を置いてよい空き地(北岸の通りでも建物でも放牧場でも柳でもない所)。 */
    private static boolean free(int u, int v) {
        if (v >= PROM_N - 1 || Math.hypot(u, v) > HOUSE_R) return false;
        if (street(u, v) || paddock(u, v) || lamp(u, v)) return false;
        for (Building b : BUILDINGS) if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
        for (int[] w : WILLOWS) if (Math.abs(u - w[0]) <= 4 && Math.abs(v - w[1]) <= 4) return false;
        return true;
    }

    // ---- 外周

    private static boolean gate(int u, int v) {
        return (Math.abs(u) <= GATE_HALF && v < 0) || (Math.abs(v) <= GATE_HALF && u != 0);
    }

    private static void outside(int x, int z, int u, int v, BlockState[] col, int g) {
        col[g] = gate(u, v) ? TownDetail.path(x, z, SEED + 80) : TownDetail.grass(x, z, SEED + 79);
    }

    private static void wall(int x, int z, int u, int v, BlockState[] col, int g) {
        boolean water = Math.abs(v - CANAL_V) <= CANAL_HALF;
        int bottom = water ? g - BED : g;
        if (gate(u, v)) {
            col[g] = TownDetail.cobble(x, z, SEED + 78);
            col[g + GATE_H + 1] = DEEP_BRICKS;
            col[g + GATE_H + 2] = DEEP_TILES;
            return;
        }
        // 門の両脇の塔(門の真ん中から 3〜6)
        int side = v < 0 && Math.abs(u) <= 6 ? Math.abs(u) : u < 0 && Math.abs(v) <= 6 ? Math.abs(v) : 0;
        int top = side >= 3 ? WALL_H + 4 : WALL_H;
        for (int i = bottom; i <= g + top; i++) {
            double q = Noise.rand01(x * 3 + i, z, SEED + 83);
            col[i] = q < 0.6 ? DEEP_BRICKS : q < 0.8 ? DEEP_CRACKED : q < 0.92 ? DEEP_COBBLE : MOSSY_COBBLE;
        }
        // 一つおきの狭間、塔の上の灯り
        boolean outer = Math.hypot(u, v) >= WALL_OUT - 1;
        if (outer && Math.floorMod(u + v, 2) == 0) col[g + top + 1] = DEEP_BRICKS;
        if (side == 4 && !outer) col[g + top + 1] = LANTERN;
        // 運河の水門(格子)
        if (water && !outer) for (int i = g - 3; i <= g; i++) col[i] = IRON_BARS;
    }

    // ---- 運河・岸壁・橋・舟着き

    private static boolean landing(int u) {
        for (int[] l : LANDINGS) if (u >= l[0] && u <= l[1]) return true;
        return false;
    }

    private static void canal(int x, int z, int u, int v, BlockState[] col, int g) {
        boolean mid = Math.abs(u) <= MID_HALF, side = Math.abs(Math.abs(u) - SIDE_BRIDGE) <= SIDE_HALF;
        boolean quay = v == QUAY_N || v == QUAY_S;
        col[g - BED] = MUD;
        if (quay) {
            boolean north = v == QUAY_N;
            for (int i = g - BED + 1; i <= g; i++) {
                double q = Noise.rand01(x, z * 7 + i, SEED + 85);
                col[i] = north ? (q < 0.7 ? BRICKS : q < 0.85 ? MOSSY_BRICKS : CRACKED_BRICKS) : (q < 0.75 ? DIORITE : CALCITE);
            }
            if (north && landing(u)) {
                // 舟着きの段の一番下(水面の 1 つ上)
                for (int i = g - 2; i <= g; i++) col[i] = AIR;
                return;
            }
            if (!mid && !side) {
                col[g + 1] = north ? BLACK_WALL : WHITE_WALL;
                int run = Math.floorMod(Math.floorDiv(u, 5), 3);
                col[g + 2] = north ? (run == 0 ? CYAN_TERRA : run == 1 ? CALCITE : SAND) : CALCITE;
                if (Math.floorMod(u, 10) == 0) {
                    col[g + 1] = north ? BLACKSTONE : DIORITE;
                    col[g + 2] = north ? BLACKSTONE : DIORITE;
                    col[g + 3] = north ? DEEP_SLAB : QUARTZ_SLAB;
                }
            }
            else if (mid) bridgeMid(u, v, col, g);
            else bridgeSide(u, v, col, g);
            if (!mid && !side && !north && Math.floorMod(u, 12) == 6) col[g + 3] = SOUL_LANTERN;
            return;
        }
        for (int i = g - BED + 1; i <= WorldShape.SEA - WorldShape.MIN_Y; i++) col[i] = WATER;
        for (int i = WorldShape.SEA - WorldShape.MIN_Y + 1; i <= g; i++) col[i] = AIR;
        if (mid) {
            bridgeMid(u, v, col, g);
            return;
        }
        if (side) {
            bridgeSide(u, v, col, g);
            return;
        }
        int top = WorldShape.SEA - WorldShape.MIN_Y;
        waterWheel(u, v, col);
        // 舟着きに繋いだ弔いの舟(黒い板の舟、舳先に魂の灯り)
        for (int[] l : LANDINGS) {
            if (u >= l[0] - 1 && u <= l[1] + 1 && (v == QUAY_N + 2 || v == QUAY_N + 3)) {
                col[top + 1] = DARK_SLAB;
                if (u == l[1] + 1 && v == QUAY_N + 2) {
                    col[top + 2] = FENCE;
                    col[top + 3] = SOUL_LANTERN;
                }
                return;
            }
        }
        // 岸の睡蓮(まばら)
        if ((v == QUAY_N + 1 || v == QUAY_S - 1) && Noise.rand01(x, z, SEED + 87) < 0.08) col[top + 1] = LILY;
    }

    /** 送りの橋(屋根付き。柱と梁は濃い樫、屋根は深層岩の瓦、魂の灯りを吊るす)。 */
    private static void bridgeMid(int u, int v, BlockState[] col, int g) {
        int au = Math.abs(u);
        col[g] = au == MID_HALF ? DARK_LOG : DARK_PLANKS;
        arch(v, col, g, DEEP_BRICKS, Blocks.STONE_BRICK_STAIRS);
        boolean post = au == MID_HALF && (v == QUAY_N || v == CANAL_V || v == QUAY_S);
        if (post) for (int i = g + 1; i <= g + 4; i++) col[i] = DARK_LOG;
        else if (au == MID_HALF) col[g + 1] = FENCE;
        if (v == QUAY_N || v == CANAL_V || v == QUAY_S) col[g + 4] = log(DARK_LOG, Direction.Axis.X);
        roofOver(u, col, g + 4, MID_HALF + 1);
        if (u == 0 && (v == CANAL_V - 2 || v == CANAL_V + 2)) col[g + 4 + MID_HALF + 1 - 1] = SOUL_HANG;
    }

    /** 石の橋(低い欄干)。 */
    private static void bridgeSide(int u, int v, BlockState[] col, int g) {
        int du = Math.abs(Math.abs(u) - SIDE_BRIDGE);
        col[g] = BRICKS;
        arch(v, col, g, BRICKS, Blocks.STONE_BRICK_STAIRS);
        if (du == SIDE_HALF) col[g + 1] = v == CANAL_V ? BRICKS : WALL;
        if (du == SIDE_HALF && v == CANAL_V) col[g + 2] = u < 0 ? LANTERN : SOUL_LANTERN;
    }

    /** 橋の下の拱(岸の際だけ厚く)。 */
    private static void arch(int v, BlockState[] col, int g, BlockState body, Block stairs) {
        int d = Math.min(Math.abs(v - QUAY_N), Math.abs(v - QUAY_S));
        if (d == 1) {
            col[g - 1] = body;
            col[g - 2] = stair(stairs, v < CANAL_V ? Direction.NORTH : Direction.SOUTH, true);
        } else if (d == 2) {
            col[g - 1] = stair(stairs, v < CANAL_V ? Direction.NORTH : Direction.SOUTH, true);
        }
    }

    /** 切妻の屋根の一列(u の幅 half の両側から棟へ。base = 軒の高さ)。 */
    private static void roofOver(int u, BlockState[] col, int base, int half) {
        int e = half - Math.abs(u);
        if (e < 0) return;
        if (u == 0) {
            col[base + half] = DEEP_TILES;
            return;
        }
        col[base + e] = stair(Blocks.DEEPSLATE_TILE_STAIRS, u < 0 ? Direction.EAST : Direction.WEST, false);
    }

    /** 遊歩道から舟着きへ下りる段(遊歩道の南の 2 列)。 */
    private static boolean landingStep(int u, int v, BlockState[] col, int g) {
        if (!landing(u) || v < QUAY_N - 2 || v >= QUAY_N) return false;
        int down = v - (QUAY_N - 3);
        col[g] = AIR;
        col[g - down] = stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, false);
        for (int i = g - down + 1; i <= g; i++) col[i] = AIR;
        return true;
    }

    // ---- 建物(依頼者の指示 2026-11-14: 参考画像の形・材・飾りの手法を借りて作り変え。ブロック単位の写しはしない)

    /** 家ごとの屋根と扉(高床の家)。 */
    private record Mat(Block roof, BlockState roofBody, Block door) {}

    private static final java.util.Map<String, Mat> MATS = new java.util.concurrent.ConcurrentHashMap<>();

    private static Mat m(Building b) {
        return MATS.computeIfAbsent(b.id(), k -> {
            Block[] roofs = {Blocks.DEEPSLATE_TILE_STAIRS, Blocks.POLISHED_GRANITE_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.MUD_BRICK_STAIRS, Blocks.DARK_OAK_STAIRS};
            BlockState[] bodies = {DEEP_TILES, GRANITE, SPRUCE_PLANKS, DEEP_TILES, MUD_BRICKS, DARK_PLANKS};
            Block[] doors = {Blocks.DARK_OAK_DOOR, Blocks.MANGROVE_DOOR, Blocks.SPRUCE_DOOR};
            int ri = pick(b, 7, roofs.length);
            return new Mat(roofs[ri], bodies[ri], doors[pick(b, 13, doors.length)]);
        });
    }

    private static boolean bit(Building b, int n) {
        return ((b.variant() >> n) & 1) == 1;
    }

    private static int pick(Building b, int shift, int n) {
        return Math.floorMod(b.variant() >> shift, n);
    }

    private static void building(Building b, int u, int v, BlockState[] col, int g) {
        switch (b.style()) {
            case HALL -> {
                boolean foot = b.foot(u, v);
                boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
                boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
                int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
                hall(b, u, v, foot, edge, corner, along, col, g);
                gable(u, v, col, g + b.h(), b.u0(), b.v0(), b.u1(), b.v1(), b.ridgeU(), 1, 1, Blocks.DEEPSLATE_TILE_STAIRS, DEEP_TILES, null, 0);
            }
            case STILT -> timber(b, u, v, col, g);
            case CANAL -> flemish(b, u, v, col, g);
            case GUILD -> guild(b, u, v, col, g);
            case CHAPEL -> chapel(b, u, v, col, g);
            case GOTHIC -> gothic(b, u, v, col, g);
            case PALACE -> palace(b, u, v, col, g);
            case BLOCKHOUSE -> blockhouse(b, u, v, col, g);
        }
        if (b.foot(u, v) && !(u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1())) interior(b, u, v, col, g + b.floor());
        doorStep(b, u, v, col, g);
    }

    private static boolean door(Building b, int u, int v) {
        int[] c = b.doorCell();
        return u == c[0] && v == c[1];
    }

    private static boolean onEdge(Building b, int u, int v) {
        return b.foot(u, v) && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
    }

    private static boolean isCorner(Building b, int u, int v) {
        return (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
    }

    private static int along(Building b, int u, int v) {
        return (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
    }

    private static Direction.Axis run(Building b, int v) {
        return (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z;
    }

    /** 扉の段(床の高い家)と、扉の脇の灯り・施設の印・売り家の札。 */
    private static void doorStep(Building b, int u, int v, BlockState[] col, int g) {
        if (b.style() == Style.HALL || b.style() == Style.CHAPEL) return;
        int[] fr = b.front();
        if (u == fr[0] && v == fr[1]) {
            if (b.floor() > 0) col[g + 1] = stair(Blocks.STONE_BRICK_STAIRS, dir(b.door()).getOpposite(), false);
            return;
        }
        int su = fr[0] + (b.door() % 2 == 0 ? 2 : 0), sv = fr[1] + (b.door() % 2 == 1 ? 2 : 0);
        int ou = fr[0] - (b.door() % 2 == 0 ? 2 : 0), ov = fr[1] - (b.door() % 2 == 1 ? 2 : 0);
        if (u == su && v == sv) {
            int y = b.style() == Style.STILT ? g + b.floor() + 3 : g + 4;
            if (col[y].isAir()) col[y] = HANG;
            return;
        }
        if (u != ou || v != ov) return;
        if (b.kind() == Kind.SOLD) {
            col[g + 1] = DARK_LOG;
            col[g + 2] = FENCE;
            col[g + 3] = GREEN_WOOL;
            col[g + 4] = LANTERN;
            return;
        }
        switch (b.id()) {
            case "weapon" -> col[g + 1] = ANVIL;
            case "armor" -> col[g + 1] = GRINDSTONE;
            case "smith" -> col[g + 1] = CAULDRON;
            default -> {
            }
        }
    }

    // -- 切妻と寄棟(屋根の一列)

    /**
     * 切妻の一列: 壁の範囲 (ru0, rv0)〜(ru1, rv1)、棟の向き ridgeU、勾配 pitch(1 列で上る段)、軒の張り出し ov。
     * 軒の高さは base(張り出しが 2 なら 1 段下がる)。fill が null でなければ妻(棟の向きの両端の壁の面)を埋める。
     * cut = −1 なら棟の向きの手前の端(a0)より外、+1 なら奥の端(a1)より外は描かない(段々の破風の家)。描いた屋根の高さを返す(無ければ −1)。
     */
    private static int gable(int u, int v, BlockState[] col, int base, int ru0, int rv0, int ru1, int rv1, boolean ridgeU, int pitch, int ov,
            Block stairs, BlockState body, BlockState fill, int cut) {
        int c = ridgeU ? v : u, a = ridgeU ? u : v;
        int c0 = (ridgeU ? rv0 : ru0) - ov, c1 = (ridgeU ? rv1 : ru1) + ov, a0 = ridgeU ? ru0 : rv0, a1 = ridgeU ? ru1 : rv1;
        if (c < c0 || c > c1 || a < a0 - ov || a > a1 + ov) return -1;
        if ((cut < 0 && a < a0) || (cut > 0 && a > a1)) return -1;
        int e = Math.min(c - c0, c1 - c), w = c1 - c0 + 1;
        int y = base + (e - (ov - 1)) * pitch;
        boolean ridge = w % 2 == 1 && e == w / 2;
        if (ridge) {
            for (int k = 0; k < pitch; k++) col[y - k] = body;
        } else {
            Direction up = ridgeU ? (c - c0 < c1 - c ? Direction.SOUTH : Direction.NORTH) : (c - c0 < c1 - c ? Direction.EAST : Direction.WEST);
            col[y] = stair(stairs, up, false);
            for (int k = 1; k < pitch; k++) col[y - k] = body;
        }
        if (fill != null && (a == a0 || a == a1) && c >= c0 + ov && c <= c1 - ov) for (int i = base + 1; i <= y - pitch; i++) col[i] = fill;
        return y;
    }

    /** 寄棟の形: 0 = 勾配 1、1 = 腰折れ(下 2 列は急、上は平ら)、2 = 魔女の帽子(軒は緩く、上は 3 段ずつ)。 */
    private static int hipRise(int e, int shape) {
        return switch (shape) {
            case 1 -> Math.min(e, 2) * 2 + (e > 2 ? 1 : 0);
            case 2 -> e <= 1 ? e : 1 + (e - 1) * 3;
            default -> e;
        };
    }

    /** 寄棟の一列(四方の軒から上る)。描いた屋根の高さを返す(無ければ −1)。 */
    private static int hip(int u, int v, BlockState[] col, int base, int ru0, int rv0, int ru1, int rv1, int ov, int shape, Block stairs, BlockState body, BlockState flat) {
        int x0 = ru0 - ov, x1 = ru1 + ov, z0 = rv0 - ov, z1 = rv1 + ov;
        if (u < x0 || u > x1 || v < z0 || v > z1) return -1;
        int dw = u - x0, de = x1 - u, dn = v - z0, ds = z1 - v;
        int e = Math.min(Math.min(dw, de), Math.min(dn, ds));
        int maxE = Math.min((x1 - x0) / 2, (z1 - z0) / 2);
        int le = e - (ov - 1), y = base + (le < 0 ? -1 : hipRise(le, shape));
        int prev = le - 1 < 0 ? -1 : hipRise(le - 1, shape);
        int step = Math.max(1, (base + (le < 0 ? -1 : hipRise(le, shape))) - (base + prev));
        if (e >= maxE || (shape == 1 && le > 2)) {
            col[y] = shape == 1 ? flat : body;
            for (int k = 1; k < step && le >= 0; k++) col[y - k] = body;
            return y;
        }
        Direction up = e == dw ? Direction.EAST : e == de ? Direction.WEST : e == dn ? Direction.SOUTH : Direction.NORTH;
        col[y] = stair(stairs, up, false);
        for (int k = 1; k < step && le >= 0; k++) col[y - k] = body;
        return y;
    }

    // -- 高床の木組みの家: 石の 1 階(床は地面の 1 つ上)の上に、通り側へ 1 列張り出す木組みの上の階。窓の下に花箱

    private static void timber(Building b, int u, int v, BlockState[] col, int g) {
        int f = b.floor(), fl = g + f, top = fl + b.h();
        // 上の階の範囲(扉の側へ 1 張り出す)
        int uu0 = b.u0() - (b.door() == 3 ? 1 : 0), uu1 = b.u1() + (b.door() == 1 ? 1 : 0), uv0 = b.v0() - (b.door() == 0 ? 1 : 0), uv1 = b.v1() + (b.door() == 2 ? 1 : 0);
        boolean upper = u >= uu0 && u <= uu1 && v >= uv0 && v <= uv1;
        boolean upEdge = upper && (u == uu0 || u == uu1 || v == uv0 || v == uv1);
        boolean upCorner = (u == uu0 || u == uu1) && (v == uv0 || v == uv1);
        int upAlong = (v == uv0 || v == uv1) ? u - uu0 : v - uv0;
        BlockState post = TIMBER_POSTS[pick(b, 5, TIMBER_POSTS.length)], plaster = PLASTERS[pick(b, 3, PLASTERS.length)];
        BlockState stone = STONES[pick(b, 11, STONES.length)];
        Direction.Axis upRun = (v == uv0 || v == uv1) ? Direction.Axis.X : Direction.Axis.Z;
        if (b.foot(u, v)) {
            boolean edge = onEdge(b, u, v), corner = isCorner(b, u, v);
            int al = along(b, u, v);
            col[fl] = edge ? stone : SPRUCE_PLANKS;
            if (edge) {
                for (int y = 1; y <= 3; y++) {
                    BlockState s;
                    if (door(b, u, v) && y <= 2) s = door(m(b).door(), dir(b.door()), y == 2);
                    else if (corner) s = y % 2 == 1 ? BRICKS : stone;
                    else if (y == 2 && Math.floorMod(al, 3) == 1) s = GLASS;
                    else s = Noise.rand01(u * 5 + y, v, SEED + 120) < 0.18 ? MOSSY_COBBLE : stone;
                    col[fl + y] = s;
                }
            }
        }
        if (upEdge) {
            for (int y = 4; y <= b.h(); y++) {
                BlockState s;
                if (upCorner || Math.floorMod(upAlong, 3) == 0) s = post;
                else if (y == 4 || y == b.h()) s = log(post, upRun);
                else if ((y == 5 || (y == 6 && b.h() >= 7) || (y == 8 && b.h() >= 9)) && Math.floorMod(upAlong, 3) != 0 && y != 7) s = GLASS;
                else s = plaster;
                col[fl + y] = s;
            }
            // 張り出しの下の持ち送り
            if (!b.foot(u, v) && Math.floorMod(upAlong, 3) == 0) col[fl + 3] = stair(Blocks.DARK_OAK_STAIRS, dir(b.door()).getOpposite(), true);
        } else if (!upper && b.h() >= 6) {
            // 窓の下の花箱(上の階の外、扉の側でない面)
            boolean nextToWall = (u == uu0 - 1 || u == uu1 + 1) && v > uv0 && v < uv1 || (v == uv0 - 1 || v == uv1 + 1) && u > uu0 && u < uu1;
            int wa = (v == uv0 - 1 || v == uv1 + 1) ? u - uu0 : v - uv0;
            if (nextToWall && Math.floorMod(wa, 3) != 0 && bit(b, 2) && col[fl + 4].isAir()) {
                col[fl + 4] = SPRUCE_TOP_SLAB;
                col[fl + 5] = Noise.rand01(u, v, SEED + 121) < 0.5 ? AZALEA_BUSH : FLOWER_BUSH;
            }
        }
        int ry = gable(u, v, col, top, uu0, uv0, uu1, uv1, b.ridgeU(), 1, 1, m(b).roof(), m(b).roofBody(), plaster, 0);
        // 石の煙突(奥の妻の外)
        int cu = b.ridgeU() ? uu1 + 1 : (uu0 + uu1) / 2 + 1, cv = b.ridgeU() ? (uv0 + uv1) / 2 : uv1 + 1;
        if (b.door() == 1 || b.door() == 2) {
            cu = b.ridgeU() ? uu0 - 1 : cu;
            cv = b.ridgeU() ? cv : uv0 - 1;
        }
        if (bit(b, 4) && u == cu && v == cv) {
            int ch = top + (Math.min(uu1 - uu0, uv1 - uv0) / 2) + 3;
            for (int i = g + 1; i <= ch; i++) col[i] = Noise.rand01(u, i, SEED + 122) < 0.3 ? MOSSY_COBBLE : i % 3 == 0 ? BRICKS : COBBLE;
            col[ch + 1] = BRICK_SLAB;
        }
        if (ry < 0 && !upper && !b.foot(u, v)) return;
    }

    // -- 運河の家: 間口の狭い家。通り側の妻は段々の破風、1 階は色の店先、上は白い壁に縦長の窓

    private static void flemish(Building b, int u, int v, BlockState[] col, int g) {
        int top = g + b.h();
        boolean ridgeU = b.ridgeU();
        // 通りの側の妻の面(棟の向きの端のうち扉の側)
        int a = ridgeU ? u : v, aStreet = b.door() == 0 || b.door() == 3 ? (ridgeU ? b.u0() : b.v0()) : (ridgeU ? b.u1() : b.v1());
        int cut = b.door() == 0 || b.door() == 3 ? -1 : 1;
        BlockState face = FACADES[pick(b, 3, FACADES.length)], shop = SHOPFRONTS[pick(b, 9, SHOPFRONTS.length)], side = SIDES[pick(b, 13, SIDES.length)];
        boolean granite = pick(b, 7, 10) < 3;
        Block stairs = granite ? Blocks.POLISHED_GRANITE_STAIRS : Blocks.DEEPSLATE_TILE_STAIRS;
        BlockState body = granite ? GRANITE : DEEP_TILES;
        if (b.foot(u, v)) {
            boolean edge = onEdge(b, u, v), corner = isCorner(b, u, v);
            int al = along(b, u, v);
            col[g] = edge ? STONES[0] : SPRUCE_PLANKS;
            if (edge) {
                boolean street = a == aStreet && (b.door() % 2 == 0) == !ridgeU ? true : a == aStreet;
                street = street && (ridgeU ? (u == b.u0() || u == b.u1()) && a == aStreet : (v == b.v0() || v == b.v1()) && a == aStreet);
                for (int y = 1; y <= b.h(); y++) {
                    BlockState s;
                    if (door(b, u, v) && y <= 2) s = door(m(b).door(), dir(b.door()), y == 2);
                    else if (street) {
                        if (y <= 4) s = corner ? shop : y == 4 ? shop : y == 1 ? shop : door(b, u, v) ? GLASS : GLASS;
                        else if (corner) s = face;
                        else if (y == 7 || y == b.h()) s = CORNICE;
                        else if ((y == 5 || y == 6 || y == 8 || y == 9) && Math.floorMod(al, 2) == 1) s = GLASS;
                        else s = face;
                    } else {
                        if (y == 1) s = STONES[0];
                        else if (corner) s = side;
                        else if ((y == 5 || y == 2) && Math.floorMod(al, 3) == 1) s = GLASS;
                        else s = side;
                    }
                    col[g + y] = s;
                }
            }
        }
        int ry = gable(u, v, col, top, b.u0(), b.v0(), b.u1(), b.v1(), ridgeU, 2, 1, stairs, body, side, cut);
        // 段々の破風(通り側の妻の面: 屋根より 1 段高く積み、上に笠石)
        boolean inCross = ridgeU ? v >= b.v0() && v <= b.v1() : u >= b.u0() && u <= b.u1();
        if (a == aStreet && inCross && ry > 0) {
            for (int i = top + 1; i <= ry + 1; i++) col[i] = face;
            int c = ridgeU ? v : u, cc0 = ridgeU ? b.v0() : b.u0(), cc1 = ridgeU ? b.v1() : b.u1();
            boolean mid = c == (cc0 + cc1) / 2;
            col[ry + 2] = mid ? CORNICE : QUARTZ_SLAB;
            if (mid) {
                col[ry + 3] = WHITE_WALL;
                col[ry + 4] = QUARTZ_SLAB;
            }
            int cm = (cc0 + cc1) / 2;
            if (Math.abs(c - cm) == 1 && b.h() >= 8) col[ry - 1] = GLASS;
        }
    }

    // -- ギルド: 白い漆喰と黒い柱の大きな館、四方へ低く垂れる寄棟、真ん中から時計の塔(緑青の丸屋根。参考: 夜の運河の画像の塔)

    private static void guild(Building b, int u, int v, BlockState[] col, int g) {
        int top = g + b.h();
        if (b.foot(u, v)) {
            boolean edge = onEdge(b, u, v), corner = isCorner(b, u, v);
            int al = along(b, u, v);
            col[g] = edge ? BRICKS : DARK_PLANKS;
            if (edge) for (int y = 1; y <= b.h(); y++) {
                BlockState s;
                if (door(b, u, v) && y <= 2) s = door(Blocks.DARK_OAK_DOOR, dir(b.door()), y == 2);
                else if (y == 1) s = BRICKS;
                else if (corner || Math.floorMod(al, 4) == 0) s = DARK_LOG;
                else if (y == 4 || y == b.h()) s = log(DARK_LOG, run(b, v));
                else if ((y == 2 || y == 3 || y == 5 || y == 6) && Math.floorMod(al, 4) == 2) s = GLASS;
                else s = Noise.rand01(u, v * 7 + y, SEED + 130) < 0.8 ? CALCITE : WHITE_TERRA;
                col[g + y] = s;
            }
        } else {
            // 扉の側の軒下の柱(張り出し 2 の外の列)
            boolean front = switch (b.door()) {
                case 0 -> v == b.v0() - 2;
                case 1 -> u == b.u1() + 2;
                case 2 -> v == b.v1() + 2;
                default -> u == b.u0() - 2;
            };
            int al = b.door() % 2 == 0 ? u - b.u0() : v - b.v0();
            int[] dc = b.doorCell();
            boolean nearDoor = b.door() % 2 == 0 ? Math.abs(u - dc[0]) <= 2 : Math.abs(v - dc[1]) <= 2;
            if (front && Math.floorMod(al, 4) == 0 && !nearDoor) for (int i = g + 1; i < top - 1; i++) col[i] = DARK_LOG;
        }
        hip(u, v, col, top, b.u0(), b.v0(), b.u1(), b.v1(), 2, 0, Blocks.DEEPSLATE_TILE_STAIRS, DEEP_TILES, DEEP_TILES);
        // 時計の塔(深層岩のレンガと黒石の角、青緑の帯、上に回廊と鐘の段、緑青の丸屋根と灯り)
        int[] c = b.center();
        int du = Math.abs(u - c[0]), dv = Math.abs(v - c[1]), lo = top + 1, hi = top + 18, mm = Math.max(du, dv);
        Direction.Axis ax = du == 3 ? Direction.Axis.Z : Direction.Axis.X;
        if (mm > 4) return;
        if (mm <= 3) {
            boolean wall = mm == 3, cornerT = du == 3 && dv == 3, axis = du == 0 || dv == 0;
            for (int i = lo; i <= hi; i++) {
                int k = i - lo;
                if (!wall) col[i] = k == 12 ? DARK_PLANKS : AIR;
                else if (cornerT) col[i] = k >= 13 ? DEEP_BRICKS : BLACKSTONE;
                else if (k == 6 || k == 12) col[i] = CYAN_TERRA;
                else if (axis && (k == 3 || k == 4 || k == 8 || k == 9 || k == 10)) col[i] = k == 10 ? stair(Blocks.DEEPSLATE_BRICK_STAIRS, du == 3 ? (u < c[0] ? Direction.EAST : Direction.WEST) : (v < c[1] ? Direction.SOUTH : Direction.NORTH), true) : GLASS;
                else if (k >= 13 && k <= 16 && du + dv != 6 && (du <= 1 || dv <= 1)) col[i] = AIR;
                else col[i] = k >= 13 ? DEEP_BRICKS : Noise.rand01(u, i, SEED + 131) < 0.2 ? DEEP_CRACKED : DEEP_BRICKS;
            }
            if (du == 0 && dv == 0) col[lo + 15] = FROGLIGHT;
        }
        // 回廊(塔の外に 1 列の張り出しと手すり)
        if (mm == 4) {
            col[lo + 12] = BLACKSTONE;
            col[lo + 13] = BLACK_WALL;
            return;
        }
        // 緑青の丸屋根(角を落とした段々、上に小さな灯籠と飾り)
        int[] rise = {7, 6, 4, 2};
        if (du == 3 && dv == 3) {
            col[hi + 1] = OXI_SLAB;
            return;
        }
        int r = Math.min(3, mm + (du >= 2 && dv >= 2 ? 1 : 0));
        int ry = hi + 1 + rise[r];
        for (int i = hi + 1; i < ry; i++) col[i] = OXI;
        col[ry] = mm == 0 ? OXI : stair(Blocks.OXIDIZED_CUT_COPPER_STAIRS, du >= dv ? (u < c[0] ? Direction.EAST : Direction.WEST) : (v < c[1] ? Direction.SOUTH : Direction.NORTH), false);
        if (mm == 0) {
            col[ry + 1] = BLACK_WALL;
            col[ry + 2] = LANTERN;
            col[ry + 3] = BLACK_WALL;
            col[ry + 4] = LIGHTNING_ROD;
        }
    }

    // -- 赤い館(鑑定士・売り家): 赤い壁、白い腰、背の高い窓、四角い魔女の帽子の屋根、奥の角に細い塔

    private static void gothic(Building b, int u, int v, BlockState[] col, int g) {
        int top = g + b.h();
        if (b.foot(u, v)) {
            boolean edge = onEdge(b, u, v), corner = isCorner(b, u, v);
            int al = along(b, u, v);
            col[g] = edge ? DIORITE : DARK_PLANKS;
            if (edge) for (int y = 1; y <= b.h(); y++) {
                BlockState s;
                if (door(b, u, v) && y <= 2) s = door(Blocks.DARK_OAK_DOOR, dir(b.door()), y == 2);
                else if (y == 1) s = DIORITE;
                else if (corner) s = RED_DARK;
                else if (y == b.h()) s = BLACKSTONE;
                else if (y >= 3 && y <= b.h() - 2 && Math.floorMod(al, 3) == 1) s = GLASS;
                else s = RED_TERRA;
                col[g + y] = s;
            }
        } else {
            // 白い縁石の台(扉の側の前は空ける)
            int[] fr = b.front();
            boolean ring = u >= b.u0() - 1 && u <= b.u1() + 1 && v >= b.v0() - 1 && v <= b.v1() + 1;
            boolean nearFront = Math.abs(u - fr[0]) <= 1 && Math.abs(v - fr[1]) <= 1;
            if (ring && !nearFront) {
                col[g] = DIORITE;
                if (Math.floorMod(u + v, 2) == 0) col[g + 1] = WHITE_WALL;
            }
        }
        hip(u, v, col, top, b.u0(), b.v0(), b.u1(), b.v1(), 1, 2, Blocks.DEEPSLATE_TILE_STAIRS, DEEP_TILES, DEEP_TILES);
        int[] c = b.center();
        if (u == c[0] && v == c[1]) {
            int peak = top + hipRise(Math.min((b.u1() - b.u0() + 2) / 2, (b.v1() - b.v0() + 2) / 2), 2);
            for (int i = top + 1; i <= peak + 3; i++) if (col[i].isAir()) col[i] = i <= peak ? DEEP_TILES : AIR;
            col[peak + 1] = FENCE;
            col[peak + 2] = LIGHTNING_ROD;
        }
        // 奥の角の細い塔(十字の形、壁より 4 高く、鋭い屋根)
        int back = b.door() == 0 || b.door() == 3 ? 1 : 0;
        int[][] corners = b.door() % 2 == 0 ? new int[][] {{b.u0(), back == 1 ? b.v1() : b.v0()}, {b.u1(), back == 1 ? b.v1() : b.v0()}}
                : new int[][] {{back == 1 ? b.u1() : b.u0(), b.v0()}, {back == 1 ? b.u1() : b.u0(), b.v1()}};
        for (int[] t : corners) {
            int du = Math.abs(u - t[0]), dv = Math.abs(v - t[1]);
            if (du + dv > 1) continue;
            for (int i = g + 1; i <= top + 4; i++) col[i] = (i - g) % 5 == 3 && du + dv == 1 ? GLASS : i == top + 4 ? BLACKSTONE : RED_TERRA;
            int h = du + dv == 0 ? 8 : 3;
            for (int i = top + 5; i <= top + 4 + h; i++) col[i] = DEEP_TILES;
            if (du + dv == 1) col[top + 4 + h] = stair(Blocks.DEEPSLATE_TILE_STAIRS, u < t[0] ? Direction.EAST : u > t[0] ? Direction.WEST : v < t[1] ? Direction.SOUTH : Direction.NORTH, false);
            else {
                col[top + 13] = FENCE;
                col[top + 14] = LIGHTNING_ROD;
            }
        }
    }

    // -- 宮殿の棟(銀行): 淡い黄色の石、白い付け柱、2 階の縦長の窓、腰折れの屋根と屋根窓、白い柱廊

    private static void palace(Building b, int u, int v, BlockState[] col, int g) {
        int top = g + b.h();
        if (b.foot(u, v)) {
            boolean edge = onEdge(b, u, v), corner = isCorner(b, u, v);
            int al = along(b, u, v);
            col[g] = edge ? CUT_SAND : DARK_PLANKS;
            if (edge) for (int y = 1; y <= b.h(); y++) {
                BlockState s;
                if (door(b, u, v) && y <= 2) s = door(Blocks.DARK_OAK_DOOR, dir(b.door()), y == 2);
                else if (y == 1) s = CUT_SAND;
                else if (corner || Math.floorMod(al, 3) == 0) s = y == 4 || y == b.h() ? CORNICE : CALCITE;
                else if (y == 4 || y == b.h()) s = CORNICE;
                else if (y == 2 || y == 3 || y == 6 || y == 7) s = GLASS;
                else s = SAND;
                col[g + y] = s;
            }
        } else {
            boolean front = switch (b.door()) {
                case 0 -> v == b.v0() - 1;
                case 1 -> u == b.u1() + 1;
                case 2 -> v == b.v1() + 1;
                default -> u == b.u0() - 1;
            };
            int al = b.door() % 2 == 0 ? u - b.u0() : v - b.v0();
            if (front && Math.floorMod(al, 3) == 0) for (int i = g + 1; i <= g + 4; i++) col[i] = QUARTZ_PILLAR;
            if (front && al >= 0 && al <= (b.door() % 2 == 0 ? b.u1() - b.u0() : b.v1() - b.v0())) col[g + 5] = QUARTZ_SLAB;
        }
        int ry = hip(u, v, col, top, b.u0(), b.v0(), b.u1(), b.v1(), 1, 1, Blocks.DEEPSLATE_TILE_STAIRS, DEEP_TILES,
                Noise.rand01(u, v, SEED + 140) < 0.25 ? BLACKSTONE : DEEP_TILES);
        // 屋根窓(急な面の 2 列目、3 列ごと)
        int x0 = b.u0() - 1, x1 = b.u1() + 1, z0 = b.v0() - 1, z1 = b.v1() + 1;
        int e = Math.min(Math.min(u - x0, x1 - u), Math.min(v - z0, z1 - v));
        boolean longSide = (u - x0 == e || x1 - u == e) ? (u - x0 == e || x1 - u == e) && Math.floorMod(v - b.v0(), 3) == 1 : Math.floorMod(u - b.u0(), 3) == 1;
        if (ry > 0 && e == 2 && longSide && b.foot(u, v)) {
            col[top + 3] = GLASS;
            col[top + 4] = CALCITE;
            col[top + 5] = QUARTZ_SLAB;
        }
    }

    // -- 石柱の館(鍛冶屋): 四隅の太い石柱、木組みの壁と腰の梁、張り出した木の冠、平らな屋根と煙突

    private static void blockhouse(Building b, int u, int v, BlockState[] col, int g) {
        int top = g + b.h();
        boolean pu = u == b.u0() || u == b.u0() - 1 || u == b.u1() || u == b.u1() + 1;
        boolean pv = v == b.v0() || v == b.v0() - 1 || v == b.v1() || v == b.v1() + 1;
        if (pu && pv) {
            for (int i = g + 1; i <= top + 1; i++) col[i] = (i - g) % 4 == 0 ? ANDESITE : Noise.rand01(u, i, SEED + 150) < 0.2 ? CRACKED_BRICKS : BRICKS;
            col[top + 2] = DARK_PLANKS;
            col[top + 3] = DARK_SLAB;
            return;
        }
        if (b.foot(u, v)) {
            boolean edge = onEdge(b, u, v);
            int al = along(b, u, v);
            col[g] = edge ? BRICKS : COBBLE;
            if (edge) for (int y = 1; y <= b.h(); y++) {
                BlockState s;
                if (door(b, u, v) && y <= 2) s = door(Blocks.SPRUCE_DOOR, dir(b.door()), y == 2);
                else if (y == 1) s = COBBLE;
                else if (y == 3 || y == b.h()) s = log(STRIPPED_SPRUCE, run(b, v));
                else if (Math.floorMod(al, 4) == 0) s = SPRUCE_LOG;
                else if ((y == 5 || y == 6) && Math.floorMod(al, 4) == 2) s = GLASS;
                else s = y == 2 ? SPRUCE_PLANKS : SAND;
                col[g + y] = s;
            }
            if (!edge) col[top + 1] = Math.floorMod(u + v, 5) == 0 ? DARK_SLAB : SPRUCE_PLANKS;
            else col[top + 1] = SPRUCE_PLANKS;
        } else if (u >= b.u0() - 1 && u <= b.u1() + 1 && v >= b.v0() - 1 && v <= b.v1() + 1) {
            // 張り出した冠と、窓の上の小さな庇
            col[top] = SPRUCE_PLANKS;
            col[top + 1] = log(STRIPPED_SPRUCE, (v == b.v0() - 1 || v == b.v1() + 1) ? Direction.Axis.X : Direction.Axis.Z);
            int al = (v == b.v0() - 1 || v == b.v1() + 1) ? u - b.u0() : v - b.v0();
            Direction out = u < b.u0() ? Direction.WEST : u > b.u1() ? Direction.EAST : v < b.v0() ? Direction.NORTH : Direction.SOUTH;
            if (Math.floorMod(al, 4) == 2) col[g + 7 > top ? top - 1 : g + 7] = stair(Blocks.SPRUCE_STAIRS, out.getOpposite(), false);
        }
        // 煙突
        if (u == b.u0() + 2 && v == b.v0() + 2) {
            for (int i = g + 1; i <= top + 6; i++) col[i] = i > top ? (i % 2 == 0 ? COBBLE : BRICKS) : BRICKS;
            col[top + 7] = BRICK_SLAB;
        }
    }

    // -- 葬送の礼拝堂: 淡い砂岩と白い石の正面(付け柱・二段のコーニス・破風・金の飾り)、脇の円屋根、身廊の急な屋根、南の端の段の鐘楼

    private static void chapel(Building b, int u, int v, BlockState[] col, int g) {
        int top = g + b.h();
        int[] c = b.center();
        int au = Math.abs(u - c[0]);
        if (b.foot(u, v)) {
            boolean edge = onEdge(b, u, v), corner = isCorner(b, u, v);
            int al = along(b, u, v);
            col[g] = edge ? CUT_SAND : DEEP_POLISHED;
            if (edge && v != b.v0()) for (int y = 1; y <= b.h(); y++) {
                BlockState s;
                if (y == 1) s = CUT_SAND;
                else if (y == b.h()) s = CORNICE;
                else if (corner || Math.floorMod(al, 3) == 0) s = y == b.h() - 1 ? CHISELED_SAND : CUT_SAND;
                else if (y >= 3 && y <= b.h() - 3) s = BLUE_GLASS;
                else s = SAND;
                col[g + y] = s;
            }
        }
        gable(u, v, col, top, b.u0(), b.v0(), b.u1(), b.v1(), false, 1, 1, Blocks.DEEPSLATE_TILE_STAIRS, DEEP_TILES, SAND, 0);
        if (v == b.v0()) facade(au, u - c[0], col, g);
        if (v == b.v0() - 1 && au <= 9) {
            col[g + 10] = QUARTZ_TOP;
            if (au <= 6) col[g + 18] = QUARTZ_TOP;
        }
        // 正面の両脇の円屋根(太鼓の上に半球、金の飾り)
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            double d = Math.hypot(u - (c[0] + sgn * 7), v - (b.v0() + 2));
            if (d > 2.3) continue;
            for (int i = g + 11; i <= g + 13; i++) col[i] = d > 1.5 && (i == g + 12) && ((u + v) & 1) == 0 ? BLUE_GLASS : CALCITE;
            int dome = g + 14 + (int) Math.round(Math.sqrt(Math.max(0, 5.3 - d * d)) * 1.4);
            for (int i = g + 14; i <= dome; i++) col[i] = i == dome && d > 1.2 ? QUARTZ_SLAB : SMOOTH_QUARTZ;
            if (d < 0.5) {
                col[dome + 1] = GOLD;
                col[dome + 2] = FENCE;
                col[dome + 3] = GOLD;
            }
        }
        belfry(b, u, v, col, g, top);
    }

    /** 礼拝堂の正面の一列(au = 真ん中からの距離、du = 符号つき)。下の段は幅いっぱい、上の段と破風は |du| ≤ 6。 */
    private static void facade(int au, int du, BlockState[] col, int g) {
        for (int y = 1; y <= 10; y++) {
            BlockState s;
            if (au == 0 && y <= 2) s = door(Blocks.DARK_OAK_DOOR, Direction.NORTH, y == 2);
            else if (au == 0 && y == 3) s = BLUE_GLASS;
            else if (au <= 1 && y == 4) s = CHISELED_QUARTZ;
            else if (au == 1 && y <= 3) s = QUARTZ_PILLAR;
            else if (y == 10) s = CORNICE;
            else if (au == 2 || au == 5 || au == 9) s = y == 9 ? CHISELED_SAND : y == 1 ? CUT_SAND : CALCITE;
            else if ((au == 3 || au == 4 || au == 7) && y >= 4 && y <= 7) s = BLUE_GLASS;
            else if (y == 1) s = CUT_SAND;
            else s = SAND;
            col[g + y] = s;
        }
        if (au == 9) col[g + 11] = GOLD;
        if (au >= 7 && au <= 8) {
            col[g + 11] = au == 7 ? CUT_SAND : stair(Blocks.SMOOTH_SANDSTONE_STAIRS, du < 0 ? Direction.EAST : Direction.WEST, false);
            if (au == 7) col[g + 12] = stair(Blocks.SMOOTH_SANDSTONE_STAIRS, du < 0 ? Direction.EAST : Direction.WEST, false);
        }
        if (au > 6) return;
        for (int y = 11; y <= 18; y++) {
            BlockState s;
            if (y == 18) s = CORNICE;
            else if (au == 2 || au == 6) s = y == 17 ? CHISELED_SAND : CALCITE;
            else if (au <= 1 && y >= 12 && y <= 16) s = BLUE_GLASS;
            else if (au == 0 && y == 17) s = GOLD;
            else if (au == 4 && y >= 13 && y <= 15) s = BLUE_GLASS;
            else s = SAND;
            col[g + y] = s;
        }
        if (au == 6) col[g + 19] = GOLD;
        // 破風(段の三角、縁は階段、真ん中に金の飾りと魂の灯り)
        int peak = 18 + (7 - au);
        for (int y = 19; y < peak; y++) col[g + y] = au == 0 && y == 21 ? CHISELED_QUARTZ : SAND;
        col[g + peak] = au == 0 ? CORNICE : stair(Blocks.SMOOTH_SANDSTONE_STAIRS, du < 0 ? Direction.EAST : Direction.WEST, false);
        if (au == 0) {
            col[g + peak + 1] = GOLD;
            col[g + peak + 2] = FENCE;
            col[g + peak + 3] = SOUL_LANTERN;
        }
    }

    /** 南の端の鐘楼(四角の段 → 角を落とした鐘の段 → 角を落とした手すりの段 → 柱の灯籠 → 小さな円屋根と金の飾り)。北の面は身廊へ開く。 */
    private static void belfry(Building b, int u, int v, BlockState[] col, int g, int top) {
        int[] c = b.center();
        int tv = b.v1() - 2, du = Math.abs(u - c[0]), dv = Math.abs(v - tv);
        if (du > 2 || dv > 2) return;
        boolean wall = du == 2 || dv == 2, cornerT = du == 2 && dv == 2, axis = du == 0 || dv == 0;
        for (int i = g + 1; i <= g + 22; i++) {
            int k = i - g;
            if (!wall) col[i] = AIR;
            else if (v == tv - 2 && du <= 1 && k <= 4) col[i] = AIR;
            else if (k == 12 || k == 22) col[i] = CORNICE;
            else if (cornerT) col[i] = CUT_SAND;
            else if (axis && k >= 14 && k <= 18) col[i] = BLUE_GLASS;
            else col[i] = SAND;
        }
        if (cornerT) {
            col[g + 23] = GOLD;
            return;
        }
        for (int i = g + 23; i <= g + 29; i++) {
            int k = i - g;
            if (!wall) col[i] = k == 29 ? DEEP_POLISHED : AIR;
            else if (axis && k >= 24 && k <= 27) col[i] = AIR;
            else if (du + dv == 3) col[i] = k == 29 ? CORNICE : QUARTZ_PILLAR;
            else col[i] = k == 29 ? CORNICE : CALCITE;
        }
        if (du == 0 && dv == 0) col[g + 28] = SOUL_HANG;
        // 角を落とした二つ目の段(手すりと、柱の間の開口)
        if (!cornerT) for (int i = g + 30; i <= g + 35; i++) {
            int k = i - g;
            if (!wall) col[i] = k == 35 ? DEEP_POLISHED : AIR;
            else if (k == 30) col[i] = WHITE_WALL;
            else if (axis && k >= 31 && k <= 34) col[i] = AIR;
            else if (du + dv == 3) col[i] = k == 35 ? CORNICE : QUARTZ_PILLAR;
            else col[i] = k == 35 ? CORNICE : SAND;
        }
        if (du + dv == 3) col[g + 36] = GOLD;
        if (du > 1 || dv > 1) return;
        for (int i = g + 36; i <= g + 40; i++) {
            int k = i - g;
            if (du == 1 && dv == 1) col[i] = QUARTZ_PILLAR;
            else if (du == 0 && dv == 0) col[i] = k == 37 ? SOUL_LANTERN : AIR;
            else col[i] = k >= 37 && k <= 39 ? AIR : CALCITE;
        }
        col[g + 41] = SMOOTH_QUARTZ;
        if (du == 0 && dv == 0) {
            col[g + 42] = SMOOTH_QUARTZ;
            col[g + 43] = GOLD;
            col[g + 44] = FENCE;
            col[g + 45] = SOUL_LANTERN;
        } else col[g + 42] = QUARTZ_SLAB;
    }

    /** 中の物(施設の印になる物)。家具は overlay が TownDetail で置く。 */
    private static void interior(Building b, int u, int v, BlockState[] col, int g) {
        int[] c = b.center();
        switch (b.id()) {
            case "smith" -> {
                if (u == c[0] - 2 && v == b.v1() - 2) {
                    col[g] = MAGMA;
                    col[g + 1] = IRON_BARS;
                }
            }
            case "chapel" -> {
                int du = Math.abs(u - c[0]);
                if (v >= b.v0() + 3 && v <= b.v1() - 9 && du >= 2 && Math.floorMod(v - b.v0(), 2) == 1) col[g + 1] = stair(Blocks.DARK_OAK_STAIRS, Direction.NORTH, false);
                if (v == b.v1() - 6 && du <= 2) col[g + 1] = du == 0 ? CHISELED_BLACK : BLACKSTONE;
                if (v == b.v1() - 6 && du == 0) col[g + 2] = SOUL_LANTERN;
                if (v == b.v1() - 5 && du == 3) col[g + 1] = SOUL_LANTERN;
            }
            default -> {
            }
        }
    }

    /** 柱だけの大屋根(取引所・舟の待合): 石の床、柱、真ん中に売り台か腰掛け。 */
    private static void hall(Building b, int u, int v, boolean foot, boolean edge, boolean corner, int along, BlockState[] col, int g) {
        if (!foot) return;
        col[g] = edge ? DEEP_POLISHED : checker(u, v);
        if (edge && (corner || Math.floorMod(along, 3) == 0)) for (int i = g + 1; i <= g + b.h(); i++) col[i] = DARK_LOG;
        if (!edge && (v == b.v0() + 2 || v == b.v1() - 2) && Math.abs(u - b.center()[0]) >= 1 && Math.abs(u - b.center()[0]) <= 3) {
            col[g + 1] = b.id().equals("exchange") ? DARK_SLAB : stair(Blocks.SPRUCE_STAIRS, v < b.center()[1] ? Direction.NORTH : Direction.SOUTH, false);
        }
        if (edge && !corner && Math.floorMod(along, 3) != 0) col[g + b.h()] = log(DARK_LOG, (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z);
        if (u == b.center()[0] && v == b.center()[1]) col[g + b.h()] = b.id().equals("exchange") ? HANG : SOUL_HANG;
    }

    // -- 東の端の排水の風車(レンガの円い塔、木組みの帽子、東を向いた羽根 4 枚)

    public static final int WM_U = 70, WM_V = 9;
    private static final int WM_TOP = 20, WM_HUB = 23;

    private static boolean windmillZone(int u, int v) {
        return u >= 61 && u <= 79 && v >= 3 && v <= 16;
    }

    private static boolean windmill(int u, int v, BlockState[] col, int g) {
        double d = Math.hypot(u - WM_U, v - WM_V);
        boolean drawn = false;
        if (d <= 4.4) {
            boolean wall = d > 3.2;
            for (int i = g + 1; i <= g + WM_TOP; i++) {
                int k = i - g;
                if (!wall) col[i] = k % 7 == 0 ? SPRUCE_PLANKS : AIR;
                else if (u == WM_U && v == WM_V - 4 && k <= 2) col[i] = door(Blocks.SPRUCE_DOOR, Direction.NORTH, k == 2);
                else if ((u == WM_U || v == WM_V) && (k == 5 || k == 11 || k == 16)) col[i] = GLASS;
                else col[i] = Noise.rand01(u * 3 + k, v, SEED + 160) < 0.25 ? MUD_BRICKS : RED_BRICKS;
            }
            col[g] = BRICKS;
            drawn = true;
        }
        // 帽子(四角の木組み + 切妻)
        if (Math.abs(u - WM_U) <= 4 && Math.abs(v - WM_V) <= 4) {
            boolean edge = Math.abs(u - WM_U) == 4 || Math.abs(v - WM_V) == 4;
            for (int i = g + WM_TOP + 1; i <= g + WM_TOP + 4; i++) col[i] = edge ? ((Math.abs(u - WM_U) == 4 && Math.abs(v - WM_V) == 4) || i == g + WM_TOP + 1 ? DARK_LOG : WHITE_TERRA) : AIR;
            gable(u, v, col, g + WM_TOP + 4, WM_U - 4, WM_V - 4, WM_U + 4, WM_V + 4, true, 1, 1, Blocks.DEEPSLATE_TILE_STAIRS, DEEP_TILES, WHITE_TERRA, 0);
            drawn = true;
        }
        // 軸と羽根(東の面 u = WM_U + 5 の面に X の形。帆は白い羊毛と柵の格子)
        if (u == WM_U + 5 && Math.abs(v - WM_V) <= 12) {
            int dvv = v - WM_V;
            for (int y = -12; y <= 12; y++) {
                int i = g + WM_HUB + y;
                if (dvv == 0 && y == 0) {
                    col[i] = log(DARK_LOG, Direction.Axis.X);
                    continue;
                }
                boolean spar = Math.abs(dvv) == Math.abs(y) && Math.abs(y) <= 12;
                // 帆: 腕の片側(回る向き)に幅 2、腕の根元 3 から先
                int t = Math.max(Math.abs(dvv), Math.abs(y));
                boolean sail = t >= 3 && t <= 12 && ((dvv > 0 && y > 0 && dvv - y >= 1 && dvv - y <= 2) || (dvv < 0 && y < 0 && y - dvv >= 1 && y - dvv <= 2)
                        || (dvv > 0 && y < 0 && -y - dvv >= 1 && -y - dvv <= 2) || (dvv < 0 && y > 0 && -dvv - y >= 1 && -dvv - y <= 2));
                if (spar) col[i] = FENCE;
                else if (sail) col[i] = ((dvv + y) & 1) == 0 ? WHITE_WOOL : FENCE;
            }
            drawn = true;
        }
        if (u == WM_U + 4 && v == WM_V) col[g + WM_HUB] = log(DARK_LOG, Direction.Axis.X);
        return drawn;
    }

    // -- 水車(運河の北の水面、風車の前)

    private static void waterWheel(int u, int v, BlockState[] col) {
        if (v != QUAY_N + 1 || u < 61 || u > 69) return;
        int hub = WorldShape.SEA - WorldShape.MIN_Y + 1;
        for (int y = hub - 5; y <= hub + 5; y++) {
            double d = Math.hypot(u - 65, y - hub);
            if (d > 3.6 && d <= 4.6) col[y] = Math.floorMod(u + y, 2) == 0 ? STRIPPED_DARK : DARK_PLANKS;
            else if (d <= 3.6 && (u == 65 || y == hub)) col[y] = d < 0.5 ? DARK_LOG : DARK_PLANKS;
        }
    }


    // ---- 死者の街

    private static void necropolis(int x, int z, int u, int v, BlockState[] col, int g) {
        // 礼拝堂と墓守の家
        boolean built = false;
        for (Building b : BUILDINGS) {
            if (b.v0() <= QUAY_S || !b.roof(u, v)) continue;
            building(b, u, v, col, g);
            if (b.id().equals("chapel")) TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g + b.floor());   // 作り直し 2026-11-19
            if (b.foot(u, v) && !(u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1()) && !b.id().equals("chapel")) {
                TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), role(b), SEED + 50, u, v, col, g + b.floor());
                TownDetail.furnishSmall(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), null, u, v, col, g + b.floor());   // 作り直し 2026-11-19: 足しと灯り
                TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g + b.floor());
            }
            built = true;
        }
        if (built) return;
        int au = Math.abs(u);
        // 白い塀(内側は壁の納骨棚)と門
        boolean wallN = v == NECRO_WALL && au <= NECRO_SIDE, wallS = au == NECRO_SIDE && v > NECRO_WALL;
        if (wallN || wallS) {
            boolean gateHere = wallN && (au <= 2 || Math.abs(au - SIDE_BRIDGE) <= 1);
            if (gateHere) {
                col[g] = DIORITE;
                if (au == 2 || Math.abs(au - SIDE_BRIDGE) == 1) {
                    for (int i = g + 1; i <= g + NECRO_WALL_H + 1; i++) col[i] = QUARTZ_PILLAR;
                    col[g + NECRO_WALL_H + 2] = SOUL_LANTERN;
                }
                return;
            }
            int along = wallN ? u : v;
            for (int y = 1; y <= NECRO_WALL_H; y++) {
                BlockState s;
                if (y == NECRO_WALL_H) s = SMOOTH_QUARTZ;
                else if (y == 1) s = DIORITE;
                else s = Math.floorMod(along, 2) == 0 ? (Noise.rand01(along, y, SEED + 95) < 0.3 ? GRAY_TERRA : ANDESITE) : CALCITE;
                col[g + y] = s;
            }
            if (Math.floorMod(along, 2) == 0) col[g + NECRO_WALL_H + 1] = QUARTZ_SLAB;
            return;
        }
        // 南岸の遊歩道(魂の灯りの柱)と、塀の外の糸杉の林
        if (v < NECRO_WALL || au > NECRO_SIDE) {
            if (cypress(u, v) || (au > NECRO_SIDE + 2 && Math.floorMod(u * 7 + v * 3, 11) == 0 && Math.hypot(u, v) < WALL_IN - 3)) {
                cypressTree(u, v, col, g);
                return;
            }
            if (v == NECRO_WALL - 1 && Math.floorMod(u, 8) == 4 && !bridgeEnd(u)) soulPost(col, g);
            return;
        }
        if (cypress(u, v)) {
            cypressTree(u, v, col, g);
            return;
        }
        // 灯籠の並木(真ん中の通りの両脇)
        if (au == 3 && v > NECRO_WALL + 1 && v < 60 && Math.floorMod(v - NECRO_WALL, 5) == 0) {
            soulPost(col, g);
            return;
        }
        for (Tomb t : TOMBS) {
            if (t.cell(u, v)) {
                tomb(t, x, z, u, v, col, g);
                return;
            }
        }
        // 霊廟の前の花(まばら)
        double q = Noise.rand01(x, z, SEED + 97);
        if (!aisle(u, v) && au > 2 && q < 0.04) col[g + 1] = q < 0.02 ? LILY_FLOWER : ALLIUM;
    }

    private static void soulPost(BlockState[] col, int g) {
        col[g + 1] = CHISELED_BLACK;
        col[g + 2] = FENCE;
        col[g + 3] = SOUL_LANTERN;
    }

    private static void cypressTree(int u, int v, BlockState[] col, int g) {
        int h = 7 + Math.floorMod(Noise.hash(u, v, SEED + 98), 3);
        for (int i = 1; i <= 2; i++) col[g + i] = SPRUCE_LOG;
        for (int i = 3; i <= h; i++) col[g + i] = CYPRESS;
        col[g + h + 1] = CYPRESS;
    }

    /** 霊廟(白い石。正面に格子の扉と碑、屋根は切妻か平ら、上に壺か魂の灯り)。 */
    private static void tomb(Tomb t, int x, int z, int u, int v, BlockState[] col, int g) {
        int h = t.variant();
        BlockState[] bodies = {CALCITE, WHITE_TERRA, DIORITE, GRAY_TERRA, CALCITE, PINK_TERRA, SMOOTH_QUARTZ};
        BlockState body = bodies[Math.floorMod(h >> 4, bodies.length)];
        boolean dark = Math.floorMod(h >> 8, 3) == 0;
        boolean front = v == (t.door() == 0 ? t.v0() : t.v1());
        int mu = (t.u0() + t.u1()) / 2, w = t.u1() - t.u0() + 1;
        boolean side = u == t.u0() || u == t.u1();
        BlockState aged = Noise.rand01(x, z, SEED + 99 + h) < 0.12 ? MOSSY_COBBLE : body;
        col[g] = DIORITE;
        switch (t.type()) {
            case COPING -> {
                boolean rim = side || v == t.v0() || v == t.v1();
                col[g + 1] = rim ? (front && u == mu ? ANDESITE : DIORITE) : COARSE;
                if (!rim) col[g + 2] = Noise.rand01(u, v, SEED + 100) < 0.5 ? ALLIUM : LILY_FLOWER;
                if (u == mu && v == (t.door() == 0 ? t.v1() : t.v0())) {
                    col[g + 2] = ANDESITE;
                    col[g + 3] = QUARTZ_SLAB;
                }
            }
            case OBELISK -> {
                col[g + 1] = v == t.v0() || v == t.v1() || side ? DIORITE : ANDESITE;
                int mv = (t.v0() + t.v1()) / 2;
                if (u == mu && (v == mv || v == mv + 1)) {
                    for (int i = 2; i <= 6; i++) col[g + i] = i == 2 ? CHISELED_QUARTZ : QUARTZ_PILLAR;
                    col[g + 7] = v == mv ? SOUL_LANTERN : QUARTZ_SLAB;
                } else if (Math.abs(u - mu) <= 1 && Math.abs(v - mv) <= 2) col[g + 2] = QUARTZ_SLAB;
            }
            default -> {
                int ht = t.type() == TombType.SOCIETY ? 4 : 3;
                for (int i = 1; i <= ht; i++) {
                    BlockState s = i == ht ? DIORITE : aged;
                    if (front) {
                        if (u == mu && i <= 2) s = IRON_BARS;
                        else if (side && i < ht) s = t.type() == TombType.SOCIETY ? QUARTZ_PILLAR : DIORITE;
                        else if (t.type() == TombType.SOCIETY && i >= 2 && i < ht) s = ANDESITE;
                    }
                    col[g + i] = s;
                }
                // 切妻(棟は正面から奥へ。妻が正面)
                int e = Math.min(u - t.u0(), t.u1() - u), y = g + ht + 1 + e;
                Block st = dark ? Blocks.DEEPSLATE_TILE_STAIRS : Blocks.POLISHED_DIORITE_STAIRS;
                if (e == w / 2) {
                    col[y] = dark ? DEEP_TILES : DIORITE;
                    if (front || v == (t.door() == 0 ? t.v1() : t.v0())) col[y + 1] = Math.floorMod(h >> 10, 2) == 0 ? SOUL_LANTERN : QUARTZ_SLAB;
                } else {
                    col[y] = stair(st, u - t.u0() < t.u1() - u ? Direction.EAST : Direction.WEST, false);
                }
                for (int i = g + ht + 1; i < y; i++) col[i] = body;
            }
        }
    }
}
