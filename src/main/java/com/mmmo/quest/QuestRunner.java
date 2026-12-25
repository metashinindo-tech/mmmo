package com.mmmo.quest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.playerclass.Progression;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 依頼の進行(判定は全部サーバー)。受ける・報告するは会話から(DialogueRunner)。
 * 数える: kill は倒した時、reach は REACH_INTERVAL tick ごとの位置、talk は話しかけた時。deliver は持ち物を見る(報告で渡す)。
 * 変わったら本人へ送る(QuestSyncPayload。HUD の追跡と依頼の画面用)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class QuestRunner {

    public static final int REACH_INTERVAL = 20;

    private QuestRunner() {}

    public static QuestLog log(ServerPlayer p) {
        return p.getData(ModAttachments.QUESTS);
    }

    private static void save(ServerPlayer p, QuestLog log) {
        p.setData(ModAttachments.QUESTS, log);
        sync(p);
    }

    // ---- 状態

    /** 受けられるか(まだ受けていない・先の依頼を終えている)。 */
    public static boolean canAccept(ServerPlayer p, String id) {
        QuestDef d = QuestDefs.of(id);
        if (d == null || log(p).state(id) != 0) return false;
        for (QuestDef.Objective o : d.objectives()) if (!itemsPresent(o)) return false;   // 渡す物が任意の MOD の物で、その MOD が無い(釣りの魚など)
        for (String r : d.requires()) if (log(p).state(r) != QuestLog.DONE) return false;
        // 章 N のメインは、章 N-1 までのメインを本人が全部終えた時だけ
        return d.chapter() <= 0 || mainDone(log(p), d.chapter() - 1);
    }

    /** 渡す物の目標なら、その物が登録されているか(任意の MOD の物は、その MOD が無いと無い)。 */
    static boolean itemsPresent(QuestDef.Objective o) {
        if (!"deliver".equals(o.type())) return true;
        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(o.target());
        // 主の魚(本作の品。2026-12-13)は釣りの MOD(Tide・Hands-On Fishing)が無いと釣れない
        if (com.mmmo.fishing.LordFish.Kind.byId(o.target()) != null)
            return net.neoforged.fml.ModList.get().isLoaded(com.mmmo.fishing.Fishing.TIDE) && net.neoforged.fml.ModList.get().isLoaded(com.mmmo.fishing.HandsOn.MOD);
        return rl != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(rl);
    }

    /** 今の章: メインを全部終えた章の数(序章の途中 = 0、序章を終えた = 1 …)。地図はこの章までの地域だけ見える。 */
    public static int chapter(QuestLog log) {
        int max = 0;
        for (QuestDef d : QuestDefs.LOADER.all().values()) max = Math.max(max, d.chapter());
        for (int c = 0; c <= max; c++) if (!mainDone(log, c)) return c;
        return max + 1;
    }

    /** chapter の章までのメインクエスト(章が 0〜chapter の依頼)を全部終えているか。関所(world/Gates)も使う。 */
    public static boolean mainDone(QuestLog log, int chapter) {
        for (Map.Entry<net.minecraft.resources.ResourceLocation, QuestDef> e : QuestDefs.LOADER.all().entrySet()) {
            int c = e.getValue().chapter();
            if (c >= 0 && c <= chapter && log.state(e.getKey().getPath()) != QuestLog.DONE) return false;
        }
        return true;
    }

    /** 報告できるか(受けていて、目標を全部満たしている)。 */
    public static boolean ready(ServerPlayer p, String id) {
        QuestDef d = QuestDefs.of(id);
        QuestLog.Entry e = log(p).quests().get(id);
        if (d == null || e == null || e.state() != QuestLog.ACTIVE) return false;
        for (int i = 0; i < d.objectives().size(); i++) if (progress(p, d, e, i) < d.objectives().get(i).count()) return false;
        return true;
    }

    /** 目標 i の今の数(deliver は持ち物の数)。 */
    public static int progress(ServerPlayer p, QuestDef d, QuestLog.Entry e, int i) {
        QuestDef.Objective o = d.objectives().get(i);
        if ("deliver".equals(o.type())) return Math.min(o.count(), countItem(p, o.target()));
        return i < e.counts().size() ? Math.min(o.count(), e.counts().get(i)) : 0;
    }

    private static int countItem(ServerPlayer p, String id) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        return com.mmmo.pouch.PouchStore.count(p, item);   // ポーチの中も数える(2026-12-07)
    }

    // ---- 受ける・報告する

    public static boolean accept(ServerPlayer p, String id) {
        return accept(p, id, false);
    }

    /** 受けられるレベル = 依頼の目安のレベル − この差(目安ちょうどで止めると話の流れが詰まりやすい。私の判断の初期値)。 */
    public static final int LEVEL_MARGIN = 2;

    /** 受けられる最低のレベル。 */
    public static int minLevel(QuestDef d) {
        // プレイヤーの上限は越えない(2026-12-09: Lv70 の「灰に沈む王」は最低 68 になり、上限 60 では受けられなかった)
        return Math.max(1, Math.min(d.level() - LEVEL_MARGIN, Baseline.data().levelCap()));
    }

    /** 本人のレベルが受けられる最低のレベルに届いているか(受ける条件。Wynncraft の最低レベル。依頼者の決定 2026-11-17)。 */
    public static boolean levelOk(ServerPlayer p, String id) {
        QuestDef d = QuestDefs.of(id);
        return d != null && Progression.get(p).level() >= minLevel(d);
    }

    /** レベルが足りない知らせ。 */
    public static void tellLevel(ServerPlayer p, String id) {
        QuestDef d = QuestDefs.of(id);
        if (d != null) p.sendSystemMessage(Component.translatable("mmmo.quest.need_level", Component.translatable(QuestDef.nameKey(id)), minLevel(d)));
    }

    /** レベルを見ずに受ける(隠し依頼: 条件を満たすとその場で始まる)。 */
    public static boolean acceptAnyLevel(ServerPlayer p, String id) {
        return accept(p, id, false, false);
    }

    /** force = 前の依頼・章の条件を見ない(確認用のコマンド。依頼者の指示 2026-11-16)。受けている最中の物は受け直さない。 */
    public static boolean accept(ServerPlayer p, String id, boolean force) {
        return accept(p, id, force, !force);
    }

    private static boolean accept(ServerPlayer p, String id, boolean force, boolean checkLevel) {
        if (force ? QuestDefs.of(id) == null || log(p).state(id) == QuestLog.ACTIVE : !canAccept(p, id)) return false;
        if (checkLevel && !levelOk(p, id)) {
            tellLevel(p, id);
            return false;
        }
        QuestDef d = QuestDefs.of(id);
        List<Integer> counts = new ArrayList<>();
        for (int i = 0; i < d.objectives().size(); i++) counts.add(0);
        save(p, log(p).with(id, new QuestLog.Entry(QuestLog.ACTIVE, counts)));
        p.sendSystemMessage(Component.translatable("mmmo.quest.accepted", Component.translatable(QuestDef.nameKey(id))));
        com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.QUEST_ACCEPT);
        // 受けた時に持ち物で満たしている依頼(deliver)もその場で終える
        if (autoComplete(d) && ready(p, id)) complete(p, id);
        return true;
    }

    // ---- 勧められた依頼・やめる(依頼者の指示 2026-11-17)

    /** 会話で勧められた(受けるの選択肢を見せた)依頼を覚える。断っても、後でメニューから受けられる。 */
    public static void offered(ServerPlayer p, String id, String npc) {
        if (QuestDefs.of(id) == null || log(p).offered().containsKey(id)) return;
        save(p, log(p).offer(id, npc));
    }

    /** メニューから受ける(一度勧められた依頼で、今受けられる物だけ)。 */
    public static boolean acceptOffered(ServerPlayer p, String id) {
        if (!log(p).offered().containsKey(id) || !canAccept(p, id)) return false;   // レベルは accept が見る
        return accept(p, id);
    }

    /** やめる(受けている依頼を、受ける前に戻す。数えた分は消える。勧められた依頼として残り、メニューか本人から受け直せる)。 */
    public static boolean abandon(ServerPlayer p, String id) {
        if (log(p).state(id) != QuestLog.ACTIVE) return false;
        QuestDef d = QuestDefs.of(id);
        QuestLog l = log(p).without(id);
        if (d != null) l = l.offer(id, d.turnIn());
        save(p, l);
        p.sendSystemMessage(Component.translatable("mmmo.quest.abandoned", Component.translatable(QuestDef.nameKey(id))));
        return true;
    }

    /** 満たしたその場で終える依頼か(メインでない依頼。依頼者の決定 2026-11-13: 報告に戻らない)。 */
    public static boolean autoComplete(QuestDef d) {
        return d.chapter() < 0;
    }

    /** 報告(目標を満たしていれば、渡す物を取り、報酬を渡して終える)。 */
    public static boolean complete(ServerPlayer p, String id) {
        return complete(p, id, false);
    }

    /** force = 目標を満たしていなくても終える(受けていなければ受けてから。渡す物は持っている分だけ取る。確認用のコマンド)。 */
    public static boolean complete(ServerPlayer p, String id, boolean force) {
        if (force) {
            if (QuestDefs.of(id) == null) return false;
            if (log(p).state(id) != QuestLog.ACTIVE) {
                if (!accept(p, id, true)) return false;
                if (log(p).state(id) == QuestLog.DONE) return true;   // 受けた時にその場で終わった
            }
        } else if (!ready(p, id)) return false;
        QuestDef d = QuestDefs.of(id);
        for (QuestDef.Objective o : d.objectives()) {
            if (!"deliver".equals(o.type())) continue;
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(o.target()));
            com.mmmo.pouch.PouchStore.take(p, item, Math.min(o.count(), com.mmmo.pouch.PouchStore.count(p, item)));   // 持ち物 → ポーチの順(2026-12-07)
        }
        QuestLog.Entry e = log(p).quests().get(id);
        save(p, log(p).with(id, new QuestLog.Entry(QuestLog.DONE, e.counts())));
        // 親交: 依頼人の依頼を終えると上がる
        com.mmmo.npc.Affinity.add(p, d.turnIn(), com.mmmo.npc.Affinity.QUEST);
        Secrets.onComplete(p, id);
        com.mmmo.trophy.Trophies.onQuest(p);   // 記念品(隠し依頼を全部)
        com.mmmo.party.Clans.onQuest(p);   // クランの経験値(2026-11-23)
        // パッシブの通常の枠を開く依頼(2026-11-23)
        if (com.mmmo.passive.Passives.SLOT_QUESTS.contains(id)) {
            p.sendSystemMessage(Component.translatable("mmmo.passive.slot_opened", com.mmmo.passive.Passives.slots(p, com.mmmo.passive.PassiveDef.NORMAL)));
            com.mmmo.passive.Passives.sync(p);
        }
        long exp = rewardExp(d);
        p.sendSystemMessage(Component.translatable("mmmo.quest.completed", Component.translatable(QuestDef.nameKey(id)), exp));
        com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.QUEST_COMPLETE);
        if (exp > 0) Progression.addExp(p, exp);
        long vel = rewardVel(d);
        if (vel > 0) {
            com.mmmo.economy.Money.add(p, vel);
            p.sendSystemMessage(Component.translatable("mmmo.quest.reward_vel", vel));
        }
        // 品の報酬(入っていない MOD の品は飛ばす)
        for (String itemId : d.items()) {
            net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(itemId));
            if (item == net.minecraft.world.item.Items.AIR) continue;
            net.minecraft.world.item.ItemStack s = new net.minecraft.world.item.ItemStack(item);
            p.sendSystemMessage(Component.translatable("mmmo.quest.reward_item", s.getHoverName()));
            if (!p.getInventory().add(s)) p.drop(s, false);
        }
        return true;
    }

    /** 報酬のヴェル(基準表から。経験値と同じ割合)。 */
    public static long rewardVel(QuestDef d) {
        return Baseline.questVel(Baseline.data(), d.level(), d.expRatio());
    }

    /** 報酬の経験値(基準表から。依頼のレベルが上限以上の時は上限の手前のレベルの量: 上限では次のレベルが無く 0 になるため。2026-12-01)。 */
    public static long rewardExp(QuestDef d) {
        return Math.round(Baseline.expBase(Math.min(d.level(), Baseline.data().levelCap() - 1)) * d.expRatio());   // 後半の重さを掛けない(2026-12-18)
    }

    // ---- 数える

    /** 目標を数える(種類と対象が合う、受けている依頼の目標を +n)。報告できるようになったら知らせる。 */
    public static void count(ServerPlayer p, String type, String target, int n) {
        QuestLog log = log(p);
        boolean changed = false;
        List<String> finish = new ArrayList<>();
        for (var en : log.quests().entrySet()) {
            if (en.getValue().state() != QuestLog.ACTIVE) continue;
            QuestDef d = QuestDefs.of(en.getKey());
            if (d == null) continue;
            boolean wasReady = ready(p, en.getKey());
            List<Integer> counts = new ArrayList<>(en.getValue().counts());
            while (counts.size() < d.objectives().size()) counts.add(0);
            boolean hit = false;
            for (int i = 0; i < d.objectives().size(); i++) {
                QuestDef.Objective o = d.objectives().get(i);
                if (!o.type().equals(type) || !o.target().equals(target) || counts.get(i) >= o.count()) continue;
                counts.set(i, Math.min(o.count(), counts.get(i) + n));
                hit = true;
                p.displayClientMessage(Component.translatable("mmmo.quest.progress", Component.translatable(QuestDef.nameKey(en.getKey())), counts.get(i), o.count()), true);
                com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.QUEST_PROGRESS);
            }
            if (!hit) continue;
            log = log.with(en.getKey(), new QuestLog.Entry(QuestLog.ACTIVE, List.copyOf(counts)));
            changed = true;
            p.setData(ModAttachments.QUESTS, log);
            if (!wasReady && ready(p, en.getKey())) {
                if (autoComplete(d)) finish.add(en.getKey());
                else {
                    p.sendSystemMessage(Component.translatable("mmmo.quest.ready", Component.translatable(QuestDef.nameKey(en.getKey()))));
                    com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.QUEST_READY);
                }
            }
        }
        if (changed) sync(p);
        for (String id : finish) complete(p, id);
    }

    // ---- 選んで渡す・嘘を当てる(2026-12-24)

    private static int objective(QuestDef d, String type) {
        for (int i = 0; i < d.objectives().size(); i++) if (d.objectives().get(i).type().equals(type)) return i;
        return -1;
    }

    /** k 番目の選び方の物を持っているか。 */
    public static boolean canGive(ServerPlayer p, String id, int k) {
        QuestDef d = QuestDefs.of(id);
        if (d == null || log(p).state(id) != QuestLog.ACTIVE || k < 0 || k >= d.options().size()) return false;
        for (var g : d.options().get(k).give().entrySet()) if (countItem(p, g.getKey()) < g.getValue()) return false;
        return true;
    }

    /** k 番目の物を渡して、その品をもらい、依頼を終える。 */
    public static boolean give(ServerPlayer p, String id, int k) {
        if (!canGive(p, id, k)) return false;
        QuestDef d = QuestDefs.of(id);
        QuestDef.Option o = d.options().get(k);
        for (var g : o.give().entrySet()) com.mmmo.pouch.PouchStore.take(p, BuiltInRegistries.ITEM.get(ResourceLocation.parse(g.getKey())), g.getValue());
        java.util.Map<String, Integer> gifts = new java.util.LinkedHashMap<>();
        for (String s : o.gift()) gifts.merge(s, 1, Integer::sum);
        for (var g : gifts.entrySet()) {
            net.minecraft.world.item.ItemStack s = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(g.getKey())), g.getValue());
            if (s.isEmpty()) continue;
            p.sendSystemMessage(Component.translatable("mmmo.quest.reward_item", Component.translatable("mmmo.quest.stack", s.getHoverName(), g.getValue())));
            if (!p.getInventory().add(s)) p.drop(s, false);
        }
        set(p, id, objective(d, "choose"), 1);
        return true;
    }

    /** 話を聞く人の全員から聞いたか。 */
    public static boolean heard(ServerPlayer p, String id) {
        QuestDef d = QuestDefs.of(id);
        QuestLog.Entry e = log(p).quests().get(id);
        if (d == null || e == null || e.state() != QuestLog.ACTIVE) return false;
        for (int i = 0; i < d.objectives().size(); i++) if ("talk".equals(d.objectives().get(i).type()) && progress(p, d, e, i) < d.objectives().get(i).count()) return false;
        return true;
    }

    /** 嘘をついた人を答える。外れたら、もう一度聞いて回る。 */
    public static boolean answer(ServerPlayer p, String id, int k) {
        if (!heard(p, id)) return false;
        QuestDef d = QuestDefs.of(id);
        if (k == d.answer()) {
            set(p, id, objective(d, "answer"), 1);
            return true;
        }
        p.sendSystemMessage(Component.translatable("mmmo.quest.wrong"));
        for (int i = 0; i < d.objectives().size(); i++) if ("talk".equals(d.objectives().get(i).type())) set(p, id, i, 0);
        return false;
    }

    /** 目標 i の数を決める(依頼の場面 Scenes。やり直しで減ることもある)。満たせば、その場で終える依頼は終える。 */
    public static void set(ServerPlayer p, String id, int i, int n) {
        QuestLog.Entry e = log(p).quests().get(id);
        QuestDef d = QuestDefs.of(id);
        if (d == null || e == null || e.state() != QuestLog.ACTIVE) return;
        List<Integer> counts = new ArrayList<>(e.counts());
        while (counts.size() < d.objectives().size()) counts.add(0);
        int to = Math.clamp(n, 0, d.objectives().get(i).count());
        if (counts.get(i) == to) return;
        boolean up = counts.get(i) < to;
        counts.set(i, to);
        save(p, log(p).with(id, new QuestLog.Entry(QuestLog.ACTIVE, List.copyOf(counts))));
        if (up && !QuestScene.GUARD.equals(d.objectives().get(i).type())) com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.QUEST_PROGRESS);
        if (!ready(p, id)) return;
        if (autoComplete(d)) complete(p, id);
        else p.sendSystemMessage(Component.translatable("mmmo.quest.ready", Component.translatable(QuestDef.nameKey(id))));
    }

    /** 謎解き(相手を伏せた目標。隠者の問答): 答えなら数え、違えばそう知らせる。 */
    public static void riddle(ServerPlayer p, String dead) {
        boolean asked = false, right = false;
        for (var en : log(p).quests().entrySet()) {
            QuestDef d = en.getValue().state() == QuestLog.ACTIVE ? QuestDefs.of(en.getKey()) : null;
            if (d == null || ready(p, en.getKey())) continue;
            for (QuestDef.Objective o : d.objectives()) if (RIDDLE.equals(o.type())) {
                asked = true;
                right |= o.target().equals(dead);
            }
        }
        if (right) count(p, RIDDLE, dead, 1);
        else if (asked) p.displayClientMessage(Component.translatable("mmmo.quest.riddle.wrong"), true);
    }

    public static final String RIDDLE = "riddle";

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide) return;
        // 継続の傷(毒・出血・燃焼)で倒れた時は、最後に傷を与えたプレイヤー(敵の経験値と同じ)
        ServerPlayer p = event.getSource().getEntity() instanceof ServerPlayer sp ? sp : dead.getKillCredit() instanceof ServerPlayer kc ? kc : null;
        if (p == null) return;
        // 近くの仲間の全員に数える(経験値と同じ範囲。P2b)
        for (ServerPlayer member : com.mmmo.party.Parties.sharing(p)) riddle(member, com.mmmo.mob.Variants.countsAs(dead).toString());
        for (ServerPlayer member : com.mmmo.party.Parties.sharing(p)) count(member, "kill", com.mmmo.mob.Variants.countsAs(dead).toString(),
                member == p ? com.mmmo.desaria.Breaks.kills(p, dead) : 1);   // デザリアの決まり破り「死の継承」(武器): 倒した本人は 2 回分
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % REACH_INTERVAL != 0) return;
        QuestLog log = log(p);
        for (var en : log.quests().entrySet()) {
            if (en.getValue().state() != QuestLog.ACTIVE) continue;
            QuestDef d = QuestDefs.of(en.getKey());
            if (d == null) continue;
            for (QuestDef.Objective o : d.objectives()) {
                if (!"reach".equals(o.type())) continue;
                double dx = p.getX() - o.x(), dz = p.getZ() - o.z();
                if (dx * dx + dz * dz <= (double) o.radius() * o.radius()) count(p, "reach", o.target(), 1);
            }
        }
        // 持ち物で満たした、満たしたその場で終える依頼(deliver)を終える
        List<String> finish = new ArrayList<>();
        for (var en : log(p).quests().entrySet()) {
            QuestDef d = QuestDefs.of(en.getKey());
            if (d != null && en.getValue().state() == QuestLog.ACTIVE && autoComplete(d) && ready(p, en.getKey())) finish.add(en.getKey());
        }
        for (String id : finish) complete(p, id);
        // 持ち物で満たす目標(deliver)は、持ち物が変わると数が変わるので、時々送り直す
        if (p.tickCount % (REACH_INTERVAL * 5) == 0) sync(p);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }

    /** 受けている依頼と進み具合を本人へ送る。 */
    public static void sync(ServerPlayer p) {
        if (p.connection == null) return;
        List<QuestSyncPayload.Quest> out = new ArrayList<>();
        for (var en : log(p).quests().entrySet()) {
            if (en.getValue().state() != QuestLog.ACTIVE) continue;
            QuestDef d = QuestDefs.of(en.getKey());
            if (d == null) continue;
            List<QuestSyncPayload.Goal> goals = new ArrayList<>();
            for (int i = 0; i < d.objectives().size(); i++) {
                QuestDef.Objective o = d.objectives().get(i);
                int have = progress(p, d, en.getValue(), i);
                net.minecraft.core.BlockPos at = QuestScene.KINDS.contains(o.type()) ? Scenes.place(p, en.getKey(), have) : null;   // 場面は、今の所を指す
                goals.add(new QuestSyncPayload.Goal(o.type(), o.target(), have, o.count(), at == null ? o.x() : at.getX(), at == null ? o.z() : at.getZ()));
            }
            com.mmmo.npc.NpcDef to = com.mmmo.npc.NpcDefs.LOADER.get(com.mmmo.Mmmo.id(d.turnIn()));
            out.add(new QuestSyncPayload.Quest(en.getKey(), ready(p, en.getKey()), d.turnIn(), goals, to == null ? 0 : (int) Math.floor(to.x()), to == null ? 0 : (int) Math.floor(to.z()), new QuestSyncPayload.Reward(rewardExp(d), rewardVel(d))));
        }
        // 勧められて、まだ受けていない依頼(今受けられる物だけ。メニューから受ける)
        List<QuestSyncPayload.Offer> offers = new ArrayList<>();
        for (var en : log(p).offered().entrySet()) {
            QuestDef d = QuestDefs.of(en.getKey());
            if (d != null && canAccept(p, en.getKey())) offers.add(new QuestSyncPayload.Offer(en.getKey(), en.getValue(), minLevel(d), !levelOk(p, en.getKey()), rewardExp(d), rewardVel(d)));
        }
        offers.sort(java.util.Comparator.comparingInt(QuestSyncPayload.Offer::level).thenComparing(QuestSyncPayload.Offer::id));
        if (offers.size() > 64) offers = offers.subList(0, 64);
        // 終えた依頼(依頼の頁の一番下。隠し依頼も含む)
        List<String> done = new ArrayList<>();
        for (var en : log(p).quests().entrySet()) if (en.getValue().state() == QuestLog.DONE && QuestDefs.of(en.getKey()) != null) done.add(en.getKey());
        done.sort(java.util.Comparator.comparingInt((String id) -> QuestDefs.of(id).level()).thenComparing(id -> id));
        if (done.size() > 512) done = done.subList(0, 512);
        PacketDistributor.sendToPlayer(p, new QuestSyncPayload(out, chapter(log(p)), offers, done));
    }
}
