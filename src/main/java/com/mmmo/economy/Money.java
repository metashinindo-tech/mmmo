package com.mmmo.economy;

import com.mmmo.core.registry.ModAttachments;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/** 所持金の出し入れ。判定は必ずサーバー(ここ)。変わったら本人のクライアントへ送る。 */
public final class Money {

    private Money() {}

    public static long get(Player player) {
        return player.getData(ModAttachments.WALLET).vel();
    }

    /** 足す(0 以下は何もしない)。 */
    public static void add(ServerPlayer player, long amount) {
        if (amount <= 0) return;
        com.mmmo.quirk.Quirks.add(player, com.mmmo.quirk.Quirks.HOARD, amount);
        com.mmmo.title.Titles.add(player, com.mmmo.title.Titles.VEL, amount);   // 称号(2026-11-25)
        com.mmmo.desaria.Breaks.onVel(player, amount);   // デザリアの権能のきっかけ(ヴェル)
        long now = get(player);
        set(player, now > Long.MAX_VALUE - amount ? Long.MAX_VALUE : now + amount);
        com.mmmo.core.Sfx.play(player, com.mmmo.core.Sfx.Cue.EARN);   // お金が入った音(2026-11-26)
    }

    /** 払う。足りなければ何もせず false。 */
    public static boolean spend(ServerPlayer player, long amount) {
        if (amount < 0 || get(player) < amount) return false;
        if (amount > 0) {
            set(player, get(player) - amount);
            com.mmmo.core.Sfx.play(player, com.mmmo.core.Sfx.Cue.SPEND);   // お金を払った音(2026-11-26)
        }
        return true;
    }

    public static void set(ServerPlayer player, long vel) {
        player.setData(ModAttachments.WALLET, new Wallet(Wallet.VERSION, Math.max(0L, vel)));
        sync(player);
    }

    public static void sync(ServerPlayer player) {
        if (player.connection != null) PacketDistributor.sendToPlayer(player, new WalletPayload(get(player)));
    }
}
