package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.mob.MmmoMob;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 敵の出現(指示書「自然スポーンを止め、地域ごとの出現表で管理。範囲検索は 10 tick 以上の間隔」)。
 * INTERVAL tick ごとに、プレイヤーが近い狩場だけ数を数え、上限より少なければ群れを1つ出す。出す場所は狩場の中の立てる所で、
 * プレイヤーから MIN_PLAYER_DIST 以上離れた所。バニラの自然・区画生成の出現は、本作の世界では止める。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Spawner {

    public static final int INTERVAL = 20;
    /** 狩場の上限に掛ける倍率(依頼者の指示 2026-11-17「モンスターの湧き量を上げて」。私の判断の初期値)。 */
    public static final double CAP_SCALE = 1.5;

    /** 狩場の敵の上限(表の cap × CAP_SCALE)。 */
    public static int cap(SpawnTable table) {
        return cap(table, 1);
    }

    /** 近くに players 人いる時の狩場の上限(1 人増すごとに PER_PLAYER ずつ増やす)。 */
    public static int cap(SpawnTable table, int players) {
        return (int) Math.round(table.cap() * CAP_SCALE * (1 + PER_PLAYER * Math.max(0, players - 1)));
    }

    /** 2 人目からの 1 人ごとに上限へ足す割合(依頼者の決定 2026-11-26「1 人増すごとに +50%」)。 */
    public static final double PER_PLAYER = 0.5;
    /** 狩場の縁からこの距離までにプレイヤーが居れば湧かせる。 */
    public static final int ACTIVE_RANGE = 48;
    public static final double MIN_PLAYER_DIST = 20;
    /** 出す場所を探す回数。 */
    private static final int TRIES = 12;

    public static final RpgJsonLoader<SpawnTable> LOADER = new RpgJsonLoader<>("spawns", SpawnTable.CODEC, Map.of());

    private Spawner() {}

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % INTERVAL != 0) return;
        if (level.players().isEmpty()) return;
        for (WorldLayout.Zone zone : WorldLayout.ZONES) {
            int near = playersNear(level, zone);
            if (near == 0) continue;
            SpawnTable table = LOADER.get(Mmmo.id(zone.id()));
            if (table != null && count(level, zone) < cap(table, near)) spawnGroup(level, zone, table, level.getRandom());
        }
    }

    /** 狩場の縁から ACTIVE_RANGE までに居るプレイヤーの数(観戦は数えない)。 */
    public static int playersNear(ServerLevel level, WorldLayout.Zone zone) {
        double r = zone.radius() + ACTIVE_RANGE;
        int n = 0;
        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - zone.x(), dz = p.getZ() - zone.z();
            if (!p.isSpectator() && dx * dx + dz * dz <= r * r) n++;
        }
        return n;
    }

    public static AABB box(WorldLayout.Zone zone) {
        return new AABB(zone.x() - zone.radius(), WorldShape.MIN_Y, zone.z() - zone.radius(),
                zone.x() + zone.radius(), WorldShape.MIN_Y + WorldShape.HEIGHT, zone.z() + zone.radius());
    }

    /** 狩場の中の敵の数。 */
    public static int count(ServerLevel level, WorldLayout.Zone zone) {
        return level.getEntitiesOfClass(MmmoMob.class, box(zone), m -> m.isAlive() && zone.contains(m.getX(), m.getZ())).size();
    }

    /** 群れを1つ出す。出した数を返す。 */
    public static int spawnGroup(ServerLevel level, WorldLayout.Zone zone, SpawnTable table, RandomSource rand) {
        SpawnTable.Entry e = pick(table, rand);
        if (e == null) return 0;
        BlockPos at = findSpot(level, zone, rand);
        if (at == null) return 0;
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(e.mob());
        int n = e.groupMin() + rand.nextInt(e.groupMax() - e.groupMin() + 1), made = 0;
        // 金の鶏: 群れ 1 つを、まれに金の鶏 1 羽へ差し替える(全地域。狩場に ZONE_MAX 羽まで。レベルはこの群れの値)
        if (rand.nextFloat() < com.mmmo.mob.kinds.GoldenChicken.SPAWN_CHANCE && goldenIn(level, zone) < com.mmmo.mob.kinds.GoldenChicken.ZONE_MAX) {
            type = com.mmmo.core.registry.ModEntityTypes.GOLDEN_CHICKEN.get();
            n = 1;
        }
        // 人数の補正: 出した時は 1 人分。最初に当てた人の組の人数で付け直す(依頼者の決定 2026-11-26。前は狩場の近くの一番大きい組)
        for (int i = 0; i < n; i++) {
            BlockPos p = near(level, at, rand);
            if (p == null || !(type.create(level) instanceof MmmoMob mob)) continue;
            mob.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, rand.nextFloat() * 360F, 0F);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(p), MobSpawnType.EVENT, null);
            // 異変が育った狩場(侵食)は、普通の敵も強くなる
            mob.setMobLevel(e.levelMin() + rand.nextInt(e.levelMax() - e.levelMin() + 1) + com.mmmo.world.event.WorldEvents.zoneLevel(level.getServer(), zone.x(), zone.z()));
            mob.setPartySize(1);
            mob.partyOnFirstHit();
            if (level.addFreshEntity(mob)) made++;
        }
        return made;
    }

    /** 狩場の中の金の鶏の数。 */
    static int goldenIn(ServerLevel level, WorldLayout.Zone zone) {
        return level.getEntitiesOfClass(com.mmmo.mob.kinds.GoldenChicken.class, box(zone), m -> m.isAlive() && zone.contains(m.getX(), m.getZ())).size();
    }

    private static SpawnTable.Entry pick(SpawnTable t, RandomSource rand) {
        int sum = 0;
        for (SpawnTable.Entry e : t.entries()) sum += e.weight();
        if (sum <= 0) return null;
        int r = rand.nextInt(sum);
        for (SpawnTable.Entry e : t.entries()) if ((r -= e.weight()) < 0) return e;
        return null;
    }

    /** 狩場の中の立てる所(プレイヤーから離れ、読み込み済みの区画)。 */
    static BlockPos findSpot(ServerLevel level, WorldLayout.Zone zone, RandomSource rand) {
        for (int i = 0; i < TRIES; i++) {
            double a = rand.nextDouble() * Math.PI * 2, d = Math.sqrt(rand.nextDouble()) * zone.radius();
            int x = (int) Math.floor(zone.x() + Math.cos(a) * d), z = (int) Math.floor(zone.z() + Math.sin(a) * d);
            if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
            int y = WorldShape.standY(x, z);
            if (y < 0) continue;
            BlockPos p = new BlockPos(x, y, z);
            if (level.getNearestPlayer(x + 0.5, y, z + 0.5, MIN_PLAYER_DIST, false) != null) continue;
            return p;
        }
        return null;
    }

    private static BlockPos near(ServerLevel level, BlockPos c, RandomSource rand) {
        for (int i = 0; i < 6; i++) {
            int x = c.getX() + rand.nextInt(5) - 2, z = c.getZ() + rand.nextInt(5) - 2;
            int y = WorldShape.standY(x, z);
            if (y >= 0 && level.hasChunkAt(new BlockPos(x, y, z))) return new BlockPos(x, y, z);
        }
        return null;
    }

    /** バニラの出現(自然・区画生成・巡回など)は、本作の世界では止める。出現表・卵・召喚・命令だけ通す。 */
    @SubscribeEvent
    public static void onFinalize(FinalizeSpawnEvent event) {
        if (!(event.getLevel().getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level)) return;
        MobSpawnType t = event.getSpawnType();
        if (t == MobSpawnType.NATURAL || t == MobSpawnType.CHUNK_GENERATION || t == MobSpawnType.PATROL || t == MobSpawnType.REINFORCEMENT || t == MobSpawnType.STRUCTURE)
            event.setSpawnCancelled(true);
    }

    /** テスト用: 狩場の名前の一覧。 */
    public static List<String> zoneIds() {
        List<String> out = new ArrayList<>();
        for (WorldLayout.Zone z : WorldLayout.ZONES) out.add(z.id());
        return out;
    }
}
