package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.NoctSkiff;
import com.mmmo.world.Shipwright;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 舟大工と朽ち舟の小舟(渡し場の町ミオクリ。依頼者の決定 2026-11-15)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NoctSkiffGameTests {

    /** 木片 8 つと料金で小舟を 1 艘。木片が足りない時は作らない。小舟は、ノクトの水の上で前へ漕ぐ時だけ速い。 */
    @GameTest(template = "empty", batch = "noct_extra")
    public static void shipwrightBuildsFastSkiff(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "skiff");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        long fee = Shipwright.fee(p);
        Money.add(p, fee * 2);
        p.getInventory().add(new ItemStack(ModItems.BOAT_SPLINTER.get(), Shipwright.PLANKS - 1));
        Shipwright.act(p, "build");
        T.check(p.getInventory().countItem(ModItems.NOCT_SKIFF.get()) == 0, "木片が足りないのに作った");
        p.getInventory().add(new ItemStack(ModItems.BOAT_SPLINTER.get(), 1));
        long before = Money.get(p);
        Shipwright.act(p, "build");
        T.check(p.getInventory().countItem(ModItems.NOCT_SKIFF.get()) == 1, "小舟が無い");
        T.check(p.getInventory().countItem(ModItems.BOAT_SPLINTER.get()) == 0 && Money.get(p) == before - fee, "木片か料金を取っていない");
        // 速さ: ノクトの水の上で前へ漕ぐ時だけ足す。ほかの地域・陸・漕いでいない時は足さない
        T.check(NoctSkiff.boost(1500, -1500, 0F, true, true).length() > 0.019, "ノクトの水の上で速くならない");
        T.check(NoctSkiff.boost(0, 400, 0F, true, true) == Vec3.ZERO, "リーフェでも速い");
        T.check(NoctSkiff.boost(1500, -1500, 0F, false, true) == Vec3.ZERO && NoctSkiff.boost(1500, -1500, 0F, true, false) == Vec3.ZERO, "漕いでいない時か陸でも速い");
        helper.succeed();
    }
}
