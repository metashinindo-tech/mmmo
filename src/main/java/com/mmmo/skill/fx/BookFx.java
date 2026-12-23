package com.mmmo.skill.fx;

import com.mmmo.skill.SkillDef;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 攻撃エフェクト見本帳の 28 案と、スキルごとの割り当て(依頼者の決定 2026-12-23「割り当て任せる、おすすめで」)。サーバーとクライアントの両方で使う。
 * 出し方: 当たった相手の所で出す物は、サーバーが SkillFx の合図の angle に angle(スキル) を入れて送る(通信の形は同じ)。それ以外は SkillShowPayload からクライアントが出す
 * (client/fx/SkillShowRecipes)。絵と動きは client/fx/book。
 */
public final class BookFx {

    /** 案の番号。並びは見本帳のとおり(剣 A〜H、重い打撃 A〜E、短剣 A〜E、槍・弓 A〜E、魔法 A〜E)。 */
    public enum Art {
        SHARD_ARC, SPARK_CUT, LAYER_CUT, WIND_CUT, CRESCENT, SPLASH_CUT, LAP_CUT, FLY_CUT,
        ROCK_MARK, GROUND_POP, WEDGE_BURST, GROUND_WAVE, PRESS_WALL,
        STITCH, FANG, SHADE, VENOM, THOUSAND,
        CORE_PIERCE, DRILL, NEEDLES, DIVE, ARROW_RAIN,
        BLOOM, VOXEL_BALL, PILLAR, BEAM, RUNNER;

        public static Art byOrdinal(int i) {
            return values()[Math.max(0, Math.min(values().length - 1, i))];
        }
    }

    /** SkillFx の合図の angle: BASE + 案の番号。 */
    public static final int BASE = 1000;

    private static final Map<String, Art> MAP = new LinkedHashMap<>();

    static {
        // 戦士・重槍兵・竜槍士・狂戦士(昇竜と天墜の竜槍は今のまま)
        put(Art.DRILL, "spear_pierce", "sniper_ultimate", "hunter_instinct");
        put(Art.LAP_CUT, "spear_sweep", "blade_release", "sword_whirl", "golden_storm");
        put(Art.DIVE, "spear_vault", "dragoon_leap");
        put(Art.CORE_PIERCE, "spear_ultimate", "lancer_charge", "archer_ultimate", "sniper_shot");
        put(Art.PRESS_WALL, "lancer_brace", "shield_charge");
        put(Art.GROUND_WAVE, "lancer_stake", "berserk_rage", "bastion_quake");
        put(Art.SPLASH_CUT, "berserk_frenzy");
        // 騎士・城塞騎士・聖騎士(裁きの輪は今のまま)・双剣士
        put(Art.ROCK_MARK, "shield_bash");
        put(Art.WEDGE_BURST, "riposte", "paladin_smite", "summon_charge");
        put(Art.SHARD_ARC, "sword_ultimate", "dual_flurry", "blade_burst");
        put(Art.CRESCENT, "paladin_mend", "dual_parry", "sword_rising");
        put(Art.LAYER_CUT, "dual_cross", "aerial_slash");
        put(Art.WIND_CUT, "dual_rise", "sword_lunge", "gale_charge");
        put(Art.THOUSAND, "dual_ultimate", "assassin_ultimate", "shadow_ultimate", "knife_rain");
        // 暗殺者(裂け目刺しは今のまま)・影刃・毒術師(毒霧は今のまま)・投刃士
        put(Art.SHADE, "shadow_step", "shade_mark");
        put(Art.VENOM, "venom_edge", "venom_needles", "venom_ultimate");
        put(Art.FANG, "execute", "blade_walk");
        put(Art.STITCH, "shade_flurry");
        // 弓手・狙撃手・狩人(縛り罠は今のまま)
        put(Art.NEEDLES, "triple_shot", "backstep_shot", "hunter_volley", "sniper_volley", "hunter_hound", "ace_card");
        put(Art.ARROW_RAIN, "leap_shot", "arrow_rain");
        put(Art.GROUND_POP, "hunter_blast", "hunter_ultimate", "ground_fissure");
        // 魔導士(ブリザードは今のまま)・大魔導(星降りは今のまま)・魔装士・精霊使い・召喚士・死霊術師・スキルボード
        put(Art.BLOOM, "firebolt", "icicle", "chain_lightning", "gust", "magic_missile", "chip_scatter");
        put(Art.VOXEL_BALL, "explosive_arrow", "firecracker", "ball_lightning", "starburst", "arcane_burst", "necro_burst", "burst_orb", "seven_roll");
        put(Art.PILLAR, "meteor", "thunderstorm", "lightning", "spirit_storm", "thunder_mark", "sunbeam");
        put(Art.BEAM, "ray_of_frost", "mana_release", "magi_release", "charged_cannon");
        put(Art.RUNNER, "frostwave", "ice_spikes", "shockwave", "gravity_fissure");
        put(Art.FLY_CUT, "blade_wave", "sword_wave");
        put(Art.SPARK_CUT, "blaze_rush");
    }

    private BookFx() {}

    private static void put(Art art, String... skills) {
        for (String s : skills) MAP.put(s, art);
    }

    /** スキルの案(割り当てが無ければ null)。 */
    @Nullable
    public static Art of(@Nullable String skill) {
        return skill == null ? null : MAP.get(skill);
    }

    public static Map<String, Art> all() {
        return Collections.unmodifiableMap(MAP);
    }

    /** 合図の angle。割り当てが無ければ fallback。 */
    public static float angle(@Nullable String skill, float fallback) {
        Art a = of(skill);
        return a == null ? fallback : BASE + a.ordinal();
    }

    public static float angle(SkillDef def, float fallback) {
        return angle(com.mmmo.skill.SkillDefs.idOf(def), fallback);
    }

    /** 相手の大きさに合わせた倍率(人の大きさ = 1。0.85〜2.2)。 */
    public static float scaleOf(net.minecraft.world.entity.Entity e) {
        float m = Math.max(e.getBbHeight() / 1.95F, e.getBbWidth() / 0.9F);
        return Math.max(0.85F, Math.min(2.2F, (float) Math.pow(m, 0.7)));
    }

    /** 合図の angle が案の番号か(そうなら案、でなければ null)。 */
    @Nullable
    public static Art read(float angle) {
        int i = Math.round(angle) - BASE;
        return i >= 0 && i < Art.values().length ? Art.byOrdinal(i) : null;
    }
}
