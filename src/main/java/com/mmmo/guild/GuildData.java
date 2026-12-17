package com.mmmo.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * ギルドの記録(添付データ mmmo:guild。死んでも残る)。形を変える時は VERSION を上げる。
 *
 * @param merit  貢献点の累計(ランクを決める。減らない)
 * @param points 使える貢献点(交換で減る)
 * @param day    done を記した日(ゲーム内の日。日が変われば done は空)
 * @param taken  受けている依頼
 * @param done   今日終えた依頼(Taken.sig)
 */
public record GuildData(int version, long merit, long points, long day, List<Taken> taken, List<String> done) {

    public static final int VERSION = 1;
    public static final GuildData NEW = new GuildData(VERSION, 0, 0, -1, List.of(), List.of());

    /** 受けた依頼(掲示板が入れ替わっても残るよう、中身ごと持つ)。 */
    public record Taken(String board, int index, long day, String type, ResourceLocation target, int count, int level, int rank, int progress, String mob) {
        public static final Codec<Taken> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("board").forGetter(Taken::board),
                Codec.INT.fieldOf("index").forGetter(Taken::index),
                Codec.LONG.fieldOf("day").forGetter(Taken::day),
                Codec.STRING.fieldOf("type").forGetter(Taken::type),
                ResourceLocation.CODEC.fieldOf("target").forGetter(Taken::target),
                Codec.INT.fieldOf("count").forGetter(Taken::count),
                Codec.INT.fieldOf("level").forGetter(Taken::level),
                Codec.INT.fieldOf("rank").forGetter(Taken::rank),
                Codec.INT.optionalFieldOf("progress", 0).forGetter(Taken::progress),
                Codec.STRING.optionalFieldOf("mob", "").forGetter(Taken::mob)
        ).apply(i, Taken::new));

        public String key() {
            return board + ":" + day + ":" + index;
        }

        /** 掲示板の 1 件を見分ける印(ランクが上がって並びが変わっても同じ依頼を指す)。 */
        public String sig() {
            return sig(board, type, target, count);
        }

        public static String sig(String board, String type, ResourceLocation target, int count) {
            return board + ":" + type + ":" + target + ":" + count;
        }

        public Taken withProgress(int p) {
            return new Taken(board, index, day, type, target, count, level, rank, Math.min(count, p), mob);
        }
    }

    public static final Codec<GuildData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(GuildData::version),
            Codec.LONG.optionalFieldOf("merit", 0L).forGetter(GuildData::merit),
            Codec.LONG.optionalFieldOf("points", 0L).forGetter(GuildData::points),
            Codec.LONG.optionalFieldOf("day", -1L).forGetter(GuildData::day),
            Taken.CODEC.listOf().optionalFieldOf("taken", List.of()).forGetter(GuildData::taken),
            Codec.STRING.listOf().optionalFieldOf("done", List.of()).forGetter(GuildData::done)
    ).apply(i, (v, m, p, d, t, dn) -> new GuildData(VERSION, m, p, d, List.copyOf(t), List.copyOf(dn))));

    public int rank() {
        return GuildRank.of(merit);
    }

    /** 日が変わっていれば done を空にした物。 */
    public GuildData onDay(long today) {
        return today == day ? this : new GuildData(VERSION, merit, points, today, taken, List.of());
    }

    public GuildData withTaken(List<Taken> t) {
        return new GuildData(VERSION, merit, points, day, List.copyOf(t), done);
    }

    public GuildData finished(Taken t, int gain) {
        List<Taken> rest = new ArrayList<>(taken);
        rest.removeIf(x -> x.key().equals(t.key()));
        List<String> d = new ArrayList<>(done);
        d.add(t.sig());
        return new GuildData(VERSION, merit + gain, points + gain, day, List.copyOf(rest), List.copyOf(d));
    }

    public GuildData spend(long n) {
        return new GuildData(VERSION, merit, points - n, day, taken, done);
    }

    public GuildData withMerit(long m, long p) {
        return new GuildData(VERSION, m, p, day, taken, done);
    }
}
