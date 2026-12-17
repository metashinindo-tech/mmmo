package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.npc.DialogueRunner;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 第2章(カルム荒野)の依頼と NPC: NPC の立つ所と到達性、メイン 6 件を会話だけで通す、依頼の数とレベル。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CalmStoryGameTests {

    static final List<String> MAIN = List.of("calm_call", "false_coins", "bandit_den", "stolen_molds", "coin_crest", "ruin_gate");

    /** カルムの NPC は全員、立てる所に居て、一番近いカルムの転移地点から歩いて行ける。役目(地図の印)がある。 */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void calmNpcsStandAndAreReachable(GameTestHelper helper) {
        int n = 0;
        for (var e : NpcDefs.LOADER.all().entrySet()) {
            NpcDef d = e.getValue();
            if (Continent.regionAt(d.x(), d.z()) != Continent.Region.CALM || "inn".equals(d.role()) || "exchange".equals(d.role())) continue;   // 宿屋の主人は InnGameTests、交換屋は DungeonKeyGameTests
            n++;
            String id = e.getKey().getPath();
            T.check(WorldShape.open(d.x(), d.y(), d.z()), id + " の立つ所が塞がっている: " + d.x() + ", " + d.y() + ", " + d.z());
            T.check(WorldShape.blockAt(d.x(), d.y() - 1, d.z()).blocksMotion(), id + " の足元が空: " + d.x() + ", " + d.y() + ", " + d.z());
            T.check(NpcDef.ROLES.contains(d.role()), id + " の役目: " + d.role());
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.CALM && (near == null || tp.dist(d.x(), d.z()) < near.dist(d.x(), d.z()))) near = tp;
            T.check(near != null && near.dist(d.x(), d.z()) < (id.equals("badr") ? 200 : 80), id + " の近くに転移地点が無い");   // 闘技場の受付は都の外
            T.check(Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), d.x(), d.z(), 0) >= 0, near.id() + " から " + id + " へ歩いて行けない");
        }
        T.check(n == 37, "カルムの NPC の数: " + n);   // 交易場のカリーム(2026-11-20)・漁師タムーズ(2026-12-13)
        helper.succeed();
    }

    private static void pick(ServerPlayer p, String expectNode, int choice) {
        T.check(expectNode.equals(DialogueRunner.currentNode(p)), "会話の節: " + DialogueRunner.currentNode(p) + "(期待 " + expectNode + ")");
        DialogueRunner.choose(p, choice);
    }

    private static void talk(ServerPlayer p, String npc) {
        DialogueRunner.end(p);
        T.check(DialogueRunner.start(p, npc, null), npc + " と話せない");
    }

    /** 第1章を終えた人が、セナから第2章を受け、メイン 6 件を会話と目標だけで通せる。報告の後は次の依頼の話へ続く。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void chapterTwoByDialogue(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "calm");
        com.mmmo.playerclass.Progression.setLevel(p, 99);   // 依頼の最低レベルを外す(話の流れを見るテスト。2026-11-17)
        Progression.assignClass(p, ClassDefs.KNIGHT);
        QuestLog log = QuestRunner.log(p);
        for (String q : List.of("guild_register", "slime_trouble", "wolf_fangs", "ranch_trouble", "woods_and_goblins", "goblin_fort", "gale_warden"))
            log = log.with(q, new QuestLog.Entry(QuestLog.DONE, List.of()));
        p.setData(ModAttachments.QUESTS, log);
        T.check(!QuestRunner.canAccept(p, "calm_call"), "第1章の前に第2章を受けられる");
        for (String q : List.of("elda_call", "spirit_plea", "hollow_village", "lost_wishes", "spore_roots", "queen_nest", "root_source"))
            log = log.with(q, new QuestLog.Entry(QuestLog.DONE, List.of()));
        p.setData(ModAttachments.QUESTS, log);
        for (String q : MAIN) T.check(QuestDefs.of(q) != null && QuestDefs.of(q).chapter() == 2, q + " が第2章のメインでない");
        // 1 荒野の取引: セナ → 都に着く → ハリド
        talk(p, "sena");
        pick(p, "calm_call_brief", 0);
        QuestRunner.count(p, "reach", "calmard", 1);
        talk(p, "khalid");
        pick(p, "calm_call_done", 0);
        pick(p, "calm_call_thanks", 0);
        // 2 偽の古銭: ジャミル・ヤスミン・古銭 5 → ハリド
        pick(p, "false_coins_brief", 0);
        for (String v : List.of("jamil", "yasmin")) {
            talk(p, v);
            T.check("clue_false_coins".equals(DialogueRunner.currentNode(p)), v + " が手がかりを話さない: " + DialogueRunner.currentNode(p));
        }
        T.check(!QuestRunner.ready(p, "false_coins"), "古銭なしで満たした");
        p.getInventory().add(new ItemStack(ModItems.OLD_COIN.get(), 5));
        talk(p, "khalid");
        pick(p, "false_coins_done", 0);
        T.check(p.getInventory().countItem(ModItems.OLD_COIN.get()) == 0, "古銭を渡していない");
        pick(p, "false_coins_thanks", 0);
        // 3 盗賊の拠点: タリク → 盗賊 6・盗賊頭 1 → タリク
        talk(p, "tariq");
        pick(p, "bandit_den_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:bandit", 6);
        QuestRunner.count(p, "kill", "mmmo:bandit_chief", 1);
        talk(p, "tariq");
        pick(p, "bandit_den_done", 0);
        pick(p, "bandit_den_thanks", 0);
        // 4 奪われた鋳型: 砦へ着く・首領を倒す・鋳型 1 → ザイド(依頼者の決定 2026-11-14: 砦を本筋に入れる)
        pick(p, "stolen_molds_brief", 0);
        QuestRunner.count(p, "reach", "bandit_fort", 1);
        QuestRunner.count(p, "kill", "mmmo:bandit_lord", 1);
        p.getInventory().add(new ItemStack(ModItems.COIN_MOLD.get(), 1));
        talk(p, "zayd");
        pick(p, "stolen_molds_done", 0);
        pick(p, "stolen_molds_thanks", 0);
        // 5 硬貨の紋の意味: ムラド・ナスラ → ザイド
        pick(p, "coin_crest_brief", 0);
        for (String v : List.of("murad", "nasra")) {
            talk(p, v);
            T.check("clue_coin_crest".equals(DialogueRunner.currentNode(p)), v + " が手がかりを話さない: " + DialogueRunner.currentNode(p));
        }
        talk(p, "zayd");
        pick(p, "coin_crest_done", 0);
        pick(p, "coin_crest_thanks", 0);
        // 6 遺跡の扉: 器の番人 3・扉 → オルハン
        pick(p, "ruin_gate_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:urn_guard", 3);
        QuestRunner.count(p, "reach", "selka_gate", 1);
        talk(p, "orhan");
        RegionBossGateGameTests.clearBosses(p, "shrine_depths");   // 最後の依頼はカルムのボスの依頼が先(2026-12-10)
        pick(p, "ruin_gate_done", 0);
        for (String q : MAIN) T.check(QuestRunner.log(p).state(q) == QuestLog.DONE, q + " が終わっていない");
        // 7 願いの大祭殿: 報告の後、そのままオルハンから受ける。大祭殿の奥へ行き、主(金の獅子。2026-11-22 に巨像から替えた)を鎮めて → オルハン
        T.check(!QuestRunner.mainDone(QuestRunner.log(p), 2), "7 件目が残っているのに第2章が終わった扱い");
        pick(p, "ruin_gate_thanks", 0);
        pick(p, "shrine_depths_brief", 0);
        QuestRunner.count(p, "reach", "wish_shrine", 1);
        QuestRunner.count(p, "kill", "mmmo:gold_lion", 1);
        talk(p, "orhan");
        pick(p, "shrine_depths_done", 0);
        T.check(QuestRunner.mainDone(QuestRunner.log(p), 2), "第2章のメインが全部終わった扱いにならない");
        // サブ: ライラから受けられる(荒野の取引の後)
        talk(p, "laila");
        pick(p, "calm_dune_patrol_brief", 0);
        T.check(QuestRunner.log(p).state("calm_dune_patrol") == QuestLog.ACTIVE, "砂丘の見回りを受けられない");
        DialogueRunner.end(p);
        helper.succeed();
    }

    /** 第2章の依頼の数(メイン 7・サブ 20)。目標のある所は全部カルムで、目安のレベルはカルムの幅の中。商人の雑貨は荒野の雑貨。 */
    @GameTest(template = "empty")
    public static void chapterTwoQuestCounts(GameTestHelper helper) {
        int main = 0, sub = 0;
        for (var e : QuestDefs.LOADER.all().entrySet()) {
            if (e.getKey().getPath().startsWith("boss_")) continue;   // ギルドのボス討伐の依頼(2026-12-08。受付から受ける別の枠)
            QuestDef d = e.getValue();
            if (com.mmmo.passive.Passives.SLOT_QUESTS.contains(e.getKey().getPath())) continue;   // パッシブの枠を開く依頼(最初の町のミラから。2026-11-23)
            if (e.getKey().getPath().startsWith("trial_")) continue;   // 転職の試練(レベル 30。相手をカルムの奥とグラシエの入口へ差し替えた 2026-12-09)
            boolean calm = d.objectives().stream().allMatch(o -> Continent.regionAt(o.x(), o.z()) == Continent.Region.CALM);
            if (!calm) continue;
            T.check(d.level() >= 20 && d.level() <= 30, e.getKey().getPath() + " の目安のレベル: " + d.level());
            if (d.chapter() == 2) main++;
            else sub++;
        }
        T.check(main == 7 && sub == 25, "カルムの依頼の数: メイン " + main + " サブ " + sub);
        helper.succeed();
    }
}
