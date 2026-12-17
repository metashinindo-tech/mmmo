package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.DamageNumberPayload;
import com.mmmo.combat.hit.DamageNumbers;
import com.mmmo.core.config.ClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * ダメージ数値の描画。頭の上に出て、はじけるように一瞬大きくなり、少し上がりながら消える。
 * 緩急(KNOWHOW §10.4): 最初の 3 tick で 1.6 倍 → 1 倍へ縮み、その後ゆっくり上がって、最後の 6 tick で薄くなる。
 * 見やすさ(依頼者の指示 2026-11-24「ダメージの表記見やすくして」): 文字を大きく・長く出す、離れても読める大きさを保つ(距離で大きくする)、
 * 縁取りを 2 倍の太さに、桁の区切り(1,234)、続けて当たった数は前の数の上へずらして重ねない。
 * 数が多すぎる時は古い物から捨てる(MAX)。設定 damageNumbers = false で出さない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class DamageNumberFx {

    /** 同時に出す最大の数。 */
    private static final int MAX = 64;
    /** 出ている長さ(tick)・はじける長さ・消えていく長さ。 */
    private static final int LIFE = 28, POP = 3, FADE = 7;
    /** 文字の大きさ(1 画素 = この大きさのブロック。NEAR ブロックの所で)。種類ごとに倍率を掛ける。それより遠い所は距離に比べて大きくする(上限 FAR_MAX 倍)。 */
    private static final float SCALE = 0.03F, NEAR = 5F, FAR_MAX = 4F;
    /** 続けて当たった時に上へずらす量(ブロック)と、同じ所と見る距離・時間(tick)。 */
    private static final float STACK = 0.32F, STACK_NEAR = 0.9F;
    private static final int STACK_TICKS = 10;
    /** 上がる量(ブロック)と、横のばらつき(ブロック)。 */
    private static final float RISE = 0.7F, SPREAD = 0.35F;

    private record Number(Vec3 at, String text, int color, int outline, float size, long born) {}

    private static final List<Number> NUMBERS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static long ticks;

    private DamageNumberFx() {}

    /** 届いた数値を加える。 */
    public static void add(DamageNumberPayload p) {
        if (!ClientConfig.DAMAGE_NUMBERS.get()) return;
        DamageNumbers.Kind kind = p.kindEnum();
        String text = String.format(java.util.Locale.ROOT, "%,d", Math.max(1, Mth.ceil(p.amount())));
        int color, outline;
        float size;
        switch (kind) {
            case CRIT -> {
                color = 0xFFFFD24A;
                outline = 0xFF5A2E00;
                size = 1.45F;
                text = text + "!";
            }
            case DOT -> {
                color = 0xFFB8B8C0;
                outline = 0xFF202028;
                size = 0.75F;
            }
            case TAKEN -> {
                color = 0xFFFF5A50;
                outline = 0xFF3A0808;
                size = 0.9F;
            }
            default -> {
                color = 0xFFFFFFFF;
                outline = 0xFF202028;
                size = 1.0F;
            }
        }
        // 続けて同じ所に当たった数は、前の数の上へずらす(重ならない)
        int near = 0;
        for (Number n : NUMBERS) if (ticks - n.born() < STACK_TICKS && Math.abs(n.at().x - p.x()) < STACK_NEAR && Math.abs(n.at().z - p.z()) < STACK_NEAR) near++;
        Vec3 at = new Vec3(p.x() + (RANDOM.nextFloat() - 0.5F) * SPREAD, p.y() + Math.min(near, 5) * STACK, p.z() + (RANDOM.nextFloat() - 0.5F) * SPREAD);
        if (NUMBERS.size() >= MAX) NUMBERS.remove(0);
        NUMBERS.add(new Number(at, text, color, outline, size, ticks));
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        ticks++;
        NUMBERS.removeIf(n -> ticks - n.born() > LIFE);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || NUMBERS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Iterator<Number> it = NUMBERS.iterator(); it.hasNext(); ) {
            Number n = it.next();
            float age = ticks - n.born() + partial;
            if (age > LIFE) continue;
            float pop = age < POP ? 1.6F - 0.6F * (age / POP) : 1F;
            float alpha = age > LIFE - FADE ? Mth.clamp((LIFE - age) / FADE, 0F, 1F) : 1F;
            // 上がり方: 初めは速く、だんだん遅く
            float rise = RISE * (1F - (1F - age / LIFE) * (1F - age / LIFE));
            int a = Math.max(4, Math.round(alpha * 255F)) << 24;
            pose.pushPose();
            double px = n.at().x - cam.x, py = n.at().y + rise - cam.y, pz = n.at().z - cam.z;
            pose.translate(px, py, pz);
            pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            float far = Mth.clamp((float) Math.sqrt(px * px + py * py + pz * pz) / NEAR, 1F, FAR_MAX);
            float s = SCALE * n.size() * pop * far;
            pose.scale(s, -s, s);
            Component text = Component.literal(n.text());
            float x = -font.width(text) / 2F;
            var seq = text.getVisualOrderText();
            int out = (n.outline() & 0xFFFFFF) | a;
            // 太い縁取り: 8 方向の縁取りを半画素ずらして 2 回重ねる(縁が 2 倍の太さ)
            font.drawInBatch8xOutline(seq, x + 0.5F, 0.5F, (n.color() & 0xFFFFFF) | a, out, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
            pose.translate(0, 0, -0.005F);
            font.drawInBatch8xOutline(seq, x, 0, (n.color() & 0xFFFFFF) | a, out, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        buffers.endBatch();
    }
}
