package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.loot.BossCards;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.StarRam;
import com.mmmo.world.StarCrystal;
import com.mmmo.world.StarRamNight;
import com.mmmo.world.WorldLayout;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 星降りの大角羊(リーフェ平原の夜の主)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class StarRamGameTests {

    /** 技 8 種 + 咆哮の時刻が表にある。カードの能力。夜の出現と東の牧場の内外。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void starRamRules(GameTestHelper helper) {
        StarRam r = helper.spawnWithNoFreeWill(ModEntityTypes.STAR_RAM.get(), 4.5F, 2F, 4.5F);
        T.check(r.moveGoal().moves().size() == 9, "技の数: " + r.moveGoal().moves().size());
        for (Move mv : r.moveGoal().moves()) T.check(MoveTimings.of(StarRam.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        T.check(BossCards.LINES.get(BossCards.STAR) != null && BossCards.LINES.get(BossCards.STAR).size() == 2, "カードの能力が無い");
        T.check(BossCards.starMult(true) > 1F && BossCards.starMult(false) == 1F, "夜の上乗せ");
        T.check(StarRamNight.canAppear(true, 5, -1, false) && !StarRamNight.canAppear(false, 5, -1, false), "夜だけ");
        WorldLayout.Zone z = StarRamNight.zone();
        T.check(z != null, "東の牧場の狩場が無い");
        T.check(StarRamNight.inZone(z.x(), z.z()) && !StarRamNight.inZone(z.x() + z.radius() + 5, z.z()), "東の牧場の内外");
        for (com.mmmo.mob.kinds.Constellations.Sky s : com.mmmo.mob.kinds.Constellations.ALL) {
            var pts = com.mmmo.mob.kinds.Constellations.layout(s, StarRam.SKY_R);
            T.check(pts.size() == s.stars().length && pts.size() + 0 <= StarRam.MAX_CRYSTALS, s.id() + " の星の数");
            double far = 0;
            for (var p : pts) far = Math.max(far, Math.hypot(p.x, p.z));
            T.check(Math.abs(far - StarRam.SKY_R) < 1e-6, s.id() + " の広がり: " + far);
            for (int[] e : s.lines()) T.check(e[0] < pts.size() && e[1] < pts.size(), s.id() + " の線の番号");
        }
        r.discard();
        helper.succeed();
    }

    /** 水晶を刺せる(上限まで)。突進が水晶に当たると水晶が割れてダウンする。持ち主が消えると水晶も消える。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void starRamHornsIntoCrystal(GameTestHelper helper) {
        StarRam r = helper.spawnWithNoFreeWill(ModEntityTypes.STAR_RAM.get(), 4.5F, 2F, 4.5F);
        Vec3 at = r.position().add(0, 0, -2.0);
        T.check(r.plantCrystal(at), "水晶が刺さらない");
        for (int i = 1; i < StarRam.MAX_CRYSTALS + 2; i++) r.plantCrystal(r.position().add(10 + i, 0, 10));
        T.check(r.crystals().size() == StarRam.MAX_CRYSTALS, "水晶の上限: " + r.crystals().size());
        StarCrystal first = r.crystals().get(0);
        r.setMoveVec(new Vec3(0, 0, -1));
        T.check(r.hornIntoCrystal(), "突進が水晶に刺さらない");
        T.check(first.isRemoved(), "水晶が割れない");
        T.check(r.isDown(), "ダウンしない");
        T.check(r.crystals().size() == StarRam.MAX_CRYSTALS - 1, "割れた水晶が残る");
        StarCrystal other = r.crystals().get(0);
        r.discard();
        T.check(other.isRemoved(), "持ち主が消えても水晶が残る");
        helper.succeed();
    }
}
