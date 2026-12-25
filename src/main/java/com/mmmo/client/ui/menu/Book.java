package com.mmmo.client.ui.menu;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.BookFont;
import com.mmmo.ui.MenuBookLayout;
import com.mmmo.ui.UiLayout.Rect;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** メニュー「破いた頁」の色と絵の部品(紙・版画・札・しおり・棒・人の姿)。絵は tools/gen_menu_book.py が書く。 */
final class Book {

    /** 墨・弱い墨・朱・朱の上の字・罫・選んだ行・使えない字・しおりの紙・棒・棒の地・影。 */
    static final int INK = 0xFF2C1B18, SUB = 0xFF6B4430, ACCENT = 0xFFA92C22, ACCENT_HOVER = 0xFFC23C2E, ON = 0xFFFBF0D2, RULE = 0x557A5A3A, SEL = 0x2B7A5A3A, DIM = 0xFF8F7656,
            RIBBON = 0xFFE4D0A2, BAR = 0xFF5B3D2C, BAR_BACK = 0x337A5A3A, SHADOW = 0xAA1B1420, DARK = 0xFF1B1420;

    private static final ResourceLocation SHEET = Mmmo.id("textures/gui/menu/sheet.png"), PAPER = Mmmo.id("textures/gui/menu/paper.png");
    /** 絵の大きさ(画素)と、1 画素の単位。 */
    private static final int SHEET_W = 128, SHEET_H = 256, PRINT_W = 320, PRINT_H = 180, DOT = 2;

    /** 人の姿を描いている間か(頭の上の名札を出さない)。 */
    private static boolean posing;

    private Book() {}

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
    static final class NoTag {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        static void onNameTag(RenderNameTagEvent event) {
            if (posing) event.setCanRender(TriState.FALSE);
        }
    }

    /** 右いっぱいの版画。絵の真ん中が、紙に隠れない所の真ん中に来る。 */
    static void print(GuiGraphics g, String name, int w, int h, double pixels) {
        g.fill(0, 0, w, h, DARK);
        int left = MenuBookLayout.EDGE - 14;
        double s = Math.ceil(Math.max(h / (double) PRINT_H, (w - left) / (double) PRINT_W) * pixels) / pixels;
        int pw = (int) Math.ceil(PRINT_W * s), ph = (int) Math.ceil(PRINT_H * s);
        g.blit(Mmmo.id("textures/gui/menu/print_" + name + ".png"), (left + w) / 2 - pw / 2, (h - ph) / 2, pw, ph, 0F, 0F, PRINT_W, PRINT_H, PRINT_W, PRINT_H);
    }

    /** 左の破いた紙と、綴じ糸。 */
    static void sheet(GuiGraphics g, int h) {
        RenderSystem.enableBlend();
        g.blit(SHEET, 0, 0, SHEET_W * DOT, SHEET_H * DOT, 0F, 0F, SHEET_W, SHEET_H, SHEET_W, SHEET_H);
        for (int y = 0; y < h; y += 20) g.fill(9, y, 10, Math.min(h, y + 11), ACCENT);
    }

    /** 紙の札(影つき)。 */
    static void slip(GuiGraphics g, Rect r) {
        g.fill(r.x() + 3, r.y() + 3, r.right() + 3, r.bottom() + 3, SHADOW);
        paper(g, r.x(), r.y(), r.w(), r.h());
    }

    /** 紙の地。 */
    static void paper(GuiGraphics g, int x, int y, int w, int h) {
        int tw = Math.min(PRINT_W, (w + 1) / DOT), th = Math.min(PRINT_H, (h + 1) / DOT);
        g.blit(PAPER, x, y, w, h, Math.min(75, PRINT_W - tw), Math.min(50, PRINT_H - th), tw, th, PRINT_W, PRINT_H);
    }

    /** めくれる頁: 右の縁が e の所まで来た紙(裏に影)。 */
    static void flap(GuiGraphics g, int e, int h) {
        if (e <= 0) return;
        paper(g, 0, 0, e, h);
        for (int k = 0; k < 6; k++) {
            g.fill(Math.max(0, e - 6 + k), 0, Math.max(0, e - 5 + k), h, (0x08 * (k + 1)) << 24 | 0x3A2216);
            g.fill(e + k * 2, 0, e + k * 2 + 2, h, (0x60 - 0x10 * k) << 24 | (DARK & 0xFFFFFF));
        }
    }

