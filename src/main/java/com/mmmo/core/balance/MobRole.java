package com.mmmo.core.balance;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** 敵の役割。数値は基準表(Baseline)が役割ごとに持つ。 */
public enum MobRole implements StringRepresentable {
    /** 雑魚。 */
    MINION("minion"),
    /** 精鋭。 */
    ELITE("elite"),
    /** ボス。 */
    BOSS("boss");

    public static final Codec<MobRole> CODEC = StringRepresentable.fromEnum(MobRole::values);

    private final String id;

    MobRole(String id) {
        this.id = id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
