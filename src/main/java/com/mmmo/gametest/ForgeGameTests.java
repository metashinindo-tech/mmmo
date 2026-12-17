package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.CraftPlan;
import com.mmmo.craft.Crafting;
import com.mmmo.craft.forge.ForgeActionPayload;
import com.mmmo.craft.forge.ForgeGame;
import com.mmmo.craft.forge.Forging;
import com.mmmo.loot.Gear;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 鍛冶のミニゲーム(2026-12-11): 記録のやり直しが同じ点になる、上手く遊べば高い、始めで素材が減る、おまかせは並、やめたら素材を失う、速すぎる記録は並まで、出来の倍率とひび。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ForgeGameTests {

    /** 上手な人の遊び(テスト用): 火を黄まで上げて取り出し、帯の真ん中へ溜めを合わせて打ち、水で窓の真ん中に入れる。木は帯の真ん中まで削る。 */
    static ForgeGame play(ForgeGame.Setup s, List<Integer> log) {
        ForgeGame g = new ForgeGame(s);
        Random rr = new Random(7);
        while (g.stage != ForgeGame.DONE && g.time < 6000) {
            if (g.stage == ForgeGame.BELLOWS) {
                if (g.heat >= 770) in(g, log, ForgeGame.IN_TAKE, 0);
                else if (g.fill() >= 0.95) in(g, log, ForgeGame.IN_PUMP, 0);
                g.tick();
            } else if (g.stage == ForgeGame.HAMMER) {
                if (g.heat < ForgeGame.HEAT_FORGE_LO - 40) {
                    in(g, log, ForgeGame.IN_REHEAT, 0);
                    g.tick();
                    continue;
                }
                int best = best(g);
                double need = best < 0 ? 0 : g.target[best] - g.value[best];
                if (best < 0 || need < 1.5) {
                    in(g, log, ForgeGame.IN_FINISH, 0);
                    g.tick();
                    continue;
                }
                double want = need / ForgeGame.heatFactor(g.heat);
                double ch = Math.max(0, Math.min(0.85, (want - ForgeGame.STRIKE_BASE) / ForgeGame.STRIKE_CHARGE));
                int hold = (int) Math.round(ch * ForgeGame.CHARGE_TICKS + rr.nextGaussian() * 0.5);
                in(g, log, ForgeGame.IN_PRESS, best);
                for (int k = 0; k < Math.max(0, hold); k++) g.tick();
                in(g, log, ForgeGame.IN_RELEASE, 0);
                for (int k = 0; k < 4; k++) g.tick();
            } else if (g.stage == ForgeGame.QUENCH) {
                if (g.quenchMedium == 0) in(g, log, ForgeGame.IN_WATER, 0);
                else if (g.quenchHeat >= ForgeGame.QUENCH_IDEAL) in(g, log, ForgeGame.IN_DIP, 0);
                g.tick();
            } else if (g.stage == ForgeGame.CARVE) {
                int best = -1;
                double need = 0;
                for (int i = 0; i < g.value.length; i++) {
                    double d = g.value[i] - g.target[i];
                    if (!g.cracked[i] && d > need) {
                        need = d;
                        best = i;
                    }
                }
                if (best < 0 || need < 1.5) {
                    in(g, log, ForgeGame.IN_FINISH, 0);
                    g.tick();
                    continue;
                }
                int hold = (int) Math.max(1, Math.min(ForgeGame.SHAVE_MAX_TICKS, Math.floor(need / (ForgeGame.SHAVE * g.hardness[best]))));
                in(g, log, ForgeGame.IN_PRESS, best);
                for (int k = 0; k < hold; k++) g.tick();
                in(g, log, ForgeGame.IN_RELEASE, 0);
                g.tick();
            }
        }
        return g;
    }

    private static int best(ForgeGame g) {
        int best = -1;
        double need = 0;
        for (int i = 0; i < g.value.length; i++) {
            double d = g.target[i] - g.value[i];
            if (!g.cracked[i] && d > need) {
                need = d;
                best = i;
            }
        }
        return best;
    }

    private static void in(ForgeGame g, List<Integer> log, int type, int arg) {
        log.add(ForgeGame.pack(g.time, type, arg));
        g.input(type, arg);
    }

    private static int[] arr(List<Integer> log) {
        return log.stream().mapToInt(Integer::intValue).toArray();
    }

    /** 記録のやり直し(サーバーの判定)が遊んだ時と同じ点・ひびになる。上手く遊べば優以上。何もしないと終わらない。鉄と木。 */
    @GameTest(template = "empty")
    public static void forgeReplayMatches(GameTestHelper helper) {
        for (int kind : new int[] {ForgeGame.METAL, ForgeGame.WOOD}) {
            for (long seed = 1; seed <= 6; seed++) {
                ForgeGame.Setup s = new ForgeGame.Setup(seed * 7919L, kind, kind == ForgeGame.WOOD ? 7 : 5, 1 + (int) (seed % 3), 25);
                List<Integer> log = new ArrayList<>();
                ForgeGame g = play(s, log);
                T.check(g.stage == ForgeGame.DONE, "終わらない: " + kind + " " + seed);
                ForgeGame r = ForgeGame.replay(s, arr(log), g.time);
                T.check(r.stage == ForgeGame.DONE && r.score() == g.score() && r.cracks() == g.cracks(), "やり直しが違う: " + g.score() + " / " + r.score());
                T.check(g.score() >= 70, "上手な遊びで優に届かない: " + kind + " " + seed + " " + g.score());
            }
        }
        ForgeGame idle = ForgeGame.replay(new ForgeGame.Setup(5, ForgeGame.METAL, 5, 1, 0), new int[0], 400);
        T.check(idle.stage != ForgeGame.DONE, "何もしないで終わった");
        T.check(ForgeGame.grade(0) == 0 && ForgeGame.grade(40) == 1 && ForgeGame.grade(70) == 2 && ForgeGame.grade(90) == 3, "出来の段");
        helper.succeed();
    }

    private static Crafting.Board board(int tier) {
        List<ResourceLocation> out = new ArrayList<>();
        out.add(Mmmo.id("sylvan_ore"));
        for (int k = 0; k < CraftPlan.LEGACY_SIZE - 1; k++) out.add(null);
        return new Crafting.Board(out, tier, CraftGameTests.second("sylvan_ore"), 1, 0);
    }

    private static void reset(ServerPlayer p) {
        p.getInventory().clearContent();
        p.setData(com.mmmo.core.registry.ModAttachments.CRAFT, CraftGameTests.skilled());
        com.mmmo.playerclass.Progression.setLevel(p, 25);
        CraftGameTests.giveSeconds(p);
        p.getInventory().add(new ItemStack(ModItems.SYLVAN_ORE.get(), 9));
    }

    /** 始めで素材が減り(できた物はまだ無い)、おまかせは並、やめたら素材を失い何も来ない、速すぎる記録は並まで。剣の鍛冶はミニゲームを通る。 */
    @GameTest(template = "empty")
    public static void forgeSessionFlow(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "forge_flow");
        ResourceLocation sword = Mmmo.id("smith_sword");
        T.check(Forging.uses(Crafting.recipe(sword)) && !Forging.uses(Crafting.recipe(Mmmo.id("jewel_training_bracelet"))), "ミニゲームを通る物");
        T.check(Forging.wood(Mmmo.id("bow")) && !Forging.wood(Mmmo.id("sword")), "木の物");
        // おまかせ
        reset(p);
        T.check(Forging.start(p, sword, board(1), 0, CraftLine.SMITH, p.blockPosition()) == CraftPlan.Problem.OK, "始められない");
        int left = p.getInventory().countItem(ModItems.SYLVAN_ORE.get());
        T.check(Forging.active(p) && left < 9 && p.getInventory().countItem(ModItems.SWORD.get()) == 0, "始めで素材が減らない・物が来た: " + left);
        ItemStack auto = Forging.act(p, new ForgeActionPayload(Forging.sessionOf(p), ForgeActionPayload.AUTO, List.of(), 0));
        T.check(!Forging.active(p) && auto.is(ModItems.SWORD.get()) && auto.get(ModDataComponents.FORGE_GRADE.get()) == 0, "おまかせが並でない");
        T.check(p.getInventory().countItem(ModItems.SWORD.get()) == 1 && p.getInventory().countItem(ModItems.SYLVAN_ORE.get()) == left, "おまかせで物が来ない・素材がまた減った");
        // やめる
        int before = left;
        T.check(Forging.start(p, sword, board(1), 0, CraftLine.SMITH, p.blockPosition()) == CraftPlan.Problem.OK, "2 回目が始められない");
        int after = p.getInventory().countItem(ModItems.SYLVAN_ORE.get());
        ItemStack none = Forging.act(p, new ForgeActionPayload(Forging.sessionOf(p), ForgeActionPayload.QUIT, List.of(), 0));
        T.check(none.isEmpty() && !Forging.active(p) && after < before && p.getInventory().countItem(ModItems.SWORD.get()) == 1
                && p.getInventory().countItem(ModItems.SYLVAN_ORE.get()) == after, "やめて物が来た・素材が戻った");
        // 上手な記録でも、速すぎる(遊んだ時間が足りない)と並まで
        T.check(Forging.start(p, sword, board(1), 0, CraftLine.SMITH, p.blockPosition()) == CraftPlan.Problem.OK, "3 回目が始められない");
        ForgeGame.Setup s = Forging.setupOf(p);
        List<Integer> log = new ArrayList<>();
        ForgeGame g = play(s, log);
        T.check(g.score() >= 70, "上手な記録の点: " + g.score());
        ItemStack fast = Forging.act(p, new ForgeActionPayload(Forging.sessionOf(p), ForgeActionPayload.FINISH, log, g.time));
        T.check(fast.is(ModItems.SWORD.get()) && fast.get(ModDataComponents.FORGE_GRADE.get()) == 0, "速すぎる記録が並でない");
        // 素材が無いと始まらない(減らない)
        p.getInventory().clearContent();
        T.check(Forging.start(p, sword, board(1), 0, CraftLine.SMITH, p.blockPosition()) != CraftPlan.Problem.OK && !Forging.active(p), "素材なしで始まった");
        helper.succeed();
    }

    /** 出来の倍率: 主の数値(攻撃)は並 0.85・良 1.0・優 1.1・極 1.2 倍。良い行は伸び、マイナスの行は縮む。ひびは耐久の減りを 1 つ 8% 速める。 */
    @GameTest(template = "empty")
    public static void forgeGradeApplies(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "forge_grade");
        reset(p);
        Crafting.Outcome o = Crafting.evaluate(p, Mmmo.id("smith_sword"), board(1), 0, null);
        T.check(o.problem() == CraftPlan.Problem.OK, "見込みが出ない: " + o.problem());
        ItemStack plain = o.result().copy();
        double base = Gear.attack(Baseline.data(), plain);
        for (int grade = 0; grade <= 3; grade++) {
            ItemStack made = Forging.applyGrade(plain.copy(), grade, 0, RandomSource.create(1));
            T.check(made.get(ModDataComponents.FORGE_GRADE.get()) == grade, "印");
            T.near(Gear.attack(Baseline.data(), made) / base, Forging.STAT[grade], 1e-4, "攻撃の倍率 " + grade);
        }
        Float rate = plain.get(ModDataComponents.WEAR_RATE.get());
        ItemStack cracked = Forging.applyGrade(plain.copy(), 1, 2, RandomSource.create(1));
        T.near(cracked.get(ModDataComponents.WEAR_RATE.get()), (rate == null ? 1.0 : rate) * (1 + 2 * Forging.WEAR_PER_CRACK), 1e-4, "ひびの耐久の減り");
        T.check(Forging.expMult(3) > Forging.expMult(0), "経験の倍率");
        helper.succeed();
    }

    // ---- 料理(2026-12-12)

    /** 上手な料理人(テスト用): 下の面が焼き色で裏返し、両面焼けたら皿へ。鍋は火を足し引きして帯を保ち、灰汁はすぐ取る。味付けは拍ちょうど。 */
    static com.mmmo.craft.forge.CookGame cook(ForgeGame.Setup s, List<Integer> log) {
        com.mmmo.craft.forge.CookGame g = new com.mmmo.craft.forge.CookGame(s);
        while (g.stage != com.mmmo.craft.forge.CookGame.DONE && g.time < 3000) {
            if (g.stage == com.mmmo.craft.forge.CookGame.COOK) {
                if (g.pan()) {
                    for (int i = 0; i < g.n; i++) {
                        double dn = g.side[i][g.down[i]], up = g.side[i][1 - g.down[i]];
                        if (g.air[i] != 0 || g.lifted[i] || dn < com.mmmo.craft.forge.CookGame.SEAR_IDEAL) continue;
                        cin(g, log, up < com.mmmo.craft.forge.CookGame.SEAR_IDEAL - 20 ? com.mmmo.craft.forge.CookGame.IN_FLIP : com.mmmo.craft.forge.CookGame.IN_LIFT, i);
                    }
                } else {
                    if (g.time % 5 == 0) {
                        if (g.temp > 95 && g.flame > 1) cin(g, log, com.mmmo.craft.forge.CookGame.IN_FLAME_DOWN, 0);
                        else if (g.temp < 88 && g.flame < 3) cin(g, log, com.mmmo.craft.forge.CookGame.IN_FLAME_UP, 0);
                    }
                    for (int k = 0; k < com.mmmo.craft.forge.CookGame.SCUM; k++) if (g.scumUp(k) && g.time - g.scumAt[k] > 8) cin(g, log, com.mmmo.craft.forge.CookGame.IN_SKIM, k);
                }
            } else if (g.stage == com.mmmo.craft.forge.CookGame.SEASON) {
                int t = g.time - g.seasonStart;
                for (int k = 0; k < com.mmmo.craft.forge.CookGame.BEATS; k++) {
                    if (g.beatHit[k] < 0 && t == g.beatAt[k]) {
                        cin(g, log, com.mmmo.craft.forge.CookGame.IN_SEASON, 0);
                        break;
                    }
                }
            }
            g.tick();
        }
        return g;
    }

    private static void cin(com.mmmo.craft.forge.CookGame g, List<Integer> log, int type, int arg) {
        log.add(ForgeGame.pack(g.time, type, arg));
        g.input(type, arg);
    }

    /** 料理: やり直しが同じ点、上手なら優以上(焼く・煮る)。放っておくと焦げる・灰汁が沈む。余計に振ると味が濃くなる。 */
    @GameTest(template = "empty")
    public static void cookReplayMatches(GameTestHelper helper) {
        for (int kind : new int[] {com.mmmo.craft.forge.CookGame.PAN, com.mmmo.craft.forge.CookGame.POT}) {
            for (long seed = 1; seed <= 6; seed++) {
                ForgeGame.Setup s = new ForgeGame.Setup(seed * 104729L, kind, 4 + (int) (seed % 3), 1 + (int) (seed % 3), 10);
                List<Integer> log = new ArrayList<>();
                com.mmmo.craft.forge.CookGame g = cook(s, log);
                T.check(g.stage == com.mmmo.craft.forge.CookGame.DONE, "終わらない: " + kind + " " + seed);
                com.mmmo.craft.forge.CookGame r = com.mmmo.craft.forge.CookGame.replay(s, arr(log), g.time);
                T.check(r.stage == com.mmmo.craft.forge.CookGame.DONE && r.score() == g.score(), "やり直しが違う: " + g.score() + " / " + r.score());
                T.check(g.score() >= 70, "上手な料理で優に届かない: " + kind + " " + seed + " " + g.score());
            }
        }
        ForgeGame.Setup pan = new ForgeGame.Setup(9, com.mmmo.craft.forge.CookGame.PAN, 4, 1, 0);
        com.mmmo.craft.forge.CookGame idle = com.mmmo.craft.forge.CookGame.replay(pan, new int[0], 400);
        T.check(idle.burntCount() == 4 && idle.stage == com.mmmo.craft.forge.CookGame.COOK, "放っておいて焦げない");
        ForgeGame.Setup pot = new ForgeGame.Setup(9, com.mmmo.craft.forge.CookGame.POT, 4, 1, 0);
        com.mmmo.craft.forge.CookGame idlePot = com.mmmo.craft.forge.CookGame.replay(pot, new int[0], 2000);
        T.check(idlePot.stage == com.mmmo.craft.forge.CookGame.DONE && idlePot.skimmed == 0 && idlePot.sunk > 0 && idlePot.score() < 40, "放っておいた鍋: " + idlePot.score());
        // 余計に振る
        com.mmmo.craft.forge.CookGame salty = new com.mmmo.craft.forge.CookGame(pan);
        salty.input(com.mmmo.craft.forge.CookGame.IN_PLATE, 0);
        salty.input(com.mmmo.craft.forge.CookGame.IN_SEASON, 0);
        T.check(salty.stage == com.mmmo.craft.forge.CookGame.SEASON && salty.extra == 1, "余計に振った数");
        helper.succeed();
    }

    /** 料理はミニゲームを通る(焼く・煮るの振り分け)。出来で効き目が変わる(並 ×0.85・極 ×1.2)、印が付く。おまかせは並。 */
    @GameTest(template = "empty")
    public static void cookSessionFlow(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "cook_flow");
        T.check(Forging.uses(Crafting.recipe(Mmmo.id("cooking_meat"))) && Forging.uses(Crafting.recipe(Mmmo.id("cooking_tea"))), "料理がミニゲームを通らない");
        T.check(!Forging.pot(Mmmo.id("grilled_meat")) && Forging.pot(Mmmo.id("herb_tea")) && Forging.pot(Mmmo.id("findel_stew")), "焼く・煮るの振り分け");
        p.getInventory().clearContent();
        p.setData(com.mmmo.core.registry.ModAttachments.CRAFT, CraftGameTests.skilled());
        com.mmmo.playerclass.Progression.setLevel(p, 10);
        CraftGameTests.giveSeconds(p);
        p.getInventory().add(new ItemStack(ModItems.GAME_MEAT.get(), 4));
        List<ResourceLocation> slots = new ArrayList<>();
        slots.add(Mmmo.id("game_meat"));
        for (int k = 0; k < CraftPlan.LEGACY_SIZE - 1; k++) slots.add(null);
        Crafting.Board b = new Crafting.Board(slots, 1, CraftGameTests.second("game_meat"), 1, 0);
        // 出来の倍率
        Crafting.Outcome o = Crafting.evaluate(p, Mmmo.id("cooking_meat"), b, 0, null);
        T.check(o.problem() == CraftPlan.Problem.OK, "見込みが出ない: " + o.problem());
        int base = com.mmmo.craft.BrewItem.data(o.result()).boons().get(0).pct();
        for (int grade : new int[] {0, 3}) {
            ItemStack made = Forging.applyGrade(o.result().copy(), grade, 0, RandomSource.create(1));
            T.check(made.get(ModDataComponents.FORGE_GRADE.get()) == grade, "印");
            T.check(com.mmmo.craft.BrewItem.data(made).boons().get(0).pct() == Math.max(1, Math.min(255, (int) Math.round(base * Forging.STAT[grade]))), "効き目の倍率 " + grade);
        }
        // 始め → おまかせ
        int meat = p.getInventory().countItem(ModItems.GAME_MEAT.get());
        T.check(Forging.start(p, Mmmo.id("cooking_meat"), b, 0, CraftLine.COOKING, p.blockPosition()) == CraftPlan.Problem.OK, "始められない");
        T.check(Forging.setupOf(p).kind() == com.mmmo.craft.forge.CookGame.PAN && p.getInventory().countItem(ModItems.GAME_MEAT.get()) < meat, "焼くで始まらない・素材が減らない");
        ItemStack auto = Forging.act(p, new ForgeActionPayload(Forging.sessionOf(p), ForgeActionPayload.AUTO, List.of(), 0));
        T.check(auto.is(ModItems.GRILLED_MEAT.get()) && auto.get(ModDataComponents.FORGE_GRADE.get()) == 0, "おまかせが並でない");
        helper.succeed();
    }

    // ---- 調合(2026-12-12)

    /** 上手な調合師(テスト用): 見本の注ぐ順の型どおりに、各色を見本の量だけ注ぐ(速さの上がり方を見込んで少し手前で離す)。詰めて、拍ちょうどに火を止める。 */
    static com.mmmo.craft.forge.AlchGame alch(ForgeGame.Setup s, List<Integer> log) {
        com.mmmo.craft.forge.AlchGame g = new com.mmmo.craft.forge.AlchGame(s);
        int step = 0;
        double goal = 0;
        while (g.stage != com.mmmo.craft.forge.AlchGame.DONE && g.time < 4000) {
            if (g.stage == com.mmmo.craft.forge.AlchGame.MIX) {
                if (g.pour < 0) {
                    if (step < g.stepColor.length) {
                        goal += g.stepAmount[step];
                        ain(g, log, com.mmmo.craft.forge.AlchGame.IN_POUR, g.stepColor[step]);
                        step++;
                    } else {
                        ain(g, log, com.mmmo.craft.forge.AlchGame.IN_BOTTLE, 0);
                    }
                } else if (g.total() + g.rate() / 2 >= goal) {
                    ain(g, log, com.mmmo.craft.forge.AlchGame.IN_POUR_STOP, 0);
                }
            } else if (g.stage == com.mmmo.craft.forge.AlchGame.FIRE) {
                int t = g.time - g.fireStart;
                for (int b = 0; b < com.mmmo.craft.forge.AlchGame.BEATS; b++) {
                    if (g.beatHit[b] < 0 && t == g.beatAt[b]) {
                        ain(g, log, com.mmmo.craft.forge.AlchGame.IN_FIRE, 0);
                        break;
                    }
                }
            }
            g.tick();
        }
        return g;
    }

    private static void ain(com.mmmo.craft.forge.AlchGame g, List<Integer> log, int type, int arg) {
        log.add(ForgeGame.pack(g.time, type, arg));
        g.input(type, arg);
    }

    /** 調合「層を積む」: やり直しが同じ点、型どおりなら優以上(4 種の薬)。軽い液は上に乗り、同じか重い液は混ざる。違う順は見本に戻せず低い。捨てると空になる。 */
    @GameTest(template = "empty")
    public static void alchReplayMatches(GameTestHelper helper) {
        for (int potion = 0; potion < 4; potion++) {
            for (long seed = 1; seed <= 4; seed++) {
                ForgeGame.Setup s = new ForgeGame.Setup(seed * 15485863L + potion, com.mmmo.craft.forge.AlchGame.ALCH, potion, 1 + (int) (seed % 3), 10);
                List<Integer> log = new ArrayList<>();
                com.mmmo.craft.forge.AlchGame g = alch(s, log);
                T.check(g.stage == com.mmmo.craft.forge.AlchGame.DONE, "終わらない: " + potion + " " + seed);
                com.mmmo.craft.forge.AlchGame r = com.mmmo.craft.forge.AlchGame.replay(s, arr(log), g.time);
                T.check(r.stage == com.mmmo.craft.forge.AlchGame.DONE && r.score() == g.score(), "やり直しが違う: " + g.score() + " / " + r.score());
                T.check(g.score() >= 70, "型どおりの調合で優に届かない: " + potion + " " + seed + " " + g.score());
            }
        }
        // 決まり: 青の上に赤 = 混ざって 1 層(紫)、赤の上に青 = 2 層
        double[][] st = new double[com.mmmo.craft.forge.AlchGame.MAX_LAYERS][3];
        int[] n = {0};
        com.mmmo.craft.forge.AlchGame.add(st, n, com.mmmo.craft.forge.AlchGame.BLUE, 10);
        com.mmmo.craft.forge.AlchGame.add(st, n, com.mmmo.craft.forge.AlchGame.RED, 10);
        T.check(n[0] == 1 && st[0][0] == 10 && st[0][1] == 10, "重い液が混ざらない");
        com.mmmo.craft.forge.AlchGame.add(st, n, com.mmmo.craft.forge.AlchGame.BLUE, 5);
        T.check(n[0] == 2, "軽い液が上に乗らない");
        ForgeGame.Setup s = new ForgeGame.Setup(3, com.mmmo.craft.forge.AlchGame.ALCH, com.mmmo.craft.forge.AlchGame.HEAL, 1, 0);
        com.mmmo.craft.forge.AlchGame lazy = com.mmmo.craft.forge.AlchGame.replay(s, new int[] {ForgeGame.pack(0, com.mmmo.craft.forge.AlchGame.IN_BOTTLE, 0)}, 2000);
        T.check(lazy.stage == com.mmmo.craft.forge.AlchGame.DONE && lazy.score() < 40, "何もせず詰めて高い: " + lazy.score());
        com.mmmo.craft.forge.AlchGame wrong = new com.mmmo.craft.forge.AlchGame(s);   // 回復(紫 = 青 → 赤)を赤から始めると戻せない
        wrong.input(com.mmmo.craft.forge.AlchGame.IN_POUR, com.mmmo.craft.forge.AlchGame.RED);
        for (int t = 0; t < 12; t++) wrong.tick();
        wrong.input(com.mmmo.craft.forge.AlchGame.IN_POUR_STOP, 0);
        T.check(wrong.stuck(), "違う順で戻せると出る");
        wrong.input(com.mmmo.craft.forge.AlchGame.IN_DUMP, 0);
        T.check(wrong.layers == 0 && wrong.dumps == 1 && !wrong.stuck(), "捨てても空にならない");
        com.mmmo.craft.forge.AlchGame full = new com.mmmo.craft.forge.AlchGame(s);
        full.input(com.mmmo.craft.forge.AlchGame.IN_POUR, com.mmmo.craft.forge.AlchGame.YELLOW);
        for (int t = 0; t < 400; t++) full.tick();
        T.check(Math.abs(full.total() - com.mmmo.craft.forge.AlchGame.CAPACITY) < 1e-6 && full.pour < 0, "フラスコの量");
        // 初めての人: 案内の矢印(suggest)の小瓶だけを押し続けると、見本どおりの層が揃う
        for (int potion = 0; potion < 4; potion++) {
            for (long seed = 1; seed <= 4; seed++) {
                com.mmmo.craft.forge.AlchGame g = new com.mmmo.craft.forge.AlchGame(new ForgeGame.Setup(seed * 7919L + potion, com.mmmo.craft.forge.AlchGame.ALCH, potion, 1 + (int) (seed % 3), 0));
                for (int t = 0; t < 3000; t++) {
                    if (g.openLayer() >= g.targetLayers && g.layers == g.targetLayers) break;
                    int c = g.suggest();
                    T.check(c >= 0, "案内が途中で止まる: " + potion + " " + seed);
                    if (g.pour != c) {
                        if (g.pour >= 0) g.input(com.mmmo.craft.forge.AlchGame.IN_POUR_STOP, 0);
                        g.input(com.mmmo.craft.forge.AlchGame.IN_POUR, c);
                    }
                    g.tick();
                }
                T.check(g.openLayer() >= g.targetLayers && g.layers == g.targetLayers && !g.stuck(), "案内どおりで揃わない: " + potion + " " + seed);
            }
        }
        helper.succeed();
    }

    /** 調合はミニゲームを通る(薬の種類で紋が変わる)。おまかせは並。 */
    @GameTest(template = "empty")
    public static void alchSessionFlow(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "alch_flow");
        T.check(Forging.uses(Crafting.recipe(Mmmo.id("alchemy_heal"))) && Forging.uses(Crafting.recipe(Mmmo.id("riefe_elixir"))), "調合がミニゲームを通らない");
        T.check(Forging.potion(Crafting.recipe(Mmmo.id("alchemy_mana"))) == com.mmmo.craft.forge.AlchGame.MANA
                && Forging.potion(Crafting.recipe(Mmmo.id("riefe_elixir"))) == com.mmmo.craft.forge.AlchGame.ELIXIR, "薬の種類");
        p.getInventory().clearContent();
        p.setData(com.mmmo.core.registry.ModAttachments.CRAFT, CraftGameTests.skilled());
        com.mmmo.playerclass.Progression.setLevel(p, 10);
        CraftGameTests.giveSeconds(p);
        p.getInventory().add(new ItemStack(ModItems.MEADOW_HERB.get(), 8));
        List<ResourceLocation> slots = new ArrayList<>();
        slots.add(Mmmo.id("meadow_herb"));
        for (int k = 0; k < CraftPlan.LEGACY_SIZE - 1; k++) slots.add(null);
        Crafting.Board b = new Crafting.Board(slots, 1, CraftGameTests.second("meadow_herb"), 1, 0);
        CraftPlan.Problem pr = Forging.start(p, Mmmo.id("alchemy_heal"), b, 0, CraftLine.ALCHEMY, p.blockPosition());
        T.check(pr == CraftPlan.Problem.OK, "始められない: " + pr);
        T.check(Forging.setupOf(p).kind() == com.mmmo.craft.forge.AlchGame.ALCH && Forging.setupOf(p).cells() == com.mmmo.craft.forge.AlchGame.HEAL, "調合で始まらない");
        ItemStack auto = Forging.act(p, new ForgeActionPayload(Forging.sessionOf(p), ForgeActionPayload.AUTO, List.of(), 0));
        T.check(auto.is(ModItems.HEAL_TONIC.get()) && auto.get(ModDataComponents.FORGE_GRADE.get()) == 0, "おまかせが並でない");
        helper.succeed();
    }

    // ---- 細工(2026-12-12)

    /** 上手な細工師(テスト用): 面ごとに外向きを研磨盤へ合わせ(長押し → 1° ずつ)、面の線まで削る。熱くなったら冷ます。磨きは帯の真ん中で離す。 */
    static com.mmmo.craft.forge.JewelGame jewel(ForgeGame.Setup s, List<Integer> log) {
        com.mmmo.craft.forge.JewelGame g = new com.mmmo.craft.forge.JewelGame(s);
        double rf = com.mmmo.craft.forge.JewelGame.TARGET_R * Math.cos(Math.PI / g.facets);
        for (int k = 0; k < g.facets && g.time < 8000; k++) {
            double want = com.mmmo.craft.forge.JewelGame.norm(com.mmmo.craft.forge.JewelGame.WHEEL_DEG - g.facetDeg(k));
            while (true) {
                double d = ((want - g.angle) % 360 + 540) % 360 - 180;
                if (Math.abs(d) <= 1.0) break;
                if (Math.abs(d) > 4) {
                    int key = d < 0 ? com.mmmo.craft.forge.JewelGame.IN_LEFT : com.mmmo.craft.forge.JewelGame.IN_RIGHT;
                    jin(g, log, key, 0);
                    while (Math.abs(((want - g.angle) % 360 + 540) % 360 - 180) > 3.5) g.tick();
                    jin(g, log, key + 1, 0);
                } else {
                    jin(g, log, com.mmmo.craft.forge.JewelGame.IN_NUDGE, d < 0 ? 0 : 1);
                    g.tick();
                }
            }
            while (g.extent() - com.mmmo.craft.forge.JewelGame.GRIND > rf) {
                if (g.heat > 48) while (g.heat > 4) g.tick();
                jin(g, log, com.mmmo.craft.forge.JewelGame.IN_GRIND, 0);
                while (g.extent() - com.mmmo.craft.forge.JewelGame.GRIND > rf && g.heat <= 48) g.tick();
                jin(g, log, com.mmmo.craft.forge.JewelGame.IN_GRIND_STOP, 0);
                g.tick();
            }
        }
        jin(g, log, com.mmmo.craft.forge.JewelGame.IN_FINISH, 0);
        g.tick();
        jin(g, log, com.mmmo.craft.forge.JewelGame.IN_POLISH, 0);
        while (g.stage == com.mmmo.craft.forge.JewelGame.POLISH) {
            double next = g.polish + com.mmmo.craft.forge.JewelGame.POLISH_START + com.mmmo.craft.forge.JewelGame.POLISH_ACCEL * g.polishTicks;
            if (next >= com.mmmo.craft.forge.JewelGame.POLISH_IDEAL) {
                jin(g, log, com.mmmo.craft.forge.JewelGame.IN_POLISH_STOP, 0);
                break;
            }
            g.tick();
        }
        return g;
    }

    private static void jin(com.mmmo.craft.forge.JewelGame g, List<Integer> log, int type, int arg) {
        log.add(ForgeGame.pack(g.time, type, arg));
        g.input(type, arg);
    }

    /** 細工: やり直しが同じ点、上手なら優以上(6・8・10 面)。削り続けるとひび、削り過ぎは欠け、何もせず磨くと低い。 */
    @GameTest(template = "empty")
    public static void jewelReplayMatches(GameTestHelper helper) {
        for (int f : new int[] {6, 8, 10}) {
            for (long seed = 1; seed <= 4; seed++) {
                ForgeGame.Setup s = new ForgeGame.Setup(seed * 32452843L + f, com.mmmo.craft.forge.JewelGame.JEWEL, f, 1 + (int) (seed % 3), 10);
                List<Integer> log = new ArrayList<>();
                com.mmmo.craft.forge.JewelGame g = jewel(s, log);
                T.check(g.stage == com.mmmo.craft.forge.JewelGame.DONE, "終わらない: " + f + " " + seed);
                com.mmmo.craft.forge.JewelGame r = com.mmmo.craft.forge.JewelGame.replay(s, arr(log), g.time);
                T.check(r.stage == com.mmmo.craft.forge.JewelGame.DONE && r.score() == g.score() && r.flaws() == g.flaws(), "やり直しが違う: " + g.score() + " / " + r.score());
                T.check(g.score() >= 70 && g.cracks == 0, "上手な細工で優に届かない: " + f + " " + seed + " " + g.score());
            }
        }
        ForgeGame.Setup s = new ForgeGame.Setup(7, com.mmmo.craft.forge.JewelGame.JEWEL, 8, 1, 0);
        com.mmmo.craft.forge.JewelGame hot = new com.mmmo.craft.forge.JewelGame(s);
        hot.input(com.mmmo.craft.forge.JewelGame.IN_GRIND, 0);
        for (int t = 0; t < 80; t++) hot.tick();
        T.check(hot.cracks >= 1 && hot.chips() >= 1, "削り続けてひび・欠けが出ない: " + hot.cracks + " " + hot.chips());
        com.mmmo.craft.forge.JewelGame lazy = com.mmmo.craft.forge.JewelGame.replay(s, new int[] {ForgeGame.pack(0, com.mmmo.craft.forge.JewelGame.IN_FINISH, 0),
                ForgeGame.pack(1, com.mmmo.craft.forge.JewelGame.IN_POLISH, 0)}, 2000);
        T.check(lazy.stage == com.mmmo.craft.forge.JewelGame.DONE && lazy.polishHit == 0 && lazy.score() < 40, "何もせず磨いて高い: " + lazy.score());
        helper.succeed();
    }

    /** 細工の装身具はミニゲームを通る(修練の装身具は除く)。面の数。おまかせは並。 */
    @GameTest(template = "empty")
    public static void jewelSessionFlow(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "jewel_flow");
        T.check(Forging.uses(Crafting.recipe(Mmmo.id("jewel_ring"))) && !Forging.uses(Crafting.recipe(Mmmo.id("jewel_training_ring"))), "細工がミニゲームを通らない・修練が通る");
        T.check(Forging.facets(Mmmo.id("ring")) == 8 && Forging.facets(Mmmo.id("bracelet")) == 6 && Forging.facets(Mmmo.id("necklace")) == 10, "面の数");
        p.getInventory().clearContent();
        p.setData(com.mmmo.core.registry.ModAttachments.CRAFT, CraftGameTests.skilled());
        com.mmmo.playerclass.Progression.setLevel(p, 10);
        CraftGameTests.giveSeconds(p);
        p.getInventory().add(new ItemStack(ModItems.QUARTZ_GEM.get(), 8));
        List<ResourceLocation> slots = new ArrayList<>();
        slots.add(Mmmo.id("quartz_gem"));
        for (int k = 0; k < CraftPlan.LEGACY_SIZE - 1; k++) slots.add(null);
        Crafting.Board b = new Crafting.Board(slots, 1, CraftGameTests.second("quartz_gem"), 1, 0);
        CraftPlan.Problem pr = Forging.start(p, Mmmo.id("jewel_ring"), b, 0, CraftLine.JEWEL, p.blockPosition());
        T.check(pr == CraftPlan.Problem.OK, "始められない: " + pr);
        T.check(Forging.setupOf(p).kind() == com.mmmo.craft.forge.JewelGame.JEWEL && Forging.setupOf(p).cells() == 8, "細工で始まらない");
        ItemStack auto = Forging.act(p, new ForgeActionPayload(Forging.sessionOf(p), ForgeActionPayload.AUTO, List.of(), 0));
        T.check(auto.is(ModItems.RING.get()) && auto.get(ModDataComponents.FORGE_GRADE.get()) == 0, "おまかせが並でない");
        helper.succeed();
    }

    /** 料理の台の 3D の場面(Diegesis。任意): 台に場面が付く。料理の回の間だけ場面へ入れる。やめると閉じる。 */
    @GameTest(template = "empty")
    public static void cookStationScene(GameTestHelper helper) {
        if (!net.neoforged.fml.ModList.get().isLoaded("diegesis")) {
            helper.succeed();
            return;
        }
        T.check(com.mmmo.craft.diegesis.CookStations.bound(), "料理の台に場面が付いていない");
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlockAndUpdate(at, com.mmmo.core.registry.ModBlocks.COOKING_STATION.get().defaultBlockState());
        ServerPlayer p = T.fakePlayer(helper, "cook_scene");
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() - 1.5);
        T.check(!Forging.cooking(p), "回の無い人が場面へ入れる");
        p.getInventory().clearContent();
        p.setData(com.mmmo.core.registry.ModAttachments.CRAFT, CraftGameTests.skilled());
        com.mmmo.playerclass.Progression.setLevel(p, 10);
        CraftGameTests.giveSeconds(p);
        p.getInventory().add(new ItemStack(ModItems.GAME_MEAT.get(), 4));
        List<ResourceLocation> slots = new ArrayList<>();
        slots.add(Mmmo.id("game_meat"));
        for (int k = 0; k < CraftPlan.LEGACY_SIZE - 1; k++) slots.add(null);
        Crafting.Board b = new Crafting.Board(slots, 1, CraftGameTests.second("game_meat"), 1, 0);
        T.check(Forging.start(p, Mmmo.id("cooking_meat"), b, 0, CraftLine.COOKING, at) == CraftPlan.Problem.OK && Forging.cooking(p), "台で始められない・場面へ入れない");
        Forging.act(p, new ForgeActionPayload(Forging.sessionOf(p), ForgeActionPayload.QUIT, List.of(), 0));
        T.check(!Forging.active(p) && !Forging.cooking(p), "やめても回が残る");
        helper.succeed();
    }

    /** 調合の台の 3D の場面(Diegesis。任意): 台に場面が付く。調合の回の間だけ場面へ入れる(料理の回では入れない)。やめると閉じる。 */
    @GameTest(template = "empty")
    public static void alchStationScene(GameTestHelper helper) {
        if (!net.neoforged.fml.ModList.get().isLoaded("diegesis")) {
            helper.succeed();
            return;
        }
        T.check(com.mmmo.craft.diegesis.AlchStations.bound(), "調合の台に場面が付いていない");
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlockAndUpdate(at, com.mmmo.core.registry.ModBlocks.ALCHEMY_STATION.get().defaultBlockState());
        ServerPlayer p = T.fakePlayer(helper, "alch_scene");
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() - 1.5);
        T.check(!Forging.alchemizing(p), "回の無い人が場面へ入れる");
        p.getInventory().clearContent();
        p.setData(com.mmmo.core.registry.ModAttachments.CRAFT, CraftGameTests.skilled());
        com.mmmo.playerclass.Progression.setLevel(p, 10);
        CraftGameTests.giveSeconds(p);
        p.getInventory().add(new ItemStack(ModItems.MEADOW_HERB.get(), 8));
        List<ResourceLocation> slots = new ArrayList<>();
        slots.add(Mmmo.id("meadow_herb"));
        for (int k = 0; k < CraftPlan.LEGACY_SIZE - 1; k++) slots.add(null);
        Crafting.Board b = new Crafting.Board(slots, 1, CraftGameTests.second("meadow_herb"), 1, 0);
        T.check(Forging.start(p, Mmmo.id("alchemy_heal"), b, 0, CraftLine.ALCHEMY, at) == CraftPlan.Problem.OK, "台で始められない");
        T.check(Forging.alchemizing(p) && !Forging.cooking(p), "調合の回で場面へ入れない・料理の場面へ入れる");
        Forging.act(p, new ForgeActionPayload(Forging.sessionOf(p), ForgeActionPayload.QUIT, List.of(), 0));
        T.check(!Forging.active(p) && !Forging.alchemizing(p), "やめても回が残る");
        helper.succeed();
    }

    /** 鍛冶の台の 3D の場面(Diegesis。任意): 台に場面が付く。鍛冶の回の間だけ場面へ入れる(調合・料理の回では入れない)。やめると閉じる。 */
    @GameTest(template = "empty")
    public static void forgeStationScene(GameTestHelper helper) {
        if (!net.neoforged.fml.ModList.get().isLoaded("diegesis")) {
            helper.succeed();
            return;
        }
        T.check(com.mmmo.craft.diegesis.ForgeStations.bound(), "鍛冶の台に場面が付いていない");
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlockAndUpdate(at, com.mmmo.core.registry.ModBlocks.SMITH_STATION.get().defaultBlockState());
        ServerPlayer p = T.fakePlayer(helper, "forge_scene");
        T.check(!Forging.forging(p), "回の無い人が場面へ入れる");
        reset(p);
        ResourceLocation sword = Mmmo.id("smith_sword");
        T.check(Forging.start(p, sword, board(1), 0, CraftLine.SMITH, at) == CraftPlan.Problem.OK, "台で始められない");
        T.check(Forging.forging(p) && !Forging.alchemizing(p) && !Forging.cooking(p), "鍛冶の回で場面へ入れない・他の場面へ入れる");
        Forging.act(p, new ForgeActionPayload(Forging.sessionOf(p), ForgeActionPayload.QUIT, List.of(), 0));
        T.check(!Forging.active(p) && !Forging.forging(p), "やめても回が残る");
        helper.succeed();
    }

    /** 細工の台の 3D の場面(Diegesis。任意): 台に場面が付く。細工の回の間だけ場面へ入れる。やめると閉じる。 */
    @GameTest(template = "empty")
    public static void jewelStationScene(GameTestHelper helper) {
        if (!net.neoforged.fml.ModList.get().isLoaded("diegesis")) {
            helper.succeed();
            return;
        }
        T.check(com.mmmo.craft.diegesis.JewelStations.bound(), "細工の台に場面が付いていない");
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlockAndUpdate(at, com.mmmo.core.registry.ModBlocks.JEWEL_STATION.get().defaultBlockState());
        ServerPlayer p = T.fakePlayer(helper, "jewel_scene");
        T.check(!Forging.jeweling(p), "回の無い人が場面へ入れる");
        p.getInventory().clearContent();
        p.setData(com.mmmo.core.registry.ModAttachments.CRAFT, CraftGameTests.skilled());
        com.mmmo.playerclass.Progression.setLevel(p, 10);
        CraftGameTests.giveSeconds(p);
        p.getInventory().add(new ItemStack(ModItems.QUARTZ_GEM.get(), 8));
        List<ResourceLocation> slots = new ArrayList<>();
        slots.add(Mmmo.id("quartz_gem"));
        for (int k = 0; k < CraftPlan.LEGACY_SIZE - 1; k++) slots.add(null);
        Crafting.Board b = new Crafting.Board(slots, 1, CraftGameTests.second("quartz_gem"), 1, 0);
        T.check(Forging.start(p, Mmmo.id("jewel_ring"), b, 0, CraftLine.JEWEL, at) == CraftPlan.Problem.OK, "台で始められない");
        T.check(Forging.jeweling(p) && !Forging.forging(p), "細工の回で場面へ入れない・鍛冶の場面へ入れる");
        Forging.act(p, new ForgeActionPayload(Forging.sessionOf(p), ForgeActionPayload.QUIT, List.of(), 0));
        T.check(!Forging.active(p) && !Forging.jeweling(p), "やめても回が残る");
        helper.succeed();
    }
}
