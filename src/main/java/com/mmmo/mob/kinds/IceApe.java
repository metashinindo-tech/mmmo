package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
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
 * 氷背の大猿(グラシエ山脈の精鋭 Lv39。依頼者の決定 2026-11-14: 案 A「氷と封印」)。背の毛が氷河に置き換わった大猿。骨と動きはゴブリン(類人猿の二足)を大きくしたもの。
 * 技: 拳の連打(振り下ろし → 横殴りの 2 段。パリィ可)/ 氷塊投げ(遠くの相手へ大きな弾。凍え)/
 * 叩きつけ(両の拳を頭上で組む合図 → 周りの円。パリィ不可。凍え)/ 咆哮(近くの相手を短く怯ませる。パリィ不可)。
 * 攻略の答え: 連打は 2 段目までパリィを続ける。拳を頭上で組んだら円の外へ。咆哮の間は無防備なので背の氷河の後ろへ回る。
 */
public class IceApe extends MmmoMob {

    public static final String ID = "ice_ape";
    public static final int COLOR = 0x9ADCFF, FREEZE_TICKS = 50;
    /** 叩きつけと咆哮の半径、連打の 2 段目の時刻(発動から tick)。 */
    public static final double POUND_R = 4.2, ROAR_R = 6.0;
    public static final int SECOND_HIT = 6;

    public IceApe(EntityType<? extends IceApe> type, Level level) {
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
    public double preferredMax() {
        return 3.6;
    }

    @Override
    protected List<Move> buildMoves() {
        Move swipe = Move.of("swipe").anim("slash").range(0, 3.4).cooldown(50).weight(4).timing(16, 12, 14).grade(HitGrade.HEAVY);
        swipe.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.2, 45, e -> Moves.hit(m, swipe, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.2));
            Moves.sound(m, SoundEvents.RAVAGER_ATTACK, 0.9F, 1.2F);
        }).active((m, t, k) -> {
            if (k != SECOND_HIT) return;
            Moves.cone(m, Moves.facing(m), 3.6, 80, e -> Moves.hit(m, swipe, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.8), 0.25));
            Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 1.4, 0), 3.0, COLOR);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.6F);
        });
        Move hurl = Move.of("hurl").anim("throw").range(5, 14).cooldown(90).weight(3).timing(18, 3, 12).grade(HitGrade.HEAVY).sign(COLOR);
        hurl.onFire((m, t) -> {
            MagicBolt b = Moves.shoot(m, HitGrade.HEAVY, 2.0F);
            if (b != null) b.setOnHit(e -> Statuses.apply(e, ModEffects.FREEZE, FREEZE_TICKS));
            Moves.sound(m, SoundEvents.SNOW_GOLEM_SHOOT, 1.2F, 0.5F);
        });
        Move pound = Move.of("pound").range(0, 3.6).cooldown(150).weight(3).timing(24, 4, 26).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).markerSelf(POUND_R).sign(COLOR);
        pound.onFire((m, t) -> {
            Moves.quake(m, pound, m.position(), POUND_R, Moves.atk(m, 1.8F), 0.8, 0.4, ModEffects.FREEZE, FREEZE_TICKS);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), POUND_R, COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.6F);
        });
        Move roar = Move.of("roar").range(0, ROAR_R).cooldown(320).weight(2).timing(14, 20, 10).grade(HitGrade.LIGHT).unparryable().noAim().sign(COLOR);
        roar.onFire((m, t) -> {
            Moves.quake(m, roar, m.position(), ROAR_R, Moves.atk(m, 0.3F), 0.4, 0.1, ModEffects.STUN, 20);
            Moves.fx(m, MobFx.Kind.ROAR, m.position().add(0, 2.4, 0), ROAR_R, COLOR);
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 1.4F, 0.8F);
        });
        return List.of(swipe, hurl, pound, roar);
    }
}
