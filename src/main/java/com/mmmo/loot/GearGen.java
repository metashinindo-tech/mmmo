package com.mmmo.loot;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.playerclass.ClassDefs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 装備を作る。レベルとレア度を決めると、レア度の上がり幅・個体差・追加効果の行を乱数で決める(手に入れた時に確定)。 */
public final class GearGen {

    private GearGen() {}

    /** 個体差なしのノーマル(初期の装備・店の品)。 */
    public static ItemStack plain(Item item, int level) {
        ItemStack s = new ItemStack(item);
        s.set(ModDataComponents.GEAR, GearData.of(level, GearRarity.NORMAL, 0F, List.of(), List.of(), GearData.MAX_DURABILITY));
        return s;
    }

    /** 乱数で決めた個体(落とし物・報酬)。 */
    public static ItemStack create(BaselineData d, Item item, int level, GearRarity rarity, RandomSource rnd) {
        ItemStack s = new ItemStack(item);
        s.set(ModDataComponents.GEAR, roll(d, level, rarity, group(Gear.slotOf(s)), rnd));
        return s;
    }

    /** 補正値の出やすさの分類(0 = 武器、1 = 防具、2 = 装飾品)。 */
    /** 装飾品の分類と、良い行の数の差(Wynncraft の装飾品はレア度が同じでも付与が 1 つほど少ない。依頼者の指示 2026-11-16)。 */
    public static final int ACCESSORY_GROUP = 2, ACCESSORY_LINES = -1;

    /** 良い行の数(レア度の数。装飾品は ACCESSORY_LINES だけ少なく、1 より減らさない)。 */
    public static int lines(BaselineData.Affix a, GearRarity rarity, int group) {
        int n = a.lineCount(rarity);
        return n > 0 && group == ACCESSORY_GROUP ? Math.max(1, n + ACCESSORY_LINES) : n;
    }

    /** 武器に付かない追加効果(依頼者の指示 2026-11-24「武器に体力増加の付与はつかないように」。マイナスの行も付けない)。 */
    public static final java.util.Set<AffixType> NOT_ON_WEAPON = java.util.Set.of(AffixType.MAX_HP);

    /** その部位の分類(group 0 = 武器)に付いてよい追加効果か。属性の傷・属性の守りはどの部位にも付けない(依頼者の指示 2026-11-28)。 */
    public static boolean allowed(AffixType t, int group) {
        return !t.element() && !t.removed() && (group != 0 || !NOT_ON_WEAPON.contains(t));
    }

    /** 付いてはいけない行を除く。 */
    public static List<GearData.Affix> allowedLines(List<GearData.Affix> lines, int group) {
        List<GearData.Affix> out = new ArrayList<>();
        for (GearData.Affix l : lines) if (allowed(l.type(), group)) out.add(l);
        return out;
    }

    public static int group(com.mmmo.core.balance.GearSlot slot) {
        if (slot == null || slot == com.mmmo.core.balance.GearSlot.WEAPON) return 0;
        return switch (slot) {
            case RING, NECKLACE, BRACELET -> 2;
            default -> 1;
        };
    }

    /** 個体の記録を乱数で決める(武器として)。 */
    public static GearData roll(BaselineData d, int level, GearRarity rarity, RandomSource rnd) {
        return roll(d, level, rarity, 0, rnd);
    }

