package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.GlacierWorm;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 氷河喰らい(坑の町の奥の廃坑の主)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacierWormGameTests {

    /** 技 10(咆哮を含む)と時刻の表、廃坑の主、半分を切ると第二形態で速くなる。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void wormPhaseChange(GameTestHelper helper) {
        GlacierWorm w = helper.spawnWithNoFreeWill(ModEntityTypes.GLACIER_WORM.get(), 3.5F, 2F, 3.5F);
        w.setMobLevel(36);
        w.applyStats(true);
        T.check(w.moveGoal().moves().size() == 10, "技の数: " + w.moveGoal().moves().size());
        for (Move m : w.moveGoal().moves()) T.check(MoveTimings.of(GlacierWorm.ID, m.anim(), null) != null, m.id + " の時刻が表に無い");
        T.check("mmmo:glacier_worm".equals(DungeonDef.oldMine().stages().get(2).waves().get(0).get(0).mob().toString()), "廃坑の主が氷河喰らいでない");
        double base = w.getAttributeValue(Attributes.MOVEMENT_SPEED);
        w.setHealth(w.getMaxHealth() * 0.45F);
        helper.runAfterDelay(3, () -> {
            T.check(w.phase() == 2, "半分を切っても第二形態にならない");
            T.near(w.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + GlacierWorm.PHASE2), 1e-6, "第二形態の速さ");
            w.discard();
            helper.succeed();
        });
    }

    /** 潜行: 潜ると見えず打てずぶつからない。技が途中で止まっても地上へ戻る(入る経路と解く経路が対)。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void wormBurrowAndSurface(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "glacier_worm");
        GlacierWorm w = helper.spawn(ModEntityTypes.GLACIER_WORM.get(), 4.5F, 2F, 4.5F);
        p.moveTo(w.getX() + 12, w.getY(), w.getZ());
        helper.runAfterDelay(2, () -> {
            w.forceTarget(p);
            T.check(w.moveGoal().force("burrow"), "潜行が無い");
        });
        boolean[] seen = new boolean[1];
        helper.onEachTick(() -> {
            if (w.under()) {
                seen[0] = true;
                T.check(w.isInvisible() && w.isInvulnerable() && !w.isPickable(), "潜っているのに見える・打てる");
                T.check(!w.hurt(helper.getLevel().damageSources().playerAttack(p), 5F), "潜っているのに傷を受けた");
            }
        });
        helper.succeedWhen(() -> {
            T.check(seen[0], "まだ潜っていない");
            T.check(!w.under() && !w.isInvisible() && !w.isInvulnerable(), "地上へ戻らない");
        });
    }

    /** 弱点は頭(頭の部位): 1.2 倍、第二形態 1.3 倍、崩れの間 2.0 倍。本体の箱は 1 倍。 */
    @GameTest(template = "empty")
    public static void wormHeadWeakness(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "glacier_worm_w");
        GlacierWorm w = helper.spawnWithNoFreeWill(ModEntityTypes.GLACIER_WORM.get(), 4.5F, 2F, 4.5F);
        w.setMobLevel(60);
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        com.mmmo.mob.parts.MobPart head = w.bodyParts().get(0);
        T.check("head".equals(head.partId()), "最初の部位が頭でない");
        T.near(loss(w, src, 4F), 4F, 1e-3, "本体の箱");
        T.near(lossPart(w, head, src, 4F), 4F * GlacierWorm.FRONT_MULT, 1e-3, "頭");
        w.enterPhase2();
        T.near(lossPart(w, head, src, 4F), 4F * GlacierWorm.FRONT_MULT2, 1e-3, "第二形態の頭");
        w.breakStance(null);
        T.near(loss(w, src, 4F), 4F * (GlacierWorm.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "崩れ");
        w.discard();
        helper.succeed();
    }

    private static float lossPart(MmmoMob m, com.mmmo.mob.parts.MobPart part, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        part.hurt(s, amount);
        return before - m.getHealth();
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }
}
