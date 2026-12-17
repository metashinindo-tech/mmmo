package com.mmmo.world;

import com.mmmo.core.registry.ModItems;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 朽ち舟の小舟(依頼者の決定 2026-11-15: 渡し場の町ミオクリでしかできないこと = 舟大工)。舟の木片で継いだ小舟。
 * ノクト湿地の水の上では、漕ぐ力が EXTRA だけ強い(バニラの舟の前へ漕ぐ力 0.04 に足す = 1.5 倍)。ほかの地域ではバニラの舟と同じ。
 * 漕ぐのは乗っている人の側(バニラの舟と同じく、操る人の手元で動きを決める)。
 */
public class NoctSkiff extends Boat {

    /** ノクトで足す漕ぐ力(1 tick あたり)。 */
    public static final double EXTRA = 0.02;

    private boolean rowing;

    public NoctSkiff(EntityType<? extends NoctSkiff> type, Level level) {
        super(type, level);
        setVariant(Boat.Type.DARK_OAK);
    }

    @Override
    public void setInput(boolean left, boolean right, boolean up, boolean down) {
        super.setInput(left, right, up, down);
        rowing = up && !down;
    }

    /** ノクトの水の上か。 */
    public boolean onNoctWater() {
        return level().getFluidState(blockPosition()).is(FluidTags.WATER) || level().getFluidState(blockPosition().below()).is(FluidTags.WATER);
    }

    /** ノクトの水の上で前へ漕いでいる時に、足す力。 */
    public Vec3 boost() {
        return boost(getX(), getZ(), getYRot(), rowing, onNoctWater());
    }

    /** 足す力(純関数): ノクトの中・水の上・前へ漕いでいる時だけ、向きへ EXTRA。 */
    public static Vec3 boost(double x, double z, float yaw, boolean rowing, boolean water) {
        if (!rowing || !water || Continent.regionAt(x, z) != Continent.Region.NOCTE) return Vec3.ZERO;
        return Vec3.directionFromRotation(0F, yaw).scale(EXTRA);
    }

    @Override
    public void tick() {
        super.tick();
        if (isControlledByLocalInstance()) {
            Vec3 b = boost();
            if (b != Vec3.ZERO) setDeltaMovement(getDeltaMovement().add(b));
        }
    }

    @Override
    public Item getDropItem() {
        return ModItems.NOCT_SKIFF.get();
    }
}
