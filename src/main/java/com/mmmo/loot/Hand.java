package com.mmmo.loot;

/** ポーカーの役(弱い順)。武器と防具 4 部位のカード 5 枚で決め、一番強い 1 つだけが効く。 */
public enum Hand {
    NONE, ONE_PAIR, TWO_PAIR, THREE, STRAIGHT, FLUSH, FULL_HOUSE, FOUR, STRAIGHT_FLUSH, ROYAL;

    /** スートの効果(フラッシュの固有効果)が出る役か。 */
    public boolean flush() {
        return this == FLUSH || straightFlush();
    }

    /** ストレートフラッシュの効果が出る役か(ロイヤルは「上に加え」)。 */
    public boolean straightFlush() {
        return this == STRAIGHT_FLUSH || this == ROYAL;
    }

    public String nameKey() {
        return "hand.mmmo." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
