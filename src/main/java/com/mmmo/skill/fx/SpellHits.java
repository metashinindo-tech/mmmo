package com.mmmo.skill.fx;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.skill.MagicSkills;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 呪文(Iron's Spells)の着弾(依頼者の指示 2026-12-08「呪文 15 種の発動と着弾を強く」)。
 * 枠のスキルの呪文が当たった時に、当たりの手応え(HitFeel)と属性の着弾(SkillFx の MIX_SPELL)を出す。
 * 続けて当たる呪文(光線・吹雪など)で出し続けないよう、同じ相手には GAP tick に 1 回。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class SpellHits {

    /** 同じ相手に着弾を出す間隔(tick)。 */
    public static final int GAP = 10;
    /** 呪文の色(client/fx/SkillShowRecipes の MixFx.spell の色と同じ)。 */
    public static final int FIRE = 0xFF7A2A, THUNDER = 0xF4E03E, ICE = 0x62BCF0, ARCANE = 0x9A5CF0, SUN = 0xFFC850, WIND = 0x68CC82;
    /** 続けて当たる呪文(着弾は軽い段階)。 */
    public static final Set<String> STREAM = Set.of("ray_of_frost", "blizzard", "thunderstorm");

    private static final Map<String, Integer> COLORS = Map.ofEntries(
            Map.entry("firebolt", FIRE), Map.entry("firecracker", FIRE), Map.entry("meteor", FIRE),
            Map.entry("thunderstorm", THUNDER), Map.entry("chain_lightning", THUNDER), Map.entry("ball_lightning", THUNDER),
            Map.entry("shockwave", THUNDER), Map.entry("lightning", THUNDER),
            Map.entry("ray_of_frost", ICE), Map.entry("blizzard", ICE), Map.entry("ice_spikes", ICE), Map.entry("frostwave", ICE), Map.entry("icicle", ICE),
            Map.entry("magic_missile", ARCANE), Map.entry("gravity_fissure", ARCANE),
            Map.entry("sunbeam", SUN), Map.entry("gust", WIND));

    /** 相手ごとの最後に着弾を出した時刻(サーバーの世界の時刻)。 */
    private static final Map<LivingEntity, Long> LAST = new WeakHashMap<>();

    private SpellHits() {}

    /** 呪文のスキルの色(無い時は秘術の紫)。 */
    public static int colorOf(String skill) {
        return COLORS.getOrDefault(skill, ARCANE);
    }

    /** 色の表にあるか(テスト用)。 */
    public static boolean hasColor(String skill) {
        return COLORS.containsKey(skill);
    }

    /** 当たった相手の所で見本帳の案を出す呪文か(光線と地走りは、撃つ時にクライアントが出すので除く)。 */
    public static boolean atHit(String skill) {
        BookFx.Art a = BookFx.of(skill);
        return a != null && a != BookFx.Art.BEAM && a != BookFx.Art.RUNNER;
    }

    public static HitGrade gradeOf(String skill) {
        return STREAM.contains(skill) ? HitGrade.LIGHT : HitGrade.HEAVY;
    }

    /** 着弾を出してよいか(純関数): 前に出してから GAP tick 経ったか。 */
    public static boolean due(long last, long now) {
        return now - last >= GAP;
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level) || event.getNewDamage() <= 0F) return;
        if (!(event.getSource() instanceof SpellDamageSource) || !(event.getSource().getEntity() instanceof ServerPlayer p) || victim == p) return;
        String skill = MagicSkills.spellSkill(p, event.getSource());
        if (skill != null) hit(level, p, victim, skill);
    }

    /** 枠のスキルの呪文が当たった(テストからも呼ぶ)。出したら true。 */
    public static boolean hit(ServerLevel level, ServerPlayer p, LivingEntity victim, String skill) {
        long now = level.getGameTime();
        Long last = LAST.get(victim);
        if (last != null && !due(last, now)) return false;
        LAST.put(victim, now);
        int color = colorOf(skill);
        HitGrade grade = gradeOf(skill);
        Vec3 at = HitFeel.hitPos(p, victim);
        if (atHit(skill)) SkillFx.send(level, SkillFx.Kind.MIX, victim.position(), p.getYRot(), BookFx.scaleOf(victim), BookFx.angle(skill, SkillFx.Kind.MIX_SPELL), color, false, p);   // 見本帳の案(2026-12-23)
        else SkillFx.send(level, SkillFx.Kind.MIX, at, p.getYRot(), Math.max(1F, victim.getBbWidth()), SkillFx.Kind.MIX_SPELL, color, grade != HitGrade.LIGHT, p);
        HitFeel.play(level, p, victim, at, grade, color);
        return true;
    }
}
