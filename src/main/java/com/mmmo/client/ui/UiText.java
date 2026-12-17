package com.mmmo.client.ui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * 日本語の折り返し。バニラの折り返し(Font.split)は空白の所で折るので、「攻撃力の 3 倍」のような文で数字だけが 1 行に残る。
 * こちらは文字ごとに詰めて折り、数字や英字のひと続き(8% など)は割らない。行頭に来る句読点と閉じ括弧は前の行へ寄せる。
 * 色は文の最初の色だけ(説明文は 1 色の物だけに使う)。
 */
public final class UiText {

    /** 行頭に置かない文字。 */
    private static final String NO_HEAD = "、。,.)）」』】!！?？ー…%％";
    /** 行の終わりに置かない文字(開き括弧。2026-11-26)。 */
    private static final String NO_TAIL = "(（「『【〈《";
    /** 省略の印。 */
    public static final String ELLIPSIS = "…";

    private UiText() {}

    private static boolean word(int cp) {
        return cp < 128 && (Character.isLetterOrDigit(cp) || cp == '%' || cp == '.' || cp == '+' || cp == '-' || cp == '/' || cp == ':') || cp == '×';
    }

    /** 行の終わりが数か(後ろの空白は除いて見る)。 */
    private static boolean endsWithNumber(CharSequence line) {
        int k = line.length();
        while (k > 0 && line.charAt(k - 1) == ' ') k--;
        return k > 0 && Character.isDigit(line.charAt(k - 1));
    }

    /** 文字ごとに折り返す。 */
    public static List<FormattedCharSequence> split(Font font, Component text, int width) {
        Style style = text.getStyle();
        List<FormattedCharSequence> out = new ArrayList<>();
        for (String line : lines(font, text.getString(), width)) out.add(FormattedCharSequence.forward(line, style));
        return out;
    }

    /** 文字ごとに折り返した行(文字列)。 */
    public static List<String> lines(Font font, String text, int width) {
        List<String> out = new ArrayList<>();
        for (String para : text.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            int i = 0;
            boolean wrapped = false;
            while (i < para.length()) {
                int cp = para.codePointAt(i);
                String ch = new String(Character.toChars(cp));
                if (wrapped && line.isEmpty() && cp == ' ') {
                    i += ch.length();
                    continue;
                }
                if (!line.isEmpty() && font.width(line + ch) > width) {
                    String carry = "";
                    if (NO_HEAD.contains(ch)) {
                        // 句読点は前の行へ(はみ出しは句読点の続く分まで)
                        line.append(ch);
                        i += ch.length();
                        // 続く句読点も前の行へ(「)。」が分かれないように。2026-11-23)
                        while (i < para.length() && NO_HEAD.contains(new String(Character.toChars(para.codePointAt(i))))) {
                            String next = new String(Character.toChars(para.codePointAt(i)));
                            line.append(next);
                            i += next.length();
                        }
                    } else if (cp != ' ' && endsWithNumber(line)) {
                        // 数とすぐ後ろの字(「1 回」の「回」など)を分けない: 数のひと続き(と後ろの空白)を次の行へ(2026-11-26。行の全部が数の時は割る)
                        int k = line.length();
                        while (k > 0 && line.charAt(k - 1) == ' ') k--;
                        while (k > 0 && word(line.codePointBefore(k))) k -= Character.charCount(line.codePointBefore(k));
                        while (k > 0 && NO_TAIL.indexOf(line.charAt(k - 1)) >= 0) k--;
                        if (k > 0 && k < line.length()) {
                            carry = line.substring(k);
                            line.setLength(k);
                        }
                    } else if (word(cp)) {
                        // 数字や英字のひと続きは割らない(行の全部がひと続きの時は割る)
                        int k = line.length();
                        while (k > 0 && word(line.codePointBefore(k))) k -= Character.charCount(line.codePointBefore(k));
                        if (k > 0 && k < line.length()) {
                            carry = line.substring(k);
                            line.setLength(k);
                        }
                    }
                    // 開き括弧で行を終えない(次の行へ送る)
                    while (carry.isEmpty() && line.length() > 1 && NO_TAIL.indexOf(line.charAt(line.length() - 1)) >= 0) {
                        carry = line.substring(line.length() - 1) + carry;
                        line.setLength(line.length() - 1);
                    }
                    out.add(line.toString().stripTrailing());
                    line.setLength(0);
                    line.append(carry);
                    wrapped = true;
                    continue;
                }
                line.append(ch);
                i += ch.length();
            }
            // 句読点を前の行へ寄せて段落が終わった時は、空の行を足さない(2026-11-23: 目録で空行が出ていた)
            if (!line.isEmpty() || !wrapped) {
                // 最後の行が 1 文字だけになる時は、前の行の終わりの 1 文字を下ろす(2026-11-26: 「る」だけの行が出ていた)
                if (wrapped && line.codePointCount(0, line.length()) == 1 && !out.isEmpty()) {
                    String prev = out.get(out.size() - 1);
                    if (prev.codePointCount(0, prev.length()) > 2) {
                        int cut = prev.offsetByCodePoints(prev.length(), -1);
                        String moved = prev.substring(cut);
                        if (NO_HEAD.contains(moved) && prev.codePointCount(0, prev.length()) > 3) {
                            cut = prev.offsetByCodePoints(cut, -1);
                            moved = prev.substring(cut);
                        }
                        out.set(out.size() - 1, prev.substring(0, cut));
                        line.insert(0, moved);
                    }
                }
                out.add(line.toString());
            }
        }
        return out;
    }

    /** 幅に収まらない時は末尾を「…」にする。 */
    public static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width(ELLIPSIS))) + ELLIPSIS;
    }

    /** 最大 maxLines 行に折り返し、はみ出す時は最後の行の末尾を「…」にする。 */
    public static List<FormattedCharSequence> clamp(Font font, Component text, int width, int maxLines) {
        List<String> all = lines(font, text.getString(), width);
        List<FormattedCharSequence> out = new ArrayList<>();
        for (int k = 0; k < all.size() && k < maxLines; k++) {
            String s = all.get(k);
            if (k == maxLines - 1 && all.size() > maxLines) s = font.plainSubstrByWidth(s, Math.max(0, width - font.width(ELLIPSIS))) + ELLIPSIS;
            out.add(FormattedCharSequence.forward(s, text.getStyle()));
        }
        return out;
    }

    /** 折り返すと maxLines を超えるか。 */
    public static boolean overflows(Font font, Component text, int width, int maxLines) {
        return lines(font, text.getString(), width).size() > maxLines;
    }
}
