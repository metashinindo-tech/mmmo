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
 * 朽ちた舟の亡霊(ノクト湿地 Lv46〜48)。渡し賃を貰えず、渡し守のまま湿地に残った亡霊。願い「一撃」の裏返し = 恨む。手の棹を振る。
 * 技: 棹の薙ぎ(広い扇。パリィ可)/ 錨落とし(相手の足元に印。遅れて朽ちた錨が落ちる。出血)/ 澱の渦(溜めの構え。自分の周りの水が渦巻き、中の相手は毒)。
 * 攻略の答え: 薙ぎはパリィ。錨は印の外へ。渦は溜めの間にスキルを当てて崩す。
 */
public class RottenBoatman extends MmmoMob {

    public static final String ID = "rotten_boatman";
    public static final double ANCHOR_R = 2.4, WHIRL_R = 4.0;
    public static final int ANCHOR_DELAY = 10, GRUDGE_COLOR = 0x6A7E78;

    public RottenBoatman(EntityType<? extends RottenBoatman> type, Level level) {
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
        return 0x8CA0A0;
    }

    @Override
    public double preferredMax() {
        return 3.6;
    }

    @Override
    protected List<Move> buildMoves() {
        Move sweep = Move.of("sweep").range(0, 4.2).cooldown(50).weight(4).timing(14, 5, 14).grade(HitGrade.LIGHT);
        sweep.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 4.2, 70, e -> Moves.hit(m, sweep, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.6), 0.1));
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9F, 0.5F);
        });
        Move anchor = Move.of("anchor").range(3, 10).cooldown(130).weight(3).timing(24, 12, 20).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).marker(ANCHOR_R, true).sign(GRUDGE_COLOR);
        anchor.onStart((m, t) -> Moves.sound(m, SoundEvents.CHAIN_PLACE, 1.2F, 0.6F))
                .onFire((m, t) -> m.setMoveVec(t.position()))
                .active((m, t, k) -> {
                    Vec3 at = m.moveVec();
                    if (k < ANCHOR_DELAY) {
                        if (k == 0) Moves.marker(m, at, ANCHOR_R, ANCHOR_DELAY);
                    } else if (k == ANCHOR_DELAY) {
                        Moves.quake(m, anchor, at, ANCHOR_R, Moves.atk(m, 1.5F), 0.3, 0.4, ModEffects.BLEED, 100);
                        Moves.fx(m, MobFx.Kind.SHOCKWAVE, at, ANCHOR_R, GRUDGE_COLOR);
                        Moves.sound(m, SoundEvents.ANVIL_LAND, 1.4F, 0.7F);
                    }
                });
        Move whirl = Move.of("whirl").range(0, WHIRL_R).cooldown(150).weight(3).timing(22, 8, 20).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).markerSelf(WHIRL_R).sign(GRUDGE_COLOR);
        whirl.onFire((m, t) -> {
            Moves.quake(m, whirl, m.position(), WHIRL_R, Moves.atk(m, 1.0F), 0.3, 0.2, ModEffects.POISON, 100);
            Moves.fx(m, MobFx.Kind.RAIN, m.position(), WHIRL_R, GRUDGE_COLOR);
            Moves.sound(m, SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, 1.2F, 0.6F);
        });
        return List.of(sweep, anchor, whirl);
    }
}
