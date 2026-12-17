package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.loot.BossCards;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.OrchestraConductor;
import com.mmmo.mob.kinds.OrchestraMusician;
import com.mmmo.mob.kinds.OrchestraMusician.Part;
import com.mmmo.world.OrchestraNight;
import com.mmmo.world.WorldLayout;
import java.util.List;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 呪いの楽団(ノクトの墓の平原の夜の主)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class OrchestraGameTests {

    /** 指揮者の技 6 種 + 合図 + 咆哮、奏者の技 3 種 + 自分の大技、全部の時刻が表にある。カードの能力は攻撃と被ダメ軽減。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void orchestraMoves(GameTestHelper helper) {
        OrchestraConductor c = helper.spawnWithNoFreeWill(ModEntityTypes.ORCHESTRA_CONDUCTOR.get(), 4.5F, 2F, 4.5F);
        T.check(c.moveGoal().moves().size() == 8, "指揮者の技の数: " + c.moveGoal().moves().size());
        for (Move mv : c.moveGoal().moves()) T.check(MoveTimings.of(OrchestraConductor.ID, mv.anim(), null) != null, "指揮者の " + mv.id + " の時刻が表に無い");
        String[] own = {"shriek", "blast", "notes"};
        for (Part p : Part.values())
            for (String mv : new String[] {"slash", "lunge", "hook", own[p.ordinal()]})
                T.check(MoveTimings.of(p.id, mv, null) != null, p.id + " の " + mv + " の時刻が表に無い");
        T.check(BossCards.LINES.get(BossCards.ORCHESTRA) != null && BossCards.LINES.get(BossCards.ORCHESTRA).size() == 2, "カードの能力が無い");
        T.check(BossCards.orchestraMult(4) > 1F && BossCards.orchestraMult(3) == 1F && BossCards.orchestraMult(8) > 1F, "拍の頭の上乗せ");
        c.discard();
        helper.succeed();
    }

    /** 順番の判定・夜の出現・墓の平原の内外。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void orchestraRules(GameTestHelper helper) {
        List<Part> order = List.of(Part.HORN, Part.VIOLIN, Part.HARP);
        T.check(OrchestraConductor.inOrder(order, Set.of(), Part.HORN), "最初の奏者を倒すのが外れ");
        T.check(!OrchestraConductor.inOrder(order, Set.of(), Part.VIOLIN), "前の奏者が立っているのに順番どおり");
        T.check(OrchestraConductor.inOrder(order, Set.of(Part.HORN), Part.VIOLIN), "前が倒れているのに外れ");
        T.check(!OrchestraConductor.inOrder(order, Set.of(Part.VIOLIN), Part.HARP), "角笛が立っているのに竪琴が順番どおり");
        T.check(OrchestraNight.canAppear(true, 5, -1, false) && !OrchestraNight.canAppear(false, 5, -1, false) && !OrchestraNight.canAppear(true, 5, 5, false), "夜だけ・倒した夜は出ない");
        WorldLayout.Zone z = OrchestraNight.zone();
        T.check(z != null, "墓の平原の狩場が無い");
        T.check(OrchestraNight.inZone(z.x(), z.z()) && !OrchestraNight.inZone(z.x() + z.radius() + 5, z.z()), "墓の平原の内外");
        helper.succeed();
    }

    /** 指揮者と演奏していない奏者は傷を受けない。順に演奏し、順番どおりに 3 体倒すと奏者は消えて独奏(第二形態)になり、指揮者に傷が入る。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "moth_swarm")
    public static void orchestraInOrderToSolo(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "orchestra_hit");
        DamageSource src = helper.getLevel().damageSources().playerAttack(pl);
        OrchestraConductor c = helper.spawnWithNoFreeWill(ModEntityTypes.ORCHESTRA_CONDUCTOR.get(), 4.5F, 2F, 4.5F);
        c.spawnBand();
        T.check(c.band().size() == 3, "奏者の数: " + c.band().size());
        T.check(!c.hurt(src, 5F), "合奏の間の指揮者に傷が入る");
        T.check(!c.band().get(0).hurt(src, 5F), "合図の間の奏者に傷が入る");
        helper.runAfterDelay(OrchestraConductor.BEAT * 5, () -> {
            List<Part> order = List.copyOf(c.order());
            T.check(c.playingPart() == order.get(0), "最初の奏者が演奏しない: " + c.playingPart() + " / " + order);
            for (OrchestraMusician m : c.band()) T.check(m.playing() == (m.part() == order.get(0)), m.part() + " の演奏の印");
            T.check("conduct".equals(c.loopOverride()), "指揮の動きでない");
            T.check(c.defenseMult() == (order.get(0) == Part.HORN ? 1F - OrchestraConductor.HORN_CUT : 1F), "角笛の守り");
            for (int i = 0; i < 3; i++) {
                OrchestraMusician m = c.musician(order.get(i));
                T.check(m != null && m.playing(), order.get(i) + " が演奏していない");
                m.invulnerableTime = 0;
                T.check(m.hurt(src, m.getMaxHealth() * 100F), order.get(i) + " に傷が入らない");
                if (i < 2) {
                    T.check(m.fallen() && m.isAlive(), order.get(i) + " が倒れて残らない");
                    T.check(c.reviveAt() < 0, "順番どおりなのに蘇る");
                }
            }
            T.check(c.phase() == 2, "独奏にならない");
            T.check(c.band().isEmpty(), "奏者が消えない");
            T.check(c.loopOverride() == null && c.canAct(), "独奏で動かない");
            c.invulnerableTime = 0;
            T.check(c.hurt(src, 5F), "独奏の指揮者に傷が入らない");
            c.discard();
            helper.succeed();
        });
    }

    /** 最初の奏者を倒さずに番を終え、次の奏者を倒すと、少し後に倒れた奏者が満タンで蘇る。 */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "moth_swarm")
    public static void orchestraWrongOrderRevives(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "orchestra_wrong");
        DamageSource src = helper.getLevel().damageSources().playerAttack(pl);
        OrchestraConductor c = helper.spawnWithNoFreeWill(ModEntityTypes.ORCHESTRA_CONDUCTOR.get(), 4.5F, 2F, 4.5F);
        c.spawnBand();
        int second = OrchestraConductor.BEAT * 5 + OrchestraConductor.BEAT * OrchestraConductor.PLAY_BEATS + 4;
        helper.runAfterDelay(second, () -> {
            List<Part> order = List.copyOf(c.order());
            T.check(c.playingPart() == order.get(1), "二番目の奏者が演奏しない: " + c.playingPart() + " / " + order);
            OrchestraMusician first = c.musician(order.get(0)), m = c.musician(order.get(1));
            T.check(first != null && !first.fallen() && !first.playing(), "最初の奏者の状態");
            m.invulnerableTime = 0;
            m.hurt(src, m.getMaxHealth() * 100F);
            T.check(m.fallen(), "二番目が倒れない");
            T.check(c.reviveAt() >= 0, "順番を外したのに蘇りが決まらない");
            helper.runAfterDelay(OrchestraConductor.REVIVE_TICKS + 2, () -> {
                T.check(!m.fallen() && m.getHealth() >= m.getMaxHealth() - 1e-3F, "蘇らない");
                T.check(c.phase() == 1, "独奏になった");
                c.discard();
                helper.runAfterDelay(12, () -> {
                    T.check(m.isRemoved(), "指揮者が消えても奏者が残る");
                    helper.succeed();
                });
            });
        });
    }

    /** 点検(2026-11-26): 戦いの途中でサーバーを止めて入り直しても 2 体にならない(読み込まれた 1 体目を今のとして覚え、後から読み込まれた方は消す)。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void orchestraLoadedOnce(GameTestHelper helper) {
        com.mmmo.world.OrchestraNight.reset();
        WorldLayout.Zone z = com.mmmo.world.OrchestraNight.zone();
        java.util.UUID a = java.util.UUID.randomUUID(), b = java.util.UUID.randomUUID();
        T.check(com.mmmo.world.OrchestraNight.loaded(a, z.x(), z.z()), "1 体目が消えた");
        T.check(com.mmmo.world.OrchestraNight.loaded(a, z.x(), z.z()), "同じのが消えた");
        T.check(!com.mmmo.world.OrchestraNight.loaded(b, z.x(), z.z()), "2 体目が残った");
        T.check(com.mmmo.world.OrchestraNight.loaded(b, z.x() + z.radius() + 50, z.z()), "場所の外のが消えた");
        com.mmmo.world.OrchestraNight.reset();
        helper.succeed();
    }
}
