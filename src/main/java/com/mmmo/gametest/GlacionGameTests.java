package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.GlacionLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import java.io.File;
import java.util.EnumSet;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 都グラシオン(P4、グラシエ山脈): 石垣の 4 段、広場から大通りの石段だけで城の前まで登れ、全部の建物へ広場から歩いて行ける。
 * 東西南の門から外へ出られる。施設の決め手・家並み・雪と氷柱。見た目の確認用の絵を書く。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacionGameTests {

    private static final int CX = GlacionLayout.CX, CZ = GlacionLayout.CZ, G = GlacionLayout.G, STEP = GlacionLayout.STEP;

    @GameTest(template = "empty", timeoutTicks = 600, batch = "glacion")
    public static void glacionIsBuilt(GameTestHelper helper) {
        render();
        T.check(Continent.regionAt(CX, CZ) == Continent.Region.GLACIE, "グラシエの中でない");
        T.check(WorldShape.blockAt(CX, G + 1, CZ).is(Blocks.LODESTONE), "転移地点が無い");
        BlockPos plaza = new BlockPos(CX + 2, G + 1, CZ);
        T.check(WorldShape.open(plaza.getX(), plaza.getY(), plaza.getZ()), "広場に立てない");
        // 段は 4 つ(北ほど高い)。境は石垣
        int[][] at = {{2, 36}, {2, -40}, {2, -62}, {28, -80}};
        for (int k = 0; k < 4; k++) T.check(WorldShape.open(CX + at[k][0], G + STEP * k + 1, CZ + at[k][1]), "段 " + k + " の高さが違う");
        T.check(GlacionLayout.retaining(20, GlacionLayout.edge(1, 20) - 1), "1 段目と 2 段目の間に石垣が無い");
        // 広場から大通りの石段で城の扉の前へ登れる
        int keepDoorV = GlacionLayout.KEEP_S + 1;
        int steps = Paths.walk(plaza, CX, CZ + keepDoorV, 0);
        T.check(steps >= 80, "広場から城の前へ登れない: " + steps);
        // 東・西・南の門から外の道へ出られる
        int[][] out = {{-GlacionLayout.R - 4, GlacionLayout.HW_V}, {GlacionLayout.R + 4, GlacionLayout.HW_V}, {0, GlacionLayout.OV + GlacionLayout.R + 4}};
        for (int[] o : out) T.check(Paths.walk(plaza, CX + o[0], CZ + o[1], 2) >= 0, "門から外へ出られない: " + o[0] + "," + o[1]);
        // 城壁(門でない所は高い)
        int wv = GlacionLayout.OV + (int) Math.round(Math.sin(Math.toRadians(160)) * 91.5), wu = (int) Math.round(Math.cos(Math.toRadians(160)) * 91.5);
        int wt = GlacionLayout.top(wu, wv);
        for (int y = 1; y <= GlacionLayout.WALL_H; y++) T.check(!WorldShape.blockAt(CX + wu, wt + y, CZ + wv).isAir(), "城壁が無い: " + wu + "," + wv);
        // 全部の建物へ広場から行ける。屋根(墓地と取引所の柱の間は除く)
        Set<GlacionLayout.Style> styles = EnumSet.noneOf(GlacionLayout.Style.class);
        int houses = 0;
        int[] perLevel = new int[4];
        for (GlacionLayout.Building b : GlacionLayout.BUILDINGS) {
            int[] c = b.center();
            int x = CX + c[0], z = CZ + c[1], y = b.ground();
            if (b.kind() == GlacionLayout.Kind.HOUSE) {
                houses++;
                perLevel[b.level()]++;
                styles.add(b.style());
            }
            if (!b.id().equals("cemetery")) {
                boolean roofed = false;
                for (int i = y + b.h(); i <= y + b.h() + 30; i++) roofed |= !WorldShape.blockAt(x, i, z).isAir();
                T.check(roofed, b.id() + " に屋根が無い");
            }
            int[] d = b.outsideDoor();
            T.check(Paths.walk(plaza, CX + d[0], CZ + d[1], 1) >= 0, b.id() + " の戸口へ行けない");
        }
        T.check(houses >= 40, "家並みが少ない: " + houses);
        T.check(perLevel[0] >= 20 && perLevel[1] >= 5 && perLevel[2] >= 2, "段ごとの家: " + java.util.Arrays.toString(perLevel));
        T.check(styles.size() == 3, "家の型が足りない: " + styles);
        // 全部の階に家具と灯り(作り直し 2026-11-19)。上の階へは梯子。鍵守りの団長と伝令は兵舎の中
        java.util.List<String> bare = new java.util.ArrayList<>();
        for (GlacionLayout.Building b : GlacionLayout.BUILDINGS) {
            if (b.id().equals("cemetery") || b.id().equals("market") || b.id().equals("stable")) continue;
            int[] fl = GlacionLayout.floors(b);
            for (int f : fl) {
                int furn = 0, lamp = 0;
                for (int u = b.u0() + 1; u < b.u1(); u++) for (int v = b.v0() + 1; v < b.v1(); v++) {
                    for (int y = f + 1; y <= f + 2; y++) if (TownGameTests.furniture(WorldShape.blockAt(CX + u, b.ground() + y, CZ + v))) furn++;
                    for (int y = f + 1; y <= f + 6; y++) if (WorldShape.blockAt(CX + u, b.ground() + y, CZ + v).is(Blocks.LANTERN)) lamp++;
                }
                if (furn < 3 || lamp < 1) bare.add(b.id() + "@" + f + "(" + furn + "," + lamp + ")");
            }
            if (fl.length > 1 && !b.id().equals("inn") && !b.id().equals("appraiser")) {
                int[] ld = GlacionLayout.ladderCell(b);
                T.check(WorldShape.blockAt(CX + ld[0], b.ground() + fl[fl.length - 1], CZ + ld[1]).is(Blocks.LADDER), b.id() + " に上の階への梯子が無い");
            }
        }
        T.check(bare.isEmpty(), "家具か灯りの無い階: " + bare);
        for (String[] np : new String[][] {{"helga", "barracks"}, {"eirik", "barracks"}}) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + np[0] + ".json").getAsJsonObject();
            int x = o.get("x").getAsInt(), y = o.get("y").getAsInt(), z = o.get("z").getAsInt();
            GlacionLayout.Building b = GlacionLayout.building(np[1]);
            T.check(b.foot(x - CX, z - CZ) && y == b.ground() + 1 && WorldShape.open(x, y, z), np[0] + " が " + np[1] + " の中に立てない");
            T.check(Paths.walk(plaza, x, z, 1) >= 0, np[0] + " へ行けない");
        }
        // 施設の決め手
        T.check(count("weapon", 4, 8, Blocks.IRON_BLOCK) >= 3, "武器屋の剣の印が無い");
        T.check(count("smith", 1, 1, Blocks.LAVA_CAULDRON) >= 1 && count("smith", 1, 1, Blocks.ANVIL) >= 1, "鍛冶屋の炉と金床が無い");
        T.check(count("appraiser", 1, 13, Blocks.AMETHYST_CLUSTER) >= 2, "鑑定士の紫水晶が無い");
        T.check(count("bank", GlacionLayout.VAULT_FLOOR + 1, -1, Blocks.GOLD_BLOCK) >= 1, "銀行の金庫の扉が無い");
        T.check(count("market", 1, 1, Blocks.SPRUCE_SLAB) >= 12, "取引所の売り場が少ない");
        T.check(count("inn", GlacionLayout.INN_F3, GlacionLayout.INN_F3, Blocks.SPRUCE_PLANKS) >= 60, "宿の 3 階の床が無い");
        T.check(count("stable", 1, 1, Blocks.SPRUCE_FENCE_GATE) >= 4, "馬房の戸が無い");
        T.check(count("church", 3, 8, Blocks.LIGHT_BLUE_STAINED_GLASS) >= 8, "教会の窓が少ない");
        T.check(count("church", 1, 1, Blocks.DARK_OAK_STAIRS) >= 16, "教会の長椅子が少ない");
        T.check(count("church", GlacionLayout.CHURCH_TOWER + 1, GlacionLayout.CHURCH_TOWER + 12, Blocks.COBBLESTONE_WALL) >= 3, "鐘楼の十字が無い");
        T.check(count("cemetery", 1, 2, Blocks.COBBLESTONE_WALL) + count("cemetery", 1, 1, Blocks.MOSSY_COBBLESTONE_WALL) >= 30, "墓地が無い");
        T.check(count("guild", GlacionLayout.GUILD_TOWER + 1, GlacionLayout.GUILD_TOWER + 10, Blocks.LIGHTNING_ROD) >= 1, "ギルドの塔が無い");
        for (String id : new String[] {"house_lower_w", "house_lower_e", "house_mid", "house_upper"}) {
            GlacionLayout.Building h = GlacionLayout.building(id);
            int sale = 0;
            for (int u = h.u0() - 1; u <= h.u1() + 1; u++) for (int v = h.v0() - 1; v <= h.v1() + 1; v++)
                if (WorldShape.blockAt(CX + u, h.ground() + 2, CZ + v).is(Blocks.LIME_WOOL)) sale++;
            T.check(sale == 1, id + " に売り家の札が無い");
        }
        // 鍵守りの城: 鍵の紋(金)・鐘楼(鐘と避雷針)
        GlacionLayout.Building keep = GlacionLayout.building("citadel");
        int emblem = 0;
        for (int u = -3; u <= 3; u++) for (int y = 1; y <= GlacionLayout.KEEP_H; y++)
            if (WorldShape.blockAt(CX + u, keep.ground() + y, CZ + GlacionLayout.KEEP_S).is(Blocks.GOLD_BLOCK)) emblem++;
        T.check(emblem >= 12, "城の鍵の紋が無い: " + emblem);
        int rod = -1;
        int cv = (GlacionLayout.BELL_N + GlacionLayout.BELL_S) / 2;
        for (int y = keep.ground() + GlacionLayout.BELL_TOP; y < keep.ground() + GlacionLayout.BELL_TOP + 20; y++)
            if (WorldShape.blockAt(CX, y, CZ + cv).is(Blocks.LIGHTNING_ROD)) rod = y - keep.ground();
        T.check(rod >= GlacionLayout.BELL_TOP + 8, "鐘楼の屋根が低い: " + rod);
        // 雪の屋根と氷柱、凍った溝
        int snowy = 0, icicles = 0, ice = 0;
        for (int dx = -90; dx <= 90; dx++) for (int dz = -100; dz <= 82; dz++) {
            net.minecraft.world.level.block.state.BlockState[] col = WorldShape.column(CX + dx, CZ + dz);
            for (int y = G; y < G + 80; y++) {
                Block bk = col[y - WorldShape.MIN_Y].getBlock();
                if (bk == Blocks.SMOOTH_QUARTZ_STAIRS) snowy++;
                if (bk == Blocks.LIGHT_BLUE_STAINED_GLASS_PANE || bk == Blocks.WHITE_STAINED_GLASS_PANE) icicles++;
            }
            if (dx == 0 && col[GlacionLayout.top(0, dz) - WorldShape.MIN_Y].is(Blocks.PACKED_ICE)) ice++;
        }
        T.check(snowy >= 2000 && icicles >= 300 && ice >= 60, "雪・氷柱・溝: " + snowy + " " + icicles + " " + ice);
        int[] detail = SilvaraGameTests.detail(CX, CZ, G, 86);
        T.check(detail[0] >= 60 && detail[1] >= 30 && detail[2] >= 2, "家具・物・地面: " + java.util.Arrays.toString(detail));
        helper.succeed();
    }

    /** 建物の足元(軒の 2 マスまで)の、地面からの高さ y0〜y1 にある block の数。 */
    private static int count(String id, int y0, int y1, Block block) {
        GlacionLayout.Building b = GlacionLayout.building(id);
        int n = 0;
        for (int u = b.u0() - 2; u <= b.u1() + 2; u++) for (int v = b.v0() - 2; v <= b.v1() + 2; v++)
            for (int y = y0; y <= y1; y++) if (WorldShape.blockAt(CX + u, b.ground() + y, CZ + v).is(block)) n++;
        return n;
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int y0 = G - 6, y1 = G + 90;
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 8, 100, y0, y1, false, 3), "png", new File(dir, "glacion_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 8, 100, y0, y1, true, 3), "png", new File(dir, "glacion_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 80, 34, G + 24, G + 90, false, 8), "png", new File(dir, "glacion_citadel.png"));
            ImageIO.write(SilvaraGameTests.iso(CX - 10, CZ, 40, G - 2, G + 40, false, 7), "png", new File(dir, "glacion_square.png"));
            ImageIO.write(SilvaraGameTests.iso(CX - 30, CZ - 50, 34, G + 4, G + 60, true, 8), "png", new File(dir, "glacion_church.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("グラシオンの絵を書けない: {}", e.toString());
        }
    }
}
