package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.desaria.DesariaActionPayload;
import com.mmmo.desaria.morph.MorphKind;
import com.mmmo.desaria.morph.MorphPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 変身型デザリアの見た目と入力(クライアント)。変身している人は、その人の姿の代わりにバニラの獣(MorphKind.look)を描く。
 * 自分が変身している間は、一人称の手を描かず、左クリックを獣の攻撃の合図(DesariaActionPayload.MORPH_ATTACK)に変える。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class MorphRender {

    private record Info(MorphKind kind, int color, boolean giant) {}

    private static final Map<Integer, Info> MORPHED = new HashMap<>();
    /** 描くための獣(世界には足さない)。実体の番号ごと。 */
    private static final Map<Integer, LivingEntity> LOOKS = new HashMap<>();

    private MorphRender() {}

    public static void set(MorphPayload payload) {
        MorphKind[] kinds = MorphKind.values();
        boolean giant = payload.kind() >= MorphPayload.GIANT;
        int k = payload.kind() % MorphPayload.GIANT;
        if (payload.kind() < 0 || k >= kinds.length) {
            MORPHED.remove(payload.entity());
            LOOKS.remove(payload.entity());
        } else {
            MORPHED.put(payload.entity(), new Info(kinds[k], payload.color(), giant));
            LOOKS.remove(payload.entity());
        }
    }

    /** サーバーの合図で獣の技の動きを始める(作り直した獣だけ)。 */
    public static void anim(com.mmmo.desaria.morph.MorphAnimPayload payload) {
        if (LOOKS.get(payload.entity()) instanceof com.mmmo.desaria.morph.MorphBeast mb) mb.play(payload.move());
    }

    /** 自分が変身しているか。 */
    public static boolean selfMorphed() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && MORPHED.containsKey(mc.player.getId());
    }

    /** 作り直した獣の見た目(GeckoLib)。無い獣はバニラの姿を借りる(作り直しが済んだ物から足す)。 */
    private static net.minecraft.world.entity.EntityType<?> lookType(com.mmmo.desaria.morph.MorphKind kind) {
        return switch (kind) {
            case WOLF -> com.mmmo.core.registry.ModEntityTypes.MORPH_WOLF.get();
            case APE -> com.mmmo.core.registry.ModEntityTypes.MORPH_APE.get();
            case SPIDER -> com.mmmo.core.registry.ModEntityTypes.MORPH_SPIDER.get();
            case RAVAGER -> com.mmmo.core.registry.ModEntityTypes.MORPH_RAVAGER.get();
        };
    }

    private static LivingEntity look(Player p, Info info) {
        LivingEntity e = LOOKS.get(p.getId());
        net.minecraft.world.entity.EntityType<?> type = lookType(info.kind());
        if (e == null || e.getType() != type) {
            Entity made = type.create(p.level());
            if (made instanceof com.mmmo.desaria.morph.MorphBeast mb) mb.setKind(info.kind());
            if (!(made instanceof LivingEntity le)) return null;
            e = le;
            LOOKS.put(p.getId(), e);
        }
        return e;
    }

    /** 持ち主の動きを獣へ写す。 */
    private static void copy(Player p, LivingEntity e) {
        e.setPos(p.getX(), p.getY(), p.getZ());
        e.xo = p.xo;
        e.yo = p.yo;
        e.zo = p.zo;
        e.xOld = p.xOld;
        e.yOld = p.yOld;
        e.zOld = p.zOld;
        e.setYRot(p.getYRot());
        e.yRotO = p.yRotO;
        e.setXRot(p.getXRot());
        e.xRotO = p.xRotO;
        e.yBodyRot = p.yBodyRot;
        e.yBodyRotO = p.yBodyRotO;
        e.yHeadRot = p.yHeadRot;
        e.yHeadRotO = p.yHeadRotO;
        e.setOnGround(p.onGround());
        e.tickCount = p.tickCount;
        e.hurtTime = p.hurtTime;
        e.setInvisible(p.isInvisible());
        if (e instanceof com.mmmo.desaria.morph.MorphBeast mb) {
            double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
            mb.feedSpeed(Math.sqrt(dx * dx + dz * dz) * 20);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        Player p = event.getEntity();
        Info info = MORPHED.get(p.getId());
        if (info == null) return;
        event.setCanceled(true);
        LivingEntity e = look(p, info);
        if (e == null) return;
        copy(p, e);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        if (e instanceof com.mmmo.desaria.morph.MorphBeast mb) mb.setColor(info.color());
        // 作り直した獣は模型が実際の大きさ(倍率 1)。バニラの姿は kind.size で大きくする
        float base = e instanceof com.mmmo.desaria.morph.MorphBeast ? 1F : info.kind().size;
        float size = base * (info.giant() ? com.mmmo.desaria.FinalSkill.MORPH_SIZE : 1F);
        pose.scale(size, size, size);
        float yaw = net.minecraft.util.Mth.rotLerp(event.getPartialTick(), p.yRotO, p.getYRot());
        Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e).render(e, yaw, event.getPartialTick(), pose, event.getMultiBufferSource(), event.getPackedLight());
        pose.popPose();
    }

    /** 一人称の手は描かない(獣の姿)。 */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (selfMorphed()) event.setCanceled(true);
    }

    /** 左クリック = 獣の攻撃。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttackKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || event.getHand() != InteractionHand.MAIN_HAND || !selfMorphed()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new DesariaActionPayload(DesariaActionPayload.MORPH_ATTACK, 0, ""));
    }

    /** 獣の歩きの動きを持ち主の歩きに合わせる。居なくなった人の物は捨てる。 */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            MORPHED.clear();
            LOOKS.clear();
            return;
        }
        for (Iterator<Map.Entry<Integer, LivingEntity>> it = LOOKS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, LivingEntity> en = it.next();
            if (!(mc.level.getEntity(en.getKey()) instanceof Player p) || !MORPHED.containsKey(en.getKey())) {
                it.remove();
                continue;
            }
            en.getValue().walkAnimation.update(p.walkAnimation.speed(), 1.0F);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        MORPHED.clear();
        LOOKS.clear();
    }
}
