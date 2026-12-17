package com.mmmo.craft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * 食事の記録(添付データ mmmo:meals。死んでも残る)。形を変える時は VERSION を上げる。
 *
 * @param recent 直近の料理の栄養の群(古い順、最大 Meals.RECENT)
 * @param active 今効いている料理の効き目(CardStat の名前。次の料理で外す)
 */
public record MealLog(int version, List<String> recent, List<String> active) {

    public static final int VERSION = 1;
    public static final MealLog NEW = new MealLog(VERSION, List.of(), List.of());

    public static final Codec<MealLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(MealLog::version),
            Codec.STRING.listOf().optionalFieldOf("recent", List.of()).forGetter(MealLog::recent),
            Codec.STRING.listOf().optionalFieldOf("active", List.of()).forGetter(MealLog::active)
    ).apply(i, (v, r, a) -> new MealLog(VERSION, List.copyOf(r), List.copyOf(a))));

    /** 食べた(群を足し、古い物を落とす。効き目を入れ替える)。 */
    public MealLog eaten(String group, List<String> boons, int keep) {
        List<String> r = new ArrayList<>(recent);
        if (!group.isEmpty()) r.add(group);
        while (r.size() > keep) r.remove(0);
        return new MealLog(VERSION, List.copyOf(r), List.copyOf(boons));
    }

    public int count(String group) {
        int n = 0;
        for (String g : recent) if (g.equals(group)) n++;
        return n;
    }
}
