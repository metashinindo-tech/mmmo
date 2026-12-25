package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.npc.DialogueRunner;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 第3章 グラシエ山脈の依頼と NPC: NPC は立てる所に居て転移地点から歩いて行ける、メイン 7 件が順に繋がり、依頼人と話せる。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacierStoryGameTests {

    static final List<String> MAIN = List.of("glacie_call", "coin_buyer", "burned_village", "monastery_watch", "three_keys", "climb_route", "ice_fortress_key");

    @GameTest(template = "empty", timeoutTicks = 2400, batch = "glacier_story")
    public static void glacierNpcsStandAndAreReachable(GameTestHelper helper) {
        int n = 0;
        for (var e : NpcDefs.LOADER.all().entrySet()) {
            NpcDef d = e.getValue();
            if (Continent.regionAt(d.x(), d.z()) != Continent.Region.GLACIE || "inn".equals(d.role()) || "exchange".equals(d.role())) continue;   // 宿屋の主人は InnGameTests、交換屋は DungeonKeyGameTests
            n++;
            String id = e.getKey().getPath();
            T.check(WorldShape.open(d.x(), d.y(), d.z()) && WorldShape.solid(WorldShape.blockAt(d.x(), d.y() - 1, d.z())),
                    id + " の立つ所: " + d.x() + ", " + d.y() + ", " + d.z());
            T.check(NpcDef.ROLES.contains(d.role()), id + " の役目: " + d.role());
            if (com.mmmo.world.SkyVillage.covers(d.x(), d.z())) continue;   // 天巣の隠れ里は空からだけ(転移地点なし。SkyVillageGameTests)
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.GLACIE && (near == null || tp.dist(d.x(), d.z()) < near.dist(d.x(), d.z()))) near = tp;
            T.check(near != null && near.dist(d.x(), d.z()) < 80, id + " の近くに転移地点が無い");
            // 店の人は台の奥に立つことがあるので、2 マス先まで歩ければよい(話しかけられる距離)
            T.check(Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), d.x(), d.z(), 2) >= 0, near.id() + " から " + id + " へ歩いて行けない");
        }
        T.check(n == 46, "グラシエの NPC の数: " + n);   // 遺跡守オルム(2026-12-24)・氷上釣りのオッドヴァル(2026-12-13)・装飾品屋フレイヤ・カーリを外した(2026-11-16)・交易場のレイフ・ユルヴァ(2026-11-20)・天巣の隠れ里の 3 人(2026-11-22)
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "glacier_story")
    public static void glacierMainChain(GameTestHelper helper) {
        String prev = "root_source";
        int level = 0;
        for (String q : MAIN) {
            QuestDef d = QuestDefs.of(q);
            T.check(d != null, q + " が無い");
            List<String> want = new java.util.ArrayList<>(List.of(prev));
            want.addAll(RegionBossGateGameTests.BOSSES.getOrDefault(q, List.of()));   // 地域の最後の依頼はボスの依頼も前提(2026-12-10)
            T.check(d.requires().equals(want), q + " の先の依頼: " + d.requires());
            T.check(d.chapter() == 3 && d.level() >= level && d.level() >= 30 && d.level() <= 40, q + " の章とレベル");
            level = d.level();
            prev = q;
        }
        ServerPlayer p = T.fakePlayer(helper, "glacier");
        for (String npc : List.of("eirik", "helga", "gunnar", "liv", "sigrid", "dolma", "eira", "astrid", "ole", "thorvald", "sigrun", "brynja", "gerd")) {
            DialogueRunner.end(p);
            T.check(DialogueRunner.start(p, npc, null), npc + " と話せない");
        }
        helper.succeed();
    }

    /**
     * サブ 25(2026-11-15。村の限定のレシピ 5 を含む): 目標は全部グラシエ・目安のレベルは 30〜40・先の依頼がある・満たしたその場で完了・依頼人の会話に頼む節がある。
     * 討伐の敵はその狩場に出る(廃坑の主は主の間)。納品の品はその狩場に出る敵が落とす。
     */
    @GameTest(template = "empty", batch = "glacier_story")
    public static void glacierSubQuests(GameTestHelper helper) {
        int main = 0, sub = 0;
        for (var e : QuestDefs.LOADER.all().entrySet()) {
            if (e.getKey().getPath().startsWith("boss_")) continue;   // ギルドのボス討伐の依頼(2026-12-08。受付から受ける別の枠)
            QuestDef d = e.getValue();
            String q = e.getKey().getPath();
            if (q.startsWith("trial_")) continue;   // 転職の試練(レベル 30。相手をカルムの奥とグラシエの入口へ差し替えた 2026-12-09。リナから受ける別の枠)
            if (d.chapter() == 3) {
                main++;
                continue;
            }
            if (!d.objectives().stream().allMatch(o -> o.type().equals("talk") || Continent.regionAt(o.x(), o.z()) == Continent.Region.GLACIE)) continue;
            if (d.objectives().stream().allMatch(o -> o.type().equals("talk"))) continue;
            sub++;
            T.check(d.level() >= 30 && d.level() <= 40, q + " の目安のレベル: " + d.level());
            T.check(!d.requires().isEmpty() && d.requires().stream().allMatch(r -> QuestDefs.of(r) != null), q + " の先の依頼: " + d.requires());
            T.check(com.mmmo.quest.QuestRunner.autoComplete(d), q + " がその場で終わらない");
            String dia = com.mmmo.gametest.T.resourceJson("/data/mmmo/rpg/dialogues/" + d.turnIn() + ".json").toString();
            T.check(dia.contains("\"" + q + "_brief\"") && dia.contains("accept:" + q), q + " を " + d.turnIn() + " から受けられない");
            for (QuestDef.Objective o : d.objectives()) {
                if (com.mmmo.quest.QuestScene.KINDS.contains(o.type())) continue;   // 場面の点は questScenesStandable が見る
                if (o.type().equals("choose") || o.type().equals("talk") || o.type().equals("answer")) continue;   // 選ぶ・嘘を当てる依頼は questPicks・questLiars が見る(2026-12-24)
                if (o.type().equals("kill") && o.target().equals("mmmo:glacier_worm")) {
                    var boss = com.mmmo.world.OldMineLayout.PLAN.room("boss");
                    T.check(o.x() == boss.x() && o.z() == boss.z(), q + " の大蟲の場所");
                    continue;
                }
                com.mmmo.world.WorldLayout.Zone zone = com.mmmo.world.WorldLayout.GLACIE_ZONES.stream().filter(z -> z.x() == o.x() && z.z() == o.z()).findFirst().orElse(null);
                T.check(zone != null && o.radius() <= zone.radius(), q + " の目標が狩場でない: " + o);
                String spawns = com.mmmo.gametest.T.resourceJson("/data/mmmo/rpg/spawns/" + zone.id() + ".json").toString();
                if (o.type().equals("kill")) T.check(spawns.contains("\"" + o.target() + "\""), q + " の " + o.target() + " が " + zone.id() + " に出ない");
                else {
                    T.check(o.type().equals("deliver"), q + " の目標の種類: " + o.type());
                    boolean drops = false;
                    for (var m : com.google.gson.JsonParser.parseString(spawns).getAsJsonObject().getAsJsonArray("entries")) {
                        String mob = m.getAsJsonObject().get("mob").getAsString().substring(5);
                        if (com.mmmo.gametest.T.resourceJson("/data/mmmo/loot_table/entities/" + mob + ".json").toString().contains("\"" + o.target() + "\"")) drops = true;
                    }
                    // 採集の品(雪割草・樅の木材など)は採集ポイントから
                    for (var g : com.mmmo.craft.Gathering.LOADER.all().values()) if (g.toString().contains(o.target())) drops = true;
                    T.check(drops, q + " の " + o.target() + " を " + zone.id() + " の敵が落とさない");
                }
            }
        }
        T.check(main == 7 && sub == 27, "グラシエの依頼の数: メイン " + main + " サブ " + sub);
        helper.succeed();
    }
}
