package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * 願いの大器の巨像(願いの大祭殿の主。Lv30。依頼者の決定 2026-11-14: 案 A)。灰の王が民の願いを集めた大甕を頭に戴く砂岩の巨像。
 * 技: 叩き潰し(前の円。パリィ可)/ 薙ぎ払い(広い扇。攻めの構え)/ 器の光(相手の周りの円 4 つ、遅れて落ちる。溜めの構え。燃える)/
 * 硬貨の雨(体の周りに円が順に 6 つ降る。遅くなる)/ 地割れ(前への直線を手前から順に割る。パリィ不可)/ 番人を呼ぶ(器の番人 2 体。溜めの構え)/
 * 踏み鳴らし(体の周りの円。パリィ不可。跳べば当たらない。スタン)/ 守り(腕を組む守りの構え)/
 * 願いの奔流(第二形態。甕から火を吐き、前の扇を薙ぐ帯。燃える)/ 王の声(第二形態。体の近くだけ安全な輪。溜めの構え)/ 咆哮。
 * 第二形態(体力 5 割): 甕の胴が割れ、王の声が聞こえる(王の過去の言葉を周りの人へ出す。王の声の技のたびに次の言葉、倒れた時に最後の言葉)。
 * 弱点: 背 1.2 倍、第二形態は背 1.5 倍・前 1.2 倍、崩れ・ダウン・地割れと奔流の後の隙は 2.0 倍。数値は私の判断の初期値。
 */
public class VesselColossus extends AltarBoss {

    public static final String ID = "vessel_colossus";
    public static final int COLOR = 0xFFC860, FIRE = 0xFFA040;
    public static final double PHASE2 = 0.12;
    /** 体の大きさ(模型の 2 倍 × ボスの 1.5 倍)。技の届く所はこれで掛ける。 */
    public static final double S = 2.0 * BOSS_GROW;
    public static final float BACK_MULT = 1.2F, P2_BACK_MULT = 1.5F, P2_FRONT_MULT = 1.2F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("fissure", "torrent");
    public static final double SMASH_AHEAD = 1.5 * S, SMASH_R = 0.85 * S, SWEEP_R = 2.0 * S, SWEEP_HALF = 80, BEAM_R = 1.0 * S, STOMP_R = 2.0 * S;
    public static final double RAIN_R = 0.7 * S, RAIN_SPREAD = 4.0 * S, FISSURE_LEN = 6.0 * S, FISSURE_HALF = 0.5 * S;
    public static final double TORRENT_LEN = 6.0 * S, TORRENT_HALF = 0.4 * S, TORRENT_SWING = 100, VOICE_SAFE = 1.6 * S, VOICE_R = 7.0 * S;
    /** 器の光の数と落ちるまで(発動から tick)。硬貨の雨の数と間隔(tick)と、出てから落ちるまで。地割れの割れる間隔。奔流の打つ間隔。 */
    public static final int BEAMS = 4, BEAM_LAND = 8, RAINS = 6, RAIN_STEP = 4, RAIN_FALL = 10, FISSURE_STEP = 2, FISSURE_SEGS = 6, TORRENT_STEP = 5;
    /** 呼ぶ数・呼べる上限・子のレベルの下げ幅。王の言葉の数(第二形態の入り + 王の声 2 回 + 倒れた時)。 */
    public static final int CALL = 2, CALL_MAX = 2, CALL_LEVEL_DROP = 3, LINES = 4;

    /** 次に出す王の言葉(1 〜 LINES)。保存しない(読み込み後は 2 から)。 */
    private int line = 1;
    private final List<Vec3> pending = new ArrayList<>();

    public VesselColossus(EntityType<? extends VesselColossus> type, Level level) {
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
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public double preferredMin() {
        return 1.0 * S;
    }

    @Override
    public double preferredMax() {
        return 2.2 * S;
    }

    @Override
    public double fxScale() {
        return S;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("vessel_colossus_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 2.7 * S, 0), 1.0 * S, FIRE);
        Moves.fx(this, MobFx.Kind.COIN_BURST, position(), 1.2 * S, COLOR);
        speak();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide && !summoned()) {
            line = LINES;
            speak();
        }
    }

    /** 王の言葉を、近くの人へ出す(boss.mmmo.vessel_colossus.voice<n>)。 */
    public void speak() {
        if (!(level() instanceof ServerLevel sl)) return;
        int n = Math.min(line, LINES);
        Component c = Component.translatable("boss.mmmo." + ID + ".voice" + n);
        for (ServerPlayer p : sl.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(48))) p.sendSystemMessage(c);
        if (line < LINES - 1) line++;
    }

