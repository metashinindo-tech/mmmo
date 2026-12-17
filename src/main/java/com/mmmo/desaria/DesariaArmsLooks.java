package com.mmmo.desaria;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * デザリア武具型の武器の見た目の割り当て(依頼者の指示 2026-11-22: 他の人と被らないように。「とりあえず 5 人までは被らないならそれでいい」)。
 * 武器の種類ごとに、持ち主 → 候補の番号(DesariaLooks の候補の並び)を世界に記録する。初めての人には、まだ誰も持っていない番号から乱数で 1 つ
 * (杖は願いの杖が空いていればそれ)。全部埋まっていれば乱数(被る)。一度決まった番号はその人のまま。
 */
public final class DesariaArmsLooks extends SavedData {

    private static final String NAME = Mmmo.MOD_ID + "_desaria_arms_looks";
    /** 武器の種類 → 持ち主 → 番号。 */
    private final Map<String, Map<UUID, Integer>> taken = new HashMap<>();

    public static DesariaArmsLooks get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(DesariaArmsLooks::new, DesariaArmsLooks::load, null), NAME);
    }

    /** 武器 stack の種類で、p の見た目の番号を返す(無ければ割り当てる)。候補の無い種類は -1。 */
    public static int assign(ServerPlayer p, ItemStack stack) {
        String kind = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return get(p.server).assign(p.getUUID(), kind, preferred(p, kind), p.getRandom());
    }

    /** 先に選ぶ番号(杖 = 願いの杖。ほかは無し = -1)。 */
    private static int preferred(ServerPlayer p, String kind) {
        return kind.equals("staff") ? DesariaLooks.staffIndex(Desarias.get(p).wish()) : -1;
    }

    public int assign(UUID owner, String kind, int preferred, net.minecraft.util.RandomSource rnd) {
        int size = DesariaLooks.poolSize(kind);
        if (size <= 0) return -1;
        Map<UUID, Integer> m = taken.computeIfAbsent(kind, k -> new HashMap<>());
        Integer have = m.get(owner);
        if (have != null && have >= 0 && have < size) return have;
        Set<Integer> used = new HashSet<>(m.values());
        int pick;
        if (preferred >= 0 && preferred < size && !used.contains(preferred)) {
            pick = preferred;
        } else {
            List<Integer> free = new ArrayList<>();
            for (int i = 0; i < size; i++) if (!used.contains(i)) free.add(i);
            pick = free.isEmpty() ? (preferred >= 0 && preferred < size ? preferred : rnd.nextInt(size)) : free.get(rnd.nextInt(free.size()));
        }
        m.put(owner, pick);
        setDirty();
        return pick;
    }

    /** 確認用: その種類で番号を持っている人の数。 */
    public int count(String kind) {
        return taken.getOrDefault(kind, Map.of()).size();
    }

    /** 確認用: 記録を消す(テスト)。 */
    public void forget(UUID owner) {
        for (Map<UUID, Integer> m : taken.values()) m.remove(owner);
        setDirty();
    }

    private static DesariaArmsLooks load(CompoundTag tag, HolderLookup.Provider registries) {
        DesariaArmsLooks d = new DesariaArmsLooks();
        for (String kind : tag.getAllKeys()) {
            CompoundTag k = tag.getCompound(kind);
            Map<UUID, Integer> m = new HashMap<>();
            for (String id : k.getAllKeys()) {
                try {
                    m.put(UUID.fromString(id), k.getInt(id));
                } catch (IllegalArgumentException ignored) {
                    // 壊れた行は読み飛ばす
                }
            }
            d.taken.put(kind, m);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        taken.forEach((kind, m) -> {
            CompoundTag k = new CompoundTag();
            m.forEach((id, i) -> k.putInt(id.toString(), i));
            tag.put(kind, k);
        });
        return tag;
    }
}
