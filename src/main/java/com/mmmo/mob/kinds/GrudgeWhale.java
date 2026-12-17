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
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * 恨みの鯨(ノクトの祭壇「鯨の骨の浜」の主。Lv49。依頼者の決定 2026-11-15: 鯨にして浮遊させる。願いの裏返し 一撃 → 恨む)。
 * 湿地へ迷い込んで銛打ちに仕留められた鯨の恨みが、骨から抜け出して宙を泳ぐ。背と脇腹に仕留め損ねた者たちの銛と櫂が刺さったまま(傷口は澱の色に光る)。
 * 当たり判定は地面から立つ柱で、見た目だけが浮く(迷い火と同じ)。
 * 技: 呑み込み(前の扇。パリィ可)/ 尾びれの打ちつけ(後ろの広い扇。攻めの構え)/ 胸びれの薙ぎ(自分の周りの円)/
 * 恨みの銛(背の銛を撃ち返す。相手の周りに 5 本、第二形態 7 本。遅れて刺さる。出血)/ 浮上と墜落(高く上がり、相手の所へ体ごと落ちる。大きな円)/
 * 鯨の歌(自分の周りの輪。近くは安全。スタン)/ 澱の泡の網(相手の周りの大きな円を泡で囲み、閉じる。毒と鈍り)/
 * 恨みの雨(第二形態。相手の周りに銛が 3 回降る)/ 咆哮。
 * 第二形態(体力が半分を切る): 傷口が開いて澱が噴く(弱点: 背中 = 尾の側の傷 1.5 倍)。崩れ・ダウン・墜落と恨みの雨の後の隙は 2.0 倍。
 * 参考: ザトウクジラ(尾びれを上下に打つ・尾の叩きつけ・跳び上がって落ちる・泡の網・歌)、パオウルムー(宙に浮いて上から押し潰す)、
 * アマツマガツチ(浮いたまま薙ぐ・上昇から叩きつけ)。形・名前は写さない。数値は私の判断の初期値。
 */
public class GrudgeWhale extends AltarBoss implements com.mmmo.mob.prop.IceProp.Owner {

    public static final String ID = "grudge_whale";
    public static final int COLOR = 0x8A78E6, HIDE = 0x36404E, FOG = 0x6A6090;
    public static final double PHASE2 = 0.12;
    public static final float BACK_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("breach", "deluge");
    public static final double GULP_R = 6.0 * BOSS_GROW, GULP_HALF = 34, TAIL_R = 7.0 * BOSS_GROW, TAIL_HALF = 70, FIN_R = 6.0 * BOSS_GROW,
            HARPOON_R = 1.6 * BOSS_GROW, HARPOON_SPREAD = 4.5 * BOSS_GROW, BREACH_R = 4.5 * BOSS_GROW, SONG_IN = 3.5 * BOSS_GROW, SONG_OUT = 10 * BOSS_GROW,
            FOG_R = 5.5 * BOSS_GROW, DELUGE_R = 1.6 * BOSS_GROW, DELUGE_SPREAD = 7.0 * BOSS_GROW;
    /** 銛の数(第一形態 / 第二形態)と刺さる tick(発動から)。出血・スタン・毒・鈍りの長さ。泡の網が閉じる tick。恨みの雨の回数・1 回の本数・間隔(tick)。 */
    public static final int HARPOONS = 5, HARPOONS_2 = 7, HARPOON_FALL = 8, BLEED_TICKS = 80, SONG_STUN = 30, FOG_POISON = 100, FOG_SLOW = 80, FOG_CLOSE = 26,
            DELUGE_WAVES = 3, DELUGE_PER_WAVE = 6, DELUGE_GAP = 12;

    public GrudgeWhale(EntityType<? extends GrudgeWhale> type, Level level) {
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
        return HitMaterial.FLESH;
    }

    @Override
    public double preferredMin() {
        return 4.0;
    }

    @Override
    public double preferredMax() {
        return 10.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.BLUE : BossEvent.BossBarColor.PURPLE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("grudge_whale_rage");
    }

