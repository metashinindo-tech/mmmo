package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 主の池(依頼者の決定 2026-12-13: 各地域に主の池を 1 つ)。置き場所を決めるための地域の見取り図(テストの時だけ。tools/preview/pond_map_&lt;地域&gt;.png)。
 * 色: 海と水 = 青、陸 = 高さの濃淡、ほかの地域 = 暗く、町と村 = 赤、狩場 = 黄、道 = 橙、格子 = 100 ブロックごと。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FishPondGameTests {

    private FishPondGameTests() {}

    /** 地域ごとの見取り図の範囲(中心と半径。step ブロックで 1 画素)。 */
    private static final int HALF = 1000, STEP = 5;

    @GameTest(template = "empty")
    public static void pondRegionMaps(GameTestHelper helper) {
        String dir = System.getProperty("mmmo.preview");
        if (dir != null) {
            int[][] centers = {{-330, 0}, {-1500, -1700}, {-1450, -3500}, {950, -3200}, {1500, -1500}};
            Continent.Region[] regs = {Continent.Region.RIEFE, Continent.Region.ELDA, Continent.Region.CALM, Continent.Region.GLACIE, Continent.Region.NOCTE};
            for (int k = 0; k < regs.length; k++) {
                try {
                    ImageIO.write(map(regs[k], centers[k][0], centers[k][1]), "png", new File(dir, "pond_map_" + regs[k].name().toLowerCase(java.util.Locale.ROOT) + ".png"));
                } catch (Exception e) {
                    Mmmo.LOGGER.warn("主の池の見取り図を書けない: {}", e.toString());
                }
            }
        }
        helper.succeed();
    }

    /**
     * 主の池: 地域の中・町と村・狩場・道から離れている・真ん中が深い(水面から池の深さ − 1 以上)・桟橋の先が水の上・グラシエは真ん中が開いている。
     * 見取り図 tools/preview/pond_&lt;池&gt;_se.png。
     */
    @GameTest(template = "empty")
    public static void pondsArePlacedAndDeep(GameTestHelper helper) {
        for (com.mmmo.world.FishPonds.Pond p : com.mmmo.world.FishPonds.ALL) {
            T.check(Continent.regionAt(p.x(), p.z()) == p.region(), p.id() + " が地域の外");
            for (WorldLayout.Site s : WorldLayout.SITES)
                T.check(s.dist(p.x(), p.z()) > s.radius() + s.blend() + p.reach(), p.id() + " が " + s.id() + " に近い");
            for (WorldLayout.Zone zo : WorldLayout.ZONES)
                T.check(Math.hypot(zo.x() - p.x(), zo.z() - p.z()) > zo.radius() + p.reach(), p.id() + " が狩場 " + zo.id() + " に重なる");
            for (int u = -p.reach(); u <= p.reach(); u += 3)
                for (int v = -p.reach(); v <= p.reach(); v += 3) T.check(!WorldLayout.onRoad(p.x() + u, p.z() + v), p.id() + " に道が通る");
            int w = com.mmmo.world.FishPonds.waterY(p);
            T.check(w > WorldShape.SEA, p.id() + " の水面が海より低い: " + w);
            int deep = 0;
            for (int y = w; y > w - 20 && WorldShape.blockAt(p.x(), y, p.z()).is(net.minecraft.world.level.block.Blocks.WATER); y--) deep++;
            T.check(deep >= p.depth() - 1, p.id() + " が浅い: " + deep);
            T.check(!WorldShape.blockAt(p.x(), w + 1, p.z()).blocksMotion(), p.id() + " の真ん中が塞がっている");
            T.check(com.mmmo.world.FishPonds.at(p.x(), p.z()) == p && com.mmmo.world.FishPonds.at(p.x() + p.reach() + 30, p.z()) != p, p.id() + " の中か外かが引けない");
            // 桟橋の先: 板の下が水
            int tipV = p.rz() + com.mmmo.world.FishPonds.SHORE - 1;
            while (tipV > 0 && com.mmmo.world.FishPonds.isPier(p, 0, tipV - 1)) tipV--;
            T.check(WorldShape.blockAt(p.x(), w + 1, p.z() + tipV).is(net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS)
                    && WorldShape.blockAt(p.x(), w, p.z() + tipV).is(net.minecraft.world.level.block.Blocks.WATER), p.id() + " の桟橋の先が水の上にない");
            T.check(WorldShape.walkY(p.x(), p.z() + p.rz() + com.mmmo.world.FishPonds.SHORE + 3) > 0, p.id() + " の岸に立てない");
        }
        String dir = System.getProperty("mmmo.preview");
        if (dir != null) {
            for (com.mmmo.world.FishPonds.Pond p : com.mmmo.world.FishPonds.ALL) {
                try {
                    int b = com.mmmo.world.FishPonds.baseY(p);
                    ImageIO.write(SilvaraGameTests.iso(p.x(), p.z(), p.reach(), b - p.depth() - 2, b + 12, false, 6), "png", new File(dir, "pond_" + p.id() + "_se.png"));
                } catch (Exception e) {
                    Mmmo.LOGGER.warn("主の池の絵を書けない: {}", e.toString());
                }
            }
        }
        helper.succeed();
    }

    /** 主の餌(依頼者の決定 2026-12-13): 条件の時刻・天気、餌の地域、主の池の外では掛からない。Hands-On が入っていれば、落とし物の表から主が出る。 */
    @GameTest(template = "empty")
    public static void lordBaitGuaranteesLord(GameTestHelper helper) {
        T.check(com.mmmo.fishing.LordBait.timeOk(com.mmmo.fishing.LordBait.When.NIGHT, 18000, false) && !com.mmmo.fishing.LordBait.timeOk(com.mmmo.fishing.LordBait.When.NIGHT, 6000, true), "夜");
        T.check(com.mmmo.fishing.LordBait.timeOk(com.mmmo.fishing.LordBait.When.RAIN_OR_NIGHT, 6000, true) && !com.mmmo.fishing.LordBait.timeOk(com.mmmo.fishing.LordBait.When.RAIN_OR_NIGHT, 6000, false), "雨か夜");
        T.check(com.mmmo.fishing.LordBait.timeOk(com.mmmo.fishing.LordBait.When.MORNING, 23500, false) && com.mmmo.fishing.LordBait.timeOk(com.mmmo.fishing.LordBait.When.MORNING, 4000, false)
                && !com.mmmo.fishing.LordBait.timeOk(com.mmmo.fishing.LordBait.When.MORNING, 6000, false), "朝");
        T.check("calm".equals(com.mmmo.fishing.LordBait.baitRegion(new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.LORD_BAIT_CALM.get())))
                && com.mmmo.fishing.LordBait.baitRegion(new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.STRAW_FLOAT.get())) == null, "餌の地域");
        T.check(com.mmmo.fishing.Tackle.kind(Mmmo.id("lord_bait_riefe")) == com.mmmo.fishing.Tackle.Kind.LORD_BAIT, "主の餌の部位");
        if (net.neoforged.fml.ModList.get().isLoaded(com.mmmo.fishing.HandsOn.MOD)) {
            var level = helper.getLevel();
            var table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.FISHING);
            for (com.mmmo.world.FishPonds.Pond p : com.mmmo.world.FishPonds.ALL) {
                String region = com.mmmo.fishing.Fishing.key(p.region());
                net.minecraft.world.item.ItemStack rod = rodWithBait(new net.minecraft.world.item.ItemStack(BuiltInRegistriesHolder.item(Mmmo.id("lord_bait_" + region))));
                net.minecraft.world.phys.Vec3 at = new net.minecraft.world.phys.Vec3(p.x() + 0.5, com.mmmo.world.FishPonds.waterY(p), p.z() + 0.5);
                boolean when = com.mmmo.fishing.LordBait.timeOk(com.mmmo.fishing.LordBait.WHEN.get(region), level.getDayTime(), level.isRaining());
                String lord = com.mmmo.fishing.Fishing.region(region).lord();
                boolean got = roll(table, level, rod, at).stream().anyMatch(st -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).toString().equals(lord));
                T.check(got == (when && net.neoforged.fml.ModList.get().isLoaded(com.mmmo.fishing.Fishing.TIDE)), p.id() + " で主の餌の主: " + got + " 条件 " + when);
                // 池の外・違う地域の餌では出ない
                T.check(com.mmmo.fishing.LordBait.lordFor(level, rod, at.add(p.reach() + 40, 0, 0)).isEmpty(), p.id() + " の外で主が掛かる");
            }
        }
        helper.succeed();
    }

    private static final class BuiltInRegistriesHolder {
        static net.minecraft.world.item.Item item(net.minecraft.resources.ResourceLocation id) {
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
        }
    }

    @SuppressWarnings("unchecked")
    private static net.minecraft.world.item.ItemStack rodWithBait(net.minecraft.world.item.ItemStack bait) {
        var rod = new net.minecraft.world.item.ItemStack(BuiltInRegistriesHolder.item(com.mmmo.fishing.HandsOn.ROD));
        var t = (net.minecraft.core.component.DataComponentType<net.minecraft.world.item.component.ItemContainerContents>) net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.get(com.mmmo.fishing.HandsOn.TACKLE);
        rod.set(t, net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(net.minecraft.world.item.ItemStack.EMPTY, bait, net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.world.item.ItemStack.EMPTY)));
        return rod;
    }

    private static java.util.List<net.minecraft.world.item.ItemStack> roll(net.minecraft.world.level.storage.loot.LootTable table, net.minecraft.server.level.ServerLevel level,
                                                                           net.minecraft.world.item.ItemStack rod, net.minecraft.world.phys.Vec3 at) {
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, at)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, rod)
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.FISHING);
        return table.getRandomItems(params);
    }

    static BufferedImage map(Continent.Region reg, int cx, int cz) {
        int n = 2 * HALF / STEP;
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int x = cx - HALF + i * STEP, z = cz - HALF + j * STEP;
                int y = WorldShape.height(x, z);
                int c;
                if (y <= WorldShape.SEA) c = 0x2a5aa8;
                else {
                    int g = Math.max(0, Math.min(200, (y - 62) * 3));
                    c = ((40 + g / 2) << 16) | ((90 + g / 2) << 8) | (30 + g / 3);
                }
                if (Continent.regionAt(x, z) != reg) c = (c >> 2) & 0x3f3f3f;
                if (WorldLayout.onRoad(x, z)) c = 0xe08a2a;
                for (WorldLayout.Zone zo : WorldLayout.ZONES) if (zo.contains(x, z)) c = ((c & 0xfefefe) >> 1) + 0x707000;
                for (WorldLayout.Site s : WorldLayout.SITES) if (s.dist(x, z) < s.radius() + s.blend()) c = 0xd02020;
                if (Math.floorMod(x, 100) < STEP || Math.floorMod(z, 100) < STEP) c = ((c & 0xfefefe) >> 1) + 0x404040;
                img.setRGB(i, j, c);
            }
        }
        return img;
    }
}
