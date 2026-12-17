package com.mmmo.combat.weapon;

import com.mmmo.Mmmo;
import com.mmmo.combat.motion.Motions;
import yesman.epicfight.api.ex_cap.data.Moveset;
import yesman.epicfight.gameasset.ColliderPreset;
import yesman.epicfight.registry.deferred.ItemPresetRegister;
import yesman.epicfight.registry.deferred.MovesetRegister;
import yesman.epicfight.registry.deferred.holders.DeferredMoveset;
import yesman.epicfight.registry.deferred.holders.DeferredWeapon;
import yesman.epicfight.registry.entries.EpicFightProviderConditionals;
import yesman.epicfight.world.capabilities.item.CapabilityItem;
import yesman.epicfight.world.capabilities.item.WeaponCapability;
import yesman.epicfight.api.animation.LivingMotions;
import yesman.epicfight.skill.guard.GuardSkill;

/**
 * 自作の武器型(Epic Fight の ex_cap)。武器種ごとに「どの動きを、どの順で出すか」をここで決める。
 * アイテムへの割り当ては data/mmmo/capabilities/weapons/<アイテム名>.json の "type": "mmmo:<型>"。
 * コンボの並びの約束(Epic Fight の ComboAttacks): 最後の2つが「ダッシュ攻撃」「空中攻撃」、その前が通常の段。
 * 命中の音と粒子は共通の打撃演出(HitFeel)が出す。ここでは Epic Fight の音を付けない。
 */
public final class WeaponTypes {

    public static final MovesetRegister MOVESETS = MovesetRegister.create(Mmmo.MOD_ID);
    public static final ItemPresetRegister PRESETS = ItemPresetRegister.create(Mmmo.MOD_ID);

    /** 剣の通常攻撃の段(動きの表の名前)。3段。 */
    public static final String[] SWORD_COMBO = {"biped/combat/sword_combo1", "biped/combat/sword_combo2", "biped/combat/sword_combo3"};
    public static final String SWORD_DASH = "biped/combat/sword_dash";
    public static final String SWORD_AIR = "biped/combat/sword_air";
    /** 剣の強攻撃(溜めの構えと、放つ動き)。 */
    public static final String SWORD_CHARGE = "biped/combat/sword_charge";
    public static final String SWORD_HEAVY = "biped/combat/sword_heavy";
    /** 剣のガード(構え・受け・パリィ 2 種を交互)。Epic Fight の片手剣のガードを土台にした本作の動き。崩された時は Epic Fight のまま。 */
    public static final String SWORD_GUARD = "biped/skill/guard_sword";
    public static final String SWORD_GUARD_HIT = "biped/skill/guard_sword_hit";
    public static final String[] SWORD_PARRY = {"biped/skill/parry_sword1", "biped/skill/parry_sword2"};

    public static final DeferredMoveset SWORD_1H = MOVESETS.registerMoveset("sword_1h", () -> Moveset.builder()
            .addLivingMotionModifier(LivingMotions.BLOCK, Motions.get(SWORD_GUARD))
            .addGuardAnimations(GuardSkill.BlockType.GUARD, Motions.get(SWORD_GUARD_HIT))
            .addGuardAnimations(GuardSkill.BlockType.ADVANCED_GUARD, Motions.get(SWORD_PARRY[0]), Motions.get(SWORD_PARRY[1]))
            .addComboAttacks(Motions.attack(SWORD_COMBO[0]), Motions.attack(SWORD_COMBO[1]), Motions.attack(SWORD_COMBO[2]),
                    Motions.attack(SWORD_DASH), Motions.attack(SWORD_AIR)));

