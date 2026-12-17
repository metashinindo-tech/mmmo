package com.mmmo.desaria;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 決まり破りの台帳(サーバーの保存データ mmmo_desaria_breaks)。同じ組み合わせ(型/決まり破り/きっかけ/契約)はサーバーに 1 人だけ(依頼者の決定 2026-11-18)。
 * 組み合わせ → 持ち主。1 人が持つのは 1 つ(取り直すと前の物は空く)。
 */
public final class BreakBook extends SavedData {

    private static final String NAME = "mmmo_desaria_breaks";
    private final Map<String, UUID> taken = new HashMap<>();

    public static BreakBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(BreakBook::new, BreakBook::load, null), NAME);
    }

    /** その組み合わせを who が持てるか(空いているか、もう本人の物)。 */
    public boolean free(String key, UUID who) {
        UUID owner = taken.get(key);
        return owner == null || owner.equals(who);
    }

    public void claim(String key, UUID who) {
        taken.values().removeIf(who::equals);
        taken.put(key, who);
        setDirty();
    }

    public void release(UUID who) {
        if (taken.values().removeIf(who::equals)) setDirty();
    }

    public int size() {
        return taken.size();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        taken.forEach((key, owner) -> {
            CompoundTag e = new CompoundTag();
            e.putString("key", key);
            e.putUUID("owner", owner);
            list.add(e);
        });
        tag.put("taken", list);
        return tag;
    }

    private static BreakBook load(CompoundTag tag, HolderLookup.Provider registries) {
        BreakBook book = new BreakBook();
        for (Tag t : tag.getList("taken", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            if (e.hasUUID("owner")) book.taken.put(e.getString("key"), e.getUUID("owner"));
        }
        return book;
    }
}
