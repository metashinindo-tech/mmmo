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

/** 第1章(エルダ大森林)の依頼と NPC: NPC の立つ所と到達性、メイン 6 件を会話だけで通す、サブの数。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class EldaStoryGameTests {

    static final List<String> MAIN = List.of("elda_call", "spirit_plea", "hollow_village", "lost_wishes", "spore_roots", "queen_nest");

    /** エルダの NPC は全員、立てる所に居て、一番近い転移地点から歩いて行ける。役目(地図の印)がある。 */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void eldaNpcsStandAndAreReachable(GameTestHelper helper) {
        int n = 0;
        for (var e : NpcDefs.LOADER.all().entrySet()) {
            NpcDef d = e.getValue();
            if (Continent.regionAt(d.x(), d.z()) != Continent.Region.ELDA || "inn".equals(d.role()) || "exchange".equals(d.role())) continue;   // 宿屋の主人は InnGameTests、交換屋は DungeonKeyGameTests
            n++;
            String id = e.getKey().getPath();
            T.check(WorldShape.open(d.x(), d.y(), d.z()), id + " の立つ所が塞がっている: " + d.x() + ", " + d.y() + ", " + d.z());
            T.check(NpcDef.ROLES.contains(d.role()), id + " の役目: " + d.role());
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.ELDA && (near == null || tp.dist(d.x(), d.z()) < near.dist(d.x(), d.z()))) near = tp;
            T.check(near != null && near.dist(d.x(), d.z()) < 80, id + " の近くに転移地点が無い");
            T.check(Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), d.x(), d.z(), 0) >= 0, near.id() + " から " + id + " へ歩いて行けない");
        }
        T.check(n == 35, "エルダの NPC の数: " + n);   // 釣り人ソラ(2026-12-13)・木工のオスウィンを外した(2026-11-27)・装飾品屋ルチアを外した(2026-11-16)・交易場のフェンナ(2026-11-20)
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

    /** 序章を終えた人が、ガロウから第1章を受け、メイン 7 件を会話と目標だけで通せる。報告の後は次の依頼の話へ続く。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void chapterOneByDialogue(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "elda");
        com.mmmo.playerclass.Progression.setLevel(p, 99);   // 依頼の最低レベルを外す(話の流れを見るテスト。2026-11-17)
        Progression.assignClass(p, ClassDefs.KNIGHT);
        T.check(!QuestRunner.canAccept(p, "elda_call"), "序章の前に第1章を受けられる");
        QuestLog log = QuestRunner.log(p);
        for (String q : List.of("guild_register", "slime_trouble", "wolf_fangs", "ranch_trouble", "woods_and_goblins", "goblin_fort", "gale_warden"))
            log = log.with(q, new QuestLog.Entry(QuestLog.DONE, List.of()));
        p.setData(ModAttachments.QUESTS, log);
        for (String q : MAIN) T.check(QuestDefs.of(q) != null && QuestDefs.of(q).chapter() == 1, q + " が第1章のメインでない");
        // 1 西の森へ: ガロウ → 都に着く → セナ
        talk(p, "garou");
        pick(p, "elda_brief", 0);
        QuestRunner.count(p, "reach", "silvara", 1);
        talk(p, "sena");
        pick(p, "elda_call_done", 0);
        pick(p, "elda_call_thanks", 0);
        // 2 精霊の願い: セナ → 苔狼 4 → アルデン
        pick(p, "spirit_plea_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:moss_wolf", 4);
        talk(p, "alden");
        pick(p, "spirit_plea_done", 0);
        pick(p, "spirit_plea_thanks", 0);
        // 3 虚ろの村: 泉・祈り場・墓所(到達は名前ごと。1 か所だけでは満たさない)
        pick(p, "hollow_village_brief", 0);
        QuestRunner.count(p, "reach", "shizuku_spring", 1);
        T.check(!QuestRunner.ready(p, "hollow_village"), "泉だけで虚ろの村を満たした");
        QuestRunner.count(p, "reach", "shizuku_shrine", 1);
        QuestRunner.count(p, "reach", "shizuku_graves", 1);
        talk(p, "alden");
        pick(p, "hollow_village_done", 0);
        pick(p, "hollow_village_thanks", 0);
        // 4 願いの抜けた跡: 村の 3 人 → ペル
        pick(p, "lost_wishes_brief", 0);
        for (String v : List.of("willow", "hob", "nami")) {
            talk(p, v);
            T.check("clue_lost_wishes".equals(DialogueRunner.currentNode(p)), v + " が手がかりを話さない: " + DialogueRunner.currentNode(p));
        }
        talk(p, "pell");
        pick(p, "lost_wishes_done", 0);
        pick(p, "lost_wishes_thanks", 0);
        // 5 茸の根の網: 胞子の袋 5 → ペル
        pick(p, "spore_roots_brief", 0);
        T.check(!QuestRunner.ready(p, "spore_roots"), "袋なしで満たした");
        p.getInventory().add(new ItemStack(ModItems.SPORE_SAC.get(), 5));
        talk(p, "pell");
        pick(p, "spore_roots_done", 0);
        T.check(p.getInventory().countItem(ModItems.SPORE_SAC.get()) == 0, "胞子の袋を渡していない");
        pick(p, "spore_roots_thanks", 0);
        // 6 巣の女王: 女王 1・棘蜘蛛 6 → セナ
        pick(p, "queen_nest_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:queen_spider", 1);
        QuestRunner.count(p, "kill", "mmmo:thorn_spider", 6);
        talk(p, "sena");
        RegionBossGateGameTests.clearBosses(p, "root_source");   // 最後の依頼はエルダのボスの依頼が先(2026-12-10)
        pick(p, "queen_nest_done", 0);
        for (String q : MAIN) T.check(QuestRunner.log(p).state(q) == QuestLog.DONE, q + " が終わっていない");
        // 7 根の源: 報告の後、そのままセナから受ける。洞へ行き、精霊を鎮めて → セナ(洞と主は RootHollowGameTests)
        T.check(!QuestRunner.mainDone(QuestRunner.log(p), 1), "7 件目が残っているのに第1章が終わった扱い");
        pick(p, "queen_nest_thanks", 0);
        pick(p, "root_source_brief", 0);
        T.check(QuestRunner.log(p).state("root_source") == QuestLog.ACTIVE, "根の源を受けられない");
        QuestRunner.count(p, "reach", "root_hollow", 1);
        QuestRunner.count(p, "kill", "mmmo:blighted_spirit", 1);
        QuestRunner.count(p, "kill", "mmmo:beetle_queen", 1);
        QuestRunner.count(p, "kill", "mmmo:shadow_puppet", 1);
        talk(p, "sena");
        pick(p, "root_source_done", 0);
        T.check(QuestRunner.log(p).state("root_source") == QuestLog.DONE, "根の源が終わっていない");
        T.check(QuestRunner.mainDone(QuestRunner.log(p), 1), "第1章のメインが全部終わった扱いにならない");
        // サブ: ユニスから受けられる(西の森へを終えた後)
        talk(p, "yunis");
        pick(p, "elda_trail_patrol_brief", 0);
        T.check(QuestRunner.log(p).state("elda_trail_patrol") == QuestLog.ACTIVE, "林道の見回りを受けられない");
        DialogueRunner.end(p);
        helper.succeed();
    }

    /** 第1章の依頼の数(メイン 7・サブ 20)。目標のある所は全部エルダで、目安のレベルはエルダの幅の中。 */
    @GameTest(template = "empty")
    public static void chapterOneQuestCounts(GameTestHelper helper) {
        int main = 0, sub = 0;
        for (var e : QuestDefs.LOADER.all().entrySet()) {
            if (e.getKey().getPath().startsWith("boss_")) continue;   // ギルドのボス討伐の依頼(2026-12-08。受付から受ける別の枠)
            QuestDef d = e.getValue();
            if (com.mmmo.passive.Passives.SLOT_QUESTS.contains(e.getKey().getPath())) continue;   // パッシブの枠を開く依頼(最初の町のミラから。2026-11-23)
            if (e.getKey().getPath().startsWith("trial_")) continue;   // 転職の試練(レベル 30。目標の印がエルダに付いた 2026-11-22)
            boolean elda = d.objectives().stream().allMatch(o -> Continent.regionAt(o.x(), o.z()) == Continent.Region.ELDA);
            if (!elda) continue;
            T.check(d.level() >= 10 && d.level() <= 20, e.getKey().getPath() + " の目安のレベル: " + d.level());
            if (d.chapter() == 1) main++;
            else sub++;
        }
        T.check(main == 7 && sub == 24, "エルダの依頼の数: メイン " + main + " サブ " + sub);
        T.check(QuestDefs.of("elda_call").chapter() == 1, "西の森へが第1章でない");
        helper.succeed();
    }
}
