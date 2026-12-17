package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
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

/**
 * 雪豹(グラシエ山脈 Lv33〜37。依頼者の決定 2026-11-14: 案 A「氷と封印」)。尾の先の半分が氷の鞭に置き換わった雪豹。ひとりで待ち伏せる。
 * 技: 爪の薙ぎ(前の扇。パリィ可)/ 跳びかかり(遠くから。パリィ不可。足元に印。着地の後に長い隙)/
 * 尾の鞭(体をひねる合図の後、体の周りの円を薙ぐ。攻めの構え。凍え)。
 * 攻略の答え: 跳びかかりは横へ避けて着地の隙に。体をひねったら一度離れる。
 */
public class SnowLeopard extends MmmoMob {

    public static final String ID = "snow_leopard";
    public static final int COLOR = 0xB8E8F8;
    /** 尾の鞭の半径、凍えの長さ。 */
    public static final double LASH_R = 3.6;
    public static final int FREEZE_TICKS = 40;

    public SnowLeopard(EntityType<? extends SnowLeopard> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return COLOR;
    }

    @Override
    public double preferredMin() {
        return 3.0;
    }

    @Override
    public double preferredMax() {
        return 7.0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move claw = Move.of("bite").range(0, 2.8).cooldown(26).weight(4).timing(8, 4, 8).grade(HitGrade.LIGHT);
        claw.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.8, 60, e -> Moves.hit(m, claw, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1));
            Moves.sound(m, SoundEvents.CAT_HISS, 0.8F, 0.7F);
        });
        Move pounce = Move.of("lunge").range(4, 11).cooldown(100).weight(3).timing(16, 6, 16).grade(HitGrade.HEAVY)
                .unparryable().marker(1.5, true).sign(COLOR);
        pounce.onStart((m, t) -> Moves.sound(m, SoundEvents.CAT_HISS, 1F, 0.5F))
                .onFire((m, t) -> Moves.leapAt(m, t.position(), Math.min(1.3, m.distanceTo(t) / 5.0), 0.45))
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 0.5) && m.markOnce("hit")) Moves.hit(m, pounce, t, Moves.atk(m, 1.6F), Moves.facing(m).scale(0.7), 0.25);
                });
        Move lash = Move.of("tail_lash").range(0, LASH_R).cooldown(90).weight(3).timing(12, 6, 14).grade(HitGrade.HEAVY).stance(Stance.ATTACK)
                .unparryable().markerSelf(LASH_R).sign(COLOR);
        lash.onFire((m, t) -> {
            Moves.quake(m, lash, m.position(), LASH_R, Moves.atk(m, 1.2F), 0.6, 0.2, ModEffects.FREEZE, FREEZE_TICKS);
            Moves.fx(m, MobFx.Kind.SWEEP, m.position(), LASH_R, COLOR);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.8F);
        });
        return List.of(claw, pounce, lash);
    }
}
