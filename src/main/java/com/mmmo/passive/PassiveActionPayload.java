package com.mmmo.passive;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** パッシブを付ける・外す(本人 → サーバー。判定はサーバー)。 */
public record PassiveActionPayload(String id) implements CustomPacketPayload {

    public static final Type<PassiveActionPayload> TYPE = new Type<>(Mmmo.id("passive_action"));
    public static final StreamCodec<FriendlyByteBuf, PassiveActionPayload> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeUtf(p.id(), 64), buf -> new PassiveActionPayload(buf.readUtf(64)));

    public static void handle(PassiveActionPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer p)) return;
            Passives.Result r = Passives.toggle(p, payload.id());
            if (r == Passives.Result.FULL) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.passive.full"), true);
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
