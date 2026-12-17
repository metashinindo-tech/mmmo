package com.mmmo.world.event;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** 情勢イベントの残る結果: 異変の育ち(0 = 平常、1 = 侵食、2 = 異変の主)。依頼者の決定 2026-11-14。 */
public final class EventRecords extends SavedData {

    public static final String NAME = "mmmo_events";

    private final Map<String, Integer> growth = new HashMap<>();

    public static EventRecords get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(EventRecords::new, EventRecords::load, null), NAME);
    }

    public int growth(String id) {
        return growth.getOrDefault(id, 0);
    }

    public void setGrowth(String id, int value) {
        if (value <= 0) growth.remove(id);
        else growth.put(id, value);
        setDirty();
    }

    public void clear() {
        growth.clear();
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag g = new CompoundTag();
        growth.forEach(g::putInt);
        tag.put("growth", g);
        return tag;
    }

    private static EventRecords load(CompoundTag tag, HolderLookup.Provider registries) {
        EventRecords r = new EventRecords();
        CompoundTag g = tag.getCompound("growth");
        for (String k : g.getAllKeys()) r.growth.put(k, g.getInt(k));
        return r;
    }
}
