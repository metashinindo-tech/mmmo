package com.mmmo.client.ui;

import com.mmmo.world.ruins.Boon;
import com.mmmo.world.ruins.RuinsPickPayload;
import com.mmmo.world.ruins.RuinsPickedPayload;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** 変遷する遺跡で 1 つ選ぶ(泉 = 回復か加護の強化、主の褒美 = 強い加護)。札を押すと決まる。閉じても、台の輪に入り直せばまた開く。判定はサーバー(Ruins.picked)。 */
public class RuinsPickScreen extends MmmoScreen {

    private static final int W = 404, TOP = 30, PAD = 14, GAP = 6, CARD_H = 88, COLS = 3;
    /** 戦いの最中の連打で決まらないように、開いてから押せるまで(ミリ秒)。 */
    private static final long GUARD = 450;
    private final RuinsPickPayload pick;
    private final long opened = Util.getMillis();

    public RuinsPickScreen(RuinsPickPayload pick) {
        super(Component.translatable(pick.boss() ? "mmmo.ruins.pick.boss" : "mmmo.ruins.pick.spring"), W, TOP + rows(pick) * (CARD_H + GAP) - GAP + PAD);
        this.pick = pick;
    }

    private static int rows(RuinsPickPayload p) {
        return Math.max(1, (p.options().size() + COLS - 1) / COLS);
    }

    @Override
    protected void init() {
        super.init();
        int n = pick.options().size(), rows = rows(pick), cols = Math.min(COLS, n);
        int w = (panel.w() - PAD * 2 - GAP * (COLS - 1)) / COLS, h = (panel.h() - TOP - PAD + GAP) / rows - GAP;
        for (int i = 0; i < n; i++) {
            int inRow = Math.min(cols, n - i / COLS * COLS), wide = inRow * w + (inRow - 1) * GAP;
            addRenderableWidget(new Card(panel.centerX() - wide / 2 + i % COLS * (w + GAP), panel.y() + TOP + i / COLS * (h + GAP), w, h, i));
        }
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    private final class Card extends AbstractButton {
        private final int index;
        private final Boon boon;

        Card(int x, int y, int w, int h, int index) {
            super(x, y, w, h, RuinsPickPayload.boon(pick.options().get(index)) instanceof Boon b ? b.title() : Component.translatable("mmmo.ruins.pick.heal"));
            this.index = index;
            this.boon = RuinsPickPayload.boon(pick.options().get(index));
        }

        @Override
        public void onPress() {
            if (Util.getMillis() - opened < GUARD) return;
            PacketDistributor.sendToServer(new RuinsPickedPayload(index));
            RuinsPickScreen.this.onClose();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            Font text = BookFont.gui(BookFont.TEXT), small = BookFont.gui(BookFont.SMALL);
            boolean hover = isHoveredOrFocused();
            g.blitSprite(hover ? UiSprites.CARD_MUSTARD : UiSprites.CARD, getX(), getY(), getWidth(), getHeight());
            int x = getX() + 9, y = getY() + 9, w = getWidth() - 18;
            g.renderItem(new ItemStack(boon == null ? Items.WATER_BUCKET : boon.icon), x, y);
            g.drawString(text, UiText.fit(text, getMessage().getString(), w - 20), x + 20, y, UiTheme.TITLE, false);
            Component kind = boon == null ? Component.translatable("mmmo.ruins.pick.heal.kind") : Component.translatable("mmmo.ruins.tier." + boon.tier.name().toLowerCase(java.util.Locale.ROOT));
            int to = pick.to().get(index);
            if (boon != null && boon.max > 1) kind = to > 1 ? Component.translatable("mmmo.ruins.pick.up", kind, to - 1, to) : Component.translatable("mmmo.ruins.pick.new", kind);
            g.drawString(small, UiText.fit(small, kind.getString(), w - 20), x + 20, y + 10, UiTheme.TEXT_DIM, false);
            Component desc = boon == null ? Component.translatable("mmmo.ruins.pick.heal.desc") : boon.desc();
            int ly = y + 22;
            List<FormattedCharSequence> lines = UiText.clamp(text, desc, w, Math.max(1, (getY() + getHeight() - 7 - ly) / 10));
            for (FormattedCharSequence line : lines) {
                g.drawString(text, line, x, ly, UiTheme.TEXT, false);
                ly += 10;
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