    /** 二刀流(双剣士。2026-11-20 から騎士の上級職で剣 2 本): 4 段。突進と空中は一刀と同じ。
     *  2026-12-02 から依頼者の指示書の新しい 4 連(tools/gen_dual_anime.py)。前の 4 連は DUAL_COMBO_PREV に残す(依頼者の指示「前のやつは消さずに残しといて」)。 */
    /*  4 撃目は前の 4 連の回転(dual_combo4)に戻した(依頼者「4撃目は前の回転に戻して」2026-12-02)。傾き軸の回転斬り(dual_slash4)は動きの表と登録に残す。 */
    public static final String[] DUAL_COMBO = {"biped/combat/dual_slash1", "biped/combat/dual_slash2", "biped/combat/dual_slash3", "biped/combat/dual_combo4"};
    /** 前の 4 連(tools/gen_theory_motions.py)。動きの表と登録には残っている。戻す時は DUAL_COMBO をこれに替える。 */
    public static final String[] DUAL_COMBO_PREV = {"biped/combat/dual_combo1", "biped/combat/dual_combo2", "biped/combat/dual_combo3", "biped/combat/dual_combo4"};
    public static final DeferredMoveset SWORD_DUAL = MOVESETS.registerMoveset("sword_dual", () -> Moveset.builder()
            // 構え・歩き・走りは Epic Fight の二刀の持ち方(2026-11-20。無いと左右の剣が横に寝た持ち方になる)
            .addLivingMotionsRecursive(yesman.epicfight.gameasset.Animations.BIPED_HOLD_DUAL_WEAPON, LivingMotions.IDLE, LivingMotions.KNEEL, LivingMotions.WALK,
                    LivingMotions.CHASE, LivingMotions.SNEAK, LivingMotions.SWIM, LivingMotions.FLOAT, LivingMotions.FALL)
            .addLivingMotionModifier(LivingMotions.RUN, yesman.epicfight.gameasset.Animations.BIPED_RUN_DUAL)
            .addLivingMotionModifier(LivingMotions.BLOCK, Motions.get(SWORD_GUARD))
            .addGuardAnimations(GuardSkill.BlockType.GUARD, Motions.get(SWORD_GUARD_HIT))
            .addGuardAnimations(GuardSkill.BlockType.ADVANCED_GUARD, Motions.get(SWORD_PARRY[0]), Motions.get(SWORD_PARRY[1]))
            .addComboAttacks(Motions.attack(DUAL_COMBO[0]), Motions.attack(DUAL_COMBO[1]), Motions.attack(DUAL_COMBO[2]), Motions.attack(DUAL_COMBO[3]),
                    Motions.attack(SWORD_DASH), Motions.attack(SWORD_AIR)));

    /** 剣の当たり判定の形。Epic Fight の剣(長さ 1.05)では届かないので、長剣の形(長さ 1.7)にする(微調整)。 */
    public static final DeferredWeapon SWORD = PRESETS.registerWeapon("sword", () -> WeaponCapability.builder()
            .category(CapabilityItem.WeaponCategories.SWORD)
            .collider(ColliderPreset.LONGSWORD)
            .canBePlacedOffhand(true)   // 双剣士は左手にも剣(依頼者の指示 2026-11-20)
            .setTierValues(0.0, 0.0, 0.0, 0.0)
            .addMoveset(CapabilityItem.Styles.ONE_HAND, SWORD_1H)
            .addMoveset(CapabilityItem.Styles.TWO_HAND, SWORD_DUAL)
            .styleProvider(patch -> dual(patch.getOriginal()) ? CapabilityItem.Styles.TWO_HAND : CapabilityItem.Styles.ONE_HAND)   // 二刀は双剣士だけ
            // 二刀の型(TWO_HAND)は左手を使わない型なので、左手の剣を出して使うには組み合わせの判定が要る(Epic Fight の剣と同じ仕組み。2026-11-20)
            .weaponCombinationPredicator(patch -> dual(patch.getOriginal()))
            .addTag(Mmmo.id("sword")));

