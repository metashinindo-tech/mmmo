package com.mmmo.mob;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.item.ItemEntity;
import com.mmmo.loot.GearGen;
import com.mmmo.economy.Money;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.ApproachGoal;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveGoal;
import com.mmmo.mob.status.Statuses;
import com.mmmo.playerclass.Progression;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import net.minecraft.sounds.SoundEvent;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 本作の敵の親(KNOWHOW §9.2 の戦闘の土台)。技は MoveGoal(danmati 方式)、数値は定義(MobDef)と基準表(Baseline)。
 * 反応: 崩しの量(HitGrades)が強靱(PoiseTier)を超えると怯む(4 方向)。短い間に何度も怯む・必殺技を受けるとダウン。
 * 構え(Stance)を合う手段で崩すと、長い隙(崩れ)。パリィされた技は必ず怯む(攻めの構えなら崩れる)。
 * 動き(GeckoLib): 「move」= 待機・歩き・死亡、「action」= 技と反応(名前は技の anim と REACTIONS。tools/gen_mobs.py が作る)。
 * 入る経路と解く経路は対: 怯み・ダウン・崩れは tick で数え、0 で解ける。構えは技の終わり・中断で解く(MoveGoal)。
 */
public abstract class MmmoMob extends Monster implements GeoEntity {

    /** 反応の長さ(tick)。tools/gen_mobs.py の FLINCH_TICKS などと同じ値にする(GameTest が動きの長さと突き合わせる)。 */
    /** ボスの体の大きさの倍率(依頼者の決定 2026-11-13: 二回り = 1.5 倍)。体の絵・当たり判定・技の範囲(赤いエリア)・エフェクトに掛ける。 */
    public static final double BOSS_GROW = 1.5;
    /** カルムの雑魚と精鋭(人型を除く)の大きさの倍率(依頼者の指示 2026-11-14: 2 倍。当たり判定・技の範囲・エフェクト)。 */
    public static final double CALM_GROW = 2.0;

    public static final int FLINCH_TICKS = 10, DOWN_TICKS = 40, BREAK_TICKS = 60;
    /** パリィされた時の怯み(普通の怯みより長い。反撃の好機)。 */
    public static final int PARRY_FLINCH_TICKS = 20;
    /** ダウン・崩れの間に受ける傷の倍率。 */
    public static final float DOWN_DAMAGE_MULT = 1.3F, BREAK_DAMAGE_MULT = 1.5F;
    /** 守りの構えの間、正面から受ける傷の倍率(強攻撃で崩れる)。 */
    public static final float GUARD_FRONT_MULT = 0.25F;
    /** 正面とみなす広さ(向きの内積)。 */
    public static final double FRONT_DOT = 0.3;
    /** 最後に崩しを受けてから強靱が戻るまで(tick)。 */
    public static final int POISE_REGEN_DELAY = 60;
    /** この間(tick)に FLINCH_CHAIN_DOWN 回怯むとダウン。 */
    public static final int FLINCH_CHAIN_WINDOW = 100, FLINCH_CHAIN_DOWN = 3;
    /** 反応の動きの名前。 */
    /** 歩きの速さの均し(1 tick ごとに、測った速さへこの割合だけ寄せる)。 */
    private static final double GAIT_SPEED_SMOOTH = 0.5;
    private double gaitSpeed;
    private Gaits.Gait gait;

    public static final List<String> REACTIONS = List.of("flinch_front", "flinch_back", "flinch_left", "flinch_right", "down", "break");

    private static final EntityDataAccessor<Integer> STANCE = SynchedEntityData.defineId(MmmoMob.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(MmmoMob.class, EntityDataSerializers.INT);
    /** 今流している技・反応の動きと、始めた時刻(ゲーム内の時刻の下位 31 ビット)。部位の位置を両側で同じに計算するため(mob/parts)。 */
    private static final EntityDataAccessor<String> ACTION = SynchedEntityData.defineId(MmmoMob.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ACTION_AT = SynchedEntityData.defineId(MmmoMob.class, EntityDataSerializers.INT);
    /** 溜めの変化(BossStyle.holds): 動きを止める所(動きを始めてからの tick)× 256 + 止める長さ。0 = 止めない。 */
    private static final EntityDataAccessor<Integer> ACTION_HOLD = SynchedEntityData.defineId(MmmoMob.class, EntityDataSerializers.INT);
    /** 構えの再生の速さ(ボスの型・構えの縮め): 構えの終わり(動きを始めてからの tick。溜めの変化の分は含めない)× 256 + 速さ × 100。0 = そのまま。 */
    private static final EntityDataAccessor<Integer> ACTION_PACE = SynchedEntityData.defineId(MmmoMob.class, EntityDataSerializers.INT);
    /** 歩いている扱いにする速さ(ブロック/tick。部位の位置を歩きの表から引く)。 */
    public static final double PART_WALK_SPEED = 0.03;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ArrayDeque<Long> flinchTimes = new ArrayDeque<>();
    protected MoveGoal moveGoal;
    private float poise = -1F, moveArmor;
    private long lastPoiseHit;
    private int flinch, down, broken;
    private boolean statsDirty = true;
    /** 技の間だけ覚えておく物(一度だけ当てる印・向き・場所)。技を始める時に消す。 */
    private final Set<String> marks = new java.util.HashSet<>();
    private Vec3 moveVec = Vec3.ZERO;

    protected MmmoMob(EntityType<? extends MmmoMob> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    /** 実体の種類の名前(定義・技の時刻・動きのファイルの名前)。 */
    public abstract String kindId();

    /** 技の一覧。両側で呼ばれる(クライアントでは動きの名前を集めるためだけ)。副作用を持たせない。 */
    protected abstract List<Move> buildMoves();

    /** 打撃演出と弾の色。 */
    public int hitColor() {
        return 0xFF6A4A;
    }

    /** 当たった時の材質の音(打撃演出の重ねる音)。既定は肉。 */
    public HitMaterial hitMaterial() {
        return HitMaterial.FLESH;
    }

    /** 種ごとの攻略の答え(受ける傷の倍率)。既定は 1。 */
    protected float weakness(DamageSource source) {
        return 1F;
    }

    /** 好む間合い(ブロック): 近すぎたら下がり、遠すぎたら詰める。間は回り込む。 */
    public double preferredMin() {
        return 1.5;
    }

    public double preferredMax() {
        return 3.0;
    }

    /** 立ちたい所(仲間の前・後ろ、相手の裏など)。ここから離れている間は、間合いより先にここへ行く(ai/ApproachGoal)。null = 無し。 */
    @Nullable
    public Vec3 holdSpot() {
        return null;
    }

    public static AttributeSupplier.Builder baseAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.ATTACK_DAMAGE, 2)
                .add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 24);
    }

