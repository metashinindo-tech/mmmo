package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Paths;
import com.mmmo.world.SilvaraLayout;
import com.mmmo.world.WorldShape;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 都シルヴァラ(P4 の見本): 巨木・展望台・建物・通りが揃い、全部の建物と展望台へ歩いて行ける。見た目の確認用の絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SilvaraGameTests {

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void silvaraIsBuilt(GameTestHelper helper) {
        render();
        int cx = SilvaraLayout.CX, cz = SilvaraLayout.CZ, g = SilvaraLayout.G;
        int tx = cx + SilvaraLayout.TREE_U, tz = cz + SilvaraLayout.TREE_V;
        // 巨木: 幹、根元のうろの祠、展望台、樹冠
        T.check(WorldShape.blockAt(tx, g + 30, tz).is(Blocks.DARK_OAK_LOG) || WorldShape.blockAt(tx, g + 30, tz).is(Blocks.MOSS_BLOCK), "巨木の幹が無い");
        T.check(WorldShape.blockAt(tx, g + 1, tz - 2).is(Blocks.CHISELED_STONE_BRICKS) && WorldShape.blockAt(tx, g + 3, tz).isAir(), "根元の祠が無い");
        T.check(WorldShape.blockAt(tx + 15, g + SilvaraLayout.DECK, tz).is(Blocks.SPRUCE_PLANKS), "展望台が無い");
        int leaves = 0;
        for (int dx = -24; dx <= 24; dx += 3) for (int dz = -24; dz <= 24; dz += 3) {
            BlockState s = WorldShape.blockAt(tx + dx, g + SilvaraLayout.CROWN_Y, tz + dz);
            if (s.is(Blocks.DARK_OAK_LEAVES) || s.is(Blocks.AZALEA_LEAVES) || s.is(Blocks.FLOWERING_AZALEA_LEAVES)) leaves++;
        }
        T.check(leaves > 120, "樹冠が薄い: " + leaves);
        // 転移地点は今のまま
        T.check(WorldShape.blockAt(cx, g + 1, cz).is(Blocks.LODESTONE) && WorldShape.open(cx, g + 1, cz + 1), "転移地点が無い");
        // 展望台から階段だけで広場へ下りられる(飛び降りは 3 段まで)
        BlockPos deck = new BlockPos(tx, g + SilvaraLayout.DECK + 1, tz - 15);
        T.check(WorldShape.open(deck.getX(), deck.getY(), deck.getZ()), "展望台に立てない");
        int steps = Paths.walk(deck, cx, cz + 1, 0);
        T.check(steps > 150, "展望台から階段で下りられない: " + steps);
        // 建物(作り直し 2026-11-18): 戸口と人の立つ所へ広場から歩ける、人は床の上、部屋ごとの家具、屋根、NPC の場所が型と合う
        BlockPos plaza = new BlockPos(cx, g + 1, cz + 1);
        var plan = SilvaraLayout.PLAN;
        T.check(plan.buildings.size() >= 60, "建物が少ない: " + plan.buildings.size());
        for (com.mmmo.world.Town1.B b : plan.buildings) {
            for (com.mmmo.world.Town1.Door d : b.doors()) T.check(Paths.walk(plaza, cx + d.ou(), cz + d.ov(), 1) >= 0, b.id() + " の戸口へ行けない");
            for (var e : b.spots().entrySet()) {
                var sp = e.getValue();
                int x = cx + sp.u(), y = g + sp.y(), z = cz + sp.v();
                T.check(WorldShape.open(x, y, z), e.getKey() + " の立つ所が空いていない");
                T.check(Paths.walk(plaza, x, z, 1) >= 0, "広場から " + e.getKey() + " へ行けない");
            }
            for (com.mmmo.world.Town1.Room r : b.rooms()) {
                int n = 0;
                for (int u = r.u0(); u <= r.u1(); u++) for (int v = r.v0(); v <= r.v1(); v++) for (int y = r.y(); y <= r.y() + 1; y++) {
                    BlockState st = WorldShape.blockAt(cx + u, g + y, cz + v);
                    if (!st.isAir() && TownGameTests.furniture(st)) n++;
                }
                T.check(n >= 3, b.id() + " の " + r.role() + " に家具が少ない: " + n);
            }
            int mu = (b.u0() + b.u1()) / 2, mv = (b.v0() + b.v1()) / 2;
            boolean roofed = false;
            for (int y = g + 3; y <= g + b.top() && !roofed; y++) roofed = !WorldShape.blockAt(cx + mu, y, cz + mv).isAir();
            T.check(roofed || b.id().startsWith("market"), b.id() + " に屋根が無い");
        }
        for (String id : new String[] {"yunis", "elsa", "faro", "iris", "bran", "galen", "berta", "neri", "oska", "viktor"}) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + id + ".json").getAsJsonObject();
            int[] sp = plan.spot(id);
            T.check(sp != null && o.get("x").getAsInt() == sp[0] && o.get("y").getAsInt() == sp[1] && o.get("z").getAsInt() == sp[2], id + " の場所が型と違う");
        }
        // 大通り(幅 7)は西の門から東の門まで空いている(広場の中を除く)
        for (int u = -80; u <= 80; u += 4) for (int v = -3; v <= 3; v++) if (Math.abs(u) > 13)
            T.check(WorldShape.open(cx + u, g + 1, cz + v) || WorldShape.blockAt(cx + u, g + 1, cz + v).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty(),
                    "大通りが塞がっている: " + u + "," + v);
        T.check(WorldShape.PALETTE.contains(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("handcrafted", "oak_chair"))),
                "Handcrafted の家具が作り直しの一覧に無い");
        int furniture = 0, props = 0;
        java.util.Set<net.minecraft.world.level.block.Block> ground = new java.util.HashSet<>();
        for (int dx = -84; dx <= 84; dx++) for (int dz = -84; dz <= 84; dz++) {
            if (dx * dx + dz * dz > 84 * 84) continue;
            BlockState[] col = WorldShape.column(cx + dx, cz + dz);
            BlockState s = col[g + 1 - WorldShape.MIN_Y];
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("handcrafted")) furniture++;
            if (s.is(Blocks.COMPOSTER) || s.is(Blocks.HAY_BLOCK) || s.is(Blocks.WHEAT) || s.is(Blocks.CARROTS) || s.is(Blocks.SPRUCE_LOG)) props++;
            ground.add(col[g - WorldShape.MIN_Y].getBlock());
        }
        T.check(furniture >= 80, "家具が少ない: " + furniture);
        T.check(props >= 60, "通りと裏庭の物が少ない: " + props);
        T.check(ground.contains(Blocks.COARSE_DIRT) && ground.contains(Blocks.MOSS_BLOCK) && ground.contains(Blocks.GRAVEL), "地面が単調: " + ground.size());
        // 家の外観の型は 6 つとも使う(依頼者の決定 2026-11-12)
        java.util.Set<String> styles = new java.util.HashSet<>();
        for (var e : T.resourceJson("/mmmo_stamps/silvara.json").getAsJsonObject().getAsJsonArray("buildings"))
            if (e.getAsJsonObject().has("style")) styles.add(e.getAsJsonObject().get("style").getAsString());
        T.check(styles.size() == 6, "家の型が足りない: " + styles);
        helper.succeed();
    }

    /** 拠点の中(半径 r)の {家具の数(Handcrafted), 通りと裏庭の物の数, 地面のブロックの種類のうち 粗い土・苔・砂利・ポドゾル・根の張った土 の数}。 */
    static int[] detail(int cx, int cz, int g, int r) {
        int furniture = 0, props = 0;
        java.util.Set<net.minecraft.world.level.block.Block> ground = new java.util.HashSet<>();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (dx * dx + dz * dz > r * r) continue;
            BlockState[] col = WorldShape.column(cx + dx, cz + dz);
            // 段のある拠点もあるので、地面から上の 20 段を見る(列ごとに 1 つ数える)
            boolean f = false, pr = false;
            for (int y = g - 1; y <= g + 20; y++) {
                BlockState s = col[y - WorldShape.MIN_Y];
                if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("handcrafted")) f = true;
                if (s.is(Blocks.COMPOSTER) || s.is(Blocks.HAY_BLOCK) || s.is(Blocks.WHEAT) || s.is(Blocks.CARROTS) || s.is(Blocks.POTATOES) || s.is(Blocks.WHITE_STAINED_GLASS_PANE)
                        || s.is(Blocks.FARMLAND) || s.is(Blocks.SPRUCE_FENCE)) pr = true;
                ground.add(s.getBlock());
            }
            if (f) furniture++;
            if (pr) props++;
        }
        int kinds = 0;
        for (net.minecraft.world.level.block.Block b : new net.minecraft.world.level.block.Block[] {Blocks.COARSE_DIRT, Blocks.MOSS_BLOCK, Blocks.GRAVEL, Blocks.PODZOL,
                Blocks.ROOTED_DIRT}) if (ground.contains(b)) kinds++;
        return new int[] {furniture, props, kinds};
    }

    /** 斜め上から見た絵(南東と南西から)。mmmo.preview が決まっている時だけ。 */
    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            ImageIO.write(iso(SilvaraLayout.CX, SilvaraLayout.CZ, 100, SilvaraLayout.G - 4, SilvaraLayout.G + 140, false, 3), "png", new File(dir, "silvara_iso_se.png"));
            ImageIO.write(iso(SilvaraLayout.CX, SilvaraLayout.CZ, 100, SilvaraLayout.G - 4, SilvaraLayout.G + 140, true, 3), "png", new File(dir, "silvara_iso_sw.png"));
            ImageIO.write(iso(SilvaraLayout.CX + SilvaraLayout.TREE_U, SilvaraLayout.CZ + SilvaraLayout.TREE_V, 46, SilvaraLayout.G - 2, SilvaraLayout.G + 140, false, 4), "png",
                    new File(dir, "silvara_tree.png"));
            ImageIO.write(iso(SilvaraLayout.CX + 50, SilvaraLayout.CZ + 10, 42, SilvaraLayout.G - 2, SilvaraLayout.G + 30, false, 6), "png", new File(dir, "silvara_houses_e.png"));
            ImageIO.write(iso(SilvaraLayout.CX - 50, SilvaraLayout.CZ + 10, 42, SilvaraLayout.G - 2, SilvaraLayout.G + 30, true, 6), "png", new File(dir, "silvara_houses_w.png"));
            // 家の中と通りの物(床から 3 段だけ)
            ImageIO.write(iso(SilvaraLayout.CX + 40, SilvaraLayout.CZ - 4, 16, SilvaraLayout.G - 1, SilvaraLayout.G + 3, false, 12), "png", new File(dir, "silvara_inside.png"));
            ImageIO.write(iso(SilvaraLayout.CX, SilvaraLayout.CZ + 18, 22, SilvaraLayout.G - 1, SilvaraLayout.G + 4, false, 10), "png", new File(dir, "silvara_market.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("シルヴァラの絵を書けない: {}", e.toString());
        }
    }

    private static int color(BlockState s, float shade) {
        int rgb;
        if (s.is(Blocks.WATER)) rgb = 0x3F76E4;
        else {
            MapColor c = s.getMapColor(null, null);
            rgb = c == null ? 0x808080 : c.col;
        }
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * shade)), gg = Math.min(255, (int) (((rgb >> 8) & 255) * shade)), b = Math.min(255, (int) ((rgb & 255) * shade));
        return (r << 16) | (gg << 8) | b;
    }

    private static boolean hides(BlockState s) {
        return s != null && !s.isAir() && !s.is(Blocks.BARRIER) && s.canOcclude();
    }

    /** 等角の絵。flip = 南西から見る。a = 1 ブロックの横幅の半分(画素)。 */
    static BufferedImage iso(int cx, int cz, int half, int y0, int y1, boolean flip, int a) {
        int n = half * 2 + 1, hh = y1 - y0 + 1;
        BlockState[][][] box = new BlockState[n][n][];
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
            BlockState[] col = WorldShape.column(cx - half + i, cz - half + j);
            box[i][j] = java.util.Arrays.copyOfRange(col, y0 - WorldShape.MIN_Y, y1 - WorldShape.MIN_Y + 1);
        }
        int w = n * 2 * a + 4, h = n * a + hh * a + 4;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = img.createGraphics();
        gr.setColor(new Color(0xBFD9F0));
        gr.fillRect(0, 0, w, h);
        for (int depth = 0; depth <= 2 * (n - 1); depth++) {
            for (int i = Math.max(0, depth - (n - 1)); i <= Math.min(n - 1, depth); i++) {
                int j = depth - i;
                int bi = flip ? n - 1 - i : i;
                for (int y = 0; y < hh; y++) {
                    BlockState s = box[bi][j][y];
                    if (s == null || s.isAir() || s.is(Blocks.BARRIER)) continue;
                    BlockState up = y + 1 < hh ? box[bi][j][y + 1] : null;
                    BlockState south = j + 1 < n ? box[bi][j + 1][y] : null;
                    int si = flip ? bi - 1 : bi + 1;
                    BlockState side = si >= 0 && si < n ? box[si][j][y] : null;
                    int sx = (i - j) * a + n * a + 2, sy = (i + j) * a / 2 - (y + 1) * a + hh * a + 2;
                    if (!hides(up)) {
                        gr.setColor(new Color(color(s, 1.0F)));
                        gr.fillPolygon(new int[] {sx, sx + a, sx, sx - a}, new int[] {sy - a / 2, sy, sy + a / 2, sy}, 4);
                    }
                    if (!hides(south)) {
                        gr.setColor(new Color(color(s, 0.78F)));
                        gr.fillPolygon(new int[] {sx - a, sx, sx, sx - a}, new int[] {sy, sy + a / 2, sy + a / 2 + a, sy + a}, 4);
                    }
                    if (!hides(side)) {
                        gr.setColor(new Color(color(s, 0.62F)));
                        gr.fillPolygon(new int[] {sx, sx + a, sx + a, sx}, new int[] {sy + a / 2, sy, sy + a, sy + a / 2 + a}, 4);
                    }
                }
            }
        }
        gr.dispose();
        return img;
    }
}
