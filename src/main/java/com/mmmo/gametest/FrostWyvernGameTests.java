package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.FrostWyvern;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 氷晶の飛竜(氷の砦の主): 技 10 種 + 咆哮が全部表にある・第二形態・弱点(頭 = 正面)・砦の主として出る。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class FrostWyvernGameTests {

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void wyvernPhaseChange(GameTestHelper helper) {
        FrostWyvern w = helper.spawnWithNoFreeWill(ModEntityTypes.FROST_WYVERN.get(), 3.5F, 2F, 3.5F);
        w.setMobLevel(40);
        w.applyStats(true);
        T.check(w.moveGoal().moves().size() == 11, "技の数: " + w.moveGoal().moves().size());
        for (Move m : w.moveGoal().moves()) T.check(MoveTimings.of(FrostWyvern.ID, m.anim(), null) != null, m.id + " の時刻が表に無い");
        // 砦の主は氷背の大猿の王(2026-11-22。飛竜はレイドのボス)
        T.check("mmmo:ice_ape_king".equals(DungeonDef.iceFortress().stages().get(3).waves().get(0).get(0).mob().toString()), "砦の主が氷背の大猿の王でない");
        double base = w.getAttributeValue(Attributes.MOVEMENT_SPEED);
        w.setHealth(w.getMaxHealth() * 0.45F);
        helper.runAfterDelay(3, () -> {
            T.check(w.phase() == 2, "半分を切っても第二形態にならない");
            T.near(w.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + FrostWyvern.PHASE2), 1e-6, "第二形態の速さ");
            w.discard();
            helper.succeed();
        });
    }

    /** 弱点は頭(正面): 1.2 倍、第二形態 1.3 倍、崩れの間 2.0 倍(崩れの倍率に乗る)。背中は 1 倍。 */
    @GameTest(template = "empty")
    public static void wyvernHeadWeakness(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "frost_wyvern");
        FrostWyvern w = helper.spawnWithNoFreeWill(ModEntityTypes.FROST_WYVERN.get(), 4.5F, 2F, 4.5F);
        w.setMobLevel(60);
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        Vec3 fw = Vec3.directionFromRotation(0F, w.yBodyRot);
        p.moveTo(w.getX() - fw.x * 4, w.getY(), w.getZ() - fw.z * 4);
        T.near(loss(w, src, 4F), 4F, 1e-3, "背中");
        p.moveTo(w.getX() + fw.x * 4, w.getY(), w.getZ() + fw.z * 4);
        T.near(loss(w, src, 4F), 4F * FrostWyvern.FRONT_MULT, 1e-3, "頭");
        w.enterPhase2();
        T.near(loss(w, src, 4F), 4F * FrostWyvern.FRONT_MULT2, 1e-3, "第二形態の頭");
        w.breakStance(null);
        T.near(loss(w, src, 4F), 4F * (FrostWyvern.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "崩れ");
        w.discard();
        helper.succeed();
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }
}
