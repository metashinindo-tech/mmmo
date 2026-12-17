package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.AshBoneGuard;
import com.mmmo.mob.kinds.CoinBoneHound;
import com.mmmo.mob.kinds.PageScribe;
import com.mmmo.mob.kinds.SunkenAshKing;
import com.mmmo.mob.kinds.StarRam;
import com.mmmo.world.ThroneSeal;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import com.mmmo.world.Altars;
import com.mmmo.world.Continent;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 灰都の骨の雑魚(灰骨の衛兵・頁骨の書記・硬貨骨の猟犬)と裏ボス「灰に沈む王」(2026-11-29)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AshBoneGameTests {

    private static void allTimed(String id, java.util.List<Move> moves) {
        for (Move mv : moves) T.check(MoveTimings.of(id, mv.anim(), null) != null, id + " の " + mv.id + " の時刻が表に無い");
    }

    /** 衛兵: 前からの傷は門の盾で減り、後ろからは減らない。2 連の斬りが当たる。倒れると肋の火が弾けて周りを焼く。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "ashbone")
    public static void guardShieldComboAndBurst(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "ashbone_guard");
        AshBoneGuard g = helper.spawn(ModEntityTypes.ASH_BONE_GUARD.get(), 4.5F, 2F, 4.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4.5F, 2F, 6.5F);
        allTimed(AshBoneGuard.ID, g.moveGoal().moves());
        T.check(g.moveGoal().moves().size() == 2, "技の数: " + g.moveGoal().moves().size());
        // 前(体の向き)と後ろから打った時の倍率
        Vec3 c = g.position(), f = Vec3.directionFromRotation(0F, g.yBodyRot);
        pl.moveTo(c.x + f.x * 2, c.y, c.z + f.z * 2);
        float wf = g.weakness(helper.getLevel().damageSources().playerAttack(pl));
        pl.moveTo(c.x - f.x * 2, c.y, c.z - f.z * 2);
        float wb = g.weakness(helper.getLevel().damageSources().playerAttack(pl));
        T.check(wf == AshBoneGuard.FRONT_MULT && wb == 1F, "門の盾の倍率: 前 " + wf + " 後ろ " + wb);
        float max = golem.getHealth();
        var tm = MoveTimings.of(AshBoneGuard.ID, "combo", null);
        float[] h0 = {max};
        boolean[] hit = {false};
        helper.runAfterDelay(2, () -> {
            g.forceTarget(golem);
            T.check(g.moveGoal().force("combo"), "斬りが無い");
        });
        helper.onEachTick(() -> {
            var cur = g.isAlive() ? g.moveGoal().current() : null;
            if (cur == null || !cur.id.equals("combo")) return;
            int el = g.moveGoal().elapsed();
            if (el == tm.windup() - 1) h0[0] = golem.getHealth();
            if (el == tm.windup() + AshBoneGuard.CUT2 + 3 && golem.getHealth() < h0[0]) hit[0] = true;
        });
        helper.runAfterDelay(80, () -> {
            T.check(hit[0], "斬りが当たらない");
            golem.setHealth(golem.getMaxHealth());
            golem.clearFire();
            golem.moveTo(g.getX() + 1.0, g.getY(), g.getZ());
            g.hurt(helper.getLevel().damageSources().playerAttack(pl), 1e6F);
        });
        helper.runAfterDelay(84, () -> {
            T.check(!g.isAlive(), "倒れない");
            T.check(golem.getHealth() < golem.getMaxHealth() || golem.getRemainingFireTicks() > 0, "肋の火が弾けない");
            golem.discard();
            helper.succeed();
        });
    }

    /** 書記: 書いた火の文字は SCRIPT_DELAY 後に燃え上がり、中の相手を焼く。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "ashbone")
    public static void scribeScriptIgnitesLater(GameTestHelper helper) {
        PageScribe s = helper.spawn(ModEntityTypes.PAGE_SCRIBE.get(), 2.5F, 2F, 2.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 2.5F, 2F, 9.5F);
        allTimed(PageScribe.ID, s.moveGoal().moves());
        T.check(s.moveGoal().moves().size() == 3, "技の数: " + s.moveGoal().moves().size());
        T.check(PageScribe.scriptSpots(Vec3.ZERO, 3, 3, 0).size() == 3, "文字の数");
        var tm = MoveTimings.of(PageScribe.ID, "script", null);
        float max = golem.getHealth();
        helper.runAfterDelay(2, () -> {
            s.forceTarget(golem);
            T.check(s.moveGoal().force("script"), "火の文字が無い");
        });
        int fire = 4 + tm.windup();
        helper.runAfterDelay(fire + PageScribe.SCRIPT_DELAY - 6, () -> T.check(golem.getHealth() == max, "文字が燃え上がる前に傷が入る"));
        helper.runAfterDelay(fire + PageScribe.SCRIPT_DELAY + 4, () -> {
            T.check(golem.getHealth() < max, "火の文字が燃え上がらない");
            golem.discard();
            s.discard();
            helper.succeed();
        });
    }

    /** 猟犬: 硬貨撒きが周りに当たる。仲間が打たれると群れが向かう。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "ashbone")
    public static void houndShardsAndPack(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "ashbone_hound");
        CoinBoneHound a = helper.spawn(ModEntityTypes.COIN_BONE_HOUND.get(), 3.5F, 2F, 3.5F);
        CoinBoneHound b = helper.spawnWithNoFreeWill(ModEntityTypes.COIN_BONE_HOUND.get(), 7.5F, 2F, 7.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 5.0F, 2F, 3.5F);
        helper.onEachTick(() -> {
            if (golem.isAlive() && golem.getHealth() < 20) golem.setHealth(golem.getMaxHealth());
        });
        allTimed(CoinBoneHound.ID, a.moveGoal().moves());
        T.check(a.moveGoal().moves().size() == 3, "技の数: " + a.moveGoal().moves().size());
        a.hurt(helper.getLevel().damageSources().playerAttack(pl), 1F);
        T.check(b.getTarget() == pl, "群れが向かわない");
        var tm = MoveTimings.of(CoinBoneHound.ID, "howl", null);
        float[] h0 = {golem.getHealth()};
        boolean[] hit = {false};
        helper.runAfterDelay(2, () -> {
            a.forceTarget(golem);
            T.check(a.moveGoal().force("howl"), "硬貨撒きが無い");
        });
        helper.onEachTick(() -> {
            var cur = a.moveGoal().current();
            if (cur == null || !cur.id.equals("howl")) return;
            int el = a.moveGoal().elapsed();
            if (el == tm.windup() - 1) h0[0] = golem.getHealth();
            if (el == tm.windup() + 2 && golem.getHealth() < h0[0]) hit[0] = true;
        });
        helper.runAfterDelay(120, () -> {
            T.check(hit[0], "硬貨撒きが当たらない");
            golem.discard();
            a.discard();
            b.discard();
            helper.succeed();
        });
    }

    /** 王: 技 12 種 + 沈む・咆哮の時刻が表にある。押しても動かない。体力 5 割で沈み(第二形態)、2.5 割で青い炎(第三形態)。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "ashbone_king1")
    public static void kingStaysAndChangesForm(GameTestHelper helper) {
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 8.5F);
        allTimed(SunkenAshKing.ID, k.moveGoal().moves());
        T.check(k.moveGoal().moves().size() == 19, "技の数: " + k.moveGoal().moves().size());
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 8.5F, 2F, 16.5F);   // 強いて出す技は狙う相手が要る
        helper.onEachTick(() -> {
            if (golem.isAlive()) golem.setHealth(golem.getMaxHealth());
        });
        Vec3[] at = {null};
        helper.runAfterDelay(6, () -> {
            at[0] = k.position();
            k.push(3, 0, 3);
            k.knockback(5, 1, 1);
        });
        helper.runAfterDelay(20, () -> {
            double moved = Math.hypot(k.getX() - at[0].x, k.getZ() - at[0].z);
            T.check(moved < 0.1, "王が動いた: " + moved);
            T.check(k.loopOverride() == null, "第一形態で沈んでいる");
            k.forceTarget(golem);
            k.setHealth(k.getMaxHealth() * 0.45F);
        });
        helper.runAfterDelay(24, () -> {
            T.check(k.phase() == 2 && "idle_sunk".equals(k.loopOverride()), "体力 5 割で沈まない");
            T.check(k.moveGoal().current() != null && k.moveGoal().current().id.equals("sink"), "沈む動きにならない");
            T.check(!k.blue(), "早く青くなった");
            k.setHealth(k.getMaxHealth() * 0.2F);
        });
        helper.runAfterDelay(28, () -> {
            T.check(k.blue(), "体力 2.5 割で青い炎にならない");
            T.check(k.moveGoal().current() != null && k.moveGoal().current().id.equals("doom"), "青い炎ですぐ終焉にならない");
            T.check(k.moveCooldownScale() < 1.0, "青い炎で技の間が縮まない");
            golem.discard();
            k.discard();
            helper.succeed();
        });
    }

    /** 王: 掴み上げは前の相手を手の所へ持ち上げ、掴んでいる間に王へ傷を入れると放す。叩きつけの後は地のひびが残り、手首が弱点。 */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "ashbone_king2")
    public static void kingGrabAndSlam(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "ashbone_king");
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 2.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 8.5F, 2F, 8.5F);
        var grab = MoveTimings.of(SunkenAshKing.ID, "grab", null);
        helper.onEachTick(() -> {
            if (golem.isAlive()) golem.setHealth(golem.getMaxHealth());
        });
        helper.runAfterDelay(2, () -> {
            k.forceTarget(golem);
            T.check(k.moveGoal().force("grab"), "掴み上げが無い");
        });
        int held = 4 + grab.windup() + grab.active() + 4;
        helper.runAfterDelay(held, () -> {
            T.check(k.grabbed() == golem, "掴まない");
            T.check(golem.position().distanceTo(k.handPos()) < 1.5, "手の所に持ち上げない: " + golem.position().distanceTo(k.handPos()));
            k.invulnerableTime = 0;
            k.hurt(helper.getLevel().damageSources().playerAttack(pl), k.getMaxHealth() * 0.08F);
        });
        helper.runAfterDelay(held + 2, () -> T.check(k.grabbed() == null, "傷を入れても放さない"));
        int t2 = held + grab.recover() + 6;
        var slam = MoveTimings.of(SunkenAshKing.ID, "slam", null);
        helper.runAfterDelay(t2, () -> {
            golem.moveTo(k.getX(), k.getY(), k.getZ() + 6);
            k.forceTarget(golem);
            T.check(k.moveGoal().force("slam"), "叩きつけが無い");
        });
        helper.runAfterDelay(t2 + 2 + slam.windup() + slam.active() + 3, () -> {
            T.check(k.fissures() == 1, "地のひびが残らない: " + k.fissures());
            T.check("wrist".equals(k.openWeakness()), "叩きつけの後に手首が弱点にならない: " + k.openWeakness());
            golem.discard();
            k.discard();
            helper.succeed();
        });
    }

    /** 王: 手下を呼ぶ(第一形態は衛兵 2、第二形態は書記と猟犬も。上限 SUMMON_CAP)。胸の炉の光の間は炉が弱点。 */
    @GameTest(template = "empty", timeoutTicks = 500, batch = "ashbone_king3")
    public static void kingSummonAndCore(GameTestHelper helper) {
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 4.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 8.5F, 2F, 12.5F);
        var sm = MoveTimings.of(SunkenAshKing.ID, "summon", null);
        helper.onEachTick(() -> {
            if (golem.isAlive()) golem.setHealth(golem.getMaxHealth());
        });
        helper.runAfterDelay(2, () -> {
            k.forceTarget(golem);
            T.check(k.moveGoal().force("summon"), "呼び出しが無い");
        });
        int t1 = 4 + sm.windup() + 2;
        helper.runAfterDelay(t1, () -> {
            T.check(k.minions() == 2 && helper.getLevel().getEntitiesOfClass(AshBoneGuard.class, k.getBoundingBox().inflate(40)).size() == 2, "第一形態の手下(衛兵 2): " + k.minions());
            k.setHealth(k.getMaxHealth() * 0.45F);
        });
        helper.runAfterDelay(t1 + 2, () -> {
            T.check(k.summonList().size() == 3, "第二形態の手下の並び");
            T.check(k.callMinions(k.summonList()) == SunkenAshKing.SUMMON_CAP - 2, "手下が上限を超える");
            T.check(!helper.getLevel().getEntitiesOfClass(PageScribe.class, k.getBoundingBox().inflate(40)).isEmpty()
                    || !helper.getLevel().getEntitiesOfClass(CoinBoneHound.class, k.getBoundingBox().inflate(40)).isEmpty(), "第二形態で書記か猟犬が出ない");
            for (com.mmmo.mob.MmmoMob g : helper.getLevel().getEntitiesOfClass(com.mmmo.mob.MmmoMob.class, k.getBoundingBox().inflate(40), e -> e != k)) g.discard();
        });
        int t2 = t1 + sm.active() + sm.recover() + 6;
        var bm = MoveTimings.of(SunkenAshKing.ID, "beam", null);
        boolean[] core = {false};
        helper.runAfterDelay(t2, () -> {
            k.forceTarget(golem);
            T.check(k.moveGoal().force("beam"), "炉の光が無い");
        });
        helper.onEachTick(() -> {
            var cur = k.isAlive() ? k.moveGoal().current() : null;
            if (cur != null && cur.id.equals("beam") && k.moveGoal().elapsed() == bm.windup() + 5) core[0] = "core".equals(k.openWeakness());
        });
        helper.runAfterDelay(t2 + 260, () -> {
            T.check(core[0], "炉の光の間に炉が弱点にならない");
            golem.discard();
            k.discard();
            helper.succeed();
        });
    }

    /** 王: 連続の叩きつけは 4 回打ち(相手を追う)、終わると手首が弱点。 */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "ashbone_king4")
    public static void kingPoundFourTimes(GameTestHelper helper) {
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 2.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 8.5F, 2F, 9.5F);
        int[] drops = {0};
        float[] last = {golem.getMaxHealth()};
        helper.onEachTick(() -> {
            if (!golem.isAlive()) return;
            if (golem.getHealth() < last[0]) drops[0]++;
            golem.setHealth(golem.getMaxHealth());
            golem.invulnerableTime = 0;
            last[0] = golem.getMaxHealth();
        });
        var tm = MoveTimings.of(SunkenAshKing.ID, "pound", null);
        helper.runAfterDelay(2, () -> {
            k.forceTarget(golem);
            T.check(k.moveGoal().force("pound"), "連続の叩きつけが無い");
        });
        String[] weak = {""};
        helper.onEachTick(() -> {
            var cur = k.isAlive() ? k.moveGoal().current() : null;
            if (cur != null && cur.id.equals("pound") && k.moveGoal().elapsed() == tm.windup() + tm.active() + 3) weak[0] = k.openWeakness();
        });
        helper.runAfterDelay(4 + tm.windup() + tm.active() + 8, () -> {
            T.check(drops[0] >= 4, "4 回当たらない: " + drops[0]);
            T.check("wrist".equals(weak[0]), "後に手首が弱点にならない: " + weak[0]);
            golem.discard();
            k.discard();
            helper.succeed();
        });
    }

    /** 王: 床崩しは範囲の床を穴にし(王のすぐ周りは残す)、穴に落ちた相手は焼かれて床へ戻され、時間で床が戻る。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "ashbone_king5")
    public static void kingFloorCollapses(GameTestHelper helper) {
        for (int x = -2; x <= 18; x++) for (int z = -2; z <= 18; z++) helper.setBlock(new net.minecraft.core.BlockPos(x, 1, z), Blocks.STONE);
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 8.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 16.5F, 2F, 8.5F);
        helper.runAfterDelay(4, () -> {
            Vec3 h = k.home();
            int n = k.collapse(java.util.List.of(com.mmmo.mob.fx.Area.ring(h, 6.5, 9.5), com.mmmo.mob.fx.Area.circle(h, 3)), 60);
            T.check(n > 0 && k.collapsedBlocks() > 0, "床が崩れない");
            T.check(helper.getBlockState(new net.minecraft.core.BlockPos(8, 1, 0)).isAir(), "範囲の床が穴にならない");
            T.check(!helper.getBlockState(new net.minecraft.core.BlockPos(8, 1, 8)).isAir(), "王の足元が崩れた");
            T.check(!helper.getBlockState(new net.minecraft.core.BlockPos(16, 1, 16)).isAir(), "範囲の外が崩れた");
            golem.moveTo(k.getX(), k.getY() - 2.5, k.getZ() - 8);
        });
        float max = golem.getMaxHealth();
        helper.runAfterDelay(4 + SunkenAshKing.PIT_GRACE + 6, () -> {
            T.check(golem.getHealth() < max, "穴の底で焼かれない");
            T.check(golem.getY() >= k.home().y - 0.6, "穴から床へ戻されない: " + golem.getY());
        });
        helper.runAfterDelay(4 + 60 + 4, () -> {
            T.check(k.collapsedBlocks() == 0, "床が戻らない");
            T.check(helper.getBlockState(new net.minecraft.core.BlockPos(8, 1, 0)).is(Blocks.STONE), "戻った床が元の塊でない");
            golem.discard();
            k.discard();
            helper.succeed();
        });
    }

    /** 王: 終焉は願いの灯の中の相手を焼かず、外を焼く。溜めの間に炉へ傷を入れると止まって崩れる。 */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "ashbone_king6")
    public static void kingDoomSafeLanterns(GameTestHelper helper) {
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 8.5F);
        IronGolem in = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 8.5F, 2F, 1.5F);
        IronGolem out = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 12.5F, 2F, 8.5F);
        var tm = MoveTimings.of(SunkenAshKing.ID, "doom", null);
        helper.runAfterDelay(2, () -> {
            k.forceTarget(out);
            k.enterBlue();
        });
        helper.runAfterDelay(8, () -> {
            T.check(k.moveGoal().current() != null && k.moveGoal().current().id.equals("doom"), "終焉にならない");
            T.check(k.safe().size() == SunkenAshKing.SAFE_COUNT, "願いの灯の数: " + k.safe().size());
            Vec3 s = k.safe().get(0).origin();
            in.setNoGravity(true);   // 場の外の宙に出ても落ちて傷を負わないように
            out.setNoGravity(true);
            in.moveTo(s.x, s.y, s.z);
            // 灯は場の外(隣の試験の建物)にも出る: 灯の中の相手が壁に埋まって息が詰まらないよう、体の場所を空ける
            for (net.minecraft.core.BlockPos b : net.minecraft.core.BlockPos.betweenClosed(net.minecraft.core.BlockPos.containing(in.getBoundingBox().minX, in.getBoundingBox().minY, in.getBoundingBox().minZ),
                    net.minecraft.core.BlockPos.containing(in.getBoundingBox().maxX, in.getBoundingBox().maxY, in.getBoundingBox().maxZ)))
                helper.getLevel().setBlock(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            out.moveTo(k.getX() + 4, k.getY(), k.getZ());
            T.check(!SunkenAshKing.inSafe(k.safe(), out.position()), "外の相手が灯の中");
        });
        float max = in.getMaxHealth();
        helper.runAfterDelay(8 + tm.windup() + 4, () -> {
            T.check(in.getLastHurtByMob() != k, "灯の中の相手が焼かれた");   // 場の外の宙で壁に埋まる傷は数えない
            T.check(!out.isAlive() || out.getHealth() < out.getMaxHealth(), "外の相手が焼かれない");
            in.discard();
            out.discard();
            k.discard();
            helper.succeed();
        });
    }

    /** 王: 終焉の溜めの間に炉へ傷を入れると止まり、崩れる。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "ashbone_king7")
    public static void kingDoomCanBeStopped(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "ashbone_doom");
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 8.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 8.5F, 2F, 14.5F);
        helper.runAfterDelay(2, () -> {
            k.forceTarget(golem);
            k.enterBlue();
        });
        helper.runAfterDelay(20, () -> {
            T.check(k.moveGoal().current() != null && k.moveGoal().current().id.equals("doom"), "終焉にならない");
            k.invulnerableTime = 0;
            k.hurt(helper.getLevel().damageSources().playerAttack(pl), k.getMaxHealth() * 0.07F);
        });
        helper.runAfterDelay(23, () -> {
            T.check(k.doomStopped() && k.safe().isEmpty(), "炉へ傷を入れても終焉が止まらない");
            golem.discard();
            k.discard();
            helper.succeed();
        });
    }

    /** 玉座の封印: 各地域のボス 5 体を倒した人だけが王のレイドへ行ける(2026-12-08 から王はレイド)。倒れた地域のボスの近くの人に記録が付く。 */
    @GameTest(template = "empty", timeoutTicks = 2400, batch = "ashbone_seal")
    public static void throneSealOpensForLords(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        ServerPlayer p = T.fakePlayer(helper, "ashbone_seal");
        EldaAltars.Altar a = EldaAltars.THRONE_PIT;
        int[] bs = EldaAltars.bossSpot(a);
        net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
        lv.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        Altars.reset();
        T.check(!ThroneSeal.unsealed(p) && ThroneSeal.defeated(p) == 0, "最初から封印が解けている");
        // 地域のボスが倒れると、近くの人に記録が付く(遠くの人には付かない)
        StarRam ram = helper.spawn(ModEntityTypes.STAR_RAM.get(), 4.5F, 2F, 4.5F);
        p.moveTo(ram.getX() + 3, ram.getY(), ram.getZ());
        ThroneSeal.creditNear(ram, List.of(p));
        ram.discard();
        T.check(ThroneSeal.defeated(p) == 1, "地域のボスを倒しても記録が付かない: " + ThroneSeal.defeated(p));
        helper.succeedWhen(() -> {
            if (!lv.isPositionEntityTicking(new BlockPos(bs[0], bs[1], bs[2]))) throw new GameTestAssertException("玉座の区画を読み込み中");
            long per = Altars.period(lv.getDayTime(), true), now = lv.getGameTime();
            p.moveTo(bs[0] + 4.5, bs[1], bs[2] + 4.5);
            Altars.tick(lv, true, per, now, List.of(p));
            T.check(Altars.bossOf(lv, a) == null, "封印が解けていないのに王が出た");
            for (String b : ThroneSeal.LORDS) ThroneSeal.credit(p, b);
            T.check(ThroneSeal.unsealed(p), "5 体倒しても封印が解けない");
            // 王はレイド(2026-12-08): 封印が解けた人は玉座の鐘から灰の場へ行ける。祭壇には出ない
            T.check(com.mmmo.world.Raids.ASH_THRONE.mayJoin(p) && com.mmmo.world.Raids.ASH_THRONE.level == 70, "封印が解けても灰の場へ行けない(レベル 70)");
            Altars.tick(lv, true, per, now, List.of(p));
            T.check(Altars.bossOf(lv, a) == null, "王が祭壇に出た(レイドで戦う)");
            Altars.reset();
        });
    }

    /** 王が倒れると: 近くの人に記念品「灰の王冠」と称号、終わりの語り。カードの絵と効果がある。 */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "ashbone_reward")
    public static void kingRewards(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "ashbone_reward");
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 8.5F);
        T.check(com.mmmo.loot.BossCards.known(SunkenAshKing.ID) && com.mmmo.loot.BossCards.ART.contains(SunkenAshKing.ID), "王のカードが無い");
        T.check(com.mmmo.loot.BossCards.ashKingMult(20, 100) > 1F && com.mmmo.loot.BossCards.ashKingMult(80, 100) == 1F, "王のカードの効果");
        helper.runAfterDelay(4, () -> {
            p.moveTo(k.getX() + 6, k.getY(), k.getZ());
            k.hurt(helper.getLevel().damageSources().playerAttack(p), 1e7F);
        });
        helper.runAfterDelay(10, () -> {
            T.check(!k.isAlive(), "倒れない");
            k.reward(helper.getLevel(), List.of(p));        // 偽のプレイヤーは世界の人の並びに居ないので、渡して呼ぶ
            ThroneSeal.creditNear(k, List.of(p));
            T.check(com.mmmo.trophy.Trophies.get(p).has(com.mmmo.trophy.Trophies.ASH_KING), "記念品が無い");
            T.check(com.mmmo.title.Titles.log(p).has("ash_requiem"), "称号が無い");
            helper.succeed();
        });
    }

    /**
     * 王を倒した後の終わりの演出(2026-11-30): カメラは目の所から王の正面へ寄り、遠ざかって高く上がり、見下ろして一望する所で止まる。
     * 後ろへの距離は描画距離の内(王の所が描かれる)。暗転・題名・語りの時が揃う。王の玉座と灰を降らす所は地域アシュヴェル。王が倒れると手下は崩れる。
     */
    /**
     * 終わりの地図(依頼者の決定 2026-12-09「1」): 3D の一望の後に暗くなり、暗いまま地図へ替わって明け、王の所から大陸全体まで引き、全体が収まってから題名。
     * 地図は描画距離に左右されない(大陸全体 = 全体地図の絵の全部)。最後に暗くなってから元の視点で明ける。
     */
    private static void endingMap() {
        var tl = new Object() {
            float b(int t) { return com.mmmo.ui.AshEndingTimeline.black(t); }
        };
        int hold = com.mmmo.ui.AshEndingTimeline.HOLD, map = com.mmmo.ui.AshEndingTimeline.MAP, open = com.mmmo.ui.AshEndingTimeline.MAP_OPEN;
        int from = com.mmmo.ui.AshEndingTimeline.ZOOM_FROM, to = com.mmmo.ui.AshEndingTimeline.ZOOM_TO, title = com.mmmo.ui.AshEndingTimeline.TITLE_AT;
        int end = com.mmmo.ui.AshEndingTimeline.END, fade = com.mmmo.ui.AshEndingTimeline.FADE;
        T.check(tl.b(hold - 1) == 0F && tl.b(map) == 1F && tl.b(open) == 1F, "地図へ替わる時は真っ暗");
        T.check(!com.mmmo.ui.AshEndingTimeline.mapShown(map - 1) && com.mmmo.ui.AshEndingTimeline.mapShown(map), "暗くなる前に地図が出る");
        T.check(tl.b(open + fade) == 0F && tl.b(from + 1) < 1F, "地図で明けない");
        double full = com.mmmo.world.WorldMap.HALF * 2.0;
        T.check(Math.abs(com.mmmo.ui.AshEndingTimeline.mapSpan(from, full) - com.mmmo.ui.AshEndingTimeline.MAP_START_SPAN) < 1e-6
                && Math.abs(com.mmmo.ui.AshEndingTimeline.mapSpan(to, full) - full) < 1e-6, "地図の広さ(王の周り → 大陸全体)");
        double last = 0;
        for (int t = from; t <= to; t += 5) {
            double sp = com.mmmo.ui.AshEndingTimeline.mapSpan(t, full);
            T.check(sp >= last - 1e-9, "地図が引き続けない(" + t + ")");
            last = sp;
        }
        double[] c0 = com.mmmo.ui.AshEndingTimeline.mapCenter(from, 100, -3000, com.mmmo.world.Continent.CX, com.mmmo.world.Continent.CZ);
        double[] c1 = com.mmmo.ui.AshEndingTimeline.mapCenter(to, 100, -3000, com.mmmo.world.Continent.CX, com.mmmo.world.Continent.CZ);
        T.check(c0[0] == 100 && c0[1] == -3000 && c1[0] == com.mmmo.world.Continent.CX && c1[1] == com.mmmo.world.Continent.CZ, "地図の真ん中(王 → 大陸)");
        // 全体の絵に大陸の壁(BARRIER)まで入る
        T.check(com.mmmo.world.WorldMap.HALF >= com.mmmo.world.Continent.BARRIER, "地図の絵が大陸より小さい");
        T.check(com.mmmo.ui.AshEndingTimeline.title(to) == 0F && com.mmmo.ui.AshEndingTimeline.title(title + com.mmmo.ui.AshEndingTimeline.TITLE_IN + 1) == 1F
                && com.mmmo.ui.AshEndingTimeline.mapDim(title + 40) > 0.4F, "題名は引き終わってから");
        T.check(com.mmmo.ui.AshEndingTimeline.title(end - 2 * fade) == 0F && tl.b(end - fade) == 1F && !com.mmmo.ui.AshEndingTimeline.mapShown(end - fade)
                && tl.b(end - 1) < 0.1F && com.mmmo.ui.AshEndingTimeline.done(end), "終わりの暗転と元の視点");
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "ashbone_ending")
    public static void kingEnding(GameTestHelper helper) {
        T.check(Continent.regionAt(EldaAltars.THRONE_PIT.x(), EldaAltars.THRONE_PIT.z()) == Continent.Region.ASHVEL, "王の玉座が地域アシュヴェルに無い(灰が降らない)");
        Vec3 eye = new Vec3(3, 70, 20), king = new Vec3(0, 66, 0);
        double view = 12 * 16;
        T.check(com.mmmo.ui.AshEndingTimeline.position(0F, eye, king, 0F, view).equals(eye), "初めは目の所");
        Vec3 near = com.mmmo.ui.AshEndingTimeline.position(com.mmmo.ui.AshEndingTimeline.NEAR, eye, king, 0F, view);
        T.check(near.distanceTo(com.mmmo.ui.AshEndingTimeline.near(king, 0F)) < 1e-6 && near.z > king.z, "王の正面へ寄らない");
        double lastUp = -1, lastBack = -1;
        for (int t = com.mmmo.ui.AshEndingTimeline.NEAR; t <= com.mmmo.ui.AshEndingTimeline.RISE; t += 10) {
            Vec3 c = com.mmmo.ui.AshEndingTimeline.position(t, eye, king, 0F, view);
            double back = Math.hypot(c.x - king.x, c.z - king.z);
            T.check(c.y >= lastUp - 1e-6 && back >= lastBack - 1e-6, "遠ざかり・上がり続けない(" + t + ")");
            lastUp = c.y;
            lastBack = back;
        }
        Vec3 far = com.mmmo.ui.AshEndingTimeline.position(com.mmmo.ui.AshEndingTimeline.RISE, eye, king, 0F, view);
        T.check(far.y - king.y >= view * 0.5 && Math.hypot(far.x, far.z) <= view * com.mmmo.ui.AshEndingTimeline.REACH + 1e-6, "一望する所の高さ・描画距離の内");
        T.check(far.equals(com.mmmo.ui.AshEndingTimeline.position(com.mmmo.ui.AshEndingTimeline.HOLD, eye, king, 0F, view)), "一望したまま止まらない");
        Vec3 look = com.mmmo.ui.AshEndingTimeline.target(com.mmmo.ui.AshEndingTimeline.RISE, king, 0F, view).subtract(far);
        double pitch = Math.toDegrees(Math.atan2(-look.y, Math.hypot(look.x, look.z)));
        T.check(pitch > 30 && pitch < 65, "見下ろす角度 " + pitch);
        T.check(com.mmmo.ui.AshEndingTimeline.up(32 * 16) == com.mmmo.ui.AshEndingTimeline.FAR_UP && com.mmmo.ui.AshEndingTimeline.up(2 * 16) == com.mmmo.ui.AshEndingTimeline.MIN_UP, "高さの上限・下限");
        endingMap();
        int[] lines = com.mmmo.ui.AshEndingTimeline.LINES;
        T.check(lines.length == SunkenAshKing.END_LINES && lines[lines.length - 1] + com.mmmo.ui.AshEndingTimeline.LINE_LEN <= com.mmmo.ui.AshEndingTimeline.HOLD, "語りが暗転の前に終わらない");
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 8.5F);
        AshBoneGuard g = helper.spawn(ModEntityTypes.ASH_BONE_GUARD.get(), 3.5F, 2F, 3.5F);
        CoinBoneHound h = helper.spawn(ModEntityTypes.COIN_BONE_HOUND.get(), 13.5F, 2F, 3.5F);
        helper.runAfterDelay(4, () -> {
            k.crumbleMinions(helper.getLevel());
            T.check(!g.isAlive() && !h.isAlive() && k.minions() == 0, "手下が崩れない");
            k.discard();
            helper.succeed();
        });
    }

    /** 竜の番: 火口の竜が出ると、猟犬 2・書記 1 が足場に居る(湧き直さない。足りない分だけ足す)。 */
    @GameTest(template = "empty", timeoutTicks = 2400, batch = "ashbone_crater")
    public static void craterSentries(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        BlockPos h = com.mmmo.world.CraterLair.home();
        net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(h);
        lv.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 4, cp);
        // 火口の区画を今作る(2026-12-09: GameTest のサーバーは 1 秒に約 2400 tick 進み、本物の地形の生成は別の糸で何秒もかかるので、
        // 2400 tick の待ちが 1 秒で尽きて「読み込み中」で落ちていた)。竜の番の並ぶ所(SENTRY_R)まで入る 3 区画
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) lv.getChunk(cp.x + dx, cp.z + dz);
        helper.succeedWhen(() -> {
            if (!lv.isPositionEntityTicking(h)) throw new GameTestAssertException("火口の区画を読み込み中");
            int first = com.mmmo.world.CraterLair.sentries(lv);
            int again = com.mmmo.world.CraterLair.sentries(lv);
            var have = lv.getEntitiesOfClass(com.mmmo.mob.MmmoMob.class, new AABB(h).inflate(80, 40, 80), e -> e.getTags().contains(com.mmmo.world.CraterLair.SENTRY_TAG));
            T.check(first + have.size() >= 3 && again == 0, "竜の番の数: " + first + " / " + have.size() + " / " + again);
            T.check(have.stream().anyMatch(e -> e instanceof CoinBoneHound) && have.stream().anyMatch(e -> e instanceof PageScribe), "猟犬と書記が居ない");
            for (var e : have) e.discard();
        });
    }

    /** 灰に沈む玉座の祭壇: 灰都の本島の上・拠点と道から離れ・窪地の床に割れた玉座と柱。夜の主。 */
    @GameTest(template = "empty", timeoutTicks = 1200, batch = "ashbone")
    public static void thronePitIsBuilt(GameTestHelper helper) {
        EldaAltars.Altar a = EldaAltars.THRONE_PIT;
        T.check(Continent.regionAt(a.x(), a.z()) == Continent.Region.ASHVEL, "玉座が灰都の外");
        T.check(Math.hypot(a.x() - WorldShape.VOLCANO_X, a.z() - WorldShape.VOLCANO_Z) > WorldShape.VOLCANO_R + a.r(), "玉座が火山に重なる");
        T.check(Math.hypot(a.x() - EldaAltars.ARCHIVE.x(), a.z() - EldaAltars.ARCHIVE.z()) > a.r() * 2 + 20, "玉座が記録庫に近い");
        for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(a.x(), a.z()) > s.radius() + s.blend() + a.r() + 4, "玉座が拠点 " + s.id() + " に近い");
        for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(a.x(), a.z()) > a.r() + 6, "玉座が道に重なる");
        T.check(Altars.night(a), "夜の主でない");
        int f = EldaAltars.floorY(a);
        T.check(f > WorldShape.SEA + 1, "玉座の床が水の高さ: " + f);
        // 祭壇の形は専用の玉座の間(2026-12-10。武器の建造物ではない)。灰の敷物・倒れた柱の 1 段は数えない
        int[] bs = EldaAltars.bossSpot(a);
        T.check(WorldShape.open(bs[0], bs[1], bs[2]), "王の出る所に立てない");
        int bumps = 0;
        for (int dx = -10; dx <= 10; dx += 2) for (int dz = -8; dz <= 8; dz += 2) if (Math.abs(WorldShape.standY(a.x() + dx, a.z() + dz) - (f + 1)) > 1 && Math.abs(dx) + Math.abs(dz) > 3) bumps++;
        T.check(bumps <= 14, "玉座の床が平らでない: " + bumps);
        // 玉座(北の段の上の高い背)と、参道の上の灰の王冠の台が空いている
        int tb = 0;
        for (int y = f + 4; y <= f + 4 + EldaAltars.THRONE_BACK_H; y++) if (!WorldShape.blockAt(a.x() + 2, y, a.z() + EldaAltars.THRONE_FRONT - 7).isAir()) tb++;
        T.check(tb >= EldaAltars.THRONE_BACK_H - 3, "玉座の背が無い: " + tb);
        T.check(WorldShape.open(a.x(), f + 1, a.z() + EldaAltars.THRONE_CROWN_V) && WorldShape.blockAt(a.x(), f + 3, a.z() + EldaAltars.THRONE_CROWN_V).isAir(), "王冠の台の所が埋まっている");
        helper.succeed();
    }
}
