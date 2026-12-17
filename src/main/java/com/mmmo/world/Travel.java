package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.party.Downed;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 転移(P3)。転移地点(TravelPoints)に近づくと記録され、訪れた転移地点どうしを無料で行き来できる。
 * 使えるのは、転移地点のそば(USE_RANGE)に居る時だけ。行き先は合図の名前だけを受け取り、判定はここ。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Travel {

    public enum Result { OK, NOT_HERE, UNKNOWN, NOT_VISITED, SAME, BUSY, POOR }

    /** 転移の代金 = 本人のレベルの 1 レベル分の稼ぎ × FEE(依頼者の決定 2026-11-15: Wynncraft に倣ってお金の使い道にする)。 */
    public static final double FEE = 0.05;

    public static long fee(ServerPlayer p) {
        return Math.max(1L, Math.round(com.mmmo.core.balance.Baseline.levelIncome(com.mmmo.core.balance.Baseline.data(), com.mmmo.playerclass.Progression.get(p).level()) * FEE));
    }

    /** 見つける判定の間隔(tick)。 */
    public static final int FIND_INTERVAL = 20;

    private Travel() {}

    public static TravelLog log(ServerPlayer p) {
        return p.getData(ModAttachments.TRAVEL);
    }

    public static void sync(ServerPlayer p) {
        if (!(p instanceof FakePlayer)) PacketDistributor.sendToPlayer(p, new TravelStatePayload(log(p).visited()));
    }

    /** 転移地点を記録する。新しく記録したら true。 */
    public static boolean discover(ServerPlayer p, String id) {
        TravelLog log = log(p);
        if (TravelPoints.of(id) == null || log.has(id)) return false;
        p.setData(ModAttachments.TRAVEL, log.with(id));
        p.displayClientMessage(Component.translatable("mmmo.travel.found", Component.translatable("site.mmmo." + id)), false);
        sync(p);
        return true;
    }

    /** 今居る場所から見つかる転移地点を記録する(本作の世界だけ)。 */
    public static boolean find(ServerPlayer p) {
        if (p.level().dimension() != ModDimensions.WORLD) return false;
        TravelPoints.Point pt = TravelPoints.near(p.getX(), p.getY(), p.getZ(), TravelPoints.FIND_RANGE);
        return pt != null && discover(p, pt.id());
    }

    /** 転移できるか(できない時は理由)。world = 本作の世界に居るか(テストは普段の世界で確かめる)。 */
    public static Result check(ServerPlayer p, String target, boolean world) {
        TravelPoints.Point to = TravelPoints.of(target);
        if (to == null) return Result.UNKNOWN;
        boolean atFort = world && Sieges.atHome(p);   // クランの砦の中庭からも転移できる(2026-11-23)
        if (!p.isAlive() || Downed.is(p)) return Result.BUSY;
        TravelPoints.Point here = world ? TravelPoints.near(p.getX(), p.getY(), p.getZ(), TravelPoints.USE_RANGE) : null;
        TravelLog log = log(p);
        if ((here == null || !log.has(here.id())) && !atFort) return Result.NOT_HERE;
        if (here == to) return Result.SAME;
        if (!log.has(to.id())) return Result.NOT_VISITED;
        return Result.OK;
    }

    /** 転移する(合図の受け口)。着く場所は、行き先のロードストーンの南隣。 */
    public static Result travel(ServerPlayer p, String target) {
        return travel(p, target, p.level().dimension() == ModDimensions.WORLD);
    }

    public static Result travel(ServerPlayer p, String target, boolean world) {
        if (Forts.HOME_ID.equals(target)) return Sieges.travelHome(p, world);   // クランの砦(2026-11-23)
        Result r = check(p, target, world);
        if (r != Result.OK) {
            p.displayClientMessage(Component.translatable("mmmo.travel." + r.name().toLowerCase(java.util.Locale.ROOT)), true);
            return r;
        }
        long fee = fee(p);
        if (!com.mmmo.economy.Money.spend(p, fee)) {
            p.displayClientMessage(Component.translatable("mmmo.travel.poor", fee), true);
            return Result.POOR;
        }
        TravelPoints.Point to = TravelPoints.of(target);
        double x = to.x() + 0.5, y = to.y(), z = to.z() + 1.5;
        p.stopRiding();
        p.teleportTo(p.serverLevel(), x, y, z, 180F, 0F);
        // テスト用のプレイヤーは通信が捨てられ、転送で位置が変わらないので、直接置く
        if (p instanceof FakePlayer) p.moveTo(x, y, z, 180F, 0F);
        p.resetFallDistance();
        p.serverLevel().playSound(null, x, y, z, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.8F, 1F);
        p.displayClientMessage(Component.translatable("mmmo.travel.arrived", Component.translatable("site.mmmo." + to.id())), true);
        p.sendSystemMessage(Component.translatable("mmmo.travel.paid", fee));
        return r;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % FIND_INTERVAL == 0) find(p);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }
}
