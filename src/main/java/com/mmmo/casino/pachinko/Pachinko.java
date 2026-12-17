package com.mmmo.casino.pachinko;

import com.mmmo.Mmmo;
import com.mmmo.casino.Casino;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.MilfenLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * ピンボール台(依頼者の指示 2026-11-26「パチンコはピンボールに変えて」。置き換え: パチンコは無くした。台のブロックと場所はパチンコのまま)。
 * 依頼者の決定: 左クリック = 左のフリッパー、右クリック = 右のフリッパー、点数でコイン、今の縦の台、6 台とも。
 * <ul>
 *   <li>盤面を右クリック: コイン PinballBoard.GAME_COINS 枚で玉 BALLS 個の 1 回を始める。台は 1 人ずつ(スロットと同じ決まりで空く)</li>
 *   <li>玉の動きは PinballBoard(純関数)。遊ぶ人のクライアントが先に動かして入力を送り(PinballInputPayload: 入力が変わった刻みと、ここまで送ったという刻み)、
 *       サーバーは届いた入力で同じ計算をやり直して点数を決める。入力が LAG_MAX_SUB(2 秒。2026-11-26 の総点検で 5 秒から縮めた: 改造したクライアントが入力を遅らせて先の動きを試せる幅を狭める)より遅れたら、押していないものとして進める。クライアントは実際の時刻で進めるので、サーバーより AHEAD_SUB(2 秒)先までは受け付ける</li>
 *   <li>周りの人には、サーバーが進めた所までの入力を送る(PachinkoPayload.COMMIT)。周りの人のクライアントも同じ計算で玉を描く</li>
 *   <li>終わったら点数をコインにする(PinballBoard.payout)。台を離れる・抜けると、その時の点数で終わる</li>
 * </ul>
 * 盤面の絵とフリッパーの入力は client/casino/PachinkoRender。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Pachinko {

    /** 台 1 つの場所(左下のブロックと正面の向き)。 */
    public record Spot(BlockPos origin, Direction facing) {
        /** 盤面の真ん中(世界の点)。 */
        public Vec3 center() {
            Direction right = facing.getCounterClockWise();
            return new Vec3(origin.getX() + 0.5 + right.getStepX() * 0.5, origin.getY() + 1.0, origin.getZ() + 0.5 + right.getStepZ() * 0.5);
        }
    }

    public static final List<Spot> SPOTS = build();
    public static final double WATCH = 40;
    /** 入力の遅れの上限(刻み。これより遅れた分は押していないものとして進める)と、先の刻みとして受け付ける幅。 */
    public static final int LAG_MAX_SUB = 2 * 20 * PinballBoard.SUB, AHEAD_SUB = 2 * 20 * PinballBoard.SUB;
    /** 全員に知らせる払い戻し(コイン。これ以上)。 */
    public static final long ANNOUNCE = 100;

    private static final class Machine {
        ServerPlayer user;
        long touched, startTick;
        PinballBoard.Game game;
        long seed;
        int ack, bits;
        final TreeMap<Integer, Integer> pending = new TreeMap<>();
        /** 進めた入力の変わり目(刻み, ビット)。途中から見に来た人へ送る。 */
        final List<int[]> history = new ArrayList<>();
        final Set<UUID> watchers = new HashSet<>();
        /** 最後の 1 回の点数とコイン(GameTest)。 */
        long lastScore = -1, lastCoins = -1;
    }

    private static final Map<BlockPos, Machine> MACHINES = new HashMap<>();

    private Pachinko() {}

    private static List<Spot> build() {
        List<Spot> out = new ArrayList<>();
        // 城の型は 180 度回して置く: 型の西向き(客は東を向く)は世界の東向き
        for (int[] m : MilfenLayout.CASINO_PACHINKO) out.add(new Spot(new BlockPos(MilfenLayout.castleX(m[0]), MilfenLayout.CASINO_Y, MilfenLayout.castleZ(m[1])), Direction.EAST));
        return List.copyOf(out);
    }

    private static Machine machine(BlockPos origin) {
        return MACHINES.computeIfAbsent(origin.immutable(), k -> new Machine());
    }

    // ---- 見る(GameTest)

    public static ServerPlayer user(BlockPos origin) {
        return machine(origin).user;
    }

    /** 今の 1 回(無ければ null)。 */
    public static PinballBoard.Game game(BlockPos origin) {
        return machine(origin).game;
    }

    public static long seed(BlockPos origin) {
        return machine(origin).seed;
    }

    /** 最後に終わった 1 回の点数とコイン(まだ無ければ -1)。 */
    public static long[] last(BlockPos origin) {
        Machine m = machine(origin);
        return new long[] {m.lastScore, m.lastCoins};
    }

    // ---- 押す

    private static boolean holds(Machine m, BlockPos origin, long now) {
        ServerPlayer o = m.user;
        return o != null && !o.hasDisconnected() && !o.isRemoved() && o.isAlive() && o.distanceToSqr(Vec3.atCenterOf(origin)) <= Casino.SLOT_REACH * Casino.SLOT_REACH
                && now - m.touched < Casino.SLOT_IDLE_TICKS;
    }

    /** 盤面を右クリックした: 1 回を始める(遊んでいる間は何もしない。フリッパーはクライアントが入力として送る)。使えたら true。 */
    public static boolean use(ServerPlayer p, BlockPos origin) {
        return use(p, origin, p.serverLevel().getGameTime());
    }

    public static boolean use(ServerPlayer p, BlockPos origin, long now) {
        Machine m = machine(origin);
        ServerLevel level = p.serverLevel();
        if (m.user != null && m.user != p) {
            if (holds(m, origin, now)) {
                p.displayClientMessage(Component.translatable("mmmo.casino.slot.busy"), true);
                return false;
            }
            release(level, origin, m);
        }
        m.user = p;
        m.touched = now;
        if (m.game != null) return true;
        if (!Casino.spendCoins(p, PinballBoard.GAME_COINS)) {
            p.displayClientMessage(Component.translatable("mmmo.casino.no_coins"), true);
            return false;
        }
        m.seed = level.random.nextLong();
        m.game = PinballBoard.start(m.seed);
        m.startTick = now;
        m.ack = 0;
        m.bits = 0;
        m.pending.clear();
        m.history.clear();
        m.watchers.clear();
        level.playSound(null, origin, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.4F);
        for (ServerPlayer q : level.players()) {
            if (q.connection == null || q.distanceToSqr(Vec3.atCenterOf(origin)) > WATCH * WATCH) continue;
            m.watchers.add(q.getUUID());
            sync(q, origin, m, PachinkoPayload.START);
        }
        return true;
    }

    /** 遊んでいる人の入力(changes = 刻み, ビットの組。ack = ここまでの刻みは全部送った)。 */
    public static void input(ServerPlayer p, BlockPos origin, int[] changes, int ack) {
        input(p, origin, changes, ack, p.serverLevel().getGameTime());
    }

    public static void input(ServerPlayer p, BlockPos origin, int[] changes, int ack, long now) {
        Machine m = MACHINES.get(origin);
        if (m == null || m.user != p || m.game == null) return;
        int limit = (int) ((now - m.startTick) * PinballBoard.SUB) + AHEAD_SUB;
        int last = m.pending.isEmpty() ? m.game.t : Math.max(m.game.t, m.pending.lastKey());
        for (int i = 0; i + 1 < changes.length; i += 2) {
            int sub = changes[i];
            if (sub < last || sub > limit) continue;   // もう進めた所・先すぎる所は受け付けない
            m.pending.put(sub, changes[i + 1] & 7);
            last = sub;
        }
        m.ack = Math.max(m.ack, Math.min(ack, limit));
        m.touched = now;
    }

    /** 台を空ける(遊んでいれば、その時の点数で終わる)。 */
    private static void release(ServerLevel level, BlockPos origin, Machine m) {
        if (m.game != null) settle(level, origin, m);
        m.user = null;
    }

    /** 1 回を終わらせて、点数をコインにする。 */
    private static void settle(ServerLevel level, BlockPos origin, Machine m) {
        PinballBoard.Game g = m.game;
        m.game = null;
        long coins = PinballBoard.payout(g.score);
        ServerPlayer p = m.user;
        m.lastScore = g.score;
        m.lastCoins = coins;
        if (p != null) Casino.addCoins(p, coins);   // 抜ける時も払う
        if (p != null && !p.hasDisconnected()) {
            p.displayClientMessage(Component.translatable("mmmo.casino.pachinko.result", String.format("%,d", g.score), coins, Casino.coins(p)), true);
            if (coins >= ANNOUNCE)
                level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("mmmo.casino.pachinko.super", p.getDisplayName(), String.format("%,d", g.score), coins), false);
        }
        for (ServerPlayer q : level.players()) {
            if (q.connection == null || q.distanceToSqr(Vec3.atCenterOf(origin)) > WATCH * WATCH) continue;
            PacketDistributor.sendToPlayer(q, new PachinkoPayload(origin, PachinkoPayload.END, m.seed, g.t, new int[0], name(m), g.score, coins, q == p ? Casino.coins(q) : -1));
        }
        m.watchers.clear();
    }

    private static String name(Machine m) {
        return m.user == null ? "" : m.user.getGameProfile().getName();
    }

    /** 見に来た人へ: 種と、進めた所までの入力の全部。 */
    private static void sync(ServerPlayer q, BlockPos origin, Machine m, int kind) {
        if (m.history.size() > PachinkoPayload.MAX_CHANGES) return;   // 長すぎる回は途中から来た人へ送らない(次の回から見える)
        int[] all = new int[m.history.size() * 2];
        for (int i = 0; i < m.history.size(); i++) {
            all[i * 2] = m.history.get(i)[0];
            all[i * 2 + 1] = m.history.get(i)[1];
        }
        PacketDistributor.sendToPlayer(q, new PachinkoPayload(origin, kind, m.seed, m.game.t, all, name(m), m.game.score, 0, q == m.user ? Casino.coins(q) : -1));
    }

    // ---- 進める

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level)) return;
        for (Spot s : SPOTS) if (MACHINES.containsKey(s.origin())) tick(level, s.origin(), level.getGameTime());
    }

    /** 台 1 つを now(ゲームの時刻)まで進める。 */
    public static void tick(ServerLevel level, BlockPos origin, long now) {
        Machine m = machine(origin);
        if (m.user != null && !holds(m, origin, now)) {
            release(level, origin, m);
            return;
        }
        if (m.game == null) return;
        PinballBoard.Game g = m.game;
        int elapsed = (int) ((now - m.startTick) * PinballBoard.SUB);
        int target = Math.max(Math.min(m.ack, elapsed), elapsed - LAG_MAX_SUB);
        List<int[]> window = new ArrayList<>();
        while (g.t < target && !g.over) {
            while (!m.pending.isEmpty() && m.pending.firstKey() <= g.t) {
                int bits = m.pending.pollFirstEntry().getValue();
                if (bits != m.bits) {
                    m.bits = bits;
                    int[] c = {g.t, bits};
                    window.add(c);
                    m.history.add(c);
                }
            }
            PinballBoard.step(g, m.bits);
        }
        if (g.over) {
            settle(level, origin, m);
            return;
        }
        // 周りの人へ: 進めた所までの入力(初めて来た人には全部)
        int[] changes = new int[window.size() * 2];
        for (int i = 0; i < window.size(); i++) {
            changes[i * 2] = window.get(i)[0];
            changes[i * 2 + 1] = window.get(i)[1];
        }
        Vec3 at = Vec3.atCenterOf(origin);
        for (ServerPlayer q : level.players()) {
            if (q.connection == null) continue;
            boolean near = q.distanceToSqr(at) <= WATCH * WATCH;
            if (!near) {
                m.watchers.remove(q.getUUID());
                continue;
            }
            if (m.watchers.add(q.getUUID())) sync(q, origin, m, PachinkoPayload.SYNC);
            else PacketDistributor.sendToPlayer(q, new PachinkoPayload(origin, PachinkoPayload.COMMIT, m.seed, g.t, changes, name(m), g.score, 0, -1));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(p.level() instanceof ServerLevel level)) return;
        for (Map.Entry<BlockPos, Machine> e : MACHINES.entrySet()) {
            Machine m = e.getValue();
            if (m.user == p) release(level, e.getKey(), m);
        }
    }
}
