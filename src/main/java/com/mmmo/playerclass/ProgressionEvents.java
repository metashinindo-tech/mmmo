package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * プレイヤーの記録を能力値へ反映する経路(入った時・復活した時・次元を移った時)と、死亡の罰。
 * 死亡: 所持品は失わない(keepInventory を有効にする)。経験値を失い(レベルは下がらない)、復活の後しばらく衰弱する。
 * 最寄りの町への帰還は world(P1 手順5〜6)、装備の耐久と修理費は P2(経済)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class ProgressionEvents {

    /** 死んで、まだ復活していないプレイヤー(復活の時に衰弱を付ける)。 */
    private static final Set<UUID> DIED = new HashSet<>();

    private ProgressionEvents() {}

    /** 所持品を失わない(指示書「死亡」)。バニラの決まりに任せるのが一番安全(装飾品枠の Curios も同じ決まりに従う)。 */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        keepInventory(event.getServer());
    }

    /**
     * 倒れた時にも確かめる(2026-12-23)。Essential は世界を開いた後に level.dat の古い決まりをサーバーへ書き戻すので、
     * 始まった時に有効にしても外れ、倒れると持ち物を全部落としていた。持ち物を落とす処理(Player.dropEquipment)はこの出来事の後。
     */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void onDying(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) keepInventory(player.server);
    }

    private static void keepInventory(net.minecraft.server.MinecraftServer server) {
        GameRules.BooleanValue keep = server.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        if (keep.get()) return;
        keep.set(true, server);
        Mmmo.LOGGER.info("keepInventory を有効にした(死亡で所持品を失わない)");
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        DIED.clear();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // P1 から続けているプレイヤーにも初期の防具を 1回だけ渡す(レベルの自動上昇を外したので、装備が無いと体力が素の体だけになる)
            if (Progression.get(player).hasClass()) {
                Progression.fixJobBase(player);
                Progression.giveStarterArmor(player);
                Progression.giveOffhand(player);
            }
            Progression.applyStats(player, false);
            Progression.sync(player);
        }
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) Progression.sync(player);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        long lost = Progression.applyDeathPenalty(player);
        DIED.add(player.getUUID());
        if (lost > 0) player.sendSystemMessage(Component.translatable("mmmo.death_exp_loss", lost));
        // 所持金の 1 割・復活の場所(依頼者の決定 2026-11-13: Wynncraft に合わせる)、未鑑定の装備の一部を落とす(2026-11-28。魂の点は廃止)
        long[] money = new long[1];
        DeathPenalty.apply(player, money);
        if (money[0] > 0) player.sendSystemMessage(Component.translatable("mmmo.death_vel_loss", money[0]));
        int dropped = DeathDrops.onDeath(player);
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, DeathInfoPayload.of(player, money[0], dropped));   // やられた時の画面(2026-12-24)
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DIED.remove(player.getUUID());
        // 死んだ時の衰弱と装備の耐久の減りは無くした(依頼者の決定 2026-11-13: Wynncraft に合わせる)
        Progression.applyStats(player, true);
        Progression.sync(player);
        com.mmmo.economy.TownServices.showBlessing(player);  // 精霊の加護は死んでも残る(印を付け直す)
    }
}
