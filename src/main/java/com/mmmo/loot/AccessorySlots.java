package com.mmmo.loot;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/** 持ち物の画面(client/ui/menu/InventoryBookScreen)の装飾品の枠。枠は Curios の物をそのまま使い、着け外しの判定はサーバー。 */
public final class AccessorySlots {

    /** 画面に出す枠の名前(この順)。 */
    public static final List<String> ORDER = List.of("ring", "necklace", "bracelet");

    /** Curios の枠 1 つ。 */
    public record Place(String slot, int index) {}

    private AccessorySlots() {}

    /** 本人の装飾品の枠(指輪・指輪・首飾り・腕輪)。 */
    public static List<Place> places(LivingEntity e) {
        List<Place> out = new ArrayList<>();
        CuriosApi.getCuriosInventory(e).ifPresent(h -> {
            for (String id : ORDER) h.getStacksHandler(id).ifPresent(s -> {
                for (int k = 0; k < s.getStacks().getSlots(); k++) out.add(new Place(id, k));
            });
        });
        return out;
    }

    public static ItemStack get(LivingEntity e, Place at) {
        IDynamicStackHandler s = stacks(e, at);
        return s == null ? ItemStack.EMPTY : s.getStackInSlot(at.index());
    }

    @javax.annotation.Nullable
    private static IDynamicStackHandler stacks(LivingEntity e, Place at) {
        IDynamicStackHandler s = ORDER.contains(at.slot()) ? CuriosApi.getCuriosInventory(e).flatMap(h -> h.getStacksHandler(at.slot())).map(h -> h.getStacks()).orElse(null) : null;
        return s == null || at.index() < 0 || at.index() >= s.getSlots() ? null : s;
    }

    /** 物 stack をその枠へ着けられるか。 */
    public static boolean fits(LivingEntity e, Place at, ItemStack stack) {
        SlotContext ctx = new SlotContext(at.slot(), e, at.index(), false, true);
        return !stack.isEmpty() && stacks(e, at) != null && CuriosApi.isStackValid(ctx, stack) && CuriosApi.getCurio(stack).map(c -> c.canEquip(ctx)).orElse(true);
    }

    private static boolean removable(LivingEntity e, Place at, ItemStack stack) {
        return stack.isEmpty() || CuriosApi.getCurio(stack).map(c -> c.canUnequip(new SlotContext(at.slot(), e, at.index(), false, true))).orElse(true);
    }

    /** 合図を受けた時(持ち物の画面を開いている時だけ)。 */
    public static void click(ServerPlayer p, AccessoryClickPayload c) {
        if (p.containerMenu != p.inventoryMenu || !p.isAlive() || p.isSpectator()) return;
        if (c.from() >= 0) equipFrom(p, c.from());
        else swap(p, new Place(c.slot(), c.index()), c.quick());
        p.inventoryMenu.broadcastChanges();
    }

    /** 手に持った物と入れ替える。quick なら持ち物へ外す。 */
    private static void swap(ServerPlayer p, Place at, boolean quick) {
        IDynamicStackHandler s = stacks(p, at);
        if (s == null) return;
        ItemStack worn = s.getStackInSlot(at.index()), held = p.inventoryMenu.getCarried();
        if (!removable(p, at, worn)) return;
        if (quick) {
            if (worn.isEmpty()) return;
            ItemStack rest = worn.copy();
            s.setStackInSlot(at.index(), ItemStack.EMPTY);
            if (!p.getInventory().add(rest)) s.setStackInSlot(at.index(), rest);   // 持ち物がいっぱい
            return;
        }
        if (held.isEmpty()) {
            if (worn.isEmpty()) return;
            s.setStackInSlot(at.index(), ItemStack.EMPTY);
            p.inventoryMenu.setCarried(worn);
            return;
        }
        if (!fits(p, at, held) || held.getCount() > 1 && !worn.isEmpty()) return;
        ItemStack one = held.split(1);
        s.setStackInSlot(at.index(), one);
        p.inventoryMenu.setCarried(worn.isEmpty() ? held : worn);
    }

    /** バニラの枠 from の装飾品を、空いている枠へ(空きが無ければ何もしない)。 */
    private static void equipFrom(ServerPlayer p, int from) {
        if (from >= p.inventoryMenu.slots.size()) return;
        Slot slot = p.inventoryMenu.getSlot(from);
        ItemStack stack = slot.getItem();
        if (slot.container != p.getInventory() || !slot.mayPickup(p)) return;
        Place at = free(p, stack);
        IDynamicStackHandler s = at == null ? null : stacks(p, at);
        if (s == null) return;
        s.setStackInSlot(at.index(), slot.remove(1));
        slot.setChanged();
    }

    /** 物を着けられる空いた枠。無ければ null。 */
    @javax.annotation.Nullable
    public static Place free(LivingEntity e, ItemStack stack) {
        if (stack.isEmpty()) return null;
        for (Place at : places(e)) if (get(e, at).isEmpty() && fits(e, at, stack)) return at;
        return null;
    }
}
