package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.Telegraphs;
import com.mmmo.mob.kinds.Goblin;
import com.mmmo.mob.kinds.GoblinChief;
import com.mmmo.mob.kinds.GoblinWarlord;
import com.mmmo.world.Continent;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.Dungeons;
import com.mmmo.world.GoblinFortLayout;
import com.mmmo.world.Paths;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ゴブリンの地下砦(P4。リーフェのダンジョン 2 つ目)と、主のゴブリンの首領。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GoblinFortGameTests {

    private static final int CX = GoblinFortLayout.CX, CZ = GoblinFortLayout.CZ, BU = GoblinFortLayout.BOSS_U;

    /**
     * リーフェの中で、拠点と狩場の中心から離れている。葦の村への道から枝道で広場へ、広場から門をくぐって石段を下り、全部の部屋へ歩いて行ける。
     * 部屋には天井があり(上から入れない)、宝の間に金の床、主の間に結晶の灯り、工房に金床がある。
     */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void goblinFortIsBuilt(GameTestHelper helper) {
        render();
        int f = GoblinFortLayout.floorY(), g = GoblinFortLayout.ground();
        T.check(f == g - GoblinFortLayout.DEPTH, "床の高さ");
        for (int[] p : new int[][] {{CX + 58, CZ}, {CX + BU, CZ + 66}, {CX + BU - 30, CZ + 30}, {CX, CZ - 24}})
            T.check(Continent.regionAt(p[0], p[1]) == Continent.Region.RIEFE, "リーフェの外: " + p[0] + "," + p[1]);
        for (WorldLayout.Site s : WorldLayout.SITES)
            T.check(s.x() < GoblinFortLayout.X0 - s.radius() || s.x() > GoblinFortLayout.X1 + s.radius() || s.z() < GoblinFortLayout.Z0 - s.radius() || s.z() > GoblinFortLayout.Z1 + s.radius(),
                    "拠点 " + s.id() + " に重なる");
        for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(!GoblinFortLayout.covers(z.x(), z.z()), "狩場 " + z.id() + " の中心に重なる");
        int[] ap = GoblinFortLayout.approach(), en = GoblinFortLayout.entrance();
        T.check(WorldLayout.onRoad(-200, -700), "広場への枝道が無い");
        T.check(Paths.walk(new BlockPos(-166, WorldShape.standY(-166, -700), -700), ap[0], ap[2], 2) >= 0, "葦の村への道から広場へ歩いて行けない");
        T.check(WorldShape.open(en[0], en[1], en[2]), "広場に立てない: y=" + WorldShape.standY(en[0], en[2]));
        BlockPos start = new BlockPos(en[0], en[1], en[2]);
        // アスレ(2026-11-27)の前の部屋は広場から、後ろの部屋(主の間・宝の間)はアスレの出口の段から歩いて行ける
        BlockPos pkOut = new BlockPos(CX + GoblinFortLayout.PK_U - GoblinFortLayout.PK_HW + 1, f + GoblinFortLayout.PK_EXIT_DY + 1, CZ + GoblinFortLayout.PK_V);
        BlockPos pkIn = GoblinFortLayout.parkourStart();
        T.check(Paths.walk(start, pkIn.getX(), pkIn.getZ(), 0) >= 0, "広場からアスレの入口へ歩いて行けない");
        int[][] rooms = {{CX + 12, CZ}, {CX - 16, CZ}, {CX - 16, CZ + 36}, {CX + BU, CZ + 30}, {CX + BU, CZ + 66}};
        for (int[] p : rooms) {
            T.check(WorldShape.open(p[0], f + 1, p[1]), "部屋の床に立てない: " + (p[0] - CX) + "," + (p[1] - CZ));
            T.check(Paths.walk(p[0] < CX + GoblinFortLayout.PK_U ? pkOut : start, p[0], p[1], 0) >= 0, "広場から " + (p[0] - CX) + "," + (p[1] - CZ) + " へ歩いて行けない");
            T.check(WorldShape.height(p[0], p[1]) > f + 10, "部屋の上に岩山が無い: " + (p[0] - CX) + "," + (p[1] - CZ));
        }
        for (int[] p : new int[][] {{CX + BU, CZ + 36}, {CX - 16, CZ + 36}, {CX - 16, CZ}}) {
            boolean roof = false;
            for (int y = f + 2; y <= g + 30; y++) if (WorldShape.solid(WorldShape.blockAt(p[0], y, p[1]))) roof = true;
            T.check(roof, "天井が無い: " + (p[0] - CX) + "," + (p[1] - CZ));
        }
        T.check(WorldShape.blockAt(CX + BU, f, CZ + 66).is(Blocks.GOLD_BLOCK), "宝の間の金の床が無い");
        int fu = CX + GoblinFortLayout.FACE_U;
        T.check(WorldShape.blockAt(fu + 1, g + 6, CZ).is(Blocks.SPRUCE_LOG) && WorldShape.blockAt(fu + 1, g + 7, CZ).is(Blocks.SKELETON_SKULL), "門の横木と頭骨が無い");
        for (int y = g + 1; y <= g + 4; y++) T.check(WorldShape.blockAt(fu, y, CZ).isAir(), "崖の門が開いていない: y=" + y);
        T.check(WorldShape.solid(WorldShape.blockAt(fu - 2, g + 8, CZ)), "門の上が崖でない");
        T.check(WorldShape.blockAt(CX - 16, f + 1, CZ - 4).is(Blocks.ANVIL), "工房の金床が無い");
        // 前室からの通路の口(広間 1 の東の壁際)は、段差も無く空いている(2026-11-27: 鉄くずの山で塞がっていた)
        for (int u = -8; u <= -2; u++) for (int v = -1; v <= 1; v++) for (int y = f + 1; y <= f + 3; y++)
            T.check(WorldShape.blockAt(CX + u, y, CZ + v).isAir(), "広間 1 の口が塞がっている: " + u + "," + v + " y=" + y);
        boolean crystal = false;
        for (int y = f + 2; y <= f + 14; y++) if (WorldShape.blockAt(CX + BU, y, CZ + 36).is(Blocks.SEA_LANTERN)) crystal = true;
        T.check(crystal, "主の間の結晶の灯りが無い");
        T.check(GoblinFortLayout.inside(CX + BU, f + 1, CZ + 36) && !GoblinFortLayout.inside(en[0], en[1], en[2]), "中の判定");
        helper.succeed();
    }

    /** 進行の定義: 段の部屋と通路が間取りにある、レベル 5〜7、広間 2 の最後に戦頭、主は首領、一覧に入っている。 */
    @GameTest(template = "empty")
    public static void goblinFortStagesMatchPlan(GameTestHelper helper) {
        DungeonDef def = DungeonDef.goblinFort();
        T.check(def.stages().size() == 3 && def.rewardLevel() == 7, "段の数と報酬のレベル");
        DungeonLayout.Plan plan = GoblinFortLayout.PLAN;
        for (int i = 0; i < def.stages().size(); i++) {
            DungeonDef.Stage st = def.stages().get(i);
            T.check(plan.room(st.room()) != null && plan.corridor(st.enter()) != null && plan.corridor(st.exit()) != null, st.room() + " の部屋か通路が間取りに無い");
            if (i > 0) T.check(st.enter().equals(def.stages().get(i - 1).exit()), "段のつながり: " + st.room());
            for (var wave : st.waves()) for (DungeonDef.Group grp : wave) T.check(grp.level() >= 5 && grp.level() <= 7, grp.mob() + " のレベル");
        }
        var hall2 = def.stages().get(1).waves();
        // 広間 2 の最後の前に戦頭、最後に中ボス 晶掘りの大土竜(2026-11-27)
        T.check(hall2.get(hall2.size() - 2).get(0).mob().equals(Mmmo.id(GoblinWarlord.ID)), "広間 2 の最後の前に戦頭が居ない");
        T.check(hall2.get(hall2.size() - 1).get(0).mob().equals(Mmmo.id(com.mmmo.mob.kinds.CrystalMole.ID)), "広間 2 の最後に中ボスが居ない");
        T.check(def.stages().get(2).waves().get(0).get(0).mob().equals(Mmmo.id(GoblinChief.ID)), "主が首領でない");
        T.check(Dungeons.byId(GoblinFortLayout.ID) == Dungeons.GOBLIN_FORT, "ダンジョンの一覧");
        helper.succeed();
    }

    /** 首領: 技 8 種 + 咆哮、全部の時刻が表にある。体力が半分を切ると第二形態で速くなる。ボスカードがある。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "leafe_bosses")
    public static void chiefPhaseChange(GameTestHelper helper) {
        GoblinChief c = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN_CHIEF.get(), 3.5F, 2F, 3.5F);
        c.setMobLevel(7);
        c.applyStats(true);
        T.check(c.moveGoal().moves().size() == 9, "技の数: " + c.moveGoal().moves().size());
        for (Move m : c.moveGoal().moves()) T.check(MoveTimings.of(GoblinChief.ID, m.anim(), null) != null, m.id + " の時刻が表に無い");
        var card = com.mmmo.loot.BossCards.create(com.mmmo.loot.BossCards.CHIEF);
        T.check(card.joker() && card.lines().size() == 2, "首領のカード: " + card);
        double base = c.getAttributeValue(Attributes.MOVEMENT_SPEED);
        c.setHealth(c.getMaxHealth() * 0.45F);
        helper.runAfterDelay(3, () -> {
            T.check(c.phase() == 2, "半分を切っても第二形態にならない");
            T.near(c.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + GoblinChief.PHASE2), 1e-6, "第二形態の速さ");
            c.discard();
            helper.succeed();
        });
    }

    /** 弱点は胸の結晶: 閉じている時は 1 倍、崩れの間は正面から 2 倍(崩れの倍率に乗る)。背中は 1 倍。 */
    @GameTest(template = "empty", batch = "leafe_bosses")
    public static void chiefChestWeakness(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "goblin_chief");
        GoblinChief c = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN_CHIEF.get(), 4.5F, 2F, 4.5F);
        c.setMobLevel(40);
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        Vec3 fw = Vec3.directionFromRotation(0F, c.yBodyRot);
        p.moveTo(c.getX() + fw.x * 4, c.getY(), c.getZ() + fw.z * 4);
        T.near(loss(c, src, 4F), 4F, 1e-3, "閉じた結晶の正面");
        c.breakStance(null);
        T.near(loss(c, src, 4F), 4F * (GoblinChief.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "むき出しの結晶の正面");
        p.moveTo(c.getX() - fw.x * 4, c.getY(), c.getZ() - fw.z * 4);
        T.near(loss(c, src, 4F), 4F * MmmoMob.BREAK_DAMAGE_MULT, 1e-3, "崩れの背中");
        c.discard();
        helper.succeed();
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }

    /** 三連の叩きつけ(第二形態): 前へ並ぶ 3 つの赤い円。呼び声: ゴブリン 2 匹(呼ばれた印・レベル −2)。 */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "leafe_bosses")
    public static void chiefQuakeAndCall(GameTestHelper helper) {
        GoblinChief c = helper.spawn(ModEntityTypes.GOBLIN_CHIEF.get(), 3.5F, 2F, 2.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 8.5F);
        c.setMobLevel(7);
        Telegraphs.last = null;
        helper.runAfterDelay(2, () -> {
            c.forceTarget(foe);
            c.enterPhase2();
            T.check(c.moveGoal().force("quake"), "三連の叩きつけが無い");
        });
        boolean[] stage = {false};
        helper.succeedWhen(() -> {
            if (!stage[0]) {
                if (c.moveGoal().current() == null || !"quake".equals(c.moveGoal().current().id) || c.areas().size() < 3)
                    throw new GameTestAssertException("まだ 3 つの円が出ない");
                for (int n = 0; n < 3; n++) {
                    Area a = c.areas().get(n);
                    T.check(a.shape() == Area.Shape.CIRCLE && Math.abs(a.a() - GoblinChief.QUAKE_R) < 1e-3, n + " 番目の円の形");
                }
                T.check(c.areas().get(2).origin().distanceTo(c.areas().get(0).origin()) > GoblinChief.QUAKE_STEP * 1.9, "円が前へ並ばない");
                stage[0] = true;
                c.moveGoal().interrupt();
                T.check(c.moveGoal().force("call"), "呼び声が無い");
                throw new GameTestAssertException("呼び声を待つ");
            }
            var kids = helper.getLevel().getEntitiesOfClass(Goblin.class, new AABB(c.blockPosition()).inflate(12), b -> b.summoned());
            if (kids.size() < GoblinChief.CALL) throw new GameTestAssertException("まだ子分が出ない");
            for (Goblin b : kids) {
                T.check(b.mobLevel() == 7 - GoblinChief.CALL_LEVEL_DROP, "子分のレベル");
                b.discard();
            }
            c.discard();
            foe.discard();
        });
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int f = GoblinFortLayout.floorY(), g = GoblinFortLayout.ground();
            ImageIO.write(SilvaraGameTests.iso(CX - 20, CZ + 28, 84, f - 4, g + 22, false, 4), "png", new File(dir, "goblin_fort_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX - 20, CZ + 28, 84, f - 4, g + 22, true, 4), "png", new File(dir, "goblin_fort_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(CX - 20, CZ + 28, 84, f - 2, f + 4, false, 4), "png", new File(dir, "goblin_fort_low.png"));
            ImageIO.write(SilvaraGameTests.iso(CX + 52, CZ + 6, 22, g - 4, g + 18, false, 7), "png", new File(dir, "goblin_fort_gate.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("地下砦の絵を書けない: {}", e.toString());
        }
    }
}
