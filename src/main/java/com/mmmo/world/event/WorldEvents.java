package com.mmmo.world.event;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.WorldShape;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 情勢イベント(依頼者の決定 2026-11-14)。定義は data/mmmo/rpg/events/(EventDef)。数値は私の判断の初期値。
 * <ul>
 *   <li>起き方: CHECK ごとに、近く(場所から radius + NEAR)にプレイヤーが居る定義を、1 日 per_day 回の割合で起こす(同じ種類は 1 つの場所で 1 つまで)。
 *       始まる WARN 前に近くの人へ予告。襲撃は定義の per_day を低くしてある(依頼者の指示: 襲撃だけ頻度を低く)。</li>
 *   <li>襲撃: 町の外の輪から波ごとに敵が来て町へ向かう。全部の波を時間内に倒せば成功(加わった人へ経験値とヴェル)。
 *       時間切れは失敗(罰は無い。2026-11-17 に店が閉まるのを無くした)。</li>
 *   <li>異変: 狩場に強い敵(レベル + ANOMALY_LEVEL・体力 ANOMALY_HP 倍・光る)。倒すと加わった人へ経験値 ANOMALY_EXP 倍と装備をもう 1 回抽選。時間で消える。</li>
 *   <li>恵み: 範囲の中で、倒した経験値・装備の落ちる率・採集の量が増える(expScale・dropScale・gatherScale)。</li>
 * </ul>
 * 近くの人には上の帯(ボスバー)で名前と残りを見せる。状態はメモリだけ(サーバーを止めると消える)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class WorldEvents {

    public static final RpgJsonLoader<EventDef> LOADER = new RpgJsonLoader<>("events", EventDef.CODEC, Map.of());

    public static final int CHECK = 1200, DAY = 24000, WARN = 1200, TICK = 20, NEAR = 200, SHOP_CLOSE = 12000, RAID_RING = 28;
    public static final int ANOMALY_LEVEL = 5;
    public static final double ANOMALY_HP = 4.0, ANOMALY_EXP = 3.0, RAID_EXP_RATIO = 0.15;
    /** 異変の育ち(依頼者の決定 2026-11-14: 放っておくと育つ)。時間切れで 1 段(侵食)→ 2 段(異変の主)→ その次の時間切れで主が近くの町へ襲撃の指揮官として来る。鎮めると 0 へ。
     *  段ごとに: 異変の敵のレベル +GROW_LEVEL・体力 +GROW_HP 倍、報酬の経験値 +1 倍、狩場の普通の敵のレベル +ZONE_LEVEL、起きやすさ ×(1 + 段)。 */
    public static final int GROW_MAX = 2, GROW_LEVEL = 3, ZONE_LEVEL = 2;
    public static final double GROW_HP = 2.0;
    public static final ResourceLocation ELITE_HP = Mmmo.id("event_elite_hp"), ELITE_ATTACK = Mmmo.id("event_elite_attack");

    /** 起きている(または予告中の)イベント。 */
    public static final class Running {
        public final String id;
        public final EventDef def;
        public final long start, end;
        int wave = -1;
        /** 今の波の敵が出せたか(区画が読み込まれていない時は出せず、次の確認で出し直す。出せないまま波を抜けない)。 */
        boolean spawned;
        final Set<UUID> mobs = new HashSet<>();
        final Set<UUID> joined = new HashSet<>();
        final ServerBossEvent bar;
        boolean announced;
        /** 倒すだけではない出来事の中身(隊商・吹雪・百鬼夜行。FieldEvents)。無ければ null。 */
        @Nullable FieldEvents.Field field;
        /** 異変の育ちの段(始めた時に決める)。 */
        int stage;
        /** 強い敵(異変の敵と、襲撃に来た異変の主)。倒すと異変の報酬。 */
        final Set<UUID> elites = new HashSet<>();
        /** 襲撃の最後の波に加わる異変の主(無ければ null)。 */
        @Nullable EventDef.Spawn commander;

        Running(String id, EventDef def, long start) {
            this.id = id;
            this.def = def;
            this.start = start;
            this.end = start + def.duration();
            this.bar = new ServerBossEvent(Component.translatable("event.mmmo." + id), color(def), BossEvent.BossBarOverlay.PROGRESS);
        }

        public boolean started(long now) {
            return now >= start;
        }

        public int left() {
            return mobs.size();
        }
    }

    private static final Map<String, Running> RUNNING = new HashMap<>();
    /** 失敗した襲撃の町の店が閉まっている間(イベント名 → 開く時刻)。 */
    private static final Map<String, Long> CLOSED = new HashMap<>();

    private WorldEvents() {}

    private static BossEvent.BossBarColor color(EventDef d) {
        return switch (d.type()) {
            case EventDef.RAID -> BossEvent.BossBarColor.RED;
            case EventDef.ANOMALY, EventDef.PARADE -> BossEvent.BossBarColor.PURPLE;
            case EventDef.CARAVAN, EventDef.HARVEST, EventDef.DASH -> BossEvent.BossBarColor.YELLOW;
            case EventDef.BLIZZARD -> BossEvent.BossBarColor.BLUE;
            default -> BossEvent.BossBarColor.GREEN;
        };
    }

    /** 名前(育った異変は「侵食」「異変の主」を付ける)。 */
    static Component title(Running r) {
        Component name = Component.translatable("event.mmmo." + r.id);
        return r.stage > 0 ? Component.translatable("mmmo.event.stage." + r.stage, name) : name;
    }

    public static Map<String, Running> running() {
        return RUNNING;
    }

    private static boolean inside(EventDef d, double x, double z, double extra) {
        double dx = x - d.x(), dz = z - d.z(), r = d.radius() + extra;
        return dx * dx + dz * dz <= r * r;
    }

    static List<ServerPlayer> near(ServerLevel level, EventDef d, double extra) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && inside(d, p.getX(), p.getZ(), extra)) out.add(p);
        for (ServerPlayer p : com.mmmo.party.Parties.TEST_PLAYERS.values()) if (p.level() == level && !out.contains(p) && inside(d, p.getX(), p.getZ(), extra)) out.add(p);
        return out;
    }

    // ---- 起こす・終える

    /** 起こす(予告 warn tick の後に始まる)。同じ名前が動いていれば false。 */
    public static boolean start(ServerLevel level, String id, int warn) {
        EventDef d = LOADER.get(Mmmo.id(id));
        if (d == null || RUNNING.containsKey(id)) return false;
        Running r = new Running(id, d, level.getGameTime() + warn);
        if (EventDef.ANOMALY.equals(d.type())) r.stage = Math.min(GROW_MAX, EventRecords.get(level.getServer()).growth(id));
        r.bar.setName(title(r));
        RUNNING.put(id, r);
        for (ServerPlayer p : near(level, d, NEAR + 200)) p.sendSystemMessage(Component.translatable("mmmo.event.warn." + d.type(), title(r), warn / 20));
        if (warn <= 0) begin(level, r);
        return true;
    }

    private static void begin(ServerLevel level, Running r) {
        r.announced = true;
        level.playSound(null, BlockPos.containing(r.def.x(), WorldShape.standY(r.def.x(), r.def.z()), r.def.z()),
                EventDef.RAID.equals(r.def.type()) ? SoundEvents.RAID_HORN.value() : SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 4F, 1F);
        for (ServerPlayer p : near(level, r.def, NEAR + 200)) p.sendSystemMessage(Component.translatable("mmmo.event.begin." + r.def.type(), title(r)));
        if (r.def.field()) {
            for (ServerPlayer p : near(level, r.def, NEAR)) p.sendSystemMessage(Component.translatable("mmmo.event.how." + r.def.type()));
            r.field = FieldEvents.create(r);
            r.field.begin(level);
            return;
        }
        if (EventDef.ANOMALY.equals(r.def.type())) {
            r.wave = 0;
            spawnWave(level, r);
        } else if (EventDef.RAID.equals(r.def.type())) {
            nextWave(level, r);
        }
    }

    /** 終える(success = 襲撃と異変の成功)。 */
    public static void finish(ServerLevel level, String id, boolean success) {
        Running r = RUNNING.remove(id);
        if (r != null) close(level, r, success);
    }

    static void close(ServerLevel level, Running r, boolean success) {
        r.bar.removeAllPlayers();
        Map<UUID, Double> shares = new HashMap<>();
        double score = r.field != null && success ? r.field.score() : 0;
        if (r.field != null) {
            success = score > 0;
            for (UUID u : r.joined) shares.put(u, r.field.shareOf(u));   // 片付ける前に数える(隊商は、着いた者を片付けると 0 になり、礼が出なかった)
            r.field.hide(level);
            r.field.clear(level);
        }
        for (UUID u : r.mobs) {
            var e = level.getEntity(u);
            if (e != null) e.discard();
        }
        if (!r.announced) return;
        for (ServerPlayer p : near(level, r.def, NEAR + 200)) {
            p.sendSystemMessage(Component.translatable("mmmo.event.end." + r.def.type() + (EventDef.BLESSING.equals(r.def.type()) ? "" : success ? ".win" : ".lose"),
                    title(r)));
        }
        if (EventDef.ANOMALY.equals(r.def.type())) grow(level, r, success);
        if (EventDef.RAID.equals(r.def.type()) || r.field != null) {
            if (success) {
                int lv = maxLevel(r);
                for (UUID u : r.joined) {
                    ServerPlayer p = com.mmmo.party.Parties.find(level.getServer(), u);
                    double share = r.field != null ? shares.getOrDefault(u, 0.0) : 1;
                    if (p == null || share <= 0) continue;
                    long exp = Math.round(Baseline.expBase(Baseline.data(), lv) * RAID_EXP_RATIO * share);   // 後半の重さを掛けない(2026-12-18)
                    long vel = Math.round(Baseline.mobVel(Baseline.data(), com.mmmo.core.balance.MobRole.ELITE, lv) * 5 * share);
                    if (r.field != null) com.mmmo.guild.Escorts.giveItems(p, lv);   // 礼の品(護衛の依頼と同じ薬)
                    Progression.addExp(p, exp);
                    com.mmmo.economy.Money.add(p, vel);
                    p.sendSystemMessage(Component.translatable(r.field != null ? "mmmo.event.thanks" : "mmmo.event.reward", exp, vel));
                }
            }
            // 負けた時の罰(町の店が閉まる)は無くした(依頼者の指示 2026-11-17)
        }
    }

    /** 異変の育ち: 鎮めれば 0、時間切れで 1 段上がる。主の段で逃すと、主が近くの町へ襲撃に来る。 */
    private static void grow(ServerLevel level, Running r, boolean success) {
        EventRecords rec = EventRecords.get(level.getServer());
        if (success) {
            rec.setGrowth(r.id, 0);
            return;
        }
        if (r.stage < GROW_MAX) {
            rec.setGrowth(r.id, r.stage + 1);
            for (ServerPlayer p : near(level, r.def, NEAR + 200)) p.sendSystemMessage(Component.translatable("mmmo.event.grow." + (r.stage + 1), Component.translatable("event.mmmo." + r.id)));
            return;
        }
        rec.setGrowth(r.id, 0);
        String raid = nearestRaid(r.def);
        if (raid == null || RUNNING.containsKey(raid) || r.def.waves().isEmpty() || r.def.waves().get(0).isEmpty()) return;
        if (start(level, raid, WARN)) {
            Running rr = RUNNING.get(raid);
            rr.commander = r.def.waves().get(0).get(0);
            rr.stage = GROW_MAX;
            for (ServerPlayer p : near(level, rr.def, NEAR + 200)) p.sendSystemMessage(Component.translatable("mmmo.event.lord_raid", Component.translatable("event.mmmo." + r.id), Component.translatable("event.mmmo." + raid)));
        }
    }

    @Nullable
    private static String nearestRaid(EventDef from) {
        String best = null;
        double bd = Double.MAX_VALUE;
        for (Map.Entry<ResourceLocation, EventDef> e : LOADER.all().entrySet()) {
            if (!EventDef.RAID.equals(e.getValue().type())) continue;
            double d = Math.hypot(e.getValue().x() - from.x(), e.getValue().z() - from.z());
            if (d < bd) {
                bd = d;
                best = e.getKey().getPath();
            }
        }
        return best;
    }

    /** 狩場の普通の敵のレベルの上乗せ(その狩場の異変が育っている時)。 */
    public static int zoneLevel(MinecraftServer server, int x, int z) {
        EventRecords rec = EventRecords.get(server);
        int best = 0;
        for (Map.Entry<ResourceLocation, EventDef> e : LOADER.all().entrySet()) {
            EventDef d = e.getValue();
            if (EventDef.ANOMALY.equals(d.type()) && inside(d, x, z, 0)) best = Math.max(best, Math.min(GROW_MAX, rec.growth(e.getKey().getPath())));
        }
        return best * ZONE_LEVEL;
    }

    static int maxLevel(Running r) {
        int lv = Math.max(1, r.def.level());
        for (List<EventDef.Spawn> w : r.def.waves()) for (EventDef.Spawn s : w) lv = Math.max(lv, s.level());
        return lv;
    }

    private static void nextWave(ServerLevel level, Running r) {
        r.wave++;
        if (r.wave >= r.def.waves().size()) {
            finish(level, r.id, true);
            return;
        }
        r.spawned = false;
        spawnWave(level, r);
        for (ServerPlayer p : near(level, r.def, NEAR)) p.displayClientMessage(Component.translatable("mmmo.event.wave", r.wave + 1, r.def.waves().size()), true);
    }

    private static void spawnWave(ServerLevel level, Running r) {
        if (r.wave < 0 || r.wave >= r.def.waves().size()) return;
        boolean elite = EventDef.ANOMALY.equals(r.def.type());
        for (EventDef.Spawn s : r.def.waves().get(r.wave)) spawn(level, r, s, elite ? r.stage : -1);
        // 襲撃の最後の波には、育ちきって逃した異変の主が加わる
        if (!elite && r.commander != null && r.wave == r.def.waves().size() - 1) spawn(level, r, new EventDef.Spawn(r.commander.mob(), 1, r.commander.level()), GROW_MAX);
        r.spawned = !r.mobs.isEmpty();
    }

    /** 敵を出す(襲撃 = 町の外の輪、異変 = 場所の近く。stage = 異変の強い敵の育ちの段、-1 = 普通の敵)。 */
    private static void spawn(ServerLevel level, Running r, EventDef.Spawn s, int stage) {
        boolean elite = stage >= 0;
        boolean ring = EventDef.RAID.equals(r.def.type());
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(s.mob());
        RandomSource rand = level.random;
        for (int i = 0; i < s.count(); i++) {
            BlockPos at = null;
            for (int t = 0; t < 12 && at == null; t++) {
                double a = rand.nextDouble() * Math.PI * 2;
                double d = !ring ? rand.nextDouble() * r.def.radius() * 0.5 : r.def.radius() + RAID_RING * (0.6 + rand.nextDouble() * 0.4);
                int x = (int) Math.floor(r.def.x() + Math.cos(a) * d), z = (int) Math.floor(r.def.z() + Math.sin(a) * d);
                if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
                int y = WorldShape.standY(x, z);
                if (y >= 0) at = new BlockPos(x, y, z);
            }
            if (at == null || !(type.create(level) instanceof MmmoMob mob)) continue;
            mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, rand.nextFloat() * 360F, 0F);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            mob.setMobLevel(s.level() + (elite ? ANOMALY_LEVEL + stage * GROW_LEVEL : 0));
            mob.setPersistenceRequired();
            if (elite) {
                AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
                if (hp != null) hp.addPermanentModifier( new AttributeModifier(ELITE_HP, ANOMALY_HP + stage * GROW_HP - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                mob.setHealth(mob.getMaxHealth());
                mob.setCustomName(Component.translatable(stage >= GROW_MAX ? "mmmo.event.lord_name" : "mmmo.event.elite_name", mob.getType().getDescription()));
                mob.setCustomNameVisible(true);
                mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, r.def.duration(), 0, false, false));
            }
            if (level.addFreshEntity(mob)) {
                r.mobs.add(mob.getUUID());
                if (elite) r.elites.add(mob.getUUID());
            }
        }
    }

    // ---- 毎 tick

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel found = server.overworld();
        for (ServerLevel l : server.getAllLevels()) if (ModDimensions.isWorld(l)) found = l;
        final ServerLevel level = found;
        long now = level.getGameTime();
        for (Running r : RUNNING.values()) if (r.field != null) FieldEvents.tick(level, r, now);
        if (now % TICK != 0) return;
        // 起こす(本作の世界の中だけ。GameTest の場などでは勝手に起こさない)
        if (now % CHECK == 0 && ModDimensions.isWorld(level)) roll(level);
        // 進める
        for (Iterator<Running> it = new ArrayList<>(RUNNING.values()).iterator(); it.hasNext(); ) {
            Running r = it.next();
            if (!r.started(now)) continue;
            if (!r.announced) begin(level, r);
            if (!RUNNING.containsKey(r.id)) continue;
            if (now >= r.end || r.field != null && r.field.done) {
                finish(level, r.id, EventDef.BLESSING.equals(r.def.type()) || r.field != null && (r.field.done || r.field.survivesTimeout()));
                continue;
            }
            if (EventDef.BLESSING.equals(r.def.type())) bless(level, r, now);
            // 消えた敵を数から外す
            r.mobs.removeIf(u -> !(level.getEntity(u) instanceof MmmoMob m) || !m.isAlive());
            if (EventDef.RAID.equals(r.def.type())) {
                steer(level, r);
                if (r.mobs.isEmpty()) {
                    if (r.spawned) nextWave(level, r);
                    else spawnWave(level, r);
                }
            } else if (EventDef.ANOMALY.equals(r.def.type()) && r.mobs.isEmpty()) {
                if (!r.spawned) spawnWave(level, r);
                else {
                    finish(level, r.id, true);
                    continue;
                }
            }
            if (!RUNNING.containsKey(r.id)) continue;
            bar(level, r, now);
        }
    }

    /** 1 日 per_day 回の割合で起こす(近くに人が居て、同じ種類が近くで動いていない時)。 */
    private static void roll(ServerLevel level) {
        for (Map.Entry<ResourceLocation, EventDef> e : LOADER.all().entrySet()) {
            String id = e.getKey().getPath();
            EventDef d = e.getValue();
            if (RUNNING.containsKey(id) || near(level, d, NEAR).isEmpty() || !FieldEvents.allowed(level, d)) continue;
            int grown = EventDef.ANOMALY.equals(d.type()) ? Math.min(GROW_MAX, EventRecords.get(level.getServer()).growth(id)) : 0;
            if (level.random.nextDouble() >= d.perDay() * (1 + grown) * CHECK / (double) DAY) continue;
            boolean busy = false;
            for (Running r : RUNNING.values()) busy |= r.def.type().equals(d.type()) && Math.hypot(r.def.x() - d.x(), r.def.z() - d.z()) < r.def.radius() + d.radius() + NEAR;
            if (!busy) start(level, id, WARN);
        }
    }

    /** 襲撃の敵は、狙いが無ければ町の真ん中へ向かう。 */
    private static void steer(ServerLevel level, Running r) {
        for (UUID u : r.mobs) {
            if (level.getEntity(u) instanceof MmmoMob m && m.getTarget() == null && m.getNavigation().isDone()) {
                m.getNavigation().moveTo(r.def.x() + 0.5, WorldShape.standY(r.def.x(), r.def.z()), r.def.z() + 0.5, 1.0);
            }
        }
    }

    private static void bar(ServerLevel level, Running r, long now) {
        List<ServerPlayer> here = near(level, r.def, NEAR);
        for (ServerPlayer p : new ArrayList<>(r.bar.getPlayers())) if (!here.contains(p)) r.bar.removePlayer(p);
        for (ServerPlayer p : here) r.bar.addPlayer(p);
        r.bar.setProgress(Math.max(0F, Math.min(1F, (r.end - now) / (float) r.def.duration())));
        if (EventDef.RAID.equals(r.def.type())) {
            r.bar.setName(Component.translatable("mmmo.event.bar.raid", title(r), r.wave + 1, r.def.waves().size(), r.left()));
        }
        if (r.field != null) r.bar.setName(r.field.bar(title(r)));
    }

    // ---- 加わった人・報酬

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p)) return;
        UUID u = event.getEntity().getUUID();
        for (Running r : RUNNING.values()) if (r.mobs.contains(u)) {
            r.joined.add(p.getUUID());
            if (r.field != null) FieldEvents.onHit(p.serverLevel(), r, p);
        }
    }

    /** 異変の敵を倒した: 加わった人へ経験値の上乗せと、装備をもう 1 回抽選。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof MmmoMob mob) || !(mob.level() instanceof ServerLevel level)) return;
        for (Running r : RUNNING.values()) {
            if (!r.elites.contains(mob.getUUID())) continue;
            for (UUID u : r.joined) {
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(u);
                if (p == null) continue;
                long exp = Math.round(Baseline.mobExp(mob.def().role(), mob.mobLevel()) * (ANOMALY_EXP + r.stage - 1));
                if (exp > 0) Progression.addExp(p, exp);
                ItemStack gear = com.mmmo.loot.GearGen.drop(Baseline.data(), com.mmmo.core.balance.MobRole.BOSS, mob.mobLevel(), Progression.get(p).classId(), 1.0, level.random);
                if (!gear.isEmpty()) com.mmmo.house.Mail.give(p, gear);
                p.sendSystemMessage(Component.translatable("mmmo.event.elite_reward", exp));
            }
        }
    }

    // ---- 恵みと店

    /** 受けている恵み(効果 mmmo:blessing が付いている間。依頼者の指示 2026-11-15: 地域でなくプレイヤーに付け、死んだら消える)。 */
    @Nullable
    private static EventDef blessing(Player p) {
        if (!p.hasEffect(com.mmmo.core.registry.ModEffects.BLESSING)) return null;
        String id = p.getData(com.mmmo.core.registry.ModAttachments.BLESSING);
        return id.isEmpty() ? null : LOADER.get(com.mmmo.Mmmo.id(id));
    }

    /** 恵みの間、その地域に居るプレイヤーに恵みを付ける(恵みが終わる時刻まで)。 */
    private static void bless(ServerLevel level, Running r, long now) {
        for (ServerPlayer p : level.players()) blessNear(p);
    }

    /** 始まっている恵みの地域の中なら、恵みを付ける。 */
    public static void blessNear(ServerPlayer p) {
        long now = p.serverLevel().getGameTime();
        for (Running r : RUNNING.values()) {
            if (EventDef.BLESSING.equals(r.def.type()) && r.announced && now < r.end && inside(r.def, p.getX(), p.getZ(), 0))
                bless(p, r.id, (int) Math.max(1, r.end - now));
        }
    }

    /** 恵みを付ける(left 刻みの間)。 */
    public static void bless(ServerPlayer p, String id, int left) {
        var cur = p.getEffect(com.mmmo.core.registry.ModEffects.BLESSING);
        if (cur != null && id.equals(p.getData(com.mmmo.core.registry.ModAttachments.BLESSING)) && cur.getDuration() >= left - TICK) return;
        p.setData(com.mmmo.core.registry.ModAttachments.BLESSING, id);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mmmo.core.registry.ModEffects.BLESSING, left, 0, false, false, true));
    }

    public static double expScale(Player p) {
        EventDef d = blessing(p);
        return d == null ? 1 : d.exp();
    }

    public static double dropScale(Player p) {
        EventDef d = blessing(p);
        return d == null ? 1 : d.drop();
    }

    public static double gatherScale(Player p) {
        EventDef d = blessing(p);
        return d == null ? 1 : d.gather();
    }

    /** 襲撃に失敗した町の中か(店が閉まる)。 */
    public static boolean shopsClosed(ServerPlayer p) {
        long now = p.serverLevel().getGameTime();
        for (Iterator<Map.Entry<String, Long>> it = CLOSED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Long> e = it.next();
            if (now >= e.getValue()) {
                it.remove();
                continue;
            }
            EventDef d = LOADER.get(Mmmo.id(e.getKey()));
            if (d != null && inside(d, p.getX(), p.getZ(), 0)) return true;
        }
        return false;
    }

    /** テスト用: 全部を止める(育ちも消す)。 */
    public static void reset(ServerLevel level) {
        for (Running r : RUNNING.values()) {
            r.bar.removeAllPlayers();
            if (r.field != null) {
                r.field.hide(level);
                r.field.clear(level);
            }
            for (UUID u : r.mobs) {
                var e = level.getEntity(u);
                if (e != null) e.discard();
            }
        }
        EventRecords.get(level.getServer()).clear();
        RUNNING.clear();
        CLOSED.clear();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        for (Running r : RUNNING.values()) r.bar.removeAllPlayers();
        RUNNING.clear();
        CLOSED.clear();
    }
}
