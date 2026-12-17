package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.CraterDragon;
import com.mmmo.party.Parties;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 灰都の火山の主「火口の竜」の出現(2026-11-20)。火口の岩の足場(WorldShape の ARENA_R・ARENA_Y)の真ん中に、座った姿で居る。
 * 火口の近くに人が居て、足場に竜が居なければ出す(倒した後は RESPAWN tick の間は出ない)。竜は人が近づくと目覚め、人が居なくなると消える(mob/kinds/CraterDragon)。
 * 倒した時刻はメモリだけ(サーバーを止めると忘れる)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class CraterLair {

    /** 見回りの間(tick)、人が居ると数える距離(火口の真ん中から。ブロック)、倒してからまた出るまで(tick)。 */
    public static final int CHECK_TICKS = 100, RESPAWN = 24000;
    public static final double NEAR = 100;
    /** 竜が足場の真ん中から離れられる距離(足場の縁の手前。外は溶岩の堀)。 */
    public static final double LEASH = WorldShape.ARENA_R - 10;

    private static long defeatedAt = Long.MIN_VALUE;

    private CraterLair() {}

    /** 竜の居る所(足場の真ん中の、立てる高さ)。 */
    public static BlockPos home() {
        return new BlockPos(WorldShape.VOLCANO_X, WorldShape.ARENA_Y + 1, WorldShape.VOLCANO_Z);
    }

    /** 竜を出してよいか(純関数): 近くに人が居る・足場に竜が居ない・倒してから RESPAWN tick 経った。 */
    public static boolean canAppear(boolean playerNear, boolean present, long now, long defeatedAt) {
        return playerNear && !present && (defeatedAt == Long.MIN_VALUE || now - defeatedAt >= RESPAWN);
    }

    private static List<ServerPlayer> near(ServerLevel level) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players())
            if (p.isAlive() && !p.isSpectator() && Math.hypot(p.getX() - WorldShape.VOLCANO_X, p.getZ() - WorldShape.VOLCANO_Z) <= NEAR) out.add(p);
        return out;
    }

    /** 足場の辺りに居る竜。 */
    public static List<CraterDragon> present(ServerLevel level) {
        BlockPos h = home();
        return level.getEntitiesOfClass(CraterDragon.class, new AABB(h).inflate(NEAR + 40, 80, NEAR + 40), d -> d.isAlive() && !d.summoned());
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % CHECK_TICKS != 0) return;
        List<ServerPlayer> ps = near(level);
        if (ps.isEmpty() || !level.hasChunkAt(home())) return;
        if (!canAppear(true, !present(level).isEmpty(), level.getGameTime(), defeatedAt)) return;
        CraterDragon d = spawn(level);
        if (d != null) d.setPartySize(Parties.sizeOf(ps));
    }

    /** 足場の真ん中に、座った姿の竜を出す(南の橋の方を向く)。 */
    @Nullable
    public static CraterDragon spawn(ServerLevel level) {
        CraterDragon d = ModEntityTypes.CRATER_DRAGON.get().create(level);
        if (d == null) return null;
        BlockPos h = home();
        d.moveTo(h.getX() + 0.5, h.getY(), h.getZ() + 0.5, 0F, 0F);
        d.finalizeSpawn(level, level.getCurrentDifficultyAt(h), MobSpawnType.EVENT, null);
        d.setDormant(true);
        d.setHome(new net.minecraft.world.phys.Vec3(h.getX() + 0.5, h.getY(), h.getZ() + 0.5), LEASH);
        if (!level.addFreshEntity(d)) return null;
        sentries(level);
        return d;
    }

    /** 竜の番(依頼者の決定 2026-11-30: 頁骨の書記と硬貨骨の猟犬は、王の戦い・ダンジョン・竜の所だけ): 足場の南(橋の側)に猟犬 2・書記 1。湧き直さない(居る数が足りない分だけ足す)。 */
    public static final String SENTRY_TAG = "mmmo_crater_sentry";
    public static final int SENTRY_LEVEL = 56;
    public static final double SENTRY_R = WorldShape.ARENA_R - 12;

    public static int sentries(ServerLevel level) {
        BlockPos h = home();
        List<com.mmmo.mob.MmmoMob> have = level.getEntitiesOfClass(com.mmmo.mob.MmmoMob.class, new AABB(h).inflate(WorldShape.ARENA_R + 8, 30, WorldShape.ARENA_R + 8),
                e -> e.isAlive() && e.getTags().contains(SENTRY_TAG));
        List<net.minecraft.world.entity.EntityType<? extends com.mmmo.mob.MmmoMob>> kinds = List.of(ModEntityTypes.COIN_BONE_HOUND.get(), ModEntityTypes.COIN_BONE_HOUND.get(),
                ModEntityTypes.PAGE_SCRIBE.get());
        int made = 0;
        for (int i = have.size(); i < kinds.size(); i++) {
            com.mmmo.mob.MmmoMob m = kinds.get(i).create(level);
            if (m == null) continue;
            double a = Math.PI / 2 + (i - 1) * 0.35;   // 南(+z)の側に並べる
            m.moveTo(h.getX() + 0.5 + Math.cos(a) * SENTRY_R, h.getY(), h.getZ() + 0.5 + Math.sin(a) * SENTRY_R, 180F, 0F);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.EVENT, null);
            m.setMobLevel(SENTRY_LEVEL);
            m.addTag(SENTRY_TAG);
            m.setPersistenceRequired();
            if (level.addFreshEntity(m)) made++;
        }
        return made;
    }

    /** 倒された時(CraterDragon.die から)。 */
    public static void onDefeated(ServerLevel level) {
        defeatedAt = level.getGameTime();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        defeatedAt = Long.MIN_VALUE;
    }

    /** テスト用: 覚えている事を消す。 */
    public static void reset() {
        defeatedAt = Long.MIN_VALUE;
    }
}
