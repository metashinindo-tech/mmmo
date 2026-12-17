package com.mmmo.casino.table;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * ポーカーの机の進行(決まりは PokerHands。配り手と 5 枚、1 回だけ替える)。配ると全員が同時に、捨てる札を押して印を付け(もう一度押すと戻る)、「決定」で替える。
 * 全員が決めるか DRAW_TICKS が過ぎると(押していない人は印の札を替える)、配り手も決まった替え方で替えて開ける。配り手の札は開けるまで伏せたまま。
 */
public class PokerTable extends SeatTable {

    /** 替える札を選ぶ持ち時間(25 秒)と、配り手が開けるまでの間(tick)。私の判断の初期値。 */
    public static final int DRAW_TICKS = 500, SHOW_TICKS = 24;

    private boolean revealed;

    public PokerTable(TableSpot spot) {
        super(spot);
    }

    @Override
    protected void deal(ServerLevel level) {
        revealed = false;
        dealer.clear();
        for (int i = 0; i < 5; i++) {
            for (Seat s : seats) if (s.player != null) s.cards.add(draw(level));
            dealer.add(draw(level));
        }
        for (Seat s : seats) if (s.player != null) s.state = ACTING;
        phase = PLAYING;
        timer = DRAW_TICKS;
        level.playSound(null, spot.origin(), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.2F);
    }

    @Override
    protected void act(ServerLevel level, int seat, int part) {
        Seat s = seats[seat];
        if (phase != PLAYING || s.state != ACTING) return;
        if (part >= SeatZones.CARD && part < SeatZones.CARD + 5) {
            s.mask ^= 1 << (part - SeatZones.CARD);
        } else if (part == SeatZones.CONFIRM) {
            exchange(level, s);
            boolean all = true;
            for (Seat o : seats) all &= o.player == null || o.state != ACTING;
            if (all) toDealer();
        }
    }

    /** 印の札を替える。 */
    private void exchange(ServerLevel level, Seat s) {
        for (int i = 0; i < 5; i++) if ((s.mask >> i & 1) != 0) s.cards.set(i, draw(level));
        s.state = STOOD;
        level.playSound(null, spot.origin(), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.4F);
    }

    private void toDealer() {
        phase = DEALER;
        timer = SHOW_TICKS;
    }

    @Override
    protected void step(ServerLevel level) {
        if (phase == PLAYING) {
            for (Seat s : seats) if (s.player != null && s.state == ACTING) exchange(level, s);
            toDealer();
            return;
        }
        // 配り手が替えて開ける
        int[] d = hand(dealer);
        boolean[] keep = PokerHands.hold(d);
        for (int i = 0; i < 5; i++) if (!keep[i]) dealer.set(i, draw(level));
        revealed = true;
        d = hand(dealer);
        for (Seat s : seats) if (s.player != null) s.win = PokerHands.payout(s.bet, hand(s.cards), d);
        finish(level);
    }

    private static int[] hand(java.util.List<Integer> cards) {
        int[] out = new int[cards.size()];
        for (int i = 0; i < out.length; i++) out[i] = cards.get(i);
        return out;
    }

    @Override
    protected int[] shownDealer() {
        int[] out = new int[dealer.size()];
        for (int i = 0; i < out.length; i++) out[i] = revealed ? dealer.get(i) : -1;
        return out;
    }
}
