package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** リーフェとエルダの間の海を渡る橋(依頼者の指示 2026-11-15): 道の中心は全部、海面の 1 つ上の板の床に立てる。縁に手すりと石の柱。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SeaBridgeGameTests {
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void seaBridgeIsBuilt(GameTestHelper helper) {
        int x0 = -700, z0 = -520, x1 = -1000, z1 = -700;
        double len = Math.hypot(x1 - x0, z1 - z0);
        int deckCols = 0, rails = 0, pillars = 0, dirt = 0;
        for (int s = 0; s <= len; s++) {
            int x = (int) Math.round(x0 + (x1 - x0) * s / len), z = (int) Math.round(z0 + (z1 - z0) * s / len);
            BlockState[] col = WorldShape.column(x, z).clone();  // column は同じ配列を使い回すので写す
            if (WorldShape.coast(x, z) >= 0) continue;
            BlockState deck = col[WorldShape.SEA + 1 - WorldShape.MIN_Y];
            boolean bridge = deck.is(Blocks.SPRUCE_PLANKS) || deck.is(Blocks.STRIPPED_SPRUCE_LOG);
            // 橋でない所は陸(岸の上り口。海面より高い地面)でなければならない
            if (!bridge) {
                T.check(WorldShape.walkY(x, z) > WorldShape.SEA + 2, "橋の床が無い: " + x + ", " + z + " " + deck);
                continue;
            }
            T.check(WorldShape.open(x, WorldShape.SEA + 2, z), "橋の上に立てない: " + x + ", " + z);
            deckCols++;
            // 縁(道に直角へ 2 マス)の手すりと柱
            double nx = -(z1 - z0) / len, nz = (x1 - x0) / len;
            for (int sg = -1; sg <= 1; sg += 2) {
                int ex = (int) Math.round(x + nx * 2.4 * sg), ez = (int) Math.round(z + nz * 2.4 * sg);
                if (!WorldLayout.onRoad(ex, ez)) continue;
                BlockState[] ec = WorldShape.column(ex, ez);
                BlockState r = ec[WorldShape.SEA + 2 - WorldShape.MIN_Y];
                if (r.is(Blocks.SPRUCE_FENCE) || r.is(Blocks.STONE_BRICK_WALL)) rails++;
                if (ec[WorldShape.SEA - WorldShape.MIN_Y].is(Blocks.STONE_BRICKS) || ec[WorldShape.SEA - WorldShape.MIN_Y].is(Blocks.MOSSY_STONE_BRICKS)) pillars++;
            }
            for (BlockState b : col) if (b.is(Blocks.DIRT_PATH)) dirt++;
        }
        T.check(deckCols > 60, "海を渡る所が短い: " + deckCols);
        T.check(rails > deckCols, "手すりが少ない: " + rails + " / " + deckCols);
        T.check(pillars > 4, "柱が少ない: " + pillars);
        T.check(dirt == 0, "橋に土の道が残っている: " + dirt);
        String dir = System.getProperty("mmmo.preview");
        if (dir != null) try {
            ImageIO.write(SilvaraGameTests.iso(-790, -575, 26, WorldShape.SEA - 8, WorldShape.SEA + 10, false, 10), "png", new File(dir, "sea_bridge.png"));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        helper.succeed();
    }
}
