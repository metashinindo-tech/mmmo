package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.skill.fx.StuckBladePayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.client.renderer.MultiBufferSource;

/**
 * 投刃士の刺さった刃(2026-11-25)。刺さった敵の体の横から、短剣が体へ斜めに刺さった形で描く(体の向きについて回る)。
 * 高さ(体の 45〜80%)と脇腹のどちらか・前後の向きは種から決める。抜けた合図か、時間切れで消える。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class StuckBlades {

    /** 刃の大きさ、体の縁から外へ出す中心の距離(2026-11-25: 体に埋まらないよう 0.05 → 0.3)、刺さる傾き(度)。 */
    public static final float SIZE = 1.2F, OUT = 0.3F, TILT = 30F;
    /** 刺さる所: 体の左右の脇腹(向きから ±90 度)の前後 SPREAD 度の内(2026-11-25: 前は体の周りのどこでもで、細長い敵では体の中に埋まって見えなかった)。 */
    public static final float SPREAD = 35F;

    private record Stuck(int owner, int seed, long until) {}

    private static final Map<Integer, List<Stuck>> STUCK = new HashMap<>();
    private static ItemStack blade;

    private StuckBlades() {}

    public static void receive(StuckBladePayload p) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        List<Stuck> list = STUCK.computeIfAbsent(p.entity(), k -> new ArrayList<>());
        list.removeIf(s -> s.owner == p.owner());
        if (p.add()) list.add(new Stuck(p.owner(), p.seed(), level.getGameTime() + p.ticks()));
        if (list.isEmpty()) STUCK.remove(p.entity());
    }

    /** 刺さっている刃の数(確認用)。 */
    public static int count(int entity) {
        List<Stuck> l = STUCK.get(entity);
        return l == null ? 0 : l.size();
    }

    /**
     * 刺さった敵の体に描く(2026-11-25: 前は半透明のブロックの後の段で描いていたが、その段で描いた品は画面に出ていなかった。
     * 本作の敵は MmmoMobRenderer の描画の後に、ほかの生き物は RenderLivingEvent.Post で呼ぶ)。pose は敵の足元。
     */
    public static void renderOn(LivingEntity e, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        List<Stuck> list = STUCK.get(e.getId());
        if (list == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        list.removeIf(s -> now >= s.until);
        if (list.isEmpty() || e.isRemoved() || e.deathTime > 0) {
            STUCK.remove(e.getId());
            return;
        }
        if (blade == null) blade = new ItemStack(ModItems.DAGGER.get());
        float body = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot);
        for (Stuck s : list) {
            float around = ((s.seed & 1) == 0 ? 90F : 270F) + (((s.seed >> 1) & 0x7F) / 127F - 0.5F) * 2F * SPREAD;
            float h = 0.45F + ((s.seed >> 8) & 0xFF) / 255F * 0.35F;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-body + around));
            pose.translate(0, e.getBbHeight() * h, e.getBbWidth() * 0.5F + OUT);
            // 刃先を体の中(-Z)へ向け、TILT 度だけ下へ傾ける。短剣の模型は FIXED の向きで刃先が (-1, 1, 0) の向き
            //(models/item/dagger.json の fixed は z 90 度、模型は柄 (0, 0) → 刃先 (1, 1))。後に書いた回転から先に掛かる: Z 45 → Y -90 → X -TILT
            pose.mulPose(Axis.XP.rotationDegrees(-TILT));
            pose.mulPose(Axis.YP.rotationDegrees(-90F));
            pose.mulPose(Axis.ZP.rotationDegrees(45F));
            pose.scale(SIZE, SIZE, SIZE);
            mc.getItemRenderer().renderStatic(blade, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, e.getId());
            pose.popPose();
        }
    }

    /** 本作の敵でない生き物(プレイヤーなど)。 */
    @SubscribeEvent
    public static void onRenderLiving(net.neoforged.neoforge.client.event.RenderLivingEvent.Post<?, ?> event) {
        if (STUCK.isEmpty() || event.getEntity() instanceof com.mmmo.mob.MmmoMob) return;
        renderOn(event.getEntity(), event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
    }

    /** 消えた敵の分を捨てる(描かれない間に残らないように)。 */
    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (STUCK.isEmpty()) return;
        if (mc.level == null) {
            STUCK.clear();
            return;
        }
        long now = mc.level.getGameTime();
        STUCK.entrySet().removeIf(en -> {
            en.getValue().removeIf(s -> now >= s.until);
            return en.getValue().isEmpty() || mc.level.getEntity(en.getKey()) == null;
        });
    }
}
