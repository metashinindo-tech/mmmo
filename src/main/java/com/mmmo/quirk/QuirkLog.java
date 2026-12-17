package com.mmmo.quirk;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 奇行スキルの記録(添付データ mmmo:quirks。死んでも残る)。形を変える時は VERSION を上げる。
 *
 * @param counts  奇行スキルごとの行動の数(覚えたら増やさない)
 * @param learned 覚えた奇行スキル(覚えた順)
 */
public record QuirkLog(int version, Map<String, Long> counts, List<String> learned) {

    public static final int VERSION = 1;
    public static final QuirkLog NEW = new QuirkLog(VERSION, Map.of(), List.of());

    public static final Codec<QuirkLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(QuirkLog::version),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("counts", Map.of()).forGetter(QuirkLog::counts),
            Codec.STRING.listOf().optionalFieldOf("learned", List.of()).forGetter(QuirkLog::learned)
    ).apply(i, (v, c, l) -> new QuirkLog(VERSION, Map.copyOf(c), List.copyOf(l))));

    public long count(String id) {
        return counts.getOrDefault(id, 0L);
    }

    public boolean has(String id) {
        return learned.contains(id);
    }

    public QuirkLog plus(String id, long n) {
        Map<String, Long> c = new HashMap<>(counts);
        c.put(id, Math.max(0, count(id) + n));
        return new QuirkLog(VERSION, Map.copyOf(c), learned);
    }

    /** 消した奇行スキルを記録から外す。 */
    public QuirkLog without(String id) {
        Map<String, Long> c = new HashMap<>(counts);
        c.remove(id);
        List<String> l = new ArrayList<>(learned);
        l.remove(id);
        return new QuirkLog(VERSION, Map.copyOf(c), List.copyOf(l));
    }

    public QuirkLog learn(String id) {
        List<String> l = new ArrayList<>(learned);
        if (!l.contains(id)) l.add(id);
        return new QuirkLog(VERSION, counts, List.copyOf(l));
    }
}
