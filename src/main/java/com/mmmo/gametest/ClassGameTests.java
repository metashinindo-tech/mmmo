package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.mana.ManaBridge;
import com.mmmo.combat.weapon.Shield;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.mob.Taunt;
import com.mmmo.mob.kinds.Goblin;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** クラスごとの仕組み(P2b): 騎士の盾と挑発、弓手の矢。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ClassGameTests {

    /**
     * 騎士の盾: クラスを選ぶと利き手でない手にバニラの盾が入り、無くした時は渡し直す。前の盾 mmmo:shield は替わる。他のクラスには渡さない。
     * マナの橋の倍率は消費にだけ掛かる(増える分には掛からない)。
     */
    @GameTest(template = "empty")
    public static void knightGetsShield(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "shield_knight");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        T.check(p.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD) && Shield.has(p), "騎士にバニラの盾が入らない: " + p.getOffhandItem());
        T.check(!Progression.giveOffhand(p), "持っているのに盾をもう 1 つ渡した");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        T.check(!Shield.has(p) && Progression.giveOffhand(p) && Shield.has(p), "無くした盾を渡し直さない");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.SHIELD.get()));
        T.check(Progression.giveOffhand(p) && p.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD), "前の盾がバニラの盾に替わらない");
        Progression.assignClass(p, ClassDefs.MAGE);
        T.check(!Shield.has(p), "魔導士が盾を持つ扱いになった");
        ServerPlayer mage = T.fakePlayer(helper, "shield_mage");
        Progression.assignClass(mage, ClassDefs.MAGE);
        T.check(mage.getOffhandItem().isEmpty() && !Progression.giveOffhand(mage), "魔導士に盾を渡した");
        // マナの橋: スタミナ 100 のうち 10 減った → マナ 200 のうち 20 減る。倍率 0.6 なら 12
        ManaBridge.Result plain = ManaBridge.reconcile(50F, 40F, 100F, 100F, 200F);
        ManaBridge.Result scaled = ManaBridge.reconcile(50F, 40F, 100F, 100F, 200F, 0.6F);
        T.near(plain.mana(), 80F, 1e-3, "倍率なしの消費");
        T.near(scaled.mana(), 100F - 20F * 0.6F, 1e-3, "倍率つきの消費");
        T.near(ManaBridge.reconcile(50F, 60F, 100F, 100F, 200F, 0.6F).mana(), 120F, 1e-3, "増える分に倍率が掛かった");
        helper.succeed();
    }

    /**
     * 弓手の矢: 弓を持って撃つ動きを再生すると、表の時刻に矢(矢の色の弾)が 1 本出る。強攻撃の矢は貫く。
     * 三連矢は 3 本を扇の形(12 度ずつ)に撃つ。貫く矢は並んだ相手の両方に当たり、貫かない矢は手前だけ。
     */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void archerArrows(GameTestHelper helper) {
        net.minecraft.world.phys.AABB all = new net.minecraft.world.phys.AABB(helper.absolutePos(net.minecraft.core.BlockPos.ZERO)).inflate(40);
        ServerPlayer p = T.fakePlayer(helper, "archer_shots");
        Progression.assignClass(p, ClassDefs.ARCHER);
        T.check(p.getInventory().hasAnyMatching(s -> s.is(ModItems.BOW.get())), "弓手に弓が渡らない");
        // 床の高さに立たせる(的は床へ落ちるので、目の高さの矢が胴に当たる)
        p.moveTo(helper.absoluteVec(new Vec3(1.5, 0, 1.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        SkillDef triple = SkillDefs.of("triple_shot");
        T.check(triple.extra().count() == 3 && triple.extra().spread() == 12F && SkillDefs.of("archer_ultimate").extra().pierce(), "弓手のスキルの定義");
        // 扇: 真ん中は狙いの向き、両脇は 12 度ずつ開く
        com.mmmo.combat.shot.MagicBolt mid = com.mmmo.combat.shot.MagicBolt.shoot(p, com.mmmo.combat.hit.HitGrade.LIGHT, 1F, 0F);
        com.mmmo.combat.shot.MagicBolt side = com.mmmo.combat.shot.MagicBolt.shoot(p, com.mmmo.combat.hit.HitGrade.LIGHT, 1F, 12F);
        double cos = mid.getDeltaMovement().normalize().dot(side.getDeltaMovement().normalize());
        T.near(Math.toDegrees(Math.acos(cos)), 12.0, 0.01, "扇の開き");
        T.near(mid.getDeltaMovement().normalize().dot(p.getLookAngle()), 1.0, 1e-6, "真ん中の矢の向き");
        mid.discard();
        side.discard();
        // 貫く矢と貫かない矢: 並んだ 2 体へ撃つ
        net.minecraft.world.entity.animal.IronGolem first = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 1.5F, 0F, 5.5F);
        net.minecraft.world.entity.animal.IronGolem second = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 1.5F, 0F, 8.5F);
        float full = first.getHealth();
        com.mmmo.combat.shot.MagicBolt plain = com.mmmo.combat.shot.MagicBolt.shoot(p, com.mmmo.combat.hit.HitGrade.LIGHT, 1F);
        T.check(plain != null && !plain.pierce(), "矢が出ない");
        helper.runAfterDelay(12, () -> {
            T.check(first.getHealth() < full && second.getHealth() >= full, "貫かない矢: 手前 " + first.getHealth() + "、奥 " + second.getHealth());
            float firstNow = first.getHealth();
            com.mmmo.combat.shot.MagicBolt through = com.mmmo.combat.shot.MagicBolt.shoot(p, com.mmmo.combat.hit.HitGrade.HEAVY, 1F);
            through.setPierce(true);
            helper.runAfterDelay(12, () -> {
                T.check(first.getHealth() < firstNow && second.getHealth() < full, "貫く矢: 手前 " + first.getHealth() + "(前は " + firstNow + ")、奥 " + second.getHealth()
                        + "、矢 " + through.isAlive() + " " + through.position() + " 的 " + first.position() + " " + first.isAlive());
                // 三連矢を枠から使う: 当たりの始まりの時刻に 3 本
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BOW.get()));
                io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p).setMana(100F);
                first.discard();
                second.discard();
                through.discard();   // 貫いた矢がまだ飛んでいると数に入る(2026-11-25: テストの並びが変わって 4 本になった)
                T.check(com.mmmo.skill.SkillRunner.use(p, 0) == com.mmmo.skill.SkillRunner.Result.OK, "三連矢を使えない");
                int wait = com.mmmo.combat.motion.MotionTiming.get(triple.motion()).hitStartTick() + 1;
                helper.runAfterDelay(wait, () -> {
                    int bolts = helper.getLevel().getEntitiesOfClass(com.mmmo.combat.shot.MagicBolt.class, all, b -> b.getOwner() == p).size();
                    T.check(bolts == 3, "三連矢の矢の数: " + bolts);
                    helper.succeed();
                });
            });
        });
    }

    /**
     * 挑発: 範囲の中の敵の狙いが自分へ向き、その間は他の相手へ狙いを変えても戻る。本人には守りの効果(受ける傷の軽減 +3 割)。
     * 時間が過ぎると、狙いを変えられるようになる。範囲の外の敵は引きつけない。
     */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void tauntPullsEnemies(GameTestHelper helper) {
        ServerPlayer knight = T.fakePlayer(helper, "taunt_knight"), other = T.fakePlayer(helper, "taunt_other");
        com.mmmo.party.Parties.TEST_PLAYERS.put(knight.getUUID(), knight);
        knight.moveTo(helper.absoluteVec(new Vec3(3.5, 2, 3.5)));
        other.moveTo(helper.absoluteVec(new Vec3(5.5, 2, 3.5)));
        Goblin near = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 5.5F);
        Goblin far = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 5.5F);
        far.setPos(knight.getX() + 20, knight.getY(), knight.getZ());
        SkillDef def = SkillDefs.of("knight_taunt");
        T.check(def != null && SkillDef.TAUNT.equals(def.effect()) && def.extra().duration() == 120 && def.radius() == 8F, "挑発の定義: " + def);
        near.setTarget(other);
        // 隣の試験の敵が範囲に入ると数が変わるので、この試験の 2 体以外は外す
        for (net.minecraft.world.entity.Mob m : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, knight.getBoundingBox().inflate(12), m -> m != near && m != far)) m.discard();
        double before = knight.getAttributeValue(ModAttributes.DAMAGE_REDUCTION);
        int pulled = Taunt.apply(helper.getLevel(), knight, def.radius(), 10, def.scale());
        T.check(pulled == 1 && near.getTarget() == knight && far.getTarget() == null, "引きつけた数 " + pulled + "、狙い " + near.getTarget());
        near.setTarget(other);
        T.check(near.getTarget() == knight, "挑発の間に狙いを変えられた");
        T.check(knight.hasEffect(ModEffects.BULWARK), "守りの効果が付かない");
        T.near(knight.getAttributeValue(ModAttributes.DAMAGE_REDUCTION), before + def.scale(), 1e-6, "守りの軽減");
        helper.runAfterDelay(12, () -> {
            near.setTarget(other);
            T.check(near.getTarget() == other, "時間が過ぎても狙いを変えられない");
            // 守りの効果が切れることは、バニラの効果の時間切れ(テスト用のプレイヤーは時間が進まないので、ここでは確かめない)
            // 敵視(2026-11-26): ボスと精鋭は敵視の一番高い人を狙う。盾役(騎士・守護騎士・聖騎士)は与えた傷の 3 倍
            com.mmmo.playerclass.Progression.assignClass(knight, com.mmmo.playerclass.ClassDefs.KNIGHT);
            com.mmmo.playerclass.Progression.assignClass(other, com.mmmo.playerclass.ClassDefs.WARRIOR);
            com.mmmo.party.Parties.TEST_PLAYERS.put(other.getUUID(), other);
            T.check(com.mmmo.mob.Aggro.tank(knight) && !com.mmmo.mob.Aggro.tank(other) && com.mmmo.mob.Aggro.tankFactor(knight) == com.mmmo.mob.Aggro.TANK_THREAT, "盾役の見分け");
            T.check(!com.mmmo.mob.Aggro.governs(near), "雑魚が敵視で動く");
            com.mmmo.mob.MmmoMob elite = helper.spawnWithNoFreeWill(ModEntityTypes.HUNTER_CAPTAIN.get(), 3.5F, 2F, 6.5F);
            elite.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100000);
            elite.setHealth(100000);
            T.check(com.mmmo.mob.Aggro.governs(elite), "精鋭が敵視で動かない");
            elite.invulnerableTime = 0;
            elite.hurt(helper.getLevel().damageSources().playerAttack(other), 30F);
            elite.invulnerableTime = 0;
            elite.hurt(helper.getLevel().damageSources().playerAttack(knight), 20F);   // 騎士の与える傷 ×0.8(2026-12-08)なので 15 → 20
            double tk = com.mmmo.mob.Aggro.threatOf(elite, knight.getUUID()), to = com.mmmo.mob.Aggro.threatOf(elite, other.getUUID());
            com.mmmo.mob.Aggro.retarget(elite);
            T.check(tk > to * 1.3 && to > 0 && knight.getUUID().equals(com.mmmo.mob.Aggro.aggroOf(elite)) && elite.getTarget() == knight, "盾役が狙われない: 盾 " + tk + "・他 " + to + "・狙い " + elite.getTarget());
            elite.setTarget(other);
            T.check(elite.getTarget() == knight, "叩かれた相手へ勝手に移った");
            elite.discard();
            com.mmmo.party.Parties.TEST_PLAYERS.remove(other.getUUID());
            com.mmmo.party.Parties.TEST_PLAYERS.remove(knight.getUUID());
            helper.succeed();
        });
    }
}
