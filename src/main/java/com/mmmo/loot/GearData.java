package com.mmmo.loot;

import com.mmmo.core.balance.GearRarity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 装備 1つの個体の記録(データコンポーネント mmmo:gear)。手に入れた時に決まり、育たない。
 * 持つのは「レベル・レア度・乱数の結果」だけで、実際の数値は基準表の式から出す(Gear)。基準表を調整すると既存の装備にも反映される。
 * コンポーネントが無い装備は BASE(Lv1・ノーマル・個体差なし)として扱う(P1 で配った武器もそのまま使える)。
 *
 * @param level      装備のレベル(= 装備に必要なレベル)
 * @param rarity     レア度
 * @param bonus      レア度による主の数値の上がり幅(0 〜 基準表の上限)
 * @param rolls      主の数値の個体差(Main の並び。-幅 〜 +幅)
 * @param affixes    追加効果の行
 * @param durability 耐久(0 〜 MAX_DURABILITY)
 * @param enhance    強化値(0 〜 基準表の上限。P2c)
 * @param fails      強化の失敗の積み重ね(成功で 0 へ戻る。次の成功率を上げる)
 * @param card       付けているカード(武器と防具 4 部位だけ。枠は強化値で開く。P2c)
 */
public record GearData(int level, GearRarity rarity, float bonus, List<Float> rolls, List<Affix> affixes, int durability, int enhance, int fails, Optional<CardData> card) {
    /** 消した種類の行(盗み。AffixType.removed)は、作る時・読む時に外す(依頼者の指示 2026-12-09)。 */
    public GearData {
        if (affixes.stream().anyMatch(a -> a.type().removed())) affixes = affixes.stream().filter(a -> !a.type().removed()).toList();
    }

    /** 強化値と失敗の数の上限(壊れたデータへの備え。実際の上限は基準表)。 */
    public static final int MAX_ENHANCE = 64;

    /** 主の数値の種類(rolls の並び。足す時は後ろへ)。 */
    public enum Main { ATTACK, SPELL, HP, MANA }

    /**
     * 追加効果の行(補正値)1つ。roll は個体差(基準値への倍率 = 1 + roll)。negative はマイナスの行(短所。値の符号が逆)。
     * negative は省略可(前の版の行は全部プラス)。
     */
    public record Affix(AffixType type, float roll, boolean negative) {
        public static final Codec<Affix> CODEC = RecordCodecBuilder.create(i -> i.group(
                AffixType.CODEC.fieldOf("type").forGetter(Affix::type),
                Codec.FLOAT.optionalFieldOf("roll", 0F).forGetter(Affix::roll),
                Codec.BOOL.optionalFieldOf("negative", false).forGetter(Affix::negative)
        ).apply(i, Affix::new));

        public Affix(AffixType type, float roll) {
            this(type, roll, false);
        }
    }

    /** 耐久の最大。 */
    public static final int MAX_DURABILITY = 100;
    /** 行の数の上限(壊れたデータへの備え)。 */
    public static final int MAX_AFFIXES = 10;   // ミシックの良い行 7 + 1 + マイナス 2(2026-11-16)

    private static final List<Float> NO_ROLLS = Collections.nCopies(Main.values().length, 0F);

    /** コンポーネントが無い装備の扱い。 */
    public static final GearData BASE = new GearData(1, GearRarity.NORMAL, 0F, NO_ROLLS, List.of(), MAX_DURABILITY, 0, 0, Optional.empty());

    public static final Codec<GearData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("level", 1).forGetter(GearData::level),
            GearRarity.CODEC.optionalFieldOf("rarity", GearRarity.NORMAL).forGetter(GearData::rarity),
            Codec.FLOAT.optionalFieldOf("bonus", 0F).forGetter(GearData::bonus),
            Codec.FLOAT.listOf().optionalFieldOf("rolls", NO_ROLLS).forGetter(GearData::rolls),
            Affix.CODEC.listOf().optionalFieldOf("affixes", List.of()).forGetter(GearData::affixes),
            Codec.INT.optionalFieldOf("durability", MAX_DURABILITY).forGetter(GearData::durability),
            Codec.INT.optionalFieldOf("enhance", 0).forGetter(GearData::enhance),
            Codec.INT.optionalFieldOf("fails", 0).forGetter(GearData::fails),
            CardData.CODEC.optionalFieldOf("card").forGetter(GearData::card)
    ).apply(i, GearData::of));

    public static final StreamCodec<RegistryFriendlyByteBuf, GearData> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    /** 値を安全な範囲へ直して作る。 */
    public static GearData of(int level, GearRarity rarity, float bonus, List<Float> rolls, List<Affix> affixes, int durability) {
        return of(level, rarity, bonus, rolls, affixes, durability, 0, 0);
    }

    /** 値を安全な範囲へ直して作る(強化値つき)。 */
    public static GearData of(int level, GearRarity rarity, float bonus, List<Float> rolls, List<Affix> affixes, int durability, int enhance, int fails) {
        return of(level, rarity, bonus, rolls, affixes, durability, enhance, fails, Optional.empty());
    }

    /** 値を安全な範囲へ直して作る(強化値とカードつき)。 */
    public static GearData of(int level, GearRarity rarity, float bonus, List<Float> rolls, List<Affix> affixes, int durability, int enhance, int fails, Optional<CardData> card) {
        int n = Main.values().length;
        List<Float> fixed = new ArrayList<>(n);
        for (int k = 0; k < n; k++) fixed.add(k < rolls.size() && Float.isFinite(rolls.get(k)) ? rolls.get(k) : 0F);
        List<Affix> lines = affixes.size() > MAX_AFFIXES ? affixes.subList(0, MAX_AFFIXES) : affixes;
        return new GearData(Math.max(1, level), rarity, Float.isFinite(bonus) ? Math.max(0F, bonus) : 0F, List.copyOf(fixed), List.copyOf(lines),
                Math.max(0, Math.min(MAX_DURABILITY, durability)), Math.max(0, Math.min(MAX_ENHANCE, enhance)), Math.max(0, Math.min(MAX_ENHANCE, fails)), card);
    }

    public float roll(Main main) {
        return main.ordinal() < rolls.size() ? rolls.get(main.ordinal()) : 0F;
    }

    /** レベルだけを変えた写し(同行補正の読み替え用。アイテムには書かない)。 */
    public GearData withLevel(int value) {
        return of(value, rarity, bonus, rolls, affixes, durability, enhance, fails, card);
    }

    public GearData withDurability(int value) {
        return of(level, rarity, bonus, rolls, affixes, value, enhance, fails, card);
    }

    public GearData withEnhance(int value, int failCount) {
        return of(level, rarity, bonus, rolls, affixes, durability, value, failCount, card);
    }

    public GearData withCard(Optional<CardData> value) {
        return of(level, rarity, bonus, rolls, affixes, durability, enhance, fails, value);
    }
}
