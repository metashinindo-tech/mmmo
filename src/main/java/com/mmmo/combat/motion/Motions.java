package com.mmmo.combat.motion;

import com.mmmo.Mmmo;
import net.minecraft.resources.ResourceLocation;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.types.ActionAnimation;
import yesman.epicfight.api.animation.property.AnimationEvent;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.animation.types.DodgeAnimation;
import yesman.epicfight.api.animation.types.EntityState;
import yesman.epicfight.api.animation.types.GuardAnimation;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.gameasset.Armatures;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 自作の動きを Epic Fight に登録する。動きの表(MotionTiming)に載っている物を全部登録するので、動きを足す時に Java は触らない。
 * Epic Fight は名前空間ごとに登録の口を1つしか作れない。mmmo の動きは必ずここから登録する。
 */
public final class Motions {

    private static final Map<String, AnimationManager.AnimationAccessor<? extends StaticAnimation>> ACCESSORS = new ConcurrentHashMap<>();

    private Motions() {}

    /** 動きの登録(MOD のイベントバス。Mmmo で繋ぐ)。 */
    public static void onAnimations(AnimationManager.AnimationRegistryEvent event) {
        event.newBuilder(Mmmo.MOD_ID, builder -> {
            for (MotionTiming m : MotionTiming.table().values()) {
                AnimationManager.AnimationAccessor<? extends StaticAnimation> accessor = switch (m.kind()) {
                    case ATTACK -> builder.<MmmoAttackAnimation>nextAccessor(m.name(), acc -> new MmmoAttackAnimation(m, acc));
                    case SHOT -> builder.<MmmoShotAnimation>nextAccessor(m.name(), acc -> new MmmoShotAnimation(m, acc));
                    case SKILL -> builder.<MmmoSkillAnimation>nextAccessor(m.name(), acc -> new MmmoSkillAnimation(m, acc));
                    case ACTION -> builder.<ActionAnimation>nextAccessor(m.name(), acc -> action(m, acc));
                    case STATIC -> builder.<StaticAnimation>nextAccessor(m.name(), acc -> new StaticAnimation(m.transition(), false, acc, Armatures.BIPED));
                    case LOOP -> builder.<StaticAnimation>nextAccessor(m.name(), acc -> new StaticAnimation(m.transition(), true, acc, Armatures.BIPED));
                    case GUARD -> builder.<GuardAnimation>nextAccessor(m.name(), acc -> new GuardAnimation(m.transition(), m.recovery(), acc, Armatures.BIPED));
                    case DODGE -> builder.<DodgeAnimation>nextAccessor(m.name(), acc -> dodge(m, acc));
                };
                ACCESSORS.put(m.name(), accessor);
            }
            Mmmo.LOGGER.info("動きを {} 件登録", ACCESSORS.size());
        });
    }

    /**
     * 構えなどの動き。弓の引き絞りは始めに移動の勢いを止める(依頼者の指摘 2026-11-24「移動から溜めに移行する時少し滑る」:
     * 引き始めると歩きの入力は止まるが、走っていた勢いが数 tick 残って、足が止まった姿勢のまま滑っていた)。
     */
    private static ActionAnimation action(MotionTiming m, AnimationManager.AnimationAccessor<? extends ActionAnimation> acc) {
        ActionAnimation a = new ActionAnimation(m.transition(), acc, Armatures.BIPED);
        if (STOP_ON_BEGIN.contains(m.name())) a.addProperty(yesman.epicfight.api.animation.property.AnimationProperty.ActionAnimationProperty.STOP_MOVEMENT, true);
        return a;
    }

    /** 始めに移動の勢いを止める動き。 */
    public static final java.util.Set<String> STOP_ON_BEGIN = java.util.Set.of(com.mmmo.combat.weapon.BowCharge.DRAW);

    /** 回避の体の大きさ(Epic Fight の step と同じ)。 */
    private static final float DODGE_WIDTH = 0.6F;
    private static final float DODGE_HEIGHT = 1.65F;

    /** 回避の動き。Epic Fight の step と同じ設定(相手を向く、踏み出しの音)。 */
    private static DodgeAnimation dodge(MotionTiming m, AnimationManager.AnimationAccessor<DodgeAnimation> acc) {
        DodgeAnimation a = new DodgeAnimation(m.transition(), m.recovery(), acc, DODGE_WIDTH, DODGE_HEIGHT, Armatures.BIPED);
        a.addState(EntityState.LOOK_TARGET, true);
        a.addEvents(AnimationEvent.InTimeEvent.create(0.0F, Animations.ReusableSources.PLAY_STEPPING_SOUND, AnimationEvent.Side.CLIENT));
        return a;
    }

    /** 名前(動きの表の name)から、Epic Fight の動き。未登録なら null。 */
    public static AnimationManager.AnimationAccessor<? extends StaticAnimation> get(String name) {
        return ACCESSORS.get(name);
    }

    /** 攻撃の動き(動きの表の kind が attack か shot の物)。武器型のコンボに並べる時に使う。未登録・種類違いなら null。 */
    @SuppressWarnings("unchecked")
    public static AnimationManager.AnimationAccessor<? extends AttackAnimation> attack(String name) {
        MotionTiming m = MotionTiming.get(name);
        if (m == null || (m.kind() != MotionTiming.Kind.ATTACK && m.kind() != MotionTiming.Kind.SHOT)) {
            Mmmo.LOGGER.error("攻撃の動き {} が動きの表に無い", name);
            return null;
        }
        return (AnimationManager.AnimationAccessor<? extends AttackAnimation>) (AnimationManager.AnimationAccessor<?>) ACCESSORS.get(name);
    }

    /** Epic Fight の動きの ID(mmmo:名前)から、時刻の表。mmmo の動きでなければ null。 */
    public static MotionTiming timingOf(ResourceLocation registryName) {
        if (registryName == null || !Mmmo.MOD_ID.equals(registryName.getNamespace())) return null;
        return MotionTiming.get(registryName.getPath());
    }
}
