package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.mob.MmmoMob;
import com.mmmo.party.Clans;
import com.mmmo.party.Parties;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 砦の防衛戦(タワーディフェンス。依頼者の決定 2026-11-25): 持ち主のクランの人が砦の画面で始める。魔物の波が門から入り、地下の旗を目指す。
 * 守りはプレイヤーと傭兵(依頼者の指示 2026-12-09。Siegeworks の兵器は 2026-12-09 に外した)。傭兵は持ち主のクランの人が赤い線の内に札で置く(守る側。world/SiegeUnits)。
 * 傭兵の入れ物は Defense.units(攻城戦と同じ Sieges.Siege。波の敵は raiders = 攻める側)。終わると生き残った傭兵は札で戻る。旗まで LEAK_LIMIT 体来られたら負け。WAVES 波を耐えたら勝ち。
 * 報酬: クランの経験値と、そばに居たクランの人にヴェルと素材(耐えた波の数に応じて)。状態はメモリだけ(サーバーが止まると終わる)。
 * 数値はすべて私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class FortDefense {

    public enum Result { OK, NO_CLAN, NOT_OWNER, NOT_HERE, BUSY, COOLDOWN, NO_TABLE }

    /** 波の数・旗まで来られてよい数(これで負け)・1 波目までの間・波と波の間・誰も居ない時に負けになるまで(tick)。 */
    public static final int WAVES = 10, LEAK_LIMIT = 5, FIRST_DELAY = 200, BETWEEN = 300, ABANDON = 600;
    /** 波の敵の数 = BASE + PER_WAVE × 波 に、人数の倍率(1 + PARTY_STEP × (人数 − 1)、PARTY_CAP 人まで)。同時に居る上限 MAX_ALIVE。 */
    public static final int BASE = 4, PER_WAVE = 2, PARTY_CAP = 6, MAX_ALIVE = 40;
    public static final double PARTY_STEP = 0.5;
    /** 波ごとに上がる敵のレベル(LEVEL_STEP 波ごとに 1)・最後の波の追加のレベル。 */
    public static final int LEVEL_STEP = 3, LAST_WAVE_LEVEL = 5;
    /** 同じ砦の次の防衛戦まで(現実のミリ秒)。 */
    public static final long COOLDOWN_MS = 30L * 60 * 1000;
    /** 報酬: クランの経験値(耐えた 1 波ごと・勝ち)、ヴェル(雑魚何体分か。1 波ごと・勝ち)、素材(耐えた 1 波ごとに落とし物の表を 1 回)。 */
    public static final long CLAN_EXP_PER_WAVE = 10, CLAN_EXP_WIN = 50;
    public static final double VEL_PER_WAVE = 5, VEL_WIN = 20;
    /** 敵の出る所(門の外。門の向きを北に揃えた座標の奥行き・横の幅)。 */
    public static final int SPAWN_OUT = 16, SPAWN_SPREAD = 6;
    /** 行進の目標の優先度(近寄る 2 より後、ぶらつき 5 より前)。 */
    public static final int MARCH_PRIORITY = 4;
    public static final String TAG = "mmmo_defense";
    public static final int TICK = 10;

    public static final class Defense {
        public final String fort;
        public final UUID clan;
        public final ServerLevel level;
        int wave, pending, leaks, idle;
        long nextAt;
        final Set<UUID> mobs = new HashSet<>();
        /** 傭兵の入れ物(守る側の傭兵・波の敵。2026-12-09)。 */
        final Sieges.Siege units;
        final ServerBossEvent bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);

        Defense(String fort, UUID clan, ServerLevel level, long now) {
            this.fort = fort;
            this.clan = clan;
            this.level = level;
            this.nextAt = now + FIRST_DELAY;
            this.units = Sieges.Siege.forDefense(fort, clan, level, now);
        }

        /** 傭兵の入れ物。 */
        public Sieges.Siege units() {
            return units;
        }

        public int wave() {
            return wave;
        }

        public int leaks() {
            return leaks;
        }

        public Set<UUID> mobs() {
            return Set.copyOf(mobs);
        }
    }

    private static final Map<String, Defense> ACTIVE = new LinkedHashMap<>();
    private static final Map<String, Long> LAST_END = new HashMap<>();

    private FortDefense() {}

    /** 防衛戦の傭兵の入れ物(進行中の防衛戦の分。world/SiegeUnits)。 */
    public static List<Sieges.Siege> unitBattles() {
        List<Sieges.Siege> out = new ArrayList<>(ACTIVE.size());
        for (Defense d : ACTIVE.values()) out.add(d.units);
        return out;
    }

    public static boolean active(String fort) {
        return ACTIVE.containsKey(fort);
    }

    @Nullable
    public static Defense at(String fort) {
        return ACTIVE.get(fort);
    }

    /** 波の敵の数(純関数)。 */
    public static int waveSize(int wave, int defenders) {
        int n = Math.max(1, Math.min(defenders, PARTY_CAP));
        return (int) Math.round((BASE + PER_WAVE * wave) * (1 + PARTY_STEP * (n - 1)));
    }

    /** 耐えた波の数に応じた報酬のクランの経験値(純関数)。 */
    public static long clanExp(int cleared, boolean won) {
        return CLAN_EXP_PER_WAVE * cleared + (won ? CLAN_EXP_WIN : 0);
    }

    /** 道しるべ(門の外 → 門の内 → 本丸の戸口の前 → 大広間 → 地下への段の上 → 段の下 → 旗)。 */
    public static List<Vec3> path(WorldLayout.Fort f) {
        int g = f.y() + 1, b = f.y() - FortLayout.BASEMENT_DEPTH + 1;
        int stairZ = FortLayout.KEEP_Z0 + FortLayout.STAIR_R0;
        int[][] local = {{0, -FortLayout.HALF - 3, g}, {0, -FortLayout.GATEHOUSE_IN + 4, g}, {0, FortLayout.KEEP_Z0 - 2, g}, {0, FortLayout.KEEP_Z0 + 2, g},
                {FortLayout.STAIR_X0, stairZ - 1, g}, {FortLayout.STAIR_X0, stairZ + FortLayout.BASEMENT_DEPTH, b}, {0, 0, b}};
        List<Vec3> out = new ArrayList<>();
        for (int[] l : local) {
            int[] w = FortLayout.world(f, l[0], l[1]);
            out.add(new Vec3(w[0] + 0.5, l[2], w[1] + 0.5));
        }
        return out;
    }

    /** 始められるか。 */
    public static Result check(ServerPlayer p, String fort, long nowMs) {
        Clans clans = Clans.get(p.server);
        Clans.Clan mine = clans.of(p.getUUID());
        if (mine == null) return Result.NO_CLAN;
        WorldLayout.Fort f = Forts.byId(fort);
        Clans.Clan owner = f == null ? null : Forts.get(p.server).ownerClan(clans, fort);
        if (owner == null || !owner.id().equals(mine.id())) return Result.NOT_OWNER;
        if (!Sieges.inZone(f, p.getX(), p.getZ()) || p.level() != levelOf(p.server)) return Result.NOT_HERE;
        if (ACTIVE.containsKey(fort) || Sieges.at(fort) != null) return Result.BUSY;
        Long last = LAST_END.get(fort);
        if (last != null && nowMs - last < COOLDOWN_MS) return Result.COOLDOWN;
        if (table(f) == null) return Result.NO_TABLE;
        return Result.OK;
    }

    /** 始める(合図 SiegeActionPayload.DEFEND)。 */
    public static Result start(ServerPlayer p, String fort) {
        Result r = check(p, fort, System.currentTimeMillis());
        if (r != Result.OK) {
            p.sendSystemMessage(Component.translatable("mmmo.defense.result." + r.name().toLowerCase(Locale.ROOT), cooldownMinutes(fort)));
            return r;
        }
        Clans.Clan clan = Clans.get(p.server).of(p.getUUID());
        ServerLevel level = levelOf(p.server);
        Defense d = new Defense(fort, clan.id(), level, level.getGameTime());
        ACTIVE.put(fort, d);
        tell(p.server, clan, Component.translatable("mmmo.defense.started", Component.translatable("site.mmmo." + fort), WAVES, LEAK_LIMIT));
        Sieges.syncAll(p.server);
        return Result.OK;
    }

    private static long cooldownMinutes(String fort) {
        Long last = LAST_END.get(fort);
        return last == null ? 0 : Math.max(0, (COOLDOWN_MS - (System.currentTimeMillis() - last) + 59_999) / 60_000);
    }

    private static ServerLevel levelOf(MinecraftServer server) {
        ServerLevel l = server.getLevel(ModDimensions.WORLD);
        return l != null ? l : server.overworld();
    }

    /** 砦に一番近い狩場の出現表(攻城戦の衛兵と同じ選び方)。 */
    @Nullable
    static SpawnTable table(@Nullable WorldLayout.Fort f) {
        if (f == null) return null;
        WorldLayout.Zone zone = null;
        double best = Double.MAX_VALUE;
        for (WorldLayout.Zone z : WorldLayout.ZONES) {
            double d = Math.hypot(z.x() - f.x(), z.z() - f.z());
            if (d < best) {
                best = d;
                zone = z;
            }
        }
        SpawnTable t = zone == null ? null : Spawner.LOADER.get(Mmmo.id(zone.id()));
        return t == null || t.entries().isEmpty() ? null : t;
    }

    @Nullable
    private static SpawnTable.Entry pick(SpawnTable t, RandomSource rand) {
        int sum = 0;
        for (SpawnTable.Entry e : t.entries()) sum += e.weight();
        if (sum <= 0) return null;
        int r = rand.nextInt(sum);
        for (SpawnTable.Entry e : t.entries()) if ((r -= e.weight()) < 0) return e;
        return null;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE.isEmpty() || event.getServer().getTickCount() % TICK != 0) return;
        for (Defense d : List.copyOf(ACTIVE.values())) step(event.getServer(), d, d.level.getGameTime());
    }

    /** 防衛戦を 1 回進める(TICK ごと。テストからも呼ぶ)。 */
    public static void step(MinecraftServer server, Defense d, long now) {
        WorldLayout.Fort f = Forts.byId(d.fort);
        Clans.Clan clan = Clans.get(server).byId(d.clan);
        if (f == null || clan == null) {
            end(server, d, false);
            return;
        }
        // 守っている人(砦のそばのクランの人)
        List<ServerPlayer> defenders = defenders(server, d, f, clan);
        d.idle = defenders.isEmpty() ? d.idle + TICK : 0;
        if (d.idle >= ABANDON) {
            end(server, d, false);
            return;
        }
        // 倒れた・旗まで来た敵
        d.mobs.removeIf(id -> {
            Entity e = d.level.getEntity(id);
            if (e == null || !e.isAlive()) {
                d.units.raiders.remove(id);
                return true;
            }
            if (Sieges.onFlag(f, e)) {
                d.units.raiders.remove(id);
                d.leaks++;
                e.discard();
                for (ServerPlayer p : defenders) p.displayClientMessage(Component.translatable("mmmo.defense.leak", d.leaks, LEAK_LIMIT), true);
                d.level.playSound(null, Forts.flagPos(f), SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 1.5F, 0.6F);
                return true;
            }
            return false;
        });
        if (d.leaks >= LEAK_LIMIT) {
            end(server, d, false);
            return;
        }
        // 出す・次の波
        if (d.pending > 0 && d.level.isLoaded(Forts.gatePos(f))) spawn(d, f, defenders.size());
        if (d.mobs.isEmpty() && d.pending == 0) {
            if (d.wave >= WAVES) {
                end(server, d, true);
                return;
            }
            if (d.nextAt < 0) d.nextAt = now + BETWEEN;
            if (now >= d.nextAt) {
                d.wave++;
                d.pending = waveSize(d.wave, defenders.size());
                d.nextAt = -1;
                tell(server, clan, Component.translatable(d.wave == WAVES ? "mmmo.defense.last_wave" : "mmmo.defense.wave", d.wave, WAVES));
                d.level.playSound(null, Forts.gatePos(f), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 4F, 1F);
            }
        }
        // 帯: 波・旗まで来た数(進み具合 = 耐えた波 + この波の倒した割合)
        float inWave = d.wave == 0 ? 0F : 1F - (float) (d.mobs.size() + d.pending) / Math.max(1, waveSize(d.wave, defenders.size()));
        d.bar.setName(Component.translatable("mmmo.defense.bar", Component.translatable("site.mmmo." + d.fort), d.wave, WAVES, d.leaks, LEAK_LIMIT));
        d.bar.setProgress(Math.max(0F, Math.min(1F, (Math.max(0, d.wave - 1) + Math.max(0F, inWave)) / WAVES)));
        Set<UUID> show = new HashSet<>(clan.members());
        for (ServerPlayer p : List.copyOf(d.bar.getPlayers())) if (!show.contains(p.getUUID())) d.bar.removePlayer(p);
        for (UUID id : show) {
            ServerPlayer p = Parties.find(server, id);
            if (p != null && !d.bar.getPlayers().contains(p)) d.bar.addPlayer(p);
        }
    }

    private static List<ServerPlayer> defenders(MinecraftServer server, Defense d, WorldLayout.Fort f, Clans.Clan clan) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : clan.members()) {
            ServerPlayer p = Parties.find(server, id);
            if (p != null && p.isAlive() && p.level() == d.level && Sieges.inZone(f, p.getX(), p.getZ())) out.add(p);
        }
        return out;
    }

    /** 門の外に敵を出す(同時に MAX_ALIVE まで)。 */
    private static void spawn(Defense d, WorldLayout.Fort f, int defenders) {
        SpawnTable t = table(f);
        if (t == null) {
            d.pending = 0;
            return;
        }
        RandomSource rand = d.level.getRandom();
        List<Vec3> path = path(f);
        while (d.pending > 0 && d.mobs.size() < MAX_ALIVE) {
            d.pending--;
            SpawnTable.Entry e = pick(t, rand);
            if (e == null) continue;
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(e.mob());
            if (!(type.create(d.level) instanceof MmmoMob mob)) continue;
            int lx = rand.nextInt(SPAWN_SPREAD * 2 + 1) - SPAWN_SPREAD, lz = -FortLayout.HALF - SPAWN_OUT - rand.nextInt(4);
            int[] w = FortLayout.world(f, lx, lz);
            int y = WorldShape.standY(w[0], w[1]);
            if (y < 0) y = f.y() + 1;
            mob.moveTo(w[0] + 0.5, y, w[1] + 0.5, rand.nextFloat() * 360F, 0F);
            mob.finalizeSpawn(d.level, d.level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.EVENT, null);
            int lv = e.levelMin() + rand.nextInt(e.levelMax() - e.levelMin() + 1) + (d.wave - 1) / LEVEL_STEP + (d.wave == WAVES ? LAST_WAVE_LEVEL : 0);
            mob.setMobLevel(lv);
            mob.setPartySize(Math.max(1, defenders));
            mob.addTag(TAG);
            mob.addExtraGoal(MARCH_PRIORITY, new FortMarchGoal(mob, path));
            if (d.level.addFreshEntity(mob)) {
                d.mobs.add(mob.getUUID());
                d.units.raiders.add(mob.getUUID());
            }
        }
    }

    /** 終わり(勝ち = 全部の波を耐えた)。報酬を渡し、残った敵を消す。 */
    public static void end(MinecraftServer server, Defense d, boolean won) {
        if (ACTIVE.get(d.fort) != d) return;
        ACTIVE.remove(d.fort);
        LAST_END.put(d.fort, System.currentTimeMillis());
        d.bar.removeAllPlayers();
        for (UUID id : d.mobs) {
            Entity e = d.level.getEntity(id);
            if (e != null) e.discard();
        }
        d.mobs.clear();
        d.units.raiders.clear();
        SiegeUnits.onEnd(server, d.units);   // 傭兵を消し、生き残りを札で戻す
        WorldLayout.Fort f = Forts.byId(d.fort);
        Clans.Clan clan = Clans.get(server).byId(d.clan);
        int cleared = won ? WAVES : Math.max(0, d.wave - 1);
        Component fortName = Component.translatable("site.mmmo." + d.fort);
        tell(server, clan, Component.translatable(won ? "mmmo.defense.won" : "mmmo.defense.lost", fortName, cleared, WAVES));
        if (clan != null && f != null && cleared > 0) {
            List<ServerPlayer> got = defenders(server, d, f, clan);
            if (!got.isEmpty()) Clans.gain(got.get(0), clanExp(cleared, won));
            SpawnTable t = table(f);
            int lv = t == null ? 1 : t.entries().stream().mapToInt(SpawnTable.Entry::levelMax).max().orElse(1);
            long vel = Math.round(Baseline.mobVel(Baseline.data(), MobRole.MINION, lv) * (VEL_PER_WAVE * cleared + (won ? VEL_WIN : 0)));
            for (ServerPlayer p : got) {
                com.mmmo.economy.Money.add(p, vel);
                List<ItemStack> mats = t == null ? List.of() : materials(p, t, cleared);
                for (ItemStack s : mats) if (!p.getInventory().add(s) && !s.isEmpty()) p.drop(s, false);
                p.sendSystemMessage(Component.translatable("mmmo.defense.reward", vel, mats.stream().mapToInt(ItemStack::getCount).sum()));
            }
        }
        Sieges.syncAll(server);
    }

    /** 素材: 出現表の敵の落とし物の表を rolls 回(その人が倒した時と同じ引き方)。 */
    public static List<ItemStack> materials(ServerPlayer p, SpawnTable t, int rolls) {
        List<ItemStack> out = new ArrayList<>();
        ServerLevel level = p.serverLevel();
        RandomSource rand = level.getRandom();
        for (int i = 0; i < rolls; i++) {
            SpawnTable.Entry e = pick(t, rand);
            if (e == null) continue;
            if (!(BuiltInRegistries.ENTITY_TYPE.get(e.mob()).create(level) instanceof MmmoMob mob)) continue;
            mob.moveTo(p.getX(), p.getY(), p.getZ());
            LootParams params = new LootParams.Builder(level)
                    .withParameter(LootContextParams.THIS_ENTITY, mob)
                    .withParameter(LootContextParams.ORIGIN, p.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(p))
                    .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, p)
                    .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, p)
                    .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, p)
                    .withLuck(p.getLuck())
                    .create(LootContextParamSets.ENTITY);
            out.addAll(level.getServer().reloadableRegistries().getLootTable(mob.getLootTable()).getRandomItems(params));
            mob.discard();
        }
        return out;
    }

    private static void tell(MinecraftServer server, @Nullable Clans.Clan c, Component msg) {
        if (c == null) return;
        for (UUID id : c.members()) {
            ServerPlayer p = Parties.find(server, id);
            if (p != null) p.sendSystemMessage(msg);
        }
    }

    /** 保存から読まれた防衛戦の敵(終わった防衛戦の残り)は捨てる。 */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !event.getEntity().getTags().contains(TAG)) return;
        for (Defense d : ACTIVE.values()) if (d.mobs.contains(event.getEntity().getUUID())) return;
        if (event.loadedFromDisk()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        for (Defense d : ACTIVE.values()) d.bar.removeAllPlayers();
        ACTIVE.clear();
        LAST_END.clear();
    }

    /** テスト用: 今の防衛戦を外から終わらせずに消す。 */
    public static void clearForTest(String fort) {
        Defense d = ACTIVE.remove(fort);
        if (d != null) {
            d.bar.removeAllPlayers();
            for (UUID id : d.mobs) {
                Entity e = d.level.getEntity(id);
                if (e != null) e.discard();
            }
            d.units.raiders.clear();
            SiegeUnits.onEnd(d.level.getServer(), d.units);
        }
        LAST_END.remove(fort);
    }
}
