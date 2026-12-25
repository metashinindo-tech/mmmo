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

/** 第4章(ノクト湿地)の依頼と NPC: NPC の立つ所と到達性、メイン 7 件を会話と目標だけで通す、依頼の数。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NoctStoryGameTests {

    static final List<String> MAIN = List.of("noct_call", "black_coins", "ferry_lanterns", "bitter_remedy", "peat_dead", "grave_names", "dead_city_toll");

    /** ノクトの NPC は全員、立てる所に居て、一番近い転移地点から歩いて行ける。役目(地図の印)がある。 */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void noctNpcsStandAndAreReachable(GameTestHelper helper) {
        int n = 0;
        for (var e : NpcDefs.LOADER.all().entrySet()) {
            NpcDef d = e.getValue();
            if (Continent.regionAt(d.x(), d.z()) != Continent.Region.NOCTE || "inn".equals(d.role()) || "exchange".equals(d.role())) continue;   // 宿屋の主人は InnGameTests、交換屋は DungeonKeyGameTests
            if (com.mmmo.world.AshFerryLayout.outerSite(d.x(), d.z())) continue;   // 灰湖の渡し(終章。町の外の渡し場。AshFerryGameTests)
            n++;
            String id = e.getKey().getPath();
            T.check(WorldShape.open(d.x(), d.y(), d.z()), id + " の立つ所が塞がっている: " + d.x() + ", " + d.y() + ", " + d.z());
            T.check(NpcDef.ROLES.contains(d.role()), id + " の役目: " + d.role());
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.NOCTE && (near == null || tp.dist(d.x(), d.z()) < near.dist(d.x(), d.z()))) near = tp;
            T.check(near != null && near.dist(d.x(), d.z()) < 80, id + " の近くに転移地点が無い");
            T.check(Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), d.x(), d.z(), 0) >= 0, near.id() + " から " + id + " へ歩いて行けない");
        }
        T.check(n == 33, "ノクトの NPC の数: " + n);   // 装飾品屋リョウを外した(2026-11-16)・交易場のアキホ(2026-11-20)・記録係フミ(2026-11-21)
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

    /** 第3章までを終えた人が、受付カナエから第4章を受け、メイン 7 件を会話と目標だけで通せる。報告の後は次の依頼の話へ続く。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void chapterFourByDialogue(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "noct");
        com.mmmo.playerclass.Progression.setLevel(p, 99);   // 依頼の最低レベルを外す(話の流れを見るテスト。2026-11-17)
        Progression.assignClass(p, ClassDefs.KNIGHT);
        T.check(!QuestRunner.canAccept(p, "noct_call"), "前の章の前に第4章を受けられる");
        QuestLog log = QuestRunner.log(p);
        for (var e : QuestDefs.LOADER.all().entrySet()) {
            int c = e.getValue().chapter();
            if (c >= 0 && c < 4) log = log.with(e.getKey().getPath(), new QuestLog.Entry(QuestLog.DONE, List.of()));
        }
        p.setData(ModAttachments.QUESTS, log);
        for (String q : MAIN) T.check(QuestDefs.of(q) != null && QuestDefs.of(q).chapter() == 4, q + " が第4章のメインでない");
        // 1 沼の都の弔い: カナエ → 都に着く → ヒノエ
        talk(p, "kanae");
        pick(p, "noct_call_brief", 0);
        QuestRunner.count(p, "reach", "noctia", 1);
        talk(p, "hinoe");
        pick(p, "noct_call_done", 0);
        pick(p, "noct_call_thanks", 0);
        // 2 黒ずむ渡し賃: ヒノエ → 棺の亀 4 → サダ
        pick(p, "black_coins_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:coffin_turtle", 4);
        talk(p, "sada");
        pick(p, "black_coins_done", 0);
        pick(p, "black_coins_thanks", 0);
        // 3 迷う灯: サダ → 灯り鷺 5 → アシオ
        pick(p, "ferry_lanterns_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:lantern_heron", 5);
        talk(p, "ashio");
        pick(p, "ferry_lanterns_done", 0);
        pick(p, "ferry_lanterns_thanks", 0);
        // 4 澱の毒: アシオ → 蛙の目玉 4 → ヨモギ
        pick(p, "bitter_remedy_brief", 0);
        T.check(!QuestRunner.ready(p, "bitter_remedy"), "目玉なしで満たした");
        p.getInventory().add(new ItemStack(ModItems.TOAD_EYE.get(), 4));
        talk(p, "yomogi");
        pick(p, "bitter_remedy_done", 0);
        T.check(p.getInventory().countItem(ModItems.TOAD_EYE.get()) == 0, "蛙の目玉を渡していない");
        pick(p, "bitter_remedy_thanks", 0);
        // 5 死ねない屍人: ヨモギ → 泥炭の屍人 4 → ヤナギ
        pick(p, "peat_dead_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:peat_walker", 4);
        talk(p, "yanagi");
        pick(p, "peat_dead_done", 0);
        pick(p, "peat_dead_thanks", 0);
        // 6 名を失った骨: ヤナギ → 水草の抱き手 4 → ホウジ
        pick(p, "grave_names_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:weed_embracer", 4);
        talk(p, "houji");
        RegionBossGateGameTests.clearBosses(p, "dead_city_toll");   // 最後の依頼はノクテのボスの依頼が先(2026-12-10)
        pick(p, "grave_names_done", 0);
        T.check(!QuestRunner.mainDone(QuestRunner.log(p), 4), "7 件目が残っているのに第4章が終わった扱い");
        pick(p, "grave_names_thanks", 0);
        // 7 死者の都の渡し賃: ホウジ → 都へ入り大蛇を倒す → ヒノエ(都と主は DeadCityGameTests)
        pick(p, "dead_city_toll_brief", 0);
        T.check(QuestRunner.log(p).state("dead_city_toll") == QuestLog.ACTIVE, "死者の都の渡し賃を受けられない");
        QuestRunner.count(p, "reach", "dead_city", 1);
        QuestRunner.count(p, "kill", "mmmo:coin_serpent", 1);
        talk(p, "hinoe");
        pick(p, "dead_city_toll_done", 0);
        for (String q : MAIN) T.check(QuestRunner.log(p).state(q) == QuestLog.DONE, q + " が終わっていない");
        T.check(QuestRunner.mainDone(QuestRunner.log(p), 4), "第4章のメインが全部終わった扱いにならない");
        // サブ: カナエから受けられる(沼の都の弔いを終えた後)
        talk(p, "kanae");
        pick(p, "marsh_patrol_brief", 0);
        T.check(QuestRunner.log(p).state("marsh_patrol") == QuestLog.ACTIVE, "棺の沼の見回りを受けられない");
        DialogueRunner.end(p);
        helper.succeed();
    }

    /** 第4章の依頼の数(メイン 7・サブ 37 = 20 + 館 1 + 村の限定 16)。目標のある所は全部ノクトで、目安のレベルはノクトの幅の中。 */
    @GameTest(template = "empty")
    public static void chapterFourQuestCounts(GameTestHelper helper) {
        int main = 0, sub = 0;
        for (var e : QuestDefs.LOADER.all().entrySet()) {
            if (e.getKey().getPath().startsWith("boss_")) continue;   // ギルドのボス討伐の依頼(2026-12-08。受付から受ける別の枠)
            QuestDef d = e.getValue();
            boolean noct = d.objectives().stream().allMatch(o -> QuestRunner.RIDDLE.equals(o.type()) || Continent.regionAt(o.x(), o.z()) == Continent.Region.NOCTE);
            if (!noct || d.chapter() == 5) continue;   // 終章の依頼(渡し場と灯の材料はノクトにある。AshFerryGameTests)
            T.check(d.level() >= 40 && d.level() <= 50, e.getKey().getPath() + " の目安のレベル: " + d.level());
            if (d.chapter() == 4) main++;
            else sub++;
        }
        T.check(main == 7 && sub == 37, "ノクトの依頼の数: メイン " + main + " サブ " + sub);
        helper.succeed();
    }

    /** 村の限定の依頼(ミナモ): 網元ミオから受け、湖の 3 か所に網を入れると終わり、ミオが終わった後の話から続きを紹介する。鈴を渡し守へ届けると次へ続く。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "noct_extra")
    public static void minamoRelicChain(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "minamo");
        com.mmmo.playerclass.Progression.setLevel(p, 99);   // 依頼の最低レベルを外す(話の流れを見るテスト。2026-11-17)
        Progression.assignClass(p, ClassDefs.KNIGHT);
        QuestLog log = QuestRunner.log(p);
        for (var e : QuestDefs.LOADER.all().entrySet()) {
            int c = e.getValue().chapter();
            if (c >= 0 && c < 4) log = log.with(e.getKey().getPath(), new QuestLog.Entry(QuestLog.DONE, List.of()));
        }
        for (String q : List.of("noct_call", "black_coins")) log = log.with(q, new QuestLog.Entry(QuestLog.DONE, List.of()));
        p.setData(ModAttachments.QUESTS, log);
        talk(p, "mio");
        pick(p, "minamo_relic_1_brief", 0);
        T.check(QuestRunner.log(p).state("minamo_relic_1") == QuestLog.ACTIVE, "沈んだ村の網を受けられない");
        for (String spot : List.of("minamo_net_a", "minamo_net_b", "minamo_net_c")) QuestRunner.count(p, "reach", spot, 1);
        T.check(QuestRunner.log(p).state("minamo_relic_1") == QuestLog.DONE, "網を 3 か所に入れても終わらない");
        talk(p, "mio");
        pick(p, "minamo_relic_1_after", 0);
        pick(p, "minamo_relic_2_brief", 0);
        talk(p, "sada");
        T.check(QuestRunner.log(p).state("minamo_relic_2") == QuestLog.DONE, "鈴を届けても終わらない");
        // メインの紹介は、サブの後日談や紹介に塞がれない(総点検 2026-11-15: 渡し守サダは次のメイン「迷う灯」の依頼人)
        T.check("ferry_lanterns_brief".equals(DialogueRunner.currentNode(p)), "サブを終えた後、メインの紹介が出ない: " + DialogueRunner.currentNode(p));
        // メインを終えた後は後日談(続きの「名の刻まれた指輪」はまだ受けられないので、ほかのサブへ進む選択肢だけ)
        p.setData(ModAttachments.QUESTS, QuestRunner.log(p).with("ferry_lanterns", new QuestLog.Entry(QuestLog.DONE, List.of())));
        talk(p, "sada");
        T.check("minamo_relic_2_after_plain".equals(DialogueRunner.currentNode(p)), "渡し守の後日談が出ない: " + DialogueRunner.currentNode(p));
        DialogueRunner.end(p);
        helper.succeed();
    }

    /** 隠者の問答: 8 つが順に続く(前の問答を終えないと次を受けられない)。 */
    @GameTest(template = "empty", batch = "noct_extra")
    public static void hisokaQuestionsChain(GameTestHelper helper) {
        for (int i = 1; i <= 8; i++) {
            QuestDef d = QuestDefs.of("hisoka_q" + i);
            T.check(d != null && d.turnIn().equals("gensai"), "hisoka_q" + i + " が無い");
            if (i > 1) T.check(d.requires().contains("hisoka_q" + (i - 1)), "hisoka_q" + i + " の前の問答");
        }
        helper.succeed();
    }

    /** 鐘守の当番(その場で守る): 円の中に居る間だけ 1 秒ごとに数が進む。屋根渡りの配達(時間内): 時間切れで受ける前に戻る。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "noct_extra")
    public static void bellAndRoofs(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "bell");
        com.mmmo.playerclass.Progression.setLevel(p, 99);   // 依頼の最低レベルを外す(話の流れを見るテスト。2026-11-17)
        Progression.assignClass(p, ClassDefs.KNIGHT);
        QuestLog log = QuestRunner.log(p);
        for (String q : List.of("noct_call", "black_coins", "ferry_lanterns", "bitter_remedy", "peat_dead")) log = log.with(q, new QuestLog.Entry(QuestLog.DONE, List.of()));
        p.setData(ModAttachments.QUESTS, log);
        T.check(QuestRunner.accept(p, "narikane_bell"), "鐘守の当番を受けられない");
        QuestDef bell = QuestDefs.of("narikane_bell");
        QuestDef.Objective o = bell.objectives().get(0);
        p.moveTo(o.x() + 40, 70, o.z());
        com.mmmo.quest.QuestEvents.defend(p);
        T.check(QuestRunner.progress(p, bell, QuestRunner.log(p).quests().get("narikane_bell"), 0) == 0, "円の外で数が進んだ");
        p.moveTo(o.x() + 0.5, 70, o.z() + 0.5);
        com.mmmo.quest.QuestEvents.defend(p);
        com.mmmo.quest.QuestEvents.defend(p);
        T.check(QuestRunner.progress(p, bell, QuestRunner.log(p).quests().get("narikane_bell"), 0) == 2, "円の中で数が進まない");
        T.check(com.mmmo.quest.QuestEvents.waveCount(p) > 0, "敵が寄ってこない");
        p.moveTo(o.x() + 80, 70, o.z());
        com.mmmo.quest.QuestEvents.defend(p);
        T.check(com.mmmo.quest.QuestEvents.waveCount(p) == 0, "円から遠く離れても、寄せた敵が残る");
        T.check(QuestRunner.accept(p, "oribe_roofs"), "屋根渡りの配達を受けられない");
        com.mmmo.quest.QuestEvents.timed(p);
        T.check(QuestRunner.log(p).state("oribe_roofs") == QuestLog.ACTIVE, "受けた直後に消えた");
        com.mmmo.quest.QuestEvents.expire(p, "oribe_roofs");
        T.check(QuestRunner.log(p).state("oribe_roofs") == 0 && QuestRunner.canAccept(p, "oribe_roofs"), "時間切れで受け直せない");
        helper.succeed();
    }
}
