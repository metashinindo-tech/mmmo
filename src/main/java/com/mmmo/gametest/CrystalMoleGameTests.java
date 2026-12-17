package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.CrystalMole;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 晶掘りの大土竜(リーフェのダンジョンの中ボス。2026-11-27)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CrystalMoleGameTests {

    /**
     * 技 8 種 + 咆哮、全部の時刻が表にある。古の風穴とゴブリンの地下砦の広間 2 の最後の波に出る。
     * 潜り: 潜っている間は傷が入らない。出た時に周りを打ち、出た後は隙(弱点の倍)。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void crystalMoleBurrows(GameTestHelper helper) {
        CrystalMole m = helper.spawn(ModEntityTypes.CRYSTAL_MOLE.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 10.5F);
        T.check(m.moveGoal().moves().size() == 9, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(CrystalMole.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        for (DungeonDef d : new DungeonDef[] {DungeonDef.galeCave(), DungeonDef.goblinFort()}) {
            var hall2 = d.stages().get(1).waves();
            T.check(hall2.get(hall2.size() - 1).get(0).mob().equals(Mmmo.id(CrystalMole.ID)), "広間 2 の最後の波が大土竜でない");
        }
        ServerPlayer p = T.fakePlayer(helper, "mole_hit");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        float max = golem.getMaxHealth();
        int windup = MoveTimings.of(CrystalMole.ID, "burrow", null).windup(), active = MoveTimings.of(CrystalMole.ID, "burrow", null).active();
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            T.check(m.moveGoal().force("burrow"), "潜りが無い");
        });
        helper.runAfterDelay(2 + windup + 10, () -> {
            T.check(m.underground(), "潜っていない");
            float before = m.getHealth();
            m.invulnerableTime = 0;
            m.hurt(src, 5F);
            T.check(m.getHealth() == before, "潜っている間に傷が入る");
        });
        helper.runAfterDelay(2 + windup + active + 4, () -> {
            T.check(!m.underground(), "出てこない");
            T.check(golem.getHealth() < max, "突き上げが当たらない");
            T.check(m.exposed(), "出た後に隙が無い");
            m.discard();
            helper.succeed();
        });
    }
}
