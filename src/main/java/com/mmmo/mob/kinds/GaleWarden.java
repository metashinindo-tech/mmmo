package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModSounds;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 風穴の番人(古の風穴の主。Lv9)。強靱はボス。体力が半分を切ると咆哮して第二形態(速さ +2 割、竜巻・嵐が増える)。
 * 技: 叩きつけ(パリィ可)/ 薙ぎ払い(攻めの構え。パリィで崩れる)/ 踏み鳴らし(自分の周り。パリィ不可。跳べば当たらない)/
 * 風弾(3 連の弾)/ 突進(パリィ不可。壁でダウン)/ 竜巻(第二形態。相手の足元に印 → 遅れて吹き上げ)/
 * 風の守り(守りの構え。強攻撃で崩れる)/ 嵐(第二形態。溜めの構え。スキルで崩れる。広い範囲)/ 咆哮(形態の変わり目だけ)。
 * 攻略の答え: 胸の核が弱点。崩れ・ダウン・突進と嵐の後の隙に、正面から 2 倍。背中は 1.2 倍。
 * 予兆は赤いエリア(依頼者の決定 2026-11-14: 番人も新しいボスと同じに): 叩きつけ = 前の扇、薙ぎ払い = 広い扇、踏み鳴らし・嵐 = 自分の周りの円、
 * 突進 = 前の直線、竜巻 = 相手の足元の円。当たりは赤いエリアと同じ形(Moves.foesIn)。溜めの間は向きを変えない(noAim)。
 * 倒すと、分け合う距離の中の 1人ずつ BossCards.DROP_CHANCE でボスカード。
 */
public class GaleWarden extends MmmoMob {

    public static final String ID = "gale_warden";
    /** 第二形態に入る体力の割合と、速さの上乗せ。 */
    public static final float PHASE2_HP = 0.5F;
    public static final double PHASE2_SPEED = 0.2;
    /** 核が開いている時の正面の倍率と、背中の倍率。 */
    public static final float CORE_MULT = 2.0F, BACK_MULT = 1.2F;
    /** 後の隙に核が開く技。 */
    public static final Set<String> EXPOSING = Set.of("charge", "storm");

    /** 岩の体(当たった時の音は硬い物)。 */
    @Override
    public com.mmmo.combat.hit.HitMaterial hitMaterial() {
        return com.mmmo.combat.hit.HitMaterial.HARD;
    }
    public static final double CHARGE_SPEED = 0.6;
    /** 赤いエリアの形: 叩きつけと薙ぎ払いの扇の半分の角度、突進の直線の長さ(速さ × 発動の後の tick)と半幅。 */
    public static final double SLAM_HALF = 40, SWEEP_HALF = 80, CHARGE_LEN = CHARGE_SPEED * 24, CHARGE_HALF = 1.8 * BOSS_GROW;
    /** 竜巻: 印から吹き上げまでの tick、半径、狙う広さ。 */
    public static final int TORNADO_DELAY = 20;
    public static final double TORNADO_R = 2.5 * BOSS_GROW, TORNADO_RANGE = 20 * BOSS_GROW;
    public static final double STOMP_R = 5 * BOSS_GROW, STORM_R = 10 * BOSS_GROW, ROAR_R = 8 * BOSS_GROW;
    /** 溜めの間に体へ集まる風の色。 */
    public static final int WIND_COLOR = 0xD8F4FF;
    public static final net.minecraft.resources.ResourceLocation RAGE = Mmmo.id("gale_warden_rage");

    private final ServerBossEvent bossEvent = new ServerBossEvent(Component.translatable("entity.mmmo.gale_warden"), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);

    {
        bossEvent.setPlayBossMusic(true);   // ボス戦の曲の合図(クライアントの client/audio/Bgm が体力の帯のこの印を見る)
    }

    /** 試験用: 体力の帯。 */
    public ServerBossEvent bossBar() {
        return bossEvent;
    }
    private int phase = 1;
    private final List<Vec3> spots = new ArrayList<>();
    /** 今の技の赤いエリア(当たりも同じ形)。 */
    private final List<Area> areas = new ArrayList<>();

    public GaleWarden(EntityType<? extends GaleWarden> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0x9FF0FF;
    }

    @Override
    public double preferredMin() {
        return 2.5;
    }

    @Override
    public double preferredMax() {
        return 6.0;
    }

    @Override
    public boolean removeWhenFarAway(double dist) {
        return false;
    }

    public int phase() {
        return phase;
    }

    /** 胸の核が開いているか(崩れ・ダウン・突進と嵐の後の隙)。 */
    public boolean coreExposed() {
        if (isBroken() || isDown()) return true;
        return moveGoal != null && moveGoal.recovering() && moveGoal.current() != null && EXPOSING.contains(moveGoal.current().id);
    }

