package com.mmmo.mob.fx;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * サーバー → 近くの人: 攻撃の予兆の赤いエリア(client/fx/TelegraphFx)。ticks の間に埋まり切り、埋まった時が発動。
 * ticks が 0 以下なら、その持ち主の予兆を全部消す(技が止められた時)。形を変えたら ModNetwork.VERSION を上げる。
 *
 * @param owner   出した実体の ID
 * @param elapsed 0 以上 = 動く印(Moves.markerTrack。同じ持ち主の前の動く印を置き換え、elapsed tick 進んだ所から埋める)。-1 = ふつうの予兆
 */
public record TelegraphPayload(int owner, Area area, int ticks, int elapsed) implements CustomPacketPayload {

    public TelegraphPayload(int owner, Area area, int ticks) {
        this(owner, area, ticks, -1);
    }

    public static final Type<TelegraphPayload> TYPE = new Type<>(Mmmo.id("telegraph"));

    private static final Area NONE = new Area(Area.Shape.CIRCLE, 0, 0, 0, 0F, 0F, 0F);

    public static TelegraphPayload clear(int owner) {
        return new TelegraphPayload(owner, NONE, 0);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, TelegraphPayload> CODEC = new StreamCodec<>() {
        @Override
        public TelegraphPayload decode(RegistryFriendlyByteBuf buf) {
            int owner = buf.readInt(), ticks = buf.readShort(), elapsed = buf.readShort();
            Area area = new Area(Area.Shape.byOrdinal(buf.readByte()), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readFloat());
            return new TelegraphPayload(owner, area, ticks, elapsed);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, TelegraphPayload p) {
            buf.writeInt(p.owner);
            buf.writeShort(p.ticks);
            buf.writeShort(p.elapsed);
            buf.writeByte(p.area.shape().ordinal());
            buf.writeDouble(p.area.x());
            buf.writeDouble(p.area.y());
            buf.writeDouble(p.area.z());
            buf.writeFloat(p.area.yaw());
            buf.writeFloat(p.area.a());
            buf.writeFloat(p.area.b());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
