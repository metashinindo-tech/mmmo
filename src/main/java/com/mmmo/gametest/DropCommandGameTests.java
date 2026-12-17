package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.loot.DropTable;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 確認用の /mmmo drop: 落とし物の表の上なら未鑑定の装備を 1 つ落とし、ノーマルの指定では落とさない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DropCommandGameTests {

    private static int run(ServerPlayer p, String cmd) {
        try {
            return p.server.getCommands().getDispatcher().execute(cmd, p.createCommandSourceStack().withPermission(4).withSuppressedOutput());
        } catch (Exception e) {
            return 0;
        }
    }

    @GameTest(template = "empty", batch = "moth_swarm")
    public static void dropCommandUnidentified(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "drop_cmd");
        var table = DropTable.LOADER.all().values().stream().filter(t -> !t.underground()).findFirst().orElse(null);
        T.check(table != null, "落とし物の表が無い");
        p.setPos(table.x() + 0.5, 320, table.z() + 0.5);
        T.check(run(p, "mmmo drop 10 rare") == 1, "表の上で落とさない");
        T.check(run(p, "mmmo drop") == 1, "レア度を指定しないと落とさない");
        T.check(run(p, "mmmo drop 10 normal") == 0, "ノーマルを落とした(未鑑定にならない)");
        helper.succeed();
    }
}
