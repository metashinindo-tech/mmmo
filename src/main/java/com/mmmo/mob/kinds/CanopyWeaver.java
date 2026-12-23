package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.world.TreeLayout;
import com.mmmo.world.TreeShape;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 樹冠の織り主(エルダの千年樹の頂の受け皿の主。docs/notes/p4-climb.md)。千年樹と一緒に育った女郎蜘蛛。腹は苔むした木のこぶで、背に若木が根を張って花が咲き、
 * 割れ目から琥珀の樹液が光る。脚は樹皮の縞で関節に葉の房。糸は金色。
 * 技: 噛みつき(前の細い扇。パリィ可)/ 前脚の薙ぎ(前の広い扇)/ 糸撃ち(相手へ直線。絡んで動きが鈍る)/ 網投げ(相手の所に網が残り、上にいると鈍る)/
 *     手繰り寄せ(糸の直線。掛かると守っていても引き寄せる)/ 後ろへ糸撒き(後ろの扇。絡む)/ 上の糸から落ちる(相手の所へ跳んで落ち、後は脚が絡まって隙)/
 *     第二形態: 樹液の種(相手の周り 5 か所が遅れて弾ける)・若木の花(周りの円。絡む)/ 咆哮。
 * 攻略の答え: 腹の後ろ(糸疣)は柔らかく 1.5 倍、落ちた後・目を回した時・崩れの間は 2.0 倍。受け皿の縁から外へ出ない。数値は私の判断の初期値。
 */
public class CanopyWeaver extends AltarBoss {

    public static final String ID = "canopy_weaver";
    public static final int COLOR = 0xE8C060;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("drop");
    public static final double BITE_R = 4.0 * BOSS_GROW, BITE_HALF = 25, SWIPE_R = 5.0 * BOSS_GROW, SWIPE_HALF = 70, SILK_LEN = 12 * BOSS_GROW,
            SILK_HALF = 0.9 * BOSS_GROW, WEB_R = 2.2 * BOSS_GROW, SPIN_R = 5.0 * BOSS_GROW, SPIN_HALF = 60, DROP_R = 3.4 * BOSS_GROW,
            SEED_R = 1.4 * BOSS_GROW, SEED_SPREAD = 3.5 * BOSS_GROW, SEED_RANGE = 16 * BOSS_GROW, BLOOM_R = 5.5 * BOSS_GROW, REEL_PULL = 1.6;
    /** 絡む長さ。網が残る長さと打つ間。種の数と弾けるまで。 */
    public static final int BIND_TICKS = 50, WEB_TICKS = 120, WEB_EVERY = 10, SEEDS = 5, SEED_DELAY = 22;
    public static final double EDGE_PUSH = TreeShape.ARENA_R - 2.0, EDGE_RETURN = TreeShape.ARENA_R + 1.0;

    /** 残る網: {Area, 消える tick}。 */
    private final List<Object[]> webs = new ArrayList<>();

    /** 跳びの技: 発動から着くまで(tick。発動の長さより短く)と高さ。前は着く前に発動が終わり、誰にも当たらなかった(2026-12-23)。 */
    public static final int LEAP_TICKS = 14;
    public static final double LEAP_UP = 7.0;

