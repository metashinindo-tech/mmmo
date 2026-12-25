package com.mmmo.quest;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 本人の受けている依頼(サーバー → クライアント)。HUD の追跡・依頼の画面・全体地図の目的地用。
 * chapter = 今の章(メインを終えた章の数。QuestRunner.chapter)。地図はその章までの地域だけ見える(依頼者の指示 2026-11-15)。
 */
public record QuestSyncPayload(List<Quest> quests, int chapter, List<Offer> offers, List<String> done) implements CustomPacketPayload {

    /** 勧められて、まだ受けていない依頼(メニューから受けられる。依頼者の指示 2026-11-17)。npc = 勧めた人、locked = レベルが足りない。 */
    /** exp・vel = 報酬(受ける前に見せる: 依頼者の指示 2026-11-21)。 */
    public record Offer(String id, String npc, int level, boolean locked, long exp, long vel) {
        public static final StreamCodec<FriendlyByteBuf, Offer> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Offer::id, ByteBufCodecs.STRING_UTF8, Offer::npc, ByteBufCodecs.VAR_INT, Offer::level, ByteBufCodecs.BOOL, Offer::locked,
                ByteBufCodecs.VAR_LONG, Offer::exp, ByteBufCodecs.VAR_LONG, Offer::vel, Offer::new);
    }

    public record Goal(String type, String target, int have, int need, int x, int z) {
        public static final StreamCodec<FriendlyByteBuf, Goal> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Goal::type, ByteBufCodecs.STRING_UTF8, Goal::target, ByteBufCodecs.VAR_INT, Goal::have,
                ByteBufCodecs.VAR_INT, Goal::need, ByteBufCodecs.VAR_INT, Goal::x, ByteBufCodecs.VAR_INT, Goal::z, Goal::new);
    }

    /** 受けている依頼の報酬(メニューの依頼の頁。2026-12-24)。 */
    public record Reward(long exp, long vel) {
        public static final StreamCodec<FriendlyByteBuf, Reward> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, Reward::exp, ByteBufCodecs.VAR_LONG, Reward::vel, Reward::new);
    }

    /** reportX・reportZ = 報告する NPC の場所(満たした後の道しるべ。2026-11-27)。 */
    public record Quest(String id, boolean ready, String turnIn, List<Goal> goals, int reportX, int reportZ, Reward reward) {
        public static final StreamCodec<FriendlyByteBuf, Quest> CODEC = net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs.composite(
                ByteBufCodecs.STRING_UTF8, Quest::id, ByteBufCodecs.BOOL, Quest::ready, ByteBufCodecs.STRING_UTF8, Quest::turnIn,
                Goal.CODEC.apply(ByteBufCodecs.list(16)), Quest::goals, ByteBufCodecs.VAR_INT, Quest::reportX, ByteBufCodecs.VAR_INT, Quest::reportZ, Reward.CODEC, Quest::reward, Quest::new);
    }

    public static final Type<QuestSyncPayload> TYPE = new Type<>(Mmmo.id("quest_sync"));
    public static final StreamCodec<FriendlyByteBuf, QuestSyncPayload> CODEC = StreamCodec.composite(
            Quest.CODEC.apply(ByteBufCodecs.list(64)), QuestSyncPayload::quests, ByteBufCodecs.VAR_INT, QuestSyncPayload::chapter,
            Offer.CODEC.apply(ByteBufCodecs.list(64)), QuestSyncPayload::offers, ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(512)), QuestSyncPayload::done,
            QuestSyncPayload::new);

    public static final QuestSyncPayload EMPTY = new QuestSyncPayload(List.of(), 0, List.of(), List.of());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