    @Override
    protected void onPhase2Roar() {
        // 傷口が開いて澱が噴く
        Moves.fx(this, MobFx.Kind.DREG_BLAST, position(), 4.5, COLOR);
        Moves.fx(this, MobFx.Kind.RAIN, position().add(0, 3.5 * BOSS_GROW, 0), 4.0, COLOR);
        Moves.sound(this, SoundEvents.ELDER_GUARDIAN_CURSE, 1.2F, 0.5F);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation open = RawAnimation.begin().thenLoop("animation." + ID + ".phase2");
        controllers.add(new AnimationController<>(this, "open", 10, state -> phase() == 2 ? state.setAndContinue(open) : PlayState.STOP));
        super.registerControllers(controllers);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        return phase() == 2 && "back".equals(directionOf(source)) ? BACK_MULT : 1F;
    }

    private static GrudgeWhale self(MmmoMob m) {
        return (GrudgeWhale) m;
    }

    @Override
    protected List<Move> buildMoves() {
        Move gulp = Move.of("gulp").range(0, GULP_R).cooldown(36).weight(4).timing(14, 6, 16).grade(HitGrade.HEAVY).noAim();
        gulp.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), GULP_R, GULP_HALF), self(m).windup(gulp)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, gulp, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(-0.4), 0.3);
                    Moves.sound(m, SoundEvents.GENERIC_EAT, 2F, 0.4F);
                });
        Move tail = Move.of("tail").range(0, TAIL_R).cooldown(70).weight(3).timing(16, 5, 18).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, tail, e, Moves.atk(m, 1.4F), Moves.flat(m.position(), e.position()).scale(1.0), 0.5);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, self(m).ahead(-TAIL_R * 0.6), TAIL_R * 0.5, HIDE);
                    Moves.sound(m, SoundEvents.GENERIC_SPLASH, 2F, 0.4F);
                });
        Move fin = Move.of("fin").range(0, FIN_R).cooldown(80).weight(3).timing(14, 6, 16).grade(HitGrade.HEAVY).noAim();
        fin.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), FIN_R), self(m).windup(fin)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, fin, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.9), 0.3);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), FIN_R, HIDE);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.4F);
                });
        Move harpoons = Move.of("harpoons").range(0, 16 * BOSS_GROW).cooldown(150).weight(3).timing(20, 12, 18).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim();
        harpoons.onStart((m, t) -> {
            GrudgeWhale s = self(m);
            for (Vec3 c : s.spots(t, phase2(m) ? HARPOONS_2 : HARPOONS, HARPOON_SPREAD, 16 * BOSS_GROW)) s.show(Area.circle(c, HARPOON_R), s.windup(harpoons) + HARPOON_FALL);
            Moves.sound(m, SoundEvents.TRIDENT_RETURN, 1.6F, 0.6F);
        }).onFire((m, t) -> Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 2F, 0.6F))
                .active((m, t, k) -> {
                    if (k != HARPOON_FALL - 1) return;
                    for (Area a : self(m).areas) {
                        for (LivingEntity e : Moves.foesIn(m, a))
                            if (self(m).markOnce("h" + e.getId())) Moves.hit(m, harpoons, e, Moves.atk(m, 1.1F), Vec3.ZERO, 0.1, ModEffects.BLEED, BLEED_TICKS);
                        Moves.fx(m, MobFx.Kind.DUST, a.origin(), HARPOON_R, 0x5A5048);
                        Moves.fx(m, MobFx.Kind.DREG_GEYSER, a.origin(), HARPOON_R, COLOR);
                    }
                    Moves.sound(m, SoundEvents.TRIDENT_HIT, 2F, 0.6F);
                });
        Move breach = Move.of("breach").range(4 * BOSS_GROW, 16 * BOSS_GROW).cooldown(220).weight(2).timing(30, 14, 34).grade(HitGrade.ULTIMATE).unparryable().sign(COLOR).noAim();
        breach.onStart((m, t) -> {
            self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), BREACH_R), self(m).windup(breach));
            Moves.sound(m, SoundEvents.ELDER_GUARDIAN_AMBIENT, 2F, 0.5F);
        }).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            m.teleportTo(a.origin().x, a.origin().y, a.origin().z);
            for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, breach, e, Moves.atk(m, 1.9F), Moves.flat(a.origin(), e.position()).scale(0.9), 0.5);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), BREACH_R, HIDE);
            Moves.fx(m, MobFx.Kind.DREG_BLAST, a.origin(), BREACH_R, COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.4F, 0.5F);
        });
        Move song = Move.of("song").range(SONG_IN, SONG_OUT).cooldown(150).weight(3).timing(24, 16, 20).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim();
        song.onStart((m, t) -> {
            self(m).show(Area.ring(self(m).feet(), SONG_IN, SONG_OUT), self(m).windup(song));
            Moves.sound(m, SoundEvents.ELDER_GUARDIAN_AMBIENT, 2F, 0.7F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, song, e, Moves.atk(m, 0.8F), Vec3.ZERO, 0.0, ModEffects.STUN, SONG_STUN);
            Moves.fx(m, MobFx.Kind.ROAR, m.position(), SONG_OUT, COLOR);
        });
        Move fog = Move.of("fog").range(0, 14 * BOSS_GROW).cooldown(180).weight(3).timing(18, 30, 18).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(FOG).noAim();
        fog.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), FOG_R), self(m).windup(fog) + FOG_CLOSE))
                .active((m, t, k) -> {
                    Area a = self(m).areas.get(0);
                    if (k < FOG_CLOSE && k % 5 == 0) {
                        // 泡の輪が外から内へ閉じてゆく
                        double r = FOG_R * (1 - (double) k / FOG_CLOSE);
                        for (int i = 0; i < 8; i++) {
                            double ang = i * Math.PI / 4 + k * 0.1;
                            Moves.fx(m, MobFx.Kind.SPORES, a.origin().add(Math.cos(ang) * r, 0.5, Math.sin(ang) * r), 1.0, FOG);
                        }
                        Moves.sound(m, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 1.2F, 0.6F);
                    }
                    if (k != FOG_CLOSE - 1) return;
                    for (LivingEntity e : Moves.foesIn(m, a))
                        if (Moves.hit(m, fog, e, Moves.atk(m, 1.2F), Vec3.ZERO, 0.6, ModEffects.POISON, FOG_POISON))
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FOG_SLOW, 1));
                    Moves.fx(m, MobFx.Kind.BURST, a.origin(), FOG_R, FOG);
                    Moves.sound(m, SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 2F, 0.6F);
                });
        Move deluge = Move.of("deluge").range(0, 18 * BOSS_GROW).cooldown(260).weight(3).timing(34, 40, 34).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        deluge.onStart((m, t) -> {
            GrudgeWhale s = self(m);
            for (int w = 0; w < DELUGE_WAVES; w++)
                for (Vec3 c : s.spots(t, DELUGE_PER_WAVE, DELUGE_SPREAD * (0.6 + 0.3 * w), 18 * BOSS_GROW)) s.show(Area.circle(c, DELUGE_R), s.windup(deluge) + w * DELUGE_GAP);
            Moves.sound(m, SoundEvents.ELDER_GUARDIAN_CURSE, 1.6F, 0.6F);
        }).active((m, t, k) -> {
            if (k % DELUGE_GAP != 0 || k / DELUGE_GAP >= DELUGE_WAVES) return;
            int w = k / DELUGE_GAP;
            List<Area> all = self(m).areas;
            for (int i = w * DELUGE_PER_WAVE; i < Math.min(all.size(), (w + 1) * DELUGE_PER_WAVE); i++) {
                Area a = all.get(i);
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (self(m).markOnce("d" + w + "_" + e.getId())) Moves.hit(m, deluge, e, Moves.atk(m, 1.2F), Vec3.ZERO, 0.2, ModEffects.BLEED, BLEED_TICKS);
                Moves.fx(m, MobFx.Kind.DUST, a.origin(), DELUGE_R, 0x5A5048);
                Moves.fx(m, MobFx.Kind.DREG_GEYSER, a.origin(), DELUGE_R, COLOR);
            }
            Moves.sound(m, SoundEvents.TRIDENT_HIT, 2F, 0.5F + w * 0.15F);
        });
        return List.of(gulp, tail, fin, harpoons, breach, song, fog, deluge, roarMove(COLOR));
    }

    // ---- レイドの大技(2026-11-25。依頼者の確認: 渦潮 = 全員を中心へ引き寄せる・中心は大きな傷・外へ走り続けて耐える、銛の綱 = 数人を綱でつなぐ・引きずられる・仲間が綱を切る)
    /**
     * 渦潮(動き raid_vortex。時刻は表から: 溜め 36・発動 110・硬直 30): 鯨の足元を真ん中に、半径 VORTEX_R の渦が回る。発動の間、中の人は真ん中へ引き寄せられる(mob/fx/Pull)。
     * 真ん中の目(半径 VORTEX_EYE)に居ると VORTEX_HIT_EVERY ごとに傷。終わりに渦が弾け(半径 VORTEX_END_R)、大きな傷と打ち上げ。鯨はその間動かないので、目の縁で叩き続けるかは賭け。
     * 銛の綱(動き raid_rope。溜め 30・発動 8・硬直 26): 狙われた人(3 人につき 1 人・ROPE_MAX まで・全員はつながない。1 人の時はその人)に印が付いて回り、綱(mob/prop/IceProp の ROPE)でつなぐ。
     * つながれた人は ROPE_YANK ごとに鯨の方へ引きずられて傷を受ける(ROPE_SLACK より離れている時)。綱の結び目を誰かが壊せば外れ、ROPE_LIFE の間に切れないと鯨の口元へ引き寄せられて最大体力の ROPE_FAIL を失い、出血。
     * 綱の体力 = 主の最大体力の ROPE_HP ÷ 参加者の数。数値・狙い方は私の判断の初期値。
     */
    public static final int VORTEX_COOLDOWN = 1500, VORTEX_HIT_EVERY = 10, ROPE_COOLDOWN = 1300, ROPE_LIFE = 240, ROPE_YANK = 12, ROPE_MAX = 4;
    public static final float VORTEX_AT = 0.85F, VORTEX_EYE_ATK = 0.5F, VORTEX_END_ATK = 2.2F, ROPE_AT = 0.7F, ROPE_HP = 0.012F, ROPE_FAIL = 0.6F, ROPE_YANK_ATK = 0.2F;
    public static final double VORTEX_R = 22, VORTEX_EYE = 5, VORTEX_END_R = 8, VORTEX_PULL = 0.07, ROPE_REACH = 60, ROPE_SLACK = 6, ROPE_MARK = 1.3, ROPE_PULL = 0.6;

    private final List<java.util.UUID> ropeMarks = new java.util.ArrayList<>();
    private int ropeMarking;
    private final List<com.mmmo.mob.prop.IceProp> ropes = new java.util.ArrayList<>();
    private Move ropeMove;

    /** 綱でつなぐ人数(純関数): 3 人につき 1 人(ROPE_MAX まで)。2 人以上なら必ず 1 人は自由に残す。1 人の時はその人。 */
    public static int ropeCount(int players) {
        if (players <= 1) return Math.max(0, players);
        return Math.min(players - 1, Math.min(ROPE_MAX, Math.max(1, players / 3)));
    }

    public int ropeCountNow() {
        return ropes.size();
    }

    @Override
    protected List<Move> raidMoves() {
        List<Move> out = new java.util.ArrayList<>(super.raidMoves());
        Move vortex = Move.of("raid_vortex").range(0, VORTEX_R).cooldown(VORTEX_COOLDOWN).weight(4).timing(36, 110, 30).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE)
                .noAim().sign(COLOR).when((m, t) -> self(m).raid() && m.getHealth() < m.getMaxHealth() * VORTEX_AT);
        vortex.onStart((m, t) -> {
            GrudgeWhale w = self(m);
            var tm = vortex.timing(m);
            w.show(Area.circle(w.feet(), VORTEX_R / m.sizeScale()), tm.windup());
            if (m.level() instanceof net.minecraft.server.level.ServerLevel sl) MobFx.play(sl, MobFx.Kind.VORTEX, w.feet(), tm.windup() + tm.active(), VORTEX_R, COLOR);
            com.mmmo.world.Raids.announce(w, net.minecraft.network.chat.Component.translatable("mmmo.raid.vortex"));
            Moves.sound(m, SoundEvents.ELDER_GUARDIAN_CURSE, 2.5F, 0.4F);
        }).onFire((m, t) -> {
            GrudgeWhale w = self(m);
            var tm = vortex.timing(m);
            if (m.level() instanceof net.minecraft.server.level.ServerLevel sl) com.mmmo.mob.fx.Pull.start(sl, w.feet(), VORTEX_R, VORTEX_PULL, tm.active());
            w.show(Area.circle(w.feet(), VORTEX_EYE / m.sizeScale()), tm.active());      // 目(居続けると傷)
            Moves.sound(m, SoundEvents.CONDUIT_ACTIVATE, 3F, 0.5F);
        }).active((m, t, k) -> {
            GrudgeWhale w = self(m);
            int len = vortex.timing(m).active();
            if (k % VORTEX_HIT_EVERY == 0) {
                for (LivingEntity e : w.near(VORTEX_EYE)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, vortex, e, Moves.atk(m, VORTEX_EYE_ATK), Vec3.ZERO, 0.05);
                }
                if (k % 20 == 0) Moves.sound(m, SoundEvents.CONDUIT_AMBIENT, 3F, 0.5F + 0.4F * k / len);
            }
            if (k == len - 1) {
                // 渦が弾ける
                for (LivingEntity e : w.near(VORTEX_END_R)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, vortex, e, Moves.atk(m, VORTEX_END_ATK), Moves.flat(m.position(), e.position()).scale(1.1), 0.7);
                }
                if (m.level() instanceof net.minecraft.server.level.ServerLevel sl) MobFx.play(sl, MobFx.Kind.DREG_BLAST, w.feet(), 0F, VORTEX_END_R, COLOR);
                Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 3F, 0.5F);
                Moves.sound(m, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 3F, 0.5F);
            }
        });
        out.add(vortex);
        Move rope = Move.of("raid_rope").range(0, ROPE_REACH).cooldown(ROPE_COOLDOWN).weight(4).timing(30, 8, 26).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE)
                .noAim().sign(COLOR).when((m, t) -> self(m).raid() && self(m).ropes.isEmpty() && self(m).ropeMarks.isEmpty() && m.getHealth() < m.getMaxHealth() * ROPE_AT);
        rope.onStart((m, t) -> {
            GrudgeWhale w = self(m);
            List<LivingEntity> foes = new java.util.ArrayList<>(Moves.foes(m, m.position(), ROPE_REACH / m.sizeScale()));
            foes.removeIf(e -> !(e instanceof net.minecraft.world.entity.player.Player));
            java.util.Collections.shuffle(foes, new java.util.Random(m.getRandom().nextLong()));
            if (foes.size() > 1 && t != null && foes.remove(t)) foes.add(t);      // 今の相手(盾役)は後回し
            int n = ropeCount(foes.size());
            w.ropeMarks.clear();
            for (int i = 0; i < n; i++) w.ropeMarks.add(foes.get(i).getUUID());
            w.ropeMarking = rope.timing(m).windup();
            com.mmmo.world.Raids.announce(w, net.minecraft.network.chat.Component.translatable("mmmo.raid.rope"));
            Moves.sound(m, SoundEvents.TRIDENT_RETURN, 2.5F, 0.5F);
        }).onFire((m, t) -> {
            GrudgeWhale w = self(m);
            if (m.level() instanceof net.minecraft.server.level.ServerLevel sl) for (java.util.UUID id : w.ropeMarks) if (sl.getEntity(id) instanceof LivingEntity e && e.isAlive()) w.tether(sl, e);
            w.ropeMarks.clear();
            w.ropeMarking = 0;
            Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 3F, 0.5F);
        }).onEnd((m, t) -> {
            self(m).ropeMarks.clear();
            self(m).ropeMarking = 0;
        });
        ropeMove = rope;
        out.add(rope);
        return out;
    }

    /** 足元から半径 r(ブロック。体の大きさで広げない)の中の相手。 */
    private List<LivingEntity> near(double r) {
        Vec3 c = position();
        return level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(c, c).inflate(r, 4, r), e -> Moves.foe(this, e) && hdist(c, e.position()) <= r);
    }

    /** 水平の距離(Moves.flat は長さ 1 の向きなので、距離はこれで測る)。 */
    public static double hdist(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    /** 綱でつなぐ。 */
    public com.mmmo.mob.prop.IceProp tether(net.minecraft.server.level.ServerLevel sl, LivingEntity e) {
        com.mmmo.mob.prop.IceProp r = com.mmmo.core.registry.ModEntityTypes.ICE_PROP.get().create(sl);
        if (r == null) return null;
        r.setup(com.mmmo.mob.prop.IceProp.ROPE, getMaxHealth() * ROPE_HP / Math.max(1, raidPlayers()), ROPE_LIFE, getUUID(), e.getUUID());
        r.setEnds(this, e);
        r.hold(e);
        Vec3 mid = knot(e);
        r.moveTo(mid.x, mid.y, mid.z, 0F, 0F);
        if (!sl.addFreshEntity(r)) return null;
        ropes.add(r);
        MobFx.play(sl, MobFx.Kind.DREG_GEYSER, e.position(), 1.2, COLOR);
        sl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.TRIDENT_HIT, net.minecraft.sounds.SoundSource.HOSTILE, 2F, 0.6F);
        if (e instanceof net.minecraft.server.level.ServerPlayer p) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.raid.rope.self"), false);
        return r;
    }

    /** 結び目の場所(鯨とつながれた人の真ん中。人の胸の高さ)。 */
    private Vec3 knot(LivingEntity e) {
        return new Vec3((getX() + e.getX()) * 0.5, e.getY() + 0.6, (getZ() + e.getZ()) * 0.5);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level() instanceof net.minecraft.server.level.ServerLevel sl) tickRaidRopes(sl);
    }

    /** 綱の印・綱の進み(毎 tick)。 */
    public void tickRaidRopes(net.minecraft.server.level.ServerLevel sl) {
        if (ropeMarking > 0) {
            if (ropeMarking % 4 == 0) for (java.util.UUID id : ropeMarks) if (sl.getEntity(id) instanceof LivingEntity e && e.isAlive())
                com.mmmo.mob.fx.Telegraphs.show(this, Area.circle(e.position(), ROPE_MARK / sizeScale()), 5);
            ropeMarking--;
        }
        for (java.util.Iterator<com.mmmo.mob.prop.IceProp> it = ropes.iterator(); it.hasNext(); ) {
            com.mmmo.mob.prop.IceProp r = it.next();
            LivingEntity e = r.heldEntity(sl);
            if (!r.isAlive() || r.isRemoved()) {
                it.remove();
                continue;
            }
            if (e == null || !e.isAlive() || com.mmmo.world.Raids.isDowned(e.getUUID())) {
                r.discard();
                it.remove();
                continue;
            }
            Vec3 mid = knot(e);
            r.setPos(mid.x, mid.y, mid.z);
            Vec3 to = Moves.flat(e.position(), position());
            if (r.tickCount >= ROPE_LIFE) {
                // 時間切れ: 鯨の口元まで引き寄せられる
                Vec3 at = position().add(Moves.facing(this).scale(3.0 * sizeScale()));
                e.teleportTo(at.x, at.y, at.z);
                e.invulnerableTime = 0;
                e.hurt(damageSources().indirectMagic(r, this), e.getMaxHealth() * ROPE_FAIL);
                if (e.isAlive()) e.addEffect(new MobEffectInstance(ModEffects.BLEED, BLEED_TICKS, 0));
                MobFx.play(sl, MobFx.Kind.DREG_GEYSER, at, 2.0, COLOR);
                com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.rope.fail", e.getDisplayName()));
                r.shatter(sl, 1.2);
                r.discard();
                it.remove();
            } else if (r.tickCount % ROPE_YANK == 0 && hdist(e.position(), position()) > ROPE_SLACK) {
                // 引きずる: 鯨の方へ引かれて傷
                Vec3 v = to.scale(ROPE_PULL);
                e.push(v.x, 0.15, v.z);
                e.hurtMarked = true;
                e.invulnerableTime = 0;
                if (ropeMove != null) Moves.hit(this, ropeMove, e, Moves.atk(this, ROPE_YANK_ATK), Vec3.ZERO, 0.0);
                sl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.LEASH_KNOT_PLACE, net.minecraft.sounds.SoundSource.HOSTILE, 1.5F, 0.5F);
            }
        }
    }

    /** 綱が切られた(mob/prop/IceProp から)。 */
    @Override
    public void onPropBroken(com.mmmo.mob.prop.IceProp prop, @javax.annotation.Nullable net.minecraft.world.entity.player.Player by) {
        ropes.remove(prop);
        if (level() instanceof net.minecraft.server.level.ServerLevel sl && prop.heldEntity(sl) instanceof LivingEntity e)
            com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.rope.free", e.getDisplayName()));
    }

    @Override
    public void remove(RemovalReason reason) {
        for (com.mmmo.mob.prop.IceProp r : ropes) r.discard();
        ropes.clear();
        super.remove(reason);
    }
}
