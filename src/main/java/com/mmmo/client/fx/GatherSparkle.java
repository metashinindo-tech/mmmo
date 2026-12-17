package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.craft.GatherNodeBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 採集ポイントの光の粒(依頼者の指示 2026-11-17: 20 マス以内に入ったら分かる)。
 * SCAN_EVERY ごとに周り(横 RANGE・縦 HEIGHT)の採集ポイントを探して覚え、SPARK_EVERY ごとに採れる物(取り尽くしていない物)の上へ粒を出す。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class GatherSparkle {

    public static final int RANGE = 20, HEIGHT = 10, SCAN_EVERY = 40, SPARK_EVERY = 8;
    /** 素材の勘(パッシブ。2026-12-07): この範囲の採集ポイントをミニマップに出す。パッシブの名(gen_passives が付ける番号)と範囲は JSON と揃える(PassiveTuneGameTests で見る)。 */
    public static final String SENSE_PASSIVE = "normal_103";
    public static final int SENSE_RANGE = 32;

    private static final List<BlockPos> NODES = new ArrayList<>();
    private static int ticks;

    private GatherSparkle() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        ticks++;
        BlockPos at = mc.player.blockPosition();
        if (ticks % SCAN_EVERY == 0) {
            NODES.clear();
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            int range = sensing() ? SENSE_RANGE : RANGE;
            for (int dx = -range; dx <= range; dx++) for (int dz = -range; dz <= range; dz++) {
                if (dx * dx + dz * dz > range * range) continue;
                for (int dy = -HEIGHT; dy <= HEIGHT; dy++) {
                    p.set(at.getX() + dx, at.getY() + dy, at.getZ() + dz);
                    if (mc.level.getBlockState(p).getBlock() instanceof GatherNodeBlock) NODES.add(p.immutable());
                }
            }
        }
        if (ticks % SPARK_EVERY != 0) return;
        for (BlockPos n : NODES) {
            if (n.distSqr(at) > (double) RANGE * RANGE) continue;
            BlockState s = mc.level.getBlockState(n);
            if (!(s.getBlock() instanceof GatherNodeBlock) || s.getValue(GatherNodeBlock.DEPLETED)) continue;
            double x = n.getX() + 0.2 + mc.level.random.nextDouble() * 0.6, z = n.getZ() + 0.2 + mc.level.random.nextDouble() * 0.6;
            mc.level.addParticle(ParticleTypes.END_ROD, x, n.getY() + 0.9 + mc.level.random.nextDouble() * 0.4, z, 0, 0.02, 0);
        }
    }

    /** 素材の勘を付けているか。 */
    public static boolean sensing() {
        return com.mmmo.client.ClientPassives.get().equipped().contains(SENSE_PASSIVE);
    }

    /** ミニマップに出す採集ポイント(素材の勘を付けている時の、範囲の中の取り尽くしていない物)。 */
    public static List<BlockPos> sensed() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !sensing()) return List.of();
        List<BlockPos> out = new ArrayList<>();
        BlockPos at = mc.player.blockPosition();
        for (BlockPos n : NODES) {
            if (n.distSqr(at) > (double) SENSE_RANGE * SENSE_RANGE) continue;
            BlockState s = mc.level.getBlockState(n);
            if (s.getBlock() instanceof GatherNodeBlock && !s.getValue(GatherNodeBlock.DEPLETED)) out.add(n);
        }
        return out;
    }
}
