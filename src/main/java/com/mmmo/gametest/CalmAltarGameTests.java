package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.BossCards;
import com.mmmo.loot.CardData;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.mob.kinds.GoldLion;
import com.mmmo.mob.kinds.MirageFox;
import com.mmmo.mob.kinds.MirageQueen;
import com.mmmo.mob.kinds.SandSerpent;
import com.mmmo.world.Altars;
import com.mmmo.world.CalmLandmarks;
import com.mmmo.world.Continent;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** カルムのボス祭壇 3 と主 3 体(P4 第2章): 置き場所・形・到達性、呼び出し、技と時刻・第二形態・弱点・固有の仕組み、捧げ物、ボスカード。絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CalmAltarGameTests {

    /** カルムの中で、拠点・道・狩場・洞窟・名所から離れ、一番近い転移地点から祭壇へ歩いて行け、ボスの出る所から祭壇へ行ける。広場は平ら。形がある。 */
    @GameTest(template = "empty", timeoutTicks = 3000)
    public static void calmAltarsAreBuilt(GameTestHelper helper) {
        render();
        T.check(EldaAltars.CALM.size() == 4, "祭壇の数");
        java.util.List<String> errs = new java.util.ArrayList<>();
        for (EldaAltars.Altar a : EldaAltars.CALM) {
            try {
                T.check(Continent.regionAt(a.x(), a.z()) == Continent.Region.CALM, a.id() + " がカルムの外");
                for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(a.x(), a.z()) > s.radius() + s.blend() + a.r() + 4, a.id() + " が拠点 " + s.id() + " に近い");
                for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(a.x(), a.z()) > a.r() + 6, a.id() + " が道に重なる");
                for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(Math.hypot(a.x() - z.x(), a.z() - z.z()) > z.radius() + a.r(), a.id() + " が狩場 " + z.id() + " に重なる");
                for (EldaCaves.Cave c : EldaCaves.EVERY)
                    T.check(a.x() + a.r() < c.x0() || c.x1() < a.x() - a.r() || a.z() + a.r() < c.z0() || c.z1() < a.z() - a.r(), a.id() + " が洞窟 " + c.id() + " に重なる");
                for (CalmLandmarks.Landmark l : CalmLandmarks.ALL)
                    T.check(Math.hypot(a.x() - l.x(), a.z() - l.z()) > a.r() + l.r() + 6, a.id() + " が名所 " + l.id() + " に近い");
                int[] al = EldaAltars.altar(a), bs = EldaAltars.bossSpot(a);
                T.check(WorldShape.open(bs[0], bs[1], bs[2]), a.id() + " のボスの出る所に立てない");
                TravelPoints.Point near = null;
                for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                    if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.CALM && (near == null || tp.dist(a.x(), a.z()) < near.dist(a.x(), a.z()))) near = tp;
                T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), al[0], al[2], 2) >= 0, near + " から " + a.id() + " の祭壇へ歩いて行けない");
                T.check(Paths.walk(new BlockPos(bs[0], bs[1], bs[2]), al[0], al[2], 2) >= 0, a.id() + " のボスの所から祭壇へ歩いて行けない");
                int f = EldaAltars.floorY(a), bumps = 0;
                for (int dx = -10; dx <= 10; dx += 2) for (int dz = -8; dz <= 8; dz += 2) if (WorldShape.standY(a.x() + dx, a.z() + dz) != f + 1 && Math.abs(dx) + Math.abs(dz) > 3) bumps++;
                T.check(bumps <= 12, a.id() + " の広場が平らでない: " + bumps);
            } catch (RuntimeException ex) {
                errs.add(ex.getMessage());
            }
        }
        T.check(errs.isEmpty(), String.join(" / ", errs));
        // 祭壇の形は武器の建造物(2026-12-07)。建造物の確認は MonumentGameTests
        helper.succeed();
    }

    /** 祭壇の近くで呼ぶと主が 1 体だけ現れる(離れると呼べない・2 体目は呼べない)(捧げ物は 2026-11-28 に廃止)。 */
    @GameTest(template = "empty", timeoutTicks = 2400)   // 遠くの祭壇の地形の生成を待つ(重い時は 30 秒で足りなかった: 2026-11-21)
    public static void calmAltarSummonsOnce(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        ServerPlayer p = T.fakePlayer(helper, "calm_altar_summon");
        Altars.reset();
        for (EldaAltars.Altar a : EldaAltars.CALM) {
            int[] bs = EldaAltars.bossSpot(a);
            net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
            lv.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        }
        helper.succeedWhen(() -> {
            for (EldaAltars.Altar a : EldaAltars.CALM) {
                int[] bs = EldaAltars.bossSpot(a);
                if (!lv.isPositionEntityTicking(new BlockPos(bs[0], bs[1], bs[2]))) throw new GameTestAssertException(a.id() + " の区画を読み込み中");
            }
            for (EldaAltars.Altar a : EldaAltars.CALM) {
                int[] al = EldaAltars.altar(a), bs = EldaAltars.bossSpot(a);
                p.moveTo(al[0] + 0.5 + 20, al[1], al[2] + 0.5);
                T.check(Altars.summon(lv, p, a) == Altars.Result.FAR, a.id() + " を離れた所から呼べた");
                p.moveTo(al[0] + 0.5, al[1], al[2] + 2.5);
                Altars.Result r = Altars.summon(lv, p, a);
                T.check(r == Altars.Result.OK, a.id() + " で呼べない: " + r);
                AltarBoss boss = Altars.bossOf(lv, a);
                T.check(boss != null && boss.kindId().equals(a.boss()) && a.id().equals(boss.altar()), a.id() + " の主が違う: " + boss);
                T.check(Altars.summon(lv, p, a) == Altars.Result.BUSY, a.id() + " で 2 体目を呼べた");
                boss.discard();
                net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
                lv.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
            }
            Altars.reset();
        });
    }

    /** 主 3 体: 技 10 種 + 咆哮、全部の時刻が表にある。体力が半分を切ると第二形態で速くなる。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "calm_bosses")
    public static void calmBossesPhaseChange(GameTestHelper helper) {
        // 試験の区画(14×14)の中に置く: 外の区画は読み込みを待たないので、動き出す前に確かめて落ちる時があった
        List<AltarBoss> bs = List.of(helper.spawnWithNoFreeWill(ModEntityTypes.SAND_SERPENT.get(), 2.5F, 2F, 2.5F),
                helper.spawnWithNoFreeWill(ModEntityTypes.GOLD_LION.get(), 11.5F, 2F, 2.5F), helper.spawnWithNoFreeWill(ModEntityTypes.MIRAGE_QUEEN.get(), 2.5F, 2F, 11.5F));
        double[] base = new double[3];
        for (int i = 0; i < 3; i++) {
            AltarBoss q = bs.get(i);
            q.applyStats(true);
            T.check(q.moveGoal().moves().size() == 11, q.kindId() + " の技の数: " + q.moveGoal().moves().size());
            for (Move m : q.moveGoal().moves()) T.check(MoveTimings.of(q.kindId(), m.anim(), null) != null, q.kindId() + " の " + m.id + " の時刻が表に無い");
            base[i] = q.getAttributeValue(Attributes.MOVEMENT_SPEED);
            q.setHealth(q.getMaxHealth() * 0.45F);
        }
        double[] rage = {SandSerpent.PHASE2, GoldLion.PHASE2, MirageQueen.PHASE2};
        helper.runAfterDelay(3, () -> {
            for (int i = 0; i < 3; i++) {
                AltarBoss q = bs.get(i);
                T.check(q.phase() == 2, q.kindId() + " が第二形態にならない");
                T.near(q.getAttributeValue(Attributes.MOVEMENT_SPEED), base[i] * (1 + rage[i]), 1e-6, q.kindId() + " の第二形態の速さ");
                q.discard();
            }
            helper.succeed();
        });
    }

    /** 弱点: 大蛇 = 背の刃(胴の後ろの部位。2026-11-19 から)1.3(第二形態 1.6)、獅子 = 背 1.2・第二形態の前 1.4、女王 = 背 1.2(第二形態 1.5)。崩れの間はどれも 2.0(崩れの倍率に乗る)。 */
    @GameTest(template = "empty", batch = "calm_bosses")
    public static void calmBossesWeakness(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "calm_boss_weak");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        Object[][] cases = {{ModEntityTypes.SAND_SERPENT.get(), 1F, SandSerpent.BACK_MULT, 1F, SandSerpent.P2_BACK_MULT},
                {ModEntityTypes.GOLD_LION.get(), 1F, GoldLion.BACK_MULT, GoldLion.P2_FRONT_MULT, GoldLion.BACK_MULT},
                {ModEntityTypes.MIRAGE_QUEEN.get(), 1F, MirageQueen.BACK_MULT, 1F, MirageQueen.P2_BACK_MULT}};
        for (Object[] c : cases) {
            @SuppressWarnings("unchecked")
            AltarBoss q = helper.spawnWithNoFreeWill((EntityType<? extends AltarBoss>) c[0], 4.5F, 2F, 4.5F);
            q.setMobLevel(60);
            Vec3 fw = Vec3.directionFromRotation(0F, q.yBodyRot);
            p.moveTo(q.getX() + fw.x * 5, q.getY(), q.getZ() + fw.z * 5);
            T.near(loss(q, src, 4F), 4F * (float) c[1], 4e-3, q.kindId() + " 正面");   // ボスの体力 1.5 倍(2026-12-17)
            p.moveTo(q.getX() - fw.x * 5, q.getY(), q.getZ() - fw.z * 5);
            T.near(back(q, src), 4F * (float) c[2], 4e-3, q.kindId() + " 背中");   // ボスの体力 1.5 倍(2026-12-17)
            q.enterPhase2();
            T.near(back(q, src), 4F * (float) c[4], 4e-3, q.kindId() + " 第二形態の背中");   // 1e-3 → 4e-3: ボスの体力 1.5 倍(2026-12-17)で体力の float の刻みが粗くなった
            p.moveTo(q.getX() + fw.x * 5, q.getY(), q.getZ() + fw.z * 5);
            T.near(loss(q, src, 4F), 4F * (float) c[3], 4e-3, q.kindId() + " 第二形態の正面");   // ボスの体力 1.5 倍(2026-12-17)
            q.breakStance(null);
            T.near(loss(q, src, 4F), 4F * (2.0F + MmmoMob.BREAK_DAMAGE_MULT - 1), 4e-3, q.kindId() + " 崩れ");   // ボスの体力 1.5 倍(2026-12-17)
            q.discard();
        }
        helper.succeed();
    }

    /** 背中へ 4 当てた時に減る体力。部位のある敵(砂の大蛇)は胴の後ろの部位へ当てる。 */
    private static float back(MmmoMob m, DamageSource s) {
        for (com.mmmo.mob.parts.MobPart part : m.bodyParts())
            if (part.partId().equals("back")) {
                float before = m.getHealth();
                m.invulnerableTime = 0;
                part.hurt(s, 4F);
                return before - m.getHealth();
            }
        return loss(m, s, 4F);
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }

    /** 大蛇の潜り: 潜ると姿を消し、相手の足元から跳び出して当てる。潜っている間に打たれると砂から出てダウンする。 */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "calm_bosses")
    public static void serpentDivesAndSurfaces(GameTestHelper helper) {
        SandSerpent q = helper.spawn(ModEntityTypes.SAND_SERPENT.get(), 4.5F, 2F, 2.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4.5F, 2F, 14.5F);
        foe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(5000);
        foe.setHealth(5000);
        q.setMobLevel(24);
        helper.runAfterDelay(2, () -> {
            q.forceTarget(foe);
            T.check(q.moveGoal().force("dive"), "潜りの技が無い");
        });
        boolean[] seen = {false, false};
        helper.succeedWhen(() -> {
            if (!seen[0]) {
                if (!q.burrowed()) throw new GameTestAssertException("まだ潜らない");
                T.check(q.isInvisible(), "潜っても見えている");
                seen[0] = true;
                throw new GameTestAssertException("跳び出しを待つ");
            }
            if (!seen[1]) {
                if (foe.getHealth() >= 5000) throw new GameTestAssertException("まだ跳び出して当たらない");
                T.check(!q.burrowed() && !q.isInvisible(), "跳び出しても潜ったまま");
                seen[1] = true;
                q.moveGoal().force("dive");
                throw new GameTestAssertException("2 回目の潜りを待つ");
            }
            if (!q.burrowed()) throw new GameTestAssertException("2 回目がまだ潜らない");
            ServerPlayer p = T.fakePlayer(helper, "serpent_hit");
            q.invulnerableTime = 0;
            q.hurt(helper.getLevel().damageSources().playerAttack(p), 2F);
            T.check(!q.burrowed() && !q.isInvisible(), "打たれても潜ったまま");
            T.check(q.isDown(), "打たれてもダウンしない");
            q.discard();
        });
    }

    /** 獅子の日輪: 第二形態の技で、体の近くは安全・外の輪で当たる。 */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "calm_bosses")
    public static void lionSunburstRing(GameTestHelper helper) {
        GoldLion q = helper.spawn(ModEntityTypes.GOLD_LION.get(), 8.5F, 2F, 8.5F);
        q.resetSize();   // 技の範囲そのものを確かめる(大きさの統一は SizeShieldGameTests)
        IronGolem far = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 8.5F, 2F, 8.5F + (float) (GoldLion.SUN_IN + 3));
        IronGolem near = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 8.5F + 1.0F, 2F, 8.5F);
        for (IronGolem g : List.of(far, near)) {
            g.getAttribute(Attributes.MAX_HEALTH).setBaseValue(5000);
            g.setHealth(5000);
        }
        q.setMobLevel(27);
        helper.runAfterDelay(2, () -> {
            q.enterPhase2();
            q.moveGoal().interrupt();
            q.forceTarget(far);
            T.check(q.moveGoal().force("sunburst"), "日輪の技が無い");
        });
        helper.succeedWhen(() -> {
            if (far.getHealth() >= 5000) throw new GameTestAssertException("まだ輪で当たらない");
            T.check(near.getHealth() >= 5000, "体の近くも当たった");
            q.discard();
        });
    }

    /** 女王の幻の群れ: 蜃気楼の狐が 2 匹(呼ばれた印・レベル −4)。 */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "calm_bosses")
    public static void queenCallsFoxes(GameTestHelper helper) {
        MirageQueen q = helper.spawn(ModEntityTypes.MIRAGE_QUEEN.get(), 4.5F, 2F, 2.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4.5F, 2F, 12.5F);
        foe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(5000);
        foe.setHealth(5000);
        q.setMobLevel(30);
        helper.runAfterDelay(2, () -> {
            q.forceTarget(foe);
            T.check(q.moveGoal().force("mirage"), "幻の群れの技が無い");
        });
        helper.succeedWhen(() -> {
            var kids = helper.getLevel().getEntitiesOfClass(MirageFox.class, new AABB(q.blockPosition()).inflate(20), f -> f.summoned() && !f.illusion());
            if (kids.size() < MirageQueen.CALL) throw new GameTestAssertException("まだ狐が出ない");
            for (MirageFox f : kids) {
                T.check(f.mobLevel() == 30 - MirageQueen.CALL_LEVEL_DROP, "狐のレベル");
                f.discard();
            }
            q.discard();
        });
    }

    /** ボスカード 3 枚: ジョーカー、決まった 2 行、固有効果(大蛇 = 満タンで +8%、女王 = 1 割でかわす)。 */
    @GameTest(template = "empty")
    public static void calmBossCards(GameTestHelper helper) {
        for (String boss : List.of(BossCards.SERPENT, BossCards.LION, BossCards.QUEEN)) {
            CardData c = BossCards.create(boss);
            T.check(c.joker() && c.boss().equals(boss) && c.lines().equals(BossCards.LINES.get(boss)), boss + " のカード: " + c);
            T.check(BossCards.of(List.of(c)).equals(java.util.Set.of(boss)), boss + " を数えない");
        }
        T.near(BossCards.serpentMult(20F, 20F), 1.08F, 1e-6, "満タンの倍率");
        T.near(BossCards.serpentMult(19F, 20F), 1F, 1e-6, "満タンでない倍率");
        T.check(BossCards.queenDodges(0.05) && !BossCards.queenDodges(0.2), "かわす確率");
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (EldaAltars.Altar a : EldaAltars.CALM) {
                int f = EldaAltars.floorY(a);
                ImageIO.write(SilvaraGameTests.iso(a.x(), a.z(), a.r() + 2, f - 6, f + 22, false, 6), "png", new File(dir, "altar_" + a.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("祭壇の絵を書けない: {}", e.toString());
        }
    }
}
