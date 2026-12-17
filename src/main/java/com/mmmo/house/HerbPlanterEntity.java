package com.mmmo.house;

import com.mmmo.core.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 植木鉢の中身(植えた種 = 採集ポイントの名前、採れる時刻 = ゲームの時刻)。 */
public class HerbPlanterEntity extends BlockEntity {

    private String seed = "";
    private long readyAt;

    public HerbPlanterEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.HERB_PLANTER_ENTITY.get(), pos, state);
    }

    public String seed() {
        return seed;
    }

    public long readyAt() {
        return readyAt;
    }

    public void set(String seed, long readyAt) {
        this.seed = seed;
        this.readyAt = readyAt;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putString("seed", seed);
        tag.putLong("ready_at", readyAt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        seed = tag.getString("seed");
        readyAt = tag.getLong("ready_at");
    }
}
