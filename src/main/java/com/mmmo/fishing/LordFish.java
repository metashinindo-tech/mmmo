package com.mmmo.fishing;

import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.Scheduler;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import com.mmmo.world.FishPonds;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 主の魚(依頼者の決定 2026-12-13「五体自作」。docs/notes/p4-fishing.md)。形・絵・動きは tools/gen_mobs.py の lord_*。
 * <ul>
 *   <li>Hands-On Fishing は AbstractFish の実体だけを針へ泳がせ、掛かった魚に印(persistent data の {@link #HELD}、NoAI)を付けて動かす。
 *       釣り上げると実体を消す。クラスは読まず、この印と、アイテムと同じ ID の実体の型だけで繋ぐ。</li>
 *   <li>池に 1 匹({@link LordFishes} が置く。池の外へは出ない)。掛ける前は大きな黒い影で、跳ねた時と掛かった時に姿が見える。</li>
 *   <li>主の餌を竿に付けた人が条件の時に池に居る時だけ AI を入れて(Hands-On が探す魚になる)、浮きの近くへ寄る。それ以外は NoAI で、
 *       ほかの魚の当たりで横取りされない。泳ぎは AI に頼らず自分で動かす(Hands-On の動かし方と同じ: move してから向きを合わせる)。</li>
 *   <li>技は Mixin を使わず、掛かっている間にこの魚の側から出す。Hands-On の魚の体力は外から読めないので、前半と後半は掛かってからの時間
 *       ({@link #LATE_AT})で切り替える。傷は {@link HitFeel#play} を通し、竿の本作の浮きの bossCut で減らす。</li>
 * </ul>
 * 数値(技の間隔・強さ・範囲)は私の判断の初期値。傷の元は Baseline.mobAttack(ボス、地域の釣りのレベル)。
 */
public class LordFish extends AbstractFish implements GeoEntity {

    /** 主の 5 体。幅 = 体長 L0 − 0.1(Hands-On の体長は幅 + 0.1)。高さは tools/gen_mobs.py の LORD_FISH_H と同じ。 */
    public enum Kind {
        MOON_EYE("lord_moon_eye", "riefe", 0xD6E6FF, 1.57F, 0.45F, List.of(Skill.SPLASH_RAM, Skill.MOON_PULL), Skill.SWARM),
        MOSS_ANCIENT("lord_moss_ancient", "elda", 0x9BE070, 2.12F, 0.5F, List.of(Skill.ROOTS, Skill.RAM), Skill.POISON_SWARM),
        GLASS_SPRING("lord_glass_spring", "calm", 0xFFC878, 2.68F, 0.9F, List.of(Skill.GLASS_FINS, Skill.HEAT_BUBBLES), Skill.MIRAGE),
        STAR_ICE("lord_star_ice", "glacie", 0x96DCFF, 3.18F, 0.7F, List.of(Skill.ICICLES, Skill.FREEZE), Skill.STAR_DARK),
        SILT_ANCIENT("lord_silt_ancient", "nocte", 0x8CF0DC, 5.9F, 1.6F, List.of(Skill.VORTEX, Skill.BIG_RAM, Skill.SILT_SWARM), Skill.WISP_DARK);

        public final String id, region;
        public final int color;
        public final float width, height;
        public final List<Skill> early;
        public final Skill late;

        Kind(String id, String region, int color, float width, float height, List<Skill> early, Skill late) {
            this.id = id;
            this.region = region;
            this.color = color;
            this.width = width;
            this.height = height;
            this.early = early;
            this.late = late;
        }

        /** Hands-On の体長(倍率 1 の時。幅 + 0.1)。 */
        public double length() {
            return width + 0.1;
        }

        @Nullable
        public static Kind of(String region) {
            for (Kind k : values()) if (k.region.equals(region)) return k;
            return null;
        }

        @Nullable
        public static Kind byId(String id) {
            for (Kind k : values()) if (k.id.equals(id) || ("mmmo:" + k.id).equals(id)) return k;
            return null;
        }
    }

    /**
     * 技。anim = 動きの名前、windup = 予兆から当たるまで(tick)、mult = 傷の倍率、r = 範囲の半径。
     * 跳ねる技は姿を見せる(BREACH_TICKS)。
     */
    public enum Skill {
        SPLASH_RAM("leap", 24, 0.6F, 2.6),     // 跳ねて体当たり。水しぶきで目くらまし
        MOON_PULL("cast", 20, 0.0F, 0),       // 月光の渦: 水辺へ引く
        SWARM("spit", 20, 0.15F, 3.0),        // 小魚の群れ
        ROOTS("cast", 24, 0.7F, 2.2),         // 水底から根の棘
        RAM("leap", 24, 0.65F, 2.8),          // 跳ねて体当たり
        POISON_SWARM("spit", 20, 0.12F, 3.0), // 毒の小魚
        GLASS_FINS("spit", 22, 0.5F, 1.6),    // ガラスの鰭を飛ばす
        HEAT_BUBBLES("cast", 24, 0.6F, 2.6),  // 熱の泡(蒸気と火)
        MIRAGE("cast", 16, 0.0F, 0),          // 蜃気楼(偽の魚影 2 つ)
        ICICLES("cast", 22, 0.6F, 1.7),       // 氷柱を降らせる
        FREEZE("spit", 24, 0.3F, 3.0),        // 水面を凍らせて足止め
        STAR_DARK("cast", 16, 0.0F, 0),       // 暗くなり結晶だけ光る
        VORTEX("cast", 20, 0.12F, 4.0),       // 大渦で引き寄せ
        BIG_RAM("ram", 26, 0.9F, 3.6),        // 大きな体当たり
        SILT_SWARM("spit", 20, 0.15F, 3.4),   // 沼の小魚の群れ
        WISP_DARK("cast", 16, 0.0F, 0);       // 暗くなり鬼火だけ見える

        public final String anim;
        public final int windup;
        public final float mult;
        public final double r;

        Skill(String anim, int windup, float mult, double r) {
            this.anim = anim;
            this.windup = windup;
            this.mult = mult;
            this.r = r;
        }
    }

    /** Hands-On の印(掛かっている・Hands-On が呼んだ魚)。 */
    public static final String HELD = "handson_fishing_held", SUMMONED = "handson_fishing_summoned";
    /** 掛かってから後半になるまで(40 秒)。最初の技まで、技の間隔(前半・後半)。 */
    public static final int LATE_AT = 800, FIRST_AT = 60, GAP_EARLY = 140, GAP_LATE = 110, GAP_RANDOM = 60;
    /** 跳ねて姿を見せる長さ。小魚の群れ・引き寄せ・暗がり・蜃気楼の長さ。 */
    public static final int BREACH_TICKS = 32, SWARM_TICKS = 80, PULL_TICKS = 30, VORTEX_TICKS = 50, DARK_TICKS = 200, MIRAGE_TICKS = 200;
    /** 掛けた人を探す距離。 */
    public static final double ANGLER_RANGE = 40, FALLBACK_RANGE = 24;
    /** 泳ぎの速さ(ブロック/tick)と、向きを変える速さ(度/tick)。 */
    public static final double CRUISE = 0.06, BAITED_SPEED = 0.09;
    public static final float TURN = 6F;
    /** 池を回る時の、跳ねる間隔(tick。私の判断)。 */
    public static final int FREE_LEAP_MIN = 900, FREE_LEAP_RANDOM = 900;

    /** 姿を見せる(false = 黒い影)。暗がり(体の光る所だけ見える)。偽の魚影。 */
    private static final EntityDataAccessor<Boolean> SHOW = SynchedEntityData.defineId(LordFish.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DARK = SynchedEntityData.defineId(LordFish.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DECOY = SynchedEntityData.defineId(LordFish.class, EntityDataSerializers.BOOLEAN);
    /** 掛かって暴れている(動きの thrash)。 */
    private static final EntityDataAccessor<Boolean> FIGHT = SynchedEntityData.defineId(LordFish.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    @Nullable private Kind kind;

    // ---- 掛かっている間
    private int heldTicks, nextSkillAt, skillsUsed, breachTicks, shadowTicks, darkTicks;
    private boolean lateStarted;
    @Nullable private UUID angler;
    @Nullable private Player forced;
    // ---- 続く技(小魚の群れ・引き寄せ)
    private int swarmTicks, pullTicks;
    private Vec3 swarmAt = Vec3.ZERO;
    @Nullable private Skill swarmKind;
    private double pullStrength;
    // ---- 池を回る
    @Nullable private Vec3 target;
    private int retarget, freeLeapAt = -1;
    private boolean baited;
    // ---- 偽の魚影
    private int decoyLife;
    @Nullable private UUID decoyOf;
    private float decoyAngle;

    public LordFish(EntityType<? extends LordFish> type, Level level) {
        super(type, level);
        setNoAi(true);
        setInvulnerable(true);
        setPersistenceRequired();
    }

    // ---------------------------------------------------------------- 型と同期

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SHOW, false);
        b.define(DARK, false);
        b.define(DECOY, false);
        b.define(FIGHT, false);
    }

    /** 型(実体の型の名前から)。 */
    public Kind kind() {
        if (kind == null) {
            Kind k = Kind.byId(BuiltInRegistries.ENTITY_TYPE.getKey(getType()).getPath());
            kind = k == null ? Kind.MOON_EYE : k;
        }
        return kind;
    }

    /** 姿を見せているか(false = 黒い影)。 */
    public boolean showing() {
        return entityData.get(SHOW);
    }

    /** 暗がり(体の光る所だけ見える)。 */
    public boolean dark() {
        return entityData.get(DARK);
    }

    public boolean decoy() {
        return entityData.get(DECOY);
    }

    public boolean fighting() {
        return entityData.get(FIGHT);
    }

    /** Hands-On に掛けられている。 */
    public boolean held() {
        return getPersistentData().getBoolean(HELD);
    }

    /** Hands-On が呼んだ魚(池の主でなく、当たりのために現れた物)。 */
    public boolean summoned() {
        return getPersistentData().getBoolean(SUMMONED);
    }

    public int heldTicks() {
        return heldTicks;
    }

    public int skillsUsed() {
        return skillsUsed;
    }

    public boolean late() {
        return heldTicks >= LATE_AT;
    }

    public boolean baited() {
        return baited;
    }

    /** 試験用: 掛かってからの時間を進める。 */
    public void skipHeld(int ticks) {
        heldTicks += ticks;
        nextSkillAt = Math.min(nextSkillAt, heldTicks + 1);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("lord_decoy", decoy());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.getBoolean("lord_decoy")) discard();   // 偽の魚影は残さない
    }

    // ---------------------------------------------------------------- バニラの魚の振る舞いを止める

    @Override
    protected void registerGoals() {}   // 泳ぎは自分で動かす

    @Override
    public void travel(Vec3 travelVector) {}   // 速さで動かさない(Hands-On も自分も move で動かす)

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double dist) {
        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return InteractionResult.PASS;   // バケツで掬えない
    }

    @Override
    public ItemStack getBucketItemStack() {
        return ItemStack.EMPTY;
    }

    @Override
    protected SoundEvent getFlopSound() {
        return SoundEvents.COD_FLOP;
    }

    @Override
    protected void dropAllDeathLoot(ServerLevel level, net.minecraft.world.damagesource.DamageSource source) {}

    // ---------------------------------------------------------------- 毎 tick

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;
        if (decoy()) {
            tickDecoy(sl);
            return;
        }
        boolean held = held();
        if (held) tickFight(sl);
        else {
            if (heldTicks > 0) endFight();
            if (!summoned()) tickFree(sl);
        }
        if (breachTicks > 0) breachTicks--;
        if (shadowTicks > 0) shadowTicks--;
        if (darkTicks > 0 && --darkTicks == 0) entityData.set(DARK, false);
        tickLasting(sl);
        entityData.set(SHOW, breachTicks > 0 || held && shadowTicks == 0);
        entityData.set(FIGHT, held);
    }

    /** 掛かりが外れた・釣り上げられた(実体が残っている時)。 */
    private void endFight() {
        heldTicks = 0;
        nextSkillAt = 0;
        lateStarted = false;
        angler = null;
        darkTicks = shadowTicks = swarmTicks = pullTicks = 0;
        entityData.set(DARK, false);
        Telegraphs.clear(this);
    }

    // ---------------------------------------------------------------- 池を回る

    private void tickFree(ServerLevel sl) {
        FishPonds.Pond pond = pond();
        if (tickCount % 20 == 0) {
            baited = pond != null && baitedNear(sl, pond);
            setNoAi(!baited);   // 主の餌の人が居る時だけ Hands-On が探す魚になる
        }
        if (freeLeapAt < 0) freeLeapAt = tickCount + FREE_LEAP_MIN + random.nextInt(FREE_LEAP_RANDOM);
        Vec3 float_ = baited ? floatNear(sl) : null;
        if (float_ != null) target = float_.add(position().subtract(float_).multiply(1, 0, 1).normalize().scale(3.0)).add(0, -1.2, 0);
        else if (target == null || --retarget <= 0 || position().distanceToSqr(target) < 1.0) {
            target = pond == null ? position() : roamTarget(sl, pond, tickCount >= freeLeapAt);
            retarget = 160 + random.nextInt(120);
        }
        if (tickCount >= freeLeapAt && pond != null && FishPonds.waterY(pond) - getY() < 1.6) {   // 水面の近くで跳ねて姿を見せる
            breach(sl);
            freeLeapAt = tickCount + FREE_LEAP_MIN + random.nextInt(FREE_LEAP_RANDOM);
        }
        swimToward(target, float_ != null ? BAITED_SPEED : CRUISE);
    }

    /** 池の中の行き先(水の中だけ)。surface = 水面の近く。 */
    private Vec3 roamTarget(ServerLevel sl, FishPonds.Pond p, boolean surface) {
        int water = FishPonds.waterY(p);
        for (int i = 0; i < 8; i++) {
            double a = random.nextDouble() * Math.PI * 2, f = 0.15 + random.nextDouble() * 0.45;
            double x = p.x() + 0.5 + Math.cos(a) * p.rx() * f, z = p.z() + 0.5 + Math.sin(a) * p.rz() * f;
            double y = surface ? water - 0.4 - getBbHeight() : water - 1.0 - getBbHeight() - random.nextDouble() * Math.max(0, p.depth() * 0.5 - getBbHeight());
            Vec3 at = new Vec3(x, y, z);
            if (water(sl, at) && water(sl, at.add(0, getBbHeight(), 0))) return at;
        }
        return new Vec3(p.x() + 0.5, water - 1.0 - getBbHeight(), p.z() + 0.5);
    }

    /** 行き先へ泳ぐ(向きをゆっくり変え、前へ進む。水から出る所へは行かない)。 */
    private void swimToward(@Nullable Vec3 to, double speed) {
        if (to == null) return;
        Vec3 d = to.subtract(position());
        if (d.lengthSqr() < 0.04) return;
        float want = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        float yaw = getYRot() + Mth.clamp(Mth.wrapDegrees(want - getYRot()), -TURN, TURN);
        Vec3 fwd = Vec3.directionFromRotation(0, yaw).scale(speed);
        Vec3 step = new Vec3(fwd.x, Mth.clamp(d.y * 0.05, -speed, speed), fwd.z);
        moveSafely(step, yaw);
    }

    private void moveSafely(Vec3 step, float yaw) {
        Vec3 before = position();
        move(MoverType.SELF, step);
        if (!water((ServerLevel) level(), position().add(0, getBbHeight() * 0.5, 0))) {
            setPos(before.x, before.y, before.z);
            target = null;
        }
        setDeltaMovement(step);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        hasImpulse = true;
    }

    static boolean water(ServerLevel sl, Vec3 at) {
        return sl.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER);
    }

    @Nullable
    public FishPonds.Pond pond() {
        FishPonds.Pond p = FishPonds.at(getX(), getZ());
        return p != null && Fishing.key(p.region()).equals(kind().region) ? p : null;
    }

    /** 主の餌を付けた竿を持つ人が、条件の時刻・天気に、この池に居る。 */
    private boolean baitedNear(ServerLevel sl, FishPonds.Pond p) {
        if (!LordBait.timeOk(LordBait.WHEN.get(kind().region), sl.getDayTime(), sl.isRaining())) return false;
        for (ServerPlayer pl : sl.players()) {
            if (FishPonds.at(pl.getX(), pl.getZ()) != p) continue;
            for (InteractionHand h : InteractionHand.values()) {
                ItemStack rod = pl.getItemInHand(h);
                if (HandsOn.isRod(rod) && kind().region.equals(LordBait.baitRegion(HandsOn.tackle(rod, HandsOn.BAIT)))) return true;
            }
        }
        return false;
    }

    /** 近くの水に浮いている Hands-On の浮き(型の名前だけで見る)。 */
    @Nullable
    private Vec3 floatNear(ServerLevel sl) {
        ResourceLocation tackle = ResourceLocation.fromNamespaceAndPath(HandsOn.MOD, "tackle");
        Entity best = null;
        for (Entity e : sl.getEntities((Entity) null, getBoundingBox().inflate(32, 8, 32), e -> tackle.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()))))
            if (water(sl, e.position().add(0, -0.3, 0)) && (best == null || e.distanceToSqr(this) < best.distanceToSqr(this))) best = e;
        return best == null ? null : best.position();
    }

    // ---------------------------------------------------------------- 跳ねる(姿を見せる)

    private void breach(ServerLevel sl) {
        breachTicks = BREACH_TICKS;
        act("leap");
        Vec3 top = new Vec3(getX(), getY() + getBbHeight(), getZ());
        sl.sendParticles(ParticleTypes.SPLASH, top.x, top.y + 0.6, top.z, 30 + (int) (kind().width * 10), kind().width * 0.4, 0.3, kind().width * 0.4, 0.3);
        sl.sendParticles(ParticleTypes.BUBBLE, top.x, top.y, top.z, 20, kind().width * 0.3, 0.3, kind().width * 0.3, 0.1);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.HOSTILE, 1.0F + kind().width * 0.2F, 0.6F);
    }

    // ---------------------------------------------------------------- 掛かっている間の技

    private void tickFight(ServerLevel sl) {
        if (heldTicks == 0) {
            nextSkillAt = FIRST_AT;
            skillsUsed = 0;
        }
        heldTicks++;
        Player p = angler(sl);
        if (p == null) return;
        if (!lateStarted && late()) {   // 後半: 知らせて、後半の技をすぐ出す
            lateStarted = true;
            p.displayClientMessage(Component.translatable("mmmo.lord_fish.rage", getDisplayName()).withStyle(net.minecraft.ChatFormatting.RED), true);
            MobFx.play(sl, MobFx.Kind.ROAR, position(), 3.0 + kind().width, kind().color);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 0.8F, 0.6F);
            use(sl, kind().late, p);
            nextSkillAt = heldTicks + GAP_LATE;
            return;
        }
        if (heldTicks < nextSkillAt) return;
        List<Skill> pool = new ArrayList<>(kind().early);
        if (late()) pool.add(kind().late);
        use(sl, pool.get(random.nextInt(pool.size())), p);
        nextSkillAt = heldTicks + (late() ? GAP_LATE : GAP_EARLY) + random.nextInt(GAP_RANDOM);
    }

    /** 試験用: 掛けた人を決める(試験の人は世界の人の一覧に居ない)。 */
    public void setAngler(@Nullable Player p) {
        forced = p;
    }

    /** 掛けた人(竿を持つ人。居なければ近くの人)。 */
    @Nullable
    public Player angler(ServerLevel sl) {
        if (forced != null) return forced.isAlive() ? forced : null;
        if (angler != null) {
            Player p = sl.getPlayerByUUID(angler);
            if (p != null && p.isAlive() && p.distanceToSqr(this) < ANGLER_RANGE * ANGLER_RANGE) return p;
        }
        Player best = null;
        for (Player p : sl.players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            double d = p.distanceToSqr(this);
            boolean rod = HandsOn.isRod(p.getMainHandItem()) || HandsOn.isRod(p.getOffhandItem());
            if (d < ANGLER_RANGE * ANGLER_RANGE && rod && (best == null || d < best.distanceToSqr(this))) best = p;
        }
        if (best == null) best = sl.getNearestPlayer(this, FALLBACK_RANGE);
        angler = best == null ? null : best.getUUID();
        return best;
    }

    /** 技を出す(予兆 → windup 後に当たる)。 */
    public void use(ServerLevel sl, Skill s, Player p) {
        skillsUsed++;
        act(s.anim);
        Vec3 at = p.position();
        int w = s.windup;
        switch (s) {
            case SPLASH_RAM, RAM, BIG_RAM -> {
                breachTicks = Math.max(breachTicks, BREACH_TICKS);
                mark(at, s.r, w);
                later(sl, w, p, () -> {
                    breach(sl);
                    if (in(p, at, s.r)) {
                        strike(sl, p, s, HitGrade.HEAVY, away(p, s == Skill.BIG_RAM ? 1.4 : 0.9), 0.35);
                        if (s == Skill.SPLASH_RAM) p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0));   // 水しぶきで目くらまし
                    }
                    burst(sl, ParticleTypes.SPLASH, at, s.r, 60);
                    if (s == Skill.RAM) burst(sl, ParticleTypes.COMPOSTER, at, s.r, 30);
                });
            }
            case MOON_PULL -> {
                MobFx.play(sl, MobFx.Kind.MOONLIGHT, at, 2.5F, 3.0, kind().color);
                later(sl, w, p, () -> {
                    MobFx.play(sl, MobFx.Kind.VORTEX, waterTop(), PULL_TICKS, 2.5, kind().color);
                    pull(PULL_TICKS, 0.11);
                    sl.playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.4F, 0.6F);
                });
            }
            case SWARM, POISON_SWARM, SILT_SWARM -> {
                mark(at, s.r, w);
                later(sl, w, p, () -> {
                    swarmAt = at;
                    swarmKind = s;
                    swarmTicks = SWARM_TICKS;
                    sl.playSound(null, at.x, at.y, at.z, SoundEvents.FISH_SWIM, SoundSource.HOSTILE, 1.6F, 1.4F);
                });
            }
            case ROOTS -> {
                mark(at, s.r, w);
                later(sl, w, p, () -> {
                    MobFx.play(sl, MobFx.Kind.ROOTS, at, s.r, kind().color);
                    if (in(p, at, s.r)) {
                        strike(sl, p, s, HitGrade.HEAVY, Vec3.ZERO, 0.7);
                        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
                    }
                    sl.playSound(null, at.x, at.y, at.z, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.HOSTILE, 1.6F, 0.6F);
                });
            }
            case GLASS_FINS -> {
                List<Vec3> spots = spots(at, 3, 2.4);
                for (Vec3 c : spots) mark(c, s.r, w);
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_HIT, SoundSource.HOSTILE, 1.4F, 1.2F);
                later(sl, w, p, () -> {
                    boolean hit = false;
                    for (Vec3 c : spots) {
                        MobFx.play(sl, MobFx.Kind.CRYSTAL_ERUPT, c, s.r, kind().color);
                        if (!hit && in(p, c, s.r)) hit = strike(sl, p, s, HitGrade.LIGHT, away(p, 0.4), 0.2);
                    }
                    sl.playSound(null, at.x, at.y, at.z, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.4F, 0.8F);
                });
            }
            case HEAT_BUBBLES -> {
                mark(at, s.r, w);
                later(sl, w, p, () -> {
                    MobFx.play(sl, MobFx.Kind.FIRE_ERUPT, at, s.r, 0xFF9040);
                    burst(sl, ParticleTypes.CLOUD, at, s.r, 40);
                    if (in(p, at, s.r)) {
                        strike(sl, p, s, HitGrade.LIGHT, away(p, 0.5), 0.3);
                        p.setRemainingFireTicks(60);
                    }
                    sl.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 1.6F, 0.6F);
                });
            }
            case MIRAGE -> later(sl, w, p, () -> mirage(sl));
            case ICICLES -> {
                List<Vec3> spots = spots(at, 5, 3.6);
                for (Vec3 c : spots) {
                    mark(c, s.r, w);
                    MobFx.play(sl, MobFx.Kind.SWORD_RAIN, c, w, s.r, 0xC8ECFF);
                }
                later(sl, w, p, () -> {
                    boolean hit = false;
                    for (Vec3 c : spots) {
                        MobFx.play(sl, MobFx.Kind.ICE_ERUPT, c, s.r, kind().color);
                        if (!hit && in(p, c, s.r)) hit = strike(sl, p, s, HitGrade.LIGHT, Vec3.ZERO, 0.1);
                    }
                    sl.playSound(null, at.x, at.y, at.z, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.2F, 1.0F);
                });
            }
            case FREEZE -> {
                mark(at, s.r, w);
                MobFx.play(sl, MobFx.Kind.ICE_GATHER, at, w, s.r, kind().color);
                later(sl, w, p, () -> {
                    MobFx.play(sl, MobFx.Kind.FROST_NOVA, at, s.r, kind().color);
                    if (in(p, at, s.r)) {
                        strike(sl, p, s, HitGrade.LIGHT, Vec3.ZERO, 0);
                        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3));   // 足止め
                        p.setTicksFrozen(Math.max(p.getTicksFrozen(), 160));
                    }
                    sl.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_HURT_FREEZE, SoundSource.HOSTILE, 1.6F, 0.6F);
                });
            }
            case STAR_DARK, WISP_DARK -> later(sl, w, p, () -> {
                darkTicks = DARK_TICKS;
                entityData.set(DARK, true);
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, DARK_TICKS, 0));
                if (s == Skill.STAR_DARK) MobFx.play(sl, MobFx.Kind.STAR_SKY, waterTop(), DARK_TICKS, 10.0, kind().color);
                else burst(sl, ParticleTypes.SOUL_FIRE_FLAME, position().add(0, getBbHeight(), 0), kind().width * 0.5, 40);
                sl.playSound(null, getX(), getY(), getZ(), s == Skill.STAR_DARK ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 2.0F, 0.5F);
            });
            case VORTEX -> {
                MobFx.play(sl, MobFx.Kind.VORTEX, waterTop(), w + VORTEX_TICKS, 4.0, kind().color);
                later(sl, w, p, () -> {
                    pull(VORTEX_TICKS, 0.18);
                    swarmAt = waterTop();
                    sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, SoundSource.HOSTILE, 2.0F, 0.6F);
                });
            }
        }
    }

    /** 続く技: 小魚の群れ(その場に留まり、中に居ると傷と状態異常)と、水辺へ引く力。 */
    private void tickLasting(ServerLevel sl) {
        if (swarmTicks > 0 && swarmKind != null) {
            swarmTicks--;
            Player p = angler(sl);
            ParticleOptions fish = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(swarmKind == Skill.POISON_SWARM ? Items.PUFFERFISH : swarmKind == Skill.SILT_SWARM ? Items.SALMON : Items.COD));
            if (swarmTicks % 2 == 0) burst(sl, fish, swarmAt.add(0, 0.6, 0), swarmKind.r * 0.7, 6);
            if (swarmTicks % 4 == 0) burst(sl, ParticleTypes.SPLASH, swarmAt, swarmKind.r, 6);
            if (p != null && swarmTicks % 10 == 0 && in(p, swarmAt, swarmKind.r) && strike(sl, p, swarmKind, HitGrade.LIGHT, Vec3.ZERO, 0)) {
                if (swarmKind == Skill.POISON_SWARM) p.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
                if (swarmKind == Skill.SILT_SWARM) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
            }
        }
        if (pullTicks > 0) {
            pullTicks--;
            Player p = angler(sl);
            if (p != null) {
                Vec3 d = position().subtract(p.position()).multiply(1, 0, 1);
                if (d.lengthSqr() > 1.0) {
                    Vec3 v = d.normalize().scale(pullStrength);
                    p.push(v.x, 0, v.z);
                    p.hurtMarked = true;
                }
                if (kind() == Kind.SILT_ANCIENT && pullTicks % 10 == 0 && p.distanceToSqr(this) < Skill.VORTEX.r * Skill.VORTEX.r)
                    strike(sl, p, Skill.VORTEX, HitGrade.LIGHT, Vec3.ZERO, 0);
            }
        }
    }

    private void pull(int ticks, double strength) {
        pullTicks = ticks;
        pullStrength = strength;
    }

    /** 蜃気楼: 偽の魚影を 2 つ出し、自分も影になる(どれが本物か分からない)。 */
    private void mirage(ServerLevel sl) {
        shadowTicks = MIRAGE_TICKS;
        for (int i = 0; i < 2; i++) {
            LordFish d = new LordFish(com.mmmo.core.registry.ModEntityTypes.lordFish(kind()), sl);
            d.entityData.set(DECOY, true);
            d.entityData.set(FIGHT, true);
            d.decoyLife = MIRAGE_TICKS;
            d.decoyOf = getUUID();
            d.decoyAngle = i * 180F + 90F;
            Vec3 at = position().add(Vec3.directionFromRotation(0, getYRot() + d.decoyAngle).scale(3.0 + kind().width));
            if (!water(sl, at.add(0, getBbHeight() * 0.5, 0))) at = position();
            d.moveTo(at.x, at.y, at.z, getYRot(), 0);
            sl.addFreshEntity(d);
            MobFx.play(sl, MobFx.Kind.APPEAR, at, 1.5, kind().color);
        }
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1.6F, 0.8F);
    }

    /** 偽の魚影: 本物の周りを回って暴れ、時間で消える。打たれず、Hands-On にも探されない(NoAI)。 */
    private void tickDecoy(ServerLevel sl) {
        setNoAi(true);
        Entity real = decoyOf == null ? null : sl.getEntity(decoyOf);
        if (--decoyLife <= 0 || real == null || !real.isAlive()) {
            sl.sendParticles(ParticleTypes.CLOUD, getX(), getY() + getBbHeight(), getZ(), 12, 0.5, 0.2, 0.5, 0.02);
            discard();
            return;
        }
        entityData.set(SHOW, false);
        decoyAngle += 2.0F;
        Vec3 want = real.position().add(Vec3.directionFromRotation(0, decoyAngle).scale(3.0 + kind().width));
        Vec3 step = want.subtract(position());
        if (step.length() > 0.25) step = step.normalize().scale(0.25);
        moveSafely(step, decoyAngle + 90F);
    }

    // ---------------------------------------------------------------- 当てる

    /** 傷(Baseline のボスの一撃 × 技の倍率 × (1 − 浮きの bossCut))。当てたら true。 */
    private boolean strike(ServerLevel sl, Player p, Skill s, HitGrade grade, Vec3 push, double up) {
        if (!p.isAlive() || s.mult <= 0) return false;
        float dmg = (float) (damage(sl, s) * (1 - bossCut(p)));
        if (!p.hurt(damageSources().mobAttack(this), dmg)) return false;
        if (push.lengthSqr() > 0 || up > 0) {
            p.push(push.x, up, push.z);
            p.hurtMarked = true;
        }
        HitFeel.play(sl, this, p, HitFeel.hitPos(this, p), grade, kind().color);
        return true;
    }

    /** 技の傷(浮きで減らす前)。 */
    public double damage(ServerLevel sl, Skill s) {
        FishRegionDef def = Fishing.region(kind().region);
        int level = def == null ? 1 : def.level();
        return Baseline.mobAttack(Baseline.data(), MobRole.BOSS, level) * s.mult;
    }

    /** 竿に付いた本作の浮きの、主の技の傷の軽減。 */
    public static double bossCut(Player p) {
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack rod = p.getItemInHand(h);
            if (!HandsOn.isRod(rod)) continue;
            Tackle.Charm c = Tackle.charmOn(rod);
            return c == null ? 0 : c.bossCut();
        }
        return 0;
    }

    private void mark(Vec3 c, double r, int ticks) {
        Telegraphs.mark(this, Area.circle(c, r), ticks, -1, true);
    }

    /** 予約した当たり(その時に魚が掛かったまま・相手が生きている時だけ)。 */
    private void later(ServerLevel sl, int ticks, Player p, Runnable run) {
        Scheduler.later(sl, ticks, () -> {
            if (isAlive() && !isRemoved() && held() && p.isAlive()) run.run();
        });
    }

    private static boolean in(Player p, Vec3 c, double r) {
        return Area.circle(c, r).contains(p.position(), p.getBbWidth() / 2);
    }

    /** 魚から離れる向きの押し。 */
    private Vec3 away(Player p, double k) {
        Vec3 d = p.position().subtract(position()).multiply(1, 0, 1);
        return d.lengthSqr() < 1.0E-4 ? Vec3.ZERO : d.normalize().scale(k);
    }

    private List<Vec3> spots(Vec3 at, int n, double spread) {
        List<Vec3> out = new ArrayList<>();
        out.add(at);
        for (int i = 1; i < n; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = spread * (0.5 + random.nextDouble() * 0.5);
            out.add(at.add(Math.cos(a) * r, 0, Math.sin(a) * r));
        }
        return out;
    }

    private Vec3 waterTop() {
        FishPonds.Pond p = pond();
        return new Vec3(getX(), p == null ? getY() + getBbHeight() : FishPonds.waterY(p) + 1, getZ());
    }

    private static void burst(ServerLevel sl, ParticleOptions o, Vec3 c, double r, int n) {
        sl.sendParticles(o, c.x, c.y + 0.3, c.z, n, r * 0.5, 0.3, r * 0.5, 0.05);
    }

    // ---------------------------------------------------------------- 動き(GeckoLib)

    private static RawAnimation loop(String id, String a) {
        return RawAnimation.begin().thenLoop("animation." + id + "." + a);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 6, st -> {
            String id = kind().id;
            if (fighting()) return st.setAndContinue(loop(id, "thrash"));
            boolean moving = getDeltaMovement().horizontalDistanceSqr() > 0.004;
            return st.setAndContinue(loop(id, moving ? "swim" : "idle"));
        }));
        AnimationController<LordFish> action = new AnimationController<>(this, "action", 3, st -> PlayState.STOP);
        for (Kind k : Kind.values())
            for (String a : List.of("leap", "ram", "cast", "spit"))
                action.triggerableAnim(k.id + "." + a, RawAnimation.begin().thenPlay("animation." + k.id + "." + a));
        controllers.add(action);
    }

    /** 技の動きを一度流す(動きの名前は型ごと)。 */
    private void act(String anim) {
        triggerAnim("action", kind().id + "." + anim);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /** 実体の大きさ(型ごと)。 */
    public static EntityType.Builder<LordFish> builder(Kind k) {
        return EntityType.Builder.<LordFish>of(LordFish::new, net.minecraft.world.entity.MobCategory.WATER_AMBIENT)
                .sized(k.width, k.height).clientTrackingRange(10).noSave();
    }

    /** 池の範囲(主を探す箱)。 */
    public static AABB pondBox(FishPonds.Pond p) {
        int w = FishPonds.waterY(p);
        return new AABB(p.x() - p.rx() - 2, w - p.depth() - 3, p.z() - p.rz() - 2, p.x() + p.rx() + 3, w + 4, p.z() + p.rz() + 3);
    }
}
