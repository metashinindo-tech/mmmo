package com.mmmo.loot;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * ミシック(依頼者の指示 2026-11-15: 超尖った性能と固有の能力)。武器だけ。出どころはボス(倒すと MYTHIC_BOSS の割合で、ふつうの落とし物とは別に)と
 * 神秘の宝箱(MYTHIC_CHEST)。ふつうの落とし物の抽選と生産には出ない。
 * 性能: 主の数値の上がり幅 = 基準表のミシックの値(rarity_main)、追加効果 7 行(レア度の行の数)のうち NEGATIVES 行が大きなマイナス、
 * プラスの個体差は基準の POS_MIN〜POS_MAX 倍、マイナスは NEG_MIN〜NEG_MAX 倍(ふつうの装備は 0.3〜1.3 倍)。
 * 固有の能力: その武器の職のスキルを強める(効果時間・効果範囲・威力・待ち時間)。スキルの調整の後に効かせる(依頼者の指示: 今はフラグだけ。ENABLED = false)。
 */
public final class Mythic {

    /** ボスが別に落とす割合、神秘の宝箱の中身がミシックになる割合(私の判断の初期値)。 */
    public static final double MYTHIC_BOSS = 0.0025, MYTHIC_CHEST = 0.01;
    /** 主の数値の上がり幅の倍率、マイナスの行の数、追加効果の個体差(基準への倍率 = 1 + roll)。 */
    public static final double POS_MIN = 1.0, POS_MAX = 2.0, NEG_MIN = 1.0, NEG_MAX = 1.5;
    public static final int NEGATIVES = 2;
    /** 固有の能力を効かせるか(スキルの調整の後に true)。 */
    public static final boolean ENABLED = false;

    /** 固有の能力の種類と強さ(私の判断の初期値)。 */
    public enum Boost implements StringRepresentable {
        DURATION("duration", 0.5F), RADIUS("radius", 0.5F), POWER("power", 0.4F), COOLDOWN("cooldown", 0.3F);

        public static final Codec<Boost> CODEC = StringRepresentable.fromEnum(Boost::values);
        public final String id;
        public final float amount;

        Boost(String id, float amount) {
            this.id = id;
            this.amount = amount;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    /** 固有の能力(職・種類・強さ)。データ部品 mmmo:mythic_power。 */
    public record Power(String job, Boost boost, float amount) {
        public static final Codec<Power> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("job").forGetter(Power::job),
                Boost.CODEC.fieldOf("boost").forGetter(Power::boost),
                Codec.FLOAT.fieldOf("amount").forGetter(Power::amount)
        ).apply(i, Power::new));
    }

    private Mythic() {}

