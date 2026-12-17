package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.motion.Motions;
import com.mmmo.core.Scheduler;
import com.mmmo.skill.fx.SkillFx;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import yesman.epicfight.network.EpicFightNetworkManager;
import yesman.epicfight.registry.entries.EpicFightSkillDataKeys;
import yesman.epicfight.registry.entries.EpicFightSkills;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.SkillContainer;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 竜翼(竜槍士の 3 つ目。依頼者の指示 2026-12-17。投げ槍と置き換え)。
 * duration の間、Epic Fight の二段ジャンプ(PHANTOM_ASCENT。移動の枠 MOVER)を付け、切れたら元の枠の中身へ戻す。
 * 二段ジャンプの後(Epic Fight の「次の落下を守る」印が立っている間)の通常攻撃は、連撃の代わりに急降下の叩きつけになる。
 * 入口は 2 つ: 手元の合図(client/combat/DragoonSlamInput → DragoonSlamPayload → requestSlam。落ちている間は Epic Fight が攻撃を送らないため)と、
 * 昇っている間の Epic Fight の連撃(COMBO_ATTACK を止めて始める)。
 * 着いた所の周り SLAM_RADIUS の敵に通常攻撃の傷(攻撃力 × SLAM_SCALE。スキルの傷ではない)。二段ジャンプのたびに何度でも。
 * 付ける経路 = grant。外す経路 = 時間切れ(tick)・死亡・ログアウト・復活と入り直し(枠に残った物を外す)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class DragoonWing {

    /** 叩きつけの範囲(半径)と、攻撃力に掛ける倍率(1 = 通常攻撃の傷)。範囲は私の判断の初期値。 */
    public static final double SLAM_RADIUS = 2.5;
    public static final float SLAM_SCALE = 1F;
    /** 振り上げの後の急降下の速さ(ブロック/tick)と、着かなくても打つまでの tick。 */
    public static final double SLAM_DIVE = 1.6;
    public static final int SLAM_TIMEOUT = 40;
    /** 振り上げの間に浮く速さ(上向き)。 */
    public static final double SLAM_HOVER = 0.1;
    /** 吹き飛ばしの強さ。 */
    public static final double SLAM_KNOCK = 0.5;
    /** 着いて何 tick 経っても印が残っていたら消す(Epic Fight の落下の処理を先に通す)。 */
    public static final int STALE_GROUND_TICKS = 2;
    /** 枠に残った二段ジャンプを見る間隔(tick)。 */
    public static final int CLEAN_INTERVAL = 20;
    public static final String SLAM_MOTION = "biped/combat/spear_air_slam";
    public static final int COLOR = 0x6A9AE8;

    private static final class Wing {
        long until;
        @Nullable Skill prev;
        boolean slamming;
        int groundTicks;
    }

    private static final Map<UUID, Wing> ACTIVE = new HashMap<>();

    private DragoonWing() {}

    /** 二段ジャンプを ticks の間付ける(使い直すと長さだけ延びる)。Epic Fight の体が無ければ false。 */
    public static boolean grant(ServerPlayer p, int ticks) {
        SkillContainer c = mover(p);
        if (c == null) return false;
        Skill ascent = EpicFightSkills.PHANTOM_ASCENT.get();
        Wing w = ACTIVE.get(p.getUUID());
        boolean fresh = w == null;
        if (fresh) {
            w = new Wing();
            w.prev = c.getSkill() == ascent ? null : c.getSkill();
        }
        if (c.getSkill() != ascent) {
            if (!c.setSkill(ascent)) return false;
            sync(p, c);
        }
        w.until = p.serverLevel().getGameTime() + ticks;
        if (fresh) ACTIVE.put(p.getUUID(), w);
        return true;
    }

    /** 竜翼が効いているか。 */
    public static boolean active(Player p) {
        Wing w = ACTIVE.get(p.getUUID());
        return w != null && p.level().getGameTime() < w.until;
    }

    /** 外す(枠を元の中身へ)。 */
    public static void revoke(ServerPlayer p) {
        Wing w = ACTIVE.remove(p.getUUID());
        SkillContainer c = mover(p);
        if (c != null && c.getSkill() == EpicFightSkills.PHANTOM_ASCENT.get()) {
            c.setSkill(w != null ? w.prev : null);
            sync(p, c);
        }
    }

    /** 二段ジャンプの後で、叩きつけになる時か。 */
    public static boolean slamReady(ServerPlayer p) {
        Wing w = ACTIVE.get(p.getUUID());
        if (w == null || w.slamming || p.onGround() || !active(p)) return false;
        SkillContainer c = mover(p);
        return c != null && c.getSkill() == EpicFightSkills.PHANTOM_ASCENT.get() && jumped(c);
    }

    /** 叩きつけの最中か。 */
    public static boolean slamming(Player p) {
        Wing w = ACTIVE.get(p.getUUID());
        return w != null && w.slamming;
    }

    /** 手元からの合図(DragoonSlamPayload): 叩きつけになる時だけ始める。始めたら true。 */
    public static boolean requestSlam(ServerPlayer p) {
        if (!slamReady(p)) return false;
        startSlam(p);
        return true;
    }

    private static boolean jumped(SkillContainer c) {
        return c.getDataManager().getDataValueOptional(EpicFightSkillDataKeys.PROTECT_NEXT_FALL).orElse(false);
    }

    /** 叩きつけを始める: 動き → 振り上げの間は浮く → 急降下 → 着いたら打つ。 */
    public static void startSlam(ServerPlayer p) {
        Wing w = ACTIVE.get(p.getUUID());
        if (w == null) return;
        w.slamming = true;
        ServerLevel level = p.serverLevel();
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(p, ServerPlayerPatch.class);
        if (patch != null) patch.playAnimationSynchronized(Motions.get(SLAM_MOTION), 0F);
        MotionTiming t = MotionTiming.get(SLAM_MOTION);
        int pre = t != null ? Math.max(1, t.hitStartTick()) : 3;
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(v.x * 0.3, SLAM_HOVER, v.z * 0.3);
        p.hurtMarked = true;
        p.fallDistance = 0F;
        boolean[] done = {false};
        for (int k = pre; k <= pre + SLAM_TIMEOUT; k++) {
            int tick = k;
            Scheduler.later(level, k, () -> {
                if (done[0]) return;
                if (!p.isAlive() || p.isRemoved() || p.level() != level) {
                    done[0] = true;
                    w.slamming = false;
                    return;
                }
                p.fallDistance = 0F;   // 落ちた傷は受けない
                if ((tick > pre && p.onGround()) || tick == pre + SLAM_TIMEOUT) {
                    done[0] = true;
                    slamLand(p);
                    return;
                }
                Vec3 m = p.getDeltaMovement();
                p.setDeltaMovement(m.x * 0.5, -SLAM_DIVE, m.z * 0.5);
                p.hurtMarked = true;
            });
        }
    }

    /** 着いた所で打つ。当てた数を返す。 */
    public static int slamLand(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Wing w = ACTIVE.get(p.getUUID());
        if (w != null) w.slamming = false;
        SkillContainer c = mover(p);
        if (c != null && c.getSkill() == EpicFightSkills.PHANTOM_ASCENT.get() && jumped(c)) c.getDataManager().setDataSync(EpicFightSkillDataKeys.PROTECT_NEXT_FALL, false);
        float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * SLAM_SCALE);
        // 直接の実体を持たない傷にする(動きの打撃演出 MotionHits と二重にならないよう、演出はここで出す)
        DamageSource src = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.PLAYER_ATTACK), null, p);
        Vec3 at = p.position();
        List<LivingEntity> foes = level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(SLAM_RADIUS, 1.5, SLAM_RADIUS),
                e -> e != p && e.isAlive() && !(e instanceof Player) && SkillEffects.canHit(p, e)
                        && Math.hypot(e.getX() - at.x, e.getZ() - at.z) <= SLAM_RADIUS + e.getBbWidth() / 2);
        int n = 0;
        for (LivingEntity e : foes) {
            HitFeel.play(level, p, e, HitFeel.hitPos(p, e), HitGrade.HEAVY, HitFeel.NEUTRAL_COLOR, true);
            e.invulnerableTime = 0;
            if (!e.hurt(src, dmg)) continue;
            n++;
            double dx = at.x - e.getX(), dz = at.z - e.getZ();
            if (dx * dx + dz * dz > 1e-6) e.knockback(SLAM_KNOCK, dx, dz);
        }
        SkillFx.send(level, SkillFx.Kind.NOVA, at, p.getYRot(), (float) SLAM_RADIUS, 360, COLOR, true, p);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1F, 1F);
        return n;
    }

    /** 時間切れと、着いた後に残った印の片付け。 */
    public static void tick(ServerPlayer p) {
        Wing w = ACTIVE.get(p.getUUID());
        if (w == null) {
            if (p.tickCount % CLEAN_INTERVAL == 11) {
                SkillContainer c = mover(p);
                if (c != null && c.getSkill() == EpicFightSkills.PHANTOM_ASCENT.get()) revoke(p);   // 入り直し・復活で枠に残った物
            }
            return;
        }
        if (p.serverLevel().getGameTime() >= w.until && !w.slamming) {
            revoke(p);
            return;
        }
        if (p.onGround() && !w.slamming) {
            SkillContainer c = mover(p);
            if (c != null && jumped(c) && ++w.groundTicks >= STALE_GROUND_TICKS) {
                c.getDataManager().setDataSync(EpicFightSkillDataKeys.PROTECT_NEXT_FALL, false);
                w.groundTicks = 0;
            }
        } else w.groundTicks = 0;
    }

    @Nullable
    private static SkillContainer mover(ServerPlayer p) {
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(p, ServerPlayerPatch.class);
        return patch == null ? null : patch.getPlayerSkills().getSkillContainerFor(SkillSlots.MOVER);
    }

    private static void sync(ServerPlayer p, SkillContainer c) {
        if (p.connection == null) return;
        EpicFightNetworkManager.sendToPlayer(c.createSyncPacketToLocalPlayer(), p);
        EpicFightNetworkManager.sendToAllPlayerTrackingThisEntity(c.createSyncPacketToRemotePlayer(), p);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) tick(p);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && ACTIVE.containsKey(p.getUUID())) revoke(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) revoke(p);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) revoke(p);
    }

    /** 二段ジャンプの後の通常攻撃を叩きつけへ変える(Epic Fight の連撃を止める)。 */
    @EventBusSubscriber(modid = Mmmo.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void onSetup(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) {
            event.enqueueWork(() -> yesman.epicfight.api.event.EpicFightEventHooks.Player.COMBO_ATTACK.registerEvent(e -> {
                if (!(e.getPlayerPatch().getOriginal() instanceof ServerPlayer p)) return;
                if (slamming(p)) e.cancel();   // 手元の合図で先に始まった叩きつけを、空中の連撃で上書きさせない
                else if (slamReady(p)) {
                    e.cancel();
                    startSlam(p);
                }
            }));
        }
    }
}
