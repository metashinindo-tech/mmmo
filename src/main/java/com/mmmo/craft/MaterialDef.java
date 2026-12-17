package com.mmmo.craft;

import com.mmmo.core.balance.CardStat;
import com.mmmo.loot.AffixType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 生産の素材 1つ(data/mmmo/rpg/materials/&lt;名前&gt;.json)。盤のどの枠に置けるかは役目で決まる。
 * 主 = 盤の素材の枠(作る物の段 = レベルの幅)。補助 = 材料の枠で追加効果の行。触媒 = 材料の枠で、向き pos の補助の効き目を (mult − 1) だけ増減し、
 * 削る耐久・効く時間を quality だけ戻す(Wynncraft 式。CraftPlan)。
 *
 * @param item    アイテムの ID、または「#」で始まるタグ(釣りの魚など、他の MOD のアイテムも受ける)
 * @param icon    画面に出すアイテム(タグの時。空なら item)
 * @param group   主の時: 素材の種類(レシピの group と合わせる)
 * @param affix   補助の時: 装備の追加効果の行
 * @param buff    補助の時: 薬と料理の効き目
 * @param pos     触媒の時: 効き目を変える向き(left・right・above・under・touching・not_touching)
 * @param affixes 装備の追加効果の行(Wynncraft 式: 種類 → 重み。負は弱くなる行。依頼者の決定 2026-11-16)。空なら affix の 1 行
 * @param wear    補助の時: 削る耐久・効く時間(負 = 既定の CraftPlan.COST_SUPPLEMENT)
 * @param level   補助・触媒の時: 材料のレベル(レシピの上より高いと使えない。行の値はこのレベルの物。Wynncraft 式 2026-11-16)
 * @param stars   補助・触媒の時: ★0〜3(入手の難しさ。行の重みと削る耐久は gen_craft.py で★から出す)
 * @param crafts  補助・触媒の時: 使える物(weapon・armor・accessory・potion・food。空 = どれでも。Wynncraft 式 2026-11-16)
 * @param req     補助・触媒の時: 作った装備に足す要求ステータス(str・dex・int・def・agi → 点。Wynncraft 式 2026-11-16)
 */
public record MaterialDef(String item, String icon, Role role, String group, int levelMin, int levelMax,
                          Optional<AffixType> affix, Optional<CardStat> buff, double mult, double quality, String pos,
                          Map<AffixType, Double> affixes, double wear, Ing ing) {

    /** 補助・触媒の Wynncraft 式の項目(JSON では同じ段に並ぶ。記録の項目が 16 を超えるので分けた)。 */
    public record Ing(int level, int stars, List<String> crafts, Map<String, Integer> req) {
        public static final com.mojang.serialization.MapCodec<Ing> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.intRange(1, 1000).optionalFieldOf("level", 1).forGetter(Ing::level),
                Codec.intRange(0, 3).optionalFieldOf("stars", 0).forGetter(Ing::stars),
                Codec.STRING.listOf().optionalFieldOf("crafts", List.of()).forGetter(Ing::crafts),
                Codec.unboundedMap(Codec.STRING, Codec.intRange(0, 200)).optionalFieldOf("req", Map.of()).forGetter(Ing::req)
        ).apply(i, Ing::new));
    }

    public int level() {
        return ing.level();
    }

    public int stars() {
        return ing.stars();
    }

    public List<String> crafts() {
        return ing.crafts();
    }

    public Map<String, Integer> req() {
        return ing.req();
    }

    public static final String LEFT = "left", RIGHT = "right", ABOVE = "above", UNDER = "under", TOUCHING = "touching", NOT_TOUCHING = "not_touching";

    /** 盤の枠の役目。 */
    public enum Role implements StringRepresentable {
        MAIN("main"), SUPPLEMENT("supplement"), CATALYST("catalyst");

        public static final Codec<Role> CODEC = StringRepresentable.fromEnum(Role::values);
        private final String id;

        Role(String id) {
            this.id = id;
        }

        public String nameKey() {
            return "craft.mmmo.role." + id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final Codec<MaterialDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("item").forGetter(MaterialDef::item),
            Codec.STRING.optionalFieldOf("icon", "").forGetter(MaterialDef::icon),
            Role.CODEC.fieldOf("role").forGetter(MaterialDef::role),
            Codec.STRING.optionalFieldOf("group", "").forGetter(MaterialDef::group),
            Codec.intRange(1, 200).optionalFieldOf("level_min", 1).forGetter(MaterialDef::levelMin),
            Codec.intRange(1, 200).optionalFieldOf("level_max", 1).forGetter(MaterialDef::levelMax),
            AffixType.CODEC.optionalFieldOf("affix").forGetter(MaterialDef::affix),
            CardStat.CODEC.optionalFieldOf("buff").forGetter(MaterialDef::buff),
            Codec.doubleRange(0, 10).optionalFieldOf("mult", 1.0).forGetter(MaterialDef::mult),
            Codec.doubleRange(-1, 1).optionalFieldOf("quality", 0.0).forGetter(MaterialDef::quality),
            Codec.STRING.optionalFieldOf("pos", TOUCHING).forGetter(MaterialDef::pos),
            Codec.unboundedMap(AffixType.CODEC, Codec.doubleRange(-2, 2)).optionalFieldOf("affixes", Map.of()).forGetter(MaterialDef::affixes),
            Codec.doubleRange(-1, 1).optionalFieldOf("wear", -1.0).forGetter(MaterialDef::wear),
            Ing.MAP_CODEC.forGetter(MaterialDef::ing)
    ).apply(i, MaterialDef::new));

    /** 装備の追加効果の行(種類 → 重み。並びは書いた順でなく種類の順)。 */
    public Map<AffixType, Double> lines() {
        if (!affixes.isEmpty()) return new java.util.TreeMap<>(affixes);
        return affix.map(a -> Map.of(a, 1.0)).orElse(Map.of());
    }

    /** 画面へ送る行の文字(「種類:下:上」を「,」で繋ぐ。値は材料のレベルの装備に入れた時の幅。Wynncraft の材料の表示と同じ)。 */
    public String linesText(com.mmmo.core.balance.BaselineData d) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<AffixType, Double> e : lines().entrySet()) {
            double[] r = CraftPlan.lineRange(d, e.getKey(), e.getValue(), level());
            if (b.length() > 0) b.append(',');
            b.append(e.getKey().getSerializedName()).append(':').append((float) r[0]).append(':').append((float) r[1]);
        }
        return b.toString();
    }

    public boolean isTag() {
        return item.startsWith("#");
    }

    /** そのアイテムがこの素材か。 */
    public boolean matches(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (isTag()) {
            ResourceLocation tag = ResourceLocation.tryParse(item.substring(1));
            return tag != null && stack.is(TagKey.create(Registries.ITEM, tag));
        }
        ResourceLocation id = ResourceLocation.tryParse(item);
        return id != null && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(id);
    }

    /** 画面に出すアイテム。 */
    public Item iconItem() {
        ResourceLocation id = ResourceLocation.tryParse(!icon.isEmpty() ? icon : isTag() ? "" : item);
        return id == null ? Items.BARRIER : BuiltInRegistries.ITEM.get(id);
    }
}
