package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.BossCards;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.AshPage;
import com.mmmo.mob.kinds.AshPhoenix;
import com.mmmo.world.Continent;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 灰の不死鳥(灰都アシュヴェルの本島の焼けた記録庫の主)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AshPhoenixGameTests {

    /** 焼けた記録庫の祭壇: 本島の上・拠点と道から離れ・平らで、書見台の祭壇と柱がある。(捧げ物は 2026-11-28 に廃止)。 */
    @GameTest(template = "empty", timeoutTicks = 1200, batch = "moth_swarm")
    public static void archiveAltarIsBuilt(GameTestHelper helper) {
        EldaAltars.Altar a = EldaAltars.ARCHIVE;
        T.check(Continent.regionAt(a.x(), a.z()) == Continent.Region.ASHVEL, "記録庫が灰都の外");
        T.check(Math.hypot(a.x() - WorldShape.VOLCANO_X, a.z() - WorldShape.VOLCANO_Z) > WorldShape.VOLCANO_R + a.r(), "記録庫が火山に重なる");
        for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(a.x(), a.z()) > s.radius() + s.blend() + a.r() + 4, "記録庫が拠点 " + s.id() + " に近い");
        for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(a.x(), a.z()) > a.r() + 6, "記録庫が道に重なる");
        int f = EldaAltars.floorY(a);
        T.check(f > WorldShape.SEA + 1, "記録庫の床が水の高さ: " + f);
        // 祭壇の形は武器の建造物(2026-12-07)。建造物の確認は MonumentGameTests
        int[] bs = EldaAltars.bossSpot(a);
        T.check(WorldShape.open(bs[0], bs[1], bs[2]), "ボスの出る所に立てない");
        int bumps = 0;
        for (int dx = -10; dx <= 10; dx += 2) for (int dz = -8; dz <= 8; dz += 2) if (WorldShape.standY(a.x() + dx, a.z() + dz) != f + 1 && Math.abs(dx) + Math.abs(dz) > 3) bumps++;
        T.check(bumps <= 14, "記録庫の床が平らでない: " + bumps);
        helper.succeed();
    }

    /** 技 8 種 + 咆哮の時刻が表にある。カード。蘇る体力の計算。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void ashPhoenixRules(GameTestHelper helper) {
        AshPhoenix p = helper.spawnWithNoFreeWill(ModEntityTypes.ASH_PHOENIX.get(), 4.5F, 2F, 4.5F);
        T.check(p.moveGoal().moves().size() == 9, "技の数: " + p.moveGoal().moves().size());
        for (Move mv : p.moveGoal().moves()) T.check(MoveTimings.of(AshPhoenix.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        T.check(BossCards.LINES.get(BossCards.PHOENIX) != null && BossCards.LINES.get(BossCards.PHOENIX).size() == 2, "カードの能力が無い");
        T.check(BossCards.phoenixReady(100, null) && !BossCards.phoenixReady(100, 200L) && BossCards.phoenixReady(200, 200L), "立ち上がりの待ち");
        T.check(AshPhoenix.rebirthHealth(100F, 3) == 60F && AshPhoenix.rebirthHealth(100F, 9) == 100F, "蘇る体力");
        p.discard();
        helper.succeed();
    }

    /** 倒れると灰の山になって頁が 5 枚刺さり、傷を受けない。時間が来ると残った頁の分で蘇り(第二形態)、もう一度倒して頁を全部壊すと本当に倒れる。 */
    @GameTest(template = "empty", timeoutTicks = 800, batch = "moth_swarm")
    public static void ashPhoenixRebirthAndBurnOut(GameTestHelper helper) {
        // 頁は 3 ブロック離れて刺さる。試験の場が区画の端に来ても数えられるよう、まわりの区画を読み込んでから始める(2026-12-24)
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4));
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) helper.getLevel().setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, true);
        whenLoaded(helper, at, 0);
    }

    /** まわりの区画の実体が引けるようになってから始める(混んでいる時は 20 tick では足りなかった)。 */
    private static void whenLoaded(GameTestHelper helper, net.minecraft.core.BlockPos at, int waited) {
        boolean ok = true;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) ok &= helper.getLevel().isPositionEntityTicking(at.offset(dx * 16, 0, dz * 16));
        if (ok || waited > 400) rebirthAndBurnOut(helper);
        else helper.runAfterDelay(5, () -> whenLoaded(helper, at, waited + 5));
    }

    private static void rebirthAndBurnOut(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "phoenix_hit");
        DamageSource src = helper.getLevel().damageSources().playerAttack(pl);
        AshPhoenix p = helper.spawnWithNoFreeWill(ModEntityTypes.ASH_PHOENIX.get(), 4.5F, 2F, 4.5F);
        p.hurt(src, p.getMaxHealth() * 10F);
        T.check(p.isAlive() && p.ashen(), "灰の山にならない");
        List<AshPage> pages = p.pages();
        T.check(pages.size() == AshPhoenix.PAGES, "頁の数: " + pages.size());
        p.invulnerableTime = 0;
        T.check(!p.hurt(src, 5F), "灰の山に傷が入る");
        // 2 枚壊して時間を進めると、3 枚分(60%)で蘇る
        pages.get(0).hurt(src, 1e6F);
        pages.get(1).hurt(src, 1e6F);
        T.check(pages.get(0).isRemoved() && pages.get(1).isRemoved(), "頁が壊れない");
        p.rebirthNowForTest();
        helper.runAfterDelay(2, () -> {
            T.check(!p.ashen(), "蘇らない");
            T.check(Math.abs(p.getHealth() - p.getMaxHealth() * AshPhoenix.PAGE_HP * 3) < 1F, "蘇った体力: " + p.getHealth());
            T.check(p.phase() == 2, "蘇って第二形態にならない");
            T.check(pages.get(2).isRemoved(), "蘇った後に頁が残る");
            p.invulnerableTime = 0;
            p.hurt(src, p.getMaxHealth() * 10F);
            T.check(p.ashen(), "二度目に灰の山にならない");
            for (AshPage pg : p.pages()) pg.hurt(src, 1e6F);
            helper.runAfterDelay(3, () -> {
                T.check(!p.isAlive(), "頁を全部壊しても倒れない");
                helper.succeed();
            });
        });
    }
}
