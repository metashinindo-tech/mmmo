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
 * 買い手の代理人(グラシエの祭壇「硬貨の祠」の主。Lv40。依頼者の決定 2026-11-15: 案 A)。硬貨の買い手の言葉を運ぶ人。硬貨の仮面・硬貨の肩当て・体の周りを回る硬貨の輪・金の剣。
 * 捧げ物は買い手の印章(鍵狩りの傭兵・隊長の落とし物)。動きは傭兵を大きくしたもの(tools/gen_mobs.py の agent)。
 * 技: 斬り(前の扇。パリィ可)/ 突き(踏み込み。パリィ可)/ 鎖の鉤(直線・引き寄せ・裂傷)/ 大振り(直線。パリィ可)/ 硬貨の嵐(相手の周りに硬貨が降る円。裂傷)/
 * 硬貨の爆ぜ(周りの円で押し返す)/ 雇いの笛(第二形態。鍵狩りの傭兵 2 人を呼ぶ)/ 咆哮。
 * 弱点は頭(正面) 1.2 倍、第二形態 1.3 倍。崩れ・ダウン・大振りと突きの後の隙は 2.0 倍。数値は私の判断の初期値。
 */
public class CoinAgent extends AltarBoss {

    public static final String ID = "coin_agent";
    public static final int COLOR = 0xFFCE60, BLEED_TICKS = 60;
    public static final double PHASE2 = 0.2;
    public static final float FRONT_MULT = 1.2F, FRONT_MULT2 = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("cleave", "lunge");
    public static final double SLASH_R = 3.8 * BOSS_GROW, LUNGE_LEN = 8 * BOSS_GROW, HOOK_LEN = 9 * BOSS_GROW, HOOK_HALF = 0.8 * BOSS_GROW, CLEAVE_LEN = 6 * BOSS_GROW,
            CLEAVE_HALF = 1.2 * BOSS_GROW, COIN_R = 1.8 * BOSS_GROW, BURST_R = 5 * BOSS_GROW;
    /** 硬貨の嵐の数と落ちる間隔、呼ぶ傭兵の数とレベルの下げ幅。 */
    public static final int COINS = 6, COIN_STEP = 3, HIRES = 2, HIRE_LEVEL_DROP = 4;

    public CoinAgent(EntityType<? extends CoinAgent> type, Level level) {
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
        return 3.0;
    }

