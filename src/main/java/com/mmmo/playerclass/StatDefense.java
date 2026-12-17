package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModAttributes;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * 敏捷(回避率)。能力値 mmmo:evasion を、プレイヤーが受ける傷の最後に掛ける。防御(mmmo:damage_reduction)は受ける傷の軽減の枠(DamageSum)に足す(2026-12-08)。
 * 回避は攻撃(相手のいる傷)にだけ出て、かわすと傷を evadeCut(9 割)減らす。回避の操作とは別。ガードとパリィで消えた傷には掛からない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class StatDefense {

    private StatDefense() {}

    /**
     * 受ける傷(純関数)。
     *
     * @param attack 攻撃か(相手のいる傷)。攻撃でなければ回避は出ない
     * @param roll   回避の乱数(0〜1)。evade より小さければかわす
     */
    public static float reduce(float damage, double reduction, double evade, double evadeCut, boolean attack, double roll) {
        double d = damage;
        if (attack && roll < evade) d *= 1.0 - evadeCut;
        return (float) Math.max(0.0, d * (1.0 - reduction));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide || event.getNewDamage() <= 0F) return;
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        double evade = player.getAttributeValue(ModAttributes.EVASION);
        if (evade <= 0) return;
        Entity attacker = source.getEntity();
        boolean attack = attacker != null && attacker != player;
        event.setNewDamage(reduce(event.getNewDamage(), 0, evade, Baseline.data().growth().stats().evadeCut(), attack, player.getRandom().nextDouble()));
    }
}
