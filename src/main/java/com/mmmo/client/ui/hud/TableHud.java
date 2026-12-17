package com.mmmo.client.ui.hud;

import com.mmmo.casino.table.CasinoTables;
import com.mmmo.casino.table.PokerHands;
import com.mmmo.casino.table.PoolStatePayload;
import com.mmmo.casino.table.PoolTable;
import com.mmmo.casino.table.PoolZones;
import com.mmmo.casino.table.Roulette;
import com.mmmo.casino.table.SeatTable;
import com.mmmo.casino.table.SeatZones;
import com.mmmo.casino.table.TableSpot;
import com.mmmo.client.casino.TableRender;
import com.mmmo.client.fx.SlotReels;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * カジノの遊びの机の説明(机に視点が合っている間。場所はスロットの配当の表と同じ UiLayout.slotPay)。
 * 遊びの名前、自分のチップとコイン、視点の先の枠を押すと何が起きるか(枠の外なら遊びの決まり)、ポーカーは役の倍率。
 */
public final class TableHud implements HudElement {

    private static final int BACK = 0x80000000, LINE = 10;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        TableRender.Hover h = TableRender.hover(mc);
        if (h == null) return;
        Font font = mc.font;
        TableSpot.Kind kind = h.spot().kind();
        String key = kind.name().toLowerCase(java.util.Locale.ROOT);
        List<Component> lines = new ArrayList<>();
        for (String line : hint(kind, key, h.zone(), h.spot().index()).getString().split("\n")) lines.add(Component.literal(line));   // 長い説明は文の中の改行で 2 行に
        if (kind == TableSpot.Kind.POKER) {
            for (int from = PokerHands.PAIR; from <= PokerHands.STRAIGHT_FLUSH; from += 3) {
                StringBuilder sb = new StringBuilder();
                for (int c = from; c < from + 3 && c <= PokerHands.STRAIGHT_FLUSH; c++)
                    sb.append(sb.length() > 0 ? " " : "").append(Component.translatable("mmmo.casino.poker.hand." + c).getString()).append(" ").append(PokerHands.PAY[c] * 100).append("%");
                lines.add(Component.literal(sb.toString()));
            }
        }
        Rect r = UiLayout.slotPay(g.guiWidth(), g.guiHeight());
        int height = 15 + lines.size() * LINE + 2;
        g.fill(r.x(), r.y(), r.right(), r.y() + height, BACK);
        UiDraw.hudText(g, font, Component.translatable("mmmo.casino." + key + ".title"), r.x() + 4, r.y() + 3, UiTheme.HUD_TITLE);
        Component status = SlotReels.coins() >= 0 ? Component.translatable("mmmo.casino.table.status", TableRender.chip(), SlotReels.coins())
                : Component.translatable("mmmo.casino.table.chip", TableRender.chip());
        UiDraw.hudText(g, font, status, r.right() - 4 - font.width(status), r.y() + 3, UiTheme.HUD_TEXT);
        for (int i = 0; i < lines.size(); i++)
            UiDraw.hudText(g, font, Component.literal(UiText.fit(font, lines.get(i).getString(), r.w() - 8)), r.x() + 4, r.y() + 15 + i * LINE, i == 0 ? UiTheme.HUD_TEXT : UiTheme.HUD_TEXT_DIM);
    }

    /** 視点の先の枠を押すと何が起きるか(枠の外は遊びの決まり)。 */
    private static Component hint(TableSpot.Kind kind, String key, int zone, int table) {
        if (zone < 0) return Component.translatable("mmmo.casino.hud." + key + ".rule");
        if (kind == TableSpot.Kind.RACE || kind == TableSpot.Kind.ARENA) {
            if (zone == PoolZones.CHIP) return Component.translatable("mmmo.casino.hud.chip");
            if (zone == PoolZones.CLEAR) return Component.translatable("mmmo.casino.hud.clear");
            PoolStatePayload s = TableRender.pool(table);
            if (s == null || zone >= s.entrants().length) return Component.translatable("mmmo.casino.hud." + key + ".rule");
            return Component.translatable("mmmo.casino.hud.pool.bet", Component.translatable("entity.mmmo." + PoolTable.ROSTER[s.entrants()[zone]]),
                    String.valueOf(s.odds10()[zone] * 10));
        }
        if (kind == TableSpot.Kind.MIMIC) {
            if (zone == com.mmmo.casino.table.MimicChests.CHIP) return Component.translatable("mmmo.casino.hud.chip");
            if (zone == com.mmmo.casino.table.MimicChests.MIMIC_BTN) return Component.translatable("mmmo.casino.hud.mimic.count");
            if (zone == com.mmmo.casino.table.MimicChests.CASH) return Component.translatable("mmmo.casino.hud.mimic.cash");
            return Component.translatable("mmmo.casino.hud.mimic.chest");
        }
        if (kind == TableSpot.Kind.ROULETTE) {
            if (zone <= 36) return Component.translatable("mmmo.casino.hud.roulette.number", zone);
            if (zone == Roulette.CHIP) return Component.translatable("mmmo.casino.hud.chip");
            if (zone == Roulette.CLEAR) return Component.translatable("mmmo.casino.hud.clear");
            return Component.translatable("mmmo.casino.hud.roulette.outside", Component.translatable("mmmo.casino.roulette.zone." + zone));
        }
        if (zone == SeatZones.CHIP) return Component.translatable("mmmo.casino.hud.chip");
        if (zone == SeatZones.CLEAR) return Component.translatable("mmmo.casino.hud.clear");
        int part = SeatZones.part(zone);
        if (part == SeatZones.BET) return Component.translatable("mmmo.casino.hud.bet", SeatTable.BET_MAX);
        if (kind == TableSpot.Kind.POKER && part >= SeatZones.CARD) return Component.translatable("mmmo.casino.hud.poker.card");
        return Component.translatable("mmmo.casino.hud." + key + "." + part);
    }
}
