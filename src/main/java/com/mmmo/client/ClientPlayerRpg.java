package com.mmmo.client;

import com.mmmo.client.ui.UiTheme;
import com.mmmo.client.ui.hud.BannerHud;
import com.mmmo.playerclass.PlayerRpgPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** サーバーから届いた本人の RPG の記録(クラス・レベル・経験値)。HUD と画面はここを読む。レベルが上がったら知らせる。 */
public final class ClientPlayerRpg {

    private static volatile PlayerRpgPayload current = PlayerRpgPayload.EMPTY;
    /** 入って最初の同期は知らせない。 */
    private static boolean primed;

    private ClientPlayerRpg() {}

    public static void set(PlayerRpgPayload payload) {
        PlayerRpgPayload old = current;
        current = payload;
        if (primed && payload.level() > old.level() && payload.classId().equals(old.classId()))
            BannerHud.push(Component.translatable("mmmo.banner.level"), Component.translatable("mmmo.banner.level.sub", payload.level(), Math.max(0, payload.unspent() - old.unspent())), UiTheme.TITLE, SoundEvents.PLAYER_LEVELUP);
        primed = true;
    }

    public static PlayerRpgPayload get() {
        return current;
    }

    /** 世界を出た時。 */
    public static void reset() {
        current = PlayerRpgPayload.EMPTY;
        primed = false;
    }
}
