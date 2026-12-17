package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 依頼者の指示 2026-11-20: 重突進・影縫いは移動の線上の敵に全員当たる。竜跳びは空へ跳ぶ。鉄の構え・竜跳びは専用の動き。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkillLineGameTests {

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void dashLineHitsAll(GameTestHelper helper) {
        for (String id : new String[]{"lancer_charge", "shade_mark"}) {
            ServerPlayer p = T.fakePlayer(helper, "line_" + id);
            Progression.set(p, PlayerRpg.NEW);
            Progression.assignClass(p, ClassDefs.WARRIOR);
            p.moveTo(helper.absoluteVec(new Vec3(1.5, 2, 0.5)));
            p.setYRot(0F);
            // 線の上に 3 体(近く・中ほど・先)
            Zombie[] zs = {helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(1.5, 2, 2.0)), helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(1.5, 2, 3.5)),
                    helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(1.5, 2, 5.0))};
            for (Zombie z : zs) {
                z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500);
                z.setHealth(500);
            }
            T.check("dash_line".equals(SkillDefs.of(id).spell()), id + " が線の突進でない");
            SkillEffects.apply(p, SkillDefs.of(id), HitGrade.HEAVY);
            for (Zombie z : zs) T.check(z.getHealth() < 500, id + ": 線の上の敵に当たらない " + z.position());
            for (Zombie z : zs) z.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void dragoonLeapFlies(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "leap");
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.WARRIOR);
        p.moveTo(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
        p.setYRot(0F);
        T.check("biped/skill/dragoon_leap".equals(SkillDefs.of("dragoon_leap").motion()) && "biped/skill/lancer_brace".equals(SkillDefs.of("lancer_brace").motion()), "専用の動き");
        T.check(com.mmmo.combat.motion.MotionTiming.get("biped/skill/dragoon_leap") != null && com.mmmo.combat.motion.MotionTiming.get("biped/skill/lancer_brace") != null, "動きの表に無い");
        SkillEffects.apply(p, SkillDefs.of("dragoon_leap"), HitGrade.HEAVY);
        T.check(p.getDeltaMovement().y > 0.9 && p.getDeltaMovement().horizontalDistance() > 0.5, "空へ跳ばない: " + p.getDeltaMovement());
        helper.succeed();
    }

    /** 弓(依頼者の決定 2026-11-20): 撃った本数だけ矢が減り、足りないと使えない。速射は放つ動きのたびに 1 本。後ろへ跳ぶ技。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void bowArrowsAndRapid(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "bow_arrows");
        p.getInventory().clearContent();
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.ARCHER);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Mmmo.id("bow"))));
        p.moveTo(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
        p.setYRot(0F);
        T.check(com.mmmo.combat.shot.Arrows.need(p, "triple_shot", SkillDefs.of("triple_shot"), 0) == 3, "扇撃ちの矢の数");
        T.check(com.mmmo.combat.shot.Arrows.need(p, "sniper_volley", SkillDefs.of("sniper_volley"),
                com.mmmo.combat.motion.MotionTiming.hits(SkillDefs.of("sniper_volley").motion()).length) == 3, "速射の矢の数");
        T.check(com.mmmo.combat.shot.Arrows.need(p, "ace_card", SkillDefs.of("ace_card"), 0) == 0, "札で矢を使う");
        com.mmmo.combat.shot.Arrows.strictFake = true;
        try {
            T.check(com.mmmo.combat.shot.MagicBolt.shoot(p, HitGrade.LIGHT, 1F, 0F) == null, "矢が無いのに撃てた");
            p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW, 5));
            T.check(com.mmmo.combat.shot.MagicBolt.shoot(p, HitGrade.LIGHT, 1F, 0F) != null && com.mmmo.combat.shot.Arrows.count(p) == 4, "撃っても矢が減らない");
            T.check(!com.mmmo.combat.shot.Arrows.has(p, 5) && com.mmmo.combat.shot.Arrows.has(p, 4), "足りるかの判定");
            // 速射: 放つ時刻ごとに 1 本(動きの表の hits = 3)
            int n = SkillEffects.apply(p, SkillDefs.of("sniper_volley"), HitGrade.HEAVY);
            T.check(n == 3 && com.mmmo.combat.shot.Arrows.count(p) == 3, "速射の 1 本目: " + n + " 残り " + com.mmmo.combat.shot.Arrows.count(p));
        } finally {
            com.mmmo.combat.shot.Arrows.strictFake = false;
        }
        T.check(SkillDefs.of("hunter_volley").lunge() < 0 && SkillDefs.of("arrow_rain").lunge() < 0, "宙返り撃ち・ステップ撃ちが後ろへ跳ばない");
        helper.succeed();
    }

    /** 跳躍撃ち(依頼者の指示 2026-11-20: 弓専用・店売り): 真上へ跳び、頂点で矢を 3 本。製作の弓も弓手の武器。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void leapShotAndCraftedBow(GameTestHelper helper) {
        for (String r : com.mmmo.craft.CraftedGear.REGIONS)
            T.check(new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.CRAFTED.get(r + "_bow").get())
                    .is(com.mmmo.skill.SkillRunner.classWeaponTag(ClassDefs.ARCHER)), r + " の弓が弓手の武器でない");
        ServerPlayer p = T.fakePlayer(helper, "leap_shot");
        p.getInventory().clearContent();
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.ARCHER);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.CRAFTED.get("calm_bow").get()));
        p.moveTo(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
        p.setYRot(0F);
        var def = SkillDefs.of("leap_shot");
        T.check(def != null && com.mmmo.combat.shot.Arrows.BOW_ONLY.contains("leap_shot"), "跳躍撃ちが無い");
        T.check(com.mmmo.combat.shot.Arrows.need(p, "leap_shot", def, 0) == 3, "跳躍撃ちの矢の数");
        com.mmmo.skill.SkillRunner.start(p, def);
        T.check(p.getDeltaMovement().y > 0.5, "跳躍撃ちで跳ばない: " + p.getDeltaMovement());
        p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW, 5));
        com.mmmo.combat.shot.Arrows.strictFake = true;
        try {
            int n = SkillEffects.apply(p, def, HitGrade.HEAVY);
            T.check(n == 3 && com.mmmo.combat.shot.Arrows.count(p) == 2, "跳躍撃ちの矢: " + n + " 残り " + com.mmmo.combat.shot.Arrows.count(p));
        } finally {
            com.mmmo.combat.shot.Arrows.strictFake = false;
        }
        helper.succeed();
    }

    /** 不具合の直し(2026-11-20): 製作の武器はどのクラスでも自分の武器、灰の頁(攻撃しない)の定義が読める。 */
    @GameTest(template = "empty")
    public static void craftedWeaponsAndAshPage(GameTestHelper helper) {
        String[][] pairs = {{ClassDefs.KNIGHT, "sword"}, {ClassDefs.ASSASSIN, "dagger"}, {ClassDefs.WARRIOR, "spear"}, {ClassDefs.MAGE, "staff"}, {ClassDefs.ARCHER, "bow"}};
        for (String[] cw : pairs)
            for (String r : com.mmmo.craft.CraftedGear.REGIONS)
                T.check(new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.CRAFTED.get(r + "_" + cw[1]).get())
                        .is(com.mmmo.skill.SkillRunner.classWeaponTag(cw[0])), r + "_" + cw[1] + " が " + cw[0] + " の武器でない");
        var page = com.mmmo.mob.MobDefs.of("ash_page");
        T.check(page != com.mmmo.mob.MobDefs.FALLBACK && page.atkScale() == 0F && page.level() == 52, "灰の頁の定義が読めない: " + page);
        helper.succeed();
    }
}
