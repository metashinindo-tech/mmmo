package com.mmmo.ui;

import com.mmmo.core.balance.GearRarity;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 鑑定の演出の時間割と「昇格」の段(純関数。秒。描画は client/fx/IdentifyReveal。依頼者の指示 2026-11-24: 手本の動画の
 * 「飛んできて回る → 光の筋 → ひび → 破裂 → 名前」。レア以上・割れるのは装備の絵そのもの・昇格あり・クリックで飛ばせる)。
 * <p>
 * 段: FLY(飛んでくる)→ CHARGE(光の筋が伸び、色が段を上がる)→ CRACK(ひびが 3 回入る)→ BURST(破裂。ここで本当の絵)→ HOLD(名前)→ FADE。
 * 昇格: 光の筋は無色で始まり、見せる段の色を下から順に上がって本当の段で止まる(下がることも、本当より上へ行くこともない)。
 * どの段から始まるかは抽選(私の判断の初期値: STARTS)。
 */
public final class RevealTimeline {

    public static final float FLY = 0.5F, CRACK = 0.6F, BURST = 0.35F, HOLD = 2.6F, FADE = 0.4F;
    /** 光の筋が伸びる長さ(強さ 1〜3 = レア・エピック・レジェンド以上)。強いほど長く溜める。 */
    public static final float[] CHARGE = {0F, 1.0F, 1.4F, 1.9F};
    /** 無色の光から最初の色へ変わるまで(CHARGE の始めから)。 */
    public static final float FIRST_COLOR = 0.25F;
    /** ひびの数(CRACK の間に等分で入る)。 */
    public static final int CRACKS = 3;
    /** 飛ばした後、名前を見せる長さ(HOLD より短い)。 */
    public static final float SKIPPED_HOLD = 1.6F;

    private RevealTimeline() {}

    public static float charge(int grade) {
        return CHARGE[Math.max(0, Math.min(3, grade))];
    }

    /** 破裂する時刻(本当の絵が出る)。 */
    public static float burstAt(int grade) {
        return FLY + charge(grade) + CRACK;
    }

    /** 終わる時刻。 */
    public static float end(int grade) {
        return burstAt(grade) + HOLD + FADE;
    }

    /** 飛ばした時、経過をここへ進める(破裂の直前)。破裂の後なら終わりへ(閉じる)。 */
    public static float skip(int grade, float t) {
        float burst = burstAt(grade);
        if (t < burst) return burst - 0.01F;
        return Math.max(t, end(grade) - FADE);
    }

    /** 入ったひびの数(0〜CRACKS)。 */
    public static int cracks(int grade, float t) {
        float s = FLY + charge(grade);
        if (t < s) return 0;
        if (t >= burstAt(grade)) return CRACKS;
        return Math.min(CRACKS, 1 + (int) ((t - s) / (CRACK / CRACKS)));
    }

    /**
     * 見せる段の並び(下から順。最後は本当の段)。rnd で、どの段から始まるか決める。
     * レア = 常にレアから。エピック = 半分はレアから。レジェンド = レア 35%・エピック 35%・レジェンド 30%。ミシック = レア 30%・エピック 40%・レジェンド 30%。
     */
    public static List<GearRarity> steps(GearRarity truth, Random rnd) {
        int top = truth.ordinal(), from;
        double r = rnd.nextDouble();
        switch (truth) {
            case EPIC -> from = r < 0.5 ? GearRarity.RARE.ordinal() : top;
            case LEGEND -> from = r < 0.35 ? GearRarity.RARE.ordinal() : r < 0.7 ? GearRarity.EPIC.ordinal() : top;
            case MYTHIC -> from = r < 0.3 ? GearRarity.RARE.ordinal() : r < 0.7 ? GearRarity.EPIC.ordinal() : GearRarity.LEGEND.ordinal();
            default -> from = top;
        }
        List<GearRarity> out = new ArrayList<>();
        for (int i = Math.min(from, top); i <= top; i++) out.add(GearRarity.values()[i]);
        return out;
    }

    /** 経過 t で見せている段の番号(steps の中。-1 = まだ無色)。段は CHARGE の中で等分に上がり、最後の段は CHARGE の終わりより前に出る。 */
    public static int step(int grade, int count, float t) {
        float s = FLY + FIRST_COLOR;
        if (t < s || count <= 0) return -1;
        float span = (FLY + charge(grade) - s) / count;
        return Math.min(count - 1, (int) ((t - s) / span));
    }

    /** 段が変わった瞬間からの経過(秒。光る・鳴らす用)。無色の間は -1。 */
    public static float sinceStep(int grade, int count, float t) {
        int k = step(grade, count, t);
        if (k < 0) return -1F;
        float s = FLY + FIRST_COLOR, span = (FLY + charge(grade) - s) / count;
        return t - (s + span * k);
    }
}
