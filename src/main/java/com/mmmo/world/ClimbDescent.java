package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 上へ登るダンジョンの降り道(2026-11-29。docs/notes/p4-climb.md の「降り道」)。
 * 宝の間で宝を受け取った人は、転移で帰さず、闘技場の縁の降り口(DescentLedge。灯りの柱の間の台)から地上へ降りる。
 * 台の先に乗ると、ゆっくり落ちる効き目を付けて、外へ滑空(DungeonSite.descent の「降り始める所」まで)→ 真下へ降りる。
 * 地面か水に着いたら終わり。下からは登れない(足場の無い宙を通るので一方通行)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class ClimbDescent {

    /** 外へ滑る速さ・降りる速さ(1 tick あたり)・台の先に乗ったと見る距離・降り始める所に着いたと見る距離。 */
    public static final double SPEED_OUT = 0.5, SPEED_DOWN = 0.6, LEDGE_NEAR = 1.6, OUT_NEAR = 0.8;
    /** 降りるのにかかりすぎた時に帰す tick・降り口の目印の粒の間隔・宝がまだの知らせの間隔。 */
    public static final int TIMEOUT = 1200, CUE_EVERY = 10, NAG_EVERY = 40;
    public static final int OUT = 0, DOWN = 1;

    /** 降りている人: 場所・段(OUT・DOWN)・始めた時刻。 */
    public static final class Flight {
        public final DungeonSite site;
        public int phase = OUT;
        public final long started;

        Flight(DungeonSite site, long started) {
            this.site = site;
            this.started = started;
        }
    }

    private static final Map<UUID, Flight> FLYING = new HashMap<>();

    private ClimbDescent() {}

    // ---- 位置(世界の座標)

    /** 主の間の真ん中の、床の上の高さ。 */
    public static Vec3 center(DungeonSite site) {
        DungeonLayout.Room boss = site.plan().room("boss");
        return new Vec3(boss.x() + 0.5, site.roomFloor("boss") + 1, boss.z() + 0.5);
    }

    static Vec3 along(DungeonSite site, double r) {
        int deg = site.descent()[0];
        return center(site).add(DescentLedge.cos(deg) * r, 0, DescentLedge.sin(deg) * r);
    }

    /** 台の先(ここに乗ると降り始める)。 */
    public static Vec3 ledge(DungeonSite site) {
        return along(site, site.descent()[1] - 0.5);
    }

    /** 外へ滑って、真下へ降り始める所。 */
    public static Vec3 out(DungeonSite site) {
        return along(site, site.descent()[2]);
    }

    /** 滑空の向きと速さ(純関数。試験からも呼ぶ)。OUT は高さを保って降り始める所へ、DOWN は真下へ(少し真ん中へ寄せる)。 */
    public static Vec3 steer(Vec3 pos, Vec3 out, int phase) {
        double dx = out.x - pos.x, dz = out.z - pos.z;
        if (phase == OUT) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d < 1e-6) return Vec3.ZERO;
            double s = Math.min(SPEED_OUT, d) / d;
            double vy = Math.max(-0.1, Math.min(0.1, (out.y - pos.y) * 0.1));
            return new Vec3(dx * s, vy, dz * s);
        }
        return new Vec3(Math.max(-0.1, Math.min(0.1, dx * 0.1)), -SPEED_DOWN, Math.max(-0.1, Math.min(0.1, dz * 0.1)));
    }

    public static boolean flying(ServerPlayer p) {
        return FLYING.containsKey(p.getUUID());
    }

    @org.jetbrains.annotations.Nullable
    public static Flight flight(ServerPlayer p) {
        return FLYING.get(p.getUUID());
    }

    // ---- 知らせ

    /** 宝を受け取った時(DungeonRun.claim から 1 度)。 */
    public static void announce(ServerLevel level, ServerPlayer p, DungeonSite site) {
        p.displayClientMessage(Component.translatable("mmmo.climb.descent_open"), true);
        Vec3 l = ledge(site);
        level.sendParticles(ParticleTypes.END_ROD, l.x, l.y + 0.5, l.z, 20, 0.6, 0.8, 0.6, 0.02);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    static ParticleOptions trail(DungeonSite site) {
        return switch (site.id()) {
            case "colossus" -> new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState());
            case "frozen_falls" -> ParticleTypes.SNOWFLAKE;
            case "beast_bones" -> ParticleTypes.SOUL;
            case "elder_hollow" -> ParticleTypes.CHERRY_LEAVES;
            default -> ParticleTypes.WHITE_ASH;
        };
    }

    // ---- 進み

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.level().dimension() != ModDimensions.WORLD || p.isSpectator()) return;
        Flight f = FLYING.get(p.getUUID());
        if (f != null) {
            fly(p, f);
            return;
        }
        for (DungeonSite site : Dungeons.ALL) {
            if (site.descent() == null || !site.inside(p.getBlockX(), p.getY(), p.getBlockZ()) && p.distanceToSqr(ledge(site)) > 64 * 64) continue;
            tryStart(p, site);
        }
    }

    /** 台の先に乗っていれば降り始める(宝を受け取っていなければ知らせるだけ)。始めたら true。 */
    public static boolean tryStart(ServerPlayer p, DungeonSite site) {
        ServerLevel level = p.serverLevel();
        DungeonRun.Run run = DungeonRun.run(level, site);
        boolean claimed = run.claimed.contains(p.getUUID());
        Vec3 l = ledge(site);
        long now = level.getGameTime();
        if (claimed && now % CUE_EVERY == 0 && p.distanceToSqr(l) < 48 * 48)
            level.sendParticles(p, ParticleTypes.END_ROD, true, l.x, l.y + 0.3, l.z, 3, 0.5, 0.6, 0.5, 0.01);
        double dx = p.getX() - l.x, dz = p.getZ() - l.z;
        if (dx * dx + dz * dz > LEDGE_NEAR * LEDGE_NEAR || Math.abs(p.getY() - l.y) > 1.5) return false;
        if (!claimed) {
            if (run.cleared && now % NAG_EVERY == 0) p.displayClientMessage(Component.translatable("mmmo.climb.descent_claim"), true);
            return false;
        }
        begin(p, site);
        return true;
    }

    public static void begin(ServerPlayer p, DungeonSite site) {
        ServerLevel level = p.serverLevel();
        FLYING.put(p.getUUID(), new Flight(site, level.getGameTime()));
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false, true));
        p.displayClientMessage(Component.translatable("mmmo.climb.descent_start"), true);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.5F, 1.2F);
    }

    /** 1 tick 分の滑空。終わったら true。 */
    public static boolean fly(ServerPlayer p, Flight f) {
        ServerLevel level = p.serverLevel();
        long age = level.getGameTime() - f.started;
        Vec3 o = out(f.site);
        if (f.phase == OUT) {
            double dx = o.x - p.getX(), dz = o.z - p.getZ();
            if (dx * dx + dz * dz < OUT_NEAR * OUT_NEAR) f.phase = DOWN;
        } else if (p.onGround() || p.isInWater()) {
            end(p, f, false);
            return true;
        }
        if (age > TIMEOUT) {
            end(p, f, true);
            return true;
        }
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false, true));
        p.setDeltaMovement(steer(p.position(), o, f.phase));
        p.hurtMarked = true;
        p.resetFallDistance();
        if (age % 2 == 0) level.sendParticles(trail(f.site), p.getX(), p.getY() + 0.8, p.getZ(), 3, 0.4, 0.4, 0.4, 0.02);
        return false;
    }

    static void end(ServerPlayer p, Flight f, boolean timeout) {
        FLYING.remove(p.getUUID());
        p.resetFallDistance();
        if (timeout) {   // どこかに引っかかった時: 帰す所へ
            BlockPos at = f.site.returnPos();
            p.teleportTo(p.serverLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, p.getYRot(), 0F);
        }
        p.displayClientMessage(Component.translatable("mmmo.climb.descent_done"), true);
    }

    public static void forget(ServerPlayer p) {
        FLYING.remove(p.getUUID());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        FLYING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        FLYING.remove(event.getEntity().getUUID());
    }
}
