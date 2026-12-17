package com.mmmo.economy;

import com.mmmo.core.registry.ModAttachments;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;

/**
 * 倉庫(銀行。預金は無く、個人の保管だけ。クランの共有枠は P2b)。プレイヤーごとに 54 枠(添付データ mmmo:storage。死んでも残る)。
 * 画面はバニラのチェスト(6 段)。銀行員との会話(行い bank)で開く。
 */
public final class Storage extends SimpleContainer {

    /** 枠の数(チェスト 6 段)。 */
    public static final int SIZE = 54;

    public Storage() {
        super(SIZE);
    }

    /** 開く。 */
    public static void open(ServerPlayer player) {
        Storage storage = player.getData(ModAttachments.STORAGE);
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> ChestMenu.sixRows(id, inv, storage), Component.translatable("mmmo.storage.title")));
    }

    /** 保存の形: 空でない枠だけを、枠の番号つきで書く。 */
    public static final IAttachmentSerializer<ListTag, Storage> SERIALIZER = new IAttachmentSerializer<>() {
        @Override
        public Storage read(IAttachmentHolder holder, ListTag list, HolderLookup.Provider provider) {
            Storage s = new Storage();
            for (int k = 0; k < list.size(); k++) {
                CompoundTag tag = list.getCompound(k);
                int slot = tag.getByte("Slot") & 255;
                if (slot < SIZE) s.setItem(slot, ItemStack.parse(provider, tag).orElse(ItemStack.EMPTY));
            }
            return s;
        }

        @Override
        public ListTag write(Storage s, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            for (int slot = 0; slot < SIZE; slot++) {
                ItemStack stack = s.getItem(slot);
                if (stack.isEmpty()) continue;
                CompoundTag tag = new CompoundTag();
                tag.putByte("Slot", (byte) slot);
                Tag saved = stack.save(provider, tag);
                list.add(saved);
            }
            return list.isEmpty() ? null : list;
        }
    };
}
