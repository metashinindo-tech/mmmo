package com.mmmo.npc;

import com.mmmo.desaria.Desarias;
import java.util.ArrayList;
import java.util.List;

/**
 * 冒険者の心得の頁の並び(依頼者の指示 2026-12-23「目次を追加して順番も見直して」)。画面は client/ui/GuideScreen。
 * 頁の番号は言語の guide.mmmo.page&lt;N&gt; の N(書いた順の番号で、並びとは別)。並びを変える時はここだけを直す。
 */
public final class GuidePages {

    /** 目次の頁の番号(言語の N には無い)。 */
    public static final int TOC = 0;
    /** 最初に開く頁(ようこそ)。目次はこの次。 */
    public static final int WELCOME = 1;

    /** 章(題は guide.mmmo.section.&lt;id&gt;)と、その中の頁。 */
    public record Section(String id, List<Integer> pages) {}

    private static final List<Section> ALL = List.of(
            // 登録 → (願い)→ 操作 → 依頼 → 準備 → 町の地図 → 馬
            new Section("start", List.of(2, 3, 7, 4, 5, 6, 21)),
            // マナと奥義 → 守り → 崩し → 怯みと予兆 → 状態異常 → 倒れた時
            new Section("fight", List.of(8, 9, 10, 11, 12, 23)),
            // スキルボード → スキル → 装備 → 上級職 → 後から変えにくいもの
            new Section("grow", List.of(13, 14, 15, 16, 24)),
            new Section("desaria", List.of(17, 18, 19, 20)),
            new Section("help", List.of(22, 25)));

    /** デザリアの頁(デザリアを止めている間は飛ばす。2026-12-08)。 */
    private static final List<Integer> DESARIA_PAGES = List.of(3, 17, 18, 19, 20);

    private GuidePages() {}

    /** 出す章(出す頁の無い章は除く)。 */
    public static List<Section> sections() {
        List<Section> out = new ArrayList<>();
        for (Section s : ALL) {
            List<Integer> pages = s.pages().stream().filter(n -> Desarias.ON || !DESARIA_PAGES.contains(n)).toList();
            if (!pages.isEmpty()) out.add(new Section(s.id(), pages));
        }
        return out;
    }

    /** めくる順の頁(ようこそ → 目次 → 章の順)。 */
    public static List<Integer> order() {
        List<Integer> out = new ArrayList<>(List.of(WELCOME, TOC));
        for (Section s : sections()) out.addAll(s.pages());
        return out;
    }

    public static String titleKey(int n) {
        return n == TOC ? "mmmo.guide.toc" : "guide.mmmo.page" + n + ".title";
    }

    public static String bodyKey(int n) {
        return "guide.mmmo.page" + n + ".body";
    }

    public static String sectionKey(Section s) {
        return "guide.mmmo.section." + s.id();
    }
}
