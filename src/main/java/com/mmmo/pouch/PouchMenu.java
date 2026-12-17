package com.mmmo.pouch;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * ポーチの中身の画面(サーバー側)。型はバニラのチェスト(GENERIC_9x1〜3)なので、クライアントはバニラのチェストの画面で開く。枠の並びはバニラの ChestMenu と同じ。
 * 増やし技の防ぎ: 開いている間、そのポーチ自身は動かせない(枠を掴む・数字キーで入れ替える・投げる)。ポーチの中にポーチと中身を持つ箱は入らない。
 * 枠が変わるたびに中身をポーチへ書く(閉じる前に死んでも消えない)。持ち手からポーチが無くなったら閉じる。
 */
public class PouchMenu extends AbstractContainerMenu {

    /** 左手の数字キーの番号(バニラの SWAP の 40)。 */
    private static final int OFFHAND_BUTTON = 40;

    private final SimpleContainer box;
    private final ItemStack pouch;
    private final Inventory inv;
    private final int rows;
    /** ポーチが乗っている枠の番号(右手 = ホットバーの枠、左手 = -1)。 */
    private final int lockedSlot;
    /** ポーチがあるホットバーの番号(右手)。左手なら OFFHAND_BUTTON。 */
    private final int lockedButton;
    private boolean loading;

    public PouchMenu(int id, Inventory inv, ItemStack pouch, InteractionHand hand) {
        super(type(((PouchItem) pouch.getItem()).slots() / 9), id);
        this.inv = inv;
        this.pouch = pouch;
        this.rows = ((PouchItem) pouch.getItem()).slots() / 9;
        this.box = new SimpleContainer(rows * 9);
        List<ItemStack> items = Pouches.contents(pouch);
        loading = true;
        for (int k = 0; k < items.size(); k++) box.setItem(k, items.get(k).copy());
        loading = false;
        box.addListener(this::changed);
        for (int r = 0; r < rows; r++) for (int c = 0; c < 9; c++) addSlot(new BoxSlot(box, c + r * 9, 8 + c * 18, 18 + r * 18));
        int dy = (rows - 4) * 18;
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, 103 + r * 18 + dy));
        int held = hand == InteractionHand.MAIN_HAND ? inv.selected : -1;
        for (int c = 0; c < 9; c++) addSlot(c == held ? new LockedSlot(inv, c, 8 + c * 18, 161 + dy) : new Slot(inv, c, 8 + c * 18, 161 + dy));
        this.lockedSlot = held < 0 ? -1 : rows * 9 + 27 + held;
        this.lockedButton = held < 0 ? OFFHAND_BUTTON : held;
    }

    private static MenuType<?> type(int rows) {
        return switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            default -> MenuType.GENERIC_9x3;
        };
    }

    /** 手に持ったポーチを開く。開けたら true。 */
    public static boolean open(ServerPlayer p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (!(s.getItem() instanceof PouchItem)) return false;
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new PouchMenu(id, inv, s, hand), s.getHoverName()));
        return true;
    }

    /** 開いているポーチ(テスト用)。 */
    public ItemStack pouch() {
        return pouch;
    }

    public Container box() {
        return box;
    }

    private void changed(Container c) {
        if (loading) return;
        List<ItemStack> items = new ArrayList<>();
        for (int k = 0; k < box.getContainerSize(); k++) items.add(box.getItem(k).copy());
        Pouches.store(pouch, items);
    }

    /** ポーチがまだ持ち手にあるか(同じ物)。 */
    private boolean held() {
        ItemStack now = lockedButton == OFFHAND_BUTTON ? inv.player.getOffhandItem() : inv.getItem(lockedButton);
        return now == pouch;
    }

    @Override
    public boolean stillValid(Player p) {
        return p.isAlive() && held();
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player p) {
        if (slotId >= 0 && slotId == lockedSlot) return;
        if (type == ClickType.SWAP && button == lockedButton) return;
        super.clicked(slotId, button, type, p);
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(p)) return ItemStack.EMPTY;
        ItemStack s = slot.getItem(), copy = s.copy();
        int boxEnd = rows * 9;
        if (index < boxEnd) {
            if (!moveItemStackTo(s, boxEnd, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(s, 0, boxEnd, false)) return ItemStack.EMPTY;
        if (s.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    /** ポーチの中の枠: ポーチと中身を持つ箱は入らない。 */
    private static final class BoxSlot extends Slot {
        BoxSlot(Container c, int k, int x, int y) {
            super(c, k, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !Pouches.refused(stack);
        }
    }

    /** 開いているポーチ自身の枠: 動かせない。 */
    private static final class LockedSlot extends Slot {
        LockedSlot(Container c, int k, int x, int y) {
            super(c, k, x, y);
        }

        @Override
        public boolean mayPickup(Player p) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
