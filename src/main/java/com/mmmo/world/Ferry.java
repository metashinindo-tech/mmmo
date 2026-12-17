package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.economy.Money;
import com.mmmo.playerclass.Progression;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * 迎え舟(依頼者の決定 2026-11-15: 都ノクティアでしかできないこと)。舟の待合の船頭に頼むと、死んだ場所の近くへ舟で送ってくれる。
 * 死ぬと生産素材の半分がその場に落ちる(本人だけ拾える)ので、取りに戻るための舟。乗れるのは死んでから RIDE_WINDOW tick の間(落とした素材が消えるまで)。
 * 料金は転移の巻物と同じ(その人のレベルの巻物の値段)。洞窟の中で死んだら洞窟の入口へ、ダンジョンの中で死んだらダンジョンの門の前へ、それ以外は死んだ所の地面の上へ。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Ferry {

    /** 乗れる間(落とした物が消える 5 分)。 */
    public static final int RIDE_WINDOW = 6000;

    /** 死んだ時刻(サーバーの時刻。入り直すと消える)。 */
    private static final Map<UUID, Long> DIED_AT = new ConcurrentHashMap<>();

    private Ferry() {}

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) DIED_AT.put(p.getUUID(), p.serverLevel().getGameTime());
    }

    /** 出て行ったら覚えを消す(入り直すと乗れない)。 */
    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        DIED_AT.remove(event.getEntity().getUUID());
    }

    /** 料金。 */
    public static long fee(ServerPlayer p) {
        return Baseline.scrollPrice(Baseline.data(), Progression.get(p).level());
    }

    /** 送り先(死んだ場所の近くの立てる所)。乗れない時は null。 */
    @Nullable
    public static BlockPos destination(ServerPlayer p) {
        Long t = DIED_AT.get(p.getUUID());
        GlobalPos at = p.getLastDeathLocation().orElse(null);
        if (t == null || at == null || at.dimension() != ModDimensions.WORLD || p.serverLevel().getGameTime() - t > RIDE_WINDOW) return null;
        return landing(at.pos());
    }

    /** 死んだ場所から送り先を決める(洞窟 = 入口、ダンジョン = 門の前、ほか = 地面の上)。 */
    public static BlockPos landing(BlockPos d) {
        for (DungeonSite s : Dungeons.ALL) if (s.inside(d.getX(), d.getY(), d.getZ())) return s.returnPos();
        for (EldaCaves.Cave c : EldaCaves.EVERY)
            if (c.covers(d.getX(), d.getZ()) && d.getY() < WorldShape.height(d.getX(), d.getZ()) - 2) {
                int x = (int) Math.floor(c.x()), z = (int) Math.floor(c.z());
                return new BlockPos(x, WorldShape.standY(x, z), z);
            }
        return new BlockPos(d.getX(), WorldShape.standY(d.getX(), d.getZ()), d.getZ());
    }

    /** 会話の行い ferry:quote(料金と乗れるかを伝える)/ ferry:ride(乗る)。 */
    public static void act(ServerPlayer p, String what) {
        BlockPos to = destination(p);
        if (what.equals("quote")) {
            p.sendSystemMessage(to == null ? Component.translatable("mmmo.ferry.none") : Component.translatable("mmmo.ferry.quote", fee(p)));
            return;
        }
        if (to == null) {
            p.sendSystemMessage(Component.translatable("mmmo.ferry.none"));
            return;
        }
        long fee = fee(p);
        if (!Money.spend(p, fee)) {
            p.sendSystemMessage(Component.translatable("mmmo.ferry.poor", fee));
            return;
        }
        DIED_AT.remove(p.getUUID());
        p.teleportTo(p.serverLevel(), to.getX() + 0.5, to.getY(), to.getZ() + 0.5, p.getYRot(), 0F);
        if (p instanceof FakePlayer) p.moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        p.sendSystemMessage(Component.translatable("mmmo.ferry.done", fee));
    }

}
