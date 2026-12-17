package com.mmmo.mount;

import com.mmmo.core.registry.ModMenus;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 馬の画面の中身(依頼者の決定 2026-11-15: 名付け・鞍袋・餌・能力)。乗っている間のインベントリのキーか、そばでしゃがんで右クリックで開く。
 * 鞍袋と餌の枠は笛の記録(MountRecord)へ書く。点・★・餌の残りの秒は数の欄で配る(画面を開いている間に餌を食べても見える)。名前は MountRenamePayload。
 * 枠の並び: 鞍袋 0〜17、餌 18〜22、持ち物 23〜49、ホットバー 50〜58。並べる位置は画面(client/mount/MountScreen)と同じ。
 */
public class MountMenu extends AbstractContainerMenu {

    public static final int W = 176, H = 230, FEED_X = 26, FEED_Y = 76, BAG_X = 8, BAG_Y = 104, INV_Y = 148, HOTBAR_Y = 206;
    private static final int BAG_END = MountRules.BAG_SLOTS, FEED_END = BAG_END + MountRules.FEED_SLOTS, INV_END = FEED_END + 36;
    /** 数の欄: 点・★・餌の残りの秒(無ければ -1)。 */
    private static final int D_POINTS = 0, D_STAR = 1, D_FEED = 2;

    private final SimpleContainer bag = new SimpleContainer(MountRules.BAG_SLOTS), feed = new SimpleContainer(MountRules.FEED_SLOTS);
    private final ContainerData data = new SimpleContainerData(3);
    @Nullable
    private final ServerPlayer owner;
    @Nullable
    private final MountEntity mount;
    private MountRecord view;
    private boolean loading;

    /** サーバー。 */
    public MountMenu(int id, Inventory inv, ServerPlayer owner, MountEntity mount, MountRecord r) {
        super(ModMenus.MOUNT.get(), id);
        this.owner = owner;
        this.mount = mount;
        init(inv, r);
    }

    /** クライアント(開いた時の記録を読む)。 */
    public MountMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        super(ModMenus.MOUNT.get(), id);
        this.owner = null;
        this.mount = null;
        init(inv, MountRecord.STREAM_CODEC.decode(buf));
    }

    private void init(Inventory inv, MountRecord r) {
        view = r;
        reload(r);
        bag.addListener(this::changed);
        feed.addListener(this::changed);
        for (int k = 0; k < MountRules.BAG_SLOTS; k++) addSlot(new Slot(bag, k, BAG_X + (k % 9) * 18, BAG_Y + (k / 9) * 18));
        for (int k = 0; k < MountRules.FEED_SLOTS; k++) addSlot(new FeedSlot(feed, k, FEED_X + k * 18, FEED_Y));
        for (int r0 = 0; r0 < 3; r0++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r0 * 9 + 9, 8 + c * 18, INV_Y + r0 * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, HOTBAR_Y));
        data.set(D_POINTS, r.points());
        data.set(D_STAR, r.star());
        data.set(D_FEED, -1);
        addDataSlots(data);
    }

    /** 開く(持ち主だけ。笛を持っている時だけ)。 */
    public static boolean open(ServerPlayer p, MountEntity m) {
        if (!m.ownedBy(p)) return false;
        MountRecord r = Mounts.edit(p, m.mountId(), x -> x.fedUntil(Mounts.now(), Mounts::materialLevel));
        if (r == null) return false;
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new MountMenu(id, inv, p, m, r), Component.translatable("mmmo.mount.menu.title")),
                buf -> MountRecord.STREAM_CODEC.encode(buf, r));
        return true;
    }

    public UUID mountId() {
        return view.id();
    }

    /** 画面に出す記録(名前と鞍袋と餌は開いた時の物。点と★は数の欄)。 */
    public MountRecord view() {
        return view;
    }

    public int points() {
        return data.get(D_POINTS);
    }

    public int star() {
        return MountRules.clampStar(data.get(D_STAR));
    }

    public int level() {
        return MountRules.levelOf(points(), star());
    }

    /** 今の餌を食べ終えるまでの残りの秒(無ければ -1)。 */
    public int feedLeftSeconds() {
        return data.get(D_FEED);
    }

    /** 記録が変わった(餌を食べた・名前が付いた): 枠と表示を合わせる。 */
    public void reload(MountRecord r) {
        view = r;
        loading = true;
        List<ItemStack> b = r.bagItems(), f = r.feedItems();
        for (int k = 0; k < b.size(); k++) if (!ItemStack.matches(bag.getItem(k), b.get(k))) bag.setItem(k, b.get(k).copy());
        for (int k = 0; k < f.size(); k++) if (!ItemStack.matches(feed.getItem(k), f.get(k))) feed.setItem(k, f.get(k).copy());
        loading = false;
    }

    /** 枠が変わった(サーバー): 笛の記録へ書く。食べている餌が替わったら、食べ始めの時刻を今にする。 */
    private void changed(Container c) {
        if (loading || owner == null) return;
        List<ItemStack> b = items(bag), f = items(feed);
        MountRecord r = Mounts.edit(owner, view.id(), x -> {
            ItemStack oldHead = head(x.feedItems()), newHead = head(f);
            long start = newHead.isEmpty() ? 0 : x.feedStart() > 0 && ItemStack.matches(oldHead, newHead) ? x.feedStart() : Mounts.now();
            return x.withBag(b).withFeed(f, start);
        });
        if (r != null) view = r;
    }

    private static List<ItemStack> items(SimpleContainer c) {
        List<ItemStack> out = new ArrayList<>();
        for (int k = 0; k < c.getContainerSize(); k++) out.add(c.getItem(k).copy());
        return out;
    }

    private static ItemStack head(List<ItemStack> f) {
        for (ItemStack s : f) if (!s.isEmpty()) return s;
        return ItemStack.EMPTY;
    }

    @Override
    public void broadcastChanges() {
        if (owner != null) {
            data.set(D_POINTS, view.points());
            data.set(D_STAR, view.star());
            long left = view.feedLeft(Mounts.now());
            data.set(D_FEED, left < 0 ? -1 : (int) Math.min(Short.MAX_VALUE, (left + 999) / 1000));
        }
        super.broadcastChanges();
    }

    @Override
    public boolean stillValid(Player p) {
        if (owner == null) return true;
        return mount != null && mount.isAlive() && (mount.hasPassenger(p) || p.distanceTo(mount) <= Mounts.MENU_RANGE) && !Mounts.findWhistle(p, view.id()).isEmpty();
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack s = slot.getItem(), copy = s.copy();
        if (index < FEED_END) {
            if (!moveItemStackTo(s, FEED_END, INV_END, true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(s, 0, BAG_END, false)) return ItemStack.EMPTY;
        if (s.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    /** 餌の枠: 生産素材 1 つ(馬のレベルより高い素材は入らない)。 */
    private final class FeedSlot extends Slot {
        FeedSlot(Container c, int k, int x, int y) {
            super(c, k, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            // 素材の表はサーバーにだけある(離れたサーバーのクライアントでは判じず、サーバーが決める)
            if (com.mmmo.craft.Crafting.MATERIALS.all().isEmpty()) return true;
            int lv = Mounts.materialLevel(stack);
            return lv >= 0 && MountRules.canEat(lv, level());
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}
