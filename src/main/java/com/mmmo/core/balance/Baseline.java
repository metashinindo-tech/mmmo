package com.mmmo.core.balance;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Map;

/**
 * 数値の基準表。敵の体力・攻撃・経験値は、ここの式から出す(勘で決めない。KNOWHOW §11)。
 * 考え方: 「想定のプレイヤー」の体力と秒間ダメージをレベルの式で決め、敵は「倒すのにかかる秒」と「1撃で削る割合」から逆算する。
 * 値は1人あたり。人数の補正(3人基準)はパーティの実装時にここへ足す。
 * 値の正は data/mmmo/rpg/balance/baseline.json。壊れていたら BaselineData.DEFAULT。
 */
public final class Baseline {

    public static final ResourceLocation ID = Mmmo.id("baseline");

    public static final RpgJsonLoader<BaselineData> LOADER = new RpgJsonLoader<>("balance", BaselineData.CODEC, Map.of(ID, BaselineData.DEFAULT));

    private Baseline() {}

    /** 今の基準表。 */
    public static BaselineData data() {
        return LOADER.getOr(ID, BaselineData.DEFAULT);
    }

    // ---- 式(d を渡す形は純関数。テストと tools から同じ式を確かめられる)

    public static int clampLevel(BaselineData d, int level) {
        return Mth.clamp(level, 1, d.levelCap());
    }

    /** 想定のプレイヤーの最大体力。 */
    public static double playerHp(BaselineData d, int level) {
        return d.playerHpBase() + d.playerHpPerLevel() * (clampLevel(d, level) - 1);
    }

    /** 想定のプレイヤーの秒間ダメージ。 */
    public static double playerDps(BaselineData d, int level) {
        return d.playerDpsBase() + d.playerDpsPerLevel() * (clampLevel(d, level) - 1);
    }

    /** リーフェ(序章)のレベルの上限。これより上の敵は体力 OUTSIDE_HP 倍、ここから上のレベルの必要経験値は OUTSIDE_EXP 倍(依頼者の指示 2026-11-24「リーフェ以外はモンスター 1.5、経験値 2 倍」)。 */
    public static final int RIEFE_MAX = 10;
    public static final double OUTSIDE_HP = 1.5, OUTSIDE_EXP = 2.0;
    /** 段差をなだらかにする 1 レベルあたりの増え方(依頼者の決定 2026-11-25「段階的に増やす」: 体力 Lv11 1.1 → Lv15 1.5、経験値 Lv10 1.2 → Lv14 2.0。最終の値は同じ)。 */
    public static final double OUTSIDE_HP_STEP = 0.1, OUTSIDE_EXP_STEP = 0.2;

    /** 敵の体力の倍率(Lv10 まで 1、そこから 1 レベルごとに OUTSIDE_HP_STEP 増えて OUTSIDE_HP で止まる)。 */
    public static double outsideHp(int level) {
        return Math.min(OUTSIDE_HP, 1.0 + OUTSIDE_HP_STEP * Math.max(0, level - RIEFE_MAX));
    }

    /** 必要経験値の倍率(Lv9 まで 1、Lv10 から 1 レベルごとに OUTSIDE_EXP_STEP 増えて OUTSIDE_EXP で止まる)。 */
    public static double outsideExp(int level) {
        return Math.min(OUTSIDE_EXP, 1.0 + OUTSIDE_EXP_STEP * Math.max(0, level - RIEFE_MAX + 1));
    }

    /** 敵の最大体力 = 同じレベルのプレイヤーが ttk 秒で削る量(リーフェより上のレベルは OUTSIDE_HP 倍。ボスは実際の火力の倍 real_dps を掛ける)。 */
    public static double mobHp(BaselineData d, MobRole role, int level) {
        return d.role(role).ttk() * d.role(role).realDps() * playerDps(d, level) * outsideHp(level);
    }

    /**
     * 人数による敵の最大体力の倍率(1 人 = 1)。表の「その人数の比率 ÷ 1 人の比率」。表より多い人数は最後の値。
     * 敵の火力は人数で変えない。
     */
    /** ボス以外は人数の体力の増え方をこの割合に(依頼者の決定 2026-11-26「通常モンスターだけもっと低く」→ 今の半分。雑魚と精鋭)。 */
    public static final double PARTY_HP_NORMAL = 0.5;

