package com.mmmo.core.balance;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** 装備のレア度(6 段)。性能の倍率は基準表(Baseline)が持つ。ミシックはふつうの落とし物の抽選には出ない(重み 0。ボスと神秘の宝箱だけ。loot/Mythic)。 */
public enum GearRarity implements StringRepresentable {
    NORMAL("normal"),
    UNCOMMON("uncommon"),
    RARE("rare"),
    EPIC("epic"),
    LEGEND("legend"),
    MYTHIC("mythic");

    public static final Codec<GearRarity> CODEC = StringRepresentable.fromEnum(GearRarity::values);

    private final String id;

    GearRarity(String id) {
        this.id = id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
