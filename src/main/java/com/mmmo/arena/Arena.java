package com.mmmo.arena;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModItems;
import com.mmmo.party.LevelSync;
import com.mmmo.skill.SkillRunner;
import com.mmmo.world.CalmArenaLayout;
import com.mmmo.world.ModDimensions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 砂の闘技場の対人の試合(P4。依頼者の決定 2026-11-14)。対人の傷が通るのは、試合の相手どうしが打ち合っている間だけ(ほかの所では通さない)。
 * 流れ: 受付で並ぶ(join)→ 2 人そろうと試合(start)→ 1 本ごとに 数え(COUNTDOWN)→ 打ち合い(FIGHT。ROUND_TICKS で時間切れ)→ 間(PAUSE)→ …
 * WINS 本先取(最大 MAX_ROUNDS 本。時間切れは残り体力の割合、同じなら引き分けの 1 本)→ 終わり(finish)で受付へ戻り、印を受け取る。
 * 公平さ: 試合の間は 2 人とも LEVEL へ揃える(party/LevelSync.force。装備の数値も読み替える)。対人の傷は DAMAGE_MULT 倍。
 * スタンと凍結は CC_CAP tick まで、受けた後 CC_IMMUNE tick は効かない。薬と料理・転移の巻物は使えない。
 * 体力が尽きる傷は受けても死なない(1 で止めて相手の 1 本)。負けても罰は無い。試合場を出る・ログアウトは負け。
 * 状態はメモリだけ(試合は 1 つ。順番待ちは並んだ順)。入る経路 = enter、解く経路 = leave(finish が通る)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Arena {

    public enum Phase { COUNTDOWN, FIGHT, PAUSE }

    public enum Join { QUEUED, ALREADY, IN_MATCH, FAR }

    /** 揃えるレベル、先取の本数、最大の本数。数え・1 本・間の長さ(tick)。 */
    public static final int LEVEL = 30, WINS = 2, MAX_ROUNDS = 3, COUNTDOWN_TICKS = 60, ROUND_TICKS = 20 * 90, PAUSE_TICKS = 60;
    /** 対人の傷の倍率。スタンと凍結の長さの上限と、その後に効かない時間(tick)。 */
    public static final float DAMAGE_MULT = 0.5F;
    public static final int CC_CAP = 20, CC_IMMUNE = 100;
    /** 印: 勝ち・引き分け・負け、1 日の上限、カードパックの値段、順位表に出す人数。 */
    public static final int MARK_WIN = 3, MARK_DRAW = 2, MARK_LOSE = 1, MARK_DAILY = 30, PACK_PRICE = 15, BOARD_TOP = 5;

    /** 進行中の試合。 */
    public static final class Match {
        public final UUID a, b;
        final String nameA, nameB;
        final ServerLevel level;
        public int winsA, winsB, round = 1;
        public Phase phase = Phase.COUNTDOWN;
        public long until;
        final ServerBossEvent bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);

        Match(ServerPlayer pa, ServerPlayer pb) {
            bar.setPlayBossMusic(true);   // 試合の間はボス戦の曲(依頼者の指示 2026-11-27「bgmもつけて」。見物人にも帯を出すので同じ曲)
            a = pa.getUUID();
            b = pb.getUUID();
            nameA = pa.getGameProfile().getName();
            nameB = pb.getGameProfile().getName();
            level = pa.serverLevel();
        }

        UUID other(UUID id) {
            return id.equals(a) ? b : a;
        }

        boolean decided() {
            return winsA >= WINS || winsB >= WINS || round >= MAX_ROUNDS;
        }
    }

    private static final LinkedHashSet<UUID> QUEUE = new LinkedHashSet<>();
    /** スタンと凍結が効かない時間の終わり(試合の相手ごと)。 */
    private static final Map<UUID, Long> CC_FREE = new HashMap<>();
    @Nullable
    private static Match match;
    private static boolean shortening;

    private Arena() {}

    @Nullable
    public static Match match() {
        return match;
    }

    public static boolean inMatch(@Nullable Entity e) {
        return match != null && e != null && (e.getUUID().equals(match.a) || e.getUUID().equals(match.b));
    }

    public static boolean queued(ServerPlayer p) {
        return QUEUE.contains(p.getUUID());
    }

    /** attacker の傷が victim に通るか(試合の相手どうしで、打ち合いの間だけ)。 */
    public static boolean allows(@Nullable Entity attacker, @Nullable Entity victim) {
        if (com.mmmo.world.Sieges.allows(attacker, victim)) return true;   // 攻城戦の攻める側と守る側のクランどうし(2026-11-23)
        return match != null && match.phase == Phase.FIGHT && attacker != null && victim != null && attacker != victim && inMatch(attacker) && inMatch(victim);
    }

    /** 現実の日(日本時間)。印の 1 日の上限と、順位表の週(日 ÷ 7)に使う。 */
    public static long today() {
        return java.time.LocalDate.now(java.time.ZoneId.of("Asia/Tokyo")).toEpochDay();
    }

    // ---- 並ぶ

    /** 並ぶ(受付の近くに居る時だけ)。 */
    public static Join join(ServerPlayer p) {
        if (inMatch(p)) return Join.IN_MATCH;
        if (!CalmArenaLayout.near(p.getX(), p.getZ())) return Join.FAR;
        return QUEUE.add(p.getUUID()) ? Join.QUEUED : Join.ALREADY;
    }

    public static boolean leaveQueue(ServerPlayer p) {
        return QUEUE.remove(p.getUUID());
    }

    /** 会話の行い(arena:queue・leave・rank・pack・shop)。本作の世界だけ。 */
    public static void act(ServerPlayer p, String what) {
        switch (what) {
            case "queue" -> {
                if (!ModDimensions.isWorld(p.level())) return;
                Join j = join(p);
                p.displayClientMessage(Component.translatable("mmmo.arena." + j.name().toLowerCase(java.util.Locale.ROOT), QUEUE.size()), false);
            }
            case "leave" -> p.displayClientMessage(Component.translatable(leaveQueue(p) ? "mmmo.arena.left" : "mmmo.arena.not_queued"), false);
            case "rank" -> {
                List<ArenaBoard.Row> top = ArenaBoard.get(p.server).top(today() / 7, BOARD_TOP);
                ArenaLog log = p.getData(ModAttachments.ARENA);
                p.displayClientMessage(Component.translatable("mmmo.arena.rank_head", log.wins(), log.losses(), log.draws()), false);
                if (top.isEmpty()) p.displayClientMessage(Component.translatable("mmmo.arena.rank_none"), false);
                for (int i = 0; i < top.size(); i++) p.displayClientMessage(Component.translatable("mmmo.arena.rank_line", i + 1, top.get(i).name(), top.get(i).wins()), false);
            }
            case "pack" -> p.displayClientMessage(buyPack(p) ? Component.translatable("mmmo.arena.pack_ok") : Component.translatable("mmmo.arena.pack_short", PACK_PRICE), false);
            case "shop" -> ArenaTrade.open(p);   // 村人の取引の画面(依頼者の指示 2026-11-27)
            default -> Mmmo.LOGGER.error("闘技場の行い {} は無い", what);
        }
    }

    /** 印 PACK_PRICE 枚をカードパック 1 つと交換する。 */
    public static boolean buyPack(ServerPlayer p) {
        if (p.getInventory().countItem(ModItems.ARENA_MARK.get()) < PACK_PRICE) return false;
        int left = PACK_PRICE;
        for (ItemStack s : p.getInventory().items) {
            if (left <= 0 || !s.is(ModItems.ARENA_MARK.get())) continue;
            int n = Math.min(left, s.getCount());
            s.shrink(n);
            left -= n;
        }
        ItemStack pack = new ItemStack(ModItems.CARD_PACK.get());
        com.mmmo.house.Mail.give(p, pack);
        return true;
    }

    // ---- 試合の進行

    private static void place(ServerPlayer p, ServerLevel level, double x, double y, double z, float yaw) {
        p.stopRiding();
        p.teleportTo(level, x, y, z, yaw, 0F);
        if (p instanceof FakePlayer) p.moveTo(x, y, z, yaw, 0F);
        p.resetFallDistance();
    }

    /** 体力を満たし、状態を消し、クールタイムを戻す(1 本の始まりと終わり)。 */
    private static void refresh(ServerPlayer p) {
        p.removeAllEffects();
        p.clearFire();
        p.setHealth(p.getMaxHealth());
        SkillRunner.clearCooldowns(p);
        CC_FREE.remove(p.getUUID());
    }

    /** 試合に入る(レベルを揃え、必殺ゲージを 0 にする)。 */
    private static void enter(ServerPlayer p) {
        QUEUE.remove(p.getUUID());
        LevelSync.force(p, LEVEL);
        SkillRunner.setGauge(p, 0F);
        refresh(p);
    }

    /** 試合を出る(レベルを戻し、受付の前へ)。 */
    private static void leave(ServerPlayer p, ServerLevel level) {
        LevelSync.release(p);
        refresh(p);
        int[] l = CalmArenaLayout.lobby();
        place(p, level, l[0] + 0.5, l[1], l[2] + 0.5, 90F);
    }

    private static void toStarts(Match m, ServerPlayer pa, ServerPlayer pb) {
        double[] sa = CalmArenaLayout.start(0), sb = CalmArenaLayout.start(1);
        place(pa, m.level, sa[0], sa[1], sa[2], (float) sa[3]);
        place(pb, m.level, sb[0], sb[1], sb[2], (float) sb[3]);
    }

    private static void tell(Match m, Component c) {
        for (ServerPlayer p : m.bar.getPlayers()) p.displayClientMessage(c, false);
    }

    /** 試合を始める(テストからも呼ぶ)。 */
    public static Match start(ServerPlayer pa, ServerPlayer pb, long now) {
        Match m = new Match(pa, pb);
        match = m;
        enter(pa);
        enter(pb);
        toStarts(m, pa, pb);
        m.until = now + COUNTDOWN_TICKS;
        m.bar.addPlayer(pa);
        m.bar.addPlayer(pb);
        tell(m, Component.translatable("mmmo.arena.start", m.nameA, m.nameB));
        com.mmmo.core.Sfx.play(pa, com.mmmo.core.Sfx.Cue.ARENA_MATCH);
        com.mmmo.core.Sfx.play(pb, com.mmmo.core.Sfx.Cue.ARENA_MATCH);
        ArenaShow.intro(m);   // 入場の演出(依頼者の指示 2026-11-27「ワクワクするように」)
        ArenaShow.count(m, 3);
        updateBar(m, now);
        return m;
    }

    private static void updateBar(Match m, long now) {
        m.bar.setName(Component.translatable("mmmo.arena.bar", m.round, m.nameA, m.winsA, m.winsB, m.nameB));
        int span = m.phase == Phase.FIGHT ? ROUND_TICKS : m.phase == Phase.COUNTDOWN ? COUNTDOWN_TICKS : PAUSE_TICKS;
        m.bar.setProgress(Math.max(0F, Math.min(1F, (m.until - now) / (float) span)));
        m.bar.setColor(m.phase == Phase.FIGHT ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW);
    }

    /** 1 tick ぶん進める(now = 地上の世界の時刻)。順番待ちから試合を始め、試合の時間を見る。 */
    public static void tick(MinecraftServer server, long now) {
        if (match == null) {
            List<ServerPlayer> ready = new ArrayList<>();
            for (UUID id : new ArrayList<>(QUEUE)) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p == null || !p.isAlive() || !CalmArenaLayout.near(p.getX(), p.getZ()) || !ModDimensions.isWorld(p.level())) {
                    QUEUE.remove(id);
                    if (p != null) p.displayClientMessage(Component.translatable("mmmo.arena.dropped"), false);
                } else ready.add(p);
            }
            if (ready.size() >= 2) start(ready.get(0), ready.get(1), now);
            return;
        }
        Match m = match;
        ServerPlayer pa = server.getPlayerList().getPlayer(m.a), pb = server.getPlayerList().getPlayer(m.b);
        step(m, pa, pb, now);
    }

    /** 試合を 1 tick 進める(テストからも呼ぶ)。居ない・試合場を出た人は負け。 */
    public static void step(Match m, @Nullable ServerPlayer pa, @Nullable ServerPlayer pb, long now) {
        boolean goneA = pa == null || !pa.isAlive() || pa.level() != m.level || !CalmArenaLayout.inPit(pa.getX(), pa.getY(), pa.getZ());
        boolean goneB = pb == null || !pb.isAlive() || pb.level() != m.level || !CalmArenaLayout.inPit(pb.getX(), pb.getY(), pb.getZ());
        if (goneA || goneB) {
            finish(m, pa, pb, goneA && goneB ? null : goneA ? m.b : m.a, true);
            return;
        }
        if (now >= m.until) {
            switch (m.phase) {
                case COUNTDOWN -> {
                    m.phase = Phase.FIGHT;
                    m.until = now + ROUND_TICKS;
                    tell(m, Component.translatable("mmmo.arena.go", m.round));
                    com.mmmo.core.Sfx.play(pa, com.mmmo.core.Sfx.Cue.ARENA_GO);
                    com.mmmo.core.Sfx.play(pb, com.mmmo.core.Sfx.Cue.ARENA_GO);
                    ArenaShow.go(m);
                }
                case FIGHT -> {
                    float ra = pa.getHealth() / pa.getMaxHealth(), rb = pb.getHealth() / pb.getMaxHealth();
                    endRound(m, pa, pb, ra > rb ? m.a : rb > ra ? m.b : null, now);
                }
                case PAUSE -> {
                    if (m.decided()) {
                        finish(m, pa, pb, m.winsA > m.winsB ? m.a : m.winsB > m.winsA ? m.b : null, false);
                        return;
                    }
                    m.round++;
                    m.phase = Phase.COUNTDOWN;
                    m.until = now + COUNTDOWN_TICKS;
                    refresh(pa);
                    refresh(pb);
                    toStarts(m, pa, pb);
                    ArenaShow.count(m, 3);
                }
            }
        }
        long rem = m.until - now;   // 数えの 2・1 と、打ち合いの残りの秒(演出)
        if (m.phase == Phase.COUNTDOWN && rem > 0 && rem < COUNTDOWN_TICKS && rem % 20 == 0) ArenaShow.count(m, (int) (rem / 20));
        if (m.phase == Phase.FIGHT && rem > 0 && rem <= ArenaShow.LAST_SECONDS * 20L && rem % 20 == 0) ArenaShow.last(m, (int) (rem / 20));
        if (now % 10 == 0) {
            // 近くの見物人にも試合の様子(本数と時間)を見せる
            for (ServerPlayer w : m.level.players()) {
                boolean near = CalmArenaLayout.near(w.getX(), w.getZ());
                if (near && !m.bar.getPlayers().contains(w)) {
                    m.bar.addPlayer(w);
                }
                else if (!near && !inMatch(w)) m.bar.removePlayer(w);
            }
        }
        updateBar(m, now);
    }

    /** 1 本が決まる(winner = null は引き分けの 1 本)。 */
    public static void endRound(Match m, ServerPlayer pa, ServerPlayer pb, @Nullable UUID winner, long now) {
        if (m.phase != Phase.FIGHT) return;
        if (m.a.equals(winner)) m.winsA++;
        else if (m.b.equals(winner)) m.winsB++;
        m.phase = Phase.PAUSE;
        m.until = now + PAUSE_TICKS;
        tell(m, winner == null ? Component.translatable("mmmo.arena.round_draw") : Component.translatable("mmmo.arena.round_win", winner.equals(m.a) ? m.nameA : m.nameB));
        com.mmmo.core.Sfx.play(pa, com.mmmo.core.Sfx.Cue.ARENA_ROUND);
        com.mmmo.core.Sfx.play(pb, com.mmmo.core.Sfx.Cue.ARENA_ROUND);
        refresh(pa);
        refresh(pb);
        ArenaShow.round(m, winner == null ? null : winner.equals(m.a));
        updateBar(m, now);
    }

    /** 体力が尽きる傷を受けた(死なずに、相手の 1 本)。 */
    public static void lethal(ServerPlayer victim, long now) {
        Match m = match;
        if (m == null || m.phase != Phase.FIGHT || !inMatch(victim)) return;
        ServerPlayer pa = victim.server.getPlayerList().getPlayer(m.a), pb = victim.server.getPlayerList().getPlayer(m.b);
        if (pa == null) pa = victim.getUUID().equals(m.a) ? victim : null;
        if (pb == null) pb = victim.getUUID().equals(m.b) ? victim : null;
        if (pa == null || pb == null) return;
        endRound(m, pa, pb, m.other(victim.getUUID()), now);
    }

    /** 試合が終わる(winner = null は引き分け)。居る人を受付へ戻し、印を渡す。 */
    public static void finish(Match m, @Nullable ServerPlayer pa, @Nullable ServerPlayer pb, @Nullable UUID winner, boolean forfeit) {
        if (match != m) return;
        match = null;
        Component result = winner == null ? Component.translatable("mmmo.arena.draw")
                : Component.translatable(forfeit ? "mmmo.arena.forfeit" : "mmmo.arena.win", winner.equals(m.a) ? m.nameA : m.nameB);
        tell(m, result);
        ArenaShow.finale(m, winner == null ? null : winner.equals(m.a), forfeit);
        m.bar.removeAllPlayers();
        long day = today();
        for (ServerPlayer p : new ServerPlayer[] {pa, pb}) {
            if (p == null) continue;
            if (p.isAlive()) leave(p, m.level);
            else LevelSync.release(p);
            int r = winner == null ? 0 : winner.equals(p.getUUID()) ? 1 : -1;
            com.mmmo.core.Sfx.play(p, r > 0 ? com.mmmo.core.Sfx.Cue.ARENA_WIN : r < 0 ? com.mmmo.core.Sfx.Cue.ARENA_LOSE : com.mmmo.core.Sfx.Cue.ARENA_DRAW);
            int got = reward(p, r, day);
            p.displayClientMessage(Component.translatable(got > 0 ? "mmmo.arena.marks" : "mmmo.arena.marks_cap", got), false);
            if (r > 0) ArenaBoard.get(p.server).win(p.getUUID(), p.getGameProfile().getName(), day / 7);
        }
        CC_FREE.remove(m.a);
        CC_FREE.remove(m.b);
    }

    /** 結果を記録し、印を渡す(1 日の上限まで)。渡した枚数を返す。 */
    public static int reward(ServerPlayer p, int result, long day) {
        ArenaLog log = p.getData(ModAttachments.ARENA);
        int marks = Math.min(result > 0 ? MARK_WIN : result == 0 ? MARK_DRAW : MARK_LOSE, log.left(day, MARK_DAILY));
        p.setData(ModAttachments.ARENA, log.with(result, day, marks));
        com.mmmo.trophy.Trophies.onArena(p, result);   // 記念品(10 連勝)
        if (marks > 0) {
            ItemStack s = new ItemStack(ModItems.ARENA_MARK.get(), marks);
            com.mmmo.house.Mail.give(p, s);
        }
        return marks;
    }

    /** スタン・凍結の長さ(試合の間は上限まで。純関数)。 */
    public static int crowdControlTicks(int ticks) {
        return Math.min(ticks, CC_CAP);
    }

    /** テスト用: 順番待ちと試合を消す(試合の人のレベルは戻す)。 */
    public static void reset(@Nullable ServerPlayer pa, @Nullable ServerPlayer pb) {
        if (match != null) match.bar.removeAllPlayers();
        match = null;
        QUEUE.clear();
        CC_FREE.clear();
        if (pa != null) LevelSync.release(pa);
        if (pb != null) LevelSync.release(pb);
    }

    // ---- 出来事

    /** プレイヤーどうしの傷は、試合の打ち合いの間だけ通す(DAMAGE_MULT 倍)。ほかは無かったことにする。 */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || !(event.getSource().getEntity() instanceof ServerPlayer attacker) || attacker == victim) return;
        if (!allows(attacker, victim)) event.setCanceled(true);
        else event.setAmount(event.getAmount() * DAMAGE_MULT);
    }

    /** 試合の間は死なない: 体力が尽きる傷は 1 を残して止め、相手の 1 本にする(戦闘不能の処理より先)。 */
    /** 戦闘不能の処理(Downed.onLethal)の頭から呼ぶ(補正 DamageSum の後で、戦闘不能より先に見るため。2026-11-25)。 */
    public static void onLethal(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !inMatch(p)) return;
        if (event.getNewDamage() < p.getHealth()) return;
        event.setNewDamage(Math.max(0F, p.getHealth() - 1F));
        lethal(p, p.server.overworld().getGameTime());
    }

    /** 試合の間に死んだ時(落下など、止められなかった傷)は負け。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        Match m = match;
        if (m == null || !(event.getEntity() instanceof ServerPlayer p) || !inMatch(p)) return;
        finish(m, p.server.getPlayerList().getPlayer(m.a), p.server.getPlayerList().getPlayer(m.b), m.other(p.getUUID()), true);
    }

    /** スタンと凍結: 受けた後しばらくは効かない。 */
    @SubscribeEvent
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !inMatch(p) || event.getEffectInstance() == null) return;
        if (!isCrowdControl(event.getEffectInstance()) || shortening) return;
        Long free = CC_FREE.get(p.getUUID());
        if (free != null && p.server.overworld().getGameTime() < free) event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    /** スタンと凍結: 長さを上限まで縮め、効かない時間を始める。 */
    @SubscribeEvent
    public static void onEffectAdded(MobEffectEvent.Added event) {
        if (shortening || !(event.getEntity() instanceof ServerPlayer p) || !inMatch(p) || event.getEffectInstance() == null) return;
        MobEffectInstance in = event.getEffectInstance();
        if (!isCrowdControl(in)) return;
        CC_FREE.put(p.getUUID(), p.server.overworld().getGameTime() + CC_IMMUNE);
        if (in.getDuration() <= CC_CAP) return;
        shortening = true;
        try {
            p.removeEffect(in.getEffect());
            p.addEffect(new MobEffectInstance(in.getEffect(), crowdControlTicks(in.getDuration()), in.getAmplifier()));
        } finally {
            shortening = false;
        }
    }

    private static boolean isCrowdControl(MobEffectInstance in) {
        return in.getEffect().value() == ModEffects.STUN.get() || in.getEffect().value() == ModEffects.FREEZE.get();
    }

    /** 試合の間は、薬と料理を使えない。 */
    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !inMatch(p) || !(event.getItemStack().getItem() instanceof com.mmmo.craft.BrewItem)) return;
        event.setCanceled(true);
        p.displayClientMessage(Component.translatable("mmmo.arena.no_item"), true);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        tick(event.getServer(), event.getServer().overworld().getGameTime());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        QUEUE.remove(p.getUUID());
        Match m = match;
        if (m == null || !inMatch(p)) return;
        ServerPlayer other = p.server.getPlayerList().getPlayer(m.other(p.getUUID()));
        LevelSync.release(p);
        p.setData(ModAttachments.ARENA, p.getData(ModAttachments.ARENA).with(-1, today(), 0));   // 途中で抜けた人は負け(印は無し)
        finish(m, p.getUUID().equals(m.a) ? null : other, p.getUUID().equals(m.b) ? null : other, m.other(p.getUUID()), true);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        match = null;
        QUEUE.clear();
        CC_FREE.clear();
    }
}
