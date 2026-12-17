package com.mmmo.arena;

import com.mmmo.core.registry.ModItems;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.jetbrains.annotations.Nullable;

/**
 * 闘技場の印の交換を、バニラの村人の取引画面で開く(依頼者の指示 2026-11-27「マイクラの村人交易式で、交換できる物増やして」。受付バドルの会話 arena:shop)。
 * 品: カードパック(前からの品)と、剣闘士の見た目の書(見た目だけ。性能は変えない。装備は入れない: 依頼者の指示 2026-11-27「装備はなしで」)。
 * 見た目の形は tools/gen_sample_gear.py の「闘技場の印の交換の見た目」。値段は私の判断。
 */
public final class ArenaTrade implements Merchant {
    /** 品と印の数(並びの順)。look = 見た目の書の見た目(null はカードパック)。 */
    public record Ware(@Nullable String look, int cost) {}

    public static final List<Ware> WARES = List.of(new Ware(null, Arena.PACK_PRICE), new Ware("sample_hat_laurel", 30), new Ware("sample_cloak_lion", 60),
            new Ware("sample_gladiator", 100), new Ware("sample_champion", 128));
    /** 取引の 1 枠に置ける印の数。超える分は 2 枠目で払う(値段は 2 枠 = 128 まで)。 */
    public static final int SLOT = 64;
    /** 1 つの品を換えられる回数(実質の上限なし)。 */
    static final int MAX_USES = 9999;

    private final MerchantOffers offers = new MerchantOffers();
    @Nullable
    private Player trading;

    public ArenaTrade() {
        for (Ware w : WARES) offers.add(new MerchantOffer(new ItemCost(ModItems.ARENA_MARK.get(), Math.min(w.cost(), SLOT)),
                w.cost() > SLOT ? java.util.Optional.of(new ItemCost(ModItems.ARENA_MARK.get(), w.cost() - SLOT)) : java.util.Optional.empty(), stack(w), MAX_USES, 0, 0F));
    }

    /** 品の中身。 */
    public static ItemStack stack(Ware w) {
        return w.look() == null ? new ItemStack(ModItems.CARD_PACK.get()) : com.mmmo.casino.LookBookItem.of(w.look());
    }

    /** 交換の画面を開く。 */
    public static void open(ServerPlayer p) {
        ArenaTrade t = new ArenaTrade();
        t.setTradingPlayer(p);
        t.openTradingScreen(p, Component.translatable("mmmo.arena.shop"), 0);
    }

    public MerchantOffers offers() {
        return offers;
    }

    // ---- Merchant

    @Override
    public void setTradingPlayer(@Nullable Player p) {
        trading = p;
    }

    @Nullable
    @Override
    public Player getTradingPlayer() {
        return trading;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers o) {}

    @Override
    public void notifyTrade(MerchantOffer done) {}

    @Override
    public void notifyTradeUpdated(ItemStack stack) {}

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return false;
    }
}
