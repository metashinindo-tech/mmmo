package com.mmmo.house;

import com.mmmo.core.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 組み替え台の中身(3 組 × SET_SIZE)。 */
public class LoadoutStandEntity extends BlockEntity {

    private final NonNullList<ItemStack> items = NonNullList.withSize(Loadouts.SETS * Loadouts.SET_SIZE, ItemStack.EMPTY);

    public LoadoutStandEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.LOADOUT_STAND_ENTITY.get(), pos, state);
    }

    public List<ItemStack> set(int s) {
        return new ArrayList<>(items.subList(s * Loadouts.SET_SIZE, (s + 1) * Loadouts.SET_SIZE));
    }

    void put(int s, List<ItemStack> stacks) {
        for (int k = 0; k < Loadouts.SET_SIZE; k++) items.set(s * Loadouts.SET_SIZE + k, k < stacks.size() ? stacks.get(k) : ItemStack.EMPTY);
        setChanged();
    }

    public NonNullList<ItemStack> all() {
        return items;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        ContainerHelper.saveAllItems(tag, items, true, reg);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        for (int i = 0; i < items.size(); i++) items.set(i, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, reg);
    }
}
