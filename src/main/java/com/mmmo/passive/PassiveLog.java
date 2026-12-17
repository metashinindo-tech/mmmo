package com.mmmo.passive;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 本人のパッシブ(添付データ mmmo:passives)。learned = 覚えた物、equipped = 付けた物(奇行は「quirk:名前」)、counts = 隠れスキルの数。
 */
public record PassiveLog(List<String> learned, List<String> equipped, Map<String, Long> counts) {

    public static final PassiveLog NEW = new PassiveLog(List.of(), List.of(), Map.of());

    public static final Codec<PassiveLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("learned", List.of()).forGetter(PassiveLog::learned),
            Codec.STRING.listOf().optionalFieldOf("equipped", List.of()).forGetter(PassiveLog::equipped),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("counts", Map.of()).forGetter(PassiveLog::counts)
    ).apply(i, PassiveLog::new));

    public boolean has(String id) {
        return learned.contains(id);
    }

    public boolean on(String id) {
        return equipped.contains(id);
    }

    public long count(String key) {
        return counts.getOrDefault(key, 0L);
    }

    public PassiveLog learn(String id) {
        if (has(id)) return this;
        List<String> l = new ArrayList<>(learned);
        l.add(id);
        return new PassiveLog(List.copyOf(l), equipped, counts);
    }

    public PassiveLog equip(String id) {
        if (on(id)) return this;
        List<String> e = new ArrayList<>(equipped);
        e.add(id);
        return new PassiveLog(learned, List.copyOf(e), counts);
    }

    public PassiveLog unequip(String id) {
        List<String> e = new ArrayList<>(equipped);
        e.remove(id);
        return new PassiveLog(learned, List.copyOf(e), counts);
    }

    public PassiveLog add(String key, long n) {
        Map<String, Long> c = new HashMap<>(counts);
        c.merge(key, n, Long::sum);
        return new PassiveLog(learned, equipped, Map.copyOf(c));
    }
}
