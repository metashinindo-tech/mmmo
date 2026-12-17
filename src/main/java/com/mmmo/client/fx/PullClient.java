package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.mob.fx.Pull;
import com.mmmo.mob.fx.PullPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** 引き寄せる場(mob/fx/Pull)のクライアント側: 場の中に居る間、自分の体を真ん中へ少しずつ寄せる。長さが尽きた場は必ず消える。世界を出たら全部消す。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class PullClient {

    private static final class Zone {
        final PullPayload p;
        int age;

        Zone(PullPayload p) {
            this.p = p;
        }
    }

    private static final List<Zone> ZONES = new ArrayList<>();

    private PullClient() {}

    public static void start(PullPayload p) {
        if (p.ticks() > 0 && p.radius() > 0) ZONES.add(new Zone(p));
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (ZONES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        if (pl == null || mc.level == null) {
            ZONES.clear();
            return;
        }
        if (mc.isPaused()) return;
        ZONES.removeIf(z -> ++z.age > z.p.ticks());
        if (pl.isCreative() || pl.isSpectator() || pl.isPassenger()) return;
        for (Zone z : ZONES) {
            double dx = z.p.x() - pl.getX(), dz = z.p.z() - pl.getZ(), d = Math.sqrt(dx * dx + dz * dz);
            if (Math.abs(pl.getY() - z.p.y()) > 12) continue;
            double a = Pull.accel(d, z.p.radius(), z.p.strength(), pl.onGround(), z.age);
            if (a > 0) pl.setDeltaMovement(pl.getDeltaMovement().add(dx / d * a, 0, dz / d * a));
        }
    }
}
