package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.world.RaidArenas;
import com.mmmo.world.Raids;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * レイドの専用の場(2026-11-25。依頼者の決定: 別の次元・ボスごとに地域の主題・今の鐘から飛ぶ・巨像と飛竜も移す)。
 * 場は場所ごとに離れていて、床の上に立てる・壁と見えない壁で囲まれる。ボスは場に出てレイドのボスになり、負けると消える。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RaidArenaGameTests {

    private RaidArenaGameTests() {}

    private static boolean solid(ServerLevel l, int x, int y, int z) {
        BlockPos p = new BlockPos(x, y, z);
        return !l.getBlockState(p).getCollisionShape(l, p).isEmpty();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void raidArenaBuiltAndBoss(GameTestHelper helper) {
        // テストのサーバーには本作の次元が無いので、今の次元に建てる(本番の次元はクライアントの起動で確かめる)
        ServerLevel a = Raids.arenaLevel(helper.getLevel().getServer());
        if (a == null) a = helper.getLevel();
        for (Raids.Site s : Raids.SITES) {
            RaidArenas.Arena ar = s.arena;
            T.check(ar.radius() >= 26 && ar.contains(ar.bossSpot().x, ar.bossSpot().z), s.id + " の場の大きさ");
            for (int i = 0; i < 12; i++) T.check(ar.contains(ar.playerSpot(i, 12).x, ar.playerSpot(i, 12).z), s.id + " の降り立つ所が外");
            T.check(ar.bossSpot().distanceTo(ar.playerSpot(0, 1)) > ar.radius() * 0.8, s.id + " のボスと参加者が近い");
        }
        // 場を建てる(一番小さい牧場): 床に立てる・壁と見えない壁・建てた版を覚える
        Raids.Site site = Raids.PASTURE;
        RaidArenas.Arena ar = site.arena;
        RaidArenas.ensure(a, ar);
        T.check(RaidArenas.isBuilt(a, ar), "建てた版を覚えない");
        int y = RaidArenas.FLOOR_Y, cx = ar.x(), cz = ar.z(), r = ar.radius();
        for (Vec3 v : new Vec3[] {ar.center(), ar.bossSpot(), ar.playerSpot(0, 1), new Vec3(cx + r - 1.5, y, cz + 0.5), new Vec3(cx + 0.5, y, cz - r + 1.5)}) {
            int x = (int) Math.floor(v.x), z = (int) Math.floor(v.z);
            T.check(solid(a, x, y - 1, z) && !solid(a, x, y, z) && !solid(a, x, y + 1, z), "床に立てない: " + v);
        }
        T.check(solid(a, cx + r + 1, y, cz) && solid(a, cx + r + 1, y + 1, cz), "壁が無い");
        T.check(a.getBlockState(new BlockPos(cx + r + 1, y + 6, cz)).is(Blocks.BARRIER) && a.getBlockState(new BlockPos(cx, y + RaidArenas.BARRIER_H, cz - r - 2)).is(Blocks.BARRIER), "見えない壁が無い");
        T.check(!solid(a, cx, y + 6, cz), "場の上が塞がっている");
        // 火口の竜の場: 業火から隠れる岩(火口の足場と同じ所)
        RaidArenas.Arena cr = Raids.CRATER.arena;
        RaidArenas.ensure(a, cr);
        for (int[] k : com.mmmo.world.WorldShape.ARENA_ROCKS) {
            int rx = cr.x() + k[0], rz = cr.z() + k[1];
            T.check(solid(a, rx, y + com.mmmo.world.WorldShape.ROCK_H - 1, rz) && !solid(a, rx, y + com.mmmo.world.WorldShape.ROCK_H, rz) && cr.contains(rx, rz), "岩が無い: " + k[0] + ", " + k[1]);
        }
        // ボス: 場に出てレイドのボスになる。負けると消える
        ServerPlayer p = T.fakePlayer(helper, "raid_arena");
        com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);
        AltarBoss b = Raids.startInArenaForTest(helper.getLevel(), site, java.util.List.of(p));
        try {
            T.check(b != null && b.level() == a && b.raid() && b.getType() == site.type(), "ボスが場に出ない");
            T.check(ar.contains(b.getX(), b.getZ()) && Math.abs(b.getY() - y) < 1.5, "ボスの出た所: " + b.position());
            T.check(Raids.state(site) == Raids.State.FIGHT && Raids.inRaid(p.getUUID()), "戦いの状態にならない");
            Raids.failForTest(helper.getLevel(), site);
            T.check(!b.isAlive() && Raids.state(site) == Raids.State.IDLE, "負けてもボスが残る");
        } finally {
            if (b != null && b.isAlive()) b.discard();
            Raids.reset();
            com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
        }
        helper.succeed();
    }
}
