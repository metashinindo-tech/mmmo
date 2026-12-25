package com.mmmo.mob.ai;

import com.mmmo.core.registry.ModSounds;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * 敵の技を選んで動かす目標(danmati の MoveGoal を基準に移植)。相手がいる時、CHECK_INTERVAL tick ごとに、使える技
 * (待ち時間が明け、間合いが合い、条件を満たす)から重みで1つ選ぶ。長く使っていない技ほど選ばれやすい。
 * 流れ: 溜め(予兆・構え)→ 発動 → 続く動き → 硬直(向きも変えない。隙)。怯み・ダウン・崩れ・凍結・スタンで止まる。
 */
public class MoveGoal extends Goal {

    /** 技を選ぶ間隔(tick)と見込み。 */
    public static final int CHECK_INTERVAL = 10;
    public static final float TRY_CHANCE = 0.5F;
    /** 相手が受け身(構えている・しばらく攻撃してこない)の時の見込みの倍率。 */
    public static final float PASSIVE_TRY_MULT = 1.6F;
    public static final int PASSIVE_TICKS = 80;
    /** 使っていない時間 / この値 だけ重みが増える(上限 PICK_BONUS_MAX 倍)。 */
    public static final float UNUSED_BONUS_TICKS = 400F, PICK_BONUS_MAX = 3F;
    /** 予兆の粒を出す間隔。 */
    private static final int SIGN_INTERVAL = 4;
    /** 向きを固める技の、固めた向き(度)。 */
    private float holdYaw;

    final MmmoMob mob;
    final List<Move> moves;
    private final Map<String, Long> ready = new HashMap<>();
    private final Set<String> used = new HashSet<>();
    private final Map<String, Long> lastUsed = new HashMap<>();
    private Move cur, forced;
    /** 連携(BossStyle.combos)で次に出す技。後隙を切って、すぐ始める。 */
    private Move chainNext;
    /** 今の技が試験の force で出た(溜めの変化を入れない。試験は表の時刻どおりに見る)。 */
    private boolean byForce;
    /** ボスの型(無いモブは null)。 */
    private final BossStyle style;
    private MoveTiming timing;
    private LivingEntity target;
    private int t, check;
    private boolean interrupted;

    public MoveGoal(MmmoMob mob, List<Move> moves) {
        this.mob = mob;
        this.moves = moves;
        this.style = BossStyle.of(mob.kindId());
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        // 出会ってすぐに大技を連発しないよう、最初の待ち時間をばらす
        for (Move m : moves) ready.put(m.id, (long) mob.getRandom().nextInt(Math.max(1, m.cooldown / 2)));
    }

    public List<Move> moves() {
        return moves;
    }

    /** 後から技を足す(レイドの始まりなど)。同じ名前は足さない。 */
    public void add(Move m) {
        for (Move x : moves) if (x.id.equals(m.id)) return;
        moves.add(m);
        ready.put(m.id, now() + m.cooldown / 2);
    }

    /** 待ちを無くす(仲間の呼び声: ai/ThirdMoves.cry)。呼び声そのものの待ちは残す。 */
    public void hasten() {
        for (Move m : moves) if (!m.id.equals("cry")) ready.put(m.id, now());
        check = 0;
    }

    public Move current() {
        return cur;
    }

    /** 今の技の、始めてからの tick(技の最中でなければ -1)。 */
    public int elapsed() {
        return cur != null ? t : -1;
    }

    /** 今の技の段階: 硬直(隙)の最中か。 */
    public boolean recovering() {
        return cur != null && timing != null && t > timing.windup() + timing.active();
    }

    /** テスト用: 次の機会に、待ち時間・間合いに関係なくこの技を使う。 */
    public boolean force(String id) {
        for (Move m : moves) if (m.id.equals(id)) {
            forced = m;
            check = 0;
            chainNext = null;
            if (cur != null && !byForce) interrupted = true;   // 試験の邪魔をしないよう、自分で選んだ技(連携・溜めの変化で長くなる)は止めて、すぐ出す
            return true;
        }
        return false;
    }

