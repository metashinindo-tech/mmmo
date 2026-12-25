package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.event.EventDef;
import com.mmmo.world.event.FieldEvents;
import com.mmmo.world.event.FieldFairs;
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

    /** 後半の 3 地域にも異変・襲撃・その地域だけの出来事があり、道と焚き火は歩ける地面の上で、敵のレベルは地域に合う。逃した主は同じ地域の町へ行く(近い襲撃がある)。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void lateRegionsHaveEvents(GameTestHelper helper) {
        java.util.Map<com.mmmo.world.Continent.Region, java.util.Set<String>> types = new java.util.HashMap<>();
        for (var e : WorldEvents.LOADER.all().entrySet()) {
            EventDef d = e.getValue();
            String id = e.getKey().getPath();
            types.computeIfAbsent(com.mmmo.world.Continent.regionAt(d.x(), d.z()), k -> new java.util.HashSet<>()).add(d.type());
            T.check(!d.waves().isEmpty() || d.level() > 0, id + " の敵も報酬のレベルも無い");
            var lang = T.resourceJson("/assets/mmmo/lang/ja_jp.json").getAsJsonObject();
            for (String k : java.util.List.of("event.mmmo." + id, "mmmo.event.warn." + d.type(), "mmmo.event.begin." + d.type(), "mmmo.event.end." + d.type() + ".win", "mmmo.event.end." + d.type() + ".lose")) T.check(lang.has(k), "文が無い: " + k);
            if (d.field()) T.check(lang.has("mmmo.event.how." + d.type()) && d.path().size() >= 5, id + " の説明か道が無い");
            boolean scattered = java.util.Set.of(EventDef.HARVEST, EventDef.SEEK, EventDef.MUSHROOM).contains(d.type());   // 散らばった場所は、1 つ目から歩けるか
            for (int i = 0; i < d.path().size(); i++) {
                var p = d.path().get(i);
                T.check(com.mmmo.world.Paths.walk(p, p.getX(), p.getY(), p.getZ(), 0) == 0, id + " の " + i + " 番が地面に立っていない");
                T.check(Math.hypot(p.getX() - d.x(), p.getZ() - d.z()) <= d.radius(), id + " の " + i + " 番が範囲の外");
                if (i > 0 && !EventDef.BLIZZARD.equals(d.type())) T.check(com.mmmo.world.Paths.walk(d.path().get(scattered ? 0 : i - 1), p.getX(), p.getY(), p.getZ(), 0) >= 0, id + " の " + i + " 番へ歩けない");
            }
        }
        for (var r : java.util.List.of(com.mmmo.world.Continent.Region.CALM, com.mmmo.world.Continent.Region.GLACIE, com.mmmo.world.Continent.Region.NOCTE))
            T.check(types.getOrDefault(r, java.util.Set.of()).size() == 3 && types.get(r).contains(EventDef.RAID) && types.get(r).contains(EventDef.ANOMALY), r + " の出来事: " + types.get(r));
        T.check(types.get(com.mmmo.world.Continent.Region.RIEFE).containsAll(java.util.Set.of(EventDef.HARVEST, EventDef.DASH)) && types.get(com.mmmo.world.Continent.Region.ELDA).containsAll(java.util.Set.of(EventDef.SEEK, EventDef.MUSHROOM)), "前半の地域の出来事: " + types);
        helper.succeed();
    }

    private static EventDef field(GameTestHelper h, String type, int[][] at, EventDef.Spawn... foes) {
        java.util.List<net.minecraft.core.BlockPos> path = new java.util.ArrayList<>();
        for (int[] a : at) path.add(h.absolutePos(new net.minecraft.core.BlockPos(a[0], 2, a[1])));
        var c = path.getFirst();
        return new EventDef(type, c.getX(), c.getZ(), 60, 1F, 6000, java.util.List.of(java.util.List.of(foes)), path, 1F, 1F, 1F);
    }

    /** 隊商: 歩いて着く。敵が近い間は止まる。1 頭減ると出来は 3 分の 2。全部倒れたら負け。 */
    @GameTest(template = "empty", batch = "field_events", timeoutTicks = 200)
    public static void caravanWalksAndHalts(GameTestHelper helper) {
        var level = helper.getLevel();
        EventDef d = field(helper, EventDef.CARAVAN, new int[][] {{1, 2}, {12, 2}, {12, 12}});
        var r = com.mmmo.world.event.FieldEvents.forTest(level, d);
        var who = com.mmmo.world.event.FieldEvents.bodiesForTest(r);
        T.check(who.size() == 3, "隊商の数 " + who.size());
        com.mmmo.world.event.FieldEvents.runForTest(level, r, 0, 30);
        double x = who.getFirst().getX();
        com.mmmo.world.event.FieldEvents.runForTest(level, r, 30, 20);
        T.check(who.getFirst().getX() > x + 1, "歩かない");
        var foe = helper.spawn(com.mmmo.core.registry.ModEntityTypes.BANDIT.get(), 6.5F, 2F, 6.5F);
        com.mmmo.world.event.FieldEvents.addFoeForTest(r, foe);
        com.mmmo.world.event.FieldEvents.runForTest(level, r, 50, 11);
        x = who.getFirst().getX();
        com.mmmo.world.event.FieldEvents.runForTest(level, r, 70, 40);
        T.check(who.getFirst().getX() == x && who.contains(foe.getTarget()), "敵が居ても止まらないか、隊商を狙わない");
        foe.discard();
        who.get(2).discard();
        int n = com.mmmo.world.event.FieldEvents.runForTest(level, r, 200, 2000);
        T.check(n < 2000, "着かない");
        T.near(com.mmmo.world.event.FieldEvents.scoreForTest(r, null), 2 / 3.0, 1e-6, "出来");
        // 終わりまで通すと、そばに居た人に礼が出る(片付けの後に数えていて、出なかった)
        ServerPlayer p = T.fakePlayer(helper, "caravan_guard");
        com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);
        com.mmmo.world.event.FieldEvents.joinForTest(r, p);
        long vel = com.mmmo.economy.Money.get(p);
        com.mmmo.world.event.FieldEvents.finishForTest(level, r);
        com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
        T.check(com.mmmo.economy.Money.get(p) > vel, "着いても礼が出ない");
        var lost = com.mmmo.world.event.FieldEvents.forTest(level, d);
        com.mmmo.world.event.FieldEvents.bodiesForTest(lost).forEach(net.minecraft.world.entity.Entity::discard);
        com.mmmo.world.event.FieldEvents.runForTest(level, lost, 0, 20);
        T.near(com.mmmo.world.event.FieldEvents.scoreForTest(lost, null), 0, 1e-6, "全滅の出来");
        helper.succeed();
    }

    /** 吹雪: 火は放っておくと全部消えて負け。そばに立っている火だけは残る。 */
    @GameTest(template = "empty", batch = "field_events", timeoutTicks = 200)
    public static void blizzardFiresNeedTending(GameTestHelper helper) {
        var level = helper.getLevel();
        EventDef d = field(helper, EventDef.BLIZZARD, new int[][] {{7, 7}, {2, 2}, {12, 2}, {12, 12}, {2, 12}});
        var r = com.mmmo.world.event.FieldEvents.forTest(level, d);
        int n = com.mmmo.world.event.FieldEvents.runForTest(level, r, 1, 3000);
        T.check(n < 1200 && com.mmmo.world.event.FieldEvents.scoreForTest(r, null) == 0, "放っておいても消えない " + n);
        com.mmmo.world.event.FieldEvents.clearForTest(level, r);
        ServerPlayer p = T.fakePlayer(helper, "blizzard");
        com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);
        var at = d.path().get(1);
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 1.5);
        r = com.mmmo.world.event.FieldEvents.forTest(level, d);
        com.mmmo.world.event.FieldEvents.runForTest(level, r, 1, 3000);
        T.near(com.mmmo.world.event.FieldEvents.scoreForTest(r, null), 0.25, 1e-6, "残った火");
        com.mmmo.world.event.FieldEvents.clearForTest(level, r);
        com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
        helper.succeed();
    }

    /** 百鬼夜行: 後ろをついて歩けば礼がもらえ、前に居続けると怒り、手を出すとすぐ怒る。 */
    @GameTest(template = "empty", batch = "field_events", timeoutTicks = 200)
    public static void paradeFollowOrAnger(GameTestHelper helper) {
        var level = helper.getLevel();
        EventDef d = field(helper, EventDef.PARADE, new int[][] {{1, 2}, {12, 2}, {12, 12}}, new EventDef.Spawn(Mmmo.id("eye_toad"), 2, 43));
        ServerPlayer p = T.fakePlayer(helper, "parade");
        com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);
        var a = helper.absolutePos(new net.minecraft.core.BlockPos(1, 2, 8));
        p.setPos(a.getX() + 0.5, a.getY(), a.getZ() + 0.5);   // 道の横(前を横切らない)
        var r = com.mmmo.world.event.FieldEvents.forTest(level, d);
        int n = com.mmmo.world.event.FieldEvents.runForTest(level, r, 0, 3000);
        T.check(n < 3000 && !com.mmmo.world.event.FieldEvents.angryForTest(r), "終わらないか、怒った " + n);
        T.check(com.mmmo.world.event.FieldEvents.scoreForTest(r, p.getUUID()) >= com.mmmo.world.event.FieldEvents.FOLLOW_ENOUGH, "礼がもらえない n=" + n + " 数 " + com.mmmo.world.event.FieldEvents.bodiesForTest(r).size() + " " + com.mmmo.world.event.FieldEvents.scoreForTest(r, p.getUUID()));
        T.near(com.mmmo.world.event.FieldEvents.scoreForTest(r, new java.util.UUID(1, 2)), 0, 1e-6, "居なかった人");
        com.mmmo.world.event.FieldEvents.clearForTest(level, r);
        // 前に立ち続ける
        var f = d.path().get(1);
        p.setPos(f.getX() + 0.5, f.getY(), f.getZ() + 0.5);
        r = com.mmmo.world.event.FieldEvents.forTest(level, d);
        com.mmmo.world.event.FieldEvents.runForTest(level, r, 0, 400);
        T.check(com.mmmo.world.event.FieldEvents.angryForTest(r), "前に居ても怒らない");
        com.mmmo.world.event.FieldEvents.clearForTest(level, r);
        p.setPos(a.getX() + 0.5, a.getY(), a.getZ() + 0.5);
        r = com.mmmo.world.event.FieldEvents.forTest(level, d);
        com.mmmo.world.event.FieldEvents.hitForTest(level, r, p);
        T.check(com.mmmo.world.event.FieldEvents.angryForTest(r), "打っても怒らない");
        com.mmmo.world.event.FieldEvents.runForTest(level, r, 0, 11);
        T.check(com.mmmo.world.event.FieldEvents.bodiesForTest(r).stream().allMatch(m -> ((com.mmmo.mob.MmmoMob) m).getTarget() == p), "襲って来ない");
        com.mmmo.world.event.FieldEvents.clearForTest(level, r);
        com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
        helper.succeed();
    }

    private static ServerPlayer fair(GameTestHelper h, String name) {
        ServerPlayer p = T.fakePlayer(h, name);
        com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);
        return p;
    }

    private static void stand(ServerPlayer p, net.minecraft.core.BlockPos a) {
        p.setPos(a.getX() + 0.5, a.getY(), a.getZ() + 0.5);
    }

    private static void close(GameTestHelper h, com.mmmo.world.event.WorldEvents.Running r, ServerPlayer p) {
        FieldEvents.clearForTest(h.getLevel(), r);
        com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
        h.succeed();
    }

    /** 刈り入れ: 二つまで担ぎ、荷車で降ろす。全部積むと終わり、出来は満点。 */
    @GameTest(template = "empty", batch = "field_events", timeoutTicks = 200)
    public static void harvestCarryAndStore(GameTestHelper helper) {
        var level = helper.getLevel();
        long now = level.getGameTime() / 10 * 10;
        EventDef d = field(helper, EventDef.HARVEST, new int[][] {{7, 7}, {1, 1}, {13, 1}, {13, 13}, {1, 13}});
        ServerPlayer p = fair(helper, "harvest");
        stand(p, d.path().get(1));
        var r = FieldEvents.forTest(level, d);
        for (int i = 1; i <= 4; i++) {
            stand(p, d.path().get(i));
            FieldEvents.runForTest(level, r, now, 11);
            T.near(FieldEvents.scoreForTest(r, null), Math.min(1, (i - 1) / 2 * 2 / (4 * 0.8)), 1e-6, "積む前の出来 " + i);
            if (i % 2 == 0) {
                stand(p, d.path().getFirst());
                FieldEvents.runForTest(level, r, now, 11);
            }
        }
        T.near(FieldEvents.scoreForTest(r, null), 1, 1e-6, "全部積んだ出来");
        T.check(FieldEvents.doneForTest(r), "終わらない");
        close(helper, r, p);
    }

    /** 早駆け: 門を順にくぐった人だけに記録が付く。飛ばすと付かない。遅いと礼が減る。 */
    @GameTest(template = "empty", batch = "field_events", timeoutTicks = 200)
    public static void dashThroughGates(GameTestHelper helper) {
        var level = helper.getLevel();
        EventDef d = field(helper, EventDef.DASH, new int[][] {{0, 0}, {14, 0}, {14, 14}, {0, 14}});
        ServerPlayer p = fair(helper, "dash");
        stand(p, d.path().getFirst());
        var r = FieldEvents.forTest(level, d);
        long t = 1000;
        for (int i : new int[] {0, 3}) {
            stand(p, d.path().get(i));
            FieldEvents.runForTest(level, r, t, 10);
            t += 10;
        }
        T.near(FieldEvents.scoreForTest(r, p.getUUID()), 0, 1e-6, "門を飛ばした記録");
        for (int slow : new int[] {200, 20}) {
            for (int i = 0; i < 4; i++) {
                stand(p, d.path().get(i));
                FieldEvents.runForTest(level, r, t, slow);
                t += slow;
            }
            T.near(FieldEvents.scoreForTest(r, p.getUUID()), slow == 200 ? FieldFairs.SHARE_SLOW : 1, 1e-6, "記録(" + slow + ")");
        }
        close(helper, r, p);
    }

    /** 木霊: 走って近づくと逃げ、歩いて近づくと見つかる。全部見つけると終わる。 */
    @GameTest(template = "empty", batch = "field_events", timeoutTicks = 200)
    public static void seekQuietly(GameTestHelper helper) {
        var level = helper.getLevel();
        int[][] at = new int[12][];
        for (int i = 0; i < 12; i++) at[i] = new int[] {i % 4 * 16, i / 4 * 16};   // 逃げる先(14 より遠く)がある広さ
        EventDef d = field(helper, EventDef.SEEK, at);
        ServerPlayer p = fair(helper, "seek");
        var r = FieldEvents.forTest(level, d);
        var first = FieldEvents.hiddenForTest(r, true).getFirst();
        T.check(FieldEvents.hiddenForTest(r, true).size() == FieldFairs.HIDE, "隠れた数");
        p.setPos(first.getX() + 5.5, first.getY(), first.getZ() + 0.5);
        p.setSprinting(true);
        FieldEvents.runForTest(level, r, 1000, 10);
        T.check(!FieldEvents.hiddenForTest(r, true).contains(first), "走っても逃げない");
        p.setSprinting(false);
        long t = 1010;
        for (int i = 0; i < FieldFairs.FINDS; i++) {
            T.near(FieldEvents.scoreForTest(r, null), i / (double) FieldFairs.FINDS, 1e-6, "見つけた数 " + i);
            stand(p, FieldEvents.hiddenForTest(r, true).getFirst());
            FieldEvents.runForTest(level, r, t, 10);
            t += 10;
        }
        T.check(FieldEvents.doneForTest(r), "全部見つけても終わらない");
        close(helper, r, p);
    }

    /** 茸狩り: 見本と同じ物を採ると増え、違う物は減る。同じ物が無くなると次の回へ進む。 */
    @GameTest(template = "empty", batch = "field_events", timeoutTicks = 200)
    public static void mushroomsMatchTheSample(GameTestHelper helper) {
        var level = helper.getLevel();
        int[][] at = new int[26][];
        at[0] = new int[] {-10, -10};
        for (int i = 0; i < 25; i++) at[i + 1] = new int[] {i % 5 * 4, i / 5 * 4};
        EventDef d = field(helper, EventDef.MUSHROOM, at);
        ServerPlayer p = fair(helper, "mushroom");
        stand(p, d.path().getFirst());
        var r = FieldEvents.forTest(level, d);
        long t = level.getGameTime() / 10 * 10 + 10;
        double each = 1 / (FieldFairs.ROUNDS * FieldFairs.SAME * FieldFairs.MUSHROOM_FULL);
        FieldEvents.runForTest(level, r, t, 10);
        T.check(FieldEvents.hiddenForTest(r, true).size() == FieldFairs.SAME && FieldEvents.hiddenForTest(r, false).size() == FieldFairs.GROW - FieldFairs.SAME, "生えた数");
        stand(p, FieldEvents.hiddenForTest(r, true).getFirst());
        FieldEvents.runForTest(level, r, t += 10, 10);
        T.near(FieldEvents.scoreForTest(r, null), each, 1e-6, "一つ採った出来");
        stand(p, FieldEvents.hiddenForTest(r, false).getFirst());
        FieldEvents.runForTest(level, r, t += 10, 10);
        T.near(FieldEvents.scoreForTest(r, null), 0, 1e-6, "違う物を採った出来");
        for (int i = 0; i < 200 && !FieldEvents.doneForTest(r); i++) {
            var same = FieldEvents.hiddenForTest(r, true);
            if (!same.isEmpty()) stand(p, same.getFirst());
            FieldEvents.runForTest(level, r, t += 10, 10);
        }
        T.check(FieldEvents.doneForTest(r) && FieldEvents.scoreForTest(r, null) == 1, "終わらないか、満点でない " + FieldEvents.scoreForTest(r, null));
        close(helper, r, p);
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
