package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.NoctiaLayout;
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

/** 都ノクティア(町割り A 双子の岸): 運河・橋・施設・家並み・死者の街が揃い、広場から全部の建物と礼拝堂と門へ歩いて行ける。見た目の確認用の絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NoctiaGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void noctiaIsBuilt(GameTestHelper helper) {
        render();
        int cx = NoctiaLayout.CX, cz = NoctiaLayout.CZ, g = NoctiaLayout.G;
        T.check(WorldShape.blockAt(cx, g + 1, cz).is(Blocks.LODESTONE) && WorldShape.open(cx, g + 1, cz + 1), "転移地点が無い");
        // 運河(水面は海の高さ)と 3 つの橋
        int cv = cz + NoctiaLayout.CANAL_V;
        T.check(WorldShape.blockAt(cx + 30, WorldShape.SEA, cv).is(Blocks.WATER), "運河に水が無い");
        T.check(WorldShape.blockAt(cx + 30, g, cv).isAir(), "運河の上が塞がっている");
        for (int bu : new int[] {0, -NoctiaLayout.SIDE_BRIDGE, NoctiaLayout.SIDE_BRIDGE}) {
            T.check(!WorldShape.blockAt(cx + bu, g, cv).isAir() && WorldShape.open(cx + bu, g + 1, cv), "橋が無い: " + bu);
        }
        T.check(WorldShape.blockAt(cx, g + 8, cv).is(Blocks.DEEPSLATE_TILES), "送りの橋に屋根が無い");
        // 広場から: 全部の建物の中、礼拝堂、北と西の門の外、南岸の塀の門
        BlockPos plaza = new BlockPos(cx, g + 1, cz + 1);
        int houses = 0, sold = 0;
        for (NoctiaLayout.Building b : NoctiaLayout.BUILDINGS) {
            int[] c = b.center();
            int x = cx + c[0], z = cz + c[1];
            if (b.kind() != NoctiaLayout.Kind.HALL) {
                boolean roofed = false;
                for (int y = g + b.floor() + b.h() + 1; y <= g + b.floor() + b.h() + 16; y++) roofed |= !WorldShape.blockAt(x, y, z).isAir();
                T.check(roofed, b.id() + " に屋根が無い");
                T.check(WorldShape.blockAt(x, g + b.floor() + 1, z).isAir(), b.id() + " の中が空いていない");
            }
            T.check(Paths.walk(plaza, x, z, 1) >= 0, b.id() + " へ行けない");
            if (b.kind() == NoctiaLayout.Kind.HOUSE) houses++;
            if (b.kind() == NoctiaLayout.Kind.SOLD) sold++;
        }
        T.check(houses >= 40, "家並みが少ない: " + houses);
        T.check(sold == 4, "売り家の数: " + sold);
        T.check(Paths.walk(plaza, cx, cz - NoctiaLayout.R + 2, 0) >= 0, "北の門から出られない");
        T.check(Paths.walk(plaza, cx - NoctiaLayout.R + 2, cz, 0) >= 0, "西の門から出られない");
        T.check(Paths.walk(plaza, cx + NoctiaLayout.R - 2, cz, 0) >= 0, "東の門から出られない");
        // 死者の街: 霊廟の数と型、礼拝堂の鐘楼
        T.check(NoctiaLayout.TOMBS.size() >= 60, "霊廟が少ない: " + NoctiaLayout.TOMBS.size());
        java.util.Set<NoctiaLayout.TombType> types = java.util.EnumSet.noneOf(NoctiaLayout.TombType.class);
        for (NoctiaLayout.Tomb t : NoctiaLayout.TOMBS) types.add(t.type());
        T.check(types.size() == NoctiaLayout.TombType.values().length, "霊廟の型が足りない: " + types);
        int souls = 0;
        for (int dx = -60; dx <= 60; dx++) for (int dz = NoctiaLayout.QUAY_S; dz <= 84; dz++) {
            net.minecraft.world.level.block.state.BlockState[] col = WorldShape.column(cx + dx, cz + dz);
            for (int y = g + 1; y <= g + 40; y++) if (col[y - WorldShape.MIN_Y].is(Blocks.SOUL_LANTERN)) souls++;
        }
        T.check(souls >= 30, "死者の街の魂の灯りが少ない: " + souls);
        // 密度と情報量: 家具・通りと裏庭の物・地面のばらつき
        int[] d = SilvaraGameTests.detail(cx, cz, g, 80);
        T.check(d[0] >= 80, "家具が少ない: " + d[0]);
        T.check(d[2] >= 3, "地面が単調: " + d[2]);
        helper.succeed();
    }

    /** 立面図: u0〜u1 の各列を、v = from から step の向きに to まで見て、最初に当たったブロックの色(遠いほど暗く)。 */
    private static java.awt.image.BufferedImage elevation(int cx, int cz, int u0, int u1, int from, int to, int step, int y0, int y1, int s) {
        int w = (u1 - u0 + 1) * s, h = (y1 - y0 + 1) * s;
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.util.Map<Integer, net.minecraft.world.level.block.state.BlockState[]> cols = new java.util.HashMap<>();
        for (int u = u0; u <= u1; u++) for (int y = y0; y <= y1; y++) {
            int rgb = 0xBFD9F0;
            for (int v = from, n = 0; step > 0 ? v <= to : v >= to; v += step, n++) {
                final int fu = u, fv = v;
                net.minecraft.world.level.block.state.BlockState[] col = cols.computeIfAbsent(fu * 4096 + fv, k -> WorldShape.column(cx + fu, cz + fv).clone());
                net.minecraft.world.level.block.state.BlockState b = col[y - WorldShape.MIN_Y];
                if (b.isAir()) continue;
                int c = b.is(Blocks.WATER) ? 0x3F76E4 : b.getMapColor(null, null) == null ? 0x808080 : b.getMapColor(null, null).col;
                float f = Math.max(0.45F, 1.0F - n * 0.03F);
                rgb = ((int) (((c >> 16) & 255) * f) << 16) | ((int) (((c >> 8) & 255) * f) << 8) | (int) ((c & 255) * f);
                break;
            }
            for (int a = 0; a < s; a++) for (int bb = 0; bb < s; bb++) img.setRGB((u - u0) * s + a, (y1 - y) * s + bb, rgb);
        }
        return img;
    }

    /** 斜め上から見た絵。mmmo.preview が決まっている時だけ。 */
    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = NoctiaLayout.CX, cz = NoctiaLayout.CZ, g = NoctiaLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 96, g - 9, g + 40, false, 3), "png", new File(dir, "noctia_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 96, g - 9, g + 40, true, 3), "png", new File(dir, "noctia_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz + NoctiaLayout.CANAL_V, 32, g - 9, g + 14, false, 6), "png", new File(dir, "noctia_canal.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz + 60, 34, g - 2, g + 40, false, 6), "png", new File(dir, "noctia_necropolis.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz - 20, 34, g - 2, g + 40, false, 6), "png", new File(dir, "noctia_square.png"));
            ImageIO.write(SilvaraGameTests.iso(cx - 50, cz, 30, g - 2, g + 22, true, 6), "png", new File(dir, "noctia_houses_w.png"));
            // 正面の立面: 礼拝堂を北から、運河沿いの家並みを南(運河の上)から
            ImageIO.write(elevation(cx, cz, -16, 16, 50, 84, 1, g - 1, g + 47, 8), "png", new File(dir, "noctia_chapel_front.png"));
            ImageIO.write(elevation(cx, cz, -84, 84, NoctiaLayout.QUAY_N - 1, -12, -1, g - 1, g + 24, 4), "png", new File(dir, "noctia_canal_front.png"));
            ImageIO.write(elevation(cx, cz, -30, 30, -2, -45, -1, g - 1, g + 40, 6), "png", new File(dir, "noctia_guild_front.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ノクティアの絵を書けない: {}", e.toString());
        }
    }
}
