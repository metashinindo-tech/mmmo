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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 火口の竜(灰都アシュヴェルの火山の主。Lv58。依頼者の指示 2026-11-20: 依頼者の絵を写した赤い竜。名前・レベル・技・戦う場所は私の案で、依頼者が「次へ」で進めた)。
 * 形と動きは tools/dragon/gen_crater_dragon.py(全長 約 50 ブロック。描画 2.8 倍)。絵の 4 つの姿勢を全部使う:
 * 火口の岩の足場で座って待つ(sit)→ 人が近づくと立って翼を広げて吠える(wake)→ 這って戦う → 体力 7 割 5 分と 3 割で飛び立って空から攻め、着地して戻る。
 * 地上の技: 噛みつき(前の扇。パリィ可)/ 翼の爪の叩きつけ(左前の円)/ 尾の薙ぎ(後ろの広い扇。攻めの構え)/ 炎の息(長い直線。燃焼)/ 薙ぎ払いの息(広い扇)/
 * 翼の突風(立って前の扇を押し返し、火の粉の円が降る)/ 噴火(第二形態。足元から外へ 3 重の輪で溶岩の柱)/ 業火(第二形態の大技。溜めの構え。懐の中だけ安全)。
 * 空の技: 急降下(相手を貫く長い直線)/ 火の雨(相手の足元へ円が次々に降る)/ 着地の衝撃(真下の円。この後は隙)。離陸・目覚め・咆哮は自分では選ばない。
 * 弱点は頭の部位(1.3 倍)。崩れ・ダウン・業火と急降下と着地の後の隙は 2.0 倍。当たり判定は部位(頭・首・腰・尾・翼の前腕・後脚。胸は本体の箱)。
 * レイド(world/Raids。依頼者の決定 2026-11-20: 最大 12 人・基本 6 人・少人数でも挑める。今の 1 パーティーで戦う形も残す): レイドの間だけ、
 * 体力が人数で増え(攻撃は上げない)、部位破壊(尾 = 尾の薙ぎが消える・翼 = 空で出す技が 1 つに減る・頭 = 業火の安全な懐が広がる。壊れると崩れる)と、
 * 第三形態(体力 2 割から。足場の外側の輪が周期的に燃え上がる)が入る。業火は、足場の岩陰に隠れても避けられる(レイドでなくても同じ)。
 * 数値は私の判断の初期値。
 */
public class CraterDragon extends AltarBoss implements com.mmmo.mob.prop.Meteor.Owner {

    public static final String ID = "crater_dragon";
    public static final int COLOR = 0xF05A30;
    public static final double PHASE2 = 0.15;
    public static final float HEAD_MULT = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("inferno", "dive", "land");
    /** 飛び立つ体力の割合(上から順)、空で出す技の数、飛ぶ高さ(ブロック)、上下の速さ(ブロック/tick)。 */
    public static final float[] AIR_AT = {0.75F, 0.30F};
    public static final int AIR_MOVES = 3;
    public static final double FLY_H = 12.0, CLIMB = 0.6, DIVE_CLIMB = 1.6;
    /** 目覚める距離、人が居なくなってから消えるまでの tick と距離。 */
    public static final double WAKE_R = 30.0, LEAVE_R = 120.0;
    public static final int LEAVE_TICKS = 600;
    public static final double BITE_R = 17, BITE_HALF = 32, CLAW_FWD = 8.5, CLAW_SIDE = 5.5, CLAW_R = 5.5, TAIL_R = 30, TAIL_HALF = 75;
    public static final double BREATH_LEN = 42, BREATH_HALF = 3.5, FAN_R = 32, FAN_HALF = 55, GUST_R = 30, GUST_HALF = 50, EMBER_R = 3.0;
    public static final double RING_IN = 8, RING_STEP = 6, INFERNO_IN = 9, INFERNO_R = 36;
    public static final double DIVE_LEN = 56, DIVE_HALF = 4.0, RAIN_R = 3.5, RAIN_SPREAD = 9.0, LAND_R = 14, TAKEOFF_R = 12;
    public static final int BREATH_STEP = 5, BURN_TICKS = 60, EMBERS = 6, EMBER_FALL = 14, RINGS = 3, RING_DELAY = 6, RING_GAP = 9, RAIN_N = 8, RAIN_DELAY = 6, RAIN_STEP = 4;
    public static final int STATE_GROUND = 0, STATE_DORMANT = 1, STATE_AIR = 2;
    /** レイド: 体力の倍率(6 人まで)と 7 人から 1 人ごとの上乗せ、部位が壊れる傷(最大体力の割合。尾・翼・頭)、翼が壊れた後の空の技の数、頭が壊れた後の業火の懐。 */
    public static final float BREAK_TAIL = 0.07F, BREAK_WING = 0.09F, BREAK_HEAD = 0.07F;
    public static final int AIR_MOVES_BROKEN = 1, BROKEN_TAIL = 1, BROKEN_WING = 2, BROKEN_HEAD = 4;
    public static final double INFERNO_IN_BROKEN = 15;
    /** 第三形態(レイド): 入る体力の割合、外側の輪が燃える間隔と知らせの長さ(tick)、輪の内側の半径(棲む所から)。 */
    public static final float PHASE3_HP = 0.2F;
    public static final int RIM_EVERY = 90, RIM_WARN = 40;
    public static final double RIM_IN = 24, RIM_OUT = 47;
    private static final EntityDataAccessor<Integer> BROKEN = SynchedEntityData.defineId(CraterDragon.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(CraterDragon.class, EntityDataSerializers.INT);
    private static final ResourceLocation AIR_ID = Mmmo.id("crater_dragon_air");

    /** 飛び立った地面の高さ、今めざす高さと上下の速さ、空で出せる技の残り、次に飛び立つ割合の番号、飛び立ちの予約、人を見ていない tick。 */
    private double groundY, targetY, climb = CLIMB;
    private int airLeft, airStage, alone;
    private boolean airQueued;
    private Vec3 diveDir = Vec3.ZERO;
    /** 棲む所(火口の足場の真ん中)と、そこから離れられる距離(ブロック)。null = 縛らない(卵・コマンドで出した時)。 */
    @javax.annotation.Nullable
    private Vec3 home;
    private double leash;
    /** レイドの人数(0 = レイドでない)、部位ごとに受けた傷(尾・翼・頭)、外側の輪の時計(知らせてから燃えるまで)。 */
    private final float[] partDamage = new float[3];
    private int rimTimer;
    @javax.annotation.Nullable
    private Area rimArea;
    private final Move rimMove = Move.of("rim_fire").grade(HitGrade.HEAVY).unparryable();

    public CraterDragon(EntityType<? extends CraterDragon> type, Level level) {
        super(type, level);
        initParts();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, STATE_GROUND);
        builder.define(BROKEN, 0);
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
        return airborne() ? 0.0 : 9.0;
    }

