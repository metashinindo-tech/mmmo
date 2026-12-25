package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * 装備のツールチップ(名前の下に、レベル・レア度・主の数値・追加効果の行)。レベルが足りない装備は赤で知らせる。
 * 数値は基準表の式から出す(クライアントは jar の中の既定の基準表を使う。サーバーがデータパックで変えている時は表示だけずれる)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class GearTooltip {

    /** 銘(作り手の名前)と、鍛冶の出来(並〜極。2026-12-11)。銘が無ければ null。 */
    public static String makerText(net.minecraft.world.item.ItemStack stack) {
        String maker = stack.get(com.mmmo.core.registry.ModDataComponents.MAKER.get());
        if (maker == null || maker.isEmpty()) return maker;
        Integer grade = stack.get(com.mmmo.core.registry.ModDataComponents.FORGE_GRADE.get());
        return grade == null ? maker : maker + " " + Component.translatable(com.mmmo.craft.forge.Forging.gradeKey(grade)).getString();
    }


    /** 出来の色(Wynntils に倣う): 30% 未満は赤、80% 未満は黄、96% 未満は緑、それ以上は水色。 */
    static int pctColor(int pct) {
        return pct < 30 ? 0xFF5555 : pct < 80 ? 0xFFFF55 : pct < 96 ? 0x55FF55 : 0x55FFFF;
    }

    private static final int LOCKED = 0xFF5555, MAIN = 0xE8E2D0, AFFIX = 0x8FD47A, DIM = 0x9A9AA8, HEAD = 0x7C8BA8;
    /** 属性の部品を 1 行に並べる数。 */
    private static final int PER_LINE = 3;
    /** デザリアの武器の固有のレア度の文の鍵と色。 */
    public static final String DESARIA_RARITY = "rarity.mmmo.desaria";
    public static final int DESARIA_COLOR = 0xFF6AD5;

    private GearTooltip() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        // 生産の素材の★(Wynncraft の素材の段)
        Integer tier = stack.get(com.mmmo.core.registry.ModDataComponents.TIER.get());
        if (tier != null) event.getToolTip().add(Math.min(1, event.getToolTip().size()), Component.translatable("mmmo.craft.tier", "★".repeat(tier) + "☆".repeat(3 - tier)).withStyle(net.minecraft.ChatFormatting.GOLD));
        // 作った盾(騎士だけ・最大体力だけ。2026-11-17)
        if (Gear.isShield(stack)) {
            var g = Gear.data(stack);
            event.getToolTip().add(1, Component.translatable("gear.mmmo.shield", g.level(), Math.round(Gear.shieldHp(Baseline.data(), stack)))
                    .withStyle(g.level() <= ClientPlayerRpg.get().level() ? net.minecraft.ChatFormatting.GRAY : net.minecraft.ChatFormatting.RED));
            String shieldMaker = makerText(stack);
            if (shieldMaker != null && !shieldMaker.isEmpty())   // 銘(作り手の名前。2026-11-23)
                event.getToolTip().add(2, Component.translatable("rarity.mmmo.crafted").append(" " + shieldMaker).withStyle(net.minecraft.ChatFormatting.DARK_AQUA));
            return;
        }
        if (!Gear.isGear(stack)) return;
        List<Component> lines = lines(Baseline.data(), stack, ClientPlayerRpg.get().level());
        // 作った装備: 材料で耐久を削った分だけ減りが速い
        Float rate = stack.get(com.mmmo.core.registry.ModDataComponents.WEAR_RATE.get());
        if (rate != null && rate > 1F) lines.add(Component.translatable("mmmo.craft.wear_rate", Math.round(rate * 100)).withStyle(net.minecraft.ChatFormatting.GRAY));
        // 要求ステータス(Wynncraft。足りないと効かない。2026-11-16)
        java.util.Map<String, Integer> req = stack.get(com.mmmo.core.registry.ModDataComponents.GEAR_REQ.get());
        if (req != null && !req.isEmpty()) {
            boolean ok = com.mmmo.loot.Gear.meets(stack, points());
            lines.add(Component.translatable("mmmo.gear.req", com.mmmo.client.ui.CraftScreen.reqLabel(com.mmmo.craft.Crafting.reqText(req)))
                    .withStyle(ok ? net.minecraft.ChatFormatting.GOLD : net.minecraft.ChatFormatting.RED));
            if (!ok) lines.add(Component.translatable("mmmo.gear.req_unmet").withStyle(net.minecraft.ChatFormatting.RED));
        }
        event.getToolTip().addAll(Math.min(1, event.getToolTip().size()), lines);
    }

    /** 表示する行(純関数)。 */
    public static List<Component> lines(BaselineData d, ItemStack stack, int playerLevel) {
        List<Component> out = new ArrayList<>();
        GearData g = Gear.data(stack);
        GearSlot slot = Gear.slotOf(stack);
        // デザリアの武器は、装備のレア度ではなく固有のレア度(依頼者の指示 2026-11-13)
        boolean desaria = stack.has(com.mmmo.core.registry.ModDataComponents.DESARIA_ARMS.get());
        int color = desaria ? DESARIA_COLOR : Gear.color(stack);
        Component rarity = Component.translatable(desaria ? DESARIA_RARITY : Gear.labelKey(stack));
        String maker = makerText(stack);
        if (maker != null && !maker.isEmpty()) rarity = rarity.copy().append(" " + maker);   // 銘(札が無い時の行。2026-11-23)
        Component label = rarity;
        out.add(Component.translatable("gear.mmmo.level", g.level(), label).withStyle(s -> s.withColor(color)));
        if (g.level() > playerLevel) out.add(Component.translatable("gear.mmmo.level_locked", g.level()).withStyle(s -> s.withColor(LOCKED)));
        // 未鑑定(Wynncraft の鑑定): 数値と補正値は見えず、着けても効かない
        if (Gear.unidentified(stack)) {
            out.add(Component.translatable("gear.mmmo.unidentified").withStyle(s -> s.withColor(LOCKED)));
            out.add(Component.translatable("gear.mmmo.identify_cost", Gear.identifyCost(d, stack)).withStyle(s -> s.withColor(DIM)));
            return out;
        }
        // 見出しで区切る(依頼者の指示 2026-11-16: 項目が増えたので見やすく): 性能(見出しなし)→ 属性 → 追加効果 → 固有の力 → カード → 耐久。
        // 縦に長くならないよう、性能と属性は 1 行にまとめる
        if (slot == GearSlot.WEAPON) {
            out.add(Component.translatable("gear.mmmo.attack_line", signed(Gear.attack(d, stack)), Component.translatable(com.mmmo.combat.weapon.AttackSpeed.base(stack).nameKey())).withStyle(s -> s.withColor(MAIN)));
            double spell = Gear.spell(d, stack);
            long magic = Gear.magic(d, stack);   // 杖は魔力の実数(2026-11-25)
            if (magic > 0) out.add(main("gear.mmmo.magic", "+" + magic));
            else if (spell != 0) out.add(main("gear.mmmo.spell", signed(spell * 100)));
        } else {
            double hp = Gear.hp(d, stack), mana = Gear.mana(d, stack);
            if (hp != 0 && mana != 0) out.add(Component.translatable("gear.mmmo.hp_mana_line", signed(hp), signed(mana)).withStyle(s -> s.withColor(MAIN)));
            else if (hp != 0) out.add(main("gear.mmmo.hp", signed(hp)));
            else if (mana != 0) out.add(main("gear.mmmo.mana", signed(mana)));
        }
        // 属性: 武器は傷の割合、防具は素の守り(どちらもジェムの分を含む)と、ジェムの枠
        section(out, "gear.mmmo.section.element", elementLines(stack, PER_LINE));
        List<Component> affixes = new ArrayList<>();
        for (GearData.Affix a : g.affixes()) {
            String text = affixText(d, g, a);
            int lineColor = a.negative() ? LOCKED : AFFIX;
            int pct = Gear.rollPercent(a), pctColor = pctColor(pct);
            affixes.add(Component.translatable(a.type().nameKey(), text).withStyle(s -> s.withColor(lineColor))
                    .append(Component.literal(" [" + pct + "%]").withStyle(s -> s.withColor(pctColor))));
        }
        section(out, "gear.mmmo.section.affix", affixes);
        // ミシックの固有の能力(スキルの調整の後に効く)
        com.mmmo.loot.Mythic.Power power = stack.get(com.mmmo.core.registry.ModDataComponents.MYTHIC_POWER.get());
        if (power != null) {
            List<Component> mythic = new ArrayList<>();
            mythic.add(Component.translatable("gear.mmmo.mythic_power", Component.translatable("class.mmmo." + power.job()),
                    Component.translatable("gear.mmmo.mythic_boost." + power.boost().getSerializedName()), Math.round(power.amount() * 100)).withStyle(s -> s.withColor(Gear.color(com.mmmo.core.balance.GearRarity.MYTHIC))));
            if (!com.mmmo.loot.Mythic.ENABLED) mythic.add(Component.translatable("gear.mmmo.mythic_pending").withStyle(s -> s.withColor(DIM)));
            section(out, "gear.mmmo.section.mythic", mythic);
        }
        // カードの欄は無くした(依頼者の指示 2026-11-20: カードを付ける仕組みを消す)
        // 耐久(と再鑑定の回数)は最後に薄く
        if (!com.mmmo.loot.Gear.hasDurability(stack)) {
            // 落とし物の装備は耐久なし
        } else if (g.durability() <= 0) out.add(Component.translatable("gear.mmmo.broken").withStyle(s -> s.withColor(LOCKED)));
        else out.add(Component.translatable("gear.mmmo.durability", g.durability(), GearData.MAX_DURABILITY).withStyle(s -> s.withColor(DIM)));
        String skin = com.mmmo.loot.GearLooks.skin(stack);     // 見た目の書で着せた見た目(2026-11-26)
        if (skin != null) out.add(Component.translatable("gear.mmmo.skin", Component.translatable("look.mmmo." + skin + ".armor")).withStyle(s -> s.withColor(DIM)));
        if (stack.has(com.mmmo.core.registry.ModDataComponents.REIDENTIFIED.get())) out.add(Component.translatable("gear.mmmo.reidentified", stack.get(com.mmmo.core.registry.ModDataComponents.REIDENTIFIED.get())).withStyle(s -> s.withColor(DIM)));
        return out;
    }

    /** 属性の行(傷の割合・耐性)。perLine = 1 行に並べる数。 */
    public static List<Component> elementLines(ItemStack stack, int perLine) {
        List<Component> elem = new ArrayList<>();
        if (Gear.slotOf(stack) == GearSlot.WEAPON) {
            List<Component> parts = new ArrayList<>();
            for (var e : com.mmmo.combat.element.Elements.shares(stack).entrySet())
                parts.add(Component.translatable("gear.mmmo.element_part", Component.translatable(e.getKey().nameKey()), Math.round(e.getValue() * 100)).withStyle(st -> st.withColor(e.getKey().color)));
            joined(elem, "gear.mmmo.element_share", parts, perLine);
        }
        List<Component> defs = new ArrayList<>();
        for (var e : com.mmmo.combat.element.Elements.armorRaw(stack).entrySet())
            defs.add(Component.translatable("gear.mmmo.element_def_part", Component.translatable(e.getKey().nameKey()), signed(e.getValue())).withStyle(st -> st.withColor(e.getKey().color)));
        joined(elem, "gear.mmmo.element_guard", defs, perLine);
        return elem;
    }

    /** 追加効果の値の文(単位は言語の文の側)。 */
    public static String affixText(BaselineData d, GearData g, GearData.Affix a) {
        double v = Gear.affixValue(d, g, a);
        return a.type() == com.mmmo.loot.AffixType.CRIT_DAMAGE ? String.format("%+.2f", v)
                : a.type().scale() == com.mmmo.loot.AffixType.Scale.PCT ? String.format("%+d%%", Math.round(v * 100))
                : a.type().scale() == com.mmmo.loot.AffixType.Scale.TIER ? String.format("%+.1f", v) : signed(v);
    }

    /** 本人のステータスの点(要求と比べる)。 */
    public static java.util.Map<String, Integer> points() {
        com.mmmo.playerclass.PlayerRpgPayload me = com.mmmo.client.ClientPlayerRpg.get();
        java.util.Map<String, Integer> points = new java.util.HashMap<>();
        for (com.mmmo.playerclass.Stat st : com.mmmo.playerclass.Stat.values())
            points.put(st.id(), me != null && st.ordinal() < me.stats().size() ? me.stats().get(st.ordinal()) : 0);
        return points;
    }

    /** 見出しと中身(中身が無ければ何も足さない)。 */
    private static void section(List<Component> out, String titleKey, List<Component> body) {
        if (body.isEmpty()) return;
        out.add(Component.translatable("gear.mmmo.section", Component.translatable(titleKey)).withStyle(s -> s.withColor(HEAD)));
        out.addAll(body);
    }

    /** 見出しの語(「属性」「守り」)の後に、部品を「・」でつないで perLine ずつ 1 行に。 */
    private static void joined(List<Component> out, String key, List<Component> parts, int perLine) {
        for (int k = 0; k < parts.size(); k += perLine) {
            net.minecraft.network.chat.MutableComponent line = Component.empty();
            for (int j = k; j < Math.min(parts.size(), k + perLine); j++) {
                if (j > k) line.append(Component.literal("・").withStyle(st -> st.withColor(DIM)));
                line.append(parts.get(j));
            }
            out.add(Component.translatable(key, line).withStyle(st -> st.withColor(MAIN)));
        }
    }

    private static Component main(String key, String value) {
        return Component.translatable(key, value).withStyle(s -> s.withColor(MAIN));
    }

    private static String signed(double v) {
        return String.format("%+.1f", v);
    }
}
