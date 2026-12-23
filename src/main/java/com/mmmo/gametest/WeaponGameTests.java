package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeelDefs;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitStop;
import com.mmmo.combat.motion.MmmoAttackAnimation;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.motion.Motions;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.combat.weapon.HeavyAttack;
import com.mmmo.combat.weapon.MmmoCombatSkills;
import com.mmmo.combat.weapon.WeaponDef;
import com.mmmo.combat.weapon.WeaponDefs;
import com.mmmo.combat.weapon.WeaponTypes;
import com.mmmo.core.registry.ModItems;
import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.LivingMotions;
import yesman.epicfight.api.animation.AnimationPlayer;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.animation.types.DodgeAnimation;
import yesman.epicfight.api.animation.types.GuardAnimation;
import yesman.epicfight.api.ex_cap.data.Moveset;
import yesman.epicfight.skill.guard.GuardSkill;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.item.CapabilityItem;
import yesman.epicfight.world.capabilities.item.WeaponCapability;

/**
 * 武器への動きの割り当て: 自作の武器アイテムが自作の武器型になり、コンボの並びが決めた通りで、どの段もサーバーで再生すると表の時刻に当たる。
 * プレイヤーの模擬には Epic Fight の体が付かない(KNOWHOW §8)ので、再生と命中はハスクで確かめる。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class WeaponGameTests {

    private static final float DISTANCE = 1.3F;
    private static final float EPS = 1.0E-3F;

    /** 剣のアイテムは武器型 mmmo:sword になり、コンボは「1段・2段・3段・ダッシュ・空中」の順。 */
    @GameTest(template = "empty")
    public static void swordUsesMmmoWeaponType(GameTestHelper helper) {
        CapabilityItem cap = EpicFightCapabilities.getItemStackCapability(new ItemStack(ModItems.SWORD.get()));
        T.check(cap instanceof WeaponCapability, "剣に Epic Fight の武器型が付いていない: " + cap.getClass().getSimpleName());
        T.check(cap.getWeaponCategory() == CapabilityItem.WeaponCategories.SWORD, "剣の分類: " + cap.getWeaponCategory());
        Moveset moveset = ((WeaponCapability) cap).getMovesetForStyle(CapabilityItem.Styles.ONE_HAND);
        T.check(moveset != null, "片手持ちのムーブセットが無い");
        List<AnimationManager.AnimationAccessor<? extends AttackAnimation>> combo = moveset.getComboAttackAnimations();
        String[] want = {WeaponTypes.SWORD_COMBO[0], WeaponTypes.SWORD_COMBO[1], WeaponTypes.SWORD_COMBO[2], WeaponTypes.SWORD_DASH, WeaponTypes.SWORD_AIR};
        T.check(combo.size() == want.length, "コンボの数: " + combo.size());
        for (int i = 0; i < want.length; i++) {
            T.check(combo.get(i) != null && combo.get(i) == Motions.get(want[i]), "コンボ " + i + " 番目が " + want[i] + " ではない");
            T.check(combo.get(i).get() instanceof MmmoAttackAnimation, want[i] + " が自作の攻撃の動きではない");
        }
        T.check(Motions.attack(WeaponTypes.SWORD_HEAVY) != null && Motions.get(WeaponTypes.SWORD_CHARGE) != null, "強攻撃の動きが登録されていない");
        T.check(MotionTiming.get(WeaponTypes.SWORD_HEAVY).grade() == HitGrade.HEAVY, "強攻撃の段階が heavy ではない");
        helper.succeed();
    }

    /**
     * 武器型の共通の確かめ(P2b の新しい武器): 分類・持ち方・コンボの並び(段…、ダッシュ、空中)・強攻撃の登録、
     * 攻撃力が「Lv1 の想定の秒間ダメージをコンボの一巡で出す値」の ±15% に入ること(一巡 = 各段の、次の段が出せる時刻の合計)。
     */
    private static void checkWeapon(net.minecraft.world.item.Item item, CapabilityItem.WeaponCategories category, CapabilityItem.Styles style,
                                    String[] comboNames, String dash, String air, String charge, String heavy, double attack) {
        String label = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath();
        CapabilityItem cap = EpicFightCapabilities.getItemStackCapability(new ItemStack(item));
        T.check(cap instanceof WeaponCapability, label + " に Epic Fight の武器型が付いていない: " + cap.getClass().getSimpleName());
        T.check(cap.getWeaponCategory() == category, label + " の分類: " + cap.getWeaponCategory());
        Moveset moveset = ((WeaponCapability) cap).getMovesetForStyle(style);
        T.check(moveset != null, label + " の持ち方 " + style + " のムーブセットが無い");
        List<AnimationManager.AnimationAccessor<? extends AttackAnimation>> combo = moveset.getComboAttackAnimations();
        List<String> want = new java.util.ArrayList<>(List.of(comboNames));
        want.add(dash);
        want.add(air);
        T.check(combo.size() == want.size(), label + " のコンボの数: " + combo.size());
        double cycle = 0;
        for (int i = 0; i < want.size(); i++) {
            T.check(combo.get(i) != null && combo.get(i) == Motions.get(want.get(i)), label + " のコンボ " + i + " 番目が " + want.get(i) + " ではない");
            if (i < comboNames.length) cycle += MotionTiming.get(want.get(i)).realRecovery();
        }
        T.check(Motions.get(heavy) != null && Motions.get(charge) != null, label + " の強攻撃の動きが登録されていない");
        T.check(MotionTiming.get(heavy).grade() == HitGrade.HEAVY, label + " の強攻撃の段階が heavy ではない");
        T.check(com.mmmo.combat.weapon.WeaponDefs.of(new ItemStack(item)) != null, label + " の強攻撃の定義が無い");
        double dps = (com.mmmo.core.balance.Baseline.HAND_ATTACK + attack) * comboNames.length / cycle;
        double base = com.mmmo.core.balance.Baseline.playerDps(com.mmmo.core.balance.Baseline.data(), 1);
        T.check(Math.abs(dps / base - 1.0) <= 0.15, label + " の秒間ダメージ " + dps + " が想定 " + base + " の ±15% に無い(一巡 " + cycle + " 秒)");
    }

    /** 槍(戦士。P2b): 武器型 mmmo:spear、両手、コンボ 3 段・ダッシュ・空中、強攻撃。 */
    @GameTest(template = "empty")
    public static void spearUsesMmmoWeaponType(GameTestHelper helper) {
        checkWeapon(ModItems.SPEAR.get(), CapabilityItem.WeaponCategories.SPEAR, CapabilityItem.Styles.TWO_HAND, WeaponTypes.SPEAR_COMBO,
                WeaponTypes.SPEAR_DASH, WeaponTypes.SPEAR_AIR, WeaponTypes.SPEAR_CHARGE, WeaponTypes.SPEAR_HEAVY, ModItems.SPEAR_ATTACK_DAMAGE);
        helper.succeed();
    }

    /** 弓(弓手。P2b): 武器型 mmmo:bow、両手、3 射・ダッシュ・空中(どれも矢を撃つ動き)、強攻撃。 */
    @GameTest(template = "empty")
    public static void bowUsesMmmoWeaponType(GameTestHelper helper) {
        checkWeapon(ModItems.BOW.get(), CapabilityItem.WeaponCategories.LONGSWORD, CapabilityItem.Styles.TWO_HAND, WeaponTypes.BOW_COMBO,
                WeaponTypes.BOW_DASH, WeaponTypes.BOW_AIR, WeaponTypes.BOW_CHARGE, WeaponTypes.BOW_HEAVY, ModItems.BOW_ATTACK_DAMAGE);
        for (String name : WeaponTypes.BOW_COMBO) T.check(MotionTiming.get(name).kind() == MotionTiming.Kind.SHOT, name + " が矢を撃つ動き(shot)ではない");
        T.check(MotionTiming.get(WeaponTypes.BOW_HEAVY).kind() == MotionTiming.Kind.SHOT, "弓の強攻撃が矢を撃つ動きではない");
        T.check(Motions.attack(WeaponTypes.BOW_HEAVY) != null && MotionTiming.get(WeaponTypes.BOW_CHARGE).kind() == MotionTiming.Kind.ACTION, "弓の強攻撃(構えと放つ動き)が強攻撃の仕組みで使えない");
        helper.succeed();
    }

    /** 短剣(暗殺者。P2b): 武器型 mmmo:dagger、片手、コンボ 3 段・ダッシュ・空中、強攻撃。 */
    @GameTest(template = "empty")
    public static void daggerUsesMmmoWeaponType(GameTestHelper helper) {
        checkWeapon(ModItems.DAGGER.get(), CapabilityItem.WeaponCategories.DAGGER, CapabilityItem.Styles.ONE_HAND, WeaponTypes.DAGGER_COMBO,
                WeaponTypes.DAGGER_DASH, WeaponTypes.DAGGER_AIR, WeaponTypes.DAGGER_CHARGE, WeaponTypes.DAGGER_HEAVY, ModItems.DAGGER_ATTACK_DAMAGE);
        T.check(EpicFightCapabilities.getItemStackCapability(new ItemStack(ModItems.DAGGER.get())).canBePlacedOffhand(), "短剣を左手に持てない");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_dagger1")
    public static void daggerCombo1Hits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.DAGGER_COMBO[0], ModItems.DAGGER.get(), 0.9F);
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_dagger3")
    public static void daggerCombo3Hits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.DAGGER_COMBO[2], ModItems.DAGGER.get(), 0.9F);
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_dagger_heavy")
    public static void daggerHeavyHits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.DAGGER_HEAVY, ModItems.DAGGER.get(), 0.9F);
    }

    /** 背後の判定(暗殺者の影走り): 相手の背中の側に居る時だけ背後。正面と真横は背後でない。 */
    @GameTest(template = "empty")
    public static void backAttackNeedsToBeBehind(GameTestHelper helper) {
        Husk target = helper.spawnWithNoFreeWill(EntityType.HUSK, 4.5F, 2F, 4.5F);
        Husk attacker = helper.spawnWithNoFreeWill(EntityType.HUSK, 4.5F, 2F, 2.5F);
        target.setYBodyRot(0F);
        // 体の向き 0 度 = +z を向く。攻める側が -z の側(背中の側)に居れば背後
        T.check(com.mmmo.skill.SkillEffects.behind(attacker, target), "背中の側に居るのに背後でない");
        attacker.setPos(target.getX(), target.getY(), target.getZ() + 2);
        T.check(!com.mmmo.skill.SkillEffects.behind(attacker, target), "正面に居るのに背後になった");
        attacker.setPos(target.getX() + 2, target.getY(), target.getZ());
        T.check(!com.mmmo.skill.SkillEffects.behind(attacker, target), "真横に居るのに背後になった");
        com.mmmo.skill.SkillDef def = com.mmmo.skill.SkillDefs.of("shadow_step");
        T.check(def != null && def.extra().backScale() == 1.5F && com.mmmo.skill.SkillDefs.of("sword_lunge").extra().backScale() == 1F, "影走りの背後の倍率");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_spear1")
    public static void spearCombo1Hits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.SPEAR_COMBO[0], ModItems.SPEAR.get());
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_spear2")
    public static void spearCombo2Hits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.SPEAR_COMBO[1], ModItems.SPEAR.get());
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_spear3")
    public static void spearCombo3Hits(GameTestHelper helper) {
        // 突きは穂先の側だけに当たりがある(槍の当たり判定は手元から離れている)。槍の間合いに的を置く
        expectHit(helper, WeaponTypes.SPEAR_COMBO[2], ModItems.SPEAR.get(), 2.0F);
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_spear_dash")
    public static void spearDashHits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.SPEAR_DASH, ModItems.SPEAR.get());
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_spear_heavy")
    public static void spearHeavyHits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.SPEAR_HEAVY, ModItems.SPEAR.get());
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_sword2")
    public static void swordCombo2Hits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.SWORD_COMBO[1]);
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_sword3")
    public static void swordCombo3Hits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.SWORD_COMBO[2]);
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_sword_dash")
    public static void swordDashHits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.SWORD_DASH);
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_sword_air")
    public static void swordAirHits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.SWORD_AIR);
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_sword_heavy")
    public static void swordHeavyHits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.SWORD_HEAVY);
    }

    /** 剣の見た目の大きさは当たり判定(Epic Fight の長剣の形)に合わせて Epic Fight の長剣と同じ 1.5 倍、軌跡の先端も長剣の長さ。 */
    @GameTest(template = "empty")
    public static void swordSizedLikeLongsword(GameTestHelper helper) {
        var display = T.resourceJson("/assets/mmmo/models/item/sword.json").getAsJsonObject().getAsJsonObject("display");
        T.check(display != null, "剣の手持ちの大きさの設定が無い");
        for (String view : new String[] {"thirdperson_righthand", "firstperson_righthand"}) {
            var scale = display.getAsJsonObject(view).getAsJsonArray("scale");
            T.near(scale.get(0).getAsFloat(), 1.5F, 1e-6, view + " の大きさ");
            T.near(scale.get(1).getAsFloat(), 1.5F, 1e-6, view + " の大きさ");
        }
        var end = T.resourceJson("/assets/mmmo/item_skins/sword.json").getAsJsonObject().getAsJsonObject("trail").getAsJsonArray("end_pos");
        T.near(end.get(2).getAsFloat(), -1.8F, 1e-6, "軌跡の先端");
        helper.succeed();
    }

    /** 杖のアイテムは武器型 mmmo:staff になり、コンボは打撃(Epic Fight の長剣の動き)の「1段・2段・3段・ダッシュ・空中」。強攻撃は瞑想。 */
    @GameTest(template = "empty")
    public static void staffUsesMmmoWeaponType(GameTestHelper helper) {
        CapabilityItem cap = EpicFightCapabilities.getItemStackCapability(new ItemStack(ModItems.STAFF.get()));
        T.check(cap instanceof WeaponCapability, "杖に Epic Fight の武器型が付いていない: " + cap.getClass().getSimpleName());
        Moveset moveset = ((WeaponCapability) cap).getMovesetForStyle(CapabilityItem.Styles.TWO_HAND);
        T.check(moveset != null, "両手持ちのムーブセットが無い");
        List<AnimationManager.AnimationAccessor<? extends AttackAnimation>> combo = moveset.getComboAttackAnimations();
        String[] want = {WeaponTypes.STAFF_COMBO[0], WeaponTypes.STAFF_COMBO[1], WeaponTypes.STAFF_COMBO[2], WeaponTypes.STAFF_DASH, WeaponTypes.STAFF_AIR};
        T.check(combo.size() == want.length, "コンボの数: " + combo.size());
        for (int i = 0; i < want.length; i++) {
            T.check(combo.get(i) != null && combo.get(i) == Motions.get(want[i]), "コンボ " + i + " 番目が " + want[i] + " ではない");
            T.check(combo.get(i).get() instanceof MmmoAttackAnimation, want[i] + " が打撃の動きではない");
        }
        T.check(Motions.get(WeaponTypes.STAFF_HEAVY) != null && Motions.get(WeaponTypes.STAFF_CHARGE) != null, "瞑想の動きが登録されていない");
        T.check(MotionTiming.get(WeaponTypes.STAFF_HEAVY).kind() == MotionTiming.Kind.ACTION, "瞑想の終わりに当たりがある");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_staff1")
    public static void staffCombo1Hits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.STAFF_COMBO[0], ModItems.STAFF.get());
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_staff2")
    public static void staffCombo2Hits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.STAFF_COMBO[1], ModItems.STAFF.get());
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_staff3")
    public static void staffCombo3Hits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.STAFF_COMBO[2], ModItems.STAFF.get());
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_staff_dash")
    public static void staffDashHits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.STAFF_DASH, ModItems.STAFF.get());
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_staff_air")
    public static void staffAirHits(GameTestHelper helper) {
        expectHit(helper, WeaponTypes.STAFF_AIR, ModItems.STAFF.get());
    }

    /** 杖の強攻撃(瞑想): 溜めた割合で長さが伸びる効果 mmmo:meditation が付き、その間 Iron's Spells のマナの回復が定義の倍率になる。 */
    @GameTest(template = "empty")
    public static void staffMeditationRaisesManaRegen(GameTestHelper helper) {
        WeaponDef def = WeaponDefs.of(new ItemStack(ModItems.STAFF.get()));
        T.check(def != null && def.manaRegen().isPresent(), "杖の定義に mana_regen が無い");
        WeaponDef.ManaRegen regen = def.manaRegen().get();
        T.near(regen.multiplier(), 2F, 1e-6, "瞑想の倍率(依頼者の決定: 2 倍)");
        T.check(regen.maxTicks() == 200, "最大の瞑想の長さ(依頼者の決定: 10 秒): " + regen.maxTicks());
        var player = T.fakePlayer(helper, "meditation");
        var attr = player.getAttribute(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MANA_REGEN);
        double before = attr.getValue();
        int shortTicks = HeavyAttack.meditate(player, def, 0);
        T.check(shortTicks == regen.minTicks(), "溜めなしの長さ: " + shortTicks);
        var effect = player.getEffect(com.mmmo.core.registry.ModEffects.MEDITATION);
        T.check(effect != null && effect.getDuration() == regen.minTicks(), "瞑想の効果が付いていない: " + effect);
        T.near(attr.getValue(), before * regen.multiplier(), 1e-6, "瞑想中のマナの回復(前 " + before + ")");
        player.removeEffect(com.mmmo.core.registry.ModEffects.MEDITATION);
        T.near(attr.getValue(), before, 1e-6, "瞑想が解けたらマナの回復が戻る");
        int longTicks = HeavyAttack.meditate(player, def, HeavyAttack.maxChargeTicks(def));
        T.check(longTicks == regen.maxTicks() && player.getEffect(com.mmmo.core.registry.ModEffects.MEDITATION).getDuration() == regen.maxTicks(), "最大まで溜めた長さ: " + longTicks);
        player.removeEffect(com.mmmo.core.registry.ModEffects.MEDITATION);
        T.check(HeavyAttack.meditate(player, WeaponDefs.of(new ItemStack(ModItems.SWORD.get())), 40) == 0, "剣の強攻撃で瞑想になる");
        helper.succeed();
    }

    /** 魔力弾は、まっすぐ飛んで最初の相手に「撃った側の攻撃力 × 倍率」の傷を与え、打撃演出(ヒットストップ)を出して消える。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "weapon_bolt")
    public static void magicBoltHitsAndPlaysHitFeel(GameTestHelper helper) {
        Husk shooter = helper.spawnWithNoFreeWill(EntityType.HUSK, 6.5F, 2F, 3.5F);
        // 的は敵でない物(敵の弾は敵に当たらない)
        net.minecraft.world.entity.animal.Pig target = helper.spawnWithNoFreeWill(EntityType.PIG, 6.5F, 2F, 9.5F);
        shooter.setNoGravity(true);
        target.setNoGravity(true);
        shooter.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.STAFF.get()));
        shooter.setTarget(target);
        float full = target.getHealth();
        MagicBolt[] bolt = {null};
        helper.runAfterDelay(5, () -> {
            bolt[0] = MagicBolt.shoot(shooter, HitGrade.HEAVY, 2F);
            T.check(bolt[0] != null, "弾が出ない");
            T.near(bolt[0].damage(), shooter.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * 2, 1e-3, "弾の威力(攻撃力 × 2)");
            T.check(bolt[0].damage() > ModItems.STAFF_ATTACK_DAMAGE * 2, "杖の攻撃力が弾に乗っていない: " + bolt[0].damage());
        });
        helper.succeedWhen(() -> {
            if (bolt[0] == null || target.getHealth() >= full) throw new GameTestAssertException("まだ当たっていない");
            T.check(!bolt[0].isAlive(), "当たった弾が消えていない");
            T.check(HitStop.isStopped(target) || helper.getTick() > 5 + 10, "弾が当たったのにヒットストップが掛かっていない");
        });
    }

    /** 通常攻撃の弾(setNoHitStop。弓・投げ刃)は、当たっても誰も止めない(依頼者の指示 2026-12-23)。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "weapon_bolt_nostop")
    public static void normalBoltHasNoHitStop(GameTestHelper helper) {
        Husk shooter = helper.spawnWithNoFreeWill(EntityType.HUSK, 6.5F, 2F, 3.5F);
        net.minecraft.world.entity.animal.Pig target = helper.spawnWithNoFreeWill(EntityType.PIG, 6.5F, 2F, 9.5F);
        shooter.setNoGravity(true);
        target.setNoGravity(true);
        shooter.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.STAFF.get()));
        shooter.setTarget(target);
        float full = target.getHealth();
        helper.runAfterDelay(5, () -> {
            MagicBolt bolt = MagicBolt.shoot(shooter, HitGrade.HEAVY, 1F);
            T.check(bolt != null, "弾が出ない");
            bolt.setNoHitStop();
        });
        helper.onEachTick(() -> T.check(!HitStop.isStopped(target) && !HitStop.isStopped(shooter), "通常攻撃の弾で止まった"));
        helper.succeedWhen(() -> {
            if (target.getHealth() >= full) throw new GameTestAssertException("まだ当たっていない");
        });
    }

    /** 通常攻撃の弾でも、会心なら止まる(依頼者の指示 2026-12-23「会心だけ入れて」)。会心でない時は上の試験。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "weapon_bolt_crit")
    public static void critNormalBoltHasHitStop(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "crit_stop");
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 2, 3.5));
        p.moveTo(at.x, at.y, at.z, 0F, 0F);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.STAFF.get()));
        p.getAttribute(com.mmmo.core.registry.ModAttributes.CRIT_CHANCE).addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                Mmmo.id("test_crit"), 5.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        net.minecraft.world.entity.animal.IronGolem target = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 6.5F, 2F, 8.5F);
        target.setNoGravity(true);
        float full = target.getHealth();
        boolean[] stopped = {false};
        helper.runAfterDelay(5, () -> {
            MagicBolt bolt = MagicBolt.shoot(p, HitGrade.LIGHT, 1F);
            T.check(bolt != null, "弾が出ない");
            bolt.setNoHitStop();
        });
        helper.onEachTick(() -> stopped[0] |= HitStop.isStopped(target) && HitStop.isStopped(p));
        helper.succeedWhen(() -> {
            if (target.getHealth() >= full) throw new GameTestAssertException("まだ当たっていない");
            if (!stopped[0]) throw new GameTestAssertException("会心の通常攻撃で止まらない");
        });
    }

    /** 武器の定義(強攻撃)が JSON から読めて、溜めた割合から倍率が出る。 */
    @GameTest(template = "empty")
    public static void weaponDefsLoadAndScale(GameTestHelper helper) {
        T.check(WeaponDefs.LOADER.filesFound() >= 2, "武器の定義の JSON が読めていない: " + WeaponDefs.LOADER.filesFound());
        for (var item : List.of(ModItems.SWORD.get(), ModItems.STAFF.get())) {
            WeaponDef def = WeaponDefs.of(new ItemStack(item));
            T.check(def != null, item + " の武器の定義が無い");
            T.check(MotionTiming.get(def.charge()) != null && MotionTiming.get(def.charge()).kind() == MotionTiming.Kind.ACTION, def.charge() + " が行動の動きではない");
            if (def.manaRegen().isEmpty())
                T.check(Motions.attack(def.heavy()) != null && MotionTiming.get(def.heavy()).grade() == HitGrade.HEAVY, def.heavy() + " が強攻撃の動きではない");
            else
                T.check(Motions.get(def.heavy()) != null && MotionTiming.get(def.heavy()).kind() == MotionTiming.Kind.ACTION, def.heavy() + " が瞑想の終わりの動きではない");
            int max = HeavyAttack.maxChargeTicks(def);
            T.check(max == MotionTiming.get(def.charge()).totalTicks() && max > def.minChargeTicks(), "最大の溜め時間: " + max);
            T.near(HeavyAttack.chargeRatio(def, 0), 0, 1e-6, "溜めなしの割合");
            T.near(HeavyAttack.chargeRatio(def, def.minChargeTicks()), 0, 1e-6, "最低の溜め時間ちょうどの割合");
            T.near(HeavyAttack.chargeRatio(def, max), 1, 1e-6, "最大まで溜めた割合");
            T.near(HeavyAttack.chargeRatio(def, max + 50), 1, 1e-6, "溜めすぎても 1 で止まる");
            T.near(def.scale(0), def.heavyScaleMin(), 1e-6, "溜めなしの倍率");
            T.near(def.scale(1), def.heavyScaleMax(), 1e-6, "最大の倍率");
            // 瞑想(杖)は威力の倍率を使わない(溜めで伸びるのは効果の長さ。staffMeditationRaisesManaRegen)
            if (def.manaRegen().isEmpty()) T.check(def.scale(0.5F) > def.scale(0) && def.scale(0.5F) < def.scale(1), "倍率は溜めるほど上がる");
        }
        T.check(WeaponDefs.of(new ItemStack(net.minecraft.world.item.Items.IRON_SWORD)) == null && WeaponDefs.of(ItemStack.EMPTY) == null, "武器でない物に定義が付いている");
        helper.succeed();
    }

    /** 強攻撃の溜めの倍率は、放つ動きの傷にだけ掛かる(同じ動きで倍率なしの 2 倍になる)。 */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "weapon_heavy_scale")
    public static void heavyChargeScalesDamage(GameTestHelper helper) {
        float scale = 2F;
        float[] dealt = new float[2];
        for (int i = 0; i < 2; i++) {
            int n = i;
            float x = 3.5F + i * 6F;
            Husk attacker = helper.spawnWithNoFreeWill(EntityType.HUSK, x, 2F, 5.5F);
            // 鎧の無い相手で比べる(鎧があると傷が比例しない)
            net.minecraft.world.entity.animal.IronGolem target = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, x, 2F, 5.5F + DISTANCE + 0.5F);
            attacker.setNoGravity(true);
            target.setNoGravity(true);
            attacker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.SWORD.get()));
            attacker.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
            attacker.setYBodyRot(attacker.getYRot());
            attacker.setYHeadRot(attacker.getYRot());
            attacker.setTarget(target);
            float full = target.getHealth();
            helper.runAfterDelay(5, () -> {
                LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(attacker, LivingEntityPatch.class);
                if (n == 1) HeavyAttack.setPendingScale(attacker, WeaponTypes.SWORD_HEAVY, scale);
                patch.playAnimationSynchronized(Motions.get(WeaponTypes.SWORD_HEAVY), 0F);
            });
            helper.onEachTick(() -> dealt[n] = full - target.getHealth());
        }
        helper.succeedWhen(() -> {
            if (dealt[0] <= 0 || dealt[1] <= 0) throw new GameTestAssertException("まだ両方当たっていない: " + dealt[0] + " / " + dealt[1]);
            T.near(dealt[1], dealt[0] * scale, 0.05, "溜めの倍率 " + scale + " を掛けた傷(倍率なし " + dealt[0] + ")");
        });
    }

    /**
     * 武器軌跡: 剣の見た目の設定(item_skins)に帯の形があり、剣の攻撃の動きには「当たりの始まりの直前 〜 当たりの終わり」に帯を出す時刻がある。
     * 帯はクライアントだけで出る(Epic Fight の swing_trail)。ここでは設定の形と時刻だけを確かめる(見た目は未確認)。
     */
    @GameTest(template = "empty")
    public static void swordTrailDefined(GameTestHelper helper) {
        var skin = T.resourceJson("/assets/mmmo/item_skins/sword.json").getAsJsonObject();
        T.check(skin.has("trail"), "剣の見た目の設定に trail が無い");
        var trail = skin.getAsJsonObject("trail");
        T.check("epicfight:swing_trail".equals(trail.get("particle_type").getAsString()), "剣の軌跡の粒子: " + trail.get("particle_type"));
        T.check(trail.getAsJsonArray("begin_pos").size() == 3 && trail.getAsJsonArray("end_pos").size() == 3, "剣の軌跡の根元と先端");
        String[] swordAttacks = {WeaponTypes.SWORD_COMBO[0], WeaponTypes.SWORD_COMBO[1], WeaponTypes.SWORD_COMBO[2], WeaponTypes.SWORD_DASH, WeaponTypes.SWORD_AIR, WeaponTypes.SWORD_HEAVY};
        for (String name : swordAttacks) {
            MotionTiming m = MotionTiming.get(name);
            int cut = name.lastIndexOf('/');
            // Epic Fight の動きをそのまま使う物は、軌跡も Epic Fight の補助ファイルのまま(自作の補助ファイルは置かない)
            if (m.source() != null) {
                T.check(T.class.getResourceAsStream("/assets/mmmo/animmodels/animations/" + name.substring(0, cut) + "/data" + name.substring(cut) + ".json") == null,
                        name + " に自作の軌跡の時刻が残っている(読まれない)");
                continue;
            }
            var data = T.resourceJson("/assets/mmmo/animmodels/animations/" + name.substring(0, cut) + "/data" + name.substring(cut) + ".json").getAsJsonObject();
            var effects = data.getAsJsonArray("trail_effects");
            T.check(effects != null && effects.size() == 1, name + " に軌跡の時刻が無い");
            var e = effects.get(0).getAsJsonObject();
            float start = e.get("start_time").getAsFloat(), end = e.get("end_time").getAsFloat();
            T.check("Tool_R".equals(e.get("joint").getAsString()) && "main_hand".equals(e.get("item_skin_hand").getAsString()), name + " の軌跡の骨と手");
            T.check(start >= 0 && start <= m.preDelay() + EPS && Math.abs(end - m.contact()) < EPS && end <= m.total(),
                    name + " の軌跡の時刻 " + start + "〜" + end + "(当たり " + m.preDelay() + "〜" + m.contact() + ")");
        }
        helper.succeed();
    }

    /**
     * 攻撃のテンポ(依頼者の指摘 2026-11-11「攻撃時の硬直でテンポが損なわれる」): 剣・杖の通常の段は、当たりの終わりから動けるまでが 0.35 秒以下(締めの見得を含む)、
     * 3段の一巡(動ける時刻の合計)は 1.5 秒以下(攻撃は手作りの動き: 剣 1.45 秒・杖 1.2 秒)。武器の攻撃力は一巡から基準の式(秒間 14 × 一巡 ÷ 3 − 素手 1)で出した値を超えない。
     */
    @GameTest(template = "empty")
    public static void attackTempoIsSnappy(GameTestHelper helper) {
        Object[][] sets = {{WeaponTypes.SWORD_COMBO, ModItems.SWORD_ATTACK_DAMAGE}, {WeaponTypes.STAFF_COMBO, ModItems.STAFF_ATTACK_DAMAGE}};
        for (Object[] set : sets) {
            float cycle = 0F;
            boolean handmade = true;
            for (String name : (String[]) set[0]) {
                MotionTiming m = MotionTiming.get(name);
                cycle += m.recovery();
                // Epic Fight の動きをそのまま使う段(source あり。依頼者の決定 2026-11-12)は Epic Fight の時刻のまま。硬直の上限は手作りの段だけ
                if (m.source() != null) {
                    handmade = false;
                    continue;
                }
                T.check(m.recovery() - m.contact() <= 0.35F + EPS, name + " の硬直(当たりの終わり → 動ける): " + (m.recovery() - m.contact()));
            }
            if (handmade) T.check(cycle <= 1.5F + EPS, "一巡が長い: " + cycle);
            double expect = 14.0 * cycle / 3.0 - 1.0;
            T.check((double) set[1] <= expect + 0.5, "攻撃力 " + set[1] + " が一巡 " + cycle + " 秒の基準 " + expect + " を超える");
        }
        helper.succeed();
    }

    /**
     * 回避・ガード・パリィ: 回避スキル mmmo:step と、剣・杖の構え・受け・パリィ 2 種が、本作の動き(Epic Fight の動きを土台にした物)になっている。
     */
    @GameTest(template = "empty")
    public static void defenseMotionsAreMmmo(GameTestHelper helper) {
        T.check(Motions.get(MmmoCombatSkills.STEP_FORWARD).get() instanceof DodgeAnimation && Motions.get(MmmoCombatSkills.STEP_BACKWARD).get() instanceof DodgeAnimation, "回避の動きが回避の種類ではない");
        T.check(MmmoCombatSkills.STEP.get().getConsumption() > 0 && MmmoCombatSkills.STEP.get().getConsumption() < 3F, "回避の消費(skill_parameters/step.json。2026-11-17 に 3 → 2.4)が読めていない");
        Object[][] sets = {
                {ModItems.SWORD.get(), CapabilityItem.Styles.ONE_HAND, WeaponTypes.SWORD_GUARD, WeaponTypes.SWORD_GUARD_HIT, WeaponTypes.SWORD_PARRY},
                {ModItems.STAFF.get(), CapabilityItem.Styles.TWO_HAND, WeaponTypes.STAFF_GUARD, WeaponTypes.STAFF_GUARD_HIT, WeaponTypes.STAFF_PARRY}};
        for (Object[] set : sets) {
            WeaponCapability cap = (WeaponCapability) EpicFightCapabilities.getItemStackCapability(new ItemStack((net.minecraft.world.item.Item) set[0]));
            Moveset moveset = cap.getMovesetForStyle((CapabilityItem.Styles) set[1]);
            T.check(moveset.getLivingMotionModifiers().get(LivingMotions.BLOCK) == Motions.get((String) set[2]), set[2] + " がガードの構えではない");
            var guards = moveset.getDefaultGuardAnimations();
            T.check(guards.get(GuardSkill.BlockType.GUARD).equals(List.of(Motions.get((String) set[3]))), set[3] + " がガードの受けではない");
            String[] parry = (String[]) set[4];
            T.check(guards.get(GuardSkill.BlockType.ADVANCED_GUARD).equals(List.of(Motions.get(parry[0]), Motions.get(parry[1]))), "パリィの動きが " + parry[0] + "・" + parry[1] + " ではない");
            T.check(Motions.get((String) set[3]).get() instanceof GuardAnimation && Motions.get(parry[0]).get() instanceof GuardAnimation, "受けとパリィがガードの種類ではない");
        }
        helper.succeed();
    }

    /** 回避の動き: ハスクが本作の前への回避を再生すると前へ進み、その間は相手の攻撃が当たらない。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "weapon_dodge")
    public static void dodgeMovesAndAvoids(GameTestHelper helper) {
        Husk dodger = helper.spawnWithNoFreeWill(EntityType.HUSK, 6.5F, 2F, 3.5F);
        Husk other = helper.spawnWithNoFreeWill(EntityType.HUSK, 6.5F, 2F, 8.5F);
        dodger.setNoGravity(true);
        other.setNoGravity(true);
        dodger.lookAt(EntityAnchorArgument.Anchor.EYES, other.getEyePosition());
        dodger.setYBodyRot(dodger.getYRot());
        double[] start = new double[3];
        float[] health = {0F};
        helper.runAfterDelay(5, () -> {
            start[0] = dodger.getX();
            start[1] = dodger.getZ();
            health[0] = dodger.getHealth();
            EpicFightCapabilities.getEntityPatch(dodger, LivingEntityPatch.class).playAnimationSynchronized(Motions.get(MmmoCombatSkills.STEP_FORWARD), 0F);
        });
        helper.runAfterDelay(8, () -> dodger.hurt(dodger.damageSources().mobAttack(other), 4F));
        helper.runAfterDelay(20, () -> {
            T.check(dodger.getHealth() >= health[0], "回避の間に攻撃が当たった: " + dodger.getHealth() + " / " + health[0]);
            double moved = Math.hypot(dodger.getX() - start[0], dodger.getZ() - start[1]);
            double toward = (dodger.getZ() - start[1]);
            T.check(moved > 0.8 && toward > 0.5, "回避で前へ進んでいない: 移動 " + moved + "、前へ " + toward);
            helper.succeed();
        });
    }

    /** 自作の剣を持ったハスクが name の動きを再生し、表の「当たりの始まり〜終わり」の間に的へ当たって、段階どおりのヒットストップが掛かる。 */
    private static void expectHit(GameTestHelper helper, String name) {
        expectHit(helper, name, ModItems.SWORD.get());
    }

    private static void expectHit(GameTestHelper helper, String name, net.minecraft.world.item.Item weapon) {
        expectHit(helper, name, weapon, DISTANCE);
    }

    /** distance = 攻める側と相手の間(届く距離が短い武器は近づける)。 */
    private static void expectHit(GameTestHelper helper, String name, net.minecraft.world.item.Item weapon, float distance) {
        expectHit(helper, name, weapon, distance, false);
    }

    /** 二刀流の通常攻撃の 1 段目(右)・2 段目(左)が、剣の届く所の相手に当たる(依頼者の指摘 2026-11-24「一撃目と二撃目が当たっていない」)。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void dualCombo1Hits(GameTestHelper helper) {
        expectHit(helper, "biped/combat/dual_combo1", ModItems.SWORD.get(), DISTANCE, true);
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void dualCombo2Hits(GameTestHelper helper) {
        expectHit(helper, "biped/combat/dual_combo2", ModItems.SWORD.get(), DISTANCE, true);
    }

    /** 二刀流の新しい 4 連(2026-12-02)の各段が、剣の届く所の相手に当たる(1 = 右、2 = 左、3 = 両手の X、4 = 傾き軸の回転)。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void dualSlash1Hits(GameTestHelper helper) {
        expectHit(helper, "biped/combat/dual_slash1", ModItems.SWORD.get(), DISTANCE, true);
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void dualSlash2Hits(GameTestHelper helper) {
        expectHit(helper, "biped/combat/dual_slash2", ModItems.SWORD.get(), DISTANCE, true);
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void dualSlash3Hits(GameTestHelper helper) {
        expectHit(helper, "biped/combat/dual_slash3", ModItems.SWORD.get(), DISTANCE, true);
    }

    @GameTest(template = "empty", timeoutTicks = 140)
    public static void dualSlash4Hits(GameTestHelper helper) {
        expectHit(helper, "biped/combat/dual_slash4", ModItems.SWORD.get(), DISTANCE, true);
    }

    /** offhand = 左手にも同じ武器を持たせる(二刀流)。 */
    private static void expectHit(GameTestHelper helper, String name, net.minecraft.world.item.Item weapon, float distance, boolean offhand) {
        MotionTiming m = MotionTiming.get(name);
        T.check(m != null, name + " が動きの表に無い");
        int stop = HitFeelDefs.of(m.grade()).stopTicks();

        Husk attacker = helper.spawnWithNoFreeWill(EntityType.HUSK, 6.5F, 2F, 5.5F);
        Husk target = helper.spawnWithNoFreeWill(EntityType.HUSK, 6.5F, 2F, 5.5F + distance);
        attacker.setNoGravity(true);
        target.setNoGravity(true);
        attacker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
        if (offhand) attacker.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(weapon));
        attacker.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        attacker.setYBodyRot(attacker.getYRot());
        attacker.setYHeadRot(attacker.getYRot());
        attacker.setTarget(target);

        float full = target.getHealth();
        float[] hitAt = {-1F};
        long[] hitTick = {-1L};

        // 武器を持たせると、Epic Fight がハスクに自分の戦い方(攻撃の AI)を付け直す。それが勝手に攻撃して、確かめたい動きを上書きすることがある
        // (swordAirHits・staffAirHits が時々失敗する原因: 失敗の時に再生していたのは epicfight:biped/combat/mob_onehand2)。
        // 再生の前に AI を外す(剣と杖のテストにも入れる: 依頼者の承認 2026-11-12)。
        helper.runAfterDelay(5, () -> {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(attacker, LivingEntityPatch.class);
            T.check(patch != null, "ハスクに Epic Fight の体が付いていない");
            attacker.goalSelector.removeAllGoals(g -> true);
            attacker.targetSelector.removeAllGoals(g -> true);
            patch.playAnimationSynchronized(Motions.get(name), 0F);
        });
        helper.onEachTick(() -> {
            if (hitTick[0] >= 0 || target.getHealth() >= full) return;
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(attacker, LivingEntityPatch.class);
            AnimationPlayer player = patch.<Animator>getAnimator().getPlayerFor(null);
            T.check(player.getAnimation() != null && player.getAnimation().get() instanceof MmmoAttackAnimation, name + ": 当たった時に自作の動きを再生していない(再生中: "
                    + (player.getAnimation() == null ? "なし" : player.getAnimation().registryName()) + "、" + (helper.getTick()) + " tick 目、的の最後の傷: " + target.getLastDamageSource() + ")");
            hitTick[0] = helper.getTick();
            hitAt[0] = player.getElapsedTime();
            T.check(HitStop.isStopped(attacker) && HitStop.isStopped(target), name + ": 当たったのにヒットストップが掛かっていない");
        });
        helper.succeedWhen(() -> {
            if (hitTick[0] < 0) throw new GameTestAssertException(name + ": まだ当たっていない");
            T.between(hitAt[0], m.preDelay() - EPS, m.contact() + MotionTiming.TICK + EPS, name + " が当たった時刻(表: " + m.preDelay() + "〜" + m.contact() + ")");
            if (helper.getTick() < hitTick[0] + stop + 3) throw new GameTestAssertException("ヒットストップの後を待っている");
            T.check(!HitStop.isStopped(attacker) && !HitStop.isStopped(target), name + ": ヒットストップ(" + stop + " tick)が解けていない");
        });
    }

    /**
     * 試験の置き場所が原点の近くにあること(テスト専用の Mixin が効いている証拠)。
     * 遠い座標(|x| > 840 万)では float の刻みが 1 ブロックになり、命中のテストが外れる。
     */
    @GameTest(template = "empty")
    public static void testsRunNearOrigin(GameTestHelper helper) {
        net.minecraft.core.BlockPos at = helper.absolutePos(net.minecraft.core.BlockPos.ZERO);
        T.check(Math.abs(at.getX()) < 100_000 && Math.abs(at.getZ()) < 100_000, "試験の置き場所が遠い: " + at.toShortString());
        T.check(Math.abs(at.getX()) > 1_000 && Math.abs(at.getZ()) > 1_000, "試験の置き場所が島と重なる: " + at.toShortString());
        helper.succeed();
    }
}