    @Override
    public double preferredMax() {
        return airborne() ? 200.0 : 18.0;
    }

    /** 技の範囲はブロックで決めてある(体の箱の大きさで広げない)。 */
    @Override
    public double sizeScale() {
        return 1.0;
    }

    @Override
    public double fxScale() {
        return 2.5;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("crater_dragon_rage");
    }

    @Override
    protected void onPhase2Roar() {
        fire(MobFx.Kind.FIRE_BLAST, position(), 0F, 7.0);
    }

    /** 炎のエフェクト(2026-11-25。向き yaw を使う物・長さを入れる物は、ここから直に送る)。size は体の大きさで広げる(赤いエリアと揃える)。 */
    private void fire(MobFx.Kind kind, Vec3 at, float yaw, double size) {
        if (level() instanceof ServerLevel sl) MobFx.play(sl, kind, at, yaw, size * fxScale() * sizeScale(), COLOR);
    }

    // ---- 状態(地上・座って待つ・空)

    public int state() {
        return entityData.get(STATE);
    }

    public boolean dormant() {
        return state() == STATE_DORMANT;
    }

    public boolean airborne() {
        return state() == STATE_AIR;
    }

    /** 座って待つ姿にする(火口の出現 world/CraterLair から)。 */
    public void setDormant(boolean on) {
        entityData.set(STATE, on ? STATE_DORMANT : STATE_GROUND);
    }

    // ---- レイド

    public boolean broken(int bit) {
        return (entityData.get(BROKEN) & bit) != 0;
    }

    public boolean phase3() {
        return raid() && getHealth() < getMaxHealth() * PHASE3_HP;
    }

    /** 部位の名前 → 壊せる部位の番号(0 = 尾、1 = 翼、2 = 頭。壊せない部位は −1)。 */
    public static int breakGroup(@javax.annotation.Nullable String part) {
        if (part == null) return -1;
        if (part.startsWith("tail")) return 0;
        if (part.startsWith("arm")) return 1;
        return part.equals("head") ? 2 : -1;
    }

