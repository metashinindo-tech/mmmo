package com.mmmo.desaria;

import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * デザリアの型(姿と使い方。依頼者の決定 2026-11-13: 本人が孵化の時に選び、後から変えられない。もう孵化していた人は 1回だけ選べる)。
 * 顕現(キー B)している間だけ、補正・性能・パッシブ・デザリアのスキルが効く。型ごとの顕現: 武具 = 武器を手に持つ、鎧装 = 鎧を纏う。
 * 「性能」(リソースで買う点)の中身は型ごと(powerStats: 伸ばす物 → 基準表の power_step に掛ける倍率)。
 * ready = 選べるか(まだ作っていない型は選べない。作る順: 鎧装 → 領域 → 召喚 → 騎乗・変身)。
 * 領域の性能の点は本人の能力値でなく領域の強さに使う(Domain.strength)ので powerStats は空。
 */
public enum Form {
    ARMS("arms", true, Map.of(DesariaStat.ATTACK, 1.0, DesariaStat.SPELL, 1.0)),
    ARMOR("armor", true, Map.of(DesariaStat.HP, 1.0, DesariaStat.REDUCTION, 0.3)),
    FIELD("field", true, Map.of()),
    MORPH("morph", true, Map.of());

    private final String id;
    private final boolean ready;
    private final Map<DesariaStat, Double> powerStats;

    Form(String id, boolean ready, Map<DesariaStat, Double> powerStats) {
        this.id = id;
        this.ready = ready;
        this.powerStats = powerStats;
    }

    public String id() {
        return id;
    }

    public boolean ready() {
        return ready;
    }

    public Map<DesariaStat, Double> powerStats() {
        return powerStats;
    }

    public String nameKey() {
        return "desaria.mmmo.form." + id;
    }

    public String descKey() {
        return nameKey() + ".desc";
    }

    /** 孵化の時に続けて選ぶ物(依頼者の決定 2026-11-14: 召喚 = 種類、領域 = 陣の中身、変身 = 獣。騎乗は廃止 2026-11-14)。DesariaData.Arms.variant の頭に入る。 */
    public java.util.List<String> subOptions() {
        return switch (this) {
            case FIELD -> java.util.Arrays.stream(Wish.values()).map(Wish::id).toList();
            case MORPH -> java.util.Arrays.stream(com.mmmo.desaria.morph.MorphKind.values()).map(com.mmmo.desaria.morph.MorphKind::id).toList();
            default -> java.util.List.of();
        };
    }

    /** 上級(形態 4)で選ぶ道 = ハイエンド(variant の "/" の後ろ。HighEnd)。 */
    public java.util.List<String> branchOptions() {
        return switch (this) {
            case ARMS, ARMOR -> java.util.List.of(HighEnd.WEAPON, HighEnd.CALCULATOR);
            case FIELD -> java.util.List.of(HighEnd.WORLD, HighEnd.RULE);
            default -> java.util.List.of();
        };
    }

    /** 続けて選ぶ物の名前と説明の鍵。 */
    public String subKey(String id) {
        return switch (this) {
            case FIELD -> "desaria.mmmo.domain." + id + ".name";
            case MORPH -> "desaria.mmmo.morph." + id;
            default -> id;
        };
    }

    public String subDescKey(String id) {
        return this == FIELD ? "desaria.mmmo.domain." + id : subKey(id) + ".desc";
    }

    public String branchKey(String id) {
        return switch (this) {
            case ARMS, ARMOR -> "desaria.mmmo.arms_branch." + id;
            case FIELD -> "desaria.mmmo.field_branch." + id;
            default -> "desaria.mmmo.branch." + id;
        };
    }

    @Nullable
    public static Form of(String id) {
        for (Form f : values()) if (f.id.equals(id)) return f;
        return null;
    }

    /** その記録の型(まだ選んでいない記録と、消した召喚型(2026-11-19)は武具)。 */
    public static Form effective(String id) {
        Form f = of(id);
        return f == null ? ARMS : f;
    }
}
