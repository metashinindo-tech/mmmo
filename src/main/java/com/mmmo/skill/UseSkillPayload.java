package com.mmmo.skill;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** スキルのキーの合図(クライアント → サーバー)。slot: 0〜3 = スキル枠、4 = 必殺技。判定はサーバー(SkillRunner)。 */
public record UseSkillPayload(int slot) implements CustomPacketPayload {

    public static final Type<UseSkillPayload> TYPE = new Type<>(Mmmo.id("use_skill"));
    public static final StreamCodec<FriendlyByteBuf, UseSkillPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, UseSkillPayload::slot, UseSkillPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
