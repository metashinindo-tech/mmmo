package com.mmmo.client.ui;

import com.mmmo.npc.DialogueChoicePayload;
import com.mmmo.npc.DialoguePayload;
import com.mmmo.npc.NpcDef;
import com.mmmo.ui.UiLayout.Rect;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 会話の画面(依頼者の指示 2026-11-17: RPG 風の下の窓と見た目の質感)。画面の下に横長の窓、左に話す人の顔(近くに居ればその NPC の姿を映す)、
 * 窓の上に名札、選択肢は窓の上の右に縦に並べる(数字キー 1〜9 でも選べる)。上はゲームの景色が見える。
 * 判定はサーバー: 選んだ番号を送るだけ。閉じる(Esc)・選択肢の無い場面の「次へ」(どこかをクリック・空白・Enter)は -1。
 * 文字送りの途中でクリック・空白キーを押すと、全部を出す。選択肢は文を出しきってから見せる。
 */
public class DialogueScreen extends MmmoScreen {

    /** 1 tick に出す文字の数。 */
    public static final int CHARS_PER_TICK = 2;
    /** 窓の幅の上限・高さの下限・余白・顔の枠の大きさの上限・下の余白・行の間。 */
    private static final int MAX_W = 460, MIN_H = 76, PAD = 10, PORTRAIT_MAX = 60, BOTTOM = 6, LINE_GAP = 2;
    /** 選択肢の行の高さ・間・幅の下限・名札の高さ。 */
    private static final int CHOICE_H = 16, CHOICE_GAP = 2, CHOICE_MIN_W = 130, PLATE_H = 14;
    /** 顔を探す距離(ブロック)。 */
    private static final double FACE_RANGE = 24;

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

    private int portraitSize() {
        return Math.min(PORTRAIT_MAX, panel.h() - PAD * 2);
    }

    private int textX() {
        return panel.x() + PAD + portraitSize() + PAD;
    }

    private int textW() {
        return panel.right() - PAD - textX();
    }

