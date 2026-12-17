package com.mmmo.economy;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.WorldLayout;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 不動産屋(依頼者の決定 2026-11-15: 家を買うと自分の家になる)。最初の町の売り家 5 軒(TownLayout の house_*)を不動産屋クララから買う。1 人 1 軒。
 * 買った家の扉は持ち主だけが開けられる(他の人と、まだ売れていない家は閉じたまま)。家の中でしゃがんで右クリックすると「わが家」の用事
 * (休む = 宿と同じく体力・マナが満タン・寝不足が解け・ここが復活の場所。無料。倉庫 = 銀行の倉庫)。手放すと買った値段の半分が戻る。
 * 持ち主の記録はサーバー全体の SavedData(家 → 人)。値段 = Lv1 からその町のレベルまでの狩りの稼ぎの合計 × 家ごとの割合
 * (広い家 5 割〜狭い家 3 割。「その地域へ来るまでに稼いだ分の半分」が一番広い家。依頼者の指示 2026-11-17「家の価格見直して」。私の判断の初期値)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Estate {

    /**
     * 売り家(id、都市、家の範囲 = 世界の x0〜x1・z0〜z1(縁が外壁)、値段の倍率、探す高さの目安 baseY、1 階の床の上の高さ floorY、屋根裏の床の高さ topY)。
     * 最初の町の 5 軒は TownLayout の house_* と同じで高さも決まっている。大都市の家(CityHouses)は floorY・topY が UNKNOWN で、床は扉から探す(floorOf)。
     */
    public record House(String id, String city, int x0, int z0, int x1, int z1, double price, int baseY, int floorY, int topY) {
        public static final int UNKNOWN = Integer.MIN_VALUE;

        static House town(String id, int u0, int v0, int u1, int v1, double price, int top) {
            int cx = WorldLayout.TOWN.x(), cz = WorldLayout.TOWN.z(), g = WorldLayout.TOWN.y();
            return new House(id, "town", cx + u0, cz + v0, cx + u1, cz + v1, price, g, g + 1, g + top);
        }

        public boolean inside(double x, double y, double z) {
            int f = floorOf(this);
            int lo = f == UNKNOWN ? baseY - 30 : f - 2, hi = f == UNKNOWN ? baseY + 60 : (topY != UNKNOWN ? topY + 8 : f + 40);
            return x >= x0 - 1 && x < x1 + 2 && z >= z0 - 1 && z < z1 + 2 && y >= lo && y <= hi;
        }

        /**
         * 家の中の、持ち主が置く・壊すをしてよい所(依頼者の決定 2026-11-16: 家の中だけ)。
         * 外壁(範囲の縁)・1 階の床・屋根裏の床から上は除く。屋根の無い所(庭)も除く。床が分からない家は触れない。
         */
        public boolean room(net.minecraft.world.level.Level level, BlockPos pos) {
            return roomBox(pos) && !level.canSeeSky(pos.above());
        }

        /** 外壁の内側・1 階の床より上・屋根裏の床より下か(屋根の有無は見ない)。 */
        public boolean roomBox(BlockPos pos) {
            int f = floorOf(this);
            if (f == UNKNOWN) return false;
            int top = topY != UNKNOWN ? topY : f + 40;
            return pos.getX() > x0 && pos.getX() < x1 && pos.getZ() > z0 && pos.getZ() < z1 && pos.getY() >= f && pos.getY() < top;
        }
    }

    /** 最初の町の売り家(依頼者の決定 2026-11-15)。 */
    public static final List<House> TOWN_HOUSES = townHouses();

    /** 最初の町の売り家の範囲と高さは町の型の一覧(world/Town1。作り直し 2026-11-18)から。値段の割合は前のまま。 */
    private static List<House> townHouses() {
        Map<String, Double> price = Map.of("manor", 0.5, "merchant", 0.4, "villa", 0.45, "brick", 0.3, "rectory", 0.35);
        List<House> out = new java.util.ArrayList<>();
        for (String id : List.of("manor", "merchant", "villa", "brick", "rectory")) {
            com.mmmo.world.Town1.B b = com.mmmo.world.Town1.byId("house_" + id);
            if (b != null) out.add(House.town(id, b.u0(), b.v0(), b.u1(), b.v1(), price.get(id), b.wallTop()));
        }
        return List.copyOf(out);
    }
    private static volatile List<House> all;
    private static final Map<String, Integer> FLOORS = new java.util.concurrent.ConcurrentHashMap<>();

    /** 全部の売り家(最初の町 + 大都市。大都市の家は NPC の居ない家を選ぶので、NPC の表を読んだ後に一度だけ決める)。 */
    public static List<House> houses() {
        List<House> a = all;
        if (a != null) return a;
        var npcs = com.mmmo.npc.NpcDefs.LOADER.all();
        List<int[]> at = new java.util.ArrayList<>();
        for (var d : npcs.values()) at.add(new int[] {d.x(), d.z()});
        List<House> out = new java.util.ArrayList<>(TOWN_HOUSES);
        out.addAll(CityHouses.build(at));
        a = List.copyOf(out);
        if (!npcs.isEmpty()) all = a;
        return a;
    }

    /** 1 階の床の上の高さ(地形の作りから、家の範囲の扉の一番低い所を探す。見つからなければ UNKNOWN)。 */
    public static int floorOf(House h) {
        if (h.floorY() != House.UNKNOWN) return h.floorY();
        return FLOORS.computeIfAbsent(h.id(), k -> {
            int best = House.UNKNOWN;
            for (int x = h.x0(); x <= h.x1(); x++) for (int z = h.z0(); z <= h.z1(); z++) {
                for (int y = h.baseY() - 30; y <= h.baseY() + 60; y++) {
                    net.minecraft.world.level.block.state.BlockState st = com.mmmo.world.WorldShape.blockAt(x, y, z);
                    if (st.getBlock() instanceof DoorBlock && st.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) {
                        if (best == House.UNKNOWN || y < best) best = y;
                        break;
                    }
                }
            }
            return best;
        });
    }

    /** 招ける人の数。 */
    public static final int MAX_GUESTS = 8;
    /** 「そばにいる人を招く」の距離。 */
    public static final double INVITE_RANGE = 8;
    /** 最初の町の値段のレベル(大都市は CityHouses.priceLevel)。 */
    public static final int PRICE_LEVEL = 10;
    public static final double REFUND = 0.5;

    private Estate() {}

    @Nullable
    public static House house(String id) {
        for (House h : houses()) if (h.id().equals(id)) return h;
        return null;
    }

    @Nullable
    public static House at(double x, double y, double z) {
        for (House h : houses()) if (h.inside(x, y, z)) return h;
        return null;
    }

    public static long price(House h) {
        int level = h.city().equals("town") ? PRICE_LEVEL : CityHouses.priceLevel(h.city());
        return Math.round(Baseline.incomeUpTo(Baseline.data(), level) * h.price());
    }

    // ---- 持ち主の記録

    public static final class Owners extends SavedData {
        static final String NAME = Mmmo.MOD_ID + "_houses";
        final Map<String, UUID> owner = new HashMap<>();
        /** 家 → 招いた人(依頼者の決定 2026-11-16: 招いた人だけ扉を開けられる)。 */
        final Map<String, java.util.Set<UUID>> guests = new HashMap<>();

        /** 家 → 持ち主(試験用に見せる)。 */
        public Map<String, UUID> owner() {
            return owner;
        }

        public java.util.Set<UUID> guests(String house) {
            return guests.getOrDefault(house, java.util.Set.of());
        }

        static Owners load(CompoundTag tag, HolderLookup.Provider p) {
            Owners o = new Owners();
            CompoundTag t = tag.getCompound("owners");
            for (String k : t.getAllKeys()) o.owner.put(k, t.getUUID(k));
            CompoundTag g = tag.getCompound("guests");
            for (String k : g.getAllKeys()) {
                java.util.Set<UUID> set = new java.util.LinkedHashSet<>();
                for (net.minecraft.nbt.Tag e : g.getList(k, net.minecraft.nbt.Tag.TAG_INT_ARRAY)) set.add(net.minecraft.nbt.NbtUtils.loadUUID(e));
                if (!set.isEmpty()) o.guests.put(k, set);
            }
            return o;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider p) {
            CompoundTag t = new CompoundTag();
            owner.forEach(t::putUUID);
            tag.put("owners", t);
            CompoundTag g = new CompoundTag();
            guests.forEach((k, set) -> {
                net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
                for (UUID u : set) list.add(net.minecraft.nbt.NbtUtils.createUUID(u));
                g.put(k, list);
            });
            tag.put("guests", g);
            return tag;
        }
    }

    public static Owners owners(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Owners::new, Owners::load, null), Owners.NAME);
    }

    @Nullable
    public static UUID ownerOf(MinecraftServer server, House h) {
        return owners(server).owner.get(h.id());
    }

    /** その人の家(無ければ null)。 */
    @Nullable
    public static House homeOf(ServerPlayer p) {
        Owners o = owners(p.server);
        for (House h : houses()) if (p.getUUID().equals(o.owner.get(h.id()))) return h;
        return null;
    }

    // ---- 売り買い(会話の合図 house:buy:<家>・house:sell・house:quote)

    public enum Result { OK, POOR, HAS_HOUSE, SOLD, NO_HOUSE, FULL }

    public static void act(ServerPlayer p, String id) {
        if (id.equals("quote") || id.startsWith("quote:")) {
            String city = id.equals("quote") ? "town" : id.substring(6);
            for (House h : houses()) {
                if (!h.city().equals(city)) continue;
                UUID o = ownerOf(p.server, h);
                p.sendSystemMessage(Component.translatable(o == null ? "mmmo.estate.quote" : "mmmo.estate.quote_sold",
                        Component.translatable("mmmo.estate.house." + h.id()), price(h)));
            }
            return;
        }
        if (id.equals("sell")) {
            sell(p);
            return;
        }
        if (id.equals("key")) {
            giveKey(p);
            return;
        }
        if (id.equals("invite_near")) {
            inviteNear(p);
            return;
        }
        if (id.equals("guests")) {
            listGuests(p);
            return;
        }
        if (id.equals("uninvite_all")) {
            uninviteAll(p);
            return;
        }
        if (id.startsWith("buy:")) {
            House h = house(id.substring(4));
            if (h != null) buy(p, h);
        }
    }

    public static Result buy(ServerPlayer p, House h) {
        Owners o = owners(p.server);
        Result r;
        if (homeOf(p) != null) r = Result.HAS_HOUSE;
        else if (o.owner.containsKey(h.id())) r = Result.SOLD;
        else if (!Money.spend(p, price(h))) r = Result.POOR;
        else {
            o.owner.put(h.id(), p.getUUID());
            o.setDirty();
            r = Result.OK;
            giveKey(p);
        }
        p.displayClientMessage(Component.translatable("mmmo.estate.buy." + r.name().toLowerCase(java.util.Locale.ROOT), Component.translatable("mmmo.estate.house." + h.id()), price(h)), false);
        return r;
    }

    public static Result sell(ServerPlayer p) {
        House h = homeOf(p);
        if (h == null) {
            p.displayClientMessage(Component.translatable("mmmo.estate.sell.no_house"), false);
            return Result.NO_HOUSE;
        }
        Owners o = owners(p.server);
        o.owner.remove(h.id());
        o.guests.remove(h.id());   // 招いた人も外す(置いた家具はそのまま残る)
        o.setDirty();
        long back = Math.round(price(h) * REFUND);
        Money.add(p, back);
        // 家で復活する決まりも外す
        Inn.Data d = Inn.get(p);
        if (d.respawn().startsWith(Inn.HOME)) p.setData(com.mmmo.core.registry.ModAttachments.INN, new Inn.Data("", d.awake()));
        p.displayClientMessage(Component.translatable("mmmo.estate.sold", Component.translatable("mmmo.estate.house." + h.id()), back), false);
        return Result.OK;
    }

    /** 扉を開けられるか(家の扉は持ち主と招いた人だけ。家の外の扉は誰でも)。 */
    public static boolean canOpen(ServerPlayer p, BlockPos door) {
        House h = at(door.getX() + 0.5, door.getY(), door.getZ() + 0.5);
        if (h == null || p.isCreative()) return true;
        return p.getUUID().equals(ownerOf(p.server, h)) || owners(p.server).guests(h.id()).contains(p.getUUID());
    }

    /** その場所を置く・壊すしてよいか(自分の家の中の部屋だけ。招いた人はできない)。 */
    public static boolean canEdit(ServerPlayer p, BlockPos pos) {
        House h = homeOf(p);
        return h != null && h.room(p.level(), pos);
    }

    /** 壊してよいか(いじれる所で、外から見える外壁でない。外へ空気だけで抜ける面のある固い物は外壁とみなす)。 */
    public static boolean canBreak(ServerPlayer p, BlockPos pos) {
        House h = homeOf(p);
        return h != null && h.room(p.level(), pos) && !outerWall(p.level(), h, pos);
    }

    /** 外壁か: 横の 4 方向のどれかへ、空気だけを通って家の範囲の外へ出られる。 */
    public static boolean outerWall(net.minecraft.world.level.Level level, House h, BlockPos pos) {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos q = pos.relative(d);
            while (true) {
                if (q.getX() <= h.x0() || q.getX() >= h.x1() || q.getZ() <= h.z0() || q.getZ() >= h.z1()) {
                    if (level.getBlockState(q).isAir() || q.getX() < h.x0() || q.getX() > h.x1() || q.getZ() < h.z0() || q.getZ() > h.z1()) return true;
                    break;
                }
                if (!level.getBlockState(q).isAir()) break;
                q = q.relative(d);
            }
        }
        return false;
    }

    // ---- 招く(会話の合図 house:invite_near・house:guests・house:uninvite_all)

    public static Result invite(ServerPlayer p, ServerPlayer guest) {
        House h = homeOf(p);
        if (h == null) return Result.NO_HOUSE;
        Owners o = owners(p.server);
        java.util.Set<UUID> set = o.guests.computeIfAbsent(h.id(), k -> new java.util.LinkedHashSet<>());
        if (guest == p || set.contains(guest.getUUID())) return Result.OK;
        if (set.size() >= MAX_GUESTS) return Result.FULL;
        set.add(guest.getUUID());
        o.setDirty();
        guest.displayClientMessage(Component.translatable("mmmo.estate.invited_you", p.getDisplayName(), Component.translatable("mmmo.estate.house." + h.id())), false);
        return Result.OK;
    }

    /** 家の鍵を渡す(家があり、持っていなければ。house/HouseKeyItem)。 */
    public static boolean giveKey(ServerPlayer p) {
        if (homeOf(p) == null) {
            p.displayClientMessage(Component.translatable("mmmo.estate.sell.no_house"), false);
            return false;
        }
        if (p.getInventory().hasAnyMatching(s -> s.is(com.mmmo.core.registry.ModItems.HOUSE_KEY.get()))) {
            p.displayClientMessage(Component.translatable("mmmo.house_key.have"), false);
            return false;
        }
        com.mmmo.house.Mail.give(p, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.HOUSE_KEY.get()));
        p.displayClientMessage(Component.translatable("mmmo.house_key.given"), false);
        return true;
    }

    /** 家へ帰った時に立つ所(1 階の部屋の中で、足元が固く、2 つ空いている所。真ん中から近い順)。無ければ null。 */
    @Nullable
    public static BlockPos entry(net.minecraft.world.level.Level level, House h) {
        int f = floorOf(h);
        if (f == House.UNKNOWN) return null;
        int mx = (h.x0() + h.x1()) / 2, mz = (h.z0() + h.z1()) / 2;
        BlockPos best = null;
        int bd = Integer.MAX_VALUE;
        for (int x = h.x0() + 1; x < h.x1(); x++) {
            for (int z = h.z0() + 1; z < h.z1(); z++) {
                BlockPos at = new BlockPos(x, f, z);
                if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty() || !level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) continue;
                if (level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()) continue;
                int d = (x - mx) * (x - mx) + (z - mz) * (z - mz);
                if (d < bd) {
                    bd = d;
                    best = at;
                }
            }
        }
        return best;
    }

    /** そばにいる人をまとめて招く。 */
    public static int inviteNear(ServerPlayer p) {
        House h = homeOf(p);
        if (h == null) {
            p.displayClientMessage(Component.translatable("mmmo.estate.sell.no_house"), false);
            return 0;
        }
        int n = 0;
        for (ServerPlayer q : p.serverLevel().getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(INVITE_RANGE), q -> q != p)) {
            Result r = invite(p, q);
            if (r == Result.FULL) {
                p.displayClientMessage(Component.translatable("mmmo.estate.guests_full", MAX_GUESTS), false);
                break;
            }
            n++;
            p.displayClientMessage(Component.translatable("mmmo.estate.invited", q.getDisplayName()), false);
        }
        if (n == 0) p.displayClientMessage(Component.translatable("mmmo.estate.nobody_near"), false);
        return n;
    }

    public static void listGuests(ServerPlayer p) {
        House h = homeOf(p);
        if (h == null) {
            p.displayClientMessage(Component.translatable("mmmo.estate.sell.no_house"), false);
            return;
        }
        java.util.Set<UUID> set = owners(p.server).guests(h.id());
        if (set.isEmpty()) p.displayClientMessage(Component.translatable("mmmo.estate.no_guests"), false);
        for (UUID u : set) {
            String name = p.server.getProfileCache() == null ? u.toString() : p.server.getProfileCache().get(u).map(com.mojang.authlib.GameProfile::getName).orElse(u.toString());
            p.displayClientMessage(Component.translatable("mmmo.estate.guest", name), false);
        }
    }

    public static void uninviteAll(ServerPlayer p) {
        House h = homeOf(p);
        if (h == null) return;
        Owners o = owners(p.server);
        if (o.guests.remove(h.id()) != null) o.setDirty();
        p.displayClientMessage(Component.translatable("mmmo.estate.uninvited"), false);
    }

    /** 自分の家の中か。 */
    public static boolean atHome(ServerPlayer p) {
        House h = homeOf(p);
        return h != null && h.inside(p.getX(), p.getY(), p.getZ());
    }

    // ---- 出来事

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !ModDimensions.isWorld(p.level())) return;
        if (event.getLevel().getBlockState(event.getPos()).getBlock() instanceof DoorBlock && !canOpen(p, event.getPos())) {
            House h = at(event.getPos().getX() + 0.5, event.getPos().getY(), event.getPos().getZ() + 0.5);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            p.displayClientMessage(Component.translatable(ownerOf(p.server, h) == null ? "mmmo.estate.locked_sale" : "mmmo.estate.locked", Component.translatable("mmmo.estate.house." + h.id())), true);
            return;
        }
        if (p.isShiftKeyDown() && event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND && opensHome(p.getMainHandItem()) && atHome(p)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            com.mmmo.npc.DialogueRunner.start(p, "home", null);
        }
    }

    /** しゃがんで右クリックで「わが家」を開くか: 置ける物(ブロック)を持っている時だけ置く方を優先。武器などを持っていても開く(依頼者の指示 2026-11-27)。 */
    public static boolean opensHome(net.minecraft.world.item.ItemStack held) {
        return held.isEmpty() || !(held.getItem() instanceof net.minecraft.world.item.BlockItem);
    }
}
