package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 湖氷狼(氷湖の南の丘。霜牙狼の変種。依頼者の決定 2026-12-24)。胴が湖の氷の骨組みで、がらんどうの胸の中を青く光る魚が泳ぐ。
 * 技: 噛みつき・跳びかかり・霜の遠吠え(霜牙狼と同じ)/ 氷滑り(パリィ不可。赤い帯の上に氷を張り、腹で滑って体当たり。凍え)。
 * 群れ: 張った氷はしばらく残る。氷の近くの湖氷狼は滑って速く回り、氷を踏んだ人は足が鈍る。
 * 攻略の答え: 帯の外へ避けて、氷の上で戦わない。数値は私の判断の初期値。
 */
public class LakeWolf extends FrostWolf {

    public static final String ID = "lake_wolf";
    public static final int COLOR = 0x96ECFF;
    /** 氷滑りの速さ・帯の半分の幅・氷の残る長さ・氷の半径・仲間が速くなる範囲。 */
    public static final double SLIDE_SPEED = 0.85, SLIDE_HALF = 1.0, ICE_R = 0.8, ICE_NEAR = 7;
    public static final int ICE_TICKS = 120;
    private Area area;
    private final List<Vec3> ice = new ArrayList<>();
    private int iceLeft;

    public LakeWolf(EntityType<? extends LakeWolf> type, Level level) {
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

    /** 張った氷の数(試験用)。 */
    public int ice() {
        return ice.size();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel sl) || iceLeft <= 0) return;
        if (--iceLeft == 0) {
            ice.clear();
            return;
        }
        if (iceLeft % 5 != 0) return;
        for (Vec3 p : ice) {
            sl.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y + 0.1, p.z, 2, 0.5, 0.02, 0.5, 0.01);
            for (LivingEntity e : Moves.foes(this, p, ICE_R)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, 1, false, false));
        }
        for (LakeWolf w : sl.getEntitiesOfClass(LakeWolf.class, getBoundingBox().inflate(16), LakeWolf::isAlive))
            if (ice.stream().anyMatch(p -> p.distanceTo(w.position()) < ICE_NEAR)) w.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 15, 1, false, false));
    }

    @Override
    protected List<Move> buildMoves() {
        List<Move> l = new ArrayList<>(super.buildMoves());
        Move slide = Move.of("slide").range(3.5, 9).run(SLIDE_SPEED, 0, 0.6, SLIDE_HALF).cooldown(150).weight(3).timing(16, 12, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        slide.onStart((m, t) -> {
            area = Area.line(m.position(), m.getYRot(), slide.runLen(m), SLIDE_HALF);
            Telegraphs.show(m, area, slide.timing(m).windup());
            Moves.sound(m, SoundEvents.PLAYER_HURT_FREEZE, 1F, 0.7F);
        }).onFire((m, t) -> {
            m.setMoveVec(Moves.facing(m));
            ice.clear();
            iceLeft = ICE_TICKS;
            Moves.sound(m, SoundEvents.GLASS_BREAK, 1F, 0.7F);
        }).active((m, t, k) -> {
            if (k % 2 == 0) {
                ice.add(m.position());
                Moves.fx(m, MobFx.Kind.FROST_TRAIL, m.position(), 1.0, COLOR);
            }
            if (m.horizontalCollision) return;
            Moves.dash(m, m.moveVec(), SLIDE_SPEED);
            for (LivingEntity e : Moves.lane(m, List.of(area), m.position().add(m.moveVec().scale(0.6)), SLIDE_HALF))
                if (m.markOnce("s" + e.getId())) Moves.hit(m, slide, e, Moves.atk(m, 1.4F), m.moveVec().scale(0.7), 0.25, ModEffects.FREEZE, FREEZE_TICKS);
        }).onEnd((m, t) -> m.setDeltaMovement(0, m.getDeltaMovement().y, 0));
        l.add(slide);
        return l;
    }
}
