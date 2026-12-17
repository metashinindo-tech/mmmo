package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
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
 * 呪いの楽団の指揮者(ノクトの墓の平原の夜の主。Lv46。依頼者の指示 2026-11-19)。死者の都の弔いの楽団。「葬送の曲を永遠に奏で続けたい」という歪んだ願い。
 * 第一形態(合奏): 指揮者は傷を受けず、動かずに指揮する。1 巡ごとに奏者 3 体(弦・角笛・竪琴)の順番を決めて振り(合図 CUE。1 拍に 1 体ずつ光と音)、
 * その順に 1 体ずつ PLAY_BEATS 拍演奏させる(倒れた奏者は飛ばす)。演奏中の奏者だけが傷を受け、演奏中は楽団の全員を強化する
 * (弦 = 攻撃 +VIOLIN_ATK、角笛 = 受ける傷 −HORN_CUT、竪琴 = 1 拍ごとに最大体力の HARP_HEAL を回復)。演奏していない奏者は戦う。
 * 順番を外して倒す(その巡の順で前の奏者がまだ立っているのに倒す)と、REVIVE_TICKS の後に倒れた奏者が全員蘇る。
 * 奏者が 3 体とも倒れると、指揮者の独奏(第二形態): 傷を受けるようになり、速くなって自分で戦う。
 * 独奏の技: 指揮棒の払い(前の扇)・突き(前の直線)・鞭(直線。引き寄せる)・クレッシェンド(周りの大きな円。溜めの構え)・
 * スタッカート(相手へ向けた直線が 3 回続く)・フォルティッシモ(相手の周りに音符の円が順に落ちる)・咆哮。
 * 出る所と時刻は world/OrchestraNight(ノクトの墓の平原・夜だけ)。数値は私の判断の初期値。
 */
public class OrchestraConductor extends AltarBoss {

    public static final String ID = "orchestra_conductor";
    public static final int COLOR = 0x96EEC8;
    public static final double PHASE2 = 0.25;

    /** 1 拍(tick)・1 体の演奏の拍の数・順番を外した時に蘇るまで(tick)・奏者の並ぶ半径。 */
    public static final int BEAT = 12, PLAY_BEATS = 8, REVIVE_TICKS = 40;
    public static final double BAND_R = 5;
    /** 強化: 弦の攻撃の上乗せ(割合)、角笛の受ける傷の減り(割合)、竪琴の 1 拍の回復(最大体力の割合)。 */
    public static final double VIOLIN_ATK = 0.25;
    public static final float HORN_CUT = 0.3F, HARP_HEAL = 0.02F;
    /** 独奏の技: 払いの長さと扇の半分の角度、突き・鞭の長さと幅と鞭の引く強さ、クレッシェンドの円、スタッカートの長さと幅と間、フォルティッシモの数と間と落ちるまでと円。 */
    public static final double SLASH_R = 5.5, SLASH_HALF = 75, LUNGE_LEN = 9, LUNGE_HALF = 1.0, LASH_LEN = 12, LASH_HALF = 0.8, LASH_PULL = 1.0,
            CRESC_R = 9, STAC_LEN = 12, STAC_HALF = 0.9, FORTE_R = 2.4, FORTE_SPREAD = 4.5;
    public static final int STAC_STEP = 6, STAC_N = 3, FORTE_N = 6, FORTE_STEP = 5, FORTE_FALL = 10;
    /** 文を届ける距離。 */
    public static final double TELL_RANGE = 48;

    private static final ResourceLocation VIOLIN_ID = Mmmo.id("orchestra_violin_buff");

    enum Stage { CUE, PLAY }

