package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.passive.Passives;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SupportSkills;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 補助のアクティブスキル(痺れの咆哮・多重障壁・歌 4 つ)と、剣舞・器用貧乏(レアのパッシブ)。依頼者の指示 2026-11-17。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SupportSkillGameTests {

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Progression.setLevel(p, 20);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        return p;
    }

    private static void cast(GameTestHelper helper, ServerPlayer p, String id) {
        SupportSkills.cast(helper.getLevel(), p, SkillDefs.of(id), HitGrade.LIGHT);
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void supportSkills(GameTestHelper helper) {
        ServerPlayer p = player(helper, "support_all");
        for (String id : SupportSkills.ALL) {
            SkillDef def = SkillDefs.of(id);
            T.check(def != null && SupportSkills.EFFECT.equals(def.effect()) && id.equals(def.spell()), id + " の定義");
            T.check(Progression.learn(p, id) == Progression.Learn.OK, id + " を本で覚えられない");
        }
        // 痺れの咆哮: 半径 6 の敵が止まる
        Zombie near = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 6.5)), far = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 12.5));
        cast(helper, p, "paralyze_roar");
        T.check(near.hasEffect(ModEffects.STUN) && !far.hasEffect(ModEffects.STUN), "痺れの咆哮の範囲");
        // 多重障壁: 仲間が居なければ自分に 3 枚。1 回ずつ止める
        java.util.List<com.mmmo.skill.fx.WardPayload> wards = new java.util.ArrayList<>();
        com.mmmo.skill.fx.Wards.spy = wards::add;
        try {
            cast(helper, p, "multi_barrier");
            T.check(SupportSkills.barrier(p) == 3 && SupportSkills.block(p) && SupportSkills.barrier(p) == 2, "障壁の枚数");
            SupportSkills.block(p);
            SupportSkills.block(p);
            T.check(SupportSkills.barrier(p) == 0 && !SupportSkills.block(p), "障壁が尽きない");
        } finally {
            com.mmmo.skill.fx.Wards.spy = null;
        }
        // 膜の合図(2026-12-08): 張る(3 枚)→ 1 枚ずつ割れる(2・1)→ 最後に破れる
        T.check(wards.stream().map(w -> w.event() + ":" + w.count()).toList().equals(java.util.List.of(
                com.mmmo.skill.fx.Wards.SET + ":3", com.mmmo.skill.fx.Wards.CRACK + ":2", com.mmmo.skill.fx.Wards.CRACK + ":1", com.mmmo.skill.fx.Wards.BREAK + ":0"))
                && !com.mmmo.skill.fx.Wards.active(p, com.mmmo.skill.fx.Wards.Style.LAYERS), "多重障壁の膜の合図: " + wards);
        // 歌
        double move = p.getAttributeValue(Attributes.MOVEMENT_SPEED), crit = p.getAttributeValue(ModAttributes.CRIT_CHANCE), critDamage = p.getAttributeValue(ModAttributes.CRIT_DAMAGE);
        cast(helper, p, "song_haste");
        cast(helper, p, "song_war");
        T.near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), move * 1.15, 1e-6, "加速の歌");
        T.near(p.getAttributeValue(ModAttributes.CRIT_CHANCE), Math.min(1, crit + 0.05), 1e-6, "戦士の歌の会心率");
        T.near(p.getAttributeValue(ModAttributes.CRIT_DAMAGE), critDamage + 0.3, 1e-6, "戦士の歌の会心の倍率");
        T.check(SupportSkills.warSong(p), "戦士の歌の傷");
        p.setHealth(p.getMaxHealth() * 0.2F);
        cast(helper, p, "song_rest");
        T.near(p.getHealth(), p.getMaxHealth() * 0.5F, 1e-3, "安息の歌");
        helper.runAfterDelay(SkillDefs.of("song_haste").extra().duration() + 5, () -> {
            T.near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), move, 1e-6, "歌が切れない");
            helper.succeed();
        });
    }

    /** 歌を効果中に掛け直すと、前の歌の終わりで切れずに新しい歌の終わりまで続く(2026-11-26 の点検で直した)。 */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void songRecastKeepsLatest(GameTestHelper helper) {
        ServerPlayer p = player(helper, "support_recast");
        double move = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        int d = SkillDefs.of("song_haste").extra().duration();
        cast(helper, p, "song_haste");
        helper.runAfterDelay(d / 2, () -> {
            cast(helper, p, "song_haste");
            helper.runAfterDelay(d / 2 + 5, () -> {
                T.near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), move * 1.15, 1e-6, "掛け直した歌が前の歌の終わりで切れた");
                helper.runAfterDelay(d / 2 + 5, () -> {
                    T.near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), move, 1e-6, "掛け直した歌が切れない");
                    helper.succeed();
                });
            });
        });
    }

    /** 剣舞: 避けると 5 秒続き、続けると重なる(8 回まで)。器用貧乏: スキルのマナ −35%。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void swordDanceAndJack(GameTestHelper helper) {
        ServerPlayer p = player(helper, "support_dance");
        String dance = null, jack = null;
        for (var e : Passives.DEFS.all().entrySet()) {
            if (e.getValue().effects().stream().anyMatch(x -> x.key().equals("sword_dance"))) dance = e.getKey().getPath();
            if (e.getValue().effects().stream().anyMatch(x -> x.key().equals("skill_mana"))) jack = e.getKey().getPath();
        }
        T.check(dance != null && jack != null, "剣舞・器用貧乏が無い");
        Passives.learn(p, dance);
        Passives.learn(p, jack);
        T.check(Passives.toggle(p, dance, true) == Passives.Result.OK && Passives.toggle(p, jack, true) == Passives.Result.OK, "付けられない");
        for (int i = 0; i < 10; i++) Passives.onDodgeSuccess(p);
        T.check(Passives.danceStacks(p) == Passives.DANCE_MAX, "重なり: " + Passives.danceStacks(p));
        T.near(Passives.special(p, "skill_mana"), 0.35, 1e-6, "器用貧乏のマナ");
        helper.succeed();
    }
}
