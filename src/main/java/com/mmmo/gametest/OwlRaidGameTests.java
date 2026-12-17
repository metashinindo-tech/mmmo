package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.kinds.MaskOwl;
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
 * 仮面の大梟のレイドの大技(2026-11-25。百眼の監視・羽根の嵐)。
 * 百眼: 目が開き切っている時刻・止まっていれば撃たれない・動くと撃たれる・撃たれた直後は続けて撃たれない・閉じている間は動ける。
 * 嵐: 隙間の詰め方・隙間の中は当たらない・壁の厚みと進み・壁 1 枚につき 1 回・壁の数と向き。大技の時刻(表)が絵の決まりと合っている。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OwlRaidGameTests {

    private OwlRaidGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void owlWatchAndStorm(GameTestHelper helper) {
        var wt = MoveTimings.of("mask_owl", "raid_watch", null);
        var st = MoveTimings.of("mask_owl", "raid_storm", null);
        T.check(wt.windup() == 34 && wt.active() == MobFx.WATCH_TOTAL && st.windup() == 40
                && st.active() >= (MaskOwl.STORM_BANDS - 1) * MaskOwl.STORM_BEAT + MaskOwl.stormTravel(), "梟の大技の時刻");
        // 百眼: 開き切るまで・閉じてからは撃たれない
        int[] w0 = MobFx.WATCH_OPEN[0], w1 = MobFx.WATCH_OPEN[1], last = MobFx.WATCH_OPEN[MobFx.WATCH_OPEN.length - 1];
        T.check(!MobFx.watching(w0[0]) && !MobFx.watching(w0[0] + MobFx.WATCH_GRACE - 1) && MobFx.watching(w0[0] + MobFx.WATCH_GRACE) && MobFx.watching(w0[0] + w0[1] - 1)
                && !MobFx.watching(w0[0] + w0[1]) && !MobFx.watching(w1[0] - 1) && MobFx.watching(w1[0] + MobFx.WATCH_GRACE)
                && last[0] + last[1] + MobFx.WATCH_CLOSE <= MobFx.WATCH_TOTAL, "目の開く時刻");
        T.check(!MaskOwl.moved(new Vec3(0, 64, 0), new Vec3(0.5, 64, 0.5)) && MaskOwl.moved(new Vec3(0, 64, 0), new Vec3(0.9, 64, 0)) && MaskOwl.moved(new Vec3(0, 64, 0), new Vec3(0, 65, 0)), "動いたか");
        // 嵐: 隙間
        double[] gaps = {-21.25, 1.5, 19.75};
        double[] back = MobFx.unpackGaps(MobFx.packGaps(gaps));
        T.check(back.length == MobFx.STORM_GAPS && Math.abs(back[0] - gaps[0]) < 1e-9 && Math.abs(back[1] - gaps[1]) < 1e-9 && Math.abs(back[2] - gaps[2]) < 1e-9, "隙間の詰め方");
        T.check(!MaskOwl.stormHit(0, 1.5, -0.3, 0.25, gaps) && !MaskOwl.stormHit(0, 1.5 + MaskOwl.STORM_GAP - 0.1, -0.3, 0.25, gaps)
                && MaskOwl.stormHit(0, 1.5 + MaskOwl.STORM_GAP + 0.2, -0.3, 0.25, gaps) && MaskOwl.stormHit(0, 10, -0.3, 0.25, gaps), "隙間の中か");
        T.check(!MaskOwl.stormHit(3, 10, -0.3, 0.25, gaps) && !MaskOwl.stormHit(-3, 10, -0.3, 0.25, gaps) && MaskOwl.stormHit(1.2, 10, -0.3, 0.25, gaps), "壁の厚み");
        for (int i = 0; i < 20; i++) {
            double[] g = MaskOwl.stormGaps(RandomSource.create(i));
            T.check(g.length == MobFx.STORM_GAPS && g[0] < g[1] && g[1] < g[2] && g[1] - g[0] > 2 * MaskOwl.STORM_GAP + 2 && g[2] - g[1] > 2 * MaskOwl.STORM_GAP + 2
                    && Math.abs(g[0]) < MaskOwl.STORM_R - 3 && Math.abs(g[2]) < MaskOwl.STORM_R - 3, "隙間の並び");
        }
        ServerLevel level = helper.getLevel();
        MaskOwl owl = helper.spawnWithNoFreeWill(ModEntityTypes.MASK_OWL.get(), 3.5F, 2F, 3.5F);
        owl.startRaid(4);
        T.check(owl.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_watch")) && owl.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_storm")), "レイドの大技が無い");
        ServerPlayer a = T.fakePlayer(helper, "owl_raid_a"), b = T.fakePlayer(helper, "owl_raid_b");
        a.moveTo(owl.getX() + 6, owl.getY(), owl.getZ(), 0F, 0F);
        b.moveTo(owl.getX() - 6, owl.getY(), owl.getZ(), 0F, 0F);
        owl.setRaidSpot(owl.position());
        // 百眼: 開き切る前は動いても撃たれない。開き切ってから動いた人だけ撃たれる
        owl.openWatch(level, 34);
        T.check(owl.watchOn(), "百眼が始まらない");
        T.check(owl.tickWatch(level, 2, List.of(a, b)) == 0, "開き切る前に撃たれた");
        int k = MobFx.WATCH_GRACE;
        T.check(owl.tickWatch(level, k, List.of(a, b)) == 0, "見られ始めで撃たれた");
        T.check(owl.tickWatch(level, k + 1, List.of(a, b)) == 0, "止まっているのに撃たれた");
        a.moveTo(a.getX() + 2, a.getY(), a.getZ(), 0F, 0F);
        T.check(owl.tickWatch(level, k + 2, List.of(a, b)) == 1, "動いたのに撃たれない");
        a.moveTo(a.getX() + 2, a.getY(), a.getZ(), 0F, 0F);
        T.check(owl.tickWatch(level, k + 3, List.of(a, b)) == 0, "撃たれた直後に続けて撃たれた");
        // 閉じている間は動ける(次に開いた時は、その場所から数え直す)
        a.moveTo(a.getX() + 3, a.getY(), a.getZ(), 0F, 0F);
        T.check(owl.tickWatch(level, w0[0] + w0[1] + 2, List.of(a, b)) == 0, "閉じているのに撃たれた");
        owl.endWatch();
        T.check(!owl.watchOn(), "百眼が止まらない");
        // 嵐: 壁 3 枚(向きは毎回変わる)。壁の通り道の、隙間でない所に居る人に 1 回だけ当たる
        owl.planStorm(RandomSource.create(7));
        T.check(owl.bands().size() == MaskOwl.STORM_BANDS && owl.stormOn(), "壁の数");
        MaskOwl.Band b0 = owl.bands().get(0), b1 = owl.bands().get(1);
        T.check(Math.abs(b0.dir().length() - 1) < 1e-6 && Math.abs(b0.dir().dot(b1.dir())) < 0.8 && b1.launch() == MaskOwl.STORM_BEAT, "壁の向きと時刻");
        Vec3 side = new Vec3(-b0.dir().z, 0, b0.dir().x), c = owl.position();
        Vec3 inGap = c.add(side.scale(b0.gaps()[1])), solid = c.add(side.scale(b0.gaps()[1] + MaskOwl.STORM_GAP + 2));
        a.moveTo(inGap.x, c.y, inGap.z, 0F, 0F);
        b.moveTo(solid.x, c.y, solid.z, 0F, 0F);
        int mid = (int) Math.round(MaskOwl.STORM_R / MobFx.STORM_SPEED);     // 壁が真ん中を通る時刻
        T.check(owl.tickStorm(level, mid - 6, List.of(a, b)) == 0, "壁が来る前に当たった");
        int hits = 0;
        for (int i = mid - 3; i <= mid + 3; i++) hits += owl.tickStorm(level, i, List.of(a, b));
        T.check(hits == 1, "壁の当たり(隙間の人は当たらず、壁の人は 1 回): " + hits);
        owl.endStorm();
        T.check(!owl.stormOn() && owl.bands().isEmpty(), "嵐が止まらない");
        owl.discard();
        helper.succeed();
    }
}
