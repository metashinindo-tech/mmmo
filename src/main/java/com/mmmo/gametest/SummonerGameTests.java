package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.Goblin;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.JobDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.summon.FloatingSummon;
import com.mmmo.skill.summon.Necromancy;
import com.mmmo.skill.summon.SummonKind;
import com.mmmo.skill.summon.SummonWolf;
import com.mmmo.skill.summon.Summons;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 召喚士(2026-11-22): 武器なしのクラス(攻撃力はレベルで決まる・手が空でスキル)、呼ぶ・時間を延ばす・号令・一斉突撃・盾の肩代わり、
 * 死霊術師: 亡骸を起こす・起こした者はプレイヤーを傷つけない・報酬を出さない・爆ぜ。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SummonerGameTests {

    private static ServerPlayer summoner(GameTestHelper helper, String name) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        Summons.clear(p);
        Necromancy.clear(p);
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.SUMMONER);
        Progression.setLevel(p, 30);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        p.setHealth(p.getMaxHealth());
        return p;
    }

    private static Goblin goblin(GameTestHelper helper, double x, double z) {
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), (float) x, 2F, (float) z);
        g.setMobLevel(30);
        g.setHealth(g.getMaxHealth());
        return g;
    }

    @GameTest(template = "empty", batch = "summoner", timeoutTicks = 100)
    public static void summonerClass(GameTestHelper helper) {
        ServerPlayer p = summoner(helper, "summoner_class");
        // 初めの武器は杖。召喚士の武器は杖だけ(依頼者の決定 2026-12-09。前は 5 種の武器が全部)
        T.check(p.getInventory().hasAnyMatching(s -> s.is(com.mmmo.core.registry.ModItems.STAFF.get())), "杖を渡さない");
        T.check(new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.STAFF.get()).is(SkillRunner.classWeaponTag(ClassDefs.SUMMONER)), "杖が召喚士の武器でない");
        for (var w : List.of(com.mmmo.core.registry.ModItems.SWORD, com.mmmo.core.registry.ModItems.SPEAR, com.mmmo.core.registry.ModItems.DAGGER, com.mmmo.core.registry.ModItems.BOW))
            T.check(!new net.minecraft.world.item.ItemStack(w.get()).is(SkillRunner.classWeaponTag(ClassDefs.SUMMONER)), w.getId() + " が召喚士の武器のまま");
        // 呼んだ物の強さは持っている武器の攻撃力
        p.getInventory().clearContent();
        float bare = Summons.damage(p, SummonKind.BEAST);
        // 偽のプレイヤーは持ち替えで能力値が変わらないので、武器の攻撃力の分を直に足して見る
        var atk = p.getAttribute(Attributes.ATTACK_DAMAGE);
        var mod = new net.minecraft.world.entity.ai.attributes.AttributeModifier(Mmmo.id("test_weapon"), 20, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
        atk.addTransientModifier(mod);
        float armed = Summons.damage(p, SummonKind.BEAST);
        atk.removeModifier(mod.id());
        T.check(Math.abs(armed - bare - 20 * SummonKind.BEAST.damage * Summons.TRAIT) < 1e-3, "武器で呼んだ物が強くならない: " + bare + " → " + armed);
        helper.succeed();
        T.check(ClassDefs.of(ClassDefs.SUMMONER).skills().equals(List.of("summon_beast", "summon_crystal")) && "summon_charge".equals(ClassDefs.of(ClassDefs.SUMMONER).ultimate()), "クラスのスキル");
        T.check(SkillDefs.of("summon_beast") != null && Summons.EFFECT.equals(SkillDefs.of("summon_beast").effect()), "スキルの定義");
        // 死霊術師は召喚士の上級職
        JobDef necro = JobDefs.of(Necromancy.JOB);
        T.check(necro != null && ClassDefs.SUMMONER.equals(necro.base()) && "trial_necromancer".equals(necro.trial()), "死霊術師の定義");
    }

    @GameTest(template = "empty", batch = "summoner", timeoutTicks = 200)
    public static void summonerCallOrderCharge(GameTestHelper helper) {
        ServerPlayer p = summoner(helper, "summoner_call");
        // 呼んでいない時の号令は光の弾
        int bolts = helper.getLevel().getEntitiesOfClass(MagicBolt.class, p.getBoundingBox().inflate(8)).size();
        T.check(Summons.order(p), "号令で弾が出ない");
        T.check(helper.getLevel().getEntitiesOfClass(MagicBolt.class, p.getBoundingBox().inflate(8)).size() == bolts + 1, "弾が出ない");
        // 呼ぶ: 獣 1・結晶 2。もう一度呼んでも増えない(時間が延びる)
        Summons.call(p, SummonKind.BEAST);
        Summons.call(p, SummonKind.CRYSTAL);
        Summons.call(p, SummonKind.CRYSTAL);
        T.check(Summons.count(p, SummonKind.BEAST) == 1 && Summons.count(p, SummonKind.CRYSTAL) == 2 && Summons.present(p).size() == 3, "呼んだ数: " + Summons.present(p).size());
        T.check(Summons.present(p).stream().anyMatch(e -> e instanceof SummonWolf) && Summons.present(p).stream().anyMatch(e -> e instanceof FloatingSummon), "呼んだ物の種類");
        // 持ち主は呼んだ物を傷つけない
        Entity wolf = Summons.present(p).stream().filter(e -> e instanceof SummonWolf).findFirst().orElseThrow();
        float hp = ((LivingEntity) wolf).getHealth();
        wolf.hurt(p.damageSources().playerAttack(p), 5F);
        T.check(((LivingEntity) wolf).getHealth() == hp, "持ち主の傷が通った");
        // 号令: 見ている先の敵を狙う
        Goblin g = goblin(helper, 2.5, 8.5);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, g.position().add(0, 0.8, 0));
        helper.runAfterDelay(11, () -> {
            T.check(Summons.order(p) && Summons.orderTarget(p) == g, "号令の狙い");
            // 一斉突撃: 呼んだ物が狙いへ飛び込み、周りの敵へ傷
            float before = g.getHealth();
            T.check(Summons.charge(p, SkillDefs.of("summon_charge")) == 3, "一斉突撃の数");
            T.check(g.getHealth() < before, "一斉突撃の傷が無い");
            // 盾: 近くの盾が傷を肩代わり
            Summons.call(p, SummonKind.SHIELD);
            FloatingSummon shield = (FloatingSummon) Summons.present(p).stream().filter(e -> e instanceof FloatingSummon f && f.kind() == SummonKind.SHIELD).findFirst().orElseThrow();
            shield.teleportTo(p.getX(), p.getY() + 1, p.getZ());
            float shp = shield.getHealth();
            float left = Summons.cover(p, 3F);   // 偽のプレイヤーは傷を受けないので、肩代わりの計算を直に見る
            T.check(left == 0F && shield.getHealth() < shp, "盾が肩代わりしない: 残り " + left + " / " + shp + " → " + shield.getHealth());
            // 召喚士でなくなると片づく
            Progression.assignClass(p, ClassDefs.KNIGHT);
            Summons.tick(p);
            T.check(Summons.present(p).isEmpty(), "クラスを変えても残る");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "summoner", timeoutTicks = 200)
    public static void necromancerRaiseAndBurst(GameTestHelper helper) {
        ServerPlayer p = summoner(helper, "necromancer");
        T.check(Progression.setJob(p, Necromancy.JOB, true) == JobDef.Problem.NONE && Necromancy.necromancer(p), "死霊術師に就けない");
        // 亡骸が無ければ起こせない
        T.check(Necromancy.check(p, SkillDefs.of("necro_raise")) == SkillRunner.Result.NO_TARGET, "亡骸なしで起こせる");
        // 近くでゴブリンが倒れると亡骸が残る
        Goblin dead = goblin(helper, 4.5, 4.5);
        dead.hurt(p.damageSources().playerAttack(p), 100000F);
        T.check(!dead.isAlive() && Necromancy.corpsesNear(p, Necromancy.RANGE) >= 1, "亡骸が残らない");
        T.check(Necromancy.raise(p, Necromancy.RANGE, Necromancy.MAX, 1.0, false) == 1 && Necromancy.army(p).size() == 1, "起こせない");
        LivingEntity raised = Necromancy.army(p).get(0);
        T.check(Necromancy.raised(raised) && raised instanceof com.mmmo.mob.MmmoMob m && m.summoned(), "起こした者の印");
        // 起こした者はプレイヤーから傷つかない(プレイヤーを傷つけない決まりは同じ所。偽のプレイヤーは傷を受けないので見ない)
        float rhp = raised.getHealth();
        raised.hurt(p.damageSources().playerAttack(p), 5F);
        T.check(raised.getHealth() == rhp, "プレイヤーが起こした者を傷つけた");
        // 起こした者は敵を打つ(持ち主の手柄)
        Goblin foe = goblin(helper, 5.5, 5.5);
        float fhp = foe.getHealth();
        foe.invulnerableTime = 0;
        foe.hurt(helper.getLevel().damageSources().mobAttack(raised), 3F);
        T.check(foe.getHealth() < fhp && foe.getLastHurtByMob() == raised, "起こした者の傷が通らない");
        // 起こした者の技(範囲の技を含む)が当たる相手: 敵には当たり、人には当たらない(2026-12-09 の修正。前は敵どうしの決まりで敵に当たらなかった)
        var rm = (com.mmmo.mob.MmmoMob) raised;
        T.check(com.mmmo.mob.ai.Moves.foe(rm, foe) && !com.mmmo.mob.ai.Moves.foe(rm, p), "起こした者の技が当たる相手");
        T.check(com.mmmo.mob.ai.Moves.foes(rm, foe.position(), 2.0).contains(foe), "起こした者の範囲の技が敵に当たらない");
        // 死霊の爆ぜ: 起こした者が消え、周りの敵へ傷
        raised.teleportTo(foe.getX(), foe.getY(), foe.getZ());
        float before = foe.getHealth();
        T.check(Necromancy.burst(p, SkillDefs.of("necro_burst")) == 1 && Necromancy.army(p).isEmpty(), "爆ぜない");
        T.check(foe.getHealth() < before, "爆ぜの傷が無い");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "summoner", timeoutTicks = 100)
    public static void elementalistSpirits(GameTestHelper helper) {
        ServerPlayer p = summoner(helper, "elementalist");
        JobDef job = JobDefs.of(Summons.ELEMENTALIST);
        T.check(job != null && ClassDefs.SUMMONER.equals(job.base()) && "trial_elementalist".equals(job.trial()) && job.skills().equals(List.of("spirit_call", "spirit_shift", "spirit_shield")), "精霊使いの定義");
        T.check(Progression.setJob(p, Summons.ELEMENTALIST, true) == JobDef.Problem.NONE, "精霊使いに就けない");
        // 精霊を 2 つ呼ぶ。属性は 火 → 水 → 風 → 地 → 火 と巡り、出ている精霊の色も変わる
        Summons.call(p, SummonKind.SPIRIT);
        T.check(Summons.count(p, SummonKind.SPIRIT) == 2, "精霊の数");
        T.check(Summons.element(p) == com.mmmo.combat.element.Element.FIRE, "初めの属性");
        T.check(Summons.shift(p) == com.mmmo.combat.element.Element.WATER, "水へ巡らない");
        T.check(Summons.present(p).stream().allMatch(e -> e instanceof FloatingSummon f && f.color() == com.mmmo.combat.element.Element.WATER.color), "精霊の色が変わらない");
        Summons.shift(p);
        Summons.shift(p);
        T.check(Summons.shift(p) == com.mmmo.combat.element.Element.FIRE, "火へ戻らない");
        // 火の当たり: 傷と火傷
        Goblin g = goblin(helper, 4.5, 4.5);
        float before = g.getHealth();
        T.check(Summons.elementHit(helper.getLevel(), p, p, g, 5F, com.mmmo.combat.element.Element.FIRE), "当たらない");
        T.check(g.getHealth() < before && g.hasEffect(com.mmmo.core.registry.ModEffects.BURN), "火の当たりで火傷しない");
        // 四大の嵐: 狙いの周りの敵へ傷
        float b2 = g.getHealth();
        T.check(Summons.storm(p, SkillDefs.of("spirit_storm")) >= 1 && g.getHealth() < b2, "四大の嵐の傷が無い");
        Summons.clear(p);
        helper.succeed();
    }

    /** 2026-11-23: 呼んだ物は攻撃のたびにマナ(最大マナの割合)。出ている時の呼ぶスキルは狙いの変更(マナ・待ちなし)。パッシブ(体力 0.8・マナ 0.9・傷 0.85)。 */
    @GameTest(template = "empty", batch = "summoner", timeoutTicks = 100)
    public static void summonerManaRetargetPassive(GameTestHelper helper) {
        ServerPlayer p = summoner(helper, "summoner_mana");
        com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);   // 呼んだ物が持ち主のマナを払えるように
        T.check(ClassDefs.of(ClassDefs.SUMMONER).hpScale() == Summons.PASSIVE_HP, "体力の倍");
        double mana = p.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
        Progression.assignClass(p, ClassDefs.MAGE);
        Progression.setLevel(p, 30);
        double mageMana = p.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
        Progression.assignClass(p, ClassDefs.SUMMONER);
        Progression.setLevel(p, 30);
        T.check(Math.abs(mana - mageMana * Summons.PASSIVE_MANA) < 1.5, "最大マナの倍: " + mana + " / " + mageMana);
        // 攻撃のたびにマナ。足りなければ噛まない
        Summons.call(p, SummonKind.BEAST);
        SummonWolf wolf = (SummonWolf) Summons.present(p).stream().filter(e -> e instanceof SummonWolf).findFirst().orElseThrow();
        Goblin g = goblin(helper, 2.5, 8.5);
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        magic.setMana(100F);
        float cost = Summons.attackMana(p, SummonKind.BEAST);
        T.check(cost > 0 && wolf.biteNow(g) && Math.abs(magic.getMana() - (100F - cost)) < 1e-3, "攻撃でマナが減らない: " + magic.getMana() + " / " + cost);
        magic.setMana(cost * 0.5F);
        float hp = g.getHealth();
        T.check(!wolf.biteNow(g) && g.getHealth() == hp, "マナが足りないのに噛んだ");
        // 出ている時の呼ぶスキル = 見ている先へ狙いを変える
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, g.position().add(0, 0.8, 0));
        T.check(Summons.retarget(p, SkillDefs.of("summon_beast")) && Summons.orderTarget(p) == g, "狙いを変えない");
        T.check(!Summons.retarget(p, SkillDefs.of("summon_crystal")), "出ていない種類で狙いを変えた");
        // 与える傷 × 0.85(呼んだ物の傷も)
        magic.setMana(1000F);
        hp = g.getHealth();
        float dmg = (float) wolf.getAttributeValue(Attributes.ATTACK_DAMAGE);
        g.invulnerableTime = 0;
        wolf.biteNow(g);
        T.check(hp - g.getHealth() <= dmg * Summons.PASSIVE_DAMAGE + 1e-2, "傷が減らない: " + (hp - g.getHealth()) + " / " + dmg);
        Summons.clear(p);
        com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
        helper.succeed();
    }
}
