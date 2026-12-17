package com.mmmo.world;

import com.mmmo.party.Clans;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 砦の記録(攻城戦。サーバーに 1 つ、地上の世界のデータに保存。依頼者の決定 2026-11-23)。
 * - 持ち主: 砦 → クランと落とした時刻(現実の時刻)。1 クランが持てる砦は 1 つ(新しく落とすと前の砦は手放す)。
 *   持ち主のクランが無くなった砦は持ち主なしに戻る(読む時に確かめる)。Clans.Clan の forts と home の欄は使わない(正はここ)。
 * - 見つけた砦: 人 → 砦(攻められるのは、その人が見つけた砦だけ)。
 * - 直す砦: 攻城戦で壁が壊れたまま、まだ直していない砦(区画が読み込まれた時に直す。サーバーが止まっても残る)。
 * - 写し: 攻城戦の前の城壁・塔・城門の形(持ち主が飾った形)。直す時はこれへ戻す(無ければ地形の形 WorldShape)。
 */
public final class Forts extends SavedData {

    public static final String NAME = "mmmo_forts";
    public static final int VERSION = 1;
    /** 落としてから取り返されない長さ(現実の 1 日。依頼者の決定 2026-11-23)。 */
    public static final long PROTECT_MS = 24L * 3600 * 1000;
    /** 見つける距離(砦の真ん中から横に。城壁の外側から 16 ブロック)。 */
    public static final int FIND_RANGE = FortLayout.HALF + 16;
    /** 飾れる高さ(砦の地面 y から上へ。塔より高く積める。依頼者の指示 2026-11-23: 中庭だけでなく砦そのものも)。 */
    public static final int DECOR_H = 24;
    /** 転移の行き先の名前(自分のクランの砦)。 */
    public static final String HOME_ID = "clan_fort";
    /** 復活と転移で着く所(門の向きを北に揃えた座標。旗の台の奥)。 */
    public static final int HOME_LX = 0, HOME_LZ = FortLayout.KEEP_Z0 - 5;   // 本丸の戸口の前の広場(2026-11-24 に本丸が真ん中へ)

    public record Owner(UUID clan, long since) {}

    private final Map<String, Owner> owners = new LinkedHashMap<>();
    private final Map<UUID, Set<String>> found = new HashMap<>();
    private final Set<String> broken = new LinkedHashSet<>();
    private final Map<String, CompoundTag> snaps = new HashMap<>();
    /** 攻城戦で壊れた砦の周りの地面(砦の外。終わった後に地形の形へ戻す。2026-11-24)。 */
    private final Map<String, Set<Long>> scars = new HashMap<>();

