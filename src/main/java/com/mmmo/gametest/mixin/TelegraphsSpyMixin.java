package com.mmmo.gametest.mixin;

import com.mmmo.gametest.MobAuditGameTests;
import com.mmmo.mob.fx.TelegraphPayload;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** テスト専用: 敵の技の点検(MobAuditGameTests)が、出した予兆を全部聞くための口。配布 jar には入らない。 */
@Mixin(value = Telegraphs.class, remap = false)
public abstract class TelegraphsSpyMixin {
    @Shadow
    public static TelegraphPayload last;

    @Inject(method = {"show(Lnet/minecraft/world/entity/Entity;Lcom/mmmo/mob/fx/Area;IZ)V", "mark"}, at = @At("TAIL"))
    private static void mmmo$hear(CallbackInfo ci) {
        if (last != null && MobAuditGameTests.on) MobAuditGameTests.SEEN.computeIfAbsent(last.owner(), k -> new ArrayList<>()).add(new Object[] {last});
    }
}
