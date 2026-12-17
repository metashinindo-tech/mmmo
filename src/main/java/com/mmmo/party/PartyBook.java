package com.mmmo.party;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * パーティの名簿(純粋な決まり。プレイヤーの実体・通信を知らないので、テストから直接確かめられる)。
 * パーティは臨時の組: 保存しない(サーバーが止まると解散)。最大 6 人、1人1組。招待はリーダーだけ(組んでいない人は誰でも誘え、承諾された時に組ができる)。
 * リーダーが抜けたら次の人がリーダー。1人になった組は解散。
 */
public final class PartyBook {

    /** 最大の人数(指示書「人数」)。 */
    public static final int MAX = 6;
    /** 招待が生きている時間(tick)。 */
    public static final int INVITE_TICKS = 20 * 60;

    public enum Result { OK, SELF, FULL, TARGET_IN_PARTY, NOT_LEADER, NO_INVITE, IN_PARTY, NOT_IN_PARTY, NOT_MEMBER, NO_TARGET }

    /** 組 1 つ。members は入った順(先頭がリーダーとは限らない)。 */
    public static final class Party {
        private UUID leader;
        private final List<UUID> members = new ArrayList<>();

        private Party(UUID leader) {
            this.leader = leader;
            members.add(leader);
        }

        public UUID leader() {
            return leader;
        }

        public List<UUID> members() {
            return List.copyOf(members);
        }

        public int size() {
            return members.size();
        }
    }

    private final Map<UUID, Party> byMember = new HashMap<>();
    /** 招待: 誘われた人 → 誘った人 → 切れる時刻。 */
    private final Map<UUID, Map<UUID, Long>> invites = new HashMap<>();

    /** who の組。組んでいなければ null。 */
    public Party of(UUID who) {
        return byMember.get(who);
    }

    /** who の組の全員(who を含む)。組んでいなければ who だけ。 */
    public List<UUID> members(UUID who) {
        Party p = byMember.get(who);
        return p == null ? List.of(who) : p.members();
    }

    /** 同じ組か(自分自身は true)。 */
    public boolean same(UUID a, UUID b) {
        if (a.equals(b)) return true;
        Party p = byMember.get(a);
        return p != null && p == byMember.get(b);
    }

    /** who に届いている、まだ生きている招待の誘い主。 */
    public List<UUID> invitesFor(UUID who, long now) {
        Map<UUID, Long> m = invites.get(who);
        if (m == null) return List.of();
        for (Iterator<Map.Entry<UUID, Long>> it = m.entrySet().iterator(); it.hasNext(); ) if (it.next().getValue() < now) it.remove();
        if (m.isEmpty()) invites.remove(who);
        return List.copyOf(m.keySet());
    }

    public Result invite(UUID from, UUID to, long now) {
        if (from.equals(to)) return Result.SELF;
        Party p = byMember.get(from);
        if (p != null && !p.leader.equals(from)) return Result.NOT_LEADER;
        if (p != null && p.size() >= MAX) return Result.FULL;
        if (byMember.containsKey(to)) return Result.TARGET_IN_PARTY;
        invites.computeIfAbsent(to, k -> new HashMap<>()).put(from, now + INVITE_TICKS);
        return Result.OK;
    }

    /** from からの招待を受ける。誘い主が組んでいなければ、ここで組ができる。 */
    public Result accept(UUID who, UUID from, long now) {
        if (byMember.containsKey(who)) return Result.IN_PARTY;
        if (!invitesFor(who, now).contains(from)) return Result.NO_INVITE;
        Party p = byMember.get(from);
        // 誘った後で、誘い主が別の組の一員になっていた
        if (p != null && !p.leader.equals(from)) {
            invites.get(who).remove(from);
            return Result.NO_INVITE;
        }
        if (p != null && p.size() >= MAX) return Result.FULL;
        if (p == null) {
            p = new Party(from);
            byMember.put(from, p);
            invites.remove(from);
        }
        p.members.add(who);
        byMember.put(who, p);
        invites.remove(who);
        return Result.OK;
    }

    public Result decline(UUID who, UUID from) {
        Map<UUID, Long> m = invites.get(who);
        if (m == null || m.remove(from) == null) return Result.NO_INVITE;
        if (m.isEmpty()) invites.remove(who);
        return Result.OK;
    }

    /** 抜ける。リーダーが抜けたら、残った中で一番先に入った人がリーダー。1人になった組は解散。 */
    public Result leave(UUID who) {
        Party p = byMember.remove(who);
        if (p == null) return Result.NOT_IN_PARTY;
        p.members.remove(who);
        if (p.members.size() <= 1) {
            for (UUID last : p.members) byMember.remove(last);
            p.members.clear();
        } else if (p.leader.equals(who)) {
            p.leader = p.members.get(0);
        }
        return Result.OK;
    }

    public Result kick(UUID leader, UUID target) {
        Party p = byMember.get(leader);
        if (p == null) return Result.NOT_IN_PARTY;
        if (!p.leader.equals(leader)) return Result.NOT_LEADER;
        if (leader.equals(target)) return Result.SELF;
        if (p != byMember.get(target)) return Result.NOT_MEMBER;
        return leave(target);
    }

    public Result promote(UUID leader, UUID target) {
        Party p = byMember.get(leader);
        if (p == null) return Result.NOT_IN_PARTY;
        if (!p.leader.equals(leader)) return Result.NOT_LEADER;
        if (leader.equals(target)) return Result.SELF;
        if (p != byMember.get(target)) return Result.NOT_MEMBER;
        p.leader = target;
        return Result.OK;
    }

    /** 全部消す(サーバーが止まった時)。 */
    public void clear() {
        byMember.clear();
        invites.clear();
    }
}
