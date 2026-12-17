package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.menu.MenuScreen;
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

/** 本作のメニューを開くキー(状態 C・依頼 J・地図 M・仲間 P)。 */
public final class MenuKeys {

    public static final KeyMapping STATUS = new KeyMapping("key.mmmo.menu_status", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, SkillKeys.CATEGORY);
    public static final KeyMapping QUESTS = new KeyMapping("key.mmmo.menu_quests", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, SkillKeys.CATEGORY);
    public static final KeyMapping MAP = new KeyMapping("key.mmmo.menu_map", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, SkillKeys.CATEGORY);
    /** クランの頁は、既定では割り当てなし(メニューのタブから開く。操作設定で割り当てられる)。 */
    public static final KeyMapping CLAN = new KeyMapping("key.mmmo.menu_clan", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), SkillKeys.CATEGORY);
    /** デザリアの頁も、既定では割り当てなし。 */
    public static final KeyMapping DESARIA = new KeyMapping("key.mmmo.menu_desaria", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), SkillKeys.CATEGORY);
    /** スキルの頁も、既定では割り当てなし。 */
    public static final KeyMapping SKILLS = new KeyMapping("key.mmmo.menu_skills", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), SkillKeys.CATEGORY);
    public static final KeyMapping PARTY = new KeyMapping("key.mmmo.menu_party", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, SkillKeys.CATEGORY);

    private MenuKeys() {}

    public static KeyMapping of(MenuScreen.Tab tab) {
        return switch (tab) {
            case STATUS -> STATUS;
            case SKILLS -> SKILLS;
            case QUESTS -> QUESTS;
            case MAP -> MAP;
            case PARTY -> PARTY;
            case CLAN -> CLAN;
            case DESARIA -> DESARIA;
        };
    }

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void onRegister(RegisterKeyMappingsEvent event) {
            for (MenuScreen.Tab t : MenuScreen.Tab.values()) {
                // デザリアを止めている間は、キーの設定にその頁のキーを出さない(頁が無い。2026-12-09)
                if (t == MenuScreen.Tab.DESARIA && !com.mmmo.desaria.Desarias.ON) continue;
                event.register(of(t));
            }
        }
    }

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
    public static final class Input {
        private Input() {}

        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            for (MenuScreen.Tab t : MenuScreen.Tab.values()) {
                while (of(t).consumeClick()) {
                    if (mc.player != null && mc.screen == null) mc.setScreen(new MenuScreen(t));
                }
            }
        }
    }
}
