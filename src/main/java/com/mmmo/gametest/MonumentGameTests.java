package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.LeafeAltars;
import com.mmmo.world.Monuments;
import com.mmmo.world.WorldShape;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 各地の巨大な建造物(単独 9・ボスの祭壇 18。2026-12-07)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MonumentGameTests {

    private static List<EldaAltars.Altar> altars() {
        List<EldaAltars.Altar> out = new ArrayList<>(LeafeAltars.ALL);
        out.addAll(EldaAltars.EVERY);
        return out;
    }

    /** 中心 (cx, cz) の半径 half の中で、床 + 3 より上にある建造物の材の数。 */
    private static int count(int cx, int cz, int half, int floor) {
        Set<Block> mat = new HashSet<>(Monuments.BLOCKS);
        int n = 0;
        for (int x = cx - half; x <= cx + half; x++)
            for (int z = cz - half; z <= cz + half; z++) {
                BlockState[] col = WorldShape.column(x, z);
                for (int y = floor + 3; y <= Math.min(floor + Monuments.TOP, WorldShape.MIN_Y + WorldShape.HEIGHT - 1); y++) if (mat.contains(col[y - WorldShape.MIN_Y].getBlock())) n++;
            }
        return n;
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void monumentsStand(GameTestHelper helper) {
        T.check(Monuments.ALL.size() == 9, "単独の建造物の数");
        T.check(altars().size() == 18, "祭壇の数");
        Set<String> ids = new HashSet<>();
        for (Monuments.Monument m : Monuments.ALL) {
            T.check(ids.add(m.id()), m.id() + " が重なる");
            T.check(count(m.x(), m.z(), 16, Monuments.baseY(m)) > 120, m.id() + " が立っていない");
        }
        T.check(Monuments.altars().size() == 17, "祭壇の建造物の数(灰に沈む玉座は専用の玉座の間。2026-12-10)");
        for (Monuments.Monument m : Monuments.altars()) T.check(count(m.x(), m.z(), 16, Monuments.baseY(m)) > 120, m.id() + " が立っていない");
        for (EldaAltars.Altar a : altars()) {
            int[] bs = LeafeAltars.has(a) ? LeafeAltars.bossSpot(a) : EldaAltars.bossSpot(a);
            T.check(WorldShape.open(bs[0], bs[1], bs[2]), a.id() + " の主の出る所が塞がる");
        }
        preview();
        helper.succeed();
    }

    private static void preview() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (Monuments.Monument m : Monuments.every()) {
                int b = Monuments.baseY(m), cx = m.x(), cz = m.z(), half = m.r() + 2;
                if (m.altar() != null) {
                    cx = (m.x() + m.altar().x()) / 2;
                    cz = (m.z() + m.altar().z()) / 2;
                    half = (int) Math.hypot(m.x() - m.altar().x(), m.z() - m.altar().z()) / 2 + Math.max(m.r(), m.altar().r()) + 2;
                }
                javax.imageio.ImageIO.write(SilvaraGameTests.iso(cx, cz, half, b - 8, Math.min(b + Monuments.TOP, 255), false, 3), "png", new java.io.File(dir, "monument_" + m.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("建造物の絵を書けない: {}", e.toString());
        }
    }
}