    @Override
    protected void init() {
        super.init();
        // 窓: 画面の下。高さは本文の行数に合わせる(画面の半分まで)
        int w = Math.min(MAX_W, this.width - 16);
        int textW = w - PAD * 3 - PORTRAIT_MAX;
        int lines = com.mmmo.client.ui.UiText.split(font, text(), textW).size() + (reward() != null ? 1 : 0);   // 依頼の報酬の行(2026-11-21)
        int h = Math.min(this.height / 2, Math.max(MIN_H, PAD * 2 + 4 + lines * (font.lineHeight + LINE_GAP)));
        panel = new Rect((this.width - w) / 2, this.height - h - BOTTOM, w, h);
        List<String> choices = payload.choices();
        if (choices.isEmpty()) return;
        int cw = CHOICE_MIN_W;
        for (int i = 0; i < choices.size(); i++) cw = Math.max(cw, font.width(label(i)) + 18);
        cw = Math.min(cw, w * 3 / 4);
        int x = panel.right() - cw;
        int bottom = panel.y() - PLATE_H / 2 - 2;
        int top = bottom - choices.size() * CHOICE_H - (choices.size() - 1) * CHOICE_GAP;
        // 右上の小さな地図に重なる時は、地図の左へずらす
        Rect map = com.mmmo.ui.UiLayout.minimap(this.width, this.height);
        if (top < map.bottom() + 12 && x + cw > map.x() - 4) x = Math.max(panel.x(), map.x() - 4 - cw);
        for (int i = 0; i < choices.size(); i++) {
            int idx = i;
            Component text = Component.literal(com.mmmo.client.ui.UiText.fit(font, label(i).getString(), cw - 14));
            addRenderableWidget(new MmmoButton(x, top + i * (CHOICE_H + CHOICE_GAP), cw, CHOICE_H, text, () -> send(idx)).style(MmmoButton.Style.CHOICE));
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

    /** 選択肢の文(頭に番号。長い物は「…」で切る)。 */
    private Component label(int i) {
        Component c = Component.translatable(payload.choices().get(i));
        return Component.literal((i + 1) + ". ").append(c);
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
        // 上は景色が見えるように、下だけを暗くする
        g.fillGradient(0, this.height / 3, this.width, this.height, 0x00000000, 0xA0080810);
    }

    @Override
    protected void drawFrame(GuiGraphics g) {
        g.blitSprite(UiSprites.DIALOG, panel.x(), panel.y(), panel.w(), panel.h());
        // 顔: 近くに居ればその NPC の姿(マウスの方を向く)。居なければ名前の頭文字
        int ps = portraitSize();
        Rect face = new Rect(panel.x() + PAD, panel.y() + (panel.h() - ps) / 2, ps, ps);
        g.blitSprite(UiSprites.PORTRAIT, face.x(), face.y(), face.w(), face.h());
        LivingEntity who = speaker();
        if (who != null) {
            float scale = ps * 0.95F;
            // 顔はこちらを向かせる(マウスの代わりに枠の真ん中の少し上を見せる)
            float cx = face.x() + face.w() / 2F, cy = face.y() + face.h() * 0.3F;
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, face.x() + 3, face.y() + 3, face.right() - 3, face.bottom() - 3, (int) scale,
                    who.getBbHeight() * 0.42F, cx, cy, who);
        } else {
            String s = this.title.getString();
            if (!s.isEmpty()) {
                Component head = Component.literal(s.substring(s.length() - 1));
                g.pose().pushPose();
                g.pose().translate(face.x() + face.w() / 2F, face.y() + face.h() / 2F, 0);
                g.pose().scale(2.5F, 2.5F, 1F);
                g.drawString(font, head, -font.width(head) / 2, -4, UiTheme.TITLE, false);
                g.pose().popPose();
            }
        }
        // 名札(窓の上の縁に載せる)
        int nw = font.width(this.title) + 16;
        int ny = panel.y() - PLATE_H / 2;
        g.blitSprite(UiSprites.NAMEPLATE, panel.x() + PAD, ny, nw, PLATE_H);
        g.drawString(font, this.title, panel.x() + PAD + 8, ny + 3, UiTheme.NAME_ON_PLATE, false);
    }

    /** 話している NPC(自分の近くの、同じ名前の NPC。居なければ null)。 */
    private LivingEntity speaker() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || payload.npc().isEmpty()) return null;
        LivingEntity best = null;
        double bestD = FACE_RANGE * FACE_RANGE;
        for (var e : mc.level.getEntitiesOfClass(com.mmmo.npc.NpcEntity.class, mc.player.getBoundingBox().inflate(FACE_RANGE), n -> payload.npc().equals(n.npcId()))) {
            double d = e.distanceToSqr(mc.player);
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        String all = text().getString();
        String part = all.substring(0, Math.min(all.length(), shown));
        int y = panel.y() + PAD + 4;
        Component reward = reward();
        int maxY = panel.bottom() - PAD - font.lineHeight - (reward != null ? font.lineHeight + LINE_GAP : 0);
        for (FormattedCharSequence line : com.mmmo.client.ui.UiText.split(font, Component.literal(part), textW())) {
            if (y > maxY) break;
            g.drawString(font, line, textX(), y, UiTheme.TEXT, false);
            y += font.lineHeight + LINE_GAP;
        }
        // 依頼の報酬(文を出しきったら、窓の下の段に)
        if (reward != null && allShown())
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, reward.getString(), textW()), textX(), panel.bottom() - PAD - font.lineHeight, UiTheme.TEXT_REPORT, false);
        // 選択肢の無い場面: 文を出しきったら、右下に「次へ」の印が点滅
        if (allShown() && payload.choices().isEmpty() && (ticks / 8) % 2 == 0) {
            g.drawString(font, Component.literal("▼"), panel.right() - PAD - 6, panel.bottom() - PAD - 6, UiTheme.TITLE, false);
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