    /**
     * 技の終わり(Move.onEnd)から、続けて出す技を決める(灰都の王の鎖 → 掴みなど)。技が途中で止められた時と、
     * 次の技がもう決まっている時(形態の変わり目の咆哮や大技)は何もしない: 前はその大技を上書きして消していた(2026-12-23)。
     */
    public void follow(String id) {
        if (!interrupted && forced == null) force(id);
    }

    /** 怯み・崩れなどで技を止める。 */
    public void interrupt() {
        if (cur != null) interrupted = true;
        mob.setStance(Stance.NONE);
    }

    private long now() {
        return mob.level().getGameTime();
    }

    @Override
    public boolean canUse() {
        LivingEntity tg = mob.getTarget();
        if (tg == null || !tg.isAlive() || !(mob.level() instanceof ServerLevel) || !mob.canAct()) return false;
        if (forced != null) {
            cur = forced;
            forced = null;
            target = tg;
            byForce = true;
            return true;
        }
        byForce = false;
        if (BossTraits.busy(mob)) return false;   // ボスの型の持ち味の動きの最中
        if (chainNext != null) {   // 連携: 待たずに次の技
            cur = chainNext;
            chainNext = null;
            target = tg;
            return true;
        }
        if (--check > 0) return false;
        check = CHECK_INTERVAL;
        float tryChance = passive(tg) ? TRY_CHANCE * PASSIVE_TRY_MULT : TRY_CHANCE;
        if (mob.getRandom().nextFloat() > tryChance) return false;
        double d = mob.moveRange(tg);   // 大きさの統一: 技の間合いも倍(2026-11-17)。場の外のボスは MmmoMob.moveRange で変える(2026-12-08)
        float hp = mob.getHealth() / mob.getMaxHealth();
        List<Move> ok = new ArrayList<>();
        List<Integer> ws = new ArrayList<>();
        int sum = 0;
        for (Move m : moves) {
            if (now() < ready.getOrDefault(m.id, 0L) || (m.once && used.contains(m.id))) continue;
            if (!com.mmmo.desaria.BreakWishes.allowed(mob, m)) continue;   // デザリアの権能「禁止」
            if (d < m.near(mob) || d > m.reach(mob) || hp >= m.hpBelow) continue;
            if (m.needSight && !mob.hasLineOfSight(tg)) continue;
            if (!m.when.test(mob, tg)) continue;
            float styleW = style != null ? style.weight(m.id) : 1F;   // ボスの型(BossStyle.weights)
            int w = Math.max(1, Math.round(m.weight * 10 * styleW * unusedBonus(now() - lastUsed.getOrDefault(m.id, -100000L))));
            ok.add(m);
            ws.add(w);
            sum += w;
        }
        if (ok.isEmpty()) return false;
        int r = mob.getRandom().nextInt(sum);
        for (int i = 0; i < ok.size(); i++) {
            r -= ws.get(i);
            if (r < 0) {
                cur = ok.get(i);
                break;
            }
        }
        target = tg;
        return true;
    }

    public static float unusedBonus(long ticksSinceUsed) {
        return 1F + Math.min(PICK_BONUS_MAX - 1F, Math.max(0, ticksSinceUsed) / UNUSED_BONUS_TICKS);
    }

    boolean passive(LivingEntity tg) {
        if (tg.isBlocking()) return true;
        return mob.getLastHurtByMob() != tg || mob.tickCount - mob.getLastHurtByMobTimestamp() > PASSIVE_TICKS;
    }

