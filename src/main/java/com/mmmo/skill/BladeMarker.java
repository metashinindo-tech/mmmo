package com.mmmo.skill;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 地面や壁に落ちている投刃士の刃(依頼者の指示 2026-11-27)。見た目だけで、当たり判定も重さも無い。保存しない(登録で noSave)。
 * 向き = 飛んできた向き(yRot・xRot)。描くのは client/fx/BladeMarkerRenderer(敵に刺さった刃 client/fx/StuckBlades と同じ短剣)。
 * 消すのは skill/ThrownBlades。消し忘れても MAX_LIFE で自分から消える。
 */
public class BladeMarker extends Entity {

    /** 消し忘れの保険(地面の刃が残る時間より少し長く)。 */
    public static final int MAX_LIFE = ThrownBlades.GROUND_TICKS * 2 + 40;   // 入れ替えの専用強化で延びる分(2026-12-08)

    public BladeMarker(EntityType<? extends BladeMarker> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount > MAX_LIFE) discard();
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
