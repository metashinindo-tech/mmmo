package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 泥炭の屍人(ノクト湿地 Lv47〜49)。泥炭に漬かって朽ちなかった死者。願い「不屈」の裏返し = 死ねない。体力が尽きても 1 度だけ起き上がる。
 * 技: 殴り(パリィ可)/ 叩きつけ(溜めの構え。前の扇に重い一撃)。
 * 3 つ目の技(2026-12-24): bog = しばらく残る溜まり(離れて戦う)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 1 度目に倒れたら、起き上がる前の隙に畳みかけず、2 度目に備える。叩きつけは横へ避ける。
 */
public class PeatWalker extends MmmoMob {

    public static final String ID = "peat_walker";
    public static final int PEAT_COLOR = 0x5A4630;
    /** 起き上がった時の体力の割合。 */
    public static final float RISE_RATIO = 0.4F;
    private boolean risen;

    public PeatWalker(EntityType<? extends PeatWalker> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.FLESH;
    }

    @Override
    public int hitColor() {
        return 0x7A6244;
    }

    @Override
    public double preferredMax() {
        return 2.8;
    }

    public boolean risen() {
        return risen;
    }

    /** 体力が尽きる一撃は、1 度だけ受け流して起き上がる(倒れて起き上がる動き = ダウン)。 */
    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!level().isClientSide && !risen && !isInvulnerableTo(source) && getHealth() - amount <= 0F) {
            risen = true;
            setHealth(Math.max(1F, getMaxHealth() * RISE_RATIO));
            down();
            Moves.fx(this, MobFx.Kind.APPEAR, position().add(0, 1.0, 0), 2.0, PEAT_COLOR);
            Moves.sound(this, SoundEvents.ZOMBIE_VILLAGER_CONVERTED, 1.4F, 0.6F);
            return true;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Risen", risen);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        risen = tag.getBoolean("Risen");
    }

    @Override
    protected List<Move> buildMoves() {
        Move punch = Move.of("punch").range(0, 2.8).cooldown(40).weight(4).timing(12, 5, 12).grade(HitGrade.LIGHT);
        punch.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.8, 55, e -> Moves.hit(m, punch, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.4), 0.05));
            Moves.sound(m, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.9F, 0.6F);
        });
        Move slam = Move.of("slam").range(0, 3.4).cooldown(100).weight(3).timing(22, 5, 22).grade(HitGrade.HEAVY).unparryable().stance(Stance.ATTACK).sign(PEAT_COLOR);
        slam.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.4, 60, e -> Moves.hit(m, slam, e, Moves.atk(m, 1.9F), Moves.facing(m).scale(0.8), 0.3));
            Moves.sound(m, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.9F, 0.5F);
        });
        return List.of(punch, slam,
                com.mmmo.mob.ai.ThirdMoves.puddle("bog", 2, 8, 2.4, 100, 0.25F, 18, 20, 170, PEAT_COLOR, net.minecraft.world.level.block.Blocks.SOUL_SOIL, com.mmmo.mob.fx.MobFx.Kind.SLIME, net.minecraft.sounds.SoundEvents.MUD_BREAK, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40));
    }
}