    public CanopyWeaver(EntityType<? extends CanopyWeaver> type, Level level) {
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
    public HitMaterial hitMaterial() {
        return HitMaterial.FLESH;
    }

    @Override
    public double preferredMin() {
        return 3.0;
    }

    @Override
    public double preferredMax() {
        return 8.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.GREEN;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("canopy_weaver_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.SPORES, position(), 6.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (exposed()) return EXPOSED_MULT;
        return "back".equals(directionOf(source)) ? BACK_MULT : 1F;
    }

    private static CanopyWeaver self(com.mmmo.mob.MmmoMob m) {
        return (CanopyWeaver) m;
    }

    private float yawTo(LivingEntity t) {
        return t == null ? getYRot() : Area.yawOf(Moves.flat(position(), t.position()));
    }

    private void face(float yaw) {
        setYRot(yaw);
        yBodyRot = yaw;
    }

    private static void bind(LivingEntity e) {
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BIND_TICKS, 2));
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(30).weight(4).timing(12, 4, 14).grade(HitGrade.HEAVY).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, bite, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.4), 0.2);
                    Moves.sound(m, SoundEvents.SPIDER_HURT, 1.4F, 0.5F);
                });
        Move swipe = Move.of("swipe").range(0, SWIPE_R).cooldown(50).weight(3).timing(16, 6, 18).grade(HitGrade.LIGHT).sign(COLOR).noAim();
        swipe.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWIPE_R, SWIPE_HALF), self(m).windup(swipe)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, swipe, e, Moves.atk(m, 0.9F), Moves.flat(m.position(), e.position()).scale(0.8), 0.2);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SWIPE_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.8F);
                });
        Move silk = Move.of("silk").range(3 * BOSS_GROW, SILK_LEN).cooldown(80).weight(3).timing(18, 6, 18).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        silk.onStart((m, t) -> {
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            self(m).show(Area.line(self(m).feet(), yaw, SILK_LEN, SILK_HALF), self(m).windup(silk));
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) if (Moves.hit(m, silk, e, Moves.atk(m, 0.6F), Vec3.ZERO, 0.0)) bind(e);
            for (int i = 1; i <= 4; i++) Moves.fx(m, MobFx.Kind.WEB, self(m).ahead(SILK_LEN * i / 4.5), 1.2, COLOR);
            Moves.sound(m, SoundEvents.SPIDER_AMBIENT, 1.4F, 0.6F);
        });
        Move web = Move.of("web").range(2 * BOSS_GROW, 14 * BOSS_GROW).cooldown(140).weight(3).timing(20, 6, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR);
        web.onStart((m, t) -> {
            if (t == null) return;
            self(m).setMoveVec(t.position());
            self(m).show(Area.circle(t.position(), WEB_R), self(m).windup(web));
        }).onFire((m, t) -> {
            Area a = Area.circle(self(m).moveVec(), WEB_R);
            for (LivingEntity e : Moves.foesIn(m, a)) if (Moves.hit(m, web, e, Moves.atk(m, 0.5F), Vec3.ZERO, 0.0)) bind(e);
            self(m).webs.add(new Object[] {a, m.tickCount + WEB_TICKS});
            Moves.fx(m, MobFx.Kind.WEB, self(m).moveVec(), WEB_R, COLOR);
            Moves.sound(m, SoundEvents.WOOL_PLACE, 1.6F, 0.6F);
        });
        Move reel = Move.of("reel").range(3 * BOSS_GROW, SILK_LEN).cooldown(160).weight(2).timing(18, 12, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        reel.onStart((m, t) -> {
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            self(m).show(Area.line(self(m).feet(), yaw, SILK_LEN, SILK_HALF), self(m).windup(reel));
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                if (Moves.hit(m, reel, e, Moves.atk(m, 0.8F), Vec3.ZERO, 0.0)) bind(e);
                // 糸に掛かれば、守っていても手繰り寄せる(押し返しの強さに関わらず)
                Vec3 in = Moves.flat(e.position(), m.position()).scale(REEL_PULL);
                e.push(in.x, 0.25, in.z);
                e.hurtMarked = true;
            }
            Moves.fx(m, MobFx.Kind.WEB, self(m).ahead(SILK_LEN * 0.5), SILK_LEN * 0.4, COLOR);
            Moves.sound(m, SoundEvents.FISHING_BOBBER_RETRIEVE, 1.6F, 0.5F);
        });
        Move spin = Move.of("spin").range(0, SPIN_R).cooldown(50).weight(3).timing(14, 4, 16).grade(HitGrade.LIGHT).noAim()
                .when((m, t) -> t != null && Moves.flat(m.position(), t.position()).dot(Moves.facing(m)) < -0.4);
        spin.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, SPIN_R, SPIN_HALF), self(m).windup(spin)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (Moves.hit(m, spin, e, Moves.atk(m, 0.8F), Moves.flat(m.position(), e.position()).scale(0.8), 0.2)) bind(e);
                    Moves.fx(m, MobFx.Kind.WEB, m.position(), SPIN_R * 0.6, COLOR);
                    Moves.sound(m, SoundEvents.WOOL_BREAK, 1.6F, 0.6F);
                });
        Move drop = Move.of("drop").range(4 * BOSS_GROW, 14 * BOSS_GROW).cooldown(200).weight(2).timing(22, 18, 40).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        drop.onStart((m, t) -> {
            Vec3 to = t == null ? self(m).ahead(6) : t.position();
            self(m).face(self(m).yawTo(t));
            self(m).setMoveVec(to);
            self(m).show(Area.circle(to, DROP_R), self(m).windup(drop) + LEAP_TICKS + 1);
            Moves.sound(m, SoundEvents.SPIDER_STEP, 2F, 0.5F);
        }).active((m, t, k) -> {
            Moves.arc(m, self(m).moveVec(), LEAP_UP, k, LEAP_TICKS);
            if (k == LEAP_TICKS) {
                m.setDeltaMovement(Vec3.ZERO);
                for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                    Moves.hit(m, drop, e, Moves.atk(m, 1.6F), Moves.flat(m.position(), e.position()).scale(0.9), 0.4);
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), DROP_R, COLOR);
                Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, m.position(), 0F, DROP_R, COLOR, false);   // 大技の演出: 落ちた所の床がめくれる
                Moves.sound(m, SoundEvents.WOOD_BREAK, 1.8F, 0.5F);
            }
        });
        Move seeds = Move.of("seeds").range(0, SEED_RANGE).cooldown(220).weight(3).timing(24, 30, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        seeds.onFire((m, t) -> {
            if (t == null) return;
            for (Vec3 s : self(m).spots(t, SEEDS, SEED_SPREAD, SEED_RANGE)) self(m).show(Area.circle(s, SEED_R), SEED_DELAY);
            Moves.sound(m, SoundEvents.AZALEA_LEAVES_BREAK, 2F, 0.6F);
        }).active((m, t, k) -> {
            if (k != SEED_DELAY) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, seeds, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.2);
                Moves.fx(m, MobFx.Kind.BURST, a.origin(), SEED_R, 0xFFB040);
            }
            Moves.sound(m, SoundEvents.HONEY_BLOCK_BREAK, 1.6F, 0.7F);
        });
        Move bloom = Move.of("bloom").range(0, BLOOM_R).cooldown(200).weight(3).timing(22, 4, 24).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        bloom.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), BLOOM_R), self(m).windup(bloom));
            Moves.sound(m, SoundEvents.SPORE_BLOSSOM_PLACE, 2F, 0.5F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (Moves.hit(m, bloom, e, Moves.atk(m, 0.8F), Moves.flat(m.position(), e.position()).scale(0.8), 0.2)) bind(e);
            Moves.fx(m, MobFx.Kind.SPORES, m.position(), BLOOM_R, 0xD080C0);
            Moves.fx(m, MobFx.Kind.PETAL_RAIN, m.position(), 0F, BLOOM_R, 0xD080C0, false);   // 大技の演出: 背の若木の花が弾けて舞う
            Moves.sound(m, SoundEvents.AZALEA_LEAVES_BREAK, 2F, 0.4F);
        });
        return List.of(bite, swipe, silk, web, reel, spin, drop, seeds, bloom, roarMove(COLOR));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        tickWebs();
        confine();
    }

    /** 残る網の上の相手を鈍らせる。 */
    private void tickWebs() {
        if (webs.isEmpty()) return;
        webs.removeIf(o -> tickCount > (int) o[1]);
        if (tickCount % WEB_EVERY != 0) return;
        for (Object[] o : webs) {
            Area a = (Area) o[0];
            Moves.fx(this, MobFx.Kind.WEB, a.origin(), WEB_R * 0.6, COLOR);
            for (LivingEntity e : Moves.foesIn(this, a)) bind(e);
        }
    }

    /** 残る網の数(試験用)。 */
    public int webs() {
        return webs.size();
    }

    /** 千年樹の頂の受け皿の上なら、縁から外へ出ない。出たら押し戻し、外へ落ちかけたら真ん中へ戻す。戻したら true。 */
    public boolean confine() {
        if (!TreeLayout.covers(getBlockX(), getBlockZ())) return false;
        var room = TreeLayout.plan().room("boss");
        if (room == null) return false;
        int floor = TreeLayout.roomFloor("boss");
        if (getY() < floor - 20) return false;
        double dx = getX() - (room.x() + 0.5), dz = getZ() - (room.z() + 0.5);
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > EDGE_RETURN || getY() < floor - 2) {
            teleportTo(room.x() + 0.5, floor + 1, room.z() + 0.5);
            setDeltaMovement(Vec3.ZERO);
            return true;
        }
        if (d > EDGE_PUSH) {
            setDeltaMovement(getDeltaMovement().add(-dx / d * 0.15, 0, -dz / d * 0.15));
            hasImpulse = true;
        }
        return false;
    }
}
