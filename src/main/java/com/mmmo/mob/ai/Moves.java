package com.mmmo.mob.ai;

import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.status.Statuses;
import com.mmmo.skill.SkillRunner;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 敵の技の部品(danmati の Moves を基準に移植)。傷は必ず hit を通す: パリィの検出・打撃演出・状態異常をここで扱う。
 */
public final class Moves {


    private Moves() {}

    /** 攻撃力 × 倍率。 */
    public static float atk(MmmoMob m, float mult) {
        return (float) m.getAttributeValue(Attributes.ATTACK_DAMAGE) * mult;
    }

    /** 敵が狙う相手か(プレイヤーと、敵でない生き物。敵どうしは打たない)。 */
    public static boolean foe(MmmoMob m, LivingEntity e) {
        if (e == m || !e.isAlive() || e.isAlliedTo(m)) return false;
        // 攻城戦のユニット(2026-12-09): 相手の側の人・ユニット・衛兵を打つ。衛兵は攻める側のユニットも打つ。関わらない敵は null で普段の決まり
        Boolean siege = com.mmmo.world.SiegeUnits.foe(m, e);
        if (siege != null) return siege;
        if (com.mmmo.skill.summon.Necromancy.raised(m)) return com.mmmo.skill.summon.Necromancy.strikes(e);   // 起こした者は持ち主の側: 敵を打ち、人と味方は打たない(2026-12-09)
        if (e instanceof Player p) return !p.isCreative() && !p.isSpectator();
        return !(e instanceof Enemy);
    }

    public static List<LivingEntity> foes(MmmoMob m, Vec3 c, double r) {
        // 大きさの統一(2026-11-17): 半径を倍にする(中心は動かさない: 相手の足元に落とす技もあるため)
        r *= m.sizeScale();
        Vec3 cc = c;
        double rr = r;
        return m.level().getEntitiesOfClass(LivingEntity.class, new AABB(cc, cc).inflate(rr, 2.5, rr), e -> foe(m, e) && e.position().distanceTo(cc) <= rr + e.getBbWidth() / 2);
    }

    /**
     * 打つ。プレイヤーがパリィしたら傷は無く、モブが崩れる(MmmoMob.onParried)。当たったら打撃演出と吹き飛ばし、状態異常。
     *
     * @param push   水平の押し(長さ = 強さ)
     * @param up     上向きの押し
     * @param status 状態異常(null で無し)
     * @return 傷を与えたか
     */
    public static boolean hit(MmmoMob m, Move move, LivingEntity e, float dmg, Vec3 push, double up, @Nullable Holder<MobEffect> status, int statusTicks) {
        if (!(m.level() instanceof ServerLevel level) || !foe(m, e)) return false;
        int before = e instanceof ServerPlayer p ? SkillRunner.parryCount(p) : -1;
        boolean ok = e.hurt(m.damageSources().mobAttack(m), dmg);
        if (before >= 0 && move != null && move.parryable() && SkillRunner.parryCount((ServerPlayer) e) > before) {
            m.onParried((ServerPlayer) e, move);
            return false;
        }
        if (!ok) return false;
        if (push.lengthSqr() > 0 || up > 0) {
            e.push(push.x, up, push.z);
            e.hurtMarked = true;
        }
        HitFeel.play(level, m, e, HitFeel.hitPos(m, e), move != null ? move.grade() : HitGrade.LIGHT, m.hitColor());
        if (status != null && statusTicks > 0) Statuses.apply(e, status, statusTicks);
        return true;
    }

    public static boolean hit(MmmoMob m, Move move, LivingEntity e, float dmg, Vec3 push, double up) {
        return hit(m, move, e, dmg, push, up, null, 0);
    }

