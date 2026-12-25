package com.mmmo.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * 依頼の定義(data/mmmo/rpg/quests/&lt;名前&gt;.json)。名前は quest.mmmo.&lt;名前&gt;、説明は quest.mmmo.&lt;名前&gt;.desc。
 * 受けるのも報告するのも会話の中(Dialogue の accept / complete)。
 *
 * @param level      依頼の目安のレベル(報酬の経験値の基準)
 * @param requires   先に終えておく依頼
 * @param objectives 目標(全部満たすと報告できる)
 * @param expRatio   報酬の経験値 = 基準表の「level の次に要る経験値」× この割合
 * @param turnIn     報告する NPC
 * @param chapter    メインクエストの章(序章 = 0)。メインでない依頼は -1。章 N のメインは、章 N-1 までのメインを本人が全部終えた時だけ受けられる(関所を仲間に連れられて越えた人を止める)
 */
/** items = 終えた時にもらう品(アイテムの名前。依頼者の指示 2026-11-22「浮きはクエストでも」)。 */
public record QuestDef(int level, List<String> requires, List<Objective> objectives, float expRatio, String turnIn, int chapter, List<String> items, List<Option> options, int answer) {

    /** 選んで渡す依頼(目標の種類 choose)の 1 つの選び方: 渡す物(アイテム → 数)と、もらう品(同じ品を並べると数)。文は quest.mmmo.&lt;依頼&gt;.pick.&lt;番号&gt;。 */
    public record Option(java.util.Map<String, Integer> give, List<String> gift) {
        public static final Codec<Option> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Codec.intRange(1, 64)).fieldOf("give").forGetter(Option::give),
                Codec.STRING.listOf().fieldOf("gift").forGetter(Option::gift)
        ).apply(i, Option::new));
    }


    /**
     * 目標。type: kill(target = 敵の ID を count 体)/ deliver(target = 物の ID を count 個、報告の時に渡す)/
     * reach(x, z の radius の中へ行く)/ talk(target = NPC の名前と話す)/ choose(options のどれかを渡す。target = 依頼の名前)/ answer(3 人の話を聞いて、嘘をついた人を当てる。answer = 当たりの番号)/ 場面(QuestScene.KINDS。target = 依頼の名前、中身は rpg/quest_scenes)。x, z は全体地図の目的地にも使う。
     */
    public record Objective(String type, String target, int count, int x, int z, int radius) {
        public static final Codec<Objective> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Objective::type),
                Codec.STRING.optionalFieldOf("target", "").forGetter(Objective::target),
                Codec.intRange(1, 999).optionalFieldOf("count", 1).forGetter(Objective::count),
                Codec.INT.optionalFieldOf("x", 0).forGetter(Objective::x),
                Codec.INT.optionalFieldOf("z", 0).forGetter(Objective::z),
                Codec.intRange(0, 2000).optionalFieldOf("radius", 0).forGetter(Objective::radius)
        ).apply(i, Objective::new));
    }

    public static final Codec<QuestDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 100).fieldOf("level").forGetter(QuestDef::level),
            Codec.STRING.listOf().optionalFieldOf("requires", List.of()).forGetter(QuestDef::requires),
            Objective.CODEC.listOf().fieldOf("objectives").forGetter(QuestDef::objectives),
            Codec.floatRange(0F, 10F).optionalFieldOf("exp_ratio", 0.5F).forGetter(QuestDef::expRatio),
            Codec.STRING.fieldOf("turn_in").forGetter(QuestDef::turnIn),
            Codec.intRange(-1, 100).optionalFieldOf("chapter", -1).forGetter(QuestDef::chapter),
            Codec.STRING.listOf().optionalFieldOf("items", List.of()).forGetter(QuestDef::items),
            Option.CODEC.listOf().optionalFieldOf("options", List.of()).forGetter(QuestDef::options),
            Codec.INT.optionalFieldOf("answer", -1).forGetter(QuestDef::answer)
    ).apply(i, QuestDef::new));

    public static String nameKey(String id) {
        return "quest.mmmo." + id;
    }
}
