package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 空腹の仕組みを止める(依頼者の決定 2026-11-11。指示書「空腹: バニラのまま」から変更)。満腹度は常に最大、隠し満腹度と消耗は 0。
 * 体力の自然回復は、バニラの「満腹度が十分ある時」の遅い回復(80 tick ごとに 1)だけが残る(隠し満腹度による速い回復は無い。私の判断)。
 * 食事の栄養の補正(指示書「食事」)は P4 で、満腹度とは別に作る。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class NoHunger {

    /** 満腹度の最大(バニラ)。 */
    public static final int FULL = 20;

    private NoHunger() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        if (!event.getEntity().level().isClientSide) apply(event.getEntity());
    }

    /** 満腹度を最大、隠し満腹度と消耗を 0 にする。 */
    public static void apply(Player player) {
        FoodData food = player.getFoodData();
        if (food.getFoodLevel() != FULL) food.setFoodLevel(FULL);
        if (food.getSaturationLevel() != 0F) food.setSaturation(0F);
        if (food.getExhaustionLevel() != 0F) food.setExhaustion(0F);
    }
}
