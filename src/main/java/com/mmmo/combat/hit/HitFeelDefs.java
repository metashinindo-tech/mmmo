package com.mmmo.combat.hit;

import com.mmmo.core.data.RpgJsonLoader;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/** 打撃演出の定義の読み込み(data/mmmo/rpg/hit_feel/)。壊れていたら HitFeelDef の既定値。 */
public final class HitFeelDefs {

    public static final RpgJsonLoader<HitFeelDef> LOADER = new RpgJsonLoader<>("hit_feel", HitFeelDef.CODEC, defaults());

    private HitFeelDefs() {}

    private static Map<ResourceLocation, HitFeelDef> defaults() {
        Map<ResourceLocation, HitFeelDef> m = new LinkedHashMap<>();
        for (HitGrade g : HitGrade.values()) m.put(g.key(), HitFeelDef.defaultOf(g));
        return m;
    }

    /** 段階の今の定義。 */
    public static HitFeelDef of(HitGrade grade) {
        return LOADER.getOr(grade.key(), HitFeelDef.defaultOf(grade));
    }
}
