package com.mmmo.mount;

import java.util.List;

/**
 * 馬の育ちと動きの決まり(純関数。サーバーでもクライアントでも使う)。数値は私の判断の初期値。
 * 依頼者の決定(2026-11-15): 乗った距離と世話でレベルが上がり、能力(速度・加速・ジャンプ力・スタミナ)はレベルで上がる。★(1〜3)で最大レベルが 10・20・30。
 * Lv11 で崖登り、Lv21 で滑空。笛の合成(片方が Lv7 以上)で★が上がる。餌は現実の時間で食べる。乗っている間の攻撃ボタンはダッシュ(押している間)。
 */
public final class MountRules {

    /** 毛色(基本の 9 種。tools/gen_mount.py の COATS と同じ。絵は tools/gen_mount_horse.py)。 */
    public static final List<String> COATS = List.of("white", "gray", "black", "chestnut", "bay", "roan", "buckskin", "paint", "palomino");
    /**
     * 珍しい毛色(tools/gen_mount.py の SPECIAL と同じ並び)。カジノの景品交換所でだけ手に入る(1 色 3500 枚。casino/Casino。依頼者の決定 2026-11-21:
     * 前は合成の子が 1 割でこの中から出たが、無くした)。合成の子の毛色は親のどちらか(親が珍しい毛色なら受け継ぐことはある)。
     */
    public static final List<String> SPECIAL_COATS = List.of(
            "gray_tobiano", "chestnut_socks", "dark_bay", "mist", "blanket_spots", "golden", "leopard", "galaxy", "opal", "abyss", "slate", "angel",
            "chestnut_overo", "antique", "tricolor", "snow", "star_dapple", "avalanche", "bandit", "speckled_brown", "blue_roan", "piebald",
            "dark_cocoa", "dark_zorse", "carnelian", "sand", "dun_paint", "cream", "calico", "dahlia", "ash", "chocolate", "domino", "dust", "hunter",
            "red_mane", "striped_chestnut", "striped_tan", "charcoal", "brown_paint", "soot_bay", "pale_moon", "iron", "bay_gray", "honey", "sun_dun",
            "ivory", "storm", "gold_mane", "flame_paint", "night_paint", "smoke", "copper", "cream_dun", "stardust_black", "rust_paint", "deep_bay",
            "moon_shadow", "red_chestnut", "maple", "blush_paint", "masque", "striped_legs", "cinnamon", "walnut", "gold_palomino", "ink", "pearl",
            "black_legs", "haze_paint", "bright_chestnut", "chestnut_flecks", "ghost_dapple", "red_bay", "starry_night", "yellow_bay",
            "blossom_paint", "ripple", "whirl", "snow_flecks", "auburn", "ink_flow", "lilac", "brindle", "thunder_roan", "spotted_chestnut",
            "zebra_paint", "blaze_chestnut", "sorrel", "nightmare", "dusk_gray", "fawn", "doe", "umber", "tan_paint", "frost", "flaxen", "rose_bay",
            "bronze", "midnight_bay", "ember_bay", "earth");

    /** 知っている毛色か。 */
    public static boolean knownCoat(String c) {
        return COATS.contains(c) || SPECIAL_COATS.contains(c);
    }

    /** ★の上限と、★ごとの最大レベル(★ × LEVELS_PER_STAR)。 */
    public static final int MAX_STAR = 3, LEVELS_PER_STAR = 10, MAX_LEVEL = MAX_STAR * LEVELS_PER_STAR;
    /** レベル L に要る累計の点 = NEED_SQ × (L−1)² + NEED_LIN × (L−1)(Lv10 = 333 点、Lv20 = 1273 点、Lv30 = 2813 点)。 */
    private static final int NEED_SQ = 3, NEED_LIN = 10;
    /** 合成できるレベル(片方の親がこれ以上)。崖登りと滑空は消した(依頼者の指示 2026-12-08)。 */
    public static final int FUSE_LEVEL = 7;
    /** 育ちの点: 乗った距離 METERS_PER_POINT ブロックで 1 点、毛並みの世話(ブラシ)は 1 日 1 回 BRUSH_POINTS 点。
     *  依頼者の指示 2026-11-17「もう少し育ちにくく」: 入る点を約 0.7 倍(距離 25 → 36、ブラシ 15 → 10、餌 × FEED_SCALE)。要る点は変えない(今の馬のレベルは下がらない)。 */
    public static final double METERS_PER_POINT = 36;
    public static final int BRUSH_POINTS = 10;
    public static final double FEED_SCALE = 0.7;
    /** 餌: 枠の数、1 つで入る点 = FEED_BASE + 素材のレベル / FEED_LEVEL_DIV(Wynncraft の Lv1 で 12・Lv115 で 41 に合わせた)、食べ終わるまでの現実の時間(ミリ秒。馬のレベルで変わる)。 */
    public static final int FEED_SLOTS = 5, FEED_BASE = 12, FEED_LEVEL_DIV = 4;
    public static final long FEED_FAST = 60_000L, FEED_MID = 3_600_000L, FEED_SLOW = 21_600_000L;
    /** 鞍袋の枠の数。名前の長さの上限。 */
    public static final int BAG_SLOTS = 18, NAME_MAX = 16;

