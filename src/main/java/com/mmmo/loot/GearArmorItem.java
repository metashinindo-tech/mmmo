package com.mmmo.loot;

import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.registry.ModArmorMaterials;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * 防具の基礎アイテム(頭・胴・脚・足。全クラス共通)。バニラの防具枠に着ける。性能はデータコンポーネント mmmo:gear と基準表(Gear)。
 * バニラの防具値と耐久は持たない(能力値の補正は playerclass/Progression が付ける)。
 * 見た目はバニラの防具を借りる(依頼者の決定 2026-11-13): レア度で 革・鎖・鉄・ダイヤ・ネザライト(体の絵は getArmorTexture、アイコンは models/item の overrides)。
 * デザリアの鎧装を纏っている間は、体の絵だけデザリアの鎧(tools/gen_desaria_looks.py)になる。
 */
public class GearArmorItem extends ArmorItem implements software.bernie.geckolib.animatable.GeoItem {

    /** GeckoLib の入れ物(鎧装型の見た目を GeckoLib で描くため。動きは持たない)。 */
    private final software.bernie.geckolib.animatable.instance.AnimatableInstanceCache geoCache = software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);

    /** レア度の順のバニラの防具の素材。 */
    public static final String[] LOOKS = {"leather", "chainmail", "iron", "diamond", "netherite"};

    private final GearSlot slot;
    /** 決まった見た目(製作の地域の防具。バニラの防具の素材の仮置き)。null ならレア度で決まる。 */
    @javax.annotation.Nullable
    private final String look;

    public GearArmorItem(GearSlot slot, EquipmentSlot equipmentSlot, Properties properties) {
        this(slot, equipmentSlot, properties, null);
    }

    public GearArmorItem(GearSlot slot, EquipmentSlot equipmentSlot, Properties properties, @javax.annotation.Nullable String look) {
        super(ModArmorMaterials.GEAR, typeOf(equipmentSlot), properties.stacksTo(1));
        this.slot = slot;
        this.look = look;
    }

    @javax.annotation.Nullable
    public String look() {
        return look;
    }

    private static Type typeOf(EquipmentSlot s) {
        return switch (s) {
            case HEAD -> Type.HELMET;
            case CHEST -> Type.CHESTPLATE;
            case LEGS -> Type.LEGGINGS;
            default -> Type.BOOTS;
        };
    }

    public GearSlot gearSlot() {
        return slot;
    }

    /** 守りの値は持たない(素材の 0 の補正も付けない)。 */
    @Override
    @SuppressWarnings("deprecation")
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return ItemAttributeModifiers.EMPTY;
    }

    /** 体の絵: レア度のバニラの防具。革の飾りの層は革の時だけ(ほかは下地と同じ絵)。 */
    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean innerModel) {
        // デザリアの鎧装を纏っている人は、願いの色のデザリアの鎧に見える(見た目だけ。同期する能力値 mmmo:desaria_manifest で分かる)
        if (entity instanceof net.minecraft.world.entity.LivingEntity wearer && com.mmmo.desaria.Desarias.manifestForm(wearer) == com.mmmo.desaria.Form.ARMOR) {
            com.mmmo.desaria.Wish w = com.mmmo.desaria.Desarias.manifestWish(wearer);
            // 形と絵は Fantasy Armor の組(依頼者の決定 2026-11-14)。下地 = 1 枚目の層、染めの層 = 2 枚目の層(色は GearModels が付ける)
            if (w != null) {
                String set = com.mmmo.desaria.DesariaLooks.set(wearer.getUUID(), w);
                return layer.dyeable() ? com.mmmo.desaria.DesariaLooks.texture(set) : com.mmmo.desaria.DesariaLooks.overlay(set);
            }
        }
        // 品の見た目の立体の絵(GeckoLib の形は client/GearArmorRenderer。防具の層はこの絵で描く。依頼者の指示 2026-11-17)
        // 型ごとに共通の形の防具は、型の形に合わせて塗った絵(<見た目>_arm。2026-12-08)
        if (entity instanceof net.minecraft.world.entity.LivingEntity) return ResourceLocation.fromNamespaceAndPath(com.mmmo.Mmmo.MOD_ID,
                "textures/item/gear/" + GearLooks.lookFor(stack) + (GearLooks.armorShape(stack, slot) != null ? "_arm" : "") + ".png");
        if (this.look != null) return ResourceLocation.withDefaultNamespace("textures/models/armor/" + this.look + "_layer_" + (innerModel ? 2 : 1) + ".png");
        GearRarity r = Gear.data(stack).rarity();
        String look = LOOKS[Math.min(r.ordinal(), LOOKS.length - 1)];
        String suffix = r == GearRarity.NORMAL && !layer.dyeable() ? "_overlay" : "";
        return ResourceLocation.withDefaultNamespace("textures/models/armor/" + look + "_layer_" + (innerModel ? 2 : 1) + suffix + ".png");
    }

    @Override
    public Component getName(ItemStack stack) {
        return Gear.styledName(stack, super.getName(stack));
    }

    @Override
    public boolean isBarVisible(net.minecraft.world.item.ItemStack stack) {
        return com.mmmo.loot.Gear.barVisible(stack);
    }

    @Override
    public int getBarWidth(net.minecraft.world.item.ItemStack stack) {
        return com.mmmo.loot.Gear.barWidth(stack);
    }

    @Override
    public int getBarColor(net.minecraft.world.item.ItemStack stack) {
        return com.mmmo.loot.Gear.barColor(stack);
    }


    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
    }

    /** 鎧装型を纏っている人だけ、防具の形を Fantasy Armor の組にする(GeckoLib の描画の経路。ほかの人はバニラの形のまま)。 */
    @Override
    public void createGeoRenderer(java.util.function.Consumer<software.bernie.geckolib.animatable.client.GeoRenderProvider> consumer) {
        consumer.accept(com.mmmo.client.ClientHooks.desariaArmorProvider());
    }

    @Override
    public software.bernie.geckolib.animatable.instance.AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
