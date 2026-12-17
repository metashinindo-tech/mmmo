package com.mmmo.client.fx;

import com.mmmo.client.MagicBladeLook;
import com.mmmo.core.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.HashMap;
import java.util.Map;

/**
 * 魔装の間、刃から立ち昇る魔力(依頼者の指示 2026-12-09)。手の刃を描いた所(client/mixin/RenderItemBaseMixin)から、
 * 刃の行列で刃の上の点を世界へ戻し、紫のきらめきを上へ流す。段が上がるほど多い。描画から出すので、1 人に EVERY tick に 1 回だけ。
 */
public final class MagiAura {

    /** 出す間隔(tick)と、1 回の粒の数(段ごと)、上へ流れる速さ。 */
    public static final int EVERY = 2;
    public static final int[] COUNT = {0, 1, 2, 4};
    public static final double RISE = 0.05;
    /** 刃の下と上(刃のモデルの y。tools/gen_magi_blade.py の段ごとの長さ)。 */
    public static final float[] LO = {0, 1.35F, 1.35F, 1.35F}, HI = {0, 2.6F, 2.95F, 3.35F};
    /** 杖の持ち方の移し(models/item/magi_blade_<段>.json の thirdperson: 0, 3, 1.25)。 */
    private static final float HAND_UP = 3F / 16F, HAND_FWD = 1.25F / 16F;
    private static final double FAR = 48 * 48;

    private static final Map<Integer, Long> LAST = new HashMap<>();

    private MagiAura() {}

    /** 今出してよいか(同じ人に EVERY tick に 1 回)。 */
    public static boolean due(LivingEntity e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.screen != null || mc.isPaused()) return false;   // 持ち物の画面の人形などで世界の外に出さない
        if (e.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > FAR) return false;
        long now = mc.level.getGameTime();
        Long last = LAST.get(e.getId());
        if (last != null && now - last < EVERY && now >= last) return false;
        if (LAST.size() > 256) LAST.clear();
        LAST.put(e.getId(), now);
        return true;
    }

    /** hand = 刃を描く前の手の行列(Epic Fight の手の補正を掛けた後。カメラからの位置、向きは世界のまま)。 */
    public static void emit(LivingEntity e, int stage, Matrix4f hand) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || stage <= 0) return;
        int s = Math.min(3, stage);
        RandomSource rand = mc.level.random;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        int pal = PixelParticle.paletteOf(MagicBladeLook.ARM_COLORS[1]);
        for (int i = 0; i < COUNT[s]; i++) {
            float y = LO[s] + rand.nextFloat() * (HI[s] - LO[s]);
            Vector4f v = hand.transform(new Vector4f((rand.nextFloat() - 0.5F) * 0.12F, y - 0.5F + HAND_UP, HAND_FWD + (rand.nextFloat() - 0.5F) * 0.06F, 1F));
            Vec3 at = cam.add(v.x, v.y, v.z);
            Vec3 vel = new Vec3((rand.nextDouble() - 0.5) * 0.01, RISE * (0.7 + rand.nextDouble() * 0.6), (rand.nextDouble() - 0.5) * 0.01);
            float size = MixFx.GLINT * (s == 3 && rand.nextInt(3) == 0 ? 1.5F : 1F);
            if (mc.particleEngine.createParticle(ModParticles.MIX_GLINT.get(), at.x, at.y, at.z, vel.x, vel.y, vel.z) instanceof PixelParticle q)
                q.palette(pal).size(size, size * 0.4F).life(14 + rand.nextInt(8)).step(3);
        }
    }
}
