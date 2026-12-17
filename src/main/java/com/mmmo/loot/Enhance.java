package com.mmmo.loot;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 装備強化は無くした(依頼者の指示 2026-11-21)。残っているのは、強化石が落ちるかと、武器と防具 4 部位かの判定(ジェムの枠で使う)だけ。
 * 前の説明: 装備強化(P2c)。強化石とヴェルで強化値を上げる。成功で +1、失敗で -1(0 より下がらない)、失敗のたびに次の成功率が上がり、成功で戻る。
 * 対象は武器と防具 4 部位(カードを付けられる 5 つ)。強化値が下がってカードの枠が閉じると、付いていたカードは消える。強化値は性能を変えない(依頼者の決定 2026-11-12: 一旦、カードの枠が開くだけ)。
 * 数値は基準表の enhance。場所は鍛冶場(Shops)。
 */
public final class Enhance {

    public enum Result { SUCCESS, FAIL, MAXED, NOT_GEAR, NO_STONE, POOR }

    private Enhance() {}

    /** 敵 1体が強化石を落とすか(factor = 格下狩りの倍率)。 */
    public static boolean stoneDrops(BaselineData d, MobRole role, double factor, RandomSource rnd) {
        return rnd.nextDouble() < d.enhance().stoneDropOf(role) * factor;
    }

    /** 強化できる物か(武器と防具 4 部位。デザリアの武器は除く)。 */
    public static boolean can(ItemStack stack) {
        if (Gear.unidentified(stack)) return false;   // デザリアが宿っている装備も強化できる(2026-11-19)
        GearSlot slot = Gear.slotOf(stack);
        return slot == GearSlot.WEAPON || slot == GearSlot.HEAD || slot == GearSlot.CHEST || slot == GearSlot.LEGS || slot == GearSlot.FEET;
    }
}
