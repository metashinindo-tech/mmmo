package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 霜牙狼(グラシエ山脈 Lv30〜35。依頼者の決定 2026-11-14: 案 A「氷と封印」)。砦の冷気を吸い、肩・背・腰から氷の牙が生えた狼。群れで動く。
 * 技: 噛みつき(パリィ可)/ 跳びかかり(パリィ不可。足元に印。当たると凍え)/ 霜の遠吠え(前の扇に冷気。凍え。近くの仲間が相手へ向かう)。
 * 攻略の答え: 跳びかかりは横へ避けて着地の隙に。遠吠えの溜め(鼻先を空へ)の間に後ろへ回る。
 */
public class FrostWolf extends MmmoMob {

    public static final String ID = "frost_wolf";
    public static final int COLOR = 0x8CE6FF;
    /** 群れを呼ぶ範囲、遠吠えの冷気の届く距離と半角、凍えの長さ。 */
    public static final double PACK_RANGE = 16, HOWL_R = 5.0, HOWL_HALF = 45;
    public static final int FREEZE_TICKS = 30;

    public FrostWolf(EntityType<? extends FrostWolf> type, Level level) {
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
        return 2.5;
    }

    @Override
    public double preferredMax() {
        return 5.5;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean ok = super.hurt(source, amount);
        if (ok && !level().isClientSide && source.getEntity() instanceof LivingEntity by && by != this) callPack(by);
        return ok;
    }

    private void callPack(LivingEntity t) {
        for (FrostWolf w : level().getEntitiesOfClass(FrostWolf.class, getBoundingBox().inflate(PACK_RANGE), w -> w != this && w.isAlive()))
            if (w.getTarget() == null) w.setTarget(t);
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.6).cooldown(30).weight(4).timing(8, 3, 6).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6, 50, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1));
            Moves.sound(m, SoundEvents.WOLF_GROWL, 0.8F, 1.2F);
        });
        Move lunge = Move.of("lunge").range(3, 8).cooldown(90).weight(3).timing(14, 6, 14).grade(HitGrade.HEAVY)
                .unparryable().marker(1.4, true).sign(COLOR);
        lunge.onStart((m, t) -> Moves.sound(m, SoundEvents.WOLF_GROWL, 1F, 0.8F))
                .onFire((m, t) -> Moves.leapAt(m, t.position(), Math.min(1.1, m.distanceTo(t) / 5.0), 0.35))
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 0.4) && m.markOnce("hit"))
                        Moves.hit(m, lunge, t, Moves.atk(m, 1.5F), Moves.facing(m).scale(0.6), 0.2, ModEffects.FREEZE, FREEZE_TICKS);
                });
        Move howl = Move.of("howl").range(0, HOWL_R).cooldown(200).weight(2).timing(14, 20, 8).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        howl.onStart((m, t) -> Moves.sound(m, SoundEvents.WOLF_HOWL, 1.2F, 1.3F))
                .onFire((m, t) -> {
                    Moves.cone(m, Moves.facing(m), HOWL_R, HOWL_HALF, e -> Moves.hit(m, howl, e, Moves.atk(m, 0.6F), Vec3.ZERO, 0.05, ModEffects.FREEZE, FREEZE_TICKS));
                    Moves.fx(m, MobFx.Kind.GUST, m.position().add(Moves.facing(m).scale(HOWL_R * 0.5)), HOWL_R * 0.5, COLOR);
                    if (t != null) ((FrostWolf) m).callPack(t);
                });
        return List.of(bite, lunge, howl);
    }
}
