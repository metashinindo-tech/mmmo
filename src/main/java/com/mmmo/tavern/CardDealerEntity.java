package com.mmmo.tavern;

import com.mmmo.Mmmo;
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

/** 酒場のカードの相手(CardTables が卓の後手の側の端に置き直す。保存しない)。話しかけると遊び方と掛け金を言う。 */
public class CardDealerEntity extends NpcEntity {

    private String table = "";

    public CardDealerEntity(EntityType<? extends CardDealerEntity> type, Level level) {
        super(type, level);
    }

    public static CardDealerEntity create(Level level, String table, String skin) {
        CardDealerEntity e = new CardDealerEntity(ModEntityTypes.CARD_DEALER.get(), level);
        e.setIdentity("card_dealer_" + table, skin);
        e.table = table;
        e.setCustomName(Component.translatable("npc.mmmo.card_dealer_" + table));
        e.setCustomNameVisible(true);
        return e;
    }

    public String table() {
        return table;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer sp) {
            CardTableDef def = CardTables.LOADER.get(Mmmo.id(table));
            sp.sendSystemMessage(Component.translatable("mmmo.cards.dealer_hint", Component.translatable("npc.mmmo.card_dealer_" + table), def == null ? 0 : def.bet()));
            // 相手がボスカードを入れていれば、その効果も話す
            Component notice = def == null ? null : CardDuel.bossNotice(def.cards());
            if (notice != null) sp.sendSystemMessage(notice);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("MmmoTable", table);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        table = tag.getString("MmmoTable");
    }
}
