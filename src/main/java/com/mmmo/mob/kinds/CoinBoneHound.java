package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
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

/**
 * 硬貨骨の猟犬(灰都の雑魚 Lv54〜58。群れで出る。2026-11-29)。死者の渡し賃を集め続ける猟犬の骨。背骨は溶けた硬貨の鎖、眼窩に硬貨。
 * 群れ: 仲間が打たれると、近くの猟犬が全部向かう。
 * 技: 噛みつき(パリィ可)/ 回り込んで跳びかかり(パリィ不可。相手の足元に印)/ 硬貨撒き(吠えて胸の溶けた硬貨の欠片を周りへ撒く。パリィ不可)。
 * 攻略の答え: 囲まれる前に下がって一匹ずつ。硬貨撒きは吠える構えを見て離れる。数値は私の判断の初期値。
 */
public class CoinBoneHound extends MmmoMob {

    public static final String ID = "coin_bone_hound";
    /** 大きさの倍率(tools/gen_mobs.py の COIN_HOUND_K と同じ)。 */
    public static final double K = 1.4;
    public static final double PACK_RANGE = 16, BITE_R = 2.4 * K, SHARD_R = 3.2 * K;

    public CoinBoneHound(EntityType<? extends CoinBoneHound> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xF0C060;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public double preferredMin() {
        return 2.0 * K;
    }

    @Override
    public double preferredMax() {
        return 5.0 * K;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean ok = super.hurt(source, amount);
        if (ok && !level().isClientSide && source.getEntity() instanceof LivingEntity by && by != this) {
            for (CoinBoneHound w : level().getEntitiesOfClass(CoinBoneHound.class, getBoundingBox().inflate(PACK_RANGE), w -> w != this && w.isAlive()))
                if (w.getTarget() == null) w.setTarget(by);
        }
        return ok;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(26).weight(4).timing(7, 3, 6).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), BITE_R, 50, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1));
            Moves.sound(m, SoundEvents.SKELETON_HURT, 0.8F, 0.7F);
        });
        Move lunge = Move.of("lunge").range(3 * K, 8 * K).cooldown(80).weight(3).timing(12, 6, 12).grade(HitGrade.HEAVY)
                .unparryable().marker(1.3 * K, true).sign(0xF0C060);
        lunge.onStart((m, t) -> Moves.sound(m, SoundEvents.WOLF_GROWL, 1F, 0.6F))
                .onFire((m, t) -> {
                    // 横へ回り込んでから跳ぶ(相手の向きの横へずらした所を狙う)
                    var side = Moves.flat(m.position(), t.position()).yRot((float) Math.PI / 2).scale(m.getRandom().nextBoolean() ? 1.2 * K : -1.2 * K);
                    Moves.leapAt(m, t.position().add(side), Math.min(1.1, m.distanceTo(t) / (5.0 * K)), 0.35);
                })
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 0.5 * K) && m.markOnce("hit")) Moves.hit(m, lunge, t, Moves.atk(m, 1.4F), Moves.facing(m).scale(0.6), 0.2);
                });
        Move howl = Move.of("howl").range(0, SHARD_R).cooldown(140).weight(2).timing(10, 12, 8).grade(HitGrade.LIGHT).unparryable().sign(0xF0C060).noAim();
        howl.onStart((m, t) -> Moves.sound(m, SoundEvents.WOLF_HOWL, 0.9F, 0.6F))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foes(m, m.position(), SHARD_R))
                        Moves.hit(m, howl, e, Moves.atk(m, 0.9F), Moves.flat(m.position(), e.position()).scale(0.5), 0.2);
                    Moves.fx(m, MobFx.Kind.COIN_BURST, m.position().add(0, 0.8, 0), SHARD_R, 0xF0C060);
                    Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.2F, 1.2F);
                });
        return List.of(bite, lunge, howl);
    }
}
