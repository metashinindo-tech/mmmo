package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 灰の不死鳥(灰都アシュヴェル・本島の焼けた記録庫の祭壇の主。Lv52。依頼者の指示 2026-11-20)。羽根が燃える記録の頁になった大きな猛禽。宙に浮いて戦う。
 * 決まり「灰からの蘇り」: 体力が尽きると灰の山になり(傷を受けない)、周りに燃えさしの頁(AshPage)が PAGES 枚刺さる。
 * REBIRTH_TICKS の間に頁を全部壊すと本当に倒れる。間に合わなければ、残った頁 1 枚につき最大体力の PAGE_HP で蘇る(何度でも。依頼者の決定)。
 * 初めて蘇ると第二形態(炎が青くなり速くなる)。
 * 技: 翼の払い(前の扇)・滑空の突っ込み(直線)・燃える頁の吹雪(広い扇)・火の雨(相手の周りに円が順に)・灰の竜巻(相手の所に留まる円。何度か打つ)・
 * 炎の書き付け(相手の周りの短い線が順に爆ぜる)・大爆発(自分の周りの大きな円。溜めが長い。溜めの構えはスキルで崩せる)・羽ばたきの押し返し(周りの円)・咆哮。
 * 数値は私の判断の初期値。
 */
public class AshPhoenix extends AltarBoss {

    public static final String ID = "ash_phoenix";
    public static final int COLOR = 0xFF8828, BLUE = 0x5096FF;
    public static final double PHASE2 = 0.2;
    /** 頁の数・蘇るまで(tick)・頁 1 枚の体力(不死鳥の最大体力に対する割合)・頁 1 枚で戻る体力(割合)・頁の輪の半径。 */
    public static final int PAGES = 5, REBIRTH_TICKS = 400;
    public static final float PAGE_LIFE = 0.03F, PAGE_HP = 0.2F;
    public static final double PAGE_R = 10;
    public static final double WING_R = 6.0, WING_HALF = 80, SWOOP_LEN = 14, SWOOP_HALF = 1.6, STORM_R = 12, STORM_HALF = 30, RAIN_R = 2.6, RAIN_SPREAD = 5.0,
            TORNADO_R = 3.5, SCRIPT_LEN = 6, SCRIPT_HALF = 0.8, SCRIPT_SPREAD = 4.0, NOVA_R = 13, FLAP_R = 6.5;
    public static final int RAIN_N = 6, RAIN_STEP = 4, RAIN_FALL = 10, TORNADO_EVERY = 13, SCRIPT_N = 4, SCRIPT_FUSE = 12, SCRIPT_STEP = 5;

    private static final EntityDataAccessor<Boolean> ASHEN = SynchedEntityData.defineId(AshPhoenix.class, EntityDataSerializers.BOOLEAN);

    private final List<UUID> pages = new ArrayList<>();
    private long rebirthAt = -1;
    /** 本当に倒れる時(頁を全部壊した)。 */
    private boolean finalDeath;
    /** 蘇る時だけ第二形態へ入れる(体力の半分では入らない)。 */
    private boolean reviving;
    private final List<Vec3> pending = new ArrayList<>();

    public AshPhoenix(EntityType<? extends AshPhoenix> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return phase() == 2 ? BLUE : COLOR;
    }

    @Override
    public double preferredMin() {
        return 3.5;
    }

