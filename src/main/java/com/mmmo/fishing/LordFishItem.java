package com.mmmo.fishing;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 主の魚の品(釣り上げた主。実体 {@link LordFish} と同じ ID)。説明は池の名前と一言。 */
public class LordFishItem extends Item {

    /**
     * 漁師の掲示板の主の納品の報酬 = その地域の推奨レベルの上限のボス 1 体のヴェル × この倍率
     * (依頼者の選択 2026-12-14「漁師の掲示板に主の納品」。倍率 1 = ボス 1 体分は私の判断: リーフェ 560・ノクト 2160 ヴェル)。
     */
    public static final double REWARD_BOSSES = 1.0;

    private final String id;

    /** 主の魚 1 匹を漁師の掲示板に納めた時のヴェル(0 = 主の魚でない)。 */
    public static long rewardVel(String lordId) {
        LordFish.Kind k = LordFish.Kind.byId(lordId);
        if (k == null) return 0;
        int lv = com.mmmo.world.Regions.of(com.mmmo.world.Continent.Region.valueOf(k.region.toUpperCase(java.util.Locale.ROOT)).id).levelMax();
        return Math.round(com.mmmo.core.balance.Baseline.mobVel(com.mmmo.core.balance.Baseline.data(), com.mmmo.core.balance.MobRole.BOSS, lv) * REWARD_BOSSES);
    }

    public LordFishItem(Properties properties, String id) {
        super(properties);
        this.id = id;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        LordFish.Kind k = LordFish.Kind.byId(id);
        if (k != null) {
            for (com.mmmo.world.FishPonds.Pond p : com.mmmo.world.FishPonds.ALL)
                if (Fishing.key(p.region()).equals(k.region))
                    tooltip.add(Component.translatable("mmmo.lord_fish.where", Component.translatable("site.mmmo." + p.id())).withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable("item.mmmo." + id + ".desc").withStyle(ChatFormatting.GRAY));
    }
}
