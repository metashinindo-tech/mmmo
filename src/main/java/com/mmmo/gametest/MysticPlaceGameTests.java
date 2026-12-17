package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.world.Continent;
import com.mmmo.world.Discoveries;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.HiddenChests;
import com.mmmo.world.MysticPlaces;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MysticPlaceGameTests {

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void mysticPlacesAreBuilt(GameTestHelper helper) {
        T.check(MysticPlaces.ALL.size() == 6, "神秘の場所の数");
        for (MysticPlaces.Place p : MysticPlaces.ALL) {
            T.check(Continent.regionAt(p.x(), p.z()) == p.region(), p.id() + " が地域の外");
            for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(p.x(), p.z()) > s.radius() + s.blend() + p.r(), p.id() + " が拠点 " + s.id() + " に近い");
            for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(p.x(), p.z()) > p.r() + 4, p.id() + " が道に重なる");
            for (Discoveries.Point d : Discoveries.all()) T.check(Math.hypot(d.x() - p.x(), d.z() - p.z()) > p.r() + 10, p.id() + " が発見地点 " + d.id() + " に近い(地図に出る)");
            for (EldaCaves.Cave c : EldaCaves.EVERY) T.check(c.x1() < p.x() - p.r() || c.x0() > p.x() + p.r() || c.z1() < p.z() - p.r() || c.z0() > p.z() + p.r(), p.id() + " が洞窟 " + c.id() + " に重なる");
            int b = MysticPlaces.baseY(p), x = p.x(), z = p.z();
            switch (p.kind()) {
                case STATUE -> {
                    T.check(WorldShape.solid(WorldShape.blockAt(x + 6, b + MysticPlaces.HILL_H + 8, z - 6)), "巨像が無い");
                    T.check(WorldShape.blockAt(x - 15, b, z + 13).is(Blocks.WATER), "巨像の池が無い");
                }
                case PIT -> {
                    T.check(WorldShape.blockAt(x, b - 4 * MysticPlaces.PIT_STEP, z).is(Blocks.WATER) && WorldShape.blockAt(x, b - 4 * MysticPlaces.PIT_STEP - 3, z).is(Blocks.SEA_LANTERN), "大穴の底の池が無い");
                    T.check(WorldShape.blockAt(x, b - 10, z).isAir(), "大穴が開いていない");
                }
                case SPIRES -> T.check(WorldShape.solid(WorldShape.blockAt(x + 8, b + 40, z - 20)), "石柱が無い");
                case STONES -> T.check(WorldShape.solid(WorldShape.blockAt(x + 6, b + 20, z + 2)), "立ち石が無い");
                case GORGE -> {
                    T.check(WorldShape.blockAt(x, b - MysticPlaces.GORGE_DEPTH, z).is(Blocks.WATER), "峡谷の川が無い");
                    T.check(WorldShape.blockAt(x + 8, b - MysticPlaces.GORGE_DEPTH + 12, z).is(Blocks.GOLD_BLOCK), "巨人の剣の鍔が無い");
                }
                case COVE -> {
                    int wl = b + MysticPlaces.COVE_WATER;
                    T.check(WorldShape.blockAt(x, wl, z - 8).is(Blocks.WATER), "入り江の水が無い");
                    boolean isle = false;
                    for (int y = wl + 8; y <= wl + 14; y++) isle |= WorldShape.solid(WorldShape.blockAt(x - 12, y, z - 12));
                    T.check(isle && WorldShape.blockAt(x - 12, wl + 2, z - 12).isAir(), "浮き島が浮いていない");
                    T.check(WorldShape.solid(WorldShape.blockAt(x, b + 10, z + 22)) && WorldShape.open(x, b + 1, z + 22), "洞窟の口が無い");
                }
            }
        }
        // 宝箱を置ける所: 場所の中で、立てる床の上
        Set<String> ids = new HashSet<>();
        for (MysticPlaces.Spot s : MysticPlaces.SPOTS) {
            T.check(ids.add(s.id()), "宝箱の名前が重なる: " + s.id());
            T.check(s.place().inside(s.x(), s.z()), s.id() + " が場所の外");
            int y = MysticPlaces.chestY(s);
            T.check(WorldShape.open(s.x(), y, s.z()), s.id() + " に置けない: y = " + y + " 下 = " + WorldShape.blockAt(s.x(), y - 1, s.z()));
        }
        for (Continent.Region r : List.of(Continent.Region.RIEFE, Continent.Region.ELDA, Continent.Region.CALM, Continent.Region.NOCTE, Continent.Region.GLACIE))
            T.check(MysticPlaces.spotsIn(r).size() > HiddenChests.MAX, r + " の置き場が少ない");
        preview();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void hiddenChestsRotate(GameTestHelper helper) {
        for (Continent.Region r : List.of(Continent.Region.RIEFE, Continent.Region.ELDA, Continent.Region.CALM, Continent.Region.NOCTE, Continent.Region.GLACIE)) {
            Set<List<MysticPlaces.Spot>> seen = new HashSet<>();
            for (long per = 0; per < 30; per++) {
                List<MysticPlaces.Spot> a = HiddenChests.active(r, per);
                T.check(a.size() >= HiddenChests.MIN && a.size() <= HiddenChests.MAX, r + " の箱の数: " + a.size());
                T.check(a.equals(HiddenChests.active(r, per)), "同じ番号で変わる");
                T.check(MysticPlaces.spotsIn(r).containsAll(a) && new HashSet<>(a).size() == a.size(), "地域の外の箱か重なり");
                seen.add(a);
            }
            T.check(seen.size() > 10, r + " が入れ替わらない: " + seen.size());
        }
        T.check(HiddenChests.active(Continent.Region.ASHVEL, 0).isEmpty(), "灰都には無い");
        T.check(HiddenChests.period(0) == 0 && HiddenChests.period(HiddenChests.DAY * HiddenChests.PERIOD_DAYS - 1) == 0 && HiddenChests.period(HiddenChests.DAY * HiddenChests.PERIOD_DAYS) == 1, "入れ替わりの日");
        RandomSource rnd = RandomSource.create(5);
        for (int i = 0; i < 200; i++) T.check(HiddenChests.rollRare(Baseline.data(), rnd).ordinal() >= GearRarity.RARE.ordinal(), "レアより下が出た");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void hiddenChestOpensOnce(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "hidden_chest");
        p.setData(ModAttachments.HIDDEN_CHESTS, List.of());
        p.getInventory().clearContent();
        long per = 7;
        MysticPlaces.Spot on = HiddenChests.active(Continent.Region.ELDA, per).get(0);
        MysticPlaces.Spot off = MysticPlaces.spotsIn(Continent.Region.ELDA).stream().filter(s -> !HiddenChests.isActive(s, per)).findFirst().orElseThrow();
        T.check(HiddenChests.open(p, off, per) == HiddenChests.Result.INACTIVE, "置いていない箱が開いた");
        T.check(HiddenChests.open(p, on, per) == HiddenChests.Result.OPENED, "開かない");
        T.check(p.getInventory().countItem(ModItems.ENHANCE_STONE.get()) >= HiddenChests.STONES_MIN, "強化石が無い");
        int items = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (!p.getInventory().getItem(i).isEmpty()) items++;
        T.check(items == 3, "中身の数(強化石・品・製作のレシピ書): " + items);
        T.check(HiddenChests.open(p, on, per) == HiddenChests.Result.ALREADY, "2 回開いた");
        // 次の入れ替わり: 前の記録は捨てる
        long next = per + 1;
        MysticPlaces.Spot again = HiddenChests.active(Continent.Region.ELDA, next).get(0);
        T.check(HiddenChests.open(p, again, next) == HiddenChests.Result.OPENED, "次の入れ替わりで開かない");
        T.check(p.getData(ModAttachments.HIDDEN_CHESTS).size() == 1 && !HiddenChests.opened(p, on, per), "前の記録が残る: " + p.getData(ModAttachments.HIDDEN_CHESTS));
        helper.succeed();
    }

    /** 作り直し: 版が今と違えば(大きくても)直す。都市以外の広場のロードストーンは消え、都市と最初の町には残る(依頼者の指示 2026-11-15)。 */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void migrationAndLodestones(GameTestHelper helper) {
        T.check(com.mmmo.world.WorldMigration.needsMigration(WorldShape.VERSION - 1) && com.mmmo.world.WorldMigration.needsMigration(WorldShape.VERSION + 3)
                && !com.mmmo.world.WorldMigration.needsMigration(WorldShape.VERSION), "作り直しの判定");
        // 一部だけ変えた版(2026-11-27): 版 104 はゴブリンの地下砦に掛かる区画だけ。版 105(木の形)は全部。今の版は直さない、知らない版は直す
        int fx = com.mmmo.world.GoblinFortLayout.CX & ~15, fz = com.mmmo.world.GoblinFortLayout.CZ & ~15;
        int[] cb = com.mmmo.world.MilfenLayout.CASTLE.box();
        T.check(WorldShape.PARTIAL.get(106).test(cb[0] & ~15, cb[1] & ~15) && !WorldShape.PARTIAL.get(106).test(0, 0) && !WorldShape.changedSince(105, 0, 0) && WorldShape.changedSince(105, cb[0] & ~15, cb[1] & ~15), "版 106 は城の区画だけ");
        T.check(WorldShape.PARTIAL.get(104).test(fx, fz) && !WorldShape.PARTIAL.get(104).test(0, 0) && WorldShape.changedSince(104, 0, 0)
                && !WorldShape.changedSince(WorldShape.VERSION, 0, 0) && WorldShape.changedSince(0, 0, 0) && WorldShape.changedSince(WorldShape.VERSION + 3, 0, 0), "一部だけの作り直しの判定");
        for (com.mmmo.world.TravelPoints.Point p : com.mmmo.world.TravelPoints.PLAZAS) {
            boolean lode = false;
            for (int y = p.y() - 1; y <= p.y() + 1; y++) lode |= WorldShape.blockAt(p.x(), y, p.z()).is(Blocks.LODESTONE);
            boolean city = com.mmmo.world.TravelPoints.ALL.contains(p);
            T.check(lode == city, p.id() + (city ? " の転移石が無い" : " に転移石が残る"));
        }
        helper.succeed();
    }

    private static void preview() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (MysticPlaces.Place p : MysticPlaces.ALL) {
                int b = MysticPlaces.baseY(p);
                ImageIO.write(SilvaraGameTests.iso(p.x(), p.z(), p.r(), b - 32, b + 50, false, 4), "png", new File(dir, "mystic_" + p.id() + ".png"));
                ImageIO.write(SilvaraGameTests.iso(p.x(), p.z(), p.r(), b - 32, b + 50, true, 4), "png", new File(dir, "mystic_" + p.id() + "_sw.png"));
                if (p.kind() == MysticPlaces.Kind.GORGE)
                    ImageIO.write(SilvaraGameTests.iso(p.x() + 4, p.z(), 14, b - MysticPlaces.GORGE_DEPTH - 3, b + 10, true, 10), "png", new File(dir, "mystic_sword_gorge_giant.png"));
                if (p.kind() == MysticPlaces.Kind.STATUE)
                    ImageIO.write(SilvaraGameTests.iso(p.x() + 6, p.z() - 4, 18, b - 4, b + 45, true, 8), "png", new File(dir, "mystic_colossus_statue.png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("神秘の場所の絵を書けない: {}", e.toString());
        }
    }
}
