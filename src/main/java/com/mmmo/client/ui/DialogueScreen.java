package com.mmmo.client.ui;

import com.mmmo.npc.DialogueChoicePayload;
import com.mmmo.npc.DialoguePayload;
import com.mmmo.npc.NpcDef;
import com.mmmo.ui.UiLayout.Rect;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 会話の画面(依頼者の選び 2026-12-24「は 切り貼りの色紙」)。画面の下に破いた紙(文)、上の縁に山吹の名札、右に選択肢の色紙(一番上は朱。数字キー 1〜9 でも選べる)。
 * 話す人は景色の中に見えているので、顔の枠は出さない。後ろの HUD は隠す(Hud.quiet)。
 * 判定はサーバー: 選んだ番号を送るだけ。閉じる(Esc)・選択肢の無い場面の「次へ」(どこかをクリック・空白・Enter)は -1。
 * 文字送りの途中でクリック・空白キーを押すと、全部を出す。選択肢は文を出しきってから見せる。
 */
public class DialogueScreen extends MmmoScreen {

    /** 1 tick に出す文字の数。 */
    public static final int CHARS_PER_TICK = 2;
    /** 全体の幅の上限・左右の余白の下限・下の余白、紙の高さの下限・中の余白・行の高さ。 */
    private static final int MAX_W = 470, SIDE_MIN = 10, BOTTOM = 14, MIN_H = 66, PAD = 14, LINE = 13;
    /** 選択肢の幅・紙との間・高さ・間(多い時は詰める)、名札の高さ。 */
    private static final int CHOICE_W = 120, CHOICE_SPACE = 10, CHOICE_H = 20, CHOICE_GAP = 4, MANY = 5, PLATE_H = 18;

    private DialoguePayload payload;
    private int shown;
    private boolean answered;
    private int ticks;

    public DialogueScreen(DialoguePayload payload) {
        super(Component.translatable(NpcDef.nameKey(payload.npc())), MAX_W, MIN_H);
        this.payload = payload;
    }

