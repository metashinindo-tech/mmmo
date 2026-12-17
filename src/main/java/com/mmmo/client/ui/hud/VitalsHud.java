package com.mmmo.client.ui.hud;

import com.mmmo.client.ClientPlayerRpg;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.playerclass.PlayerRpgPayload;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;

/**
 * ホットバーの上の段: 左に体力、中央にレベル、右にマナ(依頼者の指定 2026-11-11)。マナは Iron's Spells のマナ(Epic Fight のスタミナと統合済み。combat/mana)。
 * 見た目は焦茶の枠に「今 / 最大」とゲージ、印(ハート・宝石)。中央は銅の六角形にレベルの数(色は依頼者の決定 2026-11-29。体力とマナの並びは前の形へ戻した:
 * 依頼者の指示 2026-11-29「色はそのままで hp とマナの部分だけ戻して」。絵は tools/gen_hud.py)。
 * 体力のゲージには、吸収(守り)の量を白で重ねる。
 * 経験値は六角形の辺: 上の頂点から時計回りに緑で埋まり、一周でレベルアップ。上限のレベルでは金色で一周(依頼者の指定 2026-11-11 のまま)。
 * 台の上の溝は必殺ゲージ(HotbarFrameHud)。
 */
public final class VitalsHud implements HudElement {

    /** 枠の中の文字の上・ゲージの上と高さ・印の大きさ。守りの白の濃さ。 */
    private static final int TEXT_Y = 3, BAR_Y = 12, BAR_H = 6, ICON = 7, SHIELD = 0xD8E8EEF4;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        UiLayout.Vitals v = UiLayout.vitals(g.guiWidth(), g.guiHeight());

        float hp = p.getHealth(), maxHp = p.getMaxHealth();
        box(g, mc, v.hp(), Mth.ceil(hp), Mth.ceil(maxHp), maxHp > 0F ? hp / maxHp : 0F, UiTheme.HP, maxHp > 0F ? p.getAbsorptionAmount() / maxHp : 0F, true);

        AttributeInstance maxManaAttr = p.getAttribute(AttributeRegistry.MAX_MANA);
        float maxMana = maxManaAttr != null ? (float) maxManaAttr.getValue() : 0F;
        int mana = ClientMagicData.getPlayerMana();
        box(g, mc, v.mana(), mana, Mth.floor(maxMana), maxMana > 0F ? mana / maxMana : 0F, UiTheme.MANA, 0F, false);

