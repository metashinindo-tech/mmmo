package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 渇きの霊(カルム荒野 Lv24〜30)。吸い尽くされた願いの残り。砂の渦の体の芯に金の火、周りを割れた器の欠片と古い硬貨が回る。
 * 技: 砂礫の弾(当たると少し遅くなる)/ 渦(溜めの構え。自分の周りに印。周りを引き寄せて削る。後は長くしぼむ)。
 * 3 つ目の技(2026-12-24): sandrun = 走る印(横へ)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 渦の溜めにスキルを当てると崩れる。渦の後のしぼんだ間が狙い目。
 * 当たり判定は地面から立つ柱で、見た目だけが浮いている(飛ばない)。
 */
public class DustWraith extends MmmoMob {

    public static final String ID = "dust_wraith";
    /** 渦の半径(ブロック)と、引き寄せの強さ。 */
    public static final double VORTEX_R = 3.2 * CALM_GROW, PULL = 0.5;
    public static final int SAND_COLOR = 0xD8BC84, CORE_COLOR = 0xFFD680;

    /** 大きさの倍率(当たり判定・技の範囲・エフェクト)。 */
    public static final double G = CALM_GROW;

    public DustWraith(EntityType<? extends DustWraith> type, Level level) {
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
        return HitMaterial.SLIME;
    }

    @Override
    public int hitColor() {
        return 0xF0D898;
    }

    @Override
    public double preferredMin() {
        return 5.0;
    }

    @Override
    public double preferredMax() {
        return 9.0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bolt = Move.of("bolt").range(3, 12).cooldown(50).weight(4).timing(12, 2, 10).grade(HitGrade.LIGHT);
        bolt.onFire((m, t) -> {
            MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 1.0F);
            if (b != null) {
                b.setColor(SAND_COLOR);
                b.setOnHit(e -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1)));
            }
            Moves.sound(m, SoundEvents.SAND_HIT, 1F, 1.4F);
        });
        Move burst = Move.of("burst").range(0, 3.0 * G).cooldown(160).weight(3).timing(20, 4, 24).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).markerSelf(VORTEX_R).sign(CORE_COLOR);
        burst.onFire((m, t) -> {
            for (LivingEntity e : Moves.foes(m, m.position(), VORTEX_R + 1.5 * G)) {
                Vec3 in = Moves.flat(e.position(), m.position()).scale(PULL);
                e.push(in.x, 0.1, in.z);
                e.hurtMarked = true;
            }
            Moves.quake(m, burst, m.position(), VORTEX_R, Moves.atk(m, 1.5F), 0.0, 0.2, null, 0);
            Moves.fx(m, MobFx.Kind.GUST, m.position(), VORTEX_R, SAND_COLOR);
            Moves.sound(m, SoundEvents.SAND_BREAK, 1.4F, 0.5F);
        });
        return List.of(bolt, burst,
                com.mmmo.mob.ai.ThirdMoves.line("sandrun", 3, 10, 5, 1.6, 1.2, 0.9F, 16, 3, 20, 150, SAND_COLOR, com.mmmo.mob.fx.MobFx.Kind.GUST, net.minecraft.sounds.SoundEvents.SAND_BREAK, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40));
    }
}
