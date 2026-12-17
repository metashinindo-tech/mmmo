package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.OrchestraConductor;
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
 * ノクトの墓の平原の夜の主「呪いの楽団」の出現(依頼者の指示 2026-11-19: 墓の平原の夜の主。灯蛾の群れ world/MothNight と同じ作り)。
 * 夜の間に墓の平原(狩場 noct_grave_flats)に人が居ると、その人から少し離れた所に指揮者が現れ、奏者 3 体を並べる(1 組だけ)。倒した夜は二度と出ない。
 * 夜が明けると、戦っていない楽団は消える(奏者は指揮者が消えると消える)。状態はメモリだけ(サーバーを止めると忘れる)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class OrchestraNight {

    public static final String ZONE = "noct_grave_flats";
    /** 見回りの間(tick)、現れる所の人からの距離(ブロック)。 */
    public static final int CHECK_TICKS = 100;
    public static final double SPAWN_MIN = 18, SPAWN_MAX = 26;

    @Nullable
    private static UUID alive;
    private static long defeatedDay = -1;

    private OrchestraNight() {}

    @Nullable
    public static WorldLayout.Zone zone() {
        for (WorldLayout.Zone z : WorldLayout.ZONES) if (z.id().equals(ZONE)) return z;
        return null;
    }

    /** その場所が墓の平原の中か。 */
    public static boolean inZone(double x, double z) {
        WorldLayout.Zone zn = zone();
        return zn != null && Math.hypot(x - zn.x(), z - zn.z()) <= zn.radius();
    }

    /** 楽団が現れてよいか(純関数): 夜・その夜はまだ倒していない・今居ない。 */
    public static boolean canAppear(boolean night, long day, long defeatedDay, boolean present) {
        return night && day != defeatedDay && !present;
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % CHECK_TICKS != 0) return;
        long day = level.getDayTime() / 24000L;
        boolean night = level.isNight();
        OrchestraConductor cur = current(level);
        if (cur != null && !night && cur.getTarget() == null) {
            // 夜明け: 戦っていない楽団は消える
            com.mmmo.mob.ai.Moves.fx(cur, com.mmmo.mob.fx.MobFx.Kind.BURST, cur.position().add(0, 2.5, 0), 6.0, OrchestraConductor.COLOR);
            cur.discard();
            alive = null;
            return;
        }
        if (!canAppear(night, day, defeatedDay, cur != null)) return;
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator() || !inZone(p.getX(), p.getZ())) continue;
            OrchestraConductor m = spawn(level, p);
            if (m != null) {
                alive = m.getUUID();
                Component name = Component.translatable("entity.mmmo." + OrchestraConductor.ID);
                for (ServerPlayer q : Parties.near(p, 64)) q.displayClientMessage(Component.translatable("mmmo.orchestra.awake", name), true);
            }
            return;
        }
    }

    /** 今の指揮者(倒されていたら、その夜は倒したと覚える)。 */
    @Nullable
    private static OrchestraConductor current(ServerLevel level) {
        if (alive == null) return null;
        Entity e = level.getEntity(alive);
        if (e instanceof OrchestraConductor m && m.isAlive()) return m;
        if (e instanceof OrchestraConductor m && m.isDeadOrDying()) defeatedDay = level.getDayTime() / 24000L;
        else if (e == null) {
            // 区画から外れた(遠くへ離れた)指揮者は忘れる。倒した記録は MmmoMob の死で付ける
            alive = null;
            return null;
        }
        alive = null;
        return null;
    }

    /** 倒された時(OrchestraConductor.die から)。その夜はもう出ない。 */
    public static void onDefeated(ServerLevel level) {
        defeatedDay = level.getDayTime() / 24000L;
        alive = null;
    }

    /** p から少し離れた、立てる所に指揮者を出す(奏者は指揮者が並べる)。 */
    @Nullable
    public static OrchestraConductor spawn(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < 12; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2, d = SPAWN_MIN + level.getRandom().nextDouble() * (SPAWN_MAX - SPAWN_MIN);
            int x = (int) Math.floor(p.getX() + Math.cos(a) * d), z = (int) Math.floor(p.getZ() + Math.sin(a) * d);
            if (!inZone(x, z)) continue;
            int y = WorldShape.standY(x, z);
            if (!WorldShape.open(x, y, z) || !level.hasChunkAt(new net.minecraft.core.BlockPos(x, y, z))) continue;
            OrchestraConductor m = ModEntityTypes.ORCHESTRA_CONDUCTOR.get().create(level);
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

    /** 保存から読み込まれた指揮者: 場所の中なら今の指揮者として覚える。別のを覚えている時は、後から読み込まれた方を消す(2 体にしない。大梟 MaskOwlNight と同じ。2026-11-26 の点検で直した)。 */
    @SubscribeEvent
    public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || event.getLevel().isClientSide() || !ModDimensions.isWorld(event.getLevel()) || !(event.getEntity() instanceof OrchestraConductor m)) return;
        if (!loaded(m.getUUID(), m.getX(), m.getZ())) event.setCanceled(true);
    }

    /** 保存から読み込まれた時の扱い(onJoin。テスト用に分けた)。残すなら true、消すなら false。 */
    public static boolean loaded(UUID id, double x, double z) {
        if (!inZone(x, z) || id.equals(alive)) return true;
        if (alive == null) alive = id;
        else return false;
        return true;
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
