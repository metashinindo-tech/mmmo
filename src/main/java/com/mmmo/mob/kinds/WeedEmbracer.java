package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.status.Statuses;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 水草の抱き手(ノクト湿地 Lv45〜48)。沈んだ人の腕に水草が絡み、人の形で立ち上がった物。願い「絆」の裏返し = 離さない。
 * 技: 薙ぎ(パリィ可)/ 抱きつき(掴みかかり。捕まると長く動けない)/ 絡め草(相手の足元に印。遅れて水草が足に巻き、足が鈍る)。
 * 攻略の答え: 薙ぎはパリィ。抱きつきは溜めの間に横へ避けて隙を打つ。絡め草は印の外へ。
 */
public class WeedEmbracer extends MmmoMob {

    public static final String ID = "weed_embracer";
    public static final double TANGLE_R = 2.8;
    public static final int TANGLE_DELAY = 8, EMBRACE_STUN = 50, WEED_COLOR = 0x5E8A4A;
    public static final double EMBRACE_SPEED = 0.33;

    public WeedEmbracer(EntityType<? extends WeedEmbracer> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.FLESH;
    }

    @Override
    public int hitColor() {
        return 0x8CB070;
    }

    @Override
    public double preferredMax() {
        return 3.2;
    }

    @Override
    protected List<Move> buildMoves() {
        Move lash = Move.of("lash").range(0, 3.4).cooldown(40).weight(4).timing(12, 5, 12).grade(HitGrade.LIGHT);
        lash.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.4, 60, e -> Moves.hit(m, lash, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.05));
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9F, 0.7F);
        });
        Move embrace = Move.of("embrace").range(1.5, 6).cooldown(150).weight(3).timing(20, 8, 24).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.ATTACK).sign(WEED_COLOR);
        embrace.onStart((m, t) -> Moves.sound(m, SoundEvents.ZOMBIE_AMBIENT, 1F, 0.4F))
                .onFire((m, t) -> m.setMoveVec(Moves.flat(m.position(), t.position())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    if (k < 6) Moves.dash(m, m.moveVec(), EMBRACE_SPEED);
                    if (Moves.touch(m, t, 0.5) && m.markOnce("hit")) Moves.hit(m, embrace, t, Moves.atk(m, 1.3F), Vec3.ZERO, 0, ModEffects.STUN, EMBRACE_STUN);
                });
        Move tangle = Move.of("tangle").range(3, 10).cooldown(130).weight(3).timing(22, 10, 20).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).marker(TANGLE_R, true).sign(WEED_COLOR);
        tangle.onStart((m, t) -> Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.2F, 0.6F))
                .onFire((m, t) -> m.setMoveVec(t.position()))
                .active((m, t, k) -> {
                    Vec3 at = m.moveVec();
                    if (k < TANGLE_DELAY) {
                        if (k == 0) Moves.marker(m, at, TANGLE_R, TANGLE_DELAY);
                    } else if (k == TANGLE_DELAY) {
                        Moves.quake(m, tangle, at, TANGLE_R, Moves.atk(m, 0.9F), 0.0, 0.1, null, 0);
                        Moves.fx(m, MobFx.Kind.ROOTS, at, TANGLE_R, WEED_COLOR);
                        Moves.sound(m, SoundEvents.AZALEA_LEAVES_BREAK, 1.4F, 0.7F);
                    }
                });
        return List.of(lash, embrace, tangle);
    }
}
