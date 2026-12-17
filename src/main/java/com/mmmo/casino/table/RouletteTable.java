package com.mmmo.casino.table;

import com.mmmo.casino.Casino;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * ルーレットの机の進行(サーバー)。枠を押すとチップの枚数を賭ける(コインはその場で払う)。最初の賭けから BET_TICKS で締め切り、数字を決めて払い戻しを足し(抜けても失わない)、
 * 盤が回り終わってから結果を知らせる。受付の間は「取り消し」で自分の賭けが全部戻る。皆が同じ回に賭けられる(依頼者の決定 2026-11-21)。
 */
public class RouletteTable implements TableGame {

    public static final int IDLE = 0, BETTING = 1, SPINNING = 2, RESULT = 3;

    public record Bet(ServerPlayer player, int zone, int amount) {}

    private final TableSpot spot;
    private final List<Bet> bets = new ArrayList<>();
    private final Map<ServerPlayer, Long> wins = new HashMap<>();
    private int phase = IDLE, timer, result = -1;

    public RouletteTable(TableSpot spot) {
        this.spot = spot;
    }

    public int phase() {
        return phase;
    }

    public int result() {
        return result;
    }

    public int timer() {
        return timer;
    }

    /** p がこの回に賭けている合計。 */
    public int total(ServerPlayer p) {
        int n = 0;
        for (Bet b : bets) if (b.player() == p) n += b.amount();
        return n;
    }

    public int on(ServerPlayer p, int zone) {
        for (Bet b : bets) if (b.player() == p && b.zone() == zone) return b.amount();
        return 0;
    }

    @Override
    public boolean active() {
        return phase != IDLE;
    }

    @Override
    public void click(ServerPlayer p, double u, double v) {
        int zone = Roulette.zoneAt(u, v);
        if (zone < 0) return;
        ServerLevel level = p.serverLevel();
        if (zone == Roulette.CHIP) {
            CasinoTables.nextChip(p);
            send(p);
            return;
        }
        if (phase == SPINNING || phase == RESULT) {
            p.displayClientMessage(Component.translatable("mmmo.casino.table.wait"), true);
            return;
        }
        if (zone == Roulette.CLEAR) {
            refund(p);
            if (bets.isEmpty()) phase = IDLE;
            CasinoTables.broadcast(level, spot, this);
            return;
        }
        int amount = CasinoTables.chip(p);
        if (on(p, zone) + amount > Roulette.ZONE_MAX || total(p) + amount > Roulette.TOTAL_MAX) {
            p.displayClientMessage(Component.translatable("mmmo.casino.table.limit", Roulette.ZONE_MAX, Roulette.TOTAL_MAX), true);
            return;
        }
        if (!Casino.spendCoins(p, amount)) {
            p.displayClientMessage(Component.translatable("mmmo.casino.no_coins"), true);
            return;
        }
        int had = on(p, zone);
        bets.removeIf(b -> b.player() == p && b.zone() == zone);
        bets.add(new Bet(p, zone, had + amount));
        if (phase == IDLE) {
            phase = BETTING;
            timer = Roulette.BET_TICKS;
            result = -1;
        }
        level.playSound(null, spot.origin(), SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.4F, 1.6F);
        CasinoTables.broadcast(level, spot, this);
    }

    private void refund(ServerPlayer p) {
        int back = total(p);
        if (back > 0 && !p.hasDisconnected()) Casino.addCoins(p, back);
        bets.removeIf(b -> b.player() == p);
    }

    @Override
    public void logout(ServerPlayer p) {
        // 受付の間なら賭けを返す(抜ける前なので手元へ戻る)。締め切った後は払い戻しを足し終えている
        if (phase == BETTING) {
            int back = total(p);
            if (back > 0) Casino.addCoins(p, back);
            bets.removeIf(b -> b.player() == p);
            if (bets.isEmpty()) phase = IDLE;
        }
    }

    @Override
    public void tick(ServerLevel level) {
        if (phase == IDLE || --timer > 0) return;
        switch (phase) {
            case BETTING -> {
                // 締め切り: 数字を決め、払い戻しをすぐ足す
                result = level.random.nextInt(37);
                wins.clear();
                for (Bet b : bets) {
                    long pay = Roulette.back(b.zone(), result, b.amount());
                    if (pay > 0) wins.merge(b.player(), pay, Long::sum);
                }
                for (Map.Entry<ServerPlayer, Long> e : wins.entrySet()) if (!e.getKey().hasDisconnected()) Casino.addCoins(e.getKey(), e.getValue());
                phase = SPINNING;
                timer = Roulette.SPIN_TICKS;
                level.playSound(null, spot.origin(), SoundEvents.MINECART_RIDING, SoundSource.BLOCKS, 0.25F, 1.5F);
            }
            case SPINNING -> {
                phase = RESULT;
                timer = Roulette.RESULT_TICKS;
                List<ServerPlayer> told = new ArrayList<>();
                for (Bet b : bets) {
                    ServerPlayer q = b.player();
                    if (told.contains(q) || q.hasDisconnected()) continue;
                    told.add(q);
                    long win = wins.getOrDefault(q, 0L);
                    q.displayClientMessage(win > 0 ? Component.translatable("mmmo.casino.table.won", win, Casino.coins(q)) : Component.translatable("mmmo.casino.table.lost", Casino.coins(q)), true);
                }
            }
            default -> {
                bets.clear();
                wins.clear();
                phase = IDLE;
            }
        }
        CasinoTables.broadcast(level, spot, this);
    }

    @Override
    public void send(ServerPlayer p) {
        if (p.connection == null) return;
        List<RouletteStatePayload.Bet> list = new ArrayList<>();
        for (Bet b : bets) list.add(new RouletteStatePayload.Bet(b.player().getGameProfile().getName(), b.zone(), b.amount()));
        long win = wins.getOrDefault(p, 0L);
        // 回っている間は、払い戻しの前のコインを見せる
        long coins = Casino.coins(p) - (phase == SPINNING ? win : 0);
        PacketDistributor.sendToPlayer(p, new RouletteStatePayload(spot.index(), phase, timer, result, list, CasinoTables.chip(p), coins, phase == RESULT ? win : 0));
    }
}
