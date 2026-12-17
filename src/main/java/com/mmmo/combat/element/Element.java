package com.mmmo.combat.element;

import com.mmmo.loot.AffixType;
import com.mmmo.playerclass.Stat;
import java.util.Locale;

/**
 * 属性(依頼者の決定 2026-11-16: Wynncraft と同じ 5 つ。地・雷・水・火・風。能力値の筋力・器用・知力・防御・敏捷に結び付く)。
 * 敵の弱点(weakTo)は私の判断: 地は風に、雷は地に、水は雷に、火は水に、風は火に弱い。
 */
public enum Element {
    EARTH(Stat.STRENGTH, 0x9B7B3C),
    THUNDER(Stat.DEXTERITY, 0xF0D040),
    WATER(Stat.INTELLECT, 0x40B8F0),
    FIRE(Stat.DEFENSE, 0xF05A30),
    AIR(Stat.AGILITY, 0xD8E8E0);

    public final Stat stat;
    public final int color;

    Element(Stat stat, int color) {
        this.stat = stat;
        this.color = color;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String nameKey() {
        return "element.mmmo." + id();
    }

    /** この属性の敵が弱い属性。 */
    public Element weakTo() {
        return switch (this) {
            case EARTH -> AIR;
            case THUNDER -> EARTH;
            case WATER -> THUNDER;
            case FIRE -> WATER;
            case AIR -> FIRE;
        };
    }

    public AffixType damageAffix() {
        return switch (this) {
            case EARTH -> AffixType.EARTH_DAMAGE;
            case THUNDER -> AffixType.THUNDER_DAMAGE;
            case WATER -> AffixType.WATER_DAMAGE;
            case FIRE -> AffixType.FIRE_DAMAGE;
            case AIR -> AffixType.AIR_DAMAGE;
        };
    }

    public AffixType defenseAffix() {
        return switch (this) {
            case EARTH -> AffixType.EARTH_DEFENSE;
            case THUNDER -> AffixType.THUNDER_DEFENSE;
            case WATER -> AffixType.WATER_DEFENSE;
            case FIRE -> AffixType.FIRE_DEFENSE;
            case AIR -> AffixType.AIR_DEFENSE;
        };
    }

    @javax.annotation.Nullable
    public static Element byId(String id) {
        for (Element e : values()) if (e.id().equals(id)) return e;
        return null;
    }
}
