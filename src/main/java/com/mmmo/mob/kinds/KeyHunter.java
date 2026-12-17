package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 鍵狩りの傭兵(グラシエ山脈 Lv36。依頼者の決定 2026-11-14: 案 A「氷と封印」、敵役 = 硬貨の買い手)。買い手に雇われ、封印の鍵を狩る人。
 * 技: 斬り(前の扇。パリィ可)/ 突き(踏み込んで真っすぐ。パリィ可)/ 鎖の鉤(頭上で回す合図 → 前の線に赤いエリア → 当たると引き寄せて裂傷。パリィ不可)。
 * 攻略の答え: 鉤を回し始めたら線から横へ外れる。投げた後は手繰りの隙。引き寄せられたら次の斬りをパリィ。
 */
public class KeyHunter extends MmmoMob {

    public static final String ID = "key_hunter";
    public static final int COLOR = 0xFFCE60;
    /** 鎖の鉤の長さ・半幅、引き寄せの強さ、裂傷の長さ。 */
    public static final double HOOK_LEN = 6.5, HOOK_HALF = 0.7, PULL = 1.1;
    public static final int BLEED_TICKS = 60;

    private Area hookArea;

    public KeyHunter(EntityType<? extends KeyHunter> type, Level level) {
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
        return 2.0;
    }

    @Override
    public double preferredMax() {
        return 5.0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move slash = Move.of("slash").range(0, 2.6).cooldown(24).weight(4).timing(10, 4, 12).grade(HitGrade.LIGHT);
        slash.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6, 65, e -> Moves.hit(m, slash, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1));
            Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 1.0, 0), 2.2, 0xD8DCE6);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9F, 1.1F);
        });
        Move lunge = Move.of("lunge").range(3, 6).cooldown(70).weight(3).timing(14, 5, 16).grade(HitGrade.HEAVY).sign(COLOR);
        lunge.onFire((m, t) -> Moves.dash(m, Moves.flat(m.position(), t.position()), 0.9))
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 0.6) && m.markOnce("hit")) Moves.hit(m, lunge, t, Moves.atk(m, 1.4F), Moves.facing(m).scale(0.5), 0.15);
                });
        Move hook = Move.of("hook").range(3, HOOK_LEN).cooldown(120).weight(3).timing(18, 8, 20).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.ATTACK).sign(COLOR);
        hook.onStart((m, t) -> {
            KeyHunter h = (KeyHunter) m;
            h.hookArea = Area.line(m.position(), m.getYRot(), HOOK_LEN, HOOK_HALF);
            Telegraphs.show(m, h.hookArea, hook.timing(m).windup());
            Moves.sound(m, SoundEvents.CHAIN_STEP, 1F, 0.7F);
        }).onFire((m, t) -> {
            KeyHunter h = (KeyHunter) m;
            if (h.hookArea == null) return;
            for (var e : Moves.foesIn(m, h.hookArea))
                Moves.hit(m, hook, e, Moves.atk(m, 0.9F), Moves.flat(e.position(), m.position()).scale(PULL), 0.25, ModEffects.BLEED, BLEED_TICKS);
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 1F, 0.9F);
            h.hookArea = null;
        });
        return List.of(slash, lunge, hook);
    }
}
