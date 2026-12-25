package com.mmmo.client.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 枠の置き場所を変える(持ち物の画面 client/ui/menu/InventoryBookScreen。閉じる時に戻す)。 */
@Mixin(Slot.class)
public interface SlotPlaceAccessor {

    @Mutable
    @Accessor("x")
    void mmmo$setX(int x);

    @Mutable
    @Accessor("y")
    void mmmo$setY(int y);
}
