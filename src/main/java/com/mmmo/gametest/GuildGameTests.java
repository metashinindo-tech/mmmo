package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.guild.Guild;
import com.mmmo.guild.Escorts;
import com.mmmo.guild.GuildBoardDef;
import com.mmmo.guild.GuildRank;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 冒険者ギルド(ランク・掲示板・貢献点の交換・割引)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GuildGameTests {

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void guildBoardFlow(GameTestHelper helper) {
        // 掲示板は人と日で決まるので、木の討伐と納品が両方ある人を探す
        ServerPlayer p = null;
        List<Guild.Request> board = List.of();
        for (int n = 0; n < 40; n++) {
            p = T.fakePlayer(helper, "guild_flow_" + n);
            board = Guild.board(p, "riefe");
            boolean k0 = board.stream().anyMatch(r -> r.rank() == 0 && GuildBoardDef.KILL.equals(r.type()));
            boolean d0 = board.stream().anyMatch(r -> r.rank() == 0 && GuildBoardDef.DELIVER.equals(r.type()));
            if (k0 && d0 && Guild.get(p).merit() == 0) break;
        }
        T.check(Guild.rank(p) == 0, "最初が木でない");
        T.check(!board.isEmpty() && board.size() <= Guild.BOARD_SIZE + 1 && board.stream().allMatch(r -> r.rank() <= 1), "掲示板: " + board);   // + 緊急の依頼 1(2026-12-08)
        // レベルの帯(1〜3・4〜6・7〜10)ごとに BAND_SIZE 件まで(依頼者の指示 2026-11-17)
        int[] perBand = new int[Guild.BANDS];
        for (var r : board) if (!GuildBoardDef.URGENT.equals(r.type())) perBand[Guild.band(0, r.level())]++;
        for (int c : perBand) T.check(c <= Guild.BAND_SIZE, "帯の件数: " + java.util.Arrays.toString(perBand));
        T.check(board.size() > 6, "掲示板の件数が増えていない: " + board.size());
        T.check(Guild.band(0, 3) == 0 && Guild.band(0, 4) == 1 && Guild.band(0, 7) == 2 && Guild.band(10, 13) == 0 && Guild.band(10, 17) == 2, "帯の分け方");
        T.check(board.equals(Guild.board(p, "riefe")), "同じ日に掲示板が変わる");
        // 討伐: 受けて、倒して、報告
        int kill = -1, deliver = -1, locked = -1;
        for (Guild.Request r : board) {
            if (r.rank() > 0) locked = locked < 0 ? r.index() : locked;
            else if (GuildBoardDef.KILL.equals(r.type()) && kill < 0) kill = r.index();
            else if (GuildBoardDef.DELIVER.equals(r.type()) && deliver < 0) deliver = r.index();
        }
        T.check(kill >= 0 && deliver >= 0, "木の討伐と納品が無い: " + board);
        if (locked >= 0) T.check(!Guild.accept(p, "riefe", locked), "上のランクの依頼を受けられる");
        Guild.Request k = board.get(kill);
        T.check(Guild.accept(p, "riefe", kill) && !Guild.accept(p, "riefe", kill), "討伐を受けられない(または 2 回受けられる)");
        T.check(!Guild.report(p, 0), "倒す前に報告できる");
        // 追跡(依頼者の指示 2026-11-17): 受けた依頼と進みが出る。中身が変わった時だけ送る
        T.check(Guild.tracked(p).size() == 1 && Guild.tracked(p).get(0).value() == 0 && k.target().toString().equals(Guild.tracked(p).get(0).target()), "追跡に受けた依頼が出ない");
        Guild.syncTrack(p);
        T.check(!Guild.syncTrack(p), "変わっていないのに追跡を送る");
        for (int i = 0; i < k.count(); i++) Guild.onKill(p, k.target());
        T.check(Guild.tracked(p).get(0).value() == k.count() && Guild.syncTrack(p), "追跡の進み(討伐)");
        long exp = com.mmmo.playerclass.Progression.get(p).exp();
        T.check(Guild.report(p, 0), "倒しても報告できない");
        T.check(Guild.get(p).points() == k.points() && Guild.get(p).merit() == k.points() && Guild.get(p).taken().isEmpty(), "貢献点: " + Guild.get(p));
        T.check(com.mmmo.playerclass.Progression.get(p).exp() > exp || com.mmmo.playerclass.Progression.get(p).level() > 1, "経験値が入らない");
        T.check(!Guild.accept(p, "riefe", kill), "終えた依頼をもう一度受けられる");
        T.check(Guild.tracked(p).isEmpty() && Guild.syncTrack(p), "報告した依頼が追跡に残る");
        // 納品: 品を渡す
        Guild.Request d = board.get(deliver);
        T.check(Guild.accept(p, "riefe", deliver), "納品を受けられない");
        T.check(Guild.tracked(p).size() == 1 && Guild.tracked(p).get(0).value() == 0, "追跡の進み(納品の前)");
        Guild.syncTrack(p);
        p.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.get(d.target()), d.count()));
        T.check(Guild.tracked(p).get(0).value() == d.count() && Guild.syncTrack(p), "追跡の進み(納品の品を持った)");
        T.check(Guild.report(p, 0) && p.getInventory().countItem(BuiltInRegistries.ITEM.get(d.target())) == 0, "納品で品が減らない");
        // ランク・割引・交換
        Guild.addMerit(p, (int) GuildRank.NEED[2]);
        T.check(Guild.rank(p) == 2, "ランクが上がらない: " + Guild.rank(p));
        T.check(Guild.discounted(p, 1000) < 1000, "割引が無い");
        long pts = Guild.get(p).points();
        T.check(Guild.exchange(p, "riefe", 0) && Guild.get(p).points() < pts, "交換できない");
        com.mmmo.guild.GuildData poor = Guild.get(p).spend(Guild.get(p).points());
        p.setData(com.mmmo.core.registry.ModAttachments.GUILD, poor);
        T.check(!Guild.exchange(p, "riefe", 0), "貢献点が無くても交換できる");
        helper.succeed();
    }

    /** 護衛: 依頼人が出てついて来る。行き先に着けば達成(報告できる)、倒れれば失敗(依頼が外れる)。待ち伏せの敵は依頼人を狙う。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void escortArrivesOrFails(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "guild_escort");
        p.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5)));
        // 歩く速さ(依頼者の指摘 2026-11-17「護衛の足遅い」): ふだんでもプレイヤーの走りくらい、離れたらもっと速い
        double sprint = 0.1 * 1.3 * 0.98;
        double walk = Math.pow(com.mmmo.guild.EscortEntity.SPEED * com.mmmo.guild.EscortEntity.speedFor(5), 2), run = Math.pow(com.mmmo.guild.EscortEntity.SPEED * com.mmmo.guild.EscortEntity.speedFor(20), 2);
        T.check(walk >= sprint * 0.95 && run > walk, "護衛の足: ふだん " + walk + " 離れた時 " + run + " / 走り " + sprint);
        T.check(Guild.takeEscort(p, "torva", "moss_wolf", 12), "護衛を受けられない");
        T.check(!Guild.takeEscort(p, "noll", "moss_wolf", 12), "護衛を 2 件受けられる");
        var s = com.mmmo.guild.Escorts.of(p);
        T.check(s != null && helper.getLevel().getEntity(s.entity()) instanceof com.mmmo.guild.EscortEntity, "依頼人が出ない");
        var e = (com.mmmo.guild.EscortEntity) helper.getLevel().getEntity(s.entity());
        T.check(e.isInvulnerableTo(helper.getLevel().damageSources().playerAttack(p)) && !e.isInvulnerableTo(helper.getLevel().damageSources().generic()), "依頼人の傷の受け方");
        int ambush = com.mmmo.guild.Escorts.ambushNow(p);
        T.check(ambush > 0, "待ち伏せの敵が出ない");
        // 同時に走るほかの試験の敵が近くに居ることがあるので、依頼人を狙う敵の数で見る
        var mobs = helper.getLevel().getEntitiesOfClass(com.mmmo.mob.MmmoMob.class, e.getBoundingBox().inflate(24), m -> m.getTarget() == e);
        T.check(mobs.size() >= ambush, "待ち伏せの敵が依頼人を狙わない: " + mobs.size() + " / " + ambush);
        mobs.forEach(net.minecraft.world.entity.Entity::discard);
        T.check(com.mmmo.guild.Escorts.step(p) == com.mmmo.guild.Escorts.GOING, "出たばかりで終わる");
        // 着いた(テストの場の中に行き先を置き、そこへ動かす)
        com.mmmo.guild.Escorts.moveDestForTest(p, (int) e.getX() + 30, (int) e.getY(), (int) e.getZ());
        T.check(com.mmmo.guild.Escorts.step(p) == com.mmmo.guild.Escorts.GOING, "遠いのに着いた");
        e.setPos(e.getX() + 25, e.getY(), e.getZ());
        T.check(com.mmmo.guild.Escorts.step(p) == com.mmmo.guild.Escorts.ARRIVED && e.isRemoved(), "着いても終わらない");
        int last = Guild.get(p).taken().size() - 1;
        T.check(Guild.report(p, last), "着いても報告できない");
        // 倒れた
        T.check(Guild.takeEscort(p, "noll", "moss_wolf", 12), "2 件目の護衛を受けられない");
        int before = Guild.get(p).taken().size();
        var e2 = (com.mmmo.guild.EscortEntity) helper.getLevel().getEntity(com.mmmo.guild.Escorts.of(p).entity());
        e2.kill();
        T.check(com.mmmo.guild.Escorts.step(p) == com.mmmo.guild.Escorts.FAILED && Guild.get(p).taken().size() == before - 1, "倒れても失敗にならない");
        helper.succeed();
    }

    /**
     * 依頼者の指示 2026-11-21: カルム・グラシエ・ノクトにも掲示板(護衛を含む)。護衛の報酬は掲示板の町から行き先までの道のりで増え、短くても MIN_KILLS 体分。
     * 行き先は町の広場で、受付と話すと掲示板が開く。
     */
    @GameTest(template = "empty")
    public static void boardsInEveryRegion(GameTestHelper helper) {
        java.util.Map<String, String[]> clerks = java.util.Map.of("calm", new String[] {"laila"}, "glacie", new String[] {"astrid", "maren"}, "noct", new String[] {"kanae"});
        for (var e : clerks.entrySet()) {
            GuildBoardDef def = Guild.LOADER.get(com.mmmo.Mmmo.id(e.getKey()));
            T.check(def != null && !def.home().isEmpty() && com.mmmo.world.TravelPoints.plaza(def.home()) != null, e.getKey() + " の掲示板が無い");
            long escorts = def.requests().stream().filter(t -> GuildBoardDef.ESCORT.equals(t.type())).count();
            T.check(escorts >= 6, e.getKey() + " の護衛: " + escorts);
            for (GuildBoardDef.Template t : def.requests()) {
                if (!GuildBoardDef.ESCORT.equals(t.type())) continue;
                T.check(com.mmmo.world.TravelPoints.plaza(t.target().getPath()) != null, t.target() + " は広場でない");
                double k = Escorts.rewardKills(e.getKey(), t.target());
                T.check(k >= Escorts.MIN_KILLS, "護衛の報酬が少ない: " + k);
            }
            for (String c : e.getValue()) {
                var d = com.mmmo.npc.Dialogues.of(c);
                T.check(d != null && d.nodes().get("idle").choices().stream().anyMatch(ch -> ch.actions().contains("board:" + e.getKey())), c + " と話しても掲示板が開かない");
            }
        }
        // 道のりで増える(遠い行き先ほど多い)。起点の無い掲示板は MIN_KILLS
        com.mmmo.world.TravelPoints.Point home = com.mmmo.world.TravelPoints.plaza("calmard"), far = com.mmmo.world.TravelPoints.plaza("selka");
        double dist = Math.hypot(home.x() - far.x(), home.z() - far.z());
        T.check(Math.abs(Escorts.rewardKills("calm", com.mmmo.Mmmo.id("selka")) - Math.max(Escorts.MIN_KILLS, dist / 100 * Escorts.KILLS_PER_100)) < 1e-6, "道のりの式");
        T.check(Escorts.rewardKills("no_such_board", com.mmmo.Mmmo.id("selka")) == Escorts.MIN_KILLS, "起点の無い掲示板");
        helper.succeed();
    }
}
