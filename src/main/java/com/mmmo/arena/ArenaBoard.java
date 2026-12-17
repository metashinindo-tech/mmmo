package com.mmmo.arena;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** 闘技場の週ごとの勝ち数の順位表(保存する。SavedData mmmo_arena、地上の世界)。週 = 現実の週(日本時間の日 ÷ 7)。週が変わった人の数は 0 から。 */
public final class ArenaBoard extends SavedData {

    public static final String NAME = "mmmo_arena";

    public record Row(String name, long week, int wins) {}

    private final Map<UUID, Row> rows = new HashMap<>();

    public ArenaBoard() {}

    public static ArenaBoard get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(ArenaBoard::new, ArenaBoard::load, null), NAME);
    }

    /** 勝ちを 1 つ足す。 */
    public void win(UUID id, String name, long week) {
        Row r = rows.get(id);
        rows.put(id, new Row(name, week, (r != null && r.week() == week ? r.wins() : 0) + 1));
        setDirty();
    }

    /** その週の上位 n 人(勝ち数の多い順、同じなら名前の順)。 */
    public List<Row> top(long week, int n) {
        List<Row> out = new ArrayList<>();
        for (Row r : rows.values()) if (r.week() == week && r.wins() > 0) out.add(r);
        out.sort(Comparator.comparingInt(Row::wins).reversed().thenComparing(Row::name));
        return out.size() > n ? out.subList(0, n) : out;
    }

    public static ArenaBoard load(CompoundTag tag, HolderLookup.Provider registries) {
        ArenaBoard out = new ArenaBoard();
        ListTag list = tag.getList("rows", Tag.TAG_COMPOUND);
        for (int k = 0; k < list.size(); k++) {
            CompoundTag t = list.getCompound(k);
            if (t.hasUUID("id")) out.rows.put(t.getUUID("id"), new Row(t.getString("name"), t.getLong("week"), t.getInt("wins")));
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Row> e : rows.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", e.getKey());
            t.putString("name", e.getValue().name());
            t.putLong("week", e.getValue().week());
            t.putInt("wins", e.getValue().wins());
            list.add(t);
        }
        tag.put("rows", list);
        return tag;
    }
}
