package com.mmmo.client.ui.hud;

import com.mmmo.casino.pachinko.PinballBoard;
import com.mmmo.client.casino.PachinkoRender;
import com.mmmo.client.fx.SlotReels;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * ピンボール台の説明(依頼者の指示 2026-11-26「パチンコはピンボールに変えて」。名前はパチンコのまま)。台を見ている間と自分が遊んでいる間、
 * 画面の上の中央(スロットの配当の表と同じ UiLayout.slotPay)に出す。遊んでいる間は点数・倍率・玉と今の様子(発射を待つ間は操作も)、遊んでいない時は始め方と払い戻し。
 */
public final class PachinkoHud implements HudElement {

    private static final int BACK = 0x80000000, LINE = 10;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        BlockPos playing = PachinkoRender.playing(mc);
        BlockPos origin = playing != null ? playing : PachinkoRender.target(mc);
        if (origin == null) return;
        Font font = mc.font;
        Rect r = UiLayout.slotPay(g.guiWidth(), g.guiHeight());
        PinballBoard.Game game = playing != null ? PachinkoRender.game(origin) : null;
        Component[] lines;
        if (game != null) {
            // 玉が動いている間は 2 行だけ(盤面の上の方にかぶらないように)。発射を待つ間は操作の説明も
            Component head = Component.translatable("mmmo.casino.pachinko.playing", String.format("%,d", game.score), game.mult, Math.min(game.ball, PinballBoard.BALLS), PinballBoard.BALLS);
            lines = PinballBoard.ready(game)
                    ? new Component[] {head, status(game), Component.translatable("mmmo.casino.pachinko.hint.flip"), Component.translatable("mmmo.casino.pachinko.hint.launch")}
                    : new Component[] {head, status(game)};
        } else {
            lines = new Component[] {
                    Component.translatable("mmmo.casino.pachinko.hint.start", PinballBoard.GAME_COINS, PinballBoard.BALLS),
                    Component.translatable("mmmo.casino.pachinko.hint.flip"),
                    Component.translatable("mmmo.casino.pachinko.pay", String.format("%,d", PinballBoard.SCORE_PER_COIN), PinballBoard.MAX_PAYOUT),
                    Component.translatable("mmmo.casino.pachinko.points", String.format("%,d", PinballBoard.MONSTER), String.format("%,d", PinballBoard.JACKPOT))};
        }
        g.fill(r.x(), r.y(), r.right(), r.y() + 15 + lines.length * LINE + 2, BACK);
        UiDraw.hudText(g, font, Component.translatable("mmmo.casino.pachinko.title"), r.x() + 4, r.y() + 3, UiTheme.HUD_TITLE);
        Component status = Component.translatable("mmmo.casino.pachinko.status", Math.max(0, SlotReels.coins()));
        UiDraw.hudText(g, font, status, r.right() - 4 - font.width(status), r.y() + 3, UiTheme.HUD_TEXT);
        for (int i = 0; i < lines.length; i++) {
            Component line = Component.literal(com.mmmo.client.ui.UiText.fit(font, lines[i].getString(), r.w() - 8));
            UiDraw.hudText(g, font, line, r.x() + 4, r.y() + 15 + i * LINE, i == 0 && game != null ? UiTheme.HUD_TITLE : i < 2 ? UiTheme.HUD_TEXT : UiTheme.HUD_TEXT_DIM);
        }
    }

    /** 遊んでいる間の今の様子(倒した魔物・光った穴・ボールセーブ・キックバック・マルチボール・TILT)。 */
    private static Component status(PinballBoard.Game g) {
        int down = 0;
        for (int hp : g.hp) if (hp == 0) down++;
        net.minecraft.network.chat.MutableComponent c = Component.translatable("mmmo.casino.pachinko.status.monsters", down, g.hp.length);
        int save = g.saveUntil - g.t;
        if (g.tilted) c.append(" ・ ").append(Component.translatable("mmmo.casino.pachinko.msg.tilt"));
        if (g.bossLit) c.append(" ・ ").append(Component.translatable("mmmo.casino.pachinko.status.boss"));
        if (g.multiball) c.append(" ・ ").append(Component.translatable("mmmo.casino.pachinko.status.multiball"));
        if (save > 0) c.append(" ・ ").append(Component.translatable("mmmo.casino.pachinko.status.save", (save + 20 * PinballBoard.SUB - 1) / (20 * PinballBoard.SUB)));
        if (g.kickback) c.append(" ・ ").append(Component.translatable("mmmo.casino.pachinko.status.kickback"));
        return c;
    }
}
