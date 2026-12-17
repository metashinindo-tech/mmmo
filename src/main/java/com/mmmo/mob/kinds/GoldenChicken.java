package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 金の鶏(全地域でまれに出る。依頼者の指示 2026-12-07)。羽が金属の金に変わった鶏。経験値の宝。
 * 打たれると導火が始まり、FUSE tick(3 秒)で爆ぜる。それまでに倒せば経験値が大量(KILL_EXP)、爆ぜても打った人へ少し(BURST_EXP)。
 * 爆発は周りを打つ(地形は壊さない)。導火の間は赤い輪が内側から埋まり、震えと音が速くなる(予兆)。
 * 攻略の答え: 打ち始める前に近づいて、強い技を溜めておく。3 秒で削り切れる手数を一気に入れる。削り切れないと思ったら離れる。
 * 体力は「基準の火力で BURST_TTK 秒」(MobDefs の hp_scale = BURST_TTK ÷ 雑魚の ttk)。怯まない(導火の動きが止まらない)。
 * 見た目の予告: 背の導火線の火花と、胴の割れ目から漏れる光(爆ぜそうな体)。
 */
public class GoldenChicken extends MmmoMob {

    public static final String ID = "golden_chicken";
    /** 導火の長さ(tick)。tools/gen_mobs.py の MOVES['golden_chicken']['burst'] の溜めと同じ値。 */
    public static final int FUSE = 60;
    /** 経験値の倍率(その場のレベルの雑魚 1 体の何体分か)。倒す = 50 体分、爆ぜる = 20 体分。// 25・5 → 50・20(依頼者の指示 2026-12-07) */
    public static final double KILL_EXP = 50.0, BURST_EXP = 20.0;
    /** 基準の火力で削り切れる秒数(MobDefs の hp_scale の元)。導火 3 秒で倒すには基準の 3 倍以上の火力が要る。// 2.4 → 10(依頼者の指示 2026-12-07) */
    public static final double BURST_TTK = 10.0;
    /** 爆発の半径(ブロック)・威力(雑魚の 1 撃の倍率)・吹き飛ばし。 */
    public static final double BURST_R = 3.5, BURST_KNOCK = 1.2, BURST_UP = 0.5;
    public static final float BURST_ATK = 2.5F;
    /** プレイヤーから逃げ始める距離(ブロック)と、歩き・走りの速さの倍率。 */
    public static final float FLEE_DIST = 10F;
    public static final double FLEE_WALK = 1.2, FLEE_RUN = 1.6;
    /** 出現表の群れ 1 つを金の鶏に差し替える確率と、1 つの狩場に居てよい数(world/Spawner)。 */
    public static final float SPAWN_CHANCE = 0.02F;
    public static final int ZONE_MAX = 1;
    public static final int GOLD_COLOR = 0xFFD050, FUSE_COLOR = 0xFF6030;

    private Move burst;
    /** 導火の残り(tick。-1 = 点いていない)。保存しない(読み込み直すと消える)。 */
    private int fuse = -1;
    /** 導火を点けた人(爆ぜた時の経験値の受け取り手)。 */
    @Nullable
    private ServerPlayer igniter;
    private boolean burstDone;

    public GoldenChicken(EntityType<? extends GoldenChicken> type, Level level) {
        super(type, level);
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
        return GOLD_COLOR;
    }

    @Override
    public double preferredMin() {
        return FLEE_DIST;
    }

    @Override
    public double preferredMax() {
        return FLEE_DIST + 4;
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, new AvoidEntityGoal<>(this, Player.class, FLEE_DIST, FLEE_WALK, FLEE_RUN, e -> e instanceof Player p && !p.isCreative() && !p.isSpectator()));
    }

    /** 爆発の技(自分からは選ばない。導火が尽きた時に当たりの段階・崩しの量を借りるだけ)。 */
    @Override
    protected List<Move> buildMoves() {
        burst = Move.of("burst").when((m, t) -> false).unparryable().grade(HitGrade.HEAVY);
        return List.of(burst);
    }

    @Override
    protected double expScale() {
        return burstDone ? BURST_EXP : KILL_EXP;
    }

    /** 導火の残り(tick。-1 = 点いていない)。 */
    public int fuse() {
        return fuse;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean ok = super.hurt(source, amount);
        if (ok && !level().isClientSide && isAlive() && fuse < 0) ignite(source.getEntity());
        return ok;
    }

    private void ignite(@Nullable Entity by) {
        fuse = FUSE;
        if (by instanceof ServerPlayer p) igniter = p;
        playAction("burst");
        Moves.sound(this, SoundEvents.CREEPER_PRIMED, 1.0F, 1.4F);
        Moves.sound(this, SoundEvents.CHICKEN_HURT, 1.0F, 0.7F);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || fuse < 0 || !isAlive()) return;
        fuse--;
        float progress = 1F - fuse / (float) FUSE;
        if (fuse % 4 == 0) Moves.markerTrack(this, position(), BURST_R, FUSE, FUSE - fuse);   // 鶏は逃げ回るので追う印(赤いエリアが導火の 3 秒で埋まる)
        int beat = Math.max(3, Math.round(10 - 7 * progress));                // 刻みは導火が進むほど速く
        if (fuse % beat == 0) {
            Moves.sound(this, SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F, 1.0F + progress);
            Moves.fx(this, MobFx.Kind.GATHER, position().add(0, 0.5, 0), 0.6 + 0.6 * progress, progress < 0.7F ? GOLD_COLOR : FUSE_COLOR);
        }
        if (fuse <= 0) explode();
    }

    /** 爆ぜる: 周りを打ち、打った人(と近くの仲間)へ少しの経験値を渡して消える。 */
    private void explode() {
        fuse = -1;
        burstDone = true;
        Vec3 c = position().add(0, 0.4, 0);
        Moves.quake(this, burst, c, BURST_R, Moves.atk(this, BURST_ATK), BURST_KNOCK, BURST_UP, null, 0);
        Moves.fx(this, MobFx.Kind.BURST, c, BURST_R * 0.6, GOLD_COLOR);
        Moves.sound(this, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 1.2F);
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0, 0, 0, 0);
            sl.sendParticles(ParticleTypes.WAX_OFF, c.x, c.y + 0.3, c.z, 40, 1.0, 0.6, 1.0, 0.2);
        }
        ServerPlayer p = igniter;
        igniter = null;
        if (p != null && !p.isRemoved() && p.level() == level() && !summoned()) rewardParty(p);
        discard();
    }
}
