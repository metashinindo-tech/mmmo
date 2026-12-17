package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.LevelGap;
import com.mmmo.core.balance.Baseline;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 格上の敵との戦いの弱体(2026-11-22): 猶予の内はそのまま、超えると与える傷が減り受ける傷が増える。下限・上限で止まる。格下では変わらない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class LevelGapGameTests {

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void levelGapCombat(GameTestHelper helper) {
        int g = Baseline.data().underlevelGrace();
        T.near(LevelGap.outgoing(20, 20 + g), 1, 1e-9, "猶予の内で減った");
        T.near(LevelGap.incoming(20, 20 + g), 1, 1e-9, "猶予の内で増えた");
        T.near(LevelGap.outgoing(20, 20 + g + 2), 1 - 2 * LevelGap.OUT_STEP, 1e-9, "格上で与える傷");
        T.near(LevelGap.incoming(20, 20 + g + 2), 1 + 2 * LevelGap.IN_STEP, 1e-9, "格上で受ける傷");
        T.near(LevelGap.outgoing(1, 60), LevelGap.OUT_FLOOR, 1e-9, "与える傷の下限");
        T.near(LevelGap.incoming(1, 60), LevelGap.IN_CAP, 1e-9, "受ける傷の上限");
        T.near(LevelGap.outgoing(60, 1), 1, 1e-9, "格下で減った");
        T.near(LevelGap.incoming(60, 1), 1, 1e-9, "格下で増えた");
        // 実際の傷: Lv1 の人が格上のゴブリンを叩くと減る(偽のプレイヤーは TEST_PLAYERS に入れた時だけ)
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "level_gap");
        com.mmmo.playerclass.Progression.setLevel(p, 1);
        com.mmmo.mob.kinds.Goblin gob = helper.spawnWithNoFreeWill(com.mmmo.core.registry.ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 3.5F);
        gob.setMobLevel(1 + g + 4);
        gob.setHealth(gob.getMaxHealth());
        float h0 = gob.getHealth();
        gob.hurt(helper.getLevel().damageSources().playerAttack(p), 2F);
        float plain = h0 - gob.getHealth();
        gob.invulnerableTime = 0;
        gob.setHealth(gob.getMaxHealth());
        LevelGap.TEST_PLAYERS.add(p.getUUID());
        try {
            gob.hurt(helper.getLevel().damageSources().playerAttack(p), 2F);
        } finally {
            LevelGap.TEST_PLAYERS.remove(p.getUUID());
        }
        float gap = gob.getMaxHealth() - gob.getHealth();
        T.check(plain > 0 && Math.abs(gap - plain * LevelGap.outgoing(1, 1 + g + 4)) < 0.05, "格上への傷: " + plain + " → " + gap);
        helper.succeed();
    }
}
