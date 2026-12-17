package com.mmmo.house;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** 家の設備に触れるか(本作の世界では自分の家の部屋の中だけ。創造モードと本作の世界の外は触れる)。 */
public final class HouseRules {

    private HouseRules() {}

    public static boolean canTouch(Player player, BlockPos pos) {
        if (!(player instanceof ServerPlayer p) || p.isCreative()) return true;
        if (!com.mmmo.world.ModDimensions.isWorld(p.level())) return true;
        boolean ok = com.mmmo.economy.Estate.canEdit(p, pos);
        if (!ok) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.house.not_yours"), true);
        return ok;
    }
}
