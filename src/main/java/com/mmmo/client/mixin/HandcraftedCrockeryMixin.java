package com.mmmo.client.mixin;

import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Handcrafted(E12 家具)の食器の不具合をふさぐ(2026-11-26 の総点検): 食器に何も載っていない時、書く側は「item」を書かないのに、
 * 読む側はいつも ItemStack.parse で読み、空の物を読んだエラーをログに出す(町の建物の空の皿・杯を読み込むたび)。
 * 空なら parse を呼ばずに空のアイテムとして読む(結果は今までと同じ)。Handcrafted が無い・形が違う時は何もしない(require = 0)。
 */
@Pseudo
@Mixin(targets = "earth.terrarium.handcrafted.common.blocks.crockery.CrockeryBlockEntity", remap = false)
public class HandcraftedCrockeryMixin {

    @Redirect(method = "loadAdditional", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;parse(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/Tag;)Ljava/util/Optional;"),
            require = 0)
    private Optional<ItemStack> mmmo$parseEmpty(HolderLookup.Provider registries, Tag tag) {
        if (tag instanceof CompoundTag c && c.isEmpty()) return Optional.of(ItemStack.EMPTY);
        return ItemStack.parse(registries, tag);
    }
}
