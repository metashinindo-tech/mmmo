package com.mmmo.client.ui.hud;

import com.mmmo.Mmmo;
import com.mmmo.casino.SlotLeverBlock;
import com.mmmo.casino.Slots;
import com.mmmo.client.fx.SlotReels;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * スロットの配当の表(依頼者の決定 2026-11-21: 台を見ている間 HUD に出す)。スロット台かそのレバーに視点が合っている間、画面の上の中央(UiLayout.slotPay)に、
 * 絵柄ごとの倍率(3 つ揃い・左の 2 つ)、操作(台 = 賭けの切替、レバー = 回す)、その台の賭けと自分のコイン(届いていれば)を出す。
 */
public final class SlotHud implements HudElement {

    private static final int LABEL_W = 42, ICON = 16, BODY = 43;

    /** 視点の先のスロット台(レバーなら、その台)。無ければ null。 */
    public static BlockPos target(Minecraft mc) {
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        BlockPos pos = hit.getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        if (state.is(ModBlocks.SLOT_MACHINE.get())) return pos;
        if (state.is(ModBlocks.SLOT_LEVER.get())) {
            BlockPos machine = SlotLeverBlock.machineOf(state, pos);
            return mc.level.getBlockState(machine).is(ModBlocks.SLOT_MACHINE.get()) ? machine : null;
        }
        return null;
    }

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.screen != null) return;
        BlockPos machine = target(mc);
        if (machine == null) return;
        Font font = PaperTag.text(), small = PaperTag.small();
        Component status = SlotReels.coins() >= 0 ? Component.translatable("mmmo.casino.slot.status", SlotReels.bet(machine), SlotReels.coins())
                : Component.translatable("mmmo.casino.slot.bet", SlotReels.bet(machine));
        Rect all = UiLayout.slotPay(g.guiWidth(), g.guiHeight()), r = PaperTag.sheet(g, all, BODY, Component.translatable("mmmo.casino.slot.title"), status);
        // 配当の表: 左に行の名前、絵柄は倍率の高い順
        int top = r.y() - 2, n = Slots.SYMBOLS.length;
        g.drawString(small, Component.translatable("mmmo.casino.slot.pay3"), r.x(), top + ICON + 2, UiTheme.TEXT_DIM, false);
        g.drawString(small, Component.translatable("mmmo.casino.slot.pay2"), r.x(), top + ICON + 12, UiTheme.TEXT_DIM, false);
        int colW = (r.w() - LABEL_W) / n;
        for (int c = 0; c < n; c++) {
            int k = n - 1 - c, cx = r.x() + LABEL_W + c * colW + colW / 2;
            g.pose().pushPose();
            g.pose().translate(cx - ICON / 2F, top, 0);
            g.pose().scale(ICON / 32F, ICON / 32F, 1F);
            g.blit(symbol(k), 0, 0, 0, 0, 32, 32, 32, 32);
            g.pose().popPose();
            Component p3 = Component.literal(Slots.PAY3[k] * 100 + "%"), p2 = Component.literal(Slots.PAY2[k] * 100 + "%");
            g.drawString(font, p3, cx - font.width(p3) / 2, top + ICON + 1, c < 2 ? UiTheme.TITLE : UiTheme.TEXT, false);
            g.drawString(small, p2, cx - small.width(p2) / 2, top + ICON + 12, UiTheme.TEXT_DIM, false);
        }
        // 操作の札(山吹 = 賭け、青緑 = 回す)
        String bet = Component.translatable("mmmo.casino.slot.hint.bet").getString(), spin = Component.translatable("mmmo.casino.slot.hint.spin").getString();
        int bw = font.width(bet) + 12, sw = font.width(spin) + 12, hx = all.centerX() - (bw + sw + 4) / 2, hy = all.y() + PaperTag.OVER + BODY + 9;
        PaperTag.tag(g, UiSprites.CARD_MUSTARD, hx, hy, bw, bet, UiTheme.TEXT);
        PaperTag.tag(g, UiSprites.CARD_TEAL, hx + bw + 4, hy, sw, spin, UiTheme.ON_DARK);
    }

    private static ResourceLocation symbol(int i) {
        return Mmmo.id("textures/gui/casino/symbol_" + Slots.SYMBOLS[i] + ".png");
    }
}
