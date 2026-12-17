package com.mmmo.craft;

import com.mmmo.core.registry.ModDataComponents;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * 作った薬と料理(P4)。中身(BrewData)の効き目が出る(Brews.apply)。空腹の仕組みは止めてあるので、いつでも使える。薬は 10 秒に 1 本。
 * 薬は右クリックで投げ、割れると投げた本人だけに効く(ThrownBrew。依頼者の指示 2026-11-17: ダンまちの MOD と同じ方式)。料理は食べる。
 */
public class BrewItem extends Item {

    /** 薬を飲んだ後に次を飲めるまで(tick)。私の判断の初期値。 */
    public static final int POTION_COOLDOWN = 200;

    private final RecipeDef.Kind kind;

    public BrewItem(RecipeDef.Kind kind, Item.Properties props) {
        super(props);
        this.kind = kind;
    }

    public RecipeDef.Kind kind() {
        return kind;
    }

    public static BrewData data(ItemStack stack) {
        BrewData d = stack.get(ModDataComponents.BREW.get());
        return d == null ? BrewData.EMPTY : d;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return kind == RecipeDef.Kind.MEAL ? 32 : 24;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return kind == RecipeDef.Kind.MEAL ? UseAnim.EAT : UseAnim.DRINK;
    }

    /** 薬を投げる速さ(danmati と同じ)。 */
    public static final float THROW_SPEED = 0.6F;

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!kind.potion()) return ItemUtils.startUsingInstantly(level, player, hand);
        ItemStack stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.SPLASH_POTION_THROW, net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 0.6F);
        if (!level.isClientSide) {
            ThrownBrew t = new ThrownBrew(level, player, stack);
            t.shootFromRotation(player, player.getXRot(), player.getYRot(), -10.0F, THROW_SPEED, 1.0F);
            level.addFreshEntity(t);
        }
        player.getCooldowns().addCooldown(this, POTION_COOLDOWN);
        stack.consume(1, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide && entity instanceof ServerPlayer p) {
            // 料理: 前の料理の効き目を外し、栄養を記録してから効かせる(同時に 1 つだけ)
            if (kind == RecipeDef.Kind.MEAL) Meals.eat(p, stack, data(stack));
            Brews.apply(p, kind, data(stack));
            if (kind.potion()) p.getCooldowns().addCooldown(this, POTION_COOLDOWN);
            if (!p.getAbilities().instabuild) stack.shrink(1);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        BrewData d = data(stack);
        if (d.level() > BrewData.NO_LEVEL) lines.add(Component.translatable("mmmo.craft.brew.level", d.level(), Math.round(d.quality() * 100)).withStyle(ChatFormatting.GRAY));   // 買える薬はレベル無し(2026-11-27)
        Integer grade = stack.get(com.mmmo.core.registry.ModDataComponents.FORGE_GRADE.get());
        if (grade != null) lines.add(Component.translatable("mmmo.forge.grade_line", Component.translatable(com.mmmo.craft.forge.Forging.gradeKey(grade))).withStyle(ChatFormatting.GOLD));   // 料理のミニゲームの出来(2026-12-12)
        switch (kind) {
            case HEAL -> lines.add(Component.translatable("mmmo.craft.brew.heal", Math.round(d.power() * 100)).withStyle(ChatFormatting.GREEN));
            case MANA -> lines.add(Component.translatable("mmmo.craft.brew.mana", Math.round(d.power() * 100)).withStyle(ChatFormatting.AQUA));
            case CURE -> lines.add(Component.translatable("mmmo.craft.brew.cure").withStyle(ChatFormatting.YELLOW));
            case ELIXIR -> lines.add(Component.translatable("mmmo.craft.brew.elixir").withStyle(ChatFormatting.GOLD));
            default -> {
            }
        }
        if (kind.potion()) lines.add(Component.translatable("mmmo.craft.brew.throw").withStyle(ChatFormatting.DARK_GRAY));
        for (BrewData.Boon b : d.boons())
            lines.add(Component.translatable(b.stat().nameKey(), b.pct()).withStyle(ChatFormatting.BLUE));
        if (!d.boons().isEmpty()) lines.add(Component.translatable("mmmo.craft.brew.duration", d.duration() / 20 / 60, d.duration() / 20 % 60).withStyle(ChatFormatting.DARK_GRAY));
    }
}
