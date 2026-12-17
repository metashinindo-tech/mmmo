package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 地域の最後のメインクエストは、その地域のボスの討伐依頼を全部終えるまで受けられない(依頼者の決定 2026-12-10: 次の地域へ行く依頼の中で地域のボスを全員倒す。
 * レイドボスは外す = 案A)。依頼の前提(requires)で止める。ボスの依頼が無い神殿の 2 体は、最後の依頼の討伐目標に入れる。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RegionBossGateGameTests {

    private RegionBossGateGameTests() {}

    /** 最後の依頼 → その地域のボスの依頼。 */
    static final Map<String, List<String>> BOSSES = Map.of(
            "root_source", List.of("boss_moss_wolf_king", "boss_walking_ancient", "boss_hollow_knight"),
            "shrine_depths", List.of("boss_sand_serpent", "boss_moth_swarm", "boss_mirage_queen", "boss_tax_collector"),
            "ice_fortress_key", List.of("boss_snow_leopard_queen", "old_mine_worm", "boss_coin_agent"),
            "dead_city_toll", List.of("boss_endless_procession", "manor_lady", "boss_bell_hermit", "boss_orchestra_conductor"));

    /** 物語のテスト用: last の前提のボスの依頼を終えた扱いにする。 */
    static void clearBosses(ServerPlayer p, String last) {
        QuestLog log = QuestRunner.log(p);
        for (String b : BOSSES.get(last)) log = log.with(b, new QuestLog.Entry(QuestLog.DONE, List.of()));
        p.setData(ModAttachments.QUESTS, log);
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void finalQuestNeedsRegionBosses(GameTestHelper helper) {
        for (var en : BOSSES.entrySet()) {
            String last = en.getKey();
            QuestDef def = QuestDefs.of(last);
            T.check(def != null, last + " が無い");
            ServerPlayer p = T.fakePlayer(helper, "gate_" + last);
            Progression.setLevel(p, 99);
            // 前の章までのメインと、ボス以外の前提を終えた状態
            QuestLog log = QuestRunner.log(p);
            for (var q : QuestDefs.LOADER.all().entrySet()) {
                String id = q.getKey().getPath();
                if (q.getValue().chapter() >= 0 && q.getValue().chapter() < def.chapter()) log = log.with(id, new QuestLog.Entry(QuestLog.DONE, List.of()));
            }
            for (String r : def.requires()) if (!en.getValue().contains(r)) log = log.with(r, new QuestLog.Entry(QuestLog.DONE, List.of()));
            p.setData(ModAttachments.QUESTS, log);
            T.check(!QuestRunner.canAccept(p, last), last + " をボスの依頼の前に受けられる");
            // ボスの依頼を 1 件ずつ終える。最後の 1 件まで受けられない
            List<String> bosses = en.getValue();
            for (int i = 0; i < bosses.size(); i++) {
                T.check(def.requires().contains(bosses.get(i)), last + " の前提に " + bosses.get(i) + " が無い");
                log = log.with(bosses.get(i), new QuestLog.Entry(QuestLog.DONE, List.of()));
                p.setData(ModAttachments.QUESTS, log);
                T.check(QuestRunner.canAccept(p, last) == (i == bosses.size() - 1), last + " の受けられ方が違う(" + (i + 1) + " 件目)");
            }
        }
        // 神殿の 2 体は根の源の討伐目標
        QuestDef root = QuestDefs.of("root_source");
        for (String b : List.of("mmmo:beetle_queen", "mmmo:shadow_puppet"))
            T.check(root.objectives().stream().anyMatch(o -> o.type().equals("kill") && o.target().equals(b)), "根の源に " + b + " の討伐が無い");
        helper.succeed();
    }
}
