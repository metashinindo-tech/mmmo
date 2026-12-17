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
 * 棺の亀(ノクト湿地 Lv40〜43)。甲羅が弔いの棺の蓋になった大亀。願い「守護」の裏返し = 閉じ込める。遅くて硬い。
 * 技: 噛みつき(パリィ可)/ 蓋落とし(溜めの構え。自分の周りに印)/ 棺の檻(相手の足元に印。遅れて閉じ込めて動けなくする)。
 * 攻略の答え: 噛みつきはパリィで返す。蓋落としと檻は印の外へ出る。檻の溜めの間にスキルを当てると崩れる。
 */
public class CoffinTurtle extends MmmoMob {

    public static final String ID = "coffin_turtle";
    /** 蓋落としと檻の半径、檻が閉じるまで(tick)、閉じ込める長さ(tick)、技の色。 */
    public static final double LID_R = 3.2, CAGE_R = 2.4;
    public static final int CAGE_DELAY = 8, CAGE_STUN = 40, LID_COLOR = 0x9A8B6A;

    public CoffinTurtle(EntityType<? extends CoffinTurtle> type, Level level) {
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
        return 0x9A8B6A;
    }

    @Override
    public double preferredMax() {
        return 3.0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.8).cooldown(40).weight(4).timing(12, 4, 12).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.8, 55, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.05));
            Moves.sound(m, SoundEvents.TURTLE_AMBIENT_LAND, 0.9F, 0.5F);
        });
        Move lid = Move.of("lid").range(0, LID_R).cooldown(110).weight(3).timing(22, 6, 20).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).markerSelf(LID_R).sign(LID_COLOR);
        lid.onFire((m, t) -> {
            Moves.quake(m, lid, m.position(), LID_R, Moves.atk(m, 1.5F), 0.6, 0.3, null, 0);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), LID_R, LID_COLOR);
            Moves.sound(m, SoundEvents.ANVIL_LAND, 1.2F, 0.6F);
        });
        Move cage = Move.of("cage").range(3, 10).cooldown(160).weight(3).timing(24, 12, 20).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).marker(CAGE_R, true).sign(LID_COLOR);
        cage.onStart((m, t) -> Moves.sound(m, SoundEvents.CHEST_LOCKED, 1.2F, 0.6F))
                .onFire((m, t) -> m.setMoveVec(t.position()))
                .active((m, t, k) -> {
                    Vec3 at = m.moveVec();
                    if (k < CAGE_DELAY) {
                        if (k == 0) Moves.marker(m, at, CAGE_R, CAGE_DELAY);
                    } else if (k == CAGE_DELAY) {
                        Moves.quake(m, cage, at, CAGE_R, Moves.atk(m, 1.2F), 0.0, 0.2, ModEffects.STUN, CAGE_STUN);
                        Moves.fx(m, MobFx.Kind.DUST, at, CAGE_R, LID_COLOR);
                        Moves.sound(m, SoundEvents.CHEST_CLOSE, 1.4F, 0.7F);
                    }
                });
        return List.of(bite, lid, cage);
    }
}
