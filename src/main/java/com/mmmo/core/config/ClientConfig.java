package com.mmmo.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** クライアントの設定(config/mmmo-client.toml)。描画のクラスに触れないので、サーバーで読み込まれても安全。 */
public final class ClientConfig {

    public static final ModConfigSpec SPEC;
    /** カメラシェイクの強さ(0 = 無効、1 = 標準)。酔いやすい人向けに弱められる。 */
    public static final ModConfigSpec.DoubleValue CAMERA_SHAKE;
    /** 専用HUDを使うか。false にするとバニラと各MODのHUDへ戻る。 */
    public static final ModConfigSpec.BooleanValue CUSTOM_HUD;
    /** 打撃の演出をドット調にする(依頼者の指示 2026-11-24 の試し。false で前の演出)。 */
    public static final ModConfigSpec.BooleanValue PIXEL_HIT_FX;

    /** 適用済みの操作の初期配置の版(client/input/ControlLayout)。0 に戻すと、次の起動でもう一度初期配置にする。 */
    public static final ModConfigSpec.IntValue CONTROLS_VERSION;

    /** ダメージ数値を出すか。 */
    public static final ModConfigSpec.BooleanValue DAMAGE_NUMBERS;

    /** ミニマップを出すか(キーと全体地図の頁のボタンでも切り替わる)。 */
    public static final ModConfigSpec.BooleanValue MINIMAP;

    /** 全体地図を斜めから見た立体の絵にするか(false で真上から見た平らな絵。軽い。2026-12-14)。 */
    public static final ModConfigSpec.BooleanValue MAP_3D;

    /** 武器を持つ間だけ自動で三人称(後ろから)にするか(依頼者の指示 2026-11-15。キーと設定の画面で切り替え)。 */
    public static final ModConfigSpec.BooleanValue AUTO_THIRD_PERSON;

    /** スキルの閃光(爆発の芯の光)を出すか(理論 v2 §11。点滅が苦手な人向け。2026-11-23)。 */
    public static final ModConfigSpec.BooleanValue SKILL_FLASH;

    /** スキルの演出の脇役(煙・火の粉・破片)の量(0〜1。主役の芯・衝撃の輪は減らない。2026-11-23)。 */
    public static final ModConfigSpec.DoubleValue FX_AMOUNT;

    /** メニューの文字の倍率(1.0・1.25・1.5。画面が狭い時と、実の画素で整数倍にならない時は近い値に縮む。2026-11-25)。 */
    public static final ModConfigSpec.DoubleValue MENU_TEXT_SCALE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        CAMERA_SHAKE = b.comment("カメラシェイクの強さ(0 = 無効、1 = 標準)").defineInRange("cameraShake", 1.0, 0.0, 1.0);
        CUSTOM_HUD = b.comment("専用HUDを使う(false でバニラと各MODのHUDへ戻す)").define("customHud", true);
        PIXEL_HIT_FX = b.comment("打撃の演出をドット調にする(試し。false で前の演出)").define("pixelHitFx", true);
        CONTROLS_VERSION = b.comment("適用済みの操作の初期配置の版(0 に戻すと、次の起動でもう一度初期配置にする)").defineInRange("controlsVersion", 0, 0, 1000);
        DAMAGE_NUMBERS = b.comment("ダメージ数値を出す").define("damageNumbers", true);
        MINIMAP = b.comment("ミニマップを出す").define("minimap", true);
        MAP_3D = b.comment("全体地図を立体にする(false で平面。軽い)").define("map3d", false);
        AUTO_THIRD_PERSON = b.comment("武器を持つ間だけ自動で三人称にする").define("autoThirdPerson", true);
        SKILL_FLASH = b.comment("スキルの閃光(爆発の芯の光)を出す").define("skillFlash", true);
        FX_AMOUNT = b.comment("スキルの演出の脇役(煙・火の粉・破片)の量(0〜1)").defineInRange("fxAmount", 1.0, 0.0, 1.0);
        MENU_TEXT_SCALE = b.comment("メニューの文字の倍率(1.0・1.25・1.5)").defineInRange("menuTextScale", 1.0, 1.0, 1.5);
        SPEC = b.build();
    }

    private ClientConfig() {}
}
