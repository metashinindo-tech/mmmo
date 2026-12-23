package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.Stance;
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
 * 結晶角の野牛(リーフェの精鋭 Lv7〜10。石切り場の荒れ野と湖畔の林。依頼者の決定 2026-11-14 案 A)。角猪の骨と動きを 1.35 倍にした体。
 * 技: 角の突き上げ(パリィ可)/ 突進(パリィ不可。止まった所で結晶が弾けて周りを打つ。壁に当たるとダウン)/ 結晶の構え(守りの構え。触れると刺さる)。
 * 攻略の答え: 背中は 1.5 倍(角猪と同じ)。突進は横へ避け、止まった後の結晶の弾けから離れる。結晶の構えは強攻撃で崩れる。
 * 予兆は赤いエリア(依頼者の決定 2026-11-15: 精鋭も新しいボスと同じに): 突き上げ = 前の扇、突進 = 相手へ向けた直線(長さ = 速さ × 発動の tick)。
 * 当たりは赤いエリアと同じ形、溜めの間は向きを変えない。
 */
public class CrystalBison extends HornedBoar {

    public static final String ID = "crystal_bison";
    public static final double BISON_CHARGE_SPEED = 0.6, SHATTER_R = 3.0, CHARGE_HIT_R = 1.9;
    public static final int CRYSTAL_COLOR = 0xF0CEFF;
    /** 赤いエリアの形: 突き上げの扇の半径と半分の角度、突進の直線の長さ(速さ × 発動の tick)。 */
    public static final double GORE_R = 3.6, GORE_HALF = 50, CHARGE_LEN = BISON_CHARGE_SPEED * 24;
    /** 今の技の赤いエリア(当たりも同じ形)。 */
    private final List<Area> areas = new ArrayList<>();

    public CrystalBison(EntityType<? extends CrystalBison> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xE8D8F8;
    }

    @Override
    public double preferredMin() {
        return 4.0;
    }

    @Override
    public double preferredMax() {
        return 8.0;
    }

    @Override
    public void onMoveStart(Move move) {
        super.onMoveStart(move);
        areas.clear();
    }

    public List<Area> areas() {
        return areas;
    }

    private static CrystalBison self(com.mmmo.mob.MmmoMob m) {
        return (CrystalBison) m;
    }

    private void show(Area a, int ticks) {
        areas.add(a);
        Telegraphs.show(this, a, ticks);
    }

    @Override
    protected List<Move> buildMoves() {
        Move gore = Move.of("gore").range(0, 3.6).cooldown(50).weight(3).timing(12, 4, 10).grade(HitGrade.HEAVY).noAim();
        gore.onStart((m, t) -> self(m).show(Area.fan(m.position(), m.getYRot(), GORE_R, GORE_HALF), gore.timing(m).windup()));
        gore.onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, gore, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.6), 0.5);
            Moves.sound(m, SoundEvents.HOGLIN_ATTACK, 1F, 0.8F);
        });
        Move charge = Move.of("charge").range(5, 16).run(BISON_CHARGE_SPEED, 0, 0, CHARGE_HIT_R).cooldown(150).weight(3).timing(22, 24, 32).grade(HitGrade.HEAVY)
                .unparryable().sign(CRYSTAL_COLOR).noAim();
        charge.onStart((m, t) -> {
            float yaw = Area.yawOf(Moves.flat(m.position(), t.position()));
            m.setYRot(yaw);
            m.yBodyRot = yaw;
            self(m).show(Area.line(m.position(), yaw, charge.runLen(m), CHARGE_HIT_R), charge.timing(m).windup());
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 0.8F, 1.2F);
        }).onFire((m, t) -> m.setMoveVec(Vec3.directionFromRotation(0F, self(m).areas.get(0).yaw())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), BISON_CHARGE_SPEED);
                    m.setYRot((float) Math.toDegrees(Math.atan2(-m.moveVec().x, m.moveVec().z)));
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position(), CHARGE_HIT_R))
                        if (m.markOnce("hit" + e.getId())) Moves.hit(m, charge, e, Moves.atk(m, 1.7F), m.moveVec().scale(1.1), 0.35, ModEffects.STUN, 20);
                    boolean wall = m.horizontalCollision && k > 2;
                    if (wall || k == 23) {
                        // 止まった所で、背と角の結晶が弾ける
                        Moves.quake(m, charge, m.position(), SHATTER_R, Moves.atk(m, 1.0F), 0.6, 0.3, null, 0);
                        Moves.fx(m, MobFx.Kind.BURST, m.position().add(0, 1.0, 0), SHATTER_R, CRYSTAL_COLOR);
                        Moves.sound(m, SoundEvents.AMETHYST_BLOCK_BREAK, 1.2F, 0.7F);
                        m.setMoveVec(Vec3.ZERO);
                        if (wall) m.down();
                    }
                });
        Move bristle = Move.of("bristle").range(0, 6).cooldown(180).weight(1).timing(6, 50, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.8F);
        bristle.onStart((m, t) -> Moves.sound(m, SoundEvents.AMETHYST_BLOCK_CHIME, 1F, 0.7F))
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 0.8) && m.markOnce("spike")) Moves.hit(m, bristle, t, Moves.atk(m, 0.8F), Moves.flat(m.position(), t.position()).scale(0.6), 0.2);
                });
        return List.of(gore, charge, bristle);
    }
}
