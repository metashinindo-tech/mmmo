package com.mmmo.casino.table;

import com.mmmo.casino.Casino;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 宝箱とミミックの机の進行(サーバー。決まりは MimicChests)。机は 1 人ずつ遊び、周りの人は見ている。
 * 待っている間に宝箱を押すと、チップの枚数を賭けて(コインはその場で払う)ミミックを置き、その箱を開け始める。溜めの後に中身が分かる。
 * 宝箱なら次を選ぶか「降りる」。ミミックなら賭けを失う。宝箱を全部開けたら自動で降りる。席を離れた・抜けた・長く選ばない時も降りる(開けた分は失わない)。
 * ミミックの場所は終わるまで送らない。
 */
public class MimicTable implements TableGame {

    public static final int IDLE = 0, OPENING = 1, PICK = 2, RESULT = 3;

    private final TableSpot spot;
    @Nullable
    private ServerPlayer owner;
    private int phase = IDLE, timer, mimics = MimicChests.MIMICS[1], mask, opened, picking = -1, sign, bitten = -1;
    private long bet, win;

    public MimicTable(TableSpot spot) {
        this.spot = spot;
    }

    public int phase() {
        return phase;
    }

    public int timer() {
        return timer;
    }

    public int mimics() {
        return mimics;
    }

    public int mask() {
        return mask;
    }

    public int opened() {
        return opened;
    }

    public int picking() {
        return picking;
    }

    public long bet() {
        return bet;
    }

    public long win() {
        return win;
    }

    @Nullable
    public ServerPlayer owner() {
        return owner;
    }

    /** テスト用: ミミックの場所を決める。 */
    public void rig(int mask) {
        this.mask = mask;
    }

    @Override
    public boolean active() {
        return phase != IDLE;
    }

    @Override
    public void click(ServerPlayer p, double u, double v) {
        int zone = MimicChests.zoneAt(u, v);
        if (zone < 0) return;
        ServerLevel level = p.serverLevel();
        if (zone == MimicChests.CHIP) {
            CasinoTables.nextChip(p);
            send(p);
            return;
        }
        boolean free = phase == IDLE || phase == RESULT;
        if (!free && owner != p) {
            p.displayClientMessage(Component.translatable("mmmo.casino.mimic.busy"), true);
            return;
        }
        if (zone == MimicChests.MIMIC_BTN) {
            if (!free) {
                p.displayClientMessage(Component.translatable("mmmo.casino.mimic.locked"), true);
                return;
            }
            mimics = MimicChests.nextMimics(mimics);
            CasinoTables.broadcast(level, spot, this);
            return;
        }
        if (zone == MimicChests.CASH) {
            if (phase == PICK && opened != 0) cashOut(level);
            return;
        }
        // 宝箱
        if (free) {
            int amount = CasinoTables.chip(p);
            if (!Casino.spendCoins(p, amount)) {
                p.displayClientMessage(Component.translatable("mmmo.casino.no_coins"), true);
                return;
            }
            owner = p;
            bet = amount;
            win = 0;
            opened = 0;
            bitten = -1;
            mask = MimicChests.place(level.random, mimics);
            open(level, zone);
            return;
        }
        if (phase == PICK && (opened >> zone & 1) == 0) open(level, zone);
    }

    private void open(ServerLevel level, int chest) {
        picking = chest;
        sign = MimicChests.sign(level.random, (mask >> chest & 1) != 0);
        phase = OPENING;
        timer = MimicChests.SUSPENSE_TICKS;
        CasinoTables.broadcast(level, spot, this);
    }

    /** 溜めが終わった: 中身を決める。 */
    private void reveal(ServerLevel level) {
        int chest = picking;
        picking = -1;
        if ((mask >> chest & 1) != 0) {
            bitten = chest;
            win = 0;
            phase = RESULT;
            timer = MimicChests.RESULT_TICKS;
            if (owner != null && !owner.hasDisconnected()) owner.displayClientMessage(Component.translatable("mmmo.casino.mimic.bitten", Casino.coins(owner)), true);
            return;
        }
        opened |= 1 << chest;
        if (MimicChests.cleared(opened, mimics)) {
            cashOut(level);
            return;
        }
        phase = PICK;
        timer = MimicChests.PICK_TIMEOUT;
    }

    private void cashOut(ServerLevel level) {
        win = MimicChests.payout(bet, Integer.bitCount(opened), mimics);
        if (owner != null) {
            Casino.addCoins(owner, win);
            if (!owner.hasDisconnected()) owner.displayClientMessage(Component.translatable("mmmo.casino.table.won", win, Casino.coins(owner)), true);
        }
        picking = -1;
        phase = RESULT;
        timer = MimicChests.RESULT_TICKS;
        CasinoTables.broadcast(level, spot, this);
    }

    @Override
    public void logout(ServerPlayer p) {
        if (owner != p) return;
        ServerLevel level = p.serverLevel();
        if (phase == OPENING) reveal(level);
        if (phase == PICK) cashOut(level);
        owner = null;
    }

    @Override
    public void tick(ServerLevel level) {
        if (phase == IDLE) return;
        // 遊んでいる人が席を離れたら降りる(溜めの途中なら中身を決めてから)
        if ((phase == OPENING || phase == PICK) && (owner == null || !CasinoTables.present(owner, spot))) {
            if (phase == OPENING) reveal(level);
            if (phase == PICK) cashOut(level);
            CasinoTables.broadcast(level, spot, this);
            return;
        }
        if (--timer > 0) return;
        switch (phase) {
            case OPENING -> reveal(level);
            case PICK -> cashOut(level);
            default -> {
                phase = IDLE;
                owner = null;
                opened = 0;
                mask = 0;
                bitten = -1;
                bet = 0;
                win = 0;
            }
        }
        CasinoTables.broadcast(level, spot, this);
    }

    @Override
    public void send(ServerPlayer p) {
        if (p.connection == null) return;
        String name = owner == null ? "" : owner.getGameProfile().getName();
        PacketDistributor.sendToPlayer(p, new MimicStatePayload(spot.index(), phase, timer, name, bet, mimics, opened, picking, phase == OPENING ? sign : 0,
                phase == RESULT ? mask : 0, bitten, phase == RESULT ? win : 0, CasinoTables.chip(p), Casino.coins(p)));
    }
}
