package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.ClassTraits;
import com.mmmo.playerclass.JobTraits;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestLog;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import com.mmmo.combat.hit.HitGrade;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 基本クラスと上級職の固有パッシブ、直した上級職のスキル(依頼者の決定 2026-11-17)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class JobTraitGameTests {

    static ServerPlayer player(GameTestHelper helper, String name, String cls, String job) {
        ServerPlayer p = T.fakePlayer(helper, name);
        Progression.assignClass(p, cls);
        Progression.setLevel(p, 30);
        p.setData(ModAttachments.QUESTS, QuestLog.NEW.with("trial_" + job, new QuestLog.Entry(QuestLog.DONE, List.of())));
        if (!job.isEmpty()) T.check(Progression.setJob(p, job) == com.mmmo.playerclass.JobDef.Problem.NONE, job + " に就けない");
        p.setPos(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setHealth(p.getMaxHealth());
        return p;
    }

    static void reset(ServerPlayer... ps) {
        for (ServerPlayer p : ps) {
            Progression.setJob(p, "");
            p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        }
    }

    static void party(ServerPlayer a, ServerPlayer b) {
        long now = a.serverLevel().getGameTime();
        com.mmmo.party.Parties.TEST_PLAYERS.put(a.getUUID(), a);
        com.mmmo.party.Parties.TEST_PLAYERS.put(b.getUUID(), b);
        com.mmmo.party.Parties.BOOK.invite(a.getUUID(), b.getUUID(), now);
        com.mmmo.party.Parties.BOOK.accept(b.getUUID(), a.getUUID(), now);
    }

    static void unparty(ServerPlayer... ps) {
        for (ServerPlayer p : ps) {
            com.mmmo.party.Parties.BOOK.leave(p.getUUID());
            com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
        }
    }

    static LivingEntity mob(GameTestHelper helper, net.minecraft.world.entity.EntityType<? extends com.mmmo.mob.MmmoMob> type, double x, double z) {
        com.mmmo.mob.MmmoMob m = helper.spawnWithNoFreeWill(type, (float) x, 2F, (float) z);
        return m;
    }

    /** 基本クラス: 戦士 +15%・暗殺者 雑魚 0.8 / 精鋭 1.3・騎士の軽減とガード後・魔導士のマナ回復の重なり。 */
    @GameTest(template = "empty")
    public static void classTraits(GameTestHelper helper) {
        LivingEntity minion = mob(helper, ModEntityTypes.GOBLIN.get(), 4.5, 4.5);
        LivingEntity elite = mob(helper, ModEntityTypes.GOBLIN_WARLORD.get(), 6.5, 6.5);
        ServerPlayer w = player(helper, "trait_warrior", ClassDefs.WARRIOR, "");
        T.near(ClassTraits.outgoing(w, minion), 1 + ClassTraits.WARRIOR_BONUS, 1e-6, "戦士の与ダメ");
        ServerPlayer a = player(helper, "trait_assassin", ClassDefs.ASSASSIN, "");
        T.near(ClassTraits.outgoing(a, minion), ClassTraits.ASSASSIN_MINION, 1e-6, "暗殺者の雑魚");
        T.near(ClassTraits.outgoing(a, elite), ClassTraits.ASSASSIN_STRONG, 1e-6, "暗殺者の精鋭");
        T.check(com.mmmo.playerclass.ClassDefs.of(ClassDefs.ARCHER).critChance() - com.mmmo.playerclass.ClassDefs.of(ClassDefs.WARRIOR).critChance() >= 0.05 - 1e-6
                && com.mmmo.playerclass.ClassDefs.of(ClassDefs.ASSASSIN).critChance() - com.mmmo.playerclass.ClassDefs.of(ClassDefs.KNIGHT).critChance() >= 0.05 - 1e-6, "弓手・暗殺者の基礎クリティカル");
        ServerPlayer k = player(helper, "trait_knight", ClassDefs.KNIGHT, "");
        T.check(ClassTraits.guardScale(k, true) < 1F && ClassTraits.guardScale(k, false) == 1F && ClassTraits.guardScale(w, true) == 1F, "騎士のガードのマナ");
        T.near(ClassTraits.incoming(k, 10F), 10 * (1 - ClassTraits.KNIGHT_CUT), 1e-4, "騎士の軽減");
        T.near(ClassTraits.incoming(w, 10F), 10, 1e-4, "戦士は軽減しない");
        T.check(ClassTraits.counter(k) == 0, "ガードしていないのに反撃");
        ClassTraits.onGuard(k, true);
        T.near(ClassTraits.counter(k), ClassTraits.KNIGHT_PARRY_BONUS, 1e-6, "パリィの後の攻撃");
        T.near(ClassTraits.outgoing(k, minion), 1 + ClassTraits.KNIGHT_PARRY_BONUS, 1e-6, "パリィの後の与ダメ");
        ServerPlayer m = player(helper, "trait_mage", ClassDefs.MAGE, "");
        double base = m.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MANA_REGEN);
        ClassTraits.onSkill(m);
        ClassTraits.onSkill(m);
        T.check(ClassTraits.regenStacks(m) == 2, "魔導士の重なり: " + ClassTraits.regenStacks(m));
        // 補正は足し算(2026-11-25): 元 × (1 + 魔導士の +20% + 重なり 2 × 100%)
        double raw = base / (1 + com.mmmo.playerclass.Progression.MAGE_MANA_REGEN);
        T.near(m.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MANA_REGEN), raw * (1 + com.mmmo.playerclass.Progression.MAGE_MANA_REGEN + 2 * ClassTraits.MAGE_REGEN_STEP), 1e-6, "魔導士のマナ回復の重なり");
        helper.runAfterDelay(ClassTraits.MAGE_TICKS + 10, () -> {
            ClassTraits.expire(m);   // テスト用のプレイヤーは tick しない
            T.check(ClassTraits.regenStacks(m) == 0, "魔導士の重なりが切れない");
            T.near(m.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MANA_REGEN), base, 1e-6, "魔導士のマナ回復が戻らない");
            minion.discard();
            elite.discard();
            helper.succeed();
        });
    }

    /** 上級職: 竜槍士の空中・重槍兵の段・城塞騎士の肩代わり・狩人の印・狙撃手の距離・影刃のクリティカル・毒術師の重なり。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void jobTraits(GameTestHelper helper) {
        LivingEntity minion = mob(helper, ModEntityTypes.GOBLIN.get(), 4.5, 4.5);
        LivingEntity elite = mob(helper, ModEntityTypes.GOBLIN_WARLORD.get(), 8.5, 8.5);
        ServerPlayer d = player(helper, "trait_dragoon", ClassDefs.WARRIOR, "dragoon");
        d.setOnGround(false);
        T.check(JobTraits.outgoing(d, minion) >= 1 + JobTraits.DRAGOON_BONUS - 1e-6, "竜槍士の空中");
        d.setOnGround(true);
        ServerPlayer l = player(helper, "trait_lancer", ClassDefs.WARRIOR, "heavy_lancer");
        for (int i = 0; i < JobTraits.LANCER_MAX + 2; i++) JobTraits.onHurt(l);
        T.check(JobTraits.lancerStacks(l) == JobTraits.LANCER_MAX, "重槍兵の段: " + JobTraits.lancerStacks(l));
        T.check(JobTraits.noStun(l) && !JobTraits.noStun(d), "重槍兵の怯み");
        {   // 双剣士: 重ねごとに与える傷 +2%(2026-12-08)
            ServerPlayer db = player(helper, "trait_dual", ClassDefs.KNIGHT, "dual_blade");
            for (int i = 0; i < 3; i++) { minion.invulnerableTime = 0; minion.hurt(db.damageSources().playerAttack(db), 0.5F); }
            int st = JobTraits.dualStacks(db);
            T.check(st >= 1 && JobTraits.outgoing(db, minion) >= 1 + JobTraits.DUAL_POWER_STEP * st - 1e-6, "双剣士の重ねの傷: " + st + " / " + JobTraits.outgoing(db, minion));
        }
        T.check(Math.abs(JobTraits.outgoing(l, minion) - (1 + JobTraits.LANCER_STEP * JobTraits.LANCER_MAX)) < 1e-6 && JobTraits.LANCER_STEP * JobTraits.LANCER_MAX >= 0.6 - 1e-9, "重槍兵の最大 +60%");   // 2026-12-08
        T.check(JobTraits.cooldownScale(l, "lancer_charge") == 1, "必殺の前から待ちが無い");
        JobTraits.lancerUltimate(l, 100);
        T.check(JobTraits.cooldownScale(l, "lancer_charge") == 0 && JobTraits.cooldownScale(l, "lancer_brace") == 0 && JobTraits.cooldownScale(l, "spear_pierce") == 0
                && JobTraits.cooldownScale(l, "war_cry") == 1, "重槍兵の必殺の待ち");
        // 狩人(2026-11-25: 罠の名手へ置き換え)は NewJobGameTests.hunterTraps
        // 狙撃手: 遠いほど(5 ブロックごと +10%、最大 +50%)
        ServerPlayer s = player(helper, "trait_sniper", ClassDefs.ARCHER, "sniper");
        s.setPos(minion.position().add(0, 0, 11));
        T.near(JobTraits.outgoing(s, minion), 1 + 2 * JobTraits.SNIPER_STEP, 1e-6, "狙撃手 11 ブロック");
        s.setPos(minion.position().add(0, 0, 60));
        T.near(JobTraits.outgoing(s, minion), 1 + JobTraits.SNIPER_MAX, 1e-6, "狙撃手の上限");
        // 影刃: 精鋭へのクリティカル率 +30%(背後でも同じ。雑魚は 0)
        ServerPlayer sb = player(helper, "trait_shadow", ClassDefs.ASSASSIN, "shadow_blade");
        sb.setPos(elite.position().add(elite.getLookAngle().scale(2)));
        T.near(JobTraits.critBonus(sb, elite), JobTraits.SHADOW_STRONG_CRIT, 1e-6, "影刃の精鋭(正面)");
        sb.setPos(elite.position().subtract(elite.getLookAngle().scale(2)));
        T.near(JobTraits.critBonus(sb, elite), JobTraits.SHADOW_STRONG_CRIT, 1e-6, "影刃の背後");
        T.near(JobTraits.critBonus(sb, minion), 0, 1e-6, "影刃の雑魚");
        // 毒術師: 毒が重なる
        ServerPlayer v = player(helper, "trait_venom", ClassDefs.ASSASSIN, "venomancer");
        var poison = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.POISON.get());
        T.check(JobTraits.poisonAmp(v, minion, poison) == 0, "毒の 1 段目");
        minion.addEffect(new MobEffectInstance(ModEffects.POISON, 100, 0));
        T.check(JobTraits.poisonAmp(v, minion, poison) == 1 && JobTraits.poisonAmp(d, minion, poison) == 0, "毒の重なり");
        minion.addEffect(new MobEffectInstance(ModEffects.POISON, 100, 4));
        T.check(JobTraits.poisonAmp(v, minion, poison) == JobTraits.VENOM_MAX_AMP, "毒の上限");
        reset(d, l, s, sb, v);
        minion.discard();
        elite.discard();
        helper.succeed();
    }

    /** 城塞騎士の肩代わりと、賢者・聖騎士の回復(一番弱っている仲間)。 */
    @GameTest(template = "empty")
    public static void bastionAndHealers(GameTestHelper helper) {
        ServerPlayer b = player(helper, "trait_bastion", ClassDefs.KNIGHT, "bastion");
        ServerPlayer ally = player(helper, "trait_ally", ClassDefs.WARRIOR, "");
        party(b, ally);
        T.check(com.mmmo.party.Parties.online(b).contains(ally), "仲間にならない");
        T.check(JobTraits.bastionFor(ally) == b && JobTraits.bastionFor(b) == null, "肩代わりする城塞騎士");
        T.near(JobTraits.shareToBastion(ally, 10F), 10 * (1 - JobTraits.BASTION_SHARE), 1e-4, "仲間の傷が減らない");
        // 賢者の癒しの光: 一番弱っている仲間
        ServerPlayer sage = player(helper, "trait_sage", ClassDefs.MAGE, "sage");
        unparty(b, ally);
        party(sage, ally);
        ally.setHealth(ally.getMaxHealth() * 0.3F);
        sage.setHealth(sage.getMaxHealth() * 0.9F);
        float before = ally.getHealth();
        T.check(SkillEffects.apply(sage, SkillDefs.of("sage_light"), HitGrade.LIGHT) == 1, "癒しの光が使えない");
        T.check(ally.getHealth() > before, "一番弱っている仲間が治らない");
        T.near(ally.getHealth() - before, ally.getMaxHealth() * 0.3 * JobTraits.SAGE_SCALE, 0.5, "賢者の回復 +50%");
        unparty(sage, ally);
        reset(b, ally, sage);
        helper.succeed();
    }

    /** 直したスキル: 鉄の構えは守りを纏って突進、散らし射ちは後ろへ跳ぶ、罠は踏んだ敵を止める。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void reworkedSkills(GameTestHelper helper) {
        ServerPlayer l = player(helper, "skill_lancer", ClassDefs.WARRIOR, "heavy_lancer");
        l.setYRot(0);
        Vec3 from = l.position();
        T.check(SkillEffects.apply(l, SkillDefs.of("lancer_brace"), HitGrade.HEAVY) >= 1, "鉄の構えが出ない");
        T.check(l.hasEffect(ModEffects.BULWARK) && l.position().distanceTo(from) > 3, "鉄の構え: 守り " + l.hasEffect(ModEffects.BULWARK) + "・動き " + l.position().distanceTo(from));
        ServerPlayer h = player(helper, "skill_hunter", ClassDefs.ARCHER, "hunter");
        h.setYRot(0);
        h.setDeltaMovement(Vec3.ZERO);
        com.mmmo.skill.SkillRunner.start(h, SkillDefs.of("hunter_volley"));   // 宙返り撃ち(2026-11-20): 跳ぶのは動きの始まり
        Vec3 f = SkillEffects.facing(h);
        T.check(h.getDeltaMovement().dot(f) < 0, "散らし射ちで後ろへ跳ばない");
        h.setDeltaMovement(Vec3.ZERO);
        // 罠: 置いた所へ敵を置くと止まる
        h.setPos(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        h.setYRot(0);
        SkillEffects.apply(h, SkillDefs.of("hunter_trap"), HitGrade.LIGHT);
        Vec3 at = h.position().add(SkillEffects.facing(h).scale(SkillDefs.of("hunter_trap").forward()));
        com.mmmo.mob.MmmoMob g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), helper.relativeVec(at));
        helper.runAfterDelay(20, () -> {
            T.check(g.getHealth() < g.getMaxHealth(), "罠が働かない(踏んだ敵に傷が無い)");
            g.discard();
            reset(l, h);
            helper.succeed();
        });
    }

    /** 毒術師: 毒塗り(しばらく通常攻撃で毒を重ねる)と毒爆(毒をはじけさせて消す)。 */
    @GameTest(template = "empty")
    public static void venomSkills(GameTestHelper helper) {
        ServerPlayer v = player(helper, "skill_venom", ClassDefs.ASSASSIN, "venomancer");
        T.check(!JobTraits.coated(v), "最初から毒塗り");
        T.check(SkillEffects.apply(v, SkillDefs.of("venom_cloud"), HitGrade.LIGHT) == 1 && JobTraits.coated(v), "毒塗りにならない");
        v.setYRot(0);
        Vec3 front = v.position().add(SkillEffects.facing(v).scale(2.5));
        com.mmmo.mob.MmmoMob g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), helper.relativeVec(front));
        // 毒爆の会心で倒れると疫病を確かめられない(テストが揺れた)。体力を大きくしておく
        g.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100000);
        g.setHealth(100000);
        g.addEffect(new MobEffectInstance(ModEffects.POISON, 100, 2));
        float hp = g.getHealth();
        T.check(SkillEffects.apply(v, SkillDefs.of("venom_needles"), HitGrade.HEAVY) == 1, "毒爆が当たらない");
        T.check(g.getHealth() < hp && !g.hasEffect(ModEffects.POISON), "毒爆: 傷 " + (hp - g.getHealth()) + "・毒 " + g.hasEffect(ModEffects.POISON));
        // 毒の無い敵には効かない
        T.check(SkillEffects.apply(v, SkillDefs.of("venom_needles"), HitGrade.HEAVY) == 0, "毒の無い敵に毒爆");
        // 疫病: 周りの毒の敵の毒を 5 段・5 秒に
        g.addEffect(new MobEffectInstance(ModEffects.POISON, 20, 0));
        SkillEffects.apply(v, SkillDefs.of("venom_ultimate"), HitGrade.ULTIMATE);
        T.check(g.hasEffect(ModEffects.POISON) && g.getEffect(ModEffects.POISON).getAmplifier() == JobTraits.VENOM_MAX_AMP && g.getEffect(ModEffects.POISON).getDuration() > 80, "疫病で毒が 5 段にならない(生きている: " + g.isAlive() + ")");
        // 毒の無い敵にも毒を付けて 5 段に(2026-11-26)
        g.removeEffect(ModEffects.POISON);
        SkillEffects.apply(v, SkillDefs.of("venom_ultimate"), HitGrade.ULTIMATE);
        T.check(g.hasEffect(ModEffects.POISON) && g.getEffect(ModEffects.POISON).getAmplifier() == JobTraits.VENOM_MAX_AMP, "疫病が毒の無い敵に毒を付けない");
        g.discard();
        reset(v);
        helper.succeed();
    }
}
