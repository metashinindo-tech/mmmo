package com.mmmo.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 探索の記録(添付データ mmmo:explore。死んでも残る)。形を変える時は VERSION を上げる。
 *
 * @param found     見つけた発見地点(見つけた順)
 * @param loot      洞窟の宝を最後に取った時(地上の世界の時刻)
 * @param completed 発見地点を全部見つけた報酬を受け取った地域
 */
public record ExploreLog(int version, List<String> found, Map<String, Long> loot, List<String> completed) {

    public static final int VERSION = 1;
    public static final ExploreLog NEW = new ExploreLog(VERSION, List.of(), Map.of(), List.of());

    public static final Codec<ExploreLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(ExploreLog::version),
            Codec.STRING.listOf().optionalFieldOf("found", List.of()).forGetter(ExploreLog::found),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("loot", Map.of()).forGetter(ExploreLog::loot),
            Codec.STRING.listOf().optionalFieldOf("completed", List.of()).forGetter(ExploreLog::completed)
    ).apply(i, (v, found, loot, done) -> new ExploreLog(VERSION, List.copyOf(found), Map.copyOf(loot), List.copyOf(done))));

    public boolean has(String id) {
        return found.contains(id);
    }

    public ExploreLog withFound(String id) {
        if (has(id)) return this;
        List<String> next = new ArrayList<>(found);
        next.add(id);
        return new ExploreLog(VERSION, List.copyOf(next), loot, completed);
    }

    public ExploreLog withLoot(String cave, long time) {
        Map<String, Long> next = new HashMap<>(loot);
        next.put(cave, time);
        return new ExploreLog(VERSION, found, Map.copyOf(next), completed);
    }

    public ExploreLog withCompleted(String region) {
        if (completed.contains(region)) return this;
        List<String> next = new ArrayList<>(completed);
        next.add(region);
        return new ExploreLog(VERSION, found, loot, List.copyOf(next));
    }

    /** その地域で見つけた数。 */
    public int foundIn(String region) {
        int n = 0;
        for (String id : found) {
            Discoveries.Point p = Discoveries.of(id);
            if (p != null && p.region().equals(region)) n++;
        }
        return n;
    }
}
