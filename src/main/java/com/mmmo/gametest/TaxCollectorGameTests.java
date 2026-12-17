package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.loot.BossCards;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.TaxCollector;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 天秤の徴税人(カルムの沈んだ徴税の中庭の主)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TaxCollectorGameTests {

    /** 技 9 種 + 咆哮、全部の時刻が表にある。カードは体力と攻撃、固有の上乗せは上限まで。 */
    @GameTest(template = "empty", batch = "tax_collector")
    public static void taxCollectorMoves(GameTestHelper helper) {
        TaxCollector m = helper.spawnWithNoFreeWill(ModEntityTypes.TAX_COLLECTOR.get(), 4.5F, 2F, 4.5F);
        m.applyStats(true);
        T.check(m.moveGoal().moves().size() == 10, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(TaxCollector.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        T.check(BossCards.LINES.get(BossCards.TAX) != null && BossCards.LINES.get(BossCards.TAX).size() == 2, "カードの能力が無い");
        T.near(BossCards.taxDue(0F, 10F, 100F), 5F, 1e-6, "上乗せ");
        T.near(BossCards.taxDue(40F, 40F, 100F), 50F, 1e-6, "上乗せの上限");
        m.discard();
        helper.succeed();
    }

    /** プレイヤーの傷の 3 割は左の皿へ(本体に入らない)。左が TIP 重くなると返金: 溜まった税が一度に入って崩れる。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "tax_collector")
    public static void taxCollectorRefund(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "tax_hit");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        TaxCollector m = helper.spawnWithNoFreeWill(ModEntityTypes.TAX_COLLECTOR.get(), 4.5F, 2F, 4.5F);
        m.setMobLevel(60);
        m.applyStats(true);
        float max = m.getMaxHealth();
        T.near(loss(m, src, 10F), 10F * (1 - TaxCollector.TAX_RATE), 1e-3, "税を引いた傷");
        T.near(m.leftPan(), 10F * TaxCollector.TAX_RATE / max, 1e-6, "左の皿");
        T.check(!m.isBroken(), "少しで崩れた");
        float before = m.getHealth();
        m.setPans(TaxCollector.TIP - 0.001F, 0F);
        float big = max * 0.01F / TaxCollector.TAX_RATE;
        m.invulnerableTime = 0;
        m.hurt(src, big);
        float expectLoss = big * (1 - TaxCollector.TAX_RATE) + (TaxCollector.TIP - 0.001F) * max + big * TaxCollector.TAX_RATE;
        T.near(before - m.getHealth(), expectLoss, max * 0.002, "返金の傷");
        T.check(m.isBroken() && m.leftPan() == 0F && m.rightPan() == 0F, "返金で崩れない・皿が空にならない");
        m.discard();
        helper.succeed();
    }

    /** 右の皿が TIP 重くなると取り立てを構える。倍率は差で重くなり、上限まで。傾きは −1〜1。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "tax_collector")
    public static void taxCollectorCollects(GameTestHelper helper) {
        TaxCollector m = helper.spawnWithNoFreeWill(ModEntityTypes.TAX_COLLECTOR.get(), 4.5F, 2F, 4.5F);
        m.applyStats(true);
        // 当てた傷の割合 × RIGHT_W が右の皿へ(偽のプレイヤーは傷を受けないので、載せる所を直に呼ぶ)
        m.charge(20F * TaxCollector.TIP / TaxCollector.RIGHT_W + 1F, 20F);
        T.check(m.rightPan() >= TaxCollector.TIP && m.collectPending(), "取り立てを構えない: " + m.rightPan());
        T.near(TaxCollector.collectMult(0F, 0.05F), TaxCollector.COLLECT_BASE + 0.05F * TaxCollector.COLLECT_PER, 1e-5, "取り立ての倍率");
        T.near(TaxCollector.collectMult(0F, 1F), TaxCollector.COLLECT_MAX, 1e-6, "取り立ての上限");
        T.near(TaxCollector.tiltOf(0F, 1F), 1F, 1e-6, "傾き(右)");
        T.near(TaxCollector.tiltOf(1F, 0F), -1F, 1e-6, "傾き(左)");
        m.discard();
        helper.succeed();
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }
}