    /** サーバーから場面が届いた。 */
    public static void show(DialoguePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.closing()) {
            if (mc.screen instanceof DialogueScreen d) {
                d.answered = true;
                d.onClose();
            }
            return;
        }
        if (mc.screen instanceof DialogueScreen d && !d.answered) d.next(p);
        else mc.setScreen(new DialogueScreen(p));
    }

    private void next(DialoguePayload p) {
        this.payload = p;
        this.shown = 0;
        rebuildWidgets();
    }

    private Component text() {
        return Component.translatable(payload.text());
    }

    private int textW() {
        return panel.w() - PAD * 2;
    }

    @Override
    protected void init() {
        super.init();
        // 紙: 画面の下。右に選択肢の分を空ける。高さは本文の行数に合わせる(画面の半分まで)
        int all = Math.min(MAX_W, this.width - 2 * Math.max(SIDE_MIN, this.width / 20)), x = (this.width - all) / 2, w = all - CHOICE_W - CHOICE_SPACE;
        int lines = UiText.split(font, text(), w - PAD * 2).size() + (reward() != null ? 1 : 0);   // 依頼の報酬の行(2026-11-21)
        int h = Math.min(this.height / 2, Math.max(MIN_H, PAD + PLATE_H / 2 + lines * LINE + 8));
        panel = new Rect(x, this.height - h - BOTTOM, w, h);
        List<String> choices = payload.choices();
        int n = choices.size(), ch = n > MANY ? CHOICE_H - 4 : CHOICE_H, step = ch + (n > MANY ? 1 : CHOICE_GAP);
        int top = Math.min(panel.y() + 6, panel.bottom() - n * step);
        for (int i = 0; i < n; i++) {
            int idx = i;
            Component text = Component.literal(UiText.fit(font, label(i).getString(), CHOICE_W - 10));
            MmmoButton b = addRenderableWidget(new MmmoButton(panel.right() + CHOICE_SPACE, top + i * step, CHOICE_W, ch, text, () -> send(idx)).style(i == 0 ? MmmoButton.Style.FIRST : MmmoButton.Style.CHOICE));
            if (!text.getString().equals(label(i).getString())) b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(label(i)));
        }
    }

    /** 受ける選択肢の依頼の報酬の文(無ければ null。依頼者の指示 2026-11-21: 受ける前に報酬を見せる)。 */
    private Component reward() {
        String r = payload.reward();
        if (r == null || r.isEmpty()) return null;
        String[] v = r.split(",");
        if (v.length < 2) return null;
        return Component.translatable("mmmo.quest.reward_preview", v[0], v[1]);
    }

    /** 選択肢の文(頭に番号。長い物は「…」で切り、全文は乗せた時の吹き出し)。 */
    private Component label(int i) {
        Component c = Component.translatable(payload.choices().get(i));
        return Component.literal((i + 1) + "  ").append(c);
    }

    @Override
    protected <T extends net.minecraft.client.gui.components.events.GuiEventListener & net.minecraft.client.gui.components.Renderable & net.minecraft.client.gui.narration.NarratableEntry> T addRenderableWidget(T w) {
        if (w instanceof MmmoButton b) b.visible = shown >= text().getString().length();
        return super.addRenderableWidget(w);
    }

    private boolean allShown() {
        return shown >= text().getString().length();
    }

    private void send(int index) {
        if (!allShown()) {
            shown = Integer.MAX_VALUE;
            return;
        }
        PacketDistributor.sendToServer(new DialogueChoicePayload(index));
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
        if (shown < Integer.MAX_VALUE - CHARS_PER_TICK) shown += CHARS_PER_TICK;
        boolean all = allShown();
        for (var child : children()) if (child instanceof MmmoButton b) b.visible = all;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 話す人と景色をそのまま見せる
    }

    @Override
    protected void drawFrame(GuiGraphics g) {
        g.blitSprite(UiSprites.DIALOG, panel.x(), panel.y(), panel.w(), panel.h());
        // 名札(紙の上の縁に貼る)
        Font f = BookFont.gui(NAME);
        int nw = f.width(this.title) + 24, ny = panel.y() - PLATE_H / 2;
        g.blitSprite(UiSprites.NAMEPLATE, panel.x() + 8, ny, nw, PLATE_H);
        g.drawString(f, this.title, panel.x() + 20, ny + 4, UiTheme.TEXT, false);
    }

    /** 名札の字の大きさ。 */
    private static final float NAME = 10F;

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        String all = text().getString();
        String part = all.substring(0, Math.min(all.length(), shown));
        int x = panel.x() + PAD, y = panel.y() + PAD + 1;
        Component reward = reward();
        int maxY = panel.bottom() - 6 - LINE - (reward != null ? LINE : 0);
        for (FormattedCharSequence line : UiText.split(font, Component.literal(part), textW())) {
            if (y > maxY) break;
            g.drawString(font, line, x, y, UiTheme.TEXT, false);
            y += LINE;
        }
        // 依頼の報酬(文を出しきったら、紙の下の段に)
        if (reward != null && allShown()) g.drawString(font, UiText.fit(font, reward.getString(), textW()), x, panel.bottom() - 6 - LINE, UiTheme.TITLE, false);
        // 選択肢の無い場面: 文を出しきったら、右下に「次へ」の印が点滅
        if (allShown() && payload.choices().isEmpty() && (ticks / 8) % 2 == 0) {
            int cx = panel.right() - PAD, cy = panel.bottom() - 14;
            for (int k = 0; k < 4; k++) g.fill(cx - 4 + k, cy + k, cx + 4 - k, cy + k + 1, UiTheme.TITLE);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!allShown()) {
            shown = Integer.MAX_VALUE;
            return true;
        }
        if (payload.choices().isEmpty()) {
            send(-1);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER) && !allShown()) {
            shown = Integer.MAX_VALUE;
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER) && payload.choices().isEmpty()) {
            send(-1);
            return true;
        }
        // 数字キーで選ぶ
        int n = keyCode - GLFW.GLFW_KEY_1;
        if (n >= 0 && n < 9 && n < payload.choices().size() && allShown()) {
            play(com.mmmo.core.registry.ModSounds.UI_CLICK.get());
            send(n);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (!answered) {
            answered = true;
            PacketDistributor.sendToServer(new DialogueChoicePayload(-1));
        }
        super.onClose();
    }
}
