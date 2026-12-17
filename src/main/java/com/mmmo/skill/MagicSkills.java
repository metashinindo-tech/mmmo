package com.mmmo.skill;

import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.JobDefs;
import com.mmmo.playerclass.Progression;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

/**
 * 魔法スキル(依頼者の決定 2026-11-21: 魔法使いの系統のスキル = 魔法使い(ClassDefs.MAGE)と、魔法使いから進む上級職(大魔導師・賢者)のスキル・必殺技・本で覚える専用スキル)。
 * 装備の追加効果「スキルの傷 %」は、魔法スキルの時だけ MAGIC_SPELL_PCT 倍(プラスの時だけ。loot/GearIds)。
 */
public final class MagicSkills {

    /** 魔法スキルの時の「スキルの傷 %」の倍率。 */
    public static final double MAGIC_SPELL_PCT = 2.0;

    private MagicSkills() {}

    /** 魔法使いの系統のスキルの ID(データから毎回まとめる)。 */
    public static Set<String> ids() {
        Set<String> out = new HashSet<>();
        ClassDef c = ClassDefs.of(ClassDefs.MAGE);
        out.addAll(c.skills());
        out.addAll(c.exclusive());
        if (!c.ultimate().isEmpty()) out.add(c.ultimate());
        for (JobDef j : JobDefs.LOADER.all().values()) {
            if (!ClassDefs.MAGE.equals(j.base())) continue;
            out.addAll(j.skills());
            if (j.ultimate() != null && !j.ultimate().isEmpty()) out.add(j.ultimate());
        }
        out.remove("");
        return out;
    }

    public static boolean isMagic(@Nullable String skillId) {
        return skillId != null && ids().contains(skillId);
    }

    /** その傷を出したスキルの ID(スキルの傷でなければ null): スキルを当てている最中・スキルの魔法の弾・枠のスキルの Iron's Spells の呪文。 */
    @Nullable
    public static String skillOf(ServerPlayer p, DamageSource src) {
        if (SkillEffects.applying() && SkillEffects.currentDef() != null) return SkillDefs.idOf(SkillEffects.currentDef());
        if (src.getDirectEntity() instanceof MagicBolt b && b.skill() != null) return SkillDefs.idOf(b.skill());
        return spellSkill(p, src);
    }

    /** Iron's Spells の呪文の傷なら、同じ呪文の枠のスキルの ID(無ければ null。巻物などで唱えた呪文はスキルに数えない)。 */
    @Nullable
    public static String spellSkill(ServerPlayer p, DamageSource src) {
        if (!(src instanceof SpellDamageSource sds) || sds.spell() == null) return null;
        String spell = sds.spell().getSpellResource().toString();
        var rpg = Progression.get(p);
        for (int i = 0; i <= SkillRunner.ULTIMATE_SLOT; i++) {
            String id = SkillRunner.skillIdAt(rpg, i);
            SkillDef def = SkillDefs.of(id);
            if (def != null && spell.equals(def.spell())) return id;
        }
        return null;
    }

    /** 「スキルの傷 %」の値(純関数): 魔法スキルでプラスの時だけ MAGIC_SPELL_PCT 倍。 */
    public static double spellPct(double pct, boolean magic) {
        return magic && pct > 0 ? pct * MAGIC_SPELL_PCT : pct;
    }
}
