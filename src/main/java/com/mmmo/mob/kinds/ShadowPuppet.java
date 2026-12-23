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
import com.mmmo.world.Candlestand;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.TempleLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 影絵(エルダの森に呑まれた神殿・影の間の中ボス。Lv17。依頼者の指示 2026-11-19)。神殿で森の神に捧げた影絵の芝居の人形。
 * 演者が絶えた後も、大樹の根が操り棒になって人形を動かし続けている。
 * 倒し方: 光の外では影だけ(床に伏せた影か、壁の幕に貼り付いた影)で、攻撃はすり抜ける。光を当てると人形の体が立ち上がり、EXPOSE_TICKS の間だけ打てる。
 * 光: 灯った燭台(world/Candlestand。右クリックで灯す)から CANDLE_R の内・松明かランタンを手に持った人から HAND_R の内・火か聖の魔法を当てる(当てた傷も入る)。
 * 影絵は燭台を吹き消す(snuff)。消えた燭台が多いほど速い(DARK_SPEED)。動けるのは影の間の中だけ(床と壁)。
 * 技: 影の手(相手の足元に順に 3 つの円)・影縫い(前の床の直線。遅くする)・壁の腕(壁にいる時だけ。部屋を横切る大きな扇)・吹き消し・
 * 影絵の狼(前へ跳ぶ直線)・払い(光の中でだけ。前の扇)・咆哮。数値は私の判断の初期値。
 * 形・絵・動きは tools/gen_mobs.py の shadow_puppet。床に伏せた影・壁の影の姿は client/mob/ShadowPuppetRenderer。
 */
public class ShadowPuppet extends AltarBoss {

