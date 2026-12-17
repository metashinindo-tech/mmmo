package com.mmmo.mount;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 自分の馬の記録(添付データ mmmo:mount。死んでも残る)。馬の実体は保存せず、笛で呼ぶたびにこの記録から作る。形を変える時は VERSION を上げる。
 *
 * @param owned      馬を持っているか(貸し馬屋の笛を初めて吹いた時に true)
 * @param coat       毛色(Mounts.COATS の名前)
 * @param points     育ちの点(乗った距離と世話。レベルは Mounts.levelOf)
 * @param distance   点に換えていない乗った距離(ブロック)
 * @param fedDay     最後に餌で育った日(ゲーム内の日。1 日 1 回)
 * @param brushedDay 最後に毛並みを整えて育った日
 */
public record MountData(int version, boolean owned, String coat, int points, double distance, long fedDay, long brushedDay) {

    public static final int VERSION = 1;
    public static final MountData NEW = new MountData(VERSION, false, "", 0, 0, -1, -1);

    public static final Codec<MountData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(MountData::version),
            Codec.BOOL.optionalFieldOf("owned", false).forGetter(MountData::owned),
            Codec.STRING.optionalFieldOf("coat", "").forGetter(MountData::coat),
            Codec.INT.optionalFieldOf("points", 0).forGetter(MountData::points),
            Codec.DOUBLE.optionalFieldOf("distance", 0.0).forGetter(MountData::distance),
            Codec.LONG.optionalFieldOf("fed_day", -1L).forGetter(MountData::fedDay),
            Codec.LONG.optionalFieldOf("brushed_day", -1L).forGetter(MountData::brushedDay)
    ).apply(i, (v, o, c, p, d, f, b) -> new MountData(VERSION, o, c, p, d, f, b)));

    public MountData adopted(String c) {
        return new MountData(VERSION, true, c, points, distance, fedDay, brushedDay);
    }

    public MountData withPoints(int p, double d) {
        return new MountData(VERSION, owned, coat, p, d, fedDay, brushedDay);
    }

    public MountData withFed(long day) {
        return new MountData(VERSION, owned, coat, points, distance, day, brushedDay);
    }

    public MountData withBrushed(long day) {
        return new MountData(VERSION, owned, coat, points, distance, fedDay, day);
    }
}
