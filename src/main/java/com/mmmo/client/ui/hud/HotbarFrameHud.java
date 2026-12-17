package com.mmmo.client.ui.hud;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * ホットバーの台(焦茶の帯。右端は飾りなし)と、その上の溝の必殺ゲージ(依頼者の指示 2026-11-24「必殺ゲージをアイテムスロットとHPマナバーの間に」)。
 * 台の左端は羅針盤: 針は地図の目印(赤)を、目印が無ければ依頼の行き先(金)を指す。どちらも無ければ針を出さない
 * (依頼者の決定 2026-11-29「コンパスの表示で行こう、クエストとマップのピン刺しで色が変わる」「目印を優先」。色は地図の印と同じ)。
 * バニラのホットバーの層の直前に描く(ClientSetup)。ホットバーの絵そのものは assets/minecraft の置き換え(tools/gen_hud.py)。
 * 満ちたら明滅する。経験値はレベルの六角形の辺(VitalsHud)。
 */
public final class HotbarFrameHud {

    public static final ResourceLocation LAYER = Mmmo.id("hud_hotbar_frame");
    private static final ResourceLocation FRAME = Mmmo.id("hud_frame"), COMPASS = Mmmo.id("hud_compass");
    /** 針の色(地図の目印と依頼の印に揃える)・長さ・尾の色と長さ。 */
    private static final int NEEDLE_PIN = 0xFFFF5050, NEEDLE_QUEST = 0xFF000000 | UiTheme.GOAL, NEEDLE_LEN = 7, TAIL = 0xFF6A6A72, TAIL_LEN = 4;

    private HotbarFrameHud() {}

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!ClientConfig.CUSTOM_HUD.get() || mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        Rect f = UiLayout.hotbarFrame(g.guiWidth(), g.guiHeight());
        g.blitSprite(FRAME, f.x(), f.y(), f.w(), f.h());
        compass(g, mc);
        float gauge = com.mmmo.client.ClientSkillState.get().gauge();
        boolean full = gauge >= com.mmmo.skill.SkillRunner.GAUGE_MAX;
        float ratio = Mth.clamp(gauge / com.mmmo.skill.SkillRunner.GAUGE_MAX, 0F, 1F);
        Rect bar = UiLayout.ultBar(g.guiWidth(), g.guiHeight());
        int w = Math.round(bar.w() * ratio);
        if (w <= 0) return;
        int rgb = UiTheme.ULT;
        float lit = full ? 0.8F + 0.2F * Mth.sin((mc.player.tickCount + delta.getGameTimeDeltaPartialTick(false)) / 4F) : 1F;
        g.setColor((rgb >> 16 & 0xFF) / 255F * lit + (1F - lit), (rgb >> 8 & 0xFF) / 255F * lit + (1F - lit), (rgb & 0xFF) / 255F * lit + (1F - lit), 1F);
        g.blitSprite(UiSprites.GAUGE_FILL, bar.x(), bar.y(), w, bar.h());
        g.setColor(1F, 1F, 1F, 1F);
    }

    /** 羅針盤の盤と針。 */
    private static void compass(GuiGraphics g, Minecraft mc) {
        boolean offLeft = !mc.player.getOffhandItem().isEmpty() && mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        Rect c = UiLayout.compass(g.guiWidth(), g.guiHeight(), offLeft);
        g.blitSprite(COMPASS, c.x(), c.y(), c.w(), c.h());
        double[] wp = com.mmmo.client.ui.menu.MenuScreen.waypoint();
        double tx, tz;
        int color;
        if (wp != null) {
            tx = wp[0];
            tz = wp[1];
            color = NEEDLE_PIN;
        } else {
            com.mmmo.quest.QuestSyncPayload.Goal goal = com.mmmo.client.ClientQuests.guide();
            if (goal == null || (goal.x() == 0 && goal.z() == 0)) return;
            tx = goal.x();
            tz = goal.z();
            color = NEEDLE_QUEST;
        }
        float deg = UiLayout.compassDeg(mc.player.getX(), mc.player.getZ(), mc.player.getYRot(), tx, tz);
        g.pose().pushPose();
        g.pose().translate(c.x() + c.w() / 2F, c.y() + c.h() / 2F, 0F);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(deg));
        g.fill(-1, 0, 1, TAIL_LEN, TAIL);
        g.fill(-1, -NEEDLE_LEN, 1, 0, color);
        g.fill(-1, -1, 1, 1, 0xFFF8CC9C);
        g.pose().popPose();
    }
}
