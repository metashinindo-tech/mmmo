package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.core.Scheduler;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import io.redspace.ironsspellbooks.effect.ThunderstormEffect;
import io.redspace.ironsspellbooks.entity.spells.LightningStrike;
import io.redspace.ironsspellbooks.registries.MobEffectRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 呪文の強さを傷にだけ 1 回掛ける(依頼者の決定 2026-12-14「魔法職強すぎる」: 雷雨が Lv50 のレジェンド杖で 1 撃 約 10,700・約 9 分続いた)。
 * Iron's Spells のいくつかの呪文は、呪文の強さ(P)を傷のほかに範囲・距離・長さ・段階にも掛ける。MMMO の P は 20〜40 (Iron's の想定は 1 前後)なので、
 * 範囲や長さが桁違いになり、雷雨は段階と傷の 2 回掛けで傷が P² になっていた。
 * ここの呪文は P = 1 で唱え(範囲・距離・長さ・段階は P = 1 の値)、傷だけを当たった時に「本当の P ÷ 唱えた時の P」倍にする。
 * 雷雨は Iron's の効果(半径 20 マス固定)を外し、ここで STORM_TICKS の間 STORM_GAP ごとに半径 STORM_RADIUS の敵へ稲妻を落とす(1 撃 = 段階 × P + 7)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class SpellFlat {

    /** P = 1 で唱える呪文(傷は当たった時に倍率を掛ける)。 */
    public static final Set<String> FLAT = Set.of(
            "irons_spellbooks:chain_lightning", "irons_spellbooks:firecracker", "irons_spellbooks:blizzard", "irons_spellbooks:gust",
            "irons_spellbooks:ray_of_frost", "irons_spellbooks:frostwave", "irons_spellbooks:gravity_fissure");
    /** 雷雨(P = 1 で唱えて、稲妻はここで落とす)。 */
    public static final String THUNDERSTORM = "irons_spellbooks:thunderstorm";
    /** 雷雨の続く長さ(tick。依頼者の決定 2026-12-14: 10 秒)。 */
    public static final int STORM_TICKS = 200;
    /** 雷雨の稲妻の間(tick。Iron's と同じ 2 秒)。 */
    public static final int STORM_GAP = 40;
    /** 雷雨の届く半径(マス。依頼者の決定 2026-12-14: 8 マス)。 */
    public static final double STORM_RADIUS = 8.0;
    /** 雷雨の高さの幅(マス。Iron's と同じ)。 */
    public static final double STORM_HEIGHT = 12.0;
    /** 唱えた後に傷の倍率を効かせる長さ(tick。呪文の弾・場が残る間。過ぎた後の同じ呪文(巻物など)には掛けない)。 */
    public static final int SCALE_TICKS = 400;

    /** 重力の裂け目。Iron's の玉は引き寄せるだけで傷が 0 なので、玉の傷(10 刻みごと)を攻撃力の割合で決める(2026-12-23。割合は私の判断)。 */
    public static final String GRAVITY = "irons_spellbooks:gravity_fissure";
    public static final double GRAVITY_SCALE = 0.3;

    private static final ResourceLocation FLAT_ID = Mmmo.id("spell_flat");

    /** 人ごと・呪文ごとの傷の倍率と、効く期限(世界の時刻)。 */
    private record Scale(double mult, long until) {}

    private static final Map<ServerPlayer, Map<String, Scale>> SCALES = new WeakHashMap<>();
    /** 人ごとの雷雨の回(新しく唱えたら前の雷雨を止める)。 */
    private static final Map<ServerPlayer, Integer> STORMS = new WeakHashMap<>();

    private SpellFlat() {}

    public static boolean handles(String spell) {
        return FLAT.contains(spell) || THUNDERSTORM.equals(spell);
    }

    /** 呪文を唱える(ここの呪文は P = 1 で。ほかはそのまま)。 */
    public static void cast(ServerLevel level, AbstractSpell spell, int spellLevel, ServerPlayer player, Runnable castIt) {
        String id = spell.getSpellResource().toString();
        AttributeInstance power = player.getAttribute(AttributeRegistry.SPELL_POWER);
        if (!handles(id) || power == null) {
            castIt.run();
            return;
        }
        double full = spell.getEntityPowerMultiplier(player), now = power.getValue();
        if (now > 0) power.addOrUpdateTransientModifier(new AttributeModifier(FLAT_ID, 1.0 / now - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        try {
            double cast = spell.getEntityPowerMultiplier(player);
            // 倍率は唱える前に置く(冷気光線など、唱えた中で当たる呪文がある。2026-12-14 の総点検で見つけた: 後に置くと傷が P = 1 のままだった)
            if (!THUNDERSTORM.equals(id))
                SCALES.computeIfAbsent(player, k -> new HashMap<>()).put(id, new Scale(cast > 0 ? full / cast : 1.0, level.getGameTime() + SCALE_TICKS));
            castIt.run();
        } finally {
            power.removeModifier(FLAT_ID);
        }
        if (THUNDERSTORM.equals(id)) storm(level, player, spellLevel);
        if (GRAVITY.equals(id)) crush(level, player);
    }

    /** 傷の倍率(純関数): 期限の内だけ。 */
    public static double mult(double mult, long until, long now) {
        return now <= until ? mult : 1.0;
    }

    /** 今唱えた重力の玉に傷を付ける。 */
    private static void crush(ServerLevel level, ServerPlayer player) {
        float damage = (float) (player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * GRAVITY_SCALE);
        for (var hole : level.getEntitiesOfClass(io.redspace.ironsspellbooks.entity.spells.black_hole.BlackHole.class, player.getBoundingBox().inflate(8), h -> h.getOwner() == player && h.tickCount == 0 && h.getDamage() <= 0))
            hole.setDamage(damage);
    }

    /** 雷雨の 1 撃の段階(P = 1 の時の Iron's の段階)。 */
    public static int stormAmplifier(int spellLevel) {
        return 8 + (spellLevel - 1);
    }

    private static void storm(ServerLevel level, ServerPlayer player, int spellLevel) {
        player.removeEffect(MobEffectRegistry.THUNDERSTORM);   // Iron's の雷雨(半径 20 マス)は使わない
        int turn = STORMS.merge(player, 1, Integer::sum);
        int amp = stormAmplifier(spellLevel);
        for (int t = STORM_GAP; t <= STORM_TICKS; t += STORM_GAP)
            Scheduler.later(level, t, () -> {
                if (!player.isAlive() || player.isRemoved() || player.level() != level || STORMS.getOrDefault(player, 0) != turn) return;
                strike(level, player, amp);
            });
    }

    /** 半径 STORM_RADIUS の敵へ稲妻を落とす。落とした数を返す。 */
    public static int strike(ServerLevel level, ServerPlayer player, int amp) {
        float damage = ThunderstormEffect.getDamageFromAmplifier(amp, player);
        int n = 0;
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(STORM_RADIUS, STORM_HEIGHT, STORM_RADIUS),
                e -> horizontal(player, e) < STORM_RADIUS * STORM_RADIUS && SkillEffects.canHit(player, e) && player.hasLineOfSight(e))) {
            LightningStrike s = new LightningStrike(level);
            s.setOwner(player);
            s.setDamage(damage);
            s.setPos(t.position());
            level.addFreshEntity(s);
            n++;
        }
        return n;
    }

    private static double horizontal(LivingEntity a, LivingEntity b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    /** P = 1 で唱えた呪文の傷を、本当の P の傷へ戻す(ほかの補正より先に)。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getSource() instanceof SpellDamageSource sds) || sds.spell() == null || !(event.getSource().getEntity() instanceof ServerPlayer p)) return;
        Map<String, Scale> m = SCALES.get(p);
        Scale s = m == null ? null : m.get(sds.spell().getSpellResource().toString());
        if (s != null) event.setAmount((float) (event.getAmount() * mult(s.mult(), s.until(), p.level().getGameTime())));
    }
}
