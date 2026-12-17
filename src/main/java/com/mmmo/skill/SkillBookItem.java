package com.mmmo.skill;

import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.playerclass.Progression;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * スキルブック(P2b)。使うと、中のスキル(データコンポーネント mmmo:skill_book = data/mmmo/rpg/skills/ の名前)を覚えて 1冊なくなる。
 * 覚えたスキルは枠の後ろ(固有スキルの次)へ入る(playerclass/JobDef.skills)。基礎アイテムは 1 種類で、スキルごとにアイテムを増やさない。
 */
public class SkillBookItem extends Item {

    public SkillBookItem(Properties properties) {
        super(properties);
    }

    /** skillId を覚えられる本。 */
    public static ItemStack of(String skillId) {
        ItemStack stack = new ItemStack(ModItems.SKILL_BOOK.get());
        stack.set(ModDataComponents.SKILL_BOOK.get(), skillId);
        return stack;
    }

    /** 本の中のスキル(空 = 白紙)。 */
    public static String skillOf(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.SKILL_BOOK.get(), "");
    }

    @Override
    public Component getName(ItemStack stack) {
        String skill = skillOf(stack);
        return skill.isEmpty() ? super.getName(stack) : Component.translatable("item.mmmo.skill_book.named", Component.translatable(SkillDef.nameKey(skill)));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String skill = skillOf(stack);
        if (!skill.isEmpty()) tooltip.add(Component.translatable(SkillDef.descKey(skill)).withStyle(ChatFormatting.GRAY));
        // 上級職だけが読める本(2026-11-25)
        String job = SkillOwners.JOB_ONLY.get(skill);
        if (job != null) tooltip.add(Component.translatable("item.mmmo.skill_book.job_only", Component.translatable("job.mmmo." + job)).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.mmmo.skill_book.desc").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            Progression.Learn r = Progression.learn(sp, skillOf(stack));
            sp.displayClientMessage(Component.translatable("mmmo.skill_book." + r.name().toLowerCase(java.util.Locale.ROOT), Component.translatable(SkillDef.nameKey(skillOf(stack)))), true);
            if (r != Progression.Learn.OK) return InteractionResultHolder.fail(stack);
            stack.consume(1, sp);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