    /** 武器の職(職の定義の weapon が同じ物)。無ければ ""。 */
    public static String jobOf(Item weapon) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(weapon);
        for (Map.Entry<ResourceLocation, ClassDef> e : ClassDefs.LOADER.all().entrySet()) if (e.getValue().weapon().equals(id)) return e.getKey().getPath();
        return "";
    }

    /** 職 classId の武器のミシック(職が無ければ騎士の剣)。未鑑定。 */
    public static ItemStack create(BaselineData d, String classId, int level, RandomSource rnd) {
        String job = ClassDefs.exists(classId) ? classId : ClassDefs.KNIGHT;
        Item weapon = BuiltInRegistries.ITEM.get(ClassDefs.of(job).weapon());
        if (weapon == Items.AIR) weapon = BuiltInRegistries.ITEM.get(ClassDefs.of(ClassDefs.KNIGHT).weapon());
        ItemStack s = new ItemStack(weapon);
        s.set(ModDataComponents.GEAR, roll(d, level, rnd));
        String owner = jobOf(weapon);
        Boost[] all = Boost.values();
        Boost b = all[rnd.nextInt(all.length)];
        s.set(ModDataComponents.MYTHIC_POWER.get(), new Power(owner.isEmpty() ? job : owner, b, b.amount));
        // 属性(2026-11-16): ミシックは乱数の属性をミシックの割合で持つ
        com.mmmo.combat.element.Element[] els = com.mmmo.combat.element.Element.values();
        com.mmmo.combat.element.Elements.set(s, els[rnd.nextInt(els.length)], com.mmmo.combat.element.Elements.RARITY_SHARE[GearRarity.MYTHIC.ordinal()]);
        return Gear.markUnidentified(s);
    }

    /** ミシックの個体(武器として)。 */
    public static GearData roll(BaselineData d, int level, RandomSource rnd) {
        BaselineData.Growth g = d.growth();
        double bonus = Baseline.rarityBonusMax(d, GearRarity.MYTHIC);
        List<Float> rolls = new ArrayList<>();
        for (int k = 0; k < GearData.Main.values().length; k++) rolls.add((float) (g.rollRange() * (0.5 + 0.5 * rnd.nextDouble())));   // 個体差は上の半分
        BaselineData.Affix a = g.affix();
        List<AffixType> pool = new ArrayList<>();
        for (AffixType t : AffixType.values()) if (a.id(t.id()).weight(0) > 0 && GearGen.allowed(t, 0)) pool.add(t);
        int lines = Math.min(Math.min(a.lineCount(GearRarity.MYTHIC) + NEGATIVES, pool.size()), GearData.MAX_AFFIXES);   // マイナスは良い行とは別(2026-11-16)
        List<GearData.Affix> affixes = new ArrayList<>();
        int negatives = 0;
        for (int k = 0; k < lines && !pool.isEmpty(); k++) {
            boolean wantNeg = negatives < NEGATIVES;
            List<AffixType> from = new ArrayList<>();
            for (AffixType t : pool) if (!wantNeg || a.id(t.id()).negative()) from.add(t);
            if (from.isEmpty()) {
                from = pool;
                wantNeg = false;
            }
            double total = 0;
            for (AffixType t : from) total += a.id(t.id()).weight(0);
            double pick = rnd.nextDouble() * total;
            AffixType t = from.get(from.size() - 1);
            for (AffixType c : from) {
                pick -= a.id(c.id()).weight(0);
                if (pick < 0) {
                    t = c;
                    break;
                }
            }
            pool.remove(t);
            if (wantNeg) negatives++;
            double roll = wantNeg ? NEG_MIN + rnd.nextDouble() * (NEG_MAX - NEG_MIN) : POS_MIN + rnd.nextDouble() * (POS_MAX - POS_MIN);
            affixes.add(new GearData.Affix(t, (float) roll, wantNeg));
        }
        // マイナスの行は後ろへ(ツールチップでプラスが先に並ぶ)
        affixes.sort((x, y) -> Boolean.compare(x.negative(), y.negative()));
        return GearData.of(Baseline.clampLevel(d, level), GearRarity.MYTHIC, (float) bonus, rolls, affixes, GearData.MAX_DURABILITY);
    }

    /** 再鑑定(値だけ引き直す)。ミシックの幅のまま。 */
    public static List<GearData.Affix> rerollValues(List<GearData.Affix> affixes, RandomSource rnd) {
        List<GearData.Affix> out = new ArrayList<>();
        for (GearData.Affix x : affixes) {
            double roll = x.negative() ? NEG_MIN + rnd.nextDouble() * (NEG_MAX - NEG_MIN) : POS_MIN + rnd.nextDouble() * (POS_MAX - POS_MIN);
            out.add(new GearData.Affix(x.type(), (float) roll, x.negative()));
        }
        return List.copyOf(out);
    }

    /** ボスを倒した時の別の落とし物(無ければ空)。 */
    public static ItemStack bossDrop(BaselineData d, String classId, int level, RandomSource rnd) {
        return rnd.nextDouble() < MYTHIC_BOSS ? create(d, classId, level, rnd) : ItemStack.EMPTY;
    }

    /** 固有の能力の倍率(効かせる前は 1)。スキルの効果時間・効果範囲・威力に掛ける。待ち時間は 1 − 強さ。 */
    public static float scale(ItemStack weapon, String job, Boost boost) {
        if (!ENABLED) return 1F;
        Power p = weapon.get(ModDataComponents.MYTHIC_POWER.get());
        if (p == null || p.boost() != boost || !p.job().equals(job)) return 1F;
        return boost == Boost.COOLDOWN ? 1F - p.amount() : 1F + p.amount();
    }
}
