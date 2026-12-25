package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * ゴブリン(リーフェ平原 Lv5〜9)。盾と短剣。
 * 技: 二段斬り(パリィ可)/ 短剣投げ(離れると撃つ)/ 盾構え(守りの構え。打たれた直後に構える)/ 飛び退き(近すぎると下がる)。
 * 攻略の答え: 盾構えは強攻撃で崩れる。構えの間に軽い攻撃を当てても 1/4。
 */
public class Goblin extends MmmoMob {
    /** 投げの間隔と選ばれやすさ(序盤は遠くからの攻撃を控えめに: 依頼者の指示 2026-11-17)。 */
    public static final int THROW_COOLDOWN = 160, THROW_WEIGHT = 1;


    public static final String ID = "goblin";
    /** 打たれてから盾を構えるまでの猶予(tick)。 */
    public static final int GUARD_AFTER_HURT = 40;

    public Goblin(EntityType<? extends Goblin> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xD0D4DA;
    }

    @Override
    public double preferredMin() {
        return 1.8;
    }

    @Override
    public double preferredMax() {
        return 3.5;
    }

    /** 鉄くず猪に守られている間は、受ける傷が下がる(ScrapBoar。2026-12-24)。 */
    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!level().isClientSide && source.getEntity() instanceof net.minecraft.world.entity.LivingEntity && ScrapBoar.guards(this)) {
            amount *= 1 - ScrapBoar.GUARD_CUT;
            Moves.sound(this, SoundEvents.SHIELD_BLOCK, 0.5F, 1.4F);
        }
        return super.hurt(source, amount);
    }

    @Override
    protected List<Move> buildMoves() {
        Move slash = Move.of("slash").range(0, 2.8).cooldown(40).weight(4).timing(10, 12, 8).grade(HitGrade.LIGHT);
        slash.onStart((m, t) -> Moves.sound(m, SoundEvents.VINDICATOR_AMBIENT, 0.6F, 1.6F))
                .active((m, t, k) -> {
                    if (k == 0 || k == 6) {
                        String key = k == 0 ? "a" : "b";
                        Moves.cone(m, Moves.facing(m), 2.8, 60, e -> {
                            if (m.markOnce(key + e.getId())) Moves.hit(m, slash, e, Moves.atk(m, 0.9F), Moves.facing(m).scale(0.25), 0.05);
                        });
                        Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 1.4F);
                    }
                });
        Move toss = Move.of("throw").range(4, 12).cooldown(THROW_COOLDOWN).weight(THROW_WEIGHT)   // 投げは控えめに(依頼者の指示 2026-11-17: cd 80 → 160・重み 3 → 1)
                .timing(12, 2, 8).grade(HitGrade.LIGHT);
        toss.onFire((m, t) -> {
            Moves.shoot(m, HitGrade.LIGHT, 1.0F);
            Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 0.6F, 1.5F);
        });
        Move guard = Move.of("guard").range(0, 5).cooldown(120).weight(3).timing(2, 40, 4).stance(Stance.GUARD)
                .when((m, t) -> m.getLastHurtByMob() == t && m.tickCount - m.getLastHurtByMobTimestamp() < GUARD_AFTER_HURT);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.SHIELD_BLOCK, 0.7F, 1.2F));
        Move hop = Move.of("hop").range(0, 1.6).cooldown(60).weight(2).timing(0, 8, 4);
        hop.onFire((m, t) -> {
            Vec3 away = Moves.flat(t.position(), m.position());
            m.setDeltaMovement(away.x * 0.6, 0.35, away.z * 0.6);
            m.hasImpulse = true;
        });
        return List.of(slash, toss, guard, hop);
    }
}
