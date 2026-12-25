package com.mmmo.client.ui;

/** 専用UIの色。素材(tools/gen_ui.py)と同じ系統にする。色を足す時は、同じ系統の明暗で作る。 */
public final class UiTheme {

    /**
     * 画面の文字(生成りの紙の上。依頼者の選び 2026-12-24「切り貼りの色紙」): 本文(墨)・見出し(朱)・弱い文字・無効。
     * HUD(景色の上)は HUD_* の明るい色を使う。
     */
    public static final int TEXT = 0xFF2A2030, TITLE = 0xFFA92C22, TEXT_DIM = 0xFF6B4F40, TEXT_DISABLED = 0xFF97866A;
    /** HUD の文字(景色の上): 本文・見出し(金)・弱い文字・無効。前の画面の色と同じ。 */
    public static final int HUD_TEXT = 0xFFE8E2D0, HUD_TITLE = 0xFFF0D88C, HUD_TEXT_DIM = 0xFF9A9AA8, HUD_TEXT_DISABLED = 0xFF5C6070;
    /** 濃い色の紙(朱・青緑・墨)の上の字、使えないボタンの字。 */
    public static final int ON_DARK = 0xFFFBF0D2, BUTTON_TEXT_DISABLED = 0xFF7E7156;
    /** ゲージの色(0xRRGGBB): 体力・マナ。 */
    public static final int HP = 0xD64040, MANA = 0x4884E8;
    /** 経験値・必殺ゲージ・ボスの体力(青い帯・赤い帯)・依頼の目的地の色(0xRRGGBB)。 */
    public static final int EXP = 0x78C850, ULT = 0xF0C040, BOSS = 0x58A8E0, BOSS_RAGE = 0xE04838, GOAL = 0xF0C040;
    /** 達成した目標の文字・依頼の報告の文字(ARGB)。 */
    public static final int TEXT_DONE = 0xFF2E7A1E, TEXT_REPORT = 0xFFB0600C;
    public static final int HUD_TEXT_DONE = 0xFF8FD47A, HUD_TEXT_REPORT = 0xFFF0C040;
    /** クールタイムの影・使えない枠の影(ARGB)。 */
    public static final int SHADE = 0xA0000000;
    /** 乗せた行・選んだ行の色(紙の上)。 */
    public static final int HOVER = 0x38D9A441, PICK = 0x80D9A441;
    /** 画面を開いた時に、後ろの世界へ掛ける暗幕(ARGB)。 */
    public static final int DIM = 0x90101018, DIM_TOP = 0x60101018;
    /** 小さい見出しの下の線(紙の上)。 */
    public static final int RULE = 0x557A5A3A;

    /**
     * 読み物の画面(目録・地域の記録・冒険者の心得)の色(依頼者の指示 2026-12-23「明るい背景に暗い文字で見づらい」→ 暗い地に明るい文字)。
     * 地は墨の紙(UiSprites.READ_GROUND)。枠の中の地・枠の線・区切りの線、本文・見出し・箇条の名前・数・点と弱い文字。
     */
    public static final int READ_INSET = 0xFF1C1522, READ_EDGE = 0xFF6A5A62, READ_RULE = 0x80B08A50,
            READ_TEXT = 0xFFF2EAD8, READ_HEAD = 0xFFFFD070, READ_NAME = 0xFF9CCBFF, READ_NUM = 0xFFFFB45C, READ_DIM = 0xFFB4A48A;

    private UiTheme() {}
}
