package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.motion.MmmoSkillAnimation;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.motion.Motions;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.SkillRunner;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/** スキルと必殺技: 定義の読込、使える条件と消費、効果、必殺ゲージ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkillGameTests {

    /** クラスの枠のスキルが全部あり、動きは skill の動き、呪文は Iron's Spells にあり、必殺技は ultimate の段階。 */
    @GameTest(template = "empty")
    public static void skillDefsLoad(GameTestHelper helper) {
        T.check(SkillDefs.LOADER.filesFound() >= 10, "スキルの JSON が読めていない: " + SkillDefs.LOADER.filesFound());
        for (String classId : List.of(ClassDefs.WARRIOR, ClassDefs.KNIGHT, ClassDefs.ASSASSIN, ClassDefs.ARCHER, ClassDefs.MAGE)) {
            ClassDef c = ClassDefs.of(classId);
            T.check(c.skills().size() >= 2 && c.skills().size() <= 4 && !c.ultimate().isEmpty(), classId + " の枠: " + c.skills() + " / " + c.ultimate());
            List<String> all = new ArrayList<>(c.skills());
            all.add(c.ultimate());
            for (String id : all) {
                SkillDef def = SkillDefs.of(id);
                T.check(def != null, "スキル " + id + " が無い");
                MotionTiming m = MotionTiming.get(def.motion());
                T.check(m != null && m.kind() == MotionTiming.Kind.SKILL && Motions.get(def.motion()) != null, id + " の動き " + def.motion());
                T.check(Motions.get(def.motion()).get() instanceof MmmoSkillAnimation, id + " の動きがスキルの動きではない");
                T.check(def.ultimate() == id.equals(c.ultimate()), id + " の ultimate の指定");
                if (def.ultimate()) T.check(m.grade() == HitGrade.ULTIMATE, id + " の段階: " + m.grade());
                if (SkillDef.SPELL.equals(def.effect())) T.check(SkillEffects.spellOf(def) != null, id + " の呪文 " + def.spell() + " が Iron's Spells に無い");
            }
        }
        helper.succeed();
    }

    /** テスト用の剣士(またはクラス)を、的の方を向けて立たせる。クリティカルは出なくする(傷を比べるため)。 */
    private static ServerPlayer caster(GameTestHelper helper, String name, String classId, Vec3 rel, Vec3 lookRel) {
        ServerPlayer p = T.fakePlayer(helper, name);
        Vec3 at = helper.absoluteVec(rel);
        p.moveTo(at.x, at.y, at.z, 0F, 0F);
        Progression.assignClass(p, classId);
        ItemStack weapon = new ItemStack(ClassDefs.KNIGHT.equals(classId) ? ModItems.SWORD.get() : ModItems.STAFF.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, weapon);
        // FakePlayer は tick されないので、持った武器の攻撃力を手で付ける(普段は持ち替えの tick に付く)
        weapon.forEachModifier(EquipmentSlot.MAINHAND, (attr, mod) -> p.getAttribute(attr).addOrUpdateTransientModifier(mod));
        p.getAttribute(ModAttributes.CRIT_CHANCE).addOrUpdateTransientModifier(new AttributeModifier(Mmmo.id("test_no_crit"), -1.0, AttributeModifier.Operation.ADD_VALUE));
        p.lookAt(EntityAnchorArgument.Anchor.FEET, helper.absoluteVec(lookRel));
        p.setYHeadRot(p.getYRot());
        SkillRunner.clearCooldowns(p);
        SkillRunner.setGauge(p, 0F);
        MagicData.getPlayerMagicData(p).setMana((float) p.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA));
        return p;
    }

    private static IronGolem dummy(GameTestHelper helper, float x, float z) {
        IronGolem g = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, x, 2F, z);
        g.setNoGravity(true);
        return g;
    }

    /** 剣士のスキル1: マナとクールタイムを使い、動きの表の時刻に正面の的へ「攻撃力 × 倍率」の傷。クールタイム中・マナ不足・武器なしは使えない。 */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "skill_sword")
    public static void swordSkillCostsAndHits(GameTestHelper helper) {
        ServerPlayer p = caster(helper, "skill_sword", ClassDefs.KNIGHT, new Vec3(6.5, 2, 3.5), new Vec3(6.5, 2, 6.5));
        // 疾風突きは騎士の固有から外れた(P2b)。スキルブックと同じ経路で覚えて、枠 3 から使う
        T.check(Progression.learn(p, "sword_lunge") == Progression.Learn.OK && SkillRunner.skillIdAt(Progression.get(p), 2).equals("sword_lunge"), "疾風突きを覚えられない");
        IronGolem front = dummy(helper, 6.5F, 5.5F);
        IronGolem behind = dummy(helper, 6.5F, 1.0F);
        float full = front.getHealth();
        SkillDef def = SkillDefs.of("sword_lunge");
        MotionTiming m = MotionTiming.get(def.motion());
        MagicData magic = MagicData.getPlayerMagicData(p);
        float mana = magic.getMana();
        long start = helper.getTick();

        T.check(SkillRunner.use(p, 2) == SkillRunner.Result.OK, "スキル1を使えない");
        T.near(magic.getMana(), mana - def.mana(), 1e-3, "消費マナ");
        T.check(SkillRunner.cooldownLeft(p, 2) == def.cooldown(), "クールタイム: " + SkillRunner.cooldownLeft(p, 2));
        T.check(SkillRunner.use(p, 2) == SkillRunner.Result.BUSY || SkillRunner.use(p, 2) == SkillRunner.Result.COOLDOWN, "続けて使えた");
        double expect = p.getAttributeValue(Attributes.ATTACK_DAMAGE) * def.scale() * com.mmmo.playerclass.ClassTraits.KNIGHT_POWER;   // 騎士 ×0.8(2026-12-08)
        helper.runAfterDelay(m.hitStartTick() - 1, () -> T.check(front.getHealth() >= full, "表の時刻より早く当たった"));
        helper.runAfterDelay(m.hitStartTick() + 2, () -> {
            T.near(full - front.getHealth(), expect, 0.05, "正面の的への傷");
            T.check(behind.getHealth() >= behind.getMaxHealth(), "後ろの的に当たった(開き " + def.angle() + " 度)");
            T.check(SkillRunner.gauge(p) >= SkillRunner.GAUGE_PER_HIT, "当てても必殺ゲージが溜まらない: " + SkillRunner.gauge(p));
            magic.setMana(0F);
            T.check(SkillRunner.use(p, 1) == SkillRunner.Result.NO_MANA, "マナが無くても使えた");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            T.check(SkillRunner.use(p, 1) == SkillRunner.Result.WRONG_WEAPON, "武器なしで使えた");
            helper.succeed();
        });
    }

    /** 魔導士のスキル1: Iron's Spells の火炎弾を唱え、使った本人の弾が出る。Iron's Spells 側のマナは使わない(消費は枠のマナだけ)。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "skill_spell")
    public static void mageSpellSkillCasts(GameTestHelper helper) {
        ServerPlayer p = caster(helper, "skill_mage", ClassDefs.MAGE, new Vec3(6.5, 2, 3.5), new Vec3(6.5, 2, 9.5));
        SkillDef def = SkillDefs.of("firebolt");
        MagicData magic = MagicData.getPlayerMagicData(p);
        float mana = magic.getMana();
        T.check(SkillRunner.use(p, 0) == SkillRunner.Result.OK, "火炎弾を使えない");
        int at = MotionTiming.get(def.motion()).hitStartTick();
        helper.runAfterDelay(at + 1, () -> {
            T.near(magic.getMana(), mana - def.mana(), 1e-3, "消費マナ(呪文の分を二重に引いていない)");
            List<Projectile> shots = helper.getLevel().getEntitiesOfClass(Projectile.class, new AABB(p.blockPosition()).inflate(8), e -> e.getOwner() == p);
            T.check(!shots.isEmpty(), "火炎弾が出ていない");
            helper.succeed();
        });
    }

    /** 杖を持っている時のスキルは動きなしで、使ったその時に出る(待ちが残らない)。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "skill_staff_instant")
    public static void staffSkillsHaveNoMotion(GameTestHelper helper) {
        ServerPlayer p = caster(helper, "skill_staff", ClassDefs.MAGE, new Vec3(6.5, 2, 3.5), new Vec3(6.5, 2, 9.5));
        T.check(SkillRunner.noMotion(p), "杖を持っているのに動きを出す扱い");
        T.check(SkillRunner.use(p, 0) == SkillRunner.Result.OK, "火炎弾を使えない");
        T.check(!SkillRunner.pending(p), "杖なのに当たりの始まりを待っている");
        List<Projectile> shots = helper.getLevel().getEntitiesOfClass(Projectile.class, new AABB(p.blockPosition()).inflate(8), e -> e.getOwner() == p);
        T.check(!shots.isEmpty(), "火炎弾がすぐに出ていない");
        helper.succeed();
    }

    /** スキルの状態異常: 疾風突きは当てた相手を出血させ(耐性で縮む)、火炎弾は呪文の傷が当たった相手を燃焼させる。 */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "skill_status")
    public static void skillsApplyStatus(GameTestHelper helper) {
        ServerPlayer sw = caster(helper, "status_sword", ClassDefs.KNIGHT, new Vec3(3.5, 2, 3.5), new Vec3(3.5, 2, 6.5));
        com.mmmo.mob.kinds.Goblin gob = helper.spawnWithNoFreeWill(com.mmmo.core.registry.ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 5.0F);
        gob.setMobLevel(20);
        SkillDef lunge = SkillDefs.of("sword_lunge");
        T.check(SkillEffects.apply(sw, lunge, HitGrade.HEAVY) == 1, "疾風突きが当たらない");
        int want = Math.round(lunge.status().orElseThrow().ticks() * (1F - gob.def().resistOf("bleed")));
        T.check(gob.hasEffect(com.mmmo.core.registry.ModEffects.BLEED) && gob.getEffect(com.mmmo.core.registry.ModEffects.BLEED).getDuration() == want, "出血の持続(耐性込み " + want + ")");
        ServerPlayer mage = caster(helper, "status_mage", ClassDefs.MAGE, new Vec3(9.5, 2, 3.5), new Vec3(9.5, 2.8, 8.5));
        IronGolem target = dummy(helper, 9.5F, 8.5F);
        T.check(SkillRunner.use(mage, 0) == SkillRunner.Result.OK, "火炎弾を使えない");
        helper.succeedWhen(() -> {
            if (target.getHealth() >= target.getMaxHealth()) throw new GameTestAssertException("火炎弾がまだ当たっていない");
            T.check(target.hasEffect(com.mmmo.core.registry.ModEffects.BURN), "火炎弾で燃焼しない");
        });
    }

    /** Iron's Spells の呪文の魔法スキル(2026-11-22): 5 つとも魔導士の専用で、唱えると前の的に当たる。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "skill_spells")
    public static void isbSpellSkillsHit(GameTestHelper helper) {
        String[] ids = {"chain_lightning", "ray_of_frost", "magic_missile", "firecracker", "ball_lightning"};
        List<IronGolem> targets = new java.util.ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            SkillDef def = SkillDefs.of(ids[i]);
            T.check(def != null && SkillDef.SPELL.equals(def.effect()) && SkillEffects.spellOf(def) != null, ids[i] + " の呪文が無い");
            T.check(ClassDefs.of(ClassDefs.MAGE).exclusive().contains(ids[i]) && com.mmmo.skill.MagicSkills.isMagic(ids[i]), ids[i] + " が魔導士の専用でない");
            float x = 1.5F + i * 2;
            ServerPlayer mage = caster(helper, "spell_" + ids[i], ClassDefs.MAGE, new Vec3(x, 2, 1.5), new Vec3(x, 2.8, 7.5));
            targets.add(dummy(helper, x, 7.5F));
            T.check(SkillEffects.apply(mage, def, HitGrade.HEAVY) == 1, ids[i] + " を唱えられない");
        }
        helper.succeedWhen(() -> {
            for (int i = 0; i < ids.length; i++)
                if (targets.get(i).getHealth() >= targets.get(i).getMaxHealth()) throw new GameTestAssertException(ids[i] + " がまだ当たっていない");
        });
    }

    /** 必殺技: ゲージが満タンでなければ使えない。使うとゲージは 0 になり、周り全部の的に当たる。必殺技の傷ではゲージが溜まらない。 */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "skill_ultimate")
    public static void ultimateNeedsFullGaugeAndHitsAround(GameTestHelper helper) {
        ServerPlayer p = caster(helper, "skill_ult", ClassDefs.KNIGHT, new Vec3(6.5, 2, 6.5), new Vec3(6.5, 2, 9.5));
        List<IronGolem> around = List.of(dummy(helper, 6.5F, 9.5F), dummy(helper, 6.5F, 3.5F), dummy(helper, 3.5F, 6.5F), dummy(helper, 9.5F, 6.5F));
        String ultId = ClassDefs.of(ClassDefs.KNIGHT).ultimate();
        SkillDef def = SkillDefs.of(ultId);
        // 奥義は B(必殺の枠。デザリアを止めた 2026-12-08 から): ゲージが満ちていなければ使えない
        SkillRunner.setGauge(p, 0F);
        T.check(SkillRunner.slotSkill(p, Progression.get(p), SkillRunner.ULTIMATE_SLOT).equals(ultId), "B の枠が奥義でない");
        T.check(SkillRunner.use(p, SkillRunner.ULTIMATE_SLOT) == SkillRunner.Result.NO_GAUGE, "ゲージ 0 で奥義が出た");
        SkillRunner.setGauge(p, SkillRunner.GAUGE_MAX);
        T.check(SkillRunner.use(p, SkillRunner.ULTIMATE_SLOT) == SkillRunner.Result.OK, "満タンで使えない");
        T.near(SkillRunner.gauge(p), 0, 1e-6, "使った後のゲージ");
        double expect = p.getAttributeValue(Attributes.ATTACK_DAMAGE) * def.scale() * com.mmmo.combat.DamageSum.ULTIMATE_POWER
                * com.mmmo.playerclass.ClassTraits.KNIGHT_POWER;   // 奥義は 2 倍(2026-11-26)。騎士 ×0.8(2026-12-08)
        helper.runAfterDelay(MotionTiming.get(def.motion()).hitStartTick() + 2, () -> {
            for (IronGolem g : around) T.near(g.getMaxHealth() - g.getHealth(), expect, 0.05, "周りの的への傷");
            T.near(SkillRunner.gauge(p), 0, 1e-6, "必殺技の傷でゲージが溜まった");
            helper.succeed();
        });
    }

    /** スキル 1 の枠は、ゲージが満ちても奥義に変わらない(奥義は B。依頼者の決定 2026-12-08「必殺を B に変更」)。 */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "skill_ultimate")
    public static void skillOneStaysWhenGaugeFull(GameTestHelper helper) {
        ServerPlayer p = caster(helper, "skill_one_ult", ClassDefs.KNIGHT, new Vec3(6.5, 2, 6.5), new Vec3(6.5, 2, 9.5));
        com.mmmo.playerclass.PlayerRpg rpg = Progression.get(p);
        String normal = SkillRunner.skillIdAt(rpg, SkillRunner.JOB_ULTIMATE_SLOT), ult = SkillRunner.skillIdAt(rpg, SkillRunner.ULTIMATE_SLOT);
        T.check(!normal.isEmpty() && !ult.isEmpty() && !normal.equals(ult), "枠 1 か奥義が無い");
        SkillRunner.setGauge(p, SkillRunner.GAUGE_MAX);
        T.check(SkillRunner.slotSkill(p, rpg, SkillRunner.JOB_ULTIMATE_SLOT).equals(normal), "満タンで枠 1 が奥義に変わった");
        T.check(SkillRunner.slotSkill(p, rpg, SkillRunner.ULTIMATE_SLOT).equals(ult), "B の枠が奥義でない");
        helper.succeed();
    }

    /** 必殺ゲージ: 傷を受けると溜まり、上限で止まる。プレイヤー同士では溜まらない。 */
    @GameTest(template = "empty")
    public static void gaugeFromHurtAndCap(GameTestHelper helper) {
        ServerPlayer a = caster(helper, "gauge_a", ClassDefs.KNIGHT, new Vec3(3.5, 2, 3.5), new Vec3(3.5, 2, 6.5));
        ServerPlayer b = caster(helper, "gauge_b", ClassDefs.KNIGHT, new Vec3(5.5, 2, 3.5), new Vec3(5.5, 2, 6.5));
        Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, 3.5F, 2F, 6.5F);
        SkillRunner.onDamage(null, a, 2F);
        T.near(SkillRunner.gauge(a), SkillRunner.GAUGE_PER_HURT, 1e-6, "受けた傷のゲージ");
        SkillRunner.onDamage(a, husk, 2F);
        T.near(SkillRunner.gauge(a), SkillRunner.GAUGE_PER_HURT + SkillRunner.GAUGE_PER_HIT, 1e-6, "与えた傷のゲージ");
        SkillRunner.onDamage(a, husk, 0F);
        T.near(SkillRunner.gauge(a), SkillRunner.GAUGE_PER_HURT + SkillRunner.GAUGE_PER_HIT, 1e-6, "傷 0 で溜まった");
        SkillRunner.onDamage(a, b, 2F);
        T.near(SkillRunner.gauge(a), SkillRunner.GAUGE_PER_HURT + SkillRunner.GAUGE_PER_HIT, 1e-6, "プレイヤーを叩いて溜まった");
        for (int i = 0; i < 100; i++) SkillRunner.addGauge(a, SkillRunner.GAUGE_PER_PARRY);
        T.near(SkillRunner.gauge(a), SkillRunner.GAUGE_MAX, 1e-6, "上限で止まる");
        helper.succeed();
    }

    /** Epic Fight の体があるモブがスキルの動きを再生すると、動きの表の「当たりの始まり」の tick に効果が1回だけ出る(旋風斬、全周)。 */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "skill_motion")
    public static void skillMotionReleasesAtTableTime(GameTestHelper helper) {
        SkillDef def = SkillDefs.of("sword_whirl");
        MotionTiming m = MotionTiming.get(def.motion());
        Husk caster = helper.spawnWithNoFreeWill(EntityType.HUSK, 6.5F, 2F, 6.5F);
        caster.setNoGravity(true);
        caster.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.SWORD.get()));
        IronGolem a = dummy(helper, 6.5F, 8.5F), b = dummy(helper, 6.5F, 4.5F);
        long[] started = {-1}, hitA = {-1}, hitB = {-1};
        float[] last = {a.getMaxHealth()};
        int[] drops = {0};
        helper.runAfterDelay(5, () -> {
            T.check(EpicFightCapabilities.getEntityPatch(caster, LivingEntityPatch.class) != null, "ハスクに Epic Fight の体が無い");
            SkillRunner.start(caster, def);
            started[0] = helper.getTick();
        });
        helper.onEachTick(() -> {
            if (hitA[0] < 0 && a.getHealth() < a.getMaxHealth()) hitA[0] = helper.getTick();
            if (hitB[0] < 0 && b.getHealth() < b.getMaxHealth()) hitB[0] = helper.getTick();
            if (a.getHealth() < last[0] - 1e-3F) drops[0]++;
            last[0] = a.getHealth();
        });
        helper.succeedWhen(() -> {
            if (hitA[0] < 0 || hitB[0] < 0) throw new GameTestAssertException("まだ両方に当たっていない");
            T.check(hitA[0] == hitB[0], "前後の的に当たった tick が違う(全周の範囲は同時)");
            T.between(hitA[0] - started[0], m.hitStartTick(), m.hitStartTick() + 3, "当たった tick(表: " + m.hitStartTick() + ")");
            if (helper.getTick() < hitA[0] + m.totalTicks()) throw new GameTestAssertException("2 回目が出ないかを見ている");
            T.check(drops[0] == 1, "効果が出た回数: " + drops[0]);
        });
    }
}
