package com.mmmo.core;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * 仕組みの効果音(依頼者の指示 2026-11-26「効果音とか入れる場所」→ 依頼・売り買いとお金・採集・仲間・ギルド・闘技場)。
 * 音はマイクラの音から選んだ(どれを使うかは勝手に決めた。変える時はここの表だけ)。鳴らすのは本人だけ(playNotifySound)。
 */
public final class Sfx {

    private Sfx() {}

    /** 合図 → (音, 音量, 高さ)。 */
    public enum Cue {
        QUEST_ACCEPT(() -> SoundEvents.BOOK_PAGE_TURN, 1F, 1F),
        QUEST_PROGRESS(() -> SoundEvents.EXPERIENCE_ORB_PICKUP, 0.35F, 1.3F),
        QUEST_READY(() -> SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8F, 1.2F),
        QUEST_COMPLETE(() -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6F, 1F),
        /** お金を払った(店で買う・直す・鑑定・銀行の頁など全部)。 */
        SPEND(() -> SoundEvents.CHAIN_PLACE, 0.7F, 1.3F),
        /** お金が入った(売る・報酬・拾うなど全部)。 */
        EARN(() -> SoundEvents.CHAIN_PLACE, 0.6F, 1.8F),
        BANK_DEPOSIT(() -> SoundEvents.BUNDLE_INSERT, 1F, 1F),
        BANK_WITHDRAW(() -> SoundEvents.BUNDLE_REMOVE_ONE, 1F, 1F),
        GATHER_GET(() -> SoundEvents.ITEM_PICKUP, 0.5F, 1F),
        PARTY_INVITED(() -> SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 1.5F),
        PARTY_JOIN(() -> SoundEvents.AMETHYST_BLOCK_CHIME, 1F, 1F),
        PARTY_LEAVE(() -> SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.8F),
        RANK_UP(() -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.7F, 1.2F),
        ARENA_MATCH(() -> SoundEvents.BELL_BLOCK, 1F, 0.8F),
        ARENA_GO(() -> SoundEvents.BELL_BLOCK, 1F, 1.25F),
        ARENA_ROUND(() -> SoundEvents.NOTE_BLOCK_BELL.value(), 0.9F, 1F),
        ARENA_WIN(() -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1F),
        ARENA_LOSE(() -> SoundEvents.BEACON_DEACTIVATE, 1F, 1F),
        ARENA_DRAW(() -> SoundEvents.NOTE_BLOCK_BASS.value(), 0.8F, 1F);

        private final Supplier<SoundEvent> sound;
        public final float volume, pitch;

        Cue(Supplier<SoundEvent> sound, float volume, float pitch) {
            this.sound = sound;
            this.volume = volume;
            this.pitch = pitch;
        }

        public SoundEvent sound() {
            return sound.get();
        }
    }

    /** 同じ合図を同じ tick に何度も鳴らさない(まとめてお金が入る時など)。 */
    private static final Map<UUID, long[]> LAST = new WeakHashMap<>();

    public static void play(ServerPlayer p, Cue cue) {
        if (p == null || p.isRemoved()) return;
        long now = p.serverLevel().getGameTime();
        long[] last = LAST.computeIfAbsent(p.getUUID(), k -> new long[Cue.values().length]);
        if (last[cue.ordinal()] == now + 1) return;
        last[cue.ordinal()] = now + 1;   // 0 と区別するため +1
        p.playNotifySound(cue.sound(), SoundSource.PLAYERS, cue.volume, cue.pitch);
    }
}
