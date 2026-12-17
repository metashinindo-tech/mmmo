package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.Crafting;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.Gear;
import com.mmmo.loot.TrainingGear;
import com.mmmo.casino.Casino;
import com.mmmo.casino.FestTonic;
import com.mmmo.core.registry.ModEffects;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * レベルを上がりやすく(依頼者の決定 2026-12-01): 1 レベルに要る雑魚の数 12 + 2×レベル、祝祭の秘薬(経験値の催しの代わり。2026-12-02)、
 * 修練の装身具(指輪・首飾り・腕輪で各 +15%、経験値だけ、宝飾で作る)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LevelPaceGameTests {

    @GameTest(template = "empty", timeoutTicks = 20, batch = "level_pace")
    public static void levelPaceRules(GameTestHelper helper) {
        // 雑魚の数
        T.check(Baseline.data().killsPerLevelPerLevel() == 2, "1 レベルに要る雑魚の数の伸び " + Baseline.data().killsPerLevelPerLevel());
        // 祝祭の秘薬(経験値の催しの代わり。2026-12-02): 誰かが飲むと 10 分、ワールドの全員の経験値 2 倍。知恵の秘薬と足し算。カジノで 200 コイン
        var p = T.fakePlayer(helper, "fest_tonic");
        var other = T.fakePlayer(helper, "fest_other");
        p.removeAllEffects();
        other.removeAllEffects();
        FestTonic.stop(helper.getLevel().getServer());
        T.check(Casino.expScale(other) == 1.0, "飲む前から経験値が上がる");
        ItemStack fest = new ItemStack(ModItems.FEST_TONIC.get(), 2);
        ModItems.FEST_TONIC.get().finishUsingItem(fest, helper.getLevel(), p);
        T.check(fest.getCount() == 1, "飲んでも減らない");
        T.check(FestTonic.remaining(helper.getLevel().getServer()) == 20 * 60 * 10, "祝祭の秘薬の長さが 10 分でない");
        T.check(Casino.expScale(other) == 2.0 && Casino.expScale(p) == 2.0, "飲んでいない人の経験値が 2 倍にならない " + Casino.expScale(other));
        other.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModEffects.CASINO_WISDOM, 100));
        T.check(Math.abs(Casino.expScale(other) - 2.5) < 1e-9, "知恵の秘薬と足し算にならない " + Casino.expScale(other));
        FestTonic.stop(helper.getLevel().getServer());
        T.check(Casino.expScale(p) == 1.0, "止めても経験値が上がったまま");
        boolean sold = false;
        for (var pr : Casino.def().prizes())
            if (pr.goods().item().equals(Mmmo.id("fest_tonic"))) sold = pr.coins() == 150;   // 200 → 150(依頼者 2026-12-07)
        T.check(sold, "カジノで 150 コインで売っていない");
        p.removeAllEffects();
        other.removeAllEffects();
        // 修練の装身具: 3 つで経験値 +45%、体力・マナ・能力は無い
        List<ItemStack> worn = List.of(new ItemStack(ModItems.TRAINING_RING.get()), new ItemStack(ModItems.TRAINING_NECKLACE.get()), new ItemStack(ModItems.TRAINING_BRACELET.get()));
        Gear.Totals t = Gear.totals(Baseline.data(), 1, ItemStack.EMPTY, worn);
        T.check(Math.abs(t.ids[AffixType.XP_BONUS.ordinal()] - 3 * TrainingGear.XP) < 1e-9, "経験値の上がり幅 " + t.ids[AffixType.XP_BONUS.ordinal()]);
        T.check(t.hp == 0 && t.mana == 0, "経験値の他の能力が付く");
        for (double s : t.stats) T.check(s == 0, "能力値が付く");
        for (String k : List.of("ring", "necklace", "bracelet")) {
            var r = Crafting.RECIPES.get(Mmmo.id("jewel_training_" + k));
            T.check(r != null && r.result().equals(Mmmo.id("training_" + k)) && !r.book(), "修練の" + k + "のレシピが無い");
        }
        helper.succeed();
    }
}
