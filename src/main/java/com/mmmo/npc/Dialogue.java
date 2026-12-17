package com.mmmo.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * NPC の会話(data/mmmo/rpg/dialogues/&lt;NPC の名前&gt;.json)。文は言語のキー(dialogue.mmmo.&lt;NPC&gt;.&lt;節&gt; など)。
 * 話しかけると entries を上から見て、条件(when)が全部合う最初の節から始める。節に入ると do を行う。
 * 選択肢は条件が合う物だけ見せ、選ぶと do を行って next の節へ(next が無ければ終わり)。判定は全部サーバー(DialogueRunner)。
 * 条件: no_class / has_class / quest_none:&lt;依頼&gt; / quest_active: / quest_ready: / quest_done:。
 * キャラの枠(2026-11-29): 条件 chara_open(2 つ目の枠が開いている)、行い chara:unlock / chara:swap(playerclass/Characters)。
 * 行い: class:&lt;クラス&gt; / accept:&lt;依頼&gt; / complete:&lt;依頼&gt; / guide(案内本を渡す)。
 */
public record Dialogue(List<Entry> entries, Map<String, Node> nodes) {

    public record Entry(List<String> when, String node) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().optionalFieldOf("when", List.of()).forGetter(Entry::when),
                Codec.STRING.fieldOf("node").forGetter(Entry::node)
        ).apply(i, Entry::new));
    }

    public record Choice(String text, List<String> when, List<String> actions, Optional<String> next) {
        public static final Codec<Choice> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("text").forGetter(Choice::text),
                Codec.STRING.listOf().optionalFieldOf("when", List.of()).forGetter(Choice::when),
                Codec.STRING.listOf().optionalFieldOf("do", List.of()).forGetter(Choice::actions),
                Codec.STRING.optionalFieldOf("next").forGetter(Choice::next)
        ).apply(i, Choice::new));
    }

    public record Node(String text, List<String> actions, List<Choice> choices) {
        public static final Codec<Node> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("text").forGetter(Node::text),
                Codec.STRING.listOf().optionalFieldOf("do", List.of()).forGetter(Node::actions),
                Choice.CODEC.listOf().optionalFieldOf("choices", List.of()).forGetter(Node::choices)
        ).apply(i, Node::new));
    }

    public static final Codec<Dialogue> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().fieldOf("entries").forGetter(Dialogue::entries),
            Codec.unboundedMap(Codec.STRING, Node.CODEC).fieldOf("nodes").forGetter(Dialogue::nodes)
    ).apply(i, Dialogue::new));
}
