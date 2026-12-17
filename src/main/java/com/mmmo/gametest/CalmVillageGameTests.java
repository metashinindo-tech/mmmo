package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.CalmVillages;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** カルムの村 5 つ(P4 第2章): 転移地点があり、村ごとの見どころ(竪穴の底・横穴、倉の中庭と倉、天幕、貯水槽と家、遺跡の門の前)へ転移地点から歩いて行け、外の道から着ける。絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CalmVillageGameTests {

    /** 外の道の、村へつなぐ端(x, z)。 */
    private static int[] roadEnd(String id) {
        return switch (id) {
            case "hufra" -> new int[] {-1000, -3350};
            case "garfa" -> new int[] {-1660, -3698};
            case "azal" -> new int[] {-1722, -3724};
            case "hawa" -> new int[] {-700, -3400};
            default -> new int[] {-1380, -3682};
        };
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void calmVillagesAreBuilt(GameTestHelper helper) {
        render();
        for (CalmVillages.Village vg : CalmVillages.ALL) {
            int cx = vg.cx(), cz = vg.cz(), g = vg.g();
            T.check(Continent.regionAt(cx, cz) == Continent.Region.CALM, vg.id() + " がカルムに無い");
            T.check(WorldShape.blockAt(cx + vg.lodeU(), g + 1, cz + vg.lodeV()).isAir(), vg.id() + " の転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
            BlockPos lode = new BlockPos(cx + vg.lodeU(), g + 1, cz + vg.lodeV() + 1);
            T.check(WorldShape.open(lode.getX(), lode.getY(), lode.getZ()), vg.id() + " の転移地点の脇に立てない");
            for (int[] t : CalmVillages.targets(vg)) {
                int y = g + t[2] + 1;
                T.check(WorldShape.open(cx + t[0], y, cz + t[1]), vg.id() + " の " + t[0] + "," + t[1] + " に立てない");
                T.check(Paths.walk(lode, cx + t[0], cz + t[1], 0) >= 0, vg.id() + " の " + t[0] + "," + t[1] + " へ行けない");
            }
            // 建物(作り直し 2026-11-19: 型): 人の立つ所へ歩ける・部屋ごとに家具・NPC は型の所・全部の戸口へ歩ける
            String[] npcs = switch (vg.id()) {
                case "hufra" -> new String[] {"rania", "moussa"};
                case "garfa" -> new String[] {"mina", "yusuf"};
                case "azal" -> new String[] {"nadim", "aziz"};
                case "hawa" -> new String[] {"sami", "farah"};
                default -> new String[] {"tamar", "orhan"};
            };
            PlanChecks.check(CalmVillages.plan(vg), cx, g, cz, lode, npcs);
            PlanChecks.doors(CalmVillages.plan(vg), cx, cz, lode);
            int[] r = roadEnd(vg.id());
            BlockPos from = new BlockPos(r[0], WorldShape.standY(r[0], r[1]), r[1]);
            T.check(from.getY() > 0 && Paths.walk(from, lode.getX(), lode.getZ(), 2) >= 0, vg.id() + " へ外の道から行けない");
        }
        // 村ごとの見どころ
        int[] p = CalmVillages.PITS[0];
        int hx = CalmVillages.HUFRA.cx(), hz = CalmVillages.HUFRA.cz(), hg = CalmVillages.HUFRA.g();
        T.check(WorldShape.blockAt(hx + p[0], hg - 2, hz + p[1] + 2).isAir(), "ハフラの竪穴が無い");
        int sx = CalmVillages.SELKA.cx(), sz = CalmVillages.SELKA.cz(), sg = CalmVillages.SELKA.g();
        int gold = 0;
        for (int du = -4; du <= 4; du++) for (int y = sg - 6; y <= sg + 8; y++) if (WorldShape.blockAt(sx + du, y, sz + CalmVillages.DIG_GATE_V).is(Blocks.GOLD_BLOCK)) gold++;
        T.check(gold >= 10, "セルカの遺跡の門に紋が無い: " + gold);
        int wx = CalmVillages.HAWA.cx(), wz = CalmVillages.HAWA.cz(), wg = CalmVillages.HAWA.g();
        T.check(WorldShape.blockAt(wx + CalmVillages.CISTERN_U, wg, wz + CalmVillages.CISTERN_V).is(Blocks.WATER), "ハワの貯水槽に水が無い");
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (CalmVillages.Village vg : CalmVillages.ALL) {
                int below = vg == CalmVillages.HUFRA || vg == CalmVillages.SELKA ? 9 : 3;
                ImageIO.write(SilvaraGameTests.iso(vg.cx(), vg.cz(), 44, vg.g() - below, vg.g() + 22, false, 6), "png", new File(dir, "village_" + vg.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("カルムの村の絵を書けない: {}", e.toString());
        }
    }
}
