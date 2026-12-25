package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 壺腕の盗賊(発掘地の外れ・涸れ川の底。盗賊の変種。依頼者の決定 2026-12-24)。左腕が、掘り出した大壺に呑まれて置き換わっている。
 * 技: 切り付け(盗賊と同じ)/ 壺の殴り(パリィ可。重い)/ 砂の吹き出し(パリィ不可。壺の口から前の長い扇へ砂を吹き続ける。当たると足が鈍る)。
 * 群れ: 剣の盗賊の後ろに立って、砂で助ける。
 * 攻略の答え: 砂は横へ抜けて回り込む。近づけば壺の殴りをパリィできる。数値は私の判断の初期値。
 */
public class JarBandit extends Bandit {

    public static final String ID = "jar_bandit";
    public static final int COLOR = 0xF0B070;
    /** 砂の扇の届く距離と半角・仲間の後ろに立つ距離・仲間を探す範囲。 */
    public static final double SAND_R = 6.5, SAND_HALF = 20, BEHIND = 3, MATE_RANGE = 10;
    private Area area;
    private Vec3 spot;

    public JarBandit(EntityType<? extends JarBandit> type, Level level) {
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
        return 3.5;
    }

    @Override
    public double preferredMax() {
        return 5.5;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || tickCount % 10 != 0) return;
        spot = null;
        LivingEntity t = getTarget();
        if (t == null) return;
        Bandit g = level().getEntitiesOfClass(Bandit.class, getBoundingBox().inflate(MATE_RANGE), x -> x != this && !(x instanceof JarBandit) && x.isAlive() && x.getTarget() == t).stream()
                .min(Comparator.comparingDouble(x -> x.distanceToSqr(t))).orElse(null);
        if (g != null && g.distanceTo(t) < 6) spot = g.position().subtract(Moves.flat(g.position(), t.position()).scale(BEHIND));
    }

    @Override
    @Nullable
    public Vec3 holdSpot() {
        return spot;
    }

    @Override
    protected List<Move> buildMoves() {
        List<Move> l = new ArrayList<>(super.buildMoves());
        l.removeIf(m -> m.id.equals("sand"));
        Move jar = Move.of("jar").range(0, 2.8).cooldown(60).weight(4).timing(14, 4, 14).grade(HitGrade.HEAVY);
        jar.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.8, 60, e -> Moves.hit(m, jar, e, Moves.atk(m, 1.4F), Moves.facing(m).scale(0.8), 0.25));
            Moves.sound(m, SoundEvents.DECORATED_POT_HIT, 1.6F, 0.6F);
        });
        Move blast = Move.of("blast").range(2, 6.5).cooldown(130).weight(4).timing(18, 14, 16).grade(HitGrade.LIGHT).unparryable().sign(SAND_COLOR).noAim();
        blast.onStart((m, t) -> {
            area = Area.fan(m.position(), m.getYRot(), SAND_R, SAND_HALF);
            Telegraphs.show(m, area, blast.timing(m).windup());
            Moves.sound(m, SoundEvents.DECORATED_POT_INSERT, 1.6F, 0.6F);
        }).active((m, t, k) -> {
            if (k % 4 == 0) {
                for (LivingEntity e : Moves.foesIn(m, area)) {
                    Moves.hit(m, blast, e, Moves.atk(m, 0.35F), Moves.facing(m).scale(0.12), 0);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
                }
                Moves.sound(m, SoundEvents.SAND_BREAK, 1.4F, 0.7F);
            }
            Moves.fx(m, MobFx.Kind.DUST, m.position().add(Moves.facing(m).scale(1.2 + (k % 5) * 1.2 * m.sizeScale())).add(0, 0.9, 0), 0.7 + (k % 5) * 0.25, SAND_COLOR);
        });
        l.add(jar);
        l.add(blast);
        return l;
    }
}
