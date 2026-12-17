package com.mmmo.skill;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 本人のスキルの状態(サーバー → クライアント)。HUD 用。並びは SkillRunner.SLOTS(0〜3 = スキル枠、4 = 必殺技)。
 *
 * @param skills    枠ごとのスキルの ID(空 = なし)
 * @param remaining 枠ごとの残りのクールタイム(tick。送った時点)
 * @param total     枠ごとのクールタイムの長さ(tick)
 * @param gauge     必殺ゲージ
 * @param breakGauge デザリアの決まり破りのゲージ(Q の枠。0〜100)
 * @param charges   枠ごとの溜まった数(溜めの無いスキルは −1。2026-11-25)
 */
public record SkillStatePayload(List<String> skills, List<Integer> remaining, List<Integer> total, float gauge, float breakGauge, List<Integer> charges) implements CustomPacketPayload {

    public static final Type<SkillStatePayload> TYPE = new Type<>(Mmmo.id("skill_state"));
    public static final StreamCodec<FriendlyByteBuf, SkillStatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(SkillRunner.SLOTS)), SkillStatePayload::skills,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(SkillRunner.SLOTS)), SkillStatePayload::remaining,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(SkillRunner.SLOTS)), SkillStatePayload::total,
            ByteBufCodecs.FLOAT, SkillStatePayload::gauge,
            ByteBufCodecs.FLOAT, SkillStatePayload::breakGauge,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(SkillRunner.SLOTS)), SkillStatePayload::charges,
            SkillStatePayload::new);

    public static final SkillStatePayload EMPTY = new SkillStatePayload(List.of("", "", "", "", ""), List.of(0, 0, 0, 0, 0), List.of(0, 0, 0, 0, 0), 0F, 0F, List.of(-1, -1, -1, -1, -1));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
