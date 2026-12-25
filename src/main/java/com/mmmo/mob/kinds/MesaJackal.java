package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.RockPillar;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 台地豺(赤い卓状台地。硬貨豺の変種。依頼者の決定 2026-12-24)。背が赤い地層の台地になって積み上がり、層の間に埋まった硬貨の列が光る。
 * 技: 噛みつき・跳びかかり(硬貨豺と同じ)/ 岩の柱(パリィ不可。前足で地面を叩き、赤い帯の上に岩の柱が手前から順に突き出る)。
 * 群れ: 1 匹が前で壁になり(正面からの傷が FRONT_MULT に下がる)、ほかの豺は相手の裏へ回る。
 * 攻略の答え: 壁の役は横か後ろから打つ。柱は横へ避ける。数値は私の判断の初期値。
 */
public class MesaJackal extends CoinJackal {

    public static final String ID = "mesa_jackal";
    public static final int COLOR = 0xE08050;
    /** 正面から受ける傷の倍率・柱の数・間・1 本ごとの tick・当たりの半径・帯の半分の幅・裏へ回る仲間の範囲と距離。 */
    public static final float FRONT_MULT = 0.6F;
    public static final int PILLARS = 5, PILLAR_EVERY = 3;
    public static final double STEP = 1.7 * G, PILLAR_R = 0.75 * G, HALF = 0.75 * G, MATE_RANGE = 16, BACK = 2.2 * G;
    private Area area;

    public MesaJackal(EntityType<? extends MesaJackal> type, Level level) {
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
    public com.mmmo.combat.hit.HitMaterial hitMaterial() {
        return com.mmmo.combat.hit.HitMaterial.HARD;
    }

    @Override
    protected float weakness(DamageSource source) {
        return source.getEntity() != null && !incapacitated() && fromFront(source.getEntity().position()) ? FRONT_MULT : 1F;
    }

    /** 壁の役か(同じ相手を狙う台地豺のうち、番号の一番小さい者)。 */
    private boolean leads(LivingEntity t) {
        return level().getEntitiesOfClass(MesaJackal.class, getBoundingBox().inflate(MATE_RANGE), w -> w != this && w.isAlive() && w.getTarget() == t && w.getId() < getId()).isEmpty();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || tickCount % 10 != 0) return;
        LivingEntity t = getTarget();
        if (t == null || incapacitated() || !leads(t)) return;
        flank(null, 0);
        Vec3 behind = t.position().add(Moves.flat(position(), t.position()).scale(BACK));
        for (CoinJackal w : level().getEntitiesOfClass(CoinJackal.class, getBoundingBox().inflate(MATE_RANGE), w -> w != this && w.isAlive() && w.getTarget() == t)) w.flank(behind, 15);
    }

    @Override
    protected List<Move> buildMoves() {
        List<Move> l = new ArrayList<>(super.buildMoves());
        Move pillars = Move.of("pillars").range(1.5 * G, STEP * PILLARS).cooldown(130).weight(4).timing(18, 16, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        pillars.onStart((m, t) -> {
            area = Area.line(m.position(), m.getYRot(), STEP * PILLARS + PILLAR_R, HALF);
            Telegraphs.show(m, area, pillars.timing(m).windup());
            Moves.sound(m, SoundEvents.RAVAGER_STEP, 1.4F, 0.6F);
        }).onFire((m, t) -> {
            Moves.fx(m, MobFx.Kind.DUST, m.position().add(Moves.facing(m).scale(0.6 * G)), 0.6);
            Moves.sound(m, SoundEvents.RAVAGER_ATTACK, 1F, 0.7F);
        }).active((m, t, k) -> {
            if (k % PILLAR_EVERY != 0 || k / PILLAR_EVERY >= PILLARS) return;
            Vec3 at = m.position().add(Moves.facing(m).scale(STEP * (k / PILLAR_EVERY + 1) * m.sizeScale()));
            List<LivingEntity> in = Moves.foesIn(m, area);
            for (LivingEntity e : Moves.foes(m, at, PILLAR_R)) if (in.contains(e) && m.markOnce("c" + e.getId())) Moves.hit(m, pillars, e, Moves.atk(m, 1.4F), Vec3.ZERO, 0.6);
            Moves.fx(m, MobFx.Kind.DUST, at, PILLAR_R / G, 0xD88858);
            if (m.level() instanceof ServerLevel sl) RockPillar.raise(sl, at, 1.9F + 0.25F * (k / PILLAR_EVERY), 1.15F, m.getYRot());
            if (m.level() instanceof ServerLevel sl) sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.RED_TERRACOTTA.defaultBlockState()), at.x, at.y + 0.3, at.z, 24, 0.5, 0.5, 0.5, 0.1);
            m.level().playSound(null, at.x, at.y, at.z, SoundEvents.DRIPSTONE_BLOCK_BREAK, net.minecraft.sounds.SoundSource.HOSTILE, 1.4F, 0.6F);
        });
        l.add(pillars);
        return l;
    }
}
