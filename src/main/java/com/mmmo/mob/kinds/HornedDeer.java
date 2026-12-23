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
 * 角鹿(エルダ大森林 Lv10〜18)。大きな枝角の鹿。
 * 技: 突き上げ(パリィ可)/ 突進(パリィ不可。避ける。壁に当たるとダウン)/ 角の構え(守りの構え。打たれた直後)。
 * 攻略の答え: 突進は横へ避けて、止まった後の隙に打つ。角の構えはスキルで崩す。
 */
public class HornedDeer extends MmmoMob {

    public static final String ID = "horned_deer";
    /** 突進の速さ(ブロック/tick)。動きの襲歩の設計の速さ(9 ブロック/秒)と同じ。 */
    public static final double CHARGE_SPEED = 0.45;
    /** 打たれてから構えるまでの猶予(tick)。 */
    public static final int GUARD_AFTER_HURT = 40;

    public HornedDeer(EntityType<? extends HornedDeer> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xE0C890;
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
            Moves.sound(m, SoundEvents.GOAT_RAM_IMPACT, 0.8F, 1.1F);
        });
        Move charge = Move.of("charge").range(5, 9.5).cooldown(160).weight(3).timing(18, 20, 28).grade(HitGrade.HEAVY)
                .unparryable().marker(1.6, true).sign(0xD8CFC0);
        charge.onStart((m, t) -> Moves.sound(m, SoundEvents.GOAT_SCREAMING_PREPARE_RAM, 1F, 0.9F))
                .onFire((m, t) -> m.setMoveVec(Moves.flat(m.position(), t.position())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), CHARGE_SPEED);
                    m.setYRot((float) Math.toDegrees(Math.atan2(-m.moveVec().x, m.moveVec().z)));
                    for (LivingEntity e : Moves.foes(m, m.position(), 1.4))
                        if (m.markOnce("hit" + e.getId())) Moves.hit(m, charge, e, Moves.atk(m, 1.6F), m.moveVec().scale(1.0), 0.4, ModEffects.STUN, 20);
                    if (m.horizontalCollision && k > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 1.0, 0), 0.6);
                        Moves.sound(m, SoundEvents.GOAT_HORN_BREAK, 0.8F, 0.8F);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                });
        Move guard = Move.of("guard").range(0, 5).cooldown(140).weight(2).timing(4, 40, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getLastHurtByMob() == t && m.tickCount - m.getLastHurtByMobTimestamp() < GUARD_AFTER_HURT);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.GOAT_STEP, 1F, 0.7F));
        return List.of(toss, charge, guard);
    }
}
