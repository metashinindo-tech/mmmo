package com.mmmo.mob.fx;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 攻撃の予兆の赤いエリアを出す・消す(サーバー)。出した持ち主を覚えておき、技が止まった時(MoveGoal.stop)に消す。
 * 状態はメモリだけ(見た目だけの物。消し忘れてもクライアントが時間で消す)。
 */
public final class Telegraphs {

    /** 届く距離(ブロック)。 */
    public static final double RANGE = 64.0;
    /** 予兆を出している持ち主(実体の ID)。 */
    private static final Set<Integer> ACTIVE = new HashSet<>();
    /** テスト用: 最後に出した予兆。 */
    public static TelegraphPayload last;
    /** テスト用: 持ち主ごとの最後の予兆(並んで動く他の試験の敵に上書きされない。古い物から 256 まで)。 */
    private static final java.util.Map<Integer, TelegraphPayload> LAST_BY_OWNER = new java.util.LinkedHashMap<>(16, 0.75F, false) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Integer, TelegraphPayload> e) {
            return size() > 256;
        }
    };

    /** テスト用: その持ち主が最後に出した予兆(無ければ null)。 */
    public static TelegraphPayload lastOf(int owner) {
        return LAST_BY_OWNER.get(owner);
    }

    private Telegraphs() {}

    /** ticks の後に発動する範囲を見せる。 */
    public static void show(Entity owner, Area area, int ticks) {
        show(owner, area, ticks, true);
    }

    /** record = 今の技の範囲として覚える(ボスの型の持ち味が使う。持ち味の予兆は覚えない)。 */
    public static void show(Entity owner, Area area, int ticks, boolean record) {
        if (!(owner.level() instanceof ServerLevel level) || ticks <= 0) return;
        if (record && owner instanceof com.mmmo.mob.MmmoMob rm) com.mmmo.mob.ai.BossTraits.record(rm, area);
        if (owner instanceof com.mmmo.mob.MmmoMob m) area = area.scaled(m.position(), m.sizeScale() * m.areaScale());   // 大きさの統一(2026-11-17)・ボスの型の範囲(2026-11-30)
        ACTIVE.add(owner.getId());
        last = new TelegraphPayload(owner.getId(), area, ticks);
        LAST_BY_OWNER.put(owner.getId(), last);
        PacketDistributor.sendToPlayersNear(level, null, area.x(), area.y(), area.z(), RANGE, last);
    }

    /**
     * 範囲の印(Moves.marker・markerTrack・攻城戦の弾。2026-12-10 に赤い粒の輪から統一)。大きさは渡した通り(広げない)、ボスの型の記録もしない。
     * elapsed >= 0 は動く印(同じ持ち主の前の動く印を置き換える)。clearable = 技が止まった時(clear)に消す持ち主として覚える。
     */
    public static void mark(Entity owner, Area area, int ticks, int elapsed, boolean clearable) {
        if (!(owner.level() instanceof ServerLevel level) || ticks <= 0) return;
        if (clearable) ACTIVE.add(owner.getId());
        last = new TelegraphPayload(owner.getId(), area, ticks, elapsed);
        LAST_BY_OWNER.put(owner.getId(), last);
        PacketDistributor.sendToPlayersNear(level, null, area.x(), area.y(), area.z(), RANGE, last);
    }

    /** 持ち主の予兆を全部消す(出していなければ何もしない)。 */
    public static void clear(Entity owner) {
        if (!ACTIVE.remove(owner.getId()) || !(owner.level() instanceof ServerLevel level)) return;
        PacketDistributor.sendToPlayersNear(level, null, owner.getX(), owner.getY(), owner.getZ(), RANGE * 2, TelegraphPayload.clear(owner.getId()));
    }

    public static boolean active(Entity owner) {
        return ACTIVE.contains(owner.getId());
    }
}
