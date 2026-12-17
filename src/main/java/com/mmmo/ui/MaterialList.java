package com.mmmo.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 素材倉庫の一覧の並べ替え・絞り込み・名前探し(純関数。サーバーでもテストできる。画面は client/ui/BankScreen)。
 * 絞り込みの鍵: "" = 全部、"role:<役目>" = 主の素材・補助・触媒、"effect:<効き目>" = 追加効果か薬と料理の効き目。
 */
public final class MaterialList {

    public enum Sort { NAME, COUNT, TIER }

    /** 1 行(name = 画面に出す名前。名前で探す・並べる)。 */
    public record Row(String item, int tier, long count, String role, String effect, String name) {}

    private MaterialList() {}

    /** 絞り込みの鍵の候補(全部 → 役目 → 効き目。並びは役目の順、効き目は出てきた順)。 */
    public static List<String> filters(List<Row> rows) {
        Set<String> out = new LinkedHashSet<>();
        out.add("");
        for (String role : List.of("main", "supplement", "catalyst")) if (rows.stream().anyMatch(r -> r.role().equals(role))) out.add("role:" + role);
        for (Row r : rows) if (!r.effect().isEmpty()) out.add("effect:" + r.effect());
        return new ArrayList<>(out);
    }

    public static boolean matches(Row r, String query, String filter) {
        if (filter.startsWith("role:") && !r.role().equals(filter.substring(5))) return false;
        if (filter.startsWith("effect:") && !r.effect().equals(filter.substring(7))) return false;
        String q = query.trim().toLowerCase(Locale.ROOT);
        return q.isEmpty() || r.name().toLowerCase(Locale.ROOT).contains(q) || r.item().toLowerCase(Locale.ROOT).contains(q);
    }

    /** 絞り込んで並べた一覧。同じ順の時は名前 → ★の順。 */
    public static List<Row> view(List<Row> rows, String query, String filter, Sort sort) {
        Comparator<Row> byName = Comparator.comparing(Row::name).thenComparingInt(Row::tier);
        Comparator<Row> c = switch (sort) {
            case NAME -> byName;
            case COUNT -> Comparator.comparingLong(Row::count).reversed().thenComparing(byName);
            case TIER -> Comparator.comparingInt(Row::tier).reversed().thenComparing(byName);
        };
        List<Row> out = new ArrayList<>();
        for (Row r : rows) if (matches(r, query, filter)) out.add(r);
        out.sort(c);
        return out;
    }
}
