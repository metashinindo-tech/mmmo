package com.mmmo.desaria;

import javax.annotation.Nullable;

/**
 * 願い(デザリアが何を伸ばすかの方向。指示書の 8 種)。伸びる量と、行動の集計からの傾向の重みは data/mmmo/rpg/desaria/wishes/。
 * 並びと色は画面でも使うので、コードに持つ(クライアントはデータパックを読まない)。
 */
public enum Wish {
    STRIKE("strike", 0xE05A3A),
    TENACITY("tenacity", 0xC8A050),
    GUARD("guard", 0x5A8AE0),
    FREEDOM("freedom", 0x5AD0A0),
    BOND("bond", 0xE07AB0),
    INQUIRY("inquiry", 0x9A6AE0),
    WEALTH("wealth", 0xE0C040),
    DOMINION("dominion", 0x7A4AB0);

    private final String id;
    private final int color;

    Wish(String id, int color) {
        this.id = id;
        this.color = color;
    }

    public String id() {
        return id;
    }

    public int color() {
        return color;
    }

    public String nameKey() {
        return "desaria.mmmo.wish." + id;
    }

    public String descKey() {
        return nameKey() + ".desc";
    }

    /** 種で選べる願いか。権能の無い願い(探究。依頼者の指示 2026-11-20)は選べない。前に選んだ人はそのまま。 */
    public boolean choosable() {
        return this != INQUIRY;
    }

    @Nullable
    public static Wish of(String id) {
        for (Wish w : values()) if (w.id.equals(id)) return w;
        return null;
    }
}
