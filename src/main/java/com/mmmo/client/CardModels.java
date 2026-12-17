package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.CardData;
import com.mmmo.loot.CardItem;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** カードの絵をスートと数字で切り替える(models/item/card.json の overrides: mmmo:suit = スートの番号 ÷ 10、mmmo:rank = 数字 ÷ 100)。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CardModels {

    private CardModels() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ModItems.CARD.get(), Mmmo.id("suit"), (stack, level, entity, seed) -> {
            CardData c = CardItem.cardOf(stack);
            return c == null ? 0F : c.suit().ordinal() / 10F;
        }));
        // ボスの絵(依頼者の指示 2026-11-21。mmmo:boss = (BossCards.ART の番号 + 1) ÷ 100、絵の無いボスは 0)
        event.enqueueWork(() -> ItemProperties.register(ModItems.CARD.get(), Mmmo.id("boss"), (stack, level, entity, seed) -> {
            CardData c = CardItem.cardOf(stack);
            return c == null || c.boss().isEmpty() ? 0F : (com.mmmo.loot.BossCards.ART.indexOf(c.boss()) + 1) / 100F;
        }));
        // 数字(依頼者の指示 2026-11-15: 絵に数字も。mmmo:rank = 数字 ÷ 100)
        event.enqueueWork(() -> ItemProperties.register(ModItems.CARD.get(), Mmmo.id("rank"), (stack, level, entity, seed) -> {
            CardData c = CardItem.cardOf(stack);
            return c == null ? 0F : c.rank() / 100F;
        }));
    }
}
