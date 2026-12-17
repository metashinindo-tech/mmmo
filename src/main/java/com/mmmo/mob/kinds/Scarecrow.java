package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.status.Statuses;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 歩く案山子(リーフェ平原の麦畑 Lv2〜6。依頼者の決定 2026-11-14 案 A)。ゴブリンと同じ骨と歩き。
 * 技: 鎌の二連(パリィ可)/ 燃える種(南瓜の種を投げる。燃焼)/ 跳び退き。盾が無いので守りの構えはしない。
 * 攻略の答え: 藁の体は火に弱い(火の傷 1.5 倍)。鎌の二連の後の隙。
 */
public class Scarecrow extends Goblin {
    /** 投げの間隔と選ばれやすさ(序盤は遠くからの攻撃を控えめに: 依頼者の指示 2026-11-17)。 */
    public static final int THROW_COOLDOWN = 180, THROW_WEIGHT = 1;


    public static final String ID = "scarecrow";
    /** 火から受ける傷の倍率。 */
    public static final float FIRE_MULT = 1.5F;
    /** 燃える種の燃焼の長さ(tick)。 */
    public static final int SEED_BURN = 60;

    public Scarecrow(EntityType<? extends Scarecrow> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xE8C060;
    }

    @Override
    public double preferredMax() {
        return 3.8;
    }

    @Override
    protected float weakness(DamageSource source) {
        return source.is(DamageTypeTags.IS_FIRE) ? FIRE_MULT : 1F;
    }

    @Override
    protected List<Move> buildMoves() {
        Move slash = Move.of("slash").range(0, 3.2).cooldown(44).weight(4).timing(12, 12, 10).grade(HitGrade.LIGHT);
        slash.active((m, t, k) -> {
            if (k == 0 || k == 6) {
                String key = k == 0 ? "a" : "b";
                Moves.cone(m, Moves.facing(m), 3.2, 70, e -> {
                    if (m.markOnce(key + e.getId())) Moves.hit(m, slash, e, Moves.atk(m, 0.9F), Moves.facing(m).scale(0.3), 0.05);
                });
                Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 0.9F);
            }
        });
        Move toss = Move.of("throw").range(4, 11).cooldown(THROW_COOLDOWN).weight(THROW_WEIGHT)   // 投げは控えめに(依頼者の指示 2026-11-17: cd 90 → 180・重み 3 → 1)
                .timing(14, 2, 10).grade(HitGrade.LIGHT);
        toss.onFire((m, t) -> {
            MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 0.9F);
            if (b != null) b.setOnHit(e -> Statuses.apply(e, ModEffects.BURN, SEED_BURN));
            Moves.sound(m, SoundEvents.FIRECHARGE_USE, 0.5F, 1.4F);
        });
        Move hop = Move.of("hop").range(0, 1.6).cooldown(60).weight(2).timing(0, 8, 4);
        hop.onFire((m, t) -> {
            Vec3 away = Moves.flat(t.position(), m.position());
            m.setDeltaMovement(away.x * 0.6, 0.35, away.z * 0.6);
            m.hasImpulse = true;
        });
        return List.of(slash, toss, hop);
    }
}
