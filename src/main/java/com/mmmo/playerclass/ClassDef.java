package com.mmmo.playerclass;

import com.mojang.serialization.Codec;
import java.util.List;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * クラスの定義(data/mmmo/rpg/classes/&lt;名前&gt;.json)。
 *
 * @param weapon       初期の武器(アイテムの ID)。クラスを選んだ時に渡す
 * @param hpScale      基準表の最大体力に掛ける倍率
 * @param mana         Lv1 の最大マナ
 * @param manaPerLevel レベルごとに増える最大マナ
 * @param critChance   クリティカルの確率(0〜1)
 * @param critDamage   クリティカルの倍率
 * @param skills       固有のスキル(data/mmmo/rpg/skills/ の名前。基本 2 つ。枠の前から入る)
 * @param ultimate     必殺技(同じく skills/ の名前)
 * @param offhand      利き手でない手に持たせる物(騎士の盾)。クラスを選んだ時に渡し、無くした時は入り直すと戻る
 * @param exclusive    クラスの専用スキルのうち、枠に固定せず本で覚える物(依頼者の指示 2026-11-16。ほかのクラスが付けると威力と効果が半分: SkillOwners)
 */
public record ClassDef(ResourceLocation weapon, float hpScale, float mana, float manaPerLevel, float critChance, float critDamage,
                       List<String> skills, String ultimate, java.util.Optional<ResourceLocation> offhand, List<String> exclusive) {

    /** 本で覚える専用スキルなし。 */
    public ClassDef(ResourceLocation weapon, float hpScale, float mana, float manaPerLevel, float critChance, float critDamage,
                    List<String> skills, String ultimate, java.util.Optional<ResourceLocation> offhand) {
        this(weapon, hpScale, mana, manaPerLevel, critChance, critDamage, skills, ultimate, offhand, List.of());
    }

    /** 利き手でない手の物を持たないクラス。 */
    public ClassDef(ResourceLocation weapon, float hpScale, float mana, float manaPerLevel, float critChance, float critDamage,
                       List<String> skills, String ultimate) {
        this(weapon, hpScale, mana, manaPerLevel, critChance, critDamage, skills, ultimate, java.util.Optional.empty());
    }


    public static final Codec<ClassDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("weapon").forGetter(ClassDef::weapon),
            Codec.floatRange(0.1F, 10F).fieldOf("hp_scale").forGetter(ClassDef::hpScale),
            Codec.floatRange(0F, 10000F).fieldOf("mana").forGetter(ClassDef::mana),
            Codec.floatRange(0F, 1000F).fieldOf("mana_per_level").forGetter(ClassDef::manaPerLevel),
            Codec.floatRange(0F, 1F).fieldOf("crit_chance").forGetter(ClassDef::critChance),
            Codec.floatRange(1F, 10F).fieldOf("crit_damage").forGetter(ClassDef::critDamage),
            Codec.STRING.listOf(0, 4).optionalFieldOf("skills", List.of()).forGetter(ClassDef::skills),
            Codec.STRING.optionalFieldOf("ultimate", "").forGetter(ClassDef::ultimate),
            ResourceLocation.CODEC.optionalFieldOf("offhand").forGetter(ClassDef::offhand),
            Codec.STRING.listOf().optionalFieldOf("exclusive", List.of()).forGetter(ClassDef::exclusive)
    ).apply(i, ClassDef::new));

    /** クラス未選択の時の値(武器なし)。数値は剣士と同じ。 */
    public static final ClassDef NONE = new ClassDef(ResourceLocation.withDefaultNamespace("air"), 1F, 100F, 2F, 0.05F, 1.5F, List.of(), "");

    /** 表示名のキー(class.mmmo.&lt;名前&gt;)。 */
    public static String nameKey(String classId) {
        return "class.mmmo." + (classId.isEmpty() ? "none" : classId);
    }
}
