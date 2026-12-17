package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.kinds.StarRam;
import com.mmmo.mob.prop.IceProp;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 星降りの大角羊のレイドの大技(2026-11-25。流星群・星座の鎖)。
 * 流星群: 波の形(場の中だけ・重ならない・3 波)・時刻が表に収まる・円の中の人だけ当たる。
 * 星座の鎖: つなぐ人数・鎖の長さへ引き戻す・錨を壊すと外れる・羊の突進が錨に刺さると外れてダウン・時間切れで外れる。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RamRaidGameTests {

    private RamRaidGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ramShowerAndChain(GameTestHelper helper) {
        var st = MoveTimings.of("star_ram", "raid_shower", null);
        var ct = MoveTimings.of("star_ram", "raid_chain", null);
        T.check(st.windup() == 40 && ct.windup() == 30 && ct.active() > StarRam.CHAIN_FALL, "羊の大技の時刻");
        // 波の形
        List<StarRam.Drop> sweep = StarRam.sweepWave(RandomSource.create(3), 0.7, 5.4, 7.6, 5, 20, 0);
        List<StarRam.Drop> spiral = StarRam.spiralWave(RandomSource.create(3), 0.2, 3, 4, 90, 1);
        T.check(sweep.size() > 40 && spiral.size() > 30, "流星の数: " + sweep.size() + " / " + spiral.size());
        for (StarRam.Drop d : sweep) T.check(Math.hypot(d.x(), d.z()) <= StarRam.SHOWER_R + 1e-6 && d.tick() >= 20, "列の波が場の外");
        for (StarRam.Drop d : spiral) T.check(Math.hypot(d.x(), d.z()) <= StarRam.SHOWER_R + 2 && d.tick() >= 90, "渦の波が場の外");
        // 同じ列の円どうしは重ならない(間を抜けられる)
        for (int i = 0; i < sweep.size(); i++)
            for (int j = i + 1; j < sweep.size(); j++)
                if (sweep.get(i).tick() == sweep.get(j).tick())
                    T.check(Math.hypot(sweep.get(i).x() - sweep.get(j).x(), sweep.get(i).z() - sweep.get(j).z()) > StarRam.SHOWER_R_HIT * 2, "同じ列の円が重なる");
        T.check(StarRam.chainCount(1) == 1 && StarRam.chainCount(2) == 1 && StarRam.chainCount(3) == 1 && StarRam.chainCount(6) == 2 && StarRam.chainCount(12) == 4, "鎖の人数");
        Vec3 an = new Vec3(0, 64, 0);
        T.check(StarRam.leash(an, new Vec3(3, 64, 0), StarRam.CHAIN_LEN) == null, "鎖の中なのに引き戻した");
        Vec3 back = StarRam.leash(an, new Vec3(9, 65, 0), StarRam.CHAIN_LEN);
        T.check(back != null && back.x < StarRam.CHAIN_LEN && back.x > StarRam.CHAIN_LEN - 1 && back.y == 65 && Math.abs(back.z) < 1e-9, "鎖の長さへ引き戻す");
        ServerLevel level = helper.getLevel();
        StarRam r = helper.spawnWithNoFreeWill(ModEntityTypes.STAR_RAM.get(), 4.5F, 2F, 4.5F);
        r.startRaid(3);
        T.check(r.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_shower")) && r.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_chain")), "レイドの大技が無い");
        ServerPlayer a = T.fakePlayer(helper, "ram_raid_a"), b = T.fakePlayer(helper, "ram_raid_b");
        // 流星群: 3 波・表の発動に収まる・円の中の人だけ当たる
        r.setRaidSpot(r.position());
        r.planShower(RandomSource.create(11));
        T.check(r.showerOn() && r.drops().stream().mapToInt(StarRam.Drop::wave).distinct().count() == 3 && r.showerEnd() < st.active(), "流星群の波と時刻: " + r.showerEnd());
        StarRam.Drop d0 = r.drops().get(0);
        a.moveTo(r.getX() + d0.x(), r.getY(), r.getZ() + d0.z(), 0F, 0F);
        // b は同じ時刻のどの円にも入らない所(円の真ん中から遠い側)
        Vec3 far = null;
        for (double dx = -2; dx <= 2 && far == null; dx += 0.5) {
            Vec3 p = new Vec3(d0.x() + StarRam.SHOWER_R_HIT + 0.6 + dx * 0, 0, d0.z() + dx);
            boolean free = true;
            for (StarRam.Drop d : r.drops()) if (d.tick() == d0.tick() && Math.hypot(d.x() - p.x, d.z() - p.z) <= StarRam.SHOWER_R_HIT) free = false;
            if (free) far = p;
        }
        T.check(far != null, "円の外の場所が無い");
        b.moveTo(r.getX() + far.x, r.getY(), r.getZ() + far.z, 0F, 0F);
        T.check(r.tickShower(level, d0.tick() - MobFx.METEOR_TICKS, List.of(a, b)) == 0, "円が出た時に当たった");
        T.check(r.tickShower(level, d0.tick(), List.of(a, b)) == 1, "流星の当たり(円の中の人だけ)");
        r.endShower();
        T.check(!r.showerOn(), "流星群が止まらない");
        // 星座の鎖: つなぐ → 長さへ引き戻す → 錨を壊すと外れる
        var ds = level.damageSources();
        Vec3 spot = r.position().add(8, 0, 0);
        a.moveTo(spot.x + 2, spot.y, spot.z, 0F, 0F);
        IceProp anchor = r.chainTo(level, a, spot);
        T.check(anchor != null && anchor.isAlive() && anchor.kind() == IceProp.CHAIN && anchor.endB() == a.getId() && r.chainsNow() == 1, "鎖でつながらない");
        T.near(anchor.getMaxHealth(), r.getMaxHealth() * StarRam.CHAIN_HP / 3, r.getMaxHealth() * 1e-4, "錨の体力");
        a.moveTo(spot.x + 9, spot.y, spot.z, 0F, 0F);
        r.tickRaidChains(level);
        T.check(Math.abs(a.getX() - spot.x) <= StarRam.CHAIN_LEN + 1e-6, "鎖の外へ出られた: " + (a.getX() - spot.x));
        T.check(!anchor.hurt(ds.mobAttack(r), 5F), "敵の技で錨が減る");
        anchor.hurt(ds.playerAttack(b), 1.0E6F);
        T.check(!anchor.isAlive() && r.chainsNow() == 0, "錨を壊しても外れない");
        // 羊の突進が錨に刺さる → 外れてダウン
        Vec3 ahead = r.position().add(0, 0, -2.0);
        IceProp second = r.chainTo(level, a, ahead);
        T.check(second != null && r.chainsNow() == 1, "2 本目がつながらない");
        r.setMoveVec(new Vec3(0, 0, -1));
        T.check(r.hornIntoCrystal() && r.isDown() && r.chainsNow() == 0 && second.isRemoved(), "突進が錨に刺さらない");
        // 時間切れ → 星が弾けて外れる
        IceProp third = r.chainTo(level, a, r.position().add(-8, 0, 0));
        a.moveTo(r.getX() - 7, r.getY(), r.getZ(), 0F, 0F);
        third.tickCount = StarRam.CHAIN_LIFE;
        r.tickRaidChains(level);
        T.check(r.chainsNow() == 0 && third.isRemoved(), "時間切れで外れない");      // 傷はテスト用の人には入らない(FakePlayer は傷を受けない)
        r.discard();
        helper.succeed();
    }
}
