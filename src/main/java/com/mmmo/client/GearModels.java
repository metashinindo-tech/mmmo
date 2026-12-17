package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.Gear;
import java.util.List;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * 武器と防具の見た目をレア度で切り替える(依頼者の決定 2026-11-13)。models/item の overrides の mmmo:rarity = レア度の番号 ÷ 10。
 * 剣・槍・短剣は Epic Fight、杖は Iron's Spells、防具はバニラのモデルを指す(素材は写さない)。ノーマルの防具は革なので茶色に染める。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class GearModels {

    /** 革の既定の色(バニラの DyedItemColor の既定と同じ)。 */
    private static final int LEATHER = 0xFFA06540;

    private GearModels() {}

    private static List<Item> weapons() {
        return List.of(ModItems.SWORD.get(), ModItems.SPEAR.get(), ModItems.DAGGER.get(), ModItems.STAFF.get());
    }

    private static List<Item> armors() {
        return List.of(ModItems.HELM.get(), ModItems.ARMOR.get(), ModItems.GREAVES.get(), ModItems.BOOTS.get());
    }

    /** 製作の地域の防具(見た目は決まっている。鎧装型の見た目は基礎の防具と同じく効く)。 */
    private static List<Item> craftedArmors() {
        List<Item> out = new java.util.ArrayList<>();
        for (var d : ModItems.CRAFTED.values()) if (d.get() instanceof com.mmmo.loot.GearArmorItem) out.add(d.get());
        return out;
    }

    private static boolean leather(ItemStack stack) {
        if (stack.getItem() instanceof com.mmmo.loot.GearArmorItem a && a.look() != null) return false;
        return Gear.data(stack).rarity() == GearRarity.NORMAL;
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (Item item : weapons()) ItemProperties.register(item, Mmmo.id("rarity"), (stack, level, entity, seed) -> Gear.data(stack).rarity().ordinal() / 10F);
            // デザリアの武器: Simply Swords の固有武器の候補の番号 + 1(÷ 100)。ふつうの武器は 0(models/item の overrides)
            for (Item item : weapons()) ItemProperties.register(item, Mmmo.id("desaria"), (stack, level, entity, seed) -> {
                com.mmmo.desaria.ArmsTag tag = stack.get(com.mmmo.core.registry.ModDataComponents.DESARIA_ARMS.get());
                if (tag == null) return 0F;
                String kind = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
                return desariaLook(tag, kind);
            });
            // デザリア武具型の弓(tools/gen_desaria_bows.py。2026-11-22)
            ItemProperties.register(ModItems.BOW.get(), Mmmo.id("desaria"), (stack, level, entity, seed) -> {
                com.mmmo.desaria.ArmsTag tag = stack.get(com.mmmo.core.registry.ModDataComponents.DESARIA_ARMS.get());
                return tag == null ? 0F : desariaLook(tag, "bow");
            });
            for (Item item : armors()) ItemProperties.register(item, Mmmo.id("rarity"), (stack, level, entity, seed) -> Gear.data(stack).rarity().ordinal() / 10F);
            // 見た目(落とし物の場所。依頼者の指示 2026-11-17): 番号 + 0.5 を 1000 で割る(models/item の overrides。0 = 印なし)
            for (Item item : java.util.stream.Stream.concat(java.util.stream.Stream.concat(weapons().stream(), armors().stream()),
                    java.util.stream.Stream.of(ModItems.BOW.get(), ModItems.RING.get(), ModItems.NECKLACE.get(), ModItems.BRACELET.get())).toList())   // 装飾品も(2026-11-17)
                ItemProperties.register(item, Mmmo.id("look"), (stack, level, entity, seed) -> {
                    String l = com.mmmo.loot.GearLooks.shown(stack);     // 見た目の書で着せた見た目が先(2026-11-26)
                    return l == null ? 0F : (com.mmmo.loot.GearLooks.index(l) + 0.5F) / 1000F;
                });
            // 弓の引き絞り: 持ち主が今流している動きの経過から段を決める(combat/motion/DrawCurve、models/item/bow.json の overrides)
            ItemProperties.register(ModItems.BOW.get(), Mmmo.id("draw"), (stack, level, entity, seed) -> bowDraw(entity));
        });
    }

    /** デザリアの武器の見た目の番号 + 1(÷ 100)。サーバーが割り当てた番号(被らない。DesariaArmsLooks)を使い、無い前の印は持ち主・願いから決める。 */
    private static float desariaLook(com.mmmo.desaria.ArmsTag tag, String kind) {
        int size = com.mmmo.desaria.DesariaLooks.poolSize(kind);
        int i = tag.look() >= 0 && tag.look() < size ? tag.look()
                : kind.equals("staff") ? com.mmmo.desaria.DesariaLooks.staffIndex(tag.wish()) : com.mmmo.desaria.DesariaLooks.armsIndex(tag.owner(), kind);
        return i < 0 ? 0F : (i + 1) / 100F;
    }

    private static float bowDraw(net.minecraft.world.entity.LivingEntity entity) {
        if (entity == null) return 0F;
        yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch<?> patch =
                yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(entity, yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch.class);
        if (patch == null || patch.getAnimator() == null) return 0F;
        yesman.epicfight.api.animation.AnimationPlayer player = patch.getAnimator().getPlayerFor(null);
        if (player == null || player.getAnimation() == null || player.getAnimation().get() == null) return 0F;
        net.minecraft.resources.ResourceLocation id = player.getAnimation().get().getRealAnimation().registryName();
        if (id == null || !id.getNamespace().equals(Mmmo.MOD_ID)) return 0F;
        float pt = net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float t = player.getPrevElapsedTime() + (player.getElapsedTime() - player.getPrevElapsedTime()) * pt;
        return com.mmmo.combat.motion.DrawCurve.value(id.getPath(), t);
    }

    /** アイコン: 革の下地(層 0)だけ染める。 */
    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> tint == 0 && leather(stack) ? LEATHER : -1, armors().toArray(Item[]::new));
    }

    /** 体の絵: 革の下地だけ染める(ほかのレア度は染めない)。 */
    @SubscribeEvent
    public static void onClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public int getArmorLayerTintColor(ItemStack stack, LivingEntity entity, ArmorMaterial.Layer layer, int layerIdx, int fallbackColor) {
                // 鎧装型: 絵は染めを焼き込んだ 1 枚(DesariaArmorDye)。1 枚目の層だけ描き、2 枚目は描かない(0 = 描かない)
                if (entity != null && DesariaArmorRenderer.setOf(entity) != null) return layerIdx == 0 ? -1 : 0;
                // 品の見た目の立体(依頼者の指示 2026-11-17): 絵は 1 枚(染めない)。1 枚目の層だけ描く
                return layerIdx == 0 ? -1 : 0;
            }

            /** 鎧装型を纏っている人だけ、GeckoLib の提供元(GearArmorItem.createGeoRenderer)の形を返す(Epic Fight はここから形を取る)。 */
            @Override
            public net.minecraft.client.model.HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.client.model.HumanoidModel<?> original) {
                @SuppressWarnings({"unchecked", "rawtypes"})
                net.minecraft.client.model.HumanoidModel<?> m = software.bernie.geckolib.animatable.client.GeoRenderProvider.of(stack).getGeoArmorRenderer(entity, stack, slot, (net.minecraft.client.model.HumanoidModel) original);
                if (m instanceof DesariaArmorRenderer r) {
                    r.prepForRender(entity, stack, slot, original);
                    return r;
                }
                if (m instanceof GearArmorRenderer g) {   // 品の見た目の立体(依頼者の指示 2026-11-17)
                    g.prepForRender(entity, stack, slot, original);
                    return g;
                }
                return original;
            }
        }, java.util.stream.Stream.concat(armors().stream(), craftedArmors().stream()).toArray(Item[]::new));
        // デザリアの杖(一撃 = Iron's Spells のパイリウムの杖)は専用の描画(builtin/entity)なので、Iron's Spells の描画をそのまま呼ぶ
        event.registerItem(new IClientItemExtensions() {
            private net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer pyrium;

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (pyrium == null) {
                    var mc = net.minecraft.client.Minecraft.getInstance();
                    pyrium = new io.redspace.ironsspellbooks.item.weapons.pyrium_staff.PyriumStaffRenderer(mc.getItemRenderer(), mc.getEntityModels());
                }
                return pyrium;
            }
        }, ModItems.STAFF.get());
    }
}