    public static final String ID = "shadow_puppet";
    public static final int COLOR = 0xB0EC96, SHADOW_COLOR = 0x281C34;
    public static final double PHASE2 = 0.2;
    /** 光を当ててから打てる長さ(tick)。 */
    public static final int EXPOSE_TICKS = 80;
    /** 燭台の光の届く距離・手に持った灯りの届く距離(ブロック。水平)。 */
    public static final double CANDLE_R = 3.5, HAND_R = 4.0;
    /** 消えた燭台の割合 1 あたりの速さの上乗せ。 */
    public static final double DARK_SPEED = 0.6;
    /** 吹き消す時に燭台から離れて立つ距離(光の外)。 */
    public static final double SNUFF_DIST = 4.6;
    /** 壁に貼り付く長さと、次に壁へ移るまで(tick)。 */
    public static final int WALL_TICKS = 140, WALL_GAP = 260;
    /** 部屋が分からない時(卵で出した時)の広さ(半分の幅・奥行き)。 */
    public static final int FREE_HW = 9, FREE_HD = 7;
    /** 技: 影の手の数・円・間(tick)、影縫いの長さと幅と遅くする長さ、壁の腕の届く長さと開き、狼の跳ぶ長さと幅、払いの扇。 */
    public static final int GRASP_N = 3, GRASP_STEP = 8, STITCH_SLOW_TICKS = 50;
    public static final double GRASP_R = 1.8, STITCH_LEN = 12, STITCH_HALF = 1.0, SWEEP_R = 11, SWEEP_HALF = 55, BEAST_LEN = 10, BEAST_HALF = 1.3,
            SWAT_R = 4.0, SWAT_HALF = 70;
    /** 手に持つと影を照らす物。 */
    public static final List<Item> LIGHTS = List.of(Items.TORCH, Items.SOUL_TORCH, Items.LANTERN, Items.SOUL_LANTERN);
    /** 火と聖の魔法(Iron's Spells の傷の種類の札)。 */
    public static final TagKey<DamageType> ISS_FIRE = TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "fire_magic")),
            ISS_HOLY = TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "holy_magic"));
    private static final ResourceLocation DARK_ID = Mmmo.id("shadow_puppet_dark");

    /** 打てる間の終わり(ゲーム内の時刻の下位 31 ビット)。 */
    private static final EntityDataAccessor<Integer> EXPOSED_UNTIL = SynchedEntityData.defineId(ShadowPuppet.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> WALL = SynchedEntityData.defineId(ShadowPuppet.class, EntityDataSerializers.BOOLEAN);

    private final List<UUID> candles = new ArrayList<>();
    /** 動ける部屋(中心と半分の幅・奥行き)。 */
    @Nullable
    private Vec3 roomCenter;
    private int roomHw = FREE_HW, roomHd = FREE_HD;
    @Nullable
    private Vec3 wallSpot;
    private int wallUntil, nextWallAt = WALL_GAP / 2;
    private boolean wasExposed;
    @Nullable
    private Candlestand snuffTarget;
    @Nullable
    private Vec3 snuffSpot;
    private final List<Vec3> pending = new ArrayList<>();

    public ShadowPuppet(EntityType<? extends ShadowPuppet> type, Level level) {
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
        return 3.0 * BOSS_GROW;
    }

    @Override
    public double preferredMax() {
        return 6.0 * BOSS_GROW;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.PURPLE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("shadow_puppet_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 2.5, 0), 5.0, COLOR);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(EXPOSED_UNTIL, -1);
        builder.define(WALL, false);
    }

    private int now() {
        return (int) (level().getGameTime() & 0x7FFFFFFF);
    }

    /** 光が当たって人形の体がある(打てる)か。 */
    public boolean exposed() {
        int u = entityData.get(EXPOSED_UNTIL);
        return u >= 0 && now() < u;
    }

    /** 壁の幕に貼り付いているか。 */
    public boolean onWall() {
        return entityData.get(WALL);
    }

    /** 光を当てる(EXPOSE_TICKS の間打てる)。 */
    public void expose() {
        if (level().isClientSide) return;
        entityData.set(EXPOSED_UNTIL, now() + EXPOSE_TICKS);
    }

    public List<Candlestand> candles() {
        List<Candlestand> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel sl)) return out;
        for (UUID id : candles) if (sl.getEntity(id) instanceof Candlestand c && c.isAlive()) out.add(c);
        return out;
    }

    /** 消えた燭台の割合(0〜1。燭台が無ければ 1)。 */
    public double darkness() {
        List<Candlestand> cs = candles();
        if (cs.isEmpty()) return 1.0;
        int out = 0;
        for (Candlestand c : cs) if (!c.lit()) out++;
        return out / (double) cs.size();
    }

    /** (x, z) が光の中か(灯った燭台か、灯りを持った人の近く)。 */
    public boolean litAt(double x, double z) {
        for (Candlestand c : candles()) if (c.lit() && Math.hypot(c.getX() - x, c.getZ() - z) <= CANDLE_R) return true;
        for (Player p : level().players())
            if (p.isAlive() && !p.isSpectator() && holdsLight(p) && Math.hypot(p.getX() - x, p.getZ() - z) <= HAND_R && Math.abs(p.getY() - getY()) < 4) return true;
        return false;
    }

    public static boolean holdsLight(LivingEntity e) {
        return LIGHTS.contains(e.getMainHandItem().getItem()) || LIGHTS.contains(e.getOffhandItem().getItem());
    }

    /** 火か聖の傷か(光として当たる)。 */
    public static boolean lightDamage(DamageSource s) {
        return s.is(DamageTypeTags.IS_FIRE) || s.is(ISS_FIRE) || s.is(ISS_HOLY);
    }

    // ---- 部屋と燭台

    @Override
    public void onDungeonSpawn() {
        super.onDungeonSpawn();
        setupRoom();
    }

    /** 動ける部屋を決め、燭台を置く(影の間の台の上。部屋の外なら自分の周りに)。 */
    public void setupRoom() {
        if (level().isClientSide || roomCenter != null) return;
        DungeonLayout.Room r = TempleLayout.PLAN.room("shadow");
        List<Vec3> spots = new ArrayList<>();
        if (r != null && r.contains(getBlockX(), getBlockZ())) {
            roomCenter = new Vec3(r.x() + 0.5, getY(), r.z() + 0.5);
            roomHw = r.hw();
            roomHd = r.hd();
            for (int[] c : TempleLayout.CANDLE_SPOTS) spots.add(new Vec3(r.x() + c[0] + 0.5, TempleLayout.floorY() + 1, r.z() + c[1] + 0.5));
        } else {
            roomCenter = position();
            for (int[] c : TempleLayout.CANDLE_SPOTS) spots.add(new Vec3(getX() + c[0], getY(), getZ() + c[1]));
        }
        for (Vec3 s : spots) {
            Candlestand c = ModEntityTypes.CANDLESTAND.get().create(level());
            if (c == null) continue;
            c.moveTo(s.x, s.y, s.z, 0F, 0F);
            c.setOwner(getUUID());
            if (level().addFreshEntity(c)) candles.add(c.getUUID());
        }
    }

    /** 壁の幕の上の、自分に近い点(東西の壁の際)。 */
    private Vec3 wallPoint() {
        Vec3 c = roomCenter == null ? position() : roomCenter;
        double side = getX() >= c.x ? 1 : -1;
        double z = Mth.clamp(getZ(), c.z - roomHd + 2, c.z + roomHd - 2);
        return new Vec3(c.x + side * (roomHw - 0.7), getY(), z);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive()) return;
        if (roomCenter == null) setupRoom();
        int t = now();
        // 光
        if (litAt(getX(), getZ())) expose();
        boolean ex = exposed();
        if (ex && !wasExposed) {
            if (moveGoal != null && (moveGoal.current() == null || !moveGoal.current().id.equals("swat"))) moveGoal.interrupt();
            entityData.set(WALL, false);
            wallSpot = null;
            Moves.fx(this, MobFx.Kind.BURST, position().add(0, 2.0, 0), 3.0, COLOR);
            Moves.sound(this, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.4F, 0.8F);
        }
        if (!ex && wasExposed) Moves.sound(this, SoundEvents.ILLUSIONER_PREPARE_BLINDNESS, 1.0F, 1.2F);
        wasExposed = ex;
        // 暗いほど速い
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(DARK_ID, DARK_SPEED * darkness(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        // 壁: 貼り付いている間は動かず、部屋の真ん中を向く。時が来たら床へ戻る
        boolean busy = moveGoal != null && moveGoal.current() != null;
        if (onWall()) {
            getNavigation().stop();
            if (wallSpot != null) setPos(wallSpot.x, getY(), wallSpot.z);
            setDeltaMovement(0, getDeltaMovement().y, 0);
            if (roomCenter != null) {
                float yaw = Area.yawOf(Moves.flat(position(), roomCenter));
                setYRot(yaw);
                yBodyRot = yaw;
                yHeadRot = yaw;
            }
            if (t >= wallUntil && !busy) {
                entityData.set(WALL, false);
                nextWallAt = t + WALL_GAP;
            }
        } else if (wallSpot != null) {
            // 壁へ滑っていく途中
            if (busy || ex) wallSpot = null;
            else if (Math.hypot(getX() - wallSpot.x, getZ() - wallSpot.z) < 0.9) {
                entityData.set(WALL, true);
                wallUntil = t + WALL_TICKS;
            } else getNavigation().moveTo(wallSpot.x, wallSpot.y, wallSpot.z, 1.6);
        } else if (!ex && !busy && t >= nextWallAt && getTarget() != null) wallSpot = wallPoint();
        // 部屋の外へは出ない
        if (roomCenter != null) {
            double x = Mth.clamp(getX(), roomCenter.x - roomHw + 0.6, roomCenter.x + roomHw - 0.6);
            double z = Mth.clamp(getZ(), roomCenter.z - roomHd + 0.6, roomCenter.z + roomHd - 0.6);
            if (x != getX() || z != getZ()) setPos(x, getY(), z);
        }
    }

    // ---- 見た目(クライアント): 伏せた影 → 壁の影 → 立った人形 の間を滑らかに移る

    /** 影の長さ(ブロック。伏せた体の長さ)と、輪郭の光の粒。 */
    public static final double SHADOW_LEN = 4.5;
    private static final net.minecraft.core.particles.DustParticleOptions GLOW_DUST =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.69F, 0.93F, 0.59F), 0.7F);
    /** 移る速さ(1 tick あたり)。 */
    public static final float POSE_STEP = 0.2F;
    private float lie = 1F, lieO = 1F, depth = 0F, depthO = 0F;

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        lieO = lie;
        depthO = depth;
        boolean ex = exposed() || isDeadOrDying();
        float lieT = ex || onWall() ? 0F : 1F, depthT = ex ? 1F : 0F;
        lie += Mth.clamp(lieT - lie, -POSE_STEP, POSE_STEP);
        depth += Mth.clamp(depthT - depth, -POSE_STEP, POSE_STEP);
        if (!ex) {
            // 影の輪郭に苔の光の粒(暗い床でも影の在り処が分かるように)。床では体の後ろへ伏せた長さ、壁では背丈に沿って
            Vec3 f = Vec3.directionFromRotation(0, yBodyRot), side = new Vec3(-f.z, 0, f.x);
            for (int i = 0; i < 2; i++) {
                double along = random.nextDouble() * SHADOW_LEN, w = (random.nextDouble() - 0.5) * 1.6 * (1 - along / SHADOW_LEN * 0.6);
                Vec3 at = onWall() ? position().add(side.scale(w)).add(0, along, 0) : position().subtract(f.scale(along)).add(side.scale(w)).add(0, 0.05, 0);
                level().addParticle(GLOW_DUST, at.x, at.y, at.z, 0, 0.01, 0);
            }
        }
    }

    /** 床へ伏せている割合(0 = 立つ、1 = 伏せる)。 */
    public float lie(float pt) {
        return Mth.lerp(pt, lieO, lie);
    }

    /** 厚みの割合(0 = 紙のような影、1 = 人形の体)。 */
    public float depth(float pt) {
        return Mth.lerp(pt, depthO, depth);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide) return false;
        if (lightDamage(source)) expose();
        if (exposed() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        // 影は打てない: すり抜ける
        if (source.getEntity() instanceof LivingEntity && level() instanceof ServerLevel sl && invulnerableTime <= 0) {
            sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.3, getZ(), 10, 0.6, 0.1, 0.6, 0.01);
            Moves.sound(this, SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.6F, 1.6F);
            invulnerableTime = 10;
        }
        return false;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) for (Candlestand c : candles()) c.discard();
        super.remove(reason);
    }

    // ---- 技

    private static ShadowPuppet self(MmmoMob m) {
        return (ShadowPuppet) m;
    }

    private static boolean dark(MmmoMob m) {
        return !self(m).exposed();
    }

    @Nullable
    private Candlestand nearestLit() {
        Candlestand best = null;
        for (Candlestand c : candles()) if (c.lit() && (best == null || c.distanceToSqr(this) < best.distanceToSqr(this))) best = c;
        return best;
    }

    @Override
    protected List<Move> buildMoves() {
        Move grasp = Move.of("grasp").range(0, 14).cooldown(90).weight(4).timing(14, 24, 12).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> dark(m));
        grasp.onStart((m, t) -> {
            ShadowPuppet s = self(m);
            s.pending.clear();
            s.pending.addAll(s.spots(t, GRASP_N, 2.5, 14));
        }).active((m, t, k) -> {
            ShadowPuppet s = self(m);
            int i = k / GRASP_STEP;
            if (k % GRASP_STEP == 0 && i < s.pending.size()) s.show(Area.circle(s.pending.get(i), GRASP_R), GRASP_STEP);
            int land = k - GRASP_STEP;
            if (land >= 0 && land % GRASP_STEP == 0 && land / GRASP_STEP < s.areas.size()) {
                Area a = s.areas.get(land / GRASP_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, grasp, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.5);
                }
                Moves.fx(m, MobFx.Kind.ROOTS, a.origin(), GRASP_R, SHADOW_COLOR);
                Moves.sound(m, SoundEvents.EVOKER_FANGS_ATTACK, 1.2F, 0.7F);
            }
        });
        Move stitch = Move.of("stitch").range(2, STITCH_LEN).cooldown(70).weight(4).timing(12, 6, 12).grade(HitGrade.LIGHT).sign(COLOR)
                .when((m, t) -> dark(m));
        stitch.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), STITCH_LEN, STITCH_HALF), self(m).windup(stitch)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    if (!self(m).onWall()) m.setYRot(a.yaw());
                    for (LivingEntity e : Moves.foesIn(m, a))
                        Moves.hit(m, stitch, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.0, MobEffects.MOVEMENT_SLOWDOWN, STITCH_SLOW_TICKS);
                    Moves.fx(m, MobFx.Kind.WEB, a.origin().add(Vec3.directionFromRotation(0, a.yaw()).scale(STITCH_LEN / 2)), STITCH_LEN / 2, SHADOW_COLOR);
                    Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 1.2F, 0.6F);
                });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(120).weight(5).timing(18, 8, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).sign(COLOR).noAim()
                .when((m, t) -> dark(m) && self(m).onWall());
        sweep.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWEEP_R, SWEEP_HALF), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, sweep, e, Moves.atk(m, 1.4F), Moves.flat(m.position(), e.position()).scale(0.9), 0.25);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(Moves.facing(m).scale(SWEEP_R / 2)), SWEEP_R / 2, SHADOW_COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 0.5F);
                });
        Move snuff = Move.of("snuff").range(0, 40).cooldown(160).weight(3).timing(6, 14, 8).noAim()
                .when((m, t) -> dark(m) && !self(m).onWall() && self(m).nearestLit() != null);
        snuff.onStart((m, t) -> {
            ShadowPuppet s = self(m);
            s.snuffTarget = s.nearestLit();
            if (s.snuffTarget == null) return;
            Vec3 c = s.snuffTarget.position();
            Vec3 away = Moves.flat(c, m.position());
            if (away.lengthSqr() < 1e-4) away = new Vec3(1, 0, 0);
            s.snuffSpot = c.add(away.normalize().scale(SNUFF_DIST));
        }).active((m, t, k) -> {
            ShadowPuppet s = self(m);
            if (s.snuffTarget == null || s.snuffSpot == null) return;
            Vec3 d = Moves.flat(m.position(), s.snuffSpot);
            if (k < 10 && d.length() > 0.4) {
                Vec3 v = d.normalize().scale(Math.min(0.9, d.length()));
                m.setDeltaMovement(v.x, m.getDeltaMovement().y, v.z);
            }
            float yaw = Area.yawOf(Moves.flat(m.position(), s.snuffTarget.position()));
            m.setYRot(yaw);
            m.yBodyRot = yaw;
            if (k == 10) {
                if (s.snuffTarget.isAlive()) s.snuffTarget.extinguish();
                Moves.fx(m, MobFx.Kind.GUST, s.snuffTarget.position().add(0, 1, 0), 1.5, SHADOW_COLOR);
                Moves.sound(m, SoundEvents.BREEZE_IDLE_GROUND, 1.2F, 0.6F);
            }
        });
        Move beast = Move.of("beast").range(3, BEAST_LEN).run(1.2, 8, 0, 2.6).cooldown(110).weight(3).timing(16, 10, 14).grade(HitGrade.HEAVY).sign(COLOR)
                .when((m, t) -> dark(m) && !self(m).onWall());
        beast.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), beast.runLen(m), BEAST_HALF), self(m).windup(beast)))
                .active((m, t, k) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    Vec3 d = Vec3.directionFromRotation(0, a.yaw());
                    if (k < 7) m.setDeltaMovement(d.x * 1.2, m.getDeltaMovement().y, d.z * 1.2);
                    for (LivingEntity e : Moves.foesIn(m, a))
                        if (e.distanceTo(m) < 2.6 && m.markOnce("b" + e.getId())) Moves.hit(m, beast, e, Moves.atk(m, 1.3F), d.scale(0.9), 0.3);
                    if (k == 0) Moves.sound(m, SoundEvents.WOLF_GROWL, 1.6F, 0.6F);
                });
        Move swat = Move.of("swat").range(0, SWAT_R).cooldown(40).weight(4).timing(8, 4, 12).grade(HitGrade.LIGHT).noAim()
                .when((m, t) -> self(m).exposed());
        swat.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWAT_R, SWAT_HALF), self(m).windup(swat)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, swat, e, Moves.atk(m, 0.8F), Moves.facing(m).scale(0.6), 0.1);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 1.1F);
                });
        return List.of(grasp, stitch, sweep, snuff, beast, swat, roarMove(COLOR));
    }

    /** テスト用: 動ける部屋の中心。 */
    @Nullable
    public Vec3 roomCenter() {
        return roomCenter;
    }

    /** テスト用: 壁へ移す。 */
    public void toWall() {
        wallSpot = null;
        Vec3 w = wallPoint();
        setPos(w.x, getY(), w.z);
        wallSpot = w;
        entityData.set(WALL, true);
        wallUntil = now() + WALL_TICKS;
    }
}