    /** 水平の向き(from から to、長さ 1)。 */
    public static Vec3 flat(Vec3 from, Vec3 to) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        return d.lengthSqr() < 1.0E-6 ? Vec3.ZERO : d.normalize();
    }

    public static Vec3 facing(LivingEntity e) {
        return Vec3.directionFromRotation(0F, e.getYRot());
    }

    /** 前方の扇: 半角 half 度、range までの相手に each を施す。 */
    public static void cone(MmmoMob m, Vec3 dir, double range, double half, Consumer<LivingEntity> each) {
        double cos = Math.cos(Math.toRadians(half));
        for (LivingEntity e : foes(m, m.position(), range)) {
            Vec3 to = flat(m.position(), e.position());
            if (to == Vec3.ZERO || to.dot(dir) >= cos) each.accept(e);
        }
    }

    /** 体が触れているか(extra だけ広げて)。 */
    public static boolean touch(MmmoMob m, LivingEntity t, double extra) {
        return m.getBoundingBox().inflate(extra * m.sizeScale()).intersects(t.getBoundingBox());
    }

    /** 相手へ跳びかかる(水平の速さ h、上向き up)。 */
    public static void leapAt(MmmoMob m, Vec3 to, double h, double up) {
        Vec3 d = flat(m.position(), to).scale(h);
        m.setDeltaMovement(d.x, up, d.z);
        m.hasImpulse = true;
    }

    /** 飛びかかり(2026-12-23): 発動の長さ(6)の内に相手へ届く跳び。着くまで POUNCE_TICKS、高さ POUNCE_UP。間合いは届く距離に合わせて各モブで決める。 */
    public static final int POUNCE_TICKS = 5;
    public static final double POUNCE_UP = 0.9;

    /** 飛びかかりの着く所を決める(発動の時)。体が触れる手前で止まる。side = 横へずらす量。 */
    public static void aimPounce(MmmoMob m, LivingEntity t, double side) {
        Vec3 d = flat(m.position(), t.position());
        double stop = side == 0 ? (m.getBbWidth() + t.getBbWidth()) / 2 : 0;
        m.setMoveVec(t.position().subtract(d.scale(stop)).add(d.yRot((float) Math.PI / 2).scale(side)));
    }

    /** 飛びかかりの 1 刻み。 */
    public static void pounce(MmmoMob m, int k) {
        arc(m, m.moveVec(), POUNCE_UP, k, POUNCE_TICKS);
        if (k == POUNCE_TICKS) m.setDeltaMovement(Vec3.ZERO);
    }

    /** その向きへ一気に走る(1 tick 分の押し)。 */
    public static void dash(MmmoMob m, Vec3 dir, double speed) {
        Vec3 v = m.getDeltaMovement();
        m.setDeltaMovement(dir.x * speed, v.y, dir.z * speed);
        m.hasImpulse = true;
    }

    /** 弾を撃つ(魔力弾。色はモブの色)。 */
    public static MagicBolt shoot(MmmoMob m, HitGrade grade, float scale) {
        MagicBolt b = MagicBolt.shoot(m, grade, scale);
        if (b != null) b.setColor(m.hitColor());
        return b;
    }

    public static void sound(MmmoMob m, SoundEvent s, float vol, float pitch) {
        m.level().playSound(null, m.getX(), m.getY(), m.getZ(), s, SoundSource.HOSTILE, vol, pitch);
    }

    /** 技のエフェクト(自作。mob/fx/MobFx)。色はモブの色。size = 範囲の半径の目安(ブロック)。 */
    public static void fx(MmmoMob m, MobFx.Kind kind, Vec3 at, double size) {
        fx(m, kind, at, size, m.hitColor());
    }

    public static void fx(MmmoMob m, MobFx.Kind kind, Vec3 at, double size, int color) {
        if (!(m.level() instanceof ServerLevel sl)) return;
        double s = size * m.fxScale() * m.sizeScale();
        MobFx.play(sl, kind, at, m.getYRot(), s, color);
        // ボスの技の飾り(2026-11-29。レイドを除くボス)
        MobFx.Kind accent = m.grandFx() ? MobFx.accent(kind, size, m.moveVec().lengthSqr() > 1.0E-4) : null;
        if (accent != null) MobFx.play(sl, accent, at, m.getYRot(), s, color);
    }

    /** ボスの大技の専用の演出(2026-11-29): 向き yaw(種類によっては続く長さ・着くまでの tick)を決めて出す。scaled = 大きさにモブの倍率を掛ける(半径の物)。 */
    public static void fx(MmmoMob m, MobFx.Kind kind, Vec3 at, float yaw, double size, int color, boolean scaled) {
        if (m.level() instanceof ServerLevel sl) MobFx.play(sl, kind, at, yaw, scaled ? size * m.fxScale() * m.sizeScale() : size, color);
    }

    /** 範囲(予兆の赤いエリアと同じ形)に掛かっている相手。 */
    public static List<LivingEntity> foesIn(MmmoMob m, Area area0) {
        Area area = area0.scaled(m.position(), m.sizeScale() * m.areaScale());   // 予兆と同じに広げる(Telegraphs.show。ボスの型の範囲も)
        Vec3 c = area.center();
        double reach = area.shape() == Area.Shape.LINE ? Math.hypot(area.a() / 2, area.b()) : area.a();
        return m.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(reach + 2, Area.ABOVE + 1, reach + 2),
                e -> foe(m, e) && area.contains(e.position(), e.getBbWidth() / 2));
    }

    /**
     * 突進の当たり(2026-12-23): 体の周り(foes)のうち、見せた帯に掛かっている相手だけ。帯の背中側・横・先の人を打たない。
     *帯を見せていない技は foes と同じ。
     */
    public static List<LivingEntity> lane(MmmoMob m, List<Area> shown, Vec3 c, double r) {
        List<Area> lanes = new java.util.ArrayList<>();
        for (Area a : shown) if (a.shape() == Area.Shape.LINE) lanes.add(a.scaled(m.position(), m.sizeScale() * m.areaScale()));
        List<LivingEntity> out = foes(m, c, r * m.areaScale());
        if (lanes.isEmpty()) return out;
        out.removeIf(e -> {
            double pad = e.getBbWidth() / 2;
            for (Area a : lanes) if (a.along(e.getX(), e.getZ()) >= -pad && a.along(e.getX(), e.getZ()) <= a.a() + pad && Math.abs(a.across(e.getX(), e.getZ())) <= a.b() + pad) return false;
            return true;
        });
        return out;
    }

    /**
     * 跳びの 1 刻み(2026-12-23): 発動の k 刻み目から、n 刻みで to へ着く山なりの跳び(高さ up)。重力や床の摩擦に左右されず、着く時刻が決まる。
     * 着いた後の処理は k == n で行う(n は発動の長さより短く)。
     */
    public static void arc(MmmoMob m, Vec3 to, double up, int k, int n) {
        if (k >= n) return;
        double f0 = k / (double) n, f1 = (k + 1) / (double) n, left = n - k;
        double h0 = 4 * up * f0 * (1 - f0), h1 = 4 * up * f1 * (1 - f1), base = m.getY() - h0;
        m.setDeltaMovement((to.x - m.getX()) / left, (to.y - base) / left + h1 - h0, (to.z - m.getZ()) / left);
        m.hasImpulse = true;
        m.fallDistance = 0F;
    }

    /** 予兆の範囲の印(赤いエリア。Telegraphs と同じ見た目。2026-12-10 に赤い粒の輪から統一)。ticks の間に埋まり切る。半径は当たり(foes・quake)と同じくモブの大きさの倍率を掛ける(2026-12-23)。 */
    public static void marker(MmmoMob m, Vec3 c, double r, int ticks) {
        com.mmmo.mob.fx.Telegraphs.mark(m, Area.circle(c, r * m.sizeScale()), ticks, -1, true);
    }

    /** 動く予兆の印(相手を追う。呼ぶたびに前の印を置き換える)。total tick で埋まり切り、今は elapsed tick 目。 */
    public static void markerTrack(MmmoMob m, Vec3 c, double r, int total, int elapsed) {
        com.mmmo.mob.fx.Telegraphs.mark(m, Area.circle(c, r * m.sizeScale()), total, Math.max(0, elapsed), true);
    }

    /** 地面への衝撃: 周りの相手を打ち、外へ吹き飛ばす。 */
    public static int quake(MmmoMob m, Move move, Vec3 c, double r, float dmg, double knock, double up, @Nullable Holder<MobEffect> status, int statusTicks) {
        int n = 0;
        for (LivingEntity e : foes(m, c, r)) if (hit(m, move, e, dmg, flat(c, e.position()).scale(knock), up, status, statusTicks)) n++;
        return n;
    }
}
