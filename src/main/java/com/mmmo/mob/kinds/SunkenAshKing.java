package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.Scheduler;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 灰に沈む王(灰都の最後のボス。Lv65。2026-11-29、ラスボスとして作り込み 2026-11-30)。腰から下が灰の山に埋まった巨大な骨の上半身で、その場から動かない。
 * 胸郭は願いの炉(硬貨・頁・灯籠・赤い糸が燃える)、王冠は頭蓋に溶け、両腕に燃える鎖、灰の山から民の骨の手が伸びる。
 *
 * <p>技(依頼者の指示「攻撃も遊んでて楽しくワクワクするように」「間延びや退屈しないように」「床が崩れるとか場全体を使ったギミック」):
 * <ul>
 * <li>第一形態: 薙ぎ払い(前の広い扇・灰の波)/ 叩きつけ(相手の所の円。地のひびの火が FISSURE_TICKS 残る)/
 *     掴み上げ(前の線の一人を顔の前まで持ち上げ、GRAB_TICKS 後に叩き落とす。掴んでいる間に王へ GRAB_BREAK の傷を入れると放す)/
 *     胸の炉の光(肋の扉を開き、体ごと回して光の線で前を薙ぐ)/ 手下を呼ぶ(summonList)/ 外へ広がる火柱(内から外へ輪が 4 段)。</li>
 * <li>第二形態(体力 5 割。胸まで灰に沈む): 上に足して 床崩し(場の床の模様が割れて穴になる。COLLAPSE_TICKS で戻る。
 *     穴に落ちると灰の底で焼かれて縁へ押し戻される)/ 連続の叩きつけ(左・右・左で相手を追い、最後に両の拳)/ 硬貨の雨 / 肋の鎖(引き寄せて、
 *     そのまま掴み上げへつなぐ)/ 王冠の閃光(王を見ている相手を目眩ませる。背を向ければ防げる)。技の合間に燃える残骸が相手の所へ降る(DEBRIS_EVERY)。</li>
 * <li>第三形態(体力 2.5 割。炎が青い): すぐに大技「灰都の終焉」。場の全部が焼かれる前に、空から落ちた願いの灯(SAFE_COUNT 個の円)へ逃げ込むか、
 *     開いた炉へ DOOM_BREAK の傷を入れて止める(止めると王は長く崩れる)。以後も時々使う。技の間 × BLUE_COOLDOWN、薙ぎ払いの後に叩きつけ、
 *     炉の光は往復、硬貨の数が増え、床崩しは模様を 2 つ重ねる。</li>
 * </ul>
 * <p>レイド(依頼者の決定 2026-12-08。world/Raids.ASH_THRONE): 王は灰の場の外(北の灰の中。standOutside)に出る。HP 半分までは場の外から場へ手を伸ばす
 * ギミックの戦い(outside): 技は全部場の中まで届き(薙ぎ払いは場の縁からの扇、火柱は場を渡る帯、掴み上げ・鎖は場の縁から)、床崩し・硬貨の雨・肋の鎖・
 * 王冠の閃光・燃える残骸も第一形態から使う。叩きつけ・床崩し・火柱・呼び出し・掴み上げの後は、灰から突き出た手(mob/prop/KingHand)が HAND_STAY 残り、
 * その手を打つと王に手首の弱点の倍率で傷が入る(王の体そのものには場の外の間は傷が入らない)。HP 半分を切ると、場の真ん中が割れて王が出てくる(emerge)。
 * 以後は前の通り(場の真ん中の王と戦う)。
 * 前半の場のギミック(依頼者の選択 2026-12-08「6」「10、14、17、5、13」): 燃える鎖の綱引き(tug。場の縁の杭を壊さないと、王の側から床が帯ごとに崩れる)・
 * 灰の竜巻(手が床を掻くたびに増え、触れると巻き上げられる。手を打ち崩すと 1 本消える)・影の手(shadow。床下の影が一人を追い、止まると掴む。他の人が打つと浮き上がる)・
 * 玉座の欠片(shard。投げ込まれた欠片が場に残り、遮るものになる)・王冠の視線(gaze。光が場をなぞり、照らされると燃えて遅くなる。床から石の盾がせり上がる。
 * 盾と欠片は光で削れる)・王の吐息(breath。北から場の全体へ灰の波。遮るものの陰だけが安全。吐息のたびに遮るものが崩れる)。スキル(呪文を含む)の傷は SKILL_TAKEN 倍(依頼者の指示「スキルに対して柔らかすぎる」)。
 * 手下は場の中に出す(場の外の間は王の側の縁の内、真ん中に出た後は灰の山の外 MINION_MIN〜MINION_MAX)。
 * 弱点: 炉の光・終焉の間は開いた炉が正面から CORE_MULT 倍、叩きつけ・連続の叩きつけ・床崩し・火柱・呼び出しの後は灰に突いた手首を打てて
 * WRIST_MULT 倍、閃光の後は熱い王冠が CROWN_MULT 倍、崩れ・ダウンは EXPOSED_MULT 倍。数値は私の判断の初期値。
 */
public class SunkenAshKing extends AltarBoss implements com.mmmo.mob.prop.IceProp.Owner {

    public static final String ID = "sunken_ash_king";
    public static final int COLOR = 0xFF8A3C, BLUE_COLOR = 0x6AB8FF, ASH = 0x6E6A66, GOLD = 0xF0C060, CHAIN_HOT = 0xFF7840;
    public static final float BLUE_HP = 0.25F;
    public static final double BLUE_COOLDOWN = 0.75;
    public static final float CORE_MULT = 2.0F, WRIST_MULT = 1.6F, CROWN_MULT = 1.6F, EXPOSED_MULT = 2.0F;
    public static final Set<String> CORE = Set.of("beam", "doom"), WRIST = Set.of("slam", "pound", "quake", "pillars", "summon"), CROWN = Set.of("flash");
    /** 胸の炉の高さ(足元から。描画 2.5 倍の模型で約 4.5 ブロック)と、前へ出る量。 */
    public static final double CHEST_H = 4.5, CHEST_FWD = 2.0;
    /** 間合い(ブロック)。腕が届くのは前へ約 9 ブロック。 */
    public static final double SWEEP_R = 10, SWEEP_HALF = 70, SLAM_R = 3.5, SLAM_REACH = 10, FISSURE_LEN = 8, FISSURE_HALF = 0.9,
            GRAB_R = 9, GRAB_HALF = 1.6, HAND_D = 5.5, HAND_H = 6.0, BEAM_LEN = 22, BEAM_HALF = 1.3, BEAM_SWING = 50,
            COIN_R = 2.0, COIN_SPREAD = 5, COIN_RANGE = 22, CHAIN_LEN = 24, CHAIN_HALF = 1.2, CHAIN_PULL = 1.6, FLASH_R = 26, FLASH_DOT = 0.6,
            PILLAR_STEP = 3.5, POUND_R = 3.2, POUND_LAST_R = 5.0, POUND_REACH = 11, DEBRIS_R = 2.2, DEBRIS_RANGE = 26,
            DOOM_R = 24, SAFE_R = 2.8, SAFE_MIN = 8, SAFE_MAX = 14, KING_CLEAR = 6.0, FIELD_R = 21;
    public static final int FISSURE_TICKS = 80, FISSURE_EVERY = 10, GRAB_TICKS = 50, GRAB_EVERY = 10, COINS = 6, BLUE_COINS = 9,
            PILLAR_RINGS = 4, PILLAR_GAP = 6, SUMMON_CAP = 4, BURN_SECONDS = 3, FLASH_TICKS = 50,
            DEBRIS_EVERY = 140, DEBRIS_FALL = 30, DEBRIS_COUNT = 2, SAFE_COUNT = 3, COLLAPSE_TICKS = 200, BLUE_COLLAPSE_TICKS = 260,
            PIT_DEPTH = 3, PIT_GRACE = 8, PIT_COOLDOWN = 30, BEAM_ACTIVE = 40;
    /** 連続の叩きつけの当たり(発動からの tick。tools/gen_mobs.py の POUND_AT と同じ)。 */
    public static final int[] POUND_AT = {0, 12, 24, 38};
    /** 掴んでいる間に、この割合(最大体力に対して)の傷を受けると放す。終焉の溜めの間にこの割合の傷で止まる。 */
    public static final float GRAB_BREAK = 0.04F, DOOM_BREAK = 0.05F;
    /** 穴に落ちた時に失う体力の割合(最大体力に対して)。 */
    public static final float PIT_HURT = 0.2F;

    /** 場の外の戦い(2026-12-08): 手が残る長さ(tick)・真ん中へ出てくるまでの溜め(sink の発動からの tick)。 */
    public static final int HAND_STAY = 100, EMERGE_AT = 28;
    /** 掴んだ相手を持ち上げる高さ・薙ぎ払いの扇の半分の角度・炉の光の振れ(度)・火柱の帯の幅と間・手下を出す所(王から)・出てくる時に押しのける半径。 */
    public static final double HAND_H_OUT = 2.4, SWEEP_HALF_OUT = 26, BEAM_SWING_OUT = 30, BAND_W = 5.5, BAND_GAP = 5.5, MINION_MIN = 9, MINION_MAX = 13,
            EMERGE_PUSH_R = 10, OUT_FOLLOW = 96;
    /** 前半のギミック(2026-12-08): 竜巻の数・巻き上げの間・影の手の寿命・欠片の数・遮るものの上限・視線の盾の数・視線の当たりの間・綱引きの崩れの間・杭の数・床が戻るまで。 */
    public static final int TORNADO_MAX = 3, TORNADO_HIT_CD = 30, SHADOW_TICKS = 200, SHARD_COUNT = 2, COVER_MAX = 8, SHIELD_COUNT = 3, GAZE_EVERY = 4,
            TUG_EVERY = 40, TUG_STAKES = 2, TUG_RESTORE = 160;
    /** 竜巻の半径と速さ・欠片の落ちる円・視線の光の半径となぞる幅・吐息の波の速さ(ブロック/tick)・綱引きで崩れる帯の幅。 */
    public static final double TORNADO_R = 1.6, TORNADO_SPEED = 0.07, SHARD_R = 2.6, GAZE_R = 3.5, GAZE_SPAN = 12, BREATH_SPEED = 1.6, TUG_BAND = 3.0;
    /** 杭の体力(王の最大体力に対して)・吐息で崩れる遮るものの割合。 */
    public static final float STAKE_HP = 0.012F, COVER_WEAR = 0.4F;

    /** スキル(呪文を含む)の傷の倍率(依頼者の指示 2026-12-08「ボスがスキルに対して柔らかすぎる」。数値は私の判断の初期値)。 */
    public static final float SKILL_TAKEN = 0.6F;

    /** 床崩しの模様。 */
    public enum Quake { OUTER, HALF, CROSS, RINGS }

    private static final EntityDataAccessor<Boolean> BLUE = SynchedEntityData.defineId(SunkenAshKing.class, EntityDataSerializers.BOOLEAN);
    /** 場の外に居る(描く大きさを OUT_SCALE 倍にする。依頼者の指示 2026-12-08「外にいる時の王はもっとでかくていいよ」)。 */
    private static final EntityDataAccessor<Boolean> OUT = SynchedEntityData.defineId(SunkenAshKing.class, EntityDataSerializers.BOOLEAN);
    /** 場の外に居る時の大きさの倍率(描く模型と、口・胸・冠の高さ)。 */
    public static final float OUT_SCALE = 2.0F;

    /** 地のひびの火: {Area, 消える tick}。 */
    private final List<Object[]> fissures = new ArrayList<>();
    /** 崩した床の元の姿(位置 → 塊)。 */
    private final Map<BlockPos, BlockState> collapsed = new LinkedHashMap<>();
    private final Map<UUID, Integer> pitTicks = new HashMap<>();
    private int restoreAt = -1;
    private UUID grabbed;
    private int grabEnd, debrisAt;
    private float grabHp, doomHp;
    private final List<Area> safe = new ArrayList<>();
    private Vec3 home;
    private float beamYaw;
    /** レイドの場の真ん中(場の外から戦う時の場。null = 王の立った所が場の真ん中)。 */
    @javax.annotation.Nullable
    private Vec3 stage;
    /** 場の外(北の灰の中)に居る(HP 半分まで)。 */
    private boolean outside;
    /** 今の傷が手(KingHand)から回ってきたか(hurtFromHand の間だけ)。 */
    private boolean handHit;
    /** 場の外の掴み上げで掴んだ所(手の出た所)。薙ぎ払いの扇の出る所。 */
    private Vec3 grabAt = Vec3.ZERO, sweepFrom = Vec3.ZERO;
    /** 灰の竜巻(位置と速さ)。保存しない。 */
    private final List<Vec3[]> tornadoes = new ArrayList<>();
    private final Map<UUID, Integer> tossed = new HashMap<>();
    /** 置いた遮るもの(欠片と石の盾)の元の塊と、まとまりごとの位置。 */
    private final Map<BlockPos, BlockState> placed = new LinkedHashMap<>();
    private final List<List<BlockPos>> covers = new ArrayList<>();
    private boolean coverRestore;
    /** 綱引きの杭と、崩した帯の数。視線のなぞる両端。吐息で打った相手。 */
    private final List<UUID> stakes = new ArrayList<>();
    private int tugBand;
    private Vec3 gazeFrom = Vec3.ZERO, gazeTo = Vec3.ZERO;
    private final java.util.Set<UUID> breathHit = new java.util.HashSet<>();
    /** 吐息が当たった相手(試験用)。 */
    public final java.util.Set<UUID> breathLanded = new java.util.HashSet<>();

