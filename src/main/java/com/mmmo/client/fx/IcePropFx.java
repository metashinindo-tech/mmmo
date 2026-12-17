package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.mob.prop.IceProp;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 壊せる氷の物(mob/prop/IceProp)の周りの演出(クライアントの毎 tick): 星は細氷が降って脈の輪を打ち、檻はきらめく。
 * 体力が減って柱・棘が 1 つ欠けるたびに、欠片が飛ぶ(欠ける数は IcePropRenderer.pieces と同じ式)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class IcePropFx {

    private IcePropFx() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof IceProp p) || !p.isAlive()) continue;
            if (p.kind() == IceProp.ROPE) continue;      // 綱は描画だけ
            boolean star = p.kind() == IceProp.STAR;
            double cy = p.getY() + (star ? p.getBbHeight() * 0.5 : 0);
            MobFxClient.ambientIce(p.getX(), cy, p.getZ(), star, p.tickCount, p.warning());
            int now = IcePropRenderer.pieces(star ? IcePropRenderer.SPIKES : IcePropRenderer.BARS, p.getHealth() / p.getMaxHealth());
            if (p.shownPieces > now) MobFxClient.chipIce(p.getX(), star ? cy : p.getY() + 1.4, p.getZ(), star ? 1.2F : 0.8F);
            p.shownPieces = now;
        }
    }
}
