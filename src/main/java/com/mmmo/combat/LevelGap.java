package com.mmmo.combat;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.Progression;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 格上の敵との戦いの弱体(依頼者の指示 2026-11-22「レベル差デバフを上にも」: 報酬の減り(Baseline.rewardFactor)と両方)。
 * 敵のレベルが自分より猶予(報酬と同じ underlevel_grace)を超えて高いと、1 レベルごとに与える傷 −OUT_STEP(下限 OUT_FLOOR)・受ける傷 +IN_STEP(上限 IN_CAP)。
 * 数値は私の判断。プレイヤーが直に当てた傷と、敵が直に当てた傷だけ(召喚物・傀儡の傷はそのまま)。
 * 偽のプレイヤー(他 MOD の機械・GameTest)にはレベルが無いので掛けない(テストで確かめる時だけ TEST_PLAYERS に入れる)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class LevelGap {

    public static final double OUT_STEP = 0.05, OUT_FLOOR = 0.5, IN_STEP = 0.05, IN_CAP = 1.5;

    /** GameTest で偽のプレイヤーにも掛ける時の UUID。 */
    public static final Set<UUID> TEST_PLAYERS = new java.util.HashSet<>();

    private LevelGap() {}

    private static boolean applies(ServerPlayer p) {
        return !(p instanceof FakePlayer) || TEST_PLAYERS.contains(p.getUUID());
    }

    /** 格上の何レベル分か(猶予の内なら 0)。 */
    public static int over(int playerLevel, int mobLevel) {
        return Math.max(0, mobLevel - playerLevel - Baseline.data().underlevelGrace());
    }

    /** 与える傷の倍率。 */
    public static double outgoing(int playerLevel, int mobLevel) {
        return Math.max(OUT_FLOOR, 1 - OUT_STEP * over(playerLevel, mobLevel));
    }

    /** 受ける傷の倍率。 */
    public static double incoming(int playerLevel, int mobLevel) {
        return Math.min(IN_CAP, 1 + IN_STEP * over(playerLevel, mobLevel));
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() instanceof MmmoMob mob && applies(p))
            event.setAmount((float) (event.getAmount() * outgoing(Progression.get(p).level(), mob.mobLevel())));
        else if (event.getSource().getEntity() instanceof MmmoMob mob && event.getEntity() instanceof ServerPlayer p && applies(p))
            event.setAmount((float) (event.getAmount() * incoming(Progression.get(p).level(), mob.mobLevel())));
    }
}
