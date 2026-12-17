package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.desaria.DesariaData;
import com.mmmo.desaria.Desarias;
import com.mmmo.desaria.morph.MorphKind;
import com.mmmo.desaria.morph.Morphs;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.JobSkills;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.SkillLoadout;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skillboard.BoardLog;
import com.mmmo.skillboard.Keystones;
import com.mmmo.skillboard.SkillBoard;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * デザリアを止めた(依頼者の決定 2026-12-08「やっぱ無しにしよう、武器の出現モーションは魔装士に流用して、変身はスキルにして、あとは残しといて」)。
 * 記録は残して効き目だけ止める・奥義は B・変身はスキルボードのゲームチェンジャー「獣の血」のスキル「獣化」・魔装の刃の出入りの裂け目。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DesariaOffGameTests {

    /** 止めている間: 保存の記録は消えず、効いているデザリアは空。書き換えも合図も受けない。B の枠は職の奥義。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "desaria_off")
    public static void desariaOffKeepsRecord(GameTestHelper helper) {
        T.check(!Desarias.ON, "デザリアが止まっていない");
        ServerPlayer p = T.fakePlayer(helper, "desaria_off");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        // 止めている間は「種が目覚めた」を知らせない(2026-12-09。入るたびに出ていた)
        Desarias.refresh(p);
        T.check(!Desarias.toldSeed(p), "止めているのに種の知らせが出た");
        DesariaData had = DesariaData.NEW.withWish("strike").withName("あかね");
        p.setData(ModAttachments.DESARIA, had);
        T.check(!Desarias.get(p).hatched() && Desarias.get(p).wish().isEmpty() && Desarias.get(p).name().isEmpty(), "止めているのにデザリアが効いている");
        Desarias.set(p, DesariaData.NEW.withName("けす"));
        Desarias.act(p, com.mmmo.desaria.DesariaActionPayload.NAME, 0, "けす");
        T.check(Desarias.stored(p).equals(had), "止めている間に記録が書き換わった");
        String ult = ClassDefs.of(ClassDefs.KNIGHT).ultimate();
        T.check(SkillRunner.slotSkill(p, Progression.get(p), SkillRunner.ULTIMATE_SLOT).equals(ult), "B の枠が奥義でない");
        helper.succeed();
    }

    /** 獣の血: 選んだ獣のスキル「獣化」を覚え(忘れられない)、枠で変身する。ほかの枠は獣の技、同じ枠で解ける。振り直すと忘れる。 */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "desaria_off")
    public static void beastKeystoneMorph(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "beast_blood");
        p.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 2, 6.5)));
        Progression.assignClass(p, ClassDefs.KNIGHT);
        ItemStack sword = new ItemStack(ModItems.SWORD.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, sword);
        sword.forEachModifier(EquipmentSlot.MAINHAND, (attr, mod) -> p.getAttribute(attr).addOrUpdateTransientModifier(mod));
        SkillRunner.clearCooldowns(p);
        String start = SkillBoard.board().start(ClassDefs.KNIGHT).id();
        String node = SkillBoard.board().nodes().stream().filter(n -> Keystones.BEAST.equals(n.value())).findFirst().orElseThrow().id();
        T.check(SkillBoard.board().node(node).ring() == 3, "獣の血が外の輪でない");
        p.setData(ModAttachments.SKILL_BOARD, new BoardLog(BoardLog.VERSION, List.of(start, node), 0, Map.of(), 0, MorphKind.APE.id));
        Progression.set(p, Progression.get(p).withLearned(Keystones.BEAST_SKILL));
        // 獣化を枠 2(番号 1)へ
        List<String> eq = new ArrayList<>(SkillLoadout.padded(Progression.get(p).equipped(), 4));
        Progression.set(p, Progression.get(p).withEquipped(SkillLoadout.equip(eq, 4, Keystones.BEAST_SKILL, 1)));
        T.check(Keystones.beast(p) == MorphKind.APE, "選んだ獣にならない");
        T.check(SkillLoadout.locked(p).contains(Keystones.BEAST_SKILL), "獣化を忘れられる");
        T.check(Keystones.BEAST_SKILL.equals(SkillRunner.slotSkill(p, Progression.get(p), 1)), "獣化が枠にない");
        MagicData.getPlayerMagicData(p).setMana((float) p.getAttributeValue(AttributeRegistry.MAX_MANA));
        T.check(SkillRunner.use(p, 1) == SkillRunner.Result.OK, "獣化が使えない");
        int hit = MotionTiming.get(SkillDefs.of(Keystones.BEAST_SKILL).motion()).hitStartTick() + 2;
        helper.runAfterDelay(hit, () -> {
            T.check(Morphs.skillActive(p) && Morphs.current(p) == MorphKind.APE, "変身しない");
            T.check(SkillRunner.use(p, 0) != SkillRunner.Result.NO_SKILL && SkillRunner.use(p, 3) != SkillRunner.Result.NO_SKILL, "ほかの枠が獣の技にならない");
            T.check(Morphs.moveLeft(p, 0) > 0 && Morphs.moveLeft(p, 2) > 0 && Morphs.moveLeft(p, 1) == 0, "獣化の枠の分を詰めていない");
            T.check(SkillRunner.use(p, 1) == SkillRunner.Result.OK && !Morphs.active(p), "同じ枠で解けない");
            SkillBoard.clear(p);
            T.check(!Progression.get(p).learned().contains(Keystones.BEAST_SKILL) && Keystones.beast(p) == null, "振り直しても獣化が残る");
            helper.succeed();
        });
    }

    /** 魔装の刃の出入り: 時間切れで解く時は裂け目へしまう(段は 0 に)。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "desaria_off")
    public static void magiRiftStow(GameTestHelper helper) {
        ServerPlayer m = JobTraitGameTests.player(helper, "magi_rift", ClassDefs.MAGE, "spellblade");
        var magic = MagicData.getPlayerMagicData(m);
        magic.setMana((float) m.getAttributeValue(AttributeRegistry.MAX_MANA));
        T.check(SkillEffects.apply(m, SkillDefs.of("magi_arm"), HitGrade.LIGHT) == 1 && JobSkills.armStage(m) == 1, "魔装化しない");
        JobSkills.disarm(m, true);
        T.check(JobSkills.armStage(m) == 0, "しまっても魔装が残る");
        helper.succeed();
    }
}
