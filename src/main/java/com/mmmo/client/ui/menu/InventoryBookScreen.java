package com.mmmo.client.ui.menu;

import com.mmmo.Mmmo;
import com.mmmo.client.ClientPlayerRpg;
import com.mmmo.client.mixin.SlotPlaceAccessor;
import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.GearCard;
import com.mmmo.client.ui.MmmoButton;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.loot.AccessoryClickPayload;
import com.mmmo.loot.AccessorySlots;
import com.mmmo.loot.Gear;
import com.mmmo.ui.InventoryLayout;
import com.mmmo.ui.UiLayout.Rect;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 持ち物(E)の画面「二枚の紙」(依頼者の選び 2026-12-24)。左の紙に人の姿・着けている防具と装飾品・能力値、右の紙に持ち物、下の墨の紙に乗せた物の一言。
 * 中の枠はバニラの InventoryMenu のまま、置き場所だけ変える(閉じる時に戻す)。使わない作る枠とレシピ本は出さない(作るレシピは world/WorldRules が外している)。
 * 装飾品の枠は Curios の物で、着け外しの判定はサーバー(loot/AccessorySlots)。寸法は ui/InventoryLayout。
 */
public final class InventoryBookScreen extends AbstractContainerScreen<InventoryMenu> {

    private static final String[] ARMOR = {"head", "chest", "legs", "feet"};
    /** 枠の地・枠の縁(生成りの紙の上)。 */
    private static final int CELL = 0x2E3A2414, CELL_EDGE = 0x556B4F40, PICK = 0x55FFF6DC;

    private final Player player;
    /** 変える前の枠の置き場所。 */
    private final int[][] before;
    /** 乗せている装飾品の枠(-1 = 無し)。 */
    private int hoverAccessory = -1;

    private InventoryBookScreen(Player player) {
        super(player.inventoryMenu, player.getInventory(), Component.translatable("mmmo.inventory.title"));
        this.player = player;
        this.imageWidth = InventoryLayout.W;
        this.imageHeight = InventoryLayout.H;
        this.before = new int[menu.slots.size()][];
        for (int i = 0; i < before.length; i++) before[i] = new int[] {menu.slots.get(i).x, menu.slots.get(i).y};
    }

