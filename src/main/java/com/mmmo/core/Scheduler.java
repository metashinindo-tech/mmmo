package com.mmmo.core;

import com.mmmo.Mmmo;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * 少し後で何かをする予約表(サーバー)。演出の段取り(予兆 → 着弾)や、時間差の処理に使う。
 * 予約した処理の中では、相手がもう死んでいないか・いなくなっていないかを必ず確かめること。
 * サーバーのスレッドからだけ呼ぶ。サーバーが止まったら予約は全部捨てる(入る経路と解く経路の対)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Scheduler {

    /** seq = 予約した順(同じ時刻の物は予約した順に動かす)。 */
    private record Task(long at, long seq, ServerLevel level, Runnable run) {}

    /**
     * 時刻の早い順の列(依頼者の指示 2026-11-27「軽くできそうな処理」: 前は毎 tick 全部の予約を見て、途中を消していた。
     * 予約が多い戦闘の間は tick ごとに予約の数だけ手間が掛かった。今は来た物だけを取り出す)。
     */
    private static final PriorityQueue<Task> TASKS = new PriorityQueue<>(Comparator.comparingLong(Task::at).thenComparingLong(Task::seq));
    private static long now, seq;

    private Scheduler() {}

    /** ticks 後(最短 1)に run を実行する。level が閉じていたら実行しない。 */
    public static void later(ServerLevel level, int ticks, Runnable run) {
        TASKS.add(new Task(now + Math.max(1, ticks), seq++, level, run));
    }

    /** 待っている予約の数(テスト用)。 */
    public static int pending() {
        return TASKS.size();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        now++;
        if (TASKS.isEmpty()) return;
        List<Task> due = new ArrayList<>();
        while (!TASKS.isEmpty() && TASKS.peek().at() <= now) due.add(TASKS.poll());
        for (Task t : due) {
            if (t.level().getServer() != event.getServer()) continue;
            try {
                t.run().run();
            } catch (RuntimeException e) {
                Mmmo.LOGGER.error("予約した処理が失敗", e);
            }
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        TASKS.clear();
    }
}