    public SunkenAshKing(EntityType<? extends SunkenAshKing> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BLUE, false);
        builder.define(OUT, false);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return blue() ? BLUE_COLOR : COLOR;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public double preferredMin() {
        return 0;
    }

    @Override
    public double preferredMax() {
        return 30;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED;
    }

    @Override
    protected double phase2Speed() {
        return 0;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("sunken_ash_king_rage");
    }

    /** 第二形態へ: 咆哮の代わりに、もがきながら胸まで灰に沈む(sink)。 */
    @Override
    public void enterPhase2() {
        super.enterPhase2();
        if (moveGoal != null) moveGoal.force("sink");
    }

    @Override
    protected void onPhase2Roar() {
        Vec3 c = position();
        Moves.fx(this, MobFx.Kind.GROUND_RUPTURE, c, 0F, 10.0, ASH, false);
        Moves.fx(this, MobFx.Kind.WIND_STORM, c, 40F, 9.0, ASH, false);
        Moves.fx(this, MobFx.Kind.BELL_TOLL, c, 0F, 18.0, COLOR, false);
        Moves.sound(this, SoundEvents.WITHER_SPAWN, 1.5F, 0.6F);
    }

    /** 第三形態(青い炎)か。 */
    public boolean blue() {
        return entityData.get(BLUE);
    }

