package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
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
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * 硬貨の大蛇「離さぬもの」(死者の都の主。Lv50。依頼者の決定 2026-11-14: 案 A。願いの裏返し 絆 → 離さない)。
 * 死者の口の渡し賃のヴェル硬貨が鱗に置き換わった大蛇。冠の頭骨の面、首の後ろに硬貨の襟、尾の先に硬貨の房(鐘)、脇に石棺 2 つ。
 * 技: 咬みつき(前の扇。パリィ可)/ 尾の薙ぎ(背後の広い扇。攻めの構え)/ 突進(直線。パリィ不可。壁でダウン)/
 * とぐろ(相手の周りを回って囲み、終わりに締める。円の中に残るとスタン。回る体に触れると内へ押し戻される)/
 * 硬貨撒き(相手の周りに硬貨を撒く。硬貨は残る)/ 鐘の鳴き声(撒いた硬貨が全部破裂。スタン。硬貨が無い時は選ばない)/
 * とぐろの守り(守りの構え)/ 澱の吐息(前の扇を 3 回。パリィ不可。毒)/ 魂の灯り(第二形態。囚われた魂が相手の周りに降る。凍え)/ 咆哮。
 * 第二形態(体力が半分を切る): 鱗の硬貨が剥がれ落ち、胸の骨の籠の魂が見える(弱点: 胸 1.5 倍。2026-11-19 から正面でなく胸の箱。部位の当たり判定)。
 * 崩れ・ダウン・突進ととぐろの後の隙は 2.0 倍。
 */
public class CoinSerpent extends AltarBoss {

    public static final String ID = "coin_serpent";
    public static final int COLOR = 0xD4A842, SOUL = 0x9EF0FF, MIRE = 0x6A8A4A;
    public static final double PHASE2 = 0.15;
    public static final float CHEST_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("rush", "coil");
    public static final double BITE_R = 5.0 * BOSS_GROW, BITE_HALF = 30, TAIL_R = 6.5 * BOSS_GROW, TAIL_HALF = 75, RUSH_LEN = 14 * BOSS_GROW, RUSH_HALF = 1.8 * BOSS_GROW,
            RUSH_SPEED = 0.6, COIL_R = 6.0 * BOSS_GROW, COIL_SPEED = 0.55, BODY_PUSH = 2.6 * BOSS_GROW, COIN_R = 1.8 * BOSS_GROW, COIN_SPREAD = 4.5 * BOSS_GROW,
            TOLL_R = 4.0 * BOSS_GROW, BREATH_R = 7.5 * BOSS_GROW, BREATH_HALF = 28, SOUL_R = 2.2 * BOSS_GROW, SOUL_SPREAD = 4.0 * BOSS_GROW;
    /** 撒く硬貨の数(第一形態 / 第二形態)・残る tick・一度に残せる上限。吐息の脈の間隔と回数。魂の数。とぐろの締めの tick(発動から)。 */
    public static final int COINS = 4, COINS_2 = 6, COIN_LIFE = 400, COIN_MAX = 10, BREATH_STEP = 4, BREATH_PULSES = 3, SOULS = 5, COIL_SQUEEZE = 38;

    /** 撒いた硬貨(場所と、消える時刻)。サーバーだけ。 */
    private final List<Vec3> coins = new ArrayList<>();
    private final List<Long> coinEnds = new ArrayList<>();

    public CoinSerpent(EntityType<? extends CoinSerpent> type, Level level) {
        super(type, level);
        initParts();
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
        return HitMaterial.HARD;
    }

    @Override
    public double preferredMin() {
        return 3.0;
    }

    @Override
    public double preferredMax() {
        return 7.5;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.BLUE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("coin_serpent_rage");
    }