    /** 速度(バニラの馬の 0.225 から。Lv30 で 0.37)・跳ぶ力・加速(1 刻みに最高速の何割へ近づくか)・スタミナ(刻み)。 */
    public static final double SPEED_BASE = 0.225, SPEED_PER_LEVEL = 0.005, JUMP_BASE = 0.7, JUMP_PER_LEVEL = 0.012,
            ACCEL_BASE = 0.06, ACCEL_PER_LEVEL = 0.004;
    /** スタミナ(刻み): 普通に走っても減らない(依頼者の指示 2026-11-15)。ダッシュで DASH_DRAIN(前の版の走りの 1 の 1.5 倍)減り、ダッシュしていなければ REGEN 戻る。 */
    public static final int STAMINA_BASE = 240, STAMINA_PER_LEVEL = 18,   // 依頼者の指示 2026-11-17: 前の 6 割(400・30)
                             REGEN = 2;
    public static final double DASH_DRAIN = 1.5;
    /** 走り出しの速さの割合(加速の最初)、手を放した時に 1 刻みで落ちる割合。 */
    public static final double START_SPEED = 0.35, DECEL = 0.2;
    /** スタミナが尽きると、TIRED_RECOVER の割合まで戻るまで遅くなり(TIRED_SPEED 倍)、ダッシュできない。 */
    public static final double TIRED_SPEED = 0.6, TIRED_RECOVER = 0.3;
    /** ダッシュ(乗っている間、攻撃ボタンを押して前へ進んでいる間): DASH_SPEED 倍。 */
    public static final double DASH_SPEED = 1.8;
    /** そのまま上がれる段差(ブロック)。2 段まで止まらずに上がる(依頼者の指摘 2026-11-23「段差・坂で引っかかる」。前はバニラの 1 段)。 */
    public static final double STEP_HEIGHT = 2.0;
    /** サーバーが乗り手の動きを受け入れる、動かし直した位置とのずれ(横、ブロックの 2 乗。バニラは 0.0625。2026-11-27「段差に引っかかる」。MountMoveMixin)。 */
    public static final double MOVE_TOLERANCE_SQR = 4.0;

    private MountRules() {}

    public static int maxLevel(int star) {
        return clampStar(star) * LEVELS_PER_STAR;
    }

    /** レベル L に要る累計の点。 */
    public static int need(int level) {
        int k = Math.max(0, level - 1);
        return NEED_SQ * k * k + NEED_LIN * k;
    }

    public static int levelOf(int points, int star) {
        int max = maxLevel(star), lv = 1;
        while (lv < max && points >= need(lv + 1)) lv++;
        return lv;
    }

    public static int clampStar(int star) {
        return Math.max(1, Math.min(MAX_STAR, star));
    }

    public static double speed(int level) {
        return SPEED_BASE + SPEED_PER_LEVEL * (clamp(level) - 1);
    }

    public static double jump(int level) {
        return JUMP_BASE + JUMP_PER_LEVEL * (clamp(level) - 1);
    }

    public static double accel(int level) {
        return ACCEL_BASE + ACCEL_PER_LEVEL * (clamp(level) - 1);
    }

    public static int staminaMax(int level) {
        return STAMINA_BASE + STAMINA_PER_LEVEL * (clamp(level) - 1);
    }

    /** 跳ぶ動きの段(1〜5。レベル 1〜6 = 1、7〜12 = 2 … 25〜30 = 5)。 */
    public static int jumpStage(int level) {
        return Math.min(5, 1 + (clamp(level) - 1) * 5 / MAX_LEVEL);
    }

    /** 餌 1 つを食べ終わるまでの現実の時間(馬のレベル 1〜9・10〜19・20〜)。 */
    public static long feedMillis(int level) {
        return level < 10 ? FEED_FAST : level < 20 ? FEED_MID : FEED_SLOW;
    }

    /** 素材のレベルで入る点。 */
    public static int feedPoints(int materialLevel) {
        return (int) Math.round((FEED_BASE + Math.max(0, materialLevel) / FEED_LEVEL_DIV) * FEED_SCALE);
    }

    /** 食べられる素材か: 馬のレベルより高い素材は食べない。 */
    public static boolean canEat(int materialLevel, int level) {
        return materialLevel <= level;
    }

    /** 合成できるか: どちらかが FUSE_LEVEL 以上。 */
    public static boolean canFuse(int levelA, int levelB) {
        return Math.max(levelA, levelB) >= FUSE_LEVEL;
    }

    /** 合成した子の★(高い方の★ + 1。上限 MAX_STAR)。 */
    public static int fusedStar(int starA, int starB) {
        return Math.min(MAX_STAR, Math.max(clampStar(starA), clampStar(starB)) + 1);
    }

    /** ダッシュするか: 攻撃ボタンを押して前へ進んでいて、疲れておらず、スタミナが残っている。 */
    public static boolean dashes(boolean held, double forward, boolean tired, double stamina) {
        return held && forward > 0 && !tired && stamina > 0;
    }

    /** 加速: 前へ進もうとしていれば ramp を accel だけ 1 へ近づけ、放せば DECEL だけ下げる(0〜1)。 */
    public static double ramp(double ramp, int level, boolean forward) {
        return forward ? Math.min(1, ramp + accel(level)) : Math.max(0, ramp - DECEL);
    }

    /** 加速の割合から、最高速に掛ける倍率(走り出しは START_SPEED)。 */
    public static double rampFactor(double ramp) {
        return START_SPEED + (1 - START_SPEED) * ramp;
    }

    /** 1 刻みのスタミナの増減(普通に走っても減らない)。 */
    public static double staminaStep(double stamina, int max, boolean dashing) {
        double cost = dashing ? DASH_DRAIN : -REGEN;
        return Math.max(0, Math.min(max, stamina - cost));
    }

    private static int clamp(int level) {
        return Math.max(1, Math.min(MAX_LEVEL, level));
    }
}
