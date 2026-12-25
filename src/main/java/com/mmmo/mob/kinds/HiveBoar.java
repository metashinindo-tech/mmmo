package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 巣負い猪(蜂鳴きの斜面。角猪の変種。依頼者の決定 2026-12-24)。肩の盛り上がりが丸ごと蜂の巣で、割れ目に蜜の部屋が光る。背の後ろは花畑。
 * 技: 突き上げ・突進・逆立て(角猪と同じ)/ 蜂の群れ(巣を揺すると蜂の雲が出て、相手を追い続ける。触れている間、刺されて毒)。
 * 群れ: 蜂の群れを出すと、近くの花蜂も同じ相手へ向かう。
 * 攻略の答え: 蜂の雲は走れば離せる。猪が倒れるかダウンすると散る。数値は私の判断の初期値。
 */
public class HiveBoar extends HornedBoar {

    public static final String ID = "hive_boar";
    public static final int COLOR = 0xFFC030;
    /** 蜂の雲の続く長さ・追う速さ(1 tick)・半径・刺す間隔・花蜂を呼ぶ範囲。 */
    public static final int SWARM_TICKS = 110, STING_EVERY = 12;
    public static final double SWARM_SPEED = 0.19, SWARM_R = 0.7, CALL_RANGE = 16;
    private static final DustParticleOptions YELLOW = new DustParticleOptions(new Vector3f(1.0F, 0.80F, 0.16F), 1.1F), DARK = new DustParticleOptions(new Vector3f(0.20F, 0.13F, 0.08F), 1.0F);
    private Vec3 swarm;
    private int swarmLeft;
    private LivingEntity prey;

    public HiveBoar(EntityType<? extends HiveBoar> type, Level level) {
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

    /** 蜂の雲が出ているか。 */
    public boolean swarming() {
        return swarmLeft > 0;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel sl) || swarmLeft <= 0) return;
        swarmLeft--;
        if (prey == null || !prey.isAlive() || isDown() || isBroken()) {
            swarmLeft = 0;
            return;
        }
        Vec3 to = prey.position().add(0, prey.getBbHeight() * 0.55, 0).subtract(swarm);
        if (to.length() > SWARM_SPEED) to = to.normalize().scale(SWARM_SPEED);
        swarm = swarm.add(to);
        double r = SWARM_R * sizeScale();
        sl.sendParticles(YELLOW, swarm.x, swarm.y, swarm.z, 7, r * 0.45, r * 0.4, r * 0.45, 0);
        sl.sendParticles(DARK, swarm.x, swarm.y, swarm.z, 5, r * 0.45, r * 0.4, r * 0.45, 0);
        if (swarmLeft % 20 == 0) sl.playSound(null, swarm.x, swarm.y, swarm.z, SoundEvents.BEE_LOOP_AGGRESSIVE, net.minecraft.sounds.SoundSource.HOSTILE, 1F, 1.1F);
        if (swarmLeft % STING_EVERY == 0) for (LivingEntity e : Moves.foes(this, swarm.subtract(0, 0.6, 0), SWARM_R)) Moves.hit(this, null, e, Moves.atk(this, 0.2F), Vec3.ZERO, 0, ModEffects.POISON, 40);
    }

    @Override
    protected List<Move> buildMoves() {
        List<Move> l = new ArrayList<>(super.buildMoves());
        Move bees = Move.of("swarm").range(2, 11).cooldown(260).weight(3).timing(20, 6, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).when((m, t) -> swarmLeft <= 0);
        bees.onStart((m, t) -> Moves.sound(m, SoundEvents.BEEHIVE_WORK, 1.6F, 0.8F))
                .onFire((m, t) -> {
                    swarm = m.position().add(0, m.getBbHeight() + 0.4, 0);
                    swarmLeft = SWARM_TICKS;
                    prey = t;
                    Moves.fx(m, MobFx.Kind.BURST, swarm, 0.9);
                    Moves.sound(m, SoundEvents.BEEHIVE_EXIT, 1.6F, 0.8F);
                    for (FlowerBee b : m.level().getEntitiesOfClass(FlowerBee.class, m.getBoundingBox().inflate(CALL_RANGE), FlowerBee::isAlive)) if (b.getTarget() == null) b.setTarget(t);
                });
        l.add(bees);
        return l;
    }
}
