package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 砦の破壊モード(依頼者の指示 2026-11-24「砦でのブロック破壊はブロック破壊モードの時しかできず、ブロックは一瞬で破壊可能で、砦の範囲内で飛行もできる」。
 * 依頼者の決定: キーで切り替え・持ち主のクラン・飛行は破壊モードの間だけ)。
 * - 入れるのは、持ち主のクランの人が、攻城戦でない時に、自分の砦の範囲(城壁と塔の外の端まで)に居る時。外へ出る・攻城戦が始まる・クランを外れると切れる。
 * - 入っている間: 砦の飾れる所(Forts.decorSpot)のブロックを一瞬で壊せる(入っていない時は壊せない。Sieges.mayBreak)。飛べる。
 * - 切れた時に飛んでいたら、落ちる傷を受けないよう少しの間ゆっくり落ちる。置くのは今まで通り(モードは要らない)。
 * 状態はメモリだけ(入り直しで切れる)。両側で同じ集合を見る(クライアントは FortBuildPayload で本人の分だけ入る)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class FortBuild {

    /** 入っている人。 */
    private static final Set<UUID> ON = ConcurrentHashMap.newKeySet();
    /** 壊す速さ(一瞬)と、切れた時のゆっくり落ちる長さ(tick)。 */
    public static final float INSTANT = 10000F;
    public static final int SLOW_FALL = 100;

    private FortBuild() {}

    public static boolean active(Player p) {
        return p != null && ON.contains(p.getUUID());
    }

    /** 入れない理由(入れるなら null)。 */
    @javax.annotation.Nullable
    public static String problem(ServerPlayer p) {
        WorldLayout.Fort f = FortLayout.at(p.getBlockX(), p.getBlockZ());
        if (p.level().dimension() != ModDimensions.WORLD || f == null) return "mmmo.fort.build_outside";
        if (Sieges.active(f)) return "mmmo.fort.build_siege";
        if (!Sieges.isOwnerMember(p, f)) return "mmmo.fort.build_owner";
        return null;
    }

    /** キーの合図: 入っていれば切る、でなければ入る(入れない時は理由を出す)。 */
    public static void toggle(ServerPlayer p) {
        if (ON.contains(p.getUUID())) {
            exit(p, "mmmo.fort.build_off");
            return;
        }
        String why = problem(p);
        if (why != null) {
            p.displayClientMessage(Component.translatable(why), true);
            return;
        }
        ON.add(p.getUUID());
        if (!p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
        }
        p.displayClientMessage(Component.translatable("mmmo.fort.build_on"), true);
        PacketDistributor.sendToPlayer(p, new FortBuildPayload(true));
    }

    private static void exit(ServerPlayer p, String message) {
        if (!ON.remove(p.getUUID())) return;
        if (!p.isCreative() && !p.isSpectator()) {
            boolean flying = p.getAbilities().flying;
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            if (flying) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, SLOW_FALL, 0, false, false));
        }
        p.displayClientMessage(Component.translatable(message), true);
        PacketDistributor.sendToPlayer(p, new FortBuildPayload(false));
    }

    /** クライアント: 本人の状態を受け取った(ClientHooks)。 */
    public static void setClient(UUID self, boolean on) {
        if (on) ON.add(self);
        else ON.remove(self);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0 || !ON.contains(p.getUUID())) return;
        if (problem(p) != null) exit(p, "mmmo.fort.build_left");
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ON.remove(event.getEntity().getUUID());
    }

    /** 入っている間、砦の飾れる所のブロックは一瞬で壊れる(両側)。 */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player p = event.getEntity();
        if (!active(p) || event.getPosition().isEmpty()) return;
        WorldLayout.Fort f = FortLayout.at(event.getPosition().get().getX(), event.getPosition().get().getZ());
        if (f != null && Forts.decorSpot(f, event.getPosition().get())) event.setNewSpeed(INSTANT);
    }
}
