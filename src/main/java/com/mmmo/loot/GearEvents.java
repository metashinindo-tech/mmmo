package com.mmmo.loot;

import com.mmmo.Mmmo;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.items.IItemHandler;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.event.CurioChangeEvent;

/** 装備を替えた時に能力値を付け直す経路(利き手・防具枠 = バニラの通知、装飾品 = Curios の通知)。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class GearEvents {

    private GearEvents() {}

    /** 着けている防具と装飾品(武器は含まない)。 */
    public static List<ItemStack> worn(Player player) {
        List<ItemStack> out = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) out.add(player.getItemBySlot(slot));
        }
        CuriosApi.getCuriosInventory(player).ifPresent(h -> {
            IItemHandler curios = h.getEquippedCurios();
            for (int k = 0; k < curios.getSlots(); k++) out.add(curios.getStackInSlot(k));
        });
        return out;
    }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        // 利き手でない手: 作った盾(騎士の最大体力。2026-11-17)だけ数え直す
        if (event.getSlot() == EquipmentSlot.OFFHAND) {
            if (Gear.isShield(event.getFrom()) || Gear.isShield(event.getTo())) refresh(player);
            return;
        }
        if (Gear.isGear(event.getFrom()) || Gear.isGear(event.getTo())) refresh(player);
    }

    /** 能力値を付け直し、状態の頁の写し(ステータスの効果の量)も送り直す。 */
    private static void refresh(ServerPlayer player) {
        Progression.applyStats(player, false);
        Progression.sync(player);
    }

    @SubscribeEvent
    public static void onCurioChange(CurioChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (Gear.isGear(event.getFrom()) || Gear.isGear(event.getTo())) refresh(player);
    }
}
