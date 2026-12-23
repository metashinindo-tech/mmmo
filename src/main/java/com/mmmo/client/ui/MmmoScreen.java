package com.mmmo.client.ui;

import com.mmmo.core.registry.ModSounds;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;

/**
 * 専用UIの画面の土台。画面は全部これを継承する(枠・見出し・開閉の演出・効果音を揃えるため)。
 * - 枠は画面の中央。望む大きさが収まらない GUI 倍率では、自動で縮む(UiLayout.panel)。中身は panel の中に収めて描く。
 * - 開く時は少し小さい所から広がり、閉じる時は縮んで消える。閉じる間は操作を受け付けない。
 * - 部品(ボタンなど)は addRenderableWidget で足す。
 * - ボタンは合図(payload)を送るだけにし、判定はサーバーで行う。
 * - ゲームは止めない(マルチプレイ前提)。
 */
public abstract class MmmoScreen extends Screen {

    /** 開く・閉じる演出の長さ(tick)。 */
    public static final int OPEN_TICKS = 4, CLOSE_TICKS = 3;
    /** 演出の始まりの大きさ(1 = 等倍)。 */
    public static final float OPEN_SCALE = 0.92F;
    /** 見出しの位置(枠の上端から)。 */
    public static final int TITLE_Y = 8;

    private final int wantW, wantH;
    private int age;
    private boolean opened, closing;
    private int closeAge;
    /** 枠の位置と大きさ(init で決まる)。 */
    protected Rect panel = new Rect(0, 0, 1, 1);

    protected MmmoScreen(Component title, int wantW, int wantH) {
        super(title);
        this.wantW = wantW;
        this.wantH = wantH;
    }

    @Override
    protected void init() {
        this.panel = UiLayout.panel(this.width, this.height, wantW, wantH);
        if (!opened) {
            opened = true;
            play(ModSounds.UI_OPEN.get());
        }
    }

    /** 枠の中身を描く。座標は画面の単位。panel の中に収めること。 */
    protected abstract void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick);

    @Override
    public void tick() {
        age++;
        if (closing && ++closeAge >= CLOSE_TICKS) super.onClose();
    }

    /** 開閉の進み具合(0 = 閉じている、1 = 開ききった)。 */
    private float progress(float partialTick) {
        if (closing) return 1F - Mth.clamp((closeAge + partialTick) / CLOSE_TICKS, 0F, 1F);
        float k = Mth.clamp((age + partialTick) / OPEN_TICKS, 0F, 1F);
        return 1F - (1F - k) * (1F - k);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        float k = progress(partialTick);
        float scale = Mth.lerp(k, OPEN_SCALE, 1F);
        g.pose().pushPose();
        g.pose().translate(panel.centerX(), panel.centerY(), 0F);
        g.pose().scale(scale, scale, 1F);
        g.pose().translate(-panel.centerX(), -panel.centerY(), 0F);
        drawFrame(g);
        renderContent(g, mouseX, mouseY, partialTick);
        for (GuiEventListener child : this.children()) {
            if (child instanceof Renderable renderable) renderable.render(g, mouseX, mouseY, partialTick);
        }
        g.pose().popPose();
        // 画面の下の知らせ(HUD の文は板の後ろに隠れるので、ここで上に出す)
        ScreenNotice.render(g, this.font, panel, this.width, this.height);
    }

    /** 枠と見出し。会話の画面は別の形に変える。
     *  2026-11-25: メニューと同じ木と金の外枠(UiSprites.PANEL を作り直した)と、暗い木の見出しの板(依頼者「MMMO の全画面」)。 */
    protected void drawFrame(GuiGraphics g) {
        UiDraw.panel(g, panel);
        drawGround(g);
        int tw = Math.min(panel.w() - 40, this.font.width(this.title) + TITLE_PAD * 2);
        g.blitSprite(UiSprites.MENU_TITLE, panel.centerX() - tw / 2, panel.y() + TITLE_PLATE_Y, tw, TITLE_PLATE_H);
        g.drawString(this.font, this.title, panel.centerX() - this.font.width(this.title) / 2, panel.y() + TITLE_PLATE_Y + 5, UiTheme.RIBBON, true);
    }

    /** 枠の中の地(枠を描いた後、見出しの板の前)。既定は枠の絵の羊皮紙のまま。 */
    protected void drawGround(GuiGraphics g) {}

    /** 見出しの板の上端(枠の上端から)と高さ(メニューと同じ)。 */
    public static final int TITLE_PLATE_Y = 1, TITLE_PLATE_H = 18;

    /** 見出しの帯の上端(枠の上端から)・高さ・文字の左右の余白。 */
    public static final int TITLE_BAR_Y = 4, TITLE_BAR_H = 16, TITLE_PAD = 18;

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 上は薄く、下ほど暗い幕(真ん中の枠が浮いて見える)
        g.fillGradient(0, 0, this.width, this.height, UiTheme.DIM_TOP, UiTheme.DIM);
    }

    @Override
    public void onClose() {
        if (closing) return;
        closing = true;
        closeAge = 0;
        play(ModSounds.UI_CLOSE.get());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return closing || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return closing || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** UI の効果音(決定音は ModSounds.UI_CLICK)。 */
    protected static void play(SoundEvent sound) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1F));
    }
}
