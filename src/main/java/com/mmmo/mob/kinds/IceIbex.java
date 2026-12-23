package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 氷角の岩羊(グラシエ山脈 Lv32〜36。依頼者の決定 2026-11-14: 案 A「氷と封印」)。角が根元から氷の柱に置き換わり、背に霜の殻が重なる岩羊。
 * 技: 角の突き上げ(前の扇。パリィ可)/ 突進(パリィ不可。足元に印。当たるとスタンと凍え。壁に当たると自分がダウン)/ 角の構え(打たれた直後の守りの構え)。
 * 攻略の答え: 突進は横へ避ける。壁際へ誘うとダウンする。構えはスキルで崩す。
 */
public class IceIbex extends MmmoMob {

    public static final String ID = "ice_ibex";
    public static final int COLOR = 0xB0E2FA;
    /** 突進の速さ(ブロック/tick。襲歩の設計の速さと同じ)、打たれてから構えるまでの猶予、凍えの長さ。 */
    public static final double CHARGE_SPEED = 0.45;
    public static final int GUARD_AFTER_HURT = 40, FREEZE_TICKS = 30;

    public IceIbex(EntityType<? extends IceIbex> type, Level level) {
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
    public double preferredMin() {
        return 3.0;
    }

    @Override
    public double preferredMax() {
        return 7.0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move toss = Move.of("toss").range(0, 3.0).cooldown(50).weight(4).timing(12, 4, 10).grade(HitGrade.HEAVY);
        toss.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.0, 50, e -> Moves.hit(m, toss, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.4), 0.55));
            Moves.sound(m, SoundEvents.GOAT_RAM_IMPACT, 0.8F, 0.9F);
        });
        Move charge = Move.of("charge").range(5, 9.5).cooldown(160).weight(3).timing(18, 20, 28).grade(HitGrade.HEAVY)
                .unparryable().marker(1.6, true).sign(COLOR);
        charge.onStart((m, t) -> Moves.sound(m, SoundEvents.GOAT_SCREAMING_PREPARE_RAM, 1F, 0.8F))
                .onFire((m, t) -> m.setMoveVec(Moves.flat(m.position(), t.position())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), CHARGE_SPEED);
                    m.setYRot((float) Math.toDegrees(Math.atan2(-m.moveVec().x, m.moveVec().z)));
                    if (k % 3 == 0) Moves.fx(m, MobFx.Kind.DUST, m.position(), 1.2, 0xF0F4F8);
                    for (LivingEntity e : Moves.foes(m, m.position(), 1.4))
                        if (m.markOnce("hit" + e.getId())) {
                            Moves.hit(m, charge, e, Moves.atk(m, 1.6F), m.moveVec().scale(1.0), 0.4, ModEffects.STUN, 20);
                            e.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModEffects.FREEZE, FREEZE_TICKS));
                        }
                    if (m.horizontalCollision && k > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 1.0, 0), 0.6);
                        Moves.sound(m, SoundEvents.GLASS_BREAK, 0.8F, 0.7F);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                });
        Move guard = Move.of("guard").range(0, 5).cooldown(140).weight(2).timing(4, 40, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getLastHurtByMob() == t && m.tickCount - m.getLastHurtByMobTimestamp() < GUARD_AFTER_HURT);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.GOAT_STEP, 1F, 0.6F));
        return List.of(toss, charge, guard);
    }
}