    @Override
    protected void onPhase2Roar() {
        // 鱗の硬貨が剥がれ落ちる
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 1.0 * BOSS_GROW, 0), 4.0, COLOR);
        Moves.fx(this, MobFx.Kind.DUST, position(), 4.0, COLOR);
        Moves.sound(this, SoundEvents.CHAIN_BREAK, 2F, 0.6F);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation bare = RawAnimation.begin().thenLoop("animation." + ID + ".phase2");
        controllers.add(new AnimationController<>(this, "bare", 10, state -> phase() == 2 ? state.setAndContinue(bare) : PlayState.STOP));
        super.registerControllers(controllers);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    /**
     * 部位の当たり判定(頭・首・胴の後ろ・腰・尾は部位、胸は本体の箱。assets/mmmo/parts/coin_serpent.json)。向きの倍率は使わない(理論書 7.4:
     * 部位を入れた敵は向きの倍率と二重に掛けない。値は今の弱点側の倍率を移す)。第二形態の胸(本体の箱 = 骨の籠の魂)は CHEST_MULT。
     * 崩れ・ダウン・突進ととぐろの後の隙は、どの部位も EXPOSED_MULT。
     */
    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        return phase() == 2 && hitPartId() == null ? CHEST_MULT : 1F;
    }

    // ---- 撒いた硬貨

    public List<Vec3> coins() {
        return List.copyOf(coins);
    }

    private void dropCoin(Vec3 c) {
        if (coins.size() >= COIN_MAX) {
            coins.remove(0);
            coinEnds.remove(0);
        }
        coins.add(c);
        coinEnds.add(level().getGameTime() + COIN_LIFE);
    }

    private void clearCoins() {
        coins.clear();
        coinEnds.clear();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || coins.isEmpty()) return;
        long now = level().getGameTime();
        for (int i = coins.size() - 1; i >= 0; i--) {
            if (coinEnds.get(i) <= now) {
                coins.remove(i);
                coinEnds.remove(i);
            } else if (now % 20 == i % 20) Moves.fx(this, MobFx.Kind.SIGN, coins.get(i).add(0, 0.2, 0), 0.6, COLOR);
        }
    }

    @Override
    public void die(DamageSource source) {
        clearCoins();
        super.die(source);
    }

    private static CoinSerpent self(MmmoMob m) {
        return (CoinSerpent) m;
    }

    /** 直線に這う 1 tick: 前の相手を 1 回だけ打つ。壁に当たると止まってダウン。 */
    private void runStep(Move move, int k) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), RUSH_SPEED);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.4, 0x6A6050);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.3 * BOSS_GROW)), RUSH_HALF + 0.3 * BOSS_GROW))
            if (markOnce("r" + e.getId())) Moves.hit(this, move, e, Moves.atk(this, 1.5F), moveVec().scale(1.0), 0.4);
        if (horizontalCollision && k > 2) {
            setMoveVec(Vec3.ZERO);
            Moves.fx(this, MobFx.Kind.STARS, position().add(0, 1.6 * BOSS_GROW, 0), 1.0);
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
            down();
        }
    }

    /** とぐろの 1 tick: 円の縁を回り、回る体に触れた相手を内へ押し戻す。 */
    private void coilStep(Area ring, int k) {
        Vec3 c = ring.origin();
        Vec3 r = new Vec3(getX() - c.x, 0, getZ() - c.z);
        if (r.lengthSqr() < 1.0E-4) r = Moves.facing(this).scale(-1);
        r = r.normalize();
        Vec3 tangent = new Vec3(-r.z, 0, r.x);
        Vec3 want = c.add(r.scale(COIL_R));
        Vec3 dir = tangent.add(new Vec3(want.x - getX(), 0, want.z - getZ()).scale(0.3)).normalize();
        Moves.dash(this, dir, COIL_SPEED);
        setYRot(Area.yawOf(dir));
        if (k % 4 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.0, COLOR);
        for (LivingEntity e : Moves.foes(this, position(), BODY_PUSH)) {
            Vec3 in = Moves.flat(e.position(), c).scale(0.5);
            e.push(in.x, 0.05, in.z);
            e.hurtMarked = true;
        }
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(30).weight(4).timing(12, 4, 14).grade(HitGrade.HEAVY).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, bite, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.3), 0.3);
                    Moves.sound(m, SoundEvents.EVOKER_FANGS_ATTACK, 1.2F, 0.6F);
                });
        Move tail = Move.of("tail").range(0, TAIL_R).cooldown(70).weight(3).timing(16, 5, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, tail, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.9), 0.25);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), TAIL_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
                });
        Move rush = Move.of("rush").range(5 * BOSS_GROW, RUSH_LEN).run(RUSH_SPEED, 0, 1.3 * BOSS_GROW, RUSH_HALF + 0.3 * BOSS_GROW).cooldown(150).weight(2).timing(18, 22, 28).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        rush.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), rush.runLen(m), RUSH_HALF), self(m).windup(rush)))
                .onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> self(m).runStep(rush, k));
        Move coil = Move.of("coil").range(0, 10 * BOSS_GROW).cooldown(240).weight(2).timing(14, 40, 20).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim();
        coil.onStart((m, t) -> {
            self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), COIL_R), self(m).windup(coil) + COIL_SQUEEZE);
            Moves.sound(m, SoundEvents.ARMOR_EQUIP_GOLD.value(), 2F, 0.6F);
        }).active((m, t, k) -> {
            Area ring = self(m).areas.get(0);
            if (k < COIL_SQUEEZE) {
                self(m).coilStep(ring, k);
                return;
            }
            if (k != COIL_SQUEEZE) return;
            for (LivingEntity e : Moves.foesIn(m, ring))
                Moves.hit(m, coil, e, Moves.atk(m, 1.8F), Vec3.ZERO, 0.1, ModEffects.STUN, 30);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, ring.origin(), COIL_R, COLOR);
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.6F, 0.5F);
        });
        Move scatter = Move.of("scatter").range(0, 12 * BOSS_GROW).cooldown(160).weight(3).timing(16, 6, 14).stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> self(m).coins.size() < COIN_MAX - 2);
        scatter.onStart((m, t) -> Moves.sound(m, SoundEvents.ARMOR_EQUIP_GOLD.value(), 2F, 1.2F))
                .onFire((m, t) -> {
                    CoinSerpent s = self(m);
                    for (Vec3 c : s.spots(t, phase2(m) ? COINS_2 : COINS, COIN_SPREAD, 14 * BOSS_GROW)) {
                        s.dropCoin(c);
                        coinMark(s, c);
                        Moves.fx(m, MobFx.Kind.DUST, c, 0.8, COLOR);
                    }
                    Moves.sound(m, SoundEvents.CHAIN_PLACE, 1.4F, 1.4F);
                });
        Move toll = Move.of("toll").range(0, 20 * BOSS_GROW).cooldown(140).weight(4).timing(20, 10, 18).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> !self(m).coins.isEmpty());
        toll.onStart((m, t) -> {
            CoinSerpent s = self(m);
            s.show(Area.circle(s.feet(), TOLL_R), s.windup(toll));
            for (Vec3 c : s.coins) s.show(Area.circle(c, COIN_R), s.windup(toll));
            Moves.sound(m, SoundEvents.BELL_BLOCK, 1.6F, 0.7F);
        }).onFire((m, t) -> {
            CoinSerpent s = self(m);
            for (Area a : s.areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    if (!s.markOnce("t" + e.getId())) continue;
                    Moves.hit(m, toll, e, Moves.atk(m, 1.2F), Moves.flat(a.origin(), e.position()).scale(0.5), 0.3, ModEffects.STUN, 30);
                }
                Moves.fx(m, MobFx.Kind.BURST, a.origin(), a == s.areas.get(0) ? TOLL_R : COIN_R, COLOR);
                if (a != s.areas.get(0)) Moves.fx(m, MobFx.Kind.COIN_BURST, a.origin(), 0F, COIN_R, COLOR, false);   // 大技の演出: 響きに跳ねる硬貨
            }
            Moves.fx(m, MobFx.Kind.BELL_TOLL, m.position(), 0F, TOLL_R, SOUL, false);   // 大技の演出: 鐘の響き
            Moves.sound(m, SoundEvents.BELL_BLOCK, 2F, 0.5F);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 1.2F);
            s.clearCoins();
        });
        Move guard = Move.of("guard").range(0, 8 * BOSS_GROW).cooldown(260).weight(1).timing(6, 60, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.ARMOR_EQUIP_GOLD.value(), 1.6F, 0.5F));
        Move breath = Move.of("breath").range(0, BREATH_R).cooldown(110).weight(3).timing(16, 12, 12).grade(HitGrade.LIGHT).unparryable().sign(MIRE).noAim();
        breath.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BREATH_R, BREATH_HALF), self(m).windup(breath)))
                .active((m, t, k) -> {
                    if (k % BREATH_STEP != 0 || k / BREATH_STEP >= BREATH_PULSES) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        e.invulnerableTime = 0;
                        Moves.hit(m, breath, e, Moves.atk(m, 0.5F), Vec3.ZERO, 0.05, ModEffects.POISON, 60);
                    }
                    Moves.fx(m, MobFx.Kind.SPORES, m.position().add(Moves.facing(m).scale(BREATH_R * 0.5)), BREATH_R * 0.4, MIRE);
                    Moves.sound(m, SoundEvents.FIRE_EXTINGUISH, 0.8F, 0.8F);
                });
        Move souls = Move.of("souls").range(0, 16 * BOSS_GROW).cooldown(260).weight(3).timing(24, 20, 24).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(SOUL).noAim()
                .when((m, t) -> phase2(m));
        souls.onStart((m, t) -> {
            CoinSerpent s = self(m);
            for (Vec3 c : s.spots(t, SOULS, SOUL_SPREAD, 16 * BOSS_GROW)) s.show(Area.circle(c, SOUL_R), s.windup(souls));
            Moves.fx(m, MobFx.Kind.GATHER, m.position().add(0, 1.2 * BOSS_GROW, 0), 2.0, SOUL);
            Moves.sound(m, SoundEvents.SOUL_ESCAPE.value(), 2F, 0.6F);
        }).onFire((m, t) -> {
            CoinSerpent s = self(m);
            for (Area a : s.areas) {
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (s.markOnce("s" + e.getId())) Moves.hit(m, souls, e, Moves.atk(m, 1.3F), Vec3.ZERO, 0.2, ModEffects.FREEZE, 40);
                Moves.fx(m, MobFx.Kind.BURST, a.origin(), SOUL_R, SOUL);
                Moves.fx(m, MobFx.Kind.SOUL_PILLAR, a.origin(), 0F, SOUL_R, SOUL, false);   // 大技の演出: 魂の火柱
            }
            Moves.sound(m, SoundEvents.SOUL_ESCAPE.value(), 2F, 1.2F);
        });
        return List.of(bite, tail, rush, coil, scatter, toll, guard, breath, souls, roarMove(COLOR));
    }

    /** 撒いた硬貨の印(短く光らせるだけ。破裂の赤いエリアは鐘の鳴き声の溜めで出す)。 */
    private static void coinMark(CoinSerpent s, Vec3 c) {
        Moves.fx(s, MobFx.Kind.SIGN, c.add(0, 0.3, 0), 1.0, COLOR);
    }
}
