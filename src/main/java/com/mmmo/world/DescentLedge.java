package com.mmmo.world;

/**
 * 上へ登るダンジョンの降り口(2026-11-29。docs/notes/p4-climb.md の「降り道」)。純関数(ゲームを起動しない道具からも使う)。
 * 闘技場の真ん中から向き deg(0 = 東、90 = 南)へ、縁の壁を幅 3 で抜いて床を敷き、縁の外へ ledge まで台を張り出す。
 * 台の先の両脇に柱と灯り。宝を受け取った人は台の先から、out まで外へ滑空して地上へ降りる(ClimbDescent)。
 */
public final class DescentLedge {

    /** 格子に置く(各 Shape の set)。 */
    public interface Setter {
        void set(int u, int y, int v, int m);
    }

    private DescentLedge() {}

    public static double cos(int deg) {
        return Math.cos(Math.toRadians(deg));
    }

    public static double sin(int deg) {
        return Math.sin(Math.toRadians(deg));
    }

    /**
     * cu, cv = 闘技場の真ん中、floor = 床の高さ、r = 闘技場の半径、deg = 向き、ledge = 台の先(真ん中からの距離)。
     * 床 floorM・台の下の持ち送り underM・柱 postM(2 段)・柱の上の灯り lightM。
     */
    public static void build(Setter s, int cu, int cv, int floor, int r, int deg, int ledge, int floorM, int underM, int postM, int lightM) {
        double cx = cos(deg), cz = sin(deg);
        for (double t = r - 1.0; t <= ledge + 0.01; t += 0.25) {
            for (double w = -1.25; w <= 1.26; w += 0.25) {
                int u = (int) Math.round(cu + cx * t - cz * w), v = (int) Math.round(cv + cz * t + cx * w);
                if (t > r + 0.5) s.set(u, floor, v, floorM);
                for (int y = floor + 1; y <= floor + 4; y++) s.set(u, y, v, 0);
            }
            // 台の下の持ち送り(真ん中の 1 列。先へ行くほど浅い)
            if (t > r + 0.5) {
                int u = (int) Math.round(cu + cx * t), v = (int) Math.round(cv + cz * t);
                int depth = t > ledge - 1.5 ? 1 : 2;
                for (int y = floor - depth; y < floor; y++) s.set(u, y, v, underM);
            }
        }
        // 台の先の両脇の柱と灯り
        for (int side = -1; side <= 1; side += 2) {
            int u = (int) Math.round(cu + cx * ledge - cz * side * 2), v = (int) Math.round(cv + cz * ledge + cx * side * 2);
            s.set(u, floor, v, floorM);
            s.set(u, floor + 1, v, postM);
            s.set(u, floor + 2, v, postM);
            s.set(u, floor + 3, v, lightM);
        }
    }
}
