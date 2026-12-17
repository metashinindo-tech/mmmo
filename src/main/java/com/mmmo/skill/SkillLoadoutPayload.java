package com.mmmo.skill;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * サーバー → 本人: スキルの割り当て(メニューのスキルの頁が読む)。形を変えたら ModNetwork.VERSION を上げる。
 *
 * @param fixed    固有スキル(基本職か上級職。覚えなくても枠に入れられ、忘れられない。2026-11-22 から付け外しできる)
 * @param equipped 枠の中身(長さ = 枠の数 4。"" = 空き)
 * @param learned  覚えたスキル(覚えた順)
 * @param locked   忘れられないスキル(デザリアの能力で得た物)
 */
public record SkillLoadoutPayload(List<String> fixed, List<String> equipped, List<String> learned, List<String> locked) implements CustomPacketPayload {

    public static final Type<SkillLoadoutPayload> TYPE = new Type<>(Mmmo.id("skill_loadout"));
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> LIST = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(256));
    public static final StreamCodec<io.netty.buffer.ByteBuf, SkillLoadoutPayload> CODEC = StreamCodec.composite(
            LIST, SkillLoadoutPayload::fixed, LIST, SkillLoadoutPayload::equipped, LIST, SkillLoadoutPayload::learned, LIST, SkillLoadoutPayload::locked,
            SkillLoadoutPayload::new);

    public static final SkillLoadoutPayload EMPTY = new SkillLoadoutPayload(List.of(), List.of(), List.of(), List.of());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
