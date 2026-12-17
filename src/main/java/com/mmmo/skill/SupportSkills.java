package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.Scheduler;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.party.Parties;
import com.mmmo.skill.fx.SkillFx;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 補助のアクティブスキル(依頼者の指示 2026-11-17)。定義は data/mmmo/rpg/skills/&lt;名前&gt;.json(effect = "support"、spell = 名前)。tools/gen_support_skills.py が書く。
 *
 * 痺れの咆哮(paralyze_roar): 周り(半径 6)を 1.5 秒止める。ボスは 0.5 秒。
 * 多重障壁(multi_barrier): 狙いに一番近い仲間(居なければ自分)に 3 枚の障壁。1 枚が攻撃 1 回を止める。専用のエフェクト(SkillFx.Kind.BARRIER)。
 * 加速の歌(song_haste): 10 秒、近くの仲間の移動 +15%・攻撃速度 +15%。
 * 魔力の歌(song_mana): 自分のマナの 3 割を狙いに一番近い仲間へ渡し、10 秒、近くの仲間のマナ回復 +20%。
 * 戦士の歌(song_war): 10 秒、近くの仲間の与える傷 +10%・会心率 +5%・会心の倍率 +0.3。
 * 安息の歌(song_rest): 狙いに一番近い仲間(居なければ自分)の体力を最大の 3 割戻す。
 * 「仲間」は組の仲間(自分を含む)。数値で依頼者が決めていない所は私の判断(docs/notes/p4-support-skill.md)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class SupportSkills {

    public static final String EFFECT = "support";
    public static final List<String> ALL = List.of("paralyze_roar", "multi_barrier", "song_haste", "song_mana", "song_war", "song_rest");

    public static final int ROAR_TICKS = 30, ROAR_BOSS_TICKS = 10;
    public static final int BARRIER_LAYERS = 3;
    public static final double SONG_RANGE = 8, AIM_RANGE = 32, AIM_ANGLE = 45;
    public static final double HASTE_MOVE = 0.15, HASTE_TIER = 1.25, MANA_GIVE = 0.3, MANA_REGEN = 0.2, WAR_DAMAGE = 0.1, WAR_CRIT = 0.05, WAR_CRIT_DAMAGE = 0.3, REST_HEAL = 0.3;

    private static final ResourceLocation HASTE_MOVE_ID = Mmmo.id("song_haste_move"), HASTE_TIER_ID = Mmmo.id("song_haste_attack"),
            MANA_REGEN_ID = Mmmo.id("song_mana_regen"), WAR_CRIT_ID = Mmmo.id("song_war_crit"), WAR_CRIT_DAMAGE_ID = Mmmo.id("song_war_crit_damage");

    /** 障壁の残り枚数と終わる時刻、戦士の歌の終わる時刻。 */
    private static final Map<UUID, int[]> BARRIER = new HashMap<>();
    private static final Map<UUID, Long> BARRIER_END = new HashMap<>();
    private static final Map<UUID, Long> WAR_END = new HashMap<>();
    /** 戦士の歌の効き目の倍率(吟遊詩人が歌うと 1.2)。 */
    private static final Map<UUID, Double> WAR_K = new HashMap<>();

    private SupportSkills() {}

    public static int cast(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        int d = Math.max(20, def.extra().duration());
        // 吟遊詩人の調べ(2026-11-25): 歌の長さと効き目 +20%
        double k = def.spell().startsWith("song_") ? JobSkills.songScale(caster) : 1;
        d = (int) Math.round(d * k);
        Vec3 feet = caster.position();
        float yaw = caster.getYRot();
        ServerPlayer self = caster instanceof ServerPlayer sp ? sp : null;
        return switch (def.spell()) {
            case "paralyze_roar" -> {
                int n = 0;
                AABB box = caster.getBoundingBox().inflate(def.radius(), 3, def.radius());
                for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, box, t -> SkillEffects.canHit(caster, t) && t.distanceToSqr(caster) <= def.radius() * def.radius())) {
                    t.addEffect(new MobEffectInstance(ModEffects.STUN, boss(t) ? ROAR_BOSS_TICKS : ROAR_TICKS, 0, false, true), caster);
                    n++;
                }
                yield n;
            }
            case "multi_barrier" -> {
                LivingEntity t = self == null ? caster : aimedAlly(self);
                BARRIER.put(t.getUUID(), new int[]{BARRIER_LAYERS});
                BARRIER_END.put(t.getUUID(), level.getGameTime() + d);
                com.mmmo.skill.fx.Wards.raise(t, com.mmmo.skill.fx.Wards.Style.LAYERS, def.color(), d, BARRIER_LAYERS, e -> barrier(e) > 0);   // 六角の殻を重ねる(2026-12-08)
                yield 1;
            }
            case "song_haste" -> {
                for (LivingEntity a : allies(caster)) {
                    temp(level, a, Attributes.MOVEMENT_SPEED, HASTE_MOVE_ID, HASTE_MOVE * k, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, d);
                    temp(level, a, ModAttributes.ATTACK_SPEED_TIER, HASTE_TIER_ID, HASTE_TIER * k, AttributeModifier.Operation.ADD_VALUE, d);
                }
                sing(level, caster, def);
                yield 1;
            }
            case "song_mana" -> {
                if (self != null) {
                    ServerPlayer to = aimedAlly(self);
                    if (to != self) {
                        MagicData mine = MagicData.getPlayerMagicData(self), theirs = MagicData.getPlayerMagicData(to);
                        float give = mine.getMana() * (float) Math.min(1, MANA_GIVE * k);
                        float max = (float) to.getAttributeValue(AttributeRegistry.MAX_MANA);
                        float took = Math.min(give, Math.max(0, max - theirs.getMana()));
                        mine.setMana(mine.getMana() - took);
                        theirs.setMana(theirs.getMana() + took);
                        sync(self);
                        sync(to);
                        SkillFx.send(level, SkillFx.Kind.HEAL, to.position(), yaw, 1.2F, 0, 0x7AA8FF, false);
                    }
                }
                for (LivingEntity a : allies(caster))
                    temp(level, a, AttributeRegistry.MANA_REGEN, MANA_REGEN_ID, MANA_REGEN * k, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, d);
                sing(level, caster, def);
                yield 1;
            }
            case "song_war" -> {
                for (LivingEntity a : allies(caster)) {
                    WAR_END.put(a.getUUID(), level.getGameTime() + d);
                    WAR_K.put(a.getUUID(), k);
                    temp(level, a, ModAttributes.CRIT_CHANCE, WAR_CRIT_ID, WAR_CRIT * k, AttributeModifier.Operation.ADD_VALUE, d);
                    temp(level, a, ModAttributes.CRIT_DAMAGE, WAR_CRIT_DAMAGE_ID, WAR_CRIT_DAMAGE * k, AttributeModifier.Operation.ADD_VALUE, d);
                }
                sing(level, caster, def);
                yield 1;
            }
            case "song_rest" -> {
                LivingEntity t = self == null ? caster : aimedAlly(self);
                t.heal(t.getMaxHealth() * (float) (REST_HEAL * k));
                sing(level, caster, def);
                SkillFx.send(level, SkillFx.Kind.HEAL, t.position(), yaw, 1.6F, 0, def.color(), true);
                yield 1;
            }
            default -> {
                Mmmo.LOGGER.error("補助スキル {} は無い", def.spell());
                yield 0;
            }
        };
    }

    // ---- 傷の出入り

    /** 多重障壁: 相手の居る攻撃を 1 回止めて 1 枚減らす。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGH)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() != null && block(event.getEntity())) event.setCanceled(true);
    }

    /** 障壁で止めたら true(GameTest からも呼ぶ)。 */
    public static boolean block(LivingEntity e) {
        int[] left = BARRIER.get(e.getUUID());
        if (left == null || left[0] <= 0) return false;
        Long end = BARRIER_END.get(e.getUUID());
        if (end == null || e.level().getGameTime() > end) {
            BARRIER.remove(e.getUUID());
            return false;
        }
        left[0]--;
        com.mmmo.skill.fx.Wards.count(e, com.mmmo.skill.fx.Wards.Style.LAYERS, left[0], com.mmmo.skill.fx.Wards.CRACK);   // 外の 1 枚が割れる(2026-12-08)
        if (left[0] <= 0) BARRIER.remove(e.getUUID());
        return true;
    }

    public static int barrier(LivingEntity e) {
        int[] left = BARRIER.get(e.getUUID());
        return left == null ? 0 : left[0];
    }

    /** 戦士の歌: 与える傷 +10%。 */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity a) || a == event.getEntity()) return;
        Long end = WAR_END.get(a.getUUID());
        if (end != null && a.level().getGameTime() <= end) com.mmmo.combat.DamageSum.out(event.getEntity(), event.getSource(), WAR_DAMAGE * WAR_K.getOrDefault(a.getUUID(), 1.0));   // 足し算(2026-11-25)
    }

    public static boolean warSong(LivingEntity e) {
        Long end = WAR_END.get(e.getUUID());
        return end != null && e.level().getGameTime() <= end;
    }

    // ---- 道具

    /** 狙い(見ている向き)に一番近い仲間(自分以外。組の仲間で、見えている所)。居なければ自分。 */
    public static ServerPlayer aimedAlly(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), dir = p.getLookAngle();
        double best = Math.cos(Math.toRadians(AIM_ANGLE));
        ServerPlayer out = p;
        for (ServerPlayer m : Parties.near(p, AIM_RANGE)) {
            if (m == p || !m.isAlive()) continue;
            Vec3 to = m.getBoundingBox().getCenter().subtract(eye);
            double len = to.length();
            if (len < 1.0E-3) continue;
            double cos = to.dot(dir) / len;
            if (cos <= best || !p.hasLineOfSight(m)) continue;
            best = cos;
            out = m;
        }
        return out;
    }

    /** 近くの仲間(自分を含む)。 */
    public static List<LivingEntity> allies(LivingEntity caster) {
        List<LivingEntity> out = new ArrayList<>();
        if (caster instanceof ServerPlayer p) out.addAll(Parties.near(p, SONG_RANGE));
        else out.add(caster);
        return out;
    }

    private static void sing(ServerLevel level, LivingEntity caster, SkillDef def) {
        level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.8F, 1.2F);
    }

    private static void temp(ServerLevel level, LivingEntity e, Holder<Attribute> attr, ResourceLocation id, double amount, AttributeModifier.Operation op, int ticks) {
        AttributeInstance a = e.getAttribute(attr);
        if (a == null) return;
        a.removeModifier(id);
        AttributeModifier m = new AttributeModifier(id, amount, op);
        a.addTransientModifier(m);
        com.mmmo.combat.buff.BuffFx.onAttribute(e, attr, amount, ticks);      // 強化を受けた演出(プレイヤーだけ)
        // 掛け直した時は新しい方を残す(前の予約が新しい強化を早く外さないように。2026-11-26 の点検で直した)
        Scheduler.later(level, ticks, () -> {
            if (a.getModifier(id) == m) a.removeModifier(id);
        });
    }

    private static void sync(ServerPlayer p) {
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new SyncManaPacket(MagicData.getPlayerMagicData(p)));
    }

    private static boolean boss(LivingEntity e) {
        return e instanceof MmmoMob m && m.def().role() == MobRole.BOSS;
    }

    /** サーバーが止まったら忘れる(シングルで別のワールドへ入り直した時に、前のワールドの状態を持ち越さない。2026-12-09 の点検)。 */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        BARRIER.clear();
        BARRIER_END.clear();
        WAR_END.clear();
        WAR_K.clear();
    }
}
