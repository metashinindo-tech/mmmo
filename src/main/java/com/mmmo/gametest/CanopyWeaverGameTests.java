package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.CanopyWeaver;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 樹冠の織り主(エルダの千年樹の洞の主。2026-11-29)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CanopyWeaverGameTests {

    /**
     * 技 9 種 + 咆哮、全部の時刻が表にある。千年樹の頂の主。網投げが相手の所に当たって絡め、網が残る。手繰り寄せは当たった相手を引き寄せる。
     * 上の糸から落ちると相手の所へ跳んで降り、後に隙がある。千年樹の外では縁に縛らない。
     */
    // 的は引き寄せと押し返しで隣の区画へ出る事があり、そこの試験が終わると消される。1 件だけの組にする
    @GameTest(template = "empty", timeoutTicks = 700, batch = "canopy_weaver")
    public static void canopyWeaverWebReelDrop(GameTestHelper helper) {
        CanopyWeaver m = helper.spawn(ModEntityTypes.CANOPY_WEAVER.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 12.0F);
        T.check(m.moveGoal().moves().size() == 10, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(CanopyWeaver.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        var st = DungeonDef.elderHollow().stages().get(DungeonDef.elderHollow().stages().size() - 1);
        T.check(st.room().equals("boss") && st.waves().get(0).get(0).mob().equals(Mmmo.id(CanopyWeaver.ID)), "千年樹の頂の主でない");
        T.check(!m.confine(), "千年樹の外で縁に縛った");
        float max = golem.getMaxHealth();
        var wb = MoveTimings.of(CanopyWeaver.ID, "web", null);
        var rl = MoveTimings.of(CanopyWeaver.ID, "reel", null);
        var dr = MoveTimings.of(CanopyWeaver.ID, "drop", null);
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            T.check(m.moveGoal().force("web"), "網投げが無い");
        });
        int t1 = 2 + wb.windup() + wb.active() + 2;
        helper.runAfterDelay(t1, () -> {
            T.check(golem.getHealth() < max, "網投げが当たらない");
            T.check(golem.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "絡まない");
            T.check(m.webs() == 1, "網が残らない: " + m.webs());
            golem.setHealth(max);
        });
        int t2 = t1 + wb.recover() + 4;
        boolean[] ran = {false, false};   // 手繰り寄せが出た・落ちる技が出た
        double[] best = {-9};
        boolean[] seen = new boolean[3];   // 引き寄せた・跳んだ・落ちた後の隙
        helper.onEachTick(() -> {
            if (helper.getTick() > t1 && golem.isAlive()) golem.setHealth(golem.getMaxHealth());   // 的が倒れると次の技を出さない(守りにすると狙われなくなるので、毎 tick 治す)
            if (helper.getTick() < t2) return;
            var now = m.moveGoal().current();
            // 技を順に出させる(前の技が長引いた時や、狙いが外れた時のために、出るまで 10 tick ごとに頼み直す)
            if (helper.getTick() % 10 == 0) {
                m.forceTarget(golem);
                if (!ran[0]) m.moveGoal().force("reel");
                else if (!ran[1] && (now == null || !now.id.equals("reel"))) m.moveGoal().force("drop");
            }
            // 動かない的(思考なし)は動かないので、引き寄せる速さが掛かったかを見る
            Vec3 toBoss = new Vec3(m.getX() - golem.getX(), 0, m.getZ() - golem.getZ()).normalize();
            if (now != null && now.id.equals("reel")) {
                ran[0] = true;
                best[0] = Math.max(best[0], golem.getDeltaMovement().dot(toBoss));
                if (golem.getDeltaMovement().dot(toBoss) > 0.5) seen[0] = true;
            }
            // 手繰り寄せより前に自分で選んだ「落ちる技」は、頼んだ手繰り寄せに止められるので数えない
            if (ran[0] && now != null && now.id.equals("drop")) ran[1] = true;
            if (ran[1] && now != null && now.id.equals("drop") && !m.onGround()) seen[1] = true;
            if (seen[1] && m.exposed()) seen[2] = true;
        });
        int t3 = t2 + rl.windup() + rl.active() + rl.recover() + 60;
        helper.runAfterDelay(t3 + dr.windup() + dr.active() + dr.recover() + 120, () -> {
            T.check(seen[0], "手繰り寄せで引き寄せない(技が出た " + ran[0] + "、引く速さ " + best[0] + ")");
            T.check(seen[1], "落ちる技で跳ばない(技が出た " + ran[1] + "、今の技 " + (m.moveGoal().current() == null ? "無し" : m.moveGoal().current().id) + "、的 " + golem.isAlive() + "、動ける " + m.canAct() + ")");
            T.check(seen[2], "落ちた後に隙ができない");
            m.discard();
            helper.succeed();
        });
    }
}
