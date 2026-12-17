package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.MiokuriLayout;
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

/** 葬送の渡し場の町ミオクリ(町割り A 弔いの段): 川・段・浮き橋・施設・家並みが揃い、広場から全部の建物と東岸へ歩いて行ける。見た目の確認用の絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MiokuriGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void miokuriIsBuilt(GameTestHelper helper) {
        render();
        int cx = MiokuriLayout.CX, cz = MiokuriLayout.CZ, g = MiokuriLayout.G;
        int lx = cx + MiokuriLayout.LODE_U, lz = cz + MiokuriLayout.LODE_V;
        T.check(WorldShape.blockAt(lx, g + 1, lz).isAir() && WorldShape.open(lx, g + 1, lz + 1), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        // 川(町の中も外も水面は海の高さ)
        int rx = cx + (int) Math.round(MiokuriLayout.cu(21)), rz = cz + 21;
        T.check(WorldShape.blockAt(rx, WorldShape.SEA, rz).is(Blocks.WATER), "川に水が無い");
        int ox = cx + (int) Math.round(MiokuriLayout.cu(MiokuriLayout.R + 4)), oz = cz + MiokuriLayout.R + 4;
        T.check(WorldShape.blockAt(ox, WorldShape.SEA, oz).is(Blocks.WATER), "川が町の外へ続かない");
        // 段: 水際から町の高さまで 6 段
        int levels = 0;
        for (int du = -40; du <= 0; du++) {
            int x = rx + du;
            int top = -1;
            for (int y = g + 2; y >= WorldShape.SEA; y--) if (!WorldShape.blockAt(x, y, rz).isAir() && !WorldShape.blockAt(x, y, rz).is(Blocks.WATER)) { top = y; break; }
            if (top > WorldShape.SEA && top < g) levels |= 1 << (top - WorldShape.SEA);
        }
        T.check(Integer.bitCount(levels) >= 5, "段が足りない: " + Integer.toBinaryString(levels));
        // 広場から: 全部の建物の中、浮き橋を渡って東岸、街道の南北の出口
        BlockPos plaza = new BlockPos(lx, g + 1, lz + 1);
        int houses = 0;
        for (MiokuriLayout.Building b : MiokuriLayout.BUILDINGS) {
            int[] c = b.center();
            int x = cx + c[0], z = cz + c[1];
            boolean roofed = false;
            for (int y = g + b.h(); y <= g + b.h() + 12; y++) roofed |= !WorldShape.blockAt(x, y, z).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            T.check(WorldShape.blockAt(x, g + 1, z).isAir(), b.id() + " の中が空いていない");
            T.check(Paths.walk(plaza, x, z, 1) >= 0, b.id() + " へ行けない");
            if (b.kind() == MiokuriLayout.Kind.HOUSE) houses++;
        }
        T.check(houses >= 20, "家が少ない: " + houses);
        int ev = MiokuriLayout.EAST_ROAD_V, eu = (int) Math.round(MiokuriLayout.cu(ev)) + 25;
        T.check(Paths.walk(plaza, cx + eu, cz + ev, 1) >= 0, "浮き橋を渡って東岸へ行けない");
        T.check(Paths.walk(plaza, cx + (int) Math.round(-30.4 + 0.125 * 60), cz - 60, 2) >= 0, "街道の北へ出られない");
        T.check(Paths.walk(plaza, cx + (int) Math.round(-30.4 - 0.125 * 60), cz + 60, 2) >= 0, "街道の南へ出られない");
        int[] d = SilvaraGameTests.detail(cx, cz, g, 58);
        T.check(d[0] >= 30, "家具が少ない: " + d[0]);
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = MiokuriLayout.CX, cz = MiokuriLayout.CZ, g = MiokuriLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 10, g + 32, false, 4), "png", new File(dir, "miokuri_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 10, g + 32, true, 4), "png", new File(dir, "miokuri_iso_sw.png"));
            int gx = cx + (int) Math.round(MiokuriLayout.cu(MiokuriLayout.BRIDGE_V)) - 12;
            ImageIO.write(SilvaraGameTests.iso(gx, cz + MiokuriLayout.BRIDGE_V, 26, g - 10, g + 26, false, 7), "png", new File(dir, "miokuri_ghat.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ミオクリの絵を書けない: {}", e.toString());
        }
    }
}