    @Override
    public double preferredMax() {
        return 7.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("coin_agent_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 1.6, 0), 3.0, COLOR);
    }

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
        software.bernie.geckolib.animation.RawAnimation spin = software.bernie.geckolib.animation.RawAnimation.begin().thenLoop("animation." + ID + ".coins");
        controllers.add(new software.bernie.geckolib.animation.AnimationController<>(this, "coins", 0, state -> state.setAndContinue(spin)));
        super.registerControllers(controllers);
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

    private static CoinAgent self(MmmoMob m) {
        return (CoinAgent) m;
    }

    /** 近くの呼ばれた傭兵の数。 */
    public int hiresNearby() {
        return level().getEntitiesOfClass(KeyHunter.class, getBoundingBox().inflate(24), h -> h.isAlive() && h.summoned()).size();
    }

    /** 雇いの笛: 鍵狩りの傭兵を左右に呼ぶ(呼ばれた子は経験値・落とし物なし)。 */
    void hire(LivingEntity t) {
        if (!(level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        for (int i = 0; i < HIRES; i++) {
            KeyHunter h = com.mmmo.core.registry.ModEntityTypes.KEY_HUNTER.get().create(sl);
            if (h == null) continue;
            Vec3 side = Moves.facing(this).yRot((float) Math.PI / 2).scale(i == 0 ? 3.0 : -3.0);
            h.moveTo(getX() + side.x, getY(), getZ() + side.z, getYRot(), 0F);
            h.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, null);
            h.setMobLevel(Math.max(1, mobLevel() - HIRE_LEVEL_DROP));
            h.setPartySize(partySize());
            h.setSummoned(true);
            if (t != null && t.isAlive()) h.setTarget(t);
            sl.addFreshEntity(h);
            Moves.fx(this, MobFx.Kind.APPEAR, h.position(), 1.2, COLOR);
        }
    }

    @Override
    protected List<Move> buildMoves() {
        Move slash = Move.of("slash").range(0, SLASH_R).cooldown(24).weight(4).timing(10, 4, 12).grade(HitGrade.LIGHT).noAim();
        slash.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SLASH_R, 60), self(m).windup(slash)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, slash, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 1.2, 0), SLASH_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 1.0F);
                });
        Move lunge = Move.of("lunge").range(3 * BOSS_GROW, LUNGE_LEN).cooldown(70).weight(3).timing(14, 5, 16).grade(HitGrade.HEAVY).noAim();
        lunge.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), LUNGE_LEN, 1.0 * BOSS_GROW), self(m).windup(lunge)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, lunge, e, Moves.atk(m, 1.5F), Moves.facing(m).scale(0.6), 0.2);
                    Moves.dash(m, Moves.facing(m), 1.2);
                    Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 1F, 0.8F);
                });
        Move hook = Move.of("hook").range(3 * BOSS_GROW, HOOK_LEN).cooldown(120).weight(3).timing(18, 8, 20).grade(HitGrade.HEAVY).unparryable().stance(Stance.ATTACK).sign(COLOR).noAim();
        hook.onStart((m, t) -> {
            self(m).show(Area.line(self(m).feet(), m.getYRot(), HOOK_LEN, HOOK_HALF), self(m).windup(hook));
            Moves.sound(m, SoundEvents.CHAIN_STEP, 1.2F, 0.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                Moves.hit(m, hook, e, Moves.atk(m, 1.0F), Moves.flat(e.position(), m.position()).scale(1.2), 0.25, ModEffects.BLEED, BLEED_TICKS);
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.2F, 0.8F);
        });
        Move cleave = Move.of("cleave").range(0, CLEAVE_LEN).cooldown(110).weight(3).timing(22, 4, 24).grade(HitGrade.HEAVY).sign(COLOR).noAim();
        cleave.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), CLEAVE_LEN, CLEAVE_HALF), self(m).windup(cleave)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, cleave, e, Moves.atk(m, 2.0F), Moves.facing(m).scale(0.6), 0.3);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, self(m).ahead(CLEAVE_LEN * 0.6), 2.2, COLOR);
                    Moves.sound(m, SoundEvents.ANVIL_LAND, 0.8F, 0.6F);
                });
        // 硬貨の嵐: 左手を掲げると、相手の周りへ硬貨が順に降る(裂傷)
        Move storm = Move.of("coin_storm").range(0, 16 * BOSS_GROW).cooldown(150).weight(3).timing(20, 24, 16).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim();
        storm.onStart((m, t) -> {
            CoinAgent a = self(m);
            List<Vec3> at = a.spots(t, COINS, 3 * BOSS_GROW, 18 * BOSS_GROW);
            for (int i = 0; i < COINS; i++) a.show(Area.circle(at.get(i), COIN_R), a.windup(storm) + COIN_STEP * i + 2);
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_CHIME, 2F, 0.6F);
        }).active((m, t, k) -> {
            CoinAgent a = self(m);
            for (int i = 0; i < a.areas.size(); i++) {
                if (k != COIN_STEP * i + 1) continue;
                Area ar = a.areas.get(i);
                for (LivingEntity e : Moves.foesIn(m, ar)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, storm, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.2, ModEffects.BLEED, BLEED_TICKS);
                }
                Moves.fx(m, MobFx.Kind.BURST, ar.origin(), COIN_R, COLOR);
                Moves.fx(m, MobFx.Kind.COIN_BURST, ar.origin(), 0F, COIN_R, COLOR, false);   // 大技の演出: 硬貨の雨の着弾
                Moves.sound(m, SoundEvents.CHAIN_FALL, 1F, 1.4F);
            }
        });
        Move burst = Move.of("coin_burst").range(0, BURST_R * 0.8).cooldown(120).weight(3).timing(18, 4, 20).grade(HitGrade.HEAVY).unparryable().stance(Stance.ATTACK).sign(COLOR).noAim();
        burst.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), BURST_R), self(m).windup(burst)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, burst, e, Moves.atk(m, 1.3F), Moves.flat(m.position(), e.position()).scale(1.3), 0.4);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), BURST_R, COLOR);
                    Moves.fx(m, MobFx.Kind.COIN_BURST, m.position(), 0F, BURST_R, COLOR, false);   // 大技の演出: 弾けて散る硬貨
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.2F);
                });
        Move call = Move.of("call").range(0, 16 * BOSS_GROW).cooldown(400).weight(2).timing(12, 16, 8).stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> phase2(m) && self(m).hiresNearby() < HIRES);
        call.onStart((m, t) -> Moves.sound(m, SoundEvents.NOTE_BLOCK_FLUTE.value(), 2F, 1.8F))
                .active((m, t, k) -> {
                    if (k == 6) self(m).hire(t);
                });
        return List.of(slash, lunge, hook, cleave, storm, burst, call, roarMove(COLOR));
    }
}
