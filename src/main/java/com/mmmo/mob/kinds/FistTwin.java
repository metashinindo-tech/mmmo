package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModSounds;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.skill.summon.FistPose;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.AnimatableManager;

/**
 * 双つの巨き拳(ダンジョンの中ボス。依頼者の指示 2026-11-26「拳は敵モブとして実装、ジョブスキルとしても残しといて」)。
 * 召喚士の専用スキル「巨き拳」(skill/summon/GiantFists)と同じ拳が、持ち主なしで 2 つだけ浮かんで戦う。両方を倒すと終わり。
 * <ul>
 *   <li>出る所(依頼者の決定 2026-11-28。置き換え: 前はカルム・グラシエ・ノクトのダンジョンの中ボス): カルムの剣を持つ巨人の峡谷に夜だけ 2 体 1 組(world/FistNight)</li>
 *   <li>技(依頼者の決定「召喚士と同じ技」): 突き(片方ずつ。パリィ可)・薙ぎ払い(両方で周りを 1 回り。パリィ可)・
 *       叩きつけ(両方。パリィ不可。前の地面に印、地面が割れる)・飛びかかり(両方。パリィ不可。遠い相手に渦の印を付けて飛ぶ)</li>
 *   <li>足した技(依頼者の決定 2026-11-27「両方に入れる」): 連打(突きから始めて左右交互に BARRAGE_PUNCHES 発)・アッパー(片方。浮かせる)・
 *       挟み打ち(両方。前で打ち合わせる)・掴み投げ(片方。パリィ不可。掴んだ相手を持ち上げて地面へ叩きつける。掴まれた相手は動けない。
 *       掴んでいる拳を別のプレイヤーが殴ると放す。依頼者の決定「掴んで持ち上げ叩きつける」)</li>
 *   <li>動き: 拳の姿は FistPose(召喚士と同じ)。敵は予兆を長く: 溜めの部分を WIND tick に引き伸ばす(打つ所から先は同じ速さ)</li>
 *   <li>攻略の答え(私の判断): 叩きつけの後は拳が地面にめり込み STUCK tick 動けず、受ける傷 STUCK_WEAK 倍</li>
 *   <li>組: 2 体は出た時に近い物同士で組む(番号の小さい方が左)。右(1)が足元(二つの拳の真ん中の見えない点)を動かし、左はそれに付く。
 *       両方の技は、始めた方が相手にも同じ姿をさせ、当たりは始めた方だけが出す。片方が倒れると、残った方が自分で足元を動かす</li>
 * </ul>
 * 数値(倍率・溜めの長さ・間合い・待ち)は私の判断の初期値。
 */
public class FistTwin extends MmmoMob {

    public static final String ID = "fist_twin";
    public static final int PINK = 0xE89ED2, DARK = 0x22142A, CRACK = 0x6A2E7A;
    /** 好む間合い(足元から相手まで)・足元の速さ(1 tick。移動の速さの倍)・向きを変える速さ(度 / tick)。 */
    public static final double PREF_DIST = 2.6, ANCHOR_SPEED = 0.9, TURN = 9;
    /** 敵の溜めの長さ(tick。予兆)。 */
    public static final int JAB_WIND = 10, SWEEP_WIND = 12, SLAM_WIND = 14, LUNGE_WIND = 12, UPPER_WIND = 12, CLAP_WIND = 12, GRAB_WIND = 14;
    /** 連打の発数(1 発目は突き)と間(tick)。 */
    public static final int BARRAGE_PUNCHES = 6, BARRAGE_EVERY = 4;
    /** 叩きつけの後に動けない長さ(tick)と、その間に受ける傷の倍率。 */
    public static final int STUCK = 30;
    public static final float STUCK_WEAK = 1.5F;
    /** 叩きつけで止まる FistPose の時刻。 */
    public static final double SLAM_HOLD_AT = 18.5;
    /** 傷の倍率(攻撃力 ×)。 */
    public static final float JAB_ATK = 1.0F, SWEEP_ATK = 1.3F, SLAM_ATK = 1.8F, LUNGE_ATK = 1.5F, RAPID_ATK = 0.45F, UPPER_ATK = 1.4F, CLAP_ATK = 1.6F, GRAB_ATK = 2.2F;
    /** アッパーで浮かせる速さ。 */
    public static final double UPPER_LAUNCH = 0.9;
    /** 組む相手を探す距離。 */
    public static final double PAIR_RANGE = 16;

