package com.mmmo.combat.hit;

import com.mmmo.Mmmo;
import com.mmmo.combat.motion.Motions;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.skill.SkillEffects;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import yesman.epicfight.world.damagesource.EpicFightDamageSource;

/**
 * クリティカル(確率と倍率は能力値 mmmo:crit_chance / mmmo:crit_damage)。本作の攻撃(自作の動きの近接と魔力弾)にだけ出る。
 * 出たら傷に倍率を掛け、命中の打撃演出を1段階重くして金色にする(私の判断。専用のヒット演出)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Crit {

    /** クリティカルの粒子の色(金)。 */
    public static final int COLOR = 0xFFD24A;

    /** クリティカルを受けた相手 → その時刻(gameTime)。同じ tick の打撃演出が引く。 */
    private static final Map<LivingEntity, Long> MARK = new WeakHashMap<>();
    /** 同じ印の写し。打撃演出が consume で消した後も、同じ tick のダメージ数値(DamageNumbers)が見る。 */
    private static final Map<LivingEntity, Long> SHOWN = new WeakHashMap<>();

    private Crit() {}

    /** 他の倍率(強攻撃の溜めなど)が掛かった後に掛ける。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || event.getAmount() <= 0F || !isOurAttack(event.getSource())) return;
        AttributeInstance chance = attacker.getAttribute(ModAttributes.CRIT_CHANCE);
        AttributeInstance damage = attacker.getAttribute(ModAttributes.CRIT_DAMAGE);
        if (chance == null || damage == null) return;
        if (com.mmmo.skillboard.Keystones.noCrit(attacker)) return;   // 確かな一撃: 会心しない
        // 固有パッシブのクリティカル率の上乗せ(弓手の最大溜め・影刃・狙撃手。2026-11-17)
        double bonus = com.mmmo.playerclass.ClassTraits.critBonus(attacker, event.getSource()) + com.mmmo.playerclass.JobTraits.critBonus(attacker, event.getEntity())
                + com.mmmo.passive.Passives.critBonus(attacker, event.getEntity())   // 鷹の目・獲物の弱み(パッシブ)
                + com.mmmo.desaria.Breaks.critBonus(attacker)   // デザリアの決まり破り「確定」(武器)
                + sniperShot(attacker, event.getSource());   // 狙撃の専用強化(2026-12-08)
        double fixed = com.mmmo.desaria.Breaks.fixedCrit(attacker);   // 権能の確定(変身): 会心率を決める
        if (attacker.getRandom().nextFloat() >= (fixed >= 0 ? Math.max(fixed, chance.getValue() + bonus) : chance.getValue() + bonus)) {
            double nc = com.mmmo.skillboard.Keystones.nonCrit(attacker);   // 会心の賭け: 会心でない傷
            if (nc != 0) com.mmmo.combat.DamageSum.out(event.getEntity(), event.getSource(), nc);
            return;
        }
        // 会心の倍率も補正として足す(依頼者の決定 2026-11-25: 全部足す。DamageSum)
        double critMult = damage.getValue() + com.mmmo.passive.Passives.critDamageBonus(attacker, event.getEntity())
                + com.mmmo.desaria.Breaks.critDamageBonus(attacker)   // 首狩の刃・デザリアの権能「確定」の強く
                + Math.max(1 - damage.getValue(), com.mmmo.skillboard.Keystones.critDamage(attacker));   // ゲームチェンジャーの代償(会心倍率は 1 より下げない)
        // 敵のクリティカル耐性: 増える分が (1 − 耐性) 倍(mob/MobResist。2026-12-09)
        com.mmmo.combat.DamageSum.out(event.getEntity(), event.getSource(), (critMult - 1) * com.mmmo.mob.MobResist.keep(event.getEntity(), com.mmmo.mob.MobResist.CRIT));
        com.mmmo.desaria.Breaks.onCrit(attacker);   // きっかけ(会心)
        com.mmmo.world.ruins.BoonEffects.onCrit(attacker, event.getEntity());   // 遺跡の技の加護
        MARK.put(event.getEntity(), event.getEntity().level().getGameTime());
        SHOWN.put(event.getEntity(), event.getEntity().level().getGameTime());
    }

    /** 狙撃の弾なら、専用強化のクリティカル率(+CRIT ずつ)。 */
    static double sniperShot(LivingEntity attacker, DamageSource source) {
        if (!(attacker instanceof net.minecraft.world.entity.player.Player p) || !(source.getDirectEntity() instanceof com.mmmo.combat.shot.MagicBolt b) || b.skill() == null) return 0;
        return "sniper_shot".equals(com.mmmo.skill.SkillDefs.idOf(b.skill())) ? com.mmmo.skillboard.UniqueLines.CRIT * com.mmmo.skillboard.UniqueLines.count(p, "sniper_shot", "crit") : 0;
    }

    public static boolean isOurAttack(DamageSource source) {
        if (source.getDirectEntity() instanceof MagicBolt || SkillEffects.applying()) return true;
        if (source.getDirectEntity() instanceof com.mmmo.skill.summon.GiantFist) return true;   // 巨き拳(召喚士の通常攻撃の置き換え。2026-11-26)
        return source instanceof EpicFightDamageSource ef && ef.getAnimation() != null && Motions.timingOf(ef.getAnimation().registryName()) != null;
    }

    /** この tick に target がクリティカルを受けたか。聞いたら消す。 */
    public static boolean consume(LivingEntity target) {
        Long at = MARK.remove(target);
        return at != null && at == target.level().getGameTime();
    }

    /** この tick に target がクリティカルを受けたか(消さない)。 */
    public static boolean wasCrit(LivingEntity target) {
        Long at = SHOWN.get(target);
        return at != null && at == target.level().getGameTime();
    }

    /** クリティカルの時の段階(1つ重く。必殺技より上は無い)。 */
    public static HitGrade grade(HitGrade base) {
        return HitGrade.byOrdinal(Math.min(base.ordinal() + 1, HitGrade.ULTIMATE.ordinal()));
    }
}
