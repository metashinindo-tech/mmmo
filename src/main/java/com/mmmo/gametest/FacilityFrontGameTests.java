package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.CraftSites;
import com.mmmo.world.FacilityFronts;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldShape;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 施設の入口(2026-11-25。world/FacilityFronts)と、施設の中の生産台(world/CraftSites)。
 * 戸口: 幅 3・高さ 3 の開いた口(角の柱と、脇に家具のある所は広げないので 7 割以上)、上に役目の色の看板。町の施設の多くに戸口が見つかる。広場から戸口の外へ歩ける。
 * 生産台: 鍛冶台は鍛冶屋のある町では鍛冶屋の中。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FacilityFrontGameTests {

    private FacilityFrontGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void facilityDoorsAndStations(GameTestHelper helper) {
        int facilities = 0, withDoor = 0;
        Map<String, int[]> perRole = new HashMap<>();
        for (FacilityFronts.Facility f : FacilityFronts.all()) {
            facilities++;
            int[] c = perRole.computeIfAbsent(f.role(), k -> new int[2]);
            c[0]++;
            if (!f.fronts().isEmpty()) {
                withDoor++;
                c[1]++;
            }
        }
        StringBuilder stats = new StringBuilder();
        perRole.forEach((r, c) -> stats.append(r).append(' ').append(c[1]).append('/').append(c[0]).append(", "));
        T.check(facilities > 60 && withDoor >= facilities * 6 / 10, "戸口の見つかった施設: " + withDoor + "/" + facilities + " (" + stats + ")");
        int wide = 0, signs = 0, walk = 0, wideReach = 0;
        for (FacilityFronts.Front fr : FacilityFronts.fronts()) {
            Direction p = fr.out().getClockWise();
            for (int k = 0; k < 3; k++) T.check(WorldShape.blockAt(fr.x(), fr.y() + k, fr.z()).isAir(), fr + ": 戸口が開いていない(" + k + " 段目)");
            T.check(WorldShape.solid(WorldShape.blockAt(fr.x(), fr.y() - 1, fr.z())), fr + ": 戸口の床が無い");
            // 口の幅: 真ん中から横へ続く、高さ 3 の空いた列の数
            int width = 1;
            for (int s = -1; s <= 1; s += 2) {
                for (int n = 1; n <= 3; n++) {
                    boolean open = true;
                    for (int k = 0; k < 3; k++) open &= WorldShape.blockAt(fr.x() + p.getStepX() * s * n, fr.y() + k, fr.z() + p.getStepZ() * s * n).isAir();
                    if (!open) break;
                    width++;
                }
            }
            if (width >= 3) wide++;
            boolean reach = false;
            Block wool = FacilityFronts.wool(fr.role());
            int ox = fr.x() + fr.out().getStepX(), oz = fr.z() + fr.out().getStepZ();
            boolean sign = false;
            for (int s = -1; s <= 1; s += 2)
                sign |= wool != null && (WorldShape.blockAt(ox + p.getStepX() * s, fr.y() + 3, oz + p.getStepZ() * s).is(wool) || WorldShape.blockAt(fr.x() + p.getStepX() * s, fr.y() + 3, fr.z() + p.getStepZ() * s).is(wool));
            if (sign) signs++;
            String town = null;
            for (FacilityFronts.Facility f : FacilityFronts.all()) if (f.fronts().contains(fr)) town = f.town();
            TravelPoints.Point pt = TravelPoints.plaza(town);
            if (pt != null && Paths.walk(new BlockPos(pt.x(), pt.y(), pt.z() + 1), ox, oz, 1) >= 0) {
                walk++;
                reach = true;
                if (width >= 3) wideReach++;
            }
        }
        int n = FacilityFronts.fronts().size();
        // 表の入口(広場から歩いて着ける口)は幅 3。裏庭・作業場への口は、角や炉の脇で広げられない物がある
        T.check(wideReach >= walk * 7 / 10, "幅 3 の表の入口: " + wideReach + "/" + walk + "(全部の口 " + wide + "/" + n + ")");
        T.check(signs >= n * 8 / 10, "看板: " + signs + "/" + n);      // 軒が低く、外も壁の面も空いていない口には出さない
        T.check(walk >= n * 8 / 10, "広場から戸口へ歩ける: " + walk + "/" + n);
        // 生産台: 鍛冶屋のある町の鍛冶台は、その鍛冶屋の中
        int inSmith = 0, smithTowns = 0;
        for (CraftSites.Station s : CraftSites.all()) {
            if (s.line() != com.mmmo.craft.CraftLine.SMITH) continue;
            FacilityFronts.Facility smith = null;
            for (FacilityFronts.Facility f : FacilityFronts.all()) if (f.town().equals(s.point()) && f.role().equals("smith") && f.inside().size() >= 6) smith = f;
            if (smith == null) continue;
            smithTowns++;
            for (FacilityFronts.Facility f : FacilityFronts.all())
                if (f.town().equals(s.point()) && f.role().equals("smith") && f.inside().contains(((long) s.x() << 32) ^ (s.z() & 0xFFFFFFFFL)) && f.y() == s.y()) {
                    inSmith++;
                    break;
                }
        }
        T.check(smithTowns > 10 && inSmith >= smithTowns * 8 / 10, "鍛冶屋の中の鍛冶台: " + inSmith + "/" + smithTowns);
        helper.succeed();
    }
}
