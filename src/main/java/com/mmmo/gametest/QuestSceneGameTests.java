package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import com.mmmo.quest.QuestScene;
import com.mmmo.quest.SceneViewPayload;
import com.mmmo.quest.Scenes;
import com.mmmo.world.WorldShape;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 依頼の場面(quest/Scenes。2026-12-24): 点が地形に立てること、6 種類の始まり・進み・失敗・終わり。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class QuestSceneGameTests {

    private static ServerPlayer start(GameTestHelper helper, String quest, QuestScene s) {
        Scenes.anyLevel = true;
        QuestScene.TEST.put(quest, s);
        for (BlockPos at : s.spots()) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) helper.getLevel().getChunk((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz);   // 離れた点も読み込んでおく
        ServerPlayer p = T.fakePlayer(helper, "scene_" + quest);
        com.mmmo.playerclass.Progression.setLevel(p, 50);
        to(p, s.spots().getFirst().offset(0, 0, 30));
        T.check(QuestRunner.accept(p, quest, true), quest + " を受けられない");
        Scenes.step(p);
        return p;
    }

    private static void to(net.minecraft.world.entity.Entity e, BlockPos at) {
        e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
    }

    private static int have(ServerPlayer p, String quest) {
        QuestDef d = QuestDefs.of(quest);
        return QuestRunner.progress(p, d, QuestRunner.log(p).quests().get(quest), 0);
    }

    private static QuestScene scene(GameTestHelper h, List<BlockPos> rel, String mob, String who, int wards, int seconds) {
        List<BlockPos> at = rel.stream().map(h::absolutePos).toList();
        return new QuestScene(at, at, List.of(at.getFirst().offset(6, 0, 0), at.getFirst().offset(-6, 0, 0)), List.of(Mmmo.id(mob)), 2, who, wards, seconds, "boot", List.of());
    }

    private static void slay(List<MmmoMob> mobs) {
        for (MmmoMob m : mobs) m.discard();
    }

    private static void finished(ServerPlayer p, String quest) {
        T.check(QuestRunner.log(p).state(quest) == QuestLog.DONE, quest + " が終わらない");
        T.check(Scenes.wardsOf(p, quest).isEmpty() && Scenes.mobsOf(p, quest).isEmpty(), "終わっても物が残る");
    }

    /** 場面 40 件(6 種類 × 5 と荷運び 10。地域ごとに 8)が読めて、点が全部、地形の立てる所にある。足跡の道はつながっている。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void questScenesStandable(GameTestHelper helper) {
        Map<String, Integer> kinds = new HashMap<>();
        Map<Object, Integer> regions = new HashMap<>();
        for (Map.Entry<ResourceLocation, QuestScene> e : QuestScene.LOADER.all().entrySet()) {
            String id = e.getKey().getPath();
            QuestScene s = e.getValue();
            QuestDef d = QuestDefs.of(id);
            T.check(d != null && QuestScene.objective(d) >= 0, "依頼の無い場面 " + id);
            QuestDef.Objective o = d.objectives().get(QuestScene.objective(d));
            kinds.merge(o.type(), 1, Integer::sum);
            regions.merge(com.mmmo.world.Continent.regionAt(s.spots().getFirst().getX(), s.spots().getFirst().getZ()), 1, Integer::sum);
            for (List<BlockPos> ps : List.of(s.spots(), s.spawns())) for (BlockPos p : ps) T.check(WorldShape.standY(p.getX(), p.getZ()) == p.getY(), id + " の点に立てない " + p.toShortString());
            for (int i = 1; i < s.trail().size(); i++) T.check(s.trail().get(i).distManhattan(s.trail().get(i - 1)) <= 8, id + " の足跡が途切れる");
            int want = switch (o.type()) {
                case QuestScene.TRACK, QuestScene.INSPECT -> s.spots().size();
                case QuestScene.RUSH -> s.spots().size() - 1;
                default -> o.count();
            };
            T.check(o.count() == want, id + " の数 " + o.count() + " / " + want);
            T.check(o.type().equals(QuestScene.TRACK) == !s.trail().isEmpty() && (!o.type().equals(QuestScene.RUSH) || s.seconds() >= 30), id + " の中身");
            for (ResourceLocation m : s.mobs()) T.check(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(m), id + " の敵 " + m);
        }
        T.check(kinds.equals(java.util.Map.of("escort", 8, "guard", 9, "track", 8, "inspect", 10, "lure", 8, "rush", 10, "haul", 10)), "種類の数 " + kinds);   // 荷運び 10 は 2026-12-24
        T.check(regions.size() == 5 && regions.values().stream().allMatch(n -> n >= 10), "地域の数 " + regions);
        helper.succeed();
    }

    /** 荷運び: 受け取る輪で始まり、打たれると荷が減り、全部無くなるとやり直し。着けば終わり、割らなければヴェルが増える。 */
    @GameTest(template = "empty_wide", batch = "scenes")
    public static void sceneHaul(GameTestHelper helper) {
        List<BlockPos> at = List.of(new BlockPos(2, 2, 2), new BlockPos(2, 2, 40), new BlockPos(2, 2, 80), new BlockPos(2, 2, 120));
        String q = "shiosaki_gel";
        ServerPlayer p = start(helper, q, scene(helper, at, "meadow_slime", "hugo", 1, 0));
        T.check(!Scenes.started(p, q), "輪に入る前に始まる");
        to(p, helper.absolutePos(at.get(0)));
        Scenes.step(p);
        T.check(Scenes.started(p, q) && Scenes.viewOf(p, q).ratio() == 1F, "荷を担がない");
        for (int k = 1; k <= 2; k++) {
            to(p, helper.absolutePos(at.get(k)));
            Scenes.step(p);
            T.check(!Scenes.mobsOf(p, q).isEmpty(), k + " 回目の待ち伏せが無い");
            slay(Scenes.mobsOf(p, q));
        }
        long before = com.mmmo.economy.Money.get(p);
        to(p, helper.absolutePos(at.get(3)));
        Scenes.step(p);
        finished(p, q);
        long plain = QuestRunner.rewardVel(QuestDefs.of(q));
        T.check(com.mmmo.economy.Money.get(p) - before == plain + Math.round(plain * Scenes.INTACT), "無傷の礼 " + (com.mmmo.economy.Money.get(p) - before));
        String r = "miel_stingers";
        ServerPlayer s = start(helper, r, scene(helper, at, "flower_bee", "hugo", 1, 0));
        to(s, helper.absolutePos(at.get(0)));
        Scenes.step(s);
        Scenes.chipForTest(s, 2);
        Scenes.step(s);
        T.near(Scenes.viewOf(s, r).ratio(), 3 / 5.0, 1e-4, "割れた後の荷");
        Scenes.chipForTest(s, 3);
        Scenes.step(s);
        T.check(!Scenes.started(s, r) && QuestRunner.log(s).state(r) == QuestLog.ACTIVE, "全部割れても続く");
        Scenes.dropAll(s);
        helper.succeed();
    }

    /** 嘘つき: 3 人から聞くまで答えられない。外すと聞き直し。当てると終わる。会話の入口も合っている(10 件の全部)。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void questLiars(GameTestHelper helper) {
        int n = 0;
        for (Map.Entry<ResourceLocation, QuestDef> e : QuestDefs.LOADER.all().entrySet()) {
            QuestDef d = e.getValue();
            String q = e.getKey().getPath();
            if (d.answer() < 0) continue;
            n++;
            ServerPlayer p = T.fakePlayer(helper, "liar_" + n);
            T.check(QuestRunner.accept(p, q, true), q + " を受けられない");
            T.check(!QuestRunner.answer(p, q, d.answer()), q + ": 聞く前に答えられる");
            for (int round = 0; round < 2; round++) {
                for (int k = 0; k < 3; k++) {
                    String w = d.objectives().get(k).target();
                    com.mmmo.npc.DialogueRunner.start(p, w, null);
                    T.check((q + "_say").equals(com.mmmo.npc.DialogueRunner.currentNode(p)), q + ": " + w + " が話さない " + com.mmmo.npc.DialogueRunner.currentNode(p));
                }
                com.mmmo.npc.DialogueRunner.start(p, d.turnIn(), null);
                T.check((q + "_ask").equals(com.mmmo.npc.DialogueRunner.currentNode(p)), q + ": 頼んだ人が答えを聞かない " + com.mmmo.npc.DialogueRunner.currentNode(p));
                com.mmmo.npc.DialogueRunner.choose(p, round == 0 ? (d.answer() + 1) % 3 : d.answer());
                T.check((q + (round == 0 ? "_wrong" : "_right")).equals(com.mmmo.npc.DialogueRunner.currentNode(p)), q + ": 答えの後の節 " + com.mmmo.npc.DialogueRunner.currentNode(p));
                T.check(QuestRunner.log(p).state(q) == (round == 0 ? QuestLog.ACTIVE : QuestLog.DONE) && !QuestRunner.heard(p, q), q + ": 答えの後の様子");
            }
        }
        T.check(n == 10, "嘘つきの依頼の数 " + n);
        helper.succeed();
    }

    /** 選んで渡す: 持っている方だけ選べ、渡すと無くなり、その品をもらって終わる(10 件の全部、2 通りとも)。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void questPicks(GameTestHelper helper) {
        int n = 0;
        for (Map.Entry<ResourceLocation, QuestDef> e : QuestDefs.LOADER.all().entrySet()) {
            QuestDef d = e.getValue();
            String q = e.getKey().getPath();
            if (d.options().isEmpty()) continue;
            n++;
            for (int k = 0; k < d.options().size(); k++) {
                ServerPlayer p = T.fakePlayer(helper, "pick_" + n + "_" + k);
                T.check(QuestRunner.accept(p, q, true) && !QuestRunner.give(p, q, k), q + ": 持たずに渡せる");
                QuestDef.Option o = d.options().get(k);
                for (var g : o.give().entrySet()) p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse(g.getKey())), g.getValue()));
                T.check(!QuestRunner.canGive(p, q, 1 - k), q + ": 持っていない方を渡せる");
                com.mmmo.npc.DialogueRunner.start(p, d.turnIn(), null);
                T.check((q + "_wait").equals(com.mmmo.npc.DialogueRunner.currentNode(p)), q + ": 頼んだ人の節 " + com.mmmo.npc.DialogueRunner.currentNode(p));
                com.mmmo.npc.DialogueRunner.choose(p, 0);
                T.check(QuestRunner.log(p).state(q) == QuestLog.DONE, q + ": 渡しても終わらない");
                for (var g : o.give().entrySet()) T.check(com.mmmo.pouch.PouchStore.count(p, net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse(g.getKey()))) == 0, q + ": 渡した物が残る");
                net.minecraft.world.item.Item gift = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse(o.gift().getFirst()));
                T.check(gift != net.minecraft.world.item.Items.AIR && com.mmmo.pouch.PouchStore.count(p, gift) == o.gift().size(), q + ": もらう品 " + o.gift());
            }
        }
        T.check(n == 10, "選ぶ依頼の数 " + n);
        helper.succeed();
    }

    @GameTest(template = "empty_wide", batch = "scenes")
    public static void sceneEscort(GameTestHelper helper) {
        String q = "wataribe_wolves";
        List<BlockPos> at = List.of(new BlockPos(2, 2, 2), new BlockPos(2, 2, 40), new BlockPos(2, 2, 80), new BlockPos(2, 2, 120));
        ServerPlayer p = start(helper, q, scene(helper, at, "plains_wolf", "timo", 1, 0));
        T.check(Scenes.wardsOf(p, q).size() == 1 && !Scenes.started(p, q), "待つ人が居ない");
        LivingEntity w = Scenes.wardsOf(p, q).getFirst();
        T.check(!w.hurt(p.damageSources().playerAttack(p), 5F), "プレイヤーの攻撃が当たる");
        to(p, w.blockPosition());
        Scenes.step(p);
        T.check(Scenes.started(p, q) && Scenes.viewOf(p, q).bar() == SceneViewPayload.HEALTH, "ついて来ない");
        for (int k = 1; k <= 2; k++) {
            to(w, helper.absolutePos(at.get(k)));
            to(p, helper.absolutePos(at.get(k)));
            Scenes.step(p);
            T.check(Scenes.mobsOf(p, q).size() == 2, k + " 回目の待ち伏せ " + Scenes.mobsOf(p, q).size());
            if (k == 1) slay(Scenes.mobsOf(p, q));
        }
        to(w, helper.absolutePos(at.get(3)));
        for (MmmoMob m : Scenes.mobsOf(p, q)) to(m, helper.absolutePos(at.get(3)).offset(5, 0, 0));
        to(p, helper.absolutePos(at.get(3)));
        Scenes.step(p);
        T.check(QuestRunner.log(p).state(q) == QuestLog.ACTIVE, "敵が居るのに終わった");
        slay(Scenes.mobsOf(p, q));
        Scenes.step(p);
        finished(p, q);
        // 失敗: 倒れると、受けたまま始めの所へ戻る
        String q2 = "glacion_wolves";
        ServerPlayer p2 = start(helper, q2, scene(helper, at, "frost_wolf", "tobin", 1, 0));
        LivingEntity w2 = Scenes.wardsOf(p2, q2).getFirst();
        to(p2, w2.blockPosition());
        Scenes.step(p2);
        w2.discard();
        Scenes.step(p2);
        T.check(!Scenes.started(p2, q2) && QuestRunner.log(p2).state(q2) == QuestLog.ACTIVE, "倒れても続く");
        QuestRunner.abandon(p2, q2);
        Scenes.step(p2);
        T.check(Scenes.wardsOf(p2, q2).isEmpty(), "やめても残る");
        helper.succeed();
    }

    @GameTest(template = "empty_wide", batch = "scenes")
    public static void sceneGuard(GameTestHelper helper) {
        String q = "halven_wolves";
        ServerPlayer p = start(helper, q, scene(helper, List.of(new BlockPos(8, 2, 8)), "plains_wolf", "sheep", 3, 0));
        T.check(Scenes.wardsOf(p, q).size() == 3, "羊の数");
        BlockPos c = helper.absolutePos(new BlockPos(8, 2, 8));
        for (int k = 0; k < 8; k++) Scenes.step(p);
        T.check(have(p, q) == 0, "輪の外で進む");
        to(p, c);
        for (int k = 0; k < 8; k++) Scenes.step(p);
        T.check(have(p, q) == 2 && Scenes.mobsOf(p, q).size() == 2, "2 秒で 2 と敵 2 体: " + have(p, q) + " " + Scenes.mobsOf(p, q).size());
        T.check(Scenes.mobsOf(p, q).stream().allMatch(m -> Scenes.wardsOf(p, q).contains(m.getTarget())), "敵が羊を狙わない");
        for (LivingEntity w : Scenes.wardsOf(p, q)) w.discard();
        Scenes.step(p);
        T.check(have(p, q) == 0 && !Scenes.started(p, q), "羊が居なくなってもやり直しにならない");
        QuestRunner.abandon(p, q);
        Scenes.step(p);
        String q2 = "calm_nomad_jackals";
        ServerPlayer p2 = start(helper, q2, scene(helper, List.of(new BlockPos(8, 2, 8)), "coin_jackal", "camel", 2, 0));
        to(p2, c);
        QuestRunner.set(p2, q2, 0, 59);
        for (int k = 0; k < 4; k++) Scenes.step(p2);
        finished(p2, q2);
        helper.succeed();
    }

    @GameTest(template = "empty_wide", batch = "scenes")
    public static void sceneTrackAndInspect(GameTestHelper helper) {
        List<BlockPos> at = List.of(new BlockPos(2, 2, 2), new BlockPos(2, 2, 22), new BlockPos(2, 2, 42), new BlockPos(2, 2, 62), new BlockPos(2, 2, 82));
        String q = "grania_goblins";
        ServerPlayer p = start(helper, q, scene(helper, at, "goblin", "hugo", 1, 0));
        T.check(Scenes.viewOf(p, q).trail().isEmpty(), "始めの跡の前に足跡が見える");
        to(p, helper.absolutePos(at.get(1)));
        Scenes.step(p);
        T.check(have(p, q) == 0, "順を飛ばせる");
        for (int k = 0; k < 4; k++) {
            to(p, helper.absolutePos(at.get(k)));
            Scenes.step(p);
            T.check(have(p, q) == k + 1 && !Scenes.viewOf(p, q).trail().isEmpty(), "跡 " + k);
        }
        to(p, helper.absolutePos(at.get(4)));
        Scenes.step(p);
        T.check(Scenes.mobsOf(p, q).size() == 2 && have(p, q) == 4, "隠れ家の敵");
        slay(Scenes.mobsOf(p, q));
        Scenes.step(p);
        finished(p, q);

        String i = "milfen_bees";
        ServerPlayer s = start(helper, i, scene(helper, at.subList(0, 4), "flower_bee", "hugo", 1, 0));
        for (int k = 0; k < 4; k++) {
            to(s, helper.absolutePos(at.get(k)));
            Scenes.step(s);
            if (k == 1 || k == 3) {
                T.check(Scenes.mobsOf(s, i).size() == 2, "調べる所の敵 " + k);
                for (int n = 0; n < 10; n++) Scenes.step(s);
                T.check(have(s, i) == k, "敵が居ても調べられる");
                slay(Scenes.mobsOf(s, i));
            }
            for (int n = 0; n < Scenes.LOOK_TICKS / Scenes.STEP + 1 && have(s, i) == k; n++) Scenes.step(s);
            if (k < 3) T.check(have(s, i) == k + 1, "調べ終わらない " + k);
        }
        finished(s, i);
        helper.succeed();
    }

    @GameTest(template = "empty_wide", batch = "scenes", timeoutTicks = 400)
    public static void sceneLureAndRush(GameTestHelper helper) {
        String q = "miel_bees";
        BlockPos c = helper.absolutePos(new BlockPos(8, 2, 8));
        ServerPlayer p = start(helper, q, scene(helper, List.of(new BlockPos(8, 2, 8)), "flower_bee", "hugo", 1, 0));
        to(p, c.offset(3, 0, 0));
        Scenes.step(p);
        T.check(Scenes.mobsOf(p, q).size() == 1, "寄って来る敵が居ない");
        slay(Scenes.mobsOf(p, q));
        QuestRunner.set(p, q, 0, 3);
        String r = "ruxe_boars";
        List<BlockPos> at = List.of(new BlockPos(2, 2, 2), new BlockPos(2, 2, 22), new BlockPos(2, 2, 42), new BlockPos(2, 2, 62), new BlockPos(2, 2, 82), new BlockPos(2, 2, 102));
        ServerPlayer s = start(helper, r, scene(helper, at, "horned_boar", "hugo", 1, 2));
        to(s, helper.absolutePos(at.get(1)));
        Scenes.step(s);
        T.check(!Scenes.started(s, r) && have(s, r) == 0, "出る所の前に始まる");
        to(s, helper.absolutePos(at.get(0)));
        Scenes.step(s);
        T.check(Scenes.started(s, r) && Scenes.viewOf(s, r).bar() == SceneViewPayload.TIME, "始まらない");
        to(s, helper.absolutePos(at.get(1)));
        Scenes.step(s);
        T.check(have(s, r) == 1, "通る所が数えられない");
        helper.runAfterDelay(70, () -> {
            // 時間切れ → 始めから
            Scenes.step(s);
            T.check(!Scenes.started(s, r) && have(s, r) == 0 && QuestRunner.log(s).state(r) == QuestLog.ACTIVE, "時間切れにならない");
            // 罠: 次の敵が出て、輪に入れると数える
            Scenes.step(p);
            List<MmmoMob> mobs = Scenes.mobsOf(p, q);
            T.check(!mobs.isEmpty(), "次の敵が出ない");
            to(mobs.getFirst(), c);
            Scenes.step(p);
            finished(p, q);
        });
        helper.runAfterDelay(150, () -> {
            for (int k = 0; k <= 5; k++) {
                to(s, helper.absolutePos(at.get(k)));
                Scenes.step(s);
            }
            finished(s, r);
            helper.succeed();
        });
    }

    /** 見せ方の合図の読み戻しと、やめた時の片付け。 */
    @GameTest(template = "empty_wide", batch = "scenes")
    public static void sceneViewRoundTrip(GameTestHelper helper) {
        String q = "moor_leopards";
        List<BlockPos> at = List.of(new BlockPos(2, 2, 2), new BlockPos(2, 2, 22), new BlockPos(2, 2, 42), new BlockPos(2, 2, 62));
        ServerPlayer p = start(helper, q, scene(helper, at, "snow_leopard", "hugo", 1, 0));
        T.check(QuestRunner.log(p).state(q) == QuestLog.ACTIVE && have(p, q) == 0, "始まり");
        // 通信の形: 書いて読み戻すと同じ
        SceneViewPayload v = new SceneViewPayload(q, List.of(new SceneViewPayload.Mark(SceneViewPayload.GATE, helper.absolutePos(at.get(1)), 4.5F)), "paw", at, SceneViewPayload.TIME, 0.5F, 123456789L, 900);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        SceneViewPayload.CODEC.encode(buf, v);
        T.check(SceneViewPayload.CODEC.decode(buf).equals(v) && buf.readableBytes() == 0, "読み戻し");
        QuestRunner.abandon(p, q);
        Scenes.step(p);
        helper.succeed();
    }

    /** 隠者の問答: 相手も居場所も伏せてあり(文にも目標にも名が出ない)、答えの敵だけを数える。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void hermitRiddles(GameTestHelper helper) {
        var lang = T.resourceJson("/assets/mmmo/lang/ja_jp.json").getAsJsonObject();
        for (int i = 1; i <= 8; i++) {
            String q = "hisoka_q" + i;
            QuestDef d = QuestDefs.of(q);
            QuestDef.Objective o = d.objectives().getFirst();
            T.check(QuestRunner.RIDDLE.equals(o.type()) && o.x() == 0 && o.z() == 0, q + " の目標: " + o);
            String name = lang.get("entity.mmmo." + o.target().split(":")[1]).getAsString();
            for (String k : java.util.List.of("quest.mmmo." + q + ".desc", "dialogue.mmmo.gensai." + q + "_brief", "dialogue.mmmo.gensai." + q + "_wait"))
                T.check(!lang.get(k).getAsString().contains(name), k + " に答えの名前がある");
        }
        ServerPlayer p = T.fakePlayer(helper, "riddle");
        QuestLog old = p.getData(com.mmmo.core.registry.ModAttachments.QUESTS);
        p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, old.with("hisoka_q1", new QuestLog.Entry(QuestLog.ACTIVE, java.util.List.of(0))));
        QuestRunner.riddle(p, "mmmo:lantern_heron");
        QuestRunner.count(p, "kill", "mmmo:coffin_turtle", 3);
        T.check(!QuestRunner.ready(p, "hisoka_q1"), "違う相手で進んだ");
        for (int i = 0; i < 3; i++) QuestRunner.riddle(p, "mmmo:coffin_turtle");
        T.check(QuestRunner.log(p).state("hisoka_q1") == QuestLog.DONE, "答えの相手で終わらない");
        p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, old);
        helper.succeed();
    }
}
