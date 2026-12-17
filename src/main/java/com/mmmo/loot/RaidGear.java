package com.mmmo.loot;

import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModDataComponents;
import java.util.List;
import java.util.Map;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * レイドの報酬の固有武器(依頼者の決定 2026-11-21: 固有能力は持たせない。名前・専用の見た目・レア度と、強い付与効果の並び)。
 * 付与効果の並びはボスごとに決まっていて(LINEUP。ボスの主題の順)、マイナスの行が無い。変わるのは値だけ。
 * 成績(貢献の段)はレア度に出る(world/Raids.REWARD_RARITY)。レア度の行の数だけ、並びの頭から付く(金ほど多い)。
 * 名前は武器の種類ごとの固有名、見た目は専用(loot/GearLooks の印 raid_<ボス>。形と名前は tools/gen_raid_gear.py)。
 * レイドのボスを足す時は、ここに並びを 1 つ、tools/gen_raid_gear.py に形と名前を 1 組足す。並びの中身は私の判断の初期値。
 */
public final class RaidGear {

    /**
     * ボス → 付与効果の並び(頭から、レア度の行の数だけ付く)。頭の 3 行に、ボスの主題の行・スキルの傷 %・通常攻撃の傷 % を必ず入れる
     * (追加効果の「スキルの傷」は全クラスのスキル(魔法を含む)に効く。「通常攻撃の傷」は左クリックの攻撃だけ)。武器の種類で並びは変えない。
     */
    public static final Map<String, List<AffixType>> LINEUP = Map.of(
            // 火口の竜: 爆ぜる火と力(属性の行は 2026-11-28 に外した)
            "crater_dragon", List.of(AffixType.EXPLODING, AffixType.SPELL_PCT, AffixType.MELEE_PCT, AffixType.CRIT_DAMAGE, AffixType.STRENGTH, AffixType.MAX_HP, AffixType.SPELL_RAW),
            // 星降りの大角羊: 速さと突進
            "star_ram", List.of(AffixType.ATTACK_SPEED, AffixType.SPELL_PCT, AffixType.MELEE_PCT, AffixType.WALK_SPEED, AffixType.CRIT_DAMAGE, AffixType.AGILITY, AffixType.MAX_HP),
            // 仮面の大梟: 夜の狩り(急所と、マナを盗む。属性の行は 2026-11-28 に外した)
            "mask_owl", List.of(AffixType.CRIT_DAMAGE, AffixType.SPELL_PCT, AffixType.MELEE_PCT, AffixType.MANA_STEAL, AffixType.DEXTERITY, AffixType.ATTACK_SPEED, AffixType.WALK_SPEED),
            // 願いの大器の巨像: 願いと富(棘。属性の行は 2026-11-28 に外した)
            "vessel_colossus", List.of(AffixType.THORNS, AffixType.SPELL_PCT, AffixType.MELEE_PCT, AffixType.LOOT_BONUS, AffixType.MAX_HP, AffixType.DEFENSE, AffixType.XP_BONUS),
            // 氷晶の飛竜: 氷の鏡と魔力(返す。属性の行は 2026-11-28 に外した)
            "frost_wyvern", List.of(AffixType.REFLECTION, AffixType.SPELL_PCT, AffixType.MELEE_PCT, AffixType.MAX_MANA, AffixType.MANA_REGEN, AffixType.CRIT_DAMAGE, AffixType.SPELL_RAW),
            // 恨みの鯨: 恨み(吸う・毒・返す・癒える。属性の行は 2026-11-28 に外した)
            "grudge_whale", List.of(AffixType.LIFE_STEAL, AffixType.SPELL_PCT, AffixType.MELEE_PCT, AffixType.POISON, AffixType.THORNS, AffixType.MAX_HP, AffixType.HP_REGEN),
            // 灰に沈む王(2026-12-08): 民の願い(経験)と燃える願いの炉(魔力を奪う・急所)。専用の見た目はまだ無い(Blockbench の形が要る)
            "sunken_ash_king", List.of(AffixType.XP_BONUS, AffixType.SPELL_PCT, AffixType.MELEE_PCT, AffixType.MANA_STEAL, AffixType.CRIT_DAMAGE, AffixType.LIFE_STEAL, AffixType.SPELL_RAW));

    private RaidGear() {}

    public static boolean known(String boss) {
        return LINEUP.containsKey(boss);
    }

    /** 付く並び(純関数): レア度の行の数だけ頭から。 */
    public static List<AffixType> lineup(BaselineData d, String boss, GearRarity rarity) {
        List<AffixType> all = new java.util.ArrayList<>(LINEUP.getOrDefault(boss, List.of()));
        all.removeIf(t -> !GearGen.allowed(t, 0));   // 武器に付かない種類は飛ばして次の行(2026-11-24)
        int n = Math.min(Math.min(GearGen.lines(d.growth().affix(), rarity, 0), all.size()), GearData.MAX_AFFIXES);
        return List.copyOf(all.subList(0, n));
    }

    /** 固有武器を作る(並びは決まり、値だけ乱数。マイナスの行なし。専用の見た目と名前の印つき)。知らないボスなら空。 */
    public static ItemStack create(BaselineData d, Item item, String boss, int level, GearRarity rarity, RandomSource rnd) {
        if (!known(boss)) return ItemStack.EMPTY;
        ItemStack s = new ItemStack(item);
        s.set(ModDataComponents.GEAR, GearGen.rollFixed(d, level, rarity, lineup(d, boss, rarity), List.of(), rnd));
        GearLooks.mark(s, GearLooks.RAID_PREFIX + boss);
        return s;
    }
}
