package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.AshLayout;
import com.mmmo.world.AshShape;
import com.mmmo.world.BonesLayout;
import com.mmmo.world.BonesShape;
import com.mmmo.world.ClimbDescent;
import com.mmmo.world.ColossusLayout;
import com.mmmo.world.ColossusShape;
import com.mmmo.world.DungeonRun;
import com.mmmo.world.DungeonSite;
import com.mmmo.world.Dungeons;
import com.mmmo.world.TreeLayout;
import com.mmmo.world.TreeShape;
import com.mmmo.world.WaterfallLayout;
import com.mmmo.world.WaterfallShape;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 上へ登るダンジョンの降り道(2026-11-29。docs/notes/p4-climb.md の「降り道」)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ClimbDescentGameTests {

    /** 格子 1 つ(世界の座標で引く)。 */
    record Grid(short[] g, String[] names, int nx, int nz, int ny, int below, int cx, int g0, int cz) {
        int mat(int x, int y, int z) {
            int i = x - cx + nx, j = y - g0 + below, k = z - cz + nz;
            if (j < 0) return -1;
            if (i < 0 || k < 0 || i > nx * 2 || k > nz * 2 || j >= ny) return 0;
            return g[(j * (nz * 2 + 1) + k) * (nx * 2 + 1) + i] & 0xFF;
        }

        boolean soft(int x, int y, int z) {
            int m = mat(x, y, z);
            return m == 0 || m > 0 && SOFT.contains(names[m]);
        }
    }

    static final Set<String> SOFT = Set.of("air", "chain", "lantern", "soul_lantern", "dead_bush", "snow");

    static Grid grid(String id) {
        return switch (id) {
            case "colossus" -> new Grid(ColossusShape.grid(), ColossusShape.M_NAMES, ColossusShape.NX, ColossusShape.NZ, ColossusShape.NY, ColossusShape.BELOW,
                    ColossusLayout.CX, ColossusLayout.G, ColossusLayout.CZ);
            case "frozen_falls" -> new Grid(WaterfallShape.grid(), WaterfallShape.M_NAMES, WaterfallShape.NX, WaterfallShape.NZ, WaterfallShape.NY, WaterfallShape.BELOW,
                    WaterfallLayout.CX, WaterfallLayout.G(), WaterfallLayout.CZ);
            case "beast_bones" -> new Grid(BonesShape.grid(), BonesShape.M_NAMES, BonesShape.NX, BonesShape.NZ, BonesShape.NY, BonesShape.BELOW,
                    BonesLayout.CX, BonesLayout.G(), BonesLayout.CZ);
            case "elder_hollow" -> new Grid(TreeShape.grid(), TreeShape.M_NAMES, TreeShape.NX, TreeShape.NZ, TreeShape.NY, TreeShape.BELOW,
                    TreeLayout.CX, TreeLayout.G(), TreeLayout.CZ);
            default -> new Grid(AshShape.grid(), AshShape.M_NAMES, AshShape.NX, AshShape.NZ, AshShape.NY, AshShape.BELOW,
                    AshLayout.CX, AshLayout.G(), AshLayout.CZ);
        };
    }

    /** 体(幅 0.8・高さ 1.8)が a から b まで、格子の固い所に触れずに通れるか。通れなければ当たった所。 */
    static String sweep(Grid gr, Vec3 a, Vec3 b) {
        int n = (int) (a.distanceTo(b) * 3) + 1;
        for (int s = 0; s <= n; s++) {
            Vec3 p = a.lerp(b, s / (double) n);
            for (double du : new double[] {-0.4, 0.4}) for (double dv : new double[] {-0.4, 0.4}) for (double dy : new double[] {0, 0.9, 1.8}) {
                int x = (int) Math.floor(p.x + du), y = (int) Math.floor(p.y + dy), z = (int) Math.floor(p.z + dv);
                if (!gr.soft(x, y, z)) return x + "," + y + "," + z + " " + (gr.mat(x, y, z) < 0 ? "地面" : gr.names()[gr.mat(x, y, z)]);
            }
        }
        return null;
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void climbDescentLedgesAndGlidesAreClear(GameTestHelper helper) {
        int n = 0;
        for (DungeonSite site : Dungeons.ALL) {
            if (site.descent() == null) continue;
            n++;
            Grid gr = grid(site.id());
            Vec3 c = ClimbDescent.center(site), l = ClimbDescent.ledge(site), o = ClimbDescent.out(site);
            // 闘技場の真ん中から台の先まで歩ける(足元が固く、体の所が空いている)
            for (double t = 0; t <= 1.0001; t += 0.02) {
                Vec3 p = c.lerp(l, t);
                int x = (int) Math.floor(p.x), y = (int) Math.floor(p.y), z = (int) Math.floor(p.z);
                T.check(!gr.soft(x, y - 1, z), site.id() + ": 降り口へ歩く所に床が無い: " + x + "," + (y - 1) + "," + z);
                T.check(gr.soft(x, y, z) && gr.soft(x, y + 1, z), site.id() + ": 降り口へ歩く所が塞がっている: " + x + "," + y + "," + z);
            }
            // 台の先 → 外へ滑る → 地面の近くまで真下へ、どこにも当たらない
            Vec3 start = l.add(o.subtract(l).normalize().scale(1.0)).add(0, 0.2, 0);
            Vec3 mid = new Vec3(o.x, l.y + 0.2, o.z), low = new Vec3(o.x, gr.g0() + 3, o.z);
            String hit = sweep(gr, start, mid);
            T.check(hit == null, site.id() + ": 外へ滑る所が当たる: " + hit);
            hit = sweep(gr, mid, low);
            T.check(hit == null, site.id() + ": 真下へ降りる所が当たる: " + hit);
            // 格子の外の地形も、滑空の高さより十分低い
            for (double t = 0; t <= 1.0001; t += 0.05) {
                Vec3 p = start.lerp(mid, t);
                int h = com.mmmo.world.WorldShape.height((int) Math.floor(p.x), (int) Math.floor(p.z));
                T.check(h < l.y - 4, site.id() + ": 滑空の下の地形が高い: " + h);
            }
            T.check(site.descent()[2] > site.descent()[1] + 2, site.id() + ": 降り始める所が台に近すぎる");
        }
        T.check(n == 5, "降り道のあるダンジョンが 5 でない: " + n);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void climbDescentGlidesOutThenDownAndEnds(GameTestHelper helper) {
        DungeonSite site = Dungeons.byId("sky_isles");
        var p = T.fakePlayer(helper, "descender");
        DungeonRun.Run run = DungeonRun.run(helper.getLevel(), site);
        Vec3 l = ClimbDescent.ledge(site), o = ClimbDescent.out(site);
        // 宝を受け取る前は台に乗っても降りない
        run.claimed.remove(p.getUUID());
        p.setPos(l.x, l.y, l.z);
        T.check(!ClimbDescent.tryStart(p, site) && !ClimbDescent.flying(p), "宝の前に降り始めた");
        // 受け取った後は降り始め、外へ高さを保って滑る(ゆっくり落ちる効き目)
        run.claimed.add(p.getUUID());
        T.check(ClimbDescent.tryStart(p, site), "台の先で降り始めない");
        var f = ClimbDescent.flight(p);
        T.check(f != null && f.phase == ClimbDescent.OUT, "外へ滑る段でない");
        T.check(!ClimbDescent.fly(p, f), "すぐ終わった");
        Vec3 v = p.getDeltaMovement(), want = o.subtract(l);
        T.check(v.x * want.x + v.z * want.z > 0 && Math.abs(v.y) <= 0.1 + 1e-6, "外へ滑らない: " + v);
        T.check(p.hasEffect(MobEffects.SLOW_FALLING), "ゆっくり落ちる効き目が無い");
        // 降り始める所に着くと真下へ
        p.setPos(o.x, o.y, o.z);
        p.setOnGround(false);
        ClimbDescent.fly(p, f);
        T.check(f.phase == ClimbDescent.DOWN && p.getDeltaMovement().y < -0.5, "真下へ降りない: " + p.getDeltaMovement());
        // 着いたら終わる(帰す所へ飛ばさない)
        p.setPos(o.x, AshLayout.G(), o.z);
        p.setOnGround(true);
        T.check(ClimbDescent.fly(p, f) && !ClimbDescent.flying(p), "着いても終わらない");
        T.check(Math.abs(p.getX() - o.x) < 0.01, "着いた所から動かした");
        // 向きの純関数: 遠くても速さは上限まで
        Vec3 s = ClimbDescent.steer(Vec3.ZERO, new Vec3(100, 0, 0), ClimbDescent.OUT);
        T.check(Math.abs(s.x - ClimbDescent.SPEED_OUT) < 1e-6 && s.z == 0, "滑る速さ: " + s);
        run.claimed.remove(p.getUUID());
        ClimbDescent.forget(p);
        helper.succeed();
    }
}
