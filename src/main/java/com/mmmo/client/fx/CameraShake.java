package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.core.config.ClientConfig;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * カメラの揺れ。攻撃の強さで揺れ幅を変える。設定(cameraShake)で弱めたり無効にできる。
 * 揺れは時間とともに弱まり、長さが尽きたら必ず止まる(入る経路 add、解く経路 tick)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class CameraShake {

    /** 揺れ幅(度)の上限。重なっても画面が飛ばないようにする。 */
    public static final float MAX_AMPLITUDE = 3F;

    private static float amplitude;
    private static int ticksLeft, ticksTotal;
    private static float phase;

    private CameraShake() {}

    /** 揺れを足す。今の揺れより弱ければ無視する(強い揺れを弱い揺れで上書きしない)。 */
    public static void add(float amplitudeDeg, int ticks) {
        float scale = ClientConfig.CAMERA_SHAKE.get().floatValue();
        float amp = Math.min(MAX_AMPLITUDE, amplitudeDeg) * scale;
        if (amp <= 0F || ticks <= 0) return;
        if (ticksLeft > 0 && amplitude * ticksLeft / (float) ticksTotal >= amp) return;
        amplitude = amp;
        ticksLeft = ticksTotal = ticks;
        phase = (float) (Math.random() * Mth.TWO_PI);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (ticksLeft > 0) ticksLeft--;
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (ticksLeft <= 0) return;
        float pt = (float) event.getPartialTick();
        float t = ticksTotal - ticksLeft + pt;
        float decay = Mth.clamp((ticksLeft - pt) / ticksTotal, 0F, 1F);
        float a = amplitude * decay;
        event.setYaw(event.getYaw() + Mth.sin(t * 2.9F + phase) * a);
        event.setPitch(event.getPitch() + Mth.sin(t * 3.7F + phase + 1.3F) * a * 0.7F);
        event.setRoll(event.getRoll() + Mth.sin(t * 4.3F + phase + 2.1F) * a * 0.5F);
    }
}
