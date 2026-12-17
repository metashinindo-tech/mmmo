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
 * 器の番人(カルム荒野 Lv24〜30)。遺跡(願いを集めた大祭殿)を守る砂岩の人形。頭は口の開いた器で、中に願いの火が灯る。
 * 技: 叩き潰し(パリィ可)/ 器の光(パリィ不可、溜めの構え。相手の足元に印。少し遅れて光が落ち、燃やす)。
 * 攻略の答え: 器の光の溜めにスキルを当てると崩れる。叩き潰しはパリィで返す。
 */
public class UrnGuard extends MmmoMob {

    public static final String ID = "urn_guard";
    /** 器の光の半径と、印が出てから落ちるまで(tick)。 */
    public static final double BEAM_R = 2.2 * CALM_GROW;
    public static final int BEAM_DELAY = 6;
    public static final int STONE_COLOR = 0xD4BC8A, FIRE_COLOR = 0xFFD680;

    /** 大きさの倍率(当たり判定・技の範囲・エフェクト)。 */
    public static final double G = CALM_GROW;

    public UrnGuard(EntityType<? extends UrnGuard> type, Level level) {
        super(type, level);
    }

    @Override
    public double fxScale() {
        return G;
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
        return 0xFFD680;
    }

    @Override
    public double preferredMax() {
        return 3.2 * G;
    }

    @Override
    protected List<Move> buildMoves() {
        Move smash = Move.of("smash").range(0, 3.6 * G).cooldown(60).weight(4).timing(20, 4, 22).grade(HitGrade.HEAVY);
        smash.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.6 * G, 70, e -> Moves.hit(m, smash, e, Moves.atk(m, 1.6F), Moves.facing(m).scale(0.7), 0.3));
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position().add(Moves.facing(m).scale(2.2 * G)), 2.4, STONE_COLOR);
            Moves.sound(m, SoundEvents.STONE_BREAK, 1.2F, 0.6F);
        });
        Move beam = Move.of("beam").range(3, 12).cooldown(140).weight(3).timing(22, 8, 18).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).marker(BEAM_R, true).sign(FIRE_COLOR);
        beam.onStart((m, t) -> Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 1F, 0.8F))
                .onFire((m, t) -> m.setMoveVec(t.position()))
                .active((m, t, k) -> {
                    Vec3 at = m.moveVec();
                    if (k < BEAM_DELAY) {
                        if (k == 0) Moves.marker(m, at, BEAM_R, BEAM_DELAY);
                    } else if (k == BEAM_DELAY) {
                        Moves.quake(m, beam, at, BEAM_R, Moves.atk(m, 1.5F), 0.3, 0.3, ModEffects.BURN, 60);
                        Moves.fx(m, MobFx.Kind.BURST, at, BEAM_R, FIRE_COLOR);
                        Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1.2F, 0.7F);
                    }
                });
        return List.of(smash, beam);
    }
}