    @Override
    public double preferredMax() {
        return 7.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.BLUE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("ash_phoenix_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.FLAME, position().add(0, 3.0, 0), 6.0, BLUE);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ASHEN, false);
    }

    public boolean ashen() {
        return entityData.get(ASHEN);
    }

    public long rebirthAt() {
        return rebirthAt;
    }

    /** 今の頁(居る分だけ)。 */
    public List<AshPage> pages() {
        List<AshPage> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel sl)) return out;
        for (UUID id : pages) if (sl.getEntity(id) instanceof AshPage p && p.isAlive()) out.add(p);
        return out;
    }

    /** 戻る体力(純関数): 残った頁 n 枚 × PAGE_HP(最大で満タン)。 */
    public static float rebirthHealth(float max, int n) {
        return Math.min(max, max * PAGE_HP * n);
    }

    @Override
    public void enterPhase2() {
        if (!reviving) return;
        super.enterPhase2();
    }

    /** 体力が尽きた: 頁が残る限り灰の山になる。頁を全部壊した後なら本当に倒れる。 */
    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide && !finalDeath) {
            becomeAsh();
            return;
        }
        super.die(source);
    }

    /** 灰の山になる(入る経路。解く経路は rebirth / 本当の死)。 */
    private void becomeAsh() {
        if (!(level() instanceof ServerLevel sl)) return;
        setHealth(1F);
        entityData.set(ASHEN, true);
        if (moveGoal != null) moveGoal.interrupt();
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        rebirthAt = level().getGameTime() + REBIRTH_TICKS;
        pages.clear();
        double a0 = getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; i < PAGES; i++) {
            AshPage p = ModEntityTypes.ASH_PAGE.get().create(sl);
            if (p == null) continue;
            double a = a0 + i * Math.PI * 2 / PAGES;
            double x = getX() + Math.cos(a) * PAGE_R, z = getZ() + Math.sin(a) * PAGE_R, y = getY();
            for (int up = 0; up < 6 && !sl.noCollision(p.getType().getSpawnAABB(x, y, z)); up++) y += 1;
            p.moveTo(x, y, z, (float) Math.toDegrees(a), 0F);
            p.finalizeSpawn(sl, sl.getCurrentDifficultyAt(p.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            p.setSummoned(true);
            p.setOwner(getUUID());
            p.setMobLevel(mobLevel());
            var hp = p.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(Math.max(1F, getMaxHealth() * PAGE_LIFE));
            p.setHealth(p.getMaxHealth());
            if (sl.addFreshEntity(p)) pages.add(p.getUUID());
            Moves.fx(this, MobFx.Kind.FLAME, p.position().add(0, 1.0, 0), 1.5, hitColor());
        }
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 1.0, 0), 5.0, 0x585452);
        Moves.sound(this, SoundEvents.FIRE_EXTINGUISH, 2.0F, 0.5F);
        tell(Component.translatable("mmmo.ash_phoenix.ash", PAGES, REBIRTH_TICKS / 20));
    }

    /** 蘇る: 残った頁の分だけ体力が戻り、頁は消える。初めてなら第二形態。 */
    private void rebirth(int left) {
        for (AshPage p : pages()) p.discard();
        pages.clear();
        rebirthAt = -1;
        entityData.set(ASHEN, false);
        setHealth(rebirthHealth(getMaxHealth(), left));
        Moves.fx(this, MobFx.Kind.FLAME, position().add(0, 2.0, 0), 6.0, BLUE);
        Moves.sound(this, SoundEvents.BLAZE_SHOOT, 2.0F, 0.5F);
        tell(Component.translatable("mmmo.ash_phoenix.rebirth", left));
        if (phase() == 1) {
            reviving = true;
            enterPhase2();
            reviving = false;
        } else if (moveGoal != null) moveGoal.force("roar");
    }

    /** 蘇りの時刻を今にする(GameTest から呼ぶ)。 */
    public void rebirthNowForTest() {
        if (ashen()) rebirthAt = level().getGameTime();
    }

    /** 頁を全部壊した: 本当に倒れる。 */
    private void burnOut() {
        finalDeath = true;
        rebirthAt = -1;
        entityData.set(ASHEN, false);
        tell(Component.translatable("mmmo.ash_phoenix.end"));
        LivingEntity credit = getKillCredit();
        hurt(credit instanceof Player p ? damageSources().playerAttack(p) : damageSources().genericKill(), Float.MAX_VALUE);
        if (isAlive()) kill();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && ashen() && !finalDeath) return false;
        return super.hurt(source, amount);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !ashen()) return;
        setDeltaMovement(Vec3.ZERO);
        int left = pages().size();
        bossEvent.setProgress(Math.max(0F, Math.min(1F, left / (float) PAGES)));
        if (left == 0) burnOut();
        else if (level().getGameTime() >= rebirthAt) rebirth(left);
    }

    @Override
    public boolean canAct() {
        return super.canAct() && !ashen();
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || ashen();
    }

    @Override
    public String loopOverride() {
        return ashen() ? "ash" : null;
    }

    private void tell(Component c) {
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(48))) p.displayClientMessage(c, true);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (level().isClientSide || reason == RemovalReason.UNLOADED_TO_CHUNK || reason == RemovalReason.UNLOADED_WITH_PLAYER) return;
        for (AshPage p : pages()) p.discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Ashen", ashen());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // 頁は保存しないので、灰の山のまま読み込んだら蘇る(頁が無いので体力は 1 枚分)
        if (tag.getBoolean("Ashen")) {
            entityData.set(ASHEN, true);
            rebirthAt = 0;
            pages.clear();
        }
    }

    /** 灰の山の間に読み込んだ時: 頁が無い(壊されたのではなく保存されない)ので、1 枚分で蘇る。 */
    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && ashen() && rebirthAt == 0) rebirth(1);
    }

    // ---- 技

    private static AshPhoenix self(MmmoMob m) {
        return (AshPhoenix) m;
    }

    @Override
    protected List<Move> buildMoves() {
        Move wing = Move.of("wing").range(0, WING_R).cooldown(40).weight(4).timing(16, 5, 16).grade(HitGrade.HEAVY).noAim();
        wing.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), WING_R, WING_HALF), self(m).windup(wing)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, wing, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.9), 0.3);
                    Moves.fx(m, MobFx.Kind.FLAME, m.position(), WING_R, self(m).hitColor());
                    Moves.sound(m, SoundEvents.PHANTOM_FLAP, 1.6F, 0.6F);
                });
        Move swoop = Move.of("swoop").range(4, SWOOP_LEN).run(1.3, 0, 0, SWOOP_HALF + 1.0).cooldown(100).weight(3).timing(22, 10, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        swoop.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), swoop.runLen(m), SWOOP_HALF), self(m).windup(swoop)))
                .onFire((m, t) -> m.setMoveVec(Vec3.directionFromRotation(0F, self(m).areas.get(0).yaw())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), 1.3);
                    m.setYRot(Area.yawOf(m.moveVec()));
                    if (k % 2 == 0) Moves.fx(m, MobFx.Kind.FLAME, m.position(), 1.5, self(m).hitColor());
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position(), SWOOP_HALF + 1.0))
                        if (m.markOnce("s" + e.getId())) Moves.hit(m, swoop, e, Moves.atk(m, 1.4F), m.moveVec().scale(0.9), 0.4);
                });
        Move storm = Move.of("pages").range(0, STORM_R).cooldown(120).weight(3).timing(20, 6, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        storm.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), STORM_R, STORM_HALF), self(m).windup(storm)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, storm, e, Moves.atk(m, 1.0F), Vec3.directionFromRotation(0, a.yaw()).scale(0.5), 0.1);
                    Moves.fx(m, MobFx.Kind.GUST, m.position().add(Vec3.directionFromRotation(0, a.yaw()).scale(STORM_R / 2)), STORM_R / 2, self(m).hitColor());
                    Moves.sound(m, SoundEvents.BOOK_PAGE_TURN, 2.0F, 0.6F);
                });
        Move rain = Move.of("firerain").range(0, 18).cooldown(180).weight(2).timing(22, 24, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        rain.onStart((m, t) -> {
            AshPhoenix s = self(m);
            s.pending.clear();
            s.pending.addAll(s.spots(t, RAIN_N, RAIN_SPREAD, 18));
            Moves.sound(m, SoundEvents.BLAZE_AMBIENT, 1.6F, 0.6F);
        }).active((m, t, k) -> {
            AshPhoenix s = self(m);
            int i = k / RAIN_STEP;
            if (k % RAIN_STEP == 0 && i < s.pending.size()) s.show(Area.circle(s.pending.get(i), RAIN_R), RAIN_FALL);
            int land = k - RAIN_FALL;
            if (land >= 0 && land % RAIN_STEP == 0 && land / RAIN_STEP < s.areas.size()) {
                Area a = s.areas.get(land / RAIN_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, rain, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.2);
                    e.igniteForSeconds(3);
                }
                Moves.fx(m, MobFx.Kind.FLAME, a.origin(), RAIN_R, s.hitColor());
                Moves.fx(m, MobFx.Kind.FIRE_ERUPT, a.origin(), 0F, RAIN_R, s.hitColor(), false);   // 大技の演出: 火の雨の着弾で噴き上がる火柱
                Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1.2F, 0.8F);
            }
        });
        Move tornado = Move.of("tornado").range(0, 16).cooldown(200).weight(2).timing(20, 40, 18).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        tornado.onStart((m, t) -> {
                    self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), TORNADO_R), self(m).windup(tornado) + 40);
                    Moves.fx(m, MobFx.Kind.WIND_STORM, new Vec3(t.getX(), m.getY(), t.getZ()), self(m).windup(tornado) + 40, TORNADO_R, self(m).hitColor(), false);   // 大技の演出: 灰と火の竜巻
                })
                .active((m, t, k) -> {
                    Area a = self(m).areas.get(0);
                    if (k % 4 == 0) Moves.fx(m, MobFx.Kind.DUST, a.origin().add(0, 1.5, 0), TORNADO_R, 0x585452);
                    if (k % TORNADO_EVERY != 0) return;
                    for (LivingEntity e : Moves.foesIn(m, a)) {
                        e.invulnerableTime = 0;
                        Moves.hit(m, tornado, e, Moves.atk(m, 0.7F), Vec3.ZERO, 0.5);
                    }
                    Moves.sound(m, SoundEvents.ELYTRA_FLYING, 1.0F, 0.7F);
                });
        Move script = Move.of("script").range(0, 16).cooldown(160).weight(3).timing(24, 30, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        script.onFire((m, t) -> {
            AshPhoenix s = self(m);
            Vec3 c = new Vec3(t.getX(), m.getY(), t.getZ());
            for (int i = 0; i < SCRIPT_N; i++) {
                // 炎の文字の 1 画: 相手の周りの点を真ん中にした短い線(向きはばらばら)
                double ang = m.getRandom().nextDouble() * Math.PI * 2, d = SCRIPT_SPREAD * m.getRandom().nextDouble(), turn = m.getRandom().nextDouble() * Math.PI;
                Vec3 dir = new Vec3(Math.cos(turn), 0, Math.sin(turn));
                Vec3 o = c.add(Math.cos(ang) * d, 0, Math.sin(ang) * d).subtract(dir.scale(SCRIPT_LEN / 2));
                s.show(Area.line(o, Area.yawOf(dir), SCRIPT_LEN, SCRIPT_HALF), SCRIPT_FUSE + i * SCRIPT_STEP);
            }
            Moves.sound(m, SoundEvents.BOOK_PAGE_TURN, 1.6F, 1.2F);
        }).active((m, t, k) -> {
            int i = (k - SCRIPT_FUSE) / SCRIPT_STEP;
            if (k < SCRIPT_FUSE || (k - SCRIPT_FUSE) % SCRIPT_STEP != 0 || i >= self(m).areas.size()) return;
            Area a = self(m).areas.get(i);
            for (LivingEntity e : Moves.foesIn(m, a)) {
                e.invulnerableTime = 0;
                Moves.hit(m, script, e, Moves.atk(m, 1.1F), Vec3.ZERO, 0.3);
            }
            Moves.fx(m, MobFx.Kind.FLAME, a.origin(), 2.0, self(m).hitColor());
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 1.3F);
        });
        Move nova = Move.of("nova").range(0, NOVA_R).cooldown(320).weight(2).timing(44, 6, 36).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.85F || phase2(m));
        nova.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), NOVA_R), self(m).windup(nova));
            Moves.sound(m, SoundEvents.BLAZE_AMBIENT, 2.0F, 0.4F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                Moves.hit(m, nova, e, Moves.atk(m, 2.2F), Moves.flat(m.position(), e.position()).scale(1.4), 0.6);
                e.igniteForSeconds(4);
            }
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), NOVA_R, self(m).hitColor());
            Moves.fx(m, MobFx.Kind.FLAME, m.position().add(0, 2.0, 0), NOVA_R * 0.6, self(m).hitColor());
            Moves.fx(m, MobFx.Kind.FIRE_BLAST, m.position(), 0F, NOVA_R * 0.6, self(m).hitColor(), false);   // 大技の演出: 閃光 → 爆炎 → 黒煙の大爆発
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.6F);
        });
        Move flap = Move.of("flap").range(0, FLAP_R).cooldown(80).weight(2).timing(16, 4, 14).grade(HitGrade.LIGHT).noAim();
        flap.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), FLAP_R), self(m).windup(flap)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, flap, e, Moves.atk(m, 0.6F), Moves.flat(m.position(), e.position()).scale(1.5), 0.4);
                    Moves.fx(m, MobFx.Kind.GUST, m.position(), FLAP_R, 0x585452);
                    Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 1.4F, 0.9F);
                });
        return List.of(wing, swoop, storm, rain, tornado, script, nova, flap, roarMove(COLOR));
    }
}
