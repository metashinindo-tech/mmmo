package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.quest.SceneViewPayload;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.DungeonSite;
import com.mmmo.world.Dungeons;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import com.mmmo.world.cave.CaveTricks;
import com.mmmo.world.cave.DungeonTricks;
import com.mmmo.world.cave.TrickDef;
import com.mmmo.world.cave.Tricks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ダンジョンの部屋の仕掛け(world/cave/DungeonTricks)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DungeonTrickGameTests {

    /** 15 のダンジョンの全部に仕掛けの部屋があり、物は部屋の中で、真ん中から歩いて行け、離れている。主の間には無い。 */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void everyDungeonHasARoomTrick(GameTestHelper helper) {
        List<String> errs = new ArrayList<>();
        for (DungeonSite site : Dungeons.ALL) {
            int n = 0;
            for (DungeonDef.Stage st : site.def().stages()) {
                if (st.trick().isEmpty()) continue;
                n++;
                TrickDef t = st.trick().get();
                DungeonLayout.Room r = site.plan().room(st.room());
                String who = site.id() + "/" + st.room() + "(" + t.kind() + ")";
                if (r.kind() == DungeonLayout.Kind.BOSS) errs.add(who + " は主の間");
                CaveTricks.Layout at = DungeonTricks.layout(p -> WorldShape.blockAt(p.getX(), p.getY(), p.getZ()), site, r, t);
                int feet = site.roomFloor(r.id()) + 1;
                if (t.kind().equals(TrickDef.BEAM) && at.start().getY() != feet) errs.add(who + " の真ん中が床でない " + (at.start().getY() - feet));
                for (int i = 0; i < at.spots().size(); i++) {
                    BlockPos p = at.spots().get(i);
                    if (!r.contains(p.getX(), p.getZ())) errs.add(who + " の " + i + " が部屋の外 " + p.toShortString());
                    if (Paths.walk(at.start(), p.getX(), p.getY(), p.getZ(), 0) < 0) errs.add(who + " の " + i + " へ歩けない " + p.toShortString());
                    int apart = t.kind().equals(TrickDef.VENT) ? 4 : 9;
                    for (int j = 0; j < i; j++) if (p.distSqr(at.spots().get(j)) < apart) errs.add(who + " の " + i + " と " + j + " が近すぎる");
                }
            }
            if (n == 0) errs.add(site.id() + " に仕掛けが無い");
        }
        T.check(errs.isEmpty(), String.join(" / ", errs));
        helper.succeed();
    }

    private static BlockPos at(GameTestHelper h, int x, int z) {
        return h.absolutePos(new BlockPos(x, 2, z));
    }

    private static TrickDef def(String kind) {
        for (DungeonSite site : Dungeons.ALL) for (DungeonDef.Stage st : site.def().stages()) if (st.trick().map(TrickDef::kind).filter(kind::equals).isPresent()) return st.trick().get();
        throw new IllegalStateException(kind);
    }

    private static void put(ServerPlayer p, BlockPos a) {
        p.setPos(a.getX() + 0.5, a.getY(), a.getZ() + 0.5);
    }

    /** 魂の壺: 輪の外で倒しても入らない。輪の中で倒すと入り、全部満ちると解ける。 */
    @GameTest(template = "empty", batch = "dungeon_tricks", timeoutTicks = 200)
    public static void soulsFillTheJars(GameTestHelper h) {
        ServerPlayer p = T.fakePlayer(h, "trick_souls");
        List<BlockPos> jars = List.of(at(h, 3, 3), at(h, 11, 3), at(h, 7, 11));
        put(p, at(h, 7, 6));
        Tricks.Run r = DungeonTricks.forTest(h.getLevel(), def(TrickDef.SOULS), new CaveTricks.Layout(at(h, 7, 6), jars, List.of(at(h, 7, 6)), List.of()), p);
        fell(h, at(h, 13, 13));
        CaveTricks.runForTest(r, 0, 10, List.of(p));
        T.check(CaveTricks.marksForTest(r) == 3 && r.gauge().ratio() == 0F, "輪の外の魂が入った");
        for (BlockPos j : jars) for (int k = 0; k < Tricks.JAR_NEED; k++) {
            T.check(!r.over(), "早く終わる");
            fell(h, j);
        }
        CaveTricks.runForTest(r, 10, 10, List.of(p));
        T.check(r.won(), "満ちても解けない");
        DungeonTricks.closeForTest(r);
        h.succeed();
    }

    private static void fell(GameTestHelper h, BlockPos at) {
        var m = BuiltInRegistries.ENTITY_TYPE.get(Mmmo.id("goblin")).create(h.getLevel());
        m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        h.getLevel().addFreshEntity(m);
        m.kill();
    }

    /** 回る光: 立っていると焼かれ、高く居れば当たらない。三つ止めると解ける。 */
    @GameTest(template = "empty", batch = "dungeon_tricks", timeoutTicks = 200)
    public static void beamTurnsAndBurns(GameTestHelper h) {
        ServerPlayer p = T.fakePlayer(h, "trick_beam");
        BlockPos c = at(h, 7, 7);
        List<BlockPos> stones = List.of(at(h, 2, 2), at(h, 12, 3), at(h, 5, 12));
        put(p, at(h, 7, 11));
        Tricks.Run r = DungeonTricks.forTest(h.getLevel(), def(TrickDef.BEAM), new CaveTricks.Layout(c, stones, List.of(c), List.of(new SceneViewPayload.Mark(SceneViewPayload.FLOOD, c, 7F))), p);
        p.setPos(p.getX(), p.getY() + 1.2, p.getZ());
        p.setDeltaMovement(0, 0, 0);   // 試験の人は傷を受けないので、弾かれたかで見る
        CaveTricks.runForTest(r, 0, 300, List.of(p));
        T.check(p.getDeltaMovement().lengthSqr() < 1e-9, "跳んでも当たる");
        put(p, at(h, 7, 11));
        CaveTricks.runForTest(r, 300, 300, List.of(p));
        T.check(p.getDeltaMovement().lengthSqr() > 0.01, "光が当たらない");
        long t = 600;
        for (BlockPos s : stones) {
            put(p, s);
            CaveTricks.runForTest(r, t, 80, List.of(p));
            t += 80;
        }
        T.check(r.won(), "止めても解けない");
        DungeonTricks.closeForTest(r);
        h.succeed();
    }
}
