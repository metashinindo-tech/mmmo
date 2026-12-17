package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.MobRole;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.DropTable;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.world.Continent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** グラシエの場所ごとの装備の落とし物(依頼者の決定 2026-11-14: 場所ごとに武器種と付与内容が決まり、値だけ変わる。NoctDropGameTests と同じ確かめ方)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacieDropGameTests {

    static final List<String> PLACES = List.of("glacie_bergholm_slopes", "glacie_west_ridge", "glacie_lake_hills", "glacie_glacion_east", "glacie_pass_fields",
            "glacie_valme_moor", "glacie_south_ridge", "glacie_tarun_flats", "glacie_frost_plateau", "glacie_north_plateau", "glacie_isholt_fields", "glacie_north_cols",
            "ice_fortress", "bergholm_mine");
    static final List<String> ACCESSORIES = List.of("ring", "necklace", "bracelet");

    private static DropTable table(String id) {
        return DropTable.LOADER.all().get(ResourceLocation.fromNamespaceAndPath(Mmmo.MOD_ID, id));
    }

    /** 表の形: グラシエの中・重ならない・品は装備・行の数はレア度どおり・部位で出る種類・マイナスになれる種類・どのレア度にも武器でない品・どのレア度にも武器 5 種と防具 4 部位がある・装飾品は洞窟だけ・武器種は 3 か所以上。 */
    @GameTest(template = "empty")
    public static void glacieDropTablesFit(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        BaselineData.Affix a = d.growth().affix();
        Map<Item, Integer> weaponPlaces = new HashMap<>();
        List<DropTable> all = new ArrayList<>();
        List<String> every = new ArrayList<>(PLACES);
        for (com.mmmo.world.EldaCaves.Cave c : com.mmmo.world.EldaCaves.GLACIE) every.add(c.id());
        for (String id : every) {
            DropTable t = table(id);
            com.mmmo.world.EldaCaves.Cave cave = com.mmmo.world.EldaCaves.byId(id);
            T.check(t != null, id + " の表が無い");
            T.check(Continent.regionAt(t.x(), t.z()) == Continent.Region.GLACIE, id + " がグラシエでない");
            if (cave == null) {
                for (DropTable o : all)
                    T.check(Math.hypot(o.x() - t.x(), o.z() - t.z()) > o.radius() + t.radius(), id + " が他の表と重なる");
                all.add(t);
            } else {
                // 洞窟の表は、洞窟の範囲を全部囲む(狩場の表より半径が小さいので、重なる所は洞窟の表)
                for (int[] q : new int[][] {{cave.x0(), cave.z0()}, {cave.x1(), cave.z0()}, {cave.x0(), cave.z1()}, {cave.x1(), cave.z1()}})
                    T.check(t.covers(q[0], q[1]), id + " の表が洞窟の範囲を囲んでいない");
                T.check(t.radius() < 70, id + " の表の半径が狩場より大きい");
            }
            Set<Item> weapons = new HashSet<>();
            boolean[] plain = new boolean[GearRarity.values().length];
            for (DropTable.Entry e : t.entries()) {
                Item item = BuiltInRegistries.ITEM.get(e.item());
                T.check(item != Items.AIR, id + " の品が無い: " + e.item());
                ItemStack s = new ItemStack(item);
                T.check(Gear.isGear(s), id + " の品が装備でない: " + e.item());
                // 表の品は落とす時に、レア度の良い行の数まで同じ表の種類で足す(GearGen.complete。2026-11-16)。表の行はそれ以下
                T.check(e.affixes().size() <= a.lineCount(e.rarity()), id + " の " + e.item() + " の行の数: " + e.affixes().size() + "(" + e.rarity() + ")");
                DropTable.Entry full = GearGen.complete(Baseline.data(), t, e);
                T.check(full.affixes().size() - full.negative().size() == GearGen.lines(a, e.rarity(), GearGen.group(Gear.slotOf(s))) && (e.rarity().ordinal() < GearRarity.RARE.ordinal() || !full.negative().isEmpty()),
                        id + " の " + e.item() + " を足した行: " + full.affixes() + " マイナス " + full.negative());
                T.check(new HashSet<>(e.affixes()).size() == e.affixes().size(), id + " の " + e.item() + " に同じ種類が 2 つ");
                int group = GearGen.group(Gear.slotOf(s));
                for (AffixType at : e.affixes()) T.check(a.id(at.id()).weight(group) > 0, id + " の " + e.item() + " に出ない種類: " + at.id());
                for (AffixType at : e.negative())
                    T.check(e.affixes().contains(at) && a.id(at.id()).negative(), id + " の " + e.item() + " のマイナスになれない種類: " + at.id());
                if (item instanceof WeaponItem) weapons.add(item);
                else plain[e.rarity().ordinal()] = true;
            }
            for (GearRarity r : List.of(GearRarity.NORMAL, GearRarity.UNCOMMON, GearRarity.RARE, GearRarity.EPIC))
                T.check(plain[r.ordinal()], id + " に武器でない " + r + " が無い");
            for (GearRarity r : java.util.EnumSet.range(GearRarity.NORMAL, GearRarity.LEGEND))
                for (var c : ClassDefs.LOADER.all().values())
                    T.check(t.entries().stream().anyMatch(e -> e.rarity() == r && e.item().equals(c.weapon())), id + " に " + r + " の " + c.weapon() + " が無い");
            for (GearRarity r : java.util.EnumSet.range(GearRarity.NORMAL, GearRarity.LEGEND))
                for (String part : List.of("helm", "armor", "greaves", "boots")) {
                    ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(Mmmo.MOD_ID, part);
                    T.check(t.entries().stream().anyMatch(e -> e.rarity() == r && e.item().equals(rl)), id + " に " + r + " の " + part + " が無い");
                }
            // 装飾品は洞窟だけ(依頼者の指示 2026-11-14)。洞窟はどのレア度にも 3 部位
            for (GearRarity r : java.util.EnumSet.range(GearRarity.NORMAL, GearRarity.LEGEND))
                for (String part : ACCESSORIES) {
                    ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(Mmmo.MOD_ID, part);
                    boolean has = t.entries().stream().anyMatch(e -> e.rarity() == r && e.item().equals(rl));
                    T.check(has == (cave != null), id + (cave != null ? " に " + r + " の " + part + " が無い" : " に装飾品がある"));
                }
            for (Item w : weapons) weaponPlaces.merge(w, 1, Integer::sum);
        }
        // 狩場の表は狩場を囲み、ダンジョンの表は部屋を全部囲む
        for (com.mmmo.world.WorldLayout.Zone z : com.mmmo.world.WorldLayout.GLACIE_ZONES) {
            DropTable t = table(z.id());
            T.check(t.x() == z.x() && t.z() == z.z() && t.radius() >= z.radius(), z.id() + " の表が狩場を囲んでいない");
        }
        for (var site : List.of(com.mmmo.world.Dungeons.ICE_FORTRESS, com.mmmo.world.Dungeons.OLD_MINE)) {
            DropTable t = table(site.id());
            for (com.mmmo.world.DungeonLayout.Room r : site.plan().rooms())
                for (int[] q : new int[][] {{r.x() - r.hw(), r.z() - r.hd()}, {r.x() + r.hw(), r.z() - r.hd()}, {r.x() - r.hw(), r.z() + r.hd()}, {r.x() + r.hw(), r.z() + r.hd()}})
                    T.check(t.covers(q[0], q[1]), site.id() + " の表が部屋 " + r.id() + " を囲んでいない");
        }
        for (var c : ClassDefs.LOADER.all().values()) {
            Item w = BuiltInRegistries.ITEM.get(c.weapon());
            T.check(weaponPlaces.getOrDefault(w, 0) >= 3, w + " を落とす場所が 3 未満: " + weaponPlaces.getOrDefault(w, 0));
        }
        helper.succeed();
    }

    /** 表のある場所で落ちる品は、アイテム・レア度・追加効果の種類が表のどれかと同じで、値だけが違う。武器はクラスに関係なく落ちる。表の無い場所は今までどおり落ちる。 */
    @GameTest(template = "empty")
    public static void glacieDropsAreFixed(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        RandomSource rnd = RandomSource.create(11);
        DropTable t = table("glacie_bergholm_slopes");
        Map<String, List<Float>> seen = new HashMap<>();
        int n = 0, varied = 0, otherWeapon = 0;
        for (int k = 0; k < 600; k++) {
            ItemStack s = GearGen.dropAt(d, MobRole.MINION, 31, "knight", 1000.0, t.x() + 10, t.z() - 10, rnd);
            if (s.isEmpty()) continue;
            n++;
            GearData g = Gear.data(s);
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(s.getItem());
            if (s.getItem() instanceof WeaponItem && !id.equals(ClassDefs.of("knight").weapon())) otherWeapon++;
            List<AffixType> types = g.affixes().stream().map(GearData.Affix::type).toList();
            DropTable.Entry match = null;
            for (DropTable.Entry e0 : t.entries()) {   // 落とす時に足した行(GearGen.complete。2026-11-16)と比べる
                DropTable.Entry e = GearGen.complete(Baseline.data(), t, e0);
                if (e.item().equals(id) && e.rarity() == g.rarity() && e.affixes().equals(types)) match = e;
            }
            T.check(match != null, "表に無い品: " + id + " " + g.rarity() + " " + types);
            for (GearData.Affix af : g.affixes()) T.check(af.negative() == match.negative().contains(af.type()), "マイナスの付き方: " + af.type().id());
            T.check(Gear.unidentified(s) == (g.rarity() != GearRarity.NORMAL), "未鑑定の付き方: " + g.rarity());
            if (!g.affixes().isEmpty()) {
                String key = id + "/" + g.rarity();
                List<Float> v = g.affixes().stream().map(GearData.Affix::roll).toList();
                List<Float> prev = seen.put(key, v);
                if (prev != null && !prev.equals(v)) varied++;
            }
        }
        T.check(n > 300, "落ちた数: " + n);
        T.check(varied > 0, "同じ品の値が変わらない");
        T.check(otherWeapon > 0, "騎士にクラスでない武器が落ちない");
        // 表の無い場所(リーフェ)は今までどおり
        T.check(DropTable.at(0, 400) == null, "リーフェに表がある");
        int plain = 0;
        for (int k = 0; k < 50; k++) if (!GearGen.dropAt(d, MobRole.MINION, 5, "knight", 1000.0, 0, 400, rnd).isEmpty()) plain++;
        T.check(plain == 50, "表の無い場所で落ちない: " + plain);
        helper.succeed();
    }
}
