package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDefs;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 専用スキルと共通スキル(依頼者の決定 2026-11-16)。
 * 専用 = クラスのスキルと必殺技(rpg/classes の skills・exclusive・ultimate)、上級職のスキルと必殺技(rpg/jobs の skills・ultimate)。
 * クラスの専用はそのクラスとその上級職が、上級職の専用はその上級職だけが全力。ほかの人が付けると、威力と効果(傷・回復の量・状態と強化の長さ)が HALF 倍。
 * 共通 = それ以外(本・隠し依頼・ダンジョンなどのスキル)。誰でも全力。
 */
public final class SkillOwners {

    public static final float HALF = 0.5F;
    /** そのクラス(とその上級職)しか覚えられず使えないスキル(依頼者の指示 2026-11-24「剣と盾召喚は召喚士専用スキルにして」)。 */
    public static final java.util.Map<String, String> CLASS_ONLY = java.util.Map.of("summon_blade", "summoner", "summon_shield", "summoner", "summon_fists", "summoner");

    /** そのクラスが覚え・使ってよいか(CLASS_ONLY 以外は誰でも)。 */
    public static boolean allowed(String classId, String skill) {
        String only = CLASS_ONLY.get(skill);
        return only == null || only.equals(classId);
    }

    /** その上級職しか覚えられず使えないスキル(依頼者の決定 2026-11-25「双剣士のスキルブックで覆える」: 双剣士だけが読める本を町の雑貨で売る)。 */
    public static final java.util.Map<String, String> JOB_ONLY = java.util.Map.of("dual_parry", "dual_blade", "dual_rise", "dual_blade");

    /** その上級職が覚え・使ってよいか(JOB_ONLY 以外は誰でも)。 */
    public static boolean allowedJob(String job, String skill) {
        String only = JOB_ONLY.get(skill);
        return only == null || only.equals(job);
    }

    /** 持ち主(kind = class か job、id = クラスか上級職の名前)。 */
    public record Owner(String kind, String id) {}

    private SkillOwners() {}

    /** スキルの持ち主(共通なら空。上級職の必殺技は複数の上級職が持つことがある)。 */
    public static java.util.List<Owner> owners(String skill) {
        java.util.List<Owner> out = new java.util.ArrayList<>();
        for (var e : ClassDefs.LOADER.all().entrySet()) {
            var c = e.getValue();
            if (c.skills().contains(skill) || c.exclusive().contains(skill) || skill.equals(c.ultimate())) out.add(new Owner("class", e.getKey().getPath()));
        }
        for (var e : JobDefs.LOADER.all().entrySet()) {
            var j = e.getValue();
            if (j.skills().contains(skill) || skill.equals(j.ultimate())) out.add(new Owner("job", e.getKey().getPath()));
        }
        return out;
    }

    /** その人がそのスキルを全力で使えるか(持ち主のどれかに当たれば全力)。 */
    public static boolean full(String classId, String job, String skill) {
        java.util.List<Owner> o = owners(skill);
        if (o.isEmpty()) return true;
        for (Owner w : o) if (w.kind().equals("class") ? w.id().equals(classId) : w.id().equals(job)) return true;
        return false;
    }

    /** 倍率(全力 1、ほかの人の専用 HALF)。 */
    public static float factor(ServerPlayer p, String skill) {
        var rpg = com.mmmo.playerclass.Progression.get(p);
        return full(rpg.classId(), rpg.job(), skill) ? 1F : HALF;
    }

    /** 威力と効果に倍率を掛けた写し(傷・回復の量 = scale、状態の長さ、強化と挑発の長さ = extra.duration)。 */
    public static SkillDef scaled(SkillDef def, float f) {
        if (f >= 1F) return def;
        SkillDef out = def.withScale(def.scale() * f);
        if (def.status().isPresent()) {
            ResourceLocation eff = def.status().get().effect();
            out = new SkillDef(out.motion(), out.effect(), out.ultimate(), out.mana(), out.cooldown(), out.scale(), out.radius(), out.angle(), out.forward(), out.lunge(),
                    out.launch(), out.knockback(), out.color(), out.spell(), out.spellLevel(),
                    Optional.of(new SkillDef.Status(eff, Math.max(1, Math.round(def.status().get().ticks() * f)))), out.extra());
        }
        SkillDef.Extra x = out.extra();
        if (x.duration() > 0)
            out = out.withExtra(new SkillDef.Extra(x.backScale(), x.count(), x.spread(), x.pierce(), Math.max(1, Math.round(x.duration() * f)), x.requires(), x.school(),
                    x.needSchool(), x.needCount(), x.hpCost(), x.only()));
        return out;
    }

    /** 使う時: その人の倍率を掛ける。 */
    public static SkillDef apply(ServerPlayer p, SkillDef def, String skill) {
        return scaled(def, factor(p, skill));
    }

    public static ResourceLocation id(String skill) {
        return Mmmo.id(skill);
    }
}
