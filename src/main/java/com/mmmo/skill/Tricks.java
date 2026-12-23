package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.Scheduler;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModEffects;

import com.mmmo.mob.MmmoMob;
import com.mmmo.party.Parties;
import com.mmmo.skill.fx.RiftStrikePayload;
import com.mmmo.skill.fx.SkillFx;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 新しいアクティブスキル(依頼者の指示 2026-11-16: アクティブスキルの作り直し ④)。共通 10 と、基本クラスの専用 2 つずつ。
 * 定義は data/mmmo/rpg/skills/<名前>.json(effect = "trick"、spell = 名前)。tools/gen_new_skills.py が書く。
 * 威力は scale、長さは extra.duration、状態異常は status(ほかのクラスが専用を使うと SkillOwners がこれらを半分にする)。
 * 印(反射など)は skill/Marks の記録を使う(正面の反射の働きはそこ)。ここの記録の働きは下の傷の出入り。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Tricks {

    public static final String EFFECT = "trick";
    /** 記録の種類(Marks.tag で付ける)。 */
    public static final String VAMP = "trick_vamp", SUBSTITUTE = "trick_substitute", COUNTER = "trick_counter", MANA_SHIELD = "trick_mana_shield";
    /** 処刑の線(体力の割合)と倍率、魔力の盾のマナ(傷 1 あたり)、身代わりで跳ぶ距離、地割れの幅、爆裂矢の周りの倍率、時の鈍りで与える傷の減り。 */
    public static final float EXECUTE_LINE = 0.3F, EXECUTE_SCALE = 2F, MANA_PER_DAMAGE = 2F, SUBSTITUTE_JUMP = 4F, FISSURE_WIDTH = 1.5F, BLAST_SCALE = 0.8F;
    public static final int SLOW_WEAKNESS = 1;
    /** 裂け目刺し: 裂け目が開いてから刃が刺さるまで(tick。client/fx/ArmsRiftRender の刃と同じ時刻。覗く → 引く → 刺す)、
     *  敵の背中から裂け目までの横の間と、頭の上の高さ(ブロック。体に隠れず見える所)、演出を送る範囲。 */
    public static final int RIFT_STRIKE_DELAY = 12;
    public static final double RIFT_BEHIND = 1.1, RIFT_UP = 0.6, RIFT_RANGE = 48;
    /** 影走りで敵が居ない時に踏み込む距離、貫き突きの槍の届く先と線の幅。 */
    public static final double BLINK_FALLBACK = 4.0, SPEAR_REACH = 2.0, LINE_WIDTH = 1.3;
    /** 竜跳び: 跳ぶ速さ(上・前、ブロック/tick)と、頂点を過ぎてからの急降下の速さ(私の判断の初期値。高さ約 6・距離約 6)。 */
    public static final double LEAP_UP = 1.05, LEAP_FORWARD = 0.75, LEAP_DIVE = 1.4;
    /** 聖騎士の癒しの祈り: 回復する仲間を探す距離と、与えた傷のうち回復する割合。(狩人の罠は 2026-11-25 に skill/JobSkills へ) */
    public static final double PALADIN_MEND_RANGE = 8;
    public static final float PALADIN_MEND_HEAL = 0.5F;

    private Tricks() {}

    private record C(ServerLevel level, LivingEntity caster, @Nullable ServerPlayer p, SkillDef def, HitGrade grade, float s, float r, int d) {
        Vec3 look() {
            return SkillEffects.facing(caster);
        }

        float atk() {
            return (float) caster.getAttributeValue(Attributes.ATTACK_DAMAGE);
        }
    }

    /** 効果を出す(SkillEffects.apply から)。 */
    public static int cast(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        C c = new C(level, caster, caster instanceof ServerPlayer sp ? sp : null, def, grade, def.scale(), def.radius(), Math.max(10, def.extra().duration()));
        return switch (def.spell()) {
            // ---- 基本クラスの固有(依頼者の指示 2026-11-16)
            case "shadow_step" -> {
                // 暗殺者: 前の一番近い敵(radius ブロック以内)の背後へ跳んで斬る。背後の倍率は back_scale。居なければ前へ踏み込んで斬る
                LivingEntity t = aimed(c, c.r, 60);
                Vec3 from = caster.position();
                if (t == null) {
                    Vec3 end = moveTo(caster, from.add(c.look().scale(BLINK_FALLBACK)));
                    yield hit(c, fan(c, 2.5, 90), c.s);
                }
                Vec3 dir = t.position().subtract(from).multiply(1, 0, 1);
                dir = dir.lengthSqr() < 1e-4 ? c.look() : dir.normalize();
                moveTo(caster, t.position().add(dir.scale(t.getBbWidth() / 2 + 0.9)));
                float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)) + 180F;
                caster.setYRot(yaw);
                caster.setYHeadRot(yaw);
                caster.setYBodyRot(yaw);
                // 跳んだ筋と斬撃は client/fx/MixFx.shadowStep が描く(前の形の DASH・SLASH は送らない: 2026-11-25)
                yield hit(c, List.of(t), c.s);
            }
            case "spear_pierce" -> {
                // 戦士: 前へ突進し、通った線(と槍の届く先)の上の敵を全部貫く
                Vec3 a = caster.position();
                Vec3 b = moveTo(caster, a.add(c.look().scale(c.r)));
                Vec3 tip = b.add(c.look().scale(SPEAR_REACH));
                // 突進の筋は client/fx/MixFx.pierce が描く(前の形の筋を重ねない: 2026-11-25)
                List<LivingEntity> line = new ArrayList<>();
                for (LivingEntity t : foes(c, a.add(tip).scale(0.5), a.distanceTo(tip) / 2 + LINE_WIDTH)) if (distToSegment(t.position(), a, tip) <= LINE_WIDTH + t.getBbWidth() / 2) line.add(t);
                int n = hit(c, line, c.s);
                for (LivingEntity t : line) {
                    Vec3 side = t.position().subtract(caster.position());
                    if (side.horizontalDistanceSqr() > 1e-4) t.knockback(c.def.knockback(), -side.x, -side.z);
                }
                yield n;
            }
            case "reflect_shield" -> {
                Marks.tag(caster, Marks.REFLECT_FRONT, caster.getUUID(), c.d, c.s);
                com.mmmo.skill.fx.Wards.raise(caster, com.mmmo.skill.fx.Wards.Style.MIRROR, c.def.color(), c.d, 0, e -> Marks.get(e, Marks.REFLECT_FRONT) != null);   // 前の鏡(2026-12-08)
                yield 1;
            }
            case "shadow_run" -> {
                effect(caster, MobEffects.INVISIBILITY, c.d, 0);
                effect(caster, MobEffects.MOVEMENT_SPEED, c.d, 1);
                for (Mob m : level.getEntitiesOfClass(Mob.class, caster.getBoundingBox().inflate(c.r), m -> m.getTarget() == caster)) m.setTarget(null);
                yield 1;
            }
            case "chain_pull" -> {
                LivingEntity t = aimed(c, c.r, 25);
                if (t == null) yield 0;
                if (!boss(t)) {
                    Vec3 to = caster.position().add(c.look().scale(1.5));
                    t.teleportTo(to.x, t.getY(), to.z);
                }
                yield hit(c, List.of(t), c.s);
            }
            case "ground_fissure" -> {
                Vec3 a = caster.position(), b = a.add(c.look().scale(c.r));
                List<LivingEntity> line = new ArrayList<>();
                for (LivingEntity t : foes(c, a.add(b).scale(0.5), c.r / 2 + FISSURE_WIDTH)) if (distToSegment(t.position(), a, b) <= FISSURE_WIDTH) line.add(t);
                for (int k = 1; k <= (int) c.r; k += 2) {
                    Vec3 at = a.add(c.look().scale(k));
                    // 地面の輪の列は送らない(client/fx/MixFx.fissure が前へ走る上乗せを描く: 2026-11-26)
                }
                int n = hit(c, line, c.s);
                for (LivingEntity t : line) {
                    t.setDeltaMovement(t.getDeltaMovement().x, 0.55, t.getDeltaMovement().z);
                    t.hurtMarked = true;
                }
                yield n;
            }
            case "thunder_mark" -> {
                List<LivingEntity> marked = fan(c, c.r, 90);
                for (LivingEntity t : marked) {
                    effect(t, MobEffects.GLOWING, c.d, 0);
                    fx(c, SkillFx.Kind.IMPACT, t.position().add(0, t.getBbHeight() + 0.3, 0), 0.8F, 0, false);
                    Scheduler.later(level, c.d, () -> {
                        if (!t.isAlive() || !caster.isAlive()) return;
                        SkillFx.send(level, SkillFx.Kind.LIGHTNING, t.position(), 0F, 1.5F, 0, 0xB8D8FF, false);
                        level.playSound(null, t.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.8F, 1.2F);
                        hit(c, List.of(t), c.s);
                    });
                }
                yield marked.size();
            }
            case "time_slow" -> {
                List<LivingEntity> l = foes(c, caster.position(), c.r);
                for (LivingEntity t : l) {
                    effect(t, MobEffects.MOVEMENT_SLOWDOWN, c.d, 3);
                    effect(t, MobEffects.WEAKNESS, c.d, SLOW_WEAKNESS);
                }
                yield l.size();
            }
            case "vampiric_blade" -> {
                Marks.tag(caster, VAMP, caster.getUUID(), c.d, c.s);
                yield 1;
            }
            case "substitution" -> {
                Marks.tag(caster, SUBSTITUTE, caster.getUUID(), c.d, 1F);
                yield 1;
            }
            case "aerial_slash" -> {
                caster.setDeltaMovement(caster.getDeltaMovement().x, 0.7, caster.getDeltaMovement().z);
                caster.hurtMarked = true;
                int n = hit(c, fan(c, c.r, 120), c.s);
                Scheduler.later(level, 8, () -> {
                    if (!caster.isAlive()) return;
                    List<LivingEntity> l = foes(c, caster.position(), c.r);
                    hit(c, l, c.s * 1.2F);
                    for (LivingEntity t : l) {
                        t.setDeltaMovement(t.getDeltaMovement().x, 0.6, t.getDeltaMovement().z);
                        t.hurtMarked = true;
                    }
                });
                yield n;
            }
            case "charged_cannon" -> {
                effect(caster, MobEffects.MOVEMENT_SLOWDOWN, c.d, 3);
                Scheduler.later(level, c.d, () -> {
                    if (!caster.isAlive()) return;
                    shoot(c, 1, 0F, c.s, true);
                });
                yield 1;
            }
            case "war_cry" -> {
                List<LivingEntity> who = new ArrayList<>(List.of(caster));
                if (c.p != null) for (ServerPlayer m : Parties.near(c.p, c.r)) if (m != caster) who.add(m);
                for (LivingEntity m : who) effect(m, ModEffects.FERVOR, c.d, 0);
                // 声の波は client/fx/MixFx.warCry が描く(前の形の TAUNT を重ねない: 2026-11-25)
                List<LivingEntity> l = foes(c, caster.position(), 4);
                for (LivingEntity t : l) {
                    Vec3 away = t.position().subtract(caster.position());
                    if (away.horizontalDistanceSqr() > 1e-4) t.knockback(c.def.knockback(), -away.x, -away.z);
                    t.hurtMarked = true;
                }
                yield who.size();
            }
            case "dash_line" -> {
                // 重突進・影縫い(依頼者の指示 2026-11-20): 前へ r 突進し、通った線と武器の届く先(forward)の敵を全員打つ
                Vec3 a = caster.position();
                Vec3 b = moveTo(caster, a.add(c.look().scale(c.r)));
                Vec3 tip = b.add(c.look().scale(Math.max(0F, c.def.forward())));
                // 突進の筋は client/fx/MixFx.charge(重突進)・shadeMark(影縫い)が描く(前の形の DASH は送らない: 2026-11-25)
                List<LivingEntity> line = new ArrayList<>();
                for (LivingEntity t : foes(c, a.add(tip).scale(0.5), a.distanceTo(tip) / 2 + LINE_WIDTH)) if (distToSegment(t.position(), a, tip) <= LINE_WIDTH + t.getBbWidth() / 2) line.add(t);
                int n = hit(c, line, c.s);
                for (LivingEntity t : line) {
                    Vec3 side = t.position().subtract(caster.position());
                    if (side.horizontalDistanceSqr() > 1e-4) t.knockback(c.def.knockback(), -side.x, -side.z);
                }
                yield Math.max(1, n);
            }
            case "dragoon_leap" -> {
                // 竜跳び(依頼者の指示 2026-11-20「ちゃんと空を飛んで」): 高く前へ跳び、頂点を過ぎたら槍ごと急降下し、着いた所の周りを打つ
                Vec3 f = c.look();
                caster.setDeltaMovement(f.x * LEAP_FORWARD, LEAP_UP, f.z * LEAP_FORWARD);
                caster.hurtMarked = true;
                // 踏み切りの筋と着地の輪は client/fx/MixFx.leap が描く(前の形の DASH・NOVA を重ねない: 2026-11-25)
                boolean[] dived = {false};
                for (int k = 1; k <= 60; k++) {
                    Scheduler.later(level, k, () -> {
                        if (!caster.isAlive()) return;
                        caster.fallDistance = 0F;   // 落ちた傷は受けない
                        Vec3 v = caster.getDeltaMovement();
                        if (!dived[0] && v.y < 0 && !caster.onGround()) {
                            dived[0] = true;
                            caster.setDeltaMovement(v.x * 0.6, -LEAP_DIVE, v.z * 0.6);
                            caster.hurtMarked = true;
                        }
                    });
                }
                land(c, c.s, false);
                yield 1;
            }
            case "spear_vault" -> {
                Vec3 f = c.look();
                caster.setDeltaMovement(f.x * 1.1, 0.75, f.z * 1.1);
                caster.hurtMarked = true;
                // 踏み切りの筋と着地の輪は client/fx/MixFx.vault が描く(前の形の DASH・NOVA を重ねない: 2026-11-25)
                land(c, c.s, false);
                yield 1;
            }
            case "shield_charge" -> {
                Vec3 a = caster.position();
                Vec3 b = moveTo(caster, a.add(c.look().scale(c.r)));   // 突進の筋は client/fx/MixFx.shieldCharge が描く(前の形の DASH は送らない: 2026-11-25)
                List<LivingEntity> path = new ArrayList<>();
                for (LivingEntity t : foes(c, a.add(b).scale(0.5), a.distanceTo(b) / 2 + 1.6)) if (distToSegment(t.position(), a, b) <= 1.6) path.add(t);
                yield hit(c, path, c.s);
            }
            case "riposte" -> {
                Marks.tag(caster, COUNTER, caster.getUUID(), c.d, c.s);   // 構えの光は client/fx/MixFx.riposte が描く(前の形の AURA は送らない: 2026-11-25)
                yield 1;
            }
            case "meteor" -> {
                // 視線の先(5 度の内)に敵が居ればその足元、居なければ見ている先の地面(2026-12-23。前は敵の体を狙うと、体の向こうの地面に落ちた)
                LivingEntity seen = com.mmmo.combat.shot.MagicBolt.assistTarget(level, caster, caster.getEyePosition(), caster.getLookAngle());
                Vec3 at = seen != null && seen.distanceTo(caster) <= METEOR_REACH ? seen.position() : lookTarget(caster, METEOR_REACH);
                // 落ちる所の地面の円は送らない(降る火の玉が場所を示す: 2026-11-26)
                SkillFx.send(level, SkillFx.Kind.METEOR, at, 0F, c.r, c.d, c.def.color(), true, caster);   // 空から燃える岩が降る(c.d tick で着く。2026-11-23)
                Scheduler.later(level, c.d, () -> {
                    if (!caster.isAlive()) return;
                    SkillFx.send(level, SkillFx.Kind.EXPLOSION, at, 0F, c.r, com.mmmo.skill.fx.BookFx.angle(c.def, 360), c.def.color(), true, caster);
                    level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1F, 0.8F);
                    hit(c, foes(c, at, c.r), c.s);
                });
                yield 1;
            }
            case "mind_focus" -> {
                // 精神統一(依頼者の指示 2026-12-08): 毎秒 最大HPの s(2%)を、d の間だけ戻す。倒れたら止める
                for (int t = 20; t <= c.d; t += 20)
                    Scheduler.later(level, t, () -> { if (caster.isAlive()) caster.heal(caster.getMaxHealth() * c.s); });
                fx(c, SkillFx.Kind.MIX, caster.position(), 1.2F, caster.getYRot(), false);
                yield 1;
            }
            case "mana_shield" -> {
                Marks.tag(caster, MANA_SHIELD, caster.getUUID(), c.d, c.s);   // 演出は client/fx/MixFx.bless(前の形の AURA は送らない: 2026-11-26)
                com.mmmo.skill.fx.Wards.raise(caster, com.mmmo.skill.fx.Wards.Style.MANA, c.def.color(), c.d, 0, e -> Marks.get(e, MANA_SHIELD) != null);   // 流れる泡。マナが尽きると破れる(2026-12-08)
                yield 1;
            }
            case "explosive_arrow" -> shoot(c, 1, 0F, c.s, false);
            case "backstep_shot" -> {
                Vec3 f = c.look();
                caster.setDeltaMovement(-f.x * 1.0, 0.35, -f.z * 1.0);
                caster.hurtMarked = true;
                yield shoot(c, 3, 8F, c.s, false);
            }
            case "smoke_bomb" -> {
                List<LivingEntity> l = foes(c, caster.position(), c.r);
                for (LivingEntity t : l) {
                    SkillEffects.applyStatus(t, c.def, caster);
                    if (t instanceof Mob m && m.getTarget() == caster) m.setTarget(null);
                }
                effect(caster, MobEffects.INVISIBILITY, c.d, 0);
                effect(caster, MobEffects.MOVEMENT_SPEED, c.d, 1);
                // 煙は client/fx/MixFx.smokeBomb が描く(前の形の NOVA は送らない: 2026-11-25)
                yield l.size();
            }
            case "execute" -> {
                List<LivingEntity> l = fan(c, c.r, 70);
                if (l.isEmpty()) yield 0;
                LivingEntity t = l.get(0);
                boolean low = !boss(t) && t.getHealth() <= t.getMaxHealth() * EXECUTE_LINE;
                // 突きの筋は client/fx/MixFx.execute が描く(前の形の SLASH は送らない: 2026-11-25)
                yield hit(c, List.of(t), c.s * (low ? EXECUTE_SCALE : 1F));
            }
            case "rift_strike" -> {
                // 暗殺者(依頼者の指示 2026-11-19): radius ブロック以内の敵 1 体(見ている向きに近い敵、居なければ一番近い敵)の背後の斜め上に
                // 次元の裂け目を開き、刃先が覗き、少し引いてから背中へ突き刺す。自分の前にも小さな裂け目(刃を差し入れる口)。
                // 傷は刃が刺さる時刻(RIFT_STRIKE_DELAY 後)。相手と自分が生きている時だけ。背後攻撃は確定(依頼者の指示 2026-11-19。向きに関係なく背後の扱い)
                LivingEntity t = aimed(c, c.r, 90);
                if (t == null) {
                    List<LivingEntity> near = foes(c, caster.position(), c.r);
                    if (near.isEmpty()) yield 0;
                    t = near.get(0);
                }
                LivingEntity target = t;
                net.minecraft.world.item.ItemStack blade = caster.getMainHandItem().copy();
                Vec3 eye = caster.getEyePosition(), look = c.look();
                Vec3 mouth = eye.add(look.scale(0.9)).add(0, -0.3, 0);
                PacketDistributor.sendToPlayersNear(level, null, mouth.x, mouth.y, mouth.z, RIFT_RANGE,
                        new RiftStrikePayload(net.minecraft.world.item.ItemStack.EMPTY, c.def.color(), caster.getYRot(), 0F, mouth.x, mouth.y, mouth.z, 0.45F, 0F));
                level.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.5F, 1.6F);
                Vec3 dir = target.position().subtract(caster.position()).multiply(1, 0, 1);
                dir = dir.lengthSqr() < 1e-4 ? look.multiply(1, 0, 1) : dir.normalize();
                if (dir.lengthSqr() < 1e-4) dir = new Vec3(0, 0, 1);
                dir = dir.normalize();
                Vec3 at = target.position().add(dir.scale(target.getBbWidth() / 2 + RIFT_BEHIND)).add(0, target.getBbHeight() + RIFT_UP, 0);
                Vec3 back = target.position().add(dir.scale(target.getBbWidth() / 2)).add(0, target.getBbHeight() * 0.6, 0);
                Vec3 b = back.subtract(at);
                float yaw = (float) Math.toDegrees(Math.atan2(-b.x, b.z)), pitch = (float) -Math.toDegrees(Math.asin(b.y / b.length()));
                PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, RIFT_RANGE, new RiftStrikePayload(blade, c.def.color(), yaw, pitch, at.x, at.y, at.z, 1.0F, (float) b.length()));
                level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, 0.6F);
                Scheduler.later(level, RIFT_STRIKE_DELAY, () -> {
                    if (!target.isAlive() || !caster.isAlive()) return;
                    level.playSound(null, back.x, back.y, back.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 0.8F);
                    SkillEffects.asBehind(() -> hit(c, List.of(target), c.s));
                });
                yield 1;
            }
            // ---- 上級職のスキルの直し(依頼者の決定 2026-11-17)
            case "lancer_brace" -> {
                // 重槍兵 鉄の構え: 守りを纏い、前へ突進して通った線の敵を打つ
                SkillEffects.applyStatus(caster, c.def, caster);
                Vec3 a = caster.position();
                Vec3 b = moveTo(caster, a.add(c.look().scale(c.r)));
                // 突進の筋と守りの光は client/fx/MixFx.brace が描く(前の形の DASH・AURA を重ねない: 2026-11-25)
                List<LivingEntity> line = new ArrayList<>();
                for (LivingEntity t : foes(c, a.add(b).scale(0.5), a.distanceTo(b) / 2 + LINE_WIDTH)) if (distToSegment(t.position(), a, b) <= LINE_WIDTH + t.getBbWidth() / 2) line.add(t);
                int n = hit(c, line, c.s);
                for (LivingEntity t : line) {
                    Vec3 side = t.position().subtract(caster.position());
                    if (side.horizontalDistanceSqr() > 1e-4) t.knockback(c.def.knockback(), -side.x, -side.z);
                }
                yield Math.max(1, n);
            }
            case "lancer_ultimate" -> {
                if (c.p != null) com.mmmo.playerclass.JobTraits.lancerUltimate(c.p, c.d);   // 光は client/fx/MixFx.rally が描く(前の形の AURA を重ねない: 2026-11-25)
                yield 1;
            }
            case "paladin_mend" -> {
                // 聖騎士 癒しの祈り: 前を打ち、与えた傷の半分で一番弱っている仲間を回復
                List<LivingEntity> l = fan(c, c.r, c.def.angle());
                float before = 0;
                for (LivingEntity t : l) before += t.getHealth();
                int n = hit(c, l, c.s);   // 一撃の筋は client/fx/MixFx.mend が描く(前の形の SLASH は送らない: 2026-11-25。癒した仲間の HEAL は送る)
                float after = 0;
                for (LivingEntity t : l) after += Math.max(0, t.getHealth());
                float dealt = Math.max(0, before - after);
                if (c.p != null && dealt > 0) {
                    ServerPlayer weak = com.mmmo.playerclass.JobTraits.weakest(c.p, PALADIN_MEND_RANGE);
                    if (weak != null) {
                        weak.heal(dealt * PALADIN_MEND_HEAL);
                        SkillFx.send(level, SkillFx.Kind.HEAL, weak.position(), 0F, 1F, 360, c.def.color(), false);
                    }
                }
                yield n;
            }
            case "sage_light" -> {
                // 賢者 癒しの光: 近くで一番弱っている仲間(自分を含む)を治す
                if (c.p == null) yield 0;
                ServerPlayer weak = com.mmmo.playerclass.JobTraits.weakest(c.p, c.r);
                if (weak == null) yield 0;
                weak.heal((float) (weak.getMaxHealth() * c.s * com.mmmo.combat.DamageSum.sum(com.mmmo.passive.Passives.clericScale(c.p), com.mmmo.playerclass.JobTraits.healScale(c.p))));
                if (weak != c.p) com.mmmo.playerclass.JobTraits.onHealed(c.p, weak);
                SkillFx.send(level, SkillFx.Kind.HEAL, weak.position(), 0F, 1.2F, 360, c.def.color(), false);
                yield 1;
            }
            case "venom_coat" -> {
                // 毒術師 毒塗り: しばらく通常攻撃が当たると確率で毒が 1 段重なる(JobTraits)
                if (c.p != null) com.mmmo.playerclass.JobTraits.coat(c.p, c.d, c.s, c.def);   // 演出は client/fx/MixFx.venomCoat(前の形の AURA は送らない: 2026-11-25)
                yield 1;
            }
            case "venom_burst" -> {
                // 毒術師 毒爆: 前の毒の敵の毒をはじけさせる(残りの秒数 × 段の数 × 攻撃力 × scale)。毒は消える
                int n = 0;
                for (LivingEntity t : fan(c, c.r, c.def.angle())) {
                    net.minecraft.world.effect.MobEffectInstance poison = t.getEffect(com.mmmo.core.registry.ModEffects.POISON);
                    if (poison == null) continue;
                    float seconds = poison.getDuration() / 20F;
                    t.removeEffect(com.mmmo.core.registry.ModEffects.POISON);
                    SkillFx.send(level, SkillFx.Kind.MIX, t.position(), caster.getYRot(), com.mmmo.skill.fx.BookFx.scaleOf(t), com.mmmo.skill.fx.BookFx.angle(c.def, 360), c.def.color(), true, caster);   // 相手の所で毒が弾ける(組み合わせのエフェクト: 2026-11-25)
                    n += hit(c, List.of(t), c.s * seconds * (poison.getAmplifier() + 1));
                }
                yield n;
            }
            case "venom_plague" -> {
                // 毒術師 疫病: 周りの敵すべてに毒を付け、5 段・status の長さにする(依頼者の決定 2026-11-26。前は毒の敵だけ)
                int ticks = c.def.status().map(SkillDef.Status::ticks).orElse(100);
                int n = 0;
                for (LivingEntity t : foes(c, caster.position(), c.r)) {
                    t.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mmmo.core.registry.ModEffects.POISON, ticks, com.mmmo.playerclass.JobTraits.VENOM_MAX_AMP, false, true, true));
                    com.mmmo.mob.status.Statuses.markSource(t, com.mmmo.core.registry.ModEffects.POISON, caster);   // 継続の傷はかけた人の攻撃力(2026-11-25)
                    SkillFx.send(level, SkillFx.Kind.MIX, t.position(), caster.getYRot(), com.mmmo.skill.fx.BookFx.scaleOf(t), com.mmmo.skill.fx.BookFx.angle(c.def, 360), c.def.color(), false, caster);   // 相手の所に毒の煙(組み合わせのエフェクト: 2026-11-25)
                    n++;
                }
                // 広がる煙は client/fx/MixFx.plague が描く(前の形の NOVA は送らない: 2026-11-25)
                yield Math.max(1, n);
            }
            case "leap_shot" -> {
                // 跳躍撃ち(2026-11-20): 跳ぶのは動きの始まり(SkillRunner.start)。頂点で一瞬止まって下へ射る(狙いの補助が足元の敵へ向ける)
                Vec3 v = caster.getDeltaMovement();
                caster.setDeltaMovement(v.x * 0.3, LEAP_SHOT_HANG, v.z * 0.3);
                caster.hurtMarked = true;
                caster.fallDistance = 0F;   // 跳び上がった分で落下の傷を受けない
                yield shoot(c, Math.max(1, c.def.extra().count()), c.def.extra().spread(), c.s, false, ahead(level, caster));
            }
            case "hunter_volley" -> {
                // 狩人 散らし射ち: 宙返り撃ち(2026-11-20)。跳ぶのは動きの始まり(lunge が負: SkillRunner.start)、ここは着地で放つだけ
                yield shoot(c, Math.max(1, c.def.extra().count()), c.def.extra().spread(), c.s, false, ahead(level, caster));
            }
            default -> {
                Mmmo.LOGGER.error("スキルの技 {} は無い", def.spell());
                yield 0;
            }
        };
    }

    // ---- 部品

    private static void fx(C c, SkillFx.Kind kind, Vec3 at, float size, float angle, boolean heavy) {
        SkillFx.send(c.level, kind, at, c.caster.getYRot(), size, angle, c.def.color(), heavy);
    }

    private static void effect(LivingEntity e, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int ticks, int amp) {
        e.addEffect(new MobEffectInstance(effect, ticks, amp, false, true, true));
    }

    private static boolean boss(LivingEntity e) {
        return e instanceof MmmoMob m && m.def().role() == MobRole.BOSS;
    }

    private static List<LivingEntity> foes(C c, Vec3 center, double radius) {
        List<LivingEntity> out = new ArrayList<>(c.level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius + 1, 3, radius + 1),
                t -> SkillEffects.canHit(c.caster, t) && t.position().subtract(center).horizontalDistance() <= radius + t.getBbWidth() / 2));
        out.sort(Comparator.comparingDouble(t -> t.distanceToSqr(center)));
        return out;
    }

    private static List<LivingEntity> fan(C c, double radius, double angle) {
        List<LivingEntity> out = new ArrayList<>();
        double half = Math.toRadians(angle / 2);
        for (LivingEntity t : foes(c, c.caster.position(), radius)) {
            Vec3 d = t.position().subtract(c.caster.position());
            Vec3 flat = new Vec3(d.x, 0, d.z);
            if (flat.lengthSqr() < 1 || Math.acos(Math.max(-1, Math.min(1, flat.normalize().dot(c.look())))) <= half) out.add(t);
        }
        return out;
    }

    /** 見ている向きに一番近い敵(開き angle 度の内、近い順)。 */
    @Nullable
    private static LivingEntity aimed(C c, double range, double angle) {
        Vec3 eye = c.caster.getEyePosition(), look = c.caster.getLookAngle();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity t : foes(c, c.caster.position(), range)) {
            Vec3 to = t.position().add(0, t.getBbHeight() / 2, 0).subtract(eye);
            double a = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(look)))));
            if (a > angle) continue;
            double score = to.length() + a * 0.2;
            if (score < bestScore) {
                bestScore = score;
                best = t;
            }
        }
        return best;
    }

    private static int hit(C c, List<LivingEntity> targets, float scale) {
        return SkillEffects.strikeAll(c.level, c.caster, c.def, c.grade, targets, c.atk() * scale);
    }

    /** 跳んで撃つ技の狙い: 前の AHEAD_DEG 度・AHEAD_RANGE の内で一番近い、見えている敵(上下の角度は見ない)。視線の先に敵が居ればそちら。 */
    public static final double AHEAD_RANGE = 24, AHEAD_DEG = 35, METEOR_REACH = 20;

    @javax.annotation.Nullable
    public static LivingEntity ahead(ServerLevel level, LivingEntity caster) {
        LivingEntity seen = com.mmmo.combat.shot.MagicBolt.assistTarget(level, caster, caster.getEyePosition(), caster.getLookAngle());
        if (seen != null) return seen;
        Vec3 look = SkillEffects.facing(caster);
        double cos = Math.cos(Math.toRadians(AHEAD_DEG)), near = AHEAD_RANGE;
        LivingEntity best = null;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(AHEAD_RANGE), t -> SkillEffects.canHit(caster, t))) {
            Vec3 d = e.position().subtract(caster.position()).multiply(1, 0, 1);
            double l = d.length();
            if (l > near || l > 0.5 && d.dot(look) / l < cos || !caster.hasLineOfSight(e)) continue;
            near = l;
            best = e;
        }
        return best;
    }

    private static int shoot(C c, int n, float spread, float scale, boolean pierce) {
        return shoot(c, n, spread, scale, pierce, null);
    }

    private static int shoot(C c, int n, float spread, float scale, boolean pierce, @javax.annotation.Nullable LivingEntity mark) {
        int shot = 0;
        SkillDef d = c.def.withScale(scale);
        for (int k = 0; k < n; k++) {
            MagicBolt b = MagicBolt.shoot(c.caster, c.grade, scale, (k - (n - 1) / 2F) * spread, 1F, mark);
            if (b == null) continue;
            b.setColor(c.def.color());
            b.setSkill(d);
            b.setPierce(pierce);
            if ("explosive_arrow".equals(c.def.spell())) b.setStyle(MagicBolt.STYLE_FIRE_ARROW);   // 矢の先に火(2026-11-23)
            shot++;
        }
        if (shot > 0 && c.caster.getMainHandItem().is(SkillRunner.classWeaponTag(com.mmmo.playerclass.ClassDefs.ARCHER)))
            c.level.playSound(null, c.caster.getX(), c.caster.getY(), c.caster.getZ(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1F, 1F / (c.level.getRandom().nextFloat() * 0.4F + 1.2F) + 0.5F);
        return shot;
    }

    /** 弾が当たった時(MagicBolt から)。爆裂矢は周りへ弾ける。 */
    public static void onBoltHit(ServerLevel level, LivingEntity owner, SkillDef skill, LivingEntity target, Vec3 at) {
        if (!"explosive_arrow".equals(skill.spell())) return;
        C c = new C(level, owner, owner instanceof ServerPlayer sp ? sp : null, skill, HitGrade.HEAVY, skill.scale(), skill.radius(), 10);
        List<LivingEntity> l = foes(c, at, c.r);
        l.remove(target);
        SkillFx.send(level, SkillFx.Kind.EXPLOSION, at, 0F, c.r, com.mmmo.skill.fx.BookFx.angle(skill, 360), skill.color(), false, owner);   // 炎の爆発(2026-11-23)
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6F, 1.3F);
        hit(c, l, c.s * BLAST_SCALE);
    }

    private static double distToSegment(Vec3 pt, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a), ap = pt.subtract(a);
        double len = ab.lengthSqr();
        double t = len <= 0 ? 0 : Math.max(0, Math.min(1, ap.dot(ab) / len));
        return a.add(ab.scale(t)).subtract(pt).horizontalDistance();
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

    private static Vec3 lookTarget(LivingEntity e, double reach) {
        Vec3 from = e.getEyePosition(), to = from.add(e.getLookAngle().scale(reach));
        var hit = e.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        Vec3 at = hit.getLocation();
        // 空を見ていたら、その真下の地面
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
            var down = e.level().clip(new ClipContext(at, at.add(0, -24, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            at = down.getLocation();
        }
        return at;
    }

    /** 着地を待って(最大 3 秒)周りを打つ。 */
    private static void land(C c, float scale) {
        land(c, scale, true);
    }

    /** nova = 着地の輪(NOVA)を送るか(演出を別に描く技は送らない)。 */
    private static void land(C c, float scale, boolean nova) {
        int[] done = {0};
        for (int t = 6; t <= 60; t += 2) {
            int tick = t;
            Scheduler.later(c.level, t, () -> {
                if (done[0] != 0 || !c.caster.isAlive()) return;
                if (c.caster.onGround() || tick == 60) {
                    done[0] = 1;
                    if (nova) fx(c, SkillFx.Kind.NOVA, c.caster.position(), c.r, 360, true);
                    hit(c, foes(c, c.caster.position(), c.r), scale);
                }
            });
        }
    }

    // ---- 傷の出入り

    private static boolean inner;

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)   // 補正(DamageSum)の後の傷で見る(2026-11-25)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (inner) return;
        LivingEntity hurt = event.getEntity();
        if (hurt.level().isClientSide || event.getNewDamage() <= 0) return;
        float dmg = event.getNewDamage();
        Marks.Tag sub = Marks.get(hurt, SUBSTITUTE);
        if (sub != null) {
            Marks.untag(hurt, SUBSTITUTE);
            if (hurt.level() instanceof ServerLevel level) SkillFx.send(level, SkillFx.Kind.NOVA, hurt.position(), 0F, 1.2F, 360, 0x8A6A40, false);
            moveTo(hurt, hurt.position().add(SkillEffects.facing(hurt).scale(-SUBSTITUTE_JUMP)));
            event.setNewDamage(0F);
            return;
        }
        Marks.Tag ct = Marks.get(hurt, COUNTER);
        if (ct != null && event.getSource().getEntity() instanceof LivingEntity a && a != hurt && hurt.level() instanceof ServerLevel level) {
            Marks.untag(hurt, COUNTER);
            event.setNewDamage(0F);
            SkillDef def = SkillDefs.of("riposte");
            if (def != null) {
                inner = true;
                try {
                    SkillEffects.strikeAll(level, hurt, def, HitGrade.HEAVY, List.of(a), (float) hurt.getAttributeValue(Attributes.ATTACK_DAMAGE) * ct.value);
                } finally {
                    inner = false;
                }
            }
            SkillFx.send(level, SkillFx.Kind.MIX, a.position(), (float) Math.toDegrees(Math.atan2(hurt.getX() - a.getX(), a.getZ() - hurt.getZ())), com.mmmo.skill.fx.BookFx.scaleOf(a), com.mmmo.skill.fx.BookFx.angle("riposte", 360), 0xFFD27A, true, hurt);   // 受け流した相手の所で衝撃くさび(2026-12-23)
            return;
        }
        Marks.Tag ms = Marks.get(hurt, MANA_SHIELD);
        if (ms != null && hurt instanceof ServerPlayer p) {
            MagicData magic = MagicData.getPlayerMagicData(p);
            float want = dmg * ms.value;
            float can = Math.min(want, magic.getMana() / MANA_PER_DAMAGE);
            if (can > 0) {
                magic.setMana(Math.max(0, magic.getMana() - can * MANA_PER_DAMAGE));
                if (p.connection != null) PacketDistributor.sendToPlayer(p, new SyncManaPacket(magic));
                dmg -= can;
            }
            if (magic.getMana() <= 0) Marks.untag(hurt, MANA_SHIELD);
            event.setNewDamage(Math.max(0F, dmg));
        }
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0 || event.getEntity().level().isClientSide) return;
        Entity src = event.getSource().getEntity();
        if (!(src instanceof LivingEntity a) || a == event.getEntity()) return;
        Marks.Tag v = Marks.get(a, VAMP);
        if (v != null) a.heal(event.getNewDamage() * v.value);
    }

    /** 名前の一覧(gen_new_skills.py の SKILLS と同じ。GameTest で突き合わせる)。 */
    public static final List<String> ALL = List.of("reflect_shield", "shadow_run", "chain_pull", "ground_fissure", "time_slow",   // 雷の印は 2026-11-24 に ISB のライトニングボルト(呪文)へ
            "vampiric_blade",
            "substitution", "aerial_slash", "charged_cannon", "war_cry", "spear_vault", "shield_charge", "riposte", "meteor", "mana_shield", "explosive_arrow",
            "backstep_shot", "smoke_bomb", "execute", "rift_strike", "leap_shot", "hunter_volley");   // 散らし射ちは 2026-11-25 に弓専用の本へ

    /** 跳躍撃ちの頂点で止まる時の上向きの速さ(落ち始めを遅らせる。私の判断の初期値)。 */
    public static final double LEAP_SHOT_HANG = 0.12;
}
