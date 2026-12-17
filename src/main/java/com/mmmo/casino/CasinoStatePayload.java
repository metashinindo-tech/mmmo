package com.mmmo.casino;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * カジノの画面の中身(サーバー → クライアント)。
 *
 * @param view      開く頁(Casino.VIEW_EXCHANGE・VIEW_PRIZE)
 * @param coins     持っているコイン
 * @param coinPrice コイン 1 枚のヴェル
 * @param prizes    景品
 */
public record CasinoStatePayload(int view, long coins, int coinPrice, List<Prize> prizes) implements CustomPacketPayload {

    public record Prize(String item, int level, String skill, String target, int coins) {}

    public static final Type<CasinoStatePayload> TYPE = new Type<>(Mmmo.id("casino_state"));

    public static final StreamCodec<FriendlyByteBuf, CasinoStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public CasinoStatePayload decode(FriendlyByteBuf b) {
            int view = b.readVarInt();
            long coins = b.readVarLong();
            int price = b.readVarInt();
            List<Prize> prizes = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) prizes.add(new Prize(b.readUtf(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarInt()));
            return new CasinoStatePayload(view, coins, price, List.copyOf(prizes));
        }

        @Override
        public void encode(FriendlyByteBuf b, CasinoStatePayload p) {
            b.writeVarInt(p.view());
            b.writeVarLong(p.coins());
            b.writeVarInt(p.coinPrice());
            b.writeVarInt(p.prizes().size());
            for (Prize z : p.prizes()) {
                b.writeUtf(z.item());
                b.writeVarInt(z.level());
                b.writeUtf(z.skill());
                b.writeUtf(z.target());
                b.writeVarInt(z.coins());
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
