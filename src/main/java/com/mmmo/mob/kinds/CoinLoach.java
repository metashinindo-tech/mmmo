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
 * 硬貨喰いの泥鰌(ノクト湿地 Lv43〜46)。渡し賃の硬貨を呑み込み続けて、腹と鱗が硬貨になった巨大な泥鰌。願い「富」の裏返し = 貪る。
 * 技: 噛みつき(出血。パリィ可)/ 泥吐き(遠くへ泥の弾。当たると毒)/ 丸呑み(溜めてから跳びかかる。避ける)。
 * 攻略の答え: 噛みつきはパリィ。丸呑みは溜めの間に横へ避けて、着地の隙を打つ。
 */
public class CoinLoach extends MmmoMob {

    public static final String ID = "coin_loach";
    public static final int MUD_COLOR = 0x7A6A48;

    public CoinLoach(EntityType<? extends CoinLoach> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.SLIME;
    }

    @Override
    public int hitColor() {
        return 0xD4A842;
    }

    @Override
    public double preferredMax() {
        return 3.0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.6).cooldown(36).weight(4).timing(10, 4, 10).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6, 50, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.25), 0.05, ModEffects.BLEED, 80));
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_STRONG, 0.9F, 0.7F);
        });
        Move spit = Move.of("spit").range(4, 12).cooldown(80).weight(3).timing(14, 2, 12).grade(HitGrade.LIGHT);
        spit.onFire((m, t) -> {
            MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 0.7F);
            if (b != null) {
                b.setColor(MUD_COLOR);
                b.setOnHit(e -> Statuses.apply(e, ModEffects.POISON, 80));
            }
            Moves.sound(m, SoundEvents.MUD_BREAK, 1.2F, 0.6F);
        });
        Move gulp = Move.of("gulp").range(2, 7).cooldown(150).weight(3).timing(22, 8, 24).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.ATTACK).sign(0xD4A842);
        gulp.onStart((m, t) -> Moves.sound(m, SoundEvents.GENERIC_EAT, 1.2F, 0.5F))
                .onFire((m, t) -> {
                    Moves.leapAt(m, t.position(), 0.6, 0.3);
                    m.setMoveVec(Moves.flat(m.position(), t.position()));
                })
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 0.4) && m.markOnce("hit")) Moves.hit(m, gulp, t, Moves.atk(m, 1.6F), Moves.facing(m).scale(0.3), 0.1, ModEffects.BLEED, 100);
                });
        return List.of(bite, spit, gulp);
    }
}
