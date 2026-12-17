package com.mmmo.gametest;

import com.mmmo.world.Paths;
import com.mmmo.world.Town1;
import com.mmmo.world.TownPlan;
import com.mmmo.world.WorldShape;
import net.minecraft.core.BlockPos;

/** 型の建物の共通の検査(作り直し 2026-11-18): 人の立つ所へ start から歩ける、人は床の上、部屋ごとの家具が 3 つ以上、NPC の場所が型と合う。 */
final class PlanChecks {

    private PlanChecks() {}

    static void check(TownPlan plan, int cx, int g, int cz, BlockPos start, String... npcs) {
        for (Town1.B b : plan.buildings) {
            for (var e : b.spots().entrySet()) {
                var sp = e.getValue();
                int x = cx + sp.u(), y = g + sp.y(), z = cz + sp.v();
                T.check(WorldShape.open(x, y, z), e.getKey() + " の立つ所が空いていない");
                T.check(Paths.walk(start, x, z, 1) >= 0, "広場から " + e.getKey() + " へ行けない");
            }
            for (Town1.Room r : b.rooms()) {
                int n = 0;
                for (int u = r.u0(); u <= r.u1(); u++) for (int v = r.v0(); v <= r.v1(); v++) for (int y = r.y(); y <= r.y() + 1; y++) {
                    var st = WorldShape.blockAt(cx + u, g + y, cz + v);
                    if (!st.isAir() && TownGameTests.furniture(st)) n++;
                }
                T.check(n >= 3, b.id() + " の " + r.role() + " に家具が少ない: " + n);
            }
        }
        for (String id : npcs) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + id + ".json").getAsJsonObject();
            int[] sp = plan.spot(id);
            T.check(sp != null && o.get("x").getAsInt() == sp[0] && o.get("y").getAsInt() == sp[1] && o.get("z").getAsInt() == sp[2], id + " の場所が型と違う");
        }
    }

    /** 全部の戸口の前へ start から歩ける。 */
    static void doors(TownPlan plan, int cx, int cz, BlockPos start) {
        for (Town1.B b : plan.buildings) for (Town1.Door d : b.doors()) T.check(Paths.walk(start, cx + d.ou(), cz + d.ov(), 1) >= 0, b.id() + " の戸口へ行けない");
    }
}
