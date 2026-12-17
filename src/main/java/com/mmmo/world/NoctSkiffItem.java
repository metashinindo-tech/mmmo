package com.mmmo.world;

import com.mmmo.core.registry.ModEntityTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** 朽ち舟の小舟(持ち物)。水の上を見て使うと、そこに小舟を浮かべる(バニラの舟の置き方と同じ。水の上だけ)。 */
public class NoctSkiffItem extends Item {

    public NoctSkiffItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(Fluids.WATER)) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) {
            NoctSkiff skiff = new NoctSkiff(ModEntityTypes.NOCT_SKIFF.get(), level);
            skiff.moveTo(hit.getLocation().x, hit.getBlockPos().getY() + 1.0, hit.getLocation().z, player.getYRot(), 0F);
            if (!level.noCollision(skiff, skiff.getBoundingBox())) return InteractionResultHolder.fail(stack);
            level.addFreshEntity(skiff);
            stack.consume(1, player);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
