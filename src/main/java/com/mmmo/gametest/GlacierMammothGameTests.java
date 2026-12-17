package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.GlacierMammoth;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 氷河担ぎの古象(グラシエのダンジョンの中ボス。2026-11-28)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacierMammothGameTests {

    /** 技 8 種 + 咆哮、全部の時刻が表にある。氷の砦の大広間と廃坑の大空洞の最後の波に出る(拳は居ない)。立ち上がりの踏み下ろしが前の円に当たり、後に隙がある。 */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void glacierMammothRears(GameTestHelper helper) {
        GlacierMammoth m = helper.spawn(ModEntityTypes.GLACIER_MAMMOTH.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 8.5F);
        T.check(m.moveGoal().moves().size() == 9, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(GlacierMammoth.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        for (DungeonDef d : new DungeonDef[] {DungeonDef.iceFortress(), DungeonDef.oldMine()}) {
            var w = d.stages().get(d.stages().size() - 2).waves();
            T.check(w.get(w.size() - 1).get(0).mob().equals(Mmmo.id(GlacierMammoth.ID)), "古象が中ボスの波に居ない");
            for (var st : d.stages()) for (var wave : st.waves()) for (var g : wave) T.check(!g.mob().getPath().equals("fist_twin"), "グラシエに拳が残っている");
        }
        float max = golem.getMaxHealth();
        int windup = MoveTimings.of(GlacierMammoth.ID, "rear", null).windup(), active = MoveTimings.of(GlacierMammoth.ID, "rear", null).active();
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            m.setYRot(0F);
            m.yBodyRot = 0F;
            T.check(m.moveGoal().force("rear"), "踏み下ろしが無い");
        });
        helper.runAfterDelay(2 + windup + active + 4, () -> {
            T.check(golem.getHealth() < max, "踏み下ろしが当たらない");
            T.check(m.exposed(), "踏み下ろしの後に隙が無い");
            m.discard();
            helper.succeed();
        });
    }
}
