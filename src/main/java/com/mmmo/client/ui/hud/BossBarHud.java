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

    /** ボスの帯: 幅・胴の高さ・端の幅・ゲージの上下の余白、次の帯までの間。 */
    public static final int W = 220, BODY_H = 16, CAP_W = 14, GAUGE_TOP = 5, GAUGE_H = 6, STEP = 30;
    /** 時間の帯: 幅・高さ、次の帯までの間。 */
    public static final int TIME_W = 160, TIME_H = 8, TIME_STEP = 20;
    /** 削られた所の淡い帯: 縮み始めるまで(ミリ秒)と、1 秒に縮む量。 */
    private static final long TRAIL_DELAY = 450;
    private static final float TRAIL_SPEED = 0.6F;
    private static final net.minecraft.resources.ResourceLocation BODY = Mmmo.id("boss_bar_body"), CAP_L = Mmmo.id("boss_bar_cap_l"), CAP_R = Mmmo.id("boss_bar_cap_r"),
            TIME_BODY = Mmmo.id("time_bar_body"), HOURGLASS = Mmmo.id("hourglass");

    private record Trail(float value, long since) {}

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

    private static void drawBoss(GuiGraphics g, LerpingBossEvent boss, int y) {
        Minecraft mc = Minecraft.getInstance();
        int cx = g.guiWidth() / 2, w = Math.min(W, g.guiWidth() - 60);
        int x0 = cx - w / 2, by = y + 2;
        UiDraw.hudTextCentered(g, mc.font, boss.getName(), cx, y - 8, UiTheme.HUD_TITLE);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blitSprite(BODY, x0 + CAP_W - 2, by, w - 2 * CAP_W + 4, BODY_H);
        g.blitSprite(CAP_L, x0, by, CAP_W, BODY_H);
        g.blitSprite(CAP_R, x0 + w - CAP_W, by, CAP_W, BODY_H);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        // ゲージ(削られた所の淡い帯 → 体力 → 1 割ごとの刻み)
        int gx = x0 + CAP_W, gw = w - 2 * CAP_W, gy = by + GAUGE_TOP;
        float hp = net.minecraft.util.Mth.clamp(boss.getProgress(), 0F, 1F);
        float trail = trail(boss.getId(), hp);
        int rgb = boss.getColor() == BossEvent.BossBarColor.RED ? UiTheme.BOSS_RAGE : UiTheme.BOSS;
        if (trail > hp) g.fill(gx + Math.round(gw * hp), gy, gx + Math.round(gw * trail), gy + GAUGE_H, 0xFFF4E2B8);
        int fw = Math.round(gw * hp);
        if (fw > 0) {
            g.setColor((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F, 1F);
            g.blitSprite(com.mmmo.client.ui.UiSprites.GAUGE_FILL, gx, gy, fw, GAUGE_H);
            g.setColor(1F, 1F, 1F, 1F);
        }
        for (int k = 1; k < 10; k++) {
            int nx = gx + gw * k / 10;
            g.fill(nx, gy, nx + 1, gy + GAUGE_H, 0x90000000);
        }
        String pct = Math.round(hp * 100) + "%";
        g.drawString(mc.font, pct, x0 + w + 3, by + 4, UiTheme.HUD_TEXT, true);
        // 弱点の属性(帯の左。近くの同じ名前のボスから。依頼者の指示 2026-11-17)
        com.mmmo.mob.MmmoMob mob = nearBoss(mc, boss.getName().getString());
        if (mob != null) {
            net.minecraft.network.chat.Component weak = com.mmmo.combat.element.Elements.weaknessText(mob);
            if (!weak.getString().isEmpty()) g.drawString(mc.font, weak, x0 - 3 - mc.font.width(weak), by + 4, 0xFFFFFFFF, true);
        }
    }

    /** 削られた所の淡い帯の今の値(体力が減ってから TRAIL_DELAY の後、TRAIL_SPEED で体力まで縮む。増えたらすぐ合わせる)。 */
    private static float trail(java.util.UUID id, float hp) {
        long now = net.minecraft.Util.getMillis();
        Trail t = TRAILS.get(id);
        if (t == null || hp >= t.value()) {
            TRAILS.put(id, new Trail(hp, now));
            return hp;
        }
        long held = now - t.since();
        if (held <= TRAIL_DELAY) return t.value();
        float v = Math.max(hp, t.value() - TRAIL_SPEED * (held - TRAIL_DELAY) / 1000F);
        if (v <= hp) TRAILS.put(id, new Trail(hp, now));
        return v;
    }

    private static void drawTimer(GuiGraphics g, LerpingBossEvent boss, int y) {
        Minecraft mc = Minecraft.getInstance();
        int cx = g.guiWidth() / 2, w = Math.min(TIME_W, g.guiWidth() - 60);
        int x0 = cx - w / 2;
        net.minecraft.network.chat.Component name = boss.getName();
        int nw = mc.font.width(name), iconX = cx - (nw + 12) / 2;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blitSprite(HOURGLASS, iconX, y - 9, 9, 11);
        g.blitSprite(TIME_BODY, x0, y + 3, w, TIME_H);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        UiDraw.hudText(g, mc.font, name, iconX + 12, y - 8, UiTheme.HUD_TEXT);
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
