package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.mob.MmmoMob;
import com.mmmo.party.Clans;
import com.mmmo.party.Downed;
import com.mmmo.party.Parties;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * クランの攻城戦(依頼者の決定 2026-11-23。記録は Forts、攻城兵器(Siegeworks)は 2026-12-09 に外し、役割は傭兵 world/SiegeUnits・SiegeRoles へ移した)。
 * - 申し込めるのはクランのリーダーと副リーダー。いつでも。攻められるのは、申し込んだ人が見つけた砦だけ。
 * - 持ち主の居る砦: 持ち主のクランの半数がサーバーに居る時だけ。落とされてから現実の 1 日は攻められない。攻める側と守る側のクランどうしは砦のそばで対人(闘技場と同じ半分の傷)。
 * - 持ち主の居ない砦: 地域の敵が衛兵として中庭を守る。
 * - 勝ち方: 城門(落とし格子)か城壁を傭兵か自分の手で破り、中庭の旗のそばに HOLD_TICKS 立つ(守る側か衛兵が旗のそば・中庭に居る間は進まない)。LIMIT_TICKS で守る側の勝ち。
 * - 攻城戦の間は、攻める側が城壁・塔・城門だけ壊せる(壊す人の BreakEvent を WorldRules から通す)。
 *   終わると壊れた所を地形の形(WorldShape)へ戻す。中庭の飾りは壊れない。
 * - 持ち主のクランは中庭を飾れる(攻城戦の間を除く)。持ち主が門に近づくと落とし格子が開く。
 * - 勝ったクランの砦になる(前に持っていた砦は手放す)。クランの砦へ転移でき、近ければそこで復活する。
 * - 持ち主のクランは中庭だけでなく城壁・塔も飾れる(依頼者の指示 2026-11-23)。攻城戦の始めにその形を写し、終わるとその形へ直す。
 * - 残機: 攻城戦に加わる人は 1 人 LIVES 回まで(砦のそばで死ぬと減る。依頼者の指示 2026-11-23)。無くなった人は旗・対人・壁を壊すに数えず、
 *   砦の中に入ると門の外へ出す。攻める側がサーバーに居る全員の残機を失うと守る側の勝ち。
 * - 攻城戦の範囲(依頼者の指示 2026-11-24): 砦の周り AREA(城壁から 50 ブロック)の中で、攻める側は砦のどこでも・周りの地面も壊せる(終わると写しと地形の形へ戻す)。
 *   対人もこの範囲。攻める側は傭兵を城壁から DEPLOY_R(30 ブロック)より外にしか置けない。範囲は持った時と攻城戦の時に地面に線で出す(SiegeZoneFx)。
 * 攻城戦の状態はメモリだけ(サーバーが止まると攻城戦は終わり、持ち主は変わらない。壊れた壁は後で直る)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Sieges {

    public enum Result { OK, NO_CLAN, NOT_STAFF, UNKNOWN, NOT_FOUND, OWN, BUSY, PROTECTED, FEW_DEFENDERS, POOR, FULL }

    /** 攻城戦の長さの上限(20 分)と、旗のそばに立ち続ける長さ(60 秒)。私の判断の初期値(依頼者の確認待ち)。 */
    public static final int LIMIT_TICKS = 20 * 60 * 20, HOLD_TICKS = 20 * 30;   // 旗の占拠は 30 秒(依頼者の指示 2026-12-09「占拠時間今の半分で」。60 秒 → 30 秒)
    /** 旗を取る距離(横)と高さの差。 */
    public static final double FLAG_R = 4, FLAG_DY = 3;
    /** 攻城戦の範囲(対人・壊せる所。砦の真ん中から横に。城壁から 50 ブロック。依頼者の指示 2026-11-24)。 */
    public static final int AREA = FortLayout.HALF + 50;
    /** 攻める側が傭兵を置けない範囲(砦の真ん中から横に。城壁から 30 ブロック。依頼者の指示 2026-11-24)。 */
    public static final int DEPLOY_R = FortLayout.HALF + 30;
    /** 持ち主の居ない砦の衛兵の数(私の判断)。 */
    public static final int GUARDS = 8;
    /**
     * 衛兵を強く(依頼者の指示 2026-12-09「PVE攻城戦の敵が弱すぎる」。数値は私の判断): 攻める人 1 人増えるごとに GUARDS_PER 体足す(GUARDS_MAX まで)。
     * レベルは出現表の値と、攻める側の一番高い人のレベル + GUARD_LEVEL_UP の高い方。
     * 半分より減ると REINFORCE_GAP tick ごとに元の数まで援軍が中庭へ来る(REINFORCE_MAX 回まで)。
     */
    public static final int GUARDS_PER = 4, GUARDS_MAX = 24, GUARD_LEVEL_UP = 3, REINFORCE_GAP = 30 * 20, REINFORCE_MAX = 3;
    /** 衛兵の印。 */
    public static final String GUARD_TAG = "mmmo_siege";
    /** 持ち主が近づくと門が開く距離。 */
    public static final double GATE_OPEN_R = 6;
    /** 処理の間隔(攻城戦 / 門と旗)。 */
    public static final int TICK = 20, KEEP_TICK = 10;
    /** 持ち主の半数(切り上げ)がサーバーに居れば攻められる。 */
    public static final double DEFENDER_SHARE = 0.5;
    /** 攻城戦の 1 人の残機(依頼者の指示 2026-11-23)。 */
    public static final int LIVES = 2;
    /**
     * 人数差の是正(依頼者の決定 2026-11-24: 少ない側の残機を増やす・少ない側の攻守を強める・旗の占拠の速さ)。人数 = 砦のそば(AREA)に居る、残機のある攻める側・守る側の人(毎 TICK 数える)。
     * 比 = 多い側 ÷ 少ない側(RATIO_CAP まで)。残機: 少ない側は LIVES × 比(四捨五入。攻城戦の中で一番多かった値を保つ)。
     * 攻守(対人だけ): 少ない側の与える傷 × (1 + DMG_STEP × (比 − 1))、受ける傷 ÷ 同じ(DMG_CAP まで)。
     * 旗: 攻める側が少ないと占拠が 1 + HOLD_STEP × (比 − 1) 倍速く、守る側が少ないとその分遅い(HOLD_CAP まで)。守る側の居ない砦(衛兵)は変えない。数値は私の判断の初期値。
     */
    public static final double RATIO_CAP = 3.0, DMG_STEP = 0.25, DMG_CAP = 1.5, HOLD_STEP = 0.5, HOLD_CAP = 2.0;
    /** 残機の無い人を出す所(門の外、門の向きを北に揃えた座標)。 */
    public static final int KICK_LZ = -FortLayout.HALF - 6;

    /** 防衛戦の入れ物の攻める側(どのクランの ID とも合わない)。 */
    static final UUID DEFENSE_ATTACKER = new UUID(0L, 0L);

    /** 攻城戦 1 つ。 */
    public static final class Siege {
        public final String fort;
        public final UUID attacker;
        @Nullable
        public final UUID defender;
        public final ServerLevel level;
        public final long start;
        int hold;
        boolean guardsPlaced, gateShut, snapped;
        /** 衛兵の数(置いた時)・援軍の残り・次の援軍を出せる時刻。 */
        int guardCount, reinforceLeft = REINFORCE_MAX;
        long reinforceAt;
        final Set<UUID> guards = new HashSet<>();
        /** 置かれたユニット(world/SiegeUnits。2026-12-09)と、門を叩いた量・門が破れたか。 */
        final Map<UUID, SiegeUnits.Unit> units = new LinkedHashMap<>();
        /** 防衛戦の波の敵(攻める側として数える。防衛戦の入れ物だけ。world/FortDefense。2026-12-09)。 */
        final Set<UUID> raiders = new HashSet<>();
        int gateHits;
        boolean gateBroken;
        /** 傭兵の役割(world/SiegeRoles。2026-12-09): 城壁の入口(穴・梯子)と入口の版、城壁を叩いた量(面の点ごと)、飛んでいる弾。 */
        final List<SiegeUnits.Opening> openings = new ArrayList<>();
        int routes;
        final Map<Long, Integer> wallHits = new java.util.HashMap<>();
        final List<SiegeUnits.Flying> shots = new ArrayList<>();
        /** 撃つ前の溜め(2026-12-09)。 */
        final List<SiegeUnits.Charging> charging = new ArrayList<>();
        final Map<UUID, Integer> deaths = new java.util.HashMap<>();
        final ServerBossEvent bar;
        /** 今の人数(砦のそばの、残機のある人)と、攻城戦の中で一番多かった 1 人の残機(人数差の是正)。 */
        int atkCount, defCount, atkLives = LIVES, defLives = LIVES;
        final Set<UUID> atkSide = new HashSet<>(), defSide = new HashSet<>();

        Siege(String fort, UUID attacker, @Nullable UUID defender, ServerLevel level, long start) {
            this.fort = fort;
            this.attacker = attacker;
            this.defender = defender;
            this.level = level;
            this.start = start;
            this.bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);   // 時間の帯の見た目(2026-11-24。ボスの帯は NOTCHED_10)
        }

        public int hold() {
            return hold;
        }

        /**
         * 防衛戦の傭兵の入れ物(world/FortDefense)。攻城戦としては動かさない(ACTIVE に入れない)。
         * 攻める側のクランは無し(DEFENSE_ATTACKER。どのクランとも合わない)、守る側 = 砦の持ち主のクラン、波の敵 = raiders。
         */
        static Siege forDefense(String fort, UUID clan, ServerLevel level, long start) {
            return new Siege(fort, DEFENSE_ATTACKER, clan, level, start);
        }

        /** 衛兵の数(置いた時)と援軍の残り。 */
        public int guardCount() {
            return guardCount;
        }

        public int reinforceLeft() {
            return reinforceLeft;
        }

        /** 防衛戦の入れ物か。 */
        public boolean defense() {
            return attacker.equals(DEFENSE_ATTACKER);
        }

        public Set<UUID> guards() {
            return Set.copyOf(guards);
        }

        /** 置かれたユニット(ID)。 */
        public Set<UUID> units() {
            return Set.copyOf(units.keySet());
        }

        /** 門がユニットに破られたか。 */
        public boolean gateBroken() {
            return gateBroken;
        }

        /** 傭兵が開けた城壁の入口(穴・梯子)。 */
        public List<SiegeUnits.Opening> openings() {
            return List.copyOf(openings);
        }

        /** 飛んでいる弾の数。 */
        public int shots() {
            return shots.size();
        }

        /** 溜めている撃つ役の数。 */
        public int charging() {
            return charging.size();
        }

        /** 残りの残機(人数の少ない側は多い。人数差の是正)。 */
        public int lives(UUID who) {
            int cap = atkSide.contains(who) ? atkLives : defSide.contains(who) ? defLives : LIVES;
            return Math.max(0, cap - deaths.getOrDefault(who, 0));
        }

        public int atkCount() {
            return atkCount;
        }

        public int defCount() {
            return defCount;
        }

        /** 人数を数え直した(テストと毎 TICK)。守る側の居ない砦は是正しない。 */
        public void counted(int atk, int def) {
            atkCount = atk;
            defCount = def;
            if (defender == null) return;
            atkLives = Math.max(atkLives, livesFor(atk, def));
            defLives = Math.max(defLives, livesFor(def, atk));
        }

        /** 残機が無い(この攻城戦に加われない)。 */
        public boolean out(UUID who) {
            return lives(who) <= 0;
        }

        /** 城壁・塔を写し終えた(壊せるのはこの後)。 */
        public boolean snapped() {
            return snapped;
        }
    }

    private static final Map<String, Siege> ACTIVE = new LinkedHashMap<>();

    private Sieges() {}

    @Nullable
    public static Siege at(String fort) {
        return ACTIVE.get(fort);
    }

    /** 今の攻城戦の全部。 */
    public static java.util.Collection<Siege> active() {
        return ACTIVE.values();
    }

    @Nullable
    public static Siege byAttacker(UUID clan) {
        for (Siege s : ACTIVE.values()) if (s.attacker.equals(clan)) return s;
        return null;
    }

    // ---- 決まり(ID だけで動く)

    /** 申し込めるか。online = その人がサーバーに居るか(テストは差し替える)。 */
    public static Result check(Clans clans, Forts forts, UUID who, String fort, long nowMs, Predicate<UUID> online) {
        Clans.Clan mine = clans.of(who);
        if (mine == null) return Result.NO_CLAN;
        if (!mine.staff(who)) return Result.NOT_STAFF;
        if (Forts.byId(fort) == null) return Result.UNKNOWN;
        if (!forts.found(who, fort)) return Result.NOT_FOUND;
        Clans.Clan owner = forts.ownerClan(clans, fort);
        if (owner != null && owner.id().equals(mine.id())) return Result.OWN;
        if (ACTIVE.containsKey(fort) || byAttacker(mine.id()) != null || FortDefense.active(fort)) return Result.BUSY;   // 防衛戦の最中も(2026-11-25)
        if (owner != null) {
            for (Siege s : ACTIVE.values()) if (owner.id().equals(s.attacker)) return Result.BUSY;   // 守る側が他を攻めている
            if (forts.protectLeft(clans, fort, nowMs) > 0) return Result.PROTECTED;
            if (onlineCount(owner, online) < needOnline(owner.members().size())) return Result.FEW_DEFENDERS;
        }
        return Result.OK;
    }

    /** 持ち主のクランに要る、サーバーに居る人の数(半数の切り上げ。1 人なら 1 人)。 */
    public static int needOnline(int members) {
        return Math.max(1, (int) Math.ceil(members * DEFENDER_SHARE));
    }

    private static int onlineCount(Clans.Clan c, Predicate<UUID> online) {
        int n = 0;
        for (UUID id : c.members()) if (online.test(id)) n++;
        return n;
    }

    /**
     * 攻城戦の間、砦の区画を読み込んでおく札(依頼者の指示 2026-12-09: 見える距離が短くても砦を写せるように)。
     * 砦の真ん中の区画から LOAD_R 区画まで読み込み、LOAD_R - 2 区画まで実体が動く(砦の全部と周りの傭兵が、人から離れていても動く)。
     * 保存されない札なので、サーバーが止まっても残らない。
     */
    public static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> LOAD_TICKET =
            net.minecraft.server.level.TicketType.create("mmmo_siege", java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong));
    public static final int LOAD_R = 5;

    private static net.minecraft.world.level.ChunkPos center(WorldLayout.Fort f) {
        return new net.minecraft.world.level.ChunkPos(f.x() >> 4, f.z() >> 4);
    }

    /** 攻城戦を始める(判定の後)。持ち主の居ない砦は defender = null。 */
    public static Siege start(MinecraftServer server, ServerLevel level, String fort, UUID attacker, @Nullable UUID defender) {
        Siege s = new Siege(fort, attacker, defender, level, server.overworld().getGameTime());
        ACTIVE.put(fort, s);
        WorldLayout.Fort lf = Forts.byId(fort);
        if (lf != null) level.getChunkSource().addRegionTicket(LOAD_TICKET, center(lf), LOAD_R, center(lf));
        Forts.get(server).markBroken(fort);   // サーバーが止まっても、壊れた壁は後で直す
        return s;
    }

    /** 攻城戦を終える。won = 攻める側が旗を取った。 */
    public static void end(MinecraftServer server, Siege s, boolean won) {
        if (ACTIVE.get(s.fort) != s) return;
        ACTIVE.remove(s.fort);
        s.bar.removeAllPlayers();
        for (UUID id : s.guards) {
            Entity e = s.level.getEntity(id);
            if (e != null) e.discard();
        }
        s.guards.clear();
        SiegeUnits.onEnd(server, s);   // ユニットを消し、生き残りを札で戻す
        Clans clans = Clans.get(server);
        Forts forts = Forts.get(server);
        Clans.Clan atk = clans.byId(s.attacker), def = s.defender == null ? null : clans.byId(s.defender);
        Component fortName = Component.translatable("site.mmmo." + s.fort);
        if (won && atk != null) {
            forts.setOwner(s.fort, atk.id(), System.currentTimeMillis());
            for (UUID id : s.atkSide) {   // 称号: 攻めた側で戦った人(2026-11-25)
                ServerPlayer sp = server.getPlayerList().getPlayer(id);
                if (sp != null) com.mmmo.title.Titles.add(sp, com.mmmo.title.Titles.SIEGE, 1);
            }
            for (ServerPlayer p : server.getPlayerList().getPlayers()) p.sendSystemMessage(Component.translatable("mmmo.siege.captured", atk.name(), fortName));
        } else {
            tell(server, atk, Component.translatable("mmmo.siege.failed", fortName));
            tell(server, def, Component.translatable("mmmo.siege.defended", fortName));
        }
        WorldLayout.Fort f = Forts.byId(s.fort);
        if (f != null) clearDebris(s.level, f);
        if (f != null && s.level.isLoaded(Forts.flagPos(f))) keep(s.level, f, true);   // 壊れた所を直してから、区画の札を外す
        if (f != null) s.level.getChunkSource().removeRegionTicket(LOAD_TICKET, center(f), LOAD_R, center(f));
        syncAll(server);
    }

    /**
     * 攻城戦の爆発で散らばった物を消す(依頼者の指示 2026-11-24「散らばったブロックもそのままになってる。終わったら消えるように」):
     * 範囲の中の、飛んでいる最中のブロックと、落ちているブロックの品。消した数を返す。置かれたブロックは scars と写しで戻る。
     */
    public static int clearDebris(ServerLevel level, WorldLayout.Fort f) {
        return clearDebris(level, new net.minecraft.world.phys.AABB(f.x() - AREA, level.getMinBuildHeight(), f.z() - AREA, f.x() + AREA + 1, level.getMaxBuildHeight(), f.z() + AREA + 1));
    }

    /** box の中の散らばった物を消す。 */
    public static int clearDebris(ServerLevel level, net.minecraft.world.phys.AABB box) {
        int n = 0;
        for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> e instanceof net.minecraft.world.entity.item.FallingBlockEntity
                || (e instanceof net.minecraft.world.entity.item.ItemEntity it && it.getItem().getItem() instanceof net.minecraft.world.item.BlockItem))) {
            e.discard();
            n++;
        }
        return n;
    }

    /** 攻城戦の間に範囲の中(砦の外)へ置かれたブロック(爆発で散ったブロックが落ちた所)も覚え、終わった後に地形の形へ戻す。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onPlaced(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || ACTIVE.isEmpty() || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        for (Siege s : ACTIVE.values()) {
            WorldLayout.Fort f = Forts.byId(s.fort);
            if (s.level != level || f == null || !inZone(f, pos.getX(), pos.getZ()) || FortLayout.at(pos.getX(), pos.getZ()) == f) continue;
            Forts.get(level.getServer()).addScar(f.id(), pos);
            return;
        }
    }

    private static void tell(MinecraftServer server, @Nullable Clans.Clan c, Component msg) {
        if (c == null) return;
        for (UUID id : c.members()) {
            ServerPlayer p = Parties.find(server, id);
            if (p != null) p.sendSystemMessage(msg);
        }
    }

    // ---- 合図の受け口

    public static void act(ServerPlayer p, int kind, String arg) {
        switch (kind) {
            case SiegeActionPayload.OPEN -> send(p, true);
            case SiegeActionPayload.DECLARE -> {
                declare(p, arg);
                send(p, true);
            }
            case SiegeActionPayload.DEFEND -> {
                FortDefense.start(p, arg);
                send(p, true);
            }
            case SiegeActionPayload.HIRE -> SiegeUnits.hire(p, arg);
            default -> {}
        }
    }

    /** 申し込む。始まったら OK。 */
    public static Result declare(ServerPlayer p, String fort) {
        MinecraftServer server = p.server;
        Clans clans = Clans.get(server);
        Forts forts = Forts.get(server);
        Result r = check(clans, forts, p.getUUID(), fort, System.currentTimeMillis(), id -> Parties.find(server, id) != null);
        if (r != Result.OK) {
            p.sendSystemMessage(Component.translatable("mmmo.siege.result." + r.name().toLowerCase(Locale.ROOT)));
            return r;
        }
        Clans.Clan atk = clans.of(p.getUUID());
        Clans.Clan def = forts.ownerClan(clans, fort);
        ServerLevel level = server.getLevel(ModDimensions.WORLD);
        start(server, level != null ? level : server.overworld(), fort, atk.id(), def == null ? null : def.id());
        Component fortName = Component.translatable("site.mmmo." + fort);
        int minutes = LIMIT_TICKS / 1200, secs = HOLD_TICKS / 20;
        tell(server, atk, Component.translatable("mmmo.siege.declared_attack", fortName, minutes, secs));
        tell(server, def, Component.translatable("mmmo.siege.declared_defend", atk.name(), fortName, minutes));
        syncAll(server);
        return Result.OK;
    }

    /**
     * 壊してよいか: 攻城戦の間は、その範囲(AREA)の中で攻める側が砦のどこでも(旗の台を除く)と、周りの地形のままの地面を。
     * それ以外の時は持ち主のクランが砦を(飾り)。
     */
    public static boolean mayBreak(Level level, @Nullable Player p, BlockPos pos) {
        if (p == null || level.getServer() == null) return false;
        for (Siege s : ACTIVE.values()) {
            WorldLayout.Fort f = Forts.byId(s.fort);
            if (s.level != level || f == null || !inZone(f, pos.getX(), pos.getZ())) continue;
            Clans.Clan c = Clans.get(level.getServer()).of(p.getUUID());
            if (!s.snapped || c == null || !c.id().equals(s.attacker) || s.out(p.getUUID())) return false;
            if (FortLayout.at(pos.getX(), pos.getZ()) == f) return Forts.fortSpot(f, pos);
            return natural(level, pos);
        }
        WorldLayout.Fort f = FortLayout.at(pos.getX(), pos.getZ());
        if (f == null || ACTIVE.containsKey(f.id())) return false;
        // 持ち主のクランが壊せるのは破壊モード(FortBuild)の間だけ(依頼者の指示 2026-11-24)
        return ownerMember(level.getServer(), f, p.getUUID()) && Forts.decorSpot(f, pos) && FortBuild.active(p);
    }

    /** その砦で攻城戦の最中か。 */
    public static boolean active(WorldLayout.Fort f) {
        return ACTIVE.containsKey(f.id());
    }

    /** 持ち主のクランの人か。 */
    public static boolean isOwnerMember(ServerPlayer p, WorldLayout.Fort f) {
        return ownerMember(p.server, f, p.getUUID());
    }

    /** 攻城戦の範囲(砦の真ん中から横に AREA)の中か。 */
    public static boolean inZone(WorldLayout.Fort f, double x, double z) {
        return Math.abs(Math.floor(x) - f.x()) <= AREA && Math.abs(Math.floor(z) - f.z()) <= AREA;
    }

    /** 地形のままのブロックか(地形の形と同じで、ブロックエンティティが無い。岩盤・見えない壁は除く)。 */
    public static boolean natural(Level level, BlockPos pos) {
        BlockState cur = level.getBlockState(pos);
        if (cur.isAir() || cur.is(Blocks.BEDROCK) || cur.is(Blocks.BARRIER) || level.getBlockEntity(pos) != null) return false;
        int i = pos.getY() - WorldShape.MIN_Y;
        BlockState[] col = WorldShape.column(pos.getX(), pos.getZ());
        return i >= 0 && i < col.length && col[i] == cur;
    }

    /** 攻城戦で壊れた砦の外の地面を覚える(終わった後に地形の形へ戻す)。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onBroken(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        if (event.isCanceled() || ACTIVE.isEmpty() || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        for (Siege s : ACTIVE.values()) {
            WorldLayout.Fort f = Forts.byId(s.fort);
            if (s.level != level || f == null || !inZone(f, pos.getX(), pos.getZ()) || FortLayout.at(pos.getX(), pos.getZ()) == f) continue;
            Forts.get(level.getServer()).addScar(f.id(), pos);
            return;
        }
    }

    /** 置いてよいか: 攻城戦でない時に、持ち主のクランが中庭へ。 */
    public static boolean mayPlace(@Nullable Entity e, BlockPos pos) {
        if (!(e instanceof Player p) || e.level().getServer() == null) return false;
        WorldLayout.Fort f = FortLayout.at(pos.getX(), pos.getZ());
        if (f == null || ACTIVE.containsKey(f.id())) return false;
        return ownerMember(e.level().getServer(), f, p.getUUID()) && Forts.decorSpot(f, pos);
    }

    private static boolean ownerMember(MinecraftServer server, WorldLayout.Fort f, UUID who) {
        Clans clans = Clans.get(server);
        Clans.Clan owner = Forts.get(server).ownerClan(clans, f.id());
        return owner != null && owner.members().contains(who);
    }

    /** 対人の傷が通るか: 攻城戦の攻める側と守る側のクランどうしで、どちらも砦のそば。 */
    public static boolean allows(@Nullable Entity attacker, @Nullable Entity victim) {
        if (ACTIVE.isEmpty() || !(attacker instanceof ServerPlayer a) || !(victim instanceof ServerPlayer v) || a == v) return false;
        Clans clans = Clans.get(a.server);
        Clans.Clan ca = clans.of(a.getUUID()), cv = clans.of(v.getUUID());
        if (ca == null || cv == null || ca == cv) return false;
        for (Siege s : ACTIVE.values()) {
            if (s.defender == null) continue;
            boolean pair = (ca.id().equals(s.attacker) && cv.id().equals(s.defender)) || (ca.id().equals(s.defender) && cv.id().equals(s.attacker));
            if (!pair || a.level() != s.level || v.level() != s.level || s.out(a.getUUID()) || s.out(v.getUUID())) continue;
            WorldLayout.Fort f = Forts.byId(s.fort);
            if (f != null && nearFort(f, a) && nearFort(f, v)) return true;
        }
        return false;
    }

    static boolean nearFort(WorldLayout.Fort f, Entity e) {
        return Math.abs(e.getX() - f.x()) <= AREA && Math.abs(e.getZ() - f.z()) <= AREA;
    }

    // ---- クランの砦(転移と復活)

    @Nullable
    public static WorldLayout.Fort home(ServerPlayer p) {
        Clans clans = Clans.get(p.server);
        Clans.Clan c = clans.of(p.getUUID());
        if (c == null) return null;
        String id = Forts.get(p.server).fortOf(c.id());
        return id == null ? null : Forts.byId(id);
    }

    /** 自分のクランの砦の中庭に居るか(そこから転移できる)。 */
    public static boolean atHome(ServerPlayer p) {
        WorldLayout.Fort f = home(p);
        return f != null && Forts.inYard(f, p.getX(), p.getY(), p.getZ());
    }

    /** 自分のクランの砦へ転移する(転移地点のそばから。代金は普段の転移と同じ)。 */
    public static Travel.Result travelHome(ServerPlayer p, boolean world) {
        WorldLayout.Fort f = home(p);
        Travel.Result r;
        if (f == null) r = Travel.Result.UNKNOWN;
        else if (!p.isAlive() || Downed.is(p)) r = Travel.Result.BUSY;
        else if (outAt(f, p.getUUID())) {
            p.displayClientMessage(Component.translatable("mmmo.siege.life_out"), true);
            return Travel.Result.BUSY;
        } else if (world && atHome(p)) r = Travel.Result.SAME;
        else {
            TravelPoints.Point here = world ? TravelPoints.near(p.getX(), p.getY(), p.getZ(), TravelPoints.USE_RANGE) : null;
            r = here == null || !Travel.log(p).has(here.id()) ? Travel.Result.NOT_HERE : Travel.Result.OK;
        }
        if (r != Travel.Result.OK) {
            p.displayClientMessage(Component.translatable(r == Travel.Result.UNKNOWN ? "mmmo.siege.home_none" : "mmmo.travel." + r.name().toLowerCase(Locale.ROOT)), true);
            return r;
        }
        long fee = Travel.fee(p);
        if (!com.mmmo.economy.Money.spend(p, fee)) {
            p.displayClientMessage(Component.translatable("mmmo.travel.poor", fee), true);
            return Travel.Result.POOR;
        }
        BlockPos to = Forts.homePos(f);
        double x = to.getX() + 0.5, y = to.getY(), z = to.getZ() + 0.5;
        p.stopRiding();
        p.teleportTo(p.serverLevel(), x, y, z, p.getYRot(), 0F);
        if (p instanceof FakePlayer) p.moveTo(x, y, z, p.getYRot(), 0F);
        p.resetFallDistance();
        p.serverLevel().playSound(null, x, y, z, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.8F, 1F);
        p.displayClientMessage(Component.translatable("mmmo.travel.arrived", Component.translatable("site.mmmo." + f.id())), true);
        p.sendSystemMessage(Component.translatable("mmmo.travel.paid", fee));
        return Travel.Result.OK;
    }

    /** 自分のクランの砦で復活する足元(砦が無ければ null)。 */
    @Nullable
    public static BlockPos respawnHome(ServerPlayer p) {
        WorldLayout.Fort f = home(p);
        if (f == null || outAt(f, p.getUUID())) return null;   // 残機の無い守る側は砦で復活しない
        return Forts.homePos(f);
    }

    /** その砦の攻城戦で残機が無いか。 */
    private static boolean outAt(WorldLayout.Fort f, UUID who) {
        Siege s = ACTIVE.get(f.id());
        return s != null && s.out(who);
    }

    // ---- 毎回の処理

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        int t = server.getTickCount();
        if (t % TICK == 0 && !ACTIVE.isEmpty()) {
            long now = server.overworld().getGameTime();
            for (Siege s : List.copyOf(ACTIVE.values())) step(server, s, now);
        }
        if (t % KEEP_TICK == 0) {
            ServerLevel level = server.getLevel(ModDimensions.WORLD);
            if (level == null || level.players().isEmpty()) return;
            for (WorldLayout.Fort f : WorldLayout.FORTS) if (level.isLoaded(Forts.flagPos(f))) keep(level, f, t % (KEEP_TICK * 10) == 0);
        }
    }

    /** 攻城戦を 1 回進める(TICK ごと)。 */
    public static void step(MinecraftServer server, Siege s, long now) {
        WorldLayout.Fort f = Forts.byId(s.fort);
        if (f == null) {
            end(server, s, false);
            return;
        }
        Clans clans = Clans.get(server);
        Clans.Clan atk = clans.byId(s.attacker), def = s.defender == null ? null : clans.byId(s.defender);
        if (atk == null) {
            end(server, s, false);
            return;
        }
        boolean loaded = s.level.isLoaded(Forts.flagPos(f));
        if (loaded && !s.gateShut) {
            setGate(s.level, f, true);
            s.gateShut = true;
        }
        // 城壁・塔の今の形(持ち主の飾り)を写す。前の攻城戦の写しが残っていれば、先にその形へ直す
        if (!s.snapped && footprintLoaded(s.level, f)) {
            Forts forts = Forts.get(server);
            if (forts.snap(f.id()) != null) restore(s.level, f);
            forts.putSnap(f.id(), snapshot(s.level, f));
            s.snapped = true;
        }
        // 攻める側がサーバーに居る全員の残機を失ったら守る側の勝ち
        boolean anyOut = false, anyIn = false;
        for (UUID id : atk.members()) {
            if (s.out(id)) anyOut = true;
            else if (Parties.find(server, id) != null) anyIn = true;
        }
        if (anyOut && !anyIn) {
            end(server, s, false);
            return;
        }
        if (loaded && !s.guardsPlaced && s.defender == null) {
            placeGuards(s, f, atk);
            s.guardsPlaced = true;
        }
        s.guards.removeIf(id -> {
            Entity e = s.level.getEntity(id);
            return e == null || !e.isAlive();
        });
        if (s.guardsPlaced && s.defender == null) reinforce(s, f, atk, now);
        boolean attackers = false, contested = false;
        // 人数差の是正: 砦のそばの、残機のある人を数える
        int na = 0, nd = 0;
        for (ServerPlayer p : s.level.players()) {
            if (!p.isAlive() || !nearFort(f, p)) continue;
            boolean isAtk = atk.members().contains(p.getUUID()), isDef = def != null && def.members().contains(p.getUUID());
            if (isAtk) s.atkSide.add(p.getUUID());
            if (isDef) s.defSide.add(p.getUUID());
            if (s.out(p.getUUID())) continue;
            if (isAtk) na++;
            if (isDef) nd++;
        }
        s.counted(na, nd);
        for (ServerPlayer p : s.level.players()) {
            if (s.out(p.getUUID()) && (atk.members().contains(p.getUUID()) || (def != null && def.members().contains(p.getUUID())))) {
                kickOut(f, p);
                continue;
            }
            if (!p.isAlive() || Downed.is(p) || !onFlag(f, p)) continue;
            if (atk.members().contains(p.getUUID())) attackers = true;
            if (def != null && def.members().contains(p.getUUID())) contested = true;
        }
        for (UUID id : s.guards) {
            Entity e = s.level.getEntity(id);
            if (e != null && Forts.inYard(f, e.getX(), e.getY(), e.getZ())) contested = true;
        }
        if (SiegeUnits.contests(s, f)) contested = true;   // 守る側のユニットが旗のそばに居る間は止まる
        s.hold = nextHold(s.hold, attackers, contested, (int) Math.round(TICK * (s.defender == null ? 1.0 : holdSpeed(s.atkCount, s.defCount))), TICK);
        int left = (int) Math.max(0, LIMIT_TICKS - (now - s.start));
        s.bar.setName(Component.translatable("mmmo.siege.bar", Component.translatable("site.mmmo." + s.fort), String.format(Locale.ROOT, "%d:%02d", left / 1200, left / 20 % 60),
                Math.round(100.0 * s.hold / HOLD_TICKS)));
        s.bar.setProgress(Math.min(1F, (float) s.hold / HOLD_TICKS));
        s.bar.setColor(contested ? BossEvent.BossBarColor.YELLOW : attackers ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.WHITE);
        Set<UUID> show = new HashSet<>(atk.members());
        if (def != null) show.addAll(def.members());
        for (ServerPlayer p : List.copyOf(s.bar.getPlayers())) if (!show.contains(p.getUUID())) s.bar.removePlayer(p);
        for (UUID id : show) {
            ServerPlayer p = Parties.find(server, id);
            if (p != null && !s.bar.getPlayers().contains(p)) s.bar.addPlayer(p);
        }
        if (s.hold >= HOLD_TICKS) end(server, s, true);
        else if (now - s.start >= LIMIT_TICKS) end(server, s, false);
    }

    /** 残機の無い人が砦の中(城壁の内と上)に居れば、門の外へ出す。出したら true。 */
    public static boolean kickOut(WorldLayout.Fort f, ServerPlayer p) {
        int[] l = FortLayout.local(f, (int) Math.floor(p.getX()), (int) Math.floor(p.getZ()));
        if (Math.max(Math.abs(l[0]), Math.abs(l[1])) > FortLayout.HALF + 1 || p.getY() < f.y() - 2 || p.getY() > f.y() + Forts.DECOR_H + 4) return false;
        int[] w = FortLayout.world(f, 0, KICK_LZ);
        int y = WorldShape.standY(w[0], w[1]);
        if (y < 0) y = f.y() + 1;
        p.stopRiding();
        p.teleportTo(p.serverLevel(), w[0] + 0.5, y, w[1] + 0.5, p.getYRot(), p.getXRot());
        if (p instanceof FakePlayer) p.moveTo(w[0] + 0.5, y, w[1] + 0.5, p.getYRot(), p.getXRot());
        p.displayClientMessage(Component.translatable("mmmo.siege.life_out"), true);
        return true;
    }

    /** 攻城戦に加わる人が砦のそばで死んだ: 残機を 1 つ減らす。数えたら true。 */
    public static boolean died(ServerPlayer p) {
        Clans.Clan c = Clans.get(p.server).of(p.getUUID());
        if (c == null) return false;
        for (Siege s : ACTIVE.values()) {
            if (!(c.id().equals(s.attacker) || c.id().equals(s.defender)) || p.level() != s.level) continue;
            WorldLayout.Fort f = Forts.byId(s.fort);
            if (f == null || !nearFort(f, p)) continue;
            s.deaths.merge(p.getUUID(), 1, Integer::sum);
            int left = s.lives(p.getUUID());
            p.sendSystemMessage(Component.translatable(left > 0 ? "mmmo.siege.life_left" : "mmmo.siege.life_out", left));
            return true;
        }
        return false;
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (!event.isCanceled() && !ACTIVE.isEmpty() && event.getEntity() instanceof ServerPlayer p) died(p);
    }

    /** 砦の全部の区画が読み込まれているか。 */
    public static boolean footprintLoaded(ServerLevel level, WorldLayout.Fort f) {
        int r = FortLayout.HALF + 1;
        return level.hasChunksAt(f.x() - r, f.z() - r, f.x() + r, f.z() + r);
    }

    /** 写す所(砦の全部の列の、地面の 1 つ下から DECOR_H まで。落とし格子の通り道と旗は門と旗の仕組みに任せる)を決まった順に回る。 */
    private static void eachFortSpot(WorldLayout.Fort f, java.util.function.Consumer<BlockPos> fn) {
        BlockPos flag = Forts.flagPos(f);
        for (int lx = -FortLayout.HALF - 1; lx <= FortLayout.HALF + 1; lx++) {
            for (int lz = -FortLayout.HALF - 1; lz <= FortLayout.HALF + 1; lz++) {
                if (!FortLayout.wall(lx, lz) && !FortLayout.yard(lx, lz)) continue;
                int[] w = FortLayout.world(f, lx, lz);
                boolean gate = FortLayout.gate(lx, lz);
                for (int y = f.y() - 1; y <= f.y() + Forts.DECOR_H; y++) {
                    if (gate && y > f.y() && y <= f.y() + FortLayout.GATE_H) continue;
                    if (w[0] == flag.getX() && w[1] == flag.getZ() && y == flag.getY()) continue;
                    fn.accept(new BlockPos(w[0], y, w[1]));
                }
            }
        }
    }

    /** 砦の今の形(持ち主の飾りも)を写す(ブロックの状態だけ。箱の中身などは写さない)。 */
    public static net.minecraft.nbt.CompoundTag snapshot(ServerLevel level, WorldLayout.Fort f) {
        Map<BlockState, Integer> index = new LinkedHashMap<>();
        List<Integer> ids = new ArrayList<>();
        eachFortSpot(f, p -> ids.add(index.computeIfAbsent(level.getBlockState(p), k -> index.size())));
        net.minecraft.nbt.ListTag palette = new net.minecraft.nbt.ListTag();
        for (BlockState st : index.keySet()) palette.add(net.minecraft.nbt.NbtUtils.writeBlockState(st));
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.put("palette", palette);
        tag.putIntArray("blocks", ids.stream().mapToInt(Integer::intValue).toArray());
        return tag;
    }

    /** 写しの形へ戻す。写しの数が今の形と合わなければ -1(地形の形で直す)。戻した数を返す。 */
    private static int restoreSnapshot(ServerLevel level, WorldLayout.Fort f, net.minecraft.nbt.CompoundTag tag) {
        net.minecraft.nbt.ListTag pal = tag.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
        List<BlockState> palette = new ArrayList<>();
        var blocks = level.holderLookup(net.minecraft.core.registries.Registries.BLOCK);
        for (int i = 0; i < pal.size(); i++) palette.add(net.minecraft.nbt.NbtUtils.readBlockState(blocks, pal.getCompound(i)));
        int[] ids = tag.getIntArray("blocks");
        List<BlockPos> spots = new ArrayList<>();
        eachFortSpot(f, spots::add);
        if (spots.size() != ids.length) return -1;
        int n = 0;
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] < 0 || ids[i] >= palette.size()) continue;
            BlockState want = palette.get(ids[i]), cur = level.getBlockState(spots.get(i));
            if (cur == want) continue;
            level.setBlock(spots.get(i), want, Block.UPDATE_ALL);
            n++;
        }
        return n;
    }

    /** 旗の進み: 攻める側だけが旗のそばに居れば進み、誰も居なければ戻り、争っていれば止まる。 */
    /** 多い側 ÷ 少ない側(少ない側が 0 人でも 1 人として、RATIO_CAP まで)。 */
    public static double ratio(int mine, int theirs) {
        return Math.min(RATIO_CAP, Math.max(1, theirs) / (double) Math.max(1, mine));
    }

    /** その側の 1 人の残機(少ない側だけ増える)。 */
    public static int livesFor(int mine, int theirs) {
        if (mine >= theirs) return LIVES;
        return (int) Math.round(LIVES * ratio(mine, theirs));
    }

    /** その側の攻守の倍率(与える傷に掛け、受ける傷を割る。少ない側だけ 1 より大きい)。 */
    public static double powerFor(int mine, int theirs) {
        if (mine >= theirs) return 1.0;
        return Math.min(DMG_CAP, 1 + DMG_STEP * (ratio(mine, theirs) - 1));
    }

    /** 旗の占拠の速さ(攻める側が少ないと速く、守る側が少ないと遅い)。 */
    public static double holdSpeed(int atk, int def) {
        if (atk < def) return Math.min(HOLD_CAP, 1 + HOLD_STEP * (ratio(atk, def) - 1));
        if (def < atk) return 1 / Math.min(HOLD_CAP, 1 + HOLD_STEP * (ratio(def, atk) - 1));
        return 1.0;
    }

    /** 攻城戦の対人の傷に人数差の是正を掛ける(攻める側と守る側のクランどうし)。 */
    @SubscribeEvent
    public static void onIncomingBalance(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (ACTIVE.isEmpty() || !(event.getEntity() instanceof ServerPlayer victim) || !(event.getSource().getEntity() instanceof ServerPlayer hitter)) return;
        float k = balanceScale(hitter, victim);
        if (k != 1F) event.setAmount(event.getAmount() * k);
    }

    /** 対人の傷の倍率(同じ攻城戦の敵どうしでなければ 1)。 */
    public static float balanceScale(ServerPlayer hitter, ServerPlayer victim) {
        Clans clans = Clans.get(hitter.server);
        Clans.Clan ch = clans.of(hitter.getUUID()), cv = clans.of(victim.getUUID());
        if (ch == null || cv == null || ch == cv) return 1F;
        for (Siege s : ACTIVE.values()) {
            if (s.defender == null) continue;
            boolean hAtk = ch.id().equals(s.attacker) && cv.id().equals(s.defender), hDef = ch.id().equals(s.defender) && cv.id().equals(s.attacker);
            if (!hAtk && !hDef) continue;
            int mine = hAtk ? s.atkCount : s.defCount, theirs = hAtk ? s.defCount : s.atkCount;
            return (float) (powerFor(mine, theirs) / powerFor(theirs, mine));
        }
        return 1F;
    }

    public static int nextHold(int hold, boolean attackers, boolean contested, int dt) {
        return nextHold(hold, attackers, contested, dt, dt);
    }

    /** 旗の進み(up = 進む量、down = 戻る量。人数差の是正で進む量だけ変わる)。 */
    public static int nextHold(int hold, boolean attackers, boolean contested, int up, int down) {
        if (contested) return hold;
        return attackers ? Math.min(HOLD_TICKS, hold + up) : Math.max(0, hold - down);
    }

    public static boolean onFlag(WorldLayout.Fort f, Entity e) {
        BlockPos flag = Forts.flagPos(f);
        return Math.hypot(e.getX() - (flag.getX() + 0.5), e.getZ() - (flag.getZ() + 0.5)) <= FLAG_R && Math.abs(e.getY() - flag.getY()) <= FLAG_DY;
    }

    /** 持ち主の居ない砦の衛兵: 砦に一番近い狩場の出現表から、中庭に guardCount(s, atk) 体。 */
    private static void placeGuards(Siege s, WorldLayout.Fort f, Clans.Clan atk) {
        s.guardCount = guardCount(s, atk);
        spawnGuards(s, f, atk, s.guardCount);
    }

    /** 衛兵の数: GUARDS + 攻める人の 2 人目から 1 人につき GUARDS_PER(GUARDS_MAX まで)。 */
    public static int guardCount(int attackers) {
        return Math.min(GUARDS_MAX, GUARDS + GUARDS_PER * Math.max(0, attackers - 1));
    }

    private static int guardCount(Siege s, Clans.Clan atk) {
        return guardCount(online(s, atk).size());
    }

    /** 攻める側のサーバーに居る人。 */
    private static List<ServerPlayer> online(Siege s, Clans.Clan atk) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : atk.members()) {
            ServerPlayer p = Parties.find(s.level.getServer(), id);
            if (p != null) out.add(p);
        }
        return out;
    }

    /** 衛兵のレベル: 出現表の値と、攻める側の一番高い人のレベル + GUARD_LEVEL_UP の高い方。 */
    public static int guardLevel(int rolled, int topAttacker) {
        return Math.max(rolled, topAttacker + GUARD_LEVEL_UP);
    }

    /** 援軍: 衛兵が置いた数の半分より減っていて、間が空いていれば、元の数まで中庭へ出す(REINFORCE_MAX 回まで)。出したら true。 */
    public static boolean reinforce(Siege s, WorldLayout.Fort f, Clans.Clan atk, long now) {
        s.guards.removeIf(id -> {
            Entity e = s.level.getEntity(id);
            return e == null || !e.isAlive();
        });
        if (s.reinforceLeft <= 0 || s.guards.size() * 2 >= s.guardCount || now < s.reinforceAt) return false;
        s.reinforceLeft--;
        s.reinforceAt = now + REINFORCE_GAP;
        spawnGuards(s, f, atk, s.guardCount - s.guards.size());
        BlockPos at = Forts.homePos(f);
        s.level.playSound(null, at, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 3F, 0.8F);
        for (ServerPlayer p : online(s, atk)) p.sendSystemMessage(Component.translatable("mmmo.siege.reinforce", s.reinforceLeft));
        return true;
    }

    /** 衛兵を n 体、中庭へ出す。 */
    private static void spawnGuards(Siege s, WorldLayout.Fort f, Clans.Clan atk, int n) {
        WorldLayout.Zone zone = null;
        double best = Double.MAX_VALUE;
        for (WorldLayout.Zone z : WorldLayout.ZONES) {
            double d = Math.hypot(z.x() - f.x(), z.z() - f.z());
            if (d < best) {
                best = d;
                zone = z;
            }
        }
        SpawnTable table = zone == null ? null : Spawner.LOADER.get(Mmmo.id(zone.id()));
        if (table == null || table.entries().isEmpty()) return;
        RandomSource rand = s.level.getRandom();
        List<ServerPlayer> on = online(s, atk);
        int party = on.size(), top = 0;
        for (ServerPlayer p : on) top = Math.max(top, com.mmmo.playerclass.Progression.get(p).level());
        for (int i = 0; i < n; i++) {
            SpawnTable.Entry e = pick(table, rand);
            if (e == null) continue;
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(e.mob());
            int lx = rand.nextInt(25) - 12, lz = rand.nextInt(25) - 12;
            if (FortLayout.dais(lx, lz)) lz += 5;
            int[] w = FortLayout.world(f, lx, lz);
            int y = WorldShape.standY(w[0], w[1]);
            if (y < 0 || Math.abs(y - (f.y() + 1)) > 3) y = f.y() + 1;
            if (!(type.create(s.level) instanceof MmmoMob mob)) continue;
            mob.moveTo(w[0] + 0.5, y, w[1] + 0.5, rand.nextFloat() * 360F, 0F);
            mob.finalizeSpawn(s.level, s.level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.EVENT, null);
            mob.setMobLevel(guardLevel(e.levelMin() + rand.nextInt(e.levelMax() - e.levelMin() + 1), top));
            mob.setPartySize(Math.max(1, party));
            mob.restrictTo(Forts.flagPos(f), FortLayout.HALF - 3);
            mob.addTag(GUARD_TAG);
            s.guards.add(mob.getUUID());
            if (!s.level.addFreshEntity(mob)) s.guards.remove(mob.getUUID());
        }
    }

    private static SpawnTable.Entry pick(SpawnTable t, RandomSource rand) {
        int sum = 0;
        for (SpawnTable.Entry e : t.entries()) sum += e.weight();
        if (sum <= 0) return null;
        int r = rand.nextInt(sum);
        for (SpawnTable.Entry e : t.entries()) if ((r -= e.weight()) < 0) return e;
        return null;
    }

    /** 門と旗を持ち主と攻城戦に合わせ、攻城戦の後なら壊れた壁を直す(区画が読み込まれている砦だけ)。banner = 旗も見る。 */
    public static void keep(ServerLevel level, WorldLayout.Fort f, boolean banner) {
        MinecraftServer server = level.getServer();
        Forts forts = Forts.get(server);
        if (ACTIVE.containsKey(f.id())) return;
        if (forts.broken(f.id()) && footprintLoaded(level, f)) {
            restore(level, f);
            forts.repaired(f.id());
        }
        restoreScars(level, f);
        Clans.Clan owner = forts.ownerClan(Clans.get(server), f.id());
        boolean open = owner == null || FortDefense.active(f.id());   // 防衛戦の間は開けたまま(敵が門から入って旗を目指す。2026-11-25)
        if (!open) {
            BlockPos g = Forts.gatePos(f);
            for (UUID id : owner.members()) {
                ServerPlayer p = Parties.find(server, id);
                if (p != null && p.level() == level && p.distanceToSqr(g.getX() + 0.5, g.getY(), g.getZ() + 0.5) <= GATE_OPEN_R * GATE_OPEN_R) open = true;
            }
        }
        setGate(level, f, !open);
        if (banner) setBanner(level, f, owner);
    }

    /** 城門の落とし格子を閉じる / 開ける。閉じるのは門の中に誰も居ない時だけ。 */
    public static void setGate(ServerLevel level, WorldLayout.Fort f, boolean shut) {
        List<BlockPos> cells = new ArrayList<>();
        for (int lx = -FortLayout.GATE_HALF; lx <= FortLayout.GATE_HALF; lx++)
            for (int lz = -FortLayout.HALF; lz <= -(FortLayout.HALF - 1); lz++) {
                int[] w = FortLayout.world(f, lx, lz);
                for (int y = f.y() + 1; y <= f.y() + FortLayout.GATE_H; y++) cells.add(new BlockPos(w[0], y, w[1]));
            }
        if (shut) {
            BlockPos a = cells.get(0), b = cells.get(cells.size() - 1);
            var box = new net.minecraft.world.phys.AABB(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()),
                    Math.max(a.getX(), b.getX()) + 1, b.getY() + 1, Math.max(a.getZ(), b.getZ()) + 1);
            if (!level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box).isEmpty()) return;
        }
        for (BlockPos p : cells) {
            BlockState cur = level.getBlockState(p);
            if (shut && cur.isAir()) {
                level.setBlock(p, Blocks.IRON_BARS.defaultBlockState(), Block.UPDATE_ALL);
            } else if (!shut && cur.is(Blocks.IRON_BARS)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        if (shut) for (BlockPos p : cells) {
            BlockState cur = level.getBlockState(p);
            if (cur.is(Blocks.IRON_BARS)) {
                BlockState shaped = Block.updateFromNeighbourShapes(cur, level, p);
                if (shaped != cur) level.setBlock(p, shaped, Block.UPDATE_CLIENTS);
            }
        }
    }

    /** 真ん中の台の旗: 持ち主の紋章の色(持ち主が居なければ薄い灰色)。門の方を向く。 */
    public static void setBanner(ServerLevel level, WorldLayout.Fort f, @Nullable Clans.Clan owner) {
        BlockPos at = Forts.flagPos(f);
        Block want = owner == null ? Blocks.LIGHT_GRAY_BANNER : BannerBlock.byColor(dye(owner.emblemColor()));
        BlockState cur = level.getBlockState(at);
        if (cur.is(want)) return;
        int rot = switch (f.side()) {
            case 0 -> 8;
            case 1 -> 12;
            case 2 -> 0;
            default -> 4;
        };
        level.setBlock(at, want.defaultBlockState().setValue(BannerBlock.ROTATION, rot), Block.UPDATE_ALL);
    }

    /** 紋章の色 → 染料の色(Clans.EMBLEM_TINTS の順)。 */
    public static DyeColor dye(int color) {
        DyeColor[] map = {DyeColor.RED, DyeColor.ORANGE, DyeColor.YELLOW, DyeColor.LIME, DyeColor.LIGHT_BLUE, DyeColor.BLUE, DyeColor.MAGENTA, DyeColor.WHITE};
        return map[Math.floorMod(color, map.length)];
    }

    /**
     * 壊れた砦を、攻城戦の前の写し(持ち主の飾り)へ戻す。写しが無い・合わない時は地形の形(WorldShape)へ。
     * 門の通り道は落とし格子(setGate)に任せる。戻した数を返す。
     */
    public static int restore(ServerLevel level, WorldLayout.Fort f) {
        Forts forts = Forts.get(level.getServer());
        net.minecraft.nbt.CompoundTag snap = forts.snap(f.id());
        if (snap != null) {
            int back = restoreSnapshot(level, f, snap);
            forts.dropSnap(f.id());
            if (back >= 0) return back;
        }
        int[] n = {0};
        eachFortSpot(f, p -> {
            BlockState[] col = WorldShape.column(p.getX(), p.getZ());
            int i = p.getY() - WorldShape.MIN_Y;
            if (i < 0 || i >= col.length) return;
            BlockState cur = level.getBlockState(p);
            if (cur == col[i] || level.getBlockEntity(p) != null) return;
            level.setBlock(p, col[i], Block.UPDATE_ALL);
            n[0]++;
        });
        return n[0];
    }

    /** 攻城戦で壊れた砦の外の地面を地形の形へ戻す(読み込まれている所だけ。その上 2 つも)。戻した数を返す。 */
    public static int restoreScars(ServerLevel level, WorldLayout.Fort f) {
        Forts forts = Forts.get(level.getServer());
        int n = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long at : forts.scars(f.id())) {
            BlockPos base = BlockPos.of(at);
            if (!level.isLoaded(base)) continue;
            BlockState[] col = WorldShape.column(base.getX(), base.getZ());
            for (int y = base.getY(); y <= base.getY() + 2; y++) {
                int i = y - WorldShape.MIN_Y;
                if (i < 0 || i >= col.length) continue;
                p.set(base.getX(), y, base.getZ());
                BlockState cur = level.getBlockState(p);
                if (cur == col[i] || level.getBlockEntity(p) != null) continue;
                level.setBlock(p, col[i], Block.UPDATE_ALL);
                n++;
            }
            forts.removeScar(f.id(), at);
        }
        return n;
    }

    // ---- 発見と同期

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % Travel.FIND_INTERVAL != 0 || p.level().dimension() != ModDimensions.WORLD) return;
        findAt(p, p.getX(), p.getZ());
    }

    /** (x, z) から見つかる砦を記録する。新しく記録したら true。 */
    public static boolean findAt(ServerPlayer p, double x, double z) {
        WorldLayout.Fort f = Forts.near(x, z);
        if (f == null || !Forts.get(p.server).find(p.getUUID(), f.id())) return false;
        p.sendSystemMessage(Component.translatable("mmmo.siege.found", Component.translatable("site.mmmo." + f.id())));
        send(p, false);
        return true;
    }

    /** 本人へ送る状態。 */
    public static FortStatePayload state(ServerPlayer p, boolean open) {
        MinecraftServer server = p.server;
        Clans clans = Clans.get(server);
        Forts forts = Forts.get(server);
        Clans.Clan mine = clans.of(p.getUUID());
        String home = mine == null ? null : forts.fortOf(mine.id());
        long now = System.currentTimeMillis();
        List<FortStatePayload.Entry> list = new ArrayList<>();
        for (WorldLayout.Fort f : WorldLayout.FORTS) {
            if (!forts.found(p.getUUID(), f.id()) && !f.id().equals(home)) continue;
            Clans.Clan owner = forts.ownerClan(clans, f.id());
            Siege s = ACTIVE.get(f.id());
            Clans.Clan atk = s == null ? null : clans.byId(s.attacker);
            list.add(new FortStatePayload.Entry(f.id(), owner == null ? "" : owner.name(), owner == null ? 0 : owner.emblemShape(), owner == null ? 0 : owner.emblemColor(),
                    forts.protectLeft(clans, f.id(), now), s != null ? FortStatePayload.SIEGE : FortDefense.active(f.id()) ? FortStatePayload.DEFENSE : FortStatePayload.IDLE, atk == null ? "" : atk.name()));
        }
        int lv = com.mmmo.playerclass.Progression.get(p).level();
        List<FortStatePayload.Hire> hires = new ArrayList<>();
        for (SiegeUnits.Offer o : SiegeUnits.offers(p)) hires.add(new FortStatePayload.Hire(o.mob(), o.level(), o.price(), SiegeRoles.of(o.mob()).id()));
        return new FortStatePayload(open, home == null ? "" : home, mine != null && mine.staff(p.getUUID()), List.copyOf(list), List.copyOf(hires));
    }

    public static void send(ServerPlayer p, boolean open) {
        if (!(p instanceof FakePlayer) && p.connection != null) PacketDistributor.sendToPlayer(p, state(p, open));
    }

    /** 全員へ送り直す(持ち主・攻城戦が変わった時)。 */
    public static void syncAll(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) send(p, false);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) send(p, false);
    }

    /** 保存から読まれた衛兵(終わった攻城戦の残り)は捨てる。 */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !event.getEntity().getTags().contains(GUARD_TAG)) return;
        for (Siege s : ACTIVE.values()) if (s.guards.contains(event.getEntity().getUUID())) return;
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        for (Siege s : ACTIVE.values()) s.bar.removeAllPlayers();
        ACTIVE.clear();
    }
}
