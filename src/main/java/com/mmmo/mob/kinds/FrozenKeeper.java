package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 凍った鍵守り(グラシエ山脈の精鋭 Lv38。依頼者の決定 2026-11-14: 案 A「氷と封印」)。封印の鍵を預かった番人が自ら氷に籠もった姿。
 * 骨と動きは若木の番兵と同じ。技: 大鍵の叩きつけ(前の扇。パリィ可。凍え)/ 氷の封じ(離れた相手の足元に印 → 氷の棘が突き上がる。パリィ不可。凍え)。
 * 攻略の答え: 叩きつけは長い振りかぶりを見てパリィ。離れると足元に印が出るので、印を見たら横へ。
 */
public class FrozenKeeper extends MmmoMob {

    public static final String ID = "frozen_keeper";
    /** 氷の封じの半径と、印が出てから突き上がるまで(tick)。 */
    public static final double SEAL_R = 2.8;
    public static final int SEAL_DELAY = 8;
    public static final int ICE_COLOR = 0x9ADCFF, FREEZE_TICKS = 40;

    public FrozenKeeper(EntityType<? extends FrozenKeeper> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public int hitColor() {
        return ICE_COLOR;
    }

    @Override
    public double preferredMax() {
        return 3.4;
    }

    @Override
    protected List<Move> buildMoves() {
        Move smash = Move.of("smash").range(0, 3.8).cooldown(64).weight(4).timing(22, 4, 24).grade(HitGrade.HEAVY);
        smash.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.8, 70,
                    e -> Moves.hit(m, smash, e, Moves.atk(m, 1.6F), Moves.facing(m).scale(0.7), 0.3, ModEffects.FREEZE, FREEZE_TICKS));
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position().add(Moves.facing(m).scale(2.4)), 2.4, ICE_COLOR);
            Moves.sound(m, SoundEvents.GLASS_BREAK, 1.2F, 0.5F);
        });
        Move seal = Move.of("roots").range(3, 12).cooldown(140).weight(3).timing(26, 10, 22).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).marker(SEAL_R, true).sign(ICE_COLOR);
        seal.onStart((m, t) -> Moves.sound(m, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.4F, 0.5F))
                .onFire((m, t) -> m.setMoveVec(t.position()))
                .active((m, t, k) -> {
                    Vec3 at = m.moveVec();
                    if (k < SEAL_DELAY) {
                        if (k == 0) Moves.marker(m, at, SEAL_R, SEAL_DELAY);
                    } else if (k == SEAL_DELAY) {
                        Moves.quake(m, seal, at, SEAL_R, Moves.atk(m, 1.4F), 0.2, 0.8, ModEffects.FREEZE, FREEZE_TICKS * 2);
                        Moves.fx(m, MobFx.Kind.ROOTS, at, SEAL_R, ICE_COLOR);
                        Moves.sound(m, SoundEvents.GLASS_BREAK, 1.4F, 0.7F);
                    }
                });
        return List.of(smash, seal,
                com.mmmo.mob.ai.ThirdMoves.guard("locked", 44, 3.6, 1.5F, 10, 22, 200, ICE_COLOR, com.mmmo.mob.fx.MobFx.Kind.ICE_SHATTER, net.minecraft.sounds.SoundEvents.GLASS_BREAK, com.mmmo.core.registry.ModEffects.FREEZE, FREEZE_TICKS));
    }
}
