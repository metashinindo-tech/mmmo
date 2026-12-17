package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.combat.buff.BuffFx;
import com.mmmo.combat.buff.BuffFxPayload;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * プレイヤーの強化の演出(combat/buff/BuffFx からの合図で出す。2026-11-25)。受けた瞬間の演出と、かかっている間の体のオーラ。
 * オーラは「誰に・どの見た目が・いつまで」を覚えて、毎 tick その人の今の場所へ少しずつ粒を出す(人が動いても付いて来る)。絵の組み立ては MobFxClient の「プレイヤーの強化」。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class BuffFxClient {

    /** 人(エンティティの番号)→ 見た目ごとの、オーラの終わる時刻(世界の時刻)。 */
    private static final Map<Integer, long[]> UNTIL = new HashMap<>();

    private BuffFxClient() {}

    public static void accept(BuffFxPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        long[] until = new long[BuffFx.LOOKS];
        boolean any = false;
        for (int i = 0; i < until.length && i < p.left().length; i++) {
            until[i] = p.left()[i] > 0 ? now + p.left()[i] : 0;
            any |= until[i] > 0;
        }
        if (any) UNTIL.put(p.entity(), until);
        else UNTIL.remove(p.entity());
        Entity e = mc.level.getEntity(p.entity());
        if (e != null && p.burst() >= 0 && !e.isInvisible()) {
            int color = p.burst() < BuffFx.LOOKS ? BuffFx.Look.values()[p.burst()].color : p.color();
            MobFxClient.buffBurst(e.getX(), e.getY(), e.getZ(), e.getBbHeight(), p.burst(), color);
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            UNTIL.clear();
            return;
        }
        if (mc.isPaused() || UNTIL.isEmpty()) return;
        long now = mc.level.getGameTime();
        for (Iterator<Map.Entry<Integer, long[]>> it = UNTIL.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, long[]> en = it.next();
            Entity e = mc.level.getEntity(en.getKey());
            boolean any = false;
            for (long u : en.getValue()) any |= u > now;
            if (e == null || !e.isAlive() || !any) {
                it.remove();
                continue;
            }
            if (e.isInvisible()) continue;
            boolean low = e == mc.player && mc.options.getCameraType().isFirstPerson();
            for (BuffFx.Look l : BuffFx.Look.values())
                if (en.getValue()[l.ordinal()] > now) MobFxClient.buffAura(e.getX(), e.getY(), e.getZ(), e.getBbHeight(), l.ordinal(), l.color, e.tickCount + l.ordinal() * 3, low);
        }
    }
}
