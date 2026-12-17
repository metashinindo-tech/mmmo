package com.mmmo.party;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * パーティ(サーバー側)。名簿は PartyBook(メモリだけ。サーバーが止まると解散。ログアウトしても席は残る)。
 * ここは実体との橋渡し: 合図の受け口(act)、本人への通知と同期、近くの仲間の取り出し(経験値の分配・人数補正・蘇生が使う)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Parties {

    public static final PartyBook BOOK = new PartyBook();

    /** 仲間の動く値を送る間隔(tick)。 */
    public static final int VITALS_INTERVAL = 10;

    /** 最後に見た名前・クラス・レベル(居ない仲間の表示用)。 */
    private record Info(String name, String classId, int level) {}

    private static final Map<UUID, Info> INFO = new HashMap<>();

    /** テスト用のプレイヤー(T.fakePlayer はサーバーの名簿に載らないので、ここへ足すと仲間として見つかる)。 */
    public static final Map<UUID, ServerPlayer> TEST_PLAYERS = new HashMap<>();

    private Parties() {}

    // ---- 取り出し

    /** サーバーに居るプレイヤー。居なければ null。 */
    public static ServerPlayer find(MinecraftServer server, UUID id) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        return p != null ? p : TEST_PLAYERS.get(id);
    }

    /** p の組の、今サーバーに居る全員(p を含む。組んでいなければ p だけ)。 */
    public static List<ServerPlayer> online(ServerPlayer p) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : BOOK.members(p.getUUID())) {
            ServerPlayer m = id.equals(p.getUUID()) ? p : find(p.server, id);
            if (m != null && !m.hasDisconnected()) out.add(m);
        }
        return out;
    }

    /** p の組のうち、同じ次元の range ブロック以内に居る全員(p を含む。観戦中の仲間は除く)。 */
    public static List<ServerPlayer> near(ServerPlayer p, double range) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer m : online(p)) {
            if (m == p || (m.level() == p.level() && !m.isSpectator() && m.distanceToSqr(p) <= range * range)) out.add(m);
        }
        return out;
    }

    /** 報酬を分け合う距離(基準表)の中の仲間(p を含む)。 */
    public static List<ServerPlayer> sharing(ServerPlayer p) {
        return near(p, Baseline.data().party().shareRange());
    }

    /**
     * 人数補正に使う人数: 渡したプレイヤーのうち、一番大きい「近くの仲間の数」(1〜MAX)。
     * 同じ組でないプレイヤーが居合わせても足さない(敵の体力は、組んで挑んでいる人数で決める)。
     */
    public static int sizeOf(Collection<? extends ServerPlayer> players) {
        int n = 1;
        for (ServerPlayer p : players) if (!p.isSpectator()) n = Math.max(n, sharing(p).size());
        return Math.min(PartyBook.MAX, n);
    }

    /** (x, z) から radius ブロック以内に居るプレイヤーで数えた人数補正の人数。 */
    public static int sizeAround(ServerLevel level, double x, double z, double radius) {
        List<ServerPlayer> close = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - x, dz = p.getZ() - z;
            if (dx * dx + dz * dz <= radius * radius) close.add(p);
        }
        return sizeOf(close);
    }

    // ---- 合図

    /** 合図の受け口。結果を本人へ知らせ、関わった全員へ顔ぶれを送り直す。 */
    public static PartyBook.Result act(ServerPlayer p, int kind, UUID target) {
        MinecraftServer server = p.server;
        long now = server.overworld().getGameTime();
        UUID me = p.getUUID();
        remember(p);
        if (kind == PartyActionPayload.GIVE_UP) {
            // 戦闘不能の本人が「町へ帰還」を選んだ
            return Downed.giveUp(p) ? PartyBook.Result.OK : PartyBook.Result.NO_TARGET;
        }
        Set<UUID> touched = new LinkedHashSet<>(BOOK.members(me));
        touched.add(target);
        PartyBook.Result r;
        String done;
        switch (kind) {
            case PartyActionPayload.INVITE -> {
                r = find(server, target) == null ? PartyBook.Result.NO_TARGET : BOOK.invite(me, target, now);
                done = "invite";
            }
            case PartyActionPayload.ACCEPT -> {
                r = BOOK.accept(me, target, now);
                done = "accept";
            }
            case PartyActionPayload.DECLINE -> {
                r = BOOK.decline(me, target);
                done = "decline";
            }
            case PartyActionPayload.LEAVE -> {
                r = BOOK.leave(me);
                done = "leave";
            }
            case PartyActionPayload.KICK -> {
                r = BOOK.kick(me, target);
                done = "kick";
            }
            case PartyActionPayload.PROMOTE -> {
                r = BOOK.promote(me, target);
                done = "promote";
            }
            default -> {
                return PartyBook.Result.NO_TARGET;
            }
        }
        touched.addAll(BOOK.members(me));
        if (r != PartyBook.Result.OK) {
            p.sendSystemMessage(Component.translatable("party.mmmo.fail." + r.name().toLowerCase(Locale.ROOT)));
        } else {
            Component text = Component.translatable("party.mmmo." + done, p.getGameProfile().getName(), name(server, target));
            for (UUID id : touched) {
                ServerPlayer t = find(server, id);
                if (t != null) t.sendSystemMessage(text);
            }
            // 効果音(2026-11-26): 誘われた人・入った時の全員・抜けた時の全員
            com.mmmo.core.Sfx.Cue cue = switch (done) {
                case "accept" -> com.mmmo.core.Sfx.Cue.PARTY_JOIN;
                case "leave", "kick" -> com.mmmo.core.Sfx.Cue.PARTY_LEAVE;
                default -> null;
            };
            if (cue != null) for (UUID id : touched) {
                ServerPlayer t = find(server, id);
                if (t != null) com.mmmo.core.Sfx.play(t, cue);
            }
            if ("invite".equals(done) && find(server, target) != null) com.mmmo.core.Sfx.play(find(server, target), com.mmmo.core.Sfx.Cue.PARTY_INVITED);
        }
        sync(server, touched);
        return r;
    }

    // ---- 同期

    private static void remember(ServerPlayer p) {
        PlayerRpg r = Progression.get(p);
        INFO.put(p.getUUID(), new Info(p.getGameProfile().getName(), r.classId(), r.level()));
    }

    private static String name(MinecraftServer server, UUID id) {
        ServerPlayer p = find(server, id);
        if (p != null) return p.getGameProfile().getName();
        Info i = INFO.get(id);
        return i != null ? i.name() : "?";
    }

    /** 本人へ送る顔ぶれ。 */
    public static PartyStatePayload state(MinecraftServer server, UUID who) {
        PartyBook.Party party = BOOK.of(who);
        List<PartyStatePayload.Member> members = new ArrayList<>();
        if (party != null) {
            for (UUID id : party.members()) {
                ServerPlayer m = find(server, id);
                if (m != null) remember(m);
                Info i = INFO.getOrDefault(id, new Info("?", "", 1));
                members.add(new PartyStatePayload.Member(id, i.name(), i.classId(), i.level(), m != null && !m.hasDisconnected()));
            }
        }
        List<PartyStatePayload.Invite> invites = new ArrayList<>();
        for (UUID from : BOOK.invitesFor(who, server.overworld().getGameTime())) invites.add(new PartyStatePayload.Invite(from, name(server, from)));
        return new PartyStatePayload(party == null ? PartyStatePayload.NONE : party.leader(), List.copyOf(members), List.copyOf(invites));
    }

    /** 顔ぶれを送り直す(居る人だけ)。 */
    public static void sync(MinecraftServer server, Collection<UUID> who) {
        for (UUID id : who) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null && p.connection != null) PacketDistributor.sendToPlayer(p, state(server, id));
        }
    }

    /** 仲間の動く値(本人から見た値)。 */
    public static PartyVitalsPayload vitals(ServerPlayer viewer) {
        List<PartyVitalsPayload.Vital> out = new ArrayList<>();
        for (ServerPlayer m : online(viewer)) {
            java.util.List<Integer> marks = new java.util.ArrayList<>();
            for (net.minecraft.world.effect.MobEffectInstance e : m.getActiveEffects()) {
                if (marks.size() >= PartyVitalsPayload.MARKS) break;
                if (e.getEffect().value().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL) marks.add(e.getEffect().value().getColor());
            }
            io.redspace.ironsspellbooks.api.magic.MagicData magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(m);
            float maxMana = (float) m.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
            out.add(new PartyVitalsPayload.Vital(m.getUUID(), m.getHealth(), m.getMaxHealth(), magic.getMana(), maxMana, Downed.remaining(m), m.level() == viewer.level(), m.getBlockX(), m.getBlockZ(),
                    java.util.List.copyOf(marks)));
        }
        return new PartyVitalsPayload(List.copyOf(out));
    }

    /** 戦闘不能の残りを送った、組んでいない人。 */
    private static final java.util.Set<UUID> SOLO_DOWNED = new java.util.HashSet<>();

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % VITALS_INTERVAL != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            PartyBook.Party party = BOOK.of(p.getUUID());
            if (party == null) {
                // 組んでいない人も、戦闘不能の間(レイド。2026-11-27)は自分の残りを送る(戦闘不能の表示と「町へ帰還」)。解けた時に 1 度送って消す
                boolean down = Downed.is(p);
                if (down || SOLO_DOWNED.remove(p.getUUID())) {
                    if (down) SOLO_DOWNED.add(p.getUUID());
                    PacketDistributor.sendToPlayer(p, vitals(p));
                }
                continue;
            }
            // クラスやレベルが変わったら、顔ぶれも送り直す
            Info old = INFO.get(p.getUUID());
            PlayerRpg r = Progression.get(p);
            if (old == null || old.level() != r.level() || !old.classId().equals(r.classId())) {
                remember(p);
                sync(server, party.members());
            }
            PacketDistributor.sendToPlayer(p, vitals(p));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        remember(p);
        sync(p.server, BOOK.members(p.getUUID()));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        // 席は残す。残った仲間へ「居ない」を伝える(この時点では、まだ名簿に居るので 1 tick 後に送る)
        List<UUID> members = BOOK.members(p.getUUID());
        if (members.size() > 1) com.mmmo.core.Scheduler.later(p.serverLevel(), 1, () -> sync(p.server, members));
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        BOOK.clear();
        INFO.clear();
        TEST_PLAYERS.clear();
    }
}
