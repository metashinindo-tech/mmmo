package com.mmmo.client;

import com.mmmo.Mmmo;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Epic Fight の武器の説明(武器の型・技・能力値)をツールチップに出さない(依頼者の指示 2026-11-14)。
 * Epic Fight 自身の設定「ツールチップに Epic Fight の能力値を表示」を切る(毎回の起動で)。装備の説明は client/ui/GearCard。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class EpicFightTooltipOff {
    private static boolean done;

    private EpicFightTooltipOff() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTooltip(ItemTooltipEvent event) {
        yesman.epicfight.config.ClientConfig.showEpicFightAttributesInTooltip = false;
        if (done) return;
        done = true;
        if (Boolean.TRUE.equals(yesman.epicfight.config.ClientConfig.SHOW_EPICFIGHT_ATTRIBUTES_IN_TOOLTIP.get())) {
            yesman.epicfight.config.ClientConfig.SHOW_EPICFIGHT_ATTRIBUTES_IN_TOOLTIP.set(false);
        }
    }
}
