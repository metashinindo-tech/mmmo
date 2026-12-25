package com.mmmo.client.ui;

import com.mmmo.Mmmo;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import org.joml.Matrix4f;

/**
 * メニューと専用の画面の書体(New Tegomin。依頼者の選び 2026-12-24「あ」)。画面の実の画素ちょうどの大きさで字の絵を作るので、GUI の倍率に関わらずにじまない。
 * 普通のフォントの定義(font/*.json)は大きさが決め打ちで、画面の画素と合わない時に字の線が欠けるので使わない。
 * この書体に無い字はバニラの字へ落とす。紙の上の墨の字に影は付けない。明るい字は細く見えるので重ねて太らせ、影の指定があれば細い暗い縁を敷く。
 */
public final class BookFont extends Font {

    private static final ResourceLocation FILE = Mmmo.id("menu_book.ttf");
    /** 覚えておく大きさの数。越えたら、長く使っていない物の字の絵を捨てる(次に使う時に作り直す)。 */
    private static final int KEEP = 32;
    private static final Map<Long, BookFont> MADE = new HashMap<>();
    private static Method fontSetOf;

    /** 画面の実の画素(1 単位あたり)。字の置き場所を画素へ揃える。 */
    private final double pixels;
    private final Slot slot;

    /** 影を付けない(文の中で色を変える所。影にも字の色が付いて二重に見えるため)。 */
    private final boolean flat;

    private BookFont(Slot slot, boolean flat) {
        super(id -> Style.DEFAULT_FONT.equals(id) ? slot.get() : vanilla(id), false);
        this.slot = slot;
        this.flat = flat;
        this.pixels = slot.pixels;
    }

    public double pixels() {
        return pixels;
    }

    /** 大きさ size(単位)の書体。画面の間ずっと持っていてよい。 */
    public static Font of(float size, double pixels) {
        long key = (long) Float.floatToIntBits(size) << 32 | Float.floatToIntBits((float) pixels) & 0xFFFFFFFFL;
        BookFont f = MADE.get(key);
        if (f == null) {
            f = new BookFont(new Slot(size, pixels), false);
            MADE.put(key, f);
        }
        return f;
    }

    /** 1 つの大きさの字の絵。使う時に作り、使わなくなったら捨てる。 */
    private static final class Slot {
        private final float size;
        private final double pixels;
        private FontSet set;
        private boolean broken;
        private long used;

        Slot(float size, double pixels) {
            this.size = size;
            this.pixels = pixels;
        }

        FontSet get() {
            used = net.minecraft.Util.getMillis();
            if (broken) return vanilla(Style.DEFAULT_FONT);
            if (set == null) {
                trim();
                try {
                    // 字の上端を y に揃える(バニラの字の底は y + 7)
                    var def = new TrueTypeGlyphProviderDefinition(FILE, size, (float) pixels, new TrueTypeGlyphProviderDefinition.Shift(0F, size * 0.86F - 7F), "");
                    set = new Glyphs(Mmmo.id("menu_book/" + Math.round(size * 100) + "_" + Math.round(pixels * 100)),
                            def.unpack().left().orElseThrow().load(Minecraft.getInstance().getResourceManager()));
                } catch (IOException | RuntimeException ex) {
                    Mmmo.LOGGER.warn("書体を読めない", ex);
                    broken = true;
                    return vanilla(Style.DEFAULT_FONT);
                }
            }
            return set;
        }

        private static void trim() {
            List<Slot> live = MADE.values().stream().map(f -> f.slot).filter(x -> x.set != null).sorted(java.util.Comparator.comparingLong(x -> x.used)).toList();
            for (int k = 0; k < live.size() - KEEP; k++) {
                live.get(k).set.close();
                live.get(k).set = null;
            }
        }
    }

    /** 専用の画面と HUD の本文・小さい字・見出しの大きさ(GUI の単位)。本文はバニラの日本語の字(8 画素)と同じくらいの幅。 */
    public static final float TEXT = 8.6F, SMALL = 7F, HEAD = 13F;

