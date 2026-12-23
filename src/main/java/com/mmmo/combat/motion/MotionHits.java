package com.mmmo.combat.motion;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.Crit;
import com.mmmo.combat.hit.HitFeel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import yesman.epicfight.api.animation.AnimationPlayer;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.animation.types.DynamicAnimation;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.damagesource.EpicFightDamageSource;

/** 自作の動きの攻撃が当たったら、共通の打撃演出(HitFeel)を出す。段階は動きの表から引く。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class MotionHits {

    private MotionHits() {}

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level) || event.getNewDamage() <= 0F) return;
        Entity attacker = event.getSource().getEntity();
        MotionTiming m = motionOf(event.getSource() instanceof EpicFightDamageSource ef ? ef : null, attacker, event.getSource().getDirectEntity());
        if (m == null) return;
        boolean crit = Crit.consume(target);
        // 通常攻撃(プレイヤーの攻撃の動き)はヒットストップなし。会心の時だけ止める(依頼者の指示 2026-12-23)
        boolean combo = m.kind() == MotionTiming.Kind.ATTACK && attacker instanceof net.minecraft.world.entity.player.Player;
        HitFeel.play(level, attacker, target, HitFeel.hitPos(attacker, target), crit ? Crit.grade(m.grade()) : m.grade(), crit ? Crit.COLOR : HitFeel.NEUTRAL_COLOR, combo, !combo || crit);
        float k = MotionTiming.knock(m.name());
        if (k > 0F && attacker != null) knock(attacker, target, k);
    }

    /** 吹き飛ばし(動きの表の knock): 攻めた側から離れる向きへ押す。吹き飛ばしへの耐性はバニラのまま効く。 */
    public static void knock(Entity attacker, LivingEntity target, float strength) {
        double dx = attacker.getX() - target.getX(), dz = attacker.getZ() - target.getZ();
        if (dx * dx + dz * dz < 1.0E-6) {
            var look = attacker.getLookAngle();
            dx = -look.x;
            dz = -look.z;
        }
        target.knockback(strength, dx, dz);
        target.hurtMarked = true;   // プレイヤーへ速さを送る
    }

    /**
     * その傷を与えた自作の動き。Epic Fight の傷の出どころが動きを持っていればそれ。
     * 持っていない時(モブの近接は、バニラの傷として届く)は、直接殴った実体が今再生している動き。
     */
    private static MotionTiming motionOf(EpicFightDamageSource source, Entity attacker, Entity direct) {
        if (source != null) {
            MotionTiming m = Motions.timingOf(source.getAnimation().registryName());
            if (m != null) return m;
        }
        if (attacker == null || attacker != direct) return null;
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(attacker, LivingEntityPatch.class);
        if (patch == null || patch.<Animator>getAnimator() == null) return null;
        AnimationPlayer player = patch.<Animator>getAnimator().getPlayerFor(null);
        if (player == null) return null;
        AssetAccessor<? extends DynamicAnimation> playing = player.getAnimation();
        if (playing == null || playing.get() == null) return null;
        return Motions.timingOf(playing.get().getRealAnimation().registryName());
    }
}
