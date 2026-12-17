package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.CardSuit;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.loot.BossCards;
import com.mmmo.loot.CardData;
import com.mmmo.loot.CardItem;
import com.mmmo.tavern.CardDuel;
import com.mmmo.tavern.CardTableBlock;
import com.mmmo.tavern.CardTableEntity;
import com.mmmo.tavern.CardTables;
import com.mmmo.world.WorldShape;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 酒場のカードゲーム(決まり・地形の卓の場所・卓の上での勝負)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CardTableGameTests {

    private static CardData c(CardSuit s, int r) {
        return CardData.of(s, r, List.of(), 0F, "");
    }

    /** 決まり(決まった 6 枚・ボスは 1 枚まで入れ替え・ボスの効果)と、町の地形に卓が CardTables の座標どおりに立つこと(敷物の上に相手の立つ所)。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void cardRulesAndTables(GameTestHelper helper) {
        List<CardData> fixed = List.of(c(CardSuit.SPADE, 14), c(CardSuit.HEART, 3), c(CardSuit.CLUB, 5), c(CardSuit.DIAMOND, 9), c(CardSuit.HEART, 11), c(CardSuit.CLUB, 13));
        T.check(CardDuel.valid(fixed) && CardDuel.value(fixed.get(0)) == 1, "決まった 6 枚が通らない・A が 1 でない");
        T.check(!CardDuel.valid(fixed.subList(0, 5)), "5 枚で通る");
        T.check(!CardDuel.usable(c(CardSuit.SPADE, 7)) && !CardDuel.usable(c(CardSuit.JOKER, 0)), "決まっていない札・ジョーカーが置ける");
        CardData king = BossCards.create(BossCards.KING), knight = BossCards.create(BossCards.KNIGHT), ancient = BossCards.create(BossCards.ANCIENT);
        List<CardData> withBoss = new java.util.ArrayList<>(fixed);
        withBoss.set(2, king);
        // ボスカードの数字は入れ替えた札の数字(星取り: 2026-11-26)
        T.check(CardDuel.valid(withBoss) && CardDuel.deckValues(withBoss)[2] == 5 && CardDuel.deckValues(fixed)[5] == 13, "ボスカード 1 枚の入れ替え・数字の引き継ぎ");
        List<CardData> twoBoss = new java.util.ArrayList<>(withBoss);
        twoBoss.set(3, knight);
        T.check(!CardDuel.valid(twoBoss), "ボスカード 2 枚が通る");
        List<CardData> extra = new java.util.ArrayList<>(fixed.subList(0, 5));
        extra.add(c(CardSuit.SPADE, 3));
        T.check(!CardDuel.valid(extra), "同じ数字の 2 枚が通る");
        // どのボスにも効果があり、地域ごとに 1 種(リーフェ = 倍取り・エルダ = 呼び戻し・カルム = 横取り・グラシエ = 守り・ノクト = 見通し・アシュヴェル = 逆転)
        for (String b : BossCards.ART) T.check(CardDuel.EFFECTS.containsKey(b), b + " の効果が無い");
        T.check(CardDuel.effect(king) == CardDuel.Effect.RECALL && CardDuel.effect(BossCards.create(BossCards.CHIEF)) == CardDuel.Effect.DOUBLE
                && CardDuel.effect(BossCards.create(BossCards.LION)) == CardDuel.Effect.STEAL && CardDuel.effect(BossCards.create(com.mmmo.loot.GlacieBossCards.APE)) == CardDuel.Effect.GUARD
                && CardDuel.effect(BossCards.create(BossCards.WHALE)) == CardDuel.Effect.FORESIGHT && CardDuel.effect(BossCards.create(BossCards.PHOENIX)) == CardDuel.Effect.REVERSE, "地域ごとの効果");
        CardDuel.Effect N = null;
        int[] zero = {0, 0};
        boolean[] fresh = {false, false};
        // ふつう: 大で 11 対 3 → 席 0 が星 2。次に決めるのは負けた席 1
        CardDuel.Outcome o = CardDuel.resolve(new int[] {11, 3}, new CardDuel.Effect[] {N, N}, true, 2, zero, 0, fresh);
        T.check(o.winner() == 0 && o.gain()[0] == 2 && o.carry() == 0 && o.declarer() == 1, "ふつうの勝ち");
        // 同じ数字: 星は持ち越し、決める人はそのまま
        o = CardDuel.resolve(new int[] {5, 5}, new CardDuel.Effect[] {N, N}, true, 3, zero, 1, fresh);
        T.check(o.winner() == -1 && o.carry() == 3 && o.declarer() == 1, "引き分けの持ち越し");
        // 倍取り・横取り・守り・逆転・見通し・呼び戻し
        T.check(CardDuel.resolve(new int[] {11, 3}, new CardDuel.Effect[] {CardDuel.Effect.DOUBLE, N}, true, 3, zero, 0, fresh).gain()[0] == 6, "倍取り");
        o = CardDuel.resolve(new int[] {11, 3}, new CardDuel.Effect[] {CardDuel.Effect.STEAL, N}, true, 1, new int[] {0, 4}, 0, fresh);
        T.check(o.gain()[0] == 2 && o.gain()[1] == -1, "横取り");
        T.check(CardDuel.resolve(new int[] {11, 3}, new CardDuel.Effect[] {CardDuel.Effect.STEAL, N}, true, 1, zero, 0, fresh).gain()[1] == 0, "星の無い相手から横取り");
        o = CardDuel.resolve(new int[] {11, 3}, new CardDuel.Effect[] {N, CardDuel.Effect.GUARD}, true, 3, zero, 0, fresh);
        T.check(o.winner() == 0 && o.gain()[0] == 0 && o.carry() == 3, "守り");
        T.check(CardDuel.resolve(new int[] {11, 3}, new CardDuel.Effect[] {N, CardDuel.Effect.REVERSE}, true, 1, zero, 0, fresh).winner() == 1, "逆転");
        T.check(CardDuel.resolve(new int[] {11, 3}, new CardDuel.Effect[] {CardDuel.Effect.REVERSE, CardDuel.Effect.REVERSE}, true, 1, zero, 0, fresh).winner() == 0, "逆転どうしは元どおり");
        T.check(CardDuel.resolve(new int[] {11, 3}, new CardDuel.Effect[] {CardDuel.Effect.FORESIGHT, N}, true, 1, zero, 0, fresh).declarer() == 0, "見通し");
        T.check(CardDuel.resolve(new int[] {3, 11}, new CardDuel.Effect[] {CardDuel.Effect.RECALL, N}, true, 1, zero, 0, fresh).recall()[0]
                && !CardDuel.resolve(new int[] {3, 11}, new CardDuel.Effect[] {CardDuel.Effect.RECALL, N}, true, 1, zero, 0, new boolean[] {true, false}).recall()[0], "呼び戻しは 1 回");
        // 終わり: 先に 7 つ、星の札が尽きたら多い方
        T.check(CardDuel.over(new int[] {7, 2}, 3) && !CardDuel.over(new int[] {6, 5}, 1) && CardDuel.over(new int[] {6, 5}, 0) && CardDuel.result(new int[] {4, 4}) == -1, "終わりの決まり");
        // 相手のボスカードを知らせる(入れていなければ知らせない)
        T.check(CardDuel.bossNotice(fixed) == null && CardDuel.bossNotice(withBoss) != null
                && CardDuel.bossNotice(CardTables.LOADER.get(com.mmmo.Mmmo.id("silvara")).cards()) != null, "ボスカードの知らせ");
        // 上手な NPC: 大きな星は一番強い札、小さな星は捨て札(読み外しが無い時)。大小は自分の強い札が上回る向き
        int[] hand = {1, 9, 13};
        CardDuel.Effect[] he = {N, N, N};
        Random r = new Random(5);
        int big = 0, small = 0;
        for (int k = 0; k < 400; k++) {
            if (CardDuel.choose(hand, he, true, 3, 2.0, 1.0, r) == 2) big++;
            if (CardDuel.choose(hand, he, true, 1, 2.0, 1.0, r) == 0) small++;
        }
        T.check(big > 250 && small > 250, "上手な NPC の札の選び方: " + big + " / " + small);
        T.check(CardDuel.declare(new int[] {13, 11}, new CardDuel.Effect[] {N, N}, new int[] {1, 3}, new CardDuel.Effect[] {N, N}, 1.0, new Random(1))
                && !CardDuel.declare(new int[] {1, 3}, new CardDuel.Effect[] {N, N}, new int[] {13, 11}, new CardDuel.Effect[] {N, N}, 1.0, new Random(1)), "上手な NPC の大小の決め方");
        for (CardTables.Table t : CardTables.ALL) {
            for (int col = 0; col < CardTables.COLS; col++) {
                for (int row = 0; row < CardTables.ROWS; row++) {
                    BlockPos p = CardTables.cell(t, col, row);
                    BlockState s = WorldShape.column(p.getX(), p.getZ())[p.getY() - WorldShape.MIN_Y];
                    T.check(s.is(ModBlocks.CARD_TABLE.get()) && s.getValue(CardTableBlock.PART) == col + row * CardTables.COLS && s.getValue(CardTableBlock.FACING) == t.facing(),
                            t.id() + " の卓 (" + col + ", " + row + "): " + s);
                }
            }
            BlockPos d = CardTables.dealerSpot(t);
            T.check(WorldShape.column(d.getX(), d.getZ())[d.getY() - WorldShape.MIN_Y].is(Blocks.RED_CARPET), t.id() + " の相手の立つ所に敷物が無い");
            T.check(CardDuel.valid(CardTables.LOADER.get(Mmmo.id(t.id())).cards()), t.id() + " の相手のデッキが決まりに合わない");
        }
        helper.succeed();
    }

    private static Vec3 at(CardTableEntity be, double x, double y) {
        Direction f = be.facing(), c = f.getCounterClockWise();
        BlockPos m = be.getBlockPos();
        return new Vec3(m.getX() + 0.5 + c.getStepX() * (x - 0.5) + f.getStepX() * (y - 0.5), m.getY() + CardTableBlock.TOP,
                m.getZ() + 0.5 + c.getStepZ() * (x - 0.5) + f.getStepZ() * (y - 0.5));
    }

    /** 卓の上で NPC と勝負: 掛け金を払い、札を押して出し、終われば勝ち負けで払い戻し、札は持ち主へ戻る。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void cardTableDuel(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(1, 1, 1));
        for (int col = 0; col < CardTables.COLS; col++)
            for (int row = 0; row < CardTables.ROWS; row++)
                level.setBlockAndUpdate(base.relative(Direction.NORTH.getCounterClockWise(), col).relative(Direction.NORTH, row),
                        ModBlocks.CARD_TABLE.get().defaultBlockState().setValue(CardTableBlock.FACING, Direction.NORTH).setValue(CardTableBlock.PART, col + row * CardTables.COLS));
        T.check(level.getBlockEntity(base) instanceof CardTableEntity, "卓の本体が無い");
        CardTableEntity be = (CardTableEntity) level.getBlockEntity(base);
        be.setTable("riefe");
        ServerPlayer p = T.fakePlayer(helper, "cards_a");
        CardTableEntity.TEST_PLAYERS.put(p.getUUID(), p);
        p.getInventory().clearContent();
        Vec3 seat = at(be, 1.5, -0.6);
        p.setPos(seat.x, base.getY(), seat.z);
        T.check(be.sideOf(p) == 0, "手前に立っても先手にならない");
        // 札を手に持って枠を押すと置ける
        List<CardData> deck = List.of(c(CardSuit.SPADE, 14), c(CardSuit.HEART, 3), c(CardSuit.CLUB, 5), c(CardSuit.DIAMOND, 9), c(CardSuit.HEART, 11), BossCards.create(BossCards.KING));
        for (int i = 0; i < 6; i++) {
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, CardItem.of(deck.get(i)));
            be.click(p, at(be, 0.25 + 0.5 * i, 0.3));
        }
        T.check(be.deck(0).size() == 6 && CardDuel.valid(be.deck(0)), "札が置けない: " + be.deck(0));
        // 掛け金が足りなければ始まらない
        long bet = be.def().bet();
        Money.set(p, bet - 1);
        be.click(p, at(be, 1.5, 1.0));
        T.check(be.phase() == CardTableEntity.BUILD, "掛け金が足りないのに始まった");
        // NPC とは 1 日 10 回まで(2026-11-26): 使い切ったら始まらない。数えるのは始めた時
        for (int i = 0; i < CardTableEntity.NPC_GAMES_PER_DAY; i++) CardTableEntity.countNpcGame(p);
        Money.set(p, bet);
        be.click(p, at(be, 1.5, 1.0));
        T.check(be.phase() == CardTableEntity.BUILD && Money.get(p) == bet && !CardTableEntity.npcGameLeft(p), "11 回目が始まった");
        p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).putInt("mmmo_card_npc_count", 0);
        be.click(p, at(be, 1.5, 1.0));
        T.check(CardTableEntity.npcGamesToday(p) == 1, "始めた時に数えない: " + CardTableEntity.npcGamesToday(p));
        T.check(be.phase() == CardTableEntity.PLAY && be.npcSide() == 1 && Money.get(p) == 0 && be.deck(1).size() == 6, "NPC との勝負が始まらない");
        // 星取り(2026-11-26): 6 枚全部が手札、星の札を 1 枚めくった
        T.check(be.hand(0).size() == CardDuel.DECK && be.hand(1).size() == CardDuel.DECK && be.star() >= 1 && be.starsLeft() == CardDuel.STARS.length - 1, "6 枚が手札にない・星をめくらない");
        // 出した札の番号は、めくるまで全員へ送る状態に入らない
        boolean declared = false;
        for (int round = 0; round < 6 && be.phase() != CardTableEntity.DONE; round++) {
            // 前のターンに負けたら、自分が大小を決める(真ん中の左 = 大)
            if (be.phase() == CardTableEntity.DECLARE) {
                T.check(be.declarer() == 0, "負けていないのに決める番");
                be.click(p, at(be, 1.0, 1.0));
                T.check(be.phase() == CardTableEntity.PLAY && be.high(), "左を押しても大にならない");
                declared = true;
            }
            T.check(be.getUpdateTag(level.registryAccess()).getCompound("side1").getInt("played") == -2, "NPC の出した札の番号が送られる");
            int slot = be.hand(0).get(0), inHand = be.hand(0).size(), before = be.stars(0) + be.stars(1), pot = be.pot();
            be.click(p, at(be, 0.25 + 0.5 * slot, 0.3));
            T.check(be.phase() == CardTableEntity.REVEAL, "両方出しても見せない");
            int gained = be.stars(0) + be.stars(1) - before;
            T.check(be.lastWinner() < 0 ? gained == 0 && be.carry() == pot : gained == pot, "星の数: " + gained + " / " + pot);
            be.tickForTest(CardTableEntity.REVEAL_TICKS);
            boolean recalled = slot == 5;   // 席 0 の 6 枚目は苔狼の王(呼び戻し: 手札へ戻る)
            if (be.phase() == CardTableEntity.PLAY || be.phase() == CardTableEntity.DECLARE)
                T.check(recalled ? be.hand(0).size() == inHand : be.hand(0).size() == inHand - 1 && be.discard(0).contains(slot), "出した札が捨て札にならない・呼び戻しで戻らない");
            if (be.lastWinner() == 0) T.check(be.declarer() == 1, "負けた NPC が決める番にならない");
        }
        T.check(be.phase() == CardTableEntity.DONE && be.result() >= -1, "終わらない");
        long paid = Money.get(p);
        T.check(be.result() == 0 ? paid == bet * 2 : be.result() < 0 ? paid == bet : paid == 0, "払い戻し: " + be.result() + " / " + paid);
        be.tickForTest(CardTableEntity.DONE_TICKS);
        T.check(be.phase() == CardTableEntity.BUILD && p.getInventory().countItem(ModItems.CARD.get()) == 6 && be.deck(1).isEmpty(), "札が戻らない");
        CardTableEntity.TEST_PLAYERS.remove(p.getUUID());
        helper.succeed();
    }

    /** ボスカードの絵(依頼者の指示 2026-11-21): 落ちるボスカードは全部、絵の並び(BossCards.ART)に入っていて、並びに同じボスが 2 度無い。 */
    @GameTest(template = "empty")
    public static void bossCardsHaveArt(GameTestHelper helper) {
        java.util.Set<String> all = new java.util.HashSet<>(com.mmmo.loot.BossCards.LINES.keySet());
        all.addAll(com.mmmo.loot.GlacieBossCards.LINES.keySet());
        for (String b : all) T.check(com.mmmo.loot.BossCards.ART.contains(b), b + " の絵が無い");
        T.check(new java.util.HashSet<>(com.mmmo.loot.BossCards.ART).size() == com.mmmo.loot.BossCards.ART.size(), "絵の並びに同じボスが 2 度");
        helper.succeed();
    }
}
