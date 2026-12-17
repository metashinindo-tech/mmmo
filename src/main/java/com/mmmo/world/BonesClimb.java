package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

/**
 * 巨獣の骸の登り(docs/notes/p4-climb.md)。
 * 踊り場: 折り返し・広間の口の外・頂(BonesShape.CHECKPOINTS)を通ると覚え、そこから DROP 段より下へ落ちている途中なら、
 * 地面に着く前に最後に覚えた踊り場へ戻す(少し傷を負う)。頂の闘技場の踊り場は、闘技場の円の中にいる間ずっと覚える。
 * 見えない足場: 板の朽ちた所は見えない(BonesShape の BARRIER)。GHOST_PERIOD ごとに GHOST_SHOW の間、上に魂の火が灯って場所が分かる。
 * 瘴気: 階ごとに MIASMA_PERIOD の周期で、沼の瘴気が階の床から MIASMA_RISE まで上がってきて引く。外の足場で瘴気より下にいると、毒を受けて傷む。
 * 上がり始めに知らせる。広間の中は届かない。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class BonesClimb {

    /** 戻す: 覚えた踊り場からこの段より下へ、この長さより落ちている途中。傷。 */
    public static final int DROP = 6;
    public static final float FALL = 4.5F, HURT = 2F;
    /** 見えない足場の灯りの周期と灯っている長さ(tick)、見える距離。 */
    public static final int GHOST_PERIOD = 50, GHOST_SHOW = 18;
    public static final double GHOST_SEE = 14;
    /** 瘴気の周期・上りきるまで・上で留まる長さ(tick)、傷、打つ間。 */
    public static final int MIASMA_PERIOD = 400, MIASMA_UP = 220, MIASMA_HOLD = 60, MIASMA_EVERY = 20;
    public static final float MIASMA_HURT = 2F;
    private static final DustParticleOptions MIST = new DustParticleOptions(new Vector3f(0.42F, 0.5F, 0.3F), 2.2F);

    public static final int NONE = 0, RETURNED = 1;

    private static final Map<UUID, Integer> LAST = new HashMap<>();
    private static volatile List<BlockPos> checkpoints;
    private static volatile List<BlockPos> ghosts;

    private BonesClimb() {}

    /** 踊り場(世界の座標。立つ所)。 */
    public static List<BlockPos> checkpoints() {
        List<BlockPos> c = checkpoints;
        if (c != null) return c;
        BonesShape.grid();
        List<BlockPos> out = new ArrayList<>();
        for (BonesShape.Checkpoint cp : BonesShape.CHECKPOINTS) out.add(BonesLayout.pos(cp.u(), cp.y(), cp.v()));
        checkpoints = List.copyOf(out);
        return checkpoints;
    }

    /** 見えない足場(世界の座標。足場のブロックの所)。 */
    public static List<BlockPos> ghosts() {
        List<BlockPos> g = ghosts;
        if (g != null) return g;
        BonesShape.grid();
        List<BlockPos> out = new ArrayList<>();
        for (BonesShape.Step st : BonesShape.STEPS) if (st.ghost()) out.add(BonesLayout.pos(st.u(), st.y(), st.v()));
        ghosts = List.copyOf(out);
        return ghosts;
    }

    public static boolean ghostShown(long now) {
        return Math.floorMod(now, GHOST_PERIOD) < GHOST_SHOW;
    }

    /** 階 k の瘴気の高さ(階の床から。0〜MIASMA_RISE)。 */
    public static double miasma(long now, int k) {
        long t = Math.floorMod(now + k * 97L, MIASMA_PERIOD);
        double f;
        if (t < MIASMA_UP) f = t / (double) MIASMA_UP;
        else if (t < MIASMA_UP + MIASMA_HOLD) f = 1;
        else f = 1 - (t - MIASMA_UP - MIASMA_HOLD) / (double) (MIASMA_PERIOD - MIASMA_UP - MIASMA_HOLD);
        f = f * f * (3 - 2 * f);
        return f * BonesShape.MIASMA_RISE;
    }

    /** 地面からの高さ y の階(0〜3)。頂は −1。 */
    public static int tier(double y) {
        for (int k = 3; k >= 0; k--) if (y >= BonesShape.Y[k]) return y >= BonesShape.Y[4] ? -1 : k;
        return 0;
    }

    /** 部屋(広間・闘技場・宝の間)の中か。 */
    public static boolean inRoom(double x, double y, double z) {
        BonesShape.grid();
        int u = (int) Math.floor(x) - BonesLayout.CX, v = (int) Math.floor(z) - BonesLayout.CZ;
        double ry = y - BonesLayout.G();
        for (BonesShape.Room r : BonesShape.ROOMS)
            if (Math.abs(u - r.u()) <= r.hw() + 4 && Math.abs(v - r.v()) <= r.hd() + 3 && ry >= r.y() && ry < r.y() + r.air() + 2) return true;
        return false;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.level().dimension() != ModDimensions.WORLD || p.isSpectator()) return;
        if (!BonesLayout.covers(p.getBlockX(), p.getBlockZ())) return;
        long now = p.level().getGameTime();
        if (p.tickCount % 4 == 0) remember(p);
        check(p);
        ghostLights(p, now);
        miasmaTick(p, now);
    }

    /** 踊り場の近く(2 マス)に立ったら覚える。覚えた番号(無ければ −1)。 */
    public static int remember(ServerPlayer p) {
        List<BlockPos> cps = checkpoints();
        for (int i = 0; i < cps.size(); i++) {
            BlockPos c = cps.get(i);
            int r = i == cps.size() - 1 ? BonesShape.ARENA_R : 2;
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
        p.displayClientMessage(Component.translatable("mmmo.beast_bones.fell"), true);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 0.8F, 0.8F);
        return RETURNED;
    }

    /** 見えない足場の上に、周期の初めだけ魂の火を灯す(近いものだけ)。乗っている所の下にはいつも魂の粒。 */
    static void ghostLights(ServerPlayer p, long now) {
        ServerLevel level = p.serverLevel();
        boolean show = ghostShown(now) && now % 3 == 0;
        BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
        for (BlockPos g : ghosts()) {
            if (Math.abs(g.getX() - p.getX()) > GHOST_SEE || Math.abs(g.getZ() - p.getZ()) > GHOST_SEE || Math.abs(g.getY() - p.getY()) > 8) continue;
            if (show) level.sendParticles(p, ParticleTypes.SOUL_FIRE_FLAME, false, g.getX() + 0.5, g.getY() + 1.05, g.getZ() + 0.5, 1, 0.25, 0.02, 0.25, 0.0);
            if (p.onGround() && now % 4 == 0 && g.equals(under))
                level.sendParticles(ParticleTypes.SOUL, g.getX() + 0.5, g.getY() + 1.0, g.getZ() + 0.5, 2, 0.3, 0.02, 0.3, 0.01);
        }
        if (Math.floorMod(now, GHOST_PERIOD) == 0 && !ghosts().isEmpty())
            level.playSound(p, p.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 0.5F, 0.9F);
    }

    /** 瘴気: 外の足場で瘴気の面より下なら毒と傷。上がり始めに知らせ、面に霧を出す。打ったら true。 */
    public static boolean miasmaTick(ServerPlayer p, long now) {
        double ry = p.getY() - BonesLayout.G();
        int k = tier(ry);
        if (k < 0 || inRoom(p.getX(), p.getY(), p.getZ())) return false;
        ServerLevel level = p.serverLevel();
        long t = Math.floorMod(now + k * 97L, MIASMA_PERIOD);
        if (t == 0) {
            p.displayClientMessage(Component.translatable("mmmo.beast_bones.miasma_rise"), true);
            level.playSound(null, p.blockPosition(), SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.AMBIENT, 1F, 0.5F);
        }
        double top = BonesShape.Y[k] + miasma(now, k);
        if (now % 5 == 0 && top - BonesShape.Y[k] > 0.5)
            level.sendParticles(p, MIST, false, p.getX(), BonesLayout.G() + top, p.getZ(), 8, 3.0, 0.2, 3.0, 0.0);
        if (ry >= top || now % MIASMA_EVERY != 0) return false;
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 50, 0));
        com.mmmo.combat.EnvHurt.own(p, level.damageSources().magic(), MIASMA_HURT);
        p.displayClientMessage(Component.translatable("mmmo.beast_bones.miasma"), true);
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
