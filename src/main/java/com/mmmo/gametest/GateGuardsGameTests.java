package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.MobRole;
import com.mmmo.mob.MmmoMob;
import com.mmmo.world.DungeonKeys;
import com.mmmo.world.GateGuards;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ダンジョンの入口の番(2026-12-01): 番の居るダンジョンの入口に番が 3 体出て、番は鍵を精鋭の割合で落とす(入口の近くなのでそのダンジョンの鍵)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GateGuardsGameTests {

    @GameTest(template = "empty", timeoutTicks = 120, batch = "gate_guards")
    public static void gateGuardsDropKeys(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        for (String gate : GateGuards.GATES) {
            BlockPos e = GateGuards.entrance(gate);
            ChunkPos c = new ChunkPos(e);
            lv.getChunkSource().addRegionTicket(TicketType.FORCED, c, 3, c);
            T.check(gate.equals(DungeonKeys.nearDungeon(e.getX(), e.getZ())), gate + " の入口がその鍵の範囲に無い");
            T.check(GateGuards.kinds(gate).size() == GateGuards.COUNT, gate + " の番の種類 " + GateGuards.kinds(gate));
        }
        RandomSource r = RandomSource.create(7);
        BlockPos e0 = GateGuards.entrance("sky_isles");
        int keys = 0;
        for (int i = 0; i < 2000; i++) if (!DungeonKeys.keyDrop(MobRole.ELITE, e0.getX(), e0.getZ(), false, r).isEmpty()) keys++;
        T.check(keys > 400 && keys < 600, "精鋭の割合で落ちない " + keys);
        helper.runAfterDelay(20, () -> {
            for (String gate : GateGuards.GATES) {
                BlockPos e = GateGuards.entrance(gate);
                for (MmmoMob m : GateGuards.alive(lv, gate)) m.discard();
                var guards = GateGuards.spawn(lv, gate);
                T.check(guards.size() == GateGuards.COUNT, gate + " の番が 3 体出ない " + guards.size());
                for (MmmoMob m : guards) {
                    T.check(GateGuards.keyRole(m, m.def().role()) == MobRole.ELITE, "番の鍵の割合が精鋭でない");
                    // 横の距離だけ見る(GameTest の世界は平らで、本作の地形の高さではない)
                    T.check(Math.hypot(m.getX() - e.getX(), m.getZ() - e.getZ()) < GateGuards.WATCH * 0.6, gate + " の番が入口から遠い " + m.position());
                    m.discard();
                }
                ChunkPos c = new ChunkPos(e);
                lv.getChunkSource().removeRegionTicket(TicketType.FORCED, c, 3, c);
            }
            helper.succeed();
        });
    }
}
