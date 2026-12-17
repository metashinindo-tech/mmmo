package com.mmmo.desaria;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.Scheduler;
import com.mmmo.core.balance.Baseline;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.skill.SkillRunner;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * 最終スキル(依頼者の決定 2026-11-14: 形態 7 = 最後の形態で必殺スキルを置き換える。中身は型ごとの 5 種、色と名前は願い。
 * 代償は長い待ち + 使った後に弱る。資料「<エンブリオ>設定まとめ」の最終スキル・コル・レオニスの必殺と最終の兼用から)。
 * 必殺の枠(Q)で使う(SkillRunner.use から)。必殺と同じく顕現している時だけ・必殺ゲージが満ちている時だけ。
 * <ul>
 *   <li>武具「極の一閃」: 前の扇(半径 ARMS_RANGE)の敵へ 攻撃力 × ARMS_SCALE × 性能 の一撃。</li>
 *   <li>鎧装「不滅」: DURATION の間、倒れない(体力 1 で止まる)・受ける傷 ARMOR_CUT 減。</li>
 *   <li>領域「万象の陣」: 待ちを無視して 半径 FIELD_RADIUS・強さ FIELD_SCALE 倍の陣を DURATION の間(ルールは体に纏う強さ FIELD_SCALE 倍)。</li>
 *   <li>召喚「百鬼招来」: DURATION の間、呼ぶ数が SUMMON_COUNT 倍・傷 SUMMON_DAMAGE 倍・マナを使わない。</li>
 *   <li>変身「神獣化」: DURATION の間、獣が MORPH_SIZE 倍の大きさ・攻撃 MORPH_DAMAGE 倍・マナが減らない。</li>
 * </ul>
 * 代償(依頼者の指示 2026-11-14): 使うとレベルが LEVEL_COST 下がる(その段の経験値は 0 に戻る)。待ち COOLDOWN(ゲーム内 1 日)。
 * 状態はメモリだけ(サーバーを止めると待ちも消える)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class FinalSkill {

    public static final int COOLDOWN = 24000, DURATION = 600, ARMS_DURATION = 20, LEVEL_COST = 5;
    public static final double ARMS_SCALE = 10.0, ARMS_RANGE = 8.0, ARMOR_CUT = 0.5, FIELD_RADIUS = 32.0, FIELD_SCALE = 3.0;
    public static final int SUMMON_COUNT = 2;
    public static final double SUMMON_DAMAGE = 1.5, MORPH_DAMAGE = 2.0;
    public static final float MORPH_SIZE = 1.8F;

    private record Active(Form form, long until, int serial) {}

    private static final Map<UUID, Long> READY_AT = new HashMap<>();
    private static final Map<UUID, Active> ACTIVE = new HashMap<>();
    private static int serial;

    private FinalSkill() {}

    /** 最終スキルを持っているか(最後の形態)。 */
    public static boolean has(Player p) {
        DesariaData data = Desarias.get(p);
        return data.hatched() && data.tier() >= Baseline.data().desaria().maxTier();
    }

    /** 今その型の最終スキルが効いているか。 */
    public static boolean active(Player p, Form form) {
        Active a = ACTIVE.get(p.getUUID());
        return a != null && a.form == form && a.until > p.level().getGameTime();
    }

    public static long cooldownLeft(ServerPlayer p) {
        return Math.max(0, READY_AT.getOrDefault(p.getUUID(), 0L) - p.serverLevel().getGameTime());
    }

    /** 名前《終の言葉、モチーフ》(言葉は型ごと)。 */
    public static MutableComponent name(DesariaData data) {
        return Component.literal("《").append(Component.translatable("desaria.mmmo.final_word." + Form.effective(data.form()).id())).append("、")
                .append(Component.translatable("desaria.mmmo.motif." + data.motif())).append("》");
    }

    private static int color(Player p) {
        Wish w = Wish.of(Desarias.get(p).wish());
        return w == null ? 0xFFFFFF : w.color();
    }

    private static double power(Player p) {
        return 1 + Desarias.get(p).power() * Baseline.data().desaria().powerStep();
    }

    /** 使う(必殺の枠)。 */
    public static SkillRunner.Result use(ServerPlayer p) {
        if (!has(p)) return SkillRunner.Result.NO_ULTIMATE;
        if (!Desarias.manifested(p)) return SkillRunner.Result.NO_ARMS;
        if (!p.isAlive() || p.isSpectator()) return SkillRunner.Result.BUSY;
        long left = cooldownLeft(p);
        if (left > 0) {
            p.displayClientMessage(Component.translatable("mmmo.desaria.final.cooldown", (left + 1199) / 1200), true);
            return SkillRunner.Result.BUSY;
        }
        if (SkillRunner.gauge(p) < SkillRunner.GAUGE_MAX) return SkillRunner.Result.NO_GAUGE;
        SkillRunner.setGauge(p, 0F);
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        Form form = Desarias.form(p);
        int dur = form == Form.ARMS ? ARMS_DURATION : DURATION;
        Active a = new Active(form, now + dur, ++serial);
        ACTIVE.put(p.getUUID(), a);
        READY_AT.put(p.getUUID(), now + COOLDOWN);
        int color = color(p);
        DesariaData data = Desarias.get(p);
        p.server.getPlayerList().broadcastSystemMessage(Component.translatable("mmmo.desaria.final.used", p.getDisplayName(), name(data)), false);
        level.sendParticles(new DustParticleOptions(Vec3.fromRGB24(color).toVector3f(), 2.0F), p.getX(), p.getY() + 1, p.getZ(), 80, 1.2, 1.2, 1.2, 0);
        level.playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.7F, 1.4F);
        MobFx.play(level, MobFx.Kind.ROAR, p.position().add(0, 1, 0), 6.0, color);
        switch (form) {
            case ARMS -> {
                float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * ARMS_SCALE * power(p));
                Vec3 look = p.getLookAngle();
                MobFx.play(level, MobFx.Kind.SWEEP, p.position().add(look.x * ARMS_RANGE * 0.5, 1, look.z * ARMS_RANGE * 0.5), p.getYRot(), ARMS_RANGE, color);
                for (LivingEntity e : front(p, ARMS_RANGE)) {
                    HitFeel.play(level, p, e, HitFeel.hitPos(p, e), HitGrade.ULTIMATE, color);
                    e.invulnerableTime = 0;
                    e.hurt(p.damageSources().playerAttack(p), dmg);
                }
            }
            case FIELD -> Domain.plantFinal(p, FIELD_RADIUS, FIELD_SCALE, DURATION);
            case MORPH -> com.mmmo.desaria.morph.Morphs.refresh(p);
            default -> { }
        }
        // 代償: レベルが下がる(効果を出した後)
        int lv = com.mmmo.playerclass.Progression.get(p).level();
        com.mmmo.playerclass.Progression.setLevel(p, lv - com.mmmo.playerclass.Mastery.finalLevelCost(p, LEVEL_COST));   // 極め度 100% で軽い(2026-11-16)
        p.sendSystemMessage(Component.translatable("mmmo.desaria.final.spent", lv, com.mmmo.playerclass.Progression.get(p).level()));
        int mine = a.serial;
        Scheduler.later(level, dur, () -> end(p, mine));
        return SkillRunner.Result.OK;
    }

    /** 効果が切れる(変身の大きさを戻す)。 */
    private static void end(ServerPlayer p, int serialOf) {
        Active a = ACTIVE.get(p.getUUID());
        if (a == null || a.serial != serialOf) return;
        ACTIVE.remove(p.getUUID());
        if (!p.isRemoved() && a.form == Form.MORPH) com.mmmo.desaria.morph.Morphs.refresh(p);
    }

    private static List<LivingEntity> front(ServerPlayer p, double range) {
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), e -> e.isAlive() && e instanceof Enemy)) {
            Vec3 to = e.position().subtract(p.position());
            Vec3 toFlat = new Vec3(to.x, 0, to.z);
            if (toFlat.length() > range + e.getBbWidth() * 0.5) continue;
            if (toFlat.length() > 1.0 && toFlat.normalize().dot(flat) < 0.3) continue;
            out.add(e);
        }
        return out;
    }

    /** 鎧装「不滅」: 受ける傷が減る(足し算の補正: DamageSum。2026-11-25)。 */
    @SubscribeEvent
    public static void onDamageBonus(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p, Form.ARMOR)) com.mmmo.combat.DamageSum.cut(p, event.getSource(), ARMOR_CUT);
    }

    /** 鎧装「不滅」: 倒れない。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !active(p, Form.ARMOR)) return;
        float dmg = event.getNewDamage();
        if (dmg >= p.getHealth()) dmg = Math.max(0F, p.getHealth() - 1F);
        event.setNewDamage(dmg);
    }

    /** テスト用: 待ちと効果を消す。 */
    public static void reset(ServerPlayer p) {
        READY_AT.remove(p.getUUID());
        ACTIVE.remove(p.getUUID());
    }

    @Nullable
    static Form activeForm(Player p) {
        Active a = ACTIVE.get(p.getUUID());
        return a == null ? null : a.form;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        READY_AT.clear();
        ACTIVE.clear();
    }
}
