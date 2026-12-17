package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.balance.CardSuit;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.loot.BossCards;
import com.mmmo.loot.CardData;
import com.mmmo.loot.Cards;
import com.mmmo.loot.Hand;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.Telegraphs;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.mob.kinds.HollowKnight;
import com.mmmo.mob.kinds.MossWolfKing;
import com.mmmo.mob.kinds.WalkingAncient;
import com.mmmo.world.Altars;
import com.mmmo.world.EldaAltars;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ボス祭壇の主 3 体(P4): 技と時刻・第二形態・弱点・受け流し・予兆と当たり・呼び出し・ボスカード。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BossAltarGameTests {

    /** 技の数(咆哮込み)と、全部の技の時刻が表にあること。体力が半分を切ると第二形態で速くなる。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void altarBossesPhaseChange(GameTestHelper helper) {
        Map<EntityType<? extends AltarBoss>, Integer> moves = Map.of(
                ModEntityTypes.MOSS_WOLF_KING.get(), 9, ModEntityTypes.WALKING_ANCIENT.get(), 11, ModEntityTypes.HOLLOW_KNIGHT.get(), 9);
        Map<AltarBoss, Double> base = new java.util.HashMap<>();
        float x = 2.5F;
        for (var e : moves.entrySet()) {
            AltarBoss b = helper.spawnWithNoFreeWill(e.getKey(), x, 2F, 4.5F);
            x += 3F;
            b.applyStats(true);
            T.check(b.moveGoal().moves().size() == e.getValue(), b.kindId() + " の技の数: " + b.moveGoal().moves().size());
            for (Move m : b.moveGoal().moves()) T.check(MoveTimings.of(b.kindId(), m.anim(), null) != null, b.kindId() + " の " + m.id + " の時刻が表に無い");
            T.check(b.phase() == 1, b.kindId() + " が初めから第二形態");
            base.put(b, b.getAttributeValue(Attributes.MOVEMENT_SPEED));
            b.setHealth(b.getMaxHealth() * 0.45F);
        }
        helper.runAfterDelay(3, () -> {
            for (var e : base.entrySet()) {
                AltarBoss b = e.getKey();
                T.check(b.phase() == 2, b.kindId() + " が半分を切っても第二形態にならない");
                T.check(b.getAttributeValue(Attributes.MOVEMENT_SPEED) > e.getValue() * 1.1, b.kindId() + " の第二形態の速さ");
                b.discard();
            }
            helper.succeed();
        });
    }

    /** 弱点: 王 = むき出しの正面 1.8 倍、古樹 = 背中 1.3 倍・むき出し 2.2 倍、騎士 = 正面 1.3 倍・むき出し 2.0 倍(崩れの倍率に乗る)。 */
    @GameTest(template = "empty")
    public static void altarBossWeakness(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "altar_boss");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        MossWolfKing king = helper.spawnWithNoFreeWill(ModEntityTypes.MOSS_WOLF_KING.get(), 4.5F, 2F, 4.5F);
        king.setMobLevel(40);
        front(p, king, 1);
        T.near(loss(king, src, 4F), 4F, 1e-3, "王の正面");
        king.breakStance(null);
        T.near(loss(king, src, 4F), 4F * (MossWolfKing.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "王のむき出しの正面");
        front(p, king, -1);
        T.near(loss(king, src, 4F), 4F * MmmoMob.BREAK_DAMAGE_MULT, 1e-3, "王の崩れの間の背中");
        king.discard();

        WalkingAncient tree = helper.spawnWithNoFreeWill(ModEntityTypes.WALKING_ANCIENT.get(), 4.5F, 2F, 4.5F);
        tree.setMobLevel(40);
        front(p, tree, 1);
        T.near(loss(tree, src, 4F), 4F, 1e-3, "古樹の正面");
        front(p, tree, -1);
        T.near(loss(tree, src, 4F), 4F * WalkingAncient.BACK_MULT, 1e-3, "古樹の背中");
        tree.breakStance(null);
        T.near(loss(tree, src, 4F), 4F * (WalkingAncient.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "古樹のむき出しの背中");
        tree.discard();

        HollowKnight knight = helper.spawnWithNoFreeWill(ModEntityTypes.HOLLOW_KNIGHT.get(), 4.5F, 2F, 4.5F);
        knight.setMobLevel(40);
        front(p, knight, -1);
        T.near(loss(knight, src, 4F), 4F, 1e-3, "騎士の背中");
        front(p, knight, 1);
        T.near(loss(knight, src, 4F), 4F * HollowKnight.FRONT_MULT, 1e-3, "騎士の正面");
        knight.breakStance(null);
        T.near(loss(knight, src, 4F), 4F * (HollowKnight.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "騎士のむき出しの正面");
        knight.discard();
        helper.succeed();
    }

    private static void front(ServerPlayer p, MmmoMob m, int sign) {
        Vec3 f = Vec3.directionFromRotation(0F, m.yBodyRot).scale(4 * sign);
        p.moveTo(m.getX() + f.x, m.getY(), m.getZ() + f.z);
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }

    /** 騎士の受け流し: 構えの間に正面からスキル以外で打つと、傷を受けずに斬り返す。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void knightRiposte(GameTestHelper helper) {
        HollowKnight k = helper.spawn(ModEntityTypes.HOLLOW_KNIGHT.get(), 2.5F, 2F, 2.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 2.5F, 2F, 4.5F);
        k.setMobLevel(20);
        k.setHealth(k.getMaxHealth() * 0.9F);
        helper.runAfterDelay(2, () -> {
            k.forceTarget(foe);
            T.check(k.moveGoal().force("parry"), "受け流しが無い");
        });
        boolean[] done = {false};
        helper.succeedWhen(() -> {
            if (!done[0]) {
                if (!k.parrying()) throw new GameTestAssertException("まだ受け流しの構えでない");
                done[0] = true;
                foe.moveTo(k.getX() + Vec3.directionFromRotation(0F, k.yBodyRot).x * 2, k.getY(), k.getZ() + Vec3.directionFromRotation(0F, k.yBodyRot).z * 2);
                float kh = k.getHealth(), fh = foe.getHealth();
                k.invulnerableTime = 0;
                k.hurt(helper.getLevel().damageSources().mobAttack(foe), 6F);
                T.check(k.getHealth() >= kh, "受け流しの間に傷を受けた");
                T.check(foe.getHealth() < fh, "斬り返しが当たらない");
            }
            k.discard();
        });
    }

    /** 古樹の踏み鳴らし: 体の周りの円を溜めの長さだけ見せ、埋まり切った時にその円の中の相手だけを打つ。 */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void ancientStompTelegraph(GameTestHelper helper) {
        WalkingAncient s = helper.spawn(ModEntityTypes.WALKING_ANCIENT.get(), 3.5F, 2F, 3.5F);
        IronGolem in = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 7.5F);
        s.setMobLevel(17);
        Telegraphs.last = null;
        helper.runAfterDelay(2, () -> {
            s.forceTarget(in);
            T.check(s.moveGoal().force("stomp"), "踏み鳴らしが無い");
        });
        float[] hp = {-1F};
        long[] shownAt = {0};
        int[] windup = {0};
        helper.succeedWhen(() -> {
            if (hp[0] < 0 && Telegraphs.last != null && Telegraphs.last.owner() == s.getId()
                    && Telegraphs.last.area().shape() == Area.Shape.CIRCLE && Math.abs(Telegraphs.last.area().a() - WalkingAncient.STOMP_R) < 1e-4) {
                Area a = Telegraphs.last.area();
                T.check(Telegraphs.last.ticks() == MoveTimings.of(WalkingAncient.ID, "stomp", null).windup(), "予兆の長さ: " + Telegraphs.last.ticks());
                T.check(a.contains(in.position(), 0) && !a.contains(s.position().add(WalkingAncient.STOMP_R + 1, 0, 0), 0), "円の形: " + a);
                hp[0] = in.getHealth();
                shownAt[0] = helper.getTick();
                windup[0] = Telegraphs.last.ticks();
            }
            if (hp[0] < 0) throw new GameTestAssertException("まだ踏み鳴らしの予兆が出ない");
            if (in.getHealth() >= hp[0]) throw new GameTestAssertException("まだ円の中の相手に当たっていない");
            T.between(helper.getTick() - shownAt[0], windup[0] - 2, windup[0] + 2, "予兆から当たりまでの tick");
            s.discard();
        });
    }

    /** 古樹の蔓の鞭(自然魔法): 前の直線の中の相手を打ち、足を絡める(鈍化)。 */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void ancientVineLashBinds(GameTestHelper helper) {
        WalkingAncient s = helper.spawn(ModEntityTypes.WALKING_ANCIENT.get(), 3.5F, 2F, 2.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 9.5F);
        s.setMobLevel(17);
        helper.runAfterDelay(2, () -> {
            s.forceTarget(foe);
            T.check(s.moveGoal().force("vine_lash"), "蔓の鞭が無い");
        });
        helper.succeedWhen(() -> {
            if (!foe.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN)) throw new GameTestAssertException("まだ蔓が絡まない");
            T.check(foe.getHealth() < foe.getMaxHealth(), "蔓の鞭の傷が無い");
            s.discard();
        });
    }

    /** 祭壇の近くで呼ぶと主がボスの出る所に現れる。1つの祭壇に 1 体だけ。離れていると呼べない。 */
    @GameTest(template = "empty", timeoutTicks = 2400)   // 遠くの祭壇の地形の生成を待つ(重い時は 30 秒で足りなかった: 2026-11-21)
    public static void altarSummonsOnce(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        ServerPlayer p = T.fakePlayer(helper, "altar_summon");
        Altars.reset();
        for (EldaAltars.Altar a : EldaAltars.ALL) {
            int[] bs = EldaAltars.bossSpot(a);
            net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
            lv.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        }
        // 区画の実体が動き出すまで待つ(試験の場所から遠く、区画を作るのに時間が掛かる)
        helper.succeedWhen(() -> {
            for (EldaAltars.Altar a : EldaAltars.ALL) {
                int[] bs = EldaAltars.bossSpot(a);
                if (!lv.isPositionEntityTicking(new net.minecraft.core.BlockPos(bs[0], bs[1], bs[2]))) throw new GameTestAssertException(a.id() + " の区画を読み込み中");
            }
            for (EldaAltars.Altar a : EldaAltars.ALL) {
                int[] al = EldaAltars.altar(a), bs = EldaAltars.bossSpot(a);
                p.moveTo(al[0] + 0.5 + 20, al[1], al[2] + 0.5);
                T.check(Altars.summon(lv, p, a) == Altars.Result.FAR, a.id() + " を離れた所から呼べた");
                p.moveTo(al[0] + 0.5, al[1], al[2] + 2.5);
                Altars.Result r = Altars.summon(lv, p, a);
                T.check(r == Altars.Result.OK, a.id() + " で呼べない: " + r);
                AltarBoss b = Altars.bossOf(lv, a);
                T.check(b != null && b.kindId().equals(a.boss()) && a.id().equals(b.altar()), a.id() + " の主が違う: " + b);
                T.check(b.blockPosition().getX() == bs[0] && b.blockPosition().getZ() == bs[2], a.id() + " の主の場所: " + b.blockPosition());
                T.check(Altars.summon(lv, p, a) == Altars.Result.BUSY, a.id() + " で 2 体目を呼べた");
                b.discard();
                net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
                lv.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
            }
            Altars.reset();
        });
    }

    /** ボスカード: ジョーカーで役に入らない、決まった 2 行と元のボス。 */
    @GameTest(template = "empty")
    public static void bossCardsStayOutOfHands(GameTestHelper helper) {
        for (String boss : List.of(BossCards.KING, BossCards.ANCIENT, BossCards.KNIGHT)) {
            CardData c = BossCards.create(boss);
            T.check(c.joker() && c.boss().equals(boss) && c.lines().equals(BossCards.LINES.get(boss)), boss + " のカード: " + c);
            T.check(BossCards.of(List.of(c)).equals(java.util.Set.of(boss)), boss + " を数えない");
        }
        CardData five = CardData.of(CardSuit.SPADE, 5, List.of(CardStat.ATTACK), 0F, "");
        CardData fiveH = CardData.of(CardSuit.HEART, 5, List.of(CardStat.HP), 0F, "");
        var a = Cards.compute(com.mmmo.core.balance.Baseline.data(), List.of(five, fiveH, BossCards.create(BossCards.KNIGHT)));
        T.check(a.hand() == Hand.ONE_PAIR, "ボスカードで役が変わった: " + a.hand());
        T.check(a.stat(CardStat.CRIT_DAMAGE) > 0, "ボスカードの行が効かない");
        T.check(BossCards.of(List.of(five)).isEmpty(), "普通のカードをボスカードに数えた");
        helper.succeed();
    }
}
