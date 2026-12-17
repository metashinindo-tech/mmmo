package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 灰都の湖(依頼者の指示 2026-11-19: 超大型の海洋生物の化け物が湖を泳いでいて、飲み込んで水中に引き込むから、今はアシュヴェルへ行けない。
 * 呑まれた人は死ぬ = 依頼者の選択)。
 * 湖の水の上(本島の岸と、湖の外の岸から SHORE_SAFE より内側。堤の上・舟の上・泳いでいても同じ)に入った瞬間、深い所に潜んでいた
 * 湖の主「灰呑み」(LakeMaw)が真下から浮き上がって呑み込み、水の底へ引き込む(依頼者の指示 2026-11-22: 入るまでは姿を見せない。
 * 前の「知らせの間(WARN_TICKS)」と「人から見える所を泳ぎ回る」は置き換え)。
 * 物語で解く仕組み(終章)はまだ無い: sealed() は今は常に真。創造・観戦のモードの人は襲わない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class AshvelLake {

    /** 外の岸から内へこれだけは安全(ブロック。岸の浅い所と、堤の湖の外の端から灰呑みを眺められる)。本島の岸の外へこれだけも安全。 */
    public static final double SHORE_SAFE = 40, ISLE_SAFE = 16;
    /** 湖に入ってから襲われるまで(tick。知らせの間)。 */
    public static final int WARN_TICKS = 60;
    /** 見る範囲: 湖の外の岸からこれだけ外に居る人の近くに、泳ぎ回る灰呑みを出す(ブロック)。灰呑みを使い回す範囲・人が居ないと消える範囲。 */
    public static final double WATCH = 160, SHARE_R = 260, GONE_R = 360;
    /** 泳ぎ回る先を選ぶ: 人からの距離(ブロック)と、深さ(地面が水面からこれだけ下)。 */
    public static final double ROAM_MIN = 60, ROAM_MAX = 150, DEEP = 8;
    /** 見回る間(tick)。 */
    public static final int CHECK_TICKS = 5, ROAM_CHECK_TICKS = 40;

    /** 湖に入った人 → 入った時刻(知らせの最中)。 */
    private static final Map<UUID, Long> WARNED = new HashMap<>();

    private AshvelLake() {}

    /** 灰都へまだ渡れないか(物語で解く仕組みは終章で足す。今は常に渡れない)。 */
    public static boolean sealed(ServerPlayer p) {
        return true;
    }

    /** 本島の岸の半径(ゆらした後の座標。WorldShape の灰都の島と同じ式)。 */
    public static double isleShore(double u, double w) {
        return WorldShape.ashvelShore(u, w);
    }

    /** その場所が湖の水の上か(本島と、外の岸の浅い所を除く。世界の座標)。 */
    public static boolean inLake(double x, double z) {
        double[] uw = new double[2];
        Continent.warp(x, z, uw);
        double u = uw[0], w = uw[1];
        if (Continent.regionW(u, w) != Continent.Region.ASHVEL) return false;
        double r = Math.hypot(u - Continent.AX, w - Continent.AZ);
        if (r < isleShore(u, w) + ISLE_SAFE) return false;
        return r < Continent.lakeR(u, w) - SHORE_SAFE;
    }

    /** 湖の近く(泳ぎ回る灰呑みが見える所)か。 */
    public static boolean nearLake(double x, double z) {
        double[] uw = new double[2];
        Continent.warp(x, z, uw);
        return Math.hypot(uw[0] - Continent.AX, uw[1] - Continent.AZ) < Continent.lakeR(uw[0], uw[1]) + WATCH;
    }

    /** 襲う相手か(湖の上・生きている・創造でも観戦でもない・まだ渡れない)。 */
    public static boolean danger(ServerPlayer p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && sealed(p) && !AshFerry.riding(p) && inLake(p.getX(), p.getZ());   // 渡し守の舟の上は AshFerry が襲わせる
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level)) return;
        long now = level.getGameTime();
        if (now % CHECK_TICKS != 0) return;
        for (ServerPlayer p : level.players()) {
            if (!nearLake(p.getX(), p.getZ())) {
                WARNED.remove(p.getUUID());
                continue;
            }
            hunt(level, p, now);
        }
        if (now % ROAM_CHECK_TICKS == 0) roam(level);
    }

    /** 湖に入った人を見張り、知らせの後に襲わせる。湖から出たら、寄って来ている灰呑みを戻す。 */
    private static void hunt(ServerLevel level, ServerPlayer p, long now) {
        LakeMaw chasing = chaser(level, p);
        if (!danger(p)) {
            WARNED.remove(p.getUUID());
            if (chasing != null && chasing.state() != LakeMaw.State.SWALLOW) chasing.release();
            return;
        }
        if (chasing != null) return;
        // 入った瞬間、深い所に潜んでいた灰呑みが真下から浮き上がって喰らう(知らせの間は無い。依頼者の指示 2026-11-22)
        LakeMaw maw = free(level, p.position());
        if (maw == null) maw = spawnDeep(level, p);
        if (maw != null && maw.seize(p)) {
            WARNED.remove(p.getUUID());
            p.displayClientMessage(Component.translatable("mmmo.ashvel_lake.come"), true);
        }
    }

    /** その人を襲っている灰呑み。 */
    @Nullable
    private static LakeMaw chaser(ServerLevel level, ServerPlayer p) {
        for (LakeMaw m : level.getEntitiesOfClass(LakeMaw.class, p.getBoundingBox().inflate(SHARE_R))) if (m.prey() == p) return m;
        return null;
    }

    /** 襲っていない灰呑み(近くの)。 */
    @Nullable
    private static LakeMaw free(ServerLevel level, Vec3 near) {
        LakeMaw best = null;
        double bd = Double.MAX_VALUE;
        for (LakeMaw m : level.getEntitiesOfClass(LakeMaw.class, new AABB(near, near).inflate(SHARE_R))) {
            if (m.busy() || m.puppet()) continue;
            double d = m.distanceToSqr(near);
            if (d < bd) {
                bd = d;
                best = m;
            }
        }
        return best;
    }

    /** 灰呑みを at に出す(水の中。look の方を向く)。 */
    @Nullable
    public static LakeMaw spawn(ServerLevel level, Vec3 at, Vec3 look) {
        LakeMaw m = ModEntityTypes.LAKE_MAW.get().create(level);
        if (m == null) return null;
        Vec3 to = look.subtract(at);
        float yaw = to.horizontalDistanceSqr() > 1e-4 ? (float) Math.toDegrees(Math.atan2(-to.x, to.z)) : 0F;
        m.moveTo(at.x, WorldShape.SEA + LakeMaw.SUBMERGED_DY, at.z, yaw, 0);
        level.addFreshEntity(m);
        return m;
    }

    /** 獲物の真下の深い所(実体の位置。口が獲物に届くよう首の前の分だけ手前)に、獲物の方を向いて出す。 */
    @Nullable
    private static LakeMaw spawnDeep(ServerLevel level, ServerPlayer p) {
        Vec3 fwd = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 at = p.position().subtract(fwd.scale(LakeMaw.MOUTH_FWD * Math.cos(Math.toRadians(LakeMaw.LUNGE_PITCH))));
        LakeMaw m = spawn(level, at, p.position().add(fwd));
        if (m != null) m.moveTo(at.x, WorldShape.SEA + LakeMaw.HUNT_DY, at.z, m.getYRot(), 0);
        return m;
    }

    /**
     * 灰呑みは人が湖に入るまで深い所に潜んでいて姿を見せない(依頼者の指示 2026-11-22。前の「人から見える所を泳ぎ回る」は置き換え)。
     * 襲い終えて泳ぎに戻った灰呑み(襲っていない物)は消す。
     */
    private static void roam(ServerLevel level) {
        for (LakeMaw m : level.getEntities(ModEntityTypes.LAKE_MAW.get(), e -> true))
            if (!m.busy() && !m.puppet()) m.discard();
    }

    /** 人から ROAM_MIN〜ROAM_MAX の、湖の深い所(見つからなければ null)。 */
    @Nullable
    static Vec3 roamPoint(Vec3 from, RandomSource r) {
        for (int i = 0; i < 24; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = ROAM_MIN + r.nextDouble() * (ROAM_MAX - ROAM_MIN);
            double x = from.x + Math.cos(a) * d, z = from.z + Math.sin(a) * d;
            if (inLake(x, z) && WorldShape.height((int) Math.floor(x), (int) Math.floor(z)) <= WorldShape.SEA - DEEP) return new Vec3(x, WorldShape.SEA, z);
        }
        return null;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        WARNED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        WARNED.clear();
    }
}
