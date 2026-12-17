package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.shot.MagicBolt;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 三人称の狙いの補助(依頼者の指示 2026-11-15): 照準から 5 度の内の敵へ寄せ、外の敵・敵でない物には寄せない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AimAssistGameTests {

    @GameTest(template = "empty")
    public static void aimAssistBendsToEnemy(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "aim");
        // 人はテストの区画の中に置く(置かないと世界の出発点のそばの乱数の場所に居て、地形や読み込みで結果が変わっていた: 2026-11-21)
        Vec3 stand = helper.absoluteVec(new Vec3(6.5, 2, 1.5));
        p.moveTo(stand.x, stand.y, stand.z, 0F, 0F);
        Vec3 from = p.getEyePosition();
        Vec3 dir = new Vec3(0, 0, 1);
        // 敵が 3 度ずれた所 → 寄せる
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, BlockPos.ZERO);
        Vec3 at = from.add(new Vec3(Math.sin(Math.toRadians(3)) * 10, 0, Math.cos(Math.toRadians(3)) * 10)).subtract(0, z.getBbHeight() / 2, 0);
        z.moveTo(at.x, at.y, at.z, 0, 0);
        Vec3 bent = MagicBolt.assist(helper.getLevel(), p, from, dir);
        Vec3 want = z.getBoundingBox().getCenter().subtract(from).normalize();
        T.check(bent.dot(want) > 0.9999, "5 度の内の敵へ寄らない: " + bent);
        // 10 度ずれた所 → 寄せない
        Vec3 far = from.add(new Vec3(Math.sin(Math.toRadians(10)) * 10, 0, Math.cos(Math.toRadians(10)) * 10)).subtract(0, z.getBbHeight() / 2, 0);
        z.moveTo(far.x, far.y, far.z, 0, 0);
        T.check(MagicBolt.assist(helper.getLevel(), p, from, dir).equals(dir), "外の敵へ寄った");
        z.discard();
        // 敵でない物(豚)には寄せない
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, BlockPos.ZERO);
        pig.moveTo(at.x, at.y, at.z, 0, 0);
        T.check(MagicBolt.assist(helper.getLevel(), p, from, dir).equals(dir), "敵でない物へ寄った");
        pig.discard();
        helper.succeed();
    }
}
