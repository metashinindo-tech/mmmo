package com.mmmo.craft.forge;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/**
 * 鍛冶のミニゲームを始める(サーバー → クライアント)。種と条件から、クライアントとサーバーで同じゲームを作る(ForgeGame)。形を変えたら ModNetwork.VERSION を上げる。
 *
 * @param session 鍛冶の回の番号(終える時に返す)
 * @param seed    ゲームの種
 * @param kind    ForgeGame.METAL / WOOD
 * @param cells   マスの数
 * @param star    主の素材の★
 * @param skill   鍛冶の熟練
 * @param diff    難しさ 0〜4(作る物の主の素材のレベル。2026-12-18)
 * @param item    作る物(見込み。絵と名前だけに使う)
 */
public record ForgeStartPayload(int session, long seed, int kind, int cells, int star, int skill, int diff, ItemStack item) implements CustomPacketPayload {

    public static final Type<ForgeStartPayload> TYPE = new Type<>(Mmmo.id("forge_start"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ForgeStartPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeVarInt(p.session);
        buf.writeLong(p.seed);
        buf.writeByte(p.kind);
        buf.writeByte(p.cells);
        buf.writeByte(p.star);
        buf.writeVarInt(p.skill);
        buf.writeByte(p.diff);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.item);
    }, buf -> new ForgeStartPayload(buf.readVarInt(), buf.readLong(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readVarInt(), buf.readByte(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));

    public ForgeGame.Setup setup() {
        return new ForgeGame.Setup(seed, kind, cells, star, skill, diff);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
