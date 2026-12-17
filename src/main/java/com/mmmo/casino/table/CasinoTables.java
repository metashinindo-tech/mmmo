package com.mmmo.casino.table;

import com.mmmo.Mmmo;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.MilfenLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * カジノの遊びの机の全部(依頼者の決定 2026-11-21。ミルフェンの城の本館の右。場所は world/MilfenLayout.CASINO_TABLES)。
 * 机のブロック(CasinoTableBlock)を押すと、その机の遊び(TableGame)へ机の上の座標を渡す。遊びの様子は机の周り WATCH ブロックの人へ送る(描くのは client/casino/TableRender)。
 * チップ(1 回に置く枚数)は人ごとに持ち、机の「チップ」の枠を押すたびに CHIPS を順に切り替える。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class CasinoTables {

    public static final List<TableSpot> ALL = build();
    /** チップの段(コイン)。私の判断の初期値。 */
    public static final int[] CHIPS = {1, 5, 10, 50};
    /** 様子を送る距離と、遊びの途中に送り直す間隔(tick。後から来た人のため)。 */
    public static final double WATCH = 48;
    public static final int RESEND_EVERY = 40;

    private static final Map<Integer, TableGame> GAMES = new HashMap<>();
    private static final Map<UUID, Integer> CHIP = new HashMap<>();

    private CasinoTables() {}

    private static List<TableSpot> build() {
        List<TableSpot> out = new ArrayList<>();
        // 城の型は 180 度回して置く: 型の東(客 → 配り手)は世界の西、型の西は世界の東
        for (int[] t : MilfenLayout.CASINO_TABLES) {
            TableSpot.Kind kind = TableSpot.Kind.values()[t[0]];
            int y = t.length > 6 && t[6] == 1 ? MilfenLayout.CASINO_UPPER_Y : MilfenLayout.CASINO_Y;
            out.add(new TableSpot(out.size(), kind, new BlockPos(MilfenLayout.castleX(t[1]), y, MilfenLayout.castleZ(t[2])), t[5] == 0 ? Direction.WEST : Direction.EAST, t[3], t[4]));
        }
        return List.copyOf(out);
    }

    @Nullable
    public static TableSpot at(BlockPos pos) {
        for (TableSpot t : ALL) if (t.contains(pos)) return t;
        return null;
    }

    /** 机の遊び(まだ無ければ作る)。 */
    public static TableGame game(TableSpot spot) {
        return GAMES.computeIfAbsent(spot.index(), k -> create(spot));
    }

    public static TableGame create(TableSpot spot) {
        return switch (spot.kind()) {
            case ROULETTE -> new RouletteTable(spot);
            case BLACKJACK -> new BlackjackTable(spot);
            case POKER -> new PokerTable(spot);
            case RACE -> new RaceTable(spot);
            case ARENA -> new ArenaTable(spot);
            case MIMIC -> new MimicTable(spot);
        };
    }

    /** 机のブロックを押した。 */
    public static void click(ServerPlayer p, BlockPos pos, Vec3 hit) {
        TableSpot spot = at(pos);
        if (spot == null) return;
        double[] uv = spot.local(hit);
        game(spot).click(p, uv[0], uv[1]);
    }

    // ---- チップ

    public static int chip(Player p) {
        return CHIP.getOrDefault(p.getUUID(), CHIPS[0]);
    }

    public static int nextChip(Player p) {
        int now = chip(p), next = CHIPS[0];
        for (int i = 0; i < CHIPS.length; i++) if (CHIPS[i] == now) next = CHIPS[(i + 1) % CHIPS.length];
        CHIP.put(p.getUUID(), next);
        return next;
    }

    // ---- 送る・進める

    /** 机の周りの人。 */
    public static List<ServerPlayer> watchers(ServerLevel level, TableSpot spot) {
        Vec3 c = spot.center();
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer q : level.players()) if (q.connection != null && q.distanceToSqr(c) <= WATCH * WATCH) out.add(q);
        return out;
    }

    public static void broadcast(ServerLevel level, TableSpot spot, TableGame game) {
        for (ServerPlayer q : watchers(level, spot)) game.send(q);
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level)) return;
        for (TableSpot spot : ALL) {
            // 魔物レース・闘技は、押される前から顔ぶれを出しておく(机ができた時に作る)
            boolean pool = spot.kind() == TableSpot.Kind.RACE || spot.kind() == TableSpot.Kind.ARENA;
            TableGame g = pool ? game(spot) : GAMES.get(spot.index());
            if (g == null) continue;
            g.tick(level);
            if ((g.active() || g.always()) && level.getGameTime() % RESEND_EVERY == 0) broadcast(level, spot, g);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        for (TableGame g : GAMES.values()) g.logout(p);
        CHIP.remove(p.getUUID());
    }

    /** 人が机で遊べる状態か(居る・生きている・机から LEAVE ブロック以内)。 */
    public static boolean present(ServerPlayer p, TableSpot spot) {
        return !p.hasDisconnected() && !p.isRemoved() && p.isAlive() && p.distanceToSqr(spot.center()) <= LEAVE * LEAVE;
    }

    /** 席を離れたとみなす距離。 */
    public static final double LEAVE = 10;
}
