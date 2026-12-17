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
 * 灯り鷺(ノクト湿地 Lv41〜44)。嘴に提げた灯りで旅人を沼へ誘う鷺。願い「自由」の裏返し = さまよう。細くて素早い。
 * 技: 突き(長い嘴。パリィ可)/ 惑いの灯(溜めの構え。自分の周りが明るく光り、中の相手は吐き気で視界が揺れる)/ 飛び退き(相手から離れる。灯が尾を引く)。
 * 攻略の答え: 突きはパリィで返す。惑いの灯は光の外へ出る。飛び退いた後は寄ってくるので、遠くへ出る技で待つ。
 */
public class LanternHeron extends MmmoMob {

    public static final String ID = "lantern_heron";
    /** 惑いの灯の半径、技の色、吐き気の長さ(tick)。 */
    public static final double GLARE_R = 4.5;
    public static final int GLARE_COLOR = 0xF0D880, GLARE_TICKS = 100;

    public LanternHeron(EntityType<? extends LanternHeron> type, Level level) {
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
        return 0xF0D880;
    }

    @Override
    public double preferredMin() {
        return 2.5;
    }

    @Override
    public double preferredMax() {
        return 5.5;
    }

    @Override
    protected List<Move> buildMoves() {
        Move peck = Move.of("peck").range(0, 3.4).cooldown(36).weight(4).timing(10, 3, 10).grade(HitGrade.LIGHT);
        peck.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.4, 30, e -> Moves.hit(m, peck, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.2), 0.05));
            Moves.sound(m, SoundEvents.CHICKEN_HURT, 0.9F, 0.6F);
        });
        Move glare = Move.of("glare").range(0, GLARE_R).cooldown(130).weight(3).timing(20, 6, 18).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).markerSelf(GLARE_R).sign(GLARE_COLOR);
        glare.onFire((m, t) -> {
            Moves.quake(m, glare, m.position(), GLARE_R, Moves.atk(m, 0.9F), 0.2, 0.1, null, 0);
            for (LivingEntity e : Moves.foes(m, m.position(), GLARE_R)) e.addEffect(new MobEffectInstance(MobEffects.CONFUSION, GLARE_TICKS, 0));
            Moves.fx(m, MobFx.Kind.BURST, m.position().add(0, 1.4, 0), GLARE_R, GLARE_COLOR);
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 0.5F);
        });
        Move flit = Move.of("flit").range(0, 4).cooldown(150).weight(2).timing(6, 8, 8).grade(HitGrade.LIGHT).moving();
        flit.onFire((m, t) -> {
            Vec3 away = Moves.flat(t.position(), m.position());
            Moves.leapAt(m, m.position().add(away.scale(6)), 0.55, 0.3);
            Moves.fx(m, MobFx.Kind.GATHER, m.position().add(0, 1.4, 0), 1.6, GLARE_COLOR);
            Moves.sound(m, SoundEvents.CHICKEN_STEP, 1F, 1.4F);
        });
        return List.of(peck, glare, flit);
    }
}
