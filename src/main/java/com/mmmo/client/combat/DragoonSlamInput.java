package com.mmmo.client.combat;

import com.mmmo.Mmmo;
import com.mmmo.skill.DragoonSlamPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import yesman.epicfight.registry.entries.EpicFightSkillDataKeys;
import yesman.epicfight.registry.entries.EpicFightSkills;
import yesman.epicfight.skill.SkillContainer;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;

/**
 * 竜翼の叩きつけの入力(skill/DragoonWing。2026-12-17 直し: 二段ジャンプの後に叩きつけへ派生しなかった)。
 * Epic Fight は落ちている間(FALL)の通常攻撃を手元で止めるので、攻撃の釦を押した時、二段ジャンプの後の空中なら合図を送る。
 * 押した釦は生の入力で見る(Epic Fight が攻撃の釦を離した扱いにするため)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class DragoonSlamInput {

    private DragoonSlamInput() {}

    @SubscribeEvent
    public static void onMouse(InputEvent.MouseButton.Pre event) {
        if (event.getAction() == GLFW.GLFW_PRESS && Minecraft.getInstance().options.keyAttack.matchesMouse(event.getButton())) press();
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS && Minecraft.getInstance().options.keyAttack.matches(event.getKey(), event.getScanCode())) press();
    }

    private static void press() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.screen != null || mc.getConnection() == null || p.onGround()) return;
        LocalPlayerPatch patch = EpicFightCapabilities.getEntityPatch(p, LocalPlayerPatch.class);
        if (patch == null) return;
        SkillContainer c = patch.getSkill(SkillSlots.MOVER);
        if (c == null || c.getSkill() != EpicFightSkills.PHANTOM_ASCENT.get()) return;
        if (!c.getDataManager().getDataValueOptional(EpicFightSkillDataKeys.PROTECT_NEXT_FALL).orElse(false)) return;
        PacketDistributor.sendToServer(new DragoonSlamPayload());
    }
}
