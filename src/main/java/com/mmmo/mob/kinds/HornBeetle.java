package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.mob.MmmoMob;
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
 * 大角の甲虫(森に呑まれた神殿の雑魚。女王が呼ぶ子にもなる)。硬い殻と前へ突き出た角。
 * 技: 角の突き上げ(前の小さな扇。パリィ可)/ 突進(パリィ不可。壁に当たるとダウン)。
 */
public class HornBeetle extends MmmoMob {

    public static final String ID = "horn_beetle";
    public static final double CHARGE_SPEED = 0.38;

    public HornBeetle(EntityType<? extends HornBeetle> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xC8A060;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public double preferredMin() {
        return 2.0;
    }

    @Override
    public double preferredMax() {
        return 6.0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move gore = Move.of("gore").range(0, 2.6).cooldown(40).weight(4).timing(10, 3, 10).grade(HitGrade.LIGHT);
        gore.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6, 45, e -> Moves.hit(m, gore, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.45));
            Moves.sound(m, SoundEvents.SHULKER_HURT_CLOSED, 0.8F, 1.3F);
        });
        Move charge = Move.of("charge").range(4, 10).cooldown(140).weight(2).timing(16, 16, 22).grade(HitGrade.HEAVY).unparryable().sign(0xC8A060);
        charge.onFire((m, t) -> m.setMoveVec(Moves.flat(m.position(), t.position())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), CHARGE_SPEED);
                    m.setYRot((float) Math.toDegrees(Math.atan2(-m.moveVec().x, m.moveVec().z)));
                    for (LivingEntity e : Moves.foes(m, m.position(), 1.1))
                        if (m.markOnce("hit" + e.getId())) Moves.hit(m, charge, e, Moves.atk(m, 1.4F), m.moveVec().scale(0.8), 0.3);
                    if (m.horizontalCollision && k > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 0.6, 0), 0.5);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                });
        return List.of(gore, charge);
    }

    /** ボスの取り巻きでも少し素材を落とす(2026-12-14)。 */
    @Override
    protected boolean dropsWhenSummoned() {
        return true;
    }
}
