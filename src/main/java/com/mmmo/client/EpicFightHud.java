package com.mmmo.client;

import com.mmmo.Mmmo;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import yesman.epicfight.config.ClientConfig;

/**
 * Epic Fight の敵の頭の上の体力の帯を出さない(依頼者の指示 2026-11-15)。帯は描く時に ClientConfig.healthBarVisibility を見るので、
 * 毎 tick NONE へ戻す(Epic Fight の設定の画面で変えても戻る)。Epic Fight は必須なので直に参照する。
 * 照準の合った相手の赤い縁と、頭の上の赤い矢印も出さない(依頼者の指示 2026-12-24「赤い標準消して」。敵にも味方にも)。ロックオン中の印は fx/LockOnMark。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class EpicFightHud {

    private EpicFightHud() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Pre event) {
        if (ClientConfig.healthBarVisibility != ClientConfig.HealthBarVisibility.NONE) ClientConfig.healthBarVisibility = ClientConfig.HealthBarVisibility.NONE;
        ClientConfig.enableTargetEntityGuide = false;
        ClientConfig.showTargetIndicator = false;
    }
}
