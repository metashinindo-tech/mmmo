package com.mmmo.party;

import com.mmmo.Mmmo;
import com.mmmo.combat.motion.Motions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * 戦闘不能と蘇生(指示書「デスペナルティ」。P2b)。
 * 体力が尽きる傷を受けた時、動ける仲間が近くに居れば、死なずに「戦闘不能」になる(体力 1 で止める。死亡の処理は走らない)。
 * 戦闘不能の間は動けず・攻撃できず・傷を受けず・敵に狙われない。DOWNED_TICKS の間に仲間がスキル「蘇生」を使えば、その場で復帰(罰なし)。
 * 時間切れ・本人の「町へ帰還」・近くに動ける仲間が居なくなった時は、普通に死んで町へ帰還する(経験値・衰弱・耐久の罰はこの時だけ)。
 * 組んでいない時(ソロ)と、近くに動ける仲間が居ない時は、戦闘不能にならずに死ぬ(待たずに帰還)。
 * 状態はメモリだけ。ログアウトは帰還の扱い。入る経路 = enter、解く経路 = leave(revive・giveUp が通る)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Downed {

    /** 蘇生を待てる時間(tick。指示書「30 秒」)。 */
    public static final int DOWNED_TICKS = 20 * 30;
    /** 蘇生できる仲間を数える距離(ブロック。同じ次元)。この中に動ける仲間が居ない時は、待たずに帰還する。 */
    public static final double RESCUE_RANGE = 32;
    /** 復帰した直後に傷を受けない時間(tick)。 */
    public static final int GRACE_TICKS = 40;
    /** 構えの動き(片膝をつく)と、立ち上がる動き。 */
    public static final String MOTION = "biped/living/downed", MOTION_END = "biped/living/downed_end";

    private static final ResourceLocation LOCK = Mmmo.id("downed");

    /** 戦闘不能のプレイヤー → 時間切れの時刻(地上の世界の時刻)。 */
    private static final Map<UUID, Long> UNTIL = new HashMap<>();
    /** 復帰した直後のプレイヤー → 傷を受けない時間の終わり。 */
    private static final Map<UUID, Long> GRACE = new HashMap<>();

    private Downed() {}

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    public static boolean is(ServerPlayer p) {
        return UNTIL.containsKey(p.getUUID());
    }

    /** 戦闘不能の残り(tick)。戦闘不能でなければ -1。 */
    public static int remaining(ServerPlayer p) {
        Long until = UNTIL.get(p.getUUID());
        return until == null ? -1 : (int) Math.max(0L, until - now(p.server));
    }

    /**
     * p を蘇生できる所に居る、動ける仲間が居るか。レイドの戦いの最中は、組んでいない参加者も数え、場のどこに居てもよい
     * (依頼者の報告 2026-11-27「レイドで死んだ瞬間戻される」: 組の仲間が近くに居ないと、戦闘不能を飛ばしてすぐ鐘の所へ戻っていた)。
     */
    public static boolean hasRescuer(ServerPlayer p) {
        for (ServerPlayer m : Parties.near(p, RESCUE_RANGE)) if (m != p && m.isAlive() && !is(m)) return true;
        for (ServerPlayer m : com.mmmo.world.Raids.fightMates(p)) if (m.isAlive() && !m.isSpectator() && !is(m)) return true;
        return false;
    }

    /** p の組の仲間と、同じレイドで戦っている参加者のうち、range ブロック以内の人(p を含む)。 */
    private static java.util.Set<ServerPlayer> mates(ServerPlayer p, double range) {
        java.util.Set<ServerPlayer> out = new java.util.LinkedHashSet<>(Parties.near(p, range));
        for (ServerPlayer m : com.mmmo.world.Raids.fightMates(p)) if (!m.isSpectator() && m.distanceToSqr(p) <= range * range) out.add(m);
        return out;
    }

    /** 戦闘不能・蘇生を知らせる相手(組の全員と、同じレイドで戦っている参加者)。 */
    private static java.util.Set<ServerPlayer> audience(ServerPlayer p) {
        java.util.Set<ServerPlayer> out = new java.util.LinkedHashSet<>(Parties.online(p));
        out.addAll(com.mmmo.world.Raids.fightMates(p));
        return out;
    }

    /** caster から range ブロック以内で一番近い、戦闘不能の仲間(レイドの戦いの最中は組んでいない参加者も)。居なければ null。 */
    @Nullable
    public static ServerPlayer target(ServerPlayer caster, double range) {
        ServerPlayer best = null;
        for (ServerPlayer m : mates(caster, range)) {
            if (m != caster && is(m) && (best == null || m.distanceToSqr(caster) < best.distanceToSqr(caster))) best = m;
        }
        return best;
    }

    // ---- 入る・解く

    /** 戦闘不能にする。 */
    public static void enter(ServerPlayer p) {
        UNTIL.put(p.getUUID(), now(p.server) + DOWNED_TICKS);
        lock(p, true);
        p.clearFire();
        p.setDeltaMovement(0, p.getDeltaMovement().y, 0);
        p.hurtMarked = true;
        play(p, MOTION);
        dropTargets(p);
        Component text = Component.translatable("mmmo.downed.enter", p.getGameProfile().getName());
        for (ServerPlayer m : audience(p)) m.sendSystemMessage(text);
    }

    /** 戦闘不能を解く(共通の片付け)。戦闘不能でなければ false。 */
    private static boolean leave(ServerPlayer p) {
        if (UNTIL.remove(p.getUUID()) == null) return false;
        lock(p, false);
        return true;
    }

    /** 蘇生する: 最大体力 × healthRatio で、その場に復帰する。罰なし。戦闘不能でなければ false。 */
    public static boolean revive(ServerPlayer p, @Nullable ServerPlayer by, float healthRatio) {
        if (!leave(p)) return false;
        p.setHealth(Math.max(1F, p.getMaxHealth() * healthRatio));
        if (by != null) com.mmmo.desaria.Desarias.record(by, "revive", 1);
        if (by != null) com.mmmo.passive.Passives.onRevive(by, p);   // 救いの手(パッシブ)
        GRACE.put(p.getUUID(), now(p.server) + GRACE_TICKS);
        play(p, MOTION_END);
        Component text = Component.translatable("mmmo.downed.revived", p.getGameProfile().getName(), by == null ? "" : by.getGameProfile().getName());
        for (ServerPlayer m : audience(p)) m.sendSystemMessage(text);
        return true;
    }

    /** 起きた後の無敵の時間を ticks に延ばす(龍の歌。短くはしない。2026-11-28)。 */
    public static void grace(ServerPlayer p, int ticks) {
        long until = now(p.server) + ticks;
        GRACE.merge(p.getUUID(), until, Math::max);
    }

    /** 蘇生を待たずに町へ帰還する(普通に死ぬ: 死亡の罰と復活の処理が走る)。戦闘不能でなければ false。 */
    public static boolean giveUp(ServerPlayer p) {
        if (!leave(p)) return false;
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        return true;
    }

    private static void lock(ServerPlayer p, boolean on) {
        for (var attr : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
            AttributeInstance inst = p.getAttribute(attr);
            if (inst == null) continue;
            inst.removeModifier(LOCK);
            if (on) inst.addTransientModifier(new AttributeModifier(LOCK, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void play(ServerPlayer p, String motion) {
        if (p instanceof FakePlayer) return;
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(p, LivingEntityPatch.class);
        var accessor = Motions.get(motion);
        if (patch != null && accessor != null) patch.playAnimationSynchronized(accessor, 0F);
    }

    /** p を狙っている近くの敵の狙いを外す。 */
    private static void dropTargets(ServerPlayer p) {
        for (Mob mob : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(RESCUE_RANGE), m -> m.getTarget() == p)) mob.setTarget(null);
    }

    // ---- 出来事

    /** 体力が尽きる傷: 動ける仲間が近くに居れば、体力 1 で止めて戦闘不能にする(他の軽減が済んだ後に見る)。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLethal(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        com.mmmo.arena.Arena.onLethal(event);   // 試合の間は死なない(戦闘不能より先)
        float self = com.mmmo.skill.puppet.Puppets.selfLethal(p, event.getSource(), event.getNewDamage());   // 傀儡化の間は倒れない(戦闘不能より先。2026-12-12)
        if (self >= 0F) {
            event.setNewDamage(self);
            return;
        }
        float capped = absorbLethal(p, event.getSource(), event.getNewDamage());
        if (capped >= 0F) event.setNewDamage(capped);
    }

    /**
     * 体力に入る傷 damage が体力を尽きさせ、戦闘不能にできる時は、戦闘不能にして「体力 1 で止まる傷の量」を返す。そうでなければ -1(傷はそのまま)。
     * 出来事の受け口の中身(テスト用のプレイヤーは傷を受けないので、テストはここを直接呼ぶ)。
     */
    public static float absorbLethal(ServerPlayer p, DamageSource source, float damage) {
        if (p.isSpectator() || is(p) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return -1F;
        if (damage < p.getHealth() || !hasRescuer(p)) return -1F;
        enter(p);
        return Math.max(0F, p.getHealth() - 1F);
    }

    /** 戦闘不能・復帰の直後は傷を受けない。戦闘不能のプレイヤーは傷を与えない。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (blocks(event.getEntity(), event.getSource())) event.setCanceled(true);
    }

    /** victim への source の傷を無かったことにするか(出来事の受け口の中身)。 */
    public static boolean blocks(LivingEntity victim, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (victim instanceof ServerPlayer p) {
            Long grace = GRACE.get(p.getUUID());
            if (is(p) || (grace != null && now(p.server) < grace)) return true;
        }
        return source.getEntity() instanceof ServerPlayer attacker && is(attacker);
    }

    /** 敵は戦闘不能のプレイヤーを狙わない。 */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer p && is(p)) event.setNewAboutToBeSetTarget(null);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long now = now(server);
        GRACE.values().removeIf(until -> now >= until);
        if (UNTIL.isEmpty()) return;
        boolean slow = server.getTickCount() % Parties.VITALS_INTERVAL == 0;
        List<ServerPlayer> out = new ArrayList<>();
        for (Map.Entry<UUID, Long> e : new ArrayList<>(UNTIL.entrySet())) {
            ServerPlayer p = Parties.find(server, e.getKey());
            if (p == null || p.hasDisconnected() || !p.isAlive()) {
                // 居なくなった・別の理由で死んだ: 記録だけ片付ける
                UNTIL.remove(e.getKey());
                if (p != null) lock(p, false);
                continue;
            }
            if (now >= e.getValue() || (slow && !hasRescuer(p))) out.add(p);
            else if (slow) dropTargets(p);
        }
        for (ServerPlayer p : out) {
            p.sendSystemMessage(Component.translatable("mmmo.downed.timeout"));
            giveUp(p);
        }
    }

    /** ログアウトは帰還の扱い(次に入った時は、死んだ状態から町へ復活する)。 */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            giveUp(p);
            GRACE.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        UNTIL.clear();
        GRACE.clear();
    }
}
