package com.mmmo.client.ui.menu;

import com.mmmo.Mmmo;
import com.mmmo.client.ClientQuests;
import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.MmmoButton;
import com.mmmo.client.ui.QuestText;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.quest.QuestSyncPayload;
import com.mmmo.world.ModDimensions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Esc の画面(依頼者の選び 2026-12-24「左に紙の束」)。画面もボタンの働きもバニラのまま、バニラのボタンを隠して、同じ働きの紙のボタンを左の紙に並べる。
 * ほかの MOD が足したボタンには触らない(元の場所のまま出る)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class PausePage {

    /** 紙の左端と幅、中身の左端と幅。 */
    private static final int X = 18, W = 126, IN = 27, IN_W = 108;
    /** 2 列に並べるボタン(この順)と、一番下に小さい字で並べる物。 */
    private static final List<String> GRID = List.of("gui.advancements", "gui.stats", "menu.options", "fml.menu.mods", "menu.server_links", "menu.feedback");
    private static final List<String> LINKS = List.of("menu.sendFeedback", "menu.reportBugs");

    /** 開いている Esc の画面で、依頼の一言を書き始める高さ(紙を出していなければ -1)。 */
    private static int questY = -1;
    private static PauseScreen current;

    private PausePage() {}

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (event.getScreen().getClass() != PauseScreen.class || !ClientConfig.CUSTOM_HUD.get()) return;
        PauseScreen screen = (PauseScreen) event.getScreen();
        current = null;
        if (!screen.showsPauseMenu()) return;
        java.util.Map<String, Button> found = new java.util.LinkedHashMap<>();
        for (GuiEventListener w : event.getListenersList()) {
            if (w instanceof StringWidget s && s.getMessage().equals(screen.getTitle())) s.visible = false;
            else if (w instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t) found.putIfAbsent(t.getKey(), b);
        }
        Button back = found.get("menu.returnToGame"), leave = found.containsKey("menu.returnToMenu") ? found.get("menu.returnToMenu") : found.get("menu.disconnect");
        if (back == null || leave == null) return;   // 見慣れない画面(ほかの MOD が作り替えた)なら何もしない
        current = screen;
        int y = 52;
        add(event, back, IN, y, IN_W, 20, MmmoButton.Style.FIRST, false);
        y += 26;
        int n = 0, half = (IN_W - 4) / 2;
        for (String key : GRID) {
            Button b = found.get(key);
            if (b == null) continue;
            add(event, b, IN + n % 2 * (half + 4), y + n / 2 * 20, half, 17, MmmoButton.Style.BUTTON, false);
            n++;
        }
        y += (n + 1) / 2 * 20 + 2;
        for (String key : List.of("menu.shareToLan", "menu.playerReporting")) {
            Button b = found.get(key);
            if (b == null) continue;
            add(event, b, IN, y, IN_W, 17, MmmoButton.Style.CHOICE, false);
            y += 20;
        }
        y += 6;
        add(event, leave, IN, y, IN_W, 18, MmmoButton.Style.TAB, true);
        questY = y + 25;
        int ly = screen.height - 24;
        for (String key : LINKS) {
            Button b = found.get(key);
            if (b == null) continue;
            b.visible = false;
            event.addListener(new PaperLink(IN + 1, ly, b.getMessage(), b));
            ly += 10;
        }
    }

    /** 長い文と、続きの「...」が付いた文は、紙に合わせて短く。 */
    private static Component label(Component c) {
        if (c.getContents() instanceof TranslatableContents t && t.getKey().equals("menu.returnToMenu")) return Component.translatable("mmmo.pause.leave");
        if (c.getContents() instanceof TranslatableContents t && t.getKey().equals("menu.options")) return Component.translatable("mmmo.pause.options");
        return c;
    }

    private static void add(ScreenEvent.Init.Post event, Button real, int x, int y, int w, int h, MmmoButton.Style style, boolean ink) {
        real.visible = false;
        MmmoButton b = new MmmoButton(x, y, w, h, label(real.getMessage()), real::onPress).style(style).selected(ink);
        b.active = real.active;
        event.addListener(b);
    }

    /** 背景の上、ボタンの下に紙。 */
    @SubscribeEvent
    public static void onBackground(ScreenEvent.BackgroundRendered event) {
        if (event.getScreen() != current || current == null) return;
        GuiGraphics g = event.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        int h = current.height;
        g.blitSprite(UiSprites.PANEL, X, -8, W, h + 16);
        g.drawString(BookFont.gui(BookFont.HEAD), Component.translatable("mmmo.pause.title"), IN + 1, 13, UiTheme.TITLE, false);
        Font small = BookFont.gui(BookFont.SMALL), text = BookFont.gui(8F);
        if (p.level().dimension().equals(ModDimensions.WORLD)) {
            String town = com.mmmo.ui.TownEntry.townAt(p.getX(), p.getZ(), null), region = com.mmmo.world.Continent.regionAt(p.getX(), p.getZ()).id;
            net.minecraft.network.chat.MutableComponent at = Component.translatable("region.mmmo." + region);
            if (town != null) at = Component.translatable("site.mmmo." + town).append("　").append(at);
            g.drawString(small, UiText.fit(small, at.getString(), IN_W), IN + 1, 33, UiTheme.TEXT_DIM, false);
        }
        g.fill(IN, 45, IN + IN_W, 46, UiTheme.TITLE);
        // 追っている依頼(入る時だけ)
        String id = ClientQuests.tracked();
        QuestSyncPayload.Quest q = ClientQuests.get().quests().stream().filter(k -> k.id().equals(id)).findFirst().orElse(null);
        if (q == null || questY + 36 > h - 28) return;
        g.fill(IN, questY, IN + IN_W, questY + 1, UiTheme.RULE);
        g.drawString(small, Component.translatable("mmmo.pause.quest"), IN + 1, questY + 5, UiTheme.TEXT_DIM, false);
        g.drawString(text, UiText.fit(text, QuestText.title(q.id()).getString(), IN_W), IN + 1, questY + 15, UiTheme.TEXT, false);
        List<Component> goals = new ArrayList<>();
        if (q.ready()) goals.add(QuestText.report(q));
        else for (QuestSyncPayload.Goal goal : q.goals()) if (!QuestText.done(goal)) goals.add(QuestText.goal(goal));
        for (int i = 0; i < goals.size() && questY + 35 + i * 9 < h - 28; i++)
            g.drawString(small, UiText.fit(small, goals.get(i).getString(), IN_W), IN + 1, questY + 26 + i * 9, UiTheme.TEXT_DIM, false);
    }
}
