package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.world.Continent;
import com.mmmo.world.ModDimensions;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * 町に入った時の題名(依頼者の決定 2026-11-13: 大きな題名)。画面の上寄りに町の名前を大きく、下に地域の名前。飾りの線つきで出入りする。
 */
public final class TownTitleHud implements HudElement {

    /** 出す長さ・出入りのなめらかさ(tick)・文字の大きさ。入った判定は ui/TownEntry。 */
    public static final int SHOW_TICKS = 70, FADE_TICKS = 14;
    private static final float TITLE_SCALE = 3F, SUB_SCALE = 1.25F;

    @Nullable
    private static String inside;
    @Nullable
    private static Component title, sub;
    private static long startedAt = -1;

    public static void reset() {
        inside = null;
        title = null;
    }

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.level == null || mc.player == null) return;
        long now = mc.level.getGameTime();
        String here = mc.level.dimension().equals(ModDimensions.WORLD) ? com.mmmo.ui.TownEntry.townAt(mc.player.getX(), mc.player.getZ(), inside) : null;
        if (here != null && !here.equals(inside)) {
            title = Component.translatable("site.mmmo." + here);
            sub = Component.translatable("region.mmmo." + Continent.regionAt(mc.player.getX(), mc.player.getZ()).id);
            startedAt = now;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(com.mmmo.core.registry.ModSounds.UI_OPEN.get(), 0.8F, 0.6F));
        }
        inside = here;
        if (title == null || now - startedAt >= SHOW_TICKS || now < startedAt) return;
        float t = now - startedAt + delta.getGameTimeDeltaPartialTick(false);
        float a = Mth.clamp(Math.min(t, SHOW_TICKS - t) / FADE_TICKS, 0F, 1F);
        if (a <= 0.02F) return;
        int alpha = Math.max(8, (int) (a * 255)) << 24;
        int cx = g.guiWidth() / 2, y = g.guiHeight() / 5;
        int tw = (int) (mc.font.width(title) * TITLE_SCALE);
        // 飾りの線: 題名の左右へ、出る時に伸びる
        int line = (int) ((tw / 2 + 40) * Math.min(1F, t / FADE_TICKS));
        int lineY = y + (int) (9 * TITLE_SCALE) + 3;
        g.fill(cx - line, lineY, cx + line, lineY + 1, alpha | (UiTheme.HUD_TITLE & 0xFFFFFF));
        g.fill(cx - 2, lineY - 2, cx + 3, lineY + 3, alpha | (UiTheme.HUD_TITLE & 0xFFFFFF));
        g.pose().pushPose();
        g.pose().translate(cx, y, 0F);
        g.pose().scale(TITLE_SCALE, TITLE_SCALE, 1F);
        UiDraw.hudTextCentered(g, mc.font, title, 0, 0, alpha | 0xFFF4E8);
        g.pose().popPose();
        g.pose().pushPose();
        g.pose().translate(cx, lineY + 6, 0F);
        g.pose().scale(SUB_SCALE, SUB_SCALE, 1F);
        UiDraw.hudTextCentered(g, mc.font, sub, 0, 0, alpha | (UiTheme.HUD_TEXT_DIM & 0xFFFFFF));
        g.pose().popPose();
    }
}
