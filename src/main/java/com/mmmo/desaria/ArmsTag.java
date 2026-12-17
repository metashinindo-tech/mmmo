package com.mmmo.desaria;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.FriendlyByteBuf;

/**
 * デザリアが宿っている印(データコンポーネント mmmo:desaria_arms。依頼者の決定 2026-11-19: デザリアは物として出さず、落とし物や製作の装備に宿る)。
 * 武器 = Q を押した時に持っている武器へ、効果の間だけ宿る(until = 抜ける時刻)。防具 = 胸の防具に宿り続ける(until = 0)。
 * 持ち主でない人の手にある物・今の世代でない物・時刻を過ぎた物は、印だけが外れる(装備は残る。Desarias.checkInventory)。
 * until が無い物(-1)は作り直しの前の「デザリアの武器」(呼び出した武器そのもの)で、持ち物から消える。
 *
 * @param owner 持ち主
 * @param gen   世代(DesariaData.Arms.gen。宿るたびに 1 つ進む)
 * @param wish  宿った時の願い(杖の見た目を決める。DesariaLooks.STAFF_BY_WISH。古い物は "")
 * @param until 抜ける時刻(gameTime)。0 = 抜けない(防具)、-1 = 作り直しの前の物
 * @param look  武器の見た目の番号(DesariaArmsLooks が持ち主ごとに被らないよう割り当てた物。-1 = 前の形: 持ち主から決める)
 */
public record ArmsTag(UUID owner, int gen, String wish, long until, int look) {
    public static final long LEGACY = -1L, STAY = 0L;
    public static final Codec<ArmsTag> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("owner").forGetter(ArmsTag::owner),
            Codec.INT.fieldOf("gen").forGetter(ArmsTag::gen),
            Codec.STRING.optionalFieldOf("wish", "").forGetter(ArmsTag::wish),
            Codec.LONG.optionalFieldOf("until", LEGACY).forGetter(ArmsTag::until),
            Codec.INT.optionalFieldOf("look", -1).forGetter(ArmsTag::look)
    ).apply(i, ArmsTag::new));
    public static final StreamCodec<FriendlyByteBuf, ArmsTag> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ArmsTag::owner, ByteBufCodecs.VAR_INT, ArmsTag::gen, ByteBufCodecs.STRING_UTF8, ArmsTag::wish, ByteBufCodecs.VAR_LONG, ArmsTag::until,
            ByteBufCodecs.VAR_INT, ArmsTag::look, ArmsTag::new);

    /** 見た目の番号の無い印(防具など)。 */
    public ArmsTag(UUID owner, int gen, String wish, long until) {
        this(owner, gen, wish, until, -1);
    }

    public boolean legacy() {
        return until < 0;
    }
}
