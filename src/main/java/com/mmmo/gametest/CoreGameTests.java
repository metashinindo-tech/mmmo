package com.mmmo.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import com.mmmo.core.Scheduler;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.data.RpgData;
import com.mmmo.core.data.RpgJsonLoader;
import com.mojang.serialization.JsonOps;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 骨組みのテスト: 予約表、データの読み込み、数値の基準表。
 * 各テストは data/mmmo/structure/empty.nbt の上で動く(template = "empty")。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CoreGameTests {

    // ---- 予約表

    /** 予約した処理は、指定の tick 後に1回だけ走る。 */
    @GameTest(template = "empty")
    public static void schedulerRunsAfterDelay(GameTestHelper helper) {
        int[] runs = {0};
        Scheduler.later(helper.getLevel(), 5, () -> runs[0]++);
        helper.runAfterDelay(3, () -> T.check(runs[0] == 0, "5 tick 後の予約が 3 tick で走った"));
        helper.runAfterDelay(8, () -> {
            T.check(runs[0] == 1, "予約が1回だけ走るはずが " + runs[0] + " 回");
            helper.succeed();
        });
    }

    /** 予約した処理が例外を投げても、他の予約は走る(サーバーを落とさない)。 */
    @GameTest(template = "empty")
    public static void schedulerSurvivesFailingTask(GameTestHelper helper) {
        boolean[] ran = {false};
        Scheduler.later(helper.getLevel(), 2, () -> {
            throw new IllegalStateException("テスト用の失敗(ログに出るのは正常)");
        });
        Scheduler.later(helper.getLevel(), 2, () -> ran[0] = true);
        helper.runAfterDelay(5, () -> {
            T.check(ran[0], "失敗した予約の後ろの予約が走らなかった");
            helper.succeed();
        });
    }

    /** 予約は時刻の早い順、同じ時刻なら予約した順に走る(時刻の順の列にした 2026-11-27)。1000 個の予約でも来た物だけが走る。 */
    @GameTest(template = "empty")
    public static void schedulerRunsInTimeAndAddOrder(GameTestHelper helper) {
        java.util.List<String> order = new java.util.ArrayList<>();
        Scheduler.later(helper.getLevel(), 3, () -> order.add("a3"));
        Scheduler.later(helper.getLevel(), 1, () -> order.add("b1"));
        Scheduler.later(helper.getLevel(), 3, () -> order.add("c3"));
        Scheduler.later(helper.getLevel(), 2, () -> {
            order.add("d2");
            Scheduler.later(helper.getLevel(), 1, () -> order.add("e3"));   // 走っている間に足した予約は次の tick 以降
        });
        int[] far = {0};
        for (int i = 0; i < 1000; i++) Scheduler.later(helper.getLevel(), 200, () -> far[0]++);
        helper.runAfterDelay(6, () -> {
            T.check(order.equals(java.util.List.of("b1", "d2", "a3", "c3", "e3")), "予約の順: " + order);
            T.check(far[0] == 0, "先の予約が早く走った");
            helper.succeed();
        });
    }

    // ---- データの読み込み

    /** data/mmmo/rpg/ の全種類が、サーバーの起動時に読み込まれている(RpgData.LOADERS の登録漏れ・ファイルの置き場所の間違いを見つける)。 */
    @GameTest(template = "empty")
    public static void rpgDataIsLoaded(GameTestHelper helper) {
        for (RpgJsonLoader<?> loader : RpgData.LOADERS) {
            // 関所は P2b では 0 件(仕組みだけ。門は地域の境ができる P3 で置く)
            if (loader == com.mmmo.world.Gates.LOADER) continue;
            T.check(loader.filesFound() > 0, "rpg/" + loader.kind() + " が読み込まれていない(見つけたファイル " + loader.filesFound() + ")");
            for (ResourceLocation id : loader.defaults().keySet())
                T.check(loader.all().containsKey(id), "rpg/" + loader.kind() + " に " + id + " が無い");
        }
        helper.succeed();
    }

    /** 壊れた JSON は、そのファイルだけ読み飛ばして既定値へ戻す。正しい JSON は上書きする。 */
    @GameTest(template = "empty")
    public static void brokenJsonFallsBackToDefault(GameTestHelper helper) {
        Map<ResourceLocation, BaselineData> defaults = Map.of(Baseline.ID, BaselineData.DEFAULT);
        ResourceLocation extra = Mmmo.id("extra");
        JsonElement valid = BaselineData.CODEC.encodeStart(JsonOps.INSTANCE, BaselineData.DEFAULT).getOrThrow();
        valid.getAsJsonObject().addProperty("level_cap", 30);

        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        files.put(Baseline.ID, JsonParser.parseString("{\"level_cap\": \"壊れた値\"}"));
        files.put(Mmmo.id("not_object"), JsonParser.parseString("[1, 2, 3]"));
        files.put(Mmmo.id("out_of_range"), JsonParser.parseString(valid.toString().replace("\"level_cap\":30", "\"level_cap\":-5")));
        files.put(extra, valid);

        Map<ResourceLocation, BaselineData> out = RpgJsonLoader.decode("balance", BaselineData.CODEC, files, defaults);
        T.check(BaselineData.DEFAULT.equals(out.get(Baseline.ID)), "壊れた基準表が既定値へ戻っていない");
        T.check(!out.containsKey(Mmmo.id("not_object")) && !out.containsKey(Mmmo.id("out_of_range")), "壊れたファイルが読み込まれた");
        T.check(out.get(extra) != null && out.get(extra).levelCap() == 30, "正しいファイルが読み込まれていない");
        helper.succeed();
    }

    // ---- 数値の基準表

    /** baseline.json とコード内の既定値は同じ値(片方だけ直す事故を防ぐ)。サーバーが今使っている値も同じ。 */
    @GameTest(template = "empty")
    public static void baselineJsonMatchesDefaults(GameTestHelper helper) {
        BaselineData fromJar = BaselineData.CODEC.parse(JsonOps.INSTANCE, T.resourceJson("/data/mmmo/rpg/balance/baseline.json")).getOrThrow();
        T.check(BaselineData.DEFAULT.equals(fromJar), "baseline.json と BaselineData.DEFAULT が違う: " + fromJar);
        T.check(BaselineData.DEFAULT.equals(Baseline.data()), "サーバーが使っている基準表が既定値と違う");
        T.check(Baseline.data().levelCap() == 60, "レベル上限は 60");
        T.near(Baseline.data().deathExpLoss(), 0.0, 1e-9, "死亡で経験値を失わない(依頼者の指示 2026-11-17)");
        helper.succeed();
    }

    /** 全レベルで、敵の硬さと痛さが目安の範囲に入る(KNOWHOW §11.1: 雑魚 3〜6秒・8〜15%、精鋭 8〜15秒・15〜25%、ボス 45秒以上・20〜35%)。 */
    @GameTest(template = "empty")
    public static void baselineKeepsDesignRanges(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        for (int lv = 1; lv <= d.levelCap(); lv++) {
            double dps = Baseline.playerDps(d, lv), hp = Baseline.playerHp(d, lv);
            double out = Baseline.outsideHp(lv);   // リーフェより上は 150% まで段階的に(依頼者の指示 2026-11-24・2026-11-25)
            T.between(Baseline.mobHp(d, MobRole.MINION, lv) / dps / out, 2.7, 5.4, "Lv" + lv + " 雑魚を倒す秒");   // 3〜6 → 2.7〜5.4(雑魚の体力 1 割減: 2026-12-17)
            T.between(Baseline.mobHp(d, MobRole.ELITE, lv) / dps / out, 8, 15, "Lv" + lv + " 精鋭を倒す秒");
            T.between(Baseline.mobHp(d, MobRole.BOSS, lv) / dps, 45, 600, "Lv" + lv + " ボスを倒す秒");
            T.between(Baseline.mobAttack(d, MobRole.MINION, lv) / hp, 0.08, 0.15, "Lv" + lv + " 雑魚の1撃の割合");
            T.between(Baseline.mobAttack(d, MobRole.ELITE, lv) / hp, 0.15, 0.25, "Lv" + lv + " 精鋭の1撃の割合");
            T.between(Baseline.mobAttack(d, MobRole.BOSS, lv) / hp, 0.20, 0.35, "Lv" + lv + " ボスの1撃の割合");
            if (lv > 1) {
                T.check(Baseline.playerHp(d, lv) > Baseline.playerHp(d, lv - 1) && dps > Baseline.playerDps(d, lv - 1), "Lv" + lv + " で想定の体力・火力が伸びていない");
                T.check(Baseline.mobExp(d, MobRole.MINION, lv) > Baseline.mobExp(d, MobRole.MINION, lv - 1), "Lv" + lv + " で経験値が伸びていない");
            }
        }
        // 範囲の外のレベルは端へ丸める(落とさない)
        T.near(Baseline.playerHp(d, 0), Baseline.playerHp(d, 1), 1e-9, "Lv0 は Lv1 と同じ");
        T.near(Baseline.playerHp(d, 999), Baseline.playerHp(d, d.levelCap()), 1e-9, "上限を超えたレベルは上限と同じ");
        helper.succeed();
    }

    /**
     * 育成の式: 同じレベルのノーマル・個体差なしの装備一式 + 標準の振り方で、想定のプレイヤー(敵の数値の元)にちょうど届く。
     * どのレア度でも、平均の個体(上がり幅が幅の真ん中)なら雑魚は目安(3〜6秒・8〜15%)の中。
     */
    @GameTest(template = "empty")
    public static void gearReachesBaseline(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        BaselineData.Growth g = d.growth();
        BaselineData.Stats st = g.stats();
        double shares = 0, manaShares = 0;
        for (GearSlot slot : GearSlot.values()) {
            shares += g.share(slot) * slot.count();
            manaShares += g.manaShareOf(slot) * slot.count();
        }
        T.near(shares, 1.0, 1e-9, "装備の体力の割合の合計");
        T.near(manaShares, 1.0, 1e-9, "装備のマナの割合の合計");
        T.near(Baseline.statEffect(d, 30), 30, 1e-9, "30点までは満額");
        T.near(Baseline.statEffect(d, 60), 45, 1e-9, "31〜60点は半分");
        T.near(Baseline.statEffect(d, 118), 59.5, 1e-9, "61点からは 1/4");
        T.near(com.mmmo.playerclass.Progression.statBonus(d, com.mmmo.playerclass.Stat.DEFENSE, 118), d.growth().stats().defReduce() * (45 + 58 * Baseline.DEF_TAIL), 1e-9, "防御は 61点から 1/8");   // 2026-12-08
        T.check(Baseline.statPoints(d, 1) == 0 && Baseline.statPoints(d, 60) == 118, "振り分けの点は 1レベル 2点(Lv60 で 118)");
        T.near(Baseline.weaponAttack(d, 6.0, 1, GearRarity.NORMAL, 0, 0), 6.0, 1e-9, "Lv1 ノーマルの剣は P1 と同じ 6");
        T.near(Baseline.weaponSpellPower(d, 1, GearRarity.NORMAL, 0, 0), 0.0, 1e-9, "Lv1 ノーマルの杖の呪文の強さは +0");
        T.near(Baseline.rarityBonusMax(d, GearRarity.NORMAL), 0, 1e-9, "ノーマルは上がり幅なし");
        T.near(Baseline.rarityBonusMax(d, GearRarity.LEGEND), g.rarityMain().get(GearRarity.LEGEND), 1e-9, "レジェンドの上がり幅");
        for (int lv = 1; lv <= d.levelCap(); lv++) {
            double want = Baseline.playerDps(d, lv) / Baseline.playerDps(d, 1);
            double main = Baseline.statEffect(d, Baseline.standardMainPoints(d, lv));
            double normalAttack = Baseline.HAND_ATTACK + Baseline.weaponAttack(d, 6.0, lv, GearRarity.NORMAL, 0, 0);
            // 物理: (素手 + 武器) × 筋力
            T.near(normalAttack * (1 + st.strAttack() * main) / (Baseline.HAND_ATTACK + 6.0), want, 1e-9, "Lv" + lv + " 装備 + 筋力の攻撃力の伸び");
            // 呪文: (土台 + 杖) × 知力 の、Lv1 からの伸び(土台は Baseline.SPELL_SHARE。2026-11-25)
            double spell = (Baseline.SPELL_SHARE + Baseline.weaponSpellPower(d, lv, GearRarity.NORMAL, 0, 0)) * (1 + st.intSpell() * main) / Baseline.SPELL_SHARE;
            T.near(spell, want, 1e-9, "Lv" + lv + " 装備 + 知力の呪文の強さの伸び");
            // 体力とマナ: 素の体 + 全部の枠
            for (GearRarity rarity : GearRarity.values()) {
                if (rarity == GearRarity.MYTHIC) continue;   // ミシックはわざと基準の外(超尖った性能)
                double mid = Baseline.rarityBonusMax(d, rarity) / 2;
                double hp = g.bodyHp(), mana = 0;
                for (GearSlot slot : GearSlot.values()) {
                    hp += Baseline.gearHp(d, slot, lv, rarity, mid, 0) * slot.count();
                    mana += Baseline.gearMana(d, slot, lv, rarity, mid, 0) * slot.count();
                }
                if (rarity == GearRarity.NORMAL) {
                    T.near(hp, Baseline.playerHp(d, lv), 1e-9, "Lv" + lv + " 装備一式の最大体力");
                    T.near(mana, g.gearManaPerLevel() * (lv - 1), 1e-9, "Lv" + lv + " 装備一式の最大マナ");
                }
                double dps = Baseline.playerDps(d, lv) * (Baseline.HAND_ATTACK + Baseline.weaponAttack(d, 6.0, lv, rarity, mid, 0)) / normalAttack;
                T.between(Baseline.mobHp(d, MobRole.MINION, lv) / dps / Baseline.outsideHp(lv), 2.7, 5.4, "Lv" + lv + " " + rarity.getSerializedName() + " で雑魚を倒す秒");   // 雑魚の体力 1 割減(2026-12-17)
                T.between(Baseline.mobAttack(d, MobRole.MINION, lv) / hp, 0.08, 0.15, "Lv" + lv + " " + rarity.getSerializedName() + " で雑魚の1撃の割合");
            }
            if (lv > 1) T.check(Baseline.gearScale(d, lv, st.strAttack()) > Baseline.gearScale(d, lv - 1, st.strAttack()), "Lv" + lv + " で装備の伸びが増えていない");
        }
        // 個体差と上がり幅は幅の中へ丸める
        double chest = Baseline.gearHp(d, GearSlot.CHEST, 10, GearRarity.NORMAL, 0, 0);
        T.near(Baseline.gearHp(d, GearSlot.CHEST, 10, GearRarity.NORMAL, 0, 9), chest * (1 + g.rollRange()), 1e-9, "個体差の上限");
        T.near(Baseline.gearHp(d, GearSlot.CHEST, 10, GearRarity.NORMAL, 0, -9), chest * (1 - g.rollRange()), 1e-9, "個体差の下限");
        T.near(Baseline.gearHp(d, GearSlot.CHEST, 10, GearRarity.NORMAL, 9, 0), chest, 1e-9, "ノーマルに上がり幅は付かない");
        T.near(Baseline.gearHp(d, GearSlot.CHEST, 10, GearRarity.RARE, 9, 0), chest * (1 + g.rarityMain().get(GearRarity.RARE)), 1e-9, "レアの上がり幅の上限");
        T.near(Baseline.gearHp(d, GearSlot.WEAPON, 10, GearRarity.LEGEND, 0, 0), 0, 1e-9, "武器は体力を持たない");
        T.check(g.affix().lineCount(GearRarity.NORMAL) == 0 && g.affix().lineCount(GearRarity.LEGEND) > g.affix().lineCount(GearRarity.RARE), "追加効果の行はレア度が高いほど多い");
        T.check(Baseline.affixStat(d, 10, 0) > 0 && Baseline.affixHp(d, 10, 0) > 0 && Baseline.affixMana(d, 10, 0) > 0 && Baseline.affixCritDamage(d, 0) > 0, "追加効果の行の数値");
        helper.succeed();
    }

    /** 経験値: 必要量はレベルとともに増え、上限では 0。格下狩りは減衰し、死亡では次のレベルに必要な量の 10% を失う。 */
    @GameTest(template = "empty")
    public static void expCurveAndPenalties(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        for (int lv = 2; lv < d.levelCap(); lv++)
            T.check(Baseline.expToNext(d, lv) > Baseline.expToNext(d, lv - 1), "Lv" + lv + " の必要経験値が前のレベル以下");
        T.check(Baseline.expToNext(d, d.levelCap()) == 0, "上限では必要経験値 0");
        // 必要経験値 = 雑魚の経験値 × 倒す数(式から期待値を出す)
        long expected = Math.round((d.mobExpBase() + d.mobExpPerLevel() * 10) * (d.killsPerLevelBase() + d.killsPerLevelPerLevel() * 10) * Baseline.outsideExp(10));   // Lv10 から段階的に 200% へ(2026-11-24・2026-11-25)
        T.check(Baseline.expToNext(d, 10) == expected, "Lv10 の必要経験値: 期待 " + expected + "、実際 " + Baseline.expToNext(d, 10));

        int g = d.underlevelGrace();
        T.near(Baseline.rewardFactor(d, 20, 20), 1.0, 1e-9, "同じレベルは満額");
        T.near(Baseline.rewardFactor(d, 20, 20 + g), 1.0, 1e-9, "格上も猶予の内は満額");
        T.near(Baseline.rewardFactor(d, 20, 20 + g + 1), 1.0 - d.underlevelDecay(), 1e-9, "格上も猶予を 1 超えると減る");   // 2026-11-22
        T.near(d.underlevelDecay(), 0.2, 1e-9, "1 レベルごとの減り");
        T.near(Baseline.rewardFactor(d, 20, 20 - g), 1.0, 1e-9, "猶予の内は満額");
        T.near(Baseline.rewardFactor(d, 20, 20 - g - 1), 1.0 - d.underlevelDecay(), 1e-9, "猶予を 1 超えた減衰");
        T.near(Baseline.rewardFactor(d, 60, 1), d.underlevelFloor(), 1e-9, "減衰の下限");

        T.check(Baseline.deathExpLoss(d, 10) == (long) Math.floor(Baseline.expToNext(d, 10) * d.deathExpLoss()), "死亡で失う経験値");
        T.check(Baseline.deathExpLoss(d, d.levelCap()) == 0, "上限では失わない");
        helper.succeed();
    }
}
