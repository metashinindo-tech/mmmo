package com.mmmo.mob.fx;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 引き寄せる場(2026-11-25。恨みの鯨の渦潮。巨像の井戸の渦でも使う)。真ん中へ向かって、半径の中の人を毎 tick 少しずつ寄せる。
 * プレイヤーの動きは本人のクライアントが決めるので、サーバーは場(真ん中・半径・強さ・長さ)だけを送り、クライアントが自分の体を寄せる(client/fx/PullClient)。
 * 毎 tick サーバーから速さを送り直すと動きがかくつくため。地面に居る間が基準の強さで、宙に居る間は弱める(宙は摩擦が小さく、同じ強さだと吸い込まれる)。
 */
public final class Pull {

    /** 場を知らせる距離(半径の外にこれだけ足す)。宙に居る間の強さの割合。強さが立ち上がる長さ(tick)。 */
    public static final double NOTIFY_MARGIN = 40.0;
    public static final float AIR_SCALE = 0.3F;
    public static final int EASE_TICKS = 10;

    private Pull() {}

    public static void start(ServerLevel level, Vec3 center, double radius, double strength, int ticks) {
        PacketDistributor.sendToPlayersNear(level, null, center.x, center.y, center.z, radius + NOTIFY_MARGIN, new PullPayload(center.x, center.y, center.z, (float) radius, (float) strength, ticks));
    }

    /** 1 tick の寄せる速さ(純関数): 真ん中からの水平の距離 d、半径 r、強さ、地面に居るか、始まってからの tick。芯(1 ブロック以内)と半径の外は 0。 */
    public static double accel(double d, double r, double strength, boolean onGround, int age) {
        if (d > r || d < 1.0) return 0;
        return strength * (onGround ? 1.0 : AIR_SCALE) * Math.min(1.0, age / (double) EASE_TICKS);
    }
}