        PlayerRpgPayload rpg = ClientPlayerRpg.get();
        boolean max = rpg.expToNext() <= 0;
        Rect lv = v.level();
        g.blitSprite(LEVEL, lv.x(), lv.y(), lv.w(), lv.h());
        float ratio = max ? 1F : Mth.clamp((float) rpg.exp() / rpg.expToNext(), 0F, 1F);
        if (ratio > 0F) edge(g, lv.inset(2), ratio, max ? 0xFF000000 | UiTheme.ULT : 0xFF000000 | UiTheme.EXP);
        Component n = Component.literal(String.valueOf(rpg.level()));
        fitted(g, mc, n, lv.centerX(), lv.centerY() - 4, lv.w() - 6, max ? UiTheme.HUD_TITLE : UiTheme.HUD_TEXT);
    }

    /** 焦茶の枠・「今 / 最大」・印・ゲージ(守りの白を重ねる)。印は体力なら左、マナなら右。 */
    private static void box(GuiGraphics g, Minecraft mc, Rect r, int cur, int max, float ratio, int rgb, float shield, boolean iconLeft) {
        g.blitSprite(PANEL, r.x(), r.y(), r.w(), r.h());
        Component wide = Component.literal(cur + " / " + max);
        Component t = mc.font.width(wide) <= r.w() - 8 ? wide : Component.literal(cur + "/" + max);
        fitted(g, mc, t, r.centerX(), r.y() + TEXT_Y, r.w() - 6, UiTheme.HUD_TEXT);
        int iy = r.y() + BAR_Y - 1 + (BAR_H - ICON + 2) / 2;
        Rect bar = new Rect(iconLeft ? r.x() + 5 + ICON : r.x() + 4, r.y() + BAR_Y, r.w() - 9 - ICON, BAR_H);
        g.blitSprite(iconLeft ? HEART : GEM, iconLeft ? r.x() + 3 : r.right() - 3 - ICON, iy, ICON, ICON);
        g.blitSprite(BAR, bar.x(), bar.y(), bar.w(), bar.h());
        int inner = bar.w() - 2;
        int fill = Math.round(inner * Mth.clamp(ratio, 0F, 1F));
        if (fill > 0) {
            g.setColor((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F, 1F);
            g.blitSprite(com.mmmo.client.ui.UiSprites.GAUGE_FILL, bar.x() + 1, bar.y() + 1, fill, bar.h() - 2);
            g.setColor(1F, 1F, 1F, 1F);
            g.fill(bar.x() + 1, bar.y() + 1, bar.x() + 1 + fill, bar.y() + 2, 0x50FFFFFF);   // 上の 1 画素は明るく(2026-11-29 の色のまま)
        }
        int sw = Math.round(inner * Mth.clamp(shield, 0F, 1F));
        if (sw > 0) {
            int sx = Math.min(fill, inner - sw);
            g.fill(bar.x() + 1 + sx, bar.y() + 1, bar.x() + 1 + sx + sw, bar.bottom() - 1, SHIELD);
        }
    }

    /** 中央揃えの文字。幅に収まらなければ縮める。 */
    private static void fitted(GuiGraphics g, Minecraft mc, Component t, int cx, int y, int maxW, int argb) {
        int w = mc.font.width(t);
        if (w <= maxW) {
            UiDraw.hudTextCentered(g, mc.font, t, cx, y, argb);
            return;
        }
        float s = maxW / (float) w;
        g.pose().pushPose();
        g.pose().translate(cx, y + 4 * (1F - s), 0F);
        g.pose().scale(s, s, 1F);
        UiDraw.hudTextCentered(g, mc.font, t, 0, 0, argb);
        g.pose().popPose();
    }

    private static final net.minecraft.resources.ResourceLocation PANEL = com.mmmo.Mmmo.id("hud_panel"), BAR = com.mmmo.Mmmo.id("hud_bar"),
            LEVEL = com.mmmo.Mmmo.id("hud_level"), HEART = com.mmmo.Mmmo.id("hud_heart"), GEM = com.mmmo.Mmmo.id("hud_gem");
    /** 六角形の周を塗る時の刻み(周の 1/STEPS ごとに点を置く)と辺の太さ(画素)。 */
    private static final int STEPS = 240, EDGE = 2;

    /** 六角形の辺を上の頂点から時計回りに upTo の割合だけ塗る(六角形の内側へ太らせる)。 */
    private static void edge(GuiGraphics g, Rect box, float upTo, int color) {
        if (!box.equals(edgeBox)) prepareEdge(box);
        int count = edgeCounts[Mth.clamp(Math.round(STEPS * upTo), 0, STEPS)];
        for (int i = 0; i < count; i++) g.fill(edgeX[i], edgeY[i], edgeX[i] + EDGE, edgeY[i] + EDGE, color);
    }

    /** 辺の画素の位置(枠が変わった時だけ作り直す。PR #4 の軽量化を移した: 2026-11-27)。 */
    private static Rect edgeBox;
    private static final int[] edgeX = new int[STEPS + 1], edgeY = new int[STEPS + 1], edgeCounts = new int[STEPS + 1];

    private static void prepareEdge(Rect box) {
        int count = 0, lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;
        for (int i = 0; i <= STEPS; i++) {
            float[] pt = UiLayout.hexPoint(box, i / (float) STEPS);
            int x = Mth.clamp(Math.round(pt[0] - EDGE / 2F), box.x(), box.right() - EDGE);
            int y = Mth.clamp(Math.round(pt[1] - EDGE / 2F), box.y(), box.bottom() - EDGE);
            if (x != lastX || y != lastY) {
                edgeX[count] = x;
                edgeY[count] = y;
                count++;
                lastX = x;
                lastY = y;
            }
            edgeCounts[i] = count;
        }
        edgeBox = box;
    }
}
