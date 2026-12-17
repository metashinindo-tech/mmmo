package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** 砦の破壊モードを切り替えるキー(既定 H。依頼者の決定 2026-11-24。判定はサーバーの world/FortBuild)。 */
public final class FortBuildKey {

    public static final KeyMapping TOGGLE = new KeyMapping("key.mmmo.fort_build", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, SkillKeys.CATEGORY);

    private FortBuildKey() {}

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
                if (mc.player != null && mc.screen == null) PacketDistributor.sendToServer(new com.mmmo.world.FortBuildPayload(true));
            }
        }
    }
}
