package com.mmmo.fishing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 釣りの記録(添付データ mmmo:fishing。死んでも残る)。採集の 5 つ目(依頼者の決定 2026-11-17)。形を変える時は VERSION を上げる。
 *
 * @param exp    釣りの経験の合計(レベルは式で出す)
 * @param caught 釣ったことのある魚(アイテムの名前。tide:carp など)
 * @param best   魚ごとの一番大きな長さ(mm。Tide の tide:fish_length から)
 */
public record FishLog(int version, int exp, Set<String> caught, Map<String, Integer> best) {

    public static final int VERSION = 1;
    public static final FishLog NEW = new FishLog(VERSION, 0, Set.of(), Map.of());

    /** レベルの上限。 */
    public static final int MAX_LEVEL = 50;
    /** レベル L から L+1 への必要な経験 = NEED_BASE + NEED_STEP × L(私の判断の初期値)。 */
    public static final int NEED_BASE = 10, NEED_STEP = 5;

    public static final Codec<FishLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(FishLog::version),
            Codec.INT.optionalFieldOf("exp", 0).forGetter(FishLog::exp),
            Codec.STRING.listOf().xmap(l -> (Set<String>) Set.copyOf(l), s -> List.copyOf(new TreeSet<>(s)))
                    .optionalFieldOf("caught", Set.of()).forGetter(FishLog::caught),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("best", Map.of()).forGetter(FishLog::best)
    ).apply(i, (v, exp, c, b) -> new FishLog(VERSION, exp, c, Map.copyOf(b))));

    /** レベル L から L+1 への必要な経験。 */
    public static int need(int level) {
        return NEED_BASE + NEED_STEP * level;
    }

    /** 経験の合計からレベル(1 〜 MAX_LEVEL)。 */
    public static int levelOf(int exp) {
        int level = 1;
        while (level < MAX_LEVEL && exp >= need(level)) {
            exp -= need(level);
            level++;
        }
        return level;
    }

    public int level() {
        return levelOf(exp);
    }

    /** 次のレベルまでの経験(上限なら 0)。 */
    public int toNext() {
        int e = exp, level = 1;
        while (level < MAX_LEVEL && e >= need(level)) {
            e -= need(level);
            level++;
        }
        return level >= MAX_LEVEL ? 0 : need(level) - e;
    }

    public boolean has(String fish) {
        return caught.contains(fish);
    }

    public FishLog gain(int amount) {
        return new FishLog(VERSION, exp + Math.max(0, amount), caught, best);
    }

    /** 釣った魚を足す(長さ mm。0 以下なら長さは記録しない)。 */
    public FishLog caught(String fish, int lengthMm) {
        Set<String> c = new HashSet<>(caught);
        c.add(fish);
        Map<String, Integer> b = new HashMap<>(best);
        if (lengthMm > 0 && lengthMm > b.getOrDefault(fish, 0)) b.put(fish, lengthMm);
        return new FishLog(VERSION, exp, Set.copyOf(c), Map.copyOf(b));
    }
}