    /** 役ごとの人数の体力の倍率。ボスは表のまま、ほかは増える分を PARTY_HP_NORMAL 倍。 */
    public static double partyHp(BaselineData d, MobRole role, int players) {
        double k = partyHp(d, players);
        return role == MobRole.BOSS ? k : 1 + (k - 1) * PARTY_HP_NORMAL;
    }

    public static double partyHp(BaselineData d, int players) {
        java.util.List<Double> t = d.party().hpScale();
        int i = Math.max(1, Math.min(players, t.size())) - 1;
        return t.get(i) / t.get(0);
    }

    /** 敵の1撃のダメージ = 同じレベルのプレイヤーの体力の hit 割。 */
    public static double mobAttack(BaselineData d, MobRole role, int level) {
        return d.role(role).hit() * playerHp(d, level);
    }

    /** 敵1体の経験値(格下の減衰を掛ける前)。 */
    public static double mobExp(BaselineData d, MobRole role, int level) {
        return (d.mobExpBase() + d.mobExpPerLevel() * clampLevel(d, level)) * d.role(role).exp();
    }

    /** Lv HEAVY_FROM から、必要経験値が 1 レベルごとに HEAVY_GROWTH 倍ずつ積み重なる(依頼者の指示 2026-12-18「30 レベルからかなり重くして」→「毎レベル +8%」)。 */
    public static final int HEAVY_FROM = 30;
    public static final double HEAVY_GROWTH = 1.08;

    /** 後半の重さの倍率(Lv29 まで 1、Lv30 で HEAVY_GROWTH、Lv59 で HEAVY_GROWTH^30)。 */
    public static double heavyExp(int level) {
        return Math.pow(HEAVY_GROWTH, Math.max(0, level - HEAVY_FROM + 1));
    }

    /** level から次のレベルまでに必要な経験値。上限に達していたら 0。 */
    public static long expToNext(BaselineData d, int level) {
        if (level >= d.levelCap()) return 0;
        return Math.round(expBase(d, level) * heavyExp(clampLevel(d, level)));
    }

    /**
     * 後半の重さを掛ける前の必要経験値(クエスト・発見・襲撃・灰都の主の経験値の物差し。これらまで重さに合わせて増えると上がりにくくならないため。2026-12-18)。
     */
    public static double expBase(BaselineData d, int level) {
        if (level >= d.levelCap()) return 0;
        int lv = clampLevel(d, level);
        return Math.round(mobExp(d, MobRole.MINION, lv) * (d.killsPerLevelBase() + d.killsPerLevelPerLevel() * lv) * outsideExp(lv));
    }

    /**
     * デザリアの i 番目の閾値の目安(0 = 孵化、1〜 = 次の形態)。レベル expFrom[i] から expFrom[i+1] までに要る経験値の合計(個体差は掛けない)。
     * 目安の表より先は 0(経験では進まない)。
     */
    public static long desariaThreshold(BaselineData d, int index) {
        java.util.List<Integer> from = d.desaria().expFrom();
        if (index < 0 || index + 1 >= from.size()) return 0;
        long sum = 0;
        for (int lv = from.get(index); lv < from.get(index + 1); lv++) sum += expToNext(d, lv);
        return Math.max(1, sum);
    }

    /** このレベルからは、自分より上の敵で報酬が減らない。 */
    public static final int UP_FREE_FROM = 50;

    /**
     * レベル差の報酬の倍率(1 = 満額)。自分より grace レベルを超えて低い敵も高い敵も、1レベルごとに decay ずつ減り、floor で止まる
     * (格上も: 依頼者の指示 2026-11-22「レベル差デバフを上にも」。前は格下だけ)。
     * 自分が UP_FREE_FROM 以上なら、減るのは格下だけ(依頼者の決定 2026-12-09「50 からは格下狩りのみ」: Lv50 からは上の敵でも満額)。
     */
    public static double rewardFactor(BaselineData d, int playerLevel, int mobLevel) {
        int gap = playerLevel >= UP_FREE_FROM ? playerLevel - mobLevel : Math.abs(playerLevel - mobLevel);
        int over = gap - d.underlevelGrace();
        if (over <= 0) return 1.0;
        return Math.max(d.underlevelFloor(), 1.0 - d.underlevelDecay() * over);
    }

