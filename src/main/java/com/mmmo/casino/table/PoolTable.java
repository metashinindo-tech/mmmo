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
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 魔物レース・魔物の闘技の机の共通の進行(③ 依頼者の決定: 机の上のミニチュアの魔物。皆が同じ回に賭ける。倍率は強さで変わり、始まる前に強さと倍率を見せる)。
 * いつも次の回の顔ぶれ(出る魔物・強さ・倍率)が机に出ている(OPEN)。枠を押すとチップの枚数を賭け、最初の賭けから BET_TICKS で締め切る。
 * 締め切りで勝ちを決めて払い戻しをすぐ足し(抜けても失わない)、走り・戦いを見せ終えてから結果を知らせ、次の顔ぶれを出す。
 * 倍率 = RETURN ÷ 勝つ見込み(小数 1 桁で切り捨て、下限と上限あり)。払い戻し = 賭け × 倍率(端数は切り捨て)。
 */
public abstract class PoolTable implements TableGame {

    public static final int OPEN = 0, BETTING = 1, RUNNING = 2, RESULT = 3;
    /** 出る魔物の候補(リーフェとエルダの魔物。ミニチュアは client/casino/Miniatures が本物の模型を小さく描く)。 */
    public static final String[] ROSTER = {"meadow_slime", "plains_wolf", "horned_boar", "goblin", "flower_bee", "crystal_bison", "thorn_spider"};
    /** 払い戻しの割合の狙い(95 %)。1 つの相手に賭けられる上限・1 回の合計の上限(コイン)。受付(最初の賭けから 7 秒。依頼者の決定 2026-11-23)・結果を見せる長さ(tick)。私の判断の初期値。 */
    public static final double RETURN = 0.98;   // 2026-11-27: 0.95 → 0.98(「全体的にもう少し勝ちやすく」)
    public static final int OPTION_MAX = 100, TOTAL_MAX = 300, BET_TICKS = 140, RESULT_TICKS = 120;

    public record Bet(ServerPlayer player, int option, int amount) {}

    protected final TableSpot spot;
    protected final RandomSource random;
    protected final List<Bet> bets = new ArrayList<>();
    private final Map<ServerPlayer, Long> wins = new HashMap<>();
    protected int[] entrants, odds10, power, script = new int[0];
    protected double[] chance;
    protected int phase = OPEN, timer, winner = -1;

    protected PoolTable(TableSpot spot, RandomSource random) {
        this.spot = spot;
        this.random = random;
        newCard();
    }

    /** 次の回の顔ぶれ(entrants・power・chance)を決める。 */
    protected abstract void draw();

    /** 勝ち(winner)が決まった後、進み方(script)を作る。 */
    protected abstract void stage();

    /** 走り・戦いを見せる長さ(tick)。 */
    protected abstract int runTicks();

    /** 倍率の下限と上限(× 10)。 */
    protected abstract int[] oddsRange();

    private void newCard() {
        draw();
        odds10 = new int[chance.length];
        int[] range = oddsRange();
        for (int i = 0; i < chance.length; i++) odds10[i] = Math.max(range[0], Math.min(range[1], (int) Math.floor(RETURN * 10 / chance[i])));
        winner = -1;
        script = new int[0];
    }

    // ---- 見る(GameTest)

    public int phase() {
        return phase;
    }

    public int timer() {
        return timer;
    }

    public int winner() {
        return winner;
    }

    public int[] odds10() {
        return odds10;
    }

    public int[] entrants() {
        return entrants;
    }

    public double[] chance() {
        return chance;
    }

    public int[] script() {
        return script;
    }

    public int total(ServerPlayer p) {
        int n = 0;
        for (Bet b : bets) if (b.player() == p) n += b.amount();
        return n;
    }

    public int on(ServerPlayer p, int option) {
        for (Bet b : bets) if (b.player() == p && b.option() == option) return b.amount();
        return 0;
    }

    @Override
    public boolean active() {
        return phase != OPEN;
    }

    @Override
    public boolean always() {
        return true;
    }

