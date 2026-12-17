package com.mmmo.mob.status;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 眠気と眠り(仮面の大梟の眠りの仮面の鱗粉。依頼者の選択 2026-11-26「鱗粉を浴び続けると眠り、仲間が殴って起こす」)。
 * 鱗粉を浴びるたびに眠気が 1 つ溜まり(KEEP の間浴びないと 1 つずつ抜ける)、MAX で眠る。眠っている間は気絶(STUN)と同じに動けず、技も使えない。
 * 起きる: 仲間が近く(WAKE_R・前の扇 WAKE_HALF)で攻撃する(振るだけでよい。傷は入らない)・仲間に殴られる(傷は入らない)・敵の攻撃を受ける・SLEEP_TICKS が過ぎる。
 * 入る経路は add → sleep、解く経路は wake と時間切れ(STUN が切れる)。数値は私の判断。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Drowse {

    public static final int MAX = 3, KEEP = 60, SLEEP_TICKS = 120, SIGN_EVERY = 20;
    public static final double WAKE_R = 3.5, WAKE_HALF = 70;
    public static final int COLOR = 0x7854A4;

    /** 眠気の数と、最後に溜まった時刻。 */
    private static final Map<LivingEntity, long[]> STACKS = new WeakHashMap<>();
    /** 眠っている物と、起きる時刻。 */
    private static final Map<LivingEntity, Long> ASLEEP = new WeakHashMap<>();

    private Drowse() {}

    /** 眠気を 1 つ足す。MAX で眠る。眠った時 true。 */
    public static boolean add(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel sl) || !e.isAlive() || asleep(e) || (e instanceof ServerPlayer sp && com.mmmo.party.Downed.is(sp))) return false;
        long now = sl.getGameTime();
        long[] s = STACKS.computeIfAbsent(e, k -> new long[] {0, now});
        s[0] = Math.max(0, s[0] - (now - s[1]) / KEEP) + 1;
        s[1] = now;
        if (s[0] >= MAX) {
            STACKS.remove(e);
            sleep(e);
            return true;
        }
        MobFx.play(sl, MobFx.Kind.DROWSE, e.position().add(0, e.getBbHeight() + 0.3, 0), (float) s[0], 0.4 + 0.2 * s[0], COLOR);
        if (e instanceof ServerPlayer p) p.displayClientMessage(Component.translatable("mmmo.drowse.heavy", s[0], MAX), true);
        return false;
    }

    public static int stacks(LivingEntity e) {
        long[] s = STACKS.get(e);
        if (s == null) return 0;
        return (int) Math.max(0, s[0] - (e.level().getGameTime() - s[1]) / KEEP);
    }

    public static void sleep(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel sl)) return;
        ASLEEP.put(e, sl.getGameTime() + SLEEP_TICKS);
        e.addEffect(new MobEffectInstance(ModEffects.STUN, SLEEP_TICKS, 0, false, false, true));
        MobFx.play(sl, MobFx.Kind.SLEEP, e.position().add(0, e.getBbHeight() + 0.2, 0), SLEEP_TICKS, 0.8, COLOR);
        sl.playSound(null, e.getX(), e.getY(), e.getZ(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_RESONATE, net.minecraft.sounds.SoundSource.HOSTILE, 1.2F, 0.5F);
        if (e instanceof ServerPlayer p) {
            p.displayClientMessage(Component.translatable("mmmo.drowse.sleep"), false);
            for (ServerPlayer o : sl.getPlayers(q -> q != p && q.distanceToSqr(p) < 48 * 48))
                o.displayClientMessage(Component.translatable("mmmo.drowse.sleep_other", p.getDisplayName()), false);
        }
    }

    public static boolean asleep(LivingEntity e) {
        Long until = ASLEEP.get(e);
        if (until == null) return false;
        if (!e.isAlive() || e.level().getGameTime() >= until || !e.hasEffect(ModEffects.STUN)) {
            ASLEEP.remove(e);
            return false;
        }
        return true;
    }

    /** 起こす(by = 起こした仲間。null なら敵の攻撃など)。眠っていなければ何もしない。 */
    public static boolean wake(LivingEntity e, @Nullable Player by) {
        if (!asleep(e)) return false;
        ASLEEP.remove(e);
        STACKS.remove(e);
        e.removeEffect(ModEffects.STUN);
        if (e.level() instanceof ServerLevel sl) {
            MobFx.play(sl, MobFx.Kind.WAKE, e.position().add(0, e.getBbHeight() + 0.2, 0), 0F, 0.8, COLOR);
            sl.playSound(null, e.getX(), e.getY(), e.getZ(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, net.minecraft.sounds.SoundSource.PLAYERS, 1.2F, 1.4F);
        }
        if (e instanceof ServerPlayer p) p.displayClientMessage(Component.translatable("mmmo.drowse.wake"), true);
        if (by instanceof ServerPlayer w) w.displayClientMessage(Component.translatable("mmmo.drowse.woke", e.getDisplayName()), true);
        return true;
    }

    /** 攻撃を振った(combat/motion/MmmoAttackAnimation の当たりの始め): 前の近くで眠っている仲間を起こす。起こした数。 */
    public static int onSwing(Player p) {
        if (ASLEEP.isEmpty()) return 0;
        Vec3 face = Vec3.directionFromRotation(0, p.getYRot());
        int n = 0;
        for (LivingEntity e : new ArrayList<>(ASLEEP.keySet())) {
            if (e == p || e.level() != p.level() || e.distanceToSqr(p) > WAKE_R * WAKE_R) continue;
            Vec3 d = new Vec3(e.getX() - p.getX(), 0, e.getZ() - p.getZ());
            if (d.lengthSqr() > 0.04 && d.normalize().dot(face) < Math.cos(Math.toRadians(WAKE_HALF))) continue;
            if (wake(e, p)) n++;
        }
        return n;
    }

    /** 仲間に殴られた(バニラの攻撃): 傷は入れず起こす。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent event) {
        if (event.getTarget() instanceof LivingEntity e && e instanceof Player && event.getEntity() != e && asleep(e)) {
            wake(e, event.getEntity());
            event.setCanceled(true);
        }
    }

    /** 傷を受けた: 仲間からなら傷は入れずに起こす。敵の攻撃なら起きる(傷はそのまま)。持続の傷(燃焼など)では起きない。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide || !asleep(e)) return;
        Entity src = event.getSource().getEntity();
        if (src == null || src == e) return;
        if (src instanceof Player p && e instanceof Player) {
            wake(e, p);
            event.setCanceled(true);
            return;
        }
        wake(e, null);
    }

    /** 眠っている間の印(頭の上の粒)。 */
    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (ASLEEP.isEmpty()) return;
        for (LivingEntity e : new ArrayList<>(ASLEEP.keySet())) {
            if (!asleep(e) || !(e.level() instanceof ServerLevel sl) || e.tickCount % SIGN_EVERY != 0) continue;
            MobFx.play(sl, MobFx.Kind.DROWSE, e.position().add(0, e.getBbHeight() + 0.3, 0), MAX, 0.9, COLOR);
        }
    }
}
