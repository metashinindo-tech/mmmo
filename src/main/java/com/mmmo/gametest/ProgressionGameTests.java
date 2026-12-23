package com.mmmo.gametest;

import top.theillusivec4.curios.api.CuriosApi;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.util.RandomSource;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.GearGen;
import com.mmmo.loot.GearData;
import com.mmmo.loot.Gear;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.JobDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Stat;
import com.mmmo.playerclass.StatDefense;
import java.util.List;
import com.mmmo.playerclass.Progression;
import com.mojang.serialization.JsonOps;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 成長(クラス・レベル・経験値)と、能力値への反映、死亡の罰、クリティカル。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ProgressionGameTests {

    /** 経験値: 必要量ちょうどで上がり、余りは持ち越し、上限で止まる。死亡では 1 割を失い、レベルは下がらない(純関数)。 */
    @GameTest(template = "empty")
    public static void expLevelsUpAndCaps(GameTestHelper helper) {
        BaselineData d = BaselineData.DEFAULT;
        long need1 = Baseline.expToNext(d, 1), need2 = Baseline.expToNext(d, 2);
        T.check(need1 > 0 && need2 > need1, "必要経験値: " + need1 + ", " + need2);
        PlayerRpg r = Progression.gain(d, PlayerRpg.NEW, need1 - 1);
        T.check(r.level() == 1 && r.exp() == need1 - 1, "必要量の1つ手前: " + r);
        r = Progression.gain(d, r, 1);
        T.check(r.level() == 2 && r.exp() == 0, "ちょうどでレベル 2: " + r);
        r = Progression.gain(d, PlayerRpg.NEW, need1 + need2 + 7);
        T.check(r.level() == 3 && r.exp() == 7, "2 レベルぶん + 余り 7: " + r);
        r = Progression.gain(d, PlayerRpg.NEW, Long.MAX_VALUE / 4);
        T.check(r.level() == d.levelCap() && r.exp() == 0, "上限で止まる: " + r);
        T.check(Progression.gain(d, r, 1000).equals(r), "上限では増えない");
        T.check(Progression.gain(d, PlayerRpg.NEW, -50).equals(PlayerRpg.NEW), "負の経験値は足さない");

        PlayerRpg mid = PlayerRpg.NEW.with(5, Baseline.expToNext(d, 5) / 2);
        PlayerRpg dead = Progression.afterDeath(d, mid);
        T.check(dead.level() == 5 && dead.exp() == mid.exp() - Baseline.deathExpLoss(d, 5), "死亡で失う量は基準表のとおり(今は 0): " + dead);
        PlayerRpg poor = Progression.afterDeath(d, PlayerRpg.NEW.with(5, 1));
        T.check(poor.level() == 5 && poor.exp() == Math.max(0L, 1 - Baseline.deathExpLoss(d, 5)), "経験値は 0 より下がらず、レベルも下がらない: " + poor);
        T.check(dead.equals(mid), "死亡で経験値を失った(依頼者の指示 2026-11-17: 失わない)");
        helper.succeed();
    }

    /** 保存の形: 書いて読むと同じ。欠けた項目は既定値、壊れた値は安全な値へ直す。 */
    @GameTest(template = "empty")
    public static void playerRpgCodecRoundTrips(GameTestHelper helper) {
        PlayerRpg r = new PlayerRpg(PlayerRpg.VERSION, ClassDefs.MAGE, 17, 345L, List.of(3, 20, 0, 4, 5), 1, "sage", List.of("revive"));
        var json = PlayerRpg.CODEC.encodeStart(JsonOps.INSTANCE, r).getOrThrow();
        T.check(PlayerRpg.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().equals(r), "書いて読むと変わる: " + json);
        PlayerRpg empty = PlayerRpg.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{}")).getOrThrow();
        T.check(empty.equals(PlayerRpg.NEW), "空の記録は新規と同じ: " + empty);
        PlayerRpg bad = PlayerRpg.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"level\": -3, \"exp\": -9}")).getOrThrow();
        T.check(bad.level() == 1 && bad.exp() == 0, "壊れた値は直す: " + bad);
        PlayerRpg v1 = PlayerRpg.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"version\": 1, \"class\": \"mage\", \"level\": 9, \"exp\": 7}")).getOrThrow();
        T.check(v1.version() == PlayerRpg.VERSION && v1.level() == 9 && v1.spent() == 0 && v1.respecs() == 0, "版 1 の記録は振り分けなしで読む: " + v1);
        PlayerRpg odd = PlayerRpg.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"stats\": [2, -5]}")).getOrThrow();
        T.check(odd.stats().size() == Stat.values().length && odd.stat(Stat.STRENGTH) == 2 && odd.stat(Stat.INTELLECT) == 0, "振り分けの長さと負の値を直す: " + odd);
        // 版 2 の記録(P2a まで): 剣士は騎士へ読み替え、上級職なし・覚えたスキルなし。振り分けは残る
        PlayerRpg v2 = PlayerRpg.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"version\": 2, \"class\": \"swordsman\", \"level\": 9, \"exp\": 7, \"stats\": [4, 0, 0, 0, 0], \"respecs\": 1}")).getOrThrow();
        T.check(v2.version() == PlayerRpg.VERSION && ClassDefs.KNIGHT.equals(v2.classId()) && v2.job().isEmpty() && v2.learned().isEmpty()
                && v2.level() == 9 && v2.exp() == 7 && v2.stat(Stat.STRENGTH) == 4 && v2.respecs() == 1, "版 2 の剣士は騎士として読む: " + v2);
        PlayerRpg twice = PlayerRpg.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"learned\": [\"revive\", \"revive\"]}")).getOrThrow();
        T.check(twice.learned().equals(List.of("revive")), "同じスキルを 2 回覚えた記録は 1 つにする: " + twice);
        helper.succeed();
    }

    /**
     * 転職の仕組み(P2b。中身は P4): 上級職は基本職・レベル・転職試練の 3 つで就ける。クラスを変えると上級職は消える。
     * 枠は「基本職の固有 → 上級職の固有 → スキルブックで覚えた物」を 4 つまで。必殺技は上級職が持てば差し替わる。
     */
    @GameTest(template = "empty")
    public static void jobRulesAndSlots(GameTestHelper helper) {
        T.check(JobDefs.LOADER.filesFound() >= 4, "上級職の JSON が読めていない: " + JobDefs.LOADER.filesFound());
        for (var e : JobDefs.LOADER.all().entrySet())
            T.check(JobDef.ANY_BASE.equals(e.getValue().base()) || ClassDefs.exists(e.getValue().base()), e.getKey() + " の基本職 " + e.getValue().base() + " が無い");
        JobDef trial = new JobDef(ClassDefs.KNIGHT, 30, "some_trial", List.of("a", "b"), "ult2");
        PlayerRpg knight29 = PlayerRpg.NEW.withClass(ClassDefs.KNIGHT).with(29, 0), knight30 = knight29.with(30, 0);
        T.check(JobDef.problem(knight29, trial, true) == JobDef.Problem.LOW_LEVEL, "Lv29 で就けた");
        T.check(JobDef.problem(knight30, trial, false) == JobDef.Problem.TRIAL, "試練を終えずに就けた");
        T.check(JobDef.problem(knight30.withClass(ClassDefs.MAGE), trial, true) == JobDef.Problem.WRONG_CLASS, "違う基本職で就けた");
        T.check(JobDef.problem(knight30, trial, true) == JobDef.Problem.NONE, "条件を満たしても就けない");
        T.check(knight30.withJob("paladin").withClass(ClassDefs.MAGE).job().isEmpty(), "クラスを変えても上級職が残る");
        T.check(knight30.withJob("paladin").withClass(ClassDefs.KNIGHT).job().equals("paladin"), "同じクラスを選び直すと上級職が消える");
        ClassDef two = new ClassDef(Mmmo.id("sword"), 1F, 100F, 2F, 0.05F, 1.5F, List.of("x", "y"), "ult1");
        ClassDef four = new ClassDef(Mmmo.id("sword"), 1F, 100F, 2F, 0.05F, 1.5F, List.of("x", "y", "z", "w"), "ult1");
        // 4 つの枠は全部付け外しできる(依頼者の指示 2026-11-22)。固有スキルは覚えなくても入る
        T.check(JobDef.skills(two, JobDef.NONE, List.of("x", "y"), List.of()).equals(List.of("x", "y", "", "")), "基本職だけの枠");
        T.check(JobDef.skills(two, JobDef.NONE, List.of("x", "y", "revive", "q", "r"), List.of("revive", "q", "r")).equals(List.of("x", "y", "revive", "q")), "覚えたスキルは枠 3・4 へ");
        T.check(JobDef.skills(two, JobDef.NONE, List.of("revive", "x", "nope", "x"), List.of("revive")).equals(List.of("revive", "x", "", "")), "固有を外して並べ替え・覚えていない物と重なりは空き");
        // 上級職では基本職のスキルは消える(依頼者の指示 2026-11-14)
        T.check(JobDef.skills(two, trial, List.of("x", "a", "revive", "b"), List.of("revive")).equals(List.of("", "a", "revive", "b")), "上級職の枠: " + JobDef.skills(two, trial, List.of("x", "a", "revive", "b"), List.of("revive")));
        T.check(JobDef.skills(four, trial, List.of("x", "q"), List.of("q")).equals(List.of("", "q", "", "")), "基本職のスキルが残る: " + JobDef.skills(four, trial, List.of("x", "q"), List.of("q")));
        // クラス・上級職を変えると、前の固有スキルが外れ、新しい固有スキルが空いた枠へ入る
        T.check(JobDef.swapUniques(List.of("x", "y", "revive"), List.of("x", "y"), List.of("a", "b")).equals(List.of("a", "b", "revive", "")), "固有の入れ替え: " + JobDef.swapUniques(List.of("x", "y", "revive"), List.of("x", "y"), List.of("a", "b")));
        T.check(JobDef.swapUniques(List.of("q", "r", "s", "t"), List.of(), List.of("a")).equals(List.of("q", "r", "s", "t", "a")), "空きが無ければ後ろ");
        T.check(JobDef.ultimate(two, trial).equals("ult2") && JobDef.ultimate(two, JobDef.NONE).equals("ult1"), "必殺技の差し替え");
        // 実際に就く: Lv29 は不可、Lv30 で可、外せる
        ServerPlayer p = T.fakePlayer(helper, "job_knight");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Progression.setLevel(p, 29);
        T.check(Progression.setJob(p, "paladin") == JobDef.Problem.LOW_LEVEL && Progression.get(p).job().isEmpty(), "Lv29 で聖騎士になれた");
        T.check(Progression.setJob(p, "no_such_job") == JobDef.Problem.UNKNOWN, "無い上級職に就けた");
        Progression.setLevel(p, 30);
        T.check(Progression.setJob(p, "sage") == JobDef.Problem.WRONG_CLASS, "騎士が賢者になれた");
        // 試練(2026-11-14): 終えるまで就けない
        T.check(Progression.setJob(p, "paladin") == JobDef.Problem.TRIAL, "試練なしで聖騎士になれた");
        p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestRunner.log(p).with("trial_paladin", new com.mmmo.quest.QuestLog.Entry(com.mmmo.quest.QuestLog.DONE, List.of())));
        T.check(Progression.setJob(p, "paladin") == JobDef.Problem.NONE && Progression.get(p).job().equals("paladin"), "Lv30 で聖騎士になれない");
        T.check(Progression.setJob(p, "") == JobDef.Problem.NONE && Progression.get(p).job().isEmpty(), "上級職を外せない");
        p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW);
        helper.succeed();
    }

    /**
     * 上級職の中身(依頼者の決定 2026-11-14): 10 職それぞれに試練・固有スキル 2 つ・必殺技・能力値・特性がある。
     * 城塞騎士に就くと最大体力が伸び、枠と必殺技が変わる。重槍兵は押し返されない。変える時は費用。
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void jobsHaveContent(GameTestHelper helper) {
        for (String id : List.of("paladin", "bastion", "dragoon", "heavy_lancer", "shadow_blade", "venomancer", "sniper", "hunter", "sage", "archmage")) {
            JobDef j = com.mmmo.playerclass.JobDefs.of(id);
            T.check(!j.trial().isEmpty() && com.mmmo.quest.QuestDefs.of(j.trial()) != null, id + " の試練が無い");
            T.check((j.skills().size() == 2 || j.skills().size() == 3) && j.skills().stream().allMatch(sk -> com.mmmo.skill.SkillDefs.of(sk) != null), id + " のスキル: " + j.skills());
            T.check(!j.ultimate().isEmpty() && com.mmmo.skill.SkillDefs.of(j.ultimate()) != null && com.mmmo.skill.SkillDefs.of(j.ultimate()).ultimate(), id + " の必殺技: " + j.ultimate());
            T.check(!j.stats().isEmpty() && j.trait().equals(id), id + " の能力値と特性");
        }
        ServerPlayer p = T.fakePlayer(helper, "job_bastion");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Progression.setLevel(p, 30);
        com.mmmo.quest.QuestLog log = com.mmmo.quest.QuestLog.NEW;
        for (String t : List.of("trial_bastion", "trial_paladin")) log = log.with(t, new com.mmmo.quest.QuestLog.Entry(com.mmmo.quest.QuestLog.DONE, List.of()));
        p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, log);
        double hp = p.getMaxHealth();
        T.check(com.mmmo.playerclass.JobChange.take(p, "bastion") && Progression.get(p).job().equals("bastion"), "城塞騎士に就けない");
        T.check(p.getMaxHealth() > hp * 1.2, "城塞騎士で体力が伸びない: " + hp + " → " + p.getMaxHealth());
        JobDef bastion = com.mmmo.playerclass.JobDefs.of("bastion");
        for (int k = 0; k < bastion.skills().size(); k++)
            T.check(com.mmmo.skill.SkillRunner.skillIdAt(Progression.get(p), k).equals(bastion.skills().get(k)), "上級職の固有スキルが枠に入らない: " + Progression.get(p).equipped());
        T.check(JobDef.ultimate(ClassDefs.of(ClassDefs.KNIGHT), bastion).equals("bastion_ultimate"), "必殺技が変わらない");
        // 別の上級職へ変えるのは費用(お金が無いと変えられない)
        T.check(com.mmmo.playerclass.JobChange.cost(p) > 0 && !com.mmmo.playerclass.JobChange.take(p, "paladin") && Progression.get(p).job().equals("bastion"), "費用なしで変えられた");
        // 重槍兵: 押し返されない
        ServerPlayer w = T.fakePlayer(helper, "job_lancer");
        Progression.assignClass(w, ClassDefs.WARRIOR);
        Progression.setLevel(w, 30);
        w.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW.with("trial_heavy_lancer", new com.mmmo.quest.QuestLog.Entry(com.mmmo.quest.QuestLog.DONE, List.of())));
        T.check(com.mmmo.playerclass.JobChange.take(w, "heavy_lancer"), "重槍兵に就けない");
        w.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        w.knockback(2.0, 1, 0);
        T.check(w.getDeltaMovement().lengthSqr() < 1e-6, "重槍兵が押し返された");
        // 大魔導: 就ける(固有パッシブは JobTraitGameTests)
        ServerPlayer m = T.fakePlayer(helper, "job_archmage");
        Progression.assignClass(m, ClassDefs.MAGE);
        Progression.setLevel(m, 30);
        m.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW.with("trial_archmage", new com.mmmo.quest.QuestLog.Entry(com.mmmo.quest.QuestLog.DONE, List.of())));
        T.check(com.mmmo.playerclass.JobChange.take(m, "archmage"), "大魔導に就けない");
        for (ServerPlayer q : List.of(p, w, m)) {
            Progression.setJob(q, "");
            q.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW);
        }
        helper.succeed();
    }

    /**
     * ステータスの振り分け: 点は 1レベル 2点、足りない分は振れない。筋力 → 攻撃力、知力 → 呪文の強さと最大マナ、技量 → クリティカル率、
     * 防御 → 軽減、敏捷 → 回避率。31 点目から効きが半分。戻すと元の能力値。
     */
    @GameTest(template = "empty")
    public static void statAllocation(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        BaselineData.Stats st = d.growth().stats();
        // 純関数
        PlayerRpg lv5 = PlayerRpg.NEW.with(5, 0);
        T.check(Progression.unspent(d, lv5) == 8, "Lv5 の点は 8: " + Progression.unspent(d, lv5));
        T.check(Progression.allocated(d, lv5, Stat.STRENGTH, 9).equals(lv5), "足りない点を振れた");
        T.check(Progression.allocated(d, lv5, Stat.STRENGTH, 0).equals(lv5) && Progression.allocated(d, lv5, null, 1).equals(lv5), "0 点・無いステータスを振れた");
        PlayerRpg some = Progression.allocated(d, lv5, Stat.STRENGTH, 5);
        T.check(some.stat(Stat.STRENGTH) == 5 && Progression.unspent(d, some) == 3, "5 点振る: " + some);
        T.near(Progression.statBonus(d, Stat.STRENGTH, 30), 30 * st.strAttack(), 1e-9, "30 点までは満額");
        T.near(Progression.statBonus(d, Stat.STRENGTH, 40), 35 * st.strAttack(), 1e-9, "31 点目からは半分");
        T.near(StatDefense.reduce(100F, 0.1, 0, 0.9, true, 0.5), 90F, 1e-4, "軽減 1 割");
        T.near(StatDefense.reduce(100F, 0, 0.3, 0.9, true, 0.2), 10F, 1e-4, "かわすと 9 割減る");
        T.near(StatDefense.reduce(100F, 0, 0.3, 0.9, true, 0.4), 100F, 1e-4, "かわせなければそのまま");
        T.near(StatDefense.reduce(100F, 0, 1.0, 0.9, false, 0.0), 100F, 1e-4, "攻撃でない傷はかわさない");
        // 能力値の軽減は受ける傷の軽減の枠(DamageSum)に足し、合計 75% まで(依頼者 2026-12-08「案1」)
        T.near(com.mmmo.combat.DamageSum.factor(1, 0, 0.9), 0.25, 1e-9, "軽減の上限 75%");
        {
            ServerPlayer tank = T.fakePlayer(helper, "stat_cut");
            var inst = tank.getAttribute(com.mmmo.core.registry.ModAttributes.DAMAGE_REDUCTION);
            inst.addOrReplacePermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(com.mmmo.Mmmo.id("test_stat_cut"), 0.3, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
            T.near(com.mmmo.combat.DamageSum.statCut(tank, tank.damageSources().generic()), 0.3, 1e-6, "能力値の軽減が枠に入らない");
            inst.removeModifier(com.mmmo.Mmmo.id("test_stat_cut"));
            // 職ごとの軽減の上限(2026-12-08): 騎士(上級職の前)は 75%、魔導士は 60%
            Progression.assignClass(tank, com.mmmo.playerclass.ClassDefs.MAGE);
            T.near(com.mmmo.combat.DamageSum.cutMax(tank), com.mmmo.combat.DamageSum.CUT_MAX_OTHER, 1e-9, "魔導士の軽減の上限");
            Progression.assignClass(tank, com.mmmo.playerclass.ClassDefs.KNIGHT);
            T.near(com.mmmo.combat.DamageSum.cutMax(tank), com.mmmo.combat.DamageSum.CUT_MAX, 1e-9, "騎士の軽減の上限");
        }

        // 能力値への反映
        ServerPlayer player = T.fakePlayer(helper, "allocate");
        {
            Progression.set(player, PlayerRpg.NEW);
            Progression.assignClass(player, ClassDefs.MAGE);
            Progression.setLevel(player, 21);
            ClassDef mage = ClassDefs.of(ClassDefs.MAGE);
            double attack = player.getAttributeValue(Attributes.ATTACK_DAMAGE), spell = player.getAttributeValue(AttributeRegistry.SPELL_POWER);
            double mana = player.getAttributeValue(AttributeRegistry.MAX_MANA);
            T.check(Progression.unspent(d, Progression.get(player)) == 40, "Lv21 の点は 40");
            T.check(!Progression.allocate(player, Stat.AGILITY, 41), "足りない点を振れた");
            T.check(Progression.allocate(player, Stat.STRENGTH, 10) && Progression.allocate(player, Stat.INTELLECT, 10) && Progression.allocate(player, Stat.DEXTERITY, 10)
                    && Progression.allocate(player, Stat.DEFENSE, 5) && Progression.allocate(player, Stat.AGILITY, 5), "振れない");
            T.check(Progression.unspent(d, Progression.get(player)) == 0 && !Progression.allocate(player, Stat.AGILITY, 1), "点を使い切った後に振れた");
            T.near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), attack * (1 + 10 * st.strAttack()), 1e-6, "筋力 10 の攻撃力");
            T.near(player.getAttributeValue(AttributeRegistry.SPELL_POWER), spell * (1 + 10 * st.intSpell()), 1e-6, "知力 10 の呪文の強さ");
            T.near(player.getAttributeValue(AttributeRegistry.MAX_MANA), mana * (1 + 10 * st.intMana()), 1e-3, "知力 10 の最大マナ");
            T.near(player.getAttributeValue(ModAttributes.CRIT_CHANCE), mage.critChance() + 10 * st.dexCrit(), 1e-9, "技量 10 のクリティカル率");
            T.near(player.getAttributeValue(ModAttributes.DAMAGE_REDUCTION), 5 * st.defReduce(), 1e-9, "防御 5 の軽減");
            T.near(player.getAttributeValue(ModAttributes.EVASION), 5 * st.agiEvade(), 1e-9, "敏捷 5 の回避率");
            Progression.applyStats(player, false);
            T.near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), attack * (1 + 10 * st.strAttack()), 1e-6, "何度反映しても重ならない");

            Progression.resetStats(player, true);
            PlayerRpg reset = Progression.get(player);
            T.check(reset.spent() == 0 && reset.respecs() == 1 && Progression.unspent(d, reset) == 40, "振り直し: " + reset);
            T.near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), attack, 1e-6, "戻すと元の攻撃力");
            T.near(player.getAttributeValue(ModAttributes.EVASION), 0, 1e-9, "戻すと回避率 0");

            // レベルを下げて点が足りなくなったら、振り分けは戻る
            Progression.allocate(player, Stat.STRENGTH, 40);
            Progression.setLevel(player, 3);
            T.check(Progression.get(player).spent() == 0 && Progression.unspent(d, Progression.get(player)) == 4, "レベルを下げた後: " + Progression.get(player));
        }
        helper.succeed();
    }

    /** 装備の個体の記録: 書いて読むと同じ。記録の無い装備は Lv1・ノーマル。作った個体は、上がり幅・個体差・行の数が基準表の幅の中。 */
    @GameTest(template = "empty")
    public static void gearDataAndGeneration(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        GearData sample = GearData.of(7, GearRarity.EPIC, 0.31F, List.of(0.1F, -0.2F, 0.05F, 0F), List.of(new GearData.Affix(AffixType.STRENGTH, 0.1F), new GearData.Affix(AffixType.MAX_HP, -0.1F)), 80);
        var json = GearData.CODEC.encodeStart(JsonOps.INSTANCE, sample).getOrThrow();
        T.check(GearData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().equals(sample), "書いて読むと変わる: " + json);
        GearData bad = GearData.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"level\": -4, \"durability\": 999, \"rolls\": [0.1]}")).getOrThrow();
        T.check(bad.level() == 1 && bad.durability() == GearData.MAX_DURABILITY && bad.rolls().size() == GearData.Main.values().length, "壊れた値は直す: " + bad);
        T.check(Gear.data(new ItemStack(ModItems.SWORD.get())).equals(GearData.BASE), "記録の無い装備は Lv1・ノーマル");
        T.near(Gear.attack(d, new ItemStack(ModItems.SWORD.get())), ModItems.SWORD_ATTACK_DAMAGE, 1e-9, "記録の無い剣の攻撃力は P1 と同じ");
        T.check(Gear.slotOf(new ItemStack(ModItems.RING.get())) == GearSlot.RING && Gear.slotOf(new ItemStack(ModItems.WOLF_FANG.get())) == null, "装備の枠の判定");

        RandomSource rnd = RandomSource.create(12345L);
        for (GearRarity rarity : GearRarity.values()) {
            for (int k = 0; k < 200; k++) {
                GearData g = GearGen.roll(d, 10, rarity, rnd);
                T.check(g.level() == 10 && g.rarity() == rarity && g.durability() == GearData.MAX_DURABILITY, "個体: " + g);
                T.between(g.bonus(), 0, Baseline.rarityBonusMax(d, rarity) + 1e-6, rarity.getSerializedName() + " の上がり幅");
                for (float roll : g.rolls()) T.between(roll, -d.growth().rollRange() - 1e-6, d.growth().rollRange() + 1e-6, "個体差");
                int n = d.growth().affix().lineCount(rarity);
                long good = g.affixes().stream().filter(x -> !x.negative()).count();   // 良い行の数(マイナスは別。2026-11-16)
                T.check(good >= n && good <= (n == 0 ? 0 : n + 1), rarity.getSerializedName() + " の行の数: " + g.affixes());
                T.check(g.affixes().stream().map(GearData.Affix::type).distinct().count() == g.affixes().size(), "同じ種類の行が重なった: " + g);
            }
        }
        GearData plain = Gear.data(GearGen.plain(ModItems.ARMOR.get(), 6));
        T.check(plain.level() == 6 && plain.rarity() == GearRarity.NORMAL && plain.bonus() == 0F && plain.affixes().isEmpty() && plain.roll(GearData.Main.HP) == 0F, "店と初期の品は個体差なし: " + plain);
        // 落とし物: 確率 0 なら出ない、ボスは必ず出て、敵のレベルの装備
        T.check(GearGen.drop(d, MobRole.MINION, 5, ClassDefs.KNIGHT, 0.0, rnd).isEmpty(), "倍率 0 で落とした");
        ItemStack loot = GearGen.drop(d, MobRole.BOSS, 9, ClassDefs.KNIGHT, 1.0, rnd);
        T.check(Gear.isGear(loot) && Gear.data(loot).level() == 9, "ボスの落とし物: " + loot);
        int rare = 0, n = 4000;
        for (int k = 0; k < n; k++) if (GearGen.rollRarity(d, rnd).ordinal() >= GearRarity.RARE.ordinal()) rare++;
        T.between(rare / (double) n, 0.08, 0.16, "レア以上の割合(重み 12%)");
        helper.succeed();
    }

    /**
     * 合格条件の式の側: Lv1 → 10 で、同じレベルのノーマルの装備一式へ替え、標準の振り方をすれば、想定のプレイヤー(敵の数値の元)と同じ体力・攻撃力・呪文の強さになる。
     * レベルの足りない装備は効かない。装飾品は Curios の枠(指輪 2・首飾り 1・腕輪 1)。
     */
    @GameTest(template = "empty")
    public static void gearSetReachesBaselineEachLevel(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        BaselineData.Stats st = d.growth().stats();
        for (String classId : List.of(ClassDefs.KNIGHT, ClassDefs.MAGE)) {
            ServerPlayer player = T.fakePlayer(helper, "gear-" + classId);
            Progression.set(player, PlayerRpg.NEW);
            player.getInventory().clearContent();
            Progression.assignClass(player, classId);
            ClassDef c = ClassDefs.of(classId);
            var curios = CuriosApi.getCuriosInventory(player).orElse(null);
            T.check(curios != null, "Curios の枠が無い");
            T.check(slots(curios, "ring") == 2 && slots(curios, "necklace") == 1 && slots(curios, "bracelet") == 1,
                    "装飾品の枠の数: 指輪 " + slots(curios, "ring") + " 首飾り " + slots(curios, "necklace") + " 腕輪 " + slots(curios, "bracelet"));
            Item weapon = classId.equals(ClassDefs.MAGE) ? ModItems.STAFF.get() : ModItems.SWORD.get();
            double base = ((WeaponItem) weapon).baseAttack();
            for (int lv = 1; lv <= 10; lv++) {
                Progression.resetStats(player, false);
                Progression.setLevel(player, lv);
                wear(player, curios, weapon, lv);
                Stat main = classId.equals(ClassDefs.MAGE) ? Stat.INTELLECT : Stat.STRENGTH;
                int points = Baseline.standardMainPoints(d, lv);
                if (points > 0) T.check(Progression.allocate(player, main, points), "Lv" + lv + " 標準の振り方ができない");
                Progression.applyStats(player, false);
                T.near(player.getMaxHealth(), Baseline.playerHp(d, lv) * c.hpScale(), 1e-3, classId + " Lv" + lv + " の最大体力");
                double want = Baseline.playerDps(d, lv) / Baseline.playerDps(d, 1);
                // 能力値には、アイテム自体の補正(Lv1 の値。持っている間はバニラが足す)を除いた分が付く
                double str = main == Stat.STRENGTH ? st.strAttack() * points : 0;
                double attackWithItem = player.getAttributeValue(Attributes.ATTACK_DAMAGE) + base * (1 + str);
                if (main == Stat.STRENGTH) T.near(attackWithItem / (Baseline.HAND_ATTACK + base), want, 1e-6, classId + " Lv" + lv + " の攻撃力の伸び");
                else T.near(player.getAttributeValue(AttributeRegistry.SPELL_POWER), want * Baseline.SPELL_SHARE, 1e-6, classId + " Lv" + lv + " の呪文の強さの伸び");   // 土台は SPELL_SHARE(2026-11-25)
                double mana = (c.mana() + Baseline.gearManaTotal(d, lv)) * (1 + (main == Stat.INTELLECT ? st.intMana() * points : 0));
                T.near(player.getAttributeValue(AttributeRegistry.MAX_MANA), mana, 1e-3, classId + " Lv" + lv + " の最大マナ");
            }
            // レベルの足りない装備は効かない(武器はアイテム自体の攻撃力も打ち消して素手と同じ)
            Progression.resetStats(player, false);
            Progression.setLevel(player, 3);
            Progression.applyStats(player, false);
            T.near(player.getMaxHealth(), d.growth().bodyHp() * c.hpScale(), 1e-3, classId + ": レベルの足りない装備の体力が付いた");
            T.near(player.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(Progression.ATTACK_ID).amount(), -base, 1e-6, classId + ": レベルの足りない武器はアイテム自体の攻撃力を打ち消す");
            // 追加効果の行: 筋力の行は筋力の点に足され、体力の行は最大体力に足される
            Progression.setLevel(player, 10);
            ItemStack chest = GearGen.plain(ModItems.ARMOR.get(), 10);
            chest.set(ModDataComponents.GEAR, GearData.of(10, GearRarity.RARE, 0F, List.of(), List.of(new GearData.Affix(AffixType.STRENGTH, 0F), new GearData.Affix(AffixType.MAX_HP, 0F)), GearData.MAX_DURABILITY));
            player.setItemSlot(EquipmentSlot.CHEST, chest);
            Progression.applyStats(player, false);
            double rare = d.growth().affix().rarityMultOf(GearRarity.RARE);   // 良い行のレア度の倍率(2026-11-22)
            T.near(Progression.statTotal(player, Stat.STRENGTH), Baseline.affixStat(d, 10, 0) * rare, 1e-6, classId + ": 筋力の行");
            T.near(player.getMaxHealth(), (Baseline.playerHp(d, 10) + Baseline.affixHp(d, 10, 0) * rare) * c.hpScale(), 1e-3, classId + ": 体力の行");
        }
        helper.succeed();
    }

    private static int slots(top.theillusivec4.curios.api.type.capability.ICuriosItemHandler curios, String id) {
        var h = curios.getCurios().get(id);
        return h == null ? 0 : h.getSlots();
    }

    /** 同じレベルのノーマルの装備一式を着ける(武器は利き手、防具は防具枠、装飾品は Curios の枠)。 */
    private static void wear(ServerPlayer player, top.theillusivec4.curios.api.type.capability.ICuriosItemHandler curios, Item weapon, int level) {
        player.setItemInHand(InteractionHand.MAIN_HAND, GearGen.plain(weapon, level));
        player.setItemSlot(EquipmentSlot.HEAD, GearGen.plain(ModItems.HELM.get(), level));
        player.setItemSlot(EquipmentSlot.CHEST, GearGen.plain(ModItems.ARMOR.get(), level));
        player.setItemSlot(EquipmentSlot.LEGS, GearGen.plain(ModItems.GREAVES.get(), level));
        player.setItemSlot(EquipmentSlot.FEET, GearGen.plain(ModItems.BOOTS.get(), level));
        curios.getCurios().get("ring").getStacks().setStackInSlot(0, GearGen.plain(ModItems.RING.get(), level));
        curios.getCurios().get("ring").getStacks().setStackInSlot(1, GearGen.plain(ModItems.RING.get(), level));
        curios.getCurios().get("necklace").getStacks().setStackInSlot(0, GearGen.plain(ModItems.NECKLACE.get(), level));
        curios.getCurios().get("bracelet").getStacks().setStackInSlot(0, GearGen.plain(ModItems.BRACELET.get(), level));
    }

    /** クラスの定義が JSON から読めて、初期の武器が登録済みのアイテム。 */
    @GameTest(template = "empty")
    public static void classDefsLoad(GameTestHelper helper) {
        T.check(ClassDefs.LOADER.filesFound() >= 2, "クラスの JSON が読めていない: " + ClassDefs.LOADER.filesFound());
        T.check(ClassDefs.exists(ClassDefs.KNIGHT) && ClassDefs.exists(ClassDefs.MAGE), "剣士と魔導士が無い");
        T.check(!ClassDefs.exists("") && !ClassDefs.exists("no_such") && !ClassDefs.exists("Bad Name"), "無いクラスがあることになっている");
        T.check(ClassDefs.of(ClassDefs.KNIGHT).weapon().equals(Mmmo.id("sword")) && ClassDefs.of(ClassDefs.MAGE).weapon().equals(Mmmo.id("staff")), "初期の武器");
        T.check(ClassDefs.of("no_such") == ClassDef.NONE, "無いクラスは NONE");
        helper.succeed();
    }

    /** 記録が能力値に反映される: 最大体力・最大マナ・クリティカル。レベルでは能力値が伸びない。クラスを選ぶと武器と初期の防具を渡す(2 回目は渡さない)。 */
    @GameTest(template = "empty")
    public static void statsFollowLevelAndClass(GameTestHelper helper) {
        ServerPlayer player = T.fakePlayer(helper, "stats");
        {
            T.check(Progression.get(player).equals(PlayerRpg.NEW), "新規の記録: " + Progression.get(player));
            Progression.applyStats(player, false);
            BaselineData d = Baseline.data();
            double starterHp = d.growth().bodyHp() + Baseline.gearHpTotal(d, 1) * 0.8;
            T.near(player.getMaxHealth(), d.growth().bodyHp(), 1e-3, "Lv1・装備なしの最大体力は素の体");
            T.near(player.getHealth(), player.getMaxHealth(), 1e-3, "新規は満タンのまま");
            T.near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE), 1e-6, "Lv1 の攻撃力は等倍");

            T.check(!Progression.assignClass(player, "no_such"), "無いクラスを選べた");
            T.check(Progression.assignClass(player, ClassDefs.MAGE), "魔導士を選べない");
            ClassDef mage = ClassDefs.of(ClassDefs.MAGE);
            T.near(player.getMaxHealth(), starterHp * mage.hpScale(), 1e-3, "魔導士 Lv1・初期の防具の最大体力");
            T.check(player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.HELM.get()) && player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.ARMOR.get())
                    && player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.GREAVES.get()) && player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.BOOTS.get()), "初期の防具を着けていない");
            T.near(player.getAttributeValue(AttributeRegistry.MAX_MANA), mage.mana(), 1e-3, "魔導士 Lv1 の最大マナ");
            T.near(player.getAttributeValue(ModAttributes.CRIT_CHANCE), mage.critChance(), 1e-6, "クリティカル率");
            T.near(player.getAttributeValue(ModAttributes.CRIT_DAMAGE), mage.critDamage(), 1e-6, "クリティカル倍率");
            T.check(player.getInventory().countItem(ModItems.STAFF.get()) == 1, "杖を受け取っていない");
            Progression.assignClass(player, ClassDefs.MAGE);
            T.check(player.getInventory().countItem(ModItems.STAFF.get()) == 1, "杖を 2 本受け取った");
            T.check(player.getInventory().countItem(ModItems.HELM.get()) == 1, "防具を 2 回受け取った(着けている分を含めて 1 つ)");

            player.setHealth(1F);
            int ups = Progression.addExp(player, Baseline.expToNext(1) + Baseline.expToNext(2));
            T.check(ups == 2 && Progression.get(player).level() == 3 && Progression.get(player).exp() == 0, "2 レベル上がる: " + Progression.get(player));
            T.near(player.getMaxHealth(), starterHp * mage.hpScale(), 1e-3, "レベルでは最大体力が伸びない");
            T.near(player.getHealth(), player.getMaxHealth(), 1e-3, "レベルアップで全回復");
            T.near(player.getAttributeValue(AttributeRegistry.MAX_MANA), mage.mana(), 1e-3, "レベルでは最大マナが伸びない");
            T.near(player.getAttributeValue(Attributes.ATTACK_DAMAGE), player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE), 1e-6, "レベルでは攻撃力が伸びない");

            Progression.applyStats(player, false);
            Progression.applyStats(player, false);
            T.near(player.getMaxHealth(), starterHp * mage.hpScale(), 1e-3, "何度反映しても重ならない");

            Progression.addExp(player, 5);
            long lost = Progression.applyDeathPenalty(player);
            T.check(lost == 0 && Progression.get(player).level() == 3 && Progression.get(player).exp() == 5, "死亡で経験値を失わない: 失った " + lost + " → " + Progression.get(player));
            T.check(helper.getLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY), "keepInventory が有効になっていない");
        }
        helper.succeed();
    }

    /** 他の MOD(Essential)が決まりを外しても、倒れる前に持ち物を失わない決まりへ戻る(2026-12-23)。 */
    @GameTest(template = "empty")
    public static void keepInventoryRestoredOnDeath(GameTestHelper helper) {
        var player = T.fakePlayer(helper, "keep_inv");
        var server = helper.getLevel().getServer();
        server.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(false, server);
        com.mmmo.playerclass.ProgressionEvents.onDying(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(player, helper.getLevel().damageSources().generic()));
        T.check(server.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY), "倒れる前に keepInventory が戻っていない");
        helper.succeed();
    }

    /** クリティカル: 確率 1 なら魔力弾の傷が倍率どおりに増え、確率 0 なら増えない。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "progression_crit")
    public static void critMultipliesDamage(GameTestHelper helper) {
        float[] dealt = new float[2];
        for (int i = 0; i < 2; i++) {
            int n = i;
            Vec3 at = helper.absoluteVec(new Vec3(3.5 + i * 6, 2, 3.5));
            ServerPlayer player = T.fakePlayer(helper, "crit" + i);
            player.moveTo(at.x, at.y, at.z, 0F, 0F);
            Progression.assignClass(player, ClassDefs.MAGE);
            player.getAttribute(ModAttributes.CRIT_CHANCE).addOrUpdateTransientModifier(
                    new AttributeModifier(Mmmo.id("test_crit"), i == 1 ? 1.0 : -1.0, AttributeModifier.Operation.ADD_VALUE));
            IronGolem target = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F + i * 6, 2F, 8.5F);
            target.setNoGravity(true);
            float full = target.getHealth();
            helper.runAfterDelay(3, () -> {
                player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.position().add(0, target.getBbHeight() * 0.6, 0));
                T.check(MagicBolt.shoot(player, HitGrade.LIGHT, 1F) != null, "弾が出ない");
            });
            helper.onEachTick(() -> dealt[n] = full - target.getHealth());
        }
        helper.succeedWhen(() -> {
            if (dealt[0] <= 0 || dealt[1] <= 0) throw new GameTestAssertException("まだ両方当たっていない: " + dealt[0] + " / " + dealt[1]);
            double crit = ClassDefs.of(ClassDefs.MAGE).critDamage();
            T.near(dealt[1], dealt[0] * crit, 0.05, "クリティカルの傷(通常 " + dealt[0] + " × " + crit + ")");
        });
    }

    /** 空腹の仕組みは止めてある: 減らしても、走って消耗しても、満腹度は最大・隠し満腹度と消耗は 0 に戻る。 */
    @GameTest(template = "empty")
    public static void hungerIsOff(GameTestHelper helper) {
        ServerPlayer player = T.fakePlayer(helper, "hunger");
        player.getFoodData().setFoodLevel(3);
        player.getFoodData().setSaturation(4F);
        player.causeFoodExhaustion(3F);
        com.mmmo.playerclass.NoHunger.apply(player);
        T.check(player.getFoodData().getFoodLevel() == com.mmmo.playerclass.NoHunger.FULL, "満腹度: " + player.getFoodData().getFoodLevel());
        T.near(player.getFoodData().getSaturationLevel(), 0, 1e-6, "隠し満腹度");
        T.near(player.getFoodData().getExhaustionLevel(), 0, 1e-6, "消耗");
        helper.succeed();
    }

    /** 防具の見た目(2026-11-13): レア度で 革・鎖・鉄・ダイヤ・ネザライトの体の絵。革の飾りの層は革の時だけ。着けてもバニラの守りの値は増えない。 */
    @GameTest(template = "empty")
    public static void armorBorrowsVanillaLooks(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        net.minecraft.world.item.ArmorMaterial mat = com.mmmo.core.registry.ModArmorMaterials.GEAR.get();
        T.check(mat.layers().size() == 2, "層が 2 枚でない");
        for (GearRarity r : GearRarity.values()) {
            ItemStack helm = GearGen.create(d, ModItems.HELM.get(), 1, r, RandomSource.create(1));
            com.mmmo.loot.GearArmorItem item = (com.mmmo.loot.GearArmorItem) helm.getItem();
            String look = com.mmmo.loot.GearArmorItem.LOOKS[Math.min(r.ordinal(), com.mmmo.loot.GearArmorItem.LOOKS.length - 1)];
            String base = item.getArmorTexture(helm, null, EquipmentSlot.HEAD, mat.layers().get(0), false).toString();
            String top = item.getArmorTexture(helm, null, EquipmentSlot.HEAD, mat.layers().get(1), false).toString();
            T.check(base.equals("minecraft:textures/models/armor/" + look + "_layer_1.png"), r + ": " + base);
            T.check(top.equals(r == GearRarity.NORMAL ? "minecraft:textures/models/armor/leather_layer_1_overlay.png" : base), r + " の上の層: " + top);
        }
        ItemStack legs = GearGen.plain(ModItems.GREAVES.get(), 1);
        String inner = ((com.mmmo.loot.GearArmorItem) legs.getItem()).getArmorTexture(legs, null, EquipmentSlot.LEGS, mat.layers().get(0), true).toString();
        T.check(inner.equals("minecraft:textures/models/armor/leather_layer_2.png"), "脚の絵: " + inner);
        ServerPlayer p = T.fakePlayer(helper, "armor_looks");
        double armor = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
        for (net.minecraft.world.item.Item it : List.<net.minecraft.world.item.Item>of(ModItems.HELM.get(), ModItems.ARMOR.get(), ModItems.GREAVES.get(), ModItems.BOOTS.get())) {
            ItemStack s = GearGen.plain(it, 1);
            p.setItemSlot(((com.mmmo.loot.GearArmorItem) it).getEquipmentSlot(), s);
            s.forEachModifier(((com.mmmo.loot.GearArmorItem) it).getEquipmentSlot(), (attr, mod) -> T.check(false, "防具が能力値の補正を持つ: " + attr));
        }
        T.near(p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR), armor, 1e-9, "バニラの守りの値が増えた");
        helper.succeed();
    }

    /** ギルドの受付リナに「上級職について」の頁と、試練の報告の頁が全職ぶんある(tools/gen_story.py で書き直しても消えない)。 */
    @GameTest(template = "empty")
    public static void rinaOffersJobTrials(GameTestHelper helper) {
        com.mmmo.npc.Dialogue d = com.mmmo.npc.Dialogues.of("rina");
        T.check(d != null && d.nodes().containsKey("job_menu"), "リナに上級職の頁が無い");
        T.check(d.nodes().get("idle").choices().stream().anyMatch(c -> c.next().orElse("").equals("job_menu")), "リナの最初の頁から上級職へ行けない");
        for (net.minecraft.resources.ResourceLocation id : com.mmmo.playerclass.JobDefs.LOADER.all().keySet()) {
            String job = id.getPath();
            // 決まった依頼で就く職(傀儡子 = 依頼「願いの欠片」。試練の依頼は無く、その依頼を終えていると「就く」が出る)
            if (!("trial_" + job).equals(com.mmmo.playerclass.JobDefs.of(job).trial())) {
                String quest = com.mmmo.playerclass.JobDefs.of(job).trial();
                T.check(d.nodes().get("job_menu").choices().stream().anyMatch(c -> c.when().contains("quest_done:" + quest) && c.actions().contains("job:" + job)), job + " に就く選択肢が無い");
                continue;
            }
            T.check(d.nodes().containsKey("job_done_" + job), job + " の試練の報告の頁が無い");
            T.check(d.entries().stream().anyMatch(e -> e.when().contains("quest_ready:trial_" + job)), job + " の試練を報告できない");
        }
        helper.succeed();
    }
}