    /** 奏者(弦・角笛・竪琴の順。保存する)。 */
    private final List<UUID> band = new ArrayList<>();
    private boolean bandSpawned;
    /** この巡の順番・今の位置・段・拍の数。 */
    private final List<OrchestraMusician.Part> order = new ArrayList<>(List.of(OrchestraMusician.Part.values()));
    private int slot, beats, clock;
    private Stage stage = Stage.CUE;
    /** 今演奏している奏者(null = 合図の間)。 */
    @Nullable
    private OrchestraMusician.Part player;
    /** 倒れた奏者が蘇る時刻(-1 = 無し)。 */
    private long reviveAt = -1;
    private final List<Vec3> pending = new ArrayList<>();

    public OrchestraConductor(EntityType<? extends OrchestraConductor> type, Level level) {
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
        return 2.5 * BOSS_GROW;
    }

    @Override
    public double preferredMax() {
        return 5.0 * BOSS_GROW;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.PURPLE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("orchestra_conductor_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 3.0, 0), 5.0, COLOR);
    }

    // ---- 合奏(第一形態)

    /** 順番を外さずに倒したか(純関数): その巡の順で who より前の奏者が全員倒れている。 */
    public static boolean inOrder(List<OrchestraMusician.Part> order, Collection<OrchestraMusician.Part> fallen, OrchestraMusician.Part who) {
        for (OrchestraMusician.Part p : order) {
            if (p == who) return true;
            if (!fallen.contains(p)) return false;
        }
        return true;
    }

    public List<OrchestraMusician.Part> order() {
        return Collections.unmodifiableList(order);
    }

    @Nullable
    public OrchestraMusician.Part playingPart() {
        return player;
    }

    public long reviveAt() {
        return reviveAt;
    }

    /** 今の奏者(居る分だけ。倒れた奏者も含む)。 */
    public List<OrchestraMusician> band() {
        List<OrchestraMusician> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel sl)) return out;
        for (UUID id : band) if (sl.getEntity(id) instanceof OrchestraMusician m && m.isAlive()) out.add(m);
        return out;
    }

    @Nullable
    public OrchestraMusician musician(OrchestraMusician.Part p) {
        for (OrchestraMusician m : band()) if (m.part() == p) return m;
        return null;
    }

    private boolean down(OrchestraMusician.Part p) {
        OrchestraMusician m = musician(p);
        return m == null || m.fallen();
    }

    private List<OrchestraMusician.Part> fallenParts() {
        List<OrchestraMusician.Part> out = new ArrayList<>();
        for (OrchestraMusician.Part p : OrchestraMusician.Part.values()) if (down(p)) out.add(p);
        return out;
    }

    /** 角笛の演奏中の受ける傷の倍率。 */
    public float defenseMult() {
        return player == OrchestraMusician.Part.HORN && !down(OrchestraMusician.Part.HORN) ? 1F - HORN_CUT : 1F;
    }

    /** 奏者を指揮者の前に半円に並べて出す(1 回だけ)。 */
    public void spawnBand() {
        if (bandSpawned || !(level() instanceof ServerLevel sl)) return;
        bandSpawned = true;
        band.clear();
        var types = List.of(ModEntityTypes.ORCHESTRA_VIOLIN.get(), ModEntityTypes.ORCHESTRA_HORN.get(), ModEntityTypes.ORCHESTRA_HARP.get());
        for (int i = 0; i < types.size(); i++) {
            OrchestraMusician m = types.get(i).create(sl);
            if (m == null) continue;
            double a = Math.toRadians(getYRot() + 90 + (i - 1) * 55);
            double x = getX() + Math.cos(a) * BAND_R, z = getZ() + Math.sin(a) * BAND_R, y = getY();
            for (int up = 0; up < 4; up++) {
                if (sl.noCollision(m.getType().getSpawnAABB(x, y + up, z))) {
                    y += up;
                    break;
                }
            }
            m.moveTo(x, y, z, getYRot() + 180, 0F);
            m.finalizeSpawn(sl, sl.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            m.setMobLevel(mobLevel());
            m.setPartySize(partySize());
            m.setSummoned(true);
            m.setConductor(getUUID());
            if (getTarget() != null) m.setTarget(getTarget());
            if (sl.addFreshEntity(m)) band.add(m.getUUID());
        }
        newRound();
    }

    private void newRound() {
        Collections.shuffle(order, new java.util.Random(getRandom().nextLong()));
        stage = Stage.CUE;
        slot = 0;
        beats = 0;
        setPlayer(null);
        Component names = Component.translatable("mmmo.orchestra.order_is", partName(order.get(0)), partName(order.get(1)), partName(order.get(2)));
        tell(names);
    }

    private static Component partName(OrchestraMusician.Part p) {
        return Component.translatable("mmmo.orchestra.part." + p.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** 演奏する奏者を決める(攻撃の強化を付け直す)。 */
    private void setPlayer(@Nullable OrchestraMusician.Part p) {
        player = p;
        boolean violin = p == OrchestraMusician.Part.VIOLIN && !down(OrchestraMusician.Part.VIOLIN);
        List<LivingEntity> troupe = new ArrayList<>(band());
        troupe.add(this);
        for (LivingEntity e : troupe) {
            var atk = e.getAttribute(Attributes.ATTACK_DAMAGE);
            if (atk == null) continue;
            if (violin) atk.addOrUpdateTransientModifier(new AttributeModifier(VIOLIN_ID, VIOLIN_ATK, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            else atk.removeModifier(VIOLIN_ID);
        }
        for (OrchestraMusician m : band()) m.setPlaying(m.part() == p && !m.fallen());
    }

    /** 次の倒れていない奏者へ(居なければ次の巡)。 */
    private void advance() {
        beats = 0;
        while (slot < order.size() && down(order.get(slot))) slot++;
        if (slot >= order.size()) {
            newRound();
            return;
        }
        stage = Stage.PLAY;
        setPlayer(order.get(slot));
    }

    /** 出た時: 咆哮の代わりに奏者を並べる(合奏の間は技を出さない)。 */
    @Override
    public void onDungeonSpawn() {
        spawnBand();
    }

    /** 1 tick の合奏(サーバー)。 */
    private void conduct() {
        if (!bandSpawned) spawnBand();
        if (reviveAt >= 0 && level().getGameTime() >= reviveAt) {
            reviveAt = -1;
            for (OrchestraMusician m : band()) m.revive();
            tell(Component.translatable("mmmo.orchestra.revived"));
        }
        if (++clock % BEAT != 0) return;
        if (stage == Stage.CUE) {
            // 合図: 1 拍に 1 体ずつ、その巡の順に光らせる(倒れた奏者は飛ばす)
            while (slot < order.size() && down(order.get(slot))) slot++;
            if (slot >= order.size()) {
                slot = 0;
                advance();
                return;
            }
            OrchestraMusician m = musician(order.get(slot));
            if (beats == 0) playAction("cue");
            if (m != null) {
                Moves.fx(this, MobFx.Kind.STARS, m.position().add(0, m.getBbHeight() + 0.6, 0), 1.2, m.part().color);
                Moves.sound(this, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6F, m.part().pitch);
            }
            beats++;
            slot++;
            return;
        }
        OrchestraMusician m = player == null ? null : musician(player);
        if (m == null || m.fallen()) {
            slot++;
            advance();
            return;
        }
        // 演奏の 1 拍
        Moves.fx(this, MobFx.Kind.STARS, m.position().add(0, m.getBbHeight() * 0.7, 0), 1.0, m.part().color);
        Moves.sound(m, switch (m.part()) {
            case VIOLIN -> SoundEvents.NOTE_BLOCK_BIT.value();
            case HORN -> SoundEvents.NOTE_BLOCK_DIDGERIDOO.value();
            case HARP -> SoundEvents.NOTE_BLOCK_HARP.value();
        }, 1.4F, m.part().pitch * (beats % 2 == 0 ? 1.0F : 1.12F));
        if (m.part() == OrchestraMusician.Part.HARP) {
            for (OrchestraMusician o : band()) if (!o.fallen()) o.heal(o.getMaxHealth() * HARP_HEAL);
            heal(getMaxHealth() * HARP_HEAL);
        }
        if (++beats >= PLAY_BEATS) {
            slot++;
            advance();
        }
    }

    /** 奏者が倒れた時(OrchestraMusician.die から)。 */
    public void onFall(OrchestraMusician who) {
        List<OrchestraMusician.Part> fallen = fallenParts();
        if (fallen.size() >= OrchestraMusician.Part.values().length) {
            solo();
            return;
        }
        List<OrchestraMusician.Part> before = new ArrayList<>(fallen);
        before.remove(who.part());
        if (!inOrder(order, before, who.part()) && reviveAt < 0) {
            reviveAt = level().getGameTime() + REVIVE_TICKS;
            tell(Component.translatable("mmmo.orchestra.wrong"));
        }
        if (who.part() == player) {
            slot++;
            advance();
        }
    }

    /** 楽団が全員倒れた: 奏者は消え、指揮者の独奏(第二形態)へ。戻る経路なし。 */
    public void solo() {
        if (phase() == 2) return;
        reviveAt = -1;
        setPlayer(null);
        for (OrchestraMusician m : band()) {
            Moves.fx(this, MobFx.Kind.BURST, m.position().add(0, 1.2, 0), 2.5, m.part().color);
            m.discard();
        }
        band.clear();
        tell(Component.translatable("mmmo.orchestra.solo"));
        enterPhase2();
    }

    private void tell(Component c) {
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(TELL_RANGE))) p.displayClientMessage(c, true);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || phase() != 1) return;
        getNavigation().stop();
        conduct();
    }

    @Override
    public boolean canAct() {
        return super.canAct() && phase() == 2;
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || phase() == 1;
    }

    @Nullable
    @Override
    public String loopOverride() {
        return phase() == 1 && isAlive() ? "conduct" : null;
    }

    /** 合奏の間(第一形態)は傷を受けない。 */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && phase() == 1 && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.getEntity() instanceof Player p) {
                Moves.sound(this, SoundEvents.SHIELD_BLOCK, 0.8F, 0.8F);
                p.displayClientMessage(Component.translatable("mmmo.orchestra.guarded"), true);
            }
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (level().isClientSide || reason == RemovalReason.UNLOADED_TO_CHUNK || reason == RemovalReason.UNLOADED_WITH_PLAYER) return;
        for (OrchestraMusician m : band()) m.discard();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel sl && !summoned()) com.mmmo.world.OrchestraNight.onDefeated(sl);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("BandSpawned", bandSpawned);
        ListTag l = new ListTag();
        for (UUID id : band) l.add(NbtUtils.createUUID(id));
        tag.put("Band", l);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        bandSpawned = tag.getBoolean("BandSpawned");
        band.clear();
        for (Tag t : tag.getList("Band", Tag.TAG_INT_ARRAY)) band.add(NbtUtils.loadUUID(t));
        stage = Stage.CUE;
        slot = 0;
        beats = 0;
    }

    // ---- 独奏(第二形態)の技

    private static OrchestraConductor self(MmmoMob m) {
        return (OrchestraConductor) m;
    }

    @Override
    protected List<Move> buildMoves() {
        Move slash = Move.of("slash").range(0, SLASH_R).cooldown(40).weight(4).timing(12, 4, 14).grade(HitGrade.HEAVY).noAim().when((m, t) -> phase2(m));
        slash.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SLASH_R, SLASH_HALF), self(m).windup(slash)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, slash, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(0.7), 0.2);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SLASH_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 1.3F);
                });
        Move lunge = Move.of("lunge").range(2, LUNGE_LEN).cooldown(60).weight(3).timing(14, 5, 16).grade(HitGrade.HEAVY).sign(COLOR).when((m, t) -> phase2(m));
        lunge.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), LUNGE_LEN, LUNGE_HALF), self(m).windup(lunge)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, lunge, e, Moves.atk(m, 1.4F), Vec3.directionFromRotation(0, a.yaw()).scale(0.7), 0.2);
                    Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 1.4F, 1.2F);
                });
        Move hook = Move.of("hook").range(4, LASH_LEN).cooldown(100).weight(2).timing(18, 8, 20).grade(HitGrade.LIGHT).sign(COLOR).when((m, t) -> phase2(m));
        hook.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), LASH_LEN, LASH_HALF), self(m).windup(hook)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, hook, e, Moves.atk(m, 1.0F), Moves.flat(e.position(), m.position()).scale(LASH_PULL), 0.2);
                    Moves.sound(m, SoundEvents.FISHING_BOBBER_THROW, 1.4F, 0.7F);
                });
        Move cresc = Move.of("crescendo").range(0, CRESC_R).cooldown(200).weight(2).timing(30, 6, 30).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE)
                .sign(COLOR).noAim().when((m, t) -> phase2(m));
        cresc.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), CRESC_R), self(m).windup(cresc)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, cresc, e, Moves.atk(m, 1.8F), Moves.flat(m.position(), e.position()).scale(1.2), 0.4);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), CRESC_R, COLOR);
                    Moves.fx(m, MobFx.Kind.BELL_TOLL, m.position(), 0F, CRESC_R, COLOR, false);   // 大技の演出: 最強音の響き
                    Moves.sound(m, SoundEvents.NOTE_BLOCK_BASS.value(), 2.0F, 0.5F);
                });
        Move stac = Move.of("staccato").range(3, STAC_LEN).cooldown(90).weight(3).timing(14, 18, 16).grade(HitGrade.LIGHT).sign(COLOR).when((m, t) -> phase2(m));
        stac.active((m, t, k) -> {
            OrchestraConductor s = self(m);
            if (k % STAC_STEP == 0 && k / STAC_STEP < STAC_N && t != null)
                s.show(Area.line(s.feet(), Area.yawOf(Moves.flat(m.position(), t.position())), STAC_LEN, STAC_HALF), STAC_STEP);
            int land = k - STAC_STEP;
            if (land >= 0 && land % STAC_STEP == 0 && land / STAC_STEP < s.areas.size()) {
                Area a = s.areas.get(land / STAC_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, stac, e, Moves.atk(m, 0.8F), Vec3.directionFromRotation(0, a.yaw()).scale(0.3), 0.1);
                }
                Moves.sound(m, SoundEvents.NOTE_BLOCK_PLING.value(), 1.4F, 1.4F + 0.2F * (land / STAC_STEP));
            }
        });
        Move forte = Move.of("fortissimo").range(0, 16).cooldown(220).weight(2).timing(22, 30, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        forte.onStart((m, t) -> {
            OrchestraConductor s = self(m);
            s.pending.clear();
            s.pending.addAll(s.spots(t, FORTE_N, FORTE_SPREAD, 16));
            Moves.sound(m, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.8F, 0.6F);
        }).active((m, t, k) -> {
            OrchestraConductor s = self(m);
            int i = k / FORTE_STEP;
            if (k % FORTE_STEP == 0 && i < s.pending.size()) s.show(Area.circle(s.pending.get(i), FORTE_R), FORTE_FALL);
            int land = k - FORTE_FALL;
            if (land >= 0 && land % FORTE_STEP == 0 && land / FORTE_STEP < s.areas.size()) {
                Area a = s.areas.get(land / FORTE_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, forte, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.1);
                }
                Moves.fx(m, MobFx.Kind.STARS, a.origin(), FORTE_R, COLOR);
                Moves.sound(m, SoundEvents.NOTE_BLOCK_HARP.value(), 1.4F, 0.5F + 0.15F * (land / FORTE_STEP));
            }
        });
        Move cue = Move.of("cue").cooldown(0).weight(1).timing(6, 10, 6).when((m, t) -> false);
        return List.of(slash, lunge, hook, cresc, stac, forte, cue, roarMove(COLOR));
    }
}
