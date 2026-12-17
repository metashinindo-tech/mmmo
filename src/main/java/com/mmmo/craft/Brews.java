package com.mmmo.craft;

import com.mmmo.core.registry.ModEffects;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

/** 薬と料理の効き目を出す(P4)。回復薬 = 最大体力 × power、マナ薬 = 最大マナ × power、治療薬 = 状態異常 6 種を消す。効き目は ModEffects.BOONS。 */
public final class Brews {

    /** 回復薬の回復の音の大きさ(2026-12-06)。 */
    private static final float HEAL_VOLUME = 0.7F;

    private Brews() {}

    public static void apply(ServerPlayer p, RecipeDef.Kind kind, BrewData d) {
        switch (kind) {
            case HEAL -> {
                p.heal(p.getMaxHealth() * d.power());
                p.level().playSound(null, p.blockPosition(), com.mmmo.core.registry.ModSounds.HEAL.get(), SoundSource.PLAYERS, HEAL_VOLUME, 1F);
            }
            case MANA -> {
                MagicData m = MagicData.getPlayerMagicData(p);
                float max = (float) p.getAttributeValue(AttributeRegistry.MAX_MANA);
                m.setMana(Math.min(max, m.getMana() + max * d.power()));
            }
            case CURE -> {
                for (Holder<MobEffect> e : List.<Holder<MobEffect>>of(ModEffects.POISON, ModEffects.BURN, ModEffects.FREEZE, ModEffects.SHOCK, ModEffects.BLEED, ModEffects.STUN))
                    p.removeEffect(e);
            }
            default -> {
            }
        }
        for (BrewData.Boon b : d.boons()) {
            var effect = ModEffects.BOONS.get(b.stat());
            // 料理は大食い(奇行スキル)で長くなる
            int time = kind == RecipeDef.Kind.MEAL ? (int) Math.round(d.duration() * com.mmmo.quirk.Quirks.mealTime(p) * (1 + com.mmmo.passive.Passives.special(p, "meal_time"))) : d.duration();   // 料理上手(パッシブ)
            if (effect != null && d.duration() > 0) p.addEffect(new MobEffectInstance(effect, time, b.pct() - 1, false, false, true));
        }
        if (kind.potion()) p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.6F, 1.1F);
    }
}
