package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import com.mmmo.world.Memory;
import com.mmmo.world.MemoryStatePayload;
import com.mmmo.world.ModDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 「燃える前の都」の札(依頼の追跡の代わりに、同じ場所・同じ紙): 何番目か・目標と進み・守れた数。 */
public final class MemoryHud {

    private static MemoryStatePayload state = MemoryStatePayload.OUT;

    private MemoryHud() {}

    public static void accept(MemoryStatePayload p) {
        state = p;
    }

    /** 中に居る時だけ描く。描いたら true。 */
    static boolean draw(GuiGraphics g, Minecraft mc) {
        if (mc.level == null || !ModDimensions.isMemory(mc.level)) return false;
        if (state.step() < 0) return true;
        Rect area = UiLayout.tracker(g.guiWidth(), g.guiHeight(), MinimapHud.shown(mc));
        g.pose().pushPose();
        g.pose().translate(area.right() - area.w() * QuestTrackerHud.SCALE, area.y(), 0F);
        g.pose().scale(QuestTrackerHud.SCALE, QuestTrackerHud.SCALE, 1F);
        Rect r = new Rect(0, 0, area.w(), 52);
        g.blitSprite(UiSprites.CARD, 0, 0, r.w(), r.h());
        String at = state.step() == Memory.LAST ? "mmmo.memory.hud.boss" : state.step() == 0 ? "mmmo.memory.hud.enter" : "mmmo.memory.hud.step";
        QuestTrackerHud.line(g, mc, Component.translatable("mmmo.memory.title").append("　").append(Component.translatable(at, state.step(), Memory.STEPS)), r, 6, UiTheme.TITLE);
        Component goal = Component.translatable(state.goal());
        QuestTrackerHud.line(g, mc, Component.literal("・").append(state.need() > 0 ? goal.copy().append(" " + state.have() + "/" + state.need()) : goal), r, 20, UiTheme.TEXT);
        QuestTrackerHud.line(g, mc, Component.translatable("mmmo.memory.hud.stars", state.stars(), Memory.STEPS), r, 34, UiTheme.TEXT_DIM);
        g.pose().popPose();
        return true;
    }
}
