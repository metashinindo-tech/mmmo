package com.mmmo.mob.parts;

import com.mmmo.mob.MmmoMob;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * 体の部位の当たり判定(頭・首・胴・尾など)。本体の箱からはみ出す長い体のボスに付ける(理論書 7.4)。
 * 受けた傷は本体へ回し、本体はどの部位に当たったかで倍率を変える(MmmoMob.hurtFromPart)。保存しない。位置は本体が毎 tick 動かす。
 */
public class MobPart extends PartEntity<MmmoMob> {

    private final String partId;
    private final EntityDimensions size;

    public MobPart(MmmoMob parent, PartTable.Spec spec) {
        super(parent);
        this.partId = spec.id();
        this.size = EntityDimensions.scalable(spec.width(), spec.height());
        refreshDimensions();
    }

    public String partId() {
        return partId;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public ItemStack getPickResult() {
        return getParent().getPickResult();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !isInvulnerableTo(source) && getParent().hurtFromPart(this, source, amount);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || getParent() == entity;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
