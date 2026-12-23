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
 * 氷河喰らい(坑の町の奥の廃坑の主。Lv36。依頼者の決定 2026-11-14 / 15: 掘り起こされた古い獣 = 氷河を掘る大蟲)。
 * 氷河に閉じ込められていた古い大蟲を、硬貨の買い手の採掘が掘り起こした。背の甲殻は古い氷河の氷(中に坑夫の道具と買い手の硬貨)、頭は氷の楔、口は四方に開く大顎。
 * 技の考え方は氷のアグナコトル(潜って足元から突き上げる・体を高く持ち上げて叩きつける・口から冷気の線)とディアブロス(潜行からの突き上げ)から借りた(tools/gen_mobs.py)。
 * 技: 噛みつき(前の扇。パリィ可)/ 薙ぎ(長い体をひねって体の周りの円。攻めの構え)/ 叩きつけ(体を高く持ち上げる長い合図 → 前の直線。第二形態は氷の欠片が直線に続いて突き出す。
 * 頭が床に刺さって隙)/ 冷気の息(長い直線。凍え)/ 氷塊吐き(相手の周りの円に順に落ちる。第二形態は 5 つ)/ 潜行(潜って相手を追い、印の円から突き上げる。潜っている間は
 * 見えず、打てない)/ 揺さぶり(床を 2 度叩いて周りの円、天井から氷柱が落ちる)/ 突進(頭を低くして長い直線)/ 間欠泉(第二形態。潜ったまま 3 度、相手の足元から突き上げる)/ 咆哮。
 * 弱点は頭(頭の部位。2026-11-19 に正面から部位へ): 1.2 倍、第二形態 1.3 倍(背の氷が割れて芯が出る)。崩れ・ダウン・突き上げと叩きつけと突進の後の隙は 2.0 倍。数値は私の判断の初期値。
 */
public class GlacierWorm extends AltarBoss {

    public static final String ID = "glacier_worm";
    public static final int COLOR = 0x9ADCFF;
    public static final double PHASE2 = 0.15;
    public static final float FRONT_MULT = 1.2F, FRONT_MULT2 = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("slam", "burrow", "geyser", "charge");
    public static final double BITE_R = 4.5 * BOSS_GROW, BITE_HALF = 40, SWEEP_R = 6 * BOSS_GROW, SLAM_LEN = 9 * BOSS_GROW, SLAM_HALF = 1.6 * BOSS_GROW;
    public static final double BREATH_LEN = 12 * BOSS_GROW, BREATH_HALF = 1.4 * BOSS_GROW, CHUNK_R = 1.8 * BOSS_GROW, ERUPT_R = 3.5 * BOSS_GROW;
    public static final double TREMOR_R = 7 * BOSS_GROW, ICICLE_R = 1.6 * BOSS_GROW, CHARGE_LEN = 14 * BOSS_GROW, CHARGE_HALF = 1.8 * BOSS_GROW, CHARGE_SPEED = 0.6;
    public static final double SHARD_GAP = 2.2 * BOSS_GROW, SHARD_R = 1.4 * BOSS_GROW;
    /** 息の脈の間隔、氷塊の数(第一・第二)と間隔、潜って追う速さ(ブロック/tick)、突き上げの印の長さ、氷柱の数と落ちる tick、欠片の数と間隔、凍えの長さ。 */
    public static final int BREATH_STEP = 4, CHUNKS = 3, CHUNKS2 = 5, CHUNK_STEP = 6, MARK = 16, ICICLES = 6, ICICLE_FALL = 14, SHARDS = 4, SHARD_STEP = 3,
            FREEZE_TICKS = 40;
    public static final double DIG_SPEED = 0.45;
    /** 間欠泉の突き上げの数と間隔(tick)。 */
    public static final int GEYSERS = 3, GEYSER_STEP = 20;

    /** 床の下に潜っている間(見えない・打てない・ぶつからない)。保存しない: 読み直すと地上へ戻る。 */
    private boolean under;

    public GlacierWorm(EntityType<? extends GlacierWorm> type, Level level) {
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
        return 4.0;
    }

