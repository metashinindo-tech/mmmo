package com.mmmo.house;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 郵便(依頼者の決定 2026-11-16): 持ちきれない報酬は足元に落とさず郵便へ。家の郵便受け(MailboxBlock)で受け取る。
 * 交易場の売上も郵便受けで受け取れる(入った時の自動の受け取りはそのまま)。プレイヤーどうしの物の受け渡しはしない(取引だけ)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Mail {

    /** 郵便に入る品の上限(越えた分は足元に落とす)。 */
    public static final int MAX = 54;

    public record Data(List<ItemStack> items) {
        public static final Data NEW = new Data(List.of());
        public static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(Data::items)
        ).apply(i, Data::new));
    }

    private Mail() {}

    public static List<ItemStack> items(ServerPlayer p) {
        return p.getData(ModAttachments.MAIL).items();
    }

    /** 持ち物へ渡す。入らなければ郵便へ(郵便もいっぱいなら足元へ、本人だけ拾える)。 */
    public static void give(ServerPlayer p, ItemStack s) {
        if (s.isEmpty() || p.getInventory().add(s) || s.isEmpty()) return;
        List<ItemStack> now = items(p);
        if (now.size() >= MAX) {
            net.minecraft.world.entity.item.ItemEntity e = p.drop(s, false);
            com.mmmo.loot.OwnDrops.mark(e, p);
            return;
        }
        List<ItemStack> next = new ArrayList<>(now);
        next.add(s.copy());
        p.setData(ModAttachments.MAIL, new Data(List.copyOf(next)));
        p.displayClientMessage(Component.translatable("mmmo.mail.sent", s.getHoverName(), s.getCount()), false);
    }

    /** 郵便受けで受け取る(入るだけ持ち物へ。残りは郵便に残す)。交易場の売上も渡す。受け取った品の数を返す。 */
    public static int collect(ServerPlayer p) {
        com.mmmo.economy.market.Market.collect(p);
        List<ItemStack> left = new ArrayList<>();
        int got = 0;
        for (ItemStack s : items(p)) {
            ItemStack c = s.copy();
            int before = c.getCount();
            p.getInventory().add(c);
            got += before - c.getCount();
            if (!c.isEmpty()) left.add(c);
        }
        p.setData(ModAttachments.MAIL, new Data(List.copyOf(left)));
        p.displayClientMessage(Component.translatable(left.isEmpty() ? (got > 0 ? "mmmo.mail.collected" : "mmmo.mail.empty") : "mmmo.mail.left", left.size()), false);
        return got;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !items(p).isEmpty())
            p.sendSystemMessage(Component.translatable("mmmo.mail.waiting", items(p).size()));
    }
}
