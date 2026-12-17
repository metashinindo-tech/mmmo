package com.mmmo.casino.table;

import com.mmmo.casino.Casino;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 札の机(ブラックジャック・ポーカー)の共通の進行(サーバー)。席は SeatZones.SEATS。空いた席の「賭ける所」を押すと座ってチップの枚数を賭ける(コインはその場で払う)。
 * 最初の賭けから BET_TICKS で締め切って配る(その間ほかの席も賭けられる = 皆でも 1 人でも遊べる。依頼者の決定 2026-11-21)。受付の間は「取り消し」で自分の賭けが戻る。
 * 払い戻しは勝ち負けが決まった時に足す。勝負の途中で抜けた人の賭けは戻らない。
 */
public abstract class SeatTable implements TableGame {

    public static final int IDLE = 0, BETTING = 1, PLAYING = 2, DEALER = 3, RESULT = 4;
    /** 席の様子(ACTING = まだ選んでいる)と結果。 */
    public static final int ACTING = 1, STOOD = 2, BUST = 3, NATURAL = 4;
    public static final int NONE = 0, WIN = 1, LOSE = 2, PUSH = 3;
    /** 1 席の賭けの上限(コイン)と、受付(最初の賭けから 7 秒。依頼者の決定 2026-11-23)・結果を見せる長さ(tick)。私の判断の初期値。 */
    public static final int BET_MAX = 100, BET_TICKS = 140, RESULT_TICKS = 120;

    protected static final class Seat {
        ServerPlayer player;
        int bet, state, outcome, mask;
        long win;
        final List<Integer> cards = new ArrayList<>();

        void clear() {
            player = null;
            bet = state = outcome = mask = 0;
            win = 0;
            cards.clear();
        }
    }

    protected final TableSpot spot;
    protected final Seat[] seats = new Seat[SeatZones.SEATS];
    protected final List<Integer> dealer = new ArrayList<>();
    protected int phase = IDLE, timer, turn = -1;
    private int[] deck = new int[0];
    private int next;

    protected SeatTable(TableSpot spot) {
        this.spot = spot;
        for (int i = 0; i < seats.length; i++) seats[i] = new Seat();
    }

    // ---- 見る(GameTest)

    public int phase() {
        return phase;
    }

    public int turn() {
        return turn;
    }

    public int timer() {
        return timer;
    }

    public List<Integer> dealerCards() {
        return dealer;
    }

    public List<Integer> cards(int seat) {
        return seats[seat].cards;
    }

    public int bet(int seat) {
        return seats[seat].bet;
    }

    public int state(int seat) {
        return seats[seat].state;
    }

    public int outcome(int seat) {
        return seats[seat].outcome;
    }

    public long win(int seat) {
        return seats[seat].win;
    }

    public ServerPlayer sitter(int seat) {
        return seats[seat].player;
    }

    /** 次に配る札を決めておく(GameTest。前から順に配る)。 */
    public void stack(int... cards) {
        deck = cards.clone();
        next = 0;
    }

    @Override
    public boolean active() {
        return phase != IDLE;
    }

    // ---- 札

    protected void shuffle(ServerLevel level) {
        if (next < deck.length && deck.length < 52) return;   // 積んである札(GameTest)
        deck = Deck52.shuffled(level.random);
        next = 0;
    }

    protected int draw(ServerLevel level) {
        if (next >= deck.length) {
            deck = Deck52.shuffled(level.random);
            next = 0;
        }
        return deck[next++];
    }

    // ---- 押す

    @Override
    public void click(ServerPlayer p, double u, double v) {
        int zone = SeatZones.zoneAt(spot.kind(), u, v);
        if (zone < 0) return;
        ServerLevel level = p.serverLevel();
        if (zone == SeatZones.CHIP) {
            CasinoTables.nextChip(p);
            send(p);
            return;
        }
        if (zone == SeatZones.CLEAR) {
            if (phase != BETTING) return;
            for (Seat s : seats) if (s.player == p) {
                Casino.addCoins(p, s.bet);
                s.clear();
            }
            if (seated() == 0) phase = IDLE;
            CasinoTables.broadcast(level, spot, this);
            return;
        }
        int seat = SeatZones.seat(zone), part = SeatZones.part(zone);
        if (part == SeatZones.BET) placeBet(p, seat);
        else if (seats[seat].player == p) act(level, seat, part);
        CasinoTables.broadcast(level, spot, this);
    }