    /** 死亡で失う経験値。レベルは下がらないので、呼ぶ側で今の経験値を下限 0 にする。 */
    public static long deathExpLoss(BaselineData d, int level) {
        return (long) Math.floor(expToNext(d, level) * d.deathExpLoss());
    }

    // ---- 育成(振り分けと装備)。想定のプレイヤー = ノーマル・個体差なしの同じレベルの装備一式 + 標準の振り方

    /** プレイヤーの素手の攻撃力(バニラの基本値)。武器の攻撃力はこれに足される。 */
    public static final double HAND_ATTACK = 1.0;

    /** level までにもらった振り分けの点。 */
    public static int statPoints(BaselineData d, int level) {
        return d.growth().stats().pointsPerLevel() * (clampLevel(d, level) - 1);
    }

    /** 1つのステータスへ積んだ点(振り分け + 装備)の効き(満額の点に換算)。fullUntil までは満額、halfUntil までは半分、その先は 1/4。 */
    public static double statEffect(BaselineData d, double points) {
        return statEffect(d, points, 0.25);
    }

    /** 防御だけ halfUntil の先を 1/8 にする(依頼者の指示 2026-12-08「防御のステータス逓減を大きくして」)。 */
    public static final double DEF_TAIL = 0.125;

    /** statEffect の halfUntil の先の効き(tail)を変えた物。 */
    public static double statEffect(BaselineData d, double points, double tail) {
        BaselineData.Stats g = d.growth().stats();
        double p = Math.max(0.0, points);
        double halfEnd = Math.max(g.fullUntil(), g.halfUntil());
        double full = Math.min(p, g.fullUntil());
        double half = Mth.clamp(p - g.fullUntil(), 0.0, halfEnd - g.fullUntil());
        double quarter = Math.max(0.0, p - halfEnd);
        return full + half * 0.5 + quarter * tail;
    }

    /** 標準の振り方で、主のステータス(筋力か知力)へ入っている点。 */
    public static int standardMainPoints(BaselineData d, int level) {
        return (int) Math.floor(statPoints(d, level) * d.growth().stats().mainShare());
    }

    /**
     * 装備の伸び(Lv1 = 1)。想定の火力の伸びから、標準の振り方の分を除いた残り。
     *
     * @param perPoint 主のステータス 1点の伸び(物理は strAttack、呪文は intSpell)
     */
    public static double gearScale(BaselineData d, int level, double perPoint) {
        return playerDps(d, level) / playerDps(d, 1) / (1.0 + perPoint * statEffect(d, standardMainPoints(d, level)));
    }

    /** 個体差を幅の中へ丸める。 */
    public static double clampRoll(BaselineData d, double roll) {
        return Mth.clamp(roll, -d.growth().rollRange(), d.growth().rollRange());
    }

    /** レア度による主の数値の上がり幅(基準表の rarity_main。決まった値。2026-11-15)。 */
    public static double rarityBonusMax(BaselineData d, GearRarity rarity) {
        return d.growth().rarityMain().getOrDefault(rarity, 0.0);
    }

    /** 上がり幅をそのレア度の幅の中へ丸める。 */
    public static double clampBonus(BaselineData d, GearRarity rarity, double bonus) {
        return Mth.clamp(bonus, 0.0, rarityBonusMax(d, rarity));
    }

    /** 主の数値に掛ける倍率 = (1 + レア度の上がり幅) × (1 + 個体差)。 */
    private static double quality(BaselineData d, GearRarity rarity, double bonus, double roll) {
        return (1.0 + clampBonus(d, rarity, bonus)) * (1.0 + clampRoll(d, roll));
    }