    public static Forts get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Forts::new, Forts::load, null), NAME);
    }

    // ---- 持ち主

    /** 持ち主の記録(クランが無くなっていれば null)。 */
    @Nullable
    public Owner owner(Clans clans, String fort) {
        Owner o = owners.get(fort);
        return o == null || clans.byId(o.clan()) == null ? null : o;
    }

    @Nullable
    public Clans.Clan ownerClan(Clans clans, String fort) {
        Owner o = owner(clans, fort);
        return o == null ? null : clans.byId(o.clan());
    }

    /** そのクランの砦(無ければ null)。 */
    @Nullable
    public String fortOf(UUID clan) {
        for (Map.Entry<String, Owner> e : owners.entrySet()) if (e.getValue().clan().equals(clan)) return e.getKey();
        return null;
    }

    /** 持ち主にする(そのクランの前の砦は手放す)。 */
    public void setOwner(String fort, UUID clan, long nowMs) {
        owners.values().removeIf(o -> o.clan().equals(clan));
        owners.put(fort, new Owner(clan, nowMs));
        setDirty();
    }

    public void release(String fort) {
        if (owners.remove(fort) != null) setDirty();
    }

    /** 取り返されない期間の残り(ミリ秒。0 = 攻められる)。 */
    public long protectLeft(Clans clans, String fort, long nowMs) {
        Owner o = owner(clans, fort);
        return o == null ? 0 : Math.max(0, o.since() + PROTECT_MS - nowMs);
    }

    // ---- 見つけた砦

    public boolean found(UUID player, String fort) {
        return found.getOrDefault(player, Set.of()).contains(fort);
    }

    /** 見つけたことにする。新しく記録したら true。 */
    public boolean find(UUID player, String fort) {
        boolean added = found.computeIfAbsent(player, k -> new LinkedHashSet<>()).add(fort);
        if (added) setDirty();
        return added;
    }

    /** テスト用: その人の記録を消す。 */
    public void forget(UUID player) {
        if (found.remove(player) != null) setDirty();
    }

    // ---- 直す砦

    public void markBroken(String fort) {
        if (broken.add(fort)) setDirty();
    }

    public boolean broken(String fort) {
        return broken.contains(fort);
    }

    public void repaired(String fort) {
        if (broken.remove(fort)) setDirty();
    }

    // ---- 写し(攻城戦の前の城壁・塔・城門)

    @Nullable
    public CompoundTag snap(String fort) {
        return snaps.get(fort);
    }

    public void putSnap(String fort, CompoundTag tag) {
        snaps.put(fort, tag);
        setDirty();
    }

    public void dropSnap(String fort) {
        if (snaps.remove(fort) != null) setDirty();
    }

    /** 攻城戦で壊れた砦の外の地面の場所を覚える。 */
    public void addScar(String fort, BlockPos pos) {
        if (scars.computeIfAbsent(fort, k -> new LinkedHashSet<>()).add(pos.asLong())) setDirty();
    }

    /** 壊れた砦の外の地面(直したら removeScar)。 */
    public Set<Long> scars(String fort) {
        Set<Long> s = scars.get(fort);
        return s == null ? Set.of() : Set.copyOf(s);
    }

    public void removeScar(String fort, long pos) {
        Set<Long> s = scars.get(fort);
        if (s != null && s.remove(pos)) {
            if (s.isEmpty()) scars.remove(fort);
            setDirty();
        }
    }

    // ---- 形(純関数)

    @Nullable
    public static WorldLayout.Fort byId(String id) {
        for (WorldLayout.Fort f : WorldLayout.FORTS) if (f.id().equals(id)) return f;
        return null;
    }

    /** (x, z) から見つかる砦(無ければ null)。 */
    @Nullable
    public static WorldLayout.Fort near(double x, double z) {
        for (WorldLayout.Fort f : WorldLayout.FORTS) if (Math.abs(x - f.x()) <= FIND_RANGE && Math.abs(z - f.z()) <= FIND_RANGE) return f;
        return null;
    }

    /** 持ち主が飾れる所か: 中庭・城壁・塔の全部(旗の台と、落とし格子の通り道は除く)。 */
    public static boolean decorSpot(WorldLayout.Fort f, BlockPos pos) {
        if (pos.getY() < f.y() || pos.getY() > f.y() + DECOR_H) return false;
        int[] l = FortLayout.local(f, pos.getX(), pos.getZ());
        if (FortLayout.dais(l[0], l[1]) || (FortLayout.gate(l[0], l[1]) && pos.getY() > f.y() && pos.getY() <= f.y() + FortLayout.GATE_H)) return false;
        return FortLayout.yard(l[0], l[1]) || FortLayout.wall(l[0], l[1]);
    }

    /** 攻城戦で攻める側が壊せる砦の所(砦の全部。地面の 1 つ下から。旗の台と旗は除く。依頼者の指示 2026-11-24: 砦の周りでブロックを壊せる)。 */
    public static boolean fortSpot(WorldLayout.Fort f, BlockPos pos) {
        if (pos.getY() < f.y() - 1 || pos.getY() > f.y() + DECOR_H) return false;
        int[] l = FortLayout.local(f, pos.getX(), pos.getZ());
        if (FortLayout.dais(l[0], l[1])) return false;
        return FortLayout.yard(l[0], l[1]) || FortLayout.wall(l[0], l[1]);
    }

    /** 城壁・塔・城門楼の所か(地面より上。持ち主が積んだ所も)。 */
    public static boolean wallSpot(WorldLayout.Fort f, BlockPos pos) {
        if (pos.getY() <= f.y() || pos.getY() > f.y() + DECOR_H) return false;
        int[] l = FortLayout.local(f, pos.getX(), pos.getZ());
        return FortLayout.wall(l[0], l[1]);
    }

    /** 中庭(城壁の内側)に居るか。 */
    public static boolean inYard(WorldLayout.Fort f, double x, double y, double z) {
        int[] l = FortLayout.local(f, (int) Math.floor(x), (int) Math.floor(z));
        return FortLayout.yard(l[0], l[1]) && y >= f.y() - 2 && y <= f.y() + DECOR_H + 4;
    }

    /** 復活と転移で着く足元。 */
    public static BlockPos homePos(WorldLayout.Fort f) {
        int[] w = FortLayout.world(f, HOME_LX, HOME_LZ);
        return new BlockPos(w[0], f.y() + 1, w[1]);
    }

    /** 旗(本丸の地下 1 階の真ん中の台の上。依頼者の指示 2026-11-24)。 */
    public static BlockPos flagPos(WorldLayout.Fort f) {
        return new BlockPos(f.x(), f.y() - FortLayout.BASEMENT_DEPTH + 1, f.z());
    }

    /** 城門の真ん中(門の外側の列の足元)。 */
    public static BlockPos gatePos(WorldLayout.Fort f) {
        int[] w = FortLayout.world(f, 0, -FortLayout.HALF);
        return new BlockPos(w[0], f.y() + 1, w[1]);
    }

    // ---- 保存

    public static Forts load(CompoundTag tag, HolderLookup.Provider registries) {
        Forts d = new Forts();
        CompoundTag own = tag.getCompound("owners");
        for (String fort : own.getAllKeys()) {
            CompoundTag o = own.getCompound(fort);
            if (o.hasUUID("clan")) d.owners.put(fort, new Owner(o.getUUID("clan"), o.getLong("since")));
        }
        CompoundTag fd = tag.getCompound("found");
        for (String who : fd.getAllKeys()) {
            UUID id;
            try {
                id = UUID.fromString(who);
            } catch (IllegalArgumentException e) {
                continue;
            }
            Set<String> set = new LinkedHashSet<>();
            ListTag list = fd.getList(who, Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) set.add(list.getString(i));
            d.found.put(id, set);
        }
        ListTag br = tag.getList("broken", Tag.TAG_STRING);
        for (int i = 0; i < br.size(); i++) d.broken.add(br.getString(i));
        CompoundTag sn = tag.getCompound("snaps");
        for (String fort : sn.getAllKeys()) d.snaps.put(fort, sn.getCompound(fort));
        CompoundTag sc = tag.getCompound("scars");
        for (String fort : sc.getAllKeys()) {
            Set<Long> set = new LinkedHashSet<>();
            for (long v : sc.getLongArray(fort)) set.add(v);
            if (!set.isEmpty()) d.scars.put(fort, set);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("version", VERSION);
        CompoundTag own = new CompoundTag();
        for (Map.Entry<String, Owner> e : owners.entrySet()) {
            CompoundTag o = new CompoundTag();
            o.putUUID("clan", e.getValue().clan());
            o.putLong("since", e.getValue().since());
            own.put(e.getKey(), o);
        }
        tag.put("owners", own);
        CompoundTag fd = new CompoundTag();
        for (Map.Entry<UUID, Set<String>> e : found.entrySet()) {
            ListTag list = new ListTag();
            for (String f : e.getValue()) list.add(StringTag.valueOf(f));
            fd.put(e.getKey().toString(), list);
        }
        tag.put("found", fd);
        ListTag br = new ListTag();
        for (String f : broken) br.add(StringTag.valueOf(f));
        tag.put("broken", br);
        CompoundTag sn = new CompoundTag();
        for (Map.Entry<String, CompoundTag> e : snaps.entrySet()) sn.put(e.getKey(), e.getValue());
        tag.put("snaps", sn);
        CompoundTag sc = new CompoundTag();
        for (Map.Entry<String, Set<Long>> e : scars.entrySet()) sc.putLongArray(e.getKey(), e.getValue().stream().mapToLong(Long::longValue).toArray());
        tag.put("scars", sc);
        return tag;
    }

    /** テスト用: 全部の持ち主を消す。 */
    public void clearOwners() {
        owners.clear();
        broken.clear();
        snaps.clear();
        scars.clear();
        setDirty();
    }

    /** テスト用: 記録の写し。 */
    public Set<String> ownedForts() {
        return new HashSet<>(owners.keySet());
    }
}
