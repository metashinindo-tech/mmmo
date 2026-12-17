package com.mmmo.world;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * サーバー → レイドの参加者: レイドのボスの登場演出(client/ui/hud/RaidIntroHud。依頼者の指示 2026-11-24「動画のボスの登場演出のように」)。
 * 題名の帯(ボスの名前と一言)の後に、少しの間ボスの顔へカメラを寄せる。形を変えたら ModNetwork.VERSION を上げる。
 *
 * @param boss ボスの実体の ID
 * @param site レイドの場所の名前(= ボスの種類。一言の文 mmmo.raid.intro.&lt;site&gt;)
 */
public record RaidIntroPayload(int boss, String site) implements CustomPacketPayload {

    public static final Type<RaidIntroPayload> TYPE = new Type<>(Mmmo.id("raid_intro"));

    public static final StreamCodec<ByteBuf, RaidIntroPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RaidIntroPayload::boss, ByteBufCodecs.STRING_UTF8, RaidIntroPayload::site, RaidIntroPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
