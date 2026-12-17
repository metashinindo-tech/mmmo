package com.mmmo.economy;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** 露天商の売れた品(地域ごと: 今の期間と、売れた品の番号)。期間が変われば空に戻る。 */
public final class PeddlerRecords extends SavedData {

    public static final String NAME = "mmmo_peddlers";

    private final Map<String, Long> period = new HashMap<>();
    private final Map<String, Set<Integer>> sold = new HashMap<>();

    public static PeddlerRecords get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(PeddlerRecords::new, PeddlerRecords::load, null), NAME);
    }

    /** 今の期間の売れた品(期間が変わっていれば空にする)。 */
    public Set<Integer> sold(String region, long now) {
        if (period.getOrDefault(region, -1L) != now) {
            period.put(region, now);
            sold.put(region, new HashSet<>());
            setDirty();
        }
        return sold.computeIfAbsent(region, k -> new HashSet<>());
    }

    public void markSold(String region, long now, int index) {
        sold(region, now).add(index);
        setDirty();
    }

    public void clear() {
        period.clear();
        sold.clear();
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag regions = new CompoundTag();
        for (Map.Entry<String, Long> e : period.entrySet()) {
            CompoundTag r = new CompoundTag();
            r.putLong("period", e.getValue());
            r.put("sold", new IntArrayTag(sold.getOrDefault(e.getKey(), Set.of()).stream().mapToInt(Integer::intValue).toArray()));
            regions.put(e.getKey(), r);
        }
        tag.put("regions", regions);
        return tag;
    }

    private static PeddlerRecords load(CompoundTag tag, HolderLookup.Provider registries) {
        PeddlerRecords out = new PeddlerRecords();
        CompoundTag regions = tag.getCompound("regions");
        for (String k : regions.getAllKeys()) {
            CompoundTag r = regions.getCompound(k);
            out.period.put(k, r.getLong("period"));
            Set<Integer> s = new HashSet<>();
            for (int i : r.getIntArray("sold")) s.add(i);
            out.sold.put(k, s);
        }
        return out;
    }
}
