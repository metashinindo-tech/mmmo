package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.BossCards;
import com.mmmo.loot.CardData;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.mob.kinds.BellHermit;
import com.mmmo.mob.kinds.EndlessProcession;
import com.mmmo.mob.kinds.GrudgeWhale;
import com.mmmo.world.Altars;
import com.mmmo.world.Continent;
import com.mmmo.world.DeadCityLayout;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.NoctAltarShapes;
import com.mmmo.world.Paths;
import com.mmmo.world.PuppetManorLayout;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ノクトの祭壇 3 と主 3 体(2026-11-15)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NoctAltarGameTests {

    /** ノクトの中で、拠点・道・狩場・洞窟・ダンジョンから離れ、一番近い転移地点から祭壇へ歩いて行け、祭壇からボスの出る所へ行ける。広場は平ら。形がある。 */
    @GameTest(template = "empty", timeoutTicks = 3000, batch = "noct_altar")
    public static void noctAltarsAreBuilt(GameTestHelper helper) {
        render();
        T.check(EldaAltars.NOCT.size() == 3 && EldaAltars.EVERY.size() == EldaAltars.ALL.size() + EldaAltars.CALM.size() + EldaAltars.GLACIE.size() + EldaAltars.ASHVEL.size() + 3, "祭壇の数");
        for (EldaAltars.Altar a : EldaAltars.NOCT) {
            T.check(Continent.regionAt(a.x(), a.z()) == Continent.Region.NOCTE, a.id() + " がノクトの外");
            for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(a.x(), a.z()) > s.radius() + Math.min(s.blend(), 40) + a.r() + 4, a.id() + " が拠点 " + s.id() + " に近い");
            for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(a.x(), a.z()) > a.r() + 6, a.id() + " が道に重なる");
            for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(Math.hypot(a.x() - z.x(), a.z() - z.z()) > z.radius() + a.r(), a.id() + " が狩場 " + z.id() + " に重なる");
            for (EldaCaves.Cave c : EldaCaves.EVERY)
                T.check(a.x() + a.r() < c.x0() || c.x1() < a.x() - a.r() || a.z() + a.r() < c.z0() || c.z1() < a.z() - a.r(), a.id() + " が洞窟 " + c.id() + " に重なる");
            T.check(!DeadCityLayout.clearOfTrees(a.x(), a.z()) && !PuppetManorLayout.clearOfTrees(a.x(), a.z()), a.id() + " がダンジョンに重なる");
            int[] al = EldaAltars.altar(a), bs = EldaAltars.bossSpot(a);
            T.check(WorldShape.open(bs[0], bs[1], bs[2]), a.id() + " のボスの出る所に立てない");
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.NOCTE && (near == null || tp.dist(a.x(), a.z()) < near.dist(a.x(), a.z()))) near = tp;
            T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), al[0], al[2] + 2, 2) >= 0, near + " から " + a.id() + " の祭壇へ歩いて行けない");
            T.check(Paths.walk(new BlockPos(bs[0], bs[1], bs[2]), al[0], al[2] + 2, 2) >= 0, a.id() + " のボスの所から祭壇へ歩いて行けない");
            int f = EldaAltars.floorY(a), bumps = 0;
            for (int dx = -10; dx <= 10; dx += 2) for (int dz = -8; dz <= 8; dz += 2) if (WorldShape.standY(a.x() + dx, a.z() + dz) != f + 1 && Math.abs(dx) + Math.abs(dz) > 3) bumps++;
            T.check(bumps <= 12, a.id() + " の広場が平らでない: " + bumps);
        }
        // 祭壇の形は武器の建造物(2026-12-07)。建造物の確認は MonumentGameTests
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (EldaAltars.Altar a : EldaAltars.NOCT) {
                int f = EldaAltars.floorY(a);
                ImageIO.write(SilvaraGameTests.iso(a.x(), a.z(), a.r() + 2, f - 6, f + 22, false, 6), "png", new File(dir, "altar_" + a.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("祭壇の絵を書けない: {}", e.toString());
        }
    }

    /** 祭壇の近くで呼ぶと主が 1 体だけ出る(捧げ物は 2026-11-28 に廃止)。 */
    @GameTest(template = "empty", timeoutTicks = 2400, batch = "noct_altar")   // 遠くの祭壇の地形の生成を待つ(重い時は 30 秒で足りなかった: 2026-11-21)
    public static void noctAltarSummonsOnce(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        ServerPlayer p = T.fakePlayer(helper, "noct_altar");
        Altars.reset();
        for (EldaAltars.Altar a : EldaAltars.NOCT) {
            int[] bs = EldaAltars.bossSpot(a);
            net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
            lv.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        }
        helper.succeedWhen(() -> {
            for (EldaAltars.Altar a : EldaAltars.NOCT) {
                int[] bs = EldaAltars.bossSpot(a);
                if (!lv.isPositionEntityTicking(new BlockPos(bs[0], bs[1], bs[2]))) throw new GameTestAssertException(a.id() + " の区画を読み込み中");
            }
            for (EldaAltars.Altar a : EldaAltars.NOCT) {
                int[] al = EldaAltars.altar(a), bs = EldaAltars.bossSpot(a);
                p.moveTo(al[0] + 0.5 + 20, al[1], al[2] + 0.5);
                T.check(Altars.summon(lv, p, a) == Altars.Result.FAR, a.id() + " を離れた所から呼べた");
                p.moveTo(al[0] + 0.5, al[1], al[2] + 2.5);
                Altars.Result r = Altars.summon(lv, p, a);
                T.check(r == Altars.Result.OK, a.id() + " で呼べない: " + r);
                AltarBoss b = Altars.bossOf(lv, a);
                T.check(b != null && b.kindId().equals(a.boss()) && a.id().equals(b.altar()), a.id() + " の主が違う: " + b);
                T.check(Altars.summon(lv, p, a) == Altars.Result.BUSY, a.id() + " で 2 体目を呼べた");
                b.discard();
                net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
                lv.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
            }
            Altars.reset();
        });
    }

    /** 技の数(咆哮込み)と時刻の表、第二形態で速くなり、弱点(葬列 = 正面、宿借りと鯨 = 背中)が 1.5 倍、むき出しは 2.0 倍。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "noct_altar")
    public static void noctAltarBossesPhaseAndWeakness(GameTestHelper helper) {
        Map<EntityType<? extends AltarBoss>, Integer> moves = Map.of(ModEntityTypes.ENDLESS_PROCESSION.get(), 9, ModEntityTypes.BELL_HERMIT.get(), 10,
                ModEntityTypes.GRUDGE_WHALE.get(), 9);
        Map<AltarBoss, Double> base = new java.util.HashMap<>();
        float z = 3.5F;
        for (var e : moves.entrySet()) {
            AltarBoss b = helper.spawnWithNoFreeWill(e.getKey(), 6.5F, 2F, z);
            z += 6F;
            b.applyStats(true);
            T.check(b.moveGoal().moves().size() == e.getValue(), b.kindId() + " の技の数: " + b.moveGoal().moves().size());
            for (Move m : b.moveGoal().moves()) T.check(MoveTimings.of(b.kindId(), m.anim(), null) != null, b.kindId() + " の " + m.id + " の時刻が表に無い");
            T.check(b.phase() == 1, b.kindId() + " が初めから第二形態");
            base.put(b, b.getAttributeValue(Attributes.MOVEMENT_SPEED));
            b.setHealth(b.getMaxHealth() * 0.45F);
        }
        ServerPlayer p = T.fakePlayer(helper, "noct_altar_boss");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        helper.succeedWhen(() -> {
            for (AltarBoss b : base.keySet()) if (b.phase() != 2) throw new GameTestAssertException(b.kindId() + " が半分を切っても第二形態にならない");
            for (var e : base.entrySet()) {
                AltarBoss b = e.getKey();
                T.check(b.getAttributeValue(Attributes.MOVEMENT_SPEED) > e.getValue() * 1.1, b.kindId() + " の第二形態の速さ");
                int weak = b instanceof EndlessProcession ? 1 : -1;
                float mult = b instanceof EndlessProcession ? EndlessProcession.FRONT_MULT : b instanceof BellHermit ? BellHermit.BACK_MULT : GrudgeWhale.BACK_MULT;
                if (b instanceof EndlessProcession) {
                    // 部位の当たり判定(2026-11-19): 弱点は頭の部位、本体の箱は 1 倍
                    T.near(loss(b, src, 4F), 4F, 1e-3, b.kindId() + " の本体の箱");
                    float before = b.getHealth();
                    b.invulnerableTime = 0;
                    b.bodyParts().get(0).hurt(src, 4F);
                    T.near(before - b.getHealth(), 4F * mult, 1e-3, b.kindId() + " の頭(弱点)");
                } else {
                    face(p, b, -weak);
                    T.near(loss(b, src, 4F), 4F, 1e-3, b.kindId() + " の弱点でない側");
                    face(p, b, weak);
                    T.near(loss(b, src, 4F), 4F * mult, 1e-3, b.kindId() + " の弱点");
                }
                b.breakStance(null);
                T.near(loss(b, src, 4F), 4F * (2.0F + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, b.kindId() + " のむき出し");
                b.discard();
            }
        });
    }

    private static void face(ServerPlayer p, MmmoMob m, int sign) {
        Vec3 f = Vec3.directionFromRotation(0F, m.yBodyRot).scale(6 * sign);
        p.moveTo(m.getX() + f.x, m.getY(), m.getZ() + f.z);
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }

    /** 葬列の迷い火の灯籠: 印が遅れて燃え、相手が惑う。 */
    @GameTest(template = "empty_wide", timeoutTicks = 300, batch = "noct_altar")   // 技が隣のテストへ届かないように広い区画(2026-11-21)
    public static void processionLanternsDaze(GameTestHelper helper) {
        moveBites(helper, ModEntityTypes.ENDLESS_PROCESSION.get(), "lanterns", g -> g.hasEffect(MobEffects.CONFUSION));
    }

    /** 宿借りの鐘の檻: 印に鐘が落ちてスタン。 */
    @GameTest(template = "empty_wide", timeoutTicks = 300, batch = "noct_altar")   // 技が隣のテストへ届かないように広い区画(2026-11-21)
    public static void hermitCageStuns(GameTestHelper helper) {
        moveBites(helper, ModEntityTypes.BELL_HERMIT.get(), "cage", g -> g.hasEffect(ModEffects.STUN));
    }

    /** 鯨の恨みの銛: 印に銛が刺さって出血。 */
    @GameTest(template = "empty_wide", timeoutTicks = 300, batch = "noct_altar")   // 技が隣のテストへ届かないように広い区画(2026-11-21)
    public static void whaleHarpoonsBleed(GameTestHelper helper) {
        moveBites(helper, ModEntityTypes.GRUDGE_WHALE.get(), "harpoons", g -> g.hasEffect(ModEffects.BLEED));
    }

    private static void moveBites(GameTestHelper helper, EntityType<? extends AltarBoss> type, String move, java.util.function.Predicate<IronGolem> ok) {
        AltarBoss b = helper.spawn(type, 3.5F, 2F, 2.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 3.5F, 2F, 12.5F);
        b.setMobLevel(10);
        helper.runAfterDelay(2, () -> {
            b.forceTarget(foe);
            T.check(b.moveGoal().force(move), b.kindId() + " に " + move + " が無い");
        });
        helper.succeedWhen(() -> {
            if (!ok.test(foe)) throw new GameTestAssertException(b.kindId() + " の " + move + " が効かない");
            b.discard();
            foe.discard();
        });
    }

    /** ボスカード: ジョーカーで決まった 2 行、固有の判定(葬列 = 期限の内、宿借り = 1 割)。 */
    @GameTest(template = "empty", batch = "noct_altar")
    public static void noctBossCards(GameTestHelper helper) {
        for (String boss : List.of(BossCards.PROCESSION, BossCards.HERMIT, BossCards.WHALE)) {
            CardData c = BossCards.create(boss);
            T.check(c.joker() && c.boss().equals(boss) && c.lines().equals(BossCards.LINES.get(boss)) && c.lines().size() == 2, boss + " のカード: " + c);
        }
        T.check(BossCards.LINES.get(BossCards.PROCESSION).contains(CardStat.SPEED), "葬列の行");
        T.check(BossCards.processionGuards(100, 100) && !BossCards.processionGuards(99, 100), "葬列の期限");
        T.check(BossCards.hermitStuns(0.05) && !BossCards.hermitStuns(0.1), "宿借りの確率");
        helper.succeed();
    }
}
