package com.mmmo.mob.fx;

import net.minecraft.world.phys.Vec3;

/**
 * 攻撃の範囲(地面の上の形。純粋な決まり)。予兆の赤いエリア(client/fx/TelegraphFx)と当たりの判定が同じ形を使う。
 * 向き yaw は Minecraft の度(0 = 南 +z、90 = 西 −x)。
 *
 * @param a 円 = 半径 / 輪 = 外の半径 / 直線 = 長さ / 扇 = 半径
 * @param b 輪 = 内の半径 / 直線 = 半分の幅 / 扇 = 半分の角度(度)
 */
public record Area(Shape shape, double x, double y, double z, float yaw, float a, float b) {

    public enum Shape {
        CIRCLE, RING, LINE, FAN;

        public static Shape byOrdinal(int i) {
            return values()[Math.max(0, Math.min(values().length - 1, i))];
        }
    }

    /** 大きさを s 倍した範囲(モブの大きさの統一。中心・始まりは動かさず、扇の開きは変えない。2026-11-17)。 */
    public Area scaled(Vec3 about, double s) {
        if (Math.abs(s - 1) < 1e-4) return this;
        return new Area(shape, x, y, z, yaw, (float) (a * s), shape == Shape.FAN ? b : (float) (b * s));
    }

    /** 当たりの判定の高さ(範囲の地面から下・上)。 */
    public static final double BELOW = 2.0, ABOVE = 4.0;

    public static Area circle(Vec3 c, double r) {
        return new Area(Shape.CIRCLE, c.x, c.y, c.z, 0F, (float) r, 0F);
    }

    public static Area ring(Vec3 c, double inner, double outer) {
        return new Area(Shape.RING, c.x, c.y, c.z, 0F, (float) outer, (float) inner);
    }

    /** from から yaw の向きへ length、幅 halfWidth × 2 の帯。 */
    public static Area line(Vec3 from, float yaw, double length, double halfWidth) {
        return new Area(Shape.LINE, from.x, from.y, from.z, yaw, (float) length, (float) halfWidth);
    }

    /** from を要に、yaw の向きへ開く扇。 */
    public static Area fan(Vec3 from, float yaw, double radius, double halfAngleDeg) {
        return new Area(Shape.FAN, from.x, from.y, from.z, yaw, (float) radius, (float) halfAngleDeg);
    }

    /** 向き(度)。dir は水平の向き。 */
    public static float yawOf(Vec3 dir) {
        return (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
    }

    private double fx() {
        return -Math.sin(Math.toRadians(yaw));
    }

    private double fz() {
        return Math.cos(Math.toRadians(yaw));
    }

    /** 前への距離(直線・扇の向きに沿って)。 */
    public double along(double px, double pz) {
        return (px - x) * fx() + (pz - z) * fz();
    }

    /** 横への距離(向きの右が正)。 */
    public double across(double px, double pz) {
        return (px - x) * -fz() + (pz - z) * fx();
    }

    /** 縁までの距離(負 = 中、正 = 外。扇の角は近似)。 */
    public double edge(double px, double pz) {
        double d = Math.hypot(px - x, pz - z);
        return switch (shape) {
            case CIRCLE -> d - a;
            case RING -> Math.max(d - a, b - d);
            case LINE -> {
                double al = along(px, pz), ac = Math.abs(across(px, pz));
                yield Math.max(Math.max(-al, al - a), ac - b);
            }
            case FAN -> {
                if (b >= 180F) yield d - a;
                double ang = Math.abs(Math.atan2(across(px, pz), along(px, pz)));
                double side = d * Math.sin(Math.min(Math.PI / 2, ang - Math.toRadians(b)));
                yield Math.max(d - a, ang > Math.toRadians(b) ? Math.max(side, 1.0E-4) : side);
            }
        };
    }

    public boolean contains(double px, double pz) {
        return edge(px, pz) <= 0;
    }

    /** 体の幅(半径 pad)を足して、範囲に掛かっているか。高さも見る。 */
    public boolean contains(Vec3 p, double pad) {
        return p.y >= y - BELOW && p.y <= y + ABOVE && edge(p.x, p.z) <= pad;
    }

    /** 予兆が埋まっていく順(0 = 最初に埋まる所、1 = 最後)。円・扇 = 中心から外へ、輪 = 内から外へ、直線 = 手前から先へ。 */
    public double order(double px, double pz) {
        double d = Math.hypot(px - x, pz - z);
        return switch (shape) {
            case CIRCLE, FAN -> a <= 0 ? 0 : d / a;
            case RING -> a - b <= 0 ? 0 : (d - b) / (a - b);
            case LINE -> a <= 0 ? 0 : along(px, pz) / a;
        };
    }

    /** 中心 (x, z) から、形の一番遠い所までの距離。 */
    public double reach() {
        return shape == Shape.LINE ? Math.hypot(a, b) : a;
    }

    public Vec3 origin() {
        return new Vec3(x, y, z);
    }

    /** 形の真ん中(直線は帯の中ほど)。 */
    public Vec3 center() {
        return shape == Shape.LINE ? new Vec3(x + fx() * a / 2, y, z + fz() * a / 2) : origin();
    }
}
