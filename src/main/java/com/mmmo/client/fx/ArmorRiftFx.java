package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.client.DesariaArmorRenderer;
import com.mmmo.desaria.Desarias;
import com.mmmo.desaria.Wish;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * 鎧装型のデザリアが胸の防具に宿る時、次元の狭間が頭から足へ全身をくぐり、くぐった所からデザリアの鎧に変わる(依頼者の指示 2026-11-25)。
 * 狭間の絵は武具型の呼び出しの裂け目(ArmsRiftRender。tools/gen_rift_fx.py)を流用し、体を囲む水平の面にする。
 * 起こるのは、見えている人の「纏っていない → 纏っている」の変わり目(クライアントだけで見る。通信なし)。入った時から纏っている人には出さない。
 * くぐる間は、狭間より上をデザリアの鎧(DesariaArmorRenderer)、下を元の防具(GearArmorRenderer)で描く(頂点を狭間の面へ押し潰して切る)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ArmorRiftFx {
    /** 開く・頭から足までくぐる・閉じる(tick)。数値は私の判断。 */
    public static final int OPEN = 4, PASS = 22, END = PASS + 6;
    /** 狭間の大きさ(体の幅に対して。ブロック)。 */
    public static final float SIZE = 1.5F, CRACK = 2.4F, BAND = 0.35F;
    public static final int SEGMENTS = 20;

    private static final ResourceLocation VOID = Mmmo.id("textures/fx/rift_void.png"), EDGE = Mmmo.id("textures/fx/rift_edge.png"),
            CRACKS = Mmmo.id("textures/fx/rift_crack.png");

    /** 実体の番号 → 始まった時刻。 */
    private static final Map<Integer, Long> START = new HashMap<>();
    /** 実体の番号 → 前の tick に纏っていたか。 */
    private static final Map<Integer, Boolean> WORN = new HashMap<>();

    /** いま描いている防具の切り方(カメラからの高さ。keep = 1 上を残す・−1 下を残す・0 切らない)。 */
    private static double clipY;
    private static int keep;

    private ArmorRiftFx() {}

    /** くぐっている最中なら狭間の高さ(ワールドの Y)。でなければ NaN。 */
    public static double cut(Entity e, float partial) {
        Long s = START.get(e.getId());
        Minecraft mc = Minecraft.getInstance();
        if (s == null || mc.level == null || mc.screen != null) return Double.NaN;
        float t = mc.level.getGameTime() - s + partial;
        if (t < 0 || t >= PASS) return Double.NaN;
        return ringY(e, t, partial);
    }

    private static double ringY(Entity e, float t, float partial) {
        double top = Mth.lerp(partial, e.yo, e.getY()) + e.getBbHeight() + 0.15, bottom = Mth.lerp(partial, e.yo, e.getY()) - 0.05;
        float k = Mth.clamp((t - OPEN * 0.5F) / (PASS - OPEN * 0.5F), 0, 1);
        k = k * k * (3 - 2 * k);
        return top + (bottom - top) * k;
    }

    /** 防具を描く間だけ切る(DesariaArmorRenderer から)。 */
    public static void begin(double worldY, boolean keepAbove) {
        clipY = worldY - Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y;
        keep = keepAbove ? 1 : -1;
    }

    public static void end() {
        keep = 0;
    }

    /** 切っている間は、残さない側の頂点を狭間の面へ押し潰す書き手を返す。 */
    public static VertexConsumer wrap(VertexConsumer to) {
        return keep == 0 || to == null ? to : new Clip(to, clipY, keep);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            START.clear();
            WORN.clear();
            return;
        }
        long now = mc.level.getGameTime();
        Map<Integer, Boolean> seen = new HashMap<>();
        for (Player p : mc.level.players()) {
            boolean worn = DesariaArmorRenderer.setOf(p) != null;
            Boolean before = WORN.get(p.getId());
            if (before != null && !before && worn) START.put(p.getId(), now);
            seen.put(p.getId(), worn);
        }
        WORN.clear();
        WORN.putAll(seen);
        for (Iterator<Map.Entry<Integer, Long>> it = START.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Long> e = it.next();
            if (now - e.getValue() > END + 1 || !seen.containsKey(e.getKey())) it.remove();
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || START.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long now = mc.level.getGameTime();
        Vec3 eye = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Map.Entry<Integer, Long> en : START.entrySet()) {
            Entity e = mc.level.getEntity(en.getKey());
            if (!(e instanceof Player p)) continue;
            if (e == mc.player && mc.options.getCameraType().isFirstPerson()) continue;   // 一人称では自分の体を囲む面が画面を覆うので描かない
            float t = now - en.getValue() + partial;
            if (t < 0 || t > END) continue;
            float o = t < OPEN ? ease(t / OPEN) : t < PASS ? 1F : 1F - ease((t - PASS) / (END - PASS));
            if (o <= 0.01F) continue;
            Wish w = Desarias.manifestWish(p);
            int c = w == null ? 0x9F7BFF : w.color();
            float cr = ((c >> 16) & 255) / 255F, cg = ((c >> 8) & 255) / 255F, cb = (c & 255) / 255F;
            double y = t < PASS ? ringY(e, t, partial) : Mth.lerp(partial, e.yo, e.getY()) - 0.05;
            double x = Mth.lerp(partial, e.xo, e.getX()), z = Mth.lerp(partial, e.zo, e.getZ());
            float wob = 1 + 0.05F * Mth.sin(t * 0.9F), pulse = 0.75F + 0.25F * Mth.sin(t * 0.6F);
            float size = SIZE * Math.max(0.8F, e.getBbWidth() / 0.6F) * o * wob;
            pose.pushPose();
            pose.translate(x - eye.x, y - eye.y, z - eye.z);
            pose.mulPose(Axis.YP.rotationDegrees(t * 6F));
            pose.mulPose(Axis.XP.rotationDegrees(90F));   // 水平の面
            float ca = 0.7F * o, cs = CRACK * o;
            quad(pose, buffers.getBuffer(RenderType.eyes(CRACKS)), cs, cs, cr * ca, cg * ca, cb * ca, 0.01F);
            quad(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(VOID)), size, size, 1, 1, 1, Mth.clamp(o * 1.2F, 0, 1) * 0.85F, 0F);
            float ea = o * pulse;
            quad(pose, buffers.getBuffer(RenderType.eyes(EDGE)), size * 1.08F, size * 1.08F, Math.min(1, cr * ea), Math.min(1, cg * ea), Math.min(1, cb * ea), -0.01F);
            pose.popPose();
            // 横から見ても分かるように、狭間の縁を体を囲む光の帯(筒)でも描く
            band(pose, buffers.getBuffer(RenderType.eyes(EDGE)), x - eye.x, y - eye.y, z - eye.z, size * 0.5F, BAND * o, t * 6F,
                    Math.min(1, cr * ea), Math.min(1, cg * ea), Math.min(1, cb * ea));
            band(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(VOID)), x - eye.x, y - eye.y, z - eye.z, size * 0.47F, BAND * 0.6F * o, -t * 4F, 1, 1, 1);
            // 狭間から零れる光の粒
            if (t < PASS && mc.level.random.nextInt(2) == 0) {
                double a = mc.level.random.nextDouble() * Math.PI * 2, r = size * 0.5;
                mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, x + Math.cos(a) * r, y, z + Math.sin(a) * r, 0, -0.02, 0);
            }
        }
        buffers.endBatch();
    }

    /** 体を囲む帯(縦の板を SEGMENTS 枚、輪に並べる。内と外の両面)。 */
    private static void band(PoseStack pose, VertexConsumer vc, double x, double y, double z, float r, float h, float spin, float cr, float cg, float cb) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS, a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            float x0 = (float) (Math.cos(a0) * r), z0 = (float) (Math.sin(a0) * r), x1 = (float) (Math.cos(a1) * r), z1 = (float) (Math.sin(a1) * r);
            float u0 = (float) i / SEGMENTS, u1 = (float) (i + 1) / SEGMENTS;
            float hy = h / 2;
            vb(vc, p, m, x0, -hy, z0, u0, 1, cr, cg, cb);
            vb(vc, p, m, x1, -hy, z1, u1, 1, cr, cg, cb);
            vb(vc, p, m, x1, hy, z1, u1, 0, cr, cg, cb);
            vb(vc, p, m, x0, hy, z0, u0, 0, cr, cg, cb);
            vb(vc, p, m, x0, hy, z0, u0, 0, cr, cg, cb);
            vb(vc, p, m, x1, hy, z1, u1, 0, cr, cg, cb);
            vb(vc, p, m, x1, -hy, z1, u1, 1, cr, cg, cb);
            vb(vc, p, m, x0, -hy, z0, u0, 1, cr, cg, cb);
        }
        pose.popPose();
    }

    private static void vb(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float x, float y, float z, float u, float v, float r, float g, float b) {
        vc.addVertex(m, x, y, z).setColor(r, g, b, 1F).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
    }

    private static float ease(float k) {
        k = Mth.clamp(k, 0, 1);
        return 1 - (1 - k) * (1 - k) * (1 - k);
    }

    private static void quad(PoseStack pose, VertexConsumer vc, float w, float h, float r, float g, float b, float a, float z) {
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        float x = w / 2, y = h / 2;
        v(vc, p, m, -x, -y, z, 0, 1, r, g, b, a);
        v(vc, p, m, x, -y, z, 1, 1, r, g, b, a);
        v(vc, p, m, x, y, z, 1, 0, r, g, b, a);
        v(vc, p, m, -x, y, z, 0, 0, r, g, b, a);
        v(vc, p, m, -x, y, z, 0, 0, r, g, b, a);
        v(vc, p, m, x, y, z, 1, 0, r, g, b, a);
        v(vc, p, m, x, -y, z, 1, 1, r, g, b, a);
        v(vc, p, m, -x, -y, z, 0, 1, r, g, b, a);
    }

    private static void quad(PoseStack pose, VertexConsumer vc, float w, float h, float r, float g, float b, float z) {
        quad(pose, vc, w, h, r, g, b, 1F, z);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float x, float y, float z, float u, float vv, float r, float g, float b, float a) {
        vc.addVertex(m, x, y, z).setColor(r, g, b, a).setUv(u, vv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 0, 1);
    }

    /** 残さない側(keep = 1 なら面より下、−1 なら上)の頂点を面へ押し潰す。座標はカメラからの相対。 */
    private record Clip(VertexConsumer to, double y0, int keep) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (keep > 0 ? y < y0 : y > y0) y = (float) y0;
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            to.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        START.clear();
        WORN.clear();
    }
}
