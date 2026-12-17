package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/**
 * 転移地点(P3。純粋な表)。最初の町リーフェの広場と、大都市の広場の真ん中のロードストーン(依頼者の指示 2026-11-15: 転移は大都市のみ。町と村の転移は無くした)。
 * 訪れた(近づいた)転移地点どうしを、無料で行き来できる(Travel)。名前は site.mmmo.<id>。
 *
 * @param y ロードストーンの高さ(床の 1 つ上。着く場所はその南隣の床の上)
 */
public final class TravelPoints {

    public record Point(String id, int x, int y, int z) {
        /** 水平の距離。 */
        public double dist(double px, double pz) {
            return Math.hypot(px - (x + 0.5), pz - (z + 0.5));
        }
    }

    /** 町の広場の中の、ロードストーンの場所(町の中心から)。 */
    public static final int TOWN_U = 6, TOWN_V = 5;
    /** 見つける距離、使える距離(水平)、高さの差の上限。 */
    public static final double FIND_RANGE = 12, USE_RANGE = 8, HEIGHT_RANGE = 12;

    /** 町と村の広場(全部)。 */
    public static final List<Point> PLAZAS = plazas();
    /** 転移地点(最初の町と大都市)。 */
    public static final List<Point> ALL = build();

    private TravelPoints() {}

    /** 転移しない広場のロードストーンの場所(列 → 高さ)。依頼者の指示 2026-11-15: 都市以外の転移石は消す。 */
    private static final class Removed {
        static final java.util.Map<Long, Integer> AT = new java.util.HashMap<>();

