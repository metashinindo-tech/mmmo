package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.Scheduler;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.JobTraits;
import com.mmmo.skill.fx.SkillFx;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * 上級職のスキル(依頼者の決定 2026-11-25: 狩人を罠中心に作り直す、狂戦士・投刃士・吟遊詩人・魔剣士を足す)。
 * 定義は data/mmmo/rpg/skills/&lt;名前&gt;.json(effect = "job"、spell = 技の名前)。tools/gen_jobs.py が書く。
 * 威力は scale、広さは radius、長さは extra.duration、状態異常は status。特性の側の倍率は playerclass/JobTraits がここを呼ぶ。
 * 数値は私の判断の初期値(docs/notes/p4-jobs.md)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class JobSkills {

    public static final String EFFECT = "job";

    // ---- 狩人(罠)
    /** 罠を同時に置ける数(罠の名手。ほかの人は 1)、踏んだかを見る間隔、踏む半径、罠にかかった印の長さ、爆ぜ罠が止まっている敵へ与える倍率。 */
    public static final int TRAP_MAX = 4,   // 狩人が同時に置ける罠(依頼者の指示 2026-11-27。前は 3)
            TRAP_CHECK = 5, TRAPPED_TICKS = 120;
    public static final double TRAP_STEP = 1.5, TRAPPED_BONUS = 0.2;
    public static final float BLAST_STUNNED = 1.5F;
    /** 罠の嵐: 罠の数と、自分からの距離。 */
    public static final int STORM_TRAPS = 6;
    public static final double STORM_RING = 3.0;
    public static final String TRAPPED = "hunter_trapped";

    // ---- 狂戦士
    /** 逆境: 失った体力の割合 × この値だけ傷が増える。血の咆哮の上乗せ。捨て身の連撃の間に受ける傷の倍率と長さ。受ける回復の倍率。 */
    public static final double BERSERK_LOW_HP = 0.5, ROAR_BONUS = 0.25, FRENZY_TAKEN = 1.2, BERSERK_HEAL = 0.7;
    /** 逆境の血: 失った体力 10% ごとに +10%(最大 +50%)。血の咆哮は体力が半分以下ならさらに +25%(依頼者の指示 2026-12-08)。 */
    public static final double BERSERK_STEP = 0.10, ROAR_LOW_BONUS = 0.25, ROAR_LOW_HP = 0.5;
    /** 魔装士(依頼者の指示 2026-12-08): 段ごとの与える傷・1〜2 段目に込める最大マナの割合・段の上限。 */
    public static final double ARM_POWER = 0.20, ARM_STEP_MANA = 0.30;
    public static final int ARM_MAX = 3;
    /** 龍の歌(依頼者の指示 2026-11-28): 起こした仲間の無敵と与える傷の上乗せの長さ(5 秒)・その後の受ける傷の増えと挑発の長さ(10 秒)・上がり幅(足し算)・挑発の範囲(私の判断)。 */
    public static final int DRAGON_TICKS = 100, DRAGON_AFTER_TICKS = 200;
    public static final double DRAGON_DEALT = 0.3, DRAGON_TAKEN = 0.5, DRAGON_TAUNT_RANGE = 10;
    public static final int FRENZY_HITS = 4, FRENZY_STEP = 3, FRENZY_OPEN_TICKS = 200;   // 受ける傷が増える長さ 10 秒(依頼者の指示 2026-11-27。前は 3 秒)

    // ---- 2026-11-28 の 3 つ目のスキル(依頼者の指示。指定の無い数値は私の判断)
    /** 駆けつけ(城塞騎士): 跳べる味方の遠さと、見ている向きとの開き(度)。肩代わりの長さは duration。 */
    public static final double COVER_RANGE = 16, COVER_ANGLE = 30;
    /** 杭打ち(重槍兵): 引き寄せる所(自分からの距離)・周りの敵 1 体ごとの受ける傷の軽減・その上限(足し算)。 */
    public static final double STAKE_PULL = 1.6, STAKE_CUT = 0.1, STAKE_CUT_MAX = 0.4;
    /** 影の帳(影刃): 見失わせる範囲(毎 SHADOW_EVERY tick、狙っている敵の狙いを外す)。長さは duration。 */
    public static final double SHADOW_RANGE = 48;
    public static final int SHADOW_EVERY = 5;
    /** 血魔の契り(魔剣士): 入れている間、演出を付け直す間。 */
    public static final int PACT_AURA_EVERY = 40;

    // ---- 投刃士(作り直し 2026-11-27: 数値と仕組みは skill/ThrownBlades)

    // ---- 吟遊詩人
    /** 歌っている間の自分の傷の倍率。安らぎの歌が 1 秒ごとに戻す体力は scale(最大体力の割合)。終の調べの敵の鈍りの長さ。 */
    public static final double SONG_SELF = 0.8;
    /** 調べ(2026-11-25): 歌のスキル(吟遊詩人の歌と、誰でも覚えられる歌 song_*)の長さと効き目の上乗せ。 */
    public static final double SONG_BOOST = 0.2;
    public static final int FINALE_FOE_TICKS = 160, FINALE_SLOW = 2;
    public static final ResourceLocation SONG_ATTACK_ID = Mmmo.id("job_song_attack"), SONG_SPELL_ID = Mmmo.id("job_song_spell");
    // ---- 2026-11-27 の 3 つ目のスキルと作り直し(依頼者の指示。指定の無い数値は私の判断)
    /** 骨の咆哮: 移動速度と攻撃の速さ(scale)。 */
    public static final ResourceLocation BONE_SPEED_ID = Mmmo.id("job_bone_speed"), BONE_ATTACK_SPEED_ID = Mmmo.id("job_bone_attack_speed");
    /** 天墜の竜槍: 前の敵を探す長さ・扇・居ない時に跳ぶ長さ・跳ぶ高さ・着いた所の半径・着いた時の割合(残りは叩きつけ)。 */
    public static final double DRAGOON_RANGE = 16, DRAGOON_ANGLE = 120, DRAGOON_FALLBACK = 8, DRAGOON_ARC = 9, DRAGOON_LAND_RADIUS = 3, DRAGOON_LAND_SHARE = 1.0 / 3.0;
    /** 天墜の竜槍: 跳び立ってから着くまで・叩きつけまで(tick。動き biped/skill/dragoon_ultimate の 0.60 → 1.45 → 1.80 秒。2026-12-10 に高く・長く: 跳ぶ高さ 4 → 9)。 */
    public static final int DRAGOON_LAND = 17, DRAGOON_SLAM = 24;
    /** 猟犬: 矢の間隔(tick)。 */
    public static final int HOUND_EVERY = 20;
    /** 毒霧: 毒を重ねる間隔(tick)。 */
    public static final int FOG_EVERY = 20;
    /** 時の祈り: 見ている仲間と見なす角度(度)。 */
    public static final double PRAYER_ANGLE = 25;

    // ---- 魔剣士
    /** 属性(能力値 mmmo:magic_blade の値。0 = 魔剣士でない)。 */
    public static final int FIRE = 1, ICE = 2, LIGHTNING = 3;
    /** 斬撃が当たった時の状態異常の長さ。 */
    public static final int ELEMENT_STATUS_TICKS = 40;
    /** 纏った属性と同じ状態異常の敵への斬撃の上乗せ・三属の共鳴の爆発(攻撃力の倍率)と半径(依頼者の決定 2026-11-25。半径は私の判断)。 */
    public static final double ELEMENT_MATCH = 0.3;
    public static final float RESONANCE_SCALE = 1.5F;
    public static final double RESONANCE_RADIUS = 3.0;
    /** 魔剣解放(依頼者の指示 2026-11-25): 攻撃の速さの段(+2.33 段 = ふつうの武器で再生 1.30 倍。combat/weapon/AttackSpeed.PLAY)と、
     *  その間の通常攻撃の当たりごとに飛ぶ衝撃波の倍率(私の判断)。衝撃波の飛ぶ時間(tick)。 */
    public static final double RELEASE_ATTACK_TIER = 2.33;
    public static final float SWING_WAVE_SCALE = 1.0F;
    public static final int WAVE_LIFE = 12;
    public static final ResourceLocation RELEASE_TIER_ID = Mmmo.id("job_blade_release_speed");
    public static final int[] ELEMENT_COLORS = {0xB070F0, 0xFF7A2A, 0x8FD3F0, 0xF2E14C};

    private static final class Trap {
        final Vec3 at;
        boolean gone;

        Trap(Vec3 at) {
            this.at = at;
        }
    }

    private static final class State {
        final Deque<Trap> traps = new ArrayDeque<>();
        long roarUntil, frenzyUntil, undyingUntil, songUntil, releaseUntil, dragonUntil, exposedUntil, quickUntil, coverUntil, stakeUntil, shadowUntil;
        /** 血魔の契り(切り替え)が入っているか。 */
        boolean pact;
        int armStage;          // 魔装士: 込めた段(0 = 魔装でない)
        long armUntil, armToken, shieldUntil;
        /** 杭打ちの受ける傷の軽減(使った時の周りの敵の数から)。 */
        double stakeCut;
        /** 駆けつけで守っている味方。 */
        @Nullable UUID cover;
        /** 魔力の全放出: 使った時(溜めの前)にマナが満タンだったか。 */
        boolean surgeFull;
        int element = FIRE;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static boolean inner;

    private JobSkills() {}

    private static State state(LivingEntity e) {
        return STATES.computeIfAbsent(e.getUUID(), k -> new State());
    }

    private static long now(LivingEntity e) {
        return e.level().getGameTime();
    }

    private static float atk(LivingEntity e) {
        return (float) e.getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    /** 効果を出す(SkillEffects.apply から)。 */
    /** 使う前の確かめ(使えない時はマナも待ち時間も使わない)。聖別: 戦闘不能の仲間が居ない時は使えない。 */
    @Nullable
    public static SkillRunner.Result check(ServerPlayer p, SkillDef def) {
        if ("dragon_song".equals(def.spell()) && downedAllies(p).isEmpty()) return SkillRunner.Result.NO_TARGET;   // 聖別は奥義になり、戦闘不能の仲間が居なくても使える(2026-12-12)
        if ("bastion_cover".equals(def.spell()) && coverTarget(p) == null) return SkillRunner.Result.NO_TARGET;   // 駆けつけ: 跳べる味方が居ない
        // 魔力の全放出: 溜めの後に打つので、大魔導の特性(満タンの時は 1.5 倍)は使った時のマナで決める
        if ("mana_release".equals(def.spell())) state(p).surgeFull = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p).getMana() >= p.getAttributeValue(AttributeRegistry.MAX_MANA) - 0.5;
        // 魔装士: 魔装化の 1 段目はマナが最大の 3 割から。開放と盾は魔装の間だけ
        if ("magi_arm".equals(def.spell()) && !armed(p)
                && io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p).getMana() < p.getAttributeValue(AttributeRegistry.MAX_MANA) * ARM_STEP_MANA) return SkillRunner.Result.NO_MANA;
        if (("magi_release".equals(def.spell()) || "magi_guard".equals(def.spell())) && !armed(p)) return SkillRunner.Result.CONDITION;
        // 獣化(スキルボードの獣の血。2026-12-08): 獣を選んで取っていること・変身を始めるマナ
        if (com.mmmo.skillboard.Keystones.BEAST_SKILL.equals(def.spell())) {
            if (com.mmmo.skillboard.Keystones.beast(p) == null) return SkillRunner.Result.CONDITION;
            if (io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p).getMana() < p.getAttributeValue(AttributeRegistry.MAX_MANA) * com.mmmo.desaria.morph.Morphs.START)
                return SkillRunner.Result.NO_MANA;
        }
        return ThrownBlades.check(p, def);   // 投刃士: 刃が無いと入れ替え・全回収は使えない(2026-11-27)
    }

    /** 聖別の相手: 同じ世界に居る、戦闘不能のパーティの仲間。 */
    public static List<ServerPlayer> downedAllies(ServerPlayer p) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer m : Parties.sharing(p)) if (m != p && m.level() == p.level() && com.mmmo.party.Downed.is(m)) out.add(m);
        return out;
    }

    public static int cast(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        int d = Math.max(10, def.extra().duration());
        return switch (def.spell()) {
            case "bind_trap" -> placeTrap(level, caster, def, grade, front(caster, def.forward()), false);
            case "blast_trap" -> placeTrap(level, caster, def, grade, front(caster, def.forward()), true);
            case "trap_storm" -> {
                // 罠の嵐: 周りに罠をばら撒き、すぐ起動させる(縛って爆ぜる)
                for (int k = 0; k < STORM_TRAPS; k++) {
                    double a = Math.PI * 2 * k / STORM_TRAPS;
                    Vec3 at = caster.position().add(Math.cos(a) * STORM_RING, 0, Math.sin(a) * STORM_RING);
                    SkillFx.send(level, SkillFx.Kind.MIX, at, 0F, (float) TRAP_STEP, SkillFx.Kind.MIX_TRAP, def.color(), false);
                    Scheduler.later(level, 4 + k * 2, () -> {
                        if (!caster.isAlive() || caster.level() != level) return;
                        List<LivingEntity> in = foes(level, caster, at, def.radius());
                        SkillFx.send(level, SkillFx.Kind.EXPLOSION, at, 0F, def.radius(), com.mmmo.skill.fx.BookFx.angle(def, 360), def.color(), true, caster);
                        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.5F, 1.2F);
                        for (LivingEntity e : in) trapped(e, caster);
                        SkillEffects.strikeAll(level, caster, def, HitGrade.HEAVY, in, atk(caster) * def.scale());
                    });
                }
                yield STORM_TRAPS;
            }
            case "berserk_roar" -> {
                state(caster).roarUntil = now(caster) + d;   // 演出は client/fx/MixFx.bloodRoar(前の形の TAUNT・AURA は送らない: 2026-11-25)
                level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.8F, 1.1F);
                yield 1;
            }
            case "berserk_frenzy" -> {
                // 捨て身の連撃: 前の扇へ FRENZY_HITS 回。合計が scale。その間と少し後まで受ける傷が増える
                state(caster).frenzyUntil = now(caster) + FRENZY_OPEN_TICKS;
                float each = atk(caster) * def.scale() / FRENZY_HITS;
                for (int i = 0; i < FRENZY_HITS; i++) {
                    int k = i;
                    Runnable hit = () -> {
                        if (!caster.isAlive()) return;
                        SkillEffects.strikeAll(level, caster, def, k == FRENZY_HITS - 1 ? HitGrade.HEAVY : HitGrade.LIGHT, fan(level, caster, def.radius(), def.angle()), each);
                        // 斬撃の弧は client/fx/MixFx.frenzy が同じ間隔で描く(前の形の SLASH は送らない: 2026-11-25)
                    };
                    if (i == 0) hit.run();
                    else Scheduler.later(level, i * FRENZY_STEP, hit);
                }
                yield FRENZY_HITS;
            }
            case "berserk_rage" -> {
                // 狂乱: 周りを打ち、duration の間 倒れない(体力は 1 より減らない)
                state(caster).undyingUntil = now(caster) + d;   // 演出は client/fx/MixFx.rage(前の形の NOVA・AURA は送らない: 2026-11-25)
                level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1F, 0.7F);
                yield Math.max(1, SkillEffects.strikeAll(level, caster, def, HitGrade.HEAVY, foes(level, caster, caster.position(), def.radius()), atk(caster) * def.scale()));
            }
            // 投刃士(作り直し。依頼者の指示 2026-11-27): 入れ替え・全回収。刃を投げるのは通常攻撃(ThrownBlades.onThrow)
            case ThrownBlades.SWAP -> ThrownBlades.swap(level, caster, def);
            case ThrownBlades.BURST -> ThrownBlades.burst(level, caster, def, grade);
            case ThrownBlades.WALK -> ThrownBlades.walk(level, caster, def, grade);
            case "dragoon_ultimate" -> {
                // 天墜の竜槍(作り直し。依頼者の指示 2026-11-27): 前の敵へデモリッションリープで跳び込み(着いた所を打つ)、メテオスラムで叩きつける
                LivingEntity t = fan(level, caster, DRAGOON_RANGE, DRAGOON_ANGLE).stream().findFirst().orElse(null);
                Vec3 from = caster.position();
                Vec3 to;
                if (t != null) {
                    Vec3 gap = t.position().subtract(from).multiply(1, 0, 1);
                    to = gap.lengthSqr() < 1e-4 ? from : t.position().subtract(gap.normalize().scale(t.getBbWidth() / 2 + 1.0));
                } else to = front(caster, DRAGOON_FALLBACK);
                Vec3 goal = to;
                for (int k = 1; k <= DRAGOON_LAND; k++) {
                    double f = k / (double) DRAGOON_LAND;
                    Vec3 at = from.lerp(goal, f).add(0, DRAGOON_ARC * 4 * f * (1 - f), 0);
                    Scheduler.later(level, k, () -> {
                        if (!caster.isAlive() || caster.level() != level) return;
                        caster.fallDistance = 0F;
                        caster.setDeltaMovement(at.subtract(caster.position()));
                        caster.hurtMarked = true;
                        if (caster instanceof net.neoforged.neoforge.common.util.FakePlayer) caster.setPos(at);   // テスト用のプレイヤーは動かないので置く
                    });
                }
                float total = atk(caster) * def.scale();
                Scheduler.later(level, DRAGOON_LAND, () -> {
                    if (!caster.isAlive() || caster.level() != level) return;
                    caster.setDeltaMovement(Vec3.ZERO);
                    caster.hurtMarked = true;
                    SkillEffects.strikeAll(level, caster, def, HitGrade.HEAVY, foes(level, caster, caster.position(), DRAGOON_LAND_RADIUS), (float) (total * DRAGOON_LAND_SHARE));
                    level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1F, 0.8F);
                });
                Scheduler.later(level, DRAGOON_SLAM, () -> {
                    if (!caster.isAlive() || caster.level() != level) return;
                    caster.fallDistance = 0F;
                    SkillEffects.strikeAll(level, caster, def, HitGrade.ULTIMATE, foes(level, caster, caster.position(), def.radius()), (float) (total * (1 - DRAGOON_LAND_SHARE)));
                    level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.9F, 0.8F);
                });
                yield 1;
            }
            case "bone_roar" -> {
                // 骨の咆哮(依頼者の指示 2026-11-27): 体力は SkillRunner が払う(hp_cost)。移動速度と攻撃の速さ +scale
                temp(level, caster, Attributes.MOVEMENT_SPEED, BONE_SPEED_ID, def.scale(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, d);
                temp(level, caster, Attributes.ATTACK_SPEED, BONE_ATTACK_SPEED_ID, def.scale(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, d);
                level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.SKELETON_AMBIENT, SoundSource.PLAYERS, 1.2F, 0.6F);
                yield 1;
            }
            case "consecrate" -> {
                // 聖別(依頼者の指示 2026-11-27。2026-12-12 に奥義へ): 戦闘不能の仲間を全員その場で起こし、近く(def.radius)の仲間(自分を含む)を最大HP × def.scale 回復する
                if (!(caster instanceof ServerPlayer p)) yield 0;
                int n = 0;
                java.util.List<ServerPlayer> raised = new ArrayList<>();
                for (ServerPlayer m : downedAllies(p)) if (com.mmmo.party.Downed.revive(m, p, def.scale())) {
                    n++;
                    raised.add(m);
                }
                for (LivingEntity m : allies(p, def.radius())) if (!raised.contains(m)) {
                    m.heal(m.getMaxHealth() * def.scale());
                    n++;
                }
                level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1F, 1.4F);
                yield n;
            }
            case "hunter_hound" -> {
                // 猟犬(依頼者の指示 2026-11-27。効果 1 分): 罠にかかった近くの敵へ、HOUND_EVERY ごとに追い撃ちの矢(矢は使わない)
                for (int k = HOUND_EVERY; k <= d; k += HOUND_EVERY) {
                    Scheduler.later(level, k, () -> {
                        if (!caster.isAlive() || caster.level() != level) return;
                        LivingEntity t = null;
                        for (LivingEntity e : foes(level, caster, caster.position(), def.radius())) {
                            Marks.Tag tag = Marks.get(e, TRAPPED);
                            if (tag != null && tag.owner.equals(caster.getUUID())) {
                                t = e;
                                break;
                            }
                        }
                        if (t == null) return;
                        com.mmmo.combat.shot.Arrows.FREE.set(true);
                        MagicBolt b;
                        try {
                            b = MagicBolt.shoot(caster, HitGrade.LIGHT, def.scale());
                        } finally {
                            com.mmmo.combat.shot.Arrows.FREE.set(false);
                        }
                        if (b == null) return;
                        Vec3 aim = t.getBoundingBox().getCenter().subtract(b.position());
                        b.setDeltaMovement(aim.normalize().scale(b.getDeltaMovement().length()));
                        b.setColor(def.color());
                        b.setSkill(def);
                    });
                }
                level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.WOLF_HOWL, SoundSource.PLAYERS, 0.7F, 1.2F);
                yield 1;
            }
            case "venom_fog" -> {
                // 毒霧(依頼者の指示 2026-11-27): 前に霧を置き、FOG_EVERY ごとに中の敵へ毒を 1 つ重ねる
                Vec3 center = front(caster, def.forward());
                for (int k = 0; k <= d; k += FOG_EVERY) {
                    Runnable puff = () -> {
                        if (!caster.isAlive() || caster.level() != level) return;
                        for (LivingEntity t : foes(level, caster, center, def.radius())) SkillEffects.applyStatus(t, def, caster);
                        SkillFx.send(level, SkillFx.Kind.MIX, center, 0F, (float) def.radius(), 360, def.color(), false);
                    };
                    if (k == 0) puff.run();
                    else Scheduler.later(level, k, puff);
                }
                yield 1;
            }
            case "time_prayer" -> {
                // 時の祈り(依頼者の指示 2026-11-27): 見ている仲間 1 人(居なければ自分)のスキルの待ち時間を全部戻す。時の祈りは除く
                if (!(caster instanceof ServerPlayer p)) yield 0;
                ServerPlayer who = prayerTarget(p, def.radius());
                java.util.Set<String> all = new java.util.HashSet<>();
                for (var id : SkillDefs.LOADER.all().keySet()) all.add(id.getPath());
                all.remove("time_prayer");
                SkillRunner.clearCooldowns(who, all);
                SkillFx.send(level, SkillFx.Kind.MIX, who.position(), 0F, 1.4F, 360, def.color(), false);
                level.playSound(null, who.getX(), who.getY(), who.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1F, 0.8F);
                yield 1;
            }
            case ThrownBlades.STORM -> ThrownBlades.storm(level, caster, def);   // 霧切(作り直し 2026-11-27): 円にばら撒いた刃から刃へ跳んで斬る
            case "bard_valor" -> {
                // 勇の歌: 近くの仲間(自分を含む)の攻撃力と呪文の強さを上げる
                double k = songScale(caster);
                int t = (int) Math.round(d * k);
                for (LivingEntity a : allies(caster, def.radius())) valor(level, a, def.scale() * k, t);
                sing(level, caster, def, t);
                yield 1;
            }
            case "bard_calm" -> {
                // 安らぎの歌: duration の間、1 秒ごとに近くの仲間の体力を 最大体力 × scale 戻す(歌い手について回る)
                double k = songScale(caster);
                int len = (int) Math.round(d * k);
                float heal = (float) (def.scale() * k);
                for (int t = 0; t < len; t += 20) {
                    Scheduler.later(level, t + 1, () -> {
                        if (!caster.isAlive() || caster.level() != level) return;
                        for (LivingEntity a : allies(caster, def.radius())) {
                            if (!a.isAlive() || (a instanceof ServerPlayer sp && com.mmmo.party.Downed.is(sp))) continue;
                            a.heal(a.getMaxHealth() * heal);
                            SkillFx.send(level, SkillFx.Kind.HEAL, a.position(), 0F, 0.8F, 0, def.color(), false);
                        }
                    });
                }
                sing(level, caster, def, len);
                yield 1;
            }
            case "dragon_song" -> {
                // 龍の歌(依頼者の指示 2026-11-28。歌の一撃と置き換え): 戦闘不能の仲間 1 人(一番近い)を起こし、DRAGON_TICKS の間 無敵と与える傷 +DRAGON_DEALT。
                // その後 DRAGON_AFTER_TICKS の間、受ける傷 +DRAGON_TAKEN と挑発(敵を引きつける。倒れたらそこで解ける)
                if (!(caster instanceof ServerPlayer p)) yield 0;
                ServerPlayer t = null;
                for (ServerPlayer m : downedAllies(p)) if (t == null || m.distanceToSqr(p) < t.distanceToSqr(p)) t = m;
                if (t == null || !com.mmmo.party.Downed.revive(t, p, def.scale())) yield 0;
                ServerPlayer who = t;
                long now = now(who);
                State st = state(who);
                st.dragonUntil = now + DRAGON_TICKS;
                st.exposedUntil = now + DRAGON_TICKS + DRAGON_AFTER_TICKS;
                com.mmmo.party.Downed.grace(who, DRAGON_TICKS);
                SkillFx.send(level, SkillFx.Kind.MIX, who.position(), 0F, 2.0F, SkillFx.Kind.MIX_AURA, def.color(), true);
                Scheduler.later(level, DRAGON_TICKS, () -> {
                    if (!who.isAlive() || who.level() != level || com.mmmo.party.Downed.is(who)) return;
                    com.mmmo.mob.Taunt.apply(level, who, DRAGON_TAUNT_RANGE, DRAGON_AFTER_TICKS, 0F);
                    SkillFx.send(level, SkillFx.Kind.MIX, who.position(), 0F, 1.6F, SkillFx.Kind.MIX_WAVE, def.color(), false);
                });
                level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.5F, 1.3F);
                yield 1;
            }
            case "bard_finale" -> {
                // 終の調べ: 仲間を大きく強くし(攻撃力・呪文の強さ + 守り)、周りの敵を鈍らせ与える傷を減らす
                double k = songScale(caster);
                int len = (int) Math.round(d * k), foe = (int) Math.round(FINALE_FOE_TICKS * k);
                for (LivingEntity a : allies(caster, def.radius())) {
                    valor(level, a, def.scale() * k, len);
                    a.addEffect(new MobEffectInstance(ModEffects.BULWARK, len, 1, false, true, true));
                }
                List<LivingEntity> l = foes(level, caster, caster.position(), def.radius());
                for (LivingEntity t : l) {
                    t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, foe, FINALE_SLOW, false, true, true));
                    t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, foe, Tricks.SLOW_WEAKNESS, false, true, true));
                }
                sing(level, caster, def, len);   // 広がる波は client/fx/MixFx.song が描く(前の形の NOVA は送らない: 2026-11-26)
                yield 1 + l.size();
            }
            case "blade_element" -> {
                // 属性纏い: 火 → 氷 → 雷 の順に切り替える
                State s = state(caster);
                s.element = s.element % 3 + 1;
                if (caster instanceof ServerPlayer p) {
                    syncElement(p);
                    p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.blade.element", net.minecraft.network.chat.Component.translatable("mmmo.blade.element." + s.element)), true);
                }
                SkillFx.send(level, SkillFx.Kind.MIX, caster.position(), caster.getYRot(), 1.2F, SkillFx.Kind.MIX_AURA, ELEMENT_COLORS[s.element], false);   // 属性の色の纏う光(組み合わせのエフェクト: 2026-11-26)
                yield 1;
            }
            case "blade_wave" -> {
                // 魔刃(依頼者の指示 2026-11-25): 纏っている属性の衝撃波を前へ飛ばす(貫く)
                SkillFx.send(level, SkillFx.Kind.MIX, caster.position(), caster.getYRot(), 3F, SkillFx.Kind.MIX_WAVE, ELEMENT_COLORS[element(caster)], true);   // 属性の色の飛ぶ斬撃(2026-11-26)
                yield wave(caster, def, grade, def.scale()) ? 1 : 0;
            }
            case "mana_release" -> {
                // 魔力の全放出(大魔導。依頼者の指示 2026-11-28「溜め時間長く」「7 秒溜めて」): 7 秒の溜めの後、残りのマナを全部使い、前(forward)の半径 radius を打つ。
                // 傷 = 攻撃力 × scale × (払ったマナ ÷ 最大マナ。1 まで)。使った時に満タンなら大魔導の特性の 1.5 倍
                float ratio = 1F, full = 1F;
                if (caster instanceof ServerPlayer p) {
                    var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
                    float max = (float) p.getAttributeValue(AttributeRegistry.MAX_MANA);
                    ratio = max <= 0 ? 0F : Math.min(1F, (def.mana() + magic.getMana()) / max);
                    magic.setMana(0F);
                    if (p.connection != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new io.redspace.ironsspellbooks.network.SyncManaPacket(magic));
                    State st = state(p);
                    if (st.surgeFull && JobTraits.has(p, JobTraits.ARCHMAGE)) full = (float) JobTraits.ARCHMAGE_FULL;
                    st.surgeFull = false;
                }
                Vec3 at = front(caster, def.forward());
                List<LivingEntity> in = foes(level, caster, at, def.radius());
                SkillFx.send(level, SkillFx.Kind.EXPLOSION, at, caster.getYRot(), def.radius(), com.mmmo.skill.fx.BookFx.angle(def, 360), def.color(), true, caster);
                level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2F, 0.7F);
                yield 1 + SkillEffects.strikeAll(level, caster, def, grade, in, atk(caster) * def.scale() * ratio * full);
            }
            case "bastion_cover" -> {
                // 駆けつけ(城塞騎士。依頼者の指示 2026-11-28「傷軽減無し」): 見ている味方の隣へ跳び、duration の間その味方の受ける傷を全部肩代わりする
                if (!(caster instanceof ServerPlayer p)) yield 0;
                ServerPlayer ally = coverTarget(p);
                if (ally == null) yield 0;
                Vec3 side = p.position().subtract(ally.position()).multiply(1, 0, 1);
                side = side.lengthSqr() < 1e-4 ? SkillEffects.facing(ally).scale(-1) : side.normalize();
                moveTo(p, ally.position().add(side.scale(ally.getBbWidth() / 2 + 0.9)));
                State st = state(p);
                st.cover = ally.getUUID();
                st.coverUntil = now(p) + d;
                BuffAuras.mark(ally, def.color(), d);   // 跳んだ筋と着いた所の光は client/fx/MixFx.cover
                yield 1;
            }
            case "dragoon_wing" -> {
                // 竜翼(竜槍士。依頼者の指示 2026-12-17。投げ槍と置き換え): duration の間、Epic Fight の二段ジャンプを付ける。二段ジャンプの後の通常攻撃は叩きつけ(skill/DragoonWing)
                if (!(caster instanceof ServerPlayer pl)) yield 0;
                yield DragoonWing.grant(pl, Math.max(10, def.extra().duration())) ? 1 : 0;
            }
            case "shadow_veil" -> {
                // 影の帳(影刃。依頼者の指示 2026-11-28): duration の間、敵に認識されない(狙われない。攻撃しても解けない)
                State st = state(caster);
                st.shadowUntil = now(caster) + d;
                caster.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.INVISIBILITY, d, 0, false, false));
                for (int k = 0; k <= d; k += SHADOW_EVERY) Scheduler.later(level, k, () -> unsee(level, caster));
                level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1F, 0.7F);
                yield 1;
            }
            case "spell_pact" -> {
                // 血魔の契り(魔剣士。依頼者の指示 2026-11-28「HP とマナを共有する、切り替え式」): 使うたびに入・切。
                // 入れている間、受ける傷を先にマナで払い(incoming → pact)、マナの足りないスキルは体力で払う(SkillRunner → pactHp)。
                // 体力とマナは、それぞれの最大に対する割合で替える
                if (!(caster instanceof ServerPlayer p)) yield 0;
                State st = state(p);
                st.pact = !st.pact;
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable(st.pact ? "mmmo.skill.spell_pact.on" : "mmmo.skill.spell_pact.off"), true);
                if (st.pact) pactAura(level, p, def.color());
                level.playSound(null, p.getX(), p.getY(), p.getZ(), st.pact ? SoundEvents.BEACON_ACTIVATE : SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.6F, 1.4F);
                yield 1;
            }
            case "lancer_stake" -> {
                // 杭打ち(重槍兵。依頼者の指示 2026-11-28): 周りの敵を引き寄せて duration の間その場に留める(ボスは引き寄せず留めない)。
                // その間、使った時の周りの敵 1 体ごとに受ける傷 −STAKE_CUT(STAKE_CUT_MAX まで)
                List<LivingEntity> in = foes(level, caster, caster.position(), def.radius());
                Vec3 me = caster.position();
                for (LivingEntity e : in) {
                    if (e instanceof com.mmmo.mob.MmmoMob m && m.def().role() == com.mmmo.core.balance.MobRole.BOSS) continue;
                    Vec3 dir = e.position().subtract(me).multiply(1, 0, 1);
                    dir = dir.lengthSqr() < 1e-4 ? SkillEffects.facing(caster) : dir.normalize();
                    Vec3 at = me.add(dir.scale(STAKE_PULL + e.getBbWidth() / 2));
                    e.teleportTo(at.x, e.getY(), at.z);
                    hold(level, e, e.position(), d);
                }
                State st = state(caster);
                st.stakeUntil = now(caster) + d;
                st.stakeCut = Math.min(STAKE_CUT_MAX, STAKE_CUT * in.size());
                level.playSound(null, me.x, me.y, me.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.8F, 0.6F);
                yield 1 + in.size();
            }
            case "sniper_quick" -> {
                // 早撃ち(依頼者の指示 2026-11-28): duration の間、弓の溜めの時間が無くなる(引いた瞬間に引き切り。combat/weapon/BowCharge.heldFor)
                state(caster).quickUntil = now(caster) + d;
                BuffAuras.mark(caster, def.color(), d);
                SkillFx.send(level, SkillFx.Kind.MIX, caster.position(), caster.getYRot(), 1.2F, SkillFx.Kind.MIX_AURA, def.color(), false);
                yield 1;
            }
            case "beast_form" -> {
                // 獣化(スキルボードの獣の血。2026-12-08): 選んだ獣に変身する。解くのは同じ枠(SkillRunner.use)かマナ切れ
                if (!(caster instanceof ServerPlayer p)) yield 0;
                com.mmmo.desaria.morph.MorphKind k = com.mmmo.skillboard.Keystones.beast(p);
                yield k != null && com.mmmo.desaria.morph.Morphs.startSkill(p, k) ? 1 : 0;
            }
            case "magi_arm" -> {
                // 魔装化(依頼者の指示 2026-12-08): 1 段目。最大マナの 3 割を込め、d(20 秒)の間 魔装。2・3 段目は armUp(クールタイムの前に SkillRunner から)
                if (!(caster instanceof ServerPlayer p)) yield 0;
                if (!payArm(p, ARM_STEP_MANA)) yield 0;
                State st = state(p);
                st.armStage = 1;
                st.armUntil = now(p) + d;
                long token = ++st.armToken;
                Scheduler.later(level, d, () -> { if (state(p).armToken == token && state(p).armStage > 0) disarm(p, true); });
                armFx(level, p, def.color(), 1);
                rift(p, true, 1);   // 異次元の裂け目から魔装の刃がせり出す(デザリアの武器の出現を流用。2026-12-08)
                yield 1;
            }
            case "magi_release" -> {
                // 魔装開放(依頼者の指示 2026-12-10「ビームにして」「長さ４、８、１２で」): 前へ光線(長さ forward × 段、壁で止まる。半分の幅 radius + 段ごとに MAGI_BEAM_W_STEP)。
                // 貫いた敵すべてへ 攻撃力 × scale × 段。魔装を解く。合図の大きさ = 段 × TORRENT_STAGE + 光線の長さ
                if (!(caster instanceof ServerPlayer p)) yield 0;
                int stage = Math.max(1, state(p).armStage);
                disarm(p);
                Vec3 dir = SkillEffects.facing(caster), from = caster.position();
                double len = beamLength(level, caster, dir, def.forward() * stage), w = def.radius() + MAGI_BEAM_W_STEP * (stage - 1);
                SkillFx.send(level, SkillFx.Kind.MIX, from, caster.getYRot(), stage * SkillFx.Kind.TORRENT_STAGE + (float) len, SkillFx.Kind.MIX_TORRENT, def.color(), stage >= ARM_MAX, caster);
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.4F + 0.15F * stage, 1.5F);   // 前への光の奔流(2026-12-09)
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6F + 0.2F * stage, 1.3F);
                yield Math.max(1, SkillEffects.strikeAll(level, caster, def, HitGrade.HEAVY, line(level, caster, from, dir, len, w), atk(caster) * def.scale() * stage));
            }
            case "magi_guard" -> {
                // 魔装の盾: 段を 1 つ削って d(5 秒)の間、受ける傷を先にマナで払う(血魔の契りと同じ払い方)
                if (!(caster instanceof ServerPlayer p)) yield 0;
                State st = state(p);
                st.shieldUntil = now(p) + d;
                st.armStage--;
                if (st.armStage <= 0) disarm(p); else syncElement(p);
                com.mmmo.skill.fx.Wards.raise(p, com.mmmo.skill.fx.Wards.Style.MAGI, def.color(), d, 0, e -> true);   // 結晶の殻(2026-12-08)
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.6F, 1.6F);
                yield 1;
            }
            case "blade_release" -> {
                // 魔剣解放(依頼者の指示 2026-11-25): 周りを属性の刃で打ち、duration の間 攻撃の速さ +30%・通常攻撃の当たりごとに衝撃波
                int e = element(caster);
                state(caster).releaseUntil = now(caster) + d;
                temp(level, caster, com.mmmo.core.registry.ModAttributes.ATTACK_SPEED_TIER, RELEASE_TIER_ID, RELEASE_ATTACK_TIER, AttributeModifier.Operation.ADD_VALUE, d);
                BuffAuras.mark(caster, ELEMENT_COLORS[e], d);
                SkillFx.send(level, SkillFx.Kind.MIX, caster.position(), caster.getYRot(), def.radius(), SkillFx.Kind.MIX_AURA, ELEMENT_COLORS[e], true);   // 属性の色で解き放つ(2026-11-26)
                yield Math.max(1, SkillEffects.strikeAll(level, caster, def, HitGrade.HEAVY, foes(level, caster, caster.position(), def.radius()), atk(caster) * def.scale()));
            }
            default -> {
                Mmmo.LOGGER.error("上級職の技 {} は無い", def.spell());
                yield 0;
            }
        };
    }

    // ---- 狩人

    private static int placeTrap(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade, Vec3 at, boolean blast) {
        State s = state(caster);
        Trap trap = new Trap(at);
        s.traps.addLast(trap);
        int max = caster instanceof ServerPlayer p && JobTraits.has(p, JobTraits.HUNTER) ? TRAP_MAX : 1;
        while (s.traps.size() > max) s.traps.removeFirst().gone = true;
        SkillFx.send(level, SkillFx.Kind.MIX, at, 0F, (float) TRAP_STEP, SkillFx.Kind.MIX_TRAP, def.color(), false);
        int life = Math.max(TRAP_CHECK, def.extra().duration());
        for (int t = TRAP_CHECK; t <= life; t += TRAP_CHECK) {
            int tick = t;
            Scheduler.later(level, t, () -> {
                if (trap.gone) return;
                if (!caster.isAlive() || caster.level() != level || tick + TRAP_CHECK > life) {
                    trap.gone = true;
                    s.traps.remove(trap);
                    return;
                }
                List<LivingEntity> in = foes(level, caster, at, TRAP_STEP);
                if (in.isEmpty()) {
                    if (tick % 40 == 0) SkillFx.send(level, SkillFx.Kind.MIX, at, 0F, (float) TRAP_STEP, SkillFx.Kind.MIX_TRAP, def.color(), false);
                    return;
                }
                trap.gone = true;
                s.traps.remove(trap);
                spring(level, caster, def, at, blast);
            });
        }
        return 1;
    }

    /** 罠が働く。縛り罠 = 踏んだ敵を止めて打つ。爆ぜ罠 = 半径 radius を打つ(止まっている敵には BLAST_STUNNED 倍)。 */
    private static void spring(ServerLevel level, LivingEntity caster, SkillDef def, Vec3 at, boolean blast) {
        if (!blast) {
            List<LivingEntity> in = foes(level, caster, at, TRAP_STEP);
            for (LivingEntity e : in) {
                e.setDeltaMovement(Vec3.ZERO);
                trapped(e, caster);
            }
            SkillFx.send(level, SkillFx.Kind.MIX, at, 0F, (float) TRAP_STEP, SkillFx.Kind.MIX_SNAP, def.color(), false);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 1F, 0.8F);
            SkillEffects.strikeAll(level, caster, def, HitGrade.LIGHT, in, atk(caster) * def.scale());
            for (LivingEntity e : in) {   // 打った勢いで罠の外へ出さない(その場に止める)
                e.setDeltaMovement(Vec3.ZERO);
                e.hurtMarked = true;
            }
            return;
        }
        List<LivingEntity> held = new ArrayList<>(), free = new ArrayList<>();
        for (LivingEntity e : foes(level, caster, at, def.radius())) {
            (e.hasEffect(ModEffects.STUN) ? held : free).add(e);
            trapped(e, caster);
        }
        SkillFx.send(level, SkillFx.Kind.EXPLOSION, at, 0F, def.radius(), com.mmmo.skill.fx.BookFx.angle(def, 360), def.color(), false, caster);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.7F, 1.1F);
        SkillEffects.strikeAll(level, caster, def, HitGrade.HEAVY, free, atk(caster) * def.scale());
        SkillEffects.strikeAll(level, caster, def, HitGrade.HEAVY, held, atk(caster) * def.scale() * BLAST_STUNNED);
    }

    private static void trapped(LivingEntity e, LivingEntity owner) {
        Marks.tag(e, TRAPPED, owner.getUUID(), TRAPPED_TICKS, (float) TRAPPED_BONUS);
    }

    /** 置いてある罠の数(テスト用)。 */
    public static int traps(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s == null ? 0 : s.traps.size();
    }

    // ---- 吟遊詩人

    /** 聖騎士の奥義のゲージの溜まる速さ(依頼者の指示 2026-12-12: 70%)。 */
    public static final float PALADIN_GAUGE = 0.7F;

    public static float gaugeScale(ServerPlayer p) {
        return "paladin".equals(com.mmmo.playerclass.Progression.get(p).job()) ? PALADIN_GAUGE : 1F;
    }

    private static List<LivingEntity> allies(LivingEntity caster, double range) {
        List<LivingEntity> out = new ArrayList<>();
        if (caster instanceof ServerPlayer p) {
            for (ServerPlayer m : Parties.sharing(p)) if (m.isAlive() && m.level() == p.level() && m.distanceTo(p) <= range) out.add(m);
            if (!out.contains(caster)) out.add(caster);
        } else out.add(caster);
        return out;
    }

    private static void valor(ServerLevel level, LivingEntity e, double amount, int ticks) {
        temp(level, e, Attributes.ATTACK_DAMAGE, SONG_ATTACK_ID, amount, ticks);
        temp(level, e, AttributeRegistry.SPELL_POWER, SONG_SPELL_ID, amount, ticks);
    }

    private static void temp(ServerLevel level, LivingEntity e, Holder<Attribute> attr, ResourceLocation id, double amount, int ticks) {
        temp(level, e, attr, id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, ticks);
    }

    /** 一時の能力値(ほかの所から。専用強化の回避率・受ける傷など)。 */
    public static void tempAttribute(ServerLevel level, LivingEntity e, Holder<Attribute> attr, ResourceLocation id, double amount, int ticks) {
        temp(level, e, attr, id, amount, AttributeModifier.Operation.ADD_VALUE, ticks);
    }

    private static void temp(ServerLevel level, LivingEntity e, Holder<Attribute> attr, ResourceLocation id, double amount, AttributeModifier.Operation op, int ticks) {
        AttributeInstance a = e.getAttribute(attr);
        if (a == null) return;
        a.removeModifier(id);
        AttributeModifier m = new AttributeModifier(id, amount, op);
        a.addTransientModifier(m);
        com.mmmo.combat.buff.BuffFx.onAttribute(e, attr, amount, ticks);      // 強化を受けた演出(プレイヤーだけ)
        Scheduler.later(level, ticks, () -> {
            if (a.getModifier(id) == m) a.removeModifier(id);   // 歌い直した時は新しい方を残す
        });
    }

    private static void sing(ServerLevel level, LivingEntity caster, SkillDef def, int ticks) {
        state(caster).songUntil = now(caster) + ticks;
        // 歌い出しの演出は client/fx/MixFx.song が描く(前の形の SONG = 粒と地面の輪は送らない: 2026-11-26。音符は歌が続く間の見た目のまま)
        level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.NOTE_BLOCK_HARP.value(), SoundSource.PLAYERS, 0.9F, 1.0F);
        level.sendParticles(ParticleTypes.NOTE, caster.getX(), caster.getY() + caster.getBbHeight() + 0.3, caster.getZ(), 6, 0.6, 0.3, 0.6, 1);
    }

    /** 歌の長さと効き目の倍率(吟遊詩人 1 + SONG_BOOST、ほかの人 1)。SupportSkills の歌も使う。 */
    public static double songScale(LivingEntity caster) {
        return caster instanceof ServerPlayer p && JobTraits.has(p, JobTraits.BARD) ? 1 + SONG_BOOST : 1;
    }

    /** 歌っている最中か。 */
    public static boolean singing(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s != null && now(e) < s.songUntil;
    }

    /** 吟遊詩人の矢は音符の弾(MagicBolt.shoot から)。 */
    public static void onShoot(LivingEntity shooter, MagicBolt bolt) {
        if (shooter instanceof ServerPlayer p && bolt.arrow() && JobTraits.has(p, JobTraits.BARD)) bolt.setStyle(MagicBolt.STYLE_NOTE);
    }

    // ---- 魔剣士

    /** 纏っている属性(FIRE・ICE・LIGHTNING)。 */
    public static int element(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s == null ? FIRE : s.element;
    }

    public static net.neoforged.neoforge.registries.DeferredHolder<MobEffect, MobEffect> elementEffect(int element) {
        return element == ICE ? ModEffects.FREEZE : element == LIGHTNING ? ModEffects.SHOCK : ModEffects.BURN;
    }

    /** 属性の衝撃波を前へ撃つ(貫く。当たった敵に属性の状態異常)。撃てたか。 */
    private static boolean wave(LivingEntity caster, SkillDef def, HitGrade grade, float scale) {
        int e = element(caster);
        MagicBolt b = MagicBolt.shoot(caster, grade, scale);
        if (b == null) return false;
        b.setColor(ELEMENT_COLORS[e]);
        b.setStyle(MagicBolt.STYLE_WAVE);
        b.setPierce(true);
        b.setLife(WAVE_LIFE);
        b.setSkill(def.withScale(scale).withStatus(elementEffect(e).getId().getPath(), ELEMENT_STATUS_TICKS));
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1F, 0.7F);
        return true;
    }

    /** 通常攻撃の当たりの区間に入った時(combat/motion/MmmoAttackAnimation)。魔剣解放の間の魔剣士は衝撃波を飛ばす。 */
    public static void onSwing(ServerPlayer p, HitGrade grade) {
        State s = STATES.get(p.getUUID());
        if (s == null || now(p) >= s.releaseUntil || !JobTraits.has(p, JobTraits.SPELLBLADE) || !com.mmmo.combat.weapon.WeaponTypes.blade(p)) return;
        SkillDef def = SkillDefs.of("blade_wave");
        if (def != null) wave(p, def, grade, SWING_WAVE_SCALE);
    }

    /** 杭打ち: 敵を ticks の間 at に留める(毎 tick 横の動きを止め、離れたら戻す)。 */
    private static void hold(ServerLevel level, LivingEntity e, Vec3 at, int ticks) {
        for (int k = 1; k <= ticks; k++) {
            Scheduler.later(level, k, () -> {
                if (!e.isAlive() || e.level() != level) return;
                if (e.position().subtract(at).horizontalDistanceSqr() > 0.01) e.teleportTo(at.x, e.getY(), at.z);
                Vec3 v = e.getDeltaMovement();
                e.setDeltaMovement(0, Math.min(0, v.y), 0);
                e.hurtMarked = true;
            });
        }
    }

    /** 杭打ちの受ける傷の軽減(テスト用。掛かっていなければ 0)。 */
    public static double stakeCut(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s == null || now(e) >= s.stakeUntil ? 0 : s.stakeCut;
    }

    private static boolean covering;

    /** 影の帳の最中か(敵に認識されない)。 */
    public static boolean shadowed(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s != null && now(e) < s.shadowUntil;
    }

    /** 影の帳: 周りの敵の狙いを外す。 */
    private static void unsee(ServerLevel level, LivingEntity who) {
        if (!who.isAlive() || who.level() != level || !shadowed(who)) return;
        for (net.minecraft.world.entity.Mob m : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, who.getBoundingBox().inflate(SHADOW_RANGE), m -> m.getTarget() == who)) m.setTarget(null);
    }

    /** 影の帳の間は狙われない(敵視・挑発が狙いを戻しても外す: 一番後に見る)。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onTarget(net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent event) {
        LivingEntity next = event.getNewAboutToBeSetTarget();
        if (next != null && next != event.getEntity() && shadowed(next)) event.setNewAboutToBeSetTarget(null);
    }

    /** 血魔の契りが入っているか(魔装の盾の間も同じ払い方)。 */
    public static boolean pacted(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s != null && (s.pact || now(e) < s.shieldUntil);
    }

    // ---- 魔装士(2026-12-08)

    /** 魔装の間か。 */
    public static boolean armed(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s != null && s.armStage > 0 && now(e) < s.armUntil;
    }

    /** 込めた段(魔装でなければ 0)。 */
    public static int armStage(LivingEntity e) {
        return armed(e) ? STATES.get(e.getUUID()).armStage : 0;
    }

    /** 魔装の間に魔装化をもう一度: 段を上げる(2 段目は最大マナの 3 割、3 段目は残りを全部)。クールタイムもマナの払いも SkillRunner を通さない。上げたら true。 */
    public static boolean armUp(ServerPlayer p, SkillDef def) {
        if (!"magi_arm".equals(def.spell()) || !armed(p)) return false;
        State st = state(p);
        if (st.armStage >= ARM_MAX) return false;
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        boolean ok = st.armStage == 1 ? payArm(p, ARM_STEP_MANA) : magic.getMana() > 0 && payArm(p, -1);
        if (!ok) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.skill.fail.no_mana"), true);
            return true;   // 段は上がらないが、待ちの知らせは出さない
        }
        st.armStage++;
        armFx(p.serverLevel(), p, def.color(), st.armStage);
        return true;
    }

    /** 最大マナの ratio を払う(ratio < 0 = 残りを全部)。足りなければ払わず false。 */
    private static boolean payArm(ServerPlayer p, double ratio) {
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        float need = ratio < 0 ? magic.getMana() : (float) (p.getAttributeValue(AttributeRegistry.MAX_MANA) * ratio);
        if (need <= 0 || magic.getMana() + 1e-3 < need) return false;
        magic.setMana(Math.max(0F, magic.getMana() - need));
        if (p.connection != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new io.redspace.ironsspellbooks.network.SyncManaPacket(magic));
        return true;
    }

    private static void armFx(ServerLevel level, ServerPlayer p, int color, int stage) {
        syncElement(p);
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.skill.magi_arm.stage", stage), true);
        SkillFx.send(level, SkillFx.Kind.MIX, p.position(), p.getYRot(), 1.0F + 0.4F * stage, SkillFx.Kind.MIX_AURA, color, stage >= ARM_MAX);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.7F, 0.8F + 0.25F * stage);
    }

    /**
     * 魔装の刃の出入りの裂け目(依頼者の指示 2026-12-08「武器の出現モーションは魔装士に流用」。見た目は client/fx/ArmsRiftRender)。
     * summon = 手元の裂け目から刃がせり出す(出切るまで手の刃は描かない)、false = 刃が裂け目へ飛び込んで閉じる。stage = 刃の色の段。
     */
    static void rift(ServerPlayer p, boolean summon, int stage) {
        float yaw = p.getYRot();
        Vec3 fwd = Vec3.directionFromRotation(0, yaw), right = new Vec3(-fwd.z, 0, fwd.x);
        Vec3 at = p.getEyePosition().add(fwd.scale(1.3)).add(right.scale(0.6)).add(0, 0.4, 0);
        net.minecraft.world.item.ItemStack blade = new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.MAGIC_BLADE.get());
        int color = ARM_RIFT_COLORS[Math.max(1, Math.min(ARM_RIFT_COLORS.length - 1, stage))];
        blade.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(Math.max(1, Math.min(3, stage))));   // 段の結晶の刃(2026-12-09)
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersNear(p.serverLevel(), null, at.x, at.y, at.z, com.mmmo.desaria.Desarias.RIFT_RANGE,
                new com.mmmo.desaria.ArmsRiftPayload(p.getId(), summon, blade, color, yaw, at.x, at.y, at.z));
        p.serverLevel().playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, summon ? 0.55F : 0.8F);
    }

    /** 裂け目と刃の色(段ごと。client/MagicBladeLook.ARM_COLORS と同じ)。 */
    public static final int[] ARM_RIFT_COLORS = {0, 0x9A5CFF, 0xC28CFF, 0xF0DCFF};

    /** 魔装を解く。 */
    public static void disarm(ServerPlayer p) {
        disarm(p, false);
    }

    /** 魔装を解く。stow = 刃を裂け目へしまう(時間切れ)。 */
    public static void disarm(ServerPlayer p, boolean stow) {
        State st = state(p);
        if (stow && st.armStage > 0) rift(p, false, st.armStage);
        boolean was = st.armStage > 0;
        st.armStage = 0;
        st.armUntil = 0;
        syncElement(p);
        if (was) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.skill.magi_arm.end"), true);
    }

    /** 血魔の契り: 受ける傷を先にマナで払い、残り(体力で受ける分)を返す。 */
    private static float pact(ServerPlayer p, float amount) {
        if (amount <= 0 || !pacted(p)) return amount;
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        float maxMana = (float) p.getAttributeValue(AttributeRegistry.MAX_MANA), maxHp = p.getMaxHealth();
        if (maxMana <= 0 || maxHp <= 0 || magic.getMana() <= 0) return amount;
        State ps = STATES.get(p.getUUID());
        float cut = ps != null && !ps.pact ? (float) Math.max(0, 1 - com.mmmo.skillboard.UniqueLines.MANA_COST * com.mmmo.skillboard.UniqueLines.count(p, "magi_guard", "mana_cost")) : 1F;   // 魔装の盾の専用強化
        float need = amount / maxHp * maxMana * cut, paid = Math.min(need, magic.getMana());
        magic.setMana(magic.getMana() - paid);
        if (p.connection != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new io.redspace.ironsspellbooks.network.SyncManaPacket(magic));
        return amount - paid / cut / maxMana * maxHp;
    }

    /** 血魔の契り: マナの足りない分(lack)を払う体力。払えなければ -1(切っている時も -1)。体力は 1 より下げない。 */
    public static float pactHp(ServerPlayer p, float lack) {
        if (lack <= 0) return 0;
        State s = STATES.get(p.getUUID());
        if (s == null || !s.pact) return -1;   // 魔装の盾の間は体力で払わない(傷をマナで受けるだけ。2026-12-08)
        float maxMana = (float) p.getAttributeValue(AttributeRegistry.MAX_MANA);
        if (maxMana <= 0) return -1;
        float hp = lack / maxMana * p.getMaxHealth();
        return p.getHealth() - hp >= 1 ? hp : -1;
    }

    /** 血魔の契りの演出(入れている間、付け直す)。 */
    private static void pactAura(ServerLevel level, ServerPlayer p, int color) {
        if (!pacted(p) || !p.isAlive()) return;
        BuffAuras.mark(p, color, PACT_AURA_EVERY + 5);
        Scheduler.later(level, PACT_AURA_EVERY, () -> pactAura(level, p, color));
    }

    /** 駆けつけ: 守っている城塞騎士へ傷を移し、味方が受ける残り(0)を返す。 */
    private static float cover(ServerPlayer ally, float amount) {
        if (covering || amount <= 0) return amount;
        ServerPlayer guard = coveredBy(ally);
        if (guard == null) return amount;
        covering = true;
        try {
            com.mmmo.combat.EnvHurt.own(guard, guard.damageSources().magic(), amount);
        } finally {
            covering = false;
        }
        return 0F;
    }

    /** 味方を駆けつけで守っている城塞騎士(居なければ null)。 */
    @Nullable
    public static ServerPlayer coveredBy(ServerPlayer ally) {
        for (ServerPlayer m : Parties.online(ally)) {
            State s = STATES.get(m.getUUID());
            if (m == ally || s == null || !ally.getUUID().equals(s.cover) || now(m) >= s.coverUntil) continue;
            if (!m.isAlive() || com.mmmo.party.Downed.is(m) || m.level() != ally.level()) continue;
            return m;
        }
        return null;
    }

    /** 駆けつけの相手: COVER_RANGE の内の、見ている向き(COVER_ANGLE 度の内)に一番近い仲間(戦闘不能は除く)。 */
    @Nullable
    public static ServerPlayer coverTarget(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        ServerPlayer best = null;
        double bestA = Double.MAX_VALUE;
        for (ServerPlayer m : Parties.online(p)) {
            if (m == p || !m.isAlive() || com.mmmo.party.Downed.is(m) || m.level() != p.level() || m.distanceTo(p) > COVER_RANGE) continue;
            Vec3 to = m.position().add(0, m.getBbHeight() / 2, 0).subtract(eye);
            double a = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(look)))));
            if (a <= COVER_ANGLE && a < bestA) {
                bestA = a;
                best = m;
            }
        }
        return best;
    }

    /** 早撃ちの最中か(弓の溜めの時間が無い)。 */
    public static boolean quickDraw(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s != null && now(e) < s.quickUntil;
    }

    /** 魔剣解放の最中か。 */
    public static boolean released(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s != null && now(e) < s.releaseUntil;
    }

    /** 見た目(刃の色)のために、属性を能力値 mmmo:magic_blade へ写す(0 = 魔剣士でない)。 */
    public static void syncElement(ServerPlayer p) {
        AttributeInstance a = p.getAttribute(com.mmmo.core.registry.ModAttributes.MAGIC_BLADE);
        if (a == null) return;
        double want = JobTraits.has(p, JobTraits.SPELLBLADE) ? element(p) + 10 * armStage(p) : 0;   // 十の位 = 魔装の段(client/MagicBladeLook)
        if (a.getBaseValue() != want) a.setBaseValue(want);
    }

    // ---- 特性の倍率(JobTraits から)

    /** 与える傷の倍率。 */
    public static double outgoing(ServerPlayer p, LivingEntity target, DamageSource source) {
        double k = 1;
        State s = STATES.get(p.getUUID());
        long now = now(p);
        if (JobTraits.has(p, JobTraits.HUNTER)) {
            Marks.Tag t = Marks.get(target, TRAPPED);
            if (t != null && t.owner.equals(p.getUUID())) k += TRAPPED_BONUS;
        }
        if (JobTraits.has(p, JobTraits.BERSERKER)) {
            double missing = 1 - Math.max(0, Math.min(1, p.getHealth() / p.getMaxHealth()));
            k += Math.min(BERSERK_LOW_HP, Math.floor(missing * 10 + 1e-9) * BERSERK_STEP);
            if (s != null && now < s.roarUntil) k += ROAR_BONUS + (p.getHealth() <= p.getMaxHealth() * ROAR_LOW_HP ? ROAR_LOW_BONUS : 0);
        }
        if (armed(p)) k += ARM_POWER * com.mmmo.skillboard.UniqueLines.step(p, "magi_arm", "effect", com.mmmo.skillboard.UniqueLines.EFFECT) * armStage(p);   // 魔装士: 込めた段ごとに +20%(2026-12-08)
        if (JobTraits.has(p, JobTraits.BARD) && s != null && now < s.songUntil) k += SONG_SELF - 1;   // 足し算(2026-11-25)
        if (s != null && now < s.dragonUntil) k += DRAGON_DEALT;   // 龍の歌で起こされた仲間(職を問わない。2026-11-28)
        // 魔剣士: 纏った属性と同じ状態異常の敵へ斬撃 +ELEMENT_MATCH(依頼者の決定 2026-11-25。前の「呪文の強さを斬撃に掛ける」は置き換え)
        if (JobTraits.has(p, JobTraits.SPELLBLADE) && !(source instanceof SpellDamageSource) && target.hasEffect(elementEffect(element(p)))) k += ELEMENT_MATCH;
        return k;
    }

    /** 受ける傷の増え(捨て身の連撃の間・龍の歌の後。足し算の補正: DamageSum。2026-11-25)。 */
    public static double takenBonus(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null) return 0;
        long now = now(p);
        double more = now < s.frenzyUntil ? FRENZY_TAKEN - 1 : 0;
        if (now >= s.dragonUntil && now < s.exposedUntil) more += DRAGON_TAKEN;   // 龍の歌の後(2026-11-28)
        if (now < s.stakeUntil) more -= s.stakeCut;   // 杭打ち(2026-11-28): 受ける傷が減る
        return more;
    }

    /** 受ける傷(補正の後。狂乱の間は体力が 1 より減らない)。 */
    public static float incoming(ServerPlayer p, float amount) {
        amount = cover(p, amount);   // 駆けつけ: 守られている間は城塞騎士が全部受ける(2026-11-28)
        amount = pact(p, amount);   // 血魔の契り: 先にマナで払う(2026-11-28)
        State s = STATES.get(p.getUUID());
        if (s == null) return amount;
        if (now(p) < s.undyingUntil) amount = Math.min(amount, Math.max(0F, p.getHealth() + p.getAbsorptionAmount() - 1F));
        return amount;
    }

    /**
     * 魔剣士: 斬撃(呪文でない傷)が当たると、纏っている属性の状態異常。
     * 燃焼・凍結・感電の 3 つが付いた敵に当たると「三属の共鳴」: 3 つを消し、周りへ攻撃力の RESONANCE_SCALE 倍の爆発(依頼者の決定 2026-11-25)。
     */
    public static void onHit(ServerPlayer p, LivingEntity target, DamageSource source) {
        if (inner || !target.isAlive() || source instanceof SpellDamageSource || !JobTraits.has(p, JobTraits.SPELLBLADE)) return;
        inner = true;
        try {
            if (resonant(target)) {
                resonate(p, target);
                return;
            }
            com.mmmo.mob.status.Statuses.apply(target, elementEffect(element(p)), ELEMENT_STATUS_TICKS, 0, p);
        } finally {
            inner = false;
        }
    }

    /** 燃焼・凍結・感電が全部付いているか。 */
    public static boolean resonant(LivingEntity e) {
        return e.hasEffect(ModEffects.BURN) && e.hasEffect(ModEffects.FREEZE) && e.hasEffect(ModEffects.SHOCK);
    }

    /** 三属の共鳴: 3 つの状態異常を消して爆発(呼び手が inner を立てている)。 */
    private static void resonate(ServerPlayer p, LivingEntity target) {
        target.removeEffect(ModEffects.BURN);
        target.removeEffect(ModEffects.FREEZE);
        target.removeEffect(ModEffects.SHOCK);
        ServerLevel level = p.serverLevel();
        SkillDef def = SkillDefs.of("blade_element");
        if (def == null) return;
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 1, 0, 0, 0, 0);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.7F, 1.4F);
        SkillEffects.strikeAll(level, p, def.withScale(RESONANCE_SCALE), HitGrade.HEAVY, foes(level, p, target.position(), RESONANCE_RADIUS), atk(p) * RESONANCE_SCALE);
    }

    /** 狂戦士: 受ける回復が減る。 */
    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && JobTraits.has(p, JobTraits.BERSERKER)) com.mmmo.combat.DamageSum.heal(p, BERSERK_HEAL - 1);   // 足し算(2026-11-25)
    }

    public static boolean undying(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s != null && now(e) < s.undyingUntil;
    }

    public static boolean roaring(LivingEntity e) {
        State s = STATES.get(e.getUUID());
        return s != null && now(e) < s.roarUntil;
    }

    // ---- 部品

    /** 線(from から dir へ len。太さ width)の上の敵(近い順)。 */
    /** 魔装開放の光線が段ごとに太くなる分(半分の幅。2026-12-10)。 */
    public static final double MAGI_BEAM_W_STEP = 0.35;

    /** 胸の高さから dir へ max まで飛ばした光線の長さ(壁で止まる。1 より短くしない)。 */
    public static double beamLength(ServerLevel level, LivingEntity caster, Vec3 dir, double max) {
        Vec3 a = caster.position().add(0, caster.getBbHeight() * 0.6, 0), b = a.add(dir.scale(max));
        var hit = level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? max : Math.max(1.0, hit.getLocation().distanceTo(a));
    }

    private static List<LivingEntity> line(ServerLevel level, LivingEntity caster, Vec3 from, Vec3 dir, double len, double width) {
        Vec3 end = from.add(dir.scale(len));
        List<LivingEntity> out = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(width + 1, 3, width + 1), t -> {
            if (!SkillEffects.canHit(caster, t)) return false;
            Vec3 d = t.position().subtract(from);
            double along = d.x * dir.x + d.z * dir.z;
            if (along < -0.5 || along > len + 0.5) return false;
            double side = Math.abs(d.x * dir.z - d.z * dir.x);
            return side <= width + t.getBbWidth() / 2;
        }));
        out.sort(Comparator.comparingDouble(t -> t.distanceToSqr(from)));
        return out;
    }

    /** 時の祈りの相手: 見ている向き(PRAYER_ANGLE の内)で一番向きの近い、range の内のパーティの仲間。居なければ本人。 */
    public static ServerPlayer prayerTarget(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        double best = Math.cos(Math.toRadians(PRAYER_ANGLE));
        ServerPlayer out = p;
        for (ServerPlayer m : Parties.sharing(p)) {
            if (m == p || m.level() != p.level() || !m.isAlive()) continue;
            Vec3 to = m.getBoundingBox().getCenter().subtract(eye);
            double len = to.length();
            if (len < 1e-3 || len > range) continue;
            double cos = to.dot(look) / len;
            if (cos > best) {
                best = cos;
                out = m;
            }
        }
        return out;
    }

    private static Vec3 front(LivingEntity caster, double forward) {
        return caster.position().add(SkillEffects.facing(caster).scale(forward));
    }

    private static List<LivingEntity> foes(ServerLevel level, LivingEntity caster, Vec3 center, double radius) {
        List<LivingEntity> out = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius + 1, 3, radius + 1),
                t -> SkillEffects.canHit(caster, t) && t.position().subtract(center).horizontalDistance() <= radius + t.getBbWidth() / 2));
        out.sort(Comparator.comparingDouble(t -> t.distanceToSqr(center)));
        return out;
    }

    private static List<LivingEntity> fan(ServerLevel level, LivingEntity caster, double radius, double angle) {
        List<LivingEntity> out = new ArrayList<>();
        Vec3 look = SkillEffects.facing(caster);
        double half = Math.toRadians(angle / 2);
        for (LivingEntity t : foes(level, caster, caster.position(), radius)) {
            Vec3 d = t.position().subtract(caster.position());
            Vec3 flat = new Vec3(d.x, 0, d.z);
            if (flat.lengthSqr() < 1 || Math.acos(Math.max(-1, Math.min(1, flat.normalize().dot(look)))) <= half) out.add(t);
        }
        return out;
    }

    private static Vec3 moveTo(LivingEntity e, Vec3 to) {
        Vec3 from = e.position().add(0, 0.5, 0);
        var hit = e.level().clip(new ClipContext(from, to.add(0, 0.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        Vec3 end = hit.getLocation().subtract(0, 0.5, 0);
        Vec3 back = end.subtract(e.position());
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && back.lengthSqr() > 0.36) end = end.subtract(back.normalize().scale(0.6));
        e.teleportTo(end.x, end.y, end.z);
        if (e instanceof net.neoforged.neoforge.common.util.FakePlayer) e.setPos(end);   // テスト用のプレイヤーは通信の移動が効かない
        e.hurtMarked = true;
        return end;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        State s = STATES.remove(event.getEntity().getUUID());
        if (s == null) return;
        for (Trap t : s.traps) t.gone = true;
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
    }

    /** 倒れたら、時間で切れる効果を終える(罠・纏った属性・契りの切り替えは残す。2026-12-09 の点検: 前は復活した後も残りの時間だけ効いていた)。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onPlayerDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        State s = STATES.get(p.getUUID());
        if (s == null) return;
        s.roarUntil = s.frenzyUntil = s.undyingUntil = s.songUntil = s.releaseUntil = s.dragonUntil = s.exposedUntil = s.quickUntil = s.coverUntil = s.stakeUntil = s.shadowUntil = 0;
        s.shieldUntil = 0;
        s.stakeCut = 0;
        s.cover = null;
        if (s.armStage > 0) disarm(p);
    }
}