    /** バニラの持ち物の画面の代わりに開く(クリエイティブの時と、専用の画面を切っている時はそのまま)。 */
    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
    static final class Opener {
        @SubscribeEvent
        static void onOpen(ScreenEvent.Opening event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.getNewScreen() == null || event.getNewScreen().getClass() != InventoryScreen.class || !ClientConfig.CUSTOM_HUD.get()
                    || mc.player == null || mc.gameMode == null || mc.gameMode.hasInfiniteItems()) return;
            event.setNewScreen(new InventoryBookScreen(mc.player));
        }
    }

    @Override
    protected void init() {
        super.init();
        for (int i = 0; i < menu.slots.size() && i <= 45; i++) place(menu.slots.get(i), InventoryLayout.slot(i));
        Component sort = Component.translatable("mmmo.inventory.sort");
        int w = BookFont.gui(BookFont.TEXT).width(sort) + 14;
        addRenderableWidget(new MmmoButton(leftPos + InventoryLayout.RIGHT.right() - w - 8, topPos - 1, w, 15, sort,
                () -> PacketDistributor.sendToServer(com.mmmo.loot.InventorySortPayload.INSTANCE)));
    }

    static void place(Slot s, int[] at) {
        ((SlotPlaceAccessor) s).mmmo$setX(at[0]);
        ((SlotPlaceAccessor) s).mmmo$setY(at[1]);
    }

    @Override
    public void removed() {
        super.removed();
        for (int i = 0; i < before.length && i < menu.slots.size(); i++) place(menu.slots.get(i), before[i]);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hoverAccessory = -1;
        List<AccessorySlots.Place> places = AccessorySlots.places(player);
        for (int k = 0; k < places.size(); k++) {
            int[] at = InventoryLayout.accessory(k);
            if (isHovering(at[0], at[1], 16, 16, mouseX, mouseY)) hoverAccessory = k;
        }
        super.render(g, mouseX, mouseY, partialTick);
        if (hoverAccessory >= 0) {
            ItemStack s = AccessorySlots.get(player, places.get(hoverAccessory));
            if (!s.isEmpty() && menu.getCarried().isEmpty()) g.renderTooltip(font, s, mouseX, mouseY);
        } else renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        paper(g, UiSprites.PANEL, InventoryLayout.LEFT);
        paper(g, UiSprites.PANEL, InventoryLayout.RIGHT);
        paper(g, UiSprites.READ_GROUND, InventoryLayout.NOTE);
        Font text = BookFont.gui(BookFont.TEXT), small = BookFont.gui(6.4F), head = BookFont.gui(9.5F);

        // 右: 題の札・枠・所持金と数
        int rx = InventoryLayout.RIGHT.x(), tw = text.width(title) + 22;
        g.blitSprite(UiSprites.TITLE_BAR, rx + 8, -2, tw, 16);
        BookFont.light(g, text, title.getString(), rx + 8 + (tw - text.width(title)) / 2F, 2, UiTheme.ON_DARK);
        for (int i = 5; i <= 45; i++) cell(g, InventoryLayout.slot(i));
        String money = Component.translatable("mmmo.vel", String.format("%,d", com.mmmo.client.ClientWallet.get())).getString();
        int foot = InventoryLayout.RIGHT.bottom() - 15;
        g.drawString(text, money, rx + 10, foot, UiTheme.TITLE, false);
        long used = player.getInventory().items.stream().filter(s -> !s.isEmpty()).count();
        String count = used + " / " + player.getInventory().items.size();
        g.drawString(text, count, InventoryLayout.RIGHT.right() - 11 - text.width(count), foot, UiTheme.TEXT_DIM, false);

        // 左: 色紙の景色の前に人の姿・部位の名前・装飾品・能力値
        Rect p = InventoryLayout.PRINT;
        print(g, p);
        g.pose().popPose();
        g.enableScissor(leftPos + p.x(), topPos + p.y(), leftPos + p.right(), topPos + p.bottom());
        Book.figure(g, player, leftPos + p.centerX(), topPos + p.bottom() - 9, 42, mouseX, mouseY, -18F);
        g.disableScissor();
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        for (int k = 0; k < 4; k++) slotName(g, small, InventoryLayout.slot(5 + k), Component.translatable("mmmo.inventory.slot." + ARMOR[k]));
        slotName(g, small, InventoryLayout.slot(45), Component.translatable("mmmo.inventory.offhand"));
        List<AccessorySlots.Place> places = AccessorySlots.places(player);
        for (int k = 0; k < places.size(); k++) {
            int[] at = InventoryLayout.accessory(k);
            cell(g, at);
            slotName(g, small, at, Component.translatable("mmmo.inventory.slot." + places.get(k).slot()));
            ItemStack s = AccessorySlots.get(player, places.get(k));
            if (!s.isEmpty()) {
                g.renderItem(s, at[0], at[1]);
                g.renderItemDecorations(font, s, at[0], at[1]);
            }
            if (hoverAccessory == k) g.fill(at[0], at[1], at[0] + 16, at[1] + 16, PICK);
        }
        String name = player.getGameProfile().getName();
        int cx = p.centerX();
        String nameFit = UiText.fit(head, name, 72);
        g.drawString(head, nameFit, cx - head.width(nameFit) / 2, InventoryLayout.NAME_Y, UiTheme.TEXT, false);
        Component job = job();
        g.drawString(small, job, cx - small.width(job) / 2, InventoryLayout.NAME_Y + 13, UiTheme.TEXT_DIM, false);
        int sx = InventoryLayout.LEFT.x() + 9, right = InventoryLayout.LEFT.right() - 10, half = (right - sx - 6) / 2;
        g.fill(sx, InventoryLayout.STATS_Y - 3, right, InventoryLayout.STATS_Y - 2, UiTheme.RULE);
        String[][] stats = stats();
        for (int i = 0; i < stats.length; i++) {
            int x = sx + i % 2 * (half + 6), y = InventoryLayout.STATS_Y + 2 + i / 2 * 12;
            String label = Component.translatable(stats[i][0]).getString();
            g.drawString(small, label, x, y + 1, UiTheme.TEXT_DIM, false);
            Font f = small.width(label) + text.width(stats[i][1]) + 2 <= half ? text : small;
            g.drawString(f, stats[i][1], x + half - f.width(stats[i][1]), y + (f == small ? 1 : 0), UiTheme.TEXT, false);
        }
        note(g, text, small);
        g.pose().popPose();
    }

    static void paper(GuiGraphics g, net.minecraft.resources.ResourceLocation sprite, Rect r) {
        g.blitSprite(sprite, r.x(), r.y(), r.w(), r.h());
    }

    /** 今居る地域の景色(色紙を重ねた絵。tools/gen_paper_scenes.py)。 */
    private void print(GuiGraphics g, Rect p) {
        String region = switch (com.mmmo.world.Continent.regionAt(player.getX(), player.getZ())) {
            case RIEFE -> "riefe";
            case ELDA -> "elda";
            case CALM -> "calm";
            case GLACIE -> "glacie";
            case NOCTE -> "noct";
            case ASHVEL -> "ashvel";
        };
        g.blit(Mmmo.id("textures/gui/menu/back_" + region + ".png"), p.x(), p.y(), p.w(), p.h(), 0F, 0F, p.w(), p.h(), p.w(), p.h());
        g.renderOutline(p.x() - 1, p.y() - 1, p.w() + 2, p.h() + 2, 0xFFFBF3DC);
    }

    static void cell(GuiGraphics g, int[] at) {
        g.fill(at[0] - 1, at[1] - 1, at[0] + 17, at[1] + 17, CELL_EDGE);
        g.fill(at[0], at[1], at[0] + 16, at[1] + 16, CELL);
    }

    private static void slotName(GuiGraphics g, Font f, int[] at, Component name) {
        g.drawString(f, name, at[0] + 8 - f.width(name) / 2, at[1] + 18, UiTheme.TEXT_DIM, false);
    }

    private Component job() {
        var me = ClientPlayerRpg.get();
        net.minecraft.network.chat.MutableComponent c = Component.literal("Lv " + me.level());
        String key = me.job().isEmpty() ? "class.mmmo." + (me.classId().isEmpty() ? "none" : me.classId()) : "job.mmmo." + me.job();
        return c.append("　").append(Component.translatable(key));
    }

    private String[][] stats() {
        var mana = player.getAttribute(AttributeRegistry.MAX_MANA);
        ItemStack held = player.getMainHandItem();
        boolean armed = Gear.slotOf(held) == com.mmmo.core.balance.GearSlot.WEAPON && !Gear.unidentified(held);
        return new String[][] {
                {"mmmo.menu.short.hp", String.format("%,d", Mth.ceil(player.getMaxHealth()))},
                {"mmmo.menu.short.mana", String.format("%,d", mana == null ? 0 : Mth.floor(mana.getValue()))},
                {"mmmo.inventory.attack", armed ? String.format("%.1f", Gear.attack(Baseline.data(), held)) : "—"},
                {"mmmo.menu.short.reduction", String.format("%.1f%%", player.getAttributeValue(ModAttributes.DAMAGE_REDUCTION) * 100)}};
    }

    /** 墨の紙に、物の名前・一言・操作を書く(箱の画面でも使う)。 */
    static void itemNote(GuiGraphics g, Rect r, ItemStack s, Component hint) {
        Font text = BookFont.gui(BookFont.TEXT), small = BookFont.gui(6.4F);
        int x = r.x() + 10, y = r.y() + 8, w = r.w() - 20;
        BookFont.light(g, text, UiText.fit(text, s.getHoverName().getString(), w), x, y, 0xFFFFD98A);
        List<String> lines = new ArrayList<>();
        if (Gear.isGear(s)) {
            String l = Component.translatable(Gear.labelKey(s)).getString() + "・Lv " + Gear.data(s).level();
            int avg = Gear.unidentified(s) ? -1 : GearCard.average(Gear.data(s));
            lines.add(avg >= 0 ? l + "・" + avg + "%" : l);
            String maker = s.get(ModDataComponents.MAKER.get());
            if (maker != null && !maker.isEmpty()) lines.add(Component.translatable("gear.mmmo.maker", maker).getString());
        } else if (s.getCount() > 1) lines.add(Component.translatable("mmmo.inventory.count", s.getCount()).getString());
        for (int i = 0; i < lines.size(); i++) BookFont.light(g, small, UiText.fit(small, lines.get(i), w), x, y + 12 + i * 9, i == 0 && Gear.isGear(s) ? GearCard.pale(Gear.color(s)) : 0xFFB9A98C);
        BookFont.light(g, small, hint.getString(), x, r.bottom() - 17, 0xFFFBF0D2);
    }

    /** 下の墨の紙: 乗せた物の名前と一言。乗せていない時は、今かかっている効果と残り時間(無ければ操作)。 */
    private void note(GuiGraphics g, Font text, Font small) {
        Rect r = InventoryLayout.NOTE;
        int x = r.x() + 10, y = r.y() + 8, w = r.w() - 20;
        ItemStack s = hoveredSlot != null && hoveredSlot.hasItem() ? hoveredSlot.getItem() : hoverAccessory >= 0 ? AccessorySlots.get(player, AccessorySlots.places(player).get(hoverAccessory)) : ItemStack.EMPTY;
        if (!s.isEmpty()) {
            boolean wear = hoverAccessory < 0 && AccessorySlots.free(player, s) != null;
            itemNote(g, r, s, Component.translatable(hoverAccessory >= 0 ? "mmmo.inventory.hint_worn" : wear ? "mmmo.inventory.hint_wear" : "mmmo.inventory.hint_item"));
            return;
        }
        List<MobEffectInstance> effects = player.getActiveEffects().stream().filter(MobEffectInstance::showIcon).sorted().toList();
        if (effects.isEmpty()) {
            List<FormattedCharSequence> hint = UiText.split(small, Component.translatable("mmmo.inventory.hint"), w);
            for (int i = 0; i < Math.min(4, hint.size()); i++) g.drawString(small, hint.get(i), x, y + i * 10, 0xFFB9A98C, false);
            return;
        }
        BookFont.light(g, text, Component.translatable("mmmo.inventory.effects").getString(), x, y, 0xFFFFD98A);
        int half = (w - 6) / 2, shown = Math.min(6, effects.size());
        for (int i = 0; i < shown; i++) {
            MobEffectInstance e = effects.get(i);
            String time = MobEffectUtil.formatDuration(e, 1F, minecraft.level.tickRateManager().tickrate()).getString();
            int ex = x + i % 2 * (half + 6), ey = y + 13 + i / 2 * 10;
            boolean more = i == 5 && effects.size() > 6;
            String name = more ? Component.translatable("mmmo.inventory.more", effects.size() - 5).getString() : e.getEffect().value().getDisplayName().getString();
            BookFont.light(g, small, UiText.fit(small, name, half - (more ? 0 : small.width(time) + 3)), ex, ey, 0xFFFBF0D2);
            if (!more) BookFont.light(g, small, time, ex + half - small.width(time), ey, 0xFFB9A98C);
        }
    }

    /** 押した後のボタンに枠の色(選ばれた時の朱)が残らないように、選びを外す。 */
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        boolean done = super.mouseReleased(mouseX, mouseY, button);
        setFocused(null);
        return done;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {}

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 || button == 1) {
            List<AccessorySlots.Place> places = AccessorySlots.places(player);
            for (int k = 0; k < places.size(); k++) {
                int[] at = InventoryLayout.accessory(k);
                if (!isHovering(at[0], at[1], 16, 16, mouseX, mouseY)) continue;
                PacketDistributor.sendToServer(new AccessoryClickPayload(places.get(k).slot(), places.get(k).index(), hasShiftDown(), -1));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Shift で装飾品を空いた枠へ着ける。ほかはバニラのまま。 */
    @Override
    protected void slotClicked(Slot slot, int slotId, int mouseButton, ClickType type) {
        if (type == ClickType.QUICK_MOVE && slot != null && slot.hasItem() && AccessorySlots.free(player, slot.getItem()) != null) {
            PacketDistributor.sendToServer(new AccessoryClickPayload("", 0, true, slot.index));
            return;
        }
        super.slotClicked(slot, slotId, mouseButton, type);
    }

    /** 紙の外を押したら捨てる。 */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        for (Rect r : List.of(InventoryLayout.LEFT, InventoryLayout.RIGHT, InventoryLayout.NOTE))
            if (mouseX >= left + r.x() && mouseX < left + r.right() && mouseY >= top + r.y() - 8 && mouseY < top + r.bottom()) return false;
        return true;
    }
}
