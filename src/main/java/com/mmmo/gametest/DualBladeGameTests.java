package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.weapon.WeaponTypes;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.DualBlade;
import com.mmmo.skill.SkillDefs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * 双剣士(依頼者の指示 2026-11-17。2026-11-20 に騎士の上級職・剣 2 本へ): 二刀は双剣士で左右とも剣の時だけ。左右の手の当たり。
 * スキルは二刀流だけの 4 つ。連撃は動きの表の hits(剣の頂点)ごとに当たる。暗殺者のまま就いていた人は騎士へ移る。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DualBladeGameTests {

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void dualBladeJob(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "dual_blade");
        p.getInventory().clearContent();
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Progression.setLevel(p, 30);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        T.check(JobDefs.of("dual_blade") != null && "knight".equals(JobDefs.of("dual_blade").base()), "双剣士の定義(騎士から)");
        T.check(JobDefs.of("dual_blade").skills().equals(List.of("dual_cross", "dual_flurry", "dual_parry")), "双剣士のスキル 3 つ(払い返しを戻した 2026-11-27)");
        ItemStack sword = new ItemStack(BuiltInRegistries.ITEM.get(Mmmo.id("sword")));
        ItemStack dagger = new ItemStack(BuiltInRegistries.ITEM.get(Mmmo.id("dagger")));
        p.setItemInHand(InteractionHand.MAIN_HAND, sword.copy());
        p.setItemInHand(InteractionHand.OFF_HAND, sword.copy());
        T.check(!WeaponTypes.dual(p), "騎士のまま二刀になった");
        Progression.setJob(p, "dual_blade", true);
        Progression.applyStats(p, false);
        T.check(WeaponTypes.dual(p), "双剣士で二刀にならない");
        // 左手の剣を Epic Fight が使う(出す)か: 二刀の型は左手を使わない型なので、組み合わせの判定で許す(2026-11-20)
        var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(p, yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch.class);
        if (patch != null) T.check(patch.isOffhandItemValid(), "左手の剣が使われない(出ない)");
        // 固有の枠は二刀流の 4 つだけ(騎士の盾打ち・挑発は入らない)
        T.check(com.mmmo.playerclass.JobDef.fixed(com.mmmo.playerclass.ClassDefs.of(ClassDefs.KNIGHT), JobDefs.of("dual_blade")).equals(JobDefs.of("dual_blade").skills()), "枠に騎士のスキルが残った");
        p.setItemInHand(InteractionHand.OFF_HAND, dagger.copy());
        T.check(!WeaponTypes.dual(p), "左手が短剣でも二刀");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        T.check(!WeaponTypes.dual(p), "左手が空でも二刀");
        T.check("right".equals(MotionTiming.hand("biped/combat/dual_combo1")) && "left".equals(MotionTiming.hand("biped/combat/dual_combo2"))
                && "both".equals(MotionTiming.hand("biped/combat/dual_combo3")) && "right".equals(MotionTiming.hand("biped/combat/sword_combo1")), "当てる手");
        // 連撃の数(動きの表の hits): 小技 2・3・4・5、大技 16 + 締め
        int[] want = {2, 3, 4, 5};
        String[] ids = {"dual_cross", "dual_parry", "dual_rise", "dual_flurry"};
        for (int i = 0; i < ids.length; i++) {
            float[] h = MotionTiming.hits(SkillDefs.of(ids[i]).motion());
            MotionTiming m = MotionTiming.get(SkillDefs.of(ids[i]).motion());
            T.check(h.length == want[i] && m != null && Math.abs(h[0] - m.preDelay()) < 1e-4, ids[i] + " の連撃の時刻: " + h.length);
        }
        T.check(MotionTiming.hits(SkillDefs.of("dual_ultimate").motion()).length == 17, "千刃の連撃の数");
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 4.5));
        z.setHealth(z.getMaxHealth());
        int n = DualBlade.cast(helper.getLevel(), p, SkillDefs.of("dual_flurry"), HitGrade.HEAVY);
        T.check(n == 5, "乱舞の数: " + n);
        int[] at = MotionTiming.hitTicks(MotionTiming.hits(SkillDefs.of("dual_flurry").motion()));
        helper.runAfterDelay(at[at.length - 1] + 5, () -> {
            T.check(z.getHealth() < z.getMaxHealth(), "乱舞が当たらない");
            helper.succeed();
        });
    }

    /** 範囲の技の連撃(払い返し): 傷の合計を変えずに、動きの頂点ごとに等分して当てる。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void areaHitsSplit(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "dual_split");
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.KNIGHT);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 4.0));
        z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
        z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
        z.setHealth(1000);
        var crit = p.getAttribute(com.mmmo.core.registry.ModAttributes.CRIT_CHANCE);
        if (crit != null) crit.setBaseValue(0);
        if (crit != null) crit.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(com.mmmo.Mmmo.id("test_no_crit"), -1.0,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));   // 付け直しでも会心しない(2026-11-21)
        var critDamage = p.getAttribute(com.mmmo.core.registry.ModAttributes.CRIT_DAMAGE);
        if (critDamage != null) critDamage.setBaseValue(1.0);   // 職の特性の会心の上乗せでも倍率が変わらないように(たまに落ちた: 2026-11-20)
        com.mmmo.skill.SkillEffects.apply(p, SkillDefs.of("dual_parry"), HitGrade.HEAVY);
        int[] at = MotionTiming.hitTicks(MotionTiming.hits(SkillDefs.of("dual_parry").motion()));
        T.check(at.length == 3 && at[0] == 0 && at[1] > 0 && at[2] > at[1], "払い返しの時刻: " + java.util.Arrays.toString(at));
        // 1 つ目はすぐ、残りは頂点の時刻に
        T.check(z.getHealth() < 1000, "1 つ目が当たらない");
        float first = 1000 - z.getHealth();
        helper.runAfterDelay(at[2] + 3, () -> {
            float total = 1000 - z.getHealth();
            T.check(total > first * 2.5F && total < first * 3.5F, "連撃の合計が 3 等分の 3 回分でない: " + first + " / " + total);
            helper.succeed();
        });
    }

    /** 前に暗殺者のまま双剣士に就いていた人は、入った時に騎士へ移る。 */
    @GameTest(template = "empty")
    public static void dualBladeMovesToKnight(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "dual_move");
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.ASSASSIN);
        Progression.set(p, Progression.get(p).withJob("dual_blade"));
        T.check(Progression.fixJobBase(p) && ClassDefs.KNIGHT.equals(Progression.get(p).classId()) && "dual_blade".equals(Progression.get(p).job()), "騎士へ移らない");
        T.check(!Progression.fixJobBase(p), "合っているのにまた移した");
        helper.succeed();
    }

    /** 通常攻撃 3・4 段の作り直し(依頼者の指摘 2026-11-23: 3 段目のガニ股・4 段目は 2 本そろえて斜めに回転)。当たりの時刻と手は前のまま。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void dualComboRemadeTiming(GameTestHelper helper) {
        MotionTiming c3 = MotionTiming.get("biped/combat/dual_combo3"), c4 = MotionTiming.get("biped/combat/dual_combo4");
        T.check(c3 != null && Math.abs(c3.preDelay() - 0.30F) < 1e-3 && "both".equals(MotionTiming.hand("biped/combat/dual_combo3")), "3 段目の当たり");
        T.check(c4 != null && Math.abs(c4.preDelay() - 0.30F) < 1e-3 && Math.abs(c4.recovery() - 0.70F) < 1e-3 && "both".equals(MotionTiming.hand("biped/combat/dual_combo4")), "4 段目の当たり");
        helper.succeed();
    }
}
