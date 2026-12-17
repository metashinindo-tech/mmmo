package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** 作った薬の瓶の中身の色(層 0 = バニラの瓶の中身の絵を染める)。回復薬 = 赤、マナ薬 = 青、治療薬 = 緑。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CraftColors {

    public static final int HEAL = 0xFFE03C3C, MANA = 0xFF3C7CE8, CURE = 0xFF5CC85C, ELIXIR = 0xFFF0C040;

    private CraftColors() {}

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> tint == 0 ? HEAL : -1, ModItems.HEAL_TONIC.get());
        event.register((stack, tint) -> tint == 0 ? MANA : -1, ModItems.MANA_TONIC.get());
        event.register((stack, tint) -> tint == 0 ? CURE : -1, ModItems.CURE_TONIC.get());
        // 製作の地域の薬(回復・マナ・霊薬 = 金)
        for (var d : ModItems.CRAFTED.values()) {
            if (!(d.get() instanceof com.mmmo.craft.BrewItem b) || !b.kind().potion()) continue;
            int c = b.kind() == com.mmmo.craft.RecipeDef.Kind.HEAL ? HEAL : b.kind() == com.mmmo.craft.RecipeDef.Kind.MANA ? MANA : ELIXIR;
            event.register((stack, tint) -> tint == 0 ? c : -1, b);
        }
    }
}
