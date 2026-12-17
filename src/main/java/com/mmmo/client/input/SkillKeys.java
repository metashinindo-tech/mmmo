package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.UseSkillPayload;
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

/** スキル 1〜4 と必殺技のキー(既定 1〜4 と Q)。押したら合図を送るだけ。判定はサーバー(SkillRunner)。 */
public final class SkillKeys {

    public static final String CATEGORY = "key.categories.mmmo";

    public static final KeyMapping[] KEYS = new KeyMapping[SkillRunner.SLOTS];

    static {
        for (int i = 0; i < SkillRunner.ULTIMATE_SLOT; i++)
            KEYS[i] = new KeyMapping("key.mmmo.skill" + (i + 1), KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_1 + i, CATEGORY);
        KEYS[SkillRunner.ULTIMATE_SLOT] = new KeyMapping(com.mmmo.desaria.Desarias.ON ? "key.mmmo.ultimate" : "key.mmmo.ougi",   // 名前を変えて、前に保存した Q の割り当てを引き継がない(2026-12-08)
                KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, com.mmmo.desaria.Desarias.ON ? GLFW.GLFW_KEY_Q : GLFW.GLFW_KEY_B, CATEGORY);   // 奥義は B(2026-12-08)
    }

    private SkillKeys() {}

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void onRegister(RegisterKeyMappingsEvent event) {
            for (KeyMapping k : KEYS) event.register(k);
        }
    }

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
    public static final class Input {
        private Input() {}

        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            for (int i = 0; i < KEYS.length; i++) {
                if (i == SkillRunner.ULTIMATE_SLOT && com.mmmo.desaria.Desarias.ON) continue;   // Q はデザリア専用(押した長さを見る。DesariaKey。2026-11-19)
                while (KEYS[i].consumeClick()) {
                    if (mc.player != null && mc.screen == null && mc.getConnection() != null) {
                        ThirdPersonAim.beforeSkill();
                        PacketDistributor.sendToServer(new UseSkillPayload(i));
                    }
                }
            }
        }
    }
}
