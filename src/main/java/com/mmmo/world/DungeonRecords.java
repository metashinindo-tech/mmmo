package com.mmmo.world;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * ダンジョンの記録(サーバーに1つ。地上の世界のデータに保存)。人ごとの再挑戦できる時刻と、初回の報酬を受け取ったか。
 * 時刻は地上の世界のゲーム時刻。
 */
public final class DungeonRecords extends SavedData {

    public static final String NAME = "mmmo_dungeon";
    public static final int VERSION = 1;

    /** ダンジョン → 人 → 再挑戦できる時刻。 */
    private final Map<String, Map<UUID, Long>> readyAt = new HashMap<>();
    /** ダンジョン → 初回の報酬を受け取った人。 */
    private final Map<String, Set<UUID>> rewarded = new HashMap<>();

    public static DungeonRecords get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(DungeonRecords::new, DungeonRecords::load, null), NAME);
    }

    public long readyAt(String dungeon, UUID player) {
        return readyAt.getOrDefault(dungeon, Map.of()).getOrDefault(player, 0L);
    }

    public void setReadyAt(String dungeon, UUID player, long time) {
        readyAt.computeIfAbsent(dungeon, k -> new HashMap<>()).put(player, time);
        setDirty();
    }

    public boolean rewarded(String dungeon, UUID player) {
        return rewarded.getOrDefault(dungeon, Set.of()).contains(player);
    }

    public void markRewarded(String dungeon, UUID player) {
        rewarded.computeIfAbsent(dungeon, k -> new HashSet<>()).add(player);
        setDirty();
    }

    /** テスト用: その人の記録を消す。 */
    public void forget(String dungeon, UUID player) {
        readyAt.getOrDefault(dungeon, new HashMap<>()).remove(player);
        rewarded.getOrDefault(dungeon, new HashSet<>()).remove(player);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("version", VERSION);
        CompoundTag all = new CompoundTag();
        Set<String> names = new HashSet<>(readyAt.keySet());
        names.addAll(rewarded.keySet());
        for (String d : names) {
            CompoundTag one = new CompoundTag();
            CompoundTag ready = new CompoundTag();
            readyAt.getOrDefault(d, Map.of()).forEach((u, t) -> ready.putLong(u.toString(), t));
            one.put("ready", ready);
            ListTag got = new ListTag();
            for (UUID u : rewarded.getOrDefault(d, Set.of())) got.add(StringTag.valueOf(u.toString()));
            one.put("rewarded", got);
            all.put(d, one);
        }
        tag.put("dungeons", all);
        return tag;
    }

    private static DungeonRecords load(CompoundTag tag, HolderLookup.Provider registries) {
        DungeonRecords r = new DungeonRecords();
        CompoundTag all = tag.getCompound("dungeons");
        for (String d : all.getAllKeys()) {
            CompoundTag one = all.getCompound(d);
            CompoundTag ready = one.getCompound("ready");
            for (String u : ready.getAllKeys()) {
                try {
                    r.readyAt.computeIfAbsent(d, k -> new HashMap<>()).put(UUID.fromString(u), ready.getLong(u));
                } catch (IllegalArgumentException ignored) {
                    // 壊れた行は読み飛ばす
                }
            }
            for (Tag t : one.getList("rewarded", Tag.TAG_STRING)) {
                try {
                    r.rewarded.computeIfAbsent(d, k -> new HashSet<>()).add(UUID.fromString(t.getAsString()));
                } catch (IllegalArgumentException ignored) {
                    // 壊れた行は読み飛ばす
                }
            }
        }
        return r;
    }
}
