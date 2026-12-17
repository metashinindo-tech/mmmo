package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 女王蜘蛛(エルダ大森林の精鋭 Lv16〜20)。深い森の蜘蛛の巣の主。強靱が高い(重装)。
 * 技: 噛みつき(パリィ可、毒)/ 網(パリィ不可。相手の足元に印。中に居ると強く遅くなる)/
 *     毒の雨(溜めの構え。相手の周りに印 3 つ。少し遅れて毒が降る)/ 子を呼ぶ(棘蜘蛛を 2 匹。近くの子が少ない時だけ)。
 * 攻略の答え: 毒の雨の溜めにスキルを当てると崩れる。子は呼ばれたら先に片付ける(子は報酬を出さない)。
 */
public class QueenSpider extends MmmoMob {

    public static final String ID = "queen_spider";
    /** 網の半径・足止め(tick と段階)。 */
    public static final double NET_R = 2.5;
    public static final int NET_TICKS = 80, NET_AMP = 3;
    /** 毒の雨: 印の半径・中心からのずれ・印が出てから降るまで(tick)。 */
    public static final double RAIN_R = 2.0, RAIN_SPREAD = 3.0;
    public static final int RAIN_DELAY = 8;
    /** 子を呼ぶ数と、近くの子がこの数以上なら呼ばない。子のレベルは自分 − SPAWN_LEVEL_DROP。 */
    public static final int BROOD = 2, BROOD_MAX = 4, SPAWN_LEVEL_DROP = 3;
    public static final double BROOD_RANGE = 16;

    /** 毒の雨の落ちる所(発動の時に決める。保存しない)。 */
    private final List<Vec3> rainAt = new ArrayList<>();

    /** 技のエフェクトの色(糸・毒)。 */
    public static final int WEB_COLOR = 0xF2F2F2, VENOM_COLOR = 0x8FD14F;
    /** 毒の雨: しずくが落ち切るまでの tick(エフェクトを先に出す分)。 */
    public static final int RAIN_FALL = 6;

    public QueenSpider(EntityType<? extends QueenSpider> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xD8A0F0;
    }

    @Override
    public double preferredMin() {
        return 2.5;
    }

    @Override
    public double preferredMax() {
        return 7.0;
    }

    /** 近くの子(棘蜘蛛)の数。 */
    public int broodNearby() {
        return level().getEntitiesOfClass(ThornSpider.class, getBoundingBox().inflate(BROOD_RANGE), LivingEntity::isAlive).size();
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 3.2).cooldown(40).weight(4).timing(10, 3, 10).grade(HitGrade.HEAVY);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.2, 55, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.4), 0.1, ModEffects.POISON, 80));
            Moves.sound(m, SoundEvents.SPIDER_AMBIENT, 1F, 0.7F);
        });
        Move net = Move.of("net").range(4, 14).cooldown(120).weight(3).timing(16, 2, 14).grade(HitGrade.LIGHT)
                .unparryable().marker(NET_R, true).sign(WEB_COLOR);
        net.onFire((m, t) -> {
            Vec3 at = t.position();
            for (LivingEntity e : Moves.foes(m, at, NET_R)) {
                if (Moves.hit(m, net, e, Moves.atk(m, 0.4F), Vec3.ZERO, 0))
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, NET_TICKS, NET_AMP));
            }
            Moves.fx(m, MobFx.Kind.WEB, at, NET_R, WEB_COLOR);
            Moves.sound(m, SoundEvents.SPIDER_STEP, 1.2F, 0.5F);
        });
        Move rain = Move.of("rain").range(3, 14).cooldown(200).weight(2).timing(20, 10, 16).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).marker(RAIN_R, true).sign(VENOM_COLOR);
        rain.onFire((m, t) -> {
            QueenSpider q = (QueenSpider) m;
            q.rainAt.clear();
            Vec3 c = t.position();
            q.rainAt.add(c);
            double a = m.getRandom().nextDouble() * Math.PI * 2;
            for (int i = 1; i <= 2; i++) q.rainAt.add(c.add(Math.cos(a + i * 2.1) * RAIN_SPREAD, 0, Math.sin(a + i * 2.1) * RAIN_SPREAD));
            Moves.sound(m, SoundEvents.SPIDER_HURT, 1F, 0.5F);
        }).active((m, t, k) -> {
            QueenSpider q = (QueenSpider) m;
            for (Vec3 at : q.rainAt) {
                if (k < RAIN_DELAY) {
                    if (k == 0) Moves.marker(m, at, RAIN_R, RAIN_DELAY);
                    // 雨のしずくは、落ち切る時刻が傷の時刻に合うように先に降らせる
                    if (k == Math.max(0, RAIN_DELAY - RAIN_FALL)) Moves.fx(m, MobFx.Kind.RAIN, at, RAIN_R, VENOM_COLOR);
                } else if (k == RAIN_DELAY) {
                    Moves.quake(m, rain, at, RAIN_R, Moves.atk(m, 1.0F), 0.1, 0.05, ModEffects.POISON, 100);
                    Moves.fx(m, MobFx.Kind.SLIME, at, RAIN_R * 0.8, VENOM_COLOR);
                }
            }
        });
        Move summon = Move.of("summon").range(0, 14).cooldown(400).weight(2).timing(14, 20, 10)
                .when((m, t) -> ((QueenSpider) m).broodNearby() < BROOD_MAX);
        summon.onStart((m, t) -> Moves.sound(m, SoundEvents.SPIDER_AMBIENT, 1.2F, 0.6F))
                .active((m, t, k) -> {
                    if (k == 10) for (int i = 0; i < BROOD; i++) ((QueenSpider) m).spawnBrood(t, i);
                });
        return List.of(bite, net, rain, summon);
    }

    /** 子を 1 匹、腹の後ろに出す。子は報酬を出さない。 */
    private void spawnBrood(LivingEntity t, int i) {
        if (!(level() instanceof ServerLevel sl)) return;
        ThornSpider s = ModEntityTypes.THORN_SPIDER.get().create(sl);
        if (s == null) return;
        Vec3 back = Moves.facing(this).scale(-1.6).add(Moves.facing(this).yRot((float) Math.PI / 2).scale(i == 0 ? 1.0 : -1.0));
        s.moveTo(getX() + back.x, getY(), getZ() + back.z, getYRot(), 0F);
        s.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
        s.setMobLevel(Math.max(1, mobLevel() - SPAWN_LEVEL_DROP));
        s.setPartySize(partySize());
        s.setSummoned(true);
        if (t != null && t.isAlive()) s.setTarget(t);
        sl.addFreshEntity(s);
        Moves.fx(this, MobFx.Kind.WEB, s.position(), 0.9, WEB_COLOR);
    }
}
