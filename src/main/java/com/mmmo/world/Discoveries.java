package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * 発見地点(P4。純関数)。近づくと記録され、全体地図に名前が出る。今はエルダとリーフェの洞窟の入口 10 と名所 8 ずつ。
 * 名前の文は洞窟 `cave.mmmo.<名前>`、名所 `landmark.mmmo.<名前>`。場所(倒れた古木は川の幅で決まる)は初めて使う時に決める。
 */
public final class Discoveries {

    public static final String CAVE = "cave", LANDMARK = "landmark";
    /** 見つける距離(横)と、高さの差の上限。 */
    public static final double FIND_RANGE = 14, FIND_HEIGHT = 24;

    /**
     * @param region その地点の地域(Continent.Region の名前)
     */
    public record Point(String id, String kind, int x, int z, String region) {
        public String nameKey() {
            return kind + ".mmmo." + id;
        }
    }

    private Discoveries() {}

    private static final class Holder {
        static final List<Point> ALL = build();
    }

    private static List<Point> build() {
        List<Point> out = new ArrayList<>();
        for (EldaCaves.Cave c : EldaCaves.EVERY) out.add(new Point(c.id(), CAVE, c.x(), c.z(), Continent.regionAt(c.x(), c.z()).id));
        for (EldaLandmarks.Landmark l : EldaLandmarks.ALL) {
            int[] p = EldaLandmarks.center(l);
            out.add(new Point(l.id(), LANDMARK, p[0], p[1], Continent.Region.ELDA.id));
        }
        for (NoctLandmarks.Landmark l : NoctLandmarks.ALL) {
            int[] p = NoctLandmarks.center(l);
            out.add(new Point(l.id(), LANDMARK, p[0], p[1], Continent.Region.NOCTE.id));
        }
        for (CalmLandmarks.Landmark l : CalmLandmarks.ALL) {
            int[] p = CalmLandmarks.center(l);
            out.add(new Point(l.id(), LANDMARK, p[0], p[1], Continent.Region.CALM.id));
        }
        for (LeafeLandmarks.Landmark l : LeafeLandmarks.ALL) out.add(new Point(l.id(), LANDMARK, l.x(), l.z(), Continent.Region.RIEFE.id));
        return List.copyOf(out);
    }

    /** 全部の発見地点。 */
    public static List<Point> all() {
        return Holder.ALL;
    }

    @Nullable
    public static Point of(String id) {
        for (Point p : all()) if (p.id().equals(id)) return p;
        return null;
    }

    /** その地域の発見地点の数。 */
    public static int count(String region) {
        int n = 0;
        for (Point p : all()) if (p.region().equals(region)) n++;
        return n;
    }
}