    /** 杖の通常攻撃(打撃。Epic Fight の長剣の動き)の段。3段。 */
    public static final String[] STAFF_COMBO = {"biped/combat/staff_combo1", "biped/combat/staff_combo2", "biped/combat/staff_combo3"};
    public static final String STAFF_DASH = "biped/combat/staff_dash";
    public static final String STAFF_AIR = "biped/combat/staff_air";
    /** 杖の強攻撃 = 瞑想(長押しの構えと、立ち上がる動き。当たりは無く、マナの回復が上がる)。 */
    public static final String STAFF_CHARGE = "biped/combat/staff_meditate";
    public static final String STAFF_HEAVY = "biped/combat/staff_meditate_end";
    /** 杖のガード。Epic Fight の長剣のガードを土台にした本作の動き。 */
    public static final String STAFF_GUARD = "biped/skill/guard_staff";
    public static final String STAFF_GUARD_HIT = "biped/skill/guard_staff_hit";
    public static final String[] STAFF_PARRY = {"biped/skill/parry_staff1", "biped/skill/parry_staff2"};

    public static final DeferredMoveset STAFF_2H = MOVESETS.registerMoveset("staff_2h", () -> Moveset.builder()
            .addLivingMotionModifier(LivingMotions.BLOCK, Motions.get(STAFF_GUARD))
            .addGuardAnimations(GuardSkill.BlockType.GUARD, Motions.get(STAFF_GUARD_HIT))
            .addGuardAnimations(GuardSkill.BlockType.ADVANCED_GUARD, Motions.get(STAFF_PARRY[0]), Motions.get(STAFF_PARRY[1]))
            .addComboAttacks(Motions.attack(STAFF_COMBO[0]), Motions.attack(STAFF_COMBO[1]), Motions.attack(STAFF_COMBO[2]),
                    Motions.attack(STAFF_DASH), Motions.attack(STAFF_AIR)));

    /** 魔剣士(2026-11-25): 杖から伸ばした魔法の刃で斬る。通常攻撃は剣の 3 段(突進と空中も剣)。ガードとパリィは杖のまま。 */
    public static final DeferredMoveset STAFF_BLADE = MOVESETS.registerMoveset("staff_blade", () -> Moveset.builder()
            .addLivingMotionModifier(LivingMotions.BLOCK, Motions.get(STAFF_GUARD))
            .addGuardAnimations(GuardSkill.BlockType.GUARD, Motions.get(STAFF_GUARD_HIT))
            .addGuardAnimations(GuardSkill.BlockType.ADVANCED_GUARD, Motions.get(STAFF_PARRY[0]), Motions.get(STAFF_PARRY[1]))
            .addComboAttacks(Motions.attack(SWORD_COMBO[0]), Motions.attack(SWORD_COMBO[1]), Motions.attack(SWORD_COMBO[2]),
                    Motions.attack(SWORD_DASH), Motions.attack(SWORD_AIR)));

    /** 魔法の刃の型か: 魔剣士(能力値 magic_blade)で、杖を持っている。クライアントでも同じに決まる(能力値は同期)。 */
    public static boolean blade(net.minecraft.world.entity.LivingEntity e) {
        var a = e.getAttribute(com.mmmo.core.registry.ModAttributes.MAGIC_BLADE);
        return a != null && a.getValue() > 0.5 && WeaponItem.is(e.getMainHandItem(), WeaponItem.Kind.STAFF);
    }

    /** 杖。ガードとパリィの動きは Epic Fight の長剣(両手で前に構える)を使うので、分類は LONGSWORD。 */
    public static final DeferredWeapon STAFF = PRESETS.registerWeapon("staff", () -> WeaponCapability.builder()
            .category(CapabilityItem.WeaponCategories.LONGSWORD)
            .zoomInType(CapabilityItem.ZoomInType.ALWAYS)   // 三人称では肩越しの視点と照準(Epic Fight の視点の設定が「狙う時」の時。依頼者の指示 2026-11-15)
            .collider(ColliderPreset.LONGSWORD)
            .canBePlacedOffhand(false)
            .setTierValues(0.0, 0.0, 0.0, 0.0)
            .addMoveset(CapabilityItem.Styles.TWO_HAND, STAFF_2H)
            .addMoveset(CapabilityItem.Styles.OCHS, STAFF_BLADE)
            .styleProvider(patch -> blade(patch.getOriginal()) ? CapabilityItem.Styles.OCHS : CapabilityItem.Styles.TWO_HAND)   // 魔法の刃は魔剣士だけ
            .addTag(Mmmo.id("staff")));

