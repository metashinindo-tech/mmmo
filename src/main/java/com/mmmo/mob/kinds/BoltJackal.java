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
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 雷管豺(東の砂原・国境の砂丘。硬貨豺の変種。依頼者の決定 2026-12-24)。落雷で溶けた砂のガラス(閃電岩)の枝が背と額から生え、中を稲光が走る。
 * 技: 噛みつき・跳びかかり(硬貨豺と同じ)/ 放電(パリィ不可。自分の周りの赤い円。足が鈍る)。
 * 群れ: 雷の線(仲間と線で結ばれ、間に触れると痺れる。続くのは LINK_TICKS)。
 * 攻略の答え: 2 匹の間に立たない。どちらかを倒すかダウンさせれば線は切れる。数値は私の判断の初期値。
 */
public class BoltJackal extends CoinJackal {

    public static final String ID = "bolt_jackal";
    public static final int COLOR = 0xA8E4FF;
    /** 放電の半径・線の長さの上限・線の当たりの幅・線の続く長さ・線が痺れさせる間隔。 */
    public static final double SPARK_R = 2.3 * G, LINK_RANGE = 14, LINK_HALF = 0.6;
    public static final int LINK_TICKS = 100, LINK_EVERY = 10;
    private static final DustParticleOptions ARC = new DustParticleOptions(new Vector3f(0.66F, 0.92F, 1.0F), 1.1F);
    private Area area;
    private BoltJackal link;
    private int linkLeft;

    public BoltJackal(EntityType<? extends BoltJackal> type, Level level) {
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

    /** 線で結ばれているか。 */
    public boolean linked() {
        return linkLeft > 0;
    }

    @Nullable
    private BoltJackal mate() {
        return level().getEntitiesOfClass(BoltJackal.class, getBoundingBox().inflate(LINK_RANGE - 2), w -> w != this && w.isAlive() && !w.incapacitated() && !w.linked() && w.getTarget() == getTarget()).stream()
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel sl) || linkLeft <= 0) return;
        linkLeft--;
        if (link == null) return;   // 結ばれた側(線は始めた側が描いて当てる)
        if (!link.isAlive() || link.isDown() || link.isBroken() || isDown() || isBroken() || distanceTo(link) > LINK_RANGE) {
            link.linkLeft = 0;
            link = null;
            linkLeft = 0;
            return;
        }
        Vec3 a = position().add(0, getBbHeight() * 0.7, 0), b = link.position().add(0, link.getBbHeight() * 0.7, 0), d = b.subtract(a);
        if (linkLeft % 3 == 0) {   // 折れ曲がる稲光(毎回違う形)
            Vec3 side = new Vec3(-d.z, 0, d.x).normalize();
            double bend = 0, rise = 0;
            for (double s = 0; s < d.length(); s += 0.4) {
                bend = Mth.clamp(bend + (getRandom().nextDouble() - 0.5) * 0.35, -0.35, 0.35);
                rise = Mth.clamp(rise + (getRandom().nextDouble() - 0.5) * 0.35, -0.3, 0.3);
                Vec3 p = a.add(d.scale(s / d.length())).add(side.scale(bend)).add(0, rise, 0);
                sl.sendParticles(ARC, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                if (getRandom().nextInt(4) == 0) sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0.1, 0.1, 0.1, 0.1);
            }
        }
        if (linkLeft % LINK_EVERY != 0) return;
        Moves.sound(this, SoundEvents.BEE_LOOP, 0.3F, 2F);
        double len2 = d.x * d.x + d.z * d.z;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(a, b).inflate(1, 1.5, 1), e -> Moves.foe(this, e))) {
            double k = len2 < 1.0E-4 ? 0 : Mth.clamp(((e.getX() - a.x) * d.x + (e.getZ() - a.z) * d.z) / len2, 0, 1);
            if (Math.hypot(e.getX() - a.x - d.x * k, e.getZ() - a.z - d.z * k) > LINK_HALF + e.getBbWidth() / 2) continue;
            Moves.hit(this, null, e, Moves.atk(this, 0.35F), Vec3.ZERO, 0);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, 1));
        }
    }

    @Override
    protected List<Move> buildMoves() {
        List<Move> l = new ArrayList<>(super.buildMoves());
        Move spark = Move.of("discharge").range(0, 2.4 * G).cooldown(110).weight(3).timing(18, 4, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        spark.onStart((m, t) -> {
            area = Area.circle(m.position(), SPARK_R);
            Telegraphs.show(m, area, spark.timing(m).windup());
            Moves.sound(m, SoundEvents.CREEPER_PRIMED, 0.8F, 1.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, area)) {
                Moves.hit(m, spark, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(0.4), 0.2);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2));
            }
            Moves.fx(m, MobFx.Kind.BURST, m.position().add(0, 0.8, 0), SPARK_R / G);
            if (m.level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, m.getX(), m.getY() + 0.8, m.getZ(), 90, SPARK_R * 0.4, 0.6, SPARK_R * 0.4, 0.4);
            Moves.sound(m, SoundEvents.TRIDENT_THUNDER.value(), 0.35F, 1.8F);
        });
        Move line = Move.of("link").range(0, 7 * G).cooldown(240).weight(3).timing(14, 4, 8).grade(HitGrade.LIGHT).unparryable().sign(COLOR).when((m, t) -> linkLeft <= 0 && mate() != null);
        line.onStart((m, t) -> Moves.sound(m, SoundEvents.FOX_SCREECH, 1F, 1.2F))
                .onFire((m, t) -> {
                    link = mate();
                    if (link == null) return;
                    linkLeft = LINK_TICKS;
                    link.link = null;
                    link.linkLeft = LINK_TICKS;
                    Moves.fx(m, MobFx.Kind.BURST, m.position().add(0, 1, 0), 0.8);
                    Moves.fx(m, MobFx.Kind.BURST, link.position().add(0, 1, 0), 0.8);
                    Moves.sound(m, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5F, 1.8F);
                });
        l.add(spark);
        l.add(line);
        return l;
    }
}
