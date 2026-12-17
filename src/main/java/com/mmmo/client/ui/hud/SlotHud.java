package com.mmmo.client.ui.hud;

import com.mmmo.Mmmo;
import com.mmmo.casino.SlotLeverBlock;
import com.mmmo.casino.Slots;
import com.mmmo.client.fx.SlotReels;
import com.mmmo.client.ui.UiDraw;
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

    private static final int BACK = 0x80000000, LABEL_W = 46, ICON = 16;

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
        Font font = mc.font;
        Rect r = UiLayout.slotPay(g.guiWidth(), g.guiHeight());
        g.fill(r.x(), r.y(), r.right(), r.bottom(), BACK);
        // 上の行: 題、右にその台の賭けと自分のコイン
        UiDraw.hudText(g, font, Component.translatable("mmmo.casino.slot.title"), r.x() + 4, r.y() + 3, UiTheme.HUD_TITLE);
        Component status = SlotReels.coins() >= 0 ? Component.translatable("mmmo.casino.slot.status", SlotReels.bet(machine), SlotReels.coins())
                : Component.translatable("mmmo.casino.slot.bet", SlotReels.bet(machine));
        UiDraw.hudText(g, font, status, r.right() - 4 - font.width(status), r.y() + 3, UiTheme.HUD_TEXT);
        // 配当の表: 左に行の名前、絵柄は倍率の高い順
        int top = r.y() + 13, n = Slots.SYMBOLS.length;
        UiDraw.hudText(g, font, Component.translatable("mmmo.casino.slot.pay3"), r.x() + 4, top + ICON + 1, UiTheme.HUD_TEXT);
        UiDraw.hudText(g, font, Component.translatable("mmmo.casino.slot.pay2"), r.x() + 4, top + ICON + 10, UiTheme.HUD_TEXT_DIM);
        int colW = (r.w() - LABEL_W - 4) / n;
        for (int c = 0; c < n; c++) {
            int k = n - 1 - c, cx = r.x() + LABEL_W + c * colW + colW / 2;
            g.pose().pushPose();
            g.pose().translate(cx - ICON / 2F, top, 0);
            g.pose().scale(ICON / 32F, ICON / 32F, 1F);
            g.blit(symbol(k), 0, 0, 0, 0, 32, 32, 32, 32);
            g.pose().popPose();
            UiDraw.hudTextCentered(g, font, Component.literal(Slots.PAY3[k] * 100 + "%"), cx, top + ICON + 1, c < 2 ? UiTheme.HUD_TITLE : UiTheme.HUD_TEXT);
            UiDraw.hudTextCentered(g, font, Component.literal(Slots.PAY2[k] * 100 + "%"), cx, top + ICON + 10, UiTheme.HUD_TEXT_DIM);
        }
        // 下の行: 操作
        Component hint = Component.translatable("mmmo.casino.slot.hint.bet").append("  ").append(Component.translatable("mmmo.casino.slot.hint.spin"));
        UiDraw.hudTextCentered(g, font, hint, r.centerX(), r.bottom() - 10, UiTheme.HUD_TEXT_DIM);
    }

    private static ResourceLocation symbol(int i) {
        return Mmmo.id("textures/gui/casino/symbol_" + Slots.SYMBOLS[i] + ".png");
    }
}
