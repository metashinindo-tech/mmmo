package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.DungeonKeys;
import com.mmmo.world.Dungeons;
import com.mmmo.world.GateGuards;
import com.mmmo.world.WorldLayout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * どのダンジョンにも鍵の手に入れ方がある(2026-12-01。浮き島の回廊で鍵が手に入らなかった事の再発防止):
 * 鍵は入口の近く(同じ地域・KEY_RANGE)の敵が落とし、近いダンジョンの鍵になるので、そのダンジョンを一番近いダンジョンとする狩場が 1 つ以上ある事
 * (狩場の中心か縁のどこか)か、洞窟がある事。それが無い所は入口の番(GateGuards)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DungeonKeySourceGameTests {

    @GameTest(template = "empty", timeoutTicks = 20, batch = "dungeon_key_source")
    public static void everyDungeonHasKeySource(GameTestHelper helper) {
        List<String> none = new ArrayList<>();
        for (String id : DungeonKeys.IDS) {
            boolean ok = false;
            for (WorldLayout.Zone z : WorldLayout.ZONES) {
                for (int k = 0; k <= 8 && !ok; k++) {
                    double a = k * Math.PI / 4, r = k == 0 ? 0 : z.radius() * 0.8;
                    ok = id.equals(DungeonKeys.nearDungeon(z.x() + Math.cos(a) * r, z.z() + Math.sin(a) * r));
                }
                if (ok) break;
            }
            for (com.mmmo.world.EldaCaves.Cave c : com.mmmo.world.EldaCaves.EVERY) if (!ok) ok = id.equals(DungeonKeys.nearDungeon(c.x(), c.z()));   // 洞窟の敵
            if (!ok && GateGuards.GATES.contains(id)) ok = id.equals(DungeonKeys.nearDungeon(GateGuards.entrance(id).getX(), GateGuards.entrance(id).getZ()));   // 入口の番
            if (!ok) none.add(id);
        }
        T.check(none.isEmpty(), "鍵の手に入れ方が無いダンジョン: " + none);
        helper.succeed();
    }
}
