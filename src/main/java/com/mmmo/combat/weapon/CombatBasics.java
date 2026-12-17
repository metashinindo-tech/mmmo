package com.mmmo.combat.weapon;

import com.mmmo.Mmmo;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import yesman.epicfight.network.EpicFightNetworkManager;
import yesman.epicfight.registry.entries.EpicFightSkills;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.SkillContainer;
import yesman.epicfight.skill.SkillSlot;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * 全員が最初から持つ戦闘の基本(回避・ガード・パリィ)。Epic Fight のスキルを、本を使わずに付ける。
 * 回避 = ステップ(短い無敵つきの踏み込み。私の判断でロールではなくステップ。動きは本作の物: MmmoCombatSkills)。ガード = パリィ付きガード(構えた直後だけパリィになる)。
 * 消費は Epic Fight のスタミナ = 統合したマナ(combat/mana)。
 * 復活や入り直しで外れても、少し後に付け直す(CHECK_INTERVAL ごとに見るだけなので軽い)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class CombatBasics {

    /** 付いているかを見る間隔(tick)。 */
    private static final int CHECK_INTERVAL = 20;

    private CombatBasics() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % CHECK_INTERVAL == 5) ensure(player);
    }

    /** 回避とガードが付いていなければ付ける。付けた数を返す。Epic Fight の体が無ければ 0。 */
    public static int ensure(ServerPlayer player) {
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch == null) return 0;
        return give(player, patch, SkillSlots.DODGE, MmmoCombatSkills.STEP.get()) + give(player, patch, SkillSlots.GUARD, EpicFightSkills.PARRYING.get());
    }

    private static int give(ServerPlayer player, ServerPlayerPatch patch, SkillSlot slot, Skill skill) {
        SkillContainer container = patch.getPlayerSkills().getSkillContainerFor(slot);
        if (container == null || container.getSkill() == skill || !container.setSkill(skill)) return 0;
        if (skill.getCategory().learnable()) patch.getPlayerSkills().addLearnedSkill(skill);
        if (player.connection != null) {
            EpicFightNetworkManager.sendToPlayer(container.createSyncPacketToLocalPlayer(), player);
            EpicFightNetworkManager.sendToAllPlayerTrackingThisEntity(container.createSyncPacketToRemotePlayer(), player);
        }
        Mmmo.LOGGER.info("戦闘の基本スキルを付与: {} に {}", player.getGameProfile().getName(), skill.getRegistryName());
        return 1;
    }
}
