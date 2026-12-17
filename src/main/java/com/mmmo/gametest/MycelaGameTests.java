package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.MycelaLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import java.io.File;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 茸の町マイセラ(P4): 町を覆う大茸の傘と裏の灯り、柄の中の階段で傘の上へ登れ、全部の建物へ広場から歩いて行ける。見た目の確認用の絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MycelaGameTests {

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void mycelaIsBuilt(GameTestHelper helper) {
        render();
        int cx = MycelaLayout.CX, cz = MycelaLayout.CZ, g = MycelaLayout.G;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.ELDA, "エルダの中でない");
        T.check(WorldShape.blockAt(cx, g + 1, cz + MycelaLayout.LODE_V).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        // 大茸の傘と、裏の灯り
        T.check(WorldShape.blockAt(cx, MycelaLayout.capUnder(20) + 1, cz + 20).is(Blocks.RED_MUSHROOM_BLOCK), "大茸の傘が無い");
        T.check(WorldShape.blockAt(cx + 10, MycelaLayout.capUnder(Math.hypot(10, 10)) - 1, cz + 10).is(Blocks.SHROOMLIGHT), "傘の裏の灯りが無い");
        // 南の入口から広場へ。傘の上の見晴らしから柄の中の階段で広場へ下りられる
        BlockPos plaza = new BlockPos(cx, g + 1, cz + 15);
        T.check(Paths.walk(new BlockPos(cx, g + 1, cz + 60), cx, cz + 15, 0) >= 0, "南の入口から広場へ行けない");
        BlockPos deck = new BlockPos(cx - 5, g + MycelaLayout.DECK + 1, cz);
        T.check(WorldShape.open(deck.getX(), deck.getY(), deck.getZ()), "見晴らしに立てない");
        int steps = Paths.walk(deck, cx, cz + 15, 0);
        T.check(steps > 40, "見晴らしから階段で下りられない: " + steps);
        // 型の町(作り直し 2026-11-18): 戸口と人の立つ所へ広場から歩ける、人は床の上、部屋ごとの家具、傘がある、NPC の場所が型と合う
        var plan = MycelaLayout.PLAN;
        Set<String> styles = new java.util.HashSet<>();
        int houses = 0;
        for (com.mmmo.world.Town1.B b : plan.buildings) {
            if (b.kind().equals("house")) {
                houses++;
                styles.add(b.wallTop() > 4 ? "tall" : "round");   // 塔型は 2 階(壁の高さ 8)
            }
            for (com.mmmo.world.Town1.Door d : b.doors()) {
                T.check(Paths.walk(plaza, cx + d.ou(), cz + d.ov(), 1) >= 0, b.id() + " の戸口へ行けない");
                boolean roofed = false;
                int mu = (b.u0() + b.u1()) / 2, mv = (b.v0() + b.v1()) / 2;
                for (int y = g + 4; y <= g + 20; y++) roofed |= WorldShape.blockAt(cx + mu, y, cz + mv).is(Blocks.RED_MUSHROOM_BLOCK)
                        || WorldShape.blockAt(cx + mu, y, cz + mv).is(Blocks.BROWN_MUSHROOM_BLOCK);
                T.check(roofed, b.id() + " に傘が無い");
            }
            for (var e : b.spots().entrySet()) {
                var sp = e.getValue();
                int x = cx + sp.u(), y = g + sp.y(), z = cz + sp.v();
                T.check(WorldShape.open(x, y, z), e.getKey() + " の立つ所が空いていない");
                T.check(Paths.walk(plaza, x, z, 1) >= 0, "広場から " + e.getKey() + " へ行けない");
            }
            for (com.mmmo.world.Town1.Room r2 : b.rooms()) {
                int n = 0;
                for (int u = r2.u0(); u <= r2.u1(); u++) for (int v = r2.v0(); v <= r2.v1(); v++) for (int y = r2.y(); y <= r2.y() + 1; y++) {
                    var st = WorldShape.blockAt(cx + u, g + y, cz + v);
                    if (!st.isAir() && TownGameTests.furniture(st)) n++;
                }
                T.check(n >= 3, b.id() + " の " + r2.role() + " に家具が少ない: " + n);
            }
        }
        T.check(houses >= 18, "家が少ない: " + houses);
        T.check(styles.size() == 2, "家の型が足りない: " + styles);
        for (String id : new String[] {"bram", "lila", "pell", "gorm"}) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + id + ".json").getAsJsonObject();
            int[] sp = plan.spot(id);
            T.check(sp != null && o.get("x").getAsInt() == sp[0] && o.get("y").getAsInt() == sp[1] && o.get("z").getAsInt() == sp[2], id + " の場所が型と違う");
        }
                // 密度と情報量(2026-11-13): 家具(Handcrafted)・通りと空き地の物・地面のばらつき
        int[] detail = SilvaraGameTests.detail(MycelaLayout.CX, MycelaLayout.CZ, MycelaLayout.G, 54);
        T.check(detail[0] >= 40 && detail[1] >= 30 && detail[2] >= 3, "家具・物・地面: " + java.util.Arrays.toString(detail));
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int y0 = MycelaLayout.G - 6, y1 = MycelaLayout.G + MycelaLayout.CAP_TOP + 4;
            ImageIO.write(SilvaraGameTests.iso(MycelaLayout.CX, MycelaLayout.CZ, 68, y0, y1, false, 5), "png", new File(dir, "mycela_iso_se.png"));
            // 傘の下(傘より下だけを描く)
            ImageIO.write(SilvaraGameTests.iso(MycelaLayout.CX, MycelaLayout.CZ, 56, y0, MycelaLayout.G + 13, true, 6), "png", new File(dir, "mycela_under.png"));
            ImageIO.write(SilvaraGameTests.iso(MycelaLayout.CX + 36, MycelaLayout.CZ - 40, 22, MycelaLayout.G - 2, MycelaLayout.G + 18, true, 9), "png", new File(dir, "mycela_cliff.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("マイセラの絵を書けない: {}", e.toString());
        }
    }
}
