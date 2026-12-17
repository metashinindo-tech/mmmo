package com.mmmo.core.balance;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 数値の基準表の中身(data/mmmo/rpg/balance/baseline.json)。式は Baseline にある。
 * 既定値 DEFAULT は JSON と同じ値にする(GameTest の baselineJsonMatchesDefaults が見張る)。調整したら両方を直す。
 * 値は私(AI)の判断で決めた初期値。実装後に調整する前提。
 */
public record BaselineData(
        int levelCap,
        double playerHpBase, double playerHpPerLevel,
        double playerDpsBase, double playerDpsPerLevel,
        Map<MobRole, Role> roles,
        double mobExpBase, double mobExpPerLevel,
        double killsPerLevelBase, double killsPerLevelPerLevel,
        int underlevelGrace, double underlevelDecay, double underlevelFloor,
        double deathExpLoss,
        Growth growth,
        Economy economy,
        Party party,
        Enhance enhance,
        Cards cards,
        Desaria desaria) {

    /**
     * 役割ごとの目安。ttk: 想定のプレイヤー1人が倒すのにかかる秒、hit: 1撃で削るプレイヤーの体力の割合、exp: 経験値の倍率。
     * realDps: 想定の火力の表(通常攻撃だけ・ノーマル装備)に対する、実際の火力の倍(体力はこの倍の火力で ttk 秒。既定 1)。
     */
    public record Role(double ttk, double hit, double exp, double realDps) {
        public Role(double ttk, double hit, double exp) {
            this(ttk, hit, exp, 1.0);
        }

        public static final Codec<Role> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0.1, 3600).fieldOf("ttk").forGetter(Role::ttk),
                Codec.doubleRange(0, 1).fieldOf("hit").forGetter(Role::hit),
                Codec.doubleRange(0, 10000).fieldOf("exp").forGetter(Role::exp),
                Codec.doubleRange(0.1, 10).optionalFieldOf("real_dps", 1.0).forGetter(Role::realDps)
        ).apply(i, Role::new));
    }

    /**
     * ステータスの振り分けの目安(INSTRUCTION「ステータス」の初期値)。
     *
     * @param pointsPerLevel 1レベルでもらえる振り分けの点
     * @param fullUntil      1つのステータスで満額効く点の上限(次の点から半分)
     * @param halfUntil      半分効く点の上限(次の点から 1/4)
     * @param mainShare      標準の振り方: 主のステータス(筋力か知力)へ入れる割合(私の判断)
     * @param strAttack      筋力 1点(満額)の物理の攻撃力の伸び
     * @param intSpell       知力 1点の呪文の強さの伸び
     * @param intMana        知力 1点の最大マナの伸び
     * @param dexCrit        技量 1点のクリティカル率
     * @param defReduce      防御 1点の受ける傷の軽減
     * @param agiEvade       敏捷 1点の回避率
     * @param evadeCut       かわした時に減る傷の割合
     */
    public record Stats(int pointsPerLevel, int fullUntil, int halfUntil, double mainShare, double strAttack, double intSpell, double intMana,
                        double dexCrit, double defReduce, double agiEvade, double evadeCut) {

        public static final Stats DEFAULT = new Stats(2, 30, 60, 0.5, 0.005, 0.005, 0.01, 0.0028, 0.005, 0.0035, 0.9);   // 技量・防御・敏捷は 2026-11-15 に上げた(依頼者の決定 案1)。防御・敏捷は 2026-11-17 に 2 倍(依頼者の指示)。会心と回避は 2026-11-22 に 7 割(依頼者の決定)

        public static final Codec<Stats> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 100).fieldOf("points_per_level").forGetter(Stats::pointsPerLevel),
                Codec.intRange(0, 100000).fieldOf("full_until").forGetter(Stats::fullUntil),
                Codec.intRange(0, 100000).fieldOf("half_until").forGetter(Stats::halfUntil),
                Codec.doubleRange(0, 1).fieldOf("main_share").forGetter(Stats::mainShare),
                Codec.doubleRange(0, 1).fieldOf("str_attack").forGetter(Stats::strAttack),
                Codec.doubleRange(0, 1).fieldOf("int_spell").forGetter(Stats::intSpell),
                Codec.doubleRange(0, 1).fieldOf("int_mana").forGetter(Stats::intMana),
                Codec.doubleRange(0, 1).fieldOf("dex_crit").forGetter(Stats::dexCrit),
                Codec.doubleRange(0, 1).fieldOf("def_reduce").forGetter(Stats::defReduce),
                Codec.doubleRange(0, 1).fieldOf("agi_evade").forGetter(Stats::agiEvade),
                Codec.doubleRange(0, 1).fieldOf("evade_cut").forGetter(Stats::evadeCut)
        ).apply(i, Stats::new));
    }

    /**
     * 装備の追加効果の行の目安(私の判断の初期値。行の数値にも個体差が掛かる)。
     *
     * @param lines        レア度ごとの行の数
     * @param statBase     ステータスの行: 点 = statBase + statPerLevel × 装備のレベル
     * @param statPerLevel 同上
     * @param hp           最大体力の行: 想定の体力に対する割合
     * @param mana         最大マナの行: 想定の装備のマナ込みの基本 100 に対する割合
     * @param critDamage   クリティカル倍率の行: 足す量
     * @param ids          補正値(Wynncraft 式。依頼者の決定 2026-11-13)の種類ごとの基準値・出やすさ・マイナスになれるか。名前は loot/AffixType の id。
     *                     JSON に無い種類は DEFAULT_IDS へ戻す。ステータス 5 種・最大体力・最大マナ・クリティカル倍率の基準値は上の項目が持つ(ここの base は使わない)
     * @param extraLine    行の数を 1 つ増やす確率(ノーマルは増やさない)
     * @param lines        (良い行の数。2026-11-16 Wynncraft に揃えた: アンコモン 3・レア 4・エピック 6・レジェンド 6・ミシック 7)
     * @param negativeChance マイナス(短所)の行を足す確率(レア以上で上限の数だけ試す。良い行とは別。平均 1 個。2026-11-16)
     * @param negativeMax  1 つの装備のマイナスの行の上限
     */
    public record Affix(Map<GearRarity, Integer> lines, double statBase, double statPerLevel, double hp, double mana, double critDamage,
                        Map<String, IdSpec> ids, double extraLine, double negativeChance, int negativeMax, Map<GearRarity, Double> rarityMult) {

        /**
         * 補正値 1 種類の決まり(私の判断の初期値)。
         *
         * @param base      基準値(何に掛けるかは AffixType.Scale)
         * @param weapon    武器に出る重み
         * @param armor     防具に出る重み
         * @param accessory 装飾品に出る重み
         * @param negative  マイナス(短所)になれるか
         */
        public record IdSpec(double base, double weapon, double armor, double accessory, boolean negative) {
            public static final Codec<IdSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.doubleRange(0, 1000).optionalFieldOf("base", 0.0).forGetter(IdSpec::base),
                    Codec.doubleRange(0, 1000).optionalFieldOf("weapon", 0.0).forGetter(IdSpec::weapon),
                    Codec.doubleRange(0, 1000).optionalFieldOf("armor", 0.0).forGetter(IdSpec::armor),
                    Codec.doubleRange(0, 1000).optionalFieldOf("accessory", 0.0).forGetter(IdSpec::accessory),
                    Codec.BOOL.optionalFieldOf("negative", false).forGetter(IdSpec::negative)
            ).apply(i, IdSpec::new));

            /** 部位の分類(0 = 武器、1 = 防具、2 = 装飾品)の重み。 */
            public double weight(int group) {
                return group == 0 ? weapon : group == 1 ? armor : accessory;
            }
        }

        /** 補正値の既定(Wynncraft の武器の補正値の付き方を参考にした重み。私の判断の初期値)。 */
        public static final Map<String, IdSpec> DEFAULT_IDS = defaultIds();

        /** 良い行の値に掛けるレア度ごとの倍率(依頼者の決定 2026-11-22「強め」: Wynncraft のレジェンドの 8 割ほど)。ノーマル(製作の品)は 1。 */
        public static final Map<GearRarity, Double> DEFAULT_RARITY_MULT = rarityMult(1.0, 1.0, 1.4, 1.8, 2.5, 3.5);

        public static final Affix DEFAULT = new Affix(lines(0, 3, 4, 4, 5, 7), 1.0, 0.1, 0.03, 0.03, 0.05, DEFAULT_IDS, 0.5, 0.5, 2, DEFAULT_RARITY_MULT);   // 行の数・マイナスは Wynncraft の装備の平均に揃えた(2026-11-16)

        private static Map<String, IdSpec> defaultIds() {
            Map<String, IdSpec> m = new java.util.LinkedHashMap<>();
            for (String st : List.of("str", "int", "dex", "def", "agi")) m.put(st, new IdSpec(0, 15, 18, 15, true));
            m.put("max_hp", new IdSpec(0, 23, 35, 15, true));
            m.put("max_mana", new IdSpec(0, 10, 8, 20, true));
            m.put("crit_damage", new IdSpec(0, 8, 4, 8, false));
            m.put("melee_pct", new IdSpec(0.08, 13, 8, 8, true));
            m.put("melee_raw", new IdSpec(0.08, 12, 4, 5, false));
            m.put("spell_pct", new IdSpec(0.08, 14, 8, 10, true));
            m.put("spell_raw", new IdSpec(0.20, 7, 4, 5, false));
            // スキルのマナは 1 種(依頼者の決定 2026-11-15: 枠を区別しない)。2〜4 は古い装備の読み込みのためだけに残し、新しくは付かない
            m.put("spell_cost_1", new IdSpec(0.08, 6, 8, 12, true));
            for (int k = 2; k <= 4; k++) m.put("spell_cost_" + k, new IdSpec(0.08, 0, 0, 0, true));
            m.put("hp_regen", new IdSpec(0.01, 18, 25, 15, true));
            m.put("life_steal", new IdSpec(0.003, 17, 6, 8, false));   // 量を半分(依頼者 2026-12-09)
            m.put("mana_regen", new IdSpec(0.02, 18, 10, 25, true));
            m.put("mana_steal", new IdSpec(0.005, 19, 4, 8, false));   // 量を半分(依頼者 2026-12-09)
            // 属性(2026-11-16。私の判断の初期値): 傷は武器と装飾品、守りは防具に出やすい。守りはマイナスになれる
            for (String e : List.of("earth", "thunder", "water", "fire", "air")) {
                m.put(e + "_damage", new IdSpec(0.10, 6, 2, 5, true));
                m.put(e + "_defense", new IdSpec(0.15, 1, 7, 3, true));
            }
            m.put("elemental_damage", new IdSpec(0.06, 3, 1, 3, true));
            m.put("elemental_defense", new IdSpec(0.10, 0, 4, 3, true));
            m.put("walk_speed", new IdSpec(0.06, 38, 25, 15, true));
            m.put("poison", new IdSpec(0.25, 6, 3, 5, false));
            m.put("exploding", new IdSpec(0.08, 7, 3, 5, false));
            m.put("thorns", new IdSpec(0.08, 2, 12, 5, false));
            m.put("reflection", new IdSpec(0.08, 0, 0, 0, false));   // 反撃へまとめた(2026-11-15)。古い装備の読み込みのためだけに残す
            m.put("loot_bonus", new IdSpec(0.10, 10, 6, 15, false));
            m.put("stealing", new IdSpec(0.04, 0, 0, 0, false));   // 盗みは消した(依頼者 2026-12-09。重み 0 = 付かない。前の装備の行は読めるが効かない)
            m.put("xp_bonus", new IdSpec(0.08, 17, 6, 15, false));
            m.put("attack_speed", new IdSpec(1, 5, 2, 3, true));   // 重みを 8/3/5 から下げた(2026-11-15)
            return java.util.Collections.unmodifiableMap(m);
        }

        /** 補正値の決まり(JSON に無ければ既定)。 */
        public IdSpec id(String name) {
            IdSpec v = ids.get(name);
            return v != null ? v : DEFAULT_IDS.getOrDefault(name, new IdSpec(0, 0, 0, 0, false));
        }

        public static final Codec<Affix> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(GearRarity.CODEC, Codec.intRange(0, 16)).fieldOf("lines").forGetter(Affix::lines),
                Codec.doubleRange(0, 1000).fieldOf("stat_base").forGetter(Affix::statBase),
                Codec.doubleRange(0, 1000).fieldOf("stat_per_level").forGetter(Affix::statPerLevel),
                Codec.doubleRange(0, 1).fieldOf("hp").forGetter(Affix::hp),
                Codec.doubleRange(0, 1).fieldOf("mana").forGetter(Affix::mana),
                Codec.doubleRange(0, 10).fieldOf("crit_damage").forGetter(Affix::critDamage),
                Codec.unboundedMap(Codec.STRING, IdSpec.CODEC).optionalFieldOf("ids", DEFAULT_IDS).forGetter(Affix::ids),
                Codec.doubleRange(0, 1).optionalFieldOf("extra_line", 0.5).forGetter(Affix::extraLine),
                Codec.doubleRange(0, 1).optionalFieldOf("negative_chance", 0.5).forGetter(Affix::negativeChance),
                Codec.intRange(0, 16).optionalFieldOf("negative_max", 2).forGetter(Affix::negativeMax),
                Codec.unboundedMap(GearRarity.CODEC, Codec.doubleRange(0, 100)).optionalFieldOf("rarity_mult", DEFAULT_RARITY_MULT).forGetter(Affix::rarityMult)
        ).apply(i, Affix::new));

        private static Map<GearRarity, Double> rarityMult(double normal, double uncommon, double rare, double epic, double legend, double mythic) {
            Map<GearRarity, Double> m = new EnumMap<>(GearRarity.class);
            m.put(GearRarity.NORMAL, normal);
            m.put(GearRarity.UNCOMMON, uncommon);
            m.put(GearRarity.RARE, rare);
            m.put(GearRarity.EPIC, epic);
            m.put(GearRarity.LEGEND, legend);
            m.put(GearRarity.MYTHIC, mythic);
            return Map.copyOf(m);
        }

        /** 良い行の値に掛けるレア度の倍率。JSON に無いレア度は既定値へ戻す。 */
        public double rarityMultOf(GearRarity rarity) {
            Double v = rarityMult.get(rarity);
            return v != null ? v : DEFAULT_RARITY_MULT.get(rarity);
        }

        private static Map<GearRarity, Integer> lines(int normal, int uncommon, int rare, int epic, int legend, int mythic) {
            Map<GearRarity, Integer> m = new EnumMap<>(GearRarity.class);
            m.put(GearRarity.NORMAL, normal);
            m.put(GearRarity.UNCOMMON, uncommon);
            m.put(GearRarity.RARE, rare);
            m.put(GearRarity.EPIC, epic);
            m.put(GearRarity.LEGEND, legend);
            m.put(GearRarity.MYTHIC, mythic);
            return Map.copyOf(m);
        }

        /** レア度の行の数。JSON に無いレア度は既定値へ戻す(落とさない)。 */
        public int lineCount(GearRarity rarity) {
            Integer v = lines.get(rarity);
            return v != null ? v : DEFAULT.lines.get(rarity);
        }
    }

    /**
     * 装備の落とし物の目安(私の判断の初期値)。
     *
     * @param chance       敵 1体が装備を 1つ落とす確率(役割ごと。格下狩りの倍率を掛ける)
     * @param rarityWeight レア度の重み
     */
    public record Drops(Map<MobRole, Double> chance, Map<GearRarity, Double> rarityWeight) {

        public static final Drops DEFAULT = new Drops(
                Map.of(MobRole.MINION, 0.08, MobRole.ELITE, 0.32, MobRole.BOSS, 1.0),   // 依頼者の指示 2026-11-17「少し落し物の確率あげて」: 0.06・0.25 → 0.08・0.32
                Map.of(GearRarity.NORMAL, 57.0, GearRarity.UNCOMMON, 28.0, GearRarity.RARE, 9.0, GearRarity.EPIC, 4.8, GearRarity.LEGEND, 1.2));

        public static final Codec<Drops> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(MobRole.CODEC, Codec.doubleRange(0, 1)).fieldOf("chance").forGetter(Drops::chance),
                Codec.unboundedMap(GearRarity.CODEC, Codec.doubleRange(0, 1e6)).fieldOf("rarity_weight").forGetter(Drops::rarityWeight)
        ).apply(i, Drops::new));

        public double chanceOf(MobRole role) {
            return chance.getOrDefault(role, 0.0);
        }

        public double weight(GearRarity rarity) {
            return rarityWeight.getOrDefault(rarity, 0.0);
        }
    }

    /**
     * 経済(通貨ヴェル)の目安。P2a の初期値(依頼者の決定 2026-11-12: おかしければ後で直す)。
     * 基準の量は「1レベル分の稼ぎ」= そのレベルの雑魚のヴェル × 次のレベルまでに倒す雑魚の数(Baseline.levelIncome)。値段と報酬はその倍率で決める。
     *
     * @param velBase       雑魚 1体のヴェル = velBase + velPerLevel × レベル(精鋭とボスは経験値と同じ倍率)
     * @param velPerLevel   同上
     * @param setPrice      ノーマルの装備一式(9 個)の店の値段 = 1レベル分の稼ぎ × setPrice
     * @param priceShare    一式の値段のうち、その枠 1つの割合(全部の枠 × 数の合計 = 1)
     * @param sellRatio     売値 = 店の値段 × sellRatio × レア度の倍率
     * @param sellRarity    売値のレア度の倍率
     * @param repairPerPoint 修理費: 耐久 1点 = 店の値段 × repairPerPoint
     * @param respec        振り直しの費用(2 回目から)= 1レベル分の稼ぎ × respec
     * @param durabilityLoss 蘇生されずに町へ帰還した時に減る耐久
     * @param brokenFactor  耐久 0 の装備の性能の倍率
     * @param skillBook     スキルブックの店の値段 = 本の目安のレベルの 1レベル分の稼ぎ × skillBook(P2b の初期値)
     */
    public record Economy(double velBase, double velPerLevel, double setPrice, Map<GearSlot, Double> priceShare, double sellRatio,
                          Map<GearRarity, Double> sellRarity, double repairPerPoint, double respec, int durabilityLoss, double brokenFactor,
                          double skillBook, double identify, double potion, double scroll, double material, double mount) {

        /** 鑑定の費用 = 売値(レア度はレアとみなす)× identify(依頼者の指示 2026-11-17: 2)、薬の値段 = 1 レベル分の稼ぎ × potion、巻物の値段 = 行き先のレベルの稼ぎ × scroll(私の判断の初期値。依頼者の指示 2026-11-13: Wynncraft の店)。 */
        public static final double IDENTIFY = 2.0, POTION = 0.03, SCROLL = 0.5;
        /** 露天商の素材の値段 = 素材のレベルの 1 レベル分の稼ぎ × material(私の判断の初期値。2026-11-14)。 */
        public static final double MATERIAL = 0.05;
        /** 馬の笛の値段 = 値段の目安のレベルの 1 レベル分の稼ぎ × mount(私の判断の初期値。2026-11-15)。 */
        public static final double MOUNT = 1.0;

        public static final Economy DEFAULT = new Economy(4, 1, 1.5,
                Map.of(GearSlot.WEAPON, 0.30, GearSlot.HEAD, 0.10, GearSlot.CHEST, 0.10, GearSlot.LEGS, 0.10, GearSlot.FEET, 0.10,
                        GearSlot.RING, 0.075, GearSlot.NECKLACE, 0.075, GearSlot.BRACELET, 0.075),
                0.15, Map.of(GearRarity.NORMAL, 1.0, GearRarity.UNCOMMON, 1.5, GearRarity.RARE, 2.5, GearRarity.EPIC, 5.0, GearRarity.LEGEND, 10.0, GearRarity.MYTHIC, 30.0),
                0.005, 0.5, 10, 0.5, 0.5, IDENTIFY, POTION, SCROLL, MATERIAL, MOUNT);


        public static final Codec<Economy> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1e9).fieldOf("vel_base").forGetter(Economy::velBase),
                Codec.doubleRange(0, 1e9).fieldOf("vel_per_level").forGetter(Economy::velPerLevel),
                Codec.doubleRange(0, 1e6).fieldOf("set_price").forGetter(Economy::setPrice),
                Codec.unboundedMap(GearSlot.CODEC, Codec.doubleRange(0, 1)).fieldOf("price_share").forGetter(Economy::priceShare),
                Codec.doubleRange(0, 1).fieldOf("sell_ratio").forGetter(Economy::sellRatio),
                Codec.unboundedMap(GearRarity.CODEC, Codec.doubleRange(0, 1e6)).fieldOf("sell_rarity").forGetter(Economy::sellRarity),
                Codec.doubleRange(0, 1).fieldOf("repair_per_point").forGetter(Economy::repairPerPoint),
                Codec.doubleRange(0, 1e6).fieldOf("respec").forGetter(Economy::respec),
                Codec.intRange(0, 100).fieldOf("durability_loss").forGetter(Economy::durabilityLoss),
                Codec.doubleRange(0, 1).fieldOf("broken_factor").forGetter(Economy::brokenFactor),
                Codec.doubleRange(0, 1e6).optionalFieldOf("skill_book", 0.5).forGetter(Economy::skillBook),
                Codec.doubleRange(0, 1e6).optionalFieldOf("identify", IDENTIFY).forGetter(Economy::identify),
                Codec.doubleRange(0, 1e6).optionalFieldOf("potion", POTION).forGetter(Economy::potion),
                Codec.doubleRange(0, 1e6).optionalFieldOf("scroll", SCROLL).forGetter(Economy::scroll),
                Codec.doubleRange(0, 1e6).optionalFieldOf("material", MATERIAL).forGetter(Economy::material),
                Codec.doubleRange(0, 1e6).optionalFieldOf("mount", MOUNT).forGetter(Economy::mount)
        ).apply(i, Economy::new));

        public double share(GearSlot slot) {
            return priceShare.getOrDefault(slot, 0.0);
        }

        public double rarity(GearRarity rarity) {
            return sellRarity.getOrDefault(rarity, 1.0);
        }
    }

    /**
     * 人数の補正(P2b。依頼者の決定 2026-11-12)。
     *
     * @param hpScale    敵の最大体力の比率(1人〜6人。指示書の仮の初期値 0.5 / 0.75 / 1.0 / 1.3 / 1.6 / 1.9)。
     *                   掛ける倍率は「その人数の比率 ÷ 1人の比率」(Baseline.partyHp): ソロの体力は今のまま、3 人で 2 倍、6 人で 3.8 倍
     * @param shareRange 経験値・ヴェル・落とし物を分け合う距離(ブロック。同じ次元)。人数を数える距離も同じ
     */
    public record Party(List<Double> hpScale, double shareRange, List<Double> rewardShare) {

        /** 分け合う人数(1人〜6人)ごとの、1 人が受け取る経験値と装備の落とし物の確率の倍率(依頼者の決定 2026-11-15: 仲間と組んだ時の稼ぎを少し下げる)。 */
        public static final List<Double> REWARD_SHARE = List.of(1.0, 0.9, 0.8, 0.75, 0.72, 0.7);

        public static final Party DEFAULT = new Party(List.of(0.5, 0.75, 1.0, 1.3, 1.6, 1.9), 48, REWARD_SHARE);

        public static final Codec<Party> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0.01, 1000).listOf(1, 64).fieldOf("hp_scale").forGetter(Party::hpScale),
                Codec.doubleRange(1, 1024).fieldOf("share_range").forGetter(Party::shareRange),
                Codec.doubleRange(0, 10).listOf(1, 64).optionalFieldOf("reward_share", REWARD_SHARE).forGetter(Party::rewardShare)
        ).apply(i, Party::new));

        /** n 人で分け合う時の倍率(表より多い人数は最後の値)。 */
        public double share(int n) {
            int i = Math.max(1, Math.min(n, rewardShare.size())) - 1;
            return rewardShare.get(i);
        }
    }

    /**
     * 装備強化(P2c。成功率・枠・失敗の扱いは指示書の初期値、石の数・費用・落とす確率・石の値段は私の判断の初期値)。強化値の上限 = rates の数。
     *
     * @param rates      強化値 n → n+1 の成功率(rates[n])
     * @param failBonus  失敗 1回ごとに次の成功率へ足す量(成功で戻る)
     * @param slotAt     カードの枠が開く強化値
     * @param stones     強化値 n → n+1 に使う強化石の数(stones[n]。足りない所は最後の値)
     * @param cost       ヴェル = 装備の店の値段 × cost × 目標の強化値
     * @param stoneDrop  敵 1体が強化石を 1つ落とす確率(役割ごと。格下狩りの倍率を掛ける)
     * @param stonePrice 強化石の店の値段 = 目安のレベルの 1レベル分の稼ぎ × stonePrice
     */
    public record Enhance(List<Double> rates, double failBonus, int slotAt, List<Integer> stones, double cost, Map<MobRole, Double> stoneDrop, double stonePrice) {

        public static final Enhance DEFAULT = new Enhance(
                List.of(1.0, 0.92, 0.84, 0.77, 0.69, 0.61, 0.53, 0.46, 0.38, 0.30), 0.05, 5,
                List.of(1, 1, 1, 1, 1, 2, 2, 2, 3, 3), 0.15,
                Map.of(MobRole.MINION, 0.0, MobRole.ELITE, 0.0, MobRole.BOSS, 0.0), 0.05);   // 敵は強化石を落とさない(依頼者の指示 2026-11-17。店・宝・ダンジョンの報酬で得る)

        public static final Codec<Enhance> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1).listOf(1, 64).fieldOf("rates").forGetter(Enhance::rates),
                Codec.doubleRange(0, 1).fieldOf("fail_bonus").forGetter(Enhance::failBonus),
                Codec.intRange(0, 64).fieldOf("slot_at").forGetter(Enhance::slotAt),
                Codec.intRange(0, 64).listOf(1, 64).fieldOf("stones").forGetter(Enhance::stones),
                Codec.doubleRange(0, 1e6).fieldOf("cost").forGetter(Enhance::cost),
                Codec.unboundedMap(MobRole.CODEC, Codec.doubleRange(0, 1)).fieldOf("stone_drop").forGetter(Enhance::stoneDrop),
                Codec.doubleRange(0, 1e6).fieldOf("stone_price").forGetter(Enhance::stonePrice)
        ).apply(i, Enhance::new));

        public double stoneDropOf(MobRole role) {
            return stoneDrop.getOrDefault(role, 0.0);
        }
    }

    /**
     * デザリア(作り直し 2026-11-13: 種 → 孵化 → 形態 1〜7。依頼者の資料「<エンブリオ>設定まとめとMinecraft再現案」を本作の言葉で)。部品は data/mmmo/rpg/desaria/。
     * 数値は私(AI)の判断の初期値。
     *
     * @param budget       形態ごとのリソースの総量(形態 1〜7。補正のランク・武器の性能・固有スキルで使う。欠点のある部品は安い)
     * @param expFrom      形態の閾値の目安のレベル(i 番目の閾値 = レベル expFrom[i] から expFrom[i+1] までに要る経験値の合計。0 = 孵化、1〜5 = 形態 2〜6)
     * @param jitter       閾値の個体差(1 ± jitter。プレイヤーの ID と形態で決まる)
     * @param rankCost     補正のランク G・F・E・D・C・B・A・S に要るリソース(そのランクまでの合計)
     * @param rankMult     そのランクの補正(振り分けた点の効き × (1 + 補正))
     * @param powerStep    武器の性能 1 点の、武器の攻撃力(杖は呪文の強さも)の上乗せ
     * @param regenSeconds 壊れた(持ち主が倒れた)後に再生するまでの秒
     * @param lowHp        瀕死とみなす体力の割合(以下)。初めてここまで減ると孵化する
     * @param fullHp       万全とみなす体力の割合(以上)
     * @param nameMax      名前の長さの上限
     */
    public record Desaria(List<Integer> budget, List<Integer> expFrom, double jitter, List<Integer> rankCost, List<Double> rankMult,
                          double powerStep, int regenSeconds, double lowHp, double fullHp, int nameMax) {

        public static final Desaria DEFAULT = new Desaria(List.of(10, 14, 18, 28, 33, 38, 52), List.of(1, 3, 10, 20, 30, 45, 60), 0.25,
                List.of(1, 2, 3, 5, 7, 9, 12, 16), List.of(0.1, 0.3, 0.5, 0.75, 1.0, 1.5, 2.0, 3.0), 0.05, 30, 0.3, 0.9, 12);

        public static final Codec<Desaria> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 10000).listOf(1, 16).fieldOf("budget").forGetter(Desaria::budget),
                Codec.intRange(1, 1000).listOf(2, 16).fieldOf("exp_from").forGetter(Desaria::expFrom),
                Codec.doubleRange(0, 0.9).fieldOf("jitter").forGetter(Desaria::jitter),
                Codec.intRange(0, 1000).listOf(1, 16).fieldOf("rank_cost").forGetter(Desaria::rankCost),
                Codec.doubleRange(-1, 100).listOf(1, 16).fieldOf("rank_mult").forGetter(Desaria::rankMult),
                Codec.doubleRange(0, 10).fieldOf("power_step").forGetter(Desaria::powerStep),
                Codec.intRange(0, 86400).fieldOf("regen_seconds").forGetter(Desaria::regenSeconds),
                Codec.doubleRange(0, 1).fieldOf("low_hp").forGetter(Desaria::lowHp),
                Codec.doubleRange(0, 1).fieldOf("full_hp").forGetter(Desaria::fullHp),
                Codec.intRange(1, 64).fieldOf("name_max").forGetter(Desaria::nameMax)
        ).apply(i, Desaria::new));

        /** 形態の数(最後の形態 = 個体別の隠し条件で進む)。 */
        public int maxTier() {
            return budget.size();
        }

        /** 形態 tier(1〜)のリソースの総量。 */
        public int budgetAt(int tier) {
            return tier <= 0 ? 0 : budget.get(Math.min(budget.size(), tier) - 1);
        }

        /** ランクの数(G〜S)。 */
        public int ranks() {
            return Math.min(rankCost.size(), rankMult.size());
        }
    }

    /**
     * 役の固有効果(指示書の初期値。straightStep・straightTicks・fullHouseChance は私の判断)。
     *
     * @param pair            ワンペア: カードの数値の上乗せ
     * @param twoPair         ツーペア: カードの数値の上乗せ
     * @param gaugeThree      スリーカード: 必殺ゲージの増える量の上乗せ
     * @param straightStep    ストレート: 同じ敵に 1 回当てるごとの威力の上乗せ
     * @param straightMax     ストレート: 上乗せの上限
     * @param straightTicks   ストレート: この間(tick)当てないと数え直し
     * @param flush           フラッシュ: スートごとの効果の量(スペード = 与える傷、クラブ = 受ける傷の軽減、ハート = 回復量、ダイヤ = クールタイムの短縮)
     * @param fullHouseChance フルハウス: スキルを使った時にクールタイムが付かない確率
     * @param fourUltimate    フォーカード: 必殺技の威力の上乗せ
     * @param sfFlushScale    ストレートフラッシュ以上: フラッシュの効果の倍率
     * @param sfGauge         ストレートフラッシュ以上: 必殺技の必要ゲージの軽減
     * @param royalTicks      ロイヤルストレートフラッシュ: 必殺技の後、傷を受けない時間(tick)
     */
    public record Hands(double pair, double twoPair, double gaugeThree, double straightStep, double straightMax, int straightTicks,
                        Map<CardSuit, Double> flush, double fullHouseChance, double fourUltimate, double sfFlushScale, double sfGauge, int royalTicks) {

        public static final Hands DEFAULT = new Hands(0.05, 0.10, 0.20, 0.03, 0.15, 100,
                Map.of(CardSuit.SPADE, 0.08, CardSuit.CLUB, 0.08, CardSuit.HEART, 0.15, CardSuit.DIAMOND, 0.08),
                0.10, 0.40, 2.0, 0.20, 60);

        public static final Codec<Hands> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 10).fieldOf("pair").forGetter(Hands::pair),
                Codec.doubleRange(0, 10).fieldOf("two_pair").forGetter(Hands::twoPair),
                Codec.doubleRange(0, 10).fieldOf("gauge_three").forGetter(Hands::gaugeThree),
                Codec.doubleRange(0, 10).fieldOf("straight_step").forGetter(Hands::straightStep),
                Codec.doubleRange(0, 10).fieldOf("straight_max").forGetter(Hands::straightMax),
                Codec.intRange(1, 72000).fieldOf("straight_ticks").forGetter(Hands::straightTicks),
                Codec.unboundedMap(CardSuit.CODEC, Codec.doubleRange(0, 1)).fieldOf("flush").forGetter(Hands::flush),
                Codec.doubleRange(0, 1).fieldOf("full_house_chance").forGetter(Hands::fullHouseChance),
                Codec.doubleRange(0, 10).fieldOf("four_ultimate").forGetter(Hands::fourUltimate),
                Codec.doubleRange(0, 10).fieldOf("sf_flush_scale").forGetter(Hands::sfFlushScale),
                Codec.doubleRange(0, 0.9).fieldOf("sf_gauge").forGetter(Hands::sfGauge),
                Codec.intRange(0, 72000).fieldOf("royal_ticks").forGetter(Hands::royalTicks)
        ).apply(i, Hands::new));

        public double flushOf(CardSuit suit) {
            return flush.getOrDefault(suit, 0.0);
        }
    }

    /**
     * カード(P2c。値は私の判断の初期値。役は hands)。
     *
     * @param lines       カード 1 枚の効果の行の数
     * @param rankMin     数字 2 の強さ(A = 1。間は線形)
     * @param jokerMin    ジョーカーの強さの下限(A = 1)
     * @param jokerMax    ジョーカーの強さの上限
     * @param jokerChance パックの 1 枚がジョーカーになる確率
     * @param suitBias    効果の行が、そのスートの系統から出る確率
     * @param values      効果の行の値(A の時の割合)
     * @param rankWeights 数字の出やすさ(2〜A の順)
     * @param packSize    パック 1 つの枚数
     * @param packPrice   パックの店の値段 = 目安のレベルの 1レベル分の稼ぎ × packPrice
     * @param removeFee   カードを外す手数料 = 装備のレベルの 1レベル分の稼ぎ × removeFee
     * @param hands       役の固有効果
     */
    public record Cards(int lines, double rankMin, double jokerMin, double jokerMax, double jokerChance, double suitBias,
                        Map<CardStat, Double> values, List<Double> rankWeights, int packSize, double packPrice, double removeFee, Hands hands) {

        public static final Cards DEFAULT = new Cards(2, 0.25, 1.2, 1.6, 0.05, 0.7,
                Map.ofEntries(Map.entry(CardStat.ATTACK, 0.02), Map.entry(CardStat.SPELL, 0.02), Map.entry(CardStat.CRIT_CHANCE, 0.01), Map.entry(CardStat.CRIT_DAMAGE, 0.04),
                        Map.entry(CardStat.HP, 0.02), Map.entry(CardStat.REDUCTION, 0.01),
                        Map.entry(CardStat.HEAL, 0.04), Map.entry(CardStat.MANA, 0.02), Map.entry(CardStat.MANA_REGEN, 0.04),
                        Map.entry(CardStat.COOLDOWN, 0.02), Map.entry(CardStat.EVASION, 0.01), Map.entry(CardStat.SPEED, 0.015)),
                List.of(14.0, 13.0, 12.0, 11.0, 10.0, 9.0, 8.0, 7.0, 6.0, 5.0, 4.0, 3.0, 2.0),
                1, 0.3, 0.1, Hands.DEFAULT);   // パック 1 個 = カード 1 枚(依頼者の決定 2026-11-15。元は 3 枚)

        public static final Codec<Cards> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 8).fieldOf("lines").forGetter(Cards::lines),
                Codec.doubleRange(0, 1).fieldOf("rank_min").forGetter(Cards::rankMin),
                Codec.doubleRange(0, 100).fieldOf("joker_min").forGetter(Cards::jokerMin),
                Codec.doubleRange(0, 100).fieldOf("joker_max").forGetter(Cards::jokerMax),
                Codec.doubleRange(0, 1).fieldOf("joker_chance").forGetter(Cards::jokerChance),
                Codec.doubleRange(0, 1).fieldOf("suit_bias").forGetter(Cards::suitBias),
                Codec.unboundedMap(CardStat.CODEC, Codec.doubleRange(0, 10)).fieldOf("values").forGetter(Cards::values),
                Codec.doubleRange(0, 1e6).listOf(13, 13).fieldOf("rank_weights").forGetter(Cards::rankWeights),
                Codec.intRange(1, 64).fieldOf("pack_size").forGetter(Cards::packSize),
                Codec.doubleRange(0, 1e6).fieldOf("pack_price").forGetter(Cards::packPrice),
                Codec.doubleRange(0, 1e6).fieldOf("remove_fee").forGetter(Cards::removeFee),
                Hands.CODEC.fieldOf("hands").forGetter(Cards::hands)
        ).apply(i, Cards::new));

        public double value(CardStat stat) {
            return values.getOrDefault(stat, 0.0);
        }
    }

    /**
     * 育成(振り分けと装備)の目安。P2a の初期値。
     * 想定のプレイヤー(上の体力・秒間ダメージ)= ノーマル・個体差なしの同じレベルの装備一式 + 標準の振り方。
     *
     * @param stats            ステータスの振り分け
     * @param bodyHp           装備なしの最大体力(クラスの倍率を掛ける前)
     * @param hpShare          装備の体力のうち、その枠 1つが持つ割合(全部の枠 × 数の合計 = 1)
     * @param gearManaPerLevel 装備一式(装飾品)が足す最大マナ: gearManaPerLevel ×(レベル - 1)
     * @param manaShare        装備のマナのうち、その枠 1つが持つ割合(全部の枠 × 数の合計 = 1)
     * @param rarityStep       (使わない。rarityMain に置き換えた 2026-11-15。古い基準表の読み込みのために残す)
     * @param rollRange        個体差の幅(各数値 ±)
     * @param affix            追加効果の行
     * @param drops            装備の落とし物
     * @param rarityMain       レア度ごとの主の数値の上がり幅(決まった値。Wynncraft の基礎の体力の倍率: ノーマル 1・ユニーク 1.25・レア 1.3775・レジェンダリー 1.625・
     *                         ファブルド 1.875・ミシック 2.125 を、ノーマル・アンコモン・レア・エピック・レジェンド・ミシックへ当てた。依頼者の決定 2026-11-15)
     */
    public record Growth(Stats stats, double bodyHp, Map<GearSlot, Double> hpShare, double gearManaPerLevel, Map<GearSlot, Double> manaShare,
                         double rarityStep, double rollRange, Affix affix, Drops drops, Map<GearRarity, Double> rarityMain) {

        public static final Map<GearRarity, Double> RARITY_MAIN = Map.of(GearRarity.NORMAL, 0.0, GearRarity.UNCOMMON, 0.25, GearRarity.RARE, 0.3775,
                GearRarity.EPIC, 0.625, GearRarity.LEGEND, 0.875, GearRarity.MYTHIC, 1.125);

        public static final Growth DEFAULT = new Growth(
                Stats.DEFAULT,
                60,                   // 装備なしの体力 60(Lv1 の想定 100 のうち 40 が装備。私の判断)
                shares(0.18, 0.28, 0.20, 0.14, 0.05, 0.05, 0.05), // 体力: 頭・胴・脚・足・指輪(×2)・首飾り・腕輪。防具 8 割、装飾品 2 割(私の判断)
                2.0,                  // 装備のマナ: 1レベル +2(P1 の剣士の伸びと同じ。依頼者の決定 2026-11-12: 装飾品が最大マナを持つ)
                shares(0, 0, 0, 0, 0.25, 0.25, 0.25),             // マナ: 装飾品 4つで等分
                0.20,                 // (使わない。rarityMain)
                0.05,                 // 主の数値の個体差 ±5%(依頼者の指示 2026-11-16「落とし物もブレありに」。Wynncraft の製作品の基礎は幅の中の乱数で、体力は数 % ぶれる)
                Affix.DEFAULT,
                Drops.DEFAULT,        // 落とし物: 雑魚 6%・精鋭 25%・ボス 100%。レア度の重み 57 / 28 / 9 / 4.8 / 1.2(2026-11-15)
                RARITY_MAIN);

        public static final Codec<Growth> CODEC = RecordCodecBuilder.create(i -> i.group(
                Stats.CODEC.fieldOf("stats").forGetter(Growth::stats),
                Codec.doubleRange(1, 1e9).fieldOf("body_hp").forGetter(Growth::bodyHp),
                Codec.unboundedMap(GearSlot.CODEC, Codec.doubleRange(0, 1)).fieldOf("hp_share").forGetter(Growth::hpShare),
                Codec.doubleRange(0, 1e6).fieldOf("gear_mana_per_level").forGetter(Growth::gearManaPerLevel),
                Codec.unboundedMap(GearSlot.CODEC, Codec.doubleRange(0, 1)).fieldOf("mana_share").forGetter(Growth::manaShare),
                Codec.doubleRange(0, 10).fieldOf("rarity_step").forGetter(Growth::rarityStep),
                Codec.doubleRange(0, 0.95).fieldOf("roll_range").forGetter(Growth::rollRange),
                Affix.CODEC.fieldOf("affix").forGetter(Growth::affix),
                Drops.CODEC.optionalFieldOf("drops", Drops.DEFAULT).forGetter(Growth::drops),
                Codec.unboundedMap(GearRarity.CODEC, Codec.doubleRange(0, 10)).optionalFieldOf("rarity_main", RARITY_MAIN).forGetter(Growth::rarityMain)
        ).apply(i, Growth::new));

        private static Map<GearSlot, Double> shares(double head, double chest, double legs, double feet, double ring, double necklace, double bracelet) {
            Map<GearSlot, Double> m = new EnumMap<>(GearSlot.class);
            if (head > 0) m.put(GearSlot.HEAD, head);
            if (chest > 0) m.put(GearSlot.CHEST, chest);
            if (legs > 0) m.put(GearSlot.LEGS, legs);
            if (feet > 0) m.put(GearSlot.FEET, feet);
            if (ring > 0) m.put(GearSlot.RING, ring);
            if (necklace > 0) m.put(GearSlot.NECKLACE, necklace);
            if (bracelet > 0) m.put(GearSlot.BRACELET, bracelet);
            return Map.copyOf(m);
        }

        /** 枠 1つの体力の割合。JSON に無い枠は 0(武器は体力を持たない)。 */
        public double share(GearSlot slot) {
            return hpShare.getOrDefault(slot, 0.0);
        }

        /** 枠 1つのマナの割合。JSON に無い枠は 0。 */
        public double manaShareOf(GearSlot slot) {
            return manaShare.getOrDefault(slot, 0.0);
        }
    }

    public static final BaselineData DEFAULT = new BaselineData(
            60,                       // レベル上限
            100, 18,                  // プレイヤーの想定の体力: Lv1 で 100、1レベルごとに +18(Lv60 で 1162)
            14, 5.5,                  // プレイヤーの想定の秒間ダメージ: Lv1 で 14、1レベルごとに +5.5(Lv60 で 338.5)
            roles(new Role(4.05, 0.115, 1),   // 雑魚: 3〜6秒で倒せる、1撃で体力の 8〜15%(4.5 → 4.05: 依頼者の指示 2026-12-17「雑魚の HP を 1 割減らして」)
                    new Role(11.5, 0.20, 4),  // 精鋭: 8〜15秒、15〜25%
                    new Role(66, 0.275, 40, 1.37)), // ボス: 実際の火力(レア装備・スキル込み)で 66 秒(44 → 66: 依頼者の指示 2026-12-17「ボスは 1.5 倍」)、20〜35%
            10, 2,                    // 雑魚1体の経験値: 10 + 2×レベル
            12, 2,                    // 次のレベルまでに倒す雑魚の数: 12 + 2×レベル(3 → 2: 依頼者の決定 2026-12-01「レベルを上がりやすく」)
            5, 0.20, 0.1,             // レベル差(格下も格上も): 5レベル差までは満額、以降 1レベルごとに -20%(依頼者の指示 2026-11-22。前は -15%)、下限 10%
            0.0,                      // 死亡で失う経験値: 無し(依頼者の指示 2026-11-17。前は次のレベルに必要な量の 10%)
            Growth.DEFAULT,           // 育成(振り分けと装備)
            Economy.DEFAULT,          // 経済(通貨ヴェル)
            Party.DEFAULT,            // 人数の補正
            Enhance.DEFAULT,          // 装備強化
            Cards.DEFAULT,            // カードと役
            Desaria.DEFAULT);         // デザリア

    /** 後ろの章(育成・経済・人数・強化・カード・デザリア)をまとめて読む入れ物。RecordCodecBuilder の group が 16 項目までなので、章はここへ足す。JSON の形は変わらない(同じ階層の項目)。 */
    private record Sections(Growth growth, Economy economy, Party party, Enhance enhance, Cards cards, Desaria desaria) {}

    private static final com.mojang.serialization.MapCodec<Sections> SECTIONS = RecordCodecBuilder.mapCodec(i -> i.group(
            Growth.CODEC.optionalFieldOf("growth", Growth.DEFAULT).forGetter(Sections::growth),
            Economy.CODEC.optionalFieldOf("economy", Economy.DEFAULT).forGetter(Sections::economy),
            Party.CODEC.optionalFieldOf("party", Party.DEFAULT).forGetter(Sections::party),
            Enhance.CODEC.optionalFieldOf("enhance", Enhance.DEFAULT).forGetter(Sections::enhance),
            Cards.CODEC.optionalFieldOf("cards", Cards.DEFAULT).forGetter(Sections::cards),
            Desaria.CODEC.optionalFieldOf("desaria", Desaria.DEFAULT).forGetter(Sections::desaria)
    ).apply(i, Sections::new));

    public static final Codec<BaselineData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 1000).fieldOf("level_cap").forGetter(BaselineData::levelCap),
            Codec.doubleRange(1, 1e9).fieldOf("player_hp_base").forGetter(BaselineData::playerHpBase),
            Codec.doubleRange(0, 1e9).fieldOf("player_hp_per_level").forGetter(BaselineData::playerHpPerLevel),
            Codec.doubleRange(0.01, 1e9).fieldOf("player_dps_base").forGetter(BaselineData::playerDpsBase),
            Codec.doubleRange(0, 1e9).fieldOf("player_dps_per_level").forGetter(BaselineData::playerDpsPerLevel),
            Codec.unboundedMap(MobRole.CODEC, Role.CODEC).fieldOf("roles").forGetter(BaselineData::roles),
            Codec.doubleRange(0, 1e9).fieldOf("mob_exp_base").forGetter(BaselineData::mobExpBase),
            Codec.doubleRange(0, 1e9).fieldOf("mob_exp_per_level").forGetter(BaselineData::mobExpPerLevel),
            Codec.doubleRange(0, 1e9).fieldOf("kills_per_level_base").forGetter(BaselineData::killsPerLevelBase),
            Codec.doubleRange(0, 1e9).fieldOf("kills_per_level_per_level").forGetter(BaselineData::killsPerLevelPerLevel),
            Codec.intRange(0, 1000).fieldOf("underlevel_grace").forGetter(BaselineData::underlevelGrace),
            Codec.doubleRange(0, 1).fieldOf("underlevel_decay").forGetter(BaselineData::underlevelDecay),
            Codec.doubleRange(0, 1).fieldOf("underlevel_floor").forGetter(BaselineData::underlevelFloor),
            Codec.doubleRange(0, 1).fieldOf("death_exp_loss").forGetter(BaselineData::deathExpLoss),
            SECTIONS.forGetter(b -> new Sections(b.growth(), b.economy(), b.party(), b.enhance(), b.cards(), b.desaria()))
    ).apply(i, (levelCap, playerHpBase, playerHpPerLevel, playerDpsBase, playerDpsPerLevel, roles, mobExpBase, mobExpPerLevel, killsPerLevelBase, killsPerLevelPerLevel,
            underlevelGrace, underlevelDecay, underlevelFloor, deathExpLoss, s) -> new BaselineData(levelCap, playerHpBase, playerHpPerLevel, playerDpsBase, playerDpsPerLevel, roles,
            mobExpBase, mobExpPerLevel, killsPerLevelBase, killsPerLevelPerLevel, underlevelGrace, underlevelDecay, underlevelFloor, deathExpLoss, s.growth(), s.economy(), s.party(), s.enhance(), s.cards(), s.desaria())));

    private static Map<MobRole, Role> roles(Role minion, Role elite, Role boss) {
        Map<MobRole, Role> m = new EnumMap<>(MobRole.class);
        m.put(MobRole.MINION, minion);
        m.put(MobRole.ELITE, elite);
        m.put(MobRole.BOSS, boss);
        return Map.copyOf(m);
    }

    /** 役割の目安。JSON に無い役割は既定値へ戻す(落とさない)。 */
    public Role role(MobRole role) {
        Role r = roles.get(role);
        return r != null ? r : DEFAULT.roles.get(role);
    }
}
