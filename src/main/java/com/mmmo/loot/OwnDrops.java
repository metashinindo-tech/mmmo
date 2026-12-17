package com.mmmo.loot;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** その人だけが拾える落とし物(依頼者の指示 2026-11-23: 自分の落とし物は光らせて分かりやすく。光は本人にだけ見える)。 */
public final class OwnDrops {
    private OwnDrops() {}

    /** item を owner だけが拾えるようにし、owner の画面で光らせる。 */
    public static void mark(@Nullable ItemEntity item, ServerPlayer owner) {
        if (item == null) return;
        item.setTarget(owner.getUUID());
        if (owner.connection != null) PacketDistributor.sendToPlayer(owner, new OwnDropPayload(item.getId()));
    }
}
