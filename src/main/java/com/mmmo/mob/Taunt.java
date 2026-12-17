package com.mmmo.mob;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.party.Downed;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * 挑発(騎士のスキル。P2b)。range ブロック以内の敵の狙いを、ticks の間だけ自分へ向ける。その間、敵が他の相手へ狙いを変えようとしても戻す。
 * 使った本人には守りの効果(mmmo:bulwark。受ける傷を減らす)を同じ時間だけ付ける。
 * 記録はメモリだけ(敵の ID → 引きつけた人と終わりの時刻)。引きつけた人が倒れた・戦闘不能・別の次元へ行った時は、そこで解ける。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Taunt {

    private record Hold(UUID player, long until) {}

    private static final Map<UUID, Hold> HOLDS = new HashMap<>();

    private Taunt() {}

    /** 挑発する。引きつけた敵の数を返す。reduction = 守りの効果の強さ(受ける傷の軽減。0.1 刻み)。 */
    public static int apply(ServerLevel level, LivingEntity caster, double range, int ticks, float reduction) {
        long until = level.getGameTime() + ticks;
        HOLDS.values().removeIf(h -> level.getGameTime() >= h.until());   // 切れた記録を片付ける(倒した敵の分が溜まり続けないように。2026-11-26 の点検で直した)
        int n = 0;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, caster.getBoundingBox().inflate(range), m -> m.isAlive() && m != caster && m.distanceToSqr(caster) <= range * range)) {
            if (mob instanceof net.minecraft.world.entity.OwnableEntity || !(mob instanceof net.minecraft.world.entity.monster.Enemy)) continue;
            HOLDS.put(mob.getUUID(), new Hold(caster.getUUID(), until));
            mob.setTarget(caster);
            n++;
        }
        int amplifier = Math.round(reduction / (float) ModEffects.BULWARK_STEP) - 1;
        if (amplifier >= 0) caster.addEffect(new MobEffectInstance(ModEffects.BULWARK, ticks, amplifier, false, true, true));
        return n;
    }

    /** who が今 敵を引きつけているか(挑発の極意)。 */
    public static boolean taunting(LivingEntity who) {
        if (!(who.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();
        for (Hold h : HOLDS.values()) if (h.player().equals(who.getUUID()) && now < h.until()) return true;
        return false;
    }

    /** 今その敵を引きつけている人(居なければ null)。切れた記録は片付ける。 */
    public static LivingEntity holder(Mob mob) {
        Hold h = HOLDS.get(mob.getUUID());
        if (h == null) return null;
        if (!(mob.level() instanceof ServerLevel level) || level.getGameTime() >= h.until()) {
            HOLDS.remove(mob.getUUID());
            return null;
        }
        net.minecraft.world.entity.Entity found = level.getEntity(h.player());
        // テスト用のプレイヤーは世界の一覧に居ないので、仲間の取り出しと同じ経路でも探す
        if (found == null) found = com.mmmo.party.Parties.find(level.getServer(), h.player());
        if (!(found instanceof LivingEntity who) || who.level() != level || !who.isAlive() || (who instanceof ServerPlayer p && (Downed.is(p) || p.isSpectator()))) {
            HOLDS.remove(mob.getUUID());
            return null;
        }
        return who;
    }

    /** 引きつけられている間は、狙いを引きつけた人へ戻す。 */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || HOLDS.isEmpty()) return;
        LivingEntity who = holder(mob);
        if (who != null && event.getNewAboutToBeSetTarget() != who) event.setNewAboutToBeSetTarget(who);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        HOLDS.clear();
    }
}
