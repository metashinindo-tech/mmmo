package com.mmmo.mob;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 怯みの耐性(強靱)の段階(KNOWHOW §9.2)。poise = 怯むまでに受けられる「崩しの量」(HitGrades.poiseDamage の合計)。
 * 王と不屈は通常の怯みをしない(崩れとダウンだけ)。
 */
public enum PoiseTier implements StringRepresentable {
    SOLDIER("soldier", 3F, true),
    HEAVY("heavy", 8F, true),
    BOSS("boss", 24F, true),
    KING("king", 48F, false),
    UNYIELDING("unyielding", Float.MAX_VALUE, false);

    public static final Codec<PoiseTier> CODEC = StringRepresentable.fromEnum(PoiseTier::values);

    private final String id;
    public final float poise;
    public final boolean flinches;

    PoiseTier(String id, float poise, boolean flinches) {
        this.id = id;
        this.poise = poise;
        this.flinches = flinches;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
