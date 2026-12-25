package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 死んだ時に失った物と、復活の場所(サーバー → 本人。やられた時の画面 client/ui/menu/DeathPage が出す)。
 * vel = 失った所持金、dropped = 落とした未鑑定の装備の数、where = 復活の場所の種類、place = その場所の文の鍵(分からなければ空)。
 */
public record DeathInfoPayload(long vel, int dropped, int where, String place) implements CustomPacketPayload {

    public static final int UNKNOWN = 0, TOWN = 1, INN = 2, FORT = 3;

    public static final Type<DeathInfoPayload> TYPE = new Type<>(Mmmo.id("death_info"));
    public static final StreamCodec<ByteBuf, DeathInfoPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, DeathInfoPayload::vel, ByteBufCodecs.VAR_INT, DeathInfoPayload::dropped,
            ByteBufCodecs.VAR_INT, DeathInfoPayload::where, ByteBufCodecs.STRING_UTF8, DeathInfoPayload::place, DeathInfoPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 今の復活の場所を調べて作る(DeathPenalty.apply の後に呼ぶ)。 */
    public static DeathInfoPayload of(net.minecraft.server.level.ServerPlayer p, long vel, int dropped) {
        net.minecraft.core.BlockPos at = p.getRespawnPosition();
        if (at == null || p.getRespawnDimension() != com.mmmo.world.ModDimensions.WORLD) return new DeathInfoPayload(vel, dropped, UNKNOWN, "");
        int where = at.equals(com.mmmo.economy.Inn.respawnPos(p)) ? INN : at.equals(com.mmmo.world.Sieges.respawnHome(p)) ? FORT : TOWN;
        String town = com.mmmo.ui.TownEntry.townAt(at.getX(), at.getZ(), null);
        return new DeathInfoPayload(vel, dropped, where, town != null ? "site.mmmo." + town : "region.mmmo." + com.mmmo.world.Continent.regionAt(at.getX(), at.getZ()).id);
    }
}
