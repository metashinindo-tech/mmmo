package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.desaria.DomainFxPayload;
import com.mmmo.desaria.Wish;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * 領域型デザリアの結界の見た目(依頼者の指示 2026-11-14: バニラの粒でなく自作。2026-11-20: 魔法陣をやめて結界のドーム。絵は tools/gen_domain_fx.py)。
 * 半透明の膜の半球(六角の格子と流れる帯。縁ほど濃い)で周りを閉じ込め、中の地面を願いごとの「別の世界」の模様で覆う。
 * 中にいると膜を通して見える空と景色が願いの色に染まる。膜が地面と接する所に光の帯、中を動く物(願いごとの動き)。
 * 張った時は光る膜が広がって現れ、終わりは薄れて消える。ルールは持ち主に付いて動く。中身はサーバーの Domain が DomainFxPayload で送る。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class DomainRender {

    /** 現れる・消える長さ(tick)、膜の分け数(周り・高さ)、地面の分け数(輪)、動く物の上限。 */
    public static final int APPEAR = 14, FADE = 20, SLICES = 48, STACKS = 14, FLOOR_RINGS = 6, MOTE_MAX = 48;
    /** 地面から浮かす高さ、膜と地面の模様の 1 枚の大きさ(ブロック)、帯の高さ。 */
    public static final float LIFT = 0.06F, TILE = 6F, SEAM_HEIGHT = 0.9F;
    /** 膜の濃さ(外から・中から。縁ほど濃くなる分を足す)、地面の濃さ、膜の色の暗さ(1 = 願いの色のまま)。 */
    public static final float VEIL_OUT = 0.28F, VEIL_IN = 0.55F, VEIL_EDGE = 0.6F, FLOOR_ALPHA = 0.7F, VEIL_SHADE = 0.6F;
    /** 足し合わせの光(帯・張る時の光)の明るさ。 */
    public static final float GLOW = 0.75F;

    private static final ResourceLocation DOME = Mmmo.id("textures/fx/domain_dome.png"), SEAM = Mmmo.id("textures/fx/domain_seam.png");

    private static final class Mote {
        double x, y, z, vx, vy, vz;
        int age, life;
        float size, spin, phase;
    }

    private static final class Fx {
        int serial, owner;
        double x, y, z;
        float radius;
        Wish wish;
        int color;
        long start, end;
        boolean rule;
        final List<Mote> motes = new ArrayList<>();
    }

    private static final Map<Integer, Fx> FX = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private DomainRender() {}

    public static void set(DomainFxPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (p.ticksLeft() <= 0) {
            Fx f = FX.get(p.serial());
            if (f != null) f.end = Math.min(f.end, now);
            return;
        }
        Wish[] wishes = Wish.values();
        Fx f = FX.computeIfAbsent(p.serial(), k -> {
            Fx n = new Fx();
            n.start = now;
            return n;
        });
        f.serial = p.serial();
        f.owner = p.owner();
        f.x = p.x();
        f.y = p.y();
        f.z = p.z();
        f.radius = p.radius();
        f.wish = wishes[Mth.clamp(p.wish(), 0, wishes.length - 1)];
        f.color = p.color();
        f.end = now + p.ticksLeft();
        f.rule = p.rule();
    }

    private static ResourceLocation floor(Wish w) {
        return Mmmo.id("textures/fx/domain_floor_" + w.id() + ".png");
    }

    private static ResourceLocation mote(Wish w) {
        return Mmmo.id("textures/fx/domain_mote_" + w.id() + ".png");
    }

    /** ルールは持ち主の今の位置。 */
    private static Vec3 center(Fx f, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (f.rule && mc.level != null && mc.level.getEntity(f.owner) instanceof Entity e) return e.getPosition(partial);
        return new Vec3(f.x, f.y, f.z);
    }

    /** 明るさ(現れて薄れる)と広がり。 */
    private static float alpha(Fx f, float t) {
        float in = Mth.clamp((t - f.start) / APPEAR, 0, 1);
        float out = Mth.clamp((f.end - t) / FADE, 0, 1);
        return Math.min(in, out);
    }

    private static float grow(Fx f, float t) {
        float k = Mth.clamp((t - f.start) / APPEAR, 0, 1);
        return 1 - (1 - k) * (1 - k) * (1 - k);
    }

    // ---- 動く物(願いごと)

    private static void spawn(Fx f, Vec3 c) {
        if (f.motes.size() >= MOTE_MAX) return;
        Mote m = new Mote();
        double a = RANDOM.nextDouble() * Math.PI * 2, r = Math.sqrt(RANDOM.nextDouble()) * f.radius * 0.95;
        m.x = c.x + Math.cos(a) * r;
        m.z = c.z + Math.sin(a) * r;
        m.y = c.y;
        m.phase = RANDOM.nextFloat() * 6.28F;
        switch (f.wish) {
            case STRIKE -> { // 上から刃が降る
                m.y += 4 + RANDOM.nextDouble() * 2;
                m.vy = -0.28;
                m.life = 22;
                m.size = 0.7F;
            }
            case TENACITY -> { // 炎が昇る
                m.vy = 0.05 + RANDOM.nextDouble() * 0.03;
                m.life = 30;
                m.size = 0.45F;
            }
            case GUARD -> { // 光の柱が立つ
                m.life = 40;
                m.size = 0.5F;
            }
            case FREEDOM -> { // 羽が舞い上がる
                m.y += 0.3;
                m.vy = 0.04;
                m.life = 50;
                m.size = 0.45F;
            }
            case BOND -> { // 心が昇る
                m.y += 0.4;
                m.vy = 0.025;
                m.life = 45;
                m.size = 0.4F;
            }
            case INQUIRY -> { // 歯車が浮かんで回る
                m.y += 1.0 + RANDOM.nextDouble();
                m.life = 60;
                m.size = 0.6F;
                m.spin = (RANDOM.nextBoolean() ? 1 : -1) * 3F;
            }
            case WEALTH -> { // 金貨が降る
                m.y += 3 + RANDOM.nextDouble() * 1.5;
                m.vy = -0.12;
                m.life = 34;
                m.size = 0.35F;
            }
            case DOMINION -> { // 闇の靄が渦を巻く
                m.y += 0.3 + RANDOM.nextDouble();
                m.life = 60;
                m.size = 1.2F;
            }
        }
        f.motes.add(m);
    }

    private static void moveMotes(Fx f, Vec3 c) {
        for (Iterator<Mote> it = f.motes.iterator(); it.hasNext(); ) {
            Mote m = it.next();
            if (++m.age >= m.life) {
                it.remove();
                continue;
            }
            switch (f.wish) {
                case FREEDOM -> {
                    m.vx = Math.sin(m.age * 0.15 + m.phase) * 0.03;
                    m.vz = Math.cos(m.age * 0.12 + m.phase) * 0.03;
                }
                case DOMINION -> {
                    double dx = m.x - c.x, dz = m.z - c.z, d = Math.max(0.5, Math.sqrt(dx * dx + dz * dz));
                    m.vx = -dz / d * 0.06;
                    m.vz = dx / d * 0.06;
                }
                default -> { }
            }
            m.x += m.vx;
            m.y += m.vy;
            m.z += m.vz;
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        long now = mc.level.getGameTime();
        for (Iterator<Fx> it = FX.values().iterator(); it.hasNext(); ) {
            Fx f = it.next();
            if (now > f.end + 1) {
                it.remove();
                continue;
            }
            Vec3 c = center(f, 1F);
            moveMotes(f, c);
            if (now < f.end - FADE / 2) {
                int n = Math.max(1, Math.round(f.radius * f.radius / 40F));
                for (int i = 0; i < n; i++) if (RANDOM.nextFloat() < 0.5F) spawn(f, c);
            }
        }
    }

    // ---- 描く

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || FX.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float t = mc.level.getGameTime() + partial;
        Camera cam = event.getCamera();
        Vec3 eye = cam.getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Fx f : FX.values()) {
            Vec3 c = center(f, partial);
            if (c.distanceToSqr(eye) > 160 * 160) continue;
            float a = alpha(f, t) * GLOW;
            if (a <= 0) continue;
            float r = f.radius * grow(f, t);
            float cr = ((f.color >> 16) & 255) / 255F, cg = ((f.color >> 8) & 255) / 255F, cb = (f.color & 255) / 255F;
            float ar = alpha(f, t);
            float k = Mth.clamp((t - f.start) / APPEAR, 0, 1);
            Vec3 off = new Vec3(c.x - eye.x, c.y - eye.y + LIFT, c.z - eye.z);
            boolean inside = off.lengthSqr() < r * r;
            pose.pushPose();
            pose.translate(off.x, off.y, off.z);
            // 中の地面(願いごとの別の世界)
            disk(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(floor(f.wish))), r, t, cr, cg, cb, ar * FLOOR_ALPHA);
            // 結界の膜(半透明。縁ほど濃い。中からは濃く見えて景色が染まる)
            dome(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(DOME)), off, r, t, cr * VEIL_SHADE, cg * VEIL_SHADE, cb * VEIL_SHADE,
                    ar * (inside ? VEIL_IN : VEIL_OUT), ar * VEIL_EDGE, false);
            // 張る時の光る膜(広がりながら薄れる)
            if (k < 1) {
                float flash = (1 - k) * (1 - k) * a;
                dome(pose, buffers.getBuffer(RenderType.eyes(DOME)), off, r, t, cr * flash, cg * flash, cb * flash, 1, 0, true);
            }
            // 膜が地面と接する所の光の帯(脈打つ)
            float pulse = 0.65F + 0.35F * Mth.sin(t * 0.15F);
            seam(pose, buffers.getBuffer(RenderType.eyes(SEAM)), r, t, cr * a * pulse, cg * a * pulse, cb * a * pulse);
            pose.popPose();
            // 動く物
            VertexConsumer vc = buffers.getBuffer(RenderType.eyes(mote(f.wish)));
            for (Mote m : f.motes) {
                float life = Mth.clamp(Math.min(m.age / 5F, (m.life - m.age) / 8F), 0, 1) * a;
                if (life <= 0) continue;
                pose.pushPose();
                pose.translate(m.x - eye.x, m.y - eye.y, m.z - eye.z);
                // 縦はそのままで、こちらを向く(刃は下を、柱は上を向いたまま)
                pose.mulPose(Axis.YP.rotationDegrees(-cam.getYRot()));
                float w = m.size, h = m.size;
                if (f.wish == Wish.GUARD) {
                    h = 2.4F * Mth.clamp(m.age / 8F, 0, 1);
                    w = 0.35F;
                }
                if (f.wish == Wish.WEALTH) w *= Math.abs(Mth.cos((m.age + partial) * 0.3F + m.phase));
                if (m.spin != 0) pose.mulPose(Axis.ZP.rotationDegrees((m.age + partial) * m.spin));
                billboard(pose, vc, w, h, f.wish == Wish.GUARD, cr * life, cg * life, cb * life);
                pose.popPose();
            }
        }
        buffers.endBatch();
    }

    /**
     * 膜の半球(半径 r)。濃さ = base + edge × 縁らしさ(目から見て膜が横向きになる所ほど濃い)。add = 足し合わせの光(色に明るさを入れて渡す)。
     * 模様は上へ流れる。
     */
    private static void dome(PoseStack pose, VertexConsumer vc, Vec3 off, float r, float t, float red, float green, float blue, float base, float edge, boolean add) {
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        float around = Math.max(4, Math.round((float) (Math.PI * 2 * r / TILE)));
        float up = Math.max(1, (float) (Math.PI / 2 * r / TILE));
        float scroll = t * 0.004F;
        for (int j = 0; j < STACKS; j++) {
            double e0 = j * Math.PI / 2 / STACKS, e1 = (j + 1) * Math.PI / 2 / STACKS;
            for (int i = 0; i < SLICES; i++) {
                double a0 = i * Math.PI * 2 / SLICES, a1 = (i + 1) * Math.PI * 2 / SLICES;
                float u0 = around * i / SLICES, u1 = around * (i + 1) / SLICES;
                float v0 = up * (1 - (float) j / STACKS) + scroll, v1 = up * (1 - (float) (j + 1) / STACKS) + scroll;
                float[] q0 = sphere(r, a0, e0), q1 = sphere(r, a1, e0), q2 = sphere(r, a1, e1), q3 = sphere(r, a0, e1);
                float w0 = veil(off, q0, r, base, edge), w1 = veil(off, q1, r, base, edge), w2 = veil(off, q2, r, base, edge), w3 = veil(off, q3, r, base, edge);
                // 表と裏(中からも外からも見える)
                quad(vc, p, m, q0, q1, q2, q3, u0, u1, v0, v1, red, green, blue, w0, w1, w2, w3, add);
                quad(vc, p, m, q3, q2, q1, q0, u0, u1, v1, v0, red, green, blue, w3, w2, w1, w0, add);
            }
        }
    }

    private static float[] sphere(float r, double around, double elev) {
        return new float[] {(float) (Math.cos(around) * Math.cos(elev) * r), (float) (Math.sin(elev) * r), (float) (Math.sin(around) * Math.cos(elev) * r)};
    }

    /** 膜の点の濃さ: 目から見て膜が横向きになる所(縁)ほど濃い。 */
    private static float veil(Vec3 off, float[] q, float r, float base, float edge) {
        double vx = off.x + q[0], vy = off.y + q[1], vz = off.z + q[2];
        double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (len < 1e-4) return base;
        double dot = Math.abs((vx * q[0] + vy * q[1] + vz * q[2]) / (len * r));
        float rim = (float) Math.pow(1 - dot, 1.5);
        return Mth.clamp(base + edge * rim, 0, 1);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float[] q0, float[] q1, float[] q2, float[] q3, float u0, float u1, float v0, float v1,
                             float red, float green, float blue, float w0, float w1, float w2, float w3, boolean add) {
        // 足し合わせの光は濃さを色に掛ける(不透明度は使われない)
        vertex(vc, p, m, q0[0], q0[1], q0[2], u0, v0, add ? red * w0 : red, add ? green * w0 : green, add ? blue * w0 : blue, add ? 1 : w0);
        vertex(vc, p, m, q1[0], q1[1], q1[2], u1, v0, add ? red * w1 : red, add ? green * w1 : green, add ? blue * w1 : blue, add ? 1 : w1);
        vertex(vc, p, m, q2[0], q2[1], q2[2], u1, v1, add ? red * w2 : red, add ? green * w2 : green, add ? blue * w2 : blue, add ? 1 : w2);
        vertex(vc, p, m, q3[0], q3[1], q3[2], u0, v1, add ? red * w3 : red, add ? green * w3 : green, add ? blue * w3 : blue, add ? 1 : w3);
    }

    /** 中の地面を覆う円(模様は世界の向きに揃えて敷く。縁へ少し薄く)。 */
    private static void disk(PoseStack pose, VertexConsumer vc, float r, float t, float red, float green, float blue, float alpha) {
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        float drift = t * 0.002F;
        for (int j = 0; j < FLOOR_RINGS; j++) {
            float r0 = r * j / FLOOR_RINGS, r1 = r * (j + 1) / FLOOR_RINGS;
            float w0 = alpha * (1 - 0.35F * j / FLOOR_RINGS), w1 = alpha * (1 - 0.35F * (j + 1) / FLOOR_RINGS);
            for (int i = 0; i < SLICES; i++) {
                double a0 = i * Math.PI * 2 / SLICES, a1 = (i + 1) * Math.PI * 2 / SLICES;
                float x00 = (float) Math.cos(a0) * r0, z00 = (float) Math.sin(a0) * r0, x01 = (float) Math.cos(a1) * r0, z01 = (float) Math.sin(a1) * r0;
                float x10 = (float) Math.cos(a0) * r1, z10 = (float) Math.sin(a0) * r1, x11 = (float) Math.cos(a1) * r1, z11 = (float) Math.sin(a1) * r1;
                // 上向きと下向き
                vertex(vc, p, m, x00, 0, z00, x00 / TILE + drift, z00 / TILE, red, green, blue, w0);
                vertex(vc, p, m, x10, 0, z10, x10 / TILE + drift, z10 / TILE, red, green, blue, w1);
                vertex(vc, p, m, x11, 0, z11, x11 / TILE + drift, z11 / TILE, red, green, blue, w1);
                vertex(vc, p, m, x01, 0, z01, x01 / TILE + drift, z01 / TILE, red, green, blue, w0);
                vertex(vc, p, m, x01, 0, z01, x01 / TILE + drift, z01 / TILE, red, green, blue, w0);
                vertex(vc, p, m, x11, 0, z11, x11 / TILE + drift, z11 / TILE, red, green, blue, w1);
                vertex(vc, p, m, x10, 0, z10, x10 / TILE + drift, z10 / TILE, red, green, blue, w1);
                vertex(vc, p, m, x00, 0, z00, x00 / TILE + drift, z00 / TILE, red, green, blue, w0);
            }
        }
    }

    /** 膜が地面と接する所の光の帯(内からも外からも見える。横へ流れる)。 */
    private static void seam(PoseStack pose, VertexConsumer vc, float r, float t, float red, float green, float blue) {
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        float around = Math.max(4, Math.round((float) (Math.PI * 2 * r / TILE)));
        float scroll = t * 0.01F;
        float h = Math.min(SEAM_HEIGHT, r * 0.3F);
        for (int i = 0; i < SLICES; i++) {
            double a0 = i * Math.PI * 2 / SLICES, a1 = (i + 1) * Math.PI * 2 / SLICES;
            float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r, x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
            float u0 = around * i / SLICES + scroll, u1 = around * (i + 1) / SLICES + scroll;
            vertex(vc, p, m, x0, 0, z0, u0, 1, red, green, blue, 1);
            vertex(vc, p, m, x1, 0, z1, u1, 1, red, green, blue, 1);
            vertex(vc, p, m, x1, h, z1, u1, 0, red, green, blue, 1);
            vertex(vc, p, m, x0, h, z0, u0, 0, red, green, blue, 1);
            vertex(vc, p, m, x0, h, z0, u0, 0, red, green, blue, 1);
            vertex(vc, p, m, x1, h, z1, u1, 0, red, green, blue, 1);
            vertex(vc, p, m, x1, 0, z1, u1, 1, red, green, blue, 1);
            vertex(vc, p, m, x0, 0, z0, u0, 1, red, green, blue, 1);
        }
    }

    /** こちらを向く板(bottom = 足元が原点)。 */
    private static void billboard(PoseStack pose, VertexConsumer vc, float w, float h, boolean bottom, float red, float green, float blue) {
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        float y0 = bottom ? 0 : -h / 2, y1 = bottom ? h : h / 2, x = w / 2;
        vertex(vc, p, m, -x, y0, 0, 0, 1, red, green, blue);
        vertex(vc, p, m, x, y0, 0, 1, 1, red, green, blue);
        vertex(vc, p, m, x, y1, 0, 1, 0, red, green, blue);
        vertex(vc, p, m, -x, y1, 0, 0, 0, red, green, blue);
        vertex(vc, p, m, -x, y1, 0, 0, 0, red, green, blue);
        vertex(vc, p, m, x, y1, 0, 1, 0, red, green, blue);
        vertex(vc, p, m, x, y0, 0, 1, 1, red, green, blue);
        vertex(vc, p, m, -x, y0, 0, 0, 1, red, green, blue);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float x, float y, float z, float u, float v, float r, float g, float b) {
        vertex(vc, p, m, x, y, z, u, v, r, g, b, 1F);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float x, float y, float z, float u, float v, float r, float g, float b, float alpha) {
        vc.addVertex(m, x, y, z).setColor(r, g, b, alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        FX.clear();
    }
}
