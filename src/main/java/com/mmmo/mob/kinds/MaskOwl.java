package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 仮面の大梟(エルダ大森林・虚ろの森の夜の主。Lv18。依頼者の指示 2026-11-20)。捧げられた木彫りの仮面に宿った「見張る」願いの梟。宙に浮いて戦う。
 * 決まり「仮面の付け替え」: 顔の仮面は 5 枚(耳・目・牙・眠り・嘘)で、1 枚ずつ体力(最大体力の MASK_HP)を持つ。付けている間の傷は仮面が受ける(体は減らない)。
 * 仮面が割れると BARE_TICKS の間は素顔(空洞)になり、その間は体に傷が入る。その後、割れていない仮面へ付け替える。割れずに MASK_TIME 経つと付け替える
 * (外した仮面は後でまた使う)。5 枚とも割れると第二形態(空洞の虚ろの顔。仮面の決まり無し、牙・眠り・目の技を混ぜて戦う)。
 * 仮面ごとの効果:
 * - 耳(緑): 音で狩る。走る・跳ぶ・攻撃する人を狙う。音を出した人が居ないと見失い、首を回して探す(隙。弱点の倍率)。ホーと鳴く輪。
 * - 目(金): 前の扇(GAZE_R・GAZE_HALF)の中で動いた人に印を付け、目の光線で撃つ。
 * - 牙(赤): 速くなり、連続の爪と急降下。仮面の受ける傷が増える(FANG_TAKEN)。
 * - 眠り(紫): 鱗粉の輪で鈍くする。
 * - 嘘(白): 分身を CLONES 体出す(体力わずか・攻撃は弱い・影が無い。本物だけ影がある)。仮面を替えると消える。
 * 分身もこのクラス(CLONE の印。持ち主 owner)。数値は私の判断の初期値。
 */
public class MaskOwl extends AltarBoss {

    public static final String ID = "mask_owl";
    public static final int COLOR = 0xFFC45A;
    public static final double PHASE2 = 0.15;

    public enum Mask {
        EAR(0x68A056), EYE(0xD6AC48), FANG(0xA8342A), SLEEP(0x7854A4), LIE(0xE6E2D6);

        public final int color;

