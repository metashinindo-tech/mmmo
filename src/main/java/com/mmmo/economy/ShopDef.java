package com.mmmo.economy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * 店の定義(data/mmmo/rpg/shops/&lt;名前&gt;.json)。JSON だけが正(コードの既定値なし)。値段は基準表の式(Baseline.gearPrice)で、ここには書かない。
 *
 * @param items  売り物(装備の基礎アイテムとレベル。ノーマル・個体差なし)
 * @param sell   プレイヤーの装備を買い取るか
 * @param repair 修理をするか
 * @param enhance 装備強化をするか(P2c)
 * @param identify 未鑑定の装備を鑑定するか(Wynncraft の鑑定士。依頼者の指示 2026-11-13)
 */
public record ShopDef(List<Entry> items, boolean sell, boolean repair, boolean enhance, boolean identify) {

    /**
     * 買える薬にレベルは無い(依頼者の指示 2026-11-27): 同じ薬がレベル違いで並んでいる店は、一番低いレベルの 1 つだけ残す
     * (同じ品が値段違いで並ばないように。データの JSON はそのまま)。
     */
    public ShopDef {
        java.util.Map<ResourceLocation, Entry> low = new java.util.HashMap<>();
        for (Entry e : items) if (e.isBrew() && (!low.containsKey(e.item()) || e.level() < low.get(e.item()).level())) low.put(e.item(), e);
        if (!low.isEmpty()) {
            List<Entry> kept = new java.util.ArrayList<>();
            for (Entry e : items) if (!e.isBrew() || low.get(e.item()) == e) kept.add(e);
            items = List.copyOf(kept);
        }
    }

