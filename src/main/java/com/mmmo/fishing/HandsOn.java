package com.mmmo.fishing;

import java.util.Collection;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Hands-On Fishing(任意。依頼者の決定 2026-12-13: 釣りは Stardew Fishing から Hands-On Fishing へ)との繋ぎ。相手のクラスは読まない。
 * 部品の ID・付いた印(custom_data の handson_fishing)・データ部品(handson_fishing:rod_tackle など)だけを見る。
 * <ul>
 *   <li>釣った時: Hands-On は他の MOD に「釣った」の出来事を送らない。バニラの「釣り竿で釣った」の進捗の合図だけは出すので、
 *       そこ(client/mixin/FishingHookedTriggerMixin)から {@link #landed} を呼ぶ。</li>
 *   <li>魚の★: Hands-On が重さで付ける★1〜5 を本作の★1〜3 に読み替える(★1〜2 → ★1、★3〜4 → ★2、★5 → ★3。主はいつも★3)。</li>
 * </ul>
 */
public final class HandsOn {

    public static final String MOD = "handson_fishing";
    public static final ResourceLocation ROD = ResourceLocation.fromNamespaceAndPath(MOD, "rod");
    /** 竿の部品(針・餌・糸・浮きの 4 枠)。 */
    public static final ResourceLocation TACKLE = ResourceLocation.fromNamespaceAndPath(MOD, "rod_tackle");
    /** 竿の素体の材(wooden・iron・gold・diamond・neptunium)。 */
    public static final ResourceLocation MATERIAL = ResourceLocation.fromNamespaceAndPath(MOD, "rod_material");
    /** 部品の枠の並び(Hands-On の RodTackle と同じ)。 */
    public static final int HOOK = 0, BAIT = 1, LINE = 2, BOBBER = 3;
    /** Hands-On の★の上限と、本作の★2・★3 になる区切り。 */
    public static final int MAX_STARS = 5, STAR2_FROM = 3, STAR3_FROM = 5;

    private HandsOn() {}

    public static boolean isRod(ItemStack s) {
        return !s.isEmpty() && ROD.equals(BuiltInRegistries.ITEM.getKey(s.getItem()));
    }

    /** Hands-On が釣った魚に付けた★(1〜5)。付いていなければ 0。 */
    public static int stars(ItemStack fish) {
        CustomData d = fish.get(DataComponents.CUSTOM_DATA);
        if (d == null) return 0;
        CompoundTag own = d.copyTag().getCompound(MOD);
        return own.getInt("stars");
    }

    /** Hands-On の★ → 本作の★(1〜3)。 */
    public static int tier(int stars, boolean lord) {
        if (lord || stars >= STAR3_FROM) return 3;
        return stars >= STAR2_FROM ? 2 : 1;
    }

    /** 竿の部品の枠の中身(無ければ空)。 */
    public static ItemStack tackle(ItemStack rod, int slot) {
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(TACKLE);
        if (type == null) return ItemStack.EMPTY;
        if (!(rod.get(type) instanceof ItemContainerContents c)) return ItemStack.EMPTY;
        return slot < c.getSlots() ? c.getStackInSlot(slot) : ItemStack.EMPTY;
    }

    /**
     * Hands-On の竿で釣り上げた(手に入る前。stacks はそのまま入る物なので、ここで★を付ける)。
     * 釣った地域の主なら★3。記録と経験は今まで通り {@link Fishing#onCatch}。
     */
    public static void landed(ServerPlayer p, ItemStack rod, Collection<ItemStack> stacks) {
        if (!isRod(rod)) return;
        Tackle.Charm charm = Tackle.charmOn(rod);
        for (ItemStack s : stacks) {
            if (s.isEmpty()) continue;
            boolean crate = s.is(com.mmmo.core.registry.ModItems.FISHING_CRATE.get());
            if (s.is(ItemTags.FISHES)) {
                String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
                String region = Fishing.regionOf(id);
                FishRegionDef def = region == null ? null : Fishing.region(region);
                com.mmmo.craft.Crafting.withTier(s, tier(stars(s), def != null && def.lord().equals(id)));
            }
            if (crate && charm != null && charm.vel() > 0) Fishing.setCrateBonus(s, charm.vel());
            int got = Fishing.onCatch(p, s);
            if (charm == null) continue;
            // 本作の浮き: 釣りの経験の上乗せ、釣るたびに地域の木箱がもう 1 つ(依頼者の決定 2026-12-13)
            int bonus = (int) Math.round(got * charm.exp());
            if (bonus > 0) Fishing.addExp(p, bonus);
            if (!crate && charm.crate() > 0 && p.getRandom().nextDouble() < charm.crate()) {
                String region = Fishing.regionAt(p.getX(), p.getZ());
                ItemStack extra = Fishing.crate(region == null ? "riefe" : region);
                if (charm.vel() > 0) Fishing.setCrateBonus(extra, charm.vel());
                Fishing.onCatch(p, extra);
                if (!p.getInventory().add(extra)) p.drop(extra, false);
            }
        }
    }
}
