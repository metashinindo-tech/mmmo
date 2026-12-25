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
 * 若木の番兵(エルダ大森林の精鋭 Lv14〜20)。森を守る若い木の巨人。強靱が高い(重装)。
 * 技: 叩き潰し(両腕を振り下ろす。パリィ可)/ 根の噴出(溜めの構え。相手の足元に印。少し遅れて根が突き上がる)。
 * 3 つ目の技(2026-12-24): sweep = 二段(2 打目まで待ってパリィ)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 叩き潰しはパリィで返すと崩れる。根は印を見て外へ出る。溜めの間にスキルを当てると崩れる。
 */
public class SaplingSentinel extends MmmoMob {

    public static final String ID = "sapling_sentinel";
    /** 根の噴出の半径と、印が出てから突き上がるまで(tick)。 */
    public static final double ROOT_R = 2.6;
    public static final int ROOT_DELAY = 6;

    /** 技のエフェクトの色(木・樹液)。 */
    public static final int WOOD_COLOR = 0x7A5A3A, SAP_COLOR = 0x9BC46A;

    public SaplingSentinel(EntityType<? extends SaplingSentinel> type, Level level) {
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
        return 0xFFC860;
    }

    @Override
    public double preferredMax() {
        return 3.2;
    }

    @Override
    protected List<Move> buildMoves() {
        Move smash = Move.of("smash").range(0, 3.6).cooldown(60).weight(4).timing(20, 4, 22).grade(HitGrade.HEAVY);
        smash.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.6, 70, e -> Moves.hit(m, smash, e, Moves.atk(m, 1.6F), Moves.facing(m).scale(0.7), 0.3));
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position().add(Moves.facing(m).scale(2.2)), 2.4, WOOD_COLOR);
            Moves.sound(m, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 1F, 0.6F);
        });
        Move roots = Move.of("roots").range(3, 12).cooldown(140).weight(3).timing(24, 10, 20).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).marker(ROOT_R, true).sign(SAP_COLOR);
        roots.onStart((m, t) -> Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.2F, 0.5F))
                .onFire((m, t) -> m.setMoveVec(t.position()))
                .active((m, t, k) -> {
                    Vec3 at = m.moveVec();
                    if (k < ROOT_DELAY) {
                        if (k == 0) Moves.marker(m, at, ROOT_R, ROOT_DELAY);
                    } else if (k == ROOT_DELAY) {
                        Moves.quake(m, roots, at, ROOT_R, Moves.atk(m, 1.4F), 0.2, 0.8, ModEffects.STUN, 20);
                        Moves.fx(m, MobFx.Kind.ROOTS, at, ROOT_R, WOOD_COLOR);
                        Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.4F, 0.7F);
                    }
                });
        return List.of(smash, roots,
                com.mmmo.mob.ai.ThirdMoves.twice("sweep", 4.0, 75, 1.0F, 16, 14, 22, 150, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_STRONG, null, 0));
    }
}