    /**
     * 売り物。装備は item と level(ノーマル・個体差なし)。強化石(mmmo:enhance_stone)とカードパック(mmmo:card_pack)は、level = 値段の目安のレベル。スキルブックは item = mmmo:skill_book、skill = 覚えるスキル、level = 値段の目安のレベル。
     * 薬(作った薬と同じアイテム。mmmo:heal_tonic など)は level = 薬のレベル(品質は最低)。転移の巻物は item = mmmo:travel_scroll、level = 値段の目安のレベル(行き先は無く、一番近い都市へ飛ぶ)。
     */
    public record Entry(ResourceLocation item, int level, String skill, String target) {
        public static final ResourceLocation STONE = ResourceLocation.fromNamespaceAndPath("mmmo", "enhance_stone"), PACK = ResourceLocation.fromNamespaceAndPath("mmmo", "card_pack"),
                SCROLL = ResourceLocation.fromNamespaceAndPath("mmmo", "travel_scroll"), WHISTLE = ResourceLocation.fromNamespaceAndPath("mmmo", "mount_whistle");
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Entry::item),
                Codec.intRange(1, 1000).fieldOf("level").forGetter(Entry::level),
                Codec.STRING.optionalFieldOf("skill", "").forGetter(Entry::skill),
                Codec.STRING.optionalFieldOf("target", "").forGetter(Entry::target)
        ).apply(i, Entry::new));

        public Entry(ResourceLocation item, int level, String skill) {
            this(item, level, skill, "");
        }

        /** 転移の巻物か(行き先は無く、一番近い都市へ飛ぶ。target は前の版の名残りで使わない)。 */
        public boolean isScroll() {
            return SCROLL.equals(item);
        }

        /** 薬か(作った薬と同じアイテム)。 */
        public boolean isBrew() {
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(item) instanceof com.mmmo.craft.BrewItem;
        }

        public boolean isBook() {
            return !skill.isEmpty();
        }

        /** 個体の記録を付けずに、そのまま渡す品(強化石・カードパック)か。 */
        public boolean isPlain() {
            return plain(item);
        }

        /** 生産の素材か(露天商の珍しい素材)。 */
        public boolean isMaterial() {
            return material(item);
        }

        public static boolean material(ResourceLocation item) {
            return com.mmmo.craft.Crafting.MATERIALS.get(item) != null;
        }

        /** 家の家具と建材(依頼者の決定 2026-11-16: 家の中に置ける。タグ mmmo:house_decor)。level = 値段の段(1〜5)。 */
        public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> DECOR = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.fromNamespaceAndPath("mmmo", "house_decor"));
        /** 建材(まとめて BULK 個で売る。タグ mmmo:house_bulk)。 */
        public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> BULK_TAG = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.fromNamespaceAndPath("mmmo", "house_bulk"));
        public static final int BULK = 16;

        public boolean isDecor() {
            return decor(item);
        }

        public static boolean decor(ResourceLocation item) {
            return new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(item)).is(DECOR);
        }

        public static boolean bulk(ResourceLocation item) {
            return new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(item)).is(BULK_TAG);
        }

        public static boolean plain(ResourceLocation item) {
            return STONE.equals(item) || PACK.equals(item);
        }
    }

    public static final Codec<ShopDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(ShopDef::items),
            Codec.BOOL.optionalFieldOf("sell", false).forGetter(ShopDef::sell),
            Codec.BOOL.optionalFieldOf("repair", false).forGetter(ShopDef::repair),
            Codec.BOOL.optionalFieldOf("enhance", false).forGetter(ShopDef::enhance),
            Codec.BOOL.optionalFieldOf("identify", false).forGetter(ShopDef::identify)
    ).apply(i, ShopDef::new));

    public ShopDef(List<Entry> items, boolean sell, boolean repair, boolean enhance) {
        this(items, sell, repair, enhance, false);
    }

    /** 売り物の品(買った時に渡す物。画面の表示にも使う)。 */
    public static net.minecraft.world.item.ItemStack goods(ResourceLocation id, int level, String skill, String target) {
        net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
        if (com.mmmo.core.registry.ModItems.PASSIVE_BOOK.getId().equals(id)) return com.mmmo.passive.PassiveBookItem.of(skill);   // パッシブの書(2026-11-16)
        if (!skill.isEmpty()) return com.mmmo.skill.SkillBookItem.of(skill);
        if (com.mmmo.craft.RecipeBooks.BOOK.equals(id)) return com.mmmo.craft.RecipeBookItem.of(target);   // 製作のレシピ書(target = レシピ)
        if (Entry.SCROLL.equals(id) || Entry.WHISTLE.equals(id)) return new net.minecraft.world.item.ItemStack(item);
        if (com.mmmo.combat.shot.Arrows.ARROW.equals(id)) return new net.minecraft.world.item.ItemStack(item, com.mmmo.combat.shot.Arrows.BUNDLE);   // 矢の束(2026-11-22)
        if (com.mmmo.fishing.Tackle.is(id)) return com.mmmo.fishing.Tackle.stack(id, target);   // 釣具(竿の素体は target が材。2026-12-13)
        if (item instanceof com.mmmo.pouch.PouchItem) return new net.minecraft.world.item.ItemStack(item);   // ポーチ(2026-12-07)
        if (Entry.plain(id) || Entry.material(id)) return new net.minecraft.world.item.ItemStack(item);
        if (Entry.decor(id)) return new net.minecraft.world.item.ItemStack(item, Entry.bulk(id) ? Entry.BULK : 1);
        if (item instanceof com.mmmo.craft.BrewItem b) {
            // 店の薬は品質が最低(作った薬の方が効く)
            boolean restore = b.kind() == com.mmmo.craft.RecipeDef.Kind.HEAL || b.kind() == com.mmmo.craft.RecipeDef.Kind.MANA;
            float power = restore ? (float) (com.mmmo.craft.CraftPlan.POTION_POWER * com.mmmo.craft.CraftPlan.spread(0, com.mmmo.craft.CraftPlan.POTION_SPREAD)) : 0F;
            net.minecraft.world.item.ItemStack s = new net.minecraft.world.item.ItemStack(item);
            com.mmmo.craft.BrewData special = TownServices.specialBrew(id.getPath(), level);     // 町の限定の薬と食事(中身が決まっている)
            s.set(com.mmmo.core.registry.ModDataComponents.BREW.get(), special != null ? special : new com.mmmo.craft.BrewData(level, power, List.of(), 0, 0F));
            return s;
        }
        return com.mmmo.loot.GearGen.plain(item, level);
    }

}
