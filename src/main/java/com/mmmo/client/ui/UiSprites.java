package com.mmmo.client.ui;

import com.mmmo.Mmmo;
import net.minecraft.resources.ResourceLocation;

/** 専用UIの素材の名前(assets/mmmo/textures/gui/sprites/)。絵と九分割の指定は tools/gen_ui.py が作る。 */
public final class UiSprites {

    public static final ResourceLocation PANEL = Mmmo.id("panel");
    public static final ResourceLocation INSET = Mmmo.id("inset");
    public static final ResourceLocation BUTTON = Mmmo.id("button");
    public static final ResourceLocation BUTTON_HOVER = Mmmo.id("button_hover");
    public static final ResourceLocation BUTTON_DISABLED = Mmmo.id("button_disabled");
    public static final ResourceLocation GAUGE_FRAME = Mmmo.id("gauge_frame");
    public static final ResourceLocation GAUGE_FILL = Mmmo.id("gauge_fill");
    /** 見出しの帯・頁の切替・会話の窓・名札・顔の枠・選択肢の行(依頼者の指示 2026-11-17「見た目の質感」。tools/gen_ui.py)。 */
    public static final ResourceLocation TITLE_BAR = Mmmo.id("title_bar"), TAB = Mmmo.id("tab"), TAB_SELECTED = Mmmo.id("tab_selected"),
            DIALOG = Mmmo.id("dialog"), NAMEPLATE = Mmmo.id("nameplate"), PORTRAIT = Mmmo.id("portrait"), CHOICE = Mmmo.id("choice"), CHOICE_HOVER = Mmmo.id("choice_hover");

    private UiSprites() {}

    /** メニュー(冒険の記録)の素材(2026-11-24。外枠は石と鉄、読む面は羊皮紙、押せる物は鉄の板。tools/gen_ui.py)。 */
    public static final ResourceLocation MENU_FRAME = Mmmo.id("menu_frame"), MENU_TITLE = Mmmo.id("menu_title"),
            MENU_TAB = Mmmo.id("menu_tab"), MENU_TAB_HOVER = Mmmo.id("menu_tab_hover"), MENU_TAB_SELECTED = Mmmo.id("menu_tab_selected"),
            MENU_BUTTON = Mmmo.id("menu_button"), MENU_BUTTON_HOVER = Mmmo.id("menu_button_hover"), MENU_BUTTON_DISABLED = Mmmo.id("menu_button_disabled");

    /** スキルの印(textures/gui/skill/&lt;スキル&gt;.png、16×16。tools/gen_items.py)。 */
    public static ResourceLocation skillIcon(String skill) {
        return Mmmo.id("textures/gui/skill/" + skill + ".png");
    }
}
