package com.mmmo.client.fx;

import com.mmmo.combat.hit.HitStop;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 当たった相手の体を一瞬白く光らせ、ヒットストップの間だけ細かく震わせる(クライアントのみ)。
 * 光る長さはヒットストップ + 1 tick。震えは止まっている間だけ、左右に交互に動かす。
 * 描画(client/mob/MmmoMobRenderer)が毎回ここを引く。
 */
public final class HitFlash {

    /** 震えの幅(ブロック)。段階の強さ(揺れの定義 shake)に比例させる。 */
    public static final float JITTER = 0.045F;

    private static final Int2LongOpenHashMap UNTIL = new Int2LongOpenHashMap();
    private static final Int2FloatOpenHashMap STRENGTH = new Int2FloatOpenHashMap();

    private HitFlash() {}

    /** 光らせる。ticks = ヒットストップの長さ、shake = 段階の揺れの強さ。 */
    public static void start(Entity target, int ticks, float shake) {
        if (target == null) return;
        UNTIL.put(target.getId(), target.level().getGameTime() + ticks + 1);
        STRENGTH.put(target.getId(), Math.max(0.15F, shake));
    }

    /** 光っているか。 */
    public static boolean active(Entity e) {
        return UNTIL.containsKey(e.getId()) && e.level().getGameTime() <= UNTIL.get(e.getId());
    }

    /** 描画に渡す重ねの値。光っている間は白、そうでなければ base のまま。 */
    public static int overlay(Entity e, int base) {
        return active(e) ? OverlayTexture.pack(OverlayTexture.u(1F), OverlayTexture.v(false)) : base;
    }

    /** 震えのずれ(止まっている間だけ)。 */
    public static Vec3 jitter(Entity e) {
        if (!HitStop.isStopped(e) || !UNTIL.containsKey(e.getId())) return Vec3.ZERO;
        float s = STRENGTH.get(e.getId()) * JITTER / 0.6F;
        long frame = Minecraft.getInstance().getFrameTimeNs() / 16_000_000L;
        float side = (frame & 1) == 0 ? s : -s;
        double yaw = Math.toRadians(e.getYRot());
        return new Vec3(Math.cos(yaw) * side, 0, Math.sin(yaw) * side);
    }

    /** 世界を出た時などに忘れる。 */
    public static void clear() {
        UNTIL.clear();
        STRENGTH.clear();
    }
}
