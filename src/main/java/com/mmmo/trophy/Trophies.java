package com.mmmo.trophy;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 記念品(依頼者の決定 2026-11-16: 遊びごとのやり込みを達成すると記念品。家の飾り台に飾る)。
 * 達成ごとに 1 回だけ、記念品のアイテム(trophy_&lt;id&gt;。持ち主の名前入り)を渡す。
 * <ul>
 *   <li>card_master: カードの卓の相手(rpg/card_tables の全部)に 1 回ずつ勝つ</li>
 *   <li>arena_ten: 闘技場で 10 連勝(負けか引き分けで 0 に戻る)</li>
 *   <li>dungeon_all: ダンジョン(Dungeons.ALL)を全部制覇する(報酬を受け取る)</li>
 *   <li>secret_all: 隠し依頼(quest/Secrets)を全部終える</li>
 *   <li>mount_max: 騎獣を最大のレベルまで育てる</li>
 * </ul>
 *   <li>fish_&lt;地域&gt;: その地域の魚を主まで全部釣る(fishing/Fishing。2026-11-17)</li>
 *   <li>ash_king: 灰に沈む王を倒した時に近くに居た(2026-11-30)</li>
 *   <li>fish_count_&lt;数&gt;: 魚を合わせて FISH_STEPS 匹釣る(2026-11-23)。魚の記念品とカードの卓の全勝はヴェルも渡す(milestoneVel)</li>
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Trophies {

    /** 灰に沈む王を倒した(2026-11-30。SunkenAshKing.die)。 */
    public static final String ASH_KING = "ash_king";
    public static final String CARD_MASTER = "card_master", ARENA_TEN = "arena_ten", DUNGEON_ALL = "dungeon_all", SECRET_ALL = "secret_all", MOUNT_MAX = "mount_max";
    public static final List<String> ALL = List.of(CARD_MASTER, ARENA_TEN, DUNGEON_ALL, SECRET_ALL, MOUNT_MAX,
            "fish_riefe", "fish_elda", "fish_calm", "fish_glacie", "fish_nocte", "fish_count_50", "fish_count_200", "fish_count_500", ASH_KING);
    /** 釣った数の節目(依頼者の指示 2026-11-23。数は私の判断)。記念品 fish_count_<数>。 */
    public static final int[] FISH_STEPS = {50, 200, 500};
    /** 節目の記録で渡すヴェル: 今のレベルの 1 レベル分の稼ぎ(Baseline.levelIncome)× この倍(依頼者の指示 2026-11-23「高めのヴェル」。倍は私の判断)。
     *  釣った数の節目・魚の地域のコンプリート・カードの卓の全勝。 */
    public static final double MILESTONE_INCOME = 2.0;

    /** 節目の記録(ヴェルも渡す記念品)か。 */
    public static boolean milestone(String id) {
        return id.startsWith("fish_") || id.equals(CARD_MASTER);
    }

    public static long milestoneVel(ServerPlayer p) {
        int lv = com.mmmo.playerclass.Progression.get(p).level();
        return Math.max(1L, Math.round(com.mmmo.core.balance.Baseline.levelIncome(com.mmmo.core.balance.Baseline.data(), lv) * MILESTONE_INCOME));
    }
    /** 闘技場の連勝の数。 */
    public static final int ARENA_STREAK = 10;
    public static final List<String> SECRETS = List.of(com.mmmo.quest.Secrets.CARD, com.mmmo.quest.Secrets.WIND, com.mmmo.quest.Secrets.INN,
            com.mmmo.quest.Secrets.TREASURE, com.mmmo.quest.Secrets.ELITE);

    /** earned = 達成した記念品、tables = 勝ったカードの卓、streak = 闘技場の今の連勝。 */
    public record Data(List<String> earned, List<String> tables, int streak, int fished) {
        public static final Data NEW = new Data(List.of(), List.of(), 0, 0);
        public static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().optionalFieldOf("earned", List.of()).forGetter(Data::earned),
                Codec.STRING.listOf().optionalFieldOf("tables", List.of()).forGetter(Data::tables),
                Codec.INT.optionalFieldOf("streak", 0).forGetter(Data::streak),
                Codec.INT.optionalFieldOf("fished", 0).forGetter(Data::fished)
        ).apply(i, Data::new));

        public boolean has(String id) {
            return earned.contains(id);
        }
    }

    private Trophies() {}

    public static Data get(ServerPlayer p) {
        return p.getData(ModAttachments.TROPHIES);
    }

    private static void set(ServerPlayer p, Data d) {
        p.setData(ModAttachments.TROPHIES, d);
    }

    /** 記念品のアイテム(持ち主の名前入り)。 */
    public static ItemStack stack(String id, String owner) {
        ItemStack s = new ItemStack(ModItems.TROPHIES.get(id).get());
        s.set(ModDataComponents.TROPHY_OWNER.get(), owner);
        return s;
    }

    /** 達成にする(初めてなら記念品を渡して true)。 */
    public static boolean award(ServerPlayer p, String id) {
        Data d = get(p);
        if (d.has(id) || !ALL.contains(id)) return false;
        List<String> earned = new java.util.ArrayList<>(d.earned());
        earned.add(id);
        set(p, new Data(List.copyOf(earned), d.tables(), d.streak(), d.fished()));
        ItemStack s = stack(id, p.getGameProfile().getName());
        com.mmmo.house.Mail.give(p, s);
        p.sendSystemMessage(Component.translatable("mmmo.trophy.earned", Component.translatable("item.mmmo.trophy_" + id)));
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.0F);
        if (milestone(id)) {
            long vel = milestoneVel(p);
            com.mmmo.economy.Money.add(p, vel);
            p.sendSystemMessage(Component.translatable("mmmo.trophy.vel", vel));
        }
        return true;
    }

    /** 魚を 1 匹釣った(fishing/Fishing.onCatch)。節目で記念品とヴェル。 */
    public static void onFish(ServerPlayer p) {
        Data d = get(p);
        int n = d.fished() + 1;
        set(p, new Data(d.earned(), d.tables(), d.streak(), n));
        for (int step : FISH_STEPS) if (n >= step) award(p, "fish_count_" + step);
    }

    // ---- 出来事

    /** カードの卓で勝った。 */
    public static void onCardWin(ServerPlayer p, String table) {
        Data d = get(p);
        if (table.isEmpty() || d.tables().contains(table)) {
            checkCards(p);
            return;
        }
        Set<String> t = new LinkedHashSet<>(d.tables());
        t.add(table);
        set(p, new Data(d.earned(), List.copyOf(t), d.streak(), d.fished()));
        checkCards(p);
    }

    private static void checkCards(ServerPlayer p) {
        Set<String> all = new java.util.HashSet<>();
        for (var id : com.mmmo.tavern.CardTables.LOADER.all().keySet()) all.add(id.getPath());
        if (!all.isEmpty() && get(p).tables().containsAll(all)) award(p, CARD_MASTER);
    }

    /** 闘技場の試合の結果(1 = 勝ち、0 = 引き分け、−1 = 負け)。 */
    public static void onArena(ServerPlayer p, int result) {
        Data d = get(p);
        int streak = result > 0 ? d.streak() + 1 : 0;
        set(p, new Data(d.earned(), d.tables(), streak, d.fished()));
        if (streak >= ARENA_STREAK) award(p, ARENA_TEN);
    }

    /** ダンジョンの報酬を受け取った(全部なら達成)。 */
    public static void onDungeon(ServerPlayer p) {
        var rec = com.mmmo.world.DungeonRecords.get(p.server);
        for (var site : com.mmmo.world.Dungeons.ALL) if (!rec.rewarded(site.id(), p.getUUID())) return;
        award(p, DUNGEON_ALL);
    }

    /** 依頼を終えた(隠し依頼が全部なら達成)。 */
    public static void onQuest(ServerPlayer p) {
        var log = com.mmmo.quest.QuestRunner.log(p);
        for (String q : SECRETS) if (log.state(q) != com.mmmo.quest.QuestLog.DONE) return;
        award(p, SECRET_ALL);
    }

    /** 騎獣のレベルが上がった。 */
    public static void onMountLevel(ServerPlayer p, int level) {
        if (level >= com.mmmo.mount.MountRules.MAX_LEVEL) award(p, MOUNT_MAX);
    }

    /** 入った時に、前から満たしている物を確かめる(ダンジョン・隠し依頼)。 */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        onDungeon(p);
        onQuest(p);
    }
}
