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
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 浮き島の連なりの登り(docs/notes/p4-climb.md)。
 * 踊り場: 浮き岩・島の口の外・頂(AshShape.CHECKPOINTS)を通ると覚え、そこから DROP 段より下へ落ちている途中なら、
 * 海に着く前に最後に覚えた踊り場へ戻す(少し傷を負う)。頂の闘技場の踊り場は、闘技場の円の中にいる間ずっと覚える。
 * 崩れる回廊: ひびの入った所に乗ると、CRUMBLE_DELAY の後に(同じ列の 2 マスごと)崩れ、CRUMBLE_BACK の後に戻る。
 * 灰の風: 後の半分の回廊は、区切りごとに GUST_PERIOD の周期で、GUST_WARN の間 灰が舞って知らせ、続く GUST_BLOW の間 輪の外へ吹き飛ばす。
 * しゃがんでいれば風に耐えやすい。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class AshClimb {

    public static final int DROP = 6;
    public static final float FALL = 4.5F, HURT = 2F;
    public static final int CRUMBLE_DELAY = 12, CRUMBLE_BACK = 100, RESTORE_EVERY = 100;
    public static final int GUST_PERIOD = 140, GUST_WARN = 30, GUST_BLOW = 18;
    public static final double GUST_PUSH = 0.11, GUST_SNEAK = 0.03;

    public static final int NONE = 0, RETURNED = 1;

    /** 崩れる 1 マス: 位置・列の鍵(崩れる板の番号 × 1000 + 順)。 */
    public record Crumble(BlockPos pos, int key) {}

    private static final Map<UUID, Integer> LAST = new HashMap<>();
    /** 崩れの予約: 位置 → {崩れる時刻, 戻る時刻}。 */
    private static final Map<BlockPos, long[]> CRUMBLING = new HashMap<>();
    private static volatile List<BlockPos> checkpoints;
    private static volatile Map<BlockPos, Integer> crumbleAt;
    private static volatile Map<Integer, List<BlockPos>> crumbleRows;
    private static volatile Map<BlockPos, String> gustAt;

    private AshClimb() {}

    public static List<BlockPos> checkpoints() {
        List<BlockPos> c = checkpoints;
        if (c != null) return c;
        AshShape.grid();
        List<BlockPos> out = new ArrayList<>();
        for (AshShape.Checkpoint cp : AshShape.CHECKPOINTS) out.add(AshLayout.pos(cp.u(), cp.y(), cp.v()));
        checkpoints = List.copyOf(out);
        return checkpoints;
    }

    /** 崩れるマス → 列の鍵。 */
    public static Map<BlockPos, Integer> crumbles() {
        Map<BlockPos, Integer> m = crumbleAt;
        if (m != null) return m;
        AshShape.grid();
        Map<BlockPos, Integer> out = new HashMap<>();
        Map<Integer, List<BlockPos>> rows = new HashMap<>();
        for (AshShape.Step st : AshShape.STEPS)
            if (st.crumble() >= 0) {
                BlockPos p = AshLayout.pos(st.u(), st.y(), st.v());
                int key = st.crumble() * 1000 + st.order();
                out.put(p, key);
                rows.computeIfAbsent(key, k -> new ArrayList<>()).add(p);
            }
        crumbleRows = rows;
        crumbleAt = Map.copyOf(out);
        return crumbleAt;
    }

    /** 風の吹く回廊のマス → 区切り。 */
    public static Map<BlockPos, String> gusts() {
        Map<BlockPos, String> m = gustAt;
        if (m != null) return m;
        AshShape.grid();
        Map<BlockPos, String> out = new HashMap<>();
        for (AshShape.Step st : AshShape.STEPS) if (st.gust()) out.put(AshLayout.pos(st.u(), st.y(), st.v()), st.segment());
        gustAt = Map.copyOf(out);
        return gustAt;
    }

    static long gustPhase(long now, String seg) {
        return Math.floorMod(now + seg.hashCode() * 41L, GUST_PERIOD);
    }

    public static boolean gustWarning(long now, String seg) {
        return gustPhase(now, seg) < GUST_WARN;
    }

    public static boolean gustBlowing(long now, String seg) {
        long t = gustPhase(now, seg);
        return t >= GUST_WARN && t < GUST_WARN + GUST_BLOW;
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level)) return;
        long now = level.getGameTime();
        boolean near = false;
        for (ServerPlayer p : level.players()) if (AshLayout.covers(p.getBlockX(), p.getBlockZ())) near = true;
        if (!near && CRUMBLING.isEmpty()) return;
        tickCrumble(level, now);
        if (near && now % RESTORE_EVERY == 0) restoreAll(level);
    }

    /** 乗られた列を崩す予約(試験からも呼ぶ)。予約したら true。 */
    public static boolean step(BlockPos under, long now) {
        Integer key = crumbles().get(under);
        if (key == null || CRUMBLING.containsKey(under)) return false;
        for (BlockPos p : crumbleRows.get(key)) CRUMBLING.put(p, new long[] {now + CRUMBLE_DELAY, now + CRUMBLE_DELAY + CRUMBLE_BACK});
        return true;
    }

    public static boolean crumbling(BlockPos p) {
        return CRUMBLING.containsKey(p);
    }

    /** 崩れの進み: 予約の時刻で崩し(ひびの粒と音)、戻る時刻で戻す。 */
    public static void tickCrumble(ServerLevel level, long now) {
        if (CRUMBLING.isEmpty()) return;
        BlockState cracked = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        List<BlockPos> done = new ArrayList<>();
        for (Map.Entry<BlockPos, long[]> e : CRUMBLING.entrySet()) {
            BlockPos p = e.getKey();
            long[] t = e.getValue();
            if (!level.isLoaded(p)) continue;
            if (now < t[0]) {
                if ((t[0] - now) % 4 == 0) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, cracked), p.getX() + 0.5, p.getY() + 1.0, p.getZ() + 0.5, 3, 0.3, 0.05, 0.3, 0.02);
            } else if (now < t[1]) {
                if (!level.getBlockState(p).isAir()) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, cracked), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.05);
                    level.playSound(null, p, SoundEvents.POLISHED_DEEPSLATE_BREAK, SoundSource.BLOCKS, 0.8F, 0.7F);
                }
            } else {
                level.setBlock(p, cracked, Block.UPDATE_CLIENTS);
                done.add(p);
            }
        }
        for (BlockPos p : done) CRUMBLING.remove(p);
    }

    /** 予約の無いのに崩れたままのマスを戻す(落ちた後や、作り直しの後)。 */
    static void restoreAll(ServerLevel level) {
        BlockState cracked = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        for (BlockPos p : crumbles().keySet())
            if (!CRUMBLING.containsKey(p) && level.isLoaded(p) && level.getBlockState(p).isAir()) level.setBlock(p, cracked, Block.UPDATE_CLIENTS);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.level().dimension() != ModDimensions.WORLD || p.isSpectator()) return;
        if (!AshLayout.covers(p.getBlockX(), p.getBlockZ())) return;
        long now = p.level().getGameTime();
        if (p.tickCount % 4 == 0) remember(p);
        check(p);
        if (p.onGround()) step(BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ()), now);
        gust(p, now);
    }

    /** 灰の風: 風の吹く回廊の上(足元か 1 マス隣)なら、知らせの間は灰が舞い、吹く間は輪の外へ押す。押したら true。 */
    public static boolean gust(ServerPlayer p, long now) {
        BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
        String seg = gusts().get(under);
        if (seg == null) for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (seg == null) seg = gusts().get(under.offset(d[0], 0, d[1]));
        if (seg == null) seg = gusts().get(under.below());
        if (seg == null) return false;
        ServerLevel level = p.serverLevel();
        if (gustWarning(now, seg)) {
            if (now % 5 == 0) level.sendParticles(ParticleTypes.WHITE_ASH, p.getX(), p.getY() + 1.0, p.getZ(), 20, 2.0, 1.0, 2.0, 0.05);
            if (gustPhase(now, seg) == 0) {
                p.displayClientMessage(Component.translatable("mmmo.sky_isles.gust_warn"), true);
                level.playSound(null, p.blockPosition(), SoundEvents.ELYTRA_FLYING, SoundSource.AMBIENT, 0.6F, 0.6F);
            }
            return false;
        }
        if (!gustBlowing(now, seg)) return false;
        Vec3 out = new Vec3(p.getX() - (AshLayout.CX + 0.5), 0, p.getZ() - (AshLayout.CZ + 0.5));
        if (out.lengthSqr() < 1e-4) return false;
        out = out.normalize().scale(p.isShiftKeyDown() ? GUST_SNEAK : GUST_PUSH);
        p.push(out.x, 0.0, out.z);
        p.hurtMarked = true;
        if (now % 3 == 0) level.sendParticles(ParticleTypes.ASH, p.getX(), p.getY() + 1.0, p.getZ(), 15, 1.5, 0.8, 1.5, 0.1);
        return true;
    }

    public static int remember(ServerPlayer p) {
        List<BlockPos> cps = checkpoints();
        for (int i = 0; i < cps.size(); i++) {
            BlockPos c = cps.get(i);
            int r = i == cps.size() - 1 ? AshShape.ARENA_R : 2;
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
        p.displayClientMessage(Component.translatable("mmmo.sky_isles.fell"), true);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 0.8F, 0.8F);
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
