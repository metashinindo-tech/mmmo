package com.mmmo.mob.kinds;

import com.mmmo.core.registry.ModSounds;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import net.minecraft.sounds.SoundEvents;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * ボス祭壇のボスの共通(P4): 体力の帯、体力 5 割で咆哮して第二形態(速さの上乗せ)、技の範囲を赤いエリアで見せる道具、呼んだ祭壇の記録。
 * 技の作り方は BlightedSpirit と同じ(範囲は溜めの始めに決まり、溜めの間は向きを変えない。赤が埋まり切った時が発動)。
 */
public abstract class AltarBoss extends MmmoMob {

    public static final float PHASE2_HP = 0.5F;
    public static final double ROAR_R = 8 * BOSS_GROW;

    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(AltarBoss.class, EntityDataSerializers.INT);

    protected final ServerBossEvent bossEvent;
    /** 今の技の範囲(出した順)。 */
    protected final List<Area> areas = new ArrayList<>();
    private boolean phasePending;
    /** レイド(world/Raids): 体力の倍率(6 人まで)と 7 人から 1 人ごとの上乗せ。数値は私の判断の初期値。 */
    /** レイドの体力と攻撃力の倍(依頼者の指示 2026-11-23: 体力 2.5 倍・攻撃力 1.2 倍。前は 体力 1.6 倍だけ)。 */
    public static final double RAID_HP = 2.5, RAID_HP_PER = 0.1, RAID_ATK = 1.2;
    /** レイドの怒り(依頼者の指示 2026-11-23): 体力 RAGE_HP を切るか、残り時間 RAGE_LEFT tick で怒る。攻撃力 × RAGE_ATK・技の間 × RAGE_COOLDOWN。 */
    public static final float RAGE_HP = 0.3F;
    public static final double RAGE_ATK = 1.3, RAGE_COOLDOWN = 0.7;
    public static final int RAGE_LEFT = 2400;
    /** レイドの技(依頼者の指示 2026-11-23): 大地の轟き(周り全体の赤い輪。回避か外へ逃げる)の半径・溜め・倍・間。私の判断の初期値。 */
    public static final double QUAKE_R = 10 * BOSS_GROW;
    public static final int QUAKE_WINDUP = 40, QUAKE_COOLDOWN = 400;
    public static final float QUAKE_ATK = 1.8F;
    /** 配下の呼び出し: 体力が MINION_AT を切った時に 1 回ずつ。数 = MINION_BASE(一度に 5 体: 依頼者の決定 2026-11-26。前は 1 + 人数 / 2)。 */
    public static final float[] MINION_AT = {0.7F, 0.4F};
    public static final int MINION_BASE = 5;
    private static final ResourceLocation RAID_ID = com.mmmo.Mmmo.id("boss_raid");
    private static final ResourceLocation RAID_ATK_ID = com.mmmo.Mmmo.id("boss_raid_atk");
    private static final ResourceLocation RAGE_ATK_ID = com.mmmo.Mmmo.id("boss_raid_rage");
    private boolean raidRage;
    private int minionWaves;
    /** レイドの参加者の数(0 = レイドでない)。 */
    private int raid;
    /** 呼んだ祭壇("" = 祭壇から出ていない)。 */
    private String altar = "";

    protected AltarBoss(EntityType<? extends AltarBoss> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        bossEvent = new ServerBossEvent(Component.translatable("entity.mmmo." + kindId()), barColor(1), BossEvent.BossBarOverlay.NOTCHED_10);
        bossEvent.setPlayBossMusic(true);   // ボス戦の曲の合図(クライアントの client/audio/Bgm が体力の帯のこの印を見る)
    }

    /** 体力の帯の色(形態ごと)。 */
    protected abstract BossEvent.BossBarColor barColor(int phase);

    /** 第二形態の速さの上乗せ(割合)。 */
    protected abstract double phase2Speed();

    /** 第二形態へ入る咆哮の時の演出(体の色の粒など)。 */
    protected void onPhase2Roar() {}

