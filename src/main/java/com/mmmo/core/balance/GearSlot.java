package com.mmmo.core.balance;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** 装備の枠の種類。指輪は 2 つ着けられる(count)。数値は基準表(Baseline)が枠ごとに持つ。 */
public enum GearSlot implements StringRepresentable {
    WEAPON("weapon", 1),
    HEAD("head", 1),
    CHEST("chest", 1),
    LEGS("legs", 1),
    FEET("feet", 1),
    RING("ring", 2),
    NECKLACE("necklace", 1),
    BRACELET("bracelet", 1);

    public static final Codec<GearSlot> CODEC = StringRepresentable.fromEnum(GearSlot::values);

    private final String id;
    private final int count;

    GearSlot(String id, int count) {
        this.id = id;
        this.count = count;
    }

    /** 同時に着けられる数。 */
    public int count() {
        return count;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
