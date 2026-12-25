package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.combat.shot.MagicBolt;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 棘蜘蛛(エルダ大森林 Lv13〜20)。深い森の棘の生えた蜘蛛。
 * 技: 毒の噛みつき(パリィ可、毒)/ 糸玉(離れると撃つ。当たると足が遅くなる)。
 * 3 つ目の技(2026-12-24): webbing = しばらく残る溜まり(離れて戦う)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 糸玉は横へ動いて外す。近づけば噛みつきをパリィで返せる。
 */
public class ThornSpider extends MmmoMob {

    public static final String ID = "thorn_spider";
    /** 糸玉の足止め(tick と 鈍化の段階)。 */
    public static final int WEB_TICKS = 60, WEB_AMP = 2;

    public ThornSpider(EntityType<? extends ThornSpider> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xC8D890;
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
        Move bite = Move.of("bite").range(0, 2.4).cooldown(30).weight(4).timing(8, 3, 8).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.4, 50, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.2), 0.05, ModEffects.POISON, 60));
            Moves.sound(m, SoundEvents.SPIDER_AMBIENT, 0.8F, 1.3F);
        });
        Move web = Move.of("web").range(4, 12).cooldown(90).weight(3).timing(14, 2, 12).grade(HitGrade.LIGHT);
        web.onFire((m, t) -> {
            MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 0.6F);
            if (b != null) {
                b.setColor(0xF0F0E8);
                b.setOnHit(e -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, WEB_TICKS, WEB_AMP)));
            }
            Moves.sound(m, SoundEvents.SPIDER_STEP, 1F, 0.6F);
        });
        return List.of(bite, web,
                com.mmmo.mob.ai.ThirdMoves.puddle("webbing", 3, 9, 2.6, 120, 0.1F, 16, 14, 180, 0xE8E8E8, net.minecraft.world.level.block.Blocks.COBWEB, com.mmmo.mob.fx.MobFx.Kind.WEB, net.minecraft.sounds.SoundEvents.WOOL_PLACE, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40));
    }
}
