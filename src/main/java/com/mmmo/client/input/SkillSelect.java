package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mmmo.client.ClientSkillState;
import com.mmmo.skill.SkillRunner;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * スキル発動のキー(CombatInput.HEAVY。既定は右クリック)で出す枠の選択(依頼者の決定 2026-11-12)。
 * スキル変更のキー(既定 X)で、選ぶ枠を 1 → 2 → 3 → 4 → 1 と、スキルの入っている枠だけ順に切り替える。選択はクライアントだけ(保存しない)。
 */
public final class SkillSelect {

    public static final KeyMapping CYCLE = new KeyMapping("key.mmmo.skill_cycle", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, SkillKeys.CATEGORY);

    private static int selected;

    private SkillSelect() {}

    /** 今選んでいる枠(0〜3)。 */
    public static int selected() {
        return selected;
    }

    /** 次のスキルの入っている枠へ(どれも空なら変えない)。 */
    public static void cycle() {
        List<String> skills = ClientSkillState.get().skills();
        for (int k = 1; k <= SkillRunner.ULTIMATE_SLOT; k++) {
            int i = (selected + k) % SkillRunner.ULTIMATE_SLOT;
            if (i < skills.size() && !skills.get(i).isEmpty()) {
                selected = i;
                return;
            }
        }
    }

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void onRegister(RegisterKeyMappingsEvent event) {
            event.register(CYCLE);
        }
    }

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
    public static final class Input {
        private Input() {}

        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            while (CYCLE.consumeClick()) if (mc.player != null && mc.screen == null) cycle();
        }
    }
}
