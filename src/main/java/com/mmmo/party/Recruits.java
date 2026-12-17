package com.mmmo.party;

import com.mmmo.Mmmo;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * パーティ募集の掲示板(依頼者の決定 2026-11-24: 便利機能の案 10。どこでも貼れて見られる(メニューの仲間の頁)+ 町のギルドの画面からも開ける。
 * 押すとすぐ入る。書くのは目的(ダンジョン・レイド・狩場は場所を選ぶ、依頼・自由は場所なし))。
 * 掲げられるのは組んでいない人か組のリーダー(1 人 1 つ)。入るのは組んでいない人で、席が空いていれば即座に組へ入る。
 * 募集は TTL_TICKS で消える。掲げた人が抜けた・リーダーでなくなった・ログアウトした時も消える。メモリだけ(保存しない)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Recruits {

    public static final List<String> KINDS = List.of("dungeon", "raid", "hunt", "quest", "free");
    /** 募集の寿命(30 分)。 */
    public static final long TTL_TICKS = 20L * 60 * 30;

    public record Post(UUID owner, String kind, String place, long created) {}

    private static final Map<UUID, Post> POSTS = new LinkedHashMap<>();

    public enum Result { OK, NOT_LEADER, BAD_KIND, BAD_PLACE, NO_POST, SELF, IN_PARTY, FULL, GONE }

    private Recruits() {}

    /** 目的ごとの場所(ID と名前の鍵)。 */
    public static List<RecruitStatePayload.Place> places() {
        List<RecruitStatePayload.Place> out = new ArrayList<>();
        for (com.mmmo.world.DungeonSite d : com.mmmo.world.Dungeons.ALL) out.add(new RecruitStatePayload.Place("dungeon", d.id(), dungeonKey(d.id())));
        for (com.mmmo.world.Raids.Site s : com.mmmo.world.Raids.SITES) out.add(new RecruitStatePayload.Place("raid", s.id, "entity.mmmo." + s.id));
        for (net.minecraft.resources.ResourceLocation id : new java.util.TreeSet<>(com.mmmo.world.Spawner.LOADER.all().keySet()))
            out.add(new RecruitStatePayload.Place("hunt", id.getPath(), "zone.mmmo." + id.getPath()));
        return out;
    }

    /** ダンジョンの名前の鍵(地図の名前と同じ)。 */
    static String dungeonKey(String id) {
        return switch (id) {
            case "gale_cave" -> "place.mmmo.dungeon";
            case "old_mine" -> "place.mmmo.bergholm_mine";
            default -> "place.mmmo." + id;
        };
    }

    private static boolean needsPlace(String kind) {
        return kind.equals("dungeon") || kind.equals("raid") || kind.equals("hunt");
    }

    /** 掲げる(前の募集は置き換え)。 */
    public static Result post(ServerPlayer p, String kind, String place, long now) {
        if (!KINDS.contains(kind)) return Result.BAD_KIND;
        PartyBook.Party party = Parties.BOOK.of(p.getUUID());
        if (party != null && !party.leader().equals(p.getUUID())) return Result.NOT_LEADER;
        if (needsPlace(kind)) {
            boolean ok = false;
            for (RecruitStatePayload.Place pl : places()) if (pl.kind().equals(kind) && pl.id().equals(place)) ok = true;
            if (!ok) return Result.BAD_PLACE;
        } else {
            place = "";
        }
        POSTS.put(p.getUUID(), new Post(p.getUUID(), kind, place, now));
        return Result.OK;
    }

    public static Result cancel(ServerPlayer p) {
        return POSTS.remove(p.getUUID()) != null ? Result.OK : Result.NO_POST;
    }

    /** owner の募集に入る(席が空いていれば即座に組へ)。 */
    public static Result join(ServerPlayer p, UUID owner, long now) {
        if (owner.equals(p.getUUID())) return Result.SELF;
        Post post = POSTS.get(owner);
        ServerPlayer o = Parties.find(p.server, owner);
        if (post == null || o == null) return Result.GONE;
        if (Parties.BOOK.of(p.getUUID()) != null) return Result.IN_PARTY;
        PartyBook.Party party = Parties.BOOK.of(owner);
        if (party != null && party.size() >= PartyBook.MAX) return Result.FULL;
        PartyBook.Result r = Parties.BOOK.invite(owner, p.getUUID(), now);
        if (r == PartyBook.Result.OK) r = Parties.BOOK.accept(p.getUUID(), owner, now);
        if (r != PartyBook.Result.OK) return r == PartyBook.Result.FULL ? Result.FULL : Result.GONE;
        java.util.Set<UUID> touched = new java.util.LinkedHashSet<>(Parties.BOOK.members(owner));
        Component text = Component.translatable("mmmo.recruit.joined", p.getGameProfile().getName());
        for (UUID id : touched) {
            ServerPlayer t = Parties.find(p.server, id);
            if (t != null) t.sendSystemMessage(text);
        }
        Parties.sync(p.server, touched);
        return Result.OK;
    }

    /** 今の募集(古い物・掲げた人が居ない・リーダーでなくなった物を除く)。 */
    public static List<RecruitStatePayload.Post> list(MinecraftServer server, long now) {
        prune(server, now);
        List<RecruitStatePayload.Post> out = new ArrayList<>();
        for (Post post : POSTS.values()) {
            ServerPlayer o = Parties.find(server, post.owner());
            if (o == null) continue;
            PartyBook.Party party = Parties.BOOK.of(post.owner());
            String key = "";
            if (needsPlace(post.kind())) for (RecruitStatePayload.Place pl : places()) if (pl.kind().equals(post.kind()) && pl.id().equals(post.place())) key = pl.key();
            out.add(new RecruitStatePayload.Post(post.owner(), o.getGameProfile().getName(), Progression.get(o).level(), post.kind(), post.place(), key, party == null ? 1 : party.size()));
        }
        return out;
    }

    static void prune(MinecraftServer server, long now) {
        POSTS.values().removeIf(post -> {
            if (now - post.created() > TTL_TICKS) return true;
            if (Parties.find(server, post.owner()) == null) return true;
            PartyBook.Party party = Parties.BOOK.of(post.owner());
            return party != null && !party.leader().equals(post.owner());
        });
    }

    /** 画面からの合図。 */
    public static void act(ServerPlayer p, RecruitActionPayload a) {
        long now = p.server.overworld().getGameTime();
        Result r = switch (a.action()) {
            case RecruitActionPayload.POST -> post(p, a.a(), a.b(), now);
            case RecruitActionPayload.CANCEL -> cancel(p);
            case RecruitActionPayload.JOIN -> {
                try {
                    yield join(p, UUID.fromString(a.a()), now);
                } catch (IllegalArgumentException e) {
                    yield Result.GONE;
                }
            }
            default -> Result.OK;
        };
        if (r != Result.OK) p.displayClientMessage(Component.translatable("mmmo.recruit.fail." + r.name().toLowerCase(java.util.Locale.ROOT)), true);
        boolean open = a.action() != RecruitActionPayload.REFRESH;
        PacketDistributor.sendToPlayer(p, new RecruitStatePayload(open, list(p.server, now), places()));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        POSTS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 200 == 0) prune(event.getServer(), event.getServer().overworld().getGameTime());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        POSTS.clear();
    }

    /** テスト用: 全部消す。 */
    public static void clear() {
        POSTS.clear();
    }
}