        Mask(int color) {
            this.color = color;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 仮面 1 枚の体力(最大体力に対する割合)・付けていられる長さ(tick)・割れた後の素顔の長さ(tick)・牙の仮面の受ける傷の倍率・探している間の倍率。 */
    public static final float MASK_HP = 0.1F, FANG_TAKEN = 1.3F, SEARCH_MULT = 1.5F, BARE_MULT = 1.5F;
    public static final int MASK_TIME = 400, BARE_TICKS = 80;
    /** 耳: 音を覚えている長さ(tick)・聞こえる距離。目: 見る扇の半径と半分の角度・動いたと見なす速さ。 */
    public static final int NOISE_MEMORY = 60;
    public static final double HEAR_R = 32, GAZE_R = 16, GAZE_HALF = 40, MOVE_SPEED = 0.06;
    /** 牙の速さの上乗せ。嘘の分身の数・体力・攻撃の倍率。 */
    public static final double FANG_SPEED = 0.3;
    public static final int CLONES = 2;
    /** 分身の体力は 200(4 の 50 倍: 依頼者の決定 2026-11-26)。 */
    public static final float CLONE_HP = 200F, CLONE_ATK = 0.3F;
    /**
     * 仮面の驚き(依頼者の選択 2026-11-26。数値は私の判断):
     * 耳 = 背後へ(ear_blink): 音を立てた人の背後へ消えて現れ、爪。動きと時刻は爪(talon)を借りる。BLINK_MIN より遠い時だけ。
     * 目 = 飛ぶ目: 仮面を付けると目が EYES 個、梟から EYE_DIST・高さ EYE_UP の所へ飛んで浮かぶ。目はそれぞれ EYE_EVERY ごとに、
     *   目から EYE_RANGE の中で動いた人(EYE_SCAN の間に WATCH_SLACK より動いた)へ、地面に線の予兆(EYE_WARN。レイドでは構えと同じ 6 割)を出してから光線。
     * 眠り = 鱗粉の雲: 鱗粉を撒いた所に雲が CLOUD_TICKS 残り、CLOUD_STEP ごとに中の人に眠気が溜まる。溜まると眠る(mob/status/Drowse)。
     */
    public static final double BLINK_MIN = 5, BLINK_GAP = 0.6, BLINK_R = 4.5, BLINK_HALF = 60;
    public static final int BLINK_COOLDOWN = 140;
    public static final float BLINK_ATK = 1.3F, EYE_ATK = 0.9F;
    public static final int EYES = 3, EYE_FLY = 10, EYE_EVERY = 60, EYE_WARN = 20, EYE_SCAN = 10, EYE_LIFE = 440;
    public static final double EYE_DIST = 9, EYE_UP = 4.5, EYE_RANGE = 16, EYE_OVER = 3, EYE_HALF = 0.9, EYE_FROM = 2.5 * BOSS_GROW;
    public static final int CLOUD_TICKS = 100, CLOUD_STEP = 20;
    /** 技の大きさ。 */
    public static final double TALON_R = 4.5, TALON_HALF = 45, WING_R = 6.0, WING_HALF = 85, GRAB_LEN = 10, GRAB_HALF = 1.2, GLIDE_LEN = 16, GLIDE_HALF = 1.4,
            RAIN_R = 2.2, RAIN_SPREAD = 4.5, HOOT_R = 7, BEAM_LEN = 18, BEAM_HALF = 0.8, POWDER_R = 7, CLAW_R = 4.0, CLAW_HALF = 50, DIVE_LEN = 12, DIVE_HALF = 1.4;
    public static final int RAIN_N = 5, RAIN_STEP = 4, RAIN_FALL = 10;

    private static final ResourceLocation FANG_ID = Mmmo.id("mask_owl_fang");
    private static final EntityDataAccessor<Integer> MASK = SynchedEntityData.defineId(MaskOwl.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CLONE = SynchedEntityData.defineId(MaskOwl.class, EntityDataSerializers.BOOLEAN);

    /** 仮面ごとの残りの体力(初めの tick で入れる。負なら割れた)。 */
    private final float[] maskHp = new float[Mask.values().length];
    private boolean masksReady;
    private long wornAt, bareUntil = -1;
    private int nextMask = -1;
    /** 付け替えを頼んだ時刻(-1 = 頼んでいない)。素顔のまま SWAP_WAIT 経っても付け替えの技が来なければ、その場で付ける。 */
    private long swapAskedAt = -1;
    public static final int SWAP_WAIT = 40;
    /** 耳: 人ごとの最後に音を出した時刻。目: 印を付けた人。 */
    private final Map<UUID, Long> noise = new HashMap<>();
    /** 目の仮面の飛ぶ目: 場所・次に狙う時刻・撃つ時刻(0 = 狙っていない)・予兆の線。動いたかを見る前の場所。 */
    private final List<Vec3> eyes = new ArrayList<>();
    private final long[] eyeNext = new long[EYES], eyeFire = new long[EYES];
    private final Area[] eyeArea = new Area[EYES];
    private final Map<UUID, Vec3> eyeSeen = new HashMap<>();
    private final List<Player> movers = new ArrayList<>();
    private final Move eyeRay = Move.of("eye_ray").grade(HitGrade.HEAVY).unparryable();
    /** 眠りの仮面の鱗粉の雲: 場所と消える時刻(0 = 無し)。 */
    private Vec3 cloudAt = Vec3.ZERO;
    private long cloudFrom, cloudUntil;
    @Nullable
    private UUID marked;
    private boolean lost;
    /** 嘘の分身(持ち主の側)と、分身の持ち主(分身の側)。 */
    private final List<UUID> clones = new ArrayList<>();
    @Nullable
    private UUID owner;
    private final List<Vec3> pending = new ArrayList<>();

    /** 狙いは音と目で決める(敵視は使わない: 2026-11-26)。 */
    @Override
    public boolean targetsByOwnRules() {
        return true;
    }

    public MaskOwl(EntityType<? extends MaskOwl> type, Level level) {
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
        return 6.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.WHITE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("mask_owl_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 3.0, 0), 5.0, 0xAAE6FF);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MASK, Mask.EAR.ordinal());
        builder.define(CLONE, false);
    }

    /** 今の仮面(null = 素顔・空洞)。 */
    @Nullable
    public Mask mask() {
        int i = entityData.get(MASK);
        return i >= 0 && i < Mask.values().length ? Mask.values()[i] : null;
    }

    public int maskIndex() {
        return entityData.get(MASK);
    }

    public boolean isClone() {
        return entityData.get(CLONE);
    }

    public boolean lost() {
        return lost;
    }

    public float maskHp(Mask m) {
        return maskHp[m.ordinal()];
    }

    public boolean maskBroken(Mask m) {
        return masksReady && maskHp[m.ordinal()] <= 0;
    }

    public boolean allBroken() {
        if (!masksReady) return false;
        for (float h : maskHp) if (h > 0) return false;
        return true;
    }

    private void initMasks() {
        if (masksReady) return;
        masksReady = true;
        for (int i = 0; i < maskHp.length; i++) maskHp[i] = getMaxHealth() * MASK_HP;
        wear(Mask.values()[getRandom().nextInt(Mask.values().length)]);
    }

    /** 仮面を付ける(付け替えの決まり・効果の付け外しを合わせる)。入る経路は wear、解く経路は wear(別の仮面) / bare。 */
    private void wear(@Nullable Mask m) {
        entityData.set(MASK, m == null ? -1 : m.ordinal());
        wornAt = level().getGameTime();
        lost = false;
        marked = null;
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            if (m == Mask.FANG) speed.addOrUpdateTransientModifier(new AttributeModifier(FANG_ID, FANG_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            else speed.removeModifier(FANG_ID);
        }
        dropClones();
        closeEyes();
        if (m == Mask.LIE) spawnClones();
        if (m == Mask.EYE && phase() == 1) openEyes();
        if (m != null) {
            Moves.fx(this, MobFx.Kind.BURST, position().add(0, 2.5 * BOSS_GROW, 0), 2.0, m.color);
            tell(Component.translatable("mmmo.mask_owl.wear", Component.translatable("mmmo.mask_owl.mask." + m.key()),
                    Component.translatable("mmmo.mask_owl.rule." + m.key())));
        }
    }

    /** 仮面を付ける(GameTest から呼ぶ)。 */
    public void wearForTest(Mask m) {
        initMasks();
        wear(m);
    }

    /** 次に付ける仮面(割れていない物から。今の仮面は避ける。他に無ければ今の仮面)。無ければ null。 */
    @Nullable
    private Mask pickNext(@Nullable Mask now) {
        List<Mask> ok = new ArrayList<>();
        for (Mask m : Mask.values()) if (maskHp[m.ordinal()] > 0 && m != now) ok.add(m);
        if (ok.isEmpty()) return now != null && maskHp[now.ordinal()] > 0 ? now : null;
        return ok.get(getRandom().nextInt(ok.size()));
    }

    /**
     * 素顔のまま付け替えが来ない時、その場で付ける。付けたら true(依頼者の報告 2026-11-27「梟のレイドの途中で帯が減らなくなった」:
     * 付け替えの技を頼んだ後に、配下の呼び出し・怒りの咆哮が同じ枠を上書きすると付け替えが来ず、素顔のまま帯(仮面の残り)が止まっていた)。
     */
    private boolean wearIfStuck(long now) {
        if (mask() != null || bareUntil >= 0 || swapAskedAt < 0 || now - swapAskedAt < SWAP_WAIT) return false;
        Mask n = nextMask >= 0 && maskHp[nextMask] > 0 ? Mask.values()[nextMask] : pickNext(null);
        nextMask = -1;
        swapAskedAt = -1;
        if (n == null) return false;
        wear(n);
        return true;
    }

    /** 付け替えを始める(付け替えの動きの後に替わる)。 */
    private void beginSwap() {
        Mask n = pickNext(mask());
        if (n == null) return;
        nextMask = n.ordinal();
        swapAskedAt = level().getGameTime();
        if (moveGoal != null) {
            moveGoal.interrupt();
            moveGoal.force("swap");
        }
    }

    /**
     * 見失っている間の付け替え: 付け替えの動き(技)は動けない間は出せないので、動き無しでその場で替える。
     * 前は、耳の仮面で誰も音を立てないと付け替えが始まらず、耳の仮面のまま何もしなくなった(2026-11-26)。
     */
    private void swapNow() {
        Mask n = pickNext(mask());
        if (n != null) wear(n);
    }

    /** 仮面が割れた: しばらく素顔(体に傷が入る)。5 枚とも割れたら第二形態。 */
    private void breakMask(Mask m) {
        maskHp[m.ordinal()] = 0;
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 2.5 * BOSS_GROW, 0), 3.0, m.color);
        Moves.sound(this, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 1.4F, 1.2F);
        tell(Component.translatable("mmmo.mask_owl.broken", Component.translatable("mmmo.mask_owl.mask." + m.key())));
        wear(null);
        if (allBroken()) {
            bareUntil = -1;
            enterPhase2();
            return;
        }
        bareUntil = level().getGameTime() + BARE_TICKS;
        breakStance(null);
    }

    /** 付けている仮面への傷(GameTest からも呼ぶ)。 */
    public void damageMask(float amount) {
        Mask m = mask();
        if (m == null || phase() != 1) return;
        maskHp[m.ordinal()] -= amount * (m == Mask.FANG ? FANG_TAKEN : 1F);
        Moves.sound(this, SoundEvents.WOOD_HIT, 1.0F, 0.9F);
        if (maskHp[m.ordinal()] <= 0) breakMask(m);
    }

    /** 仮面を付けている間は、傷は仮面が受ける(体は減らない)。 */
    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        if (!level().isClientSide && !isClone() && phase() == 1 && mask() != null && !isInvulnerableTo(source)) {
            if (source.getEntity() instanceof Player p) noise.put(p.getUUID(), level().getGameTime());
            damageMask(amount);
            return;
        }
        super.actuallyHurt(source, amount);
    }

    /** 第二形態は 5 枚とも割れた時だけ(体力では入らない)。 */
    @Override
    public void enterPhase2() {
        if (isClone() || !allBroken()) return;
        super.enterPhase2();
    }

    @Override
    protected float weakness(DamageSource source) {
        float w = super.weakness(source);
        if (lost) w *= SEARCH_MULT;
        if (phase() == 1 && mask() == null) w *= BARE_MULT;
        return w;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && isClone() && source.getEntity() instanceof Player) {
            // 分身は体力(CLONE_HP)が尽きると羽になって消える(前は一撃で消えた。体力を上げる: 依頼者の決定 2026-11-26)。倒れた時の処理(報酬など)は通さない
            float left = getHealth() - amount;
            if (left > 0F) {
                setHealth(left);
                Moves.sound(this, SoundEvents.PHANTOM_HURT, 1.0F, 1.2F);
                return true;
            }
            Moves.fx(this, MobFx.Kind.BURST, position().add(0, 2.0, 0), 2.0, Mask.LIE.color);
            Moves.sound(this, SoundEvents.PHANTOM_DEATH, 1.0F, 1.4F);
            discard();
            return true;
        }
        // 耳の仮面: 自分を殴った人は音を立てたものとして聞きつける(決まり「走る・跳ぶ・攻撃する人を狙う」。腕を振った印 p.swinging が
        // Epic Fight の攻撃で立つかは確かめていないので、当たった事でも数える: 2026-11-26)
        if (!level().isClientSide && source.getEntity() instanceof Player p) noise.put(p.getUUID(), level().getGameTime());
        return super.hurt(source, amount);
    }