    @Override
    public double preferredMax() {
        return 9.0;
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
        return Mmmo.id("glacier_worm_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 2.5, 0), 3.5, COLOR);
        Moves.fx(this, MobFx.Kind.SHOCKWAVE, position(), 8.0, COLOR);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation open = RawAnimation.begin().thenLoop("animation." + ID + ".phase2");
        controllers.add(new AnimationController<>(this, "cores", 10, state -> phase() == 2 ? state.setAndContinue(open) : PlayState.STOP));
        super.registerControllers(controllers);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    public boolean under() {
        return under;
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        // 部位の当たり判定(2026-11-19): 弱点は向きでなく頭の部位。assets/mmmo/parts/glacier_worm.json
        if (!"head".equals(hitPartId())) return 1F;
        return phase() == 2 ? FRONT_MULT2 : FRONT_MULT;
    }

    // ---- 潜る(入る経路と解く経路は対: dig / surface。技の終わり・読み直し・死で必ず地上へ戻る)

    void dig() {
        under = true;
        setInvisible(true);
        setInvulnerable(true);
    }

    void surface() {
        under = false;
        setInvisible(false);
        setInvulnerable(false);
    }

    @Override
    public void aiStep() {
        if (!level().isClientSide && !under && (isInvisible() || isInvulnerable())) surface();
        super.aiStep();
    }

    @Override
    public void die(DamageSource source) {
        surface();
        super.die(source);
    }

    @Override
    public boolean isPushable() {
        return !under && super.isPushable();
    }

    @Override
    public boolean canBeCollidedWith() {
        return !under && super.canBeCollidedWith();
    }

    @Override
    public boolean isPickable() {
        return !under && super.isPickable();
    }

    private static GlacierWorm self(MmmoMob m) {
        return (GlacierWorm) m;
    }

    /** 氷の当たり: 打って、凍えを付ける。 */
    private void frost(Move move, LivingEntity e, float mult, Vec3 push, double lift, int freeze) {
        if (freeze > 0) Moves.hit(this, move, e, Moves.atk(this, mult), push, lift, ModEffects.FREEZE, freeze);
        else Moves.hit(this, move, e, Moves.atk(this, mult), push, lift);
    }

    /** 範囲から氷が突き出す(または落ちる): 中の相手を打ち上げる。 */
    private void erupt(Move move, Area a, float mult, double lift) {
        for (LivingEntity e : Moves.foesIn(this, a)) {
            e.invulnerableTime = 0;
            frost(move, e, mult, Moves.flat(a.origin(), e.position()).scale(0.3), lift, 20);
        }
        Moves.fx(this, MobFx.Kind.BURST, a.origin(), Math.max(1.5, a.a()), COLOR);
        Moves.fx(this, MobFx.Kind.ICE_ERUPT, a.origin(), 0F, Math.max(1.5, a.a()), COLOR, false);   // 大技の演出: 突き出る氷の房
        Moves.sound(this, SoundEvents.GLASS_BREAK, 1F, 0.6F);
    }

    /** 床の下で相手の方へ進む 1 tick(床の揺れの跡を残す)。 */
    private void digToward(LivingEntity t, int k) {
        if (t == null || !t.isAlive()) return;
        Vec3 d = new Vec3(t.getX() - getX(), 0, t.getZ() - getZ());
        double len = d.length();
        if (len > 0.3) {
            Vec3 s = d.scale(Math.min(len, DIG_SPEED) / len);
            setPos(getX() + s.x, getY(), getZ() + s.z);
            setYRot(Area.yawOf(d));
        }
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.SHOCKWAVE, position(), 1.4, COLOR);
        if (k % 6 == 0) Moves.sound(this, SoundEvents.GRAVEL_BREAK, 1.2F, 0.5F);
    }

    /** 突進の 1 tick: 前の相手を 1 回だけ打つ。壁に当たると止まる。 */
    private void runStep(Move move, int k) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), CHARGE_SPEED);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.SHOCKWAVE, position(), 1.6, COLOR);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.3 * BOSS_GROW)), CHARGE_HALF + 0.3 * BOSS_GROW))
            if (markOnce("c" + e.getId())) frost(move, e, 1.4F, moveVec().scale(1.0), 0.4, 0);
        if (horizontalCollision && k > 2) setMoveVec(Vec3.ZERO);
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(30).weight(4).timing(14, 4, 14).grade(HitGrade.HEAVY).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) self(m).frost(bite, e, 1.2F, Moves.facing(m).scale(0.3), 0.2, 0);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_STRONG, 1.2F, 0.5F);
                });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(80).weight(3).timing(18, 8, 18).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), SWEEP_R), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) self(m).frost(sweep, e, 1.1F, Moves.flat(m.position(), e.position()).scale(1.0), 0.3, 0);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SWEEP_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.4F);
                });
        // 叩きつけ: 体を高く持ち上げ、頭の氷の楔から前へ叩きつける。第二形態は氷の欠片が直線の先へ続けて突き出す
        Move slam = Move.of("slam").range(0, SLAM_LEN).cooldown(90).weight(3).timing(26, 4 + SHARDS * SHARD_STEP, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        slam.onStart((m, t) -> {
            GlacierWorm w = self(m);
            w.show(Area.line(w.feet(), m.getYRot(), SLAM_LEN, SLAM_HALF), w.windup(slam));
            if (phase2(m)) for (int i = 0; i < SHARDS; i++)
                w.show(Area.circle(w.ahead(SLAM_LEN + SHARD_GAP * (i + 0.5)), SHARD_R), w.windup(slam) + SHARD_STEP * (i + 1));
        }).active((m, t, k) -> {
            GlacierWorm w = self(m);
            if (k == 0) {
                for (LivingEntity e : Moves.foesIn(m, w.areas.get(0))) w.frost(slam, e, 1.6F, Moves.facing(m).scale(0.4), 0.45, 0);
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, w.ahead(SLAM_LEN * 0.6), 3.0, COLOR);
                Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 0.6F);
            }
            for (int i = 1; i < w.areas.size(); i++) if (k == SHARD_STEP * i) w.erupt(slam, w.areas.get(i), 1.0F, 0.5);
        });
        Move breath = Move.of("breath").range(3 * BOSS_GROW, BREATH_LEN).cooldown(140).weight(3).timing(24, 30, 18).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        breath.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), BREATH_LEN, BREATH_HALF), self(m).windup(breath)))
                .active((m, t, k) -> {
                    if (k % BREATH_STEP != 0) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        e.invulnerableTime = 0;
                        self(m).frost(breath, e, 0.45F, Moves.facing(m).scale(0.15), 0.02, FREEZE_TICKS);
                    }
                    Moves.fx(m, MobFx.Kind.GUST, self(m).ahead(BREATH_LEN * 0.5), BREATH_LEN * 0.35, COLOR);
                    Moves.fx(m, MobFx.Kind.FROST_BREATH, self(m).ahead(1.5 * BOSS_GROW).add(0, 1.2, 0), m.getYRot(), BREATH_LEN, COLOR, false);   // 大技の演出: 冷気の息
                    Moves.sound(m, SoundEvents.POWDER_SNOW_STEP, 1.5F, 0.5F);
                });
        // 氷塊吐き: 相手の足元と周りへ、順に氷塊が落ちる
        Move spit = Move.of("spit").range(4 * BOSS_GROW, 16 * BOSS_GROW).cooldown(110).weight(3).timing(16, 18, 14).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        spit.onStart((m, t) -> {
            GlacierWorm w = self(m);
            int n = phase2(m) ? CHUNKS2 : CHUNKS;
            List<Vec3> at = w.spots(t, n, 3 * BOSS_GROW, 18 * BOSS_GROW);
            for (int i = 0; i < n; i++) w.show(Area.circle(at.get(i), CHUNK_R), w.windup(spit) + CHUNK_STEP * i + 2);
        }).active((m, t, k) -> {
            GlacierWorm w = self(m);
            for (int i = 0; i < w.areas.size(); i++) if (k == CHUNK_STEP * i + 1) w.erupt(spit, w.areas.get(i), 1.1F, 0.3);
            if (k % CHUNK_STEP == 0) Moves.sound(m, SoundEvents.SNOW_GOLEM_SHOOT, 1.4F, 0.4F);
        });
        // 潜行: 床へ潜って相手を追い、印の円(MARK tick)から突き上げて地上へ出る
        Move burrow = Move.of("burrow").range(5 * BOSS_GROW, 24 * BOSS_GROW).cooldown(240).weight(2).timing(24, 50, 26).grade(HitGrade.HEAVY).unparryable().armor(1000F).sign(COLOR).noAim();
        burrow.onStart((m, t) -> Moves.sound(m, SoundEvents.GRAVEL_BREAK, 2F, 0.4F))
                .active((m, t, k) -> {
                    GlacierWorm w = self(m);
                    int act = burrow.timing(m).active();
                    if (k == 0) w.dig();
                    if (k < act - MARK) w.digToward(t, k);
                    else if (k == act - MARK) w.show(Area.circle(w.feet(), ERUPT_R), MARK);
                    if (k == act - 1) {
                        w.surface();
                        w.erupt(burrow, w.areas.get(w.areas.size() - 1), 1.6F, 0.9);
                        Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), ERUPT_R, COLOR);
                        Moves.fx(m, MobFx.Kind.ICE_ERUPT, m.position(), 0F, ERUPT_R, COLOR, false);   // 大技の演出: 氷を割って跳び出す
                    }
                }).onEnd((m, t) -> self(m).surface());
        // 揺さぶり: 体を持ち上げて床を 2 度叩く(周りの円)。天井から相手の周りへ氷柱が落ちる
        Move tremor = Move.of("tremor").range(0, TREMOR_R).cooldown(160).weight(2).timing(22, 20, 18).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim();
        tremor.onStart((m, t) -> {
            GlacierWorm w = self(m);
            w.show(Area.circle(w.feet(), TREMOR_R), w.windup(tremor));
            for (Vec3 c : w.spots(t, ICICLES, 4 * BOSS_GROW, TREMOR_R * 2.2)) {
                w.show(Area.circle(c, ICICLE_R), w.windup(tremor) + ICICLE_FALL);
                Moves.fx(m, MobFx.Kind.SWORD_RAIN, c, w.windup(tremor) + ICICLE_FALL, ICICLE_R, 0xC8ECFF, false);   // 大技の演出: 揺れで落ちる氷柱
            }
        }).active((m, t, k) -> {
            GlacierWorm w = self(m);
            if (k == 0 || k == 10) {
                for (LivingEntity e : Moves.foesIn(m, w.areas.get(0))) {
                    e.invulnerableTime = 0;
                    w.frost(tremor, e, 0.7F, Moves.flat(m.position(), e.position()).scale(0.5), 0.35, 0);
                }
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), TREMOR_R, COLOR);
                Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.5F);
            }
            if (k == ICICLE_FALL - 1) for (int i = 1; i < w.areas.size(); i++) w.erupt(tremor, w.areas.get(i), 1.0F, 0.2);
        });
        Move charge = Move.of("charge").range(4 * BOSS_GROW, CHARGE_LEN).run(CHARGE_SPEED, 0, 1.3 * BOSS_GROW, CHARGE_HALF + 0.3 * BOSS_GROW).cooldown(200).weight(2).timing(18, 24, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        charge.onStart((m, t) -> {
            self(m).show(Area.line(self(m).feet(), m.getYRot(), charge.runLen(m), CHARGE_HALF), self(m).windup(charge));
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 1.2F, 0.6F);
        }).onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> {
                    if (k * CHARGE_SPEED > CHARGE_LEN) m.setMoveVec(Vec3.ZERO);
                    self(m).runStep(charge, k);
                });
        // 間欠泉(第二形態): 潜ったまま相手の足元から 3 度突き上げ、最後に地上へ出る
        Move geyser = Move.of("geyser").range(4 * BOSS_GROW, 24 * BOSS_GROW).cooldown(320).weight(2).timing(20, 60, 26).grade(HitGrade.HEAVY).unparryable().armor(1000F).sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        geyser.onStart((m, t) -> Moves.sound(m, SoundEvents.GRAVEL_BREAK, 2F, 0.3F))
                .active((m, t, k) -> {
                    GlacierWorm w = self(m);
                    if (k == 0) w.dig();
                    int i = k / GEYSER_STEP, j = k % GEYSER_STEP;
                    if (i >= GEYSERS) return;
                    if (j == 0 && t != null && t.isAlive()) {
                        w.setPos(t.getX(), w.getY(), t.getZ());
                        w.show(Area.circle(w.feet(), ERUPT_R * 0.8), MARK);
                    }
                    if (j == MARK - 1 && !w.areas.isEmpty()) {
                        if (i == GEYSERS - 1) w.surface();
                        w.erupt(geyser, w.areas.get(w.areas.size() - 1), 1.3F, 0.8);
                        Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), ERUPT_R * 0.8, COLOR);
                        Moves.fx(m, MobFx.Kind.ICE_ERUPT, m.position(), 0F, ERUPT_R * 0.8, COLOR, false);   // 大技の演出: 噴き上げで氷が突き出る
                    }
                }).onEnd((m, t) -> self(m).surface());
        return List.of(bite, sweep, slam, breath, spit, burrow, tremor, charge, geyser, roarMove(COLOR));
    }
}
