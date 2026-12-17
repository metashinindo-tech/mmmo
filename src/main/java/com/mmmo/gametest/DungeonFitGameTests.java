package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.DungeonRun;
import com.mmmo.world.DungeonSite;
import com.mmmo.world.Dungeons;
import com.mmmo.world.WorldShape;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ダンジョンの部屋に、出る敵が収まるか(2026-11-29: 中ボスが部屋の大きさに合わず詰まっていた)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DungeonFitGameTests {

    private static boolean solid(int x, int y, int z) {
        BlockState s = WorldShape.blockAt(x, y, z);
        return !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    /** 幅 w・高さ h の体を (x, y, z)(足元の真ん中)に置いて当たらず、足元が床か(地形の列から)。 */
    static boolean fitsWorld(int x, int y, int z, double w, double h) {
        if (!solid(x, y - 1, z)) return false;
        int r = (int) Math.ceil(w / 2 - 0.5);
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int dy = 0; dy < Math.ceil(h); dy++)
            if (solid(x + dx, y + dy, z + dz)) return false;
        return true;
    }

    /**
     * 全部のダンジョンの、主の間でない部屋に出る敵が、部屋に収まる大きさになり(幅・高さ)、部屋の中に体が収まる所があるか。
     * 中ボスは部屋に収まるまで小さくする(DungeonRun.spawnWave)。
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void dungeonMobsFitTheirRooms(GameTestHelper helper) {
        List<String> bad = new ArrayList<>();
        for (DungeonSite site : Dungeons.ALL) {
            for (var st : site.def().stages()) {
                DungeonLayout.Room room = site.plan().room(st.room());
                if (room == null || room.kind() == DungeonLayout.Kind.BOSS) continue;
                for (var w : st.waves()) for (var g : w) {
                    if (!(BuiltInRegistries.ENTITY_TYPE.get(g.mob()).create(helper.getLevel()) instanceof MmmoMob mob)) continue;
                    double[] size = mob.fitTo(DungeonRun.roomWidth(room), DungeonRun.roomHeight(room));
                    mob.discard();
                    if (size[0] > DungeonRun.roomWidth(room) + 1e-6 || size[1] > DungeonRun.roomHeight(room) + 1e-6) {
                        bad.add(site.id() + "/" + st.room() + "/" + g.mob().getPath() + " 大きさ " + String.format("%.1f×%.1f", size[0], size[1]));
                        continue;
                    }
                    if (size[0] <= 1.5) continue;
                    int floor = site.roomFloor(room.id()) + 1;
                    boolean any = false;
                    // DungeonRun.spawnWave と同じく、収まる所が無ければ少しずつ小さくする
                    for (int k = 0; k <= DungeonRun.SHRINK_TRIES && !any; k++) {
                        if (k > 0) size = new double[] {size[0] * DungeonRun.SHRINK, size[1] * DungeonRun.SHRINK};
                        for (int dx = -room.hw(); dx <= room.hw() && !any; dx++) for (int dz = -room.hd(); dz <= room.hd() && !any; dz++)
                            if (fitsWorld(room.x() + dx, floor, room.z() + dz, size[0], size[1])) any = true;
                    }
                    if (!any) bad.add(site.id() + "/" + st.room() + "/" + g.mob().getPath() + " 収まる所が無い " + String.format("%.1f×%.1f", size[0], size[1]));
                }
            }
        }
        T.check(bad.isEmpty(), "部屋に収まらない敵: " + bad);
        helper.succeed();
    }
}