    /**
     * 武器の攻撃力(アイテムが足す量)。
     *
     * @param baseAttack その武器の Lv1・ノーマルの攻撃力(剣 6、杖 4.5)
     * @param bonus      レア度の上がり幅(0 〜 rarityBonusMax)
     * @param roll       個体差(-rollRange 〜 +rollRange)
     */
    public static double weaponAttack(BaselineData d, double baseAttack, int level, GearRarity rarity, double bonus, double roll) {
        double normal = (baseAttack + HAND_ATTACK) * gearScale(d, level, d.growth().stats().strAttack()) - HAND_ATTACK;
        return normal * quality(d, rarity, bonus, roll);
    }

    /**
     * 杖を持つ時の呪文の強さの土台(依頼者の指示 2026-11-25「杖の呪文のダメージ強すぎる・装備の数値が高すぎる」: 他のクラスのスキルと揃える)。
     * Iron's Spells の呪文の傷は Lv1 から大きく、レベルの伸びを全部掛けると他のクラスのスキルの 3〜4 倍の速さで傷を出していた。
     * 杖を持つと呪文の強さは SPELL_SHARE 倍から始まり、杖はその上に伸びの分(SPELL_SHARE 倍)を足す。伸び方(Lv1 からの倍率)は前と同じ。
     */
    public static final double SPELL_SHARE = 1.0;   // 1.0 → 0.25 → 0.5 → 1.0(依頼者の決定 2026-11-25: 実測で 0.5 の火炎弾は他の職の約半分。強さは元に戻し、杖の表記を「魔力 +N」の実数にした)

    /** 杖が足す呪文の強さ(基本値に対する割合。Lv1・ノーマル・個体差なしで 0。土台 SPELL_SHARE に足す)。 */
    public static double weaponSpellPower(BaselineData d, int level, GearRarity rarity, double bonus, double roll) {
        return (gearScale(d, level, d.growth().stats().intSpell()) * quality(d, rarity, bonus, roll) - 1.0) * SPELL_SHARE;
    }

    /** 装備一式(ノーマル・個体差なし)が足す最大体力の合計。 */
    public static double gearHpTotal(BaselineData d, int level) {
        return Math.max(0.0, playerHp(d, level) - d.growth().bodyHp());
    }

    /** 防具・装飾品 1つが足す最大体力。 */
    public static double gearHp(BaselineData d, GearSlot slot, int level, GearRarity rarity, double bonus, double roll) {
        return gearHpTotal(d, level) * d.growth().share(slot) * quality(d, rarity, bonus, roll);
    }

    /** 装備一式(ノーマル・個体差なし)が足す最大マナの合計。 */
    public static double gearManaTotal(BaselineData d, int level) {
        return d.growth().gearManaPerLevel() * (clampLevel(d, level) - 1);
    }

    /** 装飾品 1つが足す最大マナ。 */
    public static double gearMana(BaselineData d, GearSlot slot, int level, GearRarity rarity, double bonus, double roll) {
        return gearManaTotal(d, level) * d.growth().manaShareOf(slot) * quality(d, rarity, bonus, roll);
    }

    /** 追加効果の行の個体差の幅(作った装備は触媒で基準表の幅を超える: 0.5 倍〜2 倍。P4 の生産)。落とし物は基準表の幅の中なので変わらない。 */
    /** 行の倍率の守り(壊れた値だけを止める)。下は製作の材料の小さい行(材料のレベルの値。2026-11-16)まで通す。 */
    public static final double AFFIX_ROLL_MIN = -0.95, AFFIX_ROLL_MAX = 1.0;

    /** 補正値の個体差の幅(Wynncraft と同じ: プラスの行は基準値の 30〜130%、マイナスの行は 70〜130%)。roll = 倍率 − 1。 */
    public static final double ID_POS_MIN = -0.7, ID_POS_MAX = 0.3, ID_NEG_MIN = -0.3, ID_NEG_MAX = 0.3;

    /** 追加効果の行の個体差を丸める。 */
    public static double clampAffixRoll(double roll) {
        return Double.isFinite(roll) ? Mth.clamp(roll, AFFIX_ROLL_MIN, AFFIX_ROLL_MAX) : 0.0;
    }

    /** 追加効果の行: ステータスの点。 */
    public static double affixStat(BaselineData d, int level, double roll) {
        BaselineData.Affix a = d.growth().affix();
        return (a.statBase() + a.statPerLevel() * clampLevel(d, level)) * (1.0 + clampAffixRoll(roll));
    }