    public int nextLine() {
        return line;
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        boolean back = "back".equals(directionOf(source));
        if (phase() == 2) return back ? P2_BACK_MULT : P2_FRONT_MULT;
        return back ? BACK_MULT : 1F;
    }

    // ---- 動き(第二形態の割れた甕は別の層で流し続ける。技の動きが同じ骨を書く時は技が勝つ)

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation broken = RawAnimation.begin().thenLoop("animation." + ID + ".phase2");
        controllers.add(new AnimationController<>(this, "broken", 10, state -> phase() == 2 ? state.setAndContinue(broken) : PlayState.STOP));
        super.registerControllers(controllers);
    }

    // ---- 技

    public int guardsNearby() {
        return level().getEntitiesOfClass(UrnGuard.class, new AABB(blockPosition()).inflate(32), g -> g.isAlive() && g.summoned()).size();
    }

    private void callGuards(LivingEntity t) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int i = 0; i < CALL; i++) {
            UrnGuard g = ModEntityTypes.URN_GUARD.get().create(sl);
            if (g == null) continue;
            Vec3 side = Moves.facing(this).yRot((float) Math.PI / 2).scale(i == 0 ? 1.6 * S : -1.6 * S);
            g.moveTo(getX() + side.x, getY(), getZ() + side.z, getYRot(), 0F);
            g.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            g.setMobLevel(Math.max(1, mobLevel() - CALL_LEVEL_DROP));
            g.setPartySize(partySize());
            g.setSummoned(true);
            if (t != null && t.isAlive()) g.setTarget(t);
            sl.addFreshEntity(g);
            Moves.fx(this, MobFx.Kind.APPEAR, g.position(), 1.5, COLOR);
        }
    }

    private static VesselColossus self(MmmoMob m) {
        return (VesselColossus) m;
    }

    @Override
    protected List<Move> buildMoves() {
        Move smash = Move.of("smash").range(0, SMASH_AHEAD + SMASH_R).cooldown(36).weight(4).timing(20, 4, 22).grade(HitGrade.HEAVY).noAim();
        smash.onStart((m, t) -> self(m).show(Area.circle(self(m).ahead(SMASH_AHEAD), SMASH_R), self(m).windup(smash)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, smash, e, Moves.atk(m, 1.4F), Moves.flat(a.origin(), e.position()).scale(0.7), 0.4);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), SMASH_R, COLOR);
                    Moves.sound(m, SoundEvents.STONE_BREAK, 1.6F, 0.5F);
                });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(70).weight(3).timing(18, 6, 18).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWEEP_R, SWEEP_HALF), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, sweep, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(1.0), 0.3);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 1.0, 0), SWEEP_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 0.4F);
                });
        Move beam = Move.of("beam").range(0, 8 * S).cooldown(140).weight(3).timing(24, 10, 18).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(FIRE).noAim();
        beam.onStart((m, t) -> {
            for (Vec3 p : self(m).spots(t, BEAMS, 1.4 * S, 8 * S)) self(m).show(Area.circle(p, BEAM_R), self(m).windup(beam) + BEAM_LAND);
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 1.4F, 0.6F);
        }).active((m, t, k) -> {
            if (k != BEAM_LAND - 1) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, beam, e, Moves.atk(m, 1.3F), Vec3.ZERO, 0.3, ModEffects.BURN, 80);
                Moves.fx(m, MobFx.Kind.FIRE_ERUPT, a.origin(), BEAM_R, FIRE);
            }
            Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1.6F, 0.6F);
        });
        Move rain = Move.of("coin_rain").range(0, 8 * S).cooldown(200).weight(2).timing(26, 24, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        rain.onStart((m, t) -> {
            VesselColossus q = self(m);
            q.pending.clear();
            q.pending.addAll(q.spots(t, RAINS, RAIN_SPREAD * 0.5, 8 * S));
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.6F, 0.6F);
        }).active((m, t, k) -> {
            VesselColossus q = self(m);
            int i = k / RAIN_STEP;
            if (k % RAIN_STEP == 0 && i < q.pending.size()) q.show(Area.circle(q.pending.get(i), RAIN_R), RAIN_FALL);
            int land = k - RAIN_FALL;
            if (land >= 0 && land % RAIN_STEP == 0 && land / RAIN_STEP < q.areas.size()) {
                Area a = q.areas.get(land / RAIN_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    if (Moves.hit(m, rain, e, Moves.atk(m, 0.8F), Vec3.ZERO, 0.1)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
                }
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), RAIN_R, COLOR);
                Moves.fx(m, MobFx.Kind.COIN_BURST, a.origin(), RAIN_R, COLOR);
                Moves.sound(m, SoundEvents.CHAIN_PLACE, 1.2F, 1.4F);
            }
        });
        Move fissure = Move.of("fissure").range(0, FISSURE_LEN).cooldown(160).weight(3).timing(22, 14, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        fissure.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), FISSURE_LEN, FISSURE_HALF), self(m).windup(fissure) + FISSURE_STEP * FISSURE_SEGS))
                .active((m, t, k) -> {
                    if (k % FISSURE_STEP != 0 || k / FISSURE_STEP >= FISSURE_SEGS) return;
                    int i = k / FISSURE_STEP;
                    Area line = self(m).areas.get(0);
                    Vec3 dir = Vec3.directionFromRotation(0, line.yaw());
                    double seg = FISSURE_LEN / FISSURE_SEGS;
                    Vec3 c = line.origin().add(dir.scale(seg * (i + 0.5)));
                    for (LivingEntity e : Moves.foes(m, c, Math.max(seg * 0.6, FISSURE_HALF)))
                        if (line.contains(e.position(), 0.3) && m.markOnce("f" + e.getId()))
                            Moves.hit(m, fissure, e, Moves.atk(m, 1.5F), Vec3.ZERO, 0.6);
                    Moves.fx(m, MobFx.Kind.DUST, c, seg * 0.6, 0xD8BC84);
                    Moves.sound(m, SoundEvents.STONE_BREAK, 1.4F, 0.6F);
                });
        Move call = Move.of("call").range(0, 10 * S).cooldown(500).weight(2).timing(20, 20, 12).stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> self(m).guardsNearby() < CALL_MAX);
        call.onStart((m, t) -> Moves.sound(m, SoundEvents.BEACON_ACTIVATE, 1.6F, 0.6F))
                .active((m, t, k) -> {
                    if (k == 8) self(m).callGuards(t);
                });
        Move stomp = Move.of("stomp").range(0, STOMP_R - 1).cooldown(140).weight(2).timing(22, 4, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        stomp.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), STOMP_R), self(m).windup(stomp)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (e.onGround()) Moves.hit(m, stomp, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(0.6), 0.3, ModEffects.STUN, 20);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), STOMP_R, COLOR);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.5F);
                });
        Move guard = Move.of("guard").range(0, 8 * S).cooldown(260).weight(1).timing(6, 60, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.STONE_PLACE, 1.6F, 0.5F));
        Move torrent = Move.of("torrent").range(0, TORRENT_LEN).cooldown(240).weight(3).timing(30, 40, 20).grade(HitGrade.HEAVY).unparryable().sign(FIRE).noAim()
                .when((m, t) -> phase2(m));
        torrent.onStart((m, t) -> {
            self(m).show(Area.fan(self(m).feet(), m.getYRot(), TORRENT_LEN, TORRENT_SWING / 2.0 + 8), self(m).windup(torrent) + 40);
            Moves.sound(m, SoundEvents.BLAZE_AMBIENT, 2F, 0.4F);
        }).active((m, t, k) -> {
            Area fan = self(m).areas.get(0);
            float yaw = (float) (fan.yaw() - TORRENT_SWING / 2.0 + TORRENT_SWING * k / 40.0);
            if (k % TORRENT_STEP != 0) return;
            Area beamLine = Area.line(self(m).feet(), yaw, TORRENT_LEN, TORRENT_HALF);
            for (LivingEntity e : Moves.foesIn(m, beamLine)) {
                e.invulnerableTime = 0;
                Moves.hit(m, torrent, e, Moves.atk(m, 0.6F), Vec3.ZERO, 0.05, ModEffects.BURN, 60);
            }
            Vec3 dir = Vec3.directionFromRotation(0, yaw);
            if (m.level() instanceof net.minecraft.server.level.ServerLevel sl)
                MobFx.play(sl, MobFx.Kind.FLAME_BREATH, self(m).feet().add(dir.scale(1.0 * m.sizeScale())), yaw, TORRENT_LEN * m.sizeScale(), FIRE);
            Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1.0F, 0.5F);
        });
        Move voice = Move.of("voice").range(0, VOICE_R).cooldown(400).weight(2).timing(40, 40, 24).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(FIRE).noAim()
                .when((m, t) -> phase2(m));
        voice.onStart((m, t) -> {
            self(m).show(Area.ring(self(m).feet(), VOICE_SAFE, VOICE_R), self(m).windup(voice));
            self(m).speak();
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, voice, e, Moves.atk(m, 1.8F), Moves.flat(m.position(), e.position()).scale(0.8), 0.4, ModEffects.BURN, 80);
            Moves.fx(m, MobFx.Kind.ROAR, m.position(), VOICE_R, FIRE);
            Moves.sound(m, SoundEvents.WITHER_SPAWN, 0.8F, 1.4F);
        });
        return List.of(smash, sweep, beam, rain, fissure, call, stomp, guard, torrent, voice, roarMove(COLOR));
    }

    // ---- レイドの大技(2026-11-25。依頼者の決定: 器の封印(塔踏み)と井戸の渦)
    /**
     * 器の封印(動き raid_seal。溜め 30・発動 6・硬直 22): 巨像の周りに封印の円が sealCount 個(参加者 2 人につき 1 つ・SEAL_MAX まで)出る。金の輪が満ちるまで(SEAL_TIME)に、
     * 円ごとに誰かが中に居れば封じられる(その瞬間に居ればよい。巨像はその間も戦う)。誰も居なかった円からは願いの火が溢れ、場の全員が最大体力の SEAL_FAIL を失い、燃える(円の数だけ重なる)。
     * 井戸の渦(動き raid_well。溜め 40・発動 6・硬直 26): 狙った相手の足元を真ん中に、半径 WELL_R の階段井戸が開く。WELL_TIME の間、中の人は真ん中へ引き寄せられる(mob/fx/Pull)。
     * 底(半径 WELL_EYE)に居ると WELL_HIT_EVERY ごとに傷と燃焼。終わりに底から願いの火が噴き上がり(半径 WELL_END_R)、大きな傷。巨像はその間も戦う(鯨の渦潮との違い)。
     * 数値・置き方は私の判断の初期値。
     */
    public static final int SEAL_COOLDOWN = 1400, SEAL_TIME = 110, SEAL_MAX = 4, SEAL_BURN = 80, WELL_COOLDOWN = 1500, WELL_TIME = 140, WELL_HIT_EVERY = 10;
    public static final float SEAL_AT = 0.85F, SEAL_FAIL = 0.35F, WELL_AT = 0.65F, WELL_EYE_ATK = 0.5F, WELL_END_ATK = 2.0F;
    public static final double SEAL_R = 3.0, SEAL_NEAR = 7, SEAL_FAR = 13, SEAL_REACH = 64, WELL_R = 18, WELL_EYE = 4.5, WELL_END_R = 7, WELL_PULL = 0.07;

    private final List<Vec3> seals = new ArrayList<>();
    private long sealAt;
    private Vec3 wellAt = Vec3.ZERO;
    private long wellFrom, wellUntil;
    private Move wellMove;

    /** 封印の円の数(純関数): 参加者 2 人につき 1 つ(切り上げ)。1 〜 SEAL_MAX。 */
    public static int sealCount(int players) {
        return Math.max(1, Math.min(SEAL_MAX, (players + 1) / 2));
    }

    /** その円に誰かが居るか(純関数): 円の真ん中から水平に r 以内。 */
    public static boolean soaked(Vec3 seal, double r, List<Vec3> people) {
        for (Vec3 p : people) if (GrudgeWhale.hdist(seal, p) <= r && Math.abs(p.y - seal.y) < 4) return true;
        return false;
    }

    public int sealsNow() {
        return seals.size();
    }

    public boolean wellOpen() {
        return wellUntil > 0;
    }

    @Override
    protected List<Move> raidMoves() {
        List<Move> out = new ArrayList<>(super.raidMoves());
        Move seal = Move.of("raid_seal").range(0, SEAL_REACH).cooldown(SEAL_COOLDOWN).weight(4).timing(30, 6, 22).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE)
                .noAim().sign(COLOR).when((m, t) -> self(m).raid() && self(m).seals.isEmpty() && m.getHealth() < m.getMaxHealth() * SEAL_AT);
        seal.onStart((m, t) -> {
            com.mmmo.world.Raids.announce(self(m), net.minecraft.network.chat.Component.translatable("mmmo.raid.seal"));
            Moves.fx(m, MobFx.Kind.GATHER, m.position().add(0, 2.4 * S, 0), 1.2 * S, COLOR);
            Moves.sound(m, SoundEvents.BELL_RESONATE, 3F, 0.6F);
        }).onFire((m, t) -> {
            VesselColossus w = self(m);
            if (!(m.level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
            int n = sealCount(Math.max(1, w.raidPlayers()));
            double off = m.getRandom().nextDouble() * Math.PI * 2;
            List<Vec3> at = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                double a = off + Math.PI * 2 * i / n + (m.getRandom().nextDouble() - 0.5) * 0.5, d = SEAL_NEAR + m.getRandom().nextDouble() * (SEAL_FAR - SEAL_NEAR);
                at.add(m.position().add(Math.cos(a) * d, 0, Math.sin(a) * d));
            }
            w.openSeals(sl, at);
        });
        out.add(seal);
        Move well = Move.of("raid_well").range(0, 60).cooldown(WELL_COOLDOWN).weight(4).timing(40, 6, 26).grade(HitGrade.ULTIMATE).unparryable()
                .noAim().sign(FIRE).when((m, t) -> self(m).raid() && !self(m).wellOpen() && m.getHealth() < m.getMaxHealth() * WELL_AT);
        well.onStart((m, t) -> {
            VesselColossus w = self(m);
            var tm = well.timing(m);
            w.wellAt = t != null ? new Vec3(t.getX(), m.getY(), t.getZ()) : m.position();
            w.show(Area.circle(w.wellAt, WELL_R / m.sizeScale()), tm.windup());
            if (m.level() instanceof net.minecraft.server.level.ServerLevel sl) MobFx.play(sl, MobFx.Kind.STEPWELL, w.wellAt, tm.windup() + WELL_TIME, WELL_R, FIRE);
            com.mmmo.world.Raids.announce(w, net.minecraft.network.chat.Component.translatable("mmmo.raid.well"));
            Moves.sound(m, SoundEvents.ELDER_GUARDIAN_CURSE, 2F, 0.5F);
        }).onFire((m, t) -> {
            if (m.level() instanceof net.minecraft.server.level.ServerLevel sl) self(m).openWell(sl);
        });
        wellMove = well;
        out.add(well);
        return out;
    }

    /** 封印の円を出す。 */
    public void openSeals(net.minecraft.server.level.ServerLevel sl, List<Vec3> at) {
        seals.clear();
        seals.addAll(at);
        sealAt = sl.getGameTime() + SEAL_TIME;
        for (Vec3 s : at) {
            MobFx.play(sl, MobFx.Kind.SEAL_TOWER, s, SEAL_TIME, SEAL_R, COLOR);
            sl.playSound(null, s.x, s.y, s.z, SoundEvents.AMETHYST_BLOCK_CHIME, net.minecraft.sounds.SoundSource.HOSTILE, 2.5F, 0.6F);
        }
    }

    /** 井戸を開く(引き寄せを始める)。 */
    public void openWell(net.minecraft.server.level.ServerLevel sl) {
        wellFrom = sl.getGameTime();
        wellUntil = wellFrom + WELL_TIME;
        com.mmmo.mob.fx.Pull.start(sl, wellAt, WELL_R, WELL_PULL, WELL_TIME);
        com.mmmo.mob.fx.Telegraphs.show(this, Area.circle(wellAt, WELL_EYE / sizeScale()), WELL_TIME);      // 底(居続けると傷)
        sl.playSound(null, wellAt.x, wellAt.y, wellAt.z, SoundEvents.CONDUIT_ACTIVATE, net.minecraft.sounds.SoundSource.HOSTILE, 3F, 0.4F);
    }

    /** テスト用: 井戸の場所を決める。 */
    public void setWellSpot(Vec3 at) {
        wellAt = at;
    }

    private List<LivingEntity> around(Vec3 c, double r) {
        return level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r, 4, r), e -> Moves.foe(this, e) && GrudgeWhale.hdist(c, e.position()) <= r);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level() instanceof net.minecraft.server.level.ServerLevel sl) tickRaidVessel(sl);
    }

    /** 封印の円と井戸の進み(毎 tick)。 */
    public void tickRaidVessel(net.minecraft.server.level.ServerLevel sl) {
        long now = sl.getGameTime();
        if (!seals.isEmpty() && now >= sealAt) {
            List<Vec3> people = new ArrayList<>();
            for (LivingEntity e : around(position(), SEAL_REACH)) people.add(e.position());
            resolveSeals(sl, people);
        }
        if (wellUntil > 0) {
            long k = now - wellFrom;
            if (now >= wellUntil) {
                // 底から願いの火が噴き上がる
                for (LivingEntity e : around(wellAt, WELL_END_R)) {
                    e.invulnerableTime = 0;
                    if (wellMove != null) Moves.hit(this, wellMove, e, Moves.atk(this, WELL_END_ATK), Moves.flat(wellAt, e.position()).scale(1.0), 0.6, ModEffects.BURN, 80);
                }
                MobFx.play(sl, MobFx.Kind.FIRE_BLAST, wellAt, 0F, WELL_END_R, FIRE);
                sl.playSound(null, wellAt.x, wellAt.y, wellAt.z, SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.HOSTILE, 3F, 0.5F);
                wellUntil = 0;
            } else if (k % WELL_HIT_EVERY == 0) {
                for (LivingEntity e : around(wellAt, WELL_EYE)) {
                    e.invulnerableTime = 0;
                    if (wellMove != null) Moves.hit(this, wellMove, e, Moves.atk(this, WELL_EYE_ATK), Vec3.ZERO, 0.05, ModEffects.BURN, 40);
                }
                if (k % 20 == 0) sl.playSound(null, wellAt.x, wellAt.y, wellAt.z, SoundEvents.SAND_BREAK, net.minecraft.sounds.SoundSource.HOSTILE, 3F, 0.5F);
            }
        }
    }

    /** 封印の円の結果: 人の居る円は封じられ、居ない円からは願いの火が溢れる。溢れた円の数。 */
    public int resolveSeals(net.minecraft.server.level.ServerLevel sl, List<Vec3> people) {
        int failed = 0;
        for (Vec3 s : seals) {
            if (soaked(s, SEAL_R, people)) {
                MobFx.play(sl, MobFx.Kind.COIN_BURST, s, SEAL_R, COLOR);
                sl.playSound(null, s.x, s.y, s.z, SoundEvents.BELL_BLOCK, net.minecraft.sounds.SoundSource.HOSTILE, 2.5F, 1.3F);
                sl.playSound(null, s.x, s.y, s.z, SoundEvents.CHAIN_PLACE, net.minecraft.sounds.SoundSource.HOSTILE, 2F, 0.7F);
            } else {
                failed++;
                MobFx.play(sl, MobFx.Kind.FIRE_BLAST, s, 0F, SEAL_R * 1.6, FIRE);
                sl.playSound(null, s.x, s.y, s.z, SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.HOSTILE, 3F, 0.6F);
            }
        }
        int total = seals.size();
        seals.clear();
        if (failed > 0) {
            for (LivingEntity e : around(position(), SEAL_REACH)) {
                e.invulnerableTime = 0;
                e.hurt(damageSources().indirectMagic(this, this), e.getMaxHealth() * SEAL_FAIL * failed);
                if (e.isAlive()) e.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModEffects.BURN, SEAL_BURN, 0));
            }
            com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.seal.fail", failed));
        } else com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.seal.done", total));
        return failed;
    }
}
