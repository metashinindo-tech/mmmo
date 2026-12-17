package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mmmo.craft.CraftStatePayload;
import com.mmmo.craft.Crafting;
import com.mmmo.craft.MaterialInfoPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * 生産の素材は、製作台の外でもアイテムの説明に生産での使い道を出す(依頼者の指示 2026-11-22)。中身は製作台の画面と同じ(CraftScreen.matTip)。
 * 名前の行・持っている数の行・★の行(GearTooltip が出す)は除く。素材の説明はサーバーから入った時に届く(MaterialInfoPayload)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class MaterialTooltip {

    private static List<MaterialInfoPayload.Entry> entries = List.of();
    /** Tide の魚の大きさの行(「34.5 cm」「1.2 m」)。 */
    private static final java.util.regex.Pattern SIZE = java.util.regex.Pattern.compile("[0-9][0-9.,]*\\s*(mm|cm|m|in|ft)");

    private MaterialTooltip() {}

    public static void set(MaterialInfoPayload payload) {
        entries = payload.entries();
    }

    /** その品の素材の説明(無ければ null)。名前のものを先に、タグのものを後に探す。 */
    public static CraftStatePayload.Mat of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        for (MaterialInfoPayload.Entry e : entries) if (e.item().equals(id)) return e.mat();
        for (MaterialInfoPayload.Entry e : entries) {
            if (!e.item().startsWith("#")) continue;
            ResourceLocation tag = ResourceLocation.tryParse(e.item().substring(1));
            if (tag != null && stack.is(TagKey.create(Registries.ITEM, tag))) return e.mat();
        }
        return null;
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        CraftStatePayload.Mat m = of(event.getItemStack());
        if (m == null) return;
        int tier = Crafting.tierOf(event.getItemStack());
        CraftStatePayload.Mat at = m.role() == com.mmmo.craft.MaterialDef.Role.MAIN.ordinal()
                ? new CraftStatePayload.Mat(m.id(), m.icon(), 0, m.role(), m.group(), m.min(), m.max(), m.affix(), m.buff(), m.mult(), m.cost(), tier, m.pos(), m.crafts(), m.req())
                : m;
        List<Component> lines = new ArrayList<>(com.mmmo.client.ui.CraftScreen.matTip(at));
        if (lines.size() < 2) return;
        lines = lines.subList(1, lines.size() - 1);
        // 魚は大きさ(Tide の「34.5 cm」)を出さず、素材と同じく★で見せる(依頼者の指示 2026-11-22)
        if (event.getItemStack().is(net.minecraft.tags.ItemTags.FISHES)) event.getToolTip().removeIf(c -> SIZE.matcher(c.getString().trim()).matches());
        // 主の素材の★: ★2・★3 は GearTooltip が名前の下に出す。★1(印なし)もここで同じ形で出す
        boolean marked = event.getItemStack().has(com.mmmo.core.registry.ModDataComponents.TIER.get());
        if (!marked && m.role() == com.mmmo.craft.MaterialDef.Role.MAIN.ordinal() && !event.getToolTip().isEmpty())
            event.getToolTip().add(1, Component.translatable("mmmo.craft.tier", "★☆☆").withStyle(net.minecraft.ChatFormatting.GOLD));
        for (Component c : lines) {
            if (c.getContents() instanceof TranslatableContents t && t.getKey().equals("mmmo.craft.tip.tier")) continue;
            event.getToolTip().add(c);
        }
    }
}
