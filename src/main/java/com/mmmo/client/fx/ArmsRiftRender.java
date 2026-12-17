package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.desaria.ArmsRiftPayload;
import com.mmmo.desaria.Desarias;
import com.mmmo.skill.Tricks;
import com.mmmo.skill.fx.RiftStrikePayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * 異次元の裂け目(依頼者の指示 2026-11-19)。絵は tools/gen_rift_fx.py。
 * 呼び出す(武具型デザリアの顕現): 手元(手の少し先)に裂け目が開き、剣が持ち手の方からゆっくり手の中へせり出してくる。
 *   裂け目は持ち主の手と向きについて動く。出切る時刻(Desarias.SUMMON_TICKS)にサーバーが武器を手に渡し、裂け目は閉じる。
 * しまう: 手の脇に小さな裂け目が開き、剣が飛び込んで閉じる。中身はサーバーの Desarias が ArmsRiftPayload で送る。
 * 刺す(暗殺者の専用スキル「裂け目刺し」): 敵の背後の斜め上に裂け目が開き、刃先が覗き、少し引いてから背中へ突き刺さり、抜けて閉じる。
 *   刺さる時刻(Tricks.RIFT_STRIKE_DELAY)にサーバーが傷を与える。中身は skill/Tricks が RiftStrikePayload で送る。
 * 裂け目の向こうへ隠れている刃は、裂け目の面へ押し潰して(Clip)、その上を裂け目の闇で覆う(刃を先に描き、裂け目を後から重ねる)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ArmsRiftRender {

    /** 呼び出し(tick): 開き終わる・剣がせり出し始める・出切る(= 手に渡る)・閉じ終わる。 */
    public static final int OPEN = 5, EMERGE0 = 4, EMERGE1 = Desarias.SUMMON_TICKS, END = Desarias.SUMMON_TICKS + 8;
    /** しまう(tick): 開く・剣が飛び込み終わる・閉じ終わる。 */
    public static final int STOW_OPEN = 4, STOW_IN = 9, STOW_END = 16;
    /** 刺す(tick): 開き終わる・刃先が覗き終わる・引き終わる・刺さる(= 傷)・刺したまま・抜け終わる・閉じ終わる。 */
    public static final int S_OPEN = 4, S_HIT = Tricks.RIFT_STRIKE_DELAY, S_PEEK = S_HIT - 4, S_PULL = S_HIT - 2, S_HOLD = S_HIT + 3, S_BACK = S_HIT + 7, S_END = S_HIT + 12;
    /** 裂け目の幅と高さ(ブロック)、ひびの大きさ、欠片の上限。 */
    public static final float RIFT_W = 0.9F, RIFT_H = 1.8F, CRACK = 2.6F;
    public static final int SHARD_MAX = 40;
    /** 置いた品の絵の剣の長さ(大きさ 1 で、刃を縦に起こした時。ブロック)。 */
    public static final float BLADE_LEN = 1.3F;
    /** 呼び出しの剣の大きさ、手から裂け目までの間(= 剣の長さ)。 */
    public static final float SUMMON_SCALE = 0.85F, SUMMON_GAP = BLADE_LEN * SUMMON_SCALE;
    /** 刺す刃の大きさ(裂け目の大きさに対して。短剣でも遠目に見えるように)。 */
    public static final float STRIKE_BLADE = 1.4F;
    /** 一人称の呼び出しの剣の向きのずらし(度。右へ・上へ)。 */
    public static final float FP_YAW = 25F, FP_PITCH = -40F;

    private static final ResourceLocation VOID = Mmmo.id("textures/fx/rift_void.png"), EDGE = Mmmo.id("textures/fx/rift_edge.png"),
            CRACKS = Mmmo.id("textures/fx/rift_crack.png"), SHARD = Mmmo.id("textures/fx/rift_shard.png");

    private enum Mode { SUMMON, STOW, STRIKE }

    private static final class Shard {
        double x, y, z;
        int age, life;
        float size;
    }

    private static final class Fx {
        int owner = -1;
        Mode mode;
        ItemStack stack;
        int color;
        float yaw, pitch, scale, reach;
        double x, y, z;
        long start;
        final List<Shard> shards = new ArrayList<>();
    }

    private static final List<Fx> FX = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private ArmsRiftRender() {}

    public static void add(ArmsRiftPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Fx f = new Fx();
        f.owner = p.owner();
        f.mode = p.summon() ? Mode.SUMMON : Mode.STOW;
        f.stack = p.stack();
        f.color = p.color();
        f.yaw = p.yaw();
        f.scale = p.summon() ? 0.75F : 0.55F;
        f.x = p.x();
        f.y = p.y();
        f.z = p.z();
        f.start = mc.level.getGameTime();
        if (f.mode == Mode.SUMMON) follow(f, 1F);
        FX.add(f);
    }

    /** その人の手元の裂け目から刃がせり出している途中か(出切るまで手の魔装の刃を描かない: client/mixin/RenderItemBaseMixin)。 */
    public static boolean emerging(int owner) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || FX.isEmpty()) return false;
        long now = mc.level.getGameTime();
        for (Fx f : FX) if (f.owner == owner && f.mode == Mode.SUMMON && now - f.start < EMERGE1) return true;
        return false;
    }

    /** 刺す裂け目(暗殺者の裂け目刺し)。 */
    public static void strike(RiftStrikePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Fx f = new Fx();
        f.mode = Mode.STRIKE;
        f.stack = p.stack();
        f.color = p.color();
        f.yaw = p.yaw();
        f.pitch = p.pitch();
        f.scale = p.size();
        f.reach = p.reach();
        f.x = p.x();
        f.y = p.y();
        f.z = p.z();
        f.start = mc.level.getGameTime();
        FX.add(f);
    }

    private static int end(Fx f) {
        return switch (f.mode) {
            case SUMMON -> END;
            case STOW -> STOW_END;
            case STRIKE -> S_END;
        };
    }

    /** 裂け目の開き具合(0〜1)。 */
    private static float open(Fx f, float t) {
        int open, close0;
        switch (f.mode) {
            case SUMMON -> {
                open = OPEN;
                close0 = EMERGE1;
            }
            case STOW -> {
                open = STOW_OPEN;
                close0 = STOW_IN;
            }
            default -> {
                open = S_OPEN;
                close0 = S_BACK;
            }
        }
        if (t < open) return ease(t / open);
        if (t < close0) return 1;
        return 1 - ease(Mth.clamp((t - close0) / (end(f) - close0), 0, 1));
    }

    private static float ease(float k) {
        k = Mth.clamp(k, 0, 1);
        return 1 - (1 - k) * (1 - k) * (1 - k);
    }

    private static float smooth(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** 向き(yaw・pitch。Minecraft と同じ: pitch は下向きが正)の単位ベクトル。 */
    private static Vec3 dir(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
    }

    private static Vec3 forward(float yaw) {
        return dir(yaw, 0);
    }

    private static Vec3 right(float yaw) {
        double r = Math.toRadians(yaw);
        return new Vec3(-Math.cos(r), 0, -Math.sin(r));
    }

    /** 持ち主の利き手の辺り(本人の一人称は目の前の右下)。 */
    private static Vec3 hand(Fx f, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(f.owner);
        if (e == null) return new Vec3(f.x, f.y, f.z);
        if (firstPerson(e)) {
            Vec3 look = e.getViewVector(partial), side = look.cross(new Vec3(0, 1, 0));
            side = side.lengthSqr() < 1e-4 ? right(e.getYRot()) : side.normalize();
            return e.getEyePosition(partial).add(look.scale(0.5)).add(side.scale(0.35)).add(0, -0.3, 0);
        }
        float body = e instanceof LivingEntity le ? Mth.rotLerp(partial, le.yBodyRotO, le.yBodyRot) : e.getYRot();
        return e.getPosition(partial).add(forward(body).scale(0.3)).add(right(body).scale(0.38)).add(0, 0.8, 0);
    }

    private static boolean firstPerson(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e == mc.player && mc.options.getCameraType().isFirstPerson();
    }

    /** 呼び出しの剣の向き(刃先の向き): 一人称は見ている向きから右上へ起こす(真っ直ぐ前だと刃が柄の陰に隠れる)、ほかは体の前で少し上向き。 */
    private static void aim(Fx f, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(f.owner);
        if (e == null) return;
        if (firstPerson(e)) {
            f.yaw = e.getViewYRot(partial) + FP_YAW;
            f.pitch = Mth.clamp(e.getViewXRot(partial) + FP_PITCH, -89F, 89F);
        } else {
            f.yaw = e instanceof LivingEntity le ? Mth.rotLerp(partial, le.yBodyRotO, le.yBodyRot) : e.getYRot();
            f.pitch = -20F;
        }
    }

    /** 呼び出しの裂け目を持ち主の手の先へ動かす。 */
    private static void follow(Fx f, float partial) {
        aim(f, partial);
        Vec3 c = hand(f, partial).add(dir(f.yaw, f.pitch).scale(SUMMON_GAP));
        f.x = c.x;
        f.y = c.y;
        f.z = c.z;
    }

    // ---- 欠片(裂け目へ吸い込まれる)

    private static void spawn(Fx f) {
        if (f.shards.size() >= SHARD_MAX) return;
        Shard s = new Shard();
        double a = RANDOM.nextDouble() * Math.PI * 2, b = (RANDOM.nextDouble() - 0.5) * Math.PI, r = (1.4 + RANDOM.nextDouble()) * f.scale;
        s.x = f.x + Math.cos(a) * Math.cos(b) * r;
        s.y = f.y + Math.sin(b) * r * 1.2;
        s.z = f.z + Math.sin(a) * Math.cos(b) * r;
        s.life = 8 + RANDOM.nextInt(5);
        s.size = (0.12F + RANDOM.nextFloat() * 0.12F) * f.scale;
        f.shards.add(s);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused() || FX.isEmpty()) return;
        long now = mc.level.getGameTime();
        for (Iterator<Fx> it = FX.iterator(); it.hasNext(); ) {
            Fx f = it.next();
            long t = now - f.start;
            if (t > end(f) + 1) {
                it.remove();
                continue;
            }
            if (f.mode == Mode.SUMMON) follow(f, 1F);
            for (Iterator<Shard> si = f.shards.iterator(); si.hasNext(); ) {
                Shard s = si.next();
                if (++s.age >= s.life) {
                    si.remove();
                    continue;
                }
                // 真ん中へ寄りながら、裂け目の周りを回る
                double k = 1.0 / (s.life - s.age + 1);
                double dx = f.x - s.x, dy = f.y - s.y, dz = f.z - s.z;
                s.x += dx * k * 1.4 - dz * 0.08;
                s.y += dy * k * 1.4;
                s.z += dz * k * 1.4 + dx * 0.08;
            }
            int until = switch (f.mode) {
                case SUMMON -> EMERGE1;
                case STOW -> STOW_IN;
                case STRIKE -> S_BACK;
            };
            if (t < until) for (int i = 0; i < 2; i++) spawn(f);
        }
    }

    // ---- 描く

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || FX.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long now = mc.level.getGameTime();
        Camera cam = event.getCamera();
        Vec3 eye = cam.getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        // 先に刃(裂け目の向こうの部分は、後から描く裂け目の闇が隠す)
        for (Fx f : FX) {
            float t = now - f.start + partial;
            if (t < 0 || t > end(f) || eye.distanceToSqr(f.x, f.y, f.z) > 96 * 96) continue;
            if (f.mode == Mode.SUMMON) follow(f, partial);
            float cr = ((f.color >> 16) & 255) / 255F, cg = ((f.color >> 8) & 255) / 255F, cb = (f.color & 255) / 255F;
            sword(f, t, partial, eye, cam, pose, buffers, cr, cg, cb);
        }
        buffers.endBatch();
        for (Fx f : FX) {
            float t = now - f.start + partial;
            if (t < 0 || t > end(f) || eye.distanceToSqr(f.x, f.y, f.z) > 96 * 96) continue;
            float o = open(f, t);
            float cr = ((f.color >> 16) & 255) / 255F, cg = ((f.color >> 8) & 255) / 255F, cb = (f.color & 255) / 255F;
            // 裂け目(向きに立つ板。裏からも見える)
            if (o > 0.01F) {
                float wob = 1 + 0.06F * Mth.sin(t * 0.9F), pulse = 0.75F + 0.25F * Mth.sin(t * 0.6F);
                // 刺さった瞬間は縁が強く光る
                if (f.mode == Mode.STRIKE && t >= S_HIT && t < S_HIT + 3) pulse += 0.8F * (1 - (t - S_HIT) / 3F);
                float w = RIFT_W * f.scale * o * wob, h = RIFT_H * f.scale * (0.35F + 0.65F * o);
                pose.pushPose();
                pose.translate(f.x - eye.x, f.y - eye.y, f.z - eye.z);
                pose.mulPose(Axis.YP.rotationDegrees(-f.yaw));
                pose.mulPose(Axis.XP.rotationDegrees(f.pitch));
                float ca = 0.7F * o, cs = CRACK * f.scale * (0.6F + 0.4F * o);
                quad(pose, buffers.getBuffer(RenderType.eyes(CRACKS)), cs, cs, cr * ca, cg * ca, cb * ca, 1F, 0.01F);
                quad(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(VOID)), w, h, 1, 1, 1, Mth.clamp(o * 1.3F, 0, 1), 0F);
                float ea = o * pulse;
                quad(pose, buffers.getBuffer(RenderType.eyes(EDGE)), w * 1.06F, h * 1.03F, Math.min(1, cr * ea), Math.min(1, cg * ea), Math.min(1, cb * ea), 1F, -0.01F);
                pose.popPose();
            }
            // 吸い込まれる欠片
            VertexConsumer sc = buffers.getBuffer(RenderType.eyes(SHARD));
            for (Shard s : f.shards) {
                float life = Mth.clamp(Math.min(s.age / 2F, (s.life - s.age) / 3F), 0, 1);
                pose.pushPose();
                pose.translate(s.x - eye.x, s.y - eye.y, s.z - eye.z);
                pose.mulPose(Axis.YP.rotationDegrees(-cam.getYRot()));
                pose.mulPose(Axis.XP.rotationDegrees(cam.getXRot()));
                quad(pose, sc, s.size, s.size * 1.6F, cr * life, cg * life, cb * life, 1F, 0F);
                pose.popPose();
            }
            // 刺さった所の光
            if (f.mode == Mode.STRIKE && t >= S_HIT && t < S_HIT + 4 && !f.stack.isEmpty()) {
                float k = 1 - (t - S_HIT) / 4F;
                Vec3 at = new Vec3(f.x, f.y, f.z).add(dir(f.yaw, f.pitch).scale(f.reach));
                pose.pushPose();
                pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
                pose.mulPose(Axis.YP.rotationDegrees(-cam.getYRot()));
                pose.mulPose(Axis.XP.rotationDegrees(cam.getXRot()));
                quad(pose, sc, 1.4F * k + 0.4F, 1.4F * k + 0.4F, cr * k, cg * k, cb * k, 1F, 0F);
                pose.popPose();
            }
        }
        buffers.endBatch();
    }

    /**
     * 刃。呼び出し = 持ち手の方から手の中へゆっくりせり出す、しまう = 手から裂け目へ飛び込む、
     * 刺す = 刃先が覗き、少し引いて、背中へ突き刺さり、抜ける。後ろに光を引く。
     */
    private static void sword(Fx f, float t, float partial, Vec3 eye, Camera cam, PoseStack pose, MultiBufferSource.BufferSource buffers, float cr, float cg, float cb) {
        if (f.stack.isEmpty()) return;
        Vec3 c = new Vec3(f.x, f.y, f.z);
        Vec3 at, d;
        float scale, spin, glow;
        switch (f.mode) {
            case SUMMON -> {
                // 刃先は裂け目の向こう、持ち手が先に出て手の中へ。出切った時に刃先が裂け目の面に来る
                if (t < EMERGE0 || t >= EMERGE1) return;
                d = dir(f.yaw, f.pitch);
                float k = smooth((t - EMERGE0) / (EMERGE1 - EMERGE0));
                scale = SUMMON_SCALE;
                float half = BLADE_LEN * scale / 2;
                // 中心: 始め = 裂け目の面 + 半分(全部向こう側)、終わり = 裂け目の面 − 半分(全部こちら側 = 持ち手が手元)
                at = c.add(d.scale(half * (1 - 2 * k)));
                spin = 0;
                glow = 0.5F;
            }
            case STOW -> {
                if (t >= STOW_IN) return;
                Vec3 hand = hand(f, partial);
                float k = Mth.clamp(t / STOW_IN, 0, 1), e = k * k;
                at = hand.lerp(c, e);
                d = c.subtract(hand);
                scale = 1 - 0.65F * e;
                spin = -300 * e;
                glow = 0.6F;
            }
            default -> {
                if (t >= S_BACK) return;
                d = dir(f.yaw, f.pitch);
                scale = f.scale * STRIKE_BLADE;
                float half = BLADE_LEN * scale / 2;
                // 刃先の位置(裂け目の面からの距離): 覗く 0.55 → 引く 0.3 → 刺す reach + 0.25 → そのまま → 抜けて −0.1
                float tip;
                if (t < S_OPEN) tip = -0.1F;
                else if (t < S_PEEK) tip = -0.1F + 0.65F * smooth((t - S_OPEN) / (S_PEEK - S_OPEN));
                else if (t < S_PULL) tip = 0.55F - 0.25F * smooth((t - S_PEEK) / (S_PULL - S_PEEK));
                else if (t < S_HIT) {
                    float k = (t - S_PULL) / (S_HIT - S_PULL);
                    tip = 0.3F + (f.reach - 0.05F) * k * k;
                } else if (t < S_HOLD) tip = f.reach + 0.25F;
                else tip = f.reach + 0.25F - (f.reach + 0.35F) * smooth((t - S_HOLD) / (S_BACK - S_HOLD));
                if (tip <= -0.08F) return;
                at = c.add(d.scale(tip - half));
                spin = 0;
                glow = t >= S_PULL && t < S_HOLD ? 1F : 0.6F;
            }
        }
        if (d.lengthSqr() < 1e-6) d = new Vec3(0, 1, 0);
        d = d.normalize();
        // 光(剣の後ろの柔らかい光)
        pose.pushPose();
        pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
        pose.mulPose(Axis.YP.rotationDegrees(-cam.getYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(cam.getXRot()));
        quad(pose, buffers.getBuffer(RenderType.eyes(SHARD)), 0.7F * scale, 1.3F * scale, cr * glow, cg * glow, cb * glow, 1F, 0F);
        pose.popPose();
        // 剣(刃先を d へ向ける。置いた品の絵は刃が右上へ斜めで、FIXED の表示は Y に 180 度回して左右が逆になるので、Z に −45 度で刃を起こす)
        pose.pushPose();
        pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
        pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) d.x, (float) d.y, (float) d.z));
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.mulPose(Axis.ZP.rotationDegrees(-45));
        pose.scale(scale, scale, scale);
        Minecraft mc = Minecraft.getInstance();
        // 裂け目の向こう側(呼び出し = 刃先の側、刺す = 柄の側)は裂け目の面へ押し潰す。しまうは潰さない
        MultiBufferSource out = buffers;
        if (f.mode != Mode.STOW) {
            Vec3 p0 = c.subtract(eye), n = d;
            boolean far = f.mode == Mode.SUMMON;
            out = rt -> new Clip(buffers.getBuffer(rt), p0, n, far);
        }
        mc.getItemRenderer().renderStatic(f.stack, ItemDisplayContext.FIXED, 0xF000F0, OverlayTexture.NO_OVERLAY, pose, out, mc.level, f.owner);
        pose.popPose();
    }

    /**
     * 裂け目の面(p0 を通り、向き n)の向こう側の頂点を面の上へ押し潰す書き手。far = n の側が向こう(呼び出し)、false = n の逆の側が向こう(刺す)。
     * 刃は面の向きに沿って伸びるので、潰れた所は面の上の小さな点になり、後から描く裂け目の闇に隠れる。座標はカメラからの相対。
     */
    private record Clip(VertexConsumer to, Vec3 p0, Vec3 n, boolean far) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            double s = (x - p0.x) * n.x + (y - p0.y) * n.y + (z - p0.z) * n.z;
            if (far ? s > 0 : s < 0) {
                x -= (float) (n.x * s);
                y -= (float) (n.y * s);
                z -= (float) (n.z * s);
            }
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

    /** 真ん中が原点の板(XY 面、幅 w・高さ h、表と裏)。z = 前後のずらし(重なりのちらつき避け)。 */
    private static void quad(PoseStack pose, VertexConsumer vc, float w, float h, float r, float g, float b, float a, float z) {
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        float x = w / 2, y = h / 2;
        vertex(vc, p, m, -x, -y, z, 0, 1, r, g, b, a);
        vertex(vc, p, m, x, -y, z, 1, 1, r, g, b, a);
        vertex(vc, p, m, x, y, z, 1, 0, r, g, b, a);
        vertex(vc, p, m, -x, y, z, 0, 0, r, g, b, a);
        vertex(vc, p, m, -x, y, z, 0, 0, r, g, b, a);
        vertex(vc, p, m, x, y, z, 1, 0, r, g, b, a);
        vertex(vc, p, m, x, -y, z, 1, 1, r, g, b, a);
        vertex(vc, p, m, -x, -y, z, 0, 1, r, g, b, a);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float x, float y, float z, float u, float v, float r, float g, float b, float a) {
        vc.addVertex(m, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 0, 1);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        FX.clear();
    }
}
