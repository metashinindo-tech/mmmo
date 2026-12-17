package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.MaskOwl;
import com.mmmo.mob.status.Drowse;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 仮面の大梟の仮面の驚き(2026-11-26。依頼者の選択): 耳 = 背後へ、目 = 飛ぶ目、眠り = 浴び続けると眠り、仲間が起こす。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MaskSurpriseGameTests {

    private MaskSurpriseGameTests() {}

    /** 耳: 相手の背後へ消えて現れ、相手の方を向く。技の表に背後へがあり、耳の仮面で音を聞いた相手にだけ出す(条件は技の when)。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "owl_blink")
    public static void earBlinkBehind(GameTestHelper helper) {
        MaskOwl o = helper.spawnWithNoFreeWill(ModEntityTypes.MASK_OWL.get(), 4.5F, 2F, 2.5F);
        Pig p = helper.spawnWithNoFreeWill(EntityType.PIG, 4.5F, 2F, 13.5F);
        p.setYRot(0F);      // 南(+z)を向く = 背後は北(-z)
        p.yBodyRot = 0F;
        helper.runAfterDelay(2, () -> {
            T.check(o.moveGoal().moves().stream().anyMatch(m -> m.id.equals("ear_blink")), "背後へが無い");
            o.blinkTo(p, 10);
            T.check(o.distanceTo(p) < 4.0, "背後へ跳んでいない: " + o.distanceTo(p));
            T.check(o.getZ() < p.getZ() - 0.5, "背後でない: " + o.getZ() + " / " + p.getZ());
            T.check(Math.abs(net.minecraft.util.Mth.wrapDegrees(o.getYRot())) < 5F, "相手の方を向いていない: " + o.getYRot());
            o.discard();
            p.discard();
            helper.succeed();
        });
    }

    /** 目: 付けると目が 3 つ飛んで浮かび、狙った相手へ予兆の後に光線。替えると目は消える。 */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "owl_eyes")
    public static void eyeDronesShoot(GameTestHelper helper) {
        MaskOwl o = helper.spawnWithNoFreeWill(ModEntityTypes.MASK_OWL.get(), 8.5F, 2F, 8.5F);
        helper.runAfterDelay(2, () -> {
            o.wearForTest(MaskOwl.Mask.EYE);
            T.check(o.eyes().size() == MaskOwl.EYES, "目の数: " + o.eyes().size());
            for (Vec3 e : o.eyes()) {
                T.near(Math.hypot(e.x - o.getX(), e.z - o.getZ()), MaskOwl.EYE_DIST, 1e-6, "目の離れ方");
                T.near(e.y - o.getY(), MaskOwl.EYE_UP, 1e-6, "目の高さ");
            }
            Vec3 e0 = o.eyes().get(0);
            Pig p = EntityType.PIG.create(helper.getLevel());
            p.setNoAi(true);
            p.moveTo(e0.x + 3, o.getY(), e0.z, 0F, 0F);
            helper.getLevel().addFreshEntity(p);
            o.aimEye(0, p);
            helper.runAfterDelay(MaskOwl.EYE_WARN + 3, () -> {
                T.check(p.getHealth() < p.getMaxHealth(), "光線が当たらない");
                o.wearForTest(MaskOwl.Mask.FANG);
                T.check(o.eyes().isEmpty(), "仮面を替えても目が残る");
                p.discard();
                o.discard();
                helper.succeed();
            });
        });
    }

    /** 眠り: 眠気が MAX 溜まると眠る(動けない)。仲間が前で攻撃を振ると起きる。時間でも起きる。鱗粉は雲を残す。 */
    @GameTest(template = "empty", timeoutTicks = Drowse.SLEEP_TICKS + 60, batch = "owl_sleep")
    public static void sleepAndWake(GameTestHelper helper) {
        ServerPlayer a = T.fakePlayer(helper, "sleep_a"), b = T.fakePlayer(helper, "sleep_b");
        Vec3 at = helper.absoluteVec(new Vec3(4.5, 2, 4.5));
        a.moveTo(at.x, at.y, at.z, 0F, 0F);
        b.moveTo(at.x, at.y, at.z - 2, 0F, 0F);     // a の北で南を向く = a が前に居る
        for (int i = 1; i < Drowse.MAX; i++) T.check(!Drowse.add(a) && Drowse.stacks(a) == i, "眠気の数: " + Drowse.stacks(a));
        T.check(Drowse.add(a) && Drowse.asleep(a) && a.hasEffect(ModEffects.STUN), "溜まっても眠らない");
        b.setYRot(180F);
        T.check(Drowse.onSwing(b) == 0 && Drowse.asleep(a), "後ろを向いて振っても起きる");
        b.setYRot(0F);
        T.check(Drowse.onSwing(b) == 1 && !Drowse.asleep(a) && !a.hasEffect(ModEffects.STUN), "前で振っても起きない");
        // 時間で起きる
        for (int i = 0; i < Drowse.MAX; i++) Drowse.add(a);
        T.check(Drowse.asleep(a), "2 回目に眠らない");
        helper.runAfterDelay(Drowse.SLEEP_TICKS + 4, () -> {
            T.check(!Drowse.asleep(a), "時間が過ぎても起きない");
            helper.succeed();
        });
    }

    /** 眠り: 鱗粉は眠気を 1 つ足し、雲を残す。雲の中に居続けると眠る。 */
    @GameTest(template = "empty", timeoutTicks = MaskOwl.CLOUD_TICKS + 80, batch = "owl_cloud")
    public static void powderCloudPutsToSleep(GameTestHelper helper) {
        MaskOwl o = helper.spawn(ModEntityTypes.MASK_OWL.get(), 4.5F, 2F, 4.5F);
        Pig p = helper.spawnWithNoFreeWill(EntityType.PIG, 4.5F, 2F, 7.5F);
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(5000);
        p.setHealth(5000);
        helper.runAfterDelay(2, () -> {
            o.wearForTest(MaskOwl.Mask.SLEEP);
            o.forceTarget(p);
            T.check(o.moveGoal().force("powder"), "鱗粉が無い");
        });
        boolean[] seen = {false};
        helper.succeedWhen(() -> {
            if (!seen[0]) {
                if (!o.cloudUp()) throw new net.minecraft.gametest.framework.GameTestAssertException("まだ雲が無い");
                seen[0] = true;
            }
            if (!Drowse.asleep(p)) throw new net.minecraft.gametest.framework.GameTestAssertException("まだ眠らない: " + Drowse.stacks(p));
            o.discard();
            p.discard();
        });
    }
}
