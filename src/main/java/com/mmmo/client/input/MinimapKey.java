package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mmmo.core.config.ClientConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** ミニマップの表示を切り替えるキー(既定 N)。設定 minimap を書き換える。 */
public final class MinimapKey {

    public static final KeyMapping TOGGLE = new KeyMapping("key.mmmo.minimap", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, SkillKeys.CATEGORY);

    private MinimapKey() {}

    public static void toggle() {
        ClientConfig.MINIMAP.set(!ClientConfig.MINIMAP.get());
        ClientConfig.MINIMAP.save();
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
                if (mc.player != null && mc.screen == null) toggle();
            }
        }
    }
}
