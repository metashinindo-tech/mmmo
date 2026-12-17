package com.mmmo.economy;

import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.npc.NpcEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** 露天商(economy/Peddlers)。話すと一点ものの店を開く。保存しない(Peddlers が今の場所に置き直す)。 */
public class PeddlerEntity extends NpcEntity {

    public static final String SKIN = "hob";
    private String region = "";

    public PeddlerEntity(EntityType<? extends PeddlerEntity> type, Level level) {
        super(type, level);
    }

    public static PeddlerEntity create(Level level, String region) {
        PeddlerEntity e = new PeddlerEntity(ModEntityTypes.PEDDLER.get(), level);
        e.setIdentity("peddler", SKIN);
        e.region = region;
        e.setCustomName(Component.translatable("entity.mmmo.peddler"));
        e.setCustomNameVisible(true);
        return e;
    }

    public String region() {
        return region;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer sp) Peddlers.open(sp, region);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("MmmoRegion", region);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        region = tag.getString("MmmoRegion");
    }
}
