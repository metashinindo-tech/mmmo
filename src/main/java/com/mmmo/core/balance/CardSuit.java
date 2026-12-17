package com.mmmo.core.balance;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** カードのスート(P2c)。その系統の効果の行が出やすい。ジョーカーは系統なしで、役に入らない。 */
public enum CardSuit implements StringRepresentable {
    SPADE("spade"),
    CLUB("club"),
    HEART("heart"),
    DIAMOND("diamond"),
    JOKER("joker");

    public static final Codec<CardSuit> CODEC = StringRepresentable.fromEnum(CardSuit::values);

    private final String id;

    CardSuit(String id) {
        this.id = id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
