package com.mmmo.client.mount;

import com.mmmo.Mmmo;
import com.mmmo.mount.WyvernEntity;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

/** 騎乗用のワイバーンに乗っている間: 跳ぶキー = 飛び立つ・昇る、攻撃のキー = ダッシュ(WyvernEntity.setControls)。攻撃はしない(移動専用)。三人称のカメラを離す。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class WyvernInput {

    /** 三人称の時のカメラの距離(ブロック。翼を広げると 10 ブロックあるので、バニラの 4 では近すぎる。私の判断)。 */
    private static final float CAMERA = 9F;

    private WyvernInput() {}

    @SubscribeEvent
    public static void onCamera(CalculateDetachedCameraDistanceEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() instanceof WyvernEntity) event.setDistance(Math.max(event.getDistance(), CAMERA));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isAttack() || mc.player == null || !(mc.player.getVehicle() instanceof WyvernEntity)) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() instanceof WyvernEntity w)
            w.setControls(mc.screen == null && mc.options.keyJump.isDown(), mc.screen == null && MountInput.attackHeld(mc));
    }
}
