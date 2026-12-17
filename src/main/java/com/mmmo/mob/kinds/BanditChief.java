package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 盗賊頭(カルム荒野の精鋭 Lv25〜30)。器の欠片と古い硬貨を縫い付けた鎧、大きな曲刀。胸の大きな欠片の周りに光るひびが広がる。
 * 技: 切り付け(パリィ可)/ 叩き割り(パリィ不可。前に印。溜めが長い)/ 守りの構え(打たれた直後)/ 呼び子(盗賊を 2 人。近くの盗賊が少ない時だけ)。
 * 攻略の答え: 守りの構えはスキルで崩す。叩き割りは横へ避けて、振り下ろした後の隙に打つ。呼ばれた盗賊は報酬を出さない。
 */
public class BanditChief extends MmmoMob {

    public static final String ID = "bandit_chief";
    /** 叩き割りの前への距離と半径。 */
    public static final double CLEAVE_AHEAD = 2.4, CLEAVE_R = 2.0;
    /** 呼ぶ数と、近くの盗賊がこの数以上なら呼ばない。子のレベルは自分 − 3。 */
    public static final int CALL = 2, CALL_MAX = 3, CALL_LEVEL_DROP = 3;
    public static final double CALL_RANGE = 16;
    public static final int GUARD_AFTER_HURT = 40;
    public static final int GOLD_COLOR = 0xFFC860;

    public BanditChief(EntityType<? extends BanditChief> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xFFC860;
    }

    @Override
    public double preferredMax() {
        return 3.0;
    }

    public int banditsNearby() {
        return level().getEntitiesOfClass(Bandit.class, getBoundingBox().inflate(CALL_RANGE), LivingEntity::isAlive).size();
    }

    @Override
    protected List<Move> buildMoves() {
        Move slash = Move.of("slash").range(0, 3.4).cooldown(36).weight(4).timing(12, 4, 12).grade(HitGrade.HEAVY);
        slash.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.4, 70, e -> Moves.hit(m, slash, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.5), 0.1));
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.8F);
        });
        Move cleave = Move.of("cleave").range(0, 4.0).cooldown(120).weight(3).timing(24, 4, 24).grade(HitGrade.HEAVY)
                .unparryable().markerSelf(CLEAVE_AHEAD + CLEAVE_R).sign(GOLD_COLOR);
        cleave.onFire((m, t) -> {
            Vec3 at = m.position().add(Moves.facing(m).scale(CLEAVE_AHEAD));
            Moves.quake(m, cleave, at, CLEAVE_R, Moves.atk(m, 1.9F), 0.5, 0.4, null, 0);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, at, CLEAVE_R + 0.5, GOLD_COLOR);
            Moves.sound(m, SoundEvents.ANVIL_LAND, 0.8F, 0.6F);
        });
        Move guard = Move.of("guard").range(0, 5).cooldown(140).weight(2).timing(4, 40, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getLastHurtByMob() == t && m.tickCount - m.getLastHurtByMobTimestamp() < GUARD_AFTER_HURT);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.SHIELD_BLOCK, 1F, 0.8F));
        Move whistle = Move.of("whistle").range(0, 14).cooldown(400).weight(2).timing(12, 20, 8)
                .when((m, t) -> ((BanditChief) m).banditsNearby() < CALL_MAX);
        whistle.onStart((m, t) -> Moves.sound(m, SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.2F, 1.6F))
                .active((m, t, k) -> {
                    if (k == 8) for (int i = 0; i < CALL; i++) ((BanditChief) m).call(t, i);
                });
        return List.of(slash, cleave, guard, whistle);
    }

    /** 盗賊を 1 人、後ろの横に出す。呼ばれた盗賊は報酬を出さない。 */
    private void call(LivingEntity t, int i) {
        if (!(level() instanceof ServerLevel sl)) return;
        Bandit b = ModEntityTypes.BANDIT.get().create(sl);
        if (b == null) return;
        Vec3 back = Moves.facing(this).scale(-2.0).add(Moves.facing(this).yRot((float) Math.PI / 2).scale(i == 0 ? 1.6 : -1.6));
        b.moveTo(getX() + back.x, getY(), getZ() + back.z, getYRot(), 0F);
        b.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
        b.setMobLevel(Math.max(1, mobLevel() - CALL_LEVEL_DROP));
        b.setPartySize(partySize());
        b.setSummoned(true);
        if (t != null && t.isAlive()) b.setTarget(t);
        sl.addFreshEntity(b);
        Moves.fx(this, MobFx.Kind.DUST, b.position(), 1.0, 0xD8BC84);
    }
}