    protected abstract ResourceLocation rageId();

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PHASE, 1);
    }

    @Override
    public boolean removeWhenFarAway(double dist) {
        return false;
    }

    public int phase() {
        return entityData.get(PHASE);
    }

    public List<Area> areas() {
        return areas;
    }

    public boolean raid() {
        return raid > 0;
    }

    public int raidPlayers() {
        return raid;
    }

    /** レイドの体力の倍率(純関数): 6 人までは RAID_HP(人数の分はパーティーの表が掛ける)、7 人から 1 人ごとに RAID_HP_PER。 */
    public static double raidHpMult(int players) {
        return RAID_HP * (1.0 + RAID_HP_PER * Math.max(0, Math.min(12, players) - 6));
    }

    /** レイドを始める(world/Raids から): 人数で体力を増やして満たす(攻撃は上げない)。 */
    public void startRaid(int players) {
        raid = Math.max(1, Math.min(12, players));
        if (moveGoal != null) for (Move m : raidMoves()) moveGoal.add(m);
        setPartySize(raid);
        applyRaidHp();
        setHealth(getMaxHealth());
        bossEvent.setName(Component.translatable("mmmo.raid.boss", Component.translatable("entity.mmmo." + kindId()), raid));
    }

    private void applyRaidHp() {
        var hp = getAttribute(Attributes.MAX_HEALTH);
        if (hp == null) return;
        hp.removeModifier(RAID_ID);
        if (raid > 0) hp.addPermanentModifier(new AttributeModifier(RAID_ID, raidHpMult(raid) - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        var atk = getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk == null) return;
        atk.removeModifier(RAID_ATK_ID);
        if (raid > 0) atk.addPermanentModifier(new AttributeModifier(RAID_ATK_ID, RAID_ATK - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    public boolean raidRage() {
        return raidRage;
    }

    /** レイドの怒り(戻る経路なし。レイドの間だけ。ボスはレイドの後に消える)。怒ったら true。 */
    public boolean enrage() {
        if (raid <= 0 || raidRage || !isAlive()) return false;
        raidRage = true;
        var atk = getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) atk.addOrUpdateTransientModifier(new AttributeModifier(RAGE_ATK_ID, RAGE_ATK - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        bossEvent.setColor(net.minecraft.world.BossEvent.BossBarColor.RED);
        if (level() instanceof net.minecraft.server.level.ServerLevel sl) {
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.ANGRY_VILLAGER, getX(), getY() + getBbHeight(), getZ(), 12, getBbWidth() * 0.5, 0.5, getBbWidth() * 0.5, 0);
            for (net.minecraft.server.level.ServerPlayer p : sl.players())
                if (p.distanceToSqr(this) < 64 * 64) p.sendSystemMessage(Component.translatable("mmmo.raid.rage", Component.translatable("entity.mmmo." + kindId())));
        }
        if (moveGoal != null) {
            moveGoal.interrupt();
            moveGoal.force("roar");
        }
        return true;
    }

    @Override
    public double moveCooldownScale() {
        return raidRage ? RAGE_COOLDOWN : 1.0;
    }

    /** レイドの技(全部のボスに共通。レイドの始まりに足す)。 */
    protected List<Move> raidMoves() {
        Move quake = Move.of("raid_quake").range(0, QUAKE_R).cooldown(QUAKE_COOLDOWN).weight(3).timing(QUAKE_WINDUP, 4, 24)
                .grade(com.mmmo.combat.hit.HitGrade.HEAVY).unparryable().noAim().anim("roar").when((m, t) -> ((AltarBoss) m).raid());
        quake.onStart((m, t) -> ((AltarBoss) m).show(Area.circle(((AltarBoss) m).feet(), QUAKE_R), ((AltarBoss) m).windup(quake)))
                .onFire((m, t) -> {
                    AltarBoss b = (AltarBoss) m;
                    for (LivingEntity e : Moves.foesIn(m, b.areas.get(0))) Moves.hit(m, quake, e, Moves.atk(m, QUAKE_ATK), Moves.flat(m.position(), e.position()).scale(0.9), 0.4);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), QUAKE_R, 0xC07030);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.4F, 0.5F);
                });
        return List.of(quake);
    }

    /** レイドの配下を出す所(i 番目。world/Raids.minions)。既定はボスの周り 4〜8 ブロック。場の外に居るボスは場の中へ出す(灰に沈む王。2026-12-08)。 */
    public Vec3 minionSpot(int i) {
        double a = getRandom().nextDouble() * Math.PI * 2, d = 4 + getRandom().nextDouble() * 4;
        return new Vec3(getX() + Math.cos(a) * d, getY(), getZ() + Math.sin(a) * d);
    }

    /** 配下の呼び出し: ボスの居る地域の狩場の敵から、ボスのレベルに近い物を数体(world/Raids.minions)。 */
    private void callMinions() {
        if (!(level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        int n = MINION_BASE;
        com.mmmo.world.Raids.minions(sl, this, n);
        if (moveGoal != null) moveGoal.force("roar");
    }

    public String altar() {
        return altar;
    }

    public void setAltar(String id) {
        altar = id == null ? "" : id;
    }

    protected static boolean phase2(MmmoMob m) {
        return m instanceof AltarBoss b && b.phase() == 2;
    }

    /** 技の後の隙(硬直)の中で、その技の名前が ids のどれかか。 */
    protected boolean recoveringFrom(java.util.Set<String> ids) {
        return moveGoal != null && moveGoal.recovering() && moveGoal.current() != null && ids.contains(moveGoal.current().id);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (phase() == 1 && isAlive() && getHealth() < getMaxHealth() * PHASE2_HP) enterPhase2();
        if (raid > 0 && isAlive()) {
            if (minionWaves < MINION_AT.length && getHealth() < getMaxHealth() * MINION_AT[minionWaves]) {
                minionWaves++;
                callMinions();
            }
            if (!raidRage && getHealth() < getMaxHealth() * RAGE_HP) enrage();
        }
    }

    /** 第二形態へ(戻る経路なし。保存して読み込み時に付け直す)。 */
    public void enterPhase2() {
        entityData.set(PHASE, 2);
        applyRage();
        bossEvent.setColor(barColor(2));
        phasePending = true;
        if (moveGoal != null) {
            moveGoal.interrupt();
            moveGoal.force("roar");
        }
    }

    private void applyRage() {
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(rageId(), phase2Speed(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("BossPhase", phase());
        tag.putString("BossAltar", altar);
        tag.putInt("Raid", raid);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int p = Math.max(1, Math.min(2, tag.getInt("BossPhase")));
        entityData.set(PHASE, p);
        altar = tag.getString("BossAltar");
        raid = tag.getInt("Raid");
        applyRaidHp();
        if (p == 2) {
            applyRage();
            bossEvent.setColor(barColor(2));
        }
    }

    @Override
    public void onDungeonSpawn() {
        if (moveGoal != null) moveGoal.force("roar");
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (com.mmmo.skill.summon.Necromancy.raised(this)) return;   // 死者の行軍で起こした主(味方)は体力の帯を出さない(2026-11-27)
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bossEvent.removeAllPlayers();
    }

    /** 倒れた時: 分け合う距離の中の 1人ずつ、ボスカードを抽選する(その人だけが拾える)。経験値などは MmmoMob.die。 */
    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        super.die(source);
        if (raid() && !summoned() && level() instanceof net.minecraft.server.level.ServerLevel sl) com.mmmo.world.Raids.onBossDeath(sl, this);
        if (!altar().isEmpty() && !summoned() && level() instanceof net.minecraft.server.level.ServerLevel sl2) com.mmmo.world.Altars.onDefeated(sl2, altar());
        if (level().isClientSide || summoned() || bagOnly() || !com.mmmo.loot.BossCards.known(kindId())) return;
        net.minecraft.world.entity.Entity killer = source.getEntity();
        if (!(killer instanceof ServerPlayer) && getKillCredit() instanceof ServerPlayer credit) killer = credit;
        if (!(killer instanceof ServerPlayer player)) return;
        for (ServerPlayer member : com.mmmo.party.Parties.sharing(player)) {
            if (getRandom().nextDouble() >= com.mmmo.loot.BossCards.DROP_CHANCE) continue;
            net.minecraft.world.entity.item.ItemEntity item = spawnAtLocation(com.mmmo.loot.BossCards.stack(kindId()));
            com.mmmo.loot.OwnDrops.mark(item, member);
        }
    }

    @Override
    public void onMoveStart(Move move) {
        super.onMoveStart(move);
        areas.clear();
    }

    // ---- 技の道具

    /** 範囲を覚えて、赤いエリアを ticks の間見せる。 */
    protected Area show(Area a, int ticks) {
        areas.add(a);
        Telegraphs.show(this, a, ticks);
        return a;
    }

    protected int windup(Move move) {
        return move.timing(this).windup();
    }

    protected Vec3 feet() {
        return position();
    }

    protected Vec3 ahead(double d) {
        return position().add(Moves.facing(this).scale(d));
    }

    /** 狙う円の中心: 近くの相手の足元 + 主な相手の周りにばらけた点。 */
    protected List<Vec3> spots(LivingEntity target, int count, double spread, double range) {
        List<Vec3> out = new ArrayList<>();
        for (LivingEntity e : Moves.foes(this, position(), range)) if (out.size() < count) out.add(new Vec3(e.getX(), getY(), e.getZ()));
        Vec3 c = new Vec3(target.getX(), getY(), target.getZ());
        if (out.isEmpty()) out.add(c);
        double a = getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; out.size() < count; i++) {
            double ang = a + i * 2.4, d = spread * (0.75 + 0.5 * getRandom().nextDouble());
            out.add(c.add(Math.cos(ang) * d, 0, Math.sin(ang) * d));
        }
        return out;
    }

    /** 咆哮: 登場と形態の変わり目に force で出すだけ(自分では選ばない)。周りを押し返す。 */
    protected Move roarMove(int color) {
        Move roar = Move.of("roar").cooldown(0).weight(1).timing(0, 30, 10).armor(1000F).when((m, t) -> false);
        roar.onFire((m, t) -> {
            AltarBoss b = (AltarBoss) m;
            com.mmmo.mob.Roars.play(m, 2F);
            Moves.fx(m, MobFx.Kind.ROAR, m.position(), ROAR_R, color);
            if (b.phasePending) {
                b.phasePending = false;
                b.onPhase2Roar();
            }
            for (LivingEntity e : Moves.foes(m, m.position(), ROAR_R)) {
                Vec3 v = Moves.flat(m.position(), e.position()).scale(1.1);
                e.push(v.x, 0.35, v.z);
                e.hurtMarked = true;
            }
        });
        return roar;
    }

    /** 祭壇とダンジョンの主は、役の印が無くてもボスの技の飾りを重ねる(レイドのボスは重ねない)。 */
    @Override
    public boolean grandFx() {
        return !com.mmmo.world.Raids.isRaidBoss(kindId());
    }

    @Override
    public double fxScale() {
        return BOSS_GROW;
    }

}
