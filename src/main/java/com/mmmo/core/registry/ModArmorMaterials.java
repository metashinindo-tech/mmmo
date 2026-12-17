package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 防具の素材。本作の防具は守りの値を持たない(能力値は Progression)。見た目だけバニラの防具を借りる(GearArmorItem.getArmorTexture)。 */
public final class ModArmorMaterials {

    public static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Mmmo.MOD_ID);

    /** 層は革と同じ 2 枚(下地 = 染める層、上 = 革の飾り)。下地以外のレア度では 2 枚とも同じ絵になる。 */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> GEAR = MATERIALS.register("gear", () -> {
        EnumMap<ArmorItem.Type, Integer> defense = new EnumMap<>(ArmorItem.Type.class);
        for (ArmorItem.Type t : ArmorItem.Type.values()) defense.put(t, 0);
        return new ArmorMaterial(defense, 0, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.EMPTY,
                List.of(new ArmorMaterial.Layer(Mmmo.id("gear"), "", true), new ArmorMaterial.Layer(Mmmo.id("gear"), "_overlay", false)), 0F, 0F);
    });

    private ModArmorMaterials() {}
}
