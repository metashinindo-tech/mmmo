package com.mmmo.craft.forge;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 鍛冶のミニゲームの合図(クライアント → サーバー)。判定はサーバー(Forging.act。入力の記録をやり直して点を出す)。
 * kind: FINISH = 終えた(log と end を見る)。AUTO = おまかせ(並)。QUIT = やめた(素材は戻らない)。BACK = 結果を見終えて生産台へ戻る。
 *
 * @param log 入力の記録(ForgeGame.pack。上限 MAX_LOG)
 * @param end 終えた時の時刻(tick)
 */
public record ForgeActionPayload(int session, int kind, List<Integer> log, int end) implements CustomPacketPayload {

    public static final int FINISH = 0, AUTO = 1, QUIT = 2, BACK = 3;
    public static final int MAX_LOG = 4096;

    public static final Type<ForgeActionPayload> TYPE = new Type<>(Mmmo.id("forge_action"));
    public static final StreamCodec<FriendlyByteBuf, ForgeActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ForgeActionPayload::session,
            ByteBufCodecs.VAR_INT, ForgeActionPayload::kind,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_LOG)), ForgeActionPayload::log,
            ByteBufCodecs.VAR_INT, ForgeActionPayload::end,
            ForgeActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
