package com.mmmo.core.balance;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * カードの効果の行の種類(P2c)。suit = その行が出やすいスート(依頼者の決定 2026-11-12)。
 * 値は全部「割合」(攻撃力 +2% など。基準表 cards.values が A の時の値)。
 */
public enum CardStat implements StringRepresentable {
    ATTACK("attack", CardSuit.SPADE),
    SPELL("spell", CardSuit.SPADE),
    CRIT_CHANCE("crit_chance", CardSuit.SPADE),
    CRIT_DAMAGE("crit_damage", CardSuit.SPADE),
    HP("hp", CardSuit.CLUB),
    REDUCTION("reduction", CardSuit.CLUB),
    HEAL("heal", CardSuit.HEART),
    MANA("mana", CardSuit.HEART),
    MANA_REGEN("mana_regen", CardSuit.HEART),
    COOLDOWN("cooldown", CardSuit.DIAMOND),
    EVASION("evasion", CardSuit.DIAMOND),
    SPEED("speed", CardSuit.DIAMOND);

    public static final Codec<CardStat> CODEC = StringRepresentable.fromEnum(CardStat::values);

    private final String id;
    private final CardSuit suit;

    CardStat(String id, CardSuit suit) {
        this.id = id;
        this.suit = suit;
    }

    public CardSuit suit() {
        return suit;
    }

    public String nameKey() {
        return "card.mmmo.stat." + id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
