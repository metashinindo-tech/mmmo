package com.mmmo.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * 訪れた転移地点の記録(添付データ mmmo:travel。死んでも残る)。形を変える時は VERSION を上げる。
 *
 * @param version 保存した時の形の版
 * @param visited 訪れた転移地点の名前(訪れた順)
 */
public record TravelLog(int version, List<String> visited) {

    public static final int VERSION = 1;
    public static final TravelLog NEW = new TravelLog(VERSION, List.of());

    public static final Codec<TravelLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(TravelLog::version),
            Codec.STRING.listOf().optionalFieldOf("visited", List.of()).forGetter(TravelLog::visited)
    ).apply(i, (version, visited) -> new TravelLog(VERSION, List.copyOf(visited))));

    public boolean has(String id) {
        return visited.contains(id);
    }

    public TravelLog with(String id) {
        if (has(id)) return this;
        List<String> next = new ArrayList<>(visited);
        next.add(id);
        return new TravelLog(VERSION, List.copyOf(next));
    }
}