    /** レイドの部位破壊: 部位に入った傷を数え、最大体力の決まった割合で壊す(壊れると崩れて大きな隙)。 */
    private void countPart(String part, float lost) {
        int g = breakGroup(part);
        int bit = g < 0 ? 0 : new int[] {BROKEN_TAIL, BROKEN_WING, BROKEN_HEAD}[g];
        if (g < 0 || broken(bit) || lost <= 0) return;
        partDamage[g] += lost;
        float need = getMaxHealth() * new float[] {BREAK_TAIL, BREAK_WING, BREAK_HEAD}[g];
        if (partDamage[g] < need) return;
        entityData.set(BROKEN, entityData.get(BROKEN) | bit);
        if (airborne()) touchDown();      // 空で壊されたら落ちる
        breakStance(null);
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 4, 0), 8.0, COLOR);
        Moves.sound(this, SoundEvents.GENERIC_EXPLODE.value(), 2F, 1.3F);
        com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.break." + new String[] {"tail", "wing", "head"}[g]));
    }

    /** 業火から守られているか: 竜の胸から相手の頭までの間に岩がある(足場の岩陰)。 */
    public boolean sheltered(LivingEntity e) {
        Vec3 from = position().add(0, 4.0, 0), to = e.getEyePosition();
        return level().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() == net.minecraft.world.phys.HitResult.Type.BLOCK;
    }

    /** 第三形態の、足場の外側の輪(棲む所があればそこ、無ければ今の足元から)。知らせを出してから RIM_WARN tick で燃え上がる。 */
    private void tickRim() {
        if (!phase3() || airborne() || dormant()) {
            rimArea = null;
            rimTimer = 0;
            return;
        }
        rimTimer++;
        if (rimArea == null && rimTimer >= RIM_EVERY - RIM_WARN) {
            Vec3 c = home != null ? new Vec3(home.x, getY(), home.z) : position();
            rimArea = Area.ring(c, RIM_IN, RIM_OUT);
            com.mmmo.mob.fx.Telegraphs.show(this, rimArea, RIM_WARN);
        }
        if (rimArea != null && rimTimer >= RIM_EVERY) {
            for (LivingEntity e : Moves.foesIn(this, rimArea)) {
                e.invulnerableTime = 0;
                burn(rimMove, e, 0.8F, Vec3.ZERO, 0.3, BURN_TICKS);
            }
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12, r = (RIM_IN + RIM_OUT) / 2;
                fire(MobFx.Kind.FIRE_ERUPT, new Vec3(rimArea.x() + Math.cos(a) * r, rimArea.y(), rimArea.z() + Math.sin(a) * r), 0F, 3.0);
            }
            Moves.sound(this, SoundEvents.GENERIC_EXPLODE.value(), 2F, 0.7F);
            rimArea = null;
            rimTimer = 0;
        }
    }

    /** 棲む所を決める(world/CraterLair から)。地上でも空でも、ここから leash より外へは出ない(足場の外は溶岩の堀)。 */
    public void setHome(Vec3 at, double leash) {
        this.home = at;
        this.leash = leash;
    }

    /** 棲む所からの水平の距離(棲む所が無ければ 0)。 */
    private double fromHome(double x, double z) {
        return home == null ? 0.0 : Math.hypot(x - home.x, z - home.z);
    }

    /** 目覚める: 立って翼を広げて吠える。 */
    public void wake() {
        if (!dormant()) return;
        entityData.set(STATE, STATE_GROUND);
        if (moveGoal != null) moveGoal.force("wake");
    }

    /** 体力の割合 hp で、番号 stage の次に飛び立つべきか(純関数)。 */
    public static boolean shouldTakeOff(float hp, int stage) {
        return stage < AIR_AT.length && hp < AIR_AT[stage];
    }

    private void liftOff() {
        entityData.set(STATE, STATE_AIR);
        groundY = getY();
        targetY = groundY + FLY_H;
        climb = CLIMB;
        airLeft = raid() && broken(BROKEN_WING) ? AIR_MOVES_BROKEN : AIR_MOVES;
        setNoGravity(true);
        getNavigation().stop();
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(AIR_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private void touchDown() {
        entityData.set(STATE, STATE_GROUND);
        setNoGravity(false);
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(AIR_ID);
        setPos(getX(), groundY, getZ());
        fallDistance = 0;
    }

    /** テスト用: 飛び立つ・着地する・真下の地面の点。 */
    public double fromHomeForTest() {
        return fromHome(getX(), getZ());
    }

    public void takeOffForTest() {
        liftOff();
    }

    public void touchDownForTest() {
        touchDown();
    }

    public Vec3 groundPoint() {
        return ground();
    }

    /** 真下の地面の点(空の技の範囲はここに出す)。 */
    private Vec3 ground() {
        return airborne() ? new Vec3(getX(), groundY, getZ()) : position();
    }

    @Override
    protected Vec3 feet() {
        return ground();
    }

    @Override
    public boolean canAct() {
        return super.canAct() && !dormant();
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || dormant();
    }

    @Override
    public String loopOverride() {
        return dormant() ? "sit" : airborne() ? "hover" : null;
    }

    @Override
    public String partAnim() {
        String a = super.partAnim();
        if (a.equals("idle") || a.equals("walk")) return dormant() ? "sit" : airborne() ? "hover" : a;
        return a;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(40.0, 30.0, 40.0);
    }

    /** 空に居る間は第二形態の咆哮を待つ(着地してから入る)。 */
    @Override
    public void enterPhase2() {
        if (airborne()) return;
        super.enterPhase2();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        String part = hitPartId();
        if (raid() && broken(BROKEN_TAIL) && part != null && CUT_TAIL.contains(part)) return false;      // 切れた尾の先には当たらない
        float before = getHealth();
        boolean hit = super.hurt(source, amount);
        if (level().isClientSide || !hit) return hit;
        if (dormant() && source.getEntity() instanceof Player) wake();
        float lost = Math.max(0F, before - getHealth());
        if (raid() && source.getEntity() instanceof net.minecraft.server.level.ServerPlayer) countPart(part, lost);
        return hit;
    }

    /** 尾を切った後、当たりの無くなる部位(尾の先の 3 つ)。 */
    public static final Set<String> CUT_TAIL = Set.of("tail4", "tail5", "tail6");

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive()) return;
        if (dormant()) {
            setDeltaMovement(Vec3.ZERO);
            for (Player p : level().players())
                if (p.isAlive() && !p.isSpectator() && !p.isCreative() && p.distanceToSqr(this) < WAKE_R * WAKE_R) {
                    wake();
                    setTarget(p);
                    break;
                }
            return;
        }
        // 人が居なくなったら消える(火口の出現が、座った姿で出し直す)
        alone = level().getNearestPlayer(this, LEAVE_R) == null ? alone + 1 : 0;
        if (alone > LEAVE_TICKS && !summoned() && level() instanceof ServerLevel) {
            discard();
            return;
        }
        tickRim();
        tickRaidSea();
        if (airborne()) {
            double dy = Mth.clamp(targetY - getY(), -climb, climb);
            Vec3 v = getDeltaMovement();
            setDeltaMovement(moveVec() == Vec3.ZERO ? 0 : v.x, 0, moveVec() == Vec3.ZERO ? 0 : v.z);
            if (Math.abs(dy) > 1e-3) setPos(getX(), getY() + dy, getZ());
            fallDistance = 0;
            LivingEntity t = getTarget();
            if (t != null && (moveGoal == null || moveGoal.current() == null)) face(Moves.flat(position(), t.position()));
            return;
        }
        if (home != null && fromHome(getX(), getZ()) > leash) {
            // 足場の縁: それより外へは追わない(真ん中へ押し戻す)
            Vec3 back = Moves.flat(position(), home).scale(0.25);
            setDeltaMovement(back.x, getDeltaMovement().y, back.z);
            getNavigation().stop();
        }
        if (!airQueued && shouldTakeOff(getHealth() / getMaxHealth(), airStage)) {
            airQueued = true;
            airStage++;
        }
        if (airQueued && canAct() && onGround() && moveGoal != null && moveGoal.current() == null && moveGoal.force("takeoff")) airQueued = false;
    }

    private void face(Vec3 dir) {
        if (dir.lengthSqr() < 1e-6) return;
        float yaw = Area.yawOf(dir);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        return "head".equals(hitPartId()) ? HEAD_MULT : 1F;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        setNoGravity(false);      // 空で倒れたら落ちる
        if (level() instanceof ServerLevel sl && !summoned() && com.mmmo.world.ModDimensions.isWorld(sl)) com.mmmo.world.CraterLair.onDefeated(sl);   // レイドの場の竜は火口の竜と別
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Dormant", dormant());
        tag.putInt("AirStage", airStage);
        tag.putInt("Broken", entityData.get(BROKEN));
        if (home != null) {
            tag.putDouble("HomeX", home.x);
            tag.putDouble("HomeY", home.y);
            tag.putDouble("HomeZ", home.z);
            tag.putDouble("Leash", leash);
        }
        // 隕石の岩(読み込み直した時に片付ける)
        net.minecraft.nbt.ListTag rl = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < rocks.size(); i++) {
            CompoundTag r = new CompoundTag();
            r.putLong("Pos", rocks.get(i).asLong());
            r.put("Was", net.minecraft.nbt.NbtUtils.writeBlockState(rockWas.get(i)));
            rl.add(r);
        }
        if (!rl.isEmpty()) tag.put("Rocks", rl);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(STATE, tag.getBoolean("Dormant") ? STATE_DORMANT : STATE_GROUND);   // 空に居た時は地上から(落ちても傷は受けない)
        airStage = tag.getInt("AirStage");
        entityData.set(BROKEN, tag.getInt("Broken"));
        if (tag.contains("Leash")) setHome(new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ")), tag.getDouble("Leash"));
        setNoGravity(false);
        rocks.clear();
        rockWas.clear();
        if (tag.contains("Rocks")) {
            var lookup = level().holderLookup(net.minecraft.core.registries.Registries.BLOCK);
            for (net.minecraft.nbt.Tag x : tag.getList("Rocks", 10)) {
                CompoundTag r = (CompoundTag) x;
                rocks.add(net.minecraft.core.BlockPos.of(r.getLong("Pos")));
                rockWas.add(net.minecraft.nbt.NbtUtils.readBlockState(lookup, r.getCompound("Was")));
            }
            rocksUntil = 1;   // 次の tick で片付ける
        }
    }

    // ---- レイドの大技(依頼者の決定 2026-11-25。手本はモンスターハンター:ワールドのベヒーモスのコメットとエクリプスメテオ)
    /**
     * 天墜の隕石: 周りの全員の足元に印が付き、METEOR_WINDUP の後に一人ずつの所へ隕石が落ちる(固まると傷が重なる)。落ちた隕石は岩になって残る。
     * 滅尽の炎海: 隕石が落ちて SEA_DELAY の後、竜が溜めて広場の全部を焼く。岩陰(竜の胸から頭までの間に岩)に居ない人は最大体力の SEA_HP を失う(ほぼ死ぬ)。
     * 炎海の後、岩は崩れて消える(世界は元に戻す。保存にも記録して、読み込み直した時に片付ける)。数値は私の判断。
     */
    public static final int METEOR_WINDUP = 60, METEOR_COOLDOWN = 1600, SEA_DELAY = 240, ROCK_LIFE = 900, CRUMBLE_DELAY = 40;
    public static final double METEOR_R = 3.0, METEOR_REACH = 48, SEA_R = 56, SEA_FX_R = 44;
    public static final float METEOR_ATK = 1.6F, SEA_HP = 0.9F, METEOR_HP = 0.75F;
    /** 置いた岩のブロック(元の状態を覚えて戻す)。 */
    private final List<net.minecraft.core.BlockPos> rocks = new ArrayList<>();
    private final List<net.minecraft.world.level.block.state.BlockState> rockWas = new ArrayList<>();
    private final List<Vec3> meteorAt = new ArrayList<>();
    private long seaAt, rocksUntil;

    // ---- 大隕石(依頼者の指示 2026-11-26: 依頼者の MOD「Modular Staves」のレーヴァテインのメテオをそのまま使う。威力は調節)
    /**
     * 大隕石(動き raid_great_meteor。溜め GREAT_WINDUP): 狙っている相手の足元に半径 Meteor.RADIUS の印が出て、溜めの終わりに合わせて
     * 大隕石(mob/prop/Meteor。GREAT_DROP 上から)が落ちる。傷 = 攻撃力 × GREAT_ATK ×(真ん中 1 〜 端 0.5。元と同じ減り方)と燃焼、外への吹き飛ばし(元と同じ 1.4・上 0.9)。
     * 印の外へ出て避ける。出る条件(レイドの地上。岩と炎海の間は出さない)・溜め・倍率(業火と同じ)・間は私の判断。
     */
    public static final int GREAT_WINDUP = 100, GREAT_COOLDOWN = 1400;
    public static final float GREAT_ATK = 2.4F;
    public static final double GREAT_DROP = 90, GREAT_REACH = 60, GREAT_FX_R = 8;
    private Move greatMove;

    /** 大隕石を出す(着弾点の真上)。 */
    public com.mmmo.mob.prop.Meteor dropMeteor(ServerLevel sl, Vec3 at) {
        com.mmmo.mob.prop.Meteor me = com.mmmo.core.registry.ModEntityTypes.METEOR.get().create(sl);
        if (me == null) return null;
        me.setup(at, this, GREAT_DROP);
        if (!sl.addFreshEntity(me)) return null;
        sl.playSound(null, at.x, at.y, at.z, SoundEvents.FIRECHARGE_USE, net.minecraft.sounds.SoundSource.HOSTILE, 4.0F, 0.4F);
        return me;
    }

    @Override
    public void onMeteorImpact(com.mmmo.mob.prop.Meteor meteor, ServerLevel sl, Vec3 at) {
        if (!isAlive() || greatMove == null) return;
        for (LivingEntity e : Moves.foes(this, at, com.mmmo.mob.prop.Meteor.RADIUS)) {
            double dist = e.position().distanceTo(at);
            if (dist > com.mmmo.mob.prop.Meteor.RADIUS) continue;
            e.invulnerableTime = 0;
            burn(greatMove, e, GREAT_ATK * greatFalloff(dist), Moves.flat(at, e.position()).scale(1.4), 0.9, BURN_TICKS * 2);
        }
        MobFx.play(sl, MobFx.Kind.FIRE_BLAST, at, 0F, GREAT_FX_R, COLOR);   // 元の専用の閃光・輪・揺れ(Vfx.impact)の代わり
    }

    /** 着弾点からの距離での傷の減り(元と同じ: 真ん中 1 → 端 0.5)。 */
    public static float greatFalloff(double dist) {
        return (float) (1.0 - 0.5 * Math.min(1.0, dist / com.mmmo.mob.prop.Meteor.RADIUS));
    }

    @Override
    public boolean meteorHits(LivingEntity e) {
        return Moves.foe(this, e);
    }

    @Override
    protected List<Move> raidMoves() {
        List<Move> out = new ArrayList<>(super.raidMoves());
        Move meteor = Move.of("raid_meteor").range(0, METEOR_REACH).cooldown(METEOR_COOLDOWN).weight(4).timing(METEOR_WINDUP, 4, 30).grade(HitGrade.HEAVY).unparryable()
                .noAim().sign(COLOR)
                .when((m, t) -> self(m).raid() && onLand(m) && self(m).rocks.isEmpty() && self(m).seaAt == 0 && m.getHealth() < m.getMaxHealth() * METEOR_HP);
        meteor.onStart((m, t) -> {
            CraterDragon d = self(m);
            d.meteorAt.clear();
            for (LivingEntity e : Moves.foes(m, m.position(), METEOR_REACH)) {
                Vec3 at = new Vec3(e.getX(), e.getY(), e.getZ());
                d.meteorAt.add(at);
                d.show(Area.circle(at, METEOR_R), d.windup(meteor));
                if (m.level() instanceof ServerLevel sl)   // 空から火の玉が降ってくる(着くのは当たりの時刻)
                    com.mmmo.skill.fx.SkillFx.send(sl, com.mmmo.skill.fx.SkillFx.Kind.METEOR, at, 0F, (float) METEOR_R, d.windup(meteor), COLOR, true);
            }
            com.mmmo.world.Raids.announce(d, net.minecraft.network.chat.Component.translatable("mmmo.raid.meteor"));
            d.fire(MobFx.Kind.FIRE_GATHER, m.position(), d.windup(meteor), 4.5);
            com.mmmo.mob.Roars.play(m, 3F);
        }).onFire((m, t) -> {
            CraterDragon d = self(m);
            for (Vec3 at : d.meteorAt) {
                Area a = Area.circle(at, METEOR_R);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    d.burn(meteor, e, METEOR_ATK, Moves.flat(at, e.position()).scale(1.2), 0.5, BURN_TICKS);
                }
                if (m.level() instanceof ServerLevel sl) {
                    MobFx.play(sl, MobFx.Kind.FIRE_BLAST, at, 0F, METEOR_R * 1.5, COLOR);
                    d.placeRock(sl, at);
                }
            }
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 3F, 0.5F);
            if (!d.rocks.isEmpty()) {
                d.seaAt = m.level().getGameTime() + SEA_DELAY;
                d.rocksUntil = m.level().getGameTime() + ROCK_LIFE;
                com.mmmo.world.Raids.announce(d, net.minecraft.network.chat.Component.translatable("mmmo.raid.sea_warn"));
            }
        });
        out.add(meteor);
        Move great = Move.of("raid_great_meteor").range(0, GREAT_REACH).cooldown(GREAT_COOLDOWN).weight(3).timing(GREAT_WINDUP, 4, 30).grade(HitGrade.ULTIMATE).unparryable()
                .noAim().sign(COLOR)
                .when((m, t) -> self(m).raid() && onLand(m) && self(m).rocks.isEmpty() && self(m).seaAt == 0);
        great.onStart((m, t) -> {
            CraterDragon d = self(m);
            if (t == null || !(m.level() instanceof ServerLevel sl)) return;
            Vec3 at = t.position();
            int w = d.windup(great);
            d.show(Area.circle(at, com.mmmo.mob.prop.Meteor.RADIUS), w);
            // 溜めの終わり(赤が満ちる時)に着くように、落ちる時間の分だけ前に出す。出す前に技が止んでいたら出さない
            int fall = com.mmmo.mob.prop.Meteor.fallTicks(com.mmmo.mob.prop.Meteor.startY(sl, at, GREAT_DROP) - at.y);
            com.mmmo.core.Scheduler.later(sl, Math.max(0, w - fall), () -> {
                if (d.isAlive() && d.moveGoal != null && d.moveGoal.current() == great) d.dropMeteor(sl, at);
            });
            com.mmmo.world.Raids.announce(d, net.minecraft.network.chat.Component.translatable("mmmo.raid.great_meteor"));
            d.fire(MobFx.Kind.FIRE_GATHER, m.position(), w, 4.5);
            com.mmmo.mob.Roars.play(m, 3F);
        });
        greatMove = great;
        out.add(great);
        // 滅尽の炎海(隕石の後に force で出す)
        Move sea = Move.of("raid_flame_sea").range(0, 200).cooldown(0).weight(1).timing(50, 8, 44).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE)
                .sign(COLOR).noAim().anim("inferno").when((m, t) -> false);
        sea.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), SEA_R), self(m).windup(sea));
            com.mmmo.world.Raids.announce(self(m), net.minecraft.network.chat.Component.translatable("mmmo.raid.sea"));
            self(m).fire(MobFx.Kind.FIRE_GATHER, m.position(), self(m).windup(sea), 5.5);
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 3F, 0.3F);
        }).onFire((m, t) -> {
            CraterDragon d = self(m);
            for (LivingEntity e : Moves.foes(m, m.position(), SEA_R)) {
                if (d.sheltered(e)) continue;
                e.invulnerableTime = 0;
                e.hurt(m.damageSources().indirectMagic(m, m), e.getMaxHealth() * SEA_HP);
                if (e.isAlive()) e.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModEffects.BURN, BURN_TICKS * 2, 0));
            }
            if (m.level() instanceof ServerLevel sl) MobFx.play(sl, MobFx.Kind.FLAME_SEA, m.position(), 0F, SEA_FX_R, COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 4F, 0.4F);
            d.seaAt = 0;
            if (m.level() instanceof ServerLevel csl) com.mmmo.core.Scheduler.later(csl, CRUMBLE_DELAY, () -> {
                if (!d.isRemoved()) d.clearRocks(true);
            });
        });
        out.add(sea);
        return out;
    }

    /** 隕石の岩: 着いた所に 4 段の岩の塊を置く(空気・草などの置き換えられる所だけ)。中に居る人は外へ押し出す。 */
    public void placeRock(ServerLevel sl, Vec3 at) {
        int gx = Mth.floor(at.x), gz = Mth.floor(at.z);
        // 地面: 印の高さ(相手の足元)から下へ、最初の固い所の上
        int gy = Mth.floor(at.y + 0.5);
        for (int k = 0; k < 8; k++) {
            var below = sl.getBlockState(new net.minecraft.core.BlockPos(gx, gy - 1, gz));
            if (!below.isAir() && !below.canBeReplaced()) break;
            gy--;
        }
        int[][] shape = {{0, 0, 0}, {0, 1, 0}, {0, 2, 0}, {0, 3, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {1, 1, 0}, {-1, 1, 0}, {0, 1, 1}, {0, 1, -1},
                {1, 2, 0}, {0, 2, -1}, {1, 0, 1}, {-1, 0, -1}, {1, 0, -1}, {-1, 0, 1}};
        AABB box = new AABB(gx - 1, gy, gz - 1, gx + 2, gy + 4, gz + 2);
        for (int[] s : shape) {
            net.minecraft.core.BlockPos bp = new net.minecraft.core.BlockPos(gx + s[0], gy + s[1], gz + s[2]);
            var was = sl.getBlockState(bp);
            if (!was.isAir() && !was.canBeReplaced()) continue;
            var put = s[1] == 3 || (s[1] == 2 && s[2] == -1) ? net.minecraft.world.level.block.Blocks.MAGMA_BLOCK.defaultBlockState()
                    : net.minecraft.world.level.block.Blocks.BLACKSTONE.defaultBlockState();
            rocks.add(bp);
            rockWas.add(was);
            sl.setBlock(bp, put, 3);
        }
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e != this)) {
            Vec3 out = Moves.flat(new Vec3(gx + 0.5, 0, gz + 0.5), e.position());
            if (out.lengthSqr() < 1e-6) out = new Vec3(1, 0, 0);
            out = out.normalize().scale(2.6);
            e.teleportTo(gx + 0.5 + out.x, gy + 0.1, gz + 0.5 + out.z);
        }
    }

    /** 岩を崩して元に戻す(fx = 崩れる粒を出す)。 */
    public void clearRocks(boolean fx) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int i = rocks.size() - 1; i >= 0; i--) {
            net.minecraft.core.BlockPos bp = rocks.get(i);
            if (fx && i % 3 == 0) sl.levelEvent(2001, bp, net.minecraft.world.level.block.Block.getId(sl.getBlockState(bp)));
            var now = sl.getBlockState(bp);
            if (now.is(net.minecraft.world.level.block.Blocks.BLACKSTONE) || now.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)) sl.setBlock(bp, rockWas.get(i), 3);
        }
        rocks.clear();
        rockWas.clear();
    }

    /** テスト用: 置いた岩の数・炎海の時刻。 */
    public int rockCount() {
        return rocks.size();
    }

    /** テスト用: 置いた岩の場所。 */
    public List<net.minecraft.core.BlockPos> rockBlocks() {
        return List.copyOf(rocks);
    }

    public long seaAt() {
        return seaAt;
    }

    /** 炎海を待つ・岩の片付け(aiStep から)。 */
    private void tickRaidSea() {
        long now = level().getGameTime();
        if (seaAt > 0 && now >= seaAt && onLand(this) && moveGoal != null && moveGoal.force("raid_flame_sea")) seaAt = -1;
        if (!rocks.isEmpty() && rocksUntil > 0 && now > rocksUntil && seaAt <= 0) clearRocks(true);
    }

    @Override
    public void remove(RemovalReason reason) {
        clearRocks(false);
        super.remove(reason);
    }

    private static CraterDragon self(MmmoMob m) {
        return (CraterDragon) m;
    }

    private static boolean onLand(MmmoMob m) {
        return self(m).state() == STATE_GROUND;
    }

    /** 炎の当たり: 打って、燃焼を付ける。 */
    private void burn(Move move, LivingEntity e, float mult, Vec3 push, double lift, int ticks) {
        if (ticks > 0) Moves.hit(this, move, e, Moves.atk(this, mult), push, lift, ModEffects.BURN, ticks);
        else Moves.hit(this, move, e, Moves.atk(this, mult), push, lift);
    }

    /** 範囲から炎が噴き上がる: 中の相手を打ち上げる。 */
    private void erupt(Move move, Area a, float mult) {
        for (LivingEntity e : Moves.foesIn(this, a)) {
            e.invulnerableTime = 0;
            burn(move, e, mult, Moves.flat(a.origin(), e.position()).scale(0.3), 0.5, BURN_TICKS);
        }
        fire(MobFx.Kind.FIRE_ERUPT, a.origin(), 0F, Math.max(2.0, a.a() * 0.6));
        Moves.sound(this, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.8F);
    }

    /** 相手の足元とその周りの点(地面の高さ y)。 */
    private List<Vec3> groundSpots(LivingEntity target, int count, double spread, double y) {
        List<Vec3> out = new ArrayList<>();
        for (LivingEntity e : Moves.foes(this, new Vec3(getX(), y, getZ()), 80)) if (out.size() < count) out.add(new Vec3(e.getX(), y, e.getZ()));
        Vec3 c = target != null ? new Vec3(target.getX(), y, target.getZ()) : new Vec3(getX(), y, getZ());
        if (out.isEmpty()) out.add(c);
        double a = getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; out.size() < count; i++) {
            double ang = a + i * 2.4, d = spread * (0.5 + 0.7 * getRandom().nextDouble());
            out.add(c.add(Math.cos(ang) * d, 0, Math.sin(ang) * d));
        }
        return out;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(40).weight(4).timing(16, 4, 16).grade(HitGrade.HEAVY).noAim().when((m, t) -> onLand(m));
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) self(m).burn(bite, e, 1.3F, Moves.facing(m).scale(0.4), 0.25, 0);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_STRONG, 1.6F, 0.4F);
                });
        Move claw = Move.of("claw").range(0, CLAW_FWD + CLAW_R).cooldown(60).weight(3).timing(18, 4, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> onLand(m));
        claw.onStart((m, t) -> {
            Vec3 f = Moves.facing(m), left = new Vec3(f.z, 0, -f.x);
            self(m).show(Area.circle(self(m).feet().add(f.scale(CLAW_FWD)).add(left.scale(CLAW_SIDE)), CLAW_R), self(m).windup(claw));
        }).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            for (LivingEntity e : Moves.foesIn(m, a)) self(m).burn(claw, e, 1.2F, Moves.flat(a.origin(), e.position()).scale(0.6), 0.35, 0);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), CLAW_R, COLOR);
            Moves.fx(m, MobFx.Kind.DUST, a.origin(), CLAW_R, COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.2F);
        });
        Move tail = Move.of("tail_sweep").range(0, TAIL_R).cooldown(110).weight(3).timing(22, 6, 22).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim()
                .when((m, t) -> onLand(m) && !(self(m).raid() && self(m).broken(BROKEN_TAIL)));
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) self(m).burn(tail, e, 1.2F, Moves.flat(m.position(), e.position()).scale(1.0), 0.3, 0);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position().subtract(Moves.facing(m).scale(TAIL_R * 0.5)), TAIL_R * 0.5, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 0.4F);
                });
        Move breath = Move.of("breath").range(8, BREATH_LEN).cooldown(160).weight(3).timing(28, 30, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim()
                .when((m, t) -> onLand(m));
        breath.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), BREATH_LEN, BREATH_HALF), self(m).windup(breath)))
                .active((m, t, k) -> {
                    if (k % BREATH_STEP != 0) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        e.invulnerableTime = 0;
                        self(m).burn(breath, e, 0.45F, Moves.facing(m).scale(0.15), 0.02, BURN_TICKS);
                    }
                    self(m).fire(MobFx.Kind.FLAME_BREATH, self(m).ahead(3.0 * m.sizeScale()), m.getYRot(), BREATH_LEN);
                    Moves.sound(m, SoundEvents.BLAZE_SHOOT, 1.5F, 0.5F);
                });
        Move fan = Move.of("sweep_breath").range(0, FAN_R).cooldown(200).weight(2).timing(26, 30, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim()
                .when((m, t) -> onLand(m));
        fan.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), FAN_R, FAN_HALF), self(m).windup(fan)))
                .active((m, t, k) -> {
                    if (k % BREATH_STEP != 0) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        e.invulnerableTime = 0;
                        self(m).burn(fan, e, 0.4F, Vec3.ZERO, 0.02, BURN_TICKS);
                    }
                    double sw = Math.toRadians(-FAN_HALF + 2 * FAN_HALF * k / 30.0);
                    Vec3 dir = Moves.facing(m).yRot((float) -sw);
                    self(m).fire(MobFx.Kind.FLAME_BREATH, m.position().add(dir.scale(3.0 * m.sizeScale())), Area.yawOf(dir), FAN_R);
                    Moves.sound(m, SoundEvents.BLAZE_SHOOT, 1.5F, 0.6F);
                });
        // 翼の突風: 後脚で立って翼を打ち下ろし、前の扇を押し返す。少し遅れて相手の周りへ火の粉が降る
        Move gust = Move.of("wing_gust").range(0, GUST_R).cooldown(180).weight(2).timing(24, 20, 20).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> onLand(m));
        gust.onStart((m, t) -> {
            CraterDragon d = self(m);
            d.show(Area.fan(d.feet(), m.getYRot(), GUST_R, GUST_HALF), d.windup(gust));
            for (Vec3 c : d.groundSpots(t, EMBERS, 8.0, m.getY())) d.show(Area.circle(c, EMBER_R), d.windup(gust) + EMBER_FALL);
        }).active((m, t, k) -> {
            CraterDragon d = self(m);
            if (k == 0) {
                for (LivingEntity e : Moves.foesIn(m, d.areas.get(0))) d.burn(gust, e, 0.4F, Moves.flat(m.position(), e.position()).scale(1.6), 0.35, 0);
                Moves.fx(m, MobFx.Kind.GUST, d.ahead(GUST_R * 0.5), GUST_R * 0.5, COLOR);
                Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 3F, 0.6F);
            }
            if (k == EMBER_FALL - 1) for (int i = 1; i < d.areas.size(); i++) d.erupt(gust, d.areas.get(i), 1.0F);
        });
        // 噴火(第二形態): 両の手首を叩きつけ、足元から外へ 3 重の輪で溶岩の柱が上がる
        Move eruption = Move.of("eruption").range(0, RING_IN + RINGS * RING_STEP).cooldown(200).weight(2).timing(26, 34, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> onLand(m) && phase2(m));
        eruption.onStart((m, t) -> {
            CraterDragon d = self(m);
            for (int i = 0; i < RINGS; i++)
                d.show(Area.ring(d.feet(), RING_IN + RING_STEP * i, RING_IN + RING_STEP * (i + 1)), d.windup(eruption) + RING_DELAY + RING_GAP * i);
        }).onFire((m, t) -> {
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), RING_IN, COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.6F);
        }).active((m, t, k) -> {
            CraterDragon d = self(m);
            for (int i = 0; i < d.areas.size(); i++) if (k == RING_DELAY + RING_GAP * i - 1) d.erupt(eruption, d.areas.get(i), 1.3F);
        });
        // 業火(第二形態の大技): 立って翼を広げて溜め、周りを焼き尽くす。懐(体のすぐ近く)だけが安全
        Move inferno = Move.of("inferno").range(0, INFERNO_R).cooldown(500).weight(2).timing(50, 8, 44).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> onLand(m) && phase2(m));
        inferno.onStart((m, t) -> {
            self(m).show(Area.ring(self(m).feet(), self(m).raid() && self(m).broken(BROKEN_HEAD) ? INFERNO_IN_BROKEN : INFERNO_IN, INFERNO_R), self(m).windup(inferno));
            self(m).fire(MobFx.Kind.FIRE_GATHER, m.position(), self(m).windup(inferno), 4.5);
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 3F, 0.4F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (!self(m).sheltered(e)) self(m).burn(inferno, e, 2.4F, Moves.flat(m.position(), e.position()).scale(1.0), 0.45, BURN_TICKS * 2);
            // 炎海の演出を、輪の内側(安全な所)には出さない(yaw = 内側の半径)
            double in = (self(m).raid() && self(m).broken(BROKEN_HEAD) ? INFERNO_IN_BROKEN : INFERNO_IN) * m.sizeScale();
            if (m.level() instanceof ServerLevel sl) MobFx.play(sl, MobFx.Kind.FLAME_SEA, m.position(), (float) in, INFERNO_R * m.sizeScale(), COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 3F, 0.5F);
        });
        // 離陸: 翼を打ち下ろして浮く(周りを押し返す)。体力が減った時に force で出す
        Move takeoff = Move.of("takeoff").cooldown(0).weight(1).timing(0, 24, 0).armor(1000F).noAim().when((m, t) -> false);
        takeoff.onFire((m, t) -> {
            self(m).liftOff();
            for (LivingEntity e : Moves.foes(m, m.position(), TAKEOFF_R)) {
                Vec3 v = Moves.flat(m.position(), e.position()).scale(1.2);
                e.push(v.x, 0.3, v.z);
                e.hurtMarked = true;
            }
            Moves.fx(m, MobFx.Kind.GUST, m.position(), TAKEOFF_R, COLOR);
            Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 3F, 0.5F);
        });
        // 急降下: 相手を貫く長い直線を低く飛び抜け、反対側で高さへ戻る
        Move dive = Move.of("dive").range(0, 200).cooldown(60).weight(3).timing(24, 30, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> self(m).airborne() && self(m).airLeft > 0);
        dive.onStart((m, t) -> {
            CraterDragon d = self(m);
            Vec3 dir = t != null ? Moves.flat(m.position(), t.position()) : Moves.facing(m);
            if (dir.lengthSqr() < 1e-6) dir = Moves.facing(m);
            d.diveDir = dir.normalize();
            d.face(d.diveDir);
            d.show(Area.line(d.ground(), Area.yawOf(d.diveDir), DIVE_LEN, DIVE_HALF), d.windup(dive));
            Moves.sound(m, SoundEvents.ENDER_DRAGON_GROWL, 3F, 0.7F);
        }).onFire((m, t) -> m.setMoveVec(self(m).diveDir))
                .active((m, t, k) -> {
                    CraterDragon d = self(m);
                    d.climb = DIVE_CLIMB;
                    d.targetY = d.groundY + (k < 20 ? 1.0 : FLY_H);
                    if (m.moveVec() == Vec3.ZERO) return;
                    d.face(m.moveVec());
                    double step = DIVE_LEN / 30.0;
                    if (d.home != null && d.fromHome(m.getX() + m.moveVec().x * step, m.getZ() + m.moveVec().z * step) > d.leash
                            && d.fromHome(m.getX() + m.moveVec().x * step, m.getZ() + m.moveVec().z * step) > d.fromHome(m.getX(), m.getZ())) {
                        m.setMoveVec(Vec3.ZERO);      // 足場の縁で止まる(溶岩の堀の上へ出ない)
                        return;
                    }
                    Moves.dash(m, m.moveVec(), step);
                    if (k % 3 == 0) Moves.fx(m, MobFx.Kind.GUST, d.ground(), DIVE_HALF, COLOR);
                    for (LivingEntity e : Moves.lane(m, d.areas, d.ground().add(m.moveVec().scale(3.0)), DIVE_HALF + 1.0))
                        if (m.markOnce("d" + e.getId())) d.burn(dive, e, 1.5F, m.moveVec().scale(1.2), 0.45, 0);
                    if (k >= 29) m.setMoveVec(Vec3.ZERO);
                }).onEnd((m, t) -> {
                    CraterDragon d = self(m);
                    m.setMoveVec(Vec3.ZERO);
                    d.climb = CLIMB;
                    d.targetY = d.groundY + FLY_H;
                    d.airLeft--;
                });
        // 火の雨: 滞空したまま火の玉を吐き、相手の足元とその周りへ円が次々に降る
        Move rain = Move.of("fire_rain").range(0, 200).cooldown(60).weight(3).timing(24, 40, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> self(m).airborne() && self(m).airLeft > 0);
        rain.onStart((m, t) -> {
            CraterDragon d = self(m);
            List<Vec3> at = d.groundSpots(t, RAIN_N, RAIN_SPREAD, d.groundY);
            for (int i = 0; i < at.size(); i++) d.show(Area.circle(at.get(i), RAIN_R), d.windup(rain) + RAIN_DELAY + RAIN_STEP * i);
        }).active((m, t, k) -> {
            CraterDragon d = self(m);
            for (int i = 0; i < d.areas.size(); i++) if (k == RAIN_DELAY + RAIN_STEP * i - 1) d.erupt(rain, d.areas.get(i), 1.2F);
            if (k % 8 == 0) Moves.sound(m, SoundEvents.BLAZE_SHOOT, 2F, 0.5F);
        }).onEnd((m, t) -> self(m).airLeft--);
        // 着地の衝撃: 真下の円へ降りてきて地面を揺らす。この後は隙
        Move land = Move.of("land").range(0, 200).cooldown(0).weight(10).timing(20, 8, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> self(m).airborne() && self(m).airLeft <= 0);
        land.onStart((m, t) -> {
            CraterDragon d = self(m);
            d.show(Area.circle(d.ground(), LAND_R), d.windup(land));
            d.targetY = d.groundY;
            d.climb = FLY_H / Math.max(1, d.windup(land) - 2);
        }).onFire((m, t) -> {
            CraterDragon d = self(m);
            Vec3 c = d.ground();
            d.touchDown();
            Moves.quake(m, land, c, LAND_R, Moves.atk(m, 1.6F), 1.2, 0.5, null, 0);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, c, LAND_R, COLOR);
            Moves.fx(m, MobFx.Kind.DUST, c, LAND_R, COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 2F, 0.5F);
        }).onEnd((m, t) -> {
            if (self(m).airborne()) self(m).touchDown();      // 技を止められても地上へ戻す
        });
        // 目覚め: 座った姿から立って翼を広げ、吠える(周りを押し返す)
        Move wake = Move.of("wake").cooldown(0).weight(1).timing(0, 50, 10).armor(1000F).noAim().when((m, t) -> false);
        wake.active((m, t, k) -> {
            if (k != 22) return;
            com.mmmo.mob.Roars.play(m, 3F);
            Moves.fx(m, MobFx.Kind.ROAR, m.position().add(0, 6, 0), ROAR_R * 2, COLOR);
            for (LivingEntity e : Moves.foes(m, m.position(), ROAR_R * 2)) {
                Vec3 v = Moves.flat(m.position(), e.position()).scale(1.2);
                e.push(v.x, 0.35, v.z);
                e.hurtMarked = true;
            }
        });
        return List.of(bite, claw, tail, breath, fan, gust, eruption, inferno, takeoff, dive, rain, land, wake, roarMove(COLOR));
    }
}
