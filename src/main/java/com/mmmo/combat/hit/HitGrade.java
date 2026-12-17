package com.mmmo.combat.hit;

import com.mmmo.Mmmo;
import net.minecraft.resources.ResourceLocation;

/** 攻撃の強さの段階。打撃演出(ヒットストップ・揺れ・粒子・音)は段階ごとの定義(HitFeelDef)で決まる。 */
public enum HitGrade {
    /** 通常攻撃。 */
    LIGHT("light"),
    /** 強攻撃。 */
    HEAVY("heavy"),
    /** 必殺技。 */
    ULTIMATE("ultimate");

    private static final HitGrade[] VALUES = values();

    private final String id;
    private final ResourceLocation key;

    HitGrade(String id) {
        this.id = id;
        this.key = Mmmo.id(id);
    }

    /** JSON と動きの表で使う名前。 */
    public String id() {
        return id;
    }

    /** data/mmmo/rpg/hit_feel/&lt;id&gt;.json の ID。 */
    public ResourceLocation key() {
        return key;
    }

    /** 名前から引く。知らない名前は LIGHT(落とさない)。 */
    public static HitGrade byId(String id) {
        for (HitGrade g : VALUES) if (g.id.equals(id)) return g;
        return LIGHT;
    }

    /** 番号から引く(通信用)。範囲外は LIGHT。 */
    public static HitGrade byOrdinal(int i) {
        return i >= 0 && i < VALUES.length ? VALUES[i] : LIGHT;
    }
}
