package com.mmmo.client;

import com.mmmo.loot.GearArmorItem;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import yesman.epicfight.api.client.model.SkinnedMesh;

/**
 * 本作の防具の Epic Fight の形を「見た目と部位」ごとに覚える(`mixin/client/WearableItemLayerMixin`)。
 * 鎧装型を纏う人 = Fantasy Armor の組、ほかの人 = 品の見た目(GearLooks)の立体(どちらもアイテムの種類と部位で 1 つ)。
 */
public final class DesariaArmorMeshes {

    private static final Map<String, SkinnedMesh> MESHES = new HashMap<>();

    private DesariaArmorMeshes() {}

    /** 本作の防具でなければ null。 */
    public static String key(LivingEntity entity, ItemStack stack, EquipmentSlot slot) {
        if (!(stack.getItem() instanceof GearArmorItem)) return null;
        String set = DesariaArmorRenderer.setOf(entity);
        // 鎧装型でない人は品の見た目ごと(依頼者の指示 2026-11-17: 落とし物の場所・製作の地域ごとの立体)
        // 外套(見た目の書)を羽織った鎧は肩の飾りの無い形なので別に覚える(2026-11-26)
        String under = set == null && slot == EquipmentSlot.CHEST && com.mmmo.loot.GearLooks.overlay(stack) != null ? "+under" : "";
        // 型ごとに共通の形の防具は型ごとに 1 つ覚える(絵は getArmorTexture。2026-12-08)
        String shape = set == null ? com.mmmo.loot.GearLooks.armorShape(stack, slot) : null;
        return (set != null ? set : shape != null ? "shape:" + shape + under : "look:" + com.mmmo.loot.GearLooks.lookFor(stack) + under) + "/" + slot.getName() + "/" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    public static SkinnedMesh get(String key) {
        return MESHES.get(key);
    }

    public static void put(String key, SkinnedMesh mesh) {
        MESHES.put(key, mesh);
    }

    public static void clear() {
        MESHES.clear();
    }
}
