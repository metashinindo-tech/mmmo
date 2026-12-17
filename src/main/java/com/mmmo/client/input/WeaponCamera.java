package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.config.ClientConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * 武器を持つ間だけ自動で三人称(依頼者の指示 2026-11-15「武器を持ったときだけ自動で三人称視点に。切り替え可能な設定」)。
 * 設定 autoThirdPerson(既定 入)。キー(既定 F6)と MOD の設定の画面で切り替える。
 * 一人称で武器を持つと三人称(後ろから)へ、武器を離すと一人称へ戻す。武器を持ったまま自分で視点を変えたら、その間は戻さない。
 */
public final class WeaponCamera {

    public static final KeyMapping TOGGLE = new KeyMapping("key.mmmo.weapon_camera", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F6, SkillKeys.CATEGORY);

    /** 前の tick に武器を持っていたか。 */
    private static boolean wasHolding;
    /** この仕組みが一人称から三人称へ変えたか(戻すのは変えた時だけ)。 */
    private static boolean switched;

    private WeaponCamera() {}

    public static void toggle(Minecraft mc) {
        boolean on = !ClientConfig.AUTO_THIRD_PERSON.get();
        ClientConfig.AUTO_THIRD_PERSON.set(on);
        ClientConfig.AUTO_THIRD_PERSON.save();
        if (!on) restore(mc);
        else wasHolding = false;   // 入れた時に武器を持っていれば、次の tick で三人称へ
        if (mc.player != null) mc.player.displayClientMessage(Component.translatable(on ? "mmmo.weapon_camera.on" : "mmmo.weapon_camera.off"), true);
    }

    private static void restore(Minecraft mc) {
        if (switched && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(CameraType.FIRST_PERSON);
        switched = false;
    }

    static void tick(Minecraft mc) {
        if (mc.player == null) {
            wasHolding = false;
            switched = false;
            return;
        }
        if (!ClientConfig.AUTO_THIRD_PERSON.get()) return;
        boolean holding = mc.player.getMainHandItem().getItem() instanceof WeaponItem && !mc.player.isSpectator();
        CameraType cam = mc.options.getCameraType();
        if (holding && !wasHolding && cam == CameraType.FIRST_PERSON) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            switched = true;
        } else if (holding && switched && cam != CameraType.THIRD_PERSON_BACK) {
            switched = false;   // 武器を持ったまま自分で視点を変えた
        } else if (!holding && wasHolding) {
            restore(mc);
        }
        wasHolding = holding;
    }

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void onRegister(RegisterKeyMappingsEvent event) {
            event.register(TOGGLE);
        }
    }

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
    public static final class Input {
        private Input() {}

        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            while (TOGGLE.consumeClick()) {
                if (mc.player != null && mc.screen == null) toggle(mc);
            }
            tick(mc);
        }
    }
}
