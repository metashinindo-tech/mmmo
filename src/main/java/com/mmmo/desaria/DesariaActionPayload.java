package com.mmmo.desaria;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** デザリアの合図(クライアント → サーバー)。判定はサーバー(Desarias.act)。WISH = 願いの番号(Wish の並び)、NAME = text が名前、EVOLVE = 候補の番号、ARMS = 顕現の出し入れ(武器・鎧)、FORM = 型の番号(Form の並び)。 */
public record DesariaActionPayload(int kind, int index, String text) implements CustomPacketPayload {

    public static final int WISH = 0, NAME = 1, EVOLVE = 2, ARMS = 3, FORM = 4, MORPH_ATTACK = 5, SEAT = 6;   // ARMS = Q(index = 押した長さ)、SEAT = 今の胸の防具へ宿る(2026-11-19)
    /** FORM の index のうち、召喚型の上級の道(この数 + 道の番号)。 */
    public static final int BRANCH_BASE = 200;
    /** EVOLVE の index = 候補の番号 + TRIGGER_STEP × (溜まる条件の番号 + 1)(番号は Breaks.TRIGGERS の並び。0 = そのまま。2026-11-24)。 */
    public static final int TRIGGER_STEP = 16;
    /** 名前の長さの上限(通信の備え。実際の上限は基準表)。 */
    public static final int MAX_TEXT = 64;

    public static final Type<DesariaActionPayload> TYPE = new Type<>(Mmmo.id("desaria_action"));
    public static final StreamCodec<FriendlyByteBuf, DesariaActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DesariaActionPayload::kind,
            ByteBufCodecs.VAR_INT, DesariaActionPayload::index,
            ByteBufCodecs.stringUtf8(MAX_TEXT), DesariaActionPayload::text,
            DesariaActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
