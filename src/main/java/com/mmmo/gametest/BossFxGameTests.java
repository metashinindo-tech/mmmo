package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.fx.MobFx;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ボスの技の飾り(2026-11-29。依頼者の指示「レイドを除いた全てのボスの攻撃エフェクトを豪華に」)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BossFxGameTests {

    @GameTest(template = "empty", timeoutTicks = 60, batch = "boss_fx")   // 別の組(今の組の並びを変えない。並びが変わると隣の試験の敵に当たる試験がある)
    public static void bossFxOnlyForNonRaidBosses(GameTestHelper helper) {
        var level = helper.getLevel();
        MmmoMob lion = ModEntityTypes.GOLD_LION.get().create(level), vulture = ModEntityTypes.BRONZE_VULTURE.get().create(level);
        MmmoMob spirit = ModEntityTypes.BLIGHTED_SPIRIT.get().create(level), slime = ModEntityTypes.MEADOW_SLIME.get().create(level);
        MmmoMob owl = ModEntityTypes.MASK_OWL.get().create(level), wyvern = ModEntityTypes.FROST_WYVERN.get().create(level);
        T.check(lion.grandFx(), "祭壇のボスに飾りが付かない");
        T.check(vulture.grandFx(), "ダンジョンの主に飾りが付かない");
        T.check(spirit.grandFx(), "役がボスの敵に飾りが付かない");
        T.check(!slime.grandFx(), "ふつうの敵に飾りが付いた");
        T.check(!owl.grandFx() && !wyvern.grandFx(), "レイドのボスに飾りが付いた");
        // 重ねる種類: 地面への一撃・薙ぎ払い・咆哮だけ
        T.check(MobFx.accent(MobFx.Kind.SHOCKWAVE) == MobFx.Kind.BOSS_IMPACT && MobFx.accent(MobFx.Kind.ROOTS) == MobFx.Kind.BOSS_IMPACT, "一撃に重ならない");
        T.check(MobFx.accent(MobFx.Kind.SWEEP) == MobFx.Kind.BOSS_SLASH && MobFx.accent(MobFx.Kind.ROAR) == MobFx.Kind.BOSS_ROAR, "薙ぎ払い・咆哮に重ならない");
        // 小さな土煙は、走っている途中なら突進の足跡、そうでなければ重ねない。小さな一撃にも重ねない
        T.check(MobFx.accent(MobFx.Kind.DUST, 1.2, true) == MobFx.Kind.BOSS_DASH && MobFx.accent(MobFx.Kind.DUST, 1.2, false) == null, "突進の足跡");
        T.check(MobFx.accent(MobFx.Kind.SHOCKWAVE, 1.0, false) == null && MobFx.accent(MobFx.Kind.SHOCKWAVE, 2.5, false) == MobFx.Kind.BOSS_IMPACT, "小さな一撃に重なる");
        T.check(MobFx.accent(MobFx.Kind.SIGN) == null && MobFx.accent(MobFx.Kind.APPEAR) == null && MobFx.accent(MobFx.Kind.ICE_ERUPT) == null, "重ねない種類に重なる");
        for (MmmoMob m : new MmmoMob[] {lion, vulture, spirit, slime, owl, wyvern}) m.discard();
        helper.succeed();
    }
}
