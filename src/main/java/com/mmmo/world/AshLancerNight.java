package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.AshLancer;
import com.mmmo.party.Parties;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 灰都アシュヴェルの夜の主「灰の槍騎士」の出現(依頼者の決定 2026-11-25: 灰都の夜の主。星降りの槍騎士 world/StarRamNight と同じ作り)。
 * 夜の間に本島の西の焼け野(ZONE_X・ZONE_Z の周り ZONE_R。地形を調べて決めた: 都の台地・焼けた記録庫・火山から離れた、高さ 69〜71 の平らな所)に人が居ると、
 * その人から少し離れた所に現れる(1 体だけ)。倒した夜は二度と出ない。夜が明けると、戦っていない槍騎士は消える。状態はメモリだけ(サーバーを止めると忘れる)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class AshLancerNight {

    /** 本島の西の焼け野(中心と半径)。 */
    public static final int ZONE_X = -220, ZONE_Z = -1650, ZONE_R = 55;
    /** 見回りの間(tick)、現れる所の人からの距離(ブロック)。 */
    public static final int CHECK_TICKS = 100;
    public static final double SPAWN_MIN = 22, SPAWN_MAX = 30;

    @Nullable
    private static UUID alive;
    private static long defeatedDay = -1;

    private AshLancerNight() {}

    /** その場所が焼け野の中か。 */
    public static boolean inZone(double x, double z) {
        return Math.hypot(x - ZONE_X, z - ZONE_Z) <= ZONE_R;
    }

    /** 槍騎士が現れてよいか(純関数): 夜・その夜はまだ倒していない・今居ない。 */
    public static boolean canAppear(boolean night, long day, long defeatedDay, boolean present) {
        return night && day != defeatedDay && !present;
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % CHECK_TICKS != 0) return;
        long day = level.getDayTime() / 24000L;
        boolean night = level.isNight();
        AshLancer cur = current(level);
        if (cur != null && !night && cur.getTarget() == null) {
            // 夜明け: 戦っていない槍騎士は消える
            com.mmmo.mob.ai.Moves.fx(cur, com.mmmo.mob.fx.MobFx.Kind.BURST, cur.position().add(0, 2.5, 0), 6.0, AshLancer.COLOR);
            cur.discard();
            alive = null;
            return;
        }
        // 読み込みの外へ出ただけの槍騎士は覚えたまま(alive が残る)。その間は次を出さない
        if (!canAppear(night, day, defeatedDay, cur != null || alive != null)) return;
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator() || !inZone(p.getX(), p.getZ())) continue;
            AshLancer m = spawn(level, p);
            if (m != null) {
                alive = m.getUUID();
                Component name = Component.translatable("entity.mmmo." + AshLancer.ID);
                for (ServerPlayer q : Parties.near(p, 64)) q.displayClientMessage(Component.translatable("mmmo.ash_lancer.awake", name), true);
            }
            return;
        }
    }

    /** 今の槍騎士(倒されていたら、その夜は倒したと覚える)。 */
    @Nullable
    private static AshLancer current(ServerLevel level) {
        if (alive == null) return null;
        Entity e = level.getEntity(alive);
        if (e instanceof AshLancer m && m.isAlive()) return m;
        if (e instanceof AshLancer m && m.isDeadOrDying()) defeatedDay = level.getDayTime() / 24000L;
        else if (e == null) {
            // 読み込みの外へ出た(遠くへ離れた)だけ: 覚えたまま(忘れると 2 体目が出る)。消えた時は onLeave が忘れる
            return null;
        }
        alive = null;
        return null;
    }

    /** 覚えている槍騎士が世界から去る時に忘れるか(純関数): 消えた(倒された・消された)なら忘れ、読み込みの外へ出ただけなら覚えたまま。 */
    public static boolean forgetOnLeave(@Nullable Entity.RemovalReason reason) {
        return reason != null && reason.shouldDestroy();
    }

    @SubscribeEvent
    public static void onLeave(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if (alive == null || event.getLevel().isClientSide() || !(event.getEntity() instanceof AshLancer m) || !m.getUUID().equals(alive)) return;
        if (forgetOnLeave(m.getRemovalReason())) alive = null;
    }

    /**
     * 保存から読み込まれた槍騎士(サーバーを止めた後など、覚えが無い時): 焼け野の中なら今の槍騎士として覚える。
     * 別の槍騎士を覚えている時は、後から読み込まれた方を消す(2 体にしない)。
     */
    @SubscribeEvent
    public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || event.getLevel().isClientSide() || !ModDimensions.isWorld(event.getLevel()) || !(event.getEntity() instanceof AshLancer m) || m.summoned()) return;
        if (!inZone(m.getX(), m.getZ()) || m.getUUID().equals(alive)) return;
        if (alive == null) alive = m.getUUID();
        else event.setCanceled(true);
    }

    /** 倒された時(AshLancer.die から)。その夜はもう出ない。 */
    public static void onDefeated(ServerLevel level) {
        defeatedDay = level.getDayTime() / 24000L;
        alive = null;
    }

    /** p から少し離れた、立てる所に槍騎士を出す。 */
    @Nullable
    public static AshLancer spawn(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < 12; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2, d = SPAWN_MIN + level.getRandom().nextDouble() * (SPAWN_MAX - SPAWN_MIN);
            int x = (int) Math.floor(p.getX() + Math.cos(a) * d), z = (int) Math.floor(p.getZ() + Math.sin(a) * d);
            if (!inZone(x, z)) continue;
            int y = WorldShape.standY(x, z);
            if (!WorldShape.open(x, y, z) || !level.hasChunkAt(new net.minecraft.core.BlockPos(x, y, z))) continue;
            AshLancer m = ModEntityTypes.ASH_LANCER.get().create(level);
            if (m == null) return null;
            float yaw = (float) Math.toDegrees(Math.atan2(-(p.getX() - x), p.getZ() - z));
            m.moveTo(x + 0.5, y, z + 0.5, yaw, 0F);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.EVENT, null);
            m.setPartySize(Parties.sizeOf(List.of(p)));
            m.setTarget(p);
            if (!level.addFreshEntity(m)) return null;
            m.onDungeonSpawn();
            return m;
        }
        return null;
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        alive = null;
        defeatedDay = -1;
    }

    /** テスト用: 覚えている事を消す。 */
    public static void reset() {
        alive = null;
        defeatedDay = -1;
    }
}
