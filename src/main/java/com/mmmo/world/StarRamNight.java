package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.StarRam;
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
 * リーフェ平原の夜の主「星降りの大角羊」の出現(依頼者の指示 2026-11-20: 平原の夜の主。灯蛾の群れ world/MothNight と同じ作り)。
 * 夜の間に東の牧場(狩場 riefe_east_pasture)に人が居ると、その人から少し離れた所に大角羊が現れる(1 体だけ)。倒した夜は二度と出ない。
 * 夜が明けると、戦っていない大角羊は消える(星の水晶は持ち主が消えると消える)。状態はメモリだけ(サーバーを止めると忘れる)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class StarRamNight {

    public static final String ZONE = "riefe_east_pasture";
    /** 見回りの間(tick)、現れる所の人からの距離(ブロック)。 */
    public static final int CHECK_TICKS = 100;
    public static final double SPAWN_MIN = 18, SPAWN_MAX = 26;

    @Nullable
    private static UUID alive;
    private static long defeatedDay = -1;

    private StarRamNight() {}

    @Nullable
    public static WorldLayout.Zone zone() {
        for (WorldLayout.Zone z : WorldLayout.ZONES) if (z.id().equals(ZONE)) return z;
        return null;
    }

    /** その場所が東の牧場の中か。 */
    public static boolean inZone(double x, double z) {
        WorldLayout.Zone zn = zone();
        return zn != null && Math.hypot(x - zn.x(), z - zn.z()) <= zn.radius();
    }

    /** 大角羊が現れてよいか(純関数): 夜・その夜はまだ倒していない・今居ない。 */
    public static boolean canAppear(boolean night, long day, long defeatedDay, boolean present) {
        return night && day != defeatedDay && !present;
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % CHECK_TICKS != 0) return;
        long day = level.getDayTime() / 24000L;
        boolean night = level.isNight();
        StarRam cur = current(level);
        if (cur != null && !night && cur.getTarget() == null) {
            // 夜明け: 戦っていない大角羊は消える
            com.mmmo.mob.ai.Moves.fx(cur, com.mmmo.mob.fx.MobFx.Kind.BURST, cur.position().add(0, 2.5, 0), 6.0, StarRam.COLOR);
            cur.discard();
            alive = null;
            return;
        }
        // 読み込みの外へ出ただけの大角羊は覚えたまま(alive が残る)。その間は次を出さない
        if (!canAppear(night, day, defeatedDay, cur != null || alive != null)) return;
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator() || !inZone(p.getX(), p.getZ())) continue;
            StarRam m = spawn(level, p);
            if (m != null) {
                alive = m.getUUID();
                Component name = Component.translatable("entity.mmmo." + StarRam.ID);
                for (ServerPlayer q : Parties.near(p, 64)) q.displayClientMessage(Component.translatable("mmmo.star_ram.awake", name), true);
            }
            return;
        }
    }

    /** 今の大角羊(倒されていたら、その夜は倒したと覚える)。 */
    @Nullable
    private static StarRam current(ServerLevel level) {
        if (alive == null) return null;
        Entity e = level.getEntity(alive);
        if (e instanceof StarRam m && m.isAlive()) return m;
        if (e instanceof StarRam m && m.isDeadOrDying()) defeatedDay = level.getDayTime() / 24000L;
        else if (e == null) {
            // 読み込みの外へ出た(遠くへ離れた)だけ: 覚えたまま(忘れると 2 体目が出る)。消えた時は onLeave が忘れる
            return null;
        }
        alive = null;
        return null;
    }

    /** 覚えている大角羊が世界から去る時に忘れるか(純関数): 消えた(倒された・消された)なら忘れ、読み込みの外へ出ただけなら覚えたまま。 */
    public static boolean forgetOnLeave(@Nullable Entity.RemovalReason reason) {
        return reason != null && reason.shouldDestroy();
    }

    @SubscribeEvent
    public static void onLeave(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if (alive == null || event.getLevel().isClientSide() || !(event.getEntity() instanceof StarRam m) || !m.getUUID().equals(alive)) return;
        if (forgetOnLeave(m.getRemovalReason())) alive = null;
    }

    /**
     * 保存から読み込まれた大角羊(サーバーを止めた後など、覚えが無い時): 牧場の中なら今の大角羊として覚える。
     * 別の大角羊を覚えている時は、後から読み込まれた方を消す(2 体にしない)。
     */
    @SubscribeEvent
    public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || event.getLevel().isClientSide() || !ModDimensions.isWorld(event.getLevel()) || !(event.getEntity() instanceof StarRam m) || m.summoned()) return;
        if (!inZone(m.getX(), m.getZ()) || m.getUUID().equals(alive)) return;
        if (alive == null) alive = m.getUUID();
        else event.setCanceled(true);
    }

    /** 今居る大角羊(レイド world/Raids から)。 */
    @Nullable
    public static StarRam present(ServerLevel level) {
        return current(level);
    }

    /** レイドの鐘で呼ぶ(world/Raids から): p から少し離れた所に出し、今の大角羊として覚える(その夜に倒していても呼べる)。 */
    @Nullable
    public static StarRam summon(ServerLevel level, ServerPlayer p) {
        StarRam m = spawn(level, p);
        if (m != null) alive = m.getUUID();
        return m;
    }

    /** 倒された時(StarRam.die から)。その夜はもう出ない。 */
    public static void onDefeated(ServerLevel level) {
        defeatedDay = level.getDayTime() / 24000L;
        alive = null;
    }

    /** p から少し離れた、立てる所に大角羊を出す。 */
    @Nullable
    public static StarRam spawn(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < 12; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2, d = SPAWN_MIN + level.getRandom().nextDouble() * (SPAWN_MAX - SPAWN_MIN);
            int x = (int) Math.floor(p.getX() + Math.cos(a) * d), z = (int) Math.floor(p.getZ() + Math.sin(a) * d);
            if (!inZone(x, z)) continue;
            int y = WorldShape.standY(x, z);
            if (!WorldShape.open(x, y, z) || !level.hasChunkAt(new net.minecraft.core.BlockPos(x, y, z))) continue;
            StarRam m = ModEntityTypes.STAR_RAM.get().create(level);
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
