package com.mmmo.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * スキル(と必殺技)の定義(data/mmmo/rpg/skills/&lt;名前&gt;.json)。動きの「当たりの始まり」の tick に効果が出る(SkillRunner)。
 * 段階(ヒットストップの重さ)は動きの表の grade。
 *
 * @param motion      再生する動き(動きの表の kind が skill の物)
 * @param effect      効果の種類: area(範囲の打撃)、projectile(魔力弾)、spell(Iron's Spells の呪文)
 * @param ultimate    必殺技か(マナの代わりに必殺ゲージを全部使う。クールタイムなし)
 * @param mana        消費マナ
 * @param cooldown    クールタイム(tick)
 * @param scale       威力の倍率(使った側の攻撃力に掛ける。area と projectile)
 * @param radius      範囲の半径(ブロック。area)
 * @param angle       範囲の開き(度。360 で全周。area)
 * @param forward     範囲の中心を前へずらす距離(area)
 * @param lunge       使った時に前へ踏み込む勢い
 * @param launch      当たった相手を浮かせる勢い
 * @param knockback   当たった相手を押し返す強さ
 * @param color       打撃演出と弾の色(0xRRGGBB)
 * @param spell       呪文の ID(spell)
 * @param spellLevel  呪文のレベル(spell)
 * @param status      当てた相手に付ける状態異常(effect = 効果の ID、ticks = 持続)。呪文は、その呪文の傷が当たった時に付ける
 * @param extra       P2b で足した任意の項目(下の Extra。JSON では同じ階層に書く)
 */
public record SkillDef(String motion, String effect, boolean ultimate, float mana, int cooldown, float scale, float radius, float angle,
                       float forward, float lunge, float launch, float knockback, int color, String spell, int spellLevel, Optional<Status> status, Extra extra) {

    /** P2b より前の形(追加の項目なし)。 */
    public SkillDef(String motion, String effect, boolean ultimate, float mana, int cooldown, float scale, float radius, float angle,
                    float forward, float lunge, float launch, float knockback, int color, String spell, int spellLevel, Optional<Status> status) {
        this(motion, effect, ultimate, mana, cooldown, scale, radius, angle, forward, lunge, launch, knockback, color, spell, spellLevel, status, Extra.NONE);
    }

    /**
     * P2b で足した任意の項目(既定値なら今までと同じ動き)。
     *
     * @param backScale 相手の背後から当てた時に、威力へ掛ける倍率(area。1 = なし)
     * @param count     弾の数(projectile。扇の形に撃つ)
     * @param spread    弾と弾の間の角度(度。projectile)
     * @param pierce    弾が相手を貫いて進むか(projectile)
     * @param duration  持続(tick。taunt の引きつけと守りの時間)
     * @param hpCost    使う時に払う体力(最大体力の割合。デザリアのスキルの欠点。体力は 1 より減らない)
     * @param only      使える時の条件と欠点の形(デザリアのスキルの欠点。"" = いつでも、low_hp = 瀕死の間、night = 夜、full_hp = 万全の間、
     *                  store・combo・near・far・recoil・charges・gauge = Flaws の形)
     */
    public record Extra(float backScale, int count, float spread, boolean pierce, int duration,
                        java.util.List<String> requires, String school, String needSchool, int needCount, float hpCost, String only) {
        public static final Extra NONE = new Extra(1F, 1, 0F, false, 0);
        public static final String ONLY_LOW_HP = "low_hp", ONLY_NIGHT = "night", ONLY_FULL_HP = "full_hp";

        /** 欠点なし。 */
        public Extra(float backScale, int count, float spread, boolean pierce, int duration,
                     java.util.List<String> requires, String school, String needSchool, int needCount) {
            this(backScale, count, spread, pierce, duration, requires, school, needSchool, needCount, 0F, "");
        }

        /** 取得条件なし。 */
        public Extra(float backScale, int count, float spread, boolean pierce, int duration) {
            this(backScale, count, spread, pierce, duration, java.util.List.of(), "", "", 0);
        }

        /** 取得条件つきの写し(requires = 前提のスキル、school = このスキルの系統、needSchool の系統を needCount 個)。 */
        public Extra withRequirement(java.util.List<String> requires, String school, String needSchool, int needCount) {
            return new Extra(backScale, count, spread, pierce, duration, java.util.List.copyOf(requires), school, needSchool, needCount, hpCost, only);
        }
    }

    /**
     * 取得条件を満たすか(純関数)。known = もう持っているスキル(クラス・上級職・覚えた物)。
     * 前提のスキル(requires)を全部持ち、needSchool の系統のスキルを needCount 個以上持っていること(両方を併用できる。依頼者の決定 2026-11-12)。
     */
    public boolean unlocked(java.util.Collection<String> known, java.util.function.Function<String, SkillDef> defs) {
        if (!known.containsAll(extra.requires())) return false;
        if (extra.needCount() <= 0) return true;
        int n = 0;
        for (String id : known) {
            SkillDef d = defs.apply(id);
            if (d != null && !extra.needSchool().isEmpty() && extra.needSchool().equals(d.extra().school())) n++;
        }
        return n >= extra.needCount();
    }

    /** 必殺技の型(依頼者の決定 2026-11-12): strike = 一撃、state = 強化状態、field = 設置、summon = 召喚。 */
    public String ultimateType() {
        return switch (effect) {
            case BUFF -> "state";
            case FIELD -> "field";
            case SUMMON -> "summon";
            default -> "strike";
        };
    }

    /** 後ろの項目(状態異常と Extra)をまとめて読む入れ物。RecordCodecBuilder の group が 16 項目までなので、項目はここへ足す。JSON の形は同じ階層のまま。 */
    private record Tail(Optional<Status> status, Extra extra) {}

    private static final com.mojang.serialization.MapCodec<Tail> TAIL = RecordCodecBuilder.mapCodec(i -> i.group(
            Status.CODEC.optionalFieldOf("status").forGetter(Tail::status),
            Codec.floatRange(1F, 10F).optionalFieldOf("back_scale", 1F).forGetter(t -> t.extra().backScale()),
            Codec.intRange(1, 9).optionalFieldOf("count", 1).forGetter(t -> t.extra().count()),
            Codec.floatRange(0F, 90F).optionalFieldOf("spread", 0F).forGetter(t -> t.extra().spread()),
            Codec.BOOL.optionalFieldOf("pierce", false).forGetter(t -> t.extra().pierce()),
            Codec.intRange(0, 20 * 600).optionalFieldOf("duration", 0).forGetter(t -> t.extra().duration()),
            Codec.STRING.listOf().optionalFieldOf("requires", java.util.List.of()).forGetter(t -> t.extra().requires()),
            Codec.STRING.optionalFieldOf("school", "").forGetter(t -> t.extra().school()),
            Codec.STRING.optionalFieldOf("requires_school", "").forGetter(t -> t.extra().needSchool()),
            Codec.intRange(0, 64).optionalFieldOf("requires_count", 0).forGetter(t -> t.extra().needCount()),
            Codec.floatRange(0F, 0.9F).optionalFieldOf("hp_cost", 0F).forGetter(t -> t.extra().hpCost()),
            Codec.STRING.optionalFieldOf("only", "").forGetter(t -> t.extra().only())
    ).apply(i, (status, back, count, spread, pierce, duration, requires, school, needSchool, needCount, hpCost, only) ->
            new Tail(status, new Extra(back, count, spread, pierce, duration, java.util.List.copyOf(requires), school, needSchool, needCount, hpCost, only))));


    /** 付ける状態異常。 */
    public record Status(ResourceLocation effect, int ticks) {
        public static final Codec<Status> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("effect").forGetter(Status::effect),
                Codec.intRange(1, 20 * 60).fieldOf("ticks").forGetter(Status::ticks)
        ).apply(i, Status::new));
    }

    public static final String AREA = "area";
    public static final String PROJECTILE = "projectile";
    public static final String SPELL = "spell";
    /** 挑発: radius ブロック以内の敵の狙いを extra.duration の間だけ自分へ向け、自分に守りの効果(受ける傷 −scale)を付ける(mob/Taunt)。 */
    public static final String TAUNT = "taunt";
    /** 蘇生: radius ブロック以内で一番近い、戦闘不能の仲間を、最大体力 × scale で復帰させる(party/Downed)。 */
    public static final String REVIVE = "revive";
    /** 強化状態(必殺技の型)。本人(radius > 0 なら近くの仲間も)に status の効果を付ける。段階は count。 */
    public static final String BUFF = "buff";
    /** 設置(必殺技の型)。使った場所(forward だけ前)に duration の間の場を置き、FIELD_INTERVAL ごとに半径の中の敵へ 攻撃力 × scale。 */
    public static final String FIELD = "field";
    /** 召喚(必殺技の型)。duration の間、SUMMON_INTERVAL ごとに、本人の半径の中で一番近い敵へ 攻撃力 × scale(P2c は姿の無い従者。実体とモデルは後)。 */
    public static final String SUMMON = "summon";
    public static final int FIELD_INTERVAL = 10, SUMMON_INTERVAL = 20;
    /** 回復(本人と近くの仲間の体力を、最大体力 × scale だけ戻す。P2c のデザリアのスキル)。 */
    public static final String HEAL = "heal";

    public static final Codec<SkillDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("motion").forGetter(SkillDef::motion),
            Codec.STRING.fieldOf("effect").forGetter(SkillDef::effect),
            Codec.BOOL.optionalFieldOf("ultimate", false).forGetter(SkillDef::ultimate),
            Codec.floatRange(0F, 10000F).optionalFieldOf("mana", 0F).forGetter(SkillDef::mana),
            Codec.intRange(0, 20 * 600).optionalFieldOf("cooldown", 0).forGetter(SkillDef::cooldown),
            Codec.floatRange(0F, 100F).optionalFieldOf("scale", 1F).forGetter(SkillDef::scale),
            Codec.floatRange(0F, 32F).optionalFieldOf("radius", 3F).forGetter(SkillDef::radius),
            Codec.floatRange(1F, 360F).optionalFieldOf("angle", 120F).forGetter(SkillDef::angle),
            Codec.floatRange(-8F, 16F).optionalFieldOf("forward", 0F).forGetter(SkillDef::forward),
            Codec.floatRange(-2F, 4F).optionalFieldOf("lunge", 0F).forGetter(SkillDef::lunge),   // 負 = 後ろへ跳ぶ(2026-11-20)
            Codec.floatRange(0F, 4F).optionalFieldOf("launch", 0F).forGetter(SkillDef::launch),
            Codec.floatRange(0F, 8F).optionalFieldOf("knockback", 0.4F).forGetter(SkillDef::knockback),
            Codec.INT.optionalFieldOf("color", 0x9FB4FF).forGetter(SkillDef::color),
            Codec.STRING.optionalFieldOf("spell", "").forGetter(SkillDef::spell),
            Codec.intRange(1, 10).optionalFieldOf("spell_level", 1).forGetter(SkillDef::spellLevel),
            TAIL.forGetter(d -> new Tail(d.status(), d.extra()))
    ).apply(i, (motion, effect, ultimate, mana, cooldown, scale, radius, angle, forward, lunge, launch, knockback, color, spell, spellLevel, tail) ->
            new SkillDef(motion, effect, ultimate, mana, cooldown, scale, radius, angle, forward, lunge, launch, knockback, color, spell, spellLevel, tail.status(), tail.extra())));

    /** 威力(scale)を変えた写し(欠点の蓄積)。 */
    public SkillDef withScale(float newScale) {
        return new SkillDef(motion, effect, ultimate, mana, cooldown, newScale, radius, angle, forward, lunge, launch, knockback, color, spell, spellLevel, status, extra);
    }

    /** 状態異常を付けた写し。 */
    public SkillDef withStatus(String effectPath, int ticks) {
        return new SkillDef(motion, effect, ultimate, mana, cooldown, scale, radius, angle, forward, lunge, launch, knockback, color, spell, spellLevel,
                Optional.of(new Status(ResourceLocation.fromNamespaceAndPath("mmmo", effectPath), ticks)), extra);
    }

    /** 追加の項目を付けた写し。 */
    public SkillDef withExtra(Extra e) {
        return new SkillDef(motion, effect, ultimate, mana, cooldown, scale, radius, angle, forward, lunge, launch, knockback, color, spell, spellLevel, status, e);
    }

    /** 表示名のキー。 */
    public static String nameKey(String id) {
        return "skill.mmmo." + id;
    }

    /** 説明文のキー。 */
    public static String descKey(String id) {
        return "skill.mmmo." + id + ".desc";
    }

    static SkillDef area(String motion, float mana, int cooldown, float scale, float radius, float angle, float forward, float lunge, float launch, float knockback, int color) {
        return new SkillDef(motion, AREA, false, mana, cooldown, scale, radius, angle, forward, lunge, launch, knockback, color, "", 1, Optional.empty());
    }

    static SkillDef ultimateArea(String motion, float scale, float radius, float forward, float launch, float knockback, int color) {
        return new SkillDef(motion, AREA, true, 0F, 0, scale, radius, 360F, forward, 0F, launch, knockback, color, "", 1, Optional.empty());
    }

    static SkillDef projectile(String motion, float mana, int cooldown, float scale, int color) {
        return new SkillDef(motion, PROJECTILE, false, mana, cooldown, scale, 3F, 120F, 0F, 0F, 0F, 0.4F, color, "", 1, Optional.empty());
    }

    static SkillDef taunt(String motion, float mana, int cooldown, float range, int ticks, float reduction) {
        return new SkillDef(motion, TAUNT, false, mana, cooldown, reduction, range, 360F, 0F, 0F, 0F, 0F, 0xE8D9A0, "", 1, Optional.empty(), new Extra(1F, 1, 0F, false, ticks));
    }

    static SkillDef heal(String motion, float mana, int cooldown, float healthRatio, float range) {
        return new SkillDef(motion, HEAL, false, mana, cooldown, healthRatio, range, 360F, 0F, 0F, 0F, 0F, 0xF5B6D6, "", 1, Optional.empty());
    }

    static SkillDef revive(String motion, float mana, int cooldown, float healthRatio, float range) {
        return new SkillDef(motion, REVIVE, false, mana, cooldown, healthRatio, range, 360F, 0F, 0F, 0F, 0F, 0xB6F5C8, "", 1, Optional.empty());
    }

    static SkillDef spell(String motion, float mana, int cooldown, String spell, int level) {
        return new SkillDef(motion, SPELL, false, mana, cooldown, 1F, 3F, 120F, 0F, 0F, 0F, 0.4F, 0x9FB4FF, spell, level, Optional.empty());
    }
}
