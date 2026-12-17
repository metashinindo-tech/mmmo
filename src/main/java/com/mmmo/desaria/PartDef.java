package com.mmmo.desaria;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;

/**
 * 進化の部品(data/mmmo/rpg/desaria/parts/<名前>.json。tools/gen_desaria.py が書く。JSON だけが正)。
 * 主効果(slot = main)は「条件つきの効果」か「アクティブスキル」(能力値が上がるだけの主効果は作らない: 指示書)。副効果(slot = sub)は常に効く能力値。
 *
 * @param slot     main か sub
 * @param wish     この部品が出る願い
 * @param form     形態(主効果だけ。arms・armor・field)
 * @param cost     進化の予算に対する重さ
 * @param trigger  効く条件(ALWAYS・ON_SKILL・ON_ULTIMATE・ON_HURT・ON_PARRY・ON_DODGE・ON_KILL・LOW_HP・FULL_HP・AURA)
 * @param stats    効いている間に足す量
 * @param duration きっかけの後に効く時間(tick。ON_* だけ)
 * @param radius   領域の半径(AURA だけ。本人と、中に居る同じパーティの仲間に効く)
 * @param skill    覚えるアクティブスキル(data/mmmo/rpg/skills/ の名前。"" = スキルでない)
 */
public record PartDef(String slot, String wish, String form, int cost, String trigger, Map<DesariaStat, Double> stats, int duration, double radius, String skill) {

    public static final String MAIN = "main", SUB = "sub", MASTERY = "mastery";
    /** 契約(デザリア全体の決まり。依頼者の決定 2026-11-16: 欠点はスキルごとでなく全部のデザリアのスキルに掛かる。DesariaSkills.RULES)。 */
    public static final String RULE = "rule";   // mastery = 職の極めの組み替え(playerclass/Mastery。2026-11-16)
    public static final String ALWAYS = "always", ON_SKILL = "on_skill", ON_ULTIMATE = "on_ultimate", ON_HURT = "on_hurt", ON_PARRY = "on_parry",
            ON_DODGE = "on_dodge", ON_KILL = "on_kill", LOW_HP = "low_hp", FULL_HP = "full_hp", AURA = "aura";
    public static final String ARMS = "arms", ARMOR = "armor", FIELD = "field";

    public static final Codec<PartDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("slot").forGetter(PartDef::slot),
            Codec.STRING.fieldOf("wish").forGetter(PartDef::wish),
            Codec.STRING.optionalFieldOf("form", "").forGetter(PartDef::form),
            Codec.intRange(0, 1000).fieldOf("cost").forGetter(PartDef::cost),
            Codec.STRING.optionalFieldOf("trigger", ALWAYS).forGetter(PartDef::trigger),
            Codec.unboundedMap(DesariaStat.CODEC, Codec.doubleRange(0, 10)).optionalFieldOf("stats", Map.of()).forGetter(PartDef::stats),
            Codec.intRange(0, 72000).optionalFieldOf("duration", 0).forGetter(PartDef::duration),
            Codec.doubleRange(0, 64).optionalFieldOf("radius", 0.0).forGetter(PartDef::radius),
            Codec.STRING.optionalFieldOf("skill", "").forGetter(PartDef::skill)
    ).apply(i, PartDef::new));

    public boolean main() {
        return MAIN.equals(slot);
    }

    /** きっかけの後、しばらくだけ効く部品か。 */
    public boolean timed() {
        return trigger.startsWith("on_");
    }
}
