package com.mmmo.house;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.network.PacketDistributor;
import top.theillusivec4.curios.api.CuriosApi;

/**
 * 装備の組み替え台(依頼者の決定 2026-11-16: 3 組・武器と防具と装飾品)。台の中に 3 組しまっておき、「着替える」で今の装備とその組を入れ替える
 * (物は台の中に入る。写しは作らない)。1 組 = 利き手(選んでいる枠)・防具 4・装飾品の枠(Curios の着けている枠の順)。
 */
public final class Loadouts {

    public static final int SETS = 3, ARMOR = 4, CURIOS = 12, SET_SIZE = 1 + ARMOR + CURIOS;
    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private Loadouts() {}

    /** 今の装備と台の set 番目の組を入れ替える。 */
    public static boolean swap(ServerPlayer p, LoadoutStandEntity be, int set) {
        if (set < 0 || set >= SETS) return false;
        List<ItemStack> stored = be.set(set);
        List<ItemStack> worn = new ArrayList<>(SET_SIZE);
        // 利き手
        int hand = p.getInventory().selected;
        worn.add(p.getInventory().getItem(hand));
        p.getInventory().setItem(hand, stored.get(0));
        // 防具
        for (int k = 0; k < ARMOR; k++) {
            worn.add(p.getItemBySlot(ARMOR_SLOTS[k]));
            p.setItemSlot(ARMOR_SLOTS[k], stored.get(1 + k));
        }
        // 装飾品(Curios の着けている枠の順。数が合わない分は持ち物へ)
        IItemHandlerModifiable curios = CuriosApi.getCuriosInventory(p).map(h -> h.getEquippedCurios()).orElse(null);
        int n = curios == null ? 0 : Math.min(CURIOS, curios.getSlots());
        for (int k = 0; k < CURIOS; k++) {
            if (k < n) {
                worn.add(curios.getStackInSlot(k));
                curios.setStackInSlot(k, stored.get(1 + ARMOR + k));
            } else {
                worn.add(ItemStack.EMPTY);
                ItemStack extra = stored.get(1 + ARMOR + k);
                if (!extra.isEmpty()) Mail.give(p, extra);
            }
        }
        be.put(set, worn);
        com.mmmo.playerclass.Progression.applyStats(p, false);
        return true;
    }

    public static void sendState(ServerPlayer p, LoadoutStandEntity be) {
        List<ItemStack> all = new ArrayList<>();
        for (int s = 0; s < SETS; s++) all.addAll(be.set(s));
        PacketDistributor.sendToPlayer(p, new LoadoutStatePayload(be.getBlockPos(), all));
    }

    /** 画面の合図(着替える)。台の近くで、触れる時だけ。 */
    public static void act(ServerPlayer p, BlockPos pos, int set) {
        if (p.blockPosition().distSqr(pos) > 64 || !(p.level().getBlockEntity(pos) instanceof LoadoutStandEntity be) || !HouseRules.canTouch(p, pos)) return;
        if (swap(p, be, set)) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.loadout.swapped", set + 1), true);
            p.level().playSound(null, pos, net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_IRON.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1F, 1F);
        }
        sendState(p, be);
    }
}
