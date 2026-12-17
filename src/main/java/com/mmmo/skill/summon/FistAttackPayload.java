package com.mmmo.skill.summon;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 巨き拳の攻撃の合図(拳が出ている間の左クリック。クライアント → サーバー)。判定はサーバー(GiantFists.attack)。
 * yaw = 狙う向き(度。三人称は照準の先、ほかは見ている向き)。体の向きは変えずに、拳だけがこの向きへ打つ
 * (2026-11-26: 照準へ体を合わせると Epic Fight の三人称が次の tick で体を戻し、殴るたびに向きが回っていた)。
 * rapid = 左長押しの連打(2026-11-27。押した時は false、押し続けている間は RAPID_EVERY tick ごとに true)。
 */
public record FistAttackPayload(float yaw, boolean rapid) implements CustomPacketPayload {

    public static final Type<FistAttackPayload> TYPE = new Type<>(Mmmo.id("fist_attack"));
    public static final StreamCodec<ByteBuf, FistAttackPayload> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, FistAttackPayload::yaw, ByteBufCodecs.BOOL, FistAttackPayload::rapid, FistAttackPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