    /** 第三形態へ(戻る経路なし。保存して読み込み時に付け直す)。すぐに大技「灰都の終焉」。 */
    public void enterBlue() {
        if (blue()) return;
        entityData.set(BLUE, true);
        bossEvent.setColor(BossEvent.BossBarColor.BLUE);
        Vec3 c = position();
        Moves.fx(this, MobFx.Kind.BURST, c.add(0, 5, 0), 8.0, BLUE_COLOR);
        Moves.fx(this, MobFx.Kind.BELL_TOLL, c, 0F, 22.0, BLUE_COLOR, false);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            Moves.fx(this, MobFx.Kind.SOUL_PILLAR, c.add(Math.cos(a) * FIELD_R * 0.8, 0, Math.sin(a) * FIELD_R * 0.8), 0F, 2.0, BLUE_COLOR, false);
        }
        Moves.sound(this, SoundEvents.SOUL_ESCAPE.value(), 2F, 0.5F);
        Moves.sound(this, SoundEvents.WITHER_SPAWN, 1.5F, 0.8F);
        if (moveGoal != null) {
            moveGoal.interrupt();
            moveGoal.force("doom");
        }
    }

    @Override
    public double moveCooldownScale() {
        return super.moveCooldownScale() * (blue() ? BLUE_COOLDOWN : 1.0);
    }

    /** 沈んだ待機(第二形態から)。 */
    @Override
    public String loopOverride() {
        return phase() >= 2 ? "idle_sunk" : null;
    }

    /** 弱点が露わな理由("core" / "wrist" / "crown" / "exposed" / "")。 */
    public String openWeakness() {
        if (isBroken() || isDown()) return "exposed";
        Move cur = moveGoal == null ? null : moveGoal.current();
        if (cur != null && CORE.contains(cur.id)) return "core";
        if (recoveringFrom(WRIST)) return "wrist";
        if (recoveringFrom(CROWN)) return "crown";
        return "";
    }

    @Override
    protected float weakness(DamageSource source) {
        float w = handHit ? WRIST_MULT : switch (openWeakness()) {   // 手(KingHand)からの傷は手首の倍率
            case "exposed" -> EXPOSED_MULT;
            case "core" -> "front".equals(directionOf(source)) ? CORE_MULT : 1F;
            case "wrist" -> WRIST_MULT;
            case "crown" -> CROWN_MULT;
            default -> 1F;
        };
        return com.mmmo.mob.HitGrades.isSkill(source) ? w * SKILL_TAKEN : w;   // スキルには硬い(2026-12-08)
    }

    private static SunkenAshKing self(MmmoMob m) {
        return (SunkenAshKing) m;
    }

    private float yawTo(LivingEntity t) {
        return t == null ? getYRot() : Area.yawOf(Moves.flat(position(), t.position()));
    }

    private void face(float yaw) {
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    private static Vec3 flatDir(float yaw) {
        return Vec3.directionFromRotation(0F, yaw);
    }

    /** 掴んだ相手を持ち上げる手の場所。 */
    public Vec3 handPos() {
        if (outside) return grabAt.add(0, HAND_H_OUT, 0);
        return position().add(flatDir(getYRot()).scale(HAND_D)).add(0, HAND_H, 0);
    }

    /** 口の場所(吐息の出る所)。 */
    public Vec3 mouth() {
        return position().add(flatDir(getYRot()).scale(2.5 * size())).add(0, 8.0 * size(), 0);
    }

    /** 冠の場所(閃光と視線の出る所)。 */
    public Vec3 crown() {
        return position().add(0, 9.5 * size(), 0);
    }

    /** 胸の炉の場所(光の出る所)。 */
    public Vec3 chestPos() {
        return position().add(flatDir(getYRot()).scale(CHEST_FWD * size())).add(0, CHEST_H * size(), 0);
    }

    /** 場の真ん中(最初に立った所。レイドの場では場の真ん中)。 */
    public Vec3 home() {
        return stage != null ? stage : home == null ? position() : home;
    }

    // ---- 戦いの案内(依頼者の指示 2026-12-08「戦闘は初見でもわかりやすいように案内して」)

    /** 案内を出す相手の範囲(場の真ん中から)。 */
    public static final double GUIDE_R = 48;
    /** 技の始めに出す案内(技の id = 案内の id)。 */
    private static final Set<String> GUIDED_MOVES = Set.of("tug", "shard", "gaze", "breath", "quake", "flash", "doom");
    /** 出した案内(人ごと。戦いの間だけ。保存しない)。 */
    private final Map<UUID, Set<String>> guided = new HashMap<>();

    /** 場の近くの人(except を除く)のうち、まだ見ていない人に案内を出す。 */
    public void guideAll(String id) {
        guideAll(id, null);
    }

    public void guideAll(String id, @javax.annotation.Nullable UUID except) {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 c = home();
        for (ServerPlayer p : sl.getPlayers(p -> p.isAlive() && !p.isSpectator() && p.distanceToSqr(c) < GUIDE_R * GUIDE_R && !p.getUUID().equals(except))) guide(p, id);
    }

    /** 一人に案内を出す(同じ戦いで同じ案内は一度だけ。文は mmmo.guide.ash.&lt;id&gt;)。 */
    public void guide(@javax.annotation.Nullable LivingEntity e, String id) {
        if (!(e instanceof ServerPlayer p)) return;
        if (!guided.computeIfAbsent(p.getUUID(), u -> new java.util.HashSet<>()).add(id)) return;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new com.mmmo.mob.BossGuidePayload("ash." + id));
    }

    /** 案内を出したか(試験用)。 */
    public boolean guided(Player p, String id) {
        Set<String> s = guided.get(p.getUUID());
        return s != null && s.contains(id);
    }

    @Override
    public void onMoveStart(Move move) {
        super.onMoveStart(move);
        if (!level().isClientSide && GUIDED_MOVES.contains(move.id)) guideAll(move.id);
    }

    // ---- 場の外の戦い(2026-12-08)

    /** レイドの場: 王を場の外(真ん中から北へ RaidArenas.ASH_KING_OUT)に置き、場の真ん中を覚える。場の方(南)を向く。 */
    public void standOutside(Vec3 center) {
        stage = center;
        home = center;
        setOutside(true);
        moveTo(center.x, center.y, center.z - com.mmmo.world.RaidArenas.ASH_KING_OUT, 0F, 0F);
        face(0F);
        var follow = getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
        if (follow != null && follow.getBaseValue() < OUT_FOLLOW) follow.setBaseValue(OUT_FOLLOW);
    }

    /** 場の外に居るか(HP 半分まで)。 */
    public boolean outside() {
        return outside;
    }

    private void setOutside(boolean on) {
        outside = on;
        entityData.set(OUT, on);
    }

    /** 今の大きさの倍率(場の外では OUT_SCALE。描く方は同期の値 OUT を見る)。 */
    public float size() {
        return entityData.get(OUT) ? OUT_SCALE : 1F;
    }

    @Override
    public float renderScale() {
        return size();
    }

    /** 場の外の大きな体が画面の端で消えないように、描く範囲を広げる。 */
    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        AABB b = super.getBoundingBoxForCulling();
        return size() == 1F ? b : b.inflate(getBbWidth() * (OUT_SCALE - 1F), 0, getBbWidth() * (OUT_SCALE - 1F)).expandTowards(0, getBbHeight() * (OUT_SCALE - 1F), 0);
    }

    /** 場の縁の、王に一番近い所。 */
    public Vec3 edge() {
        return home().add(Moves.flat(home(), position()).scale(FIELD_R));
    }

    /** p から場の真ん中へ k ブロック寄せた所。 */
    private Vec3 inward(Vec3 p, double k) {
        return p.add(Moves.flat(p, home()).scale(k));
    }

    /** 場の外から場の向こうの縁まで(ブロック)。 */
    public double outReach() {
        return Math.hypot(getX() - home().x, getZ() - home().z) + FIELD_R + 2;
    }

    /** 場の中へ寄せた所(真ん中から FIELD_R まで。高さは床)。 */
    private Vec3 onStage(Vec3 p) {
        Vec3 c = home();
        double dx = p.x - c.x, dz = p.z - c.z, d = Math.hypot(dx, dz), max = FIELD_R - 1;
        if (d > max) {
            dx *= max / d;
            dz *= max / d;
        }
        return new Vec3(c.x + dx, c.y, c.z + dz);
    }

    /** 手(KingHand)に入った傷: 手首の弱点の倍率で王が受ける。 */
    public boolean hurtFromHand(com.mmmo.mob.prop.KingHand hand, DamageSource source, float amount) {
        if (!isAlive()) return false;
        handHit = true;
        try {
            return hurt(source, amount);
        } finally {
            handHit = false;
        }
    }

    /** 場の床の灰から手を突き出す(場の外の間だけ)。出した手(出せなければ null)。 */
    @javax.annotation.Nullable
    public com.mmmo.mob.prop.KingHand hand(Vec3 at, int life) {
        if (!outside || !(level() instanceof ServerLevel sl)) return null;
        com.mmmo.mob.prop.KingHand h = ModEntityTypes.ASH_KING_HAND.get().create(sl);
        if (h == null) return null;
        Vec3 p = onStage(at);
        float yaw = Area.yawOf(Moves.flat(position(), p));
        h.moveTo(p.x, p.y, p.z, yaw, 0F);
        h.setYBodyRot(yaw);
        h.setYHeadRot(yaw);
        h.setup(this, life);
        if (!sl.addFreshEntity(h)) return null;
        Moves.fx(this, MobFx.Kind.GROUND_RUPTURE, p, 0F, 2.5, ASH, false);
        Moves.fx(this, MobFx.Kind.DUST, p, 3);
        addTornado(p);   // 手が床を掻くたびに灰の竜巻が増える
        return h;
    }

    /** 場の縁(王の側)に両の手を突く(床崩し・火柱・呼び出しの後)。 */
    private void handsAtEdge() {
        Vec3 e = inward(edge(), 2.5), side = Moves.flat(home(), position()).yRot((float) (Math.PI / 2));
        hand(e.add(side.scale(5)), HAND_STAY);
        hand(e.add(side.scale(-5)), HAND_STAY);
    }

    /** 今出ている手(試験用)。 */
    public List<com.mmmo.mob.prop.KingHand> hands() {
        return level().getEntitiesOfClass(com.mmmo.mob.prop.KingHand.class, new AABB(home(), home()).inflate(FIELD_R + 8, 16, FIELD_R + 8), h -> h.isAlive() && h.owner() == this);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // 場の外の間、王の体には傷が入らない(手を打つ。/kill などは通す)
        if (outside && !handHit && !level().isClientSide && source.getEntity() != null && !(source.getEntity() instanceof net.minecraft.world.entity.monster.Enemy)
                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return super.hurt(source, amount);
    }

    /** 場の外の間は、場の中の相手は見えている(壁の上の見えない壁を越えて)。 */
    @Override
    public boolean hasLineOfSight(net.minecraft.world.entity.Entity e) {
        if (outside && e.distanceToSqr(home()) < (FIELD_R + 6) * (FIELD_R + 6)) return true;
        return super.hasLineOfSight(e);
    }

    /** 場の外の間は、全部の技が場の中へ届く(間合いを見ない)。 */
    @Override
    public double moveRange(LivingEntity target) {
        return outside ? 7.0 : super.moveRange(target);
    }

    /** 手下を出す所(i 番目): 場の外の間は王の側の縁の内、真ん中に出た後は灰の山の外。 */
    @Override
    public Vec3 minionSpot(int i) {
        if (outside) {
            Vec3 e = inward(edge(), 4 + getRandom().nextDouble() * 6), side = Moves.flat(home(), position()).yRot((float) (Math.PI / 2));
            return onStage(e.add(side.scale((i % 2 == 0 ? 1 : -1) * (2 + getRandom().nextDouble() * 7))));
        }
        LivingEntity t = getTarget();
        double base = t != null ? Math.atan2(t.getZ() - getZ(), t.getX() - getX()) : getRandom().nextDouble() * Math.PI * 2;
        double a = base + (i % 2 == 0 ? 1 : -1) * (0.5 + 0.35 * i), d = MINION_MIN + getRandom().nextDouble() * (MINION_MAX - MINION_MIN);
        return onStage(new Vec3(getX() + Math.cos(a) * d, getY(), getZ() + Math.sin(a) * d));
    }

    /** 真ん中が割れる前触れ(sink の発動): 場の真ん中の円・ひび・知らせ。 */
    private void prepareEmerge() {
        show(Area.circle(home(), EMERGE_PUSH_R), EMERGE_AT);
        Moves.fx(this, MobFx.Kind.FLOOR_CRACK, home(), (float) EMERGE_AT, EMERGE_PUSH_R, fire(), false);
        Moves.sound(this, SoundEvents.DEEPSLATE_BREAK, 2F, 0.4F);
        Moves.sound(this, SoundEvents.WITHER_AMBIENT, 2F, 0.4F);
        for (Player p : level().getEntitiesOfClass(Player.class, new AABB(home(), home()).inflate(FIELD_R + 10, 16, FIELD_R + 10)))
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.ash_king.emerge"), true);
    }

    /** HP 半分: 場の真ん中が割れて王が出てくる。周りの相手を押しのけ、手を沈め、崩れた床を戻す。以後は場の真ん中で戦う。 */
    public void emerge() {
        if (!outside) return;
        Vec3 c = home();
        restoreFloor();
        releaseGrab(false);
        for (com.mmmo.mob.prop.KingHand h : hands()) h.sinkNow();
        for (LivingEntity e : Moves.foes(this, c, EMERGE_PUSH_R)) {
            Vec3 v = Moves.flat(c, e.position());
            if (v.lengthSqr() < 1.0E-4) v = new Vec3(0, 0, 1);
            e.hurt(damageSources().mobAttack(this), Moves.atk(this, 0.8F));
            e.setDeltaMovement(v.x * 1.6, 0.55, v.z * 1.6);
            e.hurtMarked = true;
        }
        tornadoes.clear();
        restoreCover();
        for (com.mmmo.mob.prop.IceProp p : stakes()) p.discard();
        stakes.clear();
        setOutside(false);
        guideAll("emerge");
        LivingEntity t = getTarget();
        float yaw = t == null ? 0F : Area.yawOf(Moves.flat(c, t.position()));
        teleportTo(c.x, c.y, c.z);
        face(yaw);
        Moves.fx(this, MobFx.Kind.FIRE_ERUPT, c, 6.0, fire());
        Moves.fx(this, MobFx.Kind.SHOCKWAVE, c, EMERGE_PUSH_R, hitColor());
        Moves.fx(this, MobFx.Kind.GROUND_RUPTURE, c, 0F, EMERGE_PUSH_R, ASH, false);
        Moves.sound(this, SoundEvents.GENERIC_EXPLODE.value(), 3F, 0.4F);
        onPhase2Roar();
    }

    private int fire() {
        return blue() ? BLUE_COLOR : COLOR;
    }

    /** 叩きつけの円の場所(相手の所。届く所まで)。 */
    private Vec3 reachTo(LivingEntity t, double reach) {
        if (outside) return onStage(t == null ? inward(edge(), 6) : t.position());   // 場の外からは場のどこへでも
        Vec3 at = t == null ? position().add(flatDir(getYRot()).scale(6)) : t.position();
        Vec3 d = Moves.flat(position(), at);
        double dist = Math.min(reach, Math.max(3, Math.hypot(at.x - getX(), at.z - getZ())));
        return position().add(d.scale(dist));
    }

    /** 手の一撃: 円の中の相手を打ち、地面がめくれる。 */
    private void smite(Move mv, Vec3 at, double r, float mult) {
        for (LivingEntity e : Moves.foesIn(this, Area.circle(at, r)))
            Moves.hit(this, mv, e, Moves.atk(this, mult), Moves.flat(at, e.position()).scale(0.8), 0.5);
        Moves.fx(this, MobFx.Kind.SHOCKWAVE, at, r, hitColor());
        Moves.fx(this, MobFx.Kind.GROUND_RUPTURE, at, 0F, r, ASH, false);
        Moves.sound(this, SoundEvents.GENERIC_EXPLODE.value(), 1.4F, 0.5F);
    }

    @Override
    protected List<Move> buildMoves() {
        // ---- 薙ぎ払い(第三形態は続けて叩きつけ)
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(70).weight(4).timing(24, 8, 26).grade(HitGrade.HEAVY).noAim();
        sweep.onStart((m, t) -> {
            SunkenAshKing k = self(m);
            k.face(k.yawTo(t));
            if (k.outside) {   // 場の外: 場の縁から、場を渡る扇(横へ逃げる)
                k.sweepFrom = k.edge();
                k.show(Area.fan(k.sweepFrom, Area.yawOf(Moves.flat(k.sweepFrom, t == null ? k.home() : t.position())), FIELD_R * 2 + 2, SWEEP_HALF_OUT), k.windup(sweep));
            } else {
                k.sweepFrom = k.feet();
                k.show(Area.fan(k.feet(), m.getYRot(), SWEEP_R, SWEEP_HALF), k.windup(sweep));
            }
        }).onFire((m, t) -> {
            SunkenAshKing k = self(m);
            Area a = k.areas.get(0);
            double len = k.outside ? FIELD_R * 2 + 2 : SWEEP_R;
            for (LivingEntity e : Moves.foesIn(m, a))
                Moves.hit(m, sweep, e, Moves.atk(m, 1.3F), Moves.flat(k.sweepFrom, e.position()).scale(1.0), 0.4);
            Moves.fx(m, MobFx.Kind.SWEEP, k.sweepFrom, len, k.hitColor());
            for (int i = -1; i <= 1; i++) Moves.fx(m, MobFx.Kind.WIND_BLADE, k.sweepFrom, a.yaw() + i * (k.outside ? 18F : 40F), len + 4, ASH, false);   // 灰の波
            Moves.fx(m, MobFx.Kind.DUST, k.sweepFrom.add(flatDir(a.yaw()).scale(5)), 5);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 2F, 0.4F);
        }).onEnd((m, t) -> {
            if (self(m).blue() && t != null && t.isAlive() && self(m).moveGoal != null) self(m).moveGoal.follow("slam");
        });
        // ---- 叩きつけ(地のひびの火が残る)
        Move slam = Move.of("slam").range(0, SLAM_REACH + SLAM_R).cooldown(80).weight(4).timing(20, 4, 32).grade(HitGrade.HEAVY).unparryable().sign(COLOR);
        slam.onStart((m, t) -> {
            Vec3 at = self(m).reachTo(t, SLAM_REACH);
            self(m).face(Area.yawOf(Moves.flat(m.position(), at)));
            self(m).setMoveVec(at);
            self(m).show(Area.circle(at, SLAM_R), self(m).windup(slam));
        }).onFire((m, t) -> {
            Vec3 at = self(m).moveVec();
            self(m).smite(slam, at, SLAM_R, 1.6F);
            self(m).hand(at, HAND_STAY);   // 場の外: 叩きつけた手が残る
            Area f = Area.line(at, m.getYRot(), FISSURE_LEN, FISSURE_HALF);
            self(m).fissures.add(new Object[] {f, m.tickCount + FISSURE_TICKS});
            self(m).show(f, FISSURE_TICKS);
            Moves.fx(m, MobFx.Kind.LIGHT_RAY, at, m.getYRot(), FISSURE_LEN, self(m).fire(), false);   // 走るひびの火
            if (m.level() instanceof ServerLevel sl)
                for (int i = 1; i <= 3; i++) {
                    Vec3 p = at.add(flatDir(m.getYRot()).scale(FISSURE_LEN * i / 3.0));
                    Scheduler.later(sl, i * 3, () -> {
                        if (m.isAlive()) Moves.fx(m, MobFx.Kind.FIRE_ERUPT, p, 1.4, self(m).fire());
                    });
                }
        });
        // ---- 連続の叩きつけ(第二形態から): 左・右・左と相手を追い、最後に両の拳
        Move pound = Move.of("pound").range(0, POUND_REACH + POUND_R).cooldown(200).weight(4).timing(18, 42, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        pound.onStart((m, t) -> {
            Vec3 at = self(m).reachTo(t, POUND_REACH);
            self(m).face(Area.yawOf(Moves.flat(m.position(), at)));
            self(m).setMoveVec(at);
            Telegraphs.show(m, Area.circle(at, POUND_R), self(m).windup(pound));
        }).active((m, t, k) -> {
            for (int i = 0; i < POUND_AT.length; i++) {
                if (k != POUND_AT[i]) continue;
                boolean last = i == POUND_AT.length - 1;
                self(m).smite(pound, self(m).moveVec(), last ? POUND_LAST_R : POUND_R, last ? 1.8F : 1.1F);
                if (last) {
                    Moves.fx(m, MobFx.Kind.FIRE_BLAST, self(m).moveVec(), 0F, POUND_LAST_R * 0.6, self(m).fire(), false);
                    self(m).hand(self(m).moveVec(), HAND_STAY);
                }
                else {
                    // 次の一撃は今の相手の所(追う)。最後は両の拳で大きい
                    Vec3 next = self(m).reachTo(t, POUND_REACH);
                    self(m).face(Area.yawOf(Moves.flat(m.position(), next)));
                    self(m).setMoveVec(next);
                    Telegraphs.show(m, Area.circle(next, i == POUND_AT.length - 2 ? POUND_LAST_R : POUND_R), POUND_AT[i + 1] - k);
                }
            }
        });
        // ---- 床崩し(第二形態から): 場の床の模様が割れて落ちる
        Move quake = Move.of("quake").range(0, 40).cooldown(520).weight(4).timing(30, 8, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> (phase2(m) || self(m).outside) && self(m).collapsed.isEmpty());
        quake.onStart((m, t) -> {
            SunkenAshKing k = self(m);
            Quake q = Quake.values()[m.getRandom().nextInt(Quake.values().length)];
            List<Area> pat = new ArrayList<>(quakeAreas(k.home(), q, m.getRandom().nextFloat() * 360F));
            if (k.blue()) pat.addAll(quakeAreas(k.home(), Quake.values()[(q.ordinal() + 1 + m.getRandom().nextInt(3)) % Quake.values().length], m.getRandom().nextFloat() * 360F));
            for (Area a : pat) k.show(a, k.windup(quake) + 2);
            Moves.fx(m, MobFx.Kind.FLOOR_CRACK, k.home(), (float) k.windup(quake), FIELD_R, k.fire(), false);
            Moves.sound(m, SoundEvents.DEEPSLATE_BREAK, 2F, 0.4F);
        }).onFire((m, t) -> {
            SunkenAshKing k = self(m);
            int n = k.collapse(k.areas, k.blue() ? BLUE_COLLAPSE_TICKS : COLLAPSE_TICKS);
            Moves.fx(m, MobFx.Kind.FLOOR_FALL, k.home(), 0F, FIELD_R, k.fire(), false);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), 8, k.hitColor());
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 2F, 0.4F);
            Moves.sound(m, SoundEvents.DEEPSLATE_BREAK, 2F, 0.6F);
            if (n == 0) Mmmo.LOGGER.debug("灰に沈む王: 床崩しで崩れた床が無い");
            if (k.outside) k.handsAtEdge();
        });
        // ---- 掴み上げ
        Move grab = Move.of("grab").range(0, GRAB_R).cooldown(160).weight(3).timing(20, 8, 70).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        grab.onStart((m, t) -> {
            SunkenAshKing k = self(m);
            k.face(k.yawTo(t));
            if (k.outside) {   // 場の外: 場の縁から相手へ伸びる線
                Vec3 e = k.edge();
                k.show(Area.line(e, Area.yawOf(Moves.flat(e, t == null ? k.home() : t.position())), FIELD_R * 2 + 2, GRAB_HALF), k.windup(grab));
            } else k.show(Area.line(k.feet(), m.getYRot(), GRAB_R, GRAB_HALF), k.windup(grab));
        }).onFire((m, t) -> {
            LivingEntity best = null;
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (best == null || m.distanceToSqr(e) < m.distanceToSqr(best)) best = e;
            if (best != null && Moves.hit(m, grab, best, Moves.atk(m, 0.6F), Vec3.ZERO, 0)) {
                self(m).startGrab(best);
                Moves.fx(m, MobFx.Kind.BURST, best.position().add(0, 1, 0), 2.0, self(m).hitColor());
            }
            Moves.sound(m, SoundEvents.SKELETON_HURT, 2F, 0.4F);
        });
        // ---- 胸の炉の光: 体ごと回して前を薙ぐ(第三形態は往復)
        Move beam = Move.of("beam").range(0, BEAM_LEN).cooldown(220).weight(3).timing(32, BEAM_ACTIVE, 28).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        beam.onStart((m, t) -> {
            SunkenAshKing k = self(m);
            k.face(k.yawTo(t));
            k.beamYaw = m.getYRot();
            k.show(Area.fan(k.feet(), m.getYRot(), k.beamLen(), k.beamSwing()), k.windup(beam) + BEAM_ACTIVE);
            Moves.fx(m, MobFx.Kind.FIRE_GATHER, k.chestPos(), (float) k.windup(beam), 3.0, k.fire(), false);
            Moves.sound(m, SoundEvents.BLAZE_AMBIENT, 2F, 0.4F);
        }).onFire((m, t) -> Moves.sound(m, SoundEvents.BEACON_ACTIVATE, 2F, 0.5F)).active((m, t, k) -> {
            SunkenAshKing s = self(m);
            float yaw = s.beamYaw + beamOffset(k, s.blue(), s.beamSwing());
            s.face(yaw);
            if (k % 2 == 0) Moves.fx(m, MobFx.Kind.KING_BEAM, s.chestPos(), yaw, s.beamLen(), s.fire(), false);
            if (k % 4 != 0) return;
            Vec3 dir = flatDir(yaw);
            for (LivingEntity e : Moves.foesIn(m, Area.line(s.feet(), yaw, s.beamLen(), BEAM_HALF)))
                if (Moves.hit(m, beam, e, Moves.atk(m, 0.6F), dir.scale(0.3), 0.1)) e.igniteForSeconds(BURN_SECONDS);
            if (k % 8 == 0) Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1.4F, 0.4F);
        });
        // ---- 衛兵を呼ぶ
        Move summon = Move.of("summon").range(0, 30).cooldown(400).weight(2).timing(24, 20, 24).grade(HitGrade.LIGHT).noAim()
                .when((m, t) -> self(m).minions() < SUMMON_CAP);
        summon.onFire((m, t) -> {
            self(m).callMinions(self(m).summonList());
            if (self(m).outside) self(m).handsAtEdge();
            Moves.fx(m, MobFx.Kind.DUST, m.position(), 8);
            Moves.sound(m, SoundEvents.SKELETON_AMBIENT, 2F, 0.5F);
        });
        // ---- 外へ広がる火柱
        Move pillars = Move.of("pillars").range(0, PILLAR_STEP * PILLAR_RINGS).cooldown(200).weight(3).timing(28, 24, 26).grade(HitGrade.HEAVY).unparryable()
                .sign(COLOR).noAim();
        pillars.onStart((m, t) -> {
            SunkenAshKing s = self(m);
            for (int i = 0; i < PILLAR_RINGS; i++)
                s.show(s.pillarRing(i), s.windup(pillars) + PILLAR_GAP * i);
        }).active((m, t, k) -> {
            if (k % PILLAR_GAP != 0 || k / PILLAR_GAP >= PILLAR_RINGS) return;
            int ring = k / PILLAR_GAP;
            Area a = self(m).areas.get(ring);
            for (LivingEntity e : Moves.foesIn(m, a))
                if (Moves.hit(m, pillars, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.4), 0.6)) e.igniteForSeconds(BURN_SECONDS);
            SunkenAshKing s = self(m);
            double mid = (a.a() + a.b()) * 0.5;   // 輪の内と外の半径の中ほど(Area.ring: a = 外、b = 内)
            int n = s.outside ? (int) Math.ceil(mid * Math.PI * 2 / 3.0) : 6 + ring * 3;
            for (int i = 0; i < n; i++) {
                double ang = (i + (ring % 2) * 0.5) * Math.PI * 2 / n;
                Vec3 p = m.position().add(Math.cos(ang) * mid, 0, Math.sin(ang) * mid);
                if (s.outside && Math.hypot(p.x - s.home().x, p.z - s.home().z) > FIELD_R + 1) continue;   // 場の外は立てない
                Moves.fx(m, MobFx.Kind.SOUL_PILLAR, p, 0F, (s.outside ? BAND_W : PILLAR_STEP) * 0.45, s.fire(), false);
            }
            if (!s.outside) Moves.fx(m, MobFx.Kind.FIRE_ERUPT, m.position(), mid, s.hitColor());
            else if (ring == PILLAR_RINGS - 1) s.handsAtEdge();
            Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1.6F, 0.5F);
        });
        // ---- 硬貨の雨(第二形態から): 燃える硬貨の火球が相手の周りへ落ちる
        Move coins = Move.of("coins").range(0, COIN_RANGE).cooldown(160).weight(3).timing(26, 34, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m) || self(m).outside);
        coins.onFire((m, t) -> {
            if (t == null) return;
            SunkenAshKing k = self(m);
            for (Vec3 s : k.spots(t, k.blue() ? BLUE_COINS : COINS, COIN_SPREAD, k.outside ? k.outReach() : COIN_RANGE)) {
                k.show(Area.circle(s, COIN_R), MobFx.FIREBALL_TICKS);
                Moves.fx(m, MobFx.Kind.FIREBALL_FALL, s, m.getYRot() + m.getRandom().nextFloat() * 60F - 30F, COIN_R, GOLD, false);
            }
            Moves.fx(m, MobFx.Kind.COIN_BURST, k.chestPos(), 4.0, GOLD);
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 2F, 0.6F);
        }).active((m, t, k) -> {
            if (k != MobFx.FIREBALL_TICKS - 1) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, coins, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.3);
                Moves.fx(m, MobFx.Kind.COIN_BURST, a.origin(), COIN_R, GOLD);
            }
            Moves.sound(m, SoundEvents.ANVIL_LAND, 1F, 1.4F);
        });
        // ---- 肋の鎖(第二形態から): 遠くの一人を引き寄せて、そのまま掴み上げへ
        Move chain = Move.of("chain").range(6, CHAIN_LEN).cooldown(180).weight(3).timing(22, 10, 26).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m) || self(m).outside);
        chain.onStart((m, t) -> {
            SunkenAshKing k = self(m);
            k.face(k.yawTo(t));
            if (k.outside) {   // 場の外: 場の縁から伸びる鎖
                Vec3 e = k.edge();
                k.show(Area.line(e, Area.yawOf(Moves.flat(e, t == null ? k.home() : t.position())), FIELD_R * 2 + 2, CHAIN_HALF), k.windup(chain));
            } else k.show(Area.line(k.feet(), m.getYRot(), CHAIN_LEN, CHAIN_HALF), k.windup(chain));
            Moves.sound(m, SoundEvents.CHAIN_PLACE, 2F, 0.5F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (Moves.hit(m, chain, e, Moves.atk(m, 0.7F), Vec3.ZERO, 0)) {
                    SunkenAshKing k = self(m);
                    // 場の外: 場の縁(の少し内)まで引き寄せる(場から引きずり出さない)
                    Vec3 to = k.outside ? k.inward(k.edge(), 3) : m.position();
                    double pull = k.outside ? Math.min(CHAIN_PULL, Math.hypot(to.x - e.getX(), to.z - e.getZ()) / 9.0) : CHAIN_PULL;
                    Vec3 in = Moves.flat(e.position(), to).scale(pull);
                    e.setDeltaMovement(in.x, 0.4, in.z);
                    e.hurtMarked = true;
                    Moves.fx(m, MobFx.Kind.STARS, e.position().add(0, 1, 0), 1.0, CHAIN_HOT);
                }
            Area ca = self(m).areas.get(0);
            Moves.fx(m, MobFx.Kind.LIGHT_RAY, ca.origin(), ca.yaw(), self(m).outside ? FIELD_R * 2 + 2 : CHAIN_LEN, CHAIN_HOT, false);
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 2F, 0.4F);
        }).onEnd((m, t) -> {
            if (t != null && t.isAlive() && (self(m).outside || m.distanceTo(t) < GRAB_R + 2) && self(m).moveGoal != null) self(m).moveGoal.follow("grab");
        });
        // ---- 王冠の閃光(第二形態から)
        Move flash = Move.of("flash").range(0, FLASH_R).cooldown(240).weight(2).timing(26, 6, 30).grade(HitGrade.LIGHT).unparryable().sign(0xFFF0A0).noAim()
                .when((m, t) -> phase2(m) || self(m).outside);
        flash.onStart((m, t) -> {
            Moves.fx(m, MobFx.Kind.GATHER, self(m).crown(), 2.5, 0xFFF0A0);
            Moves.fx(m, MobFx.Kind.KING_CROWN, self(m).crown(), (float) self(m).windup(flash), FLASH_R, 0xFFF0A0, false);
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 2F, 0.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : self(m).outside ? Moves.foes(m, self(m).home(), FIELD_R + 4) : Moves.foes(m, m.position(), FLASH_R))
                if (self(m).looksAtMe(e) && Moves.hit(m, flash, e, Moves.atk(m, 0.4F), Vec3.ZERO, 0)) {
                    e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, FLASH_TICKS, 0));
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FLASH_TICKS, 2));
                }
            Moves.fx(m, MobFx.Kind.KING_CROWN, self(m).crown(), 0F, FLASH_R, 0xFFF0A0, false);
            Moves.sound(m, SoundEvents.FIREWORK_ROCKET_BLAST, 2F, 0.5F);
        });
        // ---- 沈む(第二形態へ。強いて出すだけ)
        Move sink = Move.of("sink").cooldown(0).weight(1).timing(0, 40, 12).armor(1000F).noAim().when((m, t) -> false);
        sink.onFire((m, t) -> {
            if (self(m).outside) {   // 場の外(HP 半分): 場の真ん中が割れ、EMERGE_AT の後に王が出てくる
                self(m).prepareEmerge();
                return;
            }
            self(m).onPhase2Roar();
            for (LivingEntity e : Moves.foes(m, m.position(), ROAR_R)) {
                Vec3 v = Moves.flat(m.position(), e.position()).scale(1.1);
                e.push(v.x, 0.35, v.z);
                e.hurtMarked = true;
            }
        }).active((m, t, k) -> {
            if (k == EMERGE_AT && self(m).outside) self(m).emerge();
        });
        // ---- 灰都の終焉(第三形態): 願いの灯の中へ逃げるか、炉を打って止める
        Move doom = Move.of("doom").range(0, 40).cooldown(1100).weight(5).timing(110, 6, 70).grade(HitGrade.HEAVY).unparryable().sign(BLUE_COLOR).noAim()
                .when((m, t) -> self(m).blue());
        doom.onStart((m, t) -> {
            SunkenAshKing k = self(m);
            int w = k.windup(doom);
            k.doomHp = m.getHealth();
            k.safe.clear();
            k.safe.addAll(safeSpots(k.home(), SAFE_COUNT, m.getRandom().nextDouble() * Math.PI * 2, m.getRandom().nextDouble()));
            k.show(Area.circle(k.home(), DOOM_R), w);
            for (Area s : k.safe) Moves.fx(m, MobFx.Kind.WISH_LANTERN, s.origin(), (float) w, SAFE_R, GOLD, false);
            Moves.fx(m, MobFx.Kind.KING_DOOM, m.position(), (float) w, DOOM_R, k.fire(), false);
            Moves.sound(m, SoundEvents.WITHER_SPAWN, 2F, 0.4F);
            for (Player p : m.level().getEntitiesOfClass(Player.class, m.getBoundingBox().inflate(DOOM_R + 8)))
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.ash_king.doom"), true);
        }).onFire((m, t) -> {
            SunkenAshKing k = self(m);
            for (LivingEntity e : Moves.foes(m, k.home(), DOOM_R + 1)) {
                if (inSafe(k.safe, e.position())) continue;
                if (Moves.hit(m, doom, e, Moves.atk(m, 4.0F), Moves.flat(m.position(), e.position()).scale(1.2), 0.6)) e.igniteForSeconds(BURN_SECONDS * 2);
            }
            Moves.fx(m, MobFx.Kind.KING_DOOM_BLAST, k.home(), 0F, DOOM_R, k.fire(), false);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 3F, 0.3F);
            Moves.sound(m, SoundEvents.WITHER_DEATH, 1.5F, 0.6F);
            k.safe.clear();
        });
        // ---- 前半の場のギミック(場の外の間だけ。依頼者の選択 2026-12-08)
        // 玉座の欠片(17): 背の玉座の壁を引き剥がして場へ投げ込む。落ちた所を打ち、欠片は場に残って遮るものになる
        Move shard = Move.of("shard").range(0, 40).cooldown(240).weight(3).timing(26, 10, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> self(m).outside);
        shard.onStart((m, t) -> {
            SunkenAshKing k = self(m);
            List<Vec3> at = new ArrayList<>();
            for (Vec3 v : k.spots(t, SHARD_COUNT + 2, 7, k.outReach())) {
                Vec3 q = k.onStage(v);
                boolean far = true;
                for (Vec3 o : at) if (o.distanceTo(q) < SHARD_R * 2.5) far = false;
                if (far && at.size() < SHARD_COUNT) at.add(q);
            }
            for (Vec3 q : at) {
                k.show(Area.circle(q, SHARD_R), k.windup(shard));
                Moves.fx(m, MobFx.Kind.ROCKFALL, q, k.windup(shard), SHARD_R, 0x4A403A, false);
            }
            Moves.sound(m, SoundEvents.DEEPSLATE_BREAK, 2F, 0.5F);
        }).onFire((m, t) -> {
            SunkenAshKing k = self(m);
            for (Area a : List.copyOf(k.areas)) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, shard, e, Moves.atk(m, 1.3F), Moves.flat(a.origin(), e.position()).scale(0.9), 0.4);
                Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, a.origin(), 0F, SHARD_R, ASH, false);
                Moves.fx(m, MobFx.Kind.FIRE_ERUPT, a.origin(), SHARD_R, k.fire());
                k.cover(a.origin(), 3, 2, 2, true);
            }
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 2F, 0.6F);
        });
        // 王冠の視線(5): 床から石の盾がせり上がり、王冠の光が場をなぞる。照らされると燃えて遅くなる。盾と欠片は光で削れる
        Move gaze = Move.of("gaze").range(0, 40).cooldown(320).weight(3).timing(30, 60, 20).grade(HitGrade.LIGHT).unparryable().sign(0xFFF0A0).noAim()
                .when((m, t) -> self(m).outside);
        gaze.onStart((m, t) -> {
            SunkenAshKing k = self(m);
            Vec3 c = k.onStage(t == null ? k.home() : t.position()), side = k.sideDir();
            if (m.getRandom().nextBoolean()) side = side.scale(-1);
            k.gazeFrom = k.onStage(c.subtract(side.scale(GAZE_SPAN)));
            k.gazeTo = k.onStage(c.add(side.scale(GAZE_SPAN)));
            k.show(Area.line(k.gazeFrom, Area.yawOf(Moves.flat(k.gazeFrom, k.gazeTo)), k.gazeFrom.distanceTo(k.gazeTo), GAZE_R), k.windup(gaze) + 6);
            for (int i = 0; i < SHIELD_COUNT; i++) {   // 石の盾(散らばる。真ん中寄り)
                double a = m.getRandom().nextDouble() * Math.PI * 2, d = 4 + m.getRandom().nextDouble() * (FIELD_R - 8);
                k.cover(k.home().add(Math.cos(a) * d, 0, Math.sin(a) * d), 3, 2, 1, false);
            }
            Moves.fx(m, MobFx.Kind.GATHER, self(m).crown(), 2.5, 0xFFF0A0);
            Moves.fx(m, MobFx.Kind.KING_CROWN, self(m).crown(), (float) k.windup(gaze), FLASH_R, 0xFFF0A0, false);
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 2F, 0.5F);
        }).active((m, t, k) -> {
            SunkenAshKing s = self(m);
            Vec3 spot = s.gazeFrom.lerp(s.gazeTo, Math.min(1.0, k / 60.0)), crown = self(m).crown();
            if (k % 4 == 0) {
                Telegraphs.show(m, Area.circle(spot, GAZE_R), 5);
                Moves.fx(m, MobFx.Kind.BURST, spot.add(0, 0.3, 0), GAZE_R * 0.6, 0xFFF0A0);
            }
            if (k % 2 == 0 && m.level() instanceof ServerLevel sl)
                for (int i = 0; i < 10; i++) {
                    double a = m.getRandom().nextDouble() * Math.PI * 2, r = Math.sqrt(m.getRandom().nextDouble()) * GAZE_R;
                    sl.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, spot.x + Math.cos(a) * r, spot.y + 0.2, spot.z + Math.sin(a) * r, 1, 0, 0.05, 0, 0.01);
                }
            if (k % GAZE_EVERY == 0)
                for (LivingEntity e : Moves.foes(m, spot, GAZE_R))
                    if (!s.shielded(crown, e.getEyePosition()) && Moves.hit(m, gaze, e, Moves.atk(m, 0.35F), Vec3.ZERO, 0)) {
                        e.igniteForSeconds(2);
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
                    }
            if (k % 10 == 0)   // 光の当たる遮るものが削れる
                for (List<BlockPos> c : List.copyOf(s.covers))
                    for (BlockPos b : c)
                        if (Math.hypot(b.getX() + 0.5 - spot.x, b.getZ() + 0.5 - spot.z) <= GAZE_R) {
                            s.wear(c, 0.01F);
                            break;
                        }
        });
        // 王の吐息(13): 大きく息を吸い、北から場の全体へ灰の波を吐く。遮るものの陰だけが安全。吐いた後、遮るものが崩れる
        Move breath = Move.of("breath").range(0, 40).cooldown(600).weight(3).timing(50, 30, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> self(m).outside && self(m).covers.size() >= 2);
        breath.onStart((m, t) -> {
            SunkenAshKing k = self(m);
            k.breathHit.clear();
            k.breathLanded.clear();
            k.show(Area.circle(k.home(), FIELD_R), k.windup(breath));
            Moves.fx(m, MobFx.Kind.GATHER, k.mouth(), 3.0, ASH);
            Moves.sound(m, SoundEvents.WITHER_AMBIENT, 2F, 0.3F);
            for (Player p : m.level().getEntitiesOfClass(Player.class, new AABB(k.home(), k.home()).inflate(FIELD_R + 10, 16, FIELD_R + 10)))
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.ash_king.breath"), true);
        }).active((m, t, k) -> {
            SunkenAshKing s = self(m);
            Vec3 south = s.southDir(), side = s.sideDir(), e0 = s.edge();
            double front = (k + 1) * BREATH_SPEED;
            if (k % 2 == 0)
                for (double x = -FIELD_R; x <= FIELD_R; x += 3) {
                    Vec3 q = e0.add(south.scale(front)).add(side.scale(x));
                    if (Math.hypot(q.x - s.home().x, q.z - s.home().z) <= FIELD_R + 1) Moves.fx(m, MobFx.Kind.DUST, q, 2);
                }
            for (LivingEntity e : Moves.foes(m, s.home(), FIELD_R + 3)) {
                double at = e.position().subtract(e0).dot(south);
                if (at > front || s.breathHit.contains(e.getUUID())) continue;
                s.breathHit.add(e.getUUID());
                if (s.shielded(s.mouth(), e.getEyePosition()) || s.shielded(s.mouth(), e.position().add(0, 0.5, 0))) continue;
                if (Moves.hit(m, breath, e, Moves.atk(m, 2.0F), south.scale(1.2), 0.4)) {
                    e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0));
                    s.breathLanded.add(e.getUUID());
                }
            }
            if (k % 6 == 0) Moves.sound(m, SoundEvents.ELYTRA_FLYING, 2F, 0.4F);
        }).onEnd((m, t) -> {
            SunkenAshKing k = self(m);
            for (List<BlockPos> c : List.copyOf(k.covers)) k.wear(c, COVER_WEAR);
        });
        // 影の手(14): 灰へ手を突き入れ、床下の影が一人を追う
        Move shadow = Move.of("shadow").range(0, 40).cooldown(360).weight(2).timing(20, 8, 16).grade(HitGrade.LIGHT).noAim()
                .when((m, t) -> self(m).outside && self(m).shadowHand() == null);
        shadow.onFire((m, t) -> {
            SunkenAshKing k = self(m);
            if (t == null || !(m.level() instanceof ServerLevel sl)) return;
            com.mmmo.mob.prop.KingHand h = ModEntityTypes.ASH_KING_HAND.get().create(sl);
            if (h == null) return;
            Vec3 p = k.inward(k.edge(), 2);
            h.moveTo(p.x, p.y, p.z, Area.yawOf(k.southDir()), 0F);
            h.setupShadow(k, t, SHADOW_TICKS);
            sl.addFreshEntity(h);
            k.guide(t, "shadow_me");
            k.guideAll("shadow", t.getUUID());
            Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, p, 0F, 2.5, ASH, false);
            Moves.sound(m, SoundEvents.SOUL_ESCAPE.value(), 2F, 0.4F);
        });
        // 燃える鎖の綱引き(6): 場の縁へ鎖を投げて杭を打ち、引き続ける。杭を壊さないと、王の側から床が帯ごとに崩れる
        Move tug = Move.of("tug").range(0, 40).cooldown(760).weight(3).timing(30, 200, 24).grade(HitGrade.HEAVY).unparryable().sign(CHAIN_HOT).noAim()
                .when((m, t) -> self(m).outside && self(m).collapsed.isEmpty() && self(m).stakes().isEmpty());
        tug.onStart((m, t) -> {
            SunkenAshKing k = self(m);
            k.tugBand = 0;
            for (Player p : m.level().getEntitiesOfClass(Player.class, new AABB(k.home(), k.home()).inflate(FIELD_R + 10, 16, FIELD_R + 10)))
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.ash_king.tug"), true);
            Moves.sound(m, SoundEvents.CHAIN_PLACE, 2F, 0.4F);
        }).onFire((m, t) -> {
            SunkenAshKing k = self(m);
            if (!(m.level() instanceof ServerLevel sl)) return;
            int n = TUG_STAKES + (k.raidPlayers() >= 4 ? 1 : 0);
            double base = Math.atan2(k.southDir().z, k.southDir().x);
            for (int i = 0; i < n; i++) {
                double a = base + (i - (n - 1) / 2.0) * Math.toRadians(70);
                Vec3 p = k.home().add(Math.cos(a) * (FIELD_R - 2), 0, Math.sin(a) * (FIELD_R - 2));
                com.mmmo.mob.prop.IceProp stake = ModEntityTypes.ICE_PROP.get().create(sl);
                if (stake == null) continue;
                stake.moveTo(p.x, p.y, p.z, 0F, 0F);
                stake.setup(com.mmmo.mob.prop.IceProp.STAKE, m.getMaxHealth() * STAKE_HP, 30 + 200 + 24 + 20, m.getUUID(), null);
                stake.setEnds(stake, m);
                stake.setGlowingTag(true);   // 壊す物は縁を光らせる(初見の案内)
                if (sl.addFreshEntity(stake)) k.stakes.add(stake.getUUID());
                Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, p, 0F, 2.0, ASH, false);
            }
            k.show(k.tugBand(0), TUG_EVERY);
            Moves.sound(m, SoundEvents.ANVIL_LAND, 2F, 0.5F);
        }).active((m, t, k) -> {
            SunkenAshKing s = self(m);
            if (k == 0 || k % TUG_EVERY != 0 || s.stakes().isEmpty()) return;
            s.collapse(List.of(s.tugBand(s.tugBand)), TUG_RESTORE + 200, true);
            Moves.fx(m, MobFx.Kind.FLOOR_FALL, s.edge(), 0F, FIELD_R, s.fire(), false);
            Moves.sound(m, SoundEvents.DEEPSLATE_BREAK, 2F, 0.4F);
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.5F, 0.3F);
            s.tugBand++;
            s.show(s.tugBand(s.tugBand), TUG_EVERY);
        }).onEnd((m, t) -> {
            SunkenAshKing k = self(m);
            for (com.mmmo.mob.prop.IceProp p : k.stakes()) p.discard();
            k.stakes.clear();
            if (!k.collapsed.isEmpty()) k.restoreAt = k.tickCount + TUG_RESTORE;
        });
        return List.of(sweep, slam, pound, quake, grab, beam, summon, pillars, coins, chain, flash, sink, doom, roarMove(COLOR), shard, gaze, breath, shadow, tug);
    }

    /** 炉の光の向きのずれ(発動から k tick 目。第三形態は往復)。 */
    public static float beamOffset(int k, boolean blue) {
        return beamOffset(k, blue, BEAM_SWING);
    }

    /** 炉の光の向きのずれ(振れ swing 度)。 */
    public static float beamOffset(int k, boolean blue, double swing) {
        double f = Math.min(1.0, Math.max(0.0, k / (double) BEAM_ACTIVE));
        if (blue) f = f < 0.5 ? f * 2 : 2 - f * 2;
        return (float) (swing - 2 * swing * f);
    }

    /** 火柱の i 番目の輪(場の外からは場を渡る帯: 幅 BAND_W、間 BAND_GAP の安全な帯。真ん中では王の周りの輪)。 */
    private Area pillarRing(int i) {
        if (outside) {
            double in = Math.hypot(getX() - home().x, getZ() - home().z) - FIELD_R + (BAND_W + BAND_GAP) * i;
            return Area.ring(feet(), in, in + BAND_W);
        }
        return Area.ring(feet(), PILLAR_STEP * i + 2.0, PILLAR_STEP * (i + 1) + 2.0);
    }

    // ---- 前半の場のギミック(2026-12-08)

    /** 場の中へ寄せた所(KingHand の影から)。 */
    public Vec3 onStageOf(Vec3 p) {
        return onStage(p);
    }

    /** 北(王の側)から南への向きと、それに直交する横の向き。 */
    private Vec3 southDir() {
        return Moves.flat(position(), home());
    }

    private Vec3 sideDir() {
        return southDir().yRot((float) (Math.PI / 2));
    }

    /** 遮るものがあるか: from から to まで、場の中の床より上に透けない塊があれば true(見えない壁・場の外は見ない)。 */
    public boolean shielded(Vec3 from, Vec3 to) {
        return shieldAt(from, to) != null;
    }

    /** 遮る塊の場所(無ければ null)。 */
    @javax.annotation.Nullable
    public BlockPos shieldAt(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 1.0E-3) return null;
        Vec3 u = d.scale(1 / len);
        double floorY = home().y;
        for (double t = 0.6; t < len - 0.3; t += 0.4) {
            Vec3 q = from.add(u.scale(t));
            if (q.y < floorY || Math.hypot(q.x - home().x, q.z - home().z) > FIELD_R + 1) continue;
            BlockPos b = BlockPos.containing(q);
            BlockState st = level().getBlockState(b);
            if (!st.isAir() && !st.is(Blocks.BARRIER) && st.isSolid()) return b;
        }
        return null;
    }

    /** 遮るものを置く(床の上。横 w × 高さ h × 奥 d、横は北南に直交)。人の居る所・塊のある所には置かない。置いたまとまり。 */
    private List<BlockPos> cover(Vec3 at, int w, int h, int d, boolean shard) {
        List<BlockPos> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel sl)) return out;
        Vec3 side = sideDir(), south = southDir();
        int fy = (int) Math.floor(home().y);
        for (int i = 0; i < w; i++)
            for (int k = 0; k < d; k++)
                for (int y = 0; y < h; y++) {
                    if (shard && y == h - 1 && getRandom().nextFloat() < 0.35F) continue;      // 欠片の上は欠ける
                    Vec3 q = at.add(side.scale(i - (w - 1) / 2.0)).add(south.scale(k - (d - 1) / 2.0));
                    BlockPos b = new BlockPos((int) Math.floor(q.x), fy + y, (int) Math.floor(q.z));
                    if (placed.containsKey(b) || !sl.getBlockState(b).isAir() || !sl.getBlockState(b.below()).isSolid() && y == 0) continue;
                    if (!sl.getEntitiesOfClass(LivingEntity.class, new AABB(b)).isEmpty()) continue;
                    placed.put(b, sl.getBlockState(b));
                    BlockState st = shard ? (getRandom().nextFloat() < 0.25F ? Blocks.GILDED_BLACKSTONE : getRandom().nextFloat() < 0.5F ? Blocks.BLACKSTONE
                            : Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS).defaultBlockState()
                            : (y == h - 1 ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS).defaultBlockState();
                    sl.setBlock(b, st, 2);
                    out.add(b);
                }
        if (!out.isEmpty()) {
            covers.add(out);
            Moves.fx(this, MobFx.Kind.DUST, at, 4);
            while (covers.size() > COVER_MAX) wear(covers.get(0), 1F);
        }
        return out;
    }

    /** 遮るものを崩す(割合 frac の塊を元へ。残りが無くなったまとまりは消す)。 */
    private void wear(List<BlockPos> c, float frac) {
        if (!(level() instanceof ServerLevel sl)) return;
        int n = frac >= 1F ? c.size() : Math.max(1, Math.round(c.size() * frac));
        for (int i = 0; i < n && !c.isEmpty(); i++) {
            BlockPos b = c.remove(c.size() - 1 - getRandom().nextInt(Math.min(c.size(), 3)));
            BlockState was = placed.remove(b);
            sl.setBlock(b, was == null ? Blocks.AIR.defaultBlockState() : was, 2);
            sl.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, Blocks.BLACKSTONE.defaultBlockState()),
                    b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.05);
        }
        if (c.isEmpty()) covers.remove(c);
    }

    /** 置いた遮るものを全部元へ戻す。 */
    public void restoreCover() {
        if (!(level() instanceof ServerLevel sl)) return;
        for (Map.Entry<BlockPos, BlockState> e : placed.entrySet()) if (sl.isLoaded(e.getKey())) sl.setBlock(e.getKey(), e.getValue(), 2);
        placed.clear();
        covers.clear();
        coverRestore = false;
    }

    /** 遮るものを置く(試験用。欠片 = shard、石の盾 = それ以外)。 */
    public int testCover(Vec3 at, boolean shard) {
        return shard ? cover(at, 3, 2, 2, true).size() : cover(at, 3, 2, 1, false).size();
    }

    /** 遮るもののまとまりの数(試験用)。 */
    public int covers() {
        return covers.size();
    }

    /** 灰の竜巻を足す(場の外の間だけ。TORNADO_MAX まで)。 */
    private void addTornado(Vec3 at) {
        if (!outside || tornadoes.size() >= TORNADO_MAX) return;
        double a = getRandom().nextDouble() * Math.PI * 2;
        guideAll("tornado");
        tornadoes.add(new Vec3[] {onStage(at.add(Math.cos(a) * 2, 0, Math.sin(a) * 2)), new Vec3(Math.cos(a) * TORNADO_SPEED, 0, Math.sin(a) * TORNADO_SPEED)});
        Moves.fx(this, MobFx.Kind.DUST, at, 3);
        Moves.sound(this, SoundEvents.ELYTRA_FLYING, 0.8F, 0.6F);
    }

    /** 今の竜巻の数(試験用)。 */
    public int tornadoes() {
        return tornadoes.size();
    }

    /** 竜巻: 場の中をゆっくりさまよい(近くの相手へ少し寄る)、触れた相手を巻き上げる。 */
    private void tickTornadoes() {
        if (tornadoes.isEmpty()) return;
        if (!outside || !isAlive()) {
            tornadoes.clear();
            return;
        }
        for (Vec3[] tw : tornadoes) {
            Vec3 pos = tw[0], vel = tw[1];
            LivingEntity near = null;
            for (LivingEntity e : Moves.foes(this, pos, 12)) if (near == null || e.distanceToSqr(pos) < near.distanceToSqr(pos)) near = e;
            Vec3 pull = near == null ? Vec3.ZERO : Moves.flat(pos, near.position()).scale(0.008);
            vel = vel.scale(0.94).add(pull).add((getRandom().nextDouble() - 0.5) * 0.02, 0, (getRandom().nextDouble() - 0.5) * 0.02);
            if (vel.length() > TORNADO_SPEED) vel = vel.normalize().scale(TORNADO_SPEED);
            Vec3 next = pos.add(vel);
            if (Math.hypot(next.x - home().x, next.z - home().z) > FIELD_R - 2) vel = Moves.flat(pos, home()).scale(TORNADO_SPEED);
            tw[0] = onStage(pos.add(vel));
            tw[1] = vel;
            if (tickCount % 2 == 0 && level() instanceof ServerLevel sl) {
                // 灰の渦: 上ほど広がる螺旋の煙と灰(風の演出の葉は灰の場に合わないので使わない)
                for (int i = 0; i < 6; i++) {
                    double h = (i + getRandom().nextDouble()) * 0.9, a = tickCount * 0.5 + i * 1.3, r = 0.4 + h * 0.35;
                    double x = tw[0].x + Math.cos(a) * r, z = tw[0].z + Math.sin(a) * r;
                    sl.sendParticles(i % 2 == 0 ? net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE : net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                            x, tw[0].y + h, z, 1, 0.05, 0.05, 0.05, 0.01);
                }
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.WHITE_ASH, tw[0].x, tw[0].y + 2, tw[0].z, 12, 1.0, 1.6, 1.0, 0.03);
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.ASH, tw[0].x, tw[0].y + 1, tw[0].z, 6, 0.8, 0.8, 0.8, 0.02);
            }
            for (LivingEntity e : Moves.foes(this, tw[0], TORNADO_R + 0.5)) {
                if (Math.abs(e.getY() - tw[0].y) > 3 || tossed.getOrDefault(e.getUUID(), 0) > tickCount) continue;
                tossed.put(e.getUUID(), tickCount + TORNADO_HIT_CD);
                e.hurt(damageSources().mobAttack(this), Moves.atk(this, 0.5F));
                e.setDeltaMovement(vel.x * 4, 1.15, vel.z * 4);
                e.hurtMarked = true;
                Moves.fx(this, MobFx.Kind.DUST, e.position(), 2);
            }
        }
    }

    /** 手が打ち崩された(KingHand): 一番近い竜巻が消える。 */
    public void onHandBroken(com.mmmo.mob.prop.KingHand hand) {
        Moves.fx(this, MobFx.Kind.BURST, hand.position().add(0, 1.2, 0), 2.0, ASH);
        Moves.sound(this, SoundEvents.SKELETON_DEATH, 2F, 0.5F);
        if (tornadoes.isEmpty()) return;
        Vec3[] best = tornadoes.get(0);
        for (Vec3[] tw : tornadoes) if (tw[0].distanceToSqr(hand.position()) < best[0].distanceToSqr(hand.position())) best = tw;
        tornadoes.remove(best);
        Moves.fx(this, MobFx.Kind.BURST, best[0].add(0, 1.5, 0), 2.5, 0xD8D0C8);
    }

    /** 影の手が止まった相手を捕えた: 王が掴み上げる(相手の下から手が出る)。 */
    public void shadowGrab(com.mmmo.mob.prop.KingHand shadow, LivingEntity t) {
        if (grabbed() != null) return;
        Moves.fx(this, MobFx.Kind.GROUND_RUPTURE, t.position(), 0F, 2.5, ASH, false);
        startGrab(t);
    }

    /** 今の影の手(無ければ null)。 */
    @javax.annotation.Nullable
    public com.mmmo.mob.prop.KingHand shadowHand() {
        for (com.mmmo.mob.prop.KingHand h : hands()) if (h.shadow()) return h;
        return null;
    }

    /** 打った杭の数(見えない物も含む。試験の失敗の文に出す)。 */
    public int stakeIds() {
        return stakes.size();
    }

    /** 綱引きの杭(生きている物)。 */
    public List<com.mmmo.mob.prop.IceProp> stakes() {
        List<com.mmmo.mob.prop.IceProp> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel sl)) return out;
        for (UUID id : stakes) if (sl.getEntity(id) instanceof com.mmmo.mob.prop.IceProp p && p.isAlive()) out.add(p);
        return out;
    }

    /** 杭が壊れた: 全部壊れると鎖が外れ、王は前へつんのめって両の手を場の縁に突く(打ち時)。崩れた床は戻る。 */
    @Override
    public void onPropBroken(com.mmmo.mob.prop.IceProp prop, @javax.annotation.Nullable Player by) {
        stakes.remove(prop.getUUID());
        if (!stakes.isEmpty() || !outside) return;
        Move cur = moveGoal == null ? null : moveGoal.current();
        if (cur != null && cur.id.equals("tug")) moveGoal.interrupt();
        restoreFloor();
        handsAtEdge();
        Moves.sound(this, SoundEvents.CHAIN_BREAK, 3F, 0.4F);
        for (Player p : level().getEntitiesOfClass(Player.class, new AABB(home(), home()).inflate(FIELD_R + 10, 16, FIELD_R + 10)))
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.ash_king.tug_snap"), true);
    }

    /** 綱引きの i 番目の帯(王の側の縁から TUG_BAND ずつ南へ)。 */
    private Area tugBand(int i) {
        Vec3 c = edge().add(southDir().scale(TUG_BAND * (i + 0.5)));
        return Area.line(c.subtract(sideDir().scale(FIELD_R + 2)), Area.yawOf(sideDir()), FIELD_R * 2 + 4, TUG_BAND / 2);
    }

    /** 炉の光の長さと振れ(場の外からは場の向こうまで、振れは場の幅だけ)。 */
    private double beamLen() {
        return outside ? outReach() : BEAM_LEN;
    }

    private double beamSwing() {
        return outside ? BEAM_SWING_OUT : BEAM_SWING;
    }

    /** 床崩しの模様の範囲(場の真ん中 c、向き yaw)。王のすぐ周り(KING_CLEAR)は崩さない(collapse で除く)。 */
    public static List<Area> quakeAreas(Vec3 c, Quake q, float yaw) {
        return switch (q) {
            case OUTER -> List.of(Area.ring(c, 12.5, FIELD_R));
            case HALF -> List.of(Area.fan(c, yaw, FIELD_R, 90));
            case CROSS -> List.of(Area.fan(c, yaw, FIELD_R, 22.5), Area.fan(c, yaw + 90, FIELD_R, 22.5), Area.fan(c, yaw + 180, FIELD_R, 22.5), Area.fan(c, yaw + 270, FIELD_R, 22.5));
            case RINGS -> List.of(Area.ring(c, KING_CLEAR, 10.5), Area.ring(c, 15.5, FIELD_R));
        };
    }

    /** 願いの灯(安全な円)の場所: 場の真ん中から SAFE_MIN〜SAFE_MAX、向きを等しく分ける。 */
    public static List<Area> safeSpots(Vec3 c, int n, double turn, double r01) {
        List<Area> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double a = turn + i * Math.PI * 2 / n, d = SAFE_MIN + (SAFE_MAX - SAFE_MIN) * ((r01 + i * 0.37) % 1.0);
            out.add(Area.circle(c.add(Math.cos(a) * d, 0, Math.sin(a) * d), SAFE_R));
        }
        return out;
    }

    public static boolean inSafe(List<Area> safe, Vec3 p) {
        for (Area a : safe) if (a.contains(p, 0.3)) return true;
        return false;
    }

    /** 今の願いの灯(試験用)。 */
    public List<Area> safe() {
        return safe;
    }

    // ---- 床崩し

    /** 範囲の床を崩す(深さ PIT_DEPTH の穴。底は燃える灰)。王のすぐ周りと、床でない所(壁・柱・玉座)は崩さない。崩した塊の数。 */
    public int collapse(List<Area> areas, int ticks) {
        return collapse(areas, ticks, false);
    }

    /** keep = 前に崩した所を戻さずに足す(綱引き)。 */
    public int collapse(List<Area> areas, int ticks, boolean keep) {
        if (!(level() instanceof ServerLevel sl) || areas.isEmpty()) return 0;
        if (!keep) restoreFloor();
        Vec3 c = home();
        int fy = (int) Math.floor(c.y) - 1;
        int r = (int) Math.ceil(FIELD_R) + 1;
        int n = 0;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                double px = Math.floor(c.x) + dx + 0.5, pz = Math.floor(c.z) + dz + 0.5;
                if (Math.hypot(px - getX(), pz - getZ()) < KING_CLEAR) continue;
                boolean in = false;
                for (Area a : areas) if (a.contains(px, pz)) in = true;
                if (!in) continue;
                BlockPos top = BlockPos.containing(px, fy, pz);
                BlockState above = sl.getBlockState(top.above());
                if (!(above.isAir() || above.is(BlockTags.WOOL_CARPETS) || above.is(Blocks.COAL_BLOCK) || above.is(Blocks.BONE_BLOCK))) continue;
                if (!sl.getBlockState(top).isSolid()) continue;
                if (!above.isAir()) {
                    collapsed.put(top.above(), above);
                    sl.setBlock(top.above(), Blocks.AIR.defaultBlockState(), 2);
                }
                for (int y = 0; y < PIT_DEPTH; y++) {
                    BlockPos p = top.below(y);
                    collapsed.put(p, sl.getBlockState(p));
                    sl.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    n++;
                }
                BlockPos bottom = top.below(PIT_DEPTH);
                collapsed.put(bottom, sl.getBlockState(bottom));
                sl.setBlock(bottom, Math.floorMod(dx + dz, 3) == 0 ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.SOUL_SOIL.defaultBlockState(), 2);
            }
        restoreAt = tickCount + ticks;
        return n;
    }

    /** 崩した床を元へ戻す(穴の中の相手は床の上へ押し上げる)。 */
    public void restoreFloor() {
        if (collapsed.isEmpty() || !(level() instanceof ServerLevel sl)) return;
        int top = Integer.MIN_VALUE;
        for (BlockPos p : collapsed.keySet()) top = Math.max(top, p.getY());
        for (Map.Entry<BlockPos, BlockState> e : collapsed.entrySet())
            if (sl.isLoaded(e.getKey())) sl.setBlock(e.getKey(), e.getValue(), 2);
        AABB box = new AABB(home().add(-FIELD_R - 2, -PIT_DEPTH - 2, -FIELD_R - 2), home().add(FIELD_R + 2, 0, FIELD_R + 2));
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, x -> x != this && x.getY() < home().y - 0.5))
            e.teleportTo(e.getX(), top + 1, e.getZ());
        collapsed.clear();
        pitTicks.clear();
        restoreAt = -1;
        Moves.fx(this, MobFx.Kind.DUST, home(), 10);
        Moves.sound(this, SoundEvents.ROOTED_DIRT_PLACE, 2F, 0.5F);
    }

    /** 崩れて穴になっている塊の数(試験用)。 */
    public int collapsedBlocks() {
        return collapsed.size();
    }

    /** 穴の中の相手: 少しの間の後、灰の底で焼かれて最寄りの床の上へ押し戻される。時間で床が戻る。 */
    private void tickPits() {
        if (collapsed.isEmpty()) return;
        if (restoreAt >= 0 && tickCount >= restoreAt) {
            restoreFloor();
            return;
        }
        if (tickCount % 20 == 0) {
            int i = 0, pick = getRandom().nextInt(Math.max(1, collapsed.size()));
            for (BlockPos p : collapsed.keySet())
                if (i++ == pick) Moves.fx(this, MobFx.Kind.FLAME, Vec3.atBottomCenterOf(p), 1.5, fire());
        }
        double floorY = home().y - 0.5;
        for (LivingEntity e : Moves.foes(this, home(), FIELD_R + 2)) {
            if (e.getY() >= floorY) continue;
            int t = pitTicks.merge(e.getUUID(), 1, Integer::sum);
            if (t == PIT_GRACE) {
                com.mmmo.combat.EnvHurt.own(e, damageSources().inFire(), e.getMaxHealth() * PIT_HURT);
                e.igniteForSeconds(BURN_SECONDS);
                Vec3 out = edgeOf(e.position());
                e.teleportTo(out.x, home().y + 0.5, out.z);
                e.setDeltaMovement(0, 0.3, 0);
                e.hurtMarked = true;
                Moves.fx(this, MobFx.Kind.FIRE_ERUPT, new Vec3(e.getX(), home().y, e.getZ()), 1.5, fire());
            }
            if (t >= PIT_GRACE + PIT_COOLDOWN) pitTicks.remove(e.getUUID());
        }
    }

    /** その場所から一番近い、崩れていない床(場の中)。 */
    private Vec3 edgeOf(Vec3 p) {
        int fy = (int) Math.floor(home().y) - 1;
        Vec3 best = home().add(flatDir(getYRot()).scale(KING_CLEAR + 1));
        double bd = Double.MAX_VALUE;
        for (int dx = -6; dx <= 6; dx++)
            for (int dz = -6; dz <= 6; dz++) {
                BlockPos b = BlockPos.containing(p.x + dx, fy, p.z + dz);
                if (collapsed.containsKey(b) || !level().getBlockState(b).isSolid() || !level().getBlockState(b.above()).isAir()) continue;
                double d = dx * dx + dz * dz;
                if (d < bd) {
                    bd = d;
                    best = Vec3.atBottomCenterOf(b.above());
                }
            }
        return best;
    }

    // ---- 降る残骸(第二形態から。技の合間の圧)

    private void tickDebris() {
        if ((phase() < 2 && !outside) || !isAlive() || incapacitated() || getTarget() == null || !(level() instanceof ServerLevel sl)) return;
        Move cur = moveGoal == null ? null : moveGoal.current();
        if (cur != null && (cur.id.equals("doom") || cur.id.equals("sink"))) return;
        if (tickCount < debrisAt) return;
        debrisAt = tickCount + (int) (DEBRIS_EVERY * (blue() ? BLUE_COOLDOWN : 1.0));
        int n = 0;
        for (LivingEntity e : Moves.foes(this, home(), DEBRIS_RANGE)) {
            if (n++ >= DEBRIS_COUNT) break;
            Area a = Area.circle(e.position(), DEBRIS_R);
            Telegraphs.show(this, a, DEBRIS_FALL);
            Moves.fx(this, MobFx.Kind.ROCKFALL, a.origin(), DEBRIS_FALL, DEBRIS_R, 0x4A403A, false);
            Scheduler.later(sl, DEBRIS_FALL, () -> {
                if (!isAlive()) return;
                for (LivingEntity f : Moves.foesIn(this, a)) {
                    f.hurt(damageSources().mobAttack(this), Moves.atk(this, 0.6F));
                    f.igniteForSeconds(BURN_SECONDS);
                }
                Moves.fx(this, MobFx.Kind.FIRE_ERUPT, a.origin(), DEBRIS_R, fire());
            });
        }
    }

    /** その相手が王の方を向いているか(王冠の閃光。背を向ければ防げる)。 */
    public boolean looksAtMe(LivingEntity e) {
        Vec3 to = position().add(0, getBbHeight() * 0.7, 0).subtract(e.getEyePosition()).normalize();
        return e.getLookAngle().dot(to) > FLASH_DOT;
    }

    /** 近くの手下(灰骨の衛兵・頁骨の書記・硬貨骨の猟犬)の数。 */
    public int minions() {
        return level().getEntitiesOfClass(MmmoMob.class, getBoundingBox().inflate(32),
                e -> e.isAlive() && (e instanceof AshBoneGuard || e instanceof PageScribe || e instanceof CoinBoneHound)).size();
    }

    /** 呼ぶ手下の並び(第一形態は衛兵 2、第二形態は衛兵・書記・猟犬、第三形態は書記と猟犬 2。依頼者の決定 2026-11-30: 書記と猟犬は王の戦い・ダンジョン・竜の所だけ)。 */
    public List<EntityType<? extends MmmoMob>> summonList() {
        if (blue()) return List.of(ModEntityTypes.PAGE_SCRIBE.get(), ModEntityTypes.COIN_BONE_HOUND.get(), ModEntityTypes.COIN_BONE_HOUND.get());
        if (phase() >= 2) return List.of(ModEntityTypes.ASH_BONE_GUARD.get(), ModEntityTypes.PAGE_SCRIBE.get(), ModEntityTypes.COIN_BONE_HOUND.get());
        return List.of(ModEntityTypes.ASH_BONE_GUARD.get(), ModEntityTypes.ASH_BONE_GUARD.get());
    }

    /** 手下を灰の山の周りに呼ぶ(近くに SUMMON_CAP 体まで)。呼んだ数。 */
    public int callMinions(List<EntityType<? extends MmmoMob>> kinds) {
        if (!(level() instanceof ServerLevel sl)) return 0;
        int made = 0;
        for (int i = 0; i < kinds.size() && minions() < SUMMON_CAP; i++) {
            MmmoMob g = kinds.get(i).create(sl);
            if (g == null) continue;
            Vec3 at = minionSpot(i);   // 場の中(場の外の間は王の側の縁の内、真ん中に出た後は灰の山の外。2026-12-08)
            g.moveTo(at.x, at.y, at.z, getYRot(), 0F);
            g.finalizeSpawn(sl, sl.getCurrentDifficultyAt(g.blockPosition()), MobSpawnType.EVENT, null);
            g.setMobLevel(Math.max(1, mobLevel() - 8));
            g.setTarget(getTarget());
            if (sl.addFreshEntity(g)) {
                made++;
                Moves.fx(g, MobFx.Kind.APPEAR, g.position(), 1.5, COLOR);
                Moves.fx(this, MobFx.Kind.GROUND_RUPTURE, g.position(), 0F, 2.0, ASH, false);
            }
        }
        return made;
    }

    /** 掴む: 相手を手の所に留め、GRAB_TICKS 後に叩き落とす。 */
    public void startGrab(LivingEntity e) {
        guideAll("grab", e.getUUID());
        grabbed = e.getUUID();
        grabEnd = tickCount + GRAB_TICKS;
        grabHp = getHealth();
        if (outside) {   // 場の外: 相手の下から手が突き出て持ち上げる(手を打てば放す)
            grabAt = onStage(e.position());
            hand(grabAt, GRAB_TICKS + HAND_STAY);
        }
    }

    public LivingEntity grabbed() {
        if (grabbed == null || !(level() instanceof ServerLevel sl)) return null;
        return sl.getEntity(grabbed) instanceof LivingEntity e && e.isAlive() ? e : null;
    }

    /** 掴みを解く(slam = true で叩き落とす)。 */
    public void releaseGrab(boolean slam) {
        LivingEntity e = grabbed();
        grabbed = null;
        if (e == null) return;
        if (slam) {
            e.hurt(damageSources().mobAttack(this), Moves.atk(this, 1.4F));
            e.setDeltaMovement(0, -1.2, 0);
            Vec3 at = new Vec3(e.getX(), getY(), e.getZ());
            Moves.fx(this, MobFx.Kind.SHOCKWAVE, at, 2.5, hitColor());
            Moves.fx(this, MobFx.Kind.GROUND_RUPTURE, at, 0F, 3.0, ASH, false);
            Moves.fx(this, MobFx.Kind.FIRE_BLAST, at, 0F, 1.6, fire(), false);
            Moves.sound(this, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.6F);
        } else {
            e.setDeltaMovement(0, 0.2, 0);
            Moves.fx(this, MobFx.Kind.BURST, e.position().add(0, 1, 0), 2.5, 0xFFFFFF);
            Moves.sound(this, SoundEvents.SKELETON_HURT, 2F, 0.7F);
            Moves.sound(this, SoundEvents.ANVIL_BREAK, 1F, 0.8F);
        }
        e.hurtMarked = true;
    }

    @Override
    public void aiStep() {
        // 灰に埋まっていて動けない(向きだけ変える)
        pin();
        super.aiStep();
        pin();
        if (level().isClientSide) return;
        if (home == null) home = position();
        if (outside && tickCount % 20 == 0 && getTarget() != null) guideAll("start");   // 後から来た人にも
        if (isAlive() && !blue() && !outside && getHealth() < getMaxHealth() * BLUE_HP) enterBlue();   // 場の外の間は青くならない(真ん中に出てから)
        tickDoomBreak();
        tickGrab();
        tickFissures();
        tickPits();
        tickDebris();
        if (coverRestore) restoreCover();
        tickTornadoes();
    }

    /** 終焉の溜めの間に、炉へ DOOM_BREAK の傷を入れると止まり、王は長く崩れる。 */
    private void tickDoomBreak() {
        Move cur = moveGoal == null ? null : moveGoal.current();
        if (cur == null || !cur.id.equals("doom") || moveGoal.elapsed() >= windup(cur)) return;
        if (doomHp - getHealth() < getMaxHealth() * DOOM_BREAK) return;
        safe.clear();
        Telegraphs.clear(this);
        Moves.fx(this, MobFx.Kind.FIRE_BLAST, chestPos(), 0F, 3.0, fire(), false);
        Moves.fx(this, MobFx.Kind.BELL_TOLL, position(), 0F, 18.0, 0xFFFFFF, false);
        Moves.sound(this, SoundEvents.GLASS_BREAK, 2F, 0.5F);
        breakStance(getLastHurtByMob());
    }

    /** 終焉が止められて崩れているか(試験用)。 */
    public boolean doomStopped() {
        return isBroken();
    }

    private void pin() {
        Vec3 v = getDeltaMovement();
        setDeltaMovement(0, Math.min(0, v.y), 0);
    }

    private void tickGrab() {
        if (grabbed == null) return;
        LivingEntity e = grabbed();
        if (e == null || !isAlive()) {
            grabbed = null;
            return;
        }
        if (grabHp - getHealth() >= getMaxHealth() * GRAB_BREAK || incapacitated()) {
            releaseGrab(false);
            return;
        }
        if (tickCount >= grabEnd) {
            releaseGrab(true);
            return;
        }
        Vec3 h = handPos();
        e.teleportTo(h.x, h.y, h.z);
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = true;
        if ((grabEnd - tickCount) % GRAB_EVERY == 0) {
            e.hurt(damageSources().mobAttack(this), Moves.atk(this, 0.2F));
            Moves.fx(this, MobFx.Kind.FLAME, h, 1.0, fire());
        }
    }

    private void tickFissures() {
        if (fissures.isEmpty()) return;
        fissures.removeIf(o -> tickCount > (int) o[1]);
        for (Object[] o : fissures) {
            Area a = (Area) o[0];
            if (tickCount % FISSURE_EVERY != 0) continue;
            for (LivingEntity e : Moves.foesIn(this, a)) {
                e.hurt(damageSources().mobAttack(this), Moves.atk(this, 0.25F));
                e.igniteForSeconds(BURN_SECONDS);
            }
            Moves.fx(this, MobFx.Kind.FLAME, a.origin(), FISSURE_LEN * 0.5, hitColor());
        }
    }

    /** 残る地のひびの火の数(試験用)。 */
    public int fissures() {
        return fissures.size();
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void knockback(double strength, double x, double z) {
    }

    @Override
    public void die(DamageSource source) {
        releaseGrab(false);
        restoreFloor();
        restoreCover();
        super.die(source);
        if (level() instanceof ServerLevel sl && !summoned()) requiem(sl);
    }

    /** 王の最期の演出(REQUIEM_TICKS)と、終わりの語りの行の数(出る時は ui/AshEndingTimeline.LINES。画面の演出と揃える)。 */
    public static final int REQUIEM_TICKS = 220, END_LINES = 5;

    /**
     * 王が倒れた時(依頼者の指示 2026-11-30「報酬は私の判断」): 王の最期の演出・終わりの語り・画面の題名「灰都に静寂が戻った / 終章 完」、
     * 近く(ThroneSeal.CREDIT_R)に居た人へ記念品「灰の王冠」(初めての時だけ)。称号「灰都を鎮めし者」は ThroneSeal の数えで付く。カードは AltarBoss が落とす。
     */
    private void requiem(ServerLevel sl) {
        Moves.fx(this, MobFx.Kind.KING_REQUIEM, position(), (float) REQUIEM_TICKS, 24.0, GOLD, false);
        Moves.sound(this, SoundEvents.BEACON_DEACTIVATE, 2F, 0.5F);
        crumbleMinions(sl);
        reward(sl, sl.players());
    }

    /** レベル差の報酬の減りを掛けない(王は Lv70 の表示でレベルの上限 60 を超える。依頼者の決定 2026-12-01「王だけ減りを外す」)。 */
    @Override
    public double levelFactor(int playerLevel) {
        return 1.0;
    }

    /** 王が倒れると、近くの手下も灰になって崩れる(終わりの演出の間に襲われないように。2026-11-30)。 */
    public void crumbleMinions(ServerLevel sl) {
        for (MmmoMob m : level().getEntitiesOfClass(MmmoMob.class, getBoundingBox().inflate(48),
                e -> e.isAlive() && (e instanceof AshBoneGuard || e instanceof PageScribe || e instanceof CoinBoneHound))) {
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.WHITE_ASH, m.getX(), m.getY() + m.getBbHeight() * 0.5, m.getZ(), 40,
                    m.getBbWidth() * 0.5, m.getBbHeight() * 0.4, m.getBbWidth() * 0.5, 0.02);
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, m.getX(), m.getY() + 0.5, m.getZ(), 8, 0.4, 0.4, 0.4, 0.01);
            m.discard();
        }
    }

    /**
     * 近く(ThroneSeal.CREDIT_R)の人へ記念品と、終わりの演出(画面: AshEndingPayload。カメラが遠ざかって世界を一望し、題名で終わる)。
     * 語りはチャットにも残す(画面の語りと同じ時)。テストからも呼ぶ。
     */
    public void reward(ServerLevel sl, List<? extends net.minecraft.server.level.ServerPlayer> players) {
        List<UUID> who = new ArrayList<>();
        for (net.minecraft.server.level.ServerPlayer p : players)
            if (!p.isSpectator() && p.distanceTo(this) <= com.mmmo.world.ThroneSeal.CREDIT_R) {
                who.add(p.getUUID());
                com.mmmo.trophy.Trophies.award(p, com.mmmo.trophy.Trophies.ASH_KING);
            }
        var server = sl.getServer();
        var cue = new com.mmmo.world.AshEndingPayload(getX(), getY(), getZ(), yBodyRot);
        for (UUID id : who) {
            var p = server.getPlayerList().getPlayer(id);
            if (p != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, cue);
        }
        for (int i = 1; i <= END_LINES; i++) {
            String key = "mmmo.ash_king.end" + i;
            Scheduler.later(sl, com.mmmo.ui.AshEndingTimeline.LINES[i - 1], () -> {
                for (UUID id : who) {
                    var p = server.getPlayerList().getPlayer(id);
                    if (p != null) p.sendSystemMessage(net.minecraft.network.chat.Component.translatable(key).withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC));
                }
            });
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        restoreFloor();
        restoreCover();
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Blue", blue());
        tag.putBoolean("Outside", outside);
        if (stage != null) {
            tag.putDouble("StageX", stage.x);
            tag.putDouble("StageY", stage.y);
            tag.putDouble("StageZ", stage.z);
        }
        if (home != null) {
            tag.putDouble("HomeX", home.x);
            tag.putDouble("HomeY", home.y);
            tag.putDouble("HomeZ", home.z);
        }
        // 崩した床(読み込み時に戻す。戻す前に落ちた時のため)
        ListTag list = new ListTag();
        for (Map.Entry<BlockPos, BlockState> e : collapsed.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putLong("P", e.getKey().asLong());
            t.put("S", NbtUtils.writeBlockState(e.getValue()));
            list.add(t);
        }
        tag.put("Collapsed", list);
        ListTag cl = new ListTag();   // 置いた遮るもの(読み込み時に戻す)
        for (Map.Entry<BlockPos, BlockState> e : placed.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putLong("P", e.getKey().asLong());
            t.put("S", NbtUtils.writeBlockState(e.getValue()));
            cl.add(t);
        }
        tag.put("Cover", cl);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.getBoolean("Blue")) {
            entityData.set(BLUE, true);
            bossEvent.setColor(BossEvent.BossBarColor.BLUE);
        }
        if (tag.contains("HomeX")) home = new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ"));
        if (tag.contains("StageX")) stage = new Vec3(tag.getDouble("StageX"), tag.getDouble("StageY"), tag.getDouble("StageZ"));
        setOutside(tag.getBoolean("Outside"));
        collapsed.clear();
        for (Tag t0 : tag.getList("Collapsed", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) t0;
            collapsed.put(BlockPos.of(t.getLong("P")), NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK), t.getCompound("S")));
        }
        if (!collapsed.isEmpty()) restoreAt = 0;   // 次の tick で戻す
        placed.clear();
        for (Tag t0 : tag.getList("Cover", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) t0;
            placed.put(BlockPos.of(t.getLong("P")), NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK), t.getCompound("S")));
        }
        coverRestore = !placed.isEmpty();
    }
}