    /**
     * 個体の記録を乱数で決める。補正値は Wynncraft 式(依頼者の決定 2026-11-13): レア度の数(+ 確率で 1 つ)を、部位の分類の重みで
     * 重ならずに選ぶ。マイナスになれる種類は確率でマイナス(上限あり)。個体差はプラス 30〜130%・マイナス 70〜130%。
     */
    public static GearData roll(BaselineData d, int level, GearRarity rarity, int group, RandomSource rnd) {
        BaselineData.Growth g = d.growth();
        // レア度の上がり幅: レア度ごとに決まった値(Wynncraft 式。2026-11-15)
        double bonus = Baseline.rarityBonusMax(d, rarity);
        List<Float> rolls = new ArrayList<>();
        for (int k = 0; k < GearData.Main.values().length; k++) rolls.add((float) rollOne(g, rnd));
        // 補正値: 同じ種類は 1つまで
        BaselineData.Affix a = g.affix();
        List<AffixType> pool = new ArrayList<>();
        for (AffixType t : AffixType.values()) if (a.id(t.id()).weight(group) > 0 && allowed(t, group)) pool.add(t);
        List<GearData.Affix> affixes = new ArrayList<>();
        int lines = lines(a, rarity, group);
        if (lines > 0 && rnd.nextDouble() < a.extraLine()) lines++;
        // マイナスの行は、良い行とは別に足す(Wynncraft と同じ。レア以上で平均 1 個: 上限の数だけ確率で。2026-11-16)
        int wantNeg = 0;
        if (rarity.ordinal() >= GearRarity.RARE.ordinal()) for (int k = 0; k < a.negativeMax(); k++) if (rnd.nextDouble() < a.negativeChance()) wantNeg++;
        lines = Math.min(Math.min(lines + wantNeg, pool.size()), GearData.MAX_AFFIXES);
        for (int k = 0; k < lines; k++) {
            // 前から良い行、最後の wantNeg 個はマイナスになれる種類から選んでマイナスにする
            boolean neg = k >= lines - wantNeg;
            List<AffixType> from = new ArrayList<>();
            for (AffixType t : pool) if (!neg || a.id(t.id()).negative()) from.add(t);
            if (from.isEmpty()) {
                if (neg) break;
                from = pool;
            }
            double total = 0;
            for (AffixType t : from) total += a.id(t.id()).weight(group);
            double pick = rnd.nextDouble() * total;
            AffixType t = from.get(from.size() - 1);
            for (AffixType c : from) {
                pick -= a.id(c.id()).weight(group);
                if (pick < 0) {
                    t = c;
                    break;
                }
            }
            pool.remove(t);
            double roll = neg ? Baseline.ID_NEG_MIN + rnd.nextDouble() * (Baseline.ID_NEG_MAX - Baseline.ID_NEG_MIN)
                    : Baseline.ID_POS_MIN + rnd.nextDouble() * (Baseline.ID_POS_MAX - Baseline.ID_POS_MIN);
            affixes.add(new GearData.Affix(t, (float) roll, neg));
        }
        return GearData.of(Baseline.clampLevel(d, level), rarity, (float) bonus, rolls, affixes, GearData.MAX_DURABILITY);
    }

    /** 補正値の値だけを引き直す(ハナミヤの再鑑定)。種類とマイナスかはそのまま、範囲は roll と同じ。 */
    public static List<GearData.Affix> rerollValues(List<GearData.Affix> affixes, RandomSource rnd) {
        List<GearData.Affix> out = new ArrayList<>();
        for (GearData.Affix a : affixes) {
            double roll = a.negative() ? Baseline.ID_NEG_MIN + rnd.nextDouble() * (Baseline.ID_NEG_MAX - Baseline.ID_NEG_MIN)
                    : Baseline.ID_POS_MIN + rnd.nextDouble() * (Baseline.ID_POS_MAX - Baseline.ID_POS_MIN);
            out.add(new GearData.Affix(a.type(), (float) roll, a.negative()));
        }
        return List.copyOf(out);
    }

    private static double rollOne(BaselineData.Growth g, RandomSource rnd) {
        double r = (rnd.nextDouble() * 2 - 1) * g.rollRange();
        return r == 0 ? 0.0 : r;   // 個体差なし(roll_range 0)の時に -0.0 を作らない(保存の読み書きで別物になる)
    }

    /** レア度を重みで選ぶ。 */
    public static GearRarity rollRarity(BaselineData d, RandomSource rnd) {
        BaselineData.Drops drops = d.growth().drops();
        double total = 0;
        for (GearRarity r : GearRarity.values()) total += drops.weight(r);
        if (total <= 0) return GearRarity.NORMAL;
        double x = rnd.nextDouble() * total;
        for (GearRarity r : GearRarity.values()) {
            x -= drops.weight(r);
            if (x < 0) return r;
        }
        return GearRarity.NORMAL;
    }

