package com.mmmo.playerclass;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * 上級職の定義(data/mmmo/rpg/jobs/&lt;名前&gt;.json)。P2b は仕組みとデータの形だけ(スキル・必殺技・転職試練の中身は P4)。
 * 武器・体力・マナなどは基本職(ClassDef)のまま。上級職が持つのは、枠へ足すスキルと必殺技の差し替え。
 *
 * @param base         基本職(data/mmmo/rpg/classes/ の名前)。この基本職のプレイヤーだけが就ける
 * @param advanceLevel 就けるレベル
 * @param trial        先に終えておく転職試練の依頼(空 = なし)
 * @param skills       ジョブ固有のスキル(基本 2 つ)。枠の後ろへ入る
 * @param ultimate     必殺技(空 = 基本職のまま)
 * @param stats        能力値の伸び方(割合。マイナスあり。名前は STAT_*。Progression.applyStats が掛ける。依頼者の決定 2026-11-14)
 * @param trait        職の特性(playerclass/JobTraits。空 = なし)
 */
public record JobDef(String base, int advanceLevel, String trait, String trial, List<String> skills, String ultimate, java.util.Map<String, Float> stats) {

    /** 能力値の名前。 */
    public static final String STAT_ATTACK = "attack", STAT_SPELL = "spell", STAT_HP = "hp", STAT_MANA = "mana", STAT_CRIT_CHANCE = "crit_chance",
            STAT_CRIT_DAMAGE = "crit_damage", STAT_REDUCTION = "reduction", STAT_EVASION = "evasion", STAT_SPEED = "speed", STAT_MANA_REGEN = "mana_regen";

    /** 前の形(能力値と特性なし)。 */
    public JobDef(String base, int advanceLevel, String trial, List<String> skills, String ultimate) {
        this(base, advanceLevel, "", trial, skills, ultimate, java.util.Map.of());
    }

    /** 能力値(無ければ 0)。 */
    public float stat(String name) {
        return stats.getOrDefault(name, 0F);
    }

    /** base がこれなら、どの基本職からでも就ける(レアジョブ。依頼者の指示 2026-11-17)。 */
    public static final String ANY_BASE = "any";

    /** この基本職から就けるか。 */
    public boolean fits(String classId) {
        return ANY_BASE.equals(base) ? !classId.isEmpty() : base.equals(classId);
    }

    /** 就けるレベルの既定値(指示書「上級職」)。 */
    public static final int ADVANCE_LEVEL = 30;
    /** スキル枠の数。 */
    public static final int SLOTS = 4;

    public static final Codec<JobDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("base").forGetter(JobDef::base),
            Codec.intRange(1, 1000).optionalFieldOf("advance_level", ADVANCE_LEVEL).forGetter(JobDef::advanceLevel),
            Codec.STRING.optionalFieldOf("trial", "").forGetter(JobDef::trial),
            Codec.STRING.listOf(0, SLOTS).optionalFieldOf("skills", List.of()).forGetter(JobDef::skills),
            Codec.STRING.optionalFieldOf("ultimate", "").forGetter(JobDef::ultimate),
            Codec.unboundedMap(Codec.STRING, Codec.floatRange(-0.9F, 5F)).optionalFieldOf("stats", java.util.Map.of()).forGetter(JobDef::stats),
            Codec.STRING.optionalFieldOf("trait", "").forGetter(JobDef::trait)
    ).apply(i, (base, lv, trial, skills, ult, stats, trait) -> new JobDef(base, lv, trait, trial, skills, ult, stats)));

    /** 上級職なし。 */
    public static final JobDef NONE = new JobDef("", ADVANCE_LEVEL, "", List.of(), "");

    /** 表示名のキー(job.mmmo.&lt;名前&gt;)。 */
    public static String nameKey(String jobId) {
        return "job.mmmo." + jobId;
    }

    /**
     * 枠のスキルの並び(純関数。長さは SLOTS)。4 つの枠は全部付け外しできる(依頼者の指示 2026-11-22。前は固有スキルが変えられない枠)。
     * equipped の前から SLOTS 個を使う。固有スキル(fixed)か覚えたスキル(learned)でない物・重なり・上級職での基本職のスキルは空き("")。
     */
    public static List<String> skills(ClassDef c, JobDef job, List<String> equipped, List<String> learned) {
        List<String> uniq = fixed(c, job);
        List<String> out = new ArrayList<>();
        for (int k = 0; k < SLOTS; k++) {
            String s = k < equipped.size() ? equipped.get(k) : "";
            boolean baseInJob = !job.skills().isEmpty() && c.skills().contains(s) && !uniq.contains(s);   // 上級職では基本職のスキルは入れない
            out.add(!s.isEmpty() && (uniq.contains(s) || learned.contains(s)) && !baseInJob && !out.contains(s) ? s : "");
        }
        return List.copyOf(out);
    }

    /**
     * 固有スキル(純関数)。上級職に就いていれば上級職の固有スキルだけ(基本職のスキルは消える: 依頼者の指示 2026-11-14)、無ければ基本職の固有スキル。
     * 覚えなくても使え、忘れられない。枠への付け外しはできる(依頼者の指示 2026-11-22。前は変えられない枠)。
     */
    public static List<String> fixed(ClassDef c, JobDef job) {
        int keep = job.skills().isEmpty() ? Math.min(c.skills().size(), SLOTS) : 0;
        List<String> out = new ArrayList<>(c.skills().subList(0, keep));
        for (String s : job.skills()) if (out.size() < SLOTS && !out.contains(s)) out.add(s);
        return List.copyOf(out);
    }

    /**
     * 固有スキルが変わった時(クラス・上級職を変えた)の枠の並び(純関数)。前の固有スキルで今は無い物を外し、新しい固有スキルで枠に無い物を空いた枠へ入れる(空きが無ければ後ろ)。
     */
    public static List<String> swapUniques(List<String> equipped, List<String> before, List<String> after) {
        List<String> out = new ArrayList<>(equipped);
        while (out.size() < SLOTS) out.add("");
        out.replaceAll(s -> before.contains(s) && !after.contains(s) ? "" : s);
        for (String s : after) {
            if (out.contains(s)) continue;
            int hole = -1;
            for (int k = 0; k < SLOTS; k++) if (out.get(k).isEmpty()) { hole = k; break; }
            if (hole >= 0) out.set(hole, s);
            else out.add(s);
        }
        return List.copyOf(out);
    }

    /** 必殺技(純関数)。上級職が持てばそれ、無ければ基本職の物。 */
    public static String ultimate(ClassDef c, JobDef job) {
        return job.ultimate().isEmpty() ? c.ultimate() : job.ultimate();
    }

    /** 就けない理由。 */
    public enum Problem { NONE, UNKNOWN, WRONG_CLASS, LOW_LEVEL, TRIAL }

    /** 就けるか(純関数)。trialDone = 転職試練の依頼を終えているか(trial が空なら見ない)。 */
    public static Problem problem(PlayerRpg r, JobDef job, boolean trialDone) {
        if (job == null || job.base().isEmpty()) return Problem.UNKNOWN;
        if (!job.fits(r.classId())) return Problem.WRONG_CLASS;
        if (r.level() < job.advanceLevel()) return Problem.LOW_LEVEL;
        if (!job.trial().isEmpty() && !trialDone) return Problem.TRIAL;
        return Problem.NONE;
    }
}
