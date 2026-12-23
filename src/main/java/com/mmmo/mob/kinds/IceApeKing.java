package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 氷背の大猿の王(グラシエの祭壇「氷河の丘」の主。Lv37。依頼者の決定 2026-11-15: 案 A)。背の氷河が山になった大猿の王。氷の冠・氷柱の髭・大きな氷の拳。
 * 捧げ物は王の背氷のかけら(大猿の落とし物)。動きは大猿を大きくしたもの(tools/gen_mobs.py の ape_king)。
 * 技: 拳の連打(2 段。パリィ可)/ 氷塊投げ(相手の足元の円に落ちる。第二形態は 3 つ)/ 叩きつけ(周りの円。凍え)/ 跳びかかりの叩きつけ(相手の足元の印へ跳んで両の拳で着地)/
 * 雪崩(第二形態。胸を叩いて背の氷河を揺らし、広く氷の塊が降る)/ 咆哮。
 * 弱点は頭(正面) 1.2 倍、第二形態 1.3 倍。崩れ・ダウン・跳びかかりと叩きつけの後の隙は 2.0 倍。数値は私の判断の初期値。
 */
public class IceApeKing extends AltarBoss {

    public static final String ID = "ice_ape_king";
    public static final int COLOR = 0x9ADCFF, FREEZE_TICKS = 50, SECOND_HIT = 6;
    public static final double PHASE2 = 0.15;
    public static final float FRONT_MULT = 1.2F, FRONT_MULT2 = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("leap", "pound");
    public static final double SWIPE_R = 4.5 * BOSS_GROW, POUND_R = 6 * BOSS_GROW, LEAP_R = 3.5 * BOSS_GROW, BOULDER_R = 2.2 * BOSS_GROW, AVALANCHE_R = 2.0 * BOSS_GROW;
    /** 氷塊の数(第一・第二)と落ちる tick、雪崩の数と落ちる tick。 */
    public static final int BOULDERS = 1, BOULDERS2 = 3, BOULDER_FALL = 10, AVALANCHES = 8, AVALANCHE_FALL = 18;

