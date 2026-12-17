package com.mmmo.skill;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * クライアント → サーバー: スキル編集の合図(SkillLoadout.EQUIP・CLEAR・FORGET)。判定は SkillLoadout.act。
 *
 * @param slot 空いた枠の番号(0 = 最初の空いた枠)
 */
public record SkillEditPayload(int kind, String skill, int slot) implements CustomPacketPayload {

    public static final Type<SkillEditPayload> TYPE = new Type<>(Mmmo.id("skill_edit"));
    public static final StreamCodec<FriendlyByteBuf, SkillEditPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SkillEditPayload::kind, ByteBufCodecs.stringUtf8(64), SkillEditPayload::skill, ByteBufCodecs.VAR_INT, SkillEditPayload::slot,
            SkillEditPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
