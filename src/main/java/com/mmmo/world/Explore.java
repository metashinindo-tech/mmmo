package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.loot.GearGen;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.Progression;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 探索(P4。依頼者の決定 2026-11-13)。
 * 発見地点: 近づくと記録して経験値(地域のレベルの幅へ丸めた本人のレベルの、次までの必要量 × DISCOVER_EXP)。地域の全部を見つけると、
 * その地域の上限レベルのレアの装備を 1 回だけ。
 * 洞窟: 大部屋と脇の部屋に雑魚(rpg/caves の表)、奥に精鋭 1(倒れてから ELITE_RESPAWN 後に戻る)。洞窟の宝は廃止(依頼者の指示 2026-11-15。奥の台は飾り)。
 * 数値は私の判断の初期値(報酬の量は基準表の式から出す)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Explore {

    public static final int FIND_INTERVAL = 20, MOB_INTERVAL = 20;
    /** 発見の経験値(次のレベルまでの必要量に対する割合)。 */
    public static final double DISCOVER_EXP = 0.02;
    /** 宝の中身の強化石の数。 */
    public static final int LOOT_STONES_MIN = 1, LOOT_STONES_MAX = 2;
    /** 精鋭が戻るまで(tick)、敵を出す所からプレイヤーまでの最小の距離、洞窟の中を見る範囲の上の余り。 */
    public static final int ELITE_RESPAWN = 3600;
    /** 洞窟の部屋を埋めてから、次に足すまでの tick(15 秒。依頼者の決定 2026-11-23)と、1 回に足す群れの数の上限(私の判断 2026-11-22)。 */
    public static final int ROOM_RESPAWN = 300, FILL_GROUPS = 4;
    private static final Map<String, Long> ROOM_FILLED = new HashMap<>();

    /** 洞窟の部屋に敵を足してよいか(filled = 最後に埋めた tick。まだなら null)。 */
    public static boolean roomMayFill(Long filled, long tick) {
        return filled == null || tick - filled >= ROOM_RESPAWN || tick < filled;
    }
    public static final double SAFE_DIST = 10;
    /** 洞窟の敵の印。 */
    public static final String TAG = "mmmo_cave";

    public static final RpgJsonLoader<CaveDef> LOADER = new RpgJsonLoader<>("caves", CaveDef.CODEC, Map.of());

    /** 洞窟ごとの精鋭(メモリだけ)と、倒れた時。 */
    private static final Map<String, UUID> ELITES = new HashMap<>();
    private static final Map<String, Long> ELITE_GONE = new HashMap<>();

    private Explore() {}

    public static ExploreLog log(ServerPlayer p) {
        return p.getData(ModAttachments.EXPLORE);
    }

    public static void sync(ServerPlayer p) {
        if (!(p instanceof FakePlayer)) PacketDistributor.sendToPlayer(p, new ExplorePayload(log(p).found()));
    }

    // ---- 発見

    /** 発見地点を記録する。新しく記録したら true。 */
    public static boolean discover(ServerPlayer p, String id) {
        Discoveries.Point pt = Discoveries.of(id);
        ExploreLog log = log(p);
        if (pt == null || log.has(id)) return false;
        log = log.withFound(id);
        p.setData(ModAttachments.EXPLORE, log);
        long exp = discoverExp(Baseline.data(), Progression.get(p).level(), Regions.of(pt.region()));
        if (exp > 0) Progression.addExp(p, exp);
        p.displayClientMessage(Component.translatable("mmmo.explore.found", Component.translatable(pt.nameKey()), exp,
                log.foundIn(pt.region()), Discoveries.count(pt.region())), false);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.6F);
        complete(p, pt.region());
        sync(p);
        return true;
    }

    /** 発見の経験値。 */
    public static long discoverExp(BaselineData d, int level, RegionDef region) {
        int lv = region == null ? level : Math.max(region.levelMin(), Math.min(region.levelMax(), level));
        return Math.round(Baseline.expBase(d, lv) * DISCOVER_EXP);   // 後半の重さを掛けない(2026-12-18)
    }

    /** 地域の全部を見つけたら、報酬を 1 回だけ。渡したら true。 */
    public static boolean complete(ServerPlayer p, String region) {
        ExploreLog log = log(p);
        int all = Discoveries.count(region);
        if (all == 0 || log.foundIn(region) < all || log.completed().contains(region)) return false;
        RegionDef def = Regions.of(region);
        p.setData(ModAttachments.EXPLORE, log.withCompleted(region));
        int level = def == null ? Progression.get(p).level() : def.levelMax();
        ItemStack gear = GearGen.create(Baseline.data(), GearGen.randomItem(Progression.get(p).classId(), p.getRandom()), level, GearRarity.RARE, p.getRandom());
        com.mmmo.house.Mail.give(p, gear);
        p.displayClientMessage(Component.translatable("mmmo.explore.complete", Component.translatable("region.mmmo." + region), gear.getHoverName()), false);
        return true;
    }

    /** 今居る場所から見つかる発見地点を記録する(本作の世界だけ)。 */
    public static boolean find(ServerPlayer p) {
        if (p.level().dimension() != ModDimensions.WORLD) return false;
        return findAt(p, p.getX(), p.getY(), p.getZ());
    }

    /** (x, y, z) から見つかる発見地点を記録する(テストは場所を指定する)。 */
    public static boolean findAt(ServerPlayer p, double x, double y, double z) {
        boolean any = false;
        for (Discoveries.Point pt : Discoveries.all()) {
            if (Math.abs(x - pt.x()) > Discoveries.FIND_RANGE || Math.abs(z - pt.z()) > Discoveries.FIND_RANGE) continue;
            if (Math.hypot(x - pt.x() - 0.5, z - pt.z() - 0.5) > Discoveries.FIND_RANGE) continue;
            if (Math.abs(y - WorldShape.height(pt.x(), pt.z())) > Discoveries.FIND_HEIGHT) continue;
            any |= discover(p, pt.id());
        }
        return any;
    }

    // ---- 宝の中身(洞窟の宝は廃止。依頼者の指示 2026-11-15。中身の作り方は他の宝で使う)

    /** 宝の中身: 装備 1(アンコモン以上)と強化石。 */
    public static List<ItemStack> loot(BaselineData d, int level, String classId, RandomSource rnd) {
        GearRarity r = GearGen.rollRarity(d, rnd);
        if (r == GearRarity.NORMAL) r = GearRarity.UNCOMMON;
        ItemStack gear = com.mmmo.loot.Gear.markUnidentified(GearGen.create(d, GearGen.randomItem(classId, rnd), level, r, rnd));  // 宝の装備は未鑑定
        int stones = LOOT_STONES_MIN + rnd.nextInt(LOOT_STONES_MAX - LOOT_STONES_MIN + 1);
        return List.of(gear, new ItemStack(com.mmmo.core.registry.ModItems.ENHANCE_STONE.get(), stones));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.level().dimension() != ModDimensions.WORLD) return;
        if (p.tickCount % FIND_INTERVAL == 0) find(p);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }

    // ---- 洞窟の敵

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % MOB_INTERVAL != 0) return;
        if (level.players().isEmpty()) return;
        for (EldaCaves.Cave c : EldaCaves.EVERY) {
            if (!playerInside(level, c)) continue;
            tickCave(level, c, level.getRandom());
        }
    }

    private static boolean playerInside(ServerLevel level, EldaCaves.Cave c) {
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && EldaCaves.inside(c, p.getX(), p.getY(), p.getZ())) return true;
        return false;
    }

    /** 洞窟の箱(敵を数える範囲)。 */
    public static AABB box(EldaCaves.Cave c) {
        int g = EldaCaves.ground(c);
        return new AABB(c.x0(), g - 40, c.z0(), c.x1() + 1, g + 2, c.z1() + 1);
    }

    /** 部屋の敵を足し、精鋭を戻す。出した数を返す。 */
    public static int tickCave(ServerLevel level, EldaCaves.Cave c, RandomSource rand) {
        CaveDef def = LOADER.get(Mmmo.id(c.id()));
        if (def == null) return 0;
        int made = 0;
        int party = Parties.sizeIn(level, box(c));
        long tick = level.getGameTime();
        // 洞窟の全体の上限(部屋を出て追ってきた敵も数える。前は部屋の中だけを数えていたので、追ってきた敵のぶん湧き続けた)
        int rooms = 0;
        for (EldaCaves.Node room : c.nodes()) if (room.kind() == EldaCaves.Kind.HALL || room.kind() == EldaCaves.Kind.SIDE) rooms++;
        int total = level.getEntitiesOfClass(MmmoMob.class, box(c), m -> m.isAlive() && m.getTags().contains(TAG)).size();
        for (int i = 0; i < c.nodes().size(); i++) {
            EldaCaves.Node room = c.nodes().get(i);
            if (room.kind() != EldaCaves.Kind.HALL && room.kind() != EldaCaves.Kind.SIDE) continue;
            if (com.mmmo.world.cave.CaveTricks.busy(c.id())) break;   // 仕掛けの間は、部屋の敵を足さない
            // 部屋を埋めた後は ROOM_RESPAWN の間は足さない(依頼者の指摘 2026-11-22「無限に湧く」: 前は倒すと 1 秒で足していた)
            String key = c.id() + "#" + i;
            Long filled = ROOM_FILLED.get(key);
            if (!roomMayFill(filled, tick)) continue;
            int fy = EldaCaves.floorY(c, room);
            AABB r = new AABB(room.x() - room.r(), fy - 1, room.z() - room.r(), room.x() + room.r(), fy + 12, room.z() + room.r());
            int have = level.getEntitiesOfClass(MmmoMob.class, r, m -> m.isAlive() && m.getTags().contains(TAG)).size();
            boolean added = false;
            for (int g = 0; g < FILL_GROUPS && have < def.cap() && total < def.cap() * rooms; g++) {
                int n = spawnGroup(level, c, room, def.table(), party, rand);
                if (n <= 0) break;
                have += n;
                total += n;
                made += n;
                added = true;
            }
            if (added || have >= def.cap()) ROOM_FILLED.put(key, tick);
        }
        // 精鋭
        long now = level.getGameTime();
        UUID id = ELITES.get(c.id());
        Entity e = id == null ? null : level.getEntity(id);
        if (e != null && e.isAlive()) return made;
        if (id != null) {
            ELITES.remove(c.id());
            ELITE_GONE.put(c.id(), now);
        }
        Long gone = ELITE_GONE.get(c.id());
        if (gone != null && now - gone < ELITE_RESPAWN) return made;
        int[] at = EldaCaves.eliteSpot(c);
        if (level.getNearestPlayer(at[0] + 0.5, at[1], at[2] + 0.5, SAFE_DIST + 6, false) != null) return made;
        MmmoMob elite = create(level, def.elite(), at[0], at[1], at[2], def.eliteLevel(), party, rand);
        if (elite != null) {
            ELITES.put(c.id(), elite.getUUID());
            ELITE_GONE.remove(c.id());
            made++;
        }
        return made;
    }

    private static int spawnGroup(ServerLevel level, EldaCaves.Cave c, EldaCaves.Node room, SpawnTable table, int party, RandomSource rand) {
        SpawnTable.Entry e = pick(table, rand);
        if (e == null) return 0;
        int n = e.groupMin() + rand.nextInt(e.groupMax() - e.groupMin() + 1), made = 0;
        for (int i = 0; i < n; i++) {
            int[] at = null;
            for (int t = 0; t < 8 && at == null; t++) {
                int[] q = EldaCaves.spawnSpot(c, room, rand.nextDouble() * Math.PI * 2, 0.3 + rand.nextDouble() * 0.7);
                BlockPos p = new BlockPos(q[0], q[1], q[2]);
                if (!level.hasChunkAt(p) || !level.getBlockState(p).isAir() || !level.getBlockState(p.above()).isAir() || !level.getBlockState(p.below()).isSolid()) continue;
                if (level.getNearestPlayer(q[0] + 0.5, q[1], q[2] + 0.5, SAFE_DIST, false) != null) continue;
                at = q;
            }
            if (at == null) continue;
            int lv = e.levelMin() + rand.nextInt(e.levelMax() - e.levelMin() + 1);
            if (create(level, e.mob(), at[0], at[1], at[2], lv, party, rand) != null) made++;
        }
        return made;
    }

    /** 仕掛けが呼ぶ敵: その洞窟の表から n 体を near の周り(min〜max)に出し、who を狙わせる。 */
    public static List<MmmoMob> call(ServerLevel level, CaveDef def, net.minecraft.world.phys.Vec3 near, int n, double min, double max, @javax.annotation.Nullable net.minecraft.world.entity.LivingEntity who) {
        RandomSource rand = level.getRandom();
        List<MmmoMob> out = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) {
            SpawnTable.Entry e = pick(def.table(), rand);
            if (e == null) break;
            for (int t = 0; t < 16; t++) {
                double a = rand.nextDouble() * Math.PI * 2, d = min + rand.nextDouble() * (max - min);
                BlockPos at = com.mmmo.world.cave.CaveTricks.stand(level, near.x + Math.cos(a) * d, near.z + Math.sin(a) * d, (int) Math.floor(near.y), 1);
                if (at == null) continue;
                MmmoMob m = create(level, e.mob(), at.getX(), at.getY(), at.getZ(), e.levelMin() + rand.nextInt(e.levelMax() - e.levelMin() + 1), 1, rand);
                if (m != null) {
                    if (who != null) m.setTarget(who);
                    out.add(m);
                }
                break;
            }
        }
        return out;
    }

    private static MmmoMob create(ServerLevel level, net.minecraft.resources.ResourceLocation type, int x, int y, int z, int lv, int party, RandomSource rand) {
        EntityType<?> t = BuiltInRegistries.ENTITY_TYPE.get(type);
        if (!level.hasChunkAt(new BlockPos(x, y, z)) || !(t.create(level) instanceof MmmoMob mob)) return null;
        mob.moveTo(x + 0.5, y, z + 0.5, rand.nextFloat() * 360F, 0F);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(new BlockPos(x, y, z)), MobSpawnType.EVENT, null);
        mob.setMobLevel(lv);
        mob.setPartySize(party);
        mob.addTag(TAG);
        return level.addFreshEntity(mob) ? mob : null;
    }

    private static SpawnTable.Entry pick(SpawnTable t, RandomSource rand) {
        int sum = 0;
        for (SpawnTable.Entry e : t.entries()) sum += e.weight();
        if (sum <= 0) return null;
        int r = rand.nextInt(sum);
        for (SpawnTable.Entry e : t.entries()) if ((r -= e.weight()) < 0) return e;
        return null;
    }

    /** テスト用: 精鋭の記録を消す。 */
    public static void resetElites() {
        ELITES.clear();
        ELITE_GONE.clear();
    }

    /** 人数の数え方は狩場と同じ(Parties)。 */
    private static final class Parties {
        static int sizeIn(ServerLevel level, AABB box) {
            return com.mmmo.party.Parties.sizeAround(level, box.getCenter().x, box.getCenter().z, Math.max(box.getXsize(), box.getZsize()) / 2);
        }
    }
}
