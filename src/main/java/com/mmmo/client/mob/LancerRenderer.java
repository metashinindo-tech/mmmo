package com.mmmo.client.mob;

import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.kinds.KnightSteed;
import com.mmmo.mob.kinds.Lancers;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

/**
 * 首なしの槍騎士(灰の槍騎士・霧の葬送騎士・荒野の遍歴騎士)の描画。乗り手の模型の下に、馬(KnightSteed。世界には足さない、描くだけの物)を重ねる。
 * 馬は乗り手の場所・体の向き・速さを写す。乗り手の腰は動きの側で鞍の高さへ上げてある(tools/gen_mobs.py の RIDER_SEAT)。
 * 降りた後(灰の槍騎士の第二形態)と、死んで崩れ始めた後は馬を描かない。
 */
public class LancerRenderer<T extends MmmoMob & Lancers.Rider> extends MmmoMobRenderer<T> {

    /** 死に始めてから馬を消すまで(tick)。竿立ちの技の溜めと発動の長さ(tools/gen_mobs.py の MOVES の rear。馬を起こす度合いに使う)。 */
    public static final int DEATH_HIDE = 8, REAR_WINDUP = 20, REAR_ACTIVE = 6;

    private final Map<T, KnightSteed> steeds = new WeakHashMap<>();

    public LancerRenderer(EntityRendererProvider.Context ctx, String kind, float shadow) {
        super(ctx, kind, 1.0F, shadow);
    }

    @Override
    public void render(T e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (e.mounted() && !e.isInvisible() && !(e.isDeadOrDying() && e.deathTime > DEATH_HIDE)) {
            KnightSteed s = steeds.computeIfAbsent(e, k -> {
                KnightSteed made = com.mmmo.core.registry.ModEntityTypes.KNIGHT_STEED.get().create(e.level());
                return made;
            });
            if (s != null) {
                s.setPos(e.getX(), e.getY(), e.getZ());
                s.xo = e.xo;
                s.yo = e.yo;
                s.zo = e.zo;
                s.xOld = e.xOld;
                s.yOld = e.yOld;
                s.zOld = e.zOld;
                s.setYRot(e.yBodyRot);
                s.yRotO = e.yBodyRotO;
                if (s.tickCount != e.tickCount) {
                    s.tickCount = e.tickCount;
                    s.setLook(e.steedLook(), (float) (e.riderScale() * e.getScale()));   // 模型の倍 × 役目ごとの大きさの倍(MmmoMob.sizeScale)
                    // 技の長さは敵ごとの時間の倍(mob_moves)で伸びるので、溜めと発動の割合で見る
                    var timing = com.mmmo.mob.ai.MoveTimings.of(e.kindId(), "rear", new com.mmmo.mob.ai.MoveTiming(REAR_WINDUP, REAR_ACTIVE, REAR_WINDUP));
                    s.feed(e.gaitSpeed(), Lancers.rearAmount(e.actionName(), e.actionTick(), timing.windup(), timing.active()));
                }
                entityRenderDispatcher.getRenderer(s).render(s, Mth.rotLerp(partialTick, e.yBodyRotO, e.yBodyRot), partialTick, pose, buffers, light);
            }
        }
        super.render(e, yaw, partialTick, pose, buffers, light);
    }
}
