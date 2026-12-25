package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.kinds.GoblinWarlord;
import com.mmmo.mob.kinds.Scarecrow;
import com.mmmo.mob.ai.MoveTimings;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** リーフェ P4 の新しい敵 4(案山子・花蜂・ゴブリンの戦頭・結晶角の野牛): 技の数と時刻の表、案山子の火の弱点、戦頭の大盾(正面 0.6 倍・背中 1.5 倍)、出現表。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class LeafeMobGameTests {

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void leafeNewMobs(GameTestHelper helper) {
        List<MmmoMob> mobs = List.of(helper.spawnWithNoFreeWill(ModEntityTypes.SCARECROW.get(), 2.5F, 2F, 2.5F),
                helper.spawnWithNoFreeWill(ModEntityTypes.FLOWER_BEE.get(), 4.5F, 2F, 2.5F),
                helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN_WARLORD.get(), 2.5F, 2F, 5.5F),
                helper.spawnWithNoFreeWill(ModEntityTypes.CRYSTAL_BISON.get(), 5.5F, 2F, 5.5F));
        int[] counts = {3, 3, 4, 3};   // 花蜂の 3 つ目は呼び声(2026-12-24)
        for (int i = 0; i < mobs.size(); i++) {
            MmmoMob m = mobs.get(i);
            T.check(m.moveGoal().moves().size() == counts[i], m.kindId() + " の技の数: " + m.moveGoal().moves().size());
            for (var mv : m.moveGoal().moves()) T.check(MoveTimings.of(m.kindId(), mv.id, null) != null, m.kindId() + "/" + mv.id + " の時刻の表が無い");
        }
        // 案山子: 火は 1.5 倍
        Scarecrow s = (Scarecrow) mobs.get(0);
        s.setMobLevel(30);
        T.near(loss(s, helper.getLevel().damageSources().inFire(), 4F), 4F * Scarecrow.FIRE_MULT, 1e-3, "案山子の火の弱点");
        // 戦頭: 正面 0.6 倍、背中 1.5 倍
        ServerPlayer p = T.fakePlayer(helper, "warlord");
        GoblinWarlord w = (GoblinWarlord) mobs.get(2);
        w.setMobLevel(30);
        Vec3 f = Vec3.directionFromRotation(0F, w.yBodyRot);
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        p.moveTo(w.getX() + f.x * 3, w.getY(), w.getZ() + f.z * 3);
        T.near(loss(w, src, 4F), 4F * GoblinWarlord.FRONT_MULT, 1e-3, "戦頭の正面");
        p.moveTo(w.getX() - f.x * 3, w.getY(), w.getZ() - f.z * 3);
        T.near(loss(w, src, 4F), 4F * GoblinWarlord.BACK_MULT, 1e-3, "戦頭の背中");
        for (MmmoMob m : mobs) m.discard();
        helper.succeed();
    }

    /** 精鋭の予兆は赤いエリア(依頼者の決定 2026-11-15): 戦頭の鉈の二連 = 前の扇、野牛の突進 = 相手へ向けた直線。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "leafe_bosses")
    public static void leafeEliteRedAreas(GameTestHelper helper) {
        GoblinWarlord w = helper.spawn(ModEntityTypes.GOBLIN_WARLORD.get(), 2.5F, 2F, 2.5F);
        com.mmmo.mob.kinds.CrystalBison b = helper.spawn(ModEntityTypes.CRYSTAL_BISON.get(), 7.5F, 2F, 2.5F);
        var foe = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 2.5F, 2F, 4.5F);
        var far = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 7.5F, 2F, 12.5F);
        w.setMobLevel(9);
        b.setMobLevel(9);
        helper.runAfterDelay(2, () -> {
            w.forceTarget(foe);
            b.forceTarget(far);
            T.check(w.moveGoal().force("slash"), "鉈の二連が無い");
            T.check(b.moveGoal().force("charge"), "突進が無い");
        });
        helper.succeedWhen(() -> {
            if (w.areas().isEmpty() || b.areas().isEmpty()) throw new net.minecraft.gametest.framework.GameTestAssertException("まだ赤いエリアが出ない");
            var a = w.areas().get(0);
            T.check(a.shape() == com.mmmo.mob.fx.Area.Shape.FAN && Math.abs(a.a() - GoblinWarlord.SLASH_R) < 1e-3, "戦頭の扇: " + a);
            var l = b.areas().get(0);
            T.check(l.shape() == com.mmmo.mob.fx.Area.Shape.LINE && l.a() > 8 && l.a() < com.mmmo.mob.kinds.CrystalBison.CHARGE_LEN, "野牛の直線: " + l);
            T.check(l.contains(far.position(), 0), "野牛の直線が相手へ向いていない");
            w.discard();
            b.discard();
            foe.discard();
            far.discard();
        });
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }
}