    // ---- 耳と目

    private boolean noisy(Player p) {
        return p.isSprinting() || !p.onGround() || p.swinging;
    }

    /** 耳の背後へ: 消えて相手の背後に現れ、相手の方を向いて爪の予兆を出す(技 ear_blink の始め。GameTest からも呼ぶ)。 */
    public void blinkTo(LivingEntity t, int windup) {
        Vec3 from = position();
        Vec3 to = behind(t);
        Moves.fx(this, MobFx.Kind.BURST, from.add(0, EYE_FROM, 0), 2.0, Mask.EAR.color);
        Moves.sound(this, SoundEvents.PHANTOM_FLAP, 1.6F, 0.7F);
        getNavigation().stop();
        teleportTo(to.x, to.y, to.z);
        float yaw = Area.yawOf(Moves.flat(to, t.position()));
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
        Moves.fx(this, MobFx.Kind.BURST, to.add(0, EYE_FROM, 0), 2.0, Mask.EAR.color);
        Moves.sound(this, SoundEvents.PHANTOM_SWOOP, 1.6F, 1.3F);
        show(Area.fan(feet(), yaw, BLINK_R, BLINK_HALF), windup);
    }

    /** 相手の背後の空いた所(背後が塞がっていれば横・前の順)。どこも塞がっていれば今の場所。 */
    private Vec3 behind(LivingEntity t) {
        double d = t.getBbWidth() / 2 + getBbWidth() / 2 + BLINK_GAP;
        for (int side : new int[] {180, 120, 240, 90, 270, 0}) {
            Vec3 dir = Vec3.directionFromRotation(0, t.getYRot() + side);
            Vec3 p = new Vec3(t.getX() + dir.x * d, t.getY(), t.getZ() + dir.z * d);
            if (level().noCollision(this, getBoundingBox().move(p.subtract(position())))) return p;
        }
        return position();
    }

    /** テスト用: 音を聞いた事にする。 */
    public void hearForTest(LivingEntity e) {
        noise.put(e.getUUID(), level().getGameTime());
    }

    /** その人の音を覚えているか(GameTest が見る)。 */
    public boolean heard(UUID id) {
        Long at = noise.get(id);
        return at != null && level().getGameTime() - at <= NOISE_MEMORY;
    }

