package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.loot.BossCards;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.mob.kinds.HornedBoarLord;
import com.mmmo.mob.kinds.MeadowSlimeLord;
import com.mmmo.mob.kinds.PlainsWolfLord;
import com.mmmo.world.Altars;
import com.mmmo.world.Continent;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.GoblinFortLayout;
import com.mmmo.world.LeafeAltars;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** リーフェのボス祭壇 3(P4)と主 3 体: 場所・形・呼び出し・技と時刻・第二形態・赤いエリア・ボスカード。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class LeafeAltarGameTests {

    /** リーフェの中で、拠点・道・地下砦から離れている。床に立てて、祭壇の印のブロックがある。 */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void leafeAltarsAreBuilt(GameTestHelper helper) {
        render();
        T.check(LeafeAltars.ALL.size() == 3, "祭壇の数");
        for (EldaAltars.Altar a : LeafeAltars.ALL) {
            T.check(Continent.regionAt(a.x(), a.z()) == Continent.Region.RIEFE, a.id() + " がリーフェの外");
            for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(a.x(), a.z()) > s.radius() + s.blend() + a.r(), a.id() + " が拠点 " + s.id() + " に近い");
            for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(a.x(), a.z()) > a.r() + r.half() + 1, a.id() + " が道に重なる: " + r);
            T.check(!GoblinFortLayout.covers(a.x(), a.z()) && !GoblinFortLayout.covers(a.x() + a.r(), a.z()) && !GoblinFortLayout.covers(a.x() - a.r(), a.z()), a.id() + " が地下砦に重なる");
            int f = LeafeAltars.floorY(a);
            int[] al = LeafeAltars.altar(a), bs = LeafeAltars.bossSpot(a);
            T.check(WorldShape.open(bs[0], bs[1], bs[2]), a.id() + " のボスの所に立てない: " + WorldShape.standY(bs[0], bs[2]) + " / " + bs[1]);
            T.check(WorldShape.open(al[0], al[1], al[2] - 2), a.id() + " の祭壇の前に立てない");
            for (int[] p : new int[][] {{0, 0}, {8, 0}, {-8, 0}, {0, 8}, {0, -8}})
                T.check(WorldShape.open(a.x() + p[0], f + 1, a.z() + p[1]), a.id() + " の床に立てない: " + p[0] + "," + p[1]);
        }
        // 祭壇の形は武器の建造物(2026-12-07)。建造物の確認は MonumentGameTests
        helper.succeed();
    }

    /** 主 3 体: 技の数(咆哮込み)と時刻の表、体力が半分を切ると第二形態で速くなる、ボスカードがある。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "leafe_bosses")
    public static void leafeAltarBossesPhaseChange(GameTestHelper helper) {
        List<AltarBoss> bosses = List.of(helper.spawnWithNoFreeWill(ModEntityTypes.PLAINS_WOLF_LORD.get(), 2.5F, 2F, 4.5F),
                helper.spawnWithNoFreeWill(ModEntityTypes.HORNED_BOAR_LORD.get(), 6.5F, 2F, 4.5F),
                helper.spawnWithNoFreeWill(ModEntityTypes.MEADOW_SLIME_LORD.get(), 10.5F, 2F, 4.5F));
        double[] base = new double[3];
        for (int i = 0; i < 3; i++) {
            AltarBoss b = bosses.get(i);
            b.applyStats(true);
            T.check(b.moveGoal().moves().size() == 9, b.kindId() + " の技の数: " + b.moveGoal().moves().size());
            for (Move m : b.moveGoal().moves()) T.check(MoveTimings.of(b.kindId(), m.anim(), null) != null, b.kindId() + " の " + m.id + " の時刻が表に無い");
            var c = BossCards.create(b.kindId());
            T.check(c.joker() && c.lines().size() == 2, b.kindId() + " のカード: " + c);
            base[i] = b.getAttributeValue(Attributes.MOVEMENT_SPEED);
            b.setHealth(b.getMaxHealth() * 0.45F);
        }
        helper.runAfterDelay(3, () -> {
            for (int i = 0; i < 3; i++) {
                AltarBoss b = bosses.get(i);
                T.check(b.phase() == 2, b.kindId() + " が半分を切っても第二形態にならない");
                T.check(b.getAttributeValue(Attributes.MOVEMENT_SPEED) > base[i] * 1.1, b.kindId() + " の第二形態の速さ");
                b.discard();
            }
            helper.succeed();
        });
    }

    /** 第二形態の大技の赤いエリア: 狼の主の風の刃 = 直線 3 本、猪の主の地割れ = 前へ並ぶ円 3 つ、スライムの主の連続の跳ね = 相手へ並ぶ円 3 つ。 */
    @GameTest(template = "empty_wide", timeoutTicks = 300, batch = "leafe_bosses")   // ボスを x 22.5 に置く(14 の区画の外になっていた: 2026-11-21)
    public static void leafeAltarBossRedAreas(GameTestHelper helper) {
        PlainsWolfLord w = helper.spawn(ModEntityTypes.PLAINS_WOLF_LORD.get(), 2.5F, 2F, 2.5F);
        HornedBoarLord b = helper.spawn(ModEntityTypes.HORNED_BOAR_LORD.get(), 12.5F, 2F, 2.5F);
        MeadowSlimeLord s = helper.spawn(ModEntityTypes.MEADOW_SLIME_LORD.get(), 22.5F, 2F, 2.5F);
        IronGolem f1 = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 2.5F, 2F, 9.5F), f2 = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 12.5F, 2F, 9.5F),
                f3 = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 22.5F, 2F, 12.5F);
        String[] moves = {"gale", "uproot", "hops"};
        List<AltarBoss> bs = List.of(w, b, s);
        List<IronGolem> fs = List.of(f1, f2, f3);
        helper.runAfterDelay(2, () -> {
            for (int i = 0; i < 3; i++) {
                bs.get(i).setMobLevel(6);
                bs.get(i).forceTarget(fs.get(i));
                bs.get(i).enterPhase2();
                T.check(bs.get(i).moveGoal().force(moves[i]), bs.get(i).kindId() + " に " + moves[i] + " が無い");
            }
        });
        boolean[] seen = new boolean[3];
        helper.succeedWhen(() -> {
            for (int i = 0; i < 3; i++) {
                AltarBoss x = bs.get(i);
                if (seen[i] || x.moveGoal().current() == null || !moves[i].equals(x.moveGoal().current().id) || x.areas().size() < 3) continue;
                seen[i] = true;
                if (x == w) {
                    for (Area a : w.areas()) T.check(a.shape() == Area.Shape.LINE && Math.abs(a.a() - PlainsWolfLord.GALE_LEN) < 1e-3, "風の刃の直線: " + a);
                    T.check(Math.abs(w.areas().get(0).yaw() - w.areas().get(2).yaw()) > 40, "風の刃が扇に広がらない");
                } else if (x == b) {
                    for (Area a : b.areas()) T.check(a.shape() == Area.Shape.CIRCLE && Math.abs(a.a() - HornedBoarLord.SPIKE_R) < 1e-3, "地割れの円: " + a);
                    T.check(b.areas().get(2).origin().distanceTo(b.areas().get(0).origin()) > HornedBoarLord.SPIKE_STEP * 1.9, "地割れが前へ並ばない");
                } else {
                    for (Area a : s.areas()) T.check(a.shape() == Area.Shape.CIRCLE && Math.abs(a.a() - MeadowSlimeLord.HOP_R) < 1e-3, "跳ねの円: " + a);
                }
            }
            for (int i = 0; i < 3; i++) if (!seen[i]) throw new GameTestAssertException(bs.get(i).kindId() + " の赤いエリアを待つ");
            for (AltarBoss x : bs) x.discard();
            for (IronGolem g : fs) g.discard();
        });
    }

    /** 祭壇の近くで呼ぶと、主が 1 体だけ出る(離れていると呼べない。捧げ物は 2026-11-28 に廃止)。 */
    @GameTest(template = "empty", timeoutTicks = 2400)   // 遠くの祭壇の地形の生成を待つ(重い時は 30 秒で足りなかった: 2026-11-21)
    public static void leafeAltarSummonsOnce(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        ServerPlayer p = T.fakePlayer(helper, "leafe_altar");
        Altars.reset();
        for (EldaAltars.Altar a : LeafeAltars.ALL) {
            int[] bs = LeafeAltars.bossSpot(a);
            net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
            lv.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        }
        helper.succeedWhen(() -> {
            for (EldaAltars.Altar a : LeafeAltars.ALL) {
                int[] bs = LeafeAltars.bossSpot(a);
                if (!lv.isPositionEntityTicking(new BlockPos(bs[0], bs[1], bs[2]))) throw new GameTestAssertException(a.id() + " の区画を読み込み中");
            }
            for (EldaAltars.Altar a : LeafeAltars.ALL) {
                int[] al = LeafeAltars.altar(a), bs = LeafeAltars.bossSpot(a);
                p.moveTo(al[0] + 0.5 + 20, al[1], al[2] + 0.5);
                T.check(Altars.summon(lv, p, a) == Altars.Result.FAR, a.id() + " を離れた所から呼べた");
                p.moveTo(al[0] + 0.5, al[1], al[2] + 0.5);
                Altars.Result r = Altars.summon(lv, p, a);
                T.check(r == Altars.Result.OK, a.id() + " で呼べない: " + r);
                AltarBoss boss = Altars.bossOf(lv, a);
                T.check(boss != null && boss.kindId().equals(a.boss()) && a.id().equals(boss.altar()), a.id() + " の主が違う: " + boss);
                T.check(boss.blockPosition().getX() == bs[0] && boss.blockPosition().getZ() == bs[2], a.id() + " の主の場所: " + boss.blockPosition());
                T.check(Altars.summon(lv, p, a) == Altars.Result.BUSY, a.id() + " で 2 体目を呼べた");
                boss.discard();
                net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
                lv.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
            }
            Altars.reset();
        });
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (EldaAltars.Altar a : LeafeAltars.ALL) {
                int f = LeafeAltars.floorY(a);
                ImageIO.write(SilvaraGameTests.iso(a.x(), a.z(), a.r(), f - 8, f + 12, false, 5), "png", new File(dir, "altar_" + a.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("祭壇の絵を書けない: {}", e.toString());
        }
    }
}
