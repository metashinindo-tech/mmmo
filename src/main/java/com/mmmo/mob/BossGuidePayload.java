package com.mmmo.mob;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * サーバー → 戦っている人: ボスの戦いの案内(依頼者の指示 2026-12-08「戦闘は初見でもわかりやすいように案内して」)。
 * id の文(mmmo.guide.&lt;id&gt; と mmmo.guide.&lt;id&gt;.body)を画面の左に少しの間出す(client/ui/hud/BossGuideHud)。形を変えたら ModNetwork.VERSION を上げる。
 */
public record BossGuidePayload(String id) implements CustomPacketPayload {

    public static final Type<BossGuidePayload> TYPE = new Type<>(Mmmo.id("boss_guide"));

    public static final StreamCodec<ByteBuf, BossGuidePayload> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, BossGuidePayload::id, BossGuidePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
