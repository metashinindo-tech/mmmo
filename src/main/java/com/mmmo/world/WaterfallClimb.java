package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 凍った大滝の登り(docs/notes/p4-climb.md)。
 * 踊り場: つづら折りの折り返し・広間の口の外・頂(WaterfallShape.CHECKPOINTS)を通ると覚え、そこから DROP 段より下へ落ちている途中なら、
 * 地面に着く前に最後に覚えた踊り場へ戻す(少し傷を負う)。頂の闘技場の踊り場は、闘技場の円の中にいる間ずっと覚える。
 * 氷柱: 氷柱の落ちる石段は、道の区切りごとに PERIOD の周期で、WARN の間 上から雪がこぼれて軋み(予兆)、続く FALL_TICKS の間に氷柱が落ちて、
 * その段に立つ人を打って崖の外へ弾く。平らな所は青い氷(よく滑る。仕掛けの処理は無い)。
 * 数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class WaterfallClimb {

    /** 戻す: 覚えた踊り場からこの段より下へ、この長さより落ちている途中。傷。 */
    public static final int DROP = 6;
    public static final float FALL = 4.5F, HURT = 2F;
    /** 氷柱の周期・予兆・落ちている長さ(tick)、傷、弾く速さ(外 = 南へ)。 */
    public static final int PERIOD = 120, WARN = 30, FLOW = 6;
    public static final float ICICLE_HURT = 4F;
    public static final double PUSH = 0.6;

    public static final int NONE = 0, RETURNED = 1;

    private static final Map<UUID, Integer> LAST = new HashMap<>();
    private static volatile List<BlockPos> checkpoints;
    private static volatile Map<BlockPos, Object[]> slides;

    private WaterfallClimb() {}

    /** 踊り場(世界の座標。立つ所)。 */
    public static List<BlockPos> checkpoints() {
        List<BlockPos> c = checkpoints;
        if (c != null) return c;
        WaterfallShape.grid();
        List<BlockPos> out = new ArrayList<>();
        for (WaterfallShape.Checkpoint cp : WaterfallShape.CHECKPOINTS) out.add(WaterfallLayout.pos(cp.u(), cp.y(), cp.v()));
        checkpoints = List.copyOf(out);
        return checkpoints;
    }

    /** 氷柱の落ちる段: 足場の位置 → {区切りの名前}。 */
    public static Map<BlockPos, Object[]> slides() {
        Map<BlockPos, Object[]> s = slides;
        if (s != null) return s;
        WaterfallShape.grid();
        Map<BlockPos, Object[]> out = new HashMap<>();
        for (WaterfallShape.Step st : WaterfallShape.STEPS) if (st.icicle()) out.put(WaterfallLayout.pos(st.u(), st.y(), st.v()), new Object[] {Direction.SOUTH, st.segment()});
        slides = Map.copyOf(out);
        return slides;
    }

    /** 区切りごとの周期のずれ。 */
    static long phase(long now, String segment) {
        return Math.floorMod(now + segment.hashCode() * 37L, PERIOD);
    }

    public static boolean warning(long now, String segment) {
        return phase(now, segment) < WARN;
    }

    public static boolean flowing(long now, String segment) {
        long t = phase(now, segment);
        return t >= WARN && t < WARN + FLOW;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.level().dimension() != ModDimensions.WORLD || p.isSpectator()) return;
        if (!WaterfallLayout.covers(p.getBlockX(), p.getBlockZ())) return;
        if (p.tickCount % 4 == 0) remember(p);
        check(p);
        slide(p, p.level().getGameTime());
    }

    /** 踊り場の近く(2 マス)に立ったら覚える。覚えた番号(無ければ −1)。 */
    public static int remember(ServerPlayer p) {
        List<BlockPos> cps = checkpoints();
        for (int i = 0; i < cps.size(); i++) {
            BlockPos c = cps.get(i);
            // 闘技場の踊り場は、頂の闘技場の円の中にいる間ずっと覚える
            int r = i == cps.size() - 1 ? WaterfallShape.ARENA_R : 2;
            if (Math.abs(p.getBlockX() - c.getX()) <= r && Math.abs(p.getBlockZ() - c.getZ()) <= r && Math.abs(p.getY() - c.getY()) <= 2) {
                LAST.put(p.getUUID(), i);
                return i;
            }
        }
        Integer i = LAST.get(p.getUUID());
        return i == null ? -1 : i;
    }

    /** 落ちている途中なら最後の踊り場へ戻す(試験からも呼ぶ)。 */
    public static int check(ServerPlayer p) {
        Integer i = LAST.get(p.getUUID());
        if (i == null || p.onGround() || p.fallDistance < FALL) return NONE;
        BlockPos c = checkpoints().get(i);
        if (p.getY() > c.getY() - DROP) return NONE;
        ServerLevel level = p.serverLevel();
        p.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 0.5, p.getYRot(), 0F);
        if (p.distanceToSqr(c.getX() + 0.5, c.getY(), c.getZ() + 0.5) > 1) p.setPos(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);   // 試験の偽の人
        p.fallDistance = 0;
        p.setDeltaMovement(0, 0, 0);
        p.hurt(level.damageSources().generic(), HURT);
        p.displayClientMessage(Component.translatable("mmmo.frozen_falls.fell"), true);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SNOW_FALL, SoundSource.PLAYERS, 0.8F, 0.8F);
        return RETURNED;
    }

    /** 氷柱の落ちる段の上: 予兆の間は雪がこぼれ、落ちる間は打って南(崖の外)へ弾く。打ったら true。 */
    public static boolean slide(ServerPlayer p, long now) {
        if (!p.onGround()) return false;
        BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
        Object[] s = slides().get(under);
        if (s == null) return false;
        String seg = (String) s[1];
        ServerLevel level = p.serverLevel();
        if (warning(now, seg)) {
            if (now % 6 == 0) {
                level.sendParticles(ParticleTypes.SNOWFLAKE, p.getX(), p.getY() + 3.5, p.getZ(), 6, 0.6, 0.2, 0.6, 0.01);
                if (phase(now, seg) < 6) {
                    p.displayClientMessage(Component.translatable("mmmo.frozen_falls.icicle_warn"), true);
                    level.playSound(null, under.above(4), SoundEvents.GLASS_HIT, SoundSource.BLOCKS, 1F, 0.6F);
                }
            }
            return false;
        }
        if (!flowing(now, seg) || phase(now, seg) != WARN) return false;
        p.hurt(level.damageSources().fallingStalactite(p), ICICLE_HURT);
        p.push(0, 0.2, PUSH);
        p.hurtMarked = true;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()), p.getX(), p.getY() + 1.5, p.getZ(), 14, 0.4, 0.6, 0.4, 0.1);
        level.playSound(null, under, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1F, 0.7F);
        return true;
    }

    /** 試験用: 覚えた踊り場を消す。 */
    public static void forget(ServerPlayer p) {
        LAST.remove(p.getUUID());
    }

    /** サーバーが止まったら忘れる(シングルで別のワールドへ入り直した時に、前のワールドの状態を持ち越さない。2026-12-09 の点検)。 */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        LAST.clear();
    }
}
