package com.mmmo.client.ui.hud;

import com.mmmo.Mmmo;
import com.mmmo.world.FerryBoat;
import com.mmmo.world.FerryInputPayload;
import com.mmmo.world.FerryRun;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * 灰の湖を渡る舟の画面(world/AshFerry。依頼者の指示 2026-11-30「演出を凝ってハラハラドキドキ」)。
 * 上: 渡しの道のり(舟の印と、追って来る灰呑みの赤い印)。真ん中: 危険の知らせ(赤い輪・真下・後ろ・最後の追い込み)。下: 灯の油。
 * 縁: 危ないほど濃い赤い縁が鼓動に合わせて脈打つ。湖の上は灰の霧で見通しが悪い(大口が霧の中から現れる)。呑まれたら暗転、着いたら白い光。
 * 入力: A/D = 舵、右クリック長押し = 灯(変わった時にサーバーへ)。舟の上では歩く・跳ぶ・降りる・攻撃・使うを止める。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class AshFerryHud {

    public static final ResourceLocation LAYER = Mmmo.id("ash_ferry");
    /** 霧の遠さ(ブロック)、最後の追い込みでの霧の遠さ。 */
    private static final float FOG = 64F, FOG_FINAL = 96F;
    private static final int BAR_W = 240;

    private static int sentSteer, sentAge;
    private static boolean sentLantern;

    private AshFerryHud() {}

    @Nullable
    public static FerryBoat boat(Minecraft mc) {
        return mc.player != null && mc.player.getVehicle() instanceof FerryBoat b ? b : null;
    }

    // ---- 入力

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        FerryBoat b = boat(mc);
        if (b == null || mc.getConnection() == null) {
            sentSteer = 0;
            sentLantern = false;
            return;
        }
        boolean live = b.phase() == FerryBoat.RUN && mc.screen == null;
        int steer = !live ? 0 : (mc.options.keyLeft.isDown() ? 1 : 0) - (mc.options.keyRight.isDown() ? 1 : 0);
        boolean lantern = live && mc.options.keyUse.isDown();
        if (steer != sentSteer || lantern != sentLantern || ++sentAge >= 20) {
            sentSteer = steer;
            sentLantern = lantern;
            sentAge = 0;
            PacketDistributor.sendToServer(new FerryInputPayload(steer, lantern));
        }
    }

    @SubscribeEvent
    public static void onMove(MovementInputUpdateEvent event) {
        if (boat(Minecraft.getInstance()) == null) return;
        var in = event.getInput();
        in.forwardImpulse = 0F;
        in.leftImpulse = 0F;
        in.up = in.down = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
        if (boat(Minecraft.getInstance()) == null) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    // ---- 灰の霧

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog event) {
        FerryBoat b = boat(Minecraft.getInstance());
        if (b == null) return;
        float far = b.alert() == FerryBoat.FINAL || b.phase() == FerryBoat.WIN ? FOG_FINAL : FOG;
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), far * 0.08F));
        event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), far));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (boat(Minecraft.getInstance()) == null) return;
        event.setRed(Mth.lerp(0.7F, event.getRed(), 0.46F));
        event.setGreen(Mth.lerp(0.7F, event.getGreen(), 0.46F));
        event.setBlue(Mth.lerp(0.7F, event.getBlue(), 0.48F));
    }

    // ---- 画面

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        FerryBoat b = boat(mc);
        if (b == null || mc.options.hideGui) return;
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        float t = b.tickCount + delta.getGameTimeDeltaPartialTick(false);
        float danger = b.phase() == FerryBoat.RUN ? b.danger() : 0F;
        // 赤い縁(鼓動に合わせて脈打つ)
        if (danger > 0.02F) {
            float rate = Mth.lerp(danger, 0.2F, 0.75F);
            float pulse = 0.55F + 0.45F * Math.abs(Mth.sin(t * rate));
            vignette(g, w, h, 0x9E0F0A, danger * pulse * 0.75F);
        }
        if (b.phase() == FerryBoat.RUN) {
            route(g, font, b, w);
            alert(g, font, b, w, h, t);
            lantern(g, font, b, w, h, t);
            if (b.tickCount < 110) {
                float a = Math.min(1F, Math.min(b.tickCount / 10F, (110 - b.tickCount) / 15F));
                text(g, font, Component.translatable("mmmo.ashferry.hud.hint"), w / 2F, 30, 1F, 0xE8E2D4, a);
            }
        } else if (b.phase() == FerryBoat.FAIL) {
            // 呑まれた: 口が閉じて暗くなる
            float k = Mth.clamp((b.phaseTick + delta.getGameTimeDeltaPartialTick(false) - 6) / 10F, 0F, 1F);
            g.fill(0, 0, w, h, ((int) (k * 255) << 24));
            if (b.phaseTick > 16) text(g, font, Component.translatable("mmmo.ashferry.hud.fail"), w / 2F, h / 2F - 8, 2F, 0xC8392B, Math.min(1F, (b.phaseTick - 16) / 10F));
        } else {
            // 着いた: 白い光が引いて、題名
            float k = Math.max(0F, 1F - (b.phaseTick + delta.getGameTimeDeltaPartialTick(false)) / 18F);
            if (k > 0F) g.fill(0, 0, w, h, ((int) (k * 200) << 24) | 0xFFFFFF);
            text(g, font, Component.translatable("mmmo.ashferry.hud.win"), w / 2F, h / 2F - 40, 2.2F, 0xF2E6C8, Math.min(1F, b.phaseTick / 8F));
        }
    }

    /** 渡しの道のり: 線の上に舟(灯の色)と、追って来る灰呑み(赤)。 */
    private static void route(GuiGraphics g, Font font, FerryBoat b, int w) {
        int bw = Math.min(BAR_W, w - 60), x0 = (w - bw) / 2, y = 14;
        g.fill(x0 - 4, y - 9, x0 + bw + 4, y + 7, 0x80000000);
        g.fill(x0, y, x0 + bw, y + 1, 0xFF8A8F96);
        for (int i = 1; i < 10; i++) g.fill(x0 + bw * i / 10, y - 1, x0 + bw * i / 10 + 1, y + 2, 0xFF5A5F66);
        g.drawString(font, Component.translatable("mmmo.ashferry.hud.from"), x0, y - 8, 0xFFB9B2A6, false);
        Component to = Component.translatable("mmmo.ashferry.hud.to");
        g.drawString(font, to, x0 + bw - font.width(to), y - 8, 0xFFB9B2A6, false);
        int bx = x0 + Math.round(bw * b.progress());
        g.fill(bx - 3, y - 2, bx + 4, y + 3, 0xFFFFC46A);
        g.fill(bx - 1, y - 4, bx + 1, y - 2, 0xFFFFE7B0);
        float chase = b.chase();
        if (chase >= 0) {
            float k = (float) (chase / com.mmmo.world.AshFerry.length());
            int mx = Mth.clamp(x0 + Math.round(bw * (b.progress() - k)), x0, bx - 4);
            g.fill(mx - 4, y - 2, mx + 3, y + 3, 0xFFD23A2A);
            g.fill(mx + 3, y, bx - 3, y + 1, 0x99D23A2A);
        }
    }

    /** 危険の知らせ(大きな文字が脈打つ)。 */
    private static void alert(GuiGraphics g, Font font, FerryBoat b, int w, int h, float t) {
        String key = switch (b.alert()) {
            case FerryBoat.RING -> "ring";
            case FerryBoat.UNDER -> "under";
            case FerryBoat.BEHIND -> "behind";
            case FerryBoat.FINAL -> "final";
            default -> null;
        };
        if (key == null) return;
        float pulse = 0.75F + 0.25F * Math.abs(Mth.sin(t * 0.35F));
        int color = b.alert() == FerryBoat.RING ? 0xFFB38A : 0xFF6A55;
        float scale = b.alert() == FerryBoat.UNDER || b.alert() == FerryBoat.FINAL ? 1.7F : 1.4F;
        text(g, font, Component.translatable("mmmo.ashferry.hud." + key), w / 2F, h / 2F - 58, scale * (0.96F + 0.04F * pulse), color, pulse);
        if (b.alert() == FerryBoat.BEHIND || b.alert() == FerryBoat.FINAL) {
            // 後ろとの間(短いほど赤い帯が伸びる)
            float k = 1F - Mth.clamp((b.chase() - (float) FerryRun.CAUGHT) / (float) (FerryRun.CHASE_FROM - FerryRun.CAUGHT), 0F, 1F);
            int bw = 120, x0 = (w - bw) / 2, y = (int) (h / 2F - 38);
            g.fill(x0 - 1, y - 1, x0 + bw + 1, y + 4, 0xAA000000);
            g.fill(x0, y, x0 + Math.round(bw * k), y + 3, 0xFFD23A2A);
        }
    }

    /** 灯の油(右クリックで掲げる)。 */
    private static void lantern(GuiGraphics g, Font font, FerryBoat b, int w, int h, float t) {
        int bw = 90, x0 = (w - bw) / 2, y = h / 2 + 20;
        boolean lit = b.lantern();
        float oil = b.oil();
        g.fill(x0 - 2, y - 2, x0 + bw + 2, y + 6, 0xAA000000);
        int fill = oil < 0.15F && !lit ? 0xFF7A5A3A : lit ? 0xFFFFD27A : 0xFFE09A3C;
        g.fill(x0, y, x0 + Math.round(bw * oil), y + 4, fill);
        if (lit) g.fill(x0, y - 1, x0 + Math.round(bw * oil), y, 0x99FFF0C0);
        Component label = Component.translatable(oil <= (float) FerryRun.OIL_MIN && !lit ? "mmmo.ashferry.hud.oil_empty" : "mmmo.ashferry.hud.lantern");
        int col = lit ? 0xFFFFE7B0 : 0xFFB9B2A6;
        g.drawString(font, label, (w - font.width(label)) / 2, y + 9, col, true);
    }

    /** 画面の縁を色 rgb で、濃さ alpha まで暗く染める(内へ薄れる)。 */
    private static void vignette(GuiGraphics g, int w, int h, int rgb, float alpha) {
        int steps = 12, depth = Math.min(w, h) / 5;
        for (int i = 0; i < steps; i++) {
            float k = 1F - i / (float) steps;
            int a = (int) (alpha * 255 * k * k / 3F);
            if (a <= 0) continue;
            int c = (a << 24) | rgb, d = depth * i / steps, e = depth * (i + 1) / steps;
            g.fill(0, d, w, e, c);
            g.fill(0, h - e, w, h - d, c);
            g.fill(d, e, e, h - e, c);
            g.fill(w - e, e, w - d, h - e, c);
        }
    }

    private static void text(GuiGraphics g, Font font, Component c, float cx, float y, float scale, int rgb, float alpha) {
        int tw = font.width(c);
        float s = Math.min(scale, (g.guiWidth() - 16F) / Math.max(1, tw));
        int a = Mth.clamp((int) (alpha * 255), 4, 255);
        g.pose().pushPose();
        g.pose().translate(cx, y, 0F);
        g.pose().scale(s, s, 1F);
        g.drawString(font, c, -tw / 2, 0, (a << 24) | rgb, true);
        g.pose().popPose();
    }
}
