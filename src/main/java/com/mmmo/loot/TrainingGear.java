package com.mmmo.loot;

import com.mmmo.core.balance.GearSlot;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * 修練の装身具(経験値が上がる専用装備。依頼者の指示 2026-12-01「経験値上がる専用装備作成して」。決定: 生産で作る・指輪・首飾り・腕輪で各 +15%・経験値だけ)。
 * 着けると敵を倒した経験値が XP 上がる(装備の行 XP_BONUS に足す。3 つで +45%)。体力・マナ・ほかの行・主の数値は無い(稼ぎと強さを選ぶ)。
 * レベルの要求は無い(Lv1 から着けられる)。宝飾の生産台で作る(レシピ jewel_training_*。tools/gen_training_gear.py)。耐久は減らない(性能も変わらない)。
 */
public final class TrainingGear {

    /** 1 つの経験値の上がり幅。 */
    public static final double XP = 0.15;

    private TrainingGear() {}

    public static boolean is(ItemStack s) {
        return s.getItem() instanceof Accessory;
    }

    /** 修練の装身具のアイテム。 */
    public static class Accessory extends AccessoryItem {
        public Accessory(GearSlot slot, Properties properties) {
            super(slot, properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, ctx, lines, flag);
            lines.add(Component.translatable("mmmo.training_gear.xp", Math.round(XP * 100)).withStyle(ChatFormatting.AQUA));
            lines.add(Component.translatable("mmmo.training_gear.only").withStyle(ChatFormatting.GRAY));
        }

        @Override
        public boolean isBarVisible(ItemStack stack) {
            return false;
        }
    }
}
