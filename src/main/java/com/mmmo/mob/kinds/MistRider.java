package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 霧の葬送騎士(ノクト湿地の主。Lv46。依頼者の指示 2026-11-25。出す場所は後で決める: 今は確認用に呼び出すだけ)。
 * 鎧の中は沼の水の、首なしの槍騎士。骨の白の霧の馬に乗り、弔いの幟を付けた槍を持つ。
 * 霧: 突撃で走った跡と、幟の払い(mist)で、霧の溜まりが残る(MIST_TICKS の間)。中に居る相手は遅くなる。
 * 葬列(phantom): 霧の溜まりから、乗り手の居ない霧の馬が相手へ向かって駆け抜ける(予告の線。パリィ不可)。溜まりが多いほど馬も増える(第一形態 2 頭・第二形態 4 頭まで)。
 * 技: 突き / 払い / 突撃 / 竿立ち / 霧撒き / 葬列 / 咆哮。攻略の答え: 霧の溜まりを背にしない。溜まりは時間で消えるので、撒かれたら場所を変える。
 * 数値は私の判断の初期値。形と動きは tools/gen_mobs.py の mist_rider。
 */
public class MistRider extends AltarBoss implements Lancers.Rider {

    public static final String ID = "mist_rider";
    public static final int COLOR = 0x78E8CC;
    public static final double K = Lancers.RIDER_K * BOSS_GROW;
    public static final double PHASE2 = 0.15;
    /** 霧の溜まり: 半径・残る長さ・数の上限・突撃で残す間隔(tick)。 */
    public static final double MIST_R = 2.6 * K;
    public static final int MIST_TICKS = 400, MIST_MAX = 8, MIST_TRAIL = 9;
    /** 霧撒き: 前の扇の半径と、溜まりを置く数・ばらけ。 */
    public static final double MIST_FAN = 5.0 * K, MIST_SPREAD = 5.0 * K;
    public static final int MIST_SPOTS = 3;
    /** 葬列の馬: 線の長さと幅、走る長さ(tick)、数(第一・第二形態)。 */
    public static final double PHANTOM_LEN = 14 * K, PHANTOM_HALF = 1.0 * K;
    public static final int PHANTOM_RUN = 16, PHANTOMS = 2, PHANTOMS2 = 4;

    private record Mist(Vec3 at, long until) {}

    private final List<Mist> mists = new ArrayList<>();
    /** 走らせた霧の馬(姿)と消す時刻。読み込みの外へ走り出た姿は自分で消えないので、ここで消す。 */
    private final java.util.Map<KnightSteed, Long> ghosts = new java.util.HashMap<>();

    public MistRider(EntityType<? extends MistRider> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return COLOR;
    }

    @Override
    public double preferredMin() {
        return 3.0 * K;
    }

    @Override
    public double preferredMax() {
        return 8.0 * K;
    }

    @Override
    public int steedLook() {
        return KnightSteed.MIST;
    }

    @Override
    public double riderScale() {
        return K;
    }

