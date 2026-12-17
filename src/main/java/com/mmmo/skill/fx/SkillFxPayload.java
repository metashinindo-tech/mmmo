package com.mmmo.skill.fx;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * スキルのエフェクト(サーバー → 近くの人)。size = 半径か長さ(ブロック)、angle = 扇の角度、heavy = 必殺・大技(大きく、画面が揺れる)。
 * owner = 使った人の番号(-1 = 分からない。分かる時は、他の人の演出を縮める: 理論 v2 §12.2。2026-11-23)。
 */
public record SkillFxPayload(SkillFx.Kind kind, double x, double y, double z, float yaw, float size, float angle, int color, boolean heavy, int owner) implements CustomPacketPayload {

    public SkillFxPayload(SkillFx.Kind kind, double x, double y, double z, float yaw, float size, float angle, int color, boolean heavy) {
        this(kind, x, y, z, yaw, size, angle, color, heavy, -1);
    }

    public static final Type<SkillFxPayload> TYPE = new Type<>(Mmmo.id("skill_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SkillFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public SkillFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new SkillFxPayload(SkillFx.Kind.byOrdinal(buf.readByte()), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readInt(), buf.readBoolean(), buf.readVarInt());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SkillFxPayload p) {
            buf.writeByte(p.kind.ordinal());
            buf.writeDouble(p.x);
            buf.writeDouble(p.y);
            buf.writeDouble(p.z);
            buf.writeFloat(p.yaw);
            buf.writeFloat(p.size);
            buf.writeFloat(p.angle);
            buf.writeInt(p.color);
            buf.writeBoolean(p.heavy);
            buf.writeVarInt(p.owner);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
