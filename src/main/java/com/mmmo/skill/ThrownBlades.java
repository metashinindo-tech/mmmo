package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.Scheduler;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.playerclass.JobTraits;
import com.mmmo.skill.fx.SkillFx;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 投刃士の刃(依頼者の指示 2026-11-27。前の「刃投げ・刃渡り・刃の回収」は置き換え)。
 * <ul>
 *   <li>通常攻撃で刃を 1 本ずつ投げる(combat/motion/MmmoShotAnimation → onThrow)。出しておけるのは MAX 本。多く投げたら古い刃から消える。</li>
 *   <li>敵に当たった刃は刺さったまま残る(STUCK_TICKS)。敵が倒れるか時間が過ぎたら、その場に落ちる。地面や壁に当たった刃はそこに残る(GROUND_TICKS)。</li>
 *   <li>入れ替え(スキル1・blade_swap): 刃が 1 本 = 自分と刃の所の物(刺さった敵・落ちた刃)が入れ替わる。
 *       2 本 = 2 本の刃の所の物が入れ替わる(敵と敵・敵と落ちた刃)。2 本とも落ちた刃なら、見ている向きに近い方の刃と自分が入れ替わる。刃が無ければ使えない。</li>
 *   <li>爆ぜ刃(スキル2・blade_burst。2026-11-28 に全回収と置き換え): 出している刃を全部その場で爆発させる。刺さっていた敵には追い打ち。刃は消える。</li>
 *   <li>霧切(必殺技・knife_rain): 周りに刃を円にばら撒き、敵に近い刃から刃へ跳んで STORM_JUMPS 回斬る → 真ん中へ戻って全部の刃を引き寄せ、円の中を斬る。</li>
 * </ul>
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class ThrownBlades {

    public static final String SWAP = "blade_swap", BURST = "blade_burst", WALK = "blade_walk", STORM = "knife_rain";   // 爆ぜ刃は全回収と置き換え(依頼者の指示 2026-11-28)
    /** 出しておける刃の数(依頼者の決定 2026-11-27「出せる刃の数を二つ」)。 */
    public static final int MAX = 2;
    /** 敵に刺さった刃が残る時間(10 秒。依頼者の決定 2026-11-27)。地面の刃が残る時間(私の判断 20 秒)。 */
    public static final int STUCK_TICKS = 200, GROUND_TICKS = 400;
    public static final net.minecraft.resources.ResourceLocation EVADE_ID = com.mmmo.Mmmo.id("blade_walk_evade");
    /** 刃を確かめる間隔(tick)。 */
    public static final int CHECK_INTERVAL = 5;
    /** 使える刃の遠さ(これより離れた刃は入れ替え・回収に使えない)。 */
    public static final double RANGE = 32;
    /** 爆ぜ刃: 1 本の爆発の半径、刺さっていた敵への追い打ち(scale に対する倍率。私の判断)。 */
    public static final double BURST_RADIUS = 3.0;
    public static final float BURST_STUCK = 0.75F;
    /** 霧切: 刃の数(= 跳ぶ回数)、跳ぶ間隔(tick。動きの 0.15 秒)、最後の回収までの tick(動きの 1.75 − 0.50 秒)、1 回の斬る半径、跳ぶ斬りの合計の割合(残りが最後の回収)。 */
    public static final int STORM_JUMPS = 8, STORM_STEP = 3, STORM_FINAL = 25;
    public static final double STORM_CUT = 2.5;
    public static final float STORM_JUMP_SHARE = 0.6F;
    /** 見た目の色(刃の筋)。 */
    public static final int COLOR = 0xC8D0E0;

    private static final class Blade {
        /** 刺さった敵の番号(-1 = 落ちている)。 */
        int target = -1;
        /** 落ちている所(立てる所)。刺さっている間は最後に見た敵の所。 */
        Vec3 at;
        @Nullable BladeMarker marker;
        long until;
        boolean gone;
    }

    private static final Map<UUID, List<Blade>> OWN = new HashMap<>();

    private ThrownBlades() {}

    private static long now(Entity e) {
        return e.level().getGameTime();
    }

    private static float atk(LivingEntity e) {
        return (float) e.getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    // ---- 投げる

    /** 通常攻撃の刃(MmmoShotAnimation から。投げの型の時だけ)。当たれば刺さり、地面や壁で止まればそこに落ちる。 */
    public static void onThrow(LivingEntity owner, MagicBolt bolt) {
        if (!(owner instanceof ServerPlayer p)) return;
        bolt.setColor(COLOR);
        bolt.setOnHit(t -> stick(p, t));
        bolt.setOnLand((hit, v) -> land(p, hit, v));
    }

    /** 刃の残る時間(入れ替えの専用強化で +BLADE_TIME ずつ。2026-12-08)。 */
    static int life(ServerPlayer p, int base) {
        return (int) Math.round(base * com.mmmo.skillboard.UniqueLines.step(p, SWAP, "blade_time", com.mmmo.skillboard.UniqueLines.BLADE_TIME));
    }

    /** 刃が敵に刺さる(同じ敵に刺さっている刃があれば、その刃の時間を延ばすだけ)。 */
    public static void stick(ServerPlayer p, LivingEntity target) {
        if (!(p.level() instanceof ServerLevel level) || !target.isAlive()) return;
        List<Blade> list = OWN.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        for (Blade b : list) {
            if (b.target == target.getId()) {
                b.until = now(p) + life(p, STUCK_TICKS);
                show(level, p, target, true);
                return;
            }
        }
        Blade b = new Blade();
        b.target = target.getId();
        b.at = target.position();
        b.until = now(p) + life(p, STUCK_TICKS);
        list.add(b);
        show(level, p, target, true);
        trim(level, p, list);
    }

    /** 刃が地面や壁で止まる。 */
    private static void land(ServerPlayer p, BlockHitResult hit, Vec3 v) {
        if (!(p.level() instanceof ServerLevel level)) return;
        Blade b = new Blade();
        b.at = stand(hit, v);
        b.until = now(p) + life(p, GROUND_TICKS);
        b.marker = marker(level, hit.getLocation(), v);
        List<Blade> list = OWN.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        list.add(b);
        trim(level, p, list);
    }

    /** 古い刃から消して MAX 本にする。 */
    private static void trim(ServerLevel level, ServerPlayer p, List<Blade> list) {
        while (list.size() > MAX) drop(level, p, list.remove(0));
    }

    /** 刃を消す(刺さった見た目・落ちた刃)。 */
    private static void drop(ServerLevel level, LivingEntity owner, Blade b) {
        b.gone = true;
        if (b.target >= 0 && level.getEntity(b.target) instanceof LivingEntity t) show(level, owner, t, false);
        if (b.marker != null) b.marker.discard();
    }

    /** 落ちた刃の見た目を置く(刃先を飛んできた向きへ)。 */
    private static BladeMarker marker(ServerLevel level, Vec3 at, Vec3 v) {
        BladeMarker m = new BladeMarker(ModEntityTypes.THROWN_BLADE.get(), level);
        m.setPos(at);
        aim(m, v);
        level.addFreshEntity(m);
        return m;
    }

    private static void aim(BladeMarker m, Vec3 v) {
        if (v.lengthSqr() < 1.0e-6) v = new Vec3(0, -1, 0.3);
        Vec3 d = v.normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, -d.y))));
        m.setYRot(yaw);
        m.setXRot(Math.max(60F, pitch));   // 浅く当たった刃・壁に当たった刃も下を向けて刺す(寝かせると地面の色に紛れて見えない)
        m.yRotO = m.getYRot();
        m.xRotO = m.getXRot();
    }

    /** 落ちた刃の所で人や敵が立つ所(壁に当たった時は壁の手前へ、床に当たった時はそのまま)。 */
    private static Vec3 stand(BlockHitResult hit, Vec3 v) {
        Vec3 at = hit.getLocation();
        if (hit.getDirection() == Direction.UP) return at;
        Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        return at.add(n.scale(0.5));
    }

    /** 刺さった刃の見た目を近くの人へ(client/fx/StuckBlades)。 */
    private static void show(ServerLevel level, LivingEntity owner, LivingEntity target, boolean add) {
        int seed = (target.getId() * 31 + owner.getId() * 17 + (int) level.getGameTime()) & 0xFFFF;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(target, new com.mmmo.skill.fx.StuckBladePayload(target.getId(), owner.getId(), add, seed, STUCK_TICKS + 10));
    }

    // ---- 見張り

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % CHECK_INTERVAL != 0) return;
        List<Blade> list = OWN.get(p.getUUID());
        if (list == null) return;
        if (!(p.level() instanceof ServerLevel level) || !JobTraits.has(p, JobTraits.BLADE_THROWER)) {
            clear(p);
            return;
        }
        update(level, p, list);
    }

    /** 刺さった敵が倒れた・時間が過ぎた刃は、その場に落とす。落ちた刃は時間が過ぎたら消す。 */
    private static void update(ServerLevel level, ServerPlayer p, List<Blade> list) {
        long now = now(p);
        for (int i = list.size() - 1; i >= 0; i--) {
            Blade b = list.get(i);
            if (b.target >= 0) {
                Entity e = level.getEntity(b.target);
                boolean alive = e instanceof LivingEntity t && t.isAlive();
                if (alive) b.at = e.position();
                if (!alive || now >= b.until) {
                    if (alive) show(level, p, (LivingEntity) e, false);
                    b.target = -1;
                    b.at = floor(level, b.at);
                    b.until = now + life(p, GROUND_TICKS);
                    b.marker = marker(level, b.at, new Vec3(0, -1, 0.2));
                }
            } else if (now >= b.until || b.marker == null || b.marker.isRemoved()) {
                list.remove(i);
                drop(level, p, b);
            }
        }
    }

    /** 下の地面(8 ブロックまで)。無ければその場。 */
    private static Vec3 floor(ServerLevel level, Vec3 at) {
        var hit = level.clip(new ClipContext(at.add(0, 0.5, 0), at.add(0, -8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
    }

    /** 使える刃(同じ世界・RANGE の内。古い順)。 */
    private static List<Blade> usable(ServerPlayer p) {
        List<Blade> out = new ArrayList<>();
        List<Blade> list = OWN.get(p.getUUID());
        if (list == null || !(p.level() instanceof ServerLevel level)) return out;
        update(level, p, list);
        for (Blade b : list) if (!b.gone && pos(level, b).distanceTo(p.position()) <= RANGE) out.add(b);
        return out;
    }

    /** 刃の所(刺さっていれば敵の足元)。 */
    private static Vec3 pos(ServerLevel level, Blade b) {
        if (b.target >= 0 && level.getEntity(b.target) instanceof LivingEntity t) return t.position();
        return b.at;
    }

    @Nullable
    private static LivingEntity stuckIn(ServerLevel level, Blade b) {
        return b.target >= 0 && level.getEntity(b.target) instanceof LivingEntity t && t.isAlive() ? t : null;
    }

    // ---- スキル

    /** 使う前の確かめ: 入れ替えと爆ぜ刃は、使える刃が無いと使えない(マナも待ち時間も使わない)。 */
    @Nullable
    public static SkillRunner.Result check(ServerPlayer p, SkillDef def) {
        if ((SWAP.equals(def.spell()) || BURST.equals(def.spell()) || WALK.equals(def.spell())) && usable(p).isEmpty()) return SkillRunner.Result.NO_TARGET;
        return null;
    }

    /** 入れ替え。入れ替えた数(0 = 刃が無い)。 */
    public static int swap(ServerLevel level, LivingEntity caster, SkillDef def) {
        if (!(caster instanceof ServerPlayer p)) return 0;
        List<Blade> bs = usable(p);
        if (bs.isEmpty()) return 0;
        if (bs.size() == 1) {
            withSelf(level, p, bs.get(0), def);
            return 1;
        }
        Blade a = bs.get(bs.size() - 2), b = bs.get(bs.size() - 1);
        LivingEntity ta = stuckIn(level, a), tb = stuckIn(level, b);
        if (ta == null && tb == null) {
            withSelf(level, p, aimed(level, p, a, b), def);
            return 1;
        }
        if (ta != null && tb != null) {
            Vec3 pa = ta.position(), pb = tb.position();
            place(ta, pb);
            place(tb, pa);
            line(level, pa, pb, def, true);
        } else {
            LivingEntity t = ta != null ? ta : tb;
            Blade ground = ta != null ? b : a;
            Vec3 pt = t.position(), pg = ground.at;
            place(t, pg);
            moveGround(ground, pt);
            line(level, pt, pg, def, true);
        }
        sound(level, p.position());
        return 2;
    }

    /** 自分と刃の所の物を入れ替える(刺さった敵・落ちた刃)。 */
    private static void withSelf(ServerLevel level, ServerPlayer p, Blade b, SkillDef def) {
        Vec3 me = p.position();
        LivingEntity t = stuckIn(level, b);
        if (t != null) {
            Vec3 there = t.position();
            place(p, there);
            place(t, me);
            line(level, me, there, def, true);
        } else {
            Vec3 there = b.at;
            place(p, there);
            moveGround(b, me);
            line(level, me, there, def, false);
        }
        sound(level, me);
    }

    /** 2 本とも落ちた刃の時: 見ている向きに近い方。 */
    private static Blade aimed(ServerLevel level, ServerPlayer p, Blade a, Blade b) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        double da = pos(level, a).subtract(eye).normalize().dot(look), db = pos(level, b).subtract(eye).normalize().dot(look);
        return da >= db ? a : b;
    }

    private static void moveGround(Blade b, Vec3 to) {
        b.at = to;
        if (b.marker != null && !b.marker.isRemoved()) b.marker.setPos(to);
    }

    /** 瞬間移動(人も敵も)。テスト用のプレイヤーは通信の移動が効かないので位置を直に置く。 */
    private static void place(LivingEntity e, Vec3 at) {
        e.teleportTo(at.x, at.y, at.z);
        if (e instanceof net.neoforged.neoforge.common.util.FakePlayer) e.setPos(at);
        if (e instanceof Mob m) m.getNavigation().stop();
        e.fallDistance = 0;
        e.hurtMarked = true;
    }

    /** 爆ぜ刃(依頼者の指示 2026-11-28。全回収と置き換え): 出している刃を全部その場で爆発させる(1 本ごとに半径 BURST_RADIUS へ攻撃力 × scale)。
     *  刃の刺さっていた敵には、さらに × BURST_STUCK。刃は消える。打った数。 */
    public static int burst(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        if (!(caster instanceof ServerPlayer p)) return 0;
        List<Blade> bs = usable(p);
        if (bs.isEmpty()) return 0;
        int n = 0;
        for (Blade b : bs) {
            LivingEntity t = stuckIn(level, b);
            Vec3 at = pos(level, b);
            SkillFx.send(level, SkillFx.Kind.EXPLOSION, at, 0F, (float) BURST_RADIUS, com.mmmo.skill.fx.BookFx.angle(def, 360), def.color(), true, p);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.7F, 1.4F);
            n += SkillEffects.strikeAll(level, p, def, HitGrade.HEAVY, foes(level, p, at, BURST_RADIUS), atk(p) * def.scale());
            if (t != null && t.isAlive()) n += SkillEffects.strikeAll(level, p, def, HitGrade.HEAVY, List.of(t), atk(p) * def.scale() * BURST_STUCK);
        }
        clear(p);
        return Math.max(1, n);
    }

    /** 刃渡り(依頼者の指示 2026-11-28。3 つ目): 見ている向きに一番近い刃へ跳ぶ。刃が敵に刺さっていればその敵の隣へ跳んで斬り(攻撃力 × scale)、
     *  落ちた刃ならその所へ跳ぶ。どちらも刃を抜いて手元へ戻す(刃は 1 本減る)。打った数(跳んだだけなら 1)。 */
    public static int walk(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        if (!(caster instanceof ServerPlayer p)) return 0;
        List<Blade> bs = usable(p);
        if (bs.isEmpty()) return 0;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Blade best = bs.get(0);
        double bestDot = -2;
        for (Blade b : bs) {
            double dot = pos(level, b).add(0, 0.5, 0).subtract(eye).normalize().dot(look);
            if (dot > bestDot) {
                bestDot = dot;
                best = b;
            }
        }
        Vec3 me = p.position();
        LivingEntity t = stuckIn(level, best);
        int n = 1;
        if (t != null) {
            Vec3 side = me.subtract(t.position()).multiply(1, 0, 1);
            side = side.lengthSqr() < 1e-4 ? look.multiply(-1, 0, -1).normalize() : side.normalize();
            Vec3 to = t.position().add(side.scale(t.getBbWidth() / 2 + 0.8));
            place(p, to);
            line(level, me, to, def, true);
            n = Math.max(1, SkillEffects.strikeAll(level, p, def, grade, List.of(t), atk(p) * def.scale()));
        } else {
            Vec3 to = best.at;
            place(p, to);
            line(level, me, to, def, false);
        }
        List<Blade> own = OWN.get(p.getUUID());
        if (own != null) own.remove(best);
        drop(level, p, best);
        sound(level, p.position());
        int evade = com.mmmo.skillboard.UniqueLines.count(p, WALK, "evade");   // 専用強化: 跳んだ後 回避率 +20%(2026-12-08)
        if (evade > 0) com.mmmo.skill.JobSkills.tempAttribute(level, p, com.mmmo.core.registry.ModAttributes.EVASION, EVADE_ID,
                com.mmmo.skillboard.UniqueLines.EVADE * evade, com.mmmo.skillboard.UniqueLines.EVADE_TICKS);
        return n;
    }

    /** 霧切(必殺技)。刃の数。 */
    public static int storm(ServerLevel level, LivingEntity caster, SkillDef def) {
        Vec3 center = caster.position();
        double r = Math.max(2, def.radius());
        List<BladeMarker> ring = new ArrayList<>();
        List<Vec3> spots = new ArrayList<>();
        for (int k = 0; k < STORM_JUMPS; k++) {
            double a = Math.PI * 2 * k / STORM_JUMPS;
            Vec3 at = floor(level, center.add(Math.cos(a) * r, 1.5, Math.sin(a) * r));
            spots.add(at);
            ring.add(marker(level, at, new Vec3(Math.cos(a), -1.2, Math.sin(a))));
        }
        float each = atk(caster) * def.scale() * STORM_JUMP_SHARE / STORM_JUMPS;
        boolean[] used = new boolean[STORM_JUMPS];
        Vec3[] last = {center};
        for (int i = 0; i < STORM_JUMPS; i++) {
            int k = i;
            Runnable jump = () -> {
                if (!caster.isAlive() || caster.level() != level) return;
                int pick = nextSpot(level, caster, center, r, spots, used, k);
                used[pick] = true;
                Vec3 to = spots.get(pick);
                place(caster, to);
                line(level, last[0], to, def, false);
                last[0] = to;
                List<LivingEntity> in = foes(level, caster, to, STORM_CUT);
                SkillEffects.strikeAll(level, caster, def, HitGrade.LIGHT, in, each);
                level.playSound(null, to.x, to.y, to.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.6F, 1.5F);
            };
            if (i == 0) jump.run();
            else Scheduler.later(level, i * STORM_STEP, jump);
        }
        Scheduler.later(level, STORM_FINAL, () -> {
            for (BladeMarker m : ring) m.discard();
            if (!caster.isAlive() || caster.level() != level) return;
            place(caster, center);
            for (Vec3 at : spots) line(level, at, center, def, false);
            SkillFx.send(level, SkillFx.Kind.MIX, center, 0F, (float) r, com.mmmo.skill.fx.BookFx.angle(def, SkillFx.Kind.MIX_BURST), def.color(), true, caster);
            SkillEffects.strikeAll(level, caster, def, HitGrade.HEAVY, foes(level, caster, center, r + 0.5), atk(caster) * def.scale() * (1 - STORM_JUMP_SHARE));
            level.playSound(null, center.x, center.y, center.z, SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 1F, 1.2F);
        });
        return STORM_JUMPS;
    }

    /** 次に跳ぶ刃: まだ跳んでいない刃のうち、敵に一番近い刃。敵が居なければ円の順。 */
    private static int nextSpot(ServerLevel level, LivingEntity caster, Vec3 center, double r, List<Vec3> spots, boolean[] used, int k) {
        List<LivingEntity> near = foes(level, caster, center, r + STORM_CUT);
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < spots.size(); i++) {
            if (used[i]) continue;
            for (LivingEntity t : near) {
                double d = t.position().distanceToSqr(spots.get(i));
                if (d < bestD) {
                    bestD = d;
                    best = i;
                }
            }
        }
        if (best >= 0) return best;
        for (int i = 0; i < spots.size(); i++) if (!used[(k + i) % spots.size()]) return (k + i) % spots.size();
        return k % spots.size();
    }

    // ---- 部品

    private static List<LivingEntity> foes(ServerLevel level, LivingEntity caster, Vec3 center, double radius) {
        List<LivingEntity> out = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius + 1, 3, radius + 1),
                t -> SkillEffects.canHit(caster, t) && t.position().subtract(center).horizontalDistance() <= radius + t.getBbWidth() / 2));
        out.sort(java.util.Comparator.comparingDouble(t -> t.distanceToSqr(center)));
        return out;
    }

    /** 刃の筋(組み合わせのエフェクトの線。両端に弾け)。 */
    private static void line(ServerLevel level, Vec3 from, Vec3 to, SkillDef def, boolean heavy) {
        Vec3 d = to.subtract(from);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        SkillFx.send(level, SkillFx.Kind.MIX, from, yaw, (float) d.horizontalDistance(), SkillFx.Kind.MIX_LINE, def.color(), heavy);
    }

    private static void sound(ServerLevel level, Vec3 at) {
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, 1.6F);
    }

    /** 出ている刃を全部消す。 */
    public static void clear(LivingEntity owner) {
        List<Blade> list = OWN.remove(owner.getUUID());
        if (list == null || !(owner.level() instanceof ServerLevel level)) return;
        for (Blade b : list) drop(level, owner, b);
    }

    // ---- テスト用

    /** 出ている刃の数。 */
    public static int count(LivingEntity owner) {
        List<Blade> list = OWN.get(owner.getUUID());
        return list == null ? 0 : (int) list.stream().filter(b -> !b.gone).count();
    }

    /** 刺さっている刃の数。 */
    public static int stuck(LivingEntity owner) {
        List<Blade> list = OWN.get(owner.getUUID());
        return list == null ? 0 : (int) list.stream().filter(b -> !b.gone && b.target >= 0).count();
    }

    /** 地面に刃を落とす(テスト用: 弾を飛ばさずに)。 */
    public static void landAt(ServerPlayer p, Vec3 at) {
        land(p, new BlockHitResult(at, Direction.UP, net.minecraft.core.BlockPos.containing(at.subtract(0, 0.1, 0)), false), new Vec3(0, -1, 0.2));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clear(event.getEntity());
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        clear(event.getEntity());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        OWN.clear();
    }
}
