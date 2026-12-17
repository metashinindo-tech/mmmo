package com.mmmo.loot;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.CardStat;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * グラシエの祭壇の主のボスカード(P4。2026-11-15)。形は BossCards と同じ(ジョーカー・強さ BossCards.POWER・決まった 2 行 + 固有効果)。
 * 合流でぶつからないよう BossCards とは別のクラスに置き、BossCards.known・create から引く。
 * 固有効果: 雪豹の女王 = 背後から当てると与える傷 +12%、氷背の大猿の王 = 近くの相手から傷を受けると相手を 2 秒鈍化、買い手の代理人 = 敵を倒して得る所持金 +15%。
 * 数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class GlacieBossCards {

    public static final String LEOPARD = "snow_leopard_queen", APE = "ice_ape_king", AGENT = "coin_agent";
    public static final float LEOPARD_BONUS = 0.12F;
    public static final int APE_SLOW_TICKS = 40, APE_SLOW_LEVEL = 1;
    public static final double APE_RANGE = 4.5;
    public static final double AGENT_VEL = 0.15;

    public static final Map<String, List<CardStat>> LINES = Map.of(
            LEOPARD, List.of(CardStat.SPEED, CardStat.CRIT_DAMAGE),
            APE, List.of(CardStat.HP, CardStat.ATTACK),
            AGENT, List.of(CardStat.COOLDOWN, CardStat.MANA));

    private GlacieBossCards() {}

    /** 攻める側が相手の背後(相手の向きの後ろ半分)に居るか(純関数)。yaw は相手の向き(度)、dx・dz は相手から攻める側へ。 */
    public static boolean fromBehind(float yaw, double dx, double dz) {
        double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw));
        return fx * dx + fz * dz < 0;
    }

    /** 雪豹の女王のカード: 与える傷の倍率(純関数)。 */
    public static float leopardMult(boolean behind) {
        return behind ? 1 + LEOPARD_BONUS : 1F;
    }

    /** 買い手の代理人のカード: 敵を倒して得る所持金の倍率(MmmoMob)。 */
    public static double velScale(ServerPlayer p) {
        return BossCards.has(p, AGENT) ? 1 + AGENT_VEL : 1.0;
    }

    @SubscribeEvent
    public static void onDeal(LivingDamageEvent.Pre event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() == p || !BossCards.has(p, LEOPARD)) return;
        LivingEntity t = event.getEntity();
        com.mmmo.combat.DamageSum.out(t, event.getSource(), (leopardMult(fromBehind(t.getYRot(), p.getX() - t.getX(), p.getZ() - t.getZ())) - 1) * com.mmmo.mob.MobResist.keep(t, com.mmmo.mob.MobResist.BACK));   // 足し算(2026-11-25)
    }

    @SubscribeEvent
    public static void onHurt(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) chill(p, event.getSource());
    }

    /** 氷背の大猿の王のカード: 近くの相手から直に傷を受けたら、相手を鈍らせる。鈍らせたか。 */
    public static boolean chill(ServerPlayer p, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !BossCards.has(p, APE)) return false;
        if (!(source.getEntity() instanceof LivingEntity a) || a == p || source.getDirectEntity() != a || a.distanceTo(p) > APE_RANGE) return false;
        return a.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, APE_SLOW_TICKS, APE_SLOW_LEVEL), p);
    }
}