    private void placeBet(ServerPlayer p, int seat) {
        if (phase != IDLE && phase != BETTING) {
            p.displayClientMessage(Component.translatable("mmmo.casino.table.wait"), true);
            return;
        }
        Seat s = seats[seat];
        if (s.player != null && s.player != p) {
            p.displayClientMessage(Component.translatable("mmmo.casino.table.taken"), true);
            return;
        }
        for (Seat o : seats) if (o != s && o.player == p) return;   // 1 人 1 席
        int amount = CasinoTables.chip(p);
        if (s.bet + amount > BET_MAX) {
            p.displayClientMessage(Component.translatable("mmmo.casino.table.bet_max", BET_MAX), true);
            return;
        }
        if (!Casino.spendCoins(p, amount)) {
            p.displayClientMessage(Component.translatable("mmmo.casino.no_coins"), true);
            return;
        }
        s.player = p;
        s.bet += amount;
        if (phase == IDLE) {
            phase = BETTING;
            timer = BET_TICKS;
            dealer.clear();
            turn = -1;
        }
        p.serverLevel().playSound(null, spot.origin(), SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.4F, 1.6F);
    }

    protected int seated() {
        int n = 0;
        for (Seat s : seats) if (s.player != null) n++;
        return n;
    }

    /** 自分の席の操作の枠を押した。 */
    protected abstract void act(ServerLevel level, int seat, int part);

    /** 受付を締め切って配る。 */
    protected abstract void deal(ServerLevel level);

    /** 勝負の間の毎 tick(timer が 0 になった時)。 */
    protected abstract void step(ServerLevel level);

    @Override
    public void tick(ServerLevel level) {
        if (phase == IDLE) return;
        if (phase == PLAYING && idle(level)) return;
        if (--timer > 0) return;
        if (phase == BETTING) {
            shuffle(level);
            deal(level);
        } else if (phase == RESULT) {
            for (Seat s : seats) s.clear();
            dealer.clear();
            turn = -1;
            phase = IDLE;
        } else {
            step(level);
        }
        CasinoTables.broadcast(level, spot, this);
    }

    /** 勝負の間の毎 tick(timer を待たずに進める時は true を返す)。 */
    protected boolean idle(ServerLevel level) {
        return false;
    }

    /** 結果の段へ(払い戻しを足して知らせる)。 */
    protected void finish(ServerLevel level) {
        phase = RESULT;
        timer = RESULT_TICKS;
        turn = -1;
        for (Seat s : seats) {
            if (s.player == null) continue;
            s.outcome = s.win > s.bet ? WIN : s.win == s.bet ? PUSH : LOSE;
            if (s.player.hasDisconnected()) continue;
            Casino.addCoins(s.player, s.win);
            s.player.displayClientMessage(s.win > 0 ? Component.translatable("mmmo.casino.table.won", s.win, Casino.coins(s.player))
                    : Component.translatable("mmmo.casino.table.lost", Casino.coins(s.player)), true);
        }
    }

    @Override
    public void logout(ServerPlayer p) {
        if (phase != BETTING) return;
        for (Seat s : seats) if (s.player == p) {
            Casino.addCoins(p, s.bet);
            s.clear();
        }
        if (seated() == 0) phase = IDLE;
    }

    /** 配り手の札を、今見せてよい形で(伏せた札は -1)。 */
    protected abstract int[] shownDealer();

    /** 席の捨てる印を q に見せてよいか(ポーカー)。 */
    protected boolean showMask(Seat s, ServerPlayer q) {
        return s.player == q || phase == RESULT;
    }

    @Override
    public void send(ServerPlayer q) {
        if (q.connection == null) return;
        List<CardTableStatePayload.Seat> list = new ArrayList<>();
        for (Seat s : seats) {
            int[] cards = new int[s.cards.size()];
            for (int i = 0; i < cards.length; i++) cards[i] = s.cards.get(i);
            list.add(new CardTableStatePayload.Seat(s.player == null ? "" : s.player.getGameProfile().getName(), s.bet, cards, s.state, s.outcome, s.win, showMask(s, q) ? s.mask : 0));
        }
        PacketDistributor.sendToPlayer(q, new CardTableStatePayload(spot.index(), phase, timer, turn, shownDealer(), list, CasinoTables.chip(q), Casino.coins(q)));
    }
}
