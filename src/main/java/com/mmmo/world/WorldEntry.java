package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 初めて入った時に本作の世界の町へ送り、案内本を渡し、復活の場所を町にする(指示書「初回ログイン時に転送」「死亡: 最寄りの町へ帰還」。P1 の町は1つ)。
 * 送ったかは、死んでも残るプレイヤーの情報(PERSISTED_NBT_TAG の下)に書く。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class WorldEntry {

    public static final String ENTERED = "mmmo_entered";

    private WorldEntry() {}

    static CompoundTag persisted(Player p) {
        CompoundTag root = p.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static boolean entered(Player p) {
        return persisted(p).getBoolean(ENTERED);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !entered(p)) enter(p);
    }

    /** 町へ送り、復活の場所を町にする。送れたら true。 */
    public static boolean enter(ServerPlayer p) {
        ServerLevel world = p.server.getLevel(ModDimensions.WORLD);
        if (world == null) {
            Mmmo.LOGGER.error("本作の世界 {} が無い(データパックの dimension/world.json)", ModDimensions.WORLD.location());
            return false;
        }
        BlockPos at = WorldLayout.spawn();
        persisted(p).putBoolean(ENTERED, true);
        p.setRespawnPosition(ModDimensions.WORLD, at, 0F, true, false);
        p.teleportTo(world, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
        if (!p.getInventory().hasAnyMatching(s -> s.is(ModItems.GUIDE_BOOK.get()))) p.getInventory().add(new ItemStack(ModItems.GUIDE_BOOK.get()));
        Mmmo.LOGGER.info("{} を本作の世界の町へ送った", p.getGameProfile().getName());
        return true;
    }
}
