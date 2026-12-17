package com.mmmo.economy;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;

/**
 * 倉庫の買い足した頁(依頼者の指示 2026-11-15: 倉庫の枠の拡張。Wynncraft の銀行の頁に倣う)。1 頁目は今までの倉庫(Storage・ModAttachments.STORAGE)、
 * ここは 2 頁目から(1 頁 54 枠、最大 MAX 頁)。値段は Bank.pagePrice。
 */
public final class StoragePages {

    /** 買い足せる頁の数(1 頁目と合わせて 5 頁 = 270 枠)。 */
    public static final int MAX = 4;

    private int bought;
    private final Storage[] pages = new Storage[MAX];

    public StoragePages() {
        for (int k = 0; k < MAX; k++) pages[k] = new Storage();
    }

    /** 買い足した頁の数(0〜MAX)。 */
    public int bought() {
        return bought;
    }

    public void setBought(int n) {
        bought = Math.max(0, Math.min(MAX, n));
    }

    /** 買い足した頁 k(0 = 2 頁目)。 */
    public Storage page(int k) {
        return pages[k];
    }

    public static final IAttachmentSerializer<CompoundTag, StoragePages> SERIALIZER = new IAttachmentSerializer<>() {
        @Override
        public StoragePages read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            StoragePages s = new StoragePages();
            s.setBought(tag.getInt("Bought"));
            for (int k = 0; k < MAX; k++) {
                if (!tag.contains("P" + k, Tag.TAG_LIST)) continue;
                Storage page = Storage.SERIALIZER.read(holder, tag.getList("P" + k, Tag.TAG_COMPOUND), provider);
                for (int slot = 0; slot < Storage.SIZE; slot++) s.pages[k].setItem(slot, page.getItem(slot));
            }
            return s;
        }

        @Override
        public CompoundTag write(StoragePages s, HolderLookup.Provider provider) {
            if (s.bought == 0) return null;
            CompoundTag tag = new CompoundTag();
            tag.putInt("Bought", s.bought);
            for (int k = 0; k < MAX; k++) {
                ListTag list = Storage.SERIALIZER.write(s.pages[k], provider);
                if (list != null) tag.put("P" + k, list);
            }
            return tag;
        }
    };
}
