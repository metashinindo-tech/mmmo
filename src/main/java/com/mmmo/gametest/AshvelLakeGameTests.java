package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.world.AshvelLake;
import com.mmmo.world.LakeMaw;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 灰都の湖の主「灰呑み」(依頼者の指示 2026-11-19): 湖の水の上だけが危ない・下から呑み込んで、水の底で死なせる。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AshvelLakeGameTests {

    /** 湖の上(堤の湖の真ん中)は危ない。本島の都・湖の外の岸・ノクトの街道は危なくない。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void ashvelLakeZone(GameTestHelper helper) {
        T.check(AshvelLake.inLake(550, -1675), "堤の湖の真ん中が危なくない");
        T.check(AshvelLake.inLake(-550, -1675) && AshvelLake.inLake(0, -1175), "湖の西・南の水の上が危なくない");
        T.check(!AshvelLake.inLake(60, -1560), "本島の都が危ない");
        T.check(!AshvelLake.inLake(0, -1675 - 200), "本島の真ん中(火山の側)が危ない");
        T.check(!AshvelLake.inLake(1300, -1675), "湖の外(ノクトの街道)が危ない");
        T.check(AshvelLake.nearLake(800, -1675) && !AshvelLake.nearLake(1600, -1675), "湖の近くの見張りの範囲");
        helper.succeed();
    }

    /** 獲物を決めると、寄って来て真下から突き上げ、呑み込んで潜り、KILL_AT tick で死なせる。灰呑み自身は傷を受けない。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void lakeMawSwallows(GameTestHelper helper) {
        Husk h = helper.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(2.5, 2, 2.5));
        Vec3 at = helper.absoluteVec(new Vec3(2.5, 2, 12.5));   // 場(14 マス)の中: 外は試験の並びによって実体が動かない区画になる
        LakeMaw m = ModEntityTypes.LAKE_MAW.get().create(helper.getLevel());
        T.check(m != null, "灰呑みが出ない");
        m.moveTo(at.x, at.y, at.z, 180F, 0F);
        helper.getLevel().addFreshEntity(m);
        T.check(!m.hurt(helper.getLevel().damageSources().generic(), 1000F), "灰呑みが傷を受けた");
        T.check(m.seize(h) && m.state() == LakeMaw.State.HUNT, "襲い始めない");
        T.check(!m.seize(h), "襲っている最中にもう一度襲い始めた");
        boolean[] seen = new boolean[3];
        helper.onEachTick(() -> {
            if (m.state() == LakeMaw.State.LUNGE) seen[0] = true;
            if (m.state() == LakeMaw.State.SWALLOW) seen[1] = true;
            if (seen[1] && h.isAlive() && h.distanceTo(m) > 30) seen[2] = true;
        });
        helper.succeedWhen(() -> {
            T.check(!h.isAlive(), "まだ呑まれていない(" + m.state() + ")");
            T.check(seen[0] && seen[1], "突き上げか呑み込みを通っていない");
            T.check(!seen[2], "呑んだ獲物が口から離れた");
            T.check(m.fed(), "呑み終えた印が立たない");
            m.discard();
        });
    }
}
