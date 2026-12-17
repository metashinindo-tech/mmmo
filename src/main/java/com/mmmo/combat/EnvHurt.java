package com.mmmo.combat;

import com.mmmo.Mmmo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Set;

/**
 * プレイヤーが受けるバニラの固定の傷を、体力の割合にする(依頼者の決定 2026-12-14「バニラと同じ割合」)。
 * バニラの傷は体力 20 が前提なので、傷 × 最大体力 ÷ VANILLA_HP にする(炎上 1 秒に 5%・溶岩 0.5 秒に 20%・落下 1 マスに 5%・毒 1.25 秒に 5%・溺れ 1 秒に 10%)。
 * 対象: 炎上・火・溶岩・マグマの床・焚き火、毒(neoforge:poison)・衰弱、落下・溺れ・窒息・サボテン・凍え(奈落は対象外)。
 * 本作のコードが自分で決めた量でこれらの種類の傷を与える所(状態異常・技・仕掛け)は {@link #own} を通し、掛けない。
 * 毒はバニラと同じく体力 1 で止める。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class EnvHurt {

    /** バニラの傷の前提の体力。 */
    public static final float VANILLA_HP = 20F;

    /** 体力の割合にする傷の種類(毒は別。バニラの毒は MAGIC の傷なので、毒にかかっている時だけ)。 */
    public static final Set<ResourceKey<DamageType>> TYPES = Set.of(
            DamageTypes.ON_FIRE, DamageTypes.IN_FIRE, DamageTypes.LAVA, DamageTypes.HOT_FLOOR, DamageTypes.CAMPFIRE,
            DamageTypes.WITHER,
            DamageTypes.FALL, DamageTypes.DROWN, DamageTypes.IN_WALL, DamageTypes.CACTUS, DamageTypes.FREEZE);

    /** 本作のコードが傷を与えている最中か(入れ子の数)。 */
    private static int own;

    private EnvHurt() {}

    /** 本作のコードが決めた量の傷(体力の割合にしない)。 */
    public static boolean own(LivingEntity e, DamageSource source, float amount) {
        own++;
        try {
            return e.hurt(source, amount);
        } finally {
            own--;
        }
    }

    /**
     * バニラの毒の傷か。NeoForge では毒の効果は neoforge:poison の傷(`NeoForgeMod.POISON_DAMAGE`)を与える(1.21.1 の PoisonMobEffect を jar で確かめた 2026-12-14)。
     * その種類が無い時だけ MAGIC に戻るので、MAGIC の傷・攻めた者なし・毒にかかっている時も毒と見る。
     */
    public static boolean poison(LivingEntity e, DamageSource source) {
        if (source.is(net.neoforged.neoforge.common.NeoForgeMod.POISON_DAMAGE)) return true;
        return source.is(DamageTypes.MAGIC) && source.getEntity() == null && e.hasEffect(MobEffects.POISON);
    }

    /** 体力の割合にした後の傷(純関数に近い。対象でなければそのまま)。 */
    public static float scaled(LivingEntity e, DamageSource source, float amount) {
        if (!(e instanceof ServerPlayer) || own > 0) return amount;
        boolean poison = poison(e, source);
        if (!poison && TYPES.stream().noneMatch(source::is)) return amount;
        float out = amount * e.getMaxHealth() / VANILLA_HP;
        if (poison) out = Math.min(out, Math.max(0F, e.getHealth() - 1F));   // 毒は体力 1 で止める(バニラと同じ)
        return out;
    }

    /** ほかの補正(軽減・奇行の落下など)より先に。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        float a = event.getAmount(), b = scaled(event.getEntity(), event.getSource(), a);
        if (b != a) event.setAmount(b);
    }
}
