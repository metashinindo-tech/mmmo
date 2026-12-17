package com.mmmo.playerclass;

import com.mmmo.core.balance.BaselineData;

/** 振り分けるステータス(5 種。INSTRUCTION「ステータス」)。並びは保存と通信の番号なので、足す時は後ろへ。 */
public enum Stat {
    /** 筋力: 物理の攻撃力。 */
    STRENGTH("str"),
    /** 知力: 呪文の強さ、最大マナ。 */
    INTELLECT("int"),
    /** 技量: クリティカル率。 */
    DEXTERITY("dex"),
    /** 防御: 受ける傷の軽減。 */
    DEFENSE("def"),
    /** 敏捷: 回避率。 */
    AGILITY("agi");

    private final String id;

    Stat(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    /** 表示名のキー(stat.mmmo.&lt;名前&gt;)。 */
    public String nameKey() {
        return "stat.mmmo." + id;
    }

    /** 1点(満額)の主の効果の量。 */
    public double rate(BaselineData.Stats s) {
        return switch (this) {
            case STRENGTH -> s.strAttack();
            case INTELLECT -> s.intSpell();
            case DEXTERITY -> s.dexCrit();
            case DEFENSE -> s.defReduce();
            case AGILITY -> s.agiEvade();
        };
    }

    /** 番号から(範囲の外は null)。 */
    public static Stat byIndex(int index) {
        Stat[] all = values();
        return index >= 0 && index < all.length ? all[index] : null;
    }
}
