package com.mmmo.skill;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.Scheduler;
import com.mmmo.skill.fx.SkillFx;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 双剣士の連撃のスキル(2026-11-17)。effect = "dual"、spell = 名前。tools/gen_jobs.py が JSON を書く。動きは tools/gen_dual_motions.py。
 * 乱舞(flurry): 前の扇へ 8 連撃(2 tick ごと)。千刃(thousand): 16 連撃のあと、両手の突きで締める。1 撃の倍率 = scale ÷ 撃つ数(締めは別に scale の半分)。
 */
public final class DualBlade {

    public static final String EFFECT = "dual";
    public static final int FLURRY_HITS = 8, THOUSAND_HITS = 16, STEP = 2;
    public static final float FINISH = 0.5F;

    private DualBlade() {}

    public static int cast(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        boolean ult = "thousand".equals(def.spell());
        int[] at = com.mmmo.combat.motion.MotionTiming.hitTicks(com.mmmo.combat.motion.MotionTiming.hits(def.motion()));
        if (at.length == 0) {
            // 動きの表に当たりの時刻が無い時(前の形): 決まった数を STEP ごと
            int n = ult ? THOUSAND_HITS + 1 : FLURRY_HITS;
            at = new int[n];
            for (int i = 0; i < n; i++) at[i] = ult && i == n - 1 ? (n - 1) * STEP + 4 : i * STEP;
        }
        // 2026-11-20: 当たりは動きの振りの頂点(motions.json の hits)。必殺技は最後の 1 つが締め(FINISH)
        int rush = ult ? at.length - 1 : at.length;
        float atk = (float) caster.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float each = atk * def.scale() / Math.max(1, rush);
        for (int i = 0; i < rush; i++) {
            int k = i;
            Scheduler.later(level, at[i], () -> {
                if (!caster.isAlive()) return;
                SkillEffects.strikeAll(level, caster, def, !ult && k == rush - 1 ? HitGrade.HEAVY : HitGrade.LIGHT, fan(level, caster, def), each);
                // 斬撃の弧は client/fx/MixFx.dualFlurry・thousand が当たりの時刻に描く(前の形の SLASH は送らない: 2026-11-25)
            });
        }
        if (ult) {
            Scheduler.later(level, at[at.length - 1], () -> {
                if (!caster.isAlive()) return;
                SkillEffects.strikeAll(level, caster, def, HitGrade.HEAVY, fan(level, caster, def), atk * def.scale() * FINISH);
                // 締めの演出は client/fx/MixFx.thousand(前の形の IMPACT・NOVA は送らない: 2026-11-25)
            });
        }
        return at.length;
    }

    /** 前の扇(def.radius・def.angle)の敵。 */
    private static List<LivingEntity> fan(ServerLevel level, LivingEntity caster, SkillDef def) {
        Vec3 look = SkillEffects.facing(caster);
        Vec3 c = caster.position();
        List<LivingEntity> out = new ArrayList<>();
        double cos = Math.cos(Math.toRadians(def.angle() / 2.0));
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(def.radius() + 1, 3, def.radius() + 1), t -> SkillEffects.canHit(caster, t))) {
            Vec3 d = new Vec3(t.getX() - c.x, 0, t.getZ() - c.z);
            if (d.length() > def.radius() + t.getBbWidth() / 2) continue;
            if (d.lengthSqr() > 1.0 && d.normalize().dot(look) < cos) continue;
            out.add(t);
        }
        return out;
    }
}
