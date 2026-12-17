package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.motion.DrawCurve;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.weapon.WeaponTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 弓の引き絞り(依頼者の指示 2026-11-14): 弓の動きは全部、矢を放つ時刻(当たりの始まり)の直前に引き切り、その時刻に弦が戻る。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BowGameTests {
    /** 引き切りの段(models/item/bow.json の pull_4)の閾値。 */
    private static final float FULL = 0.1F + 0.9F * 0.88F;

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void bowDrawFollowsRelease(GameTestHelper helper) {
        List<String> names = new ArrayList<>(List.of(WeaponTypes.BOW_COMBO));
        names.addAll(List.of(WeaponTypes.BOW_DASH, WeaponTypes.BOW_AIR, "biped/skill/triple_shot", "biped/skill/arrow_rain", "biped/skill/archer_ultimate"));
        for (String name : names) {
            MotionTiming m = MotionTiming.get(name);
            T.check(m != null, name + " が表に無い");
            T.check(DrawCurve.table().containsKey(name), name + " に引き絞りの曲線が無い");
            float release = m.preDelay();
            T.check(DrawCurve.value(name, 0F) >= DrawCurve.NOCKED, name + ": 始めに矢を番えていない");
            T.check(DrawCurve.value(name, release - MotionTiming.TICK) >= FULL, name + ": 放つ前に引き切っていない");
            float at = DrawCurve.value(name, release + 0.001F);
            T.check(at > 0F && at < DrawCurve.NOCKED, name + ": 放った時に弦が戻らない(" + at + ")");
            T.check(DrawCurve.value(name, m.contact() + 0.001F) < DrawCurve.NOCKED, name + ": 放った後も矢が残っている");
            // 引き分けの間は増えるだけ(戻らない)
            float prev = 0F;
            for (float t = 0F; t < release; t += 0.01F) {
                float v = DrawCurve.value(name, t);
                T.check(v + 1e-4F >= prev, name + ": 引き分けの途中で弦が戻る(" + t + ")");
                prev = v;
            }
        }
        // 間の補い: 番えている間は直線、放った後は段のまま
        float[][] keys = {{0F, 0.1F}, {0.2F, 1F}, {0.25F, 0.05F}, {0.3F, 0F}};
        T.check(Math.abs(DrawCurve.value(keys, 0.1F) - 0.55F) < 1e-4F, "番えている間が直線で補われない");
        T.check(DrawCurve.value(keys, 0.24F) == 1F, "放つ前に段が落ちる");
        T.check(DrawCurve.value(keys, 0.27F) == 0.05F, "放った直後の段が続かない");
        helper.succeed();
    }

    /** 武器の説明文は出さない(依頼者の指示 2026-11-14)。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void weaponsHaveNoDescription(GameTestHelper helper) {
        for (net.minecraft.world.item.Item item : List.of(com.mmmo.core.registry.ModItems.SWORD.get(), com.mmmo.core.registry.ModItems.BOW.get(),
                com.mmmo.core.registry.ModItems.SPEAR.get(), com.mmmo.core.registry.ModItems.DAGGER.get(), com.mmmo.core.registry.ModItems.STAFF.get())) {
            List<net.minecraft.network.chat.Component> lines = new ArrayList<>();
            item.appendHoverText(new net.minecraft.world.item.ItemStack(item), net.minecraft.world.item.Item.TooltipContext.EMPTY, lines,
                    net.minecraft.world.item.TooltipFlag.NORMAL);
            T.check(lines.isEmpty(), item + " に説明文が出る");
        }
        helper.succeed();
    }
}
