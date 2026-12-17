package com.mmmo.gametest;

import com.mmmo.skill.Marks;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;

import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillOwners;
import com.mmmo.skill.Tricks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 新しいアクティブスキル(依頼者の指示 2026-11-16): 共通 10 と専用 2 つずつが動く。専用はほかのクラスで半分。身代わり・受け流し・吸血・処刑・地割れ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TrickGameTests {

    private static ServerPlayer player(GameTestHelper helper, String name, String cls) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, cls);
        Progression.setLevel(p, 10);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        return p;
    }

    private static Zombie zombie(GameTestHelper helper, double x, double z) {
        return helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(x, 2, z));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void everyTrickRuns(GameTestHelper helper) {
        ServerPlayer p = player(helper, "trick_all", ClassDefs.WARRIOR);
        int common = 0, owned = 0;
        for (String id : Tricks.ALL) {
            SkillDef def = SkillDefs.of(id);
            T.check(def != null && Tricks.EFFECT.equals(def.effect()) && id.equals(def.spell()), id + " の定義");
            if (SkillOwners.owners(id).isEmpty()) common++;
            else owned++;
            Zombie z = zombie(helper, 2.5, 4.5);
            p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
            p.setYRot(0F);
            Tricks.cast(helper.getLevel(), p, def, HitGrade.HEAVY);
            Tricks.onBoltHit(helper.getLevel(), p, def, z, z.position());
            z.discard();
        }
        T.check(common == 9 && owned == 13, "共通 " + common + "・専用 " + owned);   // 散らし射ちが弓の専用へ(2026-11-25。12 → 13)
          // 雷の印は 2026-11-24 に呪文へ(共通 10 → 9)
        for (String cls : java.util.List.of("warrior", "knight", "mage", "archer", "assassin"))
            T.check(ClassDefs.of(cls).exclusive().size() == (cls.equals("archer") ? 4 : cls.equals("assassin") ? 3 : cls.equals("mage") ? 15 : 2) && ClassDefs.of(cls).exclusive().stream().allMatch(s -> SkillOwners.full(cls, "", s)), cls + " の専用");   // 魔法使い: 2026-11-24 に ISB の呪文 7 と氷柱を足して 15
        T.check(!SkillOwners.full("mage", "", "shield_charge") && SkillOwners.full("knight", "paladin", "shield_charge"), "専用の持ち主");
        // 本で覚えられる(専用はほかのクラスも覚えられ、半分で使う)
        T.check(Progression.learn(p, "meteor") == Progression.Learn.OK && Progression.learn(p, "time_slow") == Progression.Learn.OK, "本で覚えられない");
        helper.runAfterDelay(80, helper::succeed);
    }

    /** 暗殺者の影走り = 敵の背後へ跳んで斬る、戦士の貫き突き = 通った線の上の敵を全部、弓の矢 = 落ちる・尾とエフェクトなし(依頼者の指示 2026-11-16)。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void classSkillsAndArrows(GameTestHelper helper) {
        ServerPlayer a = player(helper, "trick_assassin", ClassDefs.ASSASSIN);
        Zombie t = zombie(helper, 2.5, 6.5);
        t.setYRot(180F);
        t.setYBodyRot(180F);
        Tricks.cast(helper.getLevel(), a, SkillDefs.of("shadow_step"), HitGrade.HEAVY);
        T.check(a.getZ() > t.getZ() && t.getHealth() < t.getMaxHealth(), "影走りが背後へ跳ばない: " + a.position() + " / " + t.position());
        t.discard();
        ServerPlayer w = player(helper, "trick_warrior", ClassDefs.WARRIOR);
        w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
        w.setYRot(0F);
        Zombie near = zombie(helper, 2.5, 2.5), far = zombie(helper, 2.6, 7.0), side = zombie(helper, 6.5, 3.5);
        Tricks.cast(helper.getLevel(), w, SkillDefs.of("spear_pierce"), HitGrade.HEAVY);
        T.check(near.getHealth() < near.getMaxHealth() && far.getHealth() < far.getMaxHealth() && side.getHealth() == side.getMaxHealth(), "貫き突きの線");
        // 矢: 弓を持って撃つと落ち、魔力弾は落ちない
        ServerPlayer b = player(helper, "trick_archer", ClassDefs.ARCHER);
        b.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Mmmo.id("bow"))));
        b.setXRot(0F);
        com.mmmo.combat.shot.MagicBolt arrow = com.mmmo.combat.shot.MagicBolt.shoot(b, HitGrade.LIGHT, 1F);
        b.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        com.mmmo.combat.shot.MagicBolt bolt = com.mmmo.combat.shot.MagicBolt.shoot(b, HitGrade.LIGHT, 1F);
        T.check(arrow != null && arrow.arrow() && bolt != null && !bolt.arrow(), "矢の印");
        double y0 = arrow.getDeltaMovement().y, b0 = bolt.getDeltaMovement().y;
        helper.runAfterDelay(5, () -> {
            T.check(arrow.isRemoved() || arrow.getDeltaMovement().y < y0 - 0.05, "矢が落ちない");
            T.check(bolt.isRemoved() || Math.abs(bolt.getDeltaMovement().y - b0) < 1e-6, "魔力弾が落ちた");
            helper.succeed();
        });
    }

    /** 暗殺者の裂け目刺し(依頼者の指示 2026-11-19): 4 ブロック以内の敵 1 体(見ている向きに近い敵)だけ、背後の裂け目から刺す。傷は刃が刺さる時刻(RIFT_STRIKE_DELAY 後)。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void riftStrikeFromBehind(GameTestHelper helper) {
        ServerPlayer p = player(helper, "trick_rift", ClassDefs.ASSASSIN);
        Zombie front = zombie(helper, 2.5, 5.5), side = zombie(helper, 5.5, 2.5), far = zombie(helper, 2.5, 7.8);
        int n = Tricks.cast(helper.getLevel(), p, SkillDefs.of("rift_strike"), HitGrade.HEAVY);
        T.check(n == 1, "刺した数: " + n);
        T.check(front.getLastHurtByMob() != p, "刃が刺さる前に傷が入った");
        helper.runAfterDelay(Tricks.RIFT_STRIKE_DELAY + 2, () -> {
            // 日に当たったゾンビは燃えるので、傷の量でなく「誰に傷付けられたか」で見る
            T.check(front.getLastHurtByMob() == p, "前の敵に当たらない");
            T.check(side.getLastHurtByMob() != p, "2 体目にも当たった");
            T.check(far.getLastHurtByMob() != p, "4 ブロックより遠い敵に当たった");
            helper.succeed();
        });
    }

    /**
     * 裂け目刺しは背後攻撃が確定(依頼者の指示 2026-11-19): 敵が自分の方を向いていても、背後のパッシブ「背撃の極意」(+50%)が効く。
     * 会心で揺れないよう、会心の無い戦士で、会心率を 0 にして比べる。日に焼けないハスクを使う。
     */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void riftStrikeAlwaysBehind(GameTestHelper helper) {
        ServerPlayer p = player(helper, "trick_rift_back", ClassDefs.WARRIOR);
        var crit = p.getAttribute(com.mmmo.core.registry.ModAttributes.CRIT_CHANCE);
        var critDamage = p.getAttribute(com.mmmo.core.registry.ModAttributes.CRIT_DAMAGE);   // 会心の上乗せ(背後など)でも倍率が変わらないように(2026-11-20)
        if (crit != null) crit.setBaseValue(0);
        // 能力値を付け直しても消えない補正で会心率を 0 に(付け直しで基の値が戻り、たまに会心で倍率が揺れていた: 2026-11-21)
        if (crit != null) crit.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(com.mmmo.Mmmo.id("test_no_crit"), -1.0,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        p.setData(com.mmmo.core.registry.ModAttachments.PASSIVES, com.mmmo.passive.PassiveLog.NEW);
        // 能力値を先に揃える(パッシブを付けると能力値を計算し直すので、1 回目と 2 回目の攻撃力を同じにする)
        Progression.applyStats(p, false);
        net.minecraft.world.entity.monster.Husk h = helper.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(2.5, 2, 5.5));
        // ハスクは自分(-Z の方)を向く = 前から刺す形
        h.setYRot(180F);
        h.setYHeadRot(180F);
        h.yBodyRot = 180F;
        T.check(com.mmmo.playerclass.Mastery.facing(p, h) > com.mmmo.playerclass.Mastery.BEHIND_DOT, "ハスクが背を向けている");
        T.check(com.mmmo.skill.SkillEffects.asBehind(() -> com.mmmo.playerclass.Mastery.facing(p, h) < com.mmmo.playerclass.Mastery.BEHIND_DOT), "確定の最中に背後にならない");
        float[] dmg = new float[2];
        if (critDamage != null) critDamage.setBaseValue(1.0);
        Tricks.cast(helper.getLevel(), p, SkillDefs.of("rift_strike"), HitGrade.HEAVY);
        helper.runAfterDelay(Tricks.RIFT_STRIKE_DELAY + 2, () -> {
            dmg[0] = h.getMaxHealth() - h.getHealth();
            h.setHealth(h.getMaxHealth());
            h.invulnerableTime = 0;
            com.mmmo.passive.Passives.learn(p, "normal_100");
            T.check(com.mmmo.passive.Passives.toggle(p, "normal_100", true) == com.mmmo.passive.Passives.Result.OK, "背撃の極意が付かない");
            if (critDamage != null) critDamage.setBaseValue(1.0);
            if (crit != null) crit.setBaseValue(0);   // パッシブを付けると能力値を計算し直し、会心率が戻るので 0 に戻す(2026-11-20: 会心で倍率が揺れていた)
            Tricks.cast(helper.getLevel(), p, SkillDefs.of("rift_strike"), HitGrade.HEAVY);
        });
        helper.runAfterDelay(2 * (Tricks.RIFT_STRIKE_DELAY + 2) + 2, () -> {
            dmg[1] = h.getMaxHealth() - h.getHealth();
            p.setData(com.mmmo.core.registry.ModAttachments.PASSIVES, com.mmmo.passive.PassiveLog.NEW);
            T.check(dmg[0] > 0, "刺さらない");
            // 背撃の極意 +50% はスキルの倍率と足す(2026-11-25 の足し算): (S + 0.5) ÷ S
            float s = SkillDefs.of("rift_strike").scale();
            T.near(dmg[1] / dmg[0], (s + 0.5) / s, 0.05, "背撃の極意の倍率(前から刺しても背後の扱い) " + dmg[0] + " → " + dmg[1]);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void trickTags(GameTestHelper helper) {
        ServerPlayer p = player(helper, "trick_tags", ClassDefs.ASSASSIN);
        // 処刑: 体力 3 割以下は倍
        Zombie a = zombie(helper, 2.5, 4.0);
        Tricks.cast(helper.getLevel(), p, SkillDefs.of("execute"), HitGrade.HEAVY);
        float full = a.getMaxHealth() - a.getHealth();
        Zombie b = zombie(helper, 2.5, 4.0);
        a.discard();
        b.setHealth(b.getMaxHealth() * 0.29F);
        float before = b.getHealth();
        Tricks.cast(helper.getLevel(), p, SkillDefs.of("execute"), HitGrade.HEAVY);
        T.check(full > 0 && (b.isDeadOrDying() || before - b.getHealth() > full * 1.2F), "処刑が倍にならない: " + full + " / " + (before - b.getHealth()));
        // 地割れ: 前の線の上だけ
        Zombie on = zombie(helper, 2.5, 7.5), off = zombie(helper, 6.5, 4.5);
        Tricks.cast(helper.getLevel(), p, SkillDefs.of("ground_fissure"), HitGrade.HEAVY);
        T.check(on.getHealth() < on.getMaxHealth() && off.getHealth() == off.getMaxHealth(), "地割れの線");
        // 身代わり: 1 回だけ傷を受けない
        Zombie s = zombie(helper, 0.5, 0.5), hitter = zombie(helper, 0.5, 2.0);
        Marks.tag(s, Tricks.SUBSTITUTE, s.getUUID(), 100, 1F);
        s.hurt(s.damageSources().mobAttack(hitter), 4F);
        T.check(s.getHealth() == s.getMaxHealth() && Marks.get(s, Tricks.SUBSTITUTE) == null, "身代わりが受けない");
        // 受け流し: 傷を受けず相手へ返す
        Zombie r = zombie(helper, 5.5, 0.5), foe = zombie(helper, 5.5, 2.0);
        Marks.tag(r, Tricks.COUNTER, r.getUUID(), 100, 2.5F);
        r.hurt(r.damageSources().mobAttack(foe), 4F);
        T.check(r.getHealth() == r.getMaxHealth() && foe.getHealth() < foe.getMaxHealth(), "受け流しが返さない");
        // 吸血: 与えた傷の一部が戻る
        Zombie v = zombie(helper, 0.5, 5.5), prey = zombie(helper, 0.5, 6.5);
        v.setHealth(5F);
        Marks.tag(v, Tricks.VAMP, v.getUUID(), 100, 0.5F);
        prey.hurt(prey.damageSources().mobAttack(v), 6F);
        T.check(v.getHealth() > 5F, "吸血で戻らない: " + v.getHealth());
        helper.succeed();
    }
}
