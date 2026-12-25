package com.mmmo.client.ui.hud;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mmmo.client.ui.UiText;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * 依頼欄の 1 行の先頭(UiText.split と同じ結果)を、文字・書式・幅ごとに覚えておく(PR #4 の軽量化を移した: 2026-11-27。作 TOMO10251)。
 * 言語・リソース・フォントの設定が変わったら捨てる。描画のスレッドから呼ぶ。
 */
final class TrackerText {
    private record Key(String text, Style style, int width) {}

    private static final int MAX_LINES = 128;
    private final Cache<Key, FormattedCharSequence> cache = CacheBuilder.newBuilder().maximumSize(MAX_LINES).build();
    private Language language;
    private net.minecraft.client.gui.Font fontUsed;
    private boolean unicode, japanese;

    FormattedCharSequence firstLine(Minecraft mc, net.minecraft.client.gui.Font font, Component text, int width) {
        Language current = Language.getInstance();   // リソースの読み直しでも入れ替わる
        boolean forceUnicode = mc.options.forceUnicodeFont().get(), japaneseVariants = mc.options.japaneseGlyphVariants().get();
        if (current != language || fontUsed != font || unicode != forceUnicode || japanese != japaneseVariants) {
            cache.invalidateAll();
            language = current;
            fontUsed = font;
            unicode = forceUnicode;
            japanese = japaneseVariants;
        }
        Key key = new Key(text.getString(), text.getStyle(), width);
        FormattedCharSequence first = cache.getIfPresent(key);
        if (first == null) {
            var lines = UiText.lines(font, key.text(), width);
            first = lines.isEmpty() ? FormattedCharSequence.EMPTY : FormattedCharSequence.forward(lines.getFirst(), key.style());
            cache.put(key, first);
        }
        return first;
    }
}