    public IceApeKing(EntityType<? extends IceApeKing> type, Level level) {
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
    public double preferredMax() {
        return 5.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.WHITE : BossEvent.BossBarColor.BLUE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("ice_ape_king_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.SHOCKWAVE, position(), 8.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        if (!"front".equals(directionOf(source))) return 1F;
        return phase() == 2 ? FRONT_MULT2 : FRONT_MULT;
    }

    private static IceApeKing self(MmmoMob m) {
        return (IceApeKing) m;
    }

    private void crush(Move move, Area a, float mult, double lift, int freeze) {
        for (LivingEntity e : Moves.foesIn(this, a)) {
            e.invulnerableTime = 0;
            if (freeze > 0) Moves.hit(this, move, e, Moves.atk(this, mult), Moves.flat(a.origin(), e.position()).scale(0.6), lift, ModEffects.FREEZE, freeze);
            else Moves.hit(this, move, e, Moves.atk(this, mult), Moves.flat(a.origin(), e.position()).scale(0.6), lift);
        }
        Moves.fx(this, MobFx.Kind.BURST, a.origin(), a.a(), COLOR);
        Moves.fx(this, MobFx.Kind.ICE_SHATTER, a.origin().add(0, 0.8, 0), 0F, a.a(), COLOR, false);   // 大技の演出: 氷塊が砕けて散る
        Moves.sound(this, SoundEvents.GLASS_BREAK, 1F, 0.5F);
    }

    @Override
    protected List<Move> buildMoves() {
        Move swipe = Move.of("swipe").anim("slash").range(0, SWIPE_R).cooldown(50).weight(4).timing(16, 12, 14).grade(HitGrade.HEAVY).noAim();
        swipe.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWIPE_R, 60), self(m).windup(swipe)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, swipe, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.2);
                    Moves.sound(m, SoundEvents.RAVAGER_ATTACK, 1F, 0.9F);
                }).active((m, t, k) -> {
                    if (k != SECOND_HIT) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        e.invulnerableTime = 0;
                        Moves.hit(m, swipe, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.9), 0.3);
                    }
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 1.6, 0), SWIPE_R, COLOR);
                });
        Move hurl = Move.of("hurl").anim("throw").range(5 * BOSS_GROW, 18 * BOSS_GROW).cooldown(90).weight(3).timing(18, BOULDER_FALL + 1, 12).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        hurl.onStart((m, t) -> {
            IceApeKing k = self(m);
            for (Vec3 c : k.spots(t, phase2(m) ? BOULDERS2 : BOULDERS, 4 * BOSS_GROW, 20 * BOSS_GROW)) {
                k.show(Area.circle(c, BOULDER_R), k.windup(hurl) + BOULDER_FALL);
                Moves.fx(m, MobFx.Kind.ROCKFALL, c, k.windup(hurl) + BOULDER_FALL, BOULDER_R, 0xC8ECFF, false);   // 大技の演出: 落ちてくる氷塊と影
            }
        }).onFire((m, t) -> {
            Moves.sound(m, SoundEvents.SNOW_GOLEM_SHOOT, 1.6F, 0.4F);
            // 投げの動きの発動は 3 刻みで、氷塊が落ちる前に終わる。落ちる時刻は予約する(2026-12-23。前は当たる刻みまで発動が続かず、誰にも当たらなかった)
            if (!(m.level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
            List<Area> at = List.copyOf(self(m).areas);
            com.mmmo.core.Scheduler.later(sl, BOULDER_FALL, () -> {
                if (m.isAlive() && !m.isRemoved()) for (Area a : at) self(m).crush(hurl, a, 1.4F, 0.3, FREEZE_TICKS);
            });
        });
        Move pound = Move.of("pound").range(0, POUND_R * 0.7).cooldown(130).weight(3).timing(24, 4, 26).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim();
        pound.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), POUND_R), self(m).windup(pound)))
                .onFire((m, t) -> {
                    self(m).crush(pound, self(m).areas.get(0), 1.8F, 0.5, FREEZE_TICKS);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), POUND_R, COLOR);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 0.5F);
                });
        // 跳びかかりの叩きつけ: 相手の足元に印 → 屈んで跳び、両の拳で着地
        Move leap = Move.of("leap").range(6 * BOSS_GROW, 16 * BOSS_GROW).cooldown(150).weight(3).timing(20, 14, 24).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        leap.onStart((m, t) -> {
            if (t != null) self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), LEAP_R), self(m).windup(leap) + 13);
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 1.2F, 0.7F);
        }).onFire((m, t) -> {
            Vec3 at = self(m).areas.get(0).origin();
            Moves.leapAt(m, at, Math.min(1.8, m.position().distanceTo(at) / 6.0), 0.8);
        }).active((m, t, k) -> {
            if (k == 12) {
                self(m).crush(leap, self(m).areas.get(0), 2.0F, 0.6, 0);
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), LEAP_R, COLOR);
                Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.6F);
            }
        });
        // 雪崩(第二形態): 胸を叩いて吼え、相手の周りへ広く氷の塊が降る
        Move avalanche = Move.of("avalanche").range(0, 18 * BOSS_GROW).cooldown(280).weight(2).timing(22, 24, 18).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        avalanche.onStart((m, t) -> {
            IceApeKing k = self(m);
            for (Vec3 c : k.spots(t, AVALANCHES, 6 * BOSS_GROW, 22 * BOSS_GROW)) {
                k.show(Area.circle(c, AVALANCHE_R), k.windup(avalanche) + AVALANCHE_FALL);
                Moves.fx(m, MobFx.Kind.ROCKFALL, c, k.windup(avalanche) + AVALANCHE_FALL, AVALANCHE_R, 0xC8ECFF, false);   // 大技の演出: 雪崩の塊
            }
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 1.6F, 0.5F);
        }).active((m, t, k) -> {
            if (k == AVALANCHE_FALL - 1) for (Area a : self(m).areas) self(m).crush(avalanche, a, 1.2F, 0.3, FREEZE_TICKS);
        });
        return List.of(swipe, hurl, pound, leap, avalanche, roarMove(COLOR));
    }
}