    /** GUI の単位で組む画面と HUD の書体。 */
    public static Font gui(float size) {
        return of(size, Minecraft.getInstance().getWindow().getGuiScale());
    }

    private static final Map<BookFont, BookFont> FLAT = new HashMap<>();

    /** GUI の単位で組む、影の付かない書体(説明の吹き出し)。 */
    public static Font flat(float size) {
        return FLAT.computeIfAbsent((BookFont) gui(size), f -> new BookFont(f.slot, true));
    }

    /** 暗い地の上の明るい字(位置は小数でよい)。 */
    public static void light(net.minecraft.client.gui.GuiGraphics g, Font font, String text, float x, float y, int color) {
        g.drawString(font, text, x, y, color, false);
    }

    private static FontSet vanilla(ResourceLocation id) {
        try {
            if (fontSetOf == null) fontSetOf = ObfuscationReflectionHelper.findMethod(Font.class, "getFontSet", ResourceLocation.class);
            return (FontSet) fontSetOf.invoke(Minecraft.getInstance().font, id);
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private float snap(float v) {
        return (float) (Math.round(v * pixels) / pixels);
    }

    @Override
    public int drawInBatch(String text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffer, DisplayMode mode, int back, int light, boolean bidi) {
        float px = snap(x), py = snap(y), dot = (float) (1 / pixels);
        if (bright(color)) {
            if (shadow && !flat) super.drawInBatch(text, px + dot * 2, py + dot * 2, color & 0xFF000000 | 0x1B1420, false, matrix, buffer, mode, 0, light, bidi);
            super.drawInBatch(text, px, py, color, false, matrix, buffer, mode, back, light, bidi);
            super.drawInBatch(text, px + dot, py, faint(color), false, matrix, buffer, mode, 0, light, bidi);
        }
        return super.drawInBatch(text, px, py, color, false, matrix, buffer, mode, bright(color) ? 0 : back, light, bidi);
    }

    @Override
    public int drawInBatch(FormattedCharSequence text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffer, DisplayMode mode, int back, int light) {
        float px = snap(x), py = snap(y), dot = (float) (1 / pixels);
        if (bright(color)) {
            if (shadow && !flat) super.drawInBatch(text, px + dot * 2, py + dot * 2, color & 0xFF000000 | 0x1B1420, false, matrix, buffer, mode, 0, light);
            super.drawInBatch(text, px, py, color, false, matrix, buffer, mode, back, light);
            super.drawInBatch(text, px + dot, py, faint(color), false, matrix, buffer, mode, 0, light);
        }
        return super.drawInBatch(text, px, py, color, false, matrix, buffer, mode, bright(color) ? 0 : back, light);
    }

    /** 暗い地に置く明るい字か。 */
    private static boolean bright(int color) {
        return (color >> 16 & 0xFF) * 3 + (color >> 8 & 0xFF) * 6 + (color & 0xFF) > 1550;
    }

    /** 半分ほどに薄めた色。 */
    private static int faint(int color) {
        int a = (color & 0xFC000000) == 0 ? 255 : color >>> 24;
        return color & 0xFFFFFF | Math.max(4, a * 9 / 16) << 24;
    }

    /** この書体の字。無い字はバニラから。 */
    private static final class Glyphs extends FontSet {
        private final IntSet has;

        Glyphs(ResourceLocation name, GlyphProvider provider) {
            super(Minecraft.getInstance().getTextureManager(), name);
            this.has = provider.getSupportedGlyphs();
            reload(List.of(new GlyphProvider.Conditional(provider, FontOption.Filter.ALWAYS_PASS)), Set.of());
        }

        @Override
        public GlyphInfo getGlyphInfo(int code, boolean filterFishy) {
            return has.contains(code) ? super.getGlyphInfo(code, filterFishy) : vanilla(Style.DEFAULT_FONT).getGlyphInfo(code, filterFishy);
        }

        @Override
        public BakedGlyph getGlyph(int code) {
            return has.contains(code) ? super.getGlyph(code) : vanilla(Style.DEFAULT_FONT).getGlyph(code);
        }
    }
}
