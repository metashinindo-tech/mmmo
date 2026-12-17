package com.mmmo.casino;

import com.mmmo.core.registry.ModEffects;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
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
 * カジノ限定の薬(依頼者の決定 2026-11-21: 経験値と落とし物を別々の薬に)。飲むと Casino.TONIC_TICKS の間、状態効果が付く。
 * 知恵の秘薬 = 倒した敵の経験値 × Casino.WISDOM_SCALE、幸運の秘薬 = 倒した敵が装備を落とす確率 × Casino.FORTUNE_SCALE(mob/MmmoMob の報酬)。
 * 祝祭の秘薬 = ワールドの全員の倒した敵の経験値 × Casino.FEST_SCALE(2026-12-02。経験値の催しの代わり。casino/FestTonic)。
 * 効果は死ぬと消える(バニラの状態効果と同じ)。
 */
public class BoostTonicItem extends Item {

    public static final int DRINK_TICKS = 24;

    private final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect;
    private final double scale;

    public BoostTonicItem(Properties props, boolean wisdom) {
        this(props, wisdom ? ModEffects.CASINO_WISDOM : ModEffects.CASINO_FORTUNE, wisdom ? Casino.WISDOM_SCALE : Casino.FORTUNE_SCALE);
    }

    /** 状態効果と倍率を指定する(祝祭の秘薬。2026-12-02)。 */
    public BoostTonicItem(Properties props, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, double scale) {
        super(props);
        this.effect = effect;
        this.scale = scale;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return DRINK_TICKS;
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
            if (effect.is(ModEffects.CASINO_FEST)) FestTonic.drink(p);   // 祝祭の秘薬はワールドの全員に効く(2026-12-02)
            else p.addEffect(new MobEffectInstance(effect, Casino.TONIC_TICKS, 0, false, false, true));
            if (!p.getAbilities().instabuild) stack.shrink(1);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        // 2 行に分ける(吹き出しは空白で折るので、長い 1 行だと数字だけが行に残る)
        tooltip.add(Component.translatable("mmmo.casino.tonic.time", Casino.TONIC_TICKS / 1200).withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable(getDescriptionId() + ".desc", String.valueOf(Math.round(scale * 100))).withStyle(ChatFormatting.DARK_GRAY));
    }
}
