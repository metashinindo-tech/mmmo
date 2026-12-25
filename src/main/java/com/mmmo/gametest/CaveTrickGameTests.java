package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.party.Parties;
import com.mmmo.world.CaveDef;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.Explore;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import com.mmmo.world.cave.CaveTricks;
import com.mmmo.world.cave.TrickDef;
import com.mmmo.world.cave.Tricks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 洞窟の仕掛け(world/cave)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CaveTrickGameTests {

    /** 50 の洞窟の全部に仕掛けがあり、始まりと物の場所へ入口から歩いて行ける。物どうしは離れている。 */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void everyCaveHasATrick(GameTestHelper helper) {
        var lang = T.resourceJson("/assets/mmmo/lang/ja_jp.json").getAsJsonObject();
        for (String k : TrickDef.KINDS) for (String key : List.of("trick.mmmo." + k, "mmmo.trick." + k + ".how", "mmmo.trick." + k + ".win", "mmmo.trick." + k + ".lose", "quest.mmmo.cave_" + k + ".bar.work")) T.check(lang.has(key), "文が無い: " + key);
        List<String> errs = java.util.Collections.synchronizedList(new ArrayList<>());
        EldaCaves.EVERY.parallelStream().forEach(c -> {
            CaveDef def = Explore.LOADER.get(Mmmo.id(c.id()));
            if (def == null || def.trick().isEmpty()) {
                errs.add(c.id() + " に仕掛けが無い");
                return;
            }
            TrickDef t = def.trick().get();
            CaveTricks.Layout at = CaveTricks.layout(p -> WorldShape.blockAt(p.getX(), p.getY(), p.getZ()), c, t);
            int[] e = EldaCaves.entrance(c);
            BlockPos in = new BlockPos(e[0], e[1], e[2]);
            List<BlockPos> all = new ArrayList<>(at.spots());
            all.addFirst(at.start());
            for (BlockPos p : all) if (Paths.walk(in, p.getX(), p.getY(), p.getZ(), 0) < 0) errs.add(c.id() + "(" + t.kind() + ")の " + all.indexOf(p) + " 番 " + p.toShortString() + " へ歩けない");
            if (!EldaCaves.inside(c, at.start().getX(), at.start().getY(), at.start().getZ())) errs.add(c.id() + " の始まりが洞窟の外の扱い");
            for (int i = 0; i < at.spots().size(); i++) for (int j = 0; j < i; j++) if (at.spots().get(i).distSqr(at.spots().get(j)) < 9) errs.add(c.id() + " の物 " + i + " と " + j + " が近すぎる");
            if (!t.kind().equals(TrickDef.ECHO)) for (BlockPos p : at.spots()) if (p.distSqr(at.start()) < 12) errs.add(c.id() + " の始まりと物 " + at.spots().indexOf(p) + " が近すぎる " + Math.sqrt(p.distSqr(at.start())));
            BlockPos out = at.route().getLast();
            if (Paths.walk(in, out.getX(), out.getY(), out.getZ(), 0) < 0) errs.add(c.id() + " の出口に立てない " + out.toShortString());
        });
        T.check(errs.isEmpty(), String.join(" / ", errs));
        helper.succeed();
    }

    private static final Map<String, String> SAMPLE = Map.of(TrickDef.FLOOD, "moss_lake", TrickDef.FLAME, "catacomb", TrickDef.COLLAPSE, "old_mine", TrickDef.PLUNDER, "goblin_warren", TrickDef.ECHO, "amethyst_geode", TrickDef.NEST, "bee_hollow", TrickDef.VENT, "magma_rift");

    private static Tricks.Run run(GameTestHelper h, String kind, int[][] spots) {
        CaveDef def = Explore.LOADER.get(Mmmo.id(SAMPLE.get(kind)));
        T.check(def.trick().map(TrickDef::kind).equals(Optional.of(kind)), "見本の洞窟の仕掛けが違う");
        List<BlockPos> at = new ArrayList<>();
        for (int[] s : spots) at.add(abs(h, s));
        return CaveTricks.forTest(h.getLevel(), "test_" + kind, def, new CaveTricks.Layout(abs(h, new int[] {7, 7}), at, List.of(abs(h, new int[] {7, 7}), abs(h, new int[] {13, 13})), List.of()));
    }

    private static BlockPos abs(GameTestHelper h, int[] s) {
        return h.absolutePos(new BlockPos(s[0], 2, s[1]));
    }

    private static ServerPlayer who(GameTestHelper h, String name) {
        ServerPlayer p = T.fakePlayer(h, name);
        Parties.TEST_PLAYERS.put(p.getUUID(), p);
        put(h, p, new int[] {7, 7});
        return p;
    }

    private static void put(GameTestHelper h, ServerPlayer p, int[] s) {
        BlockPos a = abs(h, s);
        p.setPos(a.getX() + 0.5, a.getY(), a.getZ() + 0.5);
    }

    private static long begin(Tricks.Run r, ServerPlayer p) {
        CaveTricks.runForTest(r, 0, CaveTricks.HOLD + 10, List.of(p));
        T.check(r.running(), "始まらない");
        return CaveTricks.HOLD + 10;
    }

    private static void done(Tricks.Run r, ServerPlayer p, GameTestHelper h) {
        r.foes().forEach(net.minecraft.world.entity.Entity::discard);
        CaveTricks.closeForTest(r);
        Parties.TEST_PLAYERS.remove(p.getUUID());
        h.succeed();
    }

    /** 満ちる水: 放っておくと満ちて負け。弁を 3 つ閉めると解ける。閉めると水が引く。 */
    @GameTest(template = "empty", batch = "cave_tricks", timeoutTicks = 200)
    public static void floodValves(GameTestHelper helper) {
        int[][] at = {{2, 2}, {12, 2}, {2, 12}};
        ServerPlayer p = who(helper, "trick_flood");
        Tricks.Run lost = run(helper, TrickDef.FLOOD, at);
        long t = begin(lost, p);
        int n = CaveTricks.runForTest(lost, t, 4000, List.of(p));
        T.check(lost.over() && !lost.won() && Math.abs(n - Tricks.FLOOD_TIME) < 20, "満ちても終わらない " + n);
        CaveTricks.closeForTest(lost);
        Tricks.Run r = run(helper, TrickDef.FLOOD, at);
        t = begin(r, p);
        CaveTricks.runForTest(r, t, 600, List.of(p));
        t += 600;
        double before = Tricks.depth(r.gauge().until(), r.gauge().total(), t);
        for (int[] s : at) {
            put(helper, p, s);
            CaveTricks.runForTest(r, t, 60, List.of(p));
            t += 60;
            if (s == at[0]) T.check(Tricks.depth(r.gauge().until(), r.gauge().total(), t) < before, "弁を閉めても水が引かない");
        }
        T.check(r.won(), "弁を閉めても解けない");
        done(r, p, helper);
    }

    /** 運ぶ灯り: 打たれると減る。燃え尽きると取り直し(敵が来る)。3 つともすと解ける。 */
    @GameTest(template = "empty", batch = "cave_tricks", timeoutTicks = 200)
    public static void flameLamps(GameTestHelper helper) {
        int[][] at = {{2, 2}, {12, 2}, {2, 12}};
        ServerPlayer p = who(helper, "trick_flame");
        Tricks.Run r = run(helper, TrickDef.FLAME, at);
        long t = begin(r, p);
        put(helper, p, new int[] {12, 12});
        float full = r.gauge().ratio();
        CaveTricks.hurtForTest(r, p);
        CaveTricks.runForTest(r, t, 10, List.of(p));
        T.check(r.gauge().ratio() < full - Tricks.FLAME_HIT * 0.8, "打たれても火が減らない");
        CaveTricks.runForTest(r, t + 10, Tricks.FLAME_LIFE + 20, List.of(p));
        T.check(!r.over() && r.gauge().kind() == com.mmmo.quest.SceneViewPayload.TIME && !r.foes().isEmpty(), "燃え尽きても火を持っているか、敵が来ない");
        t += Tricks.FLAME_LIFE + 30;
        put(helper, p, new int[] {7, 7});
        CaveTricks.runForTest(r, t, 10, List.of(p));
        t += 10;
        for (int[] s : at) {
            put(helper, p, s);
            CaveTricks.runForTest(r, t, 40, List.of(p));
            t += 40;
        }
        T.check(r.won(), "3 つともしても解けない");
        done(r, p, helper);
    }

    /** 崩れる洞: 出口へ着けば解ける。着かなければ負け。取り戻す荷: 追っ手が来る。 */
    @GameTest(template = "empty", batch = "cave_tricks", timeoutTicks = 200)
    public static void escapeWithTheGoods(GameTestHelper helper) {
        ServerPlayer p = who(helper, "trick_escape");
        Tricks.Run r = run(helper, TrickDef.COLLAPSE, new int[0][]);
        long t = begin(r, p);
        CaveTricks.runForTest(r, t, 100, List.of(p));
        T.check(!r.over(), "すぐ終わる");
        put(helper, p, new int[] {13, 13});
        CaveTricks.runForTest(r, t + 100, 10, List.of(p));
        T.check(r.won(), "出口に着いても解けない");
        CaveTricks.closeForTest(r);
        put(helper, p, new int[] {7, 7});
        Tricks.Run h = run(helper, TrickDef.PLUNDER, new int[0][]);
        begin(h, p);
        T.check(!h.foes().isEmpty(), "追っ手が居ない");
        h.foes().forEach(net.minecraft.world.entity.Entity::discard);
        CaveTricks.runForTest(h, t, 3000, List.of(p));
        T.check(h.over() && !h.won(), "時間が切れても終わらない");
        done(h, p, helper);
    }

    /** 水晶の調べ: 光った順に触れると 3 回で解ける。3 回間違うと負け。 */
    @GameTest(template = "empty", batch = "cave_tricks", timeoutTicks = 200)
    public static void echoInOrder(GameTestHelper helper) {
        int[][] at = {{2, 2}, {12, 2}, {12, 12}, {2, 12}};
        ServerPlayer p = who(helper, "trick_echo");
        for (boolean good : new boolean[] {true, false}) {
            Tricks.Run r = run(helper, TrickDef.ECHO, at);
            put(helper, p, new int[] {7, 7});
            long t = begin(r, p);
            int touched = 0;
            while (!r.over() && t < 9000) {
                int k = r.hint();
                if (k >= 0) {
                    put(helper, p, at[good ? k : (k + 1) % 4]);
                    touched++;
                }
                t += 5;
                CaveTricks.runForTest(r, t - 5, 5, List.of(p));
                put(helper, p, new int[] {7, 7});
                CaveTricks.runForTest(r, t, 5, List.of(p));
                t += 5;
            }
            T.check(r.over() && r.won() == good && touched == (good ? 12 : Tricks.ECHO_MISS), "調べ: 解けた " + r.won() + "・触れた数 " + touched);
            r.foes().forEach(net.minecraft.world.entity.Entity::discard);
            CaveTricks.closeForTest(r);
        }
        Parties.TEST_PLAYERS.remove(p.getUUID());
        helper.succeed();
    }

    /** 巣ふさぎ: 放っておくと敵がかえる。打たれている間は手が止まる。4 つふさぐと解ける。 */
    @GameTest(template = "empty", batch = "cave_tricks", timeoutTicks = 200)
    public static void nestsHatch(GameTestHelper helper) {
        int[][] at = {{2, 2}, {12, 2}, {12, 12}, {2, 12}};
        ServerPlayer p = who(helper, "trick_nest");
        Tricks.Run r = run(helper, TrickDef.NEST, at);
        long t = begin(r, p);
        CaveTricks.runForTest(r, t, Tricks.HATCH, List.of(p));
        t += Tricks.HATCH;
        T.check(r.foes().size() >= 4, "かえらない " + r.foes().size());
        r.foes().forEach(net.minecraft.world.entity.Entity::discard);
        put(helper, p, at[0]);
        for (int i = 0; i < 12; i++) {
            CaveTricks.hurtForTest(r, p);
            CaveTricks.runForTest(r, t, 10, List.of(p));
            t += 10;
        }
        int marks = CaveTricks.marksForTest(r);
        T.check(marks == 4, "打たれている間に巣がふさがる: 残り " + marks);
        for (int[] s : at) {
            put(helper, p, s);
            CaveTricks.runForTest(r, t, 80, List.of(p));
            t += 80;
        }
        T.check(r.won(), "ふさいでも解けない");
        done(r, p, helper);
    }

    /** 噴き出しの栓: 3 つ閉めると解ける。 */
    @GameTest(template = "empty", batch = "cave_tricks", timeoutTicks = 200)
    public static void ventStoppers(GameTestHelper helper) {
        int[][] at = {{2, 2}, {12, 2}, {12, 12}, {7, 4}, {4, 7}, {10, 7}, {7, 10}};
        ServerPlayer p = who(helper, "trick_vent");
        Tricks.Run r = run(helper, TrickDef.VENT, at);
        long t = begin(r, p);
        for (int i = 0; i < 3; i++) {
            T.check(!r.over(), "早く終わる");
            put(helper, p, at[i]);
            CaveTricks.runForTest(r, t, 60, List.of(p));
            t += 60;
        }
        T.check(r.won(), "栓を閉めても解けない");
        done(r, p, helper);
    }
}
