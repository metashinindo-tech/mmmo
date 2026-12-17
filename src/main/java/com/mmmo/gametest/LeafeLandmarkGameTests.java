package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.Discoveries;
import com.mmmo.world.LeafeLandmarks;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** リーフェの名所 8(P4): 場所・形・発見地点。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class LeafeLandmarkGameTests {

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void leafeLandmarksAreBuilt(GameTestHelper helper) {
        render();
        T.check(LeafeLandmarks.ALL.size() == 8, "名所の数");
        T.check(Discoveries.count(Continent.Region.RIEFE.id) == 18, "リーフェの発見地点の数: " + Discoveries.count(Continent.Region.RIEFE.id));
        for (LeafeLandmarks.Landmark l : LeafeLandmarks.ALL) {
            T.check(Continent.regionAt(l.x(), l.z()) == Continent.Region.RIEFE, l.id() + " がリーフェの外");
            for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(l.x(), l.z()) > s.radius() + s.blend() + 10, l.id() + " が拠点 " + s.id() + " に近い");
            for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(l.x(), l.z()) > l.r() + 4, l.id() + " が道に重なる");
            int g = LeafeLandmarks.baseY(l), x = l.x(), z = l.z();
            switch (l.kind()) {
                case WINDMILL -> {
                    T.check(WorldShape.blockAt(x + 4, g + 5, z).is(Blocks.STONE_BRICKS) || WorldShape.blockAt(x - 4, g + 5, z).getBlock() != Blocks.AIR, "風車の塔が無い");
                    T.check(WorldShape.open(x, g + 1, z + 4), "風車の戸口が開いていない");
                }
                case ARCH -> {
                    T.check(WorldShape.open(x, g + 1, z), "門岩の下をくぐれない");
                    T.check(WorldShape.solid(WorldShape.blockAt(x, g + LeafeLandmarks.ARCH_TOP - 1, z)), "門岩の天井が無い");
                }
                case BATTLEFIELD -> T.check(WorldShape.blockAt(x, WorldShape.height(x, z) - 1, z).is(Blocks.GOLD_BLOCK) || WorldShape.blockAt(x, g + 11, z).is(Blocks.GOLD_BLOCK), "剣の碑が無い");
                case LONE_TREE -> T.check(WorldShape.blockAt(x, g + 8, z).is(Blocks.OAK_LOG), "一本樫の幹が無い");
                case DOLMEN -> T.check(WorldShape.solid(WorldShape.blockAt(x, g + 5, z)) && WorldShape.open(x, g + 1, z), "巨石の卓の形");
                case BELL -> {
                    T.check(WorldShape.blockAt(x + 6, g, z).is(Blocks.WATER), "鐘楼の池が無い");
                    T.check(WorldShape.blockAt(x, g + 12, z).is(Blocks.BELL), "鐘が無い");
                }
                case STARGAZER -> {
                    T.check(WorldShape.blockAt(x, g + LeafeLandmarks.TERRACE_H + 1, z).is(Blocks.LODESTONE), "星見の台の石が無い");
                    T.check(Paths.walk(new BlockPos(x, WorldShape.standY(x, z + 12), z + 12), x + 2, z + 1, 1) >= 0, "星見の台へ上れない");
                }
                case EAGLE -> T.check(WorldShape.blockAt(x, g + LeafeLandmarks.EAGLE_H + 1, z).is(Blocks.HAY_BLOCK), "鷲の巣が無い");
            }
        }
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (LeafeLandmarks.Landmark l : LeafeLandmarks.ALL) {
                int g = LeafeLandmarks.baseY(l);
                ImageIO.write(SilvaraGameTests.iso(l.x(), l.z(), l.r() + 2, g - 6, g + 24, false, 6), "png", new File(dir, "landmark_" + l.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("名所の絵を書けない: {}", e.toString());
        }
    }
}
