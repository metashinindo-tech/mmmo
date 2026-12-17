package com.mmmo.desaria;

import java.util.EnumMap;
import java.util.Map;

/**
 * ハイエンド(依頼者の決定 2026-11-14。資料「<エンブリオ>設定まとめ」の TYPE 表: 第 4 形態から型ごとに 2 つへ分かれる。必ず選ぶ)。
 * 道は DesariaData.Arms.variant の "/" の後ろ(Desarias.branch)。選ぶのは Desarias.chooseBranch(形態 4 から 1 回だけ)。
 * <ul>
 *   <li>武具・鎧装(アームズ): ウェポン = 威力特化、カリキュレーター = 補助特化。顕現している間だけ下の補正が足される(Desarias.compute)。</li>
 *   <li>領域(テリトリー): ワールド = 今の陣の広さと強さが上がる、ルール = 陣を張らず効果を自分の体に纏う(動いても付いてくる・仲間には効かない・圧縮なし)。Domain。</li>
 *   <li>召喚(ガードナー): レギオン / ガーディアン(SummonKind.Branch)。</li>
 *   <li>変身: 分けない(強化のみ)。</li>
 * </ul>
 * 数値は私の判断の初期値。
 */
public final class HighEnd {

    public static final String WEAPON = "weapon", CALCULATOR = "calculator", WORLD = "world", RULE = "rule";

    /** 型と道ごとの補正(割合)。 */
    static final Map<Form, Map<String, Map<DesariaStat, Double>>> BONUS = new EnumMap<>(Form.class);

    static {
        BONUS.put(Form.ARMS, Map.of(
                WEAPON, Map.of(DesariaStat.ATTACK, 0.25, DesariaStat.SPELL, 0.25, DesariaStat.ULTIMATE, 0.30),
                CALCULATOR, Map.of(DesariaStat.CRIT_CHANCE, 0.10, DesariaStat.COOLDOWN, 0.15, DesariaStat.MANA_REGEN, 0.30, DesariaStat.GAUGE, 0.20)));
        BONUS.put(Form.ARMOR, Map.of(
                WEAPON, Map.of(DesariaStat.HP, 0.20, DesariaStat.REDUCTION, 0.12, DesariaStat.ULTIMATE, 0.30),
                CALCULATOR, Map.of(DesariaStat.EVASION, 0.10, DesariaStat.COOLDOWN, 0.15, DesariaStat.MANA_REGEN, 0.30, DesariaStat.GUARD_COST, 0.25)));
    }

    /** 領域のワールド: 陣の半径と強さの倍率。ルール: 体に纏う範囲(敵に効く決まりの届く半径)と強さの倍率(圧縮なし)。 */
    public static final double WORLD_RADIUS = 1.25, WORLD_SCALE = 1.3, RULE_RADIUS = 3.0, RULE_SCALE = 1.3;

    private HighEnd() {}

    /** 武具・鎧装の道の補正を足す。 */
    static void add(double[] s, DesariaData data) {
        Map<String, Map<DesariaStat, Double>> byBranch = BONUS.get(Form.effective(data.form()));
        if (byBranch == null) return;
        byBranch.getOrDefault(Desarias.branch(data), Map.of()).forEach((stat, v) -> s[stat.ordinal()] += v);
    }

    /** 道の補正(画面とテスト用)。 */
    public static Map<DesariaStat, Double> bonus(Form form, String branch) {
        return BONUS.getOrDefault(form, Map.of()).getOrDefault(branch, Map.of());
    }
}
