package com.mmmo.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * プレイヤーの依頼の記録(保存する物。死んでも残る)。依頼の名前 → 状態と目標ごとの数。形を変える時は VERSION を上げる。
 * 状態: ACTIVE(受けた)・DONE(報告した)。報告できるか(READY)は記録せず、その時の数と持ち物から出す(QuestRunner)。
 * offered = 話して勧められた依頼 → 勧めた NPC(断った・やめた依頼をメニューから受けるため。依頼者の指示 2026-11-17)。
 */
public record QuestLog(int version, Map<String, Entry> quests, Map<String, String> offered) {

    public static final int VERSION = 2;   // 2: offered
    public static final int ACTIVE = 1, DONE = 2;
    public static final QuestLog NEW = new QuestLog(VERSION, Map.of(), Map.of());

    public record Entry(int state, List<Integer> counts) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("state").forGetter(Entry::state),
                Codec.INT.listOf().optionalFieldOf("counts", List.of()).forGetter(Entry::counts)
        ).apply(i, Entry::new));
    }

    public static final Codec<QuestLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(QuestLog::version),
            Codec.unboundedMap(Codec.STRING, Entry.CODEC).optionalFieldOf("quests", Map.of()).forGetter(QuestLog::quests),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("offered", Map.of()).forGetter(QuestLog::offered)
    ).apply(i, (v, q, o) -> new QuestLog(VERSION, Map.copyOf(q), Map.copyOf(o))));

    public int state(String id) {
        Entry e = quests.get(id);
        return e == null ? 0 : e.state();
    }

    public QuestLog with(String id, Entry e) {
        Map<String, Entry> m = new HashMap<>(quests);
        m.put(id, e);
        return new QuestLog(VERSION, Map.copyOf(m), offered);
    }

    /** 記録を消す(受けていない状態へ戻す。やめた時)。 */
    public QuestLog without(String id) {
        Map<String, Entry> m = new HashMap<>(quests);
        m.remove(id);
        return new QuestLog(VERSION, Map.copyOf(m), offered);
    }

    /** 勧められた依頼を覚える(同じ依頼は最初に勧めた NPC のまま)。 */
    public QuestLog offer(String id, String npc) {
        if (offered.containsKey(id)) return this;
        Map<String, String> m = new HashMap<>(offered);
        m.put(id, npc);
        return new QuestLog(VERSION, quests, Map.copyOf(m));
    }
}
