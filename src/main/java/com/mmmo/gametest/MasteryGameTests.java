package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.desaria.DesariaData;
import com.mmmo.desaria.Desarias;
import com.mmmo.desaria.Form;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearIds;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobTraits;
import com.mmmo.playerclass.Mastery;
import com.mmmo.playerclass.Progression;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 職の極め(2026-11-16): 極め度・上限・欠点・共鳴・型・組み替え・候補・当てた時の増減。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MasteryGameTests {

    /** 純関数: 極め度は 4.5 行で 100%、上限 +25%(芽 +10%・鎧装 −5%)、欠点 −10%(最大マナ −15%・共鳴で半分・芽と鎧装は 0)。 */
    @GameTest(template = "empty")
    public static void masteryNumbers(GameTestHelper helper) {
        T.near(Mastery.degree(Mastery.FULL_LINES), 1, 1e-9, "4.5 行");
        T.near(Mastery.degree(9), 1, 1e-9, "上限で止まる");
        T.near(Mastery.degree(-1), 0, 1e-9, "負は 0");
        T.near(Mastery.bonus(1, false, null), 0.25, 1e-9, "上級職");
        T.near(Mastery.bonus(1, true, null), 0.10, 1e-9, "芽");
        T.near(Mastery.bonus(1, false, Form.ARMOR), 0.20, 1e-9, "鎧装");
        T.near(Mastery.penalty(Mastery.Drawback.GROUND, 1, false, false, null), 0.10, 1e-9, "欠点");
        T.near(Mastery.penalty(Mastery.Drawback.LOW_MANA, 1, false, false, null), 0.15, 1e-9, "最大マナ");
        T.near(Mastery.penalty(Mastery.Drawback.GROUND, 1, false, true, null), 0.05, 1e-9, "共鳴");
        T.near(Mastery.penalty(Mastery.Drawback.GROUND, 1, true, false, null), 0, 1e-9, "芽");
        T.near(Mastery.penalty(Mastery.Drawback.GROUND, 1, false, false, Form.ARMOR), 0, 1e-9, "鎧装");
        // 全職に既定がある
        for (String job : List.of("dragoon", "heavy_lancer", "shadow_blade", "venomancer", "sniper", "hunter", "archmage", "bastion", "paladin", "sage"))
            T.check(Mastery.base("", job) != null, "既定が無い: " + job);
        for (String c : List.of(ClassDefs.WARRIOR, ClassDefs.KNIGHT, ClassDefs.MAGE, ClassDefs.ARCHER, ClassDefs.ASSASSIN))
            T.check(Mastery.base(c, "") != null, "芽が無い: " + c);
        helper.succeed();
    }

    /** 組み替え: 後の物が勝つ・条件は当てた時の効果だけ・効果は同じ種類の間だけ。部品の JSON が全部ある。候補は 5 つ・別々・源/条件/効果/源 + を含む。 */
    @GameTest(template = "empty")
    public static void masteryRewrite(GameTestHelper helper) {
        Mastery.Spec shadow = Mastery.JOBS.get(JobTraits.SHADOW_BLADE);
        Mastery.Spec s = Mastery.rewrite(shadow, List.of("mastery_cond_far", "mastery_cond_air", "mastery_src_walk_speed", "mastery_eff_heal", "mastery_eff_leech"));
        T.check(s.cond() == Mastery.Cond.AIR && s.source() == Mastery.Source.WALK_SPEED && s.effect() == Mastery.Effect.LEECH, "組み替え: " + s);
        T.check(s.drawback() == Mastery.Drawback.GROUND, "欠点が条件に付いてこない: " + s.drawback());
        Mastery.Spec bastion = Mastery.rewrite(Mastery.JOBS.get(JobTraits.BASTION), List.of("mastery_cond_air", "mastery_eff_damage", "mastery_eff_heal"));
        T.check(bastion.effect() == Mastery.Effect.HEAL && bastion.drawback() == Mastery.Drawback.WEAK, "支え役の組み替え: " + bastion);
        T.check(Mastery.plusCount(List.of("mastery_plus_1", "mastery_plus_2", "mastery_plus_3", "mastery_plus_4")) == Mastery.PLUS_MAX, "源 + の上限");
        for (Mastery.Source v : Mastery.Source.values()) T.check(Desarias.part(Mastery.SRC + v.id) != null, "部品が無い: " + v.id);
        for (Mastery.Cond v : Mastery.Cond.values()) T.check(Desarias.part(Mastery.COND + v.id) != null, "部品が無い: " + v.id);
        for (Mastery.Effect v : Mastery.Effect.values()) T.check(Desarias.part(Mastery.EFF + v.id) != null, "部品が無い: " + v.id);
        for (int i = 1; i <= Mastery.PLUS_MAX; i++) T.check(Desarias.part(Mastery.PLUS + i) != null, "部品が無い: plus " + i);
        UUID id = UUID.fromString("00000000-0000-0000-0000-00000000abcd");
        List<String> opts = Mastery.options(shadow, DesariaData.NEW, id, 5);
        T.check(opts.size() == 5 && new HashSet<>(opts).size() == 5, "候補: " + opts);
        for (String head : List.of(Mastery.SRC, Mastery.COND, Mastery.EFF, Mastery.PLUS))
            T.check(opts.stream().anyMatch(o -> o.startsWith(head)), "候補に " + head + " が無い: " + opts);
        T.check(!opts.contains(Mastery.COND + "behind") && !opts.contains(Mastery.SRC + "dex"), "今と同じ物が出た: " + opts);
        T.check(opts.equals(Mastery.options(shadow, DesariaData.NEW, id, 5)), "同じ記録で候補が変わる");
        List<String> sup = Mastery.options(Mastery.JOBS.get(JobTraits.SAGE), DesariaData.NEW, id, 5);
        T.check(sup.stream().noneMatch(o -> o.startsWith(Mastery.COND)) && sup.stream().filter(o -> o.startsWith(Mastery.EFF)).allMatch(o -> o.equals(Mastery.EFF + "heal") || o.equals(Mastery.EFF + "thorns")), "支え役の候補: " + sup);
        helper.succeed();
    }

    /** 極めは止めてある(依頼者の指示 2026-12-08「きわめけして」): 影刃が技量を 4.5 行積んでも、極めは無く、背後も正面も増減 0、欠点も無い。 */
    @GameTest(template = "empty")
    public static void masteryOff(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "mastery_shadow");
        Progression.assignClass(p, ClassDefs.ASSASSIN);
        Progression.setLevel(p, 30);
        p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW.with("trial_shadow_blade", new com.mmmo.quest.QuestLog.Entry(com.mmmo.quest.QuestLog.DONE, List.of())));
        T.check(com.mmmo.playerclass.JobChange.take(p, "shadow_blade"), "影刃に就けない");
        Gear.Totals t = new Gear.Totals();
        t.ids[AffixType.DEXTERITY.ordinal()] = Mastery.FULL_LINES * Mastery.unit(Baseline.data(), AffixType.DEXTERITY, 30);
        GearIds.refresh(p, t);
        T.check(!Mastery.ON && Mastery.view(p) == null, "極めが残っている");
        Mastery.refresh(p);
        T.check(p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).getModifier(Mastery.DRAWBACK_ID) == null, "極めの欠点が残っている");
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        z.setNoAi(true);
        z.setYRot(0);
        z.setYHeadRot(0);
        Vec3 c = Vec3.atBottomCenterOf(at);
        p.setPos(c.x, c.y, c.z - 2);
        T.near(Mastery.outgoing(p, z, p.damageSources().playerAttack(p), 10F), 0, 1e-9, "背後");
        p.setPos(c.x, c.y, c.z + 2);
        T.near(Mastery.outgoing(p, z, p.damageSources().playerAttack(p), 10F), 0, 1e-9, "正面");
        GearIds.refresh(p, new Gear.Totals());
        Progression.setJob(p, "");
        p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW);
        helper.succeed();
    }
}
