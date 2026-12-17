package com.mmmo.world;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 砦と攻城戦の合図(クライアント → サーバー。判定は Sieges.act)。
 *
 * @param kind OPEN(砦の画面を開く)/ DECLARE(arg の砦に攻城戦を申し込む)/ DEFEND(arg の自分の砦で防衛戦を始める。2026-11-25)
 */
public record SiegeActionPayload(int kind, String arg) implements CustomPacketPayload {

    /** HIRE = arg の敵を傭兵として雇う(world/SiegeUnits。2026-12-09)。 */
    public static final int OPEN = 0, DECLARE = 1, DEFEND = 4, HIRE = 5;

    public static final Type<SiegeActionPayload> TYPE = new Type<>(Mmmo.id("siege_action"));

    public static final StreamCodec<FriendlyByteBuf, SiegeActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SiegeActionPayload::kind,
            ByteBufCodecs.stringUtf8(64), SiegeActionPayload::arg,
            SiegeActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
