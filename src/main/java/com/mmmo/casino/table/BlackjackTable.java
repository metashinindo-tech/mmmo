package com.mmmo.casino.table;

import com.mmmo.casino.Casino;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * ブラックジャックの机の進行(決まりは Blackjack)。配ると席の順に番が回り、番の人が「引く・止める・倍」を押す(TURN_TICKS 押さない・席を離れると止める)。
 * 倍 = 最初の 2 枚の時だけ、賭けと同じ枚数を足して 1 枚だけ引いて止める。全員が終わると配り手が伏せた札を開け、17 以上になるまで DEALER_STEP ごとに 1 枚引く。
 */
public class BlackjackTable extends SeatTable {

    /** 番の持ち時間(20 秒)と、配り手が 1 枚めくる間(tick)。私の判断の初期値。 */
    public static final int TURN_TICKS = 400, DEALER_STEP = 16;

    private boolean revealed;

    public BlackjackTable(TableSpot spot) {
        super(spot);
    }

    @Override
    protected void deal(ServerLevel level) {
        revealed = false;
        dealer.clear();
        for (int round = 0; round < 2; round++) {
            for (Seat s : seats) if (s.player != null) s.cards.add(draw(level));
            dealer.add(draw(level));
        }
        for (Seat s : seats) if (s.player != null) s.state = Blackjack.natural(s.cards) ? NATURAL : ACTING;
        level.playSound(null, spot.origin(), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.2F);
        // 配り手が最初の 2 枚で 21 なら、すぐ開けて終わり
        if (Blackjack.natural(dealer)) {
            settle(level);
            return;
        }
        phase = PLAYING;
        turn = -1;
        advance(level);
    }

    /** 次の番へ(もう居なければ配り手の番)。 */
    private void advance(ServerLevel level) {
        for (int i = turn + 1; i < seats.length; i++) {
            if (seats[i].player != null && seats[i].state == ACTING) {
                turn = i;
                timer = TURN_TICKS;
                return;
            }
        }
        turn = -1;
        phase = DEALER;
        timer = DEALER_STEP;
    }

    @Override
    protected void act(ServerLevel level, int seat, int part) {
        if (phase != PLAYING || seat != turn) return;
        Seat s = seats[seat];
        if (part == SeatZones.HIT) {
            hit(level, s);
            if (s.state == ACTING) timer = TURN_TICKS;
            else advance(level);
        } else if (part == SeatZones.STAND) {
            s.state = STOOD;
            advance(level);
        } else if (part == SeatZones.DOUBLE) {
            if (s.cards.size() != 2) return;
            if (!Casino.spendCoins(s.player, s.bet)) {
                s.player.displayClientMessage(Component.translatable("mmmo.casino.no_coins"), true);
                return;
            }
            s.bet *= 2;
            hit(level, s);
            if (s.state == ACTING) s.state = STOOD;
            advance(level);
        }
    }

    private void hit(ServerLevel level, Seat s) {
        s.cards.add(draw(level));
        int total = Blackjack.total(s.cards);
        if (total > 21) s.state = BUST;
        else if (total == 21) s.state = STOOD;
        level.playSound(null, spot.origin(), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.4F);
    }

    @Override
    protected boolean idle(ServerLevel level) {
        // 番の人が席を離れたら止める
        if (turn >= 0 && !CasinoTables.present(seats[turn].player, spot)) {
            seats[turn].state = STOOD;
            advance(level);
            CasinoTables.broadcast(level, spot, this);
        }
        return false;
    }

    @Override
    protected void step(ServerLevel level) {
        if (phase == PLAYING) {
            // 持ち時間が切れた
            if (turn >= 0) seats[turn].state = STOOD;
            advance(level);
            return;
        }
        // 配り手: まず伏せた札を開け、止めた席があれば 17 以上まで引く
        if (!revealed) {
            revealed = true;
            timer = DEALER_STEP;
            level.playSound(null, spot.origin(), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.0F);
            return;
        }
        boolean anyone = false;
        for (Seat s : seats) anyone |= s.player != null && s.state == STOOD;
        if (anyone && Blackjack.total(dealer) < Blackjack.DEALER_STAND) {
            dealer.add(draw(level));
            timer = DEALER_STEP;
            level.playSound(null, spot.origin(), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.0F);
            return;
        }
        settle(level);
    }

    private void settle(ServerLevel level) {
        revealed = true;
        for (Seat s : seats) if (s.player != null) s.win = Blackjack.payout(s.bet, s.cards, dealer);
        finish(level);
    }

    @Override
    protected int[] shownDealer() {
        int[] out = new int[dealer.size()];
        for (int i = 0; i < out.length; i++) out[i] = i == 1 && !revealed ? -1 : dealer.get(i);
        return out;
    }
}
