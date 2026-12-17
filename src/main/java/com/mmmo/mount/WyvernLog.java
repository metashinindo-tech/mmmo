package com.mmmo.mount;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * プレイヤーのワイバーンの記録(死んでも残す。ModAttachments.WYVERN): 飛竜のレイドで角笛をもらったか、強化の段(スタミナ・速さ)。
 * 強化は角笛でなく人に付ける(1 人 1 頭。角笛を失くしても、カジノで替えを手に入れても同じワイバーン)。
 */
public record WyvernLog(boolean raidWhistle, int staminaLv, int speedLv) {

    public static final WyvernLog NEW = new WyvernLog(false, 0, 0);
    public static final Codec<WyvernLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("raid_whistle", false).forGetter(WyvernLog::raidWhistle),
            Codec.INT.optionalFieldOf("stamina", 0).forGetter(WyvernLog::staminaLv),
            Codec.INT.optionalFieldOf("speed", 0).forGetter(WyvernLog::speedLv)).apply(i, WyvernLog::new));

    public WyvernLog withRaidWhistle() {
        return new WyvernLog(true, staminaLv, speedLv);
    }

    /** kind の段(WyvernBoostItem.STAMINA・SPEED)。 */
    public int lv(int kind) {
        return kind == WyvernBoostItem.STAMINA ? staminaLv : speedLv;
    }

    public WyvernLog raised(int kind) {
        return kind == WyvernBoostItem.STAMINA ? new WyvernLog(raidWhistle, staminaLv + 1, speedLv) : new WyvernLog(raidWhistle, staminaLv, speedLv + 1);
    }
}
