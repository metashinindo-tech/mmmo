package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.loot.BossCards;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.ShadowPuppet;
import com.mmmo.world.Candlestand;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 影絵(エルダの神殿・影の間の中ボス)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ShadowPuppetGameTests {

    /** 技 6 種 + 咆哮、全部の時刻が表にある。カードは攻撃と速さ、固有は暗い所で +10%。 */
    @GameTest(template = "empty", batch = "shadow_puppet")
    public static void shadowPuppetMoves(GameTestHelper helper) {
        ShadowPuppet m = helper.spawnWithNoFreeWill(ModEntityTypes.SHADOW_PUPPET.get(), 4.5F, 2F, 4.5F);
        m.applyStats(true);
        T.check(m.moveGoal().moves().size() == 7, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(ShadowPuppet.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        T.check(BossCards.LINES.get(BossCards.SHADOW) != null && BossCards.LINES.get(BossCards.SHADOW).size() == 2, "カードの能力が無い");
        T.near(BossCards.shadowMult(3), 1 + BossCards.SHADOW_BONUS, 1e-6, "暗い所の倍率");
        T.near(BossCards.shadowMult(12), 1F, 1e-6, "明るい所の倍率");
        m.discard();
        helper.succeed();
    }

    /** 光の外では打てない(すり抜ける)。光を当てると EXPOSE_TICKS の間だけ打てる。火の傷は光として当たり、傷も入る。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "shadow_puppet")
    public static void shadowPuppetOnlyHittableInLight(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "shadow_hit");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        ShadowPuppet m = helper.spawnWithNoFreeWill(ModEntityTypes.SHADOW_PUPPET.get(), 4.5F, 2F, 4.5F);
        m.setMobLevel(30);
        helper.runAfterDelay(2, () -> {
            T.check(m.candles().size() == 6, "燭台の数: " + m.candles().size());
            T.check(!m.exposed(), "燭台から離れているのに打てる");
            T.check(loss(m, src, 4F) == 0F, "影に傷が入る");
            m.expose();
            T.check(loss(m, src, 4F) > 0F, "光の中で傷が入らない");
            T.check(ShadowPuppet.holdsLight(withItem(p, new ItemStack(Items.TORCH))) && !ShadowPuppet.holdsLight(withItem(p, ItemStack.EMPTY)), "松明を灯りと見ない");
        });
        helper.runAfterDelay(4 + ShadowPuppet.EXPOSE_TICKS, () -> {
            T.check(!m.exposed(), "光が切れても打てる");
            T.check(loss(m, src, 4F) == 0F, "光が切れても傷が入る");
            T.check(loss(m, helper.getLevel().damageSources().onFire(), 4F) > 0F && m.exposed(), "火の傷が光にならない");
            m.discard();
            helper.succeed();
        });
    }

    /** 灯った燭台の近くに来ると光が当たる。吹き消すと暗い割合が上がり、速くなる。右クリックで灯し直せる。 */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "shadow_puppet")
    public static void shadowPuppetCandles(GameTestHelper helper) {
        ShadowPuppet m = helper.spawnWithNoFreeWill(ModEntityTypes.SHADOW_PUPPET.get(), 4.5F, 2F, 4.5F);
        helper.runAfterDelay(2, () -> {
            List<Candlestand> cs = m.candles();
            T.check(cs.size() == 6 && cs.stream().allMatch(Candlestand::lit), "燭台が灯っていない");
            T.near(m.darkness(), 0.0, 1e-6, "暗さ(全部灯る)");
            double base = m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            for (int i = 0; i < 3; i++) T.check(cs.get(i).extinguish(), "吹き消せない");
            T.near(m.darkness(), 0.5, 1e-6, "暗さ(半分)");
            helper.runAfterDelay(2, () -> {
                T.check(m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) > base, "暗いのに速くならない");
                T.check(cs.get(0).light() && cs.get(0).lit(), "灯し直せない");
                Candlestand c = cs.get(3);
                c.moveTo(m.getX() + 1, m.getY(), m.getZ());
            });
            helper.runAfterDelay(5, () -> {
                T.check(m.exposed(), "燭台の光の中なのに打てない");
                m.discard();
            });
            helper.runAfterDelay(5 + com.mmmo.world.Candlestand.ORPHAN_TICKS + 5, () -> {
                T.check(cs.stream().noneMatch(Candlestand::isAlive), "影絵が消えても燭台が残る");
                helper.succeed();
            });
        });
    }

    /** 影の間の外へは出ない(部屋の広さに留まる)。壁に貼り付くと、部屋の真ん中を向いて動かない。 */
    @GameTest(template = "empty_wide", timeoutTicks = 100, batch = "shadow_puppet")
    public static void shadowPuppetStaysInRoom(GameTestHelper helper) {
        // 広い区画(40×40)の中で部屋の外へ動かす(前は 14 の区画から 30 ブロック外へ出していて、区画の状態で結果が変わっていた: 2026-11-21)
        ShadowPuppet m = helper.spawnWithNoFreeWill(ModEntityTypes.SHADOW_PUPPET.get(), 4.5F, 2F, 4.5F);
        helper.runAfterDelay(2, () -> {
            var c = m.roomCenter();
            T.check(c != null, "部屋が決まらない");
            m.setPos(c.x + OUT_DX, m.getY(), c.z);
            backInRoom(helper, m, c, RETURN_TICKS, () -> stayCheck(helper, m, c));
        });
    }

    /** 部屋の外へ動かす距離(部屋の半分の幅 FREE_HW より外、広い区画の中)と、戻るまで待つ長さ(tick)。 */
    private static final double OUT_DX = 20;
    private static final int RETURN_TICKS = 20;

    /** left tick の内に部屋へ戻ったら then。戻らなければ落とす。 */
    private static void backInRoom(GameTestHelper helper, ShadowPuppet m, net.minecraft.world.phys.Vec3 c, int left, Runnable then) {
        if (m.getX() <= c.x + ShadowPuppet.FREE_HW) then.run();
        else if (left <= 0) throw new net.minecraft.gametest.framework.GameTestAssertException("部屋の外へ出た: " + (m.getX() - c.x) + "(消えた: " + m.getRemovalReason()
                + "・動ける区画: " + helper.getLevel().isPositionEntityTicking(m.blockPosition()) + ")");
        else helper.runAfterDelay(1, () -> backInRoom(helper, m, c, left - 1, then));
    }

    private static void stayCheck(GameTestHelper helper, ShadowPuppet m, net.minecraft.world.phys.Vec3 c) {
        T.check(m.getX() <= c.x + ShadowPuppet.FREE_HW, "部屋の外へ出た: " + (m.getX() - c.x));
        m.toWall();
        double x = m.getX(), z = m.getZ();
        helper.runAfterDelay(5, () -> {
            T.check(m.onWall() && Math.abs(m.getX() - x) < 0.05 && Math.abs(m.getZ() - z) < 0.05, "壁で動いた");
            m.discard();
            helper.succeed();
        });
    }

    private static ServerPlayer withItem(ServerPlayer p, ItemStack s) {
        p.setItemInHand(InteractionHand.MAIN_HAND, s);
        return p;
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }
}
