package com.mmmo.craft;

import java.util.List;

/**
 * 製作でだけ作れる地域の装備・料理・薬(依頼者の指示 2026-11-15「装備の名前と素材、仮置きでバニラの見た目、アクセ・料理・薬のレシピも増やす」)。
 * アイテムの名前は「地域_種類」(例 elda_sword)。レシピ・名前・絵・Epic Fight の武器の型は tools/gen_recipes.py が書く(ここの並びと揃える)。
 * 見た目は仮置き(バニラ)。後で手に入る地域の素材に合わせた絵へ替える。性能は基礎アイテムと同じ(レベル・レア度・個体差は装備の記録)。
 */
public final class CraftedGear {

    /** 地域(序章・第 1〜4 章)。 */
    public static final List<String> REGIONS = List.of("riefe", "elda", "calm", "glacie", "nocte");
    public static final List<String> WEAPONS = List.of("sword", "dagger", "spear", "bow", "staff");
    public static final List<String> ARMORS = List.of("helm", "armor", "greaves", "boots");
    public static final List<String> ACCESSORIES = List.of("ring", "bracelet", "necklace");
    /** 料理(3)と薬(回復・マナ・霊薬)。種類は地域を問わず同じ並び。 */
    /** meal_fish = 地域の主の料理(2026-12-13。主の魚でしか作れない)。 */
    public static final List<String> MEALS = List.of("meal_meat", "meal_herb", "meal_treat", "meal_fish");
    public static final List<String> POTIONS = List.of("heal", "mana", "elixir");
    /** 防具の体の仮の絵(バニラの防具の素材。地域の順)。 */
    public static final List<String> ARMOR_LOOKS = List.of("chainmail", "iron", "gold", "diamond", "netherite");

    private CraftedGear() {}

    public static String id(String region, String kind) {
        return region + "_" + kind;
    }

    public static String armorLook(String region) {
        return ARMOR_LOOKS.get(Math.max(0, REGIONS.indexOf(region)));
    }
}
