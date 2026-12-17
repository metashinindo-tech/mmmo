package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.JobDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.puppet.Puppet;
import com.mmmo.skill.puppet.Puppets;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 傀儡子(依頼者の指示 2026-11-17。2026-11-22 に召喚士の上級職へ): 召喚士がレベル 30 と依頼「願いの欠片」で就ける。傀儡召喚(マナを全部使う・体力はマナの量・1 分で消える・
 * 残っている間は呼び直せない)、傀儡指令(攻撃 ⇄ 補助)、傀儡の行い(斬る・弾・挑発・回復・補助)、味方に当たらない決まり。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class PuppetGameTests {

    private static ServerPlayer player(GameTestHelper helper, String name, String classId) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        Puppets.clear(p);
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, classId);
        Progression.setLevel(p, 30);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        p.setHealth(p.getMaxHealth());
        return p;
    }

    /** 職の基準のマナ(割合 1)。 */
    private static float standard(ServerPlayer p) {
        var c = ClassDefs.of(Progression.get(p).classId());
        return c.mana() + c.manaPerLevel() * (Progression.get(p).level() - 1);
    }

    @GameTest(template = "empty")
    public static void puppeteerJob(GameTestHelper helper) {
        JobDef job = JobDefs.of("puppeteer");
        // 召喚士の上級職(人形使い。依頼者の決定 2026-11-22。前はどの基本職からでも就けるレアジョブ): レベル 30 + 依頼「願いの欠片」
        T.check(job != null && ClassDefs.SUMMONER.equals(job.base()) && job.advanceLevel() == 30 && "wish_shards".equals(job.trial()) && job.skills().equals(List.of("puppet_call", "puppet_mode", "puppet_repair")), "傀儡子の定義");
        ServerPlayer p = player(helper, "puppeteer_summoner", ClassDefs.SUMMONER);
        T.check(JobDef.problem(Progression.get(p), job, true) == JobDef.Problem.NONE, "召喚士から就けない");
        T.check(JobDef.problem(Progression.get(p), job, false) == JobDef.Problem.TRIAL, "依頼なしで就ける");
        T.check(Progression.setJob(p, "puppeteer", true) == JobDef.Problem.NONE && ClassDefs.SUMMONER.equals(Progression.get(p).classId()), "基本職が変わった");
        for (String c : new String[] {ClassDefs.KNIGHT, ClassDefs.ASSASSIN, "mage"})
            T.check(JobDef.problem(Progression.get(player(helper, "puppeteer_" + c, c)), job, true) == JobDef.Problem.WRONG_CLASS, c + " から就ける");
        // 就けるレベル
        ServerPlayer low = player(helper, "puppeteer_low", ClassDefs.SUMMONER);
        Progression.setLevel(low, job.advanceLevel() - 1);
        T.check(JobDef.problem(Progression.get(low), job, true) == JobDef.Problem.LOW_LEVEL, "レベルの条件");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void puppetCallAndMode(GameTestHelper helper) {
        ServerPlayer p = player(helper, "puppet_call", ClassDefs.KNIGHT);
        SkillDef call = SkillDefs.of("puppet_call"), mode = SkillDefs.of("puppet_mode");
        T.check(call != null && mode != null && Puppets.EFFECT.equals(call.effect()) && call.cooldown() == Puppet.LIFE, "スキルの定義(クールタイム = 1 分)");
        MagicData magic = MagicData.getPlayerMagicData(p);
        // マナが足りない・傀儡が居ない
        magic.setMana((float) (p.getAttributeValue(AttributeRegistry.MAX_MANA) * Puppets.MIN_MANA) - 1);
        T.check(Puppets.check(p, call) == SkillRunner.Result.NO_MANA && Puppets.check(p, mode) == SkillRunner.Result.NO_TARGET, "使えない時の判定");
        // 基準のマナの半分で呼ぶ: マナは 0、体力は満タンの半分
        float spent = standard(p) / 2;
        magic.setMana(spent);
        T.check(Puppets.check(p, call) == null, "呼べない");
        T.check(Puppets.cast(helper.getLevel(), p, call, HitGrade.LIGHT) == 2 && magic.getMana() == 0F, "呼ぶとマナを全部使う");
        List<Puppet> list = Puppets.present(p);
        T.check(list.size() == 2 && !list.get(0).mage() && list.get(1).mage(), "盾と術が 1 体ずつ");
        // 体力のもとは持ち主のレベルの基準の体力(2026-12-10)。レベルが上がれば基準の体力と同じだけ伸びる
        double base = com.mmmo.core.balance.Baseline.playerHp(Progression.get(p).level());
        T.near(Puppets.baseHp(p), base, 1e-6, "傀儡の体力のもと");
        T.near(list.get(0).getMaxHealth(), base * Puppets.GUARD_HP * 0.5, 1e-2, "盾の体力");
        T.near(list.get(1).getMaxHealth(), base * Puppets.MAGE_HP * 0.5, 1e-2, "術の体力");
        T.near(Puppets.health(p, false, standard(p) * 5), base * Puppets.GUARD_HP * Puppets.MAX_SHARE, 1e-2, "体力の上限");
        T.check(com.mmmo.core.balance.Baseline.playerHp(60) > com.mmmo.core.balance.Baseline.playerHp(30), "基準の体力がレベルで伸びない");
        T.check(list.get(0).owner() != null && p.getUUID().equals(list.get(0).owner()), "傀儡の持ち主が無い(画面に体力を出せない)");
        // 残っている間は呼び直せない。切替は攻撃 → 補助 → 攻撃
        magic.setMana(standard(p));
        T.check(Puppets.check(p, call) == SkillRunner.Result.BUSY && Puppets.check(p, mode) == null, "残っている間の判定");
        T.check(Puppets.mode(p) == Puppets.Mode.ATTACK, "初期は攻撃モード");
        Puppets.cast(helper.getLevel(), p, mode, HitGrade.LIGHT);
        T.check(Puppets.mode(p) == Puppets.Mode.SUPPORT, "補助モードへ");
        Puppets.cast(helper.getLevel(), p, mode, HitGrade.LIGHT);
        T.check(Puppets.mode(p) == Puppets.Mode.ATTACK, "攻撃モードへ");
        // プレイヤーは傀儡を傷つけない
        Puppet guard = list.get(0);
        guard.hurt(p.damageSources().playerAttack(p), 5F);
        T.near(guard.getHealth(), guard.getMaxHealth(), 1e-3, "持ち主の攻撃が傀儡に当たった");
        // 時間切れで消える(1 分。ここでは残りを縮める)
        T.check(guard.lifeLeft() <= Puppet.LIFE && guard.lifeLeft() > Puppet.LIFE - 20, "残りの時間");
        for (Puppet e : list) e.setLife(5);
        helper.runAfterDelay(15, () -> {
            T.check(Puppets.present(p).isEmpty() && guard.isRemoved(), "時間切れで消えない");
            T.check(Puppets.check(p, call) == null, "消えた後に呼び直せない");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void puppetActions(GameTestHelper helper) {
        ServerPlayer p = player(helper, "puppet_act", ClassDefs.KNIGHT);
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 5.5));
        List<Puppet> list = Puppets.call(helper.getLevel(), p, standard(p), 0xFFFFFF);
        Puppet guard = list.get(0), mage = list.get(1);
        // 斬る: 傷が入り、手柄は持ち主
        float before = z.getHealth();
        T.check(guard.strike(helper.getLevel(), p, z) && z.getHealth() < before, "斬りが当たらない");
        T.check(z.getKillCredit() == p, "倒した時の手柄が持ち主にならない");
        // 弾: 敵にだけ当たる
        MagicBolt b = mage.shoot(p, z);
        T.check(b != null && b.canHit(z) && !b.canHit(p) && !b.canHit(guard), "術の弾の当たる相手");
        // 挑発: 敵の狙いが盾の傀儡へ
        T.check(guard.taunt(helper.getLevel()) >= 1 && z.getTarget() == guard, "挑発");
        // 回復と補助
        p.setHealth(p.getMaxHealth() * 0.5F);
        mage.heal(helper.getLevel(), p);
        T.near(p.getHealth(), p.getMaxHealth() * (0.5 + Puppet.HEAL), 1e-2, "回復");
        T.check(mage.buff(helper.getLevel(), p) >= 2 && guard.hasEffect(ModEffects.FERVOR), "補助(高揚)");
        // 敵の攻撃は傀儡に当たる
        float hp = guard.getHealth();
        guard.invulnerableTime = 0;
        guard.hurt(z.damageSources().mobAttack(z), 2F);
        T.check(guard.getHealth() < hp, "敵の攻撃が傀儡に当たらない");
        Puppets.clear(p);
        T.check(guard.isRemoved() && mage.isRemoved(), "片付け");
        // 必殺技(傀儡化。2026-12-12): 傀儡が居なくても使える。20 秒、通常攻撃が傀儡の技(近い敵 = 斬撃。攻撃力の 150%)、倒れない
        SkillDef self = SkillDefs.of("puppet_burst");
        T.check(self != null && self.ultimate() && "puppet_burst".equals(JobDefs.of("puppeteer").ultimate()), "必殺技の定義");
        T.check(Puppets.present(p).isEmpty() && Puppets.check(p, self) == null, "傀儡なしで傀儡化できない");
        T.check(!Puppets.isSelf(p) && !Puppets.selfStrike(p, HitGrade.LIGHT), "傀儡化の前から通常攻撃が変わっている");
        T.check(Puppets.cast(helper.getLevel(), p, self, HitGrade.HEAVY) == 1 && Puppets.isSelf(p), "傀儡化しない");
        T.check(self.extra().duration() == 400 && Puppets.selfLeft(p) > 390, "傀儡化の長さ(20 秒)");
        T.near((float) self.scale(), 1.5F, 1e-4, "傀儡化の威力(攻撃力の 150%)");
        // 前の近い敵 → 斬撃(傷 = 攻撃力 × 1.5)
        z.setHealth(z.getMaxHealth());
        z.moveTo(p.getX(), p.getY(), p.getZ() + 2.0);
        p.setYRot(0F);
        z.invulnerableTime = 0;
        float zhp = z.getHealth();
        T.check(Puppets.selfStrike(p, HitGrade.LIGHT) && z.getHealth() < zhp, "傀儡化の斬撃が当たらない");
        // 前の近くに敵が居ない → 術の傀儡の呪文(唱えられなければ弾)。どちらでも通常攻撃は傀儡化の技になる
        z.moveTo(p.getX(), p.getY(), p.getZ() + 9.0);
        T.check(Puppets.selfStrike(p, HitGrade.LIGHT), "傀儡化の呪文が出ない");
        // 倒れない: 体力を尽きさせる傷は体力 1 で止まる。/kill のような傷は止めない
        p.setHealth(10F);
        T.near(Puppets.selfLethal(p, p.damageSources().generic(), 50F), 9F, 1e-4, "傀儡化の間に倒れる");
        T.check(Puppets.selfLethal(p, p.damageSources().generic(), 5F) < 0F, "倒れない傷まで止めた");
        T.check(Puppets.selfLethal(p, p.damageSources().genericKill(), 50F) < 0F, "/kill まで止めた");
        p.setHealth(p.getMaxHealth());
        // ゲージ: 傀儡子は 2 倍溜まる(2026-12-12: 3 倍から)
        SkillRunner.setGauge(p, 0F);
        SkillRunner.addGauge(p, 2F);
        float plain = SkillRunner.gauge(p);
        Progression.setJob(p, "puppeteer", true);
        SkillRunner.setGauge(p, 0F);
        SkillRunner.addGauge(p, 2F);
        T.near(SkillRunner.gauge(p), plain * Puppets.GAUGE_SCALE, 1e-4, "傀儡子のゲージの溜まり方");
        T.check(Puppets.GAUGE_SCALE == 2F, "傀儡子のゲージの倍率(200%)");
        helper.succeed();
    }

    /** 2026-11-23: 術の傀儡は Iron's Spells の呪文を唱え、傷は傀儡の攻撃力。傀儡が居る時の「出す」は狙いの変更。体力は 2 割増し。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void puppetSpellsAndRetarget(GameTestHelper helper) {
        ServerPlayer p = player(helper, "puppet_spell", ClassDefs.SUMMONER);
        T.check(Puppets.GUARD_HP == 1.8 && Puppets.MAGE_HP == 0.75, "傀儡の体力の倍");
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 8.5));
        List<Puppet> list = Puppets.call(helper.getLevel(), p, standard(p), 0xFFFFFF);
        Puppet mage = list.get(1);
        mage.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 4.5)));
        T.check(mage.cast(helper.getLevel(), p, z), "術の傀儡が呪文を唱えない");
        // 狙いの変更: 見ている先の敵へ
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.position().add(0, 0.8, 0));
        T.check(Puppets.retarget(p, com.mmmo.skill.SkillDefs.of("puppet_call")) && mage.getTarget() == z, "狙いを変えない");
        T.check(!Puppets.retarget(p, com.mmmo.skill.SkillDefs.of("puppet_mode")), "切替で狙いを変えた");
        Puppets.clear(p);
        T.check(!Puppets.retarget(p, com.mmmo.skill.SkillDefs.of("puppet_call")), "傀儡が居ないのに狙いを変えた");
        helper.succeed();
    }

    /** 2026-11-23: 毒術師は状態異常の敵への傷 +20%。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void venomancerAfflictedBonus(GameTestHelper helper) {
        ServerPlayer p = player(helper, "venom_bonus", ClassDefs.ASSASSIN);
        T.check(Progression.setJob(p, "venomancer", true) == JobDef.Problem.NONE, "毒術師に就けない");
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 5.5));
        double plain = com.mmmo.playerclass.JobTraits.outgoing(p, z);
        z.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mmmo.core.registry.ModEffects.BLEED, 100));
        double hit = com.mmmo.playerclass.JobTraits.outgoing(p, z);
        T.check(Math.abs(hit - plain - com.mmmo.playerclass.JobTraits.VENOM_AFFLICTED) < 1e-6, "状態異常の敵への傷: " + plain + " → " + hit);
        helper.succeed();
    }
}
