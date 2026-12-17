package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mmmo.desaria.DesariaActionPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * デザリアのキー(Q = 必殺の枠のキー。2026-11-19 に B から変えた)。合図だけ送り、判定はサーバー(Desarias.act)。離した時(か HOLD_MAX まで押し続けた時)に、押した長さ(tick)を送る。
 * 武器は持っている武器へ宿る、変身は変身する/解く(長さは関係なし)、領域は長さで陣の広さと強さが決まる(Domain.tier)。
 */
public final class DesariaKey {

    /** Q(必殺の枠のキー SkillKeys.KEYS[ULTIMATE_SLOT])。B は使わない(依頼者の決定 2026-11-19: デザリアの操作は全部 Q)。 */
    private static KeyMapping key() {
        return SkillKeys.KEYS[com.mmmo.skill.SkillRunner.ULTIMATE_SLOT];
    }

    /** これ以上は押しても変わらない長さ(tick。Domain.HOLD の最後)。 */
    public static final int HOLD_MAX = 36;
    private static int held;

    private DesariaKey() {}

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
    public static final class Input {
        private Input() {}

        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            if (!com.mmmo.desaria.Desarias.ON) return;   // デザリアを止めている間(2026-12-08)。キーは必殺技だけ
            Minecraft mc = Minecraft.getInstance();
            boolean tapped = false;
            while (key().consumeClick()) tapped = true;
            boolean ok = mc.player != null && mc.screen == null && mc.getConnection() != null;
            if (key().isDown() && ok) {
                held++;
                if (held == HOLD_MAX) PacketDistributor.sendToServer(new DesariaActionPayload(DesariaActionPayload.ARMS, HOLD_MAX, ""));
            } else {
                // 1 tick の内に押して離した時も短く押した扱い
                if ((held > 0 || tapped) && held < HOLD_MAX && ok) PacketDistributor.sendToServer(new DesariaActionPayload(DesariaActionPayload.ARMS, Math.max(1, held), ""));
                held = 0;
            }
        }
    }
}
