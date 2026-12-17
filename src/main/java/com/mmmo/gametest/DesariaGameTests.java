package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.desaria.DesariaData;
import com.mmmo.desaria.DesariaGen;
import com.mmmo.desaria.DesariaStat;
import com.mmmo.desaria.Desarias;
import com.mmmo.desaria.PartDef;
import com.mmmo.desaria.Wish;
import com.mmmo.desaria.WishDef;
import com.mmmo.party.PartyBook.Result;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.playerclass.Stat;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillRunner;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** デザリア(作り直し 2026-11-13): 定義の揃い、種 → 孵化、武器の出し入れと世代、補正、形態の進化と必殺スキル、隠し条件、パッシブのきっかけ、領域、欠点。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DesariaGameTests {

    private static ServerPlayer player(GameTestHelper helper, String name, int level) {
        ServerPlayer p = T.fakePlayer(helper, name);
        Desarias.testOn(p);   // デザリアを止めている間も、ここのテストは動かして見る(2026-12-08)
        p.getInventory().clearContent();
        Progression.set(p, PlayerRpg.NEW);
        p.setData(ModAttachments.DESARIA, DesariaData.NEW);
        Desarias.reset(p);
        com.mmmo.desaria.SimpleBreaks.reset(p);
        com.mmmo.desaria.SimpleBreaks.classic(p, true);   // ここのテストは前の権能の働きを見る(単純な権能は SimpleBreakGameTests。2026-11-23)
        Progression.assignClass(p, ClassDefs.WARRIOR);
        p.getInventory().clearContent();
        Progression.setLevel(p, level);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        return p;
    }

    /** 孵化した形で、指定の部品とランクを持たせ、武器を持たせる。 */
    private static void hatched(ServerPlayer p, String wish, List<String> parts, Map<String, Integer> ranks, int power) {
        DesariaData d = DesariaData.NEW.withWish(wish).hatch(wish + "_0", wish + "_0", "spear", "arms", "kill:10:0", new DesariaData.Pick(1, wish, parts, ranks, power));
        Desarias.set(p, d);
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, weapon(p));
        T.check(Desarias.inhabitNow(p) == Desarias.Result.OK && Desarias.inhabiting(p), "武器に宿れない");
    }

    /** その人のクラスの武器(ノーマル)。 */
    private static ItemStack weapon(ServerPlayer p) {
        return com.mmmo.loot.GearGen.plain(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ClassDefs.of(Progression.get(p).classId()).weapon()), Progression.get(p).level());
    }

    /** その能力値の補正の量(無ければ 0)。 */
    private static double amount(ServerPlayer p, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, ResourceLocation id) {
        var m = p.getAttribute(attribute).getModifier(id);
        return m == null ? 0 : m.amount();
    }

    private static double mod(ServerPlayer p, ResourceLocation id) {
        var m = p.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(id);
        return m == null ? Double.NaN : m.amount();
    }

    /** 願い 8 種に銘・モチーフ名・ステータスの好み・隠し条件。どの願いにも固有スキル(欠点のある形を含む 4 つ)とパッシブ。欠点のある形は安い。保存の往復と版 1 からの読み替え。 */
    /** 頁の能力の分け方: アクティブスキル = スキルを持つ部品、パッシブスキル = それ以外(依頼者の指示 2026-11-14)。 */
    @GameTest(template = "empty")
    public static void partsSplitIntoActiveAndPassive(GameTestHelper helper) {
        java.util.List<String> all = new java.util.ArrayList<>(Desarias.parts().keySet());
        java.util.List<String> act = Desarias.actives(all);
        // アクティブスキルは一旦無し(依頼者の指示 2026-11-14): 頁にも出さない
        if (!Desarias.ACTIVE_SKILLS) {
            T.check(act.isEmpty(), "アクティブスキルが出る: " + act);
            helper.succeed();
            return;
        }
        T.check(!act.isEmpty() && act.size() < all.size(), "分け方: " + act.size() + " / " + all.size());
        for (String id : all) T.check(act.contains(id) == !Desarias.part(id).skill().isEmpty(), id + " の分け方が違う");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void desariaDataIsComplete(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        T.check(d.desaria().maxTier() == 7 && d.desaria().ranks() == 8, "形態 7 と ランク G〜S");
        for (int t = 1; t < 7; t++) T.check(d.desaria().budgetAt(t) < d.desaria().budgetAt(t + 1), "リソースが形態ごとに増えない");
        for (int i = 0; i < 6; i++) T.check(Baseline.desariaThreshold(d, i) > 0, "閾値 " + i + " が無い");
        T.check(Baseline.desariaThreshold(d, 6) == 0, "最後の形態は経験で進まない");
        Map<String, PartDef> parts = Desarias.parts();
        for (Wish w : Wish.values()) {
            WishDef def = Desarias.wish(w.id());
            T.check(def != null && def.titles().size() >= 3 && def.motifs().size() >= 3 && !def.stats().isEmpty() && !def.hidden().isEmpty(), "願い " + w.id() + " の定義");
            for (String s : def.stats().keySet()) T.check(java.util.Arrays.stream(Stat.values()).anyMatch(x -> x.id().equals(s)), w.id() + ": ステータス " + s);
            T.check(SkillDefs.of(DesariaGen.ultimateFor(def, "spear")) != null && SkillDefs.of(DesariaGen.ultimateFor(def, "spear")).ultimate(), w.id() + ": 必殺スキル");
        }
        // デザリアのスキル・型のパッシブ(2026-11-19)・契約(2026-11-20)は消した。部品は職の極め・権能・きっかけ・強める向き・節目の能力値だけ
        for (Map.Entry<String, PartDef> e : parts.entrySet())
            T.check(List.of(PartDef.MASTERY, "break", "trigger", "grow", "boost").contains(e.getValue().slot()), "消したはずの部品: " + e.getKey());
        for (String way : com.mmmo.desaria.Breaks.GROWTHS) T.check(parts.containsKey(com.mmmo.desaria.Breaks.GROW + way), "強める向きの部品が無い: " + way);
        for (Stat st : Stat.values()) for (int pct : DesariaGen.MILESTONES.values()) T.check(parts.containsKey(com.mmmo.desaria.Breaks.BOOST + st.id() + "_" + pct), "能力値の部品が無い: " + st.id() + pct);
        for (com.mmmo.desaria.Breaks.Kind k : com.mmmo.desaria.Breaks.Kind.values()) T.check(parts.containsKey(k.part()), "決まり破りの部品が無い: " + k.id);
        for (String t : com.mmmo.desaria.Breaks.TRIGGERS.keySet()) T.check(parts.containsKey(com.mmmo.desaria.Breaks.TRIGGER + t), "きっかけの部品が無い: " + t);
        // 保存の往復
        DesariaData sample = DesariaData.NEW.withWish("guard").withName("ルクス").hatch("guard_1", "guard_2", "spear", "arms", "parry:200:0",
                new DesariaData.Pick(1, "guard", List.of("guard_cover"), Map.of("def", 3), 2)).withRecords(Map.of("parry", 3L));
        var json = DesariaData.CODEC.encodeStart(JsonOps.INSTANCE, sample).getOrThrow();
        T.check(DesariaData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().equals(sample), "保存の往復で変わった");
        // 版 1(P2c)の記録は、名前・願い・集計だけ残して種へ戻る
        var old = new com.google.gson.JsonObject();
        old.addProperty("version", 1);
        old.addProperty("name", "古い");
        old.addProperty("wish", "strike");
        old.addProperty("form", "arms");
        var picks = new com.google.gson.JsonArray();
        var pick = new com.google.gson.JsonObject();
        pick.addProperty("level", 10);
        pick.addProperty("main", "strike_finisher");
        picks.add(pick);
        old.add("picks", picks);
        DesariaData read = DesariaData.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
        T.check(read.version() == DesariaData.VERSION && read.tier() == 0 && read.wish().equals("strike") && read.name().equals("古い") && read.picks().isEmpty(), "版 1 の読み替え: " + read);
        helper.succeed();
    }

    /** 種は経験値が閾値に届くと孵化できる(個体差あり)。型を選ぶと孵化し、武器の形・銘・モチーフ名・固有スキル・補正が決まり、リソースの中。同じ ID なら同じ中身。 */
    @GameTest(template = "empty")
    public static void seedHatchesByExp(GameTestHelper helper) {
        ServerPlayer p = player(helper, "hatch", 10);
        BaselineData d = Baseline.data();
        T.check(Desarias.chooseWish(p, "inquiry") == Desarias.Result.UNKNOWN, "探究を選べた(権能が無いので選べない)");
        T.check(Desarias.chooseWish(p, "strike") == Desarias.Result.OK && !Desarias.get(p).hatched(), "願いを選べない");
        long need = Desarias.threshold(d, p.getUUID(), 0);
        long base = Baseline.desariaThreshold(d, 0);
        T.check(need >= Math.round(base * (1 - d.desaria().jitter())) - 1 && need <= Math.round(base * (1 + d.desaria().jitter())) + 1, "個体差の幅: " + need + " / " + base);
        Desarias.onExp(p, need - 1);
        T.check(!Desarias.get(p).hatched() && !Desarias.hatchReady(p), "閾値の前に孵化できた");
        T.check(Desarias.chooseForm(p, "arms") == Desarias.Result.NOT_READY, "閾値の前に型を選べた");
        Desarias.onExp(p, 1);
        // 閾値に届くと孵化できる。孵化は本人が型を選んだ時(依頼者の決定 2026-11-13)。まだ作っていない型は選べない
        T.check(Desarias.hatchReady(p) && !Desarias.get(p).hatched(), "閾値で孵化できる状態にならない");
        T.check(Desarias.chooseForm(p, "no_such") == Desarias.Result.UNKNOWN, "無い型を選べた");
        T.check(Desarias.chooseForm(p, "arms") == Desarias.Result.OK && Desarias.chooseForm(p, "armor") == Desarias.Result.HAS_FORM, "型を選んで孵化できない");
        DesariaData data = Desarias.get(p);
        T.check(data.form().equals("arms") && data.formChosen(), "型: " + data.form());
        T.check(data.hatched() && data.tier() == 1 && data.kind().equals("spear") && !data.title().isEmpty() && !data.motif().isEmpty() && !data.hidden().isEmpty(), "孵化: " + data);
        T.check(Desarias.spent(d, data) <= d.desaria().budgetAt(1), "リソースを超えた: " + Desarias.spent(d, data));
        // 孵化で得るのは権能・きっかけだけ(契約は 2026-11-20 に消した)(2026-11-19: デザリアのスキル・補正・性能は消した)
        T.check(data.parts().size() == 2 && com.mmmo.desaria.Breaks.kind(data) != null && !com.mmmo.desaria.Breaks.trigger(data).isEmpty()
                && data.ranks().isEmpty() && data.power() == 0, "孵化で得た物が違う: " + data);
        T.check(!Desarias.isArms(p.getMainHandItem()) && !Desarias.manifested(p), "孵化で勝手に宿った(武器は Q を押した時)");
        // 同じ ID と記録なら同じ中身(純関数)
        DesariaData seed = DesariaData.NEW.withWish("strike");
        T.check(DesariaGen.hatch(seed, p.getUUID(), 10, d.desaria().rankCost(), Desarias.wishes(), Desarias.parts())
                .equals(DesariaGen.hatch(seed, p.getUUID(), 10, d.desaria().rankCost(), Desarias.wishes(), Desarias.parts())), "孵化が毎回違う");
        // 孵化の前は必殺の枠は空
        T.check(SkillRunner.slotSkill(p, Progression.get(p), SkillRunner.ULTIMATE_SLOT).isEmpty(), "上級の前に必殺スキルがある");
        helper.succeed();
    }

    /**
     * 武器のデザリア(依頼者の決定 2026-11-19): 持っている武器に宿る(世代が進む・装備はそのまま)。宿っている間は売れない・取引できない。
     * 抜けると印だけ外れる。他人の手では印だけ外れる。作り直しの前の「デザリアの武器」は消える。壊れている間は宿れない。補正と性能は無い。
     */
    @GameTest(template = "empty")
    public static void weaponInhabit(GameTestHelper helper) {
        ServerPlayer p = player(helper, "arms", 10);
        Progression.allocate(p, Stat.STRENGTH, 10);
        Progression.applyStats(p, false);
        double plain = Progression.statTotal(p, Stat.STRENGTH);
        Desarias.set(p, DesariaData.NEW.withWish("strike").hatch("strike_0", "strike_0", "spear", "arms", "kill:10:0", new DesariaData.Pick(1, "strike", List.of(), Map.of("str", 4), 2)));
        p.getInventory().selected = 0;
        T.check(Desarias.inhabitNow(p) == Desarias.Result.NO_WEAPON && !Desarias.manifested(p), "武器なしで宿れた");
        ItemStack weapon = weapon(p);
        p.getInventory().setItem(0, weapon);
        int gen = Desarias.get(p).arms().gen();
        T.check(Desarias.inhabitNow(p) == Desarias.Result.OK && Desarias.inhabiting(p) && Desarias.manifested(p) && Desarias.get(p).arms().gen() == gen + 1, "宿れない");
        ItemStack held = p.getMainHandItem();
        T.check(held.getItem() == weapon.getItem() && com.mmmo.loot.Gear.isGear(held) && Desarias.isArms(held), "宿った装備が違う");
        Progression.applyStats(p, false);
        T.near(Progression.statTotal(p, Stat.STRENGTH), plain, 1e-6, "補正が効いた");
        T.near(mod(p, Progression.DESARIA_ATTACK_ID), 0, 1e-9, "武器の性能が効いた");
        // 宿っている間は売れない・取引できない。強化はできる
        p.getInventory().setItem(7, held.copy());
        T.check(!com.mmmo.economy.Shops.sellable(p, 7) && !com.mmmo.economy.trade.Trade.tradable(held) && com.mmmo.loot.Enhance.can(held), "宿っている武器が売れるか、強化できない");
        p.getInventory().setItem(7, ItemStack.EMPTY);
        // 持ち替えると顕現でない
        p.getInventory().selected = 1;
        T.check(!Desarias.manifested(p), "宿った武器を持っていないのに顕現");
        p.getInventory().selected = 0;
        // 他人の手では印だけ外れる(装備は残る)
        ServerPlayer q = player(helper, "arms_other", 10);
        q.getInventory().setItem(3, held.copy());
        Desarias.checkInventory(q);
        T.check(!q.getInventory().getItem(3).isEmpty() && !Desarias.isArms(q.getInventory().getItem(3)), "他人の手で印が残ったか、装備が消えた");
        // 作り直しの前の「デザリアの武器」(抜ける時刻の無い印)は消える
        ItemStack legacy = weapon(p);
        legacy.set(com.mmmo.core.registry.ModDataComponents.DESARIA_ARMS.get(), new com.mmmo.desaria.ArmsTag(p.getUUID(), 1, "strike", com.mmmo.desaria.ArmsTag.LEGACY));
        p.getInventory().setItem(5, legacy);
        Desarias.checkInventory(p);
        T.check(p.getInventory().getItem(5).isEmpty() && Desarias.inhabiting(p), "古いデザリアの武器が残ったか、今の印が外れた");
        // 抜ける: 印だけ外れる
        Desarias.leave(p, Desarias.get(p).arms().gen());
        T.check(!p.getMainHandItem().isEmpty() && !Desarias.isArms(p.getMainHandItem()) && !Desarias.manifested(p), "抜けない");
        // 時刻を過ぎた印は外れる
        p.getMainHandItem().set(com.mmmo.core.registry.ModDataComponents.DESARIA_ARMS.get(),
                new com.mmmo.desaria.ArmsTag(p.getUUID(), Desarias.get(p).arms().gen(), "strike", p.serverLevel().getGameTime()));
        Desarias.checkInventory(p);
        T.check(!Desarias.isArms(p.getMainHandItem()), "時刻を過ぎた印が残った");
        // 壊れている間は宿れない
        long now = p.serverLevel().getGameTime();
        Desarias.set(p, Desarias.get(p).withArms(new DesariaData.Arms(Desarias.get(p).arms().gen(), now + 200)));
        T.check(Desarias.inhabitNow(p) == Desarias.Result.BROKEN, "壊れているのに宿れた");
        // 必殺の枠(Q)にスキルは入らない
        T.check(SkillRunner.slotSkill(p, Progression.get(p), SkillRunner.ULTIMATE_SLOT).isEmpty(), "Q にスキルが入っている");
        helper.succeed();
    }

    /** 形態: 個体の閾値で進める。候補は 3 つ(補正・新しい能力・武器の性能)でリソースの中。上級(形態 4)で必殺スキルが決まり、必殺の枠に入る。最後は隠し条件。 */
    @GameTest(template = "empty")
    public static void tiersAndUltimate(GameTestHelper helper) {
        ServerPlayer p = player(helper, "tiers", 30);
        BaselineData d = Baseline.data();
        Desarias.chooseWish(p, "tenacity");
        Desarias.hatch(p);
        T.check(!Desarias.canEvolve(p) && Desarias.candidates(p).isEmpty() && Desarias.evolve(p, 0) == Desarias.Result.NOT_READY, "閾値の前に進めた");
        for (int tier = 1; tier < 6; tier++) {
            DesariaData data = Desarias.get(p);
            long need = Desarias.need(d, p.getUUID(), tier);
            Desarias.set(p, data.withExp(need));
            T.check(Desarias.canEvolve(p), "形態 " + tier + " で進めない");
            List<DesariaGen.Candidate> list = Desarias.candidates(p);
            int budget = d.desaria().budgetAt(tier + 1) - d.desaria().budgetAt(tier);
            // 候補(2026-11-20): 節目(形態 3・5・7)は能力値 3 つ、ほかは強める向き 3 つ
            T.check(list.size() == DesariaGen.CANDIDATES, "候補: " + list);
            boolean milestone = DesariaGen.MILESTONES.containsKey(tier + 1);
            for (DesariaGen.Candidate c : list) {
                T.check(c.focus().equals(milestone ? DesariaGen.BOOST : DesariaGen.GROW) && c.ranks().isEmpty() && c.power() == 0, "形態 " + (tier + 1) + " の候補が違う: " + c);
                for (String id : c.parts()) if (!id.startsWith(com.mmmo.playerclass.Mastery.PART))
                    T.check(id.startsWith(milestone ? com.mmmo.desaria.Breaks.BOOST : com.mmmo.desaria.Breaks.GROW) && Desarias.part(id) != null, "候補の部品が違う: " + c);
            }
            for (DesariaGen.Candidate c : list) T.check(c.cost() <= budget, "候補がリソースを超えた: " + c);
            // 組み替え: 形態 2・4・6 になる時だけ、候補ごとに別の 1 つ(職か芽のある人)
            long rewrites = list.stream().filter(c -> c.parts().stream().anyMatch(id -> id.startsWith(com.mmmo.playerclass.Mastery.PART))).count();
            if (com.mmmo.playerclass.Mastery.base(Progression.get(p).classId(), Progression.get(p).job()) != null)
                T.check(rewrites == (com.mmmo.playerclass.Mastery.DESARIA && com.mmmo.playerclass.Mastery.REWRITE_TIERS.contains(tier + 1) ? list.size() : 0), "組み替えの数: " + rewrites + " 形態 " + (tier + 1));
            T.check(list.equals(Desarias.candidates(p)), "候補が毎回違う");
            T.check(Desarias.evolve(p, tier % 3) == Desarias.Result.OK && Desarias.get(p).tier() == tier + 1, "形態 " + (tier + 1) + " へ進めない");
            T.check(Desarias.spent(d, Desarias.get(p)) <= d.desaria().budgetAt(tier + 1), "使ったリソースが総量を超えた");
            // 必殺の枠(Q)にスキルは入らない(2026-11-19: Q は決まり破り専用)
            T.check(SkillRunner.slotSkill(p, Progression.get(p), SkillRunner.ULTIMATE_SLOT).isEmpty(), "Q にスキルが入っている");
        }
        // 最後の形態: 経験では進まず、隠し条件(形態 6 で数え始める)で進む
        DesariaData six = Desarias.get(p);
        T.check(six.tier() == 6 && !Desarias.canEvolve(p), "形態 6 で隠し条件の前に進めた");
        String[] f = six.hidden().split(":");
        T.check(f.length == 3 && Long.parseLong(f[2]) == six.record(f[0]), "隠し条件を数え始めていない: " + six.hidden());
        Desarias.set(p, six.withRecords(Map.of(f[0], Long.parseLong(f[1]))));
        T.check(Desarias.canEvolve(p) && Desarias.evolve(p, 0) == Desarias.Result.OK && Desarias.get(p).tier() == 7 && !Desarias.canEvolve(p), "最後の形態へ進めない");
        helper.succeed();
    }

    /**
     * 領域型(依頼者の決定 2026-11-14: 陣だけ + 圧縮、願いごとの決まり)。押した長さで広さと強さ、張り直しの待ち、
     * 不屈 = 大きな能力値、絆 = クールタイムが早く戻る、一撃 = 処刑の線と裂け目、探究 = 敵の溜めが伸びる、支配 = 傷を減らす割合。
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void fieldFormDomain(GameTestHelper helper) {
        // 純粋な決まり
        T.check(com.mmmo.desaria.Domain.tier(1) == 0 && com.mmmo.desaria.Domain.tier(12) == 1 && com.mmmo.desaria.Domain.tier(36) == 2, "圧縮の段");
        T.near(com.mmmo.desaria.Domain.strength(4, 0.05, 2), 1.2 * 2.5, 1e-9, "強さ");
        T.near(com.mmmo.desaria.Domain.executeLine(1), 0.15, 1e-9, "処刑の線");
        T.near(com.mmmo.desaria.Domain.executeLine(5), 0.35, 1e-9, "処刑の線の上限");
        T.near(com.mmmo.desaria.Domain.slowFactor(1, false), 1.5, 1e-9, "時の遅滞");
        T.near(com.mmmo.desaria.Domain.slowFactor(1, true), 1.25, 1e-9, "時の遅滞(ボス)");
        T.near(com.mmmo.desaria.Domain.dominionCut(1, false, 0), 0.5, 1e-9, "月蝕(昼)");
        T.near(com.mmmo.desaria.Domain.dominionCut(1, true, 0), 2.0 / 3.0, 1e-9, "月蝕(夜)");
        T.check(com.mmmo.desaria.Domain.dominionCut(1, false, 5) < 0.5, "格上で落ちない");
        // 不屈: 孵化すれば顕現の扱い、B で陣、中で大きな能力値
        ServerPlayer p = player(helper, "field_form", 10);
        com.mmmo.desaria.Domain.reset(p);
        Desarias.chooseWish(p, "guard");
        Desarias.record(p, Desarias.LOW_HP_RECORD, 1);
        T.check(Desarias.chooseForm(p, "field:tenacity") == Desarias.Result.OK, "領域で孵化できない");
        T.check(Desarias.manifested(p) && Desarias.form(p) == com.mmmo.desaria.Form.FIELD && !Desarias.isArms(p.getMainHandItem()), "領域が顕現の扱いにならない");
        T.check(com.mmmo.desaria.Domain.zone(p) == null, "張る前に陣がある");
        T.check(com.mmmo.desaria.Domain.plant(p, 40) == com.mmmo.desaria.Domain.Result.OK, "陣を張れない");
        com.mmmo.desaria.Domain.Zone z = com.mmmo.desaria.Domain.zone(p);
        T.check(z != null && z.radius() == com.mmmo.desaria.Domain.RADIUS[2], "圧縮した陣の広さ");
        Desarias.update(p);
        T.near(Desarias.of(p).stat(com.mmmo.desaria.DesariaStat.ATTACK), 0.40 * z.strength(), 1e-6, "不屈の攻撃力");
        T.check(com.mmmo.desaria.Domain.plant(p, 1) == com.mmmo.desaria.Domain.Result.COOLDOWN, "続けて陣を張れた");
        // 絆: クールタイムが早く戻る
        ServerPlayer b = player(helper, "field_bond", 10);
        com.mmmo.desaria.Domain.reset(b);
        Desarias.chooseWish(b, "bond");
        Desarias.record(b, Desarias.LOW_HP_RECORD, 1);
        Desarias.chooseForm(b, "field:bond");
        b.getInventory().selected = 0;
        b.getInventory().setItem(0, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Mmmo.id("spear"))));
        io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(b).setMana(1000F);
        SkillRunner.Result used = SkillRunner.use(b, 0);
        T.check(used == SkillRunner.Result.OK, "スキルが使えない: " + used);
        int left = SkillRunner.cooldownLeft(b, 0);
        com.mmmo.desaria.Domain.plant(b, 1);
        int after = SkillRunner.cooldownLeft(b, 0);
        T.check(left > 0 && after < left - 5, "絆の陣でクールタイムが早まらない: " + left + " → " + after);
        Desarias.update(b);
        T.check(Desarias.of(b).stat(com.mmmo.desaria.DesariaStat.MANA_REGEN) >= 2.0, "絆のマナの回復");
        // 一撃: 裂け目が 3 つで爆ぜる / 探究: 中の敵の溜めが伸びる
        ServerPlayer q = player(helper, "field_strike", 10);
        com.mmmo.desaria.Domain.reset(q);
        Desarias.chooseWish(q, "strike");
        Desarias.record(q, Desarias.LOW_HP_RECORD, 1);
        Desarias.chooseForm(q, "field:strike");
        net.minecraft.world.entity.monster.Zombie zb = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2, 2, 2);
        q.setPos(zb.getX() + 2, zb.getY(), zb.getZ());
        com.mmmo.desaria.Domain.plant(q, 1);
        T.check(com.mmmo.desaria.Domain.covering(zb, com.mmmo.desaria.Wish.STRIKE, q) != null, "敵が一撃の陣の中に居ない");
        float hp = zb.getHealth();
        com.mmmo.desaria.Domain.addRift(q, zb, 1);
        com.mmmo.desaria.Domain.addRift(q, zb, 1);
        T.check(com.mmmo.desaria.Domain.rifts(zb) == 2 && zb.getHealth() == hp, "裂け目 2 つで爆ぜた");
        com.mmmo.desaria.Domain.addRift(q, zb, 1);
        T.check(com.mmmo.desaria.Domain.rifts(zb) == 0 && (zb.getHealth() < hp || !zb.isAlive()), "裂け目 3 つで爆ぜない");
        T.check(com.mmmo.desaria.Domain.windupScale(zb) == 1.0, "一撃の陣で溜めが伸びた");
        com.mmmo.desaria.Domain.reset(p);
        com.mmmo.desaria.Domain.reset(b);
        com.mmmo.desaria.Domain.reset(q);
        helper.succeed();
    }

    /**
     * 領域の中身を選ぶ(依頼者の指示 2026-11-14): 願いと違う陣の中身を孵化の時に選べる。色は願いの色。騎乗型は廃止(依頼者の決定 2026-11-14)。
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void fieldFormChoice(GameTestHelper helper) {
        ServerPlayer f = player(helper, "field_choice", 10);
        com.mmmo.desaria.Domain.reset(f);
        Desarias.chooseWish(f, "strike");
        Desarias.record(f, Desarias.LOW_HP_RECORD, 1);
        T.check(Desarias.chooseForm(f, "field:dominion") == Desarias.Result.OK && "dominion".equals(Desarias.get(f).arms().variant()), "陣の中身を選べない");
        com.mmmo.desaria.Domain.plant(f, 1);
        com.mmmo.desaria.Domain.Zone z = com.mmmo.desaria.Domain.zone(f);
        T.check(z != null && z.wish() == com.mmmo.desaria.Wish.DOMINION && z.color() == com.mmmo.desaria.Wish.STRIKE.color(), "選んだ陣にならない: " + z);
        T.check(Desarias.chooseForm(f, "field:nothing") != Desarias.Result.OK, "無い中身を選べた");
        com.mmmo.desaria.Domain.reset(f);
        T.check(Desarias.chooseForm(f, "mount") == Desarias.Result.UNKNOWN, "騎乗型が残っている");
        helper.succeed();
    }

    /** 最終スキル(最後の形態で必殺の枠を置き換える): 武具は前の敵へ大きな一撃、待ちはゲーム内 1 日、代償はレベルが 5 下がる。鎧装は倒れない。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void finalSkillReplacesUltimate(GameTestHelper helper) {
        int max = Baseline.data().desaria().maxTier();
        ServerPlayer p = player(helper, "final_arms", 10);
        com.mmmo.desaria.FinalSkill.reset(p);
        hatched(p, "strike", List.of(), Map.of(), 0);
        DesariaData d = Desarias.get(p);
        Desarias.set(p, new DesariaData(DesariaData.VERSION, d.name(), d.wish(), max, d.exp(), d.title(), d.motif(), d.kind(), d.form(),
                d.ranks(), d.power(), d.picks(), "ult_state", d.hidden(), d.arms(), d.records()));
        T.check(com.mmmo.desaria.FinalSkill.has(p), "最後の形態で最終スキルが無い");
        p.setYRot(0);
        net.minecraft.world.entity.monster.Zombie z = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2, 2, 5);
        float hp = z.getHealth();
        SkillRunner.setGauge(p, 0F);
        T.check(SkillRunner.use(p, SkillRunner.ULTIMATE_SLOT) == SkillRunner.Result.NO_GAUGE, "ゲージなしで使えた");
        SkillRunner.setGauge(p, SkillRunner.GAUGE_MAX);
        T.check(SkillRunner.use(p, SkillRunner.ULTIMATE_SLOT) == SkillRunner.Result.OK, "最終スキルが出ない");
        T.check(Progression.get(p).level() == 10 - com.mmmo.desaria.FinalSkill.LEVEL_COST, "レベルが下がらない: " + Progression.get(p).level());
        T.check(z.getHealth() < hp || !z.isAlive(), "一閃が当たらない");
        SkillRunner.setGauge(p, SkillRunner.GAUGE_MAX);
        T.check(SkillRunner.use(p, SkillRunner.ULTIMATE_SLOT) != SkillRunner.Result.OK && com.mmmo.desaria.FinalSkill.cooldownLeft(p) > 20000, "待ちが無い");
        // 鎧装: 倒れない
        ServerPlayer a = player(helper, "final_armor", 10);
        com.mmmo.desaria.FinalSkill.reset(a);
        DesariaData ad = DesariaData.NEW.withWish("guard").hatch("guard_0", "guard_0", "spear", "armor", "", new DesariaData.Pick(1, "guard", List.of(), Map.of(), 0));
        Desarias.set(a, new DesariaData(DesariaData.VERSION, ad.name(), ad.wish(), max, ad.exp(), ad.title(), ad.motif(), ad.kind(), ad.form(),
                ad.ranks(), ad.power(), ad.picks(), "ult_state", ad.hidden(), ad.arms(), ad.records()));
        a.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.ARMOR.get(), 10));
        T.check(Desarias.seat(a, 200) == Desarias.Result.OK && Desarias.manifested(a), "胸に宿れない");
        SkillRunner.setGauge(a, SkillRunner.GAUGE_MAX);
        T.check(SkillRunner.use(a, SkillRunner.ULTIMATE_SLOT) == SkillRunner.Result.OK && com.mmmo.desaria.FinalSkill.active(a, com.mmmo.desaria.Form.ARMOR), "不滅が出ない");
        z.discard();
        helper.runAfterDelay(com.mmmo.desaria.FinalSkill.ARMS_DURATION + 2, () -> {
            T.check(!com.mmmo.desaria.FinalSkill.active(p, com.mmmo.desaria.Form.ARMS), "一閃が終わらない");
            com.mmmo.desaria.FinalSkill.reset(p);
            com.mmmo.desaria.FinalSkill.reset(a);
            helper.succeed();
        });
    }

    /** 変身型: 孵化で獣を選ぶ。B で変身すると速さと体力が上がり、左クリックが獣の攻撃・枠 1〜4 が獣の技になる。マナが尽きると解ける。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void morphFormShifts(GameTestHelper helper) {
        ServerPlayer p = player(helper, "morph_form", 10);
        com.mmmo.desaria.morph.Morphs.clear(p);
        Desarias.chooseWish(p, "strike");
        Desarias.record(p, Desarias.LOW_HP_RECORD, 1);
        T.check(Desarias.chooseForm(p, "morph:nothing") != Desarias.Result.OK, "無い獣を選べた");
        T.check(Desarias.chooseForm(p, "morph:ape") == Desarias.Result.OK && Desarias.form(p) == com.mmmo.desaria.Form.MORPH && "ape".equals(Desarias.get(p).arms().variant()), "変身で孵化できない: " + Desarias.get(p).arms());
        io.redspace.ironsspellbooks.api.magic.MagicData magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        float maxMana = (float) p.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
        // マナが足りないと変身できない
        magic.setMana(0);
        com.mmmo.desaria.morph.Morphs.tick(p);
        T.check(!com.mmmo.desaria.morph.Morphs.active(p) && !Desarias.manifested(p), "マナなしで変身できた");
        magic.setMana(maxMana);
        if (!Desarias.manifested(p)) Desarias.toggleOn(p);
        double hp = p.getMaxHealth();
        com.mmmo.desaria.morph.Morphs.tick(p);
        T.check(com.mmmo.desaria.morph.Morphs.current(p) == com.mmmo.desaria.morph.MorphKind.APE, "変身しない");
        T.check(p.getMaxHealth() > hp * 1.3, "大猿で体力が上がらない: " + hp + " → " + p.getMaxHealth());
        // 獣の攻撃(前の敵)
        p.setYRot(0);
        net.minecraft.world.entity.monster.Zombie z = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2, 2, 4);
        float zhp = z.getHealth();
        T.check(com.mmmo.desaria.morph.Morphs.attack(p) == com.mmmo.desaria.morph.Morphs.Result.OK && z.getHealth() < zhp, "獣の攻撃が入らない: " + zhp + " → " + z.getHealth());
        T.check(com.mmmo.desaria.morph.Morphs.attack(p) == com.mmmo.desaria.morph.Morphs.Result.COOLDOWN, "獣の攻撃に間が無い");
        // 枠 1 = 獣の技(掴み投げ)
        float zhp2 = z.getHealth();
        T.check(SkillRunner.use(p, 0) == SkillRunner.Result.OK && (z.getHealth() < zhp2 || !z.isAlive()), "獣の技が出ない");
        T.check(SkillRunner.use(p, 0) == SkillRunner.Result.BUSY, "獣の技に待ちが無い");
        z.discard();
        // マナが尽きると解ける
        magic.setMana(0);
        helper.runAfterDelay(25, () -> {
            com.mmmo.desaria.morph.Morphs.tick(p);
            T.check(!com.mmmo.desaria.morph.Morphs.active(p) && !Desarias.manifested(p), "マナが尽きても解けない");
            T.check(Math.abs(p.getMaxHealth() - hp) < 1e-3, "解いても体力が戻らない: " + p.getMaxHealth());
            helper.succeed();
        });
    }

    @SuppressWarnings("unused")
    private static Map<String, WishDef> wishes() {
        return new TreeMap<>(Desarias.wishes());
    }
    /**
     * 防具のデザリア(依頼者の決定 2026-11-19): 初めて瀕死になると孵化できる。胸の防具に宿り続け、着ている間が顕現(顕現の印が付く)。
     * 宿っている防具は取引できない。別の胸へは町の中で移せ、前の防具の印は外れる。壊れている間は働かない(宿ったまま)。補正と性能は無い。
     */
    @GameTest(template = "empty")
    public static void armorSeat(GameTestHelper helper) {
        ServerPlayer p = player(helper, "armor_form", 10);
        Desarias.chooseWish(p, "tenacity");
        T.check(!Desarias.hatchReady(p), "何もしていないのに孵化できる");
        Desarias.record(p, Desarias.LOW_HP_RECORD, 1);
        T.check(Desarias.hatchReady(p), "瀕死の後に孵化できない");
        var CHEST = net.minecraft.world.entity.EquipmentSlot.CHEST;
        p.setItemSlot(CHEST, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.ARMOR.get(), 10));
        T.check(Desarias.chooseForm(p, "armor") == Desarias.Result.OK, "防具で孵化できない");
        DesariaData data = Desarias.get(p);
        // 孵化では宿らない。権能を放った時に今の胸へ宿る(2026-11-25)
        T.check(data.hatched() && data.form().equals("armor") && !Desarias.seated(p), "孵化で胸に宿った: " + data);
        T.check(Desarias.seat(p, 200) == Desarias.Result.OK && Desarias.seated(p) && Desarias.manifested(p), "胸に宿れない");
        T.check(Desarias.manifestForm(p) == com.mmmo.desaria.Form.ARMOR && Desarias.manifestWish(p) == com.mmmo.desaria.Wish.TENACITY, "顕現の印: " + Desarias.manifestCode(p));
        T.near(amount(p, Attributes.MAX_HEALTH, Progression.DESARIA_HP_ID), 0, 1e-9, "性能(最大体力)が効いた");
        ItemStack first = p.getItemBySlot(CHEST);
        T.check(!com.mmmo.economy.trade.Trade.tradable(first), "宿っている防具を取引できる");
        // 脱ぐと顕現でない(印は残る)
        p.setItemSlot(CHEST, ItemStack.EMPTY);
        p.getInventory().setItem(8, first);
        Desarias.checkInventory(p);
        Progression.applyStats(p, false);
        T.check(!Desarias.manifested(p) && Desarias.manifestForm(p) == null && Desarias.isArms(p.getInventory().getItem(8)), "脱いだのに顕現か、印が外れた");
        // 別の胸へ: 次に宿る時は今着ている胸(町を問わない)。前の防具の印は外れる
        p.setItemSlot(CHEST, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.ARMOR.get(), 10));
        T.check(Desarias.seat(p, 200) == Desarias.Result.OK && Desarias.seated(p) && Desarias.manifested(p), "別の胸へ移せない");
        T.check(!p.getInventory().getItem(8).isEmpty() && !Desarias.isArms(p.getInventory().getItem(8)), "前の防具に印が残ったか、防具が消えた");
        // 胸が無いと宿れない
        ServerPlayer n = player(helper, "armor_none", 10);
        Desarias.set(n, DesariaData.NEW.withWish("guard").hatch("guard_0", "guard_0", "spear", "armor", "", new DesariaData.Pick(1, "guard", List.of(), Map.of(), 0)));
        T.check(Desarias.seat(n, 200) == Desarias.Result.NO_CHEST && !Desarias.manifested(n), "胸なしで宿れた");
        // 壊れている間は働かない(宿ったまま)
        long now = p.serverLevel().getGameTime();
        Desarias.set(p, Desarias.get(p).withArms(Desarias.get(p).arms().with(Desarias.get(p).arms().gen(), now + 200, false)));
        T.check(!Desarias.manifested(p) && Desarias.seated(p), "壊れているのに顕現か、宿りが外れた");
        // 型が空の人(前の版・消した召喚型)は武器として動き、1回だけ型を選べる
        ServerPlayer q = player(helper, "armor_old", 10);
        hatched(q, "guard", List.of(), Map.of(), 0);
        Desarias.set(q, Desarias.get(q).withForm(""));
        T.check(Desarias.form(q) == com.mmmo.desaria.Form.ARMS && Desarias.manifested(q), "型が空の人が武器として動かない");
        q.setItemSlot(CHEST, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.ARMOR.get(), 10));
        T.check(Desarias.chooseForm(q, "armor") == Desarias.Result.OK && Desarias.seat(q, 200) == Desarias.Result.OK && Desarias.seated(q) && Desarias.manifested(q), "後から防具を選べない");
        Desarias.checkInventory(q);
        T.check(!Desarias.isArms(q.getMainHandItem()) && !q.getMainHandItem().isEmpty(), "武器の印が残ったか、武器が消えた");
        T.check(Desarias.chooseForm(q, "arms") == Desarias.Result.HAS_FORM, "型を 2 回選べた");
        helper.succeed();
    }

    /** 武器のデザリアの Q: 裂け目が開き、SUMMON_TICKS 後に持っている武器へ宿る。その間にもう一度押しても世代は進まない。決めた長さ(本番は INHABIT_TICKS = 1 分)の後に抜ける。 */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void weaponInhabitFromRift(GameTestHelper helper) {
        ServerPlayer p = player(helper, "arms_rift", 10);
        Desarias.set(p, DesariaData.NEW.withWish("strike").hatch("strike_0", "strike_0", "spear", "arms", "kill:10:0", new DesariaData.Pick(1, "strike", List.of(), Map.of(), 0)));
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, weapon(p));
        int gen = Desarias.get(p).arms().gen();
        T.check(Desarias.inhabit(p, 40, null) == Desarias.Result.OK && !Desarias.inhabiting(p) && Desarias.summoning(p), "裂け目が開かないか、すぐ宿った");
        T.check(Desarias.inhabit(p, 40, null) == Desarias.Result.OK && Desarias.get(p).arms().gen() == gen, "演出の間に押して世代が進んだ");
        helper.runAfterDelay(Desarias.SUMMON_TICKS + 2, () -> {
            T.check(Desarias.inhabiting(p) && !Desarias.summoning(p) && Desarias.get(p).arms().gen() == gen + 1, "裂け目の後に宿らない");
            T.check(Desarias.inhabit(p, 40, null) == Desarias.Result.OK && Desarias.get(p).arms().gen() == gen + 1, "宿っている間に押して世代が進んだ");
        });
        helper.runAfterDelay(Desarias.SUMMON_TICKS + 40 + 4, () -> {
            T.check(!Desarias.inhabiting(p) && !Desarias.isArms(p.getMainHandItem()) && !p.getMainHandItem().isEmpty(), "時間が過ぎても抜けない");
            helper.succeed();
        });
    }

    /** 決まり破りを持たせた、宿っている状態のデザリア(武器か防具)。 */
    private static ServerPlayer breaker(GameTestHelper helper, String name, String wish, String form, com.mmmo.desaria.Breaks.Kind kind, String trigger) {
        ServerPlayer p = player(helper, name, 10);
        Desarias.set(p, DesariaData.NEW.withWish(wish).hatch(wish + "_0", wish + "_0", "spear", form, "kill:10:0", new DesariaData.Pick(1, wish, List.of(), Map.of(), 0)));
        com.mmmo.desaria.Breaks.give(p, kind, trigger);
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, weapon(p));
        if (form.equals("armor")) {
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.ARMOR.get(), 10));
            T.check(Desarias.seat(p, 200) == Desarias.Result.OK, "胸に宿れない");
        }
        return p;
    }

    /**
     * 決まり破りの土台(依頼者の決定 2026-11-18・19): 孵化で決まり破り・きっかけ・契約が生まれる。同じ組み合わせは 2 人目に出ない。
     * Q のゲージは本人のきっかけでだけ溜まり、満ちるまで放てない。放つとゲージは 0。契約(血・回数)。
     */
    @GameTest(template = "empty")
    public static void breakIsBornUniqueAndCharged(GameTestHelper helper) {
        ServerPlayer a = player(helper, "break_a", 10), b = player(helper, "break_b", 10);
        for (ServerPlayer p : List.of(a, b)) {
            Desarias.chooseWish(p, "tenacity");
            Desarias.onExp(p, Desarias.threshold(Baseline.data(), p.getUUID(), 0));
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.ARMOR.get(), 10));
            T.check(Desarias.chooseForm(p, "armor") == Desarias.Result.OK, "孵化できない");
            DesariaData d = Desarias.get(p);
            com.mmmo.desaria.Breaks.Kind k = com.mmmo.desaria.Breaks.kind(d);
            T.check(k != null && k.wish == com.mmmo.desaria.Wish.TENACITY && com.mmmo.desaria.Breaks.TRIGGERS.containsKey(com.mmmo.desaria.Breaks.trigger(d)),
                    "孵化で決まり破りが生まれない: " + d.parts());
        }
        T.check(!com.mmmo.desaria.Breaks.key(Desarias.get(a)).equals(com.mmmo.desaria.Breaks.key(Desarias.get(b))), "2 人が同じ組み合わせ: " + com.mmmo.desaria.Breaks.key(Desarias.get(a)));
        // 同じ物を無理に付けても、台帳は先の人の物(空いていない)
        com.mmmo.desaria.BreakBook book = com.mmmo.desaria.BreakBook.get(helper.getLevel().getServer());
        T.check(!book.free(com.mmmo.desaria.Breaks.key(Desarias.get(a)), b.getUUID()) && book.free(com.mmmo.desaria.Breaks.key(Desarias.get(a)), a.getUUID()), "台帳に載っていない");
        // ゲージ: 本人のきっかけでだけ溜まる
        ServerPlayer p = breaker(helper, "break_gauge", "tenacity", "armor", com.mmmo.desaria.Breaks.Kind.STOP, "dodge");
        Desarias.set(p, Desarias.get(p).withPick(new DesariaData.Pick(1, "tenacity", List.of("rule_blood"), Map.of(), 0)));
        com.mmmo.desaria.Breaks.charge(p, "kill");
        T.near(com.mmmo.desaria.Breaks.gauge(p), 0, 1e-6, "別のきっかけで溜まった");
        Desarias.onDodge(p);
        T.near(com.mmmo.desaria.Breaks.gauge(p), com.mmmo.desaria.Breaks.TRIGGERS.get("dodge"), 1e-6, "回避で溜まらない");
        Desarias.onKey(p, 1);
        T.check(!com.mmmo.desaria.Breaks.on(p, com.mmmo.desaria.Breaks.Kind.STOP, com.mmmo.desaria.Form.ARMOR), "ゲージが満ちる前に放てた");
        // ヴェルと魔力のきっかけ(2026-11-20): 得た量・使った量で溜まる
        ServerPlayer v = breaker(helper, "break_vel", "tenacity", "armor", com.mmmo.desaria.Breaks.Kind.DELAY, "vel");
        double unit = Baseline.mobVel(Baseline.data(), com.mmmo.core.balance.MobRole.MINION, Progression.get(v).level());
        com.mmmo.economy.Money.add(v, Math.round(unit * 2));
        T.near(com.mmmo.desaria.Breaks.gauge(v), com.mmmo.desaria.Breaks.TRIGGERS.get("vel") * 2, 0.5, "ヴェルで溜まらない");
        com.mmmo.economy.Money.add(v, Math.round(unit * 1000));
        T.near(com.mmmo.desaria.Breaks.gauge(v), com.mmmo.desaria.Breaks.TRIGGERS.get("vel") * 2 + com.mmmo.desaria.Breaks.VEL_CAP, 0.5, "ヴェルの 1 回の上限");
        ServerPlayer m = breaker(helper, "break_mana", "tenacity", "armor", com.mmmo.desaria.Breaks.Kind.DELAY, "mana");
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(m);
        float max = (float) m.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
        magic.setMana(max);
        magic.setMana(max * 0.5F);
        T.near(com.mmmo.desaria.Breaks.gauge(m), com.mmmo.desaria.Breaks.TRIGGERS.get("mana") * 0.5, 0.5, "マナを使って溜まらない");
        Desarias.reset(v);
        Desarias.reset(m);
        com.mmmo.desaria.Breaks.setGauge(p, com.mmmo.desaria.Breaks.GAUGE_MAX);
        Desarias.onKey(p, 1);
        T.check(com.mmmo.desaria.Breaks.on(p, com.mmmo.desaria.Breaks.Kind.STOP, com.mmmo.desaria.Form.ARMOR), "満ちたのに放てない");
        T.near(com.mmmo.desaria.Breaks.gauge(p), 0, 1e-6, "放った後のゲージ");
        // 強める向き(2026-11-20): 長く = 長さ +20%、強く = 強さ +20%、溜まりやすく = ゲージ +20%。時止め(武器)の長くは数 +1
        T.check(com.mmmo.desaria.Breaks.ticks(com.mmmo.desaria.Breaks.Kind.STOP, com.mmmo.desaria.Form.ARMOR, 1) == 72, "長くの長さ(3 秒 × 1.2)");
        ServerPlayer c = breaker(helper, "break_grow", "tenacity", "arms", com.mmmo.desaria.Breaks.Kind.STOP, "kill");
        Desarias.set(c, Desarias.get(c).withPick(new DesariaData.Pick(2, "tenacity", List.of("grow_long", "grow_strong", "grow_gauge"), Map.of(), 0)));
        T.check(com.mmmo.desaria.Breaks.stopCount(Desarias.get(c)) == com.mmmo.desaria.Breaks.STOP_COUNT + 1, "時止めの長くで数が増えない");
        T.near(com.mmmo.desaria.Breaks.power(Desarias.get(c)), 1.2, 1e-6, "強くの倍率");
        com.mmmo.desaria.Breaks.charge(c, "kill");
        T.near(com.mmmo.desaria.Breaks.gauge(c), com.mmmo.desaria.Breaks.TRIGGERS.get("kill") * 1.2, 1e-3, "溜まりやすくの量");
        // 節目の能力値: 顕現している間だけ、振った点に掛かる
        Progression.allocate(c, Stat.STRENGTH, 10);
        Progression.applyStats(c, false);
        double plain = Progression.statTotal(c, Stat.STRENGTH);
        Desarias.set(c, Desarias.get(c).withPick(new DesariaData.Pick(3, "tenacity", List.of("boost_str_10"), Map.of(), 0)));
        T.near(Progression.statTotal(c, Stat.STRENGTH), plain, 1e-6, "顕現していないのに能力値が上がった");
        T.check(Desarias.inhabitNow(c) == Desarias.Result.OK, "宿れない");
        T.near(Progression.statTotal(c, Stat.STRENGTH), plain + Progression.get(c).stat(Stat.STRENGTH) * Progression.allocScale(c) * 0.1, 1e-6, "節目の能力値が効かない");
        // 古い記録の契約は読み込みで外れる(版 5)
        DesariaData old = DesariaData.NEW.withWish("strike").hatch("strike_0", "strike_0", "spear", "arms", "", new DesariaData.Pick(1, "strike", List.of("rule_blood", "break_certain"), Map.of(), 0));
        DesariaData back = DesariaData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, DesariaData.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, old).getOrThrow()).getOrThrow();
        T.check(back.parts().contains("break_certain"), "読み込みで権能が消えた: " + back.parts());
        for (ServerPlayer x : List.of(a, b, p, c)) Desarias.reset(x);
        helper.succeed();
    }

    /** 決まり破りの働き(一撃と不屈、武器と防具): 傷の出入りを直接確かめられる物。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void breakEffects(GameTestHelper helper) {
        var ARMS = com.mmmo.desaria.Form.ARMS;
        // 確定(武器): 会心が確定
        ServerPlayer cw = breaker(helper, "bk_certain_w", "strike", "arms", com.mmmo.desaria.Breaks.Kind.CERTAIN, "kill");
        T.near(com.mmmo.desaria.Breaks.critBonus(cw), 0, 1e-9, "放つ前から会心");
        com.mmmo.desaria.Breaks.start(cw, com.mmmo.desaria.Breaks.Kind.CERTAIN, ARMS, 1F, 60);
        T.near(com.mmmo.desaria.Breaks.critBonus(cw), 1, 1e-9, "確定で会心にならない");
        // 権能の間だけ、宿った武器がきらめく。効き目が切れても武器は宿ったまま(依頼者の指示 2026-11-20)
        T.check(Desarias.inhabitNow(cw) == Desarias.Result.OK, "宿れない");
        com.mmmo.desaria.Breaks.start(cw, com.mmmo.desaria.Breaks.Kind.CERTAIN, ARMS, 1F, 3);
        T.check(Boolean.TRUE.equals(cw.getMainHandItem().get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE)), "権能の間にきらめかない");
        // 死の継承(武器 = 二度死ぬ): 効いている間に倒した敵は 2 回分
        ServerPlayer iw = breaker(helper, "bk_inherit_w", "strike", "arms", com.mmmo.desaria.Breaks.Kind.INHERIT, "kill");
        net.minecraft.world.entity.monster.Zombie z1 = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2.5F, 2F, 4.5F);
        T.check(com.mmmo.desaria.Breaks.kills(iw, z1) == 1, "放つ前から 2 回分");
        com.mmmo.desaria.Breaks.start(iw, com.mmmo.desaria.Breaks.Kind.INHERIT, ARMS, 1F, 300);
        T.check(com.mmmo.desaria.Breaks.kills(iw, z1) == 2 && com.mmmo.desaria.Breaks.kills(cw, z1) == 1, "二度死ぬにならないか、他の人まで 2 回分");
        z1.discard();
        // 時止め(武器): 当てた敵が止まる
        ServerPlayer sw = breaker(helper, "bk_stop_w", "tenacity", "arms", com.mmmo.desaria.Breaks.Kind.STOP, "kill");
        com.mmmo.desaria.Breaks.start(sw, com.mmmo.desaria.Breaks.Kind.STOP, ARMS, 1F, 200);
        net.minecraft.world.entity.animal.IronGolem g = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 2.5F, 2F, 6.5F);
        g.hurt(sw.damageSources().playerAttack(sw), 1F);
        var stun = g.getEffect(com.mmmo.core.registry.ModEffects.STUN);
        T.check(stun != null && stun.getDuration() >= com.mmmo.desaria.Breaks.STOP_TICKS - 2, "時止めで止まらない");
        // 時止め(武器)は回数で区切る: STOP_COUNT 体止めると終わる
        for (int i = 1; i < com.mmmo.desaria.Breaks.STOP_COUNT; i++) {
            T.check(com.mmmo.desaria.Breaks.on(sw, com.mmmo.desaria.Breaks.Kind.STOP, ARMS), "回数を使い切る前に終わった");
            net.minecraft.world.entity.animal.Pig pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, 2.5F + i, 2F, 8.5F);
            pig.hurt(sw.damageSources().playerAttack(sw), 1F);
            pig.discard();
        }
        T.check(!com.mmmo.desaria.Breaks.on(sw, com.mmmo.desaria.Breaks.Kind.STOP, ARMS), "回数を使い切っても終わらない");
        // 巻き戻し(武器): 直前の与えた傷がもう一度入る
        ServerPlayer rw = breaker(helper, "bk_rewind_w", "tenacity", "arms", com.mmmo.desaria.Breaks.Kind.REWIND, "kill");
        g.invulnerableTime = 0;
        g.hurt(rw.damageSources().playerAttack(rw), 5F);
        T.check(com.mmmo.desaria.Breaks.remembered(rw) == 1, "与えた傷を覚えていない");
        float before = g.getHealth();
        com.mmmo.desaria.Breaks.start(rw, com.mmmo.desaria.Breaks.Kind.REWIND, ARMS, 1F, 60);
        // 遅延(武器): 攻撃の速さが上がり、終わると戻る
        ServerPlayer dw = breaker(helper, "bk_delay_w", "tenacity", "arms", com.mmmo.desaria.Breaks.Kind.DELAY, "kill");
        com.mmmo.desaria.Breaks.start(dw, com.mmmo.desaria.Breaks.Kind.DELAY, ARMS, 1F, 5);
        T.check(dw.getAttribute(Attributes.ATTACK_SPEED).getModifier(com.mmmo.desaria.Breaks.DELAY_ID) != null, "遅延で速くならない");
        // 逆因果(武器): 効いている間
        ServerPlayer vw = breaker(helper, "bk_reverse_w", "strike", "arms", com.mmmo.desaria.Breaks.Kind.REVERSE, "kill");
        com.mmmo.desaria.Breaks.start(vw, com.mmmo.desaria.Breaks.Kind.REVERSE, ARMS, 1F, 200);
        vw.moveTo(helper.absoluteVec(new Vec3(6.5, 2, 2.5)));
        net.minecraft.world.entity.animal.IronGolem far = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 6.5F, 2F, 9.5F);
        vw.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, far.position().add(0, far.getBbHeight() / 2, 0));
        float farHp = far.getHealth();
        com.mmmo.desaria.Breaks.onSwing(vw, com.mmmo.combat.hit.HitGrade.LIGHT);
        T.check(far.getHealth() < farHp, "逆因果で届かない距離の敵に入らない");
        helper.runAfterDelay(12, () -> {
            T.check(g.getHealth() < before - 4F, "巻き戻しで傷がもう一度入らない: " + (before - g.getHealth()));
            T.check(!cw.getMainHandItem().has(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE) && Desarias.inhabiting(cw), "効き目が切れてもきらめくか、武器が消えた");
            T.check(!com.mmmo.desaria.Breaks.on(dw, com.mmmo.desaria.Breaks.Kind.DELAY, ARMS), "遅延が終わらない");
            Desarias.reset(dw);
            T.check(dw.getAttribute(Attributes.ATTACK_SPEED).getModifier(com.mmmo.desaria.Breaks.DELAY_ID) == null, "遅延の速さが残った");
            for (ServerPlayer x : List.of(cw, iw, sw, rw, dw, vw)) Desarias.reset(x);
            g.discard();
            far.discard();
            helper.succeed();
        });
    }

    /** 権能の領域と変身(依頼者の決定 2026-11-18・20): 陣の中の味方に効く(確定 = 会心率、節目の能力値)。変身は Q で変わり、時止めは周りを止め、もう一度 Q で解ける。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void breakFieldAndMorph(GameTestHelper helper) {
        ServerPlayer f = breaker(helper, "bk_field", "strike", "field", com.mmmo.desaria.Breaks.Kind.CERTAIN, "kill");
        Desarias.set(f, Desarias.get(f).withPick(new DesariaData.Pick(3, "strike", List.of("boost_str_10"), Map.of(), 0)));
        Progression.allocate(f, Stat.STRENGTH, 10);
        Progression.applyStats(f, false);
        double plain = Progression.statTotal(f, Stat.STRENGTH);
        com.mmmo.desaria.Breaks.fire(f, 0);
        T.check(com.mmmo.desaria.Breaks.field(f) == null, "ゲージが満ちる前に陣を張れた");
        com.mmmo.desaria.Breaks.setGauge(f, com.mmmo.desaria.Breaks.GAUGE_MAX);
        com.mmmo.desaria.Breaks.fire(f, 0);
        T.check(com.mmmo.desaria.Breaks.field(f) != null, "陣を張れない");
        T.near(com.mmmo.desaria.Breaks.critBonus(f), com.mmmo.desaria.Breaks.FIELD_CRIT, 1e-6, "陣の中の会心率");
        T.check(Progression.statTotal(f, Stat.STRENGTH) > plain + 1e-6, "陣の中で節目の能力値が効かない");
        f.moveTo(f.getX() + 40, f.getY(), f.getZ());
        com.mmmo.desaria.Breaks.reset(f);
        T.near(com.mmmo.desaria.Breaks.critBonus(f), 0, 1e-6, "陣が消えても会心率が残る");
        // 変身の時止め
        ServerPlayer m = breaker(helper, "bk_morph", "tenacity", "morph", com.mmmo.desaria.Breaks.Kind.STOP, "kill");
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(m);
        magic.setMana((float) m.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA));
        if (Desarias.get(m).arms().on()) Desarias.toggleOn(m);
        m.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        net.minecraft.world.entity.animal.IronGolem g = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 2.5F, 2F, 8.5F);
        com.mmmo.desaria.Breaks.setGauge(m, com.mmmo.desaria.Breaks.GAUGE_MAX);
        com.mmmo.desaria.Breaks.fire(m, 0);
        T.check(Desarias.get(m).arms().on() && com.mmmo.desaria.Breaks.on(m, com.mmmo.desaria.Breaks.Kind.STOP, com.mmmo.desaria.Form.MORPH), "変身で権能が始まらない");
        T.check(g.getEffect(com.mmmo.core.registry.ModEffects.STUN) != null, "変身の時止めで止まらない");
        com.mmmo.desaria.Breaks.fire(m, 0);
        T.check(!Desarias.get(m).arms().on(), "もう一度 Q で解けない");
        helper.runAfterDelay(2, () -> {
            g.discard();
            Desarias.reset(f);
            Desarias.reset(m);
            helper.succeed();
        });
    }

    /** 残りの願い 6 つの権能(2026-11-20): 生まれ方(反転・等価は武器に生まれない)と、模擬のプレイヤーで確かめられる働き。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void breakWishes(GameTestHelper helper) {
        var ARMS = com.mmmo.desaria.Form.ARMS;
        // 全部の願いに権能がある。守護の武器は盾化だけ
        // 探究の権能(看破)は消した(2026-11-20)。ほかの願いには権能がある
        for (com.mmmo.desaria.Wish wish : com.mmmo.desaria.Wish.values())
            T.check(com.mmmo.desaria.Breaks.Kind.of(wish).isEmpty() == (wish == com.mmmo.desaria.Wish.INQUIRY), "権能の有る無しが違う願い: " + wish);
        ServerPlayer g = player(helper, "bw_guard", 10);
        Desarias.chooseWish(g, "guard");
        Desarias.onExp(g, Desarias.threshold(Baseline.data(), g.getUUID(), 0));
        g.getInventory().setItem(0, weapon(g));
        T.check(Desarias.chooseForm(g, "arms") == Desarias.Result.OK, "孵化できない");
        T.check(com.mmmo.desaria.Breaks.kind(Desarias.get(g)) == com.mmmo.desaria.Breaks.Kind.SHIELD, "守護の武器が盾化でない: " + com.mmmo.desaria.Breaks.kind(Desarias.get(g)));
        // 死の継承は防具に生まれない(2026-11-20)
        ServerPlayer sa = player(helper, "bw_strike_armor", 10);
        Desarias.chooseWish(sa, "strike");
        Desarias.onExp(sa, Desarias.threshold(Baseline.data(), sa.getUUID(), 0));
        sa.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.ARMOR.get(), 10));
        T.check(Desarias.chooseForm(sa, "armor") == Desarias.Result.OK, "孵化できない");
        T.check(com.mmmo.desaria.Breaks.kind(Desarias.get(sa)) != com.mmmo.desaria.Breaks.Kind.INHERIT, "死の継承が防具に生まれた");
        // 墓標の陣: 陣の中で倒れた敵の場所に墓標が立ち、近くの敵が狙う
        ServerPlayer tf = breaker(helper, "bw_tomb", "strike", "field", com.mmmo.desaria.Breaks.Kind.INHERIT, "kill");
        com.mmmo.desaria.Breaks.setGauge(tf, com.mmmo.desaria.Breaks.GAUGE_MAX);
        com.mmmo.desaria.Breaks.fire(tf, 0);
        int tombs0 = com.mmmo.desaria.BreakWishes.tombs();
        net.minecraft.world.entity.monster.Zombie dead = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 3.5F, 2F, 3.5F);
        net.minecraft.world.entity.monster.Zombie near = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 5.5F, 2F, 3.5F);
        dead.hurt(tf.damageSources().playerAttack(tf), 1000F);
        T.check(com.mmmo.desaria.BreakWishes.tombs() == tombs0 + 1, "墓標が立たない");
        T.check(near.getTarget() instanceof net.minecraft.world.entity.decoration.ArmorStand, "近くの敵が墓標を狙わない: " + near.getTarget());
        near.discard();
        // 隷属(武器): 当てた敵が味方になり、プレイヤーを狙わない
        ServerPlayer t = breaker(helper, "bw_thrall", "dominion", "arms", com.mmmo.desaria.Breaks.Kind.THRALL, "kill");
        com.mmmo.desaria.Breaks.start(t, com.mmmo.desaria.Breaks.Kind.THRALL, ARMS, 1F, 200);
        net.minecraft.world.entity.monster.Zombie z = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2.5F, 2F, 6.5F);
        z.hurt(t.damageSources().playerAttack(t), 1F);
        z.setTarget(t);
        T.check(z.getTarget() != t, "隷属した敵がプレイヤーを狙った");
        // 投資(武器): 30 秒 レベル +10(同行補正のレベルに足す)、終わると本当のレベルが 5 下がる(2026-11-20)
        ServerPlayer v = breaker(helper, "bw_invest", "wealth", "arms", com.mmmo.desaria.Breaks.Kind.INVEST, "kill");
        Progression.addExp(v, Baseline.expToNext(Progression.get(v).level()) / 2);
        Progression.allocate(v, Stat.STRENGTH, 5);
        int lv = Progression.get(v).level();
        double before = Progression.statTotal(v, Stat.STRENGTH);
        com.mmmo.desaria.Breaks.start(v, com.mmmo.desaria.Breaks.Kind.INVEST, ARMS, 1F, 3);
        T.check(com.mmmo.party.LevelSync.levelOf(v) == lv + 10 && Progression.statTotal(v, Stat.STRENGTH) > before + 1e-6, "前借りでレベルが上がらない: " + com.mmmo.party.LevelSync.levelOf(v));
        // 投資(変身): 変身の間 レベル +5、解くと本当のレベルが 3 下がる(2026-11-20)
        ServerPlayer im = breaker(helper, "bw_invest_m", "wealth", "morph", com.mmmo.desaria.Breaks.Kind.INVEST, "kill");
        for (int i = 0; i < 6; i++) Progression.addExp(im, Baseline.expToNext(Progression.get(im).level()));
        int lvm = Progression.get(im).level();
        com.mmmo.desaria.Breaks.start(im, com.mmmo.desaria.Breaks.Kind.INVEST, com.mmmo.desaria.Form.MORPH, 1F, 3);
        T.check(com.mmmo.party.LevelSync.levelOf(im) == lvm + com.mmmo.desaria.BreakWishes.LOAN_MORPH, "変身の前借りでレベルが上がらない: " + com.mmmo.party.LevelSync.levelOf(im));
        // 身代金の陣: 置く時に雑魚 100 体ぶんを払う(払えた陣だけ攻撃が強まる)
        ServerPlayer rp = breaker(helper, "bw_ransom_f", "wealth", "field", com.mmmo.desaria.Breaks.Kind.RANSOM, "kill");
        long rfee = Math.max(1, Math.round(Baseline.mobVel(Baseline.data(), com.mmmo.core.balance.MobRole.MINION, Progression.get(rp).level()) * com.mmmo.desaria.BreakWishes.RANSOM_FIELD_MOBS));
        com.mmmo.economy.Money.add(rp, rfee + 7);
        long rmoney = com.mmmo.economy.Money.get(rp);
        com.mmmo.desaria.Breaks.setGauge(rp, com.mmmo.desaria.Breaks.GAUGE_MAX);
        com.mmmo.desaria.Breaks.fire(rp, 0);
        T.check(com.mmmo.desaria.Breaks.field(rp) != null && com.mmmo.desaria.Breaks.field(rp).paid && com.mmmo.economy.Money.get(rp) == rmoney - rfee, "身代金の陣で払えない: " + com.mmmo.economy.Money.get(rp));
        // 無重(防具): 壁を歩く効果が付く
        ServerPlayer w = breaker(helper, "bw_weight", "freedom", "armor", com.mmmo.desaria.Breaks.Kind.WEIGHTLESS, "kill");
        com.mmmo.desaria.Breaks.start(w, com.mmmo.desaria.Breaks.Kind.WEIGHTLESS, com.mmmo.desaria.Form.ARMOR, 1F, 3);
        T.check(w.hasEffect(com.mmmo.core.registry.ModEffects.WEIGHTLESS), "無重の効果が付かない");
        helper.runAfterDelay(8, () -> {
            T.check(Progression.get(v).level() == Math.max(1, lv - com.mmmo.desaria.BreakWishes.ARMS_DOWN) && com.mmmo.party.LevelSync.levelOf(v) == Progression.get(v).level(), "前借りの後にレベルが下がらない: " + Progression.get(v).level());
            T.check(!w.hasEffect(com.mmmo.core.registry.ModEffects.WEIGHTLESS), "無重の効果が残った");
            T.check(Progression.get(im).level() == Math.max(1, lvm - com.mmmo.desaria.BreakWishes.MORPH_DOWN) && com.mmmo.party.LevelSync.levelOf(im) == Progression.get(im).level(), "変身の前借りの後にレベルが下がらない: " + Progression.get(im).level());
            z.discard();
            for (ServerPlayer x : List.of(g, t, v, w, sa, tf, im, rp)) Desarias.reset(x);
            helper.succeed();
        });
    }

    /**
     * 依頼者の指示 2026-11-24: 瀬戸際(溜まる条件)は体力 4 割以下で溜まる。確定(武器)は会心率 +50% だけ(全部会心にしない)。
     * 進化の時に溜まる条件を変えられる(他の人が同じ組み合わせを持っていれば変えられず、進化もしない)。
     */
    @GameTest(template = "empty")
    public static void triggerLowCertainAndEvolveChange(GameTestHelper helper) {
        // 瀬戸際: 4 割より上では溜まらず、4 割以下で溜まる(傷を与えた時。テストの人は傷を受けないので与える側で確かめる)
        ServerPlayer low = breaker(helper, "trg_low", "strike", "arms", com.mmmo.desaria.Breaks.Kind.CERTAIN, "low");
        T.near(com.mmmo.desaria.Breaks.LOW_HEALTH, 0.4F, 1e-6, "瀬戸際の割合");
        net.minecraft.world.entity.monster.Zombie zl = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new net.minecraft.world.phys.Vec3(2.5, 2, 2.5));
        low.setHealth(low.getMaxHealth() * 0.45F);
        zl.hurt(low.damageSources().playerAttack(low), 1F);
        T.near(com.mmmo.desaria.Breaks.gauge(low), 0, 1e-6, "体力 4 割より上で溜まった");
        low.setHealth(low.getMaxHealth() * 0.39F);
        zl.invulnerableTime = 0;
        zl.hurt(low.damageSources().playerAttack(low), 1F);
        T.check(com.mmmo.desaria.Breaks.gauge(low) > 0F, "体力 4 割以下で溜まらない");
        zl.discard();
        // 確定(武器): 会心率 +50%
        ServerPlayer cert = simpleBreaker(helper, "trg_cert", "strike", "arms", com.mmmo.desaria.Breaks.Kind.CERTAIN);
        T.near(com.mmmo.desaria.Breaks.critBonus(cert), 0, 1e-9, "放つ前から会心率");
        com.mmmo.desaria.SimpleBreaks.start(cert, com.mmmo.desaria.Breaks.Kind.CERTAIN, com.mmmo.desaria.Form.ARMS, 1F, 100);
        T.near(com.mmmo.desaria.Breaks.critBonus(cert), com.mmmo.desaria.SimpleBreaks.CERTAIN_CRIT, 1e-6, "確定の会心率: " + com.mmmo.desaria.Breaks.critBonus(cert));
        T.check(com.mmmo.desaria.Breaks.critBonus(cert) < 1.0, "確定で全部会心になる");
        com.mmmo.desaria.SimpleBreaks.reset(cert);
        // 進化で溜まる条件を変える
        BaselineData d = Baseline.data();
        ServerPlayer p = breaker(helper, "trg_evo", "strike", "arms", com.mmmo.desaria.Breaks.Kind.CERTAIN, "kill");
        ServerPlayer other = breaker(helper, "trg_evo_b", "strike", "arms", com.mmmo.desaria.Breaks.Kind.CERTAIN, "air");
        Desarias.set(p, Desarias.get(p).withExp(Desarias.need(d, p.getUUID(), 1)));
        T.check(Desarias.canEvolve(p), "進化できない");
        T.check(Desarias.evolve(p, 0, "air") == Desarias.Result.TAKEN && Desarias.get(p).tier() == 1, "他の人の組み合わせへ変えられた");
        List<String> order = new java.util.ArrayList<>(com.mmmo.desaria.Breaks.TRIGGERS.keySet());
        Desarias.act(p, com.mmmo.desaria.DesariaActionPayload.EVOLVE, 0 + com.mmmo.desaria.DesariaActionPayload.TRIGGER_STEP * (order.indexOf("mana") + 1), "");
        DesariaData now = Desarias.get(p);
        T.check(now.tier() == 2 && com.mmmo.desaria.Breaks.trigger(now).equals("mana"), "進化で溜まる条件が変わらない: " + now.tier() + " " + com.mmmo.desaria.Breaks.trigger(now));
        com.mmmo.desaria.BreakBook book = com.mmmo.desaria.BreakBook.get(helper.getLevel().getServer());
        T.check(!book.free(com.mmmo.desaria.Breaks.key(now), other.getUUID()), "変えた組み合わせが台帳に無い");
        // そのまま(番号 0)なら変わらない
        Desarias.set(p, Desarias.get(p).withExp(Desarias.need(d, p.getUUID(), 2)));
        Desarias.act(p, com.mmmo.desaria.DesariaActionPayload.EVOLVE, 0, "");
        T.check(Desarias.get(p).tier() == 3 && com.mmmo.desaria.Breaks.trigger(Desarias.get(p)).equals("mana"), "そのままで溜まる条件が変わった");
        for (ServerPlayer x : List.of(low, cert, p, other)) Desarias.reset(x);
        helper.succeed();
    }

    // ---- 単純な権能(依頼者の決定 2026-11-23。desaria/SimpleBreaks)

    private static ServerPlayer simpleBreaker(GameTestHelper helper, String name, String wish, String form, com.mmmo.desaria.Breaks.Kind kind) {
        ServerPlayer p = breaker(helper, name, wish, form, kind, "kill");
        com.mmmo.desaria.SimpleBreaks.classic(p, false);
        return p;
    }

    /** 防具の確定: Q で放つと 20 秒の間、受ける傷が半分(攻めの効果は無い)。切れると戻る。背後・縮地は前の働きのまま。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void simpleBreakArmor(GameTestHelper helper) {
        var K = com.mmmo.desaria.Breaks.Kind.class;
        ServerPlayer base = simpleBreaker(helper, "sb_base", "strike", "armor", com.mmmo.desaria.Breaks.Kind.CERTAIN);
        ServerPlayer p = simpleBreaker(helper, "sb_certain", "strike", "armor", com.mmmo.desaria.Breaks.Kind.CERTAIN);
        T.check(!com.mmmo.desaria.SimpleBreaks.covers(com.mmmo.desaria.Breaks.Kind.BEHIND) && !com.mmmo.desaria.SimpleBreaks.covers(com.mmmo.desaria.Breaks.Kind.BLINK)
                && com.mmmo.desaria.SimpleBreaks.covers(com.mmmo.desaria.Breaks.Kind.CERTAIN), "背後・縮地は前のまま");
        com.mmmo.desaria.Breaks.setGauge(p, com.mmmo.desaria.Breaks.GAUGE_MAX);
        com.mmmo.desaria.Breaks.fire(p);
        T.check(com.mmmo.desaria.SimpleBreaks.active(p), "放てない");
        T.check(com.mmmo.desaria.SimpleBreaks.level(p, com.mmmo.desaria.Breaks.Kind.CERTAIN, false) >= 1F
                && com.mmmo.desaria.SimpleBreaks.level(p, com.mmmo.desaria.Breaks.Kind.CERTAIN, true) == 0F, "防具は守りの効果だけ");
        T.check(com.mmmo.desaria.SimpleBreaks.ticks(com.mmmo.desaria.Breaks.Kind.CERTAIN, 0) == 400 && com.mmmo.desaria.SimpleBreaks.ticks(com.mmmo.desaria.Breaks.Kind.SHARE, 0) == 500, "長さ");
        T.check(Math.abs(com.mmmo.desaria.SimpleBreaks.guard(p) - 0.5F) < 1e-4 && com.mmmo.desaria.SimpleBreaks.guard(base) == 1F, "受ける傷が半分にならない: " + com.mmmo.desaria.SimpleBreaks.guard(p));
        // 切れる
        com.mmmo.desaria.SimpleBreaks.start(p, com.mmmo.desaria.Breaks.Kind.CERTAIN, com.mmmo.desaria.Form.ARMOR, 1F, 10);
        helper.runAfterDelay(30, () -> {
            T.check(!com.mmmo.desaria.SimpleBreaks.active(p) && com.mmmo.desaria.SimpleBreaks.level(p, com.mmmo.desaria.Breaks.Kind.CERTAIN, false) == 0F, "切れない");
            com.mmmo.desaria.SimpleBreaks.reset(p);
            helper.succeed();
        });
    }

    /** 武器の死の継承 = 報酬 2 倍、陣 = 中の味方に両方の効果が半分の強さ(外は無し)、変身 = 両方。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void simpleBreakForms(GameTestHelper helper) {
        ServerPlayer w = simpleBreaker(helper, "sb_inherit", "strike", "arms", com.mmmo.desaria.Breaks.Kind.INHERIT);
        net.minecraft.world.entity.monster.Zombie z = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
        T.check(com.mmmo.desaria.Breaks.kills(w, z) == 1, "放つ前から 2 倍");
        com.mmmo.desaria.SimpleBreaks.start(w, com.mmmo.desaria.Breaks.Kind.INHERIT, com.mmmo.desaria.Form.ARMS, 1F, 200);
        T.check(com.mmmo.desaria.Breaks.kills(w, z) == 2, "倒した報酬が 2 倍にならない");
        ServerPlayer f = simpleBreaker(helper, "sb_field", "guard", "field", com.mmmo.desaria.Breaks.Kind.SHIELD);
        com.mmmo.desaria.Breaks.setGauge(f, com.mmmo.desaria.Breaks.GAUGE_MAX);
        com.mmmo.desaria.Breaks.fire(f);
        float in = com.mmmo.desaria.SimpleBreaks.level(f, com.mmmo.desaria.Breaks.Kind.SHIELD, false), inAtk = com.mmmo.desaria.SimpleBreaks.level(f, com.mmmo.desaria.Breaks.Kind.SHIELD, true);
        T.check(Math.abs(in - 0.5F) < 1e-4 && Math.abs(inAtk - 0.5F) < 1e-4, "陣の中の強さ: " + in + " / " + inAtk);
        f.moveTo(f.getX() + 40, f.getY(), f.getZ());
        T.check(com.mmmo.desaria.SimpleBreaks.level(f, com.mmmo.desaria.Breaks.Kind.SHIELD, false) == 0F, "陣の外でも効く");
        ServerPlayer m = simpleBreaker(helper, "sb_morph", "tenacity", "morph", com.mmmo.desaria.Breaks.Kind.DELAY);
        com.mmmo.desaria.SimpleBreaks.start(m, com.mmmo.desaria.Breaks.Kind.DELAY, com.mmmo.desaria.Form.MORPH, 1F, 200);
        T.check(com.mmmo.desaria.SimpleBreaks.level(m, com.mmmo.desaria.Breaks.Kind.DELAY, true) >= 1F && com.mmmo.desaria.SimpleBreaks.level(m, com.mmmo.desaria.Breaks.Kind.DELAY, false) >= 1F, "変身は両方");
        T.check(m.getAttribute(Attributes.ATTACK_SPEED).getModifier(com.mmmo.desaria.SimpleBreaks.SPEED_ID) != null, "遅延の攻撃の速さが付かない");
        com.mmmo.desaria.SimpleBreaks.reset(w);
        com.mmmo.desaria.SimpleBreaks.reset(m);
        T.check(m.getAttribute(Attributes.ATTACK_SPEED).getModifier(com.mmmo.desaria.SimpleBreaks.SPEED_ID) == null, "消しても速さが残る");
        helper.succeed();
    }

    /** 鎧装型: 宿った胸を着ている間は回避とガードのマナが半分(依頼者の指示 2026-11-25。前は 0)。脱ぐと戻る。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void armorFreeDefense(GameTestHelper helper) {
        ServerPlayer p = breaker(helper, "armor_free", "guard", "armor", com.mmmo.desaria.Breaks.Kind.SHIELD, "kill");
        T.check(Desarias.freeDefense(p) && Desarias.guardScale(p, true) <= Desarias.ARMOR_DEFENSE_SCALE && Desarias.guardScale(p, false) == Desarias.ARMOR_DEFENSE_SCALE, "着ているのに回避とガードのマナが 0 にならない");
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);
        T.check(!Desarias.freeDefense(p) && Desarias.guardScale(p, false) == 1F, "脱いでもマナが半分");
        ServerPlayer w = breaker(helper, "arms_not_free", "strike", "arms", com.mmmo.desaria.Breaks.Kind.CERTAIN, "kill");
        T.check(!Desarias.freeDefense(w), "武具型にも効く");
        // 武具型: 宿っている間はスキルのマナと待ちが半分・必殺のゲージ 2 倍(2026-11-23)
        float g0 = Desarias.gaugeScale(w);
        T.check(!Desarias.armsBoon(w), "宿る前から効く");
        Desarias.inhabitNow(w);
        T.check(Desarias.armsBoon(w) && Math.abs(Desarias.gaugeScale(w) - g0 * Desarias.ARMS_GAUGE_SCALE) < 1e-4, "宿っても必殺のゲージが 2 倍にならない");
        helper.succeed();
    }

    /** 2026-11-23: 作り直した変身の獣は、技ごとの動きと歩容が模型の動きのファイルにある(MorphBeast.ANIMS)。 */
    @GameTest(template = "empty")
    public static void morphBeastAnimsExist(GameTestHelper helper) {
        for (var e : com.mmmo.desaria.morph.MorphBeast.ANIMS.entrySet()) {
            String model = com.mmmo.desaria.morph.MorphBeast.model(e.getKey());
            String json;
            try (java.io.InputStream in = com.mmmo.desaria.morph.MorphBeast.class.getResourceAsStream("/assets/mmmo/animations/entity/" + model + ".animation.json")) {
                T.check(in != null, "動きのファイルが無い: " + model);
                json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            } catch (java.io.IOException ex) {
                throw new net.minecraft.gametest.framework.GameTestAssertException(ex.toString());
            }
            T.check(json.contains("\"animation." + model + ".idle\""), "待機が無い: " + model);
            for (String a : e.getValue().values()) T.check(json.contains("\"animation." + model + "." + a + "\""), "動きが無い: " + model + "." + a);
            var gaits = com.mmmo.mob.Gaits.of(model);
            T.check(!gaits.isEmpty(), "歩容が無い: " + model);
            for (var g : gaits) T.check(json.contains("\"animation." + model + "." + g.anim() + "\""), "歩容の動きが無い: " + g.anim());
            // 通常攻撃と全部の技に動きがある
            T.check(e.getValue().containsKey("attack"), "通常攻撃の動きが無い");
            for (var mv : e.getKey().moves) T.check(e.getValue().containsKey(mv.id()), "技の動きが無い: " + mv.id());
        }
        helper.succeed();
    }

    /** 2026-11-24: 大猿の岩投げ(見ている先の最初の 1 体)と胸叩き(周りの敵の狙いを自分へ)。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void morphApeRockAndTaunt(GameTestHelper helper) {
        ServerPlayer p = player(helper, "morph_ape", 10);
        T.check(com.mmmo.desaria.morph.Morphs.debugStart(p, com.mmmo.desaria.morph.MorphKind.APE), "大猿に変身しない");
        p.setYRot(0);
        p.setXRot(0);
        net.minecraft.world.entity.monster.Zombie far = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2, 2, 10);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, far.position().add(0, far.getBbHeight() * 0.5, 0));
        float hp = far.getHealth();
        T.check(com.mmmo.desaria.morph.Morphs.move(p, 2) == SkillRunner.Result.OK && far.getHealth() < hp, "岩投げが当たらない: " + hp + " → " + far.getHealth());
        net.minecraft.world.entity.monster.Zombie side = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 5, 2, 2);
        T.check(side.getTarget() == null, "初めから狙っている");
        T.check(com.mmmo.desaria.morph.Morphs.move(p, 3) == SkillRunner.Result.OK && side.getTarget() == p, "胸叩きで狙いが向かない");
        com.mmmo.desaria.morph.Morphs.clear(p);
        helper.succeed();
    }
    /** 権能: 効き目が切れてから 60 秒はゲージが溜まらない。防具は決めた長さだけ胸に宿り、切れると外れる(依頼者の決定 2026-11-25)。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void breakLockAndTimedSeat(GameTestHelper helper) {
        ServerPlayer p = breaker(helper, "lock_armor", "guard", "armor", com.mmmo.desaria.Breaks.Kind.SHIELD, "kill");
        T.check(Desarias.seated(p) && Desarias.freeDefense(p), "宿っていない");
        com.mmmo.desaria.Breaks.setGauge(p, 0F);
        com.mmmo.desaria.Breaks.lock(p, 100);
        T.check(com.mmmo.desaria.Breaks.lockLeft(p) == 100 + com.mmmo.desaria.Breaks.LOCK_TICKS, "待ちの長さ: " + com.mmmo.desaria.Breaks.lockLeft(p));
        com.mmmo.desaria.Breaks.charge(p, "kill");
        T.check(com.mmmo.desaria.Breaks.gauge(p) == 0F, "待ちの間にゲージが溜まった");
        T.check(Desarias.seat(p, 5) == Desarias.Result.OK && Desarias.seated(p), "短く宿れない");
        helper.runAfterDelay(8, () -> {
            T.check(!Desarias.seated(p) && !Desarias.freeDefense(p), "長さが切れても宿っている");
            helper.succeed();
        });
    }

    /** 点検(2026-11-26): 守護の陣の持ち主が転移などで遠くへ移ると、引き戻されず陣が消える(依頼者の決定)。陣の中の縁では今まで通り止まる。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void guardFieldEndsOnTeleport(GameTestHelper helper) {
        ServerPlayer p = player(helper, "field_leave", 10);
        com.mmmo.desaria.Domain.reset(p);
        Desarias.chooseWish(p, "guard");
        Desarias.record(p, Desarias.LOW_HP_RECORD, 1);
        Desarias.chooseForm(p, "field:guard");
        T.check(com.mmmo.desaria.Domain.plant(p, 1) == com.mmmo.desaria.Domain.Result.OK, "陣を張れない");
        com.mmmo.desaria.Domain.Zone z = com.mmmo.desaria.Domain.zone(p);
        T.check(z != null && z.wish() == com.mmmo.desaria.Wish.GUARD, "守護の陣でない");
        // 縁を少し越えた所(歩いて出ようとした): 陣は残る(縁へ戻すのは teleportTo。テスト用のプレイヤーでは動かないので陣の有無だけ見る)
        Vec3 near = z.center().add(z.radius() + 1, 0, 0);
        p.setPos(near.x, near.y, near.z);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        T.check(com.mmmo.desaria.Domain.zone(p) != null, "縁で陣が消えた");
        // 遠く(転移など): 陣が消える
        Vec3 far = z.center().add(200, 0, 0);
        p.setPos(far.x, far.y, far.z);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        T.check(com.mmmo.desaria.Domain.zone(p) == null, "遠くへ移っても陣が消えない");
        com.mmmo.desaria.Domain.reset(p);
        helper.succeed();
    }
}
