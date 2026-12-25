package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import top.theillusivec4.curios.client.KeyRegistry;
import yesman.epicfight.client.input.EpicFightKeyMappings;

/**
 * 装飾品の画面(Curios)のキーを、ロックオンと同じ G から外す(依頼者の決定 2026-12-24)。どちらも既定が G で、ロックオンを押すと画面が開いていた。
 * 同じキーの時だけ「割り当てなし」にして保存する(別のキーを選んだ人の設定には触らない)。装飾品の枠は E の持ち物の画面からも開ける。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class CuriosKey {

    private static boolean done;

    private CuriosKey() {}

    @SubscribeEvent
    public static void onScreen(ScreenEvent.Init.Post event) {
        if (done) return;
        done = true;
        KeyMapping curios = KeyRegistry.openCurios;
        if (curios.isUnbound() || !curios.getKey().equals(EpicFightKeyMappings.LOCK_ON.getKey())) return;
        curios.setKey(InputConstants.UNKNOWN);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }
}
