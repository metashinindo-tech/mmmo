package com.mmmo.client.ui;

import com.mmmo.Mmmo;
import com.mmmo.client.mixin.GuiMessageAccessor;
import com.mmmo.core.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** チャットの見た目(依頼者の選び 2026-12-24): 行の後ろは墨の紙の色、打つ欄は生成りの紙、名前は色を付けて「<>」を外す。描き替える所は mixin(ChatComponentMixin・ChatScreenMixin)。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ChatPaper {

    /** 体力・マナ・馬の札の段に掛からないように上げる高さ。 */
    private static final int RAISE = 12;
    private static final int NAME = 0xE8A58A, INK = 0x2A2030;

    private ChatPaper() {}

    // ---- 画面の下の短い知らせ(動作の欄)を、チャットの上へよける(2026-12-24: 説明が出ている間、知らせがチャットの地に隠れていた)

    /** 今の描画で見えているチャットの上の端と右の端(画面の座標)。チャットは知らせより後に描かれるので、知らせは前の描画の値を使う。 */
    private static float top = Float.MAX_VALUE, right, nextTop = Float.MAX_VALUE, nextRight;
    /** よけている高さ(なめらかに動かす)。 */
    private static float lift;
    private static boolean pushed;

    private static void seen(GuiGraphics g, int x1, int y0) {
        var m = g.pose().last().pose();
        nextTop = Math.min(nextTop, m.m11() * y0 + m.m31());
        nextRight = Math.max(nextRight, m.m00() * x1 + m.m30());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLayerPre(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.CHAT)) {
            nextTop = Float.MAX_VALUE;
            nextRight = 0F;
        }
        if (!event.getName().equals(VanillaGuiLayers.OVERLAY_MESSAGE) || !on()) return;
        Minecraft mc = Minecraft.getInstance();
        Component text = ((GuiMessageAccessor) mc.gui).mmmo$overlayMessage();
        GuiGraphics g = event.getGuiGraphics();
        // 知らせの場所は Gui.renderOverlayMessage と同じ式
        int y = g.guiHeight() - Math.max(Math.max(mc.gui.leftHeight, mc.gui.rightHeight) + 9, 68);
        boolean over = text != null && !mc.gui.getChat().isChatFocused() && right > (g.guiWidth() - mc.font.width(text)) / 2F - 3 && top < y + 7;
        float want = over ? y + 7 - (top - 2) : 0F;
        lift += (want - lift) * 0.35F;
        if (Math.abs(want - lift) < 0.5F) lift = want;
        g.pose().pushPose();
        g.pose().translate(0F, -lift, 0F);
        pushed = true;
    }

    @SubscribeEvent
    public static void onLayerPost(RenderGuiLayerEvent.Post event) {
        if (event.getName().equals(VanillaGuiLayers.CHAT)) {
            top = nextTop;
            right = nextRight;
        }
        if (!event.getName().equals(VanillaGuiLayers.OVERLAY_MESSAGE) || !pushed) return;
        pushed = false;
        event.getGuiGraphics().pose().popPose();
    }

    private static boolean on() {
        return ClientConfig.CUSTOM_HUD.get();
    }

    public static Font font(Font vanilla) {
        return on() ? BookFont.flat(BookFont.TEXT) : vanilla;
    }

    public static int raise() {
        return on() ? RAISE : 0;
    }

    /** 行の後ろ。バニラの濃さ(設定の背景の濃さ・薄れ方)に合わせ、墨の色で少し濃く。 */
    public static void ground(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        if (color >>> 24 > 8) seen(g, x1, y0);
        g.fill(x0, y0, x1, y1, on() ? Math.min(255, (color >>> 24) * 17 / 10) << 24 | INK : color);
    }

    public static void input(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        if (on()) g.blitSprite(UiSprites.CARD, x0, y0 - 3, x1 - x0, y1 - y0 + 5);
        else g.fill(x0, y0, x1, y1, color);
    }

    public static void ink(EditBox e) {
        if (!on() || e == null) return;
        e.setTextColor(UiTheme.TEXT & 0xFFFFFF);
        e.setX(e.getX() + 4);
        e.setY(e.getY() - 1);
        e.setWidth(e.getWidth() - 8);
    }

    /** 人の話: 「<名前> 文」を「名前 文」に。名前に乗せた時・押した時の働きは残す。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onChat(ClientChatReceivedEvent event) {
        if (!on() || event.isSystem() || !(event.getMessage().getContents() instanceof TranslatableContents t) || !t.getKey().equals("chat.type.text") || t.getArgs().length < 2
                || !(t.getArgs()[0] instanceof Component name)) return;
        MutableComponent text = t.getArgs()[1] instanceof Component c ? c.copy() : Component.literal(String.valueOf(t.getArgs()[1]));
        event.setMessage(Component.empty().append(name.copy().withStyle(s -> s.getColor() == null ? s.withColor(NAME) : s)).append("　").append(text));
    }
}