    private void listen() {
        long now = level().getGameTime();
        Player best = null;
        long bestAt = -1;
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(HEAR_R))) {
            if (p.isSpectator() || p.isCreative()) continue;
            if (noisy(p)) noise.put(p.getUUID(), now);
            Long at = noise.get(p.getUUID());
            if (at != null && now - at <= NOISE_MEMORY && at > bestAt) {
                best = p;
                bestAt = at;
            }
        }
        boolean wasLost = lost;
        lost = best == null;
        if (best != null) {
            setTarget(best);
            if (tickCount % 20 == 0) Moves.fx(this, MobFx.Kind.SIGN, best.position().add(0, best.getBbHeight() + 0.6, 0), 0.8, Mask.EAR.color);
        } else {
            setTarget(null);
            getNavigation().stop();
            if (!wasLost) Moves.sound(this, SoundEvents.PHANTOM_AMBIENT, 1.0F, 0.8F);
        }
    }

    private void gaze() {
        Vec3 face = Moves.facing(this);
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(GAZE_R))) {
            if (p.isSpectator() || p.isCreative()) continue;
            Vec3 d = Moves.flat(position(), p.position());
            if (d.dot(face) < Math.cos(Math.toRadians(GAZE_HALF)) || distanceToSqr(p) > GAZE_R * GAZE_R) continue;
            Vec3 v = p.getDeltaMovement();
            if (v.x * v.x + v.z * v.z > MOVE_SPEED * MOVE_SPEED && !p.getUUID().equals(marked)) {
                marked = p.getUUID();
                setTarget(p);
                Moves.fx(this, MobFx.Kind.SIGN, p.position().add(0, p.getBbHeight() + 0.6, 0), 1.0, Mask.EYE.color);
                p.displayClientMessage(Component.translatable("mmmo.mask_owl.seen"), true);
            }
        }
    }

    @Nullable
    private LivingEntity markedTarget() {
        if (marked == null || !(level() instanceof ServerLevel sl)) return null;
        Entity e = sl.getEntity(marked);
        return e instanceof LivingEntity l && l.isAlive() && distanceToSqr(l) < GAZE_R * GAZE_R * 2 ? l : null;
    }

    // ---- 嘘の分身

    private void spawnClones() {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int i = 0; i < CLONES; i++) {
            MaskOwl c = (MaskOwl) getType().create(sl);
            if (c == null) continue;
            double a = Math.toRadians(getYRot() + 90 + (i == 0 ? -60 : 60));
            c.moveTo(getX() + Math.cos(a) * 4, getY(), getZ() + Math.sin(a) * 4, getYRot(), 0F);
            c.finalizeSpawn(sl, sl.getCurrentDifficultyAt(c.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            c.entityData.set(CLONE, true);
            c.entityData.set(MASK, Mask.LIE.ordinal());
            c.owner = getUUID();
            c.setSummoned(true);
            var hp = c.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(CLONE_HP);
            c.setHealth(CLONE_HP);
            var atk = c.getAttribute(Attributes.ATTACK_DAMAGE);
            var mine = getAttribute(Attributes.ATTACK_DAMAGE);
            if (atk != null && mine != null) atk.setBaseValue(mine.getValue() * CLONE_ATK);
            if (getTarget() != null) c.setTarget(getTarget());
            if (sl.addFreshEntity(c)) clones.add(c.getUUID());
            Moves.fx(this, MobFx.Kind.BURST, c.position().add(0, 2.0, 0), 2.0, Mask.LIE.color);
        }
    }

    private void dropClones() {
        if (!(level() instanceof ServerLevel sl)) return;
        for (UUID id : clones) if (sl.getEntity(id) instanceof MaskOwl c) c.discard();
        clones.clear();
    }

    public List<MaskOwl> clones() {
        List<MaskOwl> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel sl)) return out;
        for (UUID id : clones) if (sl.getEntity(id) instanceof MaskOwl c && c.isAlive()) out.add(c);
        return out;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (isClone()) bossEvent.removePlayer(player);
    }

    private void tell(Component c) {
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(HEAR_R))) p.displayClientMessage(c, true);
    }

    // ---- 毎 tick

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        if (isClone()) {
            if (tickCount % 10 == 0) {
                Entity o = owner == null ? null : ((ServerLevel) level()).getEntity(owner);
                if (!(o instanceof MaskOwl m) || !m.isAlive() || m.mask() != Mask.LIE) discard();
            }
            return;
        }
        initMasks();
        long now = level().getGameTime();
        if (phase() == 1) {
            float total = 0;
            for (float h : maskHp) total += Math.max(0, h);
            bossEvent.setProgress(Math.max(0F, Math.min(1F, total / (getMaxHealth() * MASK_HP * maskHp.length))));
            if (bareUntil >= 0 && now >= bareUntil) {
                bareUntil = -1;
                beginSwap();
            } else if (wearIfStuck(now)) {
                // 付け替えの技が来なかった(下)
            } else if (mask() != null && now - wornAt >= MASK_TIME && (moveGoal == null || moveGoal.current() == null)) {
                if (lost) swapNow();
                else beginSwap();
                wornAt = now;
            }
        }
        Mask m = mask();
        // レイドの大技の間は見失わない(百眼は全員が止まる = 音が消える。見失うと技が自分で止まってしまう)
        boolean ult = moveGoal != null && moveGoal.current() != null && moveGoal.current().id.startsWith("raid_");
        if (m == Mask.EAR && phase() == 1 && !ult) listen();
        else lost = false;
        if (m == Mask.EYE || phase() == 2) gaze();
        if (level() instanceof ServerLevel sl) {
            if (!eyes.isEmpty()) tickEyes(sl);
            if (cloudUntil > 0) tickCloud(sl);
        }
    }

    // ---- 目の仮面の飛ぶ目(2026-11-26)

    private void openEyes() {
        if (!(level() instanceof ServerLevel sl) || isClone()) return;
        double base = getRandom().nextDouble() * 360;
        long now = level().getGameTime();
        for (int i = 0; i < EYES; i++) {
            float yaw = (float) (base + 360.0 * i / EYES);
            eyes.add(eyeSpot(position(), yaw));
            eyeNext[i] = now + EYE_FLY + 20 + (long) i * EYE_EVERY / EYES;
            eyeFire[i] = 0;
            MobFx.play(sl, MobFx.Kind.EYE_DRONE, position(), yaw, EYE_DIST, EYE_LIFE);
        }
        eyeSeen.clear();
        Moves.sound(this, SoundEvents.ENDER_EYE_LAUNCH, 1.6F, 0.6F);
    }

    /** 目の浮かぶ所(純関数。画面の絵も同じ式で決める: client/fx/MobFxClient の eyeDrone)。 */
    public static Vec3 eyeSpot(Vec3 owlFeet, float yaw) {
        return owlFeet.add(Vec3.directionFromRotation(0, yaw).scale(EYE_DIST)).add(0, EYE_UP, 0);
    }

    /** 目を閉じて消す(仮面を替えた・割れた・梟が居なくなった)。入る経路は openEyes。 */
    private void closeEyes() {
        if (eyes.isEmpty()) return;
        if (level() instanceof ServerLevel sl) for (Vec3 e : eyes) MobFx.play(sl, MobFx.Kind.EYE_DRONE_SHUT, e, 0F, 1.0, Mask.EYE.color);
        eyes.clear();
        java.util.Arrays.fill(eyeFire, 0);
        java.util.Arrays.fill(eyeArea, null);
        eyeSeen.clear();
    }

    public List<Vec3> eyes() {
        return List.copyOf(eyes);
    }

    private void tickEyes(ServerLevel sl) {
        long now = level().getGameTime();
        boolean scan = now % EYE_SCAN == 0;
        if (scan) {
            movers.clear();
            for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(EYE_DIST + EYE_RANGE + 4))) {
                if (!Moves.foe(this, p)) continue;
                Vec3 was = eyeSeen.put(p.getUUID(), p.position());
                if (was != null && moved(was, p.position())) movers.add(p);
            }
        }
        for (int i = 0; i < eyes.size(); i++) {
            if (eyeFire[i] > 0) {
                if (now >= eyeFire[i]) fireEye(sl, i);
                continue;
            }
            if (!scan || now < eyeNext[i]) continue;
            Vec3 eye = eyes.get(i);
            LivingEntity best = null;
            double bestD = EYE_RANGE * EYE_RANGE;
            for (Player p : movers) {
                double dx = p.getX() - eye.x, dz = p.getZ() - eye.z, d = dx * dx + dz * dz;
                if (p.isAlive() && d < bestD) {
                    best = p;
                    bestD = d;
                }
            }
            if (best != null) aimEye(i, best);
        }
    }

    /** 目 i が相手を狙う: 目の真下から相手を越えるまで、地面に線の予兆(GameTest からも呼ぶ)。 */
    public void aimEye(int i, LivingEntity e) {
        if (i >= eyes.size() || !(level() instanceof ServerLevel sl)) return;
        Vec3 eye = eyes.get(i);
        Vec3 g = new Vec3(eye.x, e.getY(), eye.z);
        Vec3 d = Moves.flat(g, e.position());
        float yaw = d.lengthSqr() < 0.25 ? getYRot() : Area.yawOf(d);
        double s = Math.max(0.1, sizeScale());
        Area a = Area.line(g, yaw, (Math.sqrt(d.lengthSqr()) + EYE_OVER) / s, EYE_HALF / s);
        int warn = Math.max(1, Math.round(EYE_WARN * windupScale()));
        com.mmmo.mob.fx.Telegraphs.show(this, a, warn);
        eyeArea[i] = a;
        eyeFire[i] = level().getGameTime() + warn;
        eyeNext[i] = level().getGameTime() + warn + EYE_EVERY;
        MobFx.play(sl, MobFx.Kind.SIGN, eye, 1.2, Mask.EYE.color);
        sl.playSound(null, eye.x, eye.y, eye.z, SoundEvents.ENDER_EYE_DEATH, net.minecraft.sounds.SoundSource.HOSTILE, 1.4F, 0.6F);
    }

    private void fireEye(ServerLevel sl, int i) {
        Area a = eyeArea[i];
        eyeFire[i] = 0;
        eyeArea[i] = null;
        if (a == null || i >= eyes.size()) return;
        for (LivingEntity e : Moves.foesIn(this, a)) Moves.hit(this, eyeRay, e, Moves.atk(this, EYE_ATK), Vec3.ZERO, 0.1);
        Vec3 eye = eyes.get(i);
        double s = Math.max(0.1, sizeScale());
        // 絵: 目から、線の先の地面まで。size = 目の真下から線の先までの長さ、color = 目の高さ(地面から。10 分の 1 ブロック)
        MobFx.play(sl, MobFx.Kind.EYE_RAY, eye, a.yaw(), a.a() * s, (int) Math.round((eye.y - a.y()) * 10));
        sl.playSound(null, eye.x, eye.y, eye.z, SoundEvents.BEACON_POWER_SELECT, net.minecraft.sounds.SoundSource.HOSTILE, 1.6F, 1.8F);
    }

    // ---- 眠りの仮面の鱗粉の雲(2026-11-26)

    private void tickCloud(ServerLevel sl) {
        long now = level().getGameTime();
        if (now >= cloudUntil) {
            cloudUntil = 0;
            return;
        }
        if ((now - cloudFrom) % CLOUD_STEP != 0) return;
        Moves.fx(this, MobFx.Kind.SPORES, cloudAt, POWDER_R, Mask.SLEEP.color);
        for (LivingEntity e : Moves.foes(this, cloudAt, POWDER_R)) com.mmmo.mob.status.Drowse.add(e);
    }

    /** 鱗粉の雲が残っているか(GameTest が見る)。 */
    public boolean cloudUp() {
        return cloudUntil > level().getGameTime();
    }

    @Override
    public boolean canAct() {
        return super.canAct() && !lost;
    }

    @Nullable
    @Override
    public String loopOverride() {
        return lost ? "search" : null;
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (level().isClientSide || reason == RemovalReason.UNLOADED_TO_CHUNK || reason == RemovalReason.UNLOADED_WITH_PLAYER) return;
        dropClones();
        closeEyes();
        cloudUntil = 0;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!isClone()) {
            endWatch();
            endStorm();
        }
        if (level() instanceof ServerLevel sl && !summoned() && !isClone() && com.mmmo.world.ModDimensions.isWorld(sl)) com.mmmo.world.MaskOwlNight.onDefeated(sl);   // 嘘の分身が倒れても、本体を倒した事にしない
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("MasksReady", masksReady);
        for (int i = 0; i < maskHp.length; i++) tag.putFloat("MaskHp" + i, maskHp[i]);
        tag.putInt("Mask", maskIndex());
        tag.putBoolean("Clone", isClone());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        masksReady = tag.getBoolean("MasksReady");
        for (int i = 0; i < maskHp.length; i++) maskHp[i] = tag.getFloat("MaskHp" + i);
        entityData.set(MASK, tag.contains("Mask") ? tag.getInt("Mask") : Mask.EAR.ordinal());
        entityData.set(CLONE, tag.getBoolean("Clone"));
        if (isClone()) discard();
    }

    // ---- 技

    private static MaskOwl self(MmmoMob m) {
        return (MaskOwl) m;
    }

    private static boolean is(MmmoMob m, Mask mask) {
        return self(m).mask() == mask;
    }

    private static boolean real(MmmoMob m) {
        return !self(m).isClone();
    }

    @Override
    protected List<Move> buildMoves() {
        Move talon = Move.of("talon").range(0, TALON_R).cooldown(40).weight(4).timing(16, 4, 14).grade(HitGrade.HEAVY).noAim();
        talon.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), TALON_R, TALON_HALF), self(m).windup(talon)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, talon, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.6), 0.2);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.4F);
                });
        Move wing = Move.of("wing").range(0, WING_R).cooldown(60).weight(3).timing(16, 5, 16).grade(HitGrade.HEAVY).noAim();
        wing.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), WING_R, WING_HALF), self(m).windup(wing)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, wing, e, Moves.atk(m, 1.0F), Moves.flat(m.position(), e.position()).scale(0.9), 0.3);
                    Moves.fx(m, MobFx.Kind.GUST, m.position(), WING_R, 0xC8B89A);
                    Moves.sound(m, SoundEvents.PHANTOM_FLAP, 1.6F, 0.6F);
                });
        Move grab = Move.of("grab").range(3, GRAB_LEN).cooldown(120).weight(3).timing(22, 8, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> real(m));
        grab.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), GRAB_LEN, GRAB_HALF), self(m).windup(grab)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    Moves.dash(m, Vec3.directionFromRotation(0, a.yaw()), 1.2);
                    // 掴んで持ち上げ、落とす(打ち上げの強い一撃)
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, grab, e, Moves.atk(m, 1.4F), Vec3.ZERO, 1.1);
                    Moves.sound(m, SoundEvents.PHANTOM_SWOOP, 1.4F, 0.7F);
                });
        Move glide = Move.of("glide").range(4, GLIDE_LEN).run(1.0, 0, 0, GLIDE_HALF + 1.0).cooldown(140).weight(2).timing(22, 14, 18).grade(HitGrade.HEAVY).noAim();
        glide.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), glide.runLen(m), GLIDE_HALF), self(m).windup(glide)))
                .onFire((m, t) -> m.setMoveVec(Vec3.directionFromRotation(0F, self(m).areas.get(0).yaw())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), 1.0);
                    m.setYRot(Area.yawOf(m.moveVec()));
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position(), GLIDE_HALF + 1.0))
                        if (m.markOnce("g" + e.getId())) Moves.hit(m, glide, e, Moves.atk(m, 1.1F), m.moveVec().scale(0.8), 0.3);
                });
        Move rain = Move.of("rain").range(0, 16).cooldown(200).weight(2).timing(20, 24, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim()
                .when((m, t) -> real(m));
        rain.onStart((m, t) -> {
            MaskOwl s = self(m);
            s.pending.clear();
            s.pending.addAll(s.spots(t, RAIN_N, RAIN_SPREAD, 16));
            Moves.sound(m, SoundEvents.PHANTOM_FLAP, 2.0F, 0.5F);
        }).active((m, t, k) -> {
            MaskOwl s = self(m);
            int i = k / RAIN_STEP;
            if (k % RAIN_STEP == 0 && i < s.pending.size()) s.show(Area.circle(s.pending.get(i), RAIN_R), RAIN_FALL);
            int land = k - RAIN_FALL;
            if (land >= 0 && land % RAIN_STEP == 0 && land / RAIN_STEP < s.areas.size()) {
                Area a = s.areas.get(land / RAIN_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, rain, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.2);
                }
                Moves.fx(m, MobFx.Kind.DUST, a.origin(), RAIN_R, 0x9C744A);
                Moves.sound(m, SoundEvents.WOOD_BREAK, 1.4F, 0.9F);
            }
        });
        Move hoot = Move.of("hoot").range(0, HOOT_R).cooldown(160).weight(3).timing(18, 6, 14).grade(HitGrade.LIGHT).unparryable().sign(Mask.EAR.color)
                .when((m, t) -> real(m) && is(m, Mask.EAR));
        hoot.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), HOOT_R), self(m).windup(hoot)))
                .onFire((m, t) -> {
                    // 鳴き声に当たった人は音を出した扱いになる
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        Moves.hit(m, hoot, e, Moves.atk(m, 0.6F), Moves.flat(m.position(), e.position()).scale(0.6), 0.2);
                        self(m).noise.put(e.getUUID(), m.level().getGameTime());
                    }
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), HOOT_R, Mask.EAR.color);
                    Moves.sound(m, SoundEvents.PHANTOM_AMBIENT, 2.0F, 0.6F);
                });
        Move blink = Move.of("ear_blink").anim("talon").range(BLINK_MIN, HEAR_R).cooldown(BLINK_COOLDOWN).weight(4).timing(16, 4, 14).grade(HitGrade.HEAVY)
                .sign(Mask.EAR.color).noAim()
                .when((m, t) -> real(m) && is(m, Mask.EAR) && self(m).heard(t.getUUID()));
        blink.onStart((m, t) -> self(m).blinkTo(t, self(m).windup(blink))).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, blink, e, Moves.atk(m, BLINK_ATK), Vec3.directionFromRotation(0, a.yaw()).scale(0.7), 0.25);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.2F);
        });
        Move beam = Move.of("beam").range(0, BEAM_LEN).cooldown(80).weight(5).timing(18, 10, 14).grade(HitGrade.HEAVY).unparryable().sign(Mask.EYE.color).noAim()
                .when((m, t) -> real(m) && (is(m, Mask.EYE) || phase2(m)) && self(m).markedTarget() != null);
        beam.onStart((m, t) -> {
            LivingEntity v = self(m).markedTarget();
            LivingEntity aim = v != null ? v : t;
            self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), aim.position())), BEAM_LEN, BEAM_HALF), self(m).windup(beam));
        }).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            m.setYRot(a.yaw());
            for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, beam, e, Moves.atk(m, 1.3F), Vec3.ZERO, 0.1);
            Moves.fx(m, MobFx.Kind.GUST, m.position().add(Vec3.directionFromRotation(0, a.yaw()).scale(BEAM_LEN / 2)), BEAM_LEN / 2, Mask.EYE.color);
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 1.6F, 1.8F);
            self(m).marked = null;
        });
        Move powder = Move.of("powder").range(0, POWDER_R).cooldown(160).weight(4).timing(20, 8, 16).grade(HitGrade.LIGHT).unparryable().sign(Mask.SLEEP.color)
                .when((m, t) -> real(m) && (is(m, Mask.SLEEP) || phase2(m)));
        powder.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), POWDER_R), self(m).windup(powder)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        Moves.hit(m, powder, e, Moves.atk(m, 0.5F), Vec3.ZERO, 0.0);
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
                        com.mmmo.mob.status.Drowse.add(e);
                    }
                    // 撒いた所に雲が残る(浴び続けると眠る)
                    MaskOwl o = self(m);
                    o.cloudAt = m.position();
                    o.cloudFrom = m.level().getGameTime();
                    o.cloudUntil = o.cloudFrom + CLOUD_TICKS;
                    Moves.fx(m, MobFx.Kind.SPORES, m.position(), POWDER_R, Mask.SLEEP.color);
                    Moves.sound(m, SoundEvents.PHANTOM_FLAP, 1.6F, 1.2F);
                });
        Move claws = Move.of("claws").range(0, CLAW_R).cooldown(40).weight(5).timing(10, 12, 12).grade(HitGrade.LIGHT).noAim()
                .when((m, t) -> real(m) && (is(m, Mask.FANG) || phase2(m)));
        claws.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), CLAW_R, CLAW_HALF), self(m).windup(claws)))
                .active((m, t, k) -> {
                    if (k != 0 && k != 7) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        e.invulnerableTime = 0;
                        Moves.hit(m, claws, e, Moves.atk(m, 0.8F), Moves.facing(m).scale(0.3), 0.1);
                    }
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.6F);
                });
        Move dive = Move.of("dive").range(3, DIVE_LEN).cooldown(80).weight(4).timing(16, 8, 20).grade(HitGrade.HEAVY).unparryable().sign(Mask.FANG.color).noAim()
                .when((m, t) -> real(m) && (is(m, Mask.FANG) || phase2(m)));
        dive.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), DIVE_LEN, DIVE_HALF), self(m).windup(dive)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    Moves.dash(m, Vec3.directionFromRotation(0, a.yaw()), 1.4);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, dive, e, Moves.atk(m, 1.4F), Vec3.directionFromRotation(0, a.yaw()).scale(0.8), 0.4, ModEffects.STUN, 10);
                    Moves.fx(m, MobFx.Kind.DUST, m.position(), 2.0, 0x9C744A);
                    Moves.sound(m, SoundEvents.PHANTOM_SWOOP, 1.6F, 0.6F);
                });
        Move swap = Move.of("swap").cooldown(0).weight(1).timing(14, 6, 10).when((m, t) -> false);
        swap.onFire((m, t) -> {
            MaskOwl s = self(m);
            if (s.nextMask >= 0 && s.phase() == 1) s.wear(Mask.values()[s.nextMask]);
            s.nextMask = -1;
        });
        return List.of(talon, wing, grab, glide, rain, hoot, blink, beam, powder, claws, dive, swap, roarMove(COLOR));
    }

    // ---- レイドの大技(2026-11-25。依頼者の決定: 百眼の監視 + 羽根の嵐。百眼は「目が開いている間は止まる」の読みで作った)
    /**
     * 百眼の監視(動き raid_watch。時刻は表から: 溜め 34・発動 176・硬直 24): 場を囲んで目が浮かび、瞼を閉じたまま現れて、MobFx.WATCH_OPEN の時刻で 3 回開く
     * (長さを揃えない。最後が一番長い)。開き切っている間(開き始めから WATCH_GRACE 後 〜 閉じ始め)に、その場から WATCH_SLACK より動いた人は視線に撃たれる
     * (撃たれた後 WATCH_SHOT_REST の間は続けて撃たれない)。閉じている間は動ける。梟は翼で顔を覆い(閉じている)、開くと翼を広げて止まる = 体の動きも合図。
     * 梟はその間動かないので、開く前に懐へ入って、止まったまま叩けるかは賭け(踏み込みで WATCH_SLACK を越えると撃たれる)。
     * 羽根の嵐(動き raid_storm。溜め 40・発動 192・硬直 30): 羽ばたき STORM_BANDS 回(STORM_BEAT おき)。1 回ごとに、場の縁から羽根の壁が場を横切る
     * (速さ MobFx.STORM_SPEED・厚み STORM_THICK)。壁には隙間が MobFx.STORM_GAPS か所(半分の幅 STORM_GAP)あり、隙間を抜けて避ける。壁の向きは毎回変わる(前の向きから 100〜140 度)。
     * 次の壁の通り道は、羽ばたきの STORM_TELL 前から赤い帯で出る(赤くない筋 = 隙間の通り道)。壁に当たると傷と、進む向きへの吹き飛ばし(壁 1 枚につき 1 回)。
     * 出る条件: 百眼 = 仮面が WATCH_MASKS 枚割れてから、嵐 = STORM_MASKS 枚割れてから(第二形態でも使う。梟は仮面が傷を受けるので、体力ではなく割れた数で決める)。
     * 数値・出る条件・隙間の数は私の判断の初期値。
     */
    public static final int WATCH_COOLDOWN = 1500, WATCH_SHOT_REST = 14, WATCH_MASKS = 1, STORM_COOLDOWN = 1400, STORM_BANDS = 3, STORM_BEAT = 40, STORM_TELL = 40, STORM_MASKS = 2;
    public static final float WATCH_ATK = 1.1F, STORM_ATK = 1.4F;
    public static final double WATCH_R = 34, WATCH_SLACK = 0.8, STORM_R = 30, STORM_THICK = MobFx.STORM_THICK, STORM_GAP = MobFx.STORM_GAP, STORM_PUSH = 1.1;

    /** 羽根の壁 1 枚: 進む向き(水平・長さ 1)、隙間の位置(壁に沿った横の位置)、走り出す時刻(発動からの tick)。 */
    public record Band(Vec3 dir, double[] gaps, int launch) {}

    private Vec3 raidAt = Vec3.ZERO;
    private final Map<UUID, Vec3> watchAnchor = new HashMap<>();
    private final Map<UUID, Long> watchRest = new HashMap<>();
    private final List<Band> bands = new ArrayList<>();
    private final java.util.Set<String> stormMarks = new java.util.HashSet<>();
    private Move watchMove, stormMove;
    /** 大技の進み(発動からの tick。−1 = 発動の前、Integer.MAX_VALUE = 動いていない)。途中で止められたかを見る。 */
    private int watchK = Integer.MAX_VALUE, stormK = Integer.MAX_VALUE;

    public int brokenCount() {
        if (!masksReady) return 0;
        int n = 0;
        for (float h : maskHp) if (h <= 0) n++;
        return n;
    }

    /** 場の真ん中(レイド専用の次元なら場の真ん中、違えば自分の足元)。 */
    private Vec3 raidCenter() {
        if (com.mmmo.world.ModDimensions.isRaid(level())) {
            Vec3 c = com.mmmo.world.Raids.HOLLOW_WOOD.arena.center();
            return new Vec3(c.x, getY(), c.z);
        }
        return position();
    }

    private List<LivingEntity> raidFoes(double r) {
        return level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(raidAt, raidAt).inflate(r, 12, r),
                e -> Moves.foe(this, e) && GrudgeWhale.hdist(raidAt, e.position()) <= r);
    }

    /** 百眼: その場から動いたか(純関数)。 */
    public static boolean moved(Vec3 from, Vec3 to) {
        return from.distanceToSqr(to) > WATCH_SLACK * WATCH_SLACK;
    }

    /** 羽根の嵐: 隙間の位置を決める(純関数)。場の幅にほぼ等しく散らし、少しずつずらす。 */
    public static double[] stormGaps(net.minecraft.util.RandomSource r) {
        double[] g = new double[MobFx.STORM_GAPS];
        double span = STORM_R - 8, step = MobFx.STORM_GAPS > 1 ? 2 * span / (MobFx.STORM_GAPS - 1) : 0;
        for (int i = 0; i < g.length; i++) g[i] = -span + step * i + (r.nextDouble() - 0.5) * 9;
        return g;
    }

    /** 羽根の嵐: 壁の真ん中が s0 → s1 へ進む 1 tick の間に、(along, lateral) に居る人に当たるか(純関数)。 */
    public static boolean stormHit(double along, double lateral, double s0, double s1, double[] gaps) {
        if (Math.abs(lateral) > STORM_R + 2) return false;
        if (along < s0 - STORM_THICK / 2 || along > s1 + STORM_THICK / 2) return false;
        return !MobFx.inGap(lateral, gaps, STORM_GAP);
    }

    /** 羽根の嵐: 壁が場を渡り切るまでの長さ(tick)。 */
    public static int stormTravel() {
        return (int) Math.ceil(2 * STORM_R / MobFx.STORM_SPEED);
    }

    public List<Band> bands() {
        return bands;
    }

    /** テスト用: 場の真ん中を決める。 */
    public void setRaidSpot(Vec3 at) {
        raidAt = at;
    }

    /** 百眼の監視を始める(目を出す)。wind = 開くまでの長さ。 */
    public void openWatch(ServerLevel sl, int wind) {
        watchAnchor.clear();
        watchRest.clear();
        watchK = -1;
        MobFx.playFar(sl, MobFx.Kind.EYES_WATCH, raidAt, wind, STORM_R, Mask.EYE.color);
    }

    /** 百眼の監視の進み(発動から k tick 目)。who = 場に居る相手。撃たれた数。 */
    public int tickWatch(ServerLevel sl, int k, java.util.Collection<? extends LivingEntity> who) {
        watchK = k;
        for (int[] w : MobFx.WATCH_OPEN) {
            if (k == w[0]) {
                sl.playSound(null, raidAt.x, raidAt.y, raidAt.z, SoundEvents.BEACON_ACTIVATE, net.minecraft.sounds.SoundSource.HOSTILE, 4F, 0.5F);
                sl.playSound(null, raidAt.x, raidAt.y, raidAt.z, SoundEvents.PHANTOM_AMBIENT, net.minecraft.sounds.SoundSource.HOSTILE, 4F, 0.5F);
            } else if (k == w[0] + w[1]) sl.playSound(null, raidAt.x, raidAt.y, raidAt.z, SoundEvents.BEACON_DEACTIVATE, net.minecraft.sounds.SoundSource.HOSTILE, 4F, 0.6F);
        }
        if (!MobFx.watching(k)) {
            watchAnchor.clear();
            return 0;
        }
        if (k % 20 == 0) sl.playSound(null, raidAt.x, raidAt.y, raidAt.z, SoundEvents.WARDEN_HEARTBEAT, net.minecraft.sounds.SoundSource.HOSTILE, 4F, 0.8F);
        long now = sl.getGameTime();
        int shot = 0;
        for (LivingEntity e : who) {
            UUID id = e.getUUID();
            Long rest = watchRest.get(id);
            Vec3 at = watchAnchor.get(id);
            if (at == null || (rest != null && now < rest)) {
                watchAnchor.put(id, e.position());      // 見られ始めた場所(撃たれた直後は、休みが明けた場所から数え直す)
                continue;
            }
            if (!moved(at, e.position())) continue;
            shot++;
            e.invulnerableTime = 0;
            if (watchMove != null) Moves.hit(this, watchMove, e, Moves.atk(this, WATCH_ATK), Vec3.ZERO, 0.0);
            MobFx.play(sl, MobFx.Kind.GAZE_SHOT, e.position(), 0F, 1.6, Mask.EYE.color);
            sl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.BEACON_POWER_SELECT, net.minecraft.sounds.SoundSource.HOSTILE, 2F, 1.8F);
            sl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, net.minecraft.sounds.SoundSource.HOSTILE, 0.8F, 1.6F);
            if (e instanceof ServerPlayer sp) sp.displayClientMessage(Component.translatable("mmmo.raid.watch.shot"), true);
            watchRest.put(id, now + WATCH_SHOT_REST);
            watchAnchor.put(id, e.position());
        }
        return shot;
    }

    /** 羽根の嵐の壁を決める(向きは毎回変える。隙間も毎回違う)。 */
    public void planStorm(net.minecraft.util.RandomSource r) {
        bands.clear();
        stormMarks.clear();
        stormK = -1;
        double a = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < STORM_BANDS; i++) {
            bands.add(new Band(new Vec3(Math.cos(a), 0, Math.sin(a)), stormGaps(r), i * STORM_BEAT));
            a += Math.toRadians(100 + r.nextDouble() * 40) * (r.nextBoolean() ? 1 : -1);
        }
    }

    /** 壁の通り道を赤い帯で見せる(隙間の筋だけ赤くない)。帯は場の円に収まる長さにする。 */
    private void showLanes(Band b, int ticks) {
        double[] g = b.gaps().clone();
        java.util.Arrays.sort(g);
        Vec3 side = new Vec3(-b.dir().z, 0, b.dir().x);
        float yaw = Area.yawOf(b.dir());
        double from = -STORM_R;
        for (int i = 0; i <= g.length; i++) {
            double to = i < g.length ? g[i] - STORM_GAP : STORM_R;
            if (to - from > 0.5) {
                double near = from < 0 && to > 0 ? 0 : Math.min(Math.abs(from), Math.abs(to));
                double h = Math.sqrt(Math.max(1, STORM_R * STORM_R - near * near));
                Vec3 start = raidAt.add(side.scale((from + to) / 2)).subtract(b.dir().scale(h));
                com.mmmo.mob.fx.Telegraphs.show(this, Area.line(start, yaw, 2 * h / sizeScale(), (to - from) / 2 / sizeScale()), ticks);
            }
            if (i < g.length) from = g[i] + STORM_GAP;
        }
    }

    /** 百眼が動いているか(溜めも含む)。 */
    public boolean watchOn() {
        return watchK < MobFx.WATCH_TOTAL - 1;
    }

    public boolean stormOn() {
        return stormK < (STORM_BANDS - 1) * STORM_BEAT + stormTravel();
    }

    /**
     * 大技が途中で止んだ時(仮面が割れて体勢を崩した・狙いを失った・倒れた)の後始末: 目は一斉に閉じ、羽根の壁は力を失って舞い落ちる。当たりも止まる。
     * 目が開いている間に止まったまま仮面を割り切れば、監視を早く終わらせられる。
     */
    public void endWatch() {
        if (watchOn() && level() instanceof ServerLevel sl) MobFx.playFar(sl, MobFx.Kind.EYES_SHUT, raidAt, 0F, STORM_R, Mask.EYE.color);
        watchK = Integer.MAX_VALUE;
        watchAnchor.clear();
    }

    public void endStorm() {
        if (stormOn() && level() instanceof ServerLevel sl) MobFx.playFar(sl, MobFx.Kind.FEATHER_STILL, raidAt, 40F, STORM_R, COLOR);
        stormK = Integer.MAX_VALUE;
        bands.clear();
    }

    /** 羽根の嵐の進み(発動から k tick 目)。who = 場に居る相手。当たった数。 */
    public int tickStorm(ServerLevel sl, int k, java.util.Collection<? extends LivingEntity> who) {
        stormK = k;
        int hits = 0;
        for (int i = 0; i < bands.size(); i++) {
            Band b = bands.get(i);
            if (i > 0 && k == b.launch() - STORM_TELL) showLanes(b, STORM_TELL);
            if (k == b.launch()) {
                float yaw = Area.yawOf(b.dir());
                setYRot(yaw);
                setYHeadRot(yaw);
                yBodyRot = yaw;
                MobFx.playFar(sl, MobFx.Kind.FEATHER_WALL, raidAt, yaw, STORM_R, MobFx.packGaps(b.gaps()));
                MobFx.play(sl, MobFx.Kind.FEATHER_BURST, position().add(0, 3.0 * BOSS_GROW, 0), yaw, 3.0, COLOR);
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_FLAP, net.minecraft.sounds.SoundSource.HOSTILE, 4F, 0.7F);
                sl.playSound(null, raidAt.x, raidAt.y, raidAt.z, SoundEvents.ELYTRA_FLYING, net.minecraft.sounds.SoundSource.HOSTILE, 2.5F, 0.8F);
            }
            int age = k - b.launch();
            if (age < 0 || age > stormTravel()) continue;
            double s1 = -STORM_R + MobFx.STORM_SPEED * age, s0 = s1 - MobFx.STORM_SPEED;
            for (LivingEntity e : who) {
                double rx = e.getX() - raidAt.x, rz = e.getZ() - raidAt.z;
                double along = rx * b.dir().x + rz * b.dir().z, lateral = rx * -b.dir().z + rz * b.dir().x;
                if (!stormHit(along, lateral, s0, s1, b.gaps()) || !stormMarks.add(i + "_" + e.getId())) continue;
                hits++;
                e.invulnerableTime = 0;
                if (stormMove != null) Moves.hit(this, stormMove, e, Moves.atk(this, STORM_ATK), b.dir().scale(STORM_PUSH), 0.35);
            }
        }
        if (!bands.isEmpty() && k == bands.get(bands.size() - 1).launch() + stormTravel() - 30) MobFx.playFar(sl, MobFx.Kind.FEATHER_FALL, raidAt, 90F, STORM_R, COLOR);
        return hits;
    }

    @Override
    protected List<Move> raidMoves() {
        List<Move> out = new ArrayList<>(super.raidMoves());
        Move watch = Move.of("raid_watch").range(0, 60).cooldown(WATCH_COOLDOWN).weight(4).timing(34, MobFx.WATCH_TOTAL, 24).grade(HitGrade.HEAVY).unparryable()
                .noAim().sign(Mask.EYE.color).when((m, t) -> real(m) && self(m).raid() && (self(m).brokenCount() >= WATCH_MASKS || phase2(m)));
        watch.onStart((m, t) -> {
            MaskOwl s = self(m);
            s.raidAt = s.raidCenter();
            if (m.level() instanceof ServerLevel sl) s.openWatch(sl, watch.timing(m).windup());
            com.mmmo.world.Raids.announce(s, Component.translatable("mmmo.raid.watch"));
            Moves.sound(m, SoundEvents.ELDER_GUARDIAN_CURSE, 2.5F, 0.6F);
        }).active((m, t, k) -> {
            MaskOwl s = self(m);
            if (m.level() instanceof ServerLevel sl) s.tickWatch(sl, k, s.raidFoes(WATCH_R));
        }).onEnd((m, t) -> self(m).endWatch());
        watchMove = watch;
        out.add(watch);
        Move storm = Move.of("raid_storm").range(0, 60).cooldown(STORM_COOLDOWN).weight(4).timing(40, 192, 30).grade(HitGrade.ULTIMATE).unparryable()
                .noAim().sign(COLOR).when((m, t) -> real(m) && self(m).raid() && (self(m).brokenCount() >= STORM_MASKS || phase2(m)));
        storm.onStart((m, t) -> {
            MaskOwl s = self(m);
            s.raidAt = s.raidCenter();
            s.planStorm(m.getRandom());
            s.showLanes(s.bands.get(0), storm.timing(m).windup());
            com.mmmo.world.Raids.announce(s, Component.translatable("mmmo.raid.storm"));
            Moves.sound(m, SoundEvents.PHANTOM_FLAP, 3F, 0.4F);
        }).active((m, t, k) -> {
            MaskOwl s = self(m);
            if (m.level() instanceof ServerLevel sl) s.tickStorm(sl, k, s.raidFoes(STORM_R + 4));
        }).onEnd((m, t) -> self(m).endStorm());
        stormMove = storm;
        out.add(storm);
        return out;
    }

    /** レイドの仮面の大梟は、構え(予兆の赤が満ちるまで)を今の 6 割に(依頼者の決定 2026-11-26)。落ちてくる物の予兆(落ちる時間で決まる)は変えていない。 */
    public static final float RAID_WINDUP = 0.6F;

    @Override
    public float windupScale() {
        return raid() ? RAID_WINDUP : 1F;
    }
}
