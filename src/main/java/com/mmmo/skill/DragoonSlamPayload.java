package com.mmmo.skill;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 竜翼の人 → サーバー: 二段ジャンプの後の空中で攻撃を押した(skill/DragoonWing)。判定はサーバー(slamReady)。形を変えたら ModNetwork.VERSION を上げる。
 * Epic Fight は落ちている間(FALL)の通常攻撃を手元で止めて送らないので、押したことをこちらで送る。
 */
public record DragoonSlamPayload() implements CustomPacketPayload {

    public static final Type<DragoonSlamPayload> TYPE = new Type<>(Mmmo.id("dragoon_slam"));

    public static final StreamCodec<ByteBuf, DragoonSlamPayload> CODEC = StreamCodec.unit(new DragoonSlamPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