    private static final EntityDataAccessor<Byte> SLOT = SynchedEntityData.defineId(FistTwin.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Vector3f> ANCHOR = SynchedEntityData.defineId(FistTwin.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> YAW = SynchedEntityData.defineId(FistTwin.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> MOVE = SynchedEntityData.defineId(FistTwin.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> START = SynchedEntityData.defineId(FistTwin.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> AIM = SynchedEntityData.defineId(FistTwin.class, EntityDataSerializers.VECTOR3);

    @Nullable
    private UUID partnerId;
    private boolean paired;
    @Nullable
    private Vec3 anchorO;
    private float yawO;
    /** 自分の技か(相手から写した両方の技は false。当たりは自分の技の時だけ出す)・写した技の終わり(それまで自分の技を出さない)。 */
    private boolean leads;
    private long busyUntil;
    @Nullable
    private Vec3 lastDrawn;
    /** 連打の残りの発数・次の 1 発の時刻・次に打つのが相手か。打った拳と当たりの時刻。 */
    private int barrageLeft;
    private long barrageNext, barrageHitAt = -1;
    private boolean barrageOther;
    @Nullable
    private FistTwin barrageHitter;
    /** 掴んでいる相手(掴み投げ)。 */
    @Nullable
    private UUID grabbed;
    @Nullable
    private Move barrageMove, grabMove;
    /** 出た部屋(ダンジョンの波で出た時だけ。保存しない: ダンジョンの敵は読み込み時に捨てる)。足元はこの中に留め、外の相手は追わず打たない(2026-11-26 の点検で直した)。 */
    @Nullable private com.mmmo.world.DungeonLayout.Room room;
    /** 足元を部屋の壁から離す幅(ブロック)。 */
    public static final double ROOM_MARGIN = 1.5;

    public FistTwin(EntityType<? extends FistTwin> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public int hitColor() {
        return PINK;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SLOT, (byte) 1);
        builder.define(ANCHOR, new Vector3f());
        builder.define(YAW, 0F);
        builder.define(MOVE, (byte) 0);
        builder.define(START, 0);
        builder.define(AIM, new Vector3f());
    }

    // ---- 目標: 技だけ(歩く目標は外す。位置は足元と姿から毎 tick 決める)

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.removeAllGoals(g -> !(g instanceof com.mmmo.mob.ai.MoveGoal) && !(g instanceof net.minecraft.world.entity.ai.goal.FloatGoal));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 形は GeckoLib でなく、召喚士の拳と同じブロックの模型で描く(client/mob/FistTwinRenderer)
    }

    @Override
    public void travel(Vec3 input) {
        // 歩かない(位置は足元と姿から)
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    // ---- 姿

    public int slot() {
        return entityData.get(SLOT);
    }

    public Vec3 anchor() {
        Vector3f v = entityData.get(ANCHOR);
        return new Vec3(v.x, v.y, v.z);
    }

    private void setAnchor(Vec3 a) {
        entityData.set(ANCHOR, new Vector3f((float) a.x, (float) a.y, (float) a.z));
    }

    public float baseYaw() {
        return entityData.get(YAW);
    }

    public FistPose.Move move() {
        return FistPose.Move.of(entityData.get(MOVE));
    }

    public Vec3 aim() {
        Vector3f v = entityData.get(AIM);
        return new Vec3(v.x, v.y, v.z);
    }

    /** 技の溜めの長さ(敵の予兆)と、FistPose の溜めの終わりの時刻。 */
    public static int wind(FistPose.Move m) {
        return switch (m) {
            case JAB -> JAB_WIND;
            case SWEEP -> SWEEP_WIND;
            case SLAM -> SLAM_WIND;
            case LUNGE -> LUNGE_WIND;
            case UPPER -> UPPER_WIND;
            case CLAP -> CLAP_WIND;
            case GRAB -> GRAB_WIND;
            default -> 0;
        };
    }

    public static double anticipation(FistPose.Move m) {
        return switch (m) {
            case JAB, SWEEP -> 3;
            case SLAM -> 13;
            case LUNGE, UPPER -> 4;
            case CLAP -> 5;
            case GRAB -> 2;
            default -> 0;
        };
    }

    /** 技を始めてから e tick の FistPose の時刻(純関数): 溜めを引き伸ばし、叩きつけは地面で STUCK だけ止まる。 */
    public static double poseTime(FistPose.Move m, double e) {
        int w = wind(m);
        double a = anticipation(m);
        if (e < w) return a * e / w;
        double t = a + (e - w);
        if (m == FistPose.Move.SLAM && t > SLAM_HOLD_AT) t = t - SLAM_HOLD_AT < STUCK ? SLAM_HOLD_AT : t - STUCK;
        return t;
    }

    /** 技を始めてから当たりまでの tick(MoveGoal の溜め)と、当たりから終わりまで。 */
    public static int windup(FistPose.Move m) {
        return wind(m) + (int) Math.round(m.hit - anticipation(m));
    }

    public static int recover(FistPose.Move m) {
        return m.length - m.hit + (m == FistPose.Move.SLAM ? STUCK : 0);
    }

    /** 今の姿(手元の向き。大きさは掛けていない)。 */
    public FistPose.Pose pose(float partial) {
        FistPose.Move m = move();
        double e = level().getGameTime() - entityData.get(START) + partial;
        Vec3 anchor = anchor();
        Vec3 local = m == FistPose.Move.LUNGE || m == FistPose.Move.GRAB ? FistPose.toLocal(aim().subtract(anchor).scale(1 / sizeScale()), baseYaw()) : null;
        return FistPose.at(m, slot(), m == FistPose.Move.IDLE ? 0 : poseTime(m, e), tickCount + partial, local);
    }

    /** 拳の真ん中(世界)。 */
    public Vec3 center(float partial) {
        return anchor().add(FistPose.toWorld(pose(partial).pos().scale(sizeScale()), baseYaw()));
    }

    // ---- 描画の補間(クライアント)

    public Vec3 drawAnchor(float partial) {
        Vec3 a = anchor();
        return anchorO == null ? a : anchorO.lerp(a, partial);
    }

    public float drawYaw(float partial) {
        return Mth.rotLerp(partial, yawO, baseYaw());
    }

    // ---- 毎 tick

    @Override
    public void tick() {
        anchorO = anchor();
        yawO = baseYaw();
        super.tick();
        if (!level().isClientSide) serverTick();
        // 位置 = 拳の真ん中(当たり判定の箱の真ん中)
        Vec3 c = center(1F);
        setPos(c.x, c.y - getBbHeight() / 2, c.z);
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) trail();
    }

    private void serverTick() {
        ServerLevel sl = (ServerLevel) level();
        if (!paired) pair(sl);
        FistTwin leader = partner(sl);
        boolean follower = leader != null && slot() == 0;
        // 技が途中で止められたら(怯み・ダウン)、構えへ戻る
        FistPose.Move m = move();
        long e = sl.getGameTime() - entityData.get(START);
        if (m != FistPose.Move.IDLE && (e >= windup(m) + recover(m) || incapacitated() && e < windup(m))) entityData.set(MOVE, (byte) 0);
        barrage(sl);
        carry(sl);
        if (follower) {
            // 左は右の足元に付く(技の向きは自分の技の間は固める)
            setAnchor(leader.anchor());
            if (move() == FistPose.Move.IDLE) entityData.set(YAW, leader.baseYaw());
            return;
        }
        if (move() != FistPose.Move.IDLE) return;
        LivingEntity t = getTarget();
        Vec3 a = anchor();
        if (t != null && t.isAlive() && inRoom(t)) {
            // 相手から PREF_DIST の所へ足元を寄せ、相手を向く
            Vec3 away = Moves.flat(t.position(), a);
            if (away.lengthSqr() < 1e-6) away = new Vec3(0, 0, 1);
            Vec3 want = t.position().add(away.normalize().scale(PREF_DIST * sizeScale()));
            Vec3 d = want.subtract(a).multiply(1, 0, 1);
            double step = getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) * ANCHOR_SPEED;
            if (d.length() > step) d = d.normalize().scale(step);
            a = a.add(d);
            Vec3 look = Moves.flat(a, t.position());
            if (look.lengthSqr() > 1e-6) {
                float to = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90F;
                entityData.set(YAW, baseYaw() + (float) Mth.clamp(Mth.wrapDegrees(to - baseYaw()), -TURN, TURN));
            }
        }
        a = keepIn(a);
        setAnchor(new Vec3(a.x, groundY(sl, a), a.z));
    }

    /** ダンジョンの波で出た時に、出た部屋を覚える(DungeonRun.spawnWave)。 */
    public void confine(com.mmmo.world.DungeonLayout.Room r) {
        room = r;
    }

    /** 相手が出た部屋の中に居るか(部屋が無ければ常に真)。 */
    public boolean inRoom(LivingEntity e) {
        return room == null || room.contains(e.getBlockX(), e.getBlockZ());
    }

    /** 足元を出た部屋の中へ寄せる(主の間の丸い部屋は半径で、他は四角で)。 */
    private Vec3 keepIn(Vec3 a) {
        if (room == null) return a;
        double cx = room.x() + 0.5, cz = room.z() + 0.5;
        if (room.kind() == com.mmmo.world.DungeonLayout.Kind.BOSS) {
            Vec3 d = new Vec3(a.x - cx, 0, a.z - cz);
            double lim = Math.max(0, room.hw() - ROOM_MARGIN);
            return d.length() <= lim ? a : new Vec3(cx, a.y, cz).add(d.normalize().scale(lim));
        }
        double hx = Math.max(0, room.hw() - ROOM_MARGIN), hz = Math.max(0, room.hd() - ROOM_MARGIN);
        return new Vec3(Mth.clamp(a.x, cx - hx, cx + hx), a.y, Mth.clamp(a.z, cz - hz, cz + hz));
    }

    /** 足元の地面の高さ(足元から上 2・下 6 ブロックで探す)。 */
    private static double groundY(ServerLevel level, Vec3 a) {
        BlockPos.MutableBlockPos p = BlockPos.containing(a.x, a.y + 2, a.z).mutable();
        for (int i = 0; i < 9; i++, p.move(0, -1, 0))
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return Mth.lerp(0.35, a.y, p.getY() + 1.0);
        return a.y;
    }

    /** 近くの組んでいない拳と組む(番号の小さい方が左)。 */
    /** 倒れた時: 剣の巨人の峡谷の夜の拳なら、2 つとも倒れたその夜はもう出ない(world/FistNight。2026-11-28)。 */
    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel sl) com.mmmo.world.FistNight.onDied(sl, getUUID());
    }

    private void pair(ServerLevel sl) {
        paired = true;
        FistTwin best = null;
        for (FistTwin f : sl.getEntitiesOfClass(FistTwin.class, getBoundingBox().inflate(PAIR_RANGE), f -> f != this && f.isAlive() && f.partnerId == null))
            if (best == null || f.distanceToSqr(this) < best.distanceToSqr(this)) best = f;
        if (best == null) {
            entityData.set(SLOT, (byte) 1);
            return;
        }
        partnerId = best.getUUID();
        best.partnerId = getUUID();
        best.paired = true;
        FistTwin left = getId() < best.getId() ? this : best, right = left == this ? best : this;
        left.entityData.set(SLOT, (byte) 0);
        right.entityData.set(SLOT, (byte) 1);
        // 足元 = 2 つの真ん中
        Vec3 mid = position().add(best.position()).scale(0.5);
        right.setAnchor(mid);
        left.setAnchor(mid);
        right.entityData.set(YAW, getYRot());
        left.entityData.set(YAW, getYRot());
    }

    @Nullable
    public FistTwin partner(ServerLevel sl) {
        if (partnerId == null) return null;
        if (sl.getEntity(partnerId) instanceof FistTwin f && f.isAlive()) return f;
        // 相手が倒れた: 自分で足元を動かす
        partnerId = null;
        entityData.set(SLOT, (byte) 1);
        return null;
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide && anchor().lengthSqr() == 0) {
            setAnchor(position());
            entityData.set(YAW, getYRot());
        }
    }

