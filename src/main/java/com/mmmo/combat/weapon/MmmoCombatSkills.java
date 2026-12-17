package com.mmmo.combat.weapon;

import com.mmmo.Mmmo;
import com.mmmo.combat.motion.Motions;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import yesman.epicfight.registry.EpicFightRegistries;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.dodge.DodgeSkill;

/**
 * 本作の戦闘の基本のうち、Epic Fight のスキルを作り直した物(依頼者の決定 2026-11-11: Epic Fight の動きを変えて使う)。
 * 回避 mmmo:step = Epic Fight の step と同じ仕組みで、動きだけ本作の物(tools/gen_player_motions.py)。消費は data/mmmo/skill_parameters/step.json。
 * ガードとパリィは Epic Fight の parrying のまま、動きを武器型(WeaponTypes)で差し替える。
 * 動きは Epic Fight が MOD の組み立ての時に登録するので、スキルの登録の時には引ける。
 */
public final class MmmoCombatSkills {

    public static final DeferredRegister<Skill> SKILLS = DeferredRegister.create(EpicFightRegistries.Keys.SKILL, Mmmo.MOD_ID);

    /** 前(と横)へ踏み込む動き、後ろへ下がる動き。Epic Fight の DodgeSkill は入力が後ろなら 2 つ目を使う。 */
    public static final String STEP_FORWARD = "biped/skill/step_forward";
    public static final String STEP_BACKWARD = "biped/skill/step_backward";

    public static final DeferredHolder<Skill, DodgeSkill> STEP = SKILLS.register("step",
            key -> DodgeSkill.createDodgeBuilder(Step::new).setAnimations(Motions.get(STEP_FORWARD), Motions.get(STEP_BACKWARD)).build(key));

    private MmmoCombatSkills() {}

    /** 回避。使った時にデザリアへ知らせる(行動の集計と、回避がきっかけの効果)。動きと消費は Epic Fight の DodgeSkill のまま。 */
    public static class Step extends DodgeSkill {
        public Step(DodgeSkill.Builder<?> builder) {
            super(builder);
        }

        @Override
        public void executeOnServer(yesman.epicfight.skill.SkillContainer container, net.minecraft.nbt.CompoundTag args) {
            // 領域型の一撃の陣の代償: 持ち主は陣の中で回避できない
            if (container.getExecutor().getOriginal() instanceof net.minecraft.server.level.ServerPlayer p && com.mmmo.desaria.Domain.noDodge(p)) {
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.desaria.field.no_dodge"), true);
                return;
            }
            // 鉄の誓い(スキルボード): 回避の代わりに短いガード
            if (container.getExecutor().getOriginal() instanceof net.minecraft.server.level.ServerPlayer ip && com.mmmo.skillboard.Keystones.replaceDodge(ip)) return;
            super.executeOnServer(container, args);
            if (container.getExecutor().getOriginal() instanceof net.minecraft.server.level.ServerPlayer player) com.mmmo.desaria.Desarias.onDodge(player);
        }
    }
}
