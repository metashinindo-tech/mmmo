package com.mmmo.client.ui;

import com.mmmo.Mmmo;
import com.mmmo.client.ClientPlayerRpg;
import com.mmmo.client.GearTooltip;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 装備の説明「鑑定書」(依頼者の選び 2026-12-24)。墨の紙の左に実際の立体の模型、右に能力。判子の中に追加効果の出来の平均(%)、
 * 着けている物との差(▲▼)、追加効果ごとの出来の目盛り(5 つ)、製作者は右下に小さく。
 * 説明の部品を集める所で止めて、画面を描き終えた後に一番手前へ描く。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class GearCard {

    private static final ResourceLocation SEAL = Mmmo.id("seal");
    /** 紙の幅・模型の枠の幅・縁・行の高さ・判子の大きさ(GUI の単位)。 */
    private static final int W = 184, MODEL_W = 44, EDGE = 8, ROW = 10, MAIN_ROW = 13, SEAL_SIZE = 32, MIN_H = 86, GAP = 5;
    private static final float NAME = 10F, BIG = 11.5F, TEXT = 7F;
    private static final int GOLD = 0xFFFFD98A, DIM = 0xFFB9A98C, BAD = 0xFFFF8A70, GOOD = 0xFF8FCE74, PIP = 0x26FFFFFF;

    private static ItemStack pending = ItemStack.EMPTY;

    private GearCard() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGather(RenderTooltipEvent.GatherComponents event) {
        if (!ClientConfig.CUSTOM_HUD.get() || Minecraft.getInstance().screen == null || !Gear.isGear(event.getItemStack())) return;
        pending = event.getItemStack();
        event.setCanceled(true);
    }

    /** 装備でない物と、ほかの説明の枠: 墨の地に生成りの縁、専用の字(2026-12-24 に Simply Tooltips を外した)。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFrame(RenderTooltipEvent.Pre event) {
        if (ClientConfig.CUSTOM_HUD.get() && event.getFont() == Minecraft.getInstance().font) event.setFont(BookFont.flat(BookFont.TEXT));
    }

    @SubscribeEvent
    public static void onColor(RenderTooltipEvent.Color event) {
        if (!ClientConfig.CUSTOM_HUD.get()) return;
        event.setBackgroundStart(0xF82A2030);
        event.setBackgroundEnd(0xF82A2030);
        event.setBorderStart(0xFFE4D0A2);
        event.setBorderEnd(0xFFB59A6A);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreen(ScreenEvent.Render.Post event) {
        ItemStack stack = pending;
        pending = ItemStack.EMPTY;
        if (stack.isEmpty() || com.mmmo.client.fx.IdentifyReveal.active()) return;
        Minecraft mc = Minecraft.getInstance();
        int mx = (int) (mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth());
        int my = (int) (mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight());
        draw(event.getGuiGraphics(), stack, mx, my, event.getScreen().width, event.getScreen().height);
    }

    /** 1 行(高さと描き方。描く時に、左端・右端・上端を渡す)。 */
    private record Row(int h, Draw draw) {}

    private interface Draw {
        void at(GuiGraphics g, int x, int right, int y);
    }

    /** レア度の濃い色(縁・判子・模型の枠の地)。 */
    public static int deep(ItemStack stack) {
        if (Gear.unidentified(stack)) return 0x6F685C;
        if (Gear.crafted(stack)) return 0x2F8F8F;
        return deep(Gear.data(stack).rarity());
    }

    private static int deep(GearRarity r) {
        return switch (r) {
            case NORMAL -> 0x8A8272;
            case UNCOMMON -> 0x3F8A4A;
            case RARE -> 0x3A6FB0;
            case EPIC -> 0x7A4FB0;
            case LEGEND -> 0xC9701C;
            case MYTHIC -> 0xC02A52;
        };
    }

    /** 追加効果の出来の平均(0〜100。追加効果が無ければ -1)。 */
    public static int average(GearData g) {
        return g.affixes().isEmpty() ? -1 : (int) Math.round(g.affixes().stream().mapToInt(Gear::rollPercent).average().orElse(0));
    }

    /** 墨の紙の上で読める明るさにしたレア度の色。 */
    public static int pale(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        return 0xFF000000 | r + (255 - r) * 2 / 5 << 16 | g + (255 - g) * 2 / 5 << 8 | b + (255 - b) * 2 / 5;
    }

    /** 出来の色(目盛り)。区切りは GearTooltip と同じ 30・80・96。 */
    private static int pip(int pct) {
        return pct < 30 ? 0xFFFF7A5C : pct < 80 ? 0xFFFFC84A : pct < 96 ? 0xFF8FD46A : 0xFF6AD0F0;
    }

    private static void draw(GuiGraphics g, ItemStack stack, int mx, int my, int sw, int sh) {
        Minecraft mc = Minecraft.getInstance();
        double gs = mc.getWindow().getGuiScale();
        List<Row> rows = rows(stack, BookFont.of(TEXT, gs));
        int body = rows.stream().mapToInt(Row::h).sum(), h = Math.max(Gear.unidentified(stack) ? 60 : MIN_H, body + EDGE * 2 + 2);
        float k = Math.min(1F, (sh - 8F) / h);   // 画面より長い時は縮める
        if (k < 1F) rows = rows(stack, BookFont.of(TEXT, gs * k));
        float w = W * k, hh = h * k, x = mx + 10, y = my - 14;
        if (x + w > sw - 4) x = mx - 8 - w;
        x = Math.max(4, Math.min(x, sw - 4 - w));
        y = Math.max(4, Math.min(y, sh - 4 - hh));
        g.pose().pushPose();
        g.pose().translate(Math.round(x * gs) / gs, Math.round(y * gs) / gs, 420);
        g.pose().scale(k, k, 1F);
        card(g, stack, rows, h, gs * k);
        g.pose().popPose();
    }

    private static void card(GuiGraphics g, ItemStack stack, List<Row> rows, int h, double pixels) {
        int deep = 0xFF000000 | deep(stack);
        GearData data = Gear.data(stack);
        boolean unknown = Gear.unidentified(stack), weapon = Gear.slotOf(stack) == GearSlot.WEAPON;
        g.blitSprite(UiSprites.READ_GROUND, 0, 0, W, h);
        g.fill(EDGE, EDGE, EDGE + MODEL_W, h - EDGE, deep & 0xFFFFFF | 0x34000000);
        frame(g, 4, 4, W - 4, h - 4, deep, (float) (Math.max(1, Math.round(pixels / 2)) / pixels));
        if (unknown) {
            Font big = BookFont.of(26F, pixels);
            g.drawString(big, "？", EDGE + (MODEL_W - big.width("？")) / 2, h / 2 - 12, 0xFFD8CDB8, false);
        } else if (weapon) GearModel.standing(g, stack, EDGE + MODEL_W / 2F, h / 2F, h - EDGE * 2 - 6, MODEL_W + 8);
        else GearModel.flat(g, stack, EDGE + MODEL_W / 2F, h / 2F, MODEL_W - 6);
        g.pose().pushPose();
        g.pose().translate(0, 0, 150);
        int x = EDGE + MODEL_W + 7, right = W - 10, y = EDGE + 2;
        for (Row r : rows) {
            r.draw().at(g, x, right, y);
            y += r.h();
        }
        int avg = unknown ? -1 : average(data);
        if (avg >= 0) {
            int sx = W - EDGE - SEAL_SIZE + 3, sy = EDGE - 3;
            g.setColor((deep >> 16 & 255) / 255F, (deep >> 8 & 255) / 255F, (deep & 255) / 255F, 1F);
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.blitSprite(SEAL, sx, sy, SEAL_SIZE, SEAL_SIZE);
            g.setColor(1F, 1F, 1F, 1F);
            Font num = BookFont.of(12F, pixels), small = BookFont.of(6.5F, pixels);
            String n = String.valueOf(avg);
            float nx = sx + (SEAL_SIZE - num.width(n) - small.width("%") - 1) / 2F;
            BookFont.light(g, num, n, nx, sy + SEAL_SIZE / 2F - 6F, UiTheme.ON_DARK);
            BookFont.light(g, small, "%", nx + num.width(n) + 1, sy + SEAL_SIZE / 2F - 1.5F, UiTheme.ON_DARK);
        }
        g.pose().popPose();
    }

    /** 細い縁(t = 太さ)。 */
    private static void frame(GuiGraphics g, float x0, float y0, float x1, float y1, int color, float t) {
        UiDraw.block(g, x0, y0, x1, y0 + t, color);
        UiDraw.block(g, x0, y1 - t, x1, y1, color);
        UiDraw.block(g, x0, y0, x0 + t, y1, color);
        UiDraw.block(g, x1 - t, y0, x1, y1, color);
    }

    /** 中身の行(上から)。font = 本文の字(大きさはその場の画素に合わせてある)。 */
    private static List<Row> rows(ItemStack stack, Font font) {
        Minecraft mc = Minecraft.getInstance();
        BaselineData d = Baseline.data();
        GearData data = Gear.data(stack);
        GearSlot slot = Gear.slotOf(stack);
        double px = ((BookFont) font).pixels();
        Font name = BookFont.of(NAME, px), big = BookFont.of(BIG, px);
        List<Row> out = new ArrayList<>();
        boolean unknown = Gear.unidentified(stack);
        int light = pale(Gear.color(stack)), textW = W - 10 - (EDGE + MODEL_W + 7);
        int headW = textW - (unknown || data.affixes().isEmpty() ? 0 : SEAL_SIZE - 5);

        // 名前(長ければ縮めた字で、それでも入らなければ 2 行)
        String title = stack.getHoverName().getString();
        Font nf = name.width(title) <= headW ? name : BookFont.of(8.4F, px);
        for (FormattedCharSequence l : UiText.clamp(nf, Component.literal(title), headW, 2)) out.add(new Row(11, (g, x, r, y) -> g.drawString(nf, l, x, y, UiTheme.ON_DARK, false)));
        net.minecraft.network.chat.MutableComponent sub = Component.translatable(Gear.labelKey(stack)).append("・").append(Component.translatable("gear.mmmo.level_only", data.level()));
        if (!unknown && slot == GearSlot.WEAPON) sub.append("・").append(Component.translatable(com.mmmo.combat.weapon.AttackSpeed.base(stack).nameKey()));
        out.add(new Row(unknown ? 12 : 15, (g, x, r, y) -> {
            Font f = font.width(sub) <= headW ? font : BookFont.of(6F, px);   // 長い時は少し小さい字で
            g.drawString(f, UiText.fit(f, sub.getString(), headW), x, y + 1, light, false);
        }));
        int me = ClientPlayerRpg.get().level();
        if (data.level() > me) out.add(text(font, Component.translatable("gear.mmmo.level_locked", data.level()), BAD));
        if (unknown) {
            for (FormattedCharSequence l : UiText.split(font, Component.translatable("gear.mmmo.unidentified"), textW)) out.add(line(font, l, DIM));
            for (FormattedCharSequence l : UiText.split(font, Component.translatable("gear.mmmo.identify_cost", Gear.identifyCost(d, stack)), textW)) out.add(line(font, l, GOLD));
            return out;
        }

        // 性能と、着けている物との差
        ItemStack worn = worn(mc.player, slot, stack);
        boolean cmp = !worn.isEmpty();
        if (slot == GearSlot.WEAPON) {
            main(out, font, big, "gear.mmmo.attack", String.format("%+.1f", Gear.attack(d, stack)), cmp ? Gear.attack(d, stack) - Gear.attack(d, worn) : Double.NaN);
            long magic = Gear.magic(d, stack);
            double spell = Gear.spell(d, stack);
            if (magic > 0) main(out, font, big, "gear.mmmo.magic", "+" + magic, cmp && Gear.magic(d, worn) > 0 ? magic - Gear.magic(d, worn) : Double.NaN);
            else if (spell != 0) main(out, font, big, "gear.mmmo.magic", String.format("%+.1f%%", spell * 100), Double.NaN);
        } else {
            double hp = Gear.hp(d, stack), mana = Gear.mana(d, stack);
            if (hp != 0) main(out, font, big, "gear.mmmo.hp", String.format("%+.1f", hp), cmp ? hp - Gear.hp(d, worn) : Double.NaN);
            if (mana != 0) main(out, font, big, "gear.mmmo.mana", String.format("%+.1f", mana), cmp ? mana - Gear.mana(d, worn) : Double.NaN);
        }
        for (Component c : GearTooltip.elementLines(stack, 2)) for (FormattedCharSequence l : UiText.split(font, c, textW)) out.add(line(font, l, DIM));
        out.add(new Row(2, (g, x, r, y) -> {}));

        // 追加効果: 名前・値・出来の目盛り
        for (GearData.Affix a : data.affixes()) {
            String[] parts = Language.getInstance().getOrDefault(a.type().nameKey()).split("%s", 2);
            String label = parts[0].trim(), value = GearTooltip.affixText(d, data, a) + (parts.length > 1 ? parts[1].replace("(固定)", "") : "");
            int pct = Gear.rollPercent(a), lit = Math.max(1, Math.round(pct / 20F)), color = a.negative() ? BAD : UiTheme.ON_DARK;
            out.add(new Row(ROW, (g, x, r, y) -> {
                int pips = r - 23, vx = pips - 3 - font.width(value);
                g.drawString(font, UiText.fit(font, label, vx - x - 2), x, y, color, false);
                g.drawString(font, value, vx, y, color, false);
                for (int i = 0; i < 5; i++) UiDraw.block(g, pips + i * 4.7F, y + 2F, pips + i * 4.7F + 3.5F, y + 5.5F, i < lit ? pip(pct) : PIP);
            }));
        }

        // 固有の力・要求・耐久など
        com.mmmo.loot.Mythic.Power power = stack.get(ModDataComponents.MYTHIC_POWER.get());
        if (power != null) {
            Component c = Component.translatable("gear.mmmo.mythic_power", Component.translatable("class.mmmo." + power.job()),
                    Component.translatable("gear.mmmo.mythic_boost." + power.boost().getSerializedName()), Math.round(power.amount() * 100));
            for (FormattedCharSequence l : UiText.split(font, c, textW)) out.add(line(font, l, 0xFFFF9AB4));
            if (!com.mmmo.loot.Mythic.ENABLED) for (FormattedCharSequence l : UiText.split(font, Component.translatable("gear.mmmo.mythic_pending"), textW)) out.add(line(font, l, DIM));
        }
        java.util.Map<String, Integer> req = stack.get(ModDataComponents.GEAR_REQ.get());
        if (req != null && !req.isEmpty()) {
            boolean ok = Gear.meets(stack, GearTooltip.points());
            for (FormattedCharSequence l : UiText.split(font, Component.translatable("mmmo.gear.req", CraftScreen.reqLabel(com.mmmo.craft.Crafting.reqText(req))), textW)) out.add(line(font, l, ok ? GOLD : BAD));
            if (!ok) out.add(text(font, Component.translatable("mmmo.gear.req_unmet"), BAD));
        }
        List<Component> notes = new ArrayList<>();
        if (Gear.hasDurability(stack) && data.durability() <= 0) out.add(text(font, Component.translatable("gear.mmmo.broken"), BAD));
        else if (Gear.hasDurability(stack)) notes.add(Component.translatable("gear.mmmo.durability", data.durability(), GearData.MAX_DURABILITY));
        Float rate = stack.get(ModDataComponents.WEAR_RATE.get());
        if (rate != null && rate > 1F) notes.add(Component.translatable("mmmo.craft.wear_rate", Math.round(rate * 100)));
        String skin = com.mmmo.loot.GearLooks.skin(stack);
        if (skin != null) notes.add(Component.translatable("gear.mmmo.skin", Component.translatable("look.mmmo." + skin + ".armor")));
        if (stack.has(ModDataComponents.REIDENTIFIED.get())) notes.add(Component.translatable("gear.mmmo.reidentified", stack.get(ModDataComponents.REIDENTIFIED.get())));
        String maker = stack.get(ModDataComponents.MAKER.get());
        Component sign = maker == null || maker.isEmpty() ? null : Component.translatable("gear.mmmo.maker", maker);
        if (!notes.isEmpty() || sign != null) out.add(new Row(GAP, (g, x, r, y) -> {}));
        for (int i = 0; i < notes.size(); i++) {
            Component n = notes.get(i);
            if (i == notes.size() - 1 && sign != null && font.width(n) + font.width(sign) + 6 <= textW) {   // 最後の行の右に製作者
                Component s = sign;
                sign = null;
                out.add(new Row(ROW, (g, x, r, y) -> {
                    g.drawString(font, n, x, y, 0xFF97886F, false);
                    g.drawString(font, s, r - font.width(s), y, 0xFF97886F, false);
                }));
            } else for (FormattedCharSequence l : UiText.split(font, n, textW)) out.add(line(font, l, 0xFF97886F));
        }
        if (sign != null) {
            Component s = sign;
            out.add(new Row(ROW, (g, x, r, y) -> g.drawString(font, s, r - font.width(s), y, 0xFF97886F, false)));
        }
        return out;
    }

    private static Row text(Font font, Component c, int color) {
        return new Row(ROW, (g, x, r, y) -> g.drawString(font, UiText.fit(font, c.getString(), r - x), x, y, color, false));
    }

    private static Row line(Font font, FormattedCharSequence l, int color) {
        return new Row(ROW, (g, x, r, y) -> g.drawString(font, l, x, y, color, false));
    }

    /** 性能の行: 名前・大きな数・差(NaN なら出さない)。 */
    private static void main(List<Row> out, Font font, Font big, String key, String value, double diff) {
        String label = Language.getInstance().getOrDefault(key).replace("%s", "").trim();
        out.add(new Row(MAIN_ROW, (g, x, r, y) -> {
            g.drawString(font, label, x, y + 3, DIM, false);
            g.drawString(big, value, x + Math.max(26, font.width(label) + 4), y, GOLD, false);
            if (Double.isNaN(diff) || Math.abs(diff) < 0.05) return;
            String t = (diff > 0 ? "▲" : "▼") + String.format(Math.abs(diff) >= 100 ? "%.0f" : "%.1f", Math.abs(diff));
            g.drawString(font, t, r - font.width(t), y + 3, diff > 0 ? GOOD : BAD, false);
        }));
    }

    /** 比べる相手: 今着けている同じ部位の物(同じ物・未鑑定・空なら空)。 */
    private static ItemStack worn(@javax.annotation.Nullable Player p, GearSlot slot, ItemStack stack) {
        if (p == null || slot == null) return ItemStack.EMPTY;
        ItemStack w = switch (slot) {
            case WEAPON -> p.getMainHandItem();
            case HEAD -> p.getItemBySlot(EquipmentSlot.HEAD);
            case CHEST -> p.getItemBySlot(EquipmentSlot.CHEST);
            case LEGS -> p.getItemBySlot(EquipmentSlot.LEGS);
            case FEET -> p.getItemBySlot(EquipmentSlot.FEET);
            default -> top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).flatMap(h -> h.findFirstCurio(s -> Gear.slotOf(s) == slot)).map(r -> r.stack()).orElse(ItemStack.EMPTY);
        };
        return w.isEmpty() || w == stack || Gear.slotOf(w) != slot || Gear.unidentified(w) || ItemStack.isSameItemSameComponents(w, stack) ? ItemStack.EMPTY : w;
    }
}
