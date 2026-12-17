package com.mmmo.quest;

import com.mmmo.core.registry.ModAttachments;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * 遊びごとの隠し依頼(依頼者の指示 2026-11-15: やりこむと確率で出てくるサブクエ。報酬はレアなスキルか限定ショップ)。
 * 依頼は地図に出ない(目標の場所が無い)。条件を満たすと確率で始まり、満たしたその場で終わる(サブと同じ)。数値は私の判断の初期値。
 * <ul>
 *   <li>secret_card_shark 賭場の影: カードで 3 連勝以上の勝ちごとに 30% → さらに 5 勝 → 宿の女将ハンナの限定の店(賭場の裏の品。切り札の書)</li>
 *   <li>secret_wind_rider 風を駆る者: 馬が Lv20 以上に上がるたびに 50% → 名所 3 つへ → レアスキル「疾風の駆け」の書</li>
 *   <li>secret_inn_regular 宿の常連: 宿に 5 回以上泊まった後の泊まりごとに 40% → さらに 3 回泊まる → どの宿屋でも限定の店(宿の秘蔵の品)</li>
 *   <li>secret_treasure 宝探しの勘: 神秘の宝箱を 3 つ以上開けた後の開けるごとに 50% → さらに 2 つ → レアスキル「黄金の嵐」の書</li>
 *   <li>secret_elite_hunter 精鋭狩り: Lv10 以上で精鋭を倒すごとに 3% → 精鋭をさらに 5 体 → レアスキル「狩人の本能」の書</li>
 * </ul>
 */
public final class Secrets {

    public static final String CARD = "secret_card_shark", WIND = "secret_wind_rider", INN = "secret_inn_regular", TREASURE = "secret_treasure", ELITE = "secret_elite_hunter";
    public static final int CARD_STREAK = 3, MOUNT_LEVEL = 20, INN_RESTS = 5, CHESTS = 3, ELITE_LEVEL = 10;
    public static final double CARD_CHANCE = 0.3, WIND_CHANCE = 0.5, INN_CHANCE = 0.4, TREASURE_CHANCE = 0.5, ELITE_CHANCE = 0.03;
    /** 終えた時に渡すレアスキルの書(限定の店の依頼は、店の会話が quest_done で開く)。 */
    public static final Map<String, String> SKILL_REWARD = Map.of(WIND, "gale_charge", TREASURE, "golden_storm", ELITE, "hunter_instinct");

    /** 数え(カードの連勝・宿に泊まった数・開けた神秘の宝箱の数)。 */
    public record Data(int cardStreak, int innRests, int chests) {
        public static final Data NEW = new Data(0, 0, 0);
        public static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("card_streak", 0).forGetter(Data::cardStreak),
                Codec.INT.optionalFieldOf("inn_rests", 0).forGetter(Data::innRests),
                Codec.INT.optionalFieldOf("chests", 0).forGetter(Data::chests)
        ).apply(i, Data::new));
    }

    private Secrets() {}

    public static Data get(ServerPlayer p) {
        return p.getData(ModAttachments.SECRETS);
    }

    /** 確率で隠し依頼を始める(まだ受けていない時だけ)。始めたら true。 */
    public static boolean roll(ServerPlayer p, String quest, double chance, RandomSource rnd) {
        if (QuestRunner.log(p).state(quest) != 0 || QuestDefs.of(quest) == null || rnd.nextDouble() >= chance) return false;
        if (!QuestRunner.acceptAnyLevel(p, quest)) return false;
        p.sendSystemMessage(Component.translatable("mmmo.secret.found", Component.translatable(QuestDef.nameKey(quest))));
        return true;
    }

    /** カードの勝負の結果(won = 勝った、false = 負けか引き分け)。 */
    public static void onCardResult(ServerPlayer p, boolean won) {
        Data d = get(p);
        int streak = won ? d.cardStreak() + 1 : 0;
        p.setData(ModAttachments.SECRETS, new Data(streak, d.innRests(), d.chests()));
        if (!won) return;
        QuestRunner.count(p, "card_win", "any", 1);
        if (streak >= CARD_STREAK) roll(p, CARD, CARD_CHANCE, p.getRandom());
    }

    /** 馬のレベルが上がった。 */
    public static void onMountLevel(ServerPlayer p, int level) {
        if (level >= MOUNT_LEVEL) roll(p, WIND, WIND_CHANCE, p.getRandom());
    }

    /** 宿に泊まった。 */
    public static void onInnRest(ServerPlayer p) {
        Data d = get(p);
        p.setData(ModAttachments.SECRETS, new Data(d.cardStreak(), d.innRests() + 1, d.chests()));
        QuestRunner.count(p, "inn_rest", "any", 1);
        if (d.innRests() + 1 > INN_RESTS) roll(p, INN, INN_CHANCE, p.getRandom());
    }

    /** 神秘の宝箱を開けた。 */
    public static void onChest(ServerPlayer p) {
        Data d = get(p);
        p.setData(ModAttachments.SECRETS, new Data(d.cardStreak(), d.innRests(), d.chests() + 1));
        QuestRunner.count(p, "hidden_chest", "any", 1);
        if (d.chests() + 1 > CHESTS) roll(p, TREASURE, TREASURE_CHANCE, p.getRandom());
    }

    /** 精鋭を倒した。 */
    public static void onElite(ServerPlayer p) {
        QuestRunner.count(p, "elite_kill", "any", 1);
        if (com.mmmo.playerclass.Progression.get(p).level() >= ELITE_LEVEL) roll(p, ELITE, ELITE_CHANCE, p.getRandom());
    }

    /** 依頼を終えた(隠し依頼ならレアスキルの書を渡す)。 */
    public static void onComplete(ServerPlayer p, String quest) {
        com.mmmo.passive.Passives.onQuest(p, quest);   // レアのパッシブの書(2026-11-16)
        String skill = SKILL_REWARD.get(quest);
        if (skill != null) {
            ItemStack book = com.mmmo.skill.SkillBookItem.of(skill);
            com.mmmo.house.Mail.give(p, book);
            p.sendSystemMessage(Component.translatable("mmmo.secret.skill", book.getHoverName()));
        } else if (quest.equals(CARD) || quest.equals(INN)) {
            p.sendSystemMessage(Component.translatable("mmmo.secret.shop." + quest));
        }
    }
}
