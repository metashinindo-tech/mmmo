package com.mmmo.craft;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** 生産の系統(鍛冶・錬金・料理・装飾)。熟練は系統ごと。名前は craft.mmmo.line.&lt;名前&gt;。 */
public enum CraftLine implements StringRepresentable {
    SMITH("smith"),
    ALCHEMY("alchemy"),
    COOKING("cooking"),
    JEWEL("jewel");

    public static final Codec<CraftLine> CODEC = StringRepresentable.fromEnum(CraftLine::values);

    private final String id;

    CraftLine(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String nameKey() {
        return "craft.mmmo.line." + id;
    }

    public static CraftLine byId(String id) {
        for (CraftLine l : values()) if (l.id.equals(id)) return l;
        return null;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
