package com.mmmo.combat.hit;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * サーバー → 近くの人: 打撃が当たった。クライアントは閃光・輪・火花・音・ヒットストップ・カメラの揺れを出す(client/fx/HitFxClient)。
 * 定義(HitFeelDef)の値をそのまま運ぶ。クライアントはサーバーのデータパックを持たないため。形を変えたら ModNetwork.VERSION を上げる。
 *
 * @param attacker 攻撃した実体の ID(いなければ -1)
 * @param target   受けた実体の ID
 * @param color    粒子の色(0xRRGGBB。属性の色)
 * @param combo    プレイヤーの通常攻撃(ヒットストップを短くする)
 */
public record HitFxPayload(double x, double y, double z, int attacker, int target, HitGrade grade, int color, HitFeelDef def, boolean combo) implements CustomPacketPayload {

    public HitFxPayload(double x, double y, double z, int attacker, int target, HitGrade grade, int color, HitFeelDef def) {
        this(x, y, z, attacker, target, grade, color, def, false);
    }

    public static final Type<HitFxPayload> TYPE = new Type<>(Mmmo.id("hit_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, HitFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public HitFxPayload decode(RegistryFriendlyByteBuf buf) {
            double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
            int attacker = buf.readInt(), target = buf.readInt();
            HitGrade grade = HitGrade.byOrdinal(buf.readByte());
            int color = buf.readInt();
            HitFeelDef def = new HitFeelDef(ByteBufCodecs.VAR_INT.decode(buf), buf.readFloat(), ByteBufCodecs.VAR_INT.decode(buf),
                    buf.readFloat(), buf.readFloat(), ByteBufCodecs.VAR_INT.decode(buf), buf.readFloat(), buf.readFloat());
            return new HitFxPayload(x, y, z, attacker, target, grade, color, def, buf.readBoolean());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, HitFxPayload p) {
            buf.writeDouble(p.x);
            buf.writeDouble(p.y);
            buf.writeDouble(p.z);
            buf.writeInt(p.attacker);
            buf.writeInt(p.target);
            buf.writeByte(p.grade.ordinal());
            buf.writeInt(p.color);
            ByteBufCodecs.VAR_INT.encode(buf, p.def.stopTicks());
            buf.writeFloat(p.def.shake());
            ByteBufCodecs.VAR_INT.encode(buf, p.def.shakeTicks());
            buf.writeFloat(p.def.flash());
            buf.writeFloat(p.def.ring());
            ByteBufCodecs.VAR_INT.encode(buf, p.def.sparks());
            buf.writeFloat(p.def.volume());
            buf.writeFloat(p.def.pitch());
            buf.writeBoolean(p.combo);
        }
    };

    public Vec3 pos() {
        return new Vec3(x, y, z);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
