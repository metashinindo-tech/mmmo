package com.mmmo.loot;

import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.playerclass.Stat;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 装備の読み方。個体の記録(GearData)と基準表から、実際の数値を出す(純関数)。
 * 装備 = 武器(WeaponItem)・防具(GearArmorItem)・装飾品(AccessoryItem)。
 */
public final class Gear {

    private Gear() {}

    /** 装備の枠。装備でなければ null。 */
    @Nullable
    public static GearSlot slotOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.getItem() instanceof WeaponItem) return GearSlot.WEAPON;
        if (stack.getItem() instanceof GearArmorItem a) return a.gearSlot();
        if (stack.getItem() instanceof AccessoryItem a) return a.gearSlot();
        return null;
    }

    /** 盾が足す最大体力の割合(同じレベル・同じ値の胸の防具の体力に掛ける。依頼者の決定 2026-11-17: 盾は最大体力だけ・騎士だけ・製作だけ)。 */
    public static final double SHIELD_HP_SHARE = 0.6;

    /** 作った盾か(バニラの盾に装備の記録がある物)。 */
    public static boolean isShield(ItemStack stack) {
        return stack.is(net.minecraft.world.item.Items.SHIELD) && stack.has(ModDataComponents.GEAR.get());
    }

    /** 作った盾が足す最大体力(作っていない盾は 0)。 */
    public static double shieldHp(BaselineData d, ItemStack stack) {
        if (!isShield(stack)) return 0;
        GearData g = data(stack);
        return Baseline.gearHp(d, GearSlot.CHEST, g.level(), GearRarity.NORMAL, g.bonus(), g.roll(GearData.Main.HP)) * power(d, g) * SHIELD_HP_SHARE * com.mmmo.craft.forge.Forging.statMult(stack);
    }

    public static boolean isGear(ItemStack stack) {
        return slotOf(stack) != null;
    }

    /** 個体の記録。コンポーネントが無い装備は Lv1・ノーマル・個体差なし。 */
    public static GearData data(ItemStack stack) {
        GearData d = stack.get(ModDataComponents.GEAR);
        return d != null ? d : GearData.BASE;
    }

    /** レア度の色(名前とツールチップ)。 */
    public static int color(GearRarity rarity) {
        return switch (rarity) {
            case NORMAL -> 0xFFFFFF;
            case UNCOMMON -> 0x5FD35F;
            case RARE -> 0x4A9CFF;
            case EPIC -> 0xB36BFF;
            case LEGEND -> 0xFFA030;
            case MYTHIC -> 0xFF3B6B;
        };
    }

    /** レア度の名前のキー。 */
    public static String rarityKey(GearRarity rarity) {
        return "rarity.mmmo." + rarity.getSerializedName();
    }

    /** 製作品の色と札(作った装備にレア度は無い。依頼者の指示 2026-11-15)。 */
    public static final int CRAFTED_COLOR = 0x5ADCDC;
    public static final String CRAFTED_KEY = "rarity.mmmo.crafted";
    /** 未鑑定の札と色(鑑定するまでレア度を見せない。依頼者の指示 2026-11-17)。 */
    public static final String UNKNOWN_KEY = "rarity.mmmo.unknown";
    public static final int UNKNOWN_COLOR = 0xA8A8A8;
    /** 未鑑定の値段に使うレア度(本当のレア度が値段から分からないように): 鑑定の費用はレア、未鑑定のまま売るとアンコモンの値段(私の判断)。 */
    public static final GearRarity IDENTIFY_AS = GearRarity.RARE, UNIDENTIFIED_SELL_AS = GearRarity.UNCOMMON;

    /** 鑑定した時の演出の強さ(0 = なし、1 = レア、2 = エピック、3 = レジェンド・ミシック)。依頼者の指示 2026-11-17「レアだった時の演出」。 */
    public static int revealGrade(GearRarity r) {
        return switch (r) {
            case NORMAL, UNCOMMON -> 0;
            case RARE -> 1;
            case EPIC -> 2;
            case LEGEND, MYTHIC -> 3;
        };
    }

    public static boolean crafted(ItemStack stack) {
        return Boolean.TRUE.equals(stack.get(ModDataComponents.CRAFTED.get()));
    }

    /**
     * 主の数値の式に渡すレア度(上がり幅の上限を決めるだけ)。製作品はレア度が無く、上がり幅は素材の★の値(craft/CraftPlan.mainBonus、最大 0.4)なので、
     * レア度の幅で切らないよう伝説の幅(0.875)を渡す。
     */
    public static GearRarity statRarity(ItemStack stack, GearData g) {
        return crafted(stack) ? GearRarity.LEGEND : g.rarity();
    }

    /** 札の文(製作品なら「製作品」、ほかはレア度)。 */
    public static String labelKey(ItemStack stack) {
        if (unidentified(stack)) return UNKNOWN_KEY;   // 鑑定するまでレア度は分からない(依頼者の指示 2026-11-17)
        return crafted(stack) ? CRAFTED_KEY : rarityKey(data(stack).rarity());
    }

    /** 持ち物の枠の背景の濃さ(0〜255。依頼者の決定 2026-11-24: 所持品の背景をレア度の色で半透明に塗る)。 */
    public static final int SLOT_TINT_ALPHA = 0xD8;   // 2026-11-24: 0x70 → 0xC0(丸)→ 0x90(「もっと薄く」)→ 0xD8(見本のぼかした光の丸。縁は絵で消える)

    /** 持ち物の枠の背景の色(ARGB。塗らない物は 0)。鑑定済みの装備だけ。未鑑定とノーマルは塗らない(依頼者の選択 2026-11-24)。 */
    public static int slotTint(ItemStack stack) {
        if (stack.isEmpty() || !isGear(stack) || unidentified(stack)) return 0;
        if (!crafted(stack) && data(stack).rarity() == GearRarity.NORMAL) return 0;   // ノーマルは塗らない(依頼者の指示 2026-11-24)
        return SLOT_TINT_ALPHA << 24 | color(stack) & 0xFFFFFF;
    }

    /** 名前と札の色。 */
    public static int color(ItemStack stack) {
        if (unidentified(stack)) return UNKNOWN_COLOR;
        return crafted(stack) ? CRAFTED_COLOR : color(data(stack).rarity());
    }

    /** レア度の色を付けた名前(アイテムの getName から)。 */
    public static Component styledName(ItemStack stack, Component base) {
        GearData g = data(stack);
        int color = color(stack);
        Component looked = GearLooks.name(stack);   // 落とし物は場所のカタカナの名前(依頼者の指示 2026-11-17)
        if (looked != null) base = looked;
        net.minecraft.network.chat.MutableComponent name = unidentified(stack) ? Component.translatable("gear.mmmo.unidentified_name", base) : base.copy();
        return name.withStyle(s -> s.withColor(color));
    }

    // ---- 数値(1つの装備)。耐久 0 の装備は性能が brokenFactor 倍(壊れはしない)

    /** 耐久による性能の倍率。 */
    public static double power(BaselineData d, GearData g) {
        return g.durability() <= 0 ? d.economy().brokenFactor() : 1.0;
    }

    /** 武器が足す攻撃力(素手に足す量)。武器でなければ 0。 */
    public static double attack(BaselineData d, ItemStack stack) {
        if (!(stack.getItem() instanceof WeaponItem w)) return 0;
        GearData g = data(stack);
        return Baseline.weaponAttack(d, w.baseAttack(), g.level(), statRarity(stack, g), g.bonus(), g.roll(GearData.Main.ATTACK)) * power(d, g) * com.mmmo.craft.forge.Forging.statMult(stack);
    }

    /** 武器が足す呪文の強さ(割合)。呪文の武器(杖)でなければ 0。 */
    public static double spell(BaselineData d, ItemStack stack) {
        if (!(stack.getItem() instanceof WeaponItem w) || !w.spell()) return 0;
        GearData g = data(stack);
        double full = Baseline.weaponSpellPower(d, g.level(), statRarity(stack, g), g.bonus(), g.roll(GearData.Main.SPELL)) * com.mmmo.craft.forge.Forging.statMult(stack);   // 鍛冶の出来(2026-12-11)
        // 呪文の強さは「土台 + 割合」が性能なので、壊れた時はその全体を倍率で落とす(土台は Baseline.SPELL_SHARE。2026-11-25)
        return (Baseline.SPELL_SHARE + full) * power(d, g) - Baseline.SPELL_SHARE;
    }

    /** 防具・装飾品が足す最大体力(行の分は含まない)。 */
    public static double hp(BaselineData d, ItemStack stack) {
        GearSlot slot = slotOf(stack);
        if (slot == null) return 0;
        GearData g = data(stack);
        return Baseline.gearHp(d, slot, g.level(), statRarity(stack, g), g.bonus(), g.roll(GearData.Main.HP)) * power(d, g) * com.mmmo.craft.forge.Forging.statMult(stack);
    }

    /** 装飾品が足す最大マナ(行の分は含まない)。 */
    public static double mana(BaselineData d, ItemStack stack) {
        GearSlot slot = slotOf(stack);
        if (slot == null) return 0;
        GearData g = data(stack);
        return Baseline.gearMana(d, slot, g.level(), statRarity(stack, g), g.bonus(), g.roll(GearData.Main.MANA)) * power(d, g) * com.mmmo.craft.forge.Forging.statMult(stack);
    }

    /** 追加効果の行の数値(ステータスは点、体力・マナは量、クリティカル倍率は足す量)。 */
    /** ミシックの良い行の大きさの倍率(Wynncraft のミシックの付与は 1 つがほかの約 2.5〜3 倍。依頼者の決定 2026-11-16)。 */
    public static final double MYTHIC_AFFIX = 2.5;

    /** 杖の説明の「魔力」= 杖を持つ時の呪文の強さの倍率 × MAGIC_PER_SPELL(依頼者の決定 2026-11-25: 割合でなく実数の表記。Lv1 の杖 = 10)。 */
    public static final double MAGIC_PER_SPELL = 10.0;

    /** 杖の説明の魔力(杖でなければ 0)。 */
    public static long magic(BaselineData d, ItemStack stack) {
        if (!(stack.getItem() instanceof com.mmmo.combat.weapon.WeaponItem w) || !w.spell()) return 0;
        return Math.round((Baseline.SPELL_SHARE + spell(d, stack)) * MAGIC_PER_SPELL);
    }

    public static double affixValue(BaselineData d, GearData g, GearData.Affix a) {
        double v = affixValue(d, a.type(), g.level(), a.roll());
        // 良い行はレア度の倍率(基準表 growth.affix.rarity_mult。依頼者の決定 2026-11-22)。攻撃速度の段は増えすぎるので今のまま(ミシックだけ MYTHIC_AFFIX。私の判断)
        if (!a.negative()) {
            if (a.type().scale() == AffixType.Scale.TIER) {
                if (g.rarity() == com.mmmo.core.balance.GearRarity.MYTHIC) v *= MYTHIC_AFFIX;
            } else {
                v *= d.growth().affix().rarityMultOf(g.rarity());
            }
        }
        return (a.negative() ? -v : v) * power(d, g);
    }

    /**
     * 補正値の出来(依頼者の指示 2026-11-28「落とし物の付与数値にウィンクラフトのようにパーセントを付けて」): 値が引ける範囲のどこに入ったか(0〜100%)。
     * 良い行は ID_POS_MIN(0%)〜ID_POS_MAX(100%)、マイナスの行は小さいほど良いので ID_NEG_MAX(0%)〜ID_NEG_MIN(100%)。範囲の外は 0〜100 に収める。
     */
    public static int rollPercent(GearData.Affix a) {
        double t = a.negative() ? (Baseline.ID_NEG_MAX - a.roll()) / (Baseline.ID_NEG_MAX - Baseline.ID_NEG_MIN)
                : (a.roll() - Baseline.ID_POS_MIN) / (Baseline.ID_POS_MAX - Baseline.ID_POS_MIN);
        if (!Double.isFinite(t)) return 0;
        return (int) Math.round(Math.max(0.0, Math.min(1.0, t)) * 100);
    }

    /**
     * 補正値の大きさ(符号なし)。ステータスは点、体力・マナは量、割合の種類は割合、固定の傷は量。
     * 基準値 = 基準表の種類ごとの base × 尺度(AffixType.Scale)。個体差の倍率 = 1 + roll。
     */
    public static double affixValue(BaselineData d, AffixType type, int level, double roll) {
        BaselineData.Affix a = d.growth().affix();
        double k = 1.0 + Baseline.clampAffixRoll(roll);
        return switch (type) {
            case MAX_HP -> Baseline.affixHp(d, level, roll);
            case MAX_MANA -> Baseline.affixMana(d, level, roll);
            case CRIT_DAMAGE -> Baseline.affixCritDamage(d, roll);
            default -> switch (type.scale()) {
                case STAT -> Baseline.affixStat(d, level, roll);
                case HP -> Baseline.playerHp(d, level) * a.id(type.id()).base() * k;
                case MANA -> (100.0 + Baseline.gearManaTotal(d, level)) * a.id(type.id()).base() * k;
                case DPS -> Baseline.playerDps(d, level) * a.id(type.id()).base() * k;
                case PCT -> a.id(type.id()).base() * k;
                case TIER -> a.id(type.id()).base() * k;   // 攻撃速度の段にも個体差(依頼者の決定 2026-11-15。端数の段は AttackSpeed が間を取る)
            };
        };
    }

    // ---- 値段と耐久

    /** 売値。装備でなければ 0。 */
    public static long sellPrice(BaselineData d, ItemStack stack) {
        GearSlot slot = slotOf(stack);
        if (slot == null) return 0L;
        GearData g = data(stack);
        return Baseline.gearSellPrice(d, slot, g.level(), unidentified(stack) ? UNIDENTIFIED_SELL_AS : g.rarity());
    }

    /** 修理費。装備でないか、減っていなければ 0。 */
    public static long repairCost(BaselineData d, ItemStack stack) {
        GearSlot slot = slotOf(stack);
        if (slot == null) return 0L;
        GearData g = data(stack);
        return Baseline.repairCost(d, slot, g.level(), GearData.MAX_DURABILITY - g.durability());
    }

    // ---- 未鑑定(Wynncraft の鑑定。依頼者の指示 2026-11-13)

    /** 未鑑定か。未鑑定の装備は効かず(着けても数値が入らない)、強化とカードもできない。 */
    public static boolean unidentified(ItemStack stack) {
        return Boolean.TRUE.equals(stack.get(ModDataComponents.UNIDENTIFIED.get()));
    }

    /** 未鑑定にする(ノーマルはしない)。 */
    public static ItemStack markUnidentified(ItemStack stack) {
        if (isGear(stack) && data(stack).rarity() != GearRarity.NORMAL) stack.set(ModDataComponents.UNIDENTIFIED.get(), true);
        return stack;
    }

    /** 鑑定の費用(未鑑定でなければ 0)= 売値 × 基準表 economy.identify。 */
    public static long identifyCost(BaselineData d, ItemStack stack) {
        if (!unidentified(stack)) return 0L;
        GearData g = data(stack);
        GearSlot slot = slotOf(stack);
        return slot == null ? 0L : Math.max(1L, Math.round(Baseline.gearSellPrice(d, slot, g.level(), IDENTIFY_AS) * d.economy().identify()));
    }

    /** 鑑定する(印を外す)。外したら true。 */
    public static boolean identify(ItemStack stack) {
        if (!unidentified(stack)) return false;
        stack.remove(ModDataComponents.UNIDENTIFIED.get());
        return true;
    }

    /** 耐久があるのは作った装備だけ(依頼者の決定 2026-11-16: 落とし物の装備は耐久なし)。 */
    public static boolean hasDurability(ItemStack stack) {
        return isGear(stack) && crafted(stack);
    }

    /** バニラの耐久ゲージ: 本作の耐久が減っている作った装備だけ出す(依頼者の指示 2026-11-13)。 */
    public static boolean barVisible(ItemStack stack) {
        return hasDurability(stack) && data(stack).durability() < GearData.MAX_DURABILITY;
    }

    /** バニラの耐久ゲージの長さ(0〜13。バニラと同じ式)。 */
    public static int barWidth(ItemStack stack) {
        return Math.round(13.0F * Math.max(0, data(stack).durability()) / GearData.MAX_DURABILITY);
    }

    /** バニラの耐久ゲージの色(バニラと同じ: 緑 → 赤)。 */
    public static int barColor(ItemStack stack) {
        float f = Math.max(0.0F, (float) data(stack).durability() / GearData.MAX_DURABILITY);
        return net.minecraft.util.Mth.hsvToRgb(f / 3.0F, 1.0F, 1.0F);
    }

    /** 耐久を amount だけ減らす(0 で止まる。作った装備だけ)。減ったら true。 */
    public static boolean wear(ItemStack stack, int amount) {
        if (!isGear(stack) || amount <= 0) return false;
        GearData g = data(stack);
        if (!crafted(stack)) {
            // 落とし物の装備は耐久なし。前の版で減った物は、使った時に満タンへ戻す
            if (g.durability() < GearData.MAX_DURABILITY) stack.set(ModDataComponents.GEAR, g.withDurability(GearData.MAX_DURABILITY));
            return false;
        }
        if (g.durability() <= 0) return false;
        // 作った装備: 材料で耐久を削った分だけ減りが速い(端数は確率)
        Float rate = stack.get(ModDataComponents.WEAR_RATE.get());
        if (rate != null && rate > 1F) {
            double n = amount * rate;
            amount = (int) Math.floor(n) + (java.util.concurrent.ThreadLocalRandom.current().nextDouble() < n - Math.floor(n) ? 1 : 0);
        }
        stack.set(ModDataComponents.GEAR, g.withDurability(g.durability() - amount));
        return true;
    }

    /** 耐久を最大へ戻す。 */
    public static void repair(ItemStack stack) {
        if (isGear(stack) && data(stack).durability() < GearData.MAX_DURABILITY) stack.set(ModDataComponents.GEAR, data(stack).withDurability(GearData.MAX_DURABILITY));
    }

    // ---- 合計(着けている装備の全部)

    /** 着けている装備の合計。 */
    public static final class Totals {
        /** 武器の攻撃力のうち、アイテム自体の補正(Lv1 の値)を除いた残り。 */
        public double attackAdd;
        public double spell, hp, mana, critDamage;
        public final double[] stats = new double[Stat.values().length];
        /** 補正値の合計(種類ごと。ステータス・体力・マナ・クリティカル倍率も入る)。 */
        public final double[] ids = new double[AffixType.values().length];

        public double stat(Stat s) {
            return stats[s.ordinal()];
        }

        public double id(AffixType t) {
            return ids[t.ordinal()];
        }
    }

    /**
     * 装備の合計を出す。装備のレベルが playerLevel より高い物は効かない(武器はアイテム自体の攻撃力も打ち消す)。
     *
     * @param mainHand 利き手の物(武器でなければ数えない)
     * @param worn     防具と装飾品(武器が混ざっていても数えない)
     */
    public static Totals totals(BaselineData d, int playerLevel, ItemStack mainHand, Iterable<ItemStack> worn) {
        return totals(d, playerLevel, playerLevel, mainHand, worn);
    }

    /**
     * 同行補正つきの合計。syncLevel = 補正後のプレイヤーのレベル(party/LevelSync。補正が無ければ playerLevel と同じ)。
     * 着けられるかは本人のレベルで決め、効く装備の数値は syncedLevel で読み替えたレベルで出す。
     */
    public static Totals totals(BaselineData d, int playerLevel, int syncLevel, ItemStack mainHand, Iterable<ItemStack> worn) {
        return totals(d, playerLevel, syncLevel, mainHand, worn, null);
    }

    /** 要求ステータス(製作品)を満たすか。points = ステータスの名前(str・dex・int・def・agi)→ 振った点。null は確かめない。 */
    public static boolean meets(ItemStack s, @javax.annotation.Nullable java.util.Map<String, Integer> points) {
        java.util.Map<String, Integer> req = s.get(com.mmmo.core.registry.ModDataComponents.GEAR_REQ.get());
        if (req == null || points == null) return true;
        for (java.util.Map.Entry<String, Integer> e : req.entrySet()) if (points.getOrDefault(e.getKey(), 0) < e.getValue()) return false;
        return true;
    }

    /** points = 振ったステータス(要求ステータスを満たさない装備は効かない。Wynncraft と同じ。2026-11-16)。 */
    public static Totals totals(BaselineData d, int playerLevel, int syncLevel, ItemStack mainHand, Iterable<ItemStack> worn, @javax.annotation.Nullable java.util.Map<String, Integer> points) {
        Totals t = new Totals();
        if (mainHand.getItem() instanceof WeaponItem w) {
            if (data(mainHand).level() <= playerLevel && !unidentified(mainHand) && meets(mainHand, points)) {
                ItemStack view = synced(mainHand, playerLevel, syncLevel);
                t.attackAdd += attack(d, view) - w.baseAttack();
                t.spell += spell(d, view) + (w.spell() ? Baseline.SPELL_SHARE - 1.0 : 0.0);   // 杖を持つ時の呪文の強さの土台(2026-11-25)
                addAffixes(d, t, view);
            } else {
                t.attackAdd -= w.baseAttack();
            }
        }
        for (ItemStack s : worn) {
            if (TrainingGear.is(s)) {   // 修練の装身具: 経験値だけ(2026-12-01)
                t.ids[AffixType.XP_BONUS.ordinal()] += TrainingGear.XP;
                continue;
            }
            GearSlot slot = slotOf(s);
            if (slot == null || slot == GearSlot.WEAPON || data(s).level() > playerLevel || unidentified(s) || !meets(s, points)) continue;
            ItemStack view = synced(s, playerLevel, syncLevel);
            t.hp += hp(d, view);
            t.mana += mana(d, view);
            addAffixes(d, t, view);
        }
        return t;
    }

    /**
     * 同行補正で読み替える装備のレベル(純関数)。引き上げ(補正後 > 本人)= 補正後のレベルの装備として扱う。
     * 引き下げ(補正後 < 本人)= 補正後のレベルまで。レア度・個体差・追加効果の行はそのまま。
     */
    public static int syncedLevel(int gearLevel, int playerLevel, int syncLevel) {
        if (syncLevel > playerLevel) return Math.max(gearLevel, syncLevel);
        return Math.min(gearLevel, syncLevel);
    }

    /** 読み替えたレベルの写し(変わらなければ元の物)。元のアイテムには書かない。 */
    private static ItemStack synced(ItemStack stack, int playerLevel, int syncLevel) {
        GearData g = data(stack);
        int level = syncedLevel(g.level(), playerLevel, syncLevel);
        if (level == g.level()) return stack;
        ItemStack view = stack.copy();
        view.set(ModDataComponents.GEAR, g.withLevel(level));
        return view;
    }

    private static void addAffixes(BaselineData d, Totals t, ItemStack stack) {
        GearData g = data(stack);
        for (GearData.Affix a : g.affixes()) {
            double v = affixValue(d, g, a);
            t.ids[a.type().ordinal()] += v;
            switch (a.type()) {
                case MAX_HP -> t.hp += v;
                case MAX_MANA -> t.mana += v;
                case CRIT_DAMAGE -> t.critDamage += v;
                default -> {
                    if (a.type().stat() != null) t.stats[a.type().stat().ordinal()] += v;
                }
            }
        }
    }
}
