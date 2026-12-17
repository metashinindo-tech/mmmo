package com.mmmo.mount;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.world.ModDimensions;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 騎乗用のワイバーン(1 人 1 頭)。飛竜の角笛を吹くと来て、もう一度吹くと帰る。本作の世界でだけ呼べる(馬と同じ)。
 * 持ち主が離れすぎる・角笛を手放す・別の世界へ行く・抜けると帰る。保存しない。
 * 入手(依頼者の選択 2026-11-22): 飛竜のレイド(氷の砦)の報酬で 1 回だけ確定(Raids.reward)と、カジノの景品。確認用のコマンド /mmmo wyvern も残す。
 * 強化: 隠れ里の竜乗りエイナルの店の品(WyvernBoostItem)。段は人に付ける(WyvernLog)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Wyverns {

    /** 今居るワイバーン(持ち主 → ワイバーン)。 */
    private static final Map<UUID, WyvernEntity> ACTIVE = new HashMap<>();
    /** 叩かれて落とされる途中の乗り手(空でも降ろす。Mounts.throwOff)。 */
    private static final Set<UUID> THROWN = new HashSet<>();

    private Wyverns() {}

    @Nullable
    public static WyvernEntity active(Player p) {
        WyvernEntity w = ACTIVE.get(p.getUUID());
        return w != null && w.isAlive() ? w : null;
    }

    /** 店の値段の倍率(馬の笛の値段 Baseline.mountPrice に掛ける。私の判断)。 */
    public static final double BOOST_PRICE = 0.5;

    public static WyvernLog log(Player p) {
        return p.getData(com.mmmo.core.registry.ModAttachments.WYVERN);
    }

    /** 強化の段を 1 上げる(上げられたら true)。今居るワイバーンにもすぐ効く。 */
    public static boolean boost(ServerPlayer p, int kind) {
        WyvernLog log = log(p);
        if (log.lv(kind) >= WyvernRules.MAX_LV) {
            p.displayClientMessage(Component.translatable("mmmo.wyvern.boost_max"), true);
            return false;
        }
        WyvernLog next = log.raised(kind);
        p.setData(com.mmmo.core.registry.ModAttachments.WYVERN, next);
        WyvernEntity w = active(p);
        if (w != null) w.setBoost(next.staminaLv(), next.speedLv());
        p.displayClientMessage(Component.translatable(kind == WyvernBoostItem.STAMINA ? "mmmo.wyvern.boost_stamina" : "mmmo.wyvern.boost_speed",
                next.lv(kind), WyvernRules.MAX_LV), false);
        return true;
    }

    /** 飛竜のレイドの報酬: まだもらっていなければ角笛を渡す(1 回だけ)。渡したら true。 */
    public static boolean raidWhistle(ServerPlayer p) {
        WyvernLog log = log(p);
        if (log.raidWhistle()) return false;
        p.setData(com.mmmo.core.registry.ModAttachments.WYVERN, log.withRaidWhistle());
        ItemStack s = new ItemStack(ModItems.WYVERN_WHISTLE.get());
        if (!p.getInventory().add(s)) p.drop(s, false);
        p.displayClientMessage(Component.translatable("mmmo.raid.wyvern_whistle"), false);
        return true;
    }

    public static boolean hasWhistle(Player p) {
        for (ItemStack s : p.getInventory().items) if (s.is(ModItems.WYVERN_WHISTLE.get())) return true;
        for (ItemStack s : p.getInventory().offhand) if (s.is(ModItems.WYVERN_WHISTLE.get())) return true;
        return false;
    }

    /** 角笛を吹く: 居れば帰し、居なければ呼ぶ。 */
    public static void whistle(ServerPlayer p) {
        if (active(p) != null) {
            recall(p);
            p.displayClientMessage(Component.translatable("mmmo.wyvern.away"), true);
            return;
        }
        if (!ModDimensions.isWorld(p.level())) {
            p.displayClientMessage(Component.translatable("mmmo.mount.not_here"), true);
            return;
        }
        if (summon(p, BlockPos.containing(p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(-Mounts.CALL_GAP - 1)))) != null)
            p.displayClientMessage(Component.translatable("mmmo.wyvern.come"), true);
    }

    /** pos に呼ぶ(前のは帰す)。 */
    @Nullable
    public static WyvernEntity summon(ServerPlayer p, BlockPos pos) {
        recall(p);
        WyvernEntity w = ModEntityTypes.MOUNT_WYVERN.get().create(p.serverLevel());
        if (w == null) return null;
        w.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), 0F);
        w.setOwner(p.getUUID());
        WyvernLog log = log(p);
        w.setBoost(log.staminaLv(), log.speedLv());
        p.serverLevel().addFreshEntity(w);
        ACTIVE.put(p.getUUID(), w);
        p.serverLevel().playSound(null, w.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.NEUTRAL, 1F, 1.2F);
        return w;
    }

    public static void recall(Player p) {
        WyvernEntity w = ACTIVE.remove(p.getUUID());
        if (w != null && w.isAlive()) {
            w.ejectPassengers();
            w.discard();
        }
    }

    /** 叩かれて落ちる(空でも降ろす)。 */
    public static void throwOff(ServerPlayer p) {
        THROWN.add(p.getUUID());
        try {
            p.stopRiding();
        } finally {
            THROWN.remove(p.getUUID());
        }
    }

    /** 空を飛んでいる間は、しゃがんで降りられない(落ちて死なないように。私の判断)。叩かれて落ちる時と、帰す時は降ろす。 */
    @SubscribeEvent
    public static void onDismount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityMounting() instanceof ServerPlayer p && event.getEntityBeingMounted() instanceof WyvernEntity w
                && w.isAlive() && !w.isRemoved() && p.isShiftKeyDown() && !THROWN.contains(p.getUUID()) && !w.nearGround()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        Iterator<Map.Entry<UUID, WyvernEntity>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, WyvernEntity> e = it.next();
            WyvernEntity w = e.getValue();
            if (!w.isAlive()) {
                it.remove();
                continue;
            }
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(e.getKey());
            if (p == null) p = Mounts.TEST_OWNERS.get(e.getKey());
            boolean gone = p == null || p.isRemoved() || p.level() != w.level() || (!w.hasPassenger(p) && p.distanceToSqr(w) > Mounts.LEAVE_RANGE * Mounts.LEAVE_RANGE)
                    || (w.tickCount % 20 == 0 && !hasWhistle(p));
            if (gone) {
                w.ejectPassengers();
                w.discard();
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        recall(event.getEntity());
    }

    @SubscribeEvent
    public static void onChangeWorld(PlayerEvent.PlayerChangedDimensionEvent event) {
        recall(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        THROWN.clear();
    }
}
