package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import com.mmmo.mob.status.StatusEffect;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 状態効果の登録簿。足したら、名前(effect.mmmo.&lt;名前&gt;)と絵(textures/mob_effect/&lt;名前&gt;.png、tools/gen_items.py)も足す。 */
public final class ModEffects {

    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Mmmo.MOD_ID);

    /** 死亡の後の衰弱で下がる攻撃力の割合(私の判断: 2 割)。 */
    public static final double DEATH_FATIGUE_ATTACK = -0.2;

    /** 死亡の後の衰弱(一定時間、攻撃力が下がる)。長さは playerclass/Progression.DEATH_FATIGUE_TICKS。 */
    public static final DeferredHolder<MobEffect, MobEffect> DEATH_FATIGUE = EFFECTS.register("death_fatigue",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x6B5A7A) {}
                    .addAttributeModifier(Attributes.ATTACK_DAMAGE, Mmmo.id("effect.death_fatigue"), DEATH_FATIGUE_ATTACK, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));

    /** 瞑想で上がるマナの回復の 1 段ぶんの上げ幅。効果の強さ(amplifier)a で 1 + 0.5 × (a + 1) 倍(2 倍は a = 1)。 */
    public static final double MEDITATION_REGEN_STEP = 0.5;

    /** 倍率(1.5 倍、2 倍…)から効果の強さ。1 倍以下は -1(付けない)。 */
    public static int meditationAmplifier(float multiplier) {
        return (int) Math.round((multiplier - 1.0) / MEDITATION_REGEN_STEP) - 1;
    }

    /** 瞑想(杖の強攻撃の後)。Iron's Spells のマナの回復(mana_regen)を上げる。長さは武器の定義(combat/weapon/WeaponDef.ManaRegen)。 */
    public static final DeferredHolder<MobEffect, MobEffect> MEDITATION = EFFECTS.register("meditation",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x4678E6) {}
                    .addAttributeModifier(AttributeRegistry.MANA_REGEN, Mmmo.id("effect.meditation"), MEDITATION_REGEN_STEP, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));

    /** 守り(騎士の挑発)の 1 段ぶんの軽減。効果の強さ(amplifier)a で 0.1 × (a + 1)(3 割は a = 2)。 */
    public static final double BULWARK_STEP = 0.1;

    /** 守り(騎士の挑発の間)。受ける傷の軽減(mmmo:damage_reduction)を足す。 */
    public static final DeferredHolder<MobEffect, MobEffect> BULWARK = EFFECTS.register("bulwark",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xC9B98A) {}
                    .addAttributeModifier(com.mmmo.core.registry.ModAttributes.DAMAGE_REDUCTION, Mmmo.id("effect.bulwark"), BULWARK_STEP, AttributeModifier.Operation.ADD_VALUE));

    /** 高揚 1 段ごとの攻撃力・呪文の強さの上乗せ。 */
    public static final double FERVOR_STEP = 0.1;

    /** 高揚(強化状態の必殺技)。攻撃力と呪文の強さを上げる。 */
    public static final DeferredHolder<MobEffect, MobEffect> FERVOR = EFFECTS.register("fervor",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xE8A040) {}
                    .addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, Mmmo.id("effect.fervor"), FERVOR_STEP, AttributeModifier.Operation.ADD_MULTIPLIED_BASE)
                    .addAttributeModifier(AttributeRegistry.SPELL_POWER, Mmmo.id("effect.fervor_spell"), FERVOR_STEP, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));

    /** 寝不足の移動の速さと攻撃力・呪文の強さの下げ幅(依頼者の指示 2026-11-15: 移動速度 1 割・攻撃 1 割)。 */
    public static final double SLEEPY_STEP = -0.1;

    /** 寝不足(宿屋で休まずにいると。economy/Inn)。 */
    public static final DeferredHolder<MobEffect, MobEffect> SLEEPY = EFFECTS.register("sleepy",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x5A64A0) {}
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, Mmmo.id("effect.sleepy_speed"), SLEEPY_STEP, AttributeModifier.Operation.ADD_MULTIPLIED_BASE)
                    .addAttributeModifier(Attributes.ATTACK_DAMAGE, Mmmo.id("effect.sleepy_attack"), SLEEPY_STEP, AttributeModifier.Operation.ADD_MULTIPLIED_BASE)
                    .addAttributeModifier(AttributeRegistry.SPELL_POWER, Mmmo.id("effect.sleepy_spell"), SLEEPY_STEP, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));

    /** 無重(デザリアの権能。2026-11-20): 0 = 壁を歩ける(壁に向かって進むと登る)、1 = それに加えて空中に立てる。動きはクライアント(client/fx/WallWalk)。 */
    public static final DeferredHolder<MobEffect, MobEffect> WEIGHTLESS = EFFECTS.register("weightless",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xB8E0FF) {});

    /** 湯治(グラシエのヴァルメ。economy/GlacieTownServices)。体力が少しずつ戻り、凍えにかからない。 */
    public static final DeferredHolder<MobEffect, MobEffect> HOT_SPRING = EFFECTS.register("hot_spring", com.mmmo.economy.GlacieTownServices.HotSpring::new);
    /** 精霊の加護(シルヴァラの巨木に祈る)。倒した敵の経験値と装備の落とし物の確率が上がる。効き目は economy/TownServices.blessScale が見る(これは画面の印)。 */
    /** カジノ限定の薬(2026-11-21。倍率と長さは casino/Casino。絵は tools/gen_casino.py): 知恵の秘薬 = 経験値、幸運の秘薬 = 装備の落とし物。 */
    public static final DeferredHolder<MobEffect, MobEffect> CASINO_WISDOM = EFFECTS.register("casino_wisdom", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x5A82E6) {});
    public static final DeferredHolder<MobEffect, MobEffect> CASINO_FORTUNE = EFFECTS.register("casino_fortune", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x58B868) {});
    /** 祝祭の秘薬(経験値 × Casino.FEST_SCALE。依頼者の指示 2026-12-02: 経験値の催しを廃止して、その効果を 10 分の薬に)。 */
    public static final DeferredHolder<MobEffect, MobEffect> CASINO_FEST = EFFECTS.register("casino_fest", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xE0A040) {});
    public static final DeferredHolder<MobEffect, MobEffect> SPIRIT_BLESSING = EFFECTS.register("spirit_blessing",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x9BE07A) {});
    /** 恵み(地域の恵みの間に、その地域に入ると付く。恵みが終わるまで続き、死ぬと消える。依頼者の指示 2026-11-15)。倍率は world/event/WorldEvents の恵みの定義。 */
    public static final DeferredHolder<MobEffect, MobEffect> BLESSING = EFFECTS.register("blessing", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x8CCB5E) {});

    // ---- 状態異常(mob/status)。凍結は移動 -6 割・攻撃の速さ -3 割、スタンは移動を止める
    public static final DeferredHolder<MobEffect, MobEffect> POISON = EFFECTS.register("poison", () -> new StatusEffect(StatusEffect.Kind.POISON, 0x5DA03A));
    public static final DeferredHolder<MobEffect, MobEffect> BURN = EFFECTS.register("burn", () -> new StatusEffect(StatusEffect.Kind.BURN, 0xE8642A));
    public static final DeferredHolder<MobEffect, MobEffect> FREEZE = EFFECTS.register("freeze", () -> new StatusEffect(StatusEffect.Kind.FREEZE, 0x8FD3F0)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, Mmmo.id("effect.freeze.speed"), -0.6, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.ATTACK_SPEED, Mmmo.id("effect.freeze.attack_speed"), -0.3, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    public static final DeferredHolder<MobEffect, MobEffect> SHOCK = EFFECTS.register("shock", () -> new StatusEffect(StatusEffect.Kind.SHOCK, 0xF2E14C));
    public static final DeferredHolder<MobEffect, MobEffect> BLEED = EFFECTS.register("bleed", () -> new StatusEffect(StatusEffect.Kind.BLEED, 0xB0202A));
    public static final DeferredHolder<MobEffect, MobEffect> STUN = EFFECTS.register("stun", () -> new StatusEffect(StatusEffect.Kind.STUN, 0xD8C8A0)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, Mmmo.id("effect.stun.speed"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    // ---- 澱の守り(ニガヨモの調薬所の澱薬。依頼者の決定 2026-11-15)。付いている間、その状態異常が付かない(mob/status/Statuses.apply)
    public static final DeferredHolder<MobEffect, MobEffect> WARD_POISON = EFFECTS.register("ward_poison", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x6EA846) {});
    public static final DeferredHolder<MobEffect, MobEffect> WARD_BLEED = EFFECTS.register("ward_bleed", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xC84650) {});
    public static final DeferredHolder<MobEffect, MobEffect> WARD_STUN = EFFECTS.register("ward_stun", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xE6D696) {});

    // ---- 薬と料理の効き目(P4 の生産)。効果の強さ a で (a + 1)%。割合の物は掛け算、確率・軽減・クリティカル倍率は足し算(0.01 × (a + 1))
    /** 効き目の 1 段ぶん(1%)。 */
    public static final double BOON_STEP = 0.01;

    /** 能力値の種類ごとの効き目(回復量とクールタイムは無い)。名前は effect.mmmo.boon_&lt;能力値&gt;。 */
    public static final java.util.Map<com.mmmo.core.balance.CardStat, DeferredHolder<MobEffect, MobEffect>> BOONS = boons();

    private static java.util.Map<com.mmmo.core.balance.CardStat, DeferredHolder<MobEffect, MobEffect>> boons() {
        java.util.Map<com.mmmo.core.balance.CardStat, DeferredHolder<MobEffect, MobEffect>> out = new java.util.EnumMap<>(com.mmmo.core.balance.CardStat.class);
        for (com.mmmo.core.balance.CardStat s : com.mmmo.core.balance.CardStat.values()) {
            if (s == com.mmmo.core.balance.CardStat.HEAL || s == com.mmmo.core.balance.CardStat.COOLDOWN) continue;
            String name = "boon_" + s.getSerializedName();
            out.put(s, EFFECTS.register(name, () -> boon(s, name)));
        }
        return java.util.Collections.unmodifiableMap(out);
    }

    private static MobEffect boon(com.mmmo.core.balance.CardStat s, String name) {
        MobEffect e = new MobEffect(MobEffectCategory.BENEFICIAL, switch (s.suit()) {
            case SPADE -> 0xE06040;
            case CLUB -> 0x60A050;
            case HEART -> 0xE070A0;
            default -> 0x50A0E0;
        }) {};
        net.minecraft.resources.ResourceLocation id = Mmmo.id("effect." + name);
        AttributeModifier.Operation mul = AttributeModifier.Operation.ADD_MULTIPLIED_BASE, add = AttributeModifier.Operation.ADD_VALUE;
        return switch (s) {
            case ATTACK -> e.addAttributeModifier(Attributes.ATTACK_DAMAGE, id, BOON_STEP, mul);
            case SPELL -> e.addAttributeModifier(AttributeRegistry.SPELL_POWER, id, BOON_STEP, mul);
            case CRIT_CHANCE -> e.addAttributeModifier(ModAttributes.CRIT_CHANCE, id, BOON_STEP, add);
            case CRIT_DAMAGE -> e.addAttributeModifier(ModAttributes.CRIT_DAMAGE, id, BOON_STEP, add);
            case HP -> e.addAttributeModifier(Attributes.MAX_HEALTH, id, BOON_STEP, mul);
            case REDUCTION -> e.addAttributeModifier(ModAttributes.DAMAGE_REDUCTION, id, BOON_STEP, add);
            case MANA -> e.addAttributeModifier(AttributeRegistry.MAX_MANA, id, BOON_STEP, mul);
            case MANA_REGEN -> e.addAttributeModifier(AttributeRegistry.MANA_REGEN, id, BOON_STEP, mul);
            case EVASION -> e.addAttributeModifier(ModAttributes.EVASION, id, BOON_STEP, add);
            case SPEED -> e.addAttributeModifier(Attributes.MOVEMENT_SPEED, id, BOON_STEP, mul);
            default -> e;
        };
    }

    private ModEffects() {}
}
