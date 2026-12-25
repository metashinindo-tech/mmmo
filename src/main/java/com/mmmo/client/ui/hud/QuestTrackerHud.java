package com.mmmo.client.ui.hud;

import com.mmmo.client.ClientQuests;
import com.mmmo.client.ui.QuestText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.quest.QuestSyncPayload;
import com.mmmo.ui.TrackerPick;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * 依頼の追跡(右。破いた紙の書き付け)。追っている依頼を 1 件だけ、名前と目標の進み具合(満たした依頼は報告の先)で出し、残りは「ほか N 件」の札にする
 * (依頼者の決定 2026-12-24。前は受けている依頼を全部並べた)。選び方は ui/TrackerPick。ギルドの依頼は件数に入れ、依頼が 1 件も無い時だけ詳しく出す。
 */
public final class QuestTrackerHud implements HudElement {

    static final int PAD = 6;
    private static final int LINE = 11;
    /** 描く大きさ(依頼者の指示 2026-11-17「小さくして」。右上を止めたまま縮める。文字の入る量は変わらず、入る行は増える)。 */
    public static final float SCALE = 0.75F;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        // 会話の間は出さない(選択肢と重なる: 2026-11-26)
        if (mc.screen instanceof com.mmmo.client.ui.DialogueScreen) return;
        if (RuinsHud.draw(g, mc)) return;   // 変遷する遺跡の中も、その札だけ
        if (MemoryHud.draw(g, mc)) return;   // 燃える前の都の中は、その札だけ(2026-12-24)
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
        TrackerPick pick = TrackerPick.of(qs.quests().stream().map(QuestSyncPayload.Quest::id).toList(), ClientQuests.tracked(), guild.size());
        int y = r.y();
        if (pick.index() >= 0) y = quest(g, mc, r, qs.quests().get(pick.index()));
        else if (pick.guild()) y = request(g, mc, r, guild.getFirst());
        if (pick.others() <= 0) return;
        // 残りの件数の札(右寄せ)
        Component more = Component.translatable("mmmo.quest.track_more", pick.others(), com.mmmo.client.input.MenuKeys.QUESTS.getTranslatedKeyMessage());
        int w = Math.min(r.w(), font(mc).width(more) + PAD * 2), h = LINE + 4;
        if (y + h > r.bottom()) return;
        g.blitSprite(com.mmmo.client.ui.UiSprites.CARD_MUSTARD, r.right() - w, y, w, h);
        g.drawString(font(mc), more, r.right() - w + PAD, y + 3, UiTheme.TEXT, false);
    }

    /** 追っている依頼(題名と目標。満たした依頼は報告の先)。次の y を返す。 */
    private static int quest(GuiGraphics g, Minecraft mc, Rect r, QuestSyncPayload.Quest q) {
        int rows = Math.min(q.ready() ? 1 : q.goals().size(), Math.max(1, (r.h() - PAD * 2) / LINE - 1));
        int h = (1 + rows) * LINE + PAD * 2;
        g.blitSprite(com.mmmo.client.ui.UiSprites.CARD, r.x(), r.y(), r.w(), h);
        line(g, mc, QuestText.title(q.id()), r, r.y() + PAD, UiTheme.TITLE);
        int ly = r.y() + PAD + LINE;
        if (q.ready()) {
            line(g, mc, QuestText.report(q), r, ly, UiTheme.TEXT_REPORT);
        } else {
            for (QuestSyncPayload.Goal goal : q.goals().subList(0, rows)) {
                boolean done = QuestText.done(goal);
                line(g, mc, Component.literal(done ? "✔ " : "・").append(QuestText.goal(goal)), r, ly, done ? UiTheme.TEXT_DONE : UiTheme.TEXT);
                ly += LINE;
            }
        }
        return r.y() + h + 2;
    }

    /** ギルドの依頼 1 件(依頼を 1 件も受けていない時だけ)。次の y を返す。 */
    private static int request(GuiGraphics g, Minecraft mc, Rect r, com.mmmo.guild.GuildStatePayload.Req req) {
        int h = 2 * LINE + PAD * 2;
        g.blitSprite(com.mmmo.client.ui.UiSprites.CARD, r.x(), r.y(), r.w(), h);
        line(g, mc, Component.translatable("mmmo.guild.track"), r, r.y() + PAD, UiTheme.TITLE);
        boolean ready = req.value() >= req.count();
        // 満たした物: 「✔ 討伐: 平原狼 ×6(報告できる)」
        Component text = ready ? Component.translatable("mmmo.guild.row_escort", com.mmmo.client.ui.GuildScreen.title(req, false), Component.translatable("mmmo.guild.state.2"))
                : com.mmmo.client.ui.GuildScreen.title(req, true);
        line(g, mc, Component.literal(ready ? "✔ " : "・").append(text), r, r.y() + PAD + LINE, ready ? UiTheme.TEXT_REPORT : UiTheme.TEXT);
        return r.y() + h + 2;
    }

    /** 1 行(幅を超える分は切る)。 */
    static void line(GuiGraphics g, Minecraft mc, Component text, Rect r, int y, int color) {
        FormattedCharSequence first = TRACKER_TEXT.firstLine(mc, font(mc), text, r.w() - PAD * 2);
        g.drawString(font(mc), first, r.x() + PAD, y, color, false);
    }

    /** 縮めて描く分も入れて、画面の画素ちょうどの字。 */
    static net.minecraft.client.gui.Font font(Minecraft mc) {
        return com.mmmo.client.ui.BookFont.of(9.4F, mc.getWindow().getGuiScale() * SCALE);
    }

    private static final TrackerText TRACKER_TEXT = new TrackerText();
}
