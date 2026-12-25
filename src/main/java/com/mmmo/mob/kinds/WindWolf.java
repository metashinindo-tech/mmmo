package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 岩刃狼(風削りの岩原。平原狼の変種。依頼者の決定 2026-12-24)。鬣・肩・肘・尾が、風に削られた石の刃に置き換わっている。
 * 技: 噛みつき・飛びかかり(平原狼と同じ)/ 駆け抜け(パリィ不可。赤い帯の上を走り、横をすり抜けながら肩の刃で斬る。出血)。
 * 群れ: 1 匹が駆け抜けると、反対側の仲間が続けて駆け抜ける(続けて 3 匹まで)。
 * 攻略の答え: 帯の外へ横に避ける。駆け抜けた後の長い隙に打つ。次の帯がどこから来るかを見る。数値は私の判断の初期値。
 */
public class WindWolf extends PlainsWolf {

    public static final String ID = "wind_wolf";
    public static final int COLOR = 0xB4F4E8;
    /** 駆け抜けの速さ・帯の半分の幅・仲間へ渡す範囲と、続く数の上限。 */
    public static final double PASS_SPEED = 0.95, PASS_HALF = 0.9, RELAY_RANGE = 14;
    public static final int RELAY_MAX = 2;
    private Area area;
    /** 仲間から渡された何匹目か(0 = 自分で始めた)。 */
    private int relay, next;

    public WindWolf(EntityType<? extends WindWolf> type, Level level) {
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
    public com.mmmo.combat.hit.HitMaterial hitMaterial() {
        return com.mmmo.combat.hit.HitMaterial.HARD;
    }

    /** 仲間の駆け抜けの最中か(同じ相手へ 2 匹が一度に走らない)。 */
    private boolean mateRunning() {
        return !level().getEntitiesOfClass(WindWolf.class, getBoundingBox().inflate(RELAY_RANGE), w -> w != this && w.moveGoal().current() != null && w.moveGoal().current().id.equals("pass")).isEmpty();
    }

    /** 相手をはさんで反対側にいる仲間へ、駆け抜けを渡す。 */
    private void pass(LivingEntity t) {
        if (relay >= RELAY_MAX || !t.isAlive() || incapacitated()) return;
        Vec3 to = Moves.flat(position(), t.position());
        WindWolf best = null;
        double far = -2;
        for (WindWolf w : level().getEntitiesOfClass(WindWolf.class, t.getBoundingBox().inflate(RELAY_RANGE), w -> w != this && w.canAct() && w.moveGoal().current() == null)) {
            if (w.getTarget() == null) w.setTarget(t);
            double side = -Moves.flat(t.position(), w.position()).dot(to);
            if (w.getTarget() == t && side > far) {
                far = side;
                best = w;
            }
        }
        if (best != null && best.moveGoal().force("pass")) best.next = relay + 1;
    }

    @Override
    protected List<Move> buildMoves() {
        List<Move> l = new ArrayList<>(super.buildMoves());
        l.removeIf(m -> m.id.equals("howl"));
        Move pass = Move.of("pass").range(3.5, 9).run(PASS_SPEED, 0, 0.6, PASS_HALF).cooldown(140).weight(4).timing(16, 10, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> !((WindWolf) m).mateRunning());
        pass.onStart((m, t) -> {
            relay = next;
            next = 0;
            area = Area.line(m.position(), m.getYRot(), pass.runLen(m), PASS_HALF);
            Telegraphs.show(m, area, pass.timing(m).windup());
            Moves.sound(m, SoundEvents.BREEZE_INHALE, 0.8F, 1.3F);
        }).onFire((m, t) -> {
            m.setMoveVec(Moves.facing(m));
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.7F);
        }).active((m, t, k) -> {
            if (k == pass.timing(m).active() - 1) pass(t);   // 走り終わりに渡す(自分の隙の間に、仲間の帯が出る)
            if (m.horizontalCollision) return;
            Moves.dash(m, m.moveVec(), PASS_SPEED);
            for (LivingEntity e : Moves.lane(m, List.of(area), m.position().add(m.moveVec().scale(0.6)), PASS_HALF))
                if (m.markOnce("p" + e.getId())) Moves.hit(m, pass, e, Moves.atk(m, 1.4F), m.moveVec().scale(0.3), 0.15, ModEffects.BLEED, 50);
            if (k % 3 == 0) Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 0.6, 0), 1.0);
        }).onEnd((m, t) -> m.setDeltaMovement(0, m.getDeltaMovement().y, 0));
        l.add(pass);
        return l;
    }
}
