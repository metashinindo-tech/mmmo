package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.Vec3;

/**
 * 穂波狼(黄金の麦の野・捨て牧の野。平原狼の変種。依頼者の決定 2026-12-24)。背と首が実った麦の畑、尾は麦の束。
 * 技: 噛みつき・飛びかかり(平原狼と同じ)/ 伏せ(姿が麦に紛れて消え、穂が揺れながら近づき、足元の赤い円から跳び出す)/ 誘いの遠吠え(近くの仲間が全部伏せる)。
 * 攻略の答え: 揺れる穂の動きを見る。円が出たら外へ出て、跳び出した後の隙に打つ。溜めの間に怯ませれば伏せられない。数値は私の判断の初期値。
 */
public class WheatWolf extends PlainsWolf {

    public static final String ID = "wheat_wolf";
    public static final int COLOR = 0xF0C860;
    /** 伏せている長さ(発動から跳び出すまで)・円が出る時刻・円の半径・忍び寄る速さ・誘いの届く範囲。 */
    public static final int HIDE_OUT = 26, HIDE_MARK = 14;
    public static final double HIDE_R = 1.1, CREEP = 0.3, CALL_RANGE = 14;

    public WheatWolf(EntityType<? extends WheatWolf> type, Level level) {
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

    private void straw(int n, double spread) {
        if (level() instanceof ServerLevel sl)
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7)), getX(), getY() + 0.4, getZ(), n, spread, 0.25, spread, 0.02);
    }

    @Override
    protected List<Move> buildMoves() {
        List<Move> l = new ArrayList<>(super.buildMoves());
        l.removeIf(m -> m.id.equals("howl"));
        Move hide = Move.of("hide").range(2.5, 9).cooldown(200).weight(2).timing(12, 30, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR);
        hide.onStart((m, t) -> Moves.sound(m, SoundEvents.CROP_BREAK, 1.2F, 0.7F))
                .onFire((m, t) -> {
                    m.setInvisible(true);
                    straw(30, 0.6);
                    Moves.sound(m, SoundEvents.GRASS_BREAK, 1.2F, 0.8F);
                })
                .active((m, t, k) -> {
                    if (k < HIDE_OUT) {
                        if (!m.isInvisible()) m.setInvisible(true);   // 状態異常の付け外しで姿が戻った時
                        straw(3, 0.35);
                        if (k % 6 == 0) Moves.sound(m, SoundEvents.GRASS_STEP, 0.7F, 0.8F);
                    }
                    if (k < HIDE_MARK) {
                        if (m.distanceTo(t) > 1.5) Moves.dash(m, Moves.flat(m.position(), t.position()), CREEP);
                    } else if (k == HIDE_MARK) {
                        m.setMoveVec(t.position());
                        Moves.marker(m, t.position(), HIDE_R, HIDE_OUT - HIDE_MARK);
                    } else if (k < HIDE_OUT) {
                        Vec3 left = m.moveVec().subtract(m.position()).scale(1.0 / (HIDE_OUT - k));
                        Moves.dash(m, new Vec3(left.x, 0, left.z), 1);
                    } else if (k == HIDE_OUT) {
                        m.setInvisible(false);
                        m.setDeltaMovement(0, 0.42, 0);
                        m.hasImpulse = true;
                        straw(50, 0.8);
                        Moves.fx(m, MobFx.Kind.DUST, m.moveVec(), HIDE_R);
                        Moves.sound(m, SoundEvents.WOLF_GROWL, 1.2F, 0.7F);
                        Moves.quake(m, hide, m.moveVec(), HIDE_R, Moves.atk(m, 1.6F), 0.3, 0.45, null, 0);
                    }
                }).onEnd((m, t) -> m.setInvisible(false));
        Move howl = Move.of("howl").range(0, 12).cooldown(320).weight(2).timing(10, 20, 4).when((m, t) -> !mates().isEmpty());
        howl.onFire((m, t) -> {
            Moves.sound(m, SoundEvents.WOLF_HOWL, 1.2F, 1.1F);
            for (WheatWolf w : mates()) {
                if (w.getTarget() == null) w.setTarget(t);
                if (w.getTarget() == t && w.moveGoal().current() == null) w.moveGoal().force("hide");
            }
        });
        l.add(hide);
        l.add(howl);
        return l;
    }

    private List<WheatWolf> mates() {
        return level().getEntitiesOfClass(WheatWolf.class, getBoundingBox().inflate(CALL_RANGE), w -> w != this && w.canAct());
    }
}
