package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 千年樹の洞の登り(docs/notes/p4-climb.md)。
 * 踊り場: 折り返し・洞の間の口の外・頂(TreeShape.CHECKPOINTS)を通ると覚え、そこから DROP 段より下へ落ちている途中なら、
 * 地面に着く前に最後に覚えた踊り場へ戻す(少し傷を負う)。頂の闘技場の踊り場は、闘技場の円の中にいる間ずっと覚える。
 * 蔓の橋: 足場の途切れた所は蔓の橋。橋ごとに VINE_PERIOD の周期で、根元から STEP ごとに 1 マスずつ伸び、WARN_AT から萎れて(色が変わる)、
 * RETRACT_AT から先の方から 1 マスずつ縮んで消え、周期の終わりまで無い。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class TreeClimb {

    public static final int DROP = 6;
    public static final float FALL = 4.5F, HURT = 2F;
    /** 蔓の周期・1 マス伸びる(縮む)間・萎れ始め・縮み始め(tick)。 */
    public static final int VINE_PERIOD = 140, STEP = 3, WARN_AT = 92, RETRACT_AT = 108;
    public static final int OFF = 0, ON = 1, WARN = 2;

    public static final int NONE = 0, RETURNED = 1;

    /** 蔓の 1 マス: 位置・橋の番号・根元からの順・橋の長さ。 */
    public record Vine(BlockPos pos, int run, int order, int length) {}

    private static final Map<UUID, Integer> LAST = new HashMap<>();
    private static volatile List<BlockPos> checkpoints;
    private static volatile List<Vine> vines;

    private TreeClimb() {}

    public static List<BlockPos> checkpoints() {
        List<BlockPos> c = checkpoints;
        if (c != null) return c;
        TreeShape.grid();
        List<BlockPos> out = new ArrayList<>();
        for (TreeShape.Checkpoint cp : TreeShape.CHECKPOINTS) out.add(TreeLayout.pos(cp.u(), cp.y(), cp.v()));
        checkpoints = List.copyOf(out);
        return checkpoints;
    }

    /** 蔓の橋のマス(世界の座標)。 */
    public static List<Vine> vines() {
        List<Vine> v = vines;
        if (v != null) return v;
        TreeShape.grid();
        Map<Integer, Integer> len = new HashMap<>();
        for (TreeShape.Step st : TreeShape.STEPS) if (st.vine() >= 0) len.merge(st.vine(), st.order() + 1, Math::max);
        List<Vine> out = new ArrayList<>();
        for (TreeShape.Step st : TreeShape.STEPS)
            if (st.vine() >= 0) out.add(new Vine(TreeLayout.pos(st.u(), st.y(), st.v()), st.vine(), st.order(), len.get(st.vine())));
        vines = List.copyOf(out);
        return vines;
    }

    static long phase(long now, int run) {
        return Math.floorMod(now + run * 53L, VINE_PERIOD);
    }

    /** 蔓のマスの様子(OFF・ON・WARN)。根元(order 0)から伸び、先から縮む。 */
    public static int state(long now, int run, int order, int length) {
        long t = phase(now, run);
        if (t < (long) order * STEP) return OFF;
        if (t < WARN_AT) return ON;
        if (t < RETRACT_AT + (long) (length - 1 - order) * STEP) return WARN;
        return OFF;
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level)) return;
        boolean near = false;
        for (ServerPlayer p : level.players()) if (TreeLayout.covers(p.getBlockX(), p.getBlockZ())) near = true;
        if (!near) return;
        tickVines(level, level.getGameTime());
    }

    /** 蔓のブロックを今の様子に合わせる。変えた数。 */
    public static int tickVines(ServerLevel level, long now) {
        int changed = 0;
        BlockState on = Blocks.MANGROVE_ROOTS.defaultBlockState(), warn = Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState(), off = Blocks.AIR.defaultBlockState();
        for (Vine v : vines()) {
            int s = state(now, v.run(), v.order(), v.length());
            BlockState want = s == ON ? on : s == WARN ? warn : off;
            if (!level.isLoaded(v.pos())) continue;
            BlockState cur = level.getBlockState(v.pos());
            if (cur == want) continue;
            level.setBlock(v.pos(), want, Block.UPDATE_CLIENTS);
            changed++;
            BlockPos p = v.pos();
            if (s == ON && cur.isAir()) {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX() + 0.5, p.getY() + 1.0, p.getZ() + 0.5, 2, 0.3, 0.1, 0.3, 0.0);
                if (v.order() == 0) level.playSound(null, p, SoundEvents.CAVE_VINES_PLACE, SoundSource.BLOCKS, 0.8F, 0.8F);
            } else if (s == OFF) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, warn), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.02);
                if (v.order() == v.length() - 1) level.playSound(null, p, SoundEvents.CAVE_VINES_BREAK, SoundSource.BLOCKS, 0.8F, 0.7F);
            }
        }
        return changed;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.level().dimension() != ModDimensions.WORLD || p.isSpectator()) return;
        if (!TreeLayout.covers(p.getBlockX(), p.getBlockZ())) return;
        if (p.tickCount % 4 == 0) remember(p);
        check(p);
    }

    public static int remember(ServerPlayer p) {
        List<BlockPos> cps = checkpoints();
        for (int i = 0; i < cps.size(); i++) {
            BlockPos c = cps.get(i);
            int r = i == cps.size() - 1 ? TreeShape.ARENA_R : 2;
            if (Math.abs(p.getBlockX() - c.getX()) <= r && Math.abs(p.getBlockZ() - c.getZ()) <= r && Math.abs(p.getY() - c.getY()) <= 2) {
                LAST.put(p.getUUID(), i);
                return i;
            }
        }
        Integer i = LAST.get(p.getUUID());
        return i == null ? -1 : i;
    }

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
        p.displayClientMessage(Component.translatable("mmmo.elder_hollow.fell"), true);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AZALEA_LEAVES_BREAK, SoundSource.PLAYERS, 0.8F, 0.8F);
        return RETURNED;
    }

    public static void forget(ServerPlayer p) {
        LAST.remove(p.getUUID());
    }

    /** サーバーが止まったら忘れる(シングルで別のワールドへ入り直した時に、前のワールドの状態を持ち越さない。2026-12-09 の点検)。 */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        LAST.clear();
    }
}
