package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;

/**
 * 自分だけが拾える落とし物を光らせる(依頼者の指示 2026-11-23。クライアントのみ)。
 * 縁取りの光(Minecraft.shouldEntityAppearGlowing を mixin で足す)と、上へ昇る金色の粒の柱、短い金の光の柱(2026-11-24)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class OwnDropGlow {
    /** 覚えておく長さ(tick。落とし物が消える 5 分)。粒を出す間隔(tick)と柱の高さ(ブロック)。 */
    static final int KEEP = 6000, EVERY = 3;
    static final double PILLAR = 1.6;
    private static final Vector3f GOLD = new Vector3f(1.0F, 0.82F, 0.25F);
    /** 実体の番号 → 届いた時刻(tick)。見えたら負の値にする。 */
    private static final Map<Integer, Integer> IDS = new HashMap<>();
    private static int ticks;

    private OwnDropGlow() {}

    public static void add(int id) {
        IDS.put(id, ticks);
    }

    /** 光らせる落とし物か(mixin から)。 */
    public static boolean glows(Entity e) {
        return e instanceof ItemEntity && IDS.containsKey(e.getId());
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (mc.level == null) {
            IDS.clear();
            return;
        }
        for (Iterator<Map.Entry<Integer, Integer>> it = IDS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Integer> e = it.next();
            Entity ent = mc.level.getEntity(e.getKey());
            boolean seen = e.getValue() < 0;
            if (ent instanceof ItemEntity item && item.isAlive()) {
                if (!seen) e.setValue(-1 - ticks);
                if (ticks % EVERY == 0) {
                    double y = item.getY() + 0.2 + mc.level.random.nextDouble() * PILLAR;
                    mc.level.addParticle(new DustParticleOptions(GOLD, 0.9F), item.getX(), y, item.getZ(), 0, 0.02, 0);
                    if (ticks % (EVERY * 4) == 0) mc.level.addParticle(ParticleTypes.END_ROD, item.getX(), item.getY() + 0.3, item.getZ(), 0, 0.06, 0);
                }
            } else if (seen || ticks - e.getValue() > KEEP) {
                it.remove();
            }
        }
    }

    /** 短い光の柱(依頼者の指示 2026-11-24「自分の分の落とし物を光らせて分かりやすく」: 縁取りと粒に足す)。金・高さ BEAM_H・細い。 */
    static final int BEAM_COLOR = 0xFFF0C850, BEAM_H = 4;
    static final float BEAM_R = 0.1F;

    @SubscribeEvent
    public static void onRender(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || IDS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        net.minecraft.world.phys.Vec3 c = event.getCamera().getPosition();
        com.mojang.blaze3d.vertex.PoseStack pose = event.getPoseStack();
        net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (int id : IDS.keySet()) {
            if (!(mc.level.getEntity(id) instanceof ItemEntity item) || !item.isAlive()) continue;
            double x = net.minecraft.util.Mth.lerp(pt, item.xo, item.getX()), y = net.minecraft.util.Mth.lerp(pt, item.yo, item.getY()), z = net.minecraft.util.Mth.lerp(pt, item.zo, item.getZ());
            pose.pushPose();
            pose.translate(x - 0.5 - c.x, y - c.y, z - 0.5 - c.z);
            net.minecraft.client.renderer.blockentity.BeaconRenderer.renderBeaconBeam(pose, buffers, net.minecraft.client.renderer.blockentity.BeaconRenderer.BEAM_LOCATION, pt, 1F,
                    mc.level.getGameTime(), 0, BEAM_H, BEAM_COLOR, BEAM_R, BEAM_R * 2.2F);
            pose.popPose();
        }
        buffers.endBatch();
    }
}
