package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.AshLancer;
import com.mmmo.mob.kinds.KnightSteed;
import com.mmmo.mob.kinds.Lancers;
import com.mmmo.mob.kinds.MistRider;
import com.mmmo.mob.kinds.WanderKnight;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 首なしの槍騎士 3 体(灰の槍騎士・霧の葬送騎士・荒野の遍歴騎士)と、その馬(2026-11-25)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class LancerGameTests {

    private static void moves(MmmoMob m, String id, int count) {
        m.applyStats(true);
        T.check(m.moveGoal().moves().size() == count, id + " の技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(id, mv.anim(), null) != null, id + "/" + mv.id + " の時刻が表に無い");
        T.check(m instanceof Lancers.Rider r && r.mounted(), id + " が馬に乗っていない");
    }

    /** 3 体とも技の時刻が全部表にあり、馬に乗って現れる。馬の絵は体ごと。竿立ちの度合いは溜めで上がり、発動で下りる。 */
    @GameTest(template = "empty", batch = "lancers")
    public static void lancersHaveMoves(GameTestHelper helper) {
        WanderKnight w = helper.spawnWithNoFreeWill(ModEntityTypes.WANDER_KNIGHT.get(), 2.5F, 2F, 2.5F);
        MistRider r = helper.spawnWithNoFreeWill(ModEntityTypes.MIST_RIDER.get(), 6.5F, 2F, 2.5F);
        AshLancer a = helper.spawnWithNoFreeWill(ModEntityTypes.ASH_LANCER.get(), 2.5F, 2F, 6.5F);
        moves(w, WanderKnight.ID, 4);
        moves(r, MistRider.ID, 7);
        moves(a, AshLancer.ID, 10);
        T.check(w.steedLook() == KnightSteed.SAND && r.steedLook() == KnightSteed.MIST && a.steedLook() == KnightSteed.ASH, "馬の絵");
        T.near(Lancers.rearAmount("rear", 0, 20, 6), 0, 1e-6, "竿立ちの始め");
        T.near(Lancers.rearAmount("rear", 14, 20, 6), 1, 1e-6, "竿立ちの頂点");
        T.near(Lancers.rearAmount("rear", 26, 20, 6), 0, 1e-6, "踏み下ろした後");
        T.near(Lancers.rearAmount("thrust", 14, 20, 6), 0, 1e-6, "ほかの技では立たない");
        w.discard();
        r.discard();
        a.discard();
        helper.succeed();
    }

    /** 馬の形と動き(knight_steed): 描画が使う動き 4 つと竿立ちの骨 body があり、4 種の絵が揃う。 */
    @GameTest(template = "empty", batch = "lancers")
    public static void steedModelHasParts(GameTestHelper helper) {
        com.google.gson.JsonObject anims = json("animations/entity/knight_steed.animation.json").getAsJsonObject("animations");
        for (String n : java.util.List.of("StandIdle", "Walk", "Trot", "Gallop")) T.check(anims.has(n), "馬の動きが無い: " + n);
        boolean body = false;
        for (var b : json("geo/entity/knight_steed.geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones"))
            if ("body".equals(b.getAsJsonObject().get("name").getAsString())) body = true;
        T.check(body, "馬に骨 body が無い");
        for (String l : KnightSteed.LOOKS) T.check(KnightSteed.class.getResource("/assets/mmmo/textures/entity/knight_steed/" + l + ".png") != null, "馬の絵が無い: " + l);
        helper.succeed();
    }

    private static com.google.gson.JsonObject json(String path) {
        try (var in = KnightSteed.class.getResourceAsStream("/assets/mmmo/" + path)) {
            return com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            throw new AssertionError(path + " を読めない: " + e);
        }
    }

    /** 荒野の遍歴騎士: 離れた相手へ突撃を始めると、溜めの後に相手の向きへ走る。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "lancers")
    public static void wanderKnightCharges(GameTestHelper helper) {
        WanderKnight w = helper.spawn(ModEntityTypes.WANDER_KNIGHT.get(), 1.5F, 2F, 1.5F);
        w.applyStats(true);
        ServerPlayer p = T.fakePlayer(helper, "lancer_charge");
        p.setPos(w.position().add(0, 0, 9));
        w.forceTarget(p);
        Vec3 from = w.position();
        T.check(w.moveGoal().force("charge"), "突撃を始められない");
        int windup = MoveTimings.of(WanderKnight.ID, "charge", null).windup();
        helper.runAfterDelay(windup + 8, () -> {
            double run = w.position().z - from.z;
            T.check(run > 2.0, "突撃で走らない: " + run);
            w.discard();
            helper.succeed();
        });
    }

    /** 荒野の遍歴騎士: 離れた相手を狙うと、間合いに合う技を自分で選んで始める(狙いが付かない時は狙いだけ決めてやる)。 */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "lancers")
    public static void wanderKnightEngages(GameTestHelper helper) {
        WanderKnight w = helper.spawn(ModEntityTypes.WANDER_KNIGHT.get(), 1.5F, 2F, 1.5F);
        w.applyStats(true);
        ServerPlayer p = T.fakePlayer(helper, "lancer_engage");
        p.setPos(w.position().add(0, 0, 10));
        helper.succeedWhen(() -> {
            if (w.getTarget() == null) w.forceTarget(p);
            T.check(w.moveGoal().current() != null, "技を始めない(狙い " + w.getTarget() + "・間合い " + w.distanceTo(p) + ")");
            w.discard();
        });
    }

    /** 夜の出現の決まり(槍騎士)と、巡回の道・実体の無い間の歩み(遍歴騎士)。 */
    @GameTest(template = "empty", batch = "lancers")
    public static void lancerAppearRules(GameTestHelper helper) {
        T.check(com.mmmo.world.AshLancerNight.canAppear(true, 3, -1, false), "夜に出ない");
        T.check(!com.mmmo.world.AshLancerNight.canAppear(false, 3, -1, false) && !com.mmmo.world.AshLancerNight.canAppear(true, 3, 3, false)
                && !com.mmmo.world.AshLancerNight.canAppear(true, 3, -1, true), "昼・倒した夜・居る時に出る");
        T.check(com.mmmo.world.AshLancerNight.inZone(com.mmmo.world.AshLancerNight.ZONE_X + 10, com.mmmo.world.AshLancerNight.ZONE_Z)
                && !com.mmmo.world.AshLancerNight.inZone(60, -1560), "焼け野の範囲");
        var route = com.mmmo.world.WanderKnightPatrol.ROUTE;
        T.check(route.size() == com.mmmo.world.WorldLayout.CALM_ZONES.size() && new java.util.HashSet<>(route).size() == route.size(), "巡回の道: " + route.size());
        double[] s = com.mmmo.world.WanderKnightPatrol.step(0, 0, 30, 40, 5);
        T.near(s[0], 3, 1e-6, "歩みの x");
        T.near(s[1], 4, 1e-6, "歩みの z");
        s = com.mmmo.world.WanderKnightPatrol.step(0, 0, 3, 4, 50);
        T.check(s[0] == 3 && s[1] == 4, "届く時は着く");
        WanderKnight w = helper.spawnWithNoFreeWill(ModEntityTypes.WANDER_KNIGHT.get(), 2.5F, 2F, 2.5F);
        T.check(w.shouldBeSaved() && !w.patrol(), "呼び出した騎士が保存されない");
        w.setPatrol(true);
        T.check(!w.shouldBeSaved(), "巡回の騎士が保存される");
        w.discard();
        helper.succeed();
    }

    /** 灰の槍騎士: 第二形態で馬から降りる(当たりが小さくなり、徒歩の動きを流す)。冥馬の霊は予告の後に 1 頭駆け、走り終えると消える。 */
    @GameTest(template = "empty", timeoutTicks = 120, batch = "lancers")
    public static void ashLancerDismounts(GameTestHelper helper) {
        AshLancer a = helper.spawnWithNoFreeWill(ModEntityTypes.ASH_LANCER.get(), 4.5F, 2F, 4.5F);
        a.applyStats(true);
        float tall = a.getBbHeight();
        T.check(a.mounted() && a.loopOverride() == null, "初めから徒歩");
        a.enterPhase2();
        a.dismount();
        T.check(!a.mounted() && a.phase() == 2, "降りない");
        T.near(a.getBbHeight(), AshLancer.FOOT_H * a.getScale(), 0.01, "徒歩の当たりの高さ(馬上は " + tall + ")");
        T.check("foot_idle".equals(a.loopOverride()), "徒歩の動きを流さない: " + a.loopOverride());
        ServerPlayer p = T.fakePlayer(helper, "lancer_target");
        p.setPos(a.position().add(3, 0, 0));
        // 霊は向きがランダムで、走り出す所がテストの区画の外の読み込まれていないチャンクになると見つからない(テストが揺れた)。周りを読み込んでおく
        int cx = a.blockPosition().getX() >> 4, cz = a.blockPosition().getZ() >> 4, cr = (int) Math.ceil((AshLancer.SPIRIT_LEN + 8) / 16);
        for (int x = cx - cr; x <= cx + cr; x++) for (int z = cz - cr; z <= cz + cr; z++) helper.getLevel().setChunkForced(x, z, true);
        Runnable unforce = () -> { for (int x = cx - cr; x <= cx + cr; x++) for (int z = cz - cr; z <= cz + cr; z++) helper.getLevel().setChunkForced(x, z, false); };
        a.spirit(p);
        T.check(a.spirits() == 0, "予告の前に駆けた");
        helper.runAfterDelay(AshLancer.SPIRIT_WARN + 3, () -> {
            T.check(a.spirits() == 1, "冥馬の霊が駆けない: " + a.spirits());
            T.check(helper.getLevel().getEntitiesOfClass(KnightSteed.class, a.getBoundingBox().inflate(40), s -> s.look() == KnightSteed.SPIRIT).size() == 1, "霊の姿が無い");
            helper.runAfterDelay(AshLancer.SPIRIT_RUN + 4, () -> {
                T.check(a.spirits() == 0 && helper.getLevel().getEntitiesOfClass(KnightSteed.class, a.getBoundingBox().inflate(80)).isEmpty(), "走り終えても残る");
                a.discard();
                unforce.run();
                helper.succeed();
            });
        });
    }

    /** 霧の葬送騎士: 霧の溜まりは上限まで(古い物から消える)。馬だけの霧の馬は、決まった向きへ走って消える。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "lancers")
    public static void mistRiderMists(GameTestHelper helper) {
        MistRider r = helper.spawnWithNoFreeWill(ModEntityTypes.MIST_RIDER.get(), 4.5F, 2F, 4.5F);
        r.applyStats(true);
        for (int i = 0; i < MistRider.MIST_MAX + 3; i++) r.addMist(r.position().add(i, 0, 0));
        T.check(r.mists() == MistRider.MIST_MAX, "霧の溜まりの数: " + r.mists());
        KnightSteed s = ModEntityTypes.KNIGHT_STEED.get().create(helper.getLevel());
        Vec3 from = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
        s.setPos(from);
        s.setLook(KnightSteed.MIST, 1F);
        s.run(new Vec3(1, 0, 0), 0.5, 6);
        helper.getLevel().addFreshEntity(s);
        helper.runAfterDelay(4, () -> {
            T.check(s.isAlive() && s.getX() - from.x > 1.0, "霧の馬が走らない: " + (s.getX() - from.x));
            helper.runAfterDelay(6, () -> {
                T.check(!s.isAlive(), "霧の馬が消えない");
                r.discard();
                helper.succeed();
            });
        });
    }

    /** 巡回の遍歴騎士を倒すと、レア以上の未鑑定の槍が 1 本。巡回でない騎士(空の島の波など)は渡さない。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void wanderKnightGivesSpear(GameTestHelper helper) {
        var p = T.fakePlayer(helper, "spear_hunter");
        for (boolean patrol : new boolean[] {false, true}) {
            var k = helper.spawnWithNoFreeWill(com.mmmo.core.registry.ModEntityTypes.WANDER_KNIGHT.get(), 4.5F, 2F, 4.5F);
            k.setPatrol(patrol);
            k.hurt(helper.getLevel().damageSources().playerAttack(p), k.getMaxHealth() * 100F);
            int n = p.getInventory().countItem(com.mmmo.core.registry.ModItems.SPEAR.get());
            T.check(n == (patrol ? 1 : 0), "巡回 " + patrol + " の槍の数 " + n);
        }
        com.mmmo.world.WanderKnightPatrol.reset();
        helper.succeed();
    }
}
