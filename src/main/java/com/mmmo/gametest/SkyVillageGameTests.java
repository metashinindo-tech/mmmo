package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.GlacierVillages;
import com.mmmo.world.Paths;
import com.mmmo.world.SkyVillage;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 天巣の隠れ里: 頂は平らで、周りの土地よりずっと高い崖(歩いて登れない)。建物は頂の上。ほかの拠点・狩場・道と重ならない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkyVillageGameTests {

    @GameTest(template = "empty", batch = "moth_swarm", timeoutTicks = 400)
    public static void skyVillageCliff(GameTestHelper helper) {
        int x = SkyVillage.X, z = SkyVillage.Z;
        T.check(WorldShape.height(x, z) == SkyVillage.TOP_Y, "頂の高さ: " + WorldShape.height(x, z));
        // 裾の外(崖の下から 30 ブロックまで)の土地は、頂より十分低い
        int high = 0;
        double foot = SkyVillage.R + SkyVillage.NOISE + SkyVillage.SKIRT + 2;
        for (int a = 0; a < 360; a += 10) {
            for (double d = foot; d <= foot + 30; d += 3) {
                int px = (int) Math.round(x + Math.cos(Math.toRadians(a)) * d), pz = (int) Math.round(z + Math.sin(Math.toRadians(a)) * d);
                high = Math.max(high, WorldShape.height(px, pz));
            }
        }
        T.check(high < SkyVillage.TOP_Y - 25, "周りの土地が高すぎる(歩いて登れるかもしれない): " + high);
        // 崖の下から頂へは歩いて行けない
        int bx = x + 70, bz = z;
        T.check(Paths.walk(new BlockPos(bx, WorldShape.standY(bx, bz), bz), x, z, 3) < 0, "崖の下から頂へ歩いて登れる");
        // 建物は頂の上、NPC は建物の中
        for (GlacierVillages.Hut b : SkyVillage.HUTS)
            for (int px = b.x0() - 1; px <= b.x1() + 1; px++)
                for (int pz = b.z0() - 1; pz <= b.z1() + 1; pz++)
                    T.check(SkyVillage.covers(px, pz), b.id() + " が頂からはみ出す: " + px + ", " + pz);
        for (String h : new String[] {"sky_elder", "sky_shop", "sky_rider"}) {
            int[] s = SkyVillage.npcSpot(h);
            T.check(SkyVillage.hut(h).foot(s[0], s[2]) && s[1] == SkyVillage.TOP_Y + 1, h + " の NPC の場所が建物の外");
            T.check(WorldShape.open(s[0], s[1], s[2]), h + " の NPC の場所に立てない");
        }
        // ほかの拠点・狩場・道と重ならない
        double reach = SkyVillage.R + SkyVillage.NOISE + SkyVillage.SKIRT;
        for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(x, z) > s.radius() + s.blend() + reach, "拠点 " + s.id() + " と重なる");
        for (WorldLayout.Zone zn : WorldLayout.ZONES) T.check(Math.hypot(x - zn.x(), z - zn.z()) > zn.radius() + reach, "狩場 " + zn.id() + " と重なる");
        T.check(WorldLayout.clearance(x, z, 200) > reach, "道と重なる");
        helper.succeed();
    }
}