    /** 槍の通常攻撃の段(Epic Fight の両手槍の 2 段 + 片手槍の突き)。3段。 */
    public static final String[] SPEAR_COMBO = {"biped/combat/spear_combo1", "biped/combat/spear_combo2", "biped/combat/spear_combo3"};
    public static final String SPEAR_DASH = "biped/combat/spear_dash";
    public static final String SPEAR_AIR = "biped/combat/spear_air";
    /** 槍の強攻撃(溜めの構えと、放つ動き = 突いて跳ね上げる)。 */
    public static final String SPEAR_CHARGE = "biped/combat/spear_charge";
    public static final String SPEAR_HEAVY = "biped/combat/spear_heavy";
    /** 槍のガード。Epic Fight の槍のガードを土台にした本作の動き(パリィ 2 種は受けの動きから作る: Epic Fight の槍にパリィの動きは無い)。 */
    public static final String SPEAR_GUARD = "biped/skill/guard_spear";
    public static final String SPEAR_GUARD_HIT = "biped/skill/guard_spear_hit";
    public static final String[] SPEAR_PARRY = {"biped/skill/parry_spear1", "biped/skill/parry_spear2"};

    /** 構え・歩き・走りは Epic Fight の両手槍と同じ(EpicFightMovesets.SPEAR_2H を jar で確認)。 */
    public static final DeferredMoveset SPEAR_2H = MOVESETS.registerMoveset("spear_2h", () -> Moveset.builder()
            .addLivingMotionsRecursive(yesman.epicfight.gameasset.Animations.BIPED_HOLD_SPEAR, LivingMotions.IDLE, LivingMotions.SWIM)
            .addLivingMotionsRecursive(yesman.epicfight.gameasset.Animations.BIPED_WALK_SPEAR, LivingMotions.WALK, LivingMotions.CHASE)
            .addLivingMotionModifier(LivingMotions.RUN, yesman.epicfight.gameasset.Animations.BIPED_RUN_SPEAR)
            .addLivingMotionModifier(LivingMotions.BLOCK, Motions.get(SPEAR_GUARD))
            .addGuardAnimations(GuardSkill.BlockType.GUARD, Motions.get(SPEAR_GUARD_HIT))
            .addGuardAnimations(GuardSkill.BlockType.ADVANCED_GUARD, Motions.get(SPEAR_PARRY[0]), Motions.get(SPEAR_PARRY[1]))
            .addComboAttacks(Motions.attack(SPEAR_COMBO[0]), Motions.attack(SPEAR_COMBO[1]), Motions.attack(SPEAR_COMBO[2]),
                    Motions.attack(SPEAR_DASH), Motions.attack(SPEAR_AIR)));

    /** 槍(両手)。当たり判定は Epic Fight の槍の形。 */
    public static final DeferredWeapon SPEAR = PRESETS.registerWeapon("spear", () -> WeaponCapability.builder()
            .category(CapabilityItem.WeaponCategories.SPEAR)
            .collider(ColliderPreset.SPEAR)
            .canBePlacedOffhand(false)
            .setTierValues(0.0, 0.0, 0.0, 0.0)
            .addMoveset(CapabilityItem.Styles.TWO_HAND, SPEAR_2H)
            .addConditionals(EpicFightProviderConditionals.DEFAULT_2H_WIELD_STYLE)
            .addTag(Mmmo.id("spear")));

