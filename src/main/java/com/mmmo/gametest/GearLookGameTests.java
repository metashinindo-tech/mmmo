package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.DropTable;
import com.mmmo.loot.GearGen;
import com.mmmo.loot.GearLooks;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 装備の立体の見た目と落とし物の名前(依頼者の指示 2026-11-17。tools/gen_gear3d.py・loot/GearLooks)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GearLookGameTests {

    private static boolean resource(String path) {
        return GearLooks.class.getResource("/assets/mmmo/" + path) != null;
    }

    private static boolean glowHasPixel(String path) {
        try (var in = GearLooks.class.getResourceAsStream("/assets/mmmo/" + path)) {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(in);
            for (int y = 0; y < img.getHeight(); y++)
                for (int x = 0; x < img.getWidth(); x++) if ((img.getRGB(x, y) >>> 24) > 0) return true;
        } catch (Exception e) {
            return false;
        }
        return false;
    }

    /** 足した見た目装備(2026-12-08): 翼・尻尾は胴の上に重ね、ズボンは脚、靴は靴、耳は兜だけに着せられる。 */
    @GameTest(template = "empty")
    public static void addedCosmeticsFitTheirSlot(GameTestHelper helper) {
        ItemStack helm = new ItemStack(BuiltInRegistries.ITEM.get(Mmmo.id("helm")));
        ItemStack armor = new ItemStack(BuiltInRegistries.ITEM.get(Mmmo.id("armor")));
        ItemStack greaves = new ItemStack(BuiltInRegistries.ITEM.get(Mmmo.id("greaves")));
        ItemStack boots = new ItemStack(BuiltInRegistries.ITEM.get(Mmmo.id("boots")));
        for (String l : new String[] {"sample_wing_angel", "sample_wing_dragon", "sample_wing_mech", "sample_back_pack", "sample_back_quiver",
                "sample_tail_fox", "sample_tail_dragon"}) {
            T.check(GearLooks.known(l) && GearLooks.isOverlay(l), l + " が胴の上に重ねる見た目でない");
            T.check(GearLooks.fits(l, armor) && !GearLooks.fits(l, helm), l + " の着せられる品");
        }
        for (String l : new String[] {"sample_pants_sailor", "sample_pants_hakama", "sample_pants_jester", "sample_pants_loin"})
            T.check(GearLooks.fits(l, greaves) && !GearLooks.fits(l, boots) && !GearLooks.isOverlay(l), l + " は脚だけ");
        for (String l : new String[] {"sample_shoes_curl", "sample_shoes_geta", "sample_shoes_beast"})
            T.check(GearLooks.fits(l, boots) && !GearLooks.fits(l, greaves), l + " は靴だけ");
        for (String l : new String[] {"sample_hat_fox_ears", "sample_hat_cat_ears", "sample_hat_pirate", "sample_hat_mage", "sample_hat_kasa"})
            T.check(GearLooks.fits(l, helm) && !GearLooks.fits(l, armor), l + " は兜だけ");
        helper.succeed();
    }

    /** どの落とし物の場所にも見た目があり、形・絵・光る絵・武器と防具のモデルが揃っている。製作の地域と基本の見た目もある。 */
    @GameTest(template = "empty")
    public static void everyPlaceHasALook(GameTestHelper helper) {
        for (ResourceLocation id : DropTable.LOADER.all().keySet()) T.check(GearLooks.known(id.getPath()), id + " の見た目が無い");
        for (String r : com.mmmo.craft.CraftedGear.REGIONS) T.check(GearLooks.known(GearLooks.CRAFT_PREFIX + r), r + " の製作の見た目が無い");
        T.check(GearLooks.index(GearLooks.BASE) == 0, "基本の見た目は 0 番");
        for (String l : GearLooks.all()) {
            if (GearLooks.armorShape(l, "helm") == null) T.check(resource("geo/gear/" + l + ".geo.json"), l + " の防具の形が無い");
            for (String item : new String[] {"helm", "armor", "greaves", "boots"}) {
                String sh = GearLooks.armorShape(l, item);
                if (sh == null) continue;
                T.check(resource("geo/gear_shape/" + sh + ".geo.json"), l + " の " + sh + " の形が無い");
                T.check(!"armor".equals(item) || resource("geo/gear_shape/" + sh + "_under.geo.json"), l + " の " + sh + " の外套の下の形が無い");
                T.check(resource("models/item/gear/bb_armor/" + sh + ".obj"), l + " の " + sh + " の持ち物の立体が無い");
                T.check(resource("textures/item/gear/" + l + "_arm.png") && glowHasPixel("textures/item/gear/" + l + "_arm_glowmask.png"), l + " の防具の絵が無い");
            }
            T.check(resource("textures/item/gear/" + l + ".png") && resource("textures/item/gear/" + l + "_glowmask.png"), l + " の絵が無い");
            T.check(glowHasPixel("textures/item/gear/" + l + "_glowmask.png"), l + " の光る絵が空(GeckoLib が落ちる)");
            for (String k : new String[] {"sword", "spear", "dagger", "helm", "armor", "greaves", "boots", "bow_rest", "bow_pull_4"})
                T.check(resource("models/item/gear/" + l + "_" + k + ".json"), l + " の " + k + " のモデルが無い");
        }
        helper.succeed();
    }

    /** 場所の表から落ちた品は、その場所の見た目の印と「カタカナの名前の種類」の名前を持つ。武器は同じ名前、防具は別の名前。 */
    @GameTest(template = "empty")
    public static void dropsCarryPlaceLookAndName(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        RandomSource rnd = RandomSource.create(7);
        DropTable t = DropTable.LOADER.all().get(ResourceLocation.fromNamespaceAndPath(Mmmo.MOD_ID, "bone_cave"));
        T.check(t != null, "bone_cave の表が無い");
        T.check("bone_cave".equals(DropTable.idOf(t)), "表の名前");
        int n = 0;
        String weaponName = null, armorName = null;
        for (int k = 0; k < 400 && n < 40; k++) {
            ItemStack s = GearGen.dropAt(d, MobRole.MINION, 23, "knight", 1000.0, t.x(), t.z(), rnd);
            if (s.isEmpty()) continue;
            String kind = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
            if (Map.of("ring", 1, "necklace", 1, "bracelet", 1).containsKey(kind)) {
                T.check("bone_cave".equals(GearLooks.of(s)), "装飾品に場所の見た目が無い(2026-11-17 から付ける)");
                continue;
            }
            n++;
            T.check("bone_cave".equals(GearLooks.of(s)), kind + " に場所の見た目が無い");
            var name = com.mmmo.loot.GearLooks.name(s);
            T.check(name != null && name.getContents() instanceof TranslatableContents tc && tc.getKey().equals("gear.mmmo.look_name"), kind + " の名前");
            TranslatableContents tc = (TranslatableContents) name.getContents();
            String part = ((TranslatableContents) ((net.minecraft.network.chat.Component) tc.getArgs()[0]).getContents()).getKey();
            boolean weapon = s.getItem() instanceof com.mmmo.combat.weapon.WeaponItem;
            T.check(part.equals("look.mmmo.bone_cave." + (weapon ? "weapon" : "armor")), kind + " の名前の元: " + part);
        }
        T.check(n >= 10, "落ちた装備が少ない: " + n);
        helper.succeed();
    }

    /** 製作の地域の品は地域の見た目、印の無い品は基本の見た目。 */
    @GameTest(template = "empty")
    public static void craftedAndShopLooks(GameTestHelper helper) {
        T.check(GearLooks.lookFor(new ItemStack(ModItems.CRAFTED.get("calm_sword").get())).equals("craft_calm"), "製作の剣の見た目");
        T.check(GearLooks.lookFor(new ItemStack(ModItems.CRAFTED.get("nocte_helm").get())).equals("craft_nocte"), "製作の兜の見た目");
        ItemStack plain = new ItemStack(ModItems.SWORD.get());
        T.check(GearLooks.lookFor(plain).equals(GearLooks.BASE) && GearLooks.name(plain) == null, "印の無い剣");
        GearLooks.mark(plain, "no_such_place");
        T.check(GearLooks.of(plain) == null, "一覧に無い場所の印は付けない");
        helper.succeed();
    }

    /** 装飾品: 洞窟の落とし物は場所の見た目と名前(「シェリアーナの指輪」)、印の無い物は元の名前(依頼者の指示 2026-11-17)。 */
    @GameTest(template = "empty")
    public static void accessoryLooks(GameTestHelper helper) {
        net.minecraft.world.item.ItemStack ring = new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.RING.get());
        T.check(com.mmmo.loot.GearLooks.name(ring) == null, "印の無い指輪に名前");
        com.mmmo.loot.GearLooks.mark(ring, "amethyst_geode");
        T.check("amethyst_geode".equals(com.mmmo.loot.GearLooks.of(ring)), "指輪に場所の見た目が付かない");
        net.minecraft.network.chat.Component n = com.mmmo.loot.GearLooks.name(ring);
        T.check(n != null && n.getContents() instanceof TranslatableContents tc && tc.getArgs()[0] instanceof net.minecraft.network.chat.Component a
                && a.getContents() instanceof TranslatableContents ac && ac.getKey().equals("look.mmmo.amethyst_geode.acc")
                && tc.getArgs()[1] instanceof net.minecraft.network.chat.Component k && k.getContents() instanceof TranslatableContents kc && kc.getKey().equals("gear.mmmo.kind.ring"), "指輪の名前");
        helper.succeed();
    }
}