    /** 追加効果の行: 最大体力。 */
    public static double affixHp(BaselineData d, int level, double roll) {
        return playerHp(d, level) * d.growth().affix().hp() * (1.0 + clampAffixRoll(roll));
    }

    /** 追加効果の行: 最大マナ。 */
    public static double affixMana(BaselineData d, int level, double roll) {
        return (100.0 + gearManaTotal(d, level)) * d.growth().affix().mana() * (1.0 + clampAffixRoll(roll));
    }

    /** 追加効果の行: クリティカル倍率。 */
    public static double affixCritDamage(BaselineData d, double roll) {
        return d.growth().affix().critDamage() * (1.0 + clampAffixRoll(roll));
    }

    // ---- 経済(通貨ヴェル)。値段と報酬は「1レベル分の稼ぎ」の倍率

    /** 敵 1体のヴェル(格下の減衰を掛ける前)。 */
    public static double mobVel(BaselineData d, MobRole role, int level) {
        return (d.economy().velBase() + d.economy().velPerLevel() * clampLevel(d, level)) * d.role(role).exp();
    }

    /** 1レベル分の稼ぎ = そのレベルの雑魚のヴェル × 次のレベルまでに倒す雑魚の数。 */
    public static double levelIncome(BaselineData d, int level) {
        int lv = clampLevel(d, level);
        return mobVel(d, MobRole.MINION, lv) * (d.killsPerLevelBase() + d.killsPerLevelPerLevel() * lv);
    }

    /** Lv1 から level までの稼ぎの合計(狩りだけ。家の値段の元)。 */
    public static double incomeUpTo(BaselineData d, int level) {
        double sum = 0;
        for (int lv = 1; lv <= clampLevel(d, level); lv++) sum += levelIncome(d, lv);
        return sum;
    }

    /** ノーマルの装備の店の値段(1 以上)。 */
    public static long gearPrice(BaselineData d, GearSlot slot, int level) {
        return Math.max(1L, Math.round(levelIncome(d, level) * d.economy().setPrice() * d.economy().share(slot)));
    }

    /** 装備の売値。 */
    public static long gearSellPrice(BaselineData d, GearSlot slot, int level, GearRarity rarity) {
        return (long) Math.floor(gearPrice(d, slot, level) * d.economy().sellRatio() * d.economy().rarity(rarity));
    }

    /** 修理費(lost = 減っている耐久)。減っていれば 1 以上。 */
    public static long repairCost(BaselineData d, GearSlot slot, int level, int lost) {
        if (lost <= 0) return 0L;
        return Math.max(1L, (long) Math.ceil(gearPrice(d, slot, level) * d.economy().repairPerPoint() * lost));
    }

    // ---- 装備強化(P2c)

    /** 強化値の上限。 */
    public static int enhanceMax(BaselineData d) {
        return d.enhance().rates().size();
    }

    /** 強化値 enhance → enhance+1 の成功率(fails = 失敗の積み重ね)。上限の時は 0。 */
    public static double enhanceRate(BaselineData d, int enhance, int fails) {
        if (enhance < 0 || enhance >= enhanceMax(d)) return 0;
        return Math.min(1.0, d.enhance().rates().get(enhance) + d.enhance().failBonus() * Math.max(0, fails));
    }

    /** 強化値 enhance → enhance+1 に使う強化石の数。 */
    public static int enhanceStones(BaselineData d, int enhance) {
        java.util.List<Integer> t = d.enhance().stones();
        return t.get(Mth.clamp(enhance, 0, t.size() - 1));
    }

    /** 強化値 enhance → enhance+1 の費用(1 以上)。 */
    public static long enhanceCost(BaselineData d, GearSlot slot, int gearLevel, int enhance) {
        return Math.max(1L, Math.round(gearPrice(d, slot, gearLevel) * d.enhance().cost() * (enhance + 1)));
    }

    /** カードの枠が開いているか。 */
    public static boolean cardSlotOpen(BaselineData d, int enhance) {
        return enhance >= d.enhance().slotAt();
    }

