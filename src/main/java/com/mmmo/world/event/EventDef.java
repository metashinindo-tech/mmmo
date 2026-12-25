package com.mmmo.world.event;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * 情勢イベントの定義(data/mmmo/rpg/events/&lt;名前&gt;.json。依頼者の決定 2026-11-14: 襲撃・異変・恵み。時間で乱数に起きる、襲撃だけ頻度が低い。
 * 仕組みは全地域共通、中身は序章とエルダだけ)。名前は event.mmmo.&lt;名前&gt;。
 *
 * @param type     raid(襲撃: 町へ波で敵が来る)・anomaly(異変: 狩場に強い敵)・blessing(恵み: 経験値・落とし物・採集が増える)・caravan(隊商)・blizzard(吹雪)・parade(百鬼夜行)。後の 3 つは FieldEvents)・harvest(刈り入れ)・dash(早駆け)・seek(かくれんぼ)・mushroom(茸狩り。この 4 つは FieldFairs
 * @param x        場所(襲撃 = 町の真ん中、異変 = 狩場、恵み = 地域の真ん中)
 * @param radius   広さ(襲撃は町の半径、恵みは効く範囲。起こすのはこの中か近くにプレイヤーが居る時だけ)
 * @param perDay   ゲーム内 1 日あたりの起きる回数の目安
 * @param duration 長さ(tick)
 * @param waves    襲撃の波(波ごとの敵)。異変は 1 つ目の波の敵が強くなって出る
 * @param path     隊商と百鬼夜行の歩く道(始めから終わり)、吹雪の真ん中と焚き火の場所。足元の座標
 * @param level    報酬のレベル(敵の出ない出来事。0 = 出る敵の一番高いレベル)
 * @param exp      恵みの経験値の倍率(drop・gather も同じ)
 */
public record EventDef(String type, int x, int z, int radius, float perDay, int duration, List<List<Spawn>> waves, List<net.minecraft.core.BlockPos> path, float exp, float drop, float gather, int level) {

    public EventDef(String type, int x, int z, int radius, float perDay, int duration, List<List<Spawn>> waves, List<net.minecraft.core.BlockPos> path, float exp, float drop, float gather) {
        this(type, x, z, radius, perDay, duration, waves, path, exp, drop, gather, 0);
    }


    public static final String RAID = "raid", ANOMALY = "anomaly", BLESSING = "blessing", CARAVAN = "caravan", BLIZZARD = "blizzard", PARADE = "parade",
            HARVEST = "harvest", DASH = "dash", SEEK = "seek", MUSHROOM = "mushroom";

    private static final java.util.Set<String> FIELDS = java.util.Set.of(CARAVAN, BLIZZARD, PARADE, HARVEST, DASH, SEEK, MUSHROOM);

    /** 中身が FieldEvents にある出来事か。 */
    public boolean field() {
        return FIELDS.contains(type);
    }

    /** 出す敵(level = 強さ。異変は WorldEvents が上乗せする)。 */
    public record Spawn(ResourceLocation mob, int count, int level) {
        public static final Codec<Spawn> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("mob").forGetter(Spawn::mob),
                Codec.intRange(1, 30).optionalFieldOf("count", 1).forGetter(Spawn::count),
                Codec.intRange(1, 100).fieldOf("level").forGetter(Spawn::level)
        ).apply(i, Spawn::new));
    }

    public static final Codec<EventDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("type").forGetter(EventDef::type),
            Codec.INT.fieldOf("x").forGetter(EventDef::x),
            Codec.INT.fieldOf("z").forGetter(EventDef::z),
            Codec.intRange(4, 2000).fieldOf("radius").forGetter(EventDef::radius),
            Codec.floatRange(0F, 24F).fieldOf("per_day").forGetter(EventDef::perDay),
            Codec.intRange(200, 72000).fieldOf("duration").forGetter(EventDef::duration),
            Spawn.CODEC.listOf().listOf().optionalFieldOf("waves", List.of()).forGetter(EventDef::waves),
            net.minecraft.core.BlockPos.CODEC.listOf().optionalFieldOf("path", List.of()).forGetter(EventDef::path),
            Codec.floatRange(1F, 5F).optionalFieldOf("exp", 1F).forGetter(EventDef::exp),
            Codec.floatRange(1F, 5F).optionalFieldOf("drop", 1F).forGetter(EventDef::drop),
            Codec.floatRange(1F, 5F).optionalFieldOf("gather", 1F).forGetter(EventDef::gather),
            Codec.intRange(0, 100).optionalFieldOf("level", 0).forGetter(EventDef::level)
    ).apply(i, EventDef::new));
}
