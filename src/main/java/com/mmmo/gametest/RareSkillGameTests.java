package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.RareSkills;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** レアのアクティブスキル(依頼者の指示 2026-11-17): 超加速・千里眼・時借・狂気・爆炎・爆裂・神託。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class RareSkillGameTests {

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.WARRIOR);
        Progression.setLevel(p, 20);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        return p;
    }

    private static Zombie zombie(GameTestHelper helper, double x, double z) {
        return helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(x, 2, z));
    }

    private static void cast(GameTestHelper helper, ServerPlayer p, String id) {
        RareSkills.cast(helper.getLevel(), p, SkillDefs.of(id), HitGrade.HEAVY);
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void definedAndLearnable(GameTestHelper helper) {
        ServerPlayer p = player(helper, "rare_defs");
        for (String id : RareSkills.ALL) {
            SkillDef def = SkillDefs.of(id);
            T.check(def != null && RareSkills.EFFECT.equals(def.effect()) && id.equals(def.spell()), id + " の定義");
            T.check(Progression.learn(p, id) == Progression.Learn.OK, id + " を本で覚えられない");
        }
        T.check(SkillDefs.of("overdrive").cooldown() == 1200 && SkillDefs.of("overdrive").extra().duration() == 300, "超加速の待ち 60 秒・15 秒");
        T.check(Math.abs(SkillDefs.of("blaze_rush").extra().hpCost() - 0.2F) < 1e-4, "爆炎の体力 2 割");
        // カジノの景品だけのレアスキル(2026-11-27): 定義・本で覚える・景品に並ぶ・それぞれの働き
        java.util.Set<String> prizes = new java.util.HashSet<>();
        for (var z : com.mmmo.casino.Casino.def().prizes()) if (!z.goods().skill().isEmpty()) prizes.add(z.goods().skill());
        for (String id : com.mmmo.skill.CasinoSkills.ALL) {
            SkillDef def = SkillDefs.of(id);
            T.check(def != null && RareSkills.EFFECT.equals(def.effect()) && id.equals(def.spell()), id + " の定義");
            T.check(Progression.learn(p, id) == Progression.Learn.OK, id + " を本で覚えられない");
            T.check(prizes.contains(id), id + " が景品に無い");
        }
        T.check(com.mmmo.skill.CasinoSkills.sevenKind(7, 7, 7) == com.mmmo.skill.CasinoSkills.SEVEN_THREE && com.mmmo.skill.CasinoSkills.sevenKind(7, 3, 7) == com.mmmo.skill.CasinoSkills.SEVEN_TWO
                && com.mmmo.skill.CasinoSkills.sevenKind(1, 2, 3) == com.mmmo.skill.CasinoSkills.SEVEN_MISS, "777 の揃い");
        cast(helper, p, "gamble_strike");
        cast(helper, p, "double_up");
        cast(helper, p, "fever_time");
        T.check(com.mmmo.skill.CasinoSkills.gambling(p) && com.mmmo.skill.CasinoSkills.doubling(p) && com.mmmo.skill.CasinoSkills.fever(p), "賭け・倍プッシュ・確変が掛からない");
        cast(helper, p, "poker_face");
        T.check(com.mmmo.skill.CasinoSkills.pokerFace(p) && p.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY), "ポーカーフェイスで消えない");
        var tgt = new net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent(zombie(helper, 4.5, 4.5), p, net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        com.mmmo.skill.CasinoSkills.onTarget(tgt);
        T.check(tgt.getNewAboutToBeSetTarget() == null, "ポーカーフェイスの間に狙われた");
        int bolts = RareSkills.cast(helper.getLevel(), p, SkillDefs.of("chip_scatter"), HitGrade.HEAVY);
        T.check(bolts == com.mmmo.skill.CasinoSkills.SCATTER_COUNT, "ルーレット撃ちの玉の数: " + bolts);
        Zombie near = zombie(helper, 3.5, 2.5);
        int hit = com.mmmo.skill.CasinoSkills.seven(helper.getLevel(), p, SkillDefs.of("seven_roll"), HitGrade.HEAVY, 7, 7, 7);
        // 先に掛けた一か八かが、この 1 撃を半分の見込みで 0 にする(賭けはこの 1 撃で消える)。外れたらもう一度(試験が半分の確率で落ちていた: 2026-12-07)
        if (near.getHealth() >= near.getMaxHealth()) hit = com.mmmo.skill.CasinoSkills.seven(helper.getLevel(), p, SkillDefs.of("seven_roll"), HitGrade.HEAVY, 7, 7, 7);
        T.check(hit >= 1 && near.getHealth() < near.getMaxHealth(), "777 の 3 つ揃いで爆破しない");
        RareSkills.end(p);
        T.check(!com.mmmo.skill.CasinoSkills.gambling(p) && !com.mmmo.skill.CasinoSkills.doubling(p) && !com.mmmo.skill.CasinoSkills.fever(p) && !com.mmmo.skill.CasinoSkills.pokerFace(p), "解けない");
        helper.succeed();
    }

    /** 超加速: 移動 +50%・攻撃速度の段・待ち時間と回避のマナ半分・酸素が 1 tick に 3 減る・切れると戻る。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void overdrive(GameTestHelper helper) {
        ServerPlayer p = player(helper, "rare_overdrive");
        double move = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double tier = p.getAttributeValue(ModAttributes.ATTACK_SPEED_TIER);
        cast(helper, p, "overdrive");
        T.near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), move * 1.5, 1e-6, "移動 +50%");
        T.near(p.getAttributeValue(ModAttributes.ATTACK_SPEED_TIER), tier + RareSkills.OVERDRIVE_ATTACK_TIER, 1e-6, "攻撃速度の段");
        T.check(RareSkills.cooldownScale(p) == 0.5F && RareSkills.dodgeScale(p, false) == 0.5F && RareSkills.dodgeScale(p, true) == 1F, "待ち時間・回避のマナ");
        int air = p.getAirSupply();
        for (int i = 0; i < 5; i++) RareSkills.onTick(new PlayerTickEvent.Post(p));
        T.check(p.getAirSupply() == air - 15, "酸素の減り: " + air + " → " + p.getAirSupply());
        // 酸素が尽きると 0 へ戻して溺れの傷(テスト用のプレイヤーは傷を受けないので、戻った回数で確かめる)
        for (int i = 0; i < 120; i++) RareSkills.onTick(new PlayerTickEvent.Post(p));
        T.check(RareSkills.drowned(p) > 0 && p.getAirSupply() > -20 && p.getAirSupply() <= 0, "溺れ: " + RareSkills.drowned(p) + " / " + p.getAirSupply());
        RareSkills.end(p);
        T.near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), move, 1e-6, "切れた後の移動");
        T.check(!RareSkills.overdrive(p) && RareSkills.cooldownScale(p) == 1F, "切れた後");
        helper.succeed();
    }

    /** 千里眼: 会心率 +30%・暗闇・近くの敵が光る。狂気: 体力 1・次の 1 撃が 5 倍で解ける。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void clairvoyanceAndMadness(GameTestHelper helper) {
        ServerPlayer p = player(helper, "rare_clair");
        Zombie z = zombie(helper, 2.5, 5.5);
        double crit = p.getAttributeValue(ModAttributes.CRIT_CHANCE);
        cast(helper, p, "clairvoyance");
        T.near(p.getAttributeValue(ModAttributes.CRIT_CHANCE), Math.min(1, crit + 0.3), 1e-6, "会心率 +30%");
        T.check(p.hasEffect(MobEffects.DARKNESS) && z.hasEffect(MobEffects.GLOWING), "暗闇と輪郭");
        cast(helper, p, "madness");
        T.check(p.getHealth() == 1F && RareSkills.madness(p), "体力 1");
        Zombie a = zombie(helper, 4.5, 2.5), b = zombie(helper, 0.5, 2.5);
        a.hurt(p.damageSources().playerAttack(p), 2F);
        b.hurt(p.damageSources().playerAttack(p), 2F);
        float lostA = a.getMaxHealth() - a.getHealth(), lostB = b.getMaxHealth() - b.getHealth();
        T.check(lostA > lostB * 4 && !RareSkills.madness(p), "5 倍: " + lostA + " / " + lostB);
        helper.succeed();
    }

    /** 時借: 周りの敵が 7 割遅くなり、終わると自分が半分になる。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void timeDebt(GameTestHelper helper) {
        ServerPlayer p = player(helper, "rare_debt");
        Zombie z = zombie(helper, 2.5, 5.5);
        double zs = z.getAttributeValue(Attributes.MOVEMENT_SPEED), ps = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        cast(helper, p, "time_debt");
        T.near(z.getAttributeValue(Attributes.MOVEMENT_SPEED), zs * 0.3, 1e-6, "敵 −70%");
        int d = SkillDefs.of("time_debt").extra().duration();
        helper.runAfterDelay(d + 5, () -> {
            T.near(z.getAttributeValue(Attributes.MOVEMENT_SPEED), zs, 1e-6, "敵が戻る");
            T.near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), ps * 0.5, 1e-6, "自分 −50%");
            helper.succeed();
        });
    }

    /** 点検(2026-11-26): 時借を別の人が掛け直すと、前の人の終わりで新しい遅さが外れない。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void timeDebtRecastKeepsLatest(GameTestHelper helper) {
        ServerPlayer p = player(helper, "rare_debt_a"), q = player(helper, "rare_debt_b");
        Zombie z = zombie(helper, 2.5, 5.5);
        double zs = z.getAttributeValue(Attributes.MOVEMENT_SPEED);
        int d = SkillDefs.of("time_debt").extra().duration();
        cast(helper, p, "time_debt");
        helper.runAfterDelay(d / 2, () -> {
            cast(helper, q, "time_debt");
            helper.runAfterDelay(d / 2 + 5, () -> {
                T.near(z.getAttributeValue(Attributes.MOVEMENT_SPEED), zs * 0.3, 1e-6, "前の人の終わりで外れた");
                helper.runAfterDelay(d / 2 + 5, () -> {
                    T.near(z.getAttributeValue(Attributes.MOVEMENT_SPEED), zs, 1e-6, "後の人の終わりで戻らない");
                    helper.succeed();
                });
            });
        });
    }

    /** 爆炎: 敵の手前へ跳んで斬り爆破する。爆裂: 遅い玉、当たった所で爆発。神託: 弾が狙いに一番近い敵へ曲がる。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void blastAndOracle(GameTestHelper helper) {
        ServerPlayer p = player(helper, "rare_blast");
        Zombie z = zombie(helper, 2.5, 8.5);
        cast(helper, p, "blaze_rush");
        T.check(p.getZ() > helper.absoluteVec(new Vec3(2.5, 2, 5.5)).z && z.getHealth() < z.getMaxHealth(), "爆炎: " + p.position() + " / " + z.getHealth());
        z.discard();
        ServerPlayer q = player(helper, "rare_orb");
        Zombie w = zombie(helper, 2.5, 6.5);
        int before = helper.getLevel().getEntitiesOfClass(MagicBolt.class, q.getBoundingBox().inflate(4)).size();
        cast(helper, q, "burst_orb");
        var orbs = helper.getLevel().getEntitiesOfClass(MagicBolt.class, q.getBoundingBox().inflate(4));
        T.check(orbs.size() == before + 1 && orbs.get(0).getDeltaMovement().length() < MagicBolt.SPEED * 0.5, "遅い玉");
        RareSkills.burst(helper.getLevel(), q, SkillDefs.of("burst_orb"), w.position());
        T.check(w.getHealth() < w.getMaxHealth(), "爆発");
        orbs.forEach(MagicBolt::discard);
        w.discard();
        // 神託: 右前の敵へ、まっすぐ撃った弾が曲がる
        ServerPlayer r = player(helper, "rare_oracle");
        Zombie t = zombie(helper, 6.5, 9.5);
        cast(helper, r, "oracle");
        MagicBolt bolt = MagicBolt.shoot(r, HitGrade.LIGHT, 1F);
        Vec3 v = RareSkills.steer(bolt, r);
        // 隣の試しの敵を選ぶこともあるので、選んだ相手へ向いているかを見る
        net.minecraft.world.entity.Entity h = helper.getLevel().getEntity(bolt.homingId());
        T.check(v != null && h != null && v.normalize().dot(h.getBoundingBox().getCenter().subtract(bolt.position()).normalize()) > 0.999, "神託で曲がらない: " + v + " / " + h);
        bolt.discard();
        helper.succeed();
    }

    /** 悪食の盾: ガード中に受けた攻撃を消してマナに変える(10 回まで)。その間は自分の攻撃が通らず、スキルも使えない。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void devourShield(GameTestHelper helper) {
        ServerPlayer p = player(helper, "rare_devour");
        Zombie z = zombie(helper, 2.5, 4.5);
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        magic.setMana(0F);
        cast(helper, p, "devour_shield");
        RareSkills.guardTest = q -> true;
        try {
            // テスト用のプレイヤーは傷の手続きに入らないので、飲み込みの処理を直に呼ぶ
            T.check(RareSkills.absorb(p, 4F) && magic.getMana() >= 8F - 1e-3, "飲み込みのマナ: " + magic.getMana());
            for (int i = 1; i < RareSkills.DEVOUR_COUNT; i++) RareSkills.absorb(p, 1F);
            T.check(!RareSkills.devouring(p), "10 回で終わらない");
            cast(helper, p, "devour_shield");
            float hp = z.getHealth();
            z.invulnerableTime = 0;
            z.hurt(p.damageSources().playerAttack(p), 5F);
            T.check(z.getHealth() == hp, "悪食の間に攻撃が通った");
            T.check(RareSkills.devouring(p), "悪食の間(スキルは SkillRunner.use が BUSY で止める)");
        } finally {
            RareSkills.guardTest = null;
            RareSkills.end(p);
        }
        helper.succeed();
    }
}
