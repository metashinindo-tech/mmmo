package com.mmmo.combat.shot;

import com.mmmo.combat.hit.Crit;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEntityTypes;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 魔力弾(杖の通常攻撃と強攻撃の弾)。まっすぐ飛び、最初に当たった相手に傷を与えて消える。重力なし(弓の矢だけ落ちる: ARROW_GRAVITY)。
 * 命中は共通の打撃演出(HitFeel)を通す。見た目は色付きの粒子の尾(模型なし)。
 */
public class MagicBolt extends Projectile {

    /** 速さ(ブロック/tick)。 */
    public static final double SPEED = 1.4;
    /** 敵の飛び道具の傷の倍率(依頼者の指示 2026-11-17「敵の遠距離ダメージ下げて」。私の判断の初期値)。 */
    public static final float MOB_SHOT_DAMAGE = 0.6F;
    /** 寿命(tick)。届く距離 = SPEED × LIFE ≒ 22 ブロック。 */
    public static final int LIFE = 16;
    /** 属性なしの弾の色(淡い青紫)。 */
    public static final int NEUTRAL_COLOR = 0x9FB4FF;
    /** 弓の矢の色(P2b。弓の通常攻撃・強攻撃・スキルの弾)。 */
    public static final int ARROW_COLOR = 0xF2EAD0;
    /** 弓の矢の落ち方と飛ぶ時間(依頼者の指示 2026-11-16「飛距離と落下も入れて」)。1 tick ごとに下へ足す速さ、寿命(tick)。数値は私の判断の初期値。 */
    public static final double ARROW_GRAVITY = 0.025;
    /** 2026-11-24: 40 → 120(遠くへ上向きに撃つと、頂きの辺りで寿命が尽きて空中で消えていた。引き切りで 45 度に撃っても落ちるまで持つ長さ)。 */
    public static final int ARROW_LIFE = 120;
    /** 追う矢(神託)の寿命(前と同じ 40 × 3)。 */
    public static final int HOMING_ARROW_LIFE = 120;
    /** 上狙いの見積もりを詰める回数。 */
    private static final int AIM_STEPS = 3;
    /** 1 tick の移動の間に置く尾の粒子の数。 */
    private static final int TRAIL_STEPS = 4;

    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(MagicBolt.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HEAVY = SynchedEntityData.defineId(MagicBolt.class, EntityDataSerializers.BOOLEAN);
    /** 弓で撃った矢か(色に関わらず矢の形で描き、落ちる。尾と自作のエフェクトは出さない: 依頼者の指示 2026-11-16)。 */
    private static final EntityDataAccessor<Boolean> ARROW = SynchedEntityData.defineId(MagicBolt.class, EntityDataSerializers.BOOLEAN);
    /** 見た目(STYLE_*。2026-11-23: 爆裂の燃え盛る火の玉・爆裂矢の火の矢)。 */
    private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(MagicBolt.class, EntityDataSerializers.INT);
    public static final int STYLE_NONE = 0, STYLE_FIREBALL = 1, STYLE_FIRE_ARROW = 2, STYLE_CARD = 3, STYLE_NOTE = 4, STYLE_WAVE = 5, STYLE_SPEAR = 6;   // 4 = 吟遊詩人の音符・5 = 魔剣士の衝撃波(2026-11-25)

    /** 次に撃つ弾の倍率(強攻撃の溜め)。撃つ動きを始める側が入れ、撃った時に消す。 */
    private static final Map<LivingEntity, Float> CHARGE_SCALE = new WeakHashMap<>();

    private float damage;
    /** 神託(skill/RareSkills)で追う相手。NO_HOMING = まだ選んでいない、NOT_HOMING = 追わない。 */
    public static final int NO_HOMING = -2, NOT_HOMING = -1;
    private int homing = NO_HOMING;
    /** 寿命(tick)の上書き(爆裂の玉)。0 以下なら決まりの寿命。 */
    private int life;
    /** スキルの弾なら、そのスキル(当たった時に状態異常を付ける)。保存しない。 */
    private com.mmmo.skill.SkillDef skill;
    private HitGrade grade = HitGrade.LIGHT;
    /** 当たってもヒットストップを掛けない(プレイヤーの通常攻撃の弾。会心の時は掛ける)。保存しない。 */
    private boolean noHitStop;
    /** 相手を貫いて進むか(弓の強攻撃と流星矢)。貫く弾は、同じ相手に 1 回だけ当たる。保存しない。 */
    private boolean pierce;
    private final java.util.Set<Integer> pierced = new java.util.HashSet<>();
    /** 当てた時に相手へ付ける物(敵の弾の状態異常など)。保存しない。 */
    private java.util.function.Consumer<LivingEntity> onHit;
    /** 地面や壁に当たって止まった時(投刃士の刃が落ちる。2026-11-27)。引数は当たり(場所と面)と、止まる前の速さ。 */
    private java.util.function.BiConsumer<BlockHitResult, Vec3> onLand;

    public MagicBolt(EntityType<? extends MagicBolt> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** 次の1発の倍率を預ける(強攻撃の溜め)。 */
    public static void setChargeScale(LivingEntity shooter, float scale) {
        CHARGE_SCALE.put(shooter, scale);
    }

    /** 弓の溜め射ちの次の 1 本(矢の速さの倍率・貫くか。combat/weapon/BowCharge)。 */
    public record ChargeShot(float speed, boolean pierce) {}

    private static final Map<LivingEntity, ChargeShot> CHARGE_SHOT = new WeakHashMap<>();

    public static void setChargeShot(LivingEntity shooter, float speed, boolean pierce) {
        CHARGE_SHOT.put(shooter, new ChargeShot(speed, pierce));
    }

    /** 預けてある溜め射ちを取り出して消す。無ければ null。 */
    @javax.annotation.Nullable
    public static ChargeShot chargeShotOf(LivingEntity shooter) {
        return CHARGE_SHOT.remove(shooter);
    }

    /** 速さを倍にする(届く距離が伸びる。重力はそのまま)。 */
    public void scaleSpeed(float k) {
        setDeltaMovement(getDeltaMovement().scale(k));
    }

    /** 預けてある倍率を取り出して消す。無ければ 1。 */
    public static float chargeScaleOf(LivingEntity shooter) {
        Float s = CHARGE_SCALE.remove(shooter);
        return s != null ? s : 1F;
    }

    /**
     * 撃つ。向きは、狙っている相手が居るモブはその相手の体の中心、それ以外は視線。
     * 威力 = 撃った側の攻撃力 × scale。
     */
    public static MagicBolt shoot(LivingEntity shooter, HitGrade grade, float scale) {
        return shoot(shooter, grade, scale, 0F);
    }

    /** yawOffset = 狙いから左右へずらす角度(度。扇に撃つ時)。 */
    public static MagicBolt shoot(LivingEntity shooter, HitGrade grade, float scale, float yawOffset) {
        return shoot(shooter, grade, scale, yawOffset, 1F);
    }

    /**
     * speedK = 速さの倍率(弓の溜め射ち)。落ちる分の上狙いはこの速さで見積もり、出す前に速さを決める
     * (依頼者の指摘 2026-11-24「遠くに矢を飛ばすとうまく飛ばない」: 前は 1 倍の速さで上狙いを見積もってから速さを掛けていたので、
     * 引き切った矢は上へ外れ、溜めの浅い矢は手前に落ちた。また出た後に速さを変えていたので、クライアントの矢は 1 tick 遅い速さで出ていた)。
     */
    public static MagicBolt shoot(LivingEntity shooter, HitGrade grade, float scale, float yawOffset, float speedK) {
        return shoot(shooter, grade, scale, yawOffset, speedK, null);
    }

    /** aim = 狙う相手(null なら視線と狙いの補助で決める)。跳んで撃つ技は視線が相手から外れるので、相手を渡す(2026-12-23)。 */
    public static MagicBolt shoot(LivingEntity shooter, HitGrade grade, float scale, float yawOffset, float speedK, @javax.annotation.Nullable LivingEntity mark) {
        if (!(shooter.level() instanceof ServerLevel level)) return null;
        Vec3 from = shooter.getEyePosition().add(0, -0.25, 0);
        Vec3 dir = shooter.getLookAngle();
        if (shooter instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive())
            dir = mob.getTarget().position().add(0, mob.getTarget().getBbHeight() * 0.6, 0).subtract(from);
        if (dir.lengthSqr() < 1.0E-6) dir = Vec3.directionFromRotation(0, shooter.getYRot());
        dir = dir.normalize();
        if (mark != null) dir = mark.getBoundingBox().getCenter().subtract(from).normalize();
        else if (shooter instanceof Player) dir = assist(level, shooter, from, dir);   // 狙いの補助(三人称で狙いやすく)
        boolean arrow = isBow(shooter);
        // 矢は撃った本数だけ減る。無ければ撃てない(依頼者の決定 2026-11-20)
        if (arrow && !Arrows.take(shooter, 1)) {
            Arrows.warn(shooter);
            return null;
        }
        // 矢は落ちるので、狙った相手(モブの狙い・補助で向け直した相手)までの落ちる分だけ上を狙う
        if (arrow) {
            LivingEntity aim = mark != null ? mark : shooter instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive() ? mob.getTarget()
                    : shooter instanceof Player ? assistTarget(level, shooter, from, dir) : null;
            if (aim != null) {
                // 落ちる分: 毎 tick 速さへ重力を足してから進むので、n tick で g × n(n+1)/2 落ちる。横の速さは向きで変わるので数回で詰める
                Vec3 to = aim.getBoundingBox().getCenter().subtract(from);
                double v = SPEED * speedK, hd = to.horizontalDistance();
                Vec3 d = to.normalize();
                for (int i = 0; i < AIM_STEPS; i++) {
                    double vh = Math.max(1.0E-3, v * d.horizontalDistance());
                    double t = hd / vh;
                    d = to.add(0, 0.5 * ARROW_GRAVITY * t * (t + 1), 0).normalize();
                }
                // 届かない遠さ(溜めの浅い矢)は、一番遠くへ飛ぶ 45 度で止める
                double h = d.horizontalDistance();
                if (d.y > h && h > 1.0E-6) d = new Vec3(d.x / h * Math.sqrt(0.5), Math.sqrt(0.5), d.z / h * Math.sqrt(0.5));
                dir = d;
            }
        }
        if (yawOffset != 0F) dir = dir.yRot((float) Math.toRadians(-yawOffset));
        MagicBolt bolt = new MagicBolt(ModEntityTypes.MAGIC_BOLT.get(), level);
        bolt.entityData.set(ARROW, arrow);
        bolt.setOwner(shooter);
        bolt.damage = (float) shooter.getAttributeValue(Attributes.ATTACK_DAMAGE) * scale * (shooter instanceof com.mmmo.mob.MmmoMob ? MOB_SHOT_DAMAGE : 1F);
        bolt.grade = grade;
        bolt.entityData.set(HEAVY, grade != HitGrade.LIGHT);
        bolt.setPos(from.add(dir.scale(0.6)));
        bolt.setDeltaMovement(dir.scale(SPEED * speedK));
        com.mmmo.skill.JobSkills.onShoot(shooter, bolt);   // 吟遊詩人の矢は音符の弾(2026-11-25)
        level.addFreshEntity(bolt);
        return bolt;
    }

    /** 狙いの補助(依頼者の指示 2026-11-15「弓と魔法が三人称だと狙いづらい」): 狙いから ASSIST_DEG 度の内・ASSIST_RANGE の内の、見えている敵の真ん中へ向け直す。数値は私の判断の初期値。 */
    public static final double ASSIST_DEG = 5.0, ASSIST_RANGE = 48.0;

    public static Vec3 assist(ServerLevel level, LivingEntity shooter, Vec3 from, Vec3 dir) {
        LivingEntity t = assistTarget(level, shooter, from, dir);
        return t == null ? dir : t.getBoundingBox().getCenter().subtract(from).normalize();
    }

    /** 弓を持っているか(矢を撃つか)。 */
    public static boolean isBow(LivingEntity shooter) {
        return shooter.getMainHandItem().getItem() instanceof net.minecraft.world.item.BowItem
                || shooter.getMainHandItem().is(com.mmmo.skill.SkillRunner.classWeaponTag(com.mmmo.playerclass.ClassDefs.ARCHER));
    }

    /** 狙いの補助の相手(居なければ null)。 */
    @javax.annotation.Nullable
    public static LivingEntity assistTarget(ServerLevel level, LivingEntity shooter, Vec3 from, Vec3 dir) {
        double best = Math.cos(Math.toRadians(ASSIST_DEG));
        LivingEntity out = null;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, shooter.getBoundingBox().inflate(ASSIST_RANGE),
                e -> e != shooter && e.isAlive() && e instanceof Enemy && !e.isSpectator())) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(from);
            double len = to.length();
            if (len < 1.0E-3 || len > ASSIST_RANGE) continue;
            double cos = to.dot(dir) / len;
            if (cos <= best || !shooter.hasLineOfSight(e)) continue;
            best = cos;
            out = e;
        }
        return out;
    }

    public int homingId() {
        return homing;
    }

    public void setHomingId(int id) {
        this.homing = id;
    }

    public void setLife(int ticks) {
        this.life = ticks;
    }

    /** 弓で撃っても矢にしない(爆裂の玉)。 */
    public void setArrow(boolean value) {
        entityData.set(ARROW, value);
    }

    /** 最大まで溜めた矢か(弓手の固有パッシブ: ClassTraits)。 */
    private boolean fullCharge;

    public void setFullCharge(boolean value) {
        this.fullCharge = value;
    }

    public boolean fullCharge() {
        return fullCharge;
    }

    public void setPierce(boolean value) {
        this.pierce = value;
    }

    public boolean pierce() {
        return pierce;
    }

    /** 当てた時に相手へ付ける物(敵の弾の状態異常など)。 */
    public void setOnHit(java.util.function.Consumer<LivingEntity> f) {
        this.onHit = f;
    }

    public void setOnLand(java.util.function.BiConsumer<BlockHitResult, Vec3> f) {
        this.onLand = f;
    }

    /** スキルの弾ならそのスキル。通常攻撃の弾は null。 */
    public com.mmmo.skill.SkillDef skill() {
        return skill;
    }

    public void setSkill(com.mmmo.skill.SkillDef def) {
        this.skill = def;
    }

    /** 見た目を変える(STYLE_*)。 */
    public void setStyle(int style) {
        entityData.set(STYLE, style);
    }

    public int style() {
        return entityData.get(STYLE);
    }

    /** 色を変える(スキルの弾)。 */
    public void setColor(int rgb) {
        entityData.set(COLOR, rgb);
    }

    public HitGrade grade() {
        return grade;
    }

    public float damage() {
        return damage;
    }

    /** 弓で撃った矢か(矢の形で描く)。 */
    public boolean arrow() {
        return entityData.get(ARROW) || entityData.get(COLOR) == ARROW_COLOR;
    }

    /** 色(クライアントの描画用。ARROW_COLOR の弾は矢の形で描く)。 */
    public int color() {
        return entityData.get(COLOR);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(COLOR, NEUTRAL_COLOR);
        builder.define(HEAVY, false);
        builder.define(ARROW, false);
        builder.define(STYLE, STYLE_NONE);
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 from = position();
        // 神託(レアスキル): 狙いに一番近い敵へ向け直す(追う間は落ちない)
        Vec3 steer = !level().isClientSide && getOwner() instanceof LivingEntity owner ? com.mmmo.skill.RareSkills.steer(this, owner) : null;
        if (steer != null) setDeltaMovement(steer);
        // 矢は落ちる(両側で同じに動かす)
        else if (arrow()) setDeltaMovement(getDeltaMovement().add(0, -ARROW_GRAVITY, 0));
        Vec3 delta = getDeltaMovement();
        Vec3 to = from.add(delta);
        if (!level().isClientSide) {
            int limit = homing >= 0 ? (life > 0 ? life * 3 : arrow() ? HOMING_ARROW_LIFE : LIFE * 3) : life > 0 ? life : arrow() ? ARROW_LIFE : LIFE;
            if (tickCount > limit) {
                discard();
                return;
            }
            HitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            boolean wall = hit.getType() != HitResult.Type.MISS;
            if (wall) to = hit.getLocation();
            // 貫く弾は、もう当てた相手を飛ばして、その先の相手を探す
            EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level(), this, from, to, getBoundingBox().expandTowards(delta).inflate(1.0),
                    e -> canHitEntity(e) && !(pierce && pierced.contains(e.getId())));
            if (entityHit != null) hit = entityHit;
            if (pierce && entityHit != null) {
                // 貫く: 当てて、そのまま進む(同じ tick の先に壁があれば、そこで消える)
                onHit(entityHit);
                setPos(to);
                if (wall) discard();
                return;
            }
            if (hit.getType() != HitResult.Type.MISS) {
                setPos(hit.getLocation());
                onHit(hit);
                return;
            }
        } else {
            trail(from, to);
        }
        setPos(to);
    }

    /** 尾の粒子(クライアント)。色付きの塵を、移動した線の上に並べる。 */
    private void trail(Vec3 from, Vec3 to) {
        // 撃った直後(1 tick)は色と見た目がまだ届いていないことがある(既定の薄青の塵が手元に出ていた。2026-11-24)
        if (tickCount < 2) return;
        int rgb = entityData.get(COLOR);
        if (style() != STYLE_NONE) {
            com.mmmo.client.ClientHooks.boltTrail(this, from, to);   // 燃え盛る火の玉・火の矢の尾(client/fx/Blaze)
            return;
        }
        if (arrow()) {
            // 弓の矢は尾もクリティカルの火花も無し(依頼者の指示 2026-11-16「弓のモヤみたいなエフェクト消して」)
            return;
        }
        Vector3f color = new Vector3f((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
        DustParticleOptions dust = new DustParticleOptions(color, entityData.get(HEAVY) ? 1.6F : 1.0F);
        for (int i = 0; i < TRAIL_STEPS; i++) {
            Vec3 p = from.lerp(to, i / (double) TRAIL_STEPS);
            level().addParticle(dust, p.x, p.y, p.z, 0, 0, 0);
        }
    }

    /** 撃った本人には当たらない。プレイヤーの弾は他のプレイヤーに当たらない(PvP なし)。敵の弾は敵に当たらない(素通り)。 */
    @Override
    protected boolean canHitEntity(Entity target) {
        if (!super.canHitEntity(target) || !(target instanceof LivingEntity)) return false;
        if (getOwner() instanceof Enemy && target instanceof Enemy) return false;
        if (com.mmmo.skill.puppet.Puppets.passes(getOwner(), target)) return false;   // 傀儡子の傀儡(味方)
        return !(getOwner() instanceof Player && target instanceof Player) || com.mmmo.arena.Arena.allows(getOwner(), target);
    }

    /** ヒットストップを掛けない弾にする(通常攻撃)。 */
    public void setNoHitStop() {
        noHitStop = true;
    }

    /** 当たる相手か(GameTest 用。判定は canHitEntity)。 */
    public boolean canHit(Entity target) {
        return canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (!(level() instanceof ServerLevel level) || !(result.getEntity() instanceof LivingEntity target)) return;
        Entity owner = getOwner();
        if (pierce && !pierced.add(target.getId())) return;
        // 連続で撃った弾が、直前の弾の無敵時間で消えないようにする
        target.invulnerableTime = 0;
        if (target.hurt(damageSources().mobProjectile(this, owner instanceof LivingEntity living ? living : null), damage)) {
            boolean crit = Crit.consume(target);
            float book = skill == null || com.mmmo.skill.RareSkills.EFFECT.equals(skill.effect()) && "burst_orb".equals(skill.spell()) || "explosive_arrow".equals(skill.spell()) || "leap_shot".equals(skill.spell()) ? -1 : com.mmmo.skill.fx.BookFx.angle(skill, -1);
            if (book >= 0 && owner != null) com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.MIX, target.position(), (float) Math.toDegrees(Math.atan2(owner.getX() - target.getX(), target.getZ() - owner.getZ())),
                    com.mmmo.skill.fx.BookFx.scaleOf(target), book, entityData.get(COLOR), crit || skill.ultimate(), owner);   // 見本帳の案(2026-12-23)
            HitFeel.play(level, owner, target, result.getLocation(), crit ? Crit.grade(grade) : grade, crit ? Crit.COLOR : entityData.get(COLOR), false, !noHitStop || crit);
            if (skill != null) com.mmmo.skill.SkillEffects.applyStatus(target, skill, owner instanceof LivingEntity living ? living : null);
            if (skill != null && book < 0 && !arrow() && level instanceof ServerLevel sl) com.mmmo.skill.fx.SkillFx.impact(sl, result.getLocation(), entityData.get(COLOR), skill.ultimate());   // スキルの弾の当たり
            if (skill != null && com.mmmo.skill.Tricks.EFFECT.equals(skill.effect()) && owner instanceof LivingEntity living) com.mmmo.skill.Tricks.onBoltHit(level, living, skill, target, result.getLocation());   // 爆裂矢
            if (onHit != null) onHit.accept(target);
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        // 爆裂(レアスキル): 敵か地面に当たると爆発する
        if (level() instanceof ServerLevel sl && skill != null && com.mmmo.skill.RareSkills.EFFECT.equals(skill.effect()) && "burst_orb".equals(skill.spell())
                && getOwner() instanceof LivingEntity owner && !isRemoved())
            com.mmmo.skill.RareSkills.burst(sl, owner, skill, result.getLocation());
        if (!level().isClientSide && onLand != null && result instanceof BlockHitResult block && result.getType() == HitResult.Type.BLOCK && !isRemoved()) onLand.accept(block, getDeltaMovement());
        // 貫く弾は、相手に当たっても消えない(壁では消える)
        if (!level().isClientSide && !(pierce && result.getType() == HitResult.Type.ENTITY)) discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", damage);
        tag.putString("Grade", grade.id());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        damage = tag.getFloat("Damage");
        grade = HitGrade.byId(tag.getString("Grade"));
        entityData.set(HEAVY, grade != HitGrade.LIGHT);
    }
}
