package com.mmmo.title;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 称号の記録(添付データ mmmo:titles。死んでも残る)。形を変える時は VERSION を上げる。
 *
 * @param counts   数え(Titles.Def の counter ごと)
 * @param earned   手に入れた称号(手に入れた順)
 * @param selected 頭上に出す称号(空 = 出さない)
 */
public record TitleLog(int version, Map<String, Long> counts, List<String> earned, String selected) {

    public static final int VERSION = 1;
    public static final TitleLog NEW = new TitleLog(VERSION, Map.of(), List.of(), "");

    public static final Codec<TitleLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(TitleLog::version),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("counts", Map.of()).forGetter(TitleLog::counts),
            Codec.STRING.listOf().optionalFieldOf("earned", List.of()).forGetter(TitleLog::earned),
            Codec.STRING.optionalFieldOf("selected", "").forGetter(TitleLog::selected)
    ).apply(i, (v, c, e, s) -> new TitleLog(VERSION, Map.copyOf(c), List.copyOf(e), s)));

    public long count(String counter) {
        return counts.getOrDefault(counter, 0L);
    }

    public boolean has(String id) {
        return earned.contains(id);
    }

    public TitleLog plus(String counter, long n) {
        Map<String, Long> c = new HashMap<>(counts);
        c.put(counter, Math.max(0, count(counter) + n));
        return new TitleLog(VERSION, Map.copyOf(c), earned, selected);
    }

    public TitleLog earn(String id) {
        if (has(id)) return this;
        List<String> l = new ArrayList<>(earned);
        l.add(id);
        return new TitleLog(VERSION, counts, List.copyOf(l), selected);
    }

    public TitleLog select(String id) {
        return new TitleLog(VERSION, counts, earned, id);
    }
}
