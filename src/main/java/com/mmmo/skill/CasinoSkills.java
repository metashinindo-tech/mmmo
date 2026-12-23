package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import com.mmmo.skill.fx.SkillFx;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * カジノの景品だけのレアスキル(依頼者の指示 2026-11-27「交換できるレアスキルの数増やして」。賭けの決まりを技にした。effect = rare、spell = 名前。
 * 呼ぶのは RareSkills.cast)。定義・文は tools/gen_rare_skills.py(売る所は「casino」= 露天商には並ばない)。数値は私の判断の初期値。
 *
 * 一か八か(gamble_strike): 次に与える 1 撃が、半分の見込みで 400%、残りは 0(空振り)。
 * 倍プッシュ(double_up): 10 秒、与える傷も受ける傷も 200%。
 * 777(seven_roll): 7 つの数字を 3 つ回す。3 つ揃い(1/49)= 周り(半径 6)を攻撃力の 1000% で爆破、2 つ揃い = 半径 4 に 300%、外れ = 体力を 15% 戻す(慰め)。
 * ルーレット撃ち(chip_scatter): 前の 80 度の中へ、ばらばらの向きに魔力の玉を 6 つ撃つ(1 つ攻撃力の 80%)。
 * ポーカーフェイス(poker_face): 6 秒、姿を消し、周り(半径 16)の敵が自分を見失って狙えない。その間の最初の 1 撃は 250%(当てると解ける)。
 * 確変(fever_time): 12 秒、敵を倒すたびに全部のスキルの待ち時間が 3 秒縮む。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class CasinoSkills {

    public static final List<String> ALL = List.of("gamble_strike", "double_up", "seven_roll", "chip_scatter", "poker_face", "fever_time");

    public static final float GAMBLE_WIN = 4F, DOUBLE_OUT = 2F, DOUBLE_IN = 2F, POKER_FIRST = 2.5F;
    public static final float SEVEN_JACKPOT = 10F, SEVEN_PAIR = 3F, SEVEN_HEAL = 0.15F;
    public static final double SEVEN_JACKPOT_R = 6, SEVEN_PAIR_R = 4, POKER_RANGE = 16, SCATTER_SPREAD = 40;
    public static final int SCATTER_COUNT = 6, FEVER_HASTEN = 60;

    /** 777 の結果: 3 つ揃い・2 つ揃い・外れ。 */
    public static final int SEVEN_MISS = 0, SEVEN_TWO = 1, SEVEN_THREE = 2;

    private static final class State {
        int gamble;          // 0 = 無し、1 = 次の 1 撃を賭ける
        long doubleUp, poker, fever;
    }

    private static final Map<UUID, State> STATE = new HashMap<>();
    /** 一か八かの当たり外れを決める乱数(テストでは差し替える)。 */
    public static RandomSource dice = RandomSource.create();

    private CasinoSkills() {}

    private static State state(LivingEntity e) {
        return STATE.computeIfAbsent(e.getUUID(), k -> new State());
    }

    @Nullable
    private static State peek(LivingEntity e) {
        return STATE.get(e.getUUID());
    }

    private static long now(LivingEntity e) {
        return e.level().getGameTime();
    }

    public static boolean doubling(LivingEntity e) {
        State s = peek(e);
        return s != null && s.doubleUp > now(e);
    }

    public static boolean pokerFace(LivingEntity e) {
        State s = peek(e);
        return s != null && s.poker > now(e);
    }

    public static boolean fever(LivingEntity e) {
        State s = peek(e);
        return s != null && s.fever > now(e);
    }

    public static boolean gambling(LivingEntity e) {
        State s = peek(e);
        return s != null && s.gamble > 0;
    }

    /** 777 の 3 つの数字(1〜7)の結果。 */
    public static int sevenKind(int a, int b, int c) {
        if (a == b && b == c) return SEVEN_THREE;
        return a == b || b == c || a == c ? SEVEN_TWO : SEVEN_MISS;
    }

    /** 使う。ALL に無い名前なら -1(RareSkills が続ける)。 */
    public static int cast(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        int d = Math.max(20, def.extra().duration());
        switch (def.spell()) {
            case "gamble_strike" -> {
                state(caster).gamble = 1;
                chime(level, caster, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6F);
                return 1;
            }
            case "double_up" -> {
                state(caster).doubleUp = now(caster) + d;
                BuffAuras.mark(caster, def.color(), d);
                chime(level, caster, SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F);
                return 1;
            }
            case "seven_roll" -> {
                return seven(level, caster, def, grade, 1 + level.random.nextInt(7), 1 + level.random.nextInt(7), 1 + level.random.nextInt(7));
            }
            case "chip_scatter" -> {
                int n = 0;
                for (int i = 0; i < SCATTER_COUNT; i++) {
                    float off = (float) ((level.random.nextDouble() * 2 - 1) * SCATTER_SPREAD);
                    MagicBolt bolt = MagicBolt.shoot(caster, grade, (float) def.scale(), off);
                    if (bolt == null) continue;
                    bolt.setArrow(false);
                    bolt.setColor(i % 2 == 0 ? 0xE84050 : 0x303038);   // 赤と黒のチップ
                    bolt.setSkill(def);
                    n++;
                }
                chime(level, caster, SoundEvents.NOTE_BLOCK_HAT.value(), 1.4F);
                return n;
            }
            case "poker_face" -> {
                state(caster).poker = now(caster) + d;
                caster.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, d, 0, false, false));
                for (Mob m : level.getEntitiesOfClass(Mob.class, caster.getBoundingBox().inflate(POKER_RANGE), m -> m.getTarget() == caster)) m.setTarget(null);
                chime(level, caster, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.0F);
                return 1;
            }
            case "fever_time" -> {
                state(caster).fever = now(caster) + d;
                BuffAuras.mark(caster, def.color(), d);
                chime(level, caster, SoundEvents.PLAYER_LEVELUP, 1.5F);
                return 1;
            }
            default -> {
                return -1;
            }
        }
    }

    /** 777 を回した結果を出す(数字はテストから渡せる)。当てた敵の数(外れは 1)。 */
    public static int seven(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade, int a, int b, int c) {
        int kind = sevenKind(a, b, c);
        if (caster instanceof ServerPlayer p) p.displayClientMessage(Component.translatable("mmmo.skill.seven_roll." + kind, a, b, c), true);
        if (kind == SEVEN_MISS) {
            caster.heal(caster.getMaxHealth() * SEVEN_HEAL);
            chime(level, caster, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F);
            return 1;
        }
        double r = kind == SEVEN_THREE ? SEVEN_JACKPOT_R : SEVEN_PAIR_R;
        float mult = kind == SEVEN_THREE ? SEVEN_JACKPOT : SEVEN_PAIR;
        float atk = (float) caster.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Vec3 at = caster.position();
        List<LivingEntity> foes = level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(r),
                e -> SkillEffects.canHit(caster, e) && e.distanceToSqr(caster) <= r * r);
        SkillEffects.strikeAll(level, caster, def, kind == SEVEN_THREE ? HitGrade.HEAVY : grade, foes, atk * mult);
        SkillFx.send(level, SkillFx.Kind.EXPLOSION, at, 0F, (float) r, com.mmmo.skill.fx.BookFx.angle(def, 360), kind == SEVEN_THREE ? 0xFFD24A : def.color(), true, caster);
        level.playSound(null, at.x, at.y, at.z, kind == SEVEN_THREE ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 1.0F, 1.0F);
        return foes.size();
    }

    private static void chime(ServerLevel level, LivingEntity at, net.minecraft.sounds.SoundEvent s, float pitch) {
        level.playSound(null, at.getX(), at.getY(), at.getZ(), s, SoundSource.PLAYERS, 1.0F, pitch);
    }

    // ---- 傷

    /** 与える傷: 一か八か(400% か 0)・倍プッシュ(200%)・ポーカーフェイスの最初の 1 撃(250%)。受ける傷: 倍プッシュ(200%)。 */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (event.getSource().getEntity() instanceof LivingEntity atk && atk != victim) {
            State s = peek(atk);
            if (s != null) {
                if (s.gamble > 0) {
                    s.gamble = 0;
                    boolean win = dice.nextBoolean();
                    if (win) com.mmmo.combat.DamageSum.outMult(victim, event.getSource(), GAMBLE_WIN);
                    else event.setNewDamage(0F);
                    if (atk.level() instanceof ServerLevel level) {
                        SkillFx.send(level, SkillFx.Kind.IMPACT, victim.position().add(0, 1, 0), 0F, win ? 2.2F : 0.8F, 0, win ? 0xFFD24A : 0x808088, win);
                        chime(level, victim, win ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_BASS.value(), win ? 1.8F : 0.5F);
                    }
                    if (atk instanceof ServerPlayer p) p.displayClientMessage(Component.translatable(win ? "mmmo.skill.gamble_strike.win" : "mmmo.skill.gamble_strike.lose"), true);
                }
                if (s.doubleUp > now(atk)) com.mmmo.combat.DamageSum.outMult(victim, event.getSource(), DOUBLE_OUT);
                if (s.poker > now(atk)) {
                    s.poker = 0;
                    atk.removeEffect(MobEffects.INVISIBILITY);
                    com.mmmo.combat.DamageSum.outMult(victim, event.getSource(), POKER_FIRST);
                }
            }
        }
        State v = peek(victim);
        if (v != null && v.doubleUp > now(victim)) event.setNewDamage(event.getNewDamage() * DOUBLE_IN);
    }

    /** ポーカーフェイスの間は狙われない。 */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() != null && pokerFace(event.getNewAboutToBeSetTarget())) event.setNewAboutToBeSetTarget(null);
    }

    /** 確変: 倒すたびに待ち時間を縮める。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p && p != event.getEntity() && fever(p)) onFeverKill(p);
    }

    /** 確変で 1 体倒した(テストからも呼ぶ)。 */
    public static void onFeverKill(ServerPlayer p) {
        if (SkillRunner.hasten(p, FEVER_HASTEN) && p.connection != null) SkillRunner.sync(p);
    }

    /** 全部の状態を解く(死んだ・抜けた: RareSkills.end から)。 */
    public static void end(LivingEntity e) {
        State s = peek(e);
        if (s == null) return;
        s.gamble = 0;
        s.doubleUp = s.poker = s.fever = 0;
    }

    /** サーバーが止まったら忘れる(シングルで別のワールドへ入り直した時に、前のワールドの状態を持ち越さない。2026-12-09 の点検)。 */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        STATE.clear();
    }
}