        static {
            for (Point p : PLAZAS) if (!ALL.contains(p)) AT.put(key(p.x(), p.z()), p.y());
        }
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    /** 列 (x, z) が転移しない広場の真ん中なら、ロードストーンを空気に戻す(WorldShape の列の仕上げ)。 */
    static void removeLodestone(int x, int z, net.minecraft.world.level.block.state.BlockState[] col) {
        Integer y = Removed.AT.get(key(x, z));
        if (y == null) return;
        for (int k = y - 1; k <= y + 1; k++) {
            int i = k - WorldShape.MIN_Y;
            if (i >= 0 && i < col.length && col[i].is(net.minecraft.world.level.block.Blocks.LODESTONE)) col[i] = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
    }

    /** 転移できるのは最初の町と大都市だけ(依頼者の指示 2026-11-15)。町と村の広場のロードストーンは消した(PLAZAS は広場の場所として残す)。 */
    private static List<Point> build() {
        List<Point> out = new ArrayList<>();
        for (Point p : PLAZAS) if (p.id().equals(WorldLayout.TOWN.id()) || WorldLayout.city(p.id()) != null) out.add(p);
        return List.copyOf(out);
    }

    /** 町と村の広場のロードストーン(全部。生産台の置き場所と、護衛の行き先に使う)。 */
    private static List<Point> plazas() {
        List<Point> out = new ArrayList<>();
        out.add(new Point(WorldLayout.TOWN.id(), WorldLayout.TOWN.x() + TOWN_U, WorldLayout.TOWN.y() + 1, WorldLayout.TOWN.z() + TOWN_V));
        for (WorldLayout.City c : WorldLayout.CITIES) out.add(new Point(c.id(), c.x(), c.y() + 1, c.z()));
        // P4 の町(広場のロードストーン)
        out.add(new Point("torva", TorvaLayout.CX + TorvaLayout.PLAZA_U, TorvaLayout.G + 1, TorvaLayout.CZ));
        out.add(new Point("hanamiya", HanamiyaLayout.CX, HanamiyaLayout.G + HanamiyaLayout.STEP + 1, HanamiyaLayout.CZ + HanamiyaLayout.PLAZA_V));
        out.add(new Point("mycela", MycelaLayout.CX, MycelaLayout.G + 1, MycelaLayout.CZ + MycelaLayout.LODE_V));
        out.add(new Point("canopia", CanopiaLayout.CX, CanopiaLayout.G + 1, CanopiaLayout.CZ));
        out.add(new Point("noll", NollLayout.CX, NollLayout.G + 1, NollLayout.CZ + NollLayout.LODE_V));
        out.add(new Point("ashibe", AshibeLayout.CX + AshibeLayout.PLAZA_U, AshibeLayout.G + 1, AshibeLayout.CZ));
        out.add(new Point("sumika", SumikaLayout.CX, SumikaLayout.G + 1, SumikaLayout.CZ + SumikaLayout.LODE_V));
        out.add(new Point("ranch", RanchLayout.CX, RanchLayout.G + 1, RanchLayout.CZ));
        out.add(new Point("quarry", QuarryLayout.CX, QuarryLayout.G + QuarryLayout.STEP + 1, QuarryLayout.CZ + QuarryLayout.MAIN_V));
        for (String id : LeafeVillages.IDS) {
            LeafeVillages.Village v = LeafeVillages.V.get(id);
            int[] l = LeafeVillages.LODE.get(id);
            out.add(new Point(id, v.cx() + l[0], v.g() + 1, v.cz() + l[1]));
        }
        out.add(new Point("bergholm", BergholmLayout.CX, BergholmLayout.G + 1, BergholmLayout.CZ + BergholmLayout.LODE_V));
        out.add(new Point("seelinde", SeelindeLayout.LODE[0], SeelindeLayout.base(2) + 1, SeelindeLayout.LODE[1]));
        out.add(new Point("valme", ValmeLayout.CX + ValmeLayout.LODE_U, ValmeLayout.G + 1, ValmeLayout.CZ + ValmeLayout.LODE_V));
        out.add(new Point("serak", GlacierVillages.SERAK_LODE[0], GlacierVillages.SERAK_LODE[1], GlacierVillages.SERAK_LODE[2]));
        out.add(new Point("findel", GlacierVillages.FINDEL_LODE[0], GlacierVillages.FINDEL_LODE[1], GlacierVillages.FINDEL_LODE[2]));
        out.add(new Point("isholt", GlacierVillages.ISHOLT_LODE[0], GlacierVillages.ISHOLT_LODE[1], GlacierVillages.ISHOLT_LODE[2]));
        out.add(new Point("tarun", GlacierVillages.TARUN_LODE[0], GlacierVillages.TARUN_LODE[1], GlacierVillages.TARUN_LODE[2]));
        out.add(new Point("kaldra", GlacierVillages.KALDRA_LODE[0], GlacierVillages.KALDRA_LODE[1], GlacierVillages.KALDRA_LODE[2]));
        out.add(new Point("shizuku", ShizukuLayout.CX + ShizukuLayout.LODE_U, ShizukuLayout.G + 1, ShizukuLayout.CZ + ShizukuLayout.LODE_V));
        out.add(new Point("miokuri", MiokuriLayout.CX + MiokuriLayout.LODE_U, MiokuriLayout.G + 1, MiokuriLayout.CZ + MiokuriLayout.LODE_V));
        out.add(new Point("yoshika", YoshikaLayout.CX + YoshikaLayout.LODE_U, YoshikaLayout.G + 1, YoshikaLayout.CZ + YoshikaLayout.LODE_V));
        out.add(new Point("nigayomo", NigayomoLayout.CX + NigayomoLayout.LODE_U, NigayomoLayout.G + 1, NigayomoLayout.CZ + NigayomoLayout.LODE_V));
        out.add(new Point("minamo", MinamoLayout.CX + MinamoLayout.LODE_U, MinamoLayout.G + 1, MinamoLayout.CZ + MinamoLayout.LODE_V));
        out.add(new Point("narikane", NarikaneLayout.CX + NarikaneLayout.LODE_U, NarikaneLayout.G + 1, NarikaneLayout.CZ + NarikaneLayout.LODE_V));
        out.add(new Point("hisoka", HisokaLayout.CX + HisokaLayout.LODE_U, HisokaLayout.G + 3, HisokaLayout.CZ + HisokaLayout.LODE_V));
        out.add(new Point("oribe", OribeLayout.CX + OribeLayout.LODE_U, OribeLayout.G + 1, OribeLayout.CZ + OribeLayout.LODE_V));
        out.add(new Point("namori", NamoriLayout.CX + NamoriLayout.LODE_U, NamoriLayout.G + 1, NamoriLayout.CZ + NamoriLayout.LODE_V));
        out.add(new Point("zahra", ZahraLayout.CX + ZahraLayout.LODE_U, ZahraLayout.G + 1, ZahraLayout.CZ + ZahraLayout.LODE_V));
        out.add(new Point("milha", MilhaLayout.CX + MilhaLayout.LODE_U, MilhaLayout.G + 1, MilhaLayout.CZ + MilhaLayout.LODE_V));
        out.add(new Point("wadia", WadiaLayout.CX + WadiaLayout.LODE_U, WadiaLayout.G + 1, WadiaLayout.CZ + WadiaLayout.LODE_V));
        for (CalmVillages.Village vg : CalmVillages.ALL) out.add(new Point(vg.id(), vg.cx() + vg.lodeU(), vg.g() + 1, vg.cz() + vg.lodeV()));
        return List.copyOf(out);
    }

    @Nullable
    public static Point of(String id) {
        for (Point p : ALL) if (p.id().equals(id)) return p;
        return null;
    }

    /** 町と村の広場(転移できない所も含む)。 */
    @Nullable
    public static Point plaza(String id) {
        for (Point p : PLAZAS) if (p.id().equals(id)) return p;
        return null;
    }

    /** (x, y, z) から range 以内の転移地点(一番近い物)。無ければ null。 */
    @Nullable
    public static Point near(double x, double y, double z, double range) {
        Point best = null;
        double bestD = range;
        for (Point p : ALL) {
            double d = p.dist(x, z);
            if (d <= bestD && Math.abs(y - p.y()) <= HEIGHT_RANGE) {
                best = p;
                bestD = d;
            }
        }
        return best;
    }
}
