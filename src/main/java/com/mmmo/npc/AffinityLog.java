package com.mmmo.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** NPC との親交の記録(添付データ mmmo:affinity。死んでも残る)。形を変える時は VERSION を上げる。 */
public record AffinityLog(int version, Map<String, Entry> npcs) {

    public static final int VERSION = 1;
    public static final AffinityLog NEW = new AffinityLog(VERSION, Map.of());

    /** 頼まれ事(その人の専用の依頼。type = kill・deliver)。 */
    public record Favor(String type, ResourceLocation target, int count, int level, int progress) {
        public static final Codec<Favor> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Favor::type),
                ResourceLocation.CODEC.fieldOf("target").forGetter(Favor::target),
                Codec.INT.fieldOf("count").forGetter(Favor::count),
                Codec.INT.fieldOf("level").forGetter(Favor::level),
                Codec.INT.optionalFieldOf("progress", 0).forGetter(Favor::progress)
        ).apply(i, Favor::new));

        public Favor plus(int n) {
            return new Favor(type, target, count, level, Math.min(count, progress + n));
        }
    }

    /**
     * 1 人ぶん。
     *
     * @param points 好感度
     * @param talked 最後に話して上がった日(ゲーム内の日)
     * @param gifted 最後に贈った日
     * @param asked  最後に頼まれ事を尋ねた日(確率で頼まれるのは 1 日 1 回)
     * @param favor  受けている頼まれ事
     */
    public record Entry(int points, long talked, long gifted, long asked, Optional<Favor> favor) {
        public static final Entry NEW = new Entry(0, -1, -1, -1, Optional.empty());
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("points", 0).forGetter(Entry::points),
                Codec.LONG.optionalFieldOf("talked", -1L).forGetter(Entry::talked),
                Codec.LONG.optionalFieldOf("gifted", -1L).forGetter(Entry::gifted),
                Codec.LONG.optionalFieldOf("asked", -1L).forGetter(Entry::asked),
                Favor.CODEC.optionalFieldOf("favor").forGetter(Entry::favor)
        ).apply(i, Entry::new));

        public Entry withPoints(int p) {
            return new Entry(p, talked, gifted, asked, favor);
        }

        public Entry withTalked(long d) {
            return new Entry(points, d, gifted, asked, favor);
        }

        public Entry withGifted(long d) {
            return new Entry(points, talked, d, asked, favor);
        }

        public Entry withAsked(long d) {
            return new Entry(points, talked, gifted, d, favor);
        }

        public Entry withFavor(Optional<Favor> f) {
            return new Entry(points, talked, gifted, asked, f);
        }
    }

    public static final Codec<AffinityLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(AffinityLog::version),
            Codec.unboundedMap(Codec.STRING, Entry.CODEC).optionalFieldOf("npcs", Map.of()).forGetter(AffinityLog::npcs)
    ).apply(i, (v, n) -> new AffinityLog(VERSION, Map.copyOf(n))));

    public Entry of(String npc) {
        return npcs.getOrDefault(npc, Entry.NEW);
    }

    public AffinityLog with(String npc, Entry e) {
        Map<String, Entry> m = new HashMap<>(npcs);
        m.put(npc, e);
        return new AffinityLog(VERSION, Map.copyOf(m));
    }
}
