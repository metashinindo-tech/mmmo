package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 依頼の目標の場所(依頼者の指示 2026-11-22: 歩かせるのは最大 800 ブロック。ストーリーは除く。追跡できない目標を作らない)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class QuestDistanceGameTests {
    private QuestDistanceGameTests() {}

    /** 報告する NPC から目標の縁までの最大。 */
    static final int MAX_WALK = 800;
    /** 地図に場所を出さない目標(釣り・隠し依頼)。 */
    static final Set<String> NO_PLACE_PREFIX = Set.of("fish_lord_", "secret_");
    /** 800 を超えるのを許す依頼(転職の試練はギルドのリナへ報告。残りも依頼者の決定 2026-11-23: そのまま)。 */
    static final Set<String> FAR_OK = Set.of("hisoka_q4", "hisoka_q5", "milfen_warlord", "noll_letter", "secret_wind_rider", "sunken_stakes", "wild_caps_hollows");   // パッシブの枠を開く依頼 2 件は 2026-12-07 に廃止

    private static boolean prefixed(String id, Set<String> ps) {
        for (String p : ps) if (id.startsWith(p)) return true;
        return false;
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void questGoalsNearGiver(GameTestHelper helper) {
        Map<String, NpcDef> npcs = new HashMap<>();
        for (Map.Entry<ResourceLocation, NpcDef> e : NpcDefs.LOADER.all().entrySet()) npcs.put(e.getKey().getPath(), e.getValue());
        T.check(QuestDefs.LOADER.all().size() > 100, "依頼の JSON が読めていない");
        for (Map.Entry<ResourceLocation, QuestDef> e : QuestDefs.LOADER.all().entrySet()) {
            String id = e.getKey().getPath();
            QuestDef q = e.getValue();
            boolean far = q.chapter() >= 0 || id.startsWith("trial_") || id.startsWith("boss_") || FAR_OK.contains(id);   // ボス討伐の依頼(2026-12-08)は受付から遠い祭壇へ
            NpcDef g = npcs.get(q.turnIn());
            // 満たした後の道しるべは報告する NPC の場所へ(2026-11-27)
            T.check(g != null && (g.x() != 0 || g.z() != 0), "報告する NPC の場所が無い: " + id + " " + q.turnIn());
            for (QuestDef.Objective o : q.objectives()) {
                boolean placed = o.x() != 0 || o.z() != 0;
                if (!placed) {
                    T.check(prefixed(id, NO_PLACE_PREFIX) || !(o.type().equals("kill") || o.type().equals("deliver") || o.type().equals("talk") || o.type().equals("reach")),
                            "場所の無い目標: " + id + " " + o.target());
                    continue;
                }
                if (far || g == null) continue;
                double edge = Math.hypot(o.x() - g.x(), o.z() - g.z()) - o.radius();
                T.check(edge <= MAX_WALK, "遠すぎる目標: " + id + " " + o.target() + " " + (int) edge);
            }
        }
        helper.succeed();
    }
}
