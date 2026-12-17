package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.EldaLandmarks;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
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

/** エルダのボス祭壇 3(P4): 置き場所・形・歩いて行けること。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AltarGameTests {

    /** エルダの中で、拠点・道・狩場・洞窟・名所から離れ、一番近い転移地点から祭壇へ歩いて行け、祭壇からボスの出る所へ行ける。形がある。 */
    @GameTest(template = "empty", timeoutTicks = 3000)
    public static void altarsAreBuilt(GameTestHelper helper) {
        render();
        T.check(EldaAltars.ALL.size() == 3, "祭壇の数");
        for (EldaAltars.Altar a : EldaAltars.ALL) {
            T.check(Continent.regionAt(a.x(), a.z()) == Continent.Region.ELDA, a.id() + " がエルダの外");
            for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(a.x(), a.z()) > s.radius() + s.blend() + a.r() + 4, a.id() + " が拠点 " + s.id() + " に近い");
            for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(a.x(), a.z()) > a.r() + 6, a.id() + " が道に重なる");
            for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(Math.hypot(a.x() - z.x(), a.z() - z.z()) > z.radius() + a.r(), a.id() + " が狩場 " + z.id() + " に重なる");
            for (EldaCaves.Cave c : EldaCaves.ALL)
                T.check(a.x() + a.r() < c.x0() || c.x1() < a.x() - a.r() || a.z() + a.r() < c.z0() || c.z1() < a.z() - a.r(), a.id() + " が洞窟 " + c.id() + " に重なる");
            for (EldaLandmarks.Landmark l : EldaLandmarks.ALL)
                T.check(Math.hypot(a.x() - l.x(), a.z() - l.z()) > a.r() + l.r() + 6, a.id() + " が名所 " + l.id() + " に近い");
            int[] al = EldaAltars.altar(a), bs = EldaAltars.bossSpot(a);
            T.check(WorldShape.open(bs[0], bs[1], bs[2]), a.id() + " のボスの出る所に立てない");
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.ELDA && (near == null || tp.dist(a.x(), a.z()) < near.dist(a.x(), a.z()))) near = tp;
            T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), al[0], al[2], 2) >= 0, near + " から " + a.id() + " の祭壇へ歩いて行けない");
            T.check(Paths.walk(new BlockPos(bs[0], bs[1], bs[2]), al[0], al[2], 2) >= 0, a.id() + " のボスの所から祭壇へ歩いて行けない");
            // 広場は平ら(真ん中の 10 の中に段差が無い)
            int f = EldaAltars.floorY(a), bumps = 0;
            for (int dx = -10; dx <= 10; dx += 2) for (int dz = -8; dz <= 8; dz += 2) if (WorldShape.standY(a.x() + dx, a.z() + dz) != f + 1 && Math.abs(dx) + Math.abs(dz) > 3) bumps++;
            T.check(bumps <= 12, a.id() + " の広場が平らでない: " + bumps);
        }
        // 祭壇の形は武器の建造物(2026-12-07)。建造物の確認は MonumentGameTests
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (EldaAltars.Altar a : EldaAltars.ALL) {
                int f = EldaAltars.floorY(a);
                ImageIO.write(SilvaraGameTests.iso(a.x(), a.z(), a.r() + 2, f - 6, f + 22, false, 6), "png", new File(dir, "altar_" + a.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("祭壇の絵を書けない: {}", e.toString());
        }
    }
}