    /** 強化石の店の値段(level = 値段の目安のレベル)。 */
    /** 家具と建材の値段の 1 段 = Lv10 の 1 レベル分の稼ぎのこの割合(依頼者の決定 2026-11-16 の家具屋。私の判断の初期値)。 */
    public static final double DECOR_SHARE = 0.01;
    public static final int DECOR_LEVEL = 10;

    /** 家具・建材の値段(grade = 値段の段 1〜5)。 */
    public static long decorPrice(BaselineData d, int grade) {
        return Math.max(1L, Math.round(levelIncome(d, DECOR_LEVEL) * DECOR_SHARE * grade));
    }

    public static long stonePrice(BaselineData d, int level) {
        return Math.max(1L, Math.round(levelIncome(d, level) * d.enhance().stonePrice()));
    }

    // ---- カード(P2c)

    /** 数字の強さ(2 = rankMin、A(14)= 1。間は線形)。 */
    public static double cardRank(BaselineData d, int rank) {
        double min = d.cards().rankMin();
        return min + (1 - min) * (Mth.clamp(rank, 2, 14) - 2) / 12.0;
    }

    /** カードパックの店の値段(level = 値段の目安のレベル)。 */
    public static long packPrice(BaselineData d, int level) {
        return Math.max(1L, Math.round(levelIncome(d, level) * d.cards().packPrice()));
    }

    /** カードを外す手数料(gearLevel = 装備のレベル)。 */
    public static long cardRemoveFee(BaselineData d, int gearLevel) {
        return Math.max(1L, Math.round(levelIncome(d, gearLevel) * d.cards().removeFee()));
    }

    /** スキルブックの店の値段(level = 本の目安のレベル)。 */
    public static long bookPrice(BaselineData d, int level) {
        return Math.max(1L, Math.round(levelIncome(d, level) * d.economy().skillBook()));
    }

    /** 店の薬の値段(level = 薬のレベル)。 */
    public static long potionPrice(BaselineData d, int level) {
        return Math.max(1L, Math.round(levelIncome(d, level) * d.economy().potion()));
    }

    /** 転移の巻物の値段(level = 行き先の町のレベル)。 */
    public static long scrollPrice(BaselineData d, int level) {
        return Math.max(1L, Math.round(levelIncome(d, level) * d.economy().scroll()));
    }

    /** 馬の笛の値段(level = 値段の目安のレベル)。 */
    public static long mountPrice(BaselineData d, int level) {
        return Math.max(1L, Math.round(levelIncome(d, level) * d.economy().mount()));
    }

    /** 露天商の素材の値段(level = 素材の目安のレベル)。 */
    public static long materialPrice(BaselineData d, int level) {
        return Math.max(1L, Math.round(levelIncome(d, level) * d.economy().material()));
    }

    /** 振り直しの費用(respecs = これまでに振り直した回数。初回は無料)。 */
    public static long respecCost(BaselineData d, int level, int respecs) {
        return respecs <= 0 ? 0L : Math.round(levelIncome(d, level) * d.economy().respec());
    }

    /** 依頼の報酬のヴェル(経験値と同じ割合)。 */
    public static long questVel(BaselineData d, int level, double ratio) {
        return Math.round(levelIncome(d, level) * ratio);
    }

    // ---- 今の基準表で引く近道

    public static double playerHp(int level) {
        return playerHp(data(), level);
    }

    public static double playerDps(int level) {
        return playerDps(data(), level);
    }

    public static double mobHp(MobRole role, int level) {
        return mobHp(data(), role, level);
    }

    public static double mobAttack(MobRole role, int level) {
        return mobAttack(data(), role, level);
    }

    public static double mobExp(MobRole role, int level) {
        return mobExp(data(), role, level);
    }

    public static long expToNext(int level) {
        return expToNext(data(), level);
    }

    public static double expBase(int level) {
        return expBase(data(), level);
    }

    public static double rewardFactor(int playerLevel, int mobLevel) {
        return rewardFactor(data(), playerLevel, mobLevel);
    }

    public static long deathExpLoss(int level) {
        return deathExpLoss(data(), level);
    }
}
