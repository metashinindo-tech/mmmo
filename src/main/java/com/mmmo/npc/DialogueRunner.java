package com.mmmo.npc;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * 会話の進行(判定は全部サーバー。クライアントは選んだ番号を送るだけ)。会話中の NPC は話す動きをする。
 * 離れすぎた(MAX_DIST)・NPC が居なくなったら会話を終える。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class DialogueRunner {

    public static final double MAX_DIST = 8;

    /** 会話中の記録: NPC の名前・実体・今の節・見せた選択肢(見せた番号 → 節の中の番号)。 */
    private record Session(String npc, @Nullable NpcEntity entity, String node, List<Integer> shown) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private DialogueRunner() {}

    /** 話しかけた。会話が始まれば true。 */
    public static boolean start(ServerPlayer p, String npc, @Nullable NpcEntity entity) {
        Dialogue d = Dialogues.of(npc);
        if (d == null) {
            Mmmo.LOGGER.error("NPC {} の会話が無い(data/mmmo/rpg/dialogues/{}.json)", npc, npc);
            return false;
        }
        QuestRunner.count(p, "talk", npc, 1);
        // 親交: その日に初めて話すと上がる・頼まれ事の報告と、確率で新しい頼まれ事
        Affinity.onTalk(p, npc);
        for (Dialogue.Entry e : d.entries()) {
            if (all(p, e.when())) {
                go(p, npc, entity, d, e.node());
                return true;
            }
        }
        return false;
    }

    /** 選んだ。 */
    public static void choose(ServerPlayer p, int index) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        Dialogue d = Dialogues.of(s.npc());
        Dialogue.Node node = d != null ? d.nodes().get(s.node()) : null;
        if (node == null || index < 0 || index >= s.shown().size()) {
            end(p);
            return;
        }
        Dialogue.Choice c = node.choices().get(s.shown().get(index));
        if (!all(p, c.when())) {
            end(p);
            return;
        }
        // レベルが足りない依頼は受けずに会話を閉じる(勧められた依頼として残り、メニューの「まだ受けられない」に出る。依頼者の決定 2026-11-17)
        for (String a : c.actions())
            if (a.startsWith("accept:") && QuestRunner.canAccept(p, a.substring(7)) && !QuestRunner.levelOk(p, a.substring(7))) {
                QuestRunner.tellLevel(p, a.substring(7));
                end(p);
                return;
            }
        for (String a : c.actions()) act(p, a);
        if (c.next().isPresent()) go(p, s.npc(), s.entity(), d, c.next().get());
        else end(p);
    }

    private static void go(ServerPlayer p, String npc, @Nullable NpcEntity entity, Dialogue d, String nodeId) {
        Dialogue.Node node = d.nodes().get(nodeId);
        if (node == null) {
            Mmmo.LOGGER.error("会話 {} の節 {} が無い", npc, nodeId);
            end(p);
            return;
        }
        for (String a : node.actions()) act(p, a);
        List<Integer> shown = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        String reward = "";
        for (int i = 0; i < node.choices().size(); i++) {
            if (all(p, node.choices().get(i).when())) {
                shown.add(i);
                texts.add(node.choices().get(i).text());
                // 受けるの選択肢を見せた依頼は「勧められた」として覚える(断っても後でメニューから受けられる。依頼者の指示 2026-11-17)
                for (String a : node.choices().get(i).actions()) if (a.startsWith("accept:")) {
                    QuestRunner.offered(p, a.substring(7), npc);
                    // 受ける前に報酬を見せる(依頼者の指示 2026-11-21)
                    com.mmmo.quest.QuestDef q = com.mmmo.quest.QuestDefs.of(a.substring(7));
                    if (q != null && reward.isEmpty()) reward = QuestRunner.rewardExp(q) + "," + QuestRunner.rewardVel(q);
                }
            }
        }
        Session old = SESSIONS.put(p.getUUID(), new Session(npc, entity, nodeId, List.copyOf(shown)));
        if (entity != null) entity.setTalking(true);
        if (old != null && old.entity() != null && old.entity() != entity) old.entity().setTalking(false);
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new DialoguePayload(npc, node.text(), texts, reward));
    }

    public static void end(ServerPlayer p) {
        Session s = SESSIONS.remove(p.getUUID());
        if (s != null && s.entity() != null && SESSIONS.values().stream().noneMatch(o -> o.entity() == s.entity())) s.entity().setTalking(false);
        if (p.connection != null) PacketDistributor.sendToPlayer(p, DialoguePayload.close());
    }

    /** 今の会話の節(テスト用。会話中でなければ null)。 */
    @Nullable
    public static String currentNode(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s != null ? s.node() : null;
    }

    // ---- 条件と行い

    static boolean all(ServerPlayer p, List<String> conds) {
        for (String c : conds) if (!test(p, c)) return false;
        return true;
    }

    static boolean test(ServerPlayer p, String c) {
        if (c.equals("no_class")) return !Progression.get(p).hasClass();
        if (c.equals("has_class")) return Progression.get(p).hasClass();
        if (c.equals("has_job")) return !Progression.get(p).job().isEmpty();
        if (c.equals("chara_open")) return com.mmmo.playerclass.Characters.open(p);   // キャラの枠(2026-11-29)
        int k = c.indexOf(':');
        if (k < 0) return false;
        String kind = c.substring(0, k), id = c.substring(k + 1);
        int st = QuestRunner.log(p).state(id);
        return switch (kind) {
            case "quest_none" -> st == 0;
            case "quest_can" -> QuestRunner.canAccept(p, id);
            case "quest_locked" -> st == 0 && !QuestRunner.canAccept(p, id);   // まだ受けられない(地域の最後の依頼はボスの依頼が先。2026-12-10)
            case "quest_active" -> st == QuestLog.ACTIVE && !QuestRunner.ready(p, id);
            case "quest_ready" -> QuestRunner.ready(p, id);
            case "quest_done" -> st == QuestLog.DONE;
            case "heard" -> QuestRunner.heard(p, id);   // 嘘を当てる依頼(2026-12-24)
            case "can_give" -> QuestRunner.canGive(p, id.substring(0, id.indexOf(':')), parseInt(id.substring(id.indexOf(':') + 1)));   // 選んで渡す依頼: can_give:依頼:番号
            // 上級職(2026-11-14)
            case "level_at_least" -> Progression.get(p).level() >= parseInt(id);
            case "class_is" -> Progression.get(p).classId().equals(id);
            case "job_not" -> !Progression.get(p).job().equals(id);
            default -> {
                Mmmo.LOGGER.error("会話の条件 {} は無い", c);
                yield false;
            }
        };
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    static void act(ServerPlayer p, String a) {
        if (a.equals("guide")) {
            if (!p.getInventory().hasAnyMatching(s -> s.is(ModItems.GUIDE_BOOK.get()))) p.getInventory().add(new ItemStack(ModItems.GUIDE_BOOK.get()));
            return;
        }
        int k = a.indexOf(':');
        String kind = k < 0 ? a : a.substring(0, k), id = k < 0 ? "" : a.substring(k + 1);
        switch (kind) {
            case "class" -> Progression.assignClass(p, id);
            case "chara" -> {   // キャラの枠(2026-11-29): chara:unlock(2 つ目の枠を開く)/ chara:swap(もう一方のキャラに替わる)/ chara:menu(選ぶ画面)
                if (id.equals("unlock")) com.mmmo.playerclass.Characters.unlock(p);
                else if (id.equals("swap")) com.mmmo.playerclass.Characters.swap(p);
                else if (id.equals("menu")) com.mmmo.playerclass.Characters.menu(p);   // キャラを選ぶ画面
            }
            case "accept" -> QuestRunner.accept(p, id);
            case "complete" -> QuestRunner.complete(p, id);
            case "give" -> QuestRunner.give(p, id.substring(0, id.indexOf(':')), parseInt(id.substring(id.indexOf(':') + 1)));
            case "answer" -> QuestRunner.answer(p, id.substring(0, id.indexOf(':')), parseInt(id.substring(id.indexOf(':') + 1)));
            case "shop" -> com.mmmo.economy.Shops.open(p, id);
            case "record" -> com.mmmo.world.Records.open(p, id);
            case "ferry" -> com.mmmo.world.Ferry.act(p, id);
            case "ashferry" -> com.mmmo.world.AshFerry.act(p, id);   // 灰の湖を渡る舟(2026-11-30)
            case "skiff" -> com.mmmo.world.Shipwright.act(p, id);
            case "ward" -> com.mmmo.craft.Apothecary.act(p, id);
            case "board" -> com.mmmo.guild.Guild.open(p, id);
            case "bank" -> com.mmmo.economy.Bank.open(p);   // 倉庫の頁と素材倉庫の画面(2026-11-15)
            case "casino" -> com.mmmo.casino.Casino.openCounter(p, "prize".equals(id) ? com.mmmo.casino.Casino.VIEW_PRIZE : com.mmmo.casino.Casino.VIEW_EXCHANGE);   // カジノの両替所・景品交換所(2026-11-21)
            case "market" -> com.mmmo.economy.market.Market.open(p);   // 交易場(係と話して開く。2026-11-20)
            case "mount_fuse" -> com.mmmo.mount.Mounts.fuse(p);
            case "respec_quote" -> com.mmmo.economy.Respec.quote(p);
            case "respec" -> com.mmmo.economy.Respec.run(p);
            case "arena" -> com.mmmo.arena.Arena.act(p, id);
            case "ruins" -> com.mmmo.world.ruins.Ruins.act(p, id);   // 変遷する遺跡(2026-12-24)
            case "town" -> com.mmmo.economy.TownServices.act(p, id);
            case "inn" -> com.mmmo.economy.Inn.rest(p, id);
            case "house" -> com.mmmo.economy.Estate.act(p, id);
            case "exchange" -> com.mmmo.world.DungeonKeys.act(p, id);
            case "home" -> com.mmmo.economy.Inn.restHome(p);
            case "fishlog" -> com.mmmo.fishing.Fishing.openLog(p);   // 釣りの記録(漁師カイ。2026-11-17)
            case "job" -> com.mmmo.playerclass.JobChange.take(p, id);
            case "job_quote" -> com.mmmo.playerclass.JobChange.quote(p);
            case "glacie_town" -> com.mmmo.economy.GlacieTownServices.act(p, id);
            default -> Mmmo.LOGGER.error("会話の行い {} は無い", a);
        }
    }

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0) return;
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || s.entity() == null) return;
        if (!s.entity().isAlive() || s.entity().distanceToSqr(p) > MAX_DIST * MAX_DIST) end(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Session s = SESSIONS.remove(event.getEntity().getUUID());
        if (s != null && s.entity() != null) s.entity().setTalking(false);
    }
}
