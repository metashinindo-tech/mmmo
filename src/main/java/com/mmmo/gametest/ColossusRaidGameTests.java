package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.VesselColossus;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 願いの大器の巨像のレイドの大技(2026-11-25。器の封印・井戸の渦)。
 * 封印: 円の数・人の居る円だけ封じられる・居ない円の数だけ溢れる。井戸: 開いて、時間で閉じる。大技の時刻(溜めが 0 でない)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ColossusRaidGameTests {

    private ColossusRaidGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void colossusSealAndWell(GameTestHelper helper) {
        T.check(MoveTimings.of("vessel_colossus", "raid_seal", null).windup() == 30 && MoveTimings.of("vessel_colossus", "raid_well", null).windup() == 40, "巨像の大技の時刻");
        T.check(VesselColossus.sealCount(1) == 1 && VesselColossus.sealCount(2) == 1 && VesselColossus.sealCount(3) == 2 && VesselColossus.sealCount(6) == 3
                && VesselColossus.sealCount(8) == 4 && VesselColossus.sealCount(12) == 4, "封印の円の数");
        Vec3 s = new Vec3(10, 64, 10);
        T.check(VesselColossus.soaked(s, VesselColossus.SEAL_R, List.of(new Vec3(12, 64, 11))) && !VesselColossus.soaked(s, VesselColossus.SEAL_R, List.of(new Vec3(14, 64, 10)))
                && !VesselColossus.soaked(s, VesselColossus.SEAL_R, List.of()) && !VesselColossus.soaked(s, VesselColossus.SEAL_R, List.of(new Vec3(10, 70, 10))), "円に居るか");
        ServerLevel level = helper.getLevel();
        VesselColossus w = helper.spawnWithNoFreeWill(ModEntityTypes.VESSEL_COLOSSUS.get(), 3.5F, 2F, 3.5F);
        w.startRaid(4);
        T.check(w.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_seal")) && w.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_well")), "レイドの大技が無い");
        // 封印: 2 つの円のうち 1 つにだけ人が居る → 1 つ溢れる。両方に居る → 溢れない
        Vec3 a = w.position().add(8, 0, 0), b = w.position().add(-8, 0, 0);
        w.openSeals(level, List.of(a, b));
        T.check(w.sealsNow() == 2, "封印の円が出ない");
        T.check(w.resolveSeals(level, List.of(a.add(1, 0, 1))) == 1 && w.sealsNow() == 0, "居ない円が溢れない");
        w.openSeals(level, List.of(a, b));
        T.check(w.resolveSeals(level, List.of(a.add(1, 0, 1), b.add(-2, 0, 0))) == 0, "封じたのに溢れた");
        // 井戸: 開く → 時間で噴き上がって閉じる
        w.setWellSpot(w.position().add(6, 0, 6));
        w.openWell(level);
        T.check(w.wellOpen(), "井戸が開かない");
        w.tickRaidVessel(level);
        T.check(w.wellOpen(), "井戸がすぐ閉じた");
        w.discard();
        helper.succeed();
    }
}
