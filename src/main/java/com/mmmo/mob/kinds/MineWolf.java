package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * 坑灯狼(坑の町の東の斜面。霜牙狼の変種。依頼者の決定 2026-12-24)。肩と前脚が鉱脈の光る岩、尾は坑道の鎖で、先に火の入った坑灯がぶら下がる。
 * 技: 噛みつき(パリィ可)・跳びかかり(パリィ不可。足元に印)/ 坑灯の叩きつけ(パリィ不可。自分の周りの赤い円。燃える)。冷気の技は無い。
 * 群れ: 坑灯の光の届く所(LAMP_RANGE)の狼は足が速い。坑灯狼がダウンか崩れの間は消える。
 * 攻略の答え: 坑灯狼を先に倒すか崩す。尾が高く上がったら円の外へ。数値は私の判断の初期値。
 */
public class MineWolf extends FrostWolf {

    public static final String ID = "mine_wolf";
    public static final int COLOR = 0xFFB040;
    /** 叩きつけの半径・灯の光の届く範囲。 */
    public static final double LAMP_R = 2.6, LAMP_RANGE = 9;
    private Area area;

    public MineWolf(EntityType<? extends MineWolf> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return COLOR;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || tickCount % 20 != 0 || incapacitated() || getTarget() == null) return;
        for (FrostWolf w : level().getEntitiesOfClass(FrostWolf.class, getBoundingBox().inflate(LAMP_RANGE), w -> w != this && w.isAlive()))
            w.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0, false, false));
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.6).cooldown(30).weight(4).timing(8, 3, 6).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6, 50, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1));
            Moves.sound(m, SoundEvents.WOLF_GROWL, 0.8F, 1.0F);
        });
        Move lunge = Move.of("lunge").range(2.6, 5.5).cooldown(90).weight(2).timing(14, 6, 14).grade(HitGrade.HEAVY).unparryable().marker(1.4, true).sign(COLOR);
        lunge.onStart((m, t) -> Moves.sound(m, SoundEvents.WOLF_GROWL, 1F, 0.7F))
                .onFire((m, t) -> Moves.aimPounce(m, t, 0))
                .active((m, t, k) -> {
                    Moves.pounce(m, k);
                    if (Moves.touch(m, t, 0.4) && m.markOnce("hit")) Moves.hit(m, lunge, t, Moves.atk(m, 1.5F), Moves.facing(m).scale(0.6), 0.2);
                });
        Move lamp = Move.of("lamp").range(0, 2.8).cooldown(130).weight(4).timing(20, 4, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        lamp.onStart((m, t) -> {
            area = Area.circle(m.position(), LAMP_R);
            Telegraphs.show(m, area, lamp.timing(m).windup());
            Moves.sound(m, SoundEvents.CHAIN_PLACE, 1.4F, 0.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, area)) Moves.hit(m, lamp, e, Moves.atk(m, 1.3F), Moves.flat(m.position(), e.position()).scale(0.5), 0.3, ModEffects.BURN, 60);
            Moves.fx(m, MobFx.Kind.FLAME, m.position(), LAMP_R);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), LAMP_R);
            Moves.sound(m, SoundEvents.LANTERN_BREAK, 1.6F, 0.7F);
            Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1F, 0.8F);
        });
        return List.of(bite, lunge, lamp);
    }
}
