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
 * 糸引きの人形蜘蛛(ノクト湿地の精鋭 Lv48〜50)。死者の指と首に糸をかけて人形のように歩かせる大蜘蛛。願い「支配」の裏返し = 操る。
 * 技: 噛みつき(毒。パリィ可)/ 引き糸(遠くへ糸を飛ばし、当たった相手を引き寄せる)/ 操り(相手の足元に印。遅れて糸が絡み、動きを止める)。
 * 攻略の答え: 噛みつきはパリィ。引き糸は横へ避ける。操りは印の外へ。溜めの間にスキルを当てると崩れる。
 */
public class PuppetSpider extends MmmoMob {

    public static final String ID = "puppet_spider";
    public static final double PUPPET_R = 2.6;
    public static final int PUPPET_DELAY = 8, PUPPET_STUN = 40, STRING_COLOR = 0xE8E0D0;

    public PuppetSpider(EntityType<? extends PuppetSpider> type, Level level) {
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
        return 0xD8C8B0;
    }

    @Override
    public double preferredMin() {
        return 2.0;
    }

    @Override
    public double preferredMax() {
        return 6.0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.8).cooldown(36).weight(4).timing(10, 4, 10).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.8, 55, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.05, ModEffects.POISON, 100));
            Moves.sound(m, SoundEvents.SPIDER_AMBIENT, 0.9F, 0.7F);
        });
        Move strings = Move.of("strings").range(4, 12).cooldown(90).weight(3).timing(14, 2, 12).grade(HitGrade.LIGHT);
        strings.onFire((m, t) -> {
            MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 0.6F);
            if (b != null) {
                b.setColor(STRING_COLOR);
                b.setOnHit(e -> {
                    Vec3 pull = Moves.flat(e.position(), m.position()).scale(0.8);
                    e.setDeltaMovement(pull.x, 0.2, pull.z);
                    e.hurtMarked = true;
                });
            }
            Moves.sound(m, SoundEvents.SPIDER_STEP, 1F, 0.6F);
        });
        Move puppet = Move.of("puppet").range(3, 10).cooldown(150).weight(3).timing(24, 12, 20).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).marker(PUPPET_R, true).sign(STRING_COLOR);
        puppet.onStart((m, t) -> Moves.sound(m, SoundEvents.SPIDER_AMBIENT, 1.2F, 0.6F))
                .onFire((m, t) -> m.setMoveVec(t.position()))
                .active((m, t, k) -> {
                    Vec3 at = m.moveVec();
                    if (k < PUPPET_DELAY) {
                        if (k == 0) Moves.marker(m, at, PUPPET_R, PUPPET_DELAY);
                    } else if (k == PUPPET_DELAY) {
                        Moves.quake(m, puppet, at, PUPPET_R, Moves.atk(m, 1.2F), 0.0, 0.1, ModEffects.STUN, PUPPET_STUN);
                        Moves.fx(m, MobFx.Kind.WEB, at, PUPPET_R, STRING_COLOR);
                        Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.4F, 0.7F);
                    }
                });
        return List.of(bite, strings, puppet);
    }
}
