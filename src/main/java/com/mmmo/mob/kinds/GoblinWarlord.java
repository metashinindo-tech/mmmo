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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * ゴブリンの戦頭(リーフェの精鋭 Lv7〜10。ゴブリンの尾根とゴブリンの地下砦。依頼者の決定 2026-11-14 案 A)。ゴブリンと同じ骨と動きを 1.45 倍にした体。
 * 技: 鉈の二連(重い。パリィ可)/ 手斧投げ / 大盾の構え(守りの構え。長い。打たれるとすぐ構える)/ 盾の打ち払い(跳び退きの動き。近くの相手を押し返してよろけさせる)。
 * 攻略の答え: 正面は大盾で 0.6 倍、背中は 1.5 倍。盾の構えは強攻撃で崩れる。
 * 予兆は赤いエリア(依頼者の決定 2026-11-15: 精鋭も新しいボスと同じに): 鉈の二連 = 前の扇(当たりも同じ形。溜めの間は向きを変えない)。
 * 手斧投げは飛び道具、盾の打ち払いは溜めが無い(跳び退きの動き)ので予兆なし。
 */
public class GoblinWarlord extends Goblin {
    /** 投げの間隔と選ばれやすさ(序盤は遠くからの攻撃を控えめに: 依頼者の指示 2026-11-17)。 */
    public static final int THROW_COOLDOWN = 200, THROW_WEIGHT = 1;


    public static final String ID = "goblin_warlord";
    public static final float FRONT_MULT = 0.6F, BACK_MULT = 1.5F;
    public static final double BACK_DOT = -0.3, FRONT_DOT = 0.5;
    /** 鉈の二連の赤いエリア(前の扇の半径と半分の角度)。 */
    public static final double SLASH_R = 3.6, SLASH_HALF = 60;
    /** 今の技の赤いエリア。 */
    private final List<Area> areas = new ArrayList<>();

    public GoblinWarlord(EntityType<? extends GoblinWarlord> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xC08060;
    }

    @Override
    public double preferredMin() {
        return 2.2;
    }

    @Override
    public double preferredMax() {
        return 4.0;
    }

    @Override
    protected float weakness(DamageSource source) {
        Entity a = source.getEntity();
        if (a == null) return 1F;
        Vec3 f = Vec3.directionFromRotation(0F, yBodyRot);
        Vec3 to = Moves.flat(position(), a.position());
        if (to == Vec3.ZERO) return 1F;
        double d = f.dot(to);
        return d <= BACK_DOT ? BACK_MULT : d >= FRONT_DOT ? FRONT_MULT : 1F;
    }

    @Override
    public void onMoveStart(Move move) {
        super.onMoveStart(move);
        areas.clear();
    }

    public List<Area> areas() {
        return areas;
    }

    @Override
    protected List<Move> buildMoves() {
        Move slash = Move.of("slash").range(0, 3.6).cooldown(50).weight(4).timing(14, 12, 12).grade(HitGrade.HEAVY).noAim();
        slash.onStart((m, t) -> {
            GoblinWarlord w = (GoblinWarlord) m;
            Area a = Area.fan(m.position(), m.getYRot(), SLASH_R, SLASH_HALF);
            w.areas.add(a);
            Telegraphs.show(m, a, slash.timing(m).windup());
            Moves.sound(m, SoundEvents.VINDICATOR_AMBIENT, 0.8F, 0.8F);
        })
                .active((m, t, k) -> {
                    if (k == 0 || k == 6) {
                        String key = k == 0 ? "a" : "b";
                        for (LivingEntity e : Moves.foesIn(m, ((GoblinWarlord) m).areas.get(0)))
                            if (m.markOnce(key + e.getId())) Moves.hit(m, slash, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.4), 0.1);
                        Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F, 0.7F);
                    }
                });
        Move toss = Move.of("throw").range(5, 13).cooldown(THROW_COOLDOWN).weight(THROW_WEIGHT)   // 投げは控えめに(依頼者の指示 2026-11-17: cd 100 → 200・重み 2 → 1)
                .timing(14, 2, 10).grade(HitGrade.HEAVY);
        toss.onFire((m, t) -> {
            Moves.shoot(m, HitGrade.HEAVY, 1.3F);
            Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 0.8F, 0.9F);
        });
        Move guard = Move.of("guard").range(0, 6).cooldown(100).weight(3).timing(2, 60, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getLastHurtByMob() == t && m.tickCount - m.getLastHurtByMobTimestamp() < GUARD_AFTER_HURT * 2);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.SHIELD_BLOCK, 0.9F, 0.8F));
        Move bash = Move.of("hop").range(0, 2.2).cooldown(80).weight(2).timing(0, 8, 4).grade(HitGrade.HEAVY);
        bash.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6, 60, e -> Moves.hit(m, bash, e, Moves.atk(m, 0.7F), Moves.facing(m).scale(1.0), 0.3, ModEffects.STUN, 10));
            Moves.fx(m, MobFx.Kind.DUST, m.position().add(Moves.facing(m).scale(1.5)), 1.2);
            Moves.sound(m, SoundEvents.SHIELD_BLOCK, 1F, 0.6F);
        });
        return List.of(slash, toss, guard, bash);
    }
}