    /** 落とし物の基礎アイテムを選ぶ(防具 4・装飾品 3 と、クラスがあればその武器。等しい確率)。 */
    public static Item randomItem(String classId, RandomSource rnd) {
        return randomItem(classId, rnd, true);
    }

    /** accessories = 装飾品も入れるか(敵の落とし物は入れない: 装飾品は洞窟の表だけ。依頼者の指示 2026-11-14・2026-11-17)。 */
    public static Item randomItem(String classId, RandomSource rnd, boolean accessories) {
        List<Item> pool = new ArrayList<>(List.of(ModItems.HELM.get(), ModItems.ARMOR.get(), ModItems.GREAVES.get(), ModItems.BOOTS.get()));
        if (accessories) pool.addAll(List.of(ModItems.RING.get(), ModItems.NECKLACE.get(), ModItems.BRACELET.get()));
        if (ClassDefs.exists(classId)) {
            Item weapon = BuiltInRegistries.ITEM.get(ClassDefs.of(classId).weapon());
            if (weapon != Items.AIR) pool.add(weapon);
        }
        Item picked = pool.get(rnd.nextInt(pool.size()));
        // 敵の落とし物の武器は、自分のクラスの武器 70%・他のクラスの武器 30%(依頼者の決定 2026-11-23)。召喚士の武器は杖だけ(依頼者の決定 2026-12-09。前は 5 種)
        if (!accessories && ClassDefs.exists(classId)
                && picked == BuiltInRegistries.ITEM.get(ClassDefs.of(classId).weapon()) && rnd.nextDouble() >= OWN_WEAPON_CHANCE) {
            List<Item> others = otherWeapons(classId);
            if (!others.isEmpty()) picked = others.get(rnd.nextInt(others.size()));
        }
        return picked;
    }

    /** 敵の落とし物の武器が自分のクラスの物になる割合。 */
    public static final double OWN_WEAPON_CHANCE = 0.7;

    /** 自分のクラスの武器を除いた、他の基本職の武器(重なりなし)。 */
    public static List<Item> otherWeapons(String classId) {
        Item own = BuiltInRegistries.ITEM.get(ClassDefs.of(classId).weapon());
        List<Item> out = new ArrayList<>();
        for (String c : List.of(ClassDefs.WARRIOR, ClassDefs.KNIGHT, ClassDefs.MAGE, ClassDefs.ASSASSIN, ClassDefs.ARCHER)) {
            if (!ClassDefs.exists(c)) continue;
            Item w = BuiltInRegistries.ITEM.get(ClassDefs.of(c).weapon());
            if (w != Items.AIR && w != own && !out.contains(w)) out.add(w);
        }
        return out;
    }

    /**
     * 敵の落とし物(無ければ空)。
     *
     * @param factor 格下狩りの倍率(確率に掛ける)
     */
    public static ItemStack drop(BaselineData d, com.mmmo.core.balance.MobRole role, int mobLevel, String classId, double factor, RandomSource rnd) {
        if (rnd.nextDouble() >= d.growth().drops().chanceOf(role) * factor) return ItemStack.EMPTY;
        return Gear.markUnidentified(create(d, randomItem(classId, rnd, false), mobLevel, rollRarity(d, rnd), rnd));  // アンコモン以上は未鑑定。装飾品は落とさない
    }

    /** 落とし物(場所つき): 武器は属性を持つ(combat/element/Elements.onDrop)。 */
    private static ItemStack withElement(ItemStack s, double x, double z, boolean fixed, RandomSource rnd) {
        return com.mmmo.combat.element.Elements.onDrop(s, x, z, fixed, rnd);
    }

