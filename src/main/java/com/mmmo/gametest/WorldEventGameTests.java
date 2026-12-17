package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.event.EventDef;
import com.mmmo.world.event.WorldEvents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 情勢イベント(襲撃・異変・恵み)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class WorldEventGameTests {

    /** 序章とエルダの中身があり、襲撃は他より起きにくい。恵みの中だけ倍率が乗り、襲撃に負けた町は店が閉まる。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void eventsRunAndScale(GameTestHelper helper) {
        var all = WorldEvents.LOADER.all();
        T.check(all.size() >= 6, "イベントの定義が足りない: " + all.size());
        float raid = 0, other = 99;
        for (EventDef d : all.values()) {
            if (EventDef.RAID.equals(d.type())) raid = Math.max(raid, d.perDay());
            else other = Math.min(other, d.perDay());
        }
        T.check(raid > 0 && raid < other, "襲撃が他より起きやすい: " + raid + " / " + other);
        var level = helper.getLevel();
        WorldEvents.reset(level);
        ServerPlayer p = T.fakePlayer(helper, "event_bless");
        // 恵みは無くした(依頼者の指示 2026-11-16)
        T.check(all.values().stream().noneMatch(d -> EventDef.BLESSING.equals(d.type())), "恵みのイベントが残っている");
        // 襲撃: 予告中は店は開いている。負けると町の中だけ閉まる
        EventDef raidDef = WorldEvents.LOADER.get(Mmmo.id("raid_town"));
        p.setPos(raidDef.x() + 0.5, 80, raidDef.z() + 0.5);
        T.check(WorldEvents.start(level, "raid_town", 1_000_000) && !WorldEvents.start(level, "raid_town", 1_000_000), "同じ襲撃が重なる");
        T.check(!WorldEvents.shopsClosed(p), "予告中に店が閉まる");
        WorldEvents.finish(level, "raid_town", false);
        T.check(!WorldEvents.shopsClosed(p), "始まる前に終えた襲撃で店が閉まる");
        T.check(WorldEvents.start(level, "raid_town", 0), "襲撃が始まらない");
        WorldEvents.finish(level, "raid_town", false);
        T.check(!WorldEvents.shopsClosed(p), "襲撃に負けると店が閉まる(罰は無くした。2026-11-17)");
        WorldEvents.reset(level);
        helper.succeed();
    }

    /** 異変を放っておくと育つ: 時間切れで侵食 → 主。侵食の狩場は普通の敵も強い。主を逃すと近くの町へ襲撃が来る。鎮めると戻る。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void anomalyGrowsWhenIgnored(GameTestHelper helper) {
        var level = helper.getLevel();
        WorldEvents.reset(level);
        var rec = com.mmmo.world.event.EventRecords.get(level.getServer());
        EventDef wolf = WorldEvents.LOADER.get(Mmmo.id("anomaly_wolf_hills"));
        T.check(WorldEvents.zoneLevel(level.getServer(), wolf.x(), wolf.z()) == 0, "育つ前から狩場が強い");
        for (int stage = 0; stage < WorldEvents.GROW_MAX; stage++) {
            T.check(WorldEvents.start(level, "anomaly_wolf_hills", 0), "異変が始まらない: " + stage);
            WorldEvents.finish(level, "anomaly_wolf_hills", false);
            T.check(rec.growth("anomaly_wolf_hills") == stage + 1, "時間切れで育たない: " + rec.growth("anomaly_wolf_hills"));
        }
        T.check(WorldEvents.zoneLevel(level.getServer(), wolf.x(), wolf.z()) == WorldEvents.GROW_MAX * WorldEvents.ZONE_LEVEL, "侵食の狩場の敵が強くならない");
        T.check(WorldEvents.zoneLevel(level.getServer(), wolf.x() + wolf.radius() + 100, wolf.z()) == 0, "狩場の外まで強くなる");
        // 主の段で逃す → 近くの町(リーフェの村)へ襲撃
        T.check(WorldEvents.start(level, "anomaly_wolf_hills", 0), "主の異変が始まらない");
        WorldEvents.finish(level, "anomaly_wolf_hills", false);
        T.check(rec.growth("anomaly_wolf_hills") == 0 && WorldEvents.running().containsKey("raid_town"), "主が町へ来ない");
        WorldEvents.reset(level);
        // 鎮めると戻る
        rec.setGrowth("anomaly_wolf_hills", 1);
        T.check(WorldEvents.start(level, "anomaly_wolf_hills", 0), "侵食の異変が始まらない");
        WorldEvents.finish(level, "anomaly_wolf_hills", true);
        T.check(rec.growth("anomaly_wolf_hills") == 0, "鎮めても戻らない");
        WorldEvents.reset(level);
        helper.succeed();
    }
}