    /** 狙いを自分の決まりで決める敵か(音で探す仮面の梟など)。true なら敵視(mob/Aggro)を使わない。 */
    public boolean targetsByOwnRules() {
        return false;
    }

    public MobDef def() {
        return MobDefs.of(kindId());
    }

    // ---- 大きさの統一(依頼者の指示 2026-11-17: 雑魚はプレイヤーと同じくらい、精鋭は少し大きく、ボスはとても大きく)

    /** 目安の大きさ(ブロック。高さと横幅 × SIZE_WIDTH の大きい方)。 */
    public static final double MINION_SIZE = 1.8, ELITE_SIZE = 2.6, BOSS_SIZE = 6.5, SIZE_WIDTH = 1.25;
    /** 倍率の上下(雑魚・精鋭)と、ボスの上限。ボスは小さくしない。 */
    public static final double SIZE_MIN = 0.6, SIZE_MAX = 2.5, BOSS_SIZE_MAX = 3.0;
    private static final net.minecraft.resources.ResourceLocation SIZE_ID = com.mmmo.Mmmo.id("mob_size");

    /** 部屋に収める倍率の上限(0 = 無し。ダンジョンの部屋で出した時に決める。保存する)。 */
    private double sizeCap;

    /**
     * 体を幅 maxWidth・高さ maxHeight(ブロック)の中に収める(大きさの倍率に上限を掛ける。小さい種類は大きくしない)。
     * 出す前(世界に足す前)に呼ぶ。収めた後の {幅, 高さ} を返す。
     */
    public double[] fitTo(double maxWidth, double maxHeight) {
        var dims = getType().getDimensions();
        MobDef d = def();
        double s = d == null ? 1 : sizeScaleFor(dims.width(), dims.height(), d.role());
        double cap = Math.min(maxWidth / Math.max(0.1, dims.width()), maxHeight / Math.max(0.1, dims.height()));
        if (s > cap) sizeCap = Math.max(SIZE_MIN, cap);
        double f = sizeCap > 0 ? Math.min(s, sizeCap) : s;
        return new double[] {dims.width() * f, dims.height() * f};
    }

    /** 種類の大きさと役目から、掛ける倍率(純関数)。 */
    public static double sizeScaleFor(float width, float height, com.mmmo.core.balance.MobRole role) {
        double base = Math.max(height, width * SIZE_WIDTH);
        if (base <= 0) return 1;
        return switch (role) {
            case BOSS -> net.minecraft.util.Mth.clamp(BOSS_SIZE / base, 1.0, BOSS_SIZE_MAX);
            case ELITE -> net.minecraft.util.Mth.clamp(ELITE_SIZE / base, SIZE_MIN, SIZE_MAX);
            default -> net.minecraft.util.Mth.clamp(MINION_SIZE / base, SIZE_MIN, SIZE_MAX);
        };
    }

    /** 大きさの倍率を外す(GameTest で技の範囲そのものを確かめる時)。 */
    public void resetSize() {
        var a = getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
        if (a != null) a.removeModifier(SIZE_ID);
    }

    /** 技を選ぶ時の相手までの間合い(ブロック。大きさの倍で割る。ai/MoveGoal)。場の外から場の中へ届かせるボスが変える(灰に沈む王。2026-12-08)。 */
    public double moveRange(LivingEntity target) {
        return distanceTo(target) / Math.max(0.1, sizeScale());
    }