    // ---- 技

    private void play(FistPose.Move m, LivingEntity t) {
        leads = true;
        entityData.set(MOVE, (byte) m.ordinal());
        entityData.set(START, (int) level().getGameTime());
        if (t != null) {
            Vec3 look = Moves.flat(anchor(), t.position());
            if (look.lengthSqr() > 1e-6) entityData.set(YAW, (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90F);
            Vec3 at = t.position().add(0, t.getBbHeight() * 0.5, 0);
            entityData.set(AIM, new Vector3f((float) at.x, (float) at.y, (float) at.z));
        }
    }

    /**
     * 両方で出す技は、相手にも同じ姿をさせる(相手の技の途中なら止める)。当たりは始めた方だけが出し、
     * 相手はその技の終わりまで自分の技を出さない。
     */
    private void together() {
        if (!(level() instanceof ServerLevel sl)) return;
        FistTwin p = partner(sl);
        if (p == null || !p.canAct()) return;
        if (p.moveGoal() != null && p.moveGoal().current() != null) p.moveGoal().interrupt();
        FistPose.Move m = move();
        p.entityData.set(MOVE, entityData.get(MOVE));
        p.entityData.set(START, entityData.get(START));
        p.entityData.set(YAW, baseYaw());
        p.entityData.set(AIM, entityData.get(AIM));
        p.leads = false;
        p.busyUntil = sl.getGameTime() + windup(m) + recover(m);
    }

    /** 自分の技を出せるか(相手の両方の技に付き合っている間は出さない)。 */
    public boolean free() {
        return level().getGameTime() >= busyUntil;
    }

    /** 当たりを出すのは、その技を始めた方。 */
    private boolean striker() {
        return leads;
    }

    private Vec3 hitCenter(FistPose.Move m) {
        Vec3 local = m == FistPose.Move.LUNGE || m == FistPose.Move.GRAB ? FistPose.toLocal(aim().subtract(anchor()).scale(1 / sizeScale()), baseYaw()) : null;
        return anchor().add(FistPose.toWorld(FistPose.hitCenter(m, slot(), local).scale(sizeScale()), baseYaw()));
    }

    @Override
    protected List<Move> buildMoves() {
        Move jab = Move.of("jab").when((m, t) -> ((FistTwin) m).free() && ((FistTwin) m).inRoom(t)).range(0, 4.2).cooldown(30).weight(5).timing(windup(FistPose.Move.JAB), 1, recover(FistPose.Move.JAB)).grade(HitGrade.LIGHT).sign(PINK);
        jab.onStart((m, t) -> {
            ((FistTwin) m).play(FistPose.Move.JAB, t);
            Moves.sound(m, ModSounds.FIST_RUSH.get(), 0.5F, 1.5F);
        }).onFire((m, t) -> {
            FistTwin f = (FistTwin) m;
            Vec3 c = f.hitCenter(FistPose.Move.JAB);
            int n = 0;
            // 半径の大きさの倍率は Moves.foes が掛ける(2 回掛けていたのを 2026-11-26 の点検で直した)
            for (LivingEntity e : Moves.foes(m, c, GIANT_JAB_R))
                if (f.inRoom(e) && Moves.hit(m, jab, e, Moves.atk(m, JAB_ATK), Moves.flat(f.anchor(), e.position()).normalize().scale(0.5), 0.15)) n++;
            if (n > 0) {
                Moves.sound(m, ModSounds.FIST_HIT.get(), 0.9F, 1.15F);
                Moves.fx(m, MobFx.Kind.DUST, c, 0.9, 0xE8E0E8);
            }
        });
        Move sweep = Move.of("sweep").when((m, t) -> ((FistTwin) m).free() && ((FistTwin) m).inRoom(t)).range(0, 3.6).cooldown(110).weight(3).timing(windup(FistPose.Move.SWEEP), 1, recover(FistPose.Move.SWEEP)).grade(HitGrade.HEAVY).sign(PINK);
        sweep.onStart((m, t) -> {
            ((FistTwin) m).play(FistPose.Move.SWEEP, t);
            ((FistTwin) m).together();
            if (((FistTwin) m).striker()) Moves.sound(m, ModSounds.FIST_RUSH.get(), 0.8F, 1.15F);
        }).onFire((m, t) -> {
            FistTwin f = (FistTwin) m;
            if (!f.striker()) return;
            Vec3 c = f.hitCenter(FistPose.Move.SWEEP);
            int n = 0;
            for (LivingEntity e : Moves.foes(m, c, GIANT_SWEEP_R))
                if (f.inRoom(e) && Moves.hit(m, sweep, e, Moves.atk(m, SWEEP_ATK), Moves.flat(c, e.position()).normalize().scale(0.8), 0.2)) n++;
            if (n > 0) Moves.sound(m, ModSounds.FIST_HIT.get(), 0.9F, 1.1F);
        });
        Move slam = Move.of("slam").when((m, t) -> ((FistTwin) m).free() && ((FistTwin) m).inRoom(t)).range(0, 4.4).cooldown(150).weight(3).timing(windup(FistPose.Move.SLAM), 1, recover(FistPose.Move.SLAM)).grade(HitGrade.HEAVY)
                .unparryable();
        slam.onStart((m, t) -> {
            ((FistTwin) m).play(FistPose.Move.SLAM, t);
            ((FistTwin) m).together();
            if (((FistTwin) m).striker()) Moves.sound(m, ModSounds.FIST_RUSH.get(), 0.7F, 0.85F);
        }).onFire((m, t) -> {
            FistTwin f = (FistTwin) m;
            if (!f.striker()) return;
            Vec3 c = f.hitCenter(FistPose.Move.SLAM);
            Vec3 ground = new Vec3(c.x, groundY((ServerLevel) m.level(), c), c.z);
            int n = f.quake(slam, ground, GIANT_SLAM_R, Moves.atk(m, SLAM_ATK), 0.6, 0.4);
            f.impact(ground, GIANT_SLAM_R, n);
        });
        Move lunge = Move.of("lunge").when((m, t) -> ((FistTwin) m).free() && ((FistTwin) m).inRoom(t)).range(4.6, 12).cooldown(170).weight(3).timing(windup(FistPose.Move.LUNGE), 1, recover(FistPose.Move.LUNGE)).grade(HitGrade.HEAVY)
                .unparryable();
        lunge.onStart((m, t) -> {
            FistTwin f = (FistTwin) m;
            f.play(FistPose.Move.LUNGE, t);
            f.together();
            if (f.striker()) {
                spiral((ServerLevel) m.level(), t);
                Moves.sound(m, ModSounds.FIST_RUSH.get(), 1.0F, 0.9F);
            }
        }).onFire((m, t) -> {
            FistTwin f = (FistTwin) m;
            if (!f.striker()) return;
            Vec3 c = f.aim();
            Vec3 ground = new Vec3(c.x, groundY((ServerLevel) m.level(), c), c.z);
            int n = f.quake(lunge, c, GIANT_LUNGE_R, Moves.atk(m, LUNGE_ATK), 0.7, 0.3);
            f.impact(ground, 2.5, n);
        });
        // 連打: 突き(予兆は突きと同じ)から始めて、左右交互に短い突き
        Move barrage = Move.of("barrage").when((m, t) -> ((FistTwin) m).free() && ((FistTwin) m).inRoom(t)).range(0, 3.8).cooldown(140).weight(3)
                .timing(windup(FistPose.Move.JAB), 1, BARRAGE_PUNCHES * BARRAGE_EVERY + 4).grade(HitGrade.LIGHT).sign(PINK);
        barrageMove = barrage;
        barrage.onStart((m, t) -> {
            FistTwin f = (FistTwin) m;
            f.play(FistPose.Move.JAB, t);
            Moves.sound(m, ModSounds.FIST_RUSH.get(), 0.6F, 1.4F);
            // 相手は連打の終わりまで自分の技を出さない
            f.holdPartner(windup(FistPose.Move.JAB) + (long) BARRAGE_PUNCHES * BARRAGE_EVERY + 4);
        }).onFire((m, t) -> {
            FistTwin f = (FistTwin) m;
            f.punch(f, FistPose.Move.JAB, m.level().getGameTime());
            f.barrageLeft = BARRAGE_PUNCHES - 1;
            f.barrageNext = m.level().getGameTime() + BARRAGE_EVERY;
            f.barrageOther = true;
        });
        // アッパー: 片方が低く沈んで突き上げ、当てた相手を浮かせる
        Move upper = Move.of("upper").when((m, t) -> ((FistTwin) m).free() && ((FistTwin) m).inRoom(t)).range(0, 3.2).cooldown(90).weight(3)
                .timing(windup(FistPose.Move.UPPER), 1, recover(FistPose.Move.UPPER)).grade(HitGrade.HEAVY).sign(PINK);
        upper.onStart((m, t) -> {
            ((FistTwin) m).play(FistPose.Move.UPPER, t);
            Moves.sound(m, ModSounds.FIST_RUSH.get(), 0.7F, 1.3F);
        }).onFire((m, t) -> {
            FistTwin f = (FistTwin) m;
            Vec3 c = f.hitCenter(FistPose.Move.UPPER);
            int n = 0;
            for (LivingEntity e : Moves.foes(m, c, GIANT_UPPER_R))
                if (f.inRoom(e) && Moves.hit(m, upper, e, Moves.atk(m, UPPER_ATK), Vec3.ZERO, UPPER_LAUNCH)) n++;
            if (n > 0) {
                Moves.sound(m, ModSounds.FIST_HIT.get(), 1.0F, 1.1F);
                Moves.fx(m, MobFx.Kind.DUST, c, 1.0, 0xE8E0E8);
            }
        });
        // 挟み打ち: 両方を外へ開いて、前で打ち合わせる
        Move clap = Move.of("clap").when((m, t) -> ((FistTwin) m).free() && ((FistTwin) m).inRoom(t)).range(0, 3.4).cooldown(120).weight(3)
                .timing(windup(FistPose.Move.CLAP), 1, recover(FistPose.Move.CLAP)).grade(HitGrade.HEAVY).sign(PINK);
        clap.onStart((m, t) -> {
            ((FistTwin) m).play(FistPose.Move.CLAP, t);
            ((FistTwin) m).together();
            if (((FistTwin) m).striker()) Moves.sound(m, ModSounds.FIST_RUSH.get(), 0.8F, 1.0F);
        }).onFire((m, t) -> {
            FistTwin f = (FistTwin) m;
            if (!f.striker()) return;
            Vec3 c = f.hitCenter(FistPose.Move.CLAP);
            int n = 0;
            for (LivingEntity e : Moves.foes(m, c, GIANT_CLAP_R))
                if (f.inRoom(e) && Moves.hit(m, clap, e, Moves.atk(m, CLAP_ATK), Vec3.ZERO, 0.1)) n++;
            Moves.sound(m, ModSounds.FIST_SLAM.get(), 0.8F, 1.3F);
            Moves.fx(m, MobFx.Kind.DUST, c, 1.3, 0xE8E0E8);
            if (n > 0) Moves.sound(m, ModSounds.FIST_HIT.get(), 1.0F, 1.0F);
        });
        // 掴み投げ: 片方が相手の所へ伸びて掴み、持ち上げて地面へ叩きつける(パリィ不可。印が付いた所から離れれば外れる)
        Move grab = Move.of("grab").when((m, t) -> ((FistTwin) m).free() && ((FistTwin) m).inRoom(t)).range(0, 5).cooldown(220).weight(2)
                .timing(windup(FistPose.Move.GRAB), 1, recover(FistPose.Move.GRAB)).grade(HitGrade.HEAVY).unparryable();
        grabMove = grab;
        grab.onStart((m, t) -> {
            FistTwin f = (FistTwin) m;
            f.play(FistPose.Move.GRAB, t);
            // 相手はこの間、自分の技を出さない(両方の技で掴んでいる拳を動かさない)
            f.holdPartner(windup(FistPose.Move.GRAB) + recover(FistPose.Move.GRAB));
            spiral((ServerLevel) m.level(), t);
            Moves.sound(m, ModSounds.FIST_RUSH.get(), 0.8F, 0.95F);
        }).onFire((m, t) -> {
            FistTwin f = (FistTwin) m;
            Vec3 c = f.hitCenter(FistPose.Move.GRAB);
            LivingEntity best = null;
            double bestD = Double.MAX_VALUE;
            for (LivingEntity e : Moves.foes(m, c, GIANT_GRAB_R)) {
                if (!f.inRoom(e)) continue;
                double d = e.position().add(0, e.getBbHeight() * 0.5, 0).distanceTo(c);
                if (d < bestD) {
                    bestD = d;
                    best = e;
                }
            }
            if (best == null) return;
            f.grabbed = best.getUUID();
            Moves.sound(m, ModSounds.FIST_HIT.get(), 0.8F, 0.8F);
        });
        return List.of(jab, sweep, slam, lunge, barrage, upper, clap, grab);
    }

    /** 相手の技を止め、ticks の間は自分の技を出させない(片方の技を相手が両方の技で邪魔しないように)。 */
    private void holdPartner(long ticks) {
        if (!(level() instanceof ServerLevel sl)) return;
        FistTwin p = partner(sl);
        if (p == null) return;
        if (p.moveGoal() != null && p.moveGoal().current() != null) p.moveGoal().interrupt();
        if (p.move() != FistPose.Move.IDLE) p.entityData.set(MOVE, (byte) 0);
        p.busyUntil = Math.max(p.busyUntil, sl.getGameTime() + ticks);
    }

    /** 連打: 決めた拳に短い突きをさせ、当たりの時刻を覚える。 */
    private void punch(FistTwin who, FistPose.Move m, long now) {
        if (who != this) {
            who.entityData.set(MOVE, (byte) m.ordinal());
            who.entityData.set(START, (int) now);
            who.entityData.set(YAW, baseYaw());
            who.leads = false;
        }
        if (m == FistPose.Move.JAB) {
            barrageHitter = who;
            barrageHitAt = now;   // 突き(連打の 1 発目)はもう当たりの時刻
        } else {
            barrageHitter = who;
            barrageHitAt = now + m.hit;
        }
        Moves.sound(this, ModSounds.FIST_RUSH.get(), 0.35F, 1.7F + getRandom().nextFloat() * 0.2F);
    }

    /** 毎 tick: 連打の次の 1 発と当たり。 */
    private void barrage(ServerLevel sl) {
        long now = sl.getGameTime();
        if (barrageHitter != null && now == barrageHitAt) {
            FistTwin w = barrageHitter;
            barrageHitter = null;
            if (w.isAlive() && barrageMove != null) {
                Vec3 c = w.hitCenter(w.move() == FistPose.Move.JAB ? FistPose.Move.JAB : FistPose.Move.RAPID);
                int n = 0;
                for (LivingEntity e : Moves.foes(this, c, GIANT_RAPID_R))
                    if (inRoom(e) && Moves.hit(this, barrageMove, e, Moves.atk(this, RAPID_ATK), Moves.flat(w.anchor(), e.position()).normalize().scale(0.15), 0.05)) n++;
                if (n > 0) Moves.sound(this, ModSounds.FIST_HIT.get(), 0.6F, 1.3F);
            }
        }
        if (barrageLeft <= 0 || now < barrageNext) return;
        if (incapacitated()) {
            barrageLeft = 0;
            return;
        }
        FistTwin p = partner(sl);
        FistTwin who = barrageOther && p != null && p.isAlive() ? p : this;
        punch(who, FistPose.Move.RAPID, now);
        barrageOther = !barrageOther;
        barrageLeft--;
        barrageNext = now + BARRAGE_EVERY;
        if (who == this) {
            entityData.set(MOVE, (byte) FistPose.Move.RAPID.ordinal());
            entityData.set(START, (int) now);
        }
    }

    /** 毎 tick: 掴んでいる相手を拳と一緒に運び、叩きつける時刻に地面へ打つ。 */
    private void carry(ServerLevel sl) {
        if (grabbed == null) return;
        if (!(sl.getEntity(grabbed) instanceof LivingEntity v) || !v.isAlive() || move() != FistPose.Move.GRAB || incapacitated()) {
            grabbed = null;
            return;
        }
        double t = poseTime(FistPose.Move.GRAB, sl.getGameTime() - entityData.get(START));
        if (t < FistPose.GRAB_SLAM) {
            Vec3 c = center(1F);
            v.teleportTo(c.x, c.y - v.getBbHeight() * 0.5, c.z);
            v.setDeltaMovement(Vec3.ZERO);
            v.fallDistance = 0;
            v.hurtMarked = true;
            return;
        }
        grabbed = null;
        Vec3 local = FistPose.grabSlamCenter(FistPose.toLocal(aim().subtract(anchor()).scale(1 / sizeScale()), baseYaw()));
        Vec3 c = anchor().add(FistPose.toWorld(local.scale(sizeScale()), baseYaw()));
        Vec3 ground = new Vec3(c.x, groundY(sl, c), c.z);
        v.teleportTo(ground.x, ground.y, ground.z);
        if (grabMove != null) Moves.hit(this, grabMove, v, Moves.atk(this, GRAB_ATK), Vec3.ZERO, 0.25);
        impact(ground, GIANT_GRAB_SLAM_R, 1);
    }

    /** 掴んでいる相手(テスト用)。 */
    @Nullable
    public UUID grabbed() {
        return grabbed;
    }

    /** 掴んでいる拳を、掴まれていない別のプレイヤーが殴ると放す(依頼者の決定「パーティの仲間が拳を殴ると放す」)。 */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean ok = super.hurt(source, amount);
        if (ok && grabbed != null && source.getEntity() instanceof net.minecraft.world.entity.player.Player pl && !pl.getUUID().equals(grabbed)) {
            grabbed = null;
            Moves.sound(this, ModSounds.FIST_HIT.get(), 0.8F, 1.4F);
            entityData.set(MOVE, (byte) 0);
        }
        return ok;
    }

