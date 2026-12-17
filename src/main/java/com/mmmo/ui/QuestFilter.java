package com.mmmo.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 依頼の頁の検索・絞り込み・並べ替え(依頼者の指示 2026-11-25: UI 理論書の便利機能)。純関数(サーバーの GameTest で確かめる)。
 * 群(進行中・受けられる・まだ受けられない・終えた)の並びは変えず、群の中だけを並べ替える。
 */
public final class QuestFilter {

    /** 依頼の群。 */
    public enum Group { ACTIVE, OFFER, LOCKED, DONE }

    /** 絞り込み(ALL = 全部)。 */
    public enum Show {
        ALL, ACTIVE, OFFER, LOCKED, DONE;

        public boolean shows(Group g) {
            return this == ALL || name().equals(g.name());
        }

        public Show next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /** 並べ替え(DEFAULT = 今までの並び。レベルが無い依頼(進行中・終えた)は名前で並ぶ)。 */
    public enum Sort {
        DEFAULT, LEVEL, NAME;

        public Sort next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /** 1 件(level = 0 は分からない。words = 探す文字の対象: 依頼の名前・頼んだ人の名前)。 */
    public record Entry(Group group, String id, String title, int level, String words) {}

    private QuestFilter() {}

    /** 探す文字に当たるか(大文字小文字を区別しない。空白で区切った言葉が全部入っていれば当たり)。 */
    public static boolean matches(Entry e, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return true;
        String hay = (e.title() + " " + e.words()).toLowerCase(Locale.ROOT);
        for (String w : q.split("\\s+")) if (!hay.contains(w)) return false;
        return true;
    }

    /** 絞って並べた物(群の中だけを並べ替える。DEFAULT は元の並びのまま)。 */
    public static List<Entry> apply(List<Entry> in, String query, Show show, Sort sort) {
        List<Entry> out = new ArrayList<>();
        for (Group g : Group.values()) {
            if (!show.shows(g)) continue;
            List<Entry> part = new ArrayList<>();
            for (Entry e : in) if (e.group() == g && matches(e, query)) part.add(e);
            if (sort == Sort.NAME || sort == Sort.LEVEL && (g == Group.ACTIVE || g == Group.DONE))
                part.sort(Comparator.comparing(Entry::title).thenComparing(Entry::id));
            else if (sort == Sort.LEVEL)
                part.sort(Comparator.comparingInt(Entry::level).thenComparing(Entry::title).thenComparing(Entry::id));
            out.addAll(part);
        }
        return out;
    }
}