    /** 高さを問わない呼び出し(地上扱い)。 */
    /**
     * 倒した場所の表(DropTable.at)から落とす(依頼者の決定 2026-11-14: 場所ごとに武器種と付与内容が決まり、値だけ変わる)。表の無い地域は drop と同じ。
     * 確率とレア度は基準表のまま。そのレア度の品が表に無ければ 1 段ずつ下げる。武器はクラスに関係なく落とす(依頼者の指示 2026-11-14)。
     */
    public static ItemStack dropAt(BaselineData d, com.mmmo.core.balance.MobRole role, int mobLevel, String classId, double factor, double x, double z, RandomSource rnd) {
        return dropAt(d, role, mobLevel, classId, factor, x, 1.0E9, z, rnd);
    }

    public static ItemStack dropAt(BaselineData d, com.mmmo.core.balance.MobRole role, int mobLevel, String classId, double factor, double x, double y, double z, RandomSource rnd) {
        DropTable table = DropTable.at(x, y, z);
        if (table == null) return withElement(drop(d, role, mobLevel, classId, factor, rnd), x, z, false, rnd);
        if (rnd.nextDouble() >= d.growth().drops().chanceOf(role) * factor) return ItemStack.EMPTY;
        DropTable.Entry e = pickEntry(table, classId, rollRarity(d, rnd), rnd);
        if (e == null) return ItemStack.EMPTY;
        ItemStack out = createFixed(d, complete(d, table, e), mobLevel, rnd);
        GearLooks.mark(out, DropTable.idOf(table));   // 場所の見た目と名前(依頼者の指示 2026-11-17)
        return withElement(Gear.markUnidentified(out), x, z, true, rnd);  // アンコモン以上は未鑑定
    }

    /**
     * 表の品の追加効果を、レア度の良い行の数まで足す(Wynncraft に揃えた行の数。依頼者の決定 2026-11-16)。足す種類は同じ表の品の追加効果から、
     * レア度の高い品の順・書いた順に(決まった順なので、場所ごとに付与内容が決まり値だけ変わる決まりはそのまま)。
     * レア以上でマイナスの無い品は、同じ表のマイナスになれる種類から 1 つをマイナスの行として足す(Wynncraft の平均 1 個)。
     */
    public static DropTable.Entry complete(BaselineData d, DropTable table, DropTable.Entry e) {
        BaselineData.Affix a = d.growth().affix();
        Item item = BuiltInRegistries.ITEM.get(e.item());
        int group = group(Gear.slotOf(new ItemStack(item)));
        List<AffixType> order = new ArrayList<>();
        List<DropTable.Entry> sorted = new ArrayList<>(table.entries());
        sorted.sort((x, y) -> y.rarity().ordinal() - x.rarity().ordinal());
        for (DropTable.Entry o : sorted) for (AffixType t : o.affixes()) if (!order.contains(t)) order.add(t);
        for (AffixType t : AffixType.values()) if (!order.contains(t)) order.add(t);   // 表の種類で足りない時だけ(種類の並び)
        List<AffixType> affixes = new ArrayList<>(e.affixes());
        List<AffixType> negative = new ArrayList<>(e.negative());
        affixes.removeIf(t -> !allowed(t, group));
        negative.removeIf(t -> !allowed(t, group));
        int good = affixes.size() - negative.size(), want = lines(a, e.rarity(), group);
        // 表の行が多い時(装飾品)は、後ろの良い行から落とす(決まった順なので、場所ごとに付与内容が決まる決まりはそのまま)
        for (int k = affixes.size() - 1; k >= 0 && good > want; k--) {
            if (negative.contains(affixes.get(k))) continue;
            affixes.remove(k);
            good--;
        }
        for (AffixType t : order) {
            if (good >= want || affixes.size() >= GearData.MAX_AFFIXES) break;
            if (affixes.contains(t) || a.id(t.id()).weight(group) <= 0 || !allowed(t, group)) continue;
            affixes.add(t);
            good++;
        }
        if (e.rarity().ordinal() >= GearRarity.RARE.ordinal() && negative.isEmpty() && affixes.size() < GearData.MAX_AFFIXES) {
            for (AffixType t : order) {
                if (affixes.contains(t) || !a.id(t.id()).negative() || a.id(t.id()).weight(group) <= 0 || !allowed(t, group)) continue;
                affixes.add(t);
                negative.add(t);
                break;
            }
        }
        return new DropTable.Entry(e.item(), e.rarity(), List.copyOf(affixes), List.copyOf(negative));
    }

