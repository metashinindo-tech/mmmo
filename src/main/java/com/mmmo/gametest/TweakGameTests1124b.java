package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.guild.Guild;
import com.mmmo.guild.GuildBoardDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.DungeonParkour;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.InputStream;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 依頼者の指示 2026-11-24(後半): リーフェより上の敵の体力 150%・必要経験値 200%、倍率の表示は %、「段」の言い換え、
 * 精霊使いの精霊の立体、古の風穴のアスレ、ギルドの採集・探索の依頼。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TweakGameTests1124b {

    /** リーフェ(Lv10 まで)より上の敵は体力 150%、Lv10 からの必要経験値は 200%(2026-11-25: Lv11〜15・Lv10〜14 で段階的に。TweakGameTests1125.outsideRampsGradually)。 */
    @GameTest(template = "empty")
    public static void outsideRiefeHarder(GameTestHelper helper) {
        var d = Baseline.data();
        double ttk = d.role(MobRole.MINION).ttk();
        T.near(Baseline.mobHp(d, MobRole.MINION, 10), ttk * Baseline.playerDps(d, 10), 1e-6, "Lv10 の敵の体力が変わった");
        T.near(Baseline.mobHp(d, MobRole.MINION, 11), ttk * Baseline.playerDps(d, 11) * Baseline.outsideHp(11), 1e-6, "Lv11 の敵の体力");
        T.near(Baseline.mobHp(d, MobRole.MINION, 15), ttk * Baseline.playerDps(d, 15) * 1.5, 1e-6, "Lv15 の敵の体力が 150% でない");
        long base9 = Math.round(Baseline.mobExp(d, MobRole.MINION, 9) * (d.killsPerLevelBase() + d.killsPerLevelPerLevel() * 9));
        long base10 = Math.round(Baseline.mobExp(d, MobRole.MINION, 10) * (d.killsPerLevelBase() + d.killsPerLevelPerLevel() * 10));
        T.check(Baseline.expToNext(d, 9) == base9 && Math.abs(Baseline.expToNext(d, 10) - Math.round(base10 * Baseline.outsideExp(10))) <= 1, "必要経験値: " + Baseline.expToNext(d, 10) + " / " + base10);
        long base14 = Math.round(Baseline.mobExp(d, MobRole.MINION, 14) * (d.killsPerLevelBase() + d.killsPerLevelPerLevel() * 14));
        T.check(Math.abs(Baseline.expToNext(d, 14) - base14 * 2) <= 1, "Lv14 の必要経験値が 200% でない: " + Baseline.expToNext(d, 14) + " / " + base14 * 2);
        helper.succeed();
    }

    /** 文: 数の倍率は % で書き(「N 倍」が無い)、「段」の言い回しが無い(階段などの言葉は除く)。 */
    @GameTest(template = "empty")
    public static void textUsesPercentAndNoDan(GameTestHelper helper) throws Exception {
        Map<String, String> lang;
        try (InputStream in = Mmmo.class.getResourceAsStream("/assets/mmmo/lang/ja_jp.json")) {
            T.check(in != null, "言語の文が無い");
            lang = new com.google.gson.Gson().fromJson(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8),
                    new com.google.gson.reflect.TypeToken<Map<String, String>>() {}.getType());
        }
        for (var e : lang.entrySet()) {
            String v = e.getValue();
            T.check(!v.matches("(?s).*(\\d|%s) ?倍(?!率).*"), "倍のまま: " + e.getKey() + " = " + v);
            T.check(!v.replaceAll("階段|手段|値段|普段|段差|段々|石段", "").contains("段"), "段のまま: " + e.getKey() + " = " + v);
        }
        helper.succeed();
    }

    /** 精霊使いの精霊: 火・水・風・地の体・光る所・回る物の模型と絵がある。 */
    @GameTest(template = "empty")
    public static void spiritModelsExist(GameTestHelper helper) {
        for (String el : new String[] {"fire", "water", "air", "earth"}) {
            for (String part : new String[] {"body", "glow", "orbit"})
                T.check(Mmmo.class.getResource("/assets/mmmo/models/summon/spirit_" + el + "_" + part + ".json") != null, "模型が無い: " + el + " " + part);
            T.check(Mmmo.class.getResource("/assets/mmmo/textures/item/summon_spirit_" + el + ".png") != null, "絵が無い: " + el);
        }
        helper.succeed();
    }

    /** アスレ(道中): 入口に立て、足場は跳べる間隔で、出口から主の間へ続く。落ちたら入口へ。報酬は無い。部屋の上は地面の中。 */
    @GameTest(template = "empty")
    public static void parkourRoom(GameTestHelper helper) {
        DungeonLayout.Room pk = DungeonLayout.PLAN.room("parkour");
        T.check(pk != null && pk.kind() == DungeonLayout.Kind.PARKOUR, "アスレの部屋が無い");
        BlockPos s = DungeonLayout.parkourStart(), g = DungeonLayout.parkourGoal();
        T.check(WorldShape.blockAt(s.getX(), s.getY() - 1, s.getZ()).blocksMotion() && WorldShape.open(s.getX(), s.getY(), s.getZ()), "入口に立てない");
        T.check(WorldShape.blockAt(g.getX(), g.getY(), g.getZ()).blocksMotion() && WorldShape.open(g.getX(), g.getY() + 1, g.getZ()), "出口に立てない");
        T.check(!WorldShape.blockAt(pk.x() + pk.hw(), DungeonLayout.FLOOR_Y, pk.z()).blocksMotion(), "穴になっていない");
        T.check(DungeonLayout.PLAN.corridor("to_boss") != null && DungeonLayout.PLAN.corridor("to_arena") != null, "波の広間 2 → アスレ → 主の間の通路が無い");
        // 隣り合う足場の間(縁と縁)は 3 ブロック以内で、上りは 1 まで
        int[] prev = {-pk.hd() + 2, 0, 0, 0};
        for (int[] st : DungeonLayout.PARKOUR_STEPS) {
            int ga = Math.max(0, Math.abs(st[0] - prev[0]) - st[3] - prev[3] - 1), gl = Math.max(0, Math.abs(st[1] - prev[1]) - st[3] - prev[3] - 1);
            T.check(Math.hypot(ga, gl) <= 3 && st[2] - prev[2] <= 1, "跳べない足場: " + java.util.Arrays.toString(st));
            T.check(DungeonLayout.parkourTop(pk.x() + st[1], pk.z() - st[0]) == DungeonLayout.FLOOR_Y + st[2], "足場の高さ");
            prev = st;
        }
        T.check(DungeonLayout.PARKOUR_GOAL_DY - prev[2] <= 1 && pk.hd() - 3 - prev[0] - prev[3] - 1 <= 3, "出口へ跳べない");
        // 古の風穴の部屋の天井より上に地面がある(部屋が地上へ出ない)
        for (DungeonLayout.Room r : DungeonLayout.PLAN.rooms()) {
            int top = (r.kind() == DungeonLayout.Kind.PARKOUR ? DungeonLayout.FLOOR_Y - DungeonLayout.PARKOUR_PIT : DungeonLayout.FLOOR_Y) + r.air() + 1;
            T.check(WorldShape.height(r.x(), r.z()) > top, r.id() + " の上に地面が無い: " + WorldShape.height(r.x(), r.z()) + " / " + top);
        }
        // 落ちたら入口へ(試験の人は送れないので、落ちたと見たかを確かめる)
        ServerPlayer p = T.fakePlayer(helper, "parkour");
        p.moveTo(pk.x() + 0.5, DungeonLayout.FLOOR_Y - 3, pk.z() + 0.5);
        T.check(DungeonParkour.check(p) == DungeonParkour.FELL, "落ちたと見ない");
        p.moveTo(pk.x() + 0.5, DungeonLayout.FLOOR_Y + 2, pk.z() + 0.5);
        T.check(DungeonParkour.check(p) == DungeonParkour.NONE, "落ちていないのに戻す");
        // 突風(古の風穴。2026-11-27): 予兆 → 吹く → 静か。向きは周期ごとに入れ替わり、しゃがむと弱い
        DungeonParkour.Course gale = DungeonParkour.course("gale_cave");
        T.check(DungeonParkour.at(s.getX(), s.getZ()) == gale && gale.gimmick() == DungeonParkour.Gimmick.GUST, "風穴のアスレが突風でない");
        T.check(DungeonParkour.gustPhase(0) == 1 && DungeonParkour.gustPhase(DungeonParkour.GUST_WARN) == 2 && DungeonParkour.gustPhase(DungeonParkour.GUST_WARN + DungeonParkour.GUST_BLOW) == 0, "突風の段");
        T.check(DungeonParkour.gustPush(gale, 0, false).x > 0 && DungeonParkour.gustPush(gale, DungeonParkour.GUST_PERIOD, false).x < 0
                && Math.abs(DungeonParkour.gustPush(gale, 0, true).x - DungeonParkour.GUST_PUSH * DungeonParkour.GUST_CROUCH) < 1e-9, "突風の向きと強さ");
        // ゴブリンの地下砦(2026-11-27): 崩れる板。入口に立て、足場は跳べる間隔で、出口から主の間へ。乗ると崩れ、しばらくで戻る
        com.mmmo.world.DungeonLayout.Room gp = com.mmmo.world.GoblinFortLayout.PLAN.room("parkour");
        int gf = com.mmmo.world.GoblinFortLayout.floorY(), gcx = com.mmmo.world.GoblinFortLayout.CX, gcz = com.mmmo.world.GoblinFortLayout.CZ;
        T.check(gp != null && com.mmmo.world.GoblinFortLayout.PLAN.corridor("to_boss") != null && com.mmmo.world.GoblinFortLayout.PLAN.corridor("to_arena") != null, "砦の広間 2 → アスレ → 主の間の通路が無い");
        BlockPos gs = com.mmmo.world.GoblinFortLayout.parkourStart();
        T.check(WorldShape.blockAt(gs.getX(), gs.getY() - 1, gs.getZ()).blocksMotion() && WorldShape.open(gs.getX(), gs.getY(), gs.getZ()), "砦のアスレの入口に立てない");
        T.check(!WorldShape.blockAt(gcx + com.mmmo.world.GoblinFortLayout.PK_U + com.mmmo.world.GoblinFortLayout.PK_HW - 3, gf, gcz + com.mmmo.world.GoblinFortLayout.PK_V).blocksMotion(), "砦のアスレが穴になっていない");
        int prevA = com.mmmo.world.GoblinFortLayout.PK_ENTRY_A, prevL = Integer.MIN_VALUE, prevDy = 0, planks = 0;
        for (int[] st : com.mmmo.world.GoblinFortLayout.PK_STEPS) {
            int ga = st[0] - prevA - 1, gl = prevL == Integer.MIN_VALUE ? 0 : Math.max(0, Math.abs(st[2] - prevL) - 1);
            T.check(Math.hypot(ga, gl) <= 3 && st[3] - prevDy <= 1, "砦の跳べない足場: " + java.util.Arrays.toString(st));
            for (int a = st[0]; a <= st[1]; a++) {
                var b = WorldShape.blockAt(gcx + com.mmmo.world.GoblinFortLayout.PK_U + com.mmmo.world.GoblinFortLayout.PK_HW - a, gf + st[3], gcz + com.mmmo.world.GoblinFortLayout.PK_V + st[2]);
                T.check(b.blocksMotion() && (st[4] == 0 || b.is(net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS)), "砦の足場のブロック: " + b);
                if (st[4] == 1) planks++;
            }
            prevA = st[1];
            prevL = st[2];
            prevDy = st[3];
        }
        T.check(com.mmmo.world.GoblinFortLayout.PK_EXIT_A - prevA - 1 <= 3 && com.mmmo.world.GoblinFortLayout.PK_EXIT_DY - prevDy <= 1, "砦の出口へ跳べない");
        T.check(com.mmmo.world.GoblinFortLayout.crumbleBlocks().size() == planks && planks > 0, "崩れる板の数");
        DungeonParkour.Course gc = DungeonParkour.at(gs.getX(), gs.getZ());
        T.check(gc != null && gc.id().equals("goblin_fort") && gc.gimmick() == DungeonParkour.Gimmick.CRUMBLE, "砦のアスレが崩れる板でない");
        // 崩れる板に乗る → 少し後に崩れる → しばらくで戻る(試験の場に板を置いて確かめる)
        var level = helper.getLevel();
        BlockPos board = com.mmmo.world.GoblinFortLayout.crumbleBlocks().get(0);
        level.setBlock(board, net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
        ServerPlayer q = T.fakePlayer(helper, "crumble");
        q.moveTo(board.getX() + 0.5, board.getY() + 1, board.getZ() + 0.5);
        q.setOnGround(true);
        long now = level.getGameTime();
        T.check(board.equals(DungeonParkour.step(q)) && DungeonParkour.step(q) == null, "乗っても崩れる予約にならない");
        DungeonParkour.tickCrumble(level, now + DungeonParkour.CRUMBLE_DELAY - 1);
        T.check(!level.getBlockState(board).isAir(), "早く崩れた");
        DungeonParkour.tickCrumble(level, now + DungeonParkour.CRUMBLE_DELAY);
        T.check(level.getBlockState(board).isAir(), "板が崩れない");
        DungeonParkour.tickCrumble(level, now + DungeonParkour.CRUMBLE_DELAY + DungeonParkour.CRUMBLE_BACK);
        T.check(level.getBlockState(board).is(net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS), "板が戻らない");
        q.moveTo(gs.getX() + 0.5, gf - 3, gs.getZ() + 0.5);
        T.check(DungeonParkour.check(q) == DungeonParkour.FELL, "砦のアスレで落ちたと見ない");
        // 根の洞(エルダ。2026-11-27): 跳ねる茸。入口と出口の橋、茸の傘、乗ると上へ跳ねる
        DungeonParkour.Course rh = DungeonParkour.course("root_hollow");
        BlockPos rs = com.mmmo.world.RootHollowLayout.parkourStart();
        T.check(DungeonParkour.at(rs.getX(), rs.getZ()) == rh && rh.gimmick() == DungeonParkour.Gimmick.BOUNCE, "根の洞のアスレが跳ねる茸でない");
        T.check(WorldShape.blockAt(rs.getX(), rs.getY() - 1, rs.getZ()).blocksMotion() && WorldShape.open(rs.getX(), rs.getY(), rs.getZ()), "根の洞のアスレの入口に立てない");
        T.check(!rh.crumble().get().isEmpty(), "茸が無い");
        for (BlockPos pad : rh.crumble().get()) T.check(WorldShape.blockAt(pad.getX(), pad.getY(), pad.getZ()).is(net.minecraft.world.level.block.Blocks.RED_MUSHROOM_BLOCK), "茸の傘が無い: " + pad);
        BlockPos pad = rh.crumble().get().get(0);
        level.setBlock(pad, net.minecraft.world.level.block.Blocks.RED_MUSHROOM_BLOCK.defaultBlockState(), 3);
        q.moveTo(pad.getX() + 0.5, pad.getY() + 1, pad.getZ() + 0.5);
        q.setOnGround(true);
        T.check(pad.equals(DungeonParkour.step(q)) && q.getDeltaMovement().y >= DungeonParkour.BOUNCE_UP - 1e-6, "茸で跳ねない");
        // 神殿(エルダ。2026-11-27): 明滅する足場。2 組が交互に出て消え、消える前にひび
        DungeonParkour.Course tp = DungeonParkour.course("overgrown_temple");
        BlockPos ts = com.mmmo.world.TempleLayout.parkourStart();
        T.check(DungeonParkour.at(ts.getX(), ts.getZ()) == tp && tp.gimmick() == DungeonParkour.Gimmick.BLINK && !tp.crumble().get().isEmpty() && !tp.blink2().get().isEmpty(), "神殿のアスレが明滅でない");
        T.check(WorldShape.blockAt(ts.getX(), ts.getY() - 1, ts.getZ()).blocksMotion() && WorldShape.open(ts.getX(), ts.getY(), ts.getZ()), "神殿のアスレの入口に立てない");
        T.check(DungeonParkour.blinkShown(0, 0) && !DungeonParkour.blinkShown(1, 0) && !DungeonParkour.blinkShown(0, DungeonParkour.BLINK_PERIOD / 2)
                && DungeonParkour.blinkShown(1, DungeonParkour.BLINK_PERIOD / 2), "明滅の組が交互でない");
        T.check(DungeonParkour.blinkWarn(0, DungeonParkour.BLINK_PERIOD / 2 - 1) && !DungeonParkour.blinkWarn(0, 0) && DungeonParkour.blinkWarn(1, DungeonParkour.BLINK_PERIOD - 1), "消える前のひび");
        BlockPos b0 = tp.crumble().get().get(0), b1 = tp.blink2().get().get(0);
        level.setBlock(b0, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);   // 区画を読み込む
        level.setBlock(b1, net.minecraft.world.level.block.Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), 3);
        long base = (level.getGameTime() / DungeonParkour.BLINK_PERIOD + 1) * DungeonParkour.BLINK_PERIOD;
        DungeonParkour.tickBlink(level, tp, base);
        T.check(!level.getBlockState(b0).isAir() && level.getBlockState(b1).isAir(), "明滅の 1 組目が出ない");
        DungeonParkour.tickBlink(level, tp, base + DungeonParkour.BLINK_PERIOD / 2);
        T.check(level.getBlockState(b0).isAir() && !level.getBlockState(b1).isAir(), "明滅の 2 組目が出ない");
        // 跳べる間隔: 隣り合う足場の縁と縁は 3 以内、上りは 1 まで(茸の後は 4 まで)
        int prevA2 = com.mmmo.world.TempleLayout.PK_ENTRY_A, prevL2 = Integer.MIN_VALUE, prevDy2 = 0;
        for (int[] st : com.mmmo.world.TempleLayout.PK_STEPS) {
            int ga = st[0] - prevA2 - 1, gl = prevL2 == Integer.MIN_VALUE ? 0 : Math.max(0, Math.abs(st[2] - prevL2) - 1);
            T.check(Math.hypot(ga, gl) <= 3 && st[3] - prevDy2 <= 1, "神殿の跳べない足場: " + java.util.Arrays.toString(st));
            prevA2 = st[1];
            prevL2 = st[2];
            prevDy2 = st[3];
        }
        T.check(com.mmmo.world.TempleLayout.PK_EXIT_A - prevA2 - 1 <= 3 && com.mmmo.world.TempleLayout.PK_EXIT_DY - prevDy2 <= 1, "神殿の出口へ跳べない");
        int prevA3 = com.mmmo.world.RootHollowLayout.PK_ENTRY_A, prevDy3 = 0, prevKind = 0;
        for (int[] st : com.mmmo.world.RootHollowLayout.PK_STEPS) {
            T.check(st[0] - prevA3 - 1 <= 3 && st[4] - prevDy3 <= (prevKind == 1 ? 4 : 1), "根の洞の跳べない足場: " + java.util.Arrays.toString(st));
            prevA3 = st[1];
            prevDy3 = st[4];
            prevKind = st[5];
        }
        T.check(com.mmmo.world.RootHollowLayout.PK_EXIT_A - prevA3 - 1 <= 3 && prevDy3 <= 1, "根の洞の出口へ跳べない");
        // 願いの祭殿(カルム。2026-11-28): 沈む砂の柱。乗っていると沈み、降りると戻る
        DungeonParkour.Course ws = DungeonParkour.course("wish_shrine");
        BlockPos wss = com.mmmo.world.WishShrineLayout.parkourStart();
        T.check(DungeonParkour.at(wss.getX(), wss.getZ()) == ws && ws.gimmick() == DungeonParkour.Gimmick.SINK, "祭殿のアスレが沈む柱でない");
        T.check(WorldShape.blockAt(wss.getX(), wss.getY() - 1, wss.getZ()).blocksMotion() && WorldShape.open(wss.getX(), wss.getY(), wss.getZ()), "祭殿のアスレの入口に立てない");
        for (BlockPos pl : ws.crumble().get()) T.check(WorldShape.blockAt(pl.getX(), pl.getY(), pl.getZ()).is(net.minecraft.world.level.block.Blocks.SAND), "砂の柱が無い: " + pl);
        int prevPa = com.mmmo.world.WishShrineLayout.PK_ENTRY_A, prevPl = 0;
        for (int[] pl : com.mmmo.world.WishShrineLayout.PK_PILLARS) {
            T.check(Math.hypot(pl[0] - prevPa - 1, Math.max(0, Math.abs(pl[1] - prevPl) - 1)) <= 2.5, "祭殿の柱の間が遠い: " + pl[0]);
            prevPa = pl[0];
            prevPl = pl[1];
        }
        BlockPos pil = ws.crumble().get().get(0);
        for (int d = 1; d <= DungeonParkour.SINK_MAX + 1; d++) level.setBlock(pil.below(d), net.minecraft.world.level.block.Blocks.SANDSTONE.defaultBlockState(), 3);
        level.setBlock(pil, net.minecraft.world.level.block.Blocks.SAND.defaultBlockState(), 3);
        level.setBlock(pil.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(pil.above(2), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        q.moveTo(pil.getX() + 0.5, pil.getY() + 1, pil.getZ() + 0.5);
        q.setOnGround(true);
        long t0 = level.getGameTime() + 1000;
        DungeonParkour.tickSink(level, ws, t0, java.util.List.of(q));
        DungeonParkour.tickSink(level, ws, t0 + DungeonParkour.SINK_EVERY, java.util.List.of(q));
        T.check(level.getBlockState(pil).isAir() && level.getBlockState(pil.below()).is(net.minecraft.world.level.block.Blocks.SAND), "乗っても柱が沈まない");
        q.moveTo(wss.getX() + 0.5, wss.getY(), wss.getZ() + 0.5);
        DungeonParkour.tickSink(level, ws, t0 + DungeonParkour.SINK_EVERY + DungeonParkour.RISE_EVERY, java.util.List.of(q));
        T.check(level.getBlockState(pil).is(net.minecraft.world.level.block.Blocks.SAND), "降りても柱が戻らない");
        // 盗賊の砦(カルム。2026-11-28): 火の罠。2 組が交互、予兆の後に火。噴き口の列に居ると燃える
        DungeonParkour.Course bf = DungeonParkour.course("bandit_fort");
        BlockPos bs = com.mmmo.world.BanditFortLayout.parkourStart();
        T.check(DungeonParkour.at(bs.getX(), bs.getZ()) == bf && bf.gimmick() == DungeonParkour.Gimmick.FLAME && !bf.crumble().get().isEmpty() && !bf.blink2().get().isEmpty(), "砦のアスレが火の罠でない");
        T.check(WorldShape.blockAt(bs.getX(), bs.getY() - 1, bs.getZ()).blocksMotion() && WorldShape.open(bs.getX(), bs.getY(), bs.getZ()), "盗賊の砦のアスレの入口に立てない");
        T.check(DungeonParkour.flamePhase(0, 0) == 1 && DungeonParkour.flamePhase(0, DungeonParkour.FLAME_WARN) == 2 && DungeonParkour.flamePhase(1, DungeonParkour.FLAME_WARN) == 0
                && DungeonParkour.flamePhase(1, DungeonParkour.FLAME_PERIOD / 2 + DungeonParkour.FLAME_WARN) == 2, "火の罠の段");
        BlockPos jet = bf.crumble().get().get(0);
        q.moveTo(jet.getX() + 0.5, jet.getY() + 6, jet.getZ() + 0.5);
        q.clearFire();
        int burned = DungeonParkour.tickFlame(level, bf, (level.getGameTime() / DungeonParkour.FLAME_PERIOD + 20) * DungeonParkour.FLAME_PERIOD + DungeonParkour.FLAME_WARN, java.util.List.of(q));
        T.check(burned >= 1 && q.isOnFire(), "火柱に居ても燃えない");
        q.clearFire();
        int prevBa = com.mmmo.world.BanditFortLayout.PK_ENTRY_A, prevBl = Integer.MIN_VALUE, prevBd = 0;
        for (int[] st : com.mmmo.world.BanditFortLayout.PK_STEPS) {
            int ga = st[0] - prevBa - 1, gl = prevBl == Integer.MIN_VALUE ? 0 : Math.max(0, Math.abs(st[2] - prevBl) - 1);
            T.check(Math.hypot(ga, gl) <= 3 && st[3] - prevBd <= 1, "砦の跳べない足場: " + java.util.Arrays.toString(st));
            prevBa = st[1];
            prevBl = st[2];
            prevBd = st[3];
        }
        T.check(com.mmmo.world.BanditFortLayout.PK_EXIT_A - prevBa - 1 <= 3 && -prevBd <= 1, "盗賊の砦の出口へ跳べない");
        // 死者の都(ノクト。2026-11-28): 見えない足場。透明な壁で、足場の間は跳べる
        DungeonParkour.Course dc = DungeonParkour.course("dead_city");
        BlockPos ds = com.mmmo.world.DeadCityLayout.parkourStart();
        T.check(DungeonParkour.at(ds.getX(), ds.getZ()) == dc && dc.gimmick() == DungeonParkour.Gimmick.GHOST, "死者の都のアスレが見えない足場でない");
        T.check(WorldShape.blockAt(ds.getX(), ds.getY() - 1, ds.getZ()).blocksMotion() && WorldShape.open(ds.getX(), ds.getY(), ds.getZ()), "死者の都のアスレの入口に立てない");
        T.check(!dc.crumble().get().isEmpty(), "見えない足場が無い");
        for (BlockPos gh : dc.crumble().get()) T.check(WorldShape.blockAt(gh.getX(), gh.getY(), gh.getZ()).is(net.minecraft.world.level.block.Blocks.BARRIER), "見えない足場が透明な壁でない: " + gh);
        int prevDa = com.mmmo.world.DeadCityLayout.PK_ENTRY_A, prevDl = 0, prevDd = 0;
        for (int[] st : com.mmmo.world.DeadCityLayout.PK_STEPS) {
            T.check(Math.hypot(st[0] - prevDa - 1, Math.max(0, Math.abs(st[1] - prevDl) - 1)) <= 3 && st[2] - prevDd <= 1, "死者の都の跳べない足場: " + java.util.Arrays.toString(st));
            prevDa = st[0];
            prevDl = st[1];
            prevDd = st[2];
        }
        T.check(com.mmmo.world.DeadCityLayout.PK_EXIT_A - prevDa - 1 <= 3 && -prevDd <= 1, "死者の都の出口へ跳べない");
        // 操り人形の館(ノクト。2026-11-28): 奈落の床。板の列が波のように開いて閉じ、開く前は赤い板
        DungeonParkour.Course pm = DungeonParkour.course("puppet_manor");
        BlockPos ps = com.mmmo.world.PuppetManorLayout.parkourStart();
        T.check(DungeonParkour.at(ps.getX(), ps.getZ()) == pm && pm.gimmick() == DungeonParkour.Gimmick.TRAP, "館のアスレが奈落の床でない");
        T.check(WorldShape.blockAt(ps.getX(), ps.getY() - 1, ps.getZ()).blocksMotion() && WorldShape.open(ps.getX(), ps.getY(), ps.getZ()), "館のアスレの入口に立てない");
        BlockPos tile = pm.crumble().get().get(0);
        int ta = com.mmmo.world.PuppetManorLayout.pkA(tile.getX());
        T.check(WorldShape.blockAt(tile.getX(), tile.getY(), tile.getZ()).is(net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS)
                && !WorldShape.blockAt(tile.getX(), tile.getY() - 1, tile.getZ()).blocksMotion(), "奈落の床が板の下に穴でない");
        level.setBlock(tile, net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
        q.moveTo(tile.getX() + 0.5, tile.getY() + 1, tile.getZ() + 0.5);
        long k = level.getGameTime() / 50 + 100;
        DungeonParkour.tickTrap(level, pm, DungeonParkour.TRAP_STEP * (10 * k + ta), java.util.List.of(q));
        T.check(level.getBlockState(tile).isAir(), "奈落の床が開かない");
        DungeonParkour.tickTrap(level, pm, DungeonParkour.TRAP_STEP * (10 * k + ta + 5), java.util.List.of(q));
        T.check(level.getBlockState(tile).is(net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS), "奈落の床が閉じない");
        DungeonParkour.tickTrap(level, pm, DungeonParkour.TRAP_STEP * (10 * k + ta + 9), java.util.List.of(q));
        T.check(level.getBlockState(tile).is(net.minecraft.world.level.block.Blocks.CRIMSON_PLANKS), "開く前の赤い板が無い");
        // 氷の砦(グラシエ。2026-11-28): 滑る氷。足場は青い氷で、跳べる間隔
        DungeonParkour.Course ifc = DungeonParkour.course("ice_fortress");
        BlockPos is = com.mmmo.world.FortressLayout.parkourStart();
        T.check(DungeonParkour.at(is.getX(), is.getZ()) == ifc && ifc.gimmick() == DungeonParkour.Gimmick.SLIP, "氷の砦のアスレが滑る氷でない");
        T.check(WorldShape.blockAt(is.getX(), is.getY() - 1, is.getZ()).blocksMotion() && WorldShape.open(is.getX(), is.getY(), is.getZ()), "氷の砦のアスレの入口に立てない");
        for (BlockPos ice : ifc.crumble().get()) T.check(WorldShape.blockAt(ice.getX(), ice.getY(), ice.getZ()).is(net.minecraft.world.level.block.Blocks.BLUE_ICE), "青い氷の足場が無い: " + ice);
        int prevIa = com.mmmo.world.FortressLayout.PK_ENTRY_A, prevIl = Integer.MIN_VALUE, prevId = 0;
        for (int[] st : com.mmmo.world.FortressLayout.PK_STEPS) {
            int ga = st[0] - prevIa - 1, gl = prevIl == Integer.MIN_VALUE ? 0 : Math.max(0, Math.abs(st[2] - prevIl) - 1);
            T.check(Math.hypot(ga, gl) <= 3 && st[3] - prevId <= 1, "氷の砦の跳べない足場: " + java.util.Arrays.toString(st));
            prevIa = st[1];
            prevIl = st[2];
            prevId = st[3];
        }
        T.check(com.mmmo.world.FortressLayout.PK_EXIT_A - prevIa - 1 <= 3 && -prevId <= 1, "氷の砦の出口へ跳べない");
        // 廃坑(グラシエ。2026-11-28): 落石。予兆の後に、的の足場の上の人を弾く(外の人は弾かない)
        DungeonParkour.Course mc = DungeonParkour.course("bergholm_mine");
        BlockPos ms = com.mmmo.world.OldMineLayout.parkourStart();
        T.check(DungeonParkour.at(ms.getX(), ms.getZ()) == mc && mc.gimmick() == DungeonParkour.Gimmick.ROCKS, "廃坑のアスレが落石でない");
        T.check(WorldShape.blockAt(ms.getX(), ms.getY() - 1, ms.getZ()).blocksMotion() && WorldShape.open(ms.getX(), ms.getY(), ms.getZ()), "廃坑のアスレの入口に立てない");
        for (BlockPos rt : mc.crumble().get()) T.check(WorldShape.blockAt(rt.getX(), rt.getY(), rt.getZ()).is(net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS), "廃坑の足場の板が無い: " + rt);
        int prevMa = com.mmmo.world.OldMineLayout.PK_ENTRY_A, prevMl = 0, prevMw = 1, prevMd = 0;
        for (int[] st : com.mmmo.world.OldMineLayout.PK_STEPS) {
            int gl = Math.max(0, Math.max(st[1] - (prevMl + prevMw - 1), prevMl - (st[1] + st[3] - 1)) - 1);
            T.check(Math.hypot(st[0] - prevMa - 1, gl) <= 3 && st[2] - prevMd <= 1, "廃坑の跳べない足場: " + java.util.Arrays.toString(st));
            prevMa = st[0];
            prevMl = st[1];
            prevMw = st[3];
            prevMd = st[2];
        }
        T.check(com.mmmo.world.OldMineLayout.PK_EXIT_A - prevMa - 1 <= 3 && -prevMd <= 1, "廃坑の出口へ跳べない");
        long rt0 = (level.getGameTime() / DungeonParkour.ROCK_EVERY + 50) * DungeonParkour.ROCK_EVERY;
        BlockPos rock = DungeonParkour.rockTarget(mc, rt0);
        q.moveTo(rock.getX() + 0.5, rock.getY() + 1, rock.getZ() + 0.5);
        T.check(DungeonParkour.tickRocks(level, mc, rt0, java.util.List.of(q)) == 0, "予兆の間に岩が当たった");
        q.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        T.check(DungeonParkour.tickRocks(level, mc, rt0 + DungeonParkour.ROCK_WARN, java.util.List.of(q)) == 1
                && q.getDeltaMovement().horizontalDistance() >= DungeonParkour.ROCK_PUSH - 1e-6, "落石が当たらない");
        q.moveTo(rock.getX() + 4.5, rock.getY() + 1, rock.getZ() + 0.5);
        T.check(DungeonParkour.tickRocks(level, mc, rt0 + DungeonParkour.ROCK_WARN, java.util.List.of(q)) == 0, "的の外でも落石が当たる");
        helper.succeed();
    }

    /** 全部の砦に城壁がある: 門の所を除く周りの一周が、地面から壁の高さまで途切れない(地形の形で確かめる)。 */
    @GameTest(template = "empty")
    public static void everyFortHasWalls(GameTestHelper helper) {
        int h = com.mmmo.world.FortLayout.HALF - 1;
        for (WorldLayout.Fort f : WorldLayout.FORTS) {
            for (int a = -h; a <= h; a++) {
                for (int[] l : new int[][] {{a, -h}, {a, h}, {-h, a}, {h, a}}) {
                    if (com.mmmo.world.FortLayout.gatehouse(l[0], l[1]) || com.mmmo.world.FortLayout.tower(l[0], l[1])) continue;   // 塔は中が空く
                    int[] w = com.mmmo.world.FortLayout.world(f, l[0], l[1]);
                    for (int y = f.y() + 1; y <= f.y() + com.mmmo.world.FortLayout.WALL_H; y++)
                        T.check(WorldShape.blockAt(w[0], y, w[1]).blocksMotion(), f.id() + " の城壁が途切れる: " + w[0] + " " + y + " " + w[1]);
                }
            }
        }
        helper.succeed();
    }

    /** ドット調の打撃の粒(試し): 形ごとに 7 色 × 種類 × コマの絵がそろい、爽快な打撃と振りの音のファイルを音の名前が指す。 */
    @GameTest(template = "empty")
    public static void pixelHitFxAndCrunchSounds(GameTestHelper helper) throws Exception {
        String[][] shapes = {{"petal", "12"}, {"shard", "4"}, {"ring", "6"}, {"splat", "6"}, {"cube", "1"}, {"slash", "3"}};
        for (String[] sh : shapes) {
            com.google.gson.JsonObject o;
            try (InputStream in = Mmmo.class.getResourceAsStream("/assets/mmmo/particles/px_" + sh[0] + ".json")) {
                T.check(in != null, "粒の定義が無い: " + sh[0]);
                o = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            }
            var tex = o.getAsJsonArray("textures");
            T.check(tex.size() == 7 * Integer.parseInt(sh[1]), sh[0] + " の絵の数: " + tex.size());
            for (var t : tex) T.check(Mmmo.class.getResource("/assets/mmmo/textures/particle/" + t.getAsString().substring(5) + ".png") != null, "絵が無い: " + t);
        }
        com.google.gson.JsonObject snd;
        try (InputStream in = Mmmo.class.getResourceAsStream("/assets/mmmo/sounds.json")) {
            snd = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        }
        for (String ev : new String[] {"hit.light", "hit.heavy", "hit.ultimate", "mat.flesh", "swing.light", "swing.heavy"}) {
            String f = snd.getAsJsonObject(ev).getAsJsonArray("sounds").get(0).getAsJsonObject().get("name").getAsString();
            T.check(f.contains("crunch_") && Mmmo.class.getResource("/assets/mmmo/sounds/" + f.substring(5) + ".ogg") != null, ev + " の向き先: " + f);
        }
        helper.succeed();
    }

    /** 予兆の色: 最初は薄い赤 → 発動が迫るほど濃く、縁の帯が太く、真ん中から外へ埋まる → 発動で真っ赤。外は透明。段で変わる。 */
    @GameTest(template = "empty")
    public static void telegraphGetsDeeperThenRed(GameTestHelper helper) {
        java.util.function.ToIntFunction<Integer> alpha = c -> c >>> 24;
        int early = com.mmmo.ui.TelegraphLook.cell(0.05F, -3F, 0.6F, 0.5F, 0F), late = com.mmmo.ui.TelegraphLook.cell(0.9F, -3F, 0.95F, 0.5F, 0F);
        T.check(alpha.applyAsInt(early) < alpha.applyAsInt(late), "迫るほど濃くならない: " + Integer.toHexString(early) + " / " + Integer.toHexString(late));
        T.check(alpha.applyAsInt(early) < 90, "最初が薄くない: " + Integer.toHexString(early));
        int filled = com.mmmo.ui.TelegraphLook.cell(0.5F, -3F, 0.3F, 0.5F, 0F), notYet = com.mmmo.ui.TelegraphLook.cell(0.5F, -3F, 0.8F, 0.5F, 0F);
        T.check(alpha.applyAsInt(filled) > alpha.applyAsInt(notYet) && (filled & 0xFFFFFF) == com.mmmo.ui.TelegraphLook.FILL_RGB, "真ん中から埋まらない");
        // 縁の帯は迫るほど太い(同じ深さの升が、最初は帯の外、後で帯の中)
        T.check((com.mmmo.ui.TelegraphLook.cell(0.05F, -0.5F, 0.99F, 0.0F, 0F) & 0xFFFFFF) != com.mmmo.ui.TelegraphLook.RIM_IN_RGB
                && (com.mmmo.ui.TelegraphLook.cell(0.95F, -0.5F, 0.99F, 0.0F, 0F) & 0xFFFFFF) == com.mmmo.ui.TelegraphLook.RIM_IN_RGB, "縁の帯が伸びない");
        int flash = com.mmmo.ui.TelegraphLook.cell(1F, -3F, 0.5F, 0.5F, 1F);
        T.check((flash & 0xFFFFFF) == com.mmmo.ui.TelegraphLook.FLASH_RGB && alpha.applyAsInt(flash) > 180, "発動で真っ赤にならない");
        T.check(com.mmmo.ui.TelegraphLook.cell(0.5F, 0.2F, 0.5F, 0.5F, 0F) == 0, "外が塗られる");
        java.util.Set<Integer> steps = new java.util.HashSet<>();
        for (int i = 0; i <= 100; i++) steps.add(alpha.applyAsInt(com.mmmo.ui.TelegraphLook.cell(i / 100F, -3F, 1.5F, 0.5F, 0F)));
        T.check(steps.size() <= com.mmmo.ui.TelegraphLook.STEPS + 1, "なめらかに変わる(段でない): " + steps.size());
        helper.succeed();
    }

    /**
     * レイドの登場演出のカメラ(2026-11-26 の直し: 模型の頭を狙う): 模型の前(-z)は体の向きの前になる。
     * 距離は頭の先より前(体の中に入らない)、頭が大きいほど遠く、模型の高さより大きくは引かない。
     */
    @GameTest(template = "empty")
    public static void raidIntroFramesHead(GameTestHelper helper) {
        net.minecraft.world.phys.Vec3 f = com.mmmo.ui.RaidIntroTimeline.modelToWorld(new net.minecraft.world.phys.Vec3(0, 0, -1), 2, 0F);
        T.check(Math.abs(f.x) < 1e-6 && Math.abs(f.z - 2) < 1e-6, "南向きの体で模型の前が南でない: " + f);
        net.minecraft.world.phys.Vec3 w = com.mmmo.ui.RaidIntroTimeline.modelToWorld(new net.minecraft.world.phys.Vec3(0, 0, -1), 1, 90F);
        net.minecraft.world.phys.Vec3 look = net.minecraft.world.phys.Vec3.directionFromRotation(0F, 90F);
        T.check(w.distanceTo(look) < 1e-6, "西向きの体で模型の前が体の前でない: " + w + " / " + look);
        // 火口の竜くらい(頭 6・前へ 3.6・高さ 21): 頭の先より前で、頭の付け根から 10 ブロックより遠い
        double dragon = com.mmmo.ui.RaidIntroTimeline.frameDistance(6.0, 21.0, 3.6, 70);
        T.check(dragon > 3.6 + com.mmmo.ui.RaidIntroTimeline.NEAR - 1e-6 && dragon > 10, "竜の頭が収まらない: " + dragon);
        // 鯨くらい(頭が前へ長い): 頭の先より前
        T.check(com.mmmo.ui.RaidIntroTimeline.frameDistance(2.3, 3.2, 2.3, 70) >= 2.3 + com.mmmo.ui.RaidIntroTimeline.NEAR, "鯨の頭の中に入る");
        // 頭が大きいほど遠く、模型の高さで頭打ち
        T.check(com.mmmo.ui.RaidIntroTimeline.frameDistance(4, 30, 0, 70) > com.mmmo.ui.RaidIntroTimeline.frameDistance(2, 30, 0, 70), "頭が大きくても遠くならない");
        T.check(com.mmmo.ui.RaidIntroTimeline.frameDistance(10, 5, 0, 70) == com.mmmo.ui.RaidIntroTimeline.frameDistance(20, 5, 0, 70), "模型の高さより引く");
        helper.succeed();
    }

    /** レイドの登場演出の時間割: 帯が入って出る → その後にカメラを寄せる(押し込む) → 終わる。全部のレイドボスに一言の文がある。 */
    @GameTest(template = "empty")
    public static void raidIntroTimeline(GameTestHelper helper) throws Exception {
        // 2026-12-12 の作り直し: 黒帯の中でなめ上げ → 咆哮で押し込む → 名前を叩きつける → 終わる
        T.check(com.mmmo.ui.RaidIntroTimeline.bars(0F) == 0F && com.mmmo.ui.RaidIntroTimeline.bars(40F) == 1F && com.mmmo.ui.RaidIntroTimeline.bars(com.mmmo.ui.RaidIntroTimeline.END) == 0F, "黒帯");
        T.check(com.mmmo.ui.RaidIntroTimeline.orbit(0F) > 30F && com.mmmo.ui.RaidIntroTimeline.orbit(com.mmmo.ui.RaidIntroTimeline.ROAR) == 0F, "回り込み");
        T.check(com.mmmo.ui.RaidIntroTimeline.distance(0F) > com.mmmo.ui.RaidIntroTimeline.distance(com.mmmo.ui.RaidIntroTimeline.ROAR)
                && com.mmmo.ui.RaidIntroTimeline.distance(com.mmmo.ui.RaidIntroTimeline.ROAR) > com.mmmo.ui.RaidIntroTimeline.distance(com.mmmo.ui.RaidIntroTimeline.ROAR + com.mmmo.ui.RaidIntroTimeline.PUSH), "押し込まない");
        T.check(com.mmmo.ui.RaidIntroTimeline.nameAlpha(com.mmmo.ui.RaidIntroTimeline.ROAR - 1F) == 0F && com.mmmo.ui.RaidIntroTimeline.nameAlpha(com.mmmo.ui.RaidIntroTimeline.ROAR + 20F) == 1F, "名前が咆哮の後に出ない");
        T.check(com.mmmo.ui.RaidIntroTimeline.nameScale(com.mmmo.ui.RaidIntroTimeline.ROAR + com.mmmo.ui.RaidIntroTimeline.NAME_DELAY) > 2F && Math.abs(com.mmmo.ui.RaidIntroTimeline.nameScale(com.mmmo.ui.RaidIntroTimeline.ROAR + 30F) - 1F) < 1e-4, "叩きつけ");
        T.check(com.mmmo.ui.RaidIntroTimeline.after(com.mmmo.ui.RaidIntroTimeline.ROAR + 1F, com.mmmo.ui.RaidIntroTimeline.SHAKE_LEN) > 0.8F && com.mmmo.ui.RaidIntroTimeline.after(com.mmmo.ui.RaidIntroTimeline.ROAR - 1F, com.mmmo.ui.RaidIntroTimeline.SHAKE_LEN) == 0F, "咆哮の揺れ");
        T.check(com.mmmo.ui.RaidIntroTimeline.done(com.mmmo.ui.RaidIntroTimeline.END) && !com.mmmo.ui.RaidIntroTimeline.done(com.mmmo.ui.RaidIntroTimeline.END - 1F), "終わらない");
        Map<String, String> lang;
        try (InputStream in = Mmmo.class.getResourceAsStream("/assets/mmmo/lang/ja_jp.json")) {
            lang = new com.google.gson.Gson().fromJson(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8),
                    new com.google.gson.reflect.TypeToken<Map<String, String>>() {}.getType());
        }
        for (var site : com.mmmo.world.Raids.SITES) T.check(lang.containsKey("mmmo.raid.intro." + site.id), "一言が無い: " + site.id);
        for (var site : com.mmmo.world.Raids.SITES) T.check(lang.containsKey("mmmo.raid.epithet." + site.id), "異名が無い: " + site.id);
        helper.succeed();
    }

    /** 砦の破壊モード: 砦の外では入れない。入っている間だけ一瞬で壊せる速さ。本丸は真ん中、旗は地下 1 階。 */
    @GameTest(template = "empty")
    public static void fortBuildModeAndKeep(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "fort_build");
        T.check("mmmo.fort.build_outside".equals(com.mmmo.world.FortBuild.problem(p)), "砦の外で入れる");
        com.mmmo.world.FortBuild.toggle(p);
        T.check(!com.mmmo.world.FortBuild.active(p), "砦の外で入った");
        com.mmmo.world.FortBuild.setClient(p.getUUID(), true);
        T.check(com.mmmo.world.FortBuild.active(p), "入らない");
        com.mmmo.world.FortBuild.setClient(p.getUUID(), false);
        for (WorldLayout.Fort f : WorldLayout.FORTS) {
            T.check(com.mmmo.world.FortLayout.keep(0, 0) && com.mmmo.world.FortLayout.dais(0, 0), "本丸が真ん中でない");
            T.check(com.mmmo.world.Forts.flagPos(f).getY() == f.y() - com.mmmo.world.FortLayout.BASEMENT_DEPTH + 1, f.id() + ": 旗が地下 1 階でない");
            // 大広間から地下へ下りる段: 一番上は大広間の床の 1 つ下、一番下は地下の床
            int[] top = com.mmmo.world.FortLayout.world(f, com.mmmo.world.FortLayout.STAIR_X0, com.mmmo.world.FortLayout.KEEP_Z0 + com.mmmo.world.FortLayout.STAIR_R0);
            int[] bottom = com.mmmo.world.FortLayout.world(f, com.mmmo.world.FortLayout.STAIR_X0, com.mmmo.world.FortLayout.KEEP_Z0 + com.mmmo.world.FortLayout.STAIR_R0 + com.mmmo.world.FortLayout.BASEMENT_DEPTH - 1);
            T.check(WorldShape.open(top[0], f.y(), top[1]) && WorldShape.blockAt(top[0], f.y() - 1, top[1]).blocksMotion(), f.id() + ": 段の上");
            T.check(WorldShape.open(bottom[0], f.y() - com.mmmo.world.FortLayout.BASEMENT_DEPTH + 1, bottom[1]), f.id() + ": 段の下");
        }
        helper.succeed();
    }

    /** 剣と盾の召喚は召喚士だけ: ほかのクラスは本で覚えられない。 */
    @GameTest(template = "empty")
    public static void summonArmsSummonerOnly(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "summon_only");
        com.mmmo.playerclass.Progression.assignClass(p, com.mmmo.playerclass.ClassDefs.KNIGHT);
        for (String id : new String[] {"summon_blade", "summon_shield"}) {
            T.check(com.mmmo.playerclass.Progression.learn(p, id) == com.mmmo.playerclass.Progression.Learn.CLASS_ONLY, "騎士が覚えた: " + id);
            T.check(com.mmmo.skill.SkillOwners.allowed("summoner", id) && !com.mmmo.skill.SkillOwners.allowed("mage", id), "使える人: " + id);
        }
        T.check(!com.mmmo.playerclass.Progression.get(p).learned().contains("summon_blade"), "覚えた記録が残った");
        helper.succeed();
    }

    /** ギルド: 採集と探索の依頼が掲示板の型にあり、採ると進み、狩場へ行くと見て回ったことになり、報告できる。 */
    @GameTest(template = "empty")
    public static void guildGatherAndExplore(GameTestHelper helper) {
        for (String board : new String[] {"riefe", "elda", "calm", "glacie", "noct"}) {
            GuildBoardDef def = Guild.LOADER.get(Mmmo.id(board));
            T.check(def.requests().stream().anyMatch(t -> GuildBoardDef.GATHER.equals(t.type())) && def.requests().stream().anyMatch(t -> GuildBoardDef.EXPLORE.equals(t.type())), board + " に採集・探索が無い");
            T.check(def.requests().stream().filter(t -> !GuildBoardDef.KILL.equals(t.type())).count() > def.requests().stream().filter(t -> GuildBoardDef.KILL.equals(t.type())).count(), board + " の討伐以外が少ない");
        }
        ServerPlayer p = T.fakePlayer(helper, "guild_more");
        p.setData(com.mmmo.core.registry.ModAttachments.GUILD.get(), com.mmmo.guild.GuildData.NEW);
        ResourceLocation herbs = Mmmo.id("meadow_herbs");
        Guild.takeForTest(p, GuildBoardDef.GATHER, herbs, 2, 3);
        Guild.onGather(p, herbs);
        Guild.onGather(p, Mmmo.id("oak_stump"));
        T.check(Guild.tracked(p).get(0).value() == 1, "採集の進み");
        Guild.onGather(p, herbs);
        T.check(Guild.report(p, 0), "採集を報告できない");
        WorldLayout.Zone zone = WorldLayout.ZONES.stream().filter(z -> z.id().equals("riefe_lakeshore")).findFirst().orElseThrow();
        Guild.takeForTest(p, GuildBoardDef.EXPLORE, Mmmo.id(zone.id()), 1, 8);
        Guild.checkExplore(p);
        T.check(Guild.tracked(p).get(0).value() == 0, "行く前に見て回ったことになる");
        p.moveTo(zone.x() + 0.5, 80, zone.z() + 0.5);
        Guild.checkExplore(p);
        T.check(Guild.tracked(p).get(0).value() == 1 && Guild.report(p, 0), "探索を終えられない");
        helper.succeed();
    }
}
