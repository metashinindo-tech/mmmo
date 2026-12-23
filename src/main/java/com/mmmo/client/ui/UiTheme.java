package com.mmmo.client.ui;

/** 専用UIの色。素材(tools/gen_ui.py)と同じ系統にする。色を足す時は、同じ系統の明暗で作る。 */
public final class UiTheme {

    /**
     * 画面の文字(羊皮紙の地の上。依頼者の決定 2026-11-17: 窓の地を暗い青から羊皮紙へ): 本文(墨)・見出し(臙脂)・弱い文字・無効。
     * HUD(景色の上)は HUD_* の明るい色を使う。
     */
    public static final int TEXT = 0xFF3A2816, TITLE = 0xFF8A2E14, TEXT_DIM = 0xFF7A6448, TEXT_DISABLED = 0xFFA8977A;
    /** HUD の文字(景色の上): 本文・見出し(金)・弱い文字・無効。前の画面の色と同じ。 */
    public static final int HUD_TEXT = 0xFFE8E2D0, HUD_TITLE = 0xFFF0D88C, HUD_TEXT_DIM = 0xFF9A9AA8, HUD_TEXT_DISABLED = 0xFF5C6070;
    /** ボタン・頁の切替・選択肢(革の地)の文字、見出しの帯の文字(金)。 */
    public static final int BUTTON_TEXT = 0xFFF2E6CC, BUTTON_TEXT_DISABLED = 0xFF4E4436, TAB_TEXT = 0xFFD2BE9A, RIBBON = 0xFFF0D88C;
    /** ゲージの色(0xRRGGBB): 体力・マナ。 */
    public static final int HP = 0xD64040, MANA = 0x4884E8;
    /** 経験値・必殺ゲージ・ボスの体力(青い帯・赤い帯)・依頼の目的地の色(0xRRGGBB)。 */
    public static final int EXP = 0x78C850, ULT = 0xF0C040, BOSS = 0x58A8E0, BOSS_RAGE = 0xE04838, GOAL = 0xF0C040;
    /** 達成した目標の文字・依頼の報告の文字(ARGB)。 */
    public static final int TEXT_DONE = 0xFF2E7A1E, TEXT_REPORT = 0xFFB0600C;
    public static final int HUD_TEXT_DONE = 0xFF8FD47A, HUD_TEXT_REPORT = 0xFFF0C040;
    /** クールタイムの影・使えない枠の影(ARGB)。 */
    public static final int SHADE = 0xA0000000, SHADE_LIGHT = 0x70000000;
    /** 画面を開いた時に、後ろの世界へ掛ける暗幕(ARGB)。 */
    public static final int DIM = 0x90101018, DIM_TOP = 0x60101018;
    /** 名札の文字(金の板の上)。 */
    public static final int NAME_ON_PLATE = 0xFF2A1A0C;

    /**
     * メニュー(冒険の記録)の色(2026-11-24。理論書 P7: 羊皮紙の上の文字は対比 4.5:1 以上。測った値: 本文 9.3、見出し 5.6、弱い文字 5.5)。
     * 木・鉄の上の文字(2026-11-24 に外枠を石から木へ): 明るい文字 5.6 以上、キーの印 5 以上。選んだ頁の宝石。
     */
    public static final int MENU_DIM = 0xFF5E4A32, MENU_ON_STONE = 0xFFF2E6CC, MENU_KEY_ON_STONE = 0xFFE6D6B0, MENU_GEM = 0xFFC8283A, MENU_GEM_LIGHT = 0xFFFF8C8C,
            MENU_RULE = 0x80A07A4C;

    /**
     * 読み物の画面(目録・地域の記録・冒険者の心得)の色(依頼者の指示 2026-12-23「明るい背景に暗い文字で見づらい」→ 暗い地に明るい文字)。
     * 地・枠の中の地・枠の線・区切りの線、本文・見出し・箇条の名前・数・点と弱い文字。
     */
    public static final int READ_GROUND = 0xFF1E1712, READ_INSET = 0xFF120D0A, READ_EDGE = 0xFF6A5030, READ_RULE = 0x80B08A50,
            READ_TEXT = 0xFFF2EAD8, READ_HEAD = 0xFFFFD070, READ_NAME = 0xFF9CCBFF, READ_NUM = 0xFFFFB45C, READ_DIM = 0xFFB4A48A;

    private UiTheme() {}
}