    @Override
    public List<Area> lanceAreas() {
        return areas();
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.WHITE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("mist_rider_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 3.0 * K, 0), 5.0, COLOR);
        for (int i = 0; i < MIST_SPOTS; i++) addMist(position().add(Math.cos(i * 2.1) * MIST_SPREAD, 0, Math.sin(i * 2.1) * MIST_SPREAD));
    }

    /** 霧の溜まりを置く(古い物から消える)。 */
    public void addMist(Vec3 at) {
        mists.add(new Mist(at, level().getGameTime() + MIST_TICKS));
        while (mists.size() > MIST_MAX) mists.remove(0);
        Moves.fx(this, MobFx.Kind.GUST, at, MIST_R, COLOR);
    }

    /** 今の霧の溜まりの数(テスト用)。 */
    public int mists() {
        return mists.size();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || tickCount % 10 != 0) return;
        long now = level().getGameTime();
        ghosts.entrySet().removeIf(en -> {
            if (now < en.getValue()) return false;
            en.getKey().discard();
            return true;
        });
        mists.removeIf(m -> now >= m.until);
        for (Mist m : mists) {
            if (tickCount % 20 == 0) Moves.fx(this, MobFx.Kind.SPORES, m.at, MIST_R, COLOR);
            for (LivingEntity e : Moves.foes(this, m.at, MIST_R)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, false, true));
        }
    }

    @Override
    protected List<Move> buildMoves() {
        Move charge = Lancers.charge("charge", K, COLOR, 1.5F, 6 * K, 18 * K, (m, t, i) -> {
            if (i % MIST_TRAIL == MIST_TRAIL / 2) ((MistRider) m).addMist(m.position());
        });
        Move mist = Move.of("mist").range(0, MIST_FAN).cooldown(160).weight(3).timing(18, 8, 16).grade(HitGrade.LIGHT).sign(COLOR).noAim();
        mist.onStart((m, t) -> ((MistRider) m).show(Area.fan(m.position(), m.getYRot(), MIST_FAN, 60), ((MistRider) m).windup(mist)))
                .onFire((m, t) -> {
                    MistRider r = (MistRider) m;
                    for (LivingEntity e : Moves.foesIn(m, r.areas().get(0))) Moves.hit(m, mist, e, Moves.atk(m, 0.8F), Moves.flat(m.position(), e.position()).scale(0.6), 0.1);
                    for (Vec3 p : r.spots(t, MIST_SPOTS, MIST_SPREAD, 14 * K)) r.addMist(p);
                    Moves.sound(m, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 1.4F, 0.6F);
                });
        Move phantom = Move.of("phantom").range(0, 24 * K).cooldown(220).weight(4).timing(22, 10, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> ((MistRider) m).mists.size() >= 2);
        phantom.onStart((m, t) -> {
            MistRider r = (MistRider) m;
            List<Mist> near = new ArrayList<>(r.mists);
            near.sort(Comparator.comparingDouble(x -> x.at.distanceToSqr(t.position())));
            int n = Math.min(near.size(), phase2(m) ? PHANTOMS2 : PHANTOMS);
            for (int i = 0; i < n; i++) {
                Vec3 from = near.get(i).at;
                r.show(Area.line(from, Area.yawOf(Moves.flat(from, t.position())), PHANTOM_LEN, PHANTOM_HALF), r.windup(phantom));
            }
            Moves.sound(m, SoundEvents.BELL_RESONATE, 2.0F, 0.6F);
        }).onFire((m, t) -> {
            MistRider r = (MistRider) m;
            for (Area a : r.areas()) {
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (m.markOnce("p" + e.getId())) Moves.hit(m, phantom, e, Moves.atk(m, 1.3F), Vec3.directionFromRotation(0F, a.yaw()).scale(1.0), 0.4);
                r.ghost(new Vec3(a.x(), a.y(), a.z()), Vec3.directionFromRotation(0F, a.yaw()), PHANTOM_LEN);
            }
            Moves.sound(m, SoundEvents.HORSE_GALLOP, 2.0F, 0.6F);
        });
        return List.of(Lancers.thrust("thrust", K, COLOR, 1.1F), Lancers.sweep("sweep", K, COLOR, 1.0F), charge, Lancers.rear("rear", K, COLOR, 1.4F),
                mist, phantom, roarMove(COLOR));
    }

    /** 乗り手の居ない霧の馬を走らせる(見た目だけ)。 */
    private void ghost(Vec3 from, Vec3 dir, double len) {
        if (!(level() instanceof ServerLevel sl)) return;
        KnightSteed s = ModEntityTypes.KNIGHT_STEED.get().create(sl);
        if (s == null) return;
        s.setPos(from.x, from.y, from.z);
        s.setLook(KnightSteed.MIST, (float) (K * getScale()));
        s.run(dir, len / PHANTOM_RUN, PHANTOM_RUN);
        sl.addFreshEntity(s);
        ghosts.put(s, sl.getGameTime() + PHANTOM_RUN + 10);
    }
}
