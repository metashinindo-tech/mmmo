package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.balance.CardSuit;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.economy.ShopActionPayload;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import com.mmmo.loot.CardData;
import com.mmmo.loot.CardGen;
import com.mmmo.loot.CardItem;
import com.mmmo.loot.CardPackItem;
import com.mmmo.loot.Cards;
import com.mmmo.loot.Enhance;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.loot.Hand;
import com.mmmo.loot.Hands;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillRunner;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** カードと役(P2c): 役の判定、効果の合計、作り方、鍛冶場での付け外し、強化の失敗で消える、能力値への反映、パック。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CardGameTests {

    private static final CardSuit S = CardSuit.SPADE, C = CardSuit.CLUB, H = CardSuit.HEART, D = CardSuit.DIAMOND;

    private static CardData card(CardSuit suit, int rank, CardStat... lines) {
        return CardData.of(suit, rank, List.of(lines), 0F, "");
    }

    private static CardData joker(float power, CardStat... lines) {
        return CardData.of(CardSuit.JOKER, 0, List.of(lines), power, "");
    }

    private static Hands.Result judge(CardData... cards) {
        return Hands.evaluate(List.of(cards));
    }

    private static void expect(Hand want, CardData... cards) {
        Hand got = judge(cards).hand();
        T.check(got == want, "役の判定: 期待 " + want + "、結果 " + got + " " + List.of(cards));
    }

    /** 役は 9 種。一番強い 1 つ。ジョーカーは数えない。ストレートとフラッシュの系統は 5 枚の時だけ。 */
    @GameTest(template = "empty")
    public static void handsAreJudged(GameTestHelper helper) {
        expect(Hand.NONE);
        expect(Hand.NONE, card(S, 5));
        expect(Hand.NONE, card(S, 5), card(H, 6), card(D, 9));
        expect(Hand.ONE_PAIR, card(S, 5), card(H, 5));
        expect(Hand.TWO_PAIR, card(S, 5), card(H, 5), card(D, 9), card(C, 9));
        expect(Hand.THREE, card(S, 5), card(H, 5), card(D, 5));
        expect(Hand.STRAIGHT, card(S, 2), card(H, 3), card(D, 4), card(C, 5), card(S, 6));
        expect(Hand.STRAIGHT, card(S, 14), card(H, 2), card(D, 3), card(C, 4), card(S, 5));
        expect(Hand.STRAIGHT, card(S, 10), card(H, 11), card(D, 12), card(C, 13), card(S, 14));
        expect(Hand.NONE, card(S, 2), card(H, 3), card(D, 4), card(C, 5));
        expect(Hand.NONE, card(S, 12), card(H, 13), card(D, 14), card(C, 2), card(S, 3));
        expect(Hand.FLUSH, card(S, 2), card(S, 7), card(S, 9), card(S, 11), card(S, 13));
        expect(Hand.FLUSH, card(S, 2), card(S, 2), card(S, 9), card(S, 11), card(S, 13));
        expect(Hand.FULL_HOUSE, card(S, 5), card(H, 5), card(D, 5), card(C, 9), card(S, 9));
        expect(Hand.FOUR, card(S, 5), card(H, 5), card(D, 5), card(C, 5), card(S, 13));
        expect(Hand.FOUR, card(S, 5), card(S, 5), card(S, 5), card(S, 5), card(S, 5));
        expect(Hand.STRAIGHT_FLUSH, card(S, 5), card(S, 6), card(S, 7), card(S, 8), card(S, 9));
        expect(Hand.STRAIGHT_FLUSH, card(D, 14), card(D, 2), card(D, 3), card(D, 4), card(D, 5));
        expect(Hand.ROYAL, card(H, 10), card(H, 11), card(H, 12), card(H, 13), card(H, 14));
        T.check(judge(card(H, 10), card(H, 11), card(H, 12), card(H, 13), card(H, 14)).suit() == H, "ロイヤルのスート");
        T.check(judge(card(S, 2), card(S, 7), card(S, 9), card(S, 11), card(S, 13)).suit() == S, "フラッシュのスート");
        T.check(judge(card(S, 5), card(H, 5)).suit() == CardSuit.JOKER, "フラッシュでない役にスートが付いた");
        // ジョーカーは役に入らない
        expect(Hand.ONE_PAIR, card(S, 5), card(H, 5), joker(1.5F));
        expect(Hand.NONE, card(S, 2), card(S, 7), card(S, 9), card(S, 11), joker(1.5F));
        expect(Hand.THREE, card(S, 5), card(H, 5), card(D, 5), joker(1.5F), joker(1.2F));
        helper.succeed();
    }

    /** 効果の合計: 数字が強さ(2 = 0.25、A = 1)。増えるのはワンペア(+5%)とツーペア(+10%)だけ。役の固有効果は基準表の値。 */
    @GameTest(template = "empty")
    public static void cardTotalsAndHandEffects(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        BaselineData.Hands h = d.cards().hands();
        double atk = d.cards().value(CardStat.ATTACK);
        T.near(Baseline.cardRank(d, 2), 0.25, 1e-9, "2 の強さ");
        T.near(Baseline.cardRank(d, 14), 1.0, 1e-9, "A の強さ");
        T.near(Baseline.cardRank(d, 8), 0.625, 1e-9, "8 の強さ");
        for (CardStat s : CardStat.values()) T.check(d.cards().value(s) > 0, "基準表に値が無い: " + s);

        Cards.Active one = Cards.compute(d, List.of(card(S, 14, CardStat.ATTACK, CardStat.CRIT_CHANCE)));
        T.check(one.hand() == Hand.NONE, "1 枚で役が出た");
        T.near(one.stat(CardStat.ATTACK), atk, 1e-9, "A の攻撃力");
        T.near(one.stat(CardStat.CRIT_CHANCE), d.cards().value(CardStat.CRIT_CHANCE), 1e-9, "A のクリティカル率");
        T.near(Cards.compute(d, List.of(card(S, 2, CardStat.ATTACK))).stat(CardStat.ATTACK), atk * 0.25, 1e-9, "2 の攻撃力");
        T.near(Cards.compute(d, List.of(joker(1.5F, CardStat.ATTACK))).stat(CardStat.ATTACK), atk * 1.5, 1e-9, "ジョーカーの攻撃力");

        Cards.Active pair = Cards.compute(d, List.of(card(S, 14, CardStat.ATTACK), card(H, 14, CardStat.ATTACK)));
        T.check(pair.hand() == Hand.ONE_PAIR, "ワンペアにならない");
        T.near(pair.stat(CardStat.ATTACK), atk * 2 * 1.05, 1e-9, "ワンペアの上乗せ");
        Cards.Active two = Cards.compute(d, List.of(card(S, 14, CardStat.ATTACK), card(H, 14, CardStat.ATTACK), card(D, 2, CardStat.ATTACK), card(C, 2, CardStat.ATTACK)));
        T.near(two.stat(CardStat.ATTACK), atk * 2.5 * 1.10, 1e-9, "ツーペアの上乗せ");
        Cards.Active three = Cards.compute(d, List.of(card(S, 14, CardStat.ATTACK), card(H, 14, CardStat.ATTACK), card(D, 14, CardStat.ATTACK)));
        T.check(three.hand() == Hand.THREE, "スリーカードにならない");
        T.near(three.stat(CardStat.ATTACK), atk * 3, 1e-9, "スリーカードで数値が増えた");
        T.near(Cards.gaugeScale(d, three), 1.2, 1e-9, "スリーカードのゲージ");
        T.near(Cards.gaugeScale(d, pair), 1.0, 1e-9, "ワンペアのゲージ");

        // フラッシュ: スートの効果。ストレートフラッシュ以上は倍 + 必要ゲージ -20%(= 増える量 1.25 倍)
        Cards.Active spade = Cards.compute(d, List.of(card(S, 2), card(S, 7), card(S, 9), card(S, 11), card(S, 13)));
        T.near(Cards.flush(d, spade, S), 0.08, 1e-9, "スペードのフラッシュ");
        T.near(Cards.flush(d, spade, C), 0.0, 1e-9, "別のスートの効果が出た");
        Cards.Active heart = Cards.compute(d, List.of(card(H, 2), card(H, 7), card(H, 9), card(H, 11), card(H, 13, CardStat.HEAL)));
        T.near(Cards.healScale(d, heart), 1 + 0.15 + d.cards().value(CardStat.HEAL) * Baseline.cardRank(d, 13), 1e-9, "ハートのフラッシュの回復量");
        Cards.Active diamond = Cards.compute(d, List.of(card(D, 5, CardStat.COOLDOWN), card(D, 6), card(D, 7), card(D, 8), card(D, 9)));
        T.check(diamond.hand() == Hand.STRAIGHT_FLUSH, "ストレートフラッシュにならない");
        T.near(Cards.cooldownScale(d, diamond), 1 - 0.16 - d.cards().value(CardStat.COOLDOWN) * Baseline.cardRank(d, 5), 1e-9, "ダイヤのストレートフラッシュのクールタイム");
        T.near(Cards.gaugeScale(d, diamond), 1.25, 1e-9, "ストレートフラッシュのゲージ");
        T.near(Cards.cooldownScale(d, new Cards.Active(Hand.NONE, CardSuit.JOKER, fill(CardStat.COOLDOWN, 5.0))), Cards.MIN_COOLDOWN, 1e-9, "クールタイムの下限");
        // ストレート: 同じ敵に当てるたびに +3%、最大 +15%
        T.near(Cards.streakBonus(h, 0), 0.0, 1e-9, "1 発目");
        T.near(Cards.streakBonus(h, 1), 0.03, 1e-9, "2 発目");
        T.near(Cards.streakBonus(h, 5), 0.15, 1e-9, "6 発目");
        T.near(Cards.streakBonus(h, 30), 0.15, 1e-9, "上限");
        helper.succeed();
    }

    private static double[] fill(CardStat stat, double value) {
        double[] a = new double[CardStat.values().length];
        a[stat.ordinal()] = value;
        return a;
    }

    /** 作り方: ジョーカーの確率、行は 2 つで重ならない、スートの系統が出やすい、小さい数字が出やすい。保存の往復で変わらない。 */
    @GameTest(template = "empty")
    public static void cardGenFollowsBaseline(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        RandomSource rnd = RandomSource.create(7L);
        int n = 6000, jokers = 0, own = 0, lines = 0, twos = 0, aces = 0;
        for (int k = 0; k < n; k++) {
            CardData c = CardGen.random(d, rnd);
            T.check(c.lines().size() == d.cards().lines() && c.lines().get(0) != c.lines().get(1), "行の数か重なり: " + c);
            if (c.joker()) {
                jokers++;
                T.check(c.rank() == 0 && c.power() >= d.cards().jokerMin() && c.power() <= d.cards().jokerMax(), "ジョーカーの強さ: " + c);
                T.check(c.strength(d) > Baseline.cardRank(d, CardData.ACE), "ジョーカーが A より弱い");
                continue;
            }
            T.check(c.rank() >= 2 && c.rank() <= 14 && c.power() == 0F, "数字: " + c);
            if (c.rank() == 2) twos++;
            if (c.rank() == 14) aces++;
            for (CardStat s : c.lines()) {
                lines++;
                if (s.suit() == c.suit()) own++;
            }
        }
        T.near(jokers / (double) n, d.cards().jokerChance(), 0.015, "ジョーカーの確率");
        T.near(own / (double) lines, d.cards().suitBias(), 0.03, "スートの系統の行の割合");
        T.check(twos > aces * 3, "小さい数字が出やすくない: 2 = " + twos + "、A = " + aces);

        CardData sample = card(H, 12, CardStat.HEAL, CardStat.EVASION);
        var json = CardData.CODEC.encodeStart(JsonOps.INSTANCE, sample).getOrThrow();
        T.check(CardData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().equals(sample), "カードが保存の往復で変わった");
        GearData gear = GearData.BASE.withEnhance(5, 0).withCard(Optional.of(joker(1.4F, CardStat.SPEED, CardStat.HP)));
        var gearJson = GearData.CODEC.encodeStart(JsonOps.INSTANCE, gear).getOrThrow();
        T.check(GearData.CODEC.parse(JsonOps.INSTANCE, gearJson).getOrThrow().equals(gear), "カードつきの装備が保存の往復で変わった");
        T.check(!GearData.CODEC.encodeStart(JsonOps.INSTANCE, GearData.BASE).getOrThrow().getAsJsonObject().has("card"), "カードの無い装備の保存の形が変わった");
        T.check("A".equals(CardData.rankLabel(14)) && "10".equals(CardData.rankLabel(10)) && "0.25".equals(CardData.percent(0.0025)) && "2".equals(CardData.percent(0.02)), "表示");
        helper.succeed();
    }

    private static ItemStack gear(Item item, int level, int enhance, CardData card) {
        ItemStack s = GearGen.plain(item, level);
        s.set(ModDataComponents.GEAR, Gear.data(s).withEnhance(enhance, 0).withCard(Optional.ofNullable(card)));
        return s;
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.WARRIOR);
        Progression.setLevel(p, 10);
        p.getInventory().clearContent();
        for (EquipmentSlot s : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) p.setItemSlot(s, ItemStack.EMPTY);
        p.getInventory().selected = 0;
        p.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5)));
        return p;
    }

    /** 鍛冶場: 枠が開いた装備(+5 から)に付ける。外すのは手数料。強化が失敗して枠が閉じると、カードは消える。 */
    @GameTest(template = "empty")
    public static void cardsAtSmith(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        ServerPlayer p = player(helper, "carder");
        ItemStack sword = gear(ModItems.SPEAR.get(), 5, 5, null), helm = gear(ModItems.HELM.get(), 5, 4, null);
        CardData a = card(S, 14, CardStat.ATTACK, CardStat.CRIT_CHANCE), b = card(C, 9, CardStat.HP, CardStat.REDUCTION);
        p.getInventory().setItem(0, sword);
        p.setItemSlot(EquipmentSlot.HEAD, helm);
        p.getInventory().setItem(3, CardItem.of(a));
        p.getInventory().setItem(4, CardItem.of(b));
        T.check(p.getInventory().getItem(39) == helm, "頭の入れ物の番号が 39 でない");

        // カードを付ける仕組みは無くした(依頼者の指示 2026-11-20): 鍛冶場で付ける合図を送っても付かない
        T.check(Shops.open(p, "smith"), "鍛冶場が開かない");
        Shops.act(p, ShopActionPayload.CARD_ATTACH, 0 * 64 + 3);
        T.check(Gear.data(sword).card().isEmpty() && !p.getInventory().getItem(3).isEmpty(), "カードが付いた: " + Gear.data(sword));
        // 前に付いていたカードは外して持ち物へ戻す
        sword.set(ModDataComponents.GEAR, Gear.data(sword).withCard(Optional.of(b)));
        int before = p.getInventory().countItem(ModItems.CARD.get());
        T.check(Cards.returnAttached(p) == 1 && Gear.data(sword).card().isEmpty() && p.getInventory().countItem(ModItems.CARD.get()) == before + 1, "付いていたカードが戻らない");
        T.check(Cards.returnAttached(p) == 0, "2 回戻した");

        Shops.close(p);
        helper.succeed();
    }

    /** 能力値: カードの行が補正になる。役が決まる。装備のレベルが本人より高い物のカードは数えない。クールタイム・ゲージ・必殺技・無敵。 */
    @GameTest(template = "empty")
    public static void cardsChangeStats(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        ServerPlayer p = player(helper, "cardstats");
        double baseCrit = p.getAttributeValue(ModAttributes.CRIT_CHANCE), baseSpeed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        p.getInventory().setItem(0, gear(ModItems.SPEAR.get(), 5, 5, card(S, 14, CardStat.ATTACK, CardStat.CRIT_CHANCE)));
        Progression.applyStats(p, false);
        AttributeModifier m = p.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(Progression.CARD_ATTACK_ID);
        T.check(m != null && m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE, "攻撃力の補正が無い");   // 補正は足し算(2026-11-25)
        T.near(m.amount(), 0.02, 1e-9, "A の攻撃力の補正");
        T.near(p.getAttributeValue(ModAttributes.CRIT_CHANCE), baseCrit + 0.01, 1e-9, "クリティカル率");
        T.check(Cards.of(p).hand() == Hand.NONE, "1 枚で役が出た");

        // 鎧に A をもう 1 枚 → ワンペア(数値 +5%)
        double hpBefore = p.getMaxHealth();
        p.setItemSlot(EquipmentSlot.CHEST, gear(ModItems.ARMOR.get(), 5, 5, card(D, 14, CardStat.SPEED, CardStat.COOLDOWN)));
        Progression.applyStats(p, false);
        T.check(Cards.of(p).hand() == Hand.ONE_PAIR, "ワンペアにならない: " + Cards.of(p).hand());
        T.near(p.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(Progression.CARD_ATTACK_ID).amount(), 0.02 * 1.05, 1e-9, "ワンペアの攻撃力の補正");
        T.near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed * (1 + 0.015 * 1.05), 1e-6, "移動速度");
        T.check(Cards.cooldown(p, 1000) == (int) Math.round(1000 * (1 - 0.02 * 1.05)), "クールタイム: " + Cards.cooldown(p, 1000));
        T.check(p.getMaxHealth() > hpBefore, "鎧を着けても体力が増えない");

        // 装備のレベルが本人より高い物・枠が閉じている物のカードは数えない
        p.setItemSlot(EquipmentSlot.HEAD, gear(ModItems.HELM.get(), 20, 5, card(H, 14, CardStat.HEAL)));
        p.setItemSlot(EquipmentSlot.LEGS, gear(ModItems.GREAVES.get(), 5, 4, card(C, 14, CardStat.HP)));
        Progression.applyStats(p, false);
        T.check(Cards.of(p).hand() == Hand.ONE_PAIR && Cards.of(p).stat(CardStat.HEAL) == 0 && Cards.of(p).stat(CardStat.HP) == 0, "効かないはずのカードが数えられた");

        // スリーカード: 必殺ゲージの増える量 +20%
        p.setItemSlot(EquipmentSlot.HEAD, gear(ModItems.HELM.get(), 5, 5, card(H, 14, CardStat.HEAL)));
        p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        Progression.applyStats(p, false);
        T.check(Cards.of(p).hand() == Hand.THREE, "スリーカードにならない");
        T.near(p.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(Progression.CARD_ATTACK_ID).amount(), 0.02, 1e-9, "スリーカードで数値が増えた");
        SkillRunner.setGauge(p, 0F);
        SkillRunner.addGauge(p, 10F);
        T.near(SkillRunner.gauge(p), 12.0, 1e-4, "スリーカードのゲージ");

        // フォーカード: 必殺技の威力 +40%
        p.setItemSlot(EquipmentSlot.LEGS, gear(ModItems.GREAVES.get(), 5, 5, card(C, 14, CardStat.HP)));
        Progression.applyStats(p, false);
        T.check(Cards.of(p).hand() == Hand.FOUR, "フォーカードにならない");
        T.near(Cards.ultimateScale(p), 1.4, 1e-6, "フォーカードの必殺技");
        SkillRunner.setGauge(p, 0F);
        SkillRunner.addGauge(p, 10F);
        T.near(SkillRunner.gauge(p), 10.0, 1e-4, "フォーカードでゲージが増えた");

        // ストレート: 同じ敵に当て続けると上がり、別の敵で数え直す
        p.getInventory().setItem(0, gear(ModItems.SPEAR.get(), 5, 5, card(S, 10)));
        p.setItemSlot(EquipmentSlot.HEAD, gear(ModItems.HELM.get(), 5, 5, card(H, 11)));
        p.setItemSlot(EquipmentSlot.CHEST, gear(ModItems.ARMOR.get(), 5, 5, card(D, 12)));
        p.setItemSlot(EquipmentSlot.LEGS, gear(ModItems.GREAVES.get(), 5, 5, card(C, 13)));
        p.setItemSlot(EquipmentSlot.FEET, gear(ModItems.BOOTS.get(), 5, 5, card(S, 14)));
        Progression.applyStats(p, false);
        T.check(Cards.of(p).hand() == Hand.STRAIGHT, "ストレートにならない: " + Cards.of(p).hand());
        IronGolem g1 = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 1.5F, 2F, 1.5F);
        IronGolem g2 = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 3.5F, 2F, 3.5F);
        T.near(Cards.hitStreak(d, p, g1), 0.0, 1e-9, "1 発目の上乗せ");
        T.near(Cards.hitStreak(d, p, g1), 0.03, 1e-9, "2 発目の上乗せ");
        T.near(Cards.hitStreak(d, p, g1), 0.06, 1e-9, "3 発目の上乗せ");
        T.near(Cards.hitStreak(d, p, g2), 0.0, 1e-9, "別の敵で数え直さない");
        T.near(Cards.ultimateScale(p), 1.0, 1e-6, "ストレートで必殺技が強くなった");

        // ロイヤルストレートフラッシュ: 必殺技の後 3 秒、傷を受けない
        List<Item> items = List.of(ModItems.SPEAR.get(), ModItems.HELM.get(), ModItems.ARMOR.get(), ModItems.GREAVES.get(), ModItems.BOOTS.get());
        EquipmentSlot[] slots = {null, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int k = 0; k < 5; k++) {
            ItemStack s = gear(items.get(k), 5, 5, card(H, 10 + k));
            if (slots[k] == null) p.getInventory().setItem(0, s);
            else p.setItemSlot(slots[k], s);
        }
        Progression.applyStats(p, false);
        T.check(Cards.of(p).hand() == Hand.ROYAL && Cards.of(p).suit() == H, "ロイヤルにならない: " + Cards.of(p).hand());
        T.check(!Cards.guarded(p), "必殺技の前から無敵");
        Cards.onUltimate(p);
        T.check(Cards.guarded(p), "必殺技の後に無敵にならない");
        T.near(Cards.gaugeScale(d, Cards.of(p)), 1.25, 1e-9, "ロイヤルのゲージ");
        helper.runAfterDelay(d.cards().hands().royalTicks() + 2, () -> {
            T.check(!Cards.guarded(p), "無敵が終わらない");
            helper.succeed();
        });
    }

    /** パック: 使うとカードを pack_size 枚(1 枚)得る。ミラの店で買える。 */
    @GameTest(template = "empty")
    public static void cardPackGivesCards(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        ServerPlayer p = player(helper, "packer");
        List<CardData> got = CardPackItem.open(p);
        List<CardData> held = new ArrayList<>();
        for (ItemStack s : p.getInventory().items) if (CardItem.cardOf(s) != null) held.add(CardItem.cardOf(s));
        T.check(got.size() == d.cards().packSize() && held.equals(got), "パックの中身: " + got + " 持ち物 " + held);
        // サーバーには言語が無いので、名前は訳す前の形で確かめる
        T.check(CardItem.of(card(S, 14)).getHoverName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                && "card.mmmo.name".equals(tc.getKey()) && "A".equals(tc.getArgs()[1]), "カードの名前");

        ShopDef general = Shops.LOADER.get(Mmmo.id("general"));
        int index = -1;
        for (int k = 0; k < general.items().size(); k++) if (ShopDef.Entry.PACK.equals(general.items().get(k).item())) index = k;
        T.check(index >= 0, "ミラの店にカードパックが無い");
        long price = Shops.price(d, general.items().get(index));
        T.check(price == Baseline.packPrice(d, general.items().get(index).level()) && price > 0, "パックの値段: " + price);
        Shops.open(p, "general");
        Money.set(p, price);
        Shops.act(p, ShopActionPayload.BUY, index);
        T.check(p.getInventory().countItem(ModItems.CARD_PACK.get()) == 1 && Money.get(p) == 0, "パックが買えない");
        Shops.close(p);
        helper.succeed();
    }

    /** 取得条件: 前提のスキルと「系統のスキル N 個」を併用できる。満たさない本は覚えられない。 */
    @GameTest(template = "empty")
    public static void skillRequirementsGateLearning(GameTestHelper helper) {
        com.mmmo.skill.SkillDef base = com.mmmo.skill.SkillDefs.of("revive");
        java.util.Map<String, com.mmmo.skill.SkillDef> defs = new java.util.HashMap<>();
        defs.put("a", base.withExtra(base.extra().withRequirement(List.of(), "fire", "", 0)));
        defs.put("b", base.withExtra(base.extra().withRequirement(List.of(), "fire", "", 0)));
        defs.put("c", base.withExtra(base.extra().withRequirement(List.of(), "ice", "", 0)));
        com.mmmo.skill.SkillDef gated = base.withExtra(base.extra().withRequirement(List.of("a"), "fire", "fire", 2));
        T.check(base.unlocked(List.of(), defs::get), "条件の無いスキルが覚えられない");
        T.check(!gated.unlocked(List.of(), defs::get) && !gated.unlocked(List.of("b", "c"), defs::get), "前提のスキルが無いのに通った");
        T.check(!gated.unlocked(List.of("a", "c"), defs::get), "系統の数が足りないのに通った");
        T.check(gated.unlocked(List.of("a", "b", "c"), defs::get), "条件を満たしたのに通らない");
        var json = com.mmmo.skill.SkillDef.CODEC.encodeStart(JsonOps.INSTANCE, gated).getOrThrow();
        T.check(com.mmmo.skill.SkillDef.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().equals(gated), "取得条件が保存の往復で変わった");
        T.check(!com.mmmo.skill.SkillDef.CODEC.encodeStart(JsonOps.INSTANCE, base).getOrThrow().getAsJsonObject().has("requires"), "条件の無いスキルの形が変わった");
        // 今ある本(蘇生)は条件なしで覚えられる
        ServerPlayer p = player(helper, "learner");
        T.check(Progression.learn(p, "revive") == Progression.Learn.OK, "蘇生を覚えられない");
        helper.succeed();
    }

    /** 必殺技の型: 強化状態は効果を付ける、設置は場の中の敵を繰り返し打つ、召喚は一番近い敵だけを打つ。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ultimateTypesWork(GameTestHelper helper) {
        ServerPlayer p = player(helper, "ult_types");
        com.mmmo.skill.SkillDef state = com.mmmo.skill.SkillDefs.of("ult_state"), field = com.mmmo.skill.SkillDefs.of("ult_field"), summon = com.mmmo.skill.SkillDefs.of("ult_summon");
        T.check(state.ultimateType().equals("state") && field.ultimateType().equals("field") && summon.ultimateType().equals("summon")
                && com.mmmo.skill.SkillDefs.of("spear_ultimate").ultimateType().equals("strike"), "必殺技の型");
        T.check(com.mmmo.skill.SkillEffects.apply(p, state, com.mmmo.combat.hit.HitGrade.ULTIMATE) == 1, "強化状態が掛からない");
        var fervor = p.getEffect(com.mmmo.core.registry.ModEffects.FERVOR);
        T.check(fervor != null && fervor.getAmplifier() == 2 && fervor.getDuration() > 250, "高揚の段階と長さ: " + fervor);
        T.check(com.mmmo.skill.BuffAuras.active(p), "強化の効いている間の演出が付かない");   // 2026-11-25
        IronGolem near = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 2.5F, 2F, 4.5F);
        IronGolem far = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 2.5F, 2F, 6.5F);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        // 場の 1 打(2 体とも)と、従者の 1 打(近い方だけ)
        T.check(com.mmmo.skill.SkillEffects.pulse(level, p, field, com.mmmo.combat.hit.HitGrade.ULTIMATE, p.position(), false) == 2, "場が 2 体に当たらない");
        float nearHp = near.getHealth(), farHp = far.getHealth();
        T.check(nearHp < near.getMaxHealth() && farHp < far.getMaxHealth(), "場の傷");
        T.check(com.mmmo.skill.SkillEffects.pulse(level, p, summon, com.mmmo.combat.hit.HitGrade.ULTIMATE, p.position(), true) == 1 && near.getHealth() < nearHp && far.getHealth() == farHp, "従者は一番近い敵だけ");
        // 設置は時間をかけて繰り返し打つ
        float before = far.getHealth();
        T.check(com.mmmo.skill.SkillEffects.apply(p, field, com.mmmo.combat.hit.HitGrade.ULTIMATE) == 1, "設置できない");
        helper.runAfterDelay(35, () -> {
            T.check(far.getHealth() < before - 1F, "場が繰り返し打っていない: " + before + " → " + far.getHealth());
            helper.succeed();
        });
    }
}
