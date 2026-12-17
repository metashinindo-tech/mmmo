package com.mmmo.combat.weapon;

import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModItems;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 攻撃速度の段階(Wynncraft の 7 段階。依頼者の決定 2026-11-13)。
 * 武器の種類で基本の段階が決まり、装備の補正値「攻撃速度 ±N 段」(能力値 mmmo:attack_speed_tier)で上下する。
 * 基本の段階の武器は今の速さ(1 倍)。1 段ごとに通常攻撃の動きの再生の速さが PLAY の表だけ変わる(0.7〜1.4 倍)。スキルの動きには効かない。
 * 武器の攻撃力は今の速さの秒間の火力で揃えてあるので、基本の段階どうしの火力は同じ。補正値で速くした分だけ火力が上がる。
 */
public enum AttackSpeed {
    SUPER_SLOW, VERY_SLOW, SLOW, NORMAL, FAST, VERY_FAST, SUPER_FAST;

    /** 基本の段階からの差(−3〜+3)ごとの再生の速さの倍率(依頼者の決定: 0.7〜1.4 倍)。 */
    public static final float[] PLAY = {0.70F, 0.80F, 0.90F, 1.00F, 1.12F, 1.25F, 1.40F};
    /**
     * 段階の目安の秒間の攻撃の回数(Wynncraft の値)。武器の基本の段階は、今の通常の段の一巡の速さに一番近い物
     * (GameTest attackSpeedTiers が確かめる)。
     */
    public static final double[] RATE = {0.51, 0.83, 1.5, 2.05, 2.5, 3.1, 4.3};

    /** 武器の種類の基本の段階(本作の武器以外は普通)。 */
    public static AttackSpeed kindBase(ItemStack weapon) {
        if (WeaponItem.is(weapon, WeaponItem.Kind.DAGGER)) return VERY_FAST;
        if (WeaponItem.is(weapon, WeaponItem.Kind.STAFF) || WeaponItem.is(weapon, WeaponItem.Kind.SPEAR)) return SLOW;
        return NORMAL;
    }

    /** 作った武器の速さの段(−1 遅い・0 普通・+1 速い。Wynncraft の製作品の武器。2026-11-16)。 */
    public static int craftStep(ItemStack weapon) {
        Integer v = weapon.get(com.mmmo.core.registry.ModDataComponents.CRAFT_SPEED.get());
        return v == null ? 0 : Mth.clamp(v, -1, 1);
    }

    /** 武器の基本の段階(種類の段階を、作った時の速さでずらした物)。 */
    public static AttackSpeed base(ItemStack weapon) {
        return values()[Mth.clamp(kindBase(weapon).ordinal() + craftStep(weapon), 0, values().length - 1)];
    }

    /**
     * 作った武器の通常攻撃の 1 撃の倍率(速くした分だけ 1 撃を軽く、遅くした分だけ重くして、秒間の火力を揃える。
     * Wynncraft の製作品の武器も 速い = ×2.05/2.5・遅い = ×2.05/1.5 で揃える。本作は再生の速さの表 PLAY で割る)。スキルには掛けない。
     */
    public static float craftHitScale(ItemStack weapon) {
        int step = craftStep(weapon);
        return step == 0 ? 1F : 1F / play(weapon, 0.0);
    }

    /** 秒間の攻撃の回数に一番近い段階。 */
    public static AttackSpeed nearest(double rate) {
        AttackSpeed best = NORMAL;
        for (AttackSpeed s : values()) if (Math.abs(RATE[s.ordinal()] - rate) < Math.abs(RATE[best.ordinal()] - rate)) best = s;
        return best;
    }

    /** 補正値の段の合計(能力値。端数は丸める)。 */
    public static int bonus(LivingEntity e) {
        AttributeInstance a = e.getAttribute(ModAttributes.ATTACK_SPEED_TIER);
        return a == null ? 0 : (int) Math.round(a.getValue());
    }

    /** 今の段階(基本 + 補正。両端で止まる)。 */
    public static AttackSpeed of(ItemStack weapon, int bonus) {
        return values()[Mth.clamp(base(weapon).ordinal() + bonus, 0, values().length - 1)];
    }

    /** 通常攻撃の再生の速さの倍率(純関数)。 */
    public static float play(ItemStack weapon, int bonus) {
        return play(weapon, (double) bonus);
    }

    /** 端数の段(補正値の個体差。2026-11-15)は、表の隣どうしの間を取る。両端で止まる。 */
    public static float play(ItemStack weapon, double bonus) {
        int b = kindBase(weapon).ordinal();
        bonus += craftStep(weapon);   // 作った時の速さは、種類の段階からのずれとして数える
        double at = Mth.clamp(b + bonus, 0, values().length - 1) - b + 3;
        int lo = (int) Math.floor(at), hi = Math.min(PLAY.length - 1, lo + 1);
        double f = at - lo;
        return (float) (PLAY[lo] + (PLAY[hi] - PLAY[lo]) * f);
    }

    /** 補正値の段の合計(端数のまま)。 */
    public static double bonusExact(LivingEntity e) {
        AttributeInstance a = e.getAttribute(ModAttributes.ATTACK_SPEED_TIER);
        return a == null ? 0 : a.getValue();
    }

    /** 通常攻撃の再生の速さの倍率。プレイヤーだけ。 */
    public static float play(LivingEntity e) {
        return e instanceof Player p ? play(p.getMainHandItem(), bonusExact(p)) : 1F;
    }

    /** 表示のキー。 */
    public String nameKey() {
        return "attack_speed.mmmo." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