    /** しおり(縦書き。下にキー)。 */
    static void ribbon(GuiGraphics g, Rect r, String text, String key, boolean selected, boolean hover, Font font, Font small) {
        int color = selected ? ACCENT : hover ? 0xFFF2E2BA : RIBBON, h = r.h() + (hover && !selected ? 4 : 0), body = h - MenuBookLayout.RIBBON_TAIL, cx = r.centerX();
        for (int pass = 0; pass < 2; pass++) {
            int dx = pass == 0 ? 2 : 0, c = pass == 0 ? 0x701B1420 : color;
            g.fill(r.x() + dx, r.y(), r.right() + dx, r.y() + body, c);
            for (int d = 0; d < MenuBookLayout.RIBBON_TAIL; d += DOT) {
                int gap = r.w() / 2 * (d + 1) / MenuBookLayout.RIBBON_TAIL;
                g.fill(r.x() + dx, r.y() + body + d, cx - gap + dx, r.y() + body + d + DOT, c);
                g.fill(cx + gap + dx, r.y() + body + d, r.right() + dx, r.y() + body + d + DOT, c);
            }
        }
        int ky = r.y() + body - 14;
        if (!key.isEmpty()) g.drawString(small, key, cx - small.width(key) / 2, ky, selected ? 0xFFEFC9A8 : SUB, false);
        int n = text.codePointCount(0, text.length()), y = ky - 4 - n * 14;
        for (int cp : text.codePoints().toArray()) {
            String s = Character.toString(cp);
            if (selected) BookFont.light(g, font, s, cx - font.width(s) / 2, y, ON);
            else g.drawString(font, s, cx - font.width(s) / 2, y, BAR, false);
            y += 14;
        }
    }

    /** 棒(0〜1)。 */
    static void bar(GuiGraphics g, int x, int y, int w, int h, float ratio, int color) {
        g.fill(x, y, x + w, y + h, BAR_BACK);
        g.fill(x, y, x + Math.round(w * Mth.clamp(ratio, 0F, 1F)), y + h, color);
    }

    /** 版画と地図の上の字の札(紙の地に墨の字)。真ん中 cx、字の上端 y、字の高さ size。 */
    static void label(GuiGraphics g, Font font, Component text, int cx, int y, int color, int size) {
        int w = font.width(text), x = cx - w / 2;
        g.fill(x - 3, y - 1, x + w + 3, y + size + 1, 0xE8E4D0A2);
        g.fill(x - 3, y + size + 1, x + w + 3, y + size + 2, SHADOW);
        g.drawString(font, text, x, y, color, false);
    }

    /** 乗せた時の吹き出し(紙の札に墨の字)。画面の端では内側へ寄せる。 */
    static void tooltip(GuiGraphics g, Font font, List<FormattedCharSequence> lines, int mouseX, int mouseY, int w, int h) {
        int tw = 0, th = lines.size() * 12 + 11;
        for (FormattedCharSequence l : lines) tw = Math.max(tw, font.width(l));
        tw += 16;
        int x = mouseX + 10 + tw > w - 4 ? Math.max(4, mouseX - 8 - tw) : mouseX + 10, y = Mth.clamp(mouseY - 12, 4, Math.max(4, h - th - 6));
        slip(g, new Rect(x, y, tw, th));
        g.fill(x, y, x + 2, y + th, ACCENT);
        for (int k = 0; k < lines.size(); k++) g.drawString(font, lines.get(k), x + 9, y + 6 + k * 12, INK, false);
    }

    /** 人の姿(着ている装備のまま)。x = 真ん中、y = 足もと。マウスの方へ少し顔を向ける。 */
    static void figure(GuiGraphics g, LivingEntity e, int x, int y, int scale, int mouseX, int mouseY, float turn) {
        float fx = (float) Math.atan((x - mouseX) / 90F), fy = (float) Math.atan((y - scale * 1.6F - mouseY) / 90F);
        float body = e.yBodyRot, yaw = e.getYRot(), pitch = e.getXRot(), headO = e.yHeadRotO, head = e.yHeadRot, bodyO = e.yBodyRotO, yawO = e.yRotO, pitchO = e.xRotO;
        e.yBodyRot = e.yBodyRotO = 180F + turn + fx * 12F;
        e.setYRot(180F + turn + fx * 32F);
        e.yRotO = e.getYRot();
        e.setXRot(-fy * 14F);
        e.xRotO = e.getXRot();
        e.yHeadRot = e.yHeadRotO = e.getYRot();
        posing = true;
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI), camera = new Quaternionf().rotateX(-fy * 6F * Mth.DEG_TO_RAD);
        pose.mul(camera);
        InventoryScreen.renderEntityInInventory(g, x, y, scale / e.getScale(), new Vector3f(), pose, camera, e);
        posing = false;
        e.yBodyRot = body;
        e.yBodyRotO = bodyO;
        e.setYRot(yaw);
        e.yRotO = yawO;
        e.setXRot(pitch);
        e.xRotO = pitchO;
        e.yHeadRot = head;
        e.yHeadRotO = headO;
    }
}
