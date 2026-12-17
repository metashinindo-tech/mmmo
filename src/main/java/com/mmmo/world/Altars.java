package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.party.Parties;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * ボス祭壇の主の出現(P4)。依頼者の決定 2026-11-28: 捧げ物を廃止し、主はその祭壇に昼か夜の決まった間だけ現れる(祭壇の形はそのまま)。
 * <ul>
 *   <li>その祭壇の時間(昼か夜。NIGHT)に、祭壇の広場の近く(APPEAR_RANGE)に人が来ると、主が咆哮して 1 体だけ現れる</li>
 *   <li>倒したら、その昼(夜)の間はもう出ない。次の昼(夜)にまた出る</li>
 *   <li>時間が変わっても、近く(LEAVE_RANGE)に人が居る間は消えない。誰も居なければ去る</li>
 *   <li>時間の中でも、近くに誰も居ないまま LEAVE_TICKS たつと去る(倒していないので、また人が来れば現れる)</li>
 * </ul>
 * 状態はメモリだけ(サーバーを止めると忘れる。保存から読まれた主はそのまま残る)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Altars {

    public enum Result { OK, FAR, BUSY, FAILED }

    /** 呼べる高さの差(テストの呼び出し)。現れる距離(祭壇の真ん中から、横)と高さの差。主が去るまでの、誰も近くに居ない時間と距離。見回りの間隔。 */
    public static final double USE_HEIGHT = 4, APPEAR_RANGE = EldaAltars.FLOOR_R + 6, APPEAR_HEIGHT = 24, LEAVE_RANGE = 48;
    public static final int LEAVE_TICKS = 2400, CHECK_INTERVAL = 20;

    /**
     * 祭壇ごとの時間(true = 夜、false = 昼。私の判断 2026-11-28: 主の姿と言い伝えから)。
     * 昼 9: 石英の林・陽だまりの池・古株・干上がった井戸・獅子の門・鏡の水盤・沈み鐘・氷河の丘・硬貨の社。
     * 夜 9: 風の丘・狼の巣・決闘の場・徴税の中庭・葬列・鯨の骨・雪の岩山・焼けた記録庫・灰に沈む玉座(2026-11-29)。
     */
    public static final Map<String, Boolean> NIGHT = Map.ofEntries(
            Map.entry("wind_hill_altar", true), Map.entry("quartz_grove_altar", false), Map.entry("sun_pond_altar", false),
            Map.entry("wolf_den_altar", true), Map.entry("stump_altar", false), Map.entry("duel_altar", true),
            Map.entry("dry_well_altar", false), Map.entry("lion_gate_altar", false), Map.entry("mirror_basin_altar", false), Map.entry("tax_court_altar", true),
            Map.entry("procession_altar", true), Map.entry("sunken_bell_altar", false), Map.entry("whale_bones_altar", true),
            Map.entry("snow_crag_altar", true), Map.entry("glacier_altar", false), Map.entry("coin_altar", false),
            Map.entry("archive_altar", true), Map.entry("throne_pit_altar", true));

    private record Alive(UUID id, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, long lastSeen) {}

    private static final Map<String, Alive> ALIVE = new HashMap<>();
    /** 祭壇 → 主を倒した時間の番号(period)。 */
    private static final Map<String, Long> DEFEATED = new HashMap<>();

    private Altars() {}

    /** 全部の祭壇(リーフェ + エルダ・カルム・ノクト・グラシエ・灰都)。 */
    public static List<EldaAltars.Altar> all() {
        List<EldaAltars.Altar> out = new java.util.ArrayList<>(LeafeAltars.ALL);
        out.addAll(EldaAltars.EVERY);
        return out;
    }

    /** その祭壇の主が夜に出るか。 */
    public static boolean night(EldaAltars.Altar a) {
        return NIGHT.getOrDefault(a.id(), false);
    }

    /** 昼と夜の番号(1 日ごとに昼が 2n、夜が 2n + 1)。 */
    public static long period(long dayTime, boolean night) {
        return Math.floorDiv(dayTime, 24000L) * 2 + (night ? 1 : 0);
    }

    /** 主が現れてよいか(純関数): 祭壇の時間・その時間にまだ倒していない・今居ない。 */
    public static boolean canAppear(boolean wantNight, boolean night, long period, @org.jetbrains.annotations.Nullable Long defeated, boolean present) {
        return wantNight == night && (defeated == null || defeated != period) && !present;
    }

    /** 祭壇の場所(エルダかリーフェ)。 */
    private static int[] altarPos(EldaAltars.Altar a) {
        return LeafeAltars.has(a) ? LeafeAltars.altar(a) : EldaAltars.altar(a);
    }

    /** (x, y, z) が祭壇のすぐ近くか(テストの呼び出し)。 */
    public static EldaAltars.Altar near(EldaAltars.Altar want, double x, double y, double z) {
        int[] c = altarPos(want);
        double dx = x - (c[0] + 0.5), dz = z - (c[2] + 0.5);
        if (dx * dx + dz * dz > EldaAltars.USE_RANGE * EldaAltars.USE_RANGE) return null;
        return Math.abs(y - c[1]) <= USE_HEIGHT ? want : null;
    }

    /** (x, y, z) が、主が現れる広場の近くか。 */
    public static boolean inArea(EldaAltars.Altar a, double x, double y, double z) {
        int[] c = altarPos(a);
        return Math.hypot(x - (a.x() + 0.5), z - (a.z() + 0.5)) <= APPEAR_RANGE && Math.abs(y - c[1]) <= APPEAR_HEIGHT;
    }

    /** その祭壇の主が今居るか。 */
    public static AltarBoss bossOf(ServerLevel level, EldaAltars.Altar a) {
        Alive s = ALIVE.get(a.id());
        if (s != null && level.getEntity(s.id()) instanceof AltarBoss b && b.isAlive()) return b;
        // 覚えていない主(区画が読み直された・サーバーを起動し直した)も、祭壇の周りに居れば数える
        int[] c = altarPos(a);
        double r = EldaAltars.FLOOR_R + LEAVE_RANGE;
        for (AltarBoss b : level.getEntitiesOfClass(AltarBoss.class, new net.minecraft.world.phys.AABB(c[0] - r, c[1] - 32, c[2] - r, c[0] + r, c[1] + 32, c[2] + r),
                b -> b.isAlive() && a.id().equals(b.altar()))) {
            ALIVE.put(a.id(), new Alive(b.getUUID(), level.dimension(), level.getGameTime()));
            return b;
        }
        return null;
    }

    /** 祭壇の近くに居れば主を呼ぶ(テスト用。時間を見ない)。 */
    public static Result summon(ServerLevel level, ServerPlayer p, EldaAltars.Altar a) {
        if (near(a, p.getX(), p.getY(), p.getZ()) == null) return Result.FAR;
        return call(level, p, a);
    }

    /** 主を呼ぶ(祭壇からの距離・時間を見ない)。 */
    public static Result call(ServerLevel level, ServerPlayer p, EldaAltars.Altar a) {
        if (bossOf(level, a) != null) return Result.BUSY;
        int[] at = LeafeAltars.has(a) ? LeafeAltars.bossSpot(a) : EldaAltars.bossSpot(a);
        EntityType<?> t = BuiltInRegistries.ENTITY_TYPE.get(Mmmo.id(a.boss()));
        if (!level.hasChunkAt(new BlockPos(at[0], at[1], at[2])) || !(t.create(level) instanceof AltarBoss boss)) return Result.FAILED;
        int[] c = altarPos(a);
        float yaw = (float) Math.toDegrees(Math.atan2(-(c[0] - at[0]), c[2] - at[2]));
        boss.moveTo(at[0] + 0.5, at[1], at[2] + 0.5, yaw, 0F);
        boss.finalizeSpawn(level, level.getCurrentDifficultyAt(boss.blockPosition()), MobSpawnType.EVENT, null);
        boss.setPartySize(Parties.sizeOf(java.util.List.of(p)));
        boss.setAltar(a.id());
        boss.setTarget(p);
        if (!level.addFreshEntity(boss)) return Result.FAILED;
        boss.onDungeonSpawn();
        ALIVE.put(a.id(), new Alive(boss.getUUID(), level.dimension(), level.getGameTime()));
        Component name = Component.translatable("entity.mmmo." + a.boss());
        for (ServerPlayer m : Parties.near(p, LEAVE_RANGE)) m.displayClientMessage(Component.translatable("mmmo.altar.awake", name), true);
        return Result.OK;
    }

    /** 主が倒れた時(AltarBoss.die)。その時間の間はもう出ない。 */
    public static void onDefeated(ServerLevel level, String altar) {
        DEFEATED.put(altar, period(level.getDayTime(), level.isNight()));
        ALIVE.remove(altar);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % CHECK_INTERVAL != 0) return;
        tick(level, level.isNight(), period(level.getDayTime(), level.isNight()), level.getGameTime(), level.players());
    }

    /**
     * 見回り(試験からも呼ぶ。時間を渡す): 時間の合う祭壇の近くに人が居れば主を出し、時間の外れた主は近くに誰も居なければ去らせる。
     * 倒れた・消えた主を忘れ、誰も来ない主は LEAVE_TICKS で去らせる。
     */
    public static void tick(ServerLevel level, boolean night, long period, long now, List<? extends ServerPlayer> players) {
        ALIVE.entrySet().removeIf(en -> {
            if (en.getValue().dim() != level.dimension()) return false;
            Entity e = level.getEntity(en.getValue().id());
            if (e == null || !e.isAlive()) return true;
            boolean someone = false;
            for (ServerPlayer p : players) if (!p.isSpectator() && p.distanceTo(e) <= LEAVE_RANGE) someone = true;
            EldaAltars.Altar a = byId(en.getKey());
            boolean inTime = a == null || night(a) == night;
            if (someone) {
                en.setValue(new Alive(en.getValue().id(), en.getValue().dim(), now));
                return false;
            }
            if (inTime && now - en.getValue().lastSeen() < LEAVE_TICKS) return false;
            e.discard();
            return true;
        });
        for (EldaAltars.Altar a : all()) {
            if (a == EldaAltars.THRONE_PIT) continue;   // 灰に沈む王はレイド(鐘から灰の場へ。Raids.ASH_THRONE。2026-12-08)
            if (night(a) != night || ALIVE.containsKey(a.id())) continue;
            Long done = DEFEATED.get(a.id());
            if (done != null && done == period) continue;
            ServerPlayer near = null;
            for (ServerPlayer p : players)
                if (p.isAlive() && !p.isSpectator() && inArea(a, p.getX(), p.getY(), p.getZ()) && (a != EldaAltars.THRONE_PIT || ThroneSeal.unsealed(p))) near = p;   // 玉座は封印の解けた人だけ(ThroneSeal)
            if (near == null || !canAppear(night(a), night, period, done, bossOf(level, a) != null)) continue;
            call(level, near, a);
        }
    }

    private static EldaAltars.Altar byId(String id) {
        EldaAltars.Altar a = EldaAltars.byId(id);
        return a != null ? a : LeafeAltars.byId(id);
    }

    /** テスト用: 記録を消す。 */
    public static void reset() {
        ALIVE.clear();
        DEFEATED.clear();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ALIVE.clear();
        DEFEATED.clear();
    }
}
