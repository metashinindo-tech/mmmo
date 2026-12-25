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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 迷い火(エルダ大森林 Lv12〜20)。池と茸の森を漂う青白い炎。離れて撃ち、近づかれると弾ける。
 * 技: 炎の弾(燃焼)/ 弾け(溜めの構え。自分の周りに印。周りを焼く。弾けた後は長くしぼむ)。
 * 3 つ目の技(2026-12-24): flicker = 消えて後ろへ出る(振り向いて離れる)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 弾けの溜めにスキルを当てると崩れる。弾けた後のしぼんだ間が狙い目。燃焼は効かない。
 * 当たり判定は地面から立つ柱で、見た目だけが浮いている(飛ばない)。
 */
public class Wisp extends MmmoMob {

    public static final String ID = "wisp";
    /** 弾けの半径(ブロック)。 */
    public static final double BURST_R = 3.0;

    /** 炎の色。 */
    public static final int FLAME_COLOR = 0x66E0FF;

    public Wisp(EntityType<? extends Wisp> type, Level level) {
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
        return 0x8FE0FF;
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
            if (b != null) b.setOnHit(e -> Statuses.apply(e, ModEffects.BURN, 60));
            Moves.sound(m, SoundEvents.BLAZE_SHOOT, 0.6F, 1.5F);
        });
        Move burst = Move.of("burst").range(0, 2.8).cooldown(160).weight(3).timing(20, 4, 24).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).markerSelf(BURST_R).sign(FLAME_COLOR);
        burst.onFire((m, t) -> {
            Moves.quake(m, burst, m.position(), BURST_R, Moves.atk(m, 1.6F), 0.7, 0.3, ModEffects.BURN, 80);
            Moves.fx(m, MobFx.Kind.FLAME, m.position().add(0, 1.1, 0), BURST_R, FLAME_COLOR);
            Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1.2F, 0.6F);
        });
        return List.of(bolt, burst,
                com.mmmo.mob.ai.ThirdMoves.vanish("flicker", 3, 11, 2.0, 0.9F, 10, 18, 140, FLAME_COLOR, com.mmmo.mob.fx.MobFx.Kind.FLAME, net.minecraft.sounds.SoundEvents.FIRECHARGE_USE, com.mmmo.core.registry.ModEffects.BURN, 40));
    }
}
