package com.mmmo.client.mount;

import com.mmmo.Mmmo;
import com.mmmo.mount.MountEntity;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;

/** 自分の馬に乗っている間は、攻撃ボタンを押している間ダッシュ(依頼者の指示 2026-11-15。動かしている側で速さを上げる。MountEntity.setDashHeld)。攻撃はしない。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class MountInput {

    private MountInput() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isAttack() || mc.player == null || !(mc.player.getVehicle() instanceof MountEntity m)) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() instanceof MountEntity m) m.setDashHeld(mc.screen == null && attackHeld(mc));
    }

    /**
     * 攻撃のキーが押されているか(依頼者の指示 2026-11-17「ダッシュのキーが反応しづらい」)。Epic Fight が攻撃のキーの状態を戻すことがあるので、
     * キーの割り当て(マウスのボタンかキー)を、ウィンドウの今の状態から直に読む。
     */
    static boolean attackHeld(Minecraft mc) {
        if (mc.options.keyAttack.isDown()) return true;
        var key = mc.options.keyAttack.getKey();
        long window = mc.getWindow().getWindow();
        return switch (key.getType()) {
            case MOUSE -> org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, key.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            case KEYSYM -> com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, key.getValue());
            default -> false;
        };
    }
}