    @Override
    public void click(ServerPlayer p, double u, double v) {
        int zone = PoolZones.zoneAt(spot.kind(), u, v);
        if (zone < 0) return;
        ServerLevel level = p.serverLevel();
        if (zone == PoolZones.CHIP) {
            CasinoTables.nextChip(p);
            send(p);
            return;
        }
        if (phase == RUNNING || phase == RESULT) {
            p.displayClientMessage(Component.translatable("mmmo.casino.table.wait"), true);
            return;
        }
        if (zone == PoolZones.CLEAR) {
            int back = total(p);
            if (back > 0) Casino.addCoins(p, back);
            bets.removeIf(b -> b.player() == p);
            if (bets.isEmpty()) phase = OPEN;
            CasinoTables.broadcast(level, spot, this);
            return;
        }
        int amount = CasinoTables.chip(p);
        if (on(p, zone) + amount > OPTION_MAX || total(p) + amount > TOTAL_MAX) {
            p.displayClientMessage(Component.translatable("mmmo.casino.table.limit", OPTION_MAX, TOTAL_MAX), true);
            return;
        }
        if (!Casino.spendCoins(p, amount)) {
            p.displayClientMessage(Component.translatable("mmmo.casino.no_coins"), true);
            return;
        }
        int had = on(p, zone);
        bets.removeIf(b -> b.player() == p && b.option() == zone);
        bets.add(new Bet(p, zone, had + amount));
        if (phase == OPEN) {
            phase = BETTING;
            timer = BET_TICKS;
        }
        level.playSound(null, spot.origin(), SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.4F, 1.6F);
        CasinoTables.broadcast(level, spot, this);
    }

    @Override
    public void logout(ServerPlayer p) {
        if (phase != BETTING) return;
        int back = total(p);
        if (back > 0) Casino.addCoins(p, back);
        bets.removeIf(b -> b.player() == p);
        if (bets.isEmpty()) phase = OPEN;
    }

    @Override
    public void tick(ServerLevel level) {
        if (phase == OPEN || --timer > 0) return;
        switch (phase) {
            case BETTING -> {
                // 締め切り: 見込みどおりに勝ちを決め、払い戻しをすぐ足す
                double roll = random.nextDouble(), sum = 0;
                winner = chance.length - 1;
                for (int i = 0; i < chance.length; i++) {
                    sum += chance[i];
                    if (roll < sum) {
                        winner = i;
                        break;
                    }
                }
                stage();
                wins.clear();
                for (Bet b : bets) if (b.option() == winner) wins.merge(b.player(), (long) b.amount() * odds10[winner] / 10, Long::sum);
                for (Map.Entry<ServerPlayer, Long> e : wins.entrySet()) if (!e.getKey().hasDisconnected()) Casino.addCoins(e.getKey(), e.getValue());
                phase = RUNNING;
                timer = runTicks();
                level.playSound(null, spot.origin(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.8F, 1.2F);
            }
            case RUNNING -> {
                phase = RESULT;
                timer = RESULT_TICKS;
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
                newCard();
                phase = OPEN;
            }
        }
        CasinoTables.broadcast(level, spot, this);
    }

    @Override
    public void send(ServerPlayer p) {
        if (p.connection == null) return;
        List<PoolStatePayload.Bet> list = new ArrayList<>();
        for (Bet b : bets) list.add(new PoolStatePayload.Bet(b.player().getGameProfile().getName(), b.option(), b.amount()));
        long win = wins.getOrDefault(p, 0L);
        long coins = Casino.coins(p) - (phase == RUNNING ? win : 0);
        boolean shown = phase == RUNNING || phase == RESULT;
        PacketDistributor.sendToPlayer(p, new PoolStatePayload(spot.index(), phase, timer, entrants, odds10, power, shown ? winner : -1, shown ? script : new int[0], list, CasinoTables.chip(p), coins,
                phase == RESULT ? win : 0));
    }

    /** ROSTER から n 体を重ならないように選ぶ。 */
    protected int[] pick(int n) {
        int[] all = new int[ROSTER.length];
        for (int i = 0; i < all.length; i++) all[i] = i;
        for (int i = all.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1), t = all[i];
            all[i] = all[j];
            all[j] = t;
        }
        return java.util.Arrays.copyOf(all, n);
    }
}
