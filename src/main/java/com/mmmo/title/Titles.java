package com.mmmo.title;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.Progression;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 称号(依頼者の決定 2026-11-25: 見た目だけ・頭上の名札に出す・取る条件は全部隠す・30 個前後で中身は私の判断)。
 * 数えで取る物(counter と need)と、状態で取る物(counter が空。STATE_CHECK ごとに見る)。名前と取り方の文は title.mmmo.&lt;名前&gt;(.desc)。
 * 手に入れていない称号は名前も条件も見せない(称号の画面は数だけ)。数と条件は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Titles {

    /** 称号の定義(counter = 数えの名前、空なら状態で取る。need = 要る数か、状態の値)。 */
    public record Def(String counter, long need) {}

    /** 数えの名前。 */
    public static final String KILL = "kill", BOSS = "boss", BOSS_SOLO = "boss_solo", BOSS_BARE = "boss_bare", NIGHT = "night_kill", GIANT = "giant",
            DEATH = "death", FALL = "fall", GATHER = "gather", MEAL = "meal", VEL = "vel", PARRY = "parry", CRAFT = "craft", RAID = "raid",
            DUNGEON = "dungeon", SIEGE = "siege", MYTHIC = "mythic", CLASS_CHANGE = "class_change", CLAN = "clan";
    /** 格上殺しのレベルの差。 */
    /** 変遷する遺跡の深さ(2026-12-24)。 */
    public static final String RUINS_10 = "ruins_10", RUINS_25 = "ruins_25";
    public static final int GIANT_GAP = 10;
    /** 状態で取る称号を見る間(tick)。 */
    public static final int STATE_CHECK = 200;

    public static final Map<String, Def> ALL = new LinkedHashMap<>();

    static {
        ALL.put("novice_hunter", new Def(KILL, 100));
        ALL.put("thousand_cuts", new Def(KILL, 1000));
        ALL.put("ten_thousand", new Def(KILL, 10000));
        ALL.put("lord_slayer", new Def(BOSS, 1));
        ALL.put("lord_bane", new Def(BOSS, 30));
        ALL.put("lone_hero", new Def(BOSS_SOLO, 1));
        ALL.put("bare_legend", new Def(BOSS_BARE, 1));
        ALL.put("night_hunter", new Def(NIGHT, 300));
        ALL.put("giant_slayer", new Def(GIANT, 1));
        ALL.put("death_regular", new Def(DEATH, 50));
        ALL.put("underworld_guest", new Def(DEATH, 300));
        ALL.put("sky_dreamer", new Def(FALL, 100));
        ALL.put("earth_blessed", new Def(GATHER, 2000));
        ALL.put("gourmet", new Def(MEAL, 200));
        ALL.put("tycoon", new Def(VEL, 1_000_000));
        ALL.put("parry_master", new Def(PARRY, 500));
        ALL.put("master_crafter", new Def(CRAFT, 300));
        ALL.put("raid_victor", new Def(RAID, 1));
        ALL.put("raid_veteran", new Def(RAID, 20));
        ALL.put("labyrinth_walker", new Def(DUNGEON, 20));
        ALL.put("castle_breaker", new Def(SIEGE, 1));
        ALL.put("myth_touched", new Def(MYTHIC, 1));
        ALL.put("reborn", new Def(CLASS_CHANGE, 1));
        ALL.put("banner_raiser", new Def(CLAN, 1));
        ALL.put("ruin_delver", new Def(RUINS_10, 1));
        ALL.put("ruin_abyss", new Def(RUINS_25, 1));
        // 状態で取る物
        ALL.put("full_fledged", new Def("", 30));          // レベル 30
        ALL.put("summit", new Def("", 60));                // レベルの上限
        ALL.put("hundred_requests", new Def("", 100));     // 依頼を 100 件終えた
        ALL.put("wish_end", new Def("", 0));               // デザリアが最後の形態
        ALL.put("eccentric", new Def("", 0));              // 奇行スキルを全部覚えた
        ALL.put("arena_champion", new Def("", 50));        // 闘技場で 50 勝
        ALL.put("continent_walker", new Def("", 100_000)); // 10 万ブロック歩いた
        ALL.put("angler", new Def("", 15));                // 15 種類の魚を釣った
        ALL.put("ash_requiem", new Def("lord:sunken_ash_king", 1));   // 灰に沈む王を倒した(2026-11-30。数えは world/ThroneSeal)
    }

    private Titles() {}

    public static TitleLog log(Player p) {
        return p.getData(ModAttachments.TITLES);
    }

    /** 行動を数える(届いた称号を手に入れる)。 */
    public static void add(ServerPlayer p, String counter, long n) {
        if (n <= 0) return;
        TitleLog l = log(p).plus(counter, n);
        p.setData(ModAttachments.TITLES, l);
        for (Map.Entry<String, Def> e : ALL.entrySet())
            if (e.getValue().counter().equals(counter) && !l.has(e.getKey()) && l.count(counter) >= e.getValue().need()) earn(p, e.getKey());
    }

    /** 状態で取る称号の条件を満たしているか。 */
    public static boolean stateMet(ServerPlayer p, String id) {
        Def d = ALL.get(id);
        if (d == null || !d.counter().isEmpty()) return false;
        return switch (id) {
            case "full_fledged" -> Progression.get(p).level() >= d.need();
            case "summit" -> Progression.get(p).level() >= Baseline.data().levelCap();
            case "hundred_requests" -> p.getData(ModAttachments.QUESTS).quests().values().stream().filter(q -> q.state() == com.mmmo.quest.QuestLog.DONE).count() >= d.need();
            case "wish_end" -> com.mmmo.desaria.Desarias.get(p).tier() >= Baseline.data().desaria().maxTier();
            case "eccentric" -> com.mmmo.quirk.Quirks.log(p).learned().size() >= com.mmmo.quirk.Quirks.NEED.size();
            case "arena_champion" -> p.getData(ModAttachments.ARENA).wins() >= d.need();
            case "continent_walker" -> (p.getStats().getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM)) + p.getStats().getValue(Stats.CUSTOM.get(Stats.SPRINT_ONE_CM))
                    + p.getStats().getValue(Stats.CUSTOM.get(Stats.CROUCH_ONE_CM))) / 100 >= d.need();
            case "angler" -> p.getData(ModAttachments.FISHING).caught().size() >= d.need();
            default -> false;
        };
    }

    /** 状態で取る称号を見る。 */
    public static void checkStates(ServerPlayer p) {
        TitleLog l = log(p);
        for (Map.Entry<String, Def> e : ALL.entrySet())
            if (e.getValue().counter().isEmpty() && !l.has(e.getKey()) && stateMet(p, e.getKey())) earn(p, e.getKey());
    }

    /** 称号を手に入れる(知らせと音)。 */
    public static void earn(ServerPlayer p, String id) {
        TitleLog l = log(p);
        if (l.has(id) || !ALL.containsKey(id)) return;
        p.setData(ModAttachments.TITLES, l.earn(id));
        p.sendSystemMessage(Component.translatable("mmmo.title.earned", Component.translatable(nameKey(id)).withStyle(ChatFormatting.GOLD),
                Component.translatable(nameKey(id) + ".desc")));
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.6F, 1.0F);
        sync(p);
    }

    /** 頭上に出す称号を選ぶ(空 = 外す。手に入れた物だけ)。 */
    public static boolean select(ServerPlayer p, String id) {
        TitleLog l = log(p);
        if (!id.isEmpty() && !l.has(id)) return false;
        p.setData(ModAttachments.TITLES, l.select(id));
        sync(p);
        broadcast(p);
        return true;
    }

    public static String nameKey(String id) {
        return "title.mmmo." + id;
    }

    public static void sync(ServerPlayer p) {
        TitleLog l = log(p);
        // デザリアを止めている間、取れない「願いの果て」は合計に数えない(前に取った人は数える。2026-12-09 の点検)
        int total = ALL.size() - (!com.mmmo.desaria.Desarias.ON && !l.earned().contains("wish_end") ? 1 : 0);
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new TitleStatePayload(l.earned(), l.selected(), total));
    }

    /** 頭上の称号を全員へ。 */
    public static void broadcast(ServerPlayer p) {
        if (p.getServer() == null) return;
        PacketDistributor.sendToAllPlayers(new TitleShowPayload(p.getUUID(), log(p).selected()));
    }

    // ---- 数える

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getSource().is(DamageTypeTags.IS_FALL) && !event.isCanceled()) add(p, FALL, 1);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer dead) {
            add(dead, DEATH, 1);
            return;
        }
        if (!(event.getEntity() instanceof MmmoMob mob) || mob.summoned()) return;
        Entity k = event.getSource().getEntity();
        ServerPlayer p = k instanceof ServerPlayer sp ? sp : mob.getKillCredit() instanceof ServerPlayer sp ? sp : null;
        if (p != null) onKill(p, mob);
    }

    /** 敵を倒した(テストからも呼ぶ)。 */
    public static void onKill(ServerPlayer p, MmmoMob mob) {
        add(p, KILL, 1);
        boolean boss = mob.def().role() == MobRole.BOSS;
        if (boss) {
            add(p, BOSS, 1);
            if (com.mmmo.party.Parties.sharing(p).size() <= 1) add(p, BOSS_SOLO, 1);
            if (p.getMainHandItem().isEmpty()) add(p, BOSS_BARE, 1);
        }
        if (p.level().isNight()) add(p, NIGHT, 1);
        if (mob.mobLevel() >= Progression.get(p).level() + GIANT_GAP) add(p, GIANT, 1);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % STATE_CHECK == 0) checkStates(p);
    }

    /** 入った時: 自分の記録・全員の頭上の称号を受け取り、自分の頭上の称号を全員へ。 */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.getServer() == null) return;
        sync(p);
        for (ServerPlayer o : p.getServer().getPlayerList().getPlayers())
            if (o != p && !log(o).selected().isEmpty()) PacketDistributor.sendToPlayer(p, new TitleShowPayload(o.getUUID(), log(o).selected()));
        broadcast(p);
    }
}
