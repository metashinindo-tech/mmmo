package com.mmmo.client.mount;

import com.mmmo.client.ui.MmmoButton;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.mount.MountMenu;
import com.mmmo.mount.MountRenamePayload;
import com.mmmo.mount.MountRules;
import com.mmmo.mount.Mounts;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 馬の画面(依頼者の決定 2026-11-15): 上に名前の欄と「名付け」、★とレベルと次のレベルまでの帯、能力 4 つ(速度・加速・ジャンプ・スタミナ。★3 の Lv30 を満タンとした帯)、
 * 崖登り・滑空を覚えるレベル、餌の枠 5 つと食べ終えるまでの残り、鞍袋 18 枠、持ち物。枠を持つので MmmoScreen でなく AbstractContainerScreen(見た目は UiDraw で揃える)。
 * 馬具の着せ替えの枠は無くした(依頼者の指示 2026-12-08)。
 */
public class MountScreen extends AbstractContainerScreen<MountMenu> {

    private static final int NAME_Y = 5, NAME_W = 112, NAME_H = 12, BTN_X = 124, BTN_W = 44, BTN_H = 14, INFO_Y = 22, NEXT_Y = 31, STAT_Y = 40, STAT_STEP = 11,
            SKILL_Y = 62, LABEL_W = 42, GAUGE_W = 34, GAUGE_H = 6, COL2 = 92, FEED_LABEL_Y = 80, TIMER_X = 118, BAG_LABEL_Y = 94, PAD = 8;
    private static final int STAR = 0xFFF0C040, LEARNED = 0xFF8FD47A, NEXT = 0x78C850, STAT = 0x58A8E0;

    private EditBox name;

    public MountScreen(MountMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = MountMenu.W;
        imageHeight = MountMenu.H;
    }

    @Override
    protected void init() {
        super.init();
        font = com.mmmo.client.ui.BookFont.gui(com.mmmo.client.ui.BookFont.TEXT);
        name = new EditBox(font, leftPos + PAD, topPos + NAME_Y, NAME_W, NAME_H, Component.translatable("mmmo.mount.menu.name_hint"));
        name.setMaxLength(MountRules.NAME_MAX);
        name.setValue(menu.view().name());
        name.setHint(Mounts.name(menu.view()).copy().withColor(UiTheme.TEXT_DIM));
        com.mmmo.client.ui.MmmoScreen.ink(name);
        addRenderableWidget(name);
        addRenderableWidget(new MmmoButton(leftPos + BTN_X, topPos + NAME_Y - 1, BTN_W, BTN_H, Component.translatable("mmmo.mount.menu.rename"), this::rename));
    }

    private void rename() {
        PacketDistributor.sendToServer(new MountRenamePayload(name.getValue()));
        name.setFocused(false);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        // 名前を打っている間は、インベントリのキー(E)で閉じない
        if (name.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                rename();
                return true;
            }
            if (key != GLFW.GLFW_KEY_ESCAPE) return name.keyPressed(key, scan, mods) || name.canConsumeInput();
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        UiDraw.panel(g, new Rect(leftPos, topPos, imageWidth, imageHeight));
        UiDraw.inset(g, new Rect(leftPos + PAD, topPos + NAME_Y, NAME_W, NAME_H));
        for (Slot s : menu.slots) UiDraw.inset(g, new Rect(leftPos + s.x - 1, topPos + s.y - 1, 18, 18));
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        int star = menu.star(), lv = menu.level(), max = MountRules.maxLevel(star), pts = menu.points();
        // ★とレベル
        String stars = "★".repeat(star) + "☆".repeat(MountRules.MAX_STAR - star);
        g.drawString(font, stars, PAD, INFO_Y, STAR, false);
        g.drawString(font, Component.translatable("mmmo.mount.menu.level", lv, max), PAD + font.width(stars) + 6, INFO_Y, UiTheme.TEXT, false);
        // 次のレベルまでの帯
        float next = lv >= max ? 1F : (float) (pts - MountRules.need(lv)) / Math.max(1, MountRules.need(lv + 1) - MountRules.need(lv));
        UiDraw.gauge(g, new Rect(PAD, NEXT_Y, imageWidth - 2 * PAD, GAUGE_H), next, NEXT);
        // 能力(★3 の Lv30 を満タン)
        stat(g, PAD, STAT_Y, "speed", ratio(MountRules.speed(lv), MountRules.speed(1), MountRules.speed(MountRules.MAX_LEVEL)));
        stat(g, COL2, STAT_Y, "accel", ratio(MountRules.accel(lv), MountRules.accel(1), MountRules.accel(MountRules.MAX_LEVEL)));
        stat(g, PAD, STAT_Y + STAT_STEP, "jump", ratio(MountRules.jump(lv), MountRules.jump(1), MountRules.jump(MountRules.MAX_LEVEL)));
        stat(g, COL2, STAT_Y + STAT_STEP, "stamina", ratio(MountRules.staminaMax(lv), MountRules.staminaMax(1), MountRules.staminaMax(MountRules.MAX_LEVEL)));
        // 崖登り・滑空
        // 餌と残り
        g.drawString(font, Component.translatable("mmmo.mount.menu.feed"), PAD, FEED_LABEL_Y, UiTheme.TEXT, false);
        int left = menu.feedLeftSeconds();
        Component timer = left < 0 ? Component.translatable("mmmo.mount.menu.feed_none") : Component.translatable("mmmo.mount.menu.feed_left", clock(left));
        g.drawString(font, UiText.fit(font, timer.getString(), imageWidth - TIMER_X - 4), TIMER_X, FEED_LABEL_Y, left < 0 ? UiTheme.TEXT_DIM : UiTheme.TEXT, false);
        g.drawString(font, Component.translatable("mmmo.mount.menu.bag"), PAD, BAG_LABEL_Y, UiTheme.TEXT, false);
    }

    private void stat(GuiGraphics g, int x, int y, String key, float ratio) {
        g.drawString(font, UiText.fit(font, Component.translatable("mmmo.mount.menu.stat." + key).getString(), LABEL_W - 2), x, y - 1, UiTheme.TEXT, false);
        UiDraw.gauge(g, new Rect(x + LABEL_W, y, GAUGE_W, GAUGE_H), Math.max(0.06F, ratio), STAT);
    }

    private static float ratio(double v, double lo, double hi) {
        return (float) ((v - lo) / Math.max(1e-9, hi - lo));
    }

    /** 秒を「時:分:秒」か「分:秒」に。 */
    private static String clock(int s) {
        int h = s / 3600, m = s / 60 % 60, sec = s % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%d:%02d", m, sec);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
