package com.mmmo.playerclass;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;

import java.util.Map;

/**
 * キャラの枠(添付データ mmmo:characters。依頼者の決定 2026-11-29: 2 枠。分けるのはレベルとジョブ・パッシブ・デザリア)。
 * 今使っている枠の中身はふだんの添付データ(PLAYER_RPG・PASSIVES・DESARIA・SKILL_STATE)にあり、ここには使っていない枠の中身だけを持つ(Characters)。
 * 形を変える時は VERSION を上げる。
 *
 * @param version  保存した時の形の版
 * @param active   今使っている枠(0 から)
 * @param unlocked 開いている枠の数(1〜Characters.MAX。最初の町に隠れている人に話しかけると開く)
 * @param stored   使っていない枠の中身(枠の番号の文字 → Characters.snapshot の形)
 */
public record CharacterSlots(int version, int active, int unlocked, Map<String, CompoundTag> stored) {

    public static final int VERSION = 1;
    public static final CharacterSlots NEW = new CharacterSlots(VERSION, 0, 1, Map.of());

    public static final Codec<CharacterSlots> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(CharacterSlots::version),
            Codec.INT.optionalFieldOf("active", 0).forGetter(CharacterSlots::active),
            Codec.INT.optionalFieldOf("unlocked", 1).forGetter(CharacterSlots::unlocked),
            Codec.unboundedMap(Codec.STRING, CompoundTag.CODEC).optionalFieldOf("stored", Map.of()).forGetter(CharacterSlots::stored)
    ).apply(i, (v, a, u, s) -> new CharacterSlots(VERSION, Math.max(0, a), Math.max(1, u), Map.copyOf(s))));
}
