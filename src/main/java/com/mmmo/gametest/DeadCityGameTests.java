package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.parts.MobPart;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.CoinSerpent;
import com.mmmo.world.Continent;
import com.mmmo.world.DeadCityLayout;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.Dungeons;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 死者の都(P4。ノクトのダンジョン 1 つ目。配置 A 生者の街を写した墳丘の街)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DeadCityGameTests {

    private static final int CX = DeadCityLayout.CX, CZ = DeadCityLayout.CZ;

    /**
     * ノクトの中で、拠点と狩場から離れている。墓守の村ナモリの転移地点から道の終わりへ、道の終わりから門の前へ、門の前から全部の部屋へ歩いて行ける。
     * 墓の通りの戸口、街の塀、大墳丘の円い基部と丸屋根、主の間の持ち送りの天井、宝の間の金の床がある。
     */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void deadCityIsBuilt(GameTestHelper helper) {
        render();
        int f = DeadCityLayout.floorY();
        for (int[] p : new int[][] {{CX - 70, CZ - 128}, {CX + 70, CZ - 128}, {CX - 70, CZ + 92}, {CX + 70, CZ + 92}})
            T.check(Continent.regionAt(p[0], p[1]) == Continent.Region.NOCTE, "ノクトの外: " + p[0] + "," + p[1]);
        for (WorldLayout.Site s : WorldLayout.SITES)
            for (int[] p : new int[][] {{CX, CZ + DeadCityLayout.P_V1}, {CX - DeadCityLayout.P_U, CZ}, {CX + DeadCityLayout.P_U, CZ}, {CX, CZ + DeadCityLayout.P_V0}})
                T.check(s.dist(p[0], p[1]) > s.radius() + s.blend() + DeadCityLayout.BLEND, "拠点 " + s.id() + " に近い");
        for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(Math.hypot(CX - z.x(), CZ - z.z()) > z.radius() + 130, "狩場 " + z.id() + " に近い");
        int[] ap = DeadCityLayout.approach(), en = DeadCityLayout.entrance();
        TravelPoints.Point namori = null;
        for (TravelPoints.Point tp : TravelPoints.PLAZAS) if (tp.id().equals("namori")) namori = tp;
        T.check(namori != null && Paths.walk(new BlockPos(namori.x(), namori.y(), namori.z() + 1), ap[0], ap[2], 2) >= 0, "ナモリから道の終わりへ歩いて行けない");
        T.check(WorldShape.open(ap[0], ap[1], ap[2]), "道の終わりに立てない");
        T.check(WorldShape.open(en[0], en[1], en[2]), "門の前に立てない");
        T.check(Paths.walk(new BlockPos(ap[0], ap[1], ap[2]), en[0], en[2], 1) >= 0, "道の終わりから門の前へ行けない");
        BlockPos start = new BlockPos(en[0], en[1], en[2]);
        // アスレ(見えない足場。2026-11-28)の先の部屋は、アスレの出口から歩く
        BlockPos pkIn = DeadCityLayout.parkourStart(), pkOut = new BlockPos(CX, f + 1, CZ + DeadCityLayout.PK_V - DeadCityLayout.PK_HD);
        T.check(Paths.walk(start, pkIn.getX(), pkIn.getZ(), 0) >= 0, "門の前からアスレの入口へ歩いて行けない");
        T.check(WorldShape.open(pkOut.getX(), pkOut.getY(), pkOut.getZ()), "アスレの出口に立てない");
        boolean past = false;
        for (DungeonLayout.Room r : DeadCityLayout.PLAN.rooms()) {
            if (r.kind() == DungeonLayout.Kind.PARKOUR) {
                past = true;
                continue;
            }
            int x = r.x(), z = r.z() + (r.kind() == DungeonLayout.Kind.BOSS ? r.hw() / 2 : 0);
            if (r.id().equals("forum")) z += 3;
            T.check(WorldShape.open(x, f + 1, z), r.id() + " の床に立てない");
            T.check(Paths.walk(past ? pkOut : start, x, z, 0) >= 0, (past ? "アスレの出口から " : "門の前から ") + r.id() + " へ歩いて行けない");
        }
        // 形
        T.check(WorldShape.blockAt(CX + 6, f + 1, CZ + 22 + 3).isAir() && WorldShape.blockAt(CX + 7, f + 1, CZ + 25).is(Blocks.POLISHED_BLACKSTONE), "墓の通りの戸口が無い");
        T.check(WorldShape.blockAt(CX + 20, f + DeadCityLayout.WALL_H, CZ + DeadCityLayout.WALL_V).is(Blocks.TUFF_BRICKS)
                || WorldShape.blockAt(CX + 20, f + DeadCityLayout.WALL_H, CZ + DeadCityLayout.WALL_V).is(Blocks.TUFF)
                || !WorldShape.blockAt(CX + 20, f + DeadCityLayout.WALL_H, CZ + DeadCityLayout.WALL_V).isAir(), "街の塀が無い");
        T.check(WorldShape.blockAt(CX + DeadCityLayout.TU_R - 1, f + DeadCityLayout.DRUM, CZ + DeadCityLayout.TU_V).is(Blocks.CHISELED_TUFF), "大墳丘の円い基部が無い");
        T.check(WorldShape.blockAt(CX + 30, f + 20, CZ + DeadCityLayout.TU_V).isAir() && WorldShape.blockAt(CX + 30, f + 18, CZ + DeadCityLayout.TU_V).is(Blocks.GRASS_BLOCK)
                && !WorldShape.blockAt(CX, f + 24, CZ + DeadCityLayout.TU_V).isAir(), "大墳丘の丸屋根の形");
        int bz = CZ - 74;
        T.check(WorldShape.blockAt(CX, f + 14, bz).isAir() && !WorldShape.blockAt(CX + 12, f + 8, bz).isAir() && WorldShape.blockAt(CX + 12, f + 5, bz).isAir(), "主の間の持ち送りの天井");
        T.check(WorldShape.blockAt(CX, f, CZ - 99).is(Blocks.GOLD_BLOCK), "宝の間の金の床が無い");
        helper.succeed();
    }

    /** 進行の定義: 段の部屋と通路が間取りにある、レベル、一覧に入っている、中の判定。 */
    @GameTest(template = "empty")
    public static void deadCityStagesMatchPlan(GameTestHelper helper) {
        DungeonDef def = DungeonDef.deadCity();
        T.check(def.stages().size() == 4 && def.rewardLevel() == 50, "段の数と報酬のレベル");
        DungeonLayout.Plan plan = DeadCityLayout.PLAN;
        for (int i = 0; i < def.stages().size(); i++) {
            DungeonDef.Stage st = def.stages().get(i);
            T.check(plan.room(st.room()) != null && plan.corridor(st.enter()) != null && plan.corridor(st.exit()) != null, st.room() + " の部屋か通路が間取りに無い");
            if (i > 0) T.check(st.enter().equals(def.stages().get(i - 1).exit()), "段のつながり: " + st.room());
            for (var wave : st.waves()) for (DungeonDef.Group grp : wave) T.check(grp.level() >= 47 && grp.level() <= 50, grp.mob() + " のレベル");
        }
        T.check(def.stages().get(3).waves().get(0).get(0).mob().equals(Mmmo.id(CoinSerpent.ID)), "主が硬貨の大蛇でない");
        T.check(Dungeons.byId(DeadCityLayout.ID) == Dungeons.DEAD_CITY, "ダンジョンの一覧");
        int f = DeadCityLayout.floorY();
        T.check(DeadCityLayout.inside(CX, f + 1, CZ - 74) && DeadCityLayout.inside(CX, f + 1, CZ + 38) && !DeadCityLayout.inside(CX, f + 1, CZ + 64), "中の判定");
        helper.succeed();
    }

    /** 硬貨の大蛇: 技 9 種 + 咆哮、全部の時刻が表にある。半分を切ると第二形態で速くなる。第二形態は胸(本体の箱 = 骨の籠)が 1.5 倍・尾は 1 倍、崩れは 2.0 倍。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void serpentPhaseAndChest(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "coin_serpent");
        CoinSerpent s = helper.spawnWithNoFreeWill(ModEntityTypes.COIN_SERPENT.get(), 4.5F, 2F, 4.5F);
        s.setMobLevel(50);
        s.applyStats(true);
        T.check(s.moveGoal().moves().size() == 10, "技の数: " + s.moveGoal().moves().size());
        for (Move m : s.moveGoal().moves()) T.check(MoveTimings.of(CoinSerpent.ID, m.anim(), null) != null, m.id + " の時刻が表に無い");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        Vec3 fw = Vec3.directionFromRotation(0F, s.yBodyRot);
        p.moveTo(s.getX() + fw.x * 4, s.getY(), s.getZ() + fw.z * 4);
        T.near(loss(s, src, 4F), 4F, 1e-3, "第一形態の正面");
        double base = s.getAttributeValue(Attributes.MOVEMENT_SPEED);
        s.setHealth(s.getMaxHealth() * 0.45F);
        helper.runAfterDelay(3, () -> {
            T.check(s.phase() == 2, "半分を切っても第二形態にならない");
            T.near(s.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + CoinSerpent.PHASE2), 1e-6, "第二形態の速さ");
            T.near(loss(s, src, 4F), 4F * CoinSerpent.CHEST_MULT, 1e-3, "第二形態の胸(本体の箱 = 骨の籠)");
            // 部位の当たり判定(2026-11-19): 胸の外(尾の部位)は 1 倍。向きでは変えない
            MobPart tail = s.bodyParts().get(s.bodyParts().size() - 1);
            s.invulnerableTime = 0;
            float before = s.getHealth();
            tail.hurt(src, 4F);
            T.near(before - s.getHealth(), 4F, 1e-3, "第二形態の尾");
            s.breakStance(null);
            T.near(loss(s, src, 4F), 4F * (CoinSerpent.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "崩れ");
            s.discard();
            helper.succeed();
        });
    }

    /** 硬貨撒き: 相手の周りに硬貨が残る。鐘の鳴き声: 撒いた硬貨が全部破裂して、足元の硬貨の中の相手がスタンする。 */
    // 隣の試験が終わると、その区画へ入った的も消される(硬貨の所へ動かすので入る)。1 件だけの組にする
    @GameTest(template = "empty", timeoutTicks = 300, batch = "serpent_coins")
    public static void serpentCoinsAndToll(GameTestHelper helper) {
        CoinSerpent s = helper.spawn(ModEntityTypes.COIN_SERPENT.get(), 3.5F, 2F, 2.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 8.5F);
        foe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100000);
        foe.setHealth(100000F);
        s.setMobLevel(50);
        helper.runAfterDelay(2, () -> {
            s.forceTarget(foe);
            T.check(s.moveGoal().force("scatter"), "硬貨撒きの技が無い");
        });
        boolean[] stage = {false};
        helper.succeedWhen(() -> {
            if (!stage[0]) {
                if (s.coins().size() < CoinSerpent.COINS) throw new GameTestAssertException("まだ硬貨が撒かれない");
                Vec3 c = s.coins().get(0);
                foe.moveTo(c.x, c.y, c.z);
                if (!s.moveGoal().force("toll")) throw new GameTestAssertException("硬貨撒きの硬直を待つ");
                stage[0] = true;
                throw new GameTestAssertException("鐘の鳴き声を待つ");
            }
            if (!s.coins().isEmpty()) throw new GameTestAssertException("まだ硬貨が破裂しない");
            if (!foe.hasEffect(ModEffects.STUN)) throw new GameTestAssertException("破裂でスタンしない");
            s.discard();
        });
    }

    private static float loss(MmmoMob m, DamageSource src, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(src, amount);
        return before - m.getHealth();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int f = DeadCityLayout.floorY();
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 18, 92, f - 4, f + 30, false, 3), "png", new File(dir, "dead_city_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 18, 92, f - 4, f + 30, true, 3), "png", new File(dir, "dead_city_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 18, 92, f - 2, f + 7, false, 3), "png", new File(dir, "dead_city_low.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("死者の都の絵を書けない: {}", e.toString());
        }
    }
}
