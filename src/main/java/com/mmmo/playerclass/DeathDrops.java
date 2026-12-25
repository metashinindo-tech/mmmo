package com.mmmo.playerclass;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 死んだ時に落とす物(依頼者の決定 2026-11-28「罰は 3 で」: 持っている未鑑定の装備の一部を落とす。着けている装備は落とさない。魂の点は廃止)。
 * 持ち物の欄(ホットバーを含む 36 枠。鎧の枠と左手は見ない)の未鑑定の装備を、1 つずつ CHANCE の割合で死んだ場所に落とす。
 * 落とした物は本人だけが 5 分の間拾える(loot/OwnDrops)。鑑定した装備・素材・ほかの物は落とさない。
 */
public final class DeathDrops {

    /** 未鑑定の装備 1 つを落とす割合(私の判断の初期値。平均で半分)。 */
    public static final double CHANCE = 0.5;

    private DeathDrops() {}

    /** 死んだ時: 未鑑定の装備の一部を落とす。落とした数を返す。 */
    public static int onDeath(ServerPlayer p) {
        if (com.mmmo.world.ModDimensions.isMemory(p.level()) || com.mmmo.world.ModDimensions.isRuins(p.level())) return 0;   // 燃える前の都は終わると入れなくなるので、落とさない(2026-12-24)
        List<ItemStack> lost = takeUnidentified(p.getInventory(), CHANCE, p.getRandom());
        for (ItemStack st : lost) {
            ItemEntity item = new ItemEntity(p.level(), p.getX(), p.getY() + 0.5, p.getZ(), st);
            com.mmmo.loot.OwnDrops.mark(item, p);
            item.setDefaultPickUpDelay();
            p.level().addFreshEntity(item);
        }
        if (!lost.isEmpty()) p.sendSystemMessage(Component.translatable("mmmo.death.dropped_unidentified", lost.size()));
        return lost.size();
    }

    /** 持ち物の欄(36 枠)から、未鑑定の装備を 1 つずつ chance の割合で取り出す。 */
    public static List<ItemStack> takeUnidentified(Inventory inv, double chance, RandomSource rnd) {
        List<ItemStack> out = new ArrayList<>();
        if (chance <= 0) return out;
        for (int s = 0; s < inv.items.size(); s++) {
            ItemStack st = inv.items.get(s);
            if (st.isEmpty() || !com.mmmo.loot.Gear.isGear(st) || !com.mmmo.loot.Gear.unidentified(st) || rnd.nextDouble() >= chance) continue;
            out.add(st.copy());
            inv.items.set(s, ItemStack.EMPTY);
        }
        // ポーチの中の未鑑定の装備も同じ割合で落とす(ポーチへ入れて逃れられないように。2026-12-07)
        java.util.List<ItemStack> held = new ArrayList<>(inv.items);
        held.addAll(inv.offhand);
        for (ItemStack pouch : held) {
            if (!(pouch.getItem() instanceof com.mmmo.pouch.PouchItem)) continue;
            List<ItemStack> items = com.mmmo.pouch.Pouches.contents(pouch);
            boolean took = false;
            for (int k = 0; k < items.size(); k++) {
                ItemStack st = items.get(k);
                if (st.isEmpty() || !com.mmmo.loot.Gear.isGear(st) || !com.mmmo.loot.Gear.unidentified(st) || rnd.nextDouble() >= chance) continue;
                out.add(st.copy());
                items.set(k, ItemStack.EMPTY);
                took = true;
            }
            if (took) com.mmmo.pouch.Pouches.store(pouch, items);
        }
        return out;
    }
}
