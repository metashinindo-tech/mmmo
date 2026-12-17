package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.ModDimensions;
import com.mmmo.economy.Money;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.DeadCityLayout;
import com.mmmo.world.Dungeons;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.Ferry;
import com.mmmo.world.WorldShape;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 迎え舟(都ノクティアの舟の待合。依頼者の決定 2026-11-15): 死んでから 5 分の間、料金を払うと死んだ場所の近くへ送る。洞窟は入口、ダンジョンは門の前。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NoctFerryGameTests {

    @GameTest(template = "empty", timeoutTicks = 40, batch = "noct_extra")
    public static void ferryTakesYouBack(GameTestHelper helper) {
        // 送り先: 外 = その場の地面の上、洞窟の奥 = 洞窟の入口、ダンジョンの中 = 門の前
        BlockPos open = Ferry.landing(new BlockPos(1500, 70, -1500));
        T.check(open.getX() == 1500 && open.getZ() == -1500 && open.getY() == WorldShape.standY(1500, -1500), "外の送り先: " + open);
        EldaCaves.Cave cave = EldaCaves.byId("catacomb");
        EldaCaves.Node hall = cave.node(EldaCaves.Kind.HALL);
        BlockPos inCave = Ferry.landing(new BlockPos((int) Math.floor(hall.x()), EldaCaves.floorY(cave, hall) + 1, (int) Math.floor(hall.z())));
        T.check(Math.abs(inCave.getX() - cave.x()) <= 1 && Math.abs(inCave.getZ() - cave.z()) <= 1, "洞窟の送り先が入口でない: " + inCave);
        BlockPos inCity = Ferry.landing(new BlockPos(DeadCityLayout.CX, DeadCityLayout.floorY() + 1, DeadCityLayout.CZ - 74));
        T.check(inCity.equals(Dungeons.DEAD_CITY.returnPos()), "ダンジョンの送り先が門の前でない: " + inCity);
        // 乗る: 死ぬ前は乗れない。死ぬと料金を払って送られる。2 回目は乗れない
        ServerPlayer p = T.fakePlayer(helper, "ferry");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        T.check(Ferry.destination(p) == null, "死ぬ前に乗れる");
        p.setLastDeathLocation(Optional.of(GlobalPos.of(ModDimensions.WORLD, new BlockPos(1500, 70, -1500))));
        Ferry.onDeath(new LivingDeathEvent(p, helper.getLevel().damageSources().generic()));
        T.check(Ferry.destination(p) != null, "死んだ後に乗れない");
        long fee = Ferry.fee(p);
        T.check(fee > 0, "料金が 0");
        Money.add(p, fee);
        long before = Money.get(p);
        Ferry.act(p, "ride");
        T.check(Money.get(p) == before - fee, "料金を払っていない");
        T.check(Math.abs(p.getX() - 1500.5) < 1 && Math.abs(p.getZ() + 1499.5) < 1, "死んだ所へ送られていない: " + p.position());
        T.check(Ferry.destination(p) == null, "2 回目も乗れる");
        helper.succeed();
    }
}
