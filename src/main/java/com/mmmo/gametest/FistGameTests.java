package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.Crit;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.loot.GearIds;
import com.mmmo.mob.kinds.Goblin;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillOwners;
import com.mmmo.skill.summon.FistPose;
import com.mmmo.skill.summon.GiantFist;
import com.mmmo.skill.summon.GiantFists;
import com.mmmo.skill.summon.Summons;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 巨き拳(召喚士の専用スキル。2026-11-26): 拳の姿の純関数、呼ぶ・連撃の順・攻撃ごとのマナ・通常攻撃として数える・走りの飛びかかり・しまう。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class FistGameTests {

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    @GameTest(template = "empty", batch = "fists", timeoutTicks = 20)
    public static void fistPoseShape(GameTestHelper helper) {
        // 手元 ⇄ 世界の向きが戻る・南向きの右は西
        Vec3 v = new Vec3(1.3, 0.7, -2.1);
        for (float yaw : new float[] {0F, 37F, 90F, -140F}) {
            Vec3 back = FistPose.toLocal(FistPose.toWorld(v, yaw), yaw);
            T.check(back.distanceTo(v) < 1e-6, "向きが戻らない: " + yaw);
        }
        T.check(FistPose.toWorld(new Vec3(1, 0, 0), 0F).distanceTo(new Vec3(-1, 0, 0)) < 1e-6, "南向きの右が西でない");
        // 構え: 左は左、右は右。長さを過ぎたら構え
        T.check(FistPose.idle(0, 0).pos().x < 0 && FistPose.idle(1, 0).pos().x > 0, "構えの左右");
        for (FistPose.Move m : FistPose.Move.values())
            T.check(FistPose.at(m, 1, m.length, 0, null).pos().equals(FistPose.idle(1, 0).pos()), m + " の後が構えでない");
        // 突きは当たりの時に伸び切る・叩きつけは振り上げて前の地面へ・薙ぎ払いは輪の上
        T.check(near(FistPose.at(FistPose.Move.JAB, 1, FistPose.Move.JAB.hit, 0, null).pos().z, FistPose.JAB_REACH), "突きが伸びない");
        T.check(FistPose.at(FistPose.Move.SLAM, 0, 10, 0, null).pos().y >= FistPose.SLAM_TOP, "振り上げない");
        Vec3 slam = FistPose.at(FistPose.Move.SLAM, 0, FistPose.Move.SLAM.hit, 0, null).pos();
        T.check(slam.y < 0.5 && near(slam.z, FistPose.SLAM_FRONT), "叩きつけの所: " + slam);
        Vec3 sweep = FistPose.at(FistPose.Move.SWEEP, 1, FistPose.Move.SWEEP.hit, 0, null).pos();
        T.check(Math.abs(Math.hypot(sweep.x, sweep.z) - FistPose.SWEEP_R) < 1e-6, "薙ぎ払いが輪の上でない");
        // 飛びかかりは当たりの時に先へ着く
        Vec3 aim = new Vec3(0.5, 1, 7);
        T.check(FistPose.at(FistPose.Move.LUNGE, 1, FistPose.Move.LUNGE.hit, 0, aim).pos().distanceTo(aim) < 1, "飛びかかりが先に着かない");
        helper.succeed();
    }

    private static ServerPlayer summoner(GameTestHelper helper, String name) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        GiantFists.clear(p);
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.SUMMONER);
        Progression.setLevel(p, 30);
        p.moveTo(helper.absoluteVec(new Vec3(4.5, 2, 1.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        p.setSprinting(false);
        return p;
    }

    @GameTest(template = "empty", batch = "fists", timeoutTicks = 200)
    public static void giantFistsCombo(GameTestHelper helper) {
        ServerPlayer p = summoner(helper, "giant_fists");
        helper.onEachTick(() -> GiantFists.tick(p));   // 偽のプレイヤーは毎 tick の出来事が来ない
        // 召喚士だけの専用スキル(枠に固定せず本で覚える)
        SkillDef def = SkillDefs.of("summon_fists");
        T.check(def != null && Summons.EFFECT.equals(def.effect()) && GiantFists.SPELL.equals(def.spell()) && def.mana() == 0, "スキルの定義");
        T.check(ClassDefs.of(ClassDefs.SUMMONER).exclusive().contains("summon_fists") && !SkillOwners.allowed(ClassDefs.KNIGHT, "summon_fists"), "召喚士の専用でない");
        // 呼ぶ: 両隣に 2 つ
        T.check(Summons.check(p, def) == null && Summons.cast(helper.getLevel(), p, def, HitGrade.HEAVY) == 1, "呼べない");
        GiantFist left = GiantFists.fist(p, 0), right = GiantFists.fist(p, 1);
        T.check(left != null && right != null && GiantFists.active(p) && GiantFists.owned(p), "拳が出ない");
        T.check(helper.getLevel().getEntitiesOfClass(GiantFist.class, p.getBoundingBox().inflate(8)).size() == 2, "拳の数");
        // 通常攻撃として数える(会心・装備の通常攻撃の補正)
        var src = helper.getLevel().damageSources().source(DamageTypes.PLAYER_ATTACK, right, p);
        T.check(Crit.isOurAttack(src) && GearIds.isNormal(src), "通常攻撃として数えない");
        // 連撃: 右の突き → 左の突き → アッパー(右)→ 薙ぎ払い → 叩きつけ。攻撃のたびにマナ 4・4・6・6・10
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 4.5F, 2F, 4.5F);
        g.setMobLevel(30);
        g.setHealth(g.getMaxHealth());
        MagicData magic = MagicData.getPlayerMagicData(p);
        magic.setMana(100);
        float hp = g.getHealth();
        T.check(GiantFists.attack(p) && right.move() == FistPose.Move.JAB && left.move() == FistPose.Move.IDLE, "1 撃目が右の突きでない");
        T.check(near(magic.getMana(), 96), "突きのマナ: " + magic.getMana());
        // 動きの途中の押下は覚えておき、空いたら出す
        T.check(GiantFists.attack(p) && near(magic.getMana(), 96), "途中で次が出た");
        helper.runAfterDelay(9, () -> {
            T.check(!g.isAlive() || g.getHealth() < hp, "突きが当たらない");
            T.check(left.move() == FistPose.Move.JAB && near(magic.getMana(), 92), "2 撃目が左の突きでない: " + left.move() + " " + magic.getMana());
        });
        helper.runAfterDelay(16, () -> {
            T.check(GiantFists.attack(p) && right.move() == FistPose.Move.UPPER && left.move() == FistPose.Move.JAB && near(magic.getMana(), 86), "3 撃目がアッパーでない");
        });
        helper.runAfterDelay(28, () -> {
            T.check(GiantFists.attack(p) && left.move() == FistPose.Move.SWEEP && right.move() == FistPose.Move.SWEEP && near(magic.getMana(), 80), "4 撃目が薙ぎ払いでない");
        });
        helper.runAfterDelay(42, () -> {
            T.check(GiantFists.attack(p) && right.move() == FistPose.Move.SLAM && near(magic.getMana(), 70), "5 撃目が叩きつけでない");
            T.check(GiantFists.combo(p) == 0, "5 撃の後に 1 撃目へ戻らない");
        });
        // マナが足りなければ出ない(段も進まない)
        helper.runAfterDelay(66, () -> {
            magic.setMana(2);
            T.check(GiantFists.attack(p) && right.move() == FistPose.Move.SLAM && GiantFists.combo(p) == 0 && near(magic.getMana(), 2), "マナが無いのに出た");
        });
        // 走りながら = 前の敵へ両方で飛びかかる(マナ 8)
        helper.runAfterDelay(76, () -> {
            magic.setMana(100);
            g.discard();
            Goblin g2 = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 4.5F, 2F, 9.5F);
            g2.setMobLevel(30);
            p.setSprinting(true);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, g2.position().add(0, 0.8, 0));
            T.check(GiantFists.attack(p) && left.move() == FistPose.Move.LUNGE && right.move() == FistPose.Move.LUNGE && near(magic.getMana(), 92), "飛びかからない");
            float hp2 = g2.getHealth();
            helper.runAfterDelay(FistPose.Move.LUNGE.hit + 2, () -> {
                T.check(!g2.isAlive() || g2.getHealth() < hp2, "飛びかかりが当たらない");
                // 召喚士でなくなるとしまう
                Progression.assignClass(p, ClassDefs.KNIGHT);
                helper.runAfterDelay(2, () -> {
                    T.check(!GiantFists.active(p) && helper.getLevel().getEntitiesOfClass(GiantFist.class, p.getBoundingBox().inflate(16)).isEmpty(), "しまわない");
                    helper.succeed();
                });
            });
        });
    }

    /** 狙う向きへ打ち、体の向きは変えない(2026-11-26「殴るたびに向きが後ろへ回る」の直し)。 */
    @GameTest(template = "empty", batch = "fists", timeoutTicks = 60)
    public static void fistsAimWithoutTurning(GameTestHelper helper) {
        ServerPlayer p = summoner(helper, "fists_aim");
        helper.onEachTick(() -> GiantFists.tick(p));
        SkillDef def = SkillDefs.of("summon_fists");
        T.check(Summons.cast(helper.getLevel(), p, def, HitGrade.HEAVY) == 1, "呼べない");
        // 体は南(yaw 0)、狙いは西(yaw 90)。西に置いたゴブリンへ右の突きが当たる
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 2.0F, 2F, 1.5F);
        g.setMobLevel(30);
        g.setHealth(g.getMaxHealth());
        float hp = g.getHealth();
        MagicData.getPlayerMagicData(p).setMana(100);
        T.check(GiantFists.attack(p, 90F), "打てない");
        GiantFist right = GiantFists.fist(p, 1);
        T.check(right != null && Math.abs(right.baseYaw(p, 0F) - 90F) < 1e-3, "拳が狙う向きを向かない");
        helper.runAfterDelay(FistPose.Move.JAB.hit + 2, () -> {
            T.check(!g.isAlive() || g.getHealth() < hp, "狙う向きの敵に当たらない");
            T.check(p.getYRot() == 0F, "体の向きが変わった: " + p.getYRot());
            helper.runAfterDelay(FistPose.Move.JAB.length, () -> {
                T.check(Math.abs(right.baseYaw(p, 0F)) < 1e-3, "構えに戻ると持ち主の向きへ戻らない");
                GiantFists.clear(p);
                helper.succeed();
            });
        });
    }

    /** 足した攻撃(2026-11-27): 長押しの連打は左右交互・走りながら(近い)は挟み打ち(両方)・マナ 2・7。 */
    @GameTest(template = "empty", batch = "fists", timeoutTicks = 80)
    public static void giantFistsRapidAndClap(GameTestHelper helper) {
        ServerPlayer p = summoner(helper, "fists_rapid");
        helper.onEachTick(() -> GiantFists.tick(p));
        T.check(Summons.cast(helper.getLevel(), p, SkillDefs.of("summon_fists"), HitGrade.HEAVY) == 1, "呼べない");
        GiantFist left = GiantFists.fist(p, 0), right = GiantFists.fist(p, 1);
        MagicData magic = MagicData.getPlayerMagicData(p);
        magic.setMana(100);
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 4.5F, 2F, 3.9F);
        g.setMobLevel(30);
        g.setHealth(g.getMaxHealth());
        float hp = g.getHealth();
        T.check(GiantFists.attack(p, 0F, true) && right.move() == FistPose.Move.RAPID && near(magic.getMana(), 98), "連打の 1 発目が右でない");
        helper.runAfterDelay(GiantFists.RAPID_BUSY + 1, () -> {
            T.check(GiantFists.attack(p, 0F, true) && left.move() == FistPose.Move.RAPID && near(magic.getMana(), 96), "連打の 2 発目が左でない");
            T.check(GiantFists.combo(p) == 0, "連打で連撃の段が進んだ");
        });
        helper.runAfterDelay(20, () -> {
            T.check(!g.isAlive() || g.getHealth() < hp, "連打が当たらない");
            g.setHealth(g.getMaxHealth());
            net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 2, 3.9));
            g.teleportTo(at.x, at.y, at.z);   // 連打で押されて離れているので戻す
            p.setSprinting(true);
            T.check(GiantFists.attack(p, 0F) && left.move() == FistPose.Move.CLAP && right.move() == FistPose.Move.CLAP && near(magic.getMana(), 89), "挟み打ちでない: " + right.move());
            float hp2 = g.getHealth();
            helper.runAfterDelay(FistPose.Move.CLAP.hit + 2, () -> {
                T.check(!g.isAlive() || g.getHealth() < hp2, "挟み打ちが当たらない");
                helper.succeed();
            });
        });
    }

    /** アッパーは当てた敵を上へ浮かせる(ボスは浮かない)。 */
    @GameTest(template = "empty", batch = "fists", timeoutTicks = 80)
    public static void giantFistsUpperLaunches(GameTestHelper helper) {
        ServerPlayer p = summoner(helper, "fists_upper");
        p.moveTo(helper.absoluteVec(new Vec3(4.5, 0, 1.5)));   // 床の上(偽のプレイヤーは落ちない。小鬼と同じ高さで打つ)
        helper.onEachTick(() -> GiantFists.tick(p));
        T.check(Summons.cast(helper.getLevel(), p, SkillDefs.of("summon_fists"), HitGrade.HEAVY) == 1, "呼べない");
        MagicData.getPlayerMagicData(p).setMana(100);
        GiantFist right = GiantFists.fist(p, 1);
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 4.5F, 2F, 3.5F);
        g.setMobLevel(60);
        g.setHealth(g.getMaxHealth());
        T.check(GiantFists.attack(p, 0F), "1 撃目");
        helper.runAfterDelay(GiantFists.JAB_BUSY + 1, () -> T.check(GiantFists.attack(p, 0F), "2 撃目"));
        helper.runAfterDelay(2 * (GiantFists.JAB_BUSY + 1), () -> {
            net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 0, 3.5));
            g.teleportTo(at.x, at.y, at.z);   // 突きで押されて離れているので床の上へ戻す(落ちている間はアッパーが外れる)
            g.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            T.check(GiantFists.attack(p, 0F) && right.move() == FistPose.Move.UPPER, "3 撃目がアッパーでない: " + right.move());
        });
        helper.onEachTick(() -> {
            // 当たりの次の tick(小鬼の 1 tick 分の重さと空気の減りの後)
            if (right.move() == FistPose.Move.UPPER && (long) right.moveTime(0) == FistPose.Move.UPPER.hit + 1 && g.getDeltaMovement().y >= GiantFists.UPPER_LIFT * 0.8)
                helper.succeed();
        });
    }

    /** かがみながら = 掴み投げ: 右の拳が前の敵を掴んで持ち上げ、地面へ叩きつける(マナ 10)。 */
    @GameTest(template = "empty", batch = "fists", timeoutTicks = 80)
    public static void giantFistsGrabAndThrow(GameTestHelper helper) {
        ServerPlayer p = summoner(helper, "fists_grab");
        helper.onEachTick(() -> GiantFists.tick(p));
        T.check(Summons.cast(helper.getLevel(), p, SkillDefs.of("summon_fists"), HitGrade.HEAVY) == 1, "呼べない");
        MagicData magic = MagicData.getPlayerMagicData(p);
        magic.setMana(100);
        GiantFist right = GiantFists.fist(p, 1);
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 4.5F, 2F, 4.5F);
        g.setMobLevel(60);
        g.setHealth(g.getMaxHealth());
        float hp = g.getHealth();
        double y0 = g.getY();
        p.setShiftKeyDown(true);
        T.check(GiantFists.attack(p, 0F) && right.move() == FistPose.Move.GRAB && near(magic.getMana(), 90), "掴み投げでない: " + right.move());
        helper.runAfterDelay(FistPose.Move.GRAB.hit + 6, () -> {
            T.check(g.getUUID().equals(GiantFists.grabbed(p)), "掴まない");
            T.check(g.getY() > y0 + 1.0, "持ち上げない: " + (g.getY() - y0));
        });
        helper.runAfterDelay(FistPose.GRAB_SLAM + 2, () -> {
            T.check(GiantFists.grabbed(p) == null, "放さない");
            T.check(!g.isAlive() || g.getHealth() < hp, "叩きつけが当たらない");
            p.setShiftKeyDown(false);
            helper.succeed();
        });
    }
}