    /** 表から 1 つ選ぶ(rarity の品が無ければ 1 段ずつ下げる。武器もクラスに関係なく選ぶ)。無ければ null。 */
    @javax.annotation.Nullable
    public static DropTable.Entry pickEntry(DropTable table, String classId, GearRarity rarity, RandomSource rnd) {
        for (int r = rarity.ordinal(); r >= 0; r--) {
            List<DropTable.Entry> pool = new ArrayList<>();
            for (DropTable.Entry e : table.entries()) {
                if (e.rarity().ordinal() != r) continue;
                Item item = BuiltInRegistries.ITEM.get(e.item());
                if (item == Items.AIR) continue;
                pool.add(e);
            }
            if (pool.isEmpty()) continue;
            // 装飾品のある表(洞窟): 装飾品が ACCESSORY_SHARE、残りを武器と防具で分ける(依頼者の決定 2026-12-09「洞窟の装飾品落ちる確率上げて」。前は全部の品が同じ割合 = 12 種のうち 3 種で 25%)
            List<DropTable.Entry> acc = new ArrayList<>(), rest = new ArrayList<>();
            for (DropTable.Entry e : pool) (accessory(e) ? acc : rest).add(e);
            if (acc.isEmpty() || rest.isEmpty()) return pool.get(rnd.nextInt(pool.size()));
            List<DropTable.Entry> from = rnd.nextDouble() < ACCESSORY_SHARE ? acc : rest;
            return from.get(rnd.nextInt(from.size()));
        }
        return null;
    }

    /** 装飾品のある表(洞窟)で、落ちた装備が装飾品になる割合。 */
    public static final double ACCESSORY_SHARE = 0.4;

    private static boolean accessory(DropTable.Entry e) {
        return group(Gear.slotOf(new ItemStack(BuiltInRegistries.ITEM.get(e.item())))) == 2;   // 2 = 装飾品(group)
    }

    /** 表の 1 つを作る(アイテム・レア度・追加効果の種類はそのまま、値だけ乱数)。 */
    public static ItemStack createFixed(BaselineData d, DropTable.Entry e, int level, RandomSource rnd) {
        ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(e.item()));
        s.set(ModDataComponents.GEAR, rollFixed(d, level, e.rarity(), e.affixes(), e.negative(), rnd));
        return s;
    }

    /** 追加効果の種類を決めて個体の記録を作る(上がり幅・個体差・追加効果の値は roll と同じ範囲の乱数)。 */
    public static GearData rollFixed(BaselineData d, int level, GearRarity rarity, List<AffixType> types, List<AffixType> negative, RandomSource rnd) {
        BaselineData.Growth g = d.growth();
        double bonus = Baseline.rarityBonusMax(d, rarity);   // 決まった値(Wynncraft 式。2026-11-15)
        List<Float> rolls = new ArrayList<>();
        for (int k = 0; k < GearData.Main.values().length; k++) rolls.add((float) rollOne(g, rnd));
        List<GearData.Affix> affixes = new ArrayList<>();
        for (AffixType t : types) {
            if (affixes.size() >= GearData.MAX_AFFIXES) break;
            boolean neg = negative.contains(t);
            double roll = neg ? Baseline.ID_NEG_MIN + rnd.nextDouble() * (Baseline.ID_NEG_MAX - Baseline.ID_NEG_MIN)
                    : Baseline.ID_POS_MIN + rnd.nextDouble() * (Baseline.ID_POS_MAX - Baseline.ID_POS_MIN);
            affixes.add(new GearData.Affix(t, (float) roll, neg));
        }
        return GearData.of(Baseline.clampLevel(d, level), rarity, (float) bonus, rolls, affixes, GearData.MAX_DURABILITY);
    }
}
