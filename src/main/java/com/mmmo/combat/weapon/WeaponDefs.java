package com.mmmo.combat.weapon;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 武器の定義の一覧。ID はアイテムの ID(mmmo:sword など)。壊れたファイルは読み飛ばし、下の既定値へ戻す。 */
public final class WeaponDefs {

    public static final RpgJsonLoader<WeaponDef> LOADER = new RpgJsonLoader<>("weapons", WeaponDef.CODEC, defaults());

    private WeaponDefs() {}

    private static Map<ResourceLocation, WeaponDef> defaults() {
        Map<ResourceLocation, WeaponDef> m = new LinkedHashMap<>();
        m.put(Mmmo.id("sword"), WeaponDef.defaultOf(WeaponTypes.SWORD_CHARGE, WeaponTypes.SWORD_HEAVY));
        m.put(Mmmo.id("spear"), new WeaponDef(WeaponTypes.SPEAR_CHARGE, WeaponTypes.SPEAR_HEAVY, 4, 1.8F, 3.0F, java.util.Optional.empty()));
        m.put(Mmmo.id("dagger"), new WeaponDef(WeaponTypes.DAGGER_CHARGE, WeaponTypes.DAGGER_HEAVY, 4, 1.3F, 2.0F, java.util.Optional.empty()));
        m.put(Mmmo.id("bow"), new WeaponDef(WeaponTypes.BOW_CHARGE, WeaponTypes.BOW_HEAVY, 4, 0.6F, 2.4F, java.util.Optional.empty()));
        m.put(Mmmo.id("staff"), WeaponDef.meditationOf(WeaponTypes.STAFF_CHARGE, WeaponTypes.STAFF_HEAVY));
        return m;
    }

    /** 持っている物の武器の定義。武器でなければ null。 */
    @Nullable
    public static WeaponDef of(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof WeaponItem)) return null;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        // 製作の地域の武器は、種類の基礎アイテムの定義を使う
        ResourceLocation base = Mmmo.id(((WeaponItem) stack.getItem()).kind().id());
        WeaponDef own = LOADER.get(id);
        return own != null ? own : LOADER.getOr(base, LOADER.defaults().get(base));
    }
}