    @Override
    public boolean canContinueToUse() {
        return cur != null && !interrupted && chainNext == null && t <= timing.total() && mob.isAlive() && mob.canAct() && target != null && target.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        t = 0;
        interrupted = false;
        chainNext = null;   // 繋ぐ予定は、始めた技で消す(試験の force が先に出た時に、古い予定で技が切れないように)
        // ボスの型の技の性質(構え・後隙・範囲。試験の force の技には使わない)
        mob.setStyleOn(!byForce);
        BossTraits.beforeStart(mob, cur, byForce);   // 持ち味(突進の勢い)は構えの長さを決める前に
        // 溜めの変化(BossStyle.holds): 構えの途中で止める長さを決める(timing と予兆の範囲はこの分だけ長くなる)
        mob.setHold(null, 0, 0);
        int styled = cur.timing(mob).windup();
        mob.setActionPace(cur.baseTiming(mob).windup(), styled);
        BossStyle.Hold hd = style != null ? style.hold(cur.id) : null;
        if (hd != null && !byForce && styled > 4 && mob.getRandom().nextFloat() < hd.chance()) {
            int len = hd.min() + mob.getRandom().nextInt(Math.max(1, hd.max() - hd.min() + 1));
            mob.setHold(cur, Math.round(styled * BossStyle.HOLD_AT), len);
        }
        timing = cur.timing(mob);
        mob.setMoveArmor(cur.armor);
        if (cur.lockMove) mob.getNavigation().stop();
        mob.setStance(cur.stance);
        mob.playAction(cur.anim);
        if (!cur.aim) {
            // 向きを決めて固める(予兆の範囲は、この向きで出す)
            net.minecraft.world.phys.Vec3 d = Moves.flat(mob.position(), target.position());
            holdYaw = d == net.minecraft.world.phys.Vec3.ZERO ? mob.getYRot() : com.mmmo.mob.fx.Area.yawOf(d);
            face(holdYaw);
        }
        mob.onMoveStart(cur);
        com.mmmo.desaria.Breaks.onMoveStart(mob, target);   // デザリアの決まり破り「逆因果」(防具)
        // 大技(パリィ不可・範囲の印つき)は予兆の音
        if (!cur.parryable || cur.marker > 0) Moves.sound(mob, ModSounds.MOB_TELEGRAPH.get(), 1F, 1F);
        if (cur.start != null) cur.start.accept(mob, target);
        if (timing.windup() == 0) fire();
    }

    private void face(float yaw) {
        mob.setYRot(yaw);
        mob.yBodyRot = yaw;
        mob.yHeadRot = yaw;
        mob.yRotO = yaw;
    }

    /** 時の遅滞の端数。 */
    private double slowAcc;

    /** ボスの技の飾りで「大技」と見る構えの長さ(tick)。私の判断。 */
    public static final int BIG_WINDUP = 24;

    private void fire() {
        if (cur.fire != null) cur.fire.accept(mob, target);
        BossTraits.onFire(mob, cur, target);
    }

    /** 今の技の後隙の最中か(騎士の返し)。 */
    public boolean inRecover() {
        return cur != null && timing != null && t > timing.windup() + timing.active();
    }

