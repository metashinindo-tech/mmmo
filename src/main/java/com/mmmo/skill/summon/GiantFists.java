package com.mmmo.skill.summon;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModSounds;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 巨き拳(召喚士の専用スキル summon_fists。依頼者の指示 2026-11-26「自分の両隣に巨大な拳として召喚されて、通常攻撃がこれに置き換わる」)。
 * <ul>
 *   <li>使うと両隣に拳が 2 つ出る(LIFE。待ちはスキルの cooldown)。出ている間の左クリックは拳の攻撃(武器の通常攻撃・弓の溜め射ちは出ない)</li>
 *   <li>連撃(依頼者の決定「案のとおり」): 右の突き → 左の突き → 両方で周りを薙ぎ払う → 両方を振り上げて叩きつける(範囲)。
 *       走りながら = 前の敵へ両方で飛びかかる(敵に渦の印)。間が空くと 1 撃目へ戻る</li>
 *   <li>足した攻撃(依頼者の決定 2026-11-27「推奨の割り当て」): 左長押し = 連打(左右交互の短い突きを続ける)、
 *       連撃の 3 段目 = アッパー(突き・突き・アッパー・薙ぎ払い・叩きつけ。浮かせる)、走りながら = 挟み打ち(両方で前を打ち合わせる。
 *       狙った敵が CLAP_NEAR より遠ければ今まで通り飛びかかり)、かがみながら = 掴み投げ(右の拳が前の敵を掴んで持ち上げ、地面へ叩きつける。
 *       ボスと大きな敵は掴めず叩くだけ)</li>
 *   <li>攻撃するたびにマナ(依頼者の決定: 突き 4・薙ぎ払い 6・叩きつけ 10・飛びかかり 8。足した物は私の判断: 連打 2・アッパー 6・挟み打ち 7・掴み投げ 10)。足りなければ出ない</li>
 *   <li>傷 = 攻撃力 × 倍率(突き 0.9・薙ぎ払い 1.4・叩きつけ 2.2・飛びかかり 1.6。私の判断)。通常攻撃として数える(Crit.isOurAttack・GearIds.isNormal)</li>
 * </ul>
 * 状態はメモリだけ。倒れる・抜ける・次元を移る・召喚士でなくなるとしまう。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class GiantFists {

    /** スキルの spell(Summons.EFFECT の中で分ける)。 */
    public static final String SPELL = "fists";
    /** 出ている長さ(20 秒。依頼者の決定)。 */
    public static final int LIFE = 20 * 20;
    /** 次の攻撃を受け付ける間(tick。動きの終わりより少し早く繋げる)。 */
    public static final int JAB_BUSY = 7, SWEEP_BUSY = 13, SLAM_BUSY = 21, LUNGE_BUSY = 15, RAPID_BUSY = 3, UPPER_BUSY = 11, CLAP_BUSY = 13, GRAB_BUSY = 28;
    /** 連撃の段の数(突き・突き・アッパー・薙ぎ払い・叩きつけ)。 */
    public static final int COMBO_STEPS = 5;
    /** 動きの終わりからこれだけ空くと 1 撃目へ戻る。 */
    public static final int COMBO_RESET = 20;
    /** 傷の倍率(攻撃力 ×)。 */
    public static final double JAB_SCALE = 0.9, SWEEP_SCALE = 1.4, SLAM_SCALE = 2.2, LUNGE_SCALE = 1.6, RAPID_SCALE = 0.45, UPPER_SCALE = 1.3, CLAP_SCALE = 1.6, GRAB_SCALE = 2.4;
    /** 1 回のマナ(依頼者の決定)。 */
    public static final float JAB_MANA = 4F, SWEEP_MANA = 6F, SLAM_MANA = 10F, LUNGE_MANA = 8F, RAPID_MANA = 2F, UPPER_MANA = 6F, CLAP_MANA = 7F, GRAB_MANA = 10F;
    /** 当たりの半径・飛びかかる先を探す遠さ。 */
    public static final double JAB_RADIUS = 1.6, SWEEP_RADIUS = 3.4, SLAM_RADIUS = 3.5, LUNGE_RADIUS = 2.0, LUNGE_RANGE = 12.0,
            RAPID_RADIUS = 1.4, UPPER_RADIUS = 1.9, CLAP_RADIUS = 1.9, GRAB_RADIUS = 1.6, GRAB_SLAM_RADIUS = 2.6;
    /** 走りながらの左で、狙った敵がこれより遠ければ飛びかかり、近いか居なければ挟み打ち。掴み投げで掴みに行く遠さ。 */
    public static final double CLAP_NEAR = 4.0, GRAB_RANGE = 6.0;
    /** アッパーで浮かせる速さ(上へ)。掴める大きさ(高さ・幅の上限)。 */
    public static final double UPPER_LIFT = 0.85, GRAB_MAX_HEIGHT = 2.6, GRAB_MAX_WIDTH = 1.8;
    /** 色(桃色と紫黒)。 */
    public static final int PINK = 0xE89ED2, DARK = 0x22142A, CRACK = 0x6A2E7A;

    /** 地面の高さ(当たりの中心から下へ 4 ブロックまで)。 */
    private static double groundY(ServerLevel level, Vec3 c) {
        net.minecraft.core.BlockPos.MutableBlockPos m = net.minecraft.core.BlockPos.containing(c).mutable();
        for (int i = 0; i < 5; i++, m.move(0, -1, 0))
            if (!level.getBlockState(m).getCollisionShape(level, m).isEmpty()) return m.getY() + 1.0;
        return c.y;
    }

    private static final class State {
        final UUID[] fists = new UUID[2];
        long until, busyUntil;
        int combo;
        boolean buffered;
        /** 狙う向き(最後の合図の。度)。 */
        float aimYaw;
        /** 覚えておいた次の攻撃が連打か。連打で次に打つ拳。 */
        boolean bufferedRapid;
        int rapidSlot = 1;
        /** 掴んでいる相手(掴み投げ)・掴みに行っている相手(掴むまで追う)。 */
        @Nullable UUID grabbed, reaching;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private GiantFists() {}

    /** 拳が出ているか(サーバー)。 */
    public static boolean active(Player p) {
        if (p instanceof ServerPlayer sp) return STATES.containsKey(sp.getUUID()) && fist(sp, 0) != null;
        return owned(p);
    }

    /** 持ち主の拳が近くに居るか(両側。クライアントで左クリックを置き換えるかを決める)。 */
    public static boolean owned(Player p) {
        return !p.level().getEntitiesOfClass(GiantFist.class, p.getBoundingBox().inflate(16), f -> f.ownerId() == p.getId() && f.isAlive()).isEmpty();
    }

    @Nullable
    public static GiantFist fist(ServerPlayer p, int slot) {
        State s = STATES.get(p.getUUID());
        if (s == null || s.fists[slot] == null) return null;
        return p.serverLevel().getEntity(s.fists[slot]) instanceof GiantFist f && f.isAlive() ? f : null;
    }

    /** 今の連撃の段(0〜3。テスト用)。 */
    public static int combo(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s == null ? 0 : s.combo;
    }

    /** 拳を出す(出ていれば出し直す)。 */
    public static int summon(ServerPlayer p) {
        clear(p);
        ServerLevel level = p.serverLevel();
        State s = new State();
        s.until = level.getGameTime() + LIFE;
        for (int slot = 0; slot < 2; slot++) {
            GiantFist f = ModEntityTypes.GIANT_FIST.get().create(level);
            if (f == null) continue;
            f.setup(p, slot);
            level.addFreshEntity(f);
            s.fists[slot] = f.getUUID();
            // 地面から黒い煙と桃色の粒が立ちのぼって現れる
            com.mmmo.mob.fx.MobFx.play(level, com.mmmo.mob.fx.MobFx.Kind.APPEAR, f.position().add(0, -0.4, 0), 1.2, DARK);
            level.sendParticles(new DustParticleOptions(Vec3.fromRGB24(PINK).toVector3f(), 1.6F), f.getX(), f.getY(), f.getZ(), 18, 0.4, 0.4, 0.4, 0);
        }
        STATES.put(p.getUUID(), s);
        level.playSound(null, p.blockPosition(), ModSounds.FIST_SLAM.get(), SoundSource.PLAYERS, 0.8F, 0.7F);
        level.playSound(null, p.blockPosition(), ModSounds.FIST_RUSH.get(), SoundSource.PLAYERS, 0.6F, 0.8F);
        return 1;
    }

    /** しまう。 */
    public static void clear(ServerPlayer p) {
        State s = STATES.remove(p.getUUID());
        if (s == null) return;
        for (ServerLevel level : p.server.getAllLevels())
            for (UUID id : s.fists)
                if (id != null && level.getEntity(id) instanceof GiantFist f) {
                    level.sendParticles(ParticleTypes.POOF, f.getX(), f.getY(), f.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
                    f.discard();
                }
    }

    /**
     * 左クリック(FistAttackPayload)。拳が出ていなければ false。動きの途中なら次の 1 回を覚えておく。
     */
    public static boolean attack(ServerPlayer p) {
        return attack(p, p.getYRot());
    }

    /** yaw = 狙う向き(度。FistAttackPayload)。体の向きは変えず、拳だけがこの向きへ打つ。 */
    public static boolean attack(ServerPlayer p, float yaw) {
        return attack(p, yaw, false);
    }

    /** rapid = 左長押しの連打(FistAttackPayload の rapid)。 */
    public static boolean attack(ServerPlayer p, float yaw, boolean rapid) {
        State s = STATES.get(p.getUUID());
        if (s == null || !p.isAlive() || p.isSpectator()) return false;
        s.aimYaw = Float.isFinite(yaw) ? yaw : p.getYRot();
        long now = p.serverLevel().getGameTime();
        if (now < s.busyUntil) {
            s.buffered = true;
            s.bufferedRapid = rapid;
            return true;
        }
        s.bufferedRapid = rapid;
        start(p, s, now);
        return true;
    }

    private static void start(ServerPlayer p, State s, long now) {
        s.buffered = false;
        boolean rapid = s.bufferedRapid;
        s.bufferedRapid = false;
        GiantFist left = fist(p, 0), right = fist(p, 1);
        if (left == null || right == null) return;
        if (now > s.busyUntil + COMBO_RESET) s.combo = 0;
        float yaw = s.aimYaw;
        LivingEntity target = null;
        FistPose.Move move;
        if (rapid) {
            move = FistPose.Move.RAPID;
        } else if (p.isSprinting()) {
            target = aimed(p, yaw);
            boolean far = target != null && target.position().subtract(p.position()).horizontalDistance() > CLAP_NEAR;
            move = far ? FistPose.Move.LUNGE : FistPose.Move.CLAP;
            if (!far) target = null;
        } else if (p.isShiftKeyDown()) {
            target = aimed(p, yaw);
            if (target != null && target.position().subtract(p.position()).horizontalDistance() > GRAB_RANGE) target = null;
            move = FistPose.Move.GRAB;
        } else {
            move = switch (s.combo) {
                case 0, 1 -> FistPose.Move.JAB;
                case 2 -> FistPose.Move.UPPER;
                case 3 -> FistPose.Move.SWEEP;
                default -> FistPose.Move.SLAM;
            };
        }
        if (!pay(p, mana(move))) {
            p.displayClientMessage(Component.translatable("mmmo.skill.fail.no_mana"), true);
            s.busyUntil = now + JAB_BUSY;
            return;
        }
        Vec3 aim = target != null ? target.position().add(0, target.getBbHeight() * 0.5, 0) : null;
        if (move == FistPose.Move.GRAB && aim == null)   // 前に敵が居なければ前の空を掴む
            aim = p.position().add(FistPose.toWorld(new Vec3(0, 1, 3), yaw));
        switch (move) {
            case JAB -> (s.combo == 0 ? right : left).play(move, now, null, yaw);
            case RAPID -> {
                (s.rapidSlot == 1 ? right : left).play(move, now, null, yaw);
                s.rapidSlot = 1 - s.rapidSlot;
            }
            case UPPER, GRAB -> right.play(move, now, aim, yaw);
            default -> {
                left.play(move, now, aim, yaw);
                right.play(move, now, aim, yaw);
            }
        }
        s.reaching = move == FistPose.Move.GRAB && target != null ? target.getUUID() : null;
        if (move == FistPose.Move.JAB || move == FistPose.Move.UPPER || move == FistPose.Move.SWEEP || move == FistPose.Move.SLAM)
            s.combo = (s.combo + 1) % COMBO_STEPS;
        s.busyUntil = now + busy(move);
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        ServerLevel level = p.serverLevel();
        switch (move) {
            // 振りの唸り(手本の動画の飛ぶ音。tools/gen_fist_sounds.py)
            case SWEEP -> level.playSound(null, p.blockPosition(), ModSounds.FIST_RUSH.get(), SoundSource.PLAYERS, 0.8F, 1.15F);
            case SLAM -> level.playSound(null, p.blockPosition(), ModSounds.FIST_RUSH.get(), SoundSource.PLAYERS, 0.7F, 0.85F);
            case LUNGE -> {
                spiral(level, target);
                level.playSound(null, p.blockPosition(), ModSounds.FIST_RUSH.get(), SoundSource.PLAYERS, 1.0F, 0.9F);
            }
            case CLAP -> level.playSound(null, p.blockPosition(), ModSounds.FIST_RUSH.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
            case UPPER -> level.playSound(null, p.blockPosition(), ModSounds.FIST_RUSH.get(), SoundSource.PLAYERS, 0.7F, 1.3F);
            case GRAB -> {
                if (target != null) spiral(level, target);
                level.playSound(null, p.blockPosition(), ModSounds.FIST_RUSH.get(), SoundSource.PLAYERS, 0.8F, 0.95F);
            }
            case RAPID -> level.playSound(null, p.blockPosition(), ModSounds.FIST_RUSH.get(), SoundSource.PLAYERS, 0.35F, 1.7F + p.getRandom().nextFloat() * 0.2F);
            default -> level.playSound(null, p.blockPosition(), ModSounds.FIST_RUSH.get(), SoundSource.PLAYERS, 0.5F, 1.5F);
        }
    }

    /** 狙う向き(yaw)の前の敵(LUNGE_RANGE の内、向きから AIM_CONE 度の内で、向きのずれと遠さの少ない物)。 */
    @Nullable
    static LivingEntity aimed(ServerPlayer p, float yaw) {
        Vec3 fwd = FistPose.toWorld(new Vec3(0, 0, 1), yaw);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity v : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(LUNGE_RANGE), Summons::foe)) {
            Vec3 to = v.position().subtract(p.position()).multiply(1, 0, 1);
            double d = to.length();
            if (d < 0.5 || d > LUNGE_RANGE) continue;
            double angle = Math.toDegrees(Math.acos(Mth.clamp(to.normalize().dot(fwd), -1, 1)));
            if (angle > AIM_CONE || !p.hasLineOfSight(v)) continue;
            double score = angle + d * 2;
            if (score < bestScore) {
                bestScore = score;
                best = v;
            }
        }
        return best;
    }

    /** 飛びかかる先を探す向きの幅(度)。 */
    public static final double AIM_CONE = 35;

    public static float mana(FistPose.Move move) {
        return switch (move) {
            case RAPID -> RAPID_MANA;
            case UPPER -> UPPER_MANA;
            case CLAP -> CLAP_MANA;
            case GRAB -> GRAB_MANA;
            case SWEEP -> SWEEP_MANA;
            case SLAM -> SLAM_MANA;
            case LUNGE -> LUNGE_MANA;
            default -> JAB_MANA;
        };
    }

    public static double scale(FistPose.Move move) {
        return switch (move) {
            case RAPID -> RAPID_SCALE;
            case UPPER -> UPPER_SCALE;
            case CLAP -> CLAP_SCALE;
            case GRAB -> GRAB_SCALE;
            case SWEEP -> SWEEP_SCALE;
            case SLAM -> SLAM_SCALE;
            case LUNGE -> LUNGE_SCALE;
            default -> JAB_SCALE;
        };
    }

    private static int busy(FistPose.Move move) {
        return switch (move) {
            case RAPID -> RAPID_BUSY;
            case UPPER -> UPPER_BUSY;
            case CLAP -> CLAP_BUSY;
            case GRAB -> GRAB_BUSY;
            case SWEEP -> SWEEP_BUSY;
            case SLAM -> SLAM_BUSY;
            case LUNGE -> LUNGE_BUSY;
            default -> JAB_BUSY;
        };
    }

    private static double radius(FistPose.Move move) {
        return switch (move) {
            case RAPID -> RAPID_RADIUS;
            case UPPER -> UPPER_RADIUS;
            case CLAP -> CLAP_RADIUS;
            case GRAB -> GRAB_RADIUS;
            case SWEEP -> SWEEP_RADIUS;
            case SLAM -> SLAM_RADIUS;
            case LUNGE -> LUNGE_RADIUS;
            default -> JAB_RADIUS;
        };
    }

    /** マナを払う(創造モードは払わない)。 */
    private static boolean pay(ServerPlayer p, float cost) {
        if (p.getAbilities().instabuild) return true;
        io.redspace.ironsspellbooks.api.magic.MagicData magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        if (magic.getMana() < cost) return false;
        magic.setMana(magic.getMana() - cost);
        if (p.connection != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new io.redspace.ironsspellbooks.network.SyncManaPacket(magic));
        return true;
    }

    /** 飛びかかる敵に渦の印(手本の動画: 灰色と桃色の 2 本の腕の渦。体の真ん中の高さ)。 */
    private static void spiral(ServerLevel level, LivingEntity t) {
        DustParticleOptions pink = new DustParticleOptions(Vec3.fromRGB24(PINK).toVector3f(), 1.0F);
        DustParticleOptions grey = new DustParticleOptions(Vec3.fromRGB24(0x6A6470).toVector3f(), 1.2F);
        double y = t.getY() + t.getBbHeight() * 0.5;
        for (int arm = 0; arm < 2; arm++)
            for (int i = 0; i < 30; i++) {
                double a = i * 0.36 + arm * Math.PI, r = 0.12 + i * 0.034;
                level.sendParticles(arm == 0 ? pink : grey, t.getX() + Math.cos(a) * r, y, t.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
            }
    }

    /** 動きの当たりの時刻に、当たりの中で敵を打つ。打った数を返す。 */
    static int strike(ServerPlayer p, GiantFist f, FistPose.Move move) {
        ServerLevel level = p.serverLevel();
        float yaw = f.baseYaw(p, 1F);
        Vec3 aim = move == FistPose.Move.LUNGE || move == FistPose.Move.GRAB ? FistPose.toLocal(f.target().subtract(p.position()), yaw) : null;
        Vec3 center = p.position().add(FistPose.toWorld(FistPose.hitCenter(move, f.slot(), aim), yaw));
        double r = radius(move);
        float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * scale(move));
        HitGrade grade = move == FistPose.Move.JAB || move == FistPose.Move.RAPID ? HitGrade.LIGHT : HitGrade.HEAVY;
        if (move == FistPose.Move.GRAB) return grab(p, f, center);
        int n = 0;
        Set<LivingEntity> seen = new HashSet<>();
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r + 1), Summons::foe)) {
            if (!seen.add(v) || v.position().add(0, v.getBbHeight() * 0.5, 0).distanceTo(center) > r + v.getBbWidth() * 0.5) continue;
            HitFeel.play(level, f, v, HitFeel.hitPos(f, v), grade, PINK);
            v.invulnerableTime = 0;
            if (!v.hurt(level.damageSources().source(DamageTypes.PLAYER_ATTACK, f, p), dmg)) continue;
            n++;
            if (move == FistPose.Move.UPPER) {
                // アッパー: 真上へ浮かせる(ボスは浮かない)
                if (grabbable(v)) v.setDeltaMovement(v.getDeltaMovement().x * 0.3, UPPER_LIFT, v.getDeltaMovement().z * 0.3);
                v.hurtMarked = true;
                continue;
            }
            Vec3 push = v.position().subtract(move == FistPose.Move.SLAM ? center : p.position()).multiply(1, 0, 1);
            if (move == FistPose.Move.CLAP) continue;   // 挟み打ち: 両側から打つので押さない
            if (push.lengthSqr() > 1.0E-4) v.push(push.normalize().x * 0.45, move == FistPose.Move.SLAM ? 0.35 : 0.12, push.normalize().z * 0.45);
        }
        net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.containing(center);
        if (move == FistPose.Move.SLAM || move == FistPose.Move.LUNGE) {
            // 地面が割れる(手本の動画: 紫に光るひびが広がり、白い土煙が立つ)
            Vec3 ground = new Vec3(center.x, groundY(level, center), center.z);
            com.mmmo.mob.fx.MobFx.play(level, com.mmmo.mob.fx.MobFx.Kind.SHOCKWAVE, ground, move == FistPose.Move.SLAM ? SLAM_RADIUS : 2.5, CRACK);
            level.sendParticles(ParticleTypes.POOF, ground.x, ground.y + 0.3, ground.z, 14, r * 0.4, 0.1, r * 0.4, 0.04);
            level.playSound(null, at, ModSounds.FIST_SLAM.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            level.playSound(null, at, ModSounds.FIST_CRACK.get(), SoundSource.PLAYERS, 0.9F, 1.0F);
            if (n > 0) level.playSound(null, at, ModSounds.FIST_HIT.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        } else if (move == FistPose.Move.SWEEP) {
            // 輪の上に桃色の粒(薙ぎの白い弧はカメラの前に出て画面を塞ぐので使わない)
            DustParticleOptions pink = new DustParticleOptions(Vec3.fromRGB24(PINK).toVector3f(), 1.2F);
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI * 2 / 16;
                level.sendParticles(pink, center.x + Math.cos(a) * FistPose.SWEEP_R, center.y, center.z + Math.sin(a) * FistPose.SWEEP_R, 1, 0.05, 0.05, 0.05, 0);
            }
            if (n > 0) level.playSound(null, at, ModSounds.FIST_HIT.get(), SoundSource.PLAYERS, 0.9F, 1.1F);
        } else if (move == FistPose.Move.CLAP) {
            // 打ち合わせ: 拳どうしがぶつかる音と白い土煙の輪
            level.playSound(null, at, ModSounds.FIST_SLAM.get(), SoundSource.PLAYERS, 0.8F, 1.3F);
            com.mmmo.mob.fx.MobFx.play(level, com.mmmo.mob.fx.MobFx.Kind.DUST, center, 1.3, 0xE8E0E8);
            if (n > 0) level.playSound(null, at, ModSounds.FIST_HIT.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        } else if (n > 0) {
            // 突きの当たり: 低い「ズン」と白い土煙
            level.playSound(null, at, ModSounds.FIST_HIT.get(), SoundSource.PLAYERS, 0.9F, 1.15F);
            com.mmmo.mob.fx.MobFx.play(level, com.mmmo.mob.fx.MobFx.Kind.DUST, center, 0.9, 0xE8E0E8);
        }
        return n;
    }

    /** 掴めるか(ボスと大きな敵は掴めない)。 */
    static boolean grabbable(LivingEntity v) {
        if (v instanceof com.mmmo.mob.MmmoMob m && m.def().role() == com.mmmo.core.balance.MobRole.BOSS) return false;
        return v.getBbHeight() <= GRAB_MAX_HEIGHT && v.getBbWidth() <= GRAB_MAX_WIDTH;
    }

    /** 掴み投げの掴む時刻: 一番近い敵を掴む。掴めない敵は叩くだけ(突きの傷)。 */
    private static int grab(ServerPlayer p, GiantFist f, Vec3 center) {
        ServerLevel level = p.serverLevel();
        State s = STATES.get(p.getUUID());
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(GRAB_RADIUS + 1), Summons::foe)) {
            double d = v.position().add(0, v.getBbHeight() * 0.5, 0).distanceTo(center) - v.getBbWidth() * 0.5;
            if (d <= GRAB_RADIUS && d < bestD) {
                bestD = d;
                best = v;
            }
        }
        if (best == null) return 0;
        HitFeel.play(level, f, best, HitFeel.hitPos(f, best), HitGrade.LIGHT, PINK);
        if (s != null && grabbable(best)) {
            s.grabbed = best.getUUID();
            level.playSound(null, best.blockPosition(), ModSounds.FIST_HIT.get(), SoundSource.PLAYERS, 0.7F, 0.8F);
            return 1;
        }
        best.invulnerableTime = 0;
        best.hurt(level.damageSources().source(DamageTypes.PLAYER_ATTACK, f, p), (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * JAB_SCALE));
        return 1;
    }

    /** 掴んでいる相手を拳と一緒に運び、叩きつける時刻に地面へ打つ。 */
    private static void carry(ServerPlayer p, State s, GiantFist f) {
        ServerLevel level = p.serverLevel();
        if (!(level.getEntity(s.grabbed) instanceof LivingEntity v) || !v.isAlive() || f.move() != FistPose.Move.GRAB) {
            s.grabbed = null;
            return;
        }
        long t = (long) f.moveTime(0);
        if (t < FistPose.GRAB_SLAM) {
            Vec3 c = f.worldPos(p, 1F);
            v.teleportTo(c.x, c.y - v.getBbHeight() * 0.5, c.z);
            v.setDeltaMovement(Vec3.ZERO);
            v.fallDistance = 0;
            v.hurtMarked = true;
            return;
        }
        // 叩きつけ: 掴んだ相手に大きな傷、周りに小さな地揺れ
        s.grabbed = null;
        float yaw = f.baseYaw(p, 1F);
        Vec3 local = FistPose.grabSlamCenter(FistPose.toLocal(f.target().subtract(p.position()), yaw));
        Vec3 c = p.position().add(FistPose.toWorld(local, yaw));
        Vec3 ground = new Vec3(c.x, groundY(level, c), c.z);
        v.teleportTo(ground.x, ground.y, ground.z);
        float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * GRAB_SCALE);
        HitFeel.play(level, f, v, HitFeel.hitPos(f, v), HitGrade.HEAVY, PINK);
        v.invulnerableTime = 0;
        v.hurt(level.damageSources().source(DamageTypes.PLAYER_ATTACK, f, p), dmg);
        for (LivingEntity o : level.getEntitiesOfClass(LivingEntity.class, new AABB(ground, ground).inflate(GRAB_SLAM_RADIUS), Summons::foe)) {
            if (o == v || o.position().distanceTo(ground) > GRAB_SLAM_RADIUS) continue;
            o.invulnerableTime = 0;
            o.hurt(level.damageSources().source(DamageTypes.PLAYER_ATTACK, f, p), dmg * 0.35F);
        }
        com.mmmo.mob.fx.MobFx.play(level, com.mmmo.mob.fx.MobFx.Kind.SHOCKWAVE, ground, GRAB_SLAM_RADIUS, CRACK);
        level.sendParticles(ParticleTypes.POOF, ground.x, ground.y + 0.3, ground.z, 14, 1.0, 0.1, 1.0, 0.04);
        net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.containing(ground);
        level.playSound(null, at, ModSounds.FIST_SLAM.get(), SoundSource.PLAYERS, 1.0F, 0.9F);
        level.playSound(null, at, ModSounds.FIST_CRACK.get(), SoundSource.PLAYERS, 0.9F, 1.0F);
        level.playSound(null, at, ModSounds.FIST_HIT.get(), SoundSource.PLAYERS, 1.0F, 0.9F);
    }

    /** 今掴んでいる相手(テスト用)。 */
    @Nullable
    public static UUID grabbed(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s == null ? null : s.grabbed;
    }

    /** 毎 tick: 時間切れ・当たりの時刻・覚えておいた次の攻撃。 */
    public static void tick(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null) return;
        long now = p.serverLevel().getGameTime();
        GiantFist left = fist(p, 0), right = fist(p, 1);
        if (now > s.until || left == null || right == null || !p.isAlive() || p.isSpectator() || !Summons.summoner(p)) {
            clear(p);
            return;
        }
        for (GiantFist f : new GiantFist[] {left, right}) {
            FistPose.Move m = f.move();
            // 薙ぎ払い・叩きつけ・飛びかかり・挟み打ちは両方の拳が同じ所を打つので、右の拳だけが打つ(突き・連打は打った方)
            if (m != FistPose.Move.IDLE && (m == FistPose.Move.JAB || m == FistPose.Move.RAPID || f.slot() == 1) && (long) f.moveTime(0) == m.hit) strike(p, f, m);
        }
        // 掴み投げ: 掴むまで相手を追う
        if (s.reaching != null && right.move() == FistPose.Move.GRAB && right.moveTime(0) < FistPose.Move.GRAB.hit
                && p.serverLevel().getEntity(s.reaching) instanceof LivingEntity r && r.isAlive())
            right.retarget(r.position().add(0, r.getBbHeight() * 0.5, 0));
        if (s.grabbed != null) carry(p, s, right);
        if (s.buffered && now >= s.busyUntil) start(p, s, now);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) tick(p);
    }

    /** 拳が出ている間はバニラの殴りを出さない。 */
    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) clear(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) clear(p);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) clear(p);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        STATES.clear();
    }

    /** Epic Fight の通常攻撃の連撃を、拳が出ている間は止める(左クリックは拳の攻撃)。 */
    @EventBusSubscriber(modid = Mmmo.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void onSetup(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) {
            event.enqueueWork(() -> yesman.epicfight.api.event.EpicFightEventHooks.Player.COMBO_ATTACK.registerEvent(e -> {
                if (owned(e.getPlayerPatch().getOriginal())) e.cancel();
            }));
        }
    }
}
