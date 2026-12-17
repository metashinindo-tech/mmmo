package com.mmmo.client.ui.hud;

import com.mmmo.client.ClientQuests;
import com.mmmo.client.ui.QuestText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.quest.QuestSyncPayload;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * 依頼の追跡(右)。受けている依頼の名前と目標の進み具合。満たした依頼は報告の先を出す。枠に収まらない分は省く。
 * その下に、受けているギルドの依頼(討伐・納品・護衛)と進みを 1 つの枠にまとめて出す(依頼者の指示 2026-11-17。1 件 1 行。満たした物は「報告できる」)。
 */
public final class QuestTrackerHud implements HudElement {

    private static final int BACK = 0x60000000, PAD = 3, LINE = 10;
    /** 描く大きさ(依頼者の指示 2026-11-17「小さくして」。右上を止めたまま縮める。文字の入る量は変わらず、入る行は増える)。 */
    public static final float SCALE = 0.75F;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        // 会話の間は出さない(選択肢と重なる: 2026-11-26)
        if (mc.screen instanceof com.mmmo.client.ui.DialogueScreen) return;
        QuestSyncPayload qs = ClientQuests.get();
        java.util.List<com.mmmo.guild.GuildStatePayload.Req> guild = com.mmmo.client.ClientGuild.mine();
        if (qs.quests().isEmpty() && guild.isEmpty()) return;
        Rect area = UiLayout.tracker(g.guiWidth(), g.guiHeight(), MinimapHud.shown(mc));
        g.pose().pushPose();
        g.pose().translate(area.right() - area.w() * SCALE, area.y(), 0F);
        g.pose().scale(SCALE, SCALE, 1F);
        draw(g, mc, new Rect(0, 0, area.w(), (int) (area.h() / SCALE)), qs, guild);
        g.pose().popPose();
    }

    /** 枠 r の中に描く(縮める前の大きさの座標)。 */
    private static void draw(GuiGraphics g, Minecraft mc, Rect r, QuestSyncPayload qs, java.util.List<com.mmmo.guild.GuildStatePayload.Req> guild) {
        int y = r.y(), maxY = r.bottom();
        for (QuestSyncPayload.Quest q : qs.quests()) {
            int lines = 1 + (q.ready() ? 1 : q.goals().size());
            int h = lines * LINE + PAD * 2;
            if (y + h > maxY) break;
            g.fill(r.x(), y, r.right(), y + h, BACK);
            line(g, mc, QuestText.title(q.id()), r, y + PAD, UiTheme.HUD_TITLE);
            int ly = y + PAD + LINE;
            if (q.ready()) {
                line(g, mc, QuestText.report(q), r, ly, UiTheme.HUD_TEXT_REPORT);
            } else {
                for (QuestSyncPayload.Goal goal : q.goals()) {
                    boolean done = QuestText.done(goal);
                    line(g, mc, Component.literal(done ? "✔ " : "・").append(QuestText.goal(goal)), r, ly, done ? UiTheme.HUD_TEXT_DONE : UiTheme.HUD_TEXT);
                    ly += LINE;
                }
            }
            y += h + 2;
        }
        if (guild.isEmpty()) return;
        // 入る件数だけ出す(題名 1 行 + 1 件 1 行)
        int fit = Math.min(guild.size(), (maxY - y - PAD * 2) / LINE - 1);
        if (fit <= 0) return;
        g.fill(r.x(), y, r.right(), y + (fit + 1) * LINE + PAD * 2, BACK);
        line(g, mc, Component.translatable("mmmo.guild.track"), r, y + PAD, UiTheme.HUD_TITLE);
        for (int i = 0; i < fit; i++) {
            com.mmmo.guild.GuildStatePayload.Req req = guild.get(i);
            boolean ready = req.value() >= req.count();
            // 満たした物: 「✔ 討伐: 平原狼 ×6(報告できる)」
            Component text = ready ? Component.translatable("mmmo.guild.row_escort", com.mmmo.client.ui.GuildScreen.title(req, false), Component.translatable("mmmo.guild.state.2"))
                    : com.mmmo.client.ui.GuildScreen.title(req, true);
            line(g, mc, Component.literal(ready ? "✔ " : "・").append(text), r, y + PAD + LINE * (i + 1), ready ? UiTheme.HUD_TEXT_REPORT : UiTheme.HUD_TEXT);
        }
    }

    /** 1 行(幅を超える分は切る)。 */
    private static void line(GuiGraphics g, Minecraft mc, Component text, Rect r, int y, int color) {
        FormattedCharSequence first = TRACKER_TEXT.firstLine(mc, text, r.w() - PAD * 2);
        g.drawString(mc.font, first, r.x() + PAD, y, color, true);
    }

    private static final TrackerText TRACKER_TEXT = new TrackerText();
}
