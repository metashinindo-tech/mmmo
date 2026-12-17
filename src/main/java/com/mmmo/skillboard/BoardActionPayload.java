package com.mmmo.skillboard;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** スキルボードのマスを取る(本人 → サーバー。判定はサーバー)。node が空なら今の盤を送り返すだけ(画面を開いた時)。 */
public record BoardActionPayload(String node) implements CustomPacketPayload {

    public static final Type<BoardActionPayload> TYPE = new Type<>(Mmmo.id("board_action"));
    public static final StreamCodec<FriendlyByteBuf, BoardActionPayload> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeUtf(p.node(), 40), buf -> new BoardActionPayload(buf.readUtf(40)));   // 40: 「マス|獣」(2026-12-08)

    public static void handle(BoardActionPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer p)) return;
            if (payload.node().isEmpty()) {
                SkillBoard.ensure(p);
                SkillBoard.sync(p);
                return;
            }
            SkillBoard.Result r = SkillBoard.take(p, payload.node());
            if (r != SkillBoard.Result.OK) {
                p.displayClientMessage(Component.translatable("board.mmmo.result." + r.name().toLowerCase(java.util.Locale.ROOT)), true);
                SkillBoard.sync(p);
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
