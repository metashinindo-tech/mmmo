package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.MobDefs;
import com.mmmo.mob.MobResist;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.SkillRunner;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 敵の耐性(クリティカル・スキル・背後・通常攻撃・奥義。mob/MobResist。依頼者の指示 2026-12-09)。
 * 同じ敵に、耐性の無い時と確かめ用に付けた時の傷を比べる。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MobResistGameTests {

    private static final net.minecraft.resources.ResourceLocation CRIT_ID = Mmmo.id("test_crit");

    private static ServerPlayer knight(GameTestHelper helper, String name) {
        ServerPlayer p = T.fakePlayer(helper, name);
        Vec3 at = helper.absoluteVec(new Vec3(3.5, 2, 2.5));
        p.moveTo(at.x, at.y, at.z, 0F, 0F);
        Progression.assignClass(p, ClassDefs.KNIGHT);
        ItemStack weapon = new ItemStack(ModItems.SWORD.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, weapon);
        weapon.forEachModifier(EquipmentSlot.MAINHAND, (attr, mod) -> p.getAttribute(attr).addOrUpdateTransientModifier(mod));
        crit(p, false);
        SkillRunner.clearCooldowns(p);
        p.lookAt(EntityAnchorArgument.Anchor.FEET, helper.absoluteVec(new Vec3(3.5, 2, 5.5)));
        p.setYHeadRot(p.getYRot());
        return p;
    }

    /** クリティカルを必ず出す / 出さない。 */
    private static void crit(ServerPlayer p, boolean always) {
        p.getAttribute(ModAttributes.CRIT_CHANCE).addOrUpdateTransientModifier(new AttributeModifier(CRIT_ID, always ? 5.0 : -5.0, AttributeModifier.Operation.ADD_VALUE));
    }

    /** 的(平原狼。耐性なし)。体力を多くして倒れないようにする。yaw = 向き。 */
    private static MmmoMob target(GameTestHelper helper, float yaw) {
        MmmoMob m = helper.spawnWithNoFreeWill(ModEntityTypes.PLAINS_WOLF.get(), 3.5F, 2F, 5.0F);
        m.setNoGravity(true);
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100000);
        m.setHealth(m.getMaxHealth());
        m.setYRot(yaw);
        m.yBodyRot = yaw;
        m.yHeadRot = yaw;
        return m;
    }

    /**
     * 新しい的を出して、耐性を付け、スキルを 1 回当てた傷を返す(的は消す)。
     * 同じ的に続けて当てると体勢が崩れて受ける傷が増え、比べられないので、毎回出し直す。kv = 耐性の名前と値の並び。
     */
    private static float skillHit(GameTestHelper helper, ServerPlayer p, float yaw, SkillDef def, Object... kv) {
        MmmoMob m = target(helper, yaw);
        for (int i = 0; i + 1 < kv.length; i += 2) MobResist.testSet(m, (String) kv[i], ((Number) kv[i + 1]).floatValue());
        m.invulnerableTime = 0;
        float before = m.getHealth();
        SkillEffects.apply(p, def, HitGrade.HEAVY);
        float d = before - m.getHealth();
        MobResist.testClear(m);
        m.discard();
        return d;
    }

    /** スキルの耐性: スキルの傷がその分減る。背後の耐性: 背後から増える分がその分減る。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void skillAndBackResist(GameTestHelper helper) {
        ServerPlayer p = knight(helper, "resist_skill");
        SkillDef def = SkillDefs.of("hunter_instinct");
        float front = p.getYRot() + 180F, back = p.getYRot();
        helper.runAfterDelay(2, () -> {
            float base = skillHit(helper, p, front, def);
            T.check(base > 0, "的に当たらない");
            T.near(skillHit(helper, p, front, def) / base, 1.0, 0.01, "同じ条件の傷が揃わない");
            T.near(skillHit(helper, p, front, def, MobResist.SKILL, 0.3F) / base, 0.7, 0.01, "スキルの耐性 30%");
            // 通常攻撃・奥義の耐性はスキルに効かない
            T.near(skillHit(helper, p, front, def, MobResist.NORMAL, 0.5F, MobResist.ULTIMATE, 0.5F) / base, 1.0, 0.01, "ほかの種類の耐性がスキルに効いた");
            T.near(skillHit(helper, p, back, def) / base, 1.5, 0.01, "背後(耐性なし)");
            T.near(skillHit(helper, p, back, def, MobResist.BACK, 0.5F) / base, 1.25, 0.01, "背後の耐性 50%");
            T.near(skillHit(helper, p, back, def, MobResist.BACK, 1.0F) / base, 1.0, 0.01, "背後の耐性 100%");
            helper.succeed();
        });
    }

    /** クリティカルの耐性: クリティカルで増える分がその分減る(100% で普通の傷)。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void critResist(GameTestHelper helper) {
        ServerPlayer p = knight(helper, "resist_crit");
        SkillDef def = SkillDefs.of("hunter_instinct");
        float front = p.getYRot() + 180F;
        helper.runAfterDelay(2, () -> {
            float plain = skillHit(helper, p, front, def);
            crit(p, true);
            float full = skillHit(helper, p, front, def);
            T.check(full > plain * 1.05, "クリティカルが出ない: " + full + " / " + plain);
            T.near((skillHit(helper, p, front, def, MobResist.CRIT, 0.4F) - plain) / (full - plain), 0.6, 0.02, "クリティカルの耐性 40%");
            T.near(skillHit(helper, p, front, def, MobResist.CRIT, 1.0F) / plain, 1.0, 0.01, "クリティカルの耐性 100%");
            helper.succeed();
        });
    }

    /** 奥義の耐性は奥義だけ、通常攻撃の耐性は通常攻撃(スキルでない弾)だけに効く。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void ultimateAndNormalResist(GameTestHelper helper) {
        ServerPlayer p = knight(helper, "resist_ult");
        SkillDef ult = SkillDefs.of("shadow_ultimate");
        T.check(ult.ultimate(), "奥義の定義でない");
        float front = p.getYRot() + 180F;
        Vec3 near = helper.absoluteVec(new Vec3(3.5, 2, 3.5));
        p.moveTo(near.x, near.y, near.z, p.getYRot(), 0F);
        helper.runAfterDelay(2, () -> {
            float base = skillHit(helper, p, front, ult);
            T.check(base > 0, "奥義が当たらない");
            T.near(skillHit(helper, p, front, ult, MobResist.SKILL, 0.5F) / base, 1.0, 0.01, "スキルの耐性が奥義に効いた");
            T.near(skillHit(helper, p, front, ult, MobResist.ULTIMATE, 0.2F) / base, 0.8, 0.01, "奥義の耐性 20%");
            // 通常攻撃: スキルでない光の弾の傷
            MagicBolt bolt = MagicBolt.shoot(p, HitGrade.LIGHT, 1F);
            T.check(bolt != null && bolt.skill() == null, "弾が無い");
            DamageSource src = p.damageSources().indirectMagic(bolt, p);
            T.check(MobResist.NORMAL.equals(MobResist.kindOf(src)), "通常攻撃の傷と見ない: " + MobResist.kindOf(src));
            float n0 = boltHit(helper, front, src);
            T.near(boltHit(helper, front, src, MobResist.NORMAL, 0.2F) / n0, 0.8, 0.01, "通常攻撃の耐性 20%");
            T.near(boltHit(helper, front, src, MobResist.SKILL, 0.5F, MobResist.ULTIMATE, 0.5F) / n0, 1.0, 0.01, "ほかの種類の耐性が通常攻撃に効いた");
            bolt.discard();
            helper.succeed();
        });
    }

    private static float boltHit(GameTestHelper helper, float yaw, DamageSource src, Object... kv) {
        MmmoMob m = target(helper, yaw);
        for (int i = 0; i + 1 < kv.length; i += 2) MobResist.testSet(m, (String) kv[i], ((Number) kv[i + 1]).floatValue());
        m.invulnerableTime = 0;
        float before = m.getHealth();
        m.hurt(src, 10F);
        float d = before - m.getHealth();
        MobResist.testClear(m);
        m.discard();
        return d;
    }

    /** 付けた値(主題から。ボスだけ)と、図録に出す名前。雑魚と精鋭には付けない。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void bossResistValues(GameTestHelper helper) {
        T.check(MobDefs.of("vessel_colossus").resistOf(MobResist.CRIT) == 0.5F && MobDefs.of("vessel_colossus").resistOf(MobResist.BACK) == 0.5F
                && MobDefs.of("vessel_colossus").resistOf(MobResist.ULTIMATE) == 0.2F, "巨像の耐性");
        T.check(MobDefs.of("moth_swarm").resistOf(MobResist.BACK) == 1F && MobDefs.of("mirage_queen").resistOf(MobResist.SKILL) == 0.3F
                && MobDefs.of("hollow_knight").resistOf(MobResist.NORMAL) == 0.2F && MobDefs.of("sunken_ash_king").resistOf(MobResist.ULTIMATE) == 0.3F, "ボスの耐性");
        T.check(MobDefs.of("glacier_mammoth").resistOf("freeze") == 1F && MobDefs.of("glacier_mammoth").resistOf("burn") == 0F, "氷河担ぎの古象の凍結と燃焼");
        var lang = T.resourceJson("/assets/mmmo/lang/ja_jp.json").getAsJsonObject();
        java.util.Set<String> kinds = java.util.Set.of(MobResist.CRIT, MobResist.SKILL, MobResist.BACK, MobResist.NORMAL, MobResist.ULTIMATE);
        for (String k : kinds) T.check(lang.has("effect.mmmo." + k), "名前が無い: " + k);
        java.util.Map<net.minecraft.resources.ResourceLocation, com.mmmo.mob.MobDef> all = new java.util.HashMap<>(MobDefs.LOADER.defaults());
        all.putAll(MobDefs.LOADER.all());
        int bosses = 0;
        for (var e : all.entrySet()) {
            boolean has = e.getValue().resist().keySet().stream().anyMatch(kinds::contains);
            if (!has) continue;
            T.check(e.getValue().role() == com.mmmo.core.balance.MobRole.BOSS, "ボスでない敵に付いている: " + e.getKey());
            bosses++;
        }
        T.check(bosses == 28, "耐性を付けたボスの数 " + bosses);
        helper.succeed();
    }

    /** 移動速度低下の耐性: 持続がその分縮む(100% で付かない)。耐性の無い敵はそのまま。名前がある。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void slowResist(GameTestHelper helper) {
        MmmoMob m = target(helper, 0F);
        var slow = net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN;
        m.addEffect(new net.minecraft.world.effect.MobEffectInstance(slow, 100, 1));
        T.check(m.getEffect(slow) != null && m.getEffect(slow).getDuration() == 100, "耐性の無い敵の持続");
        m.removeEffect(slow);
        MobResist.testSet(m, MobResist.SLOW, 0.8F);
        m.addEffect(new net.minecraft.world.effect.MobEffectInstance(slow, 100, 1));
        T.check(m.getEffect(slow) != null && m.getEffect(slow).getDuration() == 20 && m.getEffect(slow).getAmplifier() == 1, "耐性 80% の持続 "
                + (m.getEffect(slow) == null ? "付かない" : m.getEffect(slow).getDuration()));
        m.removeEffect(slow);
        MobResist.testSet(m, MobResist.SLOW, 1F);
        m.addEffect(new net.minecraft.world.effect.MobEffectInstance(slow, 100, 1));
        T.check(m.getEffect(slow) == null, "耐性 100% で付いた");
        MobResist.testClear(m);
        for (String id : java.util.List.of("frost_koi", "wisp_shroud", "canopy_weaver", "sunken_ash_king"))
            T.check(MobDefs.of(id).resistOf(MobResist.SLOW) > 0F, id + " の移動速度低下の耐性");
        T.check(T.resourceJson("/assets/mmmo/lang/ja_jp.json").getAsJsonObject().has("effect.mmmo.slow"), "移動速度低下の名前が無い");
        m.discard();
        helper.succeed();
    }
}
