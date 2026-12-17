package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import com.mmmo.world.Continent;
import com.mmmo.world.Regions;
import com.mmmo.world.WorldMap;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 地図はその章にならないと見えない(依頼者の指示 2026-11-15): 今の章 = メインを終えた章の数、地域の章は rpg/regions と同じ、霧の色。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MapChapterGameTests {

    @GameTest(template = "empty")
    public static void mapOpensByChapter(GameTestHelper helper) {
        for (Continent.Region r : Continent.Region.values()) {
            var def = Regions.of(r.id);
            T.check(def == null || def.chapter() == r.chapter(), r + " の章が rpg/regions と違う: " + r.chapter());
        }
        QuestLog log = QuestLog.NEW;
        T.check(QuestRunner.chapter(log) == 0, "始めは序章");
        for (var e : QuestDefs.LOADER.all().entrySet())
            if (e.getValue().chapter() == 0) log = log.with(e.getKey().getPath(), new QuestLog.Entry(QuestLog.DONE, List.of()));
        T.check(QuestRunner.chapter(log) == 1, "序章を終えると第1章: " + QuestRunner.chapter(log));
        T.check(!WorldMap.locked(Continent.Region.RIEFE, 0) && WorldMap.locked(Continent.Region.ELDA, 0) && !WorldMap.locked(Continent.Region.ELDA, 1)
                && WorldMap.locked(Continent.Region.CALM, 1), "地域の見え方");
        int green = 0x30A040;
        T.check(WorldMap.fogged(green, Continent.Region.RIEFE.ordinal(), 0) == green, "見える地域に霧");
        T.check(WorldMap.fogged(green, Continent.Region.ASHVEL.ordinal(), 2) != green, "見えない地域に霧が無い");
        helper.succeed();
    }
}
