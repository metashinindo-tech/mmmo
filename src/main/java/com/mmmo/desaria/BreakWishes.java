package com.mmmo.desaria;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.desaria.Breaks.Field;
import com.mmmo.desaria.Breaks.Kind;
import com.mmmo.economy.Money;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.Progression;
import com.mmmo.playerclass.Stat;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.fx.SkillFx;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 権能のうち 守護・自由・絆・探究・富・支配 の働き(依頼者の決定 2026-11-19・20。表は docs/notes/p4-desaria.md)。
 * 放つ・ゲージ・陣の出し入れは Breaks、ここは各権能の中身だけ。数値は私の判断の初期値。
 * 絆の権能は仲間(パーティ)にだけ働く(NPC は数えない)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class BreakWishes {

    public static final double ALLY_RANGE = 8, FAR_ALLY = 16, SHIELD_RADIUS = 2.5, SPLASH = 3, BLINK_RANGE = 16, BLINK_STEP = 8;
    public static final int SHIELD_TICKS = 200, SHIELD_STACKS = 3, CHARM_TICKS = 200, FORBID_TICKS = 1200, FORBID_TYPE_TICKS = 200, BEHIND_EVERY = 20;
    /** 投資: 上げるレベル(武器 +10・陣 +1・変身 +5)と、終わった後に下がるレベル(依頼者の指示 2026-11-20: 武器 −5・変身 −3。変身は 1 時間)。 */
    public static final int LOAN_ARMS = 10, LOAN_FIELD = 1, LOAN_MORPH = 5, ARMS_DOWN = 5, MORPH_DOWN = 3, PENALTY_LEVELS = 3, PENALTY_TICKS = 72000;
    /**
     * ヴェルの値段(依頼者の指示 2026-11-20)。雑魚 1 体ぶん = Baseline.mobVel(雑魚)、1 レベル分 = Baseline.levelIncome。
     * 身代金: 武器 雑魚 100 体・倒れる傷を耐える(防具・陣) 1 レベル分の 500%・陣を置く 雑魚 100 体・変身 毎秒 雑魚 50 体。
     * 投資(防具): 1 レベル分の 300% を払い、最大体力の 30% の吸収(強さで伸びる。最大体力まで)。
     */
    public static final double RANSOM_ARMS_MOBS = 100, RANSOM_RISE_LEVELS = 5.0, RANSOM_FIELD_MOBS = 100, RANSOM_MORPH_MOBS = 50,
            INVEST_ARMOR_LEVELS = 3.0, INVEST_ARMOR_SHIELD = 0.3;
    /** 身代金の陣: 払って置いた陣の中の味方の攻撃 ×(1 + これ × 陣の強さ)。 */
    public static final float RANSOM_FIELD_HIT = 0.5F;
    public static final float RANSOM_HIT = 3F, REVERT_MORPH = 1.3F, REVERT_GUARD = 0.7F, RISE = 0.3F;
    private static final String PENALTY_KEY = "mmmo_invest_penalty";

    private static final class W {
        int shields;
        boolean revertUsed, ransomCharged;
        final Map<String, Long> forbidden = new HashMap<>();
        UUID sworn;
        long swornUntil, nextBehind;
        int loan;
    }

    private record Point(UUID owner, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, Vec3 pos, long until) {}

    private record Charm(UUID owner, long until, boolean ally) {}

    record Ban(Set<String> moves, boolean all, long until) {}

    /** 墓標(死の継承の陣): 防具立ての体で、体力はここで数える(敵の攻撃は防具立てを壊せないので)。 */
    private static final class Tomb {
        final UUID owner;
        float health;
        final long until;

        Tomb(UUID owner, float health, long until) {
            this.owner = owner;
            this.health = health;
            this.until = until;
        }
    }

    public static final String TOMB_TAG = "mmmo_tomb";
    public static final int TOMB_TICKS = 600;
    public static final double TOMB_PULL = 8;
    private static final Map<UUID, Tomb> TOMBS = new HashMap<>();

    private static final Map<UUID, W> STATES = new HashMap<>();
    private static final List<Point> SHIELDS = new ArrayList<>();
    private static final Map<UUID, Charm> CHARMS = new HashMap<>();
    static final Map<UUID, Ban> BANS = new HashMap<>();
    /** 陣ごとの 1 人 1 回(反転・誓約の陣)。鍵 = 持ち主 + 終わる時刻。 */
    private static final Map<String, Set<UUID>> ONCE = new HashMap<>();
    private static boolean inner;

    private BreakWishes() {}

    private static W w(Player p) {
        return STATES.computeIfAbsent(p.getUUID(), k -> new W());
    }

    private static boolean on(Player p, Kind k, Form f) {
        return Breaks.on(p, k, f);
    }

    static List<ServerPlayer> allies(ServerPlayer p, double range) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer m : Parties.online(p)) if (m != p && m.isAlive() && m.level() == p.level() && m.distanceTo(p) <= range) out.add(m);
        return out;
    }

    private static String key(Field f) {
        return f.owner + ":" + f.until;
    }

    @Nullable
    private static ServerPlayer owner(ServerLevel level, Field f) {
        return level.getServer().getPlayerList().getPlayer(f.owner);
    }

    private static List<LivingEntity> foes(ServerPlayer p, AABB box, java.util.function.Predicate<LivingEntity> also) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, box, e -> e != p && e.isAlive() && !(e instanceof Player) && SkillEffects.canHit(p, e) && also.test(e));
    }

    private static AABB box(Field f) {
        return new AABB(f.center, f.center).inflate(f.radius, Math.max(4, f.radius), f.radius);
    }

    private static void teleport(ServerPlayer p, Vec3 to, @Nullable LivingEntity face) {
        p.teleportTo(to.x, to.y, to.z);
        if (face != null) p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, face.getEyePosition());
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.4F);
    }

    /** 敵の背後(敵の向きの反対 1.5 マス)。 */
    private static Vec3 behind(LivingEntity t) {
        Vec3 look = Vec3.directionFromRotation(0, t.getYRot());
        return t.position().subtract(look.scale(1.5 + t.getBbWidth() / 2));
    }

    // ---- 放つ・終わる(Breaks.start / end から)

    static void onStart(ServerPlayer p, Kind k, Form f, float scale) {
        W s = w(p);
        switch (k) {
            case REVERT -> s.revertUsed = false;
            case SHIELD -> s.shields = 0;
            case FORBID -> s.forbidden.clear();
            case BLINK -> {
                if (f == Form.ARMS) blinkTo(p);
            }
            case BORROW -> {
                if (f == Form.ARMS) {
                    ServerPlayer a = nearest(p);
                    if (a != null) SkillRunner.borrow(a, p);
                }
            }
            case OATH -> {
                if (f == Form.ARMS) {
                    ServerPlayer a = nearest(p);
                    s.sworn = a == null ? null : a.getUUID();
                    s.swornUntil = p.serverLevel().getGameTime() + Breaks.ticks(k, f, 0) * 4L;
                }
            }
            case RANSOM -> {
                if (f == Form.ARMS) {
                    long fee = Math.max(1, Math.round(Baseline.mobVel(Baseline.data(), MobRole.MINION, Progression.get(p).level()) * RANSOM_ARMS_MOBS));
                    s.ransomCharged = Money.spend(p, fee);
                }
            }
            case INVEST -> {
                if (f == Form.ARMS) s.loan = LOAN_ARMS;
                else if (f == Form.MORPH) s.loan = LOAN_MORPH;
                else if (f == Form.ARMOR) {
                    long fee = Math.max(1, Math.round(Baseline.levelIncome(Baseline.data(), Progression.get(p).level()) * INVEST_ARMOR_LEVELS));
                    if (Money.spend(p, fee)) p.setAbsorptionAmount((float) Math.min(p.getMaxHealth(), p.getMaxHealth() * INVEST_ARMOR_SHIELD * scale));
                }
                if (s.loan > 0) com.mmmo.party.LevelSync.update(p);
            }
            case WEIGHTLESS -> {
                if (f == Form.ARMOR || f == Form.MORPH) p.addEffect(new MobEffectInstance(ModEffects.WEIGHTLESS, Breaks.ticks(k, f, 0) * 2, f == Form.MORPH ? 1 : 0, false, false, false));
            }
            default -> { }
        }
    }

    static void onEnd(ServerPlayer p, Kind k, Form f) {
        W s = STATES.get(p.getUUID());
        if (s == null) return;
        switch (k) {
            case INVEST -> {
                if (s.loan > 0) {
                    if (f == Form.ARMS || f == Form.MORPH) {
                        // 前借りを返す: 本当のレベルが 武器 ARMS_DOWN・変身 MORPH_DOWN 下がる(1 まで。振った点が足りなくなったら振り直し)
                        var r = Progression.get(p);
                        int level = Math.max(1, r.level() - (f == Form.ARMS ? ARMS_DOWN : MORPH_DOWN));
                        var next = r.with(level, Math.min(r.exp(), Math.max(0L, Baseline.expToNext(level) - 1)));
                        Progression.set(p, next);
                        if (Progression.unspent(Baseline.data(), Progression.get(p)) < 0) Progression.resetStats(p, false);
                        else com.mmmo.skillboard.SkillBoard.reconcile(p);   // 魂石のマスに払った点も足りなくなったら盤を空にする(2026-12-08)
                    }
                    s.loan = 0;
                    com.mmmo.party.LevelSync.update(p);
                }
                if (f == Form.ARMOR) p.setAbsorptionAmount(0F);
            }
            case WEIGHTLESS -> p.removeEffect(ModEffects.WEIGHTLESS);
            case RANSOM -> s.ransomCharged = false;
            default -> { }
        }
    }

    @Nullable
    private static ServerPlayer nearest(ServerPlayer p) {
        ServerPlayer best = null;
        for (ServerPlayer a : allies(p, FAR_ALLY)) if (best == null || a.distanceTo(p) < best.distanceTo(p)) best = a;
        return best;
    }

    // ---- 縮地・背後(通常攻撃の動きの始まり・回避)

    /** 通常攻撃の動きが始まった(Breaks.onSwing から)。縮地(武器): 離れた敵へ一瞬で詰める。 */
    static void onSwing(ServerPlayer p) {
        if (on(p, Kind.BLINK, Form.ARMS)) blinkTo(p);
    }

    private static void blinkTo(ServerPlayer p) {
        LivingEntity t = Breaks.aimed(p, BLINK_RANGE);
        if (t == null || p.distanceTo(t) < 3.5) return;
        Vec3 dir = p.position().subtract(t.position()).multiply(1, 0, 1).normalize();
        teleport(p, t.position().add(dir.scale(1.2 + t.getBbWidth() / 2)), t);
    }

    /** 回避した(Desarias.onDodge から)。 */
    public static void onDodge(ServerPlayer p) {
        long now = p.serverLevel().getGameTime();
        if (on(p, Kind.BEHIND, Form.ARMOR) && p.getLastHurtByMob() != null && p.getLastHurtByMob().isAlive() && p.distanceTo(p.getLastHurtByMob()) < 16) {
            LivingEntity t = p.getLastHurtByMob();
            teleport(p, behind(t), t);
        } else if (Breaks.fieldAt(p, Kind.BEHIND) != null) {
            Field f = Breaks.fieldAt(p, Kind.BEHIND);
            var hit = p.level().clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), p.getEyePosition().add(p.getLookAngle().scale(f.radius * 2)),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
            Vec3 to = hit.getLocation().subtract(p.getLookAngle().scale(0.6));
            if (to.distanceTo(f.center) <= f.radius) teleport(p, new Vec3(to.x, Math.max(to.y - 1.6, p.getY() - 2), to.z), null);
        } else if (on(p, Kind.BLINK, Form.ARMOR)) {
            Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
            for (double d = BLINK_STEP; d >= 2; d -= 1) {
                Vec3 to = p.position().add(look.scale(d));
                if (p.level().noCollision(p, p.getBoundingBox().move(to.subtract(p.position())))) {
                    teleport(p, to, null);
                    break;
                }
            }
        } else if (on(p, Kind.OATH, Form.MORPH)) {
            ServerPlayer a = null;
            for (ServerPlayer m : Parties.online(p)) if (m != p && m.isAlive() && m.level() == p.level() && (a == null || m.distanceTo(p) < a.distanceTo(p))) a = m;
            if (a != null) teleport(p, a.position(), null);
        }
    }

    /** 変身の獣の攻撃の当たる敵(Morphs.attack から): 縮地 = 見えている敵の全部(16 マス・8 体)、背後 = 当てる前に敵の背後へ移る。 */
    public static List<LivingEntity> morphTargets(ServerPlayer p, List<LivingEntity> hit) {
        if (on(p, Kind.BLINK, Form.MORPH)) {
            List<LivingEntity> all = foes(p, p.getBoundingBox().inflate(BLINK_RANGE), e -> p.hasLineOfSight(e) && e.distanceTo(p) <= BLINK_RANGE);
            all.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p)));
            return all.size() > 8 ? all.subList(0, 8) : all;
        }
        if (on(p, Kind.BEHIND, Form.MORPH) && !hit.isEmpty()) teleport(p, behind(hit.get(0)), hit.get(0));
        return hit;
    }

    // ---- 傷の出入り

    /** 補正(足し算: DamageSum。依頼者の決定 2026-11-25)。 */
    @SubscribeEvent
    public static void onDamageBonus(LivingDamageEvent.Pre event) {
        if (inner) return;
        LivingEntity hurt = event.getEntity();
        if (hurt.level().isClientSide || event.getNewDamage() <= 0) return;
        Entity src = event.getSource().getEntity();
        var ds = event.getSource();
        if (src instanceof ServerPlayer a && a != hurt && !(hurt instanceof Player)) {
            if (on(a, Kind.REVERT, Form.MORPH)) com.mmmo.combat.DamageSum.outMult(hurt, ds, REVERT_MORPH);   // 反転(変身): 背後から当たった扱い
            if (on(a, Kind.SHARE, Form.MORPH)) com.mmmo.combat.DamageSum.out(hurt, ds, Math.min(0.4F, 0.1F * allies(a, ALLY_RANGE).size()));
            W s = STATES.get(a.getUUID());
            if (s != null && s.ransomCharged && on(a, Kind.RANSOM, Form.ARMS) && ds.getDirectEntity() == a) {
                s.ransomCharged = false;
                com.mmmo.combat.DamageSum.outMult(hurt, ds, RANSOM_HIT * Breaks.scale(a));   // 身代金(武器): 払った次の一撃
            }
            Field rfa = Breaks.fieldAt(a, Kind.RANSOM);
            if (rfa != null && rfa.paid) com.mmmo.combat.DamageSum.out(hurt, ds, RANSOM_FIELD_HIT * rfa.strength);   // 身代金の陣: 払って置いた陣の中の味方の攻撃
        }
        if (hurt instanceof ServerPlayer p && src instanceof LivingEntity l && !(l instanceof Player)) {
            long now = hurt.level().getGameTime();
            // 盾化(武器): 盾の近くでは半分
            for (Point pt : SHIELDS) if (pt.dim == p.level().dimension() && pt.until > now && pt.pos.distanceTo(p.position()) <= SHIELD_RADIUS) {
                com.mmmo.combat.DamageSum.cut(p, ds, 0.5);
                break;
            }
            if (on(p, Kind.REVERT, Form.MORPH)) com.mmmo.combat.DamageSum.cut(p, ds, 1 - REVERT_GUARD);   // 反転(変身): 正面から受けた扱い
        }
        if (hurt instanceof ServerPlayer p) {
            // 分け合い(防具): 近くの仲間の防具の守り
            for (ServerPlayer o : allies(p, ALLY_RANGE)) if (on(o, Kind.SHARE, Form.ARMOR)) {
                com.mmmo.combat.DamageSum.cut(p, ds, Math.min(0.8, o.getAttributeValue(ModAttributes.DAMAGE_REDUCTION) * Breaks.scale(o)));
                break;
            }
        }
    }

    /** 補正の後の傷で決まる物。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (inner) return;
        LivingEntity hurt = event.getEntity();
        if (hurt.level().isClientSide) return;
        float dmg = event.getNewDamage();
        if (dmg <= 0) return;
        Entity src = event.getSource().getEntity();
        long now = hurt.level().getGameTime();
        // 攻める側
        if (src instanceof ServerPlayer a && a != hurt && !(hurt instanceof Player)) {
            if (CHARMS.containsKey(hurt.getUUID()) && CHARMS.get(hurt.getUUID()).ally) dmg = 0F;   // 隷属した敵は味方
        }
        // 隷属した敵は味方を傷つけない
        if (src instanceof LivingEntity l && CHARMS.containsKey(l.getUUID()) && CHARMS.get(l.getUUID()).ally && hurt instanceof Player) dmg = 0F;
        // 受ける側
        if (hurt instanceof ServerPlayer p) {
            LivingEntity foe = src instanceof LivingEntity l && !(l instanceof Player) ? l : null;
            W s = w(p);
            boolean projectile = event.getSource().getDirectEntity() instanceof Projectile;
            if (foe != null) {
                if (on(p, Kind.REVERT, Form.ARMOR) && !s.revertUsed) {
                    s.revertUsed = true;
                    p.heal(dmg * Breaks.scale(p));   // 反転(防具): 受ける傷が回復に(1 回)
                    dmg = 0F;
                }
                Field rf = Breaks.fieldAt(p, Kind.REVERT);
                if (dmg > 0 && rf != null && ONCE.computeIfAbsent(key(rf), k -> new HashSet<>()).add(p.getUUID())) {
                    p.heal(dmg);
                    dmg = 0F;
                }
                if (on(p, Kind.SHIELD, Form.ARMOR)) {
                    if (s.shields > 0) {
                        s.shields--;
                        dmg = 0F;
                    } else s.shields = Math.min(SHIELD_STACKS, s.shields + 1);
                }
                if (on(p, Kind.SHIELD, Form.MORPH)) {
                    Vec3 to = foe.position().subtract(p.position()).multiply(1, 0, 1);
                    if (to.lengthSqr() > 0.01 && SkillEffects.facing(p).dot(to.normalize()) > 0.3) dmg = 0F;   // 城壁: 正面は全て止める
                }
                if (on(p, Kind.TURN, Form.ARMOR)) {
                    // 同士討ち(防具): 攻撃が曲がり、攻撃した敵の近くの敵に当たる
                    LivingEntity other = foes(p, foe.getBoundingBox().inflate(6), e -> e != foe).stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(foe))).orElse(null);
                    if (other != null) {
                        Breaks.hurtInner(other, p, dmg);
                        dmg = 0F;
                    }
                }
                if (on(p, Kind.FORBID, Form.ARMOR)) {
                    String type = projectile ? "shot" : "melee";
                    Long until = s.forbidden.get(type);
                    if (until != null && until > now) dmg = 0F;
                    else s.forbidden.put(type, now + FORBID_TYPE_TICKS);
                }
                if (on(p, Kind.THRALL, Form.ARMOR) && foe instanceof MmmoMob mm && mm.mobLevel() < Progression.get(p).level()) dmg = 0F;
            }
            // 等価: 受けた傷がマナに / 体力とマナが 1 つの器
            double ratio = p.getAttributeValue(AttributeRegistry.MAX_MANA) / Math.max(1, p.getMaxHealth());
            MagicData magic = MagicData.getPlayerMagicData(p);
            if (dmg > 0 && on(p, Kind.EQUAL, Form.MORPH) && magic.getMana() > 0) {
                float absorb = (float) Math.min(dmg, magic.getMana() / ratio);
                magic.setMana((float) (magic.getMana() - absorb * ratio));
                dmg -= absorb;
            }
            float manaGain = on(p, Kind.EQUAL, Form.ARMOR) ? Breaks.scale(p) : Breaks.fieldAt(p, Kind.EQUAL) != null ? 0.5F : 0F;
            if (dmg > 0 && manaGain > 0) com.mmmo.loot.GearIds.addMana(p, dmg * ratio * manaGain);
            // 倒れる傷
            if (dmg >= p.getHealth()) dmg = fatal(p, dmg, s, now);
        }
        event.setNewDamage(Math.max(0F, dmg));
    }

    /** 身代金の陣を置く(Breaks.plantField から): 持ち主が雑魚 RANSOM_FIELD_MOBS 体ぶんを払えば、陣の中の味方の攻撃が強まる。 */
    static boolean payRansomField(ServerPlayer p) {
        return Money.spend(p, Math.max(1, Math.round(Baseline.mobVel(Baseline.data(), MobRole.MINION, Progression.get(p).level()) * RANSOM_FIELD_MOBS)));
    }

    /** 倒れる傷を受けた時の権能(身代金・誓約・分け合いの陣・誓約の陣)。 */
    private static float fatal(ServerPlayer p, float dmg, W s, long now) {
        long fee = Math.max(1, Math.round(Baseline.levelIncome(Baseline.data(), Progression.get(p).level()) * RANSOM_RISE_LEVELS));
        if (on(p, Kind.RANSOM, Form.ARMOR) && Money.spend(p, fee)) return rise(p);
        Field rf = Breaks.fieldAt(p, Kind.RANSOM);
        if (rf != null) {
            ServerPlayer o = rf.owner.equals(p.getUUID()) ? p : owner(p.serverLevel(), rf);
            if (o != null && Money.spend(o, fee)) return rise(p);
        }
        for (ServerPlayer o : Parties.online(p)) if (o != p && o.isAlive() && on(o, Kind.OATH, Form.ARMOR)) {
            // 誓約(防具): 仲間が倒れると、距離に関係なく体力を半分渡して起こす
            float half = o.getHealth() / 2;
            o.setHealth(Math.max(1F, o.getHealth() - half));
            p.setHealth(Math.max(1F, half));
            return 0F;
        }
        Field of = Breaks.fieldAt(p, Kind.OATH);
        if (of != null && ONCE.computeIfAbsent(key(of), k -> new HashSet<>()).add(p.getUUID())) return rise(p);
        Field sf = Breaks.fieldAt(p, Kind.SHARE);
        if (sf != null) {
            for (ServerPlayer o : Parties.online(p)) if (o != p && o.isAlive() && sf.contains(o) && o.getHealth() > 1) {
                p.setHealth(1F);   // 分け合いの陣: 誰かが立っている限り倒れない
                return 0F;
            }
        }
        return dmg;
    }

    private static float rise(ServerPlayer p) {
        p.setHealth(Math.max(p.getHealth(), p.getMaxHealth() * RISE));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.TOTEM_USE, net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 1.2F);
        return 0F;
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (inner) return;
        LivingEntity hurt = event.getEntity();
        float dmg = event.getNewDamage();
        if (dmg <= 0 || hurt.level().isClientSide || hurt instanceof Player) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer a) || a == hurt) return;
        boolean direct = event.getSource().getDirectEntity() == a && !SkillEffects.applying();
        long now = a.serverLevel().getGameTime();
        float k = Breaks.scale(a);
        if (direct && on(a, Kind.BEHIND, Form.ARMS) && hurt.isAlive() && now >= w(a).nextBehind) {
            w(a).nextBehind = now + BEHIND_EVERY;
            teleport(a, behind(hurt), hurt);   // 背後(武器)
        }
        if (direct && on(a, Kind.WEIGHTLESS, Form.ARMS) && !a.onGround()) {
            inner = true;
            try {
                for (LivingEntity e : foes(a, hurt.getBoundingBox().inflate(SPLASH), e -> e != hurt)) Breaks.hurtInner(e, a, dmg * 0.5F * k);   // 無重(武器): 空中の攻撃が範囲
            } finally {
                inner = false;
            }
        }
        if (direct && on(a, Kind.SHARE, Form.ARMS)) {
            inner = true;
            try {
                for (ServerPlayer o : allies(a, ALLY_RANGE)) Breaks.hurtInner(hurt, o, (float) o.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.5F * k);   // 分け合い(武器)
            } finally {
                inner = false;
            }
        }
        boolean boss = Breaks.boss(hurt);
        if (on(a, Kind.TURN, Form.ARMS) || on(a, Kind.TURN, Form.MORPH)) charm(a, hurt, CHARM_TICKS / 2, false);
        if (!boss && (on(a, Kind.THRALL, Form.ARMS) || on(a, Kind.THRALL, Form.MORPH))) charm(a, hurt, Math.round(CHARM_TICKS * k), true);
        if (hurt instanceof MmmoMob mm && mm.moveGoal() != null) {
            if (on(a, Kind.FORBID, Form.ARMS) && mm.moveGoal().current() != null) {
                Ban b = BANS.get(hurt.getUUID());
                Set<String> moves = b == null ? new HashSet<>() : new HashSet<>(b.moves);
                moves.add(mm.moveGoal().current().id);
                BANS.put(hurt.getUUID(), new Ban(moves, b != null && b.all, now + FORBID_TICKS));
            }
            if (on(a, Kind.FORBID, Form.MORPH)) BANS.put(hurt.getUUID(), new Ban(Set.of(), true, now + CHARM_TICKS));
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide || dead instanceof Player || !(dead.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        CHARMS.remove(dead.getUUID());
        BANS.remove(dead.getUUID());
        if (event.getSource().getEntity() instanceof ServerPlayer a && on(a, Kind.SHIELD, Form.ARMS)) {
            SHIELDS.add(new Point(a.getUUID(), level.dimension(), dead.position(), now + Math.round(SHIELD_TICKS * Breaks.scale(a))));   // 盾化(武器)
            SkillFx.send(level, SkillFx.Kind.CIRCLE, dead.position(), 0F, (float) SHIELD_RADIUS, 0, 0x5A8AE0, true);
        }
        // 隷属の陣: 倒れた敵が 10 秒 味方として起き上がる(本作の敵・ボス以外。報酬は無い)
        if (dead instanceof MmmoMob mm && !mm.summoned() && !Breaks.boss(dead)) {
            for (Field f : Breaks.fields()) {
                if (f.simple || f.kind != Kind.THRALL || f.until <= now || !f.contains(dead)) continue;
                ServerPlayer o = owner(level, f);
                if (o == null) break;
                Entity copy = dead.getType().create(level);
                if (copy instanceof MmmoMob c) {
                    c.moveTo(dead.getX(), dead.getY(), dead.getZ(), dead.getYRot(), 0);
                    c.setSummoned(true);
                    level.addFreshEntity(c);
                    c.setHealth(c.getMaxHealth() * 0.5F);
                    charm(o, c, Math.round(CHARM_TICKS * f.strength), true);
                }
                break;
            }
        }
    }

    // ---- 墓標(死の継承の陣)

    /** 墓標を立てる(Breaks.fieldDeath から)。 */
    static void tomb(ServerPlayer owner, ServerLevel level, Vec3 at, float health) {
        net.minecraft.world.entity.decoration.ArmorStand stand = new net.minecraft.world.entity.decoration.ArmorStand(level, at.x, at.y, at.z);
        stand.addTag(TOMB_TAG);
        stand.setCustomName(net.minecraft.network.chat.Component.translatable("mmmo.desaria.tomb"));
        stand.setCustomNameVisible(true);
        stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SKELETON_SKULL));
        TOMBS.put(stand.getUUID(), new Tomb(owner.getUUID(), Math.max(1F, health), level.getGameTime() + TOMB_TICKS));
        if (!level.addFreshEntity(stand)) {
            TOMBS.remove(stand.getUUID());
            return;
        }
        SkillFx.send(level, SkillFx.Kind.CIRCLE, at, 0F, 1.5F, 0, 0xE05A3A, true);
        pullTo(stand, level);
    }

    /** 近くの敵の狙いを墓標へ。 */
    private static void pullTo(LivingEntity stand, ServerLevel level) {
        for (Mob m : level.getEntitiesOfClass(Mob.class, stand.getBoundingBox().inflate(TOMB_PULL), m -> m.isAlive() && m instanceof net.minecraft.world.entity.monster.Enemy && !CHARMS.containsKey(m.getUUID())))
            m.setTarget(stand);
    }

    public static int tombs() {
        return TOMBS.size();
    }

    @Nullable
    private static LivingEntity tombNear(Entity e) {
        if (TOMBS.isEmpty() || !(e.level() instanceof ServerLevel level)) return null;
        for (UUID id : TOMBS.keySet()) if (level.getEntity(id) instanceof LivingEntity t && t.isAlive() && t.distanceTo(e) <= TOMB_PULL) return t;
        return null;
    }

    /** 墓標が受けた傷(防具立てとしては壊れない。ここで体力を減らす)。 */
    @SubscribeEvent
    public static void onTombHurt(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        Tomb t = TOMBS.get(event.getEntity().getUUID());
        if (t == null) return;
        event.setCanceled(true);
        if (event.getSource().getEntity() instanceof Player) return;   // 味方は壊さない
        t.health -= event.getAmount();
        if (t.health <= 0) breakTomb(event.getEntity());
    }

    private static void breakTomb(LivingEntity stand) {
        TOMBS.remove(stand.getUUID());
        if (stand.level() instanceof ServerLevel level) level.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, stand.getX(), stand.getY() + 1, stand.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
        stand.discard();
    }

    /** 再起動などで残った墓標は消す。 */
    @SubscribeEvent
    public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity().getTags().contains(TOMB_TAG) && !TOMBS.containsKey(event.getEntity().getUUID())) event.setCanceled(true);
    }

    // ---- 同士討ち・隷属

    static void charm(ServerPlayer owner, LivingEntity e, int ticks, boolean ally) {
        if (!(e instanceof Mob)) return;
        Charm was = CHARMS.get(e.getUUID());
        CHARMS.put(e.getUUID(), new Charm(owner.getUUID(), owner.serverLevel().getGameTime() + ticks, ally || (was != null && was.ally)));
        retarget((Mob) e, (ServerLevel) e.level());
        if (ally) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false, false));
    }

    private static void retarget(Mob m, ServerLevel level) {
        LivingEntity t = level.getEntitiesOfClass(LivingEntity.class, m.getBoundingBox().inflate(16),
                        e -> e != m && e.isAlive() && !(e instanceof Player) && !(CHARMS.containsKey(e.getUUID()) && CHARMS.get(e.getUUID()).ally) && e instanceof net.minecraft.world.entity.monster.Enemy)
                .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(m))).orElse(null);
        m.setTarget(t);
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity t = event.getNewAboutToBeSetTarget();
        if (!(t instanceof ServerPlayer p)) return;
        if (tombNear(event.getEntity()) != null) {
            event.setCanceled(true);   // 墓標の近くの敵はプレイヤーを狙わない
            return;
        }
        Charm c = CHARMS.get(event.getEntity().getUUID());
        if (c != null && c.until > p.level().getGameTime()) {
            event.setCanceled(true);   // 同士討ち・隷属の間はプレイヤーを狙わない
            return;
        }
        if (on(p, Kind.THRALL, Form.ARMOR) && event.getEntity() instanceof MmmoMob mm && mm.mobLevel() < Progression.get(p).level()) event.setCanceled(true);
    }

    /** 禁止: その技を使えるか(mob/ai/MoveGoal から)。 */
    public static boolean allowed(MmmoMob mob, Move m) {
        Ban b = BANS.get(mob.getUUID());
        long now = mob.level().getGameTime();
        if (b != null) {
            if (b.until <= now) BANS.remove(mob.getUUID());
            else if (b.all || b.moves.contains(m.id)) return false;
        }
        // 禁止の陣: 陣の中の敵は大技(重い・必殺の段)を使えない
        return m.grade().ordinal() < HitGrade.HEAVY.ordinal() || Breaks.fieldOn(mob, Kind.FORBID) == null;
    }

    // ---- 誓約(武器)・投資

    /** 倒した人を誓約(武器)で指名している人(倒した扱いにもなる)。 */
    public static List<ServerPlayer> sworn(ServerPlayer killer) {
        List<ServerPlayer> out = new ArrayList<>();
        long now = killer.serverLevel().getGameTime();
        for (ServerPlayer o : Parties.online(killer)) {
            W s = STATES.get(o.getUUID());
            if (o != killer && s != null && killer.getUUID().equals(s.sworn) && s.swornUntil > now && on(o, Kind.OATH, Form.ARMS)) out.add(o);
            else if (o != killer && SimpleBreaks.oath(o, killer)) out.add(o);   // 単純な誓約(武器・変身): 仲間の倒した敵も自分の物に
        }
        return out;
    }

    /**
     * 投資: レベルの増減(依頼者の指示 2026-11-20: レベルをちゃんと上げ下げする)。武器 +10・変身 +5・陣の中 +1。
     * 終わった後は本当のレベルが下がる(onEnd)。1 時間の −(PENALTY_KEY)は前の版で付いた物が切れるまで読むだけ。
     * 同行補正(party/LevelSync)の補正後のレベルに足す: 能力値の点と装備のレベルの読み替えが、そのレベルになる。
     */
    public static int levelOffset(ServerPlayer p) {
        W s = STATES.get(p.getUUID());
        int levels = s == null ? 0 : s.loan;
        if (Breaks.fieldAt(p, Kind.INVEST) != null) levels += LOAN_FIELD;
        long until = p.getPersistentData().getLong(PENALTY_KEY);
        if (until > p.level().getGameTime()) levels -= PENALTY_LEVELS;
        return levels;
    }

    // ---- 毎 tick

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0) return;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        // 盾化(武器)の盾: 近くの敵の弾を止める
        for (Iterator<Point> it = SHIELDS.iterator(); it.hasNext(); ) {
            Point pt = it.next();
            if (pt.until <= now) {
                it.remove();
                continue;
            }
            if (!pt.owner.equals(p.getUUID()) || pt.dim != level.dimension()) continue;
            for (Projectile pr : level.getEntitiesOfClass(Projectile.class, new AABB(pt.pos, pt.pos).inflate(SHIELD_RADIUS), pr -> !(pr.getOwner() instanceof Player))) pr.discard();
            if (p.tickCount % 40 == 0) SkillFx.send(level, SkillFx.Kind.CIRCLE, pt.pos, 0F, (float) SHIELD_RADIUS, 0, 0x5A8AE0, false);
        }
        // 同士討ち・隷属: 狙いを付け直す
        if (p.tickCount % 20 == 0) {
            for (Iterator<Map.Entry<UUID, Charm>> it = CHARMS.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Charm> e = it.next();
                if (!e.getValue().owner.equals(p.getUUID())) continue;
                Entity m = level.getEntity(e.getKey());
                if (e.getValue().until <= now || !(m instanceof Mob mob) || !mob.isAlive()) {
                    it.remove();
                    if (m instanceof Mob mob) mob.setTarget(null);
                    continue;
                }
                if (mob.getTarget() == null || mob.getTarget() instanceof Player || !mob.getTarget().isAlive()) retarget(mob, level);
            }
        }
        // 墓標: 時間切れで崩れ、近くの敵を引きつけ続ける(持ち主の 1 秒ごと)
        if (p.tickCount % 20 == 0) {
            for (Iterator<Map.Entry<UUID, Tomb>> it = TOMBS.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Tomb> e = it.next();
                if (!e.getValue().owner.equals(p.getUUID())) continue;
                Entity st = level.getEntity(e.getKey());
                if (!(st instanceof LivingEntity stand) || e.getValue().until <= now) {
                    it.remove();
                    if (st != null) st.discard();
                    continue;
                }
                pullTo(stand, level);
            }
        }
        // 借用(防具・変身): 仲間の強化を自分にも
        if (on(p, Kind.BORROW, Form.ARMOR) || on(p, Kind.BORROW, Form.MORPH)) copyBuffs(allies(p, ALLY_RANGE), List.of(p));
        // 誓約(変身): 仲間の居場所が見える
        if (on(p, Kind.OATH, Form.MORPH) && p.tickCount % 20 == 0)
            for (ServerPlayer m : Parties.online(p)) if (m != p) m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false, false));
        // 盾化(変身): 城壁は遅い
        if (on(p, Kind.SHIELD, Form.MORPH)) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1, false, false, false));
        // 身代金(変身): 払ったヴェルの分だけ変身が続く(減ったマナを戻す)
        if (on(p, Kind.RANSOM, Form.MORPH) && p.tickCount % 20 == 0) {
            long fee = Math.max(1, Math.round(Baseline.mobVel(Baseline.data(), MobRole.MINION, Progression.get(p).level()) * RANSOM_MORPH_MOBS));
            if (Money.spend(p, fee)) com.mmmo.loot.GearIds.addMana(p, p.getAttributeValue(AttributeRegistry.MAX_MANA) * com.mmmo.desaria.morph.Morphs.DRAIN);
        }
        // 投資(変身)の後の 1 時間が終わった
        long pen = p.getPersistentData().getLong(PENALTY_KEY);
        if (pen > 0 && pen <= now) {
            p.getPersistentData().remove(PENALTY_KEY);
            com.mmmo.party.LevelSync.update(p);
        }
        // 自分の陣
        Field f = Breaks.field(p);
        if (f != null) tickField(p, f, level, now);
    }

    static void copyBuffs(List<ServerPlayer> from, List<ServerPlayer> to) {
        for (ServerPlayer a : from)
            for (MobEffectInstance e : a.getActiveEffects()) {
                if (e.getEffect().value().getCategory() != MobEffectCategory.BENEFICIAL || e.getEffect() == ModEffects.WEIGHTLESS) continue;
                for (ServerPlayer b : to) if (b != a && !b.hasEffect(e.getEffect()))
                    b.addEffect(new MobEffectInstance(e.getEffect(), Math.min(e.getDuration(), 100), e.getAmplifier(), true, false, true));
            }
    }

    private static void tickField(ServerPlayer owner, Field f, ServerLevel level, long now) {
        if (f.simple) return;   // 単純な権能の陣は SimpleBreaks
        switch (f.kind) {
            case SHIELD -> {
                // 陣の縁が壁: 外から入る敵の弾は消え、外の敵は押し返される(味方は通れる)
                for (Projectile pr : level.getEntitiesOfClass(Projectile.class, box(f).inflate(2), pr -> !(pr.getOwner() instanceof Player))) {
                    double dx = pr.xo - f.center.x, dz = pr.zo - f.center.z;
                    if (f.contains(pr) && dx * dx + dz * dz > (f.radius - 1) * (f.radius - 1)) pr.discard();
                }
                for (LivingEntity e : foes(owner, box(f).inflate(2), e -> !f.contains(e))) {
                    Vec3 out = e.position().subtract(f.center).multiply(1, 0, 1);
                    if (out.length() < f.radius + 1.5) e.setDeltaMovement(out.normalize().scale(0.5).add(0, 0.1, 0));
                }
            }
            case WEIGHTLESS -> {
                for (LivingEntity e : foes(owner, box(f), f::contains)) e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 30, 0, false, false, true));
                for (ServerPlayer m : Parties.online(owner)) if (f.contains(m)) m.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, 2, false, false, true));
                if (f.contains(owner)) owner.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, 2, false, false, true));
            }
            case BLINK -> {
                for (LivingEntity e : foes(owner, box(f), x -> f.contains(x) && !Breaks.boss(x))) {
                    Vec3 in = f.center.subtract(e.position()).multiply(1, 0, 1);
                    if (in.length() > 1.5) e.setDeltaMovement(in.normalize().scale(0.4 * f.strength).add(0, 0.05, 0));   // 縮地の陣: 中心へ引き寄せる
                }
            }
            case BORROW -> {
                List<ServerPlayer> in = new ArrayList<>();
                for (ServerPlayer m : Parties.online(owner)) if (f.contains(m)) in.add(m);
                if (!in.contains(owner) && f.contains(owner)) in.add(owner);
                copyBuffs(in, in);
            }
            case TURN -> {
                for (LivingEntity e : foes(owner, box(f), f::contains)) if (e instanceof Mob m && !CHARMS.containsKey(e.getUUID())) charm(owner, m, 40, false);
            }
            default -> { }
        }
    }

    // ---- 片付け

    public static void reset(ServerPlayer p) {
        STATES.remove(p.getUUID());
        TOMBS.entrySet().removeIf(e -> {
            if (!e.getValue().owner.equals(p.getUUID())) return false;
            Entity st = p.serverLevel().getEntity(e.getKey());
            if (st != null) st.discard();
            return true;
        });
        CHARMS.entrySet().removeIf(e -> e.getValue().owner.equals(p.getUUID()));
        p.removeEffect(ModEffects.WEIGHTLESS);
        p.getPersistentData().remove(PENALTY_KEY);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
        if (event.getEntity().level() instanceof ServerLevel level)
            TOMBS.entrySet().removeIf(e -> {
                if (!e.getValue().owner.equals(event.getEntity().getUUID())) return false;
                Entity st = level.getEntity(e.getKey());
                if (st != null) st.discard();
                return true;
            });
        SHIELDS.removeIf(pt -> pt.owner.equals(event.getEntity().getUUID()));
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
        SHIELDS.clear();
        CHARMS.clear();
        BANS.clear();
        ONCE.clear();
        TOMBS.clear();
    }
}
