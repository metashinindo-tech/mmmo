package com.mmmo.gametest.mixin;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * テスト専用。GameTest のサーバーは試験の置き場所を ±1,500 万の乱数の座標から選ぶ。
 * |x| が約 840 万を超えると float の刻みが 1 ブロックになり、Epic Fight の当たりの形がずれて
 * 命中のテストが時々外れる。置き場所を原点の近く(本作の島 ±800 の外)に固定する。
 * 読み込むのは runGameTestServer だけ(build.gradle の --mixin.config)。配布 jar には入らない。
 */
@Mixin(GameTestServer.class)
public abstract class GameTestServerMixin {
    /** 試験の置き場所の x と z(ブロック)。実際の座標で確かめるテスト(島の中)と重ならない場所。 */
    private static final int MMMO_TEST_ORIGIN = 4096;

    @Redirect(method = "startTests", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;nextIntBetweenInclusive(II)I"))
    private int mmmo$fixedTestOrigin(RandomSource random, int min, int max) {
        return MMMO_TEST_ORIGIN;
    }
}
