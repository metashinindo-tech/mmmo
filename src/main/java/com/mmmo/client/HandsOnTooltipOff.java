package com.mmmo.client;

import com.mmmo.Mmmo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Hands-On Fishing が釣った魚の説明に足す重さの行と★の行を出さない(依頼者の決定 2026-12-13「重さは消す」)。
 * 魚の★は本作の★の行(MaterialTooltip・GearTooltip。Hands-On の★から読み替えた物)で見せる。相手のクラスは読まず、文の形で見分ける:
 * 重さ = 翻訳の鍵 tooltip.handson_fishing.weight、★ = 空の文に「★」だけの文が続く行(大物の印もこの行に付く)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class HandsOnTooltipOff {

    static final String WEIGHT_KEY = "tooltip.handson_fishing.weight";

    private HandsOnTooltipOff() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTooltip(ItemTooltipEvent event) {
        event.getToolTip().removeIf(HandsOnTooltipOff::isHandsOnLine);
    }

    static boolean isHandsOnLine(Component c) {
        if (c.getContents() instanceof TranslatableContents t) return t.getKey().equals(WEIGHT_KEY);
        if (c.getContents() != PlainTextContents.EMPTY || c.getSiblings().isEmpty()) return false;
        String first = c.getSiblings().get(0).getString();
        return !first.isEmpty() && first.chars().allMatch(ch -> ch == '★');
    }
}
