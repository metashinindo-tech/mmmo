package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.motion.MotionHits;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.weapon.WeaponTypes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 二刀流の通常攻撃の新しい 4 連(依頼者の指示書 2026-12-02。tools/gen_dual_anime.py)。
 * 時刻は指示書の表の範囲(予備・打撃・余韻・硬直。1 tick = 0.05 秒)、当てる手、締めの吹き飛ばし、前の 4 連が残っている事。
 * 4 撃目は前の 4 連の回転(dual_combo4)に戻した(依頼者 2026-12-02)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DualSlashGameTests {

    private static final float EPS = 1.0E-3F;

    @GameTest(template = "empty")
    public static void dualSlashTable(GameTestHelper helper) {
        String[] n = WeaponTypes.DUAL_COMBO;
        T.check(n[0].equals("biped/combat/dual_slash1") && n[3].equals("biped/combat/dual_combo4"), "二刀の通常攻撃が新しい 4 連(4 撃目は前の回転)でない");
        T.check(MotionTiming.get("biped/combat/dual_slash4") != null, "傾き軸の回転斬りが消えた");
        for (String old : WeaponTypes.DUAL_COMBO_PREV) T.check(MotionTiming.get(old) != null, "前の 4 連が消えた: " + old);
        MotionTiming[] m = new MotionTiming[4];
        for (int i = 0; i < 4; i++) {
            m[i] = MotionTiming.get(n[i]);
            T.check(m[i] != null && m[i].kind() == MotionTiming.Kind.ATTACK, n[i] + " が動きの表に無い");
        }
        T.check("right".equals(MotionTiming.hand(n[0])) && "left".equals(MotionTiming.hand(n[1])) && "both".equals(MotionTiming.hand(n[2])) && "both".equals(MotionTiming.hand(n[3])), "当てる手");
        // 予備(当たりの始まりまで): 1 = 2〜3、2 = 0〜1、3 = 3〜4、4 = 予備 4〜5 + 跳躍 2〜3 tick
        T.between(m[0].preDelay(), 0.10F - EPS, 0.15F + EPS, "1 撃目の予備");
        T.between(m[1].preDelay(), 0F, 0.05F + EPS, "2 撃目の予備");
        T.between(m[2].preDelay(), 0.15F - EPS, 0.20F + EPS, "3 撃目の予備");
        // 締めほど長い(予備・余韻。指示書: 1・2 撃目で等間隔にしない、4 撃目は長めに止める)
        T.check(m[1].preDelay() < m[0].preDelay() && m[0].preDelay() < m[2].preDelay(), "予備の長さの山");
        T.check(m[3].recovery() - m[3].contact() > m[2].recovery() - m[2].contact(), "4 撃目の止めが短い");
        T.check(m[0].grade() == HitGrade.LIGHT && m[1].grade() == HitGrade.LIGHT && m[2].grade() == HitGrade.HEAVY && m[3].grade() == HitGrade.HEAVY, "被弾側ののけぞり(段階)");
        T.check(MotionTiming.knock("biped/combat/dual_slash4") > 0F && MotionTiming.knock(n[0]) == 0F && MotionTiming.knock(n[2]) == 0F, "吹き飛ばしは傾き軸の回転斬りだけ");
        helper.succeed();
    }

    /** 吹き飛ばしは攻めた側から離れる向き。 */
    @GameTest(template = "empty")
    public static void dualSlashKnockAway(GameTestHelper helper) {
        Husk a = helper.spawnWithNoFreeWill(EntityType.HUSK, 4F, 2F, 4F);
        Husk t = helper.spawnWithNoFreeWill(EntityType.HUSK, 4F, 2F, 6F);
        t.setDeltaMovement(Vec3.ZERO);
        MotionHits.knock(a, t, MotionTiming.knock("biped/combat/dual_slash4"));
        Vec3 away = new Vec3(t.getX() - a.getX(), 0, t.getZ() - a.getZ()).normalize();
        Vec3 v = t.getDeltaMovement();
        T.check(new Vec3(v.x, 0, v.z).dot(away) > 0.5, "吹き飛ばしが離れる向きでない " + v);
        helper.succeed();
    }
}
