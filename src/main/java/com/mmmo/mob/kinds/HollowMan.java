package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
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
 * 虚ろ人(エルダ大森林 Lv17〜20)。願いを奪われて抜け殻になった人。北の廃村の周りを彷徨う。遅い。
 * 技: 引き裂き(パリィ可)/ 掴みかかり(パリィ不可。避ける。掴まれると動けない)。
 * 3 つ目の技(2026-12-24): cry = 呼び声(近くの同じ種類が急ぐ。溜めをスキルで崩す)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 掴みかかりは横へ避けて、よろめいた隙に打つ。引き裂きはパリィで返す。
 */
public class HollowMan extends MmmoMob {

    public static final String ID = "hollow_man";
    /** 掴みかかりの踏み込みの速さ(ブロック/tick)と、掴まれた時のスタン(tick)。 */
    public static final double GRAB_SPEED = 0.35;
    public static final int GRAB_STUN = 30;

    public HollowMan(EntityType<? extends HollowMan> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xC8D0E0;
    }

    @Override
    public double preferredMax() {
        return 2.6;
    }

    @Override
    protected List<Move> buildMoves() {
        Move claw = Move.of("claw").range(0, 2.8).cooldown(40).weight(4).timing(12, 5, 12).grade(HitGrade.LIGHT);
        claw.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.8, 60, e -> Moves.hit(m, claw, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.05));
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 0.7F);
        });
        Move grab = Move.of("grab").range(1.5, 6).cooldown(140).weight(3).timing(20, 8, 24).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.ATTACK).sign(0xBFE8E8);
        grab.onStart((m, t) -> Moves.sound(m, SoundEvents.ZOMBIE_AMBIENT, 1F, 0.5F))
                .onFire((m, t) -> m.setMoveVec(Moves.flat(m.position(), t.position())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    if (k < 6) Moves.dash(m, m.moveVec(), GRAB_SPEED);
                    if (Moves.touch(m, t, 0.5) && m.markOnce("hit")) Moves.hit(m, grab, t, Moves.atk(m, 1.4F), Vec3.ZERO, 0, ModEffects.STUN, GRAB_STUN);
                });
        return List.of(claw, grab,
                com.mmmo.mob.ai.ThirdMoves.cry("cry", 12, 20, 16, 280, 0x9FB8C8, net.minecraft.sounds.SoundEvents.ZOMBIE_VILLAGER_AMBIENT));
    }
}