    @Override
    public void tick() {
        if (cur == null) return;
        // 領域型の探究の陣(時の遅滞): 溜めの間だけ、進みを遅くする
        if (t < timing.windup()) {
            double f = com.mmmo.desaria.Domain.windupScale(mob);
            if (f > 1) {
                slowAcc += 1.0 / f;
                if (slowAcc < 1) {
                    if (cur.lockMove) mob.getNavigation().stop();
                    return;
                }
                slowAcc -= 1;
            }
        }
        t++;
        int w = timing.windup(), a = timing.active();
        boolean rec = t > w + a;
        if (!rec && cur.aim) mob.getLookControl().setLookAt(target, 30F, 30F);
        else if (!rec) face(holdYaw);
        if (t < w) {
            if (cur.lockMove) mob.getNavigation().stop();
            // ボスの技の飾り(2026-11-29。レイドを除くボス): 構えの 1 tick 目に「キラーン」と、足元へ集まる光
            if (t == 1 && w > 1 && mob.grandFx() && mob.level() instanceof ServerLevel sl)
                MobFx.play(sl, MobFx.Kind.BOSS_TELL, mob.position(), cur.parryable ? w : -w, mob.getBbHeight(), cur.signColor >= 0 ? cur.signColor : mob.hitColor());
            if (t % SIGN_INTERVAL == 1 && mob.level() instanceof ServerLevel sl) {
                // 溜めの合図: パリィできる技は小さなきらめき、できない技は赤いきらめき。技の色があれば光の粒が体へ集まる
                net.minecraft.world.phys.Vec3 at = mob.position().add(0, mob.getBbHeight() * 0.6, 0);
                double size = Math.max(0.5, mob.getBbWidth() * 0.6);
                if (cur.signColor >= 0) MobFx.play(sl, MobFx.Kind.GATHER, at, size, cur.signColor);
                if (!cur.parryable) MobFx.play(sl, MobFx.Kind.DANGER, at, size, mob.hitColor());
                else if (cur.signColor < 0) MobFx.play(sl, MobFx.Kind.SIGN, at, size, mob.hitColor());
                if (cur.marker > 0) Moves.markerTrack(mob, cur.markerOnTarget ? target.position() : mob.position().add(Moves.facing(mob).scale(cur.markerAhead >= 0 ? cur.markerAhead : cur.marker)), cur.marker, w, t);
            }
        } else if (t == w && w > 0) {
            if (mob.grandFx() && mob.level() instanceof ServerLevel sl)   // ボスの技の飾り: 技が出た瞬間の閃光
                MobFx.play(sl, MobFx.Kind.BOSS_RELEASE, mob.position().add(0, mob.getBbHeight() * 0.55, 0),
                        mob.getYRot() + (!cur.parryable || w >= BIG_WINDUP ? MobFx.BIG : 0F), mob.getBbWidth(), cur.parryable ? mob.hitColor() : 0xFF3030);
            fire();
        } else if (cur.tick != null && t > w && t <= w + a) {
            cur.tick.tick(mob, target, t - w - 1);
        }
        if (t == w + a) mob.setStance(Stance.NONE);
        if (rec) mob.getNavigation().stop();
        // 溜めの変化: 止まった所で小さく光る(「まだ来る」の合図)
        if (mob.holdTicks(cur) > 0 && t == mob.holdFrom() && mob.level() instanceof ServerLevel sl)
            MobFx.play(sl, MobFx.Kind.GATHER, mob.position().add(0, mob.getBbHeight() * 0.6, 0), Math.max(0.5, mob.getBbWidth() * 0.6), cur.signColor >= 0 ? cur.signColor : mob.hitColor());
        // 連携(BossStyle.combos): 後隙の at tick 目で、次の技へ繋ぐ
        if (rec && style != null && target != null && target.isAlive()) {
            for (BossStyle.Combo c : style.combos()) {
                if (!c.from().equals(cur.id) || t != w + a + c.at() || mob.getRandom().nextFloat() >= c.chance()) continue;
                Move next = comboTarget(c.to());
                if (next != null) {
                    chainNext = next;
                    break;
                }
            }
        }
    }

    /** 連携の次の技(無い・間合いの外・条件に合わない時は null)。待ち時間は見ない(繋いだ後に待ち時間が付く)。 */
    private Move comboTarget(String id) {
        for (Move m : moves) {
            if (!m.id.equals(id)) continue;
            if (m.once && used.contains(m.id)) return null;
            double d = mob.moveRange(target);
            if (d > m.reach(mob) * BossStyle.COMBO_REACH || mob.getHealth() / mob.getMaxHealth() >= m.hpBelow) return null;
            if (m.needSight && !mob.hasLineOfSight(target)) return null;
            if (!com.mmmo.desaria.BreakWishes.allowed(mob, m) || !m.when.test(mob, target)) return null;
            return m;
        }
        return null;
    }

    /** 試験用: 次の技に繋ぐ予定か。 */
    public boolean chained() {
        return chainNext != null;
    }

    @Override
    public void stop() {
        if (chainNext == null && !BossTraits.pending(mob)) Telegraphs.clear(mob);   // 持ち味の予兆が残っている間は消さない
        mob.setHold(null, 0, 0);
        mob.setMoveArmor(0F);
        mob.setStance(Stance.NONE);
        if (cur != null) {
            lastUsed.put(cur.id, now());
            ready.put(cur.id, now() + Math.round(cur.cooldown * mob.moveCooldownScale()));
            if (cur.once) used.add(cur.id);
            if (cur.end != null) cur.end.accept(mob, target);
            if (interrupted) mob.stopAction();
            BossTraits.onEnd(mob, cur, target, interrupted);
        }
        cur = null;
        timing = null;
        target = null;
        interrupted = false;
    }
}
