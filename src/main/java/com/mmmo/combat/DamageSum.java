package com.mmmo.combat;

import com.mmmo.Mmmo;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillEffects;
import java.util.Set;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 補正の足し算(依頼者の決定 2026-11-25「倍率は掛けずに全部足す。1.2 倍と +50% で +70%」)。
 * <ul>
 *   <li>攻める側: 装備・職・パッシブ・カード・デザリア・効果などの補正と、スキルの倍率・会心・弱点を全部足す。
 *       傷 = 元の傷 ÷ S × max(FLOOR, S + 補正の合計)。S = スキルの合計の倍率(多段は合計で足して 1 撃に割る。通常攻撃と呪文は 1)</li>
 *   <li>受ける側: 軽減を全部足して CUT_MAX まで(負 = 受ける傷が増える)。攻める側とは分けて掛ける(依頼者の選択)</li>
 *   <li>能力値の軽減(mmmo:damage_reduction: 防御の点・職・パッシブ・守り・デザリア・料理)も同じ枠に足す(依頼者の指示 2026-12-08「案1」: 前は別に掛けていた)。回避は別</li>
 *   <li>決まり(レベル差・属性の相性と防御・攻城戦と闘技場の是正・作った武器の速さ)は掛け算のまま(依頼者の選択)</li>
 * </ul>
 * 補正を出す所は、傷を直接変えずに out / cut を呼ぶ(LivingIncomingDamageEvent か、LivingDamageEvent.Pre の LOW より前)。
 * ここが LivingDamageEvent.Pre の LOW で 1 回だけ掛ける。傷の量で決まる仕組み(倒れる傷を耐える・肩代わり・吸収など)は LOWEST で見る。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class DamageSum {

    /** 攻める側の合計の下限(元の 1 割。依頼者の決定)・受ける側の軽減の上限(依頼者の決定)・回復の合計の下限。 */
    public static final double FLOOR = 0.1, CUT_MAX = 0.75, HEAL_FLOOR = 0.1;   // 軽減の上限 70% → 75%(能力値の軽減も入れた。依頼者 2026-12-08)
    /**
     * 必殺技の元の威力の倍率(依頼者の決定 2026-11-26「必殺威力上げて」→ 2 倍)。スキルの倍率 S を ULTIMATE_POWER 倍にしたのと同じに扱う
     * (傷 = 元の傷 ÷ S × max(FLOOR, S × ULTIMATE_POWER + 補正の合計))。補正の足し算はそのまま。
     */
    public static final double ULTIMATE_POWER = 2.0;
    /** 倍率が 1 発ごとの弾のスキル(合計 = scale × 数)。ほかの多段のスキルは scale が合計。 */
    public static final Set<String> PER_SHOT = Set.of("hunter_volley", "leap_shot");

    private static final class Ctx {
        DamageSource src;
        long tick;
        double out, cut;
        /** スキルの傷だけに掛かる補正(スキルの倍率 S に対する割合。outSkill)。 */
        double outSkill;
    }

    private static final WeakHashMap<LivingEntity, Ctx> CUR = new WeakHashMap<>();
    private static final WeakHashMap<LivingEntity, Double> HEAL = new WeakHashMap<>();

    private DamageSum() {}

    private static Ctx ctx(LivingEntity victim, DamageSource src) {
        Ctx c = CUR.get(victim);
        long now = victim.level().getGameTime();
        if (c == null || c.src != src || c.tick != now) {
            c = new Ctx();
            c.src = src;
            c.tick = now;
            CUR.put(victim, c);
        }
        return c;
    }

    /** 攻める側の補正を足す(+0.2 = +20%)。 */
    public static void out(LivingEntity victim, DamageSource src, double pct) {
        if (pct != 0 && !victim.level().isClientSide) ctx(victim, src).out += pct;
    }

    /**
     * スキルの傷だけに掛かる補正を足す(+0.25 = スキルの倍率の +25%。依頼者の指示 2026-12-09「スキルの威力を上げるスキルの効果を上げる」)。
     * ほかの補正は倍率 S に足すので、400% の技には +25% が実質 +6% しか効かなかった。これは S に比例させる(S × pct を足す。奥義は 2S)。
     * 対象: パッシブの「スキル 与える傷」(hit・hit_free の skill)と、ゲームチェンジャー「魔力の奔流」。補正どうしは足し算のまま。
     */
    public static void outSkill(LivingEntity victim, DamageSource src, double pct) {
        if (pct != 0 && !victim.level().isClientSide) ctx(victim, src).outSkill += pct;
    }

    /** 掛ける倍率(純関数): スキルだけの補正 skill は S(奥義は S × ULTIMATE_POWER)に比例して足す。 */
    public static double factor(double s, double out, double skill, double cut, boolean ultimate) {
        double sc = s > 0 ? s : 1;
        return factor(sc, out + skill * sc * (ultimate ? ULTIMATE_POWER : 1), cut, ultimate);
    }

    /** 倍率 k(1.2 倍など)を攻める側の補正として足す(k − 1)。 */
    public static void outMult(LivingEntity victim, DamageSource src, double k) {
        out(victim, src, k - 1);
    }

    /** 受ける側の軽減を足す(0.3 = 30% 減る。負は増える)。 */
    public static void cut(LivingEntity victim, DamageSource src, double pct) {
        if (pct != 0 && !victim.level().isClientSide) ctx(victim, src).cut += pct;
    }

    /** 今の傷にもう足された攻める側の補正(テスト・表示用)。 */
    public static double outOf(LivingEntity victim, DamageSource src) {
        Ctx c = CUR.get(victim);
        return c != null && c.src == src ? c.out : 0;
    }

    public static double cutOf(LivingEntity victim, DamageSource src) {
        Ctx c = CUR.get(victim);
        return c != null && c.src == src ? c.cut : 0;
    }

    /** 掛ける倍率(純関数): 攻める側 max(FLOOR, s + out) ÷ s、受ける側 1 − min(CUT_MAX, cut)。 */
    public static double factor(double s, double out, double cut) {
        double sc = s > 0 ? s : 1;
        return Math.max(FLOOR, sc + out) / sc * (1 - Math.min(CUT_MAX, cut));
    }

    /** 掛ける倍率(純関数)。必殺技は S を ULTIMATE_POWER 倍にして足す。 */
    public static double factor(double s, double out, double cut, boolean ultimate) {
        if (!ultimate) return factor(s, out, cut);
        double sc = s > 0 ? s : 1;
        return factor(sc * ULTIMATE_POWER, out, cut) * ULTIMATE_POWER;
    }

    /** 必殺技の傷か(必殺技を与えている最中か、必殺技の弾)。 */
    public static boolean ultimateOf(DamageSource src) {
        if (SkillEffects.applyingUltimate()) return true;
        return src.getDirectEntity() instanceof MagicBolt b && b.skill() != null && b.skill().ultimate();
    }

    /** その傷のスキルの合計の倍率 S(スキルでなければ 1)。 */
    public static double scaleOf(DamageSource src) {
        SkillDef def = SkillEffects.applying() ? SkillEffects.currentDef() : src.getDirectEntity() instanceof MagicBolt b ? b.skill() : null;
        return scaleOf(def);
    }

    public static double scaleOf(@Nullable SkillDef def) {
        if (def == null || def.scale() <= 0) return 1;
        int n = Math.max(1, def.extra().count());
        String id = com.mmmo.skill.SkillDefs.idOf(def);
        boolean perShot = n > 1 && ("projectile".equals(def.effect()) || id != null && PER_SHOT.contains(id));
        return def.scale() * (perShot ? n : 1);
    }

    /**
     * 職ごとの軽減の上限(依頼者の指示 2026-12-08「防御系と回避系以外は軽減率6割くらいに留めたい」→「職で上限を分ける」):
     * 防御役(騎士・城塞騎士・聖騎士・重槍兵)と回避役(狩人・毒術師)は CUT_MAX(75%)、ほかのプレイヤーは CUT_MAX_OTHER(60%)。敵は CUT_MAX。
     */
    public static final double CUT_MAX_OTHER = 0.60;
    public static final java.util.Set<String> GUARD_JOBS = java.util.Set.of("bastion", "paladin", "heavy_lancer", "hunter", "venomancer");

    public static double cutMax(LivingEntity victim) {
        if (!(victim instanceof Player p)) return CUT_MAX;
        com.mmmo.playerclass.PlayerRpg r = com.mmmo.playerclass.Progression.get(p);
        String job = r.job() == null ? "" : r.job();
        if (GUARD_JOBS.contains(job)) return CUT_MAX;
        if (job.isEmpty() && com.mmmo.playerclass.ClassDefs.KNIGHT.equals(r.classId())) return CUT_MAX;   // 上級職の前の騎士
        return CUT_MAX_OTHER;
    }

    /** 能力値の軽減(プレイヤーだけ。無敵を貫く傷には掛けない)。受ける傷の軽減の枠に足す(2026-12-08)。 */
    public static double statCut(LivingEntity victim, DamageSource src) {
        if (!(victim instanceof Player p) || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return 0;
        return p.getAttributeValue(com.mmmo.core.registry.ModAttributes.DAMAGE_REDUCTION);
    }

    /** 傷の始まり: 前の傷の足し分を捨てる(同じ DamageSource を使い回す傷が混ざらないように)。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        Ctx c = CUR.get(event.getEntity());
        if (c != null && (c.src != event.getSource() || c.tick != event.getEntity().level().getGameTime())) CUR.remove(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamage(LivingDamageEvent.Pre event) {
        Ctx c = CUR.remove(event.getEntity());
        boolean has = c != null && c.src == event.getSource() && (c.out != 0 || c.cut != 0 || c.outSkill != 0);
        boolean ult = event.getSource().getEntity() != event.getEntity() && ultimateOf(event.getSource());
        double stat = statCut(event.getEntity(), event.getSource());
        if ((!has && !ult && stat == 0) || event.getNewDamage() <= 0) return;
        double out = has ? c.out : 0, cut = (has ? c.cut : 0) + stat;
        cut = Math.min(cutMax(event.getEntity()), cut);
        event.setNewDamage((float) Math.max(0, event.getNewDamage() * factor(scaleOf(event.getSource()), out, has ? c.outSkill : 0, cut, ult)));
    }

    // ---- 回復(補正を足して 1 回掛ける)

    /** 回復の補正を足す(+0.15 = +15%)。 */
    public static void heal(LivingEntity e, double pct) {
        if (pct != 0 && !e.level().isClientSide) HEAL.merge(e, pct, Double::sum);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHealFirst(LivingHealEvent event) {
        HEAL.remove(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHeal(LivingHealEvent event) {
        Double k = HEAL.remove(event.getEntity());
        if (k != null && k != 0) event.setAmount((float) (event.getAmount() * Math.max(HEAL_FLOOR, 1 + k)));
    }

    /** 倍率を足し算でまとめる(純関数): 1 + Σ(k − 1)。経験値・落とし物・ヴェル・待ちなど。 */
    public static double sum(double... mults) {
        double s = 1;
        for (double k : mults) s += k - 1;
        return s;
    }
}
