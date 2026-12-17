package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModParticles;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 魔剣士の衝撃波(MagicBolt.STYLE_WAVE。2026-11-25)。進む向きに立つ三日月の刃(横に広く、前へ反る)を属性の色で描き、
 * 少し後ろに薄い残像を 2 枚。尾は属性の色の煌めき。絵は tools/gen_jobs.py(textures/fx/blade_wave.png)。
 */
public final class WaveRender {

    public static final ResourceLocation TEX = Mmmo.id("textures/fx/blade_wave.png");
    /** 刃の幅と高さ(ブロック)。 */
    public static final float WIDTH = 2.4F, HEIGHT = 1.1F;

    private WaveRender() {}

    public static void render(MagicBolt bolt, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        Vec3 v = bolt.getDeltaMovement();
        Vector3f f = v.lengthSqr() < 1.0E-6 ? new Vector3f(0, 0, 1) : new Vector3f((float) v.x, 0, (float) v.z);
        if (f.lengthSquared() < 1.0E-6) f.set(0, 0, 1);
        f.normalize();
        Vector3f side = new Vector3f(f).cross(0, 1, 0).normalize();
        int rgb = bolt.color();
        float age = bolt.tickCount + partialTick;
        float grow = Math.min(1F, 0.5F + age * 0.15F);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(TEX));
        PoseStack.Pose p = pose.last();
        float cy = bolt.getBbHeight() / 2;
        for (int k = 2; k >= 0; k--) {
            float back = -0.45F * k, a = k == 0 ? 0.95F : 0.35F / k;
            float w = WIDTH * grow * (1F - 0.12F * k), h = HEIGHT * grow * (1F - 0.12F * k);
            // 面は「横」と「上」で張る(進む向きに正対)。絵の上が前へ反る側なので、上辺を前へ少し出す
            float[][] q = {{-1, -1, 0, 1}, {-1, 1, 0, 0}, {1, 1, 1, 0}, {1, -1, 1, 1}};
            // 表と裏の両方を張る(撃った人は後ろから見るので、片面だと面の裏が切り捨てられて刃が見えなかった。2026-11-25)
            for (int side2 = 0; side2 < 2; side2++)
            for (int i = 0; i < 4; i++) {
                float[] e = q[side2 == 0 ? i : 3 - i];
                Vector3f pt = new Vector3f(side).mul(e[0] * w / 2).add(0, e[1] * h / 2 + cy, 0).add(new Vector3f(f).mul(back + (e[1] > 0 ? 0.15F : -0.15F)));
                vc.addVertex(p, pt.x, pt.y, pt.z).setColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, a).setUv(e[2], e[3])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
            }
        }
    }

    /** 尾: 刃の幅に散る属性の色の煌めき(1 tick ごと)。 */
    public static void trail(MagicBolt bolt, Vec3 from, Vec3 to) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        RandomSource r = mc.level.random;
        Vec3 d = to.subtract(from);
        Vec3 side = d.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : new Vec3(-d.z, 0, d.x).normalize();
        int n = Math.max(1, Math.round(4 * Blaze.sideScale(bolt.getOwner() == mc.player)));
        for (int i = 0; i < n; i++) {
            Vec3 at = from.lerp(to, r.nextDouble()).add(side.scale((r.nextDouble() - 0.5) * WIDTH)).add(0, bolt.getBbHeight() / 2 + (r.nextDouble() - 0.5) * HEIGHT * 0.6, 0);
            Particle pt = mc.particleEngine.createParticle(ModParticles.FX_GLINT.get(), at.x, at.y, at.z, 0, 0.01, 0);
            if (pt instanceof FxParticle g) g.color(bolt.color()).size(0.12F, 0.02F).life(8 + r.nextInt(6)).alpha(1F, 0F, 0.4F);
        }
    }
}
