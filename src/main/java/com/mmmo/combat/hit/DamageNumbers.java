package com.mmmo.combat.hit;

import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * ダメージ数値(依頼者の要望 2026-11-11)。実際に減った量をサーバーが決め、見える人へ送る。描画はクライアント(client/fx/DamageNumberFx)。
 * 種類: プレイヤーが与えた傷(白)、そのクリティカル(金・大きく)、敵の継続の傷(灰・小さく)、プレイヤーが受けた傷(赤・本人だけ)。それ以外は出さない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class DamageNumbers {

    /** 数値の種類(通信では番号)。 */
    public enum Kind { DEALT, CRIT, DOT, TAKEN }

    /** テスト用: 最後に送った数値。 */
    private static volatile DamageNumberPayload last;

    private DamageNumbers() {}

    /** 種類を決める(純関数に近い。クリティカルかは呼ぶ側が渡す)。出さないなら null。 */
    public static Kind classify(DamageSource source, LivingEntity target, boolean crit) {
        if (target instanceof Player) return Kind.TAKEN;
        if (source.getEntity() instanceof Player) return crit ? Kind.CRIT : Kind.DEALT;
        if (source.getEntity() == null && target instanceof MmmoMob) return Kind.DOT;
        return null;
    }

    /** ほかの処理(打撃演出・依頼)の後に見る。減った量が 0 なら出さない。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        float amount = event.getNewDamage();
        if (target.level().isClientSide || amount <= 0F) return;
        Kind kind = classify(event.getSource(), target, Crit.wasCrit(target));
        if (kind == null) return;
        Vec3 at = target.position().add(0, target.getBbHeight() + 0.25, 0);
        DamageNumberPayload payload = new DamageNumberPayload(target.getId(), at.x, at.y, at.z, amount, kind.ordinal());
        last = payload;
        if (kind == Kind.TAKEN) {
            if (target instanceof ServerPlayer player && player.connection != null) PacketDistributor.sendToPlayer(player, payload);
        } else {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(target, payload);
        }
    }

    /** テスト用: 最後に送った数値(まだ無ければ null)。 */
    public static DamageNumberPayload lastSent() {
        return last;
    }
}