    @Override
    protected float weakness(DamageSource source) {
        Entity a = source.getEntity();
        if (a == null) return 1F;
        if (fromFront(a.position())) return coreExposed() ? CORE_MULT : 1F;
        return "back".equals(directionOf(source)) ? BACK_MULT : 1F;
    }

    // ---- 形態

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (phase == 1 && isAlive() && getHealth() < getMaxHealth() * PHASE2_HP) enterPhase2();
    }

    /** 第二形態へ: 今の技を止めて咆哮、速さを上げる。入る経路はここだけ(戻る経路なし。保存して読み込み時に付け直す)。 */
    public void enterPhase2() {
        phase = 2;
        applyRage();
        bossEvent.setColor(BossEvent.BossBarColor.RED);
        if (moveGoal != null) {
            moveGoal.interrupt();
            moveGoal.force("roar");
        }
    }

    private void applyRage() {
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(RAGE, PHASE2_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("WardenPhase", phase);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        phase = Math.max(1, tag.getInt("WardenPhase"));
        if (phase == 2) {
            applyRage();
            bossEvent.setColor(BossEvent.BossBarColor.RED);
        }
        if (hasCustomName()) bossEvent.setName(getDisplayName());
    }

    // ---- 体力の帯

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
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

    /** ダンジョンで出された時は、咆哮で登場する(相手を見つけた時)。 */
    @Override
    public void onDungeonSpawn() {
        if (moveGoal != null) moveGoal.force("roar");
    }

    // ---- 技

    @Override
    public void onMoveStart(Move move) {
        super.onMoveStart(move);
        spots.clear();
        areas.clear();
    }

    public List<Area> areas() {
        return areas;
    }

    /** 範囲を覚えて、赤いエリアを ticks の間見せる。 */
    private Area show(Area a, int ticks) {
        areas.add(a);
        Telegraphs.show(this, a, ticks);
        return a;
    }

    private static GaleWarden self(MmmoMob m) {
        return (GaleWarden) m;
    }

    private static Area last(MmmoMob m) {
        List<Area> a = self(m).areas;
        return a.isEmpty() ? Area.circle(m.position(), 0) : a.get(a.size() - 1);
    }

    /** 倒れた時: 分け合う距離の中の 1人ずつ、ボスカードを抽選する(その人だけが拾える。AltarBoss と同じ)。 */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide || summoned() || !com.mmmo.loot.BossCards.known(kindId())) return;
        Entity killer = source.getEntity();
        if (!(killer instanceof ServerPlayer) && getKillCredit() instanceof ServerPlayer credit) killer = credit;
        if (!(killer instanceof ServerPlayer player)) return;
        for (ServerPlayer member : com.mmmo.party.Parties.sharing(player)) {
            if (getRandom().nextDouble() >= com.mmmo.loot.BossCards.DROP_CHANCE) continue;
            net.minecraft.world.entity.item.ItemEntity item = spawnAtLocation(com.mmmo.loot.BossCards.stack(kindId()));
            com.mmmo.loot.OwnDrops.mark(item, member);
        }
    }

    private static boolean phase2(MmmoMob m) {
        return m instanceof GaleWarden w && w.phase == 2;
    }

    @Override
    protected List<Move> buildMoves() {
        Move slam = Move.of("slam").range(0, 4.5 * BOSS_GROW).cooldown(40).weight(3).timing(14, 4, 16).grade(HitGrade.HEAVY).noAim();
        slam.onStart((m, t) -> self(m).show(Area.fan(m.position(), m.getYRot(), 4.5 * BOSS_GROW, SLAM_HALF), slam.timing(m).windup()));
        slam.onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, last(m))) Moves.hit(m, slam, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.6), 0.3);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position().add(Moves.facing(m).scale(2.5 * BOSS_GROW)), 2.5);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.5F, 1.4F);
        });
        Move sweep = Move.of("sweep").range(0, 5 * BOSS_GROW).cooldown(60).weight(2).timing(16, 6, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.fan(m.position(), m.getYRot(), 5 * BOSS_GROW, SWEEP_HALF), sweep.timing(m).windup()));
        sweep.onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, last(m))) Moves.hit(m, sweep, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.8), 0.2);
            Moves.fx(m, MobFx.Kind.SWEEP, m.position(), 5);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.6F);
        });
        Move stomp = Move.of("stomp").range(0, STOMP_R).cooldown(120).weight(2).timing(18, 4, 18).grade(HitGrade.HEAVY)
                .unparryable().sign(WIND_COLOR);
        stomp.onStart((m, t) -> self(m).show(Area.circle(m.position(), STOMP_R), stomp.timing(m).windup()));
        stomp.onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, last(m)))
                if (e.onGround()) Moves.hit(m, stomp, e, Moves.atk(m, 1.0F), Moves.flat(m.position(), e.position()).scale(0.4), 0.2, ModEffects.STUN, 20);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), STOMP_R);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.8F);
        });
        Move shot = Move.of("gale_shot").range(5 * BOSS_GROW, 18 * BOSS_GROW).cooldown(80).weight(2).timing(12, 16, 10);
        shot.active((m, t, k) -> {
            if (k % 6 == 0) {
                Moves.shoot(m, HitGrade.LIGHT, 0.8F);
                Moves.sound(m, SoundEvents.BREEZE_SHOOT, 1F, 1F);
            }
        });
        Move charge = Move.of("charge").range(6 * BOSS_GROW, 16 * BOSS_GROW).run(CHARGE_SPEED, 0, 0, CHARGE_HALF).cooldown(160).weight(2).timing(20, 24, 30).grade(HitGrade.HEAVY)
                .unparryable().sign(WIND_COLOR).noAim();
        charge.onStart((m, t) -> self(m).show(Area.line(m.position(), m.getYRot(), charge.runLen(m), CHARGE_HALF), charge.timing(m).windup()));
        charge.onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), CHARGE_SPEED);
                    m.setYRot((float) Math.toDegrees(Math.atan2(-m.moveVec().x, m.moveVec().z)));
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position(), 1.8 * BOSS_GROW))
                        if (m.markOnce("hit" + e.getId())) Moves.hit(m, charge, e, Moves.atk(m, 1.5F), m.moveVec().scale(1.2), 0.4);
                    if (m.horizontalCollision && k > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 1.5 * BOSS_GROW, 0), 1.2);
                        Moves.sound(m, SoundEvents.ANVIL_LAND, 0.7F, 0.5F);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                });
        Move tornado = Move.of("tornado").range(0, TORNADO_RANGE).cooldown(200).weight(2).timing(16, 30, 12).grade(HitGrade.HEAVY)
                .unparryable().when((m, t) -> phase2(m));
        tornado.onFire((m, t) -> {
            for (LivingEntity e : Moves.foes(m, m.position(), TORNADO_RANGE)) {
                Vec3 s = new Vec3(e.getX(), m.getY(), e.getZ());
                spots.add(s);
                self(m).show(Area.circle(s, TORNADO_R), TORNADO_DELAY);
            }
            Moves.sound(m, SoundEvents.BREEZE_CHARGE, 1F, 0.7F);
        }).active((m, t, k) -> {
            if (k == TORNADO_DELAY) {
                for (Vec3 s : spots) {
                    Moves.quake(m, tornado, s, TORNADO_R, Moves.atk(m, 1.2F), 0.2, 0.9, null, 0);
                    Moves.fx(m, MobFx.Kind.GUST, s, TORNADO_R);
                    Moves.fx(m, MobFx.Kind.WIND_STORM, s, 14F, TORNADO_R, WIND_COLOR, true);   // 大技の演出: 吹き上げる竜巻
                }
                Moves.sound(m, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 1F, 0.8F);
            }
        });
        Move guard = Move.of("guard").range(0, 8 * BOSS_GROW).cooldown(220).weight(1).timing(6, 60, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.BREEZE_IDLE_GROUND, 1F, 0.6F));
        Move storm = Move.of("storm").range(0, STORM_R).cooldown(300).weight(2).timing(40, 6, 30).grade(HitGrade.ULTIMATE)
                .unparryable().stance(Stance.CHARGE).sign(WIND_COLOR).when((m, t) -> phase2(m));
        storm.onStart((m, t) -> self(m).show(Area.circle(m.position(), STORM_R), storm.timing(m).windup()));
        storm.onFire((m, t) -> {
            Moves.quake(m, storm, m.position(), STORM_R, Moves.atk(m, 1.8F), 1.2, 0.6, null, 0);
            Moves.fx(m, MobFx.Kind.BURST, m.position(), STORM_R);
            Moves.fx(m, MobFx.Kind.WIND_STORM, m.position(), 30F, STORM_R, WIND_COLOR, true);   // 大技の演出: 嵐の大竜巻
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.6F);
        });
        // 咆哮: 形態の変わり目に force で出すだけ(自分では選ばない)。周りを押し返す
        Move roar = Move.of("roar").cooldown(0).weight(1).timing(0, 30, 10).armor(1000F).when((m, t) -> false);
        roar.onFire((m, t) -> {
            com.mmmo.mob.Roars.play(m, 2F);
            Moves.fx(m, MobFx.Kind.ROAR, m.position(), ROAR_R);
            for (LivingEntity e : Moves.foes(m, m.position(), ROAR_R)) {
                Vec3 v = Moves.flat(m.position(), e.position()).scale(1.2);
                e.push(v.x, 0.4, v.z);
                e.hurtMarked = true;
            }
        });
        return List.of(slam, sweep, stomp, shot, charge, tornado, guard, storm, roar);
    }

    @Override
    public double fxScale() {
        return BOSS_GROW;
    }

}
