package com.mmmo.client.ui;

import com.mmmo.Mmmo;
import net.minecraft.resources.ResourceLocation;

/**
 * 専用UIの素材の名前(assets/mmmo/textures/gui/sprites/)。紙(依頼者の選び 2026-12-24「は 切り貼りの色紙」)は tools/gen_paper_ui.py、ゲージは tools/gen_ui.py が作る。
 */
public final class UiSprites {

    /** 大きな紙・会話の紙・読み物の墨の紙・項目の紙。 */
    public static final ResourceLocation PANEL = Mmmo.id("panel"), DIALOG = Mmmo.id("dialog"), READ_GROUND = Mmmo.id("read_ground"), INSET = Mmmo.id("inset");
    /** 見出しの紙(朱)と名札(山吹)。 */
    public static final ResourceLocation TITLE_BAR = Mmmo.id("title_bar"), NAMEPLATE = Mmmo.id("nameplate");
    public static final ResourceLocation BUTTON = Mmmo.id("button"), BUTTON_HOVER = Mmmo.id("button_hover"), BUTTON_DISABLED = Mmmo.id("button_disabled");
    public static final ResourceLocation TAB = Mmmo.id("tab"), TAB_SELECTED = Mmmo.id("tab_selected");
    /** 選択肢(一番上は朱、ほかは青緑、乗せると山吹)。 */
    public static final ResourceLocation CHOICE = Mmmo.id("choice"), CHOICE_FIRST = Mmmo.id("choice_first"), CHOICE_HOVER = Mmmo.id("choice_hover");
    /** 小さな札(店の品・スキルの枠・HUD): 生成り・山吹・青緑・色あせ、選んだ印の朱の縁、墨の帯。 */
    public static final ResourceLocation CARD = Mmmo.id("card"), CARD_MUSTARD = Mmmo.id("card_mustard"), CARD_TEAL = Mmmo.id("card_teal"), CARD_FADED = Mmmo.id("card_faded"),
            CARD_RING = Mmmo.id("card_ring"), STRIP = Mmmo.id("strip");
    public static final ResourceLocation GAUGE_FILL = Mmmo.id("gauge_fill");

    private UiSprites() {}

    /** スキルの印(textures/gui/skill/&lt;スキル&gt;.png、tools/gen_human_skills.py)。 */
    public static ResourceLocation skillIcon(String skill) {
        return Mmmo.id("textures/gui/skill/" + skill + ".png");
    }
}
