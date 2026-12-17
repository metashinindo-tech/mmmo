package com.mmmo.craft;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * 澱薬(依頼者の決定 2026-11-15: 薬と泥炭の町ニガヨモでしかできないこと = 調薬所)。飲むと DURATION の間、1 種の状態異常(毒・出血・スタン)が付かない。
 * ニガヨモの薬師ヨモギだけが煎じる(craft/Apothecary)。使うのはどこでもよい。薬の間隔(BrewItem.POTION_COOLDOWN)は普通の薬と同じ。
 */
public class WardBrewItem extends Item {

    /** 効く間(3 分)。私の判断の初期値。 */
    public static final int DURATION = 3600;

    private final Supplier<? extends Holder<MobEffect>> ward;
    private final String status;

    public WardBrewItem(Supplier<? extends Holder<MobEffect>> ward, String status, Item.Properties props) {
        super(props);
        this.ward = ward;
        this.status = status;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 24;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide && entity instanceof ServerPlayer p) {
            p.addEffect(new MobEffectInstance(ward.get(), DURATION, 0, false, false, true));
            p.getCooldowns().addCooldown(this, BrewItem.POTION_COOLDOWN);
            if (!p.getAbilities().instabuild) stack.shrink(1);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("mmmo.craft.ward", Component.translatable("effect.mmmo." + status), DURATION / 20 / 60).withStyle(ChatFormatting.YELLOW));
    }
}
