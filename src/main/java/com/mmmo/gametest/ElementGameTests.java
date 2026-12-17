package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.element.Element;
import com.mmmo.combat.element.Elements;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.GearData;
import com.mmmo.world.Continent;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 属性(依頼者の決定 2026-11-16: Wynncraft と同じ): 傷の分け方、弱点と耐性、守り、落とし物と製作の武器の属性、補正値の種類。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ElementGameTests {

    @GameTest(template = "empty")
    public static void elementsSplitAndModify(GameTestHelper helper) {
        // 与える傷(Wynncraft 式): 無属性 6 + 火 4 × (1 + 0.5) − 敵の守り 2 = 6 + 4
        Map<Element, Float> shares = new EnumMap<>(Element.class);
        shares.put(Element.FIRE, 0.4F);
        Map<Element, Double> bonus = new EnumMap<>(Element.class), def = new EnumMap<>(Element.class);
        bonus.put(Element.FIRE, 0.5);
        def.put(Element.FIRE, 2.0);
        T.near(Elements.outgoing(10, shares, bonus, def), 6 + 4, 1e-6, "敵の守りを引く");
        def.put(Element.FIRE, 100.0);
        T.near(Elements.outgoing(10, shares, bonus, def), 6, 1e-6, "属性の分は 0 未満にならない");
        def.put(Element.FIRE, -3.0);
        T.near(Elements.outgoing(10, shares, bonus, def), 6 + 6 + 3, 1e-6, "弱点は固定の量を足す");
        T.near(Elements.outgoing(10, Map.of(), bonus, def), 10, 1e-9, "無属性の武器");
        // 受ける傷: 属性の分 3 から守りを引く。マイナスの守りは足す
        T.near(Elements.incoming(10, 0.3, 2), 7 + 1, 1e-9, "守り");
        T.near(Elements.incoming(10, 0.3, 50), 7, 1e-9, "守りは属性の分まで");
        T.near(Elements.incoming(10, 0.3, -4), 7 + 3 + 4, 1e-9, "マイナスの守り");
        // 属性の守りの式: 素 + |素| × %
        T.near(Elements.total(100, 0.1), 110, 1e-9, "素の守りに % を掛ける");
        T.near(Elements.total(-100, 0.5), -50, 1e-9, "マイナスの素は % で小さくなる");
        // 防具の素の守り: レア度の数だけ
        ItemStack armor = new ItemStack(ModItems.ARMOR.get());
        armor.set(ModDataComponents.GEAR.get(), GearData.of(20, GearRarity.EPIC, 0F, List.of(), List.of(), GearData.MAX_DURABILITY));
        Elements.armorDefense(armor, RandomSource.create(3));
        T.check(Elements.armorRaw(armor).size() == Elements.ARMOR_COUNT[GearRarity.EPIC.ordinal()], "エピックの防具の素の守りの数: " + Elements.armorRaw(armor));
        // 弱点の巡りと地域の属性
        for (Element e : Element.values()) T.check(e.weakTo() != e && e.damageAffix().id().startsWith(e.id()) && e.defenseAffix().id().startsWith(e.id()), "属性の決まり " + e);
        T.check(Elements.regionElement(Continent.Region.CALM) == Element.FIRE && Elements.regionElement(Continent.Region.GLACIE) == Element.WATER, "地域の属性");
        // 落とし物: 属性は乱数(地域に関係しない)、割合はレア度、ノーマルは持たない
        ItemStack sword = new ItemStack(ModItems.SWORD.get());
        sword.set(ModDataComponents.GEAR.get(), GearData.of(10, GearRarity.RARE, 0F, List.of(), List.of(), GearData.MAX_DURABILITY));
        Elements.onDrop(sword, Continent.Region.CALM.labelX, Continent.Region.CALM.labelZ, true, RandomSource.create(1));
        T.check(Elements.shares(sword).size() == 1 && Elements.shares(sword).values().iterator().next() == Elements.RARITY_SHARE[GearRarity.RARE.ordinal()], "落とし物の属性: " + Elements.shares(sword));
        java.util.Set<Element> seen = java.util.EnumSet.noneOf(Element.class);
        RandomSource rnd = RandomSource.create(5);
        for (int k = 0; k < 200; k++) {
            ItemStack s = sword.copy();
            Elements.onDrop(s, Continent.Region.CALM.labelX, Continent.Region.CALM.labelZ, true, rnd);
            seen.addAll(Elements.shares(s).keySet());
        }
        T.check(seen.size() == Element.values().length, "同じ地域でも全部の属性が出ない: " + seen);
        ItemStack plain = new ItemStack(ModItems.SWORD.get());
        plain.set(ModDataComponents.GEAR.get(), GearData.of(10, GearRarity.NORMAL, 0F, List.of(), List.of(), GearData.MAX_DURABILITY));
        Elements.onDrop(plain, 0, 0, true, RandomSource.create(1));
        T.check(Elements.shares(plain).isEmpty(), "ノーマルに属性");
        T.check(Elements.craftedRegion("glacie_sword") == Element.WATER && Elements.craftedRegion("smith_sword") == null, "製作の地域の武器の属性");
        T.check(AffixType.valueOf("FIRE_DEFENSE").getSerializedName().equals("fire_defense") && AffixType.valueOf("ELEMENTAL_DAMAGE").getSerializedName().equals("elemental_damage"), "属性の補正値");
        helper.succeed();
    }

    /** 敵の弱点(体力の札と帯の横に出す。依頼者の指示 2026-11-17): 守りがマイナスの属性だけ、文に属性の名前。 */
    @GameTest(template = "empty")
    public static void mobWeaknessShown(GameTestHelper helper) {
        com.mmmo.mob.MmmoMob wolf = helper.spawnWithNoFreeWill(com.mmmo.core.registry.ModEntityTypes.PLAINS_WOLF.get(), 2, 2, 2);
        java.util.List<com.mmmo.combat.element.Element> weak = Elements.mobWeaknesses(wolf);
        T.check(!weak.isEmpty(), "弱点が無い");
        for (com.mmmo.combat.element.Element e : com.mmmo.combat.element.Element.values())
            T.check(weak.contains(e) == (Elements.mobDefenseRatio(wolf, e) < 0), "弱点の判定: " + e);
        String text = Elements.weaknessText(wolf).getString();
        for (com.mmmo.combat.element.Element e : weak)
            T.check(text.contains(net.minecraft.network.chat.Component.translatable(e.nameKey()).getString()), "弱点の文に名前が無い: " + text);
        wolf.discard();
        helper.succeed();
    }
}
