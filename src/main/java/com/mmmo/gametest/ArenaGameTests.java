package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.arena.Arena;
import com.mmmo.arena.ArenaBoard;
import com.mmmo.arena.ArenaLog;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.party.LevelSync;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.CalmArenaLayout;
import com.mmmo.world.CalmLandmarks;
import com.mmmo.world.Continent;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 砂の闘技場(P4。対人の試合): 置き場所と形、試合の流れ(並ぶ・揃える・打ち合い・1 本・時間切れ・勝ち負け・印・順位)、試合の外では対人の傷が通らない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArenaGameTests {

    private static final int CX = CalmArenaLayout.CX, CZ = CalmArenaLayout.CZ, G = CalmArenaLayout.G;

    /** カルムの中で、拠点・狩場・洞窟・名所・祭壇と重ならない。都の転移地点から受付の前へ歩ける。観客席へ下りられ、試合場へは歩いて入れない。 */
    @GameTest(template = "empty", timeoutTicks = 3000)
    public static void arenaIsBuilt(GameTestHelper helper) {
        render();
        int reach = CalmArenaLayout.B + (int) CalmArenaLayout.EDGE;
        T.check(Continent.regionAt(CX, CZ) == Continent.Region.CALM, "カルムの外");
        for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(CX, CZ) > s.radius() + s.blend() + reach, "拠点 " + s.id() + " に近い");
        for (WorldLayout.City c : WorldLayout.CITIES) T.check(Math.hypot(CX - c.x(), CZ - c.z()) > WorldLayout.CITY_R + WorldLayout.CITY_BLEND + reach, "都 " + c.id() + " に近い");
        for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(Math.hypot(CX - z.x(), CZ - z.z()) > z.radius() + reach, "狩場 " + z.id() + " に重なる");
        for (EldaCaves.Cave c : EldaCaves.EVERY) T.check(CX + reach < c.x0() || c.x1() < CX - reach || CZ + reach < c.z0() || c.z1() < CZ - reach, "洞窟 " + c.id() + " に重なる");
        for (CalmLandmarks.Landmark l : CalmLandmarks.ALL)
            T.check(CalmArenaLayout.w(l.x() - CX, l.z() - CZ) > CalmArenaLayout.EDGE + l.r() + 2, "名所 " + l.id() + " に近い");
        for (EldaAltars.Altar a : EldaAltars.EVERY) T.check(Math.hypot(CX - a.x(), CZ - a.z()) > a.r() + reach + 4, "祭壇 " + a.id() + " に近い");
        int edge = (int) CalmArenaLayout.EDGE + 3;
        for (int[] d : new int[][] {{CalmArenaLayout.A + edge, 0}, {-CalmArenaLayout.A - edge, 0}, {0, CalmArenaLayout.B + edge}, {0, -CalmArenaLayout.B - edge}}) {
            int h = WorldShape.height(CX + d[0], CZ + d[1]);
            T.check(Math.abs(h - G) <= 5 && h >= WorldShape.SEA, "周りの地面と闘技場の地面の高さが離れている: " + h + " と " + G + "(" + d[0] + ", " + d[1] + ")");
        }
        T.check(WorldShape.blockAt(CX, G, CZ).is(Blocks.CHISELED_SANDSTONE), "試合場の真ん中の紋が無い");
        for (int k = 0; k < 2; k++) {
            double[] s = CalmArenaLayout.start(k);
            T.check(WorldShape.open((int) Math.floor(s[0]), (int) s[1], (int) Math.floor(s[2])), "闘士の立つ所に立てない: " + k);
            T.check(CalmArenaLayout.inPit(s[0], s[1], s[2]), "闘士の立つ所が試合場の外: " + k);
        }
        T.check(WorldShape.blockAt(CX + CalmArenaLayout.A + 1, G + 6, CZ + 4).is(Blocks.BARRIER), "試合場の縁の見えない壁が無い");
        // 外壁: 北東の柱は一番上まで、北の一番上に帯、南西は最上層が崩れている。皇帝の席の金
        T.check(WorldShape.solid(WorldShape.blockAt(CX + 28, G + 3, CZ + 2)) && WorldShape.solid(WorldShape.blockAt(CX + 28, G + 20, CZ + 2)), "東の外壁の柱が無い");
        T.check(WorldShape.solid(WorldShape.blockAt(CX, G + CalmArenaLayout.TOP, CZ - 34)), "北の外壁の一番上の帯が無い");
        T.check(CalmArenaLayout.wallTop(-18, 25) < G + CalmArenaLayout.TOP - 2 && WorldShape.blockAt(CX - 18, G + CalmArenaLayout.TOP, CZ + 25).isAir(), "南西の外壁が崩れていない");
        T.check(WorldShape.blockAt(CX - CalmArenaLayout.A - 2, G + 4, CZ + 2).is(Blocks.GOLD_BLOCK), "皇帝の席が無い");
        int[] lobby = CalmArenaLayout.lobby();
        T.check(WorldShape.open(lobby[0], lobby[1], lobby[2]) && !CalmArenaLayout.inPit(lobby[0], lobby[1], lobby[2]), "受付の前に立てない");
        T.check(WorldShape.open(CX + CalmArenaLayout.CLERK_U, G + 1, CZ + CalmArenaLayout.CLERK_V), "受付の人の立つ所に立てない");
        T.check(WorldShape.blockAt(CX + CalmArenaLayout.CLERK_U, G + 4, CZ + CalmArenaLayout.CLERK_V).is(Blocks.RED_WOOL)
                || WorldShape.blockAt(CX + CalmArenaLayout.CLERK_U, G + 4, CZ + CalmArenaLayout.CLERK_V).is(Blocks.WHITE_WOOL), "受付の小屋に屋根が無い");
        var badr = T.resourceJson("/data/mmmo/rpg/npcs/badr.json").getAsJsonObject();
        T.check(badr.get("x").getAsInt() == CX + CalmArenaLayout.CLERK_U && badr.get("z").getAsInt() == CZ + CalmArenaLayout.CLERK_V, "受付の人が小屋の中に居ない");
        TravelPoints.Point city = TravelPoints.plaza("calmard");
        T.check(Paths.walk(new BlockPos(city.x(), city.y(), city.z() + 1), lobby[0], lobby[2], 1) >= 0, "都の転移地点から受付の前へ歩いて行けない");
        BlockPos from = new BlockPos(lobby[0], lobby[1], lobby[2]);
        // 東の入口のアーチ → 回廊 → 階段の通路 → 下の席・一番上の席。回廊を回って西の席へ。試合場へは歩いて入れない
        T.check(Paths.walk(from, CX + 24, CZ, 0) >= 0, "東の入口から回廊へ入れない");
        T.check(Paths.walk(from, CX + 15, CZ + 4, 0) >= 0, "階段の通路から下の席へ行けない");
        T.check(Paths.walk(from, CX + 25, CZ + 6, 0) >= 0, "一番上の席へ行けない");
        T.check(Paths.walk(from, CX - 16, CZ + 5, 0) >= 0, "西の席へ行けない");
        T.check(Paths.walk(from, CX, CZ, 2) < 0, "観客が試合場へ歩いて入れる");
        helper.succeed();
    }

    /**
     * 試合の流れ(1 つの tick の中で進める。試合の状態は 1 つだけなので、闘技場の状態を使う確認は全部ここ):
     * 遠くでは並べない → 並ぶ → 試合(立つ所・Lv30 に揃う・数えの間は打てない)→ 打ち合い(相手だけ打てる)→ 1 本(体力が戻る)→
     * 時間切れは残り体力の多い方 → 2 本先取で終わり(受付へ戻る・レベルが戻る・印・戦績・順位)→ 試合場を出ると負け → 印の 1 日の上限と交換。
     */
    @GameTest(template = "empty")
    public static void arenaMatchFlow(GameTestHelper helper) {
        ServerPlayer a = T.fakePlayer(helper, "arena_a"), b = T.fakePlayer(helper, "arena_b"), c = T.fakePlayer(helper, "arena_c");
        for (ServerPlayer p : new ServerPlayer[] {a, b, c}) {
            Progression.assignClass(p, "knight");
            p.setData(ModAttachments.ARENA, ArenaLog.NEW);
            p.getInventory().clearContent();
        }
        Arena.reset(a, b);
        try {
            int own = Progression.get(a).level();
            T.check(!Arena.allows(a, b), "試合の外で対人の傷が通る");
            a.moveTo(CX + 300, G + 1, CZ);
            T.check(Arena.join(a) == Arena.Join.FAR, "遠くで並べた");
            int[] lobby = CalmArenaLayout.lobby();
            a.moveTo(lobby[0] + 0.5, lobby[1], lobby[2] + 0.5);
            b.moveTo(lobby[0] + 0.5, lobby[1], lobby[2] + 1.5);
            T.check(Arena.join(a) == Arena.Join.QUEUED && Arena.join(a) == Arena.Join.ALREADY && Arena.join(b) == Arena.Join.QUEUED, "並べない");
            long now = 1000;
            Arena.Match m = Arena.start(a, b, now);
            T.check(Arena.match() == m && Arena.inMatch(a) && Arena.inMatch(b) && !Arena.inMatch(c) && !Arena.queued(a), "試合が始まらない");
            T.check(Arena.join(a) == Arena.Join.IN_MATCH, "試合の最中に並べた");
            T.check(CalmArenaLayout.inPit(a.getX(), a.getY(), a.getZ()) && CalmArenaLayout.inPit(b.getX(), b.getY(), b.getZ()) && a.distanceTo(b) > 10, "立つ所へ運ばれない");
            T.check(LevelSync.levelOf(a) == Arena.LEVEL && LevelSync.levelOf(b) == Arena.LEVEL, "レベルが揃わない");
            LevelSync.update(a);
            T.check(LevelSync.levelOf(a) == Arena.LEVEL, "同行補正の見直しでレベルが戻った");
            T.check(m.phase == Arena.Phase.COUNTDOWN && !Arena.allows(a, b), "数えの間に打てる");
            now += Arena.COUNTDOWN_TICKS;
            Arena.step(m, a, b, now);
            T.check(m.phase == Arena.Phase.FIGHT && Arena.allows(a, b) && Arena.allows(b, a) && !Arena.allows(a, c) && !Arena.allows(c, a) && !Arena.allows(a, a), "打ち合いの相手の決まり");
            // 第 1 本: b が倒れる → a の 1 本。体力は戻る
            b.setHealth(1F);
            Arena.endRound(m, a, b, m.a, now);
            T.check(m.winsA == 1 && m.winsB == 0 && m.phase == Arena.Phase.PAUSE && !Arena.allows(a, b), "1 本が入らない");
            T.near(b.getHealth(), b.getMaxHealth(), 1e-3, "1 本の後の体力");
            now += Arena.PAUSE_TICKS;
            Arena.step(m, a, b, now);
            T.check(m.round == 2 && m.phase == Arena.Phase.COUNTDOWN, "第 2 本へ進まない");
            now += Arena.COUNTDOWN_TICKS;
            Arena.step(m, a, b, now);
            // 第 2 本: 時間切れ。残り体力の多い b の 1 本
            a.setHealth(a.getMaxHealth() * 0.3F);
            now += Arena.ROUND_TICKS;
            Arena.step(m, a, b, now);
            T.check(m.winsA == 1 && m.winsB == 1 && m.phase == Arena.Phase.PAUSE, "時間切れの判定: " + m.winsA + "-" + m.winsB);
            now += Arena.PAUSE_TICKS;
            Arena.step(m, a, b, now);
            now += Arena.COUNTDOWN_TICKS;
            Arena.step(m, a, b, now);
            T.check(m.round == 3 && m.phase == Arena.Phase.FIGHT, "第 3 本が始まらない");
            Arena.endRound(m, a, b, m.a, now);
            now += Arena.PAUSE_TICKS;
            Arena.step(m, a, b, now);
            // 終わり: a の勝ち
            T.check(Arena.match() == null && !Arena.inMatch(a), "試合が終わらない");
            T.check(!CalmArenaLayout.inPit(a.getX(), a.getY(), a.getZ()) && Math.abs(a.getX() - (lobby[0] + 0.5)) < 1e-6 && !CalmArenaLayout.inPit(b.getX(), b.getY(), b.getZ()), "受付へ戻らない");
            T.check(LevelSync.levelOf(a) == own && LevelSync.levelOf(b) == own, "レベルが戻らない");
            T.check(a.getInventory().countItem(ModItems.ARENA_MARK.get()) == Arena.MARK_WIN && b.getInventory().countItem(ModItems.ARENA_MARK.get()) == Arena.MARK_LOSE, "印の枚数");
            ArenaLog la = a.getData(ModAttachments.ARENA), lb = b.getData(ModAttachments.ARENA);
            T.check(la.wins() == 1 && la.losses() == 0 && lb.losses() == 1 && lb.wins() == 0, "戦績: " + la + " " + lb);
            boolean ranked = false;
            for (ArenaBoard.Row r : ArenaBoard.get(a.server).top(Arena.today() / 7, 1000)) ranked |= r.name().equals("arena_a") && r.wins() >= 1;
            T.check(ranked, "順位表に勝ちが入らない");
            // 試合場を出ると負け
            m = Arena.start(a, b, now);
            a.moveTo(lobby[0] + 0.5, lobby[1], lobby[2] + 0.5);
            Arena.step(m, a, b, now + 1);
            T.check(Arena.match() == null && b.getData(ModAttachments.ARENA).wins() == 1 && a.getData(ModAttachments.ARENA).losses() == 1, "試合場を出ても負けにならない");
            T.check(LevelSync.levelOf(b) == own, "不戦勝の後にレベルが戻らない");
            // 印: 1 日の上限、日が変わると戻る、カードパックと交換
            c.setData(ModAttachments.ARENA, ArenaLog.NEW);
            int total = 0;
            for (int i = 0; i < 20; i++) total += Arena.reward(c, 1, 500L);
            T.check(total == Arena.MARK_DAILY && Arena.reward(c, 1, 500L) == 0 && Arena.reward(c, 1, 501L) == Arena.MARK_WIN, "印の 1 日の上限: " + total);
            T.check(c.getData(ModAttachments.ARENA).wins() == 22, "上限の後も戦績は数える");
            int marks = c.getInventory().countItem(ModItems.ARENA_MARK.get());
            T.check(Arena.buyPack(c) && c.getInventory().countItem(ModItems.ARENA_MARK.get()) == marks - Arena.PACK_PRICE && c.getInventory().countItem(ModItems.CARD_PACK.get()) == 1, "カードパックと交換できない");
            c.getInventory().clearContent();
            T.check(!Arena.buyPack(c), "印が無いのに交換できた");
            T.check(Arena.crowdControlTicks(60) == Arena.CC_CAP && Arena.crowdControlTicks(10) == 10, "スタンの長さの上限");
        } finally {
            Arena.reset(a, b);
        }
        helper.succeed();
    }

    /**
     * 闘技場の印の交換(村人の取引の画面)(依頼者の指示 2026-11-27):
     * 品はカードパックと見た目の書(印で払う。書の見た目はある)。観客の賭けは無し(依頼者の指示 2026-11-27)。
     */
    @GameTest(template = "empty")
    public static void arenaShop(GameTestHelper helper) {
        com.mmmo.arena.ArenaTrade shop = new com.mmmo.arena.ArenaTrade();
        T.check(shop.offers().size() == com.mmmo.arena.ArenaTrade.WARES.size(), "交換の品の数");
        for (int i = 0; i < shop.offers().size(); i++) {
            var o = shop.offers().get(i);
            var w = com.mmmo.arena.ArenaTrade.WARES.get(i);
            int paid = o.getCostA().getCount() + (o.getCostB().isEmpty() ? 0 : o.getCostB().getCount());
            T.check(o.getCostA().is(ModItems.ARENA_MARK.get()) && (o.getCostB().isEmpty() || o.getCostB().is(ModItems.ARENA_MARK.get())) && paid == w.cost()
                    && o.getCostA().getCount() <= o.getCostA().getMaxStackSize() && o.getCostB().getCount() <= 64, "交換の値段: " + i + " " + paid);
            ItemStack r = o.getResult();
            if (w.look() == null) T.check(r.is(ModItems.CARD_PACK.get()), "カードパックが無い");
            else T.check(r.is(ModItems.LOOK_BOOK.get()) && w.look().equals(r.get(com.mmmo.core.registry.ModDataComponents.SKIN.get())) && com.mmmo.loot.GearLooks.known(w.look()), "見た目の書: " + w.look());
        }
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            ImageIO.write(SilvaraGameTests.iso(CX, CZ, 46, G - 2, G + 26, false, 7), "png", new File(dir, "arena_iso.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ, 46, G - 2, G + 26, true, 7), "png", new File(dir, "arena_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("闘技場の絵を書けない: {}", e.toString());
        }
    }
}
