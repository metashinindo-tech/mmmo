package com.mmmo.client.ui.hud;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.world.BossEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/**
 * ボスの帯を専用の様式で描く(バニラの帯の場所と順はそのまま)。依頼者の指示 2026-11-24「ボスの HP バーと制限時間のバーは別にデザインして」で 2 種類に分けた:
 * - ボスの体力(帯の形 NOTCHED_10): 太い暗い鉄の帯、両端に金の角と赤い宝石の留め金、1 割ごとの刻み、削られた所は少し遅れて縮む淡い帯、上に名前、右に割合、左に弱点の属性。赤い帯は第二形態。
 * - 制限時間など(帯の形 PROGRESS: 闘技場・ワールドイベント・攻城戦): 細い真鍮の帯と砂時計の印、上に名前(残り時間は名前の中)。残りが 2 割を切ると赤く点滅。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class BossBarHud {

    /** ボスの帯(墨の紙): 幅・高さ・中の余白・体力の紙の高さ、次の帯までの間。 */
    public static final int W = 220, BODY_H = 16, PAD = 4, GAUGE_H = 8, STEP = 37;
    /** 名札(朱の紙)の高さと、題の字・小さい字の大きさ。 */
    private static final int NAME_H = 15;
    /** 破れ口の出入りの深さ。 */
    private static final float RIP = 7F;
    private static final float NAME = 9F, SMALL = 7F;
    /** 時間の帯: 幅・高さ、次の帯までの間。 */
    public static final int TIME_W = 160, TIME_H = 8, TIME_STEP = 20;
    /** 削られた所の紙: 垂れ下がってから落ち始めるまでと、落ちて消えるまで(ミリ秒)。 */
    private static final long TRAIL_DELAY = 350, FALL = 650;
    private static final int PAPER = 0xFFD8432F, PAPER_RAGE = 0xFFF06A2A, LOOSE = 0xFFE9A48E, FIBER = 0xFFFBE3D2;
    private static final net.minecraft.resources.ResourceLocation TIME_BODY = Mmmo.id("time_bar_body"), HOURGLASS = Mmmo.id("hourglass");

    private record Trail(float value, long since) {}

    /** 落ちていく切れ端(割合の左と右・落ち始めた時刻)。 */
    private record Piece(float from, float to, long born) {}

    private static final java.util.Map<java.util.UUID, java.util.List<Piece>> PIECES = new java.util.HashMap<>();

    private static final java.util.Map<java.util.UUID, Trail> TRAILS = new java.util.HashMap<>();
    /** 時間の帯の前の値と、減っているか(点滅は減っていく帯だけ)。 */
    private static final java.util.Map<java.util.UUID, Float> LAST = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, Boolean> FALLING = new java.util.HashMap<>();

    private BossBarHud() {}

    /** 帯の名前と同じ名前の、近くのモブ(ボスの帯は名前しか来ないため)。 */
    private static com.mmmo.mob.MmmoMob nearBoss(Minecraft mc, String name) {
        if (mc.level == null || mc.player == null) return null;
        com.mmmo.mob.MmmoMob best = null;
        double bd = Double.MAX_VALUE;
        for (com.mmmo.mob.MmmoMob m : mc.level.getEntitiesOfClass(com.mmmo.mob.MmmoMob.class, mc.player.getBoundingBox().inflate(96))) {
            if (!m.getDisplayName().getString().equals(name)) continue;
            double d = m.distanceToSqr(mc.player);
            if (d < bd) {
                bd = d;
                best = m;
            }
        }
        return best;
    }

    /** 時間の帯か(帯の形で見分ける。ボスは NOTCHED_10、時間・進み具合は PROGRESS)。 */
    public static boolean timer(BossEvent.BossBarOverlay overlay) {
        return overlay == BossEvent.BossBarOverlay.PROGRESS;
    }

    @SubscribeEvent
    public static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        if (!ClientConfig.CUSTOM_HUD.get()) return;
        event.setCanceled(true);
        LerpingBossEvent boss = event.getBossEvent();
        if (timer(boss.getOverlay())) {
            event.setIncrement(TIME_STEP);
            drawTimer(event.getGuiGraphics(), boss, event.getY());
        } else {
            event.setIncrement(STEP);
            drawBoss(event.getGuiGraphics(), boss, event.getY());
        }
    }

    /** 墨の紙の帯に朱の名札。体力は赤い紙で、減った所から破れ、切れ端が落ちる(依頼者の選び 2026-12-24)。 */
    private static void drawBoss(GuiGraphics g, LerpingBossEvent boss, int y) {
        Minecraft mc = Minecraft.getInstance();
        int cx = g.guiWidth() / 2, w = Math.min(W, g.guiWidth() - 60);
        int x0 = cx - w / 2, by = y + 2;
        net.minecraft.client.gui.Font font = com.mmmo.client.ui.BookFont.gui(NAME), small = com.mmmo.client.ui.BookFont.gui(SMALL);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blitSprite(com.mmmo.client.ui.UiSprites.STRIP, x0, by, w, BODY_H);
        float gx = x0 + PAD, gw = w - 2 * PAD - 1, gy = by + (BODY_H - GAUGE_H) / 2F;
        UiDraw.block(g, gx, gy, gx + gw, gy + GAUGE_H, 0xFF4A3A44);
        float hp = net.minecraft.util.Mth.clamp(boss.getProgress(), 0F, 1F), hang = trail(boss.getId(), hp);
        int seed = boss.getId().hashCode() & 15, paper = boss.getColor() == BossEvent.BossBarColor.RED ? PAPER_RAGE : PAPER;
        float step = GAUGE_H / 8F;
        if (hang > hp) UiDraw.ripped(g, gx + gw * hp, gx + gw * hang, gy + 0.7F, GAUGE_H, step, RIP, seed, hang >= 0.999F, true, LOOSE, FIBER);
        // 残りの割合で破れ方も変わる
        if (hp > 0F) UiDraw.ripped(g, gx, Math.max(gx + 1.5F, gx + gw * hp), gy, GAUGE_H, step, RIP, seed + (int) (hp * 40), hp >= 0.999F, false, paper, FIBER);
        for (int k = 1; k < 10; k++) UiDraw.block(g, gx + gw * k / 10F, gy, gx + gw * k / 10F + 0.67F, gy + GAUGE_H, 0x801B1420);
        falling(g, boss.getId(), gx, gw, gy, step, seed);
        // 名札
        String name = boss.getName().getString();
        int nw = Math.min(w - 8, font.width(name) + 18);
        g.pose().pushPose();
        g.pose().translate(0, 0, 5);
        g.blitSprite(com.mmmo.client.ui.UiSprites.TITLE_BAR, cx - nw / 2, y - 11, nw, NAME_H);
        String fit = com.mmmo.client.ui.UiText.fit(font, name, nw - 8);
        com.mmmo.client.ui.BookFont.light(g, font, fit, cx - font.width(fit) / 2F, y - 7.5F, UiTheme.ON_DARK);
        g.pose().popPose();
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        g.drawString(font, Math.round(hp * 100) + "%", x0 + w + 4, by + 4, UiTheme.ON_DARK, true);
        // 弱点の属性(帯の左の山吹の札。近くの同じ名前のボスから。依頼者の指示 2026-11-17)
        com.mmmo.mob.MmmoMob mob = nearBoss(mc, name);
        if (mob != null) {
            String weak = com.mmmo.combat.element.Elements.weaknessText(mob).getString();
            if (!weak.isEmpty()) {
                int ww = small.width(weak) + 9;
                g.blitSprite(com.mmmo.client.ui.UiSprites.CARD_MUSTARD, x0 - ww - 3, by, ww, BODY_H);
                g.drawString(small, weak, x0 - ww + 1, by + 4, UiTheme.TEXT, false);
            }
        }
    }

    /** 削られた所の紙の右の端(割合)。体力が減ってから TRAIL_DELAY の間は垂れたまま、その後は切れ端になって落ちる。増えたらすぐ合わせる。 */
    private static float trail(java.util.UUID id, float hp) {
        long now = net.minecraft.Util.getMillis();
        Trail t = TRAILS.get(id);
        if (t == null || hp >= t.value()) {
            TRAILS.put(id, new Trail(hp, now));
            return hp;
        }
        if (now - t.since() <= TRAIL_DELAY) return t.value();
        PIECES.computeIfAbsent(id, k -> new java.util.ArrayList<>()).add(new Piece(hp, t.value(), now));
        TRAILS.put(id, new Trail(hp, now));
        return hp;
    }

    /** 落ちる切れ端: だんだん速く落ち、少し傾いて薄れる。 */
    private static void falling(GuiGraphics g, java.util.UUID id, float gx, float gw, float gy, float step, int seed) {
        java.util.List<Piece> list = PIECES.get(id);
        if (list == null) return;
        long now = net.minecraft.Util.getMillis();
        list.removeIf(p -> now - p.born() >= FALL);
        for (Piece p : list) {
            float t = (now - p.born()) / (float) FALL, a = gw * p.from(), b = gw * p.to(), mid = (a + b) / 2F;
            int alpha = Math.round(255 * (1F - t * t));
            if (alpha < 6) continue;
            g.pose().pushPose();
            g.pose().translate(gx + mid, gy + 26F * t * t + 3F * t, 2);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees((seed % 2 == 0 ? 14F : -14F) * t));
            UiDraw.ripped(g, a - mid, Math.max(a - mid + 1.5F, b - mid), 0F, GAUGE_H, step, RIP, seed, false, true, alpha << 24 | LOOSE & 0xFFFFFF, alpha << 24 | FIBER & 0xFFFFFF);
            g.pose().popPose();
        }
        if (list.isEmpty()) PIECES.remove(id);
    }

    private static void drawTimer(GuiGraphics g, LerpingBossEvent boss, int y) {
        Minecraft mc = Minecraft.getInstance();
        int cx = g.guiWidth() / 2, w = Math.min(TIME_W, g.guiWidth() - 60);
        int x0 = cx - w / 2;
        net.minecraft.network.chat.Component name = boss.getName();
        net.minecraft.client.gui.Font tf = com.mmmo.client.ui.BookFont.gui(com.mmmo.client.ui.BookFont.TEXT);
        int nw = tf.width(name), iconX = cx - (nw + 12) / 2;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blitSprite(HOURGLASS, iconX, y - 9, 9, 11);
        g.blitSprite(TIME_BODY, x0, y + 3, w, TIME_H);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        UiDraw.hudText(g, tf, name, iconX + 12, y - 7, UiTheme.ON_DARK);
        float v = net.minecraft.util.Mth.clamp(boss.getProgress(), 0F, 1F);
        int rgb = switch (boss.getColor()) {
            case RED -> 0xE05040;
            case YELLOW -> 0xF0B848;
            case GREEN -> 0x78C850;
            case BLUE -> 0x58A8E0;
            case PURPLE -> 0xB070E0;
            case PINK -> 0xF080B0;
            default -> 0xD8D8E0;
        };
        // 減っていく帯(残り時間)が 2 割を切ったら赤く点滅。増える帯(攻城戦の旗の占拠)は点滅しない
        Float last = LAST.put(boss.getId(), v);
        boolean falling = last != null ? v < last || v < 0.2F && FALLING.getOrDefault(boss.getId(), false) : false;
        if (last != null && v != last) FALLING.put(boss.getId(), v < last);
        if (falling && v < 0.2F && (net.minecraft.Util.getMillis() / 250) % 2 == 0) rgb = 0xFF3030;
        int fw = Math.round((w - 4) * v);
        if (fw > 0) g.fill(x0 + 2, y + 5, x0 + 2 + fw, y + 3 + TIME_H - 2, 0xFF000000 | rgb);
        if (fw > 0) g.fill(x0 + 2, y + 5, x0 + 2 + fw, y + 6, 0x60FFFFFF);   // 上の光
    }
}
