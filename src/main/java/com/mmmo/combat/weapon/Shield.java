package com.mmmo.combat.weapon;

import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import yesman.epicfight.skill.SkillContainer;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * 盾(騎士)。利き手でない手に持つバニラの盾 minecraft:shield(依頼者の決定 2026-11-13: 見た目と機能はバニラ。騎士に 1 つ渡し、無くした時は入り直すと戻る)。
 * 防ぐのは Epic Fight のガード(R)。右クリックはスキル発動のまま。マナの消費を減らす独自の効き目は廃止。
 */
public final class Shield {

    private Shield() {}

    /** 騎士が、利き手でない手に盾を持っているか。 */
    public static boolean has(ServerPlayer player) {
        return player.getOffhandItem().is(Items.SHIELD) && ClassDefs.KNIGHT.equals(Progression.get(player).classId());
    }

    /** ガードの最中か(Epic Fight の GUARD の枠が有効)。 */
    public static boolean guarding(ServerPlayerPatch patch) {
        SkillContainer guard = patch.getPlayerSkills().getSkillContainerFor(SkillSlots.GUARD);
        return guard != null && guard.isActivated();
    }

}
