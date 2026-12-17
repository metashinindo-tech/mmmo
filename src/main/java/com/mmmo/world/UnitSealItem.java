package com.mmmo.world;

import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

/**
 * 傭兵の札(攻城戦のユニット。world/SiegeUnits)。砦の画面で雇うともらえ、攻城戦の間に地面へ使うとその敵がユニットとして出る。
 * 基礎アイテムは 1 種類で、敵の名前はデータ部品 mmmo:unit に持つ。
 */
public class UnitSealItem extends Item {

    public UnitSealItem(Properties properties) {
        super(properties);
    }

    /** その敵(data/mmmo/rpg/mobs の名前)の札。 */
    public static ItemStack of(String mob) {
        ItemStack stack = new ItemStack(ModItems.UNIT_SEAL.get());
        stack.set(ModDataComponents.UNIT.get(), mob);
        return stack;
    }

    /** 札の中の敵(空 = 白紙)。 */
    public static String mobOf(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.UNIT.get(), "");
    }

    @Override
    public Component getName(ItemStack stack) {
        String mob = mobOf(stack);
        return mob.isEmpty() ? super.getName(stack) : Component.translatable("item.mmmo.unit_seal.named", SiegeUnits.name(mob));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String mob = mobOf(stack);
        if (!mob.isEmpty()) {   // 役割(world/SiegeRoles。クライアントは既定の割り振りで出す)
            String role = SiegeRoles.of(mob).id();
            tooltip.add(Component.translatable("item.mmmo.unit_seal.role", Component.translatable("mmmo.siege_role." + role)).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("mmmo.siege_role." + role + ".desc").withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("item.mmmo.unit_seal.desc").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        String mob = mobOf(context.getItemInHand());
        if (mob.isEmpty()) return InteractionResult.PASS;
        if (!(context.getPlayer() instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        SiegeUnits.Result r = SiegeUnits.place(p, mob, context.getClickedPos().relative(context.getClickedFace()));
        if (r != SiegeUnits.Result.OK) return InteractionResult.FAIL;
        if (!p.isCreative()) context.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