    /** 当たりの半径(大きさの倍率の前)。 */
    public static final double GIANT_JAB_R = 1.6, GIANT_SWEEP_R = 3.4, GIANT_SLAM_R = 3.5, GIANT_LUNGE_R = 2.0,
            GIANT_RAPID_R = 1.4, GIANT_UPPER_R = 1.9, GIANT_CLAP_R = 1.9, GIANT_GRAB_R = 1.6, GIANT_GRAB_SLAM_R = 2.6;

    /** 地面への衝撃(Moves.quake と同じ。出た部屋の外の相手は打たない)。半径は大きさの倍率の前。 */
    private int quake(Move move, Vec3 c, double r, float dmg, double knock, double up) {
        int n = 0;
        for (LivingEntity e : Moves.foes(this, c, r))
            if (inRoom(e) && Moves.hit(this, move, e, dmg, Moves.flat(c, e.position()).scale(knock), up, null, 0)) n++;
        return n;
    }

    /** 地面が割れる(紫のひび・白い土煙・音)。 */
    private void impact(Vec3 ground, double r, int hits) {
        Moves.fx(this, MobFx.Kind.SHOCKWAVE, ground, r, CRACK);
        if (level() instanceof ServerLevel sl)
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, ground.x, ground.y + 0.3, ground.z, 14, r * sizeScale() * 0.4, 0.1, r * sizeScale() * 0.4, 0.04);
        Moves.sound(this, ModSounds.FIST_SLAM.get(), 1.0F, 1.0F);
        Moves.sound(this, ModSounds.FIST_CRACK.get(), 0.9F, 1.0F);
        if (hits > 0) Moves.sound(this, ModSounds.FIST_HIT.get(), 1.0F, 1.0F);
    }

    /** 飛びかかる相手に渦の印(灰色と桃色の 2 本の腕)。 */
    private static void spiral(ServerLevel level, @Nullable LivingEntity t) {
        if (t == null) return;
        DustParticleOptions pink = new DustParticleOptions(Vec3.fromRGB24(PINK).toVector3f(), 1.0F);
        DustParticleOptions grey = new DustParticleOptions(Vec3.fromRGB24(0x6A6470).toVector3f(), 1.2F);
        double y = t.getY() + t.getBbHeight() * 0.5;
        for (int arm = 0; arm < 2; arm++)
            for (int i = 0; i < 30; i++) {
                double a = i * 0.36 + arm * Math.PI, r = 0.12 + i * 0.034;
                level.sendParticles(arm == 0 ? pink : grey, t.getX() + Math.cos(a) * r, y, t.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
            }
    }

    /** 叩きつけの溜めの間、前の地面に印。 */
    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide && move() == FistPose.Move.GRAB) {
            // 掴み投げの溜めの間、掴む所の地面に印
            long e = level().getGameTime() - entityData.get(START);
            int w = windup(FistPose.Move.GRAB);
            if (e < w && e % 2 == 0) {
                Vec3 c = hitCenter(FistPose.Move.GRAB);
                Moves.markerTrack(this, new Vec3(c.x, groundY((ServerLevel) level(), c), c.z), GIANT_GRAB_R * sizeScale(), w, (int) e);
            }
        }
        if (level().isClientSide || move() != FistPose.Move.SLAM || !striker()) return;
        long e = level().getGameTime() - entityData.get(START);
        int w = windup(FistPose.Move.SLAM);
        if (e < w && e % 2 == 0) {
            Vec3 c = hitCenter(FistPose.Move.SLAM);
            Moves.markerTrack(this, new Vec3(c.x, groundY((ServerLevel) level(), c), c.z), GIANT_SLAM_R * sizeScale(), w, (int) e);
        }
    }

    // ---- 攻略の答え: 叩きつけの後は地面にめり込み、受ける傷が増える

    public boolean stuck() {
        if (move() != FistPose.Move.SLAM) return false;
        long e = level().getGameTime() - entityData.get(START);
        int w = windup(FistPose.Move.SLAM);
        return e >= w && e <= w + STUCK + 3;
    }

    @Override
    protected float weakness(DamageSource source) {
        return stuck() ? STUCK_WEAK : 1F;
    }

    // ---- 尾を引く煙(クライアント)

    private static final Vector3f TRAIL_SMOKE = new Vector3f(0.36F, 0.34F, 0.38F), TRAIL_PINK = new Vector3f(0.91F, 0.62F, 0.82F);

    private void trail() {
        if (isDeadOrDying()) return;
        Vec3 now = center(1F);
        double sp = 0.45 * sizeScale();
        if (lastDrawn != null && now.distanceToSqr(lastDrawn) > sp * sp) {
            for (int i = 0; i < 6; i++) {
                Vec3 p = lastDrawn.lerp(now, i / 6.0);
                boolean pink = i == 3;
                level().addParticle(new DustParticleOptions(pink ? TRAIL_PINK : TRAIL_SMOKE, pink ? 1.2F : 2.6F),
                        p.x + (random.nextDouble() - 0.5) * 0.3, p.y + (random.nextDouble() - 0.5) * 0.3, p.z + (random.nextDouble() - 0.5) * 0.3, 0, 0, 0);
            }
        }
        lastDrawn = now;
    }

    // ---- 保存(足元と組は保存しない。読み込んだ時は今の位置を足元に)

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setAnchor(position());
    }
}
