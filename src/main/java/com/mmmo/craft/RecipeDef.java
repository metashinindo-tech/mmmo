package com.mmmo.craft;

import com.mmmo.core.balance.CardStat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

/**
 * レシピ 1つ(data/mmmo/rpg/recipes/&lt;名前&gt;.json)。作る物はここで決まり、盤は性能と追加効果だけを決める。
 *
 * @param line   生産の系統(使う生産台)
 * @param result できるアイテム
 * @param kind   できる物の種類(装備・回復薬・マナ薬・治療薬・料理)
 * @param group  真ん中に置く主の素材の種類(MaterialDef.group)
 * @param count  主の素材を使う数
 * @param buff   料理の時: 補助なしでも付く効き目
 * @param exp    熟練の経験(作った人)
 * @param book     レシピ書を読んで覚えた人だけが作れる(依頼者の指示 2026-11-15。craft/RecipeBookItem)
 * @param material 素材の枠に置ける主の素材を 1 つに決める(地域の装備・料理・薬)。無ければ group の素材なら何でも
 * @param power    回復薬・マナ薬の回復量(最大の割合)。無ければ CraftPlan.POTION_POWER。料理は効き目の倍率(無ければ 1)
 */
public record RecipeDef(CraftLine line, ResourceLocation result, Kind kind, String group, int count, Optional<CardStat> buff, int exp, String nutrition,
                        Optional<String> unlock, boolean book, Optional<ResourceLocation> material, Optional<Double> power, Optional<String> group2) {

    public RecipeDef(CraftLine line, ResourceLocation result, Kind kind, String group, int count, Optional<CardStat> buff, int exp, String nutrition, Optional<String> unlock) {
        this(line, result, kind, group, count, buff, exp, nutrition, unlock, false, Optional.empty(), Optional.empty(), Optional.empty());
    }

    /** 料理の栄養の群(依頼者の指示書: 穀物・肉と魚・野菜と果物・嗜好品。craft/Meals)。料理でない物は ""。 */
    public static final String GRAIN = "grain", PROTEIN = "protein", PRODUCE = "produce", TREAT = "treat";

    public RecipeDef(CraftLine line, ResourceLocation result, Kind kind, String group, int count, Optional<CardStat> buff, int exp) {
        this(line, result, kind, group, count, buff, exp, "", Optional.empty());
    }

    public RecipeDef(CraftLine line, ResourceLocation result, Kind kind, String group, int count, Optional<CardStat> buff, int exp, String nutrition) {
        this(line, result, kind, group, count, buff, exp, nutrition, Optional.empty());
    }


    public enum Kind implements StringRepresentable {
        GEAR("gear"), HEAL("heal"), MANA("mana"), CURE("cure"), MEAL("meal"), ELIXIR("elixir");

        public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
        private final String id;

        Kind(String id) {
            this.id = id;
        }

        /** 薬(回復・マナ・治療)か。 */
        public boolean potion() {
            return this == HEAL || this == MANA || this == CURE || this == ELIXIR;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final Codec<RecipeDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            CraftLine.CODEC.fieldOf("line").forGetter(RecipeDef::line),
            ResourceLocation.CODEC.fieldOf("result").forGetter(RecipeDef::result),
            Kind.CODEC.fieldOf("kind").forGetter(RecipeDef::kind),
            Codec.STRING.fieldOf("group").forGetter(RecipeDef::group),
            Codec.intRange(1, 16).optionalFieldOf("count", 1).forGetter(RecipeDef::count),
            CardStat.CODEC.optionalFieldOf("buff").forGetter(RecipeDef::buff),
            Codec.intRange(0, 1000).optionalFieldOf("exp", 10).forGetter(RecipeDef::exp),
            Codec.STRING.optionalFieldOf("nutrition", "").forGetter(RecipeDef::nutrition),
            // 限定のレシピ: この依頼を終えた人だけが作れる(村の依頼。依頼者の決定 2026-11-14)
            Codec.STRING.optionalFieldOf("unlock").forGetter(RecipeDef::unlock),
            Codec.BOOL.optionalFieldOf("book", false).forGetter(RecipeDef::book),
            ResourceLocation.CODEC.optionalFieldOf("material").forGetter(RecipeDef::material),
            Codec.doubleRange(0, 5).optionalFieldOf("power").forGetter(RecipeDef::power),   // 料理は効き目の倍率(地域の主の料理 1.6。2026-12-13)
            // 2 つ目の素材の種類(無ければ CraftPlan.secondGroup の決まり。2026-11-16)
            Codec.STRING.optionalFieldOf("group2").forGetter(RecipeDef::group2)
    ).apply(i, RecipeDef::new));
}
