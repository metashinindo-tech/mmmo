package com.mmmo.economy.trade;

import com.mmmo.core.registry.ModMenus;
import javax.annotation.Nullable;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 取引の画面の中身(economy/trade/Trade)。枠の並び: 自分の出す物 0〜8、相手の出す物 9〜17(見るだけ)、持ち物 18〜44、ホットバー 45〜53。
 * 枠は取引の中身の入れ物そのもの(自分の枠に置く = 持ち物から取引へ移す)。並べる位置は画面(client/ui/TradeScreen)と同じ。
 */
public class TradeMenu extends AbstractContainerMenu {

    public static final int W = 176, H = 224, MINE_X = 8, THEIRS_X = 116, GRID_Y = 18, INV_Y = 142, HOTBAR_Y = 200;
    private static final int MINE_END = Trade.SLOTS, THEIRS_END = MINE_END + Trade.SLOTS, INV_END = THEIRS_END + 36;

    @Nullable
    private final Trade.Session session;
    @Nullable
    private final ServerPlayer owner;
    /** 相手の名前(画面の見出し)。 */
    private final String partner;

    /** サーバー。 */
    public TradeMenu(int id, Inventory inv, Trade.Session session, ServerPlayer owner) {
        super(ModMenus.TRADE.get(), id);
        this.session = session;
        this.owner = owner;
        this.partner = session.other(owner).player.getGameProfile().getName();
        init(inv, session.of(owner).offer, session.other(owner).offer);
    }

    /** クライアント。 */
    public TradeMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        super(ModMenus.TRADE.get(), id);
        this.session = null;
        this.owner = null;
        this.partner = buf.readUtf();
        init(inv, new SimpleContainer(Trade.SLOTS), new SimpleContainer(Trade.SLOTS));
    }

    private void init(Inventory inv, Container mine, Container theirs) {
        for (int k = 0; k < Trade.SLOTS; k++) addSlot(new OfferSlot(mine, k, MINE_X + (k % 3) * 18, GRID_Y + (k / 3) * 18));
        for (int k = 0; k < Trade.SLOTS; k++) addSlot(new ViewSlot(theirs, k, THEIRS_X + (k % 3) * 18, GRID_Y + (k / 3) * 18));
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, INV_Y + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, HOTBAR_Y));
    }

    @Nullable
    public Trade.Session session() {
        return session;
    }

    public String partner() {
        return partner;
    }

    @Override
    public boolean stillValid(Player p) {
        if (session == null || owner == null) return true;
        ServerPlayer other = session.other(owner).player;
        return !session.done() && !other.isRemoved() && other.level() == owner.level();   // 距離の制限は無し(2026-11-26)
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        if (session != null && owner != null && !session.done()) Trade.closed(owner, session);
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || index >= MINE_END && index < THEIRS_END) return ItemStack.EMPTY;
        ItemStack s = slot.getItem(), copy = s.copy();
        if (index < MINE_END) {
            if (!moveItemStackTo(s, THEIRS_END, INV_END, true)) return ItemStack.EMPTY;
        } else {
            if (!Trade.tradable(s) || !moveItemStackTo(s, 0, MINE_END, false)) return ItemStack.EMPTY;
        }
        if (s.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    /** 自分の出す物の枠(デザリアの武器は置けない)。 */
    private static final class OfferSlot extends Slot {
        OfferSlot(Container c, int k, int x, int y) {
            super(c, k, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return Trade.tradable(stack);
        }
    }

    /** 相手の出す物の枠(見るだけ)。 */
    private static final class ViewSlot extends Slot {
        ViewSlot(Container c, int k, int x, int y) {
            super(c, k, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player p) {
            return false;
        }
    }
}
