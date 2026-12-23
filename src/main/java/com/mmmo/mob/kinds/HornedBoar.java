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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 角猪(リーフェ平原 Lv4〜7)。重装(怯みにくい)。
 * 技: 突き上げ(パリィ可)/ 突進(パリィ不可。横へ避ける。壁に当たるとダウン。終わりに長い隙)/ 逆立て(守りの構え。正面の傷が 1/4、触れると刺さる)。
 * 攻略の答え: 背中は 1.5 倍。逆立ては強攻撃で崩れる。突進は壁へ誘う。
 */
public class HornedBoar extends MmmoMob {

    public static final String ID = "horned_boar";
    /** 背中から受ける傷の倍率と、背中とみなす広さ(向きの内積)。 */
    public static final float BACK_MULT = 1.5F;
    public static final double BACK_DOT = -0.3;
    /** 突進の速さ。 */
    public static final double CHARGE_SPEED = 0.55;
    /** 突き上げの届く距離と半角、突進の当たりの半径(大きさの倍率を掛ける前。依頼者の指示 2026-11-17「攻撃判定大きすぎる」: 3・45°・1.4 から)。 */
    public static final double GORE_RANGE = 2.0, GORE_HALF = 35, CHARGE_RADIUS = 1.0;

    public HornedBoar(EntityType<? extends HornedBoar> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xE0B080;
    }

    @Override
    public double preferredMin() {
        return 3.0;
    }

    @Override
    public double preferredMax() {
        return 6.0;
    }

    @Override
    protected float weakness(DamageSource source) {
        Entity a = source.getEntity();
        if (a == null) return 1F;
        Vec3 f = Vec3.directionFromRotation(0F, yBodyRot);
        Vec3 to = Moves.flat(position(), a.position());
        return to != Vec3.ZERO && f.dot(to) <= BACK_DOT ? BACK_MULT : 1F;
    }

    @Override
    protected List<Move> buildMoves() {
        Move gore = Move.of("gore").range(0, 2.5).cooldown(50).weight(3).timing(10, 4, 8).grade(HitGrade.HEAVY);
        gore.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), GORE_RANGE, GORE_HALF, e -> Moves.hit(m, gore, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.5), 0.45));
            Moves.sound(m, SoundEvents.HOGLIN_ATTACK, 0.8F, 1.1F);
        });
        Move charge = Move.of("charge").range(5, 11.5).cooldown(160).weight(3).timing(20, 24, 30).grade(HitGrade.HEAVY)
                .unparryable().marker(1.6, true).sign(0xD8CFC0);
        charge.onStart((m, t) -> Moves.sound(m, SoundEvents.HOGLIN_ANGRY, 1F, 0.9F))
                .onFire((m, t) -> m.setMoveVec(Moves.flat(m.position(), t.position())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), CHARGE_SPEED);
                    m.setYRot((float) Math.toDegrees(Math.atan2(-m.moveVec().x, m.moveVec().z)));
                    for (LivingEntity e : Moves.foes(m, m.position(), CHARGE_RADIUS))
                        if (m.markOnce("hit" + e.getId())) Moves.hit(m, charge, e, Moves.atk(m, 1.6F), m.moveVec().scale(1.0), 0.3, ModEffects.STUN, 20);
                    if (m.horizontalCollision && k > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 0.8, 0), 0.6);
                        Moves.sound(m, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                });
        Move bristle = Move.of("bristle").range(0, 6).cooldown(200).weight(1).timing(6, 40, 4).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.8F);
        bristle.onStart((m, t) -> Moves.sound(m, SoundEvents.HOGLIN_ANGRY, 0.8F, 1.3F))
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 0.6) && m.markOnce("spike")) Moves.hit(m, bristle, t, Moves.atk(m, 0.6F), Moves.flat(m.position(), t.position()).scale(0.5), 0.2);
                });
        return List.of(gore, charge, bristle);
    }
}
