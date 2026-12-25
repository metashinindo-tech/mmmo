package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.guild.EscortEntity;
import com.mmmo.mob.MmmoMob;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.AshCapitalLayout;
import com.mmmo.world.Memory;
import com.mmmo.world.MemoryCity;
import com.mmmo.world.WorldShape;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 「燃える前の都」(world/Memory・MemoryCity。2026-12-24): 街の形、鐘の場所、出来事 6 つと主と評価。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MemoryGameTests {

    /** 街: 出来事の場所が開けていて、着く所から全部へ歩いて行ける。見えない壁が一周していて、家があり、燃えている家と灯の付いた家の両方がある。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void memoryCityWalks(GameTestHelper helper) {
        Set<Long> seen = new HashSet<>();
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(MemoryCity.ARRIVE);
        while (!q.isEmpty()) {
            int[] c = q.poll();
            if (Math.hypot(c[0], c[1]) > MemoryCity.LIMIT || !MemoryCity.open(c[0], c[1]) || !seen.add(BlockPos.asLong(c[0], 0, c[1]))) continue;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) q.add(new int[] {c[0] + d[0], c[1] + d[1]});
        }
        List<int[]> all = new ArrayList<>(List.of(MemoryCity.CITIZENS, MemoryCity.HAVEN, MemoryCity.GATE, MemoryCity.BOSS));
        for (List<int[]> l : List.of(MemoryCity.FIRES, MemoryCity.BELLS, MemoryCity.BOOKS, MemoryCity.CAPTAINS, MemoryCity.GATE_FOES, MemoryCity.ESCORT_AMBUSH)) all.addAll(l);
        for (int[] c : all) T.check(seen.contains(BlockPos.asLong(c[0], 0, c[1])), "歩いて行けない: " + c[0] + ", " + c[1]);
        T.check(MemoryCity.open(Memory.EXIT[0], Memory.EXIT[1]), "帰りの鐘の所がふさがっている");
        BlockState[] col = new BlockState[MemoryCity.HEIGHT];
        int fire = 0, lamps = 0;
        for (int u = -MemoryCity.LIMIT; u <= MemoryCity.LIMIT; u++) for (int v = -MemoryCity.LIMIT; v <= MemoryCity.LIMIT; v++) {
            MemoryCity.column(u, v, col);
            if (Math.abs(Math.hypot(u, v) - MemoryCity.LIMIT) < 0.7) T.check(col[MemoryCity.G + 1].is(Blocks.BARRIER) && col[MemoryCity.LIMIT_TOP].is(Blocks.BARRIER), "見えない壁の切れ目 " + u + ", " + v);
            for (int y = MemoryCity.G; y < MemoryCity.G + 30; y++) {
                if (col[y].is(Blocks.FIRE)) {
                    fire++;
                    T.check(col[y - 1].is(Blocks.NETHERRACK), "火の下が燃え続けないブロック " + u + ", " + y + ", " + v);
                }
                if (col[y].is(Blocks.YELLOW_STAINED_GLASS)) lamps++;
            }
        }
        T.check(fire > 100 && lamps > 200, "火 " + fire + " 灯の窓 " + lamps);
        // 隣の街も同じ形
        BlockState[] next = new BlockState[MemoryCity.HEIGHT];
        MemoryCity.column(23, 14, col);
        MemoryCity.column(MemoryCity.centerX(3) + 23, 14, next);
        T.check(java.util.Arrays.equals(col, next) && MemoryCity.tileAt(MemoryCity.centerX(3) - 200) == 3, "隣の街");
        // 廃都の鐘: 広場の開けた所で、前に立てる
        BlockPos b = Memory.bell();
        BlockState[] at = WorldShape.column(b.getX(), b.getZ());
        T.check(at[b.getY() - WorldShape.MIN_Y].isAir() && at[b.getY() - 1 - WorldShape.MIN_Y].isAir() && !at[AshCapitalLayout.G - WorldShape.MIN_Y].isAir(), "鐘の所がふさがっている");
        BlockPos stand = BlockPos.containing(Memory.bellSpot());
        T.check(WorldShape.standY(stand.getX(), stand.getZ()) == stand.getY(), "鐘の前に立てない");
        helper.succeed();
    }

    private static void to(Entity e, BlockPos at) {
        e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
    }

    private static Memory.Run begin(ServerLevel level, ServerPlayer p, int tile, Memory.Scene... scenes) {
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) level.getChunk((MemoryCity.centerX(tile) >> 4) + dx, dz);
        Memory.Run r = Memory.forTest(tile, List.of(scenes), level.getGameTime() - Memory.INTRO);
        r.roster.add(p.getUUID());
        Parties.TEST_PLAYERS.put(p.getUUID(), p);
        to(p, MemoryCity.at(tile, MemoryCity.ARRIVE));
        Memory.step(level, r);
        T.check(r.step == 1 && r.on && r.scene() == scenes[0], "始まらない");
        return r;
    }

    private static void slay(Memory.Run r) {
        for (MmmoMob m : List.copyOf(r.mobs)) m.discard();
    }

    private static void rest(ServerLevel level, Memory.Run r) {
        T.check(!r.on && r.wards.isEmpty() && r.mobs.isEmpty(), "出来事の後に物が残る");
        r.stateAt -= Memory.REST;
        Memory.step(level, r);
    }

    /** 火・本・避難を守り切り、主を倒すと評価 S。 */
    @GameTest(template = "empty", batch = "memory", timeoutTicks = 400)
    public static void memoryRunWins(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer p = T.fakePlayer(helper, "memory1");
        Progression.setLevel(p, 55);
        int tile = 40;
        Memory.Run r = begin(level, p, tile, Memory.Scene.FIRES, Memory.Scene.BOOKS, Memory.Scene.FLEE);
        for (int[] f : MemoryCity.FIRES) {
            to(p, MemoryCity.at(tile, f));
            for (int k = 0; k < Memory.HOLD / Memory.STEP && r.on; k++) Memory.step(level, r);
        }
        T.check(r.stars == 1, "火を消しても守れない " + r.have);
        rest(level, r);
        for (int[] b : MemoryCity.BOOKS) {
            to(p, MemoryCity.at(tile, b));
            Memory.step(level, r);
        }
        T.check(r.stars == 2, "本を運んでも守れない " + r.have);
        rest(level, r);
        T.check(r.wards.size() == Memory.CITIZENS, "民の数");
        to(p, MemoryCity.at(tile, MemoryCity.CITIZENS));
        Memory.step(level, r);
        T.check(r.wards.stream().allMatch(w -> ((EscortEntity) w).owner() != null), "民がついて来ない");
        for (var w : r.wards) to(w, MemoryCity.at(tile, MemoryCity.ESCORT_AMBUSH.getFirst()));
        Memory.step(level, r);
        T.check(!r.mobs.isEmpty(), "待ち伏せが無い");
        r.wards.getFirst().discard();   // 1 人は助からなかった
        for (var w : List.copyOf(r.wards)) to(w, MemoryCity.at(tile, MemoryCity.HAVEN));
        Memory.step(level, r);
        T.check(r.stars == 3, "着いても守れない " + r.have);
        rest(level, r);
        T.check(r.step == Memory.LAST && r.boss == null, "主の番にならない");
        r.stateAt -= 80;
        Memory.step(level, r);
        T.check(r.boss != null && r.boss.isAlive() && r.boss.mobLevel() == r.level, "主が出ない");
        long exp0 = Progression.get(p).exp();
        long vel0 = com.mmmo.economy.Money.get(p);
        r.boss.setHealth(0F);
        Memory.step(level, r);
        T.check(r.over && com.mmmo.economy.Money.get(p) > vel0 && (Progression.get(p).exp() != exp0 || Progression.get(p).level() > 55), "報酬が無い");
        r.boss.discard();
        Parties.TEST_PLAYERS.remove(p.getUUID());
        helper.succeed();
    }

    /** 門は輪の中だけ進み、鐘は番が居る間は鳴らず、隊長は 3 人。しくじっても次へ進む。 */
    @GameTest(template = "empty", batch = "memory", timeoutTicks = 400)
    public static void memoryRunFails(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer p = T.fakePlayer(helper, "memory2");
        Progression.setLevel(p, 60);
        int tile = 42;
        Memory.Run r = begin(level, p, tile, Memory.Scene.GATE, Memory.Scene.BELLS, Memory.Scene.CAPTAINS);
        for (int k = 0; k < 8; k++) Memory.step(level, r);
        T.check(r.have == 0, "輪の外で進む");
        to(p, MemoryCity.at(tile, MemoryCity.GATE));
        for (int k = 0; k < 8; k++) Memory.step(level, r);
        T.check(r.have == 2 && r.mobs.size() == 3 && r.wards.contains(r.mobs.getFirst().getTarget()), "門 " + r.have + " " + r.mobs.size());
        for (var w : r.wards) w.discard();
        Memory.step(level, r);
        T.check(r.stars == 0 && !r.on, "門番が倒れても続く");
        rest(level, r);
        to(p, MemoryCity.at(tile, MemoryCity.BELLS.getFirst()));
        for (int k = 0; k < 6; k++) Memory.step(level, r);
        T.check(r.have == 0 && r.mobs.size() == 2, "番が居ても鳴る " + r.have + " " + r.mobs.size());
        slay(r);
        for (int k = 0; k < 5; k++) Memory.step(level, r);
        T.check(r.have == 1, "番を倒しても鳴らない");
        r.until = level.getGameTime();
        Memory.step(level, r);
        T.check(r.stars == 0 && !r.on, "時間切れにならない");
        rest(level, r);
        T.check(r.captains.size() == 3, "隊長の数 " + r.captains.size());
        for (MmmoMob m : r.captains) m.discard();
        Memory.step(level, r);
        T.check(r.stars == 1, "隊長を倒しても守れない");
        slay(r);
        T.check(Memory.grade(Memory.score(3, false, 100)).equals("S") && Memory.grade(Memory.score(3, true, 100)).equals("A") && Memory.grade(Memory.score(1, true, 99999)).equals("C")
                && Memory.grade(Memory.score(1, false, 99999)).equals("B"), "評価");
        Parties.TEST_PLAYERS.remove(p.getUUID());
        helper.succeed();
    }
}