    /** 短剣の通常攻撃の段(Epic Fight の短剣)。3段。 */
    public static final String[] DAGGER_COMBO = {"biped/combat/dagger_combo1", "biped/combat/dagger_combo2", "biped/combat/dagger_combo3"};
    public static final String DAGGER_DASH = "biped/combat/dagger_dash";
    public static final String DAGGER_AIR = "biped/combat/dagger_air";
    /** 短剣の強攻撃(溜めの構えと、放つ動き = 踏み込んで斬る)。 */
    public static final String DAGGER_CHARGE = "biped/combat/dagger_charge";
    public static final String DAGGER_HEAVY = "biped/combat/dagger_heavy";

    /** ガードとパリィは片手剣と同じ動き(Epic Fight の短剣にガードの動きは無い)。 */
    public static final DeferredMoveset DAGGER_1H = MOVESETS.registerMoveset("dagger_1h", () -> Moveset.builder()
            .addLivingMotionModifier(LivingMotions.BLOCK, Motions.get(SWORD_GUARD))
            .addGuardAnimations(GuardSkill.BlockType.GUARD, Motions.get(SWORD_GUARD_HIT))
            .addGuardAnimations(GuardSkill.BlockType.ADVANCED_GUARD, Motions.get(SWORD_PARRY[0]), Motions.get(SWORD_PARRY[1]))
            .addComboAttacks(Motions.attack(DAGGER_COMBO[0]), Motions.attack(DAGGER_COMBO[1]), Motions.attack(DAGGER_COMBO[2]),
                    Motions.attack(DAGGER_DASH), Motions.attack(DAGGER_AIR)));

    /** 投刃士の通常攻撃(依頼者の指示 2026-11-27「通常攻撃で刃飛ばす」): 1 段ごとに刃を 1 本投げる(動きの kind は shot。skill/ThrownBlades)。 */
    public static final String[] KNIFE_THROW = {"biped/combat/knife_throw1", "biped/combat/knife_throw2", "biped/combat/knife_throw3"};
    public static final String KNIFE_THROW_DASH = "biped/combat/knife_throw_dash";
    public static final String KNIFE_THROW_AIR = "biped/combat/knife_throw_air";

    /** 投げの型: ガードとパリィは短剣と同じ、通常攻撃は刃投げ。 */
    public static final DeferredMoveset DAGGER_THROW = MOVESETS.registerMoveset("dagger_throw", () -> Moveset.builder()
            .addLivingMotionModifier(LivingMotions.BLOCK, Motions.get(SWORD_GUARD))
            .addGuardAnimations(GuardSkill.BlockType.GUARD, Motions.get(SWORD_GUARD_HIT))
            .addGuardAnimations(GuardSkill.BlockType.ADVANCED_GUARD, Motions.get(SWORD_PARRY[0]), Motions.get(SWORD_PARRY[1]))
            .addComboAttacks(Motions.attack(KNIFE_THROW[0]), Motions.attack(KNIFE_THROW[1]), Motions.attack(KNIFE_THROW[2]),
                    Motions.attack(KNIFE_THROW_DASH), Motions.attack(KNIFE_THROW_AIR)));

    /** 投げの型か: 投刃士(能力値 blade_throw)で、右手に短剣。クライアントでも同じに決まる(能力値は同期)。 */
    public static boolean throwing(net.minecraft.world.entity.LivingEntity e) {
        var a = e.getAttribute(com.mmmo.core.registry.ModAttributes.BLADE_THROW);
        return a != null && a.getValue() > 0.5 && WeaponItem.is(e.getMainHandItem(), WeaponItem.Kind.DAGGER);
    }