    /** 今の大きさの倍率(技の届く範囲・予兆の範囲・技のエフェクトもこれだけ広げる)。 */
    public double sizeScale() {
        return getScale();
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level().isClientSide) return;
        var a = getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
        MobDef d = def();
        if (a == null || d == null) return;
        var dims = getType().getDimensions();
        double s = sizeScaleFor(dims.width(), dims.height(), d.role());
        if (sizeCap > 0) s = Math.min(s, sizeCap);
        a.removeModifier(SIZE_ID);
        if (Math.abs(s - 1) > 1e-4) a.addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(SIZE_ID, s - 1,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    public MoveGoal moveGoal() {
        return moveGoal;
    }

    // ---- 目標

    @Override
    protected void registerGoals() {
        moveGoal = new MoveGoal(this, new java.util.ArrayList<>(buildMoves()));
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, moveGoal);
        goalSelector.addGoal(2, new ApproachGoal(this));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ---- 数値

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STANCE, Stance.NONE.ordinal());
        builder.define(LEVEL, 1);
        builder.define(ACTION, "");
        builder.define(ACTION_AT, 0);
        builder.define(ACTION_HOLD, 0);
        builder.define(ACTION_PACE, 0);
    }

    public int mobLevel() {
        return entityData.get(LEVEL);
    }

    /** レベルを決める(出現表)。数値を付け直し、体力は満タンにする。 */
    public void setMobLevel(int level) {
        entityData.set(LEVEL, Math.max(1, level));
        applyStats(true);
    }

    /** 他の敵が呼び出した子(女王蜘蛛の子など)。倒しても報酬を出さない(呼ばせて狩り続ける稼ぎを止める。保存する)。 */
    private boolean summoned;

    public boolean summoned() {
        return summoned;
    }

    public void setSummoned(boolean value) {
        summoned = value;
    }

    /** 目標を後から足す(砦の防衛戦の旗へ向かう行進: world/FortDefense。2026-11-25)。 */
    public void addExtraGoal(int priority, net.minecraft.world.entity.ai.goal.Goal goal) {
        goalSelector.addGoal(priority, goal);
    }

    /** 狙いを自分で選ぶ目標(叩かれた相手・近くのプレイヤー)を外す(死霊術師が起こした者。狙いは持ち主側が決める)。 */
    public void clearTargetGoals() {
        targetSelector.removeAllGoals(g -> true);
    }

    /** 取り巻きが呼ばれた時に素材を落とす割合(落とし物の表の確率にさらに掛かる。依頼者の選択 2026-12-14「13体全部に足す」の「取り巻きも少し」。0.25 は私の判断)。 */
    public static final float SUMMONED_DROP = 0.25F;

    /** 呼ばれた子でも、SUMMONED_DROP の割合で素材を落とす敵か(ボスの取り巻き: 角甲虫・楽団・灰の頁)。 */
    protected boolean dropsWhenSummoned() {
        return false;
    }

    /** 呼ばれた子は、素材(落とし物の表)も落とさない(dropsWhenSummoned の敵は SUMMONED_DROP の割合で落とす)。 */
    @Override
    protected boolean shouldDropLoot() {
        if (summoned) return dropsWhenSummoned() && random.nextFloat() < SUMMONED_DROP && super.shouldDropLoot();
        return super.shouldDropLoot();
    }

    /** 人数の補正に使う人数(出した時に決まり、その後は変えない。保存する)。 */
    private int partySize = 1;

    public int partySize() {
        return partySize;
    }

    /** 人数の補正の人数を決める(出現の時に 1回。Parties.sizeOf)。最大体力を付け直し、体力は満タンにする。 */
    public void setPartySize(int players) {
        partySize = Math.max(1, Math.min(com.mmmo.party.PartyBook.MAX, players));
        applyStats(true);
    }

    /** 最初にプレイヤーが当てた時に、その人の組の人数で体力を付け直す(野の狩場。依頼者の決定 2026-11-26)。 */
    private boolean partyOnHit;

    public void partyOnFirstHit() {
        partyOnHit = true;
    }

    public boolean waitsPartyOnHit() {
        return partyOnHit;
    }

    /** 最初の一撃: 当てた人の組の人数にする(体力の割合は保つ)。 */
    private void takePartyFrom(Entity attacker) {
        ServerPlayer p = attacker instanceof ServerPlayer sp ? sp
                : attacker instanceof net.minecraft.world.entity.OwnableEntity o && o.getOwner() instanceof ServerPlayer sp ? sp : null;
        if (p == null || p.isSpectator()) return;
        partyOnHit = false;
        int n = Math.max(1, Math.min(com.mmmo.party.PartyBook.MAX, com.mmmo.party.Parties.sizeOf(java.util.List.of(p))));
        if (n != partySize) {
            partySize = n;
            applyStats(false);
        }
    }

    /** 定義とレベルから能力値を付ける(基本値。保存されるが、入るたびに今の定義で付け直す)。 */
    public void applyStats(boolean fill) {
        MobDef d = def();
        float ratio = getMaxHealth() > 0 ? getHealth() / getMaxHealth() : 1F;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(Baseline.mobHp(d.role(), mobLevel()) * d.hpScale() * Baseline.partyHp(Baseline.data(), d.role(), partySize));
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(Baseline.mobAttack(d.role(), mobLevel()) * d.atkScale());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(d.speed());
        setHealth(fill ? getMaxHealth() : Math.max(1F, getMaxHealth() * ratio));
        poise = d.tier().poise;
        statsDirty = false;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type, @Nullable SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, type, data);
        if (entityData.get(LEVEL) <= 1) entityData.set(LEVEL, def().level());
        applyStats(true);
        return out;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MmmoLevel", mobLevel());
        tag.putInt("MmmoParty", partySize);
        if (sizeCap > 0) tag.putDouble("MmmoSizeCap", sizeCap);
        if (summoned) tag.putBoolean("MmmoSummoned", true);
        if (partyOnHit) tag.putBoolean("MmmoPartyOnHit", true);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("MmmoLevel")) entityData.set(LEVEL, tag.getInt("MmmoLevel"));
        summoned = tag.getBoolean("MmmoSummoned");
        partyOnHit = tag.getBoolean("MmmoPartyOnHit");
        sizeCap = tag.getDouble("MmmoSizeCap");
        if (tag.contains("MmmoParty")) partySize = Math.max(1, Math.min(com.mmmo.party.PartyBook.MAX, tag.getInt("MmmoParty")));
        statsDirty = true;
    }

    @Override
    protected int getBaseExperienceReward() {
        return 0;
    }

    // ---- 状態

    public Stance stance() {
        return Stance.byId(entityData.get(STANCE));
    }

    public void setStance(Stance s) {
        if (!level().isClientSide) entityData.set(STANCE, s.ordinal());
    }

    public void setMoveArmor(float a) {
        moveArmor = Math.max(0F, a);
    }

    public float poise() {
        return poise;
    }

    public boolean flinching() {
        return flinch > 0;
    }

    public boolean isDown() {
        return down > 0;
    }

    public boolean isBroken() {
        return broken > 0;
    }

    /** 怯み・ダウン・崩れの最中か。 */
    public boolean incapacitated() {
        return flinch > 0 || down > 0 || broken > 0;
    }

    /** 技を出せるか(反応の最中・凍結・スタンでは出せない)。 */
    public boolean canAct() {
        return !incapacitated() && !Statuses.immobilized(this);
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || incapacitated() || hasEffect(ModEffects.STUN);
    }

    /** 最後に咆哮を鳴らした時刻(mob/Roars)。 */
    private long lastRoar = Long.MIN_VALUE;

    /** 今、咆哮を鳴らして良いか(gap tick 以内に鳴らしていれば false)。良ければ「鳴らした」と記す。 */
    public boolean roarNow(int gap) {
        long now = level().getGameTime();
        if (lastRoar != Long.MIN_VALUE && now - lastRoar < gap) return false;
        lastRoar = now;
        return true;
    }

    /** 咆哮は済んだ事にする(レイドの登場の帯が鳴らす時)。 */
    public void markRoared() {
        lastRoar = level().getGameTime();
    }

    /** ボスは、初めてプレイヤーを狙った時に 1 回吠える(mob/Roars)。 */
    @Override
    public void setTarget(@javax.annotation.Nullable LivingEntity target) {
        super.setTarget(target);
        if (target instanceof Player && lastRoar == Long.MIN_VALUE && !level().isClientSide && !isNoAi()
                && def().role() == com.mmmo.core.balance.MobRole.BOSS) Roars.play(this, Roars.FIRST_VOLUME);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (parts != null && parts.length > 0) updateParts();
        if (level().isClientSide) return;
        if (statsDirty) applyStats(false);
        if (flinch > 0) flinch--;
        if (down > 0) down--;
        if (broken > 0) broken--;
        if (incapacitated()) getNavigation().stop();
        if (poise < def().tier().poise && level().getGameTime() - lastPoiseHit > POISE_REGEN_DELAY) poise = def().tier().poise;
    }

    // ---- 傷と反応

    /** プレイヤーが与えた傷では、マイクラの傷の声(entity.hostile.hurt など)を鳴らさない。当たりの音は手本に似せた音(HitSounds.onMonster)だけにする(依頼者の指示 2026-11-26)。 */
    @Override
    protected void playHurtSound(DamageSource source) {
        if (source.getEntity() instanceof net.minecraft.world.entity.player.Player) return;
        super.playHurtSound(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isInvulnerableTo(source)) return super.hurt(source, amount);
        // 構え崩し(合う手段): 守り・溜め → スキル。崩してから傷を数える(崩れの倍率が乗る)
        Entity attacker = source.getEntity();
        if (partyOnHit && attacker != null) takePartyFrom(attacker);
        // 守りと溜めの構えはスキルで崩す(強攻撃の廃止で守りもスキルへ: 依頼者の決定 2026-11-12)
        if ((stance() == Stance.GUARD || stance() == Stance.CHARGE) && HitGrades.isSkill(source)) breakStance(attacker);
        // 弱点・崩れ・ダウンは攻める側の補正(足し算: DamageSum。依頼者の決定 2026-11-25)
        double add = weakness(source) - 1;
        if (broken > 0) add += BREAK_DAMAGE_MULT - 1;
        else if (down > 0) add += DOWN_DAMAGE_MULT - 1;
        else if (stance() == Stance.GUARD && attacker != null && fromFront(attacker.position())) amount *= GUARD_FRONT_MULT;   // 敵の構えは決まり(掛け算)
        if (broken <= 0 && down <= 0) amount *= com.mmmo.mob.ai.BossTraits.hurtMult(this, source);   // ボスの型の持ち味: 正面の守り
        if (add != 0) com.mmmo.combat.DamageSum.out(this, source, add);
        boolean ok = super.hurt(source, amount);
        if (ok && isAlive()) react(source);
        if (ok) com.mmmo.mob.ai.BossTraits.afterHurt(this, source);   // ボスの型の持ち味: 返し
        return ok;
    }

    private void react(DamageSource source) {
        HitGrade grade = HitGrades.of(source);
        float dmg = HitGrades.poiseDamage(grade);
        float absorbed = Math.min(moveArmor, dmg);
        moveArmor -= absorbed;
        dmg -= absorbed;
        poise -= dmg;
        lastPoiseHit = level().getGameTime();
        if (down > 0 || broken > 0) return;
        PoiseTier tier = def().tier();
        if (grade == HitGrade.ULTIMATE && (tier == PoiseTier.SOLDIER || tier == PoiseTier.HEAVY)) {
            down();
            return;
        }
        if (poise <= 0 && tier.flinches) {
            poise = tier.poise;
            long now = level().getGameTime();
            flinchTimes.addLast(now);
            while (!flinchTimes.isEmpty() && now - flinchTimes.peekFirst() > FLINCH_CHAIN_WINDOW) flinchTimes.removeFirst();
            if (flinchTimes.size() >= FLINCH_CHAIN_DOWN) {
                flinchTimes.clear();
                down();
            } else {
                flinch(directionOf(source), FLINCH_TICKS);
            }
        }
    }

    /** 攻撃してきた向き(front / back / left / right)。 */
    public String directionOf(DamageSource source) {
        Vec3 from = source.getSourcePosition();
        if (from == null && source.getEntity() != null) from = source.getEntity().position();
        if (from == null) return "front";
        Vec3 f = Vec3.directionFromRotation(0F, yBodyRot);
        Vec3 to = new Vec3(from.x - getX(), 0, from.z - getZ());
        if (to.lengthSqr() < 1.0E-6) return "front";
        to = to.normalize();
        double dot = f.dot(to), cross = f.x * to.z - f.z * to.x;
        if (dot >= 0.5) return "front";
        if (dot <= -0.5) return "back";
        return cross > 0 ? "right" : "left";
    }

    /** その位置が正面か。 */
    public boolean fromFront(Vec3 pos) {
        Vec3 f = Vec3.directionFromRotation(0F, yBodyRot);
        Vec3 to = new Vec3(pos.x - getX(), 0, pos.z - getZ());
        return to.lengthSqr() < 1.0E-6 || f.dot(to.normalize()) >= FRONT_DOT;
    }

    /** 怯む(技を止める)。 */
    public void flinch(String dir, int ticks) {
        if (moveGoal != null) moveGoal.interrupt();
        flinch = Math.max(flinch, ticks);
        getNavigation().stop();
        playAction("flinch_" + dir);
    }

    /** ダウン(倒れて動けない。受ける傷が増える)。 */
    public void down() {
        if (moveGoal != null) moveGoal.interrupt();
        flinch = 0;
        down = DOWN_TICKS;
        setStance(Stance.NONE);
        getNavigation().stop();
        playAction("down");
    }

    /** 構え崩し(長い隙。受ける傷が大きく増える)。 */
    public void breakStance(@Nullable Entity by) {
        if (moveGoal != null) moveGoal.interrupt();
        flinch = 0;
        down = 0;
        broken = BREAK_TICKS;
        setStance(Stance.NONE);
        getNavigation().stop();
        playAction("break");
        if (level() instanceof ServerLevel sl) HitFeel.play(sl, by, this, position().add(0, getBbHeight() * 0.7, 0), HitGrade.ULTIMATE, 0xFFE27A);
        if (by instanceof ServerPlayer p) p.displayClientMessage(Component.translatable("mmmo.stance_break"), true);
    }

    /** プレイヤーが技をパリィした。攻めの構えなら崩れ、それ以外は長めに怯む(王・不屈は技が止まるだけ)。 */
    public void onParried(ServerPlayer by, Move move) {
        if (stance() == Stance.ATTACK) {
            breakStance(by);
            return;
        }
        if (def().tier().flinches) flinch("front", PARRY_FLINCH_TICKS);
        else if (moveGoal != null) moveGoal.interrupt();
    }

    /** 描く時の模型の倍率(client/mob/MmmoMobRenderer が足元を中心に掛ける。当たりの大きさは変えない)。 */
    public float renderScale() {
        return 1F;
    }

    /** 技を始めた時。技の間の覚えを消す(子は super を呼んでから音などを足す)。 */
    public void onMoveStart(Move move) {
        marks.clear();
        moveVec = Vec3.ZERO;
    }

    /** ダンジョンの波で出された直後に呼ばれる(ボスは咆哮で登場する)。 */
    public void onDungeonSpawn() {}

    /** 技の間に一度だけ: 初めてなら true。 */
    public boolean markOnce(String key) {
        return marks.add(key);
    }

    /** 技の間だけ覚えておく向き・場所。 */
    public Vec3 moveVec() {
        return moveVec;
    }

    public void setMoveVec(Vec3 v) {
        moveVec = v;
    }

    /** 倒れた時は「敵が倒れる」音(依頼者 2026-12-02「28,29,30いれて」。置き換え: 2026-11-26 の「倒れた音なし」)。マイクラ本来の倒れた声は鳴らさない。 */
    @Override
    protected SoundEvent getDeathSound() {
        return com.mmmo.core.registry.ModSounds.MOB_FALL.get();
    }

    public SoundEvent deathSoundForTest() {
        return getDeathSound();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide) return;
        Entity killer = source.getEntity();
        if (!(killer instanceof ServerPlayer player) && getKillCredit() instanceof ServerPlayer credit) killer = credit;
        if (killer instanceof ServerPlayer player && !summoned) rewardParty(player);
    }

    /** 倒した報酬を、player と近くの仲間へ渡す(金の鶏は爆ぜた時にも呼ぶ: GoldenChicken)。 */
    protected void rewardParty(ServerPlayer player) {
        // 経験値とヴェルは近くの仲間の全員へ全額、落とし物は 1人ずつ別に抽選(指示書「戦利品は個人別、経験値はパーティ全員に全額」)
        java.util.List<ServerPlayer> members = com.mmmo.party.Parties.sharing(player);
        double share = Baseline.data().party().share(members.size());   // 仲間と組んだ時は 1 人の経験値と落とし物を少し下げる(2026-11-15)
        int twice = com.mmmo.desaria.Breaks.kills(player, this);   // デザリアの決まり破り「死の継承」(武器): 倒した本人は 2 回分
        for (ServerPlayer member : members) for (int i = member == player ? twice : 1; i > 0; i--) reward(member, share);
        // デザリアの権能「誓約」(武器): 倒した人を指名していた人も倒した扱い(仲間で既に貰った人は除く)
        for (ServerPlayer sworn : com.mmmo.desaria.BreakWishes.sworn(player)) if (!members.contains(sworn)) reward(sworn, 1.0);
    }

    /** 経験値の倍率(基準表の値に掛ける。普通の敵は 1。金の鶏は倒す 50・爆ぜる 20)。 */
    protected double expScale() {
        return 1.0;
    }

    /** 遺跡の敵の印: 経験値の割合(負 = ふつうの敵)。遺跡の敵はヴェルも品も落とさず、報酬は袋だけ(依頼者の決定 2026-12-25。割合は Ruins.EXP_SHARE)。 */
    private double bagExp = -1;

    public void setBagOnly(double expShare) {
        bagExp = expShare;
    }

    /** 品とヴェルを直接は落とさない敵か(変遷する遺跡)。 */
    public boolean bagOnly() {
        return bagExp >= 0;
    }

    /** レベル差の報酬の倍率(経験値・ヴェル・装備・強化石。灰に沈む王は外す: SunkenAshKing)。 */
    public double levelFactor(int playerLevel) {
        return Baseline.rewardFactor(playerLevel, mobLevel());
    }

    /** 倒した報酬を 1人へ渡す(格下狩りの倍率は、その人のレベルで決める)。 */
    private void reward(ServerPlayer player, double share) {
        MobDef d = def();
        int pl = Progression.get(player).level();
        // 補正は足し算(依頼者の決定 2026-11-25。DamageSum.sum)。格下狩りと分配は決まり(掛け算)
        long exp = Math.round(com.mmmo.mob.AshvelBossExp.baseExp(this, d) * expScale() * levelFactor(pl) * share * (bagOnly() ? bagExp : 1)
                * com.mmmo.combat.DamageSum.sum(com.mmmo.loot.GearIds.xpScale(player), com.mmmo.world.event.WorldEvents.expScale(player), com.mmmo.economy.TownServices.blessScale(player),
                        com.mmmo.casino.Casino.expScale(player), com.mmmo.party.Clans.perkScale(player), com.mmmo.craft.Meals.expScale(player)));
        if (exp > 0) Progression.addExp(player, exp, false);
        if (!bagOnly()) Money.add(player, Math.round(Baseline.mobVel(Baseline.data(), d.role(), mobLevel()) * levelFactor(pl)
                * com.mmmo.combat.DamageSum.sum(com.mmmo.desaria.Desarias.velScale(player), com.mmmo.quirk.Quirks.velScale(player), com.mmmo.loot.GlacieBossCards.velScale(player),
                        com.mmmo.party.Clans.perkScale(player))));   // クランの特典(2026-11-23)
        com.mmmo.party.Clans.onKill(player, d.role());
        com.mmmo.desaria.Desarias.onKill(player);
        com.mmmo.npc.Affinity.onKill(player, Variants.countsAs(this));
        com.mmmo.guild.Guild.onKill(player, Variants.countsAs(this));
        if (bagOnly()) {   // 遺跡: 品は袋からだけ
            if (d.role() == com.mmmo.core.balance.MobRole.ELITE) com.mmmo.quest.Secrets.onElite(player);
            return;
        }
        // 装備の落とし物(確率とレア度は基準表。場所の表があればその品。その人だけが拾える)
        // Lv51 以上の敵(灰都のダンジョンとボス)は落とす割合と数を増やす(loot/AshvelGear。依頼者の決定 2026-12-09)
        for (int piece = com.mmmo.loot.AshvelGear.pieces(d.role(), mobLevel()); piece > 0; piece--) {
            ItemStack gear = GearGen.dropAt(Baseline.data(), d.role(), mobLevel(), Progression.get(player).classId(), levelFactor(pl) * share * com.mmmo.loot.AshvelGear.scale(d.role(), mobLevel())
                    * com.mmmo.combat.DamageSum.sum(com.mmmo.desaria.Desarias.dropScale(player), com.mmmo.loot.GearIds.lootScale(player), com.mmmo.economy.TownServices.blessScale(player),
                            com.mmmo.casino.Casino.dropScale(player), com.mmmo.party.Clans.perkScale(player)), getX(), getY(), getZ(), getRandom());
            if (!gear.isEmpty()) {
                ItemEntity item = spawnAtLocation(gear);
                com.mmmo.loot.OwnDrops.mark(item, player);
            }
        }
        if (d.role() == com.mmmo.core.balance.MobRole.ELITE) com.mmmo.quest.Secrets.onElite(player);   // 隠し依頼(精鋭狩り)
        com.mmmo.craft.RecipeBooks.onKill(player, d.role(), position());   // 製作のレシピ書(地域の精鋭とボス)
        // ダンジョンの鍵(入口の近くの敵)と、ダンジョンの主の証(依頼者の指示 2026-11-15。world/DungeonKeys。その人だけが拾える)
        {
            boolean inDungeon = getTags().contains(com.mmmo.world.DungeonRun.TAG);
            ItemStack key = com.mmmo.world.DungeonKeys.keyDrop(com.mmmo.world.GateGuards.keyRole(this, d.role()), getX(), getZ(), inDungeon, getRandom());   // ダンジョンの入口の番は精鋭の割合(2026-12-01)
            if (!key.isEmpty()) {
                ItemEntity item = spawnAtLocation(key);
                com.mmmo.loot.OwnDrops.mark(item, player);
            }
            if (inDungeon && d.role() == com.mmmo.core.balance.MobRole.BOSS) {
                String dungeon = null;
                for (com.mmmo.world.DungeonSite s : com.mmmo.world.Dungeons.ALL) if (s.inside(getBlockX(), getY(), getBlockZ())) dungeon = s.id();
                if (dungeon != null && com.mmmo.core.registry.ModItems.DUNGEON_TOKENS.containsKey(dungeon)) {
                    ItemEntity item = spawnAtLocation(new ItemStack(com.mmmo.world.DungeonKeys.token(dungeon)));
                    com.mmmo.loot.OwnDrops.mark(item, player);
                }
            }
        }
        // ミシック(ボスだけ。ふつうの落とし物とは別。その人だけが拾える)
        if (d.role() == com.mmmo.core.balance.MobRole.BOSS) {
            ItemStack mythic = com.mmmo.loot.Mythic.bossDrop(Baseline.data(), Progression.get(player).classId(), mobLevel(), getRandom());
            if (!mythic.isEmpty()) {
                ItemEntity item = spawnAtLocation(mythic);
                com.mmmo.loot.OwnDrops.mark(item, player);
            }
        }
        // 強化石(確率は基準表。その人だけが拾える)
        if (com.mmmo.loot.Enhance.stoneDrops(Baseline.data(), d.role(), levelFactor(pl), getRandom())) {
            ItemEntity stone = spawnAtLocation(new ItemStack(com.mmmo.core.registry.ModItems.ENHANCE_STONE.get()));
            com.mmmo.loot.OwnDrops.mark(stone, player);
        }
    }

    // ---- 動き(GeckoLib)

    /** 技・反応の動きを始める(サーバーから呼ぶと全員に届く)。 */
    public void playAction(String anim) {
        if (level().isClientSide) return;
        triggerAnim("action", anim);
        entityData.set(ACTION, anim);
        entityData.set(ACTION_AT, (int) (level().getGameTime() & 0x7FFFFFFF));
    }

    // ---- 溜めの変化(2026-11-30。mob/ai/BossStyle.holds)

    @Nullable
    private com.mmmo.mob.ai.Move holdMove;
    private int holdFrom, holdLen;
    /** 止めている間の動きの速さ(わずかに震える)。 */
    public static final double HOLD_RATE = 0.05;

    /** 今の技の構えを、from tick の所で len tick 止める(move = null で解く)。技を始める前(playAction の前)に呼ぶ。 */
    public void setHold(@Nullable com.mmmo.mob.ai.Move move, int from, int len) {
        holdMove = len > 0 ? move : null;
        holdFrom = from;
        holdLen = holdMove != null ? len : 0;
        if (!level().isClientSide) entityData.set(ACTION_HOLD, holdMove != null ? (from << 8) | Math.min(255, len) : 0);
    }

    /** その技の構えを伸ばす長さ(今の技でなければ 0)。 */
    public int holdTicks(@Nullable com.mmmo.mob.ai.Move move) {
        return move != null && move == holdMove ? holdLen : 0;
    }

    public int holdFrom() {
        return holdFrom;
    }

    /** クライアント: 技の動きの再生の速さ(止める間だけ HOLD_RATE。構えの間はボスの型の速さ)。 */
    public double actionRate() {
        int h = entityData.get(ACTION_HOLD), p = entityData.get(ACTION_PACE), age = partTick();
        int from = h >>> 8, len = h & 0xFF;
        if (h != 0 && age >= from && age < from + len) return HOLD_RATE;
        if (p != 0 && age < (p >>> 8) + (h != 0 ? len : 0)) return (p & 0xFF) / 100.0;
        return 1.0;
    }

    // ---- ボスの型の技の性質(2026-11-30。mob/ai/BossStyle の windup・recover・area)

    /** 今の技に型の性質を使うか(自分で選んだ技を始めた時に立つ。試験の force で出した技・技の外は使わない: 表の時刻どおり)。 */
    private boolean styleOn;
    @Nullable
    private com.mmmo.mob.ai.BossStyle styleCache;
    private boolean styleLoaded;

    @Nullable
    private com.mmmo.mob.ai.BossStyle style() {
        if (!styleLoaded) {
            styleCache = com.mmmo.mob.ai.BossStyle.of(kindId());
            styleLoaded = true;
        }
        return styleCache;
    }

    public void setStyleOn(boolean on) {
        styleOn = on;
    }

    public boolean styleOn() {
        return styleOn;
    }

    /** ボスの型の持ち味の状態(mob/ai/BossTraits。2026-11-30)。 */
    public final com.mmmo.mob.ai.BossTraits.State traits = new com.mmmo.mob.ai.BossTraits.State();

    public float styleWindup() {
        var s = styleOn && !level().isClientSide ? style() : null;
        return s == null ? 1F : s.windup();
    }

    public float styleRecover() {
        var s = styleOn && !level().isClientSide ? style() : null;
        return s == null ? 1F : s.recover();
    }

    /** 予兆と当たりの範囲の倍(Telegraphs.show と Moves.foesIn が同じに掛ける)。 */
    public float areaScale() {
        var s = styleOn && !level().isClientSide ? style() : null;
        return s == null ? 1F : s.area();
    }

    /** 構えの再生の速さを送る(raw = 動きの表の構え、actual = 実際の構え。技を始める前、playAction の前に呼ぶ)。 */
    public void setActionPace(int raw, int actual) {
        if (level().isClientSide) return;
        int rate = actual <= 0 || raw == actual ? 0 : Math.max(1, Math.min(255, Math.round(100F * raw / actual)));
        entityData.set(ACTION_PACE, rate == 0 ? 0 : (Math.min(0xFFFFFF, actual) << 8) | rate);
    }

    public void stopAction() {
        if (level().isClientSide) return;
        stopTriggeredAnim("action", null);
        entityData.set(ACTION, "");
    }

    // ---- 部位の当たり判定(mob/parts。理論書 7.4。部位の表 assets/mmmo/parts/<モブ>.json がある敵だけ)

    @Nullable
    private com.mmmo.mob.parts.MobPart[] parts;
    @Nullable
    private com.mmmo.mob.parts.PartTable.Table partTable;
    /** 今受けている傷がどの部位に当たったか(hurtFromPart の間だけ)。本体の箱なら null。 */
    @Nullable
    private com.mmmo.mob.parts.MobPart hitPart;

    /** 部位を作る(子の組み立ての中で呼ぶ)。表が無ければ何もしない。部位の番号は本体の番号の続き(エンダードラゴンと同じ)。 */
    protected void initParts() {
        com.mmmo.mob.parts.PartTable.Table t = com.mmmo.mob.parts.PartTable.of(kindId());
        if (t == null || t.parts().isEmpty()) return;
        partTable = t;
        parts = new com.mmmo.mob.parts.MobPart[t.parts().size()];
        for (int i = 0; i < parts.length; i++) parts[i] = new com.mmmo.mob.parts.MobPart(this, t.parts().get(i));
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override
    public boolean isMultipartEntity() {
        return parts != null && parts.length > 0;
    }

    @Override
    @Nullable
    public net.neoforged.neoforge.entity.PartEntity<?>[] getParts() {
        return parts;
    }

    public List<com.mmmo.mob.parts.MobPart> bodyParts() {
        return parts == null ? List.of() : List.of(parts);
    }

    /** 部位に当たった傷(MobPart.hurt から)。どの部位かを覚えて、本体の傷として受ける(倍率は weakness で hitPart を見る)。 */
    public boolean hurtFromPart(com.mmmo.mob.parts.MobPart part, DamageSource source, float amount) {
        hitPart = part;
        try {
            return hurt(source, amount);
        } finally {
            hitPart = null;
        }
    }

    /** 今の傷が当たった部位の名前(本体の箱なら null)。 */
    @Nullable
    protected String hitPartId() {
        return hitPart == null ? null : hitPart.partId();
    }

    /** 今の部位の位置の元にする動きと、その中の tick(純粋に状態から決める。両側で同じ)。 */
    public String partAnim() {
        if (isDeadOrDying()) return "death";
        String act = entityData.get(ACTION);
        if (!act.isEmpty() && partTable != null) {
            com.mmmo.mob.parts.PartTable.Anim a = partTable.anims().get(act);
            if (a != null && partTick() <= a.length()) return act;
        }
        return getDeltaMovement().horizontalDistance() > PART_WALK_SPEED ? "walk" : "idle";
    }

    /** 今流している技・反応の動きの名前("" = 無し。クライアントでも同じ)。 */
    public String actionName() {
        return entityData.get(ACTION);
    }

    /** その動きを始めてからの tick。 */
    public int actionTick() {
        return partTick();
    }

    private int partTick() {
        return (int) ((level().getGameTime() & 0x7FFFFFFF) - entityData.get(ACTION_AT));
    }

    /** 部位を、今の動きの表の位置へ動かす(本体の体の向きで回す)。 */
    private void updateParts() {
        if (partTable == null) return;
        String anim = partAnim();
        int tick = isDeadOrDying() ? deathTime : anim.equals(entityData.get(ACTION)) ? partTick() : tickCount;
        float[][] at = partTable.at(anim, tick);
        double yaw = Math.toRadians(yBodyRot);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        for (int i = 0; i < parts.length; i++) {
            com.mmmo.mob.parts.MobPart p = parts[i];
            float[] v = at[i];
            double x = getX() + fx * v[0] + rx * v[1], y = getY() + v[2] - p.getBbHeight() / 2, z = getZ() + fz * v[0] + rz * v[1];
            p.xo = p.getX();
            p.yo = p.getY();
            p.zo = p.getZ();
            p.xOld = p.xo;
            p.yOld = p.yo;
            p.zOld = p.zo;
            p.setPos(x, y, z);
        }
    }

    private RawAnimation anim(String name, boolean loop) {
        String full = "animation." + kindId() + "." + name;
        return loop ? RawAnimation.begin().thenLoop(full) : RawAnimation.begin().thenPlay(full);
    }

    /** カジノの机の上のミニチュア(クライアントだけの飾り。世界には入れない。client/casino/Miniatures): 頭の上の札を出さず、歩きの速さは外から決める。 */
    private boolean miniature;

    public boolean miniature() {
        return miniature;
    }

    /** ミニチュアを 1 tick 進める(speed = 本物の大きさに直した速さ。ブロック/秒)。 */
    public void miniatureTick(double speed) {
        miniature = true;
        gaitSpeed = speed;
        tickCount++;
    }

    /** クライアント側で測った水平の速さ(ブロック/秒。前の tick からの移動を均したもの)。歩きの再生の速さを合わせるのに使う。 */
    public double gaitSpeed() {
        return gaitSpeed;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            double dx = getX() - xo, dz = getZ() - zo;
            gaitSpeed += (Math.sqrt(dx * dx + dz * dz) * 20 - gaitSpeed) * GAIT_SPEED_SMOOTH;
        }
    }

    /** 死に際: 崩れた姿のまま、頭から順に灰になって崩れる(粒はクライアントが出す)。 */
    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (level().isClientSide) com.mmmo.client.ClientHooks.deathAsh(this, deathTime);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation idle = anim("idle", true), walk = anim("walk", true), death = RawAnimation.begin().thenPlayAndHold("animation." + kindId() + ".death");
        List<Gaits.Gait> gaits = Gaits.of(kindId());
        Map<String, RawAnimation> loops = new HashMap<>();
        // 歩容(常歩・速歩・襲歩…)は速さで選び、再生の速さを実際の移動の速さに合わせる(足が地面を滑らない)
        controllers.add(new GaitController<>(this, "move", 5, state -> {
            GaitController<MmmoMob> ctl = (GaitController<MmmoMob>) state.getController();
            if (isDeadOrDying()) {
                ctl.rate(1.0);
                return state.setAndContinue(death);
            }
            String over = loopOverride();
            if (over != null) {
                gait = null;
                ctl.rate(1.0);
                return state.setAndContinue(loops.computeIfAbsent(over, n -> anim(n, true)));
            }
            if (gaits.isEmpty()) {
                ctl.rate(1.0);
                return state.setAndContinue(state.isMoving() ? walk : idle);
            }
            if (gaitSpeed < Gaits.STOP_SPEED) {
                gait = null;
                ctl.rate(1.0);
                return state.setAndContinue(idle);
            }
            gait = Gaits.pick(gaits, gaitSpeed, gait);
            ctl.rate(Gaits.rate(gait, gaitSpeed));
            return state.setAndContinue(loops.computeIfAbsent(gait.anim(), n -> anim(n, true)));
        }));
        AnimationController<MmmoMob> action = new GaitController<>(this, "action", 2, state -> PlayState.STOP) {
            @Override
            protected double adjustTick(double tick) {   // 溜めの変化: 止める間は動きを止める(位相を積み上げるので、止めた所から続く)
                rate(actionRate());
                return super.adjustTick(tick);
            }
        };
        Set<String> names = new LinkedHashSet<>(REACTIONS);
        for (Move m : buildMoves()) names.add(m.anim());
        for (String n : names) action.triggerableAnim(n, anim(n, false));
        controllers.add(action);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /** 技の間(cooldown)の倍(レイドの怒りなど)。 */
    public double moveCooldownScale() {
        return 1.0;
    }

    /** テスト用: 狙う相手を決める(目標の選択を待たない)。 */
    public void forceTarget(LivingEntity t) {
        setTarget(t);
    }

    /** 歩容の代わりに流す繰り返しの動き(空を飛ぶ間の fly など。クライアントで毎 tick 聞く)。null なら歩容。 */
    @Nullable
    public String loopOverride() {
        return null;
    }

        /**
     * ボスの技の飾り(2026-11-29。依頼者の指示「レイドを除いた全てのボスの攻撃エフェクトを豪華に」): 構えの「キラーン」・技の出の閃光・
     * 一撃に重ねる光柱や黒煙(mob/fx/MobFx の BOSS_*)。役がボスで、レイドのボスでない物。祭壇・ダンジョンの主(AltarBoss)は別に決める。
     */
    public boolean grandFx() {
        MobDef d = def();
        return d != null && d.role() == com.mmmo.core.balance.MobRole.BOSS && !com.mmmo.world.Raids.isRaidBoss(kindId());
    }

    /** 技のエフェクトの大きさの倍率(ボスは BOSS_GROW)。 */
    public double fxScale() {
        return 1.0;
    }


    /** 技の構え(予兆の赤が満ちるまで)の長さに掛ける倍率(ai/Move.timing)。1 = 表のまま。 */
    public float windupScale() {
        return 1F;
    }
}