    /** 二刀の型か: 双剣士(能力値 dual_wield)で、左右とも剣(2026-11-20 に短剣から剣へ)。クライアントでも同じに決まる(能力値は同期)。 */
    public static boolean dual(net.minecraft.world.entity.LivingEntity e) {
        var a = e.getAttribute(com.mmmo.core.registry.ModAttributes.DUAL_WIELD);
        return a != null && a.getValue() > 0.5 && WeaponItem.is(e.getMainHandItem(), WeaponItem.Kind.SWORD) && WeaponItem.is(e.getOffhandItem(), WeaponItem.Kind.SWORD);
    }

    /** 短剣(片手・一刀)。当たり判定は Epic Fight の短剣の形。 */
    public static final DeferredWeapon DAGGER = PRESETS.registerWeapon("dagger", () -> WeaponCapability.builder()
            .category(CapabilityItem.WeaponCategories.DAGGER)
            .collider(ColliderPreset.DAGGER)
            .canBePlacedOffhand(true)   // 左手にも持てる(依頼者の指示 2026-11-17)
            .setTierValues(0.0, 0.0, 0.0, 0.0)
            .addMoveset(CapabilityItem.Styles.ONE_HAND, DAGGER_1H)
            .addMoveset(CapabilityItem.Styles.OCHS, DAGGER_THROW)
            .styleProvider(patch -> throwing(patch.getOriginal()) ? CapabilityItem.Styles.OCHS : CapabilityItem.Styles.ONE_HAND)   // 投げは投刃士だけ
            .addTag(Mmmo.id("dagger")));

    /** 弓の通常攻撃の段(1 段ごとに矢を 1 本撃つ。動きの kind は shot)。3段。 */
    public static final String[] BOW_COMBO = {"biped/combat/bow_shot1", "biped/combat/bow_shot2", "biped/combat/bow_shot3"};
    public static final String BOW_DASH = "biped/combat/bow_dash";
    public static final String BOW_AIR = "biped/combat/bow_air";
    /** 弓の強攻撃(引き絞る構えと、放つ動き = 貫く矢)。 */
    public static final String BOW_CHARGE = "biped/combat/bow_charge";
    public static final String BOW_HEAVY = "biped/combat/bow_heavy";

    /** ガードとパリィは杖と同じ動き(両手で前に構える)。 */
    public static final DeferredMoveset BOW_2H = MOVESETS.registerMoveset("bow_2h", () -> Moveset.builder()
            .addLivingMotionModifier(LivingMotions.BLOCK, Motions.get(STAFF_GUARD))
            .addGuardAnimations(GuardSkill.BlockType.GUARD, Motions.get(STAFF_GUARD_HIT))
            .addGuardAnimations(GuardSkill.BlockType.ADVANCED_GUARD, Motions.get(STAFF_PARRY[0]), Motions.get(STAFF_PARRY[1]))
            .addComboAttacks(Motions.attack(BOW_COMBO[0]), Motions.attack(BOW_COMBO[1]), Motions.attack(BOW_COMBO[2]),
                    Motions.attack(BOW_DASH), Motions.attack(BOW_AIR)));

    /** 弓(両手)。分類は杖と同じ LONGSWORD(ガードが杖と同じ動きで働く。Epic Fight の RANGED はバニラの弓の「使う」に結び付くので使わない)。 */
    public static final DeferredWeapon BOW = PRESETS.registerWeapon("bow", () -> WeaponCapability.builder()
            .category(CapabilityItem.WeaponCategories.LONGSWORD)
            .zoomInType(CapabilityItem.ZoomInType.ALWAYS)   // 三人称では肩越しの視点と照準(Epic Fight の視点の設定が「狙う時」の時。依頼者の指示 2026-11-15)
            .collider(ColliderPreset.LONGSWORD)
            .canBePlacedOffhand(false)
            .setTierValues(0.0, 0.0, 0.0, 0.0)
            .addMoveset(CapabilityItem.Styles.TWO_HAND, BOW_2H)
            .addConditionals(EpicFightProviderConditionals.DEFAULT_2H_WIELD_STYLE)
            .addTag(Mmmo.id("bow")));

    private WeaponTypes() {}
}
